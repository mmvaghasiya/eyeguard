package com.eyeguard.app.data;

import com.eyeguard.app.vision.Face;

/**
 * Turns face size in the image into distance. Angular size (pixels / focal length in pixels) times
 * distance is constant for a given face, so one measurement at a known distance calibrates a person.
 * Three sizes are measured: eye spacing (unchanged when the head tips up/down), eyes-to-mouth
 * (unchanged when the head turns sideways) and face width. The closest estimate is used, so turning or
 * tipping the head can never make a face look farther away than it is.
 */
public final class Distance {
    /** Average eye-centre spacing used for people who are not calibrated (58 mm: errs on the close side). */
    public static final float DEFAULT_K_EYE = 0.058f / 0.3048f;
    public static final float DEFAULT_K_FACE = DEFAULT_K_EYE * 2.1f;
    public static final float DEFAULT_K_MOUTH = DEFAULT_K_EYE * 0.9f;

    private Distance() {}

    public static float eyeAngle(Face f, float focalPx) { return f.eyeDistance() / focalPx; }
    public static float faceAngle(Face f, float focalPx) { return f.width() / focalPx; }
    public static float mouthAngle(Face f, float focalPx) { return f.eyeMouth() / focalPx; }

    /** Distance in feet. */
    /** Set while the room is dark: use the steadier middle estimate instead of the closest one. */
    public static volatile boolean steady;

    public static float feet(Face f, float focalPx, Person p) {
        boolean cal = p != null && p.calibrated();
        float kEye = cal ? p.kEye : DEFAULT_K_EYE;
        float kFace = cal ? p.kFace : DEFAULT_K_FACE;
        float kMouth = cal && p.kMouth > 0 ? p.kMouth : (cal ? p.kEye * 0.9f : DEFAULT_K_MOUTH);
        float d = est(kFace, faceAngle(f, focalPx));
        if (f.trusted) {
            float e = est(kEye, eyeAngle(f, focalPx)), m = est(kMouth, mouthAngle(f, focalPx));
            if (steady) {
                // Dark, grainy picture: one jumpy measurement must not decide, so take the middle one.
                float lo = Math.min(d, Math.min(e, m)), hi = Math.max(d, Math.max(e, m));
                return d + e + m - lo - hi;
            }
            d = Math.min(d, Math.min(e, m));
        }
        return d;
    }

    private static float est(float k, float angle) { return angle > 1e-4f ? k / angle : 99f; }

    public static String format(float ft) {
        return String.format(java.util.Locale.US, "%.1f ft (%d cm)", ft, Math.round(ft * 30.48f));
    }
}
