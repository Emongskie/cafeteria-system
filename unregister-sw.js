(() => {
  if (!("serviceWorker" in navigator)) return;
  const appRoot = new URL("/", location.origin).href;
  const legacyWorker = new URL("/sw.js", location.origin).href;
  navigator.serviceWorker.getRegistrations().then(async registrations => {
    const oldAppWorkers = registrations.filter(registration => {
      const workers = [registration.active, registration.waiting, registration.installing].filter(Boolean);
      return registration.scope === appRoot || workers.some(worker => worker.scriptURL === legacyWorker);
    });
    oldAppWorkers.forEach(registration => {
      [registration.active, registration.waiting, registration.installing].filter(Boolean)
        .forEach(worker => worker.postMessage({ type: "KAPENG_BARAKO_RETIRE" }));
    });
    await Promise.all(oldAppWorkers.map(registration => registration.unregister()));
    if ("caches" in window) {
      const keys = await caches.keys();
      await Promise.all(keys.filter(key => key.startsWith("kapeng-barako-")).map(key => caches.delete(key)));
    }
  }).catch(() => {});
})();
