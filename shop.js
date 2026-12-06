const $ = (selector, root = document) => root.querySelector(selector);
const state = { products: [], cart: new Map(), category: "All", payment: "GCASH" };
const money = value => new Intl.NumberFormat("en-PH", { style: "currency", currency: "PHP" }).format(Number(value || 0));
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, ch => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[ch]));
const photoByCategory = category => {
  const value = String(category || "").toLowerCase();
  if (value.includes("tea")) return "https://images.unsplash.com/photo-1544787219-7f47ccb76574?auto=format&fit=crop&w=900&q=82";
  if (value.includes("treat") || value.includes("pastr") || value.includes("bak")) return "https://images.unsplash.com/photo-1509440159596-0249088772ff?auto=format&fit=crop&w=900&q=82";
  if (value.includes("cold") || value.includes("ice")) return "https://images.unsplash.com/photo-1517701604599-bb29b565090c?auto=format&fit=crop&w=900&q=82";
  return "https://images.unsplash.com/photo-1461023058943-07fcbe16d735?auto=format&fit=crop&w=900&q=82";
};
function photoFor(product) { return product.imageUrl || photoByCategory(product.category); }
function toast(message) {
  const el = $("#shop-toast"); el.textContent = message; el.classList.add("show");
  clearTimeout(toast.timer); toast.timer = setTimeout(() => el.classList.remove("show"), 2800);
}
function renderTabs() {
  const categories = ["All", ...new Set(state.products.map(p => p.category).filter(Boolean))];
  $("#category-tabs").innerHTML = categories.map(category =>
    '<button type="button" class="' + (category === state.category ? "active" : "") + '" data-category="' + escapeHtml(category) + '">' + escapeHtml(category) + "</button>"
  ).join("");
}
function renderProducts() {
  const products = state.products.filter(p => state.category === "All" || p.category === state.category);
  $("#menu-count").textContent = products.length + (products.length === 1 ? " item" : " items") + " · made fresh for you";
  $("#product-grid").innerHTML = products.length ? products.map(product => {
    const soldOut = product.stockQuantity != null && product.stockQuantity <= 0;
    return '<article class="product-card"><div class="product-photo-wrap"><img class="product-photo" src="' + escapeHtml(photoFor(product)) + '" alt="' + escapeHtml(product.name) + '" loading="lazy"><span class="photo-tag">' + escapeHtml(product.category || "Made fresh") + '</span></div><div class="product-info"><div class="product-title-row"><h3>' + escapeHtml(product.name) + '</h3><span class="product-price">' + money(product.price) + '</span></div><p class="product-description">' + escapeHtml(product.description || "A little comfort, freshly prepared.") + '</p><button class="product-action" type="button" data-add="' + Number(product.id) + '"' + (soldOut ? " disabled" : "") + '>' + (soldOut ? "Sold out" : "Add to bag  +") + '</button></div></article>';
  }).join("") : '<div class="menu-loading">We’re preparing this part of the menu. Please check back soon.</div>';
}
function renderCart() {
  const rows = [...state.cart.values()];
  const count = rows.reduce((n, row) => n + row.quantity, 0);
  const total = rows.reduce((sum, row) => sum + Number(row.product.price) * row.quantity, 0);
  $("#cart-count").textContent = count; $("#bag-count").textContent = count; $("#bag-total").textContent = money(total);
  $("#checkout-submit").disabled = rows.length === 0;
  $("#bag-items").innerHTML = rows.length ? rows.map(({ product, quantity }) =>
    '<div class="bag-row"><img src="' + escapeHtml(photoFor(product)) + '" alt=""><span><b>' + escapeHtml(product.name) + '</b><small>' + money(product.price) + ' each</small><span class="bag-qty"><button type="button" data-step="-1" data-id="' + Number(product.id) + '" aria-label="Remove one">−</button><span>' + quantity + '</span><button type="button" data-step="1" data-id="' + Number(product.id) + '" aria-label="Add one">+</button></span></span><b class="bag-price">' + money(Number(product.price) * quantity) + '</b></div>'
  ).join("") : '<p class="bag-empty">Your bag is waiting for something lovely.</p>';
}
function addToBag(id) {
  const product = state.products.find(p => Number(p.id) === Number(id));
  if (!product) return;
  const row = state.cart.get(Number(id));
  state.cart.set(Number(id), { product, quantity: (row?.quantity || 0) + 1 });
  renderCart(); toast(product.name + " added to your bag.");
}
function changeQuantity(id, step) {
  const row = state.cart.get(Number(id)); if (!row) return;
  row.quantity += Number(step);
  if (row.quantity <= 0) state.cart.delete(Number(id));
  renderCart();
}
async function loadMenu() {
  const response = await fetch("/api/public/products", { credentials: "same-origin" });
  if (!response.ok) throw new Error("We couldn’t load the menu just now.");
  state.products = await response.json();
  renderTabs(); renderProducts();
}
async function placeOrder(event) {
  event.preventDefault();
  const button = $("#checkout-submit");
  const error = $("#checkout-error");
  error.textContent = "";
  const rows = [...state.cart.values()];
  if (!rows.length) return;
  button.disabled = true; button.textContent = "Placing your order…";
  try {
    const csrfResponse = await fetch("/api/csrf", { credentials: "same-origin" });
    if (!csrfResponse.ok) throw new Error("Please refresh the page and try again.");
    const csrf = await csrfResponse.json();
    const response = await fetch("/api/public/orders", {
      method: "POST", credentials: "same-origin",
      headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrf.token },
      body: JSON.stringify({
        items: rows.map(({ product, quantity }) => ({ productId: Number(product.id), quantity })),
        paymentMethod: state.payment,
        customerName: $("#customer-name").value.trim() || null
      })
    });
    const order = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(order.message || "We couldn’t place that order. Please try again.");
    $("#cart-dialog").close();
    $("#success-order").textContent = order.orderNumber + " · " + money(order.total) + " · " + order.items.reduce((n, item) => n + item.quantity, 0) + " items";
    $("#success-dialog").showModal();
    state.cart.clear(); $("#customer-name").value = ""; renderCart();
    await loadMenu().catch(() => {});
  } catch (errorValue) {
    error.textContent = errorValue.message || "We couldn’t place that order. Please try again.";
  } finally {
    button.innerHTML = 'Place your order <span>↗</span>';
    button.disabled = state.cart.size === 0;
  }
}
$("#year").textContent = new Date().getFullYear();
$("#cart-open").addEventListener("click", () => $("#cart-dialog").showModal());
$("#cart-close").addEventListener("click", () => $("#cart-dialog").close());
$("#checkout-form").addEventListener("submit", placeOrder);
$("#category-tabs").addEventListener("click", event => {
  const button = event.target.closest("[data-category]"); if (!button) return;
  state.category = button.dataset.category; renderTabs(); renderProducts();
});
$("#product-grid").addEventListener("click", event => {
  const button = event.target.closest("[data-add]"); if (button) addToBag(button.dataset.add);
});
$("#bag-items").addEventListener("click", event => {
  const button = event.target.closest("[data-step]"); if (button) changeQuantity(button.dataset.id, button.dataset.step);
});
document.querySelectorAll("[data-close-success]").forEach(button => button.addEventListener("click", () => $("#success-dialog").close()));
document.querySelectorAll("[data-payment]").forEach(button => button.addEventListener("click", () => {
  state.payment = button.dataset.payment;
  document.querySelectorAll("[data-payment]").forEach(option => option.classList.toggle("active", option === button));
}));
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
  $("#product-grid").innerHTML = '<div class="menu-loading">The menu is taking a coffee break. Please try again in a moment.</div>';
  toast("We couldn’t load the menu.");
});