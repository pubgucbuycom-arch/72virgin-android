package com.virgin72.app;

import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.WebResourceResponse;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Original-byte cache for already loaded avatars only. Separate from the proven
 * PlayedVideoArchive; no re-encoding, no access to another account, no auth
 * forwarded to external image providers. Existing thumbnail fallbacks remain.
 */
final class OriginalAvatarArchive {
    interface Current { boolean valid(); }
    private static final long FILE_LIMIT=8L*1024*1024,STORE_LIMIT=48L*1024*1024;
    private static final Set<String> IMAGE_TYPES=new HashSet<>(Arrays.asList("image/jpeg","image/png","image/webp","image/gif","image/avif","image/bmp"));
    private static final Set<String> PENDING=new HashSet<>();
    private static final LinkedHashMap<String,Long> LAST=new LinkedHashMap<>();
    private static final ExecutorService WORKER=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"72OriginalAvatar");t.setDaemon(true);return t;});
    private static final java.util.regex.Pattern MARKER=java.util.regex.Pattern.compile("data-p72-original-avatar=\\\"([a-f0-9]{16})\\\"");
    private OriginalAvatarArchive(){}
    private static boolean ownerOk(String o){return o!=null&&o.matches("[a-f0-9]{64}");}
    private static boolean keyOk(String k){return k!=null&&k.matches("[a-f0-9]{16}");}
    static String key(String value){
        int h=(int)2166136261L,g=(int)2654435761L;
        for(int i=0;i<value.length();i++){int x=value.charAt(i);h=(h^x)*16777619;g=(g+x)*(int)2246822519L;}
        return String.format(Locale.ROOT,"%08x%08x",h,g);
    }
    private static boolean firstParty(URI u){
        String h=u.getHost();
        return h!=null&&(h.equalsIgnoreCase("72virgin.com")||h.equalsIgnoreCase("www.72virgin.com")||h.equalsIgnoreCase("chat.72virgin.com"));
    }
    static URI checked(String raw){
        try{
            if(raw==null||raw.length()>1500)return null;
            URI u=new URI(raw);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawFragment()!=null||
               (u.getPort()!=-1&&u.getPort()!=443)||u.getRawPath()==null||u.getRawPath().contains("%")||u.getRawPath().contains("\\")||
               !u.normalize().getRawPath().equals(u.getRawPath()))return null;
            if(firstParty(u)){
                if(!u.getRawPath().matches("/uploads/[A-Za-z0-9_./-]{1,400}")||u.getRawPath().contains(".."))return null;
                if(u.getRawQuery()!=null&&!u.getRawQuery().matches("(?:v|t|ts|time|updated|cache)=[A-Za-z0-9_.-]{1,80}"))return null;
                return u;
            }
            // Same previously used public-avatar allowlist, no URL rewriting.
            URI publicUrl=VoicePlayerStyler.publicAvatarUrl(raw);
            return u.equals(publicUrl)?u:null;
        }catch(Exception e){return null;}
    }
    private static File directory(Context c,String owner){return new File(new File(c.getNoBackupFilesDir(),"p72-original-avatars-v1"),owner);}
    private static File data(File dir,String key){return new File(dir,key+".bin");}
    private static File info(File dir,String key){return new File(dir,key+".json");}
    private static final class Saved{File file;String mime;Saved(File f,String m){file=f;mime=m;}}
    private static Saved saved(Context c,String owner,String k,String url){
        if(!ownerOk(owner)||!keyOk(k))return null;
        try{
            File dir=directory(c,owner),f=data(dir,k),jfile=info(dir,k);
            if(!f.isFile()||f.length()<=0||f.length()>FILE_LIMIT||jfile.length()<=0||jfile.length()>4096)return null;
            JSONObject j=new JSONObject(new String(new AtomicFile(jfile).readFully(),StandardCharsets.UTF_8));
            String mime=j.optString("mime"),bound=j.optString("url");
            if(checked(bound)==null||!key(bound).equals(k)||!IMAGE_TYPES.contains(mime)||
                (url!=null&&!url.equals(bound))||f.length()!=j.optLong("size",-1))return null;
            return new Saved(f,mime);
        }catch(Exception e){return null;}
    }
    static void offer(Context context,String owner,JSONArray assets,Current current){
        if(!ownerOk(owner)||assets==null||current==null||!current.valid())return;
        final Context c=context.getApplicationContext();
        for(int i=0;i<Math.min(assets.length(),42);i++){
            JSONObject row=assets.optJSONObject(i);if(row==null)continue;
            String k=row.optString("k"),raw=row.optString("u");URI u=checked(raw);
            if(u==null||!keyOk(k)||!k.equals(key(raw))||saved(c,owner,k,raw)!=null)continue;
            String token=owner+"/"+k;
            synchronized(PENDING){
                long now=android.os.SystemClock.elapsedRealtime();Long old=LAST.get(token);
                if(old!=null&&now-old<90000||PENDING.size()>=12||!PENDING.add(token))continue;
                LAST.put(token,now);if(LAST.size()>240)LAST.remove(LAST.keySet().iterator().next());
            }
            // Never send browser credentials to external avatar hosts.
            String cookie=firstParty(u)?CookieManager.getInstance().getCookie(u.toString()):null;
            WORKER.execute(()->{
                try{if(current.valid())download(c,owner,k,u,cookie,current);}catch(Exception ignored){}
                finally{synchronized(PENDING){PENDING.remove(token);}}
            });
        }
    }
    private static void download(Context c,String owner,String k,URI u,String cookie,Current current)throws Exception{
        File dir=directory(c,owner);if(!dir.isDirectory()&&!dir.mkdirs())return;
        if(saved(c,owner,k,null)!=null)return;
        File stage=File.createTempFile(k+"-", ".part",dir);
        HttpsURLConnection con=(HttpsURLConnection)u.toURL().openConnection();
        try{
            con.setInstanceFollowRedirects(false);con.setUseCaches(false);
            con.setConnectTimeout(5000);con.setReadTimeout(7000);
            con.setRequestProperty("Accept-Encoding","identity");
            con.setRequestProperty("Accept","image/jpeg,image/png,image/webp,image/gif,image/avif,image/bmp");
            if(cookie!=null&&!cookie.isEmpty()&&firstParty(u))con.setRequestProperty("Cookie",cookie);
            if(con.getResponseCode()!=200)return; // partial & redirect responses are not original bytes
            String type=con.getContentType(),encoding=con.getHeaderField("Content-Encoding");
            String mime=type==null?"":type.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
            if(!IMAGE_TYPES.contains(mime)||(encoding!=null&&!"identity".equalsIgnoreCase(encoding)))return;
            long declared=-1;try{declared=Long.parseLong(con.getHeaderField("Content-Length"));}catch(Exception ignored){}
            if(declared>FILE_LIMIT||declared==0)return;
            long count=0;
            try(InputStream in=con.getInputStream();FileOutputStream out=new FileOutputStream(stage)){
                byte[] b=new byte[32768];int n;
                while((n=in.read(b))!=-1){if(!current.valid()||count+n>FILE_LIMIT)return;out.write(b,0,n);count+=n;}
                out.getFD().sync();
            }
            if(count<=0||(declared>=0&&count!=declared)||!current.valid())return;
            // Validate that the real image can be decoded, without modifying it.
            android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
            opts.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(stage.getAbsolutePath(),opts);
            if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>8192||opts.outHeight>8192)return;
            synchronized(OriginalAvatarArchive.class){
                if(!current.valid()||saved(c,owner,k,null)!=null)return;
                File target=data(dir,k);if(!stage.renameTo(target))return;
                AtomicFile metadata=new AtomicFile(info(dir,k));FileOutputStream out=null;
                try{
                    byte[] bytes=new JSONObject().put("url",u.toString()).put("mime",mime).put("size",count).toString().getBytes(StandardCharsets.UTF_8);
                    out=metadata.startWrite();out.write(bytes);metadata.finishWrite(out);
                }catch(Exception ex){if(out!=null)metadata.failWrite(out);target.delete();throw ex;}
                trim(dir);
            }
        }finally{con.disconnect();stage.delete();}
    }
    private static void trim(File dir){
        File[] files=dir.listFiles((d,n)->n.matches("[a-f0-9]{16}\\.bin"));if(files==null)return;
        Arrays.sort(files,(a,b)->Long.compare(a.lastModified(),b.lastModified()));long used=0;int count=files.length;
        for(File f:files)used+=f.length();
        for(File f:files){if(count<=180&&used<=STORE_LIMIT)break;long size=f.length();if(f.delete()){used-=size;count--;
            new AtomicFile(info(dir,f.getName().substring(0,16))).delete();}}
    }
    static String decorate(Context c,String owner,String markup,String localOrigin){
        if(!ownerOk(owner)||!("https://offline.72virgin.invalid".equals(localOrigin)||"https://ai-offline.72virgin.invalid".equals(localOrigin)))return markup;
        java.util.regex.Matcher m=MARKER.matcher(markup);StringBuffer out=new StringBuffer();
        while(m.find()){
            String extra=m.group(0),k=m.group(1);
            if(saved(c,owner,k,null)!=null)extra+=" data-p72-original-avatar-local=\""+localOrigin+"/original-avatar/"+k+"\"";
            m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(extra));
        }
        return m.appendTail(out).toString();
    }
    static WebResourceResponse response(Context c,String owner,String key){
        Saved image=saved(c,owner,key,null);if(image==null)return null;
        try{
            Map<String,String> headers=new HashMap<>();headers.put("Content-Length",String.valueOf(image.file.length()));
            headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");
            image.file.setLastModified(System.currentTimeMillis());
            return new WebResourceResponse(image.mime,null,200,"OK",headers,new FileInputStream(image.file));
        }catch(Exception ex){return null;}
    }
    static final String RENDER="(function(){for(const img of document.querySelectorAll('img[data-p72-original-avatar-local]')){"+
        "const src=img.getAttribute('data-p72-original-avatar-local');"+
        "if(!/^https:\\/\\/(?:ai-)?offline\\.72virgin\\.invalid\\/original-avatar\\/[a-f0-9]{16}$/.test(src||''))continue;"+
        "const previous=img.getAttribute('src'),probe=new Image();probe.onload=()=>{if(img.isConnected&&img.getAttribute('src')===previous){"+
        "img.src=src;img.classList.remove('p72-offline-image-missing');}};probe.src=src;}})()";
}
