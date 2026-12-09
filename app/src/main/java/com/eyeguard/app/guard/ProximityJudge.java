package com.eyeguard.app.guard;

import com.eyeguard.app.data.Distance;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Rules;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.vision.Face;
import com.eyeguard.app.vision.FaceEngine;
import com.eyeguard.app.vision.ImageSource;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Decides, frame by frame, whether any face is closer than it is allowed to be. Faces are followed
 * between frames so the slower recognition runs only now and then. While a face is not yet
 * recognised it is judged against every possible person's rules, so protection never waits.
 */
public final class ProximityJudge {
    public static final class Seen {
        public Face face;
        public String label;
        /** Whose rules apply: a person id, or Stats.EVERYONE; null = nobody (ignored). */
        public String who;
        public Person person;
        public Rules rules;
        public float feet, limit;
        public boolean tooClose, facing, ignored, recognised;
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
        long lastCheck, lastSeen, strongAt;
        // identity votes: the same answer twice in a row (once if very clear) before trusting it
        Person votePerson;
        int votes;
    }

    private final List<Track> tracks = new ArrayList<>();
    private static final long RECHECK_MS = 3000, FORGET_MS = 1500;

    public synchronized void reset() { tracks.clear(); }

    public synchronized Result judge(List<Face> faces, ImageSource img, float focalPx, Store st, FaceEngine eng, long now) {
        Result r = new Result();
        List<Person> people = new ArrayList<>();
        for (Person p : st.people) if (!p.faces.isEmpty()) people.add(p);

        // 1. follow faces between frames
        Track[] tf = new Track[faces.size()];
        List<Track> free = new ArrayList<>(tracks);
        for (int i = 0; i < faces.size(); i++) {
            Face f = faces.get(i);
            Track best = null;
            float bd = Float.MAX_VALUE;
            for (Track t : free) {
                float d = (float) Math.hypot(t.cx - f.cx(), t.cy - f.cy());
                if (d < Math.max(t.w, f.width()) * 0.7f && d < bd) { bd = d; best = t; }
            }
            if (best == null) { best = new Track(); tracks.add(best); } else free.remove(best);
            best.cx = f.cx(); best.cy = f.cy(); best.w = f.width(); best.lastSeen = now;
            tf[i] = best;
        }
        for (Iterator<Track> it = tracks.iterator(); it.hasNext(); ) if (now - it.next().lastSeen > FORGET_MS) it.remove();

        final float margin = st.sensitivityMargin();
        float maxLimit = st.everyone.enabled ? st.everyone.limitFt : 0;
        for (Person p : people) if (p.rules.enabled) maxLimit = Math.max(maxLimit, p.rules.limitFt);
        // breaks need to know who is watching even when far away
        boolean anyBreaks = st.everyone.breakEveryMin > 0;
        for (Person p : people) anyBreaks |= p.rules.enabled && p.rules.breakEveryMin > 0;

        // 2. recognise at most one face per frame: the nearest one that needs it
        if (people.isEmpty()) {
            for (Track t : tf) { t.resolved = true; t.person = null; }
        } else if (eng != null && img != null) {
            int pick = -1;
            float pd = Float.MAX_VALUE;
            for (int i = 0; i < faces.size(); i++) {
                Track t = tf[i];
                Face f = faces.get(i);
                if (!f.trusted || now - t.lastCheck < (t.resolved ? RECHECK_MS : 450)) continue;
                float d = Distance.feet(f, focalPx, null);
                if ((anyBreaks || d < maxLimit * 2.5f) && d < pd) { pd = d; pick = i; }
            }
            if (pick >= 0) {
                Track t = tf[pick];
                Face f = faces.get(pick);
                float[] code = eng.embed(img, f);
                t.lastCheck = now;
                // Only a clear, sharp, not-too-small, not-sideways view may decide who it is.
                boolean good = eng.embedder.lastSharpness >= 0.05f && f.width() >= 48
                        && f.noseBalance() > 0.22f && f.noseBalance() < 0.78f;
                Store.Match m = good ? st.match(code) : null;
                if (m != null && m.sure) {
                    if (t.votePerson == m.person && t.votes > 0) t.votes++; else { t.votePerson = m.person; t.votes = 1; }
                    int needed = m.person != null && m.score >= 0.70f ? 1 : 2;
                    if (t.votes >= needed) { t.person = m.person; t.resolved = true; }
                    else if (t.resolved && t.person != m.person) t.resolved = false;   // answers disagree: be strict
                }
            }
        }

        // 3. judge each face against the rules that could apply to it
        for (int i = 0; i < faces.size(); i++) {
            Face f = faces.get(i);
            Track t = tf[i];
            Seen s = new Seen();
            s.face = f;
            s.facing = f.eyesFacing() || !f.trusted;
            s.recognised = t.resolved;
            List<Person> cands = new ArrayList<>();
            boolean everyone;
            if (t.resolved) {
                if (t.person != null && t.person.rules.enabled) cands.add(t.person);
                everyone = t.person == null && st.everyone.enabled;
            } else {
                for (Person p : people) if (p.rules.enabled) cands.add(p);
                everyone = st.everyone.enabled;
            }
            float worst = 99f;
            for (Person p : cands) {
                float d = Distance.feet(f, focalPx, p);
                float ratio = d / (p.rules.limitFt * margin);
                if (ratio < worst) { worst = ratio; s.feet = d; s.limit = p.rules.limitFt; s.rules = p.rules; s.person = p; s.who = p.id; }
            }
            if (everyone) {
                float d = Distance.feet(f, focalPx, null);
                float ratio = d / (st.everyone.limitFt * margin);
                if (ratio < worst) { worst = ratio; s.feet = d; s.limit = st.everyone.limitFt; s.rules = st.everyone; s.person = null; s.who = Stats.EVERYONE; }
            }
            if (worst >= 99f) {
                s.ignored = true;
                s.feet = Distance.feet(f, focalPx, t.person);
                s.label = t.person != null ? t.person.name + " (off)" : "Not protected";
            } else if (t.resolved) {
                s.label = t.person != null ? t.person.name : "Someone else";
            } else {
                s.label = "Checking who…";
            }
            if (st.requireFacing && !s.facing) s.ignored = true;
            // Faces only. A weak detection counts only where a clear face was seen a moment ago (a face
            // partly covered by a hand); on its own it is a pattern, toy or poster and is ignored.
            // (a face turned sideways or cut off at the edge often has an odd shape, so 0.65 is enough there)
            boolean strong = f.score >= 0.6f && (f.trusted || f.score >= 0.65f);
            if (strong) t.strongAt = now;
            else if (now - t.strongAt > 1500) { s.ignored = true; s.label = "Not a face"; }
            s.tooClose = !s.ignored && worst < 1f;
            if (!s.ignored && worst < r.worstRatio) { r.worstRatio = worst; r.worst = s; }
            r.tooClose |= s.tooClose;
            r.seen.add(s);
        }
        return r;
    }
}
