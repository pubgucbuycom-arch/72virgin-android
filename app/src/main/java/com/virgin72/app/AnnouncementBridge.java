package com.virgin72.app;

import android.app.Activity;
import android.content.Intent;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

final class AnnouncementBridge {
    private final WeakReference<Activity> activity;
    private static final WeakHashMap<WebView,AnnouncementBridge> attached=new WeakHashMap<>();
    private AnnouncementBridge(Activity a){activity=new WeakReference<>(a);}
    @JavascriptInterface public void openAnnouncements(){
        Activity a=activity.get();
        if(a==null||a.isFinishing()||a.isDestroyed())return;
        a.runOnUiThread(()->a.startActivity(new Intent(a,AnnouncementActivity.class)));
    }
    static void install(Activity a,WebView web){
        if(!attached.containsKey(web)){
            AnnouncementBridge bridge=new AnnouncementBridge(a);
            web.addJavascriptInterface(bridge,"VirginAppAnnouncements");
            attached.put(web,bridge);
        }
        web.evaluateJavascript("(function(){try{var head=document.querySelector('#notificationsTabPage .tab-header');"+
            "if(!head||document.getElementById('v29-app-announcements-link'))return;"+
            "var b=document.createElement('button');b.id='v29-app-announcements-link';"+
            "b.textContent='📣 App updates';b.type='button';"+
            "b.style.cssText='margin-left:auto;margin-right:12px;padding:8px 11px;border:0;border-radius:12px;background:#0d9488;color:white;font:600 12px sans-serif;cursor:pointer';"+
            "b.onclick=function(){VirginAppAnnouncements.openAnnouncements()};"+
            "head.insertBefore(b,head.lastElementChild||null);}catch(e){}})();",null);
    }
}
