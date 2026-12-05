package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.CropSource;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;
import com.eyeguard.app.vision.ImageSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class PersonActivity extends Activity {
    private static final int PICK = 5;
    private Store st;
    private Person p;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        p = st.find(getIntent().getStringExtra("id"));
        if (p == null) { finish(); return; }
        build();
    }

    private void build() {
        LinearLayout[] o = new LinearLayout[1];
        LinearLayout body = Ui.page(this, o);
        Ui.text(this, body, "Person", 28, Ui.INK, true);

        LinearLayout c = Ui.card(this, body);
        Ui.title(this, c, "Name");
        EditText name = new EditText(this);
        name.setText(p.name);
        name.setSingleLine(true);
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable e) { p.name = e.toString().trim(); st.save(); }
        });
        c.addView(name);

        LinearLayout d = Ui.card(this, body);
        Ui.title(this, d, "Safe distance");
        Ui.note(this, d, "If this person's face comes closer than this, the screen goes dark or the phone locks.");
        Ui.feetStepper(this, d, p.limitFt, v -> { p.limitFt = v; st.save(); });

        LinearLayout f = Ui.card(this, body);
        Ui.title(this, f, "Face (" + p.faces.size() + " samples)");
        Ui.note(this, f, p.faces.isEmpty() ? "Add the face so EyeGuard can recognise this person."
                : "More samples (different light, glasses on/off) make recognition more reliable.");
        Ui.button(this, f, "Scan face with camera", true, v -> startActivity(new Intent(this, CameraActivity.class)
                .putExtra("mode", CameraActivity.MODE_ENROLL).putExtra("id", p.id)));
        Ui.button(this, f, "Add face photos from gallery", false, v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "Choose face photos"), PICK);
        });

        LinearLayout k = Ui.card(this, body);
        Ui.title(this, k, p.calibrated() ? "Distance calibration ✓" : "Distance calibration (recommended)");
        Ui.note(this, k, "Measures this person's face once at a known distance, so the distance reading is accurate for them "
                + "(faces differ in size, especially children). Takes 10 seconds and a tape measure or ruler.");
        Ui.button(this, k, p.calibrated() ? "Calibrate again" : "Calibrate distance", !p.calibrated(), v -> startActivity(
                new Intent(this, CameraActivity.class).putExtra("mode", CameraActivity.MODE_CALIBRATE).putExtra("id", p.id)));

        LinearLayout x = Ui.card(this, body);
        if (!p.faces.isEmpty()) Ui.button(this, x, "Clear face samples", false, v -> {
            p.faces.clear(); p.kEye = 0; p.kFace = 0; st.save(); build();
        });
        android.widget.Button del = Ui.button(this, x, "Delete this person", false, v ->
                new AlertDialog.Builder(this).setMessage("Delete " + p.name + "?")
                        .setPositiveButton("Delete", (dd, w) -> { st.remove(p); st.save(); finish(); })
                        .setNegativeButton("Cancel", null).show());
        Ui.tint(del, 0xFFFDECEA, Ui.DANGER);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null)
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        final ProgressDialog pd = ProgressDialog.show(this, null, "Finding faces…", true);
        final Person target = p;
        new Thread(() -> {
            int added = 0, missed = 0;
            try {
                FaceEngine eng = FaceEngine.get(n -> getAssets().open(n));
                for (Uri u : uris) {
                    ImageSource.Pixels img = load(u);
                    if (img == null) { missed++; continue; }
                    Face face = findFace(eng, img);
                    if (face == null) { missed++; continue; }
                    synchronized (st) {
                        target.faces.add(eng.embed(img, face));
                        ImageSource.Pixels m = img.mirrored();
                        Face mf = mirror(face, img.width());
                        target.faces.add(eng.embed(m, mf));
                        while (target.faces.size() > Store.MAX_FACES) target.faces.remove(0);
                    }
                    added++;
                }
                st.save();
            } catch (Exception e) {
                missed = -1;
            }
            final int a = added, ms = missed;
            runOnUiThread(() -> {
                try { pd.dismiss(); } catch (Exception ignored) {}
                Toast.makeText(this, ms < 0 ? "Could not read photos" : ("Added " + a + " photo(s)" + (ms > 0 ? ", no clear face in " + ms : "")),
                        Toast.LENGTH_LONG).show();
                build();
            });
        }).start();
    }

    /** Largest face, looking in the whole photo first, then in overlapping tiles for small faces. */
    private static Face findFace(FaceEngine eng, ImageSource img) {
        List<Face> all = new ArrayList<>(eng.detect(img, true));
        if (all.isEmpty()) {
            int w = img.width(), h = img.height();
            for (int n = 2; n <= 3 && all.isEmpty(); n++) {
                int tw = Math.round(w * 1.4f / n), th = Math.round(h * 1.4f / n);
                for (int ty = 0; ty < n; ty++)
                    for (int tx = 0; tx < n; tx++) {
                        int ox = (w - tw) * tx / (n - 1), oy = (h - th) * ty / (n - 1);
                        CropSource cs = new CropSource(img, ox, oy, tw, th);
                        for (Face f : eng.detect(cs, false)) { cs.toParent(f); all.add(f); }
                    }
            }
        }
        Face best = null;
        for (Face f : all) if (f.score > 0.7f && (best == null || f.width() > best.width())) best = f;
        return best;
    }

    private static Face mirror(Face f, int w) {
        Face m = new Face();
        m.score = f.score;
        m.x0 = w - 1 - f.x1; m.x1 = w - 1 - f.x0; m.y0 = f.y0; m.y1 = f.y1;
        // swap left/right eyes and ears so the order stays "image-left eye first"
        int[] map = {1, 0, 2, 3, 5, 4};
        for (int k = 0; k < 6; k++) {
            m.kp[2 * k] = w - 1 - f.kp[2 * map[k]];
            m.kp[2 * k + 1] = f.kp[2 * map[k] + 1];
        }
        return m;
    }

    private ImageSource.Pixels load(Uri u) {
        try {
            Bitmap bm;
            if (Build.VERSION.SDK_INT >= 28) {
                bm = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), u), (dec, info, src) -> {
                    int mx = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    if (mx > 1280) dec.setTargetSampleSize(Math.max(1, mx / 1280));
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } else {
                BitmapFactory.Options op = new BitmapFactory.Options();
                op.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, op); }
                op.inSampleSize = Math.max(1, Math.max(op.outWidth, op.outHeight) / 1280);
                op.inJustDecodeBounds = false;
                try (InputStream in = getContentResolver().openInputStream(u)) { bm = BitmapFactory.decodeStream(in, null, op); }
                int deg = 0;
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    int ori = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                    deg = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0;
                }
                if (deg != 0 && bm != null) {
                    Matrix mtx = new Matrix();
                    mtx.postRotate(deg);
                    bm = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), mtx, true);
                }
            }
            if (bm == null) return null;
            int w = bm.getWidth(), h = bm.getHeight();
            int[] px = new int[w * h];
            bm.getPixels(px, 0, w, 0, 0, w, h);
            return new ImageSource.Pixels(w, h, px);
        } catch (Exception e) {
            return null;
        }
    }
}
