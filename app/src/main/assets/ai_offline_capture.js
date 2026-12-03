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
    var loading = (typeof cgInitialLoading !== 'undefined' && cgInitialLoading === true) ||
      (typeof isGeneratingResponse !== 'undefined' && isGeneratingResponse === true) ||
      (typeof cgGroupBusy !== 'undefined' && cgGroupBusy === true) ||
      (typeof cgGroupId !== 'undefined' && /^\/groups\/.+/.test(current) && current !== '/groups/' + cgGroupId);
    if (loading && !temp) return '';
    var dark = document.body.classList.contains('dark') || document.documentElement.classList.contains('dark');
    var icons = {"arrow-left":[448,512,["M447.1 256C447.1 273.7 433.7 288 416 288H109.3l105.4 105.4c12.5 12.5 12.5 32.75 0 45.25C208.4 444.9 200.2 448 192 448s-16.38-3.125-22.62-9.375l-160-160c-12.5-12.5-12.5-32.75 0-45.25l160-160c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L109.3 224H416C433.7 224 447.1 238.3 447.1 256z"]],"check":[512,512,["M480 128c0 8.188-3.125 16.38-9.375 22.62l-256 256C208.4 412.9 200.2 416 192 416s-16.38-3.125-22.62-9.375l-128-128C35.13 272.4 32 264.2 32 256c0-18.28 14.95-32 32-32c8.188 0 16.38 3.125 22.62 9.375L192 338.8l233.4-233.4C431.6 99.13 439.8 96 448 96C465.1 96 480 109.7 480 128z"]],"check-circle":[512,512,["M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM371.8 211.8l-128 128C238.3 345.3 231.2 348 224 348s-14.34-2.719-19.81-8.188l-64-64c-10.91-10.94-10.91-28.69 0-39.63c10.94-10.94 28.69-10.94 39.63 0L224 280.4l108.2-108.2c10.94-10.94 28.69-10.94 39.63 0C382.7 183.1 382.7 200.9 371.8 211.8z"]],"chevron-left":[320,512,["M224 480c-8.188 0-16.38-3.125-22.62-9.375l-192-192c-12.5-12.5-12.5-32.75 0-45.25l192-192c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25L77.25 256l169.4 169.4c12.5 12.5 12.5 32.75 0 45.25C240.4 476.9 232.2 480 224 480z"]],"cog":[512,512,["M499.5 332c0-5.66-3.112-11.13-8.203-14.07l-46.61-26.91C446.8 279.6 448 267.1 448 256s-1.242-23.65-3.34-35.02l46.61-26.91c5.092-2.941 8.203-8.411 8.203-14.07c0-14.1-41.98-99.04-63.86-99.04c-2.832 0-5.688 .7266-8.246 2.203l-46.72 26.98C362.9 94.98 342.4 83.1 320 75.16V21.28c0-7.523-5.162-14.28-12.53-15.82C290.8 1.977 273.7 0 256 0s-34.85 1.977-51.48 5.461C197.2 7.004 192 13.76 192 21.28v53.88C169.6 83.1 149.1 94.98 131.4 110.1L84.63 83.16C82.08 81.68 79.22 80.95 76.39 80.95c-19.72 0-63.86 81.95-63.86 99.04c0 5.66 3.112 11.13 8.203 14.07l46.61 26.91C65.24 232.4 64 244 64 256s1.242 23.65 3.34 35.02l-46.61 26.91c-5.092 2.941-8.203 8.411-8.203 14.07c0 14.1 41.98 99.04 63.86 99.04c2.832 0 5.688-.7266 8.246-2.203l46.72-26.98C149.1 417 169.6 428.9 192 436.8v53.88c0 7.523 5.162 14.28 12.53 15.82C221.2 510 238.3 512 255.1 512s34.85-1.977 51.48-5.461C314.8 504.1 320 498.2 320 490.7v-53.88c22.42-7.938 42.93-19.82 60.65-34.97l46.72 26.98c2.557 1.477 5.416 2.203 8.246 2.203C455.3 431 499.5 349.1 499.5 332zM256 336c-44.11 0-80-35.89-80-80S211.9 176 256 176s80 35.89 80 80S300.1 336 256 336z"]],"home":[576,512,["M575.8 255.5C575.8 273.5 560.8 287.6 543.8 287.6H511.8L512.5 447.7C512.5 450.5 512.3 453.1 512 455.8V472C512 494.1 494.1 512 472 512H456C454.9 512 453.8 511.1 452.7 511.9C451.3 511.1 449.9 512 448.5 512H392C369.9 512 352 494.1 352 472V384C352 366.3 337.7 352 320 352H256C238.3 352 224 366.3 224 384V472C224 494.1 206.1 512 184 512H128.1C126.6 512 125.1 511.9 123.6 511.8C122.4 511.9 121.2 512 120 512H104C81.91 512 64 494.1 64 472V360C64 359.1 64.03 358.1 64.09 357.2V287.6H32.05C14.02 287.6 0 273.5 0 255.5C0 246.5 3.004 238.5 10.01 231.5L266.4 8.016C273.4 1.002 281.4 0 288.4 0C295.4 0 303.4 2.004 309.5 7.014L564.8 231.5C572.8 238.5 576.9 246.5 575.8 255.5L575.8 255.5z"]],"image":[512,512,["M447.1 32h-384C28.64 32-.0091 60.65-.0091 96v320c0 35.35 28.65 64 63.1 64h384c35.35 0 64-28.65 64-64V96C511.1 60.65 483.3 32 447.1 32zM111.1 96c26.51 0 48 21.49 48 48S138.5 192 111.1 192s-48-21.49-48-48S85.48 96 111.1 96zM446.1 407.6C443.3 412.8 437.9 416 432 416H82.01c-6.021 0-11.53-3.379-14.26-8.75c-2.73-5.367-2.215-11.81 1.334-16.68l70-96C142.1 290.4 146.9 288 152 288s9.916 2.441 12.93 6.574l32.46 44.51l93.3-139.1C293.7 194.7 298.7 192 304 192s10.35 2.672 13.31 7.125l128 192C448.6 396 448.9 402.3 446.1 407.6z"]],"microphone":[384,512,["M192 352c53.03 0 96-42.97 96-96v-160c0-53.03-42.97-96-96-96s-96 42.97-96 96v160C96 309 138.1 352 192 352zM344 192C330.7 192 320 202.7 320 215.1V256c0 73.33-61.97 132.4-136.3 127.7c-66.08-4.169-119.7-66.59-119.7-132.8L64 215.1C64 202.7 53.25 192 40 192S16 202.7 16 215.1v32.15c0 89.66 63.97 169.6 152 181.7V464H128c-18.19 0-32.84 15.18-31.96 33.57C96.43 505.8 103.8 512 112 512h160c8.222 0 15.57-6.216 15.96-14.43C288.8 479.2 274.2 464 256 464h-40v-33.77C301.7 418.5 368 344.9 368 256V215.1C368 202.7 357.3 192 344 192z"]],"paper-plane":[512,512,["M511.6 36.86l-64 415.1c-1.5 9.734-7.375 18.22-15.97 23.05c-4.844 2.719-10.27 4.097-15.68 4.097c-4.188 0-8.319-.8154-12.29-2.472l-122.6-51.1l-50.86 76.29C226.3 508.5 219.8 512 212.8 512C201.3 512 192 502.7 192 491.2v-96.18c0-7.115 2.372-14.03 6.742-19.64L416 96l-293.7 264.3L19.69 317.5C8.438 312.8 .8125 302.2 .0625 289.1s5.469-23.72 16.06-29.77l448-255.1c10.69-6.109 23.88-5.547 34 1.406S513.5 24.72 511.6 36.86z"]],"paperclip":[512,512,["M184.1 512C98.27 512 28 441.8 28 354.1c0-41.93 16.33-81.36 45.98-111l210.8-210.9C306.9 11.03 337.1 0 367.3 0C442.4 0 484 60.87 484 115.6c0 31.18-12.13 60.48-34.18 82.52l-193.6 193.7c-14.43 14.44-34.23 21.66-54.03 21.66c-60.72 0-76.37-54.18-76.37-75.69c0-19.57 7.448-39.13 22.34-54.03l142.4-142.4c5.479-5.481 12.66-8.222 19.83-8.222c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-142.4 142.4c-3.953 3.954-5.93 9.152-5.93 14.35c0 11.71 9.559 20.29 20.29 20.29c5.197 0 10.39-1.981 14.36-5.943l193.6-193.7c11.44-11.45 17.74-26.67 17.74-42.84c0-28.36-21.55-60.03-60.56-60.03c-15.7 0-31.41 5.727-42.86 17.17L113.6 283.6c-19.05 19.06-29.54 44.39-29.54 71.34c0 47.27 35.91 99.93 100.9 99.93c26.13 0 52.28-9.52 71.34-28.57l159.5-159.6c5.479-5.481 12.66-8.221 19.83-8.221c14.98 0 28.05 12.07 28.05 28.06c0 7.18-2.74 14.36-8.219 19.84l-159.5 159.6C266.3 495.7 226.9 512 184.1 512z"]],"plus":[448,512,["M432 256c0 17.69-14.33 32.01-32 32.01H256v144c0 17.69-14.33 31.99-32 31.99s-32-14.3-32-31.99v-144H48c-17.67 0-32-14.32-32-32.01s14.33-31.99 32-31.99H192v-144c0-17.69 14.33-32.01 32-32.01s32 14.32 32 32.01v144h144C417.7 224 432 238.3 432 256z"]],"robot":[640,512,["M9.375 233.4C3.375 239.4 0 247.5 0 256v128c0 8.5 3.375 16.62 9.375 22.62S23.5 416 32 416h32V224H32C23.5 224 15.38 227.4 9.375 233.4zM464 96H352V32c0-17.62-14.38-32-32-32S288 14.38 288 32v64H176C131.8 96 96 131.8 96 176V448c0 35.38 28.62 64 64 64h320c35.38 0 64-28.62 64-64V176C544 131.8 508.3 96 464 96zM256 416H192v-32h64V416zM224 296C201.9 296 184 278.1 184 256S201.9 216 224 216S264 233.9 264 256S246.1 296 224 296zM352 416H288v-32h64V416zM448 416h-64v-32h64V416zM416 296c-22.12 0-40-17.88-40-40S393.9 216 416 216S456 233.9 456 256S438.1 296 416 296zM630.6 233.4C624.6 227.4 616.5 224 608 224h-32v192h32c8.5 0 16.62-3.375 22.62-9.375S640 392.5 640 384V256C640 247.5 636.6 239.4 630.6 233.4z"]],"sign-out-alt":[512,512,["M96 480h64C177.7 480 192 465.7 192 448S177.7 416 160 416H96c-17.67 0-32-14.33-32-32V128c0-17.67 14.33-32 32-32h64C177.7 96 192 81.67 192 64S177.7 32 160 32H96C42.98 32 0 74.98 0 128v256C0 437 42.98 480 96 480zM504.8 238.5l-144.1-136c-6.975-6.578-17.2-8.375-26-4.594c-8.803 3.797-14.51 12.47-14.51 22.05l-.0918 72l-128-.001c-17.69 0-32.02 14.33-32.02 32v64c0 17.67 14.34 32 32.02 32l128 .001l.0918 71.1c0 9.578 5.707 18.25 14.51 22.05c8.803 3.781 19.03 1.984 26-4.594l144.1-136C514.4 264.4 514.4 247.6 504.8 238.5z"]],"times":[320,512,["M310.6 361.4c12.5 12.5 12.5 32.75 0 45.25C304.4 412.9 296.2 416 288 416s-16.38-3.125-22.62-9.375L160 301.3L54.63 406.6C48.38 412.9 40.19 416 32 416S15.63 412.9 9.375 406.6c-12.5-12.5-12.5-32.75 0-45.25l105.4-105.4L9.375 150.6c-12.5-12.5-12.5-32.75 0-45.25s32.75-12.5 45.25 0L160 210.8l105.4-105.4c12.5-12.5 32.75-12.5 45.25 0s12.5 32.75 0 45.25l-105.4 105.4L310.6 361.4z"]],"user":[448,512,["M224 256c70.7 0 128-57.31 128-128s-57.3-128-128-128C153.3 0 96 57.31 96 128S153.3 256 224 256zM274.7 304H173.3C77.61 304 0 381.6 0 477.3c0 19.14 15.52 34.67 34.66 34.67h378.7C432.5 512 448 496.5 448 477.3C448 381.6 370.4 304 274.7 304z"]],"user-circle":[512,512,["M256 0C114.6 0 0 114.6 0 256s114.6 256 256 256s256-114.6 256-256S397.4 0 256 0zM256 128c39.77 0 72 32.24 72 72S295.8 272 256 272c-39.76 0-72-32.24-72-72S216.2 128 256 128zM256 448c-52.93 0-100.9-21.53-135.7-56.29C136.5 349.9 176.5 320 224 320h64c47.54 0 87.54 29.88 103.7 71.71C356.9 426.5 308.9 448 256 448z"]],"users":[640,512,["M319.9 320c57.41 0 103.1-46.56 103.1-104c0-57.44-46.54-104-103.1-104c-57.41 0-103.1 46.56-103.1 104C215.9 273.4 262.5 320 319.9 320zM369.9 352H270.1C191.6 352 128 411.7 128 485.3C128 500.1 140.7 512 156.4 512h327.2C499.3 512 512 500.1 512 485.3C512 411.7 448.4 352 369.9 352zM512 160c44.18 0 80-35.82 80-80S556.2 0 512 0c-44.18 0-80 35.82-80 80S467.8 160 512 160zM183.9 216c0-5.449 .9824-10.63 1.609-15.91C174.6 194.1 162.6 192 149.9 192H88.08C39.44 192 0 233.8 0 285.3C0 295.6 7.887 304 17.62 304h199.5C196.7 280.2 183.9 249.7 183.9 216zM128 160c44.18 0 80-35.82 80-80S172.2 0 128 0C83.82 0 48 35.82 48 80S83.82 160 128 160zM551.9 192h-61.84c-12.8 0-24.88 3.037-35.86 8.24C454.8 205.5 455.8 210.6 455.8 216c0 33.71-12.78 64.21-33.16 88h199.7C632.1 304 640 295.6 640 285.3C640 233.8 600.6 192 551.9 192z"]],"video":[576,512,["M384 112v288c0 26.51-21.49 48-48 48h-288c-26.51 0-48-21.49-48-48v-288c0-26.51 21.49-48 48-48h288C362.5 64 384 85.49 384 112zM576 127.5v256.9c0 25.5-29.17 40.39-50.39 25.79L416 334.7V177.3l109.6-75.56C546.9 87.13 576 102.1 576 127.5z"]]};
    var maxCss = 550000, maxHtml = 1200000, css = '', rasterBudget = 420000;
    // Modern CSS parsers normalize CSSOM values, but also reject escaped URL spellings/comments;
    // native replay must additionally apply a default-deny CSP and intercept navigations.
    function safeCss(v) {
      return !/[<>]/.test(v) && !/\\|\/\*|(?:url|image-set|image|src|cross-fade|expression)\s*\(|@(?:import|namespace)|-moz-binding|behavior\s*:/i.test(v);
    }
    function declarations(s) {
      var out = '';
      for (var i = 0; i < s.length; i++) {
        var k = s[i], v = s.getPropertyValue(k);
        if (/^(?:--)?[-a-z0-9]+$/i.test(k) && safeCss(v))
          out += k + ':' + v + (s.getPropertyPriority(k) ? '!important' : '') + ';';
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
          if (css.length + rule.length <= maxCss) css += rule + '\n';
        }
      } catch (_) {}
    }
    css += '\n.p72-offline-image-missing{object-fit:contain!important;background:#8882!important;color:transparent!important}i[data-p72-static-icon]::before{content:none!important}';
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
      if (el.matches('.history-item') && historyLinks.has(el)) return historyLinks.get(el);
      if (el.matches('.p72AppTop > button')) return current === '/settings' ? '/' : '/settings';
      if (el.matches('.p72AppRow')) {
        var label = el.querySelector('span');
        return label && Object.prototype.hasOwnProperty.call(paths, label.textContent.trim()) ? paths[label.textContent.trim()] : '';
      }
      if (!el.closest('#sidebar,.cgRail,#cgHeader,#cgAccount,#cgFull')) return '';
      var href = route(el.getAttribute('href'));
      if (href) return href;
      var name = el.getAttribute('title') || el.getAttribute('aria-label') || '';
      if (name === 'Profile' && el.matches('#sidebar .cg-profile')) return '/settings';
      if (el.matches('button.cg-profile') && el.closest('#cgHeader,#sidebar')) return '/settings';
      if (Object.prototype.hasOwnProperty.call(titleMap, name)) return titleMap[name];
      return Object.prototype.hasOwnProperty.call(paths, name) ? paths[name] : '';
    }
    var historyLinks = new WeakMap();
    function mapRows(rootId, rows, label, path) {
      var root = document.getElementById(rootId);
      if (!root) return;
      var els = root.querySelectorAll('.history-item');
      if (els.length !== rows.length) return;
      for (var i = 0; i < rows.length; i++) {
        var title = els[i].querySelector('.cg-history-title');
        if (!title || title.textContent.trim() !== label(rows[i]).trim()) return;
      }
      for (var i = 0; i < rows.length; i++) historyLinks.set(els[i], route(path(rows[i])));
    }
    if (!temp && /^\/groups(?:\/|$)/.test(current) && typeof cgGroupSidebarRows !== 'undefined') {
      var searchEl = document.getElementById('cgHistorySearch');
      var needle = searchEl ? searchEl.value.toLowerCase() : '';
      var groups = cgGroupSidebarRows.slice().sort(function (a, b) { return (b.at || 0) - (a.at || 0); })
        .filter(function (g) { return typeof g.name === 'string' && g.name.toLowerCase().includes(needle); });
      var groupLabel = function (g) { return g.name; };
      var groupPath = function (g) { return '/groups/' + encodeURIComponent(g.id); };
      mapRows('sidebarContent', groups.filter(function (g) { return !g.pinned; }), groupLabel, groupPath);
      mapRows('cgPinnedContent', groups.filter(function (g) { return !!g.pinned; }), groupLabel, groupPath);
    } else if (!temp && typeof conversations !== 'undefined' && Array.isArray(conversations)) {
      var image = /^\/image(?:\?|$)/.test(current);
      var chats = conversations.filter(function (c) { return !!c.imageMode === image && ((c.messages && c.messages.length) || c.title); });
      var chatLabel = function (c) { return String(c.title || 'New chat'); };
      var chatPath = function (c) { return (image ? '/image?id=' : '/c/') + encodeURIComponent(c.id); };
      mapRows('sidebarContent', chats.filter(function (c) { return !c.pinned; }), chatLabel, chatPath);
      mapRows('cgPinnedContent', chats.filter(function (c) { return !!c.pinned; }).sort(function (a,b) {
        return (b.pinUpdatedAt || 0) - (a.pinUpdatedAt || 0);
      }), chatLabel, chatPath);
    }
    var omit = 'script,style,link,base,meta,iframe,frame,object,embed,template,dialog,audio,video,source,track,portal,' +
      'noscript,canvas,select,option,svg image,svg use,svg animate,svg set,svg foreignObject,svg script,' +
      'svg feImage,svg animateTransform,svg animateMotion,#voiceChatModal,#cgAccountDialog,#cgEditPanel,' +
      '#cgDictation,#cgSearchResults,#toast,.toast,.p72-upload-preview,#imagePreview,#p72SidebarNotebook,#cgHistoryMenu';
    var safeTags = /^(?:a|abbr|article|aside|b|blockquote|br|button|caption|circle|code|col|colgroup|dd|details|div|dl|dt|ellipse|em|fieldset|figcaption|figure|footer|form|g|h[1-6]|header|hr|i|img|input|kbd|label|legend|li|line|main|mark|nav|ol|p|path|polygon|polyline|pre|rect|s|section|small|span|strike|strong|sub|summary|sup|svg|table|tbody|td|text|textarea|tfoot|th|thead|time|tr|tspan|u|ul)$/;
    var normalAttrs = /^(?:aria-[a-z-]+|role|class|id|title|alt|width|height|hidden|dir|lang|colspan|rowspan|open|placeholder|type|viewbar|tabindex|data-p72-mode|data-view)$/;
    var svgAttrs = /^(?:viewBox|d|cx|cy|r|x|y|x1|x2|y1|y2|rx|ry|points|transform|fill|fill-opacity|fill-rule|stroke|stroke-width|stroke-linecap|stroke-linejoin|stroke-opacity|stroke-dasharray|opacity|clip-rule|preserveAspectRatio)$/;
    var isSettings = /^\/(?:settings|profile)(?:\/|$)/.test(current);
    var protectedSettings = /^\/settings\/(?:security|billing|personalization|data-controls)$/.test(current) || current === '/profile/edit';
    var offDoc = document.implementation.createHTMLDocument('');
    var nodes = 0;
    var rasterCache = Object.create(null);
    var avatars = [], seenAvatar = Object.create(null);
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
      if (key && Object.prototype.hasOwnProperty.call(rasterCache, key)) {
        tainted = rasterCache[key] === null;
        data = rasterCache[key] || '';
      }
      else if (key && src.complete && src.naturalWidth > 0 && src.naturalHeight > 0 && rasterBudget > 0) {
        try {
          var cv = document.createElement('canvas');
          var side = bounds.width > 0 && bounds.width <= 96 ? 144 : 720;
          var scale = Math.min(1, side / Math.max(src.naturalWidth, src.naturalHeight));
          cv.width = Math.max(1, Math.round(src.naturalWidth * scale));
          cv.height = Math.max(1, Math.round(src.naturalHeight * scale));
          cv.getContext('2d').drawImage(src, 0, 0, cv.width, cv.height);
          data = cv.toDataURL(side <= 144 ? 'image/png' : 'image/webp', .78);
          if (!/^data:image\/(?:webp|png|jpeg);base64,[a-z0-9+/=]+$/i.test(data) || data.length > Math.min(rasterBudget, 160000)) data = '';
          rasterCache[key] = data;
        } catch (e) { tainted = e && e.name === 'SecurityError'; rasterCache[key] = tainted ? null : ''; }
      }
      if (data && data.length <= rasterBudget) {
        dst.setAttribute('src', data);
        rasterBudget -= data.length;
      } else {
        if (!temp && tainted && src.complete && src.naturalWidth > 0 &&
            src.closest('.cgAvatar,.cg-profile,.notice-profile-avatar,.cgGroupAvatar,.cgAccountAvatar,.cg-group-avatar,.message-avatar') &&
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
    function scrub(el, parent, depth) {
      if (++nodes > 13500 || depth > 80) return;
      if (el.nodeType === 3) { parent.appendChild(offDoc.createTextNode(el.nodeValue.slice(0, 32000))); return; }
      if (el.nodeType !== 1 || el.matches(omit)) return;
      var tag = el.localName.toLowerCase(), ns = el.namespaceURI;
      if (!safeTags.test(tag)) return;
      if (el.matches('input') && !el.matches('#cgHistorySearch,.p72AppSearch')) return;
      if (el.matches('textarea') && el.id !== 'userInput') return;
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
      var link = /^(?:a|button|div|span|li)$/.test(tag) ? localLink(el) : '';
      if (link) { dst.setAttribute('data-p72-route', link); addRoute(link); }
      if (el.id === 'cgSidebar' || el.id === 'headerToggle') dst.setAttribute('data-p72-action', 'sidebar-open');
      if (el.id === 'closeSidebar' || el.id === 'backdrop') dst.setAttribute('data-p72-action', 'sidebar-close');
      if (tag === 'button') dst.setAttribute('type', 'button');
      if (tag === 'textarea' || tag === 'input') { dst.setAttribute('readonly', ''); dst.setAttribute('autocomplete', 'off'); }
      if (tag === 'img') embedImage(el, dst);
      if (tag === 'i') {
        var iconClass = Array.prototype.find.call(el.classList, function (n) {
          return n.indexOf('fa-') === 0 && Object.prototype.hasOwnProperty.call(icons, n.slice(3));
        });
        if (iconClass) {
          var spec = icons[iconClass.slice(3)], svgNS = 'http://www.w3.org/2000/svg';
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
      if (tag === 'textarea' || tag === 'input' || (temp && el.id === 'chatContainer')) return;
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
    for (var c = document.body.firstChild; c; c = c.nextSibling) scrub(c, wrap, 0);
    var html = wrap.innerHTML;
    if (html.length > maxHtml || nodes > 13500 || html.indexOf('id="chatContainer"') < 0) return '';
    function classes(e) {
      return Array.prototype.filter.call(e.classList, function (k) { return /^[-a-z0-9_]{1,72}$/i.test(k); }).slice(0, 64).join(' ');
    }
    return JSON.stringify({html:html,css:css,dark:dark,temporary:temp,keys:keys,avatars:avatars,vw:Math.round(innerWidth),rootClass:classes(document.documentElement),bodyClass:classes(document.body),ready:!loading,scrollTop:temp ? 0 : Math.max(0, Math.round(document.getElementById('chatContainer').scrollTop || 0))});
  } catch (_) { return ''; }
})()
