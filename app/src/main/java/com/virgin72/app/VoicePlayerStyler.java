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
    private static final java.util.WeakHashMap<Activity,Boolean> OFFLINE_PAGE_READY=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> OFFLINE_LANDING_PENDING=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> OFFLINE_CHAT_NAVIGATED=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Boolean> CHECKING_READY=new java.util.WeakHashMap<>();
    private static final java.util.HashMap<String,Long> LAST_CACHE_CAPTURE=new java.util.HashMap<>();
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
    private static boolean hasSavedLogin(Activity a) {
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
    private static String cacheOwner(Activity a){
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
    private static android.content.SharedPreferences cachePrefs(Activity a){
        return a.getSharedPreferences("offline_readonly_v1",android.content.Context.MODE_PRIVATE);
    }
    private static java.util.ArrayList<String> readCachedItems(Activity a,String type){
        java.util.ArrayList<String> out=new java.util.ArrayList<>();
        String owner=cacheOwner(a);
        if(owner==null)return out;
        try{
            String raw=cachePrefs(a).getString(owner+"_"+type,"[]");
            org.json.JSONArray items=new org.json.JSONArray(raw);
            for(int i=0;i<Math.min(25,items.length());i++){
                String text=items.optString(i,"").trim();
                if(!text.isEmpty())out.add(text);
            }
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Offline cache read skipped",ex);}
        return out;
    }
    private static void renderCachedItems(Activity a,android.widget.LinearLayout list,String type){
        list.removeAllViews();
        java.util.ArrayList<String> entries=readCachedItems(a,type);
        if(entries.isEmpty()){
            android.widget.TextView empty=new android.widget.TextView(a);
            empty.setText(type.equals("chats")?"No previously viewed chat messages saved on this device. Open chats online once to cache visible messages.":"No previously viewed posts saved on this device. Open Home online once to cache visible posts.");
            empty.setTextSize(14);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setTextColor(android.graphics.Color.rgb(100,110,129));
            empty.setPadding(dp(a,12),dp(a,22),dp(a,12),dp(a,22));
            list.addView(empty);
            return;
        }
        for(String entry:entries){
            android.widget.TextView item=new android.widget.TextView(a);
            item.setText(entry);
            item.setTextColor(android.graphics.Color.rgb(31,41,59));
            item.setTextSize(15);
            item.setPadding(dp(a,16),dp(a,14),dp(a,16),dp(a,14));
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setColor(android.graphics.Color.WHITE);
            bg.setCornerRadius(dp(a,12));
            bg.setStroke(dp(a,1),android.graphics.Color.rgb(224,228,234));
            item.setBackground(bg);
            android.widget.LinearLayout.LayoutParams p=new android.widget.LinearLayout.LayoutParams(-1,-2);
            p.bottomMargin=dp(a,10);
            list.addView(item,p);
        }
    }
    private static final java.util.WeakHashMap<WebView,Long> ARCHIVE_LAST=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Boolean> ARCHIVE_BUSY=new java.util.WeakHashMap<>();
    private static java.io.File archiveFile(Activity a,String owner){
        return new java.io.File(a.getNoBackupFilesDir(),"offline-main-"+owner+".mht");
    }
    private static java.io.File feedArchiveFile(Activity a,String owner){
        return new java.io.File(a.getNoBackupFilesDir(),"offline-feed-"+owner+".mht");
    }
    private static void saveMainArchive(Activity a,WebView w){
        String owner=cacheOwner(a),url=w.getUrl();
        if(owner==null||url==null||!hasConnection(a)||ARCHIVE_BUSY.containsKey(w))return;
        android.net.Uri landing=android.net.Uri.parse(url);
        String homePath=landing.getPath(), host=landing.getHost();
        if(!"https".equalsIgnoreCase(landing.getScheme())||
            !("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host))||
            homePath==null||!homePath.matches("/(?:home/?|feed/?)?")||landing.getQuery()!=null)return;
        final boolean feed=homePath.startsWith("/feed");
        long now=android.os.SystemClock.elapsedRealtime();
        Long last=ARCHIVE_LAST.get(w);
        if(last!=null&&now-last<5000)return;
        ARCHIVE_LAST.put(w,now);
        ARCHIVE_BUSY.put(w,true);
        try{
            w.evaluateJavascript("(function(){return document.readyState==='complete' && document.body && document.body.innerText.trim().length>30 && !document.querySelector('input[type=password]') && !/cloudflare|web page not available|ERR_INTERNET_DISCONNECTED/i.test(document.title);})()",ready->{
                if(!"true".equals(ready)||!url.equals(w.getUrl())||!owner.equals(cacheOwner(a))||!hasConnection(a)){ARCHIVE_BUSY.remove(w);return;}
                java.io.File tmp=new java.io.File(a.getNoBackupFilesDir(),"offline-temp-"+owner+".mht");
                try{
                    w.saveWebArchive(tmp.getAbsolutePath(),false,result->{
                        ARCHIVE_BUSY.remove(w);
                        if(result!=null&&url.equals(w.getUrl())&&owner.equals(cacheOwner(a))&&tmp.isFile()&&tmp.length()>1024&&tmp.length()<50L*1024*1024){
                            tmp.renameTo(feed?feedArchiveFile(a,owner):archiveFile(a,owner));
                        }
                        if(tmp.exists())tmp.delete();
                    });
                }catch(Exception e){ARCHIVE_BUSY.remove(w);tmp.delete();}
            });
        }catch(Exception e){ARCHIVE_BUSY.remove(w);}
    }

    private static final int MAX_OFFLINE_CHATS=16, MAX_OFFLINE_MESSAGES=80;
    private static final java.util.WeakHashMap<WebView,Boolean> CHAT_CAPTURE_BUSY=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,WeakReference<OfflineScreen>> SAVED_SCREENS=new java.util.WeakHashMap<>();
    private static final String CHAT_CAPTURE="(function(){\n  if (!document.body || document.readyState === 'loading' ||\n      !/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin) ||\n      document.querySelector('input[type=password]') ||\n      /just a moment|cloudflare|attention required|web page not available/i.test(document.title)) return null;\n  const visible = n => !!(n && n.getClientRects().length && getComputedStyle(n).visibility !== 'hidden' && !n.closest('[hidden],[aria-hidden=true]'));\n  const clean = (s, max) => String(s || '').replace(/\\s+/g, ' ').trim().slice(0,max);\n  const id = x => /^[A-Za-z0-9_-]{1,100}$/.test(x || '') ? x : '';\n  const first = (scope,sel) => Array.from(scope.querySelectorAll(sel)).find(visible);\n  const stack = first(document,'#messagesContainer,#chatMessages,#chat-messages,#messageList,#message-list,#messagesList,#chatBox .messages,#messages,.chat-messages,.message-list,.conversation-messages,[data-testid=message-list],[data-message-list]');\n  if (!stack) return null;\n  const pane = stack.closest('[data-conversation-id],[data-thread-id],[data-chat-id],#chatWindow,#chatPanel,#chatBox,#chatScreen,.conversation-pane,.chat-window,.chat-panel,.chat-area,.chat-main,.chat-content,main') || stack.parentElement;\n  if (!pane) return null;\n  const header = first(pane,'[data-conversation-title],#chatWindowHeader,#chatHeader,#chat-header,.chat-header,.conversation-header,.message-header,[data-testid=conversation-header]') ||\n                 first(document,'#chatWindowHeader,#chatHeader,#chat-header,#conversationHeader,.conversation-header,.chat-header');\n  const ids=['conversationId','conversation_id','threadId','thread_id','chatId','chat_id','groupId','group_id','recipientId','recipient_id','userId','user_id','chat_user','chat','user','id','uid','to'];\n  function route(url){\n    const u = new URL(url,location.origin);\n    if (u.origin !== location.origin) return '';\n    const p=u.pathname.match(/^\\/(messages?|chats?|inbox|conversations?|threads?|groups?|c)(?:\\.php)?(?:\\/(?:user|group))?\\/([A-Za-z0-9_-]{1,100})\\/?$/i);\n    if (p) return (/^groups?$/i.test(p[1]) || /\\/group\\//i.test(u.pathname) ? 'group:' : 'thread:')+p[2];\n    if (!/^\\/(?:(?:messages?|chats?|inbox|conversations?|threads?|groups?)(?:\\.php)?\\/?)?$/i.test(u.pathname)) return '';\n    for(const k of ids){\n      const v=id(u.searchParams.get(k));\n      if(v) return (/group/i.test(k) || /^\\/groups?/i.test(u.pathname) ? 'group:' : 'thread:')+v;\n    }\n    return '';\n  }\n  const attrs = ['data-conversation-id','data-thread-id','data-chat-id','data-group-id','data-recipient-id','data-user-id','data-userid','data-peer-id','data-id'];\n  function domKey(n,keys){\n    for(const k of keys){const v=n && id(n.getAttribute(k));if(v) return (k.includes('group')?'group:':'thread:')+v;}\n    return '';\n  }\n  const active = first(document,'[data-conversation-id][aria-selected=true],[data-chat-id].active,[data-conversation-id].active,[data-thread-id].active,.chat-item.active,.conversation-item.active,.chat-list-item.active,.user-list-item.active,[data-recipient-id][aria-current=true]');\n  const composeId=pane.querySelector('input[name=recipient_id],input[name=conversation_id],input[name=chat_id],input[name=group_id],input[name=to_id],input[name=receiver_id],#currentChatUserId,#chat-user-id');\n  const explicit=attrs.slice(0,-1);\n  const key=domKey(stack,explicit) || domKey(pane,explicit) || domKey(header,attrs) ||\n      (composeId && id(composeId.value) ? (/group/.test(composeId.name)?'group:':'thread:')+composeId.value : '') ||\n      route(location.href) || domKey(active,attrs) || (active && active.href && route(active.href));\n  if(!key) return null;\n  const exactName=first(pane,'#chatHeaderName .chat-name-text');\n  const heading=exactName || header && (first(header,'[data-conversation-title],.chat-name-text,#chatHeaderName,.chat-name,.chat-user-name,.conversation-name,.username,.chat-header-name,.chat-username,h1,h2,h3,h4,strong,a') || header);\n  const activeName=active && first(active,'.chat-name,.conversation-name,.username,.name,strong,[data-conversation-title]');\n  const label=clean((heading && (heading.getAttribute('data-conversation-title') || heading.innerText)) ||\n                    (activeName && activeName.innerText),90);\n  if (!label || /^(72virgin|chat|chats|messages|new chat|offline|inbox)$/i.test(label)) return null;\n  const empty=first(stack,'.empty-chat-state');\n  if(empty && /you cleared this chat/i.test(empty.innerText || '')) return JSON.stringify({k:key,l:label,m:[],clear:true});\n  const selector='[data-message-id],[data-msg-id],.message,.chat-message,.message-bubble,.chat-bubble,.msg-bubble,.msg,.message-row,.message-item,.message-wrapper,.bubble,[data-testid=message]';\n  const candidates = Array.from(stack.querySelectorAll(selector)).filter(n=>visible(n) &&\n    !n.closest('header,footer,nav,aside,form,button,input,[contenteditable=true],[role=navigation]') &&\n    !n.querySelector('input,textarea,[contenteditable=true]'));\n  const selected = new Set(candidates);\n  const nodes=candidates.filter(n=>{for(let p=n.parentElement;p&&p!==stack;p=p.parentElement){if(selected.has(p))return false;}return true;});\n  const rows=[];\n  nodes.slice(-80).forEach(n=>{\n    const bubble=first(n,'[data-message-text],.message-text,.msg-text,.message-content,.bubble-text,.message-body,.message-bubble,.msg-bubble,.bubble');\n    const media=n.classList && n.classList.contains('voice-message') ? 'Voice message' :\n        (n.querySelector('video') ? 'Video' : (n.querySelector('img') && !bubble ? 'Image' : ''));\n    if(n.classList&&(n.classList.contains('deleted-message')||n.classList.contains('message-deleted'))) return;\n    const base=String((bubble || (media ? null : n))?.innerText || '').trim();\n    const sender=first(n,'.msg-sender');\n    const text=clean((sender?(sender.innerText + ': '):'')+(base||media),1200);\n    if(!text) return;\n    const k=id(n.getAttribute('data-message-id')) || id(n.getAttribute('data-msg-id')) || id(n.id);\n    const own=n.matches('.outgoing,.sent,.own,.mine,.message-out,[data-direction=outgoing]') ||\n      !!n.querySelector('.outgoing,.sent,.own,.mine,.message-out,[data-direction=outgoing]');\n    rows.push({i:k,t:text,o:own});\n  });\n  const actions=Array.from(pane.querySelectorAll('#normalHeaderActions button')).slice(0,6).map(b=>{\n    const name=clean(b.getAttribute('aria-label')||b.title,60), glyph=b.querySelector('i');\n    const icon=glyph&&(Array.from(glyph.classList).find(c=>/^fa-[a-z0-9-]+$/i.test(c))||'').slice(3);\n    return [name.toLowerCase().replace(/\\s+/g,'-').replace(/[^a-z0-9_-]/g,'').slice(0,40),name,icon||''];\n  }).filter(v=>v[0]&&v[1]&&v[2]);\n  return rows.length ? JSON.stringify({k:key,l:label,m:rows,h:actions}) : null;\n})()";
    private static android.util.AtomicFile chatsFile(Activity a,String owner){
        return new android.util.AtomicFile(new java.io.File(a.getNoBackupFilesDir(),"offline-chats-v2-"+owner+".json"));
    }
    private static org.json.JSONArray readChats(Activity a,String owner){
        if(owner==null)return new org.json.JSONArray();
        try{
            android.util.AtomicFile f=chatsFile(a,owner);
            if(f.getBaseFile().length()>5L*1024*1024)return new org.json.JSONArray();
            return new org.json.JSONArray(new String(f.readFully(),StandardCharsets.UTF_8));
        }catch(Exception ignored){return new org.json.JSONArray();}
    }
    // Whole-record replacements prevent two AJAX conversations sharing one cache entry.
    private static void storeChat(Activity a,String owner,org.json.JSONObject conversation)throws Exception{
        String key=conversation.optString("k","");
        String label=conversation.optString("l","").trim();
        org.json.JSONArray received=conversation.optJSONArray("m");
        if(!key.matches("(?:thread|group):[A-Za-z0-9_-]{1,100}")||
            label.isEmpty()||label.length()>90||received==null)return;
        if(conversation.optBoolean("clear")){
            org.json.JSONArray old=readChats(a,owner), kept=new org.json.JSONArray();
            for(int i=0;i<old.length();i++){
                org.json.JSONObject item=old.optJSONObject(i);
                if(item!=null&&!key.equals(item.optString("k")))kept.put(item);
            }
            if(kept.length()!=old.length())writeChats(a,owner,kept);
            return;
        }
        if(received.length()==0)return;
        org.json.JSONArray msgs=new org.json.JSONArray();
        for(int i=Math.max(0,received.length()-MAX_OFFLINE_MESSAGES);i<received.length();i++){
            org.json.JSONObject row=received.optJSONObject(i);
            if(row==null)continue;
            String body=row.optString("t","").trim();
            if(body.isEmpty())continue;
            msgs.put(new org.json.JSONObject().put("t",body.substring(0,Math.min(1200,body.length())))
                .put("o",row.optBoolean("o")));
        }
        if(msgs.length()==0)return;
        org.json.JSONArray previous=readChats(a,owner);
        org.json.JSONArray next=new org.json.JSONArray();
        org.json.JSONObject item=new org.json.JSONObject().put("k",key).put("l",label).put("m",msgs);
        org.json.JSONArray actions=conversation.optJSONArray("h");
        if(actions!=null&&actions.length()<=6)item.put("h",actions);
        if(previous.optJSONObject(0)!=null && item.toString().equals(previous.optJSONObject(0).toString()))return;
        next.put(item);
        for(int i=0;i<previous.length()&&next.length()<MAX_OFFLINE_CHATS;i++){
            org.json.JSONObject old=previous.optJSONObject(i);
            if(old!=null&&!key.equals(old.optString("k")))next.put(old);
        }
        writeChats(a,owner,next);
    }
    private static void writeChats(Activity a,String owner,org.json.JSONArray chats)throws Exception{
        android.util.AtomicFile target=chatsFile(a,owner);
        java.io.FileOutputStream out=target.startWrite();
        try{out.write(chats.toString().getBytes(StandardCharsets.UTF_8));target.finishWrite(out);}
        catch(Exception e){target.failWrite(out);throw e;}
    }
    private static void captureConversation(Activity a,WebView w,String owner){
        String url=w.getUrl();
        if(owner==null||url==null||!(url.startsWith("https://72virgin.com/")||
            url.startsWith("https://www.72virgin.com/"))||CHAT_CAPTURE_BUSY.containsKey(w))return;
        CHAT_CAPTURE_BUSY.put(w,Boolean.TRUE);
        try{
            w.evaluateJavascript(CHAT_CAPTURE,result->{
                CHAT_CAPTURE_BUSY.remove(w);
                if(a.isFinishing()||a.isDestroyed()||!hasConnection(a)||
                    !url.equals(w.getUrl())||!owner.equals(cacheOwner(a))||result==null||
                    result.length()>800000)return;
                try{
                    Object decoded=new org.json.JSONTokener(result).nextValue();
                    if(decoded instanceof String)
                        storeChat(a,owner,new org.json.JSONObject((String)decoded));
                }catch(Exception e){android.util.Log.w("72VirginOffline","Conversation snapshot skipped",e);}
            });
        }catch(Exception e){CHAT_CAPTURE_BUSY.remove(w);}
    }
    private static android.widget.TextView offlineText(Activity a,String value,int size){
        android.widget.TextView view=new android.widget.TextView(a);
        view.setText(value);
        view.setTextColor(android.graphics.Color.rgb(23,32,48));
        view.setTextSize(size);
        return view;
    }
    private static android.widget.Button offlineButton(Activity a,String value,int icon){
        android.widget.Button b=new android.widget.Button(a);
        b.setAllCaps(false); b.setText(value);
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0);
        b.setCompoundDrawablePadding(dp(a,8));
        return b;
    }

    private static final String ONLINE_CHROME_CAPTURE="(function(){\n if (!document.body || !document.querySelector('#chatList') || document.querySelector('#loginForm'))return null;\n const nav=document.querySelector('#bottomNav');\n const header=document.querySelector('.chat-list-header');\n if(!nav||!header)return null;\n const key = x=>String(x||'').toLowerCase().replace(/[^a-z0-9_-]/g,'').slice(0,40);\n const text = x=>String(x||'').replace(/\\s+/g,' ').trim().slice(0,60);\n function glyph(n){\n   const i=n.querySelector('i');\n   return i ? (Array.from(i.classList).find(c=>/^fa-[a-z0-9-]+$/i.test(c))||'').slice(3) : '';\n }\n const tabs=Array.from(nav.querySelectorAll('.nav-item[data-tab]')).slice(0,8).map(n=>{\n    const name=n.querySelector('span:not(.badge)');\n    return [key(n.getAttribute('data-tab')),text(name?.textContent||n.getAttribute('aria-label')||n.title),glyph(n)];\n }).filter(v=>v[0]&&v[1]&&v[2]);\n const headerIcons=Array.from(header.querySelectorAll('.header-actions button')).slice(0,6).map(b=>{\n    const name=text(b.getAttribute('aria-label')||b.title);\n    const id=key(name.replace(/\\s+/g,'-'));\n    return [id,name,glyph(b)];\n }).filter(v=>v[0]&&v[1]&&v[2]);\n const threadHeader=document.querySelector('#chatWindowHeader #normalHeaderActions');\n const thread=threadHeader?Array.from(threadHeader.querySelectorAll('button')).slice(0,6).map(b=>{\n     const name=text(b.getAttribute('aria-label')||b.title);\n     return [key(name.replace(/\\s+/g,'-')),name,glyph(b)];\n }).filter(v=>v[0]&&v[1]&&v[2]):[];\n if(!tabs.some(x=>x[0]==='chats'))return null;\n const dark=document.body.classList.contains('dark-mode')||document.documentElement.classList.contains('dark-mode');\n return JSON.stringify({n:tabs,h:headerIcons,d:dark,t:thread});\n})()";
    private static final java.util.WeakHashMap<WebView,Long> LAST_CHROME_CAPTURE=new java.util.WeakHashMap<>();
    private static final String DEFAULT_ONLINE_TABS="[[\"chats\",\"Chats\",\"comment-dots\"],[\"status\",\"Status\",\"circle\"],[\"calls\",\"Calls\",\"phone\"],[\"notifications\",\"Notifications\",\"bell\"],[\"feed\",\"Feed\",\"newspaper\"],[\"profile\",\"Me\",\"user\"]]";
    private static final String DEFAULT_ONLINE_HEADER="[[\"refresh\",\"Refresh\",\"sync-alt\"],[\"articles\",\"Articles\",\"newspaper\"],[\"settings\",\"Settings\",\"cog\"],[\"toggle-dark-mode\",\"Toggle Dark Mode\",\"moon\"],[\"logout\",\"Logout\",\"sign-out-alt\"]]";
    private static final String DEFAULT_THREAD_HEADER="[[\"voice-call\",\"Voice Call\",\"phone\"],[\"voice-to-text\",\"Voice to Text\",\"microphone\"],[\"block-user\",\"Block User\",\"ban\"]]";
    private static org.json.JSONArray arr(String raw){
        try{return new org.json.JSONArray(raw);}catch(Exception e){return new org.json.JSONArray();}
    }
    private static org.json.JSONObject onlineChrome(Activity a,String owner){
        try{return new org.json.JSONObject(cachePrefs(a).getString(owner+"_online_chrome","{}"));}
        catch(Exception e){return new org.json.JSONObject();}
    }
    private static void captureOnlineChrome(Activity a,WebView w,String owner){
        String url=w.getUrl();
        if(url==null||!(url.startsWith("https://72virgin.com/")||url.startsWith("https://www.72virgin.com/")))return;
        long now=android.os.SystemClock.elapsedRealtime();
        Long prev=LAST_CHROME_CAPTURE.get(w);
        if(prev!=null&&now-prev<5000)return;
        LAST_CHROME_CAPTURE.put(w,now);
        try{
            w.evaluateJavascript(ONLINE_CHROME_CAPTURE,result->{
                if(result==null||result.length()>16000||a.isDestroyed()||a.isFinishing()||
                   !url.equals(w.getUrl())||!owner.equals(cacheOwner(a))||!hasConnection(a))return;
                try{
                    Object raw=new org.json.JSONTokener(result).nextValue();
                    if(!(raw instanceof String))return;
                    org.json.JSONObject data=new org.json.JSONObject((String)raw);
                    if(data.optJSONArray("n")==null||data.optJSONArray("h")==null)return;
                    String saved=data.toString(),key=owner+"_online_chrome";
                    if(!saved.equals(cachePrefs(a).getString(key,"")))cachePrefs(a).edit().putString(key,saved).apply();
                }catch(Exception ignored){}
            });
        }catch(Exception ignored){}
    }
    // Font Awesome Free 6.0.0-beta3 by Fonticons, Inc.
    // Icon artwork CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
    // Original online glyphs via https://fontawesome.com/ (no downloaded font needed offline).
    private static final class OnlineIcon extends android.graphics.drawable.Drawable {
        private final int width,height,size;
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path[] paths;
        OnlineIcon(int width,int height,int size,int tint,String... svg){
            this.width=width;this.height=height;this.size=size;
            paint.setColor(tint);
            paths=new android.graphics.Path[svg.length];
            for(int i=0;i<svg.length;i++)paths[i]=androidx.core.graphics.PathParser.createPathFromPathData(svg[i]);
        }
        @Override public void draw(android.graphics.Canvas canvas){
            android.graphics.Rect r=getBounds();
            float scale=Math.min((float)r.width()/width,(float)r.height()/height);
            int save=canvas.save();
            canvas.translate(r.left+(r.width()-width*scale)/2,r.top+(r.height()-height*scale)/2);
            canvas.scale(scale,scale);
            for(android.graphics.Path p:paths)if(p!=null)canvas.drawPath(p,paint);
            canvas.restoreToCount(save);
        }
        @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(android.graphics.ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        @Override public int getIntrinsicWidth(){return size;}
        @Override public int getIntrinsicHeight(){return size;}
    }
    private static OnlineIcon onlineIcon(String name,int size,int tint){
        switch(name){
            case "comment-dots": return new OnlineIcon(512,512,size,tint,"M256 31.1c-141.4 0-255.1 93.12-255.1 208c0 49.62 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734c1.249 3 4.021 4.766 7.271 4.766c66.25 0 115.1-31.76 140.6-51.39c32.63 12.25 69.02 19.39 107.4 19.39c141.4 0 255.1-93.13 255.1-207.1S397.4 31.1 256 31.1zM127.1 271.1c-17.75 0-32-14.25-32-31.1s14.25-32 32-32s32 14.25 32 32S145.7 271.1 127.1 271.1zM256 271.1c-17.75 0-31.1-14.25-31.1-31.1s14.25-32 31.1-32s31.1 14.25 31.1 32S273.8 271.1 256 271.1zM383.1 271.1c-17.75 0-32-14.25-32-31.1s14.25-32 32-32s32 14.25 32 32S401.7 271.1 383.1 271.1z");
            case "circle": return new OnlineIcon(512,512,size,tint,"M512 256c0 141.4-114.6 256-256 256s-256-114.6-256-256s114.6-256 256-256S512 114.6 512 256z");
            case "phone": return new OnlineIcon(512,512,size,tint,"M511.2 387l-23.25 100.8c-3.266 14.25-15.79 24.22-30.46 24.22C205.2 512 0 306.8 0 54.5c0-14.66 9.969-27.2 24.22-30.45l100.8-23.25C139.7-2.602 154.7 5.018 160.8 18.92l46.52 108.5c5.438 12.78 1.77 27.67-8.98 36.45L144.5 207.1c33.98 69.22 90.26 125.5 159.5 159.5l44.08-53.8c8.688-10.78 23.69-14.51 36.47-8.975l108.5 46.51C506.1 357.2 514.6 372.4 511.2 387z");
            case "bell": return new OnlineIcon(448,512,size,tint,"M256 32V51.2C329 66.03 384 130.6 384 208V226.8C384 273.9 401.3 319.2 432.5 354.4L439.9 362.7C448.3 372.2 450.4 385.6 445.2 397.1C440 408.6 428.6 416 416 416H32C19.4 416 7.971 408.6 2.809 397.1C-2.353 385.6-.2883 372.2 8.084 362.7L15.5 354.4C46.74 319.2 64 273.9 64 226.8V208C64 130.6 118.1 66.03 192 51.2V32C192 14.33 206.3 0 224 0C241.7 0 256 14.33 256 32H256zM224 512C207 512 190.7 505.3 178.7 493.3C166.7 481.3 160 464.1 160 448H288C288 464.1 281.3 481.3 269.3 493.3C257.3 505.3 240.1 512 224 512z");
            case "newspaper": return new OnlineIcon(512,512,size,tint,"M480 32H128C110.3 32 96 46.33 96 64v336C96 408.8 88.84 416 80 416S64 408.8 64 400V96H32C14.33 96 0 110.3 0 128v288c0 35.35 28.65 64 64 64h384c35.35 0 64-28.65 64-64V64C512 46.33 497.7 32 480 32zM272 416h-96C167.2 416 160 408.8 160 400C160 391.2 167.2 384 176 384h96c8.836 0 16 7.162 16 16C288 408.8 280.8 416 272 416zM272 320h-96C167.2 320 160 312.8 160 304C160 295.2 167.2 288 176 288h96C280.8 288 288 295.2 288 304C288 312.8 280.8 320 272 320zM432 416h-96c-8.836 0-16-7.164-16-16c0-8.838 7.164-16 16-16h96c8.836 0 16 7.162 16 16C448 408.8 440.8 416 432 416zM432 320h-96C327.2 320 320 312.8 320 304C320 295.2 327.2 288 336 288h96C440.8 288 448 295.2 448 304C448 312.8 440.8 320 432 320zM448 208C448 216.8 440.8 224 432 224h-256C167.2 224 160 216.8 160 208v-96C160 103.2 167.2 96 176 96h256C440.8 96 448 103.2 448 112V208z");
            case "user": return new OnlineIcon(448,512,size,tint,"M224 256c70.7 0 128-57.31 128-128s-57.3-128-128-128C153.3 0 96 57.31 96 128S153.3 256 224 256zM274.7 304H173.3C77.61 304 0 381.6 0 477.3c0 19.14 15.52 34.67 34.66 34.67h378.7C432.5 512 448 496.5 448 477.3C448 381.6 370.4 304 274.7 304z");
            case "sync-alt": return new OnlineIcon(512,512,size,tint,"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z");
            case "cog": return new OnlineIcon(512,512,size,tint,"M499.5 332c0-5.66-3.112-11.13-8.203-14.07l-46.61-26.91C446.8 279.6 448 267.1 448 256s-1.242-23.65-3.34-35.02l46.61-26.91c5.092-2.941 8.203-8.411 8.203-14.07c0-14.1-41.98-99.04-63.86-99.04c-2.832 0-5.688 .7266-8.246 2.203l-46.72 26.98C362.9 94.98 342.4 83.1 320 75.16V21.28c0-7.523-5.162-14.28-12.53-15.82C290.8 1.977 273.7 0 256 0s-34.85 1.977-51.48 5.461C197.2 7.004 192 13.76 192 21.28v53.88C169.6 83.1 149.1 94.98 131.4 110.1L84.63 83.16C82.08 81.68 79.22 80.95 76.39 80.95c-19.72 0-63.86 81.95-63.86 99.04c0 5.66 3.112 11.13 8.203 14.07l46.61 26.91C65.24 232.4 64 244 64 256s1.242 23.65 3.34 35.02l-46.61 26.91c-5.092 2.941-8.203 8.411-8.203 14.07c0 14.1 41.98 99.04 63.86 99.04c2.832 0 5.688-.7266 8.246-2.203l46.72-26.98C149.1 417 169.6 428.9 192 436.8v53.88c0 7.523 5.162 14.28 12.53 15.82C221.2 510 238.3 512 255.1 512s34.85-1.977 51.48-5.461C314.8 504.1 320 498.2 320 490.7v-53.88c22.42-7.938 42.93-19.82 60.65-34.97l46.72 26.98c2.557 1.477 5.416 2.203 8.246 2.203C455.3 431 499.5 349.1 499.5 332zM256 336c-44.11 0-80-35.89-80-80S211.9 176 256 176s80 35.89 80 80S300.1 336 256 336z");
            case "moon": return new OnlineIcon(512,512,size,tint,"M32 256c0-123.8 100.3-224 223.8-224c11.36 0 29.7 1.668 40.9 3.746c9.616 1.777 11.75 14.63 3.279 19.44C245 86.5 211.2 144.6 211.2 207.8c0 109.7 99.71 193 208.3 172.3c9.561-1.805 16.28 9.324 10.11 16.95C387.9 448.6 324.8 480 255.8 480C132.1 480 32 379.6 32 256z");
            case "sign-out-alt": return new OnlineIcon(512,512,size,tint,"M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z");
            case "arrow-left": return new OnlineIcon(448,512,size,tint,"M447.1 256C447.1 273.7 433.7 288 416 288H109.3l105.4 105.4c12.5 12.5 12.5 32.75 0 45.25C208.4 444.9 200.2 448 192 448s-16.38-3.125-22.62-9.375l-160-160c-12.5-12.5-12.5-32.75 0-45.25l160-160c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L109.3 224H416C433.7 224 447.1 238.3 447.1 256z");
            case "microphone": return new OnlineIcon(384,512,size,tint,"M192 352c53.03 0 96-42.97 96-96v-160c0-53.03-42.97-96-96-96s-96 42.97-96 96v160C96 309 138.1 352 192 352zM344 192C330.7 192 320 202.7 320 215.1V256c0 73.33-61.97 132.4-136.3 127.7c-66.08-4.169-119.7-66.59-119.7-132.8L64 215.1C64 202.7 53.25 192 40 192S16 202.7 16 215.1v32.15c0 89.66 63.97 169.6 152 181.7V464H128c-18.19 0-32.84 15.18-31.96 33.57C96.43 505.8 103.8 512 112 512h160c8.222 0 15.57-6.216 15.96-14.43C288.8 479.2 274.2 464 256 464h-40v-33.77C301.7 418.5 368 344.9 368 256V215.1C368 202.7 357.3 192 344 192z");
            case "info-circle": return new OnlineIcon(512,512,size,tint,"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c17.67 0 32 14.33 32 32c0 17.67-14.33 32-32 32S224 177.7 224 160C224 142.3 238.3 128 256 128zM296 384h-80C202.8 384 192 373.3 192 360s10.75-24 24-24h16v-64H224c-13.25 0-24-10.75-24-24S210.8 224 224 224h32c13.25 0 24 10.75 24 24v88h16c13.25 0 24 10.75 24 24S309.3 384 296 384z");
            case "ban": return new OnlineIcon(512,512,size,tint,"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM64 256c0-41.4 13.3-79.68 35.68-111.1l267.4 267.4C335.7 434.7 297.4 448 256 448C150.1 448 64 361.9 64 256zM412.3 367.1L144.9 99.68C176.3 77.3 214.6 64 256 64c105.9 0 192 86.13 192 192C448 297.4 434.7 335.7 412.3 367.1z");
            case "search": return new OnlineIcon(512,512,size,tint,"M500.3 443.7l-119.7-119.7c27.22-40.41 40.65-90.9 33.46-144.7C401.8 87.79 326.8 13.32 235.2 1.723C99.01-15.51-15.51 99.01 1.724 235.2c11.6 91.64 86.08 166.7 177.6 178.9c53.8 7.189 104.3-6.236 144.7-33.46l119.7 119.7c15.62 15.62 40.95 15.62 56.57 0C515.9 484.7 515.9 459.3 500.3 443.7zM79.1 208c0-70.58 57.42-128 128-128s128 57.42 128 128c0 70.58-57.42 128-128 128S79.1 278.6 79.1 208z");
            case "comment": return new OnlineIcon(512,512,size,tint,"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z");
            case "comments": return new OnlineIcon(640,512,size,tint,"M416 176C416 78.8 322.9 0 208 0S0 78.8 0 176c0 39.57 15.62 75.96 41.67 105.4c-16.39 32.76-39.23 57.32-39.59 57.68c-2.1 2.205-2.67 5.475-1.441 8.354C1.9 350.3 4.602 352 7.66 352c38.35 0 70.76-11.12 95.74-24.04C134.2 343.1 169.8 352 208 352C322.9 352 416 273.2 416 176zM599.6 443.7C624.8 413.9 640 376.6 640 336C640 238.8 554 160 448 160c-.3145 0-.6191 .041-.9336 .043C447.5 165.3 448 170.6 448 176c0 98.62-79.68 181.2-186.1 202.5C282.7 455.1 357.1 512 448 512c33.69 0 65.32-8.008 92.85-21.98C565.2 502 596.1 512 632.3 512c3.059 0 5.76-1.725 7.02-4.605c1.229-2.879 .6582-6.148-1.441-8.354C637.6 498.7 615.9 475.3 599.6 443.7z");
            case "quran": return new OnlineIcon(448,512,size,tint,"M352 0H48C21.49 0 0 21.49 0 48v288c0 14.16 6.246 26.76 16 35.54v81.36C6.607 458.5 0 468.3 0 479.1C0 497.7 14.33 512 31.1 512h320c53.02 0 96-42.98 96-96V96C448 42.98 405 0 352 0zM324.8 170.4c3.006 .4297 4.295 4.154 2.004 6.301L306.2 196.9l4.869 28.5c.4297 2.434-1.576 4.439-3.725 4.439c-.5723 0-1.145-.1445-1.719-.4297L280 215.9l-25.63 13.46c-.5723 .2852-1.145 .4297-1.719 .4297c-2.146 0-4.152-2.006-3.723-4.439l4.869-28.5l-20.62-20.19c-2.291-2.146-1.002-5.871 2.006-6.301l28.64-4.152l12.89-25.92C277.3 138.9 278.7 138.2 280 138.2s2.721 .7168 3.295 2.148l12.89 25.92L324.8 170.4zM216 72c23.66 0 46.61 6.953 66.36 20.09c3.219 2.141 4.438 6.281 2.906 9.844c-1.547 3.547-5.453 5.562-9.172 4.594C268.8 104.8 262.2 104 256 104C207.5 104 168 143.5 168 192S207.5 280 256 280c6.234 0 12.81-.8281 20.09-2.531c3.719-.9687 7.625 1.047 9.172 4.594c1.531 3.562 .3125 7.703-2.906 9.844C262.6 305 239.7 312 216 312C149.8 312 96 258.2 96 192S149.8 72 216 72zM352 448H64v-64h288c17.67 0 32 14.33 32 32C384 433.7 369.7 448 352 448z");
            case "home": return new OnlineIcon(576,512,size,tint,"M575.8 255.5C575.8 273.5 560.8 287.6 543.8 287.6H511.8L512.5 447.7C512.5 450.5 512.3 453.1 512 455.8V472C512 494.1 494.1 512 472 512H456C454.9 512 453.8 511.1 452.7 511.9C451.3 511.1 449.9 512 448.5 512H392C369.9 512 352 494.1 352 472V384C352 366.3 337.7 352 320 352H256C238.3 352 224 366.3 224 384V472C224 494.1 206.1 512 184 512H128.1C126.6 512 125.1 511.9 123.6 511.8C122.4 511.9 121.2 512 120 512H104C81.91 512 64 494.1 64 472V360C64 359.1 64.03 358.1 64.09 357.2V287.6H32.05C14.02 287.6 0 273.5 0 255.5C0 246.5 3.004 238.5 10.01 231.5L266.4 8.016C273.4 1.002 281.4 0 288.4 0C295.4 0 303.4 2.004 309.5 7.014L564.8 231.5C572.8 238.5 576.9 246.5 575.8 255.5L575.8 255.5z");
            case "ellipsis-v": return new OnlineIcon(128,512,size,tint,"M64 360C94.93 360 120 385.1 120 416C120 446.9 94.93 472 64 472C33.07 472 8 446.9 8 416C8 385.1 33.07 360 64 360zM64 200C94.93 200 120 225.1 120 256C120 286.9 94.93 312 64 312C33.07 312 8 286.9 8 256C8 225.1 33.07 200 64 200zM64 152C33.07 152 8 126.9 8 96C8 65.07 33.07 40 64 40C94.93 40 120 65.07 120 96C120 126.9 94.93 152 64 152z");
            case "video": return new OnlineIcon(576,512,size,tint,"M384 112v288c0 26.51-21.49 48-48 48h-288c-26.51 0-48-21.49-48-48v-288c0-26.51 21.49-48 48-48h288C362.5 64 384 85.49 384 112zM576 127.5v256.9c0 25.5-29.17 40.39-50.39 25.79L416 334.7V177.3l109.6-75.56C546.9 87.13 576 102.1 576 127.5z");
            case "user-circle": return new OnlineIcon(512,512,size,tint,"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c39.77 0 72 32.24 72 72S295.8 272 256 272c-39.76 0-72-32.24-72-72S216.2 128 256 128zM256 448c-52.93 0-100.9-21.53-135.7-56.29C136.5 349.9 176.5 320 224 320h64c47.54 0 87.54 29.88 103.7 71.71C356.9 426.5 308.9 448 256 448z");
            case "sun": return new OnlineIcon(512,512,size,tint,"M256 159.1c-53.02 0-95.1 42.98-95.1 95.1S202.1 351.1 256 351.1s95.1-42.98 95.1-95.1S309 159.1 256 159.1zM509.3 347L446.1 255.1l63.15-91.01c6.332-9.125 1.104-21.74-9.826-23.72l-109-19.7l-19.7-109c-1.975-10.93-14.59-16.16-23.72-9.824L256 65.89L164.1 2.736c-9.125-6.332-21.74-1.107-23.72 9.824L121.6 121.6L12.56 141.3C1.633 143.2-3.596 155.9 2.736 164.1L65.89 256l-63.15 91.01c-6.332 9.125-1.105 21.74 9.824 23.72l109 19.7l19.7 109c1.975 10.93 14.59 16.16 23.72 9.824L256 446.1l91.01 63.15c9.127 6.334 21.75 1.107 23.72-9.822l19.7-109l109-19.7C510.4 368.8 515.6 356.1 509.3 347zM256 383.1c-70.69 0-127.1-57.31-127.1-127.1c0-70.69 57.31-127.1 127.1-127.1s127.1 57.3 127.1 127.1C383.1 326.7 326.7 383.1 256 383.1z");
            case "paper-plane": return new OnlineIcon(512,512,size,tint,"M511.6 36.86l-64 415.1c-1.5 9.734-7.375 18.22-15.97 23.05c-4.844 2.719-10.27 4.097-15.68 4.097c-4.188 0-8.319-.8154-12.29-2.472l-122.6-51.1l-50.86 76.29C226.3 508.5 219.8 512 212.8 512C201.3 512 192 502.7 192 491.2v-96.18c0-7.115 2.372-14.03 6.742-19.64L416 96l-293.7 264.3L19.69 317.5C8.438 312.8 .8125 302.2 .0625 289.1s5.469-23.72 16.06-29.77l448-255.1c10.69-6.109 23.88-5.547 34 1.406S513.5 24.72 511.6 36.86z");
            case "plus": return new OnlineIcon(448,512,size,tint,"M432 256c0 17.69-14.33 32.01-32 32.01H256v144c0 17.69-14.33 31.99-32 31.99s-32-14.3-32-31.99v-144H48c-17.67 0-32-14.32-32-32.01s14.33-31.99 32-31.99H192v-144c0-17.69 14.33-32.01 32-32.01s32 14.32 32 32.01v144h144C417.7 224 432 238.3 432 256z");
            case "chevron-left": return new OnlineIcon(320,512,size,tint,"M224 480c-8.188 0-16.38-3.125-22.62-9.375l-192-192c-12.5-12.5-12.5-32.75 0-45.25l192-192c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L77.25 256l169.4 169.4c12.5 12.5 12.5 32.75 0 45.25C240.4 476.9 232.2 480 224 480z");
            case "bars": return new OnlineIcon(448,512,size,tint,"M0 96C0 78.33 14.33 64 32 64H416C433.7 64 448 78.33 448 96C448 113.7 433.7 128 416 128H32C14.33 128 0 113.7 0 96zM0 256C0 238.3 14.33 224 32 224H416C433.7 224 448 238.3 448 256C448 273.7 433.7 288 416 288H32C14.33 288 0 273.7 0 256zM416 448H32C14.33 448 0 433.7 0 416C0 398.3 14.33 384 32 384H416C433.7 384 448 398.3 448 416C448 433.7 433.7 448 416 448z");
            case "arrow-rotate-right": return new OnlineIcon(512,512,size,tint,"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z");
            case "gear": return new OnlineIcon(512,512,size,tint,"M499.5 332c0-5.66-3.112-11.13-8.203-14.07l-46.61-26.91C446.8 279.6 448 267.1 448 256s-1.242-23.65-3.34-35.02l46.61-26.91c5.092-2.941 8.203-8.411 8.203-14.07c0-14.1-41.98-99.04-63.86-99.04c-2.832 0-5.688 .7266-8.246 2.203l-46.72 26.98C362.9 94.98 342.4 83.1 320 75.16V21.28c0-7.523-5.162-14.28-12.53-15.82C290.8 1.977 273.7 0 256 0s-34.85 1.977-51.48 5.461C197.2 7.004 192 13.76 192 21.28v53.88C169.6 83.1 149.1 94.98 131.4 110.1L84.63 83.16C82.08 81.68 79.22 80.95 76.39 80.95c-19.72 0-63.86 81.95-63.86 99.04c0 5.66 3.112 11.13 8.203 14.07l46.61 26.91C65.24 232.4 64 244 64 256s1.242 23.65 3.34 35.02l-46.61 26.91c-5.092 2.941-8.203 8.411-8.203 14.07c0 14.1 41.98 99.04 63.86 99.04c2.832 0 5.688-.7266 8.246-2.203l46.72-26.98C149.1 417 169.6 428.9 192 436.8v53.88c0 7.523 5.162 14.28 12.53 15.82C221.2 510 238.3 512 255.1 512s34.85-1.977 51.48-5.461C314.8 504.1 320 498.2 320 490.7v-53.88c22.42-7.938 42.93-19.82 60.65-34.97l46.72 26.98c2.557 1.477 5.416 2.203 8.246 2.203C455.3 431 499.5 349.1 499.5 332zM256 336c-44.11 0-80-35.89-80-80S211.9 176 256 176s80 35.89 80 80S300.1 336 256 336z");
            case "right-from-bracket": return new OnlineIcon(512,512,size,tint,"M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z");
            case "circle-info": return new OnlineIcon(512,512,size,tint,"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c17.67 0 32 14.33 32 32c0 17.67-14.33 32-32 32S224 177.7 224 160C224 142.3 238.3 128 256 128zM296 384h-80C202.8 384 192 373.3 192 360s10.75-24 24-24h16v-64H224c-13.25 0-24-10.75-24-24S210.8 224 224 224h32c13.25 0 24 10.75 24 24v88h16c13.25 0 24 10.75 24 24S309.3 384 296 384z");
            case "ellipsis-vertical": return new OnlineIcon(128,512,size,tint,"M64 360C94.93 360 120 385.1 120 416C120 446.9 94.93 472 64 472C33.07 472 8 446.9 8 416C8 385.1 33.07 360 64 360zM64 200C94.93 200 120 225.1 120 256C120 286.9 94.93 312 64 312C33.07 312 8 286.9 8 256C8 225.1 33.07 200 64 200zM64 152C33.07 152 8 126.9 8 96C8 65.07 33.07 40 64 40C94.93 40 120 65.07 120 96C120 126.9 94.93 152 64 152z");
            case "house": return new OnlineIcon(576,512,size,tint,"M575.8 255.5C575.8 273.5 560.8 287.6 543.8 287.6H511.8L512.5 447.7C512.5 450.5 512.3 453.1 512 455.8V472C512 494.1 494.1 512 472 512H456C454.9 512 453.8 511.1 452.7 511.9C451.3 511.1 449.9 512 448.5 512H392C369.9 512 352 494.1 352 472V384C352 366.3 337.7 352 320 352H256C238.3 352 224 366.3 224 384V472C224 494.1 206.1 512 184 512H128.1C126.6 512 125.1 511.9 123.6 511.8C122.4 511.9 121.2 512 120 512H104C81.91 512 64 494.1 64 472V360C64 359.1 64.03 358.1 64.09 357.2V287.6H32.05C14.02 287.6 0 273.5 0 255.5C0 246.5 3.004 238.5 10.01 231.5L266.4 8.016C273.4 1.002 281.4 0 288.4 0C295.4 0 303.4 2.004 309.5 7.014L564.8 231.5C572.8 238.5 576.9 246.5 575.8 255.5L575.8 255.5z");
            case "message": return new OnlineIcon(512,512,size,tint,"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z");
            case "comment-alt": return new OnlineIcon(512,512,size,tint,"M256 32C114.6 32 .0272 125.1 .0272 240c0 49.63 21.35 94.98 56.97 130.7c-12.5 50.37-54.27 95.27-54.77 95.77c-2.25 2.25-2.875 5.734-1.5 8.734C1.979 478.2 4.75 480 8 480c66.25 0 115.1-31.76 140.6-51.39C181.2 440.9 217.6 448 256 448c141.4 0 255.1-93.13 255.1-208S397.4 32 256 32z");
            case "refresh": return new OnlineIcon(512,512,size,tint,"M449.9 39.96l-48.5 48.53C362.5 53.19 311.4 32 256 32C161.5 32 78.59 92.34 49.58 182.2c-5.438 16.81 3.797 34.88 20.61 40.28c16.97 5.5 34.86-3.812 40.3-20.59C130.9 138.5 189.4 96 256 96c37.96 0 73 14.18 100.2 37.8L311.1 178C295.1 194.8 306.8 223.4 330.4 224h146.9C487.7 223.7 496 215.3 496 204.9V59.04C496 34.99 466.9 22.95 449.9 39.96zM441.8 289.6c-16.94-5.438-34.88 3.812-40.3 20.59C381.1 373.5 322.6 416 256 416c-37.96 0-73-14.18-100.2-37.8L200 334C216.9 317.2 205.2 288.6 181.6 288H34.66C24.32 288.3 16 296.7 16 307.1v145.9c0 24.04 29.07 36.08 46.07 19.07l48.5-48.53C149.5 458.8 200.6 480 255.1 480c94.45 0 177.4-60.34 206.4-150.2C467.9 313 458.6 294.1 441.8 289.6z");
            case "magnifying-glass": return new OnlineIcon(512,512,size,tint,"M500.3 443.7l-119.7-119.7c27.22-40.41 40.65-90.9 33.46-144.7C401.8 87.79 326.8 13.32 235.2 1.723C99.01-15.51-15.51 99.01 1.724 235.2c11.6 91.64 86.08 166.7 177.6 178.9c53.8 7.189 104.3-6.236 144.7-33.46l119.7 119.7c15.62 15.62 40.95 15.62 56.57 0C515.9 484.7 515.9 459.3 500.3 443.7zM79.1 208c0-70.58 57.42-128 128-128s128 57.42 128 128c0 70.58-57.42 128-128 128S79.1 278.6 79.1 208z");
            case "bookmark": return new OnlineIcon(384,512,size,tint,"M384 48V512l-192-112L0 512V48C0 21.5 21.5 0 48 0h288C362.5 0 384 21.5 384 48z");
            case "users": return new OnlineIcon(640,512,size,tint,"M319.9 320c57.41 0 103.1-46.56 103.1-104c0-57.44-46.54-104-103.1-104c-57.41 0-103.1 46.56-103.1 104C215.9 273.4 262.5 320 319.9 320zM369.9 352H270.1C191.6 352 128 411.7 128 485.3C128 500.1 140.7 512 156.4 512h327.2C499.3 512 512 500.1 512 485.3C512 411.7 448.4 352 369.9 352zM512 160c44.18 0 80-35.82 80-80S556.2 0 512 0c-44.18 0-80 35.82-80 80S467.8 160 512 160zM183.9 216c0-5.449 .9824-10.63 1.609-15.91C174.6 194.1 162.6 192 149.9 192H88.08C39.44 192 0 233.8 0 285.3C0 295.6 7.887 304 17.62 304h199.5C196.7 280.2 183.9 249.7 183.9 216zM128 160c44.18 0 80-35.82 80-80S172.2 0 128 0C83.82 0 48 35.82 48 80S83.82 160 128 160zM551.9 192h-61.84c-12.8 0-24.88 3.037-35.86 8.24C454.8 205.5 455.8 210.6 455.8 216c0 33.71-12.78 64.21-33.16 88h199.7C632.1 304 640 295.6 640 285.3C640 233.8 600.6 192 551.9 192z");
            case "user-friends": return new OnlineIcon(640,512,size,tint,"M224 256c70.7 0 128-57.31 128-128S294.7 0 224 0C153.3 0 96 57.31 96 128S153.3 256 224 256zM274.7 304H173.3c-95.73 0-173.3 77.6-173.3 173.3C0 496.5 15.52 512 34.66 512H413.3C432.5 512 448 496.5 448 477.3C448 381.6 370.4 304 274.7 304zM479.1 320h-73.85C451.2 357.7 480 414.1 480 477.3C480 490.1 476.2 501.9 470 512h138C625.7 512 640 497.6 640 479.1C640 391.6 568.4 320 479.1 320zM432 256C493.9 256 544 205.9 544 144S493.9 32 432 32c-25.11 0-48.04 8.555-66.72 22.51C376.8 76.63 384 101.4 384 128c0 35.52-11.93 68.14-31.59 94.71C372.7 243.2 400.8 256 432 256z");
            case "robot": return new OnlineIcon(640,512,size,tint,"M9.375 233.4C3.375 239.4 0 247.5 0 256v128c0 8.5 3.375 16.62 9.375 22.62S23.5 416 32 416h32V224H32C23.5 224 15.38 227.4 9.375 233.4zM464 96H352V32c0-17.62-14.38-32-32-32S288 14.38 288 32v64H176C131.8 96 96 131.8 96 176V448c0 35.38 28.62 64 64 64h320c35.38 0 64-28.62 64-64V176C544 131.8 508.3 96 464 96zM256 416H192v-32h64V416zM224 296C201.9 296 184 278.1 184 256S201.9 216 224 216S264 233.9 264 256S246.1 296 224 296zM352 416H288v-32h64V416zM448 416h-64v-32h64V416zM416 296c-22.12 0-40-17.88-40-40S393.9 216 416 216S456 233.9 456 256S438.1 296 416 296zM630.6 233.4C624.6 227.4 616.5 224 608 224h-32v192h32c8.5 0 16.62-3.375 22.62-9.375S640 392.5 640 384V256C640 247.5 636.6 239.4 630.6 233.4z");
            case "feather": return new OnlineIcon(512,512,size,tint,"M483.4 244.2L351.9 287.1h97.74c-9.874 10.62 3.75-3.125-46.24 46.87l-147.6 49.12h98.24c-74.99 73.12-194.6 70.62-246.8 54.1l-66.14 65.99c-9.374 9.374-24.6 9.374-33.98 0s-9.374-24.6 0-33.98l259.5-259.2c6.249-6.25 6.249-16.37 0-22.62c-6.249-6.249-16.37-6.249-22.62 0l-178.4 178.2C58.78 306.1 68.61 216.7 129.1 156.3l85.74-85.68c90.62-90.62 189.8-88.27 252.3-25.78C517.8 95.34 528.9 169.7 483.4 244.2z");
            case "feather-alt": return new OnlineIcon(512,512,size,tint,"M467.1 241.1L351.1 288h94.34c-7.711 14.85-16.29 29.28-25.87 43.01l-132.5 52.99h85.65c-59.34 52.71-144.1 80.34-264.5 52.82l-68.13 68.13c-9.38 9.38-24.56 9.374-33.94 0c-9.375-9.375-9.375-24.56 0-33.94l253.4-253.4c4.846-6.275 4.643-15.19-1.113-20.95c-6.25-6.25-16.38-6.25-22.62 0l-168.6 168.6C24.56 58 366.9 8.118 478.9 .0846c18.87-1.354 34.41 14.19 33.05 33.05C508.7 78.53 498.5 161.8 467.1 241.1z");
            case "layer-group": return new OnlineIcon(512,512,size,tint,"M499.6 236.3L441.5 210l-161.6 73.25C272.3 286.6 264.3 288.4 256 288.4S239.8 286.6 232.1 283.3L70.5 210L12.38 236.3c-16.5 7.5-16.5 32.5 0 40l233 105.6c6.75 3.125 14.5 3.125 21.25 0l233-105.6C516.1 268.8 516.1 243.8 499.6 236.3zM12.38 148l233 105.8c6.75 3 14.5 3 21.25 0L499.6 148c16.5-7.5 16.5-32.5 0-40l-233-105.8c-6.75-3-14.5-3-21.25 0L12.38 108C-4.125 115.5-4.125 140.5 12.38 148zM499.6 364.1l-57.88-26.25l-161.9 73.38C272.3 414.6 264.3 416.4 256 416.4s-16.25-1.75-23.88-5.125l-161.9-73.38l-57.88 26.25c-16.5 7.5-16.5 32.5 0 40l233 105.6c6.75 3 14.5 3 21.25 0l233-105.6C516.1 396.6 516.1 371.6 499.6 364.1z");
            case "circle-dot": return new OnlineIcon(512,512,size,tint,"M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM352 256c0 52.95-43.05 96-96 96S160 308.1 160 256s43.05-96 96-96S352 203.1 352 256z");
            case "phone-alt": return new OnlineIcon(512,512,size,tint,"M18.92 351.2l108.5-46.52c12.78-5.531 27.77-1.801 36.45 8.98l44.09 53.82c69.25-34 125.5-90.31 159.5-159.5l-53.81-44.04c-10.75-8.781-14.41-23.69-8.974-36.47l46.51-108.5c6.094-13.91 21.1-21.52 35.79-18.11l100.8 23.25c14.25 3.25 24.22 15.8 24.22 30.46c0 252.3-205.2 457.5-457.5 457.5c-14.67 0-27.18-9.968-30.45-24.22l-23.25-100.8C-2.571 372.4 5.018 357.2 18.92 351.2z");
            case "bell-slash": return new OnlineIcon(640,512,size,tint,"M186 120.5C209 85.38 245.4 59.84 288 51.2V32C288 14.33 302.3 .0003 320 .0003C337.7 .0003 352 14.33 352 32V51.2C425 66.03 480 130.6 480 208V226.8C480 273.9 497.3 319.2 528.5 354.4L535.9 362.7C544.3 372.2 546.4 385.6 541.2 397.1C540.1 397.5 540.8 397.1 540.6 398.4L630.8 469.1C641.2 477.3 643.1 492.4 634.9 502.8C626.7 513.2 611.6 515.1 601.2 506.9L9.196 42.89C-1.236 34.71-3.065 19.63 5.112 9.196C13.29-1.236 28.37-3.065 38.81 5.112L186 120.5zM160 226.8V222.1L406.2 416H128C115.4 416 103.1 408.6 98.81 397.1C93.65 385.6 95.71 372.2 104.1 362.7L111.5 354.4C142.7 319.2 160 273.9 160 226.8V226.8zM320 512C303 512 286.7 505.3 274.7 493.3C262.7 481.3 256 464.1 256 448H384C384 464.1 377.3 481.3 365.3 493.3C353.3 505.3 336.1 512 320 512z");
            case "triangle-exclamation": return new OnlineIcon(512,512,size,tint,"M506.3 417l-213.3-364c-16.33-28-57.54-28-73.98 0l-213.2 364C-10.59 444.9 9.849 480 42.74 480h426.6C502.1 480 522.6 445 506.3 417zM232 168c0-13.25 10.75-24 24-24S280 154.8 280 168v128c0 13.25-10.75 24-23.1 24S232 309.3 232 296V168zM256 416c-17.36 0-31.44-14.08-31.44-31.44c0-17.36 14.07-31.44 31.44-31.44s31.44 14.08 31.44 31.44C287.4 401.9 273.4 416 256 416z");
            default: return null;
        }
    }
    private static android.widget.ImageView iconView(Activity a,String name,int size,int tint){
        android.widget.ImageView result=new android.widget.ImageView(a);
        result.setImageDrawable(onlineIcon(name,dp(a,size),tint));
        result.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        return result;
    }

    private static final class OfflineScreen {
        final String owner;
        final android.widget.LinearLayout panel;
        final android.widget.FrameLayout body;
        final WebView archive;
        final android.widget.LinearLayout head,tabs;
        final org.json.JSONObject chrome;
        final int foreground,surface,background,navNeutral;
        final boolean dark;
        OfflineScreen(Activity a,String owner,java.io.File file){
            this.owner=owner;
            chrome=onlineChrome(a,owner);
            dark=chrome.optBoolean("d");
            foreground=dark?0xffe0e0e0:0xff000000;
            surface=dark?0xff121212:0xffffffff;
            background=dark?0xff1e1e1e:0xfff5f8fa;
            navNeutral=dark?0xff999999:0xff888888;
            panel=new android.widget.LinearLayout(a);
            panel.setTag("offline-local-view");
            panel.setOrientation(android.widget.LinearLayout.VERTICAL);
            panel.setClickable(true);
            panel.setBackgroundColor(background);
            head=new android.widget.LinearLayout(a);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            head.setPadding(dp(a,12),0,dp(a,8),0);
            head.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                dark?new int[]{0xff0a0a0a,0xff0a0a0a}:new int[]{0xffc2185b,0xffad1457}));
            panel.addView(head,new android.widget.LinearLayout.LayoutParams(-1,dp(a,60)));
            tabs=new android.widget.LinearLayout(a);
            tabs.setGravity(android.view.Gravity.CENTER_VERTICAL);
            tabs.setBackgroundColor(surface);
            body=new android.widget.FrameLayout(a);
            panel.addView(body,new android.widget.LinearLayout.LayoutParams(-1,0,1));
            panel.addView(tabs,new android.widget.LinearLayout.LayoutParams(-1,dp(a,60)));
            if(file!=null){
                archive=new WebView(a);
                archive.getSettings().setJavaScriptEnabled(false);
                archive.getSettings().setAllowFileAccess(true);
                archive.getSettings().setAllowContentAccess(false);
                archive.getSettings().setBlockNetworkLoads(true);
                archive.setWebViewClient(new android.webkit.WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView view,android.webkit.WebResourceRequest request){return true;}
                    @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
                });
                archive.loadUrl(android.net.Uri.fromFile(file).toString());
            }else archive=null;
        }
        boolean valid(Activity a){return owner.equals(cacheOwner(a))&&!hasConnection(a);}
        void showHome(Activity a){
            if(archive==null){showUnavailable(a,"Feed");return;}
            buildHeader(a,null);
            buildTabs(a,"feed");
            body.removeAllViews();
            body.addView(archive,new android.widget.FrameLayout.LayoutParams(-1,-1));
        }
        android.widget.TextView copy(Activity a,String value,int size){
            android.widget.TextView v=offlineText(a,value,size);
            v.setTextColor(foreground);
            return v;
        }
        void needsNetwork(Activity a,String title){
            if(valid(a))android.widget.Toast.makeText(a,title+" needs an internet connection",android.widget.Toast.LENGTH_SHORT).show();
        }
        void addHeaderIcon(Activity a,String glyph,String label,Runnable click,int width){
            android.widget.ImageView img=iconView(a,glyph,17,android.graphics.Color.WHITE);
            if(img.getDrawable()==null)return;
            img.setContentDescription(label);
            img.setOnClickListener(v->{if(valid(a))click.run();});
            head.addView(img,new android.widget.LinearLayout.LayoutParams(dp(a,width),dp(a,52)));
        }
        void buildHeader(Activity a,org.json.JSONObject chat){
            boolean thread=chat!=null;
            head.removeAllViews();
            if(thread)addHeaderIcon(a,"arrow-left","Back to chats",()->showChats(a),36);
            else{
                android.widget.ImageView logo=iconView(a,"comment-dots",18,android.graphics.Color.WHITE);
                logo.setContentDescription("72Virgin");
                head.addView(logo,new android.widget.LinearLayout.LayoutParams(dp(a,29),dp(a,42)));
            }
            android.widget.TextView title=offlineText(a,thread?chat.optString("l"):"72Virgin",18);
            title.setTextColor(android.graphics.Color.WHITE);
            title.setTypeface(null,android.graphics.Typeface.BOLD);
            title.setTextDirection(android.view.View.TEXT_DIRECTION_LOCALE);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setPadding(dp(a,4),0,0,0);
            head.addView(title,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            org.json.JSONArray actions=thread?chat.optJSONArray("h"):chrome.optJSONArray("h");
            if(actions==null||actions.length()==0)
                actions=arr(thread?DEFAULT_THREAD_HEADER:DEFAULT_ONLINE_HEADER);
            for(int i=0;i<Math.min(actions.length(),6);i++){
                org.json.JSONArray item=actions.optJSONArray(i);
                if(item==null)continue;
                String label=item.optString(1,"");
                addHeaderIcon(a,item.optString(2,""),label,()->needsNetwork(a,label),thread?40:34);
            }
        }
        void buildTabs(Activity a,String selected){
            tabs.removeAllViews();
            tabs.setVisibility(android.view.View.VISIBLE);
            org.json.JSONArray nav=chrome.optJSONArray("n");
            if(nav==null||nav.length()==0)nav=arr(DEFAULT_ONLINE_TABS);
            for(int i=0;i<Math.min(nav.length(),8);i++){
                org.json.JSONArray item=nav.optJSONArray(i);
                if(item==null)continue;
                String key=item.optString(0,""),label=item.optString(1,"");
                int tint=key.equals(selected)?0xff20b2aa:navNeutral;
                android.widget.ImageView glyph=iconView(a,item.optString(2,""),19,tint);
                if(glyph.getDrawable()==null){
                    // Use the verified site's default glyph for this same tab if its class was renamed.
                    org.json.JSONArray defaults=arr(DEFAULT_ONLINE_TABS);
                    for(int k=0;k<defaults.length();k++){
                        org.json.JSONArray row=defaults.optJSONArray(k);
                        if(row!=null&&key.equals(row.optString(0))){
                            glyph.setImageDrawable(onlineIcon(row.optString(2),dp(a,19),tint));break;
                        }
                    }
                }
                android.widget.LinearLayout tab=new android.widget.LinearLayout(a);
                tab.setOrientation(android.widget.LinearLayout.VERTICAL);
                tab.setGravity(android.view.Gravity.CENTER);
                tab.setContentDescription(label);
                tab.setSelected(key.equals(selected));
                tab.addView(glyph,new android.widget.LinearLayout.LayoutParams(dp(a,25),dp(a,24)));
                android.widget.TextView caption=offlineText(a,label,10);
                caption.setTextColor(tint);
                caption.setSingleLine(true);
                caption.setGravity(android.view.Gravity.CENTER);
                tab.addView(caption,new android.widget.LinearLayout.LayoutParams(-1,-2));
                tab.setOnClickListener(v->{
                    if(!valid(a))return;
                    if("chats".equals(key))showChats(a);
                    else if("feed".equals(key))showHome(a);
                    else showUnavailable(a,label);
                });
                tabs.addView(tab,new android.widget.LinearLayout.LayoutParams(0,-1,1));
            }
        }
        void showUnavailable(Activity a,String label){
            needsNetwork(a,label);
        }
        android.widget.LinearLayout scroll(Activity a){
            body.removeAllViews();
            android.widget.ScrollView scroll=new android.widget.ScrollView(a);
            scroll.setFillViewport(true);
            android.widget.LinearLayout list=new android.widget.LinearLayout(a);
            list.setOrientation(android.widget.LinearLayout.VERTICAL);
            list.setPadding(dp(a,16),dp(a,10),dp(a,16),dp(a,16));
            scroll.addView(list);
            body.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
            return list;
        }
        void showChats(Activity a){
            buildHeader(a,null);
            buildTabs(a,"chats");
            android.widget.LinearLayout list=scroll(a);
            android.widget.TextView note=copy(a,"Saved chats",14);
            note.setTextColor(dark?0xffb2dfdb:0xff357a75);
            note.setPadding(0,dp(a,4),0,dp(a,10));
            list.addView(note);
            org.json.JSONArray rows=readChats(a,owner);
            if(rows.length()==0){
                list.addView(copy(a,"Open a conversation online once to save its loaded text here.",15));
            }
            for(int i=0;i<rows.length();i++){
                org.json.JSONObject row=rows.optJSONObject(i);
                if(row==null||row.optJSONArray("m")==null)continue;
                org.json.JSONArray messages=row.optJSONArray("m");
                org.json.JSONObject last=messages.optJSONObject(messages.length()-1);
                String preview=last==null?"":last.optString("t","");
                if(preview.length()>72)preview=preview.substring(0,72)+"…";
                android.widget.LinearLayout entry=new android.widget.LinearLayout(a);
                entry.setGravity(android.view.Gravity.CENTER_VERTICAL);
                entry.setPadding(dp(a,10),dp(a,8),dp(a,10),dp(a,8));
                entry.setBackgroundColor(surface);
                entry.setMinimumHeight(dp(a,62));
                entry.addView(iconView(a,"comment-dots",19,0xff20b2aa),
                    new android.widget.LinearLayout.LayoutParams(dp(a,44),dp(a,44)));
                android.widget.LinearLayout labels=new android.widget.LinearLayout(a);
                labels.setOrientation(android.widget.LinearLayout.VERTICAL);
                labels.addView(copy(a,row.optString("l"),16));
                if(!preview.isEmpty()){
                    android.widget.TextView subtitle=copy(a,preview,13);
                    subtitle.setTextColor(navNeutral);
                    labels.addView(subtitle);
                }
                entry.addView(labels,new android.widget.LinearLayout.LayoutParams(-1,-2));
                entry.setOnClickListener(v->{if(valid(a))showConversation(a,row);});
                list.addView(entry,new android.widget.LinearLayout.LayoutParams(-1,-2));
            }
        }
        void showConversation(Activity a,org.json.JSONObject row){
            buildHeader(a,row);
            tabs.setVisibility(android.view.View.GONE);
            android.widget.LinearLayout list=scroll(a);
            list.addView(copy(a,"Saved messages · Reconnect to send or load more",13));
            org.json.JSONArray msgs=row.optJSONArray("m");
            if(msgs==null)return;
            for(int i=0;i<msgs.length();i++){
                org.json.JSONObject msg=msgs.optJSONObject(i);
                if(msg==null)continue;
                boolean own=msg.optBoolean("o");
                android.widget.TextView bubble=copy(a,msg.optString("t"),16);
                bubble.setTextIsSelectable(true);
                bubble.setPadding(dp(a,12),dp(a,8),dp(a,12),dp(a,8));
                android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
                bg.setCornerRadius(dp(a,14));
                bg.setColor(own?(dark?0xff234943:0xffd1f2eb):surface);
                bubble.setBackground(bg);
                android.widget.LinearLayout.LayoutParams p=new android.widget.LinearLayout.LayoutParams(-2,-2);
                p.gravity=own?android.view.Gravity.END:android.view.Gravity.START;
                p.topMargin=dp(a,6);
                list.addView(bubble,p);
            }
        }
        void destroy(){
            if(panel.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)panel.getParent()).removeView(panel);
            if(archive!=null){body.removeAllViews();archive.destroy();}
        }
    }

    private static void removeArchiveView(Activity a){
        WeakReference<OfflineScreen> ref=SAVED_SCREENS.remove(a);
        OfflineScreen screen=ref==null?null:ref.get();
        if(screen!=null)screen.destroy();
    }
    private static boolean showMainArchive(Activity a){
        if(a.isFinishing()||a.isDestroyed()||!"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return false;
        String owner=cacheOwner(a);
        if(owner==null||hasConnection(a)){removeArchiveView(a);return false;}
        WeakReference<OfflineScreen> ref=SAVED_SCREENS.get(a);
        OfflineScreen previous=ref==null?null:ref.get();
        if(previous!=null&&owner.equals(previous.owner))return true;
        removeArchiveView(a);
        java.io.File file=archiveFile(a,owner);
        boolean savedHome=file.isFile()&&file.length()>=1024;
        boolean savedChats=readChats(a,owner).length()>0;
        if(!savedHome&&!savedChats)return false;
        android.view.View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return false;
        java.io.File feed=feedArchiveFile(a,owner);
        OfflineScreen screen=new OfflineScreen(a,owner,feed.isFile()&&feed.length()>=1024?feed:null);
        screen.showChats(a);
        hideOfflineFallback(a);
        ((android.widget.FrameLayout)decor).addView(screen.panel,new android.widget.FrameLayout.LayoutParams(-1,-1));
        SAVED_SCREENS.put(a,new WeakReference<>(screen));
        return true;
    }
    private static void captureVisibleContent(Activity a,WebView w){
        if(w==null||!hasConnection(a)||!hasSavedLogin(a))return;
        saveMainArchive(a,w);
        String owner=cacheOwner(a);
        if(owner==null)return;
        captureConversation(a,w,owner);
        captureOnlineChrome(a,w,owner);
        String url=w.getUrl();
        if(url==null)return;
        android.net.Uri uri=android.net.Uri.parse(url);
        String host=uri.getHost();
        if(!"https".equalsIgnoreCase(uri.getScheme())||host==null||
            !("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host)||
              "chat.72virgin.com".equalsIgnoreCase(host)))return;
        // Chat can be hosted on the main site under /chat or /messages.
        String pathPart=uri.getPath()==null?"":uri.getPath().toLowerCase(java.util.Locale.ROOT);
        boolean chatPage="chat.72virgin.com".equalsIgnoreCase(host) ||
            pathPart.matches(".*/(?:chat|chats|messages|inbox)(?:/.*)?");
        final String type=chatPage?"chats":"home";
        final String throttleKey=owner+"_"+type;
        long now=android.os.SystemClock.elapsedRealtime();
        Long previous=LAST_CACHE_CAPTURE.get(throttleKey);
        if(previous!=null && now-previous<3000)return;
        // The home and chat feeds need independent capture intervals.
        LAST_CACHE_CAPTURE.put(throttleKey,now);
        String script="(function(){"+
            "if(document.readyState==='loading'||!document.body)return '[]';"+
            "var sel="+(type.equals("chats")
               ? "'[data-msg-id],[data-message-id],[data-testid*=message],[data-testid*=bubble],.message,.chat-message,.message-bubble,.chat-bubble,.msg-bubble,.msg,.bubble,.incoming,.outgoing,[class*=message-item],[class*=chat-message],[class*=messageBubble],[class*=message-bubble],[class*=bubble]'"
               : "'article,[role=article],.article-card,.post-card,.feed-item,.post-item,[data-post-id],[data-article-id],[class*=feed-card],[class*=post-card]'")+";"+
            "var nodes=Array.from(document.querySelectorAll(sel));"+
            // Fall back to visible feed/chat container children if template classes change.
            "if(!nodes.length){"+
            "var roots=Array.from(document.querySelectorAll('main,[role=main],#chatMessages,#messages,.messages,.chat-messages,.message-list,.conversation-messages,.chat-body,.feed,#feed,.feed-container')).filter(function(x){return x.getClientRects().length});"+
            "roots.forEach(function(root){if(nodes.length)return;"+
            "var children=Array.from(root.children).filter(function(x){return x.getClientRects().length});"+
            "if(children.length>=2&&children.length<=100)nodes=children;});"+
            "}"+
            "var seen=new Set(),out=[];"+
            "nodes.forEach(function(n){if(out.length>=25)return;"+
            "if(!n.getClientRects().length||getComputedStyle(n).visibility==='hidden')return;"+
            "if(n.closest('nav,header,footer,aside,[role=navigation]'))return;"+
            "if(n.matches('form,[role=form],input,textarea,[contenteditable=true]')||n.querySelector('input[type=password]'))return;"+
            "var t=(n.textContent||'').replace(/\\s+/g,' ').trim().slice(0,600);"+
            "if(t.length<8||seen.has(t)||/^(home|chats|login|sign in|log out|retry connection)$/i.test(t))return;"+
            "seen.add(t);out.push(t);});"+
            "return JSON.stringify(out);})()";
        try{
            w.evaluateJavascript(script,result->{
                if(a.isFinishing()||a.isDestroyed()||!hasConnection(a)||!owner.equals(cacheOwner(a)))return;
                try{
                    String decoded=new org.json.JSONTokener(result).nextValue().toString();
                    org.json.JSONArray items=new org.json.JSONArray(decoded);
                    if(items.length()==0)return; // Never replace a good snapshot with an empty screen.
                    org.json.JSONArray clean=new org.json.JSONArray();
                    for(int i=0;i<Math.min(items.length(),25);i++){
                        String text=items.optString(i,"").trim();
                        if(text.length()>600)text=text.substring(0,600);
                        if(!text.isEmpty())clean.put(text);
                    }
                    if(clean.length()>0)
                        cachePrefs(a).edit().putString(owner+"_"+type,clean.toString()).apply();
                }catch(Exception ex){android.util.Log.w("72VirginOffline","Snapshot skipped",ex);}
            });
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Snapshot capture skipped",ex);}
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
        login.setEnabled(false);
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
        if(Boolean.TRUE.equals(CHECKING_READY.get(w)))return;
        CHECKING_READY.put(w,Boolean.TRUE);
        try{
            w.evaluateJavascript("(function(){if(document.readyState==='loading'||!document.body)return 'wait';"+
                "var text=(document.body.innerText||'').trim();"+
                "if(!text||/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED|net::ERR_/i.test(text)||/just a moment|cloudflare|attention required|connection timed out|error 5[0-9][0-9]/i.test(document.title)||document.querySelector('#challenge-form,.cf-error-code,#main-frame-error'))return 'wait';"+
                "return text.length>20||document.querySelector('input,textarea,button')?'ready':'wait';})()",result->{
                    CHECKING_READY.remove(w);
                    if(a.isFinishing()||a.isDestroyed())return;
                    if("\"ready\"".equals(result)){
                        STARTUP_FAILED.remove(a);
                        if(!hasConnection(a))OFFLINE_PAGE_READY.put(a,Boolean.TRUE);
                        hideOfflineFallback(a);
                    }else if(!hasConnection(a) ||
                            android.os.SystemClock.elapsedRealtime()-resumedAt>=15000){
                        // A new install can take longer to load the first page.
                        // Do not flash an offline/error panel while connected.
                        showStartupFailure(a);
                    }
                });
        }catch(Exception e){CHECKING_READY.remove(w);showStartupFailure(a);}
    }
    private static void showStartupFailure(Activity a){
        if(a.isFinishing()||a.isDestroyed())return;
        // The original WebView can be entirely white when service-worker data
        // was never cached. A visible offline fallback is safer than blank UI.
        STARTUP_FAILED.put(a,Boolean.TRUE);
        showOfflineFallback(a,null);
    }
    // Native offline home/login must appear without waiting for remote HTML or JS.
    public static void showOfflineAtLaunch(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed()||
            !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||hasConnection(a)||
            Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a)))return;
        if(!hasSavedLogin(a)){
            // Logged-out devices should get the bundled login immediately.
            showOfflineFallback(a,null);
            return;
        }
        if(OFFLINE_VIEWS.containsKey(a)||Boolean.TRUE.equals(OFFLINE_LANDING_PENDING.get(a)))return;
        // A saved session may have its original chat served from WebView's disk
        // cache. Avoid briefly showing the reconnect page over that chat.
        OFFLINE_LANDING_PENDING.put(a,Boolean.TRUE);
        MAIN.postDelayed(()->{
            OFFLINE_LANDING_PENDING.remove(a);
            if(a.isFinishing()||a.isDestroyed()||hasConnection(a)||
               Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a)))return;
            WebView w=findWebView(a.getWindow().getDecorView());
            if(w!=null){
                checkStartupPage(a);
                // The async readiness callback will show fallback if needed.
            }else showOfflineFallback(a,null);
        },650);
    }
    private static void hideOfflineFallback(Activity a){
        android.view.View v=OFFLINE_VIEWS.remove(a);
        if(v!=null&&v.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)v.getParent()).removeView(v);
    }
    private static void updateOfflineFallback(Activity a,WebView w){
        boolean leavingSavedScreen=hasConnection(a)&&SAVED_SCREENS.containsKey(a);
        if(leavingSavedScreen){
            LAUNCH_SEEN.remove(a);
            showLaunchCover(a);
            removeArchiveView(a);
            OFFLINE_CHAT_NAVIGATED.put(a,Boolean.TRUE);
        }
        if(!hasConnection(a)){
            if(showMainArchive(a))return;
            // The original offline chat has already been validated: never
            // cover it again just because the periodic refresh runs.
            if(!Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a)))showOfflineAtLaunch(a);
            // Cold-start WebView is a fresh instance and does not remember the
            // previous Chat DOM. Restore the actual chat origin from disk cache
            // once per activity (not once per poll). A service worker can then
            // restore its HTML/IndexedDB data without a live connection.
            if(w!=null && hasSavedLogin(a) && !Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.get(a))){
                OFFLINE_CHAT_NAVIGATED.put(a,Boolean.TRUE);
                String current=w.getUrl();
                w.getSettings().setDomStorageEnabled(true);
                w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK);
                if(current==null || !(current.startsWith("https://72virgin.com/") || current.equals("https://72virgin.com") || current.startsWith("https://www.72virgin.com/"))){
                    w.loadUrl("https://72virgin.com/");
                }
            }
            // Wait for a cached document, never expose a permanent white screen.
            if(w!=null && android.os.SystemClock.elapsedRealtime()-resumedAt>3000)
                checkStartupPage(a);
            return;
        }
        OFFLINE_PAGE_READY.remove(a);
        if(w!=null && Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.remove(a))){
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            // Restore the main 72Virgin entry point for every session.
            // The website decides whether to show Chat or Login using cookies.
            // Preserve the separate cached chat origin for offline use only.
            w.loadUrl("https://72virgin.com/");
        }
        if(OFFLINE_VIEWS.containsKey(a) || Boolean.TRUE.equals(STARTUP_FAILED.get(a))){
            if(w!=null)checkStartupPage(a);
            return;
        }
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
                    updateOfflineFallback(a,w);
                    if(w!=null){
                        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
                        w.getSettings().setDomStorageEnabled(true);
                        String url=w.getUrl();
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
                            android.webkit.CookieManager.getInstance().flush();
                        }
                        captureVisibleContent(a,w);
                    }
                }
            } catch(Exception ex){
                android.util.Log.w("72VirginVoice","Voice style injection skipped",ex);
            }
            if(active.get()==a)MAIN.postDelayed(this,1600);
        }
    };
    private static final String STARTUP_READY="(function(){\n  if(document.readyState!=='complete'||!document.body||\n     (document.fonts&&document.fonts.status==='loading'))return false;\n  var h=document.querySelector('h1');\n  var signature=(document.title||'')+' '+(h?h.innerText||'':'');\n  if(/cloudflare|just a moment|attention required|web page not available|connection timed out|error (?:5\\d\\d|1020)|ERR_/i.test(signature)||\n    document.querySelector('#challenge-form,.cf-error-code,#main-frame-error'))return false;\n  var control=Array.from(document.querySelectorAll('input:not([type=hidden]),textarea,button,[contenteditable=true],nav a,[role=navigation] a')).some(function(x){\n    return x.getClientRects().length&&getComputedStyle(x).visibility!=='hidden';\n  });\n  return control&&(document.body.innerText||'').trim().length>20;\n})()";
    private static final java.util.WeakHashMap<Activity,android.view.View> LAUNCH_COVERS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<Activity,Boolean> LAUNCH_SEEN=new java.util.WeakHashMap<>();
    private static void removeLaunchCover(Activity a){
        android.view.View cover=LAUNCH_COVERS.remove(a);
        if(cover!=null && cover.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)cover.getParent()).removeView(cover);
    }
    private static void showLaunchCover(Activity a){
        if(!"com.virgin72.app.MainActivity".equals(a.getClass().getName()) ||
            !hasConnection(a) || LAUNCH_COVERS.containsKey(a) || Boolean.TRUE.equals(LAUNCH_SEEN.get(a)))return;
        android.view.View decor=a.getWindow().getDecorView();
        if(!(decor instanceof android.widget.FrameLayout))return;
        android.widget.FrameLayout cover=new android.widget.FrameLayout(a);
        cover.setBackgroundColor(android.graphics.Color.WHITE);
        cover.setClickable(true);
        android.widget.ImageView logo=new android.widget.ImageView(a);
        logo.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
        logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        android.widget.LinearLayout welcome=new android.widget.LinearLayout(a);
        welcome.setOrientation(android.widget.LinearLayout.VERTICAL);
        welcome.setGravity(android.view.Gravity.CENTER);
        welcome.addView(logo,new android.widget.LinearLayout.LayoutParams(dp(a,108),dp(a,108)));
        if(hasSavedLogin(a)){
            android.widget.TextView title=offlineText(a,"Welcome back to 72Virgin",20);
            title.setGravity(android.view.Gravity.CENTER);
            title.setPadding(0,dp(a,12),0,0);
            welcome.addView(title);
        }
        cover.addView(welcome,new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER));
        ((android.widget.FrameLayout)decor).addView(cover,new android.widget.FrameLayout.LayoutParams(-1,-1));
        LAUNCH_COVERS.put(a,cover);
        final long started=android.os.SystemClock.elapsedRealtime();
        MAIN.post(new Runnable(){
            public void run(){
                if(LAUNCH_COVERS.get(a)!=cover)return;
                if(a.isFinishing()||a.isDestroyed()){removeLaunchCover(a);return;}
                if(!hasConnection(a)){
                    if(!showMainArchive(a))showOfflineFallback(a,null);
                    removeLaunchCover(a);return;
                }
                if(android.os.SystemClock.elapsedRealtime()-started>=15000){
                    showStartupFailure(a);
                    LAUNCH_SEEN.put(a,Boolean.TRUE);
                    removeLaunchCover(a);return;
                }
                WebView w=findWebView(a.getWindow().getDecorView());
                if(w==null){MAIN.postDelayed(this,150);return;}
                try{
                    if(w.getWidth()==0||w.getHeight()==0||android.os.SystemClock.elapsedRealtime()-started<450){
                        MAIN.postDelayed(this,150);return;
                    }
                    w.evaluateJavascript(STARTUP_READY,result->{
                        if(LAUNCH_COVERS.get(a)!=cover)return;
                        if("true".equals(result)){
                            if(android.os.Build.VERSION.SDK_INT<23){
                                LAUNCH_SEEN.put(a,Boolean.TRUE);
                                hideOfflineFallback(a);removeLaunchCover(a);return;
                            }
                            w.postVisualStateCallback(1,new WebView.VisualStateCallback(){
                                public void onComplete(long id){
                                    if(LAUNCH_COVERS.get(a)==cover){
                                        LAUNCH_SEEN.put(a,Boolean.TRUE);
                                        STARTUP_FAILED.remove(a);hideOfflineFallback(a);removeLaunchCover(a);
                                    }
                                }
                            });
                            MAIN.postDelayed(this,250);
                        }else MAIN.postDelayed(this,150);
                    });
                }catch(Exception e){MAIN.postDelayed(this,150);}
            }
        });
        MAIN.postDelayed(()->{
            if(LAUNCH_COVERS.get(a)!=cover)return;
            if(!a.isFinishing()&&!a.isDestroyed()){
                if(hasConnection(a)){showStartupFailure(a);LAUNCH_SEEN.put(a,Boolean.TRUE);}
                else if(!showMainArchive(a))showOfflineFallback(a,null);
            }
            removeLaunchCover(a);
        },15300);
    }
    private VoicePlayerStyler(){}
    public static void resume(Activity a){
        if(a instanceof NotificationSettingsActivity)return;
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        ensureSpeech(a);
        active=new WeakReference<>(a);
        resumedAt=android.os.SystemClock.elapsedRealtime();
        showLaunchCover(a);
        if(!showMainArchive(a))showOfflineAtLaunch(a);
        MAIN.removeCallbacks(REFRESH);
        MAIN.postDelayed(REFRESH,hasConnection(a)?450:0);
    }
    public static void pause(Activity a){
        android.webkit.CookieManager.getInstance().flush();
        if(active.get()==a){
            STARTUP_FAILED.remove(a);
            removeLaunchCover(a);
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
