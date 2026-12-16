package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Error log kept on the phone: crashes and errors the app caught and survived. Added to "Report a
 * problem" emails so problems on any phone can be fixed. Holds no photos, faces or personal data.
 */
public final class ErrorLog {
    private static final int MAX = 40;
    private static Context app;
    private static String lastKey = "";
    private static long lastAt;

    private ErrorLog() {}

    public static void init(Context c) { app = c.getApplicationContext(); }

    private static SharedPreferences sp() { return app.getSharedPreferences("errorlog", Context.MODE_PRIVATE); }

    public static synchronized void record(String where, Throwable t) {
        if (app == null || t == null) return;
        try {
            String key = where + t.getClass().getName() + String.valueOf(t.getMessage());
            long now = System.currentTimeMillis();
            if (key.equals(lastKey) && now - lastAt < 60_000) return;   // same error repeating: once a minute
            lastKey = key;
            lastAt = now;
            StringBuilder st = new StringBuilder();
            Throwable c = t;
            for (int depth = 0; c != null && depth < 3; depth++, c = c.getCause()) {
                st.append(depth == 0 ? "" : "Caused by: ").append(c).append('\n');
                StackTraceElement[] el = c.getStackTrace();
                for (int i = 0; i < Math.min(8, el.length); i++) st.append("  at ").append(el[i]).append('\n');
            }
            JSONArray a = new JSONArray(sp().getString("log", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", now);
            o.put("w", where);
            o.put("s", st.toString());
            o.put("v", com.eyeguard.app.Updater.installedName(app));
            a.put(o);
            JSONArray keep = new JSONArray();
            for (int i = Math.max(0, a.length() - MAX); i < a.length(); i++) keep.put(a.get(i));
            // commit() (not apply) so a crash entry is written before the app process ends
            sp().edit().putString("log", keep.toString()).commit();
        } catch (Throwable ignored) {}
    }

    /** Entries newer than {@code after} (oldest first, at most {@code max}), for the error report to the server. */
    public static synchronized JSONArray since(long after, int max) {
        JSONArray out = new JSONArray();
        if (app == null) return out;
        try {
            JSONArray a = new JSONArray(sp().getString("log", "[]"));
            for (int i = 0; i < a.length() && out.length() < max; i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optLong("t") > after) out.put(o);
            }
        } catch (Exception ignored) {}
        return out;
    }

    /** Newest first, as text for a problem report. */
    public static synchronized String text(int max) {
        if (app == null) return "";
        try {
            JSONArray a = new JSONArray(sp().getString("log", "[]"));
            if (a.length() == 0) return "No errors recorded.";
            StringBuilder b = new StringBuilder();
            java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance();
            for (int i = a.length() - 1, n = 0; i >= 0 && n < max; i--, n++) {
                JSONObject o = a.getJSONObject(i);
                b.append("[").append(df.format(new java.util.Date(o.optLong("t")))).append(" · ").append(o.optString("v"))
                        .append(" · ").append(o.optString("w")).append("]\n").append(o.optString("s")).append('\n');
            }
            return b.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
