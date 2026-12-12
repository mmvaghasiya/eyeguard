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
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Rules;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;
import com.eyeguard.app.vision.ImageSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Settings for one child, or (id = EVERYONE) for every face that is not one of the children. */
public final class PersonActivity extends Activity {
    public static final String EVERYONE = Stats.EVERYONE;
    private static final int PICK = 5;
    private static final int[] BREAK_MIN = {0, 10, 15, 20, 30, 45, 60, 90};
    private static final int[] BREAK_SEC = {10, 20, 30, 60};
    private static final int[] DELAYS = {3, 5, 10, 20};
    private static final int[] LIMIT_MIN = {0, 30, 60, 90, 120, 180};
    private static final int[] WEEKEND_PLUS = {0, 30, 60, 120};
    private Store st;
    private Person p;
    private Rules rules;
    private boolean everyone;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!st.parentActive()) { finish(); return; }
        String id = getIntent().getStringExtra("id");
        everyone = EVERYONE.equals(id);
        p = everyone ? null : st.find(id);
        if (!everyone && p == null) { finish(); return; }
        rules = everyone ? st.everyone : p.rules;
        build();
    }

    private void save() { st.save(); }

    private void build() {
        LinearLayout body = Ui.screen(this, null, null, true);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(everyone ? Ui.icon(this, "👥", Ui.BLUE_SOFT, 64) : Ui.avatar(this, p.name, 64));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(Ui.dp(this, 16), 0, 0, 0);
        Ui.text(this, ht, everyone ? "Everyone else" : p.name, 26, Ui.INK, true);
        Ui.note(this, ht, everyone ? "Any face that isn't one of your children" : "Tap to rename");
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (!everyone) ht.setOnClickListener(v -> Ui.askText(this, "Name", p.name, false, n -> {
            if (!n.isEmpty()) { p.name = n; save(); build(); }
        }));
        body.addView(head);
        Ui.space(this, body, 18);

        if (!everyone) {
            LinearLayout pr = Ui.card(this, body);
            Ui.switchRow(this, pr, "🔑", Ui.WARN_SOFT, "This is a parent",
                    p.parent ? L.t("Can open locked apps by face (if allowed in App Lock)") : L.t("Off — a child or other family member"),
                    p.parent, (s2, v) -> {
                        p.parent = v;
                        if (v && p.faces.isEmpty()) rules.enabled = false;   // parents usually don't need distance limits
                        save(); build();
                    });
            Ui.space(this, body, 8);
        }
        LinearLayout on = Ui.card(this, body);
        Ui.switchRow(this, on, rules.enabled ? "🛡️" : "⏸️", Ui.PRIMARY_SOFT,
                everyone ? L.t("Protect everyone else") : L.f("Protect %s", p.name),
                rules.enabled ? L.t("On") : L.f("Off — no limits for %s", everyone ? L.t("other faces") : p.name), rules.enabled,
                (s, v) -> { rules.enabled = v; save(); build(); });
        if (!rules.enabled) { faceSection(body); footer(body); return; }

        if (!everyone && getIntent().getBooleanExtra("new", false) && p.faces.isEmpty()) {
            LinearLayout tip = Ui.card(this, body);
            tip.setBackground(Ui.round(Ui.PRIMARY_SOFT, Ui.dp(this, 22)));
            Ui.title(this, tip, L.f("Next: add %s's face", p.name));
            Ui.note(this, tip, "Scroll down to 'Face' and scan it with the camera. Then calibrate the distance.");
        }

        Ui.section(this, body, "Safe distance");
        LinearLayout d = Ui.card(this, body);
        Ui.note(this, d, "Closer than this, and the screen reacts. 1–1.5 ft (30–45 cm) suits phones; more for tablets.");
        Ui.space(this, d, 10);
        Ui.distanceControl(this, d, rules.limitFt, v -> { rules.limitFt = v; save(); });

        Ui.section(this, body, "When too close");
        LinearLayout a = Ui.card(this, body);
        Ui.options(this, a, new String[][]{
                {"🌙", "Darken the screen", "Comes back the moment they move back"},
                {"🔒", "Lock the phone", "Right away — they must unlock it again"},
                {"⏳", "Darken, then lock", "Locks if they stay too close"},
                {"\uD83D\uDD14", "Beep", "A warning sound; the screen stays on"},
                {"\uD83D\uDDE3\uFE0F", "Voice warning", "Says \"Too close! Please hold the phone farther away\""},
                {"\uD83E\uDD2B", "Silent", "Nothing happens; only counted in today's report"}}, rules.action, i -> { rules.action = i; save(); build(); });
        if (rules.action == Rules.DARK_THEN_LOCK) {
            Ui.note(this, a, "Lock after:");
            String[] lbl = new String[DELAYS.length];
            int sel = 1;
            for (int i = 0; i < DELAYS.length; i++) { lbl[i] = DELAYS[i] + " s"; if (DELAYS[i] == rules.lockDelaySec) sel = i; }
            Ui.choices(this, a, lbl, sel, i -> { rules.lockDelaySec = DELAYS[i]; save(); });
        }
        if ((rules.action == Rules.LOCK || rules.action == Rules.DARK_THEN_LOCK) && !com.eyeguard.app.guard.TamperGuard.isOn() && !Perms.ok(this, Perms.ADMIN))
            Ui.button(this, a, "⚠ Allow Eye Safe Kids to lock the screen", Ui.WARN_SOFT, Ui.WARN,
                    v -> Perms.request(this, Perms.available(this, Perms.TAMPER) ? Perms.TAMPER : Perms.ADMIN));
        if (rules.blocksScreen()) {
        Ui.divider(this, a);
        Ui.switchRow(this, a, "⏯️", Ui.BLUE_SOFT, "Pause videos", "YouTube, Netflix and music pause while dark",
                rules.pauseMedia, (s, v) -> { rules.pauseMedia = v; save(); });
        }

        Ui.section(this, body, "Eye breaks");
        LinearLayout br = Ui.card(this, body);
        Ui.note(this, br, "20-20-20 rule: after some screen time, a short break to look far away. Eye doctors recommend every 20 minutes.");
        String[] lb = new String[BREAK_MIN.length + 1];
        int sel = BREAK_MIN.length; // custom
        for (int i = 0; i < BREAK_MIN.length; i++) {
            lb[i] = BREAK_MIN[i] == 0 ? L.t("Off") : L.f("%d min", BREAK_MIN[i]);
            if (BREAK_MIN[i] == rules.breakEveryMin) sel = i;
        }
        lb[BREAK_MIN.length] = sel == BREAK_MIN.length ? L.f("Custom: %d min", rules.breakEveryMin) : L.t("Custom…");
        Ui.choices(this, br, lb, sel, i -> {
            if (i < BREAK_MIN.length) { rules.breakEveryMin = BREAK_MIN[i]; save(); build(); return; }
            Ui.askNumber(this, "Break every how many minutes?", "5 – 180", rules.breakEveryMin > 0 ? rules.breakEveryMin : 20, x -> {
                rules.breakEveryMin = Math.max(5, Math.min(180, Math.round(x)));
                save();
                build();
            });
        });
        if (rules.breakEveryMin > 0) {
            Ui.note(this, br, "Break length:");
            String[] ls = new String[BREAK_SEC.length + 1];
            int s2 = BREAK_SEC.length;
            for (int i = 0; i < BREAK_SEC.length; i++) { ls[i] = L.f("%d sec", BREAK_SEC[i]); if (BREAK_SEC[i] == rules.breakSec) s2 = i; }
            ls[BREAK_SEC.length] = s2 == BREAK_SEC.length ? L.f("Custom: %d sec", rules.breakSec) : L.t("Custom…");
            Ui.choices(this, br, ls, s2, i -> {
                if (i < BREAK_SEC.length) { rules.breakSec = BREAK_SEC[i]; save(); build(); return; }
                Ui.askNumber(this, "Break length in seconds?", "5 – 300", rules.breakSec, x -> {
                    rules.breakSec = Math.max(5, Math.min(300, Math.round(x)));
                    save();
                    build();
                });
            });
            if (everyone) Ui.note(this, br, "For 'everyone else', breaks count time from any unknown face.");
        }
        Ui.divider(this, br);
        Ui.switchRow(this, br, "\uD83D\uDCA1", Ui.WARN_SOFT, "Dark-room reminder", "Ask to switch on a light when watching in the dark",
                rules.darkRoom, (sw, v) -> { rules.darkRoom = v; save(); });

        if (everyone || !p.parent) screenTime(body);
        faceSection(body);
        footer(body);
    }

    /** Daily screen time: one tap for weekdays, one for weekends, today's use shown above. */
    private void screenTime(LinearLayout body) {
        String id = everyone ? com.eyeguard.app.data.Stats.EVERYONE : p.id;
        Ui.section(this, body, "Daily screen time");
        LinearLayout c = Ui.card(this, body);
        long used = st.stats.get(id)[3] / 60000;
        long left = com.eyeguard.app.guard.TimeRules.minutesLeft(this, st, id);
        Ui.note(this, c, left >= 0 ? L.f("Today: %1$d min used · %2$d min left", used, left) : L.f("Today: %d min in kids' apps", used));
        Ui.note(this, c, "Time in kids' apps per day. When it's up, those apps show a \"Time's up\" screen; calls and the home screen still work. With the parent PIN you can give more time.");
        String[] lb = new String[LIMIT_MIN.length + 1];
        int sel = LIMIT_MIN.length;
        for (int i = 0; i < LIMIT_MIN.length; i++) {
            lb[i] = LIMIT_MIN[i] == 0 ? L.t("No limit") : LIMIT_MIN[i] % 60 == 0 ? L.f("%d h", LIMIT_MIN[i] / 60)
                    : LIMIT_MIN[i] > 60 ? L.f("%d h %d min", LIMIT_MIN[i] / 60, LIMIT_MIN[i] % 60) : L.f("%d min", LIMIT_MIN[i]);
            if (LIMIT_MIN[i] == rules.dailyLimitMin) sel = i;
        }
        lb[LIMIT_MIN.length] = sel == LIMIT_MIN.length ? L.f("Custom: %d min", rules.dailyLimitMin) : L.t("Custom…");
        Ui.choices(this, c, lb, sel, i -> {
            if (i < LIMIT_MIN.length) { setLimit(LIMIT_MIN[i]); return; }
            Ui.askNumber(this, "Minutes per day?", "15 – 600", rules.dailyLimitMin > 0 ? rules.dailyLimitMin : 90,
                    x -> setLimit(Math.max(15, Math.min(600, Math.round(x)))));
        });
        if (rules.dailyLimitMin > 0) {
            Ui.note(this, c, "Saturday and Sunday:");
            String[] wl = {L.t("Same"), L.t("+30 min"), L.t("+1 h"), L.t("+2 h")};
            int ws = 0;
            for (int i = 1; i < WEEKEND_PLUS.length; i++) if (rules.weekendLimitMin == rules.dailyLimitMin + WEEKEND_PLUS[i]) ws = i;
            Ui.choices(this, c, wl, ws, i -> {
                rules.weekendLimitMin = i == 0 ? 0 : rules.dailyLimitMin + WEEKEND_PLUS[i];
                save();
                build();
            });
            if (!st.hasPin()) Ui.note(this, c, "Tip: set a parent PIN so children can't give themselves more time.");
        }
    }

    private void setLimit(int min) {
        int plus = rules.weekendLimitMin > 0 && rules.dailyLimitMin > 0 ? rules.weekendLimitMin - rules.dailyLimitMin : 0;
        rules.dailyLimitMin = min;
        rules.weekendLimitMin = min > 0 && plus > 0 ? min + plus : 0;
        save();
        build();
    }

    private void faceSection(LinearLayout body) {
        if (!everyone) {
            Ui.section(this, body, "Face");
            LinearLayout f = Ui.card(this, body);
            Ui.row(this, f, Ui.icon(this, "📸", Ui.PINK_SOFT, 44), "Scan face with camera",
                    p.faces.isEmpty() ? L.t("Not added yet — takes 10 seconds") : L.f("%d face samples saved", p.faces.size()), null,
                    v -> startActivity(new Intent(this, CameraActivity.class).putExtra("mode", CameraActivity.MODE_ENROLL).putExtra("id", p.id)));
            Ui.divider(this, f);
            Ui.row(this, f, Ui.icon(this, "🖼️", Ui.BLUE_SOFT, 44), "Add photos from gallery",
                    "Clear, front-facing photos work best", null, v -> {
                        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.setType("image/*");
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        startActivityForResult(Intent.createChooser(i, L.t("Choose face photos")), PICK);
                    });
            Ui.divider(this, f);
            Ui.row(this, f, Ui.icon(this, "📐", Ui.PRIMARY_SOFT, 44),
                    p.calibrated() ? "Distance measured ✓" : "Easy distance check (A4 paper)",
                    p.calibrated() ? L.t("Tap to measure again") : L.f("Recommended: makes distance accurate for %s", p.name), null,
                    v -> startActivity(new Intent(this, CameraActivity.class).putExtra("mode", CameraActivity.MODE_CALIBRATE).putExtra("id", p.id)));
        }
    }

    private void footer(LinearLayout body) {
        if (everyone) return;
        Ui.space(this, body, 8);
        if (!p.faces.isEmpty()) Ui.button(this, body, "Clear face samples", Ui.PRIMARY_SOFT, Ui.PRIMARY_DARK, v ->
                new AlertDialog.Builder(this).setMessage(L.f("Remove all saved face samples and calibration for %s?", p.name))
                        .setPositiveButton(L.t("Remove"), (dd, w) -> { p.faces.clear(); p.kEye = p.kFace = p.kMouth = 0; save(); build(); })
                        .setNegativeButton(L.t("Cancel"), null).show());
        Ui.button(this, body, L.f("Delete %s", p.name), Ui.DANGER_SOFT, Ui.DANGER, v ->
                new AlertDialog.Builder(this).setMessage(L.f("Delete %s and all their settings?", p.name))
                        .setPositiveButton(L.t("Delete"), (dd, w) -> { st.remove(p); save(); finish(); })
                        .setNegativeButton(L.t("Cancel"), null).show());
    }

    // ---------------------------------------------------------------- gallery photos

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || p == null) return;
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null)
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        final ProgressDialog pd = ProgressDialog.show(this, null, L.t("Finding faces…"), true);
        final Person target = p;
        new Thread(() -> {
            int added = 0, missed = 0;
            try {
                FaceEngine eng = FaceEngine.get(n -> getAssets().open(n));
                for (Uri u : uris) {
                    ImageSource.Pixels img = load(u);
                    Face face = img == null ? null : eng.findLargest(img);
                    if (face == null) { missed++; continue; }
                    synchronized (st) {
                        target.faces.add(eng.embed(img, face));
                        target.faces.add(eng.embed(img.mirrored(), mirror(face, img.width())));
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
                Toast.makeText(this, ms < 0 ? L.t("Could not read photos") : (L.f("Added %d photo(s)", a) + (ms > 0 ? L.f(", no clear face in %d", ms) : "")),
                        Toast.LENGTH_LONG).show();
                build();
            });
        }).start();
    }

    private static Face mirror(Face f, int w) {
        Face m = new Face();
        m.score = f.score;
        m.x0 = w - 1 - f.x1; m.x1 = w - 1 - f.x0; m.y0 = f.y0; m.y1 = f.y1;
        int[] map = {1, 0, 2, 3, 5, 4}; // keep "image-left eye first"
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
