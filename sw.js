// Offline support: keep a copy of the app (and its fonts) on the device.
const CACHE = 'hm-life-v1';
const PAGE = './';
const FONTS = 'https://fonts.googleapis.com/css2?family=Aref+Ruqaa:wght@400;700&family=IBM+Plex+Sans+Arabic:wght@400;500;600;700&display=swap';

self.addEventListener('install', e => e.waitUntil((async () => {
  const c = await caches.open(CACHE);
  const page = await fetch(PAGE, {cache: 'no-cache'});
  if (!page.ok) throw new Error('page');
  await c.put(PAGE, page);
  try {
    const css = await fetch(FONTS);
    const text = await css.clone().text();
    await c.put(FONTS, css);
    await Promise.all((text.match(/https:\/\/fonts\.gstatic\.com[^)]+/g) || []).map(u => c.add(u).catch(() => {})));
  } catch (_) {}
  await self.skipWaiting();
})()));

self.addEventListener('activate', e => e.waitUntil((async () => {
  for (const k of await caches.keys()) if (k !== CACHE) await caches.delete(k);
  await self.clients.claim();
})()));

self.addEventListener('fetch', e => {
  const req = e.request, url = new URL(req.url);
  if (req.method !== 'GET') return;
  if (req.mode === 'navigate') {
    // Newest version when the network answers quickly, otherwise the saved copy.
    const net = fetch(req.url, {cache: 'no-cache'}).then(async r => {
      if (r.ok) await (await caches.open(CACHE)).put(PAGE, r.clone());
      return r;
    });
    e.waitUntil(net.catch(() => {}));
    e.respondWith((async () => {
      const saved = await caches.match(PAGE);
      if (!saved) return net;
      const slow = new Promise(done => setTimeout(() => done(saved), 3000));
      return Promise.race([net.then(r => r.ok ? r : saved, () => saved), slow]);
    })());
  } else if (/^fonts\.(googleapis|gstatic)\.com$/.test(url.hostname)) {
    e.respondWith(caches.match(req.url).then(hit => hit || fetch(req).then(async r => {
      if (r.ok || r.type === 'opaque') await (await caches.open(CACHE)).put(req.url, r.clone());
      return r;
    })));
  }
  // Everything else (the database) goes straight to the network.
});
