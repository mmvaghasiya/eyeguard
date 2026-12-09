package com.eyeguard.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Checks for a new version every few hours in the background, even if nobody opens Eye Safe Kids
 * (Android runs it when the phone has internet). Not used in the Play edition: Play updates it.
 */
public final class UpdateJob extends JobService {
    private static final int ID = 4711;

    public static void schedule(Context c) {
        if (!Updater.enabled(c)) return;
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
        if (!Updater.enabled(this)) return false;
        Updater.checkNow(this, m -> jobFinished(p, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return true; }
}
