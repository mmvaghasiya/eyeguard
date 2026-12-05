package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All saved people and settings (kept only on this phone). */
public final class Store {
    public static final int MODE_DARK = 0, MODE_LOCK = 1, MODE_DARK_THEN_LOCK = 2;
    public static final float MATCH_THRESHOLD = 0.55f;
    public static final int MAX_FACES = 40;

    private static Store instance;
    private final SharedPreferences sp;
    public final List<Person> people = new ArrayList<>();

    public boolean unknownOn = true;
    public float unknownFt = 1.0f;
    public int mode = MODE_DARK;
    public int lockDelaySec = 5;
    public boolean pauseMedia = true;
    public boolean requireFacing = true;
    public boolean wantRunning = false;
    public String pinHash = "";

    private Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        load();
    }

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c);
        return instance;
    }

    /** Re-read from disk (the service and screens share this object in one process, so rarely needed). */
    public synchronized void load() {
        unknownOn = sp.getBoolean("unknownOn", true);
        unknownFt = sp.getFloat("unknownFt", 1.0f);
        mode = sp.getInt("mode", MODE_DARK);
        lockDelaySec = sp.getInt("lockDelay", 5);
        pauseMedia = sp.getBoolean("pauseMedia", true);
        requireFacing = sp.getBoolean("requireFacing", true);
        wantRunning = sp.getBoolean("wantRunning", false);
        pinHash = sp.getString("pin", "");
        people.clear();
        try {
            JSONArray arr = new JSONArray(sp.getString("people", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Person p = new Person();
                p.id = o.getString("id");
                p.name = o.optString("name");
                p.limitFt = (float) o.optDouble("limit", 1.5);
                p.kEye = (float) o.optDouble("kEye", 0);
                p.kFace = (float) o.optDouble("kFace", 0);
                JSONArray fs = o.optJSONArray("faces");
                if (fs != null) for (int j = 0; j < fs.length(); j++) p.faces.add(decode(fs.getString(j)));
                people.add(p);
            }
        } catch (Exception ignored) {
        }
    }

    public synchronized void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Person p : people) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("limit", p.limitFt);
                o.put("kEye", p.kEye);
                o.put("kFace", p.kFace);
                JSONArray fs = new JSONArray();
                for (float[] f : p.faces) fs.put(encode(f));
                o.put("faces", fs);
                arr.put(o);
            }
            sp.edit()
                    .putString("people", arr.toString())
                    .putBoolean("unknownOn", unknownOn)
                    .putFloat("unknownFt", unknownFt)
                    .putInt("mode", mode)
                    .putInt("lockDelay", lockDelaySec)
                    .putBoolean("pauseMedia", pauseMedia)
                    .putBoolean("requireFacing", requireFacing)
                    .putBoolean("wantRunning", wantRunning)
                    .putString("pin", pinHash)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public synchronized Person newPerson() {
        Person p = new Person();
        p.id = UUID.randomUUID().toString();
        p.name = "Person " + (people.size() + 1);
        people.add(p);
        return p;
    }

    public synchronized Person find(String id) {
        for (Person p : people) if (p.id.equals(id)) return p;
        return null;
    }

    public synchronized void remove(Person p) { people.remove(p); }

    /** Best matching saved person for a face vector, or null when it is nobody we know. */
    public synchronized Person match(float[] emb, float[] bestScoreOut) {
        Person best = null;
        float bs = -1;
        for (Person p : people)
            for (float[] f : p.faces) {
                float s = com.eyeguard.app.vision.FaceEmbedder.cosine(emb, f);
                if (s > bs) { bs = s; best = p; }
            }
        if (bestScoreOut != null) bestScoreOut[0] = bs;
        return bs >= MATCH_THRESHOLD ? best : null;
    }

    public boolean hasPin() { return pinHash != null && !pinHash.isEmpty(); }

    public boolean checkPin(String pin) { return hash(pin).equals(pinHash); }

    public void setPin(String pin) { pinHash = pin == null || pin.isEmpty() ? "" : hash(pin); save(); }

    private static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("eyeguard:" + s).getBytes("UTF-8"));
            return Base64.encodeToString(d, Base64.NO_WRAP);
        } catch (Exception e) {
            return s;
        }
    }

    private static String encode(float[] f) {
        ByteBuffer b = ByteBuffer.allocate(f.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.asFloatBuffer().put(f);
        return Base64.encodeToString(b.array(), Base64.NO_WRAP);
    }

    private static float[] decode(String s) {
        byte[] d = Base64.decode(s, Base64.NO_WRAP);
        float[] f = new float[d.length / 4];
        ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(f);
        return f;
    }
}
