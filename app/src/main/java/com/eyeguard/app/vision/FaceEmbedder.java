package com.eyeguard.app.vision;

import com.eyeguard.app.nn.NnModel;

/** MobileFaceNet: turns an eye-aligned 112x112 face crop into a 192-number identity vector. */
public final class FaceEmbedder {
    private static final int SIZE = 112;
    // Standard 112x112 alignment template: eye on image left, eye on image right, nose tip, mouth centre.
    private static final float[] TEMPLATE = {38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 56.1396f, 92.2848f};
    private final NnModel model;
    private final float[] tmp = new float[3];

    public FaceEmbedder(NnModel model) { this.model = model; }

    public float[] embed(ImageSource img, Face f) {
        // Image-space points in the same order as the template (BlazeFace "right eye" is on the image left).
        float[] p = {f.kp[0], f.kp[1], f.kp[2], f.kp[3], f.kp[4], f.kp[5], f.kp[6], f.kp[7]};
        // Least-squares similarity transform template -> image: [a -b; b a] * t + (tx, ty)
        float mtx = 0, mty = 0, mpx = 0, mpy = 0;
        for (int i = 0; i < 4; i++) {
            mtx += TEMPLATE[2 * i]; mty += TEMPLATE[2 * i + 1];
            mpx += p[2 * i]; mpy += p[2 * i + 1];
        }
        mtx /= 4; mty /= 4; mpx /= 4; mpy /= 4;
        float num1 = 0, num2 = 0, den = 0;
        for (int i = 0; i < 4; i++) {
            float tx = TEMPLATE[2 * i] - mtx, ty = TEMPLATE[2 * i + 1] - mty;
            float px = p[2 * i] - mpx, py = p[2 * i + 1] - mpy;
            num1 += tx * px + ty * py;
            num2 += tx * py - ty * px;
            den += tx * tx + ty * ty;
        }
        float a = num1 / den, b = num2 / den;
        float[] in = model.input(0);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float tx = x + 0.5f - mtx, ty = y + 0.5f - mty;
                float sx = a * tx - b * ty + mpx - 0.5f, sy = b * tx + a * ty + mpy - 0.5f;
                int o = (y * SIZE + x) * 3;
                if (img.sample(sx, sy, tmp)) {
                    in[o] = (tmp[0] - 128f) / 128f;
                    in[o + 1] = (tmp[1] - 128f) / 128f;
                    in[o + 2] = (tmp[2] - 128f) / 128f;
                } else {
                    in[o] = in[o + 1] = in[o + 2] = 0f;
                }
            }
        }
        lastSharpness = sharpness(in);
        model.run();
        float[] out = model.output(0).clone();
        // Second look at the mirror image; averaging both is more reliable (standard "flip test").
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE / 2; x++) {
                int ia = (y * SIZE + x) * 3, ib = (y * SIZE + SIZE - 1 - x) * 3;
                for (int k = 0; k < 3; k++) { float t = in[ia + k]; in[ia + k] = in[ib + k]; in[ib + k] = t; }
            }
        model.run();
        float[] out2 = model.output(0);
        normalize(out);
        float[] o2 = out2.clone();
        normalize(o2);
        for (int i = 0; i < out.length; i++) out[i] += o2[i];
        normalize(out);
        return out;
    }

    /** Detail in the middle of the last face crop (eyes, nose, mouth); low = blurry or smeared. */
    public volatile float lastSharpness;

    private static float sharpness(float[] in) {
        double s = 0;
        int n = 0;
        for (int y = 30; y < 100; y += 2)
            for (int x = 24; x < 88; x += 2) {
                int o = (y * SIZE + x) * 3;
                float g = in[o + 1];
                s += Math.abs(g - in[o + 4]) + Math.abs(g - in[o + SIZE * 3 + 1]);
                n++;
            }
        return (float) (s / n);
    }

    public static void normalize(float[] v) {
        double s = 0;
        for (float x : v) s += x * x;
        float inv = (float) (1 / Math.sqrt(Math.max(s, 1e-12)));
        for (int i = 0; i < v.length; i++) v[i] *= inv;
    }

    public static float cosine(float[] a, float[] b) {
        float s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }
}
