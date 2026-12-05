package com.eyeguard.app.vision;

/** An upright RGB image that can be sampled at any point. */
public abstract class ImageSource {
    public abstract int width();
    public abstract int height();
    /** Packed 0xRRGGBB at integer upright coordinates (caller keeps them in range). */
    public abstract int rgb(int x, int y);

    /** Bilinear sample into out[0..2] as 0..255 floats; outside the image gives -1 (marks padding). */
    public final boolean sample(float x, float y, float[] out) {
        int w = width(), h = height();
        if (x < -0.5f || y < -0.5f || x > w - 0.5f || y > h - 0.5f) return false;
        if (x < 0) x = 0;
        if (y < 0) y = 0;
        if (x > w - 1) x = w - 1;
        if (y > h - 1) y = h - 1;
        int x0 = (int) x, y0 = (int) y;
        int x1 = Math.min(x0 + 1, w - 1), y1 = Math.min(y0 + 1, h - 1);
        float fx = x - x0, fy = y - y0;
        int a = rgb(x0, y0), b = rgb(x1, y0), c = rgb(x0, y1), d = rgb(x1, y1);
        for (int ch = 0; ch < 3; ch++) {
            int sh = 16 - 8 * ch;
            float va = (a >> sh) & 255, vb = (b >> sh) & 255, vc = (c >> sh) & 255, vd = (d >> sh) & 255;
            out[ch] = (va * (1 - fx) + vb * fx) * (1 - fy) + (vc * (1 - fx) + vd * fx) * fy;
        }
        return true;
    }

    /** Simple in-memory implementation (tests, gallery photos). */
    public static final class Pixels extends ImageSource {
        private final int w, h;
        private final int[] px;
        public Pixels(int w, int h, int[] px) { this.w = w; this.h = h; this.px = px; }
        @Override public int width() { return w; }
        @Override public int height() { return h; }
        @Override public int rgb(int x, int y) { return px[y * w + x] & 0xFFFFFF; }
        public Pixels mirrored() {
            int[] m = new int[px.length];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) m[y * w + x] = px[y * w + (w - 1 - x)];
            return new Pixels(w, h, m);
        }
    }
}
