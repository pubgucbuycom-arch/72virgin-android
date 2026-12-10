package com.virgin72.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import android.webkit.WebResourceResponse;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

/** Account-scoped copy of watched videos and explicitly opened received media. */
final class PlayedVideoArchive {
    private static final long LIMIT=24L<<20, STORAGE=96L<<20;
    private static final Object LOCK=new Object();
    private static final Pattern ID=Pattern.compile("[A-Za-z0-9_-]{1,100}");
    private static final Pattern URL_RULE=Pattern.compile("https://(?:www\\.)?72virgin\\.com(?::443)?(/uploads/[A-Za-z0-9_./-]{1,512})");
    private static final Pattern RANGE=Pattern.compile("bytes=([0-9]{0,19})-([0-9]{0,19})",Pattern.CASE_INSENSITIVE);
    private static final String[] VIDEO_TYPES={"video/mp4","video/webm","video/ogg"};
    private static final String[] IMAGE_TYPES={"image/jpeg","image/png","image/gif","image/webp"};
    private static final String[] AUDIO_TYPES={"audio/webm","audio/ogg","audio/mp4","audio/mpeg","audio/wav"};
    private static final String[] EXT={"mp4","webm","ogg","jpg","png","gif","webp","webm","ogg","m4a","mp3","wav"};
    private static int firstType(String kind){return "video".equals(kind)?0:("audio".equals(kind)?7:3);}
    private static int afterType(String kind){return "video".equals(kind)?3:("audio".equals(kind)?EXT.length:7);}
    private static boolean privateAudio(String kind){return "audio".equals(kind);}
    private static final Map<String,Job> RUNNING=new HashMap<>();
    private static final LinkedHashMap<String,Job> STATUS=new LinkedHashMap<>();
    private static final LinkedHashMap<String,Long> BACKOFF=new LinkedHashMap<>();
    private static final Executor WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"72VirginMedia");t.setDaemon(true);return t;});
    private PlayedVideoArchive(){}
    private static final class Job {
        final String key;
        volatile boolean gallery;
        volatile int percent=-1;
        volatile String state="downloading",path="";
        Job(String k,boolean g){key=k;gallery=g;}
    }

    private static boolean scope(Context c,String owner,String chat,String id){
        if(c==null||owner==null||!owner.matches("[a-f0-9]{64}")||chat==null||id==null||!ID.matcher(chat).matches()||"0".equals(chat)||!ID.matcher(id).matches())return false;
        try{return owner.equals(VoicePlayerStyler.outboxOwner(c));}catch(RuntimeException ex){return false;}
    }
    private static URL destination(String raw){
        if(raw==null||raw.length()>560)return null;
        Matcher m=URL_RULE.matcher(raw);
        if(!m.matches())return null;
        for(String piece:m.group(1).substring(1).split("/",-1))
            if(piece.isEmpty()||".".equals(piece)||"..".equals(piece))return null;
        try{return new URL(raw);}catch(Exception ex){return null;}
    }
    private static String key(String chat,String id,String kind){
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest((chat+"\n"+id+"\n"+kind).getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder(64);
            for(byte b:hash){out.append(Character.forDigit((b>>>4)&15,16));out.append(Character.forDigit(b&15,16));}
            return out.toString();
        }catch(Exception ex){throw new IllegalStateException(ex);}
    }
    private static File folder(Context c,String owner){return new File(c.getNoBackupFilesDir(),"played-media-v1-"+owner);}
    private static File find(File dir,String key,String kind){
        for(int i=firstType(kind);i<afterType(kind);i++){
            File f=new File(dir,key+"."+EXT[i]);long size=f.length();
            if(size>0&&size<=LIMIT&&f.isFile())return f;
        }
        return null;
    }
    private static String mime(int i){return i<3?VIDEO_TYPES[i]:(i<7?IMAGE_TYPES[i-3]:AUDIO_TYPES[i-7]);}
    private static int type(String kind,String contentType,URL url){
        String got=contentType==null?"":contentType.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
        String path=url.getPath().toLowerCase(Locale.ROOT);
        for(int i=firstType(kind);i<afterType(kind);i++){
            if(mime(i).equals(got))return i;
            if(privateAudio(kind)&&path.endsWith("."+EXT[i])&&
                ((i==7&&"video/webm".equals(got))||(i==8&&"application/ogg".equals(got))||
                 (i==9&&("video/mp4".equals(got)||"audio/x-m4a".equals(got)))||
                 (i==11&&("audio/x-wav".equals(got)||"audio/wave".equals(got)))))return i;
            if((got.isEmpty()||"application/octet-stream".equals(got))&&
               (path.endsWith("."+EXT[i])||(i==3&&path.endsWith(".jpeg"))))return i;
        }
        return -1;
    }
    private static boolean signature(int type,byte[] b){
        switch(type){
            case 0:for(int i=4;i<=12;i++)if(b[i]=='f'&&b[i+1]=='t'&&b[i+2]=='y'&&b[i+3]=='p')return true;return false;
            case 1:return (b[0]&255)==0x1a&&(b[1]&255)==0x45&&(b[2]&255)==0xdf&&(b[3]&255)==0xa3;
            case 2:return b[0]=='O'&&b[1]=='g'&&b[2]=='g'&&b[3]=='S';
            case 3:return (b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255;
            case 4:return (b[0]&255)==137&&b[1]=='P'&&b[2]=='N'&&b[3]=='G';
            case 5:return b[0]=='G'&&b[1]=='I'&&b[2]=='F';
            case 6:return b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P';
            case 7:return signature(1,b);
            case 8:return signature(2,b);
            case 9:return signature(0,b);
            case 10:return (b[0]=='I'&&b[1]=='D'&&b[2]=='3')||((b[0]&255)==255&&(b[1]&224)==224);
            case 11:return b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='A'&&b[10]=='V'&&b[11]=='E';
            default:return false;
        }
    }
    static boolean senderSourceOk(String raw){return destination(raw)!=null;}
    static void rememberSenderPoster(Context c,String owner,String chat,String id,String raw){request(c,owner,chat,id,"poster",raw,false);}
    private static boolean privatePoster(String kind){return "poster".equals(kind)||"poster-visible".equals(kind);}
    static boolean adoptSender(Context c,String owner,String chat,String id,String kind,String mime,File staged){
        final long bytes=staged==null?0:staged.length();
        if(bytes<16||bytes>("video".equals(kind)?LIMIT:2L<<20)||!scope(c,owner,chat,id)||
           (!"video".equals(kind)&&!privatePoster(kind)))return false;
        final String family="video".equals(kind)?"video":"image";
        int type=-1;
        for(int i=firstType(family);i<afterType(family);i++)if(mime(i).equals(mime)){type=i;break;}
        if(type<0)return false;
        try(DataInputStream in=new DataInputStream(new FileInputStream(staged))){
            byte[] head=new byte[16];in.readFully(head);if(!signature(type,head))return false;
        }catch(IOException ex){return false;}
        File dir=folder(c,owner);
        if(!dir.isDirectory()&&!dir.mkdirs())return false;
        final String k=key(chat,id,kind);
        synchronized(LOCK){
            if(!scope(c,owner,chat,id))return false;
            if(find(dir,k,kind)!=null)return true;
            File[] files=dir.listFiles((d,n)->n.matches("[a-f0-9]{64}[.](?:mp4|webm|ogg|jpg|png|gif|webp|m4a|mp3|wav)"));
            if(files==null)return false;
            long used=0;for(File f:files)used+=f.length();
            Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
            for(File f:files){if(used+bytes<=STORAGE)break;long n=f.length();if(f.delete())used-=n;}
            return used+bytes<=STORAGE&&staged.renameTo(new File(dir,k+"."+EXT[type]));
        }
    }
    static void remember(Context c,String owner,String chat,String id,String url){remember(c,owner,chat,id,"video",url);}
    static void remember(Context c,String owner,String chat,String id,String kind,String url){request(c,owner,chat,id,kind,url,false);}
    static void tapped(Context c,String owner,String chat,String id,String kind,String url){request(c,owner,chat,id,kind,url,true);}
    private static void request(Context c,String owner,String chat,String id,String kind,String raw,boolean gallery){
        URL dest=destination(raw);
        if(dest==null||!scope(c,owner,chat,id)||(!"image".equals(kind)&&!"video".equals(kind)&&!((privateAudio(kind)||"poster".equals(kind))&&!gallery)))return;
        if(privateAudio(kind)&&!dest.getPath().matches("(?i)/uploads/voice_[a-z0-9_-]{1,120}\\.(?:webm|ogg|m4a|mp3|wav)"))return;
        final Context ctx=c.getApplicationContext();
        String k=key(chat,id,kind), token=owner+k;File dir=folder(ctx,owner);
        Job j;
        synchronized(LOCK){
            Job current=RUNNING.get(token);
            if(current!=null){if(gallery)current.gallery=true;return;}
            File cached=find(dir,k,kind);
            if(!gallery&&cached!=null)return;
            if(RUNNING.size()>=12){
                if(gallery){Job busy=new Job(k,true);busy.state="busy";STATUS.put(token,busy);trim(STATUS,120);}
                return;
            }
            Long again=BACKOFF.get(token);
            if(!gallery&&again!=null&&again>SystemClock.elapsedRealtime())return;
            j=new Job(k,gallery);
            RUNNING.put(token,j);STATUS.put(token,j);
            trim(STATUS,120);
        }
        WORKER.execute(()->{
            File saved=null;
            try{
                synchronized(LOCK){saved=find(dir,k,kind);}
                if(saved==null)saved=download(ctx,owner,chat,id,kind,dir,dest,j);
                if(saved==null){if("downloading".equals(j.state))j.state="not_saved";return;}
                j.percent=100;
                // A tap can join an in-flight watched-video fetch; export the same private bytes once.
                synchronized(LOCK){if(!j.gallery){j.state="ready";RUNNING.remove(token);return;}}
                j.state="saving";
                boolean exported=export(ctx,owner,chat,id,kind,saved,k,dest);
                if(exported)j.path=linkedGalleryPath(ctx,owner,k);
                j.state=exported?"saved":"gallery_unavailable";
            }catch(Exception ex){j.state=saved==null?"not_saved":"gallery_unavailable";}
            finally{synchronized(LOCK){
                if(RUNNING.get(token)==j)RUNNING.remove(token);
                if(saved==null){BACKOFF.put(token,SystemClock.elapsedRealtime()+180000L);trim(BACKOFF,120);}
            }}
        });
    }
    private static <V> void trim(LinkedHashMap<String,V> map,int max){while(map.size()>max)map.remove(map.keySet().iterator().next());}
    static String statuses(Context ctx,String owner,String chat,JSONArray items){
        JSONArray out=new JSONArray();
        if(items==null||!scope(ctx,owner,chat,"status"))return out.toString();
        synchronized(LOCK){
            for(int i=0;i<Math.min(items.length(),40);i++){
                JSONObject v=items.optJSONObject(i);if(v==null)continue;
                String id=v.optString("id"),kind=v.optString("kind");
                if(!ID.matcher(id).matches()||(!"image".equals(kind)&&!"video".equals(kind)))continue;
                Job j=STATUS.get(owner+key(chat,id,kind));
                if(j!=null)try{
                    out.put(new JSONObject().put("id",id).put("kind",kind).put("state",j.state).put("percent",j.percent).put("path",j.path));
                }catch(JSONException ignored){}
            }
        }
        return out.toString();
    }
    private static File download(Context c,String owner,String chat,String id,String kind,File dir,URL url,Job j)throws IOException{
        if(!scope(c,owner,chat,id))return null;
        String cookie=CookieManager.getInstance().getCookie(url.toString());
        if(cookie==null||cookie.trim().isEmpty()||!scope(c,owner,chat,id))return null;
        HttpsURLConnection h=(HttpsURLConnection)url.openConnection();
        File temp=null;
        final long maxBytes=privatePoster(kind)?2L<<20:(privateAudio(kind)?12L<<20:LIMIT);
        try{
            h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setConnectTimeout(6500);h.setReadTimeout(9000);
            h.setRequestProperty("Cookie",cookie);h.setRequestProperty("Accept-Encoding","identity");
            if(!scope(c,owner,chat,id)||h.getResponseCode()!=200)return null;
            int type=type(kind,h.getContentType(),url);
            String encoding=h.getContentEncoding();
            if(type<0||(encoding!=null&&!"identity".equalsIgnoreCase(encoding)))return null;
            long total=-1;String length=h.getHeaderField("Content-Length");
            if(length!=null){try{total=Long.parseLong(length);}catch(NumberFormatException ex){return null;}}
            if(total>maxBytes){j.state="too_large";return null;}
            if(total>=0&&total<16)return null;
            if(!dir.isDirectory()&&!dir.mkdirs())return null;
            File[] stale=dir.listFiles((d,n)->n.startsWith("incoming-")&&n.endsWith(".part"));
            if(stale!=null)for(File f:stale)f.delete();
            long until=SystemClock.elapsedRealtime()+45000L,count=0;
            try(InputStream in=new BufferedInputStream(h.getInputStream())){
                byte[] prefix=new byte[16];int at=0;
                while(at<prefix.length){int n=in.read(prefix,at,prefix.length-at);if(n<0)return null;at+=n;}
                if(!signature(type,prefix))return null;
                temp=File.createTempFile("incoming-",".part",dir);
                try(FileOutputStream out=new FileOutputStream(temp)){
                    out.write(prefix);count=prefix.length;byte[] buf=new byte[32768];int n;
                    while((n=in.read(buf))!=-1){
                        if(SystemClock.elapsedRealtime()>until)return null;
                        if(count+n>maxBytes){j.state="too_large";return null;}
                        out.write(buf,0,n);count+=n;
                        if(total>0)j.percent=(int)Math.min(99,count*100L/total);
                    }
                    out.getFD().sync();
                }
            }
            if((total>=0&&count!=total)||!scope(c,owner,chat,id))return null;
            synchronized(LOCK){
                if(!scope(c,owner,chat,id))return null;
                File old=find(dir,j.key,kind);if(old!=null)return old;
                File[] files=dir.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.(?:mp4|webm|ogg|jpg|png|gif|webp|m4a|mp3|wav)"));
                if(files==null)return null;
                long used=0;for(File f:files)used+=f.length();
                Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
                for(File f:files){if(used+count<=STORAGE)break;long size=f.length();if(f.delete())used-=size;}
                if(used+count>STORAGE)return null;
                File done=new File(dir,j.key+"."+EXT[type]);
                if(!temp.renameTo(done))return null;
                temp=null;return done;
            }
        }finally{if(temp!=null)temp.delete();h.disconnect();}
    }

    private static String linkedGalleryPath(Context c,String owner,String k){
        String known=c.getSharedPreferences("p72_gallery_v1",Context.MODE_PRIVATE).getString(owner+k,"");
        if(known.isEmpty())return "";
        try(android.database.Cursor cursor=c.getContentResolver().query(Uri.parse(known),new String[]{MediaStore.MediaColumns.RELATIVE_PATH},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))return cursor.getString(0).replaceAll("/+$","");
        }catch(RuntimeException ignored){}
        return "";
    }
    private static boolean verifyGalleryFile(ContentResolver resolver,Uri uri,long expected){
        if(expected<=0)return false;
        try(android.database.Cursor c=resolver.query(uri,new String[]{MediaStore.MediaColumns.IS_PENDING,MediaStore.MediaColumns.SIZE},null,null,null)){
            if(c==null||!c.moveToFirst()||c.getInt(0)!=0)return false;
            try(android.os.ParcelFileDescriptor f=resolver.openFileDescriptor(uri,"r")){
                if(f==null)return false;
                long actual=f.getStatSize();
                return actual>=0?actual==expected:c.getLong(1)==expected;
            }
        }catch(Exception e){return false;}
    }
    private static String galleryMessage(Context c,String owner,String k,boolean success){
        if(!success)return "Could not save to Files";
        String path=linkedGalleryPath(c,owner,k);
        return path.isEmpty()?"Saved to Gallery":"Saved to Gallery · "+path;
    }
    private static boolean export(Context c,String owner,String chat,String id,String kind,File file,String k,URL source){
        if(Build.VERSION.SDK_INT<29||!scope(c,owner,chat,id))return false;
        SharedPreferences p=c.getSharedPreferences("p72_gallery_v1",Context.MODE_PRIVATE);
        String pref=owner+k,prior=p.getString(pref,"");
        ContentResolver resolver=c.getContentResolver();
        if(!prior.isEmpty()){
            Uri known=Uri.parse(prior);
            try(android.database.Cursor cursor=resolver.query(known,new String[]{MediaStore.MediaColumns.IS_PENDING},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst()){
                    if(cursor.getInt(0)==0&&verifyGalleryFile(resolver,known,file.length())&&scope(c,owner,chat,id))return true;
                    if(cursor.getInt(0)==1&&resolver.delete(known,null,null)!=1)return false;
                }
            }catch(Exception ignored){}
        }
        String ext=file.getName().substring(file.getName().lastIndexOf('.')+1);
        int t=Arrays.asList(EXT).indexOf(ext);if(t<0)return false;
        String part=source==null?("video".equals(kind)?"72Virgin-video":"72Virgin-photo"):source.getPath();part=part.substring(part.lastIndexOf('/')+1).replaceFirst("\\.[A-Za-z0-9]{1,8}$","").replaceAll("[^A-Za-z0-9_-]","_");
        if(part.isEmpty())part="72Virgin-media";
        if(part.length()>60)part=part.substring(0,60);
        Uri added=null;
        try{
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,part+"-"+k.substring(0,8)+"."+ext);
            values.put(MediaStore.MediaColumns.MIME_TYPE,mime(t));
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/72Virgin");
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            Uri album="video".equals(kind)?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            added=resolver.insert(album,values);if(added==null)return false;
            if(!p.edit().putString(pref,added.toString()).commit())return false;
            try(InputStream in=new FileInputStream(file);OutputStream os=resolver.openOutputStream(added)){
                if(os==null)return false;
                byte[] b=new byte[32768];int n;
                while((n=in.read(b))!=-1)os.write(b,0,n);
            }
            if(!scope(c,owner,chat,id))return false;
            ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(added,done,null,null)<1||!verifyGalleryFile(resolver,added,file.length()))return false;
            added=null;return true;
        }catch(Exception ex){return false;}
        finally{if(added!=null)try{if(resolver.delete(added,null,null)>0)p.edit().remove(pref).apply();}catch(RuntimeException ignored){}}
    }
    static void exportCachedVideo(android.app.Activity a,String owner,String chat,String id,PhotoResult result){
        if(Build.VERSION.SDK_INT<29){result.finish("Video saving requires Android 10 or later");return;}
        if(!scope(a,owner,chat,id)){result.finish("Saved video unavailable");return;}
        WORKER.execute(()->{
            String k=key(chat,id,"video");
            File file;
            synchronized(LOCK){file=scope(a,owner,chat,id)?find(folder(a,owner),k,"video"):null;}
            final String message=file==null?"Saved video unavailable":
                galleryMessage(a,owner,k,export(a,owner,chat,id,"video",file,k,null));
            a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed()&&scope(a,owner,chat,id))result.finish(message);});
        });
    }
    private static final Set<android.app.Activity> PHOTO_SHARES=Collections.newSetFromMap(new WeakHashMap<>());
    interface PhotoResult{void finish(String message);}
    interface PhotoCurrent{boolean valid();}
    /** User-selected share never writes to MediaStore. Downloads use the existing indexed album. */
    static void photoAction(android.app.Activity a,String owner,String chat,String id,String lane,String raw,boolean share,
                            PhotoCurrent current,PhotoResult result){
        if(a==null||a.isFinishing()||a.isDestroyed()||!scope(a,owner,chat,id)||!Arrays.asList("remote","archive","queue").contains(lane)){result.finish("Photo unavailable");return;}
        final URL url="remote".equals(lane)?destination(raw):null;
        if("remote".equals(lane)&&url==null){result.finish("Photo unavailable");return;}
        if(share)synchronized(PHOTO_SHARES){if(!PHOTO_SHARES.add(a)){result.finish("Another photo is opening");return;}}
        final Context ctx=a.getApplicationContext();
        final String k=key(chat,id,"image");
        final File directory=folder(ctx,owner);
        WORKER.execute(()->{
            File file=null;
            try{
                if(!scope(ctx,owner,chat,id))throw new IOException("Photo unavailable");
                File original=find(directory,k,"image");
                android.webkit.WebResourceResponse queued=original==null&&!"remote".equals(lane)?OfflineOutbox.queuedPhoto(ctx,owner,chat,id):null;
                if(original==null&&queued==null&&url!=null)original=download(ctx,owner,chat,id,"image",directory,url,new Job(k,false));
                if(original==null&&queued==null)throw new IOException("Photo unavailable");
                final int type;
                if(original!=null){
                    type=Arrays.asList(EXT).indexOf(original.getName().substring(original.getName().lastIndexOf('.')+1));
                }else{
                    int i=Arrays.asList(IMAGE_TYPES).indexOf(queued.getMimeType());
                    type=i<0?-1:i+3;
                }
                if(type<3){
                    if(queued!=null&&queued.getData()!=null)queued.getData().close();
                    throw new IOException("Unsupported photo");
                }
                if(!share&&original!=null){
                    final boolean ok=export(ctx,owner,chat,id,"image",original,k,url);
                    a.runOnUiThread(()->result.finish(galleryMessage(ctx,owner,k,ok)));return;
                }
                File cache=new File(ctx.getCacheDir(),"uploads");
                if(!cache.isDirectory()&&!cache.mkdirs())throw new IOException("Photo cache unavailable");
                File[] old=cache.listFiles((d,n)->n.startsWith("72Virgin-chat-share-"));
                if(old!=null)for(File stale:old)if(stale.isFile()&&System.currentTimeMillis()-stale.lastModified()>24L*3600*1000)stale.delete();
                file=File.createTempFile("72Virgin-chat-share-","."+EXT[type],cache);
                try(InputStream in=original!=null?new FileInputStream(original):queued.getData();
                    OutputStream out=new FileOutputStream(file)){
                    if(in==null)throw new IOException("Photo unavailable");
                    byte[] prefix=new byte[16];int off=0;
                    while(off<prefix.length){int n=in.read(prefix,off,prefix.length-off);if(n<0)throw new IOException("Invalid photo");off+=n;}
                    if(!signature(type,prefix))throw new IOException("Invalid photo");
                    out.write(prefix);
                    byte[] buf=new byte[32768];long total=prefix.length;
                    for(int n;(n=in.read(buf))!=-1;){if((total+=n)>LIMIT||!scope(ctx,owner,chat,id))throw new IOException("Photo unavailable");out.write(buf,0,n);}
                }
                if(!share){
                    boolean ok=export(ctx,owner,chat,id,"image",file,k,url);file.delete();
                    a.runOnUiThread(()->result.finish(galleryMessage(ctx,owner,k,ok)));return;
                }
                final File granted=file;
                final Uri uri=Uri.parse("content://"+ctx.getPackageName()+".fileprovider/files/"+Uri.encode(granted.getName()));
                a.runOnUiThread(()->{
                    try{
                        if(a.isFinishing()||a.isDestroyed()||!a.hasWindowFocus()||!scope(a,owner,chat,id)||!current.valid()){granted.delete();result.finish("");return;}
                        android.content.Intent send=new android.content.Intent(android.content.Intent.ACTION_SEND);
                        send.setType(mime(type));send.putExtra(android.content.Intent.EXTRA_STREAM,uri);
                        send.setClipData(android.content.ClipData.newRawUri("Photo",uri));
                        send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(android.content.Intent.createChooser(send,"Share photo"));
                        result.finish("");
                    }catch(RuntimeException ex){granted.delete();result.finish("Could not open Share");}
                    finally{synchronized(PHOTO_SHARES){PHOTO_SHARES.remove(a);}}
                });
            }catch(Exception ex){
                if(file!=null)file.delete();
                a.runOnUiThread(()->{
                    if(share)synchronized(PHOTO_SHARES){PHOTO_SHARES.remove(a);}
                    result.finish("Original photo unavailable"); 
                });
            }
        });
    }
    static boolean available(Context c,String owner,String chat,String id){return available(c,owner,chat,id,"video");}
    static boolean available(Context c,String owner,String chat,String id,String kind){
        if(!scope(c,owner,chat,id)||(!"image".equals(kind)&&!"video".equals(kind)&&!privatePoster(kind)&&!privateAudio(kind)))return false;
        synchronized(LOCK){return find(folder(c,owner),key(chat,id,kind),kind)!=null;}
    }
    private static long[] bounds(String range,long size){
        if(range==null||range.trim().isEmpty())return new long[]{0,size-1};
        Matcher r=RANGE.matcher(range.trim());if(!r.matches()||(r.group(1).isEmpty()&&r.group(2).isEmpty()))return null;
        try{
            if(r.group(1).isEmpty()){long n=Long.parseLong(r.group(2));return n>0?new long[]{Math.max(0,size-n),size-1}:null;}
            long a=Long.parseLong(r.group(1)),b=r.group(2).isEmpty()?size-1:Long.parseLong(r.group(2));
            return a<size&&a<=b?new long[]{a,Math.min(b,size-1)}:null;
        }catch(NumberFormatException ex){return null;}
    }
    static boolean attachOriginalRecording(Context c,String owner,String chat,String id,android.media.MediaPlayer player)throws IOException{
        if(!scope(c,owner,chat,id))return false;
        synchronized(LOCK){
            File file=find(folder(c,owner),key(chat,id,"audio"),"audio");
            if(file==null||!scope(c,owner,chat,id))return false;
            try(FileInputStream source=new FileInputStream(file)){
                player.setDataSource(source.getFD(),0,file.length());
            }
            file.setLastModified(System.currentTimeMillis());
            return true;
        }
    }
    static boolean attachOriginalVideo(Context c,String owner,String chat,String id,android.media.MediaPlayer player)throws IOException{
        if(!scope(c,owner,chat,id))return false;
        synchronized(LOCK){
            File file=find(folder(c,owner),key(chat,id,"video"),"video");
            if(file==null||!scope(c,owner,chat,id))return false;
            try(FileInputStream source=new FileInputStream(file)){
                player.setDataSource(source.getFD(),0,file.length());
            }
            file.setLastModified(System.currentTimeMillis());
            return true;
        }
    }
    private static final Semaphore PREVIEW_DECODE = new Semaphore(2);
    private static final long PREVIEW_BUDGET = 8L << 20, PREVIEW_MAX_BYTES = 200L << 10;

    // Invoked only by WebView's background resource thread for a visible cached video.
    // No network access, player changes, frame seeks in playback, or new album exports.
    static WebResourceResponse openSharpPreview(Context c,String owner,String chat,String id){
        if(Build.VERSION.SDK_INT<27||!scope(c,owner,chat,id))return null;
        File root=folder(c,owner);
        File dir=new File(root,"sharp-video-previews-v1");
        final String basename=key(chat,id,"sharp-preview-v1")+".jpg";
        File sharp=new File(dir,basename);
        File video=find(root,key(chat,id,"video"),"video");
        if(video==null)return null;
        byte[] bytes=previewBytes(sharp);
        if(bytes==null){
            if(!PREVIEW_DECODE.tryAcquire())return null;
            try{
                bytes=previewBytes(sharp);
                if(bytes==null)bytes=decodeSharpPreview(video);
                if(bytes==null||!scope(c,owner,chat,id))return null;
                synchronized(LOCK){
                    // Never evict a watched video or a chat photo to make room for a preview.
                    if((dir.isDirectory()||dir.mkdirs())&&!sharp.isFile()){
                        File[] list=dir.listFiles((parent,name)->name.matches("[a-f0-9]{64}[.]jpg"));
                        if(list!=null){
                            long used=0; for(File f:list)used+=f.length();
                            Arrays.sort(list,(x,y)->Long.compare(x.lastModified(),y.lastModified()));
                            for(File f:list){
                                if(used+bytes.length<=PREVIEW_BUDGET)break;
                                long size=f.length(); if(f.delete())used-=size;
                            }
                            if(used+bytes.length<=PREVIEW_BUDGET){
                                android.util.AtomicFile atom=new android.util.AtomicFile(sharp);
                                FileOutputStream stream=null;
                                try{stream=atom.startWrite();stream.write(bytes);atom.finishWrite(stream);}
                                catch(IOException ignored){if(stream!=null)atom.failWrite(stream);}
                            }
                        }
                    }
                }
            }finally{PREVIEW_DECODE.release();}
        }
        if(!scope(c,owner,chat,id))return null;
        if(sharp.isFile())sharp.setLastModified(System.currentTimeMillis());
        Map<String,String> headers=new HashMap<>();
        headers.put("Cache-Control","no-store");
        headers.put("Content-Length",Integer.toString(bytes.length));
        return new WebResourceResponse("image/jpeg",null,200,"OK",headers,new ByteArrayInputStream(bytes));
    }

    private static byte[] previewBytes(File file){
        long n=file.length();
        if(n<16||n>PREVIEW_MAX_BYTES||!file.isFile())return null;
        byte[] bytes=new byte[(int)n];
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            in.readFully(bytes);
            return signature(3,bytes)?bytes:null;
        }catch(IOException ex){return null;}
    }

    private static byte[] decodeSharpPreview(File video){
        android.media.MediaMetadataRetriever retriever=null;
        android.graphics.Bitmap frame=null;
        try(FileInputStream input=new FileInputStream(video)){
            retriever=new android.media.MediaMetadataRetriever();
            retriever.setDataSource(input.getFD(),0,video.length());
            int w=Integer.parseInt(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h=Integer.parseInt(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            if(w<1||h<1||w>32768||h>32768)return null;
            String rotation=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            boolean rotated="90".equals(rotation)||"270".equals(rotation);
            if(rotated){int swap=w;w=h;h=swap;}
            double scale=Math.min(1.0,960.0/Math.max(w,h));
            long ms;
            try{ms=Long.parseLong(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));}
            catch(Exception ignored){ms=0;}
            frame=retriever.getScaledFrameAtTime(Math.min(700L,Math.max(0L,ms/5))*1000L,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST,
                Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
            if(frame==null)return null;
            if(rotated&&w!=h&&frame.getWidth()!=frame.getHeight()&&
                    ((w>h)!=(frame.getWidth()>frame.getHeight()))){
                android.graphics.Matrix matrix=new android.graphics.Matrix();
                matrix.postRotate("90".equals(rotation)?90f:270f);
                android.graphics.Bitmap upright=android.graphics.Bitmap.createBitmap(
                    frame,0,0,frame.getWidth(),frame.getHeight(),matrix,true);
                if(upright!=frame){frame.recycle();frame=upright;}
            }
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            for(int quality:new int[]{88,80,70}){
                out.reset();
                if(frame.compress(android.graphics.Bitmap.CompressFormat.JPEG,quality,out)
                    &&out.size()>=16&&out.size()<=PREVIEW_MAX_BYTES)return out.toByteArray();
            }
        }catch(Exception ignored){ /* Preserve the already-visible legacy thumbnail. */ }
        finally{
            if(frame!=null)frame.recycle();
            if(retriever!=null)try{retriever.release();}catch(Exception ignored){}
        }
        return null;
    }

    static WebResourceResponse open(Context c,String owner,String chat,String id,String kind,String range){
        if(!scope(c,owner,chat,id)||(!"image".equals(kind)&&!"video".equals(kind)&&!privatePoster(kind)&&!privateAudio(kind)))return null;
        synchronized(LOCK){
            File f=find(folder(c,owner),key(chat,id,kind),kind);if(f==null||!scope(c,owner,chat,id))return null;
            long size=f.length();long[] span=bounds(range,size);
            Map<String,String> headers=new HashMap<>();
            headers.put("Accept-Ranges","bytes");headers.put("Cache-Control","no-store");
            if(span==null){
                headers.put("Content-Range","bytes */"+size);headers.put("Content-Length","0");
                return new WebResourceResponse("text/plain",null,416,"Range Not Satisfiable",headers,new ByteArrayInputStream(new byte[0]));
            }
            boolean partial=range!=null&&!range.trim().isEmpty();
            long length=span[1]-span[0]+1;
            headers.put("Content-Length",Long.toString(length));
            if(partial)headers.put("Content-Range","bytes "+span[0]+"-"+span[1]+"/"+size);
            String suffix=f.getName().substring(f.getName().lastIndexOf('.')+1);
            int t=firstType(kind);while(t<afterType(kind)&&!EXT[t].equals(suffix))t++;
            if(t>=afterType(kind))return null;
            FileInputStream in=null;
            try{
                in=new FileInputStream(f);in.getChannel().position(span[0]);f.setLastModified(System.currentTimeMillis());
                return new WebResourceResponse(mime(t),null,partial?206:200,partial?"Partial Content":"OK",headers,new Slice(in,length));
            }catch(IOException ex){if(in!=null)try{in.close();}catch(IOException ignored){}return null;}
        }
    }
    private static final class Slice extends InputStream {
        final InputStream in;long left;
        Slice(InputStream in,long n){this.in=in;left=n;}
        @Override public int read()throws IOException{if(left<=0)return -1;int n=in.read();if(n>=0)left--;return n;}
        @Override public int read(byte[] b,int o,int n)throws IOException{
            if(n==0)return 0;if(left<=0)return -1;
            int k=in.read(b,o,(int)Math.min(n,left));if(k>0)left-=k;return k;
        }
        @Override public int available()throws IOException{return (int)Math.min(left,in.available());}
        @Override public void close()throws IOException{in.close();}
    }
}
