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
    // Warm resumes can retain a valid document while the hardware surface misses
    // its initial frame. Repaint the existing view (never reload or synthesize input).
    private final java.util.WeakHashMap<Activity,Boolean> seenResume=new java.util.WeakHashMap<>();
    private final java.util.WeakHashMap<Activity,Object> repaintTickets=new java.util.WeakHashMap<>();

    private boolean currentRepaint(Activity a,Object ticket) {
        return repaintTickets.get(a)==ticket&&!a.isFinishing()&&!a.isDestroyed();
    }
    private void requestFrame(android.view.View view,Activity a,Object ticket,boolean visualFence) {
        if(!currentRepaint(a,ticket)||!view.isAttachedToWindow()||view.getVisibility()!=android.view.View.VISIBLE)return;
        if(view instanceof android.webkit.WebView) {
            final android.webkit.WebView web=(android.webkit.WebView)view;
            web.requestLayout();
            web.invalidate();
            web.postInvalidateOnAnimation();
            if(visualFence&&android.os.Build.VERSION.SDK_INT>=23&&web.getWidth()>0&&web.getHeight()>0) {
                try {
                    final java.lang.ref.WeakReference<Activity> owner=new java.lang.ref.WeakReference<>(a);
                    final java.lang.ref.WeakReference<android.webkit.WebView> target=new java.lang.ref.WeakReference<>(web);
                    web.postVisualStateCallback(android.os.SystemClock.uptimeMillis(),new android.webkit.WebView.VisualStateCallback(){
                        @Override public void onComplete(long id){
                            Activity resumed=owner.get();
                            android.webkit.WebView ready=target.get();
                            if(resumed==null||ready==null||!currentRepaint(resumed,ticket)||!ready.isAttachedToWindow())return;
                            ready.invalidate();
                            ready.postInvalidateOnAnimation();
                            resumed.getWindow().getDecorView().postInvalidateOnAnimation();
                        }
                    });
                } catch(RuntimeException ignored) {}
            }
        }
        if(view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)requestFrame(group.getChildAt(i),a,ticket,visualFence);
        }
    }
    private void repaintAfterWarmResume(Activity a) {
        if(!"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return;
        boolean warm=Boolean.TRUE.equals(seenResume.put(a,Boolean.TRUE));
        if(!warm)return; // Cold launch has its own visual-state/splash handling.
        final Object ticket=new Object();
        repaintTickets.put(a,ticket);
        final android.view.View decor=a.getWindow().getDecorView();
        // Run after Activity.onResume, then around the first window/compositor frames.
        // Bounded retries cover devices where focus is granted a little late.
        for(final long delay:new long[]{0,80,250,600,1000}) {
            decor.postDelayed(()->{
                if(!currentRepaint(a,ticket)||!decor.isAttachedToWindow())return;
                decor.requestLayout();
                decor.invalidate();
                decor.postInvalidateOnAnimation();
                requestFrame(decor,a,ticket,delay==80||delay==600);
            },delay);
        }
        // If the window gets focus after onResume, redraw on the actual focus edge.
        final android.view.ViewTreeObserver tree=decor.getViewTreeObserver();
        if(tree.isAlive()&&!a.hasWindowFocus()) {
            android.view.ViewTreeObserver.OnWindowFocusChangeListener focus=new android.view.ViewTreeObserver.OnWindowFocusChangeListener(){
                @Override public void onWindowFocusChanged(boolean focused){
                    if(!focused)return;
                    if(tree.isAlive())tree.removeOnWindowFocusChangeListener(this);
                    if(!currentRepaint(a,ticket))return;
                    decor.postOnAnimation(()->{
                        if(!currentRepaint(a,ticket))return;
                        decor.invalidate();
                        decor.postInvalidateOnAnimation();
                        requestFrame(decor,a,ticket,true);
                    });
                }
            };
            tree.addOnWindowFocusChangeListener(focus);
            // Never retain a listener if the window did not regain focus promptly.
            decor.postDelayed(()->{if(tree.isAlive())tree.removeOnWindowFocusChangeListener(focus);},1400);
        }
    }

    @Override public void onActivityResumed(Activity a){
        configureOffline(a.getWindow().getDecorView());
        VoicePlayerStyler.resume(a);
        VoicePlayerStyler.showOfflineAtLaunch(a);
        repaintAfterWarmResume(a);
        appVisible=true;
        if(!(a instanceof NotificationSettingsActivity)){
            PollingPush.foreground(this,true);
            PollingPush.onScreenAwake(this);
        }
        // All legacy offline launch/resume work runs first, exactly as before.
        PostedLinkBrowserActivity.prepare(a);
    }
    @Override public void onActivityPaused(Activity a){
        repaintTickets.remove(a);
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
    @Override public void onActivityStarted(Activity a){
        // onActivityCreated may run before the original setContentView().
        // On start the baked splash IDs exist, so suppress them before draw.
        VoicePlayerStyler.suppressLegacyLaunchArtwork(a);
        configureOffline(a.getWindow().getDecorView());
    }
    @Override public void onActivityStopped(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){VoicePlayerStyler.rememberTaskState(a,b);}
    @Override public void onActivityDestroyed(Activity a){repaintTickets.remove(a);seenResume.remove(a);AiOfflineArchive.release(a);}
}
