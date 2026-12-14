package com.eyeguard.app.guard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.MediaStore;

import com.eyeguard.app.L;
import com.eyeguard.app.R;
import com.eyeguard.app.data.Store;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adds apps that are used a lot today (games, new video or social apps…) to the apps Eye Safe Kids
 * protects, so a newly installed favourite isn't missed. Uses Android's own screen-time totals,
 * on the phone only. Never adds an app the parent removed, nor tools like the home screen, phone,
 * camera, maps, keyboard or settings. Can be switched off.
 */
final class AutoApps {
    static final long CHECK_EVERY_MS = 20 * 60 * 1000L;
    private static final String[] NEVER = {"com.android.settings", "com.android.systemui", "com.google.android.apps.maps",
            "com.waze", "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer",
            "com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.vending",
            "com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.google.android.deskclock",
            "com.sec.android.app.clockpackage", "com.google.android.apps.nbu.files", "com.sec.android.app.myfiles",
            // chat, calls and work: parents use these a lot on the same phone; add them by hand if wanted
            "com.tencent.mm", "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
            "com.facebook.orca", "com.facebook.mlite", "org.thoughtcrime.securesms", "jp.naver.line.android", "com.kakao.talk",
            "com.viber.voip", "com.skype.raider", "com.microsoft.teams", "com.Slack", "us.zoom.videomeetings",
            "com.google.android.apps.meetings", "com.google.android.apps.tachyon", "com.imo.android.imoim", "com.truecaller",
            "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.google.android.gm",
            "com.microsoft.office.outlook", "com.linkedin.android", "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp"};

    private AutoApps() {}

    /** Returns the names of the apps it added (empty if none). */
    static List<String> check(Context c, Store st) {
        List<String> added = new ArrayList<>();
        if (!st.autoAddApps || !st.onlyChosenApps) return added;
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            long start = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
            Map<String, Long> today = minutesToday(usm, start, now);
            if (today.isEmpty()) return added;
            Set<String> never = excluded(c);
            PackageManager pm = c.getPackageManager();
            long limit = st.autoAddMinutes * 60_000L;
            for (Map.Entry<String, Long> e : today.entrySet()) {
                String pkg = e.getKey();
                if (e.getValue() < limit) continue;
                if (st.apps.contains(pkg) || st.removedApps.contains(pkg) || never.contains(pkg)) continue;
                if (pm.getLaunchIntentForPackage(pkg) == null) continue;   // only apps a child can open
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    if (Build.VERSION.SDK_INT >= 26 && (ai.category == ApplicationInfo.CATEGORY_MAPS
                            || ai.category == ApplicationInfo.CATEGORY_PRODUCTIVITY)) continue;
                    st.apps.add(pkg);
                    added.add(String.valueOf(pm.getApplicationLabel(ai)));
                } catch (Exception ignored) {}
            }
            if (!added.isEmpty()) {
                st.save();
                notifyAdded(c, added);
            }
        } catch (Exception ignored) {}
        return added;
    }

    /** Time each app was in front since midnight, from Android's open/close notes (only today's). */
    private static Map<String, Long> minutesToday(UsageStatsManager usm, long start, long now) {
        Map<String, Long> total = new java.util.HashMap<>();
        Map<String, Long> openSince = new java.util.HashMap<>();
        android.app.usage.UsageEvents ev = usm.queryEvents(start, now);
        android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            int t = e.getEventType();
            String p = e.getPackageName();
            if (t == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                openSince.put(p, e.getTimeStamp());
            } else if (t == android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND) {
                Long s = openSince.remove(p);
                if (s != null) total.put(p, (total.containsKey(p) ? total.get(p) : 0L) + (e.getTimeStamp() - s));
            }
        }
        for (Map.Entry<String, Long> o : openSince.entrySet())
            total.put(o.getKey(), (total.containsKey(o.getKey()) ? total.get(o.getKey()) : 0L) + Math.min(now - o.getValue(), 3600_000L));
        return total;
    }

    private static Set<String> excluded(Context c) {
        Set<String> s = new HashSet<>();
        java.util.Collections.addAll(s, NEVER);
        s.add(c.getPackageName());
        PackageManager pm = c.getPackageManager();
        try {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0))
                s.add(r.activityInfo.packageName);                                   // home screens
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), 0))
                s.add(r.activityInfo.packageName);                                   // camera apps
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_DIAL), 0))
                s.add(r.activityInfo.packageName);                                   // phone apps
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:1")), 0))
                s.add(r.activityInfo.packageName);                                   // SMS apps
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:a@b.c")), 0))
                s.add(r.activityInfo.packageName);                                   // e-mail apps
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            for (android.view.inputmethod.InputMethodInfo i : imm.getInputMethodList()) s.add(i.getPackageName()); // keyboards
        } catch (Exception ignored) {}
        return s;
    }

    private static void notifyAdded(Context c, List<String> names) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel("autoapps", "Apps added to protection", NotificationManager.IMPORTANCE_DEFAULT));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "autoapps") : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(L.t("Now protecting more apps"))
                    .setContentText(L.f("Used a lot today: %s. Change this in Apps to protect.", android.text.TextUtils.join(", ", names)))
                    .setAutoCancel(true);
            nm.notify(9, b.build());
        } catch (Exception ignored) {}
    }
}
