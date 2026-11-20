package com.virgin72.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.view.WindowManager;

/**
 * Deep links from Android notifications open the appropriate section of the
 * existing website using the same WebView cookie store as the main application.
 * Nothing in the live index.php needs to be changed.
 */
public final class NotificationOpenActivity extends Activity {
    private WebView web;
    private static final String ORIGIN="https://72virgin.com";
    private static final String TARGET="72virgin_notification_target";
    static Intent intentFor(android.content.Context c,String path){
        Intent i=new Intent(c,NotificationOpenActivity.class);
        i.putExtra(TARGET,path);
        // Reuse the main 72Virgin task; do not spawn a second recent-app task.
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }
    private static boolean safe(String path){
        if(path==null || path.length()>320 || !path.startsWith("/") || path.startsWith("//"))return false;
        return path.matches("^/(?:\\?chat=[0-9]{1,20}|feed/[a-zA-Z0-9_-]{1,90}(?:#comment-[a-zA-Z0-9_-]{1,90}(?:-reply-[a-zA-Z0-9_-]{1,90})?)?|profile/[0-9]{1,20}|notifications)$");
    }
    @Override public void onCreate(Bundle savedState){
        super.onCreate(savedState);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        String path=getIntent().getStringExtra(TARGET);
        if(!safe(path))path="/notifications";
        web=new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setLoadsImagesAutomatically(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,android.webkit.WebResourceRequest request){
                Uri uri=request.getUrl();
                if("https".equals(uri.getScheme()) &&
                    ("72virgin.com".equals(uri.getHost())||"www.72virgin.com".equals(uri.getHost())))
                    return false;
                if("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())){
                    try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception ignored){}
                }
                return true;
            }
        });
        setContentView(web,new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        web.loadUrl(ORIGIN+path);
    }
    @Override public void onBackPressed(){
        if(web!=null && web.canGoBack()){
            web.goBack();
            return;
        }
        // A notification may open this activity as the only task activity.
        // Always return to 72Virgin's home instead of closing the entire app.
        Intent home=getPackageManager().getLaunchIntentForPackage(getPackageName());
        if(home!=null){
            home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(home);
        }
        finish();
    }
    @Override protected void onDestroy(){
        if(web!=null){web.destroy();web=null;}
        super.onDestroy();
    }
}
