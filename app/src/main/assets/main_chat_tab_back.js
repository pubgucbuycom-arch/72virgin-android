(function(){
 'use strict';
 if(window.top!==window||window.__p72ChatTabBack||
    !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^\/(?:index\.php|feed|status|calls|notifications)?\/?$/.test(location.pathname))return;
 const by=id=>document.getElementById(id);
 const thread=()=>new URLSearchParams(location.search).get('chat')||'';
 const valid=id=>id!=='0'&&/^[A-Za-z0-9_-]{1,100}$/.test(id||'');
 function cacheReactions(chat){
   try{
     const box=by('messagesContainer');
     if(!box||box.dataset.p72Chat!==chat||typeof p72ReactionCache==='undefined')return;
     const saved=Object.create(null);
     box.querySelectorAll('.message[data-msg-id] .message-reactions[data-reactions]').forEach(badge=>{
       const mid=badge.closest('.message').dataset.msgId;
       if(valid(mid))try{saved[mid]=JSON.parse(badge.dataset.reactions);}catch(_){}
     });
     p72ReactionCache.set(chat,saved);
   }catch(_){}
 }
 function ready(){
   if(typeof currentUserId==='undefined'||!valid(String(currentUserId||'')))return false;
   return by('chatList')&&by('chatWindow')&&typeof window.switchTabWithoutHistory==='function';
 }
 function showChats(){
   if(!ready())return false;
   const requested=thread();
   const selected=typeof selectedChatId==='undefined'?'':String(selectedChatId||'');
   const live=by('chatWindow').classList.contains('active');
   if(valid(requested)||valid(selected)||live){
     if(typeof window.closeChatWithoutHistory!=='function')return false;
     const chat=valid(requested)?requested:selected;
     try{if(typeof _chatLoadToken!=='undefined')_chatLoadToken++;}catch(_){}
     if(valid(chat))cacheReactions(chat);
     window.closeChatWithoutHistory();
   }
   window.switchTabWithoutHistory('chats');
   // A closed conversation or a sibling tab must not remain the next Back destination.
   // Replace only this entry; leave all unrelated browser routes untouched.
   history.replaceState({tab:'chats',view:'chats',chat:''},'','/');
   return !by('chatWindow').classList.contains('active')&&location.pathname==='/'&&!thread();
 }
 function closeThread(){return valid(thread())&&showChats();}
 window.__p72ChatTabBack={showChats,closeThread};
 function hookHeader(){
   if(typeof window.closeChat!=='function'||window.closeChat.__p72ChatTabBack)return;
   const stock=window.closeChat;
   const close=function(){if(!closeThread())return stock.apply(this,arguments);};
   close.__p72ChatTabBack=true;window.closeChat=close;
 }
 hookHeader();
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',hookHeader,{once:true});
})();
