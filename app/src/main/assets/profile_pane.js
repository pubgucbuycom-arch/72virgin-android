(function(){
 'use strict';
 if(window.top!==window||location.protocol!=='https:'||
    !/^(?:www\.)?72virgin\.com$/.test(location.hostname)||window.__p72ProfilePane)return;
 const main=/^\/(?:index\.php|feed|notifications|status|calls)?\/?$/;
 if(!main.test(location.pathname))return;
 let panel,frame,own='',rootAccessible=false,loadTimer,closeTimer,opened=false,leaving=false,trigger=null,darkBefore=null,afterTab=null;
 const marker='p72ProfilePane';
 const tabPath={'/':'chats','/feed':'feed','/notifications':'notifications','/status':'status','/calls':'calls'};
 const navSelector='.nav-item[data-tab="profile"],.side-nav-item[data-tab="profile"],.settings-menu-item';
 function route(el){
   const href=el.getAttribute('href')||'';
   const code=el.getAttribute('onclick')||'';
   return /^\/profile\/[A-Za-z0-9_-]{1,100}\/?$/.test(href)?href.replace(/\/$/,''):
          ((code.match(/^\s*navigateTo\(['"](\/profile\/[A-Za-z0-9_-]{1,100})['"]\)\s*;?\s*$/)||[])[1]||'');
 }
 function ownerRoute(){
   const el=document.querySelector('.nav-item[data-tab="profile"],.side-nav-item[data-tab="profile"]');
   return el?route(el):'';
 }
 function attach(frameDocument){
   if(!frameDocument||!frameDocument.querySelector('.profile-container #coverPhotoInput,.profile-container .profile-header'))return false;
   if(window.__p72ProfileCoverMount)window.__p72ProfileCoverMount(frameDocument);
   if(frameDocument.__p72PaneBound)return true;
   frameDocument.__p72PaneBound=true;
   const child=frameDocument.defaultView;
   // Posts/media are filters of the same pane; don't create iframe Back entries.
   try{
     if(typeof child.switchProfileTab==='function')child.switchProfileTab=tab=>{
       if(!/^[a-z][a-z0-9_-]{0,24}$/i.test(tab))return;
       const u=new URL(child.location.href);u.searchParams.set('p_tab',tab);child.location.replace(u);
     };
   }catch(_){}
   frameDocument.addEventListener('click',e=>{
     if(!e.isTrusted||!e.target.closest)return;
     if(e.target.closest('.profile-container .profile-header .back-btn')){
       e.preventDefault();e.stopImmediatePropagation();dismiss();return;
     }
     const logout=e.target.closest('button.logout-btn[onclick]');
     if(logout&&/window\.location\s*=\s*['"]\/\?logout['"]/.test(logout.getAttribute('onclick')||'')){
       e.preventDefault();e.stopImmediatePropagation();
       if(window.confirm('Logout?'))window.location.assign('/?logout');
       return;
     }
     const link=e.target.closest('a[href]');
     if(link){
       const target=link.target.toLowerCase();
       try{
         const u=new URL(link.href,frameDocument.URL);
         if((u.protocol==='https:'||u.protocol==='http:')&&u.origin!==location.origin&&target!=='_blank'){
           e.preventDefault();e.stopImmediatePropagation();
           window.location.assign(u.href);return;
         }
       }catch(_){}
     }
     const n=e.target.closest('.nav-item,.side-nav-item');
     if(!n)return;
     const href=n.getAttribute('href')||
        ((n.getAttribute('onclick')||'').match(/^\s*navigateTo\(['"](\/[a-z]*)['"]\)\s*;?\s*$/)||[])[1];
     const inline=n.getAttribute('onclick')||'';
     const named=(inline.match(/^\s*switchTabProfile\(['"](chats|feed|notifications|status|calls)['"]\)\s*;?\s*$/)||[])[1];
     const next=tabPath[href]||named;
     const ownTab=route(n)===own;
     if(!next&&!ownTab)return;
     e.preventDefault();e.stopImmediatePropagation();
     if(ownTab)return;
     afterTab=next;
     if(!dismiss())afterTab=null;
   },true);
   return true;
 }
 function setStatus(state){
   if(!panel)return;
   panel.dataset.p72State=state;
   panel.querySelector('.p72-me-wait').setAttribute('aria-hidden',String(state==='ready'));
   frame.style.visibility=state==='ready'?'visible':'hidden';
 }
 function consider(){
   if(!frame)return false;
   try{
     const current=frame.contentWindow.location;
     if(current.origin===location.origin&&current.pathname.replace(/\/$/,'')===own&&attach(frame.contentDocument)){
       rootAccessible=true;clearTimeout(loadTimer);setStatus('ready');return true;
     }
     if(rootAccessible&&current.origin===location.origin){setStatus('ready');return true;}
   }catch(_){}
   return false;
 }
 function prepare(path){
   if(panel)return own===path;
   if(!document.body)return false;
   own=path;
   const style=document.createElement('style');
   style.textContent='#p72MePane{position:fixed!important;inset:0;top:0;right:0;bottom:0;left:0;width:100%;height:100%;height:100dvh;max-width:none;max-height:none;margin:0;border:0;padding:0;background:var(--bg-container,#fff);color:var(--text-primary,#161827);z-index:2147483600;overflow:hidden;overscroll-behavior:contain}#p72MePane:not([open]){display:none!important}#p72MePane::backdrop{background:transparent}#p72MePane iframe{position:absolute;inset:0;top:0;left:0;width:100%;height:100%;border:0}#p72MePane[data-p72-state=ready] .p72-me-wait{display:none}#p72MePane .p72-me-wait{padding:16px;font:inherit}#p72MePane .p72-me-wait button{font:inherit;border:0;background:none;color:inherit;min-height:44px;cursor:pointer}#p72MePane .p72-me-error{display:none}#p72MePane[data-p72-state=error] .p72-me-error{display:block}#p72MePane[data-p72-state=error] .p72-me-status{display:none}#p72MePane .p72-me-status{position:absolute;inset:0;display:grid;place-items:center;padding:64px 20px;box-sizing:border-box;pointer-events:none;visibility:hidden}#p72MePane[open][data-p72-state=loading] .p72-me-status{animation:p72-me-show 1ms step-end 280ms both}#p72MePane .p72-me-loading-content{display:flex;flex-direction:column;align-items:center;gap:12px;text-align:center;color:var(--text-secondary,#65727a);font:600 .9rem/1.35 system-ui,sans-serif;letter-spacing:.01em}#p72MePane .p72-me-loading-dots{height:14px;display:flex;align-items:center;gap:6px;color:var(--focus-border,#189789)}#p72MePane .p72-me-loading-dots i{width:6px;height:6px;border-radius:50%;background:currentColor;opacity:.65;animation:p72-me-pulse 920ms ease-in-out calc(280ms + var(--p72-dot-delay,0ms)) infinite}#p72MePane .p72-me-loading-dots i:nth-child(2){--p72-dot-delay:115ms}#p72MePane .p72-me-loading-dots i:nth-child(3){--p72-dot-delay:230ms}@keyframes p72-me-show{from{visibility:hidden}to{visibility:visible}}@keyframes p72-me-pulse{0%,65%,100%{opacity:.45;transform:translateY(0)}30%{opacity:1;transform:translateY(-4px)}}@media(prefers-reduced-motion:reduce){#p72MePane .p72-me-loading-dots i{animation:none}}';
   (document.head||document.documentElement).appendChild(style);
   panel=document.createElement('dialog');panel.id='p72MePane';panel.setAttribute('aria-label','My profile');
   const wait=document.createElement('div');wait.className='p72-me-wait';
   wait.innerHTML='<button type="button" aria-label="Back to previous screen">←</button> <strong>Profile</strong><div class="p72-me-status" role="status"><div class="p72-me-loading-content"><span class="p72-me-loading-dots" aria-hidden="true"><i></i><i></i><i></i></span><span>Loading profile…</span></div></div><p class="p72-me-error">Could not load profile here. <button type="button">Retry</button> <button type="button">Open separate page</button></p>';
   wait.querySelector('button').addEventListener('click',dismiss);
   wait.querySelector('.p72-me-error button').addEventListener('click',()=>{
      setStatus('loading');
      frame.contentWindow.location.replace(own);
      arm();
   });
   wait.querySelector('.p72-me-error button:last-child').addEventListener('click',()=>location.replace(own));
   panel.appendChild(wait);
   frame=document.createElement('iframe');
   frame.title='My profile';frame.referrerPolicy='same-origin';frame.dataset.p72OwnProfile='1';frame.src=own;
   frame.style.visibility='hidden';
   frame.addEventListener('load',()=>{consider();});
   panel.addEventListener('cancel',e=>{e.preventDefault();dismiss();});
   panel.appendChild(frame);document.body.appendChild(panel);
   setStatus('loading');
   return true;
 }
 function arm(){clearTimeout(loadTimer);loadTimer=setTimeout(()=>{if(!consider()&&opened)setStatus('error');},12000);}
 function show(){
   if(opened)return;
   opened=true;
   try{darkBefore=localStorage.getItem('darkMode');}catch(_){}
   try{panel.showModal();}catch(_){panel.setAttribute('open','');}
   if(!consider())arm();
 }
 function hide(){
   if(!opened)return;
   opened=false;leaving=false;clearTimeout(closeTimer);
   if(panel.open&&typeof panel.close==='function')panel.close();else panel.removeAttribute('open');
   try{if(darkBefore!==localStorage.getItem('darkMode')&&typeof window.loadDarkModePreference==='function')window.loadDarkModePreference();}catch(_){}
   if(trigger&&trigger.isConnected)try{trigger.focus({preventScroll:true});}catch(_){}
   const next=afterTab;afterTab=null;
   if(next&&typeof window.switchTab==='function')setTimeout(()=>window.switchTab(next),0);
 }
 function dismiss(){
   if(!opened)return false;
   if(leaving)return true;
   if(!history.state||history.state[marker]!==own){hide();return true;}
   leaving=true;
   history.back();
   closeTimer=setTimeout(()=>{if(leaving){leaving=false;if(!history.state||history.state[marker]!==own)hide();}},500);
   return true;
 }
 window.__p72ProfilePane={dismiss,active:()=>opened};
 window.addEventListener('popstate',e=>{
   const entry=e.state&&e.state[marker];
   if(entry&&entry===own){e.stopImmediatePropagation();show();return;}
   if(opened){e.stopImmediatePropagation();hide();}
 },true);
 document.addEventListener('click',e=>{
   if(!e.isTrusted||e.defaultPrevented||!e.target.closest)return;
   const n=e.target.closest(navSelector);
   if(!n||!main.test(location.pathname))return;
   const path=ownerRoute();
   if(!path||route(n)!==path||!prepare(path))return;
   e.preventDefault();e.stopImmediatePropagation();
   trigger=n;
   history.pushState({[marker]:own},'',own);
   show();
 },true);
 function preload(){
   if(!main.test(location.pathname)||navigator.onLine===false)return;
   const path=ownerRoute();if(path)prepare(path);
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',()=>setTimeout(preload,650),{once:true});
 else setTimeout(preload,650);
})();
