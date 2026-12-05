package com.eyeguard.app.guard;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import com.eyeguard.app.MainActivity;
import com.eyeguard.app.data.Store;

import java.util.List;

/**
 * "Tamper protection" (an accessibility service):
 * <ul>
 *   <li>keeps protection switched on: starts it again whenever the phone is unlocked or used;</li>
 *   <li>when a parent PIN is set, closes any system screen that could stop, restrict or uninstall
 *       Eye Safe Kids (App info, Force stop, Uninstall, Accessibility, Device admin, Battery...) and asks for the PIN;</li>
 *   <li>can lock the screen without extra permissions (Android 9+).</li>
 * </ul>
 * It reads nothing else and sends nothing anywhere.
 */
public final class TamperGuard extends AccessibilityService {
    private static volatile TamperGuard instance;
    private Store store;
    private long lastEnsure, lastCheck, lastBlock;
    private static final String APP_NAME = "Eye Safe Kids";

    public static boolean isOn() { return instance != null; }

    /** Locks the phone like the power button does. */
    public static boolean lockScreen() {
        TamperGuard g = instance;
        if (g == null || Build.VERSION.SDK_INT < 28) return false;
        return g.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        store = Store.get(this);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(unlockReceiver, f);
        ensureRunning(true);
    }

    @Override
    public void onDestroy() {
        instance = null;
        try { unregisterReceiver(unlockReceiver); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override public void onInterrupt() {}

    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { ensureRunning(true); }
    };

    private void ensureRunning(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastEnsure < 5000) return;
        lastEnsure = now;
        if (store != null && store.wantRunning && !GuardService.isRunning()) {
            try { GuardService.start(this); } catch (Exception ignored) {}
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        ensureRunning(false);
        if (store == null || !store.hasPin() || store.parentActive()) return;
        CharSequence pkgCs = e.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        if (pkg.equals(getPackageName()) || !sensitive(pkg)) return;
        long now = SystemClock.elapsedRealtime();
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastCheck < 400) return;
        lastCheck = now;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        boolean hit;
        try {
            List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(APP_NAME);
            hit = found != null && !found.isEmpty();
        } catch (Exception ex) {
            hit = false;
        }
        if (hit && now - lastBlock > 800) {
            lastBlock = now;
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);
            Toast.makeText(this, com.eyeguard.app.L.t("Eye Safe Kids is protected. Ask a parent."), Toast.LENGTH_SHORT).show();
            try {
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } catch (Exception ignored) {}
        }
    }

    /** System apps where Eye Safe Kids could be stopped, restricted or removed. */
    private static boolean sensitive(String p) {
        return p.contains("settings") || p.contains("packageinstaller") || p.contains("permissioncontroller")
                || p.contains("securitycenter") || p.contains("safecenter") || p.contains("devicecare")
                || p.contains("lool") || p.contains("battery") || p.contains("powerkeeper") || p.contains("phonemanager")
                || p.equals("com.android.vending");
    }
}
