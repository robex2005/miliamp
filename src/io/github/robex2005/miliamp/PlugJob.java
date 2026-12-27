package io.github.robex2005.miliamp;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Paznic: la circa 15 minute reporneste monitorizarea, daca sistemul a oprit-o. */
public final class PlugJob extends JobService {
    private static final int ID = 1;

    static void schedule(Context c) {
        JobScheduler j = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE);
        for (JobInfo i : j.getAllPendingJobs()) if (i.getId() == ID) return;
        j.schedule(new JobInfo.Builder(ID, new ComponentName(c, PlugJob.class)).setPeriodic(15 * 60000L).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters p) {
        BatteryService.start(this, "watch");
        return false;
    }
    @Override public boolean onStopJob(JobParameters p) { return false; }
}
