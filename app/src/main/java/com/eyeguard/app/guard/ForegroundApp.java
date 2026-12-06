package com.eyeguard.app.guard;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;

/**
 * Which app is in front, from Android's "Usage access" (no Accessibility, nothing leaves the phone).
 * Only the last few seconds of app-switch events are read each time, so it costs almost nothing.
 */
public final class ForegroundApp {
    private final Context c;
    private final UsageStatsManager usm;
    private long lastQuery;
    private String current = "", currentClass = "";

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

    /** Package name of the app in front ("" if not known yet). */
    public String get() {
        if (usm == null) return current;
        long now = System.currentTimeMillis();
        long from = lastQuery == 0 ? now - 10 * 60 * 1000L : lastQuery - 2000;
        try {
            UsageEvents ev = usm.queryEvents(from, now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                if (t == UsageEvents.Event.MOVE_TO_FOREGROUND || (Build.VERSION.SDK_INT >= 29 && t == UsageEvents.Event.ACTIVITY_RESUMED))
                { current = e.getPackageName(); currentClass = String.valueOf(e.getClassName()); }
                else if ((t == UsageEvents.Event.MOVE_TO_BACKGROUND
                        || (Build.VERSION.SDK_INT >= 29 && t == UsageEvents.Event.ACTIVITY_STOPPED))
                        && e.getPackageName().equals(current) && String.valueOf(e.getClassName()).equals(currentClass))
                    current = "";   // the app went away; the next app's resume names the new one
            }
        } catch (Exception ignored) {}
        lastQuery = now;
        return current;
    }

    public void reset() { lastQuery = 0; }
}
