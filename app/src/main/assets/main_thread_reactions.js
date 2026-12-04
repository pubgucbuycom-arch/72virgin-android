(function(){
 'use strict';
 if(window!==window.top||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||window.__p72MainThreadReactions)return;
 const id=x=>typeof x==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(x)&&x!=='0';
 const owner=()=>{try{const s=String(currentUserId||'');return id(s)?s:'';}catch(_){return '';}};
 const list=()=>document.getElementById('messagesContainer');
 const parse=n=>{try{return JSON.parse(n?.querySelector('.message-reactions')?.dataset.reactions||'[]');}catch(_){return [];}};
 const row=(chat,msg)=>{const n=list();return (n?.dataset.p72Chat||String(window._phpRenderedChatId||''))===chat?n?.querySelector('.message[data-msg-id="'+msg+'"]'):null;};
 const route=()=>location.pathname==='/'?new URLSearchParams(location.search).get('chat')||'':'';
 let seq=0, scope='', saves=new Map(), reads=new Map();
 const tags=new WeakMap();
 const waitingClass='p72-main-reaction-first-frame';
 let gate=null,gateTimer=0,gateObserver=null;
 function gateCss(){
   const html=document.documentElement;
   if(!html)return false;
   if(!document.getElementById('p72MainReactionFirstFrame')){
     const css=document.createElement('style');css.id='p72MainReactionFirstFrame';
     css.textContent='html.'+waitingClass+' #messagesContainer{visibility:hidden!important}';
     (document.head||html).append(css);
   }
   html.classList.toggle(waitingClass,!!gate);
   return true;
 }
 function release(ticket){
   if(gate!==ticket)return;
   clearTimeout(gateTimer);gate=null;gateCss();
 }
 function arm(chat,force=false){
   if(!id(chat)||(!force&&gate?.chat===chat))return;
   clearTimeout(gateTimer);
   const next=gate={chat,min:seq+1};
   if(!gateCss()&&!gateObserver){
     gateObserver=new MutationObserver(()=>{if(gateCss()){gateObserver.disconnect();gateObserver=null;}});
     gateObserver.observe(document,{childList:true});
   }
   gateTimer=setTimeout(()=>release(next),650);
 }
 function exact(chat){
   return route()===chat&&(typeof selectedChatId==='undefined'||String(selectedChatId)===chat);
 }
 function onApplied(chat,map){
   const current=gate, mark=map&&tags.get(map);
   if(!current||current.chat!==chat||!mark||mark.ticket<current.min||!exact(chat))return;
   requestAnimationFrame(()=>{if(exact(chat))release(current);});
 }
 const already=route();
 if(id(already))arm(already);
 window.addEventListener('popstate',()=>{
   const chat=route();
   if(id(chat))arm(chat,true);else if(gate)release(gate);
 });
 document.addEventListener('chatClosed',()=>{if(gate)release(gate);});
 const beforeTap=new WeakMap();
 function forOwner(){
   const now=owner();
   if(now!==scope){if(scope&&gate)release(gate);scope=now;saves=new Map();reads=new Map();}
   return now;
 }
 function stored(chat,msg){
   const one=saves.get(chat);
   return one?.get(msg);
 }
 function put(chat,msg,value){
   let one=saves.get(chat);
   if(!one){one=new Map();saves.set(chat,one);}
   one.delete(msg);one.set(msg,value);
   if(one.size>100)one.delete(one.keys().next().value);
   if(saves.size>16)saves.delete(saves.keys().next().value);
 }
 function overlay(chat,base,ticket){
   const one=saves.get(chat);
   if(!one||!one.size)return base;
   const out=Object.assign(Object.create(null),base||{});
   for(const [msg,saved] of one){
     if(ticket!=null&&!saved.pending&&ticket>saved.clock){
       // A read started after the write may legitimately remove or change the reaction.
       // Keep its value only as a paint seed for the next render without a full map.
       if(saved.read==null||ticket>=saved.read){
         saved.read=ticket;
         saved.reactions=Array.isArray(out[msg])?out[msg]:[];
       } else out[msg]=saved.reactions;
     }else out[msg]=saved.reactions;
   }
   return out;
 }
 function paint(chat,msg,value){
   if(route()!==chat)return;
   const n=row(chat,msg);
   if(n&&typeof window.updateMessageReactionsInDom==='function')
     window.updateMessageReactionsInDom(n,null,null,false,value);
 }
 function install(){
   const update=window.updateMessageReactionsInDom;
   if(typeof update==='function'&&!update.__p72StableReactions){
     const wrappedUpdate=function(node,reaction,user,optimistic){
       const auth=forOwner(),chat=route();
       if(optimistic&&auth&&auth===String(user)&&node&&id(chat)&&id(node.dataset.msgId)&&row(chat,node.dataset.msgId)===node)
         beforeTap.set(node,{auth,chat,reactions:parse(node)});
       return update.apply(this,arguments);
     };
     wrappedUpdate.__p72StableReactions=true;window.updateMessageReactionsInDom=wrappedUpdate;
   }
   const load=window.loadChatAjax;
   if(typeof load==='function'&&!load.__p72StableReactions){
     const wrappedLoad=function(chat){
       const key=String(chat||'');
       if(forOwner()&&id(key)&&key!==route())arm(key,true);
       return load.apply(this,arguments);
     };
     wrappedLoad.__p72StableReactions=true;window.loadChatAjax=wrappedLoad;
   }
   const apply=window.applyReactionsFromServer;
   if(typeof apply==='function'&&!apply.__p72StableReactions){
     const wrappedApply=function(chat,map){
       const result=apply.apply(this,arguments);
       onApplied(String(chat||''),map);
       return result;
     };
     wrappedApply.__p72StableReactions=true;window.applyReactionsFromServer=wrappedApply;
   }
   const render=window.renderChatMessages;
   if(typeof render==='function'&&!render.__p72StableReactions){
     const wrapped=function(messages,chat,member,map){
       const key=String(chat||'');
       if(forOwner()&&id(key)&&route()===key){
         if(map===undefined&&(saves.has(key)||reads.has(key))){
           let cached=reads.get(key)?.map;
           if(!cached)try{cached=p72ReactionCache.get(key);}catch(_){}
           return render.call(this,messages,chat,member,overlay(key,cached,null));
         }
         const result=render.apply(this,arguments);
         onApplied(key,map);
         return result;
       }
       return render.apply(this,arguments);
     };
     wrapped.__p72StableReactions=true;
     window.renderChatMessages=wrapped;
   }
 }
 const fetchBase=window.fetch;
 if(typeof fetchBase!=='function')return;
 window.__p72MainThreadReactions=install;
 const scopedFetch=function(input,options){
   let uri;
   try{uri=new URL(typeof input==='string'?input:input?.url,location.href);}catch(_){}
   if(!uri||uri.origin!==location.origin||uri.pathname!=='/api')return fetchBase.apply(this,arguments);
   const user=forOwner();if(!user)return fetchBase.apply(this,arguments);
   const post=uri.searchParams.has('toggle_reaction')&&options?.method?.toUpperCase()==='POST';
   let chat=uri.searchParams.get('chat_id')||'',msg='',mutation=null;
   if(post){
     const body=options?.body;
     if(!(body instanceof URLSearchParams))return fetchBase.apply(this,arguments);
     chat=body.get('chat_id')||'';msg=body.get('message_id')||'';
     if(!id(chat)||!id(msg)||chat!==route())return fetchBase.apply(this,arguments);
     const n=row(chat,msg),before=n&&beforeTap.get(n);
     const previous=(before?.auth===user&&before.chat===chat)?before.reactions:stored(chat,msg)?.reactions;
     if(n)beforeTap.delete(n);
     mutation={pending:true,clock:++seq,reactions:parse(n),previous};
     put(chat,msg,mutation);
   }else if(!id(chat)||!['get_chat_messages','get_all_reactions','reaction_version'].some(k=>uri.searchParams.has(k))){
     return fetchBase.apply(this,arguments);
   }
   const ticket=++seq;
   function settle(data){
     if(forOwner()!==user)return data;
     if(mutation){
       if(stored(chat,msg)===mutation){
         mutation.pending=false;mutation.clock=++seq;
         mutation.reactions=data?.success&&Array.isArray(data.reactions)?data.reactions:(mutation.previous||[]);
         delete mutation.previous;
         // Let the original site's POST handler finish, then patch the CURRENT row if
         // that handler was still holding a detached row from before Back/reopen.
         setTimeout(()=>{if(forOwner()===user&&stored(chat,msg)===mutation)paint(chat,msg,mutation.reactions);},0);
       }
     }else if(data?.success&&data.reactions&&typeof data.reactions==='object'&&
               (!Array.isArray(data.reactions)||!data.reactions.length)){
       const last=reads.get(chat);
       const readTicket=last&&last.ticket>ticket?last.ticket:ticket;
       const map=overlay(chat,(last&&last.ticket>ticket?last.map:data.reactions),readTicket);
       if(map&&typeof map==='object')tags.set(map,{ticket:readTicket});
       reads.delete(chat);reads.set(chat,{ticket:readTicket,map});
       if(reads.size>12)reads.delete(reads.keys().next().value);
       data.reactions=map;
     }
     return data;
   }
   return fetchBase.apply(this,arguments).then(res=>{
     const json=res.json.bind(res);
     res.json=()=>json().then(settle,e=>{if(mutation)settle(null);throw e;});
     return res;
   },e=>{if(mutation)settle(null);throw e;});
 };
 window.fetch=scopedFetch;
 function boot(){
   install();
   const initial=gate;
   if(initial&&exact(initial.chat)&&typeof window.loadReactionsForCurrentChat==='function')
     window.loadReactionsForCurrentChat();
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',boot,{once:true});
 else boot();
})();
