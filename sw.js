const CACHE = "kapeng-barako-v20";
const HOME = "/";

self.addEventListener("install", event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.add(new Request(HOME, { cache: "reload" }))).then(() => self.skipWaiting()));
});

self.addEventListener("activate", event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(
    keys.filter(key => key.startsWith("kapeng-barako-") && key !== CACHE).map(key => caches.delete(key))
  )).then(() => self.clients.claim()));
});

self.addEventListener("fetch", event => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin || url.pathname.startsWith("/api/")) return;

  if (request.mode === "navigate" || request.destination === "document") {
    event.respondWith(fetch(new Request(request, { cache: "no-cache" })).then(response => {
      const isPublicHome = (url.pathname === "/" || url.pathname === "/index.html") && !url.search;
      if (response.ok && isPublicHome) caches.open(CACHE).then(cache => cache.put(HOME, response.clone()));
      return response;
    }).catch(() => {
      if (url.pathname === "/" || url.pathname === "/index.html")
        return caches.match(HOME).then(cached => cached || offlinePage());
      return offlinePage();
    }));
    return;
  }

  const isPublicStatic = /\.(css|js|png|jpe?g|svg|webmanifest|ico)$/.test(url.pathname);
  if (!isPublicStatic) return;

  if (url.searchParams.has("v")) {
    event.respondWith(caches.match(request).then(cached => cached || fetch(request).then(response => {
      if (response.ok) caches.open(CACHE).then(cache => cache.put(request, response.clone()));
      return response;
    })));
    return;
  }

  event.respondWith(fetch(new Request(request, { cache: "no-cache" })).then(response => {
    if (response.ok) caches.open(CACHE).then(cache => cache.put(request, response.clone()));
    return response;
  }).catch(() => caches.match(request)));
});

function offlinePage() {
  return new Response("<!doctype html><html lang=\"en\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><meta name=\"theme-color\" content=\"#25130d\"><title>Kapeng Barako · Offline</title><body style=\"font:16px Arial,sans-serif;max-width:34rem;margin:12vh auto;padding:24px;color:#382318;background:#f5eee7\"><h1>You’re offline</h1><p>Reconnect to the internet to sign in, place an order, or view order updates.</p><p>Your customer information and orders are never saved for offline use.</p></body></html>", {
    status: 503,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" }
  });
}
