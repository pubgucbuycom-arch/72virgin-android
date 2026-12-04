(function(){
  'use strict';
  if(window.top!==window||window.__p72MainThreadFirstPaint||
     !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin))return;
  window.__p72MainThreadFirstPaint=true;
  const route=()=>location.pathname==='/'?(new URLSearchParams(location.search).get('chat')||''):'';
  const valid=id=>typeof id==='string'&&/^[A-Za-z0-9_-]{1,100}$/.test(id)&&id!=='0';
  const find=()=>document.querySelector('#chatWindow #chatContainer');
  const list=sc=>sc&&sc.querySelector('#messagesContainer');
  const targetClass='p72-main-initial-tail';
  let id='', opened=false, touched=false, observe=null, pinTimer=0, coverTimer=0;
  let epoch=0, first=route(), loadInstalled=false, renderInstalled=false;
  function release(){
    clearTimeout(coverTimer);
    if(document.documentElement)document.documentElement.classList.remove(targetClass);
  }
  function unpin(){
    clearTimeout(pinTimer);
    if(observe){observe.disconnect();observe=null;}
  }
  function bottom(sc){return sc.scrollHeight-sc.scrollTop-sc.clientHeight<=8;}
  function jump(sc,pos){
    if(Math.abs(sc.scrollTop-pos)<1)return;
    try{sc.scrollTo({top:pos,left:sc.scrollLeft,behavior:'instant'});}
    catch(_){sc.scrollTop=pos;}
  }
  function tail(sc,want){
    if(!sc||!list(sc)||!sc.clientHeight||route()!==want)return false;
    jump(sc,Math.max(0,sc.scrollHeight-sc.clientHeight));
    return true;
  }
  function pin(sc,want){
    unpin();
    if(touched||!window.ResizeObserver||!tail(sc,want))return;
    const seq=epoch;
    observe=new ResizeObserver(()=>{
      if(!touched&&epoch===seq&&sc.isConnected)tail(sc,want);
    });
    observe.observe(sc);observe.observe(list(sc));
    pinTimer=setTimeout(unpin,450);
  }
  function remember(sc){
    let item=null,dy=0;
    if(sc&&document.elementsFromPoint){
      const r=sc.getBoundingClientRect(), y=Math.max(0,r.top)+12;
      for(const f of [.5,.28,.72]){
        const x=Math.max(0,r.left)+r.width*f;
        item=document.elementsFromPoint(x,y).map(n=>n.closest&&n.closest('.message[data-msg-id]'))
          .find(n=>n&&sc.contains(n));
        if(item)break;
      }
      if(item)dy=item.getBoundingClientRect().top-r.top;
    }
    return {id:item&&item.getAttribute('data-msg-id'),dy,top:sc.scrollTop};
  }
  function restore(sc,mark){
    const node=valid(mark.id)&&sc.querySelector('.message[data-msg-id="'+mark.id+'"]');
    jump(sc,node?sc.scrollTop+node.getBoundingClientRect().top-sc.getBoundingClientRect().top-mark.dy:mark.top);
  }
  function reset(want){
    id=want;opened=false;touched=false;epoch++;unpin();
  }
  function wrap(){
    const load=window.loadChatAjax, render=window.renderChatMessages;
    if(!loadInstalled&&typeof load==='function'){
      const loadWrapped=function(chat){
        const want=String(chat||'');
        if(valid(want)&&want!==route()){
          reset(want);
        }
        return load.apply(this,arguments);
      };
      loadInstalled=true;window.loadChatAjax=loadWrapped;
    }
    if(!renderInstalled&&typeof render==='function'){
      const renderWrapped=function(messages,chat){
        const want=String(chat||'');
        if(!valid(want)||route()!==want)return render.apply(this,arguments);
        if(id!==want)reset(want);
        const before=find(),keep=opened&&before&&touched&&!bottom(before)?remember(before):null;
        const result=render.apply(this,arguments);
        const after=find();
        if(route()===want&&after&&list(after)){
          if(keep){unpin();restore(after,keep);}
          else if(!opened||!touched){tail(after,want);pin(after,want);}
          opened=true;release();
        }
        return result;
      };
      renderInstalled=true;window.renderChatMessages=renderWrapped;
    }
  }
  function noteUser(e){
    if(!e.isTrusted||(e.type==='keydown'&&!/^(ArrowUp|ArrowDown|Home|End|PageUp|PageDown| )$/.test(e.key)))return;
    const sc=find();
    if(!sc||!sc.contains(e.target)||!valid(route()))return;
    touched=true;unpin();release();
  }
  for(const ev of ['wheel','touchmove','keydown'])document.addEventListener(ev,noteUser,{capture:true,passive:true});
  window.addEventListener('popstate',()=>{
    const want=route();
    if(!valid(want)){reset('');release();}
    else if(want!==id)reset(want);
  },true);
  const parsing=document.readyState==='loading';
  function ready(){
    wrap();
    if(parsing&&valid(first)&&route()===first&&(!touched)&&(!opened)){
      if(id!==first)reset(first);
      const sc=find();
      if(tail(sc,first)){opened=true;pin(sc,first);}
    }
    release();
  }
  // Only a genuine new thread document may begin masked. Existing/warm WebViews
  // install the future AJAX hook without changing the user's current scroll.
  if(parsing&&valid(first)){
    const cover=()=>{
      const root=document.documentElement;
      if(!root)return false;
      const css=document.createElement('style');
      css.textContent='html.'+targetClass+' #chatWindow #messagesContainer{visibility:hidden!important}';
      root.append(css);root.classList.add(targetClass);
      coverTimer=setTimeout(ready,400);
      return true;
    };
    if(!cover()&&window.MutationObserver){
      const parser=new MutationObserver(()=>{if(cover())parser.disconnect();});
      parser.observe(document,{childList:true});
    }
  }
  if(parsing)document.addEventListener('DOMContentLoaded',ready,{once:true});
  else{first='';id=route();opened=!!find();wrap();}
  window.addEventListener('load',wrap,{once:true});
})()
