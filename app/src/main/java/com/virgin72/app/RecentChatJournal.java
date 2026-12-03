package com.virgin72.app;

import android.content.Context;
import android.text.TextUtils;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Account-scoped receipt journal. Confirmed messages here are never submitted to the server. */
final class RecentChatJournal {
    private static final long AGE=48L*60*60*1000;
    private static final int MAX=24;
    private RecentChatJournal(){}
    private static File location(Context c,String owner){return new File(c.getNoBackupFilesDir(),"recent-confirmed-v1-"+owner+".json");}
    private static boolean scope(Context c,String owner){return OfflineOutbox.ownerOk(owner)&&owner.equals(VoicePlayerStyler.outboxOwner(c));}
    private static JSONObject read(Context c,String owner){
        try{
            File f=location(c,owner);
            if(!f.isFile()||f.length()>350000)return new JSONObject();
            return new JSONObject(new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8));
        }catch(Exception ignored){return new JSONObject();}
    }
    private static void write(Context c,String owner,JSONObject all)throws Exception{
        AtomicFile f=new AtomicFile(location(c,owner));FileOutputStream o=null;
        try{o=f.startWrite();o.write(all.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(o);}
        catch(Exception ex){if(o!=null)f.failWrite(o);throw ex;}
    }
    private static String cap(String s,int len){return s.length()>len?s.substring(0,len):s;}
    private static boolean validId(String s){return s!=null&&s.matches("[1-9][0-9]{0,19}");}
    private static List<JSONObject> newest(JSONObject all){
        List<JSONObject> entries=new ArrayList<>();
        long now=System.currentTimeMillis();
        Iterator<String> it=all.keys();
        while(it.hasNext()){
            String chat=it.next();JSONObject j=all.optJSONObject(chat);
            if(OfflineOutbox.chatOk(chat)&&j!=null&&validId(j.optString("msg"))&&now-j.optLong("at")<AGE)entries.add(j);
        }
        entries.sort((a,b)->Long.compare(b.optLong("at"),a.optLong("at")));
        return entries.size()>MAX?new ArrayList<>(entries.subList(0,MAX)):entries;
    }
    static synchronized boolean record(Context c,String owner,JSONObject incoming){
        if(incoming==null||!scope(c,owner))return false;
        String chat=incoming.optString("chat"),id=incoming.optString("msg");
        if(!OfflineOutbox.chatOk(chat)||!validId(id))return false;
        try{
            JSONObject all=read(c,owner),prior=all.optJSONObject(chat);
            if(prior!=null){
                String old=prior.optString("msg");
                if(validId(old)&&(old.length()>id.length()||(old.length()==id.length()&&old.compareTo(id)>=0)))return false;
            }
            String name=cap(incoming.optString("name").trim(),100);
            String text=cap(incoming.optString("text").trim(),4000);
            if(name.isEmpty())return false;
            if(text.isEmpty())text="Message";
            all.put(chat,new JSONObject().put("chat",chat).put("msg",id).put("name",name).put("text",text).put("at",System.currentTimeMillis()));
            JSONObject bounded=new JSONObject();
            for(JSONObject row:newest(all))bounded.put(row.optString("chat"),row);
            write(c,owner,bounded);
            return true;
        }catch(Exception ignored){return false;}
    }
    static synchronized void remove(Context c,String owner,String chat,String expected){
        if(!scope(c,owner)||!OfflineOutbox.chatOk(chat))return;
        try{
            JSONObject all=read(c,owner),row=all.optJSONObject(chat);
            if(row==null||(expected!=null&&!expected.equals(row.optString("msg"))))return;
            all.remove(chat);write(c,owner,all);
        }catch(Exception ignored){}
    }
    static synchronized JSONObject row(Context c,String owner,String chat){
        if(!scope(c,owner)||!OfflineOutbox.chatOk(chat))return null;
        JSONObject j=read(c,owner).optJSONObject(chat);
        if(j==null||!validId(j.optString("msg"))||System.currentTimeMillis()-j.optLong("at")>=AGE)return null;
        return j;
    }
    static synchronized String list(Context c,String owner){
        JSONArray out=new JSONArray();
        if(!scope(c,owner))return out.toString();
        for(JSONObject row:newest(read(c,owner)))try{
            out.put(new JSONObject().put("chat",row.optString("chat")).put("name",row.optString("name"))
                .put("text",cap(row.optString("text"),140)).put("at",row.optLong("at")));
        }catch(JSONException ignored){}
        return out.toString();
    }
    static String fallbackThread(JSONObject row){
        if(row==null)return "";
        String name=TextUtils.htmlEncode(row.optString("name")),msg=TextUtils.htmlEncode(row.optString("text"));
        String id=row.optString("msg");
        if(!validId(id))return "";
        String clock=new java.text.SimpleDateFormat("h:mm a",Locale.getDefault()).format(new Date(row.optLong("at")));
        return "L<div class=\"chat-window active\" id=\"chatWindow\" style=\"display:flex\">"+
            "<div class=\"chat-window-header\" id=\"chatWindowHeader\"><a href=\"/inbox\" class=\"back-btn\" role=\"button\" aria-label=\"Back to Chats\" style=\"text-decoration:none;display:block\">"+
            "<svg viewBox=\"0 0 24 24\" width=\"20\" height=\"20\" aria-hidden=\"true\"><path fill=\"currentColor\" d=\"M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.42-1.41L7.83 13H20v-2z\"/></svg></a>"+
            "<div class=\"avatar\" aria-hidden=\"true\"></div><div class=\"chat-header-info\"><div id=\"chatHeaderName\" class=\"name\">"+name+
            "</div><div id=\"chatHeaderStatus\" class=\"status\">Offline</div></div></div>"+
            "<div class=\"chat-container\" id=\"chatContainer\"><div id=\"messagesContainer\"><div class=\"message sent\" data-msg-id=\""+id+
            "\"><span class=\"msg-text\" style=\"white-space:pre-wrap\">"+msg+"</span><span class=\"msg-time\">"+TextUtils.htmlEncode(clock)+" ✓</span></div></div></div>"+
            "<div class=\"input-box\" id=\"chatInputBox\"><div class=\"upload-btn-group\"><button id=\"singleAttachBtn\" class=\"single-attach-btn\" aria-label=\"Attach Media\"></button></div>"+
            "<div class=\"input-wrapper\"><textarea id=\"userInput\" placeholder=\"Type a message...\" rows=\"1\" style=\"height:48px;min-height:48px\"></textarea></div>"+
            "<button id=\"sendBtn\" class=\"send-btn\" aria-label=\"Record voice message\">🎙</button></div></div>";
    }
}