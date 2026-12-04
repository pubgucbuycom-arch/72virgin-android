(function(){
 'use strict';
 if(window!==window.top||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^\/(?:index\.php|feed|notifications|status|calls)?\/?$/.test(location.pathname)||window.__p72InboxSteady)return;
 const born=Number(window.performance&&performance.timeOrigin)||Date.now();
 let last=new Map();
 let native=null;
 const normalize=t=>{const n=Number(t)||0;return n>=100000000000?n:n*1000;};
 const rows=list=>Array.from(list.querySelectorAll(':scope > .chat-item[data-id]'));
 const visibleRow=(list,items)=>{
   const top=list.getBoundingClientRect().top;
   for(const r of items){const b=r.getBoundingClientRect();if(b.bottom>top+0.5)return {id:r.dataset.id,offset:b.top-top};}
   return null;
 };
 function wrap(original){
   return function(contacts){
     const list=document.getElementById('chatList');
     if(!list||!Array.isArray(contacts)||!contacts.length)return original.apply(this,arguments);
     const actual=rows(list), order=actual.map(r=>String(r.dataset.id)), oldSet=new Set(order);
     const data=new Map(contacts.map(c=>[String(c.id),normalize(c.last_msg_time)]));
     const same=order.length===contacts.length&&data.size===contacts.length&&order.every(id=>data.has(id));
     const fresh=contacts.some(c=>{
       const id=String(c.id),value=data.get(id);
       return last.has(id)?value>last.get(id):value>=born;
     });
     const hold=same&&!fresh;
     const oldScroll=list.scrollTop;
     const anchor=oldScroll>1?visibleRow(list,actual):null;
     last=data;
     let input=contacts;
     if(hold){
       // The server's first rendered order wins over locale/presence tie changes.
       // Keep the site's normal in-place status/avatar/preview updates and handlers.
       const rank=new Map(order.map((id,i)=>[id,i]));
       input=Array.prototype.slice.call(contacts);
       Object.defineProperty(input,'slice',{value:function(){
         const batch=Array.prototype.slice.apply(this,arguments);
         Object.defineProperty(batch,'sort',{value:function(){
           return Array.prototype.sort.call(this,(a,b)=>rank.get(String(a.id))-rank.get(String(b.id)));
         }});
         return batch;
       }});
     }
     const result=original.call(this,input);
     if(oldScroll>1&&!hold){
       const row=anchor&&rows(list).find(r=>r.dataset.id===anchor.id&&oldSet.has(r.dataset.id));
       if(row){const shift=row.getBoundingClientRect().top-list.getBoundingClientRect().top-anchor.offset;list.scrollTop=list.scrollTop+shift;}
       else list.scrollTop=oldScroll;
     }
     return result;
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
   if(typeof fn!=='function'||native===fn)return;
   const source=Function.prototype.toString.call(fn);
   if(!/contacts\s*\.slice\(\)\s*\.sort\(/.test(source)||!source.includes('existingItems')||!source.includes('chatList'))return;
   native=wrap(fn);window.refreshChatList=native;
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
