(function(){
 'use strict';
 if(window!==window.top||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||window.__p72MainThreadReactions)return;
 const id=x=>typeof x==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(x)&&x!=='0';
 const owner=()=>{try{const s=String(currentUserId||'');return id(s)?s:'';}catch(_){return '';}};
 const list=()=>document.getElementById('messagesContainer');
 const parse=n=>{try{return JSON.parse(n?.querySelector('.message-reactions')?.dataset.reactions||'[]');}catch(_){return [];}};
 const row=(chat,msg)=>{const n=list();return (n?.dataset.p72Chat||String(window._phpRenderedChatId||''))===chat?n?.querySelector('.message[data-msg-id="'+msg+'"]'):null;};
 const route=()=>location.pathname==='/'?new URLSearchParams(location.search).get('chat')||'':'';
 let seq=0, scope='', saves=new Map(), reads=new Map(), previous=new Map();
 const storedKey='p72MainChatRecentReactionsV2', ttl=30*60*1000;
 const numeric=x=>/^[1-9][0-9]{0,19}$/.test(x);
 const individual=(user,chat)=>numeric(user)&&numeric(chat)&&user!==chat;
 const emoji=/^[\u{1F000}-\u{1FAFF}\u2600-\u27FF\u200D\uFE0E\uFE0F\u20E3\u00A9\u00AE\u203C\u2049\u2122\u2139\u2190-\u21FF\u2300-\u23FF\u2B00-\u2BFF#*0-9]+$/u;
 function narrow(rows){
   if(!Array.isArray(rows))return [];
   return rows.slice(0,30).filter(r=>r&&id(String(r.user_id||''))&&typeof r.reaction==='string'&&r.reaction.length<=32&&emoji.test(r.reaction))
     .map(r=>({user_id:String(r.user_id),reaction:r.reaction}));
 }
 function savedMap(value){
   const out=Object.create(null);
   if(!value||typeof value!=='object')return out;
   Object.keys(value).filter(id).slice(-36).forEach(k=>{const v=narrow(value[k]);if(v.length)out[k]=v;});
   return out;
 }
 function remember(chat,map){
   if(!scope||!id(chat))return;
   const safe=savedMap(map);
   const recent=previous.get(chat),stamp=Date.now();
   if(!recent&&!Object.keys(safe).length)return;
   if(recent&&stamp-recent.at<60000&&JSON.stringify(recent.map)===JSON.stringify(safe))return;
   previous.delete(chat);
   if(Object.keys(safe).length)previous.set(chat,{at:stamp,map:safe});
   if(previous.size>6)previous.delete(previous.keys().next().value);
   try{sessionStorage.setItem(storedKey,JSON.stringify({owner:scope,chats:[...previous]}));}catch(_){}
 }
 function loadSeeds(who){
   try{
     const raw=sessionStorage.getItem(storedKey)||'';
     const data=raw.length<180000?JSON.parse(raw||'{}'):{};
     if(!who||data.owner!==who){if(raw)sessionStorage.removeItem(storedKey);return;}
     if(!Array.isArray(data.chats))return;
     for(const pair of data.chats.slice(-6)){
       const k=pair?.[0],v=pair?.[1];
       if(id(k)&&v&&v.at<=Date.now()&&Date.now()-v.at<=ttl)previous.set(k,{at:v.at,map:savedMap(v.map)});
     }
   }catch(_){}
 }
 function renderedChat(chat){
   const n=list();
   return !!n&&(n.dataset.p72Chat||String(window._phpRenderedChatId||''))===chat;
 }
 // Before Back tears down the DOM, keep its exact visible badges independently
 // of the site's volatile p72ReactionCache (which it overwrites with an empty list).
 function capture(){
   const chat=route();
   if(!forOwner()||!id(chat)||!renderedChat(chat))return;
   const n=list(), out=Object.assign(Object.create(null),reads.get(chat)?.map||previous.get(chat)?.map);
   let found=false;
   for(const item of n.querySelectorAll('.message[data-msg-id] .message-reactions[data-reactions]')){
     const message=item.closest('.message'),mid=message?.dataset.msgId;
     if(!id(mid)||stored(chat,mid)?.pending)continue;
     const values=narrow(parse(message));
     if(values.length){out[mid]=values;found=true;}
   }
   if(found)remember(chat,out);
 }
 function installExit(){
   for(const name of ['closeChat','closeChatWithoutHistory','loadChatAjax']){
     const base=window[name];if(typeof base!=='function'||base.__p72ReactionExit)continue;
     const hook=function(){capture();return base.apply(this,arguments);};
     hook.__p72ReactionExit=true;window[name]=hook;
   }
 }
 window.addEventListener('pagehide',capture);
 document.addEventListener('visibilitychange',()=>{if(document.hidden)capture();});
 const beforeTap=new WeakMap();
 function forOwner(){
   const now=owner();
   if(now!==scope){scope=now;saves=new Map();reads=new Map();previous=new Map();loadSeeds(now);}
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
   installExit();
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
   const render=window.renderChatMessages;
   if(typeof render==='function'&&!render.__p72StableReactions){
     const wrapped=function(messages,chat,member,map){
       const key=String(chat||''),own=forOwner();
       if(own&&id(key)&&route()===key){
         let cached=reads.get(key)?.map||previous.get(key)?.map;
         if(!cached)try{cached=p72ReactionCache.get(key);}catch(_){}
         if(map===undefined&&cached)return render.call(this,messages,chat,member,overlay(key,cached,null));
         if(map===undefined&&saves.has(key))return render.call(this,messages,chat,member,overlay(key,null,null));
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
   const chatRead=uri.searchParams.has('get_chat_messages');
   const canonical=uri.searchParams.has('reaction_version')||uri.searchParams.has('get_all_reactions')&&typeof input==='string'&&
     (!options?.method||String(options.method).toUpperCase()==='GET')&&individual(user,chat);
   let fetchInput=input;
   // The stock get_all_reactions uses raw peer IDs, but one-to-one writes use
   // min(a,b)_max(a,b)_message. Reuse its existing GET against the stock endpoint
   // that already applies the same symmetric normalization. No additional request.
   if(canonical&&uri.searchParams.has('get_all_reactions')){
     uri.searchParams.delete('get_all_reactions');uri.searchParams.set('reaction_version','1');
     fetchInput=uri.href;
   }
   function settle(data){
     if(forOwner()!==user)return data;
     if(mutation){
       if(stored(chat,msg)===mutation){
         mutation.pending=false;mutation.clock=++seq;
         mutation.reactions=data?.success&&Array.isArray(data.reactions)?data.reactions:(mutation.previous||[]);
         delete mutation.previous;
         const previousMap=Object.assign(Object.create(null),reads.get(chat)?.map||previous.get(chat)?.map);
         if(mutation.reactions.length)previousMap[msg]=mutation.reactions;else delete previousMap[msg];
         remember(chat,previousMap);
         // Let the original site's POST handler finish, then patch the CURRENT row if
         // that handler was still holding a detached row from before Back/reopen.
         setTimeout(()=>{if(forOwner()===user&&stored(chat,msg)===mutation)paint(chat,msg,mutation.reactions);},0);
       }
     }else if(data?.success&&((chatRead&&individual(user,chat)&&data.chat?.is_group!==true)||
               (data.reactions&&typeof data.reactions==='object'&&(!Array.isArray(data.reactions)||!data.reactions.length)))){
       const last=reads.get(chat);
       const paired=individual(user,chat)&&data.chat?.is_group!==true;
       if(paired&&!canonical){
         // A chat/bootstrap response may omit an existing reaction altogether
         // or return keys prefixed with the viewer. Its absence is not deletion.
         const map=Object.assign(Object.create(null),last?.map||previous.get(chat)?.map);
         if(!last){
           const prefix=user+'_';
           for(const k of Object.keys(data.reactions||{})){
             if(k.startsWith(prefix)&&numeric(k.slice(prefix.length))&&Array.isArray(data.reactions[k])&&data.reactions[k].length)
               map[k.slice(prefix.length)]=data.reactions[k];
           }
         }
         data.reactions=overlay(chat,map,null);
       }else{
         const readTicket=last&&last.ticket>ticket?last.ticket:ticket;
         const authoritative=last&&last.ticket>ticket?last.map:data.reactions;
         const clean=Object.create(null);
         for(const k of Object.keys(authoritative))if(id(k)&&(!paired||numeric(k))&&Array.isArray(authoritative[k]))clean[k]=authoritative[k];
         const map=overlay(chat,clean,readTicket);
         reads.delete(chat);reads.set(chat,{ticket:readTicket,map});
         if(reads.size>12)reads.delete(reads.keys().next().value);
         remember(chat,map);data.reactions=map;
       }
     }
     return data;
   }
   const args=Array.from(arguments);args[0]=fetchInput;
   return fetchBase.apply(this,args).then(res=>{
     const json=res.json.bind(res);
     res.json=()=>json().then(settle,e=>{if(mutation)settle(null);throw e;});
     return res;
   },e=>{if(mutation)settle(null);throw e;});
 };
 window.fetch=scopedFetch;
 function boot(){
   install();
   const chat=route();
   if(forOwner()&&id(chat)&&renderedChat(chat)&&typeof window.applyReactionsFromServer==='function'){
     const seed=previous.get(chat)?.map;
     if(seed)window.applyReactionsFromServer(chat,seed);
   }
 }
 if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',boot,{once:true});
 else boot();
 window.addEventListener('load',install,{once:true});
})();
