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
                    GOOGLE_BOOTSTRAPPED.put(webView,Boolean.TRUE);
                    webView.reload();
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
    private static boolean hasConnection(Activity a) {
        try {
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo info=cm==null?null:cm.getActiveNetworkInfo();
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
        android.widget.TextView title=new android.widget.TextView(a);
        title.setText(savedLogin?"72Virgin Home":"Welcome to 72Virgin");
        title.setTextSize(23);
        title.setTypeface(null,android.graphics.Typeface.BOLD);
        title.setTextColor(android.graphics.Color.rgb(23,32,48));
        title.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams t=new android.widget.LinearLayout.LayoutParams(-1,-2);
        t.topMargin=dp(a,25); panel.addView(title,t);
        android.widget.TextView status=new android.widget.TextView(a);
        status.setText(savedLogin?"You are offline. Your sign-in is saved on this phone. Connect to sync your chats and continue.":"You are offline. Connect to the internet to sign in.");
        status.setTextSize(14);
        status.setTextColor(android.graphics.Color.rgb(90,101,119));
        status.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams sp=new android.widget.LinearLayout.LayoutParams(-1,-2);
        sp.topMargin=dp(a,14);panel.addView(status,sp);
        android.widget.Button login=new android.widget.Button(a);
        login.setText(savedLogin?"Chats available when online":"Continue with Google");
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
                hideOfflineFallback(a);
                WebView w=findWebView(a.getWindow().getDecorView());
                if(w!=null){
                    w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                    w.reload();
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
    private static void hideOfflineFallback(Activity a){
        android.view.View v=OFFLINE_VIEWS.remove(a);
        if(v!=null&&v.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)v.getParent()).removeView(v);
    }
    private static void updateOfflineFallback(Activity a,WebView w){
        if(hasConnection(a)){
            boolean shown=OFFLINE_VIEWS.containsKey(a);
            hideOfflineFallback(a);
            if(shown){
                w.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                w.reload();
            }
            return;
        }
        if(android.os.SystemClock.elapsedRealtime()-resumedAt<2800)return;
        w.evaluateJavascript("(function(){if(document.readyState==='loading')return 'loading';"+
            "var b=document.body;if(!b)return 'blank';var t=(b.innerText||'').trim();"+
            "return (!t||/Web page not available|ERR_INTERNET_DISCONNECTED|ERR_NAME_NOT_RESOLVED|net::ERR_/i.test(t))?'blank':'content';})()",
            result->{if(active.get()!=a||hasConnection(a))return;
                if("\"blank\"".equals(result))showOfflineFallback(a,w);
                else if("\"content\"".equals(result))hideOfflineFallback(a);
            });
    }
    private static final Runnable REFRESH=new Runnable(){
        @Override public void run(){
            Activity a=active.get();
            if(a==null||a.isFinishing()||a.isDestroyed())return;
            try {
                ensureSpeech(a);
                if(injection==null)injection=readScript(a);
                if(injection!=null){
                    WebView w=findWebView(a.getWindow().getDecorView());
                    if(w!=null){
                        updateOfflineFallback(a,w);
                        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
                        w.getSettings().setDomStorageEnabled(true);
                        String url=w.getUrl();
                        if(url!=null && (url.startsWith("https://72virgin.com/") ||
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
        if(!hasConnection(a))showOfflineFallback(a,null);
        MAIN.removeCallbacks(REFRESH);
        MAIN.postDelayed(REFRESH,450);
    }
    public static void pause(Activity a){
        android.webkit.CookieManager.getInstance().flush();
        if(active.get()==a){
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
