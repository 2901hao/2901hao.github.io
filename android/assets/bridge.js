/* 应用内置网页的衔接脚本：打开每个页面时插在最前面（WebActivity 把 __APP__ 换成当前状态）。
   1. 让网页直接用应用的登录状态、界面风格、深浅色和后端地址；
   2. 网页里登录 / 退出 / 换风格时告诉应用；
   3. 网页的“下载”交给系统保存。 */
(function (app) {
  'use strict';
  var bridge = window.App2901;
  var proto = Storage.prototype, set = proto.setItem, del = proto.removeItem;
  function put(k, v) { if (v) set.call(localStorage, k, v); else del.call(localStorage, k); }
  try {
    put('user', app.user); put('token', app.token); put('av', app.av);
    put('theme', app.theme); put('skin', app.skin); if (app.lang) put('lang', app.lang);
    if (app.api) put('api_base', JSON.stringify({ u: app.api, t: Date.now() }));
  } catch (e) { }
  if (!bridge) return;

  var timer;
  function report(key) {
    if (key === 'skin' || key === 'theme' || key === 'lang') { bridge.pref(key, localStorage.getItem(key) || ''); return; }
    if (key !== 'user' && key !== 'token' && key !== 'av') return;
    clearTimeout(timer);   // 用户名和令牌是先后写入的，凑齐了再报
    timer = setTimeout(function () {
      bridge.auth(localStorage.getItem('user') || '', localStorage.getItem('token') || '', localStorage.getItem('av') || '');
    }, 150);
  }
  proto.setItem = function (k) { set.apply(this, arguments); if (this === window.localStorage) report(String(k)); };
  proto.removeItem = function (k) { del.apply(this, arguments); if (this === window.localStorage) report(String(k)); };

  /* ---------- 下载：网页用 <a download> 保存文件，应用里改成系统的“保存到…” ---------- */
  var STEP = 384 * 1024;   // 3 的倍数，分段做 base64 可以直接拼起来
  function encode(bytes) {
    var s = '';
    for (var i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(s);
  }
  function save(url, name) {
    fetch(url).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      return r.blob();
    }).then(function (blob) {
      var id = bridge.saveBegin(name, blob.type || 'application/octet-stream'), at = 0;
      function next() {
        if (at >= blob.size) { bridge.saveEnd(id); return; }
        var reader = new FileReader();
        reader.onload = function () { bridge.saveChunk(id, encode(new Uint8Array(reader.result))); at += STEP; next(); };
        reader.onerror = function () { bridge.saveFail(id); };
        reader.readAsArrayBuffer(blob.slice(at, at + STEP));
      }
      next();
    }).catch(function () { bridge.toast('下载失败'); });
  }
  function wants(a) {
    if (!a || !a.hasAttribute('download')) return false;
    return /^(blob|data):/.test(a.href) || a.host === location.host;
  }
  function fileName(a) { return a.getAttribute('download') || decodeURIComponent((a.pathname || '').split('/').pop()) || 'file'; }
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest ? e.target.closest('a[download]') : null;
    if (!wants(a)) return;
    e.preventDefault();
    save(a.href, fileName(a));
  }, true);
  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    // 没挂到页面上的链接，点击事件传不到 document
    if (!this.isConnected && wants(this)) { save(this.href, fileName(this)); return; }
    click.call(this);
  };

  /* ---------- 复制 ---------- */
  try {
    if (navigator.clipboard) navigator.clipboard.writeText = function (text) { bridge.copy(String(text)); return Promise.resolve(); };
  } catch (e) { }
})(__APP__);
