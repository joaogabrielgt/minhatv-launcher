// Service worker do app do celular: guarda a "casca" (página, fonte, ícones) para abrir rápido.
// A API (/api/*) sempre vai à rede — o estado da TV precisa ser o atual.
const CACHE = 'minhatv-v1';
const SHELL = ['/', '/manifest.webmanifest', '/outfit.ttf', '/icon-192.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});

self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (url.pathname.startsWith('/api/')) return;               // sempre rede
  // Rede primeiro (pega versão nova da página); sem rede, usa o cache.
  e.respondWith(
    fetch(e.request).then(r => {
      if (r.ok && e.request.method === 'GET') { const copy = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copy)); }
      return r;
    }).catch(() => caches.match(e.request))
  );
});
