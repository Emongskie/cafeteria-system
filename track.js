const $ = selector => document.querySelector(selector);
const token = new URLSearchParams(location.search).get("token");
const orderUrl = "/api/public/orders/track/" + encodeURIComponent(token || "");
const text = (selector, value) => { $(selector).textContent = value ?? "—"; };
const titleCase = value => String(value || "").toLowerCase().replaceAll("_", " ").replace(/\b\w/g, c => c.toUpperCase());
const paymentName = value => ({GCASH:"GCash",MAYA:"Maya",CARD:"Debit / credit card",CASH:"Cash"})[value] || value;
const paymentState = value => value === "PENDING_PAYMENT" ? "Pending Payment" : titleCase(value);
let timer = 0, requestBusy = false, refreshBusy = false, latestOrder = null;

function render(order) {
  latestOrder = order;
  text("#order-number", order.orderNumber);
  text("#customer-name", order.customerName || "Customer");
  text("#order-date", new Intl.DateTimeFormat("en-PH", {dateStyle:"medium",timeStyle:"short",timeZone:"Asia/Manila"}).format(new Date(order.createdAt)) + " PHT");
  text("#order-status", titleCase(order.status));
  text("#payment-method", paymentName(order.paymentMethod));
  text("#payment-status", paymentState(order.paymentStatus));
  const ready = ["READY", "READY_TO_SERVE"].includes(order.status);
  const complete = order.status === "COMPLETED";
  $("#ready-actions").hidden = !ready || order.customerReportedNotReceived;
  $("#not-received-panel").hidden = !ready || !order.customerReportedNotReceived;
  $("#thank-you-panel").hidden = !complete;
  $("#tracking-receipt").href = orderUrl + "/receipt";
  if (complete) {
    text("#track-title", "ORDER COMPLETED");
    text("#track-message", "Thank you for choosing Kapeng Barako!");
    text("#track-guidance", "Your order was marked received on " + (order.completedAt ? new Intl.DateTimeFormat("en-PH", {dateStyle:"medium",timeStyle:"short",timeZone:"Asia/Manila"}).format(new Date(order.completedAt)) + " PHT" : "today") + ".");
  } else if (ready) {
    text("#track-title", "✓ YOUR ORDER IS READY!");
    text("#track-message", "Your order is ready to serve.");
    text("#track-guidance", order.customerReportedNotReceived ? "Please contact our staff or the shop owner for assistance." : "Please check with our staff when collecting your order.");
  } else {
    text("#track-title", "PLEASE WAIT");
    text("#track-message", "Your order has been submitted successfully!");
    text("#track-guidance", order.status === "PENDING_CONFIRMATION" ? "Please wait for the confirmation of your order and payment from the shop owner." : "The shop is preparing your order. This page will update automatically.");
  }
}

async function refreshOrder() {
  if (!token) { text("#track-title", "TRACKING LINK INVALID"); text("#track-message", "This order tracking link is missing its secure token."); $("#track-error").textContent = "Open the tracking link from your order confirmation."; return; }
  if (document.hidden || refreshBusy) return;
  refreshBusy=true;
  try {
    const response = await fetch(orderUrl, {cache:"no-store", credentials:"same-origin"});
    const order = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(response.status === 404 ? "This tracking link is invalid or has expired." : "Could not update order status just now.");
    $("#track-error").textContent = "";
    render(order);
  } catch (error) { $("#track-error").textContent = error.message || "Could not update order status just now."; }
  finally {
    refreshBusy=false;
    const terminal=latestOrder&&["COMPLETED","CANCELLED","REJECTED"].includes(String(latestOrder.status||"").toUpperCase());
    if (!document.hidden&&!terminal) timer=setTimeout(refreshOrder,15000);
  }
}

async function submitReceipt(received) {
  if (!latestOrder || requestBusy) return;
  requestBusy = true;
  $("#received-yes").disabled = $("#received-no").disabled = true;
  try {
    const csrf = await fetch("/api/csrf", {credentials:"same-origin",cache:"no-store"}).then(r => r.ok ? r.json() : null);
    if (!csrf?.token) throw new Error("Could not verify this request. Please try again.");
    const response = await fetch(orderUrl + "/receipt", {method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-XSRF-TOKEN":csrf.token},body:JSON.stringify({received})});
    const result = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(result.message || "Could not save your response. Please try again.");
    render(result);
  } catch (error) { $("#track-error").textContent = error.message; }
  finally { requestBusy = false; if (latestOrder && ["READY", "READY_TO_SERVE"].includes(latestOrder.status) && !latestOrder.customerReportedNotReceived) $("#received-yes").disabled = $("#received-no").disabled = false; }
}

$("#received-yes").addEventListener("click", () => submitReceipt(true));
$("#received-no").addEventListener("click", () => submitReceipt(false));
fetch("/api/public/business", {cache:"no-store"}).then(r => r.ok ? r.json() : null).then(business => {
  if (!business) return;
  [["#track-phone", business.telephone], ["#track-mobile", business.mobile]].forEach(([selector, number]) => {
    const link = $(selector); link.textContent = number || "Contact the shop"; link.href = "tel:" + String(number || "").replace(/[^\d+]/g, "");
  });
}).catch(() => {});
refreshOrder();
document.addEventListener("visibilitychange",()=>{if(document.hidden)clearTimeout(timer);else refreshOrder();});
window.addEventListener("pagehide", () => clearTimeout(timer));
