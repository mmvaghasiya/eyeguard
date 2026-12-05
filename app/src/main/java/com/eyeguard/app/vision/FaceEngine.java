package com.eyeguard.app.vision;

import com.eyeguard.app.nn.NnModel;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Loads both neural networks once and offers detection (with a zoomed second pass) and embeddings. */
public final class FaceEngine {
    public interface Opener { InputStream open(String name) throws IOException; }

    private static FaceEngine instance;
    public final BlazeFace detector;
    public final FaceEmbedder embedder;

    private FaceEngine(Opener o) throws IOException {
        detector = new BlazeFace(new NnModel(o.open("face_detection_short_range.nnm")));
        embedder = new FaceEmbedder(new NnModel(o.open("mobile_face_net.nnm")));
    }

    public static synchronized FaceEngine get(Opener o) throws IOException {
        if (instance == null) instance = new FaceEngine(o);
        return instance;
    }

    /**
     * Detects faces. When nothing is found in the whole frame, looks again at the central part of the
     * frame, which makes faces at about 2-3 ft big enough to be found.
     */
    public synchronized List<Face> detect(ImageSource img, boolean zoomPass) {
        List<Face> faces = detector.detect(img);
        if (faces.isEmpty() && zoomPass) {
            int w = img.width(), h = img.height();
            int cw = Math.round(w * 0.62f), ch = Math.round(h * 0.62f);
            CropSource crop = new CropSource(img, (w - cw) / 2, Math.round((h - ch) * 0.4f), cw, ch);
            faces = detector.detect(crop);
            for (Face f : faces) crop.toParent(f);
        }
        return faces;
    }

    public synchronized float[] embed(ImageSource img, Face f) {
        return embedder.embed(img, f);
    }
}
