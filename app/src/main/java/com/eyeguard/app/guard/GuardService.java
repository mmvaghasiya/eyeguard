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
import android.graphics.Typeface;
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
import com.eyeguard.app.data.Rules;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs in the background (over YouTube, games, chat apps...) and watches the front camera. When a
 * protected face comes closer than its limit the screen is covered and/or the phone is locked; it also
 * gives timed eye breaks and blocks the screen if the camera is covered.
 */
public final class GuardService extends Service implements FrontCamera.Listener {
    public static final String ACTION_PAUSE = "pause", ACTION_RESUME = "resume";
    /** Parent pause with PIN (from a warning, the notification or the home screen), and "resume now". */
    public static final String ACTION_ASK_PAUSE = "askPause", ACTION_RESUME_NOW = "resumeNow";
    /** Minimum importance: no icon in the status bar, folded at the bottom of the notification list. */
    private static final String CHANNEL = "guard_quiet";
    private static final int NOTE_ID = 7;
    private static final int NONE = 0, CLOSE = 1, LOST = 2, COVERED = 3, BREAK = 4;
    // frame intervals [speed][no face, face far, face near, blocked]
    private static final long[][] INTERVALS = {{650, 450, 220, 180}, {420, 300, 150, 130}, {250, 200, 110, 100}};

    private static volatile boolean running;
    private static volatile String status = "";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ProximityJudge judge = new ProximityJudge();
    private final FaceEngine.ScanState scan = new FaceEngine.ScanState();
    private FrontCamera camera;
    private FaceEngine engine;
    private Store store;
    private volatile boolean paused, screenOn = true;
    private int failures;

    // decision state (camera thread)
    private int state = NONE;
    private Rules blockRules;
    private String blockWho;
    private long blockStart, lastCloseAt, lastNearAt, lastFaceAt, coveredSince, breakEnd, cameraStartedAt;
    private volatile long lastFrameAt;
    private double lightEma = -1;
    private volatile float darkness;
    private volatile int session;
    private volatile boolean resetJudge;
    private int closeStreak, safeStreak, nearFrames;
    private boolean lockedThisBlock;
    private Rules lastNearRules;
    private String lastNearWho;
    // written by the camera thread, read by the main thread (screen time): must be thread-safe
    private final Map<String, Long> watchMs = new java.util.concurrent.ConcurrentHashMap<>(),
            lastSeenAt = new java.util.concurrent.ConcurrentHashMap<>();

    // overlay (main thread)
    private View overlay;
    private TextView overlayIcon, overlayTitle, overlayMsg, overlayDetail;
    private AudioFocusRequest focusReq;
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private long lastAlertAt;

    public static boolean isRunning() { return running; }
    public static String status() { return status; }

    public static void start(Context c) {
        Intent i = new Intent(c, GuardService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    public static void stop(Context c) { c.stopService(new Intent(c, GuardService.class)); }

    public static void send(Context c, String action) {
        if (!running) return;
        try { c.startService(new Intent(c, GuardService.class).setAction(action)); } catch (Exception ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        store = Store.get(this);
        com.eyeguard.app.L.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            try { nm.deleteNotificationChannel("guard"); } catch (Exception ignored) {}
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Eye protection", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(NOTE_ID, note("Protecting eyes"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            else startForeground(NOTE_ID, note("Protecting eyes"));
        } catch (Exception e) {
            status = "Could not start: open Eye Safe Kids and tap Start";
            askToRestart(this);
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
        try {
            tts = new android.speech.tts.TextToSpeech(this, st -> ttsReady = st == android.speech.tts.TextToSpeech.SUCCESS);
        } catch (Exception ignored) {}
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenReceiver, f);
        screenOn = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
        startCoverSensors();
        startCamWatch();
        // never leave the phone muted (e.g. if protection was stopped while a warning was showing)
        if (getSharedPreferences("eyeguard", MODE_PRIVATE).getBoolean("mutedByUs", false)) {
            try { ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); } catch (Exception ignored) {}
            getSharedPreferences("eyeguard", MODE_PRIVATE).edit().putBoolean("mutedByUs", false).apply();
        }
        com.eyeguard.app.UpdateJob.schedule(this);
        fg = new ForegroundApp(this);
        lock = new AppLock(this, store);
        timeRules = new TimeRules(this, store);
        timeRules.askPause = this::askPause;
        updateCamera();
        main.post(poll);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        if (ACTION_PAUSE.equals(a)) { paused = true; updateCamera(); }
        else if (ACTION_RESUME.equals(a)) { paused = false; updateCamera(); }
        else if (ACTION_ASK_PAUSE.equals(a)) main.post(this::askPause);
        else if (ACTION_RESUME_NOW.equals(a)) main.post(() -> {
            store.pausedUntil = 0;
            store.pausedPkg = "";
            store.save();
            status = "";
            updateCamera();
        });
        else if (a == null) {
            // Started again while Eye Safe Kids is on screen: renew the foreground start so Android
            // gives the camera back, and restart the camera if it had been refused.
            try {
                if (Build.VERSION.SDK_INT >= 30) startForeground(NOTE_ID, note(status.isEmpty() ? "Protecting eyes" : status), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            } catch (Exception ignored) {}
            if (failures > 0 && camera != null) { failures = 0; session++; if (camera.isRunning()) camera.stop(); }
            main.post(this::updateCamera);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        status = "";
        main.removeCallbacksAndMessages(null);
        if (camera != null) camera.stop();
        try { unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        if (sensors != null) try { sensors.unregisterListener(coverSensors); } catch (Exception ignored) {}
        stopCamWatch();
        hideOverlay();
        gentleUntil = 0;
        hideGentle();
        if (tts != null) try { tts.shutdown(); } catch (Exception ignored) {}
        if (store != null) store.stats.flush();
        super.onDestroy();
    }

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            main.removeCallbacks(poll);
            // Lock, screen off and unlock always start fresh: no warning left on screen, camera restarted.
            resetAll();
            if (!screenOn && lock != null) lock.relockAll();   // locked phone: every locked app asks again
            if (!screenOn && timeRules != null) timeRules.pause();
            if (screenOn) main.post(poll);
        }
    };

    // ------------------------------------------------------------------ when the camera runs
    // Battery: the camera runs only while the screen is on, one of the chosen apps is in front, and
    // (with spot checks) only for a few seconds every N seconds. A face near the limit switches to
    // continuous checking until it has been safe for a while.
    private static final long CHECK_WINDOW_MS = 4000, STAY_ON_MS = 20000;
    private ForegroundApp fg;
    private String fgPkg = "";
    private volatile long checkUntil, nextCheckAt, stayOnUntil;
    private boolean appWasOk;
    private int safeFramesThisCheck;
    private final java.util.Random rnd = new java.util.Random();

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                watchdog();
                long t = SystemClock.elapsedRealtime();
                if (t - lastAutoApps > AutoApps.CHECK_EVERY_MS && ForegroundApp.allowed(GuardService.this)) {
                    lastAutoApps = t;
                    AutoApps.check(GuardService.this, store);
                }
                if (t - lastWeekly > 15 * 60 * 1000L) { lastWeekly = t; WeeklySummary.maybeSend(GuardService.this, store); }
                if (t - lastCloud > 30_000L) {   // licence and parent's changes (child phones: every ~2 min)
                    lastCloud = t;
                    com.eyeguard.app.data.Cloud.maybeSync(GuardService.this, com.eyeguard.app.data.Cloud.gap(GuardService.this), null);
                }
                updateCamera();
            } catch (Throwable t) {
                com.eyeguard.app.data.ErrorLog.record("protection loop", t);
                resetAll();   // never leave the phone stuck behind a warning
            }
            if (screenOn) main.postDelayed(this, store.appLockOn ? 350 : 1000);   // App Lock reacts at once
        }
    };

    /** Stops everything and clears any warning; the next poll starts again cleanly if it should. */
    private void resetAll() {
        session++;
        gentleUntil = 0;
        hideGentle();
        if (camera != null && camera.isRunning()) camera.stop();
        if (state != NONE) endBlock(SystemClock.elapsedRealtime());
        state = NONE;
        hideOverlay();
        resetJudge = true;
        closeStreak = safeStreak = nearFrames = 0;
        lastNearRules = null;
        coveredSince = 0;
        appWasOk = false;
        if (fg != null) fg.reset();
    }

    /**
     * A warning may only stay on screen while the camera is really checking. If pictures stop
     * arriving (camera busy, frozen, stopped), the warning is removed and the camera restarted.
     */
    private void watchdog() {
        long now = SystemClock.elapsedRealtime();
        boolean stale = now - lastFrameAt > 5000;
        // The "move back" countdown never stays on its own: it is removed if it was cancelled (a late
        // message from the camera could show it again), or if no picture has counted it down for 2 s.
        if (gentleView != null && (gentleUntil == 0 || now > gentleUntil + 2000)) {
            if (gentleUntil != 0) com.eyeguard.app.data.ErrorLog.record("gentle warning", new IllegalStateException("countdown stalled, removed"));
            gentleUntil = 0;
            hideGentle();
        }
        if ((overlay != null || state != NONE || gentleView != null) && (stale || camera == null || !camera.isRunning())) resetAll();
        else if (camera != null && camera.isRunning() && now - cameraStartedAt > 8000 && stale) resetAll();
    }

    private boolean usageMissing;

    /** True only while one of the chosen apps is in front (or when the parent chose "every app"). */
    private AppLock lock;
    private long lastWeekly, lastCloud;
    private long lastAutoApps = -AutoApps.CHECK_EVERY_MS + 60_000L;   // first check a minute after start
    private volatile boolean lockUp;

    /** Apps on screen now (split screen, pop-up window, picture-in-picture): the one in front first. */
    private java.util.List<String> onScreen = java.util.Collections.emptyList();
    /** The chosen app that is on screen ("" if none), even when it is only half the screen or a small window. */
    private String watchedPkg = "";
    /** More than one app on screen: content is smaller, children lean in more. */
    private boolean multiWindow;

    private boolean appOk() {
        usageMissing = false;
        boolean allowed = ForegroundApp.allowed(this);
        boolean need = allowed && (store.onlyChosenApps || store.appLockOn || store.timeRulesOn());
        onScreen = need ? fg.visible() : java.util.Collections.<String>emptyList();
        fgPkg = onScreen.isEmpty() ? "" : onScreen.get(0);
        watchedPkg = "";
        for (String p : onScreen) if (store.apps.contains(p)) { watchedPkg = p; break; }
        int real = 0;
        for (String p : onScreen) if (!p.contains("launcher") && !p.equals(getPackageName())) real++;
        multiWindow = real > 1;
        // Home screen in front: no app is open, nothing to protect (in every mode).
        if (allowed && (need ? fg.homeInFrontNow() : fg.homeInFront())) return false;
        if (!store.onlyChosenApps) return true;
        if (!allowed) { usageMissing = true; return false; }   // can't tell: stay off
        // Protect whenever a chosen app is anywhere on screen: the eyes are on the same screen even if
        // the parent's map or a chat fills the other half.
        return !watchedPkg.isEmpty();
    }

    /** The app App Lock should judge: a locked app anywhere on screen comes first. */
    private String lockTarget() {
        if (lock == null || !store.appLockOn) return fgPkg;
        for (String p : onScreen) if (store.lockedApps.contains(p)) return p;
        return fgPkg;
    }

    private final Map<String, String> appNames = new HashMap<>();

    /** App label, cached (asked about once a second for the status line). */
    private String appName(String pkg) {
        String n = appNames.get(pkg);
        if (n != null) return n;
        try { n = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { n = pkg; }
        if (appNames.size() > 200) appNames.clear();
        appNames.put(pkg, n);
        return n;
    }

    private long nextGap() {
        long base = store.checkEverySec * 1000L;
        base = Math.round(base * (1 + darkness));   // darker room: checks less often (up to half as often)
        return (long) (base * (0.7 + 0.6 * rnd.nextDouble()));   // a little random, so children can't time it
    }

    /** Decides, about once a second, whether the camera should be running right now. */
    private void updateCamera() {
        if (camera == null) return;
        long now = SystemClock.elapsedRealtime();
        boolean licensed = com.eyeguard.app.data.License.allowed(this);
        // Paused by a parent (PIN) for a while: no eye warnings, bedtime or screen time; App Lock stays on.
        boolean pauseActive = store.pausedUntil > System.currentTimeMillis();
        boolean userPause = (pauseActive && store.pausedPkg.isEmpty())
                || (pauseUi != null && pauseUi.showing());   // parent is typing the PIN: no new warnings meanwhile
        if (store.pausedUntil > 0 && store.pausedUntil <= System.currentTimeMillis()) { store.pausedUntil = 0; store.pausedPkg = ""; store.save(); status = ""; }   // pause over
        boolean base = screenOn && !paused && licensed && !userPause;
        boolean app = base && appOk();
        // Paused for one app only: that app is not protected while it is on screen; other apps are.
        boolean appPause = pauseActive && !store.pausedPkg.isEmpty() && onScreen.contains(store.pausedPkg);
        if (appPause) {
            boolean other = false;
            for (String p : onScreen) if (!p.equals(store.pausedPkg) && store.apps.contains(p)) other = true;
            if (!other) app = false;
        }
        // App Lock comes first: a locked app is covered at once, and eye checks pause meanwhile.
        lockUp = screenOn && !paused && lock != null && lock.onForeground(lockTarget());
        // Bedtime and daily screen time (after App Lock): a "time's up" screen also pauses eye checks.
        if (userPause && timeRules != null) timeRules.hide();
        boolean timeUp = !lockUp && !userPause && !appPause && screenOn && !paused && timeRules != null && licensed
                && store.timeRulesOn() && timeRules.tick(onScreen, this::currentUser, parentInFront());
        if (!store.timeRulesOn() && timeRules != null) timeRules.hide();
        if (timeUp) {
            if (state != NONE) endBlock(now);
            hideOverlay();
            app = false;
        }
        if (lockUp) {
            if (state != NONE) endBlock(now);
            hideOverlay();
            app = false;
        }
        if (app && !appWasOk) { checkUntil = now + CHECK_WINDOW_MS; nextCheckAt = 0; }   // chosen app just opened: check at once
        appWasOk = app;
        boolean spot = store.checkEverySec > 0;
        if (app && spot && checkUntil < now && nextCheckAt > 0 && now >= nextCheckAt) checkUntil = now + CHECK_WINDOW_MS;
        boolean want = (app && (!spot || now < checkUntil || now < stayOnUntil || state != NONE))
                || (screenOn && !paused && lock != null && lock.wantsCamera());
        // Calls: parents can switch warnings off during calls. Either way, a phone held at the ear
        // (call on, proximity sensor covered) is never judged: the screen is off and the cheek is not a face.
        int call = callMode();
        boolean callPause = call != 0 && (!store.protectInCalls || (hasProx && proxNear));
        if (callPause && !lockUp) want = false;
        // Another app (a video call, the camera app) is using the front camera: Android gives it to that
        // app, so wait quietly and start again the moment it is free. Never try to take it back.
        boolean otherCam = !camera.isRunning() && frontBusy;
        if (otherCam) want = false;

        if (screenOn && !paused && !licensed) setStatus("Free trial ended · open Eye Safe Kids to choose a plan");
        if (want && !camera.isRunning()) {
            session++;
            cameraStartedAt = now;
            lastFrameAt = now;
            resetJudge = true;
            safeFramesThisCheck = 0;
            camera.intervalMs = INTERVALS[store.speed][0];
            camera.start();
            com.eyeguard.app.Updater.maybeCheck(this);
            setStatus(!store.anythingProtected() ? "Nobody is switched on: add a child or turn on 'Everyone else'"
                    : store.onlyChosenApps ? com.eyeguard.app.L.f("Protecting eyes in %s", appName(watchedPkg.isEmpty() ? fgPkg : watchedPkg)) : "Protecting eyes");
        } else if (!want && camera.isRunning()) {
            session++;
            camera.stop();
            endBlock(now);
            store.stats.flush();
            if (app && spot) nextCheckAt = now + nextGap();
        }
        if (!want) {
            if (state != NONE) endBlock(now);
            hideOverlay();
            if (gentleUntil > 0) { gentleUntil = 0; hideGentle(); }
            if (paused) setStatus("Paused while Eye Safe Kids's camera screen is open");
            else if (userPause && store.pausedUntil > 0) setStatus(com.eyeguard.app.L.f("Paused by a parent until %s", untilText(store.pausedUntil)));
            else if (appPause) setStatus(com.eyeguard.app.L.f("Paused in %1$s until %2$s", appName(store.pausedPkg), untilText(store.pausedUntil)));
            else if (screenOn && callPause) setStatus("Paused during the call");
            else if (screenOn && otherCam) setStatus("Waiting · another app is using the camera (video call or camera)");
            else if (!screenOn) setStatus("Sleeping (screen off)");
            else if (licensed && usageMissing) setStatus("Waiting · allow 'Usage access' in Eye Safe Kids to start");
            else if (licensed && !app) setStatus("Waiting · works only in the apps you chose");
            else if (licensed) setStatus(com.eyeguard.app.L.f("Protecting · checks every %s", spotLabel(store.checkEverySec)));
        }
    }

    public static String spotLabel(int sec) {
        if (sec <= 0) return com.eyeguard.app.L.t("Always");
        if (sec < 60) return sec + " s";
        return (sec / 60) + " min";
    }

    /**
     * Protection is on but Android won't give it the camera (it was restarted in the background). One tap
     * on this notification fixes it; it disappears by itself once the camera works again.
     */
    public static void askToRestart(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel("restart", "Protection needs a tap", NotificationManager.IMPORTANCE_HIGH));
            android.app.PendingIntent pi = android.app.PendingIntent.getActivity(c, 7,
                    new Intent(c, com.eyeguard.app.StarterActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "restart") : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(com.eyeguard.app.L.t("Tap to turn eye protection back on"))
                    .setContentText(com.eyeguard.app.L.t("After a restart or update Android needs one tap before the camera can protect again."))
                    .setContentIntent(pi).setAutoCancel(true);
            nm.notify(8, b.build());
        } catch (Exception ignored) {}
    }

    private static void clearRestartNote(Context c) {
        try { ((NotificationManager) c.getSystemService(NOTIFICATION_SERVICE)).cancel(8); } catch (Exception ignored) {}
    }

    @Override
    public void onCameraLost(String why) {
        if (frontBusy || why.contains("another app")) {   // a video call or the camera app took it: not a fault
            setStatus("Waiting · another app is using the camera (video call or camera)");
            endBlock(SystemClock.elapsedRealtime());
            main.postDelayed(this::updateCamera, 3000);
            return;
        }
        failures++;
        if (failures == 2) askToRestart(this);   // camera refused twice: most likely needs one tap
        setStatus("Waiting for camera: " + why);
        endBlock(SystemClock.elapsedRealtime());
        main.postDelayed(this::updateCamera, Math.min(15000, 1500L * failures));
    }

    // ------------------------------------------------------------------ decisions

    @Override
    public void onFrame(YuvSource frame, FrontCamera cam) {
        final int mySession = session;
        if (failures >= 2) clearRestartNote(this);
        if (resetJudge) { resetJudge = false; judge.reset(); }
        failures = 0;
        long now = SystemClock.elapsedRealtime();
        long dt = lastFrameAt == 0 ? 0 : Math.min(1500, now - lastFrameAt);
        lastFrameAt = now;

        boolean covered = store.strict && isCovered(frame);
        if (!store.strict) isBlank(frame);   // keeps the brightness reading up to date
        checkDarkRoom(now);
        // How dark is it, from 0 (normal light) to 1 (very dark)? Measured from the camera picture after the
        // camera's own auto-exposure, smoothed like auto-brightness so it doesn't jump. Everything below
        // adjusts gradually to it: brightening, how sure the app must be, how often it checks.
        lightEma = lightEma < 0 ? lastMean : lightEma * 0.7 + lastMean * 0.3;
        darkness = store.darkMode == 0 ? 0f : (float) Math.max(0, Math.min(1, (65 - lightEma) / 45));
        final boolean dark = darkness > 0.55f;
        Distance.steady = darkness > 0.3f;

        // Dark room: brighten the picture first (like a camera's night mode), so a face lit only by the
        // screen is still found. Tested: very dim faces found clearly, grainy dark pictures give no faces.
        com.eyeguard.app.vision.ImageSource img = lastMean >= 60 ? frame
                : new com.eyeguard.app.vision.GainSource(frame, (float) Math.min(5, 90 / Math.max(8, lastMean)));
        List<Face> faces = engine.scan(img, scan);
        // In a dark room the picture is dim and grainy, and shadows can look like a huge face right at
        // the lens. Only clear, face-shaped detections count there, and a "face" filling most of the
        // picture must be very sure. (Applies to warnings only; the camera keeps looking.)
        if (!faces.isEmpty()) {
            java.util.Iterator<Face> it = faces.iterator();
            int fw = frame.width();
            while (it.hasNext()) {
                Face f = it.next();
                boolean huge = f.width() > fw * 0.7f, big = f.width() > fw * 0.4f;
                // measured: shadows in dark grainy pictures score up to ~0.56 as big "faces"; a real dim face ~0.7+
                if ((dark && (f.score < 0.68f || !f.trusted || (big && f.score < 0.75f)))
                        || (huge && (f.score < 0.9f || !f.trusted))) it.remove();
            }
        }
        if (!faces.isEmpty()) covered = false;   // a face is visible: judge the face instead
        if (!covered) coveredSince = 0; else if (coveredSince == 0) coveredSince = now;
        if (!faces.isEmpty()) lastFaceAt = now;
        watchCameraChoice(cam, faces.isEmpty(), covered, dark);
        ProximityJudge.Result r = judge.judge(faces, img, cam.focalPx, store, engine, now);
        // The camera may have been stopped (home pressed, screen off) while this picture was being
        // checked: then its result is out of date and must not start or keep a warning.
        if (mySession != session || !cam.isRunning()) return;
        if (lockUp) {
            // Lock screen up: only find out who is there (a parent may open it by face).
            for (ProximityJudge.Seen sn : r.seen)
                if (sn.recognised && sn.person != null) { final com.eyeguard.app.data.Person pp = sn.person; main.post(() -> lock.faceSeen(pp)); }
            return;
        }
        if (lock != null && lock.rechecking()) {
            // "My face only" app is open: is it still the parent?
            boolean parent = false, other = false;
            for (ProximityJudge.Seen sn : r.seen) {
                if (sn.ignored && "Not a face".equals(sn.label)) continue;
                if (sn.recognised && sn.person != null && lock.allowedNow(sn.person)) parent = true;
                else if (sn.recognised) other = true;
            }
            final boolean fp = parent, fo = other;
            main.post(() -> lock.recheckSeen(fp, fo));
        }
        if (r.worst != null && r.worstRatio < 1.25f) nearFrames++; else if (!faces.isEmpty()) nearFrames = 0;
        if (r.worst != null && r.worstRatio < 1.25f) { lastNearAt = now; lastNearRules = r.worst.rules; lastNearWho = r.worst.who; }
        if (r.worst != null && r.worstRatio < 1.35f) stayOnUntil = now + STAY_ON_MS;   // near the limit: keep watching
        if (store.checkEverySec > 0 && state == NONE && now > stayOnUntil) {
            // spot check: a few clear frames of a face at a safe distance are enough
            if (!faces.isEmpty() && !r.tooClose) safeFramesThisCheck++;
            if (safeFramesThisCheck >= 3 && checkUntil > now) { checkUntil = now; main.post(this::updateCamera); }
        }

        String breakWho = state == NONE ? trackWatching(r, now, dt) : null;

        switch (state) {
            case NONE:
                if (dark && store.darkMode == 2) { closeStreak = 0; break; }   // parent chose (advanced): no eye checks in the dark
                if (r.tooClose) {
                    closeStreak++;
                    // Dark room (default): be sure first: 4 pictures in a row and clearly (10%) too close.
                    // The darker it is, the surer it must be: 2 pictures in a row in good light, up to 4 and
                    // clearly (up to 10%) inside the limit in a very dark room.
                    int need = 2 + Math.round(2 * darkness);
                    float within = 1f - 0.1f * darkness;
                    boolean sure = (closeStreak >= need && r.worstRatio < within)
                            || (darkness < 0.3f && store.sensitivity >= 2 && r.worstRatio < 0.8f);
                    if (gentleUntil > 0 && !sure) {
                        // countdown already running: keep counting while the face is still too close
                        if (now >= gentleUntil) { gentleUntil = 0; lastGentleAt = now; main.post(this::hideGentle); startBlock(CLOSE, r.worst.rules, r.worst.who, now, r); }
                        else { final int left = (int) ((gentleUntil - now + 999) / 1000); main.post(() -> updateGentle(left)); }
                    } else if (sure) {
                        // Gentle first warning: a 3-second "move back" countdown on a dimmed screen. Moving
                        // back in time cancels it; otherwise the screen goes dark. Not repeated within 2 min.
                        if (store.gentleFirst && now - lastGentleAt > 120_000L) {
                            if (gentleUntil == 0) { gentleUntil = now + 3000; main.post(this::showGentle); }
                            else if (now >= gentleUntil) { gentleUntil = 0; lastGentleAt = now; main.post(this::hideGentle); startBlock(CLOSE, r.worst.rules, r.worst.who, now, r); }
                            else { final int left = (int) ((gentleUntil - now + 999) / 1000); main.post(() -> updateGentle(left)); }
                        } else startBlock(CLOSE, r.worst.rules, r.worst.who, now, r);
                    }
                } else {
                    closeStreak = 0;
                    // moved back in time, or the face left the picture: the countdown stops and goes away
                    if (gentleUntil > 0) { gentleUntil = 0; if (!faces.isEmpty()) lastGentleAt = now; main.post(this::hideGentle); }
                    if (store.strict && faces.isEmpty() && nearFrames >= 2 && lastNearRules != null && now - lastNearAt < 1500) {
                        // A face that was at the edge of "too close" slipped out of view (moved even closer,
                        // or the phone was tilted away from it): keep the eyes protected.
                        startBlock(LOST, lastNearRules, lastNearWho, now, r);
                    } else if (coveredSince > 0 && now - coveredSince > 1200) {
                        startBlock(COVERED, store.everyone, Stats.EVERYONE, now, r);
                    } else if (breakWho != null) {
                        Rules br = rulesOf(breakWho);
                        breakEnd = now + br.breakSec * 1000L;
                        startBlock(BREAK, br, breakWho, now, r);
                    }
                }
                break;
            case CLOSE:
            case LOST: {
                // Screen comes back on the very first picture at a safe distance: no waiting, no hold.
                // While the same single face is still being re-identified, it is measured against the
                // rules of the child the warning is for (not the strictest of everyone saved).
                float ratioNow = r.worstRatio;
                if (r.worst != null && faces.size() == 1 && !r.worst.recognised && blockRules != null && r.worst.feet > 0)
                    ratioNow = r.worst.feet / (blockRules.limitFt * store.sensitivityMargin());
                boolean safeNow = r.worst != null && ratioNow >= 1.02f;
                if (safeNow) { endBlock(now); break; }
                if (r.tooClose) {
                    lastCloseAt = now;
                    safeStreak = 0;
                    if (r.worst != null && r.worst.recognised) { blockRules = r.worst.rules; }
                }
                if (r.tooClose && blockRules != null && !blockRules.blocksScreen() && now - lastAlertAt > 2500) alert(blockRules);
                if (faces.isEmpty() && covered && coveredSince > 0 && now - coveredSince > 1200) switchTo(COVERED);
                else if (faces.isEmpty() && now - lastFaceAt > 1500 && now - lastCloseAt > 1500) endBlock(now); // no face any more: screen back
                else maybeLock(now);
                break;
            }
            case COVERED:
                if (!covered) endBlock(now);
                break;
            case BREAK:
                if (r.tooClose) { switchTo(CLOSE); blockRules = r.worst.rules; }
                else if (now >= breakEnd) endBlock(now);
                break;
        }
        if (state != NONE) main.post(() -> updateOverlay(r));

        long[] iv = INTERVALS[Math.max(0, Math.min(2, store.speed))];
        if (state != NONE) cam.intervalMs = iv[3];
        else if (r.worstRatio < 1.6f) cam.intervalMs = iv[2];
        else if (!faces.isEmpty()) cam.intervalMs = iv[1];
        // Nobody in view for a while (phone on a table, in a pocket with screen on): check less often.
        else if (now - lastFaceAt > 20000) cam.intervalMs = Math.min(1200, iv[0] * 2);
        else cam.intervalMs = iv[0];
        if (!faces.isEmpty()) {
            ProximityJudge.Seen near = r.worst;
            lastViewerRules = near != null && near.rules != null ? near.rules : store.everyone;
            lastViewerAt = now;
        }
    }

    /** Adds watching time for recognised people and returns who is due an eye break (or null). */
    private String trackWatching(ProximityJudge.Result r, long now, long dt) {
        String due = null;
        for (ProximityJudge.Seen s : r.seen) {
            if (s.who == null || s.rules == null || !s.recognised) continue;
            Long last = lastSeenAt.get(s.who);
            // a natural break of 3+ minutes counts as an eye break
            if (last != null && now - last > 180000) watchMs.remove(s.who);
            lastSeenAt.put(s.who, now);
            long w = (watchMs.containsKey(s.who) ? watchMs.get(s.who) : 0) + dt;
            watchMs.put(s.who, w);
            store.stats.watchingMs(s.who, dt);
            if (s.rules.breakEveryMin > 0 && w >= s.rules.breakEveryMin * 60000L) {
                watchMs.put(s.who, 0L);
                due = s.who;
            }
        }
        return due;
    }

    // ------------------------------------------------------------------ foldables: the right front camera
    private int framesWithoutFace;

    /**
     * Phones with two front cameras (foldables: cover screen and inner screen): if the camera has not seen
     * a face for a long time while a chosen app is on screen in normal light, it is probably the camera on
     * the other screen, so try the next one. Once a camera sees a face it is remembered for that screen.
     */
    private void watchCameraChoice(FrontCamera cam, boolean noFace, boolean covered, boolean dark) {
        if (!noFace) {
            if (framesWithoutFace > 0 || !cam.confirmed()) cam.faceSeen();
            framesWithoutFace = 0;
            return;
        }
        if (covered || dark || watchedPkg.isEmpty() && store.onlyChosenApps) return;
        framesWithoutFace++;
        int limit = cam.confirmed() ? 1200 : 150;   // unconfirmed: switch soon; confirmed: only after a long time
        if (framesWithoutFace >= limit && cam.frontCount() > 1) {
            framesWithoutFace = 0;
            android.util.Log.i("EyeSafeKids", "No face for a long time: trying the other front camera");
            main.post(cam::tryNextCamera);
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        // folded / unfolded, or moved to another screen: use the front camera of the screen now in use
        if (camera != null) main.post(() -> { framesWithoutFace = 0; camera.screenChanged(); });
    }

    // ------------------------------------------------------------------ who is using the phone (for screen time)
    private TimeRules timeRules;

    /** The child recognised most recently (10 min), or the only child, or "everyone else". */
    private String currentUser() {
        long now = SystemClock.elapsedRealtime();
        String best = null;
        long bestAt = 0;
        for (Map.Entry<String, Long> e : lastSeenAt.entrySet()) {
            com.eyeguard.app.data.Person p = store.find(e.getKey());
            if (p == null || p.parent) continue;
            if (now - e.getValue() < 10 * 60_000L && e.getValue() > bestAt) { best = p.id; bestAt = e.getValue(); }
        }
        if (best != null) return best;
        String only = null;
        int kids = 0;
        for (com.eyeguard.app.data.Person p : store.people) if (!p.parent) { kids++; only = p.id; }
        return kids == 1 ? only : Stats.EVERYONE;
    }

    /** A parent was recognised in the last 3 minutes and more recently than any child: no limits for them. */
    private boolean parentInFront() {
        long now = SystemClock.elapsedRealtime(), parentAt = 0, childAt = 0;
        for (Map.Entry<String, Long> e : lastSeenAt.entrySet()) {
            com.eyeguard.app.data.Person p = store.find(e.getKey());
            if (p == null) continue;
            if (p.parent) parentAt = Math.max(parentAt, e.getValue()); else childAt = Math.max(childAt, e.getValue());
        }
        return parentAt > 0 && now - parentAt < 3 * 60_000L && parentAt >= childAt;
    }

    private Rules rulesOf(String who) {
        com.eyeguard.app.data.Person p = store.find(who);
        return p != null ? p.rules : store.everyone;
    }

    // ------------------------------------------------------------------ gentle first warning
    private volatile long gentleUntil, lastGentleAt;
    private View gentleView;
    private TextView gentleCount;

    private void showGentle() {
        if (gentleUntil == 0 || gentleView != null || !Settings.canDrawOverlays(this)) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xAA000000);   // dimmed, video still visible behind
        box.addView(text("✋", 56, Color.WHITE));
        box.addView(text(com.eyeguard.app.L.t("Please move the phone back"), 26, Color.WHITE));
        if (multiWindow) box.addView(text(com.eyeguard.app.L.t("Tip: make the video full screen instead of moving closer"), 15, 0xFFB8CCCF));
        gentleCount = text("3", 64, 0xFF8FE3CF);
        box.addView(gentleCount);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(box, lp); gentleView = box; } catch (Exception ignored) {}
    }

    private void updateGentle(int left) {
        if (gentleUntil == 0) { hideGentle(); return; }   // cancelled meanwhile
        if (gentleView == null) showGentle();
        if (gentleCount != null) gentleCount.setText(String.valueOf(Math.max(1, left)));
    }

    private void hideGentle() {
        if (gentleView != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(gentleView); } catch (Exception ignored) {}
        }
        gentleView = null;
        gentleCount = null;
    }

    // ------------------------------------------------------------------ dark room reminder
    private double lastMean = 128, lastSd = 50, lastGrad = 99;
    private long darkSince, lastDarkTip, lastViewerAt;
    private Rules lastViewerRules;
    private View darkBanner;

    private void checkDarkRoom(long now) {
        boolean someone = now - lastViewerAt < 2000 && lastViewerRules != null && lastViewerRules.darkRoom;
        boolean dark = lastMean < 38 && lastSd >= 6; // dim picture that still shows a face = dark room, screen lighting the face
        if (!someone || !dark || state != NONE) { darkSince = 0; return; }
        if (darkSince == 0) darkSince = now;
        if (now - darkSince > 8000 && now - lastDarkTip > 10 * 60 * 1000L) {
            lastDarkTip = now;
            main.post(this::showDarkBanner);
        }
    }

    private void showDarkBanner() {
        if (darkBanner != null || !Settings.canDrawOverlays(this)) return;
        TextView t = text("\uD83D\uDCA1  " + com.eyeguard.app.L.t("It's dark here. Please switch on a light to protect your eyes."), 16, Color.WHITE);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xEE0E7C66);
        bg.setCornerRadius(dp(18));
        t.setBackground(bg);
        t.setPadding(dp(18), dp(14), dp(18), dp(14));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.y = dp(40);
        lp.horizontalMargin = 0.04f;
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(t, lp);
            darkBanner = t;
            main.postDelayed(() -> {
                try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(t); } catch (Exception ignored) {}
                darkBanner = null;
            }, 7000);
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ calls and other camera users
    private volatile boolean frontBusy;
    private final java.util.Set<String> frontIds = new java.util.HashSet<>();

    private final android.hardware.camera2.CameraManager.AvailabilityCallback camWatch =
            new android.hardware.camera2.CameraManager.AvailabilityCallback() {
        @Override public void onCameraUnavailable(String id) {
            if (frontIds.contains(id)) frontBusy = true;
        }
        @Override public void onCameraAvailable(String id) {
            if (frontIds.contains(id)) { frontBusy = false; main.post(GuardService.this::updateCamera); }
        }
    };

    private void startCamWatch() {
        try {
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);
                if (f != null && f == android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT) frontIds.add(id);
            }
            cm.registerAvailabilityCallback(camWatch, main);
        } catch (Exception ignored) {}
    }

    private void stopCamWatch() {
        try { ((android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE)).unregisterAvailabilityCallback(camWatch); }
        catch (Exception ignored) {}
    }

    /** 0 = no call, 1 = phone call, 2 = video/voice call in an app (WhatsApp, Meet, Zoom...). */
    private int callMode() {
        try {
            int m = ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).getMode();
            if (m == android.media.AudioManager.MODE_IN_CALL || m == 5 /* MODE_CALL_SCREENING */) return 1;
            if (m == android.media.AudioManager.MODE_IN_COMMUNICATION) return 2;
        } catch (Exception ignored) {}
        return 0;
    }

    // ------------------------------------------------------------------ covered camera vs dark room
    // A black camera picture alone cannot tell "lens covered" from "dark room", so the covered check
    // also asks the phone's own sensors, which sit next to the front camera:
    //  - proximity sensor says something is right on top of it (finger, hand, palm), or
    //  - the light sensor says the room is lit while the camera sees black (tape or sticker on the lens).
    // In a dark room the light sensor reads dark and the proximity sensor reads far: not covered.
    private android.hardware.SensorManager sensors;
    private boolean hasProx, hasLight;
    private volatile boolean proxNear;
    private volatile float lux = -1;
    private long brightAt;

    private final android.hardware.SensorEventListener coverSensors = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) {
            if (e.sensor.getType() == android.hardware.Sensor.TYPE_PROXIMITY)
                proxNear = e.values[0] < Math.min(3f, e.sensor.getMaximumRange() * 0.5f);
            else if (e.sensor.getType() == android.hardware.Sensor.TYPE_LIGHT) lux = e.values[0];
        }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) {}
    };

    private void startCoverSensors() {
        try {
            sensors = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
            android.hardware.Sensor p = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_PROXIMITY);
            android.hardware.Sensor l = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT);
            if (p != null) hasProx = sensors.registerListener(coverSensors, p, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
            if (l != null) hasLight = sensors.registerListener(coverSensors, l, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Exception ignored) {}
    }

    /** True when the camera is really blocked, not just in a dark room. */
    private boolean isCovered(YuvSource f) {
        boolean blank = isBlank(f);
        long now = SystemClock.elapsedRealtime();
        if (lastMean >= 45) brightAt = now;
        if (!blank) return false;
        if (hasProx && proxNear) return true;                 // finger, hand or object right on top of the phone
        // Hand, cloth, toy, tape...: the camera sees a plain or blurred close-up while the room is lit.
        // (Only in the apps you chose, and only when no face is in view.)
        if (hasLight && lux >= 0) return lux >= 15;
        if (hasProx) return false;                            // no light sensor: trust the proximity sensor only
        return state == COVERED || now - brightAt < 1500;     // no sensors: only a sudden switch to a blank picture
    }

    /** True when the picture is nearly uniform: finger, tape or sticker on the lens, a dark room, or camera off. */
    private boolean isBlank(YuvSource f) {
        int w = f.width(), h = f.height();
        double sum = 0, sq = 0;
        int n = 0;
        for (int j = 1; j <= 24; j++)
            for (int i = 1; i <= 18; i++) {
                int c = f.rgb(i * (w - 1) / 19, j * (h - 1) / 25);
                int y = (((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 150 + (c & 255) * 29) >> 8;
                sum += y;
                sq += y * y;
                n++;
            }
        double mean = sum / n, sd = Math.sqrt(Math.max(0, sq / n - mean * mean));
        // fine detail: an object pressed near the lens is smooth and out of focus
        double gs = 0;
        int gn = 0;
        for (int j = h / 4; j < h * 3 / 4; j += 6)
            for (int i = w / 4; i < w * 3 / 4 - 3; i += 6) {
                int a = f.rgb(i, j), b = f.rgb(i + 3, j);
                gs += Math.abs(((a >> 8) & 255) - ((b >> 8) & 255));
                gn++;
            }
        lastGrad = gn == 0 ? 99 : gs / gn;
        lastMean = mean;
        lastSd = sd;
        return (sd < 6 && mean < 70) || sd < 2.5 || (sd < 14 && mean < 95 && lastGrad < 3.0);
    }

    private void startBlock(int reason, Rules rules, String who, long now, ProximityJudge.Result r) {
        state = reason;
        blockRules = rules;
        blockWho = who;
        blockStart = now;
        lastCloseAt = now;
        safeStreak = 0;
        closeStreak = 0;
        lockedThisBlock = false;
        if ((reason == CLOSE || reason == LOST) && who != null) store.stats.tooClose(who);
        if ((reason == CLOSE || reason == LOST) && rules != null && rules.action == Rules.LOCK && lockNow()) return;
        if ((reason == CLOSE || reason == LOST) && rules != null && !rules.blocksScreen()) { alert(rules); return; }
        final int rs = reason;
        final boolean pause = rules == null || rules.pauseMedia || reason == COVERED;
        main.post(() -> showOverlay(rs, pause, r));
    }

    /** Warning without covering the screen: beep, spoken message, or nothing (just counted). */
    private void alert(Rules rules) {
        lastAlertAt = SystemClock.elapsedRealtime();
        if (rules.action == Rules.SOUND) {
            try {
                android.media.ToneGenerator tg = new android.media.ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
                tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 450);
                main.postDelayed(tg::release, 800);
            } catch (Exception ignored) {}
        } else if (rules.action == Rules.VOICE && tts != null && ttsReady) {
            tts.speak(com.eyeguard.app.L.t("Too close! Please hold the phone farther away."), android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "eyeguard");
        }
    }

    private void switchTo(int reason) {
        state = reason;
        main.post(() -> setOverlayText(reason));
    }

    private void maybeLock(long now) {
        if (blockRules != null && blockRules.action == Rules.DARK_THEN_LOCK && !lockedThisBlock
                && now - blockStart > blockRules.lockDelaySec * 1000L) lockNow();
    }

    private void endBlock(long now) {
        if (state == NONE) return;
        if (blockWho != null && blockStart > 0) store.stats.blockedMs(blockWho, now - blockStart);
        state = NONE;
        closeStreak = 0;
        safeStreak = 0;
        main.post(this::hideOverlay);
    }

    private boolean lockNow() {
        lockedThisBlock = true;
        if (TamperGuard.lockScreen()) { endBlock(SystemClock.elapsedRealtime()); return true; }
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, AdminReceiver.class);
        if (dpm != null && dpm.isAdminActive(admin)) {
            try {
                dpm.lockNow();
                endBlock(SystemClock.elapsedRealtime());
                return true;
            } catch (Exception ignored) {}
        }
        return false; // no permission: the dark screen stays instead
    }

    // ------------------------------------------------------------------ overlay

    private void showOverlay(int reason, boolean pauseMedia, ProximityJudge.Result r) {
        if (state == NONE || camera == null || !camera.isRunning()
                || SystemClock.elapsedRealtime() - lastFrameAt > 4000) { state = NONE; return; }
        if (overlay == null) {
            if (!Settings.canDrawOverlays(this)) {
                setStatus("Can't darken the screen: allow 'Display over other apps'");
                return;
            }
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            // In a dark room a black screen leaves the face unlit, so the camera can't see the child
            // move back. A soft grey screen lights the face a little and still blocks the video.
            box.setBackgroundColor(darkness > 0.5f ? 0xFF5A5A5A : Color.BLACK);
            int pad = dp(32);
            box.setPadding(pad, pad, pad, pad);
            overlayIcon = text("", 64, Color.WHITE);
            overlayTitle = text("", 32, Color.WHITE);
            overlayTitle.setTypeface(Typeface.DEFAULT_BOLD);
            overlayMsg = text("", 18, 0xFFCFD8DC);
            overlayDetail = text("", 16, 0xFF80CBC4);
            box.addView(overlayIcon);
            box.addView(overlayTitle);
            box.addView(overlayMsg);
            box.addView(overlayDetail);
            if (store.hasPin()) box.addView(pauseLink());
            box.setOnTouchListener((v, e) -> true); // swallow all touches
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE);
            lp.gravity = Gravity.CENTER;
            if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            // Like face unlock at night: in a dark room the warning screen lights the face a little
            // (soft grey, brighter screen) so the camera sees the child move back and clears it fast.
            if (darkness > 0.5f) lp.screenBrightness = 0.55f;
            try {
                ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(box, lp);
                overlay = box;
            } catch (Exception e) {
                setStatus("Can't darken the screen: " + e.getMessage());
                return;
            }
        }
        setOverlayText(reason);
        updateOverlay(r);
        if (pauseMedia) grabAudio();
    }

    private void setOverlayText(int reason) {
        if (overlay == null) return;
        if (reason == COVERED) {
            overlayIcon.setText("🙈");
            overlayTitle.setText(com.eyeguard.app.L.t("Camera covered"));
            overlayMsg.setText(com.eyeguard.app.L.t("Eye Safe Kids needs to see the front camera.\nUncover it to use the phone."));
        } else if (reason == BREAK) {
            overlayIcon.setText("🌳");
            overlayTitle.setText(com.eyeguard.app.L.t("Eye break!"));
            overlayMsg.setText(com.eyeguard.app.L.t("Look at something far away\n(out of a window, across the room)."));
        } else {
            overlayIcon.setText("👀");
            overlayTitle.setText(com.eyeguard.app.L.t("Too close!"));
            overlayMsg.setText(com.eyeguard.app.L.t("Hold the phone farther from your eyes.\nThe screen comes back as soon as you move back.")
                    + (multiWindow ? "\n\n" + com.eyeguard.app.L.t("Tip: show the video full screen or make its window bigger, instead of moving closer.") : ""));
        }
    }

    private void updateOverlay(ProximityJudge.Result r) {
        if (overlayDetail == null) return;
        int reason = state;
        if (reason == BREAK) {
            long left = Math.max(0, breakEnd - SystemClock.elapsedRealtime());
            overlayDetail.setText("\n" + ((left + 999) / 1000) + " s");
            return;
        }
        if (reason == COVERED) { overlayDetail.setText(""); return; }
        ProximityJudge.Seen s = r != null ? r.worst : null;
        if (s == null) { overlayDetail.setText("\n" + com.eyeguard.app.L.t("Move back so your face is seen at a safe distance.")); return; }
        overlayDetail.setText("\n" + (s.label != null ? com.eyeguard.app.L.t(s.label) + " · " : "") + com.eyeguard.app.L.t("now") + " " + Distance.format(s.feet)
                + "\n" + com.eyeguard.app.L.t("safe distance") + ": " + Distance.format(s.limit));
    }

    private void hideOverlay() {
        if (overlay != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(overlay); } catch (Exception ignored) {}
            overlay = null;
            overlayDetail = null;
        }
        releaseAudio();
    }

    private boolean pausedPlayback, mutedByUs;

    /**
     * Pauses whatever is playing behind the warning: the "pause" media button (YouTube, Netflix,
     * Instagram, Hotstar, music apps…) plus taking audio focus for apps that only listen to that.
     * Playback starts again when the screen comes back, only if Eye Safe Kids was the one that paused it.
     */
    private void grabAudio() {
        if (focusReq != null) return;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        pausedPlayback = am.isMusicActive();
        if (pausedPlayback) mediaKey(am, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
        // Games and apps that ignore "pause" are muted instead, until the screen comes back.
        try {
            if (!am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                mutedByUs = true;
                getSharedPreferences("eyeguard", MODE_PRIVATE).edit().putBoolean("mutedByUs", true).apply();
            }
        } catch (Exception ignored) {}
        focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(c -> {}).build();
        am.requestAudioFocus(focusReq);
    }

    private void releaseAudio() {
        if (focusReq == null) return;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.abandonAudioFocusRequest(focusReq);
        focusReq = null;
        if (mutedByUs) {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); } catch (Exception ignored) {}
            mutedByUs = false;
            getSharedPreferences("eyeguard", MODE_PRIVATE).edit().putBoolean("mutedByUs", false).apply();
        }
        if (pausedPlayback && !am.isMusicActive()) mediaKey(am, android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
        pausedPlayback = false;
    }

    private static void mediaKey(AudioManager am, int code) {
        try {
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ helpers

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

    // ------------------------------------------------------------------ parent pause
    private PauseOverlay pauseUi;

    /** Shows the PIN + "how long" screen on top of everything. Needs a parent PIN. */
    private void askPause() {
        if (!store.hasPin()) {
            try {
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {}
            return;
        }
        if (pauseUi == null) pauseUi = new PauseOverlay(this, store);
        String here = !watchedPkg.isEmpty() ? watchedPkg : "";
        pauseUi.show(here, here.isEmpty() ? "" : appName(here), (until, only) -> {
            store.pausedUntil = until;
            store.pausedPkg = only;
            com.eyeguard.app.data.Cloud.event(this, only.isEmpty() ? "used_pause_all" : "used_pause_app");
            store.save();
            long now = SystemClock.elapsedRealtime();
            if (state != NONE) endBlock(now);
            hideOverlay();
            if (gentleUntil > 0) { gentleUntil = 0; hideGentle(); }
            if (timeRules != null) timeRules.hide();
            status = "";
            updateCamera();
            android.widget.Toast.makeText(this, only.isEmpty() ? com.eyeguard.app.L.f("Paused until %s", untilText(until))
                    : com.eyeguard.app.L.f("Paused in %1$s until %2$s", appName(only), untilText(until)), android.widget.Toast.LENGTH_LONG).show();
        });
    }

    private String untilText(long ms) {
        java.util.Date d = new java.util.Date(ms);
        String t = android.text.format.DateFormat.getTimeFormat(this).format(d);
        return android.text.format.DateUtils.isToday(ms) ? t : com.eyeguard.app.L.f("tomorrow %s", t);
    }

    /** A small "Pause" button for warning screens; only when a parent PIN is set. */
    private TextView pauseLink() {
        TextView t = text("⏸  " + com.eyeguard.app.L.t("Pause protection (parent)"), 15, 0xFF8FE3CF);
        int p = dp(14);
        t.setPadding(p, p, p, p);
        t.setOnClickListener(v -> askPause());
        return t;
    }

    private void setStatus(String s) {
        if (s.equals(status)) return;
        status = s;
        main.post(() -> {
            try { getSystemService(NotificationManager.class).notify(NOTE_ID, note(s)); } catch (Exception ignored) {}
        });
    }

    private Notification note(String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(com.eyeguard.app.L.t("Eye Safe Kids is on"))
                .setContentText(com.eyeguard.app.L.t(text))
                .setOngoing(true)
                .setContentIntent(pi);
        boolean pausedNow = store != null && store.pausedUntil > System.currentTimeMillis();
        if (pausedNow) {
            b.addAction(new Notification.Action.Builder(null, com.eyeguard.app.L.t("Resume now"), PendingIntent.getService(this, 2,
                    new Intent(this, GuardService.class).setAction(ACTION_RESUME_NOW), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        } else if (store != null && store.hasPin()) {
            b.addAction(new Notification.Action.Builder(null, com.eyeguard.app.L.t("Pause (parent)"), PendingIntent.getService(this, 1,
                    new Intent(this, GuardService.class).setAction(ACTION_ASK_PAUSE), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        return b.build();
    }
}
