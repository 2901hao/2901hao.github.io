/* 2901班 App（网页版）：消息（私信 + 群聊）/ 通讯录 / 动态 / 通知 / 我。
 * 私信、关注、资料用论坛接口 /api/forum/*；群聊、动态、通知用 /api/social/*。社交接口没部署时自动降级。 */
(function () {
  'use strict';
  var T = window.AppText;
  var $bar = document.getElementById('bar'), $view = document.getElementById('view'), $tabs = document.getElementById('tabs'), $notice = document.getElementById('notice');
  var token = 0, timer = null, social = null, unread = { dm: 0, group: 0, notif: 0 }, offline = false;

  // ---------- 小工具 ----------
  function h(tag, attrs, kids) {
    var n = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) {
      var v = attrs[k];
      if (v === null || v === undefined || v === false) return;
      if (k === 'text') n.textContent = v;
      else if (k === 'class') n.className = v;
      else if (k.slice(0, 2) === 'on') n.addEventListener(k.slice(2), v);
      else n.setAttribute(k, v === true ? '' : v);
    });
    [].concat(kids || []).forEach(function (c) { if (c || c === 0) n.appendChild(typeof c === 'object' ? c : document.createTextNode(String(c))); });
    return n;
  }
  function ls(k) { try { return localStorage.getItem(k) || ''; } catch (e) { return ''; } }
  function lsSet(k, v) { try { if (v) localStorage.setItem(k, v); else localStorage.removeItem(k); } catch (e) {} }
  var enc = encodeURIComponent;
  function dec(s) { try { return decodeURIComponent(s); } catch (e) { return s; } }
  function go(hash) { if (location.hash === hash) route(); else location.hash = hash; }
  function toast(t) { Auth.toast(t); }
  function len(s) { return Array.from(s).length; }
  function av(name, v, size) { var e = Auth.avatar(name || '?', v || '', size || 44); e.className = 'av'; return e; }
  function pad(n) { return n < 10 ? '0' + n : '' + n; }
  function when(ts) {
    var d = new Date(ts), n = new Date(), hm = pad(d.getHours()) + ':' + pad(d.getMinutes());
    if (Date.now() - ts < 60000) return T('time.now');
    if (d.toDateString() === n.toDateString()) return hm;
    if (d.toDateString() === new Date(n - 86400000).toDateString()) return T('time.yday') + ' ' + hm;
    return (d.getFullYear() === n.getFullYear() ? '' : d.getFullYear() + '-') + (d.getMonth() + 1) + '-' + d.getDate() + ' ' + hm;
  }
  function ic(name, size, cls) {
    var NS = 'http://www.w3.org/2000/svg', sv = document.createElementNS(NS, 'svg'), p = document.createElementNS(NS, 'path');
    sv.setAttribute('viewBox', '0 0 24 24'); sv.setAttribute('aria-hidden', 'true'); sv.setAttribute('class', 'mi' + (cls ? ' ' + cls : ''));
    if (size) { sv.setAttribute('width', size); sv.setAttribute('height', size); }
    p.setAttribute('d', (window.AppIcons && AppIcons[name]) || ''); sv.appendChild(p); return sv;
  }
  function badge(n) { return n > 0 ? h('b', { class: 'badge', text: n > 99 ? '99+' : String(n) }) : null; }
  function empty(icon, text, retry) { return h('div', { class: 'empty' }, [h('div', { text: text }), retry ? h('button', { class: 'btn', type: 'button', style: 'margin-top:14px', text: T('retry'), onclick: retry }) : null]); }
  function copyText(s) { if (navigator.clipboard) navigator.clipboard.writeText(s).then(function () { toast(T('copied')); }, function () {}); }

  // ---------- 接口 ----------
  function call(path, payload) { return Auth.api(path, payload).catch(function () { return { status: 0, body: {} }; }); }
  function f(name, p) { return call('/api/forum/' + name, p); }
  function s(name, p) {
    if (social === false) return Promise.resolve({ status: 404, body: { code: 'nosocial', error: T('nosocial') } });
    return call('/api/social/' + name, p);
  }
  function good(r) { return r.body && r.body.ok; }
  function err(r) {
    var b = r.body || {};
    if (r.status === 0) return T('offline');
    if (r.status === 404 && b.error === 'not found') return T('needBackend');
    return b.error ? b.error + (b.nouser || '') : T('fail');
  }
  function report(r) { if (!good(r) && r.status !== 401) toast(err(r)); return good(r); }
  /* 社交接口是否已经部署：没部署时那个地址不带跨域头，所以单独探测，不能走会切换线路的 ApiBase.fetch */
  function probe() {
    return ApiBase.ready.then(function () {
      var base = ApiBase.get();
      return fetch(base + '/api/social/ping', { cache: 'no-store' }).then(function (r) { return r.json(); }).then(function (j) { return !!j.social; }).catch(function () {
        return fetch(base + '/api/ping', { cache: 'no-store' }).then(function (r) { return r.ok ? false : null; }, function () { return null; });
      });
    }).then(function (v) { var changed = v !== social; social = v; paintNotice(); return changed; });
  }
  function paintNotice() {
    var t = offline ? T('offline') : social === false && Auth.isLoggedIn() ? T('nosocial') : '';
    $notice.textContent = t; $notice.hidden = !t;
  }

  // ---------- 弹层 ----------
  function sheet(title, nodes) {
    var mask = h('div', { class: 'mask' });
    function close() { mask.remove(); document.removeEventListener('keydown', key); }
    function key(e) { if (e.key === 'Escape') close(); }
    var box = h('div', { class: 'sheet', role: 'dialog', 'aria-modal': 'true' }, [title ? h('h3', { text: title }) : null].concat(nodes));
    mask.appendChild(box);
    mask.addEventListener('click', function (e) { if (e.target === mask) close(); });
    document.addEventListener('keydown', key);
    document.body.appendChild(mask);
    return { close: close, box: box };
  }
  function menu(title, items) {
    var sh;
    var nodes = items.filter(Boolean).map(function (it) { return h('button', { class: 'cell' + (it.danger ? ' danger' : ''), type: 'button', text: it.label, onclick: function () { sh.close(); it.run(); } }); });
    nodes.push(h('button', { class: 'cell soft', type: 'button', text: T('cancel'), onclick: function () { sh.close(); } }));
    sh = sheet(title, nodes);
  }
  function prompt2(title, value, max, done, area) {
    var inp = h(area ? 'textarea' : 'input', { class: 'field', maxlength: String(max * 2), rows: area ? '4' : null });
    inp.value = value || '';
    var sh;
    function ok() { if (len(inp.value) > max) return toast('≤ ' + max); sh.close(); done(inp.value.trim()); }
    if (!area) inp.addEventListener('keydown', function (e) { if (e.key === 'Enter' && !e.isComposing) ok(); });
    sh = sheet(title, [h('div', { class: 'pad' }, [inp]), h('button', { class: 'btn primary block', type: 'button', text: T('ok'), onclick: ok })]);
    inp.focus();
  }
  function confirm2(title, text, run) { Auth.confirmBox(title, text, T('ok'), true).then(function (ok) { if (ok) run(); }); }

  // ---------- 图片 ----------
  function compress(file) {
    var MAX = 2 * 1024 * 1024;
    return new Promise(function (res, rej) {
      if (file.type === 'image/gif' && file.size <= MAX) return res(file);
      var url = URL.createObjectURL(file), img = new Image();
      img.onerror = function () { URL.revokeObjectURL(url); rej(new Error('image')); };
      img.onload = function () {
        URL.revokeObjectURL(url);
        var k = Math.min(1, 1600 / Math.max(img.naturalWidth, img.naturalHeight));
        var c = document.createElement('canvas'); c.width = Math.round(img.naturalWidth * k); c.height = Math.round(img.naturalHeight * k);
        var g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(img, 0, 0, c.width, c.height);
        (function tryQ(q) { c.toBlob(function (b) { if (!b) return rej(new Error('image')); if (b.size <= MAX || q < .4) res(b); else tryQ(q - .15); }, 'image/jpeg', q); })(.86);
      };
      img.src = url;
    });
  }
  function upload(file) {
    return compress(file).then(function (blob) {
      return new Promise(function (res, rej) {
        var rd = new FileReader();
        rd.onerror = rej;
        rd.onload = function () { res({ b64: String(rd.result).split(',')[1] || '', blob: blob }); };
        rd.readAsDataURL(blob);
      });
    }).then(function (x) {
      return ApiBase.fetch('/api/forum/drive_upload', {
        method: 'POST', body: x.b64,
        headers: { 'Content-Type': 'text/plain', 'X-Drive': enc(JSON.stringify({ token: Auth.token(), size: x.blob.size, mime: x.blob.type || 'image/jpeg', kind: 'img' })) }
      }).then(function (r) { return r.json(); });
    }).then(function (d) { if (!d.ok) throw new Error(d.error || T('fail')); return d.id; });
  }
  var blobs = {};
  /* 私聊里的文件附件：取回后保存到本机（以前要跳到旧的论坛私信页） */
  function saveFile(a) {
    ApiBase.fetch('/api/forum/drive_get', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token: Auth.token(), id: a.id }) })
      .then(function (r) { if (!r.ok) throw new Error('file'); return r.blob(); })
      .then(function (b) { var u = URL.createObjectURL(b), x = h('a', { href: u, download: a.name }); document.body.appendChild(x); x.click(); x.remove(); setTimeout(function () { URL.revokeObjectURL(u); }, 20000); })
      .catch(function () { toast(T('chat.fileFail')); });
  }
  function picture(id, cls) {
    var img = h('img', { class: cls, alt: T('chat.image') });
    blobs[id] = blobs[id] || ApiBase.fetch('/api/forum/drive_get', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token: Auth.token(), id: id }) })
      .then(function (r) { if (!r.ok) throw new Error('img'); return r.blob(); }).then(function (b) { return URL.createObjectURL(b); });
    blobs[id].then(function (u) { img.src = u; }, function () { delete blobs[id]; });
    img.addEventListener('click', function (e) {
      e.stopPropagation(); if (!img.src) return;
      var v = h('div', { class: 'viewer' }, [h('img', { src: img.src, alt: '' })]);
      v.onclick = function () { v.remove(); }; document.body.appendChild(v);
    });
    return img;
  }
  function picker(max) {   // 选图 + 缩略图
    var files = [];
    var input = h('input', { type: 'file', accept: 'image/*', multiple: max > 1, hidden: true });
    var thumbs = h('div', { class: 'thumbs' });
    function draw() {
      thumbs.textContent = '';
      files.forEach(function (fl, i) { thumbs.appendChild(h('div', { class: 'th' }, [h('img', { src: fl.url, alt: '' }), h('button', { type: 'button', 'aria-label': T('delete'), text: '×', onclick: function () { files.splice(i, 1); draw(); } })])); });
    }
    input.onchange = function () {
      Array.prototype.slice.call(input.files).forEach(function (fl) { if (max === 1) files = []; if (files.length < max) files.push({ file: fl, url: URL.createObjectURL(fl) }); });
      input.value = ''; draw();
    };
    return {
      input: input, thumbs: thumbs, open: function () { input.click(); }, count: function () { return files.length; }, clear: function () { files = []; draw(); },
      uploadAll: function () { var ids = []; return files.reduce(function (p, fl) { return p.then(function () { if (fl.id) { ids.push(fl.id); return; } return upload(fl.file).then(function (id) { fl.id = id; ids.push(id); }); }); }, Promise.resolve()).then(function () { return ids; }); }
    };
  }

  // ---------- 顶栏 / 底栏 ----------
  var TABS = ['chats', 'contacts', 'forum', 'me'];
  var TAB_ICON = { chats: ['chat_bubble_o', 'chat_bubble'], contacts: ['people_o', 'people'], moments: ['explore_o', 'explore'], forum: ['forum_o', 'forum'], me: ['person_o', 'person'] };
  function drawTabs(on) {
    $tabs.textContent = ''; $tabs.hidden = !on || !Auth.isLoggedIn();
    TABS.forEach(function (k) {
      var n = k === 'chats' ? unread.dm + unread.group : 0;
      $tabs.appendChild(h('a', { href: '#/' + k, class: on === k ? 'on' : '', 'data-k': k, 'aria-current': on === k ? 'page' : null }, [ic(TAB_ICON[k][on === k ? 1 : 0]), h('span', { text: T('tab.' + k) }), badge(n)]));
    });
  }
  function header(title, opts) {
    opts = opts || {};
    $bar.textContent = '';
    var left = h('div', { class: 'side l' }, opts.back ? [h('button', { class: 'ib', type: 'button', 'aria-label': 'back', onclick: function () { if (history.length > 1) history.back(); else go(opts.back); } }, [ic('arrow_back')])] : []);
    var acts = (opts.actions || []).slice();
    if (opts.bell) acts.push({ ic: 'notifications_o', label: T('tab.notifs'), run: function () { go('#/notifs'); }, badge: unread.notif });
    var right = h('div', { class: 'side' }, acts.map(function (a) { return h('button', { class: 'ib' + (a.txt ? ' txt' : ''), type: 'button', 'aria-label': a.label, title: a.label, onclick: a.run }, a.ic ? [ic(a.ic), a.badge ? badge(a.badge) : null] : a.icon); }));
    $bar.appendChild(left); $bar.appendChild(h('h1', { text: title })); $bar.appendChild(right);
    document.title = title + ' · ' + T('app.name');
  }
  function fab(icon, label, run) { return h('button', { class: 'fab', type: 'button', 'aria-label': label, title: label, onclick: run }, [ic(icon)]); }
  function page(nodes) { $view.textContent = ''; [].concat(nodes).forEach(function (n) { if (n) $view.appendChild(n); }); $view.scrollTop = 0; }
  function every(ms, fn) { clearInterval(timer); timer = setInterval(function () { if (!document.hidden) fn(); }, ms); }

  // ---------- 消息列表 ----------
  function pins() { try { return JSON.parse(ls('app_pins_' + Auth.user()) || '[]'); } catch (e) { return []; } }
  function togglePin(key) { var p = pins(), i = p.indexOf(key); if (i >= 0) p.splice(i, 1); else p.push(key); lsSet('app_pins_' + Auth.user(), JSON.stringify(p)); }
  function draftKey(key) { return 'app_draft_' + Auth.user() + '_' + key; }
  function sysText(m) {
    var d = m.sys || {};
    return T('sys.' + d.t, { by: d.by, users: (d.users || []).join('、'), name: d.name });
  }
  function chatsView() {
    var my = token, rows = [], q = '';
    header(T('app.name'), { bell: true });
    var search = h('input', { class: 'field', type: 'search', placeholder: T('search') });
    var list = h('div', { class: 'group' }, [empty('⏳', T('loading'))]);
    search.oninput = function () { q = search.value.trim().toLowerCase(); draw(); };
    page([h('div', { class: 'search' }, [search]), list, fab('add', T('chat.new'), newChatMenu)]);
    function draw() {
      list.textContent = '';
      var pinned = pins();
      var shown = rows.filter(function (r) { return !q || r.title.toLowerCase().indexOf(q) >= 0; })
        .sort(function (a, b) { return (pinned.indexOf(b.key) >= 0) - (pinned.indexOf(a.key) >= 0) || b.at - a.at; });
      if (!shown.length) return list.appendChild(empty('💬', T('chat.empty')));
      shown.forEach(function (r) {
        var draft = ls(draftKey(r.key));
        var cell = h('a', { class: 'cell' + (pinned.indexOf(r.key) >= 0 ? ' pinned' : ''), href: r.href }, [
          r.group ? h('span', { class: 'ic', style: 'width:46px;height:46px' }, [ic('group')]) : av(r.title, r.av, 46),
          h('div', { class: 'mid' }, [
            h('div', {}, [h('span', { class: 'title one', text: r.title }), h('span', { class: 'soft end', text: when(r.at) })]),
            h('div', {}, [h('span', { class: 'soft one', style: 'flex:1', text: draft ? T('draft') + draft : r.preview }), r.muted ? ic('notifications_off', 15, 'soft') : null, pinned.indexOf(r.key) >= 0 ? ic('push_pin', 15, 'pin') : null, badge(r.unread)])])
        ]);
        cell.addEventListener('contextmenu', function (e) { e.preventDefault(); menu(r.title, [{ label: T(pinned.indexOf(r.key) >= 0 ? 'chat.unpin' : 'chat.pin'), run: function () { togglePin(r.key); draw(); } }]); });
        list.appendChild(cell);
      });
    }
    function load() {
      Promise.all([f('dm_list'), social === false ? Promise.resolve({ body: { ok: true, groups: [] } }) : s('group_list')]).then(function (res) {
        if (my !== token) return;
        var dm = res[0], gr = res[1];
        if (!good(dm)) { if (dm.status !== 401 && !rows.length) { list.textContent = ''; list.appendChild(empty('📡', err(dm), load)); } return; }
        rows = dm.body.convs.map(function (c) {
          var body = c.last.body || T('chat.file');
          return { key: 'u:' + c.peer, title: c.peer, av: c.av, at: c.last.created_at, unread: c.unread, href: '#/chat/u/' + enc(c.peer),
            preview: c.last.recalled ? (c.last.mine ? T('chat.recalled.mine') : T('chat.recalled.other', { n: c.peer })) : (c.last.mine ? T('you') : '') + body };
        });
        if (good(gr)) rows = rows.concat(gr.body.groups.map(function (g) {
          var m = g.last, text = '';
          if (m) text = m.kind === 'sys' ? sysText(m) : m.recalled ? T('chat.recalled.other', { n: m.sender }) : m.sender + '：' + (m.body || T('chat.image'));
          return { key: 'g:' + g.id, group: true, title: g.name, at: g.last_at, unread: g.unread, muted: g.muted, href: '#/chat/g/' + g.id, preview: text };
        }));
        unread.dm = dm.body.convs.reduce(function (n, c) { return n + c.unread; }, 0);
        if (good(gr)) unread.group = gr.body.groups.reduce(function (n, g) { return n + (g.muted ? 0 : g.unread); }, 0);
        drawTabs('chats'); draw();
      });
    }
    load(); every(6000, load);
  }
  function newChatMenu() {
    menu(null, [{ label: T('chat.new'), run: function () { go('#/contacts'); } }, social ? { label: T('chat.newGroup'), run: function () { go('#/newgroup'); } } : null]);
  }

  // ---------- 聊天窗口（私信和群聊共用） ----------
  var EMOJI = '😀 😄 😁 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😜 🤪 😎 🤓 🥳 😏 😒 😞 😔 😟 😢 😭 😤 😠 😡 🤯 😳 🥵 🥶 😱 🤗 🤔 🤭 🤫 😶 😐 🙄 😴 🤤 😷 🤒 👍 👎 👌 ✌️ 🤝 👏 🙏 💪 ❤️ 💔 🔥 ✨ 🎉 🎂 🌹 ⚽ 🏀 🏆 📚 ✏️ 🍔 🍉'.split(' ');
  function chatView(isGroup, id) {
    var my = token, key = (isGroup ? 'g:' : 'u:') + id, me = Auth.user();
    var firstId = 0, lastId = 0, peerRead = 0, items = {}, lastAt = 0, group = null, peerAv = null, busy = false;
    var older = h('button', { class: 'btn block', type: 'button', text: T('chat.older'), hidden: true });
    var listEl = h('div', {}), msgs = h('div', { class: 'msgs' }, [older, listEl]);
    var ta = h('textarea', { rows: '1', placeholder: T('chat.ph'), 'aria-label': T('chat.ph'), maxlength: '1000' });
    ta.value = ls(draftKey(key));
    var pic = picker(1);
    var emoji = h('div', { class: 'emoji', hidden: true }, EMOJI.map(function (e) { return h('button', { type: 'button', text: e, onclick: function () { var a = ta.selectionStart, b = ta.selectionEnd; ta.value = ta.value.slice(0, a) + e + ta.value.slice(b); ta.selectionStart = ta.selectionEnd = a + e.length; grow(); } }); }));
    var send = h('button', { class: 'ib send', type: 'button', 'aria-label': T('chat.send'), title: T('chat.send') }, [ic('send')]);
    var composer = h('div', { class: 'composer' }, [pic.thumbs, pic.input, h('div', { class: 'line' }, [
      h('button', { class: 'ib', type: 'button', 'aria-label': 'emoji', onclick: function () { emoji.hidden = !emoji.hidden; } }, [ic('mood')]), ta,
      h('button', { class: 'ib', type: 'button', 'aria-label': T('m.img'), onclick: pic.open }, [ic('image')]), send]), emoji]);
    page([h('div', { class: 'chatwrap' }, [msgs, composer])]);
    function title() {
      header(isGroup ? (group ? group.name : T('c.groups')) : id, { back: '#/chats', actions: [{ ic: 'more_vert', label: T('more'), run: function () {
        if (isGroup) return go('#/group/' + id);
        menu(id, [{ label: T('chat.profile'), run: function () { go('#/u/' + enc(id)); } },
          { label: T(pins().indexOf(key) >= 0 ? 'chat.unpin' : 'chat.pin'), run: function () { togglePin(key); } },
          { label: T('chat.clear'), danger: true, run: function () { confirm2(T('chat.clear'), T('chat.clearQ'), function () { f('dm_clear', { with: id }).then(function (r) { if (report(r)) route(); }); }); } }]);
      } }] });
    }
    title();
    function grow() { ta.style.height = 'auto'; ta.style.height = Math.min(120, ta.scrollHeight + 2) + 'px'; lsSet(draftKey(key), ta.value); }
    ta.addEventListener('input', grow);
    ta.addEventListener('keydown', function (e) { if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && matchMedia('(pointer:fine)').matches) { e.preventDefault(); doSend(); } });
    function node(m) {
      var wrap = h('div', { 'data-id': String(m.id) });
      if (m.showTime) wrap.appendChild(h('div', { class: 'stamp', text: when(m.created_at) }));
      if (m.kind === 'sys') { wrap.appendChild(h('div', { class: 'sysmsg', text: sysText(m) })); return wrap; }
      var sender = isGroup ? m.sender : (m.mine ? me : id);
      if (m.recalled) { wrap.appendChild(h('div', { class: 'sysmsg', text: m.mine ? T('chat.recalled.mine') : T('chat.recalled.other', { n: sender }) })); return wrap; }
      var recallMs = isGroup ? 120000 : 600000;
      function actions() {
        menu(null, [m.body ? { label: T('copy'), run: function () { copyText(m.body); } } : null,
          !isGroup && !m.mine ? { label: T('chat.report'), danger: true, run: function () {
            prompt2(T('chat.reportAsk'), '', 200, function (reason) { f('dm_report', { with: id, ids: [m.id], reason: reason }).then(function (r) { if (report(r)) toast(T('chat.reportDone')); }); }, true);
          } } : null,
          m.mine && Date.now() - m.created_at < recallMs ? { label: T('chat.recall'), danger: true, run: function () {
            (isGroup ? s('group_recall', { id: m.id }) : f('dm_recall', { id: m.id })).then(function (r) { if (report(r)) { m.recalled = true; redraw(m.id); } });
          } } : null]);
      }
      var col = h('div', { class: 'col' });
      if (isGroup && !m.mine) col.appendChild(h('div', { class: 'nm', text: m.sender }));
      if (m.body) col.appendChild(h('div', { class: 'bub', text: m.body, onclick: function () { if (!String(window.getSelection())) actions(); } }));
      (m.atts || []).forEach(function (a) {
        if (a.kind === 'img') col.appendChild(picture(a.id, 'pic'));
        else col.appendChild(h('button', { class: 'bub', type: 'button', onclick: function () { saveFile(a); } }, [ic('attach_file', 16), a.name]));
      });
      if (m.mine && m.atts && m.atts.length && !m.body && Date.now() - m.created_at < recallMs) col.appendChild(h('button', { class: 'ib txt', type: 'button', text: T('chat.recall'), onclick: actions }));
      if (!isGroup && m.mine && m.id <= peerRead) col.appendChild(h('div', { class: 'st', text: T('chat.read') }));
      var a = h('a', { href: '#/u/' + enc(sender), 'aria-label': sender }, [av(sender, m.mine ? (Auth.myAvatarVersion() !== '0' ? Auth.myAvatarVersion() : '') : (isGroup ? m.av : peerAv), 38)]);
      wrap.appendChild(h('div', { class: 'msg' + (m.mine ? ' mine' : '') }, [a, col]));
      return wrap;
    }
    function redraw(mid) { var it = items[mid]; if (!it) return; var n = node(it.m); it.el.replaceWith(n); it.el = n; }
    function add(arr, prepend) {
      var near = msgs.scrollHeight - msgs.scrollTop - msgs.clientHeight < 90;
      var frag = document.createDocumentFragment(), prev = prepend ? 0 : lastAt, added = 0;
      arr.forEach(function (m) {
        if (items[m.id]) return;
        m.showTime = m.created_at - prev > 5 * 60000; prev = m.created_at;
        var n = node(m); items[m.id] = { m: m, el: n }; frag.appendChild(n); added++;
        lastId = Math.max(lastId, m.id); firstId = firstId ? Math.min(firstId, m.id) : m.id;
      });
      if (prepend) { var from = msgs.scrollHeight - msgs.scrollTop; listEl.insertBefore(frag, listEl.firstChild); msgs.scrollTop = msgs.scrollHeight - from; }
      else { lastAt = prev; listEl.appendChild(frag); if (added && near) { msgs.scrollTop = msgs.scrollHeight; setTimeout(function () { msgs.scrollTop = msgs.scrollHeight; }, 250); } }
    }
    function req(p) { return isGroup ? s('group_messages', Object.assign({ id: +id }, p)) : f('dm_messages', Object.assign({ with: id }, p)); }
    function apply(d) {
      if (isGroup) {
        var renamed = !group || group.name !== d.group.name; group = d.group; if (renamed) title();
        (d.recalled || []).forEach(function (mid) { var it = items[mid]; if (it && !it.m.recalled) { it.m.recalled = true; redraw(mid); } });
      } else {
        peerAv = d.peer.av;
        if (d.peer_read > peerRead) { var old = peerRead; peerRead = d.peer_read; Object.keys(items).forEach(function (k) { if (items[k].m.mine && +k > old && +k <= peerRead) redraw(+k); }); }
      }
    }
    function poll() {
      if (busy || my !== token) return; busy = true;
      req({ after: lastId }).then(function (r) { busy = false; if (my !== token || !good(r)) return; apply(r.body); add(r.body.messages); });
    }
    function first() {
      req({}).then(function (r) {
        if (my !== token) return;
        if (!good(r)) { if (r.status !== 401) { listEl.textContent = ''; listEl.appendChild(empty('📡', err(r), function () { route(); })); } return; }
        apply(r.body); add(r.body.messages); msgs.scrollTop = msgs.scrollHeight; older.hidden = !r.body.hasMore;
        every(4000, poll); setTimeout(tick, 400);
      });
    }
    older.onclick = function () { older.disabled = true; req({ before: firstId }).then(function (r) { older.disabled = false; if (my !== token || !good(r)) return; add(r.body.messages, true); older.hidden = !r.body.hasMore; }); };
    function doSend() {
      var v = ta.value.trim();
      if (send.disabled || (!v && !pic.count())) return;
      if (len(v) > 500) return toast('≤ 500');
      send.disabled = true;
      pic.uploadAll().then(function (att) {
        return isGroup ? s('group_send', { id: +id, body: v, att: att }) : f('dm_send', { to: id, body: v, att: att });
      }).then(function (r) {
        send.disabled = false;
        if (my !== token) return;
        if (report(r)) { ta.value = ''; grow(); pic.clear(); emoji.hidden = true; msgs.scrollTop = msgs.scrollHeight; busy = false; poll(); }
      }).catch(function (e) { send.disabled = false; toast(e.message || T('fail')); });
    }
    send.onclick = doSend;
    first();
  }

  // ---------- 通讯录 ----------
  function userCell(u, right, href) {
    return h(href === false ? 'label' : 'a', { class: 'cell' + (href === false ? ' check' : ''), href: href === false ? null : href || '#/u/' + enc(u.username) }, [
      right && href === false ? right : null, av(u.username, u.av, 40), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title name', text: u.username })])]), href !== false ? right : null]);
  }
  function contactsView(kind) {
    var my = token;
    header(T('tab.contacts'), { bell: true });
    var search = h('input', { class: 'field', type: 'search', placeholder: T('c.find') });
    var found = h('div', { class: 'group', hidden: true }), list = h('div', { class: 'group' }, [empty('⏳', T('loading'))]);
    var seg = h('div', { class: 'seg' }, ['following', 'followers', 'groups'].map(function (k) { return h('a', { class: kind === k ? 'on' : '', href: '#/contacts/' + k, text: T('c.' + k) }); }));
    var timer2 = null;
    search.oninput = function () {
      clearTimeout(timer2);
      var q = search.value.trim();
      if (!q) { found.hidden = true; return; }
      timer2 = setTimeout(function () { f('user_search', { q: q }).then(function (r) {
        if (my !== token || !good(r) || search.value.trim() !== q) return;
        found.textContent = ''; found.hidden = false;
        r.body.users.forEach(function (u) { found.appendChild(userCell(u)); });
        if (!r.body.users.length) found.appendChild(empty('🔍', T('c.empty')));
      }); }, 300);
    };
    page([h('div', { class: 'search' }, [search]), found, seg, list]);
    if (kind === 'groups') return s('group_list').then(function (r) {
      if (my !== token) return; list.textContent = '';
      if (!good(r)) return list.appendChild(empty('📡', err(r)));
      if (!r.body.groups.length) list.appendChild(empty('👥', T('c.empty')));
      r.body.groups.forEach(function (g) { list.appendChild(h('a', { class: 'cell', href: '#/chat/g/' + g.id }, [h('span', { class: 'ic' }, [ic('group')]), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title one', text: g.name }), h('span', { class: 'soft', text: T('g.count', { n: g.members }) })])])])); });
    });
    var offset = 0;
    (function load() {
      f('follow_list', { name: Auth.user(), kind: kind, offset: offset }).then(function (r) {
        if (my !== token) return;
        if (!offset) list.textContent = '';
        if (!good(r)) return list.appendChild(empty('📡', err(r)));
        r.body.users.forEach(function (u) { list.appendChild(userCell(u)); });
        offset += r.body.users.length;
        if (!offset) list.appendChild(empty('🙂', T('c.empty')));
        if (r.body.hasMore) { var b = h('button', { class: 'btn block', type: 'button', text: T('more'), onclick: function () { b.remove(); load(); } }); list.appendChild(b); }
      });
    })();
  }
  /* 选人：关注的人 + 搜索，返回已选名单 */
  function memberPicker(exclude) {
    var chosen = {}, box = h('div', { class: 'group' });
    var search = h('input', { class: 'field', type: 'search', placeholder: T('c.find') });
    function render(users) {
      box.textContent = '';
      var names = users.map(function (u) { return u.username; });
      Object.keys(chosen).forEach(function (n) { if (names.indexOf(n) < 0) users.unshift(chosen[n]); });
      users.filter(function (u) { return u.username !== Auth.user() && exclude.indexOf(u.username) < 0; }).forEach(function (u) {
        var c = h('input', { type: 'checkbox' }); c.checked = !!chosen[u.username];
        c.onchange = function () { if (c.checked) chosen[u.username] = u; else delete chosen[u.username]; };
        box.appendChild(userCell(u, c, false));
      });
      if (!box.firstChild) box.appendChild(empty('🔍', T('c.empty')));
    }
    var t2 = null, seq = 0;
    function load() {
      var q = search.value.trim(), n = ++seq;
      (q ? f('user_search', { q: q }) : f('follow_list', { name: Auth.user(), kind: 'following' })).then(function (r) { if (n === seq && good(r)) render(r.body.users.slice()); });
    }
    search.oninput = function () { clearTimeout(t2); t2 = setTimeout(load, 300); };
    load();
    return { el: h('div', {}, [h('div', { class: 'search' }, [search]), box]), names: function () { return Object.keys(chosen); } };
  }
  function newGroupView() {
    header(T('chat.newGroup'), { back: '#/chats' });
    var name = h('input', { class: 'field', maxlength: '30', placeholder: T('g.name') });
    var mp = memberPicker([]);
    var btn = h('button', { class: 'btn primary block', type: 'button', text: T('g.create') });
    btn.onclick = function () {
      btn.disabled = true;
      var members = mp.names();
      s('group_create', { name: name.value.trim() || [Auth.user()].concat(members).slice(0, 3).join('、').slice(0, 30), members: members }).then(function (r) { btn.disabled = false; if (report(r)) location.replace('#/chat/g/' + r.body.id); });
    };
    page([h('div', { class: 'pad' }, [name]), h('div', { class: 'sec', text: T('g.pick') }), mp.el, btn]);
  }
  function groupView(gid) {
    var my = token;
    header(T('g.info'), { back: '#/chat/g/' + gid });
    page(empty('⏳', T('loading')));
    s('group_info', { id: gid }).then(function (r) {
      if (my !== token) return;
      if (!good(r)) return page(empty('📡', err(r)));
      var g = r.body.group, own = g.owner === Auth.user(), key = 'g:' + gid;
      function act(name, p, then) { s(name, Object.assign({ id: gid }, p)).then(function (x) { if (report(x)) (then || route)(); }); }
      function cell(label, value, run) { return h(run ? 'button' : 'div', { class: 'cell', type: run ? 'button' : null, onclick: run }, [h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title', text: label })]), value ? h('div', { class: 'soft name', style: 'white-space:pre-wrap', text: value }) : null]), run ? ic('chevron_right', 20, 'soft') : null]); }
      var members = h('div', { class: 'group' }, r.body.members.map(function (u) {
        var right = u.username === g.owner ? h('span', { class: 'soft', text: T('g.owner') }) : own ? h('button', { class: 'btn', type: 'button', text: T('g.kick'), onclick: function (e) { e.preventDefault(); confirm2(T('g.kick'), u.username, function () { act('group_kick', { user: u.username }); }); } }) : null;
        return userCell(u, right);
      }));
      var leave = function () { go('#/chats'); };
      page([
        h('div', { class: 'group' }, [
          cell(T('g.name'), g.name, own ? function () { prompt2(T('g.rename'), g.name, 30, function (v) { act('group_update', { name: v }); }); } : null),
          cell(T('g.notice'), g.notice || T('g.noNotice'), own ? function () { prompt2(T('g.notice'), g.notice, 200, function (v) { act('group_update', { notice: v }); }, true); } : null),
          cell(T('g.mute'), g.muted ? '✓' : '—', function () { act('group_mute', { on: !g.muted }); }),
          cell(T(pins().indexOf(key) >= 0 ? 'chat.unpin' : 'chat.pin'), '', function () { togglePin(key); route(); }),
          cell(T('g.invite'), '', function () {
            var mp = memberPicker(r.body.members.map(function (u) { return u.username; })), sh;
            sh = sheet(T('g.invite'), [mp.el, h('button', { class: 'btn primary block', type: 'button', text: T('ok'), onclick: function () { var n = mp.names(); sh.close(); if (n.length) act('group_invite', { users: n }); } })]);
          })]),
        h('div', { class: 'sec', text: T('g.members', { n: r.body.members.length }) }), members,
        h('div', { class: 'group' }, [
          h('button', { class: 'cell danger', type: 'button', text: T('g.leave'), onclick: function () { confirm2(T('g.leave'), T('g.confirm'), function () { act('group_leave', {}, leave); }); } }),
          own ? h('button', { class: 'cell danger', type: 'button', text: T('g.dissolve'), onclick: function () { confirm2(T('g.dissolve'), T('g.confirm'), function () { act('group_dissolve', {}, leave); }); } }) : null])
      ]);
    });
  }

  // ---------- 动态 ----------
  function rich(text) {   // #话题# 和 @同学 变成链接（只插入文本节点，不解析 HTML）
    var el = h('div', { class: 'text' }), re = /#([^#\n]{1,20})#|@([^\s@#:：,，。.!！?？;；、]{1,32})/g, last = 0, m;
    while ((m = re.exec(text))) {
      el.appendChild(document.createTextNode(text.slice(last, m.index)));
      el.appendChild(h('a', { href: m[1] ? '#/moments/tag/' + enc(m[1].trim()) : '#/u/' + enc(m[2]), text: m[0] }));
      last = re.lastIndex;
    }
    el.appendChild(document.createTextNode(text.slice(last)));
    return el;
  }
  function imgGrid(atts) { return atts && atts.length ? h('div', { class: 'grid' + (atts.length === 1 ? ' one-img' : '') }, atts.map(function (a) { return picture(a.id, ''); })) : null; }
  function momentCard(m, detail) {
    var el = h('article', { class: 'moment' });
    function refresh() { s('moment_get', { id: m.id }).then(function (r) { if (good(r)) { m = r.body.moment; if (!detail) m.comments = m.comments.slice(-3); draw(); } }); }
    function comment(replyTo) {
      prompt2(replyTo ? T('m.reply', { n: replyTo.author }) : T('m.comment'), '', 300, function (v) { if (v) s('moment_comment', { id: m.id, body: v, reply_to: replyTo ? replyTo.id : 0 }).then(function (r) { if (report(r)) refresh(); }); }, true);
    }
    function draw() {
      el.textContent = '';
      var rp = m.repost;
      var box = null;
      if (m.likers.length || m.comments.length) {
        box = h('div', { class: 'comments' }, [
          m.likers.length ? h('div', { class: 'likers', text: '♥ ' + m.likers.join('，') + (m.like_count > m.likers.length ? ' …' : '') }) : null
        ]);
        m.comments.forEach(function (c) {
          box.appendChild(h('div', { class: 'c', onclick: function () { menu(c.author + '：' + c.body.slice(0, 40), [{ label: T('m.reply', { n: c.author }), run: function () { comment(c); } }, { label: T('copy'), run: function () { copyText(c.body); } }, c.can_delete ? { label: T('delete'), danger: true, run: function () { s('moment_comment_delete', { id: c.id }).then(function (r) { if (report(r)) refresh(); }); } } : null]); } },
            [h('b', { text: c.author }), c.reply_to ? T('m.replied') : '', c.reply_to ? h('b', { text: c.reply_to }) : null, '：' + c.body]));
        });
        if (m.comment_count > m.comments.length) box.appendChild(h('a', { class: 'soft', href: '#/m/' + m.id, text: T('m.all.comments', { n: m.comment_count }) }));
      }
      el.appendChild(h('a', { href: '#/u/' + enc(m.author), 'aria-label': m.author }, [av(m.author, m.av, 42)]));
      el.appendChild(h('div', { class: 'mbody' }, [
        h('a', { class: 'author', href: '#/u/' + enc(m.author), text: m.author }),
        h('a', { class: 'soft', style: 'display:block', href: '#/m/' + m.id, text: when(m.created_at) + (m.vis !== 'public' ? ' · ' + T('m.vis.' + m.vis) : '') }),
        m.body ? rich(m.body) : rp ? h('div', { class: 'text soft', text: T('m.reposted') }) : null,
        imgGrid(m.atts),
        rp ? h('div', { class: 'quote' }, rp.gone ? [h('span', { class: 'soft', text: T('m.gone') })] : [h('a', { class: 'author', href: '#/m/' + rp.id, text: '@' + rp.author }), rich(rp.body), imgGrid(rp.atts)]) : null,
        h('div', { class: 'acts' }, [
          h('button', { type: 'button', class: m.liked ? 'on' : '', 'aria-pressed': m.liked ? 'true' : 'false', onclick: function () { s('moment_like', { id: m.id, on: !m.liked }).then(function (r) { if (report(r)) refresh(); }); } }, [ic(m.liked ? 'favorite' : 'favorite_o', 18), String(m.like_count || T('m.like'))]),
          h('button', { type: 'button', onclick: function () { comment(null); } }, [ic('mode_comment', 18), String(m.comment_count || T('m.comment'))]),
          m.vis === 'public' ? h('button', { type: 'button', onclick: function () { go('#/compose/' + m.id); } }, [ic('repeat', 18), String(m.repost_count || T('m.repost'))]) : null,
          m.can_delete ? h('button', { type: 'button', onclick: function () { confirm2(T('delete'), T('m.delQ'), function () { s('moment_delete', { id: m.id }).then(function (r) { if (report(r)) { if (detail) history.back(); else el.remove(); } }); }); } }, [ic('delete_outline', 18), T('delete')]) : null]),
        box]));
    }
    draw();
    return el;
  }
  function feed(params, container) {
    var my = token, before = 0;
    (function load() {
      var wait = empty('⏳', T('loading')); container.appendChild(wait);
      s('moment_list', Object.assign({ before: before }, params)).then(function (r) {
        wait.remove(); if (my !== token) return;
        if (!good(r)) return container.appendChild(empty('📡', err(r), social === false ? null : function () { route(); }));
        var arr = r.body.moments;
        arr.forEach(function (m) { container.appendChild(momentCard(m)); before = m.id; });
        if (!before) container.appendChild(empty('🌱', T('m.empty')));
        if (r.body.hasMore) { var b = h('button', { class: 'btn block', type: 'button', text: T('more'), onclick: function () { b.remove(); load(); } }); container.appendChild(b); }
      });
    })();
  }
  function momentsView(mode, arg) {
    var my = token;
    var isTag = mode === 'tag', isQ = mode === 'search';
    header(isTag ? '#' + arg + '#' : T('tab.moments'), { back: '#/forum/moments' });
    var box = h('div', {}), hot = h('div', { class: 'hotline' });
    var search = h('input', { class: 'field', type: 'search', placeholder: T('search'), value: isQ ? arg : null, enterkeyhint: 'search' });
    search.addEventListener('keydown', function (e) { if (e.key === 'Enter' && !e.isComposing) go(search.value.trim() ? '#/moments/search/' + enc(search.value.trim()) : '#/forum/moments'); });
    page([isTag ? null : h('div', { class: 'search' }, [search]),
      isTag || isQ ? null : h('div', { class: 'seg' }, [h('a', { class: mode !== 'following' ? 'on' : '', href: '#/moments', text: T('m.all') }), h('a', { class: mode === 'following' ? 'on' : '', href: '#/moments/following', text: T('m.following') }), ]),
      hot, box, isTag || isQ ? null : fab('edit', T('m.new'), function () { go('#/compose'); })]);
    if (!isTag && !isQ) s('hot').then(function (r) { if (my === token && good(r)) r.body.tags.slice(0, 6).forEach(function (t) { hot.appendChild(h('a', { class: 'chip', href: '#/moments/tag/' + enc(t.tag), text: '#' + t.tag + '#' })); }); });
    feed(isTag ? { tag: arg } : isQ ? { q: arg } : { feed: mode === 'following' ? 'following' : 'all' }, box);
  }
  function hotView() {
    var my = token;
    header(T('m.hot'), { back: '#/forum/moments' });
    page(empty('⏳', T('loading')));
    s('hot').then(function (r) {
      if (my !== token) return;
      if (!good(r)) return page(empty('📡', err(r)));
      function row(i, title, sub, href) { return h('a', { class: 'cell', href: href }, [h('span', { class: 'ic', text: String(i + 1) }), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title name', text: title })]), h('div', { class: 'soft', text: sub })])]); }
      page([h('div', { class: 'sec', style: 'margin-top:12px', text: T('m.hotTags') }),
        h('div', { class: 'group' }, r.body.tags.length ? r.body.tags.map(function (t, i) { return row(i, '#' + t.tag + '#', T('m.posts', { n: t.count }), '#/moments/tag/' + enc(t.tag)); }) : [empty('🔥', T('m.empty'))]),
        h('div', { class: 'sec', text: T('m.hotPosts') }),
        h('div', { class: 'group' }, r.body.posts.map(function (p, i) { return row(i, p.title, p.author + ' · ' + T('f.like') + ' ' + p.like_count + ' · ' + T('f.reply') + ' ' + p.reply_count, '../forum/#/p/' + p.id); }))]);
    });
  }
  function momentView(id) {
    var my = token;
    header(T('m.detail'), { back: '#/forum/moments' });
    page(empty('⏳', T('loading')));
    s('moment_get', { id: id }).then(function (r) { if (my === token) page(good(r) ? momentCard(r.body.moment, true) : empty('🫥', err(r))); });
  }
  function composeView(repostId) {
    var ta = h('textarea', { class: 'field', rows: '6', placeholder: T('m.ph'), maxlength: '2000' });
    if (!repostId) ta.value = ls(draftKey('moment'));
    ta.oninput = function () { if (!repostId) lsSet(draftKey('moment'), ta.value); };
    var vis = h('select', { class: 'field', 'aria-label': 'visibility' }, ['public', 'friends', 'self'].map(function (v) { return h('option', { value: v, text: T('m.vis.' + v) }); }));
    var pic = picker(9), msg = h('div', { class: 'soft' });
    var btn = h('button', { class: 'btn primary block', type: 'button', text: T('m.publish') });
    btn.onclick = function () {
      btn.disabled = true; msg.textContent = pic.count() ? T('m.uploading') : '';
      pic.uploadAll().then(function (att) { return s('moment_create', { body: ta.value, vis: vis.value, att: att, repost_of: repostId || 0 }); }).then(function (r) {
        btn.disabled = false; msg.textContent = '';
        if (report(r)) { if (!repostId) lsSet(draftKey('moment'), ''); location.replace('#/forum/moments'); }
      }).catch(function (e) { btn.disabled = false; msg.textContent = e.message || T('fail'); });
    };
    header(repostId ? T('m.repost') : T('m.new'), { back: '#/forum/moments' });
    page([h('div', { class: 'pad' }, [ta, pic.thumbs, pic.input, h('div', { class: 'row', style: 'margin:8px 0' }, [h('button', { class: 'btn', type: 'button', onclick: pic.open }, [ic('add_photo_alternate', 20), T('m.img')])]), vis, msg]), btn]);
    ta.focus();
  }

  // ---------- 通知 ----------
  function notifHref(n) {
    if (n.type === 'follow') return '#/u/' + enc(n.actor);
    if (/^(moment_|repost|mention)/.test(n.type)) return '#/m/' + n.ref;
    return '../forum/#/p/' + n.ref;
  }
  function notifsView() {
    var my = token;
    header(T('tab.notifs'));
    page(empty('⏳', T('loading')));
    s('notif_list').then(function (r) {
      if (my !== token) return;
      if (!good(r)) return page(empty('🔔', err(r)));
      page(r.body.items.length ? h('div', { class: 'group' }, r.body.items.map(function (n) {
        return h('a', { class: 'cell' + (n.unread ? ' pinned' : ''), href: notifHref(n) }, [av(n.actor, n.av, 40), h('div', { class: 'mid' }, [
          h('div', {}, [h('span', { class: 'title one', text: n.actor }), h('span', { class: 'soft', text: when(n.at) })]),
          h('div', { class: 'name', text: T('n.' + n.type) }), n.excerpt ? h('div', { class: 'soft one', text: n.excerpt }) : null]), n.unread ? h('b', { class: 'badge', style: 'min-width:9px;height:9px;padding:0', 'aria-label': 'new' }) : null]);
      })) : empty('🔔', T('n.empty')));
      s('notif_read').then(function () { unread.notif = 0; if (my === token) drawTabs('notifs'); });
    });
  }

  // ---------- 资料 / 我 ----------
  function stats(u) {
    var base = '../forum/#/u/' + enc(u.username);
    return h('div', { class: 'stats' }, [[u.following, 'c.following', '/following'], [u.followers, 'c.followers', '/followers'], [u.likes_received, 'p.likes', '']].map(function (x) { return h('a', { href: base + x[2] }, [h('b', { text: String(x[0]) }), T(x[1])]); }));
  }
  function userView(name) {
    var my = token;
    if (name === Auth.user()) { header(name, { back: '#/me' }); }
    else header(name, { back: '#/contacts' });
    page(empty('⏳', T('loading')));
    f('profile', { name: name }).then(function (r) {
      if (my !== token) return;
      if (!good(r)) return page(empty('🫥', err(r)));
      var u = r.body.profile, box = h('div', {});
      var acts = u.is_me ? null : h('div', { class: 'row pad' }, [
        h('button', { class: 'btn' + (u.followed_by_me ? '' : ' primary'), style: 'flex:1', type: 'button', text: T(u.followed_by_me ? 'p.unfollow' : 'p.follow'), onclick: function () { f('follow', { name: name, on: !u.followed_by_me }).then(function (x) { if (report(x)) route(); }); } }),
        h('a', { class: 'btn', style: 'flex:1;text-align:center', href: '#/chat/u/' + enc(name), text: T('p.msg') }),
        h('button', { class: 'btn', type: 'button', text: T(u.i_blocked ? 'p.unblock' : 'p.block'), onclick: function () {
          var run = function () { f('block', { name: name, on: !u.i_blocked }).then(function (x) { if (report(x)) route(); }); };
          if (u.i_blocked) run(); else confirm2(T('p.block'), T('p.blockQ'), run);
        } })]);
      page([h('div', { class: 'hero' }, [av(u.username, u.av, 68), h('div', { class: 'who' }, [h('h2', { text: u.username }), h('div', { class: 'soft name', text: u.bio || T('p.bio') })])]), stats(u), acts,
        h('div', { class: 'group' }, [h('a', { class: 'cell', href: '../forum/#/u/' + enc(name) }, [h('span', { class: 'ic' }, [ic('forum_o')]), h('div', { class: 'mid', text: T('p.forum') }), ic('chevron_right', 20, 'soft')])]),
        social ? h('div', { class: 'sec', text: T('p.moments') }) : null, box]);
      if (social) feed({ feed: 'user', name: name }, box);
    });
  }
  function canNotify() { return 'Notification' in window; }
  // ---------- 小喇叭（管理员） ----------
  function bulletinView() {
    header(T('bl.title'), { back: '#/me' });
    var ta = h('textarea', { class: 'field', rows: '3', maxlength: '100', placeholder: T('bl.ph') });
    var HOURS = [[1, 'bl.h1'], [6, 'bl.h6'], [24, 'bl.d1'], [72, 'bl.d3'], [168, 'bl.d7'], [720, 'bl.d30']];
    var dur = h('select', { class: 'field' }, HOURS.map(function (o) { return h('option', { value: String(o[0]), text: T(o[1]) }); }));
    dur.value = '24';
    var list = h('div', {});
    function draw() {
      list.textContent = '';
      Bulletin.list().then(function (r) {
        if (!good(r)) return list.appendChild(empty('', err(r)));
        var items = r.body.items || [];
        if (!items.length) return list.appendChild(empty('', T('bl.none')));
        var g = h('div', { class: 'group' });
        items.forEach(function (b) {
          var d = new Date(b.expires_at), pad = function (n) { return (n < 10 ? '0' : '') + n; };
          g.appendChild(h('div', { class: 'cell' }, [h('span', { class: 'ic' }, [ic('campaign')]), h('div', { class: 'mid' }, [h('div', { text: b.body }), h('div', { class: 'soft', text: b.author + ' · ' + T('bl.until') + ' ' + (d.getMonth() + 1) + '/' + d.getDate() + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes()) })]),
            h('button', { class: 'ib', type: 'button', 'aria-label': T('delete'), onclick: function () { confirm2(T('bl.end'), b.body, function () { Bulletin.remove(b.id).then(function (x) { if (report(x)) draw(); }); }); } }, [ic('delete_outline')])]));
        });
        list.appendChild(g);
      });
    }
    var post = h('button', { class: 'btn primary block', type: 'button', text: T('bl.post'), onclick: function () {
      var v = ta.value.trim(); if (!v) return toast(T('bl.empty'));
      post.disabled = true;
      Bulletin.add(v, Number(dur.value)).then(function (r) { post.disabled = false; if (report(r)) { ta.value = ''; draw(); } });
    } });
    page([h('div', { class: 'sec', text: T('bl.new') }), h('div', { class: 'group', style: 'padding:12px;display:grid;gap:10px' }, [ta, h('label', { class: 'soft', text: T('bl.dur') }), dur, post]), h('div', { class: 'sec', text: T('bl.active') }), list]);
    draw();
  }

  // ---------- 活动记录 ----------
  function activityView() {
    header(T('me.activity'), { back: '#/me', actions: [{ ic: 'delete_outline', label: T('act.clear'), run: function () { confirm2(T('act.clear'), T('act.clearQ'), function () { Activity.clear(); route(); }); } }] });
    var AREAS = { home: 'act.a.home', forum: 'tab.forum', app: 'act.a.app', school: 'me.game', sports: 'me.sports', music: 'act.a.music', install: 'act.a.install', software: 'act.a.software' };
    var list = Activity.list(Auth.user()), box = h('div', { class: 'group' });
    list.forEach(function (e) {
      var area = (e.p || '').split('#')[0], sub = (e.p || '').indexOf('#') >= 0 ? ' ' + (function (x) { try { return decodeURIComponent(x); } catch (err) { return x; } })(e.p.slice(e.p.indexOf('#'))) : '';
      var d = new Date(e.t), pad = function (n) { return (n < 10 ? '0' : '') + n; };
      var icon = { login: 'login', register: 'person_add', logout: 'logout', hide: 'visibility_off', show: 'visibility', close: 'close' }[e.k] || 'history';
      box.appendChild(h('div', { class: 'cell' }, [h('span', { class: 'ic' }, [ic(icon)]), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title', text: T('act.k.' + e.k) })]), h('div', { class: 'soft', text: (AREAS[area] ? T(AREAS[area]) : area) + sub })]), h('span', { class: 'soft', text: (d.getMonth() + 1) + '/' + d.getDate() + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds()) })]));
    });
    page([h('div', { class: 'sec', text: T('act.hint') }), list.length ? box : empty('', T('act.empty'))]);
  }

  // ---------- 论坛 ----------
  /* 论坛：帖子 + 动态合在一起。三个分段：全部（按时间混排）/ 帖子 / 动态 */
  function forumView(kind) {
    kind = kind === 'posts' || kind === 'moments' ? kind : 'all';
    var my = token, st = { sort: 'active', topic: 0, topicName: '', feed: '' }, seq = 0, poff = 0, before = 0;
    var SORTS = ['active', 'new', 'likes', 'replies', 'marks'];
    header(T('tab.forum'), { bell: true, actions: [{ ic: 'local_fire_department', label: T('m.hot'), run: function () { go('#/hot'); } }] });
    var search = h('input', { class: 'field', type: 'search', placeholder: T('f.search2'), enterkeyhint: 'search' });
    var list = h('div', {}), chips = h('div', { class: 'hotline' }), tags = h('div', { class: 'hotline' });
    search.addEventListener('keydown', function (e) { if (e.key === 'Enter' && !e.isComposing) load(0); });
    function chip(text, on, run) { return h('button', { class: 'chip' + (on ? ' on' : ''), type: 'button', text: text, onclick: run }); }
    var seg = h('div', { class: 'seg' }, [['all', 'fm.all', '#/forum'], ['posts', 'fm.posts', '#/forum/posts'], ['moments', 'fm.moments', '#/forum/moments']].map(function (x) { return h('a', { class: kind === x[0] ? 'on' : '', href: x[2], text: T(x[1]) }); }));
    function drawChips() {
      chips.textContent = '';
      if (kind === 'posts') {
        chips.appendChild(chip(T('f.sort.' + st.sort) + ' ▾', false, function () { menu(T('f.sortBy'), SORTS.map(function (k) { return { label: T('f.sort.' + k), run: function () { st.sort = k; load(0); } }; })); }));
        chips.appendChild(chip((st.topicName || T('f.allTopics')) + ' ▾', !!st.topic, function () {
          f('topic_list').then(function (r) { if (!good(r)) return; menu(T('f.topic'), [{ label: T('f.allTopics'), run: function () { st.topic = 0; st.topicName = ''; load(0); } }].concat((r.body.topics || []).map(function (x) { return { label: x.name, run: function () { st.topic = x.id; st.topicName = x.name; load(0); } }; }))); });
        }));
      }
      chips.appendChild(chip(T('f.following'), !!st.feed, function () { st.feed = st.feed ? '' : 'following'; load(0); }));
      chips.appendChild(h('a', { class: 'chip', href: '../forum/#/surveys', text: T('me.surveys') }));
      chips.appendChild(h('a', { class: 'chip', href: '../forum/', text: T('f.full') }));
    }
    /* 帖子卡片：版式和动态一致——头像｜作者、发布时间、内容、互动数 */
    function item(p, pinned) {
      return h('a', { class: 'moment post', href: '../forum/#/p/' + p.id, style: 'color:inherit;text-decoration:none' }, [av(p.author, p.av, 42), h('div', { class: 'mbody' }, [
        h('div', { class: 'author', text: p.author }),
        h('div', { class: 'soft', text: when(p.created_at || p.last_at) }),
        h('div', { class: 'title', text: p.title, style: 'font-weight:600;margin:2px 0' }),
        p.snippet ? h('div', { class: 'soft one', text: (p.snippet || '').replace(/\n/g, ' ') }) : null,
        h('div', { class: 'soft', text: T('f.like') + ' ' + p.like_count + ' · ' + T('f.reply') + ' ' + p.reply_count + (p.has_poll ? ' · ' + T('f.poll') : '') })]), pinned ? ic('push_pin', 18, 'pin') : null]);
    }
    function moreBtn(run) { var b = h('button', { class: 'btn block', type: 'button', text: T('more'), onclick: function () { b.remove(); run(); } }); list.appendChild(b); }
    function loadPosts(offset, n) {
      f('list', { sort: st.sort, offset: offset, topic: st.topic, q: search.value.trim(), feed: st.feed }).then(function (r) {
        if (n !== seq || my !== token) return;
        list.textContent = offset ? list.innerHTML : '';
        if (!good(r)) return list.appendChild(empty('', err(r), function () { load(0); }));
        var group = h('div', {});
        (offset ? [] : r.body.pinned || []).forEach(function (p) { group.appendChild(item(p, true)); });
        r.body.posts.forEach(function (p) { group.appendChild(item(p, false)); });
        if (!group.firstChild && !offset) return list.appendChild(empty('', T('f.empty')));
        list.appendChild(group);
        if (r.body.hasMore) moreBtn(function () { loadPosts(offset + r.body.posts.length, ++seq); });
      });
    }
    function loadAll(first, n) {
      var q = search.value.trim();
      Promise.all([f('list', { sort: 'new', offset: poff, topic: 0, q: q, feed: st.feed }), s('moment_list', { before: before, q: q, feed: st.feed ? 'following' : 'all' })]).then(function (rs) {
        if (n !== seq || my !== token) return;
        var pr = rs[0], mr = rs[1], rows = [], more = false;
        if (first) list.textContent = '';
        if (good(pr)) {
          (first ? pr.body.pinned || [] : []).forEach(function (p) { rows.push({ t: Infinity, p: p, pin: true }); });
          pr.body.posts.forEach(function (p) { rows.push({ t: p.created_at || p.last_at, p: p }); });
          poff += pr.body.posts.length; more = more || !!pr.body.hasMore;
        } else if (!good(mr)) return list.appendChild(empty('', err(pr), function () { load(0); }));
        if (good(mr)) { mr.body.moments.forEach(function (m) { rows.push({ t: m.created_at, m: m }); before = m.id; }); more = more || !!mr.body.hasMore; }
        rows.sort(function (x, y) { return y.t - x.t; });
        if (!rows.length && first) return list.appendChild(empty('', T('f.empty')));
        rows.forEach(function (x) { list.appendChild(x.m ? momentCard(x.m) : item(x.p, !!x.pin)); });
        if (more) moreBtn(function () { loadAll(false, ++seq); });
      });
    }
    function load(offset) {
      var n = ++seq; drawChips(); poff = 0; before = 0;
      list.textContent = ''; list.appendChild(empty('', T('loading')));
      if (kind === 'posts') loadPosts(0, n);
      else if (kind === 'moments') { list.textContent = ''; feed({ feed: st.feed ? 'following' : 'all', q: search.value.trim() }, list); }
      else loadAll(true, n);
    }
    function compose() {
      menu(T('fm.new'), [{ label: T('f.new'), run: function () { location.href = '../forum/?compose=1'; } }, { label: T('m.new'), run: function () { go('#/compose'); } }]);
    }
    if (kind !== 'posts') s('hot').then(function (r) { if (my === token && good(r)) r.body.tags.slice(0, 6).forEach(function (t) { tags.appendChild(h('a', { class: 'chip', href: '#/moments/tag/' + enc(t.tag), text: '#' + t.tag + '#' })); }); });
    page([h('div', { class: 'search' }, [search]), seg, tags, chips, list, fab('edit', T('fm.new'), compose)]);
    load(0);
  }

  function meView() {
    var my = token, me = Auth.user(), bio = '', statText = '';
    header(T('tab.me'), { bell: true });
    var box = h('div', {});
    function cell(icon, label, o) {
      o = o || {};
      return h(o.href ? 'a' : o.run ? 'button' : 'div', { class: 'cell', href: o.href, type: o.run && !o.href ? 'button' : null, onclick: o.run }, [h('span', { class: 'ic' }, [ic(icon)]), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title', text: label })]), o.sub ? h('div', { class: 'soft name', text: o.sub }) : null]), o.right || ic('chevron_right', 20, 'soft')]);
    }
    function section(title, cells) { return [h('div', { class: 'sec', text: title }), h('div', { class: 'group' }, cells.filter(Boolean))]; }
    function seg(names, ids, cur, set) {
      var el = h('div', { class: 'seg skins', role: 'group' }, names.map(function (n, i) { return h('button', { type: 'button', 'data-k': ids[i], text: n, onclick: function () { set(ids[i]); } }); }));
      function paint() { Array.prototype.forEach.call(el.children, function (b) { var on = b.getAttribute('data-k') === cur(); b.className = on ? 'on' : ''; b.setAttribute('aria-pressed', on ? 'true' : 'false'); }); }
      paint(); el.paint = paint; return el;
    }
    function choose(icon, title, sg) { return h('div', { class: 'cell' }, [h('span', { class: 'ic' }, [ic(icon)]), h('div', { class: 'mid' }, [h('span', { class: 'title', text: title }), sg])]); }
    var nstate = !canNotify() ? 'none' : Notification.permission === 'granted' ? 'on' : Notification.permission === 'denied' ? 'denied' : 'off';
    var server = ''; try { server = new URL(ApiBase.get()).host; } catch (e) {}
    var skins = seg(Skin.list.map(Skin.label), Skin.list, Skin.get, function (k) { Skin.set(k); skins.paint(); });
    var themes = seg([T('th.auto'), T('th.light'), T('th.dark')], ['auto', 'light', 'dark'], Theme.get, function (k) { Theme.set(k); themes.paint(); });
    var profile = h('div', { class: 'group' }, [h('a', { class: 'cell', href: '#/u/' + enc(me) }, [av(me, Auth.myAvatarVersion() !== '0' ? Auth.myAvatarVersion() : '', 60), h('div', { class: 'mid' }, [h('div', {}, [h('span', { class: 'title name', text: me })]), h('div', { class: 'soft name prof', text: T('me.profileHint') })]), ic('chevron_right', 20, 'soft')])]);
    var kids = [profile];
    if (Auth.isAdmin()) kids = kids.concat(section(T('me.admin'), [
      cell('campaign', T('bl.title'), { sub: T('bl.sub'), href: '#/bulletins' }),
      cell('admin_panel_settings', T('me.adminPanel'), { sub: T('me.adminPanel.sub'), href: '../forum/#/admin' }),
      cell('history', T('me.logins'), { sub: T('me.logins.sub'), href: '../forum/#/logins' }),
      cell('flag', T('me.reports'), { sub: T('me.reports.sub'), href: '../forum/#/reports' })]));
    kids = kids.concat(section(T('me.sec.profile'), [
      cell('account_circle', T('me.avatar'), { run: Auth.openAvatar }),
      cell('edit', T('p.editBio'), { run: function () { f('profile', { name: me }).then(function (r) { if (report(r)) prompt2(T('p.editBio'), r.body.profile.bio, 200, function (v) { f('profile_set', { bio: v }).then(function (x) { if (report(x)) route(); }); }, true); }); } }),
      cell('vpn_key', T('me.password'), { run: Auth.openPassword }),
      cell('history', T('me.activity'), { sub: T('me.activity.sub'), href: '#/activity' })]));
    kids = kids.concat(section(T('me.sec.features'), [
      cell('star_o', T('me.marks'), { href: '../forum/#/marks' }), cell('folder', T('me.drive'), { href: '../forum/#/drive' }), cell('poll', T('me.surveys'), { href: '../forum/#/surveys' }),
      cell('bookmark_border', T('me.topics'), { href: '../forum/#/topics' }), cell('mail', T('me.fdm'), { href: '../forum/#/dm' }), cell('block', T('me.blocks'), { href: '../forum/#/blocks' }), cell('explore_o', T('me.music'), { href: '../music/' }), cell('file_download', T('me.software'), { href: '../software/' }),
      cell('sports_esports', T('me.game'), { href: '../school/' }), cell('emoji_events', T('me.sports'), { href: '../sports/' }), cell('home', T('me.home'), { href: '../' })]));
    kids = kids.concat(section(T('me.sec.look'), [choose('palette', T('me.skin'), skins), choose('dark_mode', T('me.theme'), themes), cell('language', T('me.lang'), { sub: (I18n.LANGS.filter(function (l) { return l.code === I18n.lang; })[0] || {}).name, run: function () { menu(T('me.lang'), I18n.LANGS.map(function (l) { return { label: l.name, run: function () { I18n.setLang(l.code); } }; })); } })]));
    kids = kids.concat(section(T('me.sec.notify'), [
      cell('notifications_o', T('me.notify'), { sub: T('me.notify.' + nstate) + ' · ' + T('me.notify.hint'), run: function () { if (nstate === 'off') Notification.requestPermission().then(function () { route(); }); } })]));
    kids = kids.concat(section(T('me.sec.app'), [
      cell('dns', T('me.server'), { sub: server, href: '../#ping' }), document.documentElement.classList.contains('in-app') ? null : cell('smartphone', T('me.install'), { href: '../install/' })]));
    kids.push(h('button', { class: 'btn block', type: 'button', style: 'color:var(--danger)', text: T('me.logout'), onclick: function () { confirm2(T('me.logout'), me, Auth.logout); } }));
    page(kids);
    f('profile', { name: me }).then(function (r) {
      if (my !== token || !good(r)) return;
      var u = r.body.profile, el = $view.querySelector('.prof');
      var nv = u.av ? String(u.av) : ''; lsSet('av', nv);
      var old = $view.querySelector('.group .av'); if (old) old.replaceWith(av(me, nv, 60));
      if (el) el.textContent = (u.bio || T('me.profileHint')) + '\n' + T('c.following') + ' ' + u.following + ' · ' + T('c.followers') + ' ' + u.followers + ' · ' + T('p.likes') + ' ' + u.likes_received;
    });
  }

  // ---------- 未读和系统提醒 ----------
  var seenIds = {}, ticking = false;
  function sinceKey() { return 'app_since_' + Auth.user(); }
  function notify(title, body, hash, tag) {
    if (!canNotify() || Notification.permission !== 'granted') return;
    if (!document.hidden && location.hash === hash) return;
    var opts = { body: body, tag: tag, icon: 'icons/icon-192.png?v=2', data: { url: new URL(hash, location.href).href } };
    if (navigator.serviceWorker) navigator.serviceWorker.ready.then(function (reg) { reg.showNotification(title, opts); }).catch(function () {});
    else { try { new Notification(title, opts); } catch (e) {} }
  }
  function tick() {
    if (!Auth.isLoggedIn() || ticking) return;
    ticking = true;
    var done = function (netOk) { ticking = false; if (offline === netOk) { offline = !netOk; paintNotice(); } var on = $tabs.querySelector('a.on'); if (!$tabs.hidden) drawTabs(on ? on.getAttribute('data-k') : 'chats'); };
    if (social !== true) {
      f('dm_unread').then(function (r) { if (good(r)) unread = { dm: r.body.unread, group: 0, notif: 0 }; done(r.status !== 0); if (social === null) probe().then(function (c) { if (c) route(); }); });
      return;
    }
    var since = +ls(sinceKey()) || 0;
    s('sync', { since: since }).then(function (r) {
      if (good(r)) {
        var d = r.body; unread = d.unread; lsSet(sinceKey(), String(d.now));
        d.dm.forEach(function (m) { if (!seenIds['d' + m.id]) { seenIds['d' + m.id] = 1; notify(m.from, m.body || T('chat.image'), '#/chat/u/' + enc(m.from), 'dm-' + m.from); } });
        d.groups.forEach(function (m) { if (!seenIds['g' + m.id]) { seenIds['g' + m.id] = 1; notify(m.group, m.from + '：' + (m.body || T('chat.image')), '#/chat/g/' + m.group_id, 'g-' + m.group_id); } });
        d.notifs.forEach(function (n) { var k = 'n' + n.type + n.actor + n.at; if (!seenIds[k]) { seenIds[k] = 1; notify(n.actor, T('n.' + n.type) + (n.excerpt ? '：' + n.excerpt : ''), '#/notifs', k); } });
      }
      done(r.status !== 0);
    });
  }

  // ---------- 路由 ----------
  function gate() {
    header(T('app.name')); drawTabs(null);
    page(h('div', { class: 'empty' }, [h('img', { src: 'icons/icon-192.png?v=2', alt: '', width: '96', height: '96' }), h('p', { text: T('login.title') }),
      h('button', { class: 'btn primary', type: 'button', text: T('login.btn'), onclick: function () { Auth.openLogin(); } }),
      h('p', {}, [h('a', { class: 'soft', href: '../', text: T('me.home') + ' ›' })])]));
  }
  function route() {
    token++; clearInterval(timer); timer = null;
    document.querySelectorAll('.mask, .viewer').forEach(function (n) { n.remove(); });
    paintNotice();
    if (!Auth.isLoggedIn()) return gate();
    var p = location.hash.replace(/^#\/?/, '').split('/'), a = p[0] || 'chats', b = p[1], c = p.slice(2).join('/');
    var tab = { chats: 'chats', contacts: 'contacts', moments: 'forum', m: 'forum', compose: 'forum', hot: 'forum', forum: 'forum', me: 'me' }[a];
    if (a === 'moments' && b !== 'tag' && b !== 'search') return location.replace('#/forum/' + (b === 'following' ? 'moments' : 'moments'));
    drawTabs(tab || null);
    if (a === 'chat' && b === 'u' && c) return chatView(false, dec(c));
    if (a === 'chat' && b === 'g' && +c) return chatView(true, +c);
    if (a === 'contacts') return contactsView(b === 'followers' || b === 'groups' ? b : 'following');
    if (a === 'newgroup') return newGroupView();
    if (a === 'group' && +b) return groupView(+b);
    if (a === 'moments') return momentsView(b || 'all', dec(c || ''));
    if (a === 'm' && +b) return momentView(+b);
    if (a === 'compose') return composeView(+b || 0);
    if (a === 'hot') return hotView();
    if (a === 'forum') return forumView(b);
    if (a === 'activity') return activityView();
    if (a === 'bulletins' && Auth.isAdmin()) return bulletinView();
    if (a === 'notifs') return notifsView();
    if (a === 'u' && b) return userView(dec(p.slice(1).join('/')));
    if (a === 'me') return meView();
    drawTabs('chats'); chatsView();
  }

  window.addEventListener('hashchange', route);
  Auth.onChange(function () { seenIds = {}; unread = { dm: 0, group: 0, notif: 0 }; route(); tick(); });
  I18n.onChange(route);
  if (navigator.serviceWorker) navigator.serviceWorker.register('sw.js').catch(function () {});
  route();
  probe().then(function () { route(); tick(); });
  var beat = 0;   // 页面在前台每 30 秒同步一次，在后台每 90 秒一次（后端免费额度有限）
  setInterval(function () { beat++; if (!document.hidden || beat % 3 === 0) tick(); }, 30000);
  setInterval(function () { if (social !== true) probe().then(function (c) { if (c) route(); }); }, 5 * 60 * 1000);
  document.addEventListener('visibilitychange', function () { if (!document.hidden) tick(); });
})();
