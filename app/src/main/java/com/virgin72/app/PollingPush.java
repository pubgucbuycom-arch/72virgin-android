package com.virgin72.app;

import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.webkit.CookieManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class PollingPush {
    private static final String HOME="https://72virgin.com";
    private static final int JOB_ID=7219001;
    private static final int WAKE_JOB_ID=7219002;
    private static long lastWakeCheck=0;
    private static final ScheduledExecutorService TASKS=Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> foreground;
    private static final String[] LABELS={"Messages","Comments and replies","Followers","Likes"};
    private static final String[] KEYS={"messages","comments","follows","likes"};
    private static final Object LOCK=new Object();
    private static final ExecutorService EVENTS=Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean EVENT_RUNNING=new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final String DEBUG_STATUS="last_check_status";
    public static String status(Context c){return pref(c).getString(DEBUG_STATUS,"Last notification check not recorded");}
    public static void checkNow(Activity a){
        Context app=a.getApplicationContext();
        TASKS.execute(()->{
            check(app);
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                new AlertDialog.Builder(a)
                    .setTitle("Notification check result")
                    .setMessage(status(app))
                    .setPositiveButton("OK",(d,w)->a.finish())
                    .show();
            });
        });
    }
    private PollingPush(){}
    private static SharedPreferences pref(Context c){return c.getSharedPreferences("polling-push-v1",Context.MODE_PRIVATE);}
    private static boolean allowed(Context c){
        return Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
    }
    private static boolean enabled(Context c,String k){return pref(c).getBoolean(k,true);}
    private static boolean any(Context c){for(String k:KEYS)if(enabled(c,k))return true;return false;}
    public static void settings(Activity a){
        boolean[] choices=new boolean[KEYS.length];
        for(int i=0;i<KEYS.length;i++)choices[i]=enabled(a,KEYS[i]);
        new AlertDialog.Builder(a).setTitle("Phone notifications (website polling)")
            .setMultiChoiceItems(LABELS,choices,(d,i,on)->choices[i]=on)
            .setPositiveButton("Save",(d,w)->{
                SharedPreferences.Editor ed=pref(a).edit();
                for(int i=0;i<KEYS.length;i++)ed.putBoolean(KEYS[i],choices[i]);
                ed.apply();
                // This is best-effort until the website exposes the authenticated
                // FCM registration endpoint. AJAX polling continues independently.
                PhonePush.applyChoices(a,choices.clone());
                schedule(a);
                if(any(a)&&!allowed(a)&&Build.VERSION.SDK_INT>=33){
                    a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PhonePush.PERMISSION_REQUEST);
                }else a.finish();
            })
            .setNeutralButton("Test",(d,w)->{
                if(!allowed(a)&&Build.VERSION.SDK_INT>=33) {
                    pref(a).edit().putBoolean("pending_test",true).apply();
                    a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PhonePush.PERMISSION_REQUEST);
                } else {
                    test(a);
                    a.finish();
                }
            })
            .setNegativeButton("Cancel",(d,w)->a.finish())
            .setOnCancelListener(d->a.finish()).show();
    }
    public static void test(Context c){
        if(allowed(c))notify(c,"test","Phone notifications are working.",7219);
    }
    public static void permissionResult(Context c){
        if(pref(c).getBoolean("pending_test",false)){
            pref(c).edit().remove("pending_test").apply();
            test(c);
        }
        schedule(c);
    }
    // Trigger an immediate check after screen unlock while the app process is alive.
    // The one-off JobScheduler entry provides best-effort fallback if execution is deferred.
    public static synchronized void onScreenAwake(Context c){
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-lastWakeCheck<8000)return;
        lastWakeCheck=now;
        if(!any(c)||!allowed(c))return;
        Context app=c.getApplicationContext();
        TASKS.execute(()->check(app));
        if(Build.VERSION.SDK_INT>=21){
            try {
                JobScheduler js=(JobScheduler)app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
                if(js!=null) {
                    JobInfo job=new JobInfo.Builder(WAKE_JOB_ID,new ComponentName(app,PollingJob.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setMinimumLatency(1000L)
                        .setOverrideDeadline(30000L)
                        .build();
                    js.schedule(job);
                }
            } catch(RuntimeException e) {
                android.util.Log.w("72VirginPoll","Wake job delayed",e);
            }
        }
    }
    public static void schedule(Context c){
        if(Build.VERSION.SDK_INT<21)return;
        JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(js==null)return;
        js.cancel(JOB_ID);
        if(!any(c))return;
        JobInfo.Builder b=new JobInfo.Builder(JOB_ID,new ComponentName(c,PollingJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15*60*1000L)
            .setPersisted(true);
        js.schedule(b.build());
    }
    public static synchronized void foreground(Context c,boolean on){
        if(foreground!=null){foreground.cancel(false);foreground=null;}
        if(on&&any(c)){
            Context app=c.getApplicationContext();
            foreground=TASKS.scheduleWithFixedDelay(()->check(app),1,20,TimeUnit.SECONDS);
        }
    }
    private static JSONObject get(String query,String cookie) throws Exception {
        HttpURLConnection h=(HttpURLConnection)new URL(HOME+"/api?"+query).openConnection();
        try {
            h.setConnectTimeout(8000);h.setReadTimeout(15000);h.setInstanceFollowRedirects(false);h.setUseCaches(false);
            h.setRequestProperty("Cookie",cookie);h.setRequestProperty("Accept","application/json");
            if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());
            try(InputStream input=new BufferedInputStream(h.getInputStream())){
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
                while((n=input.read(b))!=-1){out.write(b,0,n);if(out.size()>24*1024*1024)throw new IOException("Response too big");}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{h.disconnect();}
    }
    static JSONObject apiJson(String query,String cookie)throws Exception {return get(query,cookie);}
    static boolean categoryEnabled(Context c,String category){return enabled(c,category);}
    static void notifyActivity(Context c,String category,String title,String text,int id,String path){
        if(allowed(c) && enabled(c,category))send(c,category,title,text,id,path);
    }
    private static String sha(String s)throws Exception{
        byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
        StringBuilder sb=new StringBuilder();for(byte x:b)sb.append(String.format(Locale.ROOT,"%02x",x&255));return sb.toString();
    }
    public static void check(Context c){
        synchronized(LOCK){
            if(!any(c)||!allowed(c))return;
            try{
                String cookie=CookieManager.getInstance().getCookie(HOME+"/api");
                if(cookie==null||cookie.trim().isEmpty())return;
                String session=sha(cookie);
                SharedPreferences p=pref(c);
                if(!session.equals(p.getString("session",""))){
                    boolean[] saved=new boolean[KEYS.length];
                    for(int i=0;i<KEYS.length;i++)saved[i]=p.getBoolean(KEYS[i],true);
                    SharedPreferences.Editor reset=p.edit().clear().putString("session",session);
                    for(int i=0;i<KEYS.length;i++)reset.putBoolean(KEYS[i],saved[i]);
                    reset.commit();
                }
                SharedPreferences.Editor ed=p.edit();
                if(enabled(c,"messages")){
                try {
                JSONObject data=get("get_all_chats_for_cache=1",cookie);
                if(!data.optBoolean("success",false))throw new IOException("No chat data");
                JSONArray chats=data.optJSONArray("chats");if(chats==null)throw new IOException("Missing chats");
                boolean initialized=p.getBoolean("messages_initialized",false);
                int fresh=0;
                String newTitle="72Virgin",newText="New message",newPath="/notifications";
                for(int i=0;i<chats.length();i++){
                    JSONObject chat=chats.optJSONObject(i);if(chat==null)continue;
                    String id=chat.optString("id","");
                    if(!id.matches("[a-zA-Z0-9_-]{1,80}"))continue;
                    JSONArray messages=chat.optJSONArray("messages");if(messages==null)continue;
                    long prev=p.getLong("chat_"+id,0),latest=prev;
                    int fromThisChat=0;
                    String latestText="New message";
                    for(int j=0;j<messages.length();j++){
                        JSONObject m=messages.optJSONObject(j);if(m==null)continue;
                        long mid=m.optLong("id",0);
                        if(mid>latest)latest=mid;
                        if(initialized&&enabled(c,"messages")&&mid>prev&&mid>0&&"received".equals(m.optString("type"))&&
                            !m.optBoolean("deleted_for_me",false)&&!m.optBoolean("deleted_for_all",false)){
                            fresh++;
                            fromThisChat++;
                            String excerpt=m.optString("message","").trim();
                            if(!excerpt.isEmpty())latestText=excerpt.length()>120?excerpt.substring(0,120)+"…":excerpt;
                        }
                    }
                    if(latest>prev)ed.putLong("chat_"+id,latest);
                    if(fromThisChat>0) {
                        JSONObject sender=chat.optJSONObject("chat");
                        String name=sender==null?"72Virgin":sender.optString("name","72Virgin");
                        if(name.trim().isEmpty())name="72Virgin";
                        newTitle=name;
                        newText=latestText;
                        newPath="/?chat="+id;
                    }
                }
                ed.putBoolean("messages_initialized",true);
                if(fresh>0){
                    // Exactly one notification per polling cycle, like the
                    // working v29 implementation. Sender and chat are enriched.
                    send(c,"messages",newTitle,newText,1,newPath);
                    p.edit().putString(DEBUG_STATUS,"Found "+fresh+" new message(s)").apply();
                }
                } catch(Exception chatError) {
                    android.util.Log.w("72VirginPoll","Chat check failed",chatError);
                }
                }
                // Preserve the exact v29 activity-count fallback: this is the
                // reliable native shade alert even when rich HTML parsing fails.
                try {
                    JSONObject activity=get("get_unread_notification_count=1",cookie);
                    if(activity.has("count")){
                        int count=activity.optInt("count",0);
                        int old=p.getInt("activity_count",count);
                        if(p.getBoolean("activity_initialized",false) && count>old &&
                            (enabled(c,"likes")||enabled(c,"follows")||enabled(c,"comments"))){
                            // Detailed event checker upgrades the same notification
                            // with the sender/type when server HTML is readable.
                            notify(c,"activity","You have new activity on 72Virgin.",2);
                        }
                        ed.putInt("activity_count",count).putBoolean("activity_initialized",true);
                    }
                } catch(Exception activityError){
                    android.util.Log.w("72VirginPoll","Activity count check failed",activityError);
                }
                // Keep the proven direct-message path independent of the
                // slower, HTML-based activity details lookup.
                final String cookieForEvents=cookie;
                if(EVENT_RUNNING.compareAndSet(false,true)){
                    EVENTS.execute(()->{
                        try {
                            ActivityNotifications.check(c,cookieForEvents,p);
                        }catch(Exception eventError){
                            android.util.Log.w("72VirginPoll","Activity detail check failed",eventError);
                        }finally{
                            EVENT_RUNNING.set(false);
                        }
                    });
                }
                ed.apply();
                p.edit().putString(DEBUG_STATUS,"AJAX messages checked; activity details checked separately").apply();
            }catch(Exception e){
                pref(c).edit().putString(DEBUG_STATUS,"Notification check failed: "+e.getClass().getSimpleName()).apply();
                android.util.Log.w("72VirginPoll","Polling failed",e);
            }
        }
    }
    private static void notify(Context c,String channel,String message,int id){
        send(c,channel,"72Virgin",message,id,"/notifications");
    }
    private static void send(Context c,String channel,String title,String message,int id,String path){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null||!allowed(c))return;
        if(Build.VERSION.SDK_INT>=24&&!nm.areNotificationsEnabled())return;
        String ch="72virgin_ajax_v2_"+("test".equals(channel)?"test":("messages".equals(channel)?"messages":"activity"));
        if(Build.VERSION.SDK_INT>=26)
            nm.createNotificationChannel(new NotificationChannel(ch,"72Virgin "+channel,NotificationManager.IMPORTANCE_HIGH));
        Intent launch=NotificationOpenActivity.intentFor(c,path);
        PendingIntent tap=PendingIntent.getActivity(c,id,launch,
            PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        int icon=c.getResources().getIdentifier("ic_notification_dove","drawable",c.getPackageName());
        if(icon==0)icon=android.R.drawable.ic_dialog_info;
        Notification n=b.setSmallIcon(icon)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .setContentTitle(title).setContentText(message)
            .setStyle(new Notification.BigTextStyle().bigText(message))
            .setContentIntent(tap).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).build();
        nm.notify("72virgin_ajax",id,n);
    }
}
