package com.virgin72.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/** Owner-authorized SalaamGPT Data Controls export. */
public final class SalaamDataDownload {
    private static final Pattern LINK = Pattern.compile(
        "https://(?:chat\\.72virgin\\.com/|(?:www\\.)?72virgin\\.com/chat)\\?cg_data_download=[a-f0-9]{64}");
    private static final Pattern ROUTE = Pattern.compile(
        "https://(?:chat\\.72virgin\\.com/settings/data-controls|(?:www\\.)?72virgin\\.com/chat/settings/data-controls)/?(?:\\?[^#]*)?");
    private static final Map<WebView,Boolean> INSTALLED = Collections.synchronizedMap(new WeakHashMap<>());
    private final WeakReference<Activity> owner;
    private final WeakReference<WebView> webView;

    private SalaamDataDownload(Activity activity, WebView web) {
        owner = new WeakReference<>(activity);
        webView = new WeakReference<>(web);
    }

    public static void install(Activity activity, WebView web) {
        if (INSTALLED.containsKey(web)) return;
        web.addJavascriptInterface(new SalaamDataDownload(activity, web), "SalaamDataDownload");
        INSTALLED.put(web, true);
    }

    @JavascriptInterface
    public String enqueue(String raw) {
        if (raw == null || !LINK.matcher(raw).matches()) return "invalid";
        if (owner.get() == null || webView.get() == null) return "unavailable";
        new Handler(Looper.getMainLooper()).post(() -> save(raw));
        return "ok";
    }

    private void save(String raw) {
        Activity a = owner.get();
        WebView web = webView.get();
        if (a == null || web == null || a.isFinishing() || a.isDestroyed()) return;
        try {
            String page = web.getUrl();
            if (page == null || !ROUTE.matcher(page).matches()) return;
            Uri source = Uri.parse(raw);
            if (!source.getHost().equals(Uri.parse(page).getHost())) return;
            String cookie = CookieManager.getInstance().getCookie(raw);
            if (cookie == null || cookie.trim().isEmpty()) throw new IllegalStateException("Sign-in cookie missing");
            DownloadManager manager = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Downloads unavailable");
            DownloadManager.Request request = new DownloadManager.Request(source)
                .setTitle("SalaamGPT data export")
                .setMimeType("application/json")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SalaamGPT-data-" + System.currentTimeMillis() + ".json")
                .addRequestHeader("Cookie", cookie)
                .addRequestHeader("User-Agent", web.getSettings().getUserAgentString());
            manager.enqueue(request);
        } catch (RuntimeException e) {
            Toast.makeText(a, "Could not save export. Try again or use SalaamGPT in your browser.", Toast.LENGTH_LONG).show();
        }
    }
}
