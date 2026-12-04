(function(){
 'use strict';
 if(window.top!==window||!/^https:\/\/(?:www\.)?72virgin\.com$/.test(location.origin)||
    !/^(?:\/|\/feed\/?)$/.test(location.pathname))return false;
 const feed=document.getElementById('feedContainer');
 if(!feed||(!feed.classList.contains('active')&&!document.body?.classList.contains('feed-mode')))return false;
 const eligible=['mobileFollowOverlayFeed','feedModalOverlay','editPostModalOverlay']
   .map(id=>feed.querySelector('#'+id))
   .filter(el=>el?.classList.contains('active')&&el.getClientRects().length&&getComputedStyle(el).visibility!=='hidden');
 if(!eligible.length)return false;
 eligible.sort((a,b)=>(Number(getComputedStyle(b).zIndex)||0)-(Number(getComputedStyle(a).zIndex)||0)||
    (a.compareDocumentPosition(b)&Node.DOCUMENT_POSITION_FOLLOWING?1:-1));
 const overlay=eligible[0];
 const focused=document.activeElement;
 if(focused&&overlay.contains(focused))focused.blur();
 if(overlay.id==='feedModalOverlay'){
   // The stock close clears the text, selected files and previews. Android
   // Back only hides: ongoing POST keeps its exact site-owned lifecycle.
   overlay.classList.remove('active');
   const video=overlay.querySelector('#feedPreviewVideoModal');
   if(video&&!video.paused)video.pause();
 }else if(overlay.id==='editPostModalOverlay'&&typeof window.closeEditPostModal==='function')window.closeEditPostModal();
 else if(overlay.id==='mobileFollowOverlayFeed'&&typeof window.closeMobileFollowFeed==='function')window.closeMobileFollowFeed();
 else overlay.classList.remove('active');
 if(overlay.classList.contains('active'))return false;
 document.body.style.overflow=eligible.length>1?'hidden':'';
 return true;
})()
