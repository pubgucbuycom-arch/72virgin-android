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
    private static void saveMainArchive(Activity a,WebView w){
        String owner=cacheOwner(a),url=w.getUrl();
        if(owner==null||url==null||!hasConnection(a)||ARCHIVE_BUSY.containsKey(w))return;
        android.net.Uri landing=android.net.Uri.parse(url);
        String homePath=landing.getPath(), host=landing.getHost();
        if(!"https".equalsIgnoreCase(landing.getScheme())||
            !("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host))||
            homePath==null||!homePath.matches("/(?:home/?|feed/?)?")||landing.getQuery()!=null)return;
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
                            tmp.renameTo(archiveFile(a,owner));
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
    private static final String CHAT_CAPTURE="(function(){\n  if (!document.body || document.readyState === 'loading' ||\n      !/^https:\\/\\/(?:www\\.)?72virgin\\.com$/.test(location.origin) ||\n      document.querySelector('input[type=password]') ||\n      /just a moment|cloudflare|attention required|web page not available/i.test(document.title)) return null;\n  const visible = n => !!(n && n.getClientRects().length && getComputedStyle(n).visibility !== 'hidden' && !n.closest('[hidden],[aria-hidden=true]'));\n  const clean = (s, max) => String(s || '').replace(/\\s+/g, ' ').trim().slice(0,max);\n  const id = x => /^[A-Za-z0-9_-]{1,100}$/.test(x || '') ? x : '';\n  const first = (scope,sel) => Array.from(scope.querySelectorAll(sel)).find(visible);\n  const stack = first(document,'#messagesContainer,#chatMessages,#chat-messages,#messageList,#message-list,#messagesList,#chatBox .messages,#messages,.chat-messages,.message-list,.conversation-messages,[data-testid=message-list],[data-message-list]');\n  if (!stack) return null;\n  const pane = stack.closest('[data-conversation-id],[data-thread-id],[data-chat-id],#chatWindow,#chatPanel,#chatBox,#chatScreen,.conversation-pane,.chat-window,.chat-panel,.chat-area,.chat-main,.chat-content,main') || stack.parentElement;\n  if (!pane) return null;\n  const header = first(pane,'[data-conversation-title],#chatWindowHeader,#chatHeader,#chat-header,.chat-header,.conversation-header,.message-header,[data-testid=conversation-header]') ||\n                 first(document,'#chatWindowHeader,#chatHeader,#chat-header,#conversationHeader,.conversation-header,.chat-header');\n  const ids=['conversationId','conversation_id','threadId','thread_id','chatId','chat_id','groupId','group_id','recipientId','recipient_id','userId','user_id','chat_user','chat','user','id','uid','to'];\n  function route(url){\n    const u = new URL(url,location.origin);\n    if (u.origin !== location.origin) return '';\n    const p=u.pathname.match(/^\\/(messages?|chats?|inbox|conversations?|threads?|groups?|c)(?:\\.php)?(?:\\/(?:user|group))?\\/([A-Za-z0-9_-]{1,100})\\/?$/i);\n    if (p) return (/^groups?$/i.test(p[1]) || /\\/group\\//i.test(u.pathname) ? 'group:' : 'thread:')+p[2];\n    if (!/^\\/(?:(?:messages?|chats?|inbox|conversations?|threads?|groups?)(?:\\.php)?\\/?)?$/i.test(u.pathname)) return '';\n    for(const k of ids){\n      const v=id(u.searchParams.get(k));\n      if(v) return (/group/i.test(k) || /^\\/groups?/i.test(u.pathname) ? 'group:' : 'thread:')+v;\n    }\n    return '';\n  }\n  const attrs = ['data-conversation-id','data-thread-id','data-chat-id','data-group-id','data-recipient-id','data-user-id','data-userid','data-peer-id','data-id'];\n  function domKey(n,keys){\n    for(const k of keys){const v=n && id(n.getAttribute(k));if(v) return (k.includes('group')?'group:':'thread:')+v;}\n    return '';\n  }\n  const active = first(document,'[data-conversation-id][aria-selected=true],[data-chat-id].active,[data-conversation-id].active,[data-thread-id].active,.chat-item.active,.conversation-item.active,.chat-list-item.active,.user-list-item.active,[data-recipient-id][aria-current=true]');\n  const composeId=pane.querySelector('input[name=recipient_id],input[name=conversation_id],input[name=chat_id],input[name=group_id],input[name=to_id],input[name=receiver_id],#currentChatUserId,#chat-user-id');\n  const explicit=attrs.slice(0,-1);\n  const key=domKey(stack,explicit) || domKey(pane,explicit) || domKey(header,attrs) ||\n      (composeId && id(composeId.value) ? (/group/.test(composeId.name)?'group:':'thread:')+composeId.value : '') ||\n      route(location.href) || domKey(active,attrs) || (active && active.href && route(active.href));\n  if(!key) return null;\n  const exactName=first(pane,'#chatHeaderName .chat-name-text');\n  const heading=exactName || header && (first(header,'[data-conversation-title],.chat-name-text,#chatHeaderName,.chat-name,.chat-user-name,.conversation-name,.username,.chat-header-name,.chat-username,h1,h2,h3,h4,strong,a') || header);\n  const activeName=active && first(active,'.chat-name,.conversation-name,.username,.name,strong,[data-conversation-title]');\n  const label=clean((heading && (heading.getAttribute('data-conversation-title') || heading.innerText)) ||\n                    (activeName && activeName.innerText),90);\n  if (!label || /^(72virgin|chat|chats|messages|new chat|offline|inbox)$/i.test(label)) return null;\n  const empty=first(stack,'.empty-chat-state');\n  if(empty && /you cleared this chat/i.test(empty.innerText || '')) return JSON.stringify({k:key,l:label,m:[],clear:true});\n  const selector='[data-message-id],[data-msg-id],.message,.chat-message,.message-bubble,.chat-bubble,.msg-bubble,.msg,.message-row,.message-item,.message-wrapper,.bubble,[data-testid=message]';\n  const candidates = Array.from(stack.querySelectorAll(selector)).filter(n=>visible(n) &&\n    !n.closest('header,footer,nav,aside,form,button,input,[contenteditable=true],[role=navigation]') &&\n    !n.querySelector('input,textarea,[contenteditable=true]'));\n  const selected = new Set(candidates);\n  const nodes=candidates.filter(n=>{for(let p=n.parentElement;p&&p!==stack;p=p.parentElement){if(selected.has(p))return false;}return true;});\n  const rows=[];\n  nodes.slice(-80).forEach(n=>{\n    const bubble=first(n,'[data-message-text],.message-text,.msg-text,.message-content,.bubble-text,.message-body,.message-bubble,.msg-bubble,.bubble');\n    const media=n.classList && n.classList.contains('voice-message') ? 'Voice message' :\n        (n.querySelector('video') ? 'Video' : (n.querySelector('img') && !bubble ? 'Image' : ''));\n    if(n.classList&&(n.classList.contains('deleted-message')||n.classList.contains('message-deleted'))) return;\n    const base=String((bubble || (media ? null : n))?.innerText || '').trim();\n    const sender=first(n,'.msg-sender');\n    const text=clean((sender?(sender.innerText + ': '):'')+(base||media),1200);\n    if(!text) return;\n    const k=id(n.getAttribute('data-message-id')) || id(n.getAttribute('data-msg-id')) || id(n.id);\n    const own=n.matches('.outgoing,.sent,.own,.mine,.message-out,[data-direction=outgoing]') ||\n      !!n.querySelector('.outgoing,.sent,.own,.mine,.message-out,[data-direction=outgoing]');\n    rows.push({i:k,t:text,o:own});\n  });\n  return rows.length ? JSON.stringify({k:key,l:label,m:rows}) : null;\n})()";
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
    private static final class OfflineScreen {
        final String owner;
        final android.widget.LinearLayout panel;
        final android.widget.FrameLayout body;
        final WebView archive;
        OfflineScreen(Activity a,String owner,java.io.File file){
            this.owner=owner;
            panel=new android.widget.LinearLayout(a);
            panel.setTag("offline-local-view");
            panel.setOrientation(android.widget.LinearLayout.VERTICAL);
            panel.setClickable(true);
            panel.setBackgroundColor(0xfff5f8fa);
            android.widget.LinearLayout brand=new android.widget.LinearLayout(a);
            brand.setGravity(android.view.Gravity.CENTER_VERTICAL);
            brand.setPadding(dp(a,16),0,dp(a,16),0);
            brand.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xffc2185b,0xffad1457}));
            android.widget.ImageView mark=new android.widget.ImageView(a);
            mark.setImageDrawable(a.getApplicationInfo().loadIcon(a.getPackageManager()));
            brand.addView(mark,new android.widget.LinearLayout.LayoutParams(dp(a,34),dp(a,34)));
            android.widget.TextView appName=offlineText(a,"72Virgin",19);
            appName.setTextColor(android.graphics.Color.WHITE);
            appName.setPadding(dp(a,10),0,0,0);
            brand.addView(appName,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            android.widget.TextView status=offlineText(a,"Offline",13);
            status.setTextColor(android.graphics.Color.WHITE);
            brand.addView(status,new android.widget.LinearLayout.LayoutParams(-2,-2));
            panel.addView(brand,new android.widget.LinearLayout.LayoutParams(-1,dp(a,60)));
            android.widget.LinearLayout tabs=new android.widget.LinearLayout(a);
            android.widget.Button chats=offlineButton(a,"Chats",android.R.drawable.ic_dialog_email);
            android.widget.Button home=offlineButton(a,"Home",android.R.drawable.ic_menu_view);
            tabs.setGravity(android.view.Gravity.CENTER_VERTICAL);
            tabs.addView(chats,new android.widget.LinearLayout.LayoutParams(0,dp(a,54),1));
            tabs.addView(home,new android.widget.LinearLayout.LayoutParams(0,dp(a,54),1));
            tabs.setBackgroundColor(android.graphics.Color.WHITE);
            body=new android.widget.FrameLayout(a);
            panel.addView(body,new android.widget.LinearLayout.LayoutParams(-1,0,1));
            panel.addView(tabs,new android.widget.LinearLayout.LayoutParams(-1,-2));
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
            home.setEnabled(archive!=null);
            home.setOnClickListener(v->{if(valid(a))showHome();});
            chats.setOnClickListener(v->{if(valid(a))showChats(a);});
        }
        boolean valid(Activity a){return owner.equals(cacheOwner(a))&&!hasConnection(a);}
        void showHome(){
            if(archive==null)return;
            body.removeAllViews();
            body.addView(archive,new android.widget.FrameLayout.LayoutParams(-1,-1));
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
            android.widget.LinearLayout list=scroll(a);
            list.addView(offlineText(a,"Saved chats",23));
            org.json.JSONArray rows=readChats(a,owner);
            if(rows.length()==0){
                list.addView(offlineText(a,"Open a conversation online once to save its loaded text here.",15));
            }
            for(int i=0;i<rows.length();i++){
                org.json.JSONObject row=rows.optJSONObject(i);
                if(row==null||row.optJSONArray("m")==null)continue;
                org.json.JSONArray messages=row.optJSONArray("m");
                org.json.JSONObject last=messages.optJSONObject(messages.length()-1);
                String preview=last==null?"":last.optString("t","");
                if(preview.length()>72)preview=preview.substring(0,72)+"…";
                android.widget.Button b=offlineButton(a,row.optString("l")+(preview.isEmpty()?"":"\n"+preview),
                    android.R.drawable.ic_dialog_email);
                b.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
                b.setMaxLines(2);
                b.setOnClickListener(v->{if(valid(a))showConversation(a,row);});
                list.addView(b,new android.widget.LinearLayout.LayoutParams(-1,-2));
            }
        }
        void showConversation(Activity a,org.json.JSONObject row){
            android.widget.LinearLayout list=scroll(a);
            android.widget.Button back=offlineButton(a,"Back to chats",android.R.drawable.ic_media_previous);
            back.setOnClickListener(v->{if(valid(a))showChats(a);});
            list.addView(back,new android.widget.LinearLayout.LayoutParams(-1,-2));
            list.addView(offlineText(a,row.optString("l"),22));
            list.addView(offlineText(a,"Saved messages · Reconnect to send or load more",13));
            org.json.JSONArray msgs=row.optJSONArray("m");
            if(msgs==null)return;
            for(int i=0;i<msgs.length();i++){
                org.json.JSONObject msg=msgs.optJSONObject(i);
                if(msg==null)continue;
                boolean own=msg.optBoolean("o");
                android.widget.TextView bubble=offlineText(a,msg.optString("t"),16);
                bubble.setTextIsSelectable(true);
                bubble.setPadding(dp(a,12),dp(a,8),dp(a,12),dp(a,8));
                android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
                bg.setCornerRadius(dp(a,14));
                bg.setColor(own?0xffd1f2eb:0xffffffff);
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
        OfflineScreen screen=new OfflineScreen(a,owner,savedHome?file:null);
        if(savedChats)screen.showChats(a);else screen.showHome();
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
