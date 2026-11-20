package com.virgin72.app;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;

final class AnnouncementNotifications {
    static final String TOPIC="72virgin_announcements";
    private static final String CHANNEL="72virgin_announcements_v1";
    private AnnouncementNotifications(){}
    static void show(Context c,String id,String title,String preview){
        if(id==null||id.length()>150)return;
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null)return;
        if(Build.VERSION.SDK_INT>=24 && !nm.areNotificationsEnabled())return;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel ch=new NotificationChannel(CHANNEL,"72Virgin announcements",NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Official Android app updates and announcements");
            nm.createNotificationChannel(ch);
        }
        Intent intent=new Intent(c,AnnouncementActivity.class);
        intent.putExtra(AnnouncementActivity.EXTRA_ID,id);
        intent.setAction("com.virgin72.app.announcement."+id);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        PendingIntent tap=PendingIntent.getActivity(c,id.hashCode(),intent,flags);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL):new Notification.Builder(c);
        int icon=c.getResources().getIdentifier("ic_notification_dove","drawable",c.getPackageName());
        if(icon==0)icon=android.R.drawable.ic_dialog_info;
        b.setSmallIcon(icon).setContentTitle(title==null||title.isEmpty()?"72Virgin update":title)
          .setContentText(preview==null?"New announcement":preview)
          .setStyle(new Notification.BigTextStyle().bigText(preview==null?"New announcement":preview))
          .setContentIntent(tap).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        nm.notify("72virgin_announcement",id.hashCode(),b.build());
    }
}
