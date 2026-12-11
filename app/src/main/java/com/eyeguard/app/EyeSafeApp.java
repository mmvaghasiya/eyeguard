package com.eyeguard.app;

import android.app.Application;

import com.eyeguard.app.data.ErrorLog;

/** Starts the error log first, so even a crash during start-up is recorded. */
public final class EyeSafeApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ErrorLog.init(this);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
            ErrorLog.record("crash in " + th.getName(), ex);
            if (prev != null) prev.uncaughtException(th, ex);   // Android's own handler (and Play crash reports)
        });
    }
}
