package com.virgin72.app;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Base64;
import android.webkit.CookieManager;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.FirebaseMessaging;
import org.json.*;
import java.net.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

public final class PhonePush {
    static final String[] KEYS={"messages","comments","follows","likes"};
    static final String[] LABELS={"Messages","Comments and replies","New followers","Likes"};
    private static final String ORIGIN="https://72virgin.com";
    static final int PERMISSION_REQUEST=729;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("phone-push", Context.MODE_PRIVATE);}
    private static boolean hasPermission(Context c){
        return Build.VERSION.SDK_INT<33 || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")==PackageManager.PERMISSION_GRANTED;
    }
    private static JSONObject api(String query,JSONObject body) throws Exception {
        HttpURLConnection h=(HttpURLConnection)new URL(ORIGIN+"/api?"+query).openConnection();
        try {
            h.setConnectTimeout(4000);h.setReadTimeout(4000);h.setInstanceFollowRedirects(false);
            String cookie=CookieManager.getInstance().getCookie(ORIGIN+"/api");
            if(cookie!=null)h.setRequestProperty("Cookie",cookie);
            h.setRequestProperty("X-72Virgin-App","1");h.setUseCaches(false);
            if(body!=null){
                h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");
                try(OutputStream o=h.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}
            }
            if(h.getResponseCode()!=200)throw new IOException("Account sync unavailable");
            try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){
                String line=r.readLine();return new JSONObject(line);
            }
        }finally{h.disconnect();}
    }
    static String owner() throws Exception {return api("android_push_owner=1",null).getString("owner");}
    static synchronized String installation(Context c){
        String id=prefs(c).getString("installation",null);
        if(id==null){byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);StringBuilder hex=new StringBuilder();
            for(byte b:bytes)hex.append(String.format(Locale.ROOT,"%02x",b&255));
            id=hex.toString();prefs(c).edit().putString("installation",id).commit();
        }
        return id;
    }
    static boolean enabled(Context c,String owner,String category){return !owner.isEmpty() && prefs(c).getBoolean(owner+"/"+category,false);}
    private static void register(Context c,String account) throws Exception{
        JSONArray categories=new JSONArray();
        for(String k:KEYS)if(hasPermission(c)&&enabled(c,account,k))categories.put(k);
        String token=categories.length()==0?"":Tasks.await(FirebaseMessaging.getInstance().getToken(),12,TimeUnit.SECONDS);
        JSONObject body=new JSONObject().put("installation",installation(c)).put("token",token).put("categories",categories).put("expected_owner",account);
        api("android_push_device=1",body);
    }
    // Register only the categories the user explicitly enabled. This endpoint must
    // be installed on the website before Firebase can deliver account events.
    public static void applyChoices(Context context, boolean[] choices){
        Context c=context.getApplicationContext();
        IO.execute(()->{
            try {
                String account=owner();
                if(account.isEmpty())return;
                SharedPreferences.Editor edit=prefs(c).edit();
                for(int i=0;i<KEYS.length && i<choices.length;i++)
                    edit.putBoolean(account+"/"+KEYS[i],choices[i]);
                edit.apply();
                installation(c);
                register(c,account);
            } catch(Exception e) {
                android.util.Log.w("72VirginFCM","FCM device registration not available: "+e.getClass().getSimpleName());
            }
        });
    }
    public static void sync(Context context){
        Context c=context.getApplicationContext();
        IO.execute(()->{try{if(!prefs(c).contains("installation"))return;String id=owner();if(!id.isEmpty())register(c,id);}catch(Exception ignored){}});
    }
    private static void say(Activity a,String s){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed()){android.widget.Toast.makeText(a,s,android.widget.Toast.LENGTH_LONG).show();a.finish();}});}
    public static void settings(Activity a){
        IO.execute(()->{try{
            String account=owner();
            if(account.isEmpty()){say(a,"Sign in to turn on phone notifications.");return;}
            a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                boolean[] choices=new boolean[KEYS.length];
                for(int i=0;i<KEYS.length;i++)choices[i]=enabled(a,account,KEYS[i]);
                new AlertDialog.Builder(a).setTitle("Phone notifications")
                    .setMultiChoiceItems(LABELS,choices,(d,i,on)->choices[i]=on)
                    .setOnCancelListener(d->a.finish()).setNegativeButton("Cancel",(d,w)->a.finish()).setPositiveButton("Save",(d,w)->{
                        SharedPreferences.Editor edit=prefs(a).edit();boolean any=false;
                        for(int i=0;i<KEYS.length;i++){edit.putBoolean(account+"/"+KEYS[i],choices[i]);any|=choices[i];}
                        edit.apply();installation(a);
                        if(any&&!hasPermission(a)&&Build.VERSION.SDK_INT>=33){
                            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},PERMISSION_REQUEST);
                        }else IO.execute(()->{try{register(a,account);say(a,"Notification settings saved.");}
                                              catch(Exception e){say(a,"Settings saved on this phone. Server sync will retry.");}});
                    }).show();
            });
        }catch(Exception e){say(a,"Could not reach notification settings. Check your connection and server setup.");}});
    }
    static void display(Context c,String account,String category,String event) throws Exception{
        int index=Arrays.asList(KEYS).indexOf(category);
        if(index<0 || event.isEmpty() || !hasPermission(c) || !enabled(c,account,category) || !account.equals(owner()))return;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=24 && !nm.areNotificationsEnabled())return;
        String channel="72v_"+category;
        if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(channel,LABELS[index],NotificationManager.IMPORTANCE_DEFAULT));
        Intent launch=c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if(launch==null)return;
        PendingIntent tap=PendingIntent.getActivity(c,0,launch,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,channel):new Notification.Builder(c);
        String[] text={"You have a new message.","You have a new comment or reply.","Someone followed you.","You received a new like."};
        Notification n=b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("72Virgin").setContentText(text[index])
            .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(tap).setAutoCancel(true).build();
        nm.notify(account+"/"+event,1,n);
    }
}
