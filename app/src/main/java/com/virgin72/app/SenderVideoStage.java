package com.virgin72.app;

import android.content.Context;
import android.os.SystemClock;
import android.util.Base64;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** One temporary private copy of the current sender's picked video; only a confirmed message publishes it. */
final class SenderVideoStage {
    static final long VIDEO_LIMIT=24L<<20, IMAGE_LIMIT=768L<<10;
    static final int CHUNK=24<<10;
    private static final Pattern TOKEN=Pattern.compile("[A-Za-z0-9_-]{24}");
    private static final Pattern MSG=Pattern.compile("[1-9][0-9]{0,19}");
    private static final Pattern SEQ=Pattern.compile("[1-9][0-9]{0,8}");
    private static final Map<String,Pending> STAGES=new HashMap<>();
    private static final ThreadPoolExecutor WORKER=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),r->{
        Thread t=new Thread(r,"72VirginOwnVideo");t.setDaemon(true);return t;
    });
    static {WORKER.allowCoreThreadTimeOut(true);}
    private SenderVideoStage(){}
    interface Ack {void complete(String seq,boolean ok);}
    private static final class Lane {
        final File temp;final long size;final String mime;
        long written;boolean complete;
        Lane(File f,long s,String m){temp=f;size=s;mime=m;}
    }
    private static final class Pending {
        final String token,chat;
        final Map<String,Lane> files=new HashMap<>();
        final long until=SystemClock.elapsedRealtime()+330000L;
        String id;
        Pending(String token,String chat){this.token=token;this.chat=chat;}
        void clear(){for(Lane l:files.values())l.temp.delete();files.clear();}
    }
    static boolean isPacket(String data){
        return data!=null&&data.length()<=34500&&data.contains("\"senderStage\":");
    }
    static void receive(Context c,String owner,String expectedChat,JSONObject envelope,Ack reply){
        String seq=envelope.optString("senderStage");
        JSONObject key=envelope.optJSONObject("packet");
        if(!SEQ.matcher(seq).matches()||key==null)return;
        if(!OfflineOutbox.ownerOk(owner)||!OfflineOutbox.chatOk(expectedChat)||!expectedChat.equals(key.optString("chat"))){
            reply.complete(seq,false);return;
        }
        try{
            final Context context=c.getApplicationContext();
            WORKER.execute(()->{
                boolean ok=false;
                try{ok=handle(context,owner,expectedChat,key);}catch(Exception ignored){}
                reply.complete(seq,ok);
            });
        }catch(RuntimeException ex){reply.complete(seq,false);}
    }
    private static boolean handle(Context c,String owner,String chat,JSONObject p)throws IOException{
        if(!owner.equals(VoicePlayerStyler.outboxOwner(c)))return false;
        final String token=p.optString("token"),op=p.optString("op"),lane=p.optString("lane");
        if(!TOKEN.matcher(token).matches())return false;
        long now=SystemClock.elapsedRealtime();
        for(java.util.Iterator<Map.Entry<String,Pending>> i=STAGES.entrySet().iterator();i.hasNext();){
            Map.Entry<String,Pending> row=i.next();
            if(row.getValue().until<now||!row.getKey().equals(owner)){row.getValue().clear();i.remove();}
        }
        Pending entry=STAGES.get(owner);
        if(entry!=null&&(!entry.chat.equals(chat)||!entry.token.equals(token))){
            if(!"stageBind".equals(op)&&!("stageStart".equals(op)&&"video".equals(lane)))return false;
            entry.clear();STAGES.remove(owner);entry=null;
        }
        if("stageBind".equals(op)){
            final String id=p.optString("id"),url=p.optString("url"),poster=p.optString("poster");
            if(!MSG.matcher(id).matches()||!PlayedVideoArchive.senderSourceOk(url))return false;
            if(entry==null){entry=new Pending(token,chat);STAGES.put(owner,entry);}
            if(entry.id!=null)return false;
            entry.id=id;
            final Lane video=entry.files.get("video"), original=entry.files.get("canonicalPoster");
            boolean local=video!=null&&video.complete&&p.optBoolean("videoReady")&&
                PlayedVideoArchive.adoptSender(c,owner,chat,id,"video",video.mime,video.temp);
            if(original!=null&&original.complete)
                PlayedVideoArchive.adoptSender(c,owner,chat,id,"poster",original.mime,original.temp);
            if(video!=null){video.temp.delete();entry.files.remove("video");}
            if(original!=null&&original.complete){original.temp.delete();entry.files.remove("canonicalPoster");}
            if(PlayedVideoArchive.senderSourceOk(poster))PlayedVideoArchive.rememberSenderPoster(c,owner,chat,id,poster);
            if(!local)PlayedVideoArchive.remember(c,owner,chat,id,url);
            return true;
        }
        final boolean video="video".equals(lane),canonical="canonicalPoster".equals(lane),visible="visiblePoster".equals(lane);
        if(!video&&!canonical&&!visible)return false;
        if("stageStart".equals(op)){
            final long size=p.optLong("size",-1);
            final String mime=p.optString("mime");
            if(size<16||size>(video?VIDEO_LIMIT:IMAGE_LIMIT)||!mime.matches(video?"video/(mp4|webm|ogg)":"image/(jpeg|png|webp)"))return false;
            if(entry==null){
                if(!video&&!canonical)return false;
                entry=new Pending(token,chat);STAGES.put(owner,entry);
            }
            if(video&&entry.id!=null||visible&&entry.id==null||entry.files.containsKey(lane))return false;
            File dir=new File(c.getNoBackupFilesDir(),"sender-video-stage-v1");
            if(!dir.isDirectory()&&!dir.mkdirs())return false;
            File[] stale=dir.listFiles((d,n)->n.startsWith("p72-")&&n.endsWith(".part"));
            if(stale!=null)for(File f:stale)if(System.currentTimeMillis()-f.lastModified()>420000L)f.delete();
            entry.files.put(lane,new Lane(File.createTempFile("p72-",".part",dir),size,mime));
            return true;
        }
        if(entry==null)return false;
        Lane part=entry.files.get(lane);
        if(part==null||part.complete)return false;
        if("stageChunk".equals(op)){
            long at=p.optLong("offset",-1);
            if(at!=part.written)return false;
            String encoded=p.optString("data","");
            if(encoded.isEmpty()||encoded.length()>CHUNK*4/3+4)return false;
            byte[] bytes;
            try{bytes=Base64.decode(encoded,Base64.NO_WRAP);}catch(IllegalArgumentException ex){return false;}
            if(bytes.length==0||bytes.length>CHUNK||part.written+bytes.length>part.size)return false;
            try(FileOutputStream out=new FileOutputStream(part.temp,true)){
                out.write(bytes);
                if(part.written+bytes.length==part.size)out.getFD().sync();
            }
            part.written+=bytes.length;
            return true;
        }
        if(!"stageEnd".equals(op)||part.written!=part.size||part.temp.length()!=part.size)return false;
        part.complete=true;
        if(visible||canonical&&entry.id!=null){
            boolean keep=PlayedVideoArchive.adoptSender(c,owner,chat,entry.id,canonical?"poster":"poster-visible",part.mime,part.temp);
            part.temp.delete();entry.files.remove(lane);
            return keep;
        }
        return true;
    }
}
