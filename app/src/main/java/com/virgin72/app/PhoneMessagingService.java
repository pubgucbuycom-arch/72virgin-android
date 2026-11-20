package com.virgin72.app;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;
public final class PhoneMessagingService extends FirebaseMessagingService {
    @Override public void onNewToken(String token){PhonePush.sync(this);}
    @Override public void onMessageReceived(RemoteMessage msg){
        Map<String,String> d=msg.getData();
        if("announcement".equals(d.get("category"))){
            AnnouncementNotifications.show(this,d.get("id"),d.get("title"),d.get("preview"));
            return;
        }
        if(d.get("owner")==null || d.get("category")==null || d.get("event")==null)return;
        try{PhonePush.display(this,d.get("owner"),d.get("category"),d.get("event"));}
        catch(Exception ignored){/* Never display an alert for an unverified session. */}
    }
}
