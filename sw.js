// Uses the newest version when online and the saved copy when offline.
const CACHE = 'xsuboo-collage';
const FILES = ['./', 'manifest.json', 'icon-192.png', 'icon-512.png', 'icon-maskable.png'];
self.addEventListener('install', e => {
  self.skipWaiting();
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)));
});
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  const r = e.request;
  if (r.method !== 'GET' || !r.url.startsWith(self.registration.scope)) return;
  e.respondWith((async () => {
    const c = await caches.open(CACHE);
    try {
      const res = await fetch(r.url, { cache: 'no-cache' });
      // The site moved to another address, so send the visitor there.
      if (res.redirected) return Response.redirect(res.url);
      if (res.ok) await c.put(r.url.split('?')[0], res.clone());
      return res;
    } catch {
      return (await c.match(r, { ignoreSearch: true })) || (r.mode === 'navigate' && await c.match('./')) || Response.error();
    }
  })());
});
