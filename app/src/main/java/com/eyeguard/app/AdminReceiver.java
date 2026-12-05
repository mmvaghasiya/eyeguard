package com.eyeguard.app;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/** Lets Eye Safe Kids lock the screen and stops it being uninstalled while active (only "force lock" is requested). */
public final class AdminReceiver extends DeviceAdminReceiver {
    @Override
    public CharSequence onDisableRequested(Context c, Intent i) {
        return "This turns off Eye Safe Kids's protection against being uninstalled. Only a parent should do this.";
    }
}
