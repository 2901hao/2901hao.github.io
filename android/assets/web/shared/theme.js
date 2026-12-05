/* 2901班 官网 · 共用主题切换（自动 / 亮色 / 暗色），所有页面和游戏共用 localStorage 的 theme。
   在 <head> 里最先引入，避免刷新时闪一下；然后 Theme.mount(元素) 放一个切换按钮。 */
(function () {
  'use strict';
  /* 在 2901班 自己的 App 里（Android 版 / Windows 版）：给 <html> 打上标记，页面里「安装到手机」「下载 Windows 版」这类入口就会被隐藏 */
  try {
    var ua = navigator.userAgent || '', cls = document.documentElement.classList;
    if (window.App2901) { cls.add('in-app'); cls.add('in-android'); }
    if (/2901Windows/.test(ua)) { cls.add('in-app'); cls.add('in-win'); }
    var st = document.createElement('style');
    st.textContent = '.in-app .hide-in-app,.in-win .os-win,.in-android .os-android{display:none!important}';
    document.head.appendChild(st);
  } catch (e) { }
  var ORDER = ['auto', 'light', 'dark'];
  var FALLBACK = { auto: '自动', light: '亮色', dark: '暗色' };
  function label(t) { return window.I18n ? I18n.t('th.' + t) : FALLBACK[t]; }
  var ICON = { auto: '🌓', light: '☀️', dark: '🌙' };
  var buttons = [];

  function get() {
    try { var v = localStorage.getItem('theme'); return v === 'light' || v === 'dark' ? v : 'auto'; } catch (e) { return 'auto'; }
  }
  function apply(t) {
    var root = document.documentElement;
    if (t === 'auto') root.removeAttribute('data-theme'); else root.setAttribute('data-theme', t);
  }
  function set(t) {
    try { localStorage.setItem('theme', t); } catch (e) {}
    apply(t); paint();
  }
  function paint() {
    var t = get();
    buttons.forEach(function (b) {
      b.textContent = ICON[t];
      b.title = window.I18n ? I18n.t('th.title', { v: label(t) }) : '主题：' + label(t) + '（点击切换）';
      b.setAttribute('aria-label', window.I18n ? I18n.t('th.aria', { v: label(t) }) : '主题：' + label(t) + '，点击切换');
    });
  }
  apply(get());
  if (window.I18n) I18n.onChange(paint);
  window.addEventListener('storage', function (e) { if (e.key === 'theme') { apply(get()); paint(); } });

  window.Theme = {
    get: get, set: set,
    cycle: function () { set(ORDER[(ORDER.indexOf(get()) + 1) % ORDER.length]); },
    mount: function (el) {
      var b = document.createElement('button');
      b.type = 'button'; b.className = 'pill theme-btn';
      b.addEventListener('click', function () { window.Theme.cycle(); });
      el.appendChild(b); buttons.push(b); paint();
    }
  };
})();
