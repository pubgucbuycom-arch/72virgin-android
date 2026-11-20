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
  grid-template-columns:37px 26px minmax(0,1fr) auto!important;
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
  grid-row:1!important;
  width:25px!important;
  height:25px!important;
  min-width:25px!important;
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
  width:2px!important;
  min-width:2px!important;
  max-height:21px!important;
  border-radius:2px!important;
  background:var(--text-secondary,#929aa1)!important;
}
.message.voice-message .voice-waveform .wave-bar.played{
  background:var(--focus-border,#20b2aa)!important;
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