package com.virgin72.app;
import android.app.Application;
import android.app.Activity;
import android.os.Bundle;
public final class PushApplication extends Application implements Application.ActivityLifecycleCallbacks {
    @Override public void onCreate(){
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
        PollingPush.schedule(this);
    }
    @Override public void onActivityResumed(Activity a){
        if(a.getClass().getName().equals("com.virgin72.app.MainActivity"))
            PollingPush.foreground(this,true);
    }
    @Override public void onActivityPaused(Activity a){
        if(a.getClass().getName().equals("com.virgin72.app.MainActivity"))
            PollingPush.foreground(this,false);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}
