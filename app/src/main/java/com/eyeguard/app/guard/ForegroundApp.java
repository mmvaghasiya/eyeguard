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
 * Phones can show several apps at once: split screen (YouTube above, Maps below), pop-up windows,
 * picture-in-picture video and the big screens of foldables. On Android 10+ every app on screen stays
 * "resumed" or "paused" until it is "stopped", so all of them are tracked, not just the last one touched.
 */
public final class ForegroundApp {
    private final Context c;
    private final UsageStatsManager usm;
    private long lastQuery;
    private String current = "", currentClass = "";
    /** Activities on screen now (package/class), Android 10+. */
    private final java.util.LinkedHashMap<String, String> onScreen = new java.util.LinkedHashMap<>();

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
        // Every 20 s the list is rebuilt from the last 30 minutes of events. Some phones hand events over
        // late; an app's "stopped" event missed by the quick checks would otherwise leave it "on screen".
        boolean rebuild = lastQuery == 0 || now - lastRebuild > 20_000L;
        long from = rebuild ? now - 30 * 60 * 1000L : lastQuery - 2000;
        if (rebuild) { onScreen.clear(); current = ""; currentClass = ""; lastRebuild = now; }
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
                    onScreen.remove(key);
                    onScreen.put(key, current);          // most recent last
                } else if (Build.VERSION.SDK_INT >= 29) {
                    // Android 10+: "paused" apps can still be on screen (the other half of a split screen,
                    // a picture-in-picture video); only "stopped" means gone.
                    if (t == UsageEvents.Event.ACTIVITY_STOPPED || t == 24 /* ACTIVITY_DESTROYED */) {
                        onScreen.remove(key);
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
        String cur = get();
        return !cur.isEmpty() && (homes().contains(cur) || cur.contains("launcher"));
    }

    /**
     * Every app on screen now: the one in front first (Android 9 and older: just the one in front).
     * Empty on the home screen.
     */
    public java.util.List<String> visible() {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (homeInFront()) return out;
        if (!current.isEmpty()) out.add(current);
        java.util.ArrayList<String> rest = new java.util.ArrayList<>(onScreen.values());
        java.util.Collections.reverse(rest);
        java.util.Set<String> h = homes();
        for (String p : rest)
            if (!out.contains(p) && !p.equals(c.getPackageName()) && !p.equals("com.android.systemui") && !h.contains(p)) out.add(p);
        return out;
    }

    /** Screen off: nothing is on screen. */
    public void reset() { lastQuery = 0; onScreen.clear(); current = ""; currentClass = ""; }
}
