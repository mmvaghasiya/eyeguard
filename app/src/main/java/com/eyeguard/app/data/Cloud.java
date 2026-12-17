package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import com.eyeguard.app.L;
import com.eyeguard.app.guard.TimeRules;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;

/**
 * Talks to the Eye Safe Kids server: licence and trial, payments, referral codes and the parent-child
 * phone link. Each install has a random id and secret; the server also gets a one-way hash of Android's
 * device id so the free trial is once per phone. No names, faces or photos are ever sent; a linked child
 * phone sends only the children's first names and today's minutes so the parent can see them.
 */
public final class Cloud {
    public static final String BASE = "https://eye-safe-kids.web.app/api/";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean syncing;

    private Cloud() {}

    public interface Done { void done(JSONObject reply, String error); }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("eyeguard_cloud", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ identity
    private static synchronized JSONObject ids(Context c) throws Exception {
        SharedPreferences s = sp(c);
        String did = s.getString("did", null), token = s.getString("token", null);
        if (did == null || token == null) {
            did = UUID.randomUUID().toString();
            byte[] b = new byte[32];
            new SecureRandom().nextBytes(b);
            token = hex(b);
            s.edit().putString("did", did).putString("token", token).commit();
        }
        String aid = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        JSONObject o = new JSONObject();
        o.put("did", did);
        o.put("token", token);
        o.put("hw", aid == null ? "" : sha("esk:" + aid).substring(0, 40));
        return o;
    }

    public static String deviceId(Context c) {
        try { return ids(c).getString("did"); } catch (Exception e) { return ""; }
    }

    private static JSONObject base(Context c) throws Exception {
        JSONObject o = ids(c);
        o.put("edition", c.getResources().getBoolean(com.eyeguard.app.R.bool.has_tamper) ? "play" : "direct");
        try {
            o.put("version", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode);
        } catch (Exception ignored) {}
        o.put("sdk", Build.VERSION.SDK_INT);
        o.put("model", (Build.MANUFACTURER + " " + Build.MODEL).trim());
        o.put("lang", Locale.getDefault().toLanguageTag());
        return o;
    }

    // ------------------------------------------------------------------ calls
    /** POST to the server (call on a background thread). Throws with the server's message on errors. */
    public static JSONObject post(Context c, String path, JSONObject extra) throws Exception {
        JSONObject body = base(c);
        if (extra != null) for (java.util.Iterator<String> it = extra.keys(); it.hasNext(); ) {
            String k = it.next();
            body.put(k, extra.get(k));
        }
        HttpURLConnection h = (HttpURLConnection) new URL(BASE + path).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setRequestMethod("POST");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = h.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        int code = h.getResponseCode();
        InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
        String txt = "";
        if (in != null) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            txt = bo.toString("UTF-8");
            in.close();
        }
        JSONObject j = txt.isEmpty() ? new JSONObject() : new JSONObject(txt);
        if (code >= 400) throw new Exception(j.optString("error", "Server error " + code));
        return j;
    }

    /** Same, on a background thread, answering on the main thread. */
    public static void postAsync(Context c, String path, JSONObject extra, Done done) {
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            JSONObject r = null;
            String err = null;
            try {
                r = post(app, path, extra);
                if (r.has("licence")) save(app, r);
            } catch (Exception e) {
                err = e.getMessage() == null ? L.t("No internet connection") : e.getMessage();
                if (e instanceof java.io.IOException) err = L.t("No internet connection. Please try again.");
            }
            final JSONObject fr = r;
            final String fe = err;
            if (done != null) MAIN.post(() -> done.done(fr, fe));
        }, "cloud").start();
    }

    // ------------------------------------------------------------------ status
    private static void save(Context c, JSONObject r) {
        sp(c).edit().putString("last", r.toString()).putLong("lastAt", System.currentTimeMillis()).apply();
    }

    /** The server's last answer (licence, referral, family, plans), or null before the first contact. */
    private static String lastRaw;
    private static JSONObject lastParsed;

    /** Read about once a second by the licence check, so the parsed answer is kept until it changes. */
    public static synchronized JSONObject last(Context c) {
        try {
            String s = sp(c).getString("last", null);
            if (s == null) return null;
            if (!s.equals(lastRaw)) { lastParsed = new JSONObject(s); lastRaw = s; }
            return lastParsed;
        } catch (Exception e) { return null; }
    }

    public static JSONObject licence(Context c) {
        JSONObject l = last(c);
        return l == null ? null : l.optJSONObject("licence");
    }

    public static boolean isChildPhone(Context c) {
        JSONObject l = last(c);
        JSONObject f = l == null ? null : l.optJSONObject("family");
        return f != null && "child".equals(f.optString("role"));
    }

    public static boolean isParentPhone(Context c) {
        JSONObject l = last(c);
        JSONObject f = l == null ? null : l.optJSONObject("family");
        return f != null && "parent".equals(f.optString("role"));
    }

    /**
     * Checks in with the server if the last check is older than {@code gapMs}: licence, referral reward,
     * and on a child phone its state for the parent plus any commands from the parent's phone.
     */
    public static void maybeSync(Context c, long gapMs, Runnable after) {
        if (syncing || System.currentTimeMillis() - sp(c).getLong("lastAt", 0) < gapMs) return;
        syncing = true;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try { syncNow(app); } catch (Exception ignored) {}
            finally { syncing = false; }
            if (after != null) MAIN.post(after);
        }, "cloud-sync").start();
    }

    /** How often to check in: a child phone linked to a parent every 2 minutes while in use, others every 6 hours. */
    public static long gap(Context c) { return isChildPhone(c) ? 2 * 60_000L : 6 * 3600_000L; }

    public static void syncNow(Context c) throws Exception {
        JSONObject extra = new JSONObject();
        String acks = sp(c).getString("acks", "");
        if (!acks.isEmpty()) extra.put("ack", new JSONArray(acks));
        if (isChildPhone(c)) extra.put("state", state(c));
        String evq = sp(c).getString("evQueue", "[]");
        if (!"[]".equals(evq)) extra.put("events", new JSONArray(evq));
        long errAfter = sp(c).getLong("errSentAt", 0);
        JSONArray errs = ErrorLog.since(errAfter, 10);
        if (errs.length() > 0) extra.put("errors", errs);
        JSONObject r = post(c, "status", extra);
        save(c, r);
        SharedPreferences.Editor ed = sp(c).edit().putString("acks", "");
        if (extra.has("events")) {
            // keep anything queued while this call was running
            JSONArray now = new JSONArray(sp(c).getString("evQueue", "[]")), was = extra.getJSONArray("events");
            JSONArray rest = new JSONArray();
            for (int i = was.length(); i < now.length(); i++) rest.put(now.get(i));
            ed.putString("evQueue", rest.toString());
        }
        if (errs.length() > 0) ed.putLong("errSentAt", errs.getJSONObject(errs.length() - 1).optLong("t"));
        ed.apply();
        JSONArray cmds = r.optJSONArray("cmds");
        if (cmds != null && cmds.length() > 0) {
            JSONArray done = new JSONArray();
            for (int i = 0; i < cmds.length(); i++) {
                JSONObject cmd = cmds.getJSONObject(i);
                try { apply(c, cmd); } catch (Exception e) { ErrorLog.record("family command", e); }
                done.put(cmd.optString("id"));
            }
            sp(c).edit().putString("acks", done.toString()).apply();
            sp(c).edit().putLong("lastAt", 0).apply();   // confirm soon
        }
    }

    /** What a child phone shows the parent: first names, limits and today's minutes. */
    private static JSONObject state(Context c) throws Exception {
        Store st = Store.get(c);
        JSONObject o = new JSONObject();
        JSONArray kids = new JSONArray();
        for (Person p : st.people) {
            if (p.parent) continue;
            kids.put(kid(c, st, p.id, p.name, p.rules));
        }
        if (st.everyone.dailyLimitMin > 0 || kids.length() == 0)
            kids.put(kid(c, st, Stats.EVERYONE, L.t("Everyone else"), st.everyone));
        o.put("kids", kids);
        JSONObject bed = new JSONObject();
        bed.put("on", st.bedtimeOn);
        bed.put("start", st.bedStartMin);
        bed.put("end", st.bedEndMin);
        o.put("bed", bed);
        o.put("paused", st.remotePause);
        o.put("protecting", License.allowed(c));
        return o;
    }

    private static JSONObject kid(Context c, Store st, String id, String name, Rules r) throws Exception {
        JSONObject k = new JSONObject();
        long[] today = st.stats.get(id);
        k.put("id", id);
        k.put("name", name);
        k.put("daily", r.dailyLimitMin);
        k.put("weekend", r.weekendLimitMin);
        k.put("used", today[3] / 60000);
        k.put("left", TimeRules.minutesLeft(c, st, id));
        k.put("close", today[0]);
        return k;
    }

    /** Applies one command from the parent's phone (on the main thread). */
    private static void apply(Context c, JSONObject cmd) {
        final Context app = c.getApplicationContext();
        final String type = cmd.optString("type");
        final JSONObject a = cmd.optJSONObject("args") == null ? new JSONObject() : cmd.optJSONObject("args");
        MAIN.post(() -> {
            Store st = Store.get(app);
            String pid = a.optString("pid", Stats.EVERYONE);
            Person p = st.find(pid);
            Rules r = p != null ? p.rules : Stats.EVERYONE.equals(pid) ? st.everyone : null;
            switch (type) {
                case "setLimit":
                    if (r != null) { r.dailyLimitMin = Math.max(0, a.optInt("daily")); r.weekendLimitMin = Math.max(0, a.optInt("weekend")); }
                    break;
                case "setBedtime":
                    st.bedtimeOn = a.optBoolean("on", st.bedtimeOn);
                    st.bedStartMin = a.optInt("start", st.bedStartMin);
                    st.bedEndMin = a.optInt("end", st.bedEndMin);
                    break;
                case "addTime": TimeRules.addMinutes(app, pid, a.optInt("min", 15)); break;
                case "noLimitToday": TimeRules.noLimitToday(app, pid); break;
                case "bedAllow": TimeRules.allowBedtimeFor(app, a.optInt("min", 30)); break;
                case "pause": st.remotePause = a.optBoolean("on"); break;
                default: break;
            }
            st.save();
        });
    }

    // ------------------------------------------------------------------ usage counts and error reports
    /**
     * Counts a step or feature use for the admin overview (setup steps reached, protection turned on…).
     * Only the name is sent; each name once per install. Sent with the next check-in.
     */
    public static void event(Context c, String name) {
        try {
            SharedPreferences s = sp(c);
            JSONArray sent = new JSONArray(s.getString("evDone", "[]"));
            for (int i = 0; i < sent.length(); i++) if (name.equals(sent.getString(i))) return;
            sent.put(name);
            JSONArray q = new JSONArray(s.getString("evQueue", "[]"));
            if (q.length() < 100) q.put(name);
            s.edit().putString("evDone", sent.toString()).putString("evQueue", q.toString()).apply();
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ helpers
    private static String sha(String s) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }
}
