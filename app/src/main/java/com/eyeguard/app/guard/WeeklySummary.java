package com.eyeguard.app.guard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import com.eyeguard.app.L;
import com.eyeguard.app.MainActivity;
import com.eyeguard.app.R;
import com.eyeguard.app.data.LockLog;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;

import java.util.Calendar;

/**
 * Sunday evening summary for parents: for each child, how often they came too close and how long
 * they watched in protected apps, plus App Lock tries. Only sent when at least one child is added.
 */
final class WeeklySummary {
    private WeeklySummary() {}

    static void maybeSend(Context c, Store st) {
        try {
            Calendar now = Calendar.getInstance();
            if (now.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY || now.get(Calendar.HOUR_OF_DAY) < 19) return;
            int children = 0;
            for (Person p : st.people) if (!p.parent) children++;
            if (children == 0) return;                                    // only for families with children added
            SharedPreferences sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
            String week = now.get(Calendar.YEAR) + "-" + now.get(Calendar.WEEK_OF_YEAR);
            if (week.equals(sp.getString("weeklySent", ""))) return;
            sp.edit().putString("weeklySent", week).apply();

            StringBuilder b = new StringBuilder();
            for (Person p : st.people) {
                if (p.parent) continue;
                long[] w = st.stats.week(p.id);
                b.append(p.name).append(": ")
                        .append(w[0] == 0 ? L.t("no too-close warnings") : L.f("%d too-close warnings", w[0]))
                        .append(" · ").append(L.f("%s in kids' apps", Stats.minutes(w[3] > 0 ? w[3] : w[2])));
                if (p.rules.dailyLimitMin > 0) b.append(" · ").append(L.f("limit %s a day", Stats.minutes(p.rules.dailyLimitMin * 60000L)));
                b.append('\n');
            }
            if (st.appLockOn) {
                long weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000;
                int tries = 0;
                for (LockLog.Entry e : LockLog.all(c)) if (e.time >= weekAgo && LockLog.BLOCKED.equals(e.result)) tries++;
                b.append(L.f("App Lock: %d tries blocked", tries)).append('\n');
            }
            String text = b.toString().trim();

            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new NotificationChannel("weekly", "Weekly summary", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent pi = PendingIntent.getActivity(c, 12, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "weekly") : new Notification.Builder(c);
            nb.setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(L.t("Eye Safe Kids · this week"))
                    .setContentText(text.split("\n")[0])
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pi).setAutoCancel(true);
            nm.notify(13, nb.build());
        } catch (Exception e) {
            com.eyeguard.app.data.ErrorLog.record("weekly summary", e);
        }
    }
}
