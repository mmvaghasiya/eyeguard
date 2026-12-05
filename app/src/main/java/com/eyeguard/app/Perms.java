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

/** Every permission EyeGuard uses, how to check it and where to grant it. */
public final class Perms {
    public static final int CAMERA = 0, OVERLAY = 1, NOTIFY = 2, TAMPER = 3, ADMIN = 4, BATTERY = 5, UPDATES = 6;
    public static final int COUNT = 7;

    private Perms() {}

    public static boolean ok(Context c, int which) {
        switch (which) {
            case CAMERA: return c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
            case OVERLAY: return Settings.canDrawOverlays(c);
            case NOTIFY: return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
            case TAMPER: return TamperGuard.isOn() || accessibilityEnabled(c);
            case ADMIN: return ((DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE)).isAdminActive(admin(c));
            case BATTERY: return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName());
            case UPDATES: return c.getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    public static boolean allEssential(Context c) {
        return ok(c, CAMERA) && ok(c, OVERLAY) && ok(c, TAMPER);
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
                case TAMPER: a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); break;
                case ADMIN: {
                    Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(a));
                    i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Stops EyeGuard from being uninstalled without the parent PIN, and lets it lock the screen.");
                    a.startActivity(i);
                    break;
                }
                case BATTERY: a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse(pkg))); break;
                case UPDATES: a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse(pkg))); break;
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
}
