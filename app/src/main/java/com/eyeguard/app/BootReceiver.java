package com.eyeguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/** Turns protection back on after the phone restarts and after Eye Safe Kids updates itself. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Store.get(c).wantRunning) {
            try { GuardService.start(c); } catch (Exception ignored) {}
        }
    }
}
