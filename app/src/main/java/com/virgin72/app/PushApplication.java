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
        if (PostedLinkBrowserActivity.isBrowserProcess()) {
            android.webkit.WebView.setDataDirectorySuffix("postedlinks");
            return;
        }
        registerActivityLifecycleCallbacks(this);
        PollingPush.schedule(this);
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        // These are Android system broadcasts, registered dynamically for API 26+.
        registerReceiver(screenReceiver,filter);
    }
    @Override public void onActivityResumed(Activity a){
        configureOffline(a.getWindow().getDecorView());
        VoicePlayerStyler.resume(a);
        VoicePlayerStyler.showOfflineAtLaunch(a);
        appVisible=true;
        if(!(a instanceof NotificationSettingsActivity)){
            PollingPush.foreground(this,true);
            PollingPush.onScreenAwake(this);
        }
        // All legacy offline launch/resume work runs first, exactly as before.
        PostedLinkBrowserActivity.prepare(a);
    }
    @Override public void onActivityPaused(Activity a){
        VoicePlayerStyler.pause(a);
        PostedLinkBrowserActivity.suspend(a);
        appVisible=false;
        if(!(a instanceof NotificationSettingsActivity))
            PollingPush.foreground(this,false);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){
        if (!a.getClass().getName().equals("com.virgin72.app.MainActivity")) return;
        VoicePlayerStyler.restoreTaskState(a,b);
        // Install the combined bird and title before the activity can draw.
        VoicePlayerStyler.showLaunchCover(a);
        // The legacy overlay can finish underneath this single branded cover.
        VoicePlayerStyler.showOfflineAtLaunch(a);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            try {
                java.lang.reflect.Method hide = a.getClass().getDeclaredMethod("hideSplash");
                hide.setAccessible(true);
                hide.invoke(a);
            } catch (Exception e) {
                android.util.Log.w("72VirginStartup", "Splash timeout fallback failed", e);
            }
            VoicePlayerStyler.showOfflineAtLaunch(a);
        }, 1500);
        // Give a connected first install time to finish initial WebView loading.
        // On unreachable servers, show a native fallback
        // rather than exposing a blank WebView or the Chromium error page.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if(!a.isFinishing() && !a.isDestroyed()) VoicePlayerStyler.checkStartupPage(a);
        }, 16000);
    }
    private void configureOffline(android.view.View v) {
        if (v instanceof android.webkit.WebView) {
            android.webkit.WebView w = (android.webkit.WebView)v;
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK);
            w.getSettings().setDomStorageEnabled(true);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup)v;
            for (int i=0;i<g.getChildCount();i++) configureOffline(g.getChildAt(i));
        }
    }
    @Override public void onActivityStarted(Activity a){ configureOffline(a.getWindow().getDecorView()); }
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){VoicePlayerStyler.rememberTaskState(a,b);}
    @Override public void onActivityDestroyed(Activity a){AiOfflineArchive.release(a);}
}
