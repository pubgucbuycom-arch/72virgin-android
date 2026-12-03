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
    private static String captureAsset;
    private static JSONObject settingsPanels;
    private static final class State {
        String previousUrl="", liveOwner="", liveRoute="", temporaryUrl="";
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
        String beforeSettings="/";
        JSONObject settingsChrome,aiChrome;
        String aiRoute="/";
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
    private static String owner(String mode){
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
            return hash(mode+"\n"+id+"\n"+remember);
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
    static void capture(Activity a,WebView live,String mode){
        if(live==null||mode==null||mode.isEmpty())return;
        final String url=live.getUrl(),route=routeFor(mode,url),owner=owner(mode);
        if(route.isEmpty()||owner.isEmpty())return;
        State state=state(a);
        long now=SystemClock.elapsedRealtime();
        if(state.capturing||(url.equals(state.previousUrl)&&now-state.capturedAt<UPDATE_EVERY))return;
        String asset=asset(a);if(asset.isEmpty())return;
        state.previousUrl=url;state.capturedAt=now;state.capturing=true;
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
        return live!=null&&state!=null&&!state.temporaryUrl.isEmpty()&&
            state.temporaryUrl.equals(live.getUrl())&&"/temporary".equals(routeFor(mode,live.getUrl()))&&
            !state.liveOwner.isEmpty()&&state.liveOwner.equals(owner(mode));
    }
    static boolean hasPanel(Activity a){
        State s=STATES.get(a);return s!=null&&s.panel!=null;
    }
    private static String classes(String value){
        return value!=null&&value.length()<500&&value.matches("[A-Za-z0-9_ -]*")?value:"";
    }
    private static final String THEME_STORE="p72-ai-offline-theme";
    private static boolean replayDark(Activity a,String owner,JSONObject snapshot){
        String preference=a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE).getString(owner,"");
        return "dark".equals(preference)||(!"light".equals(preference)&&snapshot.optBoolean("dark"));
    }
    private static String document(JSONObject j,String nonce,boolean temporary,JSONArray rows,String route,boolean dark){
        String root=classes(j.optString("rootClass")),body=classes(j.optString("bodyClass")),css=j.optString("css");
        // The original signed-in AI renderer switches its body.dark class.
        body=body.replaceAll("(?:^| )dark(?= |$)","").trim();
        if(dark)body=(body+" dark").trim();
        int scroll=Math.max(0,Math.min(1000000,j.optInt("scrollTop")));
        if(css.toLowerCase(Locale.ROOT).contains("</style"))css="";
        return "<!doctype html><html class=\""+root+"\" style=\""+styleAttr(j.optString("rootStyle"))+"\"><head><meta charset=\"utf-8\">"+
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">"+
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'; script-src 'nonce-"+nonce+"'; connect-src 'none'; form-action 'none'; frame-src 'none'; base-uri 'none'\">"+
            "<style>"+css+"\n.p72-offline-label{position:fixed;bottom:env(safe-area-inset-bottom,0px);right:6px;z-index:2147483600;background:#222;color:#fff;border-radius:6px;padding:2px 6px;font:11px system-ui;pointer-events:none;opacity:.75}"+
            "[data-p72-image-missing]{background-color:#a6a6a626;border-radius:inherit;color:transparent;object-fit:contain}"+
            "</style></head><body class=\""+body+"\" style=\""+styleAttr(j.optString("bodyStyle"))+"\""+(temporary?" data-p72-temp=\"1\"":"")+">"+j.optString("html")+
            "<span class=\"p72-offline-label\" role=\"status\">Offline</span>"+
            "<script nonce=\""+nonce+"\">"+OFFLINE_ACTIONS+"\n"+
            (!temporary&&rows!=null?"(function(){var HISTORY_ROWS="+scriptJson(rows.toString())+",HISTORY_MODE="+
                JSONObject.quote(historyMode(j,route))+",HISTORY_ROUTE="+JSONObject.quote(route)+";"+SIDEBAR_HISTORY+"})();":"")+
            "requestAnimationFrame(function(){var c=document.getElementById('chatContainer');if(c)c.scrollTop="+scroll+";});</script></body></html>";
    }
    private static String styleAttr(String css){
        if(css.length()>12000||css.indexOf('<')>=0)return "";
        return css.replace("&","&amp;").replace("\"","&quot;");
    }
    private static final String OFFLINE_ACTIONS=
        "(function(){function menu(on){var s=document.getElementById('sidebar'),o=document.getElementById('backdrop'),m=document.getElementById('mainContainer'),t=document.getElementById('cgSidebar'),h=document.getElementById('headerToggle');"+
        "if(s)s.classList.toggle('open',on);if(o)o.classList.toggle('show',on);if(m)m.classList.toggle('cg-side-open',on);"+
        "if(t)t.setAttribute('aria-expanded',on?'true':'false');if(h)h.style.display=on?'none':'';}"+
        "var settingsTheme=document.querySelector('#cgFull #cgThemeSelect');"+
        "if(settingsTheme){for(var option of Array.from(settingsTheme.options)){var name=option.textContent.trim().toLowerCase();if(name==='light'||name==='dark')option.value=name;else option.remove();}"+
        "if(settingsTheme.options.length===2){settingsTheme.disabled=false;settingsTheme.removeAttribute('aria-disabled');}else settingsTheme=null;}"+
        "function paintTheme(dark){document.body.classList.toggle('dark',dark);var button=document.getElementById('themeBtn');if(button)button.textContent=dark?'☀️':'🌙';if(settingsTheme)settingsTheme.value=dark?'dark':'light';}"+
        "function setTheme(dark){paintTheme(dark);location.href='/open?theme='+(dark?'dark':'light');}"+
        "paintTheme(document.body.classList.contains('dark'));"+
        "if(settingsTheme)settingsTheme.addEventListener('change',function(){if(this.value==='light'||this.value==='dark')setTheme(this.value==='dark');});"+
        "if(document.body.hasAttribute('data-p72-temp')){menu(false);var main=document.getElementById('mainContainer'),box=document.getElementById('chatContainer'),settings=document.getElementById('cgFull');"+
        "for(var key of ['sidebarContent','cgPinnedContent']){var historyList=document.getElementById(key);if(historyList)historyList.textContent='';}"+
        "if(main){main.classList.remove('cg-started');main.classList.add('p72-temp-active');}if(settings)settings.hidden=true;"+
        "if(box){box.textContent='';var welcome=document.createElement('div');welcome.className='welcome-container p72-temp-welcome';"+
        "var h=document.createElement('h2');h.textContent='Temporary Chat';var p=document.createElement('p');p.textContent='This chat will not appear in history. Connect to the internet to start.';welcome.append(h,p);box.append(welcome);}"+
        "for(var id of ['cgTemp','tempChatBtn']){var b=document.getElementById(id);if(b){b.classList.add('active');b.setAttribute('data-p72-route','/');b.setAttribute('aria-label','Exit temporary chat');}}}"+
        "document.addEventListener('click',function(e){var n=e.target.closest('[data-p72-route],[data-p72-action],a,button,input[type=submit]');if(!n)return;"+
        "e.preventDefault();e.stopImmediatePropagation();var r=n.getAttribute('data-p72-route'),x=n.getAttribute('data-p72-action');"+
        "if(n.matches('#themeBtn,#sidebar button[title=\"Change theme\"],#p72Rail button[title=\"Change theme\"]'))setTheme(!document.body.classList.contains('dark'));"+
        "else if(r&&r.charAt(0)==='/')location.href='/open?path='+encodeURIComponent(r);"+
        "else if(x==='history-online')location.href='/open?history=online';"+
        "else if(x==='settings-back')location.href='/open?back=settings';"+
        "else if(x==='sidebar-search'){var input=document.getElementById('cgHistorySearch');if(input)input.hidden=!input.hidden;}"+
        "else if(x==='sidebar-toggle'){var s=document.getElementById('sidebar');if(!document.body.hasAttribute('data-p72-temp'))menu(!!s&&!s.classList.contains('open'));}else if(x==='sidebar-close')menu(false);},true);"+
        "document.addEventListener('input',function(e){var n=e.target,q=(n.value||'').toLowerCase().trim(),sel='';"+
        "if(n.id==='cgHistorySearch')sel='#sidebarContent .history-item,#cgPinnedContent .history-item';else if(n.classList.contains('p72AppSearch'))sel='#cgFull .p72AppRow';"+
        "if(sel)for(var row of document.querySelectorAll(sel))row.hidden=!row.textContent.toLowerCase().includes(q);});"+
        "document.addEventListener('submit',function(e){e.preventDefault();},true);})();";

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

    /** Consume one Back step in the offline settings route hierarchy. Do not exit AI here. */
    static boolean goBackFromSettings(Activity a){
        State s=STATES.get(a);
        Panel p=s==null?null:s.panel;
        if(p==null||p.route==null||!settingsRoute(p.route)||!p.owner.equals(owner(p.mode)))return false;
        boolean toAi="/settings".equals(p.route);
        String next=toAi?p.beforeSettings:"/profile/edit".equals(p.route)?"/profile":"/settings";
        JSONObject data=replay(a,p.owner,next,p.settingsChrome);
        if(data==null&&toAi&&!"/".equals(next)){
            next="/";
            data=read(a,p.owner,next);
        }
        if(data==null&&toAi&&p.aiChrome!=null){
            next=p.aiRoute;
            data=p.aiChrome;
        }
        if(data!=null)showPage(a,p,next,data);
        else Toast.makeText(a,"Open AI chat online once to save it",Toast.LENGTH_SHORT).show();
        return true;
    }

    private static void showPage(Activity a,Panel panel,String route,JSONObject j){
        if(settingsRoute(route)&&panel.route!=null&&!settingsRoute(panel.route))
            panel.beforeSettings=panel.route;
        panel.route=route;panel.retryAt=0;panel.checking=false;
        panel.settingsChrome=j;
        if(!settingsRoute(route)&&!"/temporary".equals(route)){panel.aiRoute=route;panel.aiChrome=j;}
        String nonce=UUID.randomUUID().toString().replace("-","");
        boolean temporary="/temporary".equals(route);
        JSONArray rows=temporary?null:readHistory(a,panel.owner,historyMode(j,route));
        if(rows==null&&!temporary)rows=j.optJSONArray("historyRows");
        boolean dark=replayDark(a,panel.owner,j);
        panel.offline.setBackgroundColor(dark?0xff212121:0xffffffff);
        panel.offline.loadDataWithBaseURL(LOCAL+"/",document(j,nonce,temporary,rows,route,dark),"text/html","UTF-8",null);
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
        panelView.setWebViewClient(new WebViewClient(){
            private boolean go(Uri u){
                if(!"https".equals(u.getScheme())||!"ai-offline.72virgin.invalid".equals(u.getHost())||
                        !"/open".equals(u.getPath())||!panel.owner.equals(owner(panel.mode)))return true;
                String theme=u.getQueryParameter("theme");
                if(theme!=null){
                    if("dark".equals(theme)||"light".equals(theme)){
                        a.getSharedPreferences(THEME_STORE,Context.MODE_PRIVATE).edit().putString(panel.owner,theme).apply();
                        panel.offline.setBackgroundColor("dark".equals(theme)?0xff212121:0xffffffff);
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
    static boolean reconnect(Activity a,WebView live){
        State s=STATES.get(a);
        if(s==null||s.panel==null||live==null)return false;
        final Panel p=s.panel;
        if(!p.owner.equals(owner(p.mode))){hide(a);return false;}
        final String wanted=p.route,current=routeFor(p.mode,live.getUrl());
        long now=SystemClock.elapsedRealtime();
        if((p.retryAt==0||now-p.retryAt>RETRY_AFTER)&&(!wanted.equals(current)||p.retryAt==0)){
            p.retryAt=now;
            live.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
            live.loadUrl(liveUrl(p.mode,wanted));
            return true;
        }
        if(!wanted.equals(current)||p.checking)return true;
        p.checking=true;
        try{
            live.evaluateJavascript(LIVE_READY,result->{
                p.checking=false;
                if(a.isDestroyed()||s.panel!=p||!wanted.equals(p.route)||!wanted.equals(routeFor(p.mode,live.getUrl())))return;
                if("\"guest\"".equals(result)){hide(a);live.loadUrl(domain(p.mode)+("legacy".equals(p.mode)?"/chat":"/"));return;}
                if(!"\"signed\"".equals(result))return;
                if(Build.VERSION.SDK_INT>=23)live.postVisualStateCallback(72,new WebView.VisualStateCallback(){
                    @Override public void onComplete(long id){
                        if(!a.isDestroyed()&&s.panel==p&&p.owner.equals(owner(p.mode))&&
                           wanted.equals(p.route)&&wanted.equals(routeFor(p.mode,live.getUrl())))hide(a);
                    }
                });else hide(a);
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
        p.offline.stopLoading();p.offline.destroy();
    }
    static void release(Activity a){hide(a);STATES.remove(a);}
}
