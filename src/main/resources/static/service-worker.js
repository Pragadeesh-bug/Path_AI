const CACHE_NAME = 'path-accessibility-shell-v5';
const APP_ASSETS = [
    '/',
    '/index.html',
    '/css/styles.css',
    '/js/app.js?v=8',
    '/images/college-campus-map.jpg',
    '/images/campus-map.jpg',
    '/vendor/leaflet/leaflet.css',
    '/vendor/leaflet/leaflet.js',
    '/vendor/leaflet/images/marker-icon.png',
    '/vendor/leaflet/images/marker-icon-2x.png',
    '/vendor/leaflet/images/marker-shadow.png'
];
const TILE_CACHE = 'path-accessibility-map-tiles-v1';

self.addEventListener('install', event => {
    event.waitUntil(
        caches.open(CACHE_NAME)
            .then(cache => cache.addAll(APP_ASSETS))
            .then(() => self.skipWaiting())
    );
});

self.addEventListener('activate', event => {
    event.waitUntil(
        caches.keys()
            .then(keys => Promise.all(keys
                .filter(key => key.startsWith('path-accessibility-') && ![CACHE_NAME, TILE_CACHE].includes(key))
                .map(key => caches.delete(key))))
            .then(() => self.clients.claim())
    );
});

self.addEventListener('fetch', event => {
    const request = event.request;
    const url = new URL(request.url);

    if (request.method !== 'GET') return;

    if (url.pathname === '/api/campus/graph') {
        event.respondWith(fetch(request).then(response => {
            if (response.ok) {
                const copy = response.clone();
                caches.open(CACHE_NAME).then(cache => cache.put(request, copy));
            }
            return response;
        }).catch(async () => (await caches.match(request)) || Response.error()));
        return;
    }

    if (url.hostname.endsWith('tile.openstreetmap.org')) {
        event.respondWith(caches.open(TILE_CACHE).then(async cache => {
            const cached = await cache.match(request);
            if (cached) return cached;
            const response = await fetch(request);
            if (response.ok || response.type === 'opaque') {
                await cache.put(request, response.clone());
            }
            return response;
        }).catch(() => caches.match(request)));
        return;
    }

    if (url.origin === self.location.origin) {
        event.respondWith(caches.match(request).then(cached => cached || fetch(request).then(response => {
            if (response.ok && url.pathname !== '/service-worker.js') {
                const copy = response.clone();
                caches.open(CACHE_NAME).then(cache => cache.put(request, copy));
            }
            return response;
        })));
    }
});
