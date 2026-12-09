package com.eyeguard.app.vision;

import com.eyeguard.app.nn.NnModel;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads the neural networks once and finds faces in a frame:
 * <ol>
 *   <li>quick short-range detector, turned to match the last seen head tilt;</li>
 *   <li>if nothing: full-range detector (small, partly visible, turned faces anywhere in the frame);</li>
 *   <li>if still nothing: one more try at another tilt (lying down, phone sideways or upside down),
 *       a different tilt on each frame.</li>
 * </ol>
 */
public final class FaceEngine {
    public interface Opener { InputStream open(String name) throws IOException; }

    /** Per-camera search memory (which tilt worked last). */
    public static final class ScanState {
        public float angle;
        int cycle, misses;
    }

    private static final float[] ALT_ANGLES = {90, -90, 180, 35, -35, 60, -60};
    private static FaceEngine instance;
    public final BlazeFace shortRange, fullRange;
    public final FaceEmbedder embedder;

    private FaceEngine(Opener o) throws IOException {
        shortRange = BlazeFace.shortRange(new NnModel(o.open("face_detection_short_range.nnm")));
        fullRange = BlazeFace.fullRange(new NnModel(o.open("face_detection_full_range.nnm")));
        embedder = new FaceEmbedder(new NnModel(o.open("mobile_face_net.nnm")));
        // Keep weaker detections too, so a face that is partly covered by a hand is still followed.
        // ProximityJudge only counts a weak detection where a clear face was just seen.
        shortRange.minScore = 0.38f;
        fullRange.minScore = 0.42f;
    }

    public static synchronized FaceEngine get(Opener o) throws IOException {
        if (instance == null) instance = new FaceEngine(o);
        return instance;
    }

    /** Runs one detector on the image turned by {@code angle}; results are in the image's own coordinates. */
    public synchronized List<Face> detect(ImageSource img, float angle, boolean full) {
        BlazeFace d = full ? fullRange : shortRange;
        if (Math.abs(angle) < 1) return d.detect(img);
        RotatedView v = new RotatedView(img, angle);
        List<Face> fs = d.detect(v);
        for (Face f : fs) v.toParent(f);
        return fs;
    }

    /**
     * Full search used by the guard and the camera screens. A result is trusted when the face shape is
     * normal and its tilt agrees with how the image was turned; otherwise other tilts are tried and the
     * most confident trusted result wins. Untrusted faces are still returned (box size stays usable).
     */
    public synchronized List<Face> scan(ImageSource img, ScanState st) {
        float a0 = st.angle;
        List<Face> best = detect(img, a0, false);
        float bestScore = trustedScore(best, a0), bestAngle = a0;
        List<Face> any = best.isEmpty() ? null : best;
        if (bestScore < 0.8f) {
            List<Face> f = detect(img, a0, true);
            float sc = trustedScore(f, a0);
            if (any == null && !f.isEmpty()) any = f;
            if (sc > bestScore) { best = f; bestScore = sc; }
        }
        if (bestScore < 0.8f) {
            // Try the tilt suggested by what was seen, else the next tilt in the list.
            float a = Float.NaN;
            if (any != null) {
                float r = Math.round(any.get(0).roll() / 15f) * 15f;
                if (Math.abs(wrap(r - a0)) >= 30) a = r;
            }
            if (Float.isNaN(a)) a = ALT_ANGLES[st.cycle++ % ALT_ANGLES.length];
            List<Face> f = detect(img, a, false);
            float sc = trustedScore(f, a);
            if (any == null && !f.isEmpty()) any = f;
            if (sc > bestScore) { best = f; bestScore = sc; bestAngle = a; }
        }
        if (bestScore < 0.7f) {
            // Zoom out: a face that is very close, or partly outside the picture because the child is
            // watching from the side, from above or from below, fits whole again. Measured: faces cut
            // off at an edge go from not found / ~0.4 to ~0.65-0.9.
            PadSource ps = new PadSource(img, 1.8f);
            List<Face> f = shortRange.detect(ps);
            for (Face x : f) ps.toParent(x);
            float sc = trustedScore(f, a0);
            float raw = 0;
            for (Face x : f) raw = Math.max(raw, x.score);
            if (any == null && !f.isEmpty()) any = f;
            else if (any != null && !f.isEmpty() && raw > any.get(0).score) any = f;
            if (sc > bestScore) { best = f; bestScore = sc; bestAngle = a0; }
        }
        if (bestScore <= 0) {
            if (++st.misses >= 6) st.angle = 0;
            return any != null ? any : new ArrayList<Face>();
        }
        st.misses = 0;
        Face big = null;
        for (Face f : best) if (trusted(f, bestAngle) && (big == null || f.width() > big.width())) big = f;
        float roll = big.roll();
        st.angle = Math.abs(roll) < 12 ? 0 : Math.round(roll / 15f) * 15f;
        for (Face f : best) f.trusted = trusted(f, bestAngle);
        return best;
    }

    private static boolean trusted(Face f, float angle) {
        return f.geometryOk() && Math.abs(wrap(f.roll() - angle)) <= 35;
    }

    private static float trustedScore(List<Face> fs, float angle) {
        float s = 0;
        for (Face f : fs) if (trusted(f, angle)) s = Math.max(s, f.score);
        return s;
    }

    private static float wrap(float d) {
        while (d > 180) d -= 360;
        while (d < -180) d += 360;
        return d;
    }

    /** Biggest face, also checking overlapping tiles for small faces (used for gallery photos). */
    public synchronized Face findLargest(ImageSource img) {
        List<Face> all = new ArrayList<>(detect(img, 0, false));
        if (all.isEmpty()) all.addAll(detect(img, 0, true));
        if (all.isEmpty()) {
            int w = img.width(), h = img.height();
            for (int n = 2; n <= 3 && all.isEmpty(); n++) {
                int tw = Math.round(w * 1.4f / n), th = Math.round(h * 1.4f / n);
                for (int ty = 0; ty < n; ty++)
                    for (int tx = 0; tx < n; tx++) {
                        CropSource cs = new CropSource(img, (w - tw) * tx / (n - 1), (h - th) * ty / (n - 1), tw, th);
                        for (Face f : shortRange.detect(cs)) { cs.toParent(f); all.add(f); }
                    }
            }
        }
        Face best = null;
        for (Face f : all) if (f.score > 0.65f && (best == null || f.width() > best.width())) best = f;
        return best;
    }

    public synchronized float[] embed(ImageSource img, Face f) {
        return embedder.embed(img, f);
    }
}
