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

;
(function(){
 'use strict';
 if(window.__p72SinglePostSort||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 const route=location.pathname.match(/^\/feed\/([A-Za-z0-9_-]{1,100})\/?$/);
 if(!route)return;
 window.__p72SinglePostSort=true;
 const root='.single-post-wrapper[data-post-id] #singleCommentsContainer';
 const buttons=' > .comment-sort-options > button.sort-btn:is([data-sort="recent"],[data-sort="relevant"])';
 const selector=root+buttons;
 function patch(block){
   if(block.parentElement?.closest('.single-post-wrapper')?.dataset.postId!==route[1])return;
   const recent=block.querySelector(':scope > button.sort-btn[data-sort="recent"]');
   const relevant=block.querySelector(':scope > button.sort-btn[data-sort="relevant"]');
   if(!recent||!relevant)return;
   // PHP's first HTML has inline !important gray on BOTH pills; the stock
   // AJAX renderer emits the same controls without the inline override.
   if(![recent,relevant].some(b=>b.style.getPropertyPriority('background')==='important'))return;
   for(const b of [recent,relevant]){
     b.style.removeProperty('background');
     b.style.removeProperty('color');
   }
   // PHP already sorts this post's comments from this exact preference.
   // Match the first server-rendered buttons to that same preference.
   let value='recent';
   try{
     const key='comment_sort_'+route[1]+'=';
     const match=document.cookie.split(';').map(x=>x.trim()).find(x=>x.startsWith(key));
     if(match&&decodeURIComponent(match.slice(key.length))==='relevant')value='relevant';
   }catch(_){}
   recent.classList.toggle('active',value==='recent');
   relevant.classList.toggle('active',value==='relevant');
   return true;
 }
 function style(){
   if(!document.documentElement)return false;
   if(document.getElementById('p72SinglePostSortInstant'))return true;
   const s=document.createElement('style');s.id='p72SinglePostSortInstant';
   s.textContent=selector+'{transition-property:box-shadow!important}';
   (document.head||document.documentElement).append(s);
   return true;
 }
 function scan(){
   style();
   const block=document.querySelector(root+' > .comment-sort-options');
   return !!block&&patch(block)===true;
 }
 if(!scan()&&document.readyState==='loading'){
   const observer=new MutationObserver(()=>{if(scan())observer.disconnect();});
   observer.observe(document,{childList:true,subtree:true});
   document.addEventListener('DOMContentLoaded',()=>{scan();observer.disconnect();},{once:true});
 }
})();
