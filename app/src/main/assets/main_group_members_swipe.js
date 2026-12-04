(function(){
 'use strict';
 if(window.top!==window||window.__p72GroupMembersSwipe||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
 window.__p72GroupMembersSwipe=true;
 const valid=s=>typeof s==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(s)&&s!=='0';
 const clean=s=>String(s==null?'':s);
 const memberId=m=>clean(m&&m.id);
 const amount=v=>v===true||v===1||v==='1';
 let modal=null,list=null,watch=null;
 function placement(row){
   const sample=row.querySelector('.group-member-circle:not(.view-all):not([data-p72-extra-member])');
   const text=sample&&sample.getAttribute('onclick')||'';
   return text.match(/^showMemberActions\(\s*['"]([A-Za-z0-9_-]{1,100})['"]\s*,\s*['"]([A-Za-z0-9_-]{1,100})['"]\s*,\s*this\s*\);?$/);
 }
 function safeAvatar(raw){
   if(!raw||typeof raw!=='string')return '';
   try{
     const u=new URL(raw.startsWith('uploads/')?'/'+raw:raw,location.origin);
     if(u.protocol!=='https:'||u.username||u.password)return '';
     if(/^https:\/\/(?:www\.)?72virgin\.com$/.test(u.origin)&&/^\/uploads\/[A-Za-z0-9_./%-]+$/.test(u.pathname)&&!u.pathname.includes('..'))return u.href;
     if(u.origin==='https://picsum.photos'&&/^\/(?:seed\/[A-Za-z0-9_-]{1,100}\/)?512\/512$/.test(u.pathname)&&!u.search&&!u.hash)return u.href;
   }catch(_){}
   return '';
 }
 function node(tag,cls,text){
   const e=document.createElement(tag);if(cls)e.className=cls;if(text)e.textContent=text;return e;
 }
 function card(m,data,gid){
   const pid=memberId(m), creator=pid===clean(data.group.created_by), admin=amount(m.is_admin), editor=amount(m.is_editor);
   const label=typeof m.name==='string'&&m.name.trim()?m.name.trim().slice(0,160):'Unknown';
   const el=node('div','group-member-circle');el.dataset.p72ExtraMember=pid;
   const avatar=node('div','group-member-avatar'),img=node('img');
   img.alt='';img.loading='lazy';img.decoding='async';img.referrerPolicy='no-referrer';
   const src=safeAvatar(m.avatar_display)||safeAvatar(m.avatar)||safeAvatar(m.avatar_fallback1)||safeAvatar(m.avatar_fallback2);
   const fallback=()=>{
     img.remove();const placeholder=node('span','p72-member-avatar-placeholder',Array.from(label)[0]||'?');
     avatar.prepend(placeholder);
   };
   if(src){img.addEventListener('error',fallback,{once:true});img.src=src;avatar.append(img);}else fallback();
   if(creator){const badge=node('div','crown-badge');badge.append(node('i','fas fa-crown'));avatar.append(badge);}
   const name=node('div','group-member-name',label);
   if(typeof window.getVerifiedBadgeJS==='function'){
     const mark=window.getVerifiedBadgeJS({is_verified:amount(m.is_verified),is_premium:amount(m.is_premium),premium_active:amount(m.premium_active)},'small');
     if(typeof mark==='string'&&mark)name.insertAdjacentHTML('beforeend',mark);
   }
   el.append(avatar,name);
   if(creator)el.append(node('span','member-role-badge creator','Creator'));
   else if(admin)el.append(node('span','member-role-badge admin','Admin'));
   else if(editor)el.append(node('span','member-role-badge editor','Editor'));
   const owner=typeof currentUserId==='undefined'?'':clean(currentUserId);
   if((data.is_admin===true||data.is_creator===true)&&pid!==owner&&!creator){
     el.setAttribute('role','button');el.tabIndex=0;el.setAttribute('aria-label',label);
   }
   function activate(e){
     if(!e.isTrusted||!modal?.classList.contains('active')||
        typeof groupInfoData==='undefined'||groupInfoData!==data||
        typeof currentUserId==='undefined'||clean(currentUserId)!==owner||
        typeof window.showMemberActions!=='function')return;
     window.showMemberActions(gid,pid,el);
   }
   el.addEventListener('click',activate);
   el.addEventListener('keydown',e=>{
     if(el.tabIndex!==0||(e.key!=='Enter'&&e.key!==' '))return;
     e.preventDefault();activate(e);
   });
   return el;
 }
 function sync(){
   if(!modal||!list)return;
   const row=Array.from(list.children).find(n=>n.classList.contains('group-members-horizontal'));
   if(!row)return;
   if(!modal.classList.contains('active')){
     for(const item of row.querySelectorAll('[data-p72-extra-member]'))item.remove();
     row.removeAttribute('data-p72-group-swipe');
     return;
   }
   row.dataset.p72GroupSwipe='1';
   if(row.querySelector('[data-p72-extra-member]')||typeof groupInfoData==='undefined'||typeof currentUserId==='undefined')return;
   const info=groupInfoData,owner=clean(currentUserId);
   const hint=placement(row);
   if(!hint||!info||info.success!==true||!info.group||!Array.isArray(info.members)||
      !valid(owner)||!(info.is_member===true||info.is_creator===true||info.is_admin===true))return;
   const gid=hint[1];
   if(!valid(gid)||(info.group.id!=null&&clean(info.group.id)!==gid))return;
   const visible=new Set();
   for(const tile of row.children){
     if(!tile.classList.contains('group-member-circle')||tile.classList.contains('view-all'))continue;
     const raw=tile.getAttribute('onclick')||'';
     const m=raw.match(/^showMemberActions\(\s*['"]([A-Za-z0-9_-]{1,100})['"]\s*,\s*['"]([A-Za-z0-9_-]{1,100})['"]\s*,\s*this\s*\);?$/);
     if(!m||m[1]!==gid)return;
     visible.add(m[2]);
   }
   const ids=new Set(info.members.map(memberId));
   if(!visible.size||[...visible].some(x=>!ids.has(x)))return;
   const batch=document.createDocumentFragment();
   const rank=m=>memberId(m)===clean(info.group.created_by)?0:amount(m.is_admin)?1:2;
   const ordered=info.members.slice().sort((a,b)=>rank(a)-rank(b));
   for(const m of ordered){
     const id=memberId(m);
     if(!valid(id)||visible.has(id))continue;
     visible.add(id);batch.append(card(m,info,gid));
   }
   if(batch.childNodes.length)row.insertBefore(batch,row.querySelector('.view-all'));
 }
 function install(){
   modal=document.getElementById('groupInfoModal');
   list=modal?.querySelector('#groupInfoMembersList');
   if(!modal||!list||watch)return;
   const css=node('style');css.id='p72GroupMembersSwipeStyle';
   css.textContent='#groupInfoModal #groupInfoMembersList{min-width:0;max-width:100%}'+
    '#groupInfoModal #groupInfoMembersList>.group-members-horizontal[data-p72-group-swipe]{box-sizing:border-box;min-width:0;max-width:100%;overflow-x:auto;overflow-y:hidden;overscroll-behavior-x:contain;touch-action:pan-x pan-y pinch-zoom}'+
    '#groupInfoModal .p72-member-avatar-placeholder{width:100%;height:100%;display:grid;place-items:center;border-radius:50%;background:#20b2aa20;font-weight:700}';
   (document.head||document.documentElement).append(css);
   if(window.MutationObserver){
     watch=new MutationObserver(sync);
     watch.observe(list,{childList:true});
     watch.observe(modal,{attributes:true,attributeFilter:['class']});
   }
   sync();
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',install,{once:true});
 else install();
})()
