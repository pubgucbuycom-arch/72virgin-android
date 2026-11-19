package com.virgin72.app;
import android.app.job.JobParameters;
import android.app.job.JobService;
public final class PollingJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        new Thread(()->{try{PollingPush.check(getApplicationContext());}finally{jobFinished(p,false);}},"72virgin-ajax-poll").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
}
