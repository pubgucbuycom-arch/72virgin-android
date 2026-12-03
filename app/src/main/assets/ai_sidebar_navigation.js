(function(){
  'use strict';
  var site=location.origin==='https://chat.72virgin.com';
  var legacy=(location.origin==='https://72virgin.com'||location.origin==='https://www.72virgin.com')&&/^\/chat\/?$/.test(location.pathname);
  if((!site&&!legacy)||!document.getElementById('cgHeader')||!document.getElementById('sidebarContent')||
     window.__p72CloseDrawerOnPageNavigation)return;
  window.__p72CloseDrawerOnPageNavigation=true;
  var pageControl='#newChatIcon,#newChatBtn,#p72SidebarNotebook,#cgTemp,#tempChatBtn,'+
    '.cg-profile,button[title="Home"],button[title="New chat"],button[title="Group chat"],'+
    'button[title="Generate images"],button[title="Image Generator"],button[title="Settings"],'+
    'button[title="Notebook"],button[title="Temporary Chat"]';
  function isNav(target){
    if(!target||typeof target.closest!=='function')return false;
    var area=target.closest('#sidebar,#p72Rail,#cgAccount');
    if(!area)return false;
    if(target.closest('.cg-history-actions,input,textarea,select,[contenteditable]'))return false;
    var row=target.closest('.history-item');
    if(row&&!target.closest('button'))return true;
    var named=target.closest(pageControl);
    if(named&&area.contains(named))return true;
    var link=target.closest('a[href]');
    if(!link||!area.contains(link))return false;
    try{
      var u=new URL(link.getAttribute('href'),location.href);
      return u.origin===location.origin&&/^\/(?:chat\/?|(?:image|temporary|groups|c|settings|profile|notebook)(?:\/[^/]+)*\/?)?$/.test(u.pathname);
    }catch(e){return false;}
  }
  function closeForPage(target){
    var drawer=document.getElementById('sidebar');
    if(!drawer||!drawer.classList.contains('open')||!isNav(target))return;
    if(typeof closeSidebar==='function'){
      // The site's unforced close intentionally preserves the desktop-width drawer.
      // A destination selected inside the Android app always closes it.
      try{closeSidebar(true);}catch(e){}
    }
    // Keep state coherent if the site serves a transitional version of the drawer.
    drawer.classList.remove('open');
    var main=document.getElementById('mainContainer'),shade=document.getElementById('backdrop');
    var toggle=document.getElementById('cgSidebar'),oldToggle=document.getElementById('headerToggle');
    if(main)main.classList.remove('cg-side-open');
    if(shade)shade.classList.remove('show');
    if(toggle)toggle.setAttribute('aria-expanded','false');
    if(oldToggle)oldToggle.style.display='';
  }
  document.addEventListener('click',function(e){closeForPage(e.target);},true);
  document.addEventListener('keydown',function(e){
    if((e.key==='Enter'||e.key===' ')&&e.target.matches('.history-item'))closeForPage(e.target);
  },true);
})();
