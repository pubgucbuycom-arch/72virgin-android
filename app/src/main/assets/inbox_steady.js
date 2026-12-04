(function(){
 'use strict';
 if(window!==window.top||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^\/(?:index\.php|feed|notifications|status|calls)?\/?$/.test(location.pathname)||window.__p72InboxSteady)return;
 const born=Number(window.performance&&performance.timeOrigin)||Date.now();
 let native=null, spent=false;
 const normalize=t=>{const n=Number(t)||0;return n>=100000000000?n:n*1000;};
 function wrap(original){
   return function firstContactRefresh(contacts){
     // Only the startup pass is different. Restore the site's handler before
     // calling it, so every subsequent poll, message, and scroll stays native.
     spent=true;
     if(window.refreshChatList===native)window.refreshChatList=original;
     const list=document.getElementById('chatList');
     if(!list||!Array.isArray(contacts)||!contacts.length||Date.now()-born>12000)
       return original.apply(this,arguments);
     const order=Array.from(list.querySelectorAll(':scope > .chat-item[data-id]'),r=>String(r.dataset.id));
     const incoming=new Set(contacts.map(c=>String(c.id)));
     const same=order.length===contacts.length&&incoming.size===contacts.length&&order.every(id=>incoming.has(id));
     const activity=contacts.some(c=>normalize(c.last_msg_time)>=born);
     if(!same||activity)return original.apply(this,arguments);
     // Same friends, no new message: retain the server-rendered row positions
     // once, while applying the site's existing status/avatar/preview updates.
     const rank=new Map(order.map((id,i)=>[id,i]));
     const input=Array.prototype.slice.call(contacts);
     Object.defineProperty(input,'slice',{value:function(){
       const batch=Array.prototype.slice.apply(this,arguments);
       Object.defineProperty(batch,'sort',{value:function(){
         return Array.prototype.sort.call(this,(a,b)=>rank.get(String(a.id))-rank.get(String(b.id)));
       }});
       return batch;
     }});
     return original.call(this,input);
   };
 }
 function install(){
   if(!document.querySelector('#chatListPanel #chatList'))return;
   if(!document.getElementById('p72SteadyInboxMetrics')){
     const style=document.createElement('style');
     style.id='p72SteadyInboxMetrics';
     // Avoid font-swap height changes in the one control immediately above the list.
     style.textContent='#chatListPanel .chat-search .search-box #searchInput{line-height:1.25}';
     (document.head||document.documentElement).append(style);
   }
   const fn=window.refreshChatList;
   if(spent||typeof fn!=='function'||native===fn)return;
   const source=Function.prototype.toString.call(fn);
   if(!/contacts\s*\.slice\(\)\s*\.sort\(/.test(source)||!source.includes('existingItems')||!source.includes('chatList'))return;
   native=wrap(fn);window.refreshChatList=native;
   const pinned=native;
   setTimeout(()=>{if(window.refreshChatList===pinned){window.refreshChatList=fn;spent=true;}},Math.max(0,12000-(Date.now()-born)));
 }
 let settleAt=0,lastGeometry=null,steady=false,scheduled=false;
 install.firstFrameReady=function(){
   install();
   const list=document.querySelector('#chatListPanel #chatList');
   const pane=document.getElementById('chatWindow');
   if(!list||!list.getClientRects().length||pane&&pane.classList.contains('active')&&innerWidth<=768)return true;
   if(steady)return true;
   if(!settleAt)settleAt=performance.now();
   if(performance.now()-settleAt>260)return true;
   if(!scheduled){
     scheduled=true;
     const sample=()=>{
       const r=list.getBoundingClientRect();
       const first=list.querySelector(':scope > .chat-item');
       const next=[r.top,r.left,r.width,first?first.getBoundingClientRect().top:r.top];
       if(lastGeometry&&next.every((v,i)=>Math.abs(v-lastGeometry[i])<=0.5))steady=true;
       lastGeometry=next;
       if(!steady&&performance.now()-settleAt<260)requestAnimationFrame(sample);
       else scheduled=false;
     };
     requestAnimationFrame(sample);
   }
   return false;
 };
 window.__p72InboxSteady=install;
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',install,{once:true});
 else install();
})();
