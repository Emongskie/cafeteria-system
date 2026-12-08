self.addEventListener("install", event => event.waitUntil(self.skipWaiting()));

async function retireWorker() {
  const keys = await caches.keys();
  await Promise.all(keys.filter(key => key.startsWith("kapeng-barako-")).map(key => caches.delete(key)));
  await self.registration.unregister();
}

self.addEventListener("activate", event => event.waitUntil(retireWorker().then(() => self.clients.claim())));

self.addEventListener("message", event => {
  if (event.data?.type === "KAPENG_BARAKO_RETIRE") event.waitUntil(retireWorker());
});
