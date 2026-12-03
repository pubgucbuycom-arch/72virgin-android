(function(seed,route,liveOnly){
  'use strict';
  var input=document.querySelector('#mainContainer #userInput');
  var send=document.querySelector('#mainContainer #sendBtn,#mainContainer [data-p72-send]');
  if(!input||!send||document.querySelector('#cgFull:not([hidden])'))return;
  if(liveOnly){
    if(location.origin!=='https://chat.72virgin.com'||location.pathname!=='/temporary')return;
    if(window.p72OfflineLiveCompose){window.p72OfflineLiveCompose.active=true;return;}
  }
  var state={active:true}, timer=0, pill=null;
  var group=/^\/groups(?:\/|$)/.test(route);
  var image=/^\/image(?:\?|$)/.test(route);
  if(liveOnly)window.p72OfflineLiveCompose=state;
  function showNotice(){
    if(!pill){
      pill=document.createElement('div');
      pill.id='p72OfflineSendToast';
      pill.className='toast';
      pill.setAttribute('role','status');
      pill.setAttribute('aria-live','polite');
      pill.style.cssText='position:fixed;bottom:80px;right:20px;max-width:300px;color:#fff;background:#c2185b;padding:12px 20px;border-radius:5px;font-size:14px;box-shadow:0 4px 12px rgba(0,0,0,.16);z-index:2147483647;pointer-events:none';
      if(innerWidth<=768){pill.style.right='10px';pill.style.left='10px';pill.style.maxWidth='none';}
      pill.style.setProperty('opacity','1','important');
      document.body.appendChild(pill);
    }
    pill.textContent='Turn on internet';
    pill.style.display='block';pill.classList.add('show');
    clearTimeout(timer);timer=setTimeout(function(){pill.classList.remove('show');pill.style.display='none';},3000);
  }
  function save(){
    if(!liveOnly&&window.P72OfflinePhoto&&typeof window.P72OfflinePhoto.draft==='function')
      window.P72OfflinePhoto.draft(route,input.value);
  }
  var icon='http://www.w3.org/2000/svg';
  var customSend=send.hasAttribute('data-p72-send')&&!send.matches('#sendBtn');
  function sync(){
    if(liveOnly||customSend)return;
    var has=!!input.value.trim()||group||image;
    var mode=has?(group?'group':'send'):'call';
    if(send.getAttribute('data-p72-mode')!==mode){
      send.setAttribute('data-p72-mode',mode);
      var svg=document.createElementNS(icon,'svg');
      svg.setAttribute('width',has?'22':'20');svg.setAttribute('height',has?'22':'20');svg.setAttribute('viewBox','0 0 24 24');
      svg.setAttribute('fill','none');svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','2');
      svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');
      var path=document.createElementNS(icon,'path');
      path.setAttribute('d',has?'M12 19V5M5 12l7-7 7 7':'M3 10v4M7 6v12M12 3v18M17 7v10M21 10v4');
      svg.appendChild(path);send.textContent='';send.appendChild(svg);
    }
    send.title=has?'Send message':'Start voice chat';
    send.setAttribute('aria-label',send.title);
    if(input.value){
      input.style.height='auto';
      var h=Math.max(36,Math.min(240,input.scrollHeight));
      input.style.height=h+'px';input.style.setProperty('--cg-input-height',h+'px');
    }else{
      input.style.removeProperty('height');input.style.removeProperty('--cg-input-height');
    }
  }
  function block(e){
    e.preventDefault();e.stopImmediatePropagation();save();showNotice();
  }
  document.addEventListener('click',function(e){
    if(!state.active)return;
    if(e.target.closest('#mainContainer #sendBtn,#mainContainer [data-p72-send]'))block(e);
  },true);
  document.addEventListener('submit',function(e){
    if(state.active&&input.form&&e.target===input.form)block(e);
  },true);
  document.addEventListener('keydown',function(e){
    var mobile=/Android|iPhone|iPad/i.test(navigator.userAgent);
    if(state.active&&e.target===input&&e.key==='Enter'&&!e.shiftKey&&!e.isComposing&&e.keyCode!==229&&
      (group||!mobile||e.ctrlKey||e.metaKey))block(e);
  },true);
  if(liveOnly){
    window.addEventListener('online',function(){state.active=false;});
    return;
  }
  input.readOnly=false;
  input.removeAttribute('readonly');
  input.setAttribute('autocomplete','off');
  input.maxLength=100000;
  send.disabled=false;send.removeAttribute('aria-disabled');
  if(seed)input.value=seed;
  input.addEventListener('input',function(){sync();save();});
  input.addEventListener('blur',save);
  sync();
})
