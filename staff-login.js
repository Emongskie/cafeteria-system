const $ = selector => document.querySelector(selector);
const staffMessage = $("#staff-message");
let staffRecoveryToken = null;
const staffLogo = document.querySelector(".staff-card .login-icon img");
staffLogo?.addEventListener("contextmenu", event => event.preventDefault());
staffLogo?.addEventListener("dragstart", event => event.preventDefault());

function showStaffPanel(id) {
  document.querySelectorAll(".staff-panel").forEach(panel => panel.hidden = panel.id !== id);
  staffMessage.textContent = "";
  staffMessage.classList.remove("success");
  if (id === "staff-recover-password-panel") {
    $("#staff-verify-recovery-form").hidden = false;
    $("#staff-reset-password-form").hidden = true;
    staffRecoveryToken = null;
  }
}
function showStaffMessage(message, success = false) {
  staffMessage.textContent = message;
  staffMessage.classList.toggle("success", success);
}
async function staffRequest(path, body) {
  const csrf = await fetch("/api/csrf", { credentials: "same-origin" }).then(response => {
    if (!response.ok) throw new Error("Security check could not load. Refresh the page and try again.");
    return response.json();
  });
  const response = await fetch(path, { method: "POST", credentials: "same-origin", headers: {
    "Content-Type": "application/json", "X-XSRF-TOKEN": csrf.token
  }, body: JSON.stringify(body) });
  const result = response.status === 204 ? null : await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(result?.message || (response.status === 429
    ? "Too many attempts. Please wait 15 minutes and try again."
    : "Your request could not be completed. Please check the details and try again."));
  return result;
}

const query = new URLSearchParams(location.search);
if (query.has("error")) showStaffMessage(query.get("error") === "rate-limit"
  ? "Too many sign-in attempts. Please wait 15 minutes and try again."
  : query.get("error") === "workspace"
    ? "That account belongs to a different workspace. Use the matching sign-in page."
    : "That username or password didn’t match. Please try again.");
if (query.has("logout")) showStaffMessage("You’ve been signed out.");
if (query.has("credentials")) showStaffMessage("Your credentials were updated. Sign in with the new details.", true);
if (query.has("access")) showStaffMessage("Your workspace access is no longer active. Contact the Owner.");
fetch("/api/csrf", { credentials: "same-origin" }).then(response => {
  if (!response.ok) throw new Error();
  return response.json();
}).then(data => {
  $("#staff-csrf-token").value = data.token;
  $("#staff-login-submit").disabled = false;
}).catch(() => showStaffMessage("Sign-in could not load. Refresh the page to try again."));

document.addEventListener("click", event => {
  const panelButton = event.target.closest("[data-panel]");
  if (panelButton) showStaffPanel(panelButton.dataset.panel);
});

$("#staff-registration-next").addEventListener("click", () => {
  const details = [$("#staff-full-name"), $("#staff-new-username"), $("#staff-new-password"), $("#staff-confirm-password")];
  for (const field of details) if (!field.reportValidity()) return;
  if (details[2].value !== details[3].value) { showStaffMessage("The password and confirmation do not match."); details[3].focus(); return; }
  if (details[2].value.length < 12 || !/[A-Za-z]/.test(details[2].value) || !/\d/.test(details[2].value)) {
    showStaffMessage("Use a password with at least 12 characters, a letter, and a number."); details[2].focus(); return;
  }
  $("#staff-register-details").hidden = true;
  $("#staff-register-recovery").hidden = false;
  $("#staff-recovery-passcode").focus();
  staffMessage.textContent = "";
});
$("#staff-registration-back").addEventListener("click", () => {
  $("#staff-register-details").hidden = false;
  $("#staff-register-recovery").hidden = true;
});

$("#staff-register-form").addEventListener("submit", async event => {
  event.preventDefault();
  const form = event.currentTarget;
  for (const field of [$("#staff-recovery-passcode"), $("#staff-confirm-recovery-passcode")]) if (!field.reportValidity()) return;
  const password = $("#staff-new-password").value;
  const confirmPassword = $("#staff-confirm-password").value;
  const recoveryPasscode = $("#staff-recovery-passcode").value;
  const confirmRecoveryPasscode = $("#staff-confirm-recovery-passcode").value;
  if (password !== confirmPassword) { showStaffMessage("The password and confirmation do not match."); return; }
  if (recoveryPasscode.trim().length < 8) { showStaffMessage("Use a recovery passcode with at least 8 characters."); return; }
  if (recoveryPasscode !== confirmRecoveryPasscode) { showStaffMessage("The recovery passcodes do not match."); return; }
  const button = $("#staff-register-submit");
  button.disabled = true;
  try {
    await staffRequest("/api/public/staff/register", {
      fullName: $("#staff-full-name").value.trim(), username: $("#staff-new-username").value.trim(),
      password, confirmPassword, recoveryPasscode, confirmRecoveryPasscode
    });
    const username = $("#staff-new-username").value.trim();
    form.reset();
    $("#staff-register-details").hidden = false;
    $("#staff-register-recovery").hidden = true;
    showStaffPanel("staff-login-panel");
    $("#staff-login-username").value = username;
    $("#staff-login-password").focus();
    showStaffMessage("Staff account created. Sign in with your new username and password.", true);
  } catch (error) { showStaffMessage(error.message); }
  finally { button.disabled = false; }
});

$("#staff-recover-username-form").addEventListener("submit", async event => {
  event.preventDefault();
  const button = event.submitter;
  const result = $("#staff-username-result");
  result.textContent = "Checking your Staff account…";
  button.disabled = true;
  try {
    const data = await staffRequest("/api/public/staff/recover-username", {
      fullName: $("#recover-full-name").value.trim(), recoveryPasscode: $("#recover-username-passcode").value
    });
    result.textContent = "Your Staff username is: " + data.username;
  } catch (error) { result.textContent = error.message; }
  finally { button.disabled = false; }
});

$("#staff-verify-recovery-form").addEventListener("submit", async event => {
  event.preventDefault();
  const button = event.submitter;
  button.disabled = true;
  showStaffMessage("Verifying your account…");
  try {
    const data = await staffRequest("/api/public/staff/recovery/verify", {
      username: $("#recover-password-username").value.trim(),
      recoveryPasscode: $("#recover-password-passcode").value
    });
    staffRecoveryToken = data.recoveryToken;
    event.currentTarget.hidden = true;
    $("#staff-reset-password-form").hidden = false;
    $("#staff-reset-new-password").focus();
    showStaffMessage("Account verified. Create a new password.", true);
  } catch (error) { showStaffMessage(error.message); }
  finally { button.disabled = false; }
});

$("#staff-reset-password-form").addEventListener("submit", async event => {
  event.preventDefault();
  if (!staffRecoveryToken) { showStaffMessage("Verify your Staff account again to continue."); return; }
  const password = $("#staff-reset-new-password").value;
  const confirmPassword = $("#staff-reset-confirm-password").value;
  if (password !== confirmPassword) { showStaffMessage("The new password and confirmation do not match."); return; }
  const button = event.submitter;
  button.disabled = true;
  try {
    await staffRequest("/api/public/staff/recovery/reset-password", {
      recoveryToken: staffRecoveryToken, password, confirmPassword
    });
    staffRecoveryToken = null;
    event.currentTarget.reset();
    showStaffPanel("staff-login-panel");
    $("#staff-login-username").value = $("#recover-password-username").value.trim();
    showStaffMessage("Your password has been reset. Sign in with the new password.", true);
  } catch (error) { showStaffMessage(error.message); }
  finally { button.disabled = false; }
});
