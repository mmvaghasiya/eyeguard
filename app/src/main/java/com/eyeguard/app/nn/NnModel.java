package com.eyeguard.app.nn;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Small, dependency-free float neural-network engine (NHWC) that runs models converted
 * from TensorFlow Lite. Supports the operators used by BlazeFace, FaceMesh, Iris and MobileFaceNet.
 */
public final class NnModel {
    private static final int CONV = 1, DW = 2, ADD = 3, SUB = 4, MUL = 5, ABS = 6, RELU = 7, PRELU = 8,
            PAD = 9, MAXPOOL = 10, RESHAPE = 11, CONCAT = 12, L2NORM = 13, RESIZE = 14;

    private static final int THREADS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
    private static ExecutorService pool;

    private static synchronized ExecutorService pool() {
        if (pool == null) {
            pool = Executors.newFixedThreadPool(THREADS, r -> {
                Thread t = new Thread(r, "nn-worker");
                t.setDaemon(true);
                return t;
            });
        }
        return pool;
    }

    private final int[][] shapes;
    private final float[][] data;
    private final int[] inputs, outputs;
    private final int[] opCode;
    private final int[][] opIn, opOut, opParam;

    public NnModel(InputStream raw) throws IOException {
        byte[] all = readAll(raw);
        ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.get() != 'N' || bb.get() != 'N' || bb.get() != 'M' || bb.get() != '1') throw new IOException("bad model");
        int nt = bb.getInt();
        shapes = new int[nt][];
        data = new float[nt][];
        boolean[] isConst = new boolean[nt];
        for (int i = 0; i < nt; i++) {
            int nd = bb.getInt();
            int[] s = new int[nd];
            for (int d = 0; d < nd; d++) s[d] = bb.getInt();
            shapes[i] = s;
            if (bb.get() == 1) {
                int n = bb.getInt();
                float[] f = new float[n];
                bb.asFloatBuffer().get(f);
                bb.position(bb.position() + 4 * n);
                data[i] = f;
                isConst[i] = true;
            }
        }
        inputs = readInts(bb);
        outputs = readInts(bb);
        int nops = bb.getInt();
        opCode = new int[nops];
        opIn = new int[nops][];
        opOut = new int[nops][];
        opParam = new int[nops][];
        for (int k = 0; k < nops; k++) {
            opCode[k] = bb.getInt();
            opIn[k] = readInts(bb);
            opOut[k] = readInts(bb);
            opParam[k] = readInts(bb);
        }
        for (int i = 0; i < nt; i++) if (!isConst[i]) data[i] = new float[Math.max(1, size(shapes[i]))];
    }

    private static int[] readInts(ByteBuffer bb) {
        int n = bb.getInt();
        int[] r = new int[n];
        for (int i = 0; i < n; i++) r[i] = bb.getInt();
        return r;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[1 << 16];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static int size(int[] s) {
        int n = 1;
        for (int d : s) n *= d;
        return n;
    }

    public float[] input(int i) { return data[inputs[i]]; }
    public int[] inputShape(int i) { return shapes[inputs[i]]; }
    public float[] output(int i) { return data[outputs[i]]; }

    public synchronized void run() {
        for (int k = 0; k < opCode.length; k++) {
            int[] in = opIn[k], out = opOut[k], p = opParam[k];
            switch (opCode[k]) {
                case CONV: conv(in[0], in[1], in[2], out[0], p, false); break;
                case DW: conv(in[0], in[1], in[2], out[0], p, true); break;
                case ADD: case SUB: case MUL: binary(opCode[k], in[0], in[1], out[0], p[0]); break;
                case ABS: { float[] a = data[in[0]], o = data[out[0]]; for (int i = 0; i < o.length; i++) o[i] = Math.abs(a[i]); break; }
                case RELU: { float[] a = data[in[0]], o = data[out[0]]; for (int i = 0; i < o.length; i++) o[i] = a[i] > 0 ? a[i] : 0; break; }
                case PRELU: { float[] a = data[in[0]], al = data[in[1]], o = data[out[0]]; int n = al.length;
                    for (int i = 0; i < o.length; i++) { float v = a[i]; o[i] = v >= 0 ? v : v * al[i % n]; } break; }
                case PAD: pad(in[0], out[0], p); break;
                case MAXPOOL: maxPool(in[0], out[0], p); break;
                case RESHAPE: System.arraycopy(data[in[0]], 0, data[out[0]], 0, data[out[0]].length); break;
                case CONCAT: concat(in, out[0], p[0], p[1]); break;
                case L2NORM: l2norm(in[0], out[0]); break;
                case RESIZE: resize(in[0], out[0], p[0] != 0, p[1] != 0); break;
                default: throw new IllegalStateException("op " + opCode[k]);
            }
        }
    }

    private static float act(float v, int a) {
        if (a == 1) return v > 0 ? v : 0;
        if (a == 2) return v < 0 ? 0 : (v > 6 ? 6 : v);
        return v;
    }

    private static int[] dims4(int[] s) {
        // pad to [N,H,W,C]
        int[] r = {1, 1, 1, 1};
        for (int i = 0; i < s.length; i++) r[4 - s.length + i] = s[i];
        return r;
    }

    private void conv(int xi, int wi, int bi, int oi, int[] p, boolean depthwise) {
        final float[] x = data[xi], w = data[wi], bias = bi >= 0 ? data[bi] : null, o = data[oi];
        int[] xs = dims4(shapes[xi]), ws = shapes[wi], os = dims4(shapes[oi]);
        final int H = xs[1], W = xs[2], C = xs[3];
        final int KH = ws[1], KW = ws[2];
        final int OH = os[1], OW = os[2], OC = os[3];
        final int sw = p[1], sh = p[2], a = p[3], dw = Math.max(1, p[4]), dh = Math.max(1, p[5]);
        int padT = 0, padL = 0;
        if (p[0] == 0) { // SAME
            int th = Math.max((OH - 1) * sh + (KH - 1) * dh + 1 - H, 0);
            int tw = Math.max((OW - 1) * sw + (KW - 1) * dw + 1 - W, 0);
            padT = th / 2; padL = tw / 2;
        }
        final int pT = padT, pL = padL;
        final boolean pointwise = !depthwise && KH == 1 && KW == 1 && sh == 1 && sw == 1 && pT == 0 && pL == 0;
        final int mult = depthwise ? OC / C : 1;
        Runnable[] jobs = new Runnable[THREADS];
        final int rowsPer = (OH + THREADS - 1) / THREADS;
        for (int t = 0; t < THREADS; t++) {
            final int y0 = t * rowsPer, y1 = Math.min(OH, y0 + rowsPer);
            jobs[t] = () -> {
                for (int oy = y0; oy < y1; oy++) {
                    for (int ox = 0; ox < OW; ox++) {
                        int ob = (oy * OW + ox) * OC;
                        if (pointwise) {
                            int xb = (oy * W + ox) * C;
                            for (int oc = 0, wb = 0; oc < OC; oc++, wb += C) {
                                float s = bias != null ? bias[oc] : 0f;
                                for (int c = 0; c < C; c++) s += x[xb + c] * w[wb + c];
                                o[ob + oc] = act(s, a);
                            }
                            continue;
                        }
                        for (int oc = 0; oc < OC; oc++) o[ob + oc] = bias != null ? bias[oc] : 0f;
                        for (int ky = 0; ky < KH; ky++) {
                            int iy = oy * sh - pT + ky * dh;
                            if (iy < 0 || iy >= H) continue;
                            for (int kx = 0; kx < KW; kx++) {
                                int ix = ox * sw - pL + kx * dw;
                                if (ix < 0 || ix >= W) continue;
                                int xb = (iy * W + ix) * C;
                                if (depthwise) {
                                    int wb = (ky * KW + kx) * OC;
                                    if (mult == 1) {
                                        for (int c = 0; c < C; c++) o[ob + c] += x[xb + c] * w[wb + c];
                                    } else {
                                        for (int oc = 0; oc < OC; oc++) o[ob + oc] += x[xb + oc / mult] * w[wb + oc];
                                    }
                                } else {
                                    for (int oc = 0; oc < OC; oc++) {
                                        int wb = ((oc * KH + ky) * KW + kx) * C;
                                        float s = 0f;
                                        for (int c = 0; c < C; c++) s += x[xb + c] * w[wb + c];
                                        o[ob + oc] += s;
                                    }
                                }
                            }
                        }
                        if (a != 0) for (int oc = 0; oc < OC; oc++) o[ob + oc] = act(o[ob + oc], a);
                    }
                }
            };
        }
        runAll(jobs, (long) OH * OW * OC * KH * KW * (depthwise ? 1 : C));
    }

    private static void runAll(Runnable[] jobs, long work) {
        if (THREADS == 1 || work < 200_000) {
            for (Runnable r : jobs) r.run();
            return;
        }
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 1; i < jobs.length; i++) fs.add(pool().submit(jobs[i]));
        jobs[0].run();
        try {
            for (Future<?> f : fs) f.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void binary(int op, int ai, int bi, int oi, int a) {
        float[] A = data[ai], B = data[bi], O = data[oi];
        int n = O.length;
        if (A.length == n && B.length == n) {
            for (int i = 0; i < n; i++) O[i] = act(f(op, A[i], B[i]), a);
        } else if (A.length == n && n % B.length == 0) {
            int m = B.length;
            for (int i = 0; i < n; i++) O[i] = act(f(op, A[i], B[i % m]), a);
        } else if (B.length == n && n % A.length == 0) {
            int m = A.length;
            for (int i = 0; i < n; i++) O[i] = act(f(op, A[i % m], B[i]), a);
        } else {
            throw new IllegalStateException("unsupported broadcast");
        }
    }

    private static float f(int op, float x, float y) {
        return op == ADD ? x + y : op == SUB ? x - y : x * y;
    }

    private void pad(int xi, int oi, int[] p) {
        float[] x = data[xi], o = data[oi];
        int[] xs = dims4(shapes[xi]), os = dims4(shapes[oi]);
        int off = 4 - shapes[xi].length;
        int[] before = new int[4];
        for (int d = 0; d < shapes[xi].length; d++) before[d + off] = p[2 * d];
        java.util.Arrays.fill(o, 0f);
        int C = xs[3], OC = os[3];
        for (int n = 0; n < xs[0]; n++)
            for (int y = 0; y < xs[1]; y++)
                for (int xx = 0; xx < xs[2]; xx++) {
                    int src = ((n * xs[1] + y) * xs[2] + xx) * C;
                    int dst = (((n + before[0]) * os[1] + y + before[1]) * os[2] + xx + before[2]) * OC + before[3];
                    System.arraycopy(x, src, o, dst, C);
                }
    }

    private void maxPool(int xi, int oi, int[] p) {
        float[] x = data[xi], o = data[oi];
        int[] xs = dims4(shapes[xi]), os = dims4(shapes[oi]);
        int H = xs[1], W = xs[2], C = xs[3], OH = os[1], OW = os[2];
        int sw = p[1], sh = p[2], fw = p[3], fh = p[4], a = p[5];
        int pT = 0, pL = 0;
        if (p[0] == 0) {
            pT = Math.max((OH - 1) * sh + fh - H, 0) / 2;
            pL = Math.max((OW - 1) * sw + fw - W, 0) / 2;
        }
        for (int oy = 0; oy < OH; oy++)
            for (int ox = 0; ox < OW; ox++)
                for (int c = 0; c < C; c++) {
                    float m = Float.NEGATIVE_INFINITY;
                    for (int ky = 0; ky < fh; ky++) {
                        int iy = oy * sh - pT + ky;
                        if (iy < 0 || iy >= H) continue;
                        for (int kx = 0; kx < fw; kx++) {
                            int ix = ox * sw - pL + kx;
                            if (ix < 0 || ix >= W) continue;
                            float v = x[(iy * W + ix) * C + c];
                            if (v > m) m = v;
                        }
                    }
                    o[(oy * OW + ox) * C + c] = act(m, a);
                }
    }

    private void concat(int[] in, int oi, int axis, int a) {
        float[] o = data[oi];
        int[] os = shapes[oi];
        int outer = 1;
        for (int d = 0; d < axis; d++) outer *= os[d];
        int pos = 0;
        for (int ob = 0; ob < outer; ob++) {
            for (int t : in) {
                int chunk = data[t].length / outer;
                System.arraycopy(data[t], ob * chunk, o, pos, chunk);
                pos += chunk;
            }
        }
        if (a != 0) for (int i = 0; i < o.length; i++) o[i] = act(o[i], a);
    }

    private void resize(int xi, int oi, boolean align, boolean half) {
        float[] x = data[xi], o = data[oi];
        int[] xs = dims4(shapes[xi]), os = dims4(shapes[oi]);
        int H = xs[1], W = xs[2], C = xs[3], OH = os[1], OW = os[2];
        float sy = align && OH > 1 ? (H - 1f) / (OH - 1) : (float) H / OH;
        float sx = align && OW > 1 ? (W - 1f) / (OW - 1) : (float) W / OW;
        for (int oy = 0; oy < OH; oy++) {
            float fy = half ? (oy + 0.5f) * sy - 0.5f : oy * sy;
            int y0 = Math.max((int) Math.floor(fy), 0), y1 = Math.min((int) Math.ceil(fy), H - 1);
            float wy = fy - (float) Math.floor(fy);
            for (int ox = 0; ox < OW; ox++) {
                float fx = half ? (ox + 0.5f) * sx - 0.5f : ox * sx;
                int x0 = Math.max((int) Math.floor(fx), 0), x1 = Math.min((int) Math.ceil(fx), W - 1);
                float wx = fx - (float) Math.floor(fx);
                int a = (y0 * W + x0) * C, b = (y0 * W + x1) * C, c = (y1 * W + x0) * C, d = (y1 * W + x1) * C;
                int ob = (oy * OW + ox) * C;
                for (int ch = 0; ch < C; ch++) {
                    float top = x[a + ch] + (x[b + ch] - x[a + ch]) * wx;
                    float bot = x[c + ch] + (x[d + ch] - x[c + ch]) * wx;
                    o[ob + ch] = top + (bot - top) * wy;
                }
            }
        }
    }

    private void l2norm(int xi, int oi) {
        float[] x = data[xi], o = data[oi];
        int[] s = shapes[xi];
        int d = s[s.length - 1];
        for (int b = 0; b < x.length; b += d) {
            double ss = 0;
            for (int i = 0; i < d; i++) ss += x[b + i] * x[b + i];
            float inv = (float) (1.0 / Math.sqrt(Math.max(ss, 1e-12)));
            for (int i = 0; i < d; i++) o[b + i] = x[b + i] * inv;
        }
    }
}
