(function(){
 'use strict';
 if(window!==window.top||window.__p72MainChatAlbums||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 const route=()=>location.pathname==='/'?new URLSearchParams(location.search).get('chat')||'':'';
 const safe=s=>typeof s==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(s)&&s!=='0';
 const names=new WeakMap(),groups=new Map();
 const groupKey=x=>typeof x==='string'&&/^[A-Za-z0-9_-]{16,100}$/.test(x);
 let lastOwner='',journal=Object.create(null);
 const ttl=30*24*60*60*1000;
 function owner(){try{const x=String(currentUserId||'');return safe(x)?x:'';}catch(_){return '';}}
 function account(){
   const now=owner();
   if(now!==lastOwner){
     lastOwner=now;journal=Object.create(null);
     if(now)try{
       const raw=localStorage.getItem('p72-own-albums-v3:'+now),time=Date.now();
       if(raw&&raw.length<60000){
         const saved=JSON.parse(raw);
         for(const k of Object.keys(saved).slice(-240)){
           const part=saved[k];
           if(part?.sender===now&&Number.isFinite(part.at)&&part.at<=time&&time-part.at<ttl)journal[k]=part;
         }
       }
     }catch(_){}
   }
   return now;
 }
 function uploadUri(value){
   if(typeof value!=='string'||!value)return null;
   try{
     const p=new URL(value,location.origin+'/');
     return p.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(p.pathname)&&!p.pathname.includes('..')&&!p.search&&!p.hash?p:null;
   }catch(_){return null;}
 }
 function ownPart(info){
   const who=account(),chat=route();
   if(!who||!safe(chat)||!info||info.chat!==chat||!groupKey(info.group)||!safe(info.id)||
     !Number.isInteger(info.index)||!Number.isInteger(info.count)||info.count<2||info.count>30||info.index<0||info.index>=info.count)return;
   const existing=document.querySelector('#messagesContainer .message.sent[data-msg-id="'+info.id+'"]');
   const acknowledged=uploadUri(info.url||existing?.querySelector(':scope>img')?.getAttribute('src'));
   if(!acknowledged)return;
   journal[chat+':'+info.id]={id:info.group,index:info.index,total:info.count,sender:who,src:acknowledged.href,at:Date.now()};
   const keys=Object.keys(journal);
   for(let i=0;i<keys.length-240;i++)delete journal[keys[i]];
   try{localStorage.setItem('p72-own-albums-v3:'+who,JSON.stringify(journal));}catch(_){}
   schedule();
 }
 document.addEventListener('p72-multiphoto-part',e=>ownPart(e.detail));
 const el=(name,className,text)=>{
   const n=document.createElement(name);if(className)n.className=className;if(text)n.textContent=text;return n;
 };
 function style(){
   if(document.getElementById('p72MainChatAlbumCss'))return;
   const tag=el('style');tag.id='p72MainChatAlbumCss';
   tag.textContent='.p72-album-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:3px;width:min(66vw,270px);max-width:100%;border-radius:10px;overflow:hidden}.p72-album-tile{position:relative;min-width:0;aspect-ratio:1;background:#34373b;border:0;padding:0;overflow:hidden;cursor:pointer}.p72-album-tile img{display:block;width:100%;height:100%;object-fit:cover}.p72-album-more{position:absolute;inset:0;display:grid;place-items:center;background:#0009;color:white;font-size:1.4rem;font-weight:600}.p72-album-tail{display:none!important}.p72-album-base-image{display:none!important}.p72-album-nav{position:absolute;inset:42% 10px auto;z-index:6;display:flex;justify-content:space-between;pointer-events:none}.p72-album-nav button{pointer-events:auto;width:42px;height:42px;border:0;border-radius:50%;background:#23252bbb;color:white;font-size:24px;cursor:pointer}.p72-album-count{position:absolute;z-index:6;top:64px;left:50%;transform:translateX(-50%);padding:3px 9px;border-radius:20px;background:#23252bbb;color:white;pointer-events:none}.p72-album-nav button:disabled{visibility:hidden}';
   (document.head||document.documentElement).append(tag);
 }
 function read(row){
   const who=account(),server={id:row.dataset.p72AlbumId,index:row.dataset.p72AlbumIndex,total:row.dataset.p72AlbumTotal,sender:row.dataset.senderId};
   const local=who&&row.matches('.message.sent')&&(names.get(row)||journal[route()+':'+row.dataset.msgId]);
   const meta=groupKey(server.id)?server:(local?.sender===who&&(!local.at||Date.now()-local.at<ttl)?local:null);
   if(!groupKey(meta?.id))return null;
   const rawIndex=String(meta.index),rawTotal=String(meta.total);
   if(!/^(?:0|[1-9][0-9]?)$/.test(rawIndex)||!/^[1-9][0-9]?$/.test(rawTotal))return null;
   const index=Number(rawIndex),total=Number(rawTotal),mid=row.dataset.msgId;
   if(total<2||total>30||index>=total||!safe(mid)||!row.matches('.message.sent,.message.received')||
      row.matches('.p72-local-pending,.uploading')||row.querySelector('video,audio,.voice-message')||(index>0&&row.querySelector('.msg-text,.msg-quoted')))return null;
   const photos=[...row.querySelectorAll(':scope>img,:scope>img.image-attachment,:scope>.image-wrapper>img')];
   if(photos.length!==1)return null;
   const img=photos[0],uri=uploadUri(img.getAttribute('src'));
   if(!uri||meta===local&&local.src!==uri.href)return null;
   const sender=meta.sender;
   if(!safe(sender))return null;
   return {album:meta.id,index,total,id:mid,sender,row,img,src:uri.href,chat:route()};
 }
 function open(batch,at){
   const source=batch[at];
   if(!source||route()!==source.chat||!source.row.isConnected||typeof window.__p72OpenChatPhoto!=='function')return;
   if(!window.__p72OpenChatPhoto({...source,url:source.src,lane:'remote',kind:'image'}))return;
   const panel=document.getElementById('p72-chat-photo-view');if(!panel)return;
   const nav=el('div','p72-album-nav'),prev=el('button','', '‹'),next=el('button','', '›');
   const count=el('span','p72-album-count',(at+1)+' / '+batch.length);
   prev.type=next.type='button';prev.setAttribute('aria-label','Previous photo');next.setAttribute('aria-label','Next photo');
   prev.disabled=at===0;next.disabled=at===batch.length-1;
   prev.onclick=e=>{if(e.isTrusted)open(batch,at-1);};next.onclick=e=>{if(e.isTrusted)open(batch,at+1);};
   nav.append(prev,next);panel.append(nav,count);
   panel.addEventListener('keydown',e=>{
     if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;
     const target=e.key==='ArrowRight'?at+1:at-1;
     if(batch[target]){e.preventDefault();open(batch,target);}
   });
   const stage=panel.querySelector('.p72-photo-stage');
   let start=null;
   stage?.addEventListener('touchstart',e=>{if(e.touches.length===1)start=[e.touches[0].clientX,e.touches[0].clientY];},{passive:true});
   stage?.addEventListener('touchcancel',()=>{start=null;},{passive:true});
   stage?.addEventListener('touchend',e=>{
     if(!start||e.changedTouches.length!==1)return;
     const x=e.changedTouches[0].clientX-start[0],y=e.changedTouches[0].clientY-start[1];start=null;
     if(Math.abs(x)>=42&&Math.abs(x)>Math.abs(y)*1.5&&batch[at+(x<0?1:-1)]){
       if(e.cancelable)e.preventDefault();open(batch,at+(x<0?1:-1));
     }
   },{passive:false});
 }
 function unmount(g){
   g.grid.remove();
   g.batch.forEach((card,i)=>{card.img.classList.remove('p72-album-base-image');if(i)card.row.classList.remove('p72-album-tail');});
 }
 function draw(){
   const chat=route(),list=document.getElementById('messagesContainer');
   const desired=new Map();
   const shown=list?.dataset.p72Chat||String(window._phpRenderedChatId||'');
   if(safe(chat)&&shown===chat&&typeof window.__p72OpenChatPhoto==='function'){
     let run=[];
     function closeRun(){
       const first=run[0];
       // Fail closed when a batch is partial, deleted, malformed, or happens to be interleaved.
       // No hiding/re-ordering the existing independent messages in those cases.
       if(first&&run.length===first.total&&run.every((item,i)=>item.index===i&&item.total===first.total))
         desired.set(chat+':'+first.sender+':'+first.album,run);
       run=[];
     }
     for(const n of list.children){
       const info=read(n),prior=run[run.length-1];
       if(!info){closeRun();continue;}
       if(prior&&(info.album!==prior.album||info.sender!==prior.sender||info.index!==prior.index+1))closeRun();
       run.push(info);
     }
     closeRun();
   }
   for(const [key,g] of groups){
     const next=desired.get(key);
     if(next?.every((n,i)=>g.batch[i]?.row===n.row&&g.batch[i].img===n.img&&g.batch[i].src===n.src)&&g.grid.isConnected){desired.delete(key);continue;}
     unmount(g);groups.delete(key);
   }
   for(const [key,batch] of desired){
     style();const grid=el('div','p72-album-grid');
     grid.setAttribute('aria-label',batch.length+' photos');
     batch.slice(0,4).forEach((card,i)=>{
       const button=el('button','p72-album-tile'),thumb=el('img');
       button.type='button';button.setAttribute('aria-label','Open photo '+(i+1)+' of '+batch.length);
       thumb.src=card.src;thumb.alt='';thumb.loading='lazy';button.append(thumb);
       if(i===3&&batch.length>4)button.append(el('span','p72-album-more','+'+(batch.length-4)));
       button.onclick=e=>{if(e.isTrusted)open(batch,i);};
       grid.append(button);
     });
     batch[0].row.insertBefore(grid,batch[0].img.parentNode===batch[0].row?batch[0].img:batch[0].img.parentNode);
     batch.forEach((card,i)=>{card.img.classList.add('p72-album-base-image');if(i)card.row.classList.add('p72-album-tail');});
     groups.set(key,{batch,grid});
   }
 }
 let queued=false;
 function schedule(){if(queued)return;queued=true;queueMicrotask(()=>{queued=false;draw();});}
 // Local sender journaling can supply exact metadata without ever altering site message text.
 window.__p72MainChatAlbums={refresh:schedule,ownPart, mark(row,meta){
   if(row?.matches?.('.message[data-msg-id]')&&meta&&meta.chat===route()){
     const src=uploadUri(meta.url||row.querySelector(':scope>img')?.getAttribute('src'));
     if(src){names.set(row,{id:meta.id,index:meta.index,total:meta.total,sender:meta.sender,src:src.href});schedule();}
   }
 }};
 function start(){
   const thread=document.getElementById('chatWindow')||document.getElementById('messagesContainer');
   if(!thread)return;
   new MutationObserver(schedule).observe(thread,{subtree:true,childList:true,attributes:true,attributeFilter:['data-p72-chat','data-p72-album-id','data-p72-album-index','data-p72-album-total','data-sender-id','src']});
   schedule();
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',start,{once:true});else start();
 window.addEventListener('popstate',schedule);
})();
