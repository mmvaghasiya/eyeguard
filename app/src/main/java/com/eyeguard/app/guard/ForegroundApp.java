package com.eyeguard.app.guard;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;

/**
 * Which apps are on screen, from Android's "Usage access" (no Accessibility, nothing leaves the phone).
 * Only the last few seconds of app-switch events are read each time, so it costs almost nothing.
 *
 * Phones can show two apps at once (split screen: YouTube above, Maps below; pop-up windows). On Android
 * 10+ both stay "resumed", so a second app opened together with the one in front is counted too. Apps
 * that were left (paused) never count, even if Android's note that they stopped arrives late.
 */
public final class ForegroundApp {
    private final Context c;
    private final UsageStatsManager usm;
    private long lastQuery;
    private String current = "", currentClass = "";
    /** Activities resumed and not stopped (package/class -> package), Android 10+, most recent last. */
    private final java.util.LinkedHashMap<String, String> onScreen = new java.util.LinkedHashMap<>();
    /** When each of them was last resumed, and whether it was paused since. */
    private final java.util.HashMap<String, Long> resumedAt = new java.util.HashMap<>();
    private final java.util.HashSet<String> pausedSince = new java.util.HashSet<>();
    private long currentAt;

    public ForegroundApp(Context c) {
        this.c = c.getApplicationContext();
        usm = (UsageStatsManager) this.c.getSystemService(Context.USAGE_STATS_SERVICE);
    }

    public static boolean allowed(Context c) {
        try {
            AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = Build.VERSION.SDK_INT >= 29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private long lastRebuild;
    private java.util.Set<String> homes = java.util.Collections.emptySet();
    private long homesAt;

    /** Package name of the app in front ("" if not known yet). */
    public String get() {
        if (usm == null) return current;
        long now = System.currentTimeMillis();
        // Every 60 s the last 30 minutes of events are read again. Some phones hand events over late; an
        // app's "stopped" event missed by the quick checks is caught then. What is known is NOT cleared
        // first: a video watched for an hour has its "opened" event further back than 30 minutes, and
        // must stay the app in front.
        boolean rebuild = lastQuery == 0 || now - lastRebuild > 60_000L;
        long from = lastQuery == 0 ? now - 3 * 3600 * 1000L : rebuild ? now - 30 * 60 * 1000L : lastQuery - 2000;
        if (rebuild) lastRebuild = now;
        try {
            UsageEvents ev = usm.queryEvents(from, now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                String key = e.getPackageName() + "/" + e.getClassName();
                if (t == UsageEvents.Event.MOVE_TO_FOREGROUND || (Build.VERSION.SDK_INT >= 29 && t == UsageEvents.Event.ACTIVITY_RESUMED)) {
                    current = e.getPackageName();
                    currentClass = String.valueOf(e.getClassName());
                    currentAt = e.getTimeStamp();
                    onScreen.remove(key);
                    onScreen.put(key, current);          // most recent last
                    resumedAt.put(key, e.getTimeStamp());
                    pausedSince.remove(key);
                } else if (Build.VERSION.SDK_INT >= 29) {
                    if (t == UsageEvents.Event.ACTIVITY_PAUSED) pausedSince.add(key);
                    if (t == UsageEvents.Event.ACTIVITY_STOPPED || t == 24 /* ACTIVITY_DESTROYED */) {
                        onScreen.remove(key);
                        resumedAt.remove(key);
                        pausedSince.remove(key);
                        if (e.getPackageName().equals(current) && String.valueOf(e.getClassName()).equals(currentClass))
                            current = lastOnScreen();
                    }
                } else if (t == UsageEvents.Event.MOVE_TO_BACKGROUND
                        && e.getPackageName().equals(current) && String.valueOf(e.getClassName()).equals(currentClass)) {
                    current = "";   // Android 9 and older: the next app's resume names the new one
                }
            }
        } catch (Exception ignored) {}
        lastQuery = now;
        return current;
    }

    private String lastOnScreen() {
        String last = "";
        for (String p : onScreen.values()) last = p;
        return last;
    }

    /** All home-screen apps (launchers) on this phone. */
    private java.util.Set<String> homes() {
        long now = System.currentTimeMillis();
        if (now - homesAt > 10 * 60_000L) {
            java.util.HashSet<String> h = new java.util.HashSet<>();
            try {
                for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentActivities(
                        new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0))
                    h.add(r.activityInfo.packageName);
            } catch (Exception ignored) {}
            homes = h;
            homesAt = now;
        }
        return homes;
    }

    /** The home screen is in front: no app is open (a home screen always fills the whole screen). */
    public boolean homeInFront() {
        get();
        return homeInFrontNow();
    }

    /** Same, from what the last check found (no new query). */
    public boolean homeInFrontNow() {
        String cur = current;
        return !cur.isEmpty() && (homes().contains(cur) || cur.contains("launcher"));
    }

    /**
     * Every app on screen now: the one in front first (Android 9 and older: just the one in front).
     * Empty on the home screen.
     */
    public java.util.List<String> visible() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (homeInFront()) return out;   // (this also reads the newest events, once)
        if (!current.isEmpty()) out.add(current);
        // A second app counts as on screen only in the split-screen pattern: it is still "resumed" (never
        // paused) and was opened together with the app in front (within a few seconds before it, or after).
        // An app that was paused when the next one opened has simply been left; if Android's "stopped"
        // note for it is late or lost, it must not keep getting warnings (e.g. YouTube left, WeChat opened).
        java.util.Set<String> h = homes();
        java.util.ArrayList<String> keys = new java.util.ArrayList<>(onScreen.keySet());
        java.util.Collections.reverse(keys);
        for (String k : keys) {
            String p = onScreen.get(k);
            if (p == null || out.contains(p) || p.equals(c.getPackageName()) || p.equals("com.android.systemui") || h.contains(p)) continue;
            Long at = resumedAt.get(k);
            if (pausedSince.contains(k) || at == null || at < currentAt - 5000) continue;
            out.add(p);
        }
        return out;
    }

    /** Screen off: nothing is on screen. */
    public void reset() { lastQuery = 0; onScreen.clear(); resumedAt.clear(); pausedSince.clear(); current = ""; currentClass = ""; }
}
