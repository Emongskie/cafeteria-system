(() => {
  const installButton = document.querySelector("#install-app");
  const apkInstallDialog = document.querySelector("#apk-install-dialog");
  const offlineBanner = document.querySelector("#offline-banner");
  if (!installButton) return;

  const androidDevice = /android/i.test(window.navigator.userAgent || "")
    && !/iphone|ipad|ipod/i.test(window.navigator.userAgent || "");
  const nativeApkApp = typeof window.KapengBarakoNative !== "undefined";
  installButton.hidden = !androidDevice || nativeApkApp;

  installButton.addEventListener("click", event => {
    if (!androidDevice || nativeApkApp) {
      event.preventDefault();
      return;
    }

    const url = installButton.dataset.apkUrl || "/downloads/kapeng-barako.apk";
    const download = document.createElement("a");
    download.href = url;
    download.download = "kapeng-barako.apk";
    download.hidden = true;
    document.body.append(download);
    download.click();
    download.remove();

    window.setTimeout(() => {
      if (apkInstallDialog?.showModal && !apkInstallDialog.open) apkInstallDialog.showModal();
    }, 450);
  });

  document.querySelector("#apk-install-close")?.addEventListener("click", () => apkInstallDialog?.close());
  document.querySelector("#apk-install-done")?.addEventListener("click", () => apkInstallDialog?.close());
  apkInstallDialog?.addEventListener("click", event => {
    if (event.target === apkInstallDialog) apkInstallDialog.close();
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
