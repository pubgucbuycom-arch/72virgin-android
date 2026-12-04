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
 const local=new Map(), posters=new WeakMap();
 const digits=x=>/^[1-9][0-9]{0,19}$/.test(String(x));
 const owner=()=>typeof currentUserId==='undefined'?'':String(currentUserId||'');
 const thread=()=>new URLSearchParams(location.search).get('chat')||'';
 const chatId=x=>/^[A-Za-z0-9_-]{1,100}$/.test(x)&&x!=='0';
 const storageKey=(u,c,id)=>'p72-video-ratio-v1:'+u+':'+c+':'+id;
 const journalKey=u=>'p72-video-ratio-items-v1:'+u;
 function save(u,c,id,w,h){
   if(u!==owner()||!chatId(u)||!chatId(c)||!digits(id))return;
   try{
     const key=storageKey(u,c,id),jkey=journalKey(u);
     const order=(JSON.parse(sessionStorage.getItem(jkey)||'[]')).filter(x=>typeof x==='string'&&x.startsWith('p72-video-ratio-v1:'+u+':')&&x!==key);
     order.push(key);
     while(order.length>100)sessionStorage.removeItem(order.shift());
     sessionStorage.setItem(key,w+' '+h);
     sessionStorage.setItem(jkey,JSON.stringify(order));
   }catch(_){}
 }
 function rowRatio(v){
   if(!v||!v.matches(selector))return null;
   const u=owner(),c=thread(),r=v.closest('.message.sent[data-msg-id]');
   if(!chatId(u)||!chatId(c)||!r||r.dataset.senderId!==u||r.dataset.receiverId!==c||!digits(r.dataset.msgId))return null;
   try{
     const pair=(sessionStorage.getItem(storageKey(u,c,r.dataset.msgId))||'').split(' ').map(Number);
     return usable(pair[0],pair[1])?{w:pair[0],h:pair[1]}:null;
   }catch(_){return null;}
 }
 function shellSize(v,w,h){
   const wrapper=v.parentElement;
   if(!wrapper||!usable(w,h))return;
   wrapper.style.width=Math.min(w,320,400*w/h)+'px';
   wrapper.style.aspectRatio=w+' / '+h;
   if(wrapper.dataset.p72Ready!=='1')wrapper.dataset.p72Ready='1';
 }
 function readPoster(v){
   const src=v.getAttribute('poster');
   if(!src||posters.get(v)===src||v.videoWidth)return;
   try{
     const u=new URL(src,location.href);
     if(u.origin!==location.origin&&!/^data:image\/(jpeg|png|webp);base64,/i.test(src))return;
     if(src.startsWith('data:')&&src.length>1100000)return;
   }catch(_){return;}
   posters.set(v,src);
   const probe=new Image();
   const measured=()=>{
     if(!v.isConnected||!v.matches(selector)||v.getAttribute('poster')!==src||!probe.naturalWidth)return;
     // The stock watcher only marks a poster found at initialization. A decoded
     // late thumbnail is already visible content, including during first Play.
     if(v.dataset.p72Visual!=='1')v.dataset.p72Visual='1';
     if(v.videoWidth)return;
     const original=rowRatio(v)||local.get(mediaKey(v));
     if(original)shellSize(v,original.w,original.h);
     else shellSize(v,probe.naturalWidth,probe.naturalHeight);
   };
   probe.onload=measured;probe.src=src;
   if(probe.complete&&probe.naturalWidth)measured();
 }
 let hook=null;
 function remember(map,key,w,h){
   map.delete(key);map.set(key,{w,h});
   if(map.size>limit)map.delete(map.keys().next().value);
 }
 function wrap(){
   const stock=window.p72SizeChatVideo;
   if(typeof stock!=='function'||stock===hook)return;
   hook=function(v,w,h){
     const original=v&&(rowRatio(v)||local.get(mediaKey(v)));
     if(original&&!v.videoWidth)return stock.call(this,v,original.w,original.h);
     return stock.apply(this,arguments);
   };
   window.p72SizeChatVideo=hook;
 }
 window.__p72PrimeVideoRatio=(src,w,h,u,c,id)=>{
   if(!usable(w,h)||typeof src!=='string'||!/^\/uploads\/[A-Za-z0-9_./-]+$/.test(src)||src.includes('..'))return;
   const key='VIDEO:'+src;
   save(u,c,id,w,h);
   remember(local,key,w,h);remember(sizes,key,w,h);wrap();
   document.getElementById('messagesContainer')?.querySelectorAll('.video-wrapper>video').forEach(v=>{
     if(mediaKey(v)===key&&!v.videoWidth&&typeof hook==='function')hook(v,w,h);
   });
 };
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
   if(!key&&image){clearPhoto(n);return;}
   const w=image?n.naturalWidth:n.videoWidth,h=image?n.naturalHeight:n.videoHeight;
   if(usable(w,h)){
     const before=sizes.get(key);
     if(!before||before.w!==w||before.h!==h)remember(sizes,key,w,h);
     // Once decoded, hand sizing back to the original stylesheet; the source is ready.
     if(image)clearPhoto(n);
     stamped.delete(n);
     return;
   }
   if(!image){
     readPoster(n);
     const own=rowRatio(n)||local.get(key);
     if(own){wrap();shellSize(n,own.w,own.h);return;}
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
   watch.observe(box,{childList:true,subtree:true,attributes:true,attributeFilter:['src','srcset','poster']});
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
;
(function(){
 'use strict';
 if(window!==window.top||window.__p72IdleChatVideo||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||location.pathname!=='/')return;
 window.__p72IdleChatVideo=true;
 const selector='#messagesContainer .message:not(.p72-local-pending):not(.uploading)>.video-wrapper>video[controls]:not([autoplay]):not([data-p72-materialized])';
 const states=new WeakMap();
 function file(v){
   const src=v.getAttribute('src')||v.querySelector('source[src]')?.getAttribute('src');
   if(!src)return '';
   try{
     const u=new URL(src,location.href);
     return u.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(u.pathname)&&!u.pathname.includes('..')?u.href:'';
   }catch(_){return '';}
 }
 // Some stock paths request "auto" during the opening render. Restrict only
 // same-origin confirmed chat video, not other videos or any active player.
 const media=window.HTMLMediaElement&&HTMLMediaElement.prototype;
 const proto=window.HTMLVideoElement&&HTMLVideoElement.prototype;
 const descriptor=media&&Object.getOwnPropertyDescriptor(media,'preload');
 if(proto&&descriptor?.get&&descriptor?.set&&!Object.prototype.hasOwnProperty.call(proto,'preload'))try{
   Object.defineProperty(proto,'preload',{configurable:true,enumerable:descriptor.enumerable,get:descriptor.get,
     set(value){
       const s=states.get(this),key=(s||this.matches(selector))&&file(this);
       return descriptor.set.call(this,key&&this.paused&&!this.currentTime&&
           !(s&&s.key===key&&s.interacted)?'none':value);
     }});
 }catch(_){}
 function clear(v,state){
   if(v.parentElement?.hasAttribute('data-p72-idle-first-play'))v.parentElement.removeAttribute('data-p72-idle-first-play');
   if(state)state.interacted=true;
 }
 function reserve(v){
   if(!v||v.tagName!=='VIDEO'||!v.matches(selector))return;
   const key=file(v);if(!key)return;
   let state=states.get(v);
   if(!state||state.key!==key){
     state={key,interacted:!v.paused||v.currentTime>0};states.set(v,state);
   }
   if(state.interacted||!v.paused){clear(v,state);return;}
   if(v.error)return;
   // Keep the browser's actual native Play, seek, fullscreen and overflow controls.
   // Reopen must not start a metadata download just because a video tile rendered.
   if(v.preload!=='none')v.preload='none';
   if(v.readyState===0&&!state.reset){
      state.reset=true;
      // Chromium can mount its loading panel briefly even for preload=none.
      // Let native source selection settle before exposing its original controls.
      // Never call load() here: it would start another idle metadata request.
      const direct=v.getAttribute('src');
      v.controls=false;
      try{
        if(v.networkState===2){
          v.setAttribute('src','');
          if(direct===null)v.removeAttribute('src');else v.setAttribute('src',direct);
        }
      }finally{
        let done=false;
        const restore=()=>{
          if(done)return;done=true;
          v.controls=true;
        };
        requestAnimationFrame(()=>requestAnimationFrame(restore));
        setTimeout(restore,70);
      }
   }
   if(!v.parentElement.hasAttribute('data-p72-idle-first-play'))
      v.parentElement.setAttribute('data-p72-idle-first-play','');
   if(!v.getAttribute('poster')&&!v.parentElement.hasAttribute('data-p72-ready'))
      v.parentElement.setAttribute('data-p72-play-shell','');
 }
 function lookup(n){
   if(n?.nodeType!==1)return;
   if(n.matches(selector))reserve(n);
   n.querySelectorAll(selector).forEach(reserve);
 }
 function style(){
   if(!document.documentElement||document.getElementById('p72-idle-video-style'))return;
   const tag=document.createElement('style');tag.id='p72-idle-video-style';
   const idle='#messagesContainer .message>.video-wrapper[data-p72-idle-first-play]';
   // Until there is a real poster size, keep an accessible native Play button
   // instead of the site's display:none for an unloaded player.
   const shell='#messagesContainer .message>.video-wrapper[data-p72-play-shell]';
   tag.textContent=shell+':not([data-p72-ready]){display:flex!important;width:min(100%,320px);aspect-ratio:16/9;min-height:0!important}'+
    shell+':not([data-p72-ready])>video{width:100%!important;height:100%!important;min-height:0!important;max-height:none!important;object-fit:contain}'+
    idle+'>video,'+
    '#messagesContainer .message>.video-wrapper>video[data-p72-starting-play]{visibility:visible!important;opacity:1!important}';
   (document.head||document.documentElement).append(tag);
 }
 let current=null, observer=null;
 function mount(){
   style();
   const box=document.getElementById('messagesContainer');
   if(!box||current===box)return;
   if(observer)observer.disconnect();
   current=box;
   observer=new MutationObserver(records=>{
      for(const r of records){
        if(r.type==='attributes'){
          if(r.target.tagName==='VIDEO')reserve(r.target);
          else if(r.target.tagName==='SOURCE')reserve(r.target.parentElement);
        }else for(const n of r.addedNodes)lookup(n);
      }
   });
   observer.observe(box,{childList:true,subtree:true,attributes:true,attributeFilter:['preload','src']});
   lookup(box);
 }
 document.addEventListener('play',e=>{
   const v=e.target,s=v&&states.get(v);
   if(!s||s.key!==file(v))return;
   if(!s.interacted&&v.readyState<2){
     v.setAttribute('data-p72-starting-play','');
     const clearStart=()=>{
       v.removeAttribute('data-p72-starting-play');
       for(const type of ['loadeddata','playing','pause','error','emptied'])v.removeEventListener(type,clearStart);
     };
     for(const type of ['loadeddata','playing','pause','error','emptied'])v.addEventListener(type,clearStart,{once:true});
   }
   clear(v,s);
 },true);
 if(document.readyState==='loading'){
   const root=new MutationObserver(()=>{mount();if(current)root.disconnect();});
   root.observe(document,{childList:true,subtree:true});
   document.addEventListener('DOMContentLoaded',()=>{root.disconnect();mount();},{once:true});
 }else mount();
 window.addEventListener('pageshow',mount);
})();
