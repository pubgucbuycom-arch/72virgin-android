(function(){
  'use strict';
  if(window.top!==window||window.__p72MainThreadFirstPaint||
     !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
  window.__p72MainThreadFirstPaint=true;
  const route=()=>location.pathname==='/'?(new URLSearchParams(location.search).get('chat')||''):'';
  const valid=id=>typeof id==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(id)&&id!=='0';
  const find=()=>document.querySelector('#chatWindow #chatContainer');
  const list=sc=>sc&&sc.querySelector('#messagesContainer');
  const targetClass='p72-main-initial-tail';
  let id='', opened=false, touched=false, observe=null, pinTimer=0, coverTimer=0;
  let epoch=0, first=route(), loadInstalled=false, renderInstalled=false;
  function release(){
    clearTimeout(coverTimer);
    if(document.documentElement)document.documentElement.classList.remove(targetClass);
  }
  function unpin(){
    clearTimeout(pinTimer);
    if(observe){observe.disconnect();observe=null;}
  }
  function bottom(sc){return sc.scrollHeight-sc.scrollTop-sc.clientHeight<=8;}
  function jump(sc,pos){
    if(Math.abs(sc.scrollTop-pos)<1)return;
    try{sc.scrollTo({top:pos,left:sc.scrollLeft,behavior:'instant'});}
    catch(_){sc.scrollTop=pos;}
  }
  function tail(sc,want){
    if(!sc||!list(sc)||!sc.clientHeight||route()!==want)return false;
    jump(sc,Math.max(0,sc.scrollHeight-sc.clientHeight));
    return true;
  }
  function pin(sc,want){
    unpin();
    if(touched||!window.ResizeObserver||!tail(sc,want))return;
    const seq=epoch;
    observe=new ResizeObserver(()=>{
      if(!touched&&epoch===seq&&sc.isConnected)tail(sc,want);
    });
    observe.observe(sc);observe.observe(list(sc));
    pinTimer=setTimeout(unpin,450);
  }
  function remember(sc){
    let item=null,dy=0;
    if(sc&&document.elementsFromPoint){
      const r=sc.getBoundingClientRect(), y=Math.max(0,r.top)+12;
      for(const f of [.5,.28,.72]){
        const x=Math.max(0,r.left)+r.width*f;
        item=document.elementsFromPoint(x,y).map(n=>n.closest&&n.closest('.message[data-msg-id]'))
          .find(n=>n&&sc.contains(n));
        if(item)break;
      }
      if(item)dy=item.getBoundingClientRect().top-r.top;
    }
    return {id:item&&item.getAttribute('data-msg-id'),dy,top:sc.scrollTop};
  }
  function restore(sc,mark){
    const node=valid(mark.id)&&sc.querySelector('.message[data-msg-id="'+mark.id+'"]');
    jump(sc,node?sc.scrollTop+node.getBoundingClientRect().top-sc.getBoundingClientRect().top-mark.dy:mark.top);
  }
  function reset(want){
    id=want;opened=false;touched=false;epoch++;unpin();
  }
  function wrap(){
    const load=window.loadChatAjax, render=window.renderChatMessages;
    if(!loadInstalled&&typeof load==='function'){
      const loadWrapped=function(chat){
        const want=String(chat||'');
        if(valid(want)&&want!==route()){
          reset(want);
        }
        return load.apply(this,arguments);
      };
      loadInstalled=true;window.loadChatAjax=loadWrapped;
    }
    if(!renderInstalled&&typeof render==='function'){
      const renderWrapped=function(messages,chat){
        const want=String(chat||'');
        if(!valid(want)||route()!==want)return render.apply(this,arguments);
        if(id!==want)reset(want);
        const before=find(),keep=opened&&before&&touched&&!bottom(before)?remember(before):null;
        const result=render.apply(this,arguments);
        const after=find();
        if(route()===want&&after&&list(after)){
          if(keep){unpin();restore(after,keep);}
          else if(!opened||!touched){tail(after,want);pin(after,want);}
          opened=true;release();
        }
        return result;
      };
      renderInstalled=true;window.renderChatMessages=renderWrapped;
    }
  }
  function noteUser(e){
    if(!e.isTrusted||(e.type==='keydown'&&!/^(ArrowUp|ArrowDown|Home|End|PageUp|PageDown| )$/.test(e.key)))return;
    const sc=find();
    if(!sc||!sc.contains(e.target)||!valid(route()))return;
    touched=true;unpin();release();
  }
  for(const ev of ['wheel','touchmove','keydown'])document.addEventListener(ev,noteUser,{capture:true,passive:true});
  window.addEventListener('popstate',()=>{
    const want=route();
    if(!valid(want)){reset('');release();}
    else if(want!==id)reset(want);
  },true);
  const parsing=document.readyState==='loading';
  function ready(){
    wrap();
    if(parsing&&valid(first)&&route()===first&&(!touched)&&(!opened)){
      if(id!==first)reset(first);
      const sc=find();
      if(tail(sc,first)){opened=true;pin(sc,first);}
    }
    release();
  }
  // Only a genuine new thread document may begin masked. Existing/warm WebViews
  // install the future AJAX hook without changing the user's current scroll.
  if(parsing&&valid(first)){
    const cover=()=>{
      const root=document.documentElement;
      if(!root)return false;
      const css=document.createElement('style');
      css.textContent='html.'+targetClass+' #chatWindow #messagesContainer{visibility:hidden!important}';
      root.append(css);root.classList.add(targetClass);
      coverTimer=setTimeout(ready,400);
      return true;
    };
    if(!cover()&&window.MutationObserver){
      const parser=new MutationObserver(()=>{if(cover())parser.disconnect();});
      parser.observe(document,{childList:true});
    }
  }
  if(parsing)document.addEventListener('DOMContentLoaded',ready,{once:true});
  else{first='';id=route();opened=!!find();wrap();}
  window.addEventListener('load',wrap,{once:true});
})()
;
(function(){
 'use strict';
 if(window!==window.top||window.__p72MainMediaGeometry||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||location.pathname!=='/')return;
 window.__p72MainMediaGeometry=true;
 const scope='#messagesContainer .message:not(.p72-local-pending):not(.uploading)';
 const selector=scope+'>img.image-attachment,'+scope+'>img[alt="Image"],'+scope+'>.video-wrapper>video';
 const sizes=new Map(), limit=160;
 const stamped=new WeakMap();
 function mediaKey(n){
   const src=n.currentSrc||n.getAttribute('src')||n.querySelector('source')?.getAttribute('src');
   if(!src)return '';
   try{
     const u=new URL(src,location.href);
     return u.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(u.pathname)&&!u.pathname.includes('..')?n.tagName+':'+u.pathname:'';
   }catch(_){return '';}
 }
 function usable(w,h){return Number.isInteger(w)&&Number.isInteger(h)&&w>0&&h>0&&w<=32768&&h<=32768;}
 function clearPhoto(n){
   if(!n.hasAttribute('data-p72-media-sized'))return;
   n.removeAttribute('data-p72-media-sized');
   n.style.removeProperty('--p72-photo-w');n.style.removeProperty('--p72-photo-ratio');
 }
 function fix(n){
   if(!n.isConnected||!n.matches(selector))return;
   const image=n.tagName==='IMG',key=mediaKey(n);
   if(!key){if(image)clearPhoto(n);return;}
   const w=image?n.naturalWidth:n.videoWidth,h=image?n.naturalHeight:n.videoHeight;
   if(usable(w,h)){
     const before=sizes.get(key);
     if(!before||before.w!==w||before.h!==h){
       sizes.delete(key);sizes.set(key,{w,h});
       if(sizes.size>limit)sizes.delete(sizes.keys().next().value);
     }
     // Once decoded, hand sizing back to the original stylesheet; the source is ready.
     if(image)clearPhoto(n);
     stamped.delete(n);
     return;
   }
   const cached=sizes.get(key);
   if(!cached){if(image)clearPhoto(n);return;}
   if(stamped.get(n)===key)return;
   const {w:width,h:height}=cached;
   if(image){
     n.style.setProperty('--p72-photo-w',Math.min(width,400*width/height)+'px');
     n.style.setProperty('--p72-photo-ratio',width+' / '+height);
     n.setAttribute('data-p72-media-sized','');
   }else{
     const wrapper=n.parentElement;
     if(!wrapper||wrapper.hasAttribute('data-p72-ready'))return;
     // Same formula as p72SizeChatVideo; no reflow when stock metadata repeats it.
     wrapper.style.width=Math.min(width,320,400*width/height)+'px';
     wrapper.style.aspectRatio=width+' / '+height;
     wrapper.setAttribute('data-p72-ready','1');
     wrapper.setAttribute('data-p72-video-reserved','');
   }
   stamped.set(n,key);
 }
 function scan(node){
   if(node?.nodeType!==1)return;
   if(node.matches(selector))fix(node);
   node.querySelectorAll(selector).forEach(fix);
 }
 function mount(){
   if(!document.documentElement||document.getElementById('p72StableMediaStyle'))return;
   const style=document.createElement('style');style.id='p72StableMediaStyle';
   style.textContent=scope+' img[data-p72-media-sized]{width:var(--p72-photo-w)!important;height:auto!important;aspect-ratio:var(--p72-photo-ratio);background:var(--bg-chat,#f0f2f5)}'+
   scope+' .video-wrapper[data-p72-video-reserved]:has(video:not([data-p72-visual])){background:var(--bg-chat,#f0f2f5)!important}';
   (document.head||document.documentElement).append(style);
 }
 let seen=null,watch=null;
 function attach(){
   mount();
   const box=document.getElementById('messagesContainer');
   if(!box||box===seen)return;
   seen=box;
   if(watch)watch.disconnect();
   watch=new MutationObserver(entries=>{
     for(const e of entries){
       if(e.type==='attributes'){const t=e.target;if(t.tagName==='SOURCE')fix(t.parentElement);else fix(t);}
       else for(const n of e.addedNodes)scan(n);
     }
   });
   watch.observe(box,{childList:true,subtree:true,attributes:true,attributeFilter:['src','srcset']});
   scan(box);
 }
 function mediaEvent(e){const t=e.target;if(t?.nodeType===1)fix(t);}
 document.addEventListener('load',mediaEvent,true);
 document.addEventListener('loadedmetadata',mediaEvent,true);
 document.addEventListener('error',e=>{const t=e.target;if(t?.tagName==='IMG')clearPhoto(t);},true);
 if(document.readyState==='loading'){
   const roots=new MutationObserver(()=>{attach();if(seen)roots.disconnect();});
   roots.observe(document,{childList:true,subtree:true});
   document.addEventListener('DOMContentLoaded',()=>{roots.disconnect();attach();},{once:true});
 }else attach();
 window.addEventListener('pageshow',attach);
})();
