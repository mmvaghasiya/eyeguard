package com.eyeguard.app.vision;

/**
 * The image turned so that a face tilted by {@code angle} degrees (clockwise, as seen on screen)
 * appears upright. Faces found here are mapped back with {@link #toParent(Face)}.
 */
public final class RotatedView extends ImageSource {
    private final ImageSource src;
    private final int w, h;
    private final float c, s, scx, scy, vcx, vcy;

    public RotatedView(ImageSource src, float angleDeg) {
        this.src = src;
        double a = Math.toRadians(angleDeg);
        c = (float) Math.cos(a);
        s = (float) Math.sin(a);
        boolean swap = Math.abs(s) > Math.abs(c);
        w = swap ? src.height() : src.width();
        h = swap ? src.width() : src.height();
        scx = (src.width() - 1) / 2f;
        scy = (src.height() - 1) / 2f;
        vcx = (w - 1) / 2f;
        vcy = (h - 1) / 2f;
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override
    public int rgb(int x, int y) {
        float px = x - vcx, py = y - vcy;
        int sx = Math.round(scx + c * px - s * py), sy = Math.round(scy + s * px + c * py);
        if (sx < 0 || sy < 0 || sx >= src.width() || sy >= src.height()) return 0;
        return src.rgb(sx, sy);
    }

    private float mapX(float x, float y) { return scx + c * (x - vcx) - s * (y - vcy); }
    private float mapY(float x, float y) { return scy + s * (x - vcx) + c * (y - vcy); }

    /** Moves a face found in this view back into the original image (box keeps its size). */
    public void toParent(Face f) {
        for (int k = 0; k < 6; k++) {
            float x = f.kp[2 * k], y = f.kp[2 * k + 1];
            f.kp[2 * k] = mapX(x, y);
            f.kp[2 * k + 1] = mapY(x, y);
        }
        float cx = f.cx(), cy = f.cy(), hw = f.width() / 2, hh = (f.y1 - f.y0) / 2;
        float nx = mapX(cx, cy), ny = mapY(cx, cy);
        f.x0 = nx - hw; f.x1 = nx + hw; f.y0 = ny - hh; f.y1 = ny + hh;
    }
}
