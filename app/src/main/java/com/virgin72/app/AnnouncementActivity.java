package com.virgin72.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.FirebaseFunctions;
import java.text.DateFormat;
import java.util.*;

public final class AnnouncementActivity extends Activity {
    public static final String EXTRA_ID="announcement_id";
    private static final String COLLECTION="appAnnouncements";
    private final int ink=Color.rgb(22,48,55),dim=Color.rgb(96,117,122),teal=Color.rgb(11,148,136);
    private LinearLayout root,body,header;
    private TextView subtitle;
    private boolean verifiedAdmin=false,submitting=false;
    private ListenerRegistration listener;
    private String visibleId=null;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        String id=getIntent().getStringExtra(EXTRA_ID);
        if(id!=null&&!id.matches("[a-zA-Z0-9_-]{1,150}"))id=null;
        visibleId=id;
        buildFrame();
        ensureAuth();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        String id=intent.getStringExtra(EXTRA_ID);
        visibleId=id!=null&&id.matches("[a-zA-Z0-9_-]{1,150}")?id:null;
        load();
    }
    private int d(float dp){return (int)(getResources().getDisplayMetrics().density*dp+0.5f);}
    private GradientDrawable bg(int color,int radius){
        GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(d(radius));return b;
    }
    private LinearLayout column(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    private TextView txt(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(sp);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private Button button(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(13);
        b.setTextColor(primary?Color.WHITE:teal);
        b.setBackground(bg(primary?teal:Color.rgb(231,247,245),13));
        b.setPadding(d(12),d(5),d(12),d(5));
        return b;
    }
    private LinearLayout.LayoutParams mp(int bottom){
        LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.bottomMargin=d(bottom);return l;
    }
    private void buildFrame(){
        root=column();root.setBackgroundColor(Color.rgb(247,250,251));
        header=column();header.setBackgroundColor(Color.WHITE);header.setPadding(d(18),d(20),d(18),d(15));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button("‹ Back",false);back.setOnClickListener(v->{if(visibleId!=null){visibleId=null;load();}else finish();});
        row.addView(back,new LinearLayout.LayoutParams(d(80),d(42)));
        TextView title=txt("72Virgin Updates",21,ink,true);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1);
        titleParams.leftMargin=d(12);row.addView(title,titleParams);
        header.addView(row);
        subtitle=txt("Official announcements for Android members",12,dim,false);
        LinearLayout.LayoutParams sub=mp(0);sub.topMargin=d(8);header.addView(subtitle,sub);
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroller=new ScrollView(this);scroller.setFillViewport(true);
        body=column();body.setPadding(d(18),d(19),d(18),d(30));
        scroller.addView(body,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private void notice(String title,String details){
        body.removeAllViews();
        TextView t=txt(title,21,ink,true);body.addView(t,mp(10));
        body.addView(txt(details,14,dim,false),mp(14));
    }
    private void ensureAuth(){
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user!=null){verifyAdmin(user);return;}
        notice("Connecting…","Signing into the Android announcements feed.");
        FirebaseAuth.getInstance().signInAnonymously()
            .addOnSuccessListener(this,result->verifyAdmin(result.getUser()))
            .addOnFailureListener(this,e->notice("Connection setup needed",
                "Enable Anonymous Authentication in the Firebase project, then reopen App updates. "+e.getLocalizedMessage()));
    }
    private void verifyAdmin(FirebaseUser user){
        if(user==null){notice("Sign-in error","Unable to authenticate this device.");return;}
        user.getIdToken(true).addOnCompleteListener(this,task->{
            verifiedAdmin=false;
            if(task.isSuccessful()&&task.getResult()!=null){
                Map<String,Object> claims=task.getResult().getClaims();
                verifiedAdmin=Boolean.TRUE.equals(claims.get("announcementsAdmin")) &&
                    "nhwarner".equals(String.valueOf(claims.get("username")));
            }
            load();
        });
    }
    private void load(){
        if(listener!=null){listener.remove();listener=null;}
        if(visibleId!=null){loadDetail(visibleId);return;}
        loadFeed();
    }
    private void loadFeed(){
        body.removeAllViews();
        TextView lead=txt("Announcements",23,ink,true);body.addView(lead,mp(6));
        body.addView(txt("Important app news, updates and downloads.",13,dim,false),mp(16));
        if(verifiedAdmin){
            Button make=button("+ Create announcement",true);
            make.setOnClickListener(v->renderPublisher());body.addView(make,mp(14));
        }else{
            // The admin login entry is only a sign-in prompt. The publisher
            // remains hidden until Firebase has verified the server-issued claim.
            TextView adminLink=txt("Admin sign-in",11,dim,false);
            adminLink.setGravity(Gravity.END);adminLink.setPadding(0,d(2),0,d(12));
            adminLink.setOnClickListener(v->adminSignIn());
            body.addView(adminLink,mp(8));
        }
        LinearLayout feed=column();body.addView(feed,mp(0));
        feed.addView(txt("Loading latest announcements…",13,dim,false));
        listener=FirebaseFirestore.getInstance().collection(COLLECTION)
            .orderBy("publishedAt",Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener(this,(snap,error)->{
                if(isFinishing()||isDestroyed())return;
                feed.removeAllViews();
                if(error!=null){
                    feed.addView(txt("Can't load updates. Check internet and Firebase rules.",14,dim,false));
                    return;
                }
                if(snap==null||snap.isEmpty()){
                    feed.addView(txt("No announcements yet.",14,dim,false));return;
                }
                for(DocumentSnapshot doc:snap.getDocuments()){
                    String title=doc.getString("title");String message=doc.getString("body");
                    LinearLayout item=column();item.setPadding(d(16),d(15),d(16),d(15));
                    item.setBackground(bg(Color.WHITE,16));
                    item.setElevation(d(1));
                    item.addView(txt(title==null?"Update":title,17,ink,true),mp(8));
                    String summary=message==null?"":message.replace("\n"," ");
                    if(summary.length()>170)summary=summary.substring(0,170)+"…";
                    item.addView(txt(summary,13,dim,false),mp(8));
                    Date date=doc.getTimestamp("publishedAt")==null?null:doc.getTimestamp("publishedAt").toDate();
                    if(date!=null)item.addView(txt(DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(date),11,dim,false));
                    item.setOnClickListener(v->{visibleId=doc.getId();load();});
                    feed.addView(item,mp(12));
                }
            });
    }
    private void loadDetail(String id){
        notice("Opening announcement…","Loading the complete update.");
        FirebaseFirestore.getInstance().collection(COLLECTION).document(id).get()
            .addOnCompleteListener(this,task->{
                if(isFinishing()||isDestroyed()||!id.equals(visibleId))return;
                if(!task.isSuccessful()||task.getResult()==null||!task.getResult().exists()){
                    notice("Announcement unavailable","It may have been removed or your connection is offline.");return;
                }
                DocumentSnapshot doc=task.getResult();
                body.removeAllViews();
                TextView mark=txt("OFFICIAL 72VIRGIN APP UPDATE",11,teal,true);body.addView(mark,mp(12));
                body.addView(txt(String.valueOf(doc.getString("title")),24,ink,true),mp(16));
                Date date=doc.getTimestamp("publishedAt")==null?null:doc.getTimestamp("publishedAt").toDate();
                if(date!=null)body.addView(txt(DateFormat.getDateTimeInstance().format(date),12,dim,false),mp(18));
                TextView full=txt(doc.getString("body")==null?"":doc.getString("body"),15,ink,false);
                full.setLineSpacing(d(5),1.1f);body.addView(full,mp(26));
                addLinkButton(doc.getString("url"),"Open link",false);
                String label=doc.getString("downloadLabel");
                addLinkButton(doc.getString("downloadUrl"),
                    label==null||label.trim().isEmpty()?"Download":label,true);
            });
    }
    private void addLinkButton(String url,String label,boolean primary){
        if(url==null||!url.startsWith("https://"))return;
        Button b=button(label,primary);
        b.setOnClickListener(v->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
            catch(Exception e){Toast.makeText(this,"Unable to open this link",Toast.LENGTH_LONG).show();}
        });
        body.addView(b,mp(12));
    }
    private EditText field(String hint,boolean multiline){
        EditText e=new EditText(this);e.setHint(hint);e.setTextSize(14);
        e.setTextColor(ink);e.setHintTextColor(dim);
        e.setPadding(d(12),d(12),d(12),d(12));e.setBackground(bg(Color.WHITE,12));
        if(multiline){e.setMinLines(5);e.setGravity(Gravity.TOP);e.setInputType(1|0x20000);}
        else e.setInputType(1);
        return e;
    }
    private void renderPublisher(){
        if(!verifiedAdmin){adminSignIn();return;}
        body.removeAllViews();
        body.addView(txt("Publish an update",24,ink,true),mp(7));
        body.addView(txt("One click publishes to every updated Android app's inbox and sends a Firebase push to subscribed devices.",13,dim,false),mp(17));
        EditText title=field("Announcement title",false);
        EditText message=field("Full message / terms / new updates",true);
        EditText url=field("Optional URL (https://…)",false);
        EditText download=field("Optional download URL (https://…)",false);
        EditText label=field("Download button text (optional)",false);
        body.addView(title,mp(11));body.addView(message,mp(11));body.addView(url,mp(11));
        body.addView(download,mp(11));body.addView(label,mp(15));
        Button publish=button("Publish to Android users",true);
        publish.setOnClickListener(v->{
            if(submitting)return;
            String t=title.getText().toString().trim(),m=message.getText().toString().trim();
            String u=url.getText().toString().trim(),dl=download.getText().toString().trim();
            if(t.isEmpty()||t.length()>140||m.isEmpty()||m.length()>6000){
                Toast.makeText(this,"Enter a title and message within limits",Toast.LENGTH_LONG).show();return;
            }
            if((!u.isEmpty()&&!u.startsWith("https://"))||(!dl.isEmpty()&&!dl.startsWith("https://"))){
                Toast.makeText(this,"Links must begin with https://",Toast.LENGTH_LONG).show();return;
            }
            Map<String,Object> payload=new HashMap<>();
            payload.put("title",t);payload.put("body",m);
            payload.put("url",u);payload.put("downloadUrl",dl);
            payload.put("downloadLabel",label.getText().toString().trim());
            submitting=true;publish.setEnabled(false);publish.setText("Publishing…");
            FirebaseFunctions.getInstance().getHttpsCallable("publishAnnouncement").call(payload)
                .addOnCompleteListener(this,task->{
                    submitting=false;publish.setEnabled(true);publish.setText("Publish to Android users");
                    if(!task.isSuccessful()){
                        new AlertDialog.Builder(this).setTitle("Not published")
                            .setMessage(task.getException()==null?"Backend unavailable":task.getException().getLocalizedMessage())
                            .setPositiveButton("OK",null).show();return;
                    }
                    Toast.makeText(this,"Announcement published",Toast.LENGTH_LONG).show();
                    verifiedAdmin=true;visibleId=null;loadFeed();
                });
        });
        body.addView(publish,mp(12));
    }
    private void adminSignIn(){
        LinearLayout fields=column();fields.setPadding(d(17),d(5),d(17),0);
        EditText email=field("Admin Firebase email",false);email.setInputType(33);
        EditText password=field("Admin Firebase password",false);password.setInputType(129);
        fields.addView(email,mp(12));fields.addView(password,mp(8));
        new AlertDialog.Builder(this).setTitle("72Virgin administrator")
            .setMessage("Publishing requires a Firebase account with the verified nhwarner admin claim. Website passwords are not stored in this app.")
            .setView(fields).setNegativeButton("Cancel",null)
            .setPositiveButton("Sign in",(dialog,which)->{
                String e=email.getText().toString().trim();
                String p=password.getText().toString();
                if(e.isEmpty()||p.isEmpty())return;
                FirebaseAuth.getInstance().signInWithEmailAndPassword(e,p)
                    .addOnCompleteListener(this,task->{
                        if(!task.isSuccessful()){
                            Toast.makeText(this,"Admin sign-in failed",Toast.LENGTH_LONG).show();return;
                        }
                        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
                        if(user==null)return;
                        user.getIdToken(true).addOnCompleteListener(this,tokenTask->{
                            Map<String,Object> claims=tokenTask.isSuccessful()?
                                tokenTask.getResult().getClaims():Collections.emptyMap();
                            verifiedAdmin=Boolean.TRUE.equals(claims.get("announcementsAdmin")) &&
                                "nhwarner".equals(String.valueOf(claims.get("username")));
                            if(verifiedAdmin)renderPublisher();
                            else{
                                FirebaseAuth.getInstance().signOut();
                                Toast.makeText(this,"This Firebase account is not authorized as nhwarner",Toast.LENGTH_LONG).show();
                                ensureAuth();
                            }
                        });
                    });
            }).show();
    }
    @Override public void onBackPressed(){
        if(visibleId!=null){visibleId=null;load();return;}
        super.onBackPressed();
    }
    @Override protected void onDestroy(){
        if(listener!=null){listener.remove();listener=null;}
        super.onDestroy();
    }
}
