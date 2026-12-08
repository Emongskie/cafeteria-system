const $ = (selector, root = document) => root.querySelector(selector);
const state = { products: [], cart: new Map(), category: "All", search: "", payment: "GCASH", orderRequestKey: null, orderRequestPayload: null };
const TRACKING_TOKENS_KEY = "kapengBarakoTrackedOrders";
const ACTIVE_ORDER_STATUSES = new Set(["PENDING_CONFIRMATION","PENDING_PAYMENT","PENDING","CONFIRMED","PREPARING","READY","READY_TO_SERVE"]);
const trackingTokens = new Set(readTrackingTokens());
function readTrackingTokens() {
  try {
    const saved = JSON.parse(localStorage.getItem(TRACKING_TOKENS_KEY) || "[]");
    const tokens = Array.isArray(saved) ? saved : [];
    const legacy = localStorage.getItem("kapengBarakoLastTracking") || "";
    const match = /^\/track\.html\?token=([A-Za-z0-9_-]{40,64})$/.exec(legacy);
    if (match) tokens.push(match[1]);
    localStorage.removeItem("kapengBarakoLastTracking");
    return [...new Set(tokens.filter(token => /^[A-Za-z0-9_-]{40,64}$/.test(token)))].slice(-20);
  } catch { return []; }
}
function saveTrackingTokens() {
  try { localStorage.setItem(TRACKING_TOKENS_KEY, JSON.stringify([...trackingTokens].slice(-20))); } catch {}
}
function rememberTrackingToken(token) {
  if (!/^[A-Za-z0-9_-]{40,64}$/.test(String(token || ""))) return;
  trackingTokens.add(token);
  while (trackingTokens.size > 20) trackingTokens.delete(trackingTokens.values().next().value);
  saveTrackingTokens();
}
let activeOrderLinkRefresh=null;
async function refreshActiveOrderLink() {
  const link = $("#track-latest-link");
  if (!link || document.hidden) return;
  if (activeOrderLinkRefresh) return activeOrderLinkRefresh;
  activeOrderLinkRefresh=(async()=>{
    const tokens = [...trackingTokens];
    if (!tokens.length) { link.hidden = true; return; }
    const results = await Promise.all(tokens.map(async token => {
      try {
        const response = await fetch("/api/public/orders/track/" + encodeURIComponent(token), { credentials: "same-origin", cache: "no-store" });
        if (response.status === 404) return { token, invalid: true };
        if (!response.ok) return { token, unknown: true };
        const order = await response.json();
        return { token, status: String(order.status || "").toUpperCase() };
      } catch { return { token, unknown: true }; }
    }));
    const active = results.filter(row => ACTIVE_ORDER_STATUSES.has(row.status));
    results.filter(row => row.invalid || (row.status && !ACTIVE_ORDER_STATUSES.has(row.status))).forEach(row => trackingTokens.delete(row.token));
    saveTrackingTokens();
    if (active.length) {
      const latest = active.at(-1);
      link.href = "/track.html?token=" + encodeURIComponent(latest.token);
      link.hidden = false;
    } else link.hidden = true;
  })();
  try { await activeOrderLinkRefresh; } finally { activeOrderLinkRefresh=null; }
}
const money = value => new Intl.NumberFormat("en-PH", { style: "currency", currency: "PHP" }).format(Number(value || 0));
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, ch => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[ch]));
const photoByCategory = category => {
  const value = String(category || "").toLowerCase();
  if (value.includes("tea")) return "https://images.unsplash.com/photo-1544787219-7f47ccb76574?auto=format&fit=crop&w=900&q=82";
  if (value.includes("treat") || value.includes("pastr") || value.includes("bak")) return "https://images.unsplash.com/photo-1509440159596-0249088772ff?auto=format&fit=crop&w=900&q=82";
  if (value.includes("cold") || value.includes("ice")) return "https://images.unsplash.com/photo-1517701604599-bb29b565090c?auto=format&fit=crop&w=900&q=82";
  return "https://images.unsplash.com/photo-1461023058943-07fcbe16d735?auto=format&fit=crop&w=900&q=82";
};
function photoFor(product) {
  const image = product.imageUrl || "";
  // This existing production media row is the owner's portrait; use a coffee image on the public shop.
  if (image === "/api/media/4") return photoByCategory(product.category);
  if (/^\/api\/media\/\d+$/.test(image)) return image.replace("/api/media/", "/api/public/media/");
  return image || photoByCategory(product.category);
}
function sizePrice(product, size) { return Number(product.sizePrices?.[size] ?? product.price); }
function toast(message) {
  const el = $("#shop-toast"); el.textContent = message; el.classList.add("show");
  clearTimeout(toast.timer); toast.timer = setTimeout(() => el.classList.remove("show"), 2800);
}
function renderTabs() {
  const known=new Map(state.products.map(product=>[String(product.category||"").toLowerCase(),product.category]).filter(([key])=>key));
  const categories=["All","Coffee","Tea","Treats",...[...known.entries()].filter(([key])=>!new Set(["coffee","tea","treats"]).has(key)).map(([,label])=>label)];
  $("#category-tabs").innerHTML = categories.map(category =>
    '<button type="button" class="' + (category === state.category ? "active" : "") + '" data-category="' + escapeHtml(category) + '">' + escapeHtml(category) + "</button>"
  ).join("");
}
function renderProducts() {
  const query=state.search.trim().toLocaleLowerCase();
  const products = state.products.filter(p => (state.category === "All" || String(p.category||"").toLowerCase() === state.category.toLowerCase())
    && (!query||[p.name,p.category,p.description].some(value=>String(value||"").toLocaleLowerCase().includes(query))));
  $("#menu-count").textContent = products.length + (products.length === 1 ? " item" : " items") + (query?" found":" · made fresh for you");
  $("#product-grid").innerHTML = products.length ? products.map(product => {
    const soldOut = product.stockQuantity != null && product.stockQuantity <= 0;
    const sizes = product.sizes?.length ? product.sizes : ["Regular"];
    const sizePicker = sizes.length > 1 ? '<label class="product-size-label">Choose a size<select class="product-size" aria-label="Choose size for ' + escapeHtml(product.name) + '"><option value="">Select size</option>' + sizes.map(size => '<option value="' + escapeHtml(size) + '">' + escapeHtml(size) + ' · ' + money(sizePrice(product, size)) + '</option>').join("") + '</select></label>' : '<small class="product-size-single">' + escapeHtml(sizes[0]) + '</small>';
    const initialPrice = sizes.length > 1 ? Math.min(...sizes.map(size => sizePrice(product, size))) : sizePrice(product, sizes[0]);
  return '<article class="product-card"><div class="product-photo-wrap"><img class="product-photo" src="' + escapeHtml(photoFor(product)) + '" alt="' + escapeHtml(product.name) + '" loading="lazy" decoding="async"><span class="photo-tag">' + escapeHtml(product.category || "Made fresh") + '</span></div><div class="product-info"><div class="product-title-row"><h3>' + escapeHtml(product.name) + '</h3><span class="product-price" data-product-price>' + (sizes.length > 1 ? 'From ' : '') + money(initialPrice) + '</span></div><p class="product-description">' + escapeHtml(product.description || "A little comfort, freshly prepared.") + '</p>' + sizePicker + '<button class="product-action" type="button" data-add="' + Number(product.id) + '"' + ((soldOut || sizes.length > 1) ? " disabled" : "") + '>' + (soldOut ? "Sold out" : "Add to bag  +") + '</button></div></article>';
  }).join("") : '<div class="menu-loading">'+(query?'No Products Found. Try another name, category, or description.':'We’re preparing this part of the menu. Please check back soon.')+'</div>';
}
function renderCart() {
  const rows = [...state.cart.values()];
  const count = rows.reduce((n, row) => n + row.quantity, 0);
  const total = rows.reduce((sum, row) => sum + row.unitPrice * row.quantity, 0);
  $("#cart-count").textContent = count; $("#bag-count").textContent = count; $("#bag-total").textContent = money(total);
  const badge = $("#cart-count"); badge.classList.remove("bump"); requestAnimationFrame(() => badge.classList.add("bump"));
  $("#checkout-submit").disabled = rows.length === 0;
  $("#clear-bag-open").disabled = rows.length === 0;
  $("#bag-items").innerHTML = rows.length ? rows.map(({ product, quantity, size, key }) =>
    '<div class="bag-row"><img src="' + escapeHtml(photoFor(product)) + '" alt=""><span><b>' + escapeHtml(product.name) + '</b><small>' + escapeHtml(size) + ' · ' + money(rowUnitPrice(product, size)) + ' each</small><span class="bag-qty"><button type="button" data-step="-1" data-key="' + escapeHtml(key) + '" aria-label="Remove one">−</button><span>' + quantity + '</span><button type="button" data-step="1" data-key="' + escapeHtml(key) + '" aria-label="Add one">+</button></span></span><b class="bag-price">' + money(rowUnitPrice(product, size) * quantity) + '</b></div>'
  ).join("") : '<p class="bag-empty">Your bag is waiting for something lovely.</p>';
}
function rowUnitPrice(product, size) { return sizePrice(product, size); }
function addToBag(id, size) {
  const product = state.products.find(p => Number(p.id) === Number(id));
  if (!product) return;
  if ((product.sizes?.length || 0) > 1 && !size) { toast("Choose a drink size first."); return; }
  const pickedSize = size || product.sizes?.[0] || "Regular";
  const key = Number(id) + ":" + pickedSize;
  const row = state.cart.get(key);
  state.cart.set(key, { key, product, size: pickedSize, unitPrice: sizePrice(product, pickedSize), quantity: (row?.quantity || 0) + 1 });
  renderCart(); toast(product.name + " added to your bag.");
}
function changeQuantity(key, step) {
  const row = state.cart.get(key); if (!row) return;
  row.quantity += Number(step);
  if (row.quantity <= 0) state.cart.delete(key);
  renderCart();
}
async function loadMenu() {
  const response = await fetch("/api/public/products", { credentials: "same-origin" });
  if (!response.ok) throw new Error("We couldn’t load the menu just now.");
  state.products = await response.json();
  renderTabs(); renderProducts();
}
async function placeOrder(event) {
  if (event) event.preventDefault();
  const button = $("#checkout-submit");
  const error = $("#checkout-error");
  error.textContent = "";
  const rows = [...state.cart.values()];
  if (!rows.length) return;
  let trackingTab = null;
  try {
    trackingTab = window.open("about:blank", "_blank");
    if (trackingTab) { trackingTab.opener = null; trackingTab.document.write("<!doctype html><title>Kapeng Barako · Order Update</title><body style='font:16px Arial;padding:40px;color:#4b2618'>Preparing your secure order tracking page…</body>"); trackingTab.document.close(); }
  } catch { trackingTab = null; }
  button.disabled = true; button.textContent = "Placing your order…";
  try {
    const payload = {
      items: rows.map(({ product, quantity, size }) => ({ productId: Number(product.id), quantity, size })),
      paymentMethod: state.payment,
      customerName: $("#customer-name").value.trim(),
      contactNumber: $("#customer-phone").value.trim(),
      instructions: $("#customer-instructions").value.trim() || null
    };
    const payloadKey = JSON.stringify(payload);
    if (!state.orderRequestKey || state.orderRequestPayload !== payloadKey) {
      state.orderRequestKey = crypto.randomUUID ? crypto.randomUUID() : "kb-" + Date.now() + "-" + Math.random().toString(36).slice(2);
      state.orderRequestPayload = payloadKey;
    }
    const csrfResponse = await fetch("/api/csrf", { credentials: "same-origin" });
    if (!csrfResponse.ok) throw new Error("Please refresh the page and try again.");
    const csrf = await csrfResponse.json();
    const response = await fetch("/api/public/orders", {
      method: "POST", credentials: "same-origin",
      headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrf.token, "Idempotency-Key": state.orderRequestKey },
      body: JSON.stringify(payload)
    });
    const order = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(order.message || "We couldn’t place that order. Please try again.");
    const trackingUrl = "/track.html?token=" + encodeURIComponent(order.trackingToken);
    rememberTrackingToken(order.trackingToken);
    await refreshActiveOrderLink();
    if (trackingTab) trackingTab.location.replace(trackingUrl);
    else toast("Your order was placed. Use Track order in the header to open its updates.");
    state.orderRequestKey = null; state.orderRequestPayload = null;
    state.cart.clear();renderCart();
    $("#customer-name").value="";$("#customer-phone").value="";$("#customer-instructions").value="";
    $("#cart-dialog").close();
    $("#menu").scrollIntoView({behavior:"smooth"});
    if (trackingTab) trackingTab.focus();
  } catch (errorValue) {
    error.textContent = !navigator.onLine
      ? "You’re offline. Reconnect to place your order. Your order was not submitted."
      : errorValue.message === "Failed to fetch"
        ? "We couldn’t reach the shop server. Please check your connection and try again. Your order was not submitted."
        : errorValue.message || "We couldn’t place that order. Please try again.";
    if (trackingTab) trackingTab.close();
  } finally {
    button.innerHTML = 'Place your order <span>↗</span>';
    button.disabled = state.cart.size === 0;
  }
}
$("#year").textContent = new Date().getFullYear();
refreshActiveOrderLink();
setInterval(()=>{if(!document.hidden)refreshActiveOrderLink();},60_000);
window.addEventListener("focus",()=>{if(!document.hidden)refreshActiveOrderLink();});
document.addEventListener("visibilitychange", () => { if (!document.hidden) refreshActiveOrderLink(); });
$("#cart-open").addEventListener("click", () => $("#cart-dialog").showModal());
$("#cart-close").addEventListener("click", () => $("#cart-dialog").close());
$("#clear-bag-open").addEventListener("click",()=>{if(state.cart.size)$("#clear-bag-dialog").showModal();});
$("#clear-bag-cancel").addEventListener("click",()=>$("#clear-bag-dialog").close("cancel"));
$("#clear-bag-close").addEventListener("click",()=>$("#clear-bag-dialog").close("cancel"));
$("#clear-bag-confirm").addEventListener("click",()=>{state.cart.clear();renderCart();$("#clear-bag-dialog").close("confirm");});
$("#checkout-form").addEventListener("submit", event => { event.preventDefault(); openPaymentConfirmation(); });
$("#category-tabs").addEventListener("click", event => {
  const button = event.target.closest("[data-category]"); if (!button) return;
  state.category = button.dataset.category; renderTabs(); renderProducts();
});
$("#menu-search-input").addEventListener("input",event=>{state.search=event.target.value;$("#menu-search-clear").hidden=!state.search;renderProducts();});
$("#menu-search-clear").addEventListener("click",()=>{$("#menu-search-input").value="";state.search="";$("#menu-search-clear").hidden=true;renderProducts();$("#menu-search-input").focus();});
$("#product-grid").addEventListener("click", event => {
  const button = event.target.closest("[data-add]"); if (button) addToBag(button.dataset.add, button.closest(".product-info").querySelector(".product-size")?.value);
});
$("#product-grid").addEventListener("change", event => {
  const select = event.target.closest(".product-size"); if (!select) return;
  const info = select.closest(".product-info"), button = info.querySelector("[data-add]");
  const product = state.products.find(p => Number(p.id) === Number(button.dataset.add));
  button.disabled = !select.value || (product.stockQuantity != null && product.stockQuantity <= 0);
  info.querySelector("[data-product-price]").textContent = select.value ? money(sizePrice(product, select.value)) : "Choose size";
});
$("#bag-items").addEventListener("click", event => {
  const button = event.target.closest("[data-step]"); if (button) changeQuantity(button.dataset.key, button.dataset.step);
});
$("#payment-confirm-close").addEventListener("click", () => $("#payment-confirm-dialog").close());
$("#payment-confirm-submit").addEventListener("click", () => { $("#payment-confirm-dialog").close(); placeOrder(); });
document.querySelectorAll("[data-payment]").forEach(button => button.addEventListener("click", () => {
  state.payment = button.dataset.payment;
  document.querySelectorAll("[data-payment]").forEach(option => {
    option.classList.toggle("active", option === button);
    option.setAttribute("aria-pressed", String(option === button));
  });
  renderPaymentInstructions();
}));
function paymentLabel(method) { return ({ GCASH:"GCash", MAYA:"Maya", CARD:"Debit / credit card", CASH:"Cash" })[method] || method; }
function renderPaymentInstructions() {
  $("#payment-instructions").textContent = state.payment === "CASH"
    ? "Pay cash when you collect your order. Payment stays Pending Payment until the owner confirms the cash was received."
    : "Submit your order for owner review. Complete " + paymentLabel(state.payment) + " outside this website; the owner will verify receipt before approving your order.";
}
function openPaymentConfirmation() {
  const cash = state.payment === "CASH";
  $("#payment-confirm-title").textContent = cash ? "Place cash order" : "Submit " + paymentLabel(state.payment) + " order";
  $("#payment-confirm-description").textContent = cash
    ? "The owner will review and confirm the order. Payment remains pending until the owner records the cash as received."
    : "Your order will wait for owner confirmation. Payment is not recorded as Paid until the owner verifies that it was received.";
  $("#payment-confirm-submit").textContent = "Submit order";
  $("#payment-confirm-dialog").showModal();
}
document.querySelectorAll('.shop-nav a[href="#menu"]').forEach(a => a.addEventListener("click", () => $("#shop-nav").classList.remove("open")));
$("#menu-toggle").addEventListener("click", () => {
  const open = $("#shop-nav").classList.toggle("open");
  $("#menu-toggle").setAttribute("aria-expanded", String(open));
});
document.querySelectorAll('.shop-nav a[href="#coffee"],.shop-nav a[href="#tea"],.shop-nav a[href="#treats"]').forEach(link => {
  const slug = link.getAttribute("href").slice(1);
  link.addEventListener("click", event => {
    event.preventDefault();
    state.category = slug === "treats" ? "Treats" : slug[0].toUpperCase() + slug.slice(1);
    renderTabs(); renderProducts(); $("#menu").scrollIntoView({ behavior: "smooth" }); $("#shop-nav").classList.remove("open");
  });
});
loadMenu().catch(() => {
  const message = navigator.onLine ? "We couldn’t load the menu. Please check your connection and try again." : "You’re offline. Reconnect to load the menu.";
  $("#product-grid").innerHTML = '<div class="menu-loading">' + escapeHtml(message) + '</div>';
  toast(message);
});
renderPaymentInstructions();
fetch("/api/public/business").then(r=>r.ok?r.json():null).then(business=>{if(business){$("#business-name").textContent=business.name;$("#business-owner").textContent=business.ownerName;$("#business-location").textContent=business.location;$("#business-days").textContent=business.businessDays;$("#business-hours").textContent=business.businessHours;$("#business-telephone b").textContent=business.telephone;$("#business-mobile b").textContent=business.mobile;$("#business-telephone").href="tel:"+business.telephone.replace(/[^\d+]/g,"");$("#business-mobile").href="tel:"+business.mobile.replace(/[^\d+]/g,"");}}).catch(()=>{});
const heroWrap=$(".hero-image-wrap"),heroImage=$(".hero-image"),heroVideo=$("#hero-video"),heroCommercial=$("#hero-commercial-video"),heroLoading=$("#hero-video-loading");
const heroSlides=[{caption:"BREWED WITH HEART",video:null},{caption:"A FRESHLY POURED CUP",video:heroVideo,src:"/coffee-pour.mp4?v=b258a4d247d2da42286a"},{caption:"KAPENG BARAKO · PARA SA PUSO",video:heroCommercial,src:"/coffee-commercial.mp4?v=c46e820cf5ee23a0fbd3"}];
const heroPlayButton=$("#hero-video-play"),HERO_IMAGE_DURATION=10000;
let activeHeroSlide=0,heroTimer=null,heroDeadline=0,heroRemaining=HERO_IMAGE_DURATION;
function clearHeroTimer(){if(heroTimer!==null){clearTimeout(heroTimer);heroTimer=null;}heroDeadline=0;}
function scheduleHeroAdvance(delay=HERO_IMAGE_DURATION){
  clearHeroTimer();heroRemaining=Math.max(0,delay);if(document.hidden)return;
  heroDeadline=Date.now()+heroRemaining;heroTimer=setTimeout(()=>{heroTimer=null;heroRemaining=HERO_IMAGE_DURATION;updateHeroSlide(activeHeroSlide+1);},heroRemaining);
}
function showHeroPlayControl(){heroLoading.classList.remove("visible");heroPlayButton.hidden=false;}
function playHeroVideo(video,{resume=false}={}){
  if(video!==heroSlides[activeHeroSlide].video||document.hidden)return;
  clearHeroTimer();video.classList.add("is-active");heroWrap.classList.add("is-video-active");heroImage.setAttribute("aria-hidden","true");video.muted=true;video.loop=false;heroPlayButton.hidden=true;
  if(!video.getAttribute("src")){video.src=heroSlides[activeHeroSlide].src;video.load();}
  if(!resume){try{video.currentTime=0;}catch{}}
  heroLoading.classList.add("visible");
  video.play().then(()=>{if(video===heroSlides[activeHeroSlide].video)heroPlayButton.hidden=true;}).catch(()=>{if(video===heroSlides[activeHeroSlide].video){video.classList.remove("is-active");heroWrap.classList.remove("is-video-active");heroImage.setAttribute("aria-hidden","false");showHeroPlayControl();}});
}
function updateHeroSlide(index){
  clearHeroTimer();
  activeHeroSlide=(index+heroSlides.length)%heroSlides.length;
  const slide=heroSlides[activeHeroSlide];
  heroWrap.dataset.slide=String(activeHeroSlide);
  heroWrap.classList.toggle("is-video-active",activeHeroSlide!==0&&slide.video?.classList.contains("is-active"));
  heroImage.setAttribute("aria-hidden",String(heroWrap.classList.contains("is-video-active")));
  [heroVideo,heroCommercial].forEach(video=>{
    const selected=video===slide.video;video.classList.toggle("is-active",selected);
    if(!selected){video.pause();video.classList.remove("is-active");try{video.currentTime=0;}catch{}}
  });
  document.querySelectorAll("[data-hero-slide]").forEach(dot=>{
    const selected=Number(dot.dataset.heroSlide)===activeHeroSlide;
    if(selected)dot.setAttribute("aria-current","step");else dot.removeAttribute("aria-current");
  });
  $("#hero-slide-number").textContent=String(activeHeroSlide+1).padStart(2,"0")+" / 03";
  $("#hero-slide-caption").textContent=slide.caption;
  heroLoading.classList.remove("visible");heroPlayButton.hidden=true;
  if(!slide.video){heroRemaining=HERO_IMAGE_DURATION;scheduleHeroAdvance(heroRemaining);return;}
  if(document.hidden)return;
  showHeroPlayControl();scheduleHeroAdvance(HERO_IMAGE_DURATION);
}
function showHeroVideoError(video){
  if(video!==heroSlides[activeHeroSlide].video)return;
  heroLoading.classList.remove("visible");heroPlayButton.hidden=true;toast("This coffee film could not load. The slideshow will continue.");updateHeroSlide(0);
}
[heroVideo,heroCommercial].forEach(video=>{
  video.addEventListener("loadeddata",()=>{if(video===heroSlides[activeHeroSlide].video)heroLoading.classList.remove("visible");});
  video.addEventListener("waiting",()=>{if(video===heroSlides[activeHeroSlide].video)heroLoading.classList.add("visible");});
  video.addEventListener("playing",()=>{if(video===heroSlides[activeHeroSlide].video){heroLoading.classList.remove("visible");heroPlayButton.hidden=true;}});
  video.addEventListener("ended",()=>{if(video===heroSlides[activeHeroSlide].video)updateHeroSlide(activeHeroSlide+1);});
  video.addEventListener("error",()=>showHeroVideoError(video));
});
heroPlayButton.addEventListener("click",()=>{const video=heroSlides[activeHeroSlide].video;if(video)playHeroVideo(video,{resume:true});});
document.addEventListener("visibilitychange",()=>{
  const video=heroSlides[activeHeroSlide].video;
  if(document.hidden){
    if(heroTimer!==null){heroRemaining=Math.max(0,heroDeadline-Date.now());clearHeroTimer();}
    video?.pause();heroLoading.classList.remove("visible");
  }else if(!video){scheduleHeroAdvance(heroRemaining||HERO_IMAGE_DURATION);}
  else if(!video.ended)playHeroVideo(video,{resume:true});
  else updateHeroSlide(activeHeroSlide+1);
});
$("#hero-slide-previous").addEventListener("click",()=>updateHeroSlide(activeHeroSlide-1));
$("#hero-slide-next").addEventListener("click",()=>updateHeroSlide(activeHeroSlide+1));
document.querySelectorAll("[data-hero-slide]").forEach(dot=>dot.addEventListener("click",()=>updateHeroSlide(Number(dot.dataset.heroSlide))));
scheduleHeroAdvance(HERO_IMAGE_DURATION);
const offlineBanner=$("#offline-banner"),updateConnection=()=>{if(offlineBanner)offlineBanner.hidden=navigator.onLine;};
updateConnection();window.addEventListener("online",updateConnection);window.addEventListener("offline",updateConnection);
