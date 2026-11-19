package com.virgin72.app;
import android.app.Application;
import android.app.Activity;
import android.os.Bundle;
public final class PushApplication extends Application implements Application.ActivityLifecycleCallbacks {
    @Override public void onCreate(){super.onCreate();registerActivityLifecycleCallbacks(this);}
    public void onActivityResumed(Activity a){if(a.getClass().getName().equals("com.virgin72.app.MainActivity"))PhonePush.sync(this);}
    public void onActivityCreated(Activity a,Bundle b){} public void onActivityStarted(Activity a){}
    public void onActivityPaused(Activity a){} public void onActivityStopped(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){} public void onActivityDestroyed(Activity a){}
}
