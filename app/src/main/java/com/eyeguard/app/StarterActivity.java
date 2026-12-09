package com.eyeguard.app;

import android.app.Activity;
import android.os.Bundle;

import com.eyeguard.app.guard.GuardService;

/**
 * Invisible screen that only turns protection back on and closes at once. Android lets the camera be
 * used only by protection that was started while Eye Safe Kids was on screen, so after a restart or an
 * update this brief start gives the camera back. Nothing is shown.
 */
public final class StarterActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { GuardService.start(this); } catch (Exception ignored) {}
        finish();
        overridePendingTransition(0, 0);
    }
}
