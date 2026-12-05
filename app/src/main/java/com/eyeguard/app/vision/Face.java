package com.eyeguard.app.vision;

/** One detected face in upright image pixels. Keypoints: 0 right eye, 1 left eye, 2 nose, 3 mouth, 4 right ear, 5 left ear. */
public final class Face {
    public float x0, y0, x1, y1, score;
    /** Eye and mouth points are reliable (normal face shape, right way up). */
    public boolean trusted = true;
    public final float[] kp = new float[12];

    public float width() { return x1 - x0; }
    public float cx() { return (x0 + x1) / 2; }
    public float cy() { return (y0 + y1) / 2; }

    /** Pixel distance between the two eye centres. */
    public float eyeDistance() {
        return (float) Math.hypot(kp[2] - kp[0], kp[3] - kp[1]);
    }

    /** Pixel distance from the middle of the eyes down to the mouth (does not shrink when the head turns sideways). */
    public float eyeMouth() {
        return (float) Math.hypot(kp[6] - (kp[0] + kp[2]) / 2, kp[7] - (kp[1] + kp[3]) / 2);
    }

    /**
     * True when eyes and mouth form a normal face shape (mouth below the eyes, sensible proportions).
     * Faces seen upside down or sideways by the detector fail this until looked at the right way up.
     */
    public boolean geometryOk() {
        float ex = kp[2] - kp[0], ey = kp[3] - kp[1];
        float mx = kp[6] - (kp[0] + kp[2]) / 2, my = kp[7] - (kp[1] + kp[3]) / 2;
        float e = (float) Math.hypot(ex, ey), m = (float) Math.hypot(mx, my);
        if (e < 2 || m < 2) return false;
        float ratio = m / e, sin = (ex * my - ey * mx) / (e * m);
        return ratio > 0.55f && ratio < 1.7f && sin > 0.8f;
    }

    /** Head tilt in degrees (clockwise on screen); 0 = upright. */
    public float roll() {
        return (float) Math.toDegrees(Math.atan2(kp[3] - kp[1], kp[2] - kp[0]));
    }

    /**
     * Where the nose sits between the eyes, along the eye line: about 0.5 when the face looks at the
     * camera, near 0 or 1 when the head is turned far to one side.
     */
    public float noseBalance() {
        float ex = kp[2] - kp[0], ey = kp[3] - kp[1];
        float nx = kp[4] - kp[0], ny = kp[5] - kp[1];
        float d2 = ex * ex + ey * ey;
        return d2 < 1e-6f ? 0.5f : (nx * ex + ny * ey) / d2;
    }

    /** Lenient check that the face is turned towards the phone (not a side profile). */
    public boolean eyesFacing() {
        float b = noseBalance();
        return b > 0.05f && b < 0.95f && eyeDistance() > 3;
    }

    public float iou(Face o) {
        float ix = Math.max(0, Math.min(x1, o.x1) - Math.max(x0, o.x0));
        float iy = Math.max(0, Math.min(y1, o.y1) - Math.max(y0, o.y0));
        float inter = ix * iy;
        float u = (x1 - x0) * (y1 - y0) + (o.x1 - o.x0) * (o.y1 - o.y0) - inter;
        return u <= 0 ? 0 : inter / u;
    }
}
