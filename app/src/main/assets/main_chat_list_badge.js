(function(){
 'use strict';
 if(window!==window.top||window.__p72ChatListBadge||
    !/^https:\/\/(?:offline\.72virgin\.invalid|(?:www\.)?72virgin\.com)$/.test(location.origin)||
    (location.hostname!=='offline.72virgin.invalid'&&location.pathname!=='/'))return;
 window.__p72ChatListBadge=true;
 const lineSelector='.chat-item .chat-info .name';
 const blue='.verified-badge-small';
 let watched=null,rows=null;
 function stylesheet(){
   if(document.getElementById('p72ChatListBadgeStyle'))return;
   const s=document.createElement('style');s.id='p72ChatListBadgeStyle';
   s.textContent='#chatList .p72-name-verified-pair{display:inline-flex;align-items:center;min-width:0;max-width:100%;flex:0 1 auto}'+
     '#chatList .p72-name-verified-label{min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}'+
     '#chatList .p72-name-verified-pair>.verified-badge-small{flex:0 0 13px!important;width:13px!important;height:13px!important;margin:0 0 0 4px!important;border:0!important;box-shadow:none!important;color:white!important;-webkit-text-fill-color:white!important}'+
     '#chatList .p72-name-verified-pair>.verified-badge-small i{font-size:8px!important;color:white!important;-webkit-text-fill-color:white!important}'+
     '#chatList .p72-name-verified-pair+.time{flex:none;margin-inline-start:6px}';
   (document.head||document.documentElement).appendChild(s);
 }
 function pair(line){
   if(line.querySelector('.group-badge,.p72-name-verified-pair'))return;
   const badge=Array.prototype.find.call(line.children,n=>n.matches(blue));
   if(!badge)return;
   const nodes=[];
   for(let n=line.firstChild;n&&n!==badge;n=n.nextSibling){
     if(n.nodeType===1&&!n.matches('.chat-name-text,[data-chat-name]'))return;
     if(n.nodeType===1||n.nodeType===3)nodes.push(n);
   }
   if(!nodes.some(n=>n.textContent.trim()))return;
   const wrap=document.createElement('span'),label=document.createElement('span');
   wrap.className='p72-name-verified-pair';label.className='p72-name-verified-label';
   line.insertBefore(wrap,nodes[0]);wrap.appendChild(label);
   nodes.forEach(n=>label.appendChild(n));wrap.appendChild(badge);
 }
 function install(){
   const list=document.getElementById('chatList');if(!list||list===watched)return;
   if(rows)rows.disconnect();watched=list;stylesheet();
   list.querySelectorAll(lineSelector).forEach(pair);
   rows=new MutationObserver(records=>{
     const changes=new Set();
     for(const change of records){
       if(change.target.nodeType===1){const line=change.target.closest(lineSelector);if(line)changes.add(line);}
       for(const el of change.addedNodes)if(el.nodeType===1){
         if(el.matches(lineSelector))changes.add(el);
         el.querySelectorAll(lineSelector).forEach(line=>changes.add(line));
       }
     }
     changes.forEach(line=>{if(list.contains(line))pair(line);});
   });
   rows.observe(list,{childList:true,subtree:true});
 }
 if(document.readyState==='loading'){
   const live=new MutationObserver(()=>{install();if(watched)live.disconnect();});
   live.observe(document,{childList:true,subtree:true});
   document.addEventListener('DOMContentLoaded',()=>{live.disconnect();install();},{once:true});
 }else install();
 window.addEventListener('pageshow',install);
})();
