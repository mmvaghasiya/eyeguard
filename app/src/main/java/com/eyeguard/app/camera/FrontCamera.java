package com.eyeguard.app.camera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.display.DisplayManager;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Range;
import android.util.Size;
import android.util.SizeF;
import android.view.Display;
import android.view.Surface;

import java.util.Collections;

/**
 * Front camera that delivers small YUV frames on a background thread, at most one every
 * {@link #intervalMs} milliseconds (frames in between are dropped at once, to save battery).
 */
public final class FrontCamera {
    public interface Listener {
        /** Called on the camera thread. The source is only valid during this call. */
        void onFrame(YuvSource frame, FrontCamera cam);
        void onCameraLost(String why);
    }

    private final Context ctx;
    private final Listener listener;
    private HandlerThread thread;
    private Handler handler;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private int sensorOrientation = 270;
    /** Focal length expressed in pixels of the analysed frame. */
    public float focalPx = 500f;
    public volatile long intervalMs = 400;
    /** Extra rotation tried when no face is found in the expected orientation. */
    public volatile int extraRotation = 0;
    private long lastFrame;
    private volatile boolean running;

    public FrontCamera(Context ctx, Listener l) {
        this.ctx = ctx.getApplicationContext();
        this.listener = l;
    }

    public boolean isRunning() { return running; }

    // ------------------------------------------------------------------ phones with more than one front camera
    // Foldables (Galaxy Z Fold/Flip, Pixel Fold, OnePlus Open...) have a camera on the cover screen and one on
    // the big inner screen; some phones list an extra wide front camera. The right one depends on which screen
    // is in use, so the choice is remembered per screen size, learnt from the camera that actually sees faces.
    private String camId;

    private String screenKey() {
        android.content.res.Configuration cf = ctx.getResources().getConfiguration();
        return "cam_sw" + (cf.smallestScreenWidthDp / 100);
    }

    private android.content.SharedPreferences prefs() {
        return ctx.getSharedPreferences("eyeguard_cam", Context.MODE_PRIVATE);
    }

    public static java.util.List<String> frontIds(Context c) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        try {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_FRONT) out.add(id);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public int frontCount() { return frontIds(ctx).size(); }

    /** The camera saw a face: remember it for this screen (written once). */
    public void faceSeen() {
        String id = camId;
        if (id == null) return;
        String k = screenKey();
        if (!id.equals(prefs().getString(k, null))) prefs().edit().putString(k, id).putBoolean(k + "_ok", true).apply();
    }

    /** True if the camera for this screen has already been confirmed by seeing a face. */
    public boolean confirmed() { return prefs().getBoolean(screenKey() + "_ok", false); }

    /** No face for a long time while the phone is in use: try the next front camera for this screen. */
    public synchronized void tryNextCamera() {
        java.util.List<String> ids = frontIds(ctx);
        if (ids.size() < 2) return;
        int i = Math.max(0, ids.indexOf(camId));
        String next = ids.get((i + 1) % ids.size());
        prefs().edit().putString(screenKey(), next).putBoolean(screenKey() + "_ok", false).apply();
        if (running) { stop(); start(); }
    }

    /** The screen changed (folded / unfolded): reopen with the camera for the new screen. */
    public synchronized void screenChanged() {
        String want = prefs().getString(screenKey(), null);
        if (running && want != null && !want.equals(camId)) { stop(); start(); }
        else if (running && want == null && camId != null && !camId.equals(frontIds(ctx).isEmpty() ? null : frontIds(ctx).get(0))) { stop(); start(); }
    }

    @SuppressLint("MissingPermission")
    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new HandlerThread("eyeguard-camera");
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(() -> {
            try {
                CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
                String id = null;
                CameraCharacteristics ch = null;
                java.util.List<String> fronts = frontIds(ctx);
                String want = prefs().getString(screenKey(), null);
                id = want != null && fronts.contains(want) ? want : fronts.isEmpty() ? null : fronts.get(0);
                if (id == null) { fail("No front camera found"); return; }
                ch = cm.getCameraCharacteristics(id);
                camId = id;
                Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
                if (so != null) sensorOrientation = so;
                Size size = chooseSize(ch);
                focalPx = computeFocalPx(ch, size);
                reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
                reader.setOnImageAvailableListener(this::onImage, handler);
                final Range<Integer> fps = chooseFps(ch);
                cm.openCamera(id, new CameraDevice.StateCallback() {
                    @Override public void onOpened(CameraDevice d) {
                        if (!running) { d.close(); return; }
                        device = d;
                        try {
                            d.createCaptureSession(Collections.singletonList(reader.getSurface()),
                                    new CameraCaptureSession.StateCallback() {
                                        @Override public void onConfigured(CameraCaptureSession s) {
                                            if (!running) { s.close(); return; }
                                            session = s;
                                            try {
                                                CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                                b.addTarget(reader.getSurface());
                                                if (fps != null) b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps);
                                                b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                                s.setRepeatingRequest(b.build(), null, handler);
                                            } catch (Exception e) { fail("Camera start failed: " + e.getMessage()); }
                                        }
                                        @Override public void onConfigureFailed(CameraCaptureSession s) { fail("Camera setup failed"); }
                                    }, handler);
                        } catch (Exception e) { fail("Camera setup failed: " + e.getMessage()); }
                    }
                    @Override public void onDisconnected(CameraDevice d) { d.close(); fail("Camera taken by another app"); }
                    @Override public void onError(CameraDevice d, int err) { d.close(); fail("Camera error " + err); }
                }, handler);
            } catch (SecurityException e) {
                fail("Camera permission is not allowed right now");
            } catch (Exception e) {
                fail("Camera unavailable: " + e.getMessage());
            }
        });
    }

    private void fail(String why) {
        boolean was = running;
        stop();
        if (was) listener.onCameraLost(why);
    }

    public synchronized void stop() {
        running = false;
        final CameraCaptureSession s = session;
        final CameraDevice d = device;
        final ImageReader r = reader;
        final HandlerThread t = thread;
        session = null; device = null; reader = null; thread = null;
        Handler h = handler;
        handler = null;
        Runnable close = () -> {
            try { if (s != null) s.close(); } catch (Exception ignored) {}
            try { if (d != null) d.close(); } catch (Exception ignored) {}
            try { if (r != null) r.close(); } catch (Exception ignored) {}
            if (t != null) t.quitSafely();
        };
        if (h != null && Thread.currentThread() != (t != null ? t : null)) h.post(close); else close.run();
    }

    private void onImage(ImageReader r) {
        Image img;
        try { img = r.acquireLatestImage(); } catch (Exception e) { return; }
        if (img == null) return;
        try {
            long now = SystemClock.elapsedRealtime();
            if (!running || now - lastFrame < intervalMs) return;
            lastFrame = now;
            listener.onFrame(new YuvSource(img, currentRotation()), this);
        } catch (Throwable t) {
            android.util.Log.e("Eye Safe Kids", "frame", t);
            com.eyeguard.app.data.ErrorLog.record("camera frame", t);
        } finally {
            img.close();
        }
    }

    /** Rotation that makes the frame upright for how the phone is held right now. */
    public int currentRotation() {
        int disp = 0;
        try {
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
            switch (d.getRotation()) {
                case Surface.ROTATION_90: disp = 90; break;
                case Surface.ROTATION_180: disp = 180; break;
                case Surface.ROTATION_270: disp = 270; break;
            }
        } catch (Exception ignored) {}
        return (sensorOrientation - disp + extraRotation + 720) % 360;
    }

    private static Size chooseSize(CameraCharacteristics ch) {
        StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size best = new Size(640, 480);
        if (map == null) return best;
        Size[] sizes = map.getOutputSizes(ImageFormat.YUV_420_888);
        if (sizes == null || sizes.length == 0) return best;
        Size pick = null;
        long bestScore = Long.MAX_VALUE;
        for (Size s : sizes) {
            int w = Math.max(s.getWidth(), s.getHeight()), h = Math.min(s.getWidth(), s.getHeight());
            if (w < 480) continue;
            long score = Math.abs(w - 640) + Math.abs(w * 3 - h * 4) * 4L; // prefer 640x480, 4:3
            if (score < bestScore) { bestScore = score; pick = s; }
        }
        return pick != null ? pick : sizes[sizes.length - 1];
    }

    private static Range<Integer> chooseFps(CameraCharacteristics ch) {
        Range<Integer>[] ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null) return null;
        Range<Integer> pick = null;
        for (Range<Integer> r : ranges) {
            if (r.getUpper() < 10) continue;
            // Lowest frame rate keeps the sensor cheap; a low lower bound lets it expose longer in the dark.
            if (pick == null || r.getUpper() < pick.getUpper()
                    || (r.getUpper().equals(pick.getUpper()) && r.getLower() < pick.getLower())) pick = r;
        }
        return pick;
    }

    private static float computeFocalPx(CameraCharacteristics ch, Size out) {
        try {
            float[] fl = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            SizeF phys = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
            Size pixArr = ch.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
            Rect active = ch.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (fl != null && fl.length > 0 && phys != null && pixArr != null && active != null && phys.getWidth() > 0) {
                float fActivePx = fl[0] * pixArr.getWidth() / phys.getWidth();
                // The output is scaled to fit the active array (cropped on the longer side when aspect differs).
                float scale = Math.max((float) out.getWidth() / active.width(), (float) out.getHeight() / active.height());
                float f = fActivePx * scale;
                if (f > 50 && f < 10000) return f;
            }
        } catch (Exception ignored) {}
        // Typical selfie camera: ~70 degree horizontal field of view.
        return (float) (Math.max(out.getWidth(), out.getHeight()) / (2 * Math.tan(Math.toRadians(35))));
    }
}
