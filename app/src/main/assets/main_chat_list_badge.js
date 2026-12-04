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

;
(function(){
 'use strict';
 if(window!==window.top||window.__p72MainGroupName||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^\/(?:index\.php)?$/.test(location.pathname))return;
 const by=id=>document.getElementById(id);
 const valid=s=>typeof s==='string'&&s!=='0'&&/^[A-Za-z0-9_-]{1,100}$/.test(s);
 const route=()=>new URLSearchParams(location.search).get('chat')||'';
 const svgNS='http://www.w3.org/2000/svg';
 /* Original Font Awesome Free 6.0.0-beta3 Users glyph by Fonticons, Inc.,
    CC BY 4.0: https://creativecommons.org/licenses/by/4.0/. */
 const USERS='M319.9 320c57.41 0 103.1-46.56 103.1-104c0-57.44-46.54-104-103.1-104c-57.41 0-103.1 46.56-103.1 104C215.9 273.4 262.5 320 319.9 320zM369.9 352H270.1C191.6 352 128 411.7 128 485.3C128 500.1 140.7 512 156.4 512h327.2C499.3 512 512 500.1 512 485.3C512 411.7 448.4 352 369.9 352zM512 160c44.18 0 80-35.82 80-80S556.2 0 512 0c-44.18 0-80 35.82-80 80S467.8 160 512 160zM183.9 216c0-5.449 .9824-10.63 1.609-15.91C174.6 194.1 162.6 192 149.9 192H88.08C39.44 192 0 233.8 0 285.3C0 295.6 7.887 304 17.62 304h199.5C196.7 280.2 183.9 249.7 183.9 216zM128 160c44.18 0 80-35.82 80-80S172.2 0 128 0C83.82 0 48 35.82 48 80S83.82 160 128 160zM551.9 192h-61.84c-12.8 0-24.88 3.037-35.86 8.24C454.8 205.5 455.8 210.6 455.8 216c0 33.71-12.78 64.21-33.16 88h199.7C632.1 304 640 295.6 640 285.3C640 233.8 600.6 192 551.9 192z';
 const ACTIONS={'info-circle':'M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c17.67 0 32 14.33 32 32c0 17.67-14.33 32-32 32S224 177.7 224 160C224 142.3 238.3 128 256 128zM296 384h-80C202.8 384 192 373.3 192 360s10.75-24 24-24h16v-64H224c-13.25 0-24-10.75-24-24S210.8 224 224 224h32c13.25 0 24 10.75 24 24v88h16c13.25 0 24 10.75 24 24S309.3 384 296 384z','sign-out-alt':'M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z'};
 function style(){
   if(by('p72-main-group-glyph')||!document.documentElement)return;
   const tag=document.createElement('style');tag.id='p72-main-group-glyph';
   tag.textContent='#chatList .group-badge>i[data-p72-main-users]::before{content:none!important}'+
    '#chatList .group-badge>i[data-p72-main-users]{display:inline-block;font-size:inherit;width:1.25em;height:1em;line-height:1;vertical-align:-.125em}'+
    '#chatList .group-badge>i[data-p72-main-users]>svg{display:block;width:100%;height:100%;pointer-events:none}'+
    '#chatList .chat-info .name:has(>.group-badge)>.time{flex:0 0 max(80px,8.1em);white-space:nowrap;text-align:end;font-variant-numeric:tabular-nums}'+
    '#chatList .chat-info .name:has(>.group-badge)>.group-badge{flex:none;white-space:nowrap}'+
    '#chatList .group-badge>i.fa-users{display:inline-block;width:1.25em;height:1em;line-height:1}'+
    // The stock selected row inserts a 3px border, and tap scales the whole row.
    // Use the same accent without shifting the group's label or avatar.
    '#chatList>.chat-item.active:has(>.chat-info>.name>.group-badge){border-left-width:0;box-shadow:inset 3px 0 0 var(--focus-border,#20b2aa)}'+
    '#chatList>.chat-item:active:has(>.chat-info>.name>.group-badge){transform:translateZ(0)}'+
    '#chatWindowHeader i[data-p72-main-group-action]::before{content:none!important}'+
    '#chatWindowHeader i[data-p72-main-group-action]>svg{height:1em;width:1em;display:inline-block;vertical-align:-.125em;pointer-events:none}'+
    '#chatWindowHeader button[data-p72-group-action-placeholder]{pointer-events:none}';
   (document.head||document.documentElement).append(tag);
 }
 function svg(icon){
   if(icon.hasAttribute('data-p72-main-users')||icon.hasAttribute('data-p72-cold-icon')||icon.querySelector('svg'))return;
   const node=document.createElementNS(svgNS,'svg'),p=document.createElementNS(svgNS,'path');
   node.setAttribute('viewBox','0 0 640 512');node.setAttribute('aria-hidden','true');node.setAttribute('focusable','false');
   p.setAttribute('fill','currentColor');p.setAttribute('d',USERS);node.append(p);
   icon.setAttribute('data-p72-main-users','');icon.append(node);
 }
 const iconSelector='.chat-item .chat-info .name > .group-badge > i.fa-users';
 function paintBelow(n){
   if(n?.nodeType!==1)return;
   if(n.matches(iconSelector))svg(n);
   n.querySelectorAll(iconSelector).forEach(svg);
 }
 function iconsInHeader(){
   const bar=by('normalHeaderActions');
   if(!bar?.querySelector('button[title="Group Info"]')||!bar.querySelector('button.leave-btn[title="Leave Group"]'))return;
   for(const icon of bar.querySelectorAll('button[title="Group Info"]>i.fa-info-circle,button.leave-btn[title="Leave Group"]>i.fa-sign-out-alt')){
     if(icon.hasAttribute('data-p72-main-group-action')||icon.hasAttribute('data-p72-cold-icon')||icon.querySelector('svg'))continue;
     const key=icon.classList.contains('fa-info-circle')?'info-circle':'sign-out-alt';
     const node=document.createElementNS(svgNS,'svg'),p=document.createElementNS(svgNS,'path');
     node.setAttribute('viewBox','0 0 512 512');node.setAttribute('aria-hidden','true');node.setAttribute('focusable','false');
     p.setAttribute('fill','currentColor');p.setAttribute('d',ACTIONS[key]);node.append(p);
     icon.setAttribute('data-p72-main-group-action','');icon.append(node);
   }
 }
 function safeControls(chat){
   const bar=by('normalHeaderActions');
   if(!bar)return;
   const actual=bar.querySelector('button[title="Group Info"][onclick]');
   if(String(selectedChatId)===chat&&actual&&bar.querySelector('button.leave-btn[onclick]')){iconsInHeader();return;}
   if(bar.dataset.p72WaitingGroup===chat&&bar.querySelector('button[data-p72-group-action-placeholder]'))return;
   bar.dataset.p72WaitingGroup=chat;bar.textContent='';
   for(const [type,title,icon] of [['call-btn','Group Info','fa-info-circle'],['leave-btn','Leave Group','fa-sign-out-alt']]){
     const btn=document.createElement('button'),art=document.createElement('i');
     btn.className=type;btn.type='button';btn.title=title;btn.disabled=true;btn.tabIndex=-1;
     btn.setAttribute('data-p72-group-action-placeholder','');
     btn.setAttribute('aria-hidden','true');
     if(type==='call-btn')btn.style.background='#20b2aa';
     art.className='fas '+icon;btn.append(art);bar.append(btn);
   }
   iconsInHeader();
 }
 function readGroup(chat){
   if(!valid(chat))return null;
   const row=by('chatList')?.querySelector('.chat-item[data-id="'+chat+'"]');
   const line=row?.querySelector('.chat-info > .name');
   if(!line?.querySelector(':scope > .group-badge'))return null;
   const explicit=line.querySelector(':scope > .chat-name-text, :scope > [data-chat-name]');
   const label=(explicit?explicit.textContent:[...line.childNodes].filter(n=>n.nodeType===3).map(n=>n.textContent).join('')).trim();
   if(!label)return null;
   return {name:label,badge:line.querySelector(':scope > .verified-badge-small')};
 }
 function seed(group,chat){
   if(!group||!valid(chat)||typeof selectedChatId==='undefined')return;
   const title=by('chatHeaderName'),status=by('chatHeaderStatus');
   if(!title||!status)return;
   const old=title.querySelector('.chat-name-text');
   if(String(selectedChatId)!==chat||old?.textContent!==group.name){
     const name=document.createElement('span');name.className='chat-name-text';name.textContent=group.name;
     title.textContent="";title.appendChild(name);
     if(group.badge)title.append(group.badge.cloneNode(true));
   }
   safeControls(chat);
   if(status.textContent.trim()!=='Group chat'||status.className!=='status'){
     status.textContent='Group chat';status.className='status';
   }
 }
 function install(){
   const load=window.proceedWithChatLoad;
   if(typeof load==='function'&&!load.__p72GroupName){
     const wrapped=function(chat){
       const key=String(chat||'');
       seed(readGroup(key),key);
       return load.apply(this,arguments);
     };
     wrapped.__p72GroupName=true;window.proceedWithChatLoad=wrapped;
   }
   const update=window.updateChatHeaderFromCache;
   if(typeof update==='function'&&!update.__p72GroupName){
     const wrapped=function(chat,data){
       const key=String(chat||'');
       if(route()===key&&!data?.is_group&&data?.name==='Chat'&&Object.keys(data).every(k=>['id','name','is_group'].includes(k))){
         const known=readGroup(key);
         if(known){seed(known,key);return;}
       }
       return update.apply(this,arguments);
     };
     wrapped.__p72GroupName=true;window.updateChatHeaderFromCache=wrapped;
   }
 }
 let prior=null,rows=null,oldActions=null,actions=null;
 function attach(){
   style();install();const list=by('chatList'),bar=by('normalHeaderActions');
   if(bar&&bar!==oldActions){
     if(actions)actions.disconnect();oldActions=bar;iconsInHeader();
     actions=new MutationObserver(iconsInHeader);
     actions.observe(bar,{childList:true,subtree:true});
   }
   if(!list||list===prior)return;
   if(rows)rows.disconnect();prior=list;paintBelow(list);
   rows=new MutationObserver(events=>{for(const r of events)for(const n of r.addedNodes)paintBelow(n);});
   rows.observe(list,{childList:true,subtree:true});
 }
 window.__p72MainGroupName=attach;
 const start=new MutationObserver(()=>{attach();if(prior&&window.proceedWithChatLoad?.__p72GroupName)start.disconnect();});
 if(document.readyState==='loading'){
   start.observe(document,{childList:true,subtree:true});
   document.addEventListener('DOMContentLoaded',()=>{start.disconnect();attach();},{once:true});
 }else attach();
 window.addEventListener('pageshow',attach);
})();
