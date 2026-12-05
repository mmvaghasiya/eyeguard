package com.eyeguard.app.vision;

import com.eyeguard.app.nn.NnModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MediaPipe BlazeFace detector. Short-range (128 px input) is quick and made for selfie distances;
 * full-range (192 px) also finds small, partly visible and turned faces anywhere in the frame.
 */
public final class BlazeFace {
    private final int SIZE, N;
    private final NnModel model;
    private final float[] ax, ay;
    private final float[] tmp = new float[3];
    public float minScore;

    public static BlazeFace shortRange(NnModel m) { return new BlazeFace(m, 128, new int[][]{{16, 2}, {8, 6}}, 0.5f); }
    public static BlazeFace fullRange(NnModel m) { return new BlazeFace(m, 192, new int[][]{{48, 1}}, 0.55f); }

    private BlazeFace(NnModel model, int size, int[][] layers, float minScore) {
        this.model = model;
        this.SIZE = size;
        this.minScore = minScore;
        int n = 0;
        for (int[] l : layers) n += l[0] * l[0] * l[1];
        N = n;
        ax = new float[N];
        ay = new float[N];
        int k = 0;
        for (int[] l : layers) {
            int g = l[0];
            for (int y = 0; y < g; y++)
                for (int x = 0; x < g; x++)
                    for (int a = 0; a < l[1]; a++) {
                        ax[k] = (x + 0.5f) / g;
                        ay[k] = (y + 0.5f) / g;
                        k++;
                    }
        }
    }

    public List<Face> detect(ImageSource img) {
        int w = img.width(), h = img.height();
        float s = (float) SIZE / Math.max(w, h);
        float offX = (SIZE - w * s) / 2f, offY = (SIZE - h * s) / 2f;
        float[] in = model.input(0);
        // Each 128px cell averages a small block of source pixels (cheap anti-aliasing).
        float step = 1f / s;
        float q = step * 0.25f;
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                int o = (j * SIZE + i) * 3;
                float sx = (i + 0.5f - offX) / s - 0.5f, sy = (j + 0.5f - offY) / s - 0.5f;
                float r = 0, g = 0, b = 0;
                int n = 0;
                for (int dy = -1; dy <= 1; dy += 2)
                    for (int dx = -1; dx <= 1; dx += 2) {
                        if (img.sample(sx + dx * q, sy + dy * q, tmp)) {
                            r += tmp[0]; g += tmp[1]; b += tmp[2]; n++;
                        }
                    }
                if (n == 0) {
                    in[o] = in[o + 1] = in[o + 2] = -1f;
                } else {
                    in[o] = r / n / 127.5f - 1f;
                    in[o + 1] = g / n / 127.5f - 1f;
                    in[o + 2] = b / n / 127.5f - 1f;
                }
            }
        }
        model.run();
        float[] reg = model.output(0), cls = model.output(1);
        List<Face> raw = new ArrayList<>();
        for (int a = 0; a < N; a++) {
            float logit = Math.max(-100, Math.min(100, cls[a]));
            float score = (float) (1 / (1 + Math.exp(-logit)));
            if (score < minScore) continue;
            int b = a * 16;
            float cx = reg[b] / SIZE + ax[a], cy = reg[b + 1] / SIZE + ay[a];
            float bw = reg[b + 2] / SIZE, bh = reg[b + 3] / SIZE;
            Face f = new Face();
            f.score = score;
            f.x0 = toX(cx - bw / 2, offX, s); f.x1 = toX(cx + bw / 2, offX, s);
            f.y0 = toY(cy - bh / 2, offY, s); f.y1 = toY(cy + bh / 2, offY, s);
            for (int k = 0; k < 6; k++) {
                f.kp[2 * k] = toX(reg[b + 4 + 2 * k] / SIZE + ax[a], offX, s);
                f.kp[2 * k + 1] = toY(reg[b + 5 + 2 * k] / SIZE + ay[a], offY, s);
            }
            raw.add(f);
        }
        return weightedNms(raw);
    }

    private float toX(float n, float off, float s) { return (n * SIZE - off) / s; }
    private float toY(float n, float off, float s) { return (n * SIZE - off) / s; }

    private static List<Face> weightedNms(List<Face> faces) {
        Collections.sort(faces, (p, q) -> Float.compare(q.score, p.score));
        List<Face> out = new ArrayList<>();
        boolean[] used = new boolean[faces.size()];
        for (int i = 0; i < faces.size(); i++) {
            if (used[i]) continue;
            Face best = faces.get(i);
            Face m = new Face();
            float tw = 0;
            for (int j = i; j < faces.size(); j++) {
                if (used[j]) continue;
                Face c = faces.get(j);
                if (j != i && best.iou(c) < 0.3f) continue;
                used[j] = true;
                float w = c.score;
                tw += w;
                m.x0 += c.x0 * w; m.y0 += c.y0 * w; m.x1 += c.x1 * w; m.y1 += c.y1 * w;
                for (int k = 0; k < 12; k++) m.kp[k] += c.kp[k] * w;
            }
            m.x0 /= tw; m.y0 /= tw; m.x1 /= tw; m.y1 /= tw;
            for (int k = 0; k < 12; k++) m.kp[k] /= tw;
            m.score = best.score;
            out.add(m);
        }
        return out;
    }
}
