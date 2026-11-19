package com.virgin72.app;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.FirebaseMessaging;
import java.util.concurrent.TimeUnit;
public final class NotificationSettingsActivity extends Activity {
    public static void open(Activity from){
        from.runOnUiThread(()->{if(!from.isFinishing()&&!from.isDestroyed())
            from.startActivity(new Intent(from,NotificationSettingsActivity.class));});
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        new AlertDialog.Builder(this).setTitle("72Virgin Android notifications")
          .setMessage("Phone alert test checks the Android notification bar. Firebase token checks whether this APK is registered with Firebase. Website message notifications require a sender.")
          .setPositiveButton("Phone alert test",(d,w)->{PollingPush.test(this);finish();})
          .setNeutralButton("Firebase token",(d,w)->firebaseToken())
          .setNegativeButton("Notification preferences",(d,w)->PollingPush.settings(this))
          .setOnCancelListener(d->finish()).show();
    }
    private void firebaseToken(){
        new Thread(()->{
            try {
                String token=Tasks.await(FirebaseMessaging.getInstance().getToken(),20,TimeUnit.SECONDS);
                if(token==null||token.isEmpty())throw new IllegalStateException("Token empty");
                runOnUiThread(()->{
                    if(isFinishing())return;
                    new AlertDialog.Builder(this).setTitle("Firebase connected")
                      .setMessage("FCM registration token received. Copy it only for testing in your Firebase Console. Do not share it publicly.")
                      .setPositiveButton("Copy token",(d,w)->{
                          ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                          if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("72Virgin FCM test token",token));
                          Toast.makeText(this,"Token copied",Toast.LENGTH_SHORT).show();
                          finish();
                      })
                      .setNegativeButton("Close",(d,w)->finish()).setOnCancelListener(d->finish()).show();
                });
            }catch(Exception ex){
                runOnUiThread(()->new AlertDialog.Builder(this)
                  .setTitle("Firebase token unavailable")
                  .setMessage("Firebase registration did not complete. Check Google Play services, internet access, and app configuration.")
                  .setPositiveButton("Close",(d,w)->finish())
                  .setOnCancelListener(d->finish()).show());
            }
        },"fcm-token-check").start();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==PhonePush.PERMISSION_REQUEST){PollingPush.permissionResult(this);finish();}
    }
}
