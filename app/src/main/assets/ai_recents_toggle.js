(function(){
  'use strict';
  if(!/^(https:\/\/chat\.72virgin\.com|https:\/\/ai-offline\.72virgin\.invalid)$/.test(location.origin)&&
     !(/^https:\/\/(www\.)?72virgin\.com$/.test(location.origin)&&/^\/chat\/?$/.test(location.pathname)))return;
  var recent=document.querySelector('#sidebar #sidebarContent');
  var label=recent&&recent.previousElementSibling;
  if(!label||!label.classList.contains('cg-side-label')||label.dataset.p72Recents)return;
  label.dataset.p72Recents='1';
  label.setAttribute('role','button');
  label.setAttribute('tabindex','0');
  label.setAttribute('aria-controls',recent.id);
  var collapsed=false,style=document.createElement('style');
  style.textContent='#sidebar [data-p72-recents]{cursor:pointer;touch-action:manipulation}'+
    '#sidebar [data-p72-recents]::after{content:"⌄";display:inline-block;margin-inline-start:.45em;line-height:1}'+
    '#sidebar [data-p72-recents][aria-expanded="false"]::after{content:"›"}'+
    '#sidebar #sidebarContent.p72-recents-folded .history-item:not(.cg-selected),'+
    '#sidebar #sidebarContent.p72-recents-empty{display:none!important}';
  document.head.append(style);
  function sync(){
    recent.classList.toggle('p72-recents-folded',collapsed);
    recent.classList.toggle('p72-recents-empty',collapsed&&!recent.querySelector('.history-item.cg-selected:not([hidden])'));
  }
  function paint(){
    label.setAttribute('aria-expanded',String(!collapsed));sync();
  }
  function toggle(){collapsed=!collapsed;paint();}
  label.addEventListener('click',toggle);
  label.addEventListener('keydown',function(e){
    if(e.key==='Enter'||e.key===' '){e.preventDefault();if(!e.repeat)toggle();}
  });
  // AJAX can regenerate every row. The selected class comes from the actual active chat, not its title.
  new MutationObserver(function(records){if(records.some(function(r){return r.type==='childList'||r.target!==recent;}))sync();}).observe(recent,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden']});
  paint();
})();
