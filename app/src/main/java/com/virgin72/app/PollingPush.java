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
    private static final int BACKGROUND_JOB_ID=7219003;
    private static long lastWakeCheck=0;
    private static final ScheduledExecutorService TASKS=Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> foreground;
    private static final String[] LABELS={"Messages","Comments and replies","Followers","Likes"};
    private static final String[] KEYS={"messages","comments","follows","likes"};
    private static final Object LOCK=new Object();
    private static final String DEBUG_STATUS="last_check_status";
    private static final ExecutorService DETAIL_WORKER=Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean DETAIL_RUNNING=new java.util.concurrent.atomic.AtomicBoolean(false);
    public static String status(Context c){return pref(c).getString(DEBUG_STATUS,"No check yet");}
    public static void checkNow(Activity a){
        Context c=a.getApplicationContext();
        TASKS.execute(()->{
            check(c);
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                new AlertDialog.Builder(a).setTitle("Notification check").setMessage(status(c))
                    .setPositiveButton("OK",(d,w)->a.finish()).show();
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
        if(now-lastWakeCheck<20000)return;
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
    // One short follow-up check after leaving the app. Android's system scheduler
    // still controls exact delivery time, so this is a best-effort improvement.
    public static void onBackground(Context c){
        if(!any(c)||!allowed(c)||Build.VERSION.SDK_INT<21)return;
        Context app=c.getApplicationContext();
        JobScheduler js=(JobScheduler)app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(js==null)return;
        try {
            js.schedule(new JobInfo.Builder(BACKGROUND_JOB_ID,new ComponentName(app,PollingJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(30000L)
                .setOverrideDeadline(120000L).build());
        }catch(RuntimeException ex){
            android.util.Log.w("72VirginPoll","Background follow-up scheduling failed",ex);
        }
    }
    public static synchronized void foreground(Context c,boolean on){
        if(foreground!=null){foreground.cancel(false);foreground=null;}
        if(!on)onBackground(c);
        if(on&&any(c)){
            Context app=c.getApplicationContext();
            foreground=TASKS.scheduleWithFixedDelay(()->check(app),3,20,TimeUnit.SECONDS);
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
    // Optional rich-activity module references; the confirmed-working v29
    // notification delivery does not depend on that module succeeding.
    static JSONObject apiJson(String query,String cookie)throws Exception{return get(query,cookie);}
    static boolean categoryEnabled(Context c,String category){return enabled(c,category);}
    static void notifyActivity(Context c,String category,String title,String text,int id,String path){
        // Only used if the optional activity parser is enabled in a future build.
        // The proven count-based notification fallback remains authoritative.
        notify(c,"activity",text,id);
    }
    static void detailedActivity(Context c,String type,String actor,String action,String path,int eventId){
        if(!enabled(c,type))return;
        notifyDetailed(c,"activity",actor,action,10000+(eventId&0x3fffffff),path);
    }
    private static void pStatus(Context c,String v){pref(c).edit().putString(DEBUG_STATUS,v).apply();}
    private static String sha(String s)throws Exception{
        byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
        StringBuilder sb=new StringBuilder();for(byte x:b)sb.append(String.format(Locale.ROOT,"%02x",x&255));return sb.toString();
    }
    public static void check(Context c){
        synchronized(LOCK){
            if(!any(c)||!allowed(c)){pref(c).edit().putString(DEBUG_STATUS,"Phone notifications disabled or permission missing").apply();return;}
            try{
                String cookie=CookieManager.getInstance().getCookie(HOME+"/api");
                if(cookie==null||cookie.trim().isEmpty()){pStatus(c,"Website login cookie unavailable");return;}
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
                String lastSender="72Virgin",lastPreview="",lastTarget="/notifications";
                for(int i=0;i<chats.length();i++){
                    JSONObject chat=chats.optJSONObject(i);if(chat==null)continue;
                    String id=chat.optString("id","");
                    if(!id.matches("[a-zA-Z0-9_-]{1,80}"))continue;
                    JSONArray messages=chat.optJSONArray("messages");if(messages==null)continue;
                    long prev=p.getLong("chat_"+id,0),latest=prev;
                    int freshInChat=0;
                    String preview="";
                    for(int j=0;j<messages.length();j++){
                        JSONObject m=messages.optJSONObject(j);if(m==null)continue;
                        long mid=m.optLong("id",0);
                        if(mid>latest)latest=mid;
                        if(initialized&&enabled(c,"messages")&&mid>prev&&mid>0&&"received".equals(m.optString("type"))&&
                            !m.optBoolean("deleted_for_me",false)&&!m.optBoolean("deleted_for_all",false)){
                            fresh++;
                            freshInChat++;
                            preview=m.optString("message","").trim();
                            if(preview.isEmpty())preview="sent you a message";
                        }
                    }
                    if(latest>prev)ed.putLong("chat_"+id,latest);
                    if(freshInChat>0){
                        JSONObject contact=chat.optJSONObject("chat");
                        String name=contact==null?"":contact.optString("name","");
                        if(name.isEmpty())name="72Virgin user";
                        lastSender=name;
                        lastPreview=preview.length()>130?preview.substring(0,130)+"…":preview;
                        if(id.matches("[0-9]{1,20}"))lastTarget="/?chat="+id;
                    }
                }
                ed.putBoolean("messages_initialized",true);
                if(fresh>0)notifyDetailed(c,"messages",lastSender,
                    fresh>1?fresh+" new messages — "+lastPreview:lastPreview,1,lastTarget);
                } catch(Exception chatError) {
                    android.util.Log.w("72VirginPoll","Chat check failed",chatError);
                }
                }
                try {
                JSONObject activity=get("get_unread_notification_count=1",cookie);
                if(activity.has("count")){
                    int count=activity.optInt("count",0);
                    int old=p.getInt("activity_count",count);
                    if(p.getBoolean("activity_initialized",false)&&count>old&&
                         (enabled(c,"likes")||enabled(c,"follows")||enabled(c,"comments")))
                        notify(c,"activity","You have new comments, follows or likes.",2);
                    ed.putInt("activity_count",count).putBoolean("activity_initialized",true);
                }
                } catch(Exception activityError){
                    android.util.Log.w("72VirginPoll","Activity check failed",activityError);
                }
                ed.apply();
                // Never delay original v29 message and count polling while parsing
                // rich activity HTML. Failed parsing must not suppress basic alerts.
                if(DETAIL_RUNNING.compareAndSet(false,true)){
                    final String richCookie=cookie;
                    DETAIL_WORKER.execute(()->{
                        try {ActivityNotifications.check(c,richCookie,p);}
                        catch(Exception ex){android.util.Log.w("72VirginPoll","Optional activity details unavailable",ex);}
                        finally {DETAIL_RUNNING.set(false);}
                    });
                }
                pStatus(c,"Poll completed successfully");
            }catch(Exception e){
                pStatus(c,"Poll failure: "+e.getClass().getSimpleName());
                android.util.Log.w("72VirginPoll","Polling failed",e);
            }
        }
    }
    private static void notify(Context c,String channel,String message,int id){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null)return;
        if(Build.VERSION.SDK_INT>=24&&!nm.areNotificationsEnabled())return;
        String ch="72virgin_ajax_v2_"+channel;
        if(Build.VERSION.SDK_INT>=26)
            nm.createNotificationChannel(new NotificationChannel(ch,"72Virgin "+channel,NotificationManager.IMPORTANCE_HIGH));
        Intent launch=c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if(launch==null)return;
        PendingIntent tap=PendingIntent.getActivity(c,id,launch,
            PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        Notification notification=b.setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("72Virgin").setContentText(message)
            .setContentIntent(tap).setAutoCancel(true).build();
        nm.notify("72virgin_ajax",id,notification);
    }
    private static void notifyDetailed(Context c,String channel,String title,String message,int id,String path){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null||!allowed(c))return;
        if(Build.VERSION.SDK_INT>=24&&!nm.areNotificationsEnabled())return;
        String ch="72virgin_ajax_v2_"+channel;
        if(Build.VERSION.SDK_INT>=26)
            nm.createNotificationChannel(new NotificationChannel(ch,"72Virgin "+channel,NotificationManager.IMPORTANCE_HIGH));
        // The known-working v29 channel, small-icon and notification manager are
        // retained; only title/text/tap destination differ.
        Intent tapIntent=NotificationOpenActivity.intentFor(c,path);
        PendingIntent tap=PendingIntent.getActivity(c,id,tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        int icon=c.getResources().getIdentifier("ic_notification_dove","drawable",c.getPackageName());
        if(icon==0)icon=android.R.drawable.ic_dialog_email;
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        Notification notification=b.setSmallIcon(icon)
            .setContentTitle(title).setContentText(message).setContentIntent(tap)
            .setAutoCancel(true).build();
        nm.notify("72virgin_ajax",id,notification);
    }

}
