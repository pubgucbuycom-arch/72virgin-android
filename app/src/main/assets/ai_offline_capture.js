/* Evaluated only in the live SalaamGPT WebView. Returns JSON, never writes storage. */
(function () {
  'use strict';
  try {
    var origin = 'https://chat.72virgin.com';
    if (location.origin !== origin || !document.body || !document.getElementById('cgHeader') ||
        !document.getElementById('cgFull') || !document.getElementById('chatContainer') ||
        !document.getElementById('sidebarContent') || document.querySelector('.guest-shell,#guestSidebarToggle')) return '';
    var paths = {
      'Settings':'/settings','Account':'/settings/account','Security and login':'/settings/security',
      'Usage':'/settings/usage','Billing':'/settings/billing','Subscription':'/settings/billing',
      'General':'/settings/general','Appearance':'/settings/appearance','Voice':'/settings/voice',
      'Personalization':'/settings/personalization','Keyboard':'/settings/keyboard',
      'Data controls':'/settings/data-controls','Profile':'/profile','Edit profile':'/profile/edit',
      'Notebook':'/notebook','Groups':'/groups','Group chat':'/groups','Generate images':'/image'
    };
    function route(v) {
      if (!v || v.length > 240) return '';
      try {
        var u = new URL(v, origin + '/');
        if (u.origin !== origin || u.username || u.password || u.hash) return '';
        var p = u.pathname.replace(/\/+$/, '') || '/';
        if (p === '/image') {
          var id = u.searchParams.get('id');
          return id && /^[a-zA-Z0-9_-]{1,128}$/.test(id) && u.search === '?id=' + id ? p + '?id=' + id : !u.search ? p : '';
        }
        if (u.search) return '';
        return /^(\/|\/temporary|\/groups|\/(?:c|groups)\/[a-zA-Z0-9_-]{1,128}|\/settings(?:\/(?:account|security|usage|billing|general|appearance|voice|personalization|keyboard|data-controls))?|\/profile(?:\/edit)?)$/.test(p) ? p : '';
      } catch (_) { return ''; }
    }
    var current = route(location.pathname + location.search);
    if (!current) return '';
    var temp = current === '/temporary' || (typeof isTemporary !== 'undefined' && isTemporary === true);
    var groupPage = /^\/groups(?:\/|$)/.test(current);
    var hasLiveGroup = typeof cgGroupId !== 'undefined' && !!cgGroupId;
    var groupSettings = hasLiveGroup && /^\/(?:settings|profile)(?:\/|$)/.test(current);
    if (groupPage && !temp) {
      if (!hasLiveGroup || (current === '/groups' ? cgGroupId !== 'draft' :
          current !== '/groups/' + cgGroupId || typeof cgGroupReady === 'undefined' || !cgGroupReady) ||
          (typeof cgGroupAnimations !== 'undefined' && cgGroupAnimations.size)) return '';
    }
    if (hasLiveGroup && !groupPage && !groupSettings && !temp) return '';
    var loading = (typeof cgInitialLoading !== 'undefined' && cgInitialLoading === true) ||
      (typeof isGeneratingResponse !== 'undefined' && isGeneratingResponse === true) ||
      (typeof cgGroupBusy !== 'undefined' && cgGroupBusy === true) ||
      (typeof cgGroupId !== 'undefined' && /^\/groups\/.+/.test(current) && current !== '/groups/' + cgGroupId);
    var conversation = document.getElementById('chatContainer');
    var aiMainComposer = current === '/' || /^\/c\//.test(current);
    var composerInput = aiMainComposer && document.getElementById('userInput');
    var composerButton = aiMainComposer && document.getElementById('sendBtn');
    var composerRow = composerInput && composerInput.closest('.input-row');
    var normalizeComposer = !!(composerButton && composerRow &&
      (composerButton.getAttribute('data-p72-mode') !== 'call' || !composerButton.querySelector('svg')));

    if (!temp && (loading || (typeof typingInterval !== 'undefined' && typingInterval !== null) ||
        conversation.querySelector('[data-p72-background-text],[data-p72-background-image],.typing-cursor,.typing-indicator') ||
        document.documentElement.matches('.cg-restoring-chat,.p72SideBoot,.p72-browser-keyboard') ||
        document.getElementById('mainContainer')?.matches('.p72-call-active,.cg-dictating'))) return '';
    if (current.startsWith('/settings') && document.getElementById('cgFull').hidden) return '';
    var dark = document.body.classList.contains('dark') || document.documentElement.classList.contains('dark');
    /* Font Awesome Free 6.4.0 icon outlines by Fonticons, Inc., CC BY 4.0 (fontawesome.com); rendered as inline SVG. */
    var icons = {"arrow-left":[448,512,["M9.4 233.4c-12.5 12.5-12.5 32.8 0 45.3l160 160c12.5 12.5 32.8 12.5 45.3 0s12.5-32.8 0-45.3L109.2 288 416 288c17.7 0 32-14.3 32-32s-14.3-32-32-32l-306.7 0L214.6 118.6c12.5-12.5 12.5-32.8 0-45.3s-32.8-12.5-45.3 0l-160 160z"]],"check":[448,512,["M438.6 105.4c12.5 12.5 12.5 32.8 0 45.3l-256 256c-12.5 12.5-32.8 12.5-45.3 0l-128-128c-12.5-12.5-12.5-32.8 0-45.3s32.8-12.5 45.3 0L160 338.7 393.4 105.4c12.5-12.5 32.8-12.5 45.3 0z"]],"check-circle":[512,512,["M256 512A256 256 0 1 0 256 0a256 256 0 1 0 0 512zM369 209L241 337c-9.4 9.4-24.6 9.4-33.9 0l-64-64c-9.4-9.4-9.4-24.6 0-33.9s24.6-9.4 33.9 0l47 47L335 175c9.4-9.4 24.6-9.4 33.9 0s9.4 24.6 0 33.9z"]],"chevron-left":[320,512,["M9.4 233.4c-12.5 12.5-12.5 32.8 0 45.3l192 192c12.5 12.5 32.8 12.5 45.3 0s12.5-32.8 0-45.3L77.3 256 246.6 86.6c12.5-12.5 12.5-32.8 0-45.3s-32.8-12.5-45.3 0l-192 192z"]],"cog":[512,512,["M495.9 166.6c3.2 8.7 .5 18.4-6.4 24.6l-43.3 39.4c1.1 8.3 1.7 16.8 1.7 25.4s-.6 17.1-1.7 25.4l43.3 39.4c6.9 6.2 9.6 15.9 6.4 24.6c-4.4 11.9-9.7 23.3-15.8 34.3l-4.7 8.1c-6.6 11-14 21.4-22.1 31.2c-5.9 7.2-15.7 9.6-24.5 6.8l-55.7-17.7c-13.4 10.3-28.2 18.9-44 25.4l-12.5 57.1c-2 9.1-9 16.3-18.2 17.8c-13.8 2.3-28 3.5-42.5 3.5s-28.7-1.2-42.5-3.5c-9.2-1.5-16.2-8.7-18.2-17.8l-12.5-57.1c-15.8-6.5-30.6-15.1-44-25.4L83.1 425.9c-8.8 2.8-18.6 .3-24.5-6.8c-8.1-9.8-15.5-20.2-22.1-31.2l-4.7-8.1c-6.1-11-11.4-22.4-15.8-34.3c-3.2-8.7-.5-18.4 6.4-24.6l43.3-39.4C64.6 273.1 64 264.6 64 256s.6-17.1 1.7-25.4L22.4 191.2c-6.9-6.2-9.6-15.9-6.4-24.6c4.4-11.9 9.7-23.3 15.8-34.3l4.7-8.1c6.6-11 14-21.4 22.1-31.2c5.9-7.2 15.7-9.6 24.5-6.8l55.7 17.7c13.4-10.3 28.2-18.9 44-25.4l12.5-57.1c2-9.1 9-16.3 18.2-17.8C227.3 1.2 241.5 0 256 0s28.7 1.2 42.5 3.5c9.2 1.5 16.2 8.7 18.2 17.8l12.5 57.1c15.8 6.5 30.6 15.1 44 25.4l55.7-17.7c8.8-2.8 18.6-.3 24.5 6.8c8.1 9.8 15.5 20.2 22.1 31.2l4.7 8.1c6.1 11 11.4 22.4 15.8 34.3zM256 336a80 80 0 1 0 0-160 80 80 0 1 0 0 160z"]],"home":[576,512,["M575.8 255.5c0 18-15 32.1-32 32.1h-32l.7 160.2c0 2.7-.2 5.4-.5 8.1V472c0 22.1-17.9 40-40 40H456c-1.1 0-2.2 0-3.3-.1c-1.4 .1-2.8 .1-4.2 .1H416 392c-22.1 0-40-17.9-40-40V448 384c0-17.7-14.3-32-32-32H256c-17.7 0-32 14.3-32 32v64 24c0 22.1-17.9 40-40 40H160 128.1c-1.5 0-3-.1-4.5-.2c-1.2 .1-2.4 .2-3.6 .2H104c-22.1 0-40-17.9-40-40V360c0-.9 0-1.9 .1-2.8V287.6H32c-18 0-32-14-32-32.1c0-9 3-17 10-24L266.4 8c7-7 15-8 22-8s15 2 21 7L564.8 231.5c8 7 12 15 11 24z"]],"image":[512,512,["M0 96C0 60.7 28.7 32 64 32H448c35.3 0 64 28.7 64 64V416c0 35.3-28.7 64-64 64H64c-35.3 0-64-28.7-64-64V96zM323.8 202.5c-4.5-6.6-11.9-10.5-19.8-10.5s-15.4 3.9-19.8 10.5l-87 127.6L170.7 297c-4.6-5.7-11.5-9-18.7-9s-14.2 3.3-18.7 9l-64 80c-5.8 7.2-6.9 17.1-2.9 25.4s12.4 13.6 21.6 13.6h96 32H424c8.9 0 17.1-4.9 21.2-12.8s3.6-17.4-1.4-24.7l-120-176zM112 192a48 48 0 1 0 0-96 48 48 0 1 0 0 96z"]],"microphone":[384,512,["M192 0C139 0 96 43 96 96V256c0 53 43 96 96 96s96-43 96-96V96c0-53-43-96-96-96zM64 216c0-13.3-10.7-24-24-24s-24 10.7-24 24v40c0 89.1 66.2 162.7 152 174.4V464H120c-13.3 0-24 10.7-24 24s10.7 24 24 24h72 72c13.3 0 24-10.7 24-24s-10.7-24-24-24H216V430.4c85.8-11.7 152-85.3 152-174.4V216c0-13.3-10.7-24-24-24s-24 10.7-24 24v40c0 70.7-57.3 128-128 128s-128-57.3-128-128V216z"]],"paper-plane":[512,512,["M498.1 5.6c10.1 7 15.4 19.1 13.5 31.2l-64 416c-1.5 9.7-7.4 18.2-16 23s-18.9 5.4-28 1.6L284 427.7l-68.5 74.1c-8.9 9.7-22.9 12.9-35.2 8.1S160 493.2 160 480V396.4c0-4 1.5-7.8 4.2-10.7L331.8 202.8c5.8-6.3 5.6-16-.4-22s-15.7-6.4-22-.7L106 360.8 17.7 316.6C7.1 311.3 .3 300.7 0 288.9s5.9-22.8 16.1-28.7l448-256c10.7-6.1 23.9-5.5 34 1.4z"]],"paperclip":[448,512,["M364.2 83.8c-24.4-24.4-64-24.4-88.4 0l-184 184c-42.1 42.1-42.1 110.3 0 152.4s110.3 42.1 152.4 0l152-152c10.9-10.9 28.7-10.9 39.6 0s10.9 28.7 0 39.6l-152 152c-64 64-167.6 64-231.6 0s-64-167.6 0-231.6l184-184c46.3-46.3 121.3-46.3 167.6 0s46.3 121.3 0 167.6l-176 176c-28.6 28.6-75 28.6-103.6 0s-28.6-75 0-103.6l144-144c10.9-10.9 28.7-10.9 39.6 0s10.9 28.7 0 39.6l-144 144c-6.7 6.7-6.7 17.7 0 24.4s17.7 6.7 24.4 0l176-176c24.4-24.4 24.4-64 0-88.4z"]],"plus":[448,512,["M256 80c0-17.7-14.3-32-32-32s-32 14.3-32 32V224H48c-17.7 0-32 14.3-32 32s14.3 32 32 32H192V432c0 17.7 14.3 32 32 32s32-14.3 32-32V288H400c17.7 0 32-14.3 32-32s-14.3-32-32-32H256V80z"]],"robot":[640,512,["M320 0c17.7 0 32 14.3 32 32V96H472c39.8 0 72 32.2 72 72V440c0 39.8-32.2 72-72 72H168c-39.8 0-72-32.2-72-72V168c0-39.8 32.2-72 72-72H288V32c0-17.7 14.3-32 32-32zM208 384c-8.8 0-16 7.2-16 16s7.2 16 16 16h32c8.8 0 16-7.2 16-16s-7.2-16-16-16H208zm96 0c-8.8 0-16 7.2-16 16s7.2 16 16 16h32c8.8 0 16-7.2 16-16s-7.2-16-16-16H304zm96 0c-8.8 0-16 7.2-16 16s7.2 16 16 16h32c8.8 0 16-7.2 16-16s-7.2-16-16-16H400zM264 256a40 40 0 1 0 -80 0 40 40 0 1 0 80 0zm152 40a40 40 0 1 0 0-80 40 40 0 1 0 0 80zM48 224H64V416H48c-26.5 0-48-21.5-48-48V272c0-26.5 21.5-48 48-48zm544 0c26.5 0 48 21.5 48 48v96c0 26.5-21.5 48-48 48H576V224h16z"]],"sign-out-alt":[512,512,["M377.9 105.9L500.7 228.7c7.2 7.2 11.3 17.1 11.3 27.3s-4.1 20.1-11.3 27.3L377.9 406.1c-6.4 6.4-15 9.9-24 9.9c-18.7 0-33.9-15.2-33.9-33.9l0-62.1-128 0c-17.7 0-32-14.3-32-32l0-64c0-17.7 14.3-32 32-32l128 0 0-62.1c0-18.7 15.2-33.9 33.9-33.9c9 0 17.6 3.6 24 9.9zM160 96L96 96c-17.7 0-32 14.3-32 32l0 256c0 17.7 14.3 32 32 32l64 0c17.7 0 32 14.3 32 32s-14.3 32-32 32l-64 0c-53 0-96-43-96-96L0 128C0 75 43 32 96 32l64 0c17.7 0 32 14.3 32 32s-14.3 32-32 32z"]],"times":[384,512,["M342.6 150.6c12.5-12.5 12.5-32.8 0-45.3s-32.8-12.5-45.3 0L192 210.7 86.6 105.4c-12.5-12.5-32.8-12.5-45.3 0s-12.5 32.8 0 45.3L146.7 256 41.4 361.4c-12.5 12.5-12.5 32.8 0 45.3s32.8 12.5 45.3 0L192 301.3 297.4 406.6c12.5 12.5 32.8 12.5 45.3 0s12.5-32.8 0-45.3L237.3 256 342.6 150.6z"]],"user":[448,512,["M224 256A128 128 0 1 0 224 0a128 128 0 1 0 0 256zm-45.7 48C79.8 304 0 383.8 0 482.3C0 498.7 13.3 512 29.7 512H418.3c16.4 0 29.7-13.3 29.7-29.7C448 383.8 368.2 304 269.7 304H178.3z"]],"user-circle":[512,512,["M399 384.2C376.9 345.8 335.4 320 288 320H224c-47.4 0-88.9 25.8-111 64.2c35.2 39.2 86.2 63.8 143 63.8s107.8-24.7 143-63.8zM0 256a256 256 0 1 1 512 0A256 256 0 1 1 0 256zm256 16a72 72 0 1 0 0-144 72 72 0 1 0 0 144z"]],"users":[640,512,["M144 0a80 80 0 1 1 0 160A80 80 0 1 1 144 0zM512 0a80 80 0 1 1 0 160A80 80 0 1 1 512 0zM0 298.7C0 239.8 47.8 192 106.7 192h42.7c15.9 0 31 3.5 44.6 9.7c-1.3 7.2-1.9 14.7-1.9 22.3c0 38.2 16.8 72.5 43.3 96c-.2 0-.4 0-.7 0H21.3C9.6 320 0 310.4 0 298.7zM405.3 320c-.2 0-.4 0-.7 0c26.6-23.5 43.3-57.8 43.3-96c0-7.6-.7-15-1.9-22.3c13.6-6.3 28.7-9.7 44.6-9.7h42.7C592.2 192 640 239.8 640 298.7c0 11.8-9.6 21.3-21.3 21.3H405.3zM224 224a96 96 0 1 1 192 0 96 96 0 1 1 -192 0zM128 485.3C128 411.7 187.7 352 261.3 352H378.7C452.3 352 512 411.7 512 485.3c0 14.7-11.9 26.7-26.7 26.7H154.7c-14.7 0-26.7-11.9-26.7-26.7z"]],"video":[576,512,["M0 128C0 92.7 28.7 64 64 64H320c35.3 0 64 28.7 64 64V384c0 35.3-28.7 64-64 64H64c-35.3 0-64-28.7-64-64V128zM559.1 99.8c10.4 5.6 16.9 16.4 16.9 28.2V384c0 11.8-6.5 22.6-16.9 28.2s-23 5-32.9-1.6l-96-64L416 337.1V320 192 174.9l14.2-9.5 96-64c9.8-6.5 22.4-7.2 32.9-1.6z"]],"comments":[640,512,["M208 352c114.9 0 208-78.8 208-176S322.9 0 208 0S0 78.8 0 176c0 38.6 14.7 74.3 39.6 103.4c-3.5 9.4-8.7 17.7-14.2 24.7c-4.8 6.2-9.7 11-13.3 14.3c-1.8 1.6-3.3 2.9-4.3 3.7c-.5 .4-.9 .7-1.1 .8l-.2 .2 0 0 0 0C1 327.2-1.4 334.4 .8 340.9S9.1 352 16 352c21.8 0 43.8-5.6 62.1-12.5c9.2-3.5 17.8-7.4 25.3-11.4C134.1 343.3 169.8 352 208 352zM448 176c0 112.3-99.1 196.9-216.5 207C255.8 457.4 336.4 512 432 512c38.2 0 73.9-8.7 104.7-23.9c7.5 4 16 7.9 25.2 11.4c18.3 6.9 40.3 12.5 62.1 12.5c6.9 0 13.1-4.5 15.2-11.1c2.1-6.6-.2-13.8-5.8-17.9l0 0 0 0-.2-.2c-.2-.2-.6-.4-1.1-.8c-1-.8-2.5-2-4.3-3.7c-3.6-3.3-8.5-8.1-13.3-14.3c-5.5-7-10.7-15.4-14.2-24.7c24.9-29 39.6-64.7 39.6-103.4c0-92.8-84.9-168.9-192.6-175.5c.4 5.1 .6 10.3 .6 15.5z"]],"lightbulb":[384,512,["M272 384c9.6-31.9 29.5-59.1 49.2-86.2l0 0c5.2-7.1 10.4-14.2 15.4-21.4c19.8-28.5 31.4-63 31.4-100.3C368 78.8 289.2 0 192 0S16 78.8 16 176c0 37.3 11.6 71.9 31.4 100.3c5 7.2 10.2 14.3 15.4 21.4l0 0c19.8 27.1 39.7 54.4 49.2 86.2H272zM192 512c44.2 0 80-35.8 80-80V416H112v16c0 44.2 35.8 80 80 80zM112 176c0 8.8-7.2 16-16 16s-16-7.2-16-16c0-61.9 50.1-112 112-112c8.8 0 16 7.2 16 16s-7.2 16-16 16c-44.2 0-80 35.8-80 80z"]],"lock":[448,512,["M144 144v48H304V144c0-44.2-35.8-80-80-80s-80 35.8-80 80zM80 192V144C80 64.5 144.5 0 224 0s144 64.5 144 144v48h16c35.3 0 64 28.7 64 64V448c0 35.3-28.7 64-64 64H64c-35.3 0-64-28.7-64-64V256c0-35.3 28.7-64 64-64H80z"]],"star":[576,512,["M316.9 18C311.6 7 300.4 0 288.1 0s-23.4 7-28.8 18L195 150.3 51.4 171.5c-12 1.8-22 10.2-25.7 21.7s-.7 24.2 7.9 32.7L137.8 329 113.2 474.7c-2 12 3 24.2 12.9 31.3s23 8 33.8 2.3l128.3-68.5 128.3 68.5c10.8 5.7 23.9 4.9 33.8-2.3s14.9-19.3 12.9-31.3L438.5 329 542.7 225.9c8.6-8.5 11.7-21.2 7.9-32.7s-13.7-19.9-25.7-21.7L381.2 150.3 316.9 18z"]],"microphone-alt":[384,512,["M96 96V256c0 53 43 96 96 96s96-43 96-96H208c-8.8 0-16-7.2-16-16s7.2-16 16-16h80V192H208c-8.8 0-16-7.2-16-16s7.2-16 16-16h80V128H208c-8.8 0-16-7.2-16-16s7.2-16 16-16h80c0-53-43-96-96-96S96 43 96 96zM320 240v16c0 70.7-57.3 128-128 128s-128-57.3-128-128V216c0-13.3-10.7-24-24-24s-24 10.7-24 24v40c0 89.1 66.2 162.7 152 174.4V464H120c-13.3 0-24 10.7-24 24s10.7 24 24 24h72 72c13.3 0 24-10.7 24-24s-10.7-24-24-24H216V430.4c85.8-11.7 152-85.3 152-174.4V216c0-13.3-10.7-24-24-24s-24 10.7-24 24v24z"]],"chart-bar":[512,512,["M32 32c17.7 0 32 14.3 32 32V400c0 8.8 7.2 16 16 16H480c17.7 0 32 14.3 32 32s-14.3 32-32 32H80c-44.2 0-80-35.8-80-80V64C0 46.3 14.3 32 32 32zm96 96c0-17.7 14.3-32 32-32l192 0c17.7 0 32 14.3 32 32s-14.3 32-32 32l-192 0c-17.7 0-32-14.3-32-32zm32 64H288c17.7 0 32 14.3 32 32s-14.3 32-32 32H160c-17.7 0-32-14.3-32-32s14.3-32 32-32zm0 96H416c17.7 0 32 14.3 32 32s-14.3 32-32 32H160c-17.7 0-32-14.3-32-32s14.3-32 32-32z"]],"shield-alt":[512,512,["M256 0c4.6 0 9.2 1 13.4 2.9L457.7 82.8c22 9.3 38.4 31 38.3 57.2c-.5 99.2-41.3 280.7-213.6 363.2c-16.7 8-36.1 8-52.8 0C57.3 420.7 16.5 239.2 16 140c-.1-26.2 16.3-47.9 38.3-57.2L242.7 2.9C246.8 1 251.4 0 256 0zm0 66.8V444.8C394 378 431.1 230.1 432 141.4L256 66.8l0 0z"]],"question-circle":[512,512,["M256 512A256 256 0 1 0 256 0a256 256 0 1 0 0 512zM169.8 165.3c7.9-22.3 29.1-37.3 52.8-37.3h58.3c34.9 0 63.1 28.3 63.1 63.1c0 22.6-12.1 43.5-31.7 54.8L280 264.4c-.2 13-10.9 23.6-24 23.6c-13.3 0-24-10.7-24-24V250.5c0-8.6 4.6-16.5 12.1-20.8l44.3-25.4c4.7-2.7 7.6-7.7 7.6-13.1c0-8.4-6.8-15.1-15.1-15.1H222.6c-3.4 0-6.4 2.1-7.5 5.3l-.4 1.2c-4.4 12.5-18.2 19-30.6 14.6s-19-18.2-14.6-30.6l.4-1.2zM224 352a32 32 0 1 1 64 0 32 32 0 1 1 -64 0z"]],"pen":[512,512,["M362.7 19.3L314.3 67.7 444.3 197.7l48.4-48.4c25-25 25-65.5 0-90.5L453.3 19.3c-25-25-65.5-25-90.5 0zm-71 71L58.6 323.5c-10.4 10.4-18 23.3-22.2 37.4L1 481.2C-1.5 489.7 .8 498.8 7 505s15.3 8.5 23.7 6.1l120.3-35.4c14.1-4.2 27-11.8 37.4-22.2L421.7 220.3 291.7 90.3z"]],"envelope":[512,512,["M48 64C21.5 64 0 85.5 0 112c0 15.1 7.1 29.3 19.2 38.4L236.8 313.6c11.4 8.5 27 8.5 38.4 0L492.8 150.4c12.1-9.1 19.2-23.3 19.2-38.4c0-26.5-21.5-48-48-48H48zM0 176V384c0 35.3 28.7 64 64 64H448c35.3 0 64-28.7 64-64V176L294.4 339.2c-22.8 17.1-54 17.1-76.8 0L0 176z"]],"info-circle":[512,512,["M256 512A256 256 0 1 0 256 0a256 256 0 1 0 0 512zM216 336h24V272H216c-13.3 0-24-10.7-24-24s10.7-24 24-24h48c13.3 0 24 10.7 24 24v88h8c13.3 0 24 10.7 24 24s-10.7 24-24 24H216c-13.3 0-24-10.7-24-24s10.7-24 24-24zm40-208a32 32 0 1 1 0 64 32 32 0 1 1 0-64z"]],"clock":[512,512,["M256 0a256 256 0 1 1 0 512A256 256 0 1 1 256 0zM232 120V256c0 8 4 15.5 10.7 20l96 64c11 7.4 25.9 4.4 33.3-6.7s4.4-25.9-6.7-33.3L280 243.2V120c0-13.3-10.7-24-24-24s-24 10.7-24 24z"]],"keyboard":[576,512,["M64 64C28.7 64 0 92.7 0 128V384c0 35.3 28.7 64 64 64H512c35.3 0 64-28.7 64-64V128c0-35.3-28.7-64-64-64H64zm16 64h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H80c-8.8 0-16-7.2-16-16V144c0-8.8 7.2-16 16-16zM64 240c0-8.8 7.2-16 16-16h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H80c-8.8 0-16-7.2-16-16V240zm16 80h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H80c-8.8 0-16-7.2-16-16V336c0-8.8 7.2-16 16-16zm80-176c0-8.8 7.2-16 16-16h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H176c-8.8 0-16-7.2-16-16V144zm16 80h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H176c-8.8 0-16-7.2-16-16V240c0-8.8 7.2-16 16-16zM160 336c0-8.8 7.2-16 16-16H400c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H176c-8.8 0-16-7.2-16-16V336zM272 128h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H272c-8.8 0-16-7.2-16-16V144c0-8.8 7.2-16 16-16zM256 240c0-8.8 7.2-16 16-16h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H272c-8.8 0-16-7.2-16-16V240zM368 128h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H368c-8.8 0-16-7.2-16-16V144c0-8.8 7.2-16 16-16zM352 240c0-8.8 7.2-16 16-16h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H368c-8.8 0-16-7.2-16-16V240zM464 128h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H464c-8.8 0-16-7.2-16-16V144c0-8.8 7.2-16 16-16zM448 240c0-8.8 7.2-16 16-16h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H464c-8.8 0-16-7.2-16-16V240zm16 80h32c8.8 0 16 7.2 16 16v32c0 8.8-7.2 16-16 16H464c-8.8 0-16-7.2-16-16V336c0-8.8 7.2-16 16-16z"]],"sliders-h":[512,512,["M0 416c0 17.7 14.3 32 32 32l54.7 0c12.3 28.3 40.5 48 73.3 48s61-19.7 73.3-48L480 448c17.7 0 32-14.3 32-32s-14.3-32-32-32l-246.7 0c-12.3-28.3-40.5-48-73.3-48s-61 19.7-73.3 48L32 384c-17.7 0-32 14.3-32 32zm128 0a32 32 0 1 1 64 0 32 32 0 1 1 -64 0zM320 256a32 32 0 1 1 64 0 32 32 0 1 1 -64 0zm32-80c-32.8 0-61 19.7-73.3 48L32 224c-17.7 0-32 14.3-32 32s14.3 32 32 32l246.7 0c12.3 28.3 40.5 48 73.3 48s61-19.7 73.3-48l54.7 0c17.7 0 32-14.3 32-32s-14.3-32-32-32l-54.7 0c-12.3-28.3-40.5-48-73.3-48zM192 128a32 32 0 1 1 0-64 32 32 0 1 1 0 64zm73.3-64C253 35.7 224.8 16 192 16s-61 19.7-73.3 48L32 64C14.3 64 0 78.3 0 96s14.3 32 32 32l86.7 0c12.3 28.3 40.5 48 73.3 48s61-19.7 73.3-48L480 128c17.7 0 32-14.3 32-32s-14.3-32-32-32L265.3 64z"]],"download":[512,512,["M288 32c0-17.7-14.3-32-32-32s-32 14.3-32 32V274.7l-73.4-73.4c-12.5-12.5-32.8-12.5-45.3 0s-12.5 32.8 0 45.3l128 128c12.5 12.5 32.8 12.5 45.3 0l128-128c12.5-12.5 12.5-32.8 0-45.3s-32.8-12.5-45.3 0L288 274.7V32zM64 352c-35.3 0-64 28.7-64 64v32c0 35.3 28.7 64 64 64H448c35.3 0 64-28.7 64-64V416c0-35.3-28.7-64-64-64H346.5l-45.3 45.3c-25 25-65.5 25-90.5 0L165.5 352H64zm368 56a24 24 0 1 1 0 48 24 24 0 1 1 0-48z"]],"link":[640,512,["M579.8 267.7c56.5-56.5 56.5-148 0-204.5c-50-50-128.8-56.5-186.3-15.4l-1.6 1.1c-14.4 10.3-17.7 30.3-7.4 44.6s30.3 17.7 44.6 7.4l1.6-1.1c32.1-22.9 76-19.3 103.8 8.6c31.5 31.5 31.5 82.5 0 114L422.3 334.8c-31.5 31.5-82.5 31.5-114 0c-27.9-27.9-31.5-71.8-8.6-103.8l1.1-1.6c10.3-14.4 6.9-34.4-7.4-44.6s-34.4-6.9-44.6 7.4l-1.1 1.6C206.5 251.2 213 330 263 380c56.5 56.5 148 56.5 204.5 0L579.8 267.7zM60.2 244.3c-56.5 56.5-56.5 148 0 204.5c50 50 128.8 56.5 186.3 15.4l1.6-1.1c14.4-10.3 17.7-30.3 7.4-44.6s-30.3-17.7-44.6-7.4l-1.6 1.1c-32.1 22.9-76 19.3-103.8-8.6C74 372 74 321 105.5 289.5L217.7 177.2c31.5-31.5 82.5-31.5 114 0c27.9 27.9 31.5 71.8 8.6 103.9l-1.1 1.6c-10.3 14.4-6.9 34.4 7.4 44.6s34.4 6.9 44.6-7.4l1.1-1.6C433.5 260.8 427 182 377 132c-56.5-56.5-148-56.5-204.5 0L60.2 244.3z"]],"arrow-up":[384,512,["M214.6 41.4c-12.5-12.5-32.8-12.5-45.3 0l-160 160c-12.5 12.5-12.5 32.8 0 45.3s32.8 12.5 45.3 0L160 141.2V448c0 17.7 14.3 32 32 32s32-14.3 32-32V141.2L329.4 246.6c12.5 12.5 32.8 12.5 45.3 0s12.5-32.8 0-45.3l-160-160z"]],"adjust":[512,512,["M448 256c0-106-86-192-192-192V448c106 0 192-86 192-192zM0 256a256 256 0 1 1 512 0A256 256 0 1 1 0 256z"]],"book-quran":[448,512,["M352 0c53 0 96 43 96 96V416c0 53-43 96-96 96H64 32c-17.7 0-32-14.3-32-32s14.3-32 32-32V384c-17.7 0-32-14.3-32-32V32C0 14.3 14.3 0 32 0H64 352zm0 384H96v64H352c17.7 0 32-14.3 32-32s-14.3-32-32-32zM274.1 150.2l-8.9 21.4-23.1 1.9c-5.7 .5-8 7.5-3.7 11.2L256 199.8l-5.4 22.6c-1.3 5.5 4.7 9.9 9.6 6.9L280 217.2l19.8 12.1c4.9 3 10.9-1.4 9.6-6.9L304 199.8l17.6-15.1c4.3-3.7 2-10.8-3.7-11.2l-23.1-1.9-8.9-21.4c-2.2-5.3-9.6-5.3-11.8 0zM96 192c0 70.7 57.3 128 128 128c25.6 0 49.5-7.5 69.5-20.5c3.2-2.1 4.5-6.2 3.1-9.7s-5.2-5.6-9-4.8c-6.1 1.2-12.5 1.9-19 1.9c-52.4 0-94.9-42.5-94.9-94.9s42.5-94.9 94.9-94.9c6.5 0 12.8 .7 19 1.9c3.8 .8 7.5-1.3 9-4.8s.2-7.6-3.1-9.7C273.5 71.5 249.6 64 224 64C153.3 64 96 121.3 96 192z"]],"book":[448,512,["M96 0C43 0 0 43 0 96V416c0 53 43 96 96 96H384h32c17.7 0 32-14.3 32-32s-14.3-32-32-32V384c17.7 0 32-14.3 32-32V32c0-17.7-14.3-32-32-32H384 96zm0 384H352v64H96c-17.7 0-32-14.3-32-32s14.3-32 32-32zm32-240c0-8.8 7.2-16 16-16H336c8.8 0 16 7.2 16 16s-7.2 16-16 16H144c-8.8 0-16-7.2-16-16zm16 48H336c8.8 0 16 7.2 16 16s-7.2 16-16 16H144c-8.8 0-16-7.2-16-16s7.2-16 16-16z"]],"graduation-cap":[640,512,["M320 32c-8.1 0-16.1 1.4-23.7 4.1L15.8 137.4C6.3 140.9 0 149.9 0 160s6.3 19.1 15.8 22.6l57.9 20.9C57.3 229.3 48 259.8 48 291.9v28.1c0 28.4-10.8 57.7-22.3 80.8c-6.5 13-13.9 25.8-22.5 37.6C0 442.7-.9 448.3 .9 453.4s6 8.9 11.2 10.2l64 16c4.2 1.1 8.7 .3 12.4-2s6.3-6.1 7.1-10.4c8.6-42.8 4.3-81.2-2.1-108.7C90.3 344.3 86 329.8 80 316.5V291.9c0-30.2 10.2-58.7 27.9-81.5c12.9-15.5 29.6-28 49.2-35.7l157-61.7c8.2-3.2 17.5 .8 20.7 9s-.8 17.5-9 20.7l-157 61.7c-12.4 4.9-23.3 12.4-32.2 21.6l159.6 57.6c7.6 2.7 15.6 4.1 23.7 4.1s16.1-1.4 23.7-4.1L624.2 182.6c9.5-3.4 15.8-12.5 15.8-22.6s-6.3-19.1-15.8-22.6L343.7 36.1C336.1 33.4 328.1 32 320 32zM128 408c0 35.3 86 72 192 72s192-36.7 192-72L496.7 262.6 354.5 314c-11.1 4-22.8 6-34.5 6s-23.5-2-34.5-6L143.3 262.6 128 408z"]],"regular:lightbulb":[384,512,["M297.2 248.9C311.6 228.3 320 203.2 320 176c0-70.7-57.3-128-128-128S64 105.3 64 176c0 27.2 8.4 52.3 22.8 72.9c3.7 5.3 8.1 11.3 12.8 17.7l0 0c12.9 17.7 28.3 38.9 39.8 59.8c10.4 19 15.7 38.8 18.3 57.5H109c-2.2-12-5.9-23.7-11.8-34.5c-9.9-18-22.2-34.9-34.5-51.8l0 0 0 0c-5.2-7.1-10.4-14.2-15.4-21.4C27.6 247.9 16 213.3 16 176C16 78.8 94.8 0 192 0s176 78.8 176 176c0 37.3-11.6 71.9-31.4 100.3c-5 7.2-10.2 14.3-15.4 21.4l0 0 0 0c-12.3 16.8-24.6 33.7-34.5 51.8c-5.9 10.8-9.6 22.5-11.8 34.5H226.4c2.6-18.7 7.9-38.6 18.3-57.5c11.5-20.9 26.9-42.1 39.8-59.8l0 0 0 0 0 0c4.7-6.4 9-12.4 12.7-17.7zM192 128c-26.5 0-48 21.5-48 48c0 8.8-7.2 16-16 16s-16-7.2-16-16c0-44.2 35.8-80 80-80c8.8 0 16 7.2 16 16s-7.2 16-16 16zm0 384c-44.2 0-80-35.8-80-80V416H272v16c0 44.2-35.8 80-80 80z"]],"regular:user":[448,512,["M304 128a80 80 0 1 0 -160 0 80 80 0 1 0 160 0zM96 128a128 128 0 1 1 256 0A128 128 0 1 1 96 128zM49.3 464H398.7c-8.9-63.3-63.3-112-129-112H178.3c-65.7 0-120.1 48.7-129 112zM0 482.3C0 383.8 79.8 304 178.3 304h91.4C368.2 304 448 383.8 448 482.3c0 16.4-13.3 29.7-29.7 29.7H29.7C13.3 512 0 498.7 0 482.3z"]],"regular:question-circle":[512,512,["M464 256A208 208 0 1 0 48 256a208 208 0 1 0 416 0zM0 256a256 256 0 1 1 512 0A256 256 0 1 1 0 256zm169.8-90.7c7.9-22.3 29.1-37.3 52.8-37.3h58.3c34.9 0 63.1 28.3 63.1 63.1c0 22.6-12.1 43.5-31.7 54.8L280 264.4c-.2 13-10.9 23.6-24 23.6c-13.3 0-24-10.7-24-24V250.5c0-8.6 4.6-16.5 12.1-20.8l44.3-25.4c4.7-2.7 7.6-7.7 7.6-13.1c0-8.4-6.8-15.1-15.1-15.1H222.6c-3.4 0-6.4 2.1-7.5 5.3l-.4 1.2c-4.4 12.5-18.2 19-30.6 14.6s-19-18.2-14.6-30.6l.4-1.2zM224 352a32 32 0 1 1 64 0 32 32 0 1 1 -64 0z"]],"regular:user-circle":[512,512,["M406.5 399.6C387.4 352.9 341.5 320 288 320H224c-53.5 0-99.4 32.9-118.5 79.6C69.9 362.2 48 311.7 48 256C48 141.1 141.1 48 256 48s208 93.1 208 208c0 55.7-21.9 106.2-57.5 143.6zm-40.1 32.7C334.4 452.4 296.6 464 256 464s-78.4-11.6-110.5-31.7c7.3-36.7 39.7-64.3 78.5-64.3h64c38.8 0 71.2 27.6 78.5 64.3zM256 512A256 256 0 1 0 256 0a256 256 0 1 0 0 512zm0-272a40 40 0 1 1 0-80 40 40 0 1 1 0 80zm-88-40a88 88 0 1 0 176 0 88 88 0 1 0 -176 0z"]]};
    var maxCss = 550000, maxHtml = 1200000, css = '', rasterBudget = 420000;
    // Modern CSS parsers normalize CSSOM values, but also reject escaped URL spellings/comments;
    // native replay must additionally apply a default-deny CSP and intercept navigations.
    function safeCss(v) {
      return !/<|[{}]/.test(v) && !/\\|\/\*|(?:url|image-set|image|src|cross-fade|expression)\s*\(|@(?:import|namespace)|-moz-binding|behavior\s*:/i.test(v);
    }
    function declarations(s) {
      // CSSOM lists expanded longhands, but their values are blank for a shorthand
      // containing var() or env(). Serialize browser-parsed declaration text instead.
      var cssText = s.cssText || '', out = '', start = 0, level = 0, quote = '';
      for (var i = 0; i <= cssText.length; i++) {
        var ch = cssText[i] || ';';
        if (ch === '\\') { i++; continue; }
        if (quote) { if (quote === ch) quote = ''; continue; }
        if (ch === '"' || ch === "'") { quote = ch; continue; }
        if (ch === '(') { level++; continue; }
        if (ch === ')') { level--; continue; }
        if (ch !== ';' || level) continue;
        var item = cssText.slice(start, i).trim(), sep = item.indexOf(':');
        start = i+1;
        if (sep < 1) continue;
        var name = item.slice(0, sep).trim(), val = item.slice(sep+1).trim();
        if (/^(?:--)?[-a-z0-9]+$/i.test(name) && safeCss(val)) out += name + ':' + val + ';';
      }
      return out;
    }
    function ruleText(r, depth) {
      if (depth > 5) return '';
      if (r.type === 1 || r.type === 8) {
        var sel = r.selectorText || r.keyText || '';
        return sel && safeCss(sel) ? sel + '{' + declarations(r.style) + '}' : '';
      }
      if (r.type !== 4 && r.type !== 7 && r.type !== 12) return '';
      var prefix = r.cssText.slice(0, r.cssText.indexOf('{')).trim();
      if (!safeCss(prefix) || !/^@(media|supports|(?:-webkit-)?keyframes)\b/.test(prefix)) return '';
      var result = prefix + '{';
      for (var j = 0; j < r.cssRules.length && result.length < maxCss; j++) result += ruleText(r.cssRules[j], depth + 1);
      return result + '}';
    }
    for (var si = 0; si < document.styleSheets.length; si++) {
      try {
        var rules = document.styleSheets[si].cssRules;
        for (var ri = 0; ri < rules.length; ri++) {
          var rule = ruleText(rules[ri], 0);
          if (css.length + rule.length > maxCss) return '';
          css += rule + '\n';
        }
      } catch (_) {}
    }
    css += '\n.p72-offline-image-missing{object-fit:contain!important;background:#8882!important;color:transparent!important}#cgSidebar .p72-sidebar-bird.p72-offline-image-missing:not([src]){display:none!important}#cgSidebar .p72-sidebar-bird.p72-offline-image-missing:not([src]) + svg{display:block!important}i[data-p72-static-icon]::before{content:none!important}';
    var keys = [];
    function addRoute(p) { if (p && keys.length < 200 && keys.indexOf(p) < 0) keys.push(p); }
    addRoute(current);
    var titleMap = {
      'Home':'/','Back to chat':'/','Temporary Chat':'/temporary','Temporary chat':'/temporary',
      'Exit temporary chat':'/','New chat':'/','Generate image':'/image','Image Generator':'/image'
    };
    function localLink(el) {
      var id = el.id;
      if (id === 'tempChatBtn' || id === 'cgTemp') return temp ? '/' : '/temporary';
      if (id === 'cgNew') return '/';
      if (id === 'newChatIcon') return /^\/groups/.test(current) ? '/groups' : /^\/image/.test(current) ? '/image' : '/';
      if (el.matches('.p72AppTop > button')) return current === '/settings' ? '' : '/settings';
      if (el.matches('#cgFullNav button')) {
        var tab = el.textContent.trim();
        return Object.prototype.hasOwnProperty.call(paths, tab) ? paths[tab] : '';
      }
      if (el.matches('#cgFullContent .cgAction') && el.getAttribute('onclick') === "cgFullOpen('Appearance')") return '/settings/appearance';
      if (el.matches('.p72AppRow')) {
        var label = el.querySelector('span');
        return label && Object.prototype.hasOwnProperty.call(paths, label.textContent.trim()) ? paths[label.textContent.trim()] : '';
      }
      if (!el.closest('#sidebar,.cgRail,#cgHeader,#cgAccount,#cgFull')) return '';
      if (el.matches('#cgAccount button')) {
        var title = el.textContent.trim();
        if (Object.prototype.hasOwnProperty.call(paths, title)) return paths[title];
      }
      var href = route(el.getAttribute('href'));
      if (href) return href;
      var name = el.getAttribute('title') || el.getAttribute('aria-label') || '';
      if (name === 'Profile' && el.matches('#sidebar .cg-profile')) return '/settings';
      if (el.matches('.cg-profile') && el.closest('#cgHeader,#sidebar')) return '/settings';
      if (Object.prototype.hasOwnProperty.call(titleMap, name)) return titleMap[name];
      return Object.prototype.hasOwnProperty.call(paths, name) ? paths[name] : '';
    }
    // Capture only the signed-in page's already-loaded history metadata. No fetch,
    // sidebar opening, search reset or original conversation mutation is needed.
    var historyRows = null, historyMode = '';
    if (!temp && !(typeof p72ClearingHistory !== 'undefined' && p72ClearingHistory)) {
      var groupMode = document.documentElement.classList.contains('cg-group-open') ||
        /^\/groups(?:\/|$)/.test(current);
      var imageMode = !groupMode && (typeof isImageGenMode !== 'undefined' ? !!isImageGenMode :
        /^\/image(?:\?|$)/.test(current));
      historyMode = groupMode ? 'group' : imageMode ? 'image' : 'chat';
      var source = groupMode ? (typeof cgGroupSidebarRows !== 'undefined' ? cgGroupSidebarRows : null) :
        (typeof conversations !== 'undefined' ? conversations : null);
      if (Array.isArray(source)) {
        var visible = source.filter(function (row) {
          return row && !row.temporary && !row.isTemporary && (groupMode ?
            !row.hidden && typeof row.name === 'string' :
            !!row.imageMode === imageMode && ((Array.isArray(row.messages) && row.messages.length) || row.title));
        });
        visible.sort(groupMode ? function (a,b) { return (b.at || 0) - (a.at || 0); } : function (a,b) {
          return Number(!!b.pinned) - Number(!!a.pinned) ||
            (b.pinned ? (b.pinUpdatedAt || 0) - (a.pinUpdatedAt || 0) : 0);
        });
        var seen = Object.create(null);
        historyRows = [];
        for (var k=0; k<visible.length; k++) {
          var row = visible[k], id = row.id;
          if (typeof id !== 'string' || !/^[a-zA-Z0-9_-]{1,120}$/.test(id) || seen[id]) continue;
          var path = route((groupMode ? '/groups/' : imageMode ? '/image?id=' : '/c/') + id);
          if (!path) continue;
          seen[id] = true;
          historyRows.push([path,String((groupMode ? row.name : row.title) || 'New chat').slice(0,640),!!row.pinned]);
        }
      }
    }
    var omit = 'script,style,link,base,meta,iframe,frame,object,embed,template,dialog,audio,video,source,track,portal,' +
      'noscript,canvas,svg image,svg use,svg animate,svg set,svg foreignObject,svg script,' +
      'svg feImage,svg animateTransform,svg animateMotion,#voiceChatModal,#cgAccountDialog,#cgEditPanel,' +
      '#p72Editor,.p72-share-sheet,#imageModal,#cgDictation,#cgSearchResults,#toast,.toast,.p72-upload-preview,#imagePreview,#p72SidebarNotebook,#cgHistoryMenu';
    var safeTags = /^(?:a|abbr|article|aside|b|blockquote|br|button|caption|circle|code|col|colgroup|dd|details|div|dl|dt|ellipse|em|fieldset|figcaption|figure|footer|form|g|h[1-6]|header|hr|i|img|input|kbd|label|legend|li|line|main|mark|nav|ol|p|path|polygon|polyline|pre|rect|s|section|small|span|strike|strong|sub|summary|sup|svg|table|tbody|td|text|textarea|tfoot|th|thead|time|tr|tspan|u|ul|select|option|samp|var|mark|del|ins|defs|clipPath|clippath|lineargradient|radialgradient|stop)$/;
    var normalAttrs = /^(?:aria-[a-z-]+|role|class|id|title|alt|width|height|hidden|dir|lang|colspan|rowspan|open|placeholder|type|rows|tabindex|data-p72-mode|data-view|data-level)$/;
    var svgAttrs = /^(?:viewBox|d|cx|cy|r|x|y|x1|x2|y1|y2|rx|ry|points|transform|fill|fill-opacity|fill-rule|stroke|stroke-width|stroke-linecap|stroke-linejoin|stroke-opacity|stroke-dasharray|opacity|clip-rule|preserveAspectRatio|offset|stop-color|stop-opacity|gradientUnits|gradientTransform)$/;
    var isSettings = /^\/(?:settings|profile)(?:\/|$)/.test(current);
    var protectedSettings = /^\/settings\/(?:security|billing|data-controls)$/.test(current) || current === '/profile/edit';
    var returnRoute = '';
    if (isSettings && typeof cgActivePath === 'function') {
      var active = route(cgActivePath());
      if (active && !/^\/(?:settings|profile|temporary)(?:\/|$)/.test(active)) returnRoute = active;
    }
    var prefs = current === '/settings/personalization';
    var offDoc = document.implementation.createHTMLDocument('');
    var nodes = 0;
    var rasterCache = Object.create(null);
    var avatars = [], seenAvatar = Object.create(null), originalAvatars=[], originalSeen=Object.create(null);
    function avatarKey(s) {
      var h = 2166136261, g = 2654435761;
      for (var i = 0; i < s.length; i++) {
        var x = s.charCodeAt(i);
        h = Math.imul(h ^ x, 16777619); g = Math.imul(g + x, 2246822519);
      }
      return (h >>> 0).toString(16).padStart(8, '0') + (g >>> 0).toString(16).padStart(8, '0');
    }
    function embedImage(src, dst) {
      var bounds = src.getBoundingClientRect();
      var key = src.currentSrc || src.src, data = '', tainted = false;
      if (!temp && /^https:\/\//i.test(key||'') && src.complete && src.naturalWidth>0 && src.naturalHeight>0 &&
          bounds.width>0 && bounds.height>0 && src.closest('.cgAvatar,.cg-profile,.notice-profile-avatar,.cgGroupAvatar,#cgSidebar,.p72RailToggle,.cgAccountAvatar,.cg-group-avatar,.message-avatar')) {
        var original=avatarKey(key);
        if(originalSeen[original]||originalAvatars.length<42){
          dst.setAttribute('data-p72-original-avatar',original);
          if(!originalSeen[original]){originalSeen[original]=true;originalAvatars.push({k:original,u:key});}
        }
      }
      if (key && Object.prototype.hasOwnProperty.call(rasterCache, key)) {
        tainted = rasterCache[key] === null;
        data = rasterCache[key] || '';
      }
      else if (key && src.complete && src.naturalWidth > 0 && src.naturalHeight > 0 && rasterBudget > 0) {
        try {
          var cv = document.createElement('canvas');
          var isAvatar = !!src.closest('.cgAvatar,.cg-profile,.notice-profile-avatar,.cgGroupAvatar,#cgSidebar,.p72RailToggle,.cgAccountAvatar,.cg-group-avatar,.message-avatar');
          var side = isAvatar ? 144 : 720;
          var scale = Math.min(1, side / Math.max(src.naturalWidth, src.naturalHeight));
          cv.width = Math.max(1, Math.round(src.naturalWidth * scale));
          cv.height = Math.max(1, Math.round(src.naturalHeight * scale));
          cv.getContext('2d').drawImage(src, 0, 0, cv.width, cv.height);
          data = cv.toDataURL(side <= 144 ? 'image/png' : 'image/webp', .78);
          var maxBytes = Math.min(rasterBudget, 160000);
          if (!isAvatar && data.length > maxBytes) {
            var shrink = Math.min(0.8, Math.sqrt(maxBytes / data.length) * 0.83);
            cv.width = Math.max(1, Math.round(cv.width * shrink));
            cv.height = Math.max(1, Math.round(cv.height * shrink));
            cv.getContext('2d').drawImage(src, 0, 0, cv.width, cv.height);
            data = cv.toDataURL('image/webp', .64);
          }
          if (!/^data:image\/(?:webp|png|jpeg);base64,[a-z0-9+/=]+$/i.test(data) || data.length > maxBytes) data = '';
          rasterCache[key] = data;
        } catch (e) { tainted = e && e.name === 'SecurityError'; rasterCache[key] = tainted ? null : ''; }
      }
      if (data && data.length <= rasterBudget) {
        dst.setAttribute('src', data);
        rasterBudget -= data.length;
      } else {
        if (!temp && tainted && src.complete && src.naturalWidth > 0 &&
            src.closest('.cgAvatar,.cg-profile,.notice-profile-avatar,.cgGroupAvatar,#cgSidebar,.p72RailToggle,.cgAccountAvatar,.cg-group-avatar,.message-avatar') &&
            bounds.width >= 12 && bounds.height >= 12 && bounds.width <= 96 && bounds.height <= 96 &&
            bounds.left >= 0 && bounds.top >= 0 && bounds.right <= innerWidth && bounds.bottom <= innerHeight &&
            document.elementFromPoint(bounds.left + bounds.width / 2, bounds.top + bounds.height / 2) === src) {
          var k = avatarKey(key);
          if (seenAvatar[k] || avatars.length < 8) {
            dst.setAttribute('data-p72-ai-avatar', k);
            if (!seenAvatar[k]) {
              seenAvatar[k] = true;
              avatars.push({k:k,x:Math.round(bounds.left),y:Math.round(bounds.top),
                w:Math.round(bounds.width),h:Math.round(bounds.height)});
            }
          }
        }
        dst.classList.add('p72-offline-image-missing');
        if (bounds.width > 0 && !dst.hasAttribute('width')) dst.setAttribute('width', String(Math.round(bounds.width)));
        if (bounds.height > 0 && !dst.hasAttribute('height')) dst.setAttribute('height', String(Math.round(bounds.height)));
      }
    }
    function idleComposerIcon(button) {
      // Same idle waveform as p72ComposerSync. Do not persist a stale send icon
      // tied to a draft or attachment which the private snapshot does not save.
      button.setAttribute('data-p72-mode', 'call');
      button.setAttribute('title', 'Start voice chat');
      button.setAttribute('aria-label', 'Start voice chat');
      button.removeAttribute('disabled');
      var ns = 'http://www.w3.org/2000/svg';
      var svg = offDoc.createElementNS(ns, 'svg');
      function attr(k, v) { svg.setAttribute(k, v); }
      attr('width', '20'); attr('height', '20'); attr('viewBox', '0 0 24 24');
      attr('fill', 'none'); attr('stroke', 'currentColor'); attr('stroke-width', '2');
      attr('stroke-linecap', 'round'); attr('stroke-linejoin', 'round');
      var line = offDoc.createElementNS(ns, 'path');
      line.setAttribute('d', 'M3 10v4M7 6v12M12 3v18M17 7v10M21 10v4');
      svg.appendChild(line); button.appendChild(svg);
    }
    function scrub(el, parent, depth) {
      if (++nodes > 13500 || depth > 80) return;
      if (el.nodeType === 3) { parent.appendChild(offDoc.createTextNode(el.nodeValue.slice(0, 32000))); return; }
      if (el.nodeType !== 1 || el.matches(omit)) return;
      var tag = el.localName.toLowerCase(), ns = el.namespaceURI;
      if (!safeTags.test(tag)) return;
      if (el.matches('input') && !el.matches('#cgHistorySearch,.p72AppSearch,#cgFullNav input,#cgFull input.cgSwitch')) return;
      if (el.matches('select,option') && !el.closest('#cgThemeSelect,#cgVoiceSelect') && !(prefs && el.closest('.cgSettingRow select'))) return;
      if (el.matches('textarea') && el.id !== 'userInput' && !(prefs && el.closest('#cgFullContent'))) return;
      if (el.matches('form,[contenteditable]')) return;
      if (isSettings && el.matches('.p72AppRow > small') && /^(?:email|phone|trusted contact)$/i.test((el.parentNode.querySelector('span') || {}).textContent || '')) return;
      var dst = ns === 'http://www.w3.org/2000/svg' ? offDoc.createElementNS(ns, el.localName) : offDoc.createElement(tag);
      for (var j = 0; j < el.attributes.length; j++) {
        var attr = el.attributes[j], k = attr.name, v = attr.value;
        if (v.length <= (k === 'd' ? 6400 : 640) && (normalAttrs.test(k) || (ns === 'http://www.w3.org/2000/svg' && svgAttrs.test(k) && safeCss(v))))
          dst.setAttribute(k, v);
      }
      var inline = declarations(el.style || []);
      if (inline) dst.setAttribute('style', inline);
      if (el === composerInput) {
        for (var attr of ['autocapitalize', 'autocorrect', 'spellcheck', 'wrap']) {
          if (el.hasAttribute(attr)) dst.setAttribute(attr, el.getAttribute(attr));
        }
        if (normalizeComposer || el.value) {
          dst.style.removeProperty('height');
          dst.style.removeProperty('--cg-input-height');
          dst.style.removeProperty('overflow-y');
        }
      }
      if (el === composerRow) dst.classList.remove('p72-expanded');
      if (aiMainComposer && el.id === 'largeTextWarning') dst.classList.remove('show');

      var inTranscript = el !== conversation && conversation.contains(el);
      var link = !inTranscript && /^(?:a|button|div|span|li)$/.test(tag) ? localLink(el) : '';
      if (link) { dst.setAttribute('data-p72-route', link); addRoute(link); }
      if (inTranscript) {
        if (el.matches('button.p72-block-copy') && el.closest('.p72-response-block')) {
          dst.setAttribute('data-p72-action','copy-code');
        } else if (el.matches('button.p72-expand') && el.closest('.p72-code')) {
          dst.setAttribute('data-p72-action','code-expand');
        } else if (el.matches('.ai-message .message-actions > button.action-btn:first-child') &&
                   !el.getAttribute('title') && !el.getAttribute('aria-label')) {
          dst.setAttribute('data-p72-action','copy-response');
          dst.setAttribute('title','Copy');
          dst.setAttribute('aria-label','Copy response');
        } else if (el.matches('.file-message,button.p72-block-preview,button.p72-block-download,.message-actions > button,a')) {
          dst.setAttribute('data-p72-action','message-online');
          if (el.disabled) dst.setAttribute('disabled','');
        }
      }
      if (!inTranscript && el.matches('#cgSidebar,#headerToggle,.p72RailToggle')) dst.setAttribute('data-p72-action', 'sidebar-toggle');
      if (!inTranscript && el.id === 'cgSearchToggle') dst.setAttribute('data-p72-action', 'sidebar-search');
      if (!inTranscript && el.matches('#closeSidebar,#backdrop')) dst.setAttribute('data-p72-action', 'sidebar-close');
      if (current === '/settings' && el.matches('.p72AppTop > button')) dst.setAttribute('data-p72-action', 'settings-back');
      if (el.matches('.cgSwitch')) {
        dst.removeAttribute('readonly');
        dst.setAttribute('disabled','');
        if (el.checked) dst.setAttribute('checked','');
      }
      if (tag === 'select') dst.setAttribute('disabled','');
      if (tag === 'option' && el.selected) dst.setAttribute('selected','');
      if (tag === 'button') dst.setAttribute('type', 'button');
      if (tag === 'textarea' || tag === 'input') {
        if (!el.matches('#cgHistorySearch,.p72AppSearch')) dst.setAttribute('readonly', '');
        dst.setAttribute('autocomplete', 'off');
      }
      if (tag === 'img') {
        embedImage(el, dst);
        if (!temp && dst.hasAttribute('src') && el.closest('#chatContainer') &&
            el.matches('img[alt="Generated Image"],img[alt="Uploaded image"],img[alt="Shared image"],.p72-photo-card>img')) {
          dst.setAttribute('data-p72-photo',''); dst.setAttribute('role','button'); dst.setAttribute('tabindex','0');
        }
      }
      if (tag === 'i') {
        var iconClass = Array.prototype.find.call(el.classList, function (n) {
          return n.indexOf('fa-') === 0 && (Object.prototype.hasOwnProperty.call(icons, n.slice(3)) || Object.prototype.hasOwnProperty.call(icons, 'regular:'+n.slice(3)));
        });
        if (iconClass) {
          var key = iconClass.slice(3), spec = ((el.classList.contains('far') || el.classList.contains('fa-regular')) && icons['regular:'+key]) || icons[key], svgNS = 'http://www.w3.org/2000/svg';
          var glyph = offDoc.createElementNS(svgNS, 'svg');
          glyph.setAttribute('viewBox', '0 0 ' + spec[0] + ' ' + spec[1]);
          glyph.setAttribute('aria-hidden', 'true');
          glyph.setAttribute('style', 'width:1em;height:1em;display:inline-block;vertical-align:-.12em');
          for (var t = 0; t < spec[2].length; t++) {
            var path = offDoc.createElementNS(svgNS, 'path');
            path.setAttribute('d', spec[2][t]);
            path.setAttribute('fill', 'currentColor');
            glyph.appendChild(path);
          }
          dst.setAttribute('data-p72-static-icon', '');
          dst.appendChild(glyph);
        }
      }
      parent.appendChild(dst);
      if (el === composerButton && normalizeComposer) { idleComposerIcon(dst); return; }
      if (tag === 'textarea' || tag === 'input' || ((temp || groupSettings) && el === conversation)) return;
      if ((historyRows !== null || temp) && /^(?:sidebarContent|cgPinnedContent)$/.test(el.id)) return;
      if (el.id === 'cgFullContent' && !isSettings) return;
      if (protectedSettings && el.closest('#cgFullContent') && !el.matches('#cgFullContent')) {
        // Preserve the settings panel geometry and labels without retaining private details.
        if (!el.matches('.cgSettingRow,.p72AppRow,section,h2,h3,h4')) return;
        if (el.matches('.cgSettingRow,.p72AppRow')) {
          var heading = el.querySelector('strong,b,span');
          if (heading && !heading.querySelector('input,textarea')) dst.textContent = heading.textContent.slice(0,100);
          return;
        }
      }
      for (var c = el.firstChild; c; c = c.nextSibling) scrub(c, dst, depth + 1);
    }
    var wrap = offDoc.createElement('div');
    var settingsPanelHtml = isSettings && /^\/settings\/(?:appearance|general|voice|keyboard|personalization)$/.test(current) &&
        !document.getElementById('cgFull').hidden;
    if (settingsPanelHtml) {
      // These tabs are safe after scrubbing input and textarea contents.
      scrub(document.getElementById('cgFull'), wrap, 0);
    } else if (isSettings) {
      // Save only live styling/route metadata, never account fields, notes, stats or draft instructions.
      wrap.innerHTML='<div id="chatContainer" hidden></div>';
    } else {
      for (var c = document.body.firstChild; c; c = c.nextSibling) scrub(c, wrap, 0);
    }
    var html = wrap.innerHTML;
    if (html.length > maxHtml || nodes > 13500 || (!settingsPanelHtml && html.indexOf('id="chatContainer"') < 0)) return '';
    var root = document.documentElement;
    function pageStyle(node) {
      var next = '';
      for (var i=0;i<node.style.length;i++) {
        var k=node.style[i], v=node.style.getPropertyValue(k);
        if (/^--[-a-z0-9]+$/i.test(k) && !/vh|keyboard|viewport/i.test(k) && safeCss(v)) next+=k+':'+v+';';
      }
      return next;
    }
    function classes(e) {
      return Array.prototype.filter.call(e.classList, function (k) { return k!=='p72-editor-open' && /^[-a-z0-9_]{1,72}$/i.test(k); }).slice(0, 64).join(' ');
    }
    return JSON.stringify({format:2,returnRoute:returnRoute,settingsPanelHtml:settingsPanelHtml,historyMode:historyMode,historyRows:historyRows,rootStyle:pageStyle(root),bodyStyle:pageStyle(document.body),html:html,css:css,dark:dark,temporary:temp,keys:keys,avatars:avatars,originalAvatars:originalAvatars,vw:Math.round(innerWidth),rootClass:classes(document.documentElement),bodyClass:classes(document.body),ready:!loading,scrollTop:temp ? 0 : Math.max(0, Math.round(document.getElementById('chatContainer').scrollTop || 0))});
  } catch (_) { return ''; }
})()
