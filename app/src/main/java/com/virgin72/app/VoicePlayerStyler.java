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
        @android.webkit.JavascriptInterface public void shareImage(String data,String target){
            Activity a=active.get(); if(a==null)return;
            MAIN.post(()->{
                try {
                    if(data==null||!data.startsWith("data:image/png;base64,")||data.length()>28000000)throw new IllegalArgumentException();
                    byte[] bytes=android.util.Base64.decode(data.substring(22),android.util.Base64.DEFAULT);
                    if(bytes.length<8||bytes[0]!=(byte)137||bytes[1]!=80||bytes[2]!=78||bytes[3]!=71)throw new IllegalArgumentException();
                    android.content.ContentValues v=new android.content.ContentValues();
                    v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"72Virgin-"+System.currentTimeMillis()+".png");
                    v.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");
                    if(android.os.Build.VERSION.SDK_INT<29)throw new IllegalStateException("Android 10 required");
                    v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/72Virgin");
                    v.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
                    android.content.ContentResolver cr=a.getContentResolver();
                    android.net.Uri uri=cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
                    if(uri==null)throw new IllegalStateException();
                    try {
                        try(java.io.OutputStream out=cr.openOutputStream(uri)){if(out==null)throw new IllegalStateException();out.write(bytes);}
                        v.clear();v.put(android.provider.MediaStore.Images.Media.IS_PENDING,0);cr.update(uri,v,null,null);
                    }catch(Exception e){cr.delete(uri,null,null);throw e;}
                    android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_SEND);
                    i.setType("image/png");i.putExtra(android.content.Intent.EXTRA_STREAM,uri);
                    i.setClipData(android.content.ClipData.newRawUri("Image",uri));
                    i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    String pkg="whatsapp".equalsIgnoreCase(target)?"com.whatsapp":"telegram".equalsIgnoreCase(target)?"org.telegram.messenger":"messenger".equalsIgnoreCase(target)?"com.facebook.orca":null;
                    if(pkg!=null)i.setPackage(pkg);
                    try{a.startActivity(pkg==null?android.content.Intent.createChooser(i,"Share image"):i);}
                    catch(android.content.ActivityNotFoundException e){i.setPackage(null);a.startActivity(android.content.Intent.createChooser(i,"Share image"));}
                }catch(Exception e){android.widget.Toast.makeText(a,"Unable to share image",android.widget.Toast.LENGTH_LONG).show();}
            });
        }
    }
    private static final ImageBridge IMAGE=new ImageBridge();
    private static final PaymentBridge PAYMENT=new PaymentBridge();
    private static final SpeechBridge SPEECH=new SpeechBridge();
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
                        String url=w.getUrl();
                        if(url!=null && (url.startsWith("https://72virgin.com/") ||
                                        url.equals("https://72virgin.com") ||
                                        url.startsWith("https://www.72virgin.com/") ||
                                        url.equals("https://chat.72virgin.com") ||
                                        url.startsWith("https://chat.72virgin.com/"))){
                            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
                            w.addJavascriptInterface(SPEECH,"VirginCallSpeech");
                            w.addJavascriptInterface(PAYMENT,"VirginPayment");
                            w.addJavascriptInterface(IMAGE,"P72Share");
                            w.evaluateJavascript(injection,null);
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
        ensureSpeech(a);
        active=new WeakReference<>(a);
        MAIN.removeCallbacks(REFRESH);
        MAIN.postDelayed(REFRESH,450);
    }
    public static void pause(Activity a){
        if(active.get()==a){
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
