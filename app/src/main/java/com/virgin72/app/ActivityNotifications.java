package com.virgin72.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class ActivityNotifications {
    private static final String ROOT="https://72virgin.com";
    private static long lastFullFetch=0;
    private ActivityNotifications(){}
    private static final class Event {
        String id, actor, message, type;
        Event(String i,String a,String m,String t){id=i;actor=a;message=m;type=t;}
    }
    static void check(Context c,String cookie, SharedPreferences p) throws Exception {
        JSONObject json=PollingPush.apiJson("get_unread_notification_count=1",cookie);
        if(!json.has("count"))throw new IllegalStateException("Notification count missing");
        int count=json.optInt("count",0);
        int old=p.getInt("details_activity_count",count);
        boolean first=!p.getBoolean("details_activity_initialized",false);
        long now=android.os.SystemClock.elapsedRealtime();
        boolean refreshing=lastFullFetch==0 || now-lastFullFetch>30000 || count!=old;
        if(!refreshing)return;
        // The server already stores event type and actor. Website HTML renders
        // those into individual .notification-item entries. Read them directly
        // rather than guessing a combined 'liked/commented/shared' alert.
        HttpURLConnection conn=(HttpURLConnection)new URL(ROOT+"/notifications").openConnection();
        Document document;
        try{
            conn.setConnectTimeout(7000);conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Cookie",cookie);
            conn.setRequestProperty("Accept","text/html");
            conn.setUseCaches(false);
            if(conn.getResponseCode()!=200)throw new IllegalStateException("HTML HTTP "+conn.getResponseCode());
            try(InputStream stream=conn.getInputStream()){
                document=Jsoup.parse(stream,"UTF-8",ROOT);
            }
        }finally{conn.disconnect();}
        Elements elements=document.select("#notificationsList .notification-item");
        if(elements.isEmpty() && count>0)
            throw new IllegalStateException("Notification list missing; retained prior state");
        Set<String> seen=new HashSet<>(p.getStringSet("activity_seen_ids",new HashSet<>()));
        Set<String> next=new HashSet<>();
        int reported=0;
        for(Element row:elements){
            String id=row.attr("data-id");
            if(id.isEmpty())continue;
            next.add(id);
            if(first || seen.contains(id) || !row.hasClass("unread-notification"))continue;
            Element name=row.selectFirst(".info .name");
            if(name==null)continue;
            String actor=name.ownText().trim();
            Element detail=name.selectFirst("span[style*=font-size:0.7rem]");
            if(detail==null)detail=name.select("span").last();
            if(detail==null)continue;
            String msg=detail.text().trim();
            String raw=msg.toLowerCase(Locale.ROOT);
            String category;
            if(raw.contains("comment") || raw.contains("repl"))category="comments";
            else if(raw.contains("liked") || raw.contains("reaction"))category="likes";
            else if(raw.contains("follow"))category="follows";
            else continue;
            if(!PollingPush.categoryEnabled(c,category))continue;
            if(!actor.isEmpty() && msg.regionMatches(true,0,actor,0,actor.length()))
                msg=msg.substring(actor.length()).trim();
            if(msg.isEmpty())msg=category.equals("comments")?"commented on your post":
                category.equals("likes")?"liked your post":"started following you";
            // Prefer the exact existing website post/comment URL rather than
            // guessing which post was affected.
            String target="/notifications";
            if("follows".equals(category)){
                Element avatar=row.selectFirst("img");
                if(avatar!=null){
                    String fallback=avatar.attr("onerror");
                    int seed=fallback.indexOf("/seed/");
                    if(seed>=0){
                        String tail=fallback.substring(seed+6);
                        String uid=tail.split("[^0-9]",2)[0];
                        if(uid.matches("[0-9]{1,20}"))target="/profile/"+uid;
                    }
                }
            }else{
                Element link=row.selectFirst(".notif-post-link");
                if(link!=null){
                    String onclick=link.attr("onclick");
                    int pos=onclick.indexOf("/feed/");
                    if(pos>=0){
                        String tail=onclick.substring(pos);
                        int stop=tail.indexOf("'");
                        String url=(stop>=0?tail.substring(0,stop):tail);
                        if(url.matches("/feed/[a-zA-Z0-9_-]{1,90}(#comment-[a-zA-Z0-9_-]{1,90}(-reply-[a-zA-Z0-9_-]{1,90})?)?"))
                            target=url;
                    }
                }
            }
            // Replaces v29's generic activity-count notification with the
            // actual actor and action, retaining the same shade notification ID.
            PollingPush.notifyActivity(c,category,actor.isEmpty()?"72Virgin":actor,
                msg,2,target);
            reported++;
            if(reported>=10)break;
        }
        // Only overwrite seen IDs after successful parsing; include the most
        // recent rows so older unread items don't get sent on subsequent polls.
        seen.addAll(next);
        if(seen.size()>250){
            Set<String> bounded=new HashSet<>();
            int n=0;
            for(Element row:elements){
                String id=row.attr("data-id");
                if(!id.isEmpty() && ++n<=110)bounded.add(id);
            }
            seen=bounded;
        }
        p.edit().putStringSet("activity_seen_ids",seen)
            .putInt("details_activity_count",count)
            .putBoolean("details_activity_initialized",true).apply();
        lastFullFetch=now;
    }
}
