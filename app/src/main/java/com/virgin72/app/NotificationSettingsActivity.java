package com.virgin72.app;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
public final class NotificationSettingsActivity extends Activity {
    public static void open(Activity from){
        from.runOnUiThread(()->{if(!from.isFinishing()&&!from.isDestroyed())
            from.startActivity(new Intent(from,NotificationSettingsActivity.class));});
    }
    @Override public void onCreate(Bundle state){super.onCreate(state);PollingPush.settings(this);}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==PhonePush.PERMISSION_REQUEST){PollingPush.permissionResult(this);finish();}
    }
}
