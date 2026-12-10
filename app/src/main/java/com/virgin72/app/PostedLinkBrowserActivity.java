package com.virgin72.app;

import android.app.Activity;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/** Plain web links from trusted 72Virgin pages. This activity has no application JS bridges. */
public final class PostedLinkBrowserActivity extends Activity {
    private static final String URL = "posted-link";
    private static final Set<String> ORIGINS = new HashSet<>(Arrays.asList(
        "https://72virgin.com", "https://www.72virgin.com", "https://chat.72virgin.com"
    ));
    private static final WeakHashMap<WebView, Boolean> INSTALLED = new WeakHashMap<>();
    private static final String HOOK =
        "(function(){if(window.top!==window||window.__p72PostedLinks||!window.P72PostedLinkV1)return;" +
        "window.__p72PostedLinks=true;document.addEventListener('click',function(e){" +
        "if(!navigator.onLine||!e.isTrusted||e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;" +
        "var a=e.target&&e.target.closest&&e.target.closest('a[href]');if(!a||a.hasAttribute('download'))return;" +
        "try{var u=new URL(a.href);if(!/^https?:$/.test(u.protocol)||u.username||u.password)return;" +
        "var h=u.hostname.toLowerCase();if(h==='72virgin.com'||h.endsWith('.72virgin.com')||" +
        "h==='accounts.google.com'||h==='paypal.me'||h==='paypal.com'||h.endsWith('.paypal.com')||" +
        "h==='razorpay.com'||h.endsWith('.razorpay.com')||h==='phonepe.com'||h.endsWith('.phonepe.com')||" +
        "h==='cashfree.com'||h.endsWith('.cashfree.com'))return;" +
        "window.P72PostedLinkV1.postMessage(u.href);e.preventDefault();e.stopImmediatePropagation();}catch(_){}}" +
        ",true);})();";

    static boolean isBrowserProcess() {
        if (Build.VERSION.SDK_INT < 28) return false;
        return (Application.getProcessName().endsWith(":postedlinks"));
    }

    private static final WeakHashMap<Activity, Runnable> PENDING = new WeakHashMap<>();

    private static final WeakHashMap<Activity, android.net.ConnectivityManager.NetworkCallback>
        NETWORK = new WeakHashMap<>();

    private static android.net.ConnectivityManager connectivity(Activity a) {
        return (android.net.ConnectivityManager)
            a.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
    }

    private static boolean online(Activity a) {
        try {
            android.net.ConnectivityManager cm = connectivity(a);
            android.net.Network current = cm == null ? null : cm.getActiveNetwork();
            android.net.NetworkCapabilities caps = current == null ? null : cm.getNetworkCapabilities(current);
            return caps != null
                && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static void prepare(Activity activity) {
        if (Build.VERSION.SDK_INT < 28 ||
            !"com.virgin72.app.MainActivity".equals(activity.getClass().getName())) return;

        if (!online(activity)) {
            waitForOnline(activity);
            return;
        }
        schedule(activity, true);
    }

    private static void schedule(Activity activity, boolean retryOnce) {
        if (PENDING.containsKey(activity)) return;
        View decor = activity.getWindow().getDecorView();
        Runnable task = () -> {
            PENDING.remove(activity);
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (!online(activity)) {
                waitForOnline(activity);
                return;
            }
            WebView web = activity.hasWindowFocus() ? findLive(decor) : null;
            if (web != null) install(activity, web);
            else if (retryOnce) schedule(activity, false);
        };
        // Defer until the existing warm/cold chat restore has had a chance to draw.
        PENDING.put(activity, task);
        if (!decor.postDelayed(task, retryOnce ? 1200L : 2000L)) PENDING.remove(activity);
    }

    private static void waitForOnline(Activity activity) {
        if (NETWORK.containsKey(activity)) return;
        try {
            android.net.ConnectivityManager cm = connectivity(activity);
            if (cm == null) return;
            WeakReference<Activity> owner = new WeakReference<>(activity);
            android.net.ConnectivityManager.NetworkCallback callback =
                new android.net.ConnectivityManager.NetworkCallback() {
                    @Override public void onCapabilitiesChanged(android.net.Network network,
                            android.net.NetworkCapabilities capabilities) {
                        if (!capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return;
                        Activity a = owner.get();
                        if (a == null) return;
                        a.runOnUiThread(() -> {
                            if (NETWORK.get(a) != this || !online(a)) return;
                            unwatch(a);
                            schedule(a, true);
                        });
                    }
                };
            NETWORK.put(activity, callback);
            try {
                cm.registerDefaultNetworkCallback(callback);
            } catch (RuntimeException ignored) { NETWORK.remove(activity); }
        } catch (RuntimeException ignored) { /* Offline mode does not depend on this feature. */ }
    }

    private static void unwatch(Activity activity) {
        android.net.ConnectivityManager.NetworkCallback callback = NETWORK.remove(activity);
        if (callback == null) return;
        try {
            android.net.ConnectivityManager cm = connectivity(activity);
            if (cm != null) cm.unregisterNetworkCallback(callback);
        } catch (RuntimeException ignored) {}
    }

    static void suspend(Activity activity) {
        unwatch(activity);
        Runnable task = PENDING.remove(activity);
        if (task != null) activity.getWindow().getDecorView().removeCallbacks(task);
    }

    private static WebView findLive(View v) {
        if ("offline-local-view".equals(v.getTag()) || !v.isShown()) return null;
        if (v instanceof WebView) {
            WebView w = (WebView) v;
            String url = w.getUrl();
            return url != null && trustedOrigin(Uri.parse(url)) ? w : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) {
                WebView hit=findLive(group.getChildAt(i));
                if(hit!=null)return hit;
            }
        }
        return null;
    }

    private static boolean trustedOrigin(Uri uri) {
        if (uri==null || !"https".equalsIgnoreCase(uri.getScheme()) ||
                (uri.getPort()!=-1 && uri.getPort()!=443)) return false;
        String host=uri.getHost();
        return host!=null && ORIGINS.contains("https://"+host.toLowerCase(Locale.ROOT));
    }

    private static void install(Activity activity, WebView w) {
        if (w==null || !androidx.webkit.WebViewFeature.isFeatureSupported(
                androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)) return;
        if (Boolean.TRUE.equals(INSTALLED.get(w))) return;
        if (INSTALLED.containsKey(w)) {
            w.evaluateJavascript(HOOK,null); // Older WebView: only once on an online resume.
            return;
        }
        try {
            WeakReference<Activity> owner=new WeakReference<>(activity);
            androidx.webkit.WebViewCompat.addWebMessageListener(w,"P72PostedLinkV1",ORIGINS,
                (view,message,origin,isMainFrame,reply) -> {
                    Activity a=owner.get();
                    if (!isMainFrame || a==null || a.isFinishing() || !a.hasWindowFocus()
                            || !trustedOrigin(origin) || view.getUrl()==null ||
                            !trustedOrigin(Uri.parse(view.getUrl()))) return;
                    String link=message.getData();
                    if (!validLink(link) || nativeFlow(Uri.parse(link))) return;
                    a.startActivity(new Intent(a,PostedLinkBrowserActivity.class).putExtra(URL,link));
                });
            INSTALLED.put(w,false);
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                try {
                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(w,HOOK,ORIGINS);
                    INSTALLED.put(w,true);
                } catch (RuntimeException ignored) { /* Keep the resume-only fallback. */ }
            }
        } catch (RuntimeException ignored) { return; }
        if (w.getUrl()!=null && trustedOrigin(Uri.parse(w.getUrl()))) w.evaluateJavascript(HOOK,null);
    }

    static boolean validLink(String s) {
        if (s==null || s.length()>12000 || s.indexOf('\\')>=0) return false;
        try {
            URI u=new URI(s);
            return ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()))
                && u.getHost()!=null && u.getRawUserInfo()==null;
        } catch (Exception ignored) { return false; }
    }

    private static boolean nativeFlow(Uri u) {
        String h=u.getHost(); if (h==null) return true;
        h=h.toLowerCase(Locale.ROOT);
        for (String d : new String[]{"72virgin.com","paypal.com","paypal.me","razorpay.com","phonepe.com","cashfree.com"})
            if (h.equals(d) || h.endsWith("."+d)) return true;
        return h.equals("accounts.google.com");
    }

    // The same transparent 72Virgin bird approved in the preview.
    private static final String HEADER_BIRD =
        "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" +
        "ZAAAAABJRU5ErkJggg==";

    private WebView page;
    private TextView address, back, forward, error;
    private ProgressBar progress;
    private String first, current;
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable round(int c,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));return d;
    }
    private TextView control(String icon,String label,int color,Runnable action){
        TextView t=new TextView(this);t.setText(icon);t.setTextSize(23);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);t.setContentDescription(label);t.setMinHeight(dp(48));
        t.setMinWidth(dp(48));t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
    }
    private LinearLayout.LayoutParams barControl(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(48),dp(48));
        p.setMargins(dp(2),0,dp(2),0);return p;
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        first=getIntent().getStringExtra(URL);
        if (Build.VERSION.SDK_INT<28 || !isBrowserProcess() || !validLink(first) || nativeFlow(Uri.parse(first))) {
            finish();return;
        }
        current=first;
        final int rose=0xffc2185b, darkRose=0xffad1457, teal=0xff20b2aa;
        final LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        getWindow().setStatusBarColor(darkRose);getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(view, insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });

        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6),dp(6),dp(7),dp(6));
        header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{rose,darkRose}));
        TextView close=control("×","Close browser",Color.WHITE,this::finish);
        close.setTextSize(17);
        // Smaller visible button; preserve the 48 dp touch target and accessible label.
        close.setBackground(new android.graphics.drawable.InsetDrawable(round(0x26ffffff,15),dp(9)));
        close.setPadding(0,0,0,0);header.addView(close,barControl());
        byte[] birdPng=android.util.Base64.decode(HEADER_BIRD,android.util.Base64.DEFAULT);
        ImageView bird=new ImageView(this);
        bird.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(birdPng,0,birdPng.length));
        bird.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        bird.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(21),dp(21));lp.setMargins(dp(7),0,dp(13),0);
        header.addView(bird,lp);
        LinearLayout lines=new LinearLayout(this);lines.setOrientation(LinearLayout.VERTICAL);lines.setGravity(Gravity.CENTER_VERTICAL);
        address=new TextView(this);address.setTextSize(15);address.setTextColor(Color.WHITE);
        address.setTypeface(Typeface.DEFAULT,Typeface.BOLD);address.setSingleLine(true);
        address.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        lines.addView(address);
        TextView name=new TextView(this);name.setText("72Virgin browser");name.setTextSize(11);
        name.setTextColor(0xffffd6e5);lines.addView(name);
        header.addView(lines,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView menu=control("⋯","Browser options",Color.WHITE,()->{});
        menu.setOnClickListener(v->menu(v));menu.setBackground(round(0x26ffffff,24));header.addView(menu,barControl());
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));

        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(teal));
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));
        error=new TextView(this);error.setPadding(dp(16),dp(12),dp(16),dp(12));
        error.setText("This page couldn't load. Try Reload, or choose Open in browser.");
        error.setTextColor(0xff6d213a);error.setBackgroundColor(0xfffce7ee);error.setVisibility(View.GONE);
        root.addView(error,new LinearLayout.LayoutParams(-1,-2));

        page=new WebView(this);
        WebSettings s=page.getSettings();
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSafeBrowsingEnabled(true);
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page,false);
        page.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){
                return request.isForMainFrame() && !validLink(request.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,String u){return !validLink(u);}
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap favicon){
                if(!validLink(u)){v.stopLoading();return;}
                error.setVisibility(View.GONE);progress.setVisibility(View.VISIBLE);setAddress(u);
            }
            @Override public void onPageFinished(WebView v,String u){
                progress.setVisibility(View.INVISIBLE);refreshNavigation();
            }
            @Override public void doUpdateVisitedHistory(WebView v,String u,boolean reload){
                if(validLink(u))setAddress(u);refreshNavigation();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame())error.setVisibility(View.VISIBLE);
            }
        });
        page.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int value){progress.setProgress(value);}
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,android.webkit.GeolocationPermissions.Callback cb){cb.invoke(origin,false,false);}
            @Override public boolean onJsAlert(WebView v,String u,String text,android.webkit.JsResult r){r.cancel();return true;}
            @Override public boolean onJsConfirm(WebView v,String u,String text,android.webkit.JsResult r){r.cancel();return true;}
            @Override public boolean onJsPrompt(WebView v,String u,String text,String defaultValue,android.webkit.JsPromptResult r){r.cancel();return true;}
        });
        page.setDownloadListener((u,ua,cd,mime,bytes)->{
            if(validLink(u))new android.app.AlertDialog.Builder(this).setMessage("Open this download in your browser?")
                .setPositiveButton("Open",(d,b)->outside(u)).setNegativeButton("Cancel",null).show();
        });
        root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setBackgroundColor(0xfff0f2f5);controls.setPadding(dp(8),dp(3),dp(8),dp(3));
        back=control("‹","Previous page",0xff263238,()->{if(page.canGoBack())page.goBack();});
        forward=control("›","Next page",0xff263238,()->{if(page.canGoForward())page.goForward();});
        controls.addView(back,barControl());controls.addView(forward,barControl());
        controls.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        controls.addView(control("↻","Reload",0xff263238,()->page.reload()),barControl());
        controls.addView(control("↗","Share link",0xff263238,this::share),barControl());
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);androidx.core.view.ViewCompat.requestApplyInsets(root);setAddress(first);refreshNavigation();
        if(saved==null || page.restoreState(saved)==null)page.loadUrl(first);
    }

    private void setAddress(String u){
        if(!validLink(u))return;current=u;Uri uri=Uri.parse(u);String host=uri.getHost();
        address.setText("http".equalsIgnoreCase(uri.getScheme())?"Not secure · "+host:host);
        address.setContentDescription(u);
    }
    private void refreshNavigation(){
        if(back==null)return;
        back.setEnabled(page.canGoBack());back.setAlpha(back.isEnabled()?1f:.35f);
        forward.setEnabled(page.canGoForward());forward.setAlpha(forward.isEnabled()?1f:.35f);
    }
    private void menu(View anchor){
        PopupMenu m=new PopupMenu(this,anchor);m.getMenu().add("Copy link").setOnMenuItemClickListener(x->{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("Web link",current));
            Toast.makeText(this,"Link copied",Toast.LENGTH_SHORT).show();return true;});
        m.getMenu().add("Open in browser").setOnMenuItemClickListener(x->{outside(current);return true;});
        m.show();
    }
    private void outside(String u){
        if(!validLink(u))return;
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}
    }
    private void share(){
        if(!validLink(current))return;
        Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,current);
        startActivity(Intent.createChooser(i,"Share link"));
    }
    @Override public void onBackPressed(){if(page!=null&&page.canGoBack())page.goBack();else finish();}
    @Override protected void onSaveInstanceState(Bundle data){if(page!=null)page.saveState(data);super.onSaveInstanceState(data);}
    @Override protected void onDestroy(){
        if(page!=null){page.stopLoading();ViewGroup p=(ViewGroup)page.getParent();if(p!=null)p.removeView(page);page.destroy();page=null;}
        super.onDestroy();
    }
}
