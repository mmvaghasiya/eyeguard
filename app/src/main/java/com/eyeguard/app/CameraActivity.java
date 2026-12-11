package com.eyeguard.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.eyeguard.app.camera.FrontCamera;
import com.eyeguard.app.camera.YuvSource;
import com.eyeguard.app.data.Distance;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;
import com.eyeguard.app.guard.ProximityJudge;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEmbedder;
import com.eyeguard.app.vision.FaceEngine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Live camera screen used to scan a face, calibrate distance, or test the distance reading. */
public final class CameraActivity extends Activity implements FrontCamera.Listener {
    public static final int MODE_TEST = 0, MODE_ENROLL = 1, MODE_CALIBRATE = 2;
    private static final int ENROLL_TARGET = 15;
    private static final String[] ENROLL_HINTS = {"Look straight at the screen", "Turn your head a little to the left",
            "Turn your head a little to the right", "Chin up a little", "Chin down a little", "Look straight again"};

    private int mode;
    private Store st;
    private Person person;
    private FrontCamera cam;
    private FaceEngine eng;
    private final ProximityJudge judge = new ProximityJudge();
    private final FaceEngine.ScanState scanState = new FaceEngine.ScanState();
    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameView frameView;
    private TextView info, big;
    private ProgressBar bar;
    private TextView action;

    // enrolment / calibration state (camera thread)
    private final List<float[]> newFaces = new ArrayList<>();
    private final List<Float> eyeAngles = new ArrayList<>(), faceAngles = new ArrayList<>(), mouthAngles = new ArrayList<>();
    private volatile boolean measuring;
    private long measureStart;
    /** Long side of an A4 sheet (29.7 cm): a ruler every home has. */
    private static final float A4_FT = 29.7f / 30.48f;
    private float calibFt = A4_FT;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
        mode = getIntent().getIntExtra("mode", MODE_TEST);
        person = st.find(getIntent().getStringExtra("id"));
        if (mode != MODE_TEST && person == null) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);
        frameView = new FrameView(this);
        root.addView(frameView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.round(Ui.BG, Ui.dp(this, 24)));
        panel.setElevation(Ui.dp(this, 6));
        int p = Ui.dp(this, 20);
        panel.setPadding(p, p, p, Ui.dp(this, 28));
        root.addView(panel);
        big = Ui.text(this, panel, "", 21, Ui.INK, true);
        info = Ui.note(this, panel, "");
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.PRIMARY));
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        panel.addView(bar);
        action = Ui.button(this, panel, "", true, v -> onAction());
        setContentView(root);
        getWindow().setStatusBarColor(Color.BLACK);

        if (mode == MODE_TEST) {
            big.setText(L.t("Distance test"));
            info.setText(L.t("Hold the phone like normal. Each face shows its name, distance and safe limit."));
            action.setText(L.t("Done"));
        } else if (mode == MODE_ENROLL) {
            big.setText(L.f("Scan %s's face", person.name));
            info.setText(L.f("Only %s in view. Look at the screen and slowly turn the head a little left, right, up and down.", person.name));
            action.setText(L.t("Start scan"));
        } else {
            big.setText(L.f("Measure %s's distance", person.name));
            setCalibInfo();
            action.setText(L.t("Measure now"));
        }
        cam = new FrontCamera(this, this);
        try {
            eng = FaceEngine.get(n -> getAssets().open(n));
        } catch (Exception e) {
            info.setText(L.t("Model files are missing from the app."));
        }
    }

    private void setCalibInfo() {
        if (Math.abs(calibFt - A4_FT) < 0.001f) {
            // Easy way: a sheet of A4 paper (or a school notebook page) is the distance ruler
            info.setText(L.f("Easy distance check with a sheet of A4 paper (30 cm):\n1. %s holds the phone and looks at the screen.\n"
                    + "2. Put the paper's long side between the nose and the screen, touching both.\n"
                    + "3. Take the paper away without moving, tap Measure now and stay still for 3 seconds.\n"
                    + "No A4 paper? Tap here to use a tape or ruler instead.", person.name));
        } else {
            info.setText(L.f("1. Measure %s ft (%d cm) from %s's eyes to the phone screen with a tape or ruler.\n2. Hold the phone there, looking straight at the screen.\n3. Tap Measure now and stay still for 3 seconds.\nTap here to use a different distance.",
                    Ui.ft(calibFt), Math.round(calibFt * 30.48f), person.name));
        }
        info.setOnClickListener(v -> Ui.askNumber(this, "Distance you will hold the phone (ft)", "e.g. 1 or 1.5", 1.0f, x -> {
            calibFt = Math.max(0.5f, Math.min(4f, x));
            setCalibInfo();
        }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
            return;
        }
        GuardService.send(this, GuardService.ACTION_PAUSE);
        h.postDelayed(() -> { if (cam != null && eng != null) { cam.intervalMs = 120; cam.start(); } }, 250);
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) onResume(); else finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacksAndMessages(null);
        if (cam != null) cam.stop();
        GuardService.send(this, GuardService.ACTION_RESUME);
    }

    private void onAction() {
        if (mode == MODE_TEST) { finish(); return; }
        if (measuring) return;
        synchronized (newFaces) {
            newFaces.clear(); eyeAngles.clear(); faceAngles.clear(); mouthAngles.clear();
        }
        measureStart = SystemClock.elapsedRealtime();
        measuring = true;
        bar.setVisibility(View.VISIBLE);
        bar.setProgress(0);
        action.setEnabled(false);
        action.setText(L.t(mode == MODE_ENROLL ? "Scanning…" : "Measuring… hold still"));
    }

    @Override
    public void onCameraLost(String why) {
        runOnUiThread(() -> info.setText(L.t("Camera") + ": " + why + " — " + L.t("retrying…")));
        h.postDelayed(() -> { if (!isFinishing() && cam != null) cam.start(); }, 800);
    }

    @Override
    public void onFrame(YuvSource frame, FrontCamera c) {
        long now = SystemClock.elapsedRealtime();
        List<Face> faces = eng.scan(frame, scanState);
        final int pw = 240, ph = Math.round(240f * frame.height() / frame.width());
        final int[] px = frame.previewPixels(pw, ph);
        final float sx = (float) pw / frame.width();
        final int fw = frame.width();
        final List<FrameView.Box> boxes = new ArrayList<>();
        String status = null;

        if (mode == MODE_TEST) {
            ProximityJudge.Result r = judge.judge(faces, frame, c.focalPx, st, eng, now);
            for (ProximityJudge.Seen s : r.seen) {
                String lbl = L.t(s.label) + "  " + Ui.ft(s.feet) + " " + L.t("ft") + (s.ignored ? (s.facing ? "" : " " + L.t("(not facing)")) : " / " + L.t("limit") + " " + Ui.ft(s.limit));
                boxes.add(box(s.face, fw, sx, lbl, s.tooClose ? 0xFFFF4D4D : (s.ignored ? Color.GRAY : 0xFF2EE6B0)));
            }
            status = L.t(r.seen.isEmpty() ? "No face" : (r.tooClose ? "🔴 Too close — screen would go dark" : "🟢 Safe distance"));
        } else {
            Face best = null;
            for (Face f : faces) if (best == null || f.width() > best.width()) best = f;
            if (best != null) {
                float ft = Distance.feet(best, c.focalPx, mode == MODE_CALIBRATE ? null : person);
                boxes.add(box(best, fw, sx, Ui.ft(ft) + " ft", 0xFF00E5A8));
            }
            if (faces.size() > 1) status = L.f("More than one face — only %s please", person.name);
            else if (best == null) status = L.t("Looking for a face…");
            if (measuring && best != null && faces.size() == 1 && best.score > 0.8f) {
                if (mode == MODE_ENROLL) collectEnroll(frame, best);
                else collectCalib(frame, best, c.focalPx);
            }
            if (measuring) finishIfDone(now);
        }
        final String stx = status;
        runOnUiThread(() -> {
            frameView.set(px, pw, ph, boxes);
            if (stx != null && !measuring) big.setText(stx);
        });
    }

    /** Keeps only clear views: sharp, big enough, eyes visible, not a side profile; skips near-copies. */
    private void collectEnroll(YuvSource frame, Face f) {
        if (!f.trusted || !f.eyesFacing() || f.width() < 70) return;
        float nb = f.noseBalance();
        if (nb < 0.25f || nb > 0.75f || Math.abs(f.roll()) > 25) return;
        float[] e = eng.embed(frame, f);
        if (eng.embedder.lastSharpness < 0.06f) return;                    // blurry: moving or out of focus
        synchronized (newFaces) {
            for (float[] o : newFaces) if (FaceEmbedder.cosine(o, e) > 0.95f) return; // too similar, skip
            newFaces.add(e);
        }
    }

    /** Drops samples that don't look like the rest (someone else stepped in, bad frame). */
    private static void dropOutliers(List<float[]> fs) {
        if (fs.size() < 4) return;
        for (int pass = 0; pass < 2; pass++) {
            int worst = -1;
            float ws = 1;
            for (int i = 0; i < fs.size(); i++) {
                float s = 0;
                for (int j = 0; j < fs.size(); j++) if (i != j) s += FaceEmbedder.cosine(fs.get(i), fs.get(j));
                s /= fs.size() - 1;
                if (s < ws) { ws = s; worst = i; }
            }
            if (worst >= 0 && ws < 0.45f) fs.remove(worst); else break;
        }
    }

    private void collectCalib(YuvSource frame, Face f, float focal) {
        float b = f.noseBalance();
        if (!f.trusted || b < 0.38f || b > 0.62f || Math.abs(f.roll()) > 20) return; // need a straight-on look
        synchronized (newFaces) {
            eyeAngles.add(Distance.eyeAngle(f, focal));
            faceAngles.add(Distance.faceAngle(f, focal));
            mouthAngles.add(Distance.mouthAngle(f, focal));
            if (newFaces.size() < 4 && eyeAngles.size() % 3 == 0) newFaces.add(eng.embed(frame, f));
        }
    }

    private void finishIfDone(long now) {
        long el = now - measureStart;
        int got;
        synchronized (newFaces) { got = mode == MODE_ENROLL ? newFaces.size() : eyeAngles.size(); }
        final int prog = mode == MODE_ENROLL ? Math.max(got * 100 / ENROLL_TARGET, (int) (el / 120)) : (int) Math.min(100, el / 30);
        runOnUiThread(() -> bar.setProgress(Math.min(100, prog)));
        if (mode == MODE_ENROLL) {
            final String hint = L.t(ENROLL_HINTS[(int) Math.min(ENROLL_HINTS.length - 1, el / 2600)]);
            runOnUiThread(() -> big.setText(hint));
        }
        boolean done = mode == MODE_ENROLL ? (got >= ENROLL_TARGET || el > 16000) : el > 3000;
        if (!done) return;
        measuring = false;
        final String msg;
        boolean ok;
        synchronized (newFaces) {
            if (mode == MODE_ENROLL) {
                dropOutliers(newFaces);
                ok = newFaces.size() >= 4;
                if (ok) {
                    person.faces.addAll(newFaces);
                    while (person.faces.size() > Store.MAX_FACES) person.faces.remove(0);
                    st.save();
                }
                msg = ok ? L.f("Saved %d face samples for %s ✓", newFaces.size(), person.name)
                        : L.t("Not enough clear views. Use good light, face the screen, and try again.");
            } else {
                ok = eyeAngles.size() >= 8;
                if (ok) {
                    float ea = median(eyeAngles), fa = median(faceAngles);
                    float kEye = calibFt * ea, kFace = calibFt * fa;
                    float eyeMm = kEye * 304.8f;
                    if (eyeMm < 38 || eyeMm > 85) {
                        ok = false;
                        msg = L.f("That measured an eye spacing of %.0f mm, which is not realistic. Check the distance and try again.", eyeMm);
                    } else {
                        person.kEye = kEye;
                        person.kFace = kFace;
                        person.kMouth = calibFt * median(mouthAngles);
                        person.faces.addAll(newFaces);
                        while (person.faces.size() > Store.MAX_FACES) person.faces.remove(0);
                        st.save();
                        msg = L.f("Calibrated ✓  (eye spacing about %.0f mm). Distances for %s are now personal.", eyeMm, person.name);
                    }
                } else {
                    msg = L.t("Couldn't see the face straight-on long enough. Look straight at the screen and try again.");
                }
            }
        }
        final boolean success = ok;
        runOnUiThread(() -> {
            big.setText(L.t(success ? "Done" : "Try again"));
            info.setText(msg);
            info.setOnClickListener(null);
            bar.setVisibility(View.GONE);
            action.setEnabled(true);
            if (success) { action.setText(L.t("Finish")); action.setOnClickListener(v -> finish()); }
            else action.setText(L.t(mode == MODE_ENROLL ? "Start scan" : "Measure again"));
        });
    }

    private static float median(List<Float> v) {
        float[] a = new float[v.size()];
        for (int i = 0; i < a.length; i++) a[i] = v.get(i);
        Arrays.sort(a);
        return a[a.length / 2];
    }

    private static FrameView.Box box(Face f, int fw, float s, String label, int color) {
        FrameView.Box b = new FrameView.Box();
        // preview is mirrored like a selfie
        b.r = new RectF((fw - f.x1) * s, f.y0 * s, (fw - f.x0) * s, f.y1 * s);
        b.eyes = new float[]{(fw - f.kp[0]) * s, f.kp[1] * s, (fw - f.kp[2]) * s, f.kp[3] * s};
        b.label = label;
        b.color = color;
        return b;
    }

    /** Draws the small camera picture with face boxes and labels. */
    static final class FrameView extends View {
        static final class Box { RectF r; float[] eyes; String label; int color; }
        private Bitmap bmp;
        private List<Box> boxes = new ArrayList<>();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint();

        FrameView(Context c) {
            super(c);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(c, 3));
            text.setTextSize(Ui.dp(c, 16));
            text.setColor(Color.WHITE);
            text.setFakeBoldText(true);
            bg.setColor(0xAA000000);
        }

        void set(int[] px, int w, int h, List<Box> b) {
            if (bmp == null || bmp.getWidth() != w || bmp.getHeight() != h) bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.setPixels(px, 0, w, 0, 0, w, h);
            boxes = b;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (bmp == null) {
                text.setTextAlign(Paint.Align.CENTER);
                c.drawText(L.t("Starting camera…"), getWidth() / 2f, getHeight() / 2f, text);
                text.setTextAlign(Paint.Align.LEFT);
                return;
            }
            float s = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
            float ox = (getWidth() - bmp.getWidth() * s) / 2, oy = (getHeight() - bmp.getHeight() * s) / 2;
            c.save();
            c.translate(ox, oy);
            c.scale(s, s);
            c.drawBitmap(bmp, 0, 0, null);
            c.restore();
            for (Box b : boxes) {
                paint.setColor(b.color);
                RectF r = new RectF(ox + b.r.left * s, oy + b.r.top * s, ox + b.r.right * s, oy + b.r.bottom * s);
                c.drawRoundRect(r, 16, 16, paint);
                for (int k = 0; k < 2; k++) c.drawCircle(ox + b.eyes[2 * k] * s, oy + b.eyes[2 * k + 1] * s, 6, paint);
                float tw = text.measureText(b.label);
                float ty = Math.max(text.getTextSize() + 8, r.top - 10);
                c.drawRect(r.left - 6, ty - text.getTextSize() - 4, r.left + tw + 6, ty + 8, bg);
                c.drawText(b.label, r.left, ty, text);
            }
        }
    }
}
