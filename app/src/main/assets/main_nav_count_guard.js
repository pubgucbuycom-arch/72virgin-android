(function(){
 'use strict';
 // Feed opens /feed/<post> in an original-site frame. Apply the same zero
 // guard there before the frame is shown, without changing other frame behavior.
 const singlePost=/^\/feed\/[^/?#]+\/?$/.test(location.pathname);
 if((window.top!==window&&!singlePost)||window.__p72MainNavCountGuard||
    !/^https:\/\/(?:offline\.72virgin\.invalid|(?:www\.)?72virgin\.com)$/.test(location.origin)||
    /^\/chat\/?$/.test(location.pathname))return;
 window.__p72MainNavCountGuard=true;
 const badges=[
  'statusBadgeSide','statusBadgeBottom','statusBadgeFeedBottom','statusBadgeSideNavSP','statusBadgeBottomNavSP',
  'statusBadgeSideNavProfile','statusBadgeBottomNavProfile',
  'notifBadgeSide','notifBadgeBottom','notifBadgeFeedBottom','notifBadgeSideNav','notifBadgeBottomNav',
  'notifBadgeSideNavProfile','notifBadgeBottomNavProfile','notifBadgeSideNavSP','notifBadgeBottomNavSP'
 ];
 const selector=badges.map(id=>'#'+id).join(',');
 const visible='data-p72-real-nav-count';
 function paint(el){
   const positive=/^[1-9][0-9]*\+?$/.test(el.textContent.trim());
   if(positive){if(!el.hasAttribute(visible))el.setAttribute(visible,'');}
   else if(el.hasAttribute(visible))el.removeAttribute(visible);
 }
 function inner(node){
   if(node.nodeType!==1)return;
   if(badges.includes(node.id))paint(node);
   if(node.firstElementChild)node.querySelectorAll(selector).forEach(paint);
 }
 function attach(){
   if(!document.documentElement)return false;
   const css=document.createElement('style');
   css.textContent=badges.map(id=>'#'+id+':not(['+visible+'])').join(',')+'{display:none!important}';
   (document.head||document.documentElement).appendChild(css);
   document.querySelectorAll(selector).forEach(paint);
   const observer=new MutationObserver(records=>{
     for(const record of records){
       const el=record.target.nodeType===1?record.target:record.target.parentElement;
       if(el&&badges.includes(el.id))paint(el);
       if(record.type==='childList')for(const added of record.addedNodes)inner(added);
     }
   });
   observer.observe(document.documentElement,{childList:true,subtree:true,characterData:true});
   return true;
 }
 if(!attach()){
   const parser=new MutationObserver(()=>{if(attach())parser.disconnect();});
   parser.observe(document,{childList:true});
 }
})();
