package com.virgin72.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.MediaStore;
import android.view.View;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import java.lang.ref.WeakReference;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.WeakHashMap;

/** Main-chat image-only bridge to Android's permissionless bottom-sheet Photo Picker. */
final class MainPhotoPicker extends WebChromeClient {
    static final String TOKEN="com.virgin72.app.ALBUM_PICK_TOKEN";
    static final int LIMIT=10;
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final WeakHashMap<WebView,Pending> pending=new WeakHashMap<>();
    private final WeakReference<Activity> activity;
    private final WebChromeClient stock;
    private MainPhotoPicker(Activity activity,WebChromeClient stock){
        this.activity=new WeakReference<>(activity);this.stock=stock;
    }
    @android.annotation.TargetApi(33)
    static void install(Activity activity,WebView view){
        if(Build.VERSION.SDK_INT<33||view==null||activity.isDestroyed())return;
        WebChromeClient old=view.getWebChromeClient();
        if(old!=null&&!(old instanceof MainPhotoPicker))view.setWebChromeClient(new MainPhotoPicker(activity,old));
    }
    private static String ownChat(String url){
        if(url==null)return "";
        Uri u=Uri.parse(url);
        if(!"https".equals(u.getScheme())||u.getUserInfo()!=null||
           (u.getPort()!=-1&&u.getPort()!=443)||!(u.getPath()==null||u.getPath().isEmpty()||"/".equals(u.getPath()))||
           !("72virgin.com".equals(u.getHost())||"www.72virgin.com".equals(u.getHost())))return "";
        String chat=u.getQueryParameter("chat");
        return OfflineOutbox.chatOk(chat)?chat:"";
    }
    private static boolean isMultiImage(FileChooserParams p){
        if(p==null||p.isCaptureEnabled()||p.getMode()!=FileChooserParams.MODE_OPEN_MULTIPLE)return false;
        String[] types=p.getAcceptTypes();
        if(types==null||types.length==0)return false;
        for(String type:types){
            if(type==null||!type.trim().toLowerCase(java.util.Locale.ROOT).matches("image/(?:\\*|jpeg|png|webp|gif)"))return false;
        }
        return true;
    }
    @Override @android.annotation.TargetApi(33)
    public boolean onShowFileChooser(WebView web,ValueCallback<Uri[]> callback,FileChooserParams p){
        Activity a=activity.get();
        final String chat=ownChat(web.getUrl());
        if(Build.VERSION.SDK_INT<33||a==null||a.isFinishing()||chat.isEmpty()||!isMultiImage(p))
            return stock.onShowFileChooser(web,callback,p);
        String owner=VoicePlayerStyler.cacheOwner(a);
        if(!OfflineOutbox.ownerOk(owner)||!OfflineOutbox.accountMatches(a,owner))
            return stock.onShowFileChooser(web,callback,p);
        Pending next=new Pending(a,web,owner,chat,callback);
        Pending previous=pending.put(web,next);
        if(previous!=null)previous.callback.onReceiveValue(null);
        try{
            a.startActivity(new Intent(a,OfflineOutboxPickerActivity.class).putExtra(TOKEN,next.key));
        }catch(RuntimeException noPickerScreen){
            pending.remove(web);
            return stock.onShowFileChooser(web,callback,p);
        }
        UI.postDelayed(()->complete(next.key,null),15*60*1000L);
        return true;
    }
    private static final class Pending {
        final WeakReference<Activity> activity;
        final WeakReference<WebView> web;
        final String key=UUID.randomUUID().toString(),owner,chat;
        final ValueCallback<Uri[]> callback;
        Pending(Activity a,WebView w,String o,String c,ValueCallback<Uri[]> cb){
            activity=new WeakReference<>(a);web=new WeakReference<>(w);owner=o;chat=c;callback=cb;
        }
    }
    private static Pending request(String key){
        if(key==null)return null;
        for(Pending one:pending.values())if(one.key.equals(key))return one;
        return null;
    }
    static boolean waiting(String key){return request(key)!=null;}
    static void complete(String key,Uri[] chosen){
        Pending one=request(key);
        if(one==null)return;
        WebView w=one.web.get();
        Activity a=one.activity.get();
        if(w!=null&&pending.get(w)==one)pending.remove(w);
        if(a==null||w==null||a.isDestroyed()||a.isFinishing()||!one.chat.equals(ownChat(w.getUrl()))||
           !OfflineOutbox.accountMatches(a,one.owner))chosen=null;
        one.callback.onReceiveValue(chosen);
    }
    @android.annotation.TargetApi(33)
    static Intent photoIntent(){
        return new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
            .putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,Math.min(LIMIT,MediaStore.getPickImagesMaxLimit()));
    }
    static Intent legacyIntent(){
        return new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
    static Uri[] results(Intent data){
        if(data==null)return null;
        LinkedHashSet<Uri> valid=new LinkedHashSet<>();
        ClipData clip=data.getClipData();
        for(int i=0;clip!=null&&i<clip.getItemCount()&&valid.size()<LIMIT;i++){
            Uri u=clip.getItemAt(i).getUri();
            if(u!=null&&"content".equals(u.getScheme()))valid.add(u);
        }
        Uri single=data.getData();
        if(valid.size()<LIMIT&&single!=null&&"content".equals(single.getScheme()))valid.add(single);
        return valid.isEmpty()?null:valid.toArray(new Uri[0]);
    }

    // Preserve the existing WebView behavior, including media fullscreen and popups.
    @Override public Bitmap getDefaultVideoPoster(){return stock.getDefaultVideoPoster();}
    @Override public View getVideoLoadingProgressView(){return stock.getVideoLoadingProgressView();}
    @Override public void onProgressChanged(WebView w,int p){stock.onProgressChanged(w,p);}
    @Override public void onReceivedTitle(WebView w,String t){stock.onReceivedTitle(w,t);}
    @Override public void onReceivedIcon(WebView w,Bitmap i){stock.onReceivedIcon(w,i);}
    @Override public void onReceivedTouchIconUrl(WebView w,String u,boolean p){stock.onReceivedTouchIconUrl(w,u,p);}
    @Override public boolean onCreateWindow(WebView w,boolean d,boolean g,Message m){return stock.onCreateWindow(w,d,g,m);}
    @Override public void onCloseWindow(WebView w){stock.onCloseWindow(w);}
    @Override public void onRequestFocus(WebView w){stock.onRequestFocus(w);}
    @Override public void onShowCustomView(View v,CustomViewCallback cb){stock.onShowCustomView(v,cb);}
    @Override public void onHideCustomView(){stock.onHideCustomView();}
    @Override public boolean onJsAlert(WebView w,String u,String m,JsResult r){return stock.onJsAlert(w,u,m,r);}
    @Override public boolean onJsConfirm(WebView w,String u,String m,JsResult r){return stock.onJsConfirm(w,u,m,r);}
    @Override public boolean onJsPrompt(WebView w,String u,String m,String v,JsPromptResult r){return stock.onJsPrompt(w,u,m,v,r);}
    @Override public boolean onJsBeforeUnload(WebView w,String u,String m,JsResult r){return stock.onJsBeforeUnload(w,u,m,r);}
    @Override public void onPermissionRequest(PermissionRequest r){stock.onPermissionRequest(r);}
    @Override public void onPermissionRequestCanceled(PermissionRequest r){stock.onPermissionRequestCanceled(r);}
    @Override public void onGeolocationPermissionsShowPrompt(String o,android.webkit.GeolocationPermissions.Callback cb){stock.onGeolocationPermissionsShowPrompt(o,cb);}
    @Override public void onGeolocationPermissionsHidePrompt(){stock.onGeolocationPermissionsHidePrompt();}
    @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage m){return stock.onConsoleMessage(m);}
}
