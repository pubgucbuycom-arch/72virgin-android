(function installP72SenderStage(send){
  'use strict';
  if(typeof send!=='function'||window.__p72SenderStage||
     !/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||!document.getElementById('chatWindow'))return false;
  const original=window.uploadVideoInstant;
  if(typeof original!=='function')return false;
  const MAX=24*1024*1024, POSTER=768*1024, CHUNK=24*1024, pending=new Map();
  const route=()=>new URLSearchParams(location.search).get('chat')||'';
  const chatOk=v=>/^[A-Za-z0-9_-]{1,100}$/.test(v)&&v!=='0';
  const idOk=v=>/^[1-9][0-9]{0,19}$/.test(v);
  const MIME=/^video\/(mp4|webm|ogg)$/;
  const thumbMIME=/^image\/(jpeg|png|webp)$/;
  function mediaURL(raw){
    if(!raw||typeof raw!=='string')return '';
    try{
      const u=new URL(raw.startsWith('uploads/')?'/'+raw:raw,location.href);
      return u.origin===location.origin&&/^\/uploads\/[A-Za-z0-9_./-]+$/.test(u.pathname)&&!u.pathname.includes('..')&&!u.search&&!u.hash?u.href:'';
    }catch(_){return '';}
  }
  function toBase64(bytes){
    let text='';
    for(let i=0;i<bytes.length;i+=4096)text+=String.fromCharCode.apply(null,bytes.subarray(i,i+4096));
    return btoa(text);
  }
  const token=()=>{
    const bytes=crypto.getRandomValues(new Uint8Array(18));
    return toBase64(bytes).replace(/\+/g,'-').replace(/\//g,'_');
  };
  let credits=Promise.resolve();
  function request(p){
    const next=credits.then(()=>sendOne(p));
    credits=next.catch(()=>{});
    return next;
  }
  async function sendOne(p) {
    let timer;
    try{
      const ok=await Promise.race([Promise.resolve().then(()=>send(p)),new Promise((_,reject)=>{
        timer=setTimeout(()=>reject(Error('Sender storage timed out')),6000);
      })]);
      if(ok!==true)throw Error('Sender storage rejected');
    }finally{clearTimeout(timer);}
  }
  async function bytes(e,lane,blob,mime=blob.type){
    await request({op:'stageStart',token:e.token,chat:e.chat,lane,size:blob.size,mime});
    for(let offset=0;offset<blob.size;offset+=CHUNK){
      const part=new Uint8Array(await blob.slice(offset,offset+CHUNK).arrayBuffer());
      await request({op:'stageChunk',token:e.token,chat:e.chat,lane,offset,data:toBase64(part)});
    }
    await request({op:'stageEnd',token:e.token,chat:e.chat,lane});
  }
  function inlinePoster(raw){
    if(typeof raw!=='string'||raw.length>POSTER*4/3+64)return null;
    const m=/^data:(image\/(?:jpeg|png|webp));base64,([A-Za-z0-9+/]+={0,2})$/.exec(raw);
    if(!m)return null;
    try{
      const s=atob(m[2]);if(!s.length||s.length>POSTER)return null;
      const a=Uint8Array.from(s,c=>c.charCodeAt(0));
      return new Blob([a],{type:m[1]});
    }catch(_){return null;}
  }
  function stageOriginal(e,url){
    if(e.posterStarted||!url||typeof fetch!=='function')return;
    e.posterStarted=true;
    void (async()=>{
      try{
        const response=await fetch(url,{credentials:'same-origin',cache:'force-cache',redirect:'error'});
        if(!response.ok||mediaURL(response.url)!==url)return;
        const size=Number(response.headers.get('Content-Length'));
        if(size>POSTER)return;
        if(response.body&&typeof response.body.getReader==='function'){
          const reader=response.body.getReader(),parts=[];
          let count=0;
          for(;;){
            const next=await reader.read();
            if(next.done)break;
            count+=next.value.byteLength;
            if(count>POSTER){await reader.cancel();return;}
            parts.push(next.value);
          }
          const kind=(response.headers.get('Content-Type')||'').split(';')[0].toLowerCase();
          if(count>=16&&thumbMIME.test(kind))await bytes(e,'canonicalPoster',new Blob(parts,{type:kind}));
        }else if(size>=16&&size<=POSTER){
          const blob=await response.blob();
          if(blob.size===size&&thumbMIME.test(blob.type))await bytes(e,'canonicalPoster',blob);
        }
      }catch(_){}
    })();
  }
  window.uploadVideoInstant=function(file,tempId){
    const chat=route();
    let e;
    const info=String(file&&file.type||'').toLowerCase(),ext=(String(file&&file.name||'').match(/[.](mp4|webm|ogg)$/i)||[])[1];
    const mime=MIME.test(info)?info:ext?'video/'+ext.toLowerCase():'';
    if(pending.size===0&&chatOk(chat)&&/^[A-Za-z0-9_-]{1,100}$/.test(String(tempId))&&file&&
       typeof file.slice==='function'&&MIME.test(mime)&&file.size>0&&file.size<=MAX){
      e={chat,token:token(),created:Date.now(),bound:false};
      const k=String(tempId);
      pending.set(k,e);
      e.ready=bytes(e,'video',file,mime).then(()=>true,()=>false);
      e.timer=setTimeout(()=>{if(pending.get(k)===e)pending.delete(k);},330000);
    }
    try{
      const result=(window.__p72MediaSends?.video||original).apply(this,arguments);
      const xhr=e&&window._activeUploads&&window._activeUploads[String(tempId)]&&window._activeUploads[String(tempId)].xhr;
      if(xhr&&typeof xhr.addEventListener==='function')xhr.addEventListener('load',()=>{
        try{
          const u=new URL(xhr.responseURL,location.href);
          if(u.origin!==location.origin||u.pathname!=='/api'||u.searchParams.get('upload_video_fast')!=='1')return;
          const data=JSON.parse(xhr.responseText);
          if(data.success&&mediaURL(data.video_url))stageOriginal(e,mediaURL(data.video_thumbnail));
        }catch(_){}
      },{once:true});
      return result;
    }
    catch(err){if(e){pending.delete(String(tempId));clearTimeout(e.timer);}throw err;}
  };
  window.__p72SenderStage={
    originalVideo:original,
    confirmed(tempId,info){
      const chat=route(), id=String(info&&info.id||''), url=mediaURL(info&&info.url);
      if(!chatOk(chat)||!idOk(id)||!url||!info||info.chat!==chat)return false;
      // Call only after verified server acknowledgement and sender-row validation.
      const k=String(tempId), existing=pending.get(k);
      if(existing&&(existing.chat!==chat||existing.bound))return false;
      if(existing)existing.bound=true;
      const e=existing||{chat,token:token(),ready:Promise.resolve(false)};
      const poster=mediaURL(info.poster), fallback=inlinePoster(info.visiblePoster);
      void (async()=>{
        try{
          const videoReady=await e.ready;
          // Bind promptly: native starts fetching exact original poster, with already captured
          // visible inline poster as an optional fallback. Neither request is a Gallery export.
          await request({op:'stageBind',token:e.token,chat,id,url,poster,videoReady});
          stageOriginal(e,poster);
          if(fallback)await bytes(e,'visiblePoster',fallback);
        }catch(_){}
        finally{if(existing){pending.delete(k);clearTimeout(existing.timer);}}
      })();
      return true;
    }
  };
  return true;
})
