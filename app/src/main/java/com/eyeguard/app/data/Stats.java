package com.eyeguard.app.data;

import android.content.SharedPreferences;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Today's numbers per person ("_everyone" for unknown faces): times too close, seconds blocked, seconds watching. */
public final class Stats {
    public static final String EVERYONE = "_everyone";
    private final SharedPreferences sp;
    private String day;
    private final Map<String, long[]> today = new HashMap<>();
    private long lastFlush;

    Stats(SharedPreferences sp) {
        this.sp = sp;
        load();
    }

    private static String dayKey() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    /** Start of tomorrow (local time): checked instead of formatting a date on every frame. */
    private long nextDayAt;

    private static long tomorrowStart() {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.set(java.util.Calendar.HOUR_OF_DAY, 0);
        k.set(java.util.Calendar.MINUTE, 0);
        k.set(java.util.Calendar.SECOND, 0);
        k.set(java.util.Calendar.MILLISECOND, 0);
        k.add(java.util.Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    private synchronized void load() {
        day = dayKey();
        nextDayAt = tomorrowStart();
        prune();
        today.clear();
        try {
            JSONObject o = new JSONObject(sp.getString("stats_" + day, "{}"));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                org.json.JSONArray a = o.getJSONArray(k);
                long[] r = new long[4];
                for (int i = 0; i < Math.min(4, a.length()); i++) r[i] = a.getLong(i);
                today.put(k, r);
            }
        } catch (Exception ignored) {}
    }

    private long[] row(String id) {
        long now = System.currentTimeMillis();
        if ((now >= nextDayAt || now < nextDayAt - 25 * 3600_000L) && !dayKey().equals(day)) { flush(); load(); }
        long[] r = today.get(id);
        if (r == null) { r = new long[4]; today.put(id, r); }
        return r;
    }

    public synchronized void tooClose(String id) { row(id)[0]++; maybeFlush(); }
    public synchronized void blockedMs(String id, long ms) { row(id)[1] += ms; maybeFlush(); }
    public synchronized void watchingMs(String id, long ms) { row(id)[2] += ms; maybeFlush(); }
    /** Time with a kids' app open and the screen on (for daily screen-time limits). */
    public synchronized void screenMs(String id, long ms) { if (ms > 0) { row(id)[3] += ms; maybeFlush(); } }

    /** {times too close, ms blocked, ms watching, ms screen time} for today. */
    public synchronized long[] get(String id) { return row(id).clone(); }

    private void maybeFlush() {
        long now = System.currentTimeMillis();
        if (now - lastFlush > 30000) flush();
    }

    public synchronized void flush() {
        lastFlush = System.currentTimeMillis();
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, long[]> e : today.entrySet()) {
                org.json.JSONArray a = new org.json.JSONArray();
                for (long v : e.getValue()) a.put(v);
                o.put(e.getKey(), a);
            }
            sp.edit().putString("stats_" + day, o.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** {times too close, ms blocked, ms watching, ms screen time} added up over the last 7 days (today included). */
    public synchronized long[] week(String id) {
        flush();
        long[] sum = new long[4];
        java.util.Calendar cal = java.util.Calendar.getInstance();
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
        for (int i = 0; i < 7; i++) {
            try {
                JSONObject o = new JSONObject(sp.getString("stats_" + f.format(cal.getTime()), "{}"));
                org.json.JSONArray a = o.optJSONArray(id);
                if (a != null) for (int k = 0; k < Math.min(4, a.length()); k++) sum[k] += a.getLong(k);
            } catch (Exception ignored) {}
            cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
        }
        return sum;
    }

    /** Keeps 60 days of numbers; older days are removed so the settings file stays small. */
    private void prune() {
        try {
            java.util.Calendar k = java.util.Calendar.getInstance();
            k.add(java.util.Calendar.DAY_OF_MONTH, -60);
            String oldest = new SimpleDateFormat("yyyyMMdd", Locale.US).format(k.getTime());
            SharedPreferences.Editor ed = null;
            for (String key : sp.getAll().keySet())
                if (key.startsWith("stats_") && key.length() == 14 && key.substring(6).compareTo(oldest) < 0) {
                    if (ed == null) ed = sp.edit();
                    ed.remove(key);
                }
            if (ed != null) ed.apply();
        } catch (Exception ignored) {}
    }

    public static String minutes(long ms) {
        long m = ms / 60000;
        return m >= 60 ? com.eyeguard.app.L.f("%d h %d min", m / 60, m % 60) : com.eyeguard.app.L.f("%d min", m);
    }
}
