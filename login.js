const errorBox = document.querySelector("#login-error");
const loginLogo = document.querySelector("#login-logo-image");
const recoveryDialog = document.querySelector("#username-recovery-dialog");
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
    document.querySelector("#recover-username-open").disabled = false;
  })
  .catch(() => { errorBox.textContent = "Sign-in could not load. Refresh the page to try again."; });
document.querySelector("#recover-username-open")?.addEventListener("click", () => {
  document.querySelector("#username-recovery-result").textContent = "";
  document.querySelector("#recovery-current-password").value = "";
  recoveryDialog.showModal();
  document.querySelector("#recovery-current-password").focus();
});
document.querySelector("#username-recovery-close")?.addEventListener("click", () => recoveryDialog.close());
document.querySelector("#username-recovery-form")?.addEventListener("submit", async event => {
  event.preventDefault();
  const button = document.querySelector("#username-recovery-submit");
  const result = document.querySelector("#username-recovery-result");
  const password = document.querySelector("#recovery-current-password").value;
  button.disabled = true;
  result.textContent = "Checking your owner account…";
  try {
    const response = await fetch("/api/public/workspace/recover-username", {
      method: "POST", credentials: "same-origin",
      headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": document.querySelector("#csrf-token").value },
      body: JSON.stringify({ currentPassword: password })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.message || "The password did not match an owner account.");
    document.querySelector("#username").value = data.username;
    document.querySelector("#password").value = "";
    result.textContent = "Your saved username is filled in. Close this window, then sign in with it and your current password.";
    document.querySelector("#recovery-current-password").value = "";
  } catch (error) {
    result.textContent = error.message;
  } finally {
    button.disabled = false;
  }
});
