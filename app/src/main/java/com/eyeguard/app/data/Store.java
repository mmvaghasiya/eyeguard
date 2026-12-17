package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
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
    public static final float MATCH_THRESHOLD = 0.55f;
    public static final int MAX_FACES = 40;
    public static final int SPEED_SAVER = 0, SPEED_BALANCED = 1, SPEED_FAST = 2;

    private static Store instance;
    private final SharedPreferences sp;
    public final List<Person> people = new ArrayList<>();
    public final Stats stats;

    /** Settings for faces that are not one of the people above. */
    public Rules everyone = new Rules();
    public int speed = SPEED_BALANCED;
    /** 0 normal, 1 high (default), 2 maximum: how early and how readily a close face triggers. */
    public int sensitivity = 1;
    /** Block when the camera is covered, or when a face that was too close slips out of view. */
    public boolean strict = true;
    public boolean requireFacing = false;
    /** true = protect only while one of {@link #apps} is open; false = in every app. */
    public boolean onlyChosenApps = true;
    public final java.util.Set<String> apps = new java.util.LinkedHashSet<>();
    /** 0 = check all the time; otherwise seconds between short camera checks (saves battery). */
    public int checkEverySec = DEFAULT_CHECK_SEC;
    // ---- App Lock (off until a parent turns it on)
    /** Safe distance given to each new child (chosen in setup; changeable per child). */
    public float childFt = 1.5f;
    /** Screen time and who the phone is for, from the setup questions (new children get these). */
    public int defaultDailyMin = 0, defaultWeekendMin = 0;
    /** 0 = a child's phone, 1 = shared by child and parent, 2 = only my own eyes. */
    public int usedBy = 0;
    /** In a dark room: 0 = same as daytime, 1 = fewer false alarms (default), 2 = pause eye checks. */
    public int darkMode = 1;
    /** First give a 3-second "move back" countdown before the screen goes dark (again after 2 minutes). */
    public boolean gentleFirst = true;
    /** Keep darkening during phone and video calls (default). Off = no warnings while a call is on. */
    public boolean protectInCalls = true;
    /** Bedtime: kids' apps are blocked between these times (minutes since midnight). */
    public boolean bedtimeOn = false;
    /** Paused from the parent's phone: kids' apps blocked until the parent resumes. */
    public boolean remotePause = false;
    /** Paused by a parent with the PIN until this time (ms since epoch); 0 = not paused. */
    public long pausedUntil = 0;
    /** "" = everything paused; otherwise only this app is paused. */
    public String pausedPkg = "";
    public int bedStartMin = 21 * 60 + 30, bedEndMin = 6 * 60 + 30;

    /** Bedtime or any daily screen-time limit is set. */
    public boolean timeRulesOn() {
        if (bedtimeOn || remotePause || everyone.dailyLimitMin > 0) return true;
        for (Person p : people) if (!p.parent && p.rules.dailyLimitMin > 0) return true;
        return false;
    }
    /** Add apps that are used a lot today to the protected apps (never ones the parent removed). */
    public boolean autoAddApps = true;
    public int autoAddMinutes = 30;
    public final java.util.Set<String> removedApps = new java.util.LinkedHashSet<>();
    public boolean appLockOn = false;
    public final java.util.Set<String> lockedApps = new java.util.LinkedHashSet<>();
    /** false = the parent PIN opens a locked app; true = a parent's face opens it too (PIN still works). */
    public boolean lockParentFace = false;
    /** Per app: how a locked app opens. Missing = the general setting above. */
    public static final int LOCK_PIN = 0, LOCK_FACE_OR_PIN = 1, LOCK_FACE_ONLY = 2;
    public final java.util.Map<String, Integer> lockModes = new java.util.HashMap<>();

    /** Per locked app: ids of the people whose face may open it. Missing or empty = every parent. */
    public final java.util.Map<String, java.util.Set<String>> lockWho = new java.util.HashMap<>();

    /** May this recognised person open this locked app with their face? */
    public boolean canOpen(String pkg, Person p) {
        if (p == null) return false;
        java.util.Set<String> who = pkg == null ? null : lockWho.get(pkg);
        return who == null || who.isEmpty() ? p.parent : who.contains(p.id);
    }

    private String lockWhoJson() {
        JSONObject o = new JSONObject();
        try { for (java.util.Map.Entry<String, java.util.Set<String>> e : lockWho.entrySet()) o.put(e.getKey(), new JSONArray(e.getValue())); }
        catch (Exception ignored) {}
        return o.toString();
    }

    public int lockModeFor(String pkg) {
        Integer m = lockModes.get(pkg);
        return m != null ? m : (lockParentFace ? LOCK_FACE_OR_PIN : LOCK_PIN);
    }
    /** Best balance: battery stays low, and a face near the limit switches to non-stop checking. */
    public static final int DEFAULT_CHECK_SEC = 15;
    /** Popular video, social and game apps, ticked by default when installed. */
    public static final String[] POPULAR_APPS = {
            "com.google.android.youtube", "com.google.android.apps.youtube.kids", "com.netflix.mediaclient",
            "com.instagram.android", "com.snapchat.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.facebook.katana", "com.whatsapp", "in.startv.hotstar", "com.jio.jioplay.tv", "com.jio.media.ondemand",
            "com.amazon.avod.thirdpartyclient", "com.mxtech.videoplayer.ad", "com.graymatrix.did", "com.sonyliv",
            "com.roblox.client", "com.mojang.minecraftpe", "com.dts.freefireth", "com.dts.freefiremax", "com.pubg.imobile",
            "com.supercell.clashofclans", "com.kiloo.subwaysurf", "com.outfit7.mytalkingtomfree", "com.discord",
            "com.twitch.android.app", "com.google.android.apps.youtube.music", "com.spotify.music", "org.telegram.messenger"};
    public boolean wantRunning = false;
    public boolean setupDone = false;
    public String pinHash = "";
    /** Parent recently entered the PIN: settings screens are allowed until this time (elapsedRealtime). */
    public static volatile long parentUntil;

    private Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        stats = new Stats(sp);
        load();
    }

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c);
        return instance;
    }

    public synchronized void load() {
        int legacyMode = sp.getInt("mode", Rules.DARK);
        Rules legacy = new Rules();
        legacy.action = legacyMode;
        legacy.pauseMedia = sp.getBoolean("pauseMedia", true);
        legacy.lockDelaySec = sp.getInt("lockDelay", 5);
        try {
            if (sp.contains("everyone")) everyone = Rules.fromJson(new JSONObject(sp.getString("everyone", "{}")), legacy);
            else {
                everyone = legacy;
                everyone.enabled = sp.getBoolean("unknownOn", true);
                everyone.limitFt = sp.getFloat("unknownFt", 1.0f);
            }
        } catch (Exception e) {
            everyone = legacy;
        }
        speed = sp.getInt("speed", SPEED_BALANCED);
        sensitivity = sp.getInt("sensitivity", 1);
        strict = sp.getBoolean("strict", true);
        requireFacing = sp.getBoolean("requireFacing2", false);
        onlyChosenApps = sp.getBoolean("onlyChosenApps", true);
        checkEverySec = sp.getInt("checkEvery2", DEFAULT_CHECK_SEC);
        appLockOn = sp.getBoolean("appLockOn", false);
        childFt = sp.getFloat("childFt", 1.5f);
        defaultDailyMin = sp.getInt("defaultDailyMin", 0);
        defaultWeekendMin = sp.getInt("defaultWeekendMin", 0);
        usedBy = sp.getInt("usedBy", 0);
        darkMode = sp.getInt("darkMode", 1);
        gentleFirst = sp.getBoolean("gentleFirst", true);
        protectInCalls = sp.getBoolean("protectInCalls", true);
        bedtimeOn = sp.getBoolean("bedtimeOn", false);
        remotePause = sp.getBoolean("remotePause", false);
        pausedUntil = sp.getLong("pausedUntil", 0);
        pausedPkg = sp.getString("pausedPkg", "");
        bedStartMin = sp.getInt("bedStart", bedStartMin);
        bedEndMin = sp.getInt("bedEnd", bedEndMin);
        autoAddApps = sp.getBoolean("autoAddApps", true);
        autoAddMinutes = sp.getInt("autoAddMinutes", 30);
        removedApps.clear();
        try {
            JSONArray ra = new JSONArray(sp.getString("removedApps", "[]"));
            for (int i = 0; i < ra.length(); i++) removedApps.add(ra.getString(i));
        } catch (Exception ignored) {}
        lockParentFace = sp.getBoolean("lockParentFace", false);
        lockModes.clear();
        try {
            JSONObject lm = new JSONObject(sp.getString("lockModes", "{}"));
            java.util.Iterator<String> it = lm.keys();
            while (it.hasNext()) { String k = it.next(); lockModes.put(k, lm.getInt(k)); }
        } catch (Exception ignored) {}
        lockWho.clear();
        try {
            JSONObject lw = new JSONObject(sp.getString("lockWho", "{}"));
            java.util.Iterator<String> it2 = lw.keys();
            while (it2.hasNext()) {
                String k = it2.next();
                JSONArray a = lw.getJSONArray(k);
                java.util.Set<String> set = new java.util.LinkedHashSet<>();
                for (int j = 0; j < a.length(); j++) set.add(a.getString(j));
                lockWho.put(k, set);
            }
        } catch (Exception ignored) {}
        lockedApps.clear();
        try {
            JSONArray la = new JSONArray(sp.getString("lockedApps", "[]"));
            for (int i = 0; i < la.length(); i++) lockedApps.add(la.getString(i));
        } catch (Exception ignored) {}
        apps.clear();
        if (sp.contains("apps")) {
            try {
                JSONArray a = new JSONArray(sp.getString("apps", "[]"));
                for (int i = 0; i < a.length(); i++) apps.add(a.getString(i));
            } catch (Exception ignored) {}
        } else {
            java.util.Collections.addAll(apps, POPULAR_APPS);
        }
        wantRunning = sp.getBoolean("wantRunning", false);
        setupDone = sp.getBoolean("setupDone", false);
        pinHash = sp.getString("pin", "");
        people.clear();
        try {
            JSONArray arr = new JSONArray(sp.getString("people", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Person p = new Person();
                p.id = o.getString("id");
                p.name = o.optString("name");
                Rules def = Rules.fromJson(legacy.toJson(), legacy);
                def.limitFt = (float) o.optDouble("limit", 1.5);
                p.rules = Rules.fromJson(o.optJSONObject("rules"), def);
                p.kEye = (float) o.optDouble("kEye", 0);
                p.kFace = (float) o.optDouble("kFace", 0);
                p.kMouth = (float) o.optDouble("kMouth", 0);
                p.parent = o.optBoolean("parent", false);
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
                o.put("rules", p.rules.toJson());
                o.put("kEye", p.kEye);
                o.put("kFace", p.kFace);
                o.put("kMouth", p.kMouth);
                o.put("parent", p.parent);
                JSONArray fs = new JSONArray();
                for (float[] f : p.faces) fs.put(encode(f));
                o.put("faces", fs);
                arr.put(o);
            }
            sp.edit()
                    .putString("people", arr.toString())
                    .putString("everyone", everyone.toJson().toString())
                    .putInt("speed", speed)
                    .putInt("sensitivity", sensitivity)
                    .putBoolean("strict", strict)
                    .putBoolean("requireFacing2", requireFacing)
                    .putBoolean("onlyChosenApps", onlyChosenApps)
                    .putInt("checkEvery2", checkEverySec)
                    .putBoolean("appLockOn", appLockOn)
                    .putFloat("childFt", childFt)
                    .putInt("defaultDailyMin", defaultDailyMin).putInt("defaultWeekendMin", defaultWeekendMin).putInt("usedBy", usedBy)
                    .putInt("darkMode", darkMode)
                    .putBoolean("gentleFirst", gentleFirst)
                    .putBoolean("protectInCalls", protectInCalls)
                    .putBoolean("bedtimeOn", bedtimeOn).putBoolean("remotePause", remotePause).putLong("pausedUntil", pausedUntil).putString("pausedPkg", pausedPkg).putInt("bedStart", bedStartMin).putInt("bedEnd", bedEndMin)
                    .putBoolean("autoAddApps", autoAddApps)
                    .putInt("autoAddMinutes", autoAddMinutes)
                    .putString("removedApps", new JSONArray(removedApps).toString())
                    .putBoolean("lockParentFace", lockParentFace)
                    .putString("lockModes", new JSONObject(lockModes).toString())
                    .putString("lockWho", lockWhoJson())
                    .putString("lockedApps", new JSONArray(lockedApps).toString())
                    .putString("apps", new JSONArray(apps).toString())
                    .putBoolean("wantRunning", wantRunning)
                    .putBoolean("setupDone", setupDone)
                    .putString("pin", pinHash)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public synchronized Person newPerson() {
        Person p = new Person();
        p.id = UUID.randomUUID().toString();
        p.name = "Child " + (people.size() + 1);
        p.rules.limitFt = childFt;
        p.rules.action = everyone.action;
        p.rules.dailyLimitMin = defaultDailyMin;
        p.rules.weekendLimitMin = defaultWeekendMin;
        people.add(p);
        return p;
    }

    public synchronized Person find(String id) {
        if (id == null) return null;
        for (Person p : people) if (p.id.equals(id)) return p;
        return null;
    }

    public synchronized void remove(Person p) { people.remove(p); }

    /** Best matching saved person for a face vector, or null when it is nobody we know. */
    public static final class Match {
        /** Best person, or null; {@code sure} only when clearly better than everyone else. */
        public Person person;
        public float score = -1, second = -1;
        public boolean sure;
    }

    /**
     * Compares a face code with everyone saved. Each person's score is the average of their two best
     * samples (one lucky sample is not enough), and the winner must beat the next person clearly.
     */
    public synchronized Match match(float[] emb) {
        Match m = new Match();
        for (Person p : people) {
            float b1 = -1, b2 = -1;
            for (float[] f : p.faces) {
                float s = com.eyeguard.app.vision.FaceEmbedder.cosine(emb, f);
                if (s > b1) { b2 = b1; b1 = s; } else if (s > b2) b2 = s;
            }
            if (b1 < 0) continue;
            float sc = b2 < 0 ? b1 : (b1 * 0.6f + b2 * 0.4f);
            if (sc > m.score) { m.second = m.score; m.score = sc; m.person = p; }
            else if (sc > m.second) m.second = sc;
        }
        boolean clear = m.score >= MATCH_THRESHOLD && m.score - Math.max(0, m.second) >= 0.06f;
        if (!clear) m.person = m.score >= MATCH_THRESHOLD ? m.person : null;
        m.sure = clear || m.score < 0.42f;   // clearly someone, or clearly nobody saved
        if (m.score < MATCH_THRESHOLD) m.person = null;
        return m;
    }

    /** Multiplier on every safe distance: higher sensitivity reacts a little before the limit. */
    public float sensitivityMargin() {
        return sensitivity <= 0 ? 1.0f : (sensitivity == 1 ? 1.06f : 1.12f);
    }

    /** Erase all people, settings, statistics and the PIN (keeps the trial clock). */
    public synchronized void eraseAll() {
        people.clear();
        everyone = new Rules();
        speed = SPEED_BALANCED;
        sensitivity = 1;
        strict = true;
        requireFacing = false;
        onlyChosenApps = true;
        checkEverySec = DEFAULT_CHECK_SEC;
        appLockOn = false;
        lockParentFace = false;
        lockedApps.clear();
        apps.clear();
        java.util.Collections.addAll(apps, POPULAR_APPS);
        pinHash = "";
        sp.edit().clear().putBoolean("setupDone", setupDone).putBoolean("wantRunning", wantRunning).apply();
        save();
    }

    public boolean anythingProtected() {
        if (everyone.enabled) return true;
        for (Person p : people) if (p.rules.enabled) return true;
        return false;
    }

    public boolean hasPin() { return pinHash != null && !pinHash.isEmpty(); }

    public boolean checkPin(String pin) { return hash(pin).equals(pinHash); }

    // Wrong PIN tries are counted together on every PIN screen (App Lock, time's up, pause, the app),
    // so a child can't guess the PIN by moving between them. 5 wrong: wait 30 s, then 1, 2, 4 ... 10 min.
    private static int pinWrong;
    private static long pinLockedUntil;

    /** 1 = right PIN, 0 = wrong, -1 = too many wrong tries: wait {@link #pinWaitSec()} seconds. */
    public int tryPin(String pin) {
        long now = SystemClock.elapsedRealtime();
        if (now < pinLockedUntil) return -1;
        if (pin != null && !pin.isEmpty() && checkPin(pin)) { pinWrong = 0; return 1; }
        if (pin == null || pin.isEmpty()) return 0;
        pinWrong++;
        if (pinWrong % 5 == 0) pinLockedUntil = now + Math.min(600_000L, 30_000L << Math.min(5, pinWrong / 5 - 1));
        return 0;
    }

    public static long pinWaitSec() { return Math.max(0, (pinLockedUntil - SystemClock.elapsedRealtime() + 999) / 1000); }

    /** The message for a refused PIN. */
    public static String pinRefused(int result) {
        return result < 0 ? com.eyeguard.app.L.f("Too many wrong tries. Try again in %d seconds.", pinWaitSec())
                : com.eyeguard.app.L.t("Wrong PIN");
    }

    public void setPin(String pin) { pinHash = pin == null || pin.isEmpty() ? "" : hash(pin); save(); }

    public static void parentUnlocked(long ms) { parentUntil = SystemClock.elapsedRealtime() + ms; }

    public boolean parentActive() { return !hasPin() || SystemClock.elapsedRealtime() < parentUntil; }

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
