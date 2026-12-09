package com.eyeguard.app.vision;

/**
 * The picture shrunk into the middle of a bigger canvas ("zoom out"), so a face that is very close or
 * partly outside the picture (child watching from the side, from above or below) still fits whole
 * for the detector. Coordinates map back with {@link #toParent(Face)}.
 */
public final class PadSource extends ImageSource {
    private final ImageSource src;
    private final int w, h, ox, oy;

    public PadSource(ImageSource src, float scale) {
        this.src = src;
        w = Math.round(src.width() * scale);
        h = Math.round(src.height() * scale);
        ox = (w - src.width()) / 2;
        oy = (h - src.height()) / 2;
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override
    public int rgb(int x, int y) {
        int sx = x - ox, sy = y - oy;
        // plain grey border: measured best for faces cut off at any edge (left, right, top, bottom)
        if (sx < 0 || sy < 0 || sx >= src.width() || sy >= src.height()) return 0x808080;
        return src.rgb(sx, sy);
    }

    /** Moves a face found here back into the original picture's coordinates. */
    public void toParent(Face f) {
        f.x0 -= ox; f.x1 -= ox; f.y0 -= oy; f.y1 -= oy;
        for (int i = 0; i < f.kp.length; i += 2) { f.kp[i] -= ox; f.kp[i + 1] -= oy; }
    }
}
