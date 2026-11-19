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
    private static final String DEBUG_STATUS="last_check_status";
    private static void diag(Context c,String v){pref(c).edit().putString(DEBUG_STATUS,v).apply();}
    public static String status(Context c){return pref(c).getString(DEBUG_STATUS,"No check attempted yet");}
    public static void checkAsync(Context c){TASKS.execute(()->check(c.getApplicationContext()));}
    public static void checkNow(Activity a){
        Context context=a.getApplicationContext();
        TASKS.execute(()->{
            check(context);
            a.runOnUiThread(()->{
                if(a.isFinishing() || a.isDestroyed())return;
                new AlertDialog.Builder(a)
                    .setTitle("Notification check result")
                    .setMessage(status(context))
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
        if(allowed(c))notify(c,"test","72Virgin","Phone notifications are working.",7219);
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
            h.setConnectTimeout(8000);h.setReadTimeout(75000);h.setInstanceFollowRedirects(false);h.setUseCaches(false);
            h.setRequestProperty("Cookie",cookie);h.setRequestProperty("Accept","application/json");
            if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());
            try(InputStream input=new BufferedInputStream(h.getInputStream())){
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
                while((n=input.read(b))!=-1){out.write(b,0,n);if(out.size()>24*1024*1024)throw new IOException("Response too big");}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{h.disconnect();}
    }
    static JSONObject apiJson(String query,String cookie) throws Exception{return get(query,cookie);}
    static boolean categoryEnabled(Context c,String category){return enabled(c,category);}
    static void notifyActivity(Context c,String category,String title,String message,int id){
        if(!enabled(c,category)||!allowed(c))return;
        notify(c,category,title,message,id);
    }
    private static String sha(String s)throws Exception{
        byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
        StringBuilder sb=new StringBuilder();for(byte x:b)sb.append(String.format(Locale.ROOT,"%02x",x&255));return sb.toString();
    }
    public static void check(Context c){
        synchronized(LOCK){
            if(!any(c)||!allowed(c)){
                diag(c,"Disabled or phone notification permission missing");
                return;
            }
            try{
                String cookie=CookieManager.getInstance().getCookie(HOME+"/api");
                if(cookie==null||cookie.trim().isEmpty()){
                    diag(c,"Website login cookie unavailable; sign in inside 72Virgin app");
                    return;
                }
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
                try {
                    ActivityNotifications.check(c,cookie,p);
                }catch(Exception eventError){
                    android.util.Log.w("72VirginPoll","Activity details check failed",eventError);
                }
                boolean chatSuccess=false;
                if(enabled(c,"messages")){
                try {
                JSONObject data=get("get_all_chats_for_cache=1",cookie);
                if(!data.optBoolean("success",false))throw new IOException("No chat data");
                JSONArray chats=data.optJSONArray("chats");if(chats==null)throw new IOException("Missing chats");
                boolean initialized=p.getBoolean("messages_initialized",false);
                int fresh=0;
                for(int i=0;i<chats.length();i++){
                    JSONObject chat=chats.optJSONObject(i);if(chat==null)continue;
                    String id=chat.optString("id","");
                    if(!id.matches("[a-zA-Z0-9_-]{1,80}"))continue;
                    JSONArray messages=chat.optJSONArray("messages");if(messages==null)continue;
                    long prev=p.getLong("chat_"+id,0),latest=prev;
                    int perChat=0;String lastSnippet="sent you a message.";
                    for(int j=0;j<messages.length();j++){
                        JSONObject m=messages.optJSONObject(j);if(m==null)continue;
                        long mid=m.optLong("id",0);
                        if(mid>latest)latest=mid;
                        if(initialized&&enabled(c,"messages")&&mid>prev&&mid>0&&"received".equals(m.optString("type"))&&
                            !m.optBoolean("deleted_for_me",false)&&!m.optBoolean("deleted_for_all",false)){
                            fresh++;perChat++;
                            String preview=m.optString("message","").trim();
                            if(!preview.isEmpty())lastSnippet=preview.length()>130?preview.substring(0,130)+"…":preview;
                        }
                    }
                    if(latest>prev)ed.putLong("chat_"+id,latest);
                    if(perChat>0){
                        JSONObject peer=chat.optJSONObject("chat");
                        String name=peer==null?"72Virgin":peer.optString("name","72Virgin");
                        if(name.trim().isEmpty())name="72Virgin";
                        notify(c,"messages",name,lastSnippet,id.hashCode());
                    }
                }
                ed.putBoolean("messages_initialized",true);
                chatSuccess=true;
                if(fresh>0)diag(c,"Received "+fresh+" new messages");
                } catch(Exception chatError) {
                    android.util.Log.w("72VirginPoll","Chat check failed",chatError);
                }
                }
                ed.apply();
                if(chatSuccess || !enabled(c,"messages"))diag(c,"API checked successfully; waiting for new messages");
            }catch(Exception e){
                diag(c,"API check failed: "+e.getClass().getSimpleName());
                android.util.Log.w("72VirginPoll","Polling failed",e);
            }
        }
    }
    private static void notify(Context c,String channel,String title,String message,int id){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null||!allowed(c))return;
        if(Build.VERSION.SDK_INT>=24&&!nm.areNotificationsEnabled())return;
        String ch="72virgin_events_v3_"+channel;
        if(Build.VERSION.SDK_INT>=26)
            nm.createNotificationChannel(new NotificationChannel(ch,"72Virgin "+channel,NotificationManager.IMPORTANCE_HIGH));
        Intent launch=c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if(launch==null)return;
        PendingIntent tap=PendingIntent.getActivity(c,id,launch,
            PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        int iconId=c.getResources().getIdentifier("ic_notification_dove","drawable",c.getPackageName());
        if(iconId==0)iconId=android.R.drawable.ic_dialog_info;
        int colorId=c.getResources().getIdentifier("ic_notification_color","drawable",c.getPackageName());
        if(colorId!=0) {
            android.graphics.Bitmap bmp=android.graphics.BitmapFactory.decodeResource(c.getResources(),colorId);
            if(bmp!=null)b.setLargeIcon(bmp);
        }
        Notification n=b.setSmallIcon(iconId)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(new Notification.BigTextStyle().bigText(message))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build();
        nm.notify("72virgin_event_"+channel,id,n);
    }
}
