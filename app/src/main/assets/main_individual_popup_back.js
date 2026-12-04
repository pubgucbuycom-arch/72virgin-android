(function(){
 'use strict';
 if(window!==window.top||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^\/(?:index\.php)?$/.test(location.pathname))return false;
 const valid=s=>typeof s==='string'&&s!=='0'&&/^[A-Za-z0-9_-]{1,100}$/.test(s);
 const chat=new URLSearchParams(location.search).get('chat');
 if(!valid(chat)||typeof currentUserId==='undefined'||!valid(String(currentUserId||''))||
    typeof selectedChatId==='undefined'||String(selectedChatId)!==chat||
    typeof isGroupChat==='undefined'||isGroupChat)return false;
 const by=id=>document.getElementById(id);
 const pane=by('chatWindow');
 if(!pane?.classList.contains('active'))return false;
 const visible=node=>{
   if(!node||node.hidden||!node.getClientRects().length)return false;
   const css=getComputedStyle(node);
   return css.display!=='none'&&css.visibility!=='hidden';
 };
 const active=id=>{const n=by(id);return !!n?.classList.contains('active')&&visible(n);};
 const stock=(name)=>{if(typeof window[name]==='function')window[name]();};
 // Call setup has a safe stock Cancel. Active and incoming calls don't: keep them
 // in front, without routing away, accepting, declining, ending, or logging them.
 if(visible(by('p72RealtimeVoiceOverlay'))||active('incomingCallModal'))return true;
 if(visible(by('voiceCallModal'))){
   if(visible(by('callActiveScreen'))||typeof isVoiceCallActive==='undefined'||isVoiceCallActive)return true;
   if(typeof pendingCallContactId!=='undefined'&&String(pendingCallContactId)===chat&&
      (visible(by('callConnectingScreen'))||visible(by('callLanguageScreen'))))stock('cancelCallLanguageSelection');
   return true;
 }
 // Close only the reversible confirmation. A block/report already submitted is not undone.
 if(active('blockModal')&&typeof blockTargetUserId!=='undefined'&&String(blockTargetUserId)===chat){
   if(!by('blockConfirmBtn')?.disabled)stock('closeBlockModal');
   return true;
 }
 if(active('profileModal')&&typeof profileUserId!=='undefined'&&String(profileUserId)===chat){
   stock('closeProfile');return true;
 }
 return false;
})()
