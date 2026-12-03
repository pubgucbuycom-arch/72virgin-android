package com.virgin72.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

/** Explicit document selection and confirmation; never exported. */
public final class OfflineOutboxPickerActivity extends Activity {
    private static final int PICK=8101;
    private String owner,chat;
    @Override protected void onCreate(Bundle old){
        super.onCreate(old);
        owner=getIntent().getStringExtra("owner");
        chat=getIntent().getStringExtra("chat");
        if(!OfflineOutbox.accountMatches(this,owner)||!OfflineOutbox.chatOk(chat)){finish();return;}
        if(old==null){
            Intent choose=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
              .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/gif","image/webp",
                  "video/mp4","video/webm","video/ogg","audio/mp4","audio/mpeg","audio/ogg","audio/webm","audio/wav"})
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivityForResult(choose,PICK);}
            catch(Exception e){Toast.makeText(this,"No Android file picker is available",Toast.LENGTH_SHORT).show();finish();}
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=PICK||result!=RESULT_OK||data==null||data.getData()==null){finish();return;}
        Uri key=data.getData();
        String filename="attachment";
        try(Cursor c=getContentResolver().query(key,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)filename=c.getString(0);
        }catch(Exception ignored){}
        String file=filename;
        String mime=getContentResolver().getType(key);
        new AlertDialog.Builder(this).setTitle("Queue this file?")
          .setMessage(file+"\nIt will send to this chat when the app is open and connected.")
          .setNegativeButton("Cancel",(d,w)->finish())
          .setOnCancelListener(d->finish())
          .setPositiveButton("Queue",(d,w)->new Thread(()->{
             String resultText="File queued";
             try{OfflineOutbox.enqueueUri(this,owner,chat,key,file,mime,null);}
             catch(Exception e){resultText=e.getMessage()==null?"Could not queue this file":e.getMessage();}
             String note=resultText;
             runOnUiThread(()->{Toast.makeText(this,note,Toast.LENGTH_LONG).show();finish();});
          },"72-outbox-copy").start()).show();
    }
}
