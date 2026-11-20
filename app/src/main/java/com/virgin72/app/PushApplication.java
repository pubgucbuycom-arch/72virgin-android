package com.virgin72.app;
import android.app.Application;
import android.app.Activity;
import android.os.Bundle;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
public final class PushApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private static volatile boolean appVisible=false;
    public static boolean isAppVisible(){return appVisible;}
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            if(Intent.ACTION_USER_PRESENT.equals(intent.getAction()) ||
               Intent.ACTION_SCREEN_ON.equals(intent.getAction()))
                PollingPush.onScreenAwake(c.getApplicationContext());
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
        PollingPush.schedule(this);
        // Existing installs only join the broadcast topic after this APK version runs.
        // Keep regular website message polling independent of Firebase availability.
        com.google.firebase.messaging.FirebaseMessaging.getInstance()
            .subscribeToTopic(AnnouncementNotifications.TOPIC)
            .addOnFailureListener(e->android.util.Log.w("72VirginAnnouncements","Topic subscription unavailable",e));

        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        // These are Android system broadcasts, registered dynamically for API 26+.
        registerReceiver(screenReceiver,filter);
    }
    @Override public void onActivityResumed(Activity a){
        VoicePlayerStyler.resume(a);
        appVisible=true;
        if(!(a instanceof NotificationSettingsActivity)){
            PollingPush.foreground(this,true);
            PollingPush.onScreenAwake(this);
        }
    }
    @Override public void onActivityPaused(Activity a){
        VoicePlayerStyler.pause(a);
        appVisible=false;
        if(!(a instanceof NotificationSettingsActivity))
            PollingPush.foreground(this,false);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityStarted(Activity a){}
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}
