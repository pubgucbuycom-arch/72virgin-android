/* APK-only voice-player restyling for 72Virgin chat; no website changes.
   Existing website play/seek/transcript functions remain in control. */
(function(){
  'use strict';
  if(!document.head || !document.body) return;
  const STYLE_ID='v29-wa-compact-voice-style-1';
  if(!document.getElementById(STYLE_ID)){
    const sheet=document.createElement('style');
    sheet.id=STYLE_ID;
    sheet.textContent=`
/* Isolated to voice notes; do not modify normal text, image or video bubbles. */
.message.voice-message:not(.selected){
  box-sizing:border-box!important;
  width:min(84vw,322px)!important;
  max-width:min(84vw,322px)!important;
  min-height:68px!important;
  padding:7px 9px 17px!important;
  margin-top:2px!important;
  margin-bottom:5px!important;
  border-radius:15px!important;
}
.message.voice-message.sent{
  border-bottom-right-radius:4px!important;
}
.message.voice-message.received{
  border-bottom-left-radius:4px!important;
}
.message.voice-message .voice-message-bubble{
  min-height:42px!important;
  min-width:0!important;
  max-width:100%!important;
  padding:0!important;
  gap:3px!important;
}
.message.voice-message .voice-bubble-inner{
  display:grid!important;
  grid-template-columns:37px 30px minmax(110px,1fr) auto!important;
  grid-template-rows:26px 16px!important;
  align-items:center!important;
  width:100%!important;
  min-width:0!important;
  column-gap:6px!important;
  row-gap:0!important;
}
.message.voice-message .v29-voice-avatar{
  grid-column:1!important;
  grid-row:1 / span 2!important;
  display:block!important;
  width:36px!important;
  height:36px!important;
  border-radius:50%!important;
  object-fit:cover!important;
  flex-shrink:0!important;
  background:rgba(100,150,150,.16)!important;
}
.message.voice-message .play-pause-btn{
  grid-column:2!important;
  grid-row:1 / span 2!important;
  align-self:center!important;
  justify-self:center!important;
  width:28px!important;
  height:28px!important;
  min-width:28px!important;
  padding:0!important;
  margin:0!important;
  border-radius:50%!important;
  font-size:12px!important;
  box-shadow:none!important;
  background:transparent!important;
  color:var(--text-primary,#6f747b)!important;
  transform:none!important;
}
.message.voice-message .play-pause-btn i{font-size:14px!important;}
.message.voice-message .voice-waveform{
  grid-column:3!important;
  grid-row:1!important;
  display:flex!important;
  align-items:center!important;
  flex-direction:row!important;
  visibility:visible!important;
  opacity:1!important;
  height:23px!important;
  max-height:23px!important;
  min-height:23px!important;
  min-width:0!important;
  width:100%!important;
  gap:2px!important;
  padding:0!important;
  align-self:center!important;
  overflow:hidden!important;
}
.message.voice-message .voice-waveform .wave-bar{
  display:block!important;
  visibility:visible!important;
  opacity:1!important;
  flex:0 0 2px!important;
  width:2px!important;
  min-width:2px!important;
  min-height:3px!important;
  max-height:21px!important;
  border-radius:2px!important;
  background:#85979d!important;
}
.message.voice-message .voice-waveform .wave-bar.played{
  background:#0aa698!important;
}
.message.voice-message .voice-waveform .v29-playhead{
  display:block!important;
  position:absolute!important;
  width:7px!important;
  height:7px!important;
  border-radius:50%!important;
  background:#0aa698!important;
  top:50%!important;
  left:0%!important;
  transform:translate(-50%,-50%)!important;
  pointer-events:none!important;
  z-index:4!important;
  box-shadow:0 0 0 1px rgba(255,255,255,.35)!important;
  opacity:0!important;
}
.message.voice-message .voice-waveform .v29-playhead.is-active{
  opacity:1!important;
}
.message.voice-message .voice-waveform .wave-progress-overlay{
  background:rgba(10,166,152,.09)!important;
  pointer-events:none!important;
}
.message.voice-message .voice-time{
  grid-column:3!important;
  grid-row:2!important;
  justify-self:start!important;
  align-self:start!important;
  text-align:left!important;
  min-width:0!important;
  font-size:10px!important;
  font-weight:400!important;
  line-height:14px!important;
  margin:0!important;
}
.message.voice-message .voice-transcript-toggle{
  grid-column:4!important;
  grid-row:1 / span 2!important;
  width:20px!important;
  margin:0!important;
  padding:0!important;
}
.message.voice-message .msg-time{
  position:absolute!important;
  right:8px!important;
  bottom:2px!important;
  margin:0!important;
  line-height:12px!important;
  font-size:9px!important;
  white-space:nowrap!important;
}
.message.voice-message .voice-message-transcript.active{
  margin-top:5px!important;
}
@media(max-width:375px){
  .message.voice-message:not(.selected){
    width:min(89vw,304px)!important;
    max-width:min(89vw,304px)!important;
  }
}
`;
    document.head.appendChild(sheet);
  }
  if(window.__v29CompactVoiceObserver) return;

  function photoFor(msg){
    const received=msg.classList.contains('received');
    const selectors=received
      ? ['#chatHeaderAvatar']
      : ['.side-nav-user img','#desktopFeedPostCreation .post-creator img','#editAvatarPreview','#statusViewAvatar'];
    for(const selector of selectors){
      const img=document.querySelector(selector);
      if(img && img.getAttribute('src') && !/picsum\.photos\/512\/512/.test(img.getAttribute('src')))
        return img.getAttribute('src');
    }
    return '';
  }
  function ensureWaveform(inner){
    const wave=inner.querySelector('.voice-waveform');
    if(!wave)return;
    // Older voice notes may have no bar markup. Rebuild just the visual bars;
    // keep the original waveform div, onclick seek handler and progress overlay.
    let bars=wave.querySelectorAll('.wave-bar');
    if(bars.length===0){
      const seed=String(wave.getAttribute('data-voice-msg-id')||'voice');
      let n=0;
      for(let k=0;k<seed.length;k++)n=(n*31+seed.charCodeAt(k))>>>0;
      const frag=document.createDocumentFragment();
      for(let k=0;k<36;k++){
        n=(1664525*n+1013904223)>>>0;
        const bar=document.createElement('span');
        bar.className='wave-bar';
        bar.setAttribute('data-v29-h',String(4+Math.floor((n/4294967296)*16)));
        frag.appendChild(bar);
      }
      const overlay=wave.querySelector('.wave-progress-overlay');
      wave.insertBefore(frag,overlay||null);
      bars=wave.querySelectorAll('.wave-bar');
    }
    // Percentage-height bars collapsed to zero in the old grid. Pixel heights
    // ensure a visible waveform and preserve site's played-bar class updates.
    bars.forEach(function(bar,i){
      const percent=parseFloat(bar.style.height)||45;
      const height=bar.getAttribute('data-v29-h')||
        String(Math.max(4,Math.min(21,Math.round(21*percent/100))));
      bar.setAttribute('data-v29-h',height);
      bar.style.setProperty('height',height+'px','important');
      bar.style.setProperty('display','block','important');
    });
    wave.style.setProperty('display','flex','important');
    wave.style.setProperty('visibility','visible','important');
    wave.style.setProperty('opacity','1','important');
  }
  // Drive the visual playhead with the real audio time, not the static
  // height/number of waveform bars. The original site's audio handlers stay intact.
  function durationFromLabel(label){
    const match=String(label||'').trim().match(/^(?:(\\d+):)?(\\d{1,2}):(\\d{2})$/);
    if(!match)return 0;
    return (Number(match[1]||0)*3600)+(Number(match[2])*60)+Number(match[3]);
  }
  function progressOf(bubble){
    const key=bubble.getAttribute('data-voice-msg-id');
    let record=null;
    try{
      if(typeof _voiceMessages!=='undefined' && _voiceMessages){
        record=_voiceMessages[String(key)]||null;
      }
    }catch(e){}
    if(record && record.audioEl){
      const audio=record.audioEl;
      const length=Number.isFinite(audio.duration)&&audio.duration>0
        ? audio.duration : Number(record.duration)||0;
      if(length>0 && Number.isFinite(audio.currentTime))
        return Math.min(1,Math.max(0,audio.currentTime/length));
    }
    // For text-to-speech, the website's startWaveformProgress/seek handler
    // advances this overlay using the real speech playback callbacks.
    const overlay=bubble.querySelector('.wave-progress-overlay');
    if(overlay){
      const pct=parseFloat(overlay.style.width);
      if(Number.isFinite(pct))return Math.max(0,Math.min(1,pct/100));
    }
    return 0;
  }
  function syncProgress(){
    document.querySelectorAll('.message.voice-message .voice-message-bubble').forEach(function(bubble){
      const wave=bubble.querySelector('.voice-waveform');
      if(!wave)return;
      const playing=!!bubble.querySelector('.play-pause-btn.playing');
      let head=wave.querySelector('.v29-playhead');
      if(!head){
        head=document.createElement('span');
        head.className='v29-playhead';
        head.setAttribute('aria-hidden','true');
        wave.appendChild(head);
      }
      const fraction=progressOf(bubble);
      const bars=wave.querySelectorAll('.wave-bar');
      const playedBars=Math.round(fraction*bars.length);
      for(let i=0;i<bars.length;i++){
        bars[i].classList.toggle('played',playing&&i<playedBars);
      }
      head.style.setProperty('left',(fraction*100)+'%','important');
      head.classList.toggle('is-active',playing);
      // Keep seekable native progress overlay aligned to real audio playback.
      // When TTS uses the native overlay timer, don't overwrite it.
      let hasAudio=false;
      try{
        hasAudio=typeof _voiceMessages!=='undefined' &&
          !!(_voiceMessages && _voiceMessages[String(bubble.getAttribute('data-voice-msg-id'))] &&
             _voiceMessages[String(bubble.getAttribute('data-voice-msg-id'))].audioEl);
      }catch(e){}
      if(hasAudio){
        const overlay=wave.querySelector('.wave-progress-overlay');
        if(overlay)overlay.style.width=(fraction*100)+'%';
      }
    });
  }
  // Avoid continuous DOM mutation observers or a new audio player: polling only
  // refreshes the cosmetic progress indicator while this page remains visible.
  window.__v29VoiceProgressTimer=setInterval(syncProgress,90);
  function update(){
    document.querySelectorAll('.message.voice-message .voice-bubble-inner').forEach(function(inner){
      const msg=inner.closest('.message.voice-message');
      if(!msg)return;
      let avatar=inner.querySelector('.v29-voice-avatar');
      if(!avatar){
        avatar=document.createElement('img');
        avatar.className='v29-voice-avatar';
        avatar.alt='Voice sender profile';
        avatar.loading='lazy';
        avatar.onerror=function(){this.style.opacity='0.45';};
        inner.insertBefore(avatar,inner.firstChild);
      }
      ensureWaveform(inner);
      const src=photoFor(msg);
      if(src && avatar.getAttribute('src')!==src)avatar.src=src;
    });
  }
  let pending=false;
  function schedule(){
    if(pending)return;
    pending=true;
    requestAnimationFrame(function(){pending=false;update();});
  }
  update();
  window.__v29CompactVoiceObserver=new MutationObserver(function(mutations){
    for(const m of mutations){
      if(m.type==='childList'&&m.addedNodes.length){schedule();break;}
      if(m.type==='attributes' && m.target.id==='chatHeaderAvatar'){schedule();break;}
    }
  });
  window.__v29CompactVoiceObserver.observe(document.body,{subtree:true,childList:true});
  const header=document.getElementById('chatHeaderAvatar');
  if(header)window.__v29CompactVoiceObserver.observe(header,{attributes:true,attributeFilter:['src']});
})();