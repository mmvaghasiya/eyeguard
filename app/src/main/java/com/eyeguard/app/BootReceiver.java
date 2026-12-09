package com.eyeguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/**
 * Turns protection back on after the phone restarts and after Eye Safe Kids updates. Started from the
 * background Android would not give it the camera, so it starts through an invisible screen (allowed
 * because Eye Safe Kids may show over other apps). If that is not possible, a notification asks the
 * parent to tap once.
 */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        UpdateJob.schedule(c);
        if (!Store.get(c).wantRunning) return;
        boolean started = false;
        if (Settings.canDrawOverlays(c)) {
            try {
                c.startActivity(new Intent(c, StarterActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
                started = true;
            } catch (Exception ignored) {}
        }
        if (!started) {
            try { GuardService.start(c); } catch (Exception ignored) {}
            GuardService.askToRestart(c);
        }
    }
}
