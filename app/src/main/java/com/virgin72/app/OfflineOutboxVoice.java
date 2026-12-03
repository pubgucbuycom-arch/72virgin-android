package com.virgin72.app;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;

/** Microphone use starts only on a deliberate microphone-button tap. */
final class OfflineOutboxVoice {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static MediaRecorder recorder;
    private static File temp;
    private static String owner,chat;
    private static volatile long began;
    private static volatile boolean recording=false;
    private static final long MAX_MS=120000;
    private static final Runnable MAX=()->cancel();
    static boolean active(){return recording;}
    static long seconds(){return recording?Math.max(0,(SystemClock.elapsedRealtime()-began)/1000):0;}
    static void toggle(Activity a,String expectedOwner,String expectedChat){
        if(!OfflineOutbox.foreground(expectedOwner)||!OfflineOutbox.chatOk(expectedChat))return;
        if(recorder!=null){
            if(expectedOwner.equals(owner)&&expectedChat.equals(chat))finish(a);
            else cancel();
            return;
        }
        if(android.os.Build.VERSION.SDK_INT>=23&&a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},8102);
            Toast.makeText(a,"Allow microphone access, then tap the mic again",Toast.LENGTH_LONG).show();
            return;
        }
        try{
            temp=OfflineOutbox.newVoiceTemp(a,expectedOwner);
            MediaRecorder r=new MediaRecorder();recorder=r;
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioEncodingBitRate(48000);r.setAudioSamplingRate(24000);
            r.setOutputFile(temp.getAbsolutePath());r.prepare();r.start();
            owner=expectedOwner;chat=expectedChat;began=SystemClock.elapsedRealtime();recording=true;
            MAIN.postDelayed(MAX,MAX_MS);
        }catch(Exception e){cancel();Toast.makeText(a,"Microphone could not start",Toast.LENGTH_SHORT).show();}
    }
    static void finish(Activity a){
        if(recorder==null)return;
        MAIN.removeCallbacks(MAX);
        MediaRecorder r=recorder;File file=temp;String o=owner,k=chat;
        long ms=SystemClock.elapsedRealtime()-began;
        recorder=null;temp=null;owner=null;chat=null;recording=false;
        try{r.stop();}catch(Exception ignored){}finally{r.release();}
        if(file==null)return;
        if(ms<700||file.length()<200){file.delete();Toast.makeText(a,"Recording too short",Toast.LENGTH_SHORT).show();return;}
        new Thread(()->{
            try(FileInputStream in=new FileInputStream(file)){
                OfflineOutbox.enqueueAttachment(a,o,k,in,"voice-message.m4a","audio/mp4","voice",(int)Math.max(1,ms/1000));
            }catch(Exception e){a.runOnUiThread(()->Toast.makeText(a,"Voice message could not be queued",Toast.LENGTH_SHORT).show());}
            finally{file.delete();}
        },"72-offline-voice").start();
    }
    static void cancel(){
        MAIN.removeCallbacks(MAX);
        MediaRecorder r=recorder;File f=temp;
        recorder=null;temp=null;owner=null;chat=null;recording=false;
        if(r!=null){try{r.stop();}catch(Exception ignored){}finally{r.release();}}
        if(f!=null)f.delete();
    }
}

