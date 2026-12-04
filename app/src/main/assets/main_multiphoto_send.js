(function(){
 'use strict';
 if(window.top!==window||window.__p72MediaSends||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 const by=id=>document.getElementById(id), jobs=new Map();
 const uid=()=>typeof currentUserId==='undefined'?'':String(currentUserId||'');
 const peer=()=>typeof selectedChatId==='undefined'?'':String(selectedChatId||'');
 const route=()=>/^\/(?:index\.php)?$/.test(location.pathname)?new URLSearchParams(location.search).get('chat')||'':'';
 const valid=s=>!!s&&s!=='0'&&/^[A-Za-z0-9_-]{1,100}$/.test(s);
 const idOk=s=>/^[1-9][0-9]{0,19}$/.test(String(s));
 const box=()=>by('messagesContainer');
 const owned=j=>j.owner===uid();
 const cleared=j=>typeof isChatCleared==='function'&&isChatCleared(j.chat);
 const viewing=j=>owned(j)&&peer()===j.chat&&route()===j.chat&&box()&&
   (innerWidth>768||by('chatWindow')?.classList.contains('active'));
 const session=j=>window._activeUploads?.[j.id];
 const existing=(j,id)=>Array.from(box()?.querySelectorAll('.message[data-msg-id="'+id+'"]')||[])
   .some(row=>row.dataset.receiverId===j.chat&&row.dataset.senderId===j.owner);
 const toast=msg=>{if(typeof window.showToast==='function')window.showToast(msg,2600,false);};
 function media(raw){
   if(typeof raw!=='string'||!raw)return '';
   try {
     const url=new URL(raw.startsWith('uploads/')?'/'+raw:raw,location.href);
     return url.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(url.pathname)&&!url.pathname.includes('..')&&!url.search&&!url.hash?url.pathname:'';
   }catch(_){return '';}
 }
 function cache(j){
   if(!owned(j)||cleared(j)||!j.result||typeof ChatCache==='undefined')return;
   const v=j.result;
   try { Promise.resolve(ChatCache.saveMessage(j.chat,{id:v.id,sender_id:j.owner,receiver_id:j.chat,
     message:j.caption,image_url:v.image||null,video_url:v.video||null,video_thumbnail:v.thumb||null,
     created_at:j.time,type:'sent',reply_to:j.reply})).catch(()=>{}); }catch(_){}
 }
 function unlock(j){
   if(!viewing(j))return;
   const button=by('sendBtn');
   if(button?.title==='Uploading...'){button.disabled=false;button.title='';}
 }
 function mount(j){
   if(!viewing(j)||j.row.parentNode===box())return;
   const b=box(),mark=b.dataset.p72Chat;
   if(mark&&mark!==j.chat)return;
   b.querySelector('.empty-chat-state')?.remove();b.append(j.row);
 }
 function dispose(j){
   jobs.delete(j.id);
   clearTimeout(j.expire);
   j.row.remove();
   const s=session(j);
   if(s){
     if(typeof s.previewUrl==='string'&&s.previewUrl.startsWith('blob:'))URL.revokeObjectURL(s.previewUrl);
     delete window._activeUploads[j.id];
   }
 }
 function html(j){
   const v=j.result, esc=window.escapeHtml||((s)=>{const el=document.createElement('div');el.textContent=s;return el.innerHTML;});
   let out='';
   if(j.reply)out='<div class="msg-quoted" onclick="event.stopPropagation();jumpToQuotedMessage(\''+j.reply.msg_id+'\')"><div class="msg-quoted-bar"></div><div class="msg-quoted-body"><span class="msg-quoted-name">'+esc(j.reply.sender_name)+'</span><span class="msg-quoted-text">'+esc(j.reply.text)+'</span></div></div>';
   if(v.image)out+='<img src="'+v.image+'" alt="Image" loading="lazy" onclick="openLightbox(\''+v.image+'\',\'image\')" style="max-width:100%;max-height:400px;width:auto;height:auto;border-radius:12px;display:block;margin:4px 0;object-fit:contain;">';
   if(v.video)out+='<div class="video-wrapper" style="max-width:100%;border-radius:12px;margin:4px 0;overflow:hidden;position:relative;background:#1a1a2e;display:flex;align-items:center;justify-content:center;"><video controls preload="none" poster="'+v.thumb+'" style="max-width:100%;max-height:400px;width:auto;height:auto;border-radius:12px;display:block;background:#1a1a2e;"><source src="'+v.video+'" type="'+j.mime+'"></video></div>';
   if(j.caption)out+='<span class="msg-text">'+esc(j.caption)+'</span>';
   return out;
 }
 function paint(j){
   if(!viewing(j)||((box().dataset.p72Chat||j.chat)!==j.chat&&j.row.parentNode!==box()))return;
   if(j.result&&existing(j,j.result.id)){
     const v=j.result;
     if(j.type==='video'&&v.video&&window.__p72SenderStage)
       window.__p72SenderStage.confirmed(j.id,{chat:j.chat,id:v.id,url:v.video,poster:v.thumb});
     if(j.onPaint)j.onPaint(v);
     unlock(j);dispose(j);return;
   }
   mount(j);
   if(!j.result||j.row.parentNode!==box())return;
   const v=j.result;
   // The stock confirmer retains offline video staging, download controls, and geometry.
   jobs.delete(j.id);clearTimeout(j.expire);
   const b=box(), top=b.scrollTop, nearBottom=b.scrollHeight-top-b.clientHeight<80;
   window.replaceUploadBubbleWithMessage(j.id,html(j),{msgId:v.id,text:j.caption,imageUrl:v.image,videoUrl:v.video,videoThumb:v.thumb});
   if(!nearBottom)b.scrollTop=top;
   if(j.onPaint)j.onPaint(v);
   if(j.immediate&&v.raw.ai_reply&&typeof window.handleAIReplyAfterUpload==='function')window.handleAIReplyAfterUpload(v.raw);
   unlock(j);
 }
 let tick=false;
 function schedule(){
   if(tick||!jobs.size)return;
   tick=true;requestAnimationFrame(()=>{
     tick=false;
     for(const j of jobs.values()){
       if(!owned(j)){
         j.cancelled=true;try{j.xhr?.abort();}catch(_){}dispose(j);
       }else if(viewing(j))paint(j);
       else if(j.row.isConnected)j.row.remove();
     }
     const button=by('sendBtn');
     if(button?.title==='Uploading...'&&[...jobs.values()].some(j=>owned(j)&&!viewing(j))&&
        ![...jobs.values()].some(j=>viewing(j)&&!j.failed&&!j.result)){
       button.disabled=false;button.title='';
     }
   });
 }
 function snapshotReply(){
   const r=typeof replyToMessage==='undefined'?null:replyToMessage;
   return r&&idOk(r.msg_id)?{msg_id:String(r.msg_id),sender_name:String(r.sender_name||''),text:String(r.text||'')}:null;
 }
 function track(temp,caption,reply,type,mime,chat=peer(),owner=uid()){
   const id=String(temp),row=box()?.querySelector('[data-upload-id="'+id+'"]');
   if(!valid(chat)||!valid(owner)||!valid(id)||!session({id})||!row)return null;
   const j={id,row,chat,owner,caption:caption||'',reply,type,mime,time:new Date().toISOString()};
   if(!viewing(j))return null;
   jobs.set(id,j);return j;
 }
 function askCancel(j){
   if(j.result||j.committing){
     if(j.committing)toast('Almost sent. Check the chat before resending.');
     return;
   }
   j.cancelled=true;try{j.xhr?.abort();}catch(_){}
   unlock(j);dispose(j);
 }
 function failed(j,unknown){
   if(j.cancelled||!owned(j))return;
   j.failed=true;j.committing=false;j.xhr=null;
   clearTimeout(j.expire);j.expire=setTimeout(()=>dispose(j),300000);
   // Never replay a POST with an uncertain acknowledgement. Keep a visible outcome.
   const label=j.row.querySelector('.upload-cancel-label'),ring=j.row.querySelector('.upload-progress-ring');
   if(label)label.textContent=unknown?'Check whether it was sent':'Not sent';
   if(ring)ring.hidden=true;
   const cancel=j.row.querySelector('.upload-cancel-btn');
   if(cancel){cancel.title='Dismiss';cancel.setAttribute('aria-label','Dismiss');}
   unlock(j);schedule();
 }
 function accepted(j,raw,video){
   if(j.cancelled||!owned(j))return false;
   const id=String(raw.msg_id||''),image=media(raw.image_url);
   const url=media(raw.video_url)||media(video?.video_url), thumb=media(raw.video_thumbnail)||media(video?.video_thumbnail);
   if(!idOk(id)||(j.type==='image'?!image:!url)){failed(j,true);return false;}
   j.immediate=!!viewing(j);
   j.result={id,image,video:url,thumb,raw};
   cache(j);
   paint(j);
   if(jobs.has(j.id)){
     clearTimeout(j.expire);j.expire=setTimeout(()=>dispose(j),300000);
     // Cache the acknowledged row now; no need to hold the encoded source offscreen.
     const s=session(j);
     if(s&&typeof s.previewUrl==='string'&&s.previewUrl.startsWith('blob:')){
       URL.revokeObjectURL(s.previewUrl);
     }
     if(s)s.previewUrl='';
     j.row.querySelector('img,video')?.remove();
   }
   schedule();return true;
 }
 function progress(j,percent){
   const ring=j.row.querySelector('.upload-progress-ring'),label=j.row.querySelector('.upload-percent');
   if(ring)ring.style.setProperty('--progress',percent+'%');
   if(label)label.textContent=Math.round(percent)+'%';
 }
 function form(j){
   const f=new FormData();f.append('ajax_send','1');f.append('receiver_id',j.chat);f.append('message',j.caption);
   if(j.reply){f.append('reply_to_id',j.reply.msg_id);f.append('reply_to_name',j.reply.sender_name);f.append('reply_to_text',j.reply.text);}
   return f;
 }
 function post(j,url,body,timeout,onProgress,done){
   if(j.cancelled||!owned(j))return;
   const x=new XMLHttpRequest();j.xhr=x;
   const s=session(j);if(s)s.xhr=x;
   x.open('POST',url,true);x.timeout=timeout;
   if(url==='/api?ajax_send=1')x.upload.addEventListener('load',()=>{j.committing=true;},{once:true});
   x.upload.addEventListener('progress',e=>{if(!j.cancelled&&e.lengthComputable)progress(j,onProgress(e.loaded/e.total));});
   x.addEventListener('load',()=>{
     if(j.cancelled||!owned(j))return;
     let raw;
     try{raw=JSON.parse(x.responseText);}catch(_){}
     if(raw?.success===false){failed(j,false);return;}
     if(x.status<200||x.status>=300||raw?.success!==true){failed(j,url==='/api?ajax_send=1');return;}
     done(raw);
   });
   for(const event of ['error','timeout','abort'])x.addEventListener(event,()=>failed(j,url==='/api?ajax_send=1'),{once:true});
   try{x.send(body);}catch(_){failed(j,false);}
 }
 function single(type,stock){
   return function(file,temp,caption){
     if(!navigator.onLine||!file||!valid(route())||route()!==peer())return stock.apply(this,arguments);
     const j=track(temp,caption,snapshotReply(),type,/^video\/(mp4|webm|ogg|quicktime)$/.test(file.type)?file.type:'video/mp4');
     if(!j)return stock.apply(this,arguments);
     if(j.reply&&typeof cancelReply==='function')cancelReply();
     if(type==='image'){
       const reader=new FileReader();
       reader.onprogress=e=>{if(e.lengthComputable&&!j.cancelled)progress(j,50*e.loaded/e.total);};
       reader.onerror=()=>failed(j,false);
       reader.onload=()=>{
         if(j.cancelled||!owned(j))return;
         if(typeof reader.result!=='string'||!reader.result.startsWith('data:image/'))return failed(j,false);
         const f=form(j);f.append('image_data',reader.result);f.append('image_name',file.name||'image.jpg');
         post(j,'/api?ajax_send=1',f,180000,n=>50+n*45,v=>accepted(j,v));
       };
       reader.readAsDataURL(file);
     }else {
       const f=new FormData();f.append('upload_video_fast','1');f.append('video',file);
       post(j,'/api?upload_video_fast=1',f,300000,n=>n*90,video=>{
         const url=media(video.video_url);
         if(!url)return failed(j,false);
         const f=form(j);f.append('video_url',video.video_url);f.append('video_thumbnail_url',media(video.video_thumbnail)?video.video_thumbnail:'');
         post(j,'/api?ajax_send=1',f,120000,n=>90+n*8,v=>accepted(j,v,video));
       });
     }
     schedule();
   };
 }
 function install(){
   if(!by('chatWindow')||typeof window.uploadImageInstant!=='function'||typeof window.uploadVideoInstant!=='function'||
      typeof window.cancelUpload!=='function'||typeof window.replaceUploadBubbleWithMessage!=='function')return false;
   window.uploadImageInstant=single('image',window.uploadImageInstant);
   const stockVideo=window.uploadVideoInstant;
   const video=single('video',window.__p72SenderStage?.originalVideo||stockVideo);
   window.__p72MediaSends.video=video;
   if(!window.__p72SenderStage)window.uploadVideoInstant=video;
   const cancel=window.cancelUpload;
   window.cancelUpload=function(id){const j=jobs.get(String(id));if(j){if(viewing(j))askCancel(j);return;}return cancel.apply(this,arguments);};
   new MutationObserver(schedule).observe(by('chatWindow'),{subtree:true,childList:true,attributes:true,attributeFilter:['class','data-p72-chat']});
   window.addEventListener('popstate',schedule);
   return true;
 }
 window.__p72MediaSends={track,accepted,failed,progress,owned,dispose,unlock,schedule};
 if(!install()&&document.readyState==='loading')document.addEventListener('DOMContentLoaded',install,{once:true});
})();
;
(function(){
 'use strict';
 if(window.top!==window||window.__p72MultiPhotoSend||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 const MAX_FILES=10, MAX_FILE=10*1024*1024, MAX_TOTAL=50*1024*1024;
 const mediaType=/^image\/(jpeg|png|gif|webp)$/;
 const idPattern=/^[A-Za-z0-9_-]{1,100}$/;
 const by=id=>document.getElementById(id);
 const identity=()=>typeof currentUserId==='undefined'?'':String(currentUserId);
 const route=()=>location.pathname==='/'?(new URLSearchParams(location.search).get('chat')||''):'';
 const valid=x=>typeof x==='string'&&idPattern.test(x)&&x!=='0';
 const permits=(chat,owner)=>valid(chat)&&valid(owner)&&identity()===owner&&route()===chat&&
   (typeof selectedChatId==='undefined'||String(selectedChatId)===chat)&&
   by('chatWindow')?.classList.contains('active')&&!!by('messagesContainer');
 const toast=s=>typeof window.showToast==='function'?window.showToast(s,2500,false):console.warn(s);
 let draft=null,running=null,watch=null;
 const revoke=p=>{if(p&&p.url){URL.revokeObjectURL(p.url);p.url='';}};
 function dismiss(){
   const d=draft;draft=null;
   if(d)d.parts.forEach(revoke);
   by('p72MultiPhotoPreview')?.remove();
 }
 function groupId(){return 'album-'+Array.from(crypto.getRandomValues(new Uint8Array(12)),x=>x.toString(16).padStart(2,'0')).join('');}
 function prep(input){
   if(input&&input.type==='file')input.multiple=true;
 }
 function openPreview(){
   by('p72MultiPhotoPreview')?.remove();
   if(!draft)return;
   const host=by('mediaPreviewContainer'),input=by('userInput');
   if(!host||!input)return dismiss();
   const area=document.createElement('section');
   area.id='p72MultiPhotoPreview';
   area.setAttribute('aria-label','Selected photos');
   area.style.cssText='display:grid;gap:7px;padding:8px 10px;border-top:1px solid var(--border-separator,#ddd);background:var(--bg-input,var(--bg-container,Canvas));color:var(--text-primary,CanvasText)';
   const heading=document.createElement('div');
   heading.style.cssText='display:flex;align-items:center;gap:10px;justify-content:space-between';
   const count=document.createElement('strong');
   count.textContent=draft.parts.length+' photo'+(draft.parts.length===1?'':'s')+(draft.failed?' not sent':' selected');
   const clear=document.createElement('button');clear.type='button';clear.className='p72-multiphoto-cancel';
   clear.title='Clear selected photos';clear.textContent='Cancel';clear.onclick=dismiss;
   clear.style.cssText='-webkit-appearance:none;appearance:none;display:inline-flex;align-items:center;justify-content:center;min-height:32px;padding:0 12px;border:0;border-radius:999px;box-shadow:none;background:rgba(32,178,170,.15);color:var(--text-primary,#205d58);font:600 13px/1 system-ui;white-space:nowrap;cursor:pointer;touch-action:manipulation';
   heading.append(count,clear);area.append(heading);
   const strip=document.createElement('div');
   strip.style.cssText='display:flex;gap:8px;max-width:100%;overflow-x:auto;align-items:start';
   draft.parts.forEach((part,n)=>{
     const tile=document.createElement('div');tile.style.cssText='position:relative;flex:0 0 62px;height:62px';
     const thumb=document.createElement('img');thumb.src=part.url;thumb.alt=part.file.name||('Photo '+(n+1));
     thumb.style.cssText='width:100%;height:100%;object-fit:cover;border-radius:8px';
     const remove=document.createElement('button');remove.type='button';remove.textContent='×';
     remove.setAttribute('aria-label','Remove photo '+(n+1));
     remove.style.cssText='-webkit-appearance:none;appearance:none;position:absolute;top:2px;right:2px;display:grid;place-items:center;padding:0;border:0;border-radius:50%;box-shadow:none;color:white;background:#222b;width:25px;height:25px;font:600 17px/1 system-ui;cursor:pointer;touch-action:manipulation';
     remove.onclick=()=>{
       if(!draft)return;
       const i=draft.parts.indexOf(part);if(i<0)return;
       revoke(part);draft.parts.splice(i,1);
       if(draft.parts.length)openPreview();else dismiss();
     };
     tile.append(thumb,remove);strip.append(tile);
   });
   area.append(strip);
   const send=document.createElement('button');send.type='button';send.className='p72-multiphoto-send';
   send.textContent=draft.failed?'Retry unsent photos':'Send photos';
   send.style.cssText='justify-self:end;border:0;border-radius:18px;padding:7px 14px;background:var(--focus-border,#168477);color:#fff';
   send.onclick=sendDraft;area.append(send);
   host.after(area);
 }
 function pick(e){
   const target=e.target;
   if(target?.id!=='imageFileInput'||!e.isTrusted)return;
   const files=Array.from(target.files||[]);
   if(files.length<2){if(files.length&&draft)dismiss();return;}
   const chat=route(),owner=identity();
   if(!permits(chat,owner)||typeof window.createUploadBubble!=='function'||typeof window.replaceUploadBubbleWithMessage!=='function')return;
   e.stopImmediatePropagation();
   if(running){target.value='';toast('Wait for your current photos to finish.');return;}
   if(files.length>MAX_FILES||files.some(f=>!mediaType.test(f.type)||!f.size||f.size>MAX_FILE)||
      files.reduce((n,f)=>n+f.size,0)>MAX_TOTAL){
     target.value='';toast('Select up to 10 JPG, PNG, GIF or WEBP photos, each under 10 MB and 50 MB total.');return;
   }
   dismiss();
   if(typeof window.removeMediaPreview==='function')window.removeMediaPreview();
   target.value='';
   draft={chat,owner,group:groupId(),parts:files.map(file=>({file,url:URL.createObjectURL(file)})),failed:false};
   openPreview();
 }
 function data(part){
   return new Promise((resolve,reject)=>{
     const r=new FileReader();r.onerror=reject;
     r.onload=()=>typeof r.result==='string'&&r.result.startsWith('data:'+part.file.type+';base64,')?resolve(r.result):reject(new Error('Invalid image'));
     r.readAsDataURL(part.file);
   });
 }
 function source(raw){
   try{
     const url=new URL(typeof raw==='string'&&raw.startsWith('uploads/')?'/'+raw:raw,location.href);
     return url.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(url.pathname)&&!url.pathname.includes('..')&&!url.search&&!url.hash?url.pathname:'';
   }catch(_){return '';}
 }
 function replyInfo(){
   if(typeof replyToMessage==='undefined'||!replyToMessage)return null;
   const r=replyToMessage;
   if(!valid(String(r.msg_id||'')))return null;
   return {msg_id:String(r.msg_id),sender_name:String(r.sender_name||'').slice(0,160),text:String(r.text||'').slice(0,4000)};
 }
 function serverSend(form,session){
   return new Promise(resolve=>{
     const xhr=new XMLHttpRequest();session.xhr=xhr;
     xhr.upload?.addEventListener('load',()=>{session.committing=true;},{once:true});
     xhr.open('POST','/api?ajax_send=1',true);xhr.timeout=120000;
     xhr.upload?.addEventListener('progress',e=>{if(e.lengthComputable&&session.progress)session.progress(Math.round(e.loaded/e.total*90));});
     xhr.addEventListener('load',()=>{
       try{
         const v=JSON.parse(xhr.responseText);
         if(v&&v.success===false)resolve({kind:'rejected',reason:String(v.message||'Photo rejected')});
         else if(xhr.status>=200&&xhr.status<300&&v&&v.success===true&&/^[1-9][0-9]{0,19}$/.test(String(v.msg_id)))resolve({kind:'accepted',v});
         else resolve({kind:'unknown'});
       }catch(_){resolve({kind:'unknown'});}
     });
     for(const ev of ['abort','error','timeout'])xhr.addEventListener(ev,()=>resolve({kind:'unknown'}));
     try{xhr.send(form);}catch(_){resolve({kind:'unknown'});}
   });
 }
 function startBubble(part){
   // The stock bubble owns and revokes its own URL. Keep the draft URL until its result.
   const preview=URL.createObjectURL(part.file);
   const temp=window.createUploadBubble('image',preview,part.file.name);
   if(!temp)URL.revokeObjectURL(preview);
   return temp;
 }
 function decorate(d,part,result){
   if(!permits(d.chat,d.owner))return;
   const row=by('messagesContainer').querySelector('.message.sent[data-msg-id="'+result.id+'"]');
   if(result.image&&row&&row.dataset.senderId===d.owner&&row.dataset.receiverId===d.chat){
     row.dataset.p72PhotoGroup=d.group;row.dataset.p72PhotoIndex=String(part.index);
     document.dispatchEvent(new CustomEvent('p72-multiphoto-part',{detail:{chat:d.chat,group:d.group,id:result.id,index:part.index,count:d.count,url:result.image}}));
   }
 }
 async function sendDraft(){
   const d=draft,input=by('userInput'),transport=window.__p72MediaSends;
   if(!d||running||!transport||!permits(d.chat,d.owner))return;
   if(!navigator.onLine){toast('Turn on internet to send these photos.');return;}
   const value=input?.value.trim()||'',reply=replyInfo();
   if(!d.failed){
     d.count=d.parts.length;
     d.parts.forEach((p,i)=>{p.index=i;p.caption=i===0?value:'';p.reply=i===0?reply:null;});
     if(input){input.value='';input.style.height='48px';}
     if(reply&&typeof window.cancelReply==='function')window.cancelReply();
   }
   running=d;draft=null;by('p72MultiPhotoPreview')?.remove();
   // Snapshot all items while the original thread is visible. Once queued, none
   // of the requests depend on that thread still being selected.
   const batch=d.parts.map(part=>{
     const temp=startBubble(part);
     const j=temp&&transport.track(temp,part.caption,part.reply,'image','',d.chat,d.owner);
     if(!j&&temp)window.cancelUpload(temp);
     if(j){j.onPaint=v=>decorate(d,part,v);j.progress=n=>transport.progress(j,n);}
     return {part,j};
   });
   const remaining=[];
   try{
     for(const {part,j} of batch){
       if(!j){remaining.push(part);continue;}
       if(j.cancelled||!transport.owned(j)){revoke(part);continue;}
       if(!navigator.onLine){transport.failed(j,false);revoke(part);continue;}
       let encoded='';
       try{encoded=await data(part);}catch(_){transport.failed(j,false);revoke(part);continue;}
       if(j.cancelled||!transport.owned(j)){revoke(part);continue;}
       const form=new FormData();form.append('ajax_send','1');form.append('receiver_id',d.chat);
       form.append('message',part.caption);form.append('image_data',encoded);form.append('image_name',part.file.name||'image.jpg');
       if(/^album-[a-f0-9]{24}$/.test(d.group)&&Number.isInteger(d.count)&&d.count>=2&&d.count<=MAX_FILES&&
          Number.isInteger(part.index)&&part.index>=0&&part.index<d.count){
         form.append('album_id',d.group);form.append('album_index',String(part.index));form.append('album_total',String(d.count));
       }
       if(part.reply){form.append('reply_to_id',part.reply.msg_id);form.append('reply_to_name',part.reply.sender_name);form.append('reply_to_text',part.reply.text);}
       const outcome=await serverSend(form,j);
       if(j.cancelled||!transport.owned(j)){revoke(part);continue;}
       if(outcome.kind==='accepted'){transport.accepted(j,outcome.v);revoke(part);continue;}
       if(outcome.kind==='rejected'&&permits(d.chat,d.owner)){
         transport.dispose(j);remaining.push(part);toast(outcome.reason);
       }else{
         transport.failed(j,outcome.kind==='unknown');revoke(part);
         if(outcome.kind==='unknown'&&permits(d.chat,d.owner))toast('Delivery of one photo is uncertain. Check the chat before resending.');
       }
     }
   }finally{
     running=null;d.parts=remaining;
     if(remaining.length&&permits(d.chat,d.owner)){d.failed=true;draft=d;openPreview();}
     else remaining.forEach(revoke);
     if(permits(d.chat,d.owner)&&typeof window.getSendBtnIconState==='function')window.getSendBtnIconState();
   }
 }
 function intercept(e){
   if(!draft||!e.isTrusted)return;
   if(e.type==='click'&&!e.target.closest('#sendBtn'))return;
   if(e.type==='keydown'&&(e.target?.id!=='userInput'||e.key!=='Enter'||e.shiftKey||e.isComposing||innerWidth<=768))return;
   if(!permits(draft.chat,draft.owner))return dismiss();
   e.preventDefault();e.stopImmediatePropagation();void sendDraft();
 }
 function setup(){
   prep(by('imageFileInput'));
   if(!watch&&window.MutationObserver&&by('chatWindow')){
     watch=new MutationObserver(()=>{
       prep(by('imageFileInput'));
       if(draft&&!permits(draft.chat,draft.owner))dismiss();
     });
     watch.observe(by('chatWindow'),{attributes:true,attributeFilter:['class'],childList:true,subtree:true});
   }
 }
 document.addEventListener('change',pick,true);
 document.addEventListener('click',intercept,true);
 document.addEventListener('keydown',intercept,true);
 window.addEventListener('popstate',()=>{if(draft&&!permits(draft.chat,draft.owner))dismiss();});
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',setup,{once:true});
 else setup();
 window.__p72MultiPhotoSend={version:1};
})()
