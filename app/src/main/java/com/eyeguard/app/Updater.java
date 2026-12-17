package com.eyeguard.app;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Keeps Eye Safe Kids up to date from the project's GitHub "latest" release. On Android 12+ updates
 * install silently once Eye Safe Kids has installed itself one time; older Android shows one "Update" tap.
 * Android only accepts an update signed with the same key, so nobody else can replace the app.
 */
public final class Updater {
    public static final String BASE = "https://github.com/mmvaghasiya/eyeguard-releases/releases/download/latest/";
    private static final long EVERY_MS = 3L * 3600 * 1000;
    private static volatile boolean busy;
    public static volatile String lastMessage = "";

    private Updater() {}

    public static long installedVersion(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;   // Android 8 has no getLongVersionCode
        } catch (Exception e) {
            return 0;
        }
    }

    public static String installedName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** False in the Google Play edition: Play updates the app itself. */
    public static boolean enabled(Context c) {
        return c.getResources().getBoolean(R.bool.self_update);
    }

    /** Checks now and then (at most every 6 hours) in the background. */
    public static void maybeCheck(Context c) {
        if (!enabled(c)) return;
        SharedPreferences sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        long last = sp.getLong("updateCheckedAt", 0);
        if (System.currentTimeMillis() - last < EVERY_MS) return;
        sp.edit().putLong("updateCheckedAt", System.currentTimeMillis()).apply();
        checkNow(c, null);
    }

    // ------------------------------------------------------------------ "update available" for both editions
    /** Reads the newest version number (no download) and remembers it. Call on a background thread. */
    public static void refreshLatest(Context c) {
        try {
            JSONObject v = new JSONObject(new String(get(BASE + "version.json"), "UTF-8"));
            long remote = v.getLong("versionCode");
            SharedPreferences sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
            if (remote != sp.getLong("latestCode", 0))
                sp.edit().putLong("latestCode", remote).putString("latestName", v.optString("versionName"))
                        .putLong("latestSeenAt", System.currentTimeMillis()).apply();
        } catch (Exception ignored) {}
    }

    /**
     * Is a newer version out? In the Play edition only after a day, because Google reviews each version
     * before phones can get it from the Play Store.
     */
    public static boolean updateAvailable(Context c) {
        SharedPreferences sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        long latest = sp.getLong("latestCode", 0);
        if (latest <= installedVersion(c)) return false;
        return enabled(c) || System.currentTimeMillis() - sp.getLong("latestSeenAt", 0) > 24 * 3600_000L;
    }

    public static String latestName(Context c) {
        return c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getString("latestName", "");
    }

    /** Opens the update: installs it (APK edition) or opens the Play Store page. */
    public static void openUpdate(android.app.Activity a, Done done) {
        if (enabled(a)) { checkNow(a, done); return; }
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + a.getPackageName())));
        } catch (Exception e) {
            a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=" + a.getPackageName())));
        }
    }

    /** A reminder notification at most every 12 hours while an update is waiting. */
    public static void remind(Context c) {
        if (!updateAvailable(c)) return;
        SharedPreferences sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - sp.getLong("updateRemindAt", 0) < 12 * 3600_000L) return;
        sp.edit().putLong("updateRemindAt", System.currentTimeMillis()).apply();
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new android.app.NotificationChannel("update", "App updates", android.app.NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = enabled(c) ? new Intent(c, MainActivity.class).putExtra("update", true)
                    : new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + c.getPackageName()));
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(c, 12, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(c, "update") : new android.app.Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(L.t("Update available"))
                    .setContentText(L.f("Eye Safe Kids %s fixes problems and adds features. Tap to update.", latestName(c)))
                    .setContentIntent(pi).setAutoCancel(true);
            nm.notify(13, b.build());
        } catch (Exception ignored) {}
    }

    public interface Done { void done(String message); }

    public static void checkNow(final Context ctx, final Done done) {
        if (busy) { if (done != null) done.done("Already checking…"); return; }
        busy = true;
        final Context c = ctx.getApplicationContext();
        new Thread(() -> {
            String msg;
            try {
                JSONObject v = new JSONObject(new String(get(BASE + "version.json"), "UTF-8"));
                long remote = v.getLong("versionCode");
                long mine = installedVersion(c);
                if (remote <= mine) {
                    msg = L.f("Eye Safe Kids is up to date (version %s).", installedName(c));
                } else if (!c.getPackageManager().canRequestPackageInstalls()) {
                    msg = L.f("Version %s is available. Allow 'Install unknown apps' for Eye Safe Kids to update automatically.", v.optString("versionName"));
                } else {
                    File apk = new File(c.getCacheDir(), "update.apk");
                    try (OutputStream out = new FileOutputStream(apk)) { out.write(get(BASE + "EyeGuard.apk")); }
                    try {
                        install(c, apk, true);
                    } catch (SecurityException se) {
                        // Some phones refuse a silent update: fall back to the normal "Update" prompt.
                        install(c, apk, false);
                    }
                    msg = L.f("Installing version %s…", v.optString("versionName"));
                }
            } catch (Exception e) {
                com.eyeguard.app.data.ErrorLog.record("update check", e);
                String why = e.getMessage() == null ? "" : e.getMessage();
                if (why.length() > 90) why = why.substring(0, 90) + "…";
                msg = L.t("Could not check for updates.") + " (" + e.getClass().getSimpleName() + (why.isEmpty() ? "" : ": " + why) + ")";
            }
            lastMessage = msg;
            busy = false;
            if (done != null) done.done(msg);
        }, "eyeguard-update").start();
    }

    private static byte[] get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(true);
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        int code = h.getResponseCode();
        if (code != 200) throw new java.io.IOException("HTTP " + code);
        try (InputStream in = h.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[1 << 16];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
                if (bo.size() > 60_000_000) throw new java.io.IOException("too large");
            }
            return bo.toByteArray();
        } finally {
            h.disconnect();
        }
    }

    // Only the APK edition installs updates; it declares ENFORCE_UPDATE_OWNERSHIP (the Play edition never gets here).
    @android.annotation.SuppressLint("MissingPermission")
    private static void install(Context c, File apk, boolean silent) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        if (silent && Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        // Android 14+: become the app's update owner, so later updates install with no tap at all
        if (silent && Build.VERSION.SDK_INT >= 34) p.setRequestUpdateOwnership(true);
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream out = s.openWrite("base.apk", 0, apk.length()); InputStream in = new FileInputStream(apk)) {
                byte[] b = new byte[1 << 16];
                int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                s.fsync(out);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            Intent i = new Intent(c, Result.class).setPackage(c.getPackageName());
            PendingIntent cb = PendingIntent.getBroadcast(c, id, i, flags);
            try {
                s.commit(cb.getIntentSender());
            } catch (SecurityException se) {
                s.abandon();
                throw se;
            }
        }
    }

    private static void askToInstall(Context c, Intent confirm) {
        try {
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(new android.app.NotificationChannel("update", "App updates", android.app.NotificationManager.IMPORTANCE_HIGH));
            PendingIntent pi = PendingIntent.getActivity(c, 11, confirm, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(c, "update") : new android.app.Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(L.t("Eye Safe Kids update ready"))
                    .setContentText(L.t("Tap to install. After this once, updates install by themselves."))
                    .setContentIntent(pi).setAutoCancel(true);
            nm.notify(10, b.build());
            lastMessage = L.t("Update downloaded · tap the notification to install it.");
        } catch (Exception ignored) {}
    }

    /** Receives the install result; asks for the one tap Android may require. */
    public static final class Result extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                // Android wants one tap (only until Eye Safe Kids has installed an update itself once;
                // after that, updates install silently). A notification, so a child can't cancel it
                // by accident in the middle of a video.
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) askToInstall(c, confirm);
            } else if (st == PackageInstaller.STATUS_SUCCESS) {
                lastMessage = "";
            } else if (st != PackageInstaller.STATUS_SUCCESS) {
                lastMessage = "Update failed: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            }
        }
    }
}
