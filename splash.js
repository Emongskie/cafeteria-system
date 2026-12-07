(() => {
  const splash = document.querySelector("#brand-splash");
  if (!splash) return;

  const params = new URLSearchParams(location.search);
  const page = location.pathname;
  const isHome = page === "/" || page === "/index.html";
  const isStandalone = window.matchMedia?.("(display-mode: standalone)").matches
    || window.navigator.standalone === true;
  const isAndroidAppWindow = typeof window.KapengBarakoNative !== "undefined";
  let show = params.get("splash") === "1";

  if (isHome && (isStandalone || isAndroidAppWindow)) {
    try {
      const key = "kapeng-barako-launch-splash-shown";
      if (!sessionStorage.getItem(key)) {
        sessionStorage.setItem(key, "1");
        show = true;
      }
    } catch { show = true; }
  }
  if (!show) return;

  splash.hidden = false;
  if (params.has("splash")) {
    params.delete("splash");
    const query = params.toString();
    history.replaceState({}, "", location.pathname + (query ? "?" + query : "") + location.hash);
  }
  const leave = () => {
    splash.classList.add("is-leaving");
    window.setTimeout(() => splash.remove(), 240);
  };
  window.setTimeout(leave, 5000);
})();
