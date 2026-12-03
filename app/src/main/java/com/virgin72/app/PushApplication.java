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
        // A swipe from Recents can kill MainActivity before onStopped.
        // Start an icon-faithful save as soon as it leaves the foreground,
        // while its WebView is still alive. Do not wait for process teardown.
        appVisible=false;
        VoicePlayerStyler.captureOfflineAfterStop(a);
        VoicePlayerStyler.pause(a);
        if(!(a instanceof NotificationSettingsActivity))
            PollingPush.foreground(this,false);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){
        if (!a.getClass().getName().equals("com.virgin72.app.MainActivity")) return;
        // Build #37 did not forcibly dismiss MainActivity's native splash
        // after 1.5 seconds. Let its own page-ready lifecycle handle the
        // transition so "72Virgin" cannot appear in a half-laid-out WebView.
        // Keep the Build #219 offline landing and Cloudflare recovery intact.
        VoicePlayerStyler.showOfflineAtLaunch(a);
        // Cold starts (including swipe-away from Recents) recreate WebView
        // after onActivityCreated. Cookies and the WebView tree may not be
        // ready on the first callback. Recheck the local account-owned archive
        // after initialization instead of relying on in-memory WebView state.
        // This does not navigate or refresh an already restored thread.
        android.os.Handler startup=new android.os.Handler(android.os.Looper.getMainLooper());
        for(int delayMs:new int[]{350,900,1800,3500,6000}){
            startup.postDelayed(()->{
                if(!a.isFinishing()&&!a.isDestroyed())
                    VoicePlayerStyler.restoreColdStartOffline(a);
            },delayMs);
        }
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
    private boolean hasUsableNetwork(){
        try{
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)
                getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.Network n=cm==null?null:cm.getActiveNetwork();
            android.net.NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);
            return c!=null&&c.hasCapability(
                android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }catch(Exception e){return true;}
    }
    private void configureOffline(android.view.View v) {
        if (v instanceof android.webkit.WebView) {
            android.webkit.WebView w = (android.webkit.WebView)v;
            // Online must fetch the live origin. LOAD_CACHE_ELSE_NETWORK
            // can keep replaying a cached Cloudflare 522 timeout HTML.
            // Offline original chat is restored separately from local MHTML.
            w.getSettings().setCacheMode(
                hasUsableNetwork() ?
                android.webkit.WebSettings.LOAD_DEFAULT :
                android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK);
            w.getSettings().setDomStorageEnabled(true);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup)v;
            for (int i=0;i<g.getChildCount();i++) configureOffline(g.getChildAt(i));
        }
    }
    @Override public void onActivityStarted(Activity a){ configureOffline(a.getWindow().getDecorView()); }
    @Override public void onActivityStopped(Activity a){
        // Capture original glyphs only after the Chat screen is hidden.
        // Never alter its dimensions while a user opens Inbox/Chats.
        VoicePlayerStyler.captureOfflineAfterStop(a);
    }
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}
