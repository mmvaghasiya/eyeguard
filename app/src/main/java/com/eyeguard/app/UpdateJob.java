package com.eyeguard.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Every few hours in the background, even if nobody opens Eye Safe Kids (Android runs it when the
 * phone has internet): checks in with the server (licence, family changes) and, in the APK edition,
 * checks for a new version (the Play edition is updated by Play).
 */
public final class UpdateJob extends JobService {
    private static final int ID = 4711;

    public static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js.getPendingJob(ID) != null) return;
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(4 * 3600 * 1000L, 3600 * 1000L)
                    .setPersisted(true)                       // survives restarts
                    .build());
        } catch (Exception ignored) {}
    }

    @Override
    public boolean onStartJob(final JobParameters p) {
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            try { com.eyeguard.app.data.Cloud.syncNow(app); } catch (Exception ignored) {}
            Updater.refreshLatest(app);
            Updater.remind(app);
            if (Updater.enabled(app)) Updater.checkNow(app, m -> jobFinished(p, false));
            else jobFinished(p, false);
        }, "update-job").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return true; }
}
