package com.virgin72.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

/** Explicit document selection and preview in the original chat composer; never exported. */
public final class OfflineOutboxPickerActivity extends Activity {
    private static final int PICK=8101, ONLINE_PICK=8102;
    private String onlineToken;
    private String owner,chat;
    @Override protected void onCreate(Bundle old){
        super.onCreate(old);
        onlineToken=getIntent().getStringExtra(MainPhotoPicker.TOKEN);
        if(onlineToken!=null){
            if(!MainPhotoPicker.waiting(onlineToken)){finish();return;}
            if(old==null){
                try{
                    if(android.os.Build.VERSION.SDK_INT<33)throw new android.content.ActivityNotFoundException();
                    startActivityForResult(MainPhotoPicker.photoIntent(),ONLINE_PICK);
                }catch(RuntimeException unavailable){
                    try{startActivityForResult(MainPhotoPicker.legacyIntent(),ONLINE_PICK);}
                    catch(RuntimeException e){MainPhotoPicker.complete(onlineToken,null);finish();}
                }
            }
            return;
        }
        owner=getIntent().getStringExtra("owner");
        chat=getIntent().getStringExtra("chat");
        if(!OfflineOutbox.accountMatches(this,owner)||!OfflineOutbox.chatOk(chat)){finish();return;}
        if(old==null){
            String kind=getIntent().getStringExtra("kind");
            if(!"image".equals(kind)&&!"video".equals(kind)){finish();return;}
            Intent choose=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(kind+"/*").addCategory(Intent.CATEGORY_OPENABLE)
               .putExtra(Intent.EXTRA_MIME_TYPES,"image".equals(kind)
                   ? new String[]{"image/jpeg","image/png","image/gif","image/webp"}
                   : new String[]{"video/mp4","video/webm","video/ogg"})
               .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(choose,PICK);}
            catch(Exception e){Toast.makeText(this,"No Android file picker is available",Toast.LENGTH_SHORT).show();finish();}
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(onlineToken!=null){
            MainPhotoPicker.complete(onlineToken,code==ONLINE_PICK&&result==RESULT_OK?MainPhotoPicker.results(data):null);
            finish();return;
        }
        if(code!=PICK||result!=RESULT_OK||data==null||data.getData()==null){finish();return;}
        Uri key=data.getData();
        String filename="attachment";
        try(Cursor c=getContentResolver().query(key,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)filename=c.getString(0);
        }catch(Exception ignored){}
        String file=filename;
        String mime=getContentResolver().getType(key);
        new Thread(()->{
            try{OfflineOutbox.enqueueUri(this,owner,chat,key,file,mime,"draft");runOnUiThread(this::finish);}
            catch(Exception e){runOnUiThread(()->{
                Toast.makeText(this,e.getMessage()==null?"Could not open this file":e.getMessage(),Toast.LENGTH_LONG).show();
                finish();
            });}
        },"72-outbox-copy").start();
    }
}
