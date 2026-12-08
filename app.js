const $ = selector => document.querySelector(selector);
const state = { workspace: null, staffAccounts: [], products: [], orders: [], dashboard: null, profile: null, settings: null, payments: [], supplies: [], customers: [], bestSeller: null, customerPage: 1, customerPageSize: 20, customerQuery: "", customerSort: "newest", orderFilter: "ALL", knownOrders: new Set(), knownPayments: new Map(), knownInventoryAlerts: new Map(), initialOrdersLoaded: false };
const money = value => new Intl.NumberFormat("en-PH", { style:"currency", currency:"PHP" }).format(Number(value || 0));
const dateTime = value => value ? new Intl.DateTimeFormat("en-PH", { dateStyle:"medium", timeStyle:"short", timeZone:"Asia/Manila" }).format(new Date(value)) + " PHT" : "—";
const todayPht = () => new Intl.DateTimeFormat("en-CA", { timeZone:"Asia/Manila", year:"numeric", month:"2-digit", day:"2-digit" }).format(new Date());
const reportDateKey = value => value ? new Intl.DateTimeFormat("en-CA", { timeZone:"Asia/Manila", year:"numeric", month:"2-digit", day:"2-digit" }).format(new Date(value)) : "";
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, c => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#39;" }[c]));
function animateStat(el,value,format=String){
  const target=Math.round(Number(value)||0),from=Number(el.dataset.animatedValue??target);el.dataset.animatedValue=String(target);
  if(from===target){el.textContent=format(target);return;}
  if(window.matchMedia("(prefers-reduced-motion: reduce)").matches){el.textContent=format(target);return;}
  cancelAnimationFrame(el._counterFrame);const start=performance.now(),duration=620;
  const tick=now=>{const progress=Math.min(1,(now-start)/duration),eased=1-Math.pow(1-progress,3);el.textContent=format(Math.round(from+(target-from)*eased));if(progress<1)el._counterFrame=requestAnimationFrame(tick);else{el.textContent=format(target);el.dataset.animatedValue=String(target);}};
  el._counterFrame=requestAnimationFrame(tick);
}
let redirecting = false;
const permissionByView = { overview:"DASHBOARD", orders:"ORDERS", history:"HISTORY", products:"PRODUCTS", inventory:"INVENTORY", supplies:"SUPPLIES", reports:"REPORTS", customers:"CUSTOMERS", settings:"SETTINGS", account:"ACCOUNT" };
const permissionLabels = { DASHBOARD:"Dashboard", ORDERS:"Orders", HISTORY:"Order history", PRODUCTS:"Products", INVENTORY:"Inventory", SUPPLIES:"Supplies", REPORTS:"Sales reports", CUSTOMERS:"Customers", SETTINGS:"Settings", ACCOUNT:"Account security" };
function hasPermission(permission) {
  if (permission === "ACCOUNT") return state.workspace?.role === "STAFF";
  return state.workspace?.role === "OWNER" || !!state.workspace?.permissions?.includes(permission);
}
function closeMobileMenu() {
  document.body.classList.remove("mobile-nav-open");
  const button=$("#mobile-menu-button"),backdrop=$("#mobile-nav-backdrop");
  if(button)button.setAttribute("aria-expanded","false");
  if(backdrop)backdrop.hidden=true;
}
function openMobileMenu(open) {
  document.body.classList.toggle("mobile-nav-open",open);
  const button=$("#mobile-menu-button"),backdrop=$("#mobile-nav-backdrop");
  if(button)button.setAttribute("aria-expanded",String(open));
  if(backdrop)backdrop.hidden=!open;
}
async function api(path, options = {}) {
  const method = (options.method || "GET").toUpperCase();
  const headers = new Headers(options.headers || {});
  if (!["GET","HEAD","OPTIONS"].includes(method)) {
    const csrf = await fetch("/api/csrf", { credentials:"same-origin" }).then(r => r.ok ? r.json() : null);
    if (csrf?.token) headers.set("X-XSRF-TOKEN", csrf.token);
  }
  const response = await fetch("/api" + path, { ...options, method, headers, credentials:"same-origin" });
  if (response.status === 401) { if (!redirecting) { redirecting=true; location.replace(state.workspace?.role === "STAFF" ? "/staff-login" : "/login"); } throw new Error("Your workspace session expired. Please sign in again."); }
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.message || "Request failed (" + response.status + ")");
  }
  return response.status === 204 ? null : response.json();
}
async function prepareImageForUpload(file){
  if(!["image/jpeg","image/png"].includes(file.type))throw new Error("Choose a JPEG or PNG image.");
  if(file.size>25_000_000)throw new Error("This image is too large to process. Choose one under 25 MB.");
  if(typeof createImageBitmap!=="function"){
    if(file.size>4_000_000)throw new Error("This image is over 4 MB. Please resize it before uploading.");
    return file;
  }
  let bitmap;
  try{bitmap=await createImageBitmap(file);}catch{throw new Error("The selected file is not a valid image.");}
  try{
    const maxDimension=file.type==="image/png"&&file.size>750_000?1000:1200,needsResize=bitmap.width>maxDimension||bitmap.height>maxDimension,needsCompression=file.type==="image/jpeg"&&file.size>750_000;
    if(!needsResize&&!needsCompression)return file;
    let scale=Math.min(1,maxDimension/bitmap.width,maxDimension/bitmap.height),canvas=document.createElement("canvas");
    for(let attempt=0;attempt<5;attempt++){
      canvas.width=Math.max(1,Math.round(bitmap.width*scale));canvas.height=Math.max(1,Math.round(bitmap.height*scale));
      const context=canvas.getContext("2d");if(!context)throw new Error("Could not prepare this image. Please try another file.");
      context.drawImage(bitmap,0,0,canvas.width,canvas.height);
      const blob=await new Promise(resolve=>canvas.toBlob(resolve,file.type,file.type==="image/jpeg"?0.86:undefined));
      if(!blob)throw new Error("Could not prepare this image. Please try another file.");
      if(blob.size<=4_000_000)return blob;
      scale*=0.82;
    }
    throw new Error("The image is still over 4 MB after resizing. Choose a smaller image.");
  }finally{bitmap.close?.();}
}
function toast(message) { const el=$("#toast"); el.textContent=message; el.classList.add("show"); clearTimeout(toast.timer); toast.timer=setTimeout(()=>el.classList.remove("show"),3500); }
function methodName(method) { return ({GCASH:"GCash",MAYA:"Maya",CARD:"Debit / credit card",CASH:"Cash"})[String(method||"").toUpperCase()] || method || "—"; }
function statusName(value) { const status=String(value||"Pending").toUpperCase();return ({PENDING_PAYMENT:"Pending Payment",PENDING_CONFIRMATION:"Pending Confirmation",PENDING:"Pending",READY_TO_SERVE:"Ready to Serve"})[status]||status.replaceAll("_"," "); }
function badge(value) { const slug=String(value||"pending").toLowerCase().replaceAll("_","-"); return '<span class="status-badge status-'+escapeHtml(slug)+'">'+escapeHtml(statusName(value))+'</span>'; }
let viewTransitionAnimation=null;
function setView(view) {
  const target=$("#"+view+"-view");if(!target)return;
  if(!hasPermission(permissionByView[view])){toast("You don't have access to this page. Please ask the Owner to grant you permission.");closeMobileMenu();return;}
  const changed=target.classList.contains("hidden");
  document.querySelectorAll(".view").forEach(section=>section.classList.toggle("hidden",section!==target));
  document.querySelectorAll(".nav-link[data-view]").forEach(button=>button.classList.toggle("active",button.dataset.view===view));
  $("#crumb-view").textContent=({overview:"Dashboard",orders:"Orders",history:"Order history",products:"Products",inventory:"Inventory",supplies:"Supplies",reports:"Sales reports",customers:"Customers",settings:"Settings",account:"Account Security"})[view]||"Dashboard";
  if(viewTransitionAnimation){viewTransitionAnimation.cancel();viewTransitionAnimation=null;}
  if(changed&&!window.matchMedia("(prefers-reduced-motion: reduce)").matches){
    viewTransitionAnimation=target.animate([{opacity:.45,transform:"translateY(9px)"},{opacity:1,transform:"translateY(0)"}],{duration:250,easing:"cubic-bezier(.2,.7,.3,1)"});
    viewTransitionAnimation.onfinish=()=>{viewTransitionAnimation=null;};
  }
  history.replaceState({}, "", "#"+view);
  closeMobileMenu();
}
function renderProfile() {
  if(!state.profile)return;
  const identity=state.workspace?.role==="OWNER"?state.profile.name:state.workspace?.fullName||state.workspace?.username||state.profile.name;
  $("#owner-name").textContent=identity; $("#welcome-owner").textContent=identity.split(/[\s._-]+/)[0];
  const savedPhoto=state.profile.photoUrl||"",hasOwnerPortrait=!!savedPhoto&&!savedPhoto.includes("/icon.svg")&&!savedPhoto.includes("/logo-coffee-icon.png")&&!savedPhoto.includes("/kapeng-barako-logo.png");$("#owner-avatar").src=hasOwnerPortrait?savedPhoto:"/kapeng-barako-logo.png";$("#owner-avatar").classList.toggle("brand-avatar",!hasOwnerPortrait);$("#owner-avatar").parentElement.classList.toggle("brand-avatar",!hasOwnerPortrait);$("#owner-avatar").alt=hasOwnerPortrait?state.profile.name+" profile":"Kapeng Barako logo";
  $("#profile-name").value=state.profile.name; $("#profile-tagline").value=state.profile.tagline;
  $("#footer-location").textContent=state.settings?.location||state.profile.location||"Antipolo City, Rizal, Philippines";
  if(state.settings){
    $("#business-location-setting").value=state.settings.location;
    $("#business-telephone-setting").value=state.settings.telephone;$("#business-mobile-setting").value=state.settings.mobile;
    $("#business-days-setting").value=state.settings.businessDays;$("#business-hours-setting").value=state.settings.businessHours;
    $("#notify-low-stock").checked=state.settings.lowStockNotifications;$("#notify-out-of-stock").checked=state.settings.outOfStockNotifications;
    $("#notify-new-orders").checked=state.settings.newOrderNotifications;$("#notify-payments").checked=state.settings.paymentNotifications;
  }
}
function applyWorkspaceAccess() {
  if(!state.workspace)return;
  const owner=state.workspace.role==="OWNER";
  const identity=owner?state.workspace.username:(state.workspace.fullName||state.workspace.username);
  $("#owner-name").textContent=identity;
  $("#workspace-role-label").textContent=owner?"Owner":"Staff";
  $("#welcome-owner").textContent=identity.split(/[\s._-]+/)[0];
  $("#account-current-username").value=owner?"":state.workspace.username;
  document.querySelectorAll("[data-permission]").forEach(element=>{
    const allowed=hasPermission(element.dataset.permission);
    element.classList.toggle("permission-hidden",!allowed);
    if(element.matches(".nav-link"))element.hidden=!allowed;
  });
  $("#staff-account-card").hidden=!owner;
  const requested=location.hash.replace(/^#/,"");
  const firstAllowed=document.querySelector(".nav-link[data-view]:not([hidden])")?.dataset.view||"overview";
  const initial=hasPermission(permissionByView[requested])?requested:firstAllowed;
  setView(initial);
  if(requested&&permissionByView[requested]&&!hasPermission(permissionByView[requested]))toast("You don't have access to this page. Please ask the Owner to grant you permission.");
  if(owner)loadStaffAccounts();
}
function inventoryItems(){
  return [...state.products.filter(p=>p.stockQuantity!=null).map(p=>({key:"product:"+p.id,name:p.name,quantity:Number(p.stockQuantity),reorder:Number(p.reorderLevel??5),kind:"product"})),...state.supplies.map(s=>({key:"supply:"+s.id,name:s.name,quantity:Number(s.quantity),reorder:Number(s.reorderAt??0),kind:"supply"}))];
}
function inventoryStatus(item){return item.quantity===0?"No Stock":item.quantity<=item.reorder?"Low Stock":"In Stock";}
function sortedInventoryAlerts(){return inventoryItems().filter(item=>item.quantity<=item.reorder).sort((a,b)=>(a.quantity===0?0:1)-(b.quantity===0?0:1)||a.quantity-b.quantity||a.name.localeCompare(b.name));}
function renderOverview() {
  const paidCompleted=state.orders.filter(o=>o.paymentStatus==="PAID"&&o.status==="COMPLETED");
  const pending=state.orders.filter(o=>!["COMPLETED","CANCELLED"].includes(o.status));
  const active=state.orders.filter(o=>!["COMPLETED","CANCELLED"].includes(o.status));
  const completed=state.orders.filter(o=>o.status==="COMPLETED");
  const dashboard=state.dashboard||{};
  const low=sortedInventoryAlerts();
  const lowProducts=state.products.filter(product=>product.stockQuantity!=null&&Number(product.stockQuantity)>0&&Number(product.stockQuantity)<=Number(product.reorderLevel??5));
  const noStockProducts=state.products.filter(product=>product.stockQuantity!=null&&Number(product.stockQuantity)===0);
  const canSeeOrders=hasPermission("ORDERS");
  const sales=canSeeOrders?paidCompleted.filter(o=>new Date(o.createdAt).toLocaleDateString("en-CA",{timeZone:"Asia/Manila"})===todayPht()).reduce((s,o)=>s+Number(o.total),0):Number(dashboard.salesToday||0);
  const activeCount=canSeeOrders?active.length:Number(dashboard.activeOrders||0);
  const pendingCount=canSeeOrders?pending.length:Number(dashboard.pendingOrders||0);
  const completedCount=canSeeOrders?completed.length:Number(dashboard.completedOrders||0);
  const lowProductCount=state.products.length?lowProducts.length:Number(dashboard.lowStockProducts||0);
  const noStockCount=state.products.length?noStockProducts.length:Number(dashboard.noStockProducts||0);
  animateStat($("#sales-total"),Math.round(sales*100),value=>money(value/100)); animateStat($("#pending-orders"),activeCount);
  $("#incoming-count").textContent=String(activeCount);
  animateStat($("#low-stock-items"),lowProductCount);animateStat($("#no-stock-items"),noStockCount);animateStat($("#completed-orders"),completedCount);
  $("#pending-order-count").textContent=activeCount;
  $("#orders-active-count").textContent=activeCount;
  $("#order-notice-title").textContent=pendingCount?"You have received a new customer order!":"No new customer orders right now.";
  $("#stock-list").innerHTML=low.length?low.slice(0,8).map(item=>'<div class="stock-entry"><span><b>'+escapeHtml(item.name)+'</b><small>'+escapeHtml(item.kind==='supply'?'Supply':'Product')+'</small></span><b class="stock-alert-badge '+(item.quantity===0?'danger':'warning')+'">'+item.quantity+' left · '+inventoryStatus(item)+'</b></div>').join(""):'<div class="empty-inline">No low-stock or out-of-stock alerts.</div>';
  $("#payment-list").innerHTML=state.payments.length?state.payments.slice(0,6).map(p=>'<div class="payment-row"><span><b>'+escapeHtml(p.orderNumber)+'</b><small>'+methodName(p.method)+' · '+(p.simulated?"Simulated result · no charge or transfer":p.method==="CASH"?"Owner confirmation":escapeHtml(p.providerPaymentId||p.providerSessionId||"Reference pending"))+'</small></span>'+badge(p.status)+'<strong>'+money(p.amount)+'</strong></div>').join(""):'<div class="empty-inline">Payment records will appear here.</div>';
  const activities=state.dashboard?.recentActivities||[];
  $("#activity-list").innerHTML=activities.length?activities.slice(0,6).map(a=>'<div class="activity-entry"><b>'+escapeHtml(a.message)+'</b><small>'+dateTime(a.occurredAt)+'</small></div>').join(""):'<div class="empty-inline">No recent activity.</div>';
  if(hasPermission("ORDERS"))renderOrderQueue();
}
function renderOrderQueue(){
  const queue=state.orders.filter(o=>!["COMPLETED","CANCELLED"].includes(o.status));
  $("#queue-list").innerHTML=queue.length?queue.map(o=>{
    const verify=o.status==="PENDING_CONFIRMATION"&&o.paymentMethod!=="CASH"&&o.paymentStatus==="PENDING"
      ?'<button class="table-action queue-cash" data-verify-payment="'+escapeHtml(o.orderNumber)+'">Verify payment received</button>':'';
    const confirm=o.status==="PENDING_CONFIRMATION"
      ?'<button class="table-action queue-confirm" data-confirm-order="'+escapeHtml(o.orderNumber)+'">Confirm Order</button>':'';
    const preparing=o.status==="CONFIRMED"?'<button class="table-action" data-start-preparing="'+escapeHtml(o.orderNumber)+'">Start Preparing</button>':'';
    const ready=o.status==="PREPARING"?'<button class="table-action" data-ready-order="'+escapeHtml(o.orderNumber)+'">Ready to Serve</button>':'';
    const readyInfo=["READY","READY_TO_SERVE"].includes(o.status)?'<span class="queue-ready-label">'+(o.customerReportedNotReceived?'Customer reports not received · needs follow-up':'Waiting for customer to confirm pickup')+'</span>':'';
    const cash=o.paymentMethod==="CASH"&&o.paymentStatus==="PENDING_PAYMENT"&&o.status!=="CANCELLED"
      ?'<button class="table-action queue-cash" data-confirm-cash="'+escapeHtml(o.orderNumber)+'">Confirm Cash Received</button>':'';
    const cancel=o.status==="PENDING_CONFIRMATION"?'<button class="table-action danger queue-cancel" data-cancel-order="'+escapeHtml(o.orderNumber)+'">Cancel Order</button>':'';
    return '<div class="queue-entry"><span class="queue-mark">☕</span><span><b>'+escapeHtml(o.customerName||"Customer")+'</b><small>'+escapeHtml(o.orderNumber)+' · '+dateTime(o.createdAt)+'</small><small>Order: '+badge(o.status)+'</small></span>'+badge(o.paymentStatus)+'<strong>'+money(o.total)+'</strong><div class="queue-actions"><button class="table-action" data-order-detail="'+escapeHtml(o.orderNumber)+'">Open Details</button>'+verify+confirm+preparing+ready+cash+cancel+readyInfo+'</div></div>';
  }).join(""):'<div class="empty-inline">New customer orders will appear here.</div>';
}
function itemSummary(order) { return order.items.map(i=>i.quantity+" × "+i.name+" ("+i.size+")").join(", "); }
function printOrder(order) {
  const page=window.open("","_blank","noopener,noreferrer");if(!page){toast("Allow pop-ups to print order details.");return;}
  const rows=order.items.map(i=>'<tr><td>'+escapeHtml(i.name)+'</td><td>'+escapeHtml(i.size)+'</td><td>'+i.quantity+'</td><td>'+money(i.unitPrice)+'</td><td>'+money(i.lineTotal)+'</td></tr>').join("");
  page.document.write('<!doctype html><html><head><meta charset="utf-8"><title>Order '+escapeHtml(order.orderNumber)+'</title><style>body{font:14px Arial,sans-serif;color:#222;max-width:760px;margin:36px auto;padding:0 20px}h1{font:600 25px Georgia;color:#463022}p{line-height:1.6}table{width:100%;border-collapse:collapse;margin-top:20px}th,td{text-align:left;border-bottom:1px solid #ddd;padding:9px 6px}th{background:#f5f2ed}.total{text-align:right;font-size:18px;margin-top:18px}.muted{color:#666}@media print{body{margin:0 auto}}</style></head><body><h1>Kapeng Barako · Order details</h1><p><b>'+escapeHtml(order.orderNumber)+'</b><br>'+dateTime(order.createdAt)+'<br>'+escapeHtml(order.customerName||"Customer")+' · '+escapeHtml(order.contactNumber||"—")+'</p><p>Payment: '+escapeHtml(methodName(order.paymentMethod))+' · '+escapeHtml(order.paymentStatus)+'<br>Order status: '+escapeHtml(order.status)+'</p><table><thead><tr><th>Product</th><th>Size</th><th>Qty</th><th>Unit price</th><th>Line total</th></tr></thead><tbody>'+rows+'</tbody></table><p class="total">Subtotal / Total: <b>'+money(order.total)+'</b></p><p>Customer instructions: '+escapeHtml(order.instructions||"None")+'</p>'+(order.voidReason?'<p>Cancellation reason: '+escapeHtml(order.voidReason)+'</p>':'')+'<p class="muted">Antipolo City, Rizal, Philippines · Para sa puso mong ginago.</p><script>window.onload=()=>window.print()<\/script></body></html>');
  page.document.close();
}
function orderRow(o) {
  const action='<button class="table-action" data-order-detail="'+escapeHtml(o.orderNumber)+'">Open Details</button>';
  return '<div class="order-entry order-columns"><span><b>'+escapeHtml(o.orderNumber)+'</b><small>'+dateTime(o.createdAt)+'</small></span><span>'+escapeHtml(o.customerName||"Customer")+'<small>'+escapeHtml(o.contactNumber||"")+'</small></span><span>'+escapeHtml(itemSummary(o))+'</span><span>'+methodName(o.paymentMethod)+'<small>'+escapeHtml(statusName(o.paymentStatus))+'</small></span><span>'+badge(o.status)+'</span><b>'+money(o.total)+'</b>'+action+'</div>';
}
function renderOrders() {
  const matching=state.orders.filter(o=>{
    if(state.orderFilter==="ALL")return true;
    if(state.orderFilter==="PENDING")return ["PENDING_CONFIRMATION","PENDING","PENDING_PAYMENT"].includes(o.status);
    if(state.orderFilter==="CONFIRMED")return ["CONFIRMED","PREPARING","READY","READY_TO_SERVE"].includes(o.status);
    return o.status===state.orderFilter;
  });
  const completed=state.orders.filter(o=>o.status==="COMPLETED");
  $("#orders-list").innerHTML=matching.length?matching.map(orderRow).join(""):'<div class="order-empty">No orders match this filter.</div>';
  $("#history-list").innerHTML=completed.length?completed.map(orderRow).join(""):'<div class="order-empty">Completed orders will appear here.</div>';
}
function renderProducts() {
  $("#products-list").innerHTML=state.products.length?state.products.map(p=>'<div class="product-entry"><span><b>'+escapeHtml(p.name)+'</b><small>'+escapeHtml(p.description||"")+'</small></span><span>'+escapeHtml(p.category)+'</span><b>'+money(p.price)+'</b><span>'+escapeHtml((p.sizes||["Regular"]).join(", "))+'</span><span>'+(p.stockQuantity==null?"Unlimited":p.stockQuantity)+'</span><span>'+badge(p.available?"Available":"Unavailable")+' <button class="table-action" data-edit-product="'+p.id+'">Edit</button><button class="table-action danger" data-delete-product="'+p.id+'">Delete</button></span></div>').join(""):'<div class="order-empty">Add your first product to publish the menu.</div>';
  const inventory=state.products.filter(p=>p.stockQuantity!=null);
  $("#inventory-list").innerHTML=inventory.length?inventory.map(p=>'<div class="product-entry inventory-entry"><span><b>'+escapeHtml(p.name)+'</b></span><span>'+escapeHtml(p.category)+'</span><b>'+p.stockQuantity+'</b><span>'+p.reorderLevel+' units</span><span>'+badge(inventoryStatus({quantity:p.stockQuantity,reorder:p.reorderLevel}))+'</span><button class="table-action" data-edit-product="'+p.id+'">Update</button></div>').join(""):'<div class="order-empty">Set stock quantities in Products to track inventory.</div>';
}
function renderSupplies() {
  $("#supplies-list").innerHTML=state.supplies.length?state.supplies.map(s=>'<div class="product-entry supply-entry"><span><b>'+escapeHtml(s.name)+'</b></span><span>'+escapeHtml(s.unit)+'</span><b>'+s.quantity+'</b><span>'+s.reorderAt+'</span><span>'+badge(inventoryStatus({quantity:s.quantity,reorder:s.reorderAt}))+' <button class="table-action" data-edit-supply="'+s.id+'">Edit</button><button class="table-action danger" data-delete-supply="'+s.id+'">Delete</button></span></div>').join(""):'<div class="order-empty">Add ingredients and supplies to begin tracking them.</div>';
}
function renderCustomers() {
  const query=state.customerQuery.trim().toLowerCase();
  const customers=state.customers.filter(c=>!query||(c.orderNumbers||[]).some(number=>String(number).toLowerCase().includes(query)));
  customers.sort((a,b)=>state.customerSort==="spending"?Number(b.totalSpent||0)-Number(a.totalSpent||0):state.customerSort==="oldest"?new Date(a.firstOrderAt)-new Date(b.firstOrderAt):new Date(b.lastOrderAt)-new Date(a.lastOrderAt));
  const pageCount=Math.max(1,Math.ceil(customers.length/state.customerPageSize));state.customerPage=Math.min(state.customerPage,pageCount);
  const start=(state.customerPage-1)*state.customerPageSize, rows=customers.slice(start,start+state.customerPageSize);
  $("#customer-total-count").textContent=state.customers.length;
  $("#customer-total-orders").textContent=state.customers.reduce((total,c)=>total+Number(c.orderCount||0),0);
  $("#customer-total-spent").textContent=money(state.customers.reduce((total,c)=>total+Number(c.totalSpent||0),0));
  $("#customers-list").innerHTML=rows.length?rows.map(c=>'<div class="product-entry customer-entry"><span><b>'+escapeHtml(c.name||"Customer")+'</b></span><span>'+escapeHtml(c.contactNumber||"—")+'</span><span title="'+escapeHtml((c.orderNumbers||[]).join(", "))+'">'+escapeHtml(c.latestOrderNumber||"—")+'</span><b>'+c.orderCount+'</b><b>'+money(c.totalSpent)+'</b><span>'+dateTime(c.lastOrderAt)+'</span><span><button class="table-action" data-customer-detail="'+escapeHtml(c.customerId)+'" type="button">View Details</button></span></div>').join(""):'<div class="order-empty">'+(state.customers.length?"No customers match that order number.":"Customers will appear after their first order.")+'</div>';
  $("#customer-page-label").textContent="Page "+state.customerPage+" of "+pageCount;
  $("#customer-page-prev").disabled=state.customerPage<=1;$("#customer-page-next").disabled=state.customerPage>=pageCount;
}
async function openCustomer(customerId) {
  try {
    const result=await api("/customers/"+encodeURIComponent(customerId));
    const customer=result.customer;
    $("#customer-dialog-title").textContent=customer.name||"Customer";
    const items=result.orders||[];
    $("#customer-detail-body").innerHTML='<div class="customer-detail-stats"><div><small>Contact number</small><b>'+escapeHtml(customer.contactNumber||"—")+'</b></div><div><small>Total orders</small><b>'+customer.orderCount+'</b></div><div><small>Total spent</small><b>'+money(customer.totalSpent)+'</b></div><div><small>First order</small><b>'+dateTime(customer.firstOrderAt)+'</b></div><div><small>Most recent order</small><b>'+dateTime(customer.lastOrderAt)+'</b></div></div><h3>Order history</h3><div class="customer-history">'+(items.length?items.map(o=>'<article class="customer-history-order"><header><b>'+escapeHtml(o.orderNumber)+'</b><span>'+dateTime(o.createdAt)+'</span></header><p>'+o.items.map(i=>escapeHtml(i.name)+' · '+escapeHtml(i.size)+' · '+i.quantity+' × '+money(i.unitPrice)+' = '+money(i.lineTotal)).join("<br>")+'</p><footer><span>'+methodName(o.paymentMethod)+' · '+escapeHtml(statusName(o.paymentStatus))+' · '+escapeHtml(statusName(o.status))+'</span><b>'+money(o.total)+'</b></footer></article>').join(""):'<div class="order-empty">No order history found.</div>')+'</div>';
    $("#customer-dialog").showModal();
  } catch(error) { toast(error.message||"Could not load customer history."); }
}
async function loadEverything({announce=false}={}) {
  try {
    const canProducts=hasPermission("PRODUCTS")||hasPermission("INVENTORY");
    const canOrders=hasPermission("ORDERS")||hasPermission("HISTORY");
    const canPayments=hasPermission("ORDERS");
    const [products,orders,profile,dashboard,payments,supplies,customers,settings]=await Promise.all([
      canProducts?api("/products?includeUnavailable=true"):Promise.resolve([]),
      hasPermission("ORDERS")?api("/orders"):hasPermission("HISTORY")?api("/order-history"):Promise.resolve([]),
      hasPermission("SETTINGS")?api("/profile"):Promise.resolve(null),
      hasPermission("DASHBOARD")?api("/dashboard"):Promise.resolve(null),
      canPayments?api("/payments"):Promise.resolve([]),
      hasPermission("SUPPLIES")||hasPermission("INVENTORY")?api("/supplies"):Promise.resolve([]),
      hasPermission("CUSTOMERS")?api("/customers"):Promise.resolve([]),
      hasPermission("SETTINGS")?api("/settings"):Promise.resolve(null)
    ]);
    const previousOrders=state.knownOrders, previousPayments=state.knownPayments, previousAlerts=state.knownInventoryAlerts;
    const nextAlerts=new Map([...products.filter(p=>p.stockQuantity!=null).map(p=>({key:"product:"+p.id,name:p.name,quantity:Number(p.stockQuantity),reorder:Number(p.reorderLevel??5)})),...supplies.map(s=>({key:"supply:"+s.id,name:s.name,quantity:Number(s.quantity),reorder:Number(s.reorderAt??0)}))].map(item=>[item.key,item.quantity===0?"NO_STOCK":item.quantity<=item.reorder?"LOW_STOCK":"IN_STOCK"]));
    const nextPayments=new Map(payments.map(p=>[p.orderNumber,p.status]));
    if(announce&&state.initialOrdersLoaded){
      if(settings?.newOrderNotifications)orders.filter(o=>!previousOrders.has(o.orderNumber)&&["PENDING_CONFIRMATION","PENDING","PENDING_PAYMENT"].includes(o.status)).forEach(o=>toast("New order "+o.orderNumber+" · "+money(o.total)));
      if(settings?.paymentNotifications)payments.filter(p=>previousPayments.has(p.orderNumber)&&previousPayments.get(p.orderNumber)!==p.status).forEach(p=>toast("Payment update · "+p.orderNumber+" · "+statusName(p.status)));
      for(const [key,status] of nextAlerts){const old=previousAlerts.get(key);if(old!==status&&((status==="NO_STOCK"&&settings?.outOfStockNotifications)||(status==="LOW_STOCK"&&settings?.lowStockNotifications))){const item=[...products.map(p=>({key:"product:"+p.id,name:p.name,quantity:p.stockQuantity})),...supplies.map(s=>({key:"supply:"+s.id,name:s.name,quantity:s.quantity}))].find(value=>value.key===key);if(item)toast(item.name+" · "+item.quantity+" left · "+statusName(status));}}
    }
    state.products=products;state.orders=orders;state.profile=profile;state.dashboard=dashboard;state.payments=payments;state.supplies=supplies;state.customers=customers;state.settings=settings;
    state.knownOrders=new Set(orders.map(o=>o.orderNumber));state.knownPayments=nextPayments;state.knownInventoryAlerts=nextAlerts;state.initialOrdersLoaded=true;
    if(profile)state.workspace.displayName=profile.name;
    renderProfile();renderOverview();renderOrders();renderProducts();renderSupplies();renderCustomers();renderAnalytics();
  } catch(error) { toast(error.message); }
}
function openOrder(orderNumber) {
  const o=state.orders.find(row=>row.orderNumber===orderNumber);if(!o)return;
  $("#order-dialog-title").textContent="Order "+o.orderNumber;
  const paid=o.paymentStatus==="PAID";
  $("#order-detail-body").innerHTML='<dl class="detail-list"><dt>Customer</dt><dd>'+escapeHtml(o.customerName||"Customer")+'</dd><dt>Contact number</dt><dd>'+escapeHtml(o.contactNumber||"—")+'</dd><dt>Order date</dt><dd>'+dateTime(o.createdAt)+'</dd><dt>Payment method / status</dt><dd>'+methodName(o.paymentMethod)+' · '+badge(o.paymentStatus)+(o.simulated?'<br><small>Simulated result; no money was charged or transferred.</small>':'')+'</dd><dt>Order status</dt><dd>'+badge(o.status)+'</dd>'+(o.customerReportedNotReceived?'<dt>Pickup follow-up</dt><dd>Customer reported that this order was not received. Please contact them or resolve at the counter.</dd>':'')+(o.customerReceivedAt?'<dt>Customer response</dt><dd>'+dateTime(o.customerReceivedAt)+'</dd>':'')+'<dt>Items</dt><dd>'+o.items.map(i=>escapeHtml(i.name)+" · "+escapeHtml(i.size)+" · "+i.quantity+" × "+money(i.unitPrice)+" = "+money(i.lineTotal)).join("<br>")+'</dd><dt>Subtotal</dt><dd>'+money(o.total)+'</dd><dt>Total</dt><dd>'+money(o.total)+'</dd><dt>Customer instructions</dt><dd>'+escapeHtml(o.instructions||"None")+'</dd>'+(o.voidReason?'<dt>Cancellation reason</dt><dd>'+escapeHtml(o.voidReason)+'</dd>':'')+'</dl><div class="detail-actions">'+(paid?'<a class="table-action" href="/api/orders/'+encodeURIComponent(o.orderNumber)+'/receipt" target="_blank" rel="noopener">Download PDF receipt</a>':'')+'<button class="table-action" data-print-order="'+escapeHtml(o.orderNumber)+'">Print order details</button></div>';
  if(!hasPermission("ORDERS")){const receiptLink=$("#order-detail-body").querySelector('a[href*="/api/orders/"]');if(receiptLink)receiptLink.href="/api/order-history/"+encodeURIComponent(o.orderNumber)+"/receipt";}
  $("#order-status-actions").replaceChildren();
  $("#order-delete-slot").innerHTML=hasPermission("ORDERS")?'<button class="table-action danger" type="button" data-delete-order="'+escapeHtml(o.orderNumber)+'">Delete Order</button><small>Deleting the order also removes its payment record and generated receipt.</small>':'';
  $("#order-dialog").showModal();
}
function editProduct(product=null) {
  $("#product-form").reset();$("#product-id").value=product?.id||"";$("#product-dialog-title").textContent=product?"Edit product":"Add product";
  $("#product-save-button").textContent=product?"Save Changes":"Save product";
  $("#product-name").value=product?.name||"";$("#product-category").value=product?.category||"Coffee";$("#product-description").value=product?.description||"";
  $("#product-price").value=product?.price||"";$("#product-stock").value=product?.stockQuantity??"";$("#product-reorder").value=product?.reorderLevel??5;$("#product-sizes").value=(product?.sizes||(String($("#product-category").value).toLowerCase()==="coffee"||String($("#product-category").value).toLowerCase()==="tea"?["Small","Medium","Large"]:["Regular"])).join(", ");
  renderSizePriceFields($("#product-sizes").value.split(",").map(x=>x.trim()).filter(Boolean),product?.sizePrices||{});
  syncProductPricingUi();
  $("#product-available").checked=product?.available??true;$("#product-dialog").showModal();
}
function renderSizePriceFields(sizes,prices={}) {
  const required=["coffee","tea"].includes($("#product-category").value.trim().toLowerCase());
  $("#size-price-fields").innerHTML=sizes.map(size=>'<label class="size-price-row">'+escapeHtml(size)+' price (PHP)<input class="form-input" data-size-price="'+escapeHtml(size)+'" type="number" min="0.01" step="0.01" '+(required?'required':'')+' value="'+(prices[size]??"")+'"></label>').join("");
}
function syncProductPricingUi(){
  const sized=["coffee","tea"].includes($("#product-category").value.trim().toLowerCase());
  $("#product-price-field").hidden=sized;$("#product-price").required=!sized;
}
function editSupply(supply=null) {
  $("#supply-form").reset();$("#supply-id").value=supply?.id||"";$("#supply-dialog-title").textContent=supply?"Edit supply":"Add supply";
  $("#supply-save-button").textContent=supply?"Save Changes":"Save supply";
  $("#supply-name").value=supply?.name||"";$("#supply-unit").value=supply?.unit||"";$("#supply-quantity").value=supply?.quantity??0;$("#supply-reorder").value=supply?.reorderAt??0;$("#supply-dialog").showModal();
}
async function updateOrderStatus(orderNumber,status,reason) {
  await api("/orders/"+encodeURIComponent(orderNumber)+"/status",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({status,reason:reason||null})});
  $("#order-dialog").close();await loadEverything();toast("Order "+status.toLowerCase()+".");
}
async function runReport() {
  const from=$("#report-from").value,to=$("#report-to").value;
  const report=await api("/sales-report?from="+encodeURIComponent(from)+"&to="+encodeURIComponent(to));
  state.bestSeller={productId:report.bestSellerProductId,name:report.bestSellerName,quantity:Number(report.bestSellerQuantity||0)};
  animateStat($("#report-total"),Math.round(Number(report.totalSales||0)*100),value=>money(value/100));animateStat($("#report-count"),report.completedOrders);
  const methods=Object.entries(report.paymentBreakdown||{});
  $("#report-methods").innerHTML=methods.length?methods.map(([method,amount])=>'<div class="method-row"><span>'+methodName(method)+'</span><b>'+money(amount)+'</b></div>').join(""):'<div class="analytics-empty compact">No verified payments in this date range.</div>';
  renderAnalytics(from,to);
}
function salesBucketDate(value){
  const parts=new Intl.DateTimeFormat("en-CA",{timeZone:"Asia/Manila",year:"numeric",month:"2-digit",day:"2-digit"}).formatToParts(new Date(value));
  const get=type=>Number(parts.find(part=>part.type===type)?.value||0);return new Date(Date.UTC(get("year"),get("month")-1,get("day")));
}
function renderSalesChart(){
  const mode=document.querySelector("[data-analytics-period].active")?.dataset.analyticsPeriod||"day";
  const count=mode==="day"?14:mode==="week"?8:12,now=salesBucketDate(Date.now()),keys=[],labels=[];
  if(mode==="day"){
    const start=new Date(now);start.setUTCDate(start.getUTCDate()-(count-1));
    for(let i=0;i<count;i++){const date=new Date(start);date.setUTCDate(start.getUTCDate()+i);keys.push(date.toISOString().slice(0,10));labels.push(new Intl.DateTimeFormat("en-PH",{month:"short",day:"numeric",timeZone:"UTC"}).format(date));}
  }else if(mode==="week"){
    const mondayOffset=(now.getUTCDay()+6)%7;now.setUTCDate(now.getUTCDate()-mondayOffset-7*(count-1));
    for(let i=0;i<count;i++){const date=new Date(now);date.setUTCDate(now.getUTCDate()+i*7);keys.push(date.toISOString().slice(0,10));labels.push(new Intl.DateTimeFormat("en-PH",{month:"short",day:"numeric",timeZone:"UTC"}).format(date));}
  }else{
    const startMonth=Date.UTC(now.getUTCFullYear(),now.getUTCMonth()-(count-1),1);for(let i=0;i<count;i++){const date=new Date(startMonth);date.setUTCMonth(date.getUTCMonth()+i);keys.push(date.toISOString().slice(0,7));labels.push(new Intl.DateTimeFormat("en-PH",{month:"short",timeZone:"UTC"}).format(date));}
  }
  const values=keys.map(()=>0),positions=new Map(keys.map((key,index)=>[key,index]));
  state.orders.filter(order=>order.paymentStatus==="PAID"&&order.status==="COMPLETED").forEach(order=>{
    const date=salesBucketDate(order.createdAt);let key;
    if(mode==="month")key=date.toISOString().slice(0,7);
    else if(mode==="week"){date.setUTCDate(date.getUTCDate()-((date.getUTCDay()+6)%7));key=date.toISOString().slice(0,10);}
    else key=date.toISOString().slice(0,10);
    const index=positions.get(key);if(index!=null)values[index]+=Number(order.total)||0;
  });
  const total=values.reduce((sum,value)=>sum+value,0),chart=$("#sales-chart"),signature=mode+":"+values.join(",");$("#analytics-period-label").textContent=(mode==="day"?"Daily sales · last 14 days":mode==="week"?"Weekly sales · last 8 weeks":"Monthly sales · last 12 months");
  if(chart.dataset.signature===signature)return;chart.dataset.signature=signature;
  if(!total){chart.innerHTML='<div class="analytics-empty">No paid and completed sales are recorded for this period yet.</div>';return;}
  const width=840,height=270,pad={top:16,right:16,bottom:42,left:70},plotW=width-pad.left-pad.right,plotH=height-pad.top-pad.bottom,max=Math.max(1,...values)*1.12;
  const points=values.map((value,index)=>({x:pad.left+(plotW*index/(values.length-1)),y:pad.top+plotH-(value/max)*plotH}));
  const path=points.map((point,index)=>(index?"L":"M")+point.x.toFixed(1)+" "+point.y.toFixed(1)).join(" "),area=path+" L "+points.at(-1).x+" "+(pad.top+plotH)+" L "+points[0].x+" "+(pad.top+plotH)+" Z";
  const ticks=[0,.5,1].map(fraction=>{const y=pad.top+plotH*(1-fraction),amount=max*fraction;return '<line class="chart-grid" x1="'+pad.left+'" x2="'+(width-pad.right)+'" y1="'+y+'" y2="'+y+'"/><text class="chart-y-label" x="'+(pad.left-10)+'" y="'+(y+4)+'" text-anchor="end">'+escapeHtml(money(amount).replace("PHP","₱"))+'</text>';}).join("");
  const labelEvery=mode==="day"?2:1,axisLabels=points.map((point,index)=>index%labelEvery===0||index===points.length-1?'<text class="chart-x-label" x="'+point.x+'" y="'+(height-12)+'" text-anchor="middle">'+escapeHtml(labels[index])+'</text>':"").join("");
  const dots=points.map((point,index)=>'<circle class="chart-dot" style="--dot-delay:'+Math.min(index*24,260)+'ms" cx="'+point.x+'" cy="'+point.y+'" r="3.8"><title>'+escapeHtml(labels[index])+': '+escapeHtml(money(values[index]))+'</title></circle>').join("");
  chart.innerHTML='<svg viewBox="0 0 '+width+' '+height+'" preserveAspectRatio="none" role="img" aria-label="Actual paid and completed sales trend">'+ticks+'<path class="chart-area" d="'+area+'"/><path class="chart-line" d="'+path+'" pathLength="1"/>'+dots+axisLabels+'</svg>';
}
function renderAnalytics(from=$("#report-from")?.value||todayPht(),to=$("#report-to")?.value||todayPht()){
  renderSalesChart();
  const inRange=state.orders.filter(order=>{const day=reportDateKey(order.createdAt);return day&&day>=from&&day<=to;});
  const customerKeys=new Set(inRange.map(order=>{const phone=String(order.contactNumber||"").replace(/\D/g,"");const name=String(order.customerName||"").trim().toLowerCase();return phone?"phone:"+phone:name?"name:"+name:"";}).filter(Boolean));
  animateStat($("#analytics-customers"),customerKeys.size);
  const best=state.bestSeller,liveName=best?.productId==null?null:state.products.find(product=>Number(product.id)===Number(best.productId))?.name,name=liveName||best?.name,bestSeller=$("#analytics-bestseller");bestSeller.textContent=name||"No sales yet";bestSeller.title=name?name+" · "+best.quantity+" sold":"No sales yet";bestSeller.setAttribute("aria-label",name?name+", "+best.quantity+" sold":"No sales yet");
  const stock=inventoryItems(),tracked=stock.filter(item=>item.kind==="product"),supplies=stock.filter(item=>item.kind==="supply"),noStock=stock.filter(item=>item.quantity===0).length,lowStock=stock.filter(item=>item.quantity>0&&item.quantity<=item.reorder).length,inStock=stock.length-noStock-lowStock;
  const totalStock=Math.max(stock.length,1),availablePct=Math.round(inStock/totalStock*100),lowPct=Math.round(lowStock/totalStock*100),emptyPct=Math.max(0,100-availablePct-lowPct);
  $("#analytics-inventory").innerHTML=stock.length?'<div class="inventory-health"><div><span class="health-dot available"></span><span>In stock</span><b>'+inStock+'</b></div><div><span class="health-dot warning"></span><span>Low stock</span><b>'+lowStock+'</b></div><div><span class="health-dot danger"></span><span>No stock</span><b>'+noStock+'</b></div><div class="health-meter" role="img" aria-label="Inventory status: '+availablePct+' percent in stock, '+lowPct+' percent low, '+emptyPct+' percent out"><span class="available" style="--fill:'+availablePct+'%"></span><span class="warning" style="--fill:'+lowPct+'%"></span><span class="danger" style="--fill:'+emptyPct+'%"></span></div><small>'+tracked.length+' tracked products · '+supplies.length+' supplies</small></div>':'<div class="analytics-empty compact">No inventory records are available.</div>';
}
let confirmationResolver=null;
let confirmationWork=null;
let productSaveInProgress=false;
let supplySaveInProgress=false;
function confirmAction(title,message,acceptLabel="Confirm",danger=false,onConfirm=null){
  const dialog=$("#confirm-dialog");if(dialog.open)return Promise.resolve(false);
  $("#confirm-title").textContent=title;$("#confirm-message").textContent=message;
  const accept=$("#confirm-accept");accept.textContent=acceptLabel;accept.disabled=false;accept.classList.toggle("danger-confirm",danger);
  return new Promise(resolve=>{confirmationResolver=resolve;confirmationWork=onConfirm;dialog.showModal();});
}
$("#confirm-accept").addEventListener("click",async()=>{
  const dialog=$("#confirm-dialog"),button=$("#confirm-accept");
  if(!confirmationWork){dialog.close("confirm");return;}
  const work=confirmationWork;button.disabled=true;button.textContent="Saving product...";
  try{await work();dialog.close("confirm");}
  catch(error){button.disabled=false;button.textContent="Try again";toast(error.message||"Could not save the product. Please try again.");}
});
$("#confirm-cancel").addEventListener("click",()=>$("#confirm-dialog").close("cancel"));
$("#confirm-close").addEventListener("click",()=>$("#confirm-dialog").close("cancel"));
$("#confirm-dialog").addEventListener("close",()=>{const resolve=confirmationResolver;confirmationResolver=null;confirmationWork=null;const button=$("#confirm-accept");button.disabled=false;if(resolve)resolve($("#confirm-dialog").returnValue==="confirm");});
document.addEventListener("click",async event=>{
  if(event.target.closest("#mobile-menu-button")){openMobileMenu(!document.body.classList.contains("mobile-nav-open"));return;}
  if(event.target=== $("#mobile-nav-backdrop")){closeMobileMenu();return;}
  const verifyPayment=event.target.closest("[data-verify-payment]");
  if(verifyPayment){const button=verifyPayment;button.disabled=true;try{await api("/orders/"+encodeURIComponent(button.dataset.verifyPayment)+"/payment/verify",{method:"POST"});await loadEverything();toast("Payment marked Paid after owner verification.");}catch(error){button.disabled=false;toast(error.message);}return;}
  const confirmOrder=event.target.closest("[data-confirm-order]");
  if(confirmOrder){
    const button=confirmOrder;button.disabled=true;
    try{await updateOrderStatus(button.dataset.confirmOrder,"CONFIRMED",null);toast("Order confirmed.");}
    catch(e){button.disabled=false;toast(e.message);}
    return;
  }
  const cancelOrder=event.target.closest("[data-cancel-order]");
  if(cancelOrder){
    const orderNumber=cancelOrder.dataset.cancelOrder;
    if(!window.confirm("Cancel this order?"))return;
    const reason=window.prompt("Enter a reason for cancelling this order:");
    if(reason==null||!reason.trim())return;
    cancelOrder.disabled=true;
    try{await updateOrderStatus(orderNumber,"CANCELLED",reason.trim());toast("Order cancelled.");}
    catch(e){cancelOrder.disabled=false;toast(e.message);}
    return;
  }
  const preparing=event.target.closest("[data-start-preparing]");
  if(preparing){preparing.disabled=true;try{await updateOrderStatus(preparing.dataset.startPreparing,"PREPARING",null);toast("Order is being prepared.");}catch(e){preparing.disabled=false;toast(e.message);}return;}
  const ready=event.target.closest("[data-ready-order]");
  if(ready){ready.disabled=true;try{await updateOrderStatus(ready.dataset.readyOrder,"READY_TO_SERVE",null);toast("Customer notified that the order is ready to serve.");}catch(e){ready.disabled=false;toast(e.message);}return;}
  const cash=event.target.closest("[data-confirm-cash]");
  if(cash){cash.disabled=true;try{await api("/orders/"+encodeURIComponent(cash.dataset.confirmCash)+"/payment/confirm",{method:"POST"});$("#order-dialog").close();await loadEverything();toast("Cash payment marked Paid.");}catch(e){cash.disabled=false;toast(e.message);}return;}
  const staffEdit=event.target.closest("[data-staff-edit]");if(staffEdit){openStaffEditor(Number(staffEdit.dataset.staffEdit));return;}
  const staffStatus=event.target.closest("[data-staff-enabled]");if(staffStatus){const id=Number(staffStatus.dataset.staffId),enabled=staffStatus.dataset.staffEnabled==="true";if(!window.confirm(enabled?"Activate this staff account?":"Deactivate this staff account?"))return;staffStatus.disabled=true;try{await api("/workspace/accounts/"+id+"/status",{method:"PATCH",headers:{"Content-Type":"application/json"},body:JSON.stringify({enabled})});await loadStaffAccounts();toast(enabled?"Staff account activated.":"Staff account deactivated.");}catch(error){staffStatus.disabled=false;toast(error.message);}return;}
  const nav=event.target.closest("[data-view]");if(nav){setView(nav.dataset.view);return;}
  const analyticsPeriod=event.target.closest("[data-analytics-period]");if(analyticsPeriod){document.querySelectorAll("[data-analytics-period]").forEach(button=>button.classList.toggle("active",button===analyticsPeriod));renderSalesChart();return;}
  const jump=event.target.closest("[data-jump]");if(jump){if(jump.dataset.jump==="orders"&&!hasPermission("ORDERS")){toast("You don't have access to the Orders page. Please ask the Owner to grant you permission.");return;}setView(jump.dataset.jump);return;}
  const detail=event.target.closest("[data-order-detail]");if(detail){openOrder(detail.dataset.orderDetail);return;}
  const orderDelete=event.target.closest("[data-delete-order]");if(orderDelete){const orderNumber=orderDelete.dataset.deleteOrder;if(!await confirmAction("Delete this order?","Are you sure you want to delete this order? This action cannot be undone. Deleting it also removes its associated payment record and generated receipt.","Delete Order",true))return;orderDelete.disabled=true;try{await api("/orders/"+encodeURIComponent(orderNumber),{method:"DELETE"});$("#order-dialog").close();await loadEverything();toast("Order and associated records deleted.");}catch(error){orderDelete.disabled=false;toast(error.message);}return;}
  const customerDetail=event.target.closest("[data-customer-detail]");if(customerDetail){openCustomer(customerDetail.dataset.customerDetail);return;}
  if(event.target.closest("#customer-page-prev")){state.customerPage=Math.max(1,state.customerPage-1);renderCustomers();return;}
  if(event.target.closest("#customer-page-next")){state.customerPage++;renderCustomers();return;}
  const status=event.target.closest("[data-order-transition]");
  if(status){let reason=null;if(status.dataset.orderTransition==="CANCELLED"){if(!window.confirm("Cancel this order?"))return;reason=window.prompt("Enter a reason for cancelling this order:");if(reason==null||!reason.trim())return;}try{await updateOrderStatus(status.dataset.order,status.dataset.orderTransition,reason?.trim()||null);}catch(e){toast(e.message);}return;}
  const print=event.target.closest("[data-print-order]");if(print){const order=state.orders.find(o=>o.orderNumber===print.dataset.printOrder);if(order)printOrder(order);return;}
  const edit=event.target.closest("[data-edit-product]");if(edit){const product=state.products.find(p=>p.id===Number(edit.dataset.editProduct));if(product)editProduct(product);else toast("This product is no longer available. Refresh the list and try again.");return;}
  const del=event.target.closest("[data-delete-product]");if(del&&confirm("Remove this product from future orders?")){try{await api("/products/"+del.dataset.deleteProduct,{method:"DELETE"});await loadEverything();toast("Product removed.");}catch(e){toast(e.message);}return;}
  const supplyEdit=event.target.closest("[data-edit-supply]");if(supplyEdit){const supply=state.supplies.find(s=>s.id===Number(supplyEdit.dataset.editSupply));if(supply)editSupply(supply);else toast("This supply is no longer available. Refresh the list and try again.");return;}
  const supplyDelete=event.target.closest("[data-delete-supply]");if(supplyDelete&&confirm("Remove this supply record?")){try{await api("/supplies/"+supplyDelete.dataset.deleteSupply,{method:"DELETE"});await loadEverything();toast("Supply removed.");}catch(e){toast(e.message);}return;}
  if(event.target.closest("#add-product"))editProduct();
  if(event.target.closest("#add-supply"))editSupply();
  const orderFilter=event.target.closest("[data-order-filter]");if(orderFilter){state.orderFilter=orderFilter.dataset.orderFilter;document.querySelectorAll("[data-order-filter]").forEach(button=>button.classList.toggle("active",button===orderFilter));renderOrders();return;}
  if(event.target.closest("#refresh-orders")){try{const orders=await api("/orders");state.orders=orders;renderOrders();renderOverview();toast("Orders refreshed.");}catch(e){toast(e.message);}}
  if(event.target.closest("#run-report")){try{await runReport();}catch(e){toast(e.message);}}
  if(event.target.closest("[data-close]"))$("#"+event.target.closest("[data-close]").dataset.close).close();
});
function renderStaffAccounts(accounts) {
  const list=$("#staff-account-list");
  const query=$("#staff-search").value.trim().toLocaleLowerCase();
  const matching=accounts.filter(account=>String(account.fullName||"").toLocaleLowerCase().includes(query));
  list.innerHTML=matching.length?matching.map(account=>{
    const granted=(account.permissions||[]).filter(permission=>WorkspacePermissionsList.includes(permission));
    return '<article class="staff-account-row"><div class="staff-account-identity"><b>'+escapeHtml(account.fullName||account.username)+'</b><small>@'+escapeHtml(account.username)+' · Joined '+dateTime(account.createdAt)+'</small></div>'+badge(account.enabled?"ACTIVE":"INACTIVE")+'<div class="staff-row-actions"><button class="table-action" type="button" data-staff-edit="'+account.id+'">Manage pages</button><button class="table-action" type="button" data-staff-id="'+account.id+'" data-staff-enabled="'+(!account.enabled)+'">'+(account.enabled?"Deactivate":"Activate")+'</button></div><small class="staff-permission-summary"><b>Automatic:</b> Dashboard · Order history · Sales reports · Customers · Account security</small><small class="staff-permission-summary"><b>Owner granted:</b> '+(granted.length?granted.map(permission=>escapeHtml(permissionLabels[permission]||permission)).join(" · "):"None")+'</small></article>';
  }).join(""):accounts.length?'<p class="subtitle">No staff members match that name.</p>':'<p class="subtitle">No Staff accounts have registered yet.</p>';
}
async function loadStaffAccounts() {
  if(state.workspace?.role!=="OWNER")return;
  try{state.staffAccounts=await api("/workspace/accounts");renderStaffAccounts(state.staffAccounts);}
  catch(error){$("#staff-account-list").innerHTML='<p class="form-message">'+escapeHtml(error.message)+'</p>';}
}
$("#staff-search").addEventListener("input",()=>renderStaffAccounts(state.staffAccounts));
function openStaffEditor(id) {
  const account=state.staffAccounts.find(row=>Number(row.id)===Number(id));if(!account)return;
  $("#staff-edit-id").value=String(id);$("#staff-permissions-title").textContent="Manage "+(account.fullName||account.username);
  const fieldset=$("#staff-edit-permissions");fieldset.querySelectorAll("label").forEach(label=>label.remove());
  WorkspacePermissionsList.forEach(permission=>{const label=document.createElement("label"),input=document.createElement("input");input.type="checkbox";input.value=permission;input.dataset.editPermission="";input.checked=(account.permissions||[]).includes(permission);label.append(input,document.createTextNode(" "+permissionLabels[permission]));fieldset.append(label);});
  $("#staff-edit-message").textContent="";$("#staff-permissions-dialog").showModal();
}
const WorkspacePermissionsList=["ORDERS","PRODUCTS","INVENTORY","SUPPLIES","SETTINGS"];
$("#staff-permissions-form").addEventListener("submit",async event=>{
  event.preventDefault();const button=event.submitter||event.currentTarget.querySelector('button[type="submit"]'),id=Number($("#staff-edit-id").value),permissions=[...document.querySelectorAll("[data-edit-permission]:checked")].map(input=>input.value);
  button.disabled=true;
  try{await api("/workspace/accounts/"+id+"/permissions",{method:"PATCH",headers:{"Content-Type":"application/json"},body:JSON.stringify({permissions})});$("#staff-permissions-dialog").close();await loadStaffAccounts();toast("Staff permissions updated.");}
  catch(error){$("#staff-edit-message").textContent=error.message;}
  finally{button.disabled=false;}
});
const recoverySetupDialog=$("#staff-recovery-setup-dialog");
recoverySetupDialog.addEventListener("cancel",event=>event.preventDefault());
$("#staff-recovery-setup-form").addEventListener("submit",async event=>{
  event.preventDefault();
  const form=event.currentTarget,button=event.submitter,message=$("#staff-recovery-setup-message");
  message.textContent="";if(!form.reportValidity())return;
  const passcode=$("#setup-recovery-passcode").value,confirmation=$("#setup-confirm-recovery-passcode").value;
  if(passcode.trim().length<8){message.textContent="Use a recovery passcode with at least 8 characters.";return;}
  if(passcode!==confirmation){message.textContent="The recovery passcodes do not match.";return;}
  button.disabled=true;
  try{
    state.workspace=await api("/workspace/me/recovery-passcode",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({currentPassword:$("#setup-current-password").value,recoveryPasscode:passcode,confirmRecoveryPasscode:confirmation})});
    recoverySetupDialog.close();form.reset();await loadEverything();if(hasPermission("REPORTS"))await runReport().catch(()=>{});toast("Your recovery passcode is saved securely.");
  }catch(error){message.textContent=error.message;}
  finally{button.disabled=false;}
});
$("#change-username-form").addEventListener("submit",async event=>{
  event.preventDefault();const form=event.currentTarget,message=$("#username-change-message"),button=event.submitter||form.querySelector('button[type="submit"]');message.textContent="";if(!form.reportValidity())return;button.disabled=true;
  try{await api("/workspace/me/username",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({currentPassword:$("#username-current-password").value,newUsername:$("#account-new-username").value.trim()})});location.replace("/staff-login?credentials=updated");}
  catch(error){message.textContent=error.message;button.disabled=false;}
});
$("#change-password-form").addEventListener("submit",async event=>{
  event.preventDefault();const form=event.currentTarget,message=$("#password-change-message"),button=event.submitter||form.querySelector('button[type="submit"]');message.textContent="";if(!form.reportValidity())return;
  const newPassword=$("#password-new-password").value,confirmPassword=$("#password-confirm-password").value;
  if(newPassword!==confirmPassword){message.textContent="The new password and confirmation do not match.";return;}button.disabled=true;
  try{await api("/workspace/me/password",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({currentPassword:$("#password-current-password").value,newPassword,confirmPassword})});location.replace("/staff-login?credentials=updated");}
  catch(error){message.textContent=error.message;button.disabled=false;}
});
$("#customer-search").addEventListener("input",event=>{state.customerQuery=event.target.value;state.customerPage=1;renderCustomers();});
$("#customer-sort").addEventListener("change",event=>{state.customerSort=event.target.value;state.customerPage=1;renderCustomers();});
$("#product-sizes").addEventListener("input",event=>{
  const prices=Object.fromEntries([...document.querySelectorAll("[data-size-price]")].map(input=>[input.dataset.sizePrice,input.value]));
  renderSizePriceFields(event.target.value.split(",").map(x=>x.trim()).filter(Boolean),prices);
});
$("#product-category").addEventListener("input",()=>{const prices=Object.fromEntries([...document.querySelectorAll("[data-size-price]")].map(input=>[input.dataset.sizePrice,input.value]));renderSizePriceFields($("#product-sizes").value.split(",").map(x=>x.trim()).filter(Boolean),prices);syncProductPricingUi();});
$("#product-form").addEventListener("submit",async event=>{
  event.preventDefault();if(productSaveInProgress)return;productSaveInProgress=true;const form=event.currentTarget,button=event.submitter||$("#product-save-button");button.disabled=true;
  try{
    if(!form.reportValidity())return;
    const id=$("#product-id").value,existing=state.products.find(p=>p.id===Number(id));
    if(id&&!existing){toast("This product is no longer available. Refresh the list and try again.");return;}
    const sizes=$("#product-sizes").value.split(",").map(x=>x.trim()).filter(Boolean);
    const sizePrices=Object.fromEntries([...document.querySelectorAll("[data-size-price]")].filter(input=>input.value!=="").map(input=>[input.dataset.sizePrice,Number(input.value)]));
    const sized=["coffee","tea"].includes($("#product-category").value.trim().toLowerCase());
    const price=sized?(existing?.price??Math.min(...Object.values(sizePrices))):Number($("#product-price").value);
    const payload={name:$("#product-name").value.trim(),category:$("#product-category").value.trim(),description:$("#product-description").value.trim(),price:Number.isFinite(price)?price:Number(existing?.price||0),imageUrl:existing?.imageUrl||null,available:$("#product-available").checked,stockQuantity:$("#product-stock").value===""?null:Number($("#product-stock").value),reorderLevel:Number($("#product-reorder").value),sizes,sizePrices};
    let savedProduct=null;
    const confirmed=await confirmAction(id?"Save this product?":"Add this product?",id?"Are you sure you want to Save this product?":"Are you sure you want to add this product?",id?"Confirm":"Yes, Add Product",false,async()=>{
      const file=$("#product-image").files[0];
      if(file){
        const optimized=await prepareImageForUpload(file),body=new FormData();
        body.append("product",new Blob([JSON.stringify(payload)],{type:"application/json"}));body.append("file",optimized,file.name.replace(/\.[^.]+$/,"."+(optimized.type==="image/png"?"png":"jpg")));
        savedProduct=await api(id?"/products/"+encodeURIComponent(id)+"/with-image": "/products/with-image",{method:id?"PUT":"POST",body});
      } else savedProduct=await api(id?"/products/"+encodeURIComponent(id):"/products",{method:id?"PUT":"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(payload)});
      const index=state.products.findIndex(product=>Number(product.id)===Number(savedProduct.id));
      if(index<0)state.products.push(savedProduct);else state.products[index]=savedProduct;
      state.products.sort((a,b)=>String(a.category).localeCompare(String(b.category))||String(a.name).localeCompare(String(b.name)));
      renderProducts();renderOverview();renderAnalytics();
    });
    if(!confirmed)return;
    $("#product-dialog").close();$("#product-image").value="";toast(id?"Product updated.":"Product saved.");
  }catch(e){toast(e.message);}finally{productSaveInProgress=false;button.disabled=false;}
});
$("#supply-form").addEventListener("submit",async event=>{
  event.preventDefault();if(supplySaveInProgress)return;supplySaveInProgress=true;const form=event.currentTarget,button=event.submitter||$("#supply-save-button");button.disabled=true;
  try{
    if(!form.reportValidity())return;
    const id=$("#supply-id").value;if(id&&!state.supplies.some(s=>s.id===Number(id))){toast("This supply is no longer available. Refresh the list and try again.");return;}
    const confirmed=await confirmAction(id?"Save this supply?":"Add this supply?",id?"Are you sure you want to Save this supply?":"Are you sure you want to add this supply?",id?"Confirm":"Yes, Add Supply");if(!confirmed)return;
    const payload={name:$("#supply-name").value.trim(),unit:$("#supply-unit").value.trim(),quantity:Number($("#supply-quantity").value),reorderAt:Number($("#supply-reorder").value)};
    await api(id?"/supplies/"+encodeURIComponent(id):"/supplies",{method:id?"PUT":"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(payload)});$("#supply-dialog").close();await loadEverything();toast(id?"Supply updated.":"Supply saved.");
  }catch(e){toast(e.message);}finally{supplySaveInProgress=false;button.disabled=false;}
});
$("#profile-form").addEventListener("submit",async event=>{
  event.preventDefault();if(!await confirmAction("Save this profile?","Are you sure you want to save this profile?","Yes, Save Profile"))return;const button=event.submitter;button.disabled=true;
  try{let profile=await api("/profile",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({name:$("#profile-name").value.trim(),tagline:$("#profile-tagline").value.trim(),location:state.settings?.location||state.profile.location})});const file=$("#profile-photo").files[0];if(file){const optimized=await prepareImageForUpload(file),body=new FormData();body.append("file",optimized,file.name.replace(/\.[^.]+$/,"."+(optimized.type==="image/png"?"png":"jpg")));profile=await api("/profile/photo",{method:"POST",body});}state.profile=profile;renderProfile();$("#profile-photo").value="";toast("Owner profile saved.");}catch(e){toast(e.message);}finally{button.disabled=false;}
});
$("#settings-form").addEventListener("submit",async event=>{
  event.preventDefault();if(!await confirmAction("Save shop settings?","Save these shop details and notification preferences?","Yes, Save Settings"))return;const button=event.submitter;button.disabled=true;
  try{state.settings=await api("/settings",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({shopName:"KAPENG BARAKO",location:$("#business-location-setting").value.trim(),telephone:$("#business-telephone-setting").value.trim(),mobile:$("#business-mobile-setting").value.trim(),businessDays:$("#business-days-setting").value.trim(),businessHours:$("#business-hours-setting").value.trim(),lowStockNotifications:$("#notify-low-stock").checked,outOfStockNotifications:$("#notify-out-of-stock").checked,newOrderNotifications:$("#notify-new-orders").checked,paymentNotifications:$("#notify-payments").checked})});state.profile=await api("/profile",{method:"PUT",headers:{"Content-Type":"application/json"},body:JSON.stringify({name:state.profile.name,tagline:state.profile.tagline,location:state.settings.location})});renderProfile();toast("Shop settings saved.");}catch(e){toast(e.message);}finally{button.disabled=false;}
});
$("#export-orders").addEventListener("click",()=>{
  const completed=state.orders.filter(o=>o.status==="COMPLETED");
  const rows=[["Order","Customer","Phone","Products","Payment","Payment status","Order status","Total PHP","Created PHT"],...completed.map(o=>[o.orderNumber,o.customerName,o.contactNumber,itemSummary(o),methodName(o.paymentMethod),o.paymentStatus,o.status,o.total,dateTime(o.createdAt)])];
  const csv=rows.map(row=>row.map(x=>'"'+String(x??"").replaceAll('"','""')+'"').join(",")).join("\r\n");const a=document.createElement("a");a.href=URL.createObjectURL(new Blob([csv],{type:"text/csv"}));a.download="kapeng-barako-orders.csv";a.click();URL.revokeObjectURL(a.href);
});
$("#theme-toggle").addEventListener("click",()=>{const next=document.documentElement.dataset.theme==="dark"?"light":"dark";document.documentElement.dataset.theme=next;localStorage.setItem("kapeng-owner-theme",next);});
const saved=localStorage.getItem("kapeng-owner-theme")||"dark";document.documentElement.dataset.theme=saved;$("#theme-toggle").textContent=saved==="dark"?"☼":"☾";
fetch("/api/csrf",{credentials:"same-origin"}).then(r=>r.json()).then(d=>$("#logout-csrf").value=d.token).catch(()=>{});
const updateHeaderDate=()=>{$("#today-label").textContent=new Intl.DateTimeFormat("en-PH",{dateStyle:"medium",timeStyle:"short",timeZone:"Asia/Manila"}).format(new Date());};
updateHeaderDate();setInterval(updateHeaderDate,60_000);
$("#report-from").value=todayPht();$("#report-to").value=todayPht();
async function initializeWorkspace(){
  try{
    state.workspace=await api("/workspace/me");applyWorkspaceAccess();
    if(state.workspace.role==="STAFF"&&!state.workspace.recoveryPasscodeConfigured){recoverySetupDialog.showModal();return;}
    await loadEverything();if(hasPermission("REPORTS"))await runReport().catch(()=>{});
  }
  catch(error){toast(error.message||"Could not load your workspace.");}
}
initializeWorkspace();
let workspaceRefreshRunning=false;
async function refreshWorkspaceData(){
  if(document.hidden||workspaceRefreshRunning||!state.workspace||(state.workspace.role!=="OWNER"&&!state.workspace.recoveryPasscodeConfigured))return;
  workspaceRefreshRunning=true;
  try{await loadEverything({announce:true});if(hasPermission("REPORTS")&&!$("#reports-view").classList.contains("hidden"))await runReport().catch(()=>{});}
  finally{workspaceRefreshRunning=false;}
}
setInterval(()=>refreshWorkspaceData(),60_000);
document.addEventListener("visibilitychange",()=>{if(!document.hidden)refreshWorkspaceData();});
document.addEventListener("keydown",event=>{if(event.key==="Escape")closeMobileMenu();});

const logoutForm=$("#logout-form"), signOutDialog=$("#signout-dialog");
logoutForm.addEventListener("submit",event=>{if(logoutForm.dataset.confirmed==="yes")return;event.preventDefault();signOutDialog.showModal();});
$("#signout-cancel").addEventListener("click",()=>signOutDialog.close());
$("#signout-confirm").addEventListener("click",async()=>{const button=$("#signout-confirm");button.disabled=true;try{const csrf=await fetch("/api/csrf",{credentials:"same-origin"}).then(r=>r.ok?r.json():null);if(!csrf?.token)throw new Error("Could not verify this session. Please try again.");$("#logout-csrf").value=csrf.token;signOutDialog.close();logoutForm.dataset.confirmed="yes";logoutForm.requestSubmit();}catch(error){toast(error.message);}finally{button.disabled=false;}});
