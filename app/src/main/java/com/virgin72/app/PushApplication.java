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
    }
    @Override public void onActivityPaused(Activity a){
        VoicePlayerStyler.pause(a);
        appVisible=false;
        if(!(a instanceof NotificationSettingsActivity))
            PollingPush.foreground(this,false);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){
        if (!a.getClass().getName().equals("com.virgin72.app.MainActivity")) return;
        // Restore the known-working 1.5s native splash timeout. The old
        // splash should never depend on a JavaScript readiness probe.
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
        // Only a fresh install receives transient Cloudflare recovery probes.
        // The first successful site rendering permanently disables these.
        // Retry at most once: never reload a healthy login or Chats page.
        for(int delayMs:new int[]{7000,16000,28000,45000,65000,90000}){
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if(!a.isFinishing()&&!a.isDestroyed())
                    VoicePlayerStyler.checkFirstInstallConnection(a);
            },delayMs);
        }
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
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}
