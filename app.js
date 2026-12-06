const $ = (selector) => document.querySelector(selector);
const state = { products: [], orders: [], dashboard: null, profile: null, cart: new Map(), category: 'All', paymentMethod: 'CASH', receiptOrder: null };
const money = value => new Intl.NumberFormat('en-PH', { style: 'currency', currency: 'PHP' }).format(Number(value || 0));
const phtDate = (value, options = {}) => new Intl.DateTimeFormat('en-PH', { timeZone: 'Asia/Manila', ...options }).format(new Date(value));
const artStyles = ['art-coffee','art-latte','art-matcha','art-cold','art-choco','art-tea','art-cookie','art-croissant'];
const productStyle = product => artStyles[(Number(product.id || 0) + product.name.length) % artStyles.length];
const productArt = product => {
  if (product.imageUrl) return '<img class="product-photo" src="' + escapeAttr(product.imageUrl) + '" alt="">';
  if (product.category === 'Treats') return '<span class="food-art">' + (product.name.toLowerCase().includes('cookie') ? '\u{1F36A}' : '\u{1F950}') + '</span>';
  return '<div class="drink-cup"><span></span></div>';
};
function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));
}
function escapeAttr(value) { return escapeHtml(value).replace(/"/g, '&quot;'); }
let authRedirecting = false;
async function api(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const method = (options.method || 'GET').toUpperCase();
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    await fetch('/api/csrf', { credentials: 'same-origin' });
    const token = document.cookie.split('; ').find((row) => row.startsWith('XSRF-TOKEN='))?.split('=').slice(1).join('=');
    if (token) headers.set('X-XSRF-TOKEN', decodeURIComponent(token));
  }
  const response = await fetch('/api' + path, { ...options, headers, credentials: 'same-origin' });
  if (response.status === 401) {
    if (!authRedirecting) {
      authRedirecting = true;
      window.location.replace('/login');
    }
    throw new Error('Please sign in to manage the owner workspace.');
  }
  const data = response.status === 204 ? null : await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data?.message || ('Request failed (' + response.status + ')'));
  return data;
}
function toast(message) {
  const element = $('#toast'); element.textContent = message; element.classList.add('show');
  clearTimeout(toast.timer); toast.timer = setTimeout(() => element.classList.remove('show'), 3200);
}
function setBusy(button, busy, label) {
  if (!button) return;
  button.disabled = busy;
  if (label) button.dataset.originalLabel ||= button.textContent;
  button.textContent = busy ? 'Please wait…' : (button.dataset.originalLabel || button.textContent);
}
function setHeaderDate() {
  $('#today-label').textContent = phtDate(new Date(), { weekday: 'short', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
}
function methodName(method) {
  return ({CASH:'Cash', GCASH:'GCash', MAYA:'Maya', CARD:'Card'})[String(method || '').toUpperCase()] || method || '—';
}
function renderProfile() {
  if (!state.profile) return;
  $('#owner-name').textContent = state.profile.name;
  $('#owner-avatar').src = state.profile.photoUrl || '/icon.svg';
  $('#owner-avatar').alt = state.profile.name + ' profile';
  $('#welcome-owner').textContent = state.profile.name.split(/\s+/)[0];
  $('#profile-name').value = state.profile.name;
  $('#profile-tagline').value = state.profile.tagline;
  document.title = 'Kapeng Barako | ' + state.profile.name;
}
function renderCategories() {
  const cats = ['All', ...new Set(state.products.map(p => p.category))];
  $('#categories').innerHTML = cats.map(c => '<button class="category-pill ' + (state.category === c ? 'active' : '') + '" data-category="' + escapeAttr(c) + '">' + escapeHtml(c) + '</button>').join('');
}
function renderProducts() {
  const q = $('#search').value.trim().toLowerCase();
  const found = state.products.filter(p => p.available && (state.category === 'All' || p.category === state.category) && (!q || (p.name + ' ' + p.category + ' ' + p.description).toLowerCase().includes(q)));
  $('#item-count').textContent = found.length + (found.length === 1 ? ' item' : ' items');
  $('#product-grid').innerHTML = found.length ? found.map(p => '<article class="product-card" data-id="' + p.id + '" tabindex="0" aria-label="Add ' + escapeAttr(p.name) + ' to order"><div class="product-art ' + productStyle(p) + '" style="--art:' + productColor(p.category) + '">' + productArt(p) + '<span class="art-garnish">' + escapeHtml(p.category) + '</span></div><div class="product-name"><span>' + escapeHtml(p.name) + '</span><button class="add-product" aria-label="Add ' + escapeAttr(p.name) + '">+</button></div><div class="product-price">' + money(p.price) + '</div></article>').join('') : '<div class="empty-cart"><b>No menu items found</b><p>Try another category or search.</p></div>';
}
function productColor(category) {
  const colors = {Coffee:'#ead9c7',Tea:'#dfe8d3',Treats:'#f1e3c9'};
  return colors[category] || '#ead9c7';
}
function addToCart(id) {
  const p = state.products.find(item => item.id === Number(id));
  if (!p || !p.available) return;
  const row = state.cart.get(p.id);
  state.cart.set(p.id, { product: p, quantity: (row?.quantity || 0) + 1 });
  renderCart();
}
function renderCart() {
  const rows = [...state.cart.values()];
  $('#cart-items').innerHTML = rows.length ? rows.map(({product:p,quantity}) => '<div class="cart-row"><div class="cart-thumb" style="--art:' + productColor(p.category) + '">' + (p.imageUrl ? '<img src="' + escapeAttr(p.imageUrl) + '" alt="">' : '☕') + '</div><div class="cart-product"><b>' + escapeHtml(p.name) + '</b><small>' + money(p.price) + ' each</small></div><span class="cart-price">' + money(Number(p.price) * quantity) + '</span><div class="quantity-control"><button data-step="-1" data-id="' + p.id + '" aria-label="Remove one">−</button><span>' + quantity + '</span><button data-step="1" data-id="' + p.id + '" aria-label="Add one">+</button><small>' + quantity + ' × ' + money(p.price) + '</small></div></div>').join('') : '<div class="empty-cart"><span>☕</span><b>Your order is waiting</b><p>Tap a menu item to get started.</p></div>';
  const total = rows.reduce((sum, row) => sum + Number(row.product.price) * row.quantity, 0);
  $('#subtotal').textContent = money(total); $('#total').textContent = money(total);
  $('#checkout-total').textContent = money(total); $('#checkout-button').disabled = rows.length === 0;
}
function statusBadge(status) {
  const value = String(status || 'PENDING').toLowerCase().replaceAll('_',' ');
  return '<span class="status-badge status-' + value.replaceAll(' ','-') + '">' + escapeHtml(value) + '</span>';
}
function renderOrders() {
  const host = $('#orders-list');
  if (!state.orders.length) { host.innerHTML = '<div class="order-empty">No transactions yet. Start an order at the counter.</div>'; return; }
  host.innerHTML = [...state.orders].sort((a,b)=>new Date(b.createdAt)-new Date(a.createdAt)).map(o => '<div class="order-entry"><b>' + escapeHtml(o.orderNumber) + '</b><span>' + escapeHtml(o.customerName || 'Walk-in') + '</span><span>' + o.items.reduce((n,i)=>n+i.quantity,0) + ' items</span><span>' + methodName(o.paymentMethod) + '</span><span>' + statusBadge(o.paymentStatus) + '</span><b>' + money(o.total) + '</b><span>' + phtDate(o.createdAt,{month:'short',day:'numeric',hour:'numeric',minute:'2-digit'}) + '</span></div>').join('');
}
function renderProductsAdmin() {
  const host = $('#products-list');
  if (!state.products.length) { host.innerHTML = '<div class="order-empty">No menu products yet. Add your first product.</div>'; return; }
  host.innerHTML = state.products.map(p => '<div class="product-entry"><span class="managed-product"><span class="managed-thumb" style="--art:' + productColor(p.category) + '">' + (p.imageUrl ? '<img src="' + escapeAttr(p.imageUrl) + '" alt="">' : '☕') + '</span><span><b>' + escapeHtml(p.name) + '</b><small>' + escapeHtml(p.description || 'No description') + '</small></span></span><span>' + escapeHtml(p.category) + '</span><b>' + money(p.price) + '</b><span>' + (p.stockQuantity == null ? 'Unlimited' : p.stockQuantity) + '</span>' + statusBadge(p.available ? 'AVAILABLE' : 'UNAVAILABLE') + '<span class="table-actions"><button data-edit-product="' + p.id + '">Edit</button><button data-delete-product="' + p.id + '">Delete</button></span></div>').join('');
}
function renderDashboard() {
  if (!state.dashboard) return;
  const d = state.dashboard;
  $('#sales-total').textContent = money(d.salesToday);
  $('#sales-orders').textContent = d.ordersToday;
  $('#sales-products').textContent = d.totalProducts;
  const lowStock = state.products.filter(product => product.stockQuantity != null && product.stockQuantity <= 5);
  $('#low-stock-items').textContent = lowStock.length;
  $('#completed-orders').textContent = state.orders.filter(order => order.status === 'COMPLETED').length;
  $('#voided-orders').textContent = state.orders.filter(order => order.status === 'CANCELLED').length;
  $('#order-count').textContent = state.orders.filter(o => o.paymentStatus === 'PAID').length;
  const points = d.salesOverview || [];
  const max = Math.max(1, ...points.map(p => Number(p.total)));
  $('#sales-chart').innerHTML = points.map(point => '<div class="chart-column" title="' + escapeAttr(point.label + ': ' + money(point.total)) + '"><b>' + (Number(point.total) ? money(point.total) : '') + '</b><span class="chart-bar" style="--bar-height:' + Math.max(3, Number(point.total) / max * 100) + '%"></span><small>' + escapeHtml(point.label) + '</small></div>').join('');
  const methods = d.paymentBreakdown || {};
  const labels = {CASH:'Cash',GCASH:'GCash',MAYA:'Maya',CARD:'Card'};
  $('#payment-breakdown').innerHTML = Object.entries(methods).map(([key,value]) => '<div class="method-row"><span><i class="method-dot dot-' + key.toLowerCase() + '"></i>' + (labels[key] || escapeHtml(key)) + '</span><b>' + money(value) + '</b></div>').join('');
  const recent = d.recentOrders || [];
  $('#recent-list').innerHTML = recent.length ? recent.slice(0,6).map(o => '<div class="recent-entry"><span class="recent-icon">☕</span><span><b>' + escapeHtml(o.customerName || 'Walk-in') + '</b><small>' + escapeHtml(o.orderNumber) + ' · ' + phtDate(o.createdAt,{hour:'numeric',minute:'2-digit'}) + '</small></span>' + statusBadge(o.paymentStatus) + '<b>' + money(o.total) + '</b></div>').join('') : '<div class="empty-inline">Your first paid order will appear here.</div>';
  const queue = [...state.orders].sort((a,b)=>new Date(b.createdAt)-new Date(a.createdAt)).slice(0,5);
  $('#queue-list').innerHTML = queue.length ? queue.map(order => '<div class="queue-entry"><span class="queue-mark">☕</span><span><b>' + escapeHtml(order.customerName || 'Walk-in') + '</b><small>' + escapeHtml(order.orderNumber) + ' · ' + phtDate(order.createdAt,{hour:'numeric',minute:'2-digit'}) + '</small></span>' + statusBadge(order.status) + '<b>' + money(order.total) + '</b></div>').join('') : '<div class="empty-inline">Orders will appear here as they come in.</div>';
  $('#stock-list').innerHTML = lowStock.length ? lowStock.slice(0,5).map(product => '<div class="stock-entry"><span class="stock-mark">▦</span><span><b>' + escapeHtml(product.name) + '</b><small>' + escapeHtml(product.category) + '</small></span><span class="stock-quantity' + (product.stockQuantity <= 2 ? ' critical' : '') + '">' + product.stockQuantity + ' left</span></div>').join('') : '<div class="empty-inline">Everything is stocked up.</div>';
  const activity = d.recentActivities || [];
  $('#activity-list').innerHTML = activity.length ? activity.slice(0,5).map(item => '<div class="activity-entry"><span class="activity-dot"></span><span><b>' + escapeHtml(item.message) + '</b><small>' + phtDate(item.occurredAt,{month:'short',day:'numeric',hour:'numeric',minute:'2-digit'}) + '</small></span></div>').join('') : '<div class="empty-inline">No recent changes.</div>';
}
function renderAll() {
  setHeaderDate(); renderProfile(); renderCategories(); renderProducts(); renderCart(); renderOrders(); renderProductsAdmin(); renderDashboard();
}
async function loadAll() {
  try {
    const [products, orders, profile, dashboard] = await Promise.all([
      api('/products?includeUnavailable=true'), api('/orders'), api('/profile'), api('/dashboard')
    ]);
    state.products = products; state.orders = orders; state.profile = profile; state.dashboard = dashboard;
    renderAll();
  } catch (error) {
    toast(error.message.includes('Failed to fetch') ? 'Connect to the Java service and Kapeng Barako database to continue.' : error.message);
  }
}
function switchView(view) {
  for (const key of ['overview','menu','orders','products']) $('#' + key + '-view').classList.toggle('hidden', key !== view);
  document.querySelectorAll('.nav-link').forEach(button => button.classList.toggle('active', button.dataset.view === view));
  $('#crumb-view').textContent = ({overview:'Overview',menu:'Point of sale',orders:'Transactions',products:'Products'})[view];
  if (view === 'menu') { renderCategories(); renderProducts(); renderCart(); }
}
function openReceipt(order) {
  state.receiptOrder = order;
  $('#receipt-eyebrow').textContent = 'PAYMENT CONFIRMED';
  $('#receipt-message').textContent = 'Would you like to print your receipt?';
  $('#receipt-order').innerHTML = '<b>' + escapeHtml(order.orderNumber) + '</b><span>' + money(order.total) + ' · ' + methodName(order.paymentMethod) + '</span>';
  $('#receipt-dialog').showModal();
}
function openProductEditor(product) {
  $('#product-form').reset();
  $('#product-id').value = product?.id || '';
  $('#product-dialog-title').textContent = product ? 'Edit product' : 'Add product';
  $('#product-name').value = product?.name || '';
  $('#product-category').value = product?.category || 'Coffee';
  $('#product-description').value = product?.description || '';
  $('#product-price').value = product?.price || '';
  $('#product-stock').value = product?.stockQuantity ?? '';
  $('#product-available').checked = product?.available ?? true;
  $('#product-dialog').showModal();
}
function setPaymentMethod(method) {
  state.paymentMethod = method;
  document.querySelectorAll('.method').forEach(button => button.classList.toggle('active', button.dataset.method === method));
  const cash = method === 'CASH';
  $('#cash-fields').classList.toggle('hidden', !cash);
  const onlineLabels = {GCASH:'Complete GCash payment',MAYA:'Complete Maya payment',CARD:'Complete card payment'};
  $('#finish-sale').innerHTML = cash ? 'Complete cash sale <span>→</span>' : onlineLabels[method] + ' <span>→</span>';
}
async function submitOrder() {
  const total = [...state.cart.values()].reduce((sum,row)=>sum + Number(row.product.price)*row.quantity,0);
  const received = Number($('#amount-received').value || 0);
  if (state.paymentMethod === 'CASH' && received < total) { toast('Amount received must cover the total.'); return; }
  const button = $('#finish-sale'); button.disabled = true;
  try {
    const order = await api('/orders', { method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({
      items:[...state.cart.values()].map(row=>({productId:row.product.id,quantity:row.quantity})),
      paymentMethod:state.paymentMethod, amountReceived:state.paymentMethod === 'CASH' ? received : null,
      customerName:$('#customer-name').value.trim() || null
    })});
    $('#payment-dialog').close(); state.cart.clear(); $('#customer-name').value=''; renderCart();
    if (order.checkoutUrl) { toast('Opening secure payment checkout…'); window.location.assign(order.checkoutUrl); return; }
    await loadAll(); openReceipt(order);
  } catch (error) { toast(error.message); }
  finally { button.disabled = false; }
}
async function handlePaymentReturn() {
  const params = new URLSearchParams(location.search);
  const action = params.get('payment'); const orderNumber = params.get('order');
  if (!action || !orderNumber) return;
  history.replaceState({}, '', location.pathname);
  if (action === 'cancel') {
    try { await api('/orders/' + encodeURIComponent(orderNumber), {method:'DELETE'}); } catch {}
    await loadAll(); toast('Checkout canceled. No payment was recorded.');
    return;
  }
  for (let attempt=0; attempt<20; attempt++) {
    try {
      const order = await api('/orders/' + encodeURIComponent(orderNumber));
      if (order.paymentStatus === 'PAID') { await loadAll(); openReceipt(order); return; }
    } catch {}
    await new Promise(resolve => setTimeout(resolve, 1500));
  }
  toast('Payment is still pending. The order will update when PayMongo confirms it.');
  await loadAll();
}
document.addEventListener('click', async event => {
  const jump = event.target.closest('[data-jump]');
  if (jump) { switchView(jump.dataset.jump); return; }
  const productCard = event.target.closest('.product-card');
  if (productCard) { addToCart(productCard.dataset.id); return; }
  const categoryButton = event.target.closest('[data-category]');
  if (categoryButton) { state.category = categoryButton.dataset.category; renderCategories(); renderProducts(); return; }
  const quantityButton = event.target.closest('[data-step]');
  if (quantityButton) { const row=state.cart.get(Number(quantityButton.dataset.id)); if(row){row.quantity+=Number(quantityButton.dataset.step);if(row.quantity<1)state.cart.delete(Number(quantityButton.dataset.id));renderCart();}return; }
  const nav = event.target.closest('.nav-link');
  if (nav) { switchView(nav.dataset.view); return; }
  const method = event.target.closest('.method');
  if (method) { setPaymentMethod(method.dataset.method); return; }
  const edit = event.target.closest('[data-edit-product]');
  if (edit) { openProductEditor(state.products.find(p=>p.id===Number(edit.dataset.editProduct))); return; }
  const remove = event.target.closest('[data-delete-product]');
  if (remove && window.confirm('Delete this product from the menu? Past receipts keep their saved item and price.')) {
    try { await api('/products/' + remove.dataset.deleteProduct,{method:'DELETE'}); await loadAll(); toast('Product removed from menu.'); } catch(error) { toast(error.message); }
  }
});
$('#search').addEventListener('input',renderProducts);
$('#clear-cart').addEventListener('click',()=>{state.cart.clear();renderCart();});
$('#filter-button').addEventListener('click',()=>{state.category='All';renderCategories();renderProducts();$('#search').focus();});
$('#checkout-button').addEventListener('click',()=>{
  const total=[...state.cart.values()].reduce((sum,row)=>sum+Number(row.product.price)*row.quantity,0);
  $('#modal-total').textContent=money(total);$('#amount-received').value=total.toFixed(2);$('#change-due').textContent=money(0);
  setPaymentMethod('CASH');$('#payment-dialog').showModal();
});
$('#amount-received').addEventListener('input',()=>{const total=[...state.cart.values()].reduce((sum,row)=>sum+Number(row.product.price)*row.quantity,0);$('#change-due').textContent=money(Math.max(0,Number($('#amount-received').value||0)-total));});
$('#payment-form').addEventListener('submit',event=>{if(event.submitter?.value==='cancel')return;event.preventDefault();submitOrder();});
$('#add-product').addEventListener('click',()=>openProductEditor(null));
document.querySelectorAll('[data-close]').forEach(button=>button.addEventListener('click',()=>$('#'+button.dataset.close).close()));
$('#product-form').addEventListener('submit',async event=>{
  event.preventDefault();
  const id=$('#product-id').value;
  const existing=state.products.find(product=>product.id===Number(id));
  const payload={name:$('#product-name').value.trim(),category:$('#product-category').value.trim(),description:$('#product-description').value.trim(),price:Number($('#product-price').value),imageUrl:existing?.imageUrl||null,available:$('#product-available').checked,stockQuantity:$('#product-stock').value===''?null:Number($('#product-stock').value)};
  const button=event.submitter;button.disabled=true;
  try{
    const product=await api(id?('/products/'+id):'/products',{method:id?'PUT':'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)});
    const image=$('#product-image').files[0];
    if(image){const form=new FormData();form.append('file',image);await api('/products/'+product.id+'/image',{method:'POST',body:form});}
    $('#product-dialog').close();await loadAll();toast('Product saved.');
  }catch(error){toast(error.message);}finally{button.disabled=false;}
});
$('#profile-form').addEventListener('submit',async event=>{
  event.preventDefault();const button=event.submitter;button.disabled=true;
  try{
    const profile=await api('/profile',{method:'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:$('#profile-name').value.trim(),tagline:$('#profile-tagline').value.trim()})});
    const photo=$('#profile-photo').files[0];
    if(photo){const form=new FormData();form.append('file',photo);state.profile=await api('/profile/photo',{method:'POST',body:form});} else state.profile=profile;
    renderProfile();$('#profile-dialog').close();toast('Owner profile updated.');
  }catch(error){toast(error.message);}finally{button.disabled=false;}
});
$('#edit-profile').addEventListener('click',()=>$('#profile-dialog').showModal());
$('#export-orders').addEventListener('click',()=>{
  if(!state.orders.length){toast('There are no transactions to export.');return;}
  const rows=[['Order','Customer','Items','Payment method','Payment status','Total PHP','Created at PHT'],...state.orders.map(o=>[o.orderNumber,o.customerName||'Walk-in',o.items.map(i=>i.quantity+' '+i.name).join('; '),methodName(o.paymentMethod),o.paymentStatus,o.total,phtDate(o.createdAt,{dateStyle:'short',timeStyle:'short'})])];
  const csv=rows.map(row=>row.map(v=>'"'+String(v??'').replaceAll('"','""')+'"').join(',')).join('\r\n');
  const link=document.createElement('a');link.href=URL.createObjectURL(new Blob([csv],{type:'text/csv'}));link.download='kapeng-barako-transactions.csv';link.click();URL.revokeObjectURL(link.href);
});
$('#download-receipt').addEventListener('click',()=>{if(state.receiptOrder)location.href='/api/orders/'+encodeURIComponent(state.receiptOrder.orderNumber)+'/receipt';});
$('#print-receipt').addEventListener('click',()=>{if(state.receiptOrder)window.open('/api/orders/'+encodeURIComponent(state.receiptOrder.orderNumber)+'/receipt?download=false','_blank','noopener');});
$('#product-grid').addEventListener('keydown',event=>{if((event.key==='Enter'||event.key===' ')&&event.target.matches('.product-card')){event.preventDefault();addToCart(event.target.dataset.id);}});
document.addEventListener('keydown',event=>{if(event.key==='/'&&!['INPUT','TEXTAREA'].includes(document.activeElement.tagName)){event.preventDefault();switchView('menu');$('#search').focus();}});
setHeaderDate();setInterval(setHeaderDate,30000);
const themeKey = 'kapeng-owner-theme';
const themeButton = $('#theme-toggle');
const savedTheme = localStorage.getItem(themeKey) || 'dark';
document.documentElement.dataset.theme = savedTheme;
themeButton.textContent = savedTheme === 'dark' ? '☼' : '☾';
themeButton.setAttribute('aria-label', savedTheme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode');
themeButton.addEventListener('click', () => {
  const theme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
  document.documentElement.dataset.theme = theme;
  localStorage.setItem(themeKey, theme);
  themeButton.textContent = theme === 'dark' ? '☼' : '☾';
  themeButton.setAttribute('aria-label', theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode');
});
loadAll().then(handlePaymentReturn);
if('serviceWorker' in navigator && location.protocol.startsWith('http')) navigator.serviceWorker.register('./sw.js').catch(()=>{});

