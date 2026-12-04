(function(){
 'use strict';
 function mount(document){
   const frameWindow=document&&document.defaultView;
   if(!frameWindow||frameWindow.__p72SageCover)return;
   const location=frameWindow.location;
   if(!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
      !/^\/(?:me|profile\/[A-Za-z0-9_-]+)\/?$/.test(location.pathname))return;
   frameWindow.__p72SageCover=true;
   const css="#profileCover.p72-default-bird {\n  border-radius:16px;\n  overflow:hidden;\n  background:linear-gradient(105deg,#b3c6a7,#a6bf9c);\n}\n#profileCover.p72-default-bird > .cover-placeholder {\n  position:absolute; inset:0; top:0; right:0; bottom:0; left:0;\n  margin:0; padding:0; pointer-events:none;\n  border-radius:inherit;\n  background:linear-gradient(105deg,#b3c6a7,#a6bf9c);\n}\n#profileCover.p72-default-bird > .cover-placeholder:before {\n  content:''; position:absolute; top:18%; right:7%; bottom:12%; width:42%;\n  background:url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 206 132'%3E%3Cpath fill='%23d4e1cb' fill-opacity='.71' fill-rule='evenodd' d='M206 20C194 22 183 29 178 40C172 54 170 74 156 91C133 121 99 133 63 131C37 129 16 119 0 106C28 108 57 100 72 89C46 70 36 42 41 11C60 31 85 44 115 44C129 31 130 16 147 5C159 -3 179 -2 188 13ZM172 16a5 5 0 1 0-10 0a5 5 0 1 0 10 0Z'/%3E%3C/svg%3E\") no-repeat right center / contain;\n}\n#profileCover.p72-default-bird > .cover-placeholder > i,\n#profileCover.p72-default-bird > .cover-placeholder > span { display:none!important; }\n#profileCover.p72-default-bird > .cover-overlay { z-index:1; }\n";
 const sheet=document.createElement('style');
 sheet.id='p72SageCoverCss';
 sheet.textContent=css;
 function paint(){
   const root=document.head||document.documentElement;
   if(root&&!sheet.isConnected)root.appendChild(sheet);
   const cover=document.getElementById('profileCover');
   if(!cover||!cover.querySelector('#coverPhotoInput'))return;
   cover.classList.toggle('p72-default-bird',!cover.style.backgroundImage||cover.style.backgroundImage==='none');
 }
 let first;
 function connect(){
   paint();
   const cover=document.getElementById('profileCover');
   if(!cover||!cover.querySelector('#coverPhotoInput'))return false;
   first.disconnect();
   new frameWindow.MutationObserver(paint).observe(cover,{attributes:true,attributeFilter:['style'],childList:true});
   return true;
 }
 first=new frameWindow.MutationObserver(connect);
 first.observe(document,{childList:true,subtree:true});
 if(!connect()){
   if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',function(){connect();first.disconnect();},{once:true});
   else first.disconnect();
 }

 }
 if(window===window.top){
   window.__p72ProfileCoverMount=mount;
   mount(document);
 }else{
   try{if(window.frameElement&&window.frameElement.dataset.p72OwnProfile==='1')mount(document);}catch(_){}
 }
})()
