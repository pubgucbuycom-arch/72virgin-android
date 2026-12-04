(function(){
  'use strict';
  if(window.top!==window||!/^https:\/\/(www\.)?72virgin\.com$/.test(location.origin)||
     location.pathname!=='/'||window.__p72StableHumanSend)return;
  window.__p72StableHumanSend=true;
  var installed=false;
  function install(){
    if(installed||typeof window.sendMessage!=='function'||!document.getElementById('chatWindow'))return;
    var stock=window.sendMessage;
    var style=document.createElement('style');
    style.textContent='#chatWindow #sendBtn[data-p72-human-send]:disabled{transition:none!important;'+
      'background-color:var(--p72-human-bg)!important;background-image:var(--p72-human-img)!important;'+
      'box-shadow:var(--p72-human-shadow)!important;opacity:var(--p72-human-opacity)!important}';
    document.head.append(style);
    window.sendMessage=function(){
      var btn=document.getElementById('sendBtn'),input=document.getElementById('userInput'),human=false;
      try{
        var person=typeof usersData!=='undefined'&&usersData[String(selectedChatId||'')];
        human=person&&person.is_ai_bot===false&&person.is_group!==true&&!person.p72_restore_team&&
          input&&input.value.trim()&&btn&&!btn.disabled&&!isSending&&!pendingImageData&&!pastedImageData&&!pendingVideoData&&
          btn.querySelector('.fa-paper-plane')&&!btn.classList.contains('voice-mode');
      }catch(_){}
      if(!human)return stock.apply(this,arguments);
      var icon=btn.innerHTML,visual=getComputedStyle(btn);
      var colors=[visual.backgroundColor,visual.backgroundImage,visual.boxShadow,visual.opacity];
      try{return stock.apply(this,arguments);}
      finally{
        // The stock POST, duplicate guard, acknowledgement and failures are unchanged.
        // Replace only the synchronous real-friend spinner before the browser can paint it.
        if(btn.disabled&&btn.querySelector('.spinner-small')){
          btn.innerHTML=icon;
          var keys=['--p72-human-bg','--p72-human-img','--p72-human-shadow','--p72-human-opacity'];
          keys.forEach(function(key,i){btn.style.setProperty(key,colors[i]);});
          btn.setAttribute('data-p72-human-send','');
          var watch=new MutationObserver(function(){
            if(btn.disabled&&btn.isConnected)return;
            watch.disconnect();
            btn.removeAttribute('data-p72-human-send');
            keys.forEach(function(key){btn.style.removeProperty(key);});
          });
          watch.observe(btn,{attributes:true,attributeFilter:['disabled']});
        }
      }
    };
    installed=true;
  }
  install();
  if(!installed&&document.readyState==='loading')document.addEventListener('DOMContentLoaded',install,{once:true});
  if(!installed)window.addEventListener('load',install,{once:true});
})();
