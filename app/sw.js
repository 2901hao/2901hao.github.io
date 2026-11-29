// 只用来显示系统通知（安卓浏览器要求通过 Service Worker 弹出），不缓存页面，避免更新后看到旧版本
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));
self.addEventListener('notificationclick', (e) => {
  e.notification.close();
  const url = (e.notification.data && e.notification.data.url) || './';
  e.waitUntil(self.clients.matchAll({ type: 'window' }).then((list) => {
    for (const c of list) if (c.url.startsWith(self.registration.scope)) return c.focus().then((w) => w.navigate(url));
    return self.clients.openWindow(url);
  }));
});
