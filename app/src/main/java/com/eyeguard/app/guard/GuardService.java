package com.eyeguard.app.guard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.eyeguard.app.AdminReceiver;
import com.eyeguard.app.MainActivity;
import com.eyeguard.app.R;
import com.eyeguard.app.camera.FrontCamera;
import com.eyeguard.app.camera.YuvSource;
import com.eyeguard.app.data.Distance;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;

import java.util.List;

/**
 * Runs in the background (over YouTube, games, chat apps...) and watches the front camera. When a
 * protected face comes closer than its limit, the screen is covered and/or the phone is locked.
 */
public final class GuardService extends Service implements FrontCamera.Listener {
    public static final String ACTION_PAUSE = "pause", ACTION_RESUME = "resume";
    private static final String CHANNEL = "guard";
    private static final int NOTE_ID = 7;
    private static volatile boolean running;
    private static volatile String status = "";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ProximityJudge judge = new ProximityJudge();
    private FrontCamera camera;
    private FaceEngine engine;
    private Store store;
    private boolean paused, screenOn = true;
    private int failures;

    // blocking state (camera thread)
    private boolean blocked;
    private long blockStart, lastCloseAt, lastClearSeenAt, lastFaceAt;
    private int closeStreak, noFaceStreak, rotTry;
    private boolean lockedThisBlock;

    // overlay (main thread)
    private View overlay;
    private TextView overlayDetail;
    private AudioFocusRequest focusReq;

    public static boolean isRunning() { return running; }
    public static String status() { return status; }

    public static void start(Context c) {
        Intent i = new Intent(c, GuardService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    public static void stop(Context c) { c.stopService(new Intent(c, GuardService.class)); }

    public static void send(Context c, String action) {
        if (!running) return;
        Intent i = new Intent(c, GuardService.class).setAction(action);
        try { c.startService(i); } catch (Exception ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        store = Store.get(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Eye protection", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, note("Protecting eyes"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            else startForeground(NOTE_ID, note("Protecting eyes"));
        } catch (Exception e) {
            status = "Could not start: open EyeGuard and tap Start";
            stopSelf();
            return;
        }
        running = true;
        try {
            engine = FaceEngine.get(name -> getAssets().open(name));
        } catch (Exception e) {
            status = "Model files missing";
            stopSelf();
            return;
        }
        camera = new FrontCamera(this, this);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenReceiver, f);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        screenOn = pm.isInteractive();
        updateCamera();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_PAUSE.equals(a)) { paused = true; updateCamera(); }
        else if (ACTION_RESUME.equals(a)) { paused = false; updateCamera(); }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        status = "";
        main.removeCallbacksAndMessages(null);
        if (camera != null) camera.stop();
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        hideOverlay();
        super.onDestroy();
    }

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            updateCamera();
        }
    };

    /** Camera runs only while the screen is on and nothing else (enrolment screen) needs it. */
    private void updateCamera() {
        if (camera == null) return;
        boolean want = screenOn && !paused;
        if (want && !camera.isRunning()) {
            judge.reset();
            camera.intervalMs = 400;
            camera.start();
            setStatus(store.people.isEmpty() && !store.unknownOn ? "Add a person or turn on 'Anyone else'" : "Protecting eyes");
        } else if (!want && camera.isRunning()) {
            camera.stop();
            endBlock();
            setStatus(paused ? "Paused while the camera is used in EyeGuard" : "Sleeping (screen off)");
        }
    }

    @Override
    public void onCameraLost(String why) {
        failures++;
        setStatus("Waiting for camera: " + why);
        endBlock();
        main.postDelayed(this::updateCamera, Math.min(30000, 2000L * failures));
    }

    @Override
    public void onFrame(YuvSource frame, FrontCamera cam) {
        failures = 0;
        long now = SystemClock.elapsedRealtime();
        // Normally the frame is turned upright from the screen rotation. If no face shows up for a
        // while (lying on a side, phone held sideways with auto-rotate off) try the other two turns.
        com.eyeguard.app.vision.ImageSource view = rotTry == 0 ? frame : new YuvSource0(frame, rotTry);
        List<Face> faces = engine.detect(view, rotTry == 0);
        if (faces.isEmpty()) {
            noFaceStreak++;
            if (noFaceStreak % 3 == 0) {
                rotTry = rotTry == 0 ? 90 : (rotTry == 90 ? 270 : 0);
                judge.reset();
            }
        } else {
            noFaceStreak = 0;
            lastFaceAt = now;
        }
        ProximityJudge.Result r = judge.judge(faces, view, cam.focalPx, store, engine, now);

        if (r.tooClose) {
            closeStreak++;
            lastCloseAt = now;
            boolean clearlyClose = r.worstRatio < 0.9f;
            if (!blocked && (clearlyClose || closeStreak >= 2)) startBlock(now, r);
        } else {
            closeStreak = 0;
            if (r.worst != null && r.worstRatio > 1.06f) lastClearSeenAt = now;
        }
        if (blocked) {
            updateOverlay(r);
            boolean calm = now - lastCloseAt > 700;
            boolean seenFar = lastClearSeenAt > lastCloseAt;
            boolean faceGone = now - lastFaceAt > 2500; // phone put down, or face left the frame
            if (calm && (seenFar || faceGone)) endBlock();
            else if (store.mode == Store.MODE_DARK_THEN_LOCK && !lockedThisBlock
                    && now - blockStart > store.lockDelaySec * 1000L) lockNow();
        }

        // Battery: look often only when something is close.
        if (blocked) cam.intervalMs = 150;
        else if (r.worstRatio < 1.6f) cam.intervalMs = 200;
        else if (!faces.isEmpty()) cam.intervalMs = 350;
        else cam.intervalMs = 550;
    }

    private void startBlock(long now, ProximityJudge.Result r) {
        blocked = true;
        lockedThisBlock = false;
        blockStart = now;
        lastClearSeenAt = 0;
        if (store.mode == Store.MODE_LOCK && lockNow()) return;
        main.post(() -> showOverlay(r));
    }

    private void endBlock() {
        if (!blocked) return;
        blocked = false;
        closeStreak = 0;
        main.post(this::hideOverlay);
    }

    private boolean lockNow() {
        lockedThisBlock = true;
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminReceiver.class);
        if (dpm != null && dpm.isAdminActive(admin)) {
            try {
                dpm.lockNow();
                endBlock();
                return true;
            } catch (Exception ignored) {}
        }
        return false; // no permission: keep the dark screen instead
    }

    // ---- overlay ----

    private void showOverlay(ProximityJudge.Result r) {
        if (overlay != null || !blocked) return;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            setStatus("Can't darken screen: allow 'Display over other apps'");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.BLACK);
        int pad = dp(32);
        box.setPadding(pad, pad, pad, pad);
        TextView icon = text("👀", 64, Color.WHITE);
        TextView title = text("Too close!", 34, Color.WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        TextView msg = text("Hold the phone farther from your eyes.\nThe screen comes back when you move back.", 18, 0xFFCFD8DC);
        overlayDetail = text("", 16, 0xFF80CBC4);
        box.addView(icon);
        box.addView(title);
        box.addView(msg);
        box.addView(overlayDetail);
        box.setOnTouchListener((v, e) -> true); // swallow touches
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.CENTER;
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(box, lp);
            overlay = box;
            setDetail(r);
        } catch (Exception e) {
            setStatus("Can't darken screen: " + e.getMessage());
        }
        if (store.pauseMedia) grabAudio();
    }

    private void updateOverlay(ProximityJudge.Result r) { main.post(() -> setDetail(r)); }

    private void setDetail(ProximityJudge.Result r) {
        if (overlayDetail == null) return;
        ProximityJudge.Seen s = r.worst;
        if (s == null) { overlayDetail.setText(""); return; }
        overlayDetail.setText("\n" + (s.label != null ? s.label + " · " : "") + "now " + Distance.format(s.feet)
                + "\nsafe distance: " + Distance.format(s.limit));
    }

    private void hideOverlay() {
        if (overlay != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(overlay); } catch (Exception ignored) {}
            overlay = null;
            overlayDetail = null;
        }
        releaseAudio();
    }

    /** Asking for audio focus makes YouTube, Netflix and most players pause; they resume after. */
    private void grabAudio() {
        if (Build.VERSION.SDK_INT < 26 || focusReq != null) return;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                .setOnAudioFocusChangeListener(c -> {}).build();
        am.requestAudioFocus(focusReq);
    }

    private void releaseAudio() {
        if (Build.VERSION.SDK_INT < 26 || focusReq == null) return;
        ((AudioManager) getSystemService(AUDIO_SERVICE)).abandonAudioFocusRequest(focusReq);
        focusReq = null;
    }

    // ---- helpers ----

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(8));
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void setStatus(String s) {
        status = s;
        main.post(() -> {
            try { getSystemService(NotificationManager.class).notify(NOTE_ID, note(s)); } catch (Exception ignored) {}
        });
    }

    private Notification note(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("EyeGuard is on")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }

    /** View of a frame with an extra rotation applied, built from the same camera image. */
    private static final class YuvSource0 extends com.eyeguard.app.vision.ImageSource {
        private final YuvSource src;
        private final int rot, w, h;
        YuvSource0(YuvSource src, int rot) {
            this.src = src;
            this.rot = rot;
            boolean swap = rot == 90 || rot == 270;
            w = swap ? src.height() : src.width();
            h = swap ? src.width() : src.height();
        }
        @Override public int width() { return w; }
        @Override public int height() { return h; }
        @Override public int rgb(int x, int y) {
            int sw = src.width(), sh = src.height();
            switch (rot) {
                case 90: return src.rgb(y, sh - 1 - x);
                case 270: return src.rgb(sw - 1 - y, x);
                default: return src.rgb(x, y);
            }
        }
    }
}
