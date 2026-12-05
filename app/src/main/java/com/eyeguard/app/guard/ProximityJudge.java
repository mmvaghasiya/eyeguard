package com.eyeguard.app.guard;

import com.eyeguard.app.data.Distance;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;
import com.eyeguard.app.vision.ImageSource;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Decides, frame by frame, whether any face is closer than it is allowed to be. Faces are followed
 * between frames so the (slower) recognition runs only now and then. While a face is not yet
 * recognised it is judged against every possible person, so protection never waits for recognition.
 */
public final class ProximityJudge {
    public static final class Seen {
        public Face face;
        public String label;
        public float feet, limit;
        public boolean tooClose, facing, ignored;
    }

    public static final class Result {
        public final List<Seen> seen = new ArrayList<>();
        public boolean tooClose;
        /** Smallest distance / limit ratio among judged faces (below 1 = too close). */
        public float worstRatio = 99f;
        public Seen worst;
    }

    private static final class Track {
        float cx, cy, w;
        boolean resolved;
        Person person;
        long lastCheck, lastSeen;
    }

    private final List<Track> tracks = new ArrayList<>();
    private static final long RECHECK_MS = 4000, FORGET_MS = 1500;

    public synchronized void reset() { tracks.clear(); }

    public synchronized Result judge(List<Face> faces, ImageSource img, float focalPx, Store st, FaceEngine eng, long now) {
        Result r = new Result();
        List<Person> people = st.people;
        // 1. follow faces
        Track[] tf = new Track[faces.size()];
        List<Track> free = new ArrayList<>(tracks);
        for (int i = 0; i < faces.size(); i++) {
            Face f = faces.get(i);
            Track best = null;
            float bd = Float.MAX_VALUE;
            for (Track t : free) {
                float d = (float) Math.hypot(t.cx - f.cx(), t.cy - f.cy());
                if (d < Math.max(t.w, f.width()) * 0.6f && d < bd) { bd = d; best = t; }
            }
            if (best == null) { best = new Track(); tracks.add(best); } else free.remove(best);
            best.cx = f.cx(); best.cy = f.cy(); best.w = f.width(); best.lastSeen = now;
            tf[i] = best;
        }
        for (Iterator<Track> it = tracks.iterator(); it.hasNext(); ) if (now - it.next().lastSeen > FORGET_MS) it.remove();

        float maxLimit = st.unknownOn ? st.unknownFt : 0;
        for (Person p : people) maxLimit = Math.max(maxLimit, p.limitFt);

        // 2. recognise at most one face per frame: the nearest one that needs it
        if (people.isEmpty()) {
            for (Track t : tf) { t.resolved = true; t.person = null; }
        } else {
            int pick = -1;
            float pd = Float.MAX_VALUE;
            for (int i = 0; i < faces.size(); i++) {
                Track t = tf[i];
                if (t.resolved && now - t.lastCheck < RECHECK_MS) continue;
                float d = Distance.feet(faces.get(i), focalPx, null);
                if (d < maxLimit * 2.2f && d < pd) { pd = d; pick = i; }
            }
            if (pick >= 0 && eng != null && img != null) {
                float[] emb = eng.embed(img, faces.get(pick));
                Track t = tf[pick];
                t.person = st.match(emb, null);
                t.resolved = true;
                t.lastCheck = now;
            }
        }

        // 3. judge
        for (int i = 0; i < faces.size(); i++) {
            Face f = faces.get(i);
            Track t = tf[i];
            Seen s = new Seen();
            s.face = f;
            s.facing = f.eyesFacing();
            List<Person> cands = new ArrayList<>();
            boolean includeUnknown;
            if (t.resolved) {
                if (t.person != null) cands.add(t.person);
                includeUnknown = t.person == null && st.unknownOn;
            } else {
                cands.addAll(people);
                includeUnknown = st.unknownOn;
            }
            float worst = 99f;
            for (Person p : cands) {
                float d = Distance.feet(f, focalPx, p);
                float ratio = d / p.limitFt;
                if (ratio < worst) { worst = ratio; s.feet = d; s.limit = p.limitFt; s.label = p.name; }
            }
            if (includeUnknown) {
                float d = Distance.feet(f, focalPx, null);
                float ratio = d / st.unknownFt;
                if (ratio < worst) { worst = ratio; s.feet = d; s.limit = st.unknownFt; s.label = t.resolved ? "Unknown" : "Checking…"; }
            }
            if (worst >= 99f) {
                s.ignored = true;
                s.feet = Distance.feet(f, focalPx, t.person);
                s.label = t.person != null ? t.person.name : "Unknown (not protected)";
            } else if (t.resolved && t.person != null) {
                s.label = t.person.name;
            }
            if (st.requireFacing && !s.facing) s.ignored = true;
            s.tooClose = !s.ignored && worst < 1f;
            if (!s.ignored && worst < r.worstRatio) { r.worstRatio = worst; r.worst = s; }
            r.tooClose |= s.tooClose;
            r.seen.add(s);
        }
        return r;
    }
}
