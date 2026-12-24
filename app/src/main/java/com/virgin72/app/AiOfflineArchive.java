package com.virgin72.app;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONTokener;

/** Keeps read-only, account-private records of AI pages that finished loading on this device. */
final class AiOfflineArchive {
    private static final String LOCAL="https://ai-offline.72virgin.invalid";
    private static final int MAX_HTML=1200000, MAX_CSS=650000, MAX_JSON=2250000, PAGE_LIMIT=24;
    private static final long UPDATE_EVERY=3600L, RETRY_AFTER=20000L;
    private static final Map<Activity,State> STATES=new WeakHashMap<>();
    private static final java.util.concurrent.ExecutorService DISK=java.util.concurrent.Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"72-ai-offline-disk");t.setDaemon(true);return t;
    });
    private static final android.os.Handler MAIN=new android.os.Handler(android.os.Looper.getMainLooper());
    private static String captureAsset, composerAsset, drawerAsset;
    private static JSONObject settingsPanels;
    private static final class State {
        String previousUrl="", liveOwner="", liveRoute="", temporaryUrl="", liveComposeGuard="";
        JSONObject temporaryShell;
        long capturedAt;
        boolean capturing;
        Panel panel;
    }
    private static State state(Activity a){
        State s=STATES.get(a);
        if(s==null){s=new State();STATES.put(a,s);}
        return s;
    }
    private static final class Panel {
        final WebView offline;
        final String mode,owner;
        final ViewGroup decor;
        final WebView original;
        final int oldA11y;
        android.view.ViewTreeObserver.OnGlobalLayoutListener layout;
        String beforeSettings="/", beforeEdit="/profile", beforeBilling="/settings", beforeAppearance="/settings";
        JSONObject settingsChrome,aiChrome;
        String aiRoute="/",beforeTemporary="/";
        volatile boolean imageOpen;
        final LinkedHashMap<String,String> drafts=new LinkedHashMap<>(8,0.75f,true);
        String route;
        long retryAt;
        boolean checking;
        Panel(WebView w,String mode,String owner,ViewGroup decor,WebView original){
            this.offline=w;this.mode=mode;this.owner=owner;this.decor=decor;this.original=original;
            this.oldA11y=original==null?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:original.getImportantForAccessibility();
        }
    }
    private AiOfflineArchive(){}

    private static String domain(String mode){return "legacy".equals(mode)?"https://72virgin.com":"https://chat.72virgin.com";}
    private static String hash(String input){
        try{
            byte[] d=MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder x=new StringBuilder(64);
            for(byte b:d){x.append(Character.forDigit((b>>4)&15,16));x.append(Character.forDigit(b&15,16));}
            return x.toString();
        }catch(Exception e){return "";}
    }
    private static String owner(String mode){return identity(mode,null);}
    private static String identity(String mode,String expectedOwner){
        try{
            String line=CookieManager.getInstance().getCookie(domain(mode)+("legacy".equals(mode)?"/chat":"/"));
            if(line==null)return "";
            Map<String,String> tokens=new HashMap<>();
            for(String raw:line.split(";")){
                String keyValue=raw.trim();
                int i=keyValue.indexOf('=');
                if(i<=0)continue;
                String name=keyValue.substring(0,i);
                if(!Arrays.asList("72virgin_user_id","72virgin_remember","p72_login_v2","72virgin_signed_out","72virgin_chat_signed_out").contains(name))continue;
                String value=Uri.decode(keyValue.substring(i+1));
                if(tokens.containsKey(name)&&!value.equals(tokens.get(name)))return "";
                tokens.put(name,value);
            }
            if(!tokens.getOrDefault("72virgin_signed_out","").isEmpty()||
               !tokens.getOrDefault("72virgin_chat_signed_out","").isEmpty())return "";
            String id=tokens.getOrDefault("72virgin_user_id",""), remember=tokens.getOrDefault("72virgin_remember","");
            String verified=tokens.getOrDefault("p72_login_v2","");
            if(!id.matches("[A-Za-z0-9_-]{1,100}"))return "";
            if(!remember.matches("(?i)[0-9a-f]{32,160}")){
                if(!verified.startsWith(id+":"))return "";
                remember=verified.substring(id.length()+1);
                if(!remember.matches("(?i)[0-9a-f]{32,160}"))return "";
            }
            String account=hash(mode+"\n"+id+"\n"+remember);
            return expectedOwner==null?account:expectedOwner.equals(account)?id:"";
        }catch(Exception ignored){return "";}
    }
    private static String cleanRoute(String requested){
        if(requested==null||requested.length()>240||!requested.startsWith("/")||requested.startsWith("//")||
           requested.contains("\\")||requested.contains("#")||requested.contains("%"))return "";
        if("/chat".equals(requested)||"/chat/".equals(requested))return "/";
        if(requested.equals("/")||requested.equals("/image")||requested.equals("/groups")||
            requested.equals("/temporary")||requested.equals("/settings")||
            requested.equals("/profile")||requested.equals("/profile/edit"))return requested;
        if(requested.matches("/(?:c|groups)/[A-Za-z0-9_-]{1,120}")||
            requested.matches("/image\\?id=[A-Za-z0-9_-]{1,120}")||
            requested.matches("/settings/(?:account|security|usage|billing|general|appearance|voice|personalization|keyboard|data-controls)"))return requested;
        return "";
    }
    private static String routeFor(String mode,String url){
        if(url==null)return "";
        try{
            Uri site=Uri.parse(url);
            if(!"https".equals(site.getScheme())||site.getUserInfo()!=null||
                    (site.getPort()!=-1&&site.getPort()!=443))return "";
            String host=site.getHost(), p=site.getEncodedPath(),query=site.getEncodedQuery();
            if("legacy".equals(mode)){
                if(!("72virgin.com".equalsIgnoreCase(host)||"www.72virgin.com".equalsIgnoreCase(host)))return "";
                if(!("/chat".equals(p)||"/chat/".equals(p)))return "";
            }else if(!"chat.72virgin.com".equalsIgnoreCase(host))return "";
            if(p==null||p.isEmpty())p="/";
            if(p.length()>1&&p.endsWith("/"))p=p.substring(0,p.length()-1);
            return cleanRoute("/image".equals(p)&&query!=null?p+"?"+query:p);
        }catch(Exception e){return "";}
    }
    private static String liveUrl(String mode,String route){
        if("legacy".equals(mode)&&"/".equals(route))return domain(mode)+"/chat";
        return domain(mode)+route;
    }
    private static File folder(Activity a,String owner){
        return new File(new File(a.getNoBackupFilesDir(),"p72-ai-offline-v1"),owner);
    }
    private static File page(Activity a,String owner,String route){return new File(folder(a,owner),"page-"+hash(route)+".gz");}
    private static byte[] readWithLimit(InputStream input,int limit)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int n;
        while((n=input.read(buffer))!=-1){
            if(out.size()+n>limit)throw new IOException("Snapshot exceeded limit");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
    private static String last(Activity a,String owner){
        AtomicFile f=new AtomicFile(new File(folder(a,owner),"last-route"));
        try(InputStream in=f.openRead()){return cleanRoute(new String(readWithLimit(in,256),StandardCharsets.UTF_8));}
        catch(Exception e){return "";}
    }
    private static JSONObject read(Activity a,String owner,String route){
        if(route.isEmpty()||"/temporary".equals(route))return null;
        File path=page(a,owner,route);
        if(path.length()<=0||path.length()>MAX_JSON)return null;
        try(InputStream file=new AtomicFile(path).openRead();InputStream in=new GZIPInputStream(file)){
            JSONObject j=new JSONObject(new String(readWithLimit(in,MAX_JSON),StandardCharsets.UTF_8));
            return route.equals(j.optString("route"))&&valid(j)?j:null;
        }catch(Exception ignored){return null;}
    }
    private static boolean settingsRoute(String route){
        return route.equals("/settings")||route.startsWith("/settings/")||route.equals("/profile")||route.equals("/profile/edit");
    }
    private static JSONObject replay(Activity a,String owner,String route,JSONObject current){
        JSONObject saved=read(a,owner,route);
        if(!settingsRoute(route))return saved;
        if(settingsPanels==null){
            try(InputStream in=a.getAssets().open("ai_offline_settings.json")){
                settingsPanels=new JSONObject(new String(readWithLimit(in,180000),StandardCharsets.UTF_8));
            }catch(Exception e){settingsPanels=new JSONObject();}
        }
        JSONObject chrome=saved!=null?saved:current;
        if(chrome==null)chrome=read(a,owner,"/");
        if(chrome==null)chrome=read(a,owner,last(a,owner));
        String panel=saved!=null&&saved.optBoolean("settingsPanelHtml")?saved.optString("html"):settingsPanels.optString(route);
        if(chrome==null||!panel.startsWith("<section id=\"cgFull\""))return null;
        // Only CSS, appearance/viewport metadata and the bundled static panel enter settings replay.
        JSONObject out=new JSONObject();
        try{
            for(String k:new String[]{"css","rootClass","bodyClass","rootStyle","bodyStyle","dark"})
                if(chrome.has(k))out.put(k,chrome.get(k));
            out.put("html",panel).put("scrollTop",0);
            if(saved!=null)out.put("returnRoute",cleanRoute(saved.optString("returnRoute")));
            return out;
        }catch(Exception e){return null;}
    }

    private static boolean valid(JSONObject data){
        String html=data.optString("html"),css=data.optString("css");
        return data.optInt("format")==2&&html.length()>15&&html.length()<=MAX_HTML&&css.length()<=MAX_CSS&&!data.optBoolean("temporary");
    }
    private static void atomic(File path,byte[] bytes)throws IOException{
        AtomicFile atomic=new AtomicFile(path); FileOutputStream output=null;
        try{output=atomic.startWrite();output.write(bytes);atomic.finishWrite(output);}
        catch(IOException e){if(output!=null)atomic.failWrite(output);throw e;}
    }
    private static String historyMode(JSONObject data){
        String mode=data.optString("historyMode");
        return ("chat".equals(mode)||"image".equals(mode)||"group".equals(mode))?mode:"";
    }
    private static String historyMode(JSONObject data,String route){
        String stored=historyMode(data);
        if(!stored.isEmpty())return stored;
        return route.startsWith("/groups")?"group":route.startsWith("/image")?"image":"chat";
    }
    private static File historyFile(Activity a,String owner,String mode){
        return new File(folder(a,owner),"history-"+mode+".json");
    }
    private static JSONArray readHistory(Activity a,String owner,String mode){
        if(mode.isEmpty())return null;
        try(InputStream in=new AtomicFile(historyFile(a,owner,mode)).openRead()){
            return new JSONArray(new String(readWithLimit(in,MAX_JSON),StandardCharsets.UTF_8));
        }catch(Exception ignored){return null;}
    }
    private static void storeHistory(Activity a,String owner,JSONObject page){
        String mode=historyMode(page);
        JSONArray rows=page.optJSONArray("historyRows");
        if(mode.isEmpty()||rows==null)return;
        try{
            File dir=folder(a,owner);
            if(!dir.isDirectory()&&!dir.mkdirs())return;
            JSONArray checked=new JSONArray();
            String prefix="group".equals(mode)?"/groups/":"image".equals(mode)?"/image?id=":"/c/";
            for(int k=0;k<rows.length();k++){
                JSONArray row=rows.optJSONArray(k);
                if(row==null||row.length()!=3)continue;
                String path=cleanRoute(row.optString(0)), title=row.optString(1);
                if(!path.startsWith(prefix)||title.length()>640)continue;
                checked.put(new JSONArray().put(path).put(title).put(row.optBoolean(2)));
            }
            String serialized=checked.toString();
            JSONArray prior=readHistory(a,owner,mode);
            byte[] bytes=serialized.getBytes(StandardCharsets.UTF_8);
            if(bytes.length<=MAX_JSON&&(prior==null||!serialized.equals(prior.toString())))
                atomic(historyFile(a,owner,mode),bytes);
        }catch(Exception ignored){}
    }
    private static String scriptJson(String json){
        return json.replace("<","\\u003c").replace("\u2028","\\u2028").replace("\u2029","\\u2029");
    }
    private static void store(Activity a,String owner,String route,JSONObject data){
        try{
            File dir=folder(a,owner);
            if(!dir.isDirectory()&&!dir.mkdirs())return;
            data.put("route",route);
            byte[] json=data.toString().getBytes(StandardCharsets.UTF_8);
            if(json.length>MAX_JSON)return;
            JSONObject old=read(a,owner,route);
            if(old==null||!data.toString().equals(old.toString())){
                ByteArrayOutputStream packed=new ByteArrayOutputStream();
                try(GZIPOutputStream zip=new GZIPOutputStream(packed)){zip.write(json);}
                atomic(page(a,owner,route),packed.toByteArray());
            }
            page(a,owner,route).setLastModified(System.currentTimeMillis());
            if(!route.equals(last(a,owner)))
                atomic(new File(dir,"last-route"),route.getBytes(StandardCharsets.UTF_8));
            File[] files=dir.listFiles((d,n)->n.startsWith("page-")&&n.endsWith(".gz"));
            if(files!=null&&files.length>PAGE_LIMIT){
                Arrays.sort(files,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
                for(int i=PAGE_LIMIT;i<files.length;i++)new AtomicFile(files[i]).delete();
            }
        }catch(Exception ignored){}
    }
    private static String asset(Context a){
        if(captureAsset!=null)return captureAsset;
        try(InputStream in=a.getAssets().open("ai_offline_capture.js")){
            captureAsset=new String(readWithLimit(in,90000),StandardCharsets.UTF_8);
        }catch(Exception ignored){captureAsset="";}
        return captureAsset;
    }
    private static String composer(Context a){
        if(composerAsset!=null)return composerAsset;
        try(InputStream in=a.getAssets().open("ai_offline_composer.js")){
            composerAsset=new String(readWithLimit(in,14000),StandardCharsets.UTF_8).trim();
        }catch(Exception ignored){composerAsset="";}
        return composerAsset;
    }
    private static String drawerScript(Context a){
        if(drawerAsset!=null)return drawerAsset;
        try(InputStream in=a.getAssets().open("ai_sidebar_navigation.js")){
            drawerAsset=new String(readWithLimit(in,12000),StandardCharsets.UTF_8);
        }catch(Exception ignored){drawerAsset="";}
        return drawerAsset;
    }
    private static String recentsAsset;
    private static String recentsScript(Context a){
        if(recentsAsset!=null)return recentsAsset;
        try(InputStream in=a.getAssets().open("ai_recents_toggle.js")){
            recentsAsset=new String(readWithLimit(in,8192),StandardCharsets.UTF_8);
        }catch(Exception e){recentsAsset="";}
        return recentsAsset;
    }
    static void capture(Activity a,WebView live,String mode){
        if(live==null||mode==null||mode.isEmpty())return;
        final String url=live.getUrl(),route=routeFor(mode,url),owner=owner(mode);
        if(route.isEmpty())return;
        State state=state(a);
        if(!state.liveComposeGuard.isEmpty()){
            state.liveComposeGuard="";
            try{live.evaluateJavascript("if(window.p72OfflineLiveCompose)window.p72OfflineLiveCompose.active=false;",null);}catch(Exception ignored){}
        }
        long now=SystemClock.elapsedRealtime();
        if(state.capturing||(url.equals(state.previousUrl)&&now-state.capturedAt<UPDATE_EVERY))return;
        String sidebar=drawerScript(a)+"\n"+recentsScript(a);
        if(!sidebar.isEmpty())try{live.evaluateJavascript(sidebar,null);}catch(Exception ignored){}
        if(owner.isEmpty()){state.previousUrl=url;state.capturedAt=now;return;}
        String asset=asset(a);if(asset.isEmpty())return;
        state.previousUrl=url;state.capturedAt=now;state.capturing=true;
        syncLiveTheme(a,live,mode,owner,()->{});
        try{
            live.evaluateJavascript(asset,result->{
                state.capturing=false;
                if(a.isDestroyed()||!url.equals(live.getUrl())||!owner.equals(owner(mode))||
                    result==null||result.length()>MAX_JSON*3)return;
                try{
                    Object value=new JSONTokener(result).nextValue();
                    if(!(value instanceof String))return;
                    JSONObject j=new JSONObject((String)value);
                    if(j.optBoolean("temporary")||"/temporary".equals(route)){
                        state.temporaryUrl=url;
                        state.liveOwner=owner;
                        // The asset has stripped temporary messages; use this chrome only in RAM.
                        state.temporaryShell=j;
                        return;
                    }
                    if(!valid(j)||!j.optBoolean("ready",true))return;
                    state.liveRoute=route;state.liveOwner=owner;
                    if(j.optJSONArray("historyRows")!=null)
                        DISK.execute(()->storeHistory(a,owner,j));
                    OriginalAvatarArchive.offer(a,owner,j.optJSONArray("originalAvatars"),()->owner.equals(owner(mode)));
                    captureAvatars(a,live,mode,owner,url,route,j);
                }catch(Exception ignored){}
            });
        }catch(Exception ignored){state.capturing=false;}
    }

    private static void captureAvatars(Activity a,WebView w,String mode,String owner,String url,String route,JSONObject j){
        org.json.JSONArray rows=j.optJSONArray("avatars");
        final Runnable save=()->DISK.execute(()->store(a,owner,route,j));
        if(Build.VERSION.SDK_INT<26||rows==null||rows.length()==0){save.run();return;}
        final double vw=j.optDouble("vw",0),ratio=vw<=0?0:w.getWidth()/vw;
        if(!Double.isFinite(ratio)||ratio<0.4||ratio>5){save.run();return;}
        final int[] loc=new int[2];w.getLocationInWindow(loc);
        final int[] pending={1},budget={0};
        final Runnable done=()->{if(--pending[0]==0)save.run();};
        for(int k=0;k<Math.min(rows.length(),8);k++){
            JSONObject item=rows.optJSONObject(k);if(item==null)continue;
            String id=item.optString("k");
            if(!id.matches("[A-Za-z0-9_-]{1,32}"))continue;
            // Accept only small rectangles completely inside the live visible WebView.
            double x=item.optDouble("x",-1),y=item.optDouble("y",-1),
                   width=item.optDouble("w",0),height=item.optDouble("h",0);
            if(!Double.isFinite(x+y+width+height)||x<0||y<0||width<14||height<14||width>96||height>96||
                 (x+width)*ratio>w.getWidth()||(y+height)*ratio>w.getHeight())continue;
            int left=loc[0]+(int)Math.round(x*ratio),top=loc[1]+(int)Math.round(y*ratio),
                right=loc[0]+(int)Math.round((x+width)*ratio),bottom=loc[1]+(int)Math.round((y+height)*ratio);
            if(right<=left||bottom<=top)continue;
            android.graphics.Bitmap out=android.graphics.Bitmap.createBitmap(Math.min(120,right-left),
                Math.min(120,bottom-top),android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Rect box=new android.graphics.Rect(left,top,right,bottom);
            pending[0]++;
            try{
                android.view.PixelCopy.request(a.getWindow(),box,out,res->{
                    try{
                        if(res!=android.view.PixelCopy.SUCCESS||a.isDestroyed()||hasPanel(a)||
                            !url.equals(w.getUrl())||!owner.equals(owner(mode))||budget[0]>150000)return;
                        ByteArrayOutputStream encoded=new ByteArrayOutputStream();
                        if(!out.compress(android.graphics.Bitmap.CompressFormat.PNG,100,encoded)||encoded.size()>40000)return;
                        String src=android.util.Base64.encodeToString(encoded.toByteArray(),android.util.Base64.NO_WRAP);
                        String html=j.optString("html"),tag="data-p72-ai-avatar=\""+id+"\"";
                        String replaced=html.replace(tag,tag+" src=\"data:image/png;base64,"+src+"\"");
                        if(html.length()!=replaced.length()&&replaced.length()<=MAX_HTML){
                            j.put("html",replaced);budget[0]+=src.length();
                        }
                    }catch(Exception ignored){}
                    finally{out.recycle();done.run();}
                },MAIN);
            }catch(Exception ignored){out.recycle();done.run();}
        }
        done.run();
    }
    static boolean keepTemporary(Activity a,WebView live,String mode){
        State state=STATES.get(a);
        boolean keep=live!=null&&state!=null&&!state.temporaryUrl.isEmpty()&&
            state.temporaryUrl.equals(live.getUrl())&&"/temporary".equals(routeFor(mode,live.getUrl()))&&
            !state.liveOwner.isEmpty()&&state.liveOwner.equals(owner(mode));
        if(keep&&!state.temporaryUrl.equals(state.liveComposeGuard)){
            String js=composer(a);
            if(!js.isEmpty())try{
                live.evaluateJavascript(js+"(\"\",\"/temporary\",true);",null);
                state.liveComposeGuard=state.temporaryUrl;
            }catch(Exception ignored){}
        }
        return keep;
    }
    static boolean hasPanel(Activity a){
        State s=STATES.get(a);return s!=null&&s.panel!=null;
    }
    private static String classes(String value){
        return value!=null&&value.length()<500&&value.matches("[A-Za-z0-9_ -]*")?value:"";
    }
    private static final String THEME_STORE="p72-ai-offline-theme";
    private static final String LIVE_THEME=
        "if(location.origin!=='https://chat.72virgin.com'||location.href!==url||document.readyState!=='complete'||"+
        "!document.body||document.querySelector('.guest-shell,#guestSide')||!document.getElementById('cgHeader')||"+
        "!document.getElementById('chatContainer')||!document.getElementById('sidebarContent')||"+
        "typeof salaamHistoryScope72!=='string'||salaamHistoryScope72!==account)return '';"+
        "var before=document.body.classList.contains('dark');"+
        // Do not use the website's global localStorage 'theme' for a private offline choice.
        "var key='p72ArchiveTheme:'+account,scoped='';try{scoped=localStorage.getItem(key)||'';}catch(e){}"+
        "if(!pending&&(scoped==='dark'||scoped==='light'))desired=scoped;"+
        "if(desired&&(pending||window.__p72ArchiveThemeUser!==account)){"+
        "var dark=desired==='dark';document.body.classList.toggle('dark',dark);"+
        "var button=document.getElementById('themeBtn');if(button)button.textContent=dark?'☀️':'🌙';"+
        "var select=document.querySelector('#cgFull #cgThemeSelect');if(select)select.value=desired;"+
        "before=dark;}"+
        "function saveTheme(){if(location.origin==='https://chat.72virgin.com'&&salaamHistoryScope72===account){try{localStorage.setItem(key,document.body.classList.contains('dark')?'dark':'light');}catch(e){}}}"+
        "if(window.__p72ArchiveThemeUser!==account){"+
        "if(window.__p72ArchiveThemeObserver)window.__p72ArchiveThemeObserver.disconnect();"+
        "var lastTone=before;window.__p72ArchiveThemeObserver=new MutationObserver(function(){var tone=document.body.classList.contains('dark');if(tone!==lastTone){lastTone=tone;saveTheme();}});"+
        "window.__p72ArchiveThemeObserver.observe(document.body,{attributes:true,attributeFilter:['class']});"+
        "window.__p72ArchiveThemeUser=account;}"+
        "if(pending||!scoped)saveTheme();return before?'dark':'light';";
    private static void syncLiveTheme(Activity a,WebView w,String mode,String owner,Runnable complete){
        final String url=w.getUrl();
        final String account="legacy".equals(mode)||routeFor(mode,url).isEmpty()?"":identity(mode,owner);
        if(owner.isEmpty()||account.isEmpty()){complete.run();return;}
        android.content.SharedPreferences prefs=a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE);
        final String pendingKey="pending:"+owner;
        final String pending=prefs.getString(pendingKey,""),desired=prefs.getString(owner,"");
        String script="(function(url,account,desired,pending){"+LIVE_THEME+"})("+
            JSONObject.quote(url)+","+JSONObject.quote(account)+","+
            JSONObject.quote(("dark".equals(desired)||"light".equals(desired))?desired:"")+","+(!pending.isEmpty())+")";
        try{
            w.evaluateJavascript(script,result->{
                if(!a.isDestroyed()&&url.equals(w.getUrl())&&account.equals(identity(mode,owner))&&
                   pending.equals(prefs.getString(pendingKey,""))&&desired.equals(prefs.getString(owner,""))){
                    String chosen="\"dark\"".equals(result)?"dark":"\"light\"".equals(result)?"light":"";
                    if(!chosen.isEmpty()&&(!chosen.equals(desired)||!pending.isEmpty()))
                        prefs.edit().putString(owner,chosen).remove(pendingKey).apply();
                }
                complete.run();
            });
        }catch(Exception e){complete.run();}
    }
    static Boolean preferredDark(Activity a,String mode){
        if(!"ai".equals(mode)&&!"legacy".equals(mode))return null;
        String account=owner(mode);
        if(account.isEmpty())return null;
        String value=a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE).getString(account,"");
        return "dark".equals(value)?Boolean.TRUE:"light".equals(value)?Boolean.FALSE:null;
    }
    private static boolean replayDark(Activity a,String owner,JSONObject snapshot){
        String preference=a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE).getString(owner,"");
        return "dark".equals(preference)||(!"light".equals(preference)&&snapshot.optBoolean("dark"));
    }
    private static String document(JSONObject j,String nonce,boolean temporary,JSONArray rows,String route,boolean dark,String composerJs,String draft,String recentsJs){
        String root=classes(j.optString("rootClass")),body=classes(j.optString("bodyClass")),css=j.optString("css");
        // The original signed-in AI renderer switches its body.dark class.
        body=body.replaceAll("(?:^| )dark(?= |$)","").trim();
        if(dark)body=(body+" dark").trim();
        int scroll=Math.max(0,Math.min(1000000,j.optInt("scrollTop")));
        if(css.toLowerCase(Locale.ROOT).contains("</style"))css="";
        return "<!doctype html><html class=\""+(root+" p72ArchiveDrawerBoot").trim()+"\" style=\""+styleAttr(j.optString("rootStyle"))+"\"><head><meta charset=\"utf-8\">"+
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">"+
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src data: https://ai-offline.72virgin.invalid; style-src 'unsafe-inline'; script-src 'nonce-"+nonce+"'; connect-src 'none'; form-action 'none'; frame-src 'none'; base-uri 'none'\">"+
            "<style>"+css+"\n.p72-offline-label{position:fixed;bottom:env(safe-area-inset-bottom,0px);right:6px;z-index:2147483600;background:#222;color:#fff;border-radius:6px;padding:2px 6px;font:11px system-ui;pointer-events:none;opacity:.75}"+
            "[data-p72-image-missing]{background-color:#a6a6a626;border-radius:inherit;color:transparent;object-fit:contain}"+
            "html.p72ArchiveDrawerBoot #sidebar,html.p72ArchiveDrawerBoot #mainContainer,html.p72ArchiveDrawerBoot #backdrop{transition:none!important}"+
            "</style></head><body class=\""+body+"\" style=\""+styleAttr(j.optString("bodyStyle"))+"\""+(temporary?" data-p72-temp=\"1\"":"")+">"+j.optString("html")+
            "<span class=\"p72-offline-label\" role=\"status\">Offline</span>"+
            (!composerJs.isEmpty()?"<script nonce=\""+nonce+"\">"+composerJs+"("+scriptJson(JSONObject.quote(draft))+","+JSONObject.quote(route)+",false);</script>":"")+
            "<script nonce=\""+nonce+"\">"+(!temporary?OriginalAvatarArchive.RENDER+";\n"+OFFLINE_MEDIA+"\n":"")+OFFLINE_ACTIONS+"\n"+
            (!temporary&&rows!=null?"(function(){var HISTORY_ROWS="+scriptJson(rows.toString())+",HISTORY_MODE="+
                JSONObject.quote(historyMode(j,route))+",HISTORY_ROUTE="+JSONObject.quote(route)+";"+SIDEBAR_HISTORY+"})();":"")+recentsJs+"\n"+
            "requestAnimationFrame(function(){var c=document.getElementById('chatContainer');if(c)c.scrollTop="+scroll+";});</script></body></html>";
    }
    private static String styleAttr(String css){
        if(css.length()>12000||css.indexOf('<')>=0)return "";
        return css.replace("&","&amp;").replace("\"","&quot;");
    }
    private static final String OFFLINE_MESSAGE_ACTIONS=
        "function messageNotice(text){var n=document.querySelector('.p72-offline-label');if(!n)return;n.textContent=text;clearTimeout(n._p72Timer);n._p72Timer=setTimeout(function(){n.textContent='Offline';},1800);}"+
        "function localCopy(text){if(!text)return;function fallback(){var t=document.createElement('textarea');t.setAttribute('readonly','');t.style.cssText='position:fixed;left:-9999px;top:0';t.value=text;document.body.append(t);t.select();var ok=false;try{ok=document.execCommand('copy');}catch(e){}t.remove();messageNotice(ok?'Copied':'Copy unavailable');}"+
        "if(navigator.clipboard&&navigator.clipboard.writeText){try{navigator.clipboard.writeText(text).then(function(){messageNotice('Copied');},fallback);return;}catch(e){}}fallback();}"+
        "function messageAction(e){var target=e.target;if(!target.closest)return false;"+
        "var n=target.closest('#chatContainer [data-p72-action]');if(!n)return false;var x=n.getAttribute('data-p72-action');"+
        "if(!/^(copy-code|copy-response|code-expand|message-online)$/.test(x))return false;"+
        "e.preventDefault();e.stopImmediatePropagation();"+
        "if(x==='copy-code'){var block=n.closest('.p72-response-block'),code=block&&block.querySelector('.p72-block-body');if(code)localCopy(code.textContent);}"+
        "else if(x==='copy-response'){var msg=n.closest('.ai-message'),body=msg&&msg.querySelector('.ai-response');if(body){var clean=body.cloneNode(true);for(var c of clean.querySelectorAll('button,img,.p72-block-head,.message-actions,.image-actions'))c.remove();"+
        "clean.style.cssText='position:fixed;left:-9999px;top:0;width:'+Math.max(1,body.offsetWidth)+'px';document.body.append(clean);var text=clean.innerText.trim();clean.remove();localCopy(text);}}"+
        "else if(x==='code-expand'){var codeBlock=n.closest('.p72-code');if(codeBlock){var open=codeBlock.classList.toggle('p72-expanded');n.textContent=open?'Show less':'Show full code';n.setAttribute('aria-expanded',String(open));var contents=codeBlock.querySelector('.p72-block-body');if(contents&&!open)contents.scrollTop=0;}}"+
        "else messageNotice('Connect to the internet for this action');return true;}";

    private static final String OFFLINE_ACTIONS=
        "(function(){function menu(on){var s=document.getElementById('sidebar'),o=document.getElementById('backdrop'),m=document.getElementById('mainContainer'),t=document.getElementById('cgSidebar'),h=document.getElementById('headerToggle');"+
        "if(s)s.classList.toggle('open',on);if(o)o.classList.toggle('show',on);if(m)m.classList.toggle('cg-side-open',on);"+
        "if(t)t.setAttribute('aria-expanded',on?'true':'false');if(h)h.style.display=on?'none':'';}"+
        "menu(false);requestAnimationFrame(function(){document.documentElement.classList.remove('p72ArchiveDrawerBoot');});"+
        "var settingsTheme=document.querySelector('#cgFull #cgThemeSelect');"+
        "if(settingsTheme){for(var option of Array.from(settingsTheme.options)){var name=option.textContent.trim().toLowerCase();if(name==='light'||name==='dark')option.value=name;else option.remove();}"+
        "if(settingsTheme.options.length===2){settingsTheme.disabled=false;settingsTheme.removeAttribute('aria-disabled');}else settingsTheme=null;}"+
        "function paintTheme(dark){document.body.classList.toggle('dark',dark);var button=document.getElementById('themeBtn');if(button)button.textContent=dark?'☀️':'🌙';if(settingsTheme)settingsTheme.value=dark?'dark':'light';}"+
        "function setTheme(dark){paintTheme(dark);location.href='/open?theme='+(dark?'dark':'light');}"+
        "paintTheme(document.body.classList.contains('dark'));"+
        "if(settingsTheme)settingsTheme.addEventListener('change',function(){if(this.value==='light'||this.value==='dark')setTheme(this.value==='dark');});"+
        "if(document.body.hasAttribute('data-p72-temp')){menu(false);var main=document.getElementById('mainContainer'),box=document.getElementById('chatContainer'),settings=document.getElementById('cgFull');"+
        "for(var key of ['sidebarContent','cgPinnedContent']){var historyList=document.getElementById(key);if(historyList)historyList.textContent='';}"+
        "document.documentElement.classList.remove('cg-group-open','cg-group-route','cg-initial-home');"+
        "if(main){main.classList.remove('cg-started','cg-image-mode');main.classList.add('p72-temp-active');}if(settings)settings.hidden=true;"+
        "if(box){box.textContent='';var welcome=document.createElement('div');welcome.className='welcome-container p72-temp-welcome';"+
        "var h=document.createElement('h2');h.textContent='Temporary Chat';var p=document.createElement('p');p.style.cssText='max-width:none;font-size:14px';p.textContent=\"This chat won't appear in your history. Connect to the internet to start a new Temporary Chat.\";welcome.append(h,p);box.append(welcome);}"+
        "for(var id of ['cgTemp','tempChatBtn']){var b=document.getElementById(id);if(b){b.classList.add('active');b.removeAttribute('data-p72-route');b.setAttribute('data-p72-action','temporary-back');b.setAttribute('aria-label','Exit temporary chat');}}}"+
        OFFLINE_MESSAGE_ACTIONS+
        "document.addEventListener('click',function(e){if(messageAction(e))return;var n=e.target.closest('[data-p72-route],[data-p72-action],a,button,input[type=submit]');if(!n)return;"+
        "e.preventDefault();e.stopImmediatePropagation();var r=n.getAttribute('data-p72-route'),x=n.getAttribute('data-p72-action');"+
        "if(n.matches('#themeBtn,#sidebar button[title=\"Change theme\"],#p72Rail button[title=\"Change theme\"]'))setTheme(!document.body.classList.contains('dark'));"+
        "else if(r&&r.charAt(0)==='/'){menu(false);location.href='/open?path='+encodeURIComponent(r);}"+
        "else if(x==='history-online')location.href='/open?history=online';"+
        "else if(x==='settings-back')location.href='/open?back=settings';"+
        "else if(x==='temporary-back')location.href='/open?back=temporary';"+
        "else if(x==='sidebar-search'){var input=document.getElementById('cgHistorySearch');if(input){input.hidden=!input.hidden;"+
        "n.setAttribute('aria-expanded',String(!input.hidden));if(!input.hidden)input.focus();else{input.value='';input.dispatchEvent(new Event('input',{bubbles:true}));}}}"+
        "else if(x==='sidebar-toggle'){var s=document.getElementById('sidebar');if(!document.body.hasAttribute('data-p72-temp'))menu(!!s&&!s.classList.contains('open'));}else if(x==='sidebar-close')menu(false);},true);"+
        "var historySearch=document.getElementById('cgHistorySearch'),historyToggle=document.getElementById('cgSearchToggle');"+
        "if(historySearch&&historyToggle)historyToggle.setAttribute('aria-expanded',String(!historySearch.hidden));"+
        "document.addEventListener('input',function(e){var n=e.target,q=(n.value||'').toLowerCase().trim(),sel='';"+
        "if(n.id==='cgHistorySearch')sel='#sidebarContent .history-item,#cgPinnedContent .history-item';else if(n.classList.contains('p72AppSearch'))sel='#cgFull .p72AppRow';"+
        "if(sel)for(var row of document.querySelectorAll(sel)){var show=row.textContent.toLowerCase().includes(q);if(n.classList.contains('p72AppSearch'))row.style.display=show?'':'none';else row.hidden=!show;}});"+
        "document.addEventListener('submit',function(e){e.preventDefault();},true);})();";

    /** Only attached to the local default-deny archive WebView, never to a remote page. */
    private static final class OfflinePhotoActions {
        private final java.lang.ref.WeakReference<Activity> activity;
        private final Panel panel;
        OfflinePhotoActions(Activity a,Panel p){activity=new java.lang.ref.WeakReference<>(a);panel=p;}
        private boolean active(Activity a){
            State state=STATES.get(a);
            return state!=null&&state.panel==panel&&!a.isFinishing()&&!a.isDestroyed()&&
                panel.route!=null&&!settingsRoute(panel.route)&&!"/temporary".equals(panel.route)&&
                panel.owner.equals(owner(panel.mode));
        }
        @android.webkit.JavascriptInterface public void draft(String route,String value){
            Activity a=activity.get();
            if(a==null||route==null||value==null||value.length()>100000)return;
            a.runOnUiThread(()->{
                State state=STATES.get(a);
                if(state==null||state.panel!=panel||a.isDestroyed()||a.isFinishing()||
                    !route.equals(panel.route)||settingsRoute(route)||!panel.owner.equals(owner(panel.mode)))return;
                if(value.isEmpty())panel.drafts.remove(route);
                else{
                    panel.drafts.put(route,value);
                    while(panel.drafts.size()>8)panel.drafts.remove(panel.drafts.keySet().iterator().next());
                }
            });
        }
        @android.webkit.JavascriptInterface public void view(boolean open){
            Activity a=activity.get();if(a==null)return;
            a.runOnUiThread(()->{if(active(a))panel.imageOpen=open;});
        }
        @android.webkit.JavascriptInterface public void exportImage(String data,boolean share){
            Activity a=activity.get();if(a==null||data==null||data.length()>180000)return;
            int split=data.indexOf(',');
            if(split<1)return;
            String mime,ext;
            switch(data.substring(0,split)){
                case "data:image/png;base64": mime="image/png";ext=".png";break;
                case "data:image/jpeg;base64": mime="image/jpeg";ext=".jpg";break;
                case "data:image/webp;base64": mime="image/webp";ext=".webp";break;
                default:return;
            }
            a.runOnUiThread(()->{
                if(!active(a))return;
                if(Build.VERSION.SDK_INT<29){
                    Toast.makeText(a,"Offline image export needs Android 10 or later",Toast.LENGTH_SHORT).show();
                    return;
                }
                DISK.execute(()->write(a,data.substring(split+1),mime,ext,share));
            });
        }
        @android.annotation.TargetApi(29)
        private void write(Activity a,String payload,String mime,String extension,boolean share){
            Uri uri=null;
            android.content.ContentResolver resolver=a.getContentResolver();
            try{
                byte[] bytes=android.util.Base64.decode(payload,android.util.Base64.DEFAULT);
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                if(!mime.equals(opts.outMimeType)||opts.outWidth<1||opts.outHeight<1||
                   opts.outWidth>960||opts.outHeight>960)throw new IOException("Invalid saved image");
                android.content.ContentValues values=new android.content.ContentValues();
                values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"72Virgin-"+System.currentTimeMillis()+extension);
                values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,mime);
                values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/72Virgin");
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
                uri=resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
                if(uri==null)throw new IOException("No destination");
                try(OutputStream out=resolver.openOutputStream(uri)){if(out==null)throw new IOException("Cannot write");out.write(bytes);}
                values.clear();values.put(android.provider.MediaStore.Images.Media.IS_PENDING,0);
                resolver.update(uri,values,null,null);
                Uri ready=uri;
                a.runOnUiThread(()->{
                    if(a.isDestroyed()||a.isFinishing())return;
                    if(!share||!active(a)){
                        Toast.makeText(a,"Image saved to Pictures/72Virgin",Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try{
                        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_SEND);
                        intent.setType(mime);intent.putExtra(android.content.Intent.EXTRA_STREAM,ready);
                        intent.setClipData(android.content.ClipData.newUri(resolver,"Saved image",ready));
                        intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(android.content.Intent.createChooser(intent,"Share image"));
                    }catch(Exception e){
                        Toast.makeText(a,"Image saved. Sharing is unavailable",Toast.LENGTH_SHORT).show();
                    }
                });
            }catch(Exception e){
                if(uri!=null)try{resolver.delete(uri,null,null);}catch(Exception ignored){}
                a.runOnUiThread(()->{if(!a.isDestroyed())Toast.makeText(a,"Unable to save this image",Toast.LENGTH_SHORT).show();});
            }
        }
    }

    private static final String OFFLINE_MEDIA=
        "(function(){"+
        "var srcPattern=/^data:image\\/(png|jpeg|webp);base64,[a-z0-9+/=]+$/i, overlay=null;"+
        "var paths={"+
        "Close:'M6 6l12 12M18 6L6 18',"+
        "Download:'M12 3v12m-5-5 5 5 5-5M4 16v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4',"+
        "Share:'M12 16V3m-5 5 5-5 5 5M5 12H4v8h16v-8h-1'"+
        "};"+
        "function call(action,value){"+
        "if(!window.P72OfflinePhoto)return;"+
        "if(action==='view')window.P72OfflinePhoto.view(value);"+
        "else window.P72OfflinePhoto.exportImage(value,action==='share');"+
        "}"+
        "function close(){"+
        "if(!overlay)return false;"+
        "overlay.remove();overlay=null;document.documentElement.classList.remove('p72-editor-open');call('view',false);return true;"+
        "}"+
        "window.p72CloseOfflineImage=close;"+
        "function formatButton(label,action){"+
        "var b=document.createElement('button');b.type='button';b.title=label;b.setAttribute('aria-label',label);"+
        "var svg=document.createElementNS('http://www.w3.org/2000/svg','svg');"+
        "svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('width','22');svg.setAttribute('height','22');"+
        "svg.setAttribute('fill','none');svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','2');"+
        "svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');"+
        "var path=document.createElementNS(svg.namespaceURI,'path');path.setAttribute('d',paths[label]);svg.appendChild(path);"+
        "b.appendChild(svg);b.addEventListener('click',action,true);return b;"+
        "}"+
        "function valid(img){"+
        "var data=img&&img.getAttribute('src');"+
        "return data&&data.length<=180000&&srcPattern.test(data)?data:'';"+
        "}"+
        "function open(img){"+
        "var data=valid(img);if(!data)return;"+
        "close();"+
        "overlay=document.createElement('section');overlay.id='p72Editor';overlay.className='p72-native-view';"+
        "overlay.setAttribute('role','dialog');overlay.setAttribute('aria-modal','true');overlay.setAttribute('aria-label','Saved image');"+
        "var top=document.createElement('nav');top.className='p72-view-top';"+
        "top.append(formatButton('Close',close),formatButton('Download',function(){call('download',data);}),formatButton('Share',function(){call('share',data);}));"+
        "var stage=document.createElement('div');stage.className='p72-stage';"+
        "var picture=document.createElement('img');picture.src=data;picture.alt=img.alt||'Saved image';"+
        "picture.style.cssText='display:block;max-width:100%;max-height:100%;width:auto;height:auto;object-fit:contain';"+
        "stage.appendChild(picture);overlay.append(top,stage);document.body.appendChild(overlay);"+
        "document.documentElement.classList.add('p72-editor-open');call('view',true);"+
        "}"+
        "document.addEventListener('click',function(e){"+
        "var element=e.target.closest('#p72Editor.p72-native-view,'+"+
        "'#chatContainer img[data-p72-photo],#chatContainer .p72-photo-tools button');"+
        "if(!element)return;"+
        "if(element===overlay){"+
        "var b=e.target.closest('button');if(!b)return;"+
        "e.preventDefault();e.stopImmediatePropagation();"+
        "var label=b.getAttribute('aria-label');"+
        "if(label==='Close')close();"+
        "else if(label==='Download'||label==='Share'){"+
        "var data=valid(overlay.querySelector('img'));if(data)call(label==='Share'?'share':'download',data);"+
        "}"+
        "return;"+
        "}"+
        "e.preventDefault();e.stopImmediatePropagation();"+
        "if(element.tagName==='IMG'){open(element);return;}"+
        "var title=(element.getAttribute('aria-label')||element.title||'').toLowerCase();"+
        "var data=valid(element.closest('.p72-photo-card')?.querySelector('img'));"+
        "if(data&&title.includes('share'))call('share',data);"+
        "else if(data&&title.includes('download'))call('download',data);"+
        "},true);"+
        "document.addEventListener('keydown',function(e){"+
        "if(e.key==='Escape'&&close())e.preventDefault();"+
        "else if((e.key==='Enter'||e.key===' ')&&e.target.matches('img[data-p72-photo]')){e.preventDefault();open(e.target);}"+
        "},true);"+
        "})();";

    private static final String SIDEBAR_HISTORY=
        "function sidebarHistory(rows,mode,route){"+
        "  if(!Array.isArray(rows)||document.body.hasAttribute('data-p72-temp'))return;"+
        "  var recent=document.getElementById('sidebarContent'),pinned=document.getElementById('cgPinnedContent');"+
        "  if(!recent||!pinned)return;"+
        "  recent.textContent='';pinned.textContent='';"+
        "  var group=mode==='group', noun=group?'group':'chat', ns='http://www.w3.org/2000/svg';"+
        "  var icons={pin:'<path d=\"m16 3 5 5-4 2-3 5-2 2-5-5 2-2 5-3zM3 21l7-7\"/>',trash:'<path d=\"M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5\"/>',more:'<circle cx=\"5\" cy=\"12\" r=\"1\"/><circle cx=\"12\" cy=\"12\" r=\"1\"/><circle cx=\"19\" cy=\"12\" r=\"1\"/>'};"+
        "  if(group)icons.trash='<path d=\"M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7M14 10v7\"/>';"+
        "  function button(icon,name,actions){"+
        "    var b=document.createElement('button'), svg=document.createElementNS(ns,'svg');"+
        "    b.type='button';b.title=name;b.setAttribute('aria-label',name);"+
        "    b.setAttribute('aria-disabled','true');"+
        "    b.setAttribute('data-p72-action','history-online');"+
        "    svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('fill','none');"+
        "    svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','1.6');"+
        "    if(!group){svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');}"+
        "    svg.innerHTML=icons[icon];b.append(svg);actions.append(b);return b;"+
        "  }"+
        "  var lists=[document.createDocumentFragment(),document.createDocumentFragment()];"+
        "  for(var row of rows){"+
        "    if(!Array.isArray(row)||typeof row[0]!=='string'||typeof row[1]!=='string')continue;"+
        "    var item=document.createElement('div'),label=document.createElement('span'),actions=document.createElement('span');"+
        "    item.className='history-item';item.tabIndex=0;item.title=row[1];item.setAttribute('role','link');"+
        "    item.classList.toggle('cg-selected',row[0]===route);item.setAttribute('data-p72-route',row[0]);"+
        "    label.className='cg-history-title';label.textContent=row[1];actions.className='cg-history-actions';"+
        "    item.append(label,actions);"+
        "    var pin=button('pin',(row[2]?'Unpin ':'Pin ')+noun,actions);"+
        "    pin.classList.toggle('cg-pinned',!!row[2]);if(!group)pin.setAttribute('aria-pressed',String(!!row[2]));"+
        "    var trash=button('trash','Delete '+noun,actions);if(!group)trash.classList.add('cg-trash');"+
        "    button('more','More options',actions);"+
        "    lists[row[2]?1:0].append(item);"+
        "  }"+
        "  recent.append(lists[0]);pinned.append(lists[1]);"+
        "  if(!recent.children.length&&!pinned.children.length)recent.textContent=group?'No groups yet.':'No chat history yet.';"+
        "  document.addEventListener('keydown',function(e){"+
        "    if((e.key==='Enter'||e.key===' ')&&e.target.matches('.history-item[data-p72-route]')){e.preventDefault();e.target.click();}"+
        "  });"+
        "}"+
        "sidebarHistory(HISTORY_ROWS,HISTORY_MODE,HISTORY_ROUTE);";

    /** Consume one Back step in the offline AI screen, before leaving the surface. */
    static boolean goBackFromSettings(Activity a){
        State s=STATES.get(a);
        Panel p=s==null?null:s.panel;
        if(p==null||p.route==null||!p.owner.equals(owner(p.mode)))return false;
        if(p.imageOpen){
            p.imageOpen=false;
            p.offline.evaluateJavascript("window.p72CloseOfflineImage && window.p72CloseOfflineImage()",null);
            return true;
        }
        if("/temporary".equals(p.route)){
            openPreviousFromTemporary(a,p);
            return true;
        }
        if(!settingsRoute(p.route))return false;
        boolean toAi="/settings".equals(p.route);
        String next=toAi?p.beforeSettings:"/profile/edit".equals(p.route)?p.beforeEdit:
            "/settings/billing".equals(p.route)?p.beforeBilling:"/settings/appearance".equals(p.route)?p.beforeAppearance:"/settings";
        JSONObject data=replay(a,p.owner,next,p.settingsChrome);
        if(toAi&&data==null&&p.aiChrome!=null&&next.equals(p.aiRoute))data=p.aiChrome;
        if(toAi&&data==null&&"/".equals(next)&&p.aiChrome!=null&&"/".equals(p.aiRoute))data=p.aiChrome;
        if(data!=null)showPage(a,p,next,data);
        else Toast.makeText(a,"Open AI chat online once to save it",Toast.LENGTH_SHORT).show();
        return true;
    }

    private static void openPreviousFromTemporary(Activity a,Panel p){
        String next=p.beforeTemporary;
        JSONObject data=read(a,p.owner,next);
        if(data==null){next="/";data=read(a,p.owner,next);}
        if(data==null&&p.aiChrome!=null){next=p.aiRoute;data=p.aiChrome;}
        if(data!=null)showPage(a,p,next,data);
        else Toast.makeText(a,"Open AI chat online once to save it",Toast.LENGTH_SHORT).show();
    }
    private static void showPage(Activity a,Panel panel,String route,JSONObject j){
        if("/settings/billing".equals(route)&&!route.equals(panel.route))
            panel.beforeBilling="/settings/account".equals(panel.route)?"/settings/account":"/settings";
        if("/settings/appearance".equals(route)&&!route.equals(panel.route))
            panel.beforeAppearance="/settings/general".equals(panel.route)?"/settings/general":"/settings";
        if("/profile/edit".equals(route)){
            if("/settings/account".equals(panel.route)||"/profile".equals(panel.route))panel.beforeEdit=panel.route;
            else if(panel.route==null)panel.beforeEdit="/profile";
        }
        if(settingsRoute(route)&&panel.route!=null&&!settingsRoute(panel.route)&&!"/temporary".equals(panel.route))
            panel.beforeSettings=panel.route;
        else if(settingsRoute(route)&&panel.route==null){
            String previous=cleanRoute(j.optString("returnRoute"));
            if(!previous.isEmpty()&&!settingsRoute(previous)&&!"/temporary".equals(previous))panel.beforeSettings=previous;
        }
        if("/temporary".equals(route)&&panel.route!=null&&!settingsRoute(panel.route)&&!"/temporary".equals(panel.route))
            panel.beforeTemporary=panel.route;
        if("/temporary".equals(panel.route)&&!"/temporary".equals(route))panel.drafts.remove("/temporary");
        panel.route=route;panel.retryAt=0;panel.checking=false;panel.imageOpen=false;
        panel.settingsChrome=j;
        if(!settingsRoute(route)&&!"/temporary".equals(route)){panel.aiRoute=route;panel.aiChrome=j;}
        String nonce=UUID.randomUUID().toString().replace("-","");
        boolean temporary="/temporary".equals(route);
        JSONArray rows=temporary?null:readHistory(a,panel.owner,historyMode(j,route));
        if(rows==null&&!temporary)rows=j.optJSONArray("historyRows");
        boolean dark=replayDark(a,panel.owner,j);
        panel.offline.setBackgroundColor(dark?0xff212121:0xffffffff);
        VoicePlayerStyler.paintWindowCanvas(a,dark?0xff212121:0xffffffff);
        JSONObject page=j;
        if(!temporary)try{
            page=new JSONObject(j.toString());
            page.put("html",OriginalAvatarArchive.decorate(a,panel.owner,j.optString("html"),LOCAL));
        }catch(Exception ignored){page=j;}
        panel.offline.loadDataWithBaseURL(LOCAL+"/",document(page,nonce,temporary,rows,route,dark,
            settingsRoute(route)?"":composer(a),panel.drafts.getOrDefault(route,""),recentsScript(a)),"text/html","UTF-8",null);
    }
    static boolean show(Activity a,WebView live,String mode){
        if(a.isDestroyed()||a.isFinishing())return false;
        final State s=state(a);
        if((mode==null||mode.isEmpty())&&s.panel!=null)mode=s.panel.mode;
        if(mode==null||mode.isEmpty())return false;
        final String owner=owner(mode);
        if(s.panel!=null&&!s.panel.owner.equals(owner))hide(a);
        if(keepTemporary(a,live,mode))return true;
        if(s.panel!=null)return true;
        if(owner.isEmpty())return false;
        String route=routeFor(mode,live==null?null:live.getUrl());
        if(route.isEmpty()||"/temporary".equals(route))route=last(a,owner);
        if(route.isEmpty())route="/";
        JSONObject data=replay(a,owner,route,null);
        if(data==null&&!"/".equals(route)){route="/";data=read(a,owner,route);}
        if(data==null)return false;
        View decor=a.getWindow().getDecorView();
        if(!(decor instanceof FrameLayout))return false;
        WebView panelView=new WebView(a);panelView.setTag("offline-local-view");
        panelView.getSettings().setAllowFileAccess(false);
        panelView.getSettings().setAllowContentAccess(false);
        panelView.getSettings().setJavaScriptEnabled(true);
        panelView.getSettings().setDomStorageEnabled(false);
        if(live!=null){
            android.webkit.WebSettings original=live.getSettings(), replay=panelView.getSettings();
            replay.setUseWideViewPort(original.getUseWideViewPort());
            replay.setLoadWithOverviewMode(original.getLoadWithOverviewMode());
            replay.setTextZoom(original.getTextZoom());
            replay.setDefaultFontSize(original.getDefaultFontSize());
            replay.setMinimumFontSize(original.getMinimumFontSize());
            replay.setStandardFontFamily(original.getStandardFontFamily());
        }
        panelView.setBackgroundColor(replayDark(a,owner,data)?0xff212121:0xffffffff);
        final Panel panel=new Panel(panelView,mode,owner,(ViewGroup)decor,live);
        panelView.addJavascriptInterface(new OfflinePhotoActions(a,panel),"P72OfflinePhoto");
        panelView.setWebViewClient(new WebViewClient(){
            private boolean go(Uri u){
                if(!"https".equals(u.getScheme())||!"ai-offline.72virgin.invalid".equals(u.getHost())||
                        !"/open".equals(u.getPath())||!panel.owner.equals(owner(panel.mode)))return true;
                String theme=u.getQueryParameter("theme");
                if(theme!=null){
                    if("dark".equals(theme)||"light".equals(theme)){
                        a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE).edit().putString(panel.owner,theme)
                            .putString("pending:"+panel.owner,UUID.randomUUID().toString()).apply();
                        panel.offline.setBackgroundColor("dark".equals(theme)?0xff212121:0xffffffff);
                        VoicePlayerStyler.paintWindowCanvas(a,"dark".equals(theme)?0xff212121:0xffffffff);
                    }
                    return true;
                }
                if("online".equals(u.getQueryParameter("history"))){
                    Toast.makeText(a,"Connect to the internet to manage AI chats",Toast.LENGTH_SHORT).show();
                    return true;
                }
                if("settings".equals(u.getQueryParameter("back"))){
                    goBackFromSettings(a);
                    return true;
                }
                if("temporary".equals(u.getQueryParameter("back"))){
                    if("/temporary".equals(panel.route))openPreviousFromTemporary(a,panel);
                    return true;
                }
                String route=cleanRoute(u.getQueryParameter("path"));
                if(route.isEmpty())return true;
                if("/temporary".equals(route)){
                    JSONObject shell=panel.owner.equals(s.liveOwner)?s.temporaryShell:null;
                    if(shell==null)shell=read(a,panel.owner,"/");
                    if(shell==null)shell=read(a,panel.owner,panel.route);
                    if(shell!=null)showPage(a,panel,route,shell);
                    else Toast.makeText(a,"Temporary Chat needs internet to start",Toast.LENGTH_SHORT).show();
                    return true;
                }
                JSONObject saved=replay(a,panel.owner,route,panel.settingsChrome);
                if(saved!=null)showPage(a,panel,route,saved);
                else Toast.makeText(a,"Open this page online once to save it",Toast.LENGTH_SHORT).show();
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){if(r.isForMainFrame())return go(r.getUrl());return true;}
            @Override public boolean shouldOverrideUrlLoading(WebView w,String u){return go(Uri.parse(u));}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                String protocol=r.getUrl().getScheme();
                if("data".equals(protocol))return null;
                Uri u=r.getUrl();
                String path=u.getPath();
                if("https".equals(protocol)&&"ai-offline.72virgin.invalid".equals(u.getHost())&&path!=null&&
                   path.matches("/original-avatar/[a-f0-9]{16}")&&panel.owner.equals(owner(panel.mode))){
                    WebResourceResponse response=OriginalAvatarArchive.response(a,panel.owner,path.substring(path.lastIndexOf('/')+1));
                    if(response!=null)return response;
                }
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        if(live!=null)live.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // Match the original WebView window rectangle, not edge-to-edge decor.
        panel.decor.addView(panelView,new FrameLayout.LayoutParams(live==null?-1:0,live==null?-1:0));
        if(live!=null){
            panel.layout=()->fit(panel);
            panel.decor.getViewTreeObserver().addOnGlobalLayoutListener(panel.layout);
            fit(panel);
        }
        s.panel=panel;
        showPage(a,panel,route,data);
        return true;
    }

    private static void fit(Panel p){
        View live=p.original;
        if(live==null||live.getWidth()<1||live.getHeight()<1)return;
        int[] host=new int[2], source=new int[2];
        p.decor.getLocationInWindow(host);live.getLocationInWindow(source);
        FrameLayout.LayoutParams old=(FrameLayout.LayoutParams)p.offline.getLayoutParams();
        int x=source[0]-host[0],y=source[1]-host[1],w=live.getWidth(),h=live.getHeight();
        if(old.width==w&&old.height==h&&old.leftMargin==x&&old.topMargin==y)return;
        FrameLayout.LayoutParams next=new FrameLayout.LayoutParams(w,h,android.view.Gravity.TOP|android.view.Gravity.LEFT);
        next.leftMargin=x;next.topMargin=y;p.offline.setLayoutParams(next);
    }

    private static final String LIVE_READY="(function(){if(document.readyState!=='complete'||!document.body)return '';"+
        "if(document.querySelector('.guest-shell,#guestSide'))return 'guest';"+
        "if(!document.querySelector('#cgHeader')||!document.querySelector('#chatContainer')||!document.querySelector('#sidebarContent'))return '';"+
        "if(typeof cgInitialLoading!=='undefined'&&cgInitialLoading)return '';"+
        "if(location.pathname.startsWith('/settings')&&document.querySelector('#cgFull')?.hidden)return '';"+
        "return 'signed';})()";
    private static void restoreOfflineDraft(Activity a,Panel p,WebView w,String route,Runnable complete){
        String draft=p.drafts.get(route),account=identity(p.mode,p.owner),url=w.getUrl();
        if(draft==null||draft.isEmpty()||account.isEmpty()||settingsRoute(route)||url==null){complete.run();return;}
        String script="(function(d,u,id){if(location.origin!=='https://chat.72virgin.com'||location.href!==u||"+
            "typeof salaamHistoryScope72!=='string'||salaamHistoryScope72!==id||document.querySelector('.guest-shell,#guestSide'))return;"+
            "var i=document.querySelector('#mainContainer #userInput');if(i&&!i.value){i.value=d;i.dispatchEvent(new Event('input',{bubbles:true}));}})("+
            JSONObject.quote(draft)+","+JSONObject.quote(url)+","+JSONObject.quote(account)+")";
        try{w.evaluateJavascript(script,result->complete.run());}catch(Exception e){complete.run();}
    }
    static boolean reconnect(Activity a,WebView live){
        State s=STATES.get(a);
        if(s==null||s.panel==null||live==null)return false;
        final Panel p=s.panel;
        if(!p.owner.equals(owner(p.mode))){hide(a);return false;}
        if(p.imageOpen)return true;
        final String wanted=p.route,current=routeFor(p.mode,live.getUrl());
        long now=SystemClock.elapsedRealtime();
        if(!wanted.equals(current)&&(p.retryAt==0||now-p.retryAt>RETRY_AFTER)){
            p.retryAt=now;
            live.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            live.loadUrl(liveUrl(p.mode,wanted));
            return true;
        }
        if(!wanted.equals(current)||p.checking)return true;
        p.checking=true;
        try{
            live.evaluateJavascript(LIVE_READY,result->{
                if(a.isDestroyed()||s.panel!=p||!wanted.equals(p.route)||!wanted.equals(routeFor(p.mode,live.getUrl()))){p.checking=false;return;}
                if("\"guest\"".equals(result)){p.checking=false;hide(a);live.loadUrl(domain(p.mode)+("legacy".equals(p.mode)?"/chat":"/"));return;}
                if(!"\"signed\"".equals(result)){
                    p.checking=false;
                    if(p.retryAt==0||SystemClock.elapsedRealtime()-p.retryAt>RETRY_AFTER){
                        p.retryAt=SystemClock.elapsedRealtime();
                        live.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
                        live.evaluateJavascript("(function(){return !document.body||!!document.querySelector('#main-frame-error,.cf-error-code,#challenge-form')||(!document.querySelector('#cgHeader')&&(document.body.innerText||'').trim().length<15);})()",blank->{
                            if("true".equals(blank)&&!p.imageOpen&&!a.isDestroyed()&&s.panel==p&&wanted.equals(p.route)&&wanted.equals(routeFor(p.mode,live.getUrl())))live.reload();
                        });
                    }
                    return;
                }
                p.offline.evaluateJavascript("(function(){var c=document.getElementById('chatContainer');return c?Math.round(c.scrollTop||0):0;})()",position->{
                if(a.isDestroyed()||s.panel!=p||p.imageOpen||!wanted.equals(p.route)){p.checking=false;return;}
                int y=0;try{y=Math.max(0,Math.min(1000000,Integer.parseInt(position)));}catch(Exception ignored){}
                final int scroll=y;
                live.evaluateJavascript("(function(){var c=document.getElementById('chatContainer');if(c)c.scrollTop="+scroll+";})()",applied->
                syncLiveTheme(a,live,p.mode,p.owner,()->restoreOfflineDraft(a,p,live,wanted,()->{
                p.checking=false;
                if(a.isDestroyed()||s.panel!=p||!p.owner.equals(owner(p.mode))||
                   !wanted.equals(p.route)||!wanted.equals(routeFor(p.mode,live.getUrl())))return;
                if(Build.VERSION.SDK_INT>=23)live.postVisualStateCallback(72,new WebView.VisualStateCallback(){
                    @Override public void onComplete(long id){
                        if(!a.isDestroyed()&&s.panel==p&&p.owner.equals(owner(p.mode))&&
                           !p.imageOpen&&wanted.equals(p.route)&&wanted.equals(routeFor(p.mode,live.getUrl())))hide(a);
                    }
                });else hide(a);
                })));
                });
            });
        }catch(Exception ignored){p.checking=false;}
        return true;
    }
    static void hide(Activity a){
        State s=STATES.get(a);if(s==null||s.panel==null)return;
        Panel p=s.panel;s.panel=null;
        if(p.original!=null)p.original.setImportantForAccessibility(p.oldA11y);
        if(p.layout!=null&&p.decor.getViewTreeObserver().isAlive())p.decor.getViewTreeObserver().removeOnGlobalLayoutListener(p.layout);
        p.decor.removeView(p.offline);
        p.offline.removeJavascriptInterface("P72OfflinePhoto");
        p.offline.stopLoading();p.offline.destroy();
    }
    static void release(Activity a){hide(a);STATES.remove(a);}
}

