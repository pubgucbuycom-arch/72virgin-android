/* APK-only voice-player restyling for 72Virgin chat; no website changes.
   Existing website play/seek/transcript functions remain in control. */
(function(){
  'use strict';
  if(window.VirginPayment && !window.__virginPaymentInstalled){
    window.__virginPaymentInstalled=true;
    function externalPayment(value){
      try{
        const u=new URL(String(value),location.href);
        if((u.protocol==='upi:' && u.hostname==='pay') || (u.protocol==='https:' && /^(?:[^.]+\.)*paypal\.com$|^paypal\.me$/i.test(u.hostname))){
          window.VirginPayment.open(u.href);return true;
        }
      }catch(e){}
      return false;
    }
    document.addEventListener('click',function(e){
      const a=e.target.closest&&e.target.closest('a[href]');
      if(a&&externalPayment(a.href)){e.preventDefault();e.stopImmediatePropagation();}
    },true);
    const originalOpen=window.open;
    window.open=function(url){if(externalPayment(url))return null;return originalOpen.apply(this,arguments);};
  }
  if(!document.head || !document.body) return;

  // Native speech fallback for Android WebView, including saved speech recordings.
  if(window.VirginCallSpeech && !window.__virginNativeSpeech){
    try {
      const bridge=window.VirginCallSpeech;
      const synth=window.speechSynthesis || {};
      let current=null, timer=null;
      function finish(kind){const u=current;current=null;clearInterval(timer);timer=null;if(u){const f=u['on'+kind];if(typeof f==='function')f.call(u,{type:kind});}}
      function cancel(){bridge.stop();current=null;clearInterval(timer);timer=null;}
      function speak(u){if(current)cancel();current=u;let ticks=0,started=false,submitted=false;
        timer=setInterval(function(){
          if(current!==u)return;
          if(!submitted){if(!bridge.ready()){if(++ticks>100)finish('end');return;}submitted=true;ticks=0;bridge.speak(String(u.text||''),u.lang||'en-US',Number(u.rate)||1,Number(u.pitch)||1);return;}
          if(bridge.isSpeaking()){if(!started){started=true;if(typeof u.onstart==='function')u.onstart({type:'start',target:u});}ticks=0;}
          else if(++ticks>(started?2:30))finish('end');
        },100);
      }
      if(!window.SpeechSynthesisUtterance)window.SpeechSynthesisUtterance=function(t){this.text=t;this.rate=1;this.pitch=1;this.lang='en-US';};
      if(typeof synth.getVoices!=='function')synth.getVoices=()=>[];
      if(typeof synth.pause!=='function')synth.pause=()=>bridge.stop();
      if(typeof synth.resume!=='function')synth.resume=()=>{};
      Object.defineProperty(synth,'pending',{get:()=>!!current,configurable:true});
      Object.defineProperty(synth,'paused',{get:()=>false,configurable:true});
      Object.defineProperty(synth,'speak',{value:speak,configurable:true});
      Object.defineProperty(synth,'cancel',{value:cancel,configurable:true});
      Object.defineProperty(synth,'speaking',{get:()=>!!current,configurable:true});
      if(!window.speechSynthesis)Object.defineProperty(window,'speechSynthesis',{value:synth,configurable:true});
      window.__virginNativeSpeech=true;
    }catch(e){console.warn('Native speech fallback',e);}
  }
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
  gap:1px!important;
  justify-content:space-between!important;
  touch-action:none!important;
  cursor:pointer!important;
  padding:0!important;
  align-self:center!important;
  overflow:hidden!important;
}
.message.voice-message .voice-waveform .wave-bar{
  display:block!important;
  visibility:visible!important;
  opacity:1!important;
  flex:1 1 0!important;
  width:auto!important;
  min-width:0!important;
  max-width:none!important;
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
    attachSeek(wave);
    wave.style.setProperty('display','flex','important');
    wave.style.setProperty('visibility','visible','important');
    wave.style.setProperty('opacity','1','important');
  }
  // Drive the visual playhead with the real audio time, not the static
  // height/number of waveform bars. The original site's audio handlers stay intact.

  // The website's native waveform can clear its overlay before our 90-ms
  // repaint runs. Keep an independent playback clock, but use real HTMLAudio
  // currentTime/duration whenever available.
  const playbackState=new WeakMap();
  function durationFromLabel(label){
    const parts=String(label||'').trim().split(':').map(Number);
    if(!parts.length||parts.some(x=>!Number.isFinite(x)||x<0))return 0;
    return parts.reduce((acc,n)=>acc*60+n,0);
  }
  function formatClock(seconds){
    const n=Math.max(0,Math.floor(Number(seconds)||0));
    return Math.floor(n/60)+':'+String(n%60).padStart(2,'0');
  }
  function voiceRecord(key){
    try{
      if(typeof _voiceMessages!=='undefined'&&_voiceMessages)
        return _voiceMessages[String(key)]||null;
    }catch(e){}
    return null;
  }
  function syncProgress(){
    const now=performance.now();
    document.querySelectorAll('.message.voice-message:not(.p72-local-pending) .voice-message-bubble').forEach(function(bubble){
      const wave=bubble.querySelector('.voice-waveform');
      const label=bubble.querySelector('.voice-time');
      const button=bubble.querySelector('.play-pause-btn');
      if(!wave||!label||!button)return;
      let st=playbackState.get(bubble);
      const record=voiceRecord(bubble.getAttribute('data-voice-msg-id'));
      const audio=record&&record.audioEl;
      if(!st){
        st={total:durationFromLabel(label.textContent),last:false,start:0,offset:0,
            fraction:0,completedAt:0};
        playbackState.set(bubble,st);
      }
      if(record && Number(record.duration)>0 && !st.total)
        st.total=Number(record.duration);
      const actualDuration=audio&&Number.isFinite(audio.duration)&&audio.duration>0
        ? audio.duration : 0;
      if(actualDuration)st.total=actualDuration;
      const total=Math.max(0.1,st.total||1);
      const playing=button.classList.contains('playing')||
        !!(audio&&!audio.paused&&!audio.ended);
      const nativeOverlay=wave.querySelector('.wave-progress-overlay');
      const rawNative=nativeOverlay?parseFloat(nativeOverlay.style.width):NaN;
      const nativeFrac=Number.isFinite(rawNative)?Math.min(1,Math.max(0,rawNative/100)):0;
      if(playing&&!st.last){
        st.offset=(audio&&Number.isFinite(audio.currentTime)&&audio.currentTime>0)
          ? audio.currentTime : nativeFrac*total;
        st.start=now;
        st.completedAt=0;
      }
      let fraction=0;
      let elapsed=0;
      if(playing){
        const clockElapsed=Math.min(total,st.offset+(now-st.start)/1000);
        if(audio&&Number.isFinite(audio.currentTime)&&!audio.paused){
          // Audio element is authoritative when metadata and clock are ready.
          elapsed=Math.min(total,Math.max(0,audio.currentTime));
        }else{
          // Speech-synthesis voice notes have no audio element; elapsed clock
          // and the website's seek-aware overlay jointly track playback.
          elapsed=Math.min(total,Math.max(clockElapsed,nativeFrac*total));
        }
        fraction=Math.min(1,elapsed/total);
        st.fraction=fraction;
      }else if(st.last){
        const ended=!!(audio&&audio.ended)||
          st.fraction>=0.93 || (record&&record.playing===false&&st.fraction>=0.85);
        if(ended){st.completedAt=now;st.fraction=1;}
        else{st.completedAt=0;st.fraction=0;}
      }
      if(!playing){
        fraction=st.completedAt&&now-st.completedAt<850?1:0;
        elapsed=fraction?total:0;
        if(st.completedAt&&now-st.completedAt>=850){
          st.completedAt=0;
          st.fraction=0;
        }
      }
      st.last=playing;
      const bars=wave.querySelectorAll('.wave-bar');
      const playedCount=Math.floor(fraction*bars.length+0.00001);
      for(let i=0;i<bars.length;i++)
        bars[i].classList.toggle('played',i<playedCount);
      let dot=wave.querySelector('.v29-playhead');
      if(!dot){
        dot=document.createElement('span');
        dot.className='v29-playhead';
        dot.setAttribute('aria-hidden','true');
        wave.appendChild(dot);
      }
      dot.style.setProperty('left',Math.min(99,Math.max(1,fraction*100))+'%','important');
      dot.classList.toggle('is-active',playing);
      // Elapsed display increases (0:00, 0:01, 0:02) with playback. Off state
      // retains the recorded total duration, as users expect from voice notes.
      const shown=playing||fraction>0?formatClock(elapsed):formatClock(st.total);
      if(label.textContent!==shown)label.textContent=shown;
      // Respect original seek handling. The native interval changes this
      // value too; our independent bars/dot are not tied to its reset.
    });
  }
  window.__v29VoiceProgressTimer=setInterval(syncProgress,70);
  
  // The parent website only seeks synthesized voice. This APK-only listener
  // additionally seeks a recorded HTMLAudioElement and supports touch dragging.
  function jumpWave(wave,clientX){
    const rect=wave.getBoundingClientRect();
    if(rect.width<=0)return;
    const pct=Math.max(0,Math.min(1,(clientX-rect.left)/rect.width));
    const bubble=wave.closest('.voice-message-bubble');
    if(!bubble)return;
    const key=String(wave.getAttribute('data-voice-msg-id')||bubble.getAttribute('data-voice-msg-id')||'');
    const rec=voiceRecord(key);
    if(!rec)return;
    let state=playbackState.get(bubble);
    if(!state){
      const t=bubble.querySelector('.voice-time');
      state={total:durationFromLabel(t?t.textContent:''),last:false,start:0,offset:0,fraction:0,completedAt:0};
      playbackState.set(bubble,state);
    }
    const audio=rec.audioEl;
    const total=audio&&Number.isFinite(audio.duration)&&audio.duration>0?audio.duration:
      Number(rec.duration)>0?Number(rec.duration):Math.max(1,state.total);
    state.total=total;
    state.offset=pct*total;
    state.start=performance.now();
    state.fraction=pct;
    state.last=!!rec.playing;
    const overlay=wave.querySelector('.wave-progress-overlay');
    if(overlay)overlay.style.width=(pct*100)+'%';
    if(audio){
      const setPos=function(){
        try{audio.currentTime=pct*(Number.isFinite(audio.duration)&&audio.duration>0?audio.duration:total);}catch(e){}
      };
      if(audio.readyState>=1)setPos();
      else audio.addEventListener('loadedmetadata',setPos,{once:true});
      if(audio.paused)audio.play().catch(function(){});
    }else if(rec.audioUrl && typeof playRealAudioVoice==='function'){
      const btn=bubble.querySelector('.play-pause-btn');
      if(btn){
        try{
          playRealAudioVoice(btn,key,rec);
          const el=rec.audioEl;
          if(el){
            const setPos=function(){try{el.currentTime=pct*(el.duration||total);}catch(e){}};
            if(el.readyState>=1)setPos();
            else el.addEventListener('loadedmetadata',setPos,{once:true});
          }
        }catch(e){}
      }
    }else if(typeof seekVoiceMessage==='function'){
      try{seekVoiceMessage({clientX:rect.left+pct*rect.width},wave,key);}catch(e){}
    }
    syncProgress();
  }
  function attachSeek(wave){
    if(wave.dataset.v29SeekEnabled)return;
    wave.dataset.v29SeekEnabled='1';
    wave.setAttribute('role','slider');
    wave.setAttribute('aria-label','Voice position');
    wave.setAttribute('tabindex','0');
    let pointer=null;
    wave.addEventListener('pointerdown',function(e){
      if(e.button!==undefined&&e.button!==0)return;
      pointer=e.pointerId;
      try{wave.setPointerCapture(pointer);}catch(ex){}
      e.stopPropagation();e.preventDefault();
    });
    wave.addEventListener('pointermove',function(e){
      if(pointer!==e.pointerId)return;
      const rect=wave.getBoundingClientRect();
      const pct=rect.width?Math.max(0,Math.min(1,(e.clientX-rect.left)/rect.width)):0;
      const bars=wave.querySelectorAll('.wave-bar');
      bars.forEach(function(bar,i){bar.classList.toggle('played',i<Math.floor(pct*bars.length));});
      const dot=wave.querySelector('.v29-playhead');
      if(dot){dot.style.setProperty('left',(pct*100)+'%','important');dot.classList.add('is-active');}
      e.stopPropagation();e.preventDefault();
    });
    wave.addEventListener('pointerup',function(e){
      if(pointer!==e.pointerId)return;
      pointer=null;
      try{wave.releasePointerCapture(e.pointerId);}catch(ex){}
      jumpWave(wave,e.clientX);
      e.stopPropagation();e.preventDefault();
    });
    wave.addEventListener('pointercancel',function(){pointer=null;});
    wave.addEventListener('click',function(e){
      e.preventDefault();e.stopImmediatePropagation();e.stopPropagation();
    },true);
    wave.addEventListener('keydown',function(e){
      if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;
      const bubble=wave.closest('.voice-message-bubble');
      const st=bubble&&playbackState.get(bubble);
      const frac=st?st.fraction:0;
      const pct=Math.max(0,Math.min(1,frac+(e.key==='ArrowRight'?0.05:-0.05)));
      const rect=wave.getBoundingClientRect();
      jumpWave(wave,rect.left+pct*rect.width);
      e.preventDefault();e.stopPropagation();
    });
  }
  // Side padding taps use the existing website selection menu.
  document.addEventListener('click',function(e){
    const t=e.target;
    if(!t || !t.closest)return;
    const msg=t.closest('.message.voice-message');
    if(!msg || msg.classList.contains('deleted') || !msg.dataset.msgId)return;
    if(t.closest('.msg-time,.msg-status,.play-pause-btn,.voice-waveform,.voice-transcript-toggle,.voice-message-transcript,.call-recording-badge,.msg-quoted,.copy-icon-wrapper,.moderation-dot-wrapper,.reaction-badge,button,a,img,video,input'))return;
    if(typeof enterSelectionMode!=='function'||typeof toggleMessageSelection!=='function'||typeof isSelectionMode==='undefined')return;
    e.stopPropagation();
    if(isSelectionMode)toggleMessageSelection(msg,msg.dataset.msgId);
    else enterSelectionMode(msg,msg.dataset.msgId);
  },true);
  function update(){
    document.querySelectorAll('.message.voice-message:not(.p72-local-pending) .voice-bubble-inner').forEach(function(inner){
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


// APK-only: the Main header has one white shortcut to SalaamGPT.
(function(){
 if(!['72virgin.com','www.72virgin.com'].includes(location.hostname)||window.__virginChatShortcut)return;
 window.__virginChatShortcut=true;
 var rootSelector='#chatListPanel .chat-list-header .header-actions';
 var shortcutStyle=document.createElement('style');shortcutStyle.id='p72SingleChatShortcut';
 shortcutStyle.textContent=rootSelector+' .article-header-btn:not([data-p72-ai-shortcut]){display:none!important}'+
   rootSelector+' [data-p72-ai-shortcut]{color:white!important;background:rgba(255,255,255,.1)!important;border-color:transparent!important}';
 (document.head||document.documentElement).appendChild(shortcutStyle);
 function refresh(){
   var root=document.querySelector(rootSelector);if(!root)return;
   var all=Array.from(root.querySelectorAll('button.article-header-btn'));
   var keep=all.find(function(b){return b.hasAttribute('data-p72-ai-shortcut')})||
     all.find(function(b){return /marketplace/i.test((b.title||'')+' '+(b.getAttribute('aria-label')||'')+' '+(b.getAttribute('onclick')||''))})||all[0];
   if(!keep)return;
   all.forEach(function(b){
     if(b!==keep){b.removeAttribute('data-p72-ai-shortcut');b.hidden=true;return;}
     b.hidden=false;b.removeAttribute('onclick');b.type='button';b.title='Open SalaamGPT';
     b.setAttribute('aria-label','Open SalaamGPT');b.setAttribute('data-p72-ai-shortcut','1');
     var i=b.querySelector('i');if(i&&i.className!=='fas fa-comment-dots')i.className='fas fa-comment-dots';
   });
 }
 window.addEventListener('click',function(e){
   if(!e.target.closest||!e.target.closest(rootSelector+' button[data-p72-ai-shortcut]'))return;
   e.preventDefault();e.stopImmediatePropagation();
   window.location.assign('https://chat.72virgin.com/');
 },true);
 refresh();
 var queued=false;
 new MutationObserver(function(){
   if(queued)return;queued=true;requestAnimationFrame(function(){queued=false;refresh();});
 }).observe(document.documentElement,{childList:true,subtree:true});
})();

/* APK-only native Google account chooser. Browser sign-in is unchanged. */
(function(){
  'use strict';
  if(!window.VirginGoogleSignIn || window.__virginNativeGoogleInstalled)return;
  if(!/^(?:72virgin\.com|www\.72virgin\.com|chat\.72virgin\.com)$/i.test(location.hostname))return;
  window.__virginNativeGoogleInstalled=true;
  let activeHandler=null;
  const css=document.createElement('style');
  css.textContent='.google-signin-wrap .g_id_signin{display:none!important}.virgin-native-google-btn{display:inline-flex;align-items:center;justify-content:center;gap:11px;width:300px;max-width:100%;min-height:42px;padding:8px 14px;background:#fff;color:#3c4043;border:1px solid #dadce0;border-radius:22px;font:500 14px Arial,sans-serif;letter-spacing:.15px;cursor:pointer}.virgin-native-google-btn:active{background:#f1f3f4}.virgin-native-google-btn:focus-visible{outline:2px solid #4285f4;outline-offset:2px}.virgin-native-google-btn svg{width:20px;height:20px;flex:none}';
  (document.head||document.documentElement).appendChild(css);
  function error(message) {
    const guest=activeHandler==='handleChatGoogleSignIn';
    const box=document.getElementById(guest?'chatGoogleError':'googleErrorMsg');
    if(box){
      box.textContent=message||'Google sign-in failed. Please try again.';
      if(guest)box.style.display='block';
      else box.classList.add('show');
    }
  }
  window.p72NativeGoogleComplete=function(token){
    const callback=window[activeHandler] || window.handleGoogleSignIn || window.handleChatGoogleSignIn;
    activeHandler=null;
    if(typeof callback==='function' && typeof token==='string' && token.length>100){
      callback({credential:token});
    } else {error('Google sign-in could not finish. Please try again.');}
  };
  window.p72NativeGoogleError=function(message){error(message);activeHandler=null;};
  function decorate(){
    document.querySelectorAll('.google-signin-wrap').forEach(function(wrap){
      if(wrap.querySelector('.virgin-native-google-btn'))return;
      const original=wrap.querySelector('.g_id_signin');
      if(!original)return;
      const button=document.createElement('button');
      button.type='button';
      button.className='virgin-native-google-btn';
      button.setAttribute('aria-label','Sign in with Google');
      button.innerHTML='<svg viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/><path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.25 5.48-4.77 7.18l7.73 6C44.42 38.01 46.98 31.82 46.98 24.55z"/><path fill="#FBBC05" d="M10.53 28.59A14.4 14.4 0 0 1 9.75 24c0-1.59.27-3.12.76-4.59l-7.98-6.19A23.88 23.88 0 0 0 0 24c0 3.87.93 7.51 2.56 10.78l7.97-6.19z"/><path fill="#34A853" d="M24 48c6.48 0 11.92-2.13 15.9-5.8l-7.73-6c-2.14 1.44-4.89 2.3-8.17 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.97 6.19C6.51 42.62 14.62 48 24 48z"/></svg><span>Sign in with Google</span>';
      button.addEventListener('click',function(event){
        event.preventDefault();
        activeHandler=(wrap.closest('#guestOverlay,.guest-overlay')||typeof window.handleGoogleSignIn!=='function')?'handleChatGoogleSignIn':'handleGoogleSignIn';
        try{window.VirginGoogleSignIn.start();}
        catch(e){error('Google account picker unavailable. Please try again.');}
      });
      original.parentNode.insertBefore(button,original);
    });
  }
  decorate();
  const observer=new MutationObserver(decorate);
  observer.observe(document.documentElement,{childList:true,subtree:true});
})();

