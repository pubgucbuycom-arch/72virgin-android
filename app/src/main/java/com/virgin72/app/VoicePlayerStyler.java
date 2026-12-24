package com.virgin72.app;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.lang.ref.WeakReference;

/**
 * Enhances only the voice-message layout in the existing website WebView.
 * Content/notifications and the website's voice playback code are unchanged.
 */
public final class VoicePlayerStyler {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static WeakReference<Activity> active=new WeakReference<>(null);
    private static String injection;
    private static android.speech.tts.TextToSpeech tts;
    private static volatile boolean ready;
    private static boolean initializing;
    private static long lastInit;
    private static void ensureSpeech(Activity a){
        if(a==null||ready||initializing||android.os.SystemClock.elapsedRealtime()-lastInit<3000)return;
        lastInit=android.os.SystemClock.elapsedRealtime();
        if(tts!=null){tts.shutdown();tts=null;}
        initializing=true;
        tts=new android.speech.tts.TextToSpeech(a.getApplicationContext(),status->MAIN.post(()->{
            initializing=false;
            ready=status==android.speech.tts.TextToSpeech.SUCCESS;
        }));
        MAIN.postDelayed(()->{if(initializing){initializing=false;ready=false;}},10000);
    }
    public static final class SpeechBridge {
        @android.webkit.JavascriptInterface public void speak(String text,String lang,float rate,float pitch){
            MAIN.post(()->{if(!ready||tts==null){ensureSpeech(active.get());return;}
                tts.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
                if(tts.setLanguage(java.util.Locale.forLanguageTag(lang))<0)tts.setLanguage(java.util.Locale.US);
                tts.setSpeechRate(rate);tts.setPitch(pitch);
                android.os.Bundle params=new android.os.Bundle();
                params.putFloat(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_VOLUME,1f);
                if(tts.speak(text,android.speech.tts.TextToSpeech.QUEUE_FLUSH,params,"v29-call")==android.speech.tts.TextToSpeech.ERROR){ready=false;ensureSpeech(active.get());}
            });
        }
        @android.webkit.JavascriptInterface public void stop(){MAIN.post(()->{if(tts!=null)tts.stop();});}
        @android.webkit.JavascriptInterface public boolean ready(){return ready;}
        @android.webkit.JavascriptInterface public boolean isSpeaking(){return tts!=null && tts.isSpeaking();}
    }
    public static final class PaymentBridge {
        @android.webkit.JavascriptInterface public void open(String value){
            MAIN.post(()->{
                Activity a=active.get(); if(a==null)return;
                try {
                    android.net.Uri u=android.net.Uri.parse(value);
                    String host=u.getHost();
                    boolean upi="upi".equalsIgnoreCase(u.getScheme()) && "pay".equalsIgnoreCase(host);
                    boolean paypal="https".equalsIgnoreCase(u.getScheme()) && host!=null && (host.equalsIgnoreCase("paypal.com")||host.toLowerCase(java.util.Locale.ROOT).endsWith(".paypal.com")||host.equalsIgnoreCase("paypal.me"));
                    if(!upi&&!paypal)return;
                    a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,u));
                }catch(Exception e){android.widget.Toast.makeText(a,"No payment app available. Please install a UPI app or browser.",android.widget.Toast.LENGTH_LONG).show();}
            });
        }
    }
    public static final class ImageBridge {
        @android.webkit.JavascriptInterface public void share(String data) {
            MAIN.post(()->{
                Activity a=active.get(); if(a==null||a.isFinishing())return;
                WebView w=findWebView(a.getWindow().getDecorView());
                if(w==null)return;
                android.net.Uri page=android.net.Uri.parse(w.getUrl()==null?"":w.getUrl());
                String host=page.getHost();
                if(!"https".equals(page.getScheme())||!("72virgin.com".equals(host)||"www.72virgin.com".equals(host)||"chat.72virgin.com".equals(host)))return;
                if(android.os.Build.VERSION.SDK_INT<29){android.widget.Toast.makeText(a,"Image sharing requires Android 10 or later",0).show();return;}
                android.net.Uri uri=null;
                try {
                    if(data==null||data.length()>28000000||!data.startsWith("data:image/png;base64,"))throw new IllegalArgumentException("Invalid image");
                    byte[] bytes=android.util.Base64.decode(data.substring(22),android.util.Base64.DEFAULT);
                    android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                    if(!"image/png".equals(opts.outMimeType)||opts.outWidth<=0||opts.outHeight<=0)throw new IllegalArgumentException("Invalid PNG");
                    android.content.ContentValues v=new android.content.ContentValues();
                    v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"72Virgin-"+System.currentTimeMillis()+".png");
                    v.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");
                    v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/72Virgin");
                    v.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
                    uri=a.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
                    if(uri==null)throw new java.io.IOException("Cannot create image");
                    try(java.io.OutputStream out=a.getContentResolver().openOutputStream(uri)){if(out==null)throw new java.io.IOException();out.write(bytes);}
                    v.clear();v.put(android.provider.MediaStore.Images.Media.IS_PENDING,0);a.getContentResolver().update(uri,v,null,null);
                    android.content.Intent send=new android.content.Intent(android.content.Intent.ACTION_SEND);
                    send.setType("image/png");send.putExtra(android.content.Intent.EXTRA_STREAM,uri);
                    send.setClipData(android.content.ClipData.newRawUri("Image",uri));
                    send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(android.content.Intent.createChooser(send,"Share image"));
                }catch(Exception e){if(uri!=null)try{a.getContentResolver().delete(uri,null,null);}catch(Exception ignored){}android.widget.Toast.makeText(a,"Unable to share image",0).show();}
            });
        }
    }
    // Explicit Google button uses Android's device account chooser; the website keeps
    // responsibility for verifying the ID token and creating its own session cookie.
    private static final String GOOGLE_WEB_CLIENT_ID="778119589279-5u5h71qmf1fpuf8kp1o5d3mmoo6b0q4r.apps.googleusercontent.com";
    private static boolean googleRequestActive;
    private static boolean isTrustedPage(WebView w) {
        if(w==null)return false;
        try {
            android.net.Uri u=android.net.Uri.parse(w.getUrl());
            String host=u.getHost();
            return "https".equalsIgnoreCase(u.getScheme()) &&
                ("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host)||"chat.72virgin.com".equalsIgnoreCase(host));
        } catch(Exception e){return false;}
    }
    private static void googleReply(Activity a,String token,String message) {
        WebView w=findWebView(a.getWindow().getDecorView());
        if(!isTrustedPage(w))return;
        String script= token!=null
            ? "window.p72NativeGoogleComplete&&window.p72NativeGoogleComplete("+org.json.JSONObject.quote(token)+")"
            : "window.p72NativeGoogleError&&window.p72NativeGoogleError("+org.json.JSONObject.quote(message==null?"Google sign-in failed":message)+")";
        w.evaluateJavascript(script,null);
    }
    public static final class GoogleBridge {
        @android.webkit.JavascriptInterface public void start() {
            MAIN.post(()->{
                Activity a=active.get();
                if(a==null||a.isFinishing()||a.isDestroyed()||googleRequestActive)return;
                WebView w=findWebView(a.getWindow().getDecorView());
                if(!isTrustedPage(w))return;
                googleRequestActive=true;
                try {
                    com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption option =
                        new com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(GOOGLE_WEB_CLIENT_ID).build();
                    androidx.credentials.GetCredentialRequest request =
                        new androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build();
                    androidx.credentials.CredentialManager.create(a).getCredentialAsync(
                        a,request,null,androidx.core.content.ContextCompat.getMainExecutor(a),
                        new androidx.credentials.CredentialManagerCallback<androidx.credentials.GetCredentialResponse,androidx.credentials.exceptions.GetCredentialException>(){
                            @Override public void onResult(androidx.credentials.GetCredentialResponse response) {
                                googleRequestActive=false;
                                try {
                                    androidx.credentials.Credential credential=response.getCredential();
                                    if(!(credential instanceof androidx.credentials.CustomCredential))throw new IllegalArgumentException("Unsupported credential");
                                    androidx.credentials.CustomCredential custom=(androidx.credentials.CustomCredential)credential;
                                    if(!com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(custom.getType()))
                                        throw new IllegalArgumentException("Incorrect credential type");
                                    String token=com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(custom.getData()).getIdToken();
                                    googleReply(a,token,null);
                                }catch(Exception ex){android.util.Log.w("72VirginGoogle","Credential parse failed",ex);googleReply(a,null,"Unable to sign in with Google. Please try again.");}
                            }
                            @Override public void onError(androidx.credentials.exceptions.GetCredentialException e) {
                                googleRequestActive=false;
                                if(e instanceof androidx.credentials.exceptions.GetCredentialCancellationException){googleReply(a,null,"Google sign-in cancelled");return;}
                                android.util.Log.w("72VirginGoogle","Native sign-in failed",e);
                                googleReply(a,null,"Google sign-in unavailable. Check Google Play services and app configuration.");
                            }
                        });
                }catch(Exception e){
                    googleRequestActive=false;
                    android.util.Log.w("72VirginGoogle","Cannot start account picker",e);
                    googleReply(a,null,"Google sign-in unavailable on this phone.");
                }
            });
        }
    }
    private static final GoogleBridge GOOGLE=new GoogleBridge();
    private static final ImageBridge IMAGE=new ImageBridge();
    private static final PaymentBridge PAYMENT=new PaymentBridge();
    private static final SpeechBridge SPEECH=new SpeechBridge();
    // A JavaScript interface registered after navigation becomes visible only on
    // the *next* page load. Refresh once on a page containing the login widget.
    // Leave the signed-in chat and other pages untouched.
    private static final java.util.WeakHashMap<WebView,Boolean> GOOGLE_BOOTSTRAPPED=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Boolean> GOOGLE_PROBING=new java.util.WeakHashMap<>();
    private static void ensureGoogleBridgeReady(WebView webView){
        if(GOOGLE_BOOTSTRAPPED.containsKey(webView)||GOOGLE_PROBING.containsKey(webView))return;
        GOOGLE_PROBING.put(webView,Boolean.TRUE);
        try{
            webView.evaluateJavascript("(function(){if(document.readyState==='loading')return 'loading';"+
              "if(!document.querySelector('.google-signin-wrap'))return 'absent';"+
              "return typeof window.VirginGoogleSignIn==='undefined'?'reload':'ready';})()",state->{
                GOOGLE_PROBING.remove(webView);
                if(!isTrustedPage(webView))return;
                if("\"reload\"".equals(state)){
                    // Avoid a forced WebView reload during the first ever login,
                    // which could interrupt session initialization. The bridge
                    // remains installed for the next normal navigation.
                    GOOGLE_BOOTSTRAPPED.put(webView,Boolean.TRUE);
                }else if("\"ready\"".equals(state)){
                    GOOGLE_BOOTSTRAPPED.put(webView,Boolean.TRUE);
                }
            });
        }catch(Exception ignored){GOOGLE_PROBING.remove(webView);}
    }

    // Native offline fallback: only cover a blank/error WebView. A cached
    // webpage remains visible and can still be read without a connection.
    private static final java.util.WeakHashMap<Activity,android.view.View> OFFLINE_VIEWS=new java.util.WeakHashMap<>();
    private static long resumedAt;
    private static final java.util.WeakHashMap<Activity,Boolean> STARTUP_FAILED=new java.util.WeakHashMap<>();
    // Prevent the offline polling loop from re-adding an overlay after the
    // original cached Chat WebView has already rendered successfully.
    private static final java.util.WeakHashMap<Activity,Boolean> OFFLINE_CHAT_NAVIGATED=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Long> SAVED_RECONNECT_AT=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,String> RECOVERY_TARGET=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Object> CHECKING_READY=new java.util.WeakHashMap<>();
    private static boolean hasConnection(Activity a) {
        try {
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo info=cm==null?null:cm.getActiveNetworkInfo();
            if(android.os.Build.VERSION.SDK_INT>=23){
                android.net.Network active=cm==null?null:cm.getActiveNetwork();
                android.net.NetworkCapabilities caps=active==null?null:cm.getNetworkCapabilities(active);
                return caps!=null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            }
            return info!=null&&info.isConnected();
        }catch(SecurityException e){
            android.util.Log.w("72VirginOffline","Network permission unavailable",e);
            return true;
        }
    }
    private static int dp(Activity a,float n) {
        return (int)(n*a.getResources().getDisplayMetrics().density+0.5f);
    }
    // Read the persisted website cookies to choose an offline landing.
    // Offline state does not confer authenticated access to server data.
    private static boolean hasSavedLogin(android.content.Context a) {
        try {
            String cookies=android.webkit.CookieManager.getInstance().getCookie("https://72virgin.com/");
            if(cookies==null)return false;
            boolean uid=false,remember=false,signedOut=false;
            for(String part:cookies.split(";")){
                String item=part.trim();
                if(item.startsWith("72virgin_user_id=") && item.length()>"72virgin_user_id=".length())uid=true;
                if(item.startsWith("72virgin_remember=") && item.length()>"72virgin_remember=".length())remember=true;
                if(item.startsWith("p72_login_v2=") && item.length()>"p72_login_v2=".length())remember=true;
                if(item.equals("72virgin_signed_out=1")||item.equals("72virgin_chat_signed_out=1"))signedOut=true;
            }
            return uid&&remember&&!signedOut;
        }catch(Exception ignored){return false;}
    }

    // Cache only already-visible text, never cookies, tokens, forms or hidden elements.
    // Keep data per signed-in account in application-private storage. This is a
    // limited, read-only offline snapshot, not message sync or background delivery.
    static String cacheOwner(android.content.Context a){
        try{
            String cookies=android.webkit.CookieManager.getInstance().getCookie("https://72virgin.com/");
            if(cookies==null||!hasSavedLogin(a))return null;
            for(String part:cookies.split(";")){
                String p=part.trim();
                if(p.startsWith("72virgin_user_id=")){
                    String uid=p.substring("72virgin_user_id=".length()).trim();
                    if(uid.isEmpty())return null;
                    byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
                    StringBuilder out=new StringBuilder();
                    for(byte b:digest)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
                    return out.toString();
                }
            }
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Account cache identification skipped",ex);}
        return null;
    }

    static String outboxOwner(android.content.Context c){return cacheOwner(c);}
    private static final String APK_CONTACT_ACTION_SPACING="@media(max-width:768px){\n #chatWindowHeader:not(.selection-mode) #normalHeaderActions:has(> :is(button,a[role=\"button\"]).block-btn){column-gap:0!important}\n #chatWindowHeader:not(.selection-mode) #normalHeaderActions:dir(ltr):has(> :is(button,a[role=\"button\"]).block-btn) > :is(button,a[role=\"button\"])[title=\"Voice Call\"],\n #chatWindowHeader:not(.selection-mode) #normalHeaderActions:dir(rtl):has(> :is(button,a[role=\"button\"]).block-btn) > :is(button,a[role=\"button\"])[title=\"Block User\"]{--p72-action-x:7px!important}\n #chatWindowHeader:not(.selection-mode) #normalHeaderActions:dir(ltr):has(> :is(button,a[role=\"button\"]).block-btn) > :is(button,a[role=\"button\"])[title=\"Block User\"],\n #chatWindowHeader:not(.selection-mode) #normalHeaderActions:dir(rtl):has(> :is(button,a[role=\"button\"]).block-btn) > :is(button,a[role=\"button\"])[title=\"Voice Call\"]{--p72-action-x:-7px!important}\n}\n";
    private static final String CHAT_COMPOSER_CENTER="@media(max-width:768px){#chatInputBox #userInput{box-sizing:border-box;padding-top:15px;padding-bottom:15px}}@media(max-width:480px){#chatInputBox #userInput{padding-top:16px;padding-bottom:16px}}";
    private static final String ONLINE_CHAT_IDENTITY="(function(){\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||!document.getElementById('chatWindow'))return;\n if(window.__p72ChatIdentityInstalled)return;\n const open=window.proceedWithChatLoad,update=window.updateChatHeaderFromCache,render=window.renderChatMessages;\n if(typeof open!=='function'||typeof update!=='function'||typeof render!=='function')return;\n window.__p72ChatIdentityInstalled=true;\n const idOf=id=>/^[A-Za-z0-9_-]{1,100}$/.test(String(id||''))&&String(id)!=='0'?String(id):'';\n const route=()=>idOf(new URLSearchParams(location.search).get('chat'));\n const by=id=>document.getElementById(id);\n const related=id=>idOf(id)&&route()===String(id);\n const avatarState=new WeakMap();\n const style=document.createElement('style');\n document.documentElement.setAttribute('data-p72-live-avatar-gate','');\n style.textContent='html[data-p72-live-avatar-gate] #chatWindowHeader .avatar[data-p72-avatar-slot]{border-radius:50%;background:#f0f0f0;}'+\n   'html[data-p72-live-avatar-gate] #chatWindowHeader #chatHeaderAvatar[data-p72-avatar-pending]{visibility:hidden!important;}';\n (document.head||document.documentElement).appendChild(style);\n function avatarPending(img,hidden){\n   const slot=img.closest('.avatar');\n   if(hidden){img.setAttribute('data-p72-avatar-pending','');if(slot)slot.setAttribute('data-p72-avatar-slot','');}\n   else{img.removeAttribute('data-p72-avatar-pending');if(slot)slot.removeAttribute('data-p72-avatar-slot');}\n }\n function watchAvatar(img,key){\n   if(!img)return;\n   let state=avatarState.get(img);\n   if(!state){\n     state={key:''};avatarState.set(img,state);\n     state.refresh=()=>{\n       let ready=false;\n       const raw=img.getAttribute('src');\n       if(raw&&state.key&&related(state.key)&&img.complete&&img.naturalWidth>0){\n         try{ready=img.currentSrc===new URL(raw,document.baseURI).href;}catch(_){}\n       }\n       avatarPending(img,!ready);\n     };\n     img.addEventListener('load',state.refresh);\n     img.addEventListener('error',state.refresh);\n     if(typeof MutationObserver==='function')new MutationObserver(state.refresh).observe(img,{attributes:true,attributeFilter:['src','srcset']});\n   }\n   state.key=key;state.refresh();\n }\n if(route())watchAvatar(by('chatHeaderAvatar'),route());\n let pending='';\n function prepare(id){\n   const rows=[...document.querySelectorAll('#chatList .chat-item[data-id]')];\n   const row=rows.find(n=>n.getAttribute('data-id')===id);\n   const rowTitle=row&&row.querySelector('.chat-info .name,.chat-name-text');\n   const rowText=rowTitle&&(rowTitle.querySelector('.chat-name-text')||rowTitle.firstChild);\n   const name=(rowText&&rowText.textContent||'').trim().slice(0,100);\n   const header=by('chatWindowHeader'),title=by('chatHeaderName'),avatar=by('chatHeaderAvatar'),\n     status=by('chatHeaderStatus'),input=by('userInput'),actions=by('normalHeaderActions');\n   if(header)header.dataset.p72HeaderChat=id;\n   if(title){\n     title.textContent='';\n     const t=document.createElement('span');t.className='chat-name-text';t.textContent=name||'Chat';title.append(t);\n     const badge=rowTitle&&rowTitle.querySelector('.verified-badge-small,.verified-badge-large');\n     if(badge)title.append(badge.cloneNode(true));\n   }\n   if(avatar){\n     avatarPending(avatar,true);\n     avatar.onerror=null;avatar.onclick=null;avatar.removeAttribute('src');avatar.removeAttribute('srcset');\n     const img=row&&row.querySelector('.avatar img');\n     const src=img&&img.complete&&img.naturalWidth>0&&img.currentSrc;\n     if(src)avatar.src=src;\n     watchAvatar(avatar,id);\n     if(typeof window.openProfileOrGroup==='function')avatar.onclick=()=>{if(related(id))window.openProfileOrGroup(id);};\n   }\n   if(status){status.textContent='';status.className='status';}\n   if(input)input.placeholder=name?'Message '+name:'Type a message...';\n   if(actions){actions.style.visibility='hidden';pending=id;}\n }\n const actions=by('normalHeaderActions');\n // The PHP can reuse the correct buttons when this chat is reopened.\n // In that case no children change, so the observer alone cannot reveal them.\n function revealActions(id, changed){\n   if(!actions||!id||pending!==id||!related(id)||!actions.childElementCount)return;\n   const bound=actions.dataset.p72ActionChat;\n   if(bound!==id&&!(changed&&!bound))return;\n   actions.style.visibility='';\n   pending='';\n }\n if(actions&&typeof MutationObserver==='function')new MutationObserver(()=>{\n   revealActions(pending,true);\n }).observe(actions,{childList:true});\n window.proceedWithChatLoad=function(id){\n   const key=idOf(id),h=by('chatWindowHeader');\n   if(key&&(key!==route()||(h&&h.dataset.p72HeaderChat&&h.dataset.p72HeaderChat!==key)))prepare(key);\n   const result=open.apply(this,arguments);\n   if(key&&related(key)){watchAvatar(by('chatHeaderAvatar'),key);revealActions(key,false);}\n   return result;\n };\n window.updateChatHeaderFromCache=function(id){\n   if(!related(id))return;\n   const result=update.apply(this,arguments),h=by('chatWindowHeader');\n   if(h)h.dataset.p72HeaderChat=String(id);\n   watchAvatar(by('chatHeaderAvatar'),String(id));\n   return result;\n };\n window.renderChatMessages=function(items,id){\n   if(!related(id))return;\n   return render.apply(this,arguments);\n };\n})()";
    private static final String CHAT_COMPOSER_SCRIPT=
        "(function(css){if(!document.getElementById('chatInputBox')||document.getElementById('p72ComposerCenter'))return;"+
        "var s=document.createElement('style');s.id='p72ComposerCenter';s.textContent=css;(document.head||document.documentElement).appendChild(s);})("+
        org.json.JSONObject.quote(CHAT_COMPOSER_CENTER)+");";
    private static final String OUTBOX_ROWS="function p72RenderQueue(box,items,offline,host,key){\n if(!box)return;\n const add=(parent,tag,klass,text)=>{const n=document.createElement(tag);n.className=klass||'';if(text!=null)n.textContent=text;parent.append(n);return n;};\n const svg=(n,shape,label)=>{\n   const icon=document.createElementNS('http://www.w3.org/2000/svg','svg');icon.setAttribute('viewBox','0 0 24 24');icon.setAttribute('width','15');icon.setAttribute('height','15');\n   if(label)icon.setAttribute('aria-label',label);else icon.setAttribute('aria-hidden','true');\n   const p=document.createElementNS(icon.namespaceURI,'path');p.setAttribute('d',shape);p.setAttribute('fill','currentColor');icon.append(p);n.append(icon);\n };\n const duration=n=>Math.floor(n/60)+':'+String(Math.floor(n%60)).padStart(2,'0');\n const matches=new Map(Array.from(box.querySelectorAll('.message[data-msg-id]'),n=>[n.dataset.msgId,n]));\n const existing=new Map(Array.from(box.querySelectorAll('[data-p72-outbox-id]'),n=>[n.dataset.p72OutboxId,n]));\n const dimensions=(w,h)=>Number.isFinite(w)&&Number.isFinite(h)&&w>0&&h>0&&w<=32768&&h<=32768;\n const visualSize=(el,w,h,video)=>{\n   if(!dimensions(w,h))return;\n   el.style.width=Math.min(w,video?320:w,400*w/h)+'px';\n   el.style.aspectRatio=w+' / '+h;\n };\n const graft=(node,row)=>{\n   if(node.querySelector('[data-p72-materialized]'))return;\n   const photo=row.kind==='image',old=photo?[...node.children].find(n=>n.tagName==='IMG')||node.querySelector('img.image-attachment'):node.querySelector('.video-wrapper,video');\n   const media=document.createElement(photo?'img':'video');\n   media.style.cssText='max-width:100%;max-height:400px;height:auto;display:block;object-fit:contain;border-radius:12px;margin:4px 0';\n   visualSize(media,Number(row.mediaWidth),Number(row.mediaHeight),!photo);\n   if(photo){media.alt='Saved image';media.loading='lazy';media.addEventListener('load',()=>visualSize(media,media.naturalWidth,media.naturalHeight,false),{once:true});}\n   else{\n     media.controls=true;media.playsInline=true;media.preload=row.mediaPoster?'none':'metadata';\n     if(row.mediaPoster)media.poster='/queued-poster/'+row.id;\n     media.addEventListener('loadedmetadata',()=>visualSize(media,media.videoWidth,media.videoHeight,true),{once:true});\n   }\n   media.setAttribute('data-p72-materialized',row.kind);media.src='/queued-media/'+row.id;\n   if(old)old.replaceWith(media);else node.insertBefore(media,node.firstChild);\n };\n const safeUpload=x=>typeof x==='string'&&/^\\/uploads\\/[A-Za-z0-9_./-]+$/.test(x)&&!x.includes('..')?x:'';\n const onView=window.__p72QueueVisibleVideo||(window.__p72QueueVisibleVideo=typeof IntersectionObserver==='function'?\n   new IntersectionObserver(entries=>{for(const entry of entries){if(!entry.isIntersecting)continue;\n     const video=entry.target;window.__p72QueueVisibleVideo.unobserve(video);\n     if(video.isConnected&&!video.getAttribute('poster')){\n       video.preload='auto';\n     }\n   }},{rootMargin:'120px 0px'}):null);\n const drop=n=>{\n   if(onView){const v=n.querySelector('video');if(v)onView.unobserve(v);}\n   n.remove();\n };\n const shown=new Set();\n const shouldScroll=box.scrollHeight-box.clientHeight-box.scrollTop<110;\n let change=false;\n for(const row of items){\n   if(row.state==='draft'||!/^[0-9a-f-]{36}$/.test(row.id))continue;\n   const confirmed=row.serverId&&matches.get(row.serverId);\n   if(confirmed){\n     if(offline&&confirmed.classList.contains('sent')&&row.state==='accepted'&&(row.kind==='image'||row.kind==='video')&&row.mediaAvailable)graft(confirmed,row);\n     continue;\n   }\n   shown.add(row.id);\n   let node=existing.get(row.id);\n   const src=row.kind==='text'?'':offline?('/queued-media/'+row.id):safeUpload(row.serverMedia);\n   const poster=row.kind==='video'?(offline?(row.mediaPoster?'/queued-poster/'+row.id:''):safeUpload(row.serverPoster)):'';\n   const w=Number(row.mediaWidth),h=Number(row.mediaHeight);\n   const bubbleSignature=JSON.stringify([row.kind,row.text,row.duration,src,poster,w||0,h||0]);\n   if(node&&node.dataset.bubble===bubbleSignature&&node.dataset.state===row.state)continue;\n   const fresh=!node;\n   const rebuild=fresh||node.dataset.bubble!==bubbleSignature;\n   if(rebuild){\n     const after=node&&node.nextSibling;\n     if(node)drop(node);\n     node=add(box,'div','message sent p72-local-pending'+(row.kind==='voice'?' voice-message':''));\n     if(after&&after.parentNode===box)box.insertBefore(node,after);\n     node.dataset.p72OutboxId=row.id;node.dataset.bubble=bubbleSignature;\n     if(row.kind==='voice'){\n       const bubble=add(node,'div','voice-message-bubble'), inner=add(bubble,'div','voice-bubble-inner');\n       inner.style.gridTemplateColumns='30px minmax(105px,1fr) auto';\n       const avatar=document.querySelector('#chatListPanel .my-avatar img, #myAvatar img, img.my-avatar, .self-avatar img, img.self-avatar, .message.sent:not(.p72-local-pending) img.v29-voice-avatar');\n       if(avatar&&avatar.getAttribute('src')){\n         const pic=add(inner,'img','v29-voice-avatar');pic.src=avatar.getAttribute('src');pic.alt='';\n       }else inner.style.setProperty('grid-template-columns','30px minmax(90px,1fr) auto','important');\n       const play=add(inner,'button','play-pause-btn');play.type='button';play.title='Play voice message';\n       const wave=add(inner,'div','voice-waveform'), clock=add(inner,'span','voice-time',duration(row.duration||0));\n       if(!avatar){play.style.setProperty('grid-column','1','important');wave.style.setProperty('grid-column','2','important');clock.style.setProperty('grid-column','3','important');}\n       const triangle='M8 5v14l11-7z', pause='M6 5h4v14H6z M14 5h4v14h-4z';\n       svg(play,triangle);\n       for(let i=0;i<40;i++){const bar=add(wave,'span','wave-bar');bar.style.height=(25+((i*37+i*i*7+17)%68))+'%';}\n       if(src){\n         const audio=add(bubble,'audio','');audio.preload='none';audio.src=src;audio.hidden=true;\n         play.onclick=()=>{if(audio.paused)audio.play().catch(()=>{});else audio.pause();};\n         const paint=()=>{\n           const total=Number.isFinite(audio.duration)?audio.duration:(row.duration||1);\n           const bars=wave.children;\n           for(let i=0;i<bars.length;i++)bars[i].classList.toggle('played',i/bars.length<audio.currentTime/total);\n           clock.textContent=duration(audio.paused?total:audio.currentTime);\n         };\n         audio.ontimeupdate=paint;audio.onloadedmetadata=paint;\n         audio.onplay=()=>{play.textContent='';svg(play,pause);};audio.onpause=audio.onended=()=>{play.textContent='';svg(play,triangle);paint();};\n         wave.onclick=e=>{const r=wave.getBoundingClientRect();if(Number.isFinite(audio.duration)&&r.width)audio.currentTime=Math.max(0,Math.min(1,(e.clientX-r.left)/r.width))*audio.duration;};\n       }else play.disabled=true;\n     }else if(row.kind==='image'||row.kind==='video'){\n       const img=row.kind==='image', known=dimensions(w,h);\n       if(src&&img){\n         const media=add(node,'img','p72-queue-image');\n         media.alt='Image';media.loading='lazy';media.decoding='async';\n         media.style.cssText='max-width:100%;max-height:400px;width:auto;height:auto;border-radius:12px;display:block;margin:4px 0;object-fit:contain';\n         if(known){media.width=w;media.height=h;visualSize(media,w,h,false);}\n         media.addEventListener('load',()=>visualSize(media,media.naturalWidth,media.naturalHeight,false),{once:true});\n         media.src=src;\n         if(!offline&&typeof window.openLightbox==='function')media.onclick=()=>window.openLightbox(src,'image');\n       }else if(src){\n         const wrapper=add(node,'div','video-wrapper p72-queue-video');\n         wrapper.dataset.p72Ready='1';\n         wrapper.style.cssText='max-width:100%;max-height:400px;min-height:0;border-radius:12px;margin:4px 0;overflow:hidden;position:relative;background:#1a1a2e;display:flex;align-items:center;justify-content:center';\n         visualSize(wrapper,known?w:320,known?h:180,true);\n         const media=add(wrapper,'video','message-video');\n         // Use the original online video frame geometry, without letting the online\n         // watch-all-videos hook opt each queue item into eager network loading.\n         media._p72Sized=true;media.dataset.p72Visual='1';\n         media.style.cssText='width:100%;height:100%;max-width:100%;max-height:none;min-height:0;display:block;object-fit:contain;background:#1a1a2e';\n         media.preload='none';media.playsInline=true;media.controls=!poster;\n         if(poster){\n           media.poster=poster;\n           const play=add(wrapper,'button','p72-video-poster-play');play.type='button';play.setAttribute('aria-label','Play video');\n           play.style.cssText='position:absolute;inset:0;top:0;right:0;bottom:0;left:0;width:100%;height:100%;display:grid;place-items:center;border:0;background:transparent;cursor:pointer;padding:0';\n           const disk=add(play,'span','p72-poster-play-icon');\n           disk.style.cssText='width:32px;height:32px;border-radius:50%;background:rgba(20,20,20,.48);color:white;display:grid;place-items:center;pointer-events:none';\n           svg(disk,'M8 5v14l11-7z');\n           play.addEventListener('click',e=>{\n             e.preventDefault();e.stopPropagation();\n             play.hidden=true;play.style.display='none';media.controls=true;\n             const reset=()=>{media.controls=false;play.hidden=false;play.style.display='grid';};\n             try{const playing=media.play();if(playing&&typeof playing.catch==='function')playing.catch(reset);}\n             catch(_){reset();}\n           });\n         }\n         media.addEventListener('loadedmetadata',()=>visualSize(wrapper,media.videoWidth,media.videoHeight,true));\n         media.src=src;\n         if(!poster&&onView)onView.observe(media);\n       }else{\n         const place=add(node,'div','p72-media-wait');\n         place.setAttribute('aria-label',img?'Image pending':'Video pending');\n         place.style.cssText='width:160px;max-width:100%;aspect-ratio:16/9;display:grid;place-items:center;opacity:.65';\n         if(known)visualSize(place,w,h,!img);\n         svg(place,img?'M2 3h20v18H2z M4 19h16l-5-7-4 4-3-3z':'M3 5h13v14H3z M17 9l5-3v12l-5-3z');\n       }\n     }\n     if(row.text){const t=add(node,'span','msg-text',row.text);t.style.whiteSpace='pre-wrap';}\n     const time=new Date(row.created||Date.now()).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'});\n     const footer=add(node,'span','msg-time',time+' ');add(footer,'span','msg-status p72-delivery-icon');\n     change=true;\n   }\n   node.dataset.state=row.state;\n   const status=node.querySelector('.p72-delivery-icon');status.textContent='';\n   const err=['failed','check','server'].includes(row.state);\n   const accepted=row.state==='accepted';\n   const label=accepted?'Sent':err?(row.detail||'Not sent'):'Pending';\n   status.title=label;status.setAttribute('aria-label',label);status.style.cssText='display:inline-flex;vertical-align:middle;opacity:.85';\n   svg(status,accepted?'M3 12l6 6L21 6l-1.4-1.4L9 15.2l-4.6-4.6z':\n       err?'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm-1 5h2v7h-2zm0 9h2v2h-2z':\n       'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 2a8 8 0 1 1 0 16 8 8 0 0 1 0-16zm-1 3h2v5l3 2-1 1.6-4-2.6z');\n   status.onclick=offline&&err?()=>{\n     if(row.state==='check'&&confirm('Check the chat first. Retry this message only if it was not already sent.'))host.retry(key,row.id);\n   }:null;\n }\n for(const [id,n] of existing)if(!shown.has(id)){drop(n);change=true;}\n const empty=box.querySelector('.empty-chat-state');\n if(empty)empty.hidden=shown.size>0;\n if(shouldScroll&&change)box.scrollTop=box.scrollHeight;\n}\n";
    private static final String OUTBOX_COMPOSER="(function(){\n const host=window.VirginOfflineOutbox, key=document.body.getAttribute('data-p72-outbox-chat'), by=id=>document.getElementById(id);\n if(!host||!key)return;\n const input=by('userInput')||document.querySelector('#chatInputBox textarea'),send=by('sendBtn'),attach=by('singleAttachBtn'),box=by('messagesContainer');\n if(!input||!send||!box)return;\n const mic=send.innerHTML, arrow='<svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"20\" height=\"20\"><path fill=\"currentColor\" d=\"M2 21l20-9L2 3l4 8 10 1-10 1z\"/></svg>';\n const menu=by('attachPopup'), rec=by('voiceRecordingOverlay'), video=by('videoPreviewOverlay'), preview=by('mediaPreviewContainer');\n const timer=by('voiceRecTimer'), player=by('vpVideoPlayer'), caption=by('vpCaption');\n const photo=by('mediaPreviewImg');let draft=null,mode='',pendingSig='';\n function on(n,handler){if(n)n.addEventListener('click',e=>{e.preventDefault();e.stopPropagation();handler();});}\n function active(n,yes){if(n)n.classList.toggle('active',!!yes);}\n function time(s){return Math.floor(s/60)+':'+String(Math.floor(s%60)).padStart(2,'0');}\n function error(s){if(s)alert(s);}\n function sendMedia(text){\n   if(!draft)return;\n   const e=host.sendDraft(key,draft.id,text);\n   if(e){error(e);return;}\n   input.value='';update();\n }\n function update(){\n   let items=[],recording=false;\n   try{items=JSON.parse(host.pending(key));recording=host.recording();}catch(_){}\n   const sig=JSON.stringify(items);\n   if(sig!==pendingSig){p72RenderQueue(box,items,true,host,key);pendingSig=sig;}\n   const chosen=items.filter(x=>x.state==='draft').pop()||null;\n   if((chosen&&chosen.id)!==(draft&&draft.id)){\n     draft=chosen;\n     active(preview,draft&&draft.kind==='image');active(video,draft&&draft.kind==='video');\n     if(photo){photo.style.display=draft&&draft.kind==='image'?'block':'none';if(draft&&draft.kind==='image')photo.src='/queued-media/'+draft.id;else photo.removeAttribute('src');}\n     if(by('mediaPreviewName'))by('mediaPreviewName').textContent=draft?.name||'';\n     if(by('mediaPreviewSize'))by('mediaPreviewSize').textContent=((draft?.size||0)/1048576).toFixed(2)+' MB';\n     if(by('mediaPreviewType'))by('mediaPreviewType').textContent='Image';\n     if(player){\n       if(draft&&draft.kind==='video'){caption.value='';player.src='/queued-media/'+draft.id;}\n       else{player.pause();player.removeAttribute('src');player.load();}\n     }\n   }\n   active(rec,recording);\n   if(recording&&timer)timer.textContent=time(host.recordingSeconds());\n   const showSend=!!(input.value.trim()||draft);\n   const next=showSend?'Send message':'Record voice message';\n   if(next!==mode){mode=next;send.innerHTML=showSend?arrow:mic;send.setAttribute('aria-label',mode);send.title=mode;}\n }\n function clicked(){\n   const body=input.value.trim();\n   if(draft){sendMedia(body);return;}\n   if(!body){host.voice(key);setTimeout(update,180);return;}\n   const e=host.queueText(key,body);\n   if(e){error(e);return;}\n   input.value='';update();\n }\n function removeDraft(){if(draft)host.cancel(key,draft.id);update();}\n input.readOnly=false;send.disabled=false;\n on(attach,()=>active(menu,true));\n on(menu?.querySelector('.close-popup'),()=>active(menu,false));\n menu?.addEventListener('click',e=>{if(e.target===menu)active(menu,false);});\n (menu?.querySelectorAll('.popup-option')||[]).forEach((n,i)=>on(n,()=>{active(menu,false);host.pickFile(key,i===0?'image':'video');}));\n on(preview?.querySelector('.remove-btn'),removeDraft);on(video?.querySelector('.vp-close-btn'),removeDraft);\n on(video?.querySelector('.vp-send-btn'),()=>sendMedia(caption.value.trim()));\n caption?.addEventListener('keydown',e=>{if(e.key==='Enter'){e.preventDefault();sendMedia(caption.value.trim());}});\n if(player){\n   player.ontimeupdate=()=>{const t=by('vpTimer');if(t)t.textContent=time(player.currentTime);};\n   player.onloadedmetadata=()=>{const t=by('vpTimer');if(t)t.textContent=time(player.duration||0);};\n }\n on(rec?.querySelector('.rec-cancel-btn'),()=>{host.cancelVoice();setTimeout(update,180);});\n on(rec?.querySelector('.rec-send-btn'),()=>{host.voice(key);setTimeout(update,180);});\n on(send,clicked);\n input.addEventListener('input',()=>{input.style.height='auto';input.style.height=Math.min(180,Math.max(48,input.scrollHeight))+'px';update();});\n input.addEventListener('keydown',e=>{if(e.key==='Enter'&&innerWidth>768&&!e.shiftKey&&!e.isComposing){e.preventDefault();clicked();}});\n update();setInterval(update,500);\n})()\n";
    private static final String OUTBOX_CHROME="<div class=\"attach-popup-overlay\" id=\"attachPopup\">\n    <div class=\"attach-popup\">\n        <div class=\"popup-header\">\n            <span>Attach Media</span>\n            <button class=\"close-popup\"><i class=\"fas fa-times\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M5 5l14 14m0-14L5 19\"/></svg></i></button>\n        </div>\n        <div class=\"popup-options\">\n            <button class=\"popup-option\">\n                <div class=\"icon-circle image-icon\"><i class=\"fas fa-image\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M3 4h18v16H3z M4 18l5-5 3 3 4-6 4 8\"/></svg></i></div>\n                <span class=\"option-label\">Image</span>\n            </button>\n            <button class=\"popup-option\">\n                <div class=\"icon-circle video-icon\"><i class=\"fas fa-video\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M2 5h14v14H2z M16 10l6-4v12l-6-4z\"/></svg></i></div>\n                <span class=\"option-label\">Video</span>\n            </button>\n        </div>\n    </div>\n</div>\n<div class=\"video-preview-overlay\" id=\"videoPreviewOverlay\">\n    <div class=\"video-preview-header\">\n        <button class=\"vp-close-btn\"><i class=\"fas fa-times\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M5 5l14 14m0-14L5 19\"/></svg></i></button>\n        <div class=\"vp-title\">Send Video</div>\n        <button class=\"vp-send-btn\"><i class=\"fas fa-paper-plane\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M2 3l20 9-20 9 4-9z M6 12h16\"/></svg></i></button>\n    </div>\n    <div class=\"video-preview-body\">\n        <div class=\"vp-video-container\">\n            <video id=\"vpVideoPlayer\" controls playsinline></video>\n            <div class=\"vp-timer\" id=\"vpTimer\">0:00</div>\n        </div>\n    </div>\n    <div class=\"video-preview-footer\">\n        <div class=\"vp-caption-input\">\n            <i class=\"fas fa-smile\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M7 14q5 6 10 0 M8 9h1m6 0h1\"/></svg></i>\n            <input type=\"text\" id=\"vpCaption\" placeholder=\"Add a caption...\">\n        </div>\n        <div class=\"vp-actions\">\n            <button class=\"vp-action-btn\" title=\"Edit\"></button>\n            <button class=\"vp-action-btn vp-delete-btn\" title=\"Delete\"><i class=\"fas fa-trash\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M3 6h18m-3 0-1 15H7L6 6m3 0V3h6v3m-5 3v8m4-8v8\"/></svg></i></button>\n        </div>\n    </div>\n</div><div class=\"voice-recording-overlay\" id=\"voiceRecordingOverlay\">\n    <div class=\"voice-recording-card\">\n        <div class=\"rec-icon-wrap\">\n            <i class=\"fas fa-microphone\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M12 2a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3z M5 10a7 7 0 0 0 14 0 M12 17v5m-4 0h8\"/></svg></i>\n        </div>\n        <div class=\"rec-title\">Recording Voice Message</div>\n        <div class=\"rec-timer\" id=\"voiceRecTimer\">0:00</div>\n        <div class=\"rec-waveform\" id=\"voiceRecWaveform\">\n            <span class=\"rw-bar\" style=\"animation-delay: 0s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.1s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.2s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.3s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.4s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.5s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.6s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.7s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.8s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.9s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.15s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.25s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.35s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.45s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.55s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.65s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.75s;\"></span>\n            <span class=\"rw-bar\" style=\"animation-delay: 0.85s;\"></span>\n        </div>\n        <div class=\"rec-hint\">\n            <i class=\"fas fa-dot-circle\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z\"/></svg></i>\n            <span>Tap <strong>Send</strong> to stop & send, or <strong>Cancel</strong> to discard</span>\n        </div>\n        <div class=\"rec-actions\">\n            <button class=\"rec-cancel-btn\">\n                <i class=\"fas fa-trash\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M3 6h18m-3 0-1 15H7L6 6m3 0V3h6v3m-5 3v8m4-8v8\"/></svg></i> Cancel\n            </button>\n            <button class=\"rec-send-btn\">\n                <i class=\"fas fa-paper-plane\" data-static-icon><svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" width=\"1em\" height=\"1em\" style=\"vertical-align:-.12em\"><path fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" d=\"M2 3l20 9-20 9 4-9z M6 12h16\"/></svg></i> Send\n            </button>\n        </div>\n    </div>\n</div>\n";
    private static final String OFFLINE_VOICE_CSS="\n/* Isolated to voice notes; do not modify normal text, image or video bubbles. */\n.message.voice-message:not(.selected){\n  box-sizing:border-box!important;\n  width:min(84vw,322px)!important;\n  max-width:min(84vw,322px)!important;\n  min-height:68px!important;\n  padding:7px 9px 17px!important;\n  margin-top:2px!important;\n  margin-bottom:5px!important;\n  border-radius:15px!important;\n}\n.message.voice-message.sent{\n  border-bottom-right-radius:4px!important;\n}\n.message.voice-message.received{\n  border-bottom-left-radius:4px!important;\n}\n.message.voice-message .voice-message-bubble{\n  min-height:42px!important;\n  min-width:0!important;\n  max-width:100%!important;\n  padding:0!important;\n  gap:3px!important;\n}\n.message.voice-message .voice-bubble-inner{\n  display:grid!important;\n  grid-template-columns:37px 30px minmax(110px,1fr) auto!important;\n  grid-template-rows:26px 16px!important;\n  align-items:center!important;\n  width:100%!important;\n  min-width:0!important;\n  column-gap:6px!important;\n  row-gap:0!important;\n}\n.message.voice-message .v29-voice-avatar{\n  grid-column:1!important;\n  grid-row:1 / span 2!important;\n  display:block!important;\n  width:36px!important;\n  height:36px!important;\n  border-radius:50%!important;\n  object-fit:cover!important;\n  flex-shrink:0!important;\n  background:rgba(100,150,150,.16)!important;\n}\n.message.voice-message .play-pause-btn{\n  grid-column:2!important;\n  grid-row:1 / span 2!important;\n  align-self:center!important;\n  justify-self:center!important;\n  width:28px!important;\n  height:28px!important;\n  min-width:28px!important;\n  padding:0!important;\n  margin:0!important;\n  border-radius:50%!important;\n  font-size:12px!important;\n  box-shadow:none!important;\n  background:transparent!important;\n  color:var(--text-primary,#6f747b)!important;\n  transform:none!important;\n}\n.message.voice-message .play-pause-btn i{font-size:14px!important;}\n.message.voice-message .voice-waveform{\n  grid-column:3!important;\n  grid-row:1!important;\n  display:flex!important;\n  align-items:center!important;\n  flex-direction:row!important;\n  visibility:visible!important;\n  opacity:1!important;\n  height:23px!important;\n  max-height:23px!important;\n  min-height:23px!important;\n  min-width:0!important;\n  width:100%!important;\n  gap:1px!important;\n  justify-content:space-between!important;\n  touch-action:none!important;\n  cursor:pointer!important;\n  padding:0!important;\n  align-self:center!important;\n  overflow:hidden!important;\n}\n.message.voice-message .voice-waveform .wave-bar{\n  display:block!important;\n  visibility:visible!important;\n  opacity:1!important;\n  flex:1 1 0!important;\n  width:auto!important;\n  min-width:0!important;\n  max-width:none!important;\n  min-height:3px!important;\n  max-height:21px!important;\n  border-radius:2px!important;\n  background:#85979d!important;\n}\n.message.voice-message .voice-waveform .wave-bar.played{\n  background:#0aa698!important;\n}\n.message.voice-message .voice-waveform .v29-playhead{\n  display:block!important;\n  position:absolute!important;\n  width:7px!important;\n  height:7px!important;\n  border-radius:50%!important;\n  background:#0aa698!important;\n  top:50%!important;\n  left:0%!important;\n  transform:translate(-50%,-50%)!important;\n  pointer-events:none!important;\n  z-index:4!important;\n  box-shadow:0 0 0 1px rgba(255,255,255,.35)!important;\n  opacity:0!important;\n}\n.message.voice-message .voice-waveform .v29-playhead.is-active{\n  opacity:1!important;\n}\n.message.voice-message .voice-waveform .wave-progress-overlay{\n  background:rgba(10,166,152,.09)!important;\n  pointer-events:none!important;\n}\n.message.voice-message .voice-time{\n  grid-column:3!important;\n  grid-row:2!important;\n  justify-self:start!important;\n  align-self:start!important;\n  text-align:left!important;\n  min-width:0!important;\n  font-size:10px!important;\n  font-weight:400!important;\n  line-height:14px!important;\n  margin:0!important;\n}\n.message.voice-message .voice-transcript-toggle{\n  grid-column:4!important;\n  grid-row:1 / span 2!important;\n  width:20px!important;\n  margin:0!important;\n  padding:0!important;\n}\n.message.voice-message .msg-time{\n  position:absolute!important;\n  right:8px!important;\n  bottom:2px!important;\n  margin:0!important;\n  line-height:12px!important;\n  font-size:9px!important;\n  white-space:nowrap!important;\n}\n.message.voice-message .voice-message-transcript.active{\n  margin-top:5px!important;\n}\n@media(max-width:375px){\n  .message.voice-message:not(.selected){\n    width:min(89vw,304px)!important;\n    max-width:min(89vw,304px)!important;\n  }\n}\n";
    // Snapshot the site's own chat DOM and CSS. In offline mode the same markup is displayed
    // in the original Android WebView slot, with only local cached chat/navigation enabled.
    private static final String OFFLINE_TABS_CAPTURE="const tabs={};\n function safePane(raw){\n   if(!raw)return '';\n   const pane=cloneShape(raw).clone;\n   pane.querySelectorAll('.p72-call-hidden').forEach(n=>n.remove());\n   pane.querySelectorAll('input,textarea,select,[role=button]').forEach(n=>n.remove());\n   pane.querySelectorAll('a').forEach(n=>{\n     const text=document.createElement('span');text.textContent=n.textContent;n.replaceWith(text);\n   });\n   pane.classList.remove('hidden');pane.classList.add('active');\n   pane.style.removeProperty('display');pane.removeAttribute('id');\n   return pane.outerHTML.length<=120000?pane.outerHTML:'';\n }\n for(const [tab,node] of [['status','statusTabPage'],['calls','callsTabPage'],['notifications','notificationsTabPage']]){\n   const el=document.getElementById(node);\n   if(el){\n     const html=safePane(el);if(html)tabs[tab]=html;\n     const header=el.querySelector('.tab-header');\n     if(header){const h=cloneShape(header).clone.outerHTML;if(h.length<=16000)tabs[tab+'Heading']=h;}\n   }\n }\n const feedHead=document.querySelector('#feedContainer > .feed-header');\n if(feedHead){\n   const chrome=cloneShape(feedHead).clone;\n   for(const b of chrome.querySelectorAll('.feed-tab-btn'))\n      b.classList.toggle('active',b.getAttribute('data-filter')==='all'||b.textContent.trim()==='For You');\n   if(chrome.outerHTML.length<16000)tabs.feedHeading=chrome.outerHTML;\n }\n const self=document.querySelector('.side-nav-user .name');\n const name=self&&String(self.textContent||'').trim().slice(0,120);\n const defaultHeader=tab=>{const h=document.createElement('h2');h.className='p72-tab-heading';h.textContent=tab;return h;};\n if(name){\n   const page=document.createElement('section');page.className='p72-me-card';\n   const src=document.querySelector('.side-nav-user img,#desktopFeedPostCreation .post-creator img');\n   const pic=src?fileData(src,128):'';\n   if(pic&&pic.length<36000){\n     const img=document.createElement('img');img.alt='';img.src=pic;page.append(img);\n   }\n   const label=defaultHeader(name);page.append(label);\n   const note=document.createElement('p');note.textContent='Profile changes need internet.';page.append(note);\n   tabs.profile=page.outerHTML;\n }\n const viewer=viewerId(), last=window.__p72OfflineFeed;\n if(viewer&&window.navigator.onLine!==false){\n   const state=last&&last.viewer===viewer?last:(window.__p72OfflineFeed={viewer,busy:false,checked:0,html:''});\n   if(!state.busy&&Date.now()-state.checked>180000){\n     state.busy=true;state.checked=Date.now();\n     const options={credentials:'same-origin',redirect:'error',cache:'no-store',headers:{Accept:'application/json'}};\n     const ctrl=typeof AbortController==='function'?new AbortController():null;\n     if(ctrl)options.signal=ctrl.signal;\n     const alarm=ctrl?setTimeout(()=>ctrl.abort(),8000):null;\n     fetch('/api?get_feed=1&limit=12&offset=0&filter=all',options)\n       .then(r=>r.ok&&(r.headers.get('content-type')||'').includes('application/json')&&Number(r.headers.get('content-length')||0)<1800000?r.text():'')\n       .then(body=>{\n         if(!body||body.length>1800000||viewerId()!==viewer||window.__p72OfflineFeed!==state)return;\n         const data=JSON.parse(body);\n         if(!data||data.success!==true||!Array.isArray(data.posts))return;\n         const feed=document.createElement('section');feed.className='p72-feed-list';\n         for(const p of data.posts.slice(0,12)){\n           if(!p||!p.id||p.deleted)continue;\n           const row=document.createElement('article');row.className='feed-post p72-feed-card';\n           const author=document.createElement('strong');author.className='feed-username';author.textContent=String(p.user_name||'').slice(0,120);row.append(author);\n           const text=document.createElement('p');text.className='feed-post-content';text.textContent=String(p.content||'').slice(0,2200);row.append(text);\n           if(p.video||p.image||(p.images&&p.images.length)){\n             const media=document.createElement('small');media.textContent=p.video?'Video needs internet':'Photo needs internet';row.append(media);\n           }\n           feed.append(row);\n         }\n         if(!feed.children.length){const note=document.createElement('p');note.textContent='No saved posts.';feed.append(note);}\n         state.html=feed.outerHTML;\n       }).catch(()=>{}).finally(()=>{state.busy=false;if(alarm)clearTimeout(alarm);});\n   }\n   if(state.html)tabs.feed=state.html;\n }";
    private static final String ORIGINAL_CAPTURE="(function(){\n const iconMap={\"comment-dots\":[512,512,[\"M256 31.1c-141.4 0-255.1 93.12-255.1 208c0 49.62 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734c1.249 3 4.021 4.766 7.271 4.766c66.25 0 115.1-31.76 140.6-51.39c32.63 12.25 69.02 19.39 107.4 19.39c141.4 0 255.1-93.13 255.1-207.1S397.4 31.1 256 31.1zM127.1 271.1c-17.75 0-32-14.25-32-31.1s14.25-32 32-32s32 14.25 32 32S145.7 271.1 127.1 271.1zM256 271.1c-17.75 0-31.1-14.25-31.1-31.1s14.25-32 31.1-32s31.1 14.25 31.1 32S273.8 271.1 256 271.1zM383.1 271.1c-17.75 0-32-14.25-32-31.1s14.25-32 32-32s32 14.25 32 32S401.7 271.1 383.1 271.1z\"]],\"circle\":[512,512,[\"M512 256c0 141.4-114.6 256-256 256s-256-114.6-256-256s114.6-256 256-256S512 114.6 512 256z\"]],\"phone\":[512,512,[\"M511.2 387l-23.25 100.8c-3.266 14.25-15.79 24.22-30.46 24.22C205.2 512 0 306.8 0 54.5c0-14.66 9.969-27.2 24.22-30.45l100.8-23.25C139.7-2.602 154.7 5.018 160.8 18.92l46.52 108.5c5.438 12.78 1.77 27.67-8.98 36.45L144.5 207.1c33.98 69.22 90.26 125.5 159.5 159.5l44.08-53.8c8.688-10.78 23.69-14.51 36.47-8.975l108.5 46.51C506.1 357.2 514.6 372.4 511.2 387z\"]],\"bell\":[448,512,[\"M256 32V51.2C329 66.03 384 130.6 384 208V226.8C384 273.9 401.3 319.2 432.5 354.4L439.9 362.7C448.3 372.2 450.4 385.6 445.2 397.1C440 408.6 428.6 416 416 416H32C19.4 416 7.971 408.6 2.809 397.1C-2.353 385.6-.2883 372.2 8.084 362.7L15.5 354.4C46.74 319.2 64 273.9 64 226.8V208C64 130.6 118.1 66.03 192 51.2V32C192 14.33 206.3 0 224 0C241.7 0 256 14.33 256 32H256zM224 512C207 512 190.7 505.3 178.7 493.3C166.7 481.3 160 464.1 160 448H288C288 464.1 281.3 481.3 269.3 493.3C257.3 505.3 240.1 512 224 512z\"]],\"newspaper\":[512,512,[\"M480 32H128C110.3 32 96 46.33 96 64v336C96 408.8 88.84 416 80 416S64 408.8 64 400V96H32C14.33 96 0 110.3 0 128v288c0 35.35 28.65 64 64 64h384c35.35 0 64-28.65 64-64V64C512 46.33 497.7 32 480 32zM272 416h-96C167.2 416 160 408.8 160 400C160 391.2 167.2 384 176 384h96c8.836 0 16 7.162 16 16C288 408.8 280.8 416 272 416zM272 320h-96C167.2 320 160 312.8 160 304C160 295.2 167.2 288 176 288h96C280.8 288 288 295.2 288 304C288 312.8 280.8 320 272 320zM432 416h-96c-8.836 0-16-7.164-16-16c0-8.838 7.164-16 16-16h96c8.836 0 16 7.162 16 16C448 408.8 440.8 416 432 416zM432 320h-96C327.2 320 320 312.8 320 304C320 295.2 327.2 288 336 288h96C440.8 288 448 295.2 448 304C448 312.8 440.8 320 432 320zM448 208C448 216.8 440.8 224 432 224h-256C167.2 224 160 216.8 160 208v-96C160 103.2 167.2 96 176 96h256C440.8 96 448 103.2 448 112V208z\"]],\"user\":[448,512,[\"M224 256c70.7 0 128-57.31 128-128s-57.3-128-128-128C153.3 0 96 57.31 96 128S153.3 256 224 256zM274.7 304H173.3C77.61 304 0 381.6 0 477.3c0 19.14 15.52 34.67 34.66 34.67h378.7C432.5 512 448 496.5 448 477.3C448 381.6 370.4 304 274.7 304z\"]],\"sync-alt\":[512,512,[\"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z\"]],\"cog\":[512,512,[\"M499.5 332c0-5.66-3.112-11.13-8.203-14.07l-46.61-26.91C446.8 279.6 448 267.1 448 256s-1.242-23.65-3.34-35.02l46.61-26.91c5.092-2.941 8.203-8.411 8.203-14.07c0-14.1-41.98-99.04-63.86-99.04c-2.832 0-5.688 .7266-8.246 2.203l-46.72 26.98C362.9 94.98 342.4 83.1 320 75.16V21.28c0-7.523-5.162-14.28-12.53-15.82C290.8 1.977 273.7 0 256 0s-34.85 1.977-51.48 5.461C197.2 7.004 192 13.76 192 21.28v53.88C169.6 83.1 149.1 94.98 131.4 110.1L84.63 83.16C82.08 81.68 79.22 80.95 76.39 80.95c-19.72 0-63.86 81.95-63.86 99.04c0 5.66 3.112 11.13 8.203 14.07l46.61 26.91C65.24 232.4 64 244 64 256s1.242 23.65 3.34 35.02l-46.61 26.91c-5.092 2.941-8.203 8.411-8.203 14.07c0 14.1 41.98 99.04 63.86 99.04c2.832 0 5.688-.7266 8.246-2.203l46.72-26.98C149.1 417 169.6 428.9 192 436.8v53.88c0 7.523 5.162 14.28 12.53 15.82C221.2 510 238.3 512 255.1 512s34.85-1.977 51.48-5.461C314.8 504.1 320 498.2 320 490.7v-53.88c22.42-7.938 42.93-19.82 60.65-34.97l46.72 26.98c2.557 1.477 5.416 2.203 8.246 2.203C455.3 431 499.5 349.1 499.5 332zM256 336c-44.11 0-80-35.89-80-80S211.9 176 256 176s80 35.89 80 80S300.1 336 256 336z\"]],\"moon\":[512,512,[\"M32 256c0-123.8 100.3-224 223.8-224c11.36 0 29.7 1.668 40.9 3.746c9.616 1.777 11.75 14.63 3.279 19.44C245 86.5 211.2 144.6 211.2 207.8c0 109.7 99.71 193 208.3 172.3c9.561-1.805 16.28 9.324 10.11 16.95C387.9 448.6 324.8 480 255.8 480C132.1 480 32 379.6 32 256z\"]],\"sign-out-alt\":[512,512,[\"M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z\"]],\"arrow-left\":[448,512,[\"M447.1 256C447.1 273.7 433.7 288 416 288H109.3l105.4 105.4c12.5 12.5 12.5 32.75 0 45.25C208.4 444.9 200.2 448 192 448s-16.38-3.125-22.62-9.375l-160-160c-12.5-12.5-12.5-32.75 0-45.25l160-160c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L109.3 224H416C433.7 224 447.1 238.3 447.1 256z\"]],\"microphone\":[384,512,[\"M192 352c53.03 0 96-42.97 96-96v-160c0-53.03-42.97-96-96-96s-96 42.97-96 96v160C96 309 138.1 352 192 352zM344 192C330.7 192 320 202.7 320 215.1V256c0 73.33-61.97 132.4-136.3 127.7c-66.08-4.169-119.7-66.59-119.7-132.8L64 215.1C64 202.7 53.25 192 40 192S16 202.7 16 215.1v32.15c0 89.66 63.97 169.6 152 181.7V464H128c-18.19 0-32.84 15.18-31.96 33.57C96.43 505.8 103.8 512 112 512h160c8.222 0 15.57-6.216 15.96-14.43C288.8 479.2 274.2 464 256 464h-40v-33.77C301.7 418.5 368 344.9 368 256V215.1C368 202.7 357.3 192 344 192z\"]],\"info-circle\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c17.67 0 32 14.33 32 32c0 17.67-14.33 32-32 32S224 177.7 224 160C224 142.3 238.3 128 256 128zM296 384h-80C202.8 384 192 373.3 192 360s10.75-24 24-24h16v-64H224c-13.25 0-24-10.75-24-24S210.8 224 224 224h32c13.25 0 24 10.75 24 24v88h16c13.25 0 24 10.75 24 24S309.3 384 296 384z\"]],\"ban\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM64 256c0-41.4 13.3-79.68 35.68-111.1l267.4 267.4C335.7 434.7 297.4 448 256 448C150.1 448 64 361.9 64 256zM412.3 367.1L144.9 99.68C176.3 77.3 214.6 64 256 64c105.9 0 192 86.13 192 192C448 297.4 434.7 335.7 412.3 367.1z\"]],\"search\":[512,512,[\"M500.3 443.7l-119.7-119.7c27.22-40.41 40.65-90.9 33.46-144.7C401.8 87.79 326.8 13.32 235.2 1.723C99.01-15.51-15.51 99.01 1.724 235.2c11.6 91.64 86.08 166.7 177.6 178.9c53.8 7.189 104.3-6.236 144.7-33.46l119.7 119.7c15.62 15.62 40.95 15.62 56.57 0C515.9 484.7 515.9 459.3 500.3 443.7zM79.1 208c0-70.58 57.42-128 128-128s128 57.42 128 128c0 70.58-57.42 128-128 128S79.1 278.6 79.1 208z\"]],\"comment\":[512,512,[\"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z\"]],\"comments\":[640,512,[\"M416 176C416 78.8 322.9 0 208 0S0 78.8 0 176c0 39.57 15.62 75.96 41.67 105.4c-16.39 32.76-39.23 57.32-39.59 57.68c-2.1 2.205-2.67 5.475-1.441 8.354C1.9 350.3 4.602 352 7.66 352c38.35 0 70.76-11.12 95.74-24.04C134.2 343.1 169.8 352 208 352C322.9 352 416 273.2 416 176zM599.6 443.7C624.8 413.9 640 376.6 640 336C640 238.8 554 160 448 160c-.3145 0-.6191 .041-.9336 .043C447.5 165.3 448 170.6 448 176c0 98.62-79.68 181.2-186.1 202.5C282.7 455.1 357.1 512 448 512c33.69 0 65.32-8.008 92.85-21.98C565.2 502 596.1 512 632.3 512c3.059 0 5.76-1.725 7.02-4.605c1.229-2.879 .6582-6.148-1.441-8.354C637.6 498.7 615.9 475.3 599.6 443.7z\"]],\"quran\":[448,512,[\"M352 0H48C21.49 0 0 21.49 0 48v288c0 14.16 6.246 26.76 16 35.54v81.36C6.607 458.5 0 468.3 0 479.1C0 497.7 14.33 512 31.1 512h320c53.02 0 96-42.98 96-96V96C448 42.98 405 0 352 0zM324.8 170.4c3.006 .4297 4.295 4.154 2.004 6.301L306.2 196.9l4.869 28.5c.4297 2.434-1.576 4.439-3.725 4.439c-.5723 0-1.145-.1445-1.719-.4297L280 215.9l-25.63 13.46c-.5723 .2852-1.145 .4297-1.719 .4297c-2.146 0-4.152-2.006-3.723-4.439l4.869-28.5l-20.62-20.19c-2.291-2.146-1.002-5.871 2.006-6.301l28.64-4.152l12.89-25.92C277.3 138.9 278.7 138.2 280 138.2s2.721 .7168 3.295 2.148l12.89 25.92L324.8 170.4zM216 72c23.66 0 46.61 6.953 66.36 20.09c3.219 2.141 4.438 6.281 2.906 9.844c-1.547 3.547-5.453 5.562-9.172 4.594C268.8 104.8 262.2 104 256 104C207.5 104 168 143.5 168 192S207.5 280 256 280c6.234 0 12.81-.8281 20.09-2.531c3.719-.9687 7.625 1.047 9.172 4.594c1.531 3.562 .3125 7.703-2.906 9.844C262.6 305 239.7 312 216 312C149.8 312 96 258.2 96 192S149.8 72 216 72zM352 448H64v-64h288c17.67 0 32 14.33 32 32C384 433.7 369.7 448 352 448z\"]],\"home\":[576,512,[\"M575.8 255.5C575.8 273.5 560.8 287.6 543.8 287.6H511.8L512.5 447.7C512.5 450.5 512.3 453.1 512 455.8V472C512 494.1 494.1 512 472 512H456C454.9 512 453.8 511.1 452.7 511.9C451.3 511.1 449.9 512 448.5 512H392C369.9 512 352 494.1 352 472V384C352 366.3 337.7 352 320 352H256C238.3 352 224 366.3 224 384V472C224 494.1 206.1 512 184 512H128.1C126.6 512 125.1 511.9 123.6 511.8C122.4 511.9 121.2 512 120 512H104C81.91 512 64 494.1 64 472V360C64 359.1 64.03 358.1 64.09 357.2V287.6H32.05C14.02 287.6 0 273.5 0 255.5C0 246.5 3.004 238.5 10.01 231.5L266.4 8.016C273.4 1.002 281.4 0 288.4 0C295.4 0 303.4 2.004 309.5 7.014L564.8 231.5C572.8 238.5 576.9 246.5 575.8 255.5L575.8 255.5z\"]],\"ellipsis-v\":[128,512,[\"M64 360C94.93 360 120 385.1 120 416C120 446.9 94.93 472 64 472C33.07 472 8 446.9 8 416C8 385.1 33.07 360 64 360zM64 200C94.93 200 120 225.1 120 256C120 286.9 94.93 312 64 312C33.07 312 8 286.9 8 256C8 225.1 33.07 200 64 200zM64 152C33.07 152 8 126.9 8 96C8 65.07 33.07 40 64 40C94.93 40 120 65.07 120 96C120 126.9 94.93 152 64 152z\"]],\"video\":[576,512,[\"M384 112v288c0 26.51-21.49 48-48 48h-288c-26.51 0-48-21.49-48-48v-288c0-26.51 21.49-48 48-48h288C362.5 64 384 85.49 384 112zM576 127.5v256.9c0 25.5-29.17 40.39-50.39 25.79L416 334.7V177.3l109.6-75.56C546.9 87.13 576 102.1 576 127.5z\"]],\"user-circle\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c39.77 0 72 32.24 72 72S295.8 272 256 272c-39.76 0-72-32.24-72-72S216.2 128 256 128zM256 448c-52.93 0-100.9-21.53-135.7-56.29C136.5 349.9 176.5 320 224 320h64c47.54 0 87.54 29.88 103.7 71.71C356.9 426.5 308.9 448 256 448z\"]],\"sun\":[512,512,[\"M256 159.1c-53.02 0-95.1 42.98-95.1 95.1S202.1 351.1 256 351.1s95.1-42.98 95.1-95.1S309 159.1 256 159.1zM509.3 347L446.1 255.1l63.15-91.01c6.332-9.125 1.104-21.74-9.826-23.72l-109-19.7l-19.7-109c-1.975-10.93-14.59-16.16-23.72-9.824L256 65.89L164.1 2.736c-9.125-6.332-21.74-1.107-23.72 9.824L121.6 121.6L12.56 141.3C1.633 143.2-3.596 155.9 2.736 164.1L65.89 256l-63.15 91.01c-6.332 9.125-1.105 21.74 9.824 23.72l109 19.7l19.7 109c1.975 10.93 14.59 16.16 23.72 9.824L256 446.1l91.01 63.15c9.127 6.334 21.75 1.107 23.72-9.822l19.7-109l109-19.7C510.4 368.8 515.6 356.1 509.3 347zM256 383.1c-70.69 0-127.1-57.31-127.1-127.1c0-70.69 57.31-127.1 127.1-127.1s127.1 57.3 127.1 127.1C383.1 326.7 326.7 383.1 256 383.1z\"]],\"paper-plane\":[512,512,[\"M511.6 36.86l-64 415.1c-1.5 9.734-7.375 18.22-15.97 23.05c-4.844 2.719-10.27 4.097-15.68 4.097c-4.188 0-8.319-.8154-12.29-2.472l-122.6-51.1l-50.86 76.29C226.3 508.5 219.8 512 212.8 512C201.3 512 192 502.7 192 491.2v-96.18c0-7.115 2.372-14.03 6.742-19.64L416 96l-293.7 264.3L19.69 317.5C8.438 312.8 .8125 302.2 .0625 289.1s5.469-23.72 16.06-29.77l448-255.1c10.69-6.109 23.88-5.547 34 1.406S513.5 24.72 511.6 36.86z\"]],\"plus\":[448,512,[\"M432 256c0 17.69-14.33 32.01-32 32.01H256v144c0 17.69-14.33 31.99-32 31.99s-32-14.3-32-31.99v-144H48c-17.67 0-32-14.32-32-32.01s14.33-31.99 32-31.99H192v-144c0-17.69 14.33-32.01 32-32.01s32 14.32 32 32.01v144h144C417.7 224 432 238.3 432 256z\"]],\"chevron-left\":[320,512,[\"M224 480c-8.188 0-16.38-3.125-22.62-9.375l-192-192c-12.5-12.5-12.5-32.75 0-45.25l192-192c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L77.25 256l169.4 169.4c12.5 12.5 12.5 32.75 0 45.25C240.4 476.9 232.2 480 224 480z\"]],\"bars\":[448,512,[\"M0 96C0 78.33 14.33 64 32 64H416C433.7 64 448 78.33 448 96C448 113.7 433.7 128 416 128H32C14.33 128 0 113.7 0 96zM0 256C0 238.3 14.33 224 32 224H416C433.7 224 448 238.3 448 256C448 273.7 433.7 288 416 288H32C14.33 288 0 273.7 0 256zM416 448H32C14.33 448 0 433.7 0 416C0 398.3 14.33 384 32 384H416C433.7 384 448 398.3 448 416C448 433.7 433.7 448 416 448z\"]],\"arrow-rotate-right\":[512,512,[\"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z\"]],\"gear\":[512,512,[\"M499.5 332c0-5.66-3.112-11.13-8.203-14.07l-46.61-26.91C446.8 279.6 448 267.1 448 256s-1.242-23.65-3.34-35.02l46.61-26.91c5.092-2.941 8.203-8.411 8.203-14.07c0-14.1-41.98-99.04-63.86-99.04c-2.832 0-5.688 .7266-8.246 2.203l-46.72 26.98C362.9 94.98 342.4 83.1 320 75.16V21.28c0-7.523-5.162-14.28-12.53-15.82C290.8 1.977 273.7 0 256 0s-34.85 1.977-51.48 5.461C197.2 7.004 192 13.76 192 21.28v53.88C169.6 83.1 149.1 94.98 131.4 110.1L84.63 83.16C82.08 81.68 79.22 80.95 76.39 80.95c-19.72 0-63.86 81.95-63.86 99.04c0 5.66 3.112 11.13 8.203 14.07l46.61 26.91C65.24 232.4 64 244 64 256s1.242 23.65 3.34 35.02l-46.61 26.91c-5.092 2.941-8.203 8.411-8.203 14.07c0 14.1 41.98 99.04 63.86 99.04c2.832 0 5.688-.7266 8.246-2.203l46.72-26.98C149.1 417 169.6 428.9 192 436.8v53.88c0 7.523 5.162 14.28 12.53 15.82C221.2 510 238.3 512 255.1 512s34.85-1.977 51.48-5.461C314.8 504.1 320 498.2 320 490.7v-53.88c22.42-7.938 42.93-19.82 60.65-34.97l46.72 26.98c2.557 1.477 5.416 2.203 8.246 2.203C455.3 431 499.5 349.1 499.5 332zM256 336c-44.11 0-80-35.89-80-80S211.9 176 256 176s80 35.89 80 80S300.1 336 256 336z\"]],\"right-from-bracket\":[512,512,[\"M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z\"]],\"circle-info\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c17.67 0 32 14.33 32 32c0 17.67-14.33 32-32 32S224 177.7 224 160C224 142.3 238.3 128 256 128zM296 384h-80C202.8 384 192 373.3 192 360s10.75-24 24-24h16v-64H224c-13.25 0-24-10.75-24-24S210.8 224 224 224h32c13.25 0 24 10.75 24 24v88h16c13.25 0 24 10.75 24 24S309.3 384 296 384z\"]],\"ellipsis-vertical\":[128,512,[\"M64 360C94.93 360 120 385.1 120 416C120 446.9 94.93 472 64 472C33.07 472 8 446.9 8 416C8 385.1 33.07 360 64 360zM64 200C94.93 200 120 225.1 120 256C120 286.9 94.93 312 64 312C33.07 312 8 286.9 8 256C8 225.1 33.07 200 64 200zM64 152C33.07 152 8 126.9 8 96C8 65.07 33.07 40 64 40C94.93 40 120 65.07 120 96C120 126.9 94.93 152 64 152z\"]],\"house\":[576,512,[\"M575.8 255.5C575.8 273.5 560.8 287.6 543.8 287.6H511.8L512.5 447.7C512.5 450.5 512.3 453.1 512 455.8V472C512 494.1 494.1 512 472 512H456C454.9 512 453.8 511.1 452.7 511.9C451.3 511.1 449.9 512 448.5 512H392C369.9 512 352 494.1 352 472V384C352 366.3 337.7 352 320 352H256C238.3 352 224 366.3 224 384V472C224 494.1 206.1 512 184 512H128.1C126.6 512 125.1 511.9 123.6 511.8C122.4 511.9 121.2 512 120 512H104C81.91 512 64 494.1 64 472V360C64 359.1 64.03 358.1 64.09 357.2V287.6H32.05C14.02 287.6 0 273.5 0 255.5C0 246.5 3.004 238.5 10.01 231.5L266.4 8.016C273.4 1.002 281.4 0 288.4 0C295.4 0 303.4 2.004 309.5 7.014L564.8 231.5C572.8 238.5 576.9 246.5 575.8 255.5L575.8 255.5z\"]],\"message\":[512,512,[\"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z\"]],\"comment-alt\":[512,512,[\"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z\"]],\"refresh\":[512,512,[\"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z\"]],\"magnifying-glass\":[512,512,[\"M500.3 443.7l-119.7-119.7c27.22-40.41 40.65-90.9 33.46-144.7C401.8 87.79 326.8 13.32 235.2 1.723C99.01-15.51-15.51 99.01 1.724 235.2c11.6 91.64 86.08 166.7 177.6 178.9c53.8 7.189 104.3-6.236 144.7-33.46l119.7 119.7c15.62 15.62 40.95 15.62 56.57 0C515.9 484.7 515.9 459.3 500.3 443.7zM79.1 208c0-70.58 57.42-128 128-128s128 57.42 128 128c0 70.58-57.42 128-128 128S79.1 278.6 79.1 208z\"]],\"bookmark\":[384,512,[\"M384 48V512l-192-112L0 512V48C0 21.5 21.5 0 48 0h288C362.5 0 384 21.5 384 48z\"]],\"users\":[640,512,[\"M319.9 320c57.41 0 103.1-46.56 103.1-104c0-57.44-46.54-104-103.1-104c-57.41 0-103.1 46.56-103.1 104C215.9 273.4 262.5 320 319.9 320zM369.9 352H270.1C191.6 352 128 411.7 128 485.3C128 500.1 140.7 512 156.4 512h327.2C499.3 512 512 500.1 512 485.3C512 411.7 448.4 352 369.9 352zM512 160c44.18 0 80-35.82 80-80S556.2 0 512 0c-44.18 0-80 35.82-80 80S467.8 160 512 160zM183.9 216c0-5.449 .9824-10.63 1.609-15.91C174.6 194.1 162.6 192 149.9 192H88.08C39.44 192 0 233.8 0 285.3C0 295.6 7.887 304 17.62 304h199.5C196.7 280.2 183.9 249.7 183.9 216zM128 160c44.18 0 80-35.82 80-80S172.2 0 128 0C83.82 0 48 35.82 48 80S83.82 160 128 160zM551.9 192h-61.84c-12.8 0-24.88 3.037-35.86 8.24C454.8 205.5 455.8 210.6 455.8 216c0 33.71-12.78 64.21-33.16 88h199.7C632.1 304 640 295.6 640 285.3C640 233.8 600.6 192 551.9 192z\"]],\"user-friends\":[640,512,[\"M224 256c70.7 0 128-57.31 128-128S294.7 0 224 0C153.3 0 96 57.31 96 128S153.3 256 224 256zM274.7 304H173.3c-95.73 0-173.3 77.6-173.3 173.3C0 496.5 15.52 512 34.66 512H413.3C432.5 512 448 496.5 448 477.3C448 381.6 370.4 304 274.7 304zM479.1 320h-73.85C451.2 357.7 480 414.1 480 477.3C480 490.1 476.2 501.9 470 512h138C625.7 512 640 497.6 640 479.1C640 391.6 568.4 320 479.1 320zM432 256C493.9 256 544 205.9 544 144S493.9 32 432 32c-25.11 0-48.04 8.555-66.72 22.51C376.8 76.63 384 101.4 384 128c0 35.52-11.93 68.14-31.59 94.71C372.7 243.2 400.8 256 432 256z\"]],\"robot\":[640,512,[\"M9.375 233.4C3.375 239.4 0 247.5 0 256v128c0 8.5 3.375 16.62 9.375 22.62S23.5 416 32 416h32V224H32C23.5 224 15.38 227.4 9.375 233.4zM464 96H352V32c0-17.62-14.38-32-32-32S288 14.38 288 32v64H176C131.8 96 96 131.8 96 176V448c0 35.38 28.62 64 64 64h320c35.38 0 64-28.62 64-64V176C544 131.8 508.3 96 464 96zM256 416H192v-32h64V416zM224 296C201.9 296 184 278.1 184 256S201.9 216 224 216S264 233.9 264 256S246.1 296 224 296zM352 416H288v-32h64V416zM448 416h-64v-32h64V416zM416 296c-22.12 0-40-17.88-40-40S393.9 216 416 216S456 233.9 456 256S438.1 296 416 296zM630.6 233.4C624.6 227.4 616.5 224 608 224h-32v192h32c8.5 0 16.62-3.375 22.62-9.375S640 392.5 640 384V256C640 247.5 636.6 239.4 630.6 233.4z\"]],\"feather\":[512,512,[\"M483.4 244.2L351.9 287.1h97.74c-9.874 10.62 3.75-3.125-46.24 46.87l-147.6 49.12h98.24c-74.99 73.12-194.6 70.62-246.8 54.1l-66.14 65.99c-9.374 9.374-24.6 9.374-33.98 0s-9.374-24.6 0-33.98l259.5-259.2c6.249-6.25 6.249-16.37 0-22.62c-6.249-6.249-16.37-6.249-22.62 0l-178.4 178.2C58.78 306.1 68.61 216.7 129.1 156.3l85.74-85.68c90.62-90.62 189.8-88.27 252.3-25.78C517.8 95.34 528.9 169.7 483.4 244.2z\"]],\"feather-alt\":[512,512,[\"M467.1 241.1L351.1 288h94.34c-7.711 14.85-16.29 29.28-25.87 43.01l-132.5 52.99h85.65c-59.34 52.71-144.1 80.34-264.5 52.82l-68.13 68.13c-9.38 9.38-24.56 9.374-33.94 0c-9.375-9.375-9.375-24.56 0-33.94l253.4-253.4c4.846-6.275 4.643-15.19-1.113-20.95c-6.25-6.25-16.38-6.25-22.62 0l-168.6 168.6C24.56 58 366.9 8.118 478.9 .0846c18.87-1.354 34.41 14.19 33.05 33.05C508.7 78.53 498.5 161.8 467.1 241.1z\"]],\"layer-group\":[512,512,[\"M499.6 236.3L441.5 210l-161.6 73.25C272.3 286.6 264.3 288.4 256 288.4S239.8 286.6 232.1 283.3L70.5 210L12.38 236.3c-16.5 7.5-16.5 32.5 0 40l233 105.6c6.75 3.125 14.5 3.125 21.25 0l233-105.6C516.1 268.8 516.1 243.8 499.6 236.3zM12.38 148l233 105.8c6.75 3 14.5 3 21.25 0L499.6 148c16.5-7.5 16.5-32.5 0-40l-233-105.8c-6.75-3-14.5-3-21.25 0L12.38 108C-4.125 115.5-4.125 140.5 12.38 148zM499.6 364.1l-57.88-26.25l-161.9 73.38C272.3 414.6 264.3 416.4 256 416.4s-16.25-1.75-23.88-5.125l-161.9-73.38l-57.88 26.25c-16.5 7.5-16.5 32.5 0 40l233 105.6c6.75 3 14.5 3 21.25 0l233-105.6C516.1 396.6 516.1 371.6 499.6 364.1z\"]],\"circle-dot\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM352 256c0 52.95-43.05 96-96 96S160 308.1 160 256s43.05-96 96-96S352 203.1 352 256z\"]],\"phone-alt\":[512,512,[\"M18.92 351.2l108.5-46.52c12.78-5.531 27.77-1.801 36.45 8.98l44.09 53.82c69.25-34 125.5-90.31 159.5-159.5l-53.81-44.04c-10.75-8.781-14.41-23.69-8.974-36.47l46.51-108.5c6.094-13.91 21.1-21.52 35.79-18.11l100.8 23.25c14.25 3.25 24.22 15.8 24.22 30.46c0 252.3-205.2 457.5-457.5 457.5c-14.67 0-27.18-9.968-30.45-24.22l-23.25-100.8C-2.571 372.4 5.018 357.2 18.92 351.2z\"]],\"bell-slash\":[640,512,[\"M186 120.5C209 85.38 245.4 59.84 288 51.2V32C288 14.33 302.3 .0003 320 .0003C337.7 .0003 352 14.33 352 32V51.2C425 66.03 480 130.6 480 208V226.8C480 273.9 497.3 319.2 528.5 354.4L535.9 362.7C544.3 372.2 546.4 385.6 541.2 397.1C540.1 397.5 540.8 397.1 540.6 398.4L630.8 469.1C641.2 477.3 643.1 492.4 634.9 502.8C626.7 513.2 611.6 515.1 601.2 506.9L9.196 42.89C-1.236 34.71-3.065 19.63 5.112 9.196C13.29-1.236 28.37-3.065 38.81 5.112L186 120.5zM160 226.8V222.1L406.2 416H128C115.4 416 103.1 408.6 98.81 397.1C93.65 385.6 95.71 372.2 104.1 362.7L111.5 354.4C142.7 319.2 160 273.9 160 226.8V226.8zM320 512C303 512 286.7 505.3 274.7 493.3C262.7 481.3 256 464.1 256 448H384C384 464.1 377.3 481.3 365.3 493.3C353.3 505.3 336.1 512 320 512z\"]],\"triangle-exclamation\":[512,512,[\"M506.3 417l-213.3-364c-16.33-28-57.54-28-73.98 0l-213.2 364C-10.59 444.9 9.849 480 42.74 480h426.6C502.1 480 522.6 445 506.3 417zM232 168c0-13.25 10.75-24 24-24S280 154.8 280 168v128c0 13.25-10.75 24-23.1 24S232 309.3 232 296V168zM256 416c-17.36 0-31.44-14.08-31.44-31.44c0-17.36 14.07-31.44 31.44-31.44s31.44 14.08 31.44 31.44C287.4 401.9 273.4 416 256 416z\"]],\"check\":[512,512,[\"M480 128c0 8.188-3.125 16.38-9.375 22.62l-256 256C208.4 412.9 200.2 416 192 416s-16.38-3.125-22.62-9.375l-128-128C35.13 272.4 32 264.2 32 256c0-18.28 14.95-32 32-32c8.188 0 16.38 3.125 22.62 9.375L192 338.8l233.4-233.4C431.6 99.13 439.8 96 448 96C465.1 96 480 109.7 480 128z\"]],\"paperclip\":[512,512,[\"M184.1 512C98.27 512 28 441.8 28 354.1c0-41.93 16.33-81.36 45.98-111l210.8-210.9C306.9 11.03 337.1 0 367.3 0C442.4 0 484 60.87 484 115.6c0 31.18-12.13 60.48-34.18 82.52l-193.6 193.7c-14.43 14.44-34.23 21.66-54.03 21.66c-60.72 0-76.37-54.18-76.37-75.69c0-19.57 7.448-39.13 22.34-54.03l142.4-142.4c5.479-5.481 12.66-8.222 19.83-8.222c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-142.4 142.4c-3.953 3.954-5.93 9.152-5.93 14.35c0 11.71 9.559 20.29 20.29 20.29c5.197 0 10.39-1.981 14.36-5.943l193.6-193.7c11.44-11.45 17.74-26.67 17.74-42.84c0-28.36-21.55-60.03-60.56-60.03c-15.7 0-31.41 5.727-42.86 17.17L113.6 283.6c-19.05 19.06-29.54 44.39-29.54 71.34c0 47.27 35.91 99.93 100.9 99.93c26.13 0 52.28-9.52 71.34-28.57l159.5-159.6c5.479-5.481 12.66-8.221 19.83-8.221c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-159.5 159.6C266.3 495.7 226.9 512 184.1 512z\"]],\"play\":[512,512,[\"M176 480C148.6 480 128 457.6 128 432v-352c0-25.38 20.4-47.98 48.01-47.98c8.686 0 17.35 2.352 25.02 7.031l288 176C503.3 223.8 512 239.3 512 256s-8.703 32.23-22.97 40.95l-288 176C193.4 477.6 184.7 480 176 480z\"]],\"pause\":[320,512,[\"M272 63.1l-32 0c-26.51 0-48 21.49-48 47.1v288c0 26.51 21.49 48 48 48L272 448c26.51 0 48-21.49 48-48v-288C320 85.49 298.5 63.1 272 63.1zM80 63.1l-32 0c-26.51 0-48 21.49-48 48v288C0 426.5 21.49 448 48 448l32 0c26.51 0 48-21.49 48-48v-288C128 85.49 106.5 63.1 80 63.1z\"]],\"image\":[512,512,[\"M447.1 32h-384C28.64 32-.0091 60.65-.0091 96v320c0 35.35 28.65 64 63.1 64h384c35.35 0 64-28.65 64-64V96C511.1 60.65 483.3 32 447.1 32zM111.1 96c26.51 0 48 21.49 48 48S138.5 192 111.1 192s-48-21.49-48-48S85.48 96 111.1 96zM446.1 407.6C443.3 412.8 437.9 416 432 416H82.01c-6.021 0-11.53-3.379-14.26-8.75c-2.73-5.367-2.215-11.81 1.334-16.68l70-96C142.1 290.4 146.9 288 152 288s9.916 2.441 12.93 6.574l32.46 44.51l93.3-139.1C293.7 194.7 298.7 192 304 192s10.35 2.672 13.31 7.125l128 192C448.6 396 448.9 402.3 446.1 407.6z\"]],\"reply\":[512,512,[\"M8.31 189.9l176-151.1c15.41-13.3 39.69-2.509 39.69 18.16v80.05C384.6 137.9 512 170.1 512 322.3c0 61.44-39.59 122.3-83.34 154.1c-13.66 9.938-33.09-2.531-28.06-18.62c45.34-145-21.5-183.5-176.6-185.8v87.92c0 20.7-24.31 31.45-39.69 18.16l-176-151.1C-2.753 216.6-2.784 199.4 8.31 189.9z\"]],\"times\":[320,512,[\"M310.6 361.4c12.5 12.5 12.5 32.75 0 45.25C304.4 412.9 296.2 416 288 416s-16.38-3.125-22.62-9.375L160 301.3L54.63 406.6C48.38 412.9 40.19 416 32 416S15.63 412.9 9.375 406.6c-12.5-12.5-12.5-32.75 0-45.25l105.4-105.4L9.375 150.6c-12.5-12.5-12.5-32.75 0-45.25s32.75-12.5 45.25 0L160 210.8l105.4-105.4c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25l-105.4 105.4L310.6 361.4z\"]],\"circle-check\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM371.8 211.8l-128 128C238.3 345.3 231.2 348 224 348s-14.34-2.719-19.81-8.188l-64-64c-10.91-10.94-10.91-28.69 0-39.63c10.94-10.94 28.69-10.94 39.63 0L224 280.4l108.2-108.2c10.94-10.94 28.69-10.94 39.63 0C382.7 183.1 382.7 200.9 371.8 211.8z\"]],\"check-circle\":[512,512,[\"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM371.8 211.8l-128 128C238.3 345.3 231.2 348 224 348s-14.34-2.719-19.81-8.188l-64-64c-10.91-10.94-10.91-28.69 0-39.63c10.94-10.94 28.69-10.94 39.63 0L224 280.4l108.2-108.2c10.94-10.94 28.69-10.94 39.63 0C382.7 183.1 382.7 200.9 371.8 211.8z\"]],\"check-double\":[512,512,[\"M169.4 246.6C175.6 252.9 183.8 256 192 256s16.38-3.125 22.62-9.375l160-160C380.9 80.38 384 72.19 384 64c0-18.28-14.95-32-32-32c-8.188 0-16.38 3.125-22.62 9.375L192 178.8L134.6 121.4C128.4 115.1 120.2 112 112 112c-17.05 0-32 13.73-32 32c0 8.188 3.125 16.38 9.375 22.62L169.4 246.6zM480 192c0-18.28-14.95-32-32-32c-8.188 0-16.38 3.125-22.62 9.375L192 402.8L86.63 297.4C80.38 291.1 72.19 288 64 288c-17.05 0-32 13.73-32 32c0 8.188 3.125 16.38 9.375 22.62l128 128C175.6 476.9 183.8 480 192 480s16.38-3.125 22.62-9.375l256-256C476.9 208.4 480 200.2 480 192z\"]],\"microphone-slash\":[640,512,[\"M383.1 464l-39.1-.0001v-33.77c20.6-2.824 39.98-9.402 57.69-18.72l-43.26-33.91c-14.66 4.65-30.28 7.179-46.68 6.144C245.7 379.6 191.1 317.1 191.1 250.9V247.2L143.1 209.5l.0001 38.61c0 89.65 63.97 169.6 151.1 181.7v34.15l-40 .0001c-17.67 0-31.1 14.33-31.1 31.1C223.1 504.8 231.2 512 239.1 512h159.1c8.838 0 15.1-7.164 15.1-15.1C415.1 478.3 401.7 464 383.1 464zM630.8 469.1l-159.3-124.9c15.37-25.94 24.53-55.91 24.53-88.21V216c0-13.25-10.75-24-23.1-24c-13.25 0-24 10.75-24 24l-.0001 39.1c0 21.12-5.559 40.77-14.77 58.24l-25.72-20.16c5.234-11.68 8.493-24.42 8.493-38.08l-.001-155.1c0-52.57-40.52-98.41-93.07-99.97c-54.37-1.617-98.93 41.95-98.93 95.95l0 54.25L38.81 5.111C34.41 1.673 29.19 0 24.03 0C16.91 0 9.839 3.158 5.12 9.189c-8.187 10.44-6.37 25.53 4.068 33.7l591.1 463.1c10.5 8.203 25.57 6.328 33.69-4.078C643.1 492.4 641.2 477.3 630.8 469.1z\"]]};\n if(!document.body||document.readyState==='loading'||!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin))return null;\n const list=document.querySelector('#chatListPanel'), rows=document.querySelector('#chatList'), thread=document.querySelector('#chatWindow');\n if(!list||!rows||!thread||document.body.classList.contains('feed-mode')||/cloudflare|just a moment|timed out|web page not available/i.test(document.title))return null;\n const login=document.querySelector('#loginForm');\n if(login&&login.getClientRects().length)return null;\n const u=new URL(location.href), liveId=u.searchParams.get('chat') || '';\n const safeId=s=>/^[A-Za-z0-9_-]{1,100}$/.test(s||'') ? s : '';\n const id=safeId(liveId);\n const svgNS='http://www.w3.org/2000/svg';\n const avatarRegions=[], avatarAssets=[], seenAvatar=new Set(), seenAsset=new Set();\n const originalAvatars=[], seenOriginal=new Set();\n function rememberOriginalAvatar(n,node,raw){\n   try{\n     if(!node.complete||node.naturalWidth<=0||!raw)return;\n     const u=new URL(raw,location.origin),key=avatarKey(u.href);\n     if(u.protocol!=='https:'||u.username||u.password||u.hash||u.href.length>1500)return;\n     n.setAttribute('data-p72-original-avatar',key);\n     if(!seenOriginal.has(key)&&originalAvatars.length<42){seenOriginal.add(key);originalAvatars.push({k:key,u:u.href});}\n   }catch(_){}\n }\n function avatarKey(value){\n   let h=2166136261,g=2654435761;\n   for(let i=0;i<value.length;i++){\n     const x=value.charCodeAt(i);\n     h=Math.imul(h^x,16777619);g=Math.imul(g+x,2246822519);\n   }\n   return (h>>>0).toString(16).padStart(8,'0')+(g>>>0).toString(16).padStart(8,'0');\n }\n function snapshotAvatar(n,node){\n   const voice=node.matches('.v29-voice-avatar,.voice-avatar,.voice-sender-avatar,.call-recording-avatar')||\n       (node.closest('.message.voice-message,.call-recording')&&/^voice sender profile$/i.test(node.getAttribute('alt')||''));\n   const contact=node.matches('#chatHeaderAvatar,.status-avatar,.profile-avatar,.my-avatar,.ai-avatar')||\n       !!(node.closest('.avatar,.status-avatar-wrapper,.side-nav-user,.my-avatar,.post-creator')&&node.closest('#chatListPanel,#chatWindowHeader,#statusTabPage,#notificationsTabPage,#desktopFeedPostCreation'))||\n       !!node.closest('#statusTabPage .status-list-item')||!!node.closest('.side-nav-user,.post-creator');\n   if(!voice&&!contact)return false;\n   const rect=node.getBoundingClientRect();\n   let w=Math.round(rect.width),h=Math.round(rect.height),s;\n   try{s=getComputedStyle(node);}catch(_){}\n   if(w<16)w=parseInt(s&&s.width)||40;\n   if(h<16)h=parseInt(s&&s.height)||w;\n   w=Math.min(512,Math.max(12,w));h=Math.min(512,Math.max(12,h));\n   // Keep the original row width even if the headshot has not loaded or cannot be read cross-origin.\n   n.style.width=w+'px';n.style.height=h+'px';n.style.minWidth=w+'px';n.style.minHeight=h+'px';\n   n.style.display='block';\n   const src=node.currentSrc||node.getAttribute('src')||'';\n   const key=avatarKey(src||String(node.getAttribute('alt')||'')+'-avatar');\n   rememberOriginalAvatar(n,node,src);\n   const data=fileData(node,128);\n   if(data&&data.length<36000){n.setAttribute('src',data);return true;}\n   n.setAttribute('data-offline-avatar',key);\n   try{\n     const uri=new URL(src,location.origin);\n     if(uri.protocol==='https:'&&uri.href.length<1500&&!seenAsset.has(key)&&avatarAssets.length<34){\n       seenAsset.add(key);avatarAssets.push({k:key,u:uri.href});\n     }\n   }catch(_){}\n   if(node.complete&&node.naturalWidth&&rect.width>=16&&rect.height>=16&&rect.left>=0&&rect.top>=0&&\n      rect.right<=window.innerWidth&&rect.bottom<=window.innerHeight&&avatarRegions.length<20&&!seenAvatar.has(key)){\n     seenAvatar.add(key);avatarRegions.push({k:key,x:rect.left,y:rect.top,w:rect.width,h:rect.height});\n   }\n   return true;\n }\n const base='https://offline.72virgin.invalid/';\n const dark=document.documentElement.classList.contains('dark-mode')||document.body.classList.contains('dark-mode');\n const skip='[data-p72-outbox-id],script,iframe,frame,object,embed,applet,link,meta,base,noscript,template,style,form,dialog,svg foreignObject,svg use,svg animate,svg animateMotion,svg animateTransform,svg set,[contenteditable=true],.tab-pages-container,#tabPagesContainer,#searchResults,.search-results,.modal,.settings-subpage';\n function fileData(img,size){\n   try{\n     if(!img.complete||!img.naturalWidth||!img.naturalHeight)return '';\n     const canvas=document.createElement('canvas');\n     const scale=Math.min(1,size/Math.max(img.naturalWidth,img.naturalHeight));\n     canvas.width=Math.max(1,Math.round(img.naturalWidth*scale));canvas.height=Math.max(1,Math.round(img.naturalHeight*scale));\n     canvas.getContext('2d').drawImage(img,0,0,canvas.width,canvas.height);\n     return canvas.toDataURL('image/jpeg',0.82);\n   }catch(_){return '';}\n }\n const mediaMemo=window.__p72OfflineSmallMedia||(window.__p72OfflineSmallMedia=new WeakMap());\n function smallCached(node,width,height,source,bound){\n   if(!width||!height||!source)return '';\n   const key=source+':'+bound;\n   const old=mediaMemo.get(node);\n   if(old&&old.key===key)return old.value;\n   try{\n     const scale=Math.min(1,bound/Math.max(width,height));\n     const canvas=document.createElement('canvas');\n     canvas.width=Math.max(1,Math.round(width*scale));canvas.height=Math.max(1,Math.round(height*scale));\n     canvas.getContext('2d').drawImage(node,0,0,canvas.width,canvas.height);\n     const value=canvas.toDataURL('image/jpeg',.72);\n     if(value&&value.length<21000){mediaMemo.set(node,{key,value});return value;}\n   }catch(_){}\n   return '';\n }\n function deliveryVideoFrame(node,n,canCapture){\n   const wrapper=n.parentElement;\n   if(!wrapper||!wrapper.classList.contains('video-wrapper')||!node.closest('.message .video-wrapper'))return false;\n   let w=node.videoWidth,h=node.videoHeight;\n   const sourceWrapper=node.closest('.video-wrapper');\n   if(!w||!h){\n     const aspect=(sourceWrapper.style.aspectRatio||'').match(/^([1-9][0-9]*)\\s*\\/\\s*([1-9][0-9]*)$/);\n     if(aspect){w=Number(aspect[1]);h=Number(aspect[2]);}\n   }\n   const originalMsg=node.closest('.message[data-msg-id]');\n   const owned=!!originalMsg?.classList.contains('sent');\n   if((!w||!h)&&owned){w=16;h=9;}\n   if(!w||!h||w>32768||h>32768)return false;\n   wrapper.dataset.p72Ready='1';\n   if(owned)wrapper.setAttribute('data-p72-owned-video','');\n   const watchedId=originalMsg&&safeId(originalMsg.getAttribute('data-msg-id'));\n   if(watchedId)wrapper.setAttribute('data-p72-watched',watchedId);\n   wrapper.style.width=Math.min(w,320,400*w/h)+'px';\n   wrapper.style.aspectRatio=w+' / '+h;\n   wrapper.style.minHeight='0';\n   wrapper.style.backgroundColor='#1a1a2e';\n   let thumb=canCapture&&node.readyState>=2?smallCached(node,w,h,node.currentSrc||node.src,210):'';\n   const poster=node.getAttribute('poster')||'';\n   if(canCapture&&owned&&poster.length<=110000&&/^data:image\\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(poster))thumb=poster;\n   if(thumb){\n     const frame=document.createElement('img');frame.src=thumb;frame.alt='Video';frame.loading='lazy';frame.decoding='async';\n     frame.style.cssText='width:100%;height:100%;max-width:none;max-height:none;min-height:0;object-fit:contain;border-radius:12px;margin:0;display:block';\n     n.replaceWith(frame);\n     return true;\n   }\n   const place=document.createElement('span');place.textContent='Video';place.style.cssText='color:var(--text-secondary,#888);align-self:center;text-align:center;';\n   n.replaceWith(place);\n   return false;\n }\n function cloneShape(original){\n   const clone=original.cloneNode(true);\n   const src=[original,...original.querySelectorAll('*')], dst=[clone,...clone.querySelectorAll('*')];\n   const mapping=new WeakMap();\n   let imgBudget=0;\n   for(let i=0;i<dst.length;i++){\n     const n=dst[i], node=src[i]; if(!node)continue;\n     mapping.set(n,node);\n     if(n!==clone&&(n.matches(skip)||n.closest(skip))){n.remove();continue;}\n     for(const attr of Array.from(n.attributes)){\n       if(!/^(class|id|style|role|aria-[a-z-]+|title|alt|width|height|type|placeholder|dir|lang|hidden|tabindex|viewbox|fill|fill-rule|d|stroke|stroke-width|stroke-linecap|stroke-linejoin|opacity|cx|cy|x|y|x1|x2|y1|y2|r|rx|ry|points|transform|data-tab|data-id|data-msg-id|data-p72-ai-shortcut)$/i.test(attr.name))n.removeAttribute(attr.name);\n     }\n     if(node.matches('.message-reactions[data-reactions]')){\n       const viewer=typeof currentUserId==='undefined'?'':String(currentUserId);\n       if(viewer)try{\n         const items=JSON.parse(node.getAttribute('data-reactions'));\n         const mine=Array.isArray(items)&&items.find(r=>r&&String(r.user_id)===viewer&&typeof r.reaction==='string'&&r.reaction.length<=16);\n         if(mine)n.setAttribute('data-p72-own-reaction',mine.reaction);\n       }catch(_){}\n     }\n     if(n.matches('input,textarea')){\n       n.removeAttribute('value'); n.textContent='';\n       n.setAttribute('readonly','');n.setAttribute('autocomplete','off');\n       if(n.matches('input[type=password],input[type=hidden],input[type=file]')){n.remove();continue;}\n     }\n     if(n.matches('.voice-message-bubble')){\n       const id=safeId(node.closest('.message[data-msg-id]')?.getAttribute('data-msg-id')||'');\n       const known=(typeof _voiceMessages!=='undefined'&&_voiceMessages[id])||null;\n       const raw=node.getAttribute('data-voice-url')||known?.audioUrl||node.querySelector('audio')?.getAttribute('src')||'';\n       if(/^[1-9][0-9]{0,19}$/.test(id)&&!!raw&&(()=>{try{const u=new URL(raw,location.origin+'/');return u.origin===location.origin&&/^[/]uploads[/]voice_[A-Za-z0-9_-]{1,120}[.](?:webm|ogg|m4a|mp3|wav)$/i.test(u.pathname)&&!u.search&&!u.hash;}catch(_){return false;}})())\n         n.setAttribute('data-p72-offline-voice',id);\n     }\n     if(n.matches('.video-wrapper')&&__p72Freeze){\n       const movie=node.querySelector('video');\n       if(movie&&!movie.paused&&!movie.ended&&movie.currentTime>=0){\n         n.setAttribute('data-p72-offline-video-position',String(Math.round(movie.currentTime*1000)));\n         n.setAttribute('data-p72-offline-video-expiry',String(Date.now()+4500));\n       }\n     }\n     if(n.matches('video')){\n       if(deliveryVideoFrame(node,n,imgBudget<16)){imgBudget++;continue;}\n       n.remove();continue;\n     }\n     if(n.matches('audio,source,track')){n.remove();continue;}\n     if(n.matches('img')&&snapshotAvatar(n,node)) continue;\n     if(n.matches('img')){\n       const photoRow=node.closest('.message.sent[data-msg-id],.message.received[data-msg-id]');\n       if(photoRow&&(node.matches('.image-attachment')||node.parentElement===photoRow)){\n         const id=safeId(photoRow.getAttribute('data-msg-id'));if(id)n.setAttribute('data-p72-saved-photo',id);\n       }\n     }\n     if(n.matches('img')&&imgBudget<34){\n       const media=node.matches('.image-attachment')||node.parentElement?.matches('.message');\n       const w=node.naturalWidth,h=node.naturalHeight;\n       const uri=media?smallCached(node,w,h,node.currentSrc||node.src,256):\n         fileData(node,node.closest('.avatar,.status-avatar-wrapper')?96:256);\n       if(uri&&uri.length<36000){\n         n.setAttribute('src',uri);imgBudget++;\n         if(media&&w>0&&h>0){\n           const row=node.closest('.message[data-msg-id]'),id=row&&safeId(row.getAttribute('data-msg-id'));\n           if(id)n.setAttribute('data-p72-saved-photo',id);\n           n.setAttribute('width',String(w));n.setAttribute('height',String(h));\n           n.setAttribute('loading','lazy');n.setAttribute('decoding','async');\n           n.style.setProperty('width',Math.min(w,400*w/h)+'px');\n           n.style.setProperty('height','auto');\n           n.style.setProperty('aspect-ratio',w+' / '+h);\n         }\n       }\n     }\n     if(n.matches('i')){\n       const name=Array.from(n.classList).find(s=>s.startsWith('fa-')&&iconMap[s.slice(3)]);\n       const shape=name&&iconMap[name.slice(3)];\n       if(shape){\n         const svg=document.createElementNS(svgNS,'svg');\n         svg.setAttribute('viewBox','0 0 '+shape[0]+' '+shape[1]);\n         svg.setAttribute('aria-hidden','true');\n         svg.setAttribute('focusable','false');\n         svg.setAttribute('style','width:1em;height:1em;display:inline-block;vertical-align:-.125em;flex-shrink:0');\n         for(const d of shape[2]){\n           const p=document.createElementNS(svgNS,'path');p.setAttribute('fill','currentColor');p.setAttribute('d',d);svg.append(p);\n         }\n         n.setAttribute('data-static-icon','');\n         n.textContent='';n.append(svg);\n       }\n     }\n   }\n   function link(n,path){\n     if(!n)return;\n     if(n.matches('a')){n.setAttribute('href',base+path);return;}\n     const a=document.createElement('a');\n     for(const attr of Array.from(n.attributes)) a.setAttribute(attr.name,attr.value);\n     a.setAttribute('href',base+path);\n     a.setAttribute('role','button');\n     a.style.textDecoration='none';\n     const live=mapping.get(n);\n     if(live){\n       const s=getComputedStyle(live);\n       for(const p of ['color','background-color','border','border-radius','padding','display','align-items','justify-content','gap','flex-direction','font-size','font-weight','min-width','max-width','margin']){\n         const value=s.getPropertyValue(p); if(value)a.style.setProperty(p,value);\n       }\n       if(n.closest('.header-actions')||n.matches('.back-btn')){\n         for(const p of ['width','height','box-sizing']){\n           const value=s.getPropertyValue(p); if(value)a.style.setProperty(p,value);\n         }\n       }\n     }\n     while(n.firstChild)a.append(n.firstChild);\n     n.replaceWith(a);\n   }\n   return {clone,link};\n }\n function css(){\n   let result='';\n   for(const sheet of Array.from(document.styleSheets)){\n     if(sheet.href && !sheet.href.startsWith(location.origin+'/'))continue;\n     try{\n       const text=Array.from(sheet.cssRules||[]).map(r=>r.cssText).join('\\n');\n       if(text.length>390000&& !/\\.chat-(list|window)|#messagesContainer/.test(text))continue;\n       if(text.length+result.length<650000)result+=text+'\\n';\n     }catch(_){}\n   }\n   if(!/\\.chat-(list|window)|#messagesContainer/.test(result))return '';\n   return result.replace(/<\\/style/ig,'<\\\\/style');\n }\n const chrome=css();\n if(!chrome)return null;\n const inboxObj=cloneShape(list), inbox=inboxObj.clone;\n inbox.classList.remove('hidden'); inbox.style.display='flex';\n for(const row of inbox.querySelectorAll('#chatList .chat-item[data-id]')){\n   row.classList.remove('active');\n   const chat=safeId(row.getAttribute('data-id'));\n   if(chat)inboxObj.link(row,'thread/'+chat);\n }\n const sourceNav=document.getElementById('bottomNav');\n if(sourceNav&&!inbox.querySelector('#bottomNav'))inbox.append(cloneShape(sourceNav).clone);\n for(const n of inbox.querySelectorAll('#bottomNav [data-tab]')){\n   const key=n.getAttribute('data-tab');\n   n.classList.toggle('active',key==='chats');\n   inboxObj.link(n,key==='chats'?'inbox':/^(status|calls|notifications|feed|profile)$/.test(key)?'tab/'+key:'unavailable');\n }\n for(const n of inbox.querySelectorAll('.chat-list-header button,.archive-btn')){\n   const name=n.getAttribute('title')||'';\n   inboxObj.link(n,n.matches('#darkModeToggle,.dark-mode-btn')?'theme':\n     n.matches('.settings-btn')||/^settings$/i.test(name.trim())?'settings':/refresh|reload/i.test(name)?'refresh':'unavailable');\n }\n const inboxHtml=inbox.outerHTML;\n let threadHtml='';\n const messages=thread.querySelector('#messagesContainer');\n const headerKey=thread.querySelector('#chatWindowHeader')?.getAttribute('data-p72-header-chat')||'';\n const shownKey=messages?.dataset.p72Chat||String(window._phpRenderedChatId||'');\n if(id&&(!shownKey||shownKey===id)&&(!headerKey||headerKey===id)&&\n    thread.classList.contains('active')&&messages&&messages.querySelector('.message,[data-msg-id]')){\n    const copy=cloneShape(thread), pane=copy.clone;\n    for(const b of pane.querySelectorAll('.back-btn'))copy.link(b,'inbox');\n    for(const b of pane.querySelectorAll('#normalHeaderActions button'))copy.link(b,'unavailable');\n    threadHtml=pane.outerHTML;\n }\n if(inboxHtml.length>360000||threadHtml.length>520000)return null;\n\n function viewerId(){\n   return typeof currentUserId!=='undefined' ? safeId(String(currentUserId||'')) : '';\n }\n function wasCleared(k){\n   try{return typeof isChatCleared==='function'&&isChatCleared(k);}catch(_){return false;}\n }\n function makePrefetchedThread(k,sourceRow,data,viewer){\n   if(!data||data.success!==true||!data.chat||!Array.isArray(data.messages)||wasCleared(k))return '';\n   const info=data.chat;\n   if(info.id!=null&&String(info.id)!==k)return '';\n   if(info.is_group&&(!Array.isArray(info.members)||!info.members.some(m=>String((m&&typeof m==='object')?(m.user_id??m.id):m)===viewer)))return '';\n   const template=thread.cloneNode(true);\n   const header=template.querySelector('#chatWindowHeader'), stack=template.querySelector('#messagesContainer');\n   if(!header||!stack)return '';\n   const title=header.querySelector('#chatHeaderName'), profile=header.querySelector('#chatHeaderAvatar');\n   const status=header.querySelector('#chatHeaderStatus');\n   const sourceName=sourceRow.querySelector('.chat-info .name');\n   const name=String(info.name||sourceName?.firstChild?.textContent||'Chat').trim().slice(0,100);\n   const identityInput=template.querySelector('#userInput');\n   if(identityInput)identityInput.setAttribute('placeholder','Type a message...');\n   if(title){\n     title.textContent='';\n     const nameNode=document.createElement('span');\n     nameNode.className='chat-name-text';nameNode.textContent=name;title.append(nameNode);\n     const badge=sourceName?.querySelector('.verified-badge-small,.verified-badge-large,[title=\"Premium member\"]');\n     if(badge)title.append(badge.cloneNode(true));\n   }\n   if(profile){\n     profile.removeAttribute('srcset');\n     profile.removeAttribute('src');\n     const rowPhoto=sourceRow.querySelector('.avatar img');\n     const src=rowPhoto?.currentSrc||rowPhoto?.getAttribute('src')||info.avatar||'';\n     try{\n       const u=new URL(src,location.origin);\n       if(u.protocol==='https:'&&src)profile.setAttribute('src',u.href);\n     }catch(_){}\n   }\n   if(status){status.classList.remove('online');status.textContent=info.is_group?'Group chat':'Offline';}\n   header.style.removeProperty('display');\n   const composer=template.querySelector('#chatInputBox');\n   if(composer){\n     composer.style.removeProperty('display');\n     const input=composer.querySelector('#userInput,textarea');\n     if(input){input.textContent='';input.removeAttribute('value');}\n   }\n   const actions=header.querySelector('#normalHeaderActions');\n   if(actions){\n     actions.textContent='';\n     const list=info.is_group?[['call-btn','Group Info','info-circle']]:\n       [['call-btn','Voice Call','phone'],['voice-input-btn','Voice to Text','microphone'],['block-btn','Block User','ban']];\n     for(const [classes,label,icon] of list){\n       const b=document.createElement('button');b.className=classes;b.title=label;b.setAttribute('aria-label',label);\n       const i=document.createElement('i');i.className='fas fa-'+icon;b.append(i);actions.append(b);\n     }\n   }\n   stack.textContent='';\n   const allowed=data.messages.filter(m=>m&&!m.deleted_for_me&&!m.deleted_for_all&&\n       (!Array.isArray(m.deleted_for)||!m.deleted_for.some(x=>String(x)===viewer))&&\n       (info.is_group||(String(m.sender_id)===viewer&&String(m.receiver_id)===k)||\n        (String(m.sender_id)===k&&String(m.receiver_id)===viewer))).slice(-80);\n   let lastDay='';\n   function add(p,tag,classes,body){\n     const x=document.createElement(tag);x.className=classes;if(body!=null)x.textContent=body;p.append(x);return x;\n   }\n   for(const m of allowed){\n     const id=safeId(String(m.id??'')),date=String(m.created_at||'').slice(0,10);\n     if(/^\\d{4}-\\d{2}-\\d{2}$/.test(date)&&date!==lastDay){\n       const sep=add(stack,'div','date-divider',null);\n       const today=new Date(),when=new Date(date+'T12:00:00');\n       add(sep,'span','',when.toDateString()===today.toDateString()?'Today':when.toLocaleDateString(undefined,{month:'short',day:'numeric',year:'numeric'}));\n       lastDay=date;\n     }\n     const sent=String(m.sender_id)===viewer,msg=add(stack,'div','message '+(sent?'sent':'received'),null);\n     if(id)msg.setAttribute('data-msg-id',id);\n     if(info.is_group&&!sent&&m.sender)add(msg,'div','msg-sender',String(m.sender).slice(0,100));\n     let value=String(m.message||'').slice(0,2500);\n     if(m.voice_message)value=m.voice_is_call?'Call Recording':'Voice message';\n     else if(!value&&(m.image||m.image_url))value='Photo';\n     else if(!value&&(m.video||m.video_url))value='Video';\n     if(value){const t=add(msg,'span','msg-text',value);t.style.whiteSpace='pre-wrap';}\n     if(m.time)add(msg,'span','msg-time',String(m.time).slice(0,22));\n     if(!value&&!m.time)msg.remove();\n   }\n   if(!stack.children.length)add(stack,'div','empty-chat-state','No messages yet');\n   template.classList.add('active');\n   template.classList.remove('hidden');\n   const result=cloneShape(template);\n   const byId=new Map(allowed.map(m=>[safeId(String(m.id??'')),m]));\n   for(const row of result.clone.querySelectorAll('#messagesContainer .message[data-msg-id]')){\n     const id=row.dataset.msgId,m=byId.get(id);\n     if(!m||!/^[1-9][0-9]{0,19}$/.test(id))continue;\n     const addBeforeTime=n=>row.insertBefore(n,row.querySelector('.msg-time'));\n     if(m.voice_message){\n       const url=String(m.voice_url||m.voice||'');\n       if(!/^[/]?uploads[/]voice_[A-Za-z0-9_-]{1,120}[.](?:webm|ogg|m4a|mp3|wav)$/i.test(url))continue;\n       const box=document.createElement('div');box.className='voice-message-bubble';box.setAttribute('data-p72-offline-voice',id);addBeforeTime(box);\n     }else if(m.video_url||m.video){\n       const box=document.createElement('div'),placeholder=document.createElement('span');\n       box.className='video-wrapper';box.dataset.p72Watched=id;\n       if(row.classList.contains('sent'))box.dataset.p72OwnedVideo='';\n       box.style.cssText='width:min(100%,320px);aspect-ratio:16/9;position:relative;border-radius:12px;background:#1a1a2e;color:#fff;display:grid;place-items:center';\n       placeholder.textContent='Video';box.append(placeholder);addBeforeTime(box);\n     }else if(m.image_url||m.image){\n       const img=document.createElement('img');img.className='image-attachment';img.alt='Photo';img.setAttribute('data-p72-saved-photo',id);addBeforeTime(img);\n     }\n   }\n   for(const b of result.clone.querySelectorAll('.back-btn'))result.link(b,'inbox');\n   for(const b of result.clone.querySelectorAll('#normalHeaderActions button'))result.link(b,'unavailable');\n   return result.clone.outerHTML;\n }\n function syncOnce(hints){\n   const viewer=viewerId();\n   if(!viewer||window.navigator.onLine===false||(typeof __p72Freeze!=='undefined'&&__p72Freeze))return;\n   const now=Date.now();\n   let state=window.__p72OfflineChatSync;\n   if(!state||state.viewer!==viewer)state=window.__p72OfflineChatSync={viewer,busy:false,last:0,tried:Object.create(null),result:null};\n   if(state.busy||state.result||now-state.last<3200)return;\n   const candidates=Array.from(rows.querySelectorAll('.chat-item[data-id]')).slice(0,24);\n   const row=candidates.find(r=>{\n      const key=safeId(r.getAttribute('data-id'));\n      return key&&key!==viewer&&key!==id&&!wasCleared(key)&&\n        now-(state.tried[key]||0)>120000&&now-(Number(hints[key])||0)>180000;\n   });\n   if(!row)return;\n   const key=safeId(row.getAttribute('data-id'));\n   state.last=now;state.tried[key]=now;state.busy=true;\n   const controller=typeof AbortController==='function'?new AbortController():null;\n   const timer=controller?setTimeout(()=>controller.abort(),6500):null;\n   // Existing endpoint only reads inbox-authorized history and reactions. No read receipt call.\n   const params={credentials:'same-origin',redirect:'error',cache:'no-store',headers:{Accept:'application/json'}};\n   if(controller)params.signal=controller.signal;\n   fetch('/api?get_chat_messages=1&chat_id='+encodeURIComponent(key),params)\n     .then(r=>{\n        if(!r.ok||!(r.headers.get('content-type')||'').includes('application/json')||Number(r.headers.get('content-length')||0)>2500000)return '';\n        return r.text();\n     })\n     .then(t=>{\n        if(!t||t.length>2500000||window.__p72OfflineChatSync!==state||viewerId()!==viewer||\n           !document.querySelector('#chatList .chat-item[data-id=\"'+key+'\"]'))return;\n        const outer=makePrefetchedThread(key,row,JSON.parse(t),viewer);\n        if(outer&&outer.length<=420000)state.result={key,html:outer,assets:avatarAssets.slice(-25)};\n     }).catch(()=>{}).finally(()=>{state.busy=false;if(timer)clearTimeout(timer);});\n }\n\n const hints=typeof __p72Hints==='object'&&__p72Hints?__p72Hints:{};\n syncOnce(hints);\n const state=window.__p72OfflineChatSync;\n const pending=state&&state.viewer===viewerId()?state.result:null;\n if(pending)state.result=null;\n const cleared=Array.from(rows.querySelectorAll('.chat-item[data-id]')).slice(0,24)\n   .map(r=>safeId(r.getAttribute('data-id'))).filter(k=>k&&wasCleared(k));\n \nconst tabs={};\n function safePane(raw){\n   if(!raw)return '';\n   const pane=cloneShape(raw).clone;\n   pane.querySelectorAll('.p72-call-hidden').forEach(n=>n.remove());\n   pane.querySelectorAll('input,textarea,select,[role=button]').forEach(n=>n.remove());\n   pane.querySelectorAll('a').forEach(n=>{\n     const text=document.createElement('span');text.textContent=n.textContent;n.replaceWith(text);\n   });\n   pane.classList.remove('hidden');pane.classList.add('active');\n   pane.style.removeProperty('display');pane.removeAttribute('id');\n   return pane.outerHTML.length<=120000?pane.outerHTML:'';\n }\n for(const [tab,node] of [['status','statusTabPage'],['calls','callsTabPage'],['notifications','notificationsTabPage']]){\n   const el=document.getElementById(node);\n   if(el){\n     const html=safePane(el);if(html)tabs[tab]=html;\n     const header=el.querySelector('.tab-header');\n     if(header){const h=cloneShape(header).clone.outerHTML;if(h.length<=16000)tabs[tab+'Heading']=h;}\n   }\n }\n const feedHead=document.querySelector('#feedContainer > .feed-header');\n if(feedHead){\n   const chrome=cloneShape(feedHead).clone;\n   for(const b of chrome.querySelectorAll('.feed-tab-btn'))\n      b.classList.toggle('active',b.getAttribute('data-filter')==='all'||b.textContent.trim()==='For You');\n   if(chrome.outerHTML.length<16000)tabs.feedHeading=chrome.outerHTML;\n }\n const self=document.querySelector('.side-nav-user .name');\n const name=self&&String(self.textContent||'').trim().slice(0,120);\n const defaultHeader=tab=>{const h=document.createElement('h2');h.className='p72-tab-heading';h.textContent=tab;return h;};\n if(name){\n   const page=document.createElement('section');page.className='p72-me-card';\n   const src=document.querySelector('.side-nav-user img,#desktopFeedPostCreation .post-creator img');\n   if(src){\n     const img=document.createElement('img');img.alt='';\n     snapshotAvatar(img,src);page.append(img);\n   }\n   const label=defaultHeader(name);page.append(label);\n   const note=document.createElement('p');note.textContent='Profile changes need internet.';page.append(note);\n   tabs.profile=page.outerHTML;\n }\n const viewer=viewerId(), last=window.__p72OfflineFeed;\n if(viewer&&window.navigator.onLine!==false){\n   const state=last&&last.viewer===viewer?last:(window.__p72OfflineFeed={viewer,busy:false,checked:0,html:''});\n   if(!state.busy&&Date.now()-state.checked>180000){\n     state.busy=true;state.checked=Date.now();\n     const options={credentials:'same-origin',redirect:'error',cache:'no-store',headers:{Accept:'application/json'}};\n     const ctrl=typeof AbortController==='function'?new AbortController():null;\n     if(ctrl)options.signal=ctrl.signal;\n     const alarm=ctrl?setTimeout(()=>ctrl.abort(),8000):null;\n     fetch('/api?get_feed=1&limit=12&offset=0&filter=all',options)\n       .then(r=>r.ok&&(r.headers.get('content-type')||'').includes('application/json')&&Number(r.headers.get('content-length')||0)<1800000?r.text():'')\n       .then(body=>{\n         if(!body||body.length>1800000||viewerId()!==viewer||window.__p72OfflineFeed!==state)return;\n         const data=JSON.parse(body);\n         if(!data||data.success!==true||!Array.isArray(data.posts))return;\n         const feed=document.createElement('section');feed.className='p72-feed-list';\n         for(const p of data.posts.slice(0,12)){\n           if(!p||!p.id||p.deleted)continue;\n           const row=document.createElement('article');row.className='feed-post p72-feed-card';\n           const author=document.createElement('strong');author.className='feed-username';author.textContent=String(p.user_name||'').slice(0,120);row.append(author);\n           const text=document.createElement('p');text.className='feed-post-content';text.textContent=String(p.content||'').slice(0,2200);row.append(text);\n           if(p.video||p.image||(p.images&&p.images.length)){\n             const media=document.createElement('small');media.textContent=p.video?'Video needs internet':'Photo needs internet';row.append(media);\n           }\n           feed.append(row);\n         }\n         if(!feed.children.length){const note=document.createElement('p');note.textContent='No saved posts.';feed.append(note);}\n         state.html=feed.outerHTML;\n       }).catch(()=>{}).finally(()=>{state.busy=false;if(alarm)clearTimeout(alarm);});\n   }\n   if(state.html)tabs.feed=state.html;\n }\n return JSON.stringify({tabs:tabs,css:chrome,inbox:inboxHtml,thread:threadHtml,key:threadHtml?id:'',dark:dark,avatars:avatarRegions,\n   avatarAssets:pending?avatarAssets.concat(pending.assets).slice(0,42):avatarAssets,vw:window.innerWidth,\n   prefetched:pending?pending.html:'',prefetchKey:pending?pending.key:'',cleared:cleared,originalAvatars:originalAvatars});\n})()";
    private static final String OFFLINE_SITE="https://offline.72virgin.invalid";
    private static final java.util.WeakHashMap<Activity,WeakReference<OfflineScreen>> SAVED_SCREENS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Long> ORIGINAL_LAST=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,String> ORIGINAL_URL=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Boolean> ORIGINAL_BUSY=new java.util.WeakHashMap<>();
    private static java.io.File snapshotDir(Activity a,String owner){
        return new java.io.File(a.getNoBackupFilesDir(),"offline-original-v3-"+owner);
    }
    private static String snapshot(Activity a,String owner,String name){
        try{
            android.util.AtomicFile f=new android.util.AtomicFile(new java.io.File(snapshotDir(a,owner),name));
            if(f.getBaseFile().length()>2400000L)return "";
            return new String(f.readFully(),StandardCharsets.UTF_8);
        }catch(Exception ignored){return "";}
    }
    private static void writeSnapshot(Activity a,String owner,String name,String value)throws Exception{
        java.io.File dir=snapshotDir(a,owner);
        if(!dir.isDirectory()&&!dir.mkdirs())return;
        android.util.AtomicFile f=new android.util.AtomicFile(new java.io.File(dir,name));
        java.io.FileOutputStream out=f.startWrite();
        try{out.write(value.getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}
        catch(Exception e){f.failWrite(out);throw e;}
    }
    private static void saveSnapshot(Activity a,String owner,String name,String contents)throws Exception{
        if(contents.length()<15||contents.length()>700000||contents.equals(snapshot(a,owner,name)))return;
        writeSnapshot(a,owner,name,contents);
    }
    private static void limitFiles(Activity a,String owner,String prefix,int count){
        java.io.File[] files=snapshotDir(a,owner).listFiles((dir,n)->n.startsWith(prefix)&&n.endsWith(".html"));
        if(files==null||files.length<=count)return;
        java.util.Arrays.sort(files,(first,second)->Long.compare(second.lastModified(),first.lastModified()));
        for(int i=count;i<files.length;i++)new android.util.AtomicFile(files[i]).delete();
    }
    private static org.json.JSONObject recentSnapshotTimes(Activity a,String owner){
        org.json.JSONObject hints=new org.json.JSONObject();
        java.io.File[] fs=snapshotDir(a,owner).listFiles((d,n)->n.matches("(?:thread|prefetched)-[A-Za-z0-9_-]{1,100}\\.html"));
        if(fs==null)return hints;
        for(java.io.File file:fs){
            String name=file.getName(),key=name.substring(name.indexOf('-')+1,name.length()-5);
            try{hints.put(key,Math.max(hints.optLong(key,0),file.lastModified()));}catch(Exception ignored){}
        }
        return hints;
    }

    private static final java.util.HashSet<String> AVATAR_PENDING=new java.util.HashSet<>();
    private static final java.util.regex.Pattern AVATAR_MARKER=java.util.regex.Pattern.compile("data-offline-avatar=\"([a-f0-9]{16})\"");
    // Capture only visible avatar pixels from our own window, including images that taint web canvas.
    private static void cacheAvatarPixels(Activity a,WebView web,String owner,String url,org.json.JSONArray items,double cssWidth){
        if(android.os.Build.VERSION.SDK_INT<26||items==null||cssWidth<10||web.getWidth()<10||
           !web.isShown()||web.getWindowToken()==null||SAVED_SCREENS.containsKey(a)||
           LAUNCH_COVERS.containsKey(a)||OFFLINE_VIEWS.containsKey(a))return;
        double scale=web.getWidth()/cssWidth;
        if(!(scale>=0.25&&scale<=8))return;
        int[] origin=new int[2];web.getLocationInWindow(origin);
        android.graphics.Rect clip=new android.graphics.Rect();
        if(!web.getLocalVisibleRect(clip))return;
        java.io.File dir=snapshotDir(a,owner);
        if(!dir.isDirectory()&&!dir.mkdirs())return;
        for(int i=0;i<Math.min(items.length(),20);i++){
            org.json.JSONObject it=items.optJSONObject(i);
            if(it==null)continue;
            String key=it.optString("k","");
            if(!key.matches("[a-f0-9]{16}"))continue;
            String pending=owner+key;
            java.io.File target=new java.io.File(dir,"avatar-"+key+".png");
            if(target.isFile()||AVATAR_PENDING.size()>=24||!AVATAR_PENDING.add(pending))continue;
            int x=(int)Math.round(it.optDouble("x",-1000)*scale),y=(int)Math.round(it.optDouble("y",-1000)*scale);
            int w=(int)Math.round(it.optDouble("w",0)*scale),h=(int)Math.round(it.optDouble("h",0)*scale);
            if(w<12||h<12||w>440||h>440||!clip.contains(x,y,x+w,y+h)){AVATAR_PENDING.remove(pending);continue;}
            android.graphics.Rect bounds=new android.graphics.Rect(origin[0]+x,origin[1]+y,origin[0]+x+w,origin[1]+y+h);
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(Math.min(120,w),Math.min(120,h),android.graphics.Bitmap.Config.ARGB_8888);
            try{
                android.view.PixelCopy.request(a.getWindow(),bounds,bitmap,result->{
                    AVATAR_PENDING.remove(pending);
                    try{
                        if(result!=android.view.PixelCopy.SUCCESS||a.isDestroyed()||a.isFinishing()||
                           !hasConnection(a)||!owner.equals(cacheOwner(a))||!url.equals(web.getUrl())||
                           SAVED_SCREENS.containsKey(a)||LAUNCH_COVERS.containsKey(a)||OFFLINE_VIEWS.containsKey(a))return;
                        android.util.AtomicFile file=new android.util.AtomicFile(target);
                        java.io.FileOutputStream out=file.startWrite();
                        try{
                            if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException("Avatar PNG");
                            file.finishWrite(out);
                        }catch(Exception ex){file.failWrite(out);throw ex;}
                        java.io.File[] avatars=dir.listFiles((d,n)->n.matches("avatar-[a-f0-9]{16}\\.png"));
                        if(avatars!=null&&avatars.length>96){
                            java.util.Arrays.sort(avatars,(x1,x2)->Long.compare(x2.lastModified(),x1.lastModified()));
                            for(int k=96;k<avatars.length;k++)new android.util.AtomicFile(avatars[k]).delete();
                        }
                    }catch(Exception ex){android.util.Log.w("72VirginOffline","Avatar capture skipped",ex);}
                    finally{bitmap.recycle();}
                },MAIN);
            }catch(Exception ex){AVATAR_PENDING.remove(pending);bitmap.recycle();}
        }
    }

    private static final java.util.concurrent.ExecutorService AVATAR_FETCHER=java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final java.util.HashSet<String> AVATAR_FETCH_PENDING=new java.util.HashSet<>();
    private static final java.util.LinkedHashMap<String,Long> AVATAR_FETCH_LAST=new java.util.LinkedHashMap<>();
    // Retry only known HTTPS image endpoints already present in the signed-in chat DOM.
    // No browser cookies or authentication headers are sent, including on redirects.
    static java.net.URI publicAvatarUrl(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||
               (u.getPort()!=-1&&u.getPort()!=443)||u.getRawUserInfo()!=null||u.getRawFragment()!=null||
               u.getRawPath()==null||u.getRawPath().contains("\\")||u.getRawPath().contains("%"))return null;
            String h=u.getHost().toLowerCase(java.util.Locale.ROOT),p=u.normalize().getPath();
            if(p==null||!p.equals(u.getPath()))return null;
            boolean yes=(h.equals("72virgin.com")||h.equals("www.72virgin.com"))&&p.startsWith("/uploads/") ||
                h.equals("randomuser.me")&&p.startsWith("/api/portraits/") ||
                (h.equals("picsum.photos")||h.equals("fastly.picsum.photos"))&&p.matches("/(?:seed/[^/]+/|id/[^/]+/)?[0-9]+/[0-9]+(?:\\.jpg|\\.webp)?") ||
                h.equals("placehold.co")&&p.matches("/(?:[0-9]+x[0-9]+)(?:/[A-Za-z0-9]+)*") ||
                h.equals("images.unsplash.com")&&p.startsWith("/photo-") ||
                (h.equals("gravatar.com")||h.equals("www.gravatar.com")||h.equals("secure.gravatar.com"))&&p.startsWith("/avatar/") ||
                h.equals("i.imgur.com")&&p.matches("/[A-Za-z0-9]+\\.(?:png|jpe?g|webp|gif)");
            if(!yes)return null;
            if(h.equals("placehold.co")&&u.getRawQuery()!=null&&!u.getRawQuery().contains("format="))
                return new java.net.URI(raw+"&format=png");
            return u;
        }catch(Exception ignored){return null;}
    }
    private static android.graphics.Bitmap loadPublicAvatar(java.net.URI address)throws Exception{
        java.net.URI url=address;
        for(int i=0;i<4&&url!=null;i++){
            javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)url.toURL().openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
                connection.setRequestProperty("Accept","image/png,image/jpeg,image/webp,image/gif");
                int code=connection.getResponseCode();
                if(code>=300&&code<400){
                    String next=connection.getHeaderField("Location");
                    url=next==null?null:publicAvatarUrl(url.resolve(next).toString());continue;
                }
                String type=connection.getContentType();
                if(code!=200||type==null||!type.toLowerCase(java.util.Locale.ROOT).startsWith("image/")||
                   connection.getContentLength()>2000000)return null;
                try(InputStream in=connection.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];
                    int n;
                    while((n=in.read(buf))!=-1){
                        if(bytes.size()+n>2000000)return null;
                        bytes.write(buf,0,n);
                    }
                    byte[] file=bytes.toByteArray();
                    android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeByteArray(file,0,file.length,opts);
                    if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>4096||opts.outHeight>4096)return null;
                    int longest=Math.max(opts.outWidth,opts.outHeight);
                    opts.inSampleSize=1;
                    while(longest/opts.inSampleSize>240)opts.inSampleSize*=2;
                    opts.inJustDecodeBounds=false;
                    android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(file,0,file.length,opts);
                    if(bitmap==null)return null;
                    int max=Math.max(bitmap.getWidth(),bitmap.getHeight());
                    if(max<=120)return bitmap;
                    android.graphics.Bitmap small=android.graphics.Bitmap.createScaledBitmap(bitmap,
                        Math.max(1,bitmap.getWidth()*120/max),Math.max(1,bitmap.getHeight()*120/max),true);
                    if(bitmap!=small)bitmap.recycle();
                    return small;
                }
            }finally{connection.disconnect();}
        }
        return null;
    }
    private static void fetchMissingAvatars(Activity a,String owner,org.json.JSONArray assets){
        if(assets==null||assets.length()==0)return;
        // Give rendered local pixels a chance to win before retrying public images over HTTPS.
        MAIN.postDelayed(()->{
            if(a.isFinishing()||a.isDestroyed()||!owner.equals(cacheOwner(a))||!hasConnection(a))return;
            java.io.File dir=snapshotDir(a,owner);
            if(!dir.isDirectory()&&!dir.mkdirs())return;
            for(int i=0;i<Math.min(assets.length(),34)&&AVATAR_FETCH_PENDING.size()<12;i++){
                org.json.JSONObject it=assets.optJSONObject(i);
                if(it==null)continue;
                String key=it.optString("k",""),raw=it.optString("u","");
                if(!key.matches("[a-f0-9]{16}")||raw.length()>1500)continue;
                java.net.URI uri=publicAvatarUrl(raw);
                if(uri==null)continue;
                java.io.File dest=new java.io.File(dir,"avatar-"+key+".png");
                if(dest.isFile())continue;
                String ownerKey=owner+key;
                long now=android.os.SystemClock.elapsedRealtime();
                Long old=AVATAR_FETCH_LAST.get(ownerKey);
                if((old!=null&&now-old<45000)||!AVATAR_FETCH_PENDING.add(ownerKey))continue;
                AVATAR_FETCH_LAST.put(ownerKey,now);
                if(AVATAR_FETCH_LAST.size()>160)AVATAR_FETCH_LAST.remove(AVATAR_FETCH_LAST.keySet().iterator().next());
                AVATAR_FETCHER.execute(()->{
                    android.graphics.Bitmap got=null;
                    try{got=loadPublicAvatar(uri);}catch(Exception ignored){}
                    android.graphics.Bitmap bitmap=got;
                    MAIN.post(()->{
                        AVATAR_FETCH_PENDING.remove(ownerKey);
                        if(bitmap==null)return;
                        try{
                            if(a.isFinishing()||a.isDestroyed()||!owner.equals(cacheOwner(a))||dest.isFile())return;
                            android.util.AtomicFile file=new android.util.AtomicFile(dest);
                            java.io.FileOutputStream out=file.startWrite();
                            try{
                                if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException("Avatar PNG");
                                file.finishWrite(out);
                            }catch(Exception x){file.failWrite(out);}
                            java.io.File[] files=dir.listFiles((d,n)->n.matches("avatar-[a-f0-9]{16}\\.png"));
                            if(files!=null&&files.length>96){
                                java.util.Arrays.sort(files,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
                                for(int k=96;k<files.length;k++)new android.util.AtomicFile(files[k]).delete();
                            }
                        }catch(Exception ignored){}finally{bitmap.recycle();}
                    });
                });
            }
        },900);
    }

    private static String withCachedAvatars(Activity a,String owner,String markup){
        java.util.regex.Matcher m=AVATAR_MARKER.matcher(markup);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String extra=m.group(0);
            try{
                android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(snapshotDir(a,owner),"avatar-"+m.group(1)+".png"));
                if(file.getBaseFile().length()<=100000){
                    byte[] bytes=file.readFully();
                    if(bytes.length>8&&bytes.length<=100000)
                        extra+=" src=\"data:image/png;base64,"+android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)+"\"";
                }
            }catch(Exception ignored){}
            m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(extra));
        }
        return m.appendTail(out).toString();
    }
    private static final java.util.WeakHashMap<Activity,WeakReference<android.view.Window.Callback>> BACK_HOOKS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Object> MODERN_BACKS=new java.util.WeakHashMap<>();
    private static OfflineScreen savedScreen(Activity a){
        WeakReference<OfflineScreen> ref=SAVED_SCREENS.get(a);
        return ref==null?null:ref.get();
    }
    private static boolean inOnlineChat(WebView w){
        String url=w==null?null:w.getUrl();
        if(url==null||!(url.startsWith("https://72virgin.com/")||url.startsWith("https://www.72virgin.com/")))return false;
        String chat=android.net.Uri.parse(url).getQueryParameter("chat");
        return chat!=null&&!"0".equals(chat)&&chat.matches("[A-Za-z0-9_-]{1,100}");
    }
    private static boolean isProfileRoute(WebView web){
        if(web==null||web.getUrl()==null)return false;
        android.net.Uri uri=android.net.Uri.parse(web.getUrl());
        String p=uri.getPath();
        return "https".equals(uri.getScheme())&&("72virgin.com".equals(uri.getHost())||"www.72virgin.com".equals(uri.getHost()))&&
            p!=null&&p.matches("/(?:me|profile/[A-Za-z0-9_-]{1,100})/?");
    }
    private static boolean inOwnProfile(Activity a,WebView web){
        if(web==null||!hasSavedLogin(a))return false;
        String url=web.getUrl();
        if(url==null)return false;
        android.net.Uri uri=android.net.Uri.parse(url);
        String host=uri.getHost();
        if(!"https".equals(uri.getScheme())||!("72virgin.com".equals(host)||"www.72virgin.com".equals(host)))return false;
        java.util.List<String> parts=uri.getPathSegments();
        if(parts.size()!=2||!"profile".equals(parts.get(0))||!parts.get(1).matches("[A-Za-z0-9_-]{1,100}"))return false;
        String cookies=android.webkit.CookieManager.getInstance().getCookie("https://72virgin.com/");
        if(cookies==null)return false;
        for(String part:cookies.split(";"))
            if(part.trim().equals("72virgin_user_id="+parts.get(1)))return true;
        return false;
    }

    private static final String MAIN_CLEAR_CALLS="(function(owner){\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||!/^[a-f0-9]{64}$/.test(owner))return;\n if(window.__p72CallsVisibility){window.__p72CallsVisibility.use(owner);return;}\n const css=document.createElement('style');css.id='p72CallsVisibilityCss';\n css.textContent='#callsTabPage .p72-call-hidden{display:none!important}#callsTabPage .p72-call-undo[hidden]{display:none!important}#callsTabPage .p72-call-undo{margin-inline-start:8px;border:0;background:none;color:var(--focus-border,#168780);font-weight:600}#callsTabPage button[data-p72-clear-calls]:disabled{opacity:.48}';\n (document.head||document.documentElement).append(css);\n let scope='',marks={},undo=null,timer=0,lastBox=null,watch=null;\n const bound=new WeakSet();\n const key=()=> 'p72-call-list-visibility-v1-'+scope;\n function clean(raw){\n   const out=Object.create(null);\n   if(raw&&typeof raw==='object')Object.keys(raw).slice(0,80).forEach(k=>{\n     if(/^[a-f\\d:]{3,100}$/.test(k)&&Number.isInteger(raw[k])&&raw[k]>0&&raw[k]<=50)out[k]=raw[k];\n   });\n   return out;\n }\n function persist(){try{localStorage.setItem(key(),JSON.stringify(marks));}catch(_){}}\n function readKey(){\n   try{return clean(JSON.parse(localStorage.getItem(key())||'{}'));}catch(_){return {};}\n }\n function signature(row){\n   const real=row.getAttribute('data-call-id');\n   const link=row.querySelector('.call-btn');\n   const id=(link?.getAttribute('onclick')||'').match(/\\/?\\?chat=(\\d+)/)?.[1]||'';\n   const detail=(row.querySelector('.call-detail')?.textContent||'').trim().replace(/\\s+/g,' ');\n   const direction=row.querySelector('.call-type i')?.className||'';\n   const input=real?'entry:'+real:id+'|'+detail+'|'+direction;\n   let h=2166136261,g=0x1234abcd;\n   for(let i=0;i<input.length;i++){const x=input.charCodeAt(i);h=Math.imul(h^x,16777619);g=Math.imul((g+x)^g>>>13,1597334677);}\n   return (h>>>0).toString(16)+':'+(g>>>0).toString(16)+':'+input.length.toString(16);\n }\n function render(){\n   const page=document.getElementById('callsTabPage'),body=page&&page.querySelector('.tab-body');\n   const bar=body?.children[0],list=body?.children[1];\n   const button=bar&&Array.from(bar.children).find(n=>n.tagName==='BUTTON'&&(n.hasAttribute('data-p72-clear-calls')||n.textContent.trim()==='New Call'));\n   if(!button||!list)return;\n   if(lastBox!==list){\n     if(watch)watch.disconnect();lastBox=list;\n     if(typeof MutationObserver==='function'){\n       watch=new MutationObserver(render);\n       watch.observe(list,{childList:true,subtree:true});\n     }\n   }\n   if(!bound.has(button)){\n     bound.add(button);\n     button.type='button';button.setAttribute('data-p72-clear-calls','1');\n     const icon=button.querySelector('i');button.textContent='';\n     if(icon)button.append(icon);\n     button.append(document.createTextNode(' Clear Calls'));button.setAttribute('aria-label','Clear Calls');\n     button.addEventListener('click',e=>{\n       if(!e.isTrusted||button.disabled)return;\n       const one=scope,current=lastBox;const existing=current?[...current.querySelectorAll('.call-item')]:[];\n       if(!one||!existing.length)return;\n       undo={owner:one,prior:marks};const all={};\n       for(const item of existing){const k=signature(item);all[k]=(all[k]||0)+1;}\n       marks=clean(all);persist();render();clearTimeout(timer);\n       timer=setTimeout(()=>{undo=null;render();},6000);\n     });\n   }\n   let redo=bar.querySelector('.p72-call-undo');\n   if(!redo){\n     redo=document.createElement('button');redo.type='button';redo.className='p72-call-undo';redo.textContent='Undo';\n     redo.addEventListener('click',e=>{\n       if(!e.isTrusted||!undo||undo.owner!==scope)return;\n       marks=undo.prior;undo=null;persist();clearTimeout(timer);render();\n     });bar.append(redo);\n   }\n   redo.hidden=!undo||undo.owner!==scope;\n   const seen=Object.create(null),rows=[...list.querySelectorAll('.call-item')];let visible=0;\n   for(let i=rows.length-1;i>=0;i--){\n     const row=rows[i],k=signature(row),rank=(seen[k]||0)+1;seen[k]=rank;\n     const hidden=rank<=(marks[k]||0);\n     row.classList.toggle('p72-call-hidden',hidden);\n     if(!hidden)visible++;\n   }\n   button.disabled=visible===0;\n   let empty=list.querySelector('.p72-call-empty');\n   if(rows.length&&!visible){\n     if(!empty){\n       empty=document.createElement('div');empty.className='no-calls p72-call-empty';\n       empty.innerHTML='<i class=\"fas fa-phone\" aria-hidden=\"true\"></i><p>No call history</p><small>New calls will appear here.</small>';\n       list.append(empty);\n     }\n   }else if(empty)empty.remove();\n }\n function use(next){\n   if(scope!==next){scope=next;undo=null;clearTimeout(timer);marks=readKey();}\n   render();\n }\n window.__p72CallsVisibility={use};\n use(owner);\n})(";
    private static final String STEADY_MAIN_SETTINGS_DRAWER="(function(){\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||!document.getElementById('settingsSidebar')||!document.getElementById('settingsSidebarOverlay')||document.getElementById('p72SteadySettingsDrawer'))return;\n const sheet=document.createElement('style');sheet.id='p72SteadySettingsDrawer';\n sheet.textContent='html #settingsSidebar{right:0!important;transform:translate3d(102%,0,0);backface-visibility:hidden;will-change:transform;visibility:hidden;pointer-events:none;transition:transform .35s cubic-bezier(.4,0,.2,1),visibility 0s linear .35s!important;}'+\n 'html #settingsSidebar.active{right:0!important;transform:translate3d(0,0,0);visibility:visible;pointer-events:auto;transition:transform .35s cubic-bezier(.4,0,.2,1),visibility 0s!important;}'+\n 'html #settingsSidebarOverlay{display:block!important;animation:none!important;opacity:0;visibility:hidden;pointer-events:none;transition:opacity .26s ease,visibility 0s linear .26s!important;}'+\n 'html #settingsSidebarOverlay.active{opacity:1;visibility:visible;pointer-events:auto;transition:opacity .26s ease,visibility 0s!important;}'+\n 'html:not(.p72SettingsDrawerReady) #settingsSidebar,html:not(.p72SettingsDrawerReady) #settingsSidebarOverlay{transition:none!important;}'+\n '@media (prefers-reduced-motion:reduce){html #settingsSidebar,html #settingsSidebar.active,html #settingsSidebarOverlay,html #settingsSidebarOverlay.active{transition:none!important;}}';\n (document.head||document.documentElement).appendChild(sheet);\n // Commit the initial offscreen layer before enabling its first transition.\n getComputedStyle(document.getElementById('settingsSidebar')).transform;\n document.documentElement.classList.add('p72SettingsDrawerReady');\n})()";
    private static String profileCoverScript;
    private static final java.util.WeakHashMap<WebView,Boolean> PROFILE_COVER_RENDERERS=new java.util.WeakHashMap<>();
    private static void installProfileCoverRenderer(Activity a,WebView web){
        if(web==null||PROFILE_COVER_RENDERERS.containsKey(web))return;
        try{
            if(profileCoverScript==null){
                profileCoverScript=readProfileScript(a,"profile_bird_cover.js")+";"+readProfileScript(a,"profile_pane.js")+";"+readProfileScript(a,"inbox_steady.js")+";"+
                    readProfileScript(a,"main_thread_reactions.js")+";"+readProfileScript(a,"main_thread_first_paint.js")+";"+
                    readProfileScript(a,"main_human_send.js")+";"+readProfileScript(a,"main_chat_photo_album.js")+";"+
                    readProfileScript(a,"main_multiphoto_send.js")+";"+chatListBadgeAsset(a)+";"+navCountGuardAsset(a)+";"+readProfileScript(a,"main_group_members_swipe.js")+";"+mainChatTabBackAsset(a)+";"+
                    readProfileScript(a,"main_feed_intent.js");
            }
            boolean startsWithDocument=false;
            if(androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)){
                try{
                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(web,profileCoverScript,
                        new java.util.HashSet<>(java.util.Arrays.asList("https://72virgin.com","https://www.72virgin.com")));
                    startsWithDocument=true;
                }catch(RuntimeException ignored){}
            }
            // The existing document predates the registration; older WebViews use the
            // first render callback on each profile navigation instead of the idle poll.
            if(inOwnProfile(a,web)||ownsMainDocument(web.getUrl()))web.evaluateJavascript(profileCoverScript,null);
            PROFILE_COVER_RENDERERS.put(web,startsWithDocument);
            if(!startsWithDocument){
                final android.view.ViewTreeObserver observer=web.getViewTreeObserver();
                final class LegacyCover implements android.view.ViewTreeObserver.OnPreDrawListener,android.view.View.OnAttachStateChangeListener{
                    private String previous;
                    @Override public boolean onPreDraw(){
                        String current=web.getUrl();
                        if(!java.util.Objects.equals(previous,current)){
                            previous=current;
                            if(inOwnProfile(a,web)||ownsMainDocument(web.getUrl()))web.evaluateJavascript(profileCoverScript,null);
                        }
                        return true;
                    }
                    @Override public void onViewAttachedToWindow(View view){}
                    @Override public void onViewDetachedFromWindow(View view){
                        if(observer.isAlive())observer.removeOnPreDrawListener(this);
                        web.removeOnAttachStateChangeListener(this);
                        PROFILE_COVER_RENDERERS.remove(web);
                    }
                }
                LegacyCover legacy=new LegacyCover();
                observer.addOnPreDrawListener(legacy);
                web.addOnAttachStateChangeListener(legacy);
            }
        }catch(java.io.IOException|RuntimeException ignored){}
    }
    private static String navCountGuardJs;
    private static String navCountGuardAsset(Activity a){
        if(navCountGuardJs==null){
            try{navCountGuardJs=readProfileScript(a,"main_nav_count_guard.js");}
            catch(java.io.IOException ignored){navCountGuardJs="";}
        }
        return navCountGuardJs;
    }
    private static final String MAIN_SEARCH_INSTANT="(function(){\n 'use strict';\n if(window!==window.top||!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||\n    !/^\\/(?:index\\.php)?$/.test(location.pathname))return;\n function install(){\n   if(!document.documentElement||document.getElementById('p72MainSearchThemeInstant'))return false;\n   const style=document.createElement('style');\n   style.id='p72MainSearchThemeInstant';\n   // Keep the existing 200ms focus glow animation, not the theme background fade.\n   style.textContent='#chatListPanel .chat-search > .search-box{transition-property:box-shadow!important}';\n   (document.head||document.documentElement).appendChild(style);\n   return true;\n }\n if(!document.documentElement){\n   const ready=new MutationObserver(()=>{if(install())ready.disconnect();});\n   ready.observe(document,{childList:true});\n }else install();\n})();";
    private static String chatListBadgeJs;
    private static String chatListBadgeAsset(Activity a){
        if(chatListBadgeJs==null){
            try{chatListBadgeJs=readProfileScript(a,"main_chat_list_badge.js");}
            catch(java.io.IOException ignored){chatListBadgeJs="";}
        }
        return chatListBadgeJs+";"+MAIN_SEARCH_INSTANT;
    }
    private static String readProfileScript(Activity a,String name)throws java.io.IOException{
        try(InputStream stream=a.getApplicationContext().getAssets().open(name)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] bytes=new byte[2048];
            for(int n;(n=stream.read(bytes))!=-1;){
                if(out.size()+n>24000)throw new java.io.IOException("Profile script too large");
                out.write(bytes,0,n);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static boolean socialHistoryUrl(String url){
        if(!ownsMainDocument(url))return false;
        String path=android.net.Uri.parse(url).getPath();
        return path!=null&&path.matches("/(?:index[.]php|feed|notifications|status|calls)?/?");
    }
    private static final String CLOSE_PROFILE_PANE="(function(){return !!(window.__p72ProfilePane&&window.__p72ProfilePane.dismiss());})()";
    private static void leaveProfile(Activity a,WebView web){
        String here=web.getUrl();
        web.evaluateJavascript(CLOSE_PROFILE_PANE,closed->{
            if("true".equals(closed)||a.isDestroyed()||a.isFinishing()||!java.util.Objects.equals(here,web.getUrl()))return;
            android.webkit.WebBackForwardList history=web.copyBackForwardList();
            int i=history.getCurrentIndex();
            if(i>0&&socialHistoryUrl(history.getItemAtIndex(i-1).getUrl()))web.goBack();
            else web.loadUrl(MAIN_HOME);
        });
    }

    private static final String AI_HOME="https://chat.72virgin.com/";
    private static final String LEGACY_AI_HOME="https://72virgin.com/chat";
    private static final String MAIN_HOME="https://72virgin.com/";
    private static final java.util.WeakHashMap<Activity,Boolean> AI_INITIALIZED=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> AI_EXITING=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,String> AI_PENDING=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,WeakReference<View>> AI_OFFLINE=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> AI_LOAD_ISSUED=new java.util.WeakHashMap<>();

    private static boolean mainActivity(Activity a){
        return "com.virgin72.app.MainActivity".equals(a.getClass().getName());
    }

    private static String aiSurface(String url){
        if(url==null)return "";
        android.net.Uri uri=android.net.Uri.parse(url);
        if(!"https".equals(uri.getScheme())||uri.getUserInfo()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))return "";
        String host=uri.getHost(),path=uri.getPath();
        if("chat.72virgin.com".equalsIgnoreCase(host))return "ai";
        if(("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host))&&
            ("/chat".equals(path)||"/chat/".equals(path)))return "legacy";
        return "";
    }

    private static android.content.SharedPreferences landingPrefs(Activity a){
        return a.getSharedPreferences("p72_android_landing_v1",android.content.Context.MODE_PRIVATE);
    }

    private static void rememberAiLanding(Activity a,String surface,boolean immediate){
        android.content.SharedPreferences prefs=landingPrefs(a);
        if(surface.equals(prefs.getString("surface","")))return;
        android.content.SharedPreferences.Editor change=prefs.edit();
        if(surface.isEmpty())change.remove("surface");else change.putString("surface",surface);
        if(immediate)change.commit();else change.apply();
    }

    private static boolean isAiLanding(Activity a,WebView web){
        return mainActivity(a)&&!AI_EXITING.containsKey(a)&&(AI_PENDING.containsKey(a)||AI_OFFLINE.containsKey(a)||AiOfflineArchive.hasPanel(a)||
            (web!=null&&!aiSurface(web.getUrl()).isEmpty()));
    }

    private static void hideAiOffline(Activity a){
        WeakReference<View> handle=AI_OFFLINE.remove(a);
        View layer=handle==null?null:handle.get();
        if(layer!=null&&layer.getParent() instanceof ViewGroup)((ViewGroup)layer.getParent()).removeView(layer);
    }

    private static void showAiOffline(Activity a,String mode){
        if(AI_OFFLINE.containsKey(a))return;
        View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return;
        android.widget.LinearLayout layer=new android.widget.LinearLayout(a);
        layer.setOrientation(android.widget.LinearLayout.VERTICAL);
        layer.setGravity(android.view.Gravity.CENTER);
        layer.setPadding(dp(a,24),dp(a,24),dp(a,24),dp(a,24));
        boolean dark=Boolean.TRUE.equals(AiOfflineArchive.preferredDark(a,mode));
        layer.setBackgroundColor(dark?AI_DARK_CANVAS:LIGHT_CANVAS);
        paintWindowCanvas(a,dark?AI_DARK_CANVAS:LIGHT_CANVAS);
        layer.setClickable(true);
        android.widget.TextView title=offlineText(a,"AI chat",23);
        title.setGravity(android.view.Gravity.CENTER);
        if(dark)title.setTextColor(0xfff2f2f2);
        layer.addView(title);
        android.widget.TextView status=offlineText(a,hasConnection(a)?
            "AI chat could not load. Try again when the connection is ready.":"Waiting for internet to open AI chat.",15);
        status.setGravity(android.view.Gravity.CENTER);
        status.setPadding(0,dp(a,10),0,dp(a,12));
        if(dark)status.setTextColor(0xffdadada);
        layer.addView(status);
        android.widget.Button back=new android.widget.Button(a);
        back.setText("Back to 72Virgin Chats");
        back.setAllCaps(false);
        back.setOnClickListener(v->returnToChats(a));
        layer.addView(back);
        ((android.widget.FrameLayout)decor).addView(layer,new android.widget.FrameLayout.LayoutParams(-1,-1));
        AI_OFFLINE.put(a,new WeakReference<>(layer));
    }

    private static void updateAiLanding(Activity a,WebView web){
        if(!mainActivity(a)||web==null)return;
        if(!AI_INITIALIZED.containsKey(a)){
            AI_INITIALIZED.put(a,Boolean.TRUE);
            String saved=landingPrefs(a).getString("surface","");
            if("ai".equals(saved)||"legacy".equals(saved))AI_PENDING.put(a,saved);
        }
        String current=aiSurface(web.getUrl()),pending=AI_PENDING.get(a);
        if(AI_EXITING.containsKey(a)){
            if(current.isEmpty())AI_EXITING.remove(a);
            return;
        }
        if(!hasConnection(a)){
            String mode=current.isEmpty()?pending:current;
            if(mode!=null&&AiOfflineArchive.keepTemporary(a,web,mode)){
                hideAiOffline(a);
                return;
            }
            if(pending==null&&!current.isEmpty())AI_PENDING.put(a,current);
            if(isAiLanding(a,web)){
                AI_LOAD_ISSUED.remove(a);
                hideOfflineFallback(a);
                if(AiOfflineArchive.hasPanel(a)||AI_OFFLINE.containsKey(a))return;
                if(verifiedLivePane(a,web)&&!current.isEmpty()&&isTrustedPage(web)&&web.isShown()&&!LAUNCH_COVERS.containsKey(a)){
                    final String route=web.getUrl();
                    if(CUTOVER_PROBES.containsKey(web))return;
                    CUTOVER_PROBES.put(web,Boolean.TRUE);
                    web.evaluateJavascript(CONNECTIVITY_SURFACE,ready->{
                        CUTOVER_PROBES.remove(web);
                        if(a.isDestroyed()||a.isFinishing()||hasConnection(a)||!route.equals(web.getUrl()))return;
                        if("\"keep\"".equals(ready)){AI_PENDING.remove(a);return;}
                        if(AiOfflineArchive.show(a,web,mode))hideAiOffline(a);else showAiOffline(a,mode);
                    });
                }else if(AiOfflineArchive.show(a,web,mode))hideAiOffline(a);else showAiOffline(a,mode);
            }
            return;
        }
        // Android task continuity owns the first authenticated route; the default
        // AI landing preference must not replace a just-restored conversation.
        if(TASK_RETURNS.containsKey(a)&&!AiOfflineArchive.hasPanel(a))return;
        if(AiOfflineArchive.reconnect(a,web)){
            AI_PENDING.remove(a);
            AI_LOAD_ISSUED.remove(a);
            hideAiOffline(a);
            return;
        }
        if(!current.isEmpty()&&current.equals(pending)&&!AI_OFFLINE.containsKey(a)&&!AiOfflineArchive.hasPanel(a)){
            AI_PENDING.remove(a);AI_LOAD_ISSUED.remove(a);pending=null;
        }
        if(pending!=null&&!AI_LOAD_ISSUED.containsKey(a)){
            AI_LOAD_ISSUED.put(a,Boolean.TRUE);
            web.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            web.loadUrl("legacy".equals(pending)?LEGACY_AI_HOME:AI_HOME);
            return;
        }
        if(!current.isEmpty()){
            rememberAiLanding(a,current,false);
            if(pending!=null&&pending.equals(current)){
                AI_PENDING.remove(a);
                AI_LOAD_ISSUED.remove(a);
            }
            if(AI_OFFLINE.containsKey(a)){
                final String checkedUrl=web.getUrl();
                web.evaluateJavascript(STARTUP_READY,value->{
                    if("true".equals(value)&&checkedUrl.equals(web.getUrl())&&hasConnection(a)&&!AI_EXITING.containsKey(a))
                        hideAiOffline(a);
                });
            }
        }
    }

    private static boolean exitAiLanding(Activity a,WebView web){
        if(!isAiLanding(a,web))return false;
        String current=web==null?"":aiSurface(web.getUrl());
        if(!current.isEmpty())AI_EXITING.put(a,Boolean.TRUE);
        AI_PENDING.remove(a);
        AI_LOAD_ISSUED.remove(a);
        rememberAiLanding(a,"",true);
        AiOfflineArchive.hide(a);
        hideAiOffline(a);
        if(hasConnection(a)&&web!=null){
            web.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            web.loadUrl(MAIN_HOME);
        }else showOfflineAtLaunch(a);
        return true;
    }


    // The main 72Virgin tabs are siblings, not a browser history stack.
    private static final java.util.WeakHashMap<Activity,Long> SOCIAL_BACK=new java.util.WeakHashMap<>();
    private static final String SOCIAL_SECONDARY_TAB="(function(){\n  var p=location.pathname.replace(/\\/+$/,'')||'/';\n  if(/^\\/(?:feed|notifications|status|calls)$/.test(p))return true;\n  if(p!=='/'||!document.getElementById('bottomNav'))return false;\n  if(/(?:^|[?&])(?:tab|page)=(?:feed|notifications|status|calls)(?:&|$)/i.test(location.search)||\n     /^#(?:feed|notifications|status|calls)$/i.test(location.hash))return true;\n  var selected=document.querySelector('#bottomNav [data-tab].active,#bottomNav .active [data-tab],#bottomNav [data-tab][aria-selected=\"true\"],#bottomNav [data-tab][aria-current=\"page\"]');\n  var tab=selected&&selected.getAttribute('data-tab');\n  if(/^(?:feed|notifications|status|calls)$/.test(tab||''))return true;\n  if(tab==='chats')return false;\n  var nodes=document.querySelectorAll('#feedContainer,#statusTabPage,#callsTabPage,#notificationsTabPage');\n  for(var i=0;i<nodes.length;i++){\n    var n=nodes[i],r=n.getBoundingClientRect(),c=getComputedStyle(n);\n    if(n.hidden||c.visibility==='hidden'||c.display==='none'||r.height<2||r.width<2||\n       r.bottom<=0||r.right<=0||r.top>=innerHeight||r.left>=innerWidth)continue;\n    if(n.id==='feedContainer'||n.classList.contains('active'))return true;\n  }\n  return false;\n})()";
    private static boolean socialBackScope(Activity a,WebView web){
        if(web==null||!mainActivity(a)||!hasSavedLogin(a))return false;
        String u=web.getUrl();
        if(u==null)return false;
        android.net.Uri uri=android.net.Uri.parse(u);
        if(!"https".equals(uri.getScheme())||!("72virgin.com".equals(uri.getHost())||"www.72virgin.com".equals(uri.getHost())))return false;
        String p=uri.getPath();
        return p==null||p.isEmpty()||p.matches("/(?:feed/?|notifications/?|status/?|calls/?)?");
    }
    @SuppressWarnings("deprecation")
    private static boolean handleOnlineSocialBack(Activity a,WebView web){
        if(!socialBackScope(a,web)||inOnlineChat(web))return false;
        long now=android.os.SystemClock.elapsedRealtime();
        Long busy=SOCIAL_BACK.get(a);
        if(busy!=null&&now<busy)return true;
        final long ticket=now+2200L;
        final String url=web.getUrl();
        SOCIAL_BACK.put(a,ticket);
        try{
            web.evaluateJavascript(SOCIAL_SECONDARY_TAB,value->{
                if(!Long.valueOf(ticket).equals(SOCIAL_BACK.get(a)))return;
                if(a.isDestroyed()||a.isFinishing()||!url.equals(web.getUrl())||savedScreen(a)!=null){
                    SOCIAL_BACK.remove(a);
                    return;
                }
                if(!"true".equals(value)){
                    SOCIAL_BACK.remove(a);
                    // Chats already visible: preserve the Activity's existing Back/exit behavior.
                    a.onBackPressed();
                    return;
                }
                web.evaluateJavascript(mainChatTabBackAsset(a)+";!!(window.__p72ChatTabBack&&window.__p72ChatTabBack.showChats())",done->{
                    if(!Long.valueOf(ticket).equals(SOCIAL_BACK.get(a)))return;
                    if("true".equals(done)){SOCIAL_BACK.remove(a);return;}
                    if(a.isDestroyed()||a.isFinishing()||!url.equals(web.getUrl())||savedScreen(a)!=null){
                        SOCIAL_BACK.remove(a);return;
                    }
                    web.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    web.loadUrl(MAIN_HOME);
                    clearSocialTabHistory(a,web,url,ticket);
                });
            });
        }catch(RuntimeException e){
            SOCIAL_BACK.remove(a);
            return false;
        }
        return true;
    }
    private static void clearSocialTabHistory(Activity a,WebView web,String previous,long ticket){
        MAIN.postDelayed(()->{
            if(a.isDestroyed()||a.isFinishing()||!Long.valueOf(ticket).equals(SOCIAL_BACK.get(a)))return;
            if(!hasConnection(a)||savedScreen(a)!=null){
                SOCIAL_BACK.remove(a);
                return;
            }
            if(MAIN_HOME.equals(web.getUrl())&&web.getProgress()==100){
                web.evaluateJavascript("(function(){return !!document.getElementById('chatList')&&!"+SOCIAL_SECONDARY_TAB+";})()",result->{
                    if(!Long.valueOf(ticket).equals(SOCIAL_BACK.get(a)))return;
                    if("true".equals(result)&&MAIN_HOME.equals(web.getUrl())){
                        web.clearHistory();
                        SOCIAL_BACK.remove(a);
                    }else if(android.os.SystemClock.elapsedRealtime()<ticket)clearSocialTabHistory(a,web,previous,ticket);
                    else SOCIAL_BACK.remove(a);
                });
            }else if((previous.equals(web.getUrl())||MAIN_HOME.equals(web.getUrl()))&&android.os.SystemClock.elapsedRealtime()<ticket)
                clearSocialTabHistory(a,web,previous,ticket);
            else SOCIAL_BACK.remove(a);
        },180L);
    }

    private static boolean bakedFullscreen(Activity a){
        if(!mainActivity(a))return false;
        try {
            Class<?> c=a.getClass();
            java.lang.reflect.Field custom=c.getDeclaredField("customView");
            java.lang.reflect.Field frame=c.getDeclaredField("fullScreenContainer");
            custom.setAccessible(true);frame.setAccessible(true);
            Object v=custom.get(a), f=frame.get(a);
            return v instanceof View&&f instanceof android.widget.FrameLayout&&
                ((View)f).getVisibility()==View.VISIBLE&&((View)v).getParent()==f;
        }catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
    private static boolean dismissBakedFullscreen(Activity a){
        if(!bakedFullscreen(a))return false;
        a.onKeyDown(android.view.KeyEvent.KEYCODE_BACK,new android.view.KeyEvent(
            android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_BACK));
        return true;
    }
    private static boolean canReturnToChats(Activity a){
        if(bakedFullscreen(a))return true;
        if(isAiLanding(a,findWebView(a.getWindow().getDecorView())))return true;
        OfflineScreen stored=savedScreen(a);
        if(stored!=null)return (stored.inThread||isOfflinePane(stored.activeTab))&&stored.authorised();
        WebView web=findWebView(a.getWindow().getDecorView());
        return inOnlineChat(web)||inOwnProfile(a,web)||socialBackScope(a,web);
    }
    private static final java.util.WeakHashMap<Activity,Long> AI_ONLINE_BACK=new java.util.WeakHashMap<>();
    private static final String STABLE_AI_SETTINGS_BACK="(function(){\n const sub=location.hostname==='chat.72virgin.com';\n if(!sub||location.protocol!=='https:'||window.__p72StableAiSettingsBack)return;\n const p=()=>location.pathname.replace(/\\/+$/,'')||'/';\n let nested=null;\n const safePath=x=>typeof x==='string'&&/^\\/(?:c\\/[A-Za-z0-9_-]{1,160}|groups(?:\\/[A-Za-z0-9_-]{1,160})?|temporary|work|notebook(?:\\/[A-Za-z0-9_-]{1,160})?|image(?:\\?id=[A-Za-z0-9_-]{1,160})?)?$/.test(x);\n const safeSection=x=>/^\\/settings(?:\\/(?:account|billing|personalization|general|appearance|usage|voice|keyboard|security|data-controls))?$/.test(x)||x==='/profile'||x==='/profile/edit';\n function withoutRouting(action){\n   if(typeof cgRouteRestoring==='undefined')return false;\n   const previous=cgRouteRestoring;\n   cgRouteRestoring=true;\n   try{action();return true;}finally{cgRouteRestoring=previous;}\n }\n function replace(path,tab){\n   const s=Object.assign({},history.state||{});\n   delete s.cgView;delete s.p72WebSettingsEntry;delete s.p72SettingsParent;delete s.p72Settings;\n   if(tab)s.p72Settings=tab;\n   history.replaceState(s,'',path);\n   document.documentElement.classList.toggle('cg-initial-home',path==='/');\n }\n window.__p72StableAiSettingsBack=()=>{\n   const where=p(),full=document.getElementById('cgFull');\n   const clearing=document.querySelector('[role=\"alertdialog\"][aria-labelledby=\"p72ClearHistoryTitle\"],[role=\"alertdialog\"][aria-label=\"Clear chat history\"]');\n   if(where==='/settings/data-controls'&&clearing&&clearing.getClientRects().length){\n     const cancel=[...clearing.querySelectorAll('button')].find(b=>/^(no|cancel)$/i.test(b.textContent.trim()));\n     if(cancel)cancel.click();\n     else document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));\n     return true;\n   }\n   if(where==='/notebook'&&nested&&nested.path===where){\n     const popup=document.querySelector('#notebookModal.show');\n     if(popup&&typeof window.closeNotebookModal==='function'){window.closeNotebookModal();return true;}\n     if(!withoutRouting(()=>{document.getElementById('noticePopup')?.classList.remove('show');window.cgFullOpen('General');}))return false;\n     nested=null;replace('/settings/general','General');return true;\n   }\n   const dialog=[...document.querySelectorAll('dialog#cgAccountDialog[open],dialog.p72AccountConfirm[open]')].pop();\n   if(dialog&&typeof dialog.close==='function'){dialog.close();return true;}\n   if(!safeSection(where)||!full||full.hidden||full.getClientRects().length===0)return false;\n   if(typeof window.cgFullOpen!=='function'||typeof window.cgFullClose!=='function')return false;\n   const edit=full.querySelector('#cgEditPanel #cgEditCancel');\n   if(where==='/profile/edit'||edit){\n     const declared=(history.state||{}).p72Settings;\n     const title=full.querySelector('.p72AppTop span')?.textContent?.trim();\n     const parent=declared==='Account'||title==='Account'?'Account':'Profile';\n     if(!withoutRouting(()=>{if(edit)edit.click();window.cgFullOpen(parent);}))return false;\n     replace(parent==='Account'?'/settings/account':'/profile',parent);return true;\n   }\n   if(where!=='/settings'){\n     if(nested&&nested.path===where){\n       const parent=nested.parent,tab=nested.tab;nested=null;\n       if(!withoutRouting(()=>window.cgFullOpen(tab)))return false;\n       replace(parent,tab);return true;\n     }\n     nested=null;\n     if(!withoutRouting(()=>window.cgFullOpen('Settings')))return false;\n     replace('/settings','Settings');return true;\n   }\n   let previous=typeof window.cgActivePath==='function'?window.cgActivePath():'';\n   if(!safePath(previous))return false;\n   if(!withoutRouting(()=>window.cgFullClose()))return false;\n   nested=null;replace(previous,'');\n   return true;\n };\n document.addEventListener('click',e=>{\n   if(!e.isTrusted||!e.target||typeof e.target.closest!=='function')return;\n   const b=e.target.closest('#cgFull button');\n   if(!b)return;\n   if(b.matches('.p72AppTop > button[aria-label=\"Back\"]')){\n     if(window.__p72StableAiSettingsBack()){e.preventDefault();e.stopImmediatePropagation();}\n     return;\n   }\n   const where=p(), label=(b.querySelector('span')?.textContent||b.textContent).trim(), code=b.getAttribute('onclick')||'';\n   if(where==='/settings')nested=null;\n   else if(where==='/settings/account'&&label==='Subscription')nested={path:'/settings/billing',parent:where,tab:'Account'};\n   else if(where==='/settings/general'&&(label==='Appearance'||(code.includes('cgFullOpen')&&code.includes('Appearance'))))nested={path:'/settings/appearance',parent:where,tab:'General'};\n   else if(where==='/settings/general'&&code.includes('cgOpenNotebook'))nested={path:'/notebook',parent:where,tab:'General'};\n   else if(where==='/settings/data-controls'&&code.includes('clearHistory')&&typeof window.clearHistory==='function'&&typeof window.p72ConfirmClear==='function'){\n     e.preventDefault();e.stopImmediatePropagation();window.clearHistory();\n   }\n },true);\n})()";
    private static final String AI_ONLINE_SETTINGS_BACK=
        "(function(){"+
        "try {"+
        "var h=location.hostname,p=location.pathname.replace(/\\/+$/,'')||'/';"+
        "if(location.protocol!=='https:'||(h!=='chat.72virgin.com'&&!((h==='72virgin.com'||h==='www.72virgin.com')&&p==='/chat')))return false;"+
        "if(typeof window.p72HandleViewerBack==='function'&&window.p72HandleViewerBack())return true;"+
        "if(typeof window.__p72StableAiSettingsBack==='function'&&window.__p72StableAiSettingsBack())return true;"+
        "var full=document.getElementById('cgFull');"+
        "if(!full||full.hidden||full.getClientRects().length===0)return false;"+
        "var edit=full.querySelector('#cgEditPanel #cgEditCancel');"+
        "if(edit&&edit.getClientRects().length){edit.click();return true;}"+
        "var back=full.querySelector('.p72AppTop > button[aria-label=\"Back\"]');"+
        "if(back&&!back.disabled&&back.getClientRects().length){back.click();return true;}"+
        "if(p!=='/settings'&&typeof cgFullOpen==='function'){cgFullOpen('Settings');return true;}"+
        "if(typeof cgFullClose==='function'){cgFullClose();return true;}"+
        "return false;"+
        "} catch (_) { return false; }"+
        "})()";

    private static boolean handleOnlineAiBack(Activity a,WebView web){
        if(web==null||!isAiLanding(a,web)||AI_OFFLINE.containsKey(a)||
                AiOfflineArchive.hasPanel(a))return false;
        final String url=web.getUrl();
        if(aiSurface(url).isEmpty())return false;
        long now=android.os.SystemClock.elapsedRealtime();
        Long busyUntil=AI_ONLINE_BACK.get(a);
        if(busyUntil!=null&&now<busyUntil)return true;
        final long ticket=now+1200L;
        AI_ONLINE_BACK.put(a,ticket);
        try{
            web.evaluateJavascript(STABLE_AI_SETTINGS_BACK+";\n"+AI_ONLINE_SETTINGS_BACK,result->{
                Long current=AI_ONLINE_BACK.get(a);
                if(current==null||current.longValue()!=ticket)return;
                AI_ONLINE_BACK.remove(a);
                if(a.isDestroyed()||a.isFinishing()||!isAiLanding(a,web))return;
                if("true".equals(result)){
                    // The site's own Back can travel through same-document history asynchronously.
                    AI_ONLINE_BACK.put(a,android.os.SystemClock.elapsedRealtime()+220L);
                }else if(url.equals(web.getUrl())&&!AiOfflineArchive.hasPanel(a)&&!AI_OFFLINE.containsKey(a)){
                    exitAiLanding(a,web);
                }
            });
            return true;
        }catch(Exception e){
            AI_ONLINE_BACK.remove(a);
            return false;
        }
    }


    private static final String GROUP_INFO_BACK=
        "const group=document.getElementById('groupInfoModal');"+
        "if(group&&group.classList.contains('active')){"+
        "if(document.querySelector('.member-action-sheet-overlay')&&typeof closeMemberActionSheet==='function'){closeMemberActionSheet();return true;}"+
        "if(document.querySelector('.all-members-sheet-overlay')&&typeof closeAllMembersSheet==='function'){closeAllMembersSheet();return true;}"+
        "if(document.querySelector('#addMemberModal.active')&&typeof closeAddMemberModal==='function'){closeAddMemberModal();return true;}"+
        "if(typeof closeGroupInfo==='function'){closeGroupInfo();return true;}"+
        "const close=group.querySelector('.profile-close');if(close){close.click();return true;}"+
        "}";
    private static String mainChatTabBackJs;
    private static String mainChatTabBackAsset(Activity a){
        if(mainChatTabBackJs==null){
            try{mainChatTabBackJs=readProfileScript(a,"main_chat_tab_back.js");}
            catch(java.io.IOException ignored){mainChatTabBackJs="";}
        }
        return mainChatTabBackJs;
    }
    private static String feedChildBackJs;
    private static String feedChildBackAsset(Activity a){
        if(feedChildBackJs==null){
            try{feedChildBackJs=readProfileScript(a,"main_feed_child_back.js").trim();}
            catch(java.io.IOException ignored){feedChildBackJs="false";}
        }
        return feedChildBackJs.isEmpty()?"false":feedChildBackJs;
    }
    private static String individualPopupBackJs;
    private static String individualPopupBackAsset(Activity a){
        if(individualPopupBackJs==null){
            try{individualPopupBackJs=readProfileScript(a,"main_individual_popup_back.js").trim();}
            catch(java.io.IOException ignored){individualPopupBackJs="false";}
        }
        return individualPopupBackJs.isEmpty()?"false":individualPopupBackJs;
    }
    private static boolean returnToChats(Activity a){
        if(dismissBakedFullscreen(a))return true;
        OfflineScreen stored=savedScreen(a);
        if(stored!=null&&stored.nativeVideo!=null&&stored.nativeVideo.expanded){stored.nativeVideo.expand(false);return true;}
        WebView main=stored!=null&&stored.inThread?stored.offline:findWebView(a.getWindow().getDecorView());
        if(main!=null&&((stored!=null&&stored.inThread&&stored.authorised())||
                (stored==null&&(inOnlineChat(main)||socialBackScope(a,main))))){
            String expected=main.getUrl();
            final boolean[] complete={false};
            Runnable fallback=()->{
                if(complete[0])return;complete[0]=true;
                if(!a.isFinishing()&&!a.isDestroyed()&&a==active.get()&&
                    java.util.Objects.equals(expected,main.getUrl())&&savedScreen(a)==stored)goBackFromCurrentSurface(a);
            };
            try{
                main.evaluateJavascript("(function(){\n const picker=document.getElementById('attachPopup');if(picker&&picker.classList.contains('active')){var x=picker.querySelector('.close-popup');if(x)x.click();else if(typeof window.closeAttachPopup==='function')window.closeAttachPopup();if(picker.classList.contains('active'))picker.classList.remove('active');return true;}\n if(window.__p72ClosePhotoViewer&&window.__p72ClosePhotoViewer())return true;\n const gallery=document.getElementById('imageGalleryOverlay');if(gallery&&gallery.getClientRects().length&&getComputedStyle(gallery).display!=='none'&&typeof window.closeImageGallery==='function'){window.closeImageGallery();return true;}\n const expand=document.querySelector('#p72MultiPhotoPreview.p72-multiphoto-expanded .p72-multiphoto-expand');if(expand){expand.click();return true;}\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin))return false;\n if(("+feedChildBackAsset(a)+")===true)return true;\n if(("+individualPopupBackAsset(a)+")===true)return true;\n"+GROUP_INFO_BACK+"\n const sidebar=document.getElementById('settingsSidebar');\n if(!sidebar||!sidebar.classList.contains('active'))return false;\n if(typeof window.closeSettings==='function'){window.closeSettings();return true;}\n const button=sidebar.querySelector('.close-btn,[aria-label=\"Close Settings\"]');\n if(button){button.click();return true;}\n return false;\n})()",closed->{
                    if("true".equals(closed))complete[0]=true;else fallback.run();
                });
                MAIN.postDelayed(fallback,830L);
                return true;
            }catch(RuntimeException ignored){}
        }
        return goBackFromCurrentSurface(a);
    }
    private static boolean goBackFromCurrentSurface(Activity a){
        if(AiOfflineArchive.goBackFromSettings(a))return true;
        WebView aiWeb=findWebView(a.getWindow().getDecorView());
        if(handleOnlineAiBack(a,aiWeb))return true;
        if(exitAiLanding(a,aiWeb))return true;
        OfflineScreen stored=savedScreen(a);
        if(stored!=null)return (stored.inThread||isOfflinePane(stored.activeTab))&&stored.open("inbox.html");
        WebView web=findWebView(a.getWindow().getDecorView());
        if(inOwnProfile(a,web)||(isProfileRoute(web)&&android.net.Uri.parse(web.getUrl()).getPath().matches("/me/?"))){
            leaveProfile(a,web);
            return true;
        }
        if(handleOnlineSocialBack(a,web))return true;
        if(!inOnlineChat(web))return false;
        web.evaluateJavascript(mainChatTabBackAsset(a)+
            ";(function(){if(window.__p72ChatTabBack&&window.__p72ChatTabBack.closeThread())return;"+
            "if(typeof closeChat==='function')closeChat();else location.replace('/');})()",null);
        return true;
    }
    private static void installBackHook(Activity a){
        if(!"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return;
        android.view.Window window=a.getWindow();
        android.view.Window.Callback delegate=window.getCallback();
        WeakReference<android.view.Window.Callback> old=BACK_HOOKS.get(a);
        if(delegate==null||(old!=null&&old.get()==delegate))return;
        final boolean[] claimed={false}, fullscreenClaim={false};
        android.view.Window.Callback proxy=(android.view.Window.Callback)java.lang.reflect.Proxy.newProxyInstance(
            VoicePlayerStyler.class.getClassLoader(),new Class<?>[]{android.view.Window.Callback.class},(ignored,method,args)->{
                if("dispatchKeyEvent".equals(method.getName())&&args!=null&&args.length==1&&args[0] instanceof android.view.KeyEvent){
                    android.view.KeyEvent key=(android.view.KeyEvent)args[0];
                    if(key.getKeyCode()==android.view.KeyEvent.KEYCODE_BACK){
                        if(key.getAction()==android.view.KeyEvent.ACTION_DOWN){
                            if(key.getRepeatCount()==0){fullscreenClaim[0]=bakedFullscreen(a);claimed[0]=fullscreenClaim[0]||canReturnToChats(a);}
                            if(claimed[0])return true;
                        }else if(key.getAction()==android.view.KeyEvent.ACTION_UP&&claimed[0]){
                            boolean wasFullscreen=fullscreenClaim[0];fullscreenClaim[0]=false;claimed[0]=false;
                            if(!key.isCanceled()){if(wasFullscreen)dismissBakedFullscreen(a);else returnToChats(a);}
                            return true;
                        }
                    }
                }
                try{return method.invoke(delegate,args);}
                catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
            });
        window.setCallback(proxy);BACK_HOOKS.put(a,new WeakReference<>(proxy));
    }
    @android.annotation.TargetApi(33)
    private static final class GestureBack33 {
        static void update(Activity a,boolean enabled){
            Object previous=MODERN_BACKS.get(a);
            if(enabled&&previous==null){
                WeakReference<Activity> ref=new WeakReference<>(a);
                android.window.OnBackInvokedCallback cb=()->{
                    Activity own=ref.get();
                    if(own!=null&&!returnToChats(own))update(own,false);
                };
                a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb);
                MODERN_BACKS.put(a,cb);
            }else if(!enabled&&previous!=null){
                a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)previous);
                MODERN_BACKS.remove(a);
            }
        }
    }
    private static void updateChatBack(Activity a){
        if(android.os.Build.VERSION.SDK_INT>=33)GestureBack33.update(a,canReturnToChats(a));
    }


    private static final String ORIGINAL_ATTACH_SVG="<svg xmlns=\"http://www.w3.org/2000/svg\" class=\"p72-attach-paperclip\" aria-hidden=\"true\" focusable=\"false\" viewBox=\"0 0 512 512\" width=\"19\" height=\"19\" style=\"display:block;flex-shrink:0;pointer-events:none;color:#fff;visibility:visible\"><path fill=\"currentColor\" d=\"M184.1 512C98.27 512 28 441.8 28 354.1c0-41.93 16.33-81.36 45.98-111l210.8-210.9C306.9 11.03 337.1 0 367.3 0C442.4 0 484 60.87 484 115.6c0 31.18-12.13 60.48-34.18 82.52l-193.6 193.7c-14.43 14.44-34.23 21.66-54.03 21.66c-60.72 0-76.37-54.18-76.37-75.69c0-19.57 7.448-39.13 22.34-54.03l142.4-142.4c5.479-5.481 12.66-8.222 19.83-8.222c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-142.4 142.4c-3.953 3.954-5.93 9.152-5.93 14.35c0 11.71 9.559 20.29 20.29 20.29c5.197 0 10.39-1.981 14.36-5.943l193.6-193.7c11.44-11.45 17.74-26.67 17.74-42.84c0-28.36-21.55-60.03-60.56-60.03c-15.7 0-31.41 5.727-42.86 17.17L113.6 283.6c-19.05 19.06-29.54 44.39-29.54 71.34c0 47.27 35.91 99.93 100.9 99.93c26.13 0 52.28-9.52 71.34-28.57l159.5-159.6c5.479-5.481 12.66-8.221 19.83-8.221c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-159.5 159.6C266.3 495.7 226.9 512 184.1 512z\"/></svg>";
    private static final String ONLINE_ATTACH_ICON="(function(){\n const b=document.getElementById('singleAttachBtn');\n if(!b||b.querySelector('.p72-attach-paperclip'))return;\n const old=b.querySelector('i,svg');\n const slot=document.createElement('span');\n slot.innerHTML=\"<svg xmlns=\\\"http://www.w3.org/2000/svg\\\" class=\\\"p72-attach-paperclip\\\" aria-hidden=\\\"true\\\" focusable=\\\"false\\\" viewBox=\\\"0 0 512 512\\\" width=\\\"19\\\" height=\\\"19\\\" style=\\\"display:block;flex-shrink:0;pointer-events:none;color:#fff;visibility:visible\\\"><path fill=\\\"currentColor\\\" d=\\\"M184.1 512C98.27 512 28 441.8 28 354.1c0-41.93 16.33-81.36 45.98-111l210.8-210.9C306.9 11.03 337.1 0 367.3 0C442.4 0 484 60.87 484 115.6c0 31.18-12.13 60.48-34.18 82.52l-193.6 193.7c-14.43 14.44-34.23 21.66-54.03 21.66c-60.72 0-76.37-54.18-76.37-75.69c0-19.57 7.448-39.13 22.34-54.03l142.4-142.4c5.479-5.481 12.66-8.222 19.83-8.222c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-142.4 142.4c-3.953 3.954-5.93 9.152-5.93 14.35c0 11.71 9.559 20.29 20.29 20.29c5.197 0 10.39-1.981 14.36-5.943l193.6-193.7c11.44-11.45 17.74-26.67 17.74-42.84c0-28.36-21.55-60.03-60.56-60.03c-15.7 0-31.41 5.727-42.86 17.17L113.6 283.6c-19.05 19.06-29.54 44.39-29.54 71.34c0 47.27 35.91 99.93 100.9 99.93c26.13 0 52.28-9.52 71.34-28.57l159.5-159.6c5.479-5.481 12.66-8.221 19.83-8.221c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-159.5 159.6C266.3 495.7 226.9 512 184.1 512z\\\"/></svg>\";\n const icon=slot.firstElementChild;\n if(!icon)return;\n if(old)old.replaceWith(icon);else b.appendChild(icon);\n})()";
    private static final java.util.regex.Pattern ATTACH_BUTTON=java.util.regex.Pattern.compile(
        "(?is)(<(?:button|a)\\b[^>]*\\bid\\s*=\\s*[\"']singleAttachBtn[\"'][^>]*>)(.*?)(</(?:button|a)>)");
    private static String restoreOriginalAttachIcon(String markup){
        java.util.regex.Matcher m=ATTACH_BUTTON.matcher(markup);
        if(!m.find())return markup;
        String inner=m.group(2);
        if(inner.contains("p72-attach-paperclip"))return markup;
        String backup=inner.replaceFirst("(?is)<i\\b[^>]*>.*?</i>|<svg\\b[^>]*>.*?</svg>","");
        String replacement=m.group(1)+ORIGINAL_ATTACH_SVG+backup+m.group(3);
        return m.replaceFirst(java.util.regex.Matcher.quoteReplacement(replacement));
    }

    private static final String OFFLINE_TABS_CSS=".p72-tab-offline{display:flex;flex-direction:column;flex:1;min-height:0;overflow:auto;background:var(--bg-container,#fff);color:var(--text-primary,#15191f);padding:0 0 65px;box-sizing:border-box}\n.p72-tab-offline[hidden]{display:none!important}\n.p72-tab-heading{font-size:1.18rem;margin:0;padding:15px 16px;border-bottom:1px solid var(--border-separator,#eef0f1)}\n.p72-tab-offline .panel-tab-page{height:auto;min-height:0;overflow:visible}\n.p72-tab-offline .p72-offline-head{position:sticky;top:0;z-index:2;flex:0 0 auto}\n.p72-tab-offline .p72-offline-head .tab-header,.p72-tab-offline .feed-header{background:var(--bg-header,linear-gradient(135deg,#ca1262,#a50b50));color:#fff;display:flex;justify-content:space-between;align-items:center;min-height:54px;flex-shrink:0;padding:9px 16px;box-sizing:border-box}\n.p72-tab-offline .p72-offline-head .tab-header h2{color:#fff;display:flex;gap:9px;align-items:center;font-size:1.1rem;font-weight:700;margin:0}\n.p72-tab-offline .p72-offline-head .tab-close-btn,.p72-tab-offline .close-feed{color:white;background:rgba(255,255,255,.15);border:0;border-radius:50%;min-width:32px;height:32px}\n.p72-tab-offline .p72-tab-data .panel-tab-page > .tab-header{display:none}\n.p72-tab-offline .p72-profile-header{display:flex;align-items:center;gap:10px;padding:12px 16px;border-bottom:1px solid var(--border-separator,#eef0f1)}\n.p72-profile-header h1{font-size:1.1rem;font-weight:600;margin:0;flex:1}\n.p72-profile-header button{border:0;background:none;color:inherit;font-size:1.1rem}.p72-tab-offline .p72-profile-header .back-btn{display:flex;align-items:center;padding:.3rem .6rem;border-radius:50%;color:var(--text-primary,#1a1a2e);font-size:1.2rem}.p72-tab-offline .p72-profile-header .header-actions{display:flex;align-items:center;gap:8px;margin-left:auto}.p72-tab-offline .p72-profile-header .dark-mode-btn{padding:4px 6px;color:var(--text-secondary,#666);border-radius:50%}\n.p72-tab-offline .feed-tabs{display:flex;flex-wrap:wrap;gap:4px}\n.p72-tab-offline .feed-tab-btn{color:rgba(255,255,255,.78);background:none;border:0;border-radius:18px;font-weight:600;padding:5px 9px}\n.p72-tab-offline .feed-tab-btn.active{color:#fff;background:rgba(255,255,255,.16)}\n.p72-tab-offline .feed-tab-btn.trending-tab{color:#ffafb2}\n.p72-status-dot{width:9px;height:9px;border-radius:50%;background:var(--success-color,#25cf63)}\n.p72-tab-offline .p72-status-photo-placeholder{font-size:0;color:transparent;display:block;border-radius:50%!important;object-fit:cover;flex:none;width:48px;height:48px;box-sizing:border-box;background-image:linear-gradient(100deg,#edf0f2 18%,#fafbfc 42%,#edf0f2 68%);background-size:220% 100%}\n.p72-tab-offline .my-status-item .p72-status-photo-placeholder,.p72-skeleton-status .p72-sk-row:first-child .p72-sk-avatar{width:56px;height:56px;flex-basis:56px}\n.dark-mode .p72-tab-offline .p72-status-photo-placeholder{background-image:linear-gradient(100deg,#293039 18%,#38434c 42%,#293039 68%)}\n.p72-tab-offline .panel-tab-page .tab-body{height:auto;overflow:visible}\n.p72-tab-caption{margin:10px 16px;font-size:.76rem;color:var(--text-secondary,#626971)}\n.p72-skeleton-list{padding:4px 16px}\n.p72-sk-row{display:flex;gap:12px;align-items:center;min-height:65px;border-bottom:1px solid var(--border-separator,#f1f2f3)}\n.p72-sk-lines{flex:1;display:grid;gap:9px}\n.p72-shimmer{display:block;background:linear-gradient(100deg,#edf0f2 18%,#fafbfc 42%,#edf0f2 68%);background-size:220% 100%;animation:p72-shimmer 1.45s ease-in-out infinite;border-radius:9px;height:10px;width:76%}\n.p72-shimmer.p72-sk-short{width:47%}\n.p72-shimmer.p72-sk-avatar{width:39px;height:39px;flex:0 0 39px;border-radius:50%}\n.p72-skeleton-feed .p72-sk-row{min-height:105px}\n.p72-skeleton-profile .p72-sk-row:first-child{min-height:110px}\n.dark-mode .p72-shimmer{background:linear-gradient(100deg,#293039 18%,#38434c 42%,#293039 68%);background-size:220% 100%}\n@keyframes p72-shimmer{from{background-position:100% 0}to{background-position:-115% 0}}\n@media(prefers-reduced-motion:reduce){.p72-shimmer{animation:none}}\n.p72-feed-card,.p72-me-card{margin:12px 14px;padding:13px 15px;border:1px solid var(--border-separator,#e9edef);border-radius:12px}\n.p72-feed-card p{white-space:pre-wrap;overflow-wrap:anywhere;margin:.6em 0}\n.p72-feed-card small,.p72-me-card p{color:var(--text-secondary,#626971)}\n.p72-me-card img{width:60px;height:60px;border-radius:50%;object-fit:cover}\n.p72-me-card .p72-tab-heading{padding:10px 0 6px;border:0}";
    private static final String OFFLINE_TABS_SCRIPT="(function(){\n const panel=document.getElementById('chatListPanel');\n const nav=document.getElementById('bottomNav');\n if(panel)for(const gear of panel.querySelectorAll('.header-actions .settings-btn,.header-actions [title=\"Settings\"],.header-actions [aria-label=\"Settings\"]')){\n   gear.setAttribute('aria-label','Settings');\n   if(gear.tagName==='A')gear.href='/settings';\n   gear.addEventListener('click',e=>{e.preventDefault();location.href='/settings';});\n }\n const modeButtons=[...document.querySelectorAll('#darkModeToggle,#profileDarkModeToggle,.dark-mode-btn[title*=\"Dark\"]')];\n const sun=\"M256 159.1c-53.02 0-95.1 42.98-95.1 95.1S202.1 351.1 256 351.1s95.1-42.98 95.1-95.1S309 159.1 256 159.1zM509.3 347L446.1 255.1l63.15-91.01c6.332-9.125 1.104-21.74-9.826-23.72l-109-19.7l-19.7-109c-1.975-10.93-14.59-16.16-23.72-9.824L256 65.89L164.1 2.736c-9.125-6.332-21.74-1.107-23.72 9.824L121.6 121.6L12.56 141.3C1.633 143.2-3.596 155.9 2.736 164.1L65.89 256l-63.15 91.01c-6.332 9.125-1.105 21.74 9.824 23.72l109 19.7l19.7 109c1.975 10.93 14.59 16.16 23.72 9.824L256 446.1l91.01 63.15c9.127 6.334 21.75 1.107 23.72-9.822l19.7-109l109-19.7C510.4 368.8 515.6 356.1 509.3 347zM256 383.1c-70.69 0-127.1-57.31-127.1-127.1c0-70.69 57.31-127.1 127.1-127.1s127.1 57.3 127.1 127.1C383.1 326.7 326.7 383.1 256 383.1z\";\n const moon=\"M32 256c0-123.8 100.3-224 223.8-224c11.36 0 29.7 1.668 40.9 3.746c9.616 1.777 11.75 14.63 3.279 19.44C245 86.5 211.2 144.6 211.2 207.8c0 109.7 99.71 193 208.3 172.3c9.561-1.805 16.28 9.324 10.11 16.95C387.9 448.6 324.8 480 255.8 480C132.1 480 32 379.6 32 256z\";\n function paintMode(dark){\n   document.documentElement.classList.toggle('dark-mode',dark);\n   document.body.classList.toggle('dark-mode',dark);\n   document.documentElement.style.backgroundColor=dark?'#1a1a1a':'#f0f2f5';\n   document.documentElement.style.colorScheme=dark?'dark':'light';\n   for(const button of modeButtons){\n     button.setAttribute('role','button');button.setAttribute('aria-label','Toggle Dark Mode');button.title='Toggle Dark Mode';\n     button.setAttribute('aria-pressed',String(dark));\n     const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');\n     svg.setAttribute('viewBox','0 0 512 512');svg.setAttribute('aria-hidden','true');svg.setAttribute('data-static-icon','');\n     svg.style.cssText='width:1em;height:1em;display:inline-block;vertical-align:-.125em';\n     const path=document.createElementNS(svg.namespaceURI,'path');path.setAttribute('d',dark?sun:moon);path.setAttribute('fill','currentColor');svg.append(path);\n     button.textContent='';button.append(svg);\n   }\n }\n if(modeButtons.length){\n   paintMode(document.documentElement.classList.contains('dark-mode'));\n   for(const button of modeButtons)button.addEventListener('click',e=>{\n     e.preventDefault();\n     const dark=!document.documentElement.classList.contains('dark-mode');\n     try{window.VirginOfflineOutbox.setTheme(dark);}catch(_){}\n     paintMode(dark);\n   });\n }\n if(!panel)return;\n if(document.body.getAttribute('data-p72-offline-tab')==='settings'){\n   panel.setAttribute('aria-hidden','true');\n   const back=()=>{location.href='/inbox';};\n   for(const button of document.querySelectorAll('#p72OfflineSettingsClose,#p72OfflineSettingsOverlay'))\n     button.addEventListener('click',e=>{e.preventDefault();back();});\n   return;\n }\n if(!nav)return;\n const keys={chats:'Chats',status:'Status',calls:'Calls',notifications:'Notifications',feed:'Feed',profile:'Me'};\n const raw=document.body.getAttribute('data-p72-offline-tab')||'chats';\n const active=Object.prototype.hasOwnProperty.call(keys,raw)?raw:'chats';\n for(const node of nav.querySelectorAll('[data-tab]')){\n   const key=node.getAttribute('data-tab');\n   if(!Object.prototype.hasOwnProperty.call(keys,key))continue;\n   node.classList.toggle('active',key===active);\n   if(key===active)node.setAttribute('aria-current','page');else node.removeAttribute('aria-current');\n   const route=key==='chats'?'/inbox':'/tab/'+key;\n   if(node.tagName==='A')node.href=route;\n   node.addEventListener('click',e=>{e.preventDefault();if(key!==active)location.href=route;});\n }\n if(active==='chats')return;\n const view=document.querySelector('#p72OfflineTab');\n if(!view)return;\n const hide=panel.querySelector('#mainPanelContent');\n if(hide&&!hide.contains(nav)){\n   // Replace the inbox in its own flex wrapper instead of adding a second row below it.\n   hide.parentNode.insertBefore(view,hide);\n   hide.style.setProperty('display','none','important');\n }else{\n   if(!panel.contains(view))panel.insertBefore(view,panel.contains(nav)&&nav.parentNode===panel?nav:null);\n   for(const el of panel.querySelectorAll('#chatList,.chat-list-header,.search-container,.archive-btn')){\n     if(!el.contains(nav))el.style.setProperty('display','none','important');\n   }\n }\n const head=view.querySelector('.p72-offline-head');\n const captured=view.querySelector('.p72-tab-data .panel-tab-page > .tab-header');\n if(head&&captured){\n   const defaultClose=head.querySelector('.tab-close-btn');\n   if(defaultClose&&!captured.querySelector('.tab-close-btn'))captured.append(defaultClose);\n   head.textContent='';head.append(captured);\n }\n const headerIcon=view.querySelector('.p72-header-tab-icon');\n if(headerIcon){\n   const icon=nav.querySelector('[data-tab=\"'+active+'\"] svg,[data-tab=\"'+active+'\"] i');\n   if(icon)headerIcon.append(icon.cloneNode(true));\n }\n const ownName=view.querySelector('.p72-me-card .p72-tab-heading');\n const profileTitle=view.querySelector('.p72-profile-header h1');\n if(ownName&&profileTitle)profileTitle.textContent=ownName.textContent+\"'s Profile\";\n const back=view.querySelector('.tab-close-btn,.close-feed,.p72-profile-back');\n if(back){\n   back.setAttribute('aria-label',active==='profile'?'Back to Chats':'Close '+keys[active]);\n   back.addEventListener('click',e=>{e.preventDefault();location.href='/inbox';});\n }\n for(const n of view.querySelectorAll('button')){\n   if(n===back||modeButtons.includes(n))continue;\n   n.setAttribute('aria-disabled','true');n.tabIndex=-1;\n   n.addEventListener('click',e=>e.preventDefault());\n }\n for(const img of view.querySelectorAll('.my-status-item .status-avatar,.status-list-item img')){\n   const placeholder=()=>{\n     img.removeAttribute('src');img.alt='';img.classList.add('p72-shimmer','p72-status-photo-placeholder');\n   };\n   if(!img.hasAttribute('src'))placeholder();\n   else img.addEventListener('error',placeholder,{once:true});\n }\n view.hidden=false;\n})()";
    private static boolean isOfflineTab(String tab){
        return tab!=null&&tab.matches("status|calls|notifications|feed|profile");
    }

    private static boolean isOfflinePane(String pane){
        return "settings".equals(pane)||isOfflineTab(pane);
    }

    private static final String OFFLINE_SETTINGS_CSS=
        "#p72OfflineSettingsOverlay{position:fixed;top:0;right:0;bottom:0;left:0;inset:0;background:rgba(0,0,0,.5);z-index:99999}"+
        "#p72OfflineSettings{position:fixed;top:0;right:0;bottom:0;left:auto;inset:0 0 0 auto;width:420px;max-width:90%;height:100%;height:100dvh;"+
        "background:var(--bg-container,#fff);color:var(--text-primary,#16181c);z-index:999999;display:flex;flex-direction:column;overflow:hidden;"+
        "box-shadow:-4px 0 20px rgba(0,0,0,.12);transition:none}"+
        "#p72OfflineSettings .settings-sidebar-header{background:var(--bg-header,linear-gradient(135deg,#ca1262,#a50b50));"+
        "display:flex;align-items:center;gap:.8rem;min-height:80px;box-sizing:border-box;flex:none;padding:1.5rem 1.5rem 1rem}"+
        "#p72OfflineSettings .settings-sidebar-header h2{color:white;font-size:1.3rem;margin:0;font-weight:600}"+
        "#p72OfflineSettingsClose{background:rgba(255,255,255,.15);border:0;color:white;font-size:1.2rem;border-radius:50%;width:38px;height:38px}"+
        "#p72OfflineSettings .settings-sidebar-body{flex:1;min-height:0;overflow:auto;padding:.5rem 0}"+
        "#p72OfflineSettings .p72-sk-avatar{width:32px;height:32px;flex-basis:32px;border-radius:10px}"+
        "@media(max-width:768px){#p72OfflineSettings{width:100%;max-width:100%}}";

    private static String offlineSettingsPane(){
        StringBuilder p=new StringBuilder("<div id=\"p72OfflineSettingsOverlay\" class=\"settings-sidebar-overlay active\"></div>"+
            "<section id=\"p72OfflineSettings\" class=\"settings-sidebar active\" role=\"dialog\" aria-modal=\"true\" aria-labelledby=\"p72OfflineSettingsTitle\">"+
            "<header class=\"settings-sidebar-header\"><button id=\"p72OfflineSettingsClose\" type=\"button\" class=\"close-btn\" aria-label=\"Close Settings\">×</button>"+
            "<h2 id=\"p72OfflineSettingsTitle\">Settings</h2></header><div class=\"settings-sidebar-body\">"+
            "<div role=\"img\" aria-label=\"Waiting for internet\" class=\"p72-skeleton-list p72-skeleton-settings\">");
        for(int j=0;j<7;j++)p.append("<div class=\"p72-sk-row\"><span class=\"p72-shimmer p72-sk-avatar\"></span><span class=\"p72-sk-lines\"><i class=\"p72-shimmer\"></i><i class=\"p72-shimmer p72-sk-short\"></i></span></div>");
        return p.append("</div></div></section>").toString();
    }

    private static String offlineTabPane(String tab,String storedHeading){
        String title="profile".equals(tab)?"Me":tab.substring(0,1).toUpperCase(java.util.Locale.ROOT)+tab.substring(1);
        final String close="<button type=\"button\" class=\"tab-close-btn\" aria-label=\"Close\">×</button>";
        String heading;
        if("feed".equals(tab)){
            heading=storedHeading.isEmpty()
                ?"<div class=\"feed-header\"><div class=\"feed-tabs\"><button class=\"feed-tab-btn active\">For You</button><button class=\"feed-tab-btn\">Following</button><button class=\"feed-tab-btn trending-tab\">Trending</button></div><button type=\"button\" class=\"close-feed\">×</button></div>"
                :storedHeading;
        }else if("profile".equals(tab)){
            heading="<div class=\"profile-header p72-profile-header\"><button type=\"button\" class=\"p72-profile-back back-btn\" aria-label=\"Back to Chats\"><svg viewBox=\"0 0 448 512\" aria-hidden=\"true\" data-static-icon=\"\" style=\"width:1em;height:1em;display:block\"><path fill=\"currentColor\" d=\"M447.1 256C447.1 273.7 433.7 288 416 288H109.3l105.4 105.4c12.5 12.5 12.5 32.75 0 45.25C208.4 444.9 200.2 448 192 448s-16.38-3.125-22.62-9.375l-160-160c-12.5-12.5-12.5-32.75 0-45.25l160-160c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L109.3 224H416C433.7 224 447.1 238.3 447.1 256z\"></path></svg></button><h1>My Profile</h1><div class=\"header-actions\"><button type=\"button\" id=\"profileDarkModeToggle\" class=\"dark-mode-btn\" title=\"Toggle Dark Mode\" aria-label=\"Toggle Dark Mode\"></button></div></div>";
        }else{
            String icon="status".equals(tab)?"<i aria-hidden=\"true\" class=\"p72-status-dot\"></i>":
                "<span aria-hidden=\"true\" class=\"p72-header-tab-icon\"></span>";
            heading=storedHeading.isEmpty()
                ?"<div class=\"tab-header\"><h2>"+icon+title+"</h2>"+close+"</div>"
                :storedHeading;
        }
        StringBuilder pane=new StringBuilder("<section id=\"p72OfflineTab\" class=\"p72-tab-offline\" hidden><div class=\"p72-offline-head panel-tab-page active\">");
        pane.append(heading).append("</div>");
        pane.append("<div role=\"img\" aria-label=\"Waiting for internet\" class=\"p72-skeleton-list p72-skeleton-").append(tab).append("\">");
        for(int j=0;j<6;j++)pane.append("<div class=\"p72-sk-row\"><span class=\"p72-shimmer p72-sk-avatar\"></span><span class=\"p72-sk-lines\"><i class=\"p72-shimmer\"></i><i class=\"p72-shimmer p72-sk-short\"></i></span></div>");
        pane.append("</div>");
        return pane.append("</section>").toString();
    }

    // Older saved style sheets can lack the standalone Profile page palette.
    private static final String OFFLINE_DARK_PALETTE=
        "body.dark-mode{--bg-container:#121212;--bg-chat:#1e1e1e;--bg-header:#0a0a0a;"+
        "--text-primary:#e0e0e0;--text-secondary:#999;--border-separator:#333;--border-input:#404040;"+
        "--bg-message-user:#00695c;--bg-message-ai:#2d2d2d;--nav-inactive-color:#666;color:#e0e0e0}"+
        "body.dark-mode .p72-tab-offline{background:var(--bg-container);color:var(--text-primary)}"+
        "body.dark-mode .p72-profile-header,body.dark-mode #p72OfflineSettings{background:#121212;color:#e0e0e0;border-color:#333}"+
        "body.dark-mode .bottom-nav{background:#1a1a1a!important;border-top-color:#333!important}"+
        "body.dark-mode .chat-list-panel,body.dark-mode .chat-search{background:#1a1a1a}"+
        "body.dark-mode .chat-list-header,body.dark-mode .chat-window-header,body.dark-mode #p72OfflineSettings .settings-sidebar-header{background:#0a0a0a}"+
        "body.dark-mode .chat-container{background-color:#1e1e1e}";

    private static final String OFFLINE_SINGLE_CHAT_SHORTCUT="(function(){\n const root=document.querySelector('#chatListPanel .chat-list-header .header-actions');\n if(!root)return;\n const slots=[...root.querySelectorAll('.article-header-btn')];\n const keep=slots.find(n=>n.hasAttribute('data-p72-ai-shortcut'))||slots.find(n=>/^(chat|open salaamgpt)$/i.test(n.title||n.getAttribute('aria-label')||''));if(!keep)return;\n for(const n of slots)if(n!==keep)n.remove();\n keep.hidden=false;keep.style.setProperty('color','#fff','important');\n keep.style.setProperty('background','rgba(255,255,255,.1)','important');\n})()";
    private static final String OFFLINE_INBOX_CONTROLS="(function(){\n const host=document.getElementById('chatContainer')||document.getElementById('chatWindow');\n if(!host||host.dataset.p72MediaFold)return;\n host.dataset.p72MediaFold='1';\n const direct=':scope > img[alt=\"Image\"],:scope > img[data-p72-chat-photo-size],:scope > img[onclick*=\"openLightbox\"],:scope > .p72-album-grid,:scope > .video-wrapper,:scope > video';\n const ignore='.sending,.uploading,.deleted,.moderated,.voice-message,.system,.system-message,.p72-album-tail';\n const folded=new Set();\n const svg=(paths)=>'<svg class=\"p72-fold-icon\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\">'+paths+'</svg>';\n const arrow=svg('<path d=\"m6 14 6-6 6 6\"/>');\n const mediaIcons={\n   Photo:svg('<rect x=\"3\" y=\"4\" width=\"18\" height=\"16\" rx=\"3\"/><circle cx=\"9\" cy=\"9\" r=\"1.5\"/><path d=\"m3 16 5-4 4 4 4-5 5 5\"/>'),\n   Photos:svg('<rect x=\"5\" y=\"6\" width=\"16\" height=\"14\" rx=\"3\"/><path d=\"M3 16V6a2 2 0 0 1 2-2h12M5 16l4-3 3 3 4-4 5 4\"/>'),\n   Video:svg('<rect x=\"3\" y=\"5\" width=\"18\" height=\"14\" rx=\"3\"/><path d=\"m10 9 5 3-5 3z\"/>'),\n   Media:svg('<rect x=\"3\" y=\"4\" width=\"18\" height=\"16\" rx=\"3\"/><path d=\"m10 9 5 3-5 3z\"/>')\n };\n function key(row){\n   const scope=document.body.dataset.p72OutboxChat;\n   const id=row.dataset.msgId;\n   return scope&&id?JSON.stringify([scope,id,row.dataset.senderId||'']):'';\n }\n function sync(row,animate){\n   if(!row.matches('#messagesContainer > .message')||!host.contains(row))return;\n   const media=row.querySelectorAll(direct), time=row.querySelector(':scope > .msg-time');\n   let toggle=time?.querySelector(':scope > .p72-fold-toggle'), chip=row.querySelector(':scope > .p72-fold-chip');\n   if(!time||!media.length||row.matches(ignore)){\n      if(toggle)toggle.remove();\n      if(chip)chip.remove();\n      if(row.classList.contains('p72-media-folded'))row.classList.remove('p72-media-folded','p72-fold-animate');return;\n   }\n   const videos=[...media].some(e=>e.matches('video,.video-wrapper'));\n   const photos=[...media].some(e=>e.matches('img,.p72-album-grid'));\n   const label=videos&&photos?'Media':videos?'Video':row.querySelector(':scope > .p72-album-grid')?'Photos':'Photo';\n   if(!toggle){\n      toggle=document.createElement('button');toggle.type='button';toggle.className='p72-fold-toggle';toggle.innerHTML=arrow;\n      time.append(toggle);\n   }\n   if(!chip){\n      chip=document.createElement('button');chip.type='button';chip.className='p72-fold-chip';\n      row.insertBefore(chip,media[0]);\n   }\n   if(chip.dataset.kind!==label){\n      chip.dataset.kind=label;\n      chip.innerHTML=mediaIcons[label]+'<span>'+label+' collapsed</span>';\n      chip.setAttribute('aria-label','Expand '+label.toLowerCase());\n   }\n   const k=key(row);\n   if(k&&row.dataset.p72Folded===undefined){\n      row.dataset.p72Folded=row.classList.contains('p72-media-folded')?'1':'0';\n      if(row.dataset.p72Folded==='1')folded.add(k);\n   }\n   const closed=k?folded.has(k):row.dataset.p72Folded==='1';\n   row.classList.toggle('p72-media-folded',closed);\n   if(!closed||animate)row.classList.toggle('p72-fold-animate',!!animate&&closed);\n   const action=(closed?'Expand ':'Collapse ')+label.toLowerCase();\n   if(toggle.getAttribute('aria-label')!==action){\n      toggle.title=action;toggle.setAttribute('aria-label',action);toggle.setAttribute('aria-expanded',String(!closed));\n   }\n }\n host.addEventListener('click',event=>{\n   const button=event.target.closest?.('.p72-fold-toggle,.p72-fold-chip');\n   const row=button?.closest('#messagesContainer > .message');\n   if(!row||row.matches(ignore)||row.closest('#chatWindow')?.classList.contains('selection-mode'))return;\n   event.preventDefault();event.stopImmediatePropagation();\n   const closed=!row.classList.contains('p72-media-folded'),k=key(row);\n   if(k){\n      if(closed){folded.add(k);if(folded.size>512)folded.delete(folded.values().next().value);}\n      else folded.delete(k);\n   }\n   row.dataset.p72Folded=closed?'1':'0';\n   if(closed)row.querySelectorAll(':scope > .video-wrapper video,:scope > video').forEach(v=>v.pause());\n   sync(row,closed); if(closed)row.dispatchEvent(new CustomEvent('p72-offline-folded'));\n   if(button.classList.contains('p72-fold-chip'))row.querySelector('.p72-fold-toggle')?.focus({preventScroll:true});\n },true);\n new MutationObserver(records=>{\n   const rows=new Set();\n   function collect(n){\n      if(n.nodeType!==1)return;\n      const row=n.closest('#messagesContainer > .message');\n      if(row)rows.add(row);\n      else n.querySelectorAll('#messagesContainer > .message').forEach(r=>rows.add(r));\n   }\n   for(const m of records){\n      if(m.type==='attributes'){if(m.target.matches('#messagesContainer > .message'))rows.add(m.target);continue;}\n      if(m.target.nodeType===1&&!m.target.closest('.p72-fold-toggle,.p72-fold-chip')){\n         if(m.target.closest('#messagesContainer > .message'))collect(m.target);\n         m.addedNodes.forEach(collect);\n      }\n   }\n   rows.forEach(row=>sync(row,false));\n }).observe(host,{childList:true,subtree:true,attributes:true,attributeFilter:['class']});\n host.querySelectorAll('#messagesContainer > .message').forEach(row=>sync(row,false));\n})();\n\n(function(){\n const host=window.VirginOfflineOutbox,chat=document.body.dataset.p72OutboxChat, stack=document.getElementById('messagesContainer');\n if(!host||!chat||!stack)return;\n const players=new Map(), nativeControls=new Map();\n window.__p72RecordingState=function(state){\n   const row=String(state||'').split(',');\n   nativeControls.forEach((paint,id)=>paint(row[0]===id?row:[]));\n };\n let touchTimer=0, interacting=false;\n function updateHold(){\n   const playing=[...stack.querySelectorAll('video,audio')].some(x=>!x.paused&&!x.ended);\n   try{host.holdOfflineMedia(chat,playing||interacting||!!document.fullscreenElement);}catch(_){}\n }\n window.__p72HoldOfflineMedia=updateHold;\n document.addEventListener('fullscreenchange',updateHold);\n for(const event of ['play','pause','ended','error'])stack.addEventListener(event,updateHold,true);\n stack.addEventListener('click',e=>{\n   if(!e.target.closest('.p72-fold-toggle,.p72-fold-chip,.voice-message-bubble,.video-wrapper'))return;\n   interacting=true;clearTimeout(touchTimer);updateHold();\n   touchTimer=setTimeout(()=>{interacting=false;updateHold();},1300);\n },true);\n const formatTime=ms=>{\n   const seconds=Math.floor(Math.max(0,Number(ms)||0)/1000);\n   return Math.floor(seconds/60)+':'+String(seconds%60).padStart(2,'0');\n };\n for(const bubble of stack.querySelectorAll('[data-p72-offline-voice]')){\n   const id=bubble.getAttribute('data-p72-offline-voice');\n   if(!/^[1-9][0-9]{0,19}$/.test(id))continue;\n   let button=bubble.querySelector('.play-pause-btn');\n   if(!button){\n     button=document.createElement('button');button.type='button';button.className='play-pause-btn';\n     const inner=document.createElement('div');inner.className='voice-bubble-inner';inner.append(button);bubble.append(inner);\n   }\n   const render=state=>{button.textContent=state?'\u2161':'\u25b6';button.title=state?'Pause recording':'Play recording';button.setAttribute('aria-label',button.title);};\n   render(false);\n   let clock=bubble.querySelector('.voice-time'), defaultTime=clock?.textContent.trim()||'';\n   bubble.querySelectorAll('img.v29-voice-avatar,img.voice-avatar,img.voice-sender-avatar,img.call-recording-avatar,img[alt=\"Voice sender profile\" i]').forEach(pic=>{\n     // Offline snapshots carry the measured width and height as inline styles.\n     // Keep the original visual size, not an oval caused by mixed grid/min sizes.\n     const size=Math.max(28,Math.min(64,parseFloat(pic.style.width)||36))+'px';\n     for(const [prop,val] of Object.entries({width:size,height:size,'min-width':size,'max-width':size,'min-height':size,'max-height':size,'border-radius':'50%','clip-path':'circle(50%)','box-sizing':'border-box','object-fit':'cover','object-position':'center',transform:'none','flex-shrink':'0'}))\n       pic.style.setProperty(prop,val,'important');\n     if(pic.parentElement?.classList.contains('voice-bubble-inner')){\n       pic.style.setProperty('grid-column','1','important');\n       pic.style.setProperty('grid-row','1 / span 2','important');\n     }\n   });\n   const paintClock=(elapsed,total,active)=>{\n     if(total>0&&!defaultTime)defaultTime=formatTime(total);\n     if(!clock&&total>0){\n       const inner=bubble.querySelector('.voice-bubble-inner');\n       if(!inner)return;\n       clock=document.createElement('span');clock.className='voice-time';inner.append(clock);\n     }\n     const elapsedLabel=active?formatTime(Math.min(elapsed,total>0?total:elapsed)):defaultTime;\n     if(clock&&clock.textContent!==elapsedLabel)clock.textContent=elapsedLabel;\n   };\n   if(!host.hasSavedAudio(chat,id)){\n     button.disabled=true;button.title='Recording was not saved before going offline';\n     button.setAttribute('aria-label',button.title);continue;\n   }\n   if(typeof host.toggleNativeRecording==='function'){\n     const wave=bubble.querySelector('.voice-waveform'),progress=bubble.querySelector('.wave-progress-overlay');\n     nativeControls.set(id,row=>{\n       const playing=row[1]==='playing';\n       const elapsed=Math.max(0,Number(row[2])||0),total=Math.max(0,Number(row[3])||0);\n       paintClock(elapsed,total,playing||row[1]==='paused');\n       if(button.getAttribute('aria-label')!==(playing?'Pause recording':'Play recording'))render(playing);\n       if(progress){\n         const width=(+row[3]>0?Math.min(100,Math.round(100*+row[2]/+row[3])):0)+'%';\n         if(progress.style.width!==width)progress.style.width=width;\n       }\n     });\n     button.addEventListener('click',event=>{\n       event.preventDefault();event.stopPropagation();\n       for(const x of players.values())x.pause();\n       try{host.toggleNativeRecording(chat,id);}catch(_){}\n     });\n     if(wave)wave.addEventListener('click',e=>{\n       const b=wave.getBoundingClientRect();if(b.width>0)try{host.seekNativeRecording(chat,id,(e.clientX-b.left)/b.width);}catch(_){}\n     });\n\n     continue;\n   }\n   const player=document.createElement('audio');\n   player.preload='none';player.hidden=true;player.src='/watched-audio/'+id;\n   bubble.append(player);players.set(id,player);\n   button.addEventListener('click',event=>{\n     event.preventDefault();event.stopPropagation();\n     if(!player.paused){player.pause();return;}\n     for(const x of players.values())if(x!==player)x.pause();\n     player.play().catch(()=>{render(false);updateHold();});\n   });\n   const progress=bubble.querySelector('.wave-progress-overlay'),wave=bubble.querySelector('.voice-waveform');\n   const paintPlayer=()=>paintClock(player.currentTime*1000,player.duration*1000,!player.ended&&!player.error&&(!player.paused||player.currentTime>0));\n   player.addEventListener('playing',()=>{render(true);paintPlayer();});\n   for(const event of ['pause','ended','error'])player.addEventListener(event,()=>{render(false);paintPlayer();});\n   player.addEventListener('timeupdate',()=>{if(progress&&player.duration>0)progress.style.width=(100*player.currentTime/player.duration)+'%';paintPlayer();});\n   player.addEventListener('seeked',paintPlayer);\n   if(wave)wave.addEventListener('click',e=>{\n     if(!(player.duration>0))return;\n     const b=wave.getBoundingClientRect();\n     if(b.width>0)player.currentTime=Math.max(0,Math.min(1,(e.clientX-b.left)/b.width))*player.duration;\n   });\n }\n if(nativeControls.size){\n   const pull=()=>{try{window.__p72RecordingState(host.nativeRecordingState(chat));}catch(_){}};\n   pull();setInterval(pull,500);\n }\n})();\n";
    private static final String OFFLINE_INBOX_STYLE="#messagesContainer>.message .p72-fold-toggle{appearance:none;display:inline-grid;place-items:center;width:32px;height:28px;min-width:32px;padding:0;margin:0 2px;border:0;border-radius:10px;vertical-align:middle;cursor:pointer;color:var(--text-secondary,#596972);background:transparent}\n#messagesContainer>.message .p72-fold-toggle:focus-visible,#messagesContainer>.message>.p72-fold-chip:focus-visible{outline:2px solid currentColor;outline-offset:-2px}\n#messagesContainer>.message .p72-fold-toggle:hover{background:#7f8f991e}\n#messagesContainer>.p72-media-folded>img[alt=\"Image\"],#messagesContainer>.p72-media-folded>img[data-p72-chat-photo-size],#messagesContainer>.p72-media-folded>img[onclick*=\"openLightbox\"],#messagesContainer>.p72-media-folded>.video-wrapper,#messagesContainer>.p72-media-folded>.p72-album-grid,#messagesContainer>.p72-media-folded>video{display:none!important}\n#messagesContainer>.message>.p72-fold-chip{display:none}\n#messagesContainer>.p72-media-folded>.p72-fold-chip{appearance:none;display:flex;align-items:center;gap:8px;width:max-content;max-width:100%;min-height:34px;padding:4px 10px;margin:2px 0;border-radius:11px;border:1px solid #84939c36;background:#84939c19;color:var(--text-primary,#202730);font:inherit;font-size:.78rem;font-weight:600;cursor:pointer}\n#messagesContainer .p72-fold-icon{display:block;width:16px;height:16px;flex:none;transition:transform .18s ease;pointer-events:none}\n#messagesContainer .p72-fold-toggle[aria-expanded=\"false\"] .p72-fold-icon{transform:rotate(180deg)}\n#messagesContainer>.p72-media-folded.p72-fold-animate>.p72-fold-chip{animation:p72FoldEnter .2s ease-out both}\n@keyframes p72FoldEnter{from{opacity:.15;transform:translateY(3px) scale(.96)}to{opacity:1;transform:none}}\n@media(prefers-reduced-motion:reduce){#messagesContainer .p72-fold-icon{transition:none}#messagesContainer>.p72-media-folded.p72-fold-animate>.p72-fold-chip{animation:none}}\n";
    private static String originalDocument(String css,String markup,boolean dark,String outboxChat,String tab,String tabHeading,String recentInbox,org.json.JSONObject recentThread,String badgeScript,String countGuard){
        if(css.isEmpty()||markup.isEmpty())return "";
        String nonce=java.util.UUID.randomUUID().toString().replace("-","");
        boolean compose=OfflineOutbox.chatOk(outboxChat);
        return "<!doctype html><html"+(dark?" class=\"dark-mode\"":"")+"><head><meta charset=\"utf-8\">"
            +"<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">"
            +"<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data: https://offline.72virgin.invalid; media-src https://offline.72virgin.invalid blob:; connect-src https://offline.72virgin.invalid; font-src data:; base-uri 'none'; form-action 'none'; frame-src 'none'; script-src 'nonce-"+nonce+"'\">"
            +"<style>"+css+(compose?OFFLINE_VOICE_CSS+CHAT_COMPOSER_CENTER+APK_CONTACT_ACTION_SPACING:"")+OFFLINE_INBOX_STYLE+OFFLINE_TABS_CSS+OFFLINE_DARK_PALETTE+("settings".equals(tab)?OFFLINE_SETTINGS_CSS:"")+"\n[data-static-icon]::before{content:none!important}.verified-badge-small i.fa-check:not([data-static-icon])::before,.verified-badge-large i.fa-check:not([data-static-icon])::before{content:'✓'!important;font-family:Arial,sans-serif!important;font-weight:900;color:#fff}.verified-badge-small [data-static-icon],.verified-badge-large [data-static-icon]{color:#fff!important}img[data-offline-avatar]:not([src]),img.v29-voice-avatar:not([src]){background:#edf1f4;color:transparent;font-size:0}</style></head><body"+(dark?" class=\"dark-mode\"":"")+(isOfflinePane(tab)?" data-p72-offline-tab=\""+tab+"\"":"")+(compose?" data-p72-outbox-chat=\""+outboxChat+"\"":"")+"><div class=\"container\"><div class=\"app-body\">"
            +restoreOriginalAttachIcon(markup)+"</div></div>"+("settings".equals(tab)?offlineSettingsPane():isOfflineTab(tab)?offlineTabPane(tab,tabHeading):"")
            +(!countGuard.isEmpty()?"<script nonce=\""+nonce+"\">"+countGuard+"</script>":"")
            +(!compose&&!badgeScript.isEmpty()?"<script nonce=\""+nonce+"\">"+badgeScript+"</script>":"")
            +(compose?OUTBOX_CHROME:"")+"<script nonce=\""+nonce+"\">"+OFFLINE_TABS_SCRIPT+";\n"+OriginalAvatarArchive.RENDER+";\n"+OFFLINE_SINGLE_CHAT_SHORTCUT+";\n"+RECENT_CONFIRMED_RENDER+localScriptValue(recentInbox)+","+localScriptValue(recentThread==null?"null":recentThread.toString())+");</script>"+(compose?"<script nonce=\""+nonce+"\">"+OUTBOX_ROWS+"\n"+OUTBOX_COMPOSER+";\n"+OFFLINE_PLAYED_MEDIA+";\n"+CHAT_PHOTO_VIEWER+";\n"+OFFLINE_INBOX_CONTROLS+"</script>":"")
            +(compose?"<script nonce=\""+nonce+"\">(function(){var sc=document.querySelector('#chatWindow #chatContainer,#chatWindow .chat-container');"+
                "if(!sc)return;try{sc.scrollTo({top:sc.scrollHeight,behavior:'instant'});}catch(e){sc.scrollTop=sc.scrollHeight;}})();</script>":"")
            +"</body></html>";
    }

    private static final String RECENT_CONFIRMED_INSTALL="(function(token,installSender){\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||!document.getElementById('chatWindow'))return false;\n if(!window.__p72RecentConfirmed)window.__p72RecentConfirmed={queue:[],port:null,token:'',asked:0,wrapped:false};\n const state=window.__p72RecentConfirmed;\n if(!state.senderCredits){\n   state.senderCredits=new Map();state.senderSequence=0;\n   state.senderRequest=packet=>new Promise(resolve=>{\n     if(!state.port){resolve(false);return;}\n     const seq=String(++state.senderSequence);\n     let alarm;\n     state.senderCredits.set(seq,ok=>{clearTimeout(alarm);resolve(ok);});\n     alarm=setTimeout(()=>{state.senderCredits.delete(seq);resolve(false);},5800);\n     try{state.port.postMessage(JSON.stringify({senderStage:seq,packet}));}\n     catch(_){clearTimeout(alarm);state.senderCredits.delete(seq);resolve(false);}\n   });\n }\n if(typeof installSender==='function')installSender(state.senderRequest);\n const route=()=>new URLSearchParams(location.search).get('chat')||'';\n const format=s=>/^[A-Za-z0-9_-]{1,100}$/.test(s||'')&&s!=='0';\n const flush=()=>{\n   if(!state.port)return;\n   while(state.queue.length){try{state.port.postMessage(JSON.stringify(state.queue[0]));state.queue.shift();}catch(_){state.port=null;break;}}\n };\n if(!state.wrapped){\n   const append=window.appendSentMessage;\n   if(typeof append!=='function')return false;\n   state.wrapped=true;\n   window.addEventListener('message',e=>{\n     if(e.data!==state.token||!e.ports||e.ports.length!==1)return;\n     state.port=e.ports[0];\n     state.port.onmessage=event=>{\n       try{\n         const ack=JSON.parse(event.data);\n         const credit=state.senderCredits&&state.senderCredits.get(String(ack.senderStage));\n         if(credit){state.senderCredits.delete(String(ack.senderStage));credit(ack.ok===true);}\n       }catch(_){}\n     };\n     flush();\n   });\n   const replace=window.replaceUploadBubbleWithMessage;\n   if(typeof replace==='function')window.replaceUploadBubbleWithMessage=function(tempId,html,extra){\n     const chat=route(),id=String(extra&&extra.msgId||'');\n     const output=replace.apply(this,arguments);\n     if(!format(chat)||route()!==chat||!/^([1-9][0-9]{0,19})$/.test(id))return output;\n     const row=document.querySelector('#messagesContainer .message.sent[data-msg-id=\"'+id+'\"]');\n     if(!row||row.dataset.optimistic==='1'||row.getAttribute('data-receiver-id')!==chat||\n       (typeof currentUserId!=='undefined'&&row.getAttribute('data-sender-id')!==String(currentUserId)))return output;\n     const media=row.querySelector('.video-wrapper video,img.image-attachment')||[...row.children].find(n=>n.tagName==='IMG');\n     if(!media)return output;\n     let url='';\n     try{\n       const u=new URL(media.currentSrc||media.getAttribute('src')||(media.querySelector('source')||{}).src||'',location.href);\n       if(u.origin===location.origin&&/^\\/uploads\\/[A-Za-z0-9_./-]+$/.test(u.pathname)&&!u.pathname.includes('..')&&!u.search&&!u.hash)url=u.href;\n     }catch(_){}\n     if(!url)return output;\n     const kind=media.tagName==='VIDEO'?'video':'image';\n     if(kind==='video'&&window.__p72SenderStage)window.__p72SenderStage.confirmed(tempId,\n        {chat,id,url,poster:extra&&extra.videoThumb,visiblePoster:media.getAttribute('poster')});\n     const title=document.querySelector('#chatHeaderName .chat-name-text,#chatHeaderName');\n     const name=(title&&title.textContent||'').trim().slice(0,100);\n     const emit=refresh=>{\n       if(route()!==chat||!row.isConnected)return;\n       state.queue.push({media:true,chat,msg:id,kind,url,name,text:kind==='image'?'Photo':'Video',refresh});\n       if(state.queue.length>12)state.queue.shift();\n       flush();\n     };\n     emit(false);\n     if(kind==='image'&&!media.complete)media.addEventListener('load',()=>emit(true),{once:true});\n     return output;\n   };\n   window.appendSentMessage=function(text,image,video,thumb,reply,serverId){\n     const id=String(serverId||''),chat=route();\n     const output=append.apply(this,arguments);\n     if(!format(chat)||route()!==chat||!/^([1-9][0-9]{0,19})$/.test(id))return output;\n     const box=document.getElementById('messagesContainer'),header=document.getElementById('chatWindowHeader'),thread=document.getElementById('chatWindow');\n     if(!box||!header||!thread||!thread.classList.contains('active'))return output;\n     const row=box.querySelector('.message.sent[data-msg-id=\"'+id+'\"]');\n     if(!row||row.dataset.optimistic==='1'||row.getAttribute('data-receiver-id')!==chat||\n       (typeof currentUserId!=='undefined'&&row.getAttribute('data-sender-id')!==String(currentUserId)))return output;\n     const marked=header.dataset.p72HeaderChat||box.dataset.p72Chat||String(window._phpRenderedChatId||'');\n     if(marked&&marked!==chat)return output;\n     if(typeof isChatCleared==='function'&&isChatCleared(chat))return output;\n     if(video&&window.__p72SenderStage){\n       const player=row.querySelector('.video-wrapper video');\n       if(player)window.__p72SenderStage.confirmed(null,{chat,id,url:player.currentSrc||\n          player.getAttribute('src')||(player.querySelector('source')||{}).src||video,\n          poster:thumb,visiblePoster:player.getAttribute('poster')});\n     }\n     const title=header.querySelector('#chatHeaderName .chat-name-text,#chatHeaderName');\n     const titleText=title&&title.querySelector('.chat-name-text')||title;\n     const name=(titleText&&titleText.textContent||'').trim().slice(0,100);\n     if(!name||name==='Chat')return output;\n     const body=row.querySelector('.msg-text');\n     const preview=(body&&body.textContent||String(text||'')).trim()||(image?'Photo':video?'Video':'Message');\n     state.queue.push({chat,msg:id,name,text:preview.slice(0,4000)});\n     if(state.queue.length>12)state.queue.shift();\n     flush();\n     return output;\n   };\n }\n if(state.port||Date.now()-state.asked<1400)return false;\n state.token=token;state.asked=Date.now();return true;\n})(";
    private static final String RECENT_CONFIRMED_RENDER="(function(inbox,recent){\n if(inbox&&inbox.length){\n   const rows=document.getElementById('chatList');\n   if(rows){\n     const existing=new Set([...rows.querySelectorAll('.chat-item[data-id]')].map(n=>n.getAttribute('data-id')));\n     for(const row of [...inbox].reverse()){\n       if(existing.has(row.chat)||!/^[A-Za-z0-9_-]{1,100}$/.test(row.chat))continue;\n       const a=document.createElement('a');a.className='chat-item';a.href='/thread/'+row.chat;\n       a.setAttribute('data-id',row.chat);a.setAttribute('role','button');a.style.textDecoration='none';\n       const avatar=document.createElement('div');avatar.className='avatar';avatar.setAttribute('aria-hidden','true');\n       avatar.style.cssText='border-radius:50%;background:var(--bg-chat,#eef1f3);color:var(--text-secondary,#666)';\n       avatar.textContent=(row.name||'').trim().substring(0,1).toUpperCase();a.append(avatar);\n       const info=document.createElement('div');info.className='chat-info';a.append(info);\n       const meta=document.createElement('div');meta.className='chat-meta';info.append(meta);\n       const name=document.createElement('div');name.className='name';name.textContent=row.name;meta.append(name);\n       const time=document.createElement('span');time.className='time';\n       time.textContent=new Date(row.at).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'});meta.append(time);\n       const last=document.createElement('div');last.className='last-msg';last.textContent=row.text;info.append(last);\n       rows.prepend(a);existing.add(row.chat);\n     }\n     if(existing.size)for(const el of rows.querySelectorAll('.empty-chat-state,.no-chats,.no-chats-message'))el.remove();\n   }\n }\n if(recent&&String(recent.chat)===document.body.getAttribute('data-p72-outbox-chat')){\n   const box=document.getElementById('messagesContainer');\n   if(!box||!/^[1-9][0-9]{0,19}$/.test(recent.msg)||box.querySelector('.message[data-msg-id=\"'+recent.msg+'\"]'))return;\n   const row=document.createElement('div');row.className='message sent';row.dataset.msgId=recent.msg;\n   const body=document.createElement('span');body.className='msg-text';body.style.whiteSpace='pre-wrap';body.textContent=recent.text;row.append(body);\n   const time=document.createElement('span');time.className='msg-time';time.textContent=new Date(recent.at).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'})+' ✓';row.append(time);\n   box.append(row);\n   for(const el of box.querySelectorAll('.empty-chat-state'))el.remove();\n }\n})(";
    private static final java.util.WeakHashMap<Activity,OfflineCutover> RECENT_CUTOVERS=new java.util.WeakHashMap<>();
    private static final class OfflineCutover {boolean draining=true;}
    private static final java.util.WeakHashMap<WebView,android.webkit.WebMessagePort> RECENT_PORTS=new java.util.WeakHashMap<>();
    private static boolean ownsMainDocument(String url){
        return url!=null&&(url.startsWith("https://72virgin.com/")||url.startsWith("https://www.72virgin.com/"))&&aiSurface(url).isEmpty();
    }
    private static void refreshAfterReceipt(Activity a,WebView w,String owner){
        if(!owner.equals(cacheOwner(a))||a.isFinishing()||a.isDestroyed())return;
        captureVisibleContent(a,w,true);
        OfflineScreen screen=savedScreen(a);
        if(screen!=null&&!hasConnection(a)&&!screen.inThread&&"chats".equals(screen.activeTab))screen.open("inbox.html");
    }
    @android.annotation.TargetApi(23)
    private static void openRecentPort(Activity a,WebView w,String owner,String expected,String token){
        try{
            android.webkit.WebMessagePort[] ports=w.createWebMessageChannel();
            android.webkit.WebMessagePort past=RECENT_PORTS.put(w,ports[0]);
            if(past!=null)try{past.close();}catch(RuntimeException ignored){}
            ports[0].setWebMessageCallback(new android.webkit.WebMessagePort.WebMessageCallback(){
                @Override public void onMessage(android.webkit.WebMessagePort port,android.webkit.WebMessage msg){
                    String value=msg.getData();
                    boolean sender=SenderVideoStage.isPacket(value);
                    if(value==null||(!sender&&value.length()>12000)||RECENT_PORTS.get(w)!=port||!ownsMainDocument(w.getUrl())||
                       !owner.equals(cacheOwner(a))||a.isDestroyed()||a.isFinishing())return;
                    try{
                        org.json.JSONObject item=new org.json.JSONObject(value);
                        if(sender){
                            final String chat=onlineThreadId(w.getUrl());
                            final org.json.JSONObject packet=item.optJSONObject("packet");
                            final String op=packet==null?"":packet.optString("op");
                            SenderVideoStage.receive(a,owner,chat,item,(seq,ok)->MAIN.post(()->{
                                if(RECENT_PORTS.get(w)!=port||!owner.equals(cacheOwner(a))||a.isDestroyed()||a.isFinishing())return;
                                try{port.postMessage(new android.webkit.WebMessage(new org.json.JSONObject()
                                    .put("senderStage",seq).put("ok",ok).toString()));}
                                catch(Exception ignored){}
                                if(ok&&("stageBind".equals(op)||"stageEnd".equals(op))){
                                    OfflineScreen shown=savedScreen(a);
                                    if(shown!=null&&shown.authorised()&&chat.equals(shown.composeChat))
                                        shown.offline.evaluateJavascript("window.__p72RefreshSavedVideos&&window.__p72RefreshSavedVideos()",null);
                                }
                            }));
                            return;
                        }
                        if(item.optBoolean("media")){
                            if(!item.optString("chat").equals(android.net.Uri.parse(w.getUrl()).getQueryParameter("chat")))return;
                            if(!item.optBoolean("refresh")){
                                RecentChatJournal.record(a,owner,item);
                                if(hasConnection(a))PlayedVideoArchive.remember(a,owner,item.optString("chat"),item.optString("msg"),item.optString("kind"),item.optString("url"));
                            }
                            if(hasConnection(a))captureVisibleContent(a,w,true);
                        }else if(RecentChatJournal.record(a,owner,item))refreshAfterReceipt(a,w,owner);
                    }catch(org.json.JSONException ignored){}
                }
            },MAIN);
            android.net.Uri origin=android.net.Uri.parse("https://"+android.net.Uri.parse(expected).getHost());
            w.postWebMessage(new android.webkit.WebMessage(token,new android.webkit.WebMessagePort[]{ports[1]}),origin);
        }catch(Exception ignored){}
    }
    private static String senderStageInstall;
    private static void installRecentWatch(Activity a,WebView w,String owner){
        String expected=w==null?null:w.getUrl();
        if(!ownsMainDocument(expected)||!OfflineOutbox.ownerOk(owner))return;
        String token="p72-recent:"+java.util.UUID.randomUUID();
        try{
            if(senderStageInstall==null){
                try{senderStageInstall=readProfileScript(a,"sender_stage.js").trim();}
                catch(java.io.IOException ignored){senderStageInstall="null";}
            }
            w.evaluateJavascript(RECENT_CONFIRMED_INSTALL+org.json.JSONObject.quote(token)+","+senderStageInstall+")",ready->{
                if(!"true".equals(ready)||android.os.Build.VERSION.SDK_INT<23||a.isFinishing()||a.isDestroyed()||
                   !expected.equals(w.getUrl())||!owner.equals(cacheOwner(a)))return;
                openRecentPort(a,w,owner,expected,token);
            });
        }catch(RuntimeException ignored){}
    }
    private static boolean keepFirstThreadBeforeOffline(Activity a,WebView w){
        if(!inOnlineChat(w)||savedScreen(a)!=null||hasConnection(a))return false;
        OfflineCutover old=RECENT_CUTOVERS.get(a);
        if(old!=null)return old.draining;
        final String owner=cacheOwner(a),expected=w.getUrl();
        if(!OfflineOutbox.ownerOk(owner)||!ownsMainDocument(expected))return false;
        final OfflineCutover cut=new OfflineCutover();
        RECENT_CUTOVERS.put(a,cut);
        Runnable show=()->{
            if(RECENT_CUTOVERS.get(a)!=cut||!cut.draining)return;
            cut.draining=false;
            if(active.get()==a&&!hasConnection(a)&&!a.isDestroyed()&&!a.isFinishing())showOfflineAtLaunch(a);
        };
        MAIN.postDelayed(show,825L);
        try{
            w.evaluateJavascript("(function(){var s=window.__p72RecentConfirmed;return s?s.queue.splice(0,12):[];})()",result->{
                if(RECENT_CUTOVERS.get(a)!=cut||a.isDestroyed()||a.isFinishing()||!expected.equals(w.getUrl())||!owner.equals(cacheOwner(a)))return;
                if(result!=null&&result.length()<75000)try{
                    org.json.JSONArray received=new org.json.JSONArray(result);
                    for(int i=0;i<Math.min(12,received.length());i++)RecentChatJournal.record(a,owner,received.optJSONObject(i));
                }catch(org.json.JSONException ignored){}
                captureVisibleContent(a,w,true,show);
            });
        }catch(RuntimeException e){captureVisibleContent(a,w,true,show);}
        return true;
    }
    private static String localScriptValue(String data){return data.replace("<","\\u003c");}

    private static void captureVisibleContent(Activity a,WebView w){captureVisibleContent(a,w,false);}
    private static void captureVisibleContent(Activity a,WebView w,boolean force){captureVisibleContent(a,w,force,null);}
    private static void captureVisibleContent(Activity a,WebView w,boolean force,Runnable done){
        if(w==null||(!force&&(!hasConnection(a)||ORIGINAL_BUSY.containsKey(w)))){if(done!=null)done.run();return;}
        String owner=cacheOwner(a),url=w.getUrl();
        if(owner==null||!ownsMainDocument(url)){if(done!=null)done.run();return;}
        long now=android.os.SystemClock.elapsedRealtime();
        Long last=ORIGINAL_LAST.get(w);
        if(!force&&last!=null&&url.equals(ORIGINAL_URL.get(w))&&now-last<4800){if(done!=null)done.run();return;}
        ORIGINAL_LAST.put(w,now);ORIGINAL_URL.put(w,url);ORIGINAL_BUSY.put(w,Boolean.TRUE);
        try{
            String script="(function(){const __p72Hints="+recentSnapshotTimes(a,owner).toString()+
                ";const __p72Freeze="+(!hasConnection(a))+";return "+ORIGINAL_CAPTURE+";})()";
            w.evaluateJavascript(script,result->{
                ORIGINAL_BUSY.remove(w);
                try{
                if(result==null||result.length()>2300000||a.isDestroyed()||a.isFinishing()||
                   (!force&&!hasConnection(a))||!url.equals(w.getUrl())||!owner.equals(cacheOwner(a)))return;
                try{
                    Object decoded=new org.json.JSONTokener(result).nextValue();
                    if(!(decoded instanceof String))return;
                    org.json.JSONObject page=new org.json.JSONObject((String)decoded);
                    String css=page.optString("css","");
                    String inbox=page.optString("inbox",""),thread=page.optString("thread","");
                    if(hasConnection(a)){
                        cacheAvatarPixels(a,w,owner,url,page.optJSONArray("avatars"),page.optDouble("vw",0));
                        fetchMissingAvatars(a,owner,page.optJSONArray("avatarAssets"));
                        android.content.Context app=a.getApplicationContext();
                        OriginalAvatarArchive.offer(app,owner,page.optJSONArray("originalAvatars"),()->owner.equals(cacheOwner(app)));
                    }
                    if(!inbox.contains("id=\"chatList\"")||css.isEmpty())return;
                    rememberVerifiedLivePane(a,w);
                    saveSnapshot(a,owner,"site.css",css);
                    saveSnapshot(a,owner,"inbox.html",(page.optBoolean("dark")?"D":"L")+inbox);
                    org.json.JSONObject tabs=page.optJSONObject("tabs");
                    if(tabs!=null)for(String tab:new String[]{"status","calls","notifications","feed"}){
                        String header=tabs.optString(tab+"Heading","");
                        if(!header.isEmpty()&&header.length()<=16000)
                            saveSnapshot(a,owner,"tab-"+tab+"-heading.html",header);
                    }
                    if(tabs!=null)for(String tab:new String[]{"status","calls","notifications","feed","profile"}){
                        String data=tabs.optString(tab,"");
                        if(!data.isEmpty()&&data.length()<=120000)
                            saveSnapshot(a,owner,"tab-"+tab+".html",data);
                    }
                    String key=page.optString("key","");
                    if(key.matches("[A-Za-z0-9_-]{1,100}")&&thread.contains("id=\"messagesContainer\"")){
                       saveSnapshot(a,owner,"thread-"+key+".html",(page.optBoolean("dark")?"D":"L")+thread);
                       limitFiles(a,owner,"thread-",18);
                       org.json.JSONObject lastReceipt=RecentChatJournal.row(a,owner,key);
                       if(lastReceipt!=null&&inbox.contains("data-id=\""+key+"\"")&&
                          thread.contains("data-msg-id=\""+lastReceipt.optString("msg")+"\""))
                           RecentChatJournal.remove(a,owner,key,lastReceipt.optString("msg"));
                    }
                    String extra=page.optString("prefetched",""),extraKey=page.optString("prefetchKey","");
                    if(extraKey.matches("[A-Za-z0-9_-]{1,100}")&&extra.contains("id=\"messagesContainer\"")){
                        saveSnapshot(a,owner,"prefetched-"+extraKey+".html",(page.optBoolean("dark")?"D":"L")+extra);
                        limitFiles(a,owner,"prefetched-",24);
                    }
                    org.json.JSONArray cleared=page.optJSONArray("cleared");
                    if(cleared!=null)for(int i=0;i<Math.min(24,cleared.length());i++){
                        String k=cleared.optString(i,"");
                        if(k.matches("[A-Za-z0-9_-]{1,100}")){
                            RecentChatJournal.remove(a,owner,k,null);
                            new android.util.AtomicFile(new java.io.File(snapshotDir(a,owner),"thread-"+k+".html")).delete();
                            new android.util.AtomicFile(new java.io.File(snapshotDir(a,owner),"prefetched-"+k+".html")).delete();
                        }
                    }
                }catch(Exception e){android.util.Log.w("72VirginOffline","Original chat snapshot was not saved",e);}
                }finally{if(done!=null)done.run();}
            });
        }catch(Exception e){ORIGINAL_BUSY.remove(w);if(done!=null)done.run();}
    }
    private static android.widget.TextView offlineText(Activity a,String value,int size){
        android.widget.TextView view=new android.widget.TextView(a);
        view.setText(value);view.setTextColor(android.graphics.Color.rgb(23,32,48));view.setTextSize(size);
        return view;
    }
    private static final class OfflineScreen {
        final Activity activity;
        final String owner,css;
        final WebView original,offline;
        final android.view.ViewGroup parent;
        final android.widget.FrameLayout frame;
        final android.view.ViewGroup.LayoutParams layout;
        final boolean wrapped;
        final int originalAccessibility;
        View.OnLayoutChangeListener alignment;
        android.graphics.drawable.BitmapDrawable cutoverFrame;
        View cutoverDecor;
        boolean inThread, staged;
        long presentation;
        String initialScroll="";
        final String sourceRoute;
        String activeTab="chats";
        volatile String composeChat="";
        volatile boolean offlineMediaActive, nativeRecordingActive;
        boolean restoringPosition;
        android.media.MediaPlayer nativeRecording;
        String nativeRecordingId="";
        boolean recordedAudioProgress;
        volatile String nativeRecordingState="";
        final Runnable nativeRecordingTick=new Runnable(){
            @Override public void run(){
                if(nativeRecording==null||!authorised()||savedScreen(activity)!=OfflineScreen.this||!offline.isShown()||offline.getWindowVisibility()!=View.VISIBLE){
                    stopNativeRecording();return;
                }
                try{
                    boolean playing=nativeRecording.isPlaying();
                    int position=nativeRecording.getCurrentPosition();
                    recordingState(playing?"playing":"paused",position,nativeRecording.getDuration());
                    if(playing&&!recordedAudioProgress&&position>=250){
                        recordedAudioProgress=true;
                        android.util.Log.i("72VirginVoice","Original cached recording advanced in Android audio output");
                    }
                    if(playing)MAIN.postDelayed(this,180L);
                }catch(RuntimeException ignored){stopNativeRecording();}
            }
        };
        void recordingState(String state,int position,int duration){
            final String previous=nativeRecordingState;
            nativeRecordingActive="playing".equals(state)||"loading".equals(state);
            nativeRecordingState=nativeRecordingId+","+state+","+position+","+duration;
            if(!previous.startsWith(nativeRecordingId+","+state+","))notifyRecordingState();
        }
        void stopNativeRecording(){
            MAIN.removeCallbacks(nativeRecordingTick);
            android.media.MediaPlayer p=nativeRecording;
            nativeRecording=null;nativeRecordingId="";nativeRecordingState="";nativeRecordingActive=false;recordedAudioProgress=false;
            if(p!=null){
                try{p.release();}catch(RuntimeException ignored){}
                notifyRecordingState();
            }
        }
        void notifyRecordingState(){
            if(!authorised()||savedScreen(activity)!=this||staged||!offline.isShown())return;
            String state=org.json.JSONObject.quote(nativeRecordingState);
            offline.evaluateJavascript("if(window.__p72RecordingState)window.__p72RecordingState("+state+");",null);
        }
        void toggleNativeRecording(String chat,String id){
            if(!authorised()||savedScreen(activity)!=this||staged||!chat.equals(composeChat)||!activity.hasWindowFocus()){
                android.util.Log.i("72VirginVoice","Saved recording rejected outside visible offline conversation");
                return;
            }
            android.util.Log.i("72VirginVoice","Saved recording tap reached Android player");
            if(nativeRecording!=null&&id.equals(nativeRecordingId)){
                if(nativeRecordingState.contains(",loading,"))return;
                try{
                    if(nativeRecording.isPlaying()){
                        nativeRecording.pause();
                        MAIN.removeCallbacks(nativeRecordingTick);
                        recordingState("paused",nativeRecording.getCurrentPosition(),nativeRecording.getDuration());
                    }else{nativeRecording.start();nativeRecordingTick.run();}
                }catch(RuntimeException ignored){stopNativeRecording();}
                return;
            }
            stopNativeRecording();
            android.media.MediaPlayer player=new android.media.MediaPlayer();
            nativeRecording=player;nativeRecordingId=id;
            recordingState("loading",0,0);
            try{
                player.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
                if(!PlayedVideoArchive.attachOriginalRecording(activity,owner,chat,id,player)){
                    stopNativeRecording();return;
                }
                player.setOnPreparedListener(p->{
                    if(p!=nativeRecording)return;
                    if(!authorised()||savedScreen(activity)!=this||!chat.equals(composeChat)||!activity.hasWindowFocus()){
                        stopNativeRecording();return;
                    }
                    try{p.start();nativeRecordingTick.run();}
                    catch(RuntimeException ignored){stopNativeRecording();}
                });
                player.setOnCompletionListener(p->{if(p==nativeRecording)stopNativeRecording();});
                player.setOnErrorListener((p,what,extra)->{
                    android.util.Log.w("72VirginVoice","Saved recording decode error "+what+"/"+extra);
                    if(p==nativeRecording)stopNativeRecording();return true;
                });
                player.prepareAsync();
            }catch(Exception e){android.util.Log.w("72VirginVoice","Saved recording preparation failed: "+e.getClass().getSimpleName());stopNativeRecording();}
        }
        InlineVideo nativeVideo;
        volatile boolean nativeVideoActive;
        void closeNativeVideo(){closeNativeVideo(false);}
        void closeNativeVideo(boolean failed){
            InlineVideo video=nativeVideo;
            nativeVideo=null;nativeVideoActive=false;
            if(video==null)return;
            video.release();
            if(authorised()&&savedScreen(activity)==this&&offline.isShown()){
                String id=org.json.JSONObject.quote(video.id);
                offline.evaluateJavascript("window.__p72InlineVideoClosed&&window.__p72InlineVideoClosed("+id+");",null);
                if(failed)android.widget.Toast.makeText(activity,"Saved video could not be played.",android.widget.Toast.LENGTH_SHORT).show();
            }
        }
        void openNativeVideo(String chat,String id,int resume,double[] bounds){
            if(!authorised()||savedScreen(activity)!=this||staged||!chat.equals(composeChat)||!offline.isShown())return;
            closeNativeVideo();
            stopNativeRecording();
            InlineVideo video=new InlineVideo(id,chat,resume);
            nativeVideo=video;nativeVideoActive=true;
            try{
                if(!PlayedVideoArchive.attachOriginalVideo(activity,owner,chat,id,video.player)){closeNativeVideo(true);return;}
                frame.addView(video.clip,new android.widget.FrameLayout.LayoutParams(1,1));
                video.position(bounds);
                MAIN.postDelayed(video.timeout,9000L);
            }catch(Exception ex){closeNativeVideo(true);}
        }
        final class InlineVideo implements android.view.TextureView.SurfaceTextureListener {
            final String id,chat;
            final int resume;
            final android.media.MediaPlayer player=new android.media.MediaPlayer();
            final android.widget.FrameLayout clip=new android.widget.FrameLayout(activity), card=new android.widget.FrameLayout(activity);
            final android.view.TextureView texture=new android.view.TextureView(activity);
            final android.widget.LinearLayout bar=new android.widget.LinearLayout(activity);
            final android.widget.TextView clock=new android.widget.TextView(activity),play,full,more;
            final android.widget.SeekBar seek=new android.widget.SeekBar(activity);
            final Runnable timeout=()->{if(nativeVideo==this)closeNativeVideo(true);};
            android.view.Surface surface;
            boolean prepared,rendering,dragging,expanded;
            boolean muted;
            int videoWidth,videoHeight;
            double[] lastBounds;
            InlineVideo(String id,String chat,int resume){
                this.id=id;this.chat=chat;this.resume=resume;
                clip.setClipChildren(true);clip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
                background.setColor(android.graphics.Color.BLACK);background.setCornerRadius(dp(activity,12));
                card.setBackground(background);card.setClipToOutline(true);card.setClipChildren(true);
                clip.addView(card,new android.widget.FrameLayout.LayoutParams(1,1));
                card.addView(texture,new android.widget.FrameLayout.LayoutParams(-1,-1,android.view.Gravity.CENTER));
                texture.setSurfaceTextureListener(this);
                bar.setVisibility(View.INVISIBLE);bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
                android.graphics.drawable.GradientDrawable shade=new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x08000000,0xdd000000});
                bar.setBackground(shade);
                card.addView(bar,new android.widget.FrameLayout.LayoutParams(-1,dp(activity,39),android.view.Gravity.BOTTOM));
                play=button("▶","Play",v->toggle());
                clock.setTextColor(-1);clock.setTextSize(10);clock.setText("0:00");clock.setSingleLine(true);
                bar.addView(clock,new android.widget.LinearLayout.LayoutParams(-2,-2));
                seek.setPadding(dp(activity,4),0,dp(activity,4),0);seek.setContentDescription("Video position");
                bar.addView(seek,new android.widget.LinearLayout.LayoutParams(0,-1,1f));
                full=button("⛶","Full screen",v->expand(!expanded));
                more=button("⋮","Video options",v->menu());
                clip.setAlpha(0f);
                seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
                    public void onStartTrackingTouch(android.widget.SeekBar value){dragging=true;}
                    public void onProgressChanged(android.widget.SeekBar value,int pos,boolean user){if(user)clock.setText(time(pos));}
                    public void onStopTrackingTouch(android.widget.SeekBar value){
                        dragging=false;if(prepared&&nativeVideo==InlineVideo.this)try{player.seekTo(value.getProgress());}catch(RuntimeException ignored){}
                    }
                });
                player.setOnVideoSizeChangedListener((p,w,h)->{
                    if(nativeVideo!=this||w<1||h<1)return;videoWidth=w;videoHeight=h;fitTexture();
                });
                card.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitTexture());
                player.setOnErrorListener((p,what,extra)->{
                    android.util.Log.w("72VirginVideo","Inline decoder error "+what+"/"+extra);
                    if(nativeVideo==this)closeNativeVideo(true);
                    return true;
                });
                player.setOnPreparedListener(p->{
                    if(nativeVideo!=this||!authorised()||!chat.equals(composeChat)||active.get()!=activity){if(nativeVideo==this)closeNativeVideo();return;}
                    try{
                        prepared=true;seek.setMax(p.getDuration());
                        if(resume>0&&resume<p.getDuration())p.seekTo(resume);
                        p.start();paint();MAIN.post(tick);
                    }catch(RuntimeException ex){closeNativeVideo(true);}
                });
                player.setOnInfoListener((p,what,extra)->{
                    if(what==android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START&&nativeVideo==this){
                        rendering=true;bar.setVisibility(View.VISIBLE);if(lastBounds!=null)position(lastBounds);
                        MAIN.removeCallbacks(timeout);
                        offline.evaluateJavascript("window.__p72InlineVideoReady&&window.__p72InlineVideoReady("+
                            org.json.JSONObject.quote(id)+");",null);
                        android.util.Log.i("72VirginVideo","Offline video rendered inline from private storage");
                    }
                    return false;
                });
                player.setOnCompletionListener(p->{if(nativeVideo==this){nativeVideoActive=false;paint();}});
            }
            final Runnable tick=new Runnable(){
                @Override public void run(){
                    if(nativeVideo!=InlineVideo.this)return;
                    if(!authorised()||!chat.equals(composeChat)||active.get()!=activity){closeNativeVideo();return;}
                    if(prepared){paint();MAIN.postDelayed(this,260L);}
                }
            };
            String time(int ms){int seconds=Math.max(0,ms)/1000;return (seconds/60)+":"+String.format(java.util.Locale.ROOT,"%02d",seconds%60);}
            android.widget.TextView button(String glyph,String label,View.OnClickListener listener){
                android.widget.TextView result=new android.widget.TextView(activity);
                result.setText(glyph);result.setGravity(android.view.Gravity.CENTER);result.setTextSize(17f);result.setTextColor(-1);
                result.setContentDescription(label);result.setOnClickListener(listener);
                bar.addView(result,new android.widget.LinearLayout.LayoutParams(dp(activity,32),-1));return result;
            }
            void paint(){
                if(!prepared)return;
                try{
                    boolean playing=player.isPlaying();
                    play.setText(playing?"Ⅱ":"▶");play.setContentDescription(playing?"Pause":"Play");
                    if(!dragging){int p=player.getCurrentPosition();clock.setText(time(p));seek.setProgress(p);}
                }catch(RuntimeException ignored){}
            }
            void toggle(){
                if(!prepared||nativeVideo!=this)return;
                try{if(player.isPlaying()){player.pause();nativeVideoActive=false;}else{player.start();nativeVideoActive=true;}paint();}
                catch(RuntimeException ignored){closeNativeVideo(true);}
            }
            void menu(){
                android.widget.PopupMenu choices=new android.widget.PopupMenu(activity,more);
                choices.getMenu().add(0,1,0,"Download");choices.getMenu().add(0,2,1,muted?"Unmute":"Mute");
                choices.setOnMenuItemClickListener(i->{
                    if(nativeVideo!=this||!authorised()||!chat.equals(composeChat))return false;
                    if(i.getItemId()==1){
                        PlayedVideoArchive.exportCachedVideo(activity,owner,chat,id,
                            message->{if(authorised())android.widget.Toast.makeText(activity,message,android.widget.Toast.LENGTH_SHORT).show();});
                        return true;
                    }
                    if(i.getItemId()==2){muted=!muted;try{player.setVolume(muted?0f:1f,muted?0f:1f);}catch(RuntimeException ignored){}return true;}
                    return false;
                });
                choices.show();
            }
            void expand(boolean value){
                expanded=value;full.setContentDescription(value?"Exit full screen":"Full screen");
                if(lastBounds!=null)position(lastBounds);
            }
            void fitTexture(){
                int w=card.getWidth(),h=card.getHeight();
                if(w<1||h<1||videoWidth<1||videoHeight<1)return;
                double scale=Math.min((double)w/videoWidth,(double)h/videoHeight);
                int x=Math.max(1,(int)Math.round(videoWidth*scale)),y=Math.max(1,(int)Math.round(videoHeight*scale));
                ViewGroup.LayoutParams lp=texture.getLayoutParams();
                if(lp.width!=x||lp.height!=y)texture.setLayoutParams(new android.widget.FrameLayout.LayoutParams(x,y,android.view.Gravity.CENTER));
            }
            void position(double[] b){
                lastBounds=b;
                int vw=offline.getWidth(),vh=offline.getHeight();if(vw<1||vh<1||b==null)return;
                final double scale=vw/b[8];
                int left=expanded?0:(int)Math.round(b[0]*scale),top=expanded?0:(int)Math.round(b[1]*scale);
                int right=expanded?vw:(int)Math.round((b[0]+b[2])*scale),bottom=expanded?vh:(int)Math.round((b[1]+b[3])*scale);
                int a=expanded?0:Math.max(0,(int)Math.round(b[4]*scale)),c=expanded?0:Math.max(0,(int)Math.round(b[5]*scale));
                int d=expanded?vw:Math.min(vw,(int)Math.round(b[6]*scale)),e=expanded?vh:Math.min(vh,(int)Math.round(b[7]*scale));
                int cl=Math.max(left,a),ct=Math.max(top,c),cr=Math.min(right,d),cb=Math.min(bottom,e);
                if(cr<=cl||cb<=ct){clip.setAlpha(0f);return;}
                clip.setAlpha(rendering?1f:0f);
                int[] local=new int[2],parentPos=new int[2];offline.getLocationInWindow(local);frame.getLocationInWindow(parentPos);
                place(clip,cr-cl,cb-ct,local[0]-parentPos[0]+cl,local[1]-parentPos[1]+ct);
                place(card,right-left,bottom-top,left-cl,top-ct);
            }
            void place(View v,int w,int h,int x,int y){
                android.widget.FrameLayout.LayoutParams p=(android.widget.FrameLayout.LayoutParams)v.getLayoutParams();
                if(p.width==w&&p.height==h&&p.leftMargin==x&&p.topMargin==y&&(p.gravity&android.view.Gravity.LEFT)==android.view.Gravity.LEFT)return;
                p.width=w;p.height=h;p.leftMargin=x;p.topMargin=y;p.gravity=android.view.Gravity.LEFT|android.view.Gravity.TOP;
                v.setLayoutParams(p);
            }
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture t,int w,int h){
                if(nativeVideo!=this)return;
                try{surface=new android.view.Surface(t);player.setSurface(surface);player.prepareAsync();}
                catch(RuntimeException ignored){closeNativeVideo(true);}
            }
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture t,int w,int h){}
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t){if(nativeVideo==this)closeNativeVideo();return true;}
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t){}
            void release(){
                MAIN.removeCallbacks(tick);MAIN.removeCallbacks(timeout);
                texture.setSurfaceTextureListener(null);
                try{player.release();}catch(RuntimeException ignored){}
                if(surface!=null){surface.release();surface=null;}
                frame.removeView(clip);
            }
        }
        void seekNativeRecording(String id,double at){
            if(nativeRecording==null||!id.equals(nativeRecordingId)||nativeRecordingState.contains(",loading,")||
                Double.isNaN(at)||Double.isInfinite(at))return;
            try{
                int duration=nativeRecording.getDuration();
                int pos=(int)Math.round(Math.min(1,Math.max(0,at))*duration);
                nativeRecording.seekTo(pos);
                recordingState(nativeRecording.isPlaying()?"playing":"paused",pos,duration);
            }catch(RuntimeException ignored){}
        }
        OfflineScreen(Activity a,String owner,String css,WebView original,boolean preservePane){
            this.activity=a;this.owner=owner;this.css=css;this.original=original;
            sourceRoute=original.getUrl();
            staged=preservePane;
            parent=(android.view.ViewGroup)original.getParent();layout=original.getLayoutParams();
            originalAccessibility=original.getImportantForAccessibility();
            offline=new WebView(a);
            if(staged){
                // Keep the archive attached and rendering. Making an INVISIBLE
                // WebView visible can recreate its compositor surface and flash.
                offline.setAlpha(0f);
                if(android.os.Build.VERSION.SDK_INT>=23)offline.getSettings().setOffscreenPreRaster(true);
            }else original.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            offline.setTag("offline-local-view");
            offline.setBackgroundColor(offlineDark(a,owner,false)?MAIN_DARK_CANVAS:LIGHT_CANVAS);
            offline.getSettings().setAllowFileAccess(false);
            offline.getSettings().setAllowContentAccess(false);
            // Every resource is intercepted below. Only this thread's local media is served.
            offline.getSettings().setBlockNetworkLoads(false);
            offline.getSettings().setJavaScriptEnabled(true);
            offline.getSettings().setMediaPlaybackRequiresUserGesture(false);
            offline.addJavascriptInterface(new OfflineComposeBridge(this),"VirginOfflineOutbox");
            offline.setWebViewClient(new android.webkit.WebViewClient(){
                @Override public void onPageFinished(WebView v,String url){
                    if(!staged||!authorised()||savedScreen(activity)!=OfflineScreen.this)return;
                    final long ticket=presentation;
                    String probe="(function(k){"+initialScroll+"var b=document.body;return !!b&&"+
                        "(b.getAttribute('data-p72-outbox-chat')||'')===k&&!!document.getElementById("+
                        (inThread?"'messagesContainer'":"'chatList'")+");})("+org.json.JSONObject.quote(composeChat)+")";
                    v.evaluateJavascript(probe,ready->{
                        if(!"true".equals(ready)||!canPresent(ticket))return;
                        Runnable expose=()->{
                            if(!canPresent(ticket))return;
                            showOfflineWithFrameHold(ticket);
                        };
                        if(android.os.Build.VERSION.SDK_INT>=23) v.postVisualStateCallback(ticket,new WebView.VisualStateCallback(){
                            @Override public void onComplete(long id){expose.run();}
                        }); else v.post(expose);
                    });
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,android.webkit.WebResourceRequest r){
                    if(r.isForMainFrame())go(r.getUrl());return true;
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,String url){go(android.net.Uri.parse(url));return true;}
                @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v,android.webkit.WebResourceRequest r){
                    android.net.Uri uri=r.getUrl();
                    String path=uri.getPath();
                    if(authorised()&&"https".equals(uri.getScheme())&&"offline.72virgin.invalid".equals(uri.getHost())&&
                       "GET".equals(r.getMethod())&&path!=null&&path.matches("/original-avatar/[a-f0-9]{16}")){
                        android.webkit.WebResourceResponse image=OriginalAvatarArchive.response(activity,owner,path.substring(path.lastIndexOf('/')+1));
                        if(image!=null)return image;
                    }
                    if("https".equals(uri.getScheme())&&"offline.72virgin.invalid".equals(uri.getHost())&&
                       path!=null&&path.matches("/watched-(?:video|image|audio|poster|poster-visible|poster-sharp)/[A-Za-z0-9_-]{1,100}")&&"GET".equals(r.getMethod())){
                        String range=null;
                        for(java.util.Map.Entry<String,String> h:r.getRequestHeaders().entrySet())
                            if("Range".equalsIgnoreCase(h.getKey()))range=h.getValue();
                        String[] parts=path.substring(1).split("/",2);
                        String kind=parts[0].startsWith("watched-poster")?parts[0].substring(8):
                            "watched-video".equals(parts[0])?"video":("watched-audio".equals(parts[0])?"audio":"image");
                        if("poster-sharp".equals(kind)){
                            android.webkit.WebResourceResponse sharp=PlayedVideoArchive.openSharpPreview(activity,owner,composeChat,parts[1]);
                            if(sharp!=null)return sharp;
                            return new android.webkit.WebResourceResponse("text/plain",null,404,"Not Found",
                                java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
                        }
                        android.webkit.WebResourceResponse local=PlayedVideoArchive.open(activity,owner,composeChat,parts[1],kind,range);
                        if(local!=null)return local;
                    }
                    if("https".equals(uri.getScheme())&&"offline.72virgin.invalid".equals(uri.getHost())&&
                       path!=null&&path.matches("/queued-poster/[0-9a-f-]{36}")&&"GET".equals(r.getMethod())){
                        android.webkit.WebResourceResponse thumb=OfflineOutbox.localPoster(activity,owner,composeChat,path.substring(15));
                        if(thumb!=null)return thumb;
                    }
                    if("https".equals(uri.getScheme())&&"offline.72virgin.invalid".equals(uri.getHost())&&
                       path!=null&&path.matches("/queued-media/[0-9a-f-]{36}")&&"GET".equals(r.getMethod())){
                        String range=null;
                        for(java.util.Map.Entry<String,String> h:r.getRequestHeaders().entrySet())
                            if("Range".equalsIgnoreCase(h.getKey()))range=h.getValue();
                        android.webkit.WebResourceResponse media=OfflineOutbox.localMedia(activity,owner,composeChat,path.substring(14),range);
                        if(media!=null)return media;
                    }
                    String scheme=uri.getScheme();
                    if("http".equals(scheme)||"https".equals(scheme)||"file".equals(scheme)||"content".equals(scheme))
                        return new android.webkit.WebResourceResponse("text/plain","utf-8",new java.io.ByteArrayInputStream(new byte[0]));
                    return null;
                }
            });
            int pos=parent.indexOfChild(original);
            View decor=a.getWindow().getDecorView();
            if(staged&&decor instanceof android.widget.FrameLayout&&(!(parent instanceof android.widget.FrameLayout)||!(layout instanceof android.widget.FrameLayout.LayoutParams))){
                // Never detach a painted WebView to make space for its replacement.
                wrapped=false;frame=(android.widget.FrameLayout)decor;
                frame.addView(offline,new android.widget.FrameLayout.LayoutParams(1,1));
                alignArchive();
                alignment=(v,l,t,r,b,ol,ot,or,ob)->alignArchive();
                original.addOnLayoutChangeListener(alignment);
            }else if(parent instanceof android.widget.FrameLayout && layout instanceof android.widget.FrameLayout.LayoutParams){
                wrapped=false;frame=(android.widget.FrameLayout)parent;
                frame.addView(offline,pos+1,new android.widget.FrameLayout.LayoutParams((android.widget.FrameLayout.LayoutParams)layout));
            }else{
                wrapped=true;frame=new android.widget.FrameLayout(a);
                parent.removeView(original);
                parent.addView(frame,pos,layout);
                frame.addView(original,new android.widget.FrameLayout.LayoutParams(-1,-1));
                frame.addView(offline,new android.widget.FrameLayout.LayoutParams(-1,-1));
            }
        }
        void clearCutoverFrame(){
            if(cutoverFrame!=null&&cutoverDecor!=null)cutoverDecor.getOverlay().remove(cutoverFrame);
            cutoverFrame=null;
            cutoverDecor=null;
        }
        void mountOfflineFrame(long ticket){
            if(!canPresent(ticket)){clearCutoverFrame();return;}
            staged=false;
            original.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            offline.setAlpha(1f);
            updateChatBack(activity);
            // Keep the old frame until the now-visible archive submits a draw.
            if(cutoverFrame!=null){
                final android.graphics.drawable.BitmapDrawable held=cutoverFrame;
                final Runnable release=()->{if(cutoverFrame==held)clearCutoverFrame();};
                MAIN.postDelayed(release,1250L);
                if(android.os.Build.VERSION.SDK_INT>=23)try{
                    offline.postVisualStateCallback(ticket,new WebView.VisualStateCallback(){
                        @Override public void onComplete(long id){
                            offline.postOnAnimation(()->offline.postOnAnimation(()->MAIN.postDelayed(release,520L)));
                        }
                    });
                    offline.postInvalidateOnAnimation();
                }catch(RuntimeException ignored){}
            }
        }
        void showOfflineWithFrameHold(long ticket){
            if(!canPresent(ticket))return;
            View decor=activity.getWindow().getDecorView();
            android.graphics.Rect bounds=ReturnFrame.frameBounds(decor,original);
            if(android.os.Build.VERSION.SDK_INT<26||bounds==null||
                    ReturnFrame.secure(activity)||ReturnFrame.locked(activity)){
                mountOfflineFrame(ticket);
                return;
            }
            android.graphics.Bitmap bitmap;
            try{
                float down=Math.min(1f,1280f/Math.max(bounds.width(),bounds.height()));
                bitmap=android.graphics.Bitmap.createBitmap(Math.max(1,Math.round(bounds.width()*down)),
                    Math.max(1,Math.round(bounds.height()*down)),android.graphics.Bitmap.Config.ARGB_8888);
                android.view.PixelCopy.request(activity.getWindow(),bounds,bitmap,result->{
                    if(!canPresent(ticket)||activity.getWindow().getDecorView()!=decor||
                       !bounds.equals(ReturnFrame.frameBounds(decor,original)))return;
                    if(result==android.view.PixelCopy.SUCCESS&&ReturnFrame.detailed(bitmap)){
                        int[] at=new int[2];decor.getLocationInWindow(at);
                        android.graphics.drawable.BitmapDrawable layer=new android.graphics.drawable.BitmapDrawable(
                            activity.getResources(),bitmap);
                        layer.setBounds(bounds.left-at[0],bounds.top-at[1],bounds.right-at[0],bounds.bottom-at[1]);
                        clearCutoverFrame();
                        cutoverFrame=layer;cutoverDecor=decor;
                        decor.getOverlay().add(layer);
                    }
                    mountOfflineFrame(ticket);
                },MAIN);
                MAIN.postDelayed(()->{
                    if(canPresent(ticket))mountOfflineFrame(ticket);
                },240L);
            }catch(RuntimeException|OutOfMemoryError e){mountOfflineFrame(ticket);}
        }
        void alignArchive(){
            if(offline.getParent()!=frame)return;
            int[] a=new int[2],b=new int[2];
            original.getLocationInWindow(a);frame.getLocationInWindow(b);
            android.widget.FrameLayout.LayoutParams lp=(android.widget.FrameLayout.LayoutParams)offline.getLayoutParams();
            int width=Math.max(1,original.getWidth()),height=Math.max(1,original.getHeight());
            int left=a[0]-b[0]-frame.getPaddingLeft(),top=a[1]-b[1]-frame.getPaddingTop();
            if(lp.width!=width||lp.height!=height||lp.leftMargin!=left||lp.topMargin!=top){
                lp.width=width;lp.height=height;lp.leftMargin=left;lp.topMargin=top;
                lp.gravity=android.view.Gravity.LEFT|android.view.Gravity.TOP;
                offline.setLayoutParams(lp);
            }
        }
        boolean authorised(){
            return !activity.isDestroyed()&&!activity.isFinishing()&&owner.equals(cacheOwner(activity));
        }
        boolean canPresent(long ticket){
            return staged&&ticket==presentation&&authorised()&&savedScreen(activity)==this&&
                   !hasConnection(activity)&&java.util.Objects.equals(sourceRoute,original.getUrl());
        }
        void renderOffline(String html,String scrollId){
            closeNativeVideo();
            stopNativeRecording();
            final long ticket=++presentation;
            initialScroll="";
            if(!staged){
                offline.loadDataWithBaseURL(OFFLINE_SITE+"/",html,"text/html","UTF-8",null);
                return;
            }
            // Keep the live view visible until the matching local DOM has rendered.
            Runnable plain=()->{
                if(canPresent(ticket))offline.loadDataWithBaseURL(OFFLINE_SITE+"/",html,"text/html","UTF-8",null);
            };
            MAIN.postDelayed(()->{
                if(canPresent(ticket)&&presentation==ticket){
                    // A slow live renderer must not prevent the archive opening.
                    ++presentation;
                    offline.loadDataWithBaseURL(OFFLINE_SITE+"/",html,"text/html","UTF-8",null);
                }
            },300L);
            String scrollProbe="(function(id){var e=document.getElementById(id);"+
                "if(!e)return null;var r=e.getBoundingClientRect(),anchor='',offset=0,selector=id==='messagesContainer'?'.message[data-msg-id]':'.chat-item[data-id]',attr=id==='messagesContainer'?'data-msg-id':'data-id';"+
                "for(var row of e.querySelectorAll(selector)){var b=row.getBoundingClientRect();if(b.bottom>r.top&&b.top<r.bottom){anchor=row.getAttribute(attr)||'';offset=Math.round(b.top-r.top);break;}}"+
                "var input=id==='messagesContainer'?document.getElementById('userInput'):null;return [Math.round(e.scrollTop),e.scrollHeight-e.clientHeight-e.scrollTop<=10,input?String(input.value||'').slice(0,16000):'',anchor,offset];})("+
                org.json.JSONObject.quote(scrollId)+")";
            try{original.evaluateJavascript(scrollProbe,value->{
                if(!canPresent(ticket))return;
                ++presentation;
                try{
                    org.json.JSONArray captured=new org.json.JSONArray(value==null?"[]":value);
                    if(captured.length()!=5||captured.optString(2).length()>16000||captured.optString(3).length()>100)throw new org.json.JSONException("scroll");
                    String position="var v="+localScriptValue(captured.toString())+",e=document.getElementById("+org.json.JSONObject.quote(scrollId)+
                        ");if(e){var attr="+org.json.JSONObject.quote("messagesContainer".equals(scrollId)?"data-msg-id":"data-id")+
                        ",hit=Array.from(e.querySelectorAll('['+attr+']')).find(function(n){return n.getAttribute(attr)===v[3]});"+
                        "if(v[1]&&attr==='data-msg-id')e.scrollTop=e.scrollHeight;else if(hit)e.scrollTop+=hit.getBoundingClientRect().top-e.getBoundingClientRect().top-v[4];else e.scrollTop=v[0];"+
                        "var i=attr==='data-msg-id'&&document.getElementById('userInput');if(i&&v[2]&&!i.value){i.value=v[2];i.dispatchEvent(new Event('input',{bubbles:true}));}}";
                    initialScroll=position;
                }catch(Exception ignored){initialScroll="";}
                offline.loadDataWithBaseURL(OFFLINE_SITE+"/",html,"text/html","UTF-8",null);
            });}catch(RuntimeException e){plain.run();++presentation;}
        }
        boolean open(String name){return open(name,"chats");}
        boolean open(String name,String tab){
            if(!authorised()||(!"chats".equals(tab)&&!isOfflinePane(tab)))return false;
            String page=snapshot(activity,owner,name);
            if(page.length()<15&&name.matches("thread-[A-Za-z0-9_-]{1,100}\\.html")){
                page=snapshot(activity,owner,"prefetched-"+name.substring(7));
            }
            String key=name.startsWith("thread-")&&name.endsWith(".html")?name.substring(7,name.length()-5):"";
            org.json.JSONObject recent=OfflineOutbox.chatOk(key)?RecentChatJournal.row(activity,owner,key):null;
            if(page.length()<15&&recent!=null)page=RecentChatJournal.fallbackThread(recent);
            if(page.length()<15)return false;
            if(!key.equals(composeChat)){offlineMediaActive=false;if(OfflineOutboxVoice.active())OfflineOutboxVoice.cancel();}
            if(!key.equals(composeChat)){SAVED_RECONNECT_AT.remove(activity);RECOVERY_TARGET.remove(activity);}
            composeChat=key;
            // Display only the original tab header and a skeleton, never a cached non-chat body.
            String tabHeading=isOfflineTab(tab)&&!"profile".equals(tab)?snapshot(activity,owner,"tab-"+tab+"-heading.html"):"";
            if(!tabHeading.isEmpty())tabHeading=OriginalAvatarArchive.decorate(activity,owner,withCachedAvatars(activity,owner,tabHeading),OFFLINE_SITE);
            boolean dark=offlineDark(activity,owner,page.charAt(0)=='D');
            // The archive document paints its own background. Do not flash
            // an opaque WebView canvas in the frame before Chromium paints.
            offline.setBackgroundColor(staged?android.graphics.Color.TRANSPARENT:(dark?MAIN_DARK_CANVAS:LIGHT_CANVAS));
            if(!staged)paintWindowCanvas(activity,dark?MAIN_DARK_CANVAS:LIGHT_CANVAS);
            String html=originalDocument(css,OriginalAvatarArchive.decorate(activity,owner,withCachedAvatars(activity,owner,page.substring(1)),OFFLINE_SITE),dark,key,tab,tabHeading,
                "chats".equals(tab)&&key.isEmpty()?RecentChatJournal.list(activity,owner):"[]",recent,chatListBadgeAsset(activity),navCountGuardAsset(activity));
            if(html.isEmpty())return false;
            inThread=name.startsWith("thread-");
            activeTab=tab;
            renderOffline(html,inThread?"messagesContainer":"chatList");
            updateChatBack(activity);
            return true;
        }
        void go(android.net.Uri uri){
            if(!authorised()||!"https".equals(uri.getScheme())||!"offline.72virgin.invalid".equals(uri.getHost()))return;
            String path=uri.getPath();
            if("/inbox".equals(path)){open("inbox.html");return;}
            if("/settings".equals(path)){open("inbox.html","settings");return;}
            if(path!=null&&path.startsWith("/tab/")&&isOfflineTab(path.substring(5))){
                open("inbox.html",path.substring(5));return;
            }
            if("/refresh".equals(path)&&hasConnection(activity)){tryLiveFromSaved(activity,original,true);return;}
            if(path!=null&&path.matches("/thread/[A-Za-z0-9_-]{1,100}")){
                if(open("thread-"+path.substring(8)+".html"))return;
                android.widget.Toast.makeText(activity,"Open this chat online once to save it.",android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            android.widget.Toast.makeText(activity,"Connect to the internet to use this.",android.widget.Toast.LENGTH_SHORT).show();
        }
        void destroy(){
            closeNativeVideo();
            stopNativeRecording();
            clearCutoverFrame();
            if(alignment!=null)original.removeOnLayoutChangeListener(alignment);
            frame.removeView(offline);
            original.setImportantForAccessibility(originalAccessibility);
            composeChat="";
            OfflineOutboxVoice.cancel();
            offline.removeJavascriptInterface("VirginOfflineOutbox");
            offline.stopLoading();offline.destroy();
            if(wrapped&&frame.getParent()==parent){
                int pos=parent.indexOfChild(frame);
                frame.removeView(original);parent.removeView(frame);
                parent.addView(original,pos,layout);
            }
        }
    }

    private static android.content.SharedPreferences offlineTheme(Activity a){
        return a.getSharedPreferences("p72_main_offline_theme_v1",android.content.Context.MODE_PRIVATE);
    }
    private static boolean offlineDark(Activity a,String owner,boolean snapshotDark){
        String pending=owner==null||owner.isEmpty()?"":offlineTheme(a).getString(owner,"");
        if("enabled".equals(pending))return true;
        if("disabled".equals(pending))return false;
        try{
            String c=android.webkit.CookieManager.getInstance().getCookie("https://72virgin.com/");
            if(c!=null)for(String v:c.split(";")){
                if("darkMode=enabled".equals(v.trim()))return true;
                if("darkMode=disabled".equals(v.trim()))return false;
            }
        }catch(RuntimeException ignored){}
        return snapshotDark;
    }
    private static void restoreOnlineTheme(OfflineScreen screen){
        if(!screen.authorised())return;
        android.content.SharedPreferences prefs=offlineTheme(screen.activity);
        String value=prefs.getString(screen.owner,"");
        if(!"enabled".equals(value)&&!"disabled".equals(value))return;
        String js="(function(dark){if(location.hostname!=='72virgin.com'&&location.hostname!=='www.72virgin.com')return false;"+
            "var on=dark?'enabled':'disabled',h=document.documentElement,b=document.body,btn=document.getElementById('darkModeToggle')||document.getElementById('profileDarkModeToggle');"+
            "if(!b||!document.getElementById('chatList'))return false;"+
            "localStorage.setItem('darkMode',on);document.cookie='darkMode='+on+'; path=/; max-age=31536000; SameSite=Lax';"+
            "h.classList.toggle('dark-mode',dark);b.classList.toggle('dark-mode',dark);h.style.backgroundColor=dark?'#1a1a1a':'#f0f2f5';"+
            "h.style.colorScheme=dark?'dark':'light';if(btn)btn.innerHTML=dark?'<i class=\"fas fa-sun\"></i>':'<i class=\"fas fa-moon\"></i>';"+
            "if(!dark)document.querySelectorAll('style[data-dark-preload]').forEach(function(n){n.remove();});return true;})("+("enabled".equals(value)?true:false)+");";
        screen.original.evaluateJavascript(js,result->{
            if("true".equals(result)&&value.equals(prefs.getString(screen.owner,""))){
                prefs.edit().remove(screen.owner).apply();
                android.webkit.CookieManager.getInstance().flush();
            }
        });
    }

    private static final class OfflineComposeBridge {
        private final OfflineScreen screen;
        OfflineComposeBridge(OfflineScreen s){screen=s;}
        @android.webkit.JavascriptInterface public void setTheme(boolean dark){
            if(screen.authorised()&&active.get()==screen.activity){
                offlineTheme(screen.activity).edit().putString(screen.owner,dark?"enabled":"disabled").apply();
                MAIN.post(()->{
                    if(savedScreen(screen.activity)!=screen)return;
                    screen.offline.setBackgroundColor(dark?MAIN_DARK_CANVAS:LIGHT_CANVAS);
                    paintWindowCanvas(screen.activity,dark?MAIN_DARK_CANVAS:LIGHT_CANVAS);
                });
            }
        }
        private boolean allowed(String chat){
            return OfflineOutbox.chatOk(chat)&&chat.equals(screen.composeChat)&&screen.authorised()&&OfflineOutbox.foreground(screen.owner);
        }
        @android.webkit.JavascriptInterface public boolean hasWatched(String chat,String id){
            return allowed(chat)&&PlayedVideoArchive.available(screen.activity,screen.owner,chat,id);
        }
        @android.webkit.JavascriptInterface public void holdOfflineMedia(String chat,boolean value){
            if(allowed(chat))screen.offlineMediaActive=value;
        }
        @android.webkit.JavascriptInterface public String nativeRecordingState(String chat){
            return allowed(chat)?screen.nativeRecordingState:"";
        }
        @android.webkit.JavascriptInterface public void toggleNativeRecording(String chat,String id){
            if(allowed(chat)&&id!=null&&id.matches("[1-9][0-9]{0,19}"))
                MAIN.post(()->{if(allowed(chat))screen.toggleNativeRecording(chat,id);});
        }
        @android.webkit.JavascriptInterface public void seekNativeRecording(String chat,String id,double ratio){
            if(allowed(chat))MAIN.post(()->{if(allowed(chat))screen.seekNativeRecording(id,ratio);});
        }
        private double[] videoBounds(String box){
            if(box==null||box.length()>240)return null;
            String[] s=box.split(",",-1);if(s.length!=9)return null;
            double[] n=new double[9];
            try{for(int i=0;i<9;i++){n[i]=Double.parseDouble(s[i]);if(Double.isNaN(n[i])||Double.isInfinite(n[i])||Math.abs(n[i])>100000)return null;}}
            catch(NumberFormatException ex){return null;}
            return n[2]>0&&n[2]<=2500&&n[3]>0&&n[3]<=5000&&n[8]>=160&&n[8]<=5000?n:null;
        }
        @android.webkit.JavascriptInterface public boolean openInlineSavedVideo(String chat,String id,int resume,String box){
            double[] b=videoBounds(box);
            if(b==null||!allowed(chat)||id==null||!id.matches("[A-Za-z0-9_-]{1,100}")||
               !PlayedVideoArchive.available(screen.activity,screen.owner,chat,id))return false;
            MAIN.post(()->{if(allowed(chat))screen.openNativeVideo(chat,id,Math.max(0,resume),b);});
            return true;
        }
        @android.webkit.JavascriptInterface public void moveInlineSavedVideo(String chat,String id,String box){
            if(!allowed(chat))return;
            double[] b=videoBounds(box);if(b!=null)MAIN.post(()->{
                OfflineScreen.InlineVideo v=screen.nativeVideo;
                if(allowed(chat)&&v!=null&&v.id.equals(id))v.position(b);
            });
        }
        @android.webkit.JavascriptInterface public void closeInlineSavedVideo(String chat,String id){
            if(allowed(chat))MAIN.post(()->{OfflineScreen.InlineVideo v=screen.nativeVideo;
                if(allowed(chat)&&v!=null&&v.id.equals(id))screen.closeNativeVideo();
            });
        }
        @android.webkit.JavascriptInterface public boolean hasSavedAudio(String chat,String id){
            return allowed(chat)&&PlayedVideoArchive.available(screen.activity,screen.owner,chat,id,"audio");
        }
        @android.webkit.JavascriptInterface public String savedVideoPoster(String chat,String id){
            if(!allowed(chat))return "";
            if(PlayedVideoArchive.available(screen.activity,screen.owner,chat,id,"poster"))return "poster";
            if(PlayedVideoArchive.available(screen.activity,screen.owner,chat,id,"poster-visible"))return "poster-visible";
            return "";
        }
        @android.webkit.JavascriptInterface public boolean hasSavedPhoto(String chat,String id){
            return allowed(chat)&&PlayedVideoArchive.available(screen.activity,screen.owner,chat,id,"image");
        }
        @android.webkit.JavascriptInterface public boolean photoAction(String chat,String id,String lane,String action){
            if(!allowed(chat)||id==null||!id.matches("[A-Za-z0-9_-]{1,100}")||!("archive".equals(lane)||"queue".equals(lane))||
                !("share".equals(action)||"download".equals(action)))return false;
            MAIN.post(()->{
                if(!allowed(chat))return;
                PlayedVideoArchive.photoAction(screen.activity,screen.owner,chat,id,lane,null,"share".equals(action),
                    ()->allowed(chat)&&savedScreen(screen.activity)==screen,
                    message->{if(allowed(chat))notifyPhotoAction(screen.offline,chat,id,action,message);});
            });
            return true;
        }
        @android.webkit.JavascriptInterface public String queueText(String chat,String text){
            if(!allowed(chat))return "Open the chat again first";
            try{OfflineOutbox.enqueueText(screen.activity,screen.owner,chat,text);return "";}
            catch(Exception e){return e.getMessage()==null?"Could not queue message":e.getMessage();}
        }
        @android.webkit.JavascriptInterface public String pending(String chat){
            if(!allowed(chat))return "[]";
            return OfflineOutbox.preview(screen.activity,screen.owner,chat);
        }
        @android.webkit.JavascriptInterface public void pickFile(String chat,String kind){
            MAIN.post(()->{if(allowed(chat)){
                if(OfflineOutboxVoice.active()){
                    android.widget.Toast.makeText(screen.activity,"Finish or cancel the recording first",android.widget.Toast.LENGTH_SHORT).show();return;
                }
                android.content.Intent i=new android.content.Intent(screen.activity,OfflineOutboxPickerActivity.class)
                    .putExtra("owner",screen.owner).putExtra("chat",chat).putExtra("kind",kind);
                screen.activity.startActivity(i);
            }});
        }
        @android.webkit.JavascriptInterface public String sendDraft(String chat,String id,String caption){
            return allowed(chat)?OfflineOutbox.submitDraft(screen.activity,screen.owner,chat,id,caption):"Open the chat again first";
        }
        @android.webkit.JavascriptInterface public long recordingSeconds(){return OfflineOutboxVoice.seconds();}
        @android.webkit.JavascriptInterface public String recordingState(){return OfflineOutboxVoice.active()?"1":"0";}
        @android.webkit.JavascriptInterface public boolean recording(){return OfflineOutboxVoice.active();}
        @android.webkit.JavascriptInterface public void voice(String chat){
            MAIN.post(()->{if(allowed(chat))OfflineOutboxVoice.toggle(screen.activity,screen.owner,chat);});
        }
        @android.webkit.JavascriptInterface public void cancelVoice(){MAIN.post(()->OfflineOutboxVoice.cancel());}
        @android.webkit.JavascriptInterface public boolean cancel(String chat,String id){
            return allowed(chat)&&OfflineOutbox.cancel(screen.activity,screen.owner,chat,id);
        }
        @android.webkit.JavascriptInterface public boolean retry(String chat,String id){
            return allowed(chat)&&OfflineOutbox.retry(screen.activity,screen.owner,chat,id);
        }
    }

    private static void removeArchiveView(Activity a){
        WeakReference<OfflineScreen> ref=SAVED_SCREENS.remove(a);
        OfflineScreen screen=ref==null?null:ref.get();
        if(screen!=null)screen.destroy();
        updateChatBack(a);
    }
    private static boolean showMainArchive(Activity a){
        if(a.isFinishing()||a.isDestroyed()||!"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return false;
        String owner=cacheOwner(a);
        if(owner==null){removeArchiveView(a);return false;}
        if(hasConnection(a)&&!Boolean.TRUE.equals(STARTUP_FAILED.get(a))&&!SAVED_SCREENS.containsKey(a))return false;
        WeakReference<OfflineScreen> ref=SAVED_SCREENS.get(a);
        OfflineScreen previous=ref==null?null:ref.get();
        if(previous!=null&&owner.equals(previous.owner))return true;
        removeArchiveView(a);
        String css=snapshot(a,owner,"site.css");
        if(css.isEmpty()||snapshot(a,owner,"inbox.html").isEmpty())return false;
        WebView w=findWebView(a.getWindow().getDecorView());
        if(w==null||!(w.getParent() instanceof android.view.ViewGroup)||w.getLayoutParams()==null)return false;
        String url=w.getUrl();
        String originalThread=onlineThreadId(url);
        if(verifiedLivePane(a,w)&&!originalThread.isEmpty()&&w.isShown()&&!Boolean.TRUE.equals(STARTUP_FAILED.get(a))&&
           snapshot(a,owner,"thread-"+originalThread+".html").length()<15&&
           snapshot(a,owner,"prefetched-"+originalThread+".html").length()<15&&
           RecentChatJournal.row(a,owner,originalThread)==null){
            // A short connectivity drop just after opening a conversation
            // must not cover its still-live screen with a cached Inbox.
            return true;
        }
        boolean keepOpen=verifiedLivePane(a,w)&&w.isShown()&&w.getProgress()==100&&!Boolean.TRUE.equals(STARTUP_FAILED.get(a))&&
            !LAUNCH_COVERS.containsKey(a)&&(!originalThread.isEmpty()||"https://72virgin.com/".equals(url)||
                "https://www.72virgin.com/".equals(url));
        OfflineScreen screen=new OfflineScreen(a,owner,css,w,keepOpen);
        SAVED_SCREENS.put(a,new WeakReference<>(screen));
        boolean shown=!originalThread.isEmpty()&&screen.open("thread-"+originalThread+".html");
        if(!shown&&keepOpen&&!originalThread.isEmpty()){
            // A foreground conversation must never fall back to the Inbox.
            removeArchiveView(a);
            return true;
        }
        if(!shown&&inOwnProfile(a,w))shown=screen.open("inbox.html","profile");
        if(!shown&&url!=null){
            String path=android.net.Uri.parse(url).getPath();
            if(path!=null&&path.length()>1&&isOfflineTab(path.substring(1))&&!"profile".equals(path.substring(1)))
                shown=screen.open("inbox.html",path.substring(1));
        }
        if(!shown)shown=screen.open("inbox.html");
        if(!shown){removeArchiveView(a);return false;}
        hideOfflineFallback(a);
        updateChatBack(a);
        return true;
    }

    // A bundled, native login shell is available even on a clean install
    // with no cached website. Google authentication itself requires internet.
    private static void showOfflineFallback(Activity a,WebView unused) {
        if(SAVED_SCREENS.containsKey(a)||OFFLINE_VIEWS.get(a)!=null||a.isFinishing()||a.isDestroyed())return;
        android.view.View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return;
        android.widget.FrameLayout root=(android.widget.FrameLayout)decor;
        android.widget.LinearLayout panel=new android.widget.LinearLayout(a);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        panel.setGravity(android.view.Gravity.CENTER);
        panel.setPadding(dp(a,24),dp(a,24),dp(a,24),dp(a,24));
        panel.setBackgroundColor(android.graphics.Color.rgb(250,251,253));
        android.widget.ImageView bird=new android.widget.ImageView(a);
        bird.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
        bird.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        bird.setContentDescription("72Virgin");
        panel.addView(bird,new android.widget.LinearLayout.LayoutParams(dp(a,108),dp(a,108)));
        boolean savedLogin=hasSavedLogin(a);
        // Reuse the exact same centered offline layout for saved sessions and
        // signed-out users; only the copy and reconnect destination differ.
        android.widget.TextView title=new android.widget.TextView(a);
        title.setText(savedLogin?"Welcome back to 72Virgin":"Welcome to 72Virgin");
        title.setTextSize(23);
        title.setTypeface(null,android.graphics.Typeface.BOLD);
        title.setTextColor(android.graphics.Color.rgb(23,32,48));
        title.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams t=new android.widget.LinearLayout.LayoutParams(-1,-2);
        t.topMargin=dp(a,25); panel.addView(title,t);
        android.widget.TextView status=new android.widget.TextView(a);
        boolean failed=Boolean.TRUE.equals(STARTUP_FAILED.get(a));
        status.setText(failed
            ? (savedLogin?"Your login is saved. Unable to reconnect right now. Check your internet and retry.":"The site could not load. Check internet and retry to sign in.")
            : (savedLogin?"You are offline. Your login is saved. Reconnect to continue your chats.":"You are offline. Connect to the internet to sign in."));
        status.setTextSize(14);
        status.setTextColor(android.graphics.Color.rgb(90,101,119));
        status.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams sp=new android.widget.LinearLayout.LayoutParams(-1,-2);
        sp.topMargin=dp(a,14);panel.addView(status,sp);
        android.widget.Button login=new android.widget.Button(a);
        login.setText(savedLogin?"Continue to Chats":"Continue with Google");
        login.setAllCaps(false);
        login.setTextSize(15);
        login.setTextColor(android.graphics.Color.rgb(112,121,139));
        android.graphics.drawable.GradientDrawable loginBg=new android.graphics.drawable.GradientDrawable();
        loginBg.setColor(android.graphics.Color.WHITE);
        loginBg.setStroke(dp(a,1),android.graphics.Color.rgb(210,216,226));
        loginBg.setCornerRadius(dp(a,24));
        login.setBackground(loginBg);
        login.setEnabled(savedLogin);
        login.setOnClickListener(v->{
            if(!savedLogin)return;
            STARTUP_FAILED.put(a,Boolean.TRUE);
            if(!showMainArchive(a)){
                status.setText("Open Chats online once to save the original screen on this phone.");
                if(hasConnection(a))tryLiveFromSaved(a,findWebView(a.getWindow().getDecorView()),true);
            }
        });
        android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(-1,dp(a,52));
        lp.topMargin=dp(a,28);panel.addView(login,lp);
        android.widget.Button retry=new android.widget.Button(a);
        retry.setText("Retry connection");
        retry.setAllCaps(false);
        retry.setTextColor(android.graphics.Color.WHITE);
        android.graphics.drawable.GradientDrawable retryBg=new android.graphics.drawable.GradientDrawable();
        retryBg.setColor(android.graphics.Color.rgb(27,85,207));
        retryBg.setCornerRadius(dp(a,24));
        retry.setBackground(retryBg);
        android.widget.LinearLayout.LayoutParams rp=new android.widget.LinearLayout.LayoutParams(-1,dp(a,50));
        rp.topMargin=dp(a,14);panel.addView(retry,rp);
        retry.setOnClickListener(v->{
            if(hasConnection(a)){
                WebView w=findWebView(a.getWindow().getDecorView());
                if(w!=null){
                    status.setText("Trying to connect...");
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    w.loadUrl("https://72virgin.com/");
                    // Keep overlay up while retry is actually loading.
                    MAIN.postDelayed(()->{
                        if(OFFLINE_VIEWS.containsKey(a) && !a.isFinishing() && !a.isDestroyed()){
                            checkStartupPage(a);
                            if(OFFLINE_VIEWS.containsKey(a))
                                status.setText("Still unable to connect. Please retry.");
                        }
                    },9000);
                }
            }else{
                android.widget.Toast.makeText(a,"No internet connection",android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(panel,new android.widget.FrameLayout.LayoutParams(-1,-1));
        panel.bringToFront();
        OFFLINE_VIEWS.put(a,panel);
    }
    public static boolean offlineFallbackShown(Activity a){return OFFLINE_VIEWS.containsKey(a);}
    public static void checkStartupPage(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed() ||
            !"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return;
        // Cached original HTML is preferred, but blank offline content must
        // never be left visible. Inspect the page and keep native fallback
        // until a real document is ready.
        // Offline does not imply an empty page: let the original chat service worker
        // restore authenticated HTML and the existing IndexedDB chat history.
        WebView w=findWebView(a.getWindow().getDecorView());
        if(w==null){if(!hasConnection(a) || android.os.SystemClock.elapsedRealtime()-resumedAt>=15000)showStartupFailure(a);return;}
        if(active.get()!=a||CHECKING_READY.containsKey(w))return;
        final Object probe=new Object();
        final long epoch=resumedAt;
        CHECKING_READY.put(w,probe);
        MAIN.postDelayed(()->{
            if(CHECKING_READY.get(w)!=probe)return;
            CHECKING_READY.remove(w);
            if(sameForeground(a,w,epoch)&&(!hasConnection(a)||android.os.SystemClock.elapsedRealtime()-epoch>=15000L))
                showStartupFailure(a);
        },1500L);
        try{
            final String checkedUrl=w.getUrl();
            if(checkedUrl==null||!(checkedUrl.startsWith("https://72virgin.com/")||
                    checkedUrl.startsWith("https://www.72virgin.com/")||!aiSurface(checkedUrl).isEmpty())){
                CHECKING_READY.remove(w);
                if(!hasConnection(a)||android.os.SystemClock.elapsedRealtime()-resumedAt>=15000)showStartupFailure(a);
                return;
            }
            OfflineScreen screen=savedScreen(a);
            final String target=screen==null?null:screen.composeChat;
            if(target!=null&&screen.authorised()&&!target.equals(RECOVERY_TARGET.get(a))){CHECKING_READY.remove(w);return;}
            final String check=target==null?STARTUP_READY:RECOVERY_READY+"("+org.json.JSONObject.quote(target)+")";
            w.evaluateJavascript(check,result->{
                if(CHECKING_READY.get(w)!=probe)return;
                CHECKING_READY.remove(w);
                if(!sameForeground(a,w,epoch)||!checkedUrl.equals(w.getUrl()))return;
                if(screen!=null&&(savedScreen(a)!=screen||!java.util.Objects.equals(target,screen.composeChat)))return;
                if("true".equals(result)&&!hasConnection(a))return;
                if("true".equals(result)&&hasConnection(a)){
                    rememberVerifiedLivePane(a,w);
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    if(screen!=null)renderLiveOutbox(a,w,screen.owner);
                    if(android.os.Build.VERSION.SDK_INT>=23){
                        try {
                            w.postVisualStateCallback(2,new WebView.VisualStateCallback(){
                                @Override public void onComplete(long id){
                                    if(sameForeground(a,w,epoch)&&hasConnection(a)&&checkedUrl.equals(w.getUrl())&&
                                       (screen==null||(savedScreen(a)==screen&&java.util.Objects.equals(target,screen.composeChat))))
                                        finishLiveRecovery(a);
                                }
                            });
                        } catch(Exception ignored) {}
                    }else finishLiveRecovery(a);
                }else if(!hasConnection(a)||android.os.SystemClock.elapsedRealtime()-resumedAt>=15000){
                    showStartupFailure(a);
                }
            });
        }catch(Exception e){
            if(CHECKING_READY.get(w)==probe)CHECKING_READY.remove(w);
            if(sameForeground(a,w,epoch))showStartupFailure(a);
        }
    }
    private static boolean sameForeground(Activity a,WebView w,long epoch){
        return active.get()==a&&resumedAt==epoch&&!a.isFinishing()&&!a.isDestroyed()&&
            findWebView(a.getWindow().getDecorView())==w;
    }
    // Keep the original local screen on top until the exact underlying route is visible.
    private static final String RECOVERY_READY="(function(expected){\n if(document.readyState==='loading'||!document.body)return false;\n const url=new URL(location.href),pane=document.getElementById('chatWindow'),list=document.getElementById('chatListPanel');\n const shown=e=>!!(e&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden');\n if(!/^(?:https:\\/\\/)(?:www\\.)?72virgin\\.com$/.test(location.origin)||\n    (url.searchParams.get('chat')||'')!==expected||url.pathname!=='/'||!pane||!list)return false;\n if(!expected)return !pane.classList.contains('active')&&!!document.getElementById('bottomNav');\n const box=document.getElementById('messagesContainer');\n return !!(shown(pane)&&pane.classList.contains('active')&&box&&box.children.length&&\n   !box.querySelector('.skeleton,.chat-loading,.message-skeleton')&&\n   !/loading messages|cached messages will appear|offline chat load failed/i.test(box.innerText||''));\n})\n";
    private static final String ARCHIVE_POSITION="(function(){\n const chat=document.body.getAttribute('data-p72-outbox-chat')||'',tab=document.body.getAttribute('data-p72-offline-tab')||'chats';\n const box=chat?document.getElementById('messagesContainer'):tab==='settings'?document.querySelector('#p72OfflineSettings .settings-sidebar-body'):\n     tab!=='chats'?document.getElementById('p72OfflineTab'):document.getElementById('chatList');\n const media=!!document.fullscreenElement||[...document.querySelectorAll('video')].some(v=>!v.paused&&!v.ended);\n if(!box)return {top:0,bottom:0,anchor:'',offset:0,draft:'',media};\n const r=box.getBoundingClientRect(),rows=box.querySelectorAll(chat?'.message[data-msg-id]':'.chat-item[data-id]');\n let anchor='',offset=0;\n for(const row of rows){const b=row.getBoundingClientRect();if(b.bottom>r.top&&b.top<r.bottom){anchor=row.getAttribute(chat?'data-msg-id':'data-id')||'';offset=Math.round(b.top-r.top);break;}}\n const input=chat?document.querySelector('#userInput'):null;\n return {top:Math.round(box.scrollTop),bottom:Math.max(0,Math.round(box.scrollHeight-box.clientHeight-box.scrollTop)),anchor,offset,\n     draft:input?String(input.value||'').slice(0,16000):'',media};\n})()\n";
    private static final String RESTORE_POSITION="(function(state,chat,tab){\n try{\n  if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||state.media)return false;\n  if((new URL(location.href).searchParams.get('chat')||'')!==chat)return false;\n  let box;\n  if(chat){\n    const pane=document.getElementById('chatWindow');\n    if(!pane||!pane.classList.contains('active'))return false;\n    box=document.getElementById('messagesContainer');\n  }else if(tab==='settings'){\n    const settings=document.getElementById('settingsSidebar');\n    if(!settings?.classList.contains('active')){if(typeof openSettings==='function')openSettings();return false;}\n    box=settings.querySelector('.settings-sidebar-body')||settings;\n  }else if(tab!=='chats'){\n    const button=document.querySelector('#bottomNav [data-tab=\"'+tab+'\"]');\n    if(button&&!button.classList.contains('active')){button.click();return false;}\n    const pane=document.getElementById(tab+'TabPage');\n    box=pane&&(pane.querySelector('.tab-body')||pane);\n    if(!box&&tab==='profile')box=document.querySelector('#profileTabPage,.profile-container');\n    if(!box&&tab==='feed')box=document.getElementById('feedBody');\n    if(!box)return false;\n  }else {\n    const button=document.querySelector('#bottomNav [data-tab=\"chats\"]');\n    if(button&&!button.classList.contains('active')){button.click();return false;}\n    box=document.getElementById('chatList');\n  }\n  if(!box)return false;\n  const input=chat?document.getElementById('userInput'):null;\n  if(input&&state.draft){if(input.value&&input.value!==state.draft)return false;if(!input.value){input.value=state.draft;input.dispatchEvent(new Event('input',{bubbles:true}));}}\n  // Preserve a fixed message anchor even if new messages appeared below it.\n  if(state.anchor){\n    const attr=chat?'data-msg-id':'data-id';\n    const hit=[...box.querySelectorAll(chat?'.message[data-msg-id]':'.chat-item[data-id]')].find(n=>n.getAttribute(attr)===state.anchor);\n    if(!hit)return false;\n    box.scrollTop+=hit.getBoundingClientRect().top-box.getBoundingClientRect().top-Number(state.offset||0);\n  }else if(chat&&Number(state.bottom)<=10)box.scrollTop=box.scrollHeight;\n  else box.scrollTop=Math.max(0,Number(state.top)||0);\n  return true;\n }catch(_){return false;}\n})\n";
    private static void finishLiveRecovery(Activity a){
        OfflineScreen screen=savedScreen(a);
        if(screen==null){clearLiveRecovery(a);return;}
        if(screen.offlineMediaActive||screen.nativeRecording!=null||screen.nativeVideo!=null||screen.restoringPosition||
           OfflineOutboxVoice.active()||OfflineOutbox.hasDraft(a,screen.owner,screen.composeChat))return;
        final String target=screen.composeChat,tab=screen.activeTab,route=screen.original.getUrl();
        if(!sameArchiveRecovery(a,screen,target,tab,route))return;
        screen.restoringPosition=true;
        screen.offline.evaluateJavascript(ARCHIVE_POSITION,result->{
            if(!sameArchiveRecovery(a,screen,target,tab,route)){screen.restoringPosition=false;return;}
            try{
                Object value=new org.json.JSONTokener(result).nextValue();
                if(!(value instanceof org.json.JSONObject)){screen.restoringPosition=false;return;}
                org.json.JSONObject pos=(org.json.JSONObject)value;
                if(pos.optBoolean("media")||pos.toString().length()>32000){screen.restoringPosition=false;return;}
                String script=RESTORE_POSITION+"("+localScriptValue(pos.toString())+","+org.json.JSONObject.quote(target)+","+org.json.JSONObject.quote(tab)+")";
                restoreOnlineTheme(screen);
                renderLiveOutbox(a,screen.original,screen.owner);
                screen.original.evaluateJavascript(script,ready->{
                    if(!sameArchiveRecovery(a,screen,target,tab,route)||!"true".equals(ready)){screen.restoringPosition=false;return;}
                    Runnable reveal=()->{
                        if(!sameArchiveRecovery(a,screen,target,tab,route)){screen.restoringPosition=false;return;}
                        screen.offline.evaluateJavascript(ARCHIVE_POSITION,latest->{
                            screen.restoringPosition=false;
                            // A scrollbar/draft changed during the async visual fence: keep
                            // the user's original visible pane and retry with its newer position.
                            if(result.equals(latest)&&sameArchiveRecovery(a,screen,target,tab,route))clearLiveRecovery(a);
                        });
                    };
                    if(android.os.Build.VERSION.SDK_INT>=23){
                        try{screen.original.postVisualStateCallback(73,new WebView.VisualStateCallback(){
                            @Override public void onComplete(long id){reveal.run();}
                        });}catch(RuntimeException ex){screen.restoringPosition=false;}
                    }else reveal.run();
                });
            }catch(Exception e){screen.restoringPosition=false;}
        });
    }
    private static boolean sameArchiveRecovery(Activity a,OfflineScreen screen,String target,String tab,String route){
        return active.get()==a&&!a.isDestroyed()&&!a.isFinishing()&&hasConnection(a)&&savedScreen(a)==screen&&screen.authorised()&&
            !screen.offlineMediaActive&&screen.nativeVideo==null&&screen.nativeRecording==null&&target.equals(screen.composeChat)&&
            tab.equals(screen.activeTab)&&java.util.Objects.equals(route,screen.original.getUrl())&&
            !OfflineOutboxVoice.active()&&!OfflineOutbox.hasDraft(a,screen.owner,target);
    }
    private static void clearLiveRecovery(Activity a){
        STARTUP_FAILED.remove(a);SAVED_RECONNECT_AT.remove(a);RECOVERY_TARGET.remove(a);OFFLINE_CHAT_NAVIGATED.remove(a);
        removeArchiveView(a);hideOfflineFallback(a);
    }
    private static void showStartupFailure(Activity a){
        if(a.isFinishing()||a.isDestroyed())return;
        STARTUP_FAILED.put(a,Boolean.TRUE);
        WebView aiWeb=findWebView(a.getWindow().getDecorView());
        if(isAiLanding(a,aiWeb)){
            String mode=aiSurface(aiWeb==null?null:aiWeb.getUrl());
            if(mode.isEmpty())mode=AI_PENDING.get(a);
            if(AiOfflineArchive.show(a,aiWeb,mode))hideAiOffline(a);else showAiOffline(a,mode);
            return;
        }
        if(!hasConnection(a)&&verifiedLivePane(a,aiWeb)&&!OFFLINE_VIEWS.containsKey(a)){showOfflineAtLaunch(a);return;}
        if(!showMainArchive(a))showOfflineFallback(a,null);
    }
    // Android can temporarily withdraw VALIDATED while restoring a warm task.
    // Keep a verified, visible Chats list until validation settles instead of
    // mounting an offline WebView and reloading the live document a frame later.
    private static final long CHATS_RESUME_GRACE=1250L;
    private static final java.util.WeakHashMap<Activity,WarmPage> CHATS_RESUME=new java.util.WeakHashMap<>();
    private static boolean sameWarmChats(Activity a,WebView w,WarmPage page){
        if(page==null||w==null||page.web.get()!=w||!page.onlineAtPause||!"chats".equals(page.tab)||
           !mainActivity(a)||a.isDestroyed()||a.isFinishing()||!w.isShown()||w.getProgress()!=100||
           TASK_RETURNS.containsKey(a)||LAUNCH_COVERS.containsKey(a)||OFFLINE_VIEWS.containsKey(a)||
           savedScreen(a)!=null||!page.url.equals(w.getUrl())||!OfflineOutbox.ownerOk(page.owner)||
           !page.owner.equals(cacheOwner(a)))return false;
        android.net.Uri uri=android.net.Uri.parse(page.url);
        return ownsMainDocument(page.url)&&"/".equals(uri.getPath())&&uri.getEncodedFragment()==null&&
            (uri.getEncodedQuery()==null||uri.getEncodedQuery().matches("(?:tab|page)=chats"));
    }
    private static void armWarmChats(Activity a,WebView w){
        CHATS_RESUME.remove(a);
        final WarmPage page=WARM_PAGES.get(a);
        if(!sameWarmChats(a,w,page))return;
        CHATS_RESUME.put(a,page);
        final long epoch=resumedAt;
        // Touch can make a live but stale WebView repaint. Request that same
        // drawing work when the warm window returns, without dispatching input,
        // changing layout, or navigating the page.
        Runnable redraw=()->{
            if(active.get()!=a||CHATS_RESUME.get(a)!=page||epoch!=resumedAt||!sameWarmChats(a,w,page))return;
            w.postInvalidateOnAnimation();
            if(w.getParent() instanceof View)((View)w.getParent()).postInvalidateOnAnimation();
        };
        w.postOnAnimation(redraw);
        MAIN.postDelayed(redraw,110L);
        MAIN.postDelayed(()->{
            if(active.get()!=a||CHATS_RESUME.get(a)!=page||epoch!=resumedAt)return;
            CHATS_RESUME.remove(a);
            if(!hasConnection(a)&&sameWarmChats(a,w,page))updateOfflineFallback(a,w);
        },CHATS_RESUME_GRACE+25L);
    }
    private static boolean validationGrace(Activity a,WebView w){
        if(android.os.SystemClock.elapsedRealtime()-resumedAt<CHATS_RESUME_GRACE&&
           sameWarmChats(a,w,CHATS_RESUME.get(a)))return true;
        if(!inOnlineChat(w)||!OfflineOutbox.ownerOk(cacheOwner(a))||savedScreen(a)!=null||!w.isShown())return false;
        WarmPage p=WARM_PAGES.get(a);
        if(p==null)p=WARM_CHECKS.get(a);
        return p!=null&&p.web.get()==w&&p.url.equals(w.getUrl())&&
            android.os.SystemClock.elapsedRealtime()-resumedAt<2000L;
    }
    private static final String CONNECTIVITY_SURFACE="(function(){\n try{\n  if(!document.body||!document.documentElement)return 'blank';\n  const visible=n=>!!(n&&n.getClientRects().length&&getComputedStyle(n).visibility!=='hidden'&&getComputedStyle(n).display!=='none');\n  const title=(document.title||'')+' '+(document.querySelector('h1')?.innerText||'');\n  const bodyText=(document.body.innerText||'').trim();\n  // Android's built-in WebView failure uses \"Webpage not available\" and\n  // sometimes only its body contains the diagnostic. Do not classify that\n  // page (including Chromium's embedded error illustration) as live DOM.\n  const chromeError=/^web\\s*page (?:not available|unavailable)\\b/i.test(bodyText)||\n    /^(?:the )?web\\s*page (?:at .{1,700} )?could not be loaded\\b/i.test(bodyText)||\n    (/\\bnet::ERR_[A-Z_]+\\b/i.test(bodyText)&&!/\\S/.test(bodyText.split(/\\bnet::ERR_/i)[0].replace(/^.*(?:could not be loaded because:|web\\s*page not available)\\s*/is,'')));\n  if(chromeError||/web\\s*page (?:not available|unavailable)|connection timed out|ERR_|cloudflare|just a moment|attention required/i.test(title)||\n     document.querySelector('#main-frame-error,#challenge-form,.cf-error-code'))return 'blank';\n  // Leave an active photo/album viewer, attachment picker, group/settings sheet\n  // or full-screen video completely untouched until the person closes it.\n  for(const q of ['#p72-chat-photo-view','#imageGalleryOverlay.active','#attachPopup.active','#p72MultiPhotoPreview.p72-multiphoto-expanded','#lightboxOverlay.active','#groupInfoModal.active','#settingsSidebar.active','#cgFull:not([hidden])']){\n    if(visible(document.querySelector(q)))return 'keep';\n  }\n  if(document.fullscreenElement)return 'keep';\n  const chat=(new URL(location.href)).searchParams.get('chat')||'';\n  const win=document.getElementById('chatWindow'),list=document.getElementById('chatListPanel');\n  if(chat&&chat!=='0'&&visible(win)&&win.classList.contains('active'))return 'thread';\n  // Live feed/profile/other tabs already contain the viewed content. Do not\n  // replace their current DOM with a generic cached Inbox.\n  if(document.body.classList.contains('feed-mode')||document.querySelector('#feedContainer.active,.panel-tab-page.active')||\n     /^\\/(?:feed|profile|me|status|calls|notifications|chat|settings|world|tools)(?:\\/|$)/.test(location.pathname))return 'keep';\n  if(visible(list)&&document.getElementById('chatList'))return 'inbox';\n  if(bodyText.length>15||document.querySelector('img,video,input,textarea,button,nav'))return 'keep';\n  return 'blank';\n }catch(_){return 'keep';}\n})()\n";
    // Activity instances start unverified, including process recreation and
    // offline cold boots. Never put those through the warm cutover probe.
    private static final java.util.WeakHashMap<Activity,java.lang.ref.WeakReference<WebView>> VERIFIED_LIVE_PANES=new java.util.WeakHashMap<>();
    private static boolean verifiedLivePane(Activity a,WebView w){
        java.lang.ref.WeakReference<WebView> ref=VERIFIED_LIVE_PANES.get(a);
        return w!=null&&ref!=null&&ref.get()==w;
    }
    private static void rememberVerifiedLivePane(Activity a,WebView w){
        if(mainActivity(a)&&w!=null&&hasConnection(a)&&!a.isFinishing()&&!a.isDestroyed()&&isTrustedPage(w))
            VERIFIED_LIVE_PANES.put(a,new java.lang.ref.WeakReference<>(w));
    }
    private static final java.util.WeakHashMap<WebView,Boolean> CUTOVER_PROBES=new java.util.WeakHashMap<>();
    public static void showOfflineAtLaunch(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed()||
            !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||hasConnection(a))return;
        WebView web=findWebView(a.getWindow().getDecorView());
        updateAiLanding(a,web);
        if(isAiLanding(a,web)||validationGrace(a,web))return;
        if(!verifiedLivePane(a,web)||OFFLINE_VIEWS.containsKey(a)){
            // Exact former cold-launch archive/fallback order. This must also
            // run if onActivityCreated installed a placeholder before the
            // legacy Activity setContentView created its original WebView.
            if(!showMainArchive(a))showOfflineFallback(a,null);
            return;
        }
        if(SAVED_SCREENS.containsKey(a))return;
        if(web!=null&&isTrustedPage(web)&&web.isShown()&&!LAUNCH_COVERS.containsKey(a)){
            if(CUTOVER_PROBES.containsKey(web))return;
            final String route=web.getUrl();
            CUTOVER_PROBES.put(web,Boolean.TRUE);
            try{web.evaluateJavascript(CONNECTIVITY_SURFACE,result->{
                CUTOVER_PROBES.remove(web);
                if(a.isDestroyed()||a.isFinishing()||hasConnection(a)||!java.util.Objects.equals(route,web.getUrl())||SAVED_SCREENS.containsKey(a))return;
                if("\"keep\"".equals(result)){STARTUP_FAILED.remove(a);return;}
                if("\"thread\"".equals(result)||"\"inbox\"".equals(result))STARTUP_FAILED.remove(a);
                // A verified blank/error page has no visible live conversation
                // to hold as a staged background. Use the saved archive directly
                // instead of handing the Chromium error frame to its visual gate.
                else if("\"blank\"".equals(result))STARTUP_FAILED.put(a,Boolean.TRUE);
                if(!showMainArchive(a))showOfflineFallback(a,null);
            });return;}catch(RuntimeException ignored){CUTOVER_PROBES.remove(web);}
        }
        if(!showMainArchive(a))showOfflineFallback(a,null);
    }
    private static void hideOfflineFallback(Activity a){
        android.view.View v=OFFLINE_VIEWS.remove(a);
        if(v!=null&&v.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)v.getParent()).removeView(v);
    }
    private static void tryLiveFromSaved(Activity a,WebView w,boolean force){
        if(!hasConnection(a)||w==null)return;
        long now=android.os.SystemClock.elapsedRealtime();
        Long previous=SAVED_RECONNECT_AT.get(a);
        if(!force&&previous!=null&&now-previous<20000)return;
        OfflineScreen screen=savedScreen(a);
        if(screen!=null&&(screen.offlineMediaActive||screen.nativeVideo!=null||screen.nativeRecording!=null||screen.restoringPosition)&&!force)return;
        String target=screen==null?"":screen.composeChat;
        RECOVERY_TARGET.put(a,target);
        SAVED_RECONNECT_AT.put(a,now);
        w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
        if(!force&&screen!=null&&(OfflineOutbox.chatOk(target)&&target.equals(onlineThreadId(w.getUrl()))||
                target.isEmpty()&&("https://72virgin.com/".equals(w.getUrl())||"https://www.72virgin.com/".equals(w.getUrl())))){
            // Check the existing live pane first instead of forcing a reload.
            final long epoch=resumedAt;
            // A matching healthy document already exists behind the archive. Reload
            // only a verified genuinely blank page, not a delayed handoff/media viewer.
            w.evaluateJavascript(REOPEN_SURFACE_READY,status->{
                if(sameForeground(a,w,epoch)&&savedScreen(a)==screen&&screen.authorised()&&
                   target.equals(screen.composeChat)&&hasConnection(a)&&"\"blank\"".equals(status))
                    w.reload();
            });
            return;
        }
        w.loadUrl("https://72virgin.com/"+(OfflineOutbox.chatOk(target)?"?chat="+android.net.Uri.encode(target):""));
    }
    private static String onlineThreadId(String url){
        if(url==null||!warmSafeUrl(url)||!ownsMainDocument(url))return "";
        android.net.Uri u=android.net.Uri.parse(url);
        if(!"/".equals(u.getPath()))return "";
        String id=u.getQueryParameter("chat");
        return OfflineOutbox.chatOk(id)?id:"";
    }
    private static void updateOfflineFallback(Activity a,WebView w){
        if(!mainActivity(a))return;
        if(isAiLanding(a,w))return;
        if(!hasConnection(a)){
            if(validationGrace(a,w))return;
            SAVED_RECONNECT_AT.remove(a);
            RECOVERY_TARGET.remove(a);
            if(w!=null&&!Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.get(a))){
                OFFLINE_CHAT_NAVIGATED.put(a,Boolean.TRUE);
                w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_CACHE_ONLY);
            }
            if(!keepFirstThreadBeforeOffline(a,w))showOfflineAtLaunch(a);
            return;
        }
        RECENT_CUTOVERS.remove(a);
        OfflineScreen pending=savedScreen(a);
        if(pending!=null&&pending.staged&&pending.authorised()&&w==pending.original&&
           java.util.Objects.equals(pending.sourceRoute,w.getUrl())){
            removeArchiveView(a);
            OFFLINE_CHAT_NAVIGATED.remove(a);
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            return;
        }
        if(SAVED_SCREENS.containsKey(a)){
            if(cacheOwner(a)==null){
                removeArchiveView(a);
            }else{
                tryLiveFromSaved(a,w,false);
                if(w!=null)checkStartupPage(a);
                return;
            }
        }
        if(w!=null&&Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.remove(a))){
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            w.postInvalidateOnAnimation();
            // No home reload for a connectivity bounce. Preserve the active tab,
            // conversation, selection and draft as Android reconnects.
            if(OFFLINE_VIEWS.containsKey(a)&&!SAVED_SCREENS.containsKey(a)){
                final String route=w.getUrl();
                w.evaluateJavascript(REOPEN_SURFACE_READY,status->{
                    if(hasConnection(a)&&!a.isDestroyed()&&OFFLINE_VIEWS.containsKey(a)&&java.util.Objects.equals(route,w.getUrl())&&"\"blank\"".equals(status)){
                        if(isTrustedPage(w))w.reload();else w.loadUrl(MAIN_HOME);
                    }
                });
            }
        }
        if(w!=null&&(OFFLINE_VIEWS.containsKey(a)||Boolean.TRUE.equals(STARTUP_FAILED.get(a))))checkStartupPage(a);
    }
    private static final String CHAT_PHOTO_VIEWER="(function(){\n if(window.__p72OpenChatPhoto)return;\n const online=/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin),offline=location.origin==='https://offline.72virgin.invalid';\n if(!online&&!offline)return;\n const valid=s=>typeof s==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(s)&&s!=='0';\n const chatId=()=>online?new URLSearchParams(location.search).get('chat'):document.body.getAttribute('data-p72-outbox-chat');\n const create=(t,c,txt)=>{const n=document.createElement(t);if(c)n.className=c;if(txt!=null)n.textContent=txt;return n;};\n const emojis=[['❤️','Love'],['🙏','Thanks'],['👍','Like'],['😂','Laugh'],['😮','Wow'],['😢','Sad'],['👏','Clap'],['🎉','Celebrate'],['🔥','Fire'],['✨','Sparkles'],['😁','Smile'],['🤍','White heart']];\n const focus=n=>{try{n.focus({preventScroll:true});}catch(_){n.focus();}};\n const pin=(shape)=>{\n   const s=document.createElementNS('http://www.w3.org/2000/svg','svg');s.setAttribute('viewBox','0 0 24 24');s.setAttribute('aria-hidden','true');s.setAttribute('width','20');s.setAttribute('height','20');s.setAttribute('fill','none');s.setAttribute('stroke','currentColor');s.setAttribute('stroke-width','1.9');s.setAttribute('stroke-linecap','round');s.setAttribute('stroke-linejoin','round');\n   const p=document.createElementNS(s.namespaceURI,'path');p.setAttribute('d',shape);s.append(p);return s;\n };\n let active=null;\n function selectedEmoji(source){\n   if(!source||chatId()!==source.chat||!valid(source.id))return '';\n   const list=document.getElementById('messagesContainer');\n   if(!list||list.dataset.p72Chat&&list.dataset.p72Chat!==source.chat)return '';\n   const row=list.querySelector('.message.sent[data-msg-id=\"'+source.id+'\"],.message.received[data-msg-id=\"'+source.id+'\"]');\n   const reactions=row?.querySelector('.message-reactions');\n   const accepted=value=>emojis.some(r=>r[0]===value)?value:'';\n   if(!reactions)return '';\n   if(offline)return accepted(reactions.getAttribute('data-p72-own-reaction'));\n   const own=typeof currentUserId==='undefined'?'':String(currentUserId);\n   if(!own)return '';\n   try{\n     const all=JSON.parse(reactions.dataset.reactions||'[]');\n     const item=Array.isArray(all)&&all.find(a=>a&&String(a.user_id)===own&&accepted(a.reaction));\n     return item?item.reaction:'';\n   }catch(_){return '';}\n }\n function style(){\n   if(document.getElementById('p72-chat-photo-view-css'))return;\n   const s=create('style');s.id='p72-chat-photo-view-css';\n   s.textContent=`\n#p72-chat-photo-view{position:fixed;top:0;left:0;right:0;bottom:0;width:100%;height:100%;z-index:2147483646;background:#08090b;color:#fff;isolation:isolate;overflow:hidden;font:15px system-ui,sans-serif}\n#p72-chat-photo-view [hidden]{display:none!important}\n#p72-chat-photo-view button{font:inherit;color:inherit;cursor:pointer}\n#p72-chat-photo-view .p72-photo-stage{position:absolute;top:0;left:0;right:0;bottom:0;width:100%;height:100%;margin:0;padding:0;border:0;background:#08090b;display:block}\n#p72-chat-photo-view .p72-photo-expanded{width:100%;height:100%;display:block;object-fit:contain;object-position:center;user-select:none;-webkit-user-drag:none}\n#p72-chat-photo-view .p72-photo-round{min-width:42px;height:42px;padding:0;display:inline-grid;place-items:center;border:1px solid #ffffff30;border-radius:50%;background:#222830ee;color:#fff}\n#p72-chat-photo-view .p72-photo-top,#p72-chat-photo-view .p72-photo-bottom{position:absolute;left:0;right:0;padding:10px 12px;display:flex;align-items:center;gap:8px;pointer-events:none}\n#p72-chat-photo-view .p72-photo-top{top:0;padding-top:calc(10px + env(safe-area-inset-top,0px));background:linear-gradient(#08090bd1,transparent)}\n#p72-chat-photo-view .p72-photo-top .p72-photo-label{margin-right:auto;font-weight:600;padding:0 4px;text-shadow:0 1px 3px #000}\n#p72-chat-photo-view .p72-photo-bottom{bottom:0;padding-bottom:calc(12px + env(safe-area-inset-bottom,0px));background:linear-gradient(transparent,#08090bd6)}\n#p72-chat-photo-view .p72-photo-bar{min-width:0;display:flex;align-items:center;gap:4px;padding:3px 5px;border-radius:28px;background:#20272df4;width:100%;border:1px solid #ffffff20;pointer-events:auto}\n#p72-chat-photo-view .p72-photo-bar button{border:0;background:transparent}\n#p72-chat-photo-view .p72-photo-reply{flex:1;min-width:60px;text-align:left;padding:0 12px;height:42px;color:#f4f6f8}\n#p72-chat-photo-view .p72-photo-bar .p72-photo-round{font-size:20px}\n#p72-chat-photo-view .p72-photo-picker{position:absolute;left:50%;transform:translateX(-50%);bottom:calc(72px + env(safe-area-inset-bottom,0px));display:grid;grid-template-columns:repeat(6,1fr);width:92%;max-width:300px;padding:6px;background:#232831;border:1px solid #ffffff30;border-radius:20px;box-shadow:0 5px 24px #0008}\n#p72-chat-photo-view .p72-photo-current{position:absolute;right:17px;bottom:calc(69px + env(safe-area-inset-bottom,0px));z-index:1;min-width:54px;height:34px;padding:0 12px;border:1px solid #ffffff35;border-radius:20px;background:#263239ed;font-size:19px}\n#p72-chat-photo-view button[aria-pressed=true]{background:#454b60!important;box-shadow:inset 0 0 0 1px #acb1cb}\n#p72-chat-photo-view .p72-photo-picker button{background:none;border:0;border-radius:13px;height:40px;font-size:21px}\n#p72-chat-photo-view .p72-photo-top button{pointer-events:auto}\n#p72-chat-photo-view button[aria-disabled=true]{opacity:.46;cursor:default}\n#p72-chat-photo-view button:focus-visible{outline:2px solid #fff;outline-offset:1px}\n#p72-chat-photo-view .p72-photo-live{position:absolute;left:8%;right:8%;top:calc(63px + env(safe-area-inset-top,0px));color:#fff;text-shadow:0 1px 4px #000;font:12px/1.4 system-ui;text-align:center;pointer-events:none}\n`;\n   (document.head||document.documentElement).append(s);\n }\n function close(){\n   const p=active;if(!p)return false;active=null;\n   document.removeEventListener('keydown',p.key,true);if(p.reactions)p.reactions.disconnect();document.body.style.overflow=p.oldOverflow;p.box.remove();\n   if(p.previous&&p.previous.isConnected&&typeof p.previous.focus==='function'&&!p.previous.matches('input,textarea,[contenteditable=true]'))focus(p.previous);\n   return true;\n }\n function message(source){\n   if(!online||navigator.onLine===false||!/^[1-9][0-9]{0,19}$/.test(source.id)||chatId()!==source.chat)return null;\n   const list=document.getElementById('messagesContainer'),row=source.row;\n   if(!list||list.dataset.p72Chat&&list.dataset.p72Chat!==source.chat||!row||!row.isConnected||!list.contains(row)||row.getAttribute('data-msg-id')!==source.id||!row.matches('.message.sent,.message.received'))return null;\n   if(typeof selectedChatId!=='undefined'&&String(selectedChatId)!==source.chat)return null;\n   return row;\n }\n function react(source,emoji){\n   const row=message(source),bar=document.getElementById('globalReactionBar');\n   if(!row||!bar||typeof window.showReactionBar!=='function'||!emojis.some(r=>r[0]===emoji))return false;\n   let button=[...bar.querySelectorAll('button.reaction-btn[data-reaction]')].find(n=>n.dataset.reaction===emoji);\n   const temp=!button;\n   if(!button){button=create('button','reaction-btn');button.type='button';button.dataset.reaction=emoji;bar.append(button);}\n   try{window.showReactionBar(row);button.click();return true;}finally{if(temp)button.remove();}\n }\n function round(label,graphic,text){\n   const b=create('button','p72-photo-round',text);b.type='button';b.setAttribute('aria-label',label);b.title=label;if(graphic)b.append(pin(graphic));return b;\n }\n window.__p72ClosePhotoViewer=close;\n window.__p72OpenChatPhoto=function(source){\n   if(!source||!source.src||!document.body)return false;\n   close();style();\n   const box=create('section');box.id='p72-chat-photo-view';box.setAttribute('role','dialog');box.setAttribute('aria-modal','true');box.setAttribute('aria-label','Photo viewer');\n   box.style.cssText='position:fixed!important;top:0;left:0;right:0;bottom:0;width:100%;height:100%;z-index:2147483646;background:#08090b';\n   const stage=create('button','p72-photo-stage');stage.type='button';\n   const image=create('img','p72-photo-expanded');image.alt='Full chat photo';image.draggable=false;image.src=source.src;stage.append(image);\n   const top=create('div','p72-photo-top'),bot=create('div','p72-photo-bottom'),bar=create('div','p72-photo-bar'),picker=create('div','p72-photo-picker'),status=create('div','p72-photo-live');\n   status.setAttribute('role','status');status.setAttribute('aria-live','polite');\n   const x=round('Close photo','M6 6l12 12M18 6L6 18'),down=round('Download photo to Files','M12 4v11m-4-4 4 4 4-4M5 17v3h14v-3'),share=round('Share photo','M12 16V4m-4 4 4-4 4 4M6 12v7a1 1 0 001 1h10a1 1 0 001-1v-7');\n   const label=create('span','p72-photo-label',source.row.classList.contains('sent')?'You':'Photo');\n   const reply=create('button','p72-photo-reply','Reply');reply.type='button';reply.setAttribute('aria-label','Reply to photo');\n   const like=round('React Love','',emojis[0][0]), thanks=round('React Thanks','',emojis[1][0]), more=round('More reactions','M20.7 14a8.5 8.5 0 1 1-10.6-10.6M20 3v6m-3-3h6M8 14a5 5 0 0 0 8 0m-7-3h.01m5.99 0h.01');\n   const current=create('button','p72-photo-current');current.type='button';\n   like.dataset.emoji=emojis[0][0];thanks.dataset.emoji=emojis[1][0];\n   let shown=true,picking=false,picked='';\n   const paint=()=>{\n     top.hidden=bot.hidden=status.hidden=!shown;picker.hidden=!shown||!picking;current.hidden=!shown||!picked||picking;\n     more.setAttribute('aria-expanded',String(shown&&picking));stage.setAttribute('aria-label',shown?'Hide photo controls':'Show photo controls');\n   };\n   const paintSelected=()=>{\n     picked=selectedEmoji(source);current.textContent=picked;current.setAttribute('aria-label','Your reaction: '+(emojis.find(r=>r[0]===picked)?.[1]||''));\n     for(const b of [like,thanks,...picker.children])b.setAttribute('aria-pressed',String(!!picked&&b.dataset.emoji===picked));\n     paint();\n   };\n   const reportStatus=(message)=>{status.textContent=message||'';};\n   const useEmoji=e=>{if(!react(source,e))reportStatus(offline?'Connect to react':'Reaction unavailable');picking=false;paint();};\n   stage.onclick=e=>{if(!e.isTrusted)return;shown=!shown;if(!shown)picking=false;paint();focus(stage);};\n   x.onclick=e=>{if(e.isTrusted)close();};\n   like.onclick=e=>{if(e.isTrusted)useEmoji(emojis[0][0]);};\n   thanks.onclick=e=>{if(e.isTrusted)useEmoji(emojis[1][0]);};\n   more.onclick=current.onclick=e=>{if(e.isTrusted){if(offline){reportStatus('Connect to react');return;}picking=!picking;paint();}};\n   for(const [value,name] of emojis){const btn=create('button','',value);btn.type='button';btn.dataset.emoji=value;btn.setAttribute('aria-label','React '+name);btn.onclick=e=>{if(e.isTrusted)useEmoji(value);};picker.append(btn);}\n   reply.onclick=e=>{\n     if(!e.isTrusted)return;\n     const row=message(source);\n     if(!row||typeof window.startReplyToMessage!=='function'){reportStatus(offline?'Connect to reply':'Reply unavailable');return;}\n     close();window.startReplyToMessage(row,source.id);\n   };\n   top.append(x,label,down,share);bar.append(reply,like,thanks,more);bot.append(bar);box.append(stage,top,status,bot,current,picker);\n   const ui={box,source,previous:document.activeElement,oldOverflow:document.body.style.overflow,key:null,reactions:null};\n   function run(action,button){\n     if(button.getAttribute('aria-disabled')==='true'||button.getAttribute('aria-busy')==='true')return;\n     if(typeof window.__p72ChatPhotoAction!=='function'){reportStatus('Photo action unavailable');return;}\n     const callback=result=>{if(active===ui){reportStatus(result?.text);button.setAttribute('aria-busy',String(!!result?.busy));}};\n     try{if(window.__p72ChatPhotoAction(action,source,callback)===false)callback({text:'Original photo unavailable'});}\n     catch(_){callback({text:'Photo action did not finish'});}\n   }\n   down.onclick=e=>{if(e.isTrusted)run('download',down);};share.onclick=e=>{if(e.isTrusted)run('share',share);};\n   if(source.lane==='none'){for(const b of [down,share])b.setAttribute('aria-disabled','true');reportStatus('Original file unavailable for saving');}\n   ui.key=e=>{\n     if(active!==ui)return;\n     if(e.key==='Escape'){e.preventDefault();e.stopImmediatePropagation();close();return;}\n     if(e.key!=='Tab')return;\n     const list=shown?[stage,x,down,share,reply,like,thanks,more,...(!current.hidden?[current]:[]),...(picking?[...picker.children]:[])]:[stage], index=list.indexOf(document.activeElement);\n     if(index<0||e.shiftKey&&index===0||!e.shiftKey&&index===list.length-1){e.preventDefault();focus(e.shiftKey?list[list.length-1]:list[0]);}\n   };\n   active=ui;document.body.style.overflow='hidden';document.body.append(box);document.addEventListener('keydown',ui.key,true);\n   const list=document.getElementById('messagesContainer');\n   if(list&&typeof MutationObserver==='function'){\n     ui.reactions=new MutationObserver(paintSelected);\n     ui.reactions.observe(list,{subtree:true,childList:true,attributes:true,attributeFilter:['data-reactions','data-p72-own-reaction']});\n   }\n   paintSelected();focus(stage);return true;\n };\n const photos='#messagesContainer .message.sent > img,#messagesContainer .message.received > img,#messagesContainer .message.sent img.image-attachment,#messagesContainer .message.received img.image-attachment';\n document.addEventListener('click',e=>{\n   if(!e.isTrusted||!e.target||typeof e.target.closest!=='function'||e.target.closest('button,.p72-received-save-tools'))return;\n   const photo=e.target.closest(photos);\n   if(!photo||!(photo instanceof HTMLImageElement)||!photo.isConnected)return;\n   const row=photo.closest('.message'),chat=chatId(),raw=photo.currentSrc||photo.getAttribute('src');\n   if(!row||!valid(chat)||!raw)return;\n   let url;try{url=new URL(raw,location.href);}catch(_){return;}\n   let src=url.href,id=row.dataset.msgId||row.dataset.p72OutboxId||'',lane='none';\n   if(online&&valid(id)&&url.origin===location.origin&&/^\\/uploads\\/[A-Za-z0-9_./-]+$/.test(url.pathname)&&!url.pathname.includes('..')&&!url.search&&!url.hash)lane='remote';\n   if(offline){\n     const saved=photo.getAttribute('data-p72-saved-photo'),host=window.VirginOfflineOutbox;\n     const pending=url.origin===location.origin&&url.pathname.match(/^\\/queued-media\\/([0-9a-f-]{36})$/);\n     if(valid(saved)&&host?.hasSavedPhoto?.(chat,saved)){id=saved;src=new URL('/watched-image/'+id,location.href).href;lane='archive';}\n     else if(pending&&(row.dataset.p72OutboxId===pending[1]||photo.getAttribute('data-p72-materialized')==='image')){id=pending[1];lane='queue';}\n     else if(!(url.protocol==='data:'&&/^data:image\\/(?:png|jpeg|webp|gif)[;,]/i.test(raw)))return;\n   }\n   if(!['https:','blob:','data:'].includes(url.protocol))return;\n   if(window.__p72OpenChatPhoto({src,url:lane==='remote'?url.href:'',chat,id,kind:'image',lane,row})){\n     if(online&&lane==='remote')photo.setAttribute('data-p72-opened-photo-chat',chat);\n     e.preventDefault();e.stopImmediatePropagation();\n   }\n },true);\n if(offline){\n   const reports=new Map(),key=(chat,id,action)=>chat+':'+id+':'+action;\n   window.__p72ChatPhotoAction=(action,source,report)=>{\n     const host=window.VirginOfflineOutbox;\n     if(!host||typeof host.photoAction!=='function'||!['download','share'].includes(action)||!['archive','queue'].includes(source.lane))return false;\n     const k=key(source.chat,source.id,action);if(reports.has(k))return true;\n     reports.set(k,report);report({text:action==='download'?'Saving to Files…':'Preparing photo…',busy:true});\n     try{if(host.photoAction(source.chat,source.id,source.lane,action)!==false)return true;}catch(_){}\n     reports.delete(k);return false;\n   };\n   window.__p72ChatPhotoStatus=(chat,id,action,text,busy)=>{\n     const k=key(chat,id,action),report=reports.get(k);if(!report)return;\n     if(!busy)reports.delete(k);report({text,busy});\n   };\n }\n})()";
    private static final String PLAYED_MEDIA_SCAN="(function(){\n if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||!document.getElementById('chatWindow'))return null;\n const route=()=>new URLSearchParams(location.search).get('chat')||'';\n const valid=s=>typeof s==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(s)&&s!=='0';\n const mediaUrl=n=>{try{\n   const u=new URL(n.currentSrc||n.getAttribute('src')||(n.querySelector('source')||{}).src||'',location.href);\n   return /^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(u.origin)&&/^\\/uploads\\/[A-Za-z0-9_./-]+$/.test(u.pathname)&&!u.pathname.includes('..')&&!u.search&&!u.hash?u.href:'';\n }catch(_){return '';}};\n const state=window.__p72PlayedMedia||(window.__p72PlayedMedia={chat:'',tap:[],pending:new Map(),done:new Set(),installed:false});\n const syncChat=()=>{const k=route();if(state.chat!==k){state.chat=k;state.tap=[];state.pending.clear();state.done.clear();if(state.photoActions)state.photoActions.length=0;if(state.photoShares)state.photoShares.clear();}return k;};\n\n const RECEIVED='#messagesContainer .message.received[data-msg-id]';\n const buttonMedia=new WeakMap(), groups=new WeakMap();\n const glyph='<svg width=\"15\" height=\"15\" viewBox=\"0 0 24 24\" aria-hidden=\"true\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M12 3v11m-4-4 4 4 4-4M5 16v4h14v-4\"/></svg>';\n let observedBox=null, observer=null;\n function draw(row){\n   if(!row||!row.matches(RECEIVED))return;\n   const img=Array.from(row.children).find(n=>n.tagName==='IMG')||row.querySelector('img.image-attachment');\n   const options=[img].filter(n=>n&&mediaUrl(n));\n   const current=groups.get(row);\n   if(current&&current.options.length===options.length&&current.options.every((n,i)=>n===options[i]))return;\n   if(current)current.bar.remove();\n   if(!options.length){groups.delete(row);row.classList.remove('p72-received-photo');return;}\n   row.classList.add('p72-received-photo');\n   const bar=document.createElement('div');bar.className='p72-received-save-tools';bar.hidden=true;\n   for(const item of options){\n     const label='Download image to Files';\n     const b=document.createElement('button');b.type='button';b.className='p72-received-save';\n     b.title=label;b.setAttribute('aria-label',label);b.innerHTML=glyph;buttonMedia.set(b,item);bar.append(b);\n   }\n   groups.set(row,{bar,options});row.append(bar);\n }\n function decorateReceived(){\n   const box=document.getElementById('messagesContainer');\n   if(!box||observedBox===box)return;\n   if(observer)observer.disconnect();\n   observedBox=box;\n   for(const row of box.querySelectorAll('.message.received[data-msg-id]'))draw(row);\n   if(typeof MutationObserver==='function')observer=new MutationObserver(records=>{\n     const changed=new Set();\n     for(const rec of records){\n       if(rec.type==='attributes'){const r=rec.target.closest(RECEIVED);if(r)changed.add(r);continue;}\n       for(const n of rec.addedNodes){\n         if(n.nodeType!==1||n.closest('.p72-received-save-tools,.p72-received-download'))continue;\n         const r=n.closest(RECEIVED);if(r)changed.add(r);\n         for(const child of n.querySelectorAll('.message.received[data-msg-id]'))changed.add(child);\n       }\n     }\n     for(const row of changed)draw(row);\n   });\n   if(observer)observer.observe(box,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});\n }\n function installReceiverCss(){\n   document.documentElement.setAttribute('data-p72-live-received-download','');\n   const s=document.createElement('style');\n   s.textContent='html[data-p72-live-received-download] #messagesContainer .p72-received-photo{position:relative;}'+\n     'html[data-p72-live-received-download] #messagesContainer .message .p72-received-save-tools{display:flex!important;gap:4px;position:absolute;top:6px;right:6px;z-index:4;}'+\n     'html[data-p72-live-received-download] .p72-received-save{width:31px;height:31px;display:grid;place-items:center;padding:0;border:1px solid #ffffff55;border-radius:50%;background:#18242dcc;color:#fff;cursor:pointer;}'+\n     'html[data-p72-live-received-download] .p72-received-save:focus-visible{outline:2px solid #fff;outline-offset:2px;}'+\n     'html[data-p72-live-received-download] .p72-received-download[hidden]{display:block!important;}';\n   (document.head||document.documentElement).append(s);\n }\n if(!state.installed){\n   state.installed=true;installReceiverCss();state.decorate=decorateReceived;\n   state.photoActions=[];state.photoShares=new Map();\n   window.__p72ChatPhotoAction=function(action,source,report){\n     const chat=syncChat();\n     if((action!=='download'&&action!=='share')||!source||source.chat!==chat||source.kind!=='image'||source.lane!=='remote'||!valid(source.id)||!source.row||!source.row.isConnected||\n        source.row.getAttribute('data-msg-id')!==source.id||!source.row.matches('#messagesContainer .message.sent,#messagesContainer .message.received'))return false;\n     const photos=Array.from(source.row.children).filter(n=>n.tagName==='IMG').concat([...source.row.querySelectorAll('img.image-attachment')]);\n     if(!photos.some(n=>mediaUrl(n)===source.url))return false;\n     const key=source.id+':image', req={action,chat,id:source.id,kind:'image',lane:'remote',url:source.url};\n     if(action==='download'){\n       const previous=state.pending.get(key);\n       if(previous){previous.viewerReport=report;report({text:'Downloading…',busy:true});return true;}\n       if(state.photoActions.length>=4)return false;\n       state.pending.set(key,{chat,id:source.id,kind:'image',row:source.row,viewerReport:report});\n       report({text:'Downloading…',busy:true});state.photoActions.push(req);return true;\n     }\n     if(state.photoShares.has(key)){state.photoShares.set(key,report);return true;}\n     if(state.photoActions.length>=4)return false;\n     state.photoShares.set(key,report);report({text:'Preparing photo…',busy:true});state.photoActions.push(req);return true;\n   };\n   window.__p72ChatPhotoStatus=function(chat,id,action,text,busy){\n     if(syncChat()!==chat||action!=='share')return;\n     const k=id+':image',report=state.photoShares.get(k);if(!report)return;\n     if(!busy)state.photoShares.delete(k);report({text,busy});\n   };\n   function queueReceivedDownload(media,report){\n     const ownVideo='#messagesContainer .message.sent[data-msg-id]:not(.p72-local-pending):not(.uploading)';\n     const chat=syncChat(),row=media&&(media.closest(RECEIVED)||(media.tagName==='VIDEO'&&media.closest(ownVideo))),id=row&&row.getAttribute('data-msg-id');\n     const kind=media&&media.tagName==='VIDEO'?'video':'image',url=media&&mediaUrl(media),key=id+':'+kind;\n     if(!media||!media.isConnected||!/^(IMG|VIDEO)$/.test(media.tagName)||!valid(chat)||!valid(id)||!url)return false;\n     if(state.pending.has(key))return true;\n     for(const old of row.querySelectorAll('.p72-received-download[data-p72-save-kind=\"'+kind+'\"]'))old.remove();\n     const status=document.createElement('span');status.className='p72-received-download';status.hidden=true;\n     status.setAttribute('data-p72-save-kind',kind);status.setAttribute('role','status');\n     status.style.cssText='margin-top:4px;font-size:.72rem;color:var(--text-secondary,#666);white-space:normal';\n     row.append(status);\n     if(state.tap.length>=8){status.textContent='Wait for your current downloads, then retry.';return true;}\n     status.textContent='Downloading…';state.pending.set(key,{chat,id,kind,url,media,row,status,viewerReport:report,openAfter:false});state.tap.push({id,kind,url});return true;\n   }\n   window.__p72QueueVideoNativeDownload=function(requested){\n     let href;try{href=new URL(requested,location.href).href;}catch(_){return false;}\n     const matching=[...document.querySelectorAll('#messagesContainer .message.received[data-msg-id] .video-wrapper video,#messagesContainer .message.sent[data-msg-id]:not(.p72-local-pending):not(.uploading) .video-wrapper video')].filter(v=>mediaUrl(v)===href);\n     const media=matching.find(v=>{const r=v.getBoundingClientRect();return r.top<innerHeight&&r.bottom>0;})||matching[0];\n     return media?queueReceivedDownload(media):false;\n   };\n   document.addEventListener('click',e=>{\n     if(!e.isTrusted||!e.target||typeof e.target.closest!=='function')return;\n     const button=e.target.closest('button.p72-received-save'),media=button&&buttonMedia.get(button);\n     if(!media||media.tagName!=='IMG')return;\n     e.preventDefault();e.stopImmediatePropagation();queueReceivedDownload(media);\n   },true);\n   window.__p72MediaProgress=function(chat,updates){\n     if(syncChat()!==chat||!Array.isArray(updates))return;\n     for(const value of updates){\n       const key=value.id+':'+value.kind, item=state.pending.get(key);\n       if(!item)continue;\n       if(!item.row.isConnected){state.pending.delete(key);continue;}\n       const status=(text,busy)=>{if(item.status)item.status.textContent=text;if(item.viewerReport)item.viewerReport({text,busy});};\n       const percent=Number(value.percent);\n       if(value.state==='downloading'){status(percent>=0?'Downloading '+percent+'%':'Downloading…',true);continue;}\n       if(value.state==='saving'){status('100% · Saving to Gallery…',true);continue;}\n       state.pending.delete(key);\n       if(value.state==='saved'||value.state==='gallery_unavailable'){\n         state.done.add(key);\n         status(value.state==='saved'?('Saved to Gallery'+(value.path?' · '+value.path:'')):'Downloaded · Gallery unavailable',false);\n         if(value.state==='saved'&&item.kind==='video'&&item.status){const mark=item.status;setTimeout(()=>{if(mark.isConnected)mark.remove();},2600);}\n\n       }else status(value.state==='too_large'?'Too large to save offline':'Download did not finish. Tap to retry.',false);\n     }\n   };\n }\n const chat=syncChat();\n if(!valid(chat))return null;\n if(state.decorate)state.decorate();\n const watched=[];\n for(const n of document.querySelectorAll('#messagesContainer .message[data-msg-id]:not(.p72-local-pending) .video-wrapper video')){\n   if(watched.length>=8)break;\n   if(!n.played||!n.played.length||n.played.end(n.played.length-1)<.12)continue;\n   const row=n.closest('.message[data-msg-id]'),id=row&&row.getAttribute('data-msg-id'),url=mediaUrl(n);\n   if(valid(id)&&url)watched.push({id,url});\n }\n function voiceSource(bubble,id){\n   if(!bubble)return '';\n   const stored=(typeof _voiceMessages!=='undefined'&&_voiceMessages[id])||null;\n   return bubble.getAttribute('data-voice-url')||stored?.audioUrl||\n          bubble.querySelector('audio')?.getAttribute('src')||bubble.querySelector('audio source')?.getAttribute('src')||'';\n }\n const confirmed=[];\n const validId=id=>/^[1-9][0-9]{0,19}$/.test(id||'');\n const header=document.querySelector('#chatWindowHeader'),stack=document.getElementById('messagesContainer');\n const active=document.getElementById('chatWindow')?.classList.contains('active');\n const known=header?.dataset.p72HeaderChat||stack?.dataset.p72Chat||String(window._phpRenderedChatId||'');\n if(active&&(!known||known===chat)&&stack){\n   const owner=typeof currentUserId==='undefined'?'':String(currentUserId);\n   const candidates=[...stack.querySelectorAll('.message[data-msg-id]:not(.uploading):not(.p72-local-pending):not([data-optimistic=\"1\"])')].slice(-48).reverse();\n   const storage=new Set();\n   const offer=(id,kind,url)=>{\n     const key=id+':'+kind;\n     if(!url||storage.has(key)||confirmed.filter(x=>x.kind===kind).length>=4)return;\n     storage.add(key);confirmed.push({id,kind,url});\n   };\n   for(const row of candidates){\n     const id=row.dataset.msgId;\n     if(!validId(id))continue;\n     const raw=voiceSource(row.querySelector('.voice-message-bubble'),id);\n     if(!raw)continue;\n     try{\n       const u=new URL(raw,location.origin+'/');\n       if(u.origin===location.origin&&/^[/]uploads[/]voice_[A-Za-z0-9_-]{1,120}[.](?:webm|ogg|m4a|mp3|wav)$/i.test(u.pathname)&&!u.search&&!u.hash)\n         offer(id,'audio',u.href);\n     }catch(_){}\n   }\n   for(const row of candidates){\n     const id=row.dataset.msgId;\n     if(!validId(id)||!row.matches('.sent,.received'))continue;\n     const photo=row.querySelector('img.image-attachment,:scope > img[alt=\"Image\"],:scope > img[onclick*=\"openLightbox\"]');\n     const video=row.querySelector('.video-wrapper video');\n     const owned=owner&&row.classList.contains('sent')&&row.dataset.senderId===owner&&row.dataset.receiverId===chat;\n     const opened=photo?.getAttribute('data-p72-opened-photo-chat')===chat&&\n       row.querySelectorAll('img.image-attachment,:scope > img[alt=\"Image\"],:scope > img[onclick*=\"openLightbox\"]').length===1;\n     if(photo&&(owned||opened))offer(id,'image',mediaUrl(photo));\n     if(video)offer(id,'video',mediaUrl(video));\n   }\n }\n return {chat,watched,confirmed,photoActions:state.photoActions.splice(0,4),taps:state.tap.splice(0,8),waiting:[...state.pending.values()].slice(0,40).map(x=>({id:x.id,kind:x.kind}))};\n})()";
    private static final String OFFLINE_PLAYED_MEDIA="(function(){\n const host=window.VirginOfflineOutbox,chat=document.body.getAttribute('data-p72-outbox-chat');\n if(!host||!chat)return;\n // Match the already sized online video wrapper, not the dimensions of the\n // low-resolution cached JPEG or any generic chat-image constraints.\n function fitFrame(n){\n   const css={width:'100%',height:'100%','max-width':'none','max-height':'none','min-width':'0','min-height':'0',margin:'0',padding:'0',border:'0','border-radius':'inherit','box-sizing':'border-box','object-fit':'contain'};\n   for(const [name,value] of Object.entries(css))n.style.setProperty(name,value,'important');\n }\n let inline=null;\n function frameBounds(wrapper){\n   const b=wrapper.getBoundingClientRect(), scroller=wrapper.closest('#messagesContainer'), s=scroller?.getBoundingClientRect();\n   return [b.left,b.top,b.width,b.height,s?.left??0,s?.top??0,s?.right??innerWidth,s?.bottom??innerHeight,innerWidth]\n       .map(n=>Math.round(n*10)/10).join(',');\n }\n function closeInline(id){\n   const q=inline;if(!q||q.id!==id)return;\n   inline=null;cancelAnimationFrame(q.raf);\n   q.row?.removeEventListener('p72-offline-folded',q.fold);\n   q.play.disabled=false;q.play.hidden=false;q.play.style.display='';q.play.removeAttribute('aria-busy');q.play.textContent='▶';\n }\n window.__p72InlineVideoClosed=closeInline;\n window.__p72InlineVideoReady=id=>{\n   if(inline?.id!==id)return;\n   inline.play.hidden=true;inline.play.style.display='none';inline.play.removeAttribute('aria-busy');\n };\n function startInline(wrapper,play,id){\n   if(typeof host.openInlineSavedVideo!=='function')return false;\n   const b=frameBounds(wrapper), resume=Number(wrapper.getAttribute('data-p72-offline-video-position')||0);\n   if(!host.openInlineSavedVideo(chat,id,Math.max(0,Math.round(resume)),b))return false;\n   if(inline)closeInline(inline.id);\n   wrapper.removeAttribute('data-p72-offline-video-expiry');\n   wrapper.removeAttribute('data-p72-offline-video-position');\n   play.disabled=true;play.setAttribute('aria-busy','true');play.textContent='…';\n   const row=wrapper.closest('.message');\n   const q={id,wrapper,play,row,box:b,raf:0,fold:()=>{\n     if(inline!==q)return;\n     host.closeInlineSavedVideo(chat,id);closeInline(id);\n   }};\n   inline=q;\n   row?.addEventListener('p72-offline-folded',q.fold,{once:true});\n   function align(){\n     if(inline!==q)return;\n     if(!wrapper.isConnected||row?.classList.contains('p72-media-folded')){q.fold();return;}\n     const bounds=frameBounds(wrapper);\n     if(bounds!==q.box){q.box=bounds;host.moveInlineSavedVideo(chat,id,bounds);}\n     q.raf=requestAnimationFrame(align);\n   }\n   q.raf=requestAnimationFrame(align);\n   return true;\n }\n function mount(wrapper){\n   const id=wrapper.getAttribute('data-p72-watched');\n   if(!id||!(/^[A-Za-z0-9_-]{1,100}$/).test(id))return;\n   const owned=wrapper.hasAttribute('data-p72-owned-video');\n   let preview=wrapper.querySelector(':scope > img,:scope > span');\n   if(preview?.tagName==='IMG')fitFrame(preview);\n   const watched=host.hasWatched(chat,id);\n   function poster(flavor){\n     const current=wrapper.querySelector(':scope > img,:scope > span');\n     if(current?.dataset.p72Poster==='poster-sharp'||current?.dataset.p72Poster===flavor\n        ||wrapper.dataset.p72PendingPoster===flavor)return;\n     const next=document.createElement('img');\n     wrapper.dataset.p72PendingPoster=flavor;\n     next.alt='Video thumbnail';next.dataset.p72Poster=flavor;fitFrame(next);\n     next.onerror=()=>{\n       if(wrapper.dataset.p72PendingPoster===flavor)delete wrapper.dataset.p72PendingPoster;\n       if(flavor==='poster-sharp'&&owned&&typeof host.savedVideoPoster==='function'){\n         const prior=host.savedVideoPoster(chat,id);\n         if(prior==='poster'||prior==='poster-visible')poster(prior);\n       }\n     };\n     next.onload=()=>{\n       if(wrapper.dataset.p72PendingPoster===flavor)delete wrapper.dataset.p72PendingPoster;\n       if(!wrapper.isConnected)return;\n       const prior=wrapper.querySelector(':scope > img,:scope > span');\n       if(prior?.dataset.p72Poster==='poster-sharp'&&flavor!=='poster-sharp')return;\n       const active=wrapper.querySelector(':scope > video[data-p72-visual]');\n       if(active){\n         next.hidden=true;next.style.setProperty('display','none','important');\n         if(!active.poster)active.poster=next.src;\n       }\n       if(prior)prior.replaceWith(next);else wrapper.prepend(next);\n     };\n     next.src='/watched-'+flavor+'/'+id;\n   }\n   if(watched)poster('poster-sharp');\n   else if(owned&&typeof host.savedVideoPoster==='function'){\n     const legacy=host.savedVideoPoster(chat,id);\n     if(legacy==='poster'||legacy==='poster-visible')poster(legacy);\n   }\n   if(!watched||wrapper.querySelector('button[data-p72-saved-play]'))return;\n   const play=document.createElement('button');\n   play.type='button';play.textContent='▶';play.dataset.p72SavedPlay='1';play.setAttribute('aria-label','Play saved video');\n   play.style.cssText='position:absolute;top:50%;left:50%;transform:translate(-50%,-50%);z-index:2;border:0;border-radius:50%;background:rgba(18,18,18,.68);color:white;width:64px;height:64px;padding:0;font-size:23px';\n   wrapper.append(play);\n   play.addEventListener('click',e=>{\n     e.preventDefault();e.stopPropagation();\n     if(play.disabled||startInline(wrapper,play,id))return;\n     const preview=wrapper.querySelector(':scope > img,:scope > span');\n     const video=document.createElement('video');\n     video.setAttribute('data-p72-visual','1');video.preload='auto';video.playsInline=true;video.controls=false;\n     video.style.cssText='width:100%;height:100%;object-fit:contain;min-height:0;max-height:none;display:block;background:#1a1a2e';\n     if(preview?.tagName==='IMG')video.poster=preview.src;\n     video.style.display='none';\n     play.disabled=true;play.setAttribute('aria-busy','true');\n     const onFold=()=>{if(video.currentTime>0)wrapper.setAttribute('data-p72-offline-video-position',String(Math.round(video.currentTime*1000)));video.pause();restore();};\n     let retry=false,disposed=false,timer=0,objectUrl='',request=null;\n     const restore=()=>{\n       if(disposed)return;\n       disposed=true;clearTimeout(timer);request?.abort();\n       wrapper.closest('.message')?.removeEventListener('p72-offline-folded',onFold);\n       video.pause();video.removeAttribute('src');video.load();video.remove();\n       if(objectUrl)URL.revokeObjectURL(objectUrl);\n       const current=wrapper.querySelector(':scope > img,:scope > span');\n       if(current){current.hidden=false;current.style.removeProperty('display');}\n       play.hidden=false;play.style.display='';play.disabled=false;play.removeAttribute('aria-busy');\n     };\n     const loadLocalBlob=async()=>{\n       if(disposed||retry||advanced)return;\n       retry=true;clearTimeout(timer);\n       // Some Android WebViews leave a synthetic-origin media range at 0:00.\n       // Retry with complete, bounded bytes from the app's private archive.\n       request=new AbortController();\n       timer=setTimeout(restore,9000);\n       try{\n         const response=await fetch('/watched-video/'+id,{cache:'no-store',signal:request.signal});\n         const mime=(response.headers.get('content-type')||'').split(';')[0].toLowerCase();\n         const length=Number(response.headers.get('content-length'));\n         if(response.status!==200||!/^video[/](mp4|webm|ogg)$/.test(mime)||!Number.isSafeInteger(length)||length<16||length>25165824||!response.body)throw Error('Archive unavailable');\n         const reader=response.body.getReader(),parts=[];let total=0;\n         for(;;){\n           const {done,value}=await reader.read();\n           if(done)break;\n           total+=value.byteLength;\n           if(total>length){await reader.cancel();throw Error('Archive size invalid');}\n           parts.push(value);\n         }\n         if(total!==length)throw Error('Archive incomplete');\n         if(disposed||!video.isConnected){restore();return;}\n         if(advanced){clearTimeout(timer);return;}\n         objectUrl=URL.createObjectURL(new Blob(parts,{type:mime}));\n         video.src=objectUrl;\n         if(resume>0)video.addEventListener('loadedmetadata',seekSaved,{once:true});\n         const result=video.play();if(result?.catch)result.catch(()=>{if(video.error)restore();});\n       }catch(_){restore();}\n     };\n     video.addEventListener('error',()=>{if(retry){if(objectUrl)restore();}else loadLocalBlob();});\n     let advanced=false, playableAt=null;\n     video.addEventListener('playing',()=>{if(playableAt===null)playableAt=video.currentTime;});\n     video.addEventListener('seeking',()=>{if(!advanced)playableAt=video.currentTime;});\n     video.addEventListener('timeupdate',()=>{\n       if(advanced||playableAt===null||video.currentTime-playableAt<.045)return;\n       advanced=true;clearTimeout(timer);\n       const old=wrapper.querySelector(':scope > img,:scope > span');\n       if(old){old.hidden=true;old.style.setProperty('display','none','important');}\n       play.hidden=true;play.style.display='none';play.removeAttribute('aria-busy');\n       video.style.display='block';video.controls=true;\n     });\n     wrapper.closest('.message')?.addEventListener('p72-offline-folded',onFold,{once:true});\n     const resume=+(wrapper.getAttribute('data-p72-offline-video-position')||0)/1000;\n     wrapper.removeAttribute('data-p72-offline-video-expiry');\n     wrapper.removeAttribute('data-p72-offline-video-position');\n     const seekSaved=()=>{if(isFinite(video.duration)&&resume<video.duration)video.currentTime=resume;};\n     if(resume>0)video.addEventListener('loadedmetadata',seekSaved,{once:true});\n     video.src='/watched-video/'+id;\n     wrapper.append(video);\n     timer=setTimeout(()=>{if(!advanced)loadLocalBlob();},2800);\n     try{const p=video.play();if(p&&typeof p.catch==='function')p.catch(()=>{if(video.error)loadLocalBlob();});}\n     catch(_){loadLocalBlob();}\n   });\n   if(+(wrapper.getAttribute('data-p72-offline-video-expiry')||0)>Date.now()&&\n      typeof host.openInlineSavedVideo!=='function'&&!wrapper.closest('.p72-media-folded'))play.click();\n }\n const all=[...document.querySelectorAll('.video-wrapper[data-p72-watched]')];\n window.__p72RefreshSavedVideos=function(){\n   for(const wrapper of all){\n     const r=wrapper.getBoundingClientRect();\n     if(r.bottom>=-200&&r.top<=innerHeight+200)mount(wrapper);\n   }\n };\n if(typeof IntersectionObserver==='function'){\n   const reader=new IntersectionObserver(rows=>{for(const row of rows){if(row.isIntersecting){reader.unobserve(row.target);mount(row.target);}}},{rootMargin:'140px 0px'});\n   for(const n of all)reader.observe(n);\n }else for(const n of all.slice(-16))mount(n);\n function originalPhoto(n){\n   const row=n.closest('.message');\n   if(row&&row.querySelectorAll('img[data-p72-saved-photo]').length>1)return;\n   const id=n.getAttribute('data-p72-saved-photo');\n   if(!/^[A-Za-z0-9_-]{1,100}$/.test(id||'')||!host.hasSavedPhoto(chat,id))return;\n   const previous=n.getAttribute('src'), original='/watched-image/'+id;\n   if(previous===original)return;\n   const probe=new Image();\n   probe.onload=()=>{\n     if(!n.isConnected||n.getAttribute('src')!==previous)return;\n     if(!previous)n.style.cssText+=';max-width:100%;max-height:400px;height:auto;object-fit:contain';\n     n.alt=n.alt||'Saved image';n.removeAttribute('srcset');n.removeAttribute('sizes');\n     n.src=original;\n   };\n   probe.src=original; // Keep the low-res fallback visible until the source has decoded.\n }\n const photos=[...document.querySelectorAll('img[data-p72-saved-photo]')];\n if(typeof IntersectionObserver==='function'){\n   const photoWatch=new IntersectionObserver(entries=>{\n     for(const entry of entries)if(entry.isIntersecting){photoWatch.unobserve(entry.target);originalPhoto(entry.target);}\n   },{rootMargin:'140px 0px'});\n   photos.forEach(n=>photoWatch.observe(n));\n }else photos.slice(-16).forEach(originalPhoto);\n})()";
    private static final java.util.WeakHashMap<WebView,Boolean> VIDEO_DOWNLOAD_ROUTED=new java.util.WeakHashMap<>();
    private static void ensureVideoDownloadRouting(Activity a,WebView w){
        if(!mainActivity(a)||w==null||VIDEO_DOWNLOAD_ROUTED.containsKey(w))return;
        try{
            Class<?> t=Class.forName(a.getClass().getName()+"$3",false,a.getClass().getClassLoader());
            java.lang.reflect.Constructor<?> ctor=t.getDeclaredConstructor(a.getClass());
            ctor.setAccessible(true);
            Object raw=ctor.newInstance(a);
            if(!(raw instanceof android.webkit.DownloadListener))return;
            android.webkit.DownloadListener base=(android.webkit.DownloadListener)raw;
            w.setDownloadListener((url,agent,disposition,mime,length)->{
                final String page=w.getUrl(),owner=cacheOwner(a);
                Runnable legacy=()->base.onDownloadStart(url,agent,disposition,mime,length);
                if(a.isDestroyed()||a.isFinishing())return;
                if(!OfflineOutbox.ownerOk(owner)||!hasConnection(a)||!inOnlineChat(w)||savedScreen(a)!=null||
                   url==null||url.length()>560||url.contains("..")||!url.matches("https://(?:www\\.)?72virgin\\.com/uploads/[A-Za-z0-9_./-]+")){
                    legacy.run();return;
                }
                try{
                    w.evaluateJavascript("(function(){return typeof window.__p72QueueVideoNativeDownload==='function'&&window.__p72QueueVideoNativeDownload("+
                        org.json.JSONObject.quote(url)+");})()",answer->{
                            if(a.isDestroyed()||a.isFinishing()||!java.util.Objects.equals(page,w.getUrl())||!owner.equals(cacheOwner(a)))return;
                            if(!"true".equals(answer))legacy.run();
                        });
                }catch(RuntimeException ex){legacy.run();}
            });
            VIDEO_DOWNLOAD_ROUTED.put(w,true);
        }catch(ReflectiveOperationException|RuntimeException ignored){}
    }
    private static void notifyPhotoAction(WebView w,String chat,String id,String action,String message){
        if(w==null)return;
        try{w.evaluateJavascript("if(window.__p72ChatPhotoStatus)window.__p72ChatPhotoStatus("+
            org.json.JSONObject.quote(chat)+","+org.json.JSONObject.quote(id)+","+org.json.JSONObject.quote(action)+","+
            org.json.JSONObject.quote(message==null?"":message)+",false);",null);}catch(RuntimeException ignored){}
    }
    private static final String NATIVE_INBOX_VIDEO_LAYOUT = "(function(){\n if(window.__p72NativeVideoLayoutV1||!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin))return;\n const chat=document.getElementById('chatWindow');\n if(!chat)return;\n window.__p72NativeVideoLayoutV1=true;\n const geometry=new Map(), bound=new WeakSet();\n const watchedShells=new WeakSet(), reservedHeights=new WeakMap();\n const selector='#messagesContainer .message .video-wrapper > video';\n const css=document.createElement('style');\n css.textContent='#messagesContainer .video-wrapper[data-p72-native-video-size=\"1\"]:not([data-p72-ready]){display:flex!important;min-height:0!important}#messagesContainer .video-wrapper[data-p72-native-video-size=\"1\"]:not([data-p72-ready])>video{width:100%!important;height:100%!important;min-width:0;min-height:0!important;object-fit:contain}';\n css.textContent+=\"#messagesContainer .video-wrapper>video[data-p72-idle-controls]::-webkit-media-controls{display:none!important}\";\n css.textContent+=\"#messagesContainer .video-wrapper>.p72-inbox-idle-play{position:absolute;top:50%;left:50%;transform:translate(-50%,-50%);display:grid;place-items:center;width:56px;height:56px;padding:0;border:0;border-radius:50%;background:rgba(18,18,18,.66);color:white;cursor:pointer;z-index:2;touch-action:manipulation}#messagesContainer .video-wrapper>.p72-inbox-idle-play::after{content:\\\"\\\";border-top:9px solid transparent;border-bottom:9px solid transparent;border-left:14px solid currentColor;margin-left:3px}\";\n document.head.append(css);\n function key(video){\n  try{\n   const raw=video.getAttribute('src')||video.querySelector('source')?.getAttribute('src');\n   if(!raw)return '';\n   const url=new URL(raw.startsWith('uploads/')?'/'+raw:raw,location.origin);\n   return url.origin===location.origin&&/^\\/uploads\\/[A-Za-z0-9_./-]+\\.(mp4|webm|mov|m4v)$/i.test(url.pathname)\n     && !url.search&&!url.hash ?url.href:'';\n  }catch(_){return '';}\n }\n function scroller(){return document.getElementById('chatContainer');}\n function atBottom(n){return n&&n.clientHeight>0&&n.scrollHeight-n.scrollTop-n.clientHeight<=12;}\n const region=document.getElementById('chatContainer'), box=document.getElementById('messagesContainer');\n let previous=null, last=null, guard=null, frame=0;\n function thread(){\n  if(!region||!box||!chat.classList.contains('active')||!region.clientHeight)return '';\n  const route=new URLSearchParams(location.search).get('chat');\n  const rendered=box.dataset.p72Chat;\n  if(route&&rendered&&route!==rendered)return '';\n  return route||rendered||'';\n }\n function gap(){return Math.max(0,region.scrollHeight-region.clientHeight-region.scrollTop);}\n function clearGuard(){guard=null;if(frame)cancelAnimationFrame(frame);frame=0;}\n function settle(){\n  if(!guard||guard.id!==thread()||!box.querySelector(selector)||performance.now()>guard.until){clearGuard();return;}\n  if(Math.abs(gap()-guard.gap)>1)region.scrollTo({top:region.scrollHeight-region.clientHeight-guard.gap,behavior:'instant'});\n }\n function track(rerender=false){\n  const id=thread();\n  if(!id){if(last)previous=last;last=null;clearGuard();return;}\n  const known=[...box.querySelectorAll(selector)].some(v=>geometry.has(key(v)));\n  if(previous&&previous.id!==id)previous=null;\n  if(!known)return;\n  if(previous||rerender){\n   const anchor=previous||last;const resume=anchor?.id===id&&anchor.gap<=12;\n   previous=null;\n   if(resume){\n    guard={id,gap:anchor.gap,until:performance.now()+400};\n    const tick=()=>{frame=0;settle();if(guard)frame=requestAnimationFrame(tick);};\n    if(!frame)frame=requestAnimationFrame(tick);\n   }\n  }\n  settle();\n  last={id,gap:guard?guard.gap:gap()};\n }\n if(region&&box){\n  const free=()=>{if(guard)clearGuard();if(previous)previous=null;};\n  for(const name of ['wheel','touchmove','pointerdown','keydown'])region.addEventListener(name,free,{capture:true,passive:true});\n  region.addEventListener('scroll',()=>{const id=thread();if(id&&last?.id===id&&!guard)last.gap=gap();},{passive:true});\n  new ResizeObserver(()=>{if(guard)settle();}).observe(box);\n }\n // A flex wrapper's aspect-ratio alone is only a preferred size. The\n // unloaded controls/poster can impose their intrinsic 180px height.\n // Lock the real rendered width × original ratio for the same first frame.\n function clearReservedHeight(shell){\n  const held=reservedHeights.get(shell);if(!held)return;\n  reservedHeights.delete(shell);\n  for(const name of ['height','min-height']){\n   const assigned=name==='height'?held.value:'0px';\n   const prior=held.prior[name];\n   if(shell.style.getPropertyValue(name)===assigned&&shell.style.getPropertyPriority(name)==='important'){\n    if(prior.value)shell.style.setProperty(name,prior.value,prior.priority);\n    else shell.style.removeProperty(name);\n   }\n  }\n }\n function reserveHeight(shell,d){\n  if(shell.hasAttribute('data-p72-ready')){clearReservedHeight(shell);return;}\n  const actualWidth=shell.getBoundingClientRect().width;\n  if(!actualWidth)return;\n  const value=Math.min(400,actualWidth*d.h/d.w)+'px';\n  let held=reservedHeights.get(shell);\n  if(!held){const prior={};for(const name of ['height','min-height'])prior[name]={value:shell.style.getPropertyValue(name),priority:shell.style.getPropertyPriority(name)};\n   held={prior,value:''};reservedHeights.set(shell,held);}\n  if(held.value!==value||shell.style.getPropertyValue('height')!==value||shell.style.getPropertyPriority('height')!=='important'){\n   held.value=value;shell.style.setProperty('height',value,'important');\n  }\n  if(shell.style.getPropertyValue('min-height')!=='0px'||shell.style.getPropertyPriority('min-height')!=='important')\n   shell.style.setProperty('min-height','0px','important');\n }\n function apply(video,d){\n  const shell=video.parentElement;\n  if(!shell||!shell.matches('.video-wrapper')||!video.isConnected)return;\n  const width=Math.min(d.w,320,400*d.w/d.h)+'px', ratio=d.w+' / '+d.h;\n  if(shell.style.width===width&&shell.style.aspectRatio===ratio&&shell.dataset.p72NativeVideoSize==='1'){reserveHeight(shell,d);return;}\n  const region=scroller(), pinned=region?.contains(video)&&atBottom(region);\n  const offset=pinned?Math.max(0,region.scrollHeight-region.clientHeight-region.scrollTop):0;\n  shell.style.width=width;\n  shell.style.aspectRatio=ratio;\n  shell.dataset.p72NativeVideoSize='1';\n  reserveHeight(shell,d);\n  if(pinned)region.scrollTo({top:region.scrollHeight-region.clientHeight-offset,behavior:'instant'});\n }\n // Chromium's loading panel is internal to its media controls. Keep those\n // controls visually hidden so Android keeps fetching metadata before playback.\n function useIdlePlay(video,shell){\n  if(!video.controls||!video.paused||video.currentTime>0.02||video.autoplay||\n     shell.hasAttribute('data-p72-watched')||shell.querySelector('button')||\n     video.closest('.uploading,.sending,[data-optimistic=\"1\"]'))return;\n  const play=document.createElement('button');\n  play.type='button';play.className='p72-inbox-idle-play';play.setAttribute('aria-label','Play video');\n  const nativeControls=()=>{\n   play.remove();\n   video.removeAttribute('data-p72-idle-controls');\n  };\n  video.setAttribute('data-p72-idle-controls','1');\n  shell.append(play);\n  video.addEventListener('play',nativeControls,{once:true});\n  play.addEventListener('click',event=>{\n   event.preventDefault();event.stopPropagation();\n   const row=video.closest('.message');\n   if(!video.isConnected||row?.classList.contains('p72-media-folded'))return;\n   nativeControls();\n   try{video.play()?.catch(()=>{});}catch(_){}\n  },{once:true});\n }\n function observeVideo(video){\n  const k=key(video);if(!k)return;\n  const known=geometry.get(k);\n  if(known)apply(video,known);\n  const shell=video.parentElement;\n  if(!watchedShells.has(shell)){\n   watchedShells.add(shell);\n   const readSizedPoster=()=>{\n    if(shell.hasAttribute('data-p72-ready'))clearReservedHeight(shell);\n    if(!video.isConnected||video.videoWidth||geometry.has(k)||shell.dataset.p72Ready!=='1')return;\n    const parts=shell.style.aspectRatio.split('/').map(Number);\n    const [w,h]=parts;if(parts.length!==2||!Number.isInteger(w)||!Number.isInteger(h)||w<1||h<1||Math.max(w,h)>32768)return;\n    geometry.set(k,{w,h});\n    if(geometry.size>64)geometry.delete(geometry.keys().next().value);\n    apply(video,{w,h});track();\n   };\n   new MutationObserver(readSizedPoster).observe(shell,{attributes:true,attributeFilter:['style','data-p72-ready']});\n   readSizedPoster();\n  }\n  if(bound.has(video))return;\n  bound.add(video);\n  useIdlePlay(video,shell);\n  const remember=()=>{\n   if(!video.isConnected||key(video)!==k)return;\n   const w=video.videoWidth,h=video.videoHeight;\n   if(!Number.isInteger(w)||!Number.isInteger(h)||w<1||h<1||Math.max(w,h)>32768)return;\n   geometry.delete(k);geometry.set(k,{w,h});\n   if(geometry.size>64)geometry.delete(geometry.keys().next().value);\n   apply(video,{w,h});track();\n  };\n  video.addEventListener('loadedmetadata',remember);\n  video.addEventListener('resize',remember);\n  remember();\n }\n function scan(root){\n  if(root.nodeType!==1||!root.isConnected)return;\n  if(root.matches(selector))observeVideo(root);\n  else root.querySelectorAll(selector).forEach(observeVideo);\n }\n scan(chat);track();\n new MutationObserver(records=>{\n  for(const e of records)for(const node of e.addedNodes)scan(node);\n  const replaced=records.some(e=>e.target===box&&e.type==='childList'&&e.addedNodes.length&&\n   [...e.removedNodes].some(n=>n.nodeType===1&&(n.matches('video')||n.querySelector('.video-wrapper > video'))));\n  if(records.some(e=>e.type==='childList'||e.target===chat||e.target===box))track(replaced);\n }).observe(chat,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden','data-p72-chat']});\n window.addEventListener('resize',()=>{chat.querySelectorAll(selector).forEach(v=>{const d=geometry.get(key(v));if(d)apply(v,d);});track();},{passive:true});\n window.addEventListener('popstate',()=>track());\n})();\n";
    private static void checkPlayedMedia(Activity a,WebView web,String owner){
        if(web==null||!OfflineOutbox.ownerOk(owner)||!hasConnection(a))return;
        String expected=web.getUrl();
        if(expected==null||!(expected.startsWith("https://72virgin.com/")||expected.startsWith("https://www.72virgin.com/")))return;
        try{
            web.evaluateJavascript(NATIVE_INBOX_VIDEO_LAYOUT+";\n"+CHAT_PHOTO_VIEWER+";\n"+PLAYED_MEDIA_SCAN,result->{
                if(result==null||result.length()>20000||"null".equals(result)||active.get()!=a||
                   !expected.equals(web.getUrl())||!owner.equals(cacheOwner(a)))return;
                try{
                    org.json.JSONObject data=new org.json.JSONObject(result);
                    String chat=data.optString("chat");
                    if(!OfflineOutbox.chatOk(chat)||!chat.equals(android.net.Uri.parse(expected).getQueryParameter("chat")))return;
                    ensureVideoDownloadRouting(a,web);
                    org.json.JSONArray actions=data.optJSONArray("photoActions");
                    for(int i=0;actions!=null&&i<Math.min(actions.length(),4);i++){
                        org.json.JSONObject action=actions.optJSONObject(i);
                        if(action==null||!chat.equals(action.optString("chat"))||!"image".equals(action.optString("kind"))||!"remote".equals(action.optString("lane")))continue;
                        String id=action.optString("id"),url=action.optString("url"),op=action.optString("action");
                        if("download".equals(op))PlayedVideoArchive.tapped(a,owner,chat,id,"image",url);
                        else if("share".equals(op))PlayedVideoArchive.photoAction(a,owner,chat,id,"remote",url,true,
                            ()->active.get()==a&&expected.equals(web.getUrl())&&owner.equals(cacheOwner(a)),
                            message->{if(expected.equals(web.getUrl()))notifyPhotoAction(web,chat,id,"share",message);});
                    }
                    org.json.JSONArray taps=data.optJSONArray("taps"),seen=data.optJSONArray("watched"),wait=data.optJSONArray("waiting");
                    for(int i=0;taps!=null&&i<Math.min(taps.length(),8);i++){
                        org.json.JSONObject item=taps.optJSONObject(i);if(item==null)continue;
                        PlayedVideoArchive.tapped(a,owner,chat,item.optString("id"),item.optString("kind"),item.optString("url"));
                    }
                    for(int i=0;seen!=null&&i<Math.min(seen.length(),8);i++){
                        org.json.JSONObject item=seen.optJSONObject(i);if(item==null)continue;
                        PlayedVideoArchive.remember(a,owner,chat,item.optString("id"),item.optString("url"));
                    }
                    org.json.JSONArray confirmed=data.optJSONArray("confirmed");
                    for(int i=0;confirmed!=null&&i<Math.min(confirmed.length(),12);i++){
                        org.json.JSONObject item=confirmed.optJSONObject(i);if(item==null)continue;
                        String id=item.optString("id"),kind=item.optString("kind");
                        if(!id.matches("[1-9][0-9]{0,19}")||!("audio".equals(kind)||"image".equals(kind)||"video".equals(kind)))continue;
                        PlayedVideoArchive.remember(a,owner,chat,id,kind,item.optString("url"));
                    }
                    if(wait!=null&&wait.length()>0){
                        String state=PlayedVideoArchive.statuses(a,owner,chat,wait);
                        web.evaluateJavascript("if(window.__p72MediaProgress)window.__p72MediaProgress("+
                            org.json.JSONObject.quote(chat)+","+state+");",null);
                    }
                }catch(org.json.JSONException ignored){}
            });
        }catch(RuntimeException ignored){}
    }

    private static void renderLiveOutbox(Activity a,WebView w,String owner){
        if(w==null||!OfflineOutbox.ownerOk(owner)||!owner.equals(cacheOwner(a))||!inOnlineChat(w))return;
        String key=android.net.Uri.parse(w.getUrl()).getQueryParameter("chat");
        String rows=OfflineOutbox.preview(a,owner,key);
        if(rows.length()>1800000)return;
        w.evaluateJavascript("(function(key,items){if(!/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin)||"+
            "(new URL(location.href).searchParams.get('chat')||'')!==key)return;"+
            OUTBOX_ROWS+"\nconst win=document.getElementById('chatWindow');if(!win||!win.classList.contains('active'))return;"+
            "p72RenderQueue(document.getElementById('messagesContainer'),items,false,null,key);"+
            "})("+org.json.JSONObject.quote(key)+","+rows+");",null);
    }
    private static final java.util.concurrent.ExecutorService COOKIE_DISK=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean COOKIE_SYNC_PENDING=new java.util.concurrent.atomic.AtomicBoolean();
    private static long lastCookieSync=0L;
    private static void queueCookieSync(boolean force){
        long now=android.os.SystemClock.elapsedRealtime();
        if((!force&&now-lastCookieSync<10000L)||!COOKIE_SYNC_PENDING.compareAndSet(false,true))return;
        lastCookieSync=now;
        final android.webkit.CookieManager jar=android.webkit.CookieManager.getInstance();
        COOKIE_DISK.execute(()->{
            try{jar.flush();}catch(RuntimeException ignored){}
            finally{COOKIE_SYNC_PENDING.set(false);}
        });
    }
    private static final Runnable REFRESH=new Runnable(){
        @Override public void run(){
            Activity a=active.get();
            if(a==null||a.isFinishing()||a.isDestroyed())return;
            try {
                ensureSpeech(a);
                if(injection==null)injection=readScript(a);
                // Connectivity UI must run even when reading optional JS assets fails.
                {
                    WebView w=findWebView(a.getWindow().getDecorView());
                    updateAiLanding(a,w);
                    sampleLiveCanvas(a,w);
                    if(mainActivity(a))MainPhotoPicker.install(a,w);
                    updateOfflineFallback(a,w);
                    updateChatBack(a);
                    String sendOwner=cacheOwner(a);
                    OfflineOutbox.setForeground(sendOwner);
                    if(sendOwner!=null&&hasConnection(a)){
                        String cookie=android.webkit.CookieManager.getInstance().getCookie("https://72virgin.com/api?ajax_send=1");
                        OfflineOutbox.flush(a,sendOwner,cookie,()->{
                            if(active.get()!=a||a.isFinishing())return;
                            renderLiveOutbox(a,w,sendOwner);
                            if(inOnlineChat(w))w.evaluateJavascript("typeof pollNewMessages==='function'&&pollNewMessages()",null);
                        });
                    }
                    if(w!=null){
                        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
                        w.getSettings().setDomStorageEnabled(true);
                        String url=w.getUrl();
                        String aiMode=aiSurface(url);                        if(mainActivity(a)) SalaamDataDownload.install(a,w);
                        if(mainActivity(a)&&hasConnection(a)&&!aiMode.isEmpty()&&!LAUNCH_COVERS.containsKey(a)&&
                            !AI_OFFLINE.containsKey(a)&&!AiOfflineArchive.hasPanel(a)){
                            if(url!=null&&url.startsWith("https://chat.72virgin.com/"))w.evaluateJavascript(STABLE_AI_SETTINGS_BACK,null);
                            AiOfflineArchive.capture(a,w,aiMode);
                        }
                        if(injection!=null && url!=null && (url.startsWith("https://72virgin.com/") ||
                                        url.equals("https://72virgin.com") ||
                                        url.startsWith("https://www.72virgin.com/"))){
                            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
                            w.addJavascriptInterface(SPEECH,"VirginCallSpeech");
                            w.addJavascriptInterface(PAYMENT,"VirginPayment");
                            w.addJavascriptInterface(IMAGE,"VirginImageShare");
                            w.addJavascriptInterface(GOOGLE,"VirginGoogleSignIn");
                            ensureGoogleBridgeReady(w);
                            w.evaluateJavascript(injection,null);
                            w.evaluateJavascript(ONLINE_ATTACH_ICON,null);
                            w.evaluateJavascript(STEADY_MAIN_SETTINGS_DRAWER,null);
                            if(OfflineOutbox.ownerOk(sendOwner))
                                w.evaluateJavascript(MAIN_CLEAR_CALLS+org.json.JSONObject.quote(sendOwner)+")",null);
                            w.evaluateJavascript(CHAT_COMPOSER_SCRIPT+ONLINE_CHAT_IDENTITY+
                                ";(function(css){if(!document.getElementById('chatWindowHeader')||document.getElementById('p72ApkContactSpacing'))return;"+
                                "var s=document.createElement('style');s.id='p72ApkContactSpacing';s.textContent=css;(document.head||document.documentElement).appendChild(s);})("+
                                org.json.JSONObject.quote(APK_CONTACT_ACTION_SPACING)+");",null);
                            installRecentWatch(a,w,sendOwner);
                            renderLiveOutbox(a,w,sendOwner);
                            checkPlayedMedia(a,w,sendOwner);
                            queueCookieSync(false);
                        }
                        installProfileCoverRenderer(a,w);
                        if(Boolean.FALSE.equals(PROFILE_COVER_RENDERERS.get(w))&&(inOwnProfile(a,w)||ownsMainDocument(w.getUrl())))w.evaluateJavascript(profileCoverScript,null);
                        captureVisibleContent(a,w);
                    }
                }
            } catch(Exception ex){
                android.util.Log.w("72VirginVoice","Voice style injection skipped",ex);
            }
            if(active.get()==a)MAIN.postDelayed(this,1600);
        }
    };
    private static final String STARTUP_READY="(function(){\n  if(document.readyState!=='complete'||!document.body||\n     (document.fonts&&document.fonts.status==='loading'))return false;\n  var h=document.querySelector('h1');\n  var signature=(document.title||'')+' '+(h?h.innerText||'':'');\n  if(/cloudflare|just a moment|attention required|web page not available|connection timed out|error (?:5\\d\\d|1020)|ERR_/i.test(signature)||\n    document.querySelector('#challenge-form,.cf-error-code,#main-frame-error'))return false;\n  var control=Array.from(document.querySelectorAll('input:not([type=hidden]),textarea,button,[contenteditable=true],nav a,[role=navigation] a')).some(function(x){\n    return x.getClientRects().length&&getComputedStyle(x).visibility!=='hidden';\n  });\n  var authenticated = document.querySelector('#chatList') && document.querySelector('#chatWindow');\n  var login = Array.from(document.querySelectorAll('#loginForm,#loginPassword,form[action*=login]'))\n      .some(function(x){return x.getClientRects().length&&getComputedStyle(x).visibility!=='hidden';});\n  var aiHost=location.protocol==='https:'&&(location.hostname==='chat.72virgin.com'||((location.hostname==='72virgin.com'||location.hostname==='www.72virgin.com')&&/^\\/chat\\/?$/.test(location.pathname)));\n  if(aiHost)return !!(control&&document.querySelector('textarea,#guestSide,#chatLoginForm'));\n  return !!(control&&(authenticated||login)&&(document.body.innerText||'').trim().length>20);\n})()";
    // Compositor readiness matters for the first visible frame. A decorative font
    // or image finishing later must not keep a usable Login/Chats page covered.
    private static final String LAUNCH_PAGE_READY=STARTUP_READY.replace(
        "document.readyState!=='complete'||!document.body||\n     (document.fonts&&document.fonts.status==='loading')",
        "document.readyState==='loading'||!document.body");
    private static String coldMainUi,coldInboxUi;
    private static String launchProbe(Activity a){
        if(coldMainUi==null){
            try{coldMainUi=readProfileScript(a,"cold_main_prepare.js");}
            catch(java.io.IOException ignored){coldMainUi="true";}
        }
        if(coldInboxUi==null){
            try{coldInboxUi=readProfileScript(a,"inbox_steady.js");}
            catch(java.io.IOException ignored){coldInboxUi="";}
        }
        return "(function(){"+navCountGuardAsset(a)+";"+chatListBadgeAsset(a)+";if(!"+LAUNCH_PAGE_READY+")return false;"+coldInboxUi+
            ";if(!("+coldMainUi.trim()+"))return false;return !window.__p72InboxSteady||window.__p72InboxSteady.firstFrameReady();})()";
    }
    private static final java.util.WeakHashMap<Activity,android.view.View> LAUNCH_COVERS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> LAUNCH_SEEN=new java.util.WeakHashMap<>();
    private static void removeLaunchCover(Activity a){
        android.view.View cover=LAUNCH_COVERS.remove(a);
        if(cover!=null && cover.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)cover.getParent()).removeView(cover);
    }
    private static void pinLaunchArtwork(Activity a,android.view.View cover,android.view.View artwork){
        final android.graphics.Rect bounds;
        if(android.os.Build.VERSION.SDK_INT>=30){
            bounds=new android.graphics.Rect(a.getWindowManager().getCurrentWindowMetrics().getBounds());
        }else{
            android.graphics.Point size=new android.graphics.Point();
            a.getWindowManager().getDefaultDisplay().getRealSize(size);
            bounds=new android.graphics.Rect(0,0,size.x,size.y);
        }
        final int[] screen=new int[2];
        final int[] painted={Integer.MIN_VALUE,Integer.MIN_VALUE};
        final android.view.ViewTreeObserver tree=cover.getViewTreeObserver();
        android.view.ViewTreeObserver.OnPreDrawListener pin=()->{
            if(cover.getWidth()>0&&artwork.getHeight()>0){
                cover.getLocationOnScreen(screen);
                // The window's insets can change at startup; offset those changes in screen space.
                // Whole pixels keep the same raster position as decor insets settle.
                int dx=Math.round(bounds.exactCenterX()-screen[0]-artwork.getLeft()-artwork.getWidth()/2f);
                int dy=Math.round(bounds.exactCenterY()-screen[1]-artwork.getTop()-artwork.getHeight()/2f);
                artwork.setTranslationX(dx);
                artwork.setTranslationY(dy);
                int x=screen[0]+artwork.getLeft()+dx, y=screen[1]+artwork.getTop()+dy;
                if(painted[0]==Integer.MIN_VALUE)android.util.Log.d("72VirginLaunch","artwork positioned");
                else if(painted[0]!=x||painted[1]!=y)android.util.Log.w("72VirginLaunch","artwork frame moved");
                painted[0]=x;painted[1]=y;
                // A newly attached cover must never paint artwork at its
                // uncorrected TOP|LEFT layout position for one frame.
                if(artwork.getVisibility()!=View.VISIBLE){
                    artwork.setVisibility(View.VISIBLE);
                    // Only now is the replacement artwork measured, pinned and
                    // visible in the attached cover. Suppress the old artwork.
                    suppressLegacyLaunchArtwork(a);
                }
            }
            return true;
        };
        tree.addOnPreDrawListener(pin);
        cover.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(android.view.View view){}
            public void onViewDetachedFromWindow(android.view.View view){
                if(tree.isAlive())tree.removeOnPreDrawListener(pin);
                view.removeOnAttachStateChangeListener(this);
            }
        });
    }
    static void suppressLegacyLaunchArtwork(Activity a){
        // The baked MainActivity has a differently-sized second logo and label.
        // Keep its splash container/WebView timing intact, but never paint that
        // artwork underneath our physical-screen-pinned branded cover.
        final View cover=LAUNCH_COVERS.get(a);
        if(!(cover instanceof android.view.ViewGroup)||!cover.isAttachedToWindow()||!cover.isShown()||!mainActivity(a))return;
        android.view.ViewGroup wrapper=(android.view.ViewGroup)cover;
        if(wrapper.getChildCount()!=1||wrapper.getWidth()==0||wrapper.getHeight()==0||
           wrapper.getChildAt(0).getVisibility()!=View.VISIBLE)return;
        for(String name:new String[]{"splash_icon","splash_name"}){
            int id=a.getResources().getIdentifier(name,"id",a.getPackageName());
            View legacy=id==0?null:a.findViewById(id);
            if(legacy!=null)legacy.setVisibility(View.INVISIBLE);
        }
    }
    static void showLaunchCover(Activity a){
        if(!"com.virgin72.app.MainActivity".equals(a.getClass().getName()) ||
            !hasConnection(a) || LAUNCH_COVERS.containsKey(a) || Boolean.TRUE.equals(LAUNCH_SEEN.get(a)))return;
        // Activity state already identifies this as a saved Android task.
        // A task return is not a first launch; don't insert a second bird splash.
        if(TASK_RETURNS.containsKey(a)){LAUNCH_SEEN.put(a,Boolean.TRUE);return;}
        android.view.View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return;
        android.widget.FrameLayout cover=new android.widget.FrameLayout(a);
        final boolean dark=Integer.valueOf(MAIN_DARK_CANVAS).equals(WINDOW_CANVAS.get(a))||
            Integer.valueOf(AI_DARK_CANVAS).equals(WINDOW_CANVAS.get(a));
        cover.setBackgroundColor(dark?WINDOW_CANVAS.get(a):LIGHT_CANVAS);
        cover.setClickable(true);
        android.widget.ImageView logo=new android.widget.ImageView(a);
        logo.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("72Virgin launch bird");
        android.widget.LinearLayout welcome=new android.widget.LinearLayout(a);
        welcome.setOrientation(android.widget.LinearLayout.VERTICAL);
        welcome.setGravity(android.view.Gravity.CENTER);
        welcome.addView(logo,new android.widget.LinearLayout.LayoutParams(dp(a,108),dp(a,108)));
        {
            android.widget.TextView brand=offlineText(a,"72Virgin",23);
            brand.setGravity(android.view.Gravity.CENTER);
            if(dark)brand.setTextColor(0xfff2f2f2);
            brand.setTypeface(null,android.graphics.Typeface.BOLD);
            brand.setContentDescription("72Virgin");
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(-2,-2);
            lp.topMargin=dp(a,10);
            welcome.addView(brand,lp);
        }
        // Measure while invisible; the pre-draw pin reveals both only after
        // their stable screen-space translation has actually been applied.
        welcome.setVisibility(View.INVISIBLE);
        // Logo and brand are one view so they enter/leave on the same frame.
        cover.addView(welcome,new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.TOP|android.view.Gravity.LEFT));
        ((android.widget.FrameLayout)decor).addView(cover,new android.widget.FrameLayout.LayoutParams(-1,-1));
        pinLaunchArtwork(a,cover,welcome);
        LAUNCH_COVERS.put(a,cover);
        suppressLegacyLaunchArtwork(a);
        android.util.Log.d("72VirginLaunch","cover shown");
        final String firstFrameProbe=launchProbe(a);
        MAIN.post(new Runnable(){
            private long last=android.os.SystemClock.elapsedRealtime();
            private long elapsed=0L;
            private long pendingUntil=0L;
            private int ticket=0;
            private boolean live(WebView web,String url,int operation){
                return operation==ticket&&LAUNCH_COVERS.get(a)==cover&&active.get()==a&&
                    !a.isDestroyed()&&!a.isFinishing()&&url.equals(web.getUrl())&&hasConnection(a)&&
                    (!AI_PENDING.containsKey(a)||!aiSurface(url).isEmpty());
            }
            private void reveal(WebView web,String url,int operation){
                if(!live(web,url,operation))return;
                LAUNCH_SEEN.put(a,Boolean.TRUE);
                rememberVerifiedLivePane(a,web);
                finishLiveRecovery(a);
                removeLaunchCover(a);
                android.util.Log.d("72VirginLaunch","rendered content shown after "+elapsed+" ms");
            }
            public void run(){
                if(LAUNCH_COVERS.get(a)!=cover)return;
                if(a.isFinishing()||a.isDestroyed()){removeLaunchCover(a);return;}
                long now=android.os.SystemClock.elapsedRealtime();
                if(active.get()!=a){
                    last=now;
                    ++ticket;
                    pendingUntil=0L;
                    MAIN.postDelayed(this,350);
                    return;
                }
                elapsed+=Math.min(400L,Math.max(0L,now-last));
                last=now;
                if(!hasConnection(a)){
                    showOfflineAtLaunch(a);
                    removeLaunchCover(a);
                    return;
                }
                if(elapsed>=15000L){
                    showStartupFailure(a);
                    LAUNCH_SEEN.put(a,Boolean.TRUE);
                    removeLaunchCover(a);
                    return;
                }
                // The bounded poll also covers missing JS or compositor callbacks.
                MAIN.postDelayed(this,110);
                if(now<pendingUntil)return;
                WebView web=findWebView(a.getWindow().getDecorView());
                if(web==null||!web.isShown()||web.getWidth()==0||web.getHeight()==0)return;
                String url=web.getUrl();
                if(url==null||!(url.equals("https://72virgin.com")||url.startsWith("https://72virgin.com/")||
                    url.startsWith("https://www.72virgin.com/")||!aiSurface(url).isEmpty()))return;
                int operation=++ticket;
                pendingUntil=now+850L;
                try{
                    web.evaluateJavascript(firstFrameProbe,result->{
                        if(operation!=ticket)return;
                        pendingUntil=0L;
                        if(!"true".equals(result)||!live(web,url,operation))return;
                        if(android.os.Build.VERSION.SDK_INT<23){reveal(web,url,operation);return;}
                        pendingUntil=android.os.SystemClock.elapsedRealtime()+1000L;
                        try{
                            web.postVisualStateCallback(operation,new WebView.VisualStateCallback(){
                                @Override public void onComplete(long id){reveal(web,url,operation);}
                            });
                        }catch(RuntimeException ex){pendingUntil=0L;}
                    });
                }catch(RuntimeException ex){pendingUntil=0L;}
            }
        });
    }
    // A warm return can keep its URL while the WebView document is empty.
    // Only retry a confirmed unrendered screen; never refresh a healthy draft.
    private static final String REOPEN_SURFACE_READY="(function(){\n 'use strict';\n try{\n   const body=document.body,root=document.documentElement,path=location.pathname,host=location.hostname;\n   if(!body||!root)return 'blank';\n   if(!/^(?:www\\.)?72virgin\\.com$/.test(host)&&host!=='chat.72virgin.com')return 'unknown';\n   const one=q=>document.querySelector(q);\n   function occupied(el){\n     if(!el)return false;\n     const b=el.getBoundingClientRect();\n     if(Math.min(b.bottom,innerHeight)-Math.max(b.top,0)<6||Math.min(b.right,innerWidth)-Math.max(b.left,0)<6)return false;\n     for(let n=el;n&&n.nodeType===1;n=n.parentElement){\n       const c=getComputedStyle(n);\n       if(c.display==='none'||c.visibility!=='visible'||Number(c.opacity)===0||n.hidden)return false;\n     }\n     return true;\n   }\n   function paints(el){\n     if(!occupied(el))return false;\n     const b=el.getBoundingClientRect();\n     const x1=Math.max(1,b.left),x2=Math.min(innerWidth-1,b.right);\n     const y1=Math.max(1,b.top),y2=Math.min(innerHeight-1,b.bottom);\n     for(const [fx,fy] of [[.5,.3],[.5,.55],[.5,.8],[.25,.5],[.75,.5]]){\n       const hit=document.elementFromPoint(x1+(x2-x1)*fx,y1+(y2-y1)*fy);\n       if(hit&&(hit===el||el.contains(hit)))return true;\n     }\n     return false;\n   }\n   const test=(...queries)=>queries.some(q=>paints(one(q)));\n   if(test('#challenge-form','#cf-challenge-running'))return 'protect';\n   if((typeof isGeneratingResponse!=='undefined'&&isGeneratingResponse)||\n      (typeof cgGroupBusy!=='undefined'&&cgGroupBusy)||\n      (typeof isTemporary!=='undefined'&&isTemporary)||path==='/temporary')return 'protect';\n   for(const f of document.querySelectorAll('#userInput,#promptInput,#loginForm input:not([type=hidden]),#feedPostInputModal,#cgEditName,#cgEditBio,textarea[placeholder],[contenteditable=true]')){\n     if(occupied(f)&&String(('value' in f?f.value:f.textContent)||'').trim())return 'protect';\n   }\n   if(document.readyState==='loading')return 'loading';\n   if(test('#loginForm','#loginModal.active form'))return 'ready';\n   const ai=host==='chat.72virgin.com'||path==='/chat';\n   if(ai){\n     if(/^\\/(?:settings|profile)(?:\\/|$)/.test(path))return test('#cgFull:not([hidden])')?'ready':'blank';\n     if(/^\\/notebook(?:\\/|$)/.test(path))return test('#noticePopup.cg-notes.show')?'ready':'blank';\n     if(root.classList.contains('cg-restoring-chat'))return 'loading';\n     const composer=test('#mainContainer .input-box','#mainContainer #userInput','#mainContainer #promptInput');\n     const chat=test('#mainContainer #chatContainer','#mainContainer #cgGroups','#mainContainer .cg-welcome');\n     return composer&&chat?'ready':'blank';\n   }\n   const feed=/^\\/feed\\/?$/.test(path)||body.classList.contains('feed-mode')||new URLSearchParams(location.search).get('tab')==='feed';\n   if(feed){\n     if(test('#mobileFollowOverlayFeed.active .mobile-follow-modal','#feedModalOverlay.active .feed-modal','#editPostModalOverlay.active .edit-post-modal'))return 'ready';\n     if(!paints(one('#feedContainer.active #feedBody')))return 'blank';\n     if(test('#feedContainer #feedPostsContainer .feed-loading'))return 'loading';\n     return test('#feedContainer #feedPostsContainer','#feedContainer #feedBody .feed-empty')?'ready':'blank';\n   }\n   const chat=new URLSearchParams(location.search).get('chat');\n   if(chat&&chat!=='0')return test('#groupInfoModal.active','#chatWindow.active #chatContainer','#chatWindow.active #messagesContainer')?'ready':'blank';\n   if(/^\\/(?:profile|me)(?:\\/|$)/.test(path))return test('#profile-page','#profileHeader','.profile-container','.profile-main')?'ready':'unknown';\n   for(const tab of ['calls','notifications','status']){\n     if(path.replace(/\\/$/,'')==='/'+tab||one('#'+tab+'TabPage.active'))\n       return test('#'+tab+'TabPage.active .tab-body')?'ready':'blank';\n   }\n   return test('#chatListPanel #chatList','#chatListPanel .chat-list','.welcome-container')?'ready':'blank';\n }catch(_){return 'unknown';}\n})()";
    private static final java.util.WeakHashMap<Activity,WarmPage> WARM_PAGES=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,WarmPage> WARM_CHECKS=new java.util.WeakHashMap<>();
    private static final String WARM_READY="(function(){\n try{\n   if(typeof isTemporary!=='undefined'&&isTemporary)return 'protect';\n   if(!document.body||document.readyState==='loading')return 'blank';\n   if((typeof isGeneratingResponse!=='undefined'&&isGeneratingResponse)||(typeof cgGroupBusy!=='undefined'&&cgGroupBusy))return 'protect';\n   for(var f of document.querySelectorAll('#userInput,#promptInput,#loginEmail,#loginPassword,#loginForm input:not([type=hidden]),form[action*=login] input:not([type=hidden]),textarea[placeholder],[contenteditable=true]')){\n     if(f.getClientRects().length&&String(('value' in f?f.value:f.textContent)||'').trim())return 'protect';\n   }\n   if(location.hostname==='chat.72virgin.com'&&/^\\/c\\//.test(location.pathname)&&document.getElementById('cgHeader')){\n     if(document.documentElement.classList.contains('cg-restoring-chat'))return 'blank';\n     var composer=document.querySelector('.input-box textarea,#userInput'),chat=document.getElementById('chatContainer');\n     if(!composer||!chat||!composer.getClientRects().length||!chat.getClientRects().length||getComputedStyle(composer).visibility==='hidden'||getComputedStyle(chat).visibility==='hidden')return 'blank';\n   }\n   var b=document.body,st=getComputedStyle(b);\n   if(st.visibility==='hidden'||st.display==='none'||Number(st.opacity)===0)return 'blank';\n   if((b.innerText||'').trim().length>3)return 'ready';\n   for(var i=0,e=b.querySelectorAll('textarea,input:not([type=hidden]),button,a[href],img,video,canvas,[contenteditable=true]');i<e.length;i++){\n     var n=e[i],r=n.getBoundingClientRect(),cs=getComputedStyle(n);\n     if(r.width>1&&r.height>1&&r.bottom>0&&r.right>0&&r.top<innerHeight&&r.left<innerWidth&&cs.visibility==='visible'&&Number(cs.opacity)!==0)return 'ready';\n   }\n }catch(_){}\n return 'blank';\n})()";
    private static final String WARM_TAB="(function(){\n var e=document.querySelector('#bottomNav [data-tab].active,#bottomNav .active [data-tab],#bottomNav [data-tab][aria-selected=\"true\"],#bottomNav [data-tab][aria-current=\"page\"]');\n if(document.body&&document.body.classList.contains('feed-mode'))return 'feed';\n return e&&e.getAttribute('data-tab')||'';\n})()";
    private static final class WarmPage {
        final String url;
        String tab="";
        int failures;
        int ticket;
        boolean retried;
        int drawFailures,focusWaits,unknowns;
        boolean layerReset,onlineAtPause;
        final WeakReference<WebView> web;
        final String owner;
        final long pausedAt=android.os.SystemClock.elapsedRealtime();
        WarmPage(String u,WebView w,String uid){url=u;web=new WeakReference<>(w);owner=uid;}
    }
    private static boolean warmSafeUrl(String url){
        if(url==null)return false;
        android.net.Uri u=android.net.Uri.parse(url);
        if(!"https".equals(u.getScheme())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||u.getHost()==null)return false;
        String host=u.getHost(),path=u.getPath(),query=u.getEncodedQuery();
        if(path==null||path.isEmpty())path="/";
        if("chat.72virgin.com".equals(host)){
            if(path.equals("/image")||path.equals("/image/"))
                return query==null||query.matches("id=[A-Za-z0-9_-]{1,160}");
            return query==null&&path.matches("/(?:c/[A-Za-z0-9_-]{1,160}/?|groups/[A-Za-z0-9_-]{1,160}/?|settings(?:/[A-Za-z0-9_-]{1,80})?/?|notebook(?:/[A-Za-z0-9_-]{1,160})?/?)?");
        }
        if(!"72virgin.com".equals(host)&&!"www.72virgin.com".equals(host))return false;
        if("/".equals(path))return query==null||query.matches("chat=[A-Za-z0-9_-]{1,100}|(?:tab|page)=(?:chats|feed|notifications|status|calls)|(?:login|signin)(?:=1)?");
        return query==null&&path.matches("/(?:chat|feed|notifications|status|calls|login|signin|profile/[A-Za-z0-9_-]{1,100})/?");
    }
    private static boolean sameWarmPage(Activity a,WebView w,WarmPage page){
        if(WARM_CHECKS.get(a)!=page||page.web.get()!=w||active.get()!=a||a.isDestroyed()||a.isFinishing()||!hasConnection(a)||
            savedScreen(a)!=null||OFFLINE_VIEWS.containsKey(a)||AI_OFFLINE.containsKey(a)||AiOfflineArchive.hasPanel(a)||
            OfflineOutboxVoice.active()||bakedFullscreen(a)||LAUNCH_COVERS.containsKey(a)||
            findWebView(a.getWindow().getDecorView())!=w)return false;
        String url=w.getUrl();
        return page.url.equals(url)||url==null||"about:blank".equals(url);
    }
    private static void rememberWarmPage(Activity a,WebView w){
        WarmPage previous=WARM_CHECKS.remove(a), saved=WARM_PAGES.remove(a);
        if(previous==null)previous=saved;
        if(!mainActivity(a)||a.isFinishing()||a.isDestroyed()||w==null||!w.isAttachedToWindow()||
            LAUNCH_COVERS.containsKey(a)||savedScreen(a)!=null||AiOfflineArchive.hasPanel(a)||AI_OFFLINE.containsKey(a))return;
        final String owner=cacheOwner(a);
        String current=w.getUrl(),url=current;
        if(!warmSafeUrl(url)){
            if((url==null||"about:blank".equals(url))&&previous!=null&&previous.web.get()==w&&
               java.util.Objects.equals(owner,previous.owner))url=previous.url;
            else return;
        }
        WarmPage page=new WarmPage(url,w,owner);
        page.onlineAtPause=hasConnection(a);
        if(previous!=null&&previous.web.get()==w&&previous.url.equals(url)){page.tab=previous.tab;page.retried=previous.retried;}
        WARM_PAGES.put(a,page);
        android.net.Uri u=android.net.Uri.parse(url);
        if(url.equals(current)&&aiSurface(url).isEmpty()&&"/".equals(u.getPath())&&
           (u.getEncodedQuery()==null||u.getEncodedQuery().matches("(?:tab|page)=chats")))
            try{
                w.evaluateJavascript(WARM_TAB,result->{
                    if(result!=null&&result.matches("\"(?:chats|feed|notifications|calls|status)\""))
                        page.tab=result.substring(1,result.length()-1);
                });
            }catch(RuntimeException ignored){}
    }
    private static void finishWarmHealthy(Activity a,WebView w,WarmPage page,boolean ready){
        if(!sameWarmPage(a,w,page))return;
        WARM_CHECKS.remove(a);
        if(page.retried)w.invalidate();
        if(page.retried&&ready&&!page.tab.isEmpty()&&!"chats".equals(page.tab)&&page.url.equals(w.getUrl())){
            String tab=org.json.JSONObject.quote(page.tab);
            try{w.evaluateJavascript("(function(t){var n=document.querySelector('#bottomNav [data-tab=\\\"'+t+'\\\"]');if(n)n.click();})("+tab+");",null);}
            catch(RuntimeException ignored){}
        }
    }
    private static void nudgeWarmSurface(Activity a,WebView w,WarmPage page){
        if(!sameWarmPage(a,w,page))return;
        if(w.getVisibility()!=View.VISIBLE)w.setVisibility(View.VISIBLE);
        w.requestLayout();w.postInvalidateOnAnimation();
        if(w.getParent() instanceof View)((View)w.getParent()).postInvalidateOnAnimation();
    }
    @android.annotation.TargetApi(26)
    private static final class WarmSurface26 {
        static void inspect(Activity a,WebView w,WarmPage p,int ticket){
            if(ticket!=p.ticket||!sameWarmPage(a,w,p))return;
            final boolean[] done={false}, requested={false};
            Runnable unknown=()->{
                if(done[0])return;done[0]=true;
                if(ticket==p.ticket&&sameWarmPage(a,w,p))finishWarmHealthy(a,w,p,true);
            };
            Runnable sample=()->{
                if(requested[0]||done[0]||ticket!=p.ticket||!sameWarmPage(a,w,p))return;
                requested[0]=true;
                if(!a.hasWindowFocus()){
                    done[0]=true;
                    if(++p.focusWaits<=5)scheduleWarmProbe(a,w,p,220);
                    else if(WARM_CHECKS.get(a)==p)WARM_CHECKS.remove(a);
                    return;
                }
                p.focusWaits=0;
                if(ReturnFrame.visible(a)){
                    // Window PixelCopy would sample our retained overlay, not the WebView.
                    done[0]=true;scheduleWarmProbe(a,w,p,510);return;
                }
                if(!w.isShown()||w.getWidth()<80||w.getHeight()<100){unknown.run();return;}
                if((a.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0){unknown.run();return;}
                final int[] xy=new int[2];w.getLocationInWindow(xy);
                View bounds=a.getWindow().getDecorView();
                android.graphics.Rect r=new android.graphics.Rect(Math.max(0,xy[0]+2),Math.max(0,xy[1]+2),
                    Math.min(bounds.getWidth(),xy[0]+w.getWidth()-2),Math.min(bounds.getHeight(),xy[1]+w.getHeight()-2));
                if(r.width()<70||r.height()<90){unknown.run();return;}
                final android.graphics.Bitmap pixels;
                try{pixels=android.graphics.Bitmap.createBitmap(24,48,android.graphics.Bitmap.Config.ARGB_8888);}
                catch(RuntimeException|OutOfMemoryError e){unknown.run();return;}
                try{
                    android.view.PixelCopy.request(a.getWindow(),r,pixels,result->{
                        if(done[0]||ticket!=p.ticket||!sameWarmPage(a,w,p)){pixels.recycle();return;}
                        if(result!=android.view.PixelCopy.SUCCESS){pixels.recycle();unknown.run();return;}
                        int w0=pixels.getWidth(),h0=pixels.getHeight();
                        int base=pixels.getPixel(w0/2,h0/2),colored=0,substantial=0;
                        int br=android.graphics.Color.red(base),bg=android.graphics.Color.green(base),bb=android.graphics.Color.blue(base);
                        for(int yy=0;yy<h0;yy++)for(int xx=0;xx<w0;xx++){
                            int c=pixels.getPixel(xx,yy),d=Math.max(Math.abs(br-android.graphics.Color.red(c)),
                                Math.max(Math.abs(bg-android.graphics.Color.green(c)),Math.abs(bb-android.graphics.Color.blue(c))));
                            if(d>14)colored++;if(d>42)substantial++;
                        }
                        pixels.recycle();done[0]=true;
                        // A non-flat frame verifies the compositor already recovered.
                        if(colored>=26||substantial>=14){p.drawFailures=0;finishWarmHealthy(a,w,p,true);return;}
                        if(++p.drawFailures==1){nudgeWarmSurface(a,w,p);scheduleWarmProbe(a,w,p,650);return;}
                        // A flat GPU sample alone does not authorize a reload. Drop only the
                        // baked per-View hardware layer once (the window still accelerates).
                        if(!p.layerReset&&a.hasWindowFocus()&&w.getLayerType()==View.LAYER_TYPE_HARDWARE){
                            p.layerReset=true;
                            w.setLayerType(View.LAYER_TYPE_NONE,null);
                            android.util.Log.d("72VirginReturn","warm flat layer refreshed");
                            nudgeWarmSurface(a,w,p);
                            scheduleWarmProbe(a,w,p,430);
                            return;
                        }
                        nudgeWarmSurface(a,w,p);
                        finishWarmHealthy(a,w,p,true);
                    },MAIN);
                    MAIN.postDelayed(unknown,1350);
                }catch(RuntimeException e){pixels.recycle();unknown.run();}
            };
            try{
                w.postVisualStateCallback(ticket,new WebView.VisualStateCallback(){
                    @Override public void onComplete(long id){MAIN.postDelayed(sample,70);}
                });
            }catch(RuntimeException ignored){}
            MAIN.postDelayed(sample,590);
        }
    }
    private static void warmResult(Activity a,WebView w,WarmPage page,int ticket,String value){
        if(page.ticket!=ticket)return;
        ++page.ticket;
        if(!sameWarmPage(a,w,page)){
            if(WARM_CHECKS.get(a)==page)WARM_CHECKS.remove(a);
            return;
        }
        if(!"\"blank\"".equals(value)&&!"\"ready\"".equals(value)&&!"\"protect\"".equals(value)){
            // Backgrounded/throttled WebViews sometimes miss the probe callback.
            // A timeout is not a blank page. Repaint, but never reload on unknown.
            page.failures=0;
            if(++page.unknowns<=2){
                nudgeWarmSurface(a,w,page);
                scheduleWarmProbe(a,w,page,900);
            }else if(WARM_CHECKS.get(a)==page)WARM_CHECKS.remove(a);
            return;
        }
        page.unknowns=0;
        boolean ready="\"ready\"".equals(value),protectedDraft="\"protect\"".equals(value);
        if(ready||protectedDraft){
            // Short HOME/reopen cycles can lose a compositor frame too.
            if(protectedDraft)nudgeWarmSurface(a,w,page);
            if(ready&&android.os.Build.VERSION.SDK_INT>=26){
                if(!w.isShown()&&page.drawFailures==0){page.drawFailures++;nudgeWarmSurface(a,w,page);scheduleWarmProbe(a,w,page,550);}
                else WarmSurface26.inspect(a,w,page,page.ticket);
            }else finishWarmHealthy(a,w,page,ready);
            return;
        }
        if(++page.failures<(page.retried?4:2)){
            scheduleWarmProbe(a,w,page,850);
            return;
        }
        if(!page.retried){
            page.retried=true;
            page.failures=0;
            try{
                w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                w.loadUrl(page.url);
            }catch(RuntimeException ignored){}
            scheduleWarmProbe(a,w,page,1600);
        }else{
            WARM_CHECKS.remove(a);
            String mode=aiSurface(page.url);
            if(mode.isEmpty()||page.url.equals(w.getUrl()))showStartupFailure(a);
            else if(AiOfflineArchive.show(a,w,mode))hideAiOffline(a);
            else showAiOffline(a,mode);
        }
    }
    private static void scheduleWarmProbe(Activity a,WebView w,WarmPage page,long delay){
        MAIN.postDelayed(()->{
            if(!sameWarmPage(a,w,page)){
                if(WARM_CHECKS.get(a)==page)WARM_CHECKS.remove(a);
                return;
            }
            int ticket=++page.ticket;
            MAIN.postDelayed(()->warmResult(a,w,page,ticket,null),1500);
            try{
                String chat=onlineThreadId(page.url);
                String check=WARM_READY;
                final android.net.Uri scope=android.net.Uri.parse(page.url);
                final String path=scope.getPath(), tab=scope.getQueryParameter("tab");
                if(!aiSurface(page.url).isEmpty()||"feed".equals(page.tab)||"feed".equals(tab)||
                   "/feed".equals(path)||"/feed/".equals(path))
                    check="(function(){var q="+REOPEN_SURFACE_READY+";if(q==='ready'||q==='protect')return q;"+
                          "if(q==='loading'||q==='blank')return 'blank';return "+WARM_READY+";})()";
                if(!chat.isEmpty())check="(function(){var base="+WARM_READY+";if(base!=='ready')return base;"+
                    "var pane=document.getElementById('chatWindow'),header=document.getElementById('chatWindowHeader');"+
                    "return new URL(location.href).searchParams.get('chat')==="+org.json.JSONObject.quote(chat)+
                    "&&pane&&pane.classList.contains('active')&&header&&header.getClientRects().length?'ready':'blank';})()";
                w.evaluateJavascript(check,result->warmResult(a,w,page,ticket,result));
            }catch(RuntimeException ex){warmResult(a,w,page,ticket,null);}
        },delay);
    }
    private static void checkWarmPage(Activity a,WebView w){
        WarmPage page=WARM_PAGES.remove(a);
        if(page==null||w==null||page.web.get()!=w||!java.util.Objects.equals(page.owner,cacheOwner(a)))return;
        if(LAUNCH_COVERS.containsKey(a))return;
        WARM_CHECKS.put(a,page);
        boolean delayed=resumedAt-page.pausedAt>=2400L;
        scheduleWarmProbe(a,w,page,delayed?115L:180L);
    }

    private static final class TaskReturn {
        final String route,owner;
        View guard;
        long epoch;
        int sequence,blank;
        boolean loaded;
        TaskReturn(String route,String owner){this.route=route;this.owner=owner;}
    }
    private static final java.util.WeakHashMap<Activity,TaskReturn> TASK_RETURNS=new java.util.WeakHashMap<>();
    private static boolean userDeepLink(Activity a){
        android.content.Intent i=a.getIntent();
        return i!=null&&(android.content.Intent.ACTION_VIEW.equals(i.getAction())||i.getData()!=null);
    }
    private static boolean restorableTaskUrl(String route){
        if(route==null)return false;
        android.net.Uri u=android.net.Uri.parse(route);
        String path=u.getPath();
        if(!warmSafeUrl(route)){
            if(!"https".equals(u.getScheme())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||u.getEncodedQuery()!=null||path==null)return false;
            String host=u.getHost();
            if("chat.72virgin.com".equals(host)){
                if(!path.matches("/(?:groups|profile(?:/edit)?|work)/?"))return false;
            }else if(("72virgin.com".equals(host)||"www.72virgin.com".equals(host))){
                if(!path.matches("/(?:me|feed/[A-Za-z0-9_-]{1,100})/?"))return false;
            }else return false;
        }
        if(u.getEncodedFragment()!=null||u.getQueryParameter("login")!=null||u.getQueryParameter("signin")!=null)return false;
        return !"/login".equals(path)&&!"/login/".equals(path)&&!"/signin".equals(path)&&!"/signin/".equals(path);
    }
    static void rememberTaskState(Activity a,android.os.Bundle b){
        if(!mainActivity(a)||b==null||a.isFinishing()||userDeepLink(a))return;
        WebView w=findWebView(a.getWindow().getDecorView());
        String route=w==null?null:w.getUrl(),owner=cacheOwner(a);
        TaskReturn prior=TASK_RETURNS.get(a);
        if(!restorableTaskUrl(route)&&prior!=null&&java.util.Objects.equals(owner,prior.owner))route=prior.route;
        if(!OfflineOutbox.ownerOk(owner)||!restorableTaskUrl(route)||savedScreen(a)!=null)return;
        b.putString("p72.task.route",route);
        b.putString("p72.task.owner",owner);
    }
    static void restoreTaskState(Activity a,android.os.Bundle b){
        if(!mainActivity(a)||b==null||userDeepLink(a))return;
        String route=b.getString("p72.task.route"),owner=b.getString("p72.task.owner");
        if(route==null)route=b.getString("p72.task.chat");
        if(!OfflineOutbox.ownerOk(owner)||!restorableTaskUrl(route)){route=null;owner=null;}
        TaskReturn task=new TaskReturn(route,owner);
        TASK_RETURNS.put(a,task);
        android.util.Log.d("72VirginReturn","saved-task window guard installed");
        showTaskGuard(a,task);
    }
    private static void showTaskGuard(Activity a,TaskReturn task){
        if(task.guard!=null||a.isDestroyed()||a.isFinishing()||!hasConnection(a)||
           savedScreen(a)!=null||AiOfflineArchive.hasPanel(a)||AI_OFFLINE.containsKey(a))return;
        View d=a.getWindow().getDecorView();
        if(!(d instanceof android.widget.FrameLayout))return;
        android.widget.TextView guard=offlineText(a,"Restoring your screen…",15);
        guard.setGravity(android.view.Gravity.CENTER);
        int color=selectedCanvas(a,task.route==null?"main":canvasSurface(task.route));
        guard.setBackgroundColor(color);
        guard.setTextColor(color==LIGHT_CANVAS?0xff323a42:0xffeeeeee);
        guard.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        task.guard=guard;
        ((android.widget.FrameLayout)d).addView(guard,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    private static void hideTaskGuard(TaskReturn task){
        View guard=task.guard;task.guard=null;
        if(guard!=null&&guard.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)guard.getParent()).removeView(guard);
    }
    private static void finishTaskReturn(Activity a,TaskReturn task){
        if(TASK_RETURNS.get(a)!=task)return;
        TASK_RETURNS.remove(a);
        ++task.sequence;
        if(hasConnection(a)){
            AI_PENDING.remove(a);
            AI_LOAD_ISSUED.remove(a);
        }
        hideTaskGuard(task);
    }
    private static void prepareReturnLayer(Activity a,WebView w){
        if(!mainActivity(a)||w==null||w.getLayerType()!=View.LAYER_TYPE_HARDWARE||
           !(TASK_RETURNS.containsKey(a)||WARM_PAGES.containsKey(a))||
           bakedFullscreen(a)||OfflineOutboxVoice.active())return;
        // A known, fully rendered Chats list should keep using its current layer.
        // A genuinely flat surface still goes through WarmSurface26 recovery.
        if(sameWarmChats(a,w,CHATS_RESUME.get(a)))return;
        // For a restored task, use the hardware-accelerated window's shared layer.
        w.setLayerType(View.LAYER_TYPE_NONE,null);
        w.postInvalidateOnAnimation();
        android.util.Log.d("72VirginReturn","return forced WebView layer cleared");
    }
    private static void pauseTaskReturn(Activity a){
        TaskReturn task=TASK_RETURNS.get(a);
        if(task!=null){++task.sequence;hideTaskGuard(task);}
    }
    private static void restoreMissingTaskScreen(Activity a){
        TaskReturn task=TASK_RETURNS.get(a);
        if(task==null)return;
        task.epoch=resumedAt;task.blank=0;
        final int seq=++task.sequence;
        showTaskGuard(a,task);
        MAIN.post(()->pollTaskReturn(a,task,seq,90));
    }
    private static boolean taskActive(Activity a,TaskReturn task,int seq){
        return TASK_RETURNS.get(a)==task&&task.sequence==seq&&resumedAt==task.epoch&&active.get()==a&&
            !a.isDestroyed()&&!a.isFinishing()&&!userDeepLink(a);
    }
    private static String defaultTaskHome(Activity a){
        String mode=landingPrefs(a).getString("surface","");
        return "ai".equals(mode)?AI_HOME:"legacy".equals(mode)?LEGACY_AI_HOME:MAIN_HOME;
    }
    private static void pollTaskReturn(Activity a,TaskReturn task,int seq,long delay){
        MAIN.postDelayed(()->{
            if(!taskActive(a,task,seq))return;
            if(savedScreen(a)!=null||OFFLINE_VIEWS.containsKey(a)||AiOfflineArchive.hasPanel(a)||AI_OFFLINE.containsKey(a)){
                finishTaskReturn(a,task);return;
            }
            if(!hasConnection(a)){
                finishTaskReturn(a,task);showOfflineAtLaunch(a);return;
            }
            final long elapsed=android.os.SystemClock.elapsedRealtime()-task.epoch;
            WebView w=findWebView(a.getWindow().getDecorView());
            final String reported=w==null?null:w.getUrl();
            final boolean noNativeRoute=reported==null||reported.isEmpty()||"about:blank".equals(reported);
            if(elapsed>=7300){
                final boolean provenEmpty=noNativeRoute||task.blank>=3;
                finishTaskReturn(a,task);
                if(provenEmpty)showStartupFailure(a);
                android.util.Log.d("72VirginReturn",provenEmpty?"saved-task confirmed empty deadline":"saved-task unclassified deadline");
                return;
            }
            if(w==null){pollTaskReturn(a,task,seq,180);return;}
            final String owned=task.route!=null&&task.owner!=null&&task.owner.equals(cacheOwner(a))?task.route:null;
            if(!task.loaded&&noNativeRoute&&elapsed>=330){
                task.loaded=true;task.blank=0;
                try{
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    w.loadUrl(owned==null?defaultTaskHome(a):owned);
                    android.util.Log.d("72VirginReturn",owned==null?"saved-task missing-history default":"saved-task missing-history scoped");
                }catch(RuntimeException ignored){}
                pollTaskReturn(a,task,seq,200);return;
            }
            // A real restore with another live page (redirect/user route) is not ours to replace.
            if(!noNativeRoute&&!restorableTaskUrl(reported)&&!warmSafeUrl(reported)){finishTaskReturn(a,task);return;}
            final boolean[] responded={false};
            MAIN.postDelayed(()->{
                if(responded[0]||!taskActive(a,task,seq))return;
                responded[0]=true;task.blank=0;pollTaskReturn(a,task,seq,180);
            },520);
            try{
                final String taskCheck="(function(){var q="+REOPEN_SURFACE_READY+";"+
                    "if(q==='unknown'){var b="+WARM_READY+";return b==='ready'||b==='protect'?b:'unknown';}return q;})()";
                w.evaluateJavascript(taskCheck,value->{
                    if(responded[0]||!taskActive(a,task,seq))return;
                    responded[0]=true;
                    if(!java.util.Objects.equals(reported,w.getUrl())||findWebView(a.getWindow().getDecorView())!=w){
                        pollTaskReturn(a,task,seq,100);return;
                    }
                    task.blank="\"blank\"".equals(value)?task.blank+1:0;
                    if("\"protect\"".equals(value)){
                        // Never reload over a draft, auth challenge or active AI response.
                        finishTaskReturn(a,task);
                        w.postInvalidateOnAnimation();
                        return;
                    }
                    if("\"ready\"".equals(value)){
                        final boolean[] composed={false};
                        try{
                            if(android.os.Build.VERSION.SDK_INT>=23){
                                w.postVisualStateCallback(seq,new WebView.VisualStateCallback(){
                                    @Override public void onComplete(long ignored){
                                        if(!taskActive(a,task,seq)||composed[0])return;
                                        w.postOnAnimation(()->w.postOnAnimation(()->{
                                            if(!taskActive(a,task,seq)||composed[0])return;
                                            composed[0]=true;
                                            if(java.util.Objects.equals(reported,w.getUrl())){
                                                finishTaskReturn(a,task);
                                                android.util.Log.d("72VirginReturn","saved-task native view ready");
                                            }else pollTaskReturn(a,task,seq,95);
                                        }));
                                    }
                                });
                                w.postInvalidateOnAnimation();
                            }else{composed[0]=true;finishTaskReturn(a,task);}
                        }catch(RuntimeException ignored){}
                        MAIN.postDelayed(()->{
                            if(composed[0]||!taskActive(a,task,seq))return;
                            composed[0]=true;pollTaskReturn(a,task,seq,100);
                        },350);
                        return;
                    }
                    if("\"blank\"".equals(value)&&elapsed>=900&&!task.loaded&&task.blank>=2&&
                       owned!=null&&(owned.equals(reported)||MAIN_HOME.equals(reported)||
                           "https://www.72virgin.com/".equals(reported))){
                        task.loaded=true;
                        try{
                            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                            w.loadUrl(owned);
                            android.util.Log.d("72VirginReturn","saved-task confirmed blank route refreshed");
                        }catch(RuntimeException ignored){}
                    }
                    pollTaskReturn(a,task,seq,170);
                });
            }catch(RuntimeException ignored){
                responded[0]=true;task.blank=0;pollTaskReturn(a,task,seq,180);
            }
        },delay);
    }

    // Match the native blank canvas to the Web surface; do not reload or cover a warm page.
    private static final int MAIN_DARK_CANVAS=0xff1a1a1a,AI_DARK_CANVAS=0xff212121,LIGHT_CANVAS=0xffffffff;
    private static final java.util.WeakHashMap<Activity,Integer> WINDOW_CANVAS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Integer> WEB_CANVAS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,String> WEB_CANVAS_SURFACE=new java.util.WeakHashMap<>();
    static void paintWindowCanvas(Activity a,int color){
        if(!mainActivity(a)||a.isDestroyed()||Integer.valueOf(color).equals(WINDOW_CANVAS.get(a)))return;
        WINDOW_CANVAS.put(a,color);
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
    }
    private static void paintWebCanvas(WebView web,int color){
        if(web!=null&&!Integer.valueOf(color).equals(WEB_CANVAS.get(web))){
            WEB_CANVAS.put(web,color);web.setBackgroundColor(color);
        }
    }
    private static String canvasSurface(String url){
        String ai=aiSurface(url);
        if(!ai.isEmpty())return ai;
        return ownsMainDocument(url)?"main":"";
    }
    private static int selectedCanvas(Activity a,String surface){
        if("main".equals(surface))return offlineDark(a,cacheOwner(a),false)?MAIN_DARK_CANVAS:LIGHT_CANVAS;
        return Boolean.TRUE.equals(AiOfflineArchive.preferredDark(a,surface))?AI_DARK_CANVAS:LIGHT_CANVAS;
    }
    private static void prepareResumeCanvas(Activity a,WebView web){
        if(!mainActivity(a))return;
        String url=web==null?null:web.getUrl();
        String surface=canvasSurface(url);
        if(surface.isEmpty()&&(url==null||"about:blank".equals(url))){
            // The same retained WebView can briefly have no reported URL.
            // Don't replace its last known dark canvas with a white default.
            String retained=WEB_CANVAS_SURFACE.get(web);
            if(retained!=null)surface=retained;
        }
        if(surface.isEmpty()){
            String remembered=landingPrefs(a).getString("surface","");
            surface=("ai".equals(remembered)||"legacy".equals(remembered))?remembered:"main";
        }
        if(AiOfflineArchive.hasPanel(a)||savedScreen(a)!=null)return;
        Integer known=surface.equals(WEB_CANVAS_SURFACE.get(web))?WEB_CANVAS.get(web):null;
        int color=known==null?selectedCanvas(a,surface):known;
        paintWindowCanvas(a,color);
        paintWebCanvas(web,color);
    }
    private static void sampleLiveCanvas(Activity a,WebView web){
        if(!mainActivity(a)||web==null||AiOfflineArchive.hasPanel(a)||savedScreen(a)!=null)return;
        final String url=web.getUrl(),surface=canvasSurface(url);
        if(surface.isEmpty())return;
        // Route and probe both scoped to first-party surfaces; never trust CSS colors or arbitrary values.
        final String js="main".equals(surface)?
            "(function(){var h=document.documentElement,b=document.body;if(!h||!b||!b.children.length||document.readyState==='loading')return null;"+
            "return h.classList.contains('dark-mode')||b.classList.contains('dark-mode');})()":
            "(function(){var b=document.body;if(!b||!b.children.length||document.readyState==='loading')return null;return b.classList.contains('dark');})()";
        web.evaluateJavascript(js,result->{
            if(a.isDestroyed()||a.isFinishing()||!url.equals(web.getUrl())||
               AiOfflineArchive.hasPanel(a)||savedScreen(a)!=null||
               !("true".equals(result)||"false".equals(result)))return;
            int color="true".equals(result)?("main".equals(surface)?MAIN_DARK_CANVAS:AI_DARK_CANVAS):LIGHT_CANVAS;
            WEB_CANVAS_SURFACE.put(web,surface);
            paintWindowCanvas(a,color);paintWebCanvas(web,color);
        });
    }
    // Warm-task continuity: a disposable copy of the last frame bridges the compositor,
    // not the network. No route transitions, cached HTML, or persisted screenshots here.
    @android.annotation.TargetApi(26)
    private static final class ReturnFrame {
        private static final long RETAIN_MS=10*60*1000L, MAX_RETURN_MS=480L;
        private static final java.util.WeakHashMap<Activity,ReturnFrame> FRAMES=new java.util.WeakHashMap<>();
        final WeakReference<WebView> web;
        final WeakReference<View> decor;
        final String owner,url;
        final android.graphics.Rect bounds;
        final long created=android.os.SystemClock.elapsedRealtime();
        android.graphics.drawable.BitmapDrawable layer;
        android.view.ViewTreeObserver.OnPreDrawListener validation;
        boolean returning;
        ReturnFrame(WebView w,View d,String owner,String url,android.graphics.Rect bounds){
            web=new WeakReference<>(w);decor=new WeakReference<>(d);
            this.owner=owner;this.url=url;this.bounds=bounds;
        }
        static boolean locked(Activity a){
            android.app.KeyguardManager k=(android.app.KeyguardManager)a.getSystemService(android.content.Context.KEYGUARD_SERVICE);
            return k!=null&&k.isKeyguardLocked();
        }
        static boolean secure(Activity a){
            return (a.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0;
        }
        static android.graphics.Rect frameBounds(View d,WebView w){
            if(d==null||w==null||!d.isAttachedToWindow()||!w.isAttachedToWindow()||
                w.getWidth()<96||w.getHeight()<144)return null;
            int[] p=new int[2];w.getLocationInWindow(p);
            int[] q=new int[2];d.getLocationInWindow(q);
            if(p[0]<0||p[1]<0||p[0]<q[0]||p[1]<q[1]||
               p[0]+w.getWidth()>q[0]+d.getWidth()||p[1]+w.getHeight()>q[1]+d.getHeight())return null;
            return new android.graphics.Rect(p[0],p[1],p[0]+w.getWidth(),p[1]+w.getHeight());
        }
        static boolean eligible(Activity a,WebView w){
            return mainActivity(a)&&w!=null&&!a.isDestroyed()&&!a.isFinishing()&&w.isShown()&&
                !secure(a)&&!locked(a)&&!a.isChangingConfigurations()&&!a.isInPictureInPictureMode()&&
                savedScreen(a)==null&&!LAUNCH_COVERS.containsKey(a)&&!OFFLINE_VIEWS.containsKey(a)&&
                !AI_OFFLINE.containsKey(a)&&!AiOfflineArchive.hasPanel(a)&&!bakedFullscreen(a)&&
                !OfflineOutboxVoice.active();
        }
        static void clear(Activity a,ReturnFrame f){
            if(f==null||FRAMES.get(a)!=f)return;
            FRAMES.remove(a);
            View d=f.decor.get();
            if(d!=null){
                if(f.layer!=null)d.getOverlay().remove(f.layer);
                if(f.validation!=null&&d.getViewTreeObserver().isAlive())
                    d.getViewTreeObserver().removeOnPreDrawListener(f.validation);
            }
            // Bitmap may still be referenced by Android's renderer for its last draw.
            // Drop it without explicitly recycling a buffer submitted for display.
            f.layer=null;f.validation=null;
        }
        static boolean detailed(android.graphics.Bitmap bitmap){
            int width=bitmap.getWidth(),height=bitmap.getHeight();
            int base=bitmap.getPixel(width/2,height/2),different=0;
            for(int y=1;y<=19;y++)for(int x=1;x<=12;x++){
                int c=bitmap.getPixel(width*x/13,height*y/20);
                int delta=Math.max(Math.abs((c>>16&255)-(base>>16&255)),
                    Math.max(Math.abs((c>>8&255)-(base>>8&255)),Math.abs((c&255)-(base&255))));
                if(delta>=20&&++different>=6)return true;
            }
            return false;
        }
        static void capture(Activity a,WebView w){
            clear(a,FRAMES.get(a));
            if(!eligible(a,w))return;
            String url=w.getUrl(),owner=cacheOwner(a);
            if(!warmSafeUrl(url)||!OfflineOutbox.ownerOk(owner))return;
            android.net.Uri uri=android.net.Uri.parse(url);
            String path=uri.getPath();
            if("/login".equals(path)||"/login/".equals(path)||"/signin".equals(path)||"/signin/".equals(path)||
                uri.getQueryParameter("login")!=null||uri.getQueryParameter("signin")!=null)return;
            View decor=a.getWindow().getDecorView();
            android.graphics.Rect rect=frameBounds(decor,w);
            if(rect==null)return;
            // Bound the temporary framebuffer to roughly 4 MB, even on tablets.
            double scale=Math.min(1d,1024d/Math.max(rect.width(),rect.height()));
            android.graphics.Bitmap flat;
            try{flat=android.graphics.Bitmap.createBitmap(Math.max(1,(int)(rect.width()*scale)),
                Math.max(1,(int)(rect.height()*scale)),android.graphics.Bitmap.Config.ARGB_8888);}
            catch(RuntimeException|OutOfMemoryError ignored){return;}
            ReturnFrame f=new ReturnFrame(w,decor,owner,url,rect);
            FRAMES.put(a,f);
            final WeakReference<Activity> target=new WeakReference<>(a);
            MAIN.postDelayed(()->{Activity b=target.get();if(b!=null)clear(b,f);},RETAIN_MS);
            try{
                android.view.PixelCopy.request(a.getWindow(),rect,flat,result->{
                    Activity b=target.get();
                    if(result!=android.view.PixelCopy.SUCCESS||b==null||FRAMES.get(b)!=f||f.returning||
                       active.get()==b||b.isDestroyed()||b.isFinishing()||secure(b)||locked(b)||
                       !url.equals(w.getUrl())||!owner.equals(cacheOwner(b))||!rect.equals(frameBounds(decor,w))||!detailed(flat)){
                        flat.recycle();
                        if(b!=null)clear(b,f);
                        return;
                    }
                    f.layer=new android.graphics.drawable.BitmapDrawable(b.getResources(),flat);
                    f.layer.setGravity(android.view.Gravity.FILL);
                    int[] offset=new int[2];decor.getLocationInWindow(offset);
                    android.graphics.Rect draw=new android.graphics.Rect(rect);
                    draw.offset(-offset[0],-offset[1]);f.layer.setBounds(draw);
                    decor.getOverlay().add(f.layer);
                    android.util.Log.d("72VirginReturn","retained last rendered frame");
                },MAIN);
            }catch(RuntimeException ignored){flat.recycle();clear(a,f);}
        }
        static boolean visible(Activity a){
            ReturnFrame frame=FRAMES.get(a);
            return frame!=null&&frame.layer!=null;
        }
        static void reveal(Activity a,WebView w){
            ReturnFrame f=FRAMES.get(a);
            if(f==null)return;
            f.returning=true;
            View d=f.decor.get();
            if(f.layer==null||f.web.get()!=w||!eligible(a,w)||!f.url.equals(w.getUrl())||
                !f.owner.equals(cacheOwner(a))||!f.bounds.equals(frameBounds(d,w))||
                android.os.SystemClock.elapsedRealtime()-f.created>=RETAIN_MS){
                clear(a,f);return;
            }
            f.validation=()->{
                if(FRAMES.get(a)==f&&(a.isFinishing()||a.isDestroyed()||locked(a)||secure(a)||
                    !f.url.equals(w.getUrl())||!f.bounds.equals(frameBounds(d,w))))clear(a,f);
                return true;
            };
            d.getViewTreeObserver().addOnPreDrawListener(f.validation);
            MAIN.postDelayed(()->clear(a,f),MAX_RETURN_MS);
            try{
                final Runnable visual=()->{
                    if(FRAMES.get(a)!=f)return;
                    try{
                        w.postVisualStateCallback(f.created,new WebView.VisualStateCallback(){
                            @Override public void onComplete(long ignored){
                                if(FRAMES.get(a)!=f)return;
                                // Render the real WebView underneath the overlay and remove
                                // after the compositor had an opportunity to submit that draw.
                                w.postOnAnimation(()->w.postOnAnimation(()->{
                                    if(FRAMES.get(a)==f)android.util.Log.d("72VirginReturn","revealed live frame");
                                    clear(a,f);
                                }));
                                w.postInvalidateOnAnimation();
                            }
                        });
                    }catch(RuntimeException ignored){clear(a,f);}
                };
                w.evaluateJavascript(WARM_READY,value->{
                    if(FRAMES.get(a)!=f)return;
                    if("\"ready\"".equals(value)||"\"protect\"".equals(value))visual.run();
                    else MAIN.postDelayed(()->{
                        if(FRAMES.get(a)==f)try{w.evaluateJavascript(WARM_READY,retry->{
                            if("\"ready\"".equals(retry)||"\"protect\"".equals(retry))visual.run();
                        });}catch(RuntimeException ignored){clear(a,f);}
                    },90L);
                });
            }catch(RuntimeException ignored){clear(a,f);}
        }
    }
    // A focus/invalidation pass is safe for an existing warm pane, including
    // the offline renderer. Do not synthesize touch or navigate to another page.
    private static void repaintWarmPaneOnReturn(Activity a,WebView live){
        if(!mainActivity(a)||bakedFullscreen(a)||LAUNCH_COVERS.containsKey(a))return;
        OfflineScreen local=savedScreen(a);
        WarmPage warm=WARM_PAGES.get(a);
        WebView pane=local!=null&&!local.staged?local.offline:live;
        if(pane==null)return;
        if(local!=null?(local.staged||!local.authorised()):(warm==null||warm.web.get()!=live||!warm.url.equals(live.getUrl())))return;
        final long epoch=resumedAt;
        Runnable redraw=()->{
            if(active.get()!=a||resumedAt!=epoch||a.isFinishing()||a.isDestroyed()||
               !pane.isAttachedToWindow()||!pane.isShown()||pane.getAlpha()<=0f||
               bakedFullscreen(a)||LAUNCH_COVERS.containsKey(a))return;
            if(local!=null){
                if(savedScreen(a)!=local||local.staged||!local.authorised())return;
            }else if(savedScreen(a)!=null||findWebView(a.getWindow().getDecorView())!=pane||
                !java.util.Objects.equals(warm.owner,cacheOwner(a))||!warm.url.equals(pane.getUrl()))return;
            pane.postInvalidateOnAnimation();
            if(pane.getParent() instanceof View)((View)pane.getParent()).postInvalidateOnAnimation();
        };
        pane.postOnAnimation(redraw);
        MAIN.postDelayed(redraw,150L);
        if(!a.hasWindowFocus()){
            final android.view.ViewTreeObserver observer=pane.getViewTreeObserver();
            if(observer.isAlive()){
                android.view.ViewTreeObserver.OnWindowFocusChangeListener focus=new android.view.ViewTreeObserver.OnWindowFocusChangeListener(){
                    @Override public void onWindowFocusChanged(boolean focused){
                        if(!focused)return;
                        if(observer.isAlive())observer.removeOnWindowFocusChangeListener(this);
                        pane.postOnAnimation(redraw);
                    }
                };
                observer.addOnWindowFocusChangeListener(focus);
                MAIN.postDelayed(()->{if(observer.isAlive())observer.removeOnWindowFocusChangeListener(focus);},950L);
            }
        }
    }
    private VoicePlayerStyler(){}
    public static void resume(Activity a){
        if(a instanceof NotificationSettingsActivity)return;
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        installBackHook(a);
        updateChatBack(a);
        ensureSpeech(a);
        active=new WeakReference<>(a);
        OfflineOutbox.setForeground(cacheOwner(a));
        resumedAt=android.os.SystemClock.elapsedRealtime();
        WebView live=findWebView(a.getWindow().getDecorView());
        armWarmChats(a,live);
        prepareReturnLayer(a,live);
        prepareResumeCanvas(a,live);
        if(mainActivity(a))MainPhotoPicker.install(a,live);
        updateAiLanding(a,live);
        showLaunchCover(a);
        installProfileCoverRenderer(a,live);
        restoreMissingTaskScreen(a);
        if(!isAiLanding(a,live)&&!validationGrace(a,live)&&!keepFirstThreadBeforeOffline(a,live)){
            if(!verifiedLivePane(a,live)){
                if(!showMainArchive(a))showOfflineAtLaunch(a);
            }else showOfflineAtLaunch(a);
        }
        MAIN.removeCallbacks(REFRESH);
        MAIN.postDelayed(REFRESH,hasConnection(a)?450:0);
        if(android.os.Build.VERSION.SDK_INT>=26)ReturnFrame.reveal(a,live);
        repaintWarmPaneOnReturn(a,live);
        checkWarmPage(a,findWebView(a.getWindow().getDecorView()));
    }
    public static void pause(Activity a){
        if(active.get()==a)queueCookieSync(true);
        if(android.os.Build.VERSION.SDK_INT>=33)GestureBack33.update(a,false);
        if(active.get()==a){
            CHATS_RESUME.remove(a);
            pauseTaskReturn(a);
            WebView paused=findWebView(a.getWindow().getDecorView());
            if(paused!=null)CHECKING_READY.remove(paused);
            sampleLiveCanvas(a,paused);
            rememberWarmPage(a,paused);
            if(android.os.Build.VERSION.SDK_INT>=26)ReturnFrame.capture(a,paused);
            if(mainActivity(a)&&!AI_EXITING.containsKey(a)){
                WebView web=findWebView(a.getWindow().getDecorView());
                String surface=web==null?"":aiSurface(web.getUrl());
                if(!surface.isEmpty())rememberAiLanding(a,surface,true);
            }
            OfflineOutbox.setForeground(null);
            OfflineOutboxVoice.cancel();
            if(a.isFinishing())removeLaunchCover(a);
            // Keep the same cover/view across a temporary pause to avoid a second splash.
            // Keep the existing offline panel across minimize/resume to avoid a flash.
            active.clear();
            MAIN.removeCallbacks(REFRESH);
        }
    }
    private static String readScript(Activity a)throws Exception{
        try(InputStream is=a.getAssets().open("voice_player_compact.js");
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            int size;
            while((size=is.read(buf))!=-1){
                out.write(buf,0,size);
                if(out.size()>120000)throw new IllegalStateException("Voice script too large");
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static WebView findWebView(View root){
        if("offline-local-view".equals(root.getTag()))return null;
        if(root instanceof WebView)return (WebView)root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                WebView found=findWebView(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }
}

