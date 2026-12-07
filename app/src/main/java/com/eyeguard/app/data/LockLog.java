package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** App Lock report: which locked app was opened, when, by whom, and what happened. Kept on the phone only. */
public final class LockLog {
    public static final String BLOCKED = "blocked", PIN = "pin", WRONG_PIN = "wrong", PARENT_FACE = "face";
    private static final int MAX = 300;

    public static final class Entry {
        public long time;
        public String pkg, app, who, result;
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("applock_log", Context.MODE_PRIVATE);
    }

    public static synchronized List<Entry> all(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("log", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {      // newest first
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.time = o.optLong("t");
                e.pkg = o.optString("p");
                e.app = o.optString("a");
                e.who = o.optString("w");
                e.result = o.optString("r");
                out.add(e);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static synchronized void add(Context c, String pkg, String app, String who, String result) {
        try {
            JSONArray a = new JSONArray(sp(c).getString("log", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("p", pkg);
            o.put("a", app);
            o.put("w", who == null ? "" : who);
            o.put("r", result);
            a.put(o);
            JSONArray keep = new JSONArray();
            for (int i = Math.max(0, a.length() - MAX); i < a.length(); i++) keep.put(a.get(i));
            sp(c).edit().putString("log", keep.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** Fills in who it was on the newest entry for this app, once the face has been recognised. */
    public static synchronized void setWhoOfLast(Context c, String pkg, String who) {
        try {
            JSONArray a = new JSONArray(sp(c).getString("log", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.getJSONObject(i);
                if (pkg.equals(o.optString("p"))) {
                    if (o.optString("w").isEmpty()) { o.put("w", who); sp(c).edit().putString("log", a.toString()).apply(); }
                    return;
                }
            }
        } catch (Exception ignored) {}
    }

    public static int countToday(Context c) {
        long start = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        int n = 0;
        for (Entry e : all(c)) if (e.time >= start && BLOCKED.equals(e.result)) n++;
        return n;
    }

    public static synchronized void clear(Context c) { sp(c).edit().remove("log").apply(); }
}
