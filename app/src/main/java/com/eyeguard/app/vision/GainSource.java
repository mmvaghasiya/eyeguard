package com.eyeguard.app.vision;

/** Brightens a dark picture (like a camera's night mode) so a face lit only by the screen can be found. */
public final class GainSource extends ImageSource {
    private final ImageSource src;
    private final int[] lut = new int[256];

    public GainSource(ImageSource src, float gain) {
        this.src = src;
        for (int i = 0; i < 256; i++) lut[i] = Math.min(255, Math.round(i * gain));
    }

    @Override public int width() { return src.width(); }
    @Override public int height() { return src.height(); }

    @Override
    public int rgb(int x, int y) {
        int c = src.rgb(x, y);
        return (lut[(c >> 16) & 255] << 16) | (lut[(c >> 8) & 255] << 8) | lut[c & 255];
    }
}
