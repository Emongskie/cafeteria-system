(() => {
  const installButton = document.querySelector("#install-app");
  const installHelpDialog = document.querySelector("#install-help-dialog");
  const offlineBanner = document.querySelector("#offline-banner");
  if (!installButton) return;

  const installedThisTabKey = "kapengBarakoInstalledThisTab";
  let installPrompt = null;
  let relatedPwaInstalled = false;
  const standalone = () => window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
  const androidPlatform = () => {
    const platform = (window.navigator.userAgentData?.platform || window.navigator.platform || "").toLowerCase();
    const userAgent = window.navigator.userAgent || "";
    return platform === "android" || (/android/i.test(userAgent) && !/iphone|ipad|ipod/i.test(userAgent));
  };
  const pwaSupported = () => window.isSecureContext && "serviceWorker" in navigator && !!document.querySelector('link[rel="manifest"]');
  const installedThisTab = () => { try { return sessionStorage.getItem(installedThisTabKey) === "1"; } catch { return false; } };
  const markInstalledThisTab = () => { try { sessionStorage.setItem(installedThisTabKey, "1"); } catch { /* The install event still hides the current button. */ } };
  const clearInstalledThisTab = () => { try { sessionStorage.removeItem(installedThisTabKey); } catch { /* Session storage is optional. */ } };
  const updateInstallVisibility = () => {
    installButton.hidden = !androidPlatform() || standalone() || installedThisTab() || relatedPwaInstalled;
  };

  updateInstallVisibility();
  if (androidPlatform() && !standalone() && typeof navigator.getInstalledRelatedApps === "function") {
    navigator.getInstalledRelatedApps().then(apps => {
      relatedPwaInstalled = apps.some(app => app.platform === "webapp");
      updateInstallVisibility();
    }).catch(() => {});
  }
  window.addEventListener("beforeinstallprompt", event => {
    if (!androidPlatform() || standalone()) return;
    event.preventDefault();
    clearInstalledThisTab();
    relatedPwaInstalled = false;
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
      if (!standalone() && !installedThisTab()) showInstallHelp({ promptUnavailable: false });
      return;
    }
    showInstallHelp({ promptUnavailable: true });
  });

  function showInstallHelp({ promptUnavailable }) {
    const note = document.querySelector("#install-help-note");
    if (note) {
      if (!pwaSupported()) {
        note.textContent = "This browser does not expose full app-install support. In Chrome, try Add to Home screen; if that option is unavailable, update Chrome or use the site bookmark/shortcut option in your browser menu.";
      } else if (promptUnavailable) {
        note.textContent = "Chrome has not offered the automatic install prompt yet. Use Install app or Add to Home screen from its menu. If neither appears, update Chrome and open this page directly in Chrome rather than an in-app browser.";
      } else {
        note.textContent = "The automatic prompt was dismissed or unavailable. You can still try Install app or Add to Home screen from the browser menu.";
      }
    }
    if (installHelpDialog?.showModal && !installHelpDialog.open) installHelpDialog.showModal();
  }

  window.addEventListener("appinstalled", () => {
    installPrompt = null;
    markInstalledThisTab();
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
