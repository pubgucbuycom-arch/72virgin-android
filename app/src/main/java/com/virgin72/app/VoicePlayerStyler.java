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
    private static final java.util.Set<WebView> registered=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<WebView,Boolean>());
    private static android.speech.tts.TextToSpeech tts;
    private static volatile boolean ready;
    public static final class SpeechBridge {
        @android.webkit.JavascriptInterface public void speak(String text,String lang,float rate,float pitch){
            MAIN.post(()->{if(!ready||tts==null)return;
                tts.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
                if(tts.setLanguage(java.util.Locale.forLanguageTag(lang))<0)tts.setLanguage(java.util.Locale.US);
                tts.setSpeechRate(Math.max(0.5f,Math.min(2f,rate)));tts.setPitch(Math.max(0.5f,Math.min(2f,pitch)));
                android.os.Bundle params=new android.os.Bundle();
                params.putFloat(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_VOLUME,1.0f);
                tts.speak(text,android.speech.tts.TextToSpeech.QUEUE_FLUSH,params,"v29-call");
            });
        }
        @android.webkit.JavascriptInterface public void stop(){MAIN.post(()->{if(tts!=null)tts.stop();});}
        @android.webkit.JavascriptInterface public boolean ready(){return ready;}
        @android.webkit.JavascriptInterface public boolean isSpeaking(){return tts!=null && tts.isSpeaking();}
    }
    private static final SpeechBridge SPEECH=new SpeechBridge();
    private static final Runnable REFRESH=new Runnable(){
        @Override public void run(){
            Activity a=active.get();
            if(a==null||a.isFinishing()||a.isDestroyed())return;
            try {
                if(injection==null)injection=readScript(a);
                if(injection!=null){
                    WebView w=findWebView(a.getWindow().getDecorView());
                    if(w!=null){
                        String url=w.getUrl();
                        if(url!=null && (url.startsWith("https://72virgin.com/") ||
                                        url.equals("https://72virgin.com") ||
                                        url.startsWith("https://www.72virgin.com/"))){
                            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
                            if(registered.add(w)) {
                                w.addJavascriptInterface(SPEECH,"VirginCallSpeech");
                                // Never reload an active call or interrupt microphone recognition.
                            }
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
        if(tts==null)tts=new android.speech.tts.TextToSpeech(a.getApplicationContext(),status->{ready=status==android.speech.tts.TextToSpeech.SUCCESS;});
        active=new WeakReference<>(a);
        MAIN.removeCallbacks(REFRESH);
        MAIN.post(REFRESH);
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
