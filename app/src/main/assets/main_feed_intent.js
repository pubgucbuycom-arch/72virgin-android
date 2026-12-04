(function(){
 'use strict';
 if(window.top!==window||window.__p72MainFeedIntent||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 window.__p72MainFeedIntent=true;
 const nonce=Array.from(crypto.getRandomValues(new Uint8Array(12)),v=>v.toString(16).padStart(2,'0')).join('');
 const mark='data-p72-feed-comment-intent';
 const valid=id=>typeof id==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(id)&&id!=='0';
 const feedRoute=()=>location.pathname==='/'||location.pathname==='/feed'||location.pathname==='/feed/';
 const cardOf=t=>t&&typeof t.closest==='function'?t.closest('#feedPostsContainer .feed-post[data-post-id]'):null;
 const controls='button,.post-actions,.post-actions-bar,.post-comments,.more-dropdown,.comment-input,.comment-actions,.comment-more-btn,.comment-dropdown,.dropdown-item,.follow-btn,.action-btn,.show-comments-btn,input,textarea,select,a,[role="button"],.post-media,img,video,.play-overlay';
 let down=null,last=null,permit=null,installed=false;
 function installStyle(){
   const root=document.documentElement;
   if(!root)return false;
   const s=document.createElement('style');s.id='p72FeedCommentIntentCss';
   s.textContent='#feedPostsContainer .feed-post[data-post-id] .post-comments:not(['+mark+'="'+nonce+'"]){display:none!important}';
   (document.head||root).append(s);
   return true;
 }
 if(!installStyle()&&window.MutationObserver){
   const observer=new MutationObserver(()=>{if(installStyle())observer.disconnect();});
   observer.observe(document,{childList:true});
 }
 function reset(){down=null;last=null;permit=null;}
 function move(e){
   if(!down||e.pointerId!==down.pointerId)return;
   if(Math.hypot(e.clientX-down.x,e.clientY-down.y)>9)down.invalid=true;
 }
 document.addEventListener('pointerdown',e=>{
   reset();
   const card=cardOf(e.target);
   if(!e.isTrusted||!card||!feedRoute()||!e.isPrimary||e.button!==0)return;
   down={card,pointerId:e.pointerId,x:e.clientX,y:e.clientY,when:performance.now(),invalid:false};
 },{capture:true,passive:true});
 document.addEventListener('pointermove',move,{capture:true,passive:true});
 document.addEventListener('pointerup',e=>{
   if(!down||e.pointerId!==down.pointerId)return;
   move(e);
   last={...down,invalid:down.invalid||!e.isTrusted||cardOf(e.target)!==down.card||performance.now()-down.when>900,ended:performance.now()};
   down=null;
 },{capture:true,passive:true});
 document.addEventListener('pointercancel',e=>{
   if(down&&e.pointerId===down.pointerId){
     last={...down,invalid:true,ended:performance.now()};down=null;
   }
 },{capture:true,passive:true});
 document.addEventListener('scroll',e=>{
   const t=e.target;
   if(t!==document&&t!==window&&t!==document.documentElement&&t!==document.body&&t?.id!=='feedBody')return;
   if(down)down.invalid=true;
   if(last&&performance.now()-last.ended<360)last.invalid=true;
 },{capture:true,passive:true});
 document.addEventListener('visibilitychange',reset);
 window.addEventListener('pageshow',reset);
 window.addEventListener('popstate',reset);
 function deliberate(e,card){
   if(!e.isTrusted)return false;
   if(e.detail===0&&!e.pointerType)return true;
   return !!last&&last.card===card&&!last.invalid&&performance.now()-last.ended<360;
 }
 function reject(e){e.preventDefault();e.stopImmediatePropagation();}
 function installOpenGate(){
   if(installed||typeof window.openSinglePostAjax!=='function')return;
   const open=window.openSinglePostAjax;
   window.openSinglePostAjax=function(id){
     if(feedRoute()){
       if(!permit||permit.id!==String(id)||!permit.card.isConnected||permit.used)return;
       permit.used=true;
     }
     return open.apply(this,arguments);
   };
   installed=true;
 }
 document.addEventListener('click',e=>{
   if(!feedRoute())return;
   const target=e.target,card=cardOf(target);
   if(!card)return;
   const id=card.dataset.postId;
   if(!valid(id))return;
   const button=target.closest('.post-actions-bar button');
   const handlers=(button&&button.getAttribute('onclick')||'').match(/\btoggleComments\(\s*['"]([A-Za-z0-9_-]{1,100})['"]\s*\)/);
   const isComment=handlers&&handlers[1]===id;
   if(isComment){
     if(!deliberate(e,card))return reject(e);
     const comments=Array.from(card.querySelectorAll('.post-comments')).find(n=>n.id==='comments-'+id);
     if(!comments)return;
     // Background updates may leave a hidden stock open flag. Reset only this
     // card before calling the existing deliberate Comment button handler.
     const opened=comments.getAttribute(mark)===nonce&&comments.classList.contains('open');
     if(opened)comments.removeAttribute(mark);
     else {
       comments.classList.remove('open');comments.style.display='none';
       comments.setAttribute(mark,nonce);
     }
     setTimeout(()=>{
       if(!comments.classList.contains('open')||comments.style.display==='none')comments.removeAttribute(mark);
     },0);
     return;
   }
   if(target.closest('.show-comments-btn')){
     if(!deliberate(e,card))reject(e);
     return;
   }
   if(target.closest(controls))return;
   if(!deliberate(e,card))return reject(e);
   installOpenGate();
   const ticket={id,card,used:false};permit=ticket;
   setTimeout(()=>{if(permit===ticket)permit=null;},0);
 },true);
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',installOpenGate,{once:true});
 else installOpenGate();
 window.addEventListener('load',installOpenGate,{once:true});
})()
