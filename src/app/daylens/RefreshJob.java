package app.daylens;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Refreshes about every 15 minutes, the shortest interval that Android allows. */
public class RefreshJob extends JobService {
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js.getPendingJob(1) != null) return;
        js.schedule(new JobInfo.Builder(1, new ComponentName(c, RefreshJob.class))
                .setPeriodic(15 * 60_000L).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        Refresher.start(this, () -> jobFinished(params, false));
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
