(() => {
  const installButton = document.querySelector("#install-app");
  const offlineBanner = document.querySelector("#offline-banner");
  if (!installButton) return;

  let installPrompt = null;
  const standalone = () => window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
  const safelyRead = key => { try { return Number(localStorage.getItem(key) || 0); } catch { return 0; } };
  const safelyWrite = (key, value) => { try { localStorage.setItem(key, String(value)); } catch { /* Storage is optional. */ } };
  const installSuppressed = () => safelyRead("kapengBarakoInstallSnoozeUntil") > Date.now();
  const updateInstallVisibility = () => { installButton.hidden = standalone() || safelyRead("kapengBarakoInstalled") === 1 || installSuppressed() || !installPrompt; };

  updateInstallVisibility();
  window.addEventListener("beforeinstallprompt", event => {
    event.preventDefault();
    if (standalone() || installSuppressed()) return;
    safelyWrite("kapengBarakoInstalled", 0);
    installPrompt = event;
    updateInstallVisibility();
  });
  installButton.addEventListener("click", async () => {
    if (!installPrompt || standalone()) return;
    const prompt = installPrompt;
    installPrompt = null;
    updateInstallVisibility();
    try {
      await prompt.prompt();
      const choice = await prompt.userChoice;
      if (choice?.outcome === "dismissed")
        safelyWrite("kapengBarakoInstallSnoozeUntil", Date.now() + 30 * 24 * 60 * 60 * 1000);
    } catch { /* Chrome may withdraw the prompt when install state changes. */ }
    updateInstallVisibility();
  });
  window.addEventListener("appinstalled", () => {
    installPrompt = null;
    safelyWrite("kapengBarakoInstalled", 1);
    installButton.hidden = true;
  });

  const updateConnection = () => {
    if (offlineBanner) offlineBanner.hidden = navigator.onLine;
  };
  updateConnection();
  window.addEventListener("online", updateConnection);
  window.addEventListener("offline", updateConnection);

  if ("serviceWorker" in navigator) {
    let controllerReady = !!navigator.serviceWorker.controller;
    const pageBuild = document.querySelector('script[src*="/pwa.js"]')?.src || "pwa.js";
    navigator.serviceWorker.addEventListener("controllerchange", () => {
      if (!controllerReady) { controllerReady = true; return; }
      try {
        if (sessionStorage.getItem("kapengBarakoPwaReloaded") === pageBuild) return;
        sessionStorage.setItem("kapengBarakoPwaReloaded", pageBuild);
      } catch { /* Reloading still applies the new page if session storage is unavailable. */ }
      window.location.reload();
    });
    navigator.serviceWorker.register("/sw.js").then(registration => registration.update()).catch(() => {});
  }
})();
