package com.eyeguard.app;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import com.eyeguard.app.guard.TamperGuard;

/** Every permission Eye Safe Kids uses, how to check it and where to grant it. */
public final class Perms {
    public static final int CAMERA = 0, OVERLAY = 1, NOTIFY = 2, TAMPER = 3, ADMIN = 4, BATTERY = 5, UPDATES = 6, USAGE = 7;
    public static final int COUNT = 8;

    private Perms() {}

    public static boolean ok(Context c, int which) {
        switch (which) {
            case CAMERA: return c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
            case OVERLAY: return Settings.canDrawOverlays(c);
            case NOTIFY: return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
            case TAMPER: return !available(c, TAMPER) || TamperGuard.isOn() || accessibilityEnabled(c);
            case ADMIN: return !available(c, ADMIN) || ((DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE)).isAdminActive(admin(c));
            case BATTERY: return batteryOk(c);
            case UPDATES: return !Updater.enabled(c) || c.getPackageManager().canRequestPackageInstalls();
            case USAGE: return com.eyeguard.app.guard.ForegroundApp.allowed(c);
        }
        return true;
    }

    /**
     * Battery: done when Android says the app is not optimised ("Unrestricted" / "Don't optimise"), or, once the
     * parent has opened the battery setting, when background use is allowed. Many phones (Motorola, Pixel,
     * OnePlus...) only show an "Allow background usage" switch, which never counts as "not optimised", but with it
     * on the app's foreground service keeps running, so that is enough.
     */
    static boolean batteryOk(Context c) {
        try {
            if (((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName())) return true;
        } catch (Exception ignored) {}
        boolean visited = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getBoolean("batteryVisited", false);
        if (!visited || Build.VERSION.SDK_INT < 28) return false;
        try {
            return !((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).isBackgroundRestricted();
        } catch (Exception e) { return false; }
    }

    /** Tamper protection exists only in the Play edition; self-update only in the direct edition. */
    public static boolean available(Context c, int which) {
        if (which == TAMPER) return c.getResources().getBoolean(R.bool.has_tamper);
        if (which == UPDATES) return Updater.enabled(c);
        if (which == ADMIN) return !c.getResources().getBoolean(R.bool.has_tamper);
        return true;
    }

    public static boolean allEssential(Context c) {
        return ok(c, CAMERA) && ok(c, OVERLAY) && ok(c, TAMPER)
                && (!com.eyeguard.app.data.Store.get(c).onlyChosenApps || ok(c, USAGE));
    }

    static ComponentName admin(Context c) { return new ComponentName(c, AdminReceiver.class); }

    private static boolean accessibilityEnabled(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(c.getPackageName() + "/");
    }

    /** Opens the right system screen (or permission prompt) for one permission. */
    public static void request(Activity a, int which) {
        String pkg = "package:" + a.getPackageName();
        try {
            switch (which) {
                case CAMERA: a.requestPermissions(new String[]{Manifest.permission.CAMERA}, 10); break;
                case NOTIFY: a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 11); break;
                case OVERLAY: a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse(pkg))); break;
                case TAMPER:
                    // Prominent disclosure and consent, as required before using the Accessibility API.
                    new android.app.AlertDialog.Builder(a)
                            .setTitle(L.t("Allow Eye Safe Kids protection service?"))
                            .setMessage(L.t("Eye Safe Kids uses Android's Accessibility service to:\n\n"
                                    + "• switch eye protection back on whenever the phone is unlocked\n"
                                    + "• lock the screen when a face is too close (if you choose that)\n"
                                    + "• when a parent PIN is set, close system screens that show Eye Safe Kids's name "
                                    + "(App info, uninstall, accessibility), so children can't switch it off\n\n"
                                    + "It only looks for the word 'Eye Safe Kids' on system Settings screens. It does not read, store or send "
                                    + "anything you type or see, and nothing leaves this phone."))
                            .setPositiveButton(L.t("Agree and continue"), (d, w) -> {
                                try { a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception e) { openAppInfo(a); }
                            })
                            .setNegativeButton(L.t("Not now"), null).show();
                    break;
                case ADMIN: {
                    Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(a));
                    i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Stops Eye Safe Kids from being uninstalled without the parent PIN, and lets it lock the screen.");
                    a.startActivity(i);
                    break;
                }
                case BATTERY:
                    a.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).edit().putBoolean("batteryVisited", true).apply();
                    // Straight to Eye Safe Kids, never the list of all apps:
                    // APK edition: Android's one-tap "Allow" pop-up; Play edition: our App info page.
                    if (declares(a, "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")) {
                        try {
                            a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse(pkg)));
                            break;
                        } catch (Exception ignored) {}
                    }
                    android.widget.Toast.makeText(a, L.t("Tap 'Battery' or 'App battery usage', then allow background usage or choose 'Unrestricted'"), android.widget.Toast.LENGTH_LONG).show();
                    openAppInfo(a);
                    break;
                case UPDATES: a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse(pkg))); break;
                case USAGE:
                    try { a.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse(pkg))); }
                    catch (Exception e) {
                        android.widget.Toast.makeText(a, L.t("Find Eye Safe Kids in the list and switch it on"), android.widget.Toast.LENGTH_LONG).show();
                        a.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                    }
                    break;
            }
        } catch (Exception e) {
            openAppInfo(a);
        }
    }

    public static void openAppInfo(Activity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
        } catch (Exception ignored) {}
    }

    /** Whether this edition of the app asks for a permission (some are only in the APK edition). */
    static boolean declares(Context c, String perm) {
        try {
            String[] req = c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
            if (req != null) for (String r : req) if (perm.equals(r)) return true;
        } catch (Exception ignored) {}
        return false;
    }
}
