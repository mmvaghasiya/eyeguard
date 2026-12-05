package com.eyeguard.app.data;

import com.eyeguard.app.vision.Face;

/**
 * Turns face size in the image into distance. Angular size (pixels / focal length in pixels) times
 * distance is constant for a given face, so one measurement at a known distance calibrates a person.
 */
public final class Distance {
    /** Average eye-centre spacing used for people who are not calibrated (58 mm, between child and adult, errs closer). */
    public static final float DEFAULT_K_EYE = 0.058f / 0.3048f;
    /** Detector face-box width is about 2.15x the eye spacing on a frontal face. */
    public static final float DEFAULT_K_FACE = DEFAULT_K_EYE * 2.15f;

    private Distance() {}

    public static float eyeAngle(Face f, float focalPx) { return f.eyeDistance() / focalPx; }
    public static float faceAngle(Face f, float focalPx) { return f.width() / focalPx; }

    /** Distance in feet. Takes the closer of two estimates so a turned head never hides closeness. */
    public static float feet(Face f, float focalPx, Person p) {
        float kEye = p != null && p.calibrated() ? p.kEye : DEFAULT_K_EYE;
        float kFace = p != null && p.calibrated() ? p.kFace : DEFAULT_K_FACE;
        float a = eyeAngle(f, focalPx), b = faceAngle(f, focalPx);
        float d1 = a > 1e-4f ? kEye / a : 99f;
        float d2 = b > 1e-4f ? kFace / b : 99f;
        return Math.min(d1, d2);
    }

    public static String format(float ft) {
        return String.format(java.util.Locale.US, "%.1f ft (%d cm)", ft, Math.round(ft * 30.48f));
    }
}
