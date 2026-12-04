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
 function cancelBubble(temp,d){
   if(temp&&permits(d.chat,d.owner)&&window._activeUploads?.[temp]&&typeof window.cancelUpload==='function')window.cancelUpload(temp);
 }
 function paint(d,part,temp,answer){
   const id=String(answer.msg_id),url=source(answer.image_url);
   if(!permits(d.chat,d.owner))return;
   const box=by('messagesContainer');
   let row=box.querySelector('.message.sent[data-msg-id="'+id+'"]');
   const esc=typeof window.escapeHtml==='function'?window.escapeHtml:v=>{const el=document.createElement('div');el.textContent=v;return el.innerHTML;};
   if(!row&&temp&&box.querySelector('[data-upload-id="'+temp+'"]')){
     const html=(url?'<img src="'+url+'" alt="Image" loading="lazy" onclick="openLightbox(\''+url+'\',\'image\')" style="max-width:100%;max-height:400px;width:auto;height:auto;border-radius:12px;display:block">':'')+
       (part.caption?'<span class="msg-text">'+esc(part.caption)+'</span>':'');
     window.replaceUploadBubbleWithMessage(temp,html,{msgId:id,text:part.caption,imageUrl:url});
     row=box.querySelector('.message.sent[data-msg-id="'+id+'"]');
   }else if(!row&&url&&typeof window.appendSentMessage==='function'){
     window.appendSentMessage(part.caption,url,null,null,part.reply,id);
     row=box.querySelector('.message.sent[data-msg-id="'+id+'"]');
   }
   if(typeof lastMessageId!=='undefined')lastMessageId=Math.max(lastMessageId,Number(id)||0);
   if(url&&row&&row.dataset.senderId===d.owner&&row.dataset.receiverId===d.chat){
     row.dataset.p72PhotoGroup=d.group;row.dataset.p72PhotoIndex=String(part.index);
     document.dispatchEvent(new CustomEvent('p72-multiphoto-part',{detail:{chat:d.chat,group:d.group,id,index:part.index,count:d.count,url}}));
   }
   if(answer.ai_reply&&typeof window.handleAIReplyAfterUpload==='function')window.handleAIReplyAfterUpload(answer);
 }
 async function sendDraft(){
   const d=draft,input=by('userInput');
   if(!d||running||!permits(d.chat,d.owner))return;
   if(!navigator.onLine){toast('Turn on internet to send these photos.');return;}
   const value=input?.value.trim()||'',reply=replyInfo();
   if(!d.failed){
     d.count=d.parts.length;
     d.parts.forEach((p,i)=>{p.index=i;p.caption=i===0?value:'';p.reply=i===0?reply:null;});
     if(input){input.value='';input.style.height='48px';}
     if(reply&&typeof window.cancelReply==='function')window.cancelReply();
   }
   running=d;draft=null;by('p72MultiPhotoPreview')?.remove();
   try{
     for(let i=0;i<d.parts.length;){
       const part=d.parts[i];
       if(!permits(d.chat,d.owner)||!navigator.onLine)break;
       const temp=startBubble(part),session=window._activeUploads?.[temp]||{};
       session.progress=percent=>{if(temp&&permits(d.chat,d.owner)&&typeof window.updateUploadProgress==='function')window.updateUploadProgress(temp,percent);};
       let encoded='';
       try{encoded=await data(part);}catch(_){cancelBubble(temp,d);break;}
       if(!permits(d.chat,d.owner)||!navigator.onLine||session.cancelled){cancelBubble(temp,d);break;}
       const form=new FormData();form.append('ajax_send','1');form.append('receiver_id',d.chat);
       form.append('message',part.caption);form.append('image_data',encoded);form.append('image_name',part.file.name||'image.jpg');
       if(/^album-[a-f0-9]{24}$/.test(d.group)&&Number.isInteger(d.count)&&d.count>=2&&d.count<=MAX_FILES&&
          Number.isInteger(part.index)&&part.index>=0&&part.index<d.count){
         form.append('album_id',d.group);form.append('album_index',String(part.index));form.append('album_total',String(d.count));
       }
       if(part.reply){form.append('reply_to_id',part.reply.msg_id);form.append('reply_to_name',part.reply.sender_name);form.append('reply_to_text',part.reply.text);}
       const outcome=await serverSend(form,session);
       if(outcome.kind==='accepted'){
         revoke(part);d.parts.splice(i,1);
         try{paint(d,part,temp,outcome.v);}catch(_){}
         continue;
       }
       cancelBubble(temp,d);
       if(outcome.kind==='unknown'){
         // A timed-out or aborted request can already have been committed. Never replay it.
         revoke(part);d.parts.splice(i,1);
         if(permits(d.chat,d.owner))toast('Delivery of one photo is uncertain. Check the chat before resending.');
       }else if(permits(d.chat,d.owner))toast(outcome.reason);
       break;
     }
   }finally{
     running=null;
     if(d.parts.length&&permits(d.chat,d.owner)){d.failed=true;draft=d;openPreview();}
     else d.parts.forEach(revoke);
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
