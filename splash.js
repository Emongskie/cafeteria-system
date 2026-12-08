(() => {
  const splash = document.querySelector("#brand-splash");
  if (!splash) return;

  const params = new URLSearchParams(location.search);
  let show = params.get("splash") === "1";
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
