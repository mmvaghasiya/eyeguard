package com.eyeguard.app.camera;

import android.media.Image;

import com.eyeguard.app.vision.ImageSource;

import java.nio.ByteBuffer;

/** Reads a camera YUV_420_888 frame as an upright RGB image, without copying it. */
public final class YuvSource extends ImageSource {
    private final ByteBuffer y, u, v;
    private final int yRow, yPix, uvRow, uvPix, rw, rh, rot, w, h;

    public YuvSource(Image img, int rotation) {
        Image.Plane[] p = img.getPlanes();
        y = p[0].getBuffer(); u = p[1].getBuffer(); v = p[2].getBuffer();
        yRow = p[0].getRowStride(); yPix = p[0].getPixelStride();
        uvRow = p[1].getRowStride(); uvPix = p[1].getPixelStride();
        rw = img.getWidth(); rh = img.getHeight();
        rot = ((rotation % 360) + 360) % 360;
        boolean swap = rot == 90 || rot == 270;
        w = swap ? rh : rw;
        h = swap ? rw : rh;
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override
    public int rgb(int ux, int uy) {
        int x, yy;
        switch (rot) {
            case 90: x = uy; yy = rh - 1 - ux; break;
            case 180: x = rw - 1 - ux; yy = rh - 1 - uy; break;
            case 270: x = rw - 1 - uy; yy = ux; break;
            default: x = ux; yy = uy;
        }
        int Y = y.get(yy * yRow + x * yPix) & 255;
        int ci = (yy >> 1) * uvRow + (x >> 1) * uvPix;
        int U = (u.get(ci) & 255) - 128, V = (v.get(ci) & 255) - 128;
        int r = Y + ((359 * V) >> 8);
        int g = Y - ((88 * U + 183 * V) >> 8);
        int b = Y + ((454 * U) >> 8);
        r = r < 0 ? 0 : (r > 255 ? 255 : r);
        g = g < 0 ? 0 : (g > 255 ? 255 : g);
        b = b < 0 ? 0 : (b > 255 ? 255 : b);
        return (r << 16) | (g << 8) | b;
    }

    /** Small preview bitmap pixels (ARGB), mirrored like a selfie view. */
    public int[] previewPixels(int pw, int ph) {
        int[] out = new int[pw * ph];
        for (int j = 0; j < ph; j++) {
            int sy = Math.min(h - 1, j * h / ph);
            for (int i = 0; i < pw; i++) {
                int sx = Math.min(w - 1, (pw - 1 - i) * w / pw);
                out[j * pw + i] = 0xFF000000 | rgb(sx, sy);
            }
        }
        return out;
    }
}
