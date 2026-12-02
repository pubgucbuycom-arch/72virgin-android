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
    // Hold a native, opaque startup surface until the WebView has actual
    // readable content. A fixed-time hideSplash previously exposed a blank
    // WebView for several frames and caused a visible flash during login.
    private final java.util.WeakHashMap<Activity,android.view.View> startingSurfaces=new java.util.WeakHashMap<>();
    private final java.util.WeakHashMap<Activity,Boolean> startupProbePending=new java.util.WeakHashMap<>();
    private final java.util.WeakHashMap<Activity,Integer> startupReadyCount=new java.util.WeakHashMap<>();
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());

    private boolean launcher(Activity a){
        return "com.virgin72.app.MainActivity".equals(a.getClass().getName());
    }
    private android.webkit.WebView findWebView(android.view.View v){
        if(v instanceof android.webkit.WebView)return (android.webkit.WebView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                android.webkit.WebView w=findWebView(g.getChildAt(i));
                if(w!=null)return w;
            }
        }
        return null;
    }
    private int dip(Activity a,int n){
        return (int)(n*a.getResources().getDisplayMetrics().density+0.5f);
    }
    private void addStartupSurface(Activity a){
        if(!launcher(a)||startingSurfaces.containsKey(a))return;
        // Match the app's launch surface instead of allowing Android's default
        // white window/background to show between the logo and the webpage.
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.rgb(250,251,253)));
        android.view.View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return;
        android.widget.FrameLayout root=(android.widget.FrameLayout)decor;
        android.widget.LinearLayout panel=new android.widget.LinearLayout(a);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        panel.setGravity(android.view.Gravity.CENTER);
        panel.setBackgroundColor(android.graphics.Color.rgb(250,251,253));
        // Display the actual 72Virgin bird app icon instead of a plain text title.
        // No externally generated or replacement branding is introduced.
        android.widget.ImageView bird=new android.widget.ImageView(a);
        bird.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
        bird.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        bird.setContentDescription("72Virgin");
        panel.addView(bird,new android.widget.LinearLayout.LayoutParams(dip(a,112),dip(a,112)));
        android.widget.TextView subtitle=new android.widget.TextView(a);
        subtitle.setText("Opening...");
        subtitle.setTextSize(13);
        subtitle.setTextColor(android.graphics.Color.rgb(111,122,142));
        subtitle.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams t=new android.widget.LinearLayout.LayoutParams(-1,-2);
        t.topMargin=dip(a,14);
        panel.addView(subtitle,t);
        android.widget.Button retry=new android.widget.Button(a);
        retry.setText("Retry");
        retry.setAllCaps(false);
        retry.setVisibility(android.view.View.GONE);
        android.widget.LinearLayout.LayoutParams rp=new android.widget.LinearLayout.LayoutParams(dip(a,160),dip(a,48));
        rp.topMargin=dip(a,24);
        panel.addView(retry,rp);
        retry.setOnClickListener(v->{
            android.webkit.WebView w=findWebView(a.getWindow().getDecorView());
            if(w!=null){
                subtitle.setText("Opening...");
                retry.setVisibility(android.view.View.GONE);
                w.reload();
            }
        });
        panel.setTag(new android.view.View[]{subtitle,retry});
        root.addView(panel,new android.widget.FrameLayout.LayoutParams(-1,-1));
        panel.bringToFront();
        startingSurfaces.put(a,panel);
    }
    private void hideOriginalSplash(Activity a){
        try{
            java.lang.reflect.Method hide=a.getClass().getDeclaredMethod("hideSplash");
            hide.setAccessible(true);
            hide.invoke(a);
        }catch(Exception e){
            android.util.Log.w("72VirginStartup","Original splash not available",e);
        }
    }
    private void releaseStartup(Activity a){
        android.view.View surface=startingSurfaces.remove(a);
        startupProbePending.remove(a);
        startupReadyCount.remove(a);
        if(surface==null)return;
        // The original splash stays behind our surface until meaningful
        // webpage content exists; fade the native cover after hiding it.
        hideOriginalSplash(a);
        surface.animate().alpha(0f).setDuration(160).withEndAction(()->{
            if(surface.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)surface.getParent()).removeView(surface);
        }).start();
    }
    private void probeStartup(Activity a,long since){
        if(!launcher(a)||a.isFinishing()||a.isDestroyed())return;
        if(!startingSurfaces.containsKey(a))return;
        android.webkit.WebView w=findWebView(a.getWindow().getDecorView());
        // This surface must never trap the user behind "Opening..." offline.
        VoicePlayerStyler.showOfflineAtLaunch(a);
        if(VoicePlayerStyler.offlineFallbackShown(a)){
            releaseStartup(a);
            return;
        }
        if(w!=null&&!Boolean.TRUE.equals(startupProbePending.get(a))){
            startupProbePending.put(a,Boolean.TRUE);
            try{
                w.evaluateJavascript("(function(){"+
                    "if(document.readyState==='loading'||!document.body)return 'wait';"+
                    "var body=document.body;var text=(body.innerText||'').trim();"+
                    "if(/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED|net::ERR_/i.test(text))return 'wait';"+
                    "if(document.querySelector('.google-signin-wrap')&&!window.__virginNativeGoogleInstalled)return 'wait';"+
                    "return text.length>20||document.querySelector('input,textarea,button')?'ready':'wait';"+
                    "})()",result->{
                        startupProbePending.remove(a);
                        if(!startingSurfaces.containsKey(a))return;
                        int count=startupReadyCount.containsKey(a)?startupReadyCount.get(a):0;
                        if("\"ready\"".equals(result)){
                            count++;startupReadyCount.put(a,count);
                            if(count>=2)releaseStartup(a);
                        }else startupReadyCount.put(a,0);
                    });
            }catch(Exception e){startupProbePending.remove(a);}
        }
        if(android.os.SystemClock.elapsedRealtime()-since>11000 && startingSurfaces.containsKey(a)){
            android.view.View surface=startingSurfaces.get(a);
            if(surface!=null&&surface.getTag() instanceof android.view.View[]){
                android.view.View[] views=(android.view.View[])surface.getTag();
                ((android.widget.TextView)views[0]).setText("Connection is taking longer than usual");
                views[1].setVisibility(android.view.View.VISIBLE);
            }
        }
        if(startingSurfaces.containsKey(a))ui.postDelayed(()->probeStartup(a,since),260);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){
        if(!launcher(a))return;
        addStartupSurface(a);
        // Offline launch never waits for the remote WebView to finish loading.
        VoicePlayerStyler.showOfflineAtLaunch(a);
        long started=android.os.SystemClock.elapsedRealtime();
        ui.postDelayed(()->probeStartup(a,started),120);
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
    @Override public void onActivityDestroyed(Activity a){
        android.view.View overlay=startingSurfaces.remove(a);
        if(overlay!=null&&overlay.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)overlay.getParent()).removeView(overlay);
        startupProbePending.remove(a);
        startupReadyCount.remove(a);
    }
}
