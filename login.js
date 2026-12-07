const errorBox = document.querySelector("#login-error");
const loginLogo = document.querySelector("#login-logo-image");
loginLogo?.addEventListener("contextmenu", event => event.preventDefault());
loginLogo?.addEventListener("dragstart", event => event.preventDefault());
const query = new URLSearchParams(location.search);
if (query.has("error")) errorBox.textContent = query.get("error") === "rate-limit"
  ? "Too many sign-in attempts. Please wait 15 minutes and try again."
  : query.get("error") === "workspace"
    ? "That account belongs to a different workspace. Use its matching sign-in page."
    : "That username or password didn’t match. Please try again.";
if (query.has("logout")) errorBox.textContent = "You’ve been signed out.";
if (query.has("credentials")) { errorBox.textContent = "Your credentials were updated. Sign in with the new details."; errorBox.classList.add("success"); }
if (query.has("access")) errorBox.textContent = "Your workspace access is no longer active. Contact the Owner.";
fetch("/api/csrf", { credentials: "same-origin" })
  .then(response => { if (!response.ok) throw new Error(); return response.json(); })
  .then(data => {
    document.querySelector("#csrf-token").value = data.token;
    document.querySelector("#login-submit").disabled = false;
  })
  .catch(() => { errorBox.textContent = "Sign-in could not load. Refresh the page to try again."; });
