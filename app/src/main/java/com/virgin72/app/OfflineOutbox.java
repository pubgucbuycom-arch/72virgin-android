package com.virgin72.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Base64;
import android.util.Base64OutputStream;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Account-private, durable foreground outbox. Nothing is transmitted before a user queues it. */
final class OfflineOutbox {
    static final String ORIGIN="https://72virgin.com";
    private static final long MEDIA_LIMIT=5L*1024*1024, DOCUMENT_LIMIT=10L*1024*1024, ACCOUNT_LIMIT=64L*1024*1024;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final ExecutorService THUMBNAILS=Executors.newSingleThreadExecutor();
    private static volatile String foregroundOwner="";
    private static boolean running=false;
    private static long nextTry=0;
    private static String lastProbeOwner="";
    private static long lastProbeAt=0;
    private static boolean lastCapability=false,lastDocuments=false;
    private static final java.util.regex.Pattern KEY=java.util.regex.Pattern.compile("[0-9a-f-]{36}");
    private static final java.util.regex.Pattern CHAT=java.util.regex.Pattern.compile("[A-Za-z0-9_-]{1,100}");
    private OfflineOutbox(){}

    static boolean ownerOk(String owner){return owner!=null&&owner.matches("[a-f0-9]{64}");}
    static boolean chatOk(String chat){return chat!=null&&!"0".equals(chat)&&CHAT.matcher(chat).matches();}
    static boolean foreground(String owner){return ownerOk(owner)&&owner.equals(foregroundOwner);}
    static boolean accountMatches(Context ctx,String owner){
        return ownerOk(owner)&&owner.equals(VoicePlayerStyler.outboxOwner(ctx));
    }
    static void setForeground(String owner){ foregroundOwner=ownerOk(owner)?owner:""; }
    private static File folder(Context ctx,String owner)throws IOException{
        if(!ownerOk(owner))throw new IOException("Not signed in");
        File d=new File(ctx.getNoBackupFilesDir(),"outbox-v1-"+owner);
        if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Cannot save on this device");
        return d;
    }
    static File newVoiceTemp(Context ctx,String owner)throws IOException{return File.createTempFile("recording-",".m4a",folder(ctx,owner));}
    private static File entry(File d,String id){return new File(d,id+".json");}
    private static File blob(File d,String id){return new File(d,id+".blob");}
    private static File poster(File d,String id){return new File(d,id+".poster");}
    private static void deleteFiles(File d,String id){
        new AtomicFile(entry(d,id)).delete();
        new AtomicFile(blob(d,id)).delete();
        new AtomicFile(poster(d,id)).delete();
    }
    // Work outside the queue lock. One small frame per new video; no thumbnails are
    // recomputed while polling, scrolling, reconnecting, or uploading.
    private static void prepareMedia(Context context,String owner,File dir,String id,String kind,String mime){
        if(!"image".equals(kind)&&!"video".equals(kind))return;
        Context ctx=context.getApplicationContext();
        THUMBNAILS.execute(()->{
            int width=0,height=0;
            byte[] jpeg=null;
            File file=blob(dir,id);
            if(!file.isFile()||!accountMatches(ctx,owner))return;
            if("image".equals(kind)){
                try{
                    android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeFile(file.getPath(),opt);
                    width=opt.outWidth;height=opt.outHeight;
                    if("image/jpeg".equals(mime)){
                        android.media.ExifInterface exif=new android.media.ExifInterface(file.getPath());
                        int rot=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);
                        if(rot>=5&&rot<=8){int x=width;width=height;height=x;}
                    }
                }catch(Exception ignored){}
            }else{
                android.media.MediaMetadataRetriever r=null;
                android.graphics.Bitmap frame=null;
                try{
                    r=new android.media.MediaMetadataRetriever();
                    r.setDataSource(file.getPath());
                    width=Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    height=Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    String rotate=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    boolean rotated="90".equals(rotate)||"270".equals(rotate);
                    if(rotated){int x=width;width=height;height=x;}
                    if(android.os.Build.VERSION.SDK_INT>=27&&width>0&&height>0){
                        double scale=Math.min(1d,256d/Math.max(width,height));
                        int w=Math.max(1,(int)Math.round(width*scale)),h=Math.max(1,(int)Math.round(height*scale));
                        frame=r.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,w,h);
                        if(frame!=null){
                            if(rotated&&((width>height)!=(frame.getWidth()>frame.getHeight()))&&width!=height&&frame.getWidth()!=frame.getHeight()){
                                android.graphics.Matrix m=new android.graphics.Matrix();
                                m.postRotate("90".equals(rotate)?90f:270f);
                                android.graphics.Bitmap oriented=android.graphics.Bitmap.createBitmap(frame,0,0,frame.getWidth(),frame.getHeight(),m,true);
                                if(oriented!=frame){frame.recycle();frame=oriented;}
                            }
                            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                            if(frame.compress(android.graphics.Bitmap.CompressFormat.JPEG,75,buffer)&&buffer.size()<=48*1024)
                                jpeg=buffer.toByteArray();
                        }
                    }
                }catch(Exception ignored){}finally{
                    if(frame!=null)frame.recycle();
                    if(r!=null)try{r.release();}catch(Exception ignored){}
                }
            }
            if(width<1||height<1||width>32768||height>32768)return;
            synchronized(OfflineOutbox.class){
                try{
                    File f=entry(dir,id);
                    if(!f.isFile()||!file.isFile()||!accountMatches(ctx,owner))return;
                    JSONObject row=read(f);
                    if(jpeg!=null){
                        AtomicFile out=new AtomicFile(poster(dir,id));
                        FileOutputStream bytes=null;
                        try{bytes=out.startWrite();bytes.write(jpeg);out.finishWrite(bytes);row.put("mediaPoster",true);}
                        catch(IOException ex){if(bytes!=null)out.failWrite(bytes);}
                    }
                    row.put("mediaWidth",width).put("mediaHeight",height);save(f,row);
                }catch(Exception ignored){}
            }
        });
    }
    static synchronized android.webkit.WebResourceResponse localPoster(Context ctx,String owner,String chat,String id){
        if(!foreground(owner)||!accountMatches(ctx,owner)||!chatOk(chat)||id==null||!KEY.matcher(id).matches())return null;
        try{
            File d=folder(ctx,owner),f=poster(d,id);JSONObject j=read(entry(d,id));
            if(!chat.equals(j.optString("chat"))||!"video".equals(j.optString("kind"))||!f.isFile())return null;
            return new android.webkit.WebResourceResponse("image/jpeg",null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),new FileInputStream(f));
        }catch(Exception ex){return null;}
    }
    private static JSONObject read(File f)throws Exception{
        return new JSONObject(new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8));
    }
    private static void save(File f,JSONObject j)throws Exception{
        AtomicFile atom=new AtomicFile(f);FileOutputStream o=null;
        try{o=atom.startWrite();o.write(j.toString().getBytes(StandardCharsets.UTF_8));atom.finishWrite(o);}
        catch(Exception e){if(o!=null)atom.failWrite(o);throw e;}
    }
    private static List<JSONObject> entries(File d){
        ArrayList<JSONObject> all=new ArrayList<>();
        File[] files=d.listFiles((p,n)->n.endsWith(".json")&&KEY.matcher(n.substring(0,n.length()-5)).matches());
        if(files!=null)for(File f:files){
            try{JSONObject j=read(f);
                if(f.getName().equals(j.optString("id")+".json")&&(("accepted".equals(j.optString("state"))&&System.currentTimeMillis()-j.optLong("acked")>48L*3600*1000)||
                   ("draft".equals(j.optString("state"))&&System.currentTimeMillis()-j.optLong("created")>48L*3600*1000))){
                    deleteFiles(d,j.optString("id"));continue;
                }
                if(f.getName().equals(j.optString("id")+".json"))all.add(j);}catch(Exception ignored){}
        }
        all.sort((a,b)->{int c=Long.compare(a.optLong("created"),b.optLong("created"));return c!=0?c:a.optString("id").compareTo(b.optString("id"));});
        return all;
    }
    private static String cleanName(String raw,String fallback){
        String s=raw==null?"":raw.replaceAll("[\\p{Cntrl}/\\\\:\"]","_").trim();
        if(s.length()>125)s=s.substring(0,125);
        return s.isEmpty()?fallback:s;
    }
    static String kind(String mime){
        switch(mime==null?"":mime.toLowerCase(Locale.ROOT)){
            case "image/jpeg":case "image/png":case "image/gif":case "image/webp":return "image";
            case "video/mp4":case "video/webm":case "video/ogg":return "video";
            case "audio/mp4":case "audio/m4a":case "audio/aac":case "audio/mpeg":case "audio/ogg":case "audio/webm":case "audio/wav":return "voice";
            default:return "document";
        }
    }
    private static String cleanMime(String mime){
        return mime!=null&&mime.matches("[A-Za-z0-9.+-]{1,40}/[A-Za-z0-9.+-]{1,65}")?mime.toLowerCase(Locale.ROOT):"application/octet-stream";
    }
    static boolean permittedDocument(String name){
        return name!=null&&name.toLowerCase(Locale.ROOT).matches(".+\\.(?:pdf|txt|csv|doc|docx|xls|xlsx|ppt|pptx|rtf|zip|md|json)");
    }
    private static JSONObject make(String id,String chat,String kind,String label,String msg,String mime,long now,int seconds)throws Exception{
        return new JSONObject().put("id",id).put("chat",chat).put("kind",kind).put("name",label).put("text",msg)
          .put("mime",mime).put("created",now).put("duration",seconds).put("state","pending").put("detail","");
    }
    static synchronized void enqueueText(Context ctx,String owner,String chat,String text)throws Exception{
        if(!foreground(owner)||!chatOk(chat))throw new IOException("Open the chat again first");
        String body=text==null?"":text.trim();
        if(body.isEmpty()||body.length()>16000)throw new IOException("Enter between 1 and 16,000 characters");
        File d=folder(ctx,owner);
        if(entries(d).stream().filter(j->!"accepted".equals(j.optString("state"))).count()>=100)throw new IOException("Outbox is full");
        String id=UUID.randomUUID().toString();
        save(entry(d,id),make(id,chat,"text","",body,"text/plain",System.currentTimeMillis(),0));
    }
    static void enqueueUri(Context ctx,String owner,String chat,Uri uri,String name,String mime,String forceKind)throws Exception{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Select a file from Android Files");
        try(InputStream in=ctx.getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("Cannot read selected file");
            enqueueAttachment(ctx,owner,chat,in,name,mime,forceKind,0);
        }
    }
    static synchronized void enqueueAttachment(Context ctx,String owner,String chat,InputStream in,String rawName,String rawMime,String requested,int duration)throws Exception{
        if(!accountMatches(ctx,owner)||!chatOk(chat))throw new IOException("Open the chat again first");
        String mime=cleanMime(rawMime);
        if("application/octet-stream".equals(mime)&&rawName!=null){
            String file=rawName.toLowerCase(Locale.ROOT);
            if(file.endsWith(".jpg")||file.endsWith(".jpeg"))mime="image/jpeg";
            else if(file.endsWith(".png"))mime="image/png";
            else if(file.endsWith(".gif"))mime="image/gif";
            else if(file.endsWith(".webp"))mime="image/webp";
            else if(file.endsWith(".mp4"))mime="video/mp4";
            else if(file.endsWith(".webm"))mime="video/webm";
            else if(file.endsWith(".m4a")||file.endsWith(".aac"))mime="audio/mp4";
            else if(file.endsWith(".mp3"))mime="audio/mpeg";
            else if(file.endsWith(".ogg"))mime="audio/ogg";
            else if(file.endsWith(".wav"))mime="audio/wav";
        }
        String kind=kind(mime);
        boolean draft="draft".equals(requested);
        if(draft&&!"image".equals(kind)&&!"video".equals(kind))throw new IOException("Select a supported image or video");
        if("document".equals(requested))kind="document";
        String name=cleanName(rawName,"attachment");
        if("document".equals(kind)&&!permittedDocument(name))throw new IOException("This document type is not supported");
        File d=folder(ctx,owner);
        List<JSONObject> old=entries(d);
        if(old.stream().filter(j->!"accepted".equals(j.optString("state"))&&!"draft".equals(j.optString("state"))).count()>=100)throw new IOException("Outbox is full");
        File[] all=d.listFiles((f,n)->n.endsWith(".blob"));
        long used=0;if(all!=null)for(File f:all)used+=f.length();
        long limit=Math.min("document".equals(kind)?DOCUMENT_LIMIT:MEDIA_LIMIT,ACCOUNT_LIMIT-used);
        if(limit<=0)throw new IOException("Outbox storage is full");
        String id=UUID.randomUUID().toString();File finalFile=blob(d,id);
        AtomicFile bytes=new AtomicFile(finalFile);FileOutputStream o=null;
        try{
            o=bytes.startWrite();byte[] buffer=new byte[32768];int n;long total=0;
            while((n=in.read(buffer))!=-1){total+=n;if(total>limit)throw new IOException("File exceeds the offline attachment limit");o.write(buffer,0,n);}
            if(total==0)throw new IOException("Selected file is empty");
            bytes.finishWrite(o);o=null;
            if(!accountMatches(ctx,owner))throw new IOException("Account changed");
            JSONObject j=make(id,chat,kind,name,"",mime,System.currentTimeMillis(),Math.max(0,duration)).put("size",total);
            if(draft){
                j.put("state","draft");
                for(JSONObject previous:old)if(chat.equals(previous.optString("chat"))&&"draft".equals(previous.optString("state"))){
                    deleteFiles(d,previous.optString("id"));
                }
            }
            save(entry(d,id),j);
            prepareMedia(ctx,owner,d,id,kind,mime);
        }catch(Exception e){if(o!=null)bytes.failWrite(o);bytes.delete();throw e;}
    }
    static synchronized boolean hasDraft(Context ctx,String owner,String chat){
        if(!ownerOk(owner)||!chatOk(chat))return false;
        try{return entries(folder(ctx,owner)).stream().anyMatch(j->chat.equals(j.optString("chat"))&&"draft".equals(j.optString("state")));}
        catch(Exception e){return false;}
    }
    static synchronized String preview(Context ctx,String owner,String chat){
        JSONArray out=new JSONArray();
        if(!foreground(owner)||!chatOk(chat))return "[]";
        try{
            File directory=folder(ctx,owner);
            for(JSONObject j:entries(directory)){
                if(!chat.equals(j.optString("chat")))continue;
                String kind=j.optString("kind"),id=j.optString("id");
                boolean mediaAvailable=false;
                if(("image".equals(kind)||"video".equals(kind))&&"accepted".equals(j.optString("state"))&&KEY.matcher(id).matches()){
                    File local=blob(directory,id);mediaAvailable=local.isFile()&&local.length()>0;
                }
                JSONObject p=new JSONObject().put("id",j.optString("id")).put("state",j.optString("state"))
                  .put("kind",j.optString("kind")).put("name",j.optString("name")).put("text",j.optString("text"))
                  .put("detail",j.optString("detail")).put("duration",j.optInt("duration"))
                  .put("size",j.optLong("size")).put("created",j.optLong("created"))
                  .put("serverId",j.optString("serverId")).put("serverMedia",j.optString("serverMedia"))
                  .put("serverPoster",j.optString("serverPoster")).put("mediaWidth",j.optInt("mediaWidth"))
                  .put("mediaHeight",j.optInt("mediaHeight")).put("mediaPoster",j.optBoolean("mediaPoster")).put("mediaAvailable",mediaAvailable);
                out.put(p);
            }
        }catch(Exception ignored){}
        return out.toString();
    }
    static synchronized String submitDraft(Context ctx,String owner,String chat,String id,String caption){
        if(!foreground(owner)||!chatOk(chat)||id==null||!KEY.matcher(id).matches())return "Open the chat again first";
        try{
            File d=folder(ctx,owner),f=entry(d,id);JSONObject j=read(f);
            if(!chat.equals(j.optString("chat"))||!"draft".equals(j.optString("state"))||!blob(d,id).isFile())return "Select the file again";
            if(caption==null||caption.length()>16000)return "Caption is too long";
            if(entries(d).stream().filter(x->!"accepted".equals(x.optString("state"))&&!"draft".equals(x.optString("state"))).count()>=100)return "Outbox is full";
            j.put("state","pending").put("text",caption).put("created",System.currentTimeMillis());save(f,j);return "";
        }catch(Exception e){return "Could not save the selected file";}
    }
    static synchronized android.webkit.WebResourceResponse queuedPhoto(Context c,String owner,String chat,String ref){
        if(!foreground(owner)||!accountMatches(c,owner)||!chatOk(chat)||ref==null)return null;
        try{
            File d=folder(c,owner);
            if(KEY.matcher(ref).matches()){
                JSONObject j=read(entry(d,ref));
                return chat.equals(j.optString("chat"))&&"image".equals(j.optString("kind"))?localMedia(c,owner,chat,ref,null):null;
            }
            if(!ref.matches("[1-9][0-9]{0,19}"))return null;
            for(JSONObject j:entries(d)){
                if(chat.equals(j.optString("chat"))&&"image".equals(j.optString("kind"))&&"accepted".equals(j.optString("state"))&&ref.equals(j.optString("serverId")))
                    return localMedia(c,owner,chat,j.optString("id"),null);
            }
        }catch(Exception ignored){}
        return null;
    }
    static synchronized android.webkit.WebResourceResponse localMedia(Context ctx,String owner,String chat,String id,String range){
        if(!foreground(owner)||!accountMatches(ctx,owner)||!chatOk(chat)||id==null||!KEY.matcher(id).matches())return null;
        try{
            File d=folder(ctx,owner),file=blob(d,id);JSONObject j=read(entry(d,id));
            String mime=j.optString("mime");
            if(!chat.equals(j.optString("chat"))||"document".equals(kind(mime))||!file.isFile())return null;
            long length=file.length(),start=0,end=length-1;
            boolean partial=range!=null&&range.matches("bytes=[0-9]+-[0-9]*");
            if(partial){
                String[] parts=range.substring(6).split("-", -1);
                start=Long.parseLong(parts[0]);
                if(!parts[1].isEmpty())end=Math.min(end,Long.parseLong(parts[1]));
                if(start>end)return new android.webkit.WebResourceResponse(mime,null,416,"Range Not Satisfiable",
                    Collections.singletonMap("Content-Range","bytes */"+length),null);
            }
            FileInputStream in=new FileInputStream(file);
            try{in.getChannel().position(start);}catch(IOException ex){in.close();throw ex;}
            final long count=end-start+1;
            InputStream data=new FilterInputStream(in){
                long remaining=count;
                @Override public int read()throws IOException{if(remaining<=0)return -1;int n=super.read();if(n>=0)remaining--;return n;}
                @Override public int read(byte[] b,int off,int len)throws IOException{
                    if(remaining<=0)return -1;int n=super.read(b,off,(int)Math.min(remaining,len));if(n>0)remaining-=n;return n;
                }
                @Override public long skip(long n)throws IOException{long k=super.skip(Math.min(remaining,n));remaining-=k;return k;}
                @Override public int available()throws IOException{return (int)Math.min(remaining,super.available());}
            };
            Map<String,String> h=new HashMap<>();
            h.put("Content-Length",String.valueOf(count));h.put("Accept-Ranges","bytes");h.put("Cache-Control","no-store");
            if(partial)h.put("Content-Range","bytes "+start+"-"+end+"/"+length);
            return new android.webkit.WebResourceResponse(mime,null,partial?206:200,partial?"Partial Content":"OK",h,data);
        }catch(Exception ex){return null;}
    }
    static synchronized boolean cancel(Context ctx,String owner,String chat,String id){
        if(!foreground(owner)||!chatOk(chat)||id==null||!KEY.matcher(id).matches())return false;
        try{
            File d=folder(ctx,owner);File f=entry(d,id);JSONObject j=read(f);
            if(!chat.equals(j.optString("chat"))||Arrays.asList("sending","accepted").contains(j.optString("state")))return false;
            deleteFiles(d,id);return true;
        }catch(Exception e){return false;}
    }
    static synchronized boolean retry(Context ctx,String owner,String chat,String id){
        if(!foreground(owner)||!chatOk(chat)||id==null||!KEY.matcher(id).matches())return false;
        try{
            File d=folder(ctx,owner);File f=entry(d,id);JSONObject j=read(f);
            if(!chat.equals(j.optString("chat"))||!"check".equals(j.optString("state")))return false;
            j.put("state","pending").put("detail","");
            save(f,j);return true;
        }catch(Exception e){return false;}
    }
    private static final class Retryable extends IOException{Retryable(String s){super(s);}}
    private static HttpsURLConnection connect(String suffix,String cookie)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(ORIGIN+suffix).openConnection();
        c.setConnectTimeout(7000);c.setReadTimeout(12000);c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept","application/json");c.setRequestProperty("Cookie",cookie);
        c.setUseCaches(false);return c;
    }
    private static JSONObject result(HttpsURLConnection con)throws Exception{
        int status=con.getResponseCode();
        if(status==401||status==403||status==429)throw new Retryable("Waiting for sign-in or server");
        if(status>=300&&status<400)throw new Retryable("Waiting for sign-in");
        if(status==413)return new JSONObject().put("success",false).put("message","Server attachment limit exceeded");
        if(status>=500)throw new IOException("Temporary server failure");
        if(status<200||status>=300)return new JSONObject().put("success",false).put("message","Server rejected the request");
        try(InputStream in=con.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(bytes.size()+n>524288)throw new IOException("Response too large");bytes.write(buf,0,n);}
            return new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
        }
    }
    private static boolean capability(String owner,String cookie)throws Exception{
        long now=System.currentTimeMillis();
        if(owner.equals(lastProbeOwner)&&now-lastProbeAt<45000)return lastCapability;
        HttpsURLConnection c=connect("/api?offline_outbox_v1=1",cookie);
        try{
            if(c.getResponseCode()==200){
                try{JSONObject flags=result(c);lastCapability=flags.optBoolean("offline_outbox_v1",false);lastDocuments=flags.optBoolean("documents",false);}
                catch(JSONException unused){lastCapability=false;lastDocuments=false;}
            } else if(c.getResponseCode()==404){lastCapability=false;lastDocuments=false;}
            else if(c.getResponseCode()==401||c.getResponseCode()==403)throw new Retryable("Waiting for sign-in");
            else if(c.getResponseCode()>=500)throw new IOException("Server unavailable");
            else {lastCapability=false;lastDocuments=false;}
            lastProbeOwner=owner;lastProbeAt=now;return lastCapability;
        }finally{c.disconnect();}
    }
    private static void out(OutputStream o,String s)throws IOException{o.write(s.getBytes(StandardCharsets.UTF_8));}
    private static void field(OutputStream o,String boundary,String key,String value)throws IOException{
        out(o,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+key+"\"\r\n\r\n"+value+"\r\n");
    }
    private static void copy(InputStream in,OutputStream out)throws IOException{
        byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
    }
    private static JSONObject send(File d,JSONObject j,String cookie,String owner,Context ctx,boolean upgraded,boolean[] attempting)throws Exception{
        HttpsURLConnection con=connect("/api?ajax_send=1",cookie);
        String boundary="p72Offline"+UUID.randomUUID().toString().replace("-","");
        con.setRequestMethod("POST");con.setDoOutput(true);con.setRequestProperty("Origin",ORIGIN);
        // Buffered/fixed-length body avoids shared-host PHP not parsing chunked multipart POST.
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        field(body,boundary,"ajax_send","1");field(body,boundary,"receiver_id",j.getString("chat"));field(body,boundary,"message",j.optString("text"));
        field(body,boundary,"offline_outbox_id",j.getString("id"));
        String kind=j.getString("kind"),mime=j.optString("mime");
        if(!"text".equals(kind)){
            File file=blob(d,j.getString("id"));
            if(!file.isFile())return new JSONObject().put("success",false).put("message","Attachment is missing");
            String name=cleanName(j.optString("name"),"attachment");
            if("document".equals(kind)&&upgraded){
                String ascii=name.replaceAll("[^A-Za-z0-9._ -]","_");
                out(body,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"offline_document\"; filename=\""+ascii+"\"\r\nContent-Type: application/octet-stream\r\n\r\n");
                try(InputStream in=new FileInputStream(file)){copy(in,body);}out(body,"\r\n");
                field(body,boundary,"offline_document_name",name);
            }else{
                field(body,boundary,kind+"_name",name);
                if("voice".equals(kind)){
                    field(body,boundary,"voice_duration",String.valueOf(j.optInt("duration")));
                    field(body,boundary,"voice_mime",mime);
                }
                out(body,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+kind+"_data\"\r\n\r\ndata:"+mime+";base64,");
                try(InputStream in=new FileInputStream(file);Base64OutputStream enc=new Base64OutputStream(body,Base64.NO_WRAP|Base64.NO_CLOSE)){copy(in,enc);}
                out(body,"\r\n");
            }
        }
        out(body,"--"+boundary+"--\r\n");
        con.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
        con.setFixedLengthStreamingMode(body.size());
        try{
            if(!foreground(owner)||!accountMatches(ctx,owner))throw new Retryable("App is not open or account changed");
            con.connect();
            if(!foreground(owner)||!accountMatches(ctx,owner))throw new Retryable("App is not open or account changed");
            attempting[0]=true;
            try(OutputStream out=con.getOutputStream()){body.writeTo(out);}
            return result(con);
        }finally{con.disconnect();}
    }
    static void flush(Context context,String owner,String cookie,Runnable changed){
        if(!foreground(owner)||cookie==null||cookie.isEmpty()||running||System.currentTimeMillis()<nextTry)return;
        final Context ctx=context.getApplicationContext();running=true;
        WORKER.execute(()->{
            boolean refresh=false;
            try{refresh=flushOne(ctx,owner,cookie);}catch(Exception ignored){}
            final boolean updated=refresh;
            MAIN.post(()->{running=false;nextTry=System.currentTimeMillis()+(updated?750:4500);if(updated&&changed!=null&&foreground(owner))changed.run();});
        });
    }
    private static boolean flushOne(Context ctx,String owner,String cookie)throws Exception{
        File d=folder(ctx,owner);
        List<JSONObject> list;
        synchronized(OfflineOutbox.class){list=entries(d);}
        if(list.isEmpty()||!foreground(owner)||!accountMatches(ctx,owner))return false;
        boolean hasPending=false;
        for(JSONObject j:list)if(Arrays.asList("pending","sending","server").contains(j.optString("state"))){hasPending=true;break;}
        if(!hasPending)return false;
        // The production chat endpoint already accepts text, image, video and voice.
        // Do not gate them on the optional (undeployed) documents/idempotency endpoint.
        boolean upgraded=false;
        java.util.HashSet<String> stoppedChats=new java.util.HashSet<>();
        for(JSONObject item:list){
            String id=item.optString("id"),chat=item.optString("chat");
            if(!KEY.matcher(id).matches()||!chatOk(chat)||Arrays.asList("draft","accepted").contains(item.optString("state"))||!stoppedChats.add(chat))continue;
            File f=entry(d,id);
            JSONObject j;
            synchronized(OfflineOutbox.class){
                if(!f.isFile())continue;
                j=read(f);String state=j.optString("state");
                if(Arrays.asList("check","failed","draft","accepted").contains(state))continue;
                if("sending".equals(state)&&!upgraded){
                    j.put("state","check").put("detail","Check the chat before retrying. It may already have sent.");save(f,j);continue;
                }
                if("document".equals(j.optString("kind"))&&(!upgraded||!lastDocuments)){
                    if(!"server".equals(state)){j.put("state","server").put("detail","Waiting for the site document-send update");save(f,j);}continue;
                }
                if(!foreground(owner))return false;
                j.put("state","sending").put("detail","");save(f,j);
            }
            boolean[] attempting={false};
            try{
                JSONObject response=send(d,j,cookie,owner,ctx,upgraded,attempting);
                synchronized(OfflineOutbox.class){
                    j=read(f); // Merge dimensions/poster computed during the upload.
                    String serverId=response.optString("msg_id","");
                    if(response.optBoolean("success")&&chatOk(serverId)){
                        String type=j.optString("kind");
                        String url=response.optString(type+"_url","");
                        if(url.startsWith("uploads/"))url="/"+url;
                        if(!url.matches("/uploads/[A-Za-z0-9_./-]{1,350}")||url.contains(".."))url="";
                        if(!"text".equals(type)&&url.isEmpty()){
                            j.put("state","check").put("detail","The server did not confirm the attachment. Check the chat before trying again.");
                            save(f,j);return false;
                        }
                        if("video".equals(type)){
                            String thumb=response.optString("video_thumbnail",response.optString("video_thumbnail_url",""));
                            if(thumb.startsWith("uploads/"))thumb="/"+thumb;
                            if(thumb.matches("/uploads/[A-Za-z0-9_./-]{1,350}")&&!thumb.contains(".."))j.put("serverPoster",thumb);
                        }
                        j.put("state","accepted").put("serverId",serverId).put("serverMedia",url)
                          .put("acked",System.currentTimeMillis()).put("detail","");
                        save(f,j);return true;
                    }
                    j.put("state","failed").put("detail",response.optString("message","Server rejected this message"));save(f,j);
                }
            }catch(Exception e){
                synchronized(OfflineOutbox.class){
                    j=read(f);
                    boolean uncertain=attempting[0]&&!upgraded&&!(e instanceof Retryable);
                    j.put("state",uncertain?"check":"pending").put("detail",uncertain?"Check the chat before retrying. It may already have sent.":"Waiting to reconnect");
                    save(f,j);
                }
            }
            return false;
        }
        return false;
    }
}

