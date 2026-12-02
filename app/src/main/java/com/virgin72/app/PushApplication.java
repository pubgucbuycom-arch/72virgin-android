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
    // Keep the original MainActivity splash/logo. No added "Opening" screen.
    // Hide only when the actual page is ready, rather than on a fixed timer.
    private final android.os.Handler startupHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private android.webkit.WebView findStartupWebView(android.view.View view){
        if(view instanceof android.webkit.WebView)return (android.webkit.WebView)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.webkit.WebView result=findStartupWebView(group.getChildAt(i));
                if(result!=null)return result;
            }
        }
        return null;
    }
    private void hideOriginalSplash(Activity activity){
        if(activity.isFinishing()||activity.isDestroyed())return;
        try{
            java.lang.reflect.Method hide=activity.getClass().getDeclaredMethod("hideSplash");
            hide.setAccessible(true);
            hide.invoke(activity);
        }catch(Exception e){
            android.util.Log.w("72VirginStartup","Original splash hide unavailable",e);
        }
    }
    private void checkStartupReady(Activity activity,long start){
        if(activity.isFinishing()||activity.isDestroyed())return;
        android.webkit.WebView w=findStartupWebView(activity.getWindow().getDecorView());
        if(VoicePlayerStyler.offlineFallbackShown(activity)){
            hideOriginalSplash(activity);
            return;
        }
        if(w!=null){
            try{
                w.evaluateJavascript("(function(){"+
                    "if(document.readyState==='loading'||!document.body)return false;"+
                    "var body=document.body;var text=(body.innerText||'').trim();"+
                    "if(/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED|net::ERR_/i.test(text))return false;"+
                    "if(document.querySelector('.google-signin-wrap')&&!window.__virginNativeGoogleInstalled)return false;"+
                    "return text.length>20||!!document.querySelector('input,textarea,button');"+
                    "})()",value->{
                        if("true".equals(value)){
                            hideOriginalSplash(activity);
                        }else if(!activity.isFinishing()&&!activity.isDestroyed()){
                            startupHandler.postDelayed(()->checkStartupReady(activity,start),180);
                        }
                    });
                return;
            }catch(Exception ex){
                android.util.Log.w("72VirginStartup","WebView readiness probe failed",ex);
            }
        }
        // Avoid trapping users forever on a native splash if WebView cannot start.
        if(android.os.SystemClock.elapsedRealtime()-start<10000)
            startupHandler.postDelayed(()->checkStartupReady(activity,start),180);
        else
            hideOriginalSplash(activity);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){
        if(!"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return;
        long start=android.os.SystemClock.elapsedRealtime();
        startupHandler.postDelayed(()->checkStartupReady(a,start),120);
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
