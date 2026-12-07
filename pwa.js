(() => {
  const installButton = document.querySelector("#install-app");
  const installHelpDialog = document.querySelector("#install-help-dialog");
  const offlineBanner = document.querySelector("#offline-banner");
  if (!installButton) return;

  let installPrompt = null;
  const standalone = () => window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
  const androidPlatform = () => window.navigator.userAgentData?.platform === "Android" || /Android/i.test(window.navigator.userAgent || "");
  const pwaSupported = () => window.isSecureContext && "serviceWorker" in navigator && !!document.querySelector('link[rel="manifest"]');
  const safelyRead = key => { try { return Number(localStorage.getItem(key) || 0); } catch { return 0; } };
  const safelyWrite = (key, value) => { try { localStorage.setItem(key, String(value)); } catch { /* Storage is optional. */ } };
  const updateInstallVisibility = () => {
    installButton.hidden = !androidPlatform() || !pwaSupported() || standalone() || safelyRead("kapengBarakoInstalled") === 1;
  };

  updateInstallVisibility();
  window.addEventListener("beforeinstallprompt", event => {
    if (!androidPlatform() || standalone()) return;
    event.preventDefault();
    safelyWrite("kapengBarakoInstalled", 0);
    installPrompt = event;
    updateInstallVisibility();
  });
  installButton.addEventListener("click", async () => {
    if (!androidPlatform() || standalone()) return;
    if (installPrompt) {
      const prompt = installPrompt;
      installPrompt = null;
      try {
        await prompt.prompt();
        const choice = await prompt.userChoice;
        if (choice?.outcome === "accepted") return;
      } catch { /* If the browser withdraws its prompt, offer the manual install steps. */ }
      updateInstallVisibility();
      if (!standalone() && safelyRead("kapengBarakoInstalled") !== 1) showInstallHelp();
      return;
    }
    showInstallHelp();
  });

  function showInstallHelp() {
    if (installHelpDialog?.showModal && !installHelpDialog.open) installHelpDialog.showModal();
  }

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
