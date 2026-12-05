package com.eyeguard.app.vision;

/** A rectangular window of another image (used to zoom in on smaller, farther faces). */
public final class CropSource extends ImageSource {
    private final ImageSource src;
    public final int ox, oy, w, h;

    public CropSource(ImageSource src, int ox, int oy, int w, int h) {
        this.src = src; this.ox = ox; this.oy = oy; this.w = w; this.h = h;
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public int rgb(int x, int y) { return src.rgb(x + ox, y + oy); }

    public void toParent(Face f) {
        f.x0 += ox; f.x1 += ox; f.y0 += oy; f.y1 += oy;
        for (int k = 0; k < 6; k++) { f.kp[2 * k] += ox; f.kp[2 * k + 1] += oy; }
    }
}
