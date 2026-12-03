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
    // Original rendered HTML is stored in no-backup private files. Do not
    // treat Chromium's HTTP cache as persistent state after process death.
    private static final java.util.WeakHashMap<Activity,Boolean> OFFLINE_SNAPSHOT_SHOWN=new java.util.WeakHashMap<>();
    private static long lastHtmlSnapshot;
    private static long lastWebArchiveSave;
    private static final java.util.WeakHashMap<Activity,Boolean> ARCHIVE_SAVE_IN_PROGRESS=new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<WebView,Boolean> CHECKING_READY=new java.util.WeakHashMap<>();
    private static final java.util.HashMap<String,Long> LAST_CACHE_CAPTURE=new java.util.HashMap<>();
    private static boolean hasConnection(Activity a) {
        try {
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo info=cm==null?null:cm.getActiveNetworkInfo();
            if(android.os.Build.VERSION.SDK_INT>=23){
                android.net.Network active=cm==null?null:cm.getActiveNetwork();
                android.net.NetworkCapabilities caps=active==null?null:cm.getNetworkCapabilities(active);
                // VALIDATED can be delayed or temporarily absent during a
                // cold start, even though Wi-Fi/mobile internet is available.
                // Do not mistake that state for airplane mode and navigate
                // the online WebView into an offline cache/error document.
                return caps!=null&&caps.hasCapability(
                    android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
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
                if(item.startsWith("72virgin_user_id=") && item.length()>18)uid=true;
                if(item.startsWith("72virgin_remember=") && item.length()>19)remember=true;
                if(item.startsWith("p72_login_v2=") && item.length()>14)remember=true;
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
    private static java.io.File snapshotFile(Activity a){
        String owner=cacheOwner(a);
        if(owner==null)return null;
        return new java.io.File(a.getNoBackupFilesDir(),"offline_page_"+owner+".html");
    }
    private static boolean hasOfflineSnapshot(Activity a){
        java.io.File f=snapshotFile(a);
        return f!=null&&f.isFile()&&f.length()>256&&f.length()<4000000;
    }
    // WebArchive preserves the rendered original page with its CSS/images
    // without replacing the real website with a synthetic Chat list.
    private static java.io.File archiveFile(Activity a){
        String owner=cacheOwner(a);
        if(owner==null)return null;
        java.io.File file=new java.io.File(a.getNoBackupFilesDir(),"offline_original_"+owner+".mht");
        recoverInterruptedArchive(file);
        return file;
    }
    private static boolean hasOfflineArchive(Activity a){
        java.io.File f=archiveFile(a);
        return f!=null&&f.isFile()&&f.length()>1024&&f.length()<25000000;
    }
    // Keep an offline archive for each *opened* conversation. These files
    // survive activity recreation and process death, unlike the WebView DOM.
    private static String clickedFriend;
    private static long clickedFriendAt;
    private static String safeFriendKey(String value){
        if(value==null)return null;
        String name=value.replaceAll("\\s+"," ").trim();
        if(name.length()<1||name.length()>80)return null;
        try{
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256")
                 .digest(name.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex=new StringBuilder();
            for(byte b:digest)hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            return hex.toString().substring(0,32);
        }catch(Exception ex){return null;}
    }
    private static java.io.File conversationArchive(Activity a,String friend){
        String owner=cacheOwner(a),key=safeFriendKey(friend);
        if(owner==null||key==null)return null;
        java.io.File file=new java.io.File(a.getNoBackupFilesDir(),
            "offline_thread_"+owner+"_"+key+".mht");
        recoverInterruptedArchive(file);
        return file;
    }
    private static java.util.ArrayList<String> savedFriends(Activity a){
        java.util.ArrayList<String> friends=new java.util.ArrayList<>();
        String owner=cacheOwner(a);
        if(owner==null)return friends;
        try{
            org.json.JSONArray json=new org.json.JSONArray(cachePrefs(a).getString(owner+"_offline_friends","[]"));
            for(int i=0;i<Math.min(json.length(),80);i++){
                String name=json.optString(i,"");
                java.io.File archive=conversationArchive(a,name);
                if(archive!=null&&archive.isFile()&&archive.length()>1024)friends.add(name);
            }
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Friend archive index unavailable",ex);}
        return friends;
    }
    private static void indexSavedFriend(Activity a,String name){
        String owner=cacheOwner(a);
        if(owner==null||safeFriendKey(name)==null)return;
        java.util.ArrayList<String> names=savedFriends(a);
        names.remove(name);
        names.add(0,name);
        org.json.JSONArray arr=new org.json.JSONArray();
        for(int i=0;i<Math.min(names.size(),80);i++)arr.put(names.get(i));
        cachePrefs(a).edit().putString(owner+"_offline_friends",arr.toString()).apply();
    }
    // This interface never supplies online data. It can open only an existing
    // private archive belonging to the account saved in local cookies.
    private static final class OfflineArchiveBridge {
        @android.webkit.JavascriptInterface public void noteFriend(String name){
            MAIN.post(()->{
                Activity a=active.get();
                WebView w=a==null?null:findWebView(a.getWindow().getDecorView());
                if(a==null||!hasConnection(a)||!isTrustedPage(w)||!hasSavedLogin(a)||
                    safeFriendKey(name)==null)return;
                clickedFriend=name.replaceAll("\\s+"," ").trim();
                clickedFriendAt=android.os.SystemClock.elapsedRealtime();
            });
        }
        @android.webkit.JavascriptInterface public void openFriend(String name){
            MAIN.post(()->{
                Activity a=active.get();
                if(a==null||hasConnection(a)||!hasSavedLogin(a)||
                    !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))return;
                java.io.File f=conversationArchive(a,name);
                WebView w=findWebView(a.getWindow().getDecorView());
                if(f==null||!f.isFile()||f.length()<1024||w==null)return;
                w.getSettings().setJavaScriptEnabled(false);
                w.loadUrl(android.net.Uri.fromFile(f).toString());
                MAIN.postDelayed(()->installOfflineClickHandling(a,w),1100);
            });
        }
        @android.webkit.JavascriptInterface public void goBack(){
            MAIN.post(()->{
                Activity a=active.get();
                if(a==null||hasConnection(a)||!hasSavedLogin(a)||
                    !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))return;
                WebView w=findWebView(a.getWindow().getDecorView());
                java.io.File f=archiveFile(a);
                if(w==null||f==null||!f.isFile())return;
                w.getSettings().setJavaScriptEnabled(false);
                w.loadUrl(android.net.Uri.fromFile(f).toString());
                MAIN.postDelayed(()->installOfflineClickHandling(a,w),1100);
            });
        }
    }
    private static final OfflineArchiveBridge OFFLINE_BRIDGE=new OfflineArchiveBridge();
    private static void installFriendCapture(WebView w){
        try{
            w.addJavascriptInterface(OFFLINE_BRIDGE,"VirginOfflineArchive");
            w.evaluateJavascript("(function(){"+
              "if(window.__v72FriendTapInstalled)return;window.__v72FriendTapInstalled=true;"+
              // Track the actual Chat/Inbox tab selection. A Home screenshot
              // must never masquerade as the offline Inbox after a restart.
              "document.addEventListener('click',function(ev){"+
              "var tab=ev.target.closest('a,button,[role=tab],[role=button]');"+
              "if(!tab)return;var label=(tab.innerText||tab.getAttribute('aria-label')||'').trim();"+
              "if(/^(chats?|inbox|messages)$/i.test(label)){"+
              "try{sessionStorage.setItem('__v72InboxTapped','1')}catch(e){}"+
              "}},true);"+
              "document.addEventListener('click',function(ev){"+
              "var n=ev.target.closest('[data-user-id],[data-friend-id],.friend-item,.chat-item,.chat-list-item,.contact-item,.conversation-item,.user-row,.user-card,[role=listitem]');"+
              "if(!n){n=ev.target;for(var i=0;i<4&&n&&n.parentElement;i++,n=n.parentElement){"+
              "if(n.querySelector('img')&&n.querySelector('strong,b,h3,h4,.name,.username'))break;}}"+
              "if(!n)return;"+
              "var label=n.querySelector('.chat-info > .name,strong,b,h3,h4,.name,.username,.user-name,.friend-name');"+
              // Actual 72Virgin .chat-item .name also contains Group and
              // members. Archive keys must be just the visible chat name.
              "var primary=label?Array.from(label.childNodes).filter(function(x){return x.nodeType===3}).map(function(x){return x.textContent}).join(' ').trim():'';"+
              "if(!primary&&label){var clean=label.cloneNode(true);clean.querySelectorAll('.group-badge,.time,.verified-badge').forEach(function(x){x.remove()});primary=clean.innerText||clean.textContent||''}"+
              "var text=(primary||(n.innerText||'').split('\\n')[0]||'').replace(/\\s+/g,' ').trim().slice(0,80);"+
              "if(text.length>=1&&text.length<=80){"+
              "try{sessionStorage.setItem('__v72Friend',text);sessionStorage.setItem('__v72FriendAt',String(Date.now()))}catch(e){}"+
              "if(window.VirginOfflineArchive)window.VirginOfflineArchive.noteFriend(text);}"+
              "},true);})()",null);
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Friend click capture unavailable",ex);}
    }
    private static void captureOpenedConversation(Activity a,WebView w){
        if(w==null||!hasConnection(a)||!hasSavedLogin(a))return;
        // sessionStorage survives same-origin navigation before the Java
        // bridge is visible and preserves the last friend tapped in a SPA.
        try{
            w.evaluateJavascript("(function(){try{return JSON.stringify({name:sessionStorage.getItem('__v72Friend')||'',at:Number(sessionStorage.getItem('__v72FriendAt')||0)});}catch(e){return '{}';}})()",value->{
                try{
                    String decoded=new org.json.JSONTokener(value).nextValue().toString();
                    org.json.JSONObject tap=new org.json.JSONObject(decoded);
                    String name=tap.optString("name","");
                    long time=tap.optLong("at",0);
                    if(safeFriendKey(name)==null||time<=0||Math.abs(System.currentTimeMillis()-time)>60000)return;
                    clickedFriend=name;
                    clickedFriendAt=android.os.SystemClock.elapsedRealtime();
                    captureOpenedConversationNow(a,w,name);
                }catch(Exception ex){android.util.Log.w("72VirginOffline","Friend selection unavailable",ex);}
            });
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Friend history unavailable",ex);}
    }
    private static void captureOpenedConversationNow(Activity a,WebView w,String name){
        final String owner=cacheOwner(a);
        final java.io.File dest=conversationArchive(a,name);
        if(dest==null||owner==null)return;
        // Once an original-icon conversation archive is saved, avoid
        // replacing it with the plain foreground archive on each reopen.
        if(dest.isFile()&&dest.length()>1024&&
           cachePrefs(a).getBoolean(owner+"_thread_icons_stable_v3_"+safeFriendKey(name),false))return;
        // Refresh saved conversations as the user reads new messages online.
        if(PushApplication.isAppVisible()&&dest.exists()&&
           System.currentTimeMillis()-dest.lastModified()<45000)return;
        // Save only after an actual composer/conversation is visible, not
        // while the friend list is still on screen.
        try{
            w.evaluateJavascript("(function(){"+
                "if(document.readyState==='loading')return false;"+
                "return Array.from(document.querySelectorAll('textarea,[contenteditable=true],input[placeholder*=message],input[placeholder*=Message],.message-composer,.chat-input')).some(function(n){return !!n.getClientRects().length});"+
                "})()",result->{
                    if(!"true".equals(result)||!owner.equals(cacheOwner(a)))return;
                    clickedFriend=null;
                    try{
                        java.io.File tmp=new java.io.File(dest.getParentFile(),dest.getName()+".tmp.mht");
                        // Foreground save is visually inert. On stop, use
                        // Build #219's original rendered-icon capture.
                        boolean offscreen=!PushApplication.isAppVisible();
                        Runnable save=()->{
                            if(offscreen&&!Boolean.TRUE.equals(ICON_CAPTURE_SUCCESS.get(w))){
                                restoreLiveOriginalIcons(w);
                                tmp.delete();
                                return;
                            }
                            w.saveWebArchive(tmp.getAbsolutePath(),false,path->{
                            if(offscreen)restoreLiveOriginalIcons(w);
                            if(path==null||tmp.length()<1024||tmp.length()>25000000){
                                tmp.delete();return;
                            }
                            boolean saved=promoteSavedArchive(tmp,dest);
                            if(!saved)tmp.delete();
                            if(saved){
                                indexSavedFriend(a,name);
                                if(offscreen&&Boolean.TRUE.equals(ICON_CAPTURE_SUCCESS.get(w)))
                                    cachePrefs(a).edit()
                                    .putBoolean(owner+"_thread_icons_stable_v2_"+safeFriendKey(name),true).apply();
                                // Do not erase the selected friend yet: when
                                // the app stops, the offscreen pass can upgrade
                                // this exact conversation with original icons.
                                // A different friend tap replaces this key.
                            }
                            });
                        };
                        if(offscreen)prepareExactOfflineIcons(w,save);
                        else save.run();
                    }catch(Exception ex){android.util.Log.w("72VirginOffline","Conversation archive unavailable",ex);}
                });
        }catch(Exception ignored){}
    }
    private static void installOfflineClickHandling(Activity a,WebView w){
        installOfflineClickHandling(a,w,0);
    }
    private static void installOfflineClickHandling(Activity a,WebView w,int attempt){
        if(a.isFinishing()||a.isDestroyed()||hasConnection(a)||
           !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))return;
        try{
            // evaluateJavascript requires JS enabled. Enable it after the
            // archived navigation has settled; its original on-load handlers
            // have already been skipped while JS was disabled.
            if(attempt==0)w.getSettings().setJavaScriptEnabled(true);
            w.evaluateJavascript("(function(){return !!(document.readyState!=='loading'&&document.body&&(document.body.innerText||'').trim().length>25)})()",ready->{
                if(!"true".equals(ready)&&attempt<12){
                    MAIN.postDelayed(()->installOfflineClickHandling(a,w,attempt+1),550);
                    return;
                }
                if(!"true".equals(ready))return;
                attachOfflineClickHandler(a,w);
            });
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Offline archive readiness check failed",ex);}
    }
    private static void attachOfflineClickHandler(Activity a,WebView w){
        if(a.isFinishing()||a.isDestroyed()||hasConnection(a))return;
        try{
            org.json.JSONArray names=new org.json.JSONArray();
            for(String friend:savedFriends(a))names.put(friend);
            // Keep the archive's own JavaScript disabled during load, then
            // attach only our click handlers to its already-rendered DOM.
            w.getSettings().setJavaScriptEnabled(true);
            String js="(function(){"+
              "if(window.__v72OfflineNavInstalled)return;window.__v72OfflineNavInstalled=true;"+
              "var names="+names.toString()+";"+
              "document.addEventListener('click',function(e){"+
              "var row=e.target.closest('.chat-item,[data-id]')||e.target;"+
              "for(var i=0;i<6&&row;i++,row=row.parentElement){"+
              "var text=(row.innerText||'').replace(/\\s+/g,' ').trim();"+
              "var label=row.querySelector&&row.querySelector('.chat-info > .name,strong,b,h3,h4,.name,.username,.user-name,.friend-name');"+
              "var head='';if(label){var clone=label.cloneNode(true);clone.querySelectorAll('.group-badge,.time,.verified-badge').forEach(function(x){x.remove()});head=(clone.innerText||clone.textContent||'').replace(/\\s+/g,' ').trim()}"+
              "var found=names.find(function(n){return head===n});"+
              "if(!found)found=names.find(function(n){return n.length>1&&(text===n||text.indexOf(n+' ')==0)});"+
              "if(found){e.preventDefault();e.stopImmediatePropagation();"+
              "VirginOfflineArchive.openFriend(found);return;}}"+
              "},true);"+

              // Preserve 72Virgin's original icon elements and classes.
              // Never substitute guessed shapes for the site's icon font.
              "var isThread="+(w.getUrl()!=null&&w.getUrl().contains("offline_thread_")?"true":"false")+";"+
              "if(!isThread)return;"+
              "var back=document.createElement('button');back.textContent='‹ Chats';"+
              "back.style.cssText='position:fixed;top:8px;right:8px;z-index:2147483647;padding:8px 12px;border-radius:18px;background:#1555cf;color:white;border:0;font-size:14px';"+
              "back.onclick=function(e){e.preventDefault();VirginOfflineArchive.goBack()};"+
              "document.body.appendChild(back);"+
              "})()";
            w.evaluateJavascript(js,null);
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Offline navigation unavailable",ex);}
    }
    // Exact icon fonts from the loaded 72virgin.com stylesheets, never
    // lookalike icons. Store font bytes as inline @font-face declarations in
    // the page before saving its archive. Private account archive keeps them
    // after WebView HTTP cache eviction and device restarts.
    // Restore public original icon fonts from website-local persisted bytes
    // before slow CDN requests complete. No guessed/substitute icon font.
    private static void restoreRememberedIconFonts(WebView w){
        if(w==null||!isTrustedPage(w))return;
        try{
            w.evaluateJavascript("(function(){try{"+
                "if(!document.head||document.getElementById('__v72OriginalIconFonts'))return;"+
                "var css=localStorage.getItem('__v72OriginalIconCSSv1');"+
                "if(!css||css.length<100||css.length>2500000)return;"+
                "var el=document.createElement('style');el.id='__v72OriginalIconFonts';"+
                "el.textContent=css;document.head.appendChild(el);"+
                "}catch(e){}})()",null);
        }catch(Exception ignored){}
    }
    private static long lastOriginalIconCapture;
    private static void preserveOriginalIconFonts(Activity a,WebView w){
        if(w==null||!hasConnection(a)||!hasSavedLogin(a)||!isTrustedPage(w))return;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastOriginalIconCapture<20000)return;
        lastOriginalIconCapture=now;
        String script="(function(){"+
          "if(window.__v72FontsBusy||document.getElementById('__v72OriginalIconFonts')||document.readyState==='loading')return;"+
          "window.__v72FontsBusy=true;"+
          "var faces=[],seen={};"+
          "function add(family,src,weight,style,base){"+
          "if(!family||!src||faces.length>100)return;"+
          "var m=/url\\(\\s*(['\\\"]?)([^)\\\"']+)\\1\\s*\\)/i.exec(src);"+
          "if(!m)return;"+
          "var url;try{url=new URL(m[2],base||location.href).href}catch(e){return}"+
          "if(!/^https:\\/\\//i.test(url)&&!url.startsWith('data:'))return;"+
          "var f=family.replace(/^['\\\"]|['\\\"]$/g,'').trim();"+
          "var key=f+'|'+url;if(seen[key])return;seen[key]=true;"+
          "faces.push({family:f,url:url,weight:weight||'normal',style:style||'normal'});"+
          "}"+
          "function scan(sheet){try{Array.from(sheet.cssRules||[]).forEach(function(r){"+
          "if(r.cssRules){try{Array.from(r.cssRules).forEach(function(x){if(x.type===5)add(x.style.fontFamily,x.style.src,x.style.fontWeight,x.style.fontStyle,sheet.href)})}catch(e){}}"+
          "if(r.type===5)add(r.style.fontFamily,r.style.src,r.style.fontWeight,r.style.fontStyle,sheet.href);"+
          "if(r.styleSheet)scan(r.styleSheet);"+
          "});}catch(e){}}"+
          "Array.from(document.styleSheets).forEach(scan);"+
          "var links=Array.from(document.querySelectorAll('link[rel~=stylesheet][href]')).slice(0,20);"+
          "Promise.all(links.map(function(l){return fetch(l.href,{credentials:'same-origin'}).then(function(r){return r.ok?r.text():''}).then(function(css){"+
          "if(css.length>1300000)return;var rx=/@font-face\\s*\\{([^}]+)\\}/gi,m;"+
          "while((m=rx.exec(css))!==null){var x=m[1],fm=/font-family\\s*:\\s*([^;]+)/i.exec(x),sm=/src\\s*:\\s*([^;]+)/i.exec(x),wm=/font-weight\\s*:\\s*([^;]+)/i.exec(x),st=/font-style\\s*:\\s*([^;]+)/i.exec(x);"+
          "if(fm&&sm)add(fm[1].trim(),sm[1].trim(),wm?wm[1].trim():'normal',st?st[1].trim():'normal',l.href);"+
          "}}).catch(function(){})})).then(function(){"+
          "faces.sort(function(a,b){var x=/icon|awesome|fa-|solid|brands|bootstrap|material|remix|phosphor|feather|icomoon|ionicon|boxicon/i;return Number(x.test(b.family+' '+b.url))-Number(x.test(a.family+' '+a.url))});"+
          "return Promise.all(faces.slice(0,24).map(function(f){return fetch(f.url,{credentials:'same-origin'}).then(function(r){if(!r.ok)return null;var len=Number(r.headers.get('content-length')||0);if(len>450000)return null;return r.blob()}).then(function(blob){"+
          "if(!blob||blob.size>450000)return null;return new Promise(function(resolve){var reader=new FileReader();reader.onload=function(){resolve({f:f,data:String(reader.result)})};reader.onerror=function(){resolve(null)};reader.readAsDataURL(blob)})"+
          "}).catch(function(){return null})}));"+
          "}).then(function(fonts){"+
          "var css='',total=0;fonts.forEach(function(item){var mime=/^data:(?:font\\/|application\\/(?:font|octet-stream|x-font|x-woff|x-ttf))/i;if(!item||!mime.test(item.data))return;"+
          "var f=item.f,fn=f.family.replace(/['\\\"<>]/g,'').slice(0,100);"+
          "var weight=/^(normal|bold|[1-9]00)$/.test(f.weight)?f.weight:'normal';"+
          "var style=/^(normal|italic|oblique)$/.test(f.style)?f.style:'normal';"+
          "var fmt=/\\.woff2(?:[?#]|$)/i.test(f.url)?'woff2':/\\.woff(?:[?#]|$)/i.test(f.url)?'woff':/\\.ttf(?:[?#]|$)/i.test(f.url)?'truetype':'opentype';"+
          "var rule='@font-face{font-family:'+JSON.stringify(fn)+';src:url('+item.data+') format('+JSON.stringify(fmt)+');font-weight:'+weight+';font-style:'+style+';font-display:block}';"+
          "if(total+rule.length>2500000)return;total+=rule.length;css+=rule;"+
          "});"+
          "if(css){var el=document.getElementById('__v72OriginalIconFonts');if(!el){el=document.createElement('style');el.id='__v72OriginalIconFonts';document.head.appendChild(el)}el.textContent=css;"+
          "try{localStorage.setItem('__v72OriginalIconFontCount',String(fonts.filter(Boolean).length));"+
          "localStorage.setItem('__v72OriginalIconCSSv1',css)}catch(e){}"+
          "}"+
          "}).catch(function(){}).then(function(){window.__v72FontsBusy=false});"+
          "})()";
        try{w.evaluateJavascript(script,null);}
        catch(Exception ex){android.util.Log.w("72VirginOffline","Original icon-font capture skipped",ex);}
    }
    // Preserve exact *rendered* icon glyph pixels in offline MHTML, even
    // when Android WebView does not package the original icon font. This
    // does not invent or substitute a different icon: canvas rasterizes the
    // actual visible website glyph using its computed original font.
    private static final java.util.WeakHashMap<WebView,Boolean> ICON_CAPTURE_SUCCESS=new java.util.WeakHashMap<>();
    private static void prepareExactOfflineIcons(WebView w,Runnable after){
        String js="(function(){"+
          "if(!document.body||window.__v72OriginalIconBackup)return 0;"+
          "var saved=[],style=document.createElement('style');"+
          "style.id='__v72ExactOfflineIconRules';"+
          "style.textContent='[data-v72-exact-icon]::before,[data-v72-exact-icon]::after{content:none!important}';"+
          "var nodes=document.querySelectorAll('i,[class*=fa-],[class*=icon-],[class*=material-icons],[class*=bi-]');"+
          "Array.from(nodes).slice(0,300).forEach(function(el){"+
          "if(el.tagName.toLowerCase()==='svg')return;"+
          "var c=getComputedStyle(el),p=getComputedStyle(el,'::before'),q=getComputedStyle(el,'::after');"+
          "var f=null,glyph='';"+
          "function clean(x){if(!x||x==='normal'||x==='none')return '';"+
          "if(x.length>1&&(x.charCodeAt(0)===34||x.charCodeAt(0)===39))x=x.slice(1,-1);"+
          "return x.replace(/\\\\([0-9a-fA-F]{1,6})\\s?/g,function(_,h){return String.fromCodePoint(parseInt(h,16))})}"+
          "var pc=clean(p.content),qc=clean(q.content);"+
          "if(pc&&pc.length<=4){glyph=pc;f=p}else if(qc&&qc.length<=4){glyph=qc;f=q}"+
          "else if(el.children.length===0){var raw=(el.textContent||'').trim();"+
          "if(raw.length>0&&raw.length<=3){glyph=raw;f=c}}"+
          "if(!glyph||!f)return;"+
          "var family=f.fontFamily||c.fontFamily||'';"+
          "var isIcon=/awesome|icon|material|remix|bootstrap|phosphor|solid|brands|icomoon|ionicon|boxicon/i.test(family+' '+el.className);"+
          "if(!isIcon&&!/[\\uE000-\\uF8FF]/.test(glyph))return;"+
          // A CSS private-use glyph without its original loaded font
          // rasterizes as an X/tofu box. Never certify such a snapshot.
          "var goodFont=false;try{var fam=family.replace(/['\\\"]/g,'').toLowerCase();"+
          "document.fonts.forEach(function(face){if(face.status==='loaded'&&"+
          "face.family.replace(/['\\\"]/g,'').toLowerCase()===fam)goodFont=true})}catch(e){}"+
          "if(!goodFont)return;"+
          "var size=parseFloat(f.fontSize||c.fontSize)||18;"+
          "if(size<8||size>80)return;"+
          "var canvas=document.createElement('canvas'),scale=2,pad=5;"+
          "var width=Math.min(180,Math.max(22,Math.ceil(size*glyph.length*1.15+pad*2)));"+
          "var height=Math.min(180,Math.max(22,Math.ceil(size*1.55+pad*2)));"+
          "canvas.width=width*scale;canvas.height=height*scale;"+
          "var ctx=canvas.getContext('2d');if(!ctx)return;ctx.scale(scale,scale);"+
          "ctx.fillStyle=f.color||c.color||'#777';"+
          "ctx.font=(f.fontStyle||'normal')+' '+(f.fontWeight||'normal')+' '+size+'px '+family;"+
          "ctx.textAlign='center';ctx.textBaseline='middle';"+
          "ctx.fillText(glyph,width/2,height/2);"+
          "var data;try{data=canvas.toDataURL('image/png')}catch(e){return}"+
          "if(!data||data.length<180)return;"+
          "var rect=el.getBoundingClientRect();if(rect.width<5||rect.height<5)return;"+
          "var img=document.createElement('img');img.src=data;img.alt='';"+
          "img.setAttribute('data-v72-icon-pixels','1');"+
          "img.style.cssText='position:absolute!important;inset:0!important;width:100%!important;height:100%!important;object-fit:contain!important;pointer-events:none!important';"+
          "saved.push({el:el,img:img,css:el.style.cssText,attr:el.getAttribute('data-v72-exact-icon')});"+
          "el.setAttribute('data-v72-exact-icon','1');"+
          // Keep icon pixel geometry from the original online page.
          "el.style.setProperty('position','relative','important');"+
          "if(c.display==='inline'){el.style.setProperty('display','inline-block','important');"+
          "el.style.setProperty('width',rect.width+'px','important');"+
          "el.style.setProperty('height',rect.height+'px','important')}"+
          "el.appendChild(img);"+
          "el.style.setProperty('background-image','url('+data+')','important');"+
          "el.style.setProperty('background-repeat','no-repeat','important');"+
          "el.style.setProperty('background-position','center','important');"+
          "el.style.setProperty('background-size','contain','important');"+
          "el.style.setProperty('color','transparent','important');"+
          // Never enlarge icon boxes: this used to wrap the Group badge.
          "el.style.setProperty('background-origin','content-box','important');"+
          "});"+
          "if(saved.length){document.head.appendChild(style);window.__v72OriginalIconBackup={saved:saved,style:style}}"+
          "return saved.length;})()";
        try{w.evaluateJavascript(js,result->{
            boolean rendered=false;
            try{rendered=Integer.parseInt(result)>=5;}catch(Exception ignored){}
            ICON_CAPTURE_SUCCESS.put(w,rendered);
            android.util.Log.i("72VirginOffline","Original rendered icons prepared: "+result);
            after.run();
        });}catch(Exception ex){android.util.Log.w("72VirginOffline","Icon render capture unavailable",ex);after.run();}
    }
    private static void restoreLiveOriginalIcons(WebView w){
        if(w==null)return;
        try{w.evaluateJavascript("(function(){var b=window.__v72OriginalIconBackup;if(!b)return;"+
          "b.saved.forEach(function(e){if(e.img&&e.img.parentNode)e.img.remove();e.el.style.cssText=e.css;if(e.attr===null)e.el.removeAttribute('data-v72-exact-icon');else e.el.setAttribute('data-v72-exact-icon',e.attr)});"+
          "if(b.style&&b.style.parentNode)b.style.remove();delete window.__v72OriginalIconBackup;})()",null);
        }catch(Exception ignored){}
    }
    // Swiping away the app may terminate the process halfway through
    // replacing an MHTML. Recover the previous complete archive on restart.
    private static void recoverInterruptedArchive(java.io.File target){
        if(target==null||target.isFile())return;
        java.io.File backup=new java.io.File(target.getParentFile(),target.getName()+".previous");
        if(backup.isFile()&&backup.length()>1024)backup.renameTo(target);
    }
    // Replace an existing archive without losing the previous valid copy.
    // File.renameTo(existing) is not portable across Android filesystems.
    private static boolean promoteSavedArchive(java.io.File tmp,java.io.File target){
        if(tmp==null||target==null||!tmp.isFile())return false;
        java.io.File backup=new java.io.File(target.getParentFile(),target.getName()+".previous");
        if(backup.exists())backup.delete();
        boolean hadOld=target.isFile();
        if(hadOld&&!target.renameTo(backup)){
            android.util.Log.w("72VirginOffline","Preserving old archive; cannot create backup");
            return false;
        }
        if(tmp.renameTo(target)){
            if(hadOld)backup.delete();
            return true;
        }
        if(hadOld&&!target.exists())backup.renameTo(target);
        android.util.Log.w("72VirginOffline","Could not replace archive; previous copy restored");
        return false;
    }
    private static void captureWebArchive(Activity a,WebView w){
        captureWebArchive(a,w,true);
    }
    private static void captureWebArchive(Activity a,WebView w,boolean offscreen){
        if(w==null||!hasConnection(a)||!hasSavedLogin(a))return;
        String url=w.getUrl();
        if(url==null||!(url.startsWith("https://72virgin.com/")||
                url.equals("https://72virgin.com")||
                url.startsWith("https://www.72virgin.com/")))return;
        String owner=cacheOwner(a);
        java.io.File destination=archiveFile(a);
        if(owner==null||destination==null)return;
        if(Boolean.TRUE.equals(ARCHIVE_SAVE_IN_PROGRESS.get(a)))return;
        // An original-icon-rich Inbox archive is a stable presentation
        // baseline. Foreground saves have no pixel glyphs and must never
        // replace it after repeated app close/reopen cycles.
        // The v1 lock could freeze the HOME document as "Inbox" permanently.
        // Migrate to a fresh verified-Inbox lock: never trust that old flag.
        boolean iconRich=cachePrefs(a).getBoolean(owner+"_verified_inbox_v4",false);
        if(iconRich&&hasOfflineArchive(a))return;
        if(!offscreen&&destination.isFile()&&destination.length()>1024&&
           System.currentTimeMillis()-destination.lastModified()<300000)return;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastWebArchiveSave<4500)return;
        lastWebArchiveSave=now;
        ARCHIVE_SAVE_IN_PROGRESS.put(a,Boolean.TRUE);
        try{
            // Check the live page before capturing. Never archive the sign-in
            // form, a Chromium error page or an otherwise empty document.
            w.evaluateJavascript("(function(){"+
                "if(document.readyState==='loading'||!document.body)return false;"+
                "var t=(document.body.innerText||'').trim();"+
                "if(t.length<35||/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED/i.test(t))return false;"+
                "if(Array.from(document.querySelectorAll('.google-signin-wrap,input[type=password]')).some(function(n){return !!n.getClientRects().length}))return false;"+
                // Only the friends list belongs in the main archive. Never
                // overwrite it with a single open conversation.
                "if(Array.from(document.querySelectorAll('textarea,[contenteditable=true],input[placeholder*=message],input[placeholder*=Message],.message-composer,.chat-input')).some(function(n){return !!n.getClientRects().length}))return false;"+
                // Never save Home/login/post feeds into the account's offline
                // Inbox filename. That made offline Chats impossible to open.
                "var rows=Array.from(document.querySelectorAll('[data-friend-id],[data-user-id],.friend-item,.chat-item,.chat-list-item,.contact-item,.conversation-item,.user-row,.user-card'));"+
                "var seen=rows.some(function(n){return !!n.getClientRects().length});"+
                "var headings=Array.from(document.querySelectorAll('h1,h2,h3,[role=heading]')).some(function(n){return /^(inbox|chats|messages|friends)$/i.test((n.innerText||'').trim())});"+
                "var marked=false;try{marked=sessionStorage.getItem('__v72InboxTapped')==='1'}catch(e){}"+
                "return seen||(headings&&marked);})()",result->{
                    // onPause captures can legitimately run while Activity
                    // is finishing. Reject a destroyed WebView, not a valid
                    // outgoing foreground snapshot.
                    if(!"true".equals(result)||a.isDestroyed()||
                        !owner.equals(cacheOwner(a))){
                        ARCHIVE_SAVE_IN_PROGRESS.remove(a);
                        return;
                    }
                    try{
                        java.io.File tmp=new java.io.File(destination.getParentFile(),destination.getName()+".tmp.mht");
                        // Chromium writes an MHTML archive of the actual
                        // rendered page, including styles and inline resources.
                        Runnable save=()->{
                            // Do not overwrite an existing Inbox with an
                            // iconless MHTML after process interruption.
                            if(offscreen&&!Boolean.TRUE.equals(ICON_CAPTURE_SUCCESS.get(w))){
                                restoreLiveOriginalIcons(w);
                                ARCHIVE_SAVE_IN_PROGRESS.remove(a);
                                tmp.delete();
                                return;
                            }
                            w.saveWebArchive(tmp.getAbsolutePath(),false,path->{
                            if(offscreen)restoreLiveOriginalIcons(w);
                            ARCHIVE_SAVE_IN_PROGRESS.remove(a);
                            if(path==null||!owner.equals(cacheOwner(a))){
                                tmp.delete();return;
                            }
                            if(tmp.length()<1024||tmp.length()>25000000){
                                tmp.delete();return;
                            }
                            // Never downgrade original icons on restart.
                            if(!offscreen&&cachePrefs(a).getBoolean(owner+"_verified_inbox_v4",false)&&
                               destination.isFile()){
                                tmp.delete();return;
                            }
                            if(!promoteSavedArchive(tmp,destination)){
                                tmp.delete();
                            }else{
                                if(offscreen&&Boolean.TRUE.equals(ICON_CAPTURE_SUCCESS.get(w)))
                                    cachePrefs(a).edit().putBoolean(owner+"_verified_inbox_v3",true).apply();
                                android.util.Log.i("72VirginOffline","Saved original page archive: "+destination.length());
                            }
                            });
                        };
                        if(offscreen)prepareExactOfflineIcons(w,save);
                        else save.run();
                    }catch(Exception ex){
                        ARCHIVE_SAVE_IN_PROGRESS.remove(a);
                        android.util.Log.w("72VirginOffline","Original page archive failed",ex);
                    }
                });
        }catch(Exception ex){
            ARCHIVE_SAVE_IN_PROGRESS.remove(a);
            android.util.Log.w("72VirginOffline","Original page archive unavailable",ex);
        }
    }
    private static void capturePageSnapshot(Activity a,WebView w){
        if(!hasConnection(a)||!hasSavedLogin(a)||w==null)return;
        String url=w.getUrl();
        if(url==null||!(url.startsWith("https://72virgin.com/")||
                        url.equals("https://72virgin.com")||
                        url.startsWith("https://www.72virgin.com/")))return;
        final String owner=cacheOwner(a);
        if(owner==null)return;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastHtmlSnapshot<3500)return;
        lastHtmlSnapshot=now;
        // Snapshot *rendered* DOM after online JavaScript has populated it.
        // Exclude credentials, scripts, form fields, event handlers and embeds.
        // This is a read-only local replica, not a functioning offline server.
        String js="(function(){"+
            "if(document.readyState==='loading'||!document.body)return '';"+
            "if(Array.from(document.querySelectorAll('.google-signin-wrap,input[type=password]')).some(function(n){return !!n.getClientRects().length}))return '';"+
            "if((document.body.innerText||'').trim().length<35)return '';"+
            "var clone=document.documentElement.cloneNode(true);"+
            "clone.querySelectorAll('script,iframe,object,embed,form,textarea,input,select,button,meta[http-equiv=refresh],link[rel=preload],link[rel=prefetch]').forEach(function(n){n.remove()});"+
            "clone.querySelectorAll('*').forEach(function(n){"+
            "Array.from(n.attributes).forEach(function(a){if(/^on/i.test(a.name)||(/^data-/i.test(a.name)&&a.name!=='data-offline-readonly')||a.name==='srcdoc'||a.name==='nonce')n.removeAttribute(a.name)});"+
            "});"+
            "var body=clone.querySelector('body');if(body)body.setAttribute('data-offline-readonly','1');"+
            "var banner=clone.createElement('div');banner.textContent='Offline • Saved page (read-only). Connect to update.';"+
            "banner.setAttribute('style','position:sticky;top:0;z-index:2147483647;background:#1555cf;color:white;padding:10px 14px;font:14px sans-serif;text-align:center');"+
            "if(body)body.insertBefore(banner,body.firstChild);"+
            "return '<!DOCTYPE html>'+clone.outerHTML;})()";
        try{
            w.evaluateJavascript(js,result->{
                if(a.isFinishing()||a.isDestroyed()||!owner.equals(cacheOwner(a)))return;
                try{
                    Object value=new org.json.JSONTokener(result).nextValue();
                    if(!(value instanceof String))return;
                    String html=(String)value;
                    if(html.length()<350||html.length()>3500000){
                        android.util.Log.w("72VirginOffline","HTML snapshot length rejected: "+html.length());
                        return;
                    }
                    // Jsoup strips executable content and javascript: URLs.
                    org.jsoup.nodes.Document doc=org.jsoup.Jsoup.parse(html,"https://72virgin.com/");
                    doc.select("script,iframe,object,embed,form,input,textarea,select,button,meta[http-equiv=refresh]").remove();
                    for(org.jsoup.nodes.Element e:doc.getAllElements()){
                        java.util.ArrayList<String> remove=new java.util.ArrayList<>();
                        for(org.jsoup.nodes.Attribute attr:e.attributes()){
                            String key=attr.getKey().toLowerCase(java.util.Locale.ROOT);
                            if(key.startsWith("on")||
                               (key.startsWith("data-")&&!key.equals("data-offline-readonly"))||
                               key.equals("srcdoc")||key.equals("nonce")||
                               (key.equals("href")||key.equals("src"))&&
                               attr.getValue().trim().toLowerCase(java.util.Locale.ROOT).startsWith("javascript:"))
                                remove.add(attr.getKey());
                        }
                        for(String key:remove)e.removeAttr(key);
                    }
                    java.io.File f=snapshotFile(a);
                    if(f==null)return;
                    java.io.File tmp=new java.io.File(f.getParentFile(),f.getName()+".tmp");
                    byte[] bytes=doc.outerHtml().getBytes(StandardCharsets.UTF_8);
                    if(bytes.length>3800000){
                        android.util.Log.w("72VirginOffline","HTML snapshot too large: "+bytes.length);
                        return;
                    }
                    try(java.io.FileOutputStream out=new java.io.FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
                    if(!tmp.renameTo(f)){
                        try(java.io.FileOutputStream out=new java.io.FileOutputStream(f)){out.write(bytes);}
                        tmp.delete();
                    }
                    android.util.Log.i("72VirginOffline","Saved private offline page: "+bytes.length+" bytes");
                }catch(Exception ex){android.util.Log.w("72VirginOffline","HTML snapshot skipped",ex);}
            });
        }catch(Exception ex){android.util.Log.w("72VirginOffline","HTML snapshot unavailable",ex);}
    }
    private static boolean restoreOfflineSnapshot(Activity a,WebView w){
        if(w==null||hasConnection(a)||!hasSavedLogin(a))return false;
        if(Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))return true;
        // A web archive is a closer representation of the original UI than
        // the stripped HTML text snapshot. Prefer it after process death.
        java.io.File archive=archiveFile(a);
        if(hasOfflineArchive(a)){
            try{
                OFFLINE_SNAPSHOT_SHOWN.put(a,Boolean.TRUE);
                w.getSettings().setJavaScriptEnabled(false);
                w.getSettings().setAllowFileAccess(true);
                w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_CACHE_ONLY);
                w.addJavascriptInterface(OFFLINE_BRIDGE,"VirginOfflineArchive");
                w.loadUrl(android.net.Uri.fromFile(archive).toString());
                MAIN.postDelayed(()->installOfflineClickHandling(a,w),1100);
                STARTUP_FAILED.remove(a);
                hideOfflineFallback(a);
                return true;
            }catch(Exception ex){
                OFFLINE_SNAPSHOT_SHOWN.remove(a);
                android.util.Log.w("72VirginOffline","Saved original archive failed",ex);
            }
        }
        java.io.File f=snapshotFile(a);
        if(f==null||!hasOfflineSnapshot(a)){
            android.util.Log.i("72VirginOffline","No saved offline page yet; open Home online after installing update");
            return false;
        }
        try{
            byte[] bytes=new byte[(int)f.length()];
            try(java.io.FileInputStream in=new java.io.FileInputStream(f)){
                int total=0,n;
                while(total<bytes.length&&(n=in.read(bytes,total,bytes.length-total))>0)total+=n;
                if(total!=bytes.length)return false;
            }
            String html=new String(bytes,StandardCharsets.UTF_8);
            if(!html.contains("data-offline-readonly"))return false;
            OFFLINE_SNAPSHOT_SHOWN.put(a,Boolean.TRUE);
            w.getSettings().setJavaScriptEnabled(false);
            w.getSettings().setDomStorageEnabled(true);
            w.loadDataWithBaseURL("https://72virgin.com/",html,"text/html","UTF-8",null);
            STARTUP_FAILED.remove(a);
            hideOfflineFallback(a);
            return true;
        }catch(Exception ex){
            OFFLINE_SNAPSHOT_SHOWN.remove(a);
            android.util.Log.w("72VirginOffline","HTML snapshot restore skipped",ex);
            return false;
        }
    }
    private static java.util.ArrayList<String> readCachedItems(Activity a,String type){
        java.util.ArrayList<String> out=new java.util.ArrayList<>();
        String owner=cacheOwner(a);
        if(owner==null)return out;
        try{
            String raw=cachePrefs(a).getString(owner+"_"+type,"[]");
            org.json.JSONArray items=new org.json.JSONArray(raw);
            for(int i=0;i<Math.min(100,items.length());i++){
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
    // Persist previously viewed message/post text per account, independent of
    // Chromium's evictable HTTP cache. Only content actually in the visible DOM
    // can be saved; this is NOT an offline server or full conversation sync.
    private static void captureVisibleContent(Activity a,WebView w){
        if(w==null||!hasConnection(a)||!hasSavedLogin(a))return;
        final String owner=cacheOwner(a);
        if(owner==null)return;
        String url=w.getUrl();
        if(url==null)return;
        android.net.Uri uri=android.net.Uri.parse(url);
        String host=uri.getHost();
        if(!"https".equalsIgnoreCase(uri.getScheme())||host==null||
           !("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host)))return;
        long now=android.os.SystemClock.elapsedRealtime();
        Long last=LAST_CACHE_CAPTURE.get(owner+"_snapshot");
        if(last!=null&&now-last<3000)return;
        LAST_CACHE_CAPTURE.put(owner+"_snapshot",now);
        // Detect chats by DOM even on 72virgin.com's single-page / route.
        // Do not snapshot passwords, draft editors, hidden content or menus.
        String script="(function(){"+
          "if(document.readyState==='loading'||!document.body)return JSON.stringify({home:[],chats:[]});"+
          "function visible(n){return !!(n&&n.getClientRects().length&&getComputedStyle(n).visibility!=='hidden');}"+
          "function collect(selector){var seen=new Set(),out=[];"+
          "Array.from(document.querySelectorAll(selector)).forEach(function(n){"+
          "if(out.length>=40||!visible(n)||n.closest('nav,header,footer,aside,[role=navigation],[aria-hidden=true]'))return;"+
          "if(n.matches('form,input,textarea,[contenteditable=true]')||n.querySelector('input[type=password],textarea,[contenteditable=true]'))return;"+
          "var t=(n.innerText||'').replace(/\\s+/g,' ').trim().slice(0,600);"+
          "if(t.length<8||seen.has(t)||/^(home|chats|login|sign in|log out|retry connection)$/i.test(t))return;"+
          "seen.add(t);out.push(t);});return out;}"+
          "var chats=collect('[data-msg-id],[data-message-id],[data-testid*=message],[data-testid*=bubble],.chat-message,.message-bubble,.chat-bubble,.msg-bubble,.msg,.bubble,.incoming,.outgoing,[class*=message-item],[class*=chat-message],[class*=messageBubble],[class*=message-bubble]');"+
          "var home=collect('article,[role=article],.article-card,.post-card,.feed-item,.post-item,[data-post-id],[data-article-id],[class*=feed-card],[class*=post-card]');"+
          "if(!chats.length&&/\\/(?:chat|chats|messages|inbox)(?:\\/|$)/i.test(location.pathname)){"+
          "var chatRoot=document.querySelector('#chatMessages,#messages,.chat-messages,.message-list,.conversation-messages,.chat-body');"+
          "if(visible(chatRoot)){Array.from(chatRoot.children).filter(visible).slice(0,40).forEach(function(n){"+
          "var t=(n.innerText||'').replace(/\\s+/g,' ').trim().slice(0,600);"+
          "if(t.length>=8&&chats.indexOf(t)<0)chats.push(t);});}}"+
          "return JSON.stringify({home:home,chats:chats});})()";
        try{
            w.evaluateJavascript(script,result->{
                if(a.isFinishing()||a.isDestroyed()||!owner.equals(cacheOwner(a)))return;
                try{
                    Object decoded=new org.json.JSONTokener(result).nextValue();
                    org.json.JSONObject snapshot=new org.json.JSONObject(String.valueOf(decoded));
                    android.content.SharedPreferences.Editor edit=cachePrefs(a).edit();
                    boolean changed=false;
                    for(String type:new String[]{"home","chats"}){
                        org.json.JSONArray items=snapshot.optJSONArray(type);
                        if(items==null||items.length()==0)continue;
                        // Merge with prior captures. Scrolling to more messages
                        // must not erase messages saved on earlier pages.
                        java.util.LinkedHashSet<String> merged=new java.util.LinkedHashSet<>();
                        for(int i=0;i<Math.min(items.length(),40);i++){
                            String text=items.optString(i,"").trim();
                            if(text.length()>600)text=text.substring(0,600);
                            if(text.length()>=8)merged.add(text);
                        }
                        for(String text:readCachedItems(a,type)){
                            if(merged.size()>=100)break;
                            merged.add(text);
                        }
                        if(merged.isEmpty())continue;
                        org.json.JSONArray clean=new org.json.JSONArray();
                        for(String text:merged)clean.put(text);
                        edit.putString(owner+"_"+type,clean.toString());
                        changed=true;
                    }
                    if(changed)edit.apply();
                }catch(Exception ex){android.util.Log.w("72VirginOffline","Snapshot skipped",ex);}
            });
        }catch(Exception ex){android.util.Log.w("72VirginOffline","Snapshot capture skipped",ex);}
    }
    // A bundled, native login shell is available even on a clean install
    // with no cached website. Google authentication itself requires internet.
    private static void showOfflineFallback(Activity a,WebView unused) {
        if(OFFLINE_VIEWS.get(a)!=null||a.isFinishing()||a.isDestroyed())return;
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
            ? (savedLogin?"Your login is saved, but no offline page was stored yet. Open Home online once to save it.":"The site could not load. Check internet and retry to sign in.")
            : (savedLogin?"Your login is saved. Open Home online once to keep a read-only offline copy.":"You are offline. Connect to the internet to sign in."));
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
        // Plain text saved-message cards are NOT the real 72Virgin chat.
        // Do not offer a button that diverts users into the synthetic screen.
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
    // Fresh install: Cloudflare can return a temporary 522 timeout while
    // the first WebView request warms up. Recover once in the same launch
    // instead of requiring the user to force-close and reopen the app.
    // Do not run on returning installations, offline pages, or normal Chats.
    private static final java.util.WeakHashMap<Activity,Boolean> FIRST_OPEN_RETRIED=new java.util.WeakHashMap<>();
    public static void checkFirstInstallConnection(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed()||
           !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||
           !hasConnection(a))return;
        android.content.SharedPreferences state=a.getSharedPreferences("first_open_connection_v1",android.content.Context.MODE_PRIVATE);
        if(state.getBoolean("site_loaded",false))return;
        WebView w=findWebView(a.getWindow().getDecorView());
        if(w==null)return;
        String url=w.getUrl();
        if(url==null||!(url.startsWith("https://72virgin.com/")||
                         url.startsWith("https://www.72virgin.com/")||
                         url.equals("https://72virgin.com")))return;
        try{
            w.evaluateJavascript("(function(){"+
                "if(!document.body||document.readyState==='loading')return 'loading';"+
                "var t=(document.body.innerText||'').trim();"+
                "if(/(?:error\\s*522|connection timed out|connection timeout|origin connection time-out)/i.test(t)"+
                    "&&/cloudflare|522|connection timed out/i.test(t))return 'cloudflare_timeout';"+
                "if(/Web page not available|ERR_INTERNET_DISCONNECTED|net::ERR_/i.test(t))return 'browser_error';"+
                "if(t.length>40&&(document.querySelector('.google-signin-wrap')||"+
                    "document.querySelector('input,button,a')||/search for friends/i.test(t)))return 'site_ready';"+
                "return 'loading';})()",result->{
                if(a.isFinishing()||a.isDestroyed()||!hasConnection(a))return;
                if("\"site_ready\"".equals(result)){
                    state.edit().putBoolean("site_loaded",true).apply();
                }else if(("\"cloudflare_timeout\"".equals(result)||
                           "\"browser_error\"".equals(result))&&
                          !Boolean.TRUE.equals(FIRST_OPEN_RETRIED.get(a))){
                    FIRST_OPEN_RETRIED.put(a,Boolean.TRUE);
                    android.util.Log.w("72VirginStartup","First install encountered temporary connection error; retrying original site once");
                    // No cookie clearing, redirect, or WebView recreation.
                    // Preserve the complete Build #219 UI and login flow.
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    w.loadUrl("https://72virgin.com/");
                }
            });
        }catch(Exception e){
            android.util.Log.w("72VirginStartup","First-install connection probe skipped",e);
        }
    }
    public static void checkStartupPage(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed() ||
            !"com.virgin72.app.MainActivity".equals(a.getClass().getName()))return;
        // A saved, account-owned Inbox archive takes precedence over a
        // partially cached network page. Do not accept a stale WebView as
        // "ready" and skip restoring the actual offline Inbox.
        if(!hasConnection(a)&&hasSavedLogin(a)){
            WebView saved=findWebView(a.getWindow().getDecorView());
            if(saved!=null&&restoreOfflineSnapshot(a,saved))return;
        }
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
                "if(!text||/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED|net::ERR_/i.test(text))return 'wait';"+
                "return text.length>20||document.querySelector('input,textarea,button')?'ready':'wait';})()",result->{
                    CHECKING_READY.remove(w);
                    if(a.isFinishing()||a.isDestroyed())return;
                    if("\"ready\"".equals(result)){
                        STARTUP_FAILED.remove(a);
                        if(!hasConnection(a))OFFLINE_PAGE_READY.put(a,Boolean.TRUE);
                        hideOfflineFallback(a);
                    }else if(!hasConnection(a)&&restoreOfflineSnapshot(a,w)){
                        // Persistent rendered HTML is now shown inside WebView.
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
        OFFLINE_PAGE_READY.remove(a);
        WebView w=findWebView(a.getWindow().getDecorView());
        if(restoreOfflineSnapshot(a,w))return;
        STARTUP_FAILED.put(a,Boolean.TRUE);
        showOfflineFallback(a,null);
    }
    // Native offline home/login must appear without waiting for remote HTML or JS.
    // Durable cold-start recovery: Android destroys the process when the app
    // is swiped away from Recents. No Java WebView state survives that event.
    // Wait until WebView and persisted login cookies are available; then
    // restore the user's on-disk original Inbox archive exactly once.
    public static void restoreColdStartOffline(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed()||
           !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||
           hasConnection(a)||Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a))||
           !hasSavedLogin(a))return;
        WebView w=findWebView(a.getWindow().getDecorView());
        if(w==null)return;
        String current=w.getUrl();
        if(current!=null&&current.startsWith("file:")&&
           (current.contains("offline_original_")||current.contains("offline_thread_"))){
            OFFLINE_SNAPSHOT_SHOWN.put(a,Boolean.TRUE);
            w.addJavascriptInterface(OFFLINE_BRIDGE,"VirginOfflineArchive");
            MAIN.postDelayed(()->installOfflineClickHandling(a,w),450);
            return;
        }
        if(hasOfflineArchive(a))restoreOfflineSnapshot(a,w);
    }
    public static void showOfflineAtLaunch(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed()||
            !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||
            hasConnection(a)||Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a))||
            Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))return;
        if(!hasSavedLogin(a)){
            showOfflineFallback(a,null);
            return;
        }
        // On every offline cold start, restore the real saved Inbox BEFORE
        // Chromium's incomplete network cache can take over its WebView.
        // This retains the existing user-specific conversation archive.
        WebView immediate=findWebView(a.getWindow().getDecorView());
        if(immediate!=null&&restoreOfflineSnapshot(a,immediate))return;
        if(Boolean.TRUE.equals(OFFLINE_LANDING_PENDING.get(a)))return;
        OFFLINE_LANDING_PENDING.put(a,Boolean.TRUE);
        MAIN.postDelayed(()->{
            OFFLINE_LANDING_PENDING.remove(a);
            if(a.isFinishing()||a.isDestroyed()||hasConnection(a)||
                Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a)))return;
            WebView w=findWebView(a.getWindow().getDecorView());
            if(w!=null){
                if(!restoreOfflineSnapshot(a,w))checkStartupPage(a);
            }else showOfflineFallback(a,null);
        },1800);
    }
    private static void hideOfflineFallback(Activity a){
        android.view.View v=OFFLINE_VIEWS.remove(a);
        if(v!=null&&v.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)v.getParent()).removeView(v);
    }
    private static void updateOfflineFallback(Activity a,WebView w){
        if(!hasConnection(a)){
            // The original offline chat has already been validated: never
            // cover it again just because the periodic refresh runs.
            if(!Boolean.TRUE.equals(OFFLINE_PAGE_READY.get(a))&&
               !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)))showOfflineAtLaunch(a);
            // The website for BOTH saved and signed-out sessions is
            // https://72virgin.com/. Never navigate to chat.72virgin.com:
            // that cross-origin redirect loses the main-site offline shell.
            // On a cold start, try the main site's local WebView cache once.
            // A restored local MHTML file is the offline page. Never trigger
            // a new network navigation that replaces it with an error page.
            if(w!=null && !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)) &&
               !Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.get(a))){
                String existing=w.getUrl();
                if(existing!=null&&existing.startsWith("file:")&&
                    (existing.contains("offline_original_")||existing.contains("offline_thread_"))){
                    OFFLINE_SNAPSHOT_SHOWN.put(a,Boolean.TRUE);
                    MAIN.postDelayed(()->installOfflineClickHandling(a,w),450);
                    return;
                }
                OFFLINE_CHAT_NAVIGATED.put(a,Boolean.TRUE);
                String current=w.getUrl();
                if(current==null || (!current.startsWith("https://72virgin.com/") &&
                                     !current.equals("https://72virgin.com") &&
                                     !current.startsWith("https://www.72virgin.com/"))){
                    w.getSettings().setDomStorageEnabled(true);
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK);
                    w.loadUrl("https://72virgin.com/");
                }
            }
            // Wait for a cached document, never expose a permanent white screen.
            if(w!=null && !Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.get(a)) &&
               android.os.SystemClock.elapsedRealtime()-resumedAt>3000)
                checkStartupPage(a);
            return;
        }
        OFFLINE_PAGE_READY.remove(a);
        if(Boolean.TRUE.equals(OFFLINE_SNAPSHOT_SHOWN.remove(a)) && w!=null){
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setAllowFileAccess(false);
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            w.loadUrl("https://72virgin.com/");
            return;
        }
        if(Boolean.TRUE.equals(OFFLINE_CHAT_NAVIGATED.remove(a)) && w!=null){
            w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            // Reconnect on the same main-site origin. The website controls
            // whether the saved account gets Home or signed-out gets Login.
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
                            // Cold startup must rehydrate original icon
                            // glyphs even when Font Awesome CDN is slow.
                            restoreRememberedIconFonts(w);
                            ensureGoogleBridgeReady(w);
                            w.evaluateJavascript(injection,null);
                            android.webkit.CookieManager.getInstance().flush();
                        }
                        captureVisibleContent(a,w);
                        preserveOriginalIconFonts(a,w);
                        capturePageSnapshot(a,w);
                        // Build #223 anti-flash: do not rasterize icons or
                        // rewrite the live Chat DOM during foreground refresh.
                        if(hasConnection(a)){
                            installFriendCapture(w);
                            // Persist the opened message box while the user is
                            // actually viewing it. Plain saveWebArchive does
                            // not mutate icons or Group badge geometry.
                            captureOpenedConversation(a,w);
                            // Keep an original Inbox archive too, even if the
                            // user opens a conversation before exiting.
                            captureWebArchive(a,w,false);
                        }
                    }
                }
            } catch(Exception ex){
                android.util.Log.w("72VirginVoice","Voice style injection skipped",ex);
            }
            if(active.get()==a)MAIN.postDelayed(this,1600);
        }
    };
    private VoicePlayerStyler(){}
    public static void resume(Activity a){
        if(a instanceof NotificationSettingsActivity)return;
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        ensureSpeech(a);
        active=new WeakReference<>(a);
        resumedAt=android.os.SystemClock.elapsedRealtime();
        // Re-evaluate cached content on every resume: readiness from an old
        // document cannot prove a new offline WebView has rendered.
        // Don't reset the already-rendered original offline page every
        // time Android pauses and resumes the Activity. That causes a
        // redundant Inbox navigation and can visibly swap icon fonts.
        WebView resumedWeb=findWebView(a.getWindow().getDecorView());
        String resumedUrl=resumedWeb==null?null:resumedWeb.getUrl();
        boolean keepingOfflinePage=!hasConnection(a)&&resumedUrl!=null&&
            resumedUrl.startsWith("file:")&&
            (resumedUrl.contains("offline_original_")||resumedUrl.contains("offline_thread_"));
        if(!keepingOfflinePage){
            OFFLINE_PAGE_READY.remove(a);
            OFFLINE_CHAT_NAVIGATED.remove(a);
        }
        OFFLINE_LANDING_PENDING.remove(a);
        // Keep the already-restored original page across activity pause/resume.
        // Only reset readiness when a fresh WebView must restore from disk.
        WebView existing=findWebView(a.getWindow().getDecorView());
        String existingUrl=existing==null?null:existing.getUrl();
        if(existingUrl==null||!existingUrl.startsWith("file:")||
           !(existingUrl.contains("offline_original_")||existingUrl.contains("offline_thread_")))
            OFFLINE_SNAPSHOT_SHOWN.remove(a);
        showOfflineAtLaunch(a);
        MAIN.removeCallbacks(REFRESH);
        MAIN.postDelayed(REFRESH,450);
    }
    // Build #223 anti-flash: only touch original icon nodes once the
    // Activity is no longer visible. Keep Build #219's offline code intact.
    public static void captureOfflineAfterStop(Activity a){
        if(a==null||a.isDestroyed()||
           !"com.virgin72.app.MainActivity".equals(a.getClass().getName())||
           !hasConnection(a)||!hasSavedLogin(a))return;
        WebView w=findWebView(a.getWindow().getDecorView());
        if(w==null)return;
        // Android can report isFinishing() during onActivityStopped.
        // Capture before WebView teardown rather than silently skipping it.
        captureWebArchive(a,w);
        captureOpenedConversation(a,w);
    }
    public static void pause(Activity a){
        android.webkit.CookieManager.getInstance().flush();
        if(active.get()==a){
            STARTUP_FAILED.remove(a);
            hideOfflineFallback(a);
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
