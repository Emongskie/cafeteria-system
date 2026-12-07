const errorBox = document.querySelector("#login-error");
const loginLogo = document.querySelector("#login-logo-image");
// The logo is decorative. Prevent Android image-action overlays (Download / visual search) on long press.
loginLogo?.addEventListener("contextmenu", event => event.preventDefault());
loginLogo?.addEventListener("dragstart", event => event.preventDefault());
const query = new URLSearchParams(location.search);
if (query.has("error")) errorBox.textContent = "That username or password didn’t match. Please try again.";
if (query.has("logout")) errorBox.textContent = "You’ve been signed out.";
if (query.has("credentials")) { errorBox.textContent = "Your credentials were updated. Sign in with the new details."; errorBox.classList.add("success"); }
fetch("/api/csrf", { credentials: "same-origin" })
  .then(response => { if (!response.ok) throw new Error("Could not prepare secure sign-in."); return response.json(); })
  .then(data => {
    document.querySelector("#csrf-token").value = data.token;
    document.querySelector("#login-submit").disabled = false;
  })
  .catch(() => { errorBox.textContent = "Sign-in could not load. Refresh the page to try again."; });
