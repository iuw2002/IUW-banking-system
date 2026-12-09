let currentAccount = null;
let authToken = null;
let lastCreatedAccount = null;
let allOverviewTransactions = [];
let currentTxnFilter = "ALL";
let isBalanceHidden = false;
let verifiedBeneficiary = null;
let pendingTransfer = null;
let adminPasscodeCache = "";
let lockoutInterval = null;

// 2FA & OTP State
let selectedLoginChannel = "PHONE";
let selectedRegChannel = "PHONE";
let loginOtpState = {
  loginTicket: null,
  challengeId: null,
  channel: "PHONE",
  maskedPhone: "-",
  maskedEmail: "-",
  hasPhone: true,
  hasEmail: true
};
let regOtpChallengeId = null;
let lastDispatchedOtpCode = "";
let lastDispatchedOtpContext = "LOGIN"; // "LOGIN" | "REGISTER"
let otpExpiryInterval = null;
let resendCooldownInterval = null;

// Session inactivity countdown (15 minutes = 900 seconds)
const SESSION_TIMEOUT_SECONDS = 900;
let sessionSecondsLeft = SESSION_TIMEOUT_SECONDS;
let sessionTimerInterval = null;

// -------------------------------------------------------------
// INITIALIZATION & THEME (DARK CYBER-FINTECH BY DEFAULT)
// -------------------------------------------------------------
document.addEventListener("DOMContentLoaded", () => {
  initTheme();
  attachActivityListeners();
  setupOtpBoxInputs();

  const savedAcc = localStorage.getItem("iuw_bank_account");
  const savedToken = localStorage.getItem("iuw_bank_token");
  if (savedAcc && savedToken) {
    try {
      currentAccount = JSON.parse(savedAcc);
      authToken = savedToken;
      refreshAccountData();
    } catch (e) {
      clearSessionStorage();
      showAuth();
    }
  } else {
    showAuth();
  }
});

function initTheme() {
  const savedTheme = localStorage.getItem("iuw_theme") || "dark";
  document.documentElement.setAttribute("data-theme", savedTheme);
  updateThemeButtonIcon(savedTheme);
}

function toggleTheme() {
  const current = document.documentElement.getAttribute("data-theme") || "dark";
  const next = current === "dark" ? "light" : "dark";
  document.documentElement.setAttribute("data-theme", next);
  localStorage.setItem("iuw_theme", next);
  updateThemeButtonIcon(next);
}

function updateThemeButtonIcon(theme) {
  const btn = document.getElementById("themeToggleBtn");
  if (btn) btn.textContent = theme === "dark" ? "☀️" : "🌙";
}

function clearSessionStorage() {
  currentAccount = null;
  authToken = null;
  localStorage.removeItem("iuw_bank_account");
  localStorage.removeItem("iuw_bank_token");
}

// -------------------------------------------------------------
// TOAST NOTIFICATIONS & SIMULATED SMS/EMAIL OTP POPUP
// -------------------------------------------------------------
function showToast(type, title, message, duration = 4200) {
  const container = document.getElementById("toastContainer");
  if (!container) return;

  const icons = { success: "✅", error: "❌", warning: "⚠️", info: "ℹ️" };
  const toast = document.createElement("div");
  toast.className = `toast toast-${type}`;
  toast.innerHTML = `
    <div class="toast-icon">${icons[type] || "ℹ️"}</div>
    <div class="toast-body">
      <div class="toast-title">${escapeHtml(title)}</div>
      <div>${escapeHtml(message)}</div>
    </div>
    <button class="toast-close" onclick="this.parentElement.remove()">&times;</button>
  `;
  container.appendChild(toast);

  setTimeout(() => {
    if (toast.parentElement) toast.remove();
  }, duration);
}

function showOtpInboxPopup(channel, maskedDest, code, context) {
  lastDispatchedOtpCode = code;
  lastDispatchedOtpContext = context;
  const popup = document.getElementById("otpInboxPopup");
  const badge = document.getElementById("otpInboxChannelBadge");
  const destEl = document.getElementById("otpInboxDest");
  const codeEl = document.getElementById("otpInboxCode");

  badge.textContent = channel === "EMAIL" ? "📧 IUW EMAIL GATEWAY" : "📱 IUW SMS GATEWAY";
  destEl.textContent = maskedDest;
  codeEl.textContent = code;
  popup.classList.remove("hidden");
}

function closeOtpInboxPopup() {
  document.getElementById("otpInboxPopup").classList.add("hidden");
}

function autoFillOtpFromInbox() {
  if (!lastDispatchedOtpCode) return;
  if (lastDispatchedOtpContext === "REGISTER") {
    const regInput = document.getElementById("regOtpInput");
    if (regInput) regInput.value = lastDispatchedOtpCode;
  } else {
    const boxes = document.querySelectorAll("#loginOtpInputs .otp-box-input");
    lastDispatchedOtpCode.split("").forEach((digit, idx) => {
      if (boxes[idx]) boxes[idx].value = digit;
    });
  }
  showToast("info", "Code Auto-Filled", "6-digit verification code filled in.");
}

function escapeHtml(str) {
  if (str === null || str === undefined) return "";
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

// -------------------------------------------------------------
// SESSION TIMER & AUTH FETCH WRAPPER
// -------------------------------------------------------------
function attachActivityListeners() {
  ["click", "keydown"].forEach(evt => {
    document.addEventListener(evt, () => {
      if (authToken && currentAccount) {
        sessionSecondsLeft = SESSION_TIMEOUT_SECONDS;
      }
    });
  });
}

function startSessionTimer() {
  stopSessionTimer();
  sessionSecondsLeft = SESSION_TIMEOUT_SECONDS;
  updateSessionBadge();
  sessionTimerInterval = setInterval(() => {
    sessionSecondsLeft--;
    if (sessionSecondsLeft <= 0) {
      stopSessionTimer();
      showToast("warning", "Session Expired", "You were automatically logged out due to inactivity.");
      logout(false);
      return;
    }
    updateSessionBadge();
  }, 1000);
}

function stopSessionTimer() {
  if (sessionTimerInterval) {
    clearInterval(sessionTimerInterval);
    sessionTimerInterval = null;
  }
}

function updateSessionBadge() {
  const el = document.getElementById("sessionCountdown");
  if (!el) return;
  const mins = String(Math.floor(sessionSecondsLeft / 60)).padStart(2, "0");
  const secs = String(sessionSecondsLeft % 60).padStart(2, "0");
  el.textContent = `${mins}:${secs}`;
}

async function authFetch(url, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (authToken) {
    headers["Authorization"] = `Bearer ${authToken}`;
  }
  const res = await fetch(url, { ...options, headers });
  if (res.status === 401) {
    const cloned = res.clone();
    try {
      const data = await cloned.json();
      if (data.sessionExpired) {
        showToast("warning", "Session Expired", data.message || "Please sign in again.");
        logout(false);
      }
    } catch (_) {}
  }
  return res;
}

// -------------------------------------------------------------
// VIEW SWITCHING & OTP UI HELPERS
// -------------------------------------------------------------
function showAuth() {
  stopSessionTimer();
  document.getElementById("authSection").classList.remove("hidden");
  document.getElementById("dashboardSection").classList.add("hidden");
  document.getElementById("navUserSection").classList.add("hidden");
  document.getElementById("navSessionPill").classList.add("hidden");
}

function showDashboard() {
  closeOtpInboxPopup();
  document.getElementById("authSection").classList.add("hidden");
  document.getElementById("dashboardSection").classList.remove("hidden");
  document.getElementById("navUserSection").classList.remove("hidden");
  document.getElementById("navSessionPill").classList.remove("hidden");
  startSessionTimer();
}

function switchAuthTab(tab) {
  const tabLogin = document.getElementById("authTabLogin");
  const tabRegister = document.getElementById("authTabRegister");
  const loginContainer = document.getElementById("loginFormContainer");
  const otpContainer = document.getElementById("loginOtpContainer");
  const regContainer = document.getElementById("registerFormContainer");

  if (tab === "register") {
    tabLogin.classList.remove("active");
    tabRegister.classList.add("active");
    loginContainer.classList.add("hidden");
    otpContainer.classList.add("hidden");
    regContainer.classList.remove("hidden");
  } else {
    tabRegister.classList.remove("active");
    tabLogin.classList.add("active");
    regContainer.classList.add("hidden");
    otpContainer.classList.add("hidden");
    loginContainer.classList.remove("hidden");
  }
}

function selectLoginChannel(channel) {
  selectedLoginChannel = channel;
  document.getElementById("loginChannelPhoneBtn").classList.toggle("active", channel === "PHONE");
  document.getElementById("loginChannelEmailBtn").classList.toggle("active", channel === "EMAIL");
}

function selectRegChannel(channel) {
  selectedRegChannel = channel;
  document.getElementById("regChannelPhoneBtn").classList.toggle("active", channel === "PHONE");
  document.getElementById("regChannelEmailBtn").classList.toggle("active", channel === "EMAIL");
}

function setupOtpBoxInputs() {
  const boxes = document.querySelectorAll("#loginOtpInputs .otp-box-input");
  boxes.forEach((box, idx) => {
    box.addEventListener("input", (e) => {
      const clean = box.value.replace(/\D/g, "");
      box.value = clean.slice(-1);
      if (box.value && idx < boxes.length - 1) {
        boxes[idx + 1].focus();
      }
    });
    box.addEventListener("keydown", (e) => {
      if (e.key === "Backspace" && !box.value && idx > 0) {
        boxes[idx - 1].focus();
      }
    });
    box.addEventListener("paste", (e) => {
      e.preventDefault();
      const pasted = (e.clipboardData || window.clipboardData).getData("text").replace(/\D/g, "").slice(0, 6);
      pasted.split("").forEach((ch, i) => {
        if (boxes[i]) boxes[i].value = ch;
      });
      if (boxes[Math.min(pasted.length, 5)]) boxes[Math.min(pasted.length, 5)].focus();
    });
  });
}

function getLoginOtpCode() {
  return Array.from(document.querySelectorAll("#loginOtpInputs .otp-box-input"))
    .map(b => b.value.trim())
    .join("");
}

function clearLoginOtpBoxes() {
  document.querySelectorAll("#loginOtpInputs .otp-box-input").forEach(b => (b.value = ""));
}

function updateRegMinDepositHint() {
  const type = document.getElementById("regType").value;
  const hint = document.getElementById("regDepositHint");
  const depositInput = document.getElementById("regDeposit");
  if (type === "CHECKING") {
    hint.textContent = "Min opening deposit: LKR 2,000 (Overdraft LKR 25,000 included)";
    depositInput.min = "2000";
    if (Number(depositInput.value) < 2000) depositInput.value = "5000";
  } else {
    hint.textContent = "Min opening deposit: LKR 1,000 (5% annual interest credited monthly)";
    depositInput.min = "1000";
  }
}

function togglePinVisibility(inputId, btn) {
  const input = document.getElementById(inputId);
  if (!input) return;
  if (input.type === "password") {
    input.type = "text";
    btn.textContent = "🙈";
  } else {
    input.type = "password";
    btn.textContent = "👁️";
  }
}

function updatePinDots(inputId, dotsId, countId) {
  const val = document.getElementById(inputId).value.replace(/\D/g, "");
  document.getElementById(inputId).value = val;
  const dots = document.querySelectorAll(`#${dotsId} .pin-dot`);
  dots.forEach((dot, idx) => dot.classList.toggle("filled", idx < val.length));
  const countEl = document.getElementById(countId);
  if (countEl) countEl.textContent = `${val.length} / 8 digits`;
}

function evaluatePinStrengthUI(inputId, fillId, labelId) {
  const input = document.getElementById(inputId);
  input.value = input.value.replace(/\D/g, "");
  const pin = input.value;
  const fill = document.getElementById(fillId);
  const label = document.getElementById(labelId);

  if (!pin.length) {
    fill.style.width = "0%";
    label.textContent = "Enter 8 numeric digits";
    label.style.color = "var(--text-muted)";
    return;
  }
  if (pin.length < 8) {
    fill.style.width = `${(pin.length / 8) * 55}%`;
    fill.style.background = "var(--amber)";
    label.textContent = `${pin.length}/8 digits entered...`;
    label.style.color = "var(--amber)";
    return;
  }

  const uniqueDigits = new Set(pin.split("")).size;
  const isSequential = "0123456789012345".includes(pin) || "9876543210987654".includes(pin);

  if (uniqueDigits <= 2 || isSequential) {
    fill.style.width = "40%";
    fill.style.background = "var(--rose)";
    label.textContent = "Weak PIN (avoid repeated or sequential digits)";
    label.style.color = "var(--rose)";
  } else if (uniqueDigits <= 4) {
    fill.style.width = "72%";
    fill.style.background = "var(--amber)";
    label.textContent = "Medium PIN (add more digit variety)";
    label.style.color = "var(--amber)";
  } else {
    fill.style.width = "100%";
    fill.style.background = "linear-gradient(90deg, #10b981, #06b6d4)";
    label.textContent = "Strong 8-Digit Security PIN ✓";
    label.style.color = "var(--emerald)";
  }
}

function setQuickAmount(inputId, addVal, previewFn) {
  const input = document.getElementById(inputId);
  const current = parseFloat(input.value) || 0;
  input.value = current + addVal;
  if (typeof previewFn === "function") previewFn();
}

function switchPortalTab(tabName) {
  const tabs = ["overview", "deposit", "withdraw", "transfer", "statement", "profile"];
  tabs.forEach(t => {
    const btn = document.getElementById("tabBtn" + capitalize(t));
    const content = document.getElementById("tabContent" + capitalize(t));
    if (btn && content) {
      if (t === tabName) {
        btn.classList.add("active");
        content.classList.remove("hidden");
      } else {
        btn.classList.remove("active");
        content.classList.add("hidden");
      }
    }
  });

  if (tabName === "deposit") prepareDepositTab();
  if (tabName === "withdraw") prepareWithdrawTab();
  if (tabName === "transfer") prepareTransferTab();
  if (tabName === "statement") loadStatementData();
  if (tabName === "profile") prepareProfileTab();
}

function capitalize(s) {
  return s.charAt(0).toUpperCase() + s.slice(1);
}

// -------------------------------------------------------------
// 2FA LOGIN & OTP FLOW
// -------------------------------------------------------------
function startLockoutCountdown(seconds) {
  const banner = document.getElementById("loginLockBanner");
  const text = document.getElementById("loginLockText");
  const btn = document.getElementById("loginSubmitBtn");
  if (lockoutInterval) clearInterval(lockoutInterval);

  let remaining = seconds;
  banner.classList.remove("hidden");
  btn.disabled = true;

  const update = () => {
    if (remaining <= 0) {
      clearInterval(lockoutInterval);
      banner.classList.add("hidden");
      btn.disabled = false;
      return;
    }
    text.textContent = `Account temporarily locked for security. Retry in ${remaining}s.`;
    remaining--;
  };
  update();
  lockoutInterval = setInterval(update, 1000);
}

function startOtpTimers(expirySeconds) {
  if (otpExpiryInterval) clearInterval(otpExpiryInterval);
  if (resendCooldownInterval) clearInterval(resendCooldownInterval);

  let sec = expirySeconds || 120;
  const expEl = document.getElementById("otpExpiryCountdown");
  const tickExp = () => {
    if (sec <= 0) {
      clearInterval(otpExpiryInterval);
      expEl.textContent = "Expired";
      return;
    }
    const m = String(Math.floor(sec / 60)).padStart(2, "0");
    const s = String(sec % 60).padStart(2, "0");
    expEl.textContent = `${m}:${s}`;
    sec--;
  };
  tickExp();
  otpExpiryInterval = setInterval(tickExp, 1000);

  let cooldown = 20;
  const resendBtn = document.getElementById("resendOtpBtn");
  resendBtn.disabled = true;
  const tickResend = () => {
    if (cooldown <= 0) {
      clearInterval(resendCooldownInterval);
      resendBtn.disabled = false;
      resendBtn.textContent = "🔄 Resend Code";
      return;
    }
    resendBtn.textContent = `🔄 Resend (${cooldown}s)`;
    cooldown--;
  };
  tickResend();
  resendCooldownInterval = setInterval(tickResend, 1000);
}

async function handleLogin(e) {
  e.preventDefault();
  const accountNumber = document.getElementById("loginAcc").value.trim();
  const pin = document.getElementById("loginPin").value.trim();

  if (pin.length !== 8 || isNaN(pin)) {
    return showToast("warning", "Invalid PIN Format", "Please enter your 8-digit numeric security PIN.");
  }

  try {
    const res = await fetch("/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ accountNumber, pin, channel: selectedLoginChannel })
    });
    const data = await res.json();

    if (data.success && data.otpRequired) {
      document.getElementById("loginLockBanner").classList.add("hidden");
      loginOtpState = {
        loginTicket: data.loginTicket,
        challengeId: data.challengeId,
        channel: data.channel,
        maskedPhone: data.maskedPhone,
        maskedEmail: data.maskedEmail,
        hasPhone: data.hasPhone,
        hasEmail: data.hasEmail
      };

      document.getElementById("loginFormContainer").classList.add("hidden");
      document.getElementById("loginOtpContainer").classList.remove("hidden");
      updateStep2ChannelUI(data.channel, data.maskedDestination);
      clearLoginOtpBoxes();
      document.querySelector("#loginOtpInputs .otp-box-input")?.focus();
      startOtpTimers(data.expiresInSeconds || 120);

      showOtpInboxPopup(data.channel, data.maskedDestination, data.deliveryPreview, "LOGIN");
      showToast("info", "Verification Code Sent", `6-digit OTP sent to ${data.maskedDestination}.`);
    } else if (data.locked) {
      startLockoutCountdown(data.lockedSeconds || 60);
      showToast("error", "Account Locked", data.message);
    } else {
      showToast("error", "Sign In Failed", data.message || "Invalid Account Number or PIN.");
    }
  } catch (err) {
    showToast("error", "Connection Error", err.message);
  }
}

function updateStep2ChannelUI(channel, maskedDest) {
  document.getElementById("otpTargetDisplay").textContent = maskedDest;
  document.getElementById("step2PhoneLabel").textContent = loginOtpState.maskedPhone;
  document.getElementById("step2EmailLabel").textContent = loginOtpState.maskedEmail;

  const phoneBtn = document.getElementById("step2ChannelPhoneBtn");
  const emailBtn = document.getElementById("step2ChannelEmailBtn");
  phoneBtn.classList.toggle("active", channel === "PHONE");
  emailBtn.classList.toggle("active", channel === "EMAIL");
  phoneBtn.disabled = !loginOtpState.hasPhone;
  emailBtn.disabled = !loginOtpState.hasEmail;
}

async function switchAndResendOtp(newChannel) {
  if (!loginOtpState.loginTicket) return;
  loginOtpState.channel = newChannel;
  await resendCurrentOtp(true);
}

async function resendCurrentOtp(forceAllow = false) {
  if (!loginOtpState.loginTicket) return;
  const resendBtn = document.getElementById("resendOtpBtn");
  if (!forceAllow && resendBtn.disabled) return;

  try {
    const res = await fetch("/api/auth/resend-otp", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        loginTicket: loginOtpState.loginTicket,
        channel: loginOtpState.channel
      })
    });
    const data = await res.json();
    if (data.success) {
      loginOtpState.challengeId = data.challengeId;
      loginOtpState.channel = data.channel;
      updateStep2ChannelUI(data.channel, data.maskedDestination);
      clearLoginOtpBoxes();
      startOtpTimers(data.expiresInSeconds || 120);
      showOtpInboxPopup(data.channel, data.maskedDestination, data.deliveryPreview, "LOGIN");
      showToast("info", "New OTP Sent", `Code sent to ${data.maskedDestination}.`);
    } else {
      showToast("error", "Resend Failed", data.message);
      backToLoginStep1();
    }
  } catch (err) {
    showToast("error", "Error", err.message);
  }
}

async function handleVerifyLoginOtp(e) {
  e.preventDefault();
  const otp = getLoginOtpCode();
  if (otp.length !== 6) {
    return showToast("warning", "Incomplete Code", "Please enter all 6 digits of the verification code.");
  }

  try {
    const res = await fetch("/api/auth/verify-otp", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        loginTicket: loginOtpState.loginTicket,
        challengeId: loginOtpState.challengeId,
        otp
      })
    });
    const data = await res.json();
    if (data.success) {
      document.getElementById("loginPin").value = "";
      updatePinDots("loginPin", "loginPinDots", "loginPinCount");
      clearLoginOtpBoxes();
      if (otpExpiryInterval) clearInterval(otpExpiryInterval);
      if (resendCooldownInterval) clearInterval(resendCooldownInterval);

      currentAccount = data.account;
      authToken = data.token;
      localStorage.setItem("iuw_bank_account", JSON.stringify(currentAccount));
      localStorage.setItem("iuw_bank_token", authToken);

      populateDashboard();
      showDashboard();
      switchPortalTab("overview");
      showToast("success", "2FA Verified!", `Welcome back, ${currentAccount.holderName}.`);
    } else {
      showToast("error", "Verification Failed", data.message);
    }
  } catch (err) {
    showToast("error", "Verification Error", err.message);
  }
}

function backToLoginStep1() {
  if (otpExpiryInterval) clearInterval(otpExpiryInterval);
  if (resendCooldownInterval) clearInterval(resendCooldownInterval);
  closeOtpInboxPopup();
  document.getElementById("loginOtpContainer").classList.add("hidden");
  document.getElementById("loginFormContainer").classList.remove("hidden");
}

async function logout(notify = true) {
  if (authToken) {
    try {
      await fetch("/api/auth/logout", {
        method: "POST",
        headers: { "Authorization": `Bearer ${authToken}` }
      });
    } catch (_) {}
  }
  clearSessionStorage();
  showAuth();
  switchAuthTab("login");
  if (notify) {
    showToast("info", "Logged Out", "Your secure banking session has been closed.");
  }
}

// -------------------------------------------------------------
// REGISTRATION WITH PHONE / EMAIL OTP
// -------------------------------------------------------------
async function sendRegisterOtp() {
  const phone = document.getElementById("regPhone").value.trim();
  const email = document.getElementById("regEmail").value.trim();

  try {
    const res = await fetch("/api/auth/register-otp", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ channel: selectedRegChannel, phone, email })
    });
    const data = await res.json();
    if (data.success) {
      regOtpChallengeId = data.challengeId;
      document.getElementById("regOtpStatusHint").innerHTML = `✅ Code sent to <strong style="color: var(--emerald);">${escapeHtml(data.maskedDestination)}</strong>. Enter 6 digits above.`;
      showOtpInboxPopup(data.channel, data.maskedDestination, data.deliveryPreview, "REGISTER");
      showToast("info", "OTP Dispatched", `6-digit verification code sent to ${data.maskedDestination}.`);
    } else {
      showToast("warning", "Contact Needed", data.message);
    }
  } catch (err) {
    showToast("error", "OTP Error", err.message);
  }
}

async function handleRegister(e) {
  e.preventDefault();
  const name = document.getElementById("regName").value.trim();
  const nic = document.getElementById("regNic").value.trim();
  const dob = document.getElementById("regDob").value;
  const phone = document.getElementById("regPhone").value.trim();
  const email = document.getElementById("regEmail").value.trim();
  const address = document.getElementById("regAddress").value.trim();
  const branch = document.getElementById("regBranch").value;
  const type = document.getElementById("regType").value;
  const deposit = parseFloat(document.getElementById("regDeposit").value);
  const pin = document.getElementById("regPin").value.trim();
  const otp = document.getElementById("regOtpInput").value.trim();

  if (pin.length !== 8 || isNaN(pin)) {
    return showToast("warning", "Invalid PIN", "Security PIN must be exactly 8 numeric digits.");
  }
  if (!regOtpChallengeId || otp.length !== 6) {
    return showToast("warning", "OTP Required", "Please click 'Send Code' and enter the 6-digit OTP to verify your Phone/Email.");
  }

  try {
    const res = await fetch("/api/auth/register", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        name, nic, dob, phone, email, address, branch, type, deposit, pin,
        challengeId: regOtpChallengeId,
        otpChannel: selectedRegChannel,
        otp
      })
    });
    const data = await res.json();
    if (data.success) {
      lastCreatedAccount = { ...data.account, rawPin: pin, token: data.token };
      regOtpChallengeId = null;
      closeOtpInboxPopup();
      document.getElementById("registerForm").reset();
      document.getElementById("regOtpStatusHint").textContent = "Click 'Send Code' to receive a 6-digit verification code.";
      evaluatePinStrengthUI("regPin", "regStrengthFill", "regStrengthLabel");

      document.getElementById("passAccNo").textContent = data.account.accountNumber;
      document.getElementById("passHolder").textContent = data.account.holderName;
      document.getElementById("passType").textContent = data.account.typeDisplay;
      document.getElementById("passNic").textContent = data.account.nic || "N/A";
      document.getElementById("passBranch").textContent = data.account.branch || "Kurunegala Branch";
      document.getElementById("passBalance").textContent = data.account.formattedBalance;
      document.getElementById("passPin").textContent = pin;

      openModal("welcomePassbookModal");
      showToast("success", "Account Created", `Account #${data.account.accountNumber} verified and active!`);
    } else {
      showToast("error", "Registration Failed", data.message);
    }
  } catch (err) {
    showToast("error", "Registration Error", err.message);
  }
}

function loginWithCreatedAccount() {
  closeModal("welcomePassbookModal");
  if (lastCreatedAccount && lastCreatedAccount.token) {
    currentAccount = lastCreatedAccount;
    authToken = lastCreatedAccount.token;
    localStorage.setItem("iuw_bank_account", JSON.stringify(currentAccount));
    localStorage.setItem("iuw_bank_token", authToken);
    populateDashboard();
    showDashboard();
    switchPortalTab("overview");
  }
}

// -------------------------------------------------------------
// REFRESH & POPULATE DASHBOARD
// -------------------------------------------------------------
async function refreshAccountData() {
  if (!currentAccount || !authToken) return;
  try {
    const res = await authFetch(`/api/account/details?acc=${currentAccount.accountNumber}`);
    const data = await res.json();
    if (data.success) {
      currentAccount = data.account;
      localStorage.setItem("iuw_bank_account", JSON.stringify(currentAccount));
      populateDashboard();
      showDashboard();
    } else {
      logout(false);
    }
  } catch (e) {
    console.error(e);
  }
}

function getInitials(name) {
  if (!name) return "IU";
  const parts = name.replace(/\./g, " ").trim().split(/\s+/).filter(Boolean);
  if (parts.length === 1) return parts[0].substring(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

function populateDashboard() {
  if (!currentAccount) return;

  document.getElementById("navUserAvatar").textContent = getInitials(currentAccount.holderName);
  document.getElementById("navUserName").textContent = currentAccount.holderName;
  document.getElementById("navUserAcc").textContent = "Acc #" + currentAccount.accountNumber;

  updateBalanceDisplay();
  document.getElementById("heroBadge").textContent = currentAccount.typeDisplay;
  document.getElementById("heroHolderName").textContent = currentAccount.holderName;
  document.getElementById("heroAccNo").textContent = currentAccount.accountNumber;
  document.getElementById("heroNic").textContent = currentAccount.nic || "N/A";
  document.getElementById("heroBranch").textContent = currentAccount.branch || "Kurunegala Branch";

  const statLimit = document.getElementById("statLimitInfo");
  if (currentAccount.type === "SAVINGS") {
    statLimit.textContent = `Min: LKR ${Number(currentAccount.minBalance).toLocaleString()} (5% p.a.)`;
  } else {
    statLimit.textContent = `Overdraft: LKR ${Number(currentAccount.overdraftLimit).toLocaleString()}`;
  }

  loadOverviewTransactions();
}

function toggleBalancePrivacy() {
  isBalanceHidden = !isBalanceHidden;
  updateBalanceDisplay();
}

function updateBalanceDisplay() {
  const balEl = document.getElementById("heroBalance");
  const btn = document.getElementById("balancePrivacyBtn");
  if (!currentAccount || !balEl) return;
  if (isBalanceHidden) {
    balEl.textContent = "LKR ••••••••";
    btn.textContent = "👁️ Show";
  } else {
    balEl.textContent = currentAccount.formattedBalance;
    btn.textContent = "🙈 Hide";
  }
}

function copyAccountNumber() {
  if (!currentAccount) return;
  navigator.clipboard?.writeText(currentAccount.accountNumber);
  showToast("info", "Copied!", `Account #${currentAccount.accountNumber} copied to clipboard.`);
}

async function loadOverviewTransactions() {
  if (!currentAccount) return;
  try {
    const res = await authFetch(`/api/transactions/history?acc=${currentAccount.accountNumber}`);
    const data = await res.json();
    if (!data.success) return;

    allOverviewTransactions = data.transactions || [];
    let totalInflow = 0;
    let totalOutflow = 0;

    allOverviewTransactions.forEach(t => {
      const isCredit = (t.type === "DEPOSIT" || t.type === "TRANSFER_IN" || t.type === "INTEREST");
      if (isCredit) totalInflow += t.amount;
      else totalOutflow += t.amount;
    });

    document.getElementById("statInflow").textContent = `LKR ${totalInflow.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
    document.getElementById("statOutflow").textContent = `LKR ${totalOutflow.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;

    const total = totalInflow + totalOutflow;
    const inPct = total > 0 ? Math.round((totalInflow / total) * 100) : 100;
    const outPct = total > 0 ? 100 - inPct : 0;
    document.getElementById("cashflowInPct").textContent = `${inPct}%`;
    document.getElementById("cashflowOutPct").textContent = `${outPct}%`;
    document.getElementById("cashflowInflowFill").style.width = `${inPct}%`;

    renderFilteredTransactions();
  } catch (e) {
    console.error("Error loading transactions:", e);
  }
}

function setTxnFilter(filter, btnEl) {
  currentTxnFilter = filter;
  document.querySelectorAll(".filter-pill").forEach(b => b.classList.remove("active"));
  if (btnEl) btnEl.classList.add("active");
  renderFilteredTransactions();
}

function renderFilteredTransactions() {
  const tbody = document.getElementById("overviewTxnTableBody");
  const query = (document.getElementById("txnSearchInput")?.value || "").trim().toLowerCase();
  tbody.innerHTML = "";

  const filtered = allOverviewTransactions.filter(t => {
    const isCredit = (t.type === "DEPOSIT" || t.type === "TRANSFER_IN" || t.type === "INTEREST");
    if (currentTxnFilter === "CREDIT" && !isCredit) return false;
    if (currentTxnFilter === "DEBIT" && isCredit) return false;
    if (query) {
      const hay = `${t.id} ${t.description} ${t.label} ${t.timestamp}`.toLowerCase();
      if (!hay.includes(query)) return false;
    }
    return true;
  });

  if (filtered.length === 0) {
    tbody.innerHTML = `<tr><td colspan="7" style="text-align: center; color: var(--text-muted); padding: 26px;">No matching transactions found.</td></tr>`;
    return;
  }

  filtered.forEach(t => {
    const isCredit = (t.type === "DEPOSIT" || t.type === "TRANSFER_IN" || t.type === "INTEREST");
    const badgeClass = getBadgeClass(t.type);
    const amountDisplay = isCredit
      ? `<span class="amount-plus">+${escapeHtml(t.formattedAmount)}</span>`
      : `<span class="amount-minus">-${escapeHtml(t.formattedAmount)}</span>`;

    const tr = document.createElement("tr");
    tr.innerHTML = `
      <td><strong>${escapeHtml(t.id)}</strong></td>
      <td style="color: var(--text-muted); font-size: 0.84rem;">${escapeHtml(t.timestamp)}</td>
      <td><span class="badge ${badgeClass}">${escapeHtml(t.label)}</span></td>
      <td>${amountDisplay}</td>
      <td style="font-weight: 700;">${escapeHtml(t.formattedBalanceAfter)}</td>
      <td style="color: var(--text-muted); max-width: 260px;">${escapeHtml(t.description)}</td>
      <td>
        <button class="btn btn-outline receipt-view-btn" style="padding: 5px 11px; font-size: 0.75rem;">
          🧾 Receipt
        </button>
      </td>
    `;
    tr.querySelector(".receipt-view-btn").addEventListener("click", () => viewTransactionReceipt(t));
    tbody.appendChild(tr);
  });
}

function getBadgeClass(type) {
  switch (type) {
    case "DEPOSIT": return "badge-deposit";
    case "WITHDRAWAL": return "badge-withdraw";
    case "TRANSFER_IN":
    case "TRANSFER_OUT": return "badge-transfer";
    case "INTEREST": return "badge-interest";
    default: return "badge-savings";
  }
}

// -------------------------------------------------------------
// DEPOSIT, WITHDRAW & TRANSFER
// -------------------------------------------------------------
function prepareDepositTab() {
  if (!currentAccount) return;
  document.getElementById("depAccountNo").value = currentAccount.accountNumber;
  document.getElementById("depAccountName").value = currentAccount.holderName;
  document.getElementById("depPrevCurrent").textContent = currentAccount.formattedBalance;
  calculateDepositPreview();
}

function calculateDepositPreview() {
  const current = currentAccount ? currentAccount.balance : 0;
  const input = parseFloat(document.getElementById("depAmount").value) || 0;
  document.getElementById("depPrevAmount").textContent = `+LKR ${input.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
  const total = current + input;
  document.getElementById("depPrevTotal").textContent = `LKR ${total.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
}

async function handleDepositSubmit(e) {
  e.preventDefault();
  const amount = parseFloat(document.getElementById("depAmount").value);
  const paymentMethod = document.getElementById("depPaymentMethod").value;
  const depositorName = document.getElementById("depDepositor").value.trim();
  const purpose = document.getElementById("depPurpose").value;
  const note = document.getElementById("depNote").value.trim();

  if (amount <= 0) return showToast("warning", "Invalid Amount", "Deposit amount must be positive.");

  const description = note ? `${purpose} - ${note}` : purpose;

  try {
    const res = await authFetch("/api/transactions/deposit", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        accountNumber: currentAccount.accountNumber,
        amount,
        description,
        depositorName,
        paymentMethod
      })
    });
    const data = await res.json();
    if (data.success) {
      document.getElementById("formDepositTab").reset();
      refreshAccountData();
      showReceiptModal(data.receipt);
      showToast("success", "Deposit Successful", `LKR ${amount.toLocaleString()} credited to your account.`);
    } else {
      showToast("error", "Deposit Failed", data.message);
    }
  } catch (err) {
    showToast("error", "Deposit Error", err.message);
  }
}

function prepareWithdrawTab() {
  if (!currentAccount) return;
  document.getElementById("withAccountNo").value = currentAccount.accountNumber;
  document.getElementById("withAvailableBal").value = currentAccount.formattedBalance;
  document.getElementById("withPrevCurrent").textContent = currentAccount.formattedBalance;
  calculateWithdrawPreview();
}

function calculateWithdrawPreview() {
  const current = currentAccount ? currentAccount.balance : 0;
  const input = parseFloat(document.getElementById("withAmount").value) || 0;
  document.getElementById("withPrevAmount").textContent = `-LKR ${input.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
  const total = current - input;
  document.getElementById("withPrevTotal").textContent = `LKR ${total.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;

  const warning = document.getElementById("withWarningMsg");
  if (currentAccount.type === "SAVINGS") {
    if (total < currentAccount.minBalance) {
      warning.classList.remove("hidden");
      warning.textContent = `⚠️ Cannot withdraw below minimum balance (LKR ${Number(currentAccount.minBalance).toLocaleString()})!`;
    } else {
      warning.classList.add("hidden");
    }
  } else if (currentAccount.type === "CHECKING") {
    if (total < -currentAccount.overdraftLimit) {
      warning.classList.remove("hidden");
      warning.textContent = `⚠️ Exceeds overdraft facility limit (Max overdraft: LKR ${Number(currentAccount.overdraftLimit).toLocaleString()})!`;
    } else {
      warning.classList.add("hidden");
    }
  }
}

async function handleWithdrawSubmit(e) {
  e.preventDefault();
  const amount = parseFloat(document.getElementById("withAmount").value);
  const channel = document.getElementById("withChannel").value;
  const reason = document.getElementById("withReason").value;
  const notes = document.getElementById("withNotes").value.trim();
  const pin = document.getElementById("withPin").value.trim();

  if (amount <= 0) return showToast("warning", "Invalid Amount", "Withdrawal amount must be positive.");
  if (pin.length !== 8 || isNaN(pin)) return showToast("warning", "PIN Required", "Enter your 8-digit Security PIN to authorize withdrawal.");

  const description = notes ? `${reason} - ${notes}` : reason;

  try {
    const res = await authFetch("/api/transactions/withdraw", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        accountNumber: currentAccount.accountNumber,
        amount,
        description,
        channel,
        pin
      })
    });
    const data = await res.json();
    if (data.success) {
      document.getElementById("formWithdrawTab").reset();
      refreshAccountData();
      showReceiptModal(data.receipt);
      showToast("success", "Withdrawal Approved", `LKR ${amount.toLocaleString()} processed securely.`);
    } else {
      showToast("error", "Withdrawal Declined", data.message);
    }
  } catch (err) {
    showToast("error", "Withdrawal Error", err.message);
  }
}

function prepareTransferTab() {
  if (!currentAccount) return;
  document.getElementById("transSenderInfo").value = `${currentAccount.holderName} (Acc #${currentAccount.accountNumber}) - Bal: ${currentAccount.formattedBalance}`;
  document.getElementById("transPrevCurrent").textContent = currentAccount.formattedBalance;
  document.getElementById("recipientLookupResult").textContent = "";
  verifiedBeneficiary = null;
  calculateTransferPreview();
}

function resetRecipientLookup() {
  verifiedBeneficiary = null;
  document.getElementById("recipientLookupResult").textContent = "";
}

function calculateTransferPreview() {
  const current = currentAccount ? currentAccount.balance : 0;
  const input = parseFloat(document.getElementById("transAmount").value) || 0;
  document.getElementById("transPrevAmount").textContent = `-LKR ${input.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
  const total = current - input;
  document.getElementById("transPrevTotal").textContent = `LKR ${total.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
}

async function verifyRecipientAccount() {
  const toAcc = document.getElementById("transRecipientAcc").value.trim();
  const resDiv = document.getElementById("recipientLookupResult");

  if (!toAcc) {
    resDiv.textContent = "Please enter an account number to verify.";
    resDiv.style.color = "var(--rose)";
    return null;
  }
  if (toAcc === currentAccount.accountNumber) {
    resDiv.textContent = "❌ Cannot transfer to your own account.";
    resDiv.style.color = "var(--rose)";
    return null;
  }

  try {
    const res = await authFetch(`/api/account/lookup?acc=${encodeURIComponent(toAcc)}`);
    const data = await res.json();
    if (data.success) {
      verifiedBeneficiary = data;
      resDiv.innerHTML = `✓ Verified Beneficiary: <strong style="color: var(--emerald);">${escapeHtml(data.holderName)}</strong> (${escapeHtml(data.type)} · ${escapeHtml(data.branch || "Main")})`;
      resDiv.style.color = "var(--emerald)";
      return data;
    } else {
      verifiedBeneficiary = null;
      resDiv.textContent = "❌ Account number not found.";
      resDiv.style.color = "var(--rose)";
      return null;
    }
  } catch (e) {
    resDiv.textContent = "Error checking account.";
    resDiv.style.color = "var(--rose)";
    return null;
  }
}

async function handleTransferSubmit(e) {
  e.preventDefault();
  const toAccount = document.getElementById("transRecipientAcc").value.trim();
  const amount = parseFloat(document.getElementById("transAmount").value);
  const category = document.getElementById("transCategory").value;
  const remarks = document.getElementById("transRemarks").value.trim();

  if (toAccount === currentAccount.accountNumber) return showToast("warning", "Invalid Recipient", "Cannot transfer to your own account.");
  if (amount <= 0) return showToast("warning", "Invalid Amount", "Transfer amount must be positive.");

  let beneficiary = verifiedBeneficiary;
  if (!beneficiary || beneficiary.accountNumber !== toAccount) {
    beneficiary = await verifyRecipientAccount();
  }
  if (!beneficiary) {
    return showToast("error", "Beneficiary Not Found", "Please verify a valid recipient account number.");
  }

  pendingTransfer = { toAccount, amount, category, remarks, beneficiaryName: beneficiary.holderName };

  document.getElementById("confirmTransAcc").textContent = toAccount;
  document.getElementById("confirmTransName").textContent = beneficiary.holderName;
  document.getElementById("confirmTransNote").textContent = remarks ? `${category} - ${remarks}` : category;
  document.getElementById("confirmTransAmount").textContent = `LKR ${amount.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
  document.getElementById("confirmTransPin").value = "";

  openModal("transferConfirmModal");
}

async function executeConfirmedTransfer(e) {
  e.preventDefault();
  if (!pendingTransfer) return;
  const pin = document.getElementById("confirmTransPin").value.trim();
  if (pin.length !== 8 || isNaN(pin)) {
    return showToast("warning", "PIN Required", "Enter your 8-digit Security PIN.");
  }

  try {
    const res = await authFetch("/api/transactions/transfer", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        fromAccount: currentAccount.accountNumber,
        toAccount: pendingTransfer.toAccount,
        amount: pendingTransfer.amount,
        category: pendingTransfer.category,
        remarks: pendingTransfer.remarks,
        pin
      })
    });
    const data = await res.json();
    if (data.success) {
      closeModal("transferConfirmModal");
      document.getElementById("formTransferTab").reset();
      document.getElementById("recipientLookupResult").textContent = "";
      pendingTransfer = null;
      verifiedBeneficiary = null;
      refreshAccountData();
      showReceiptModal(data.receipt);
      showToast("success", "Transfer Completed", "Funds transferred securely.");
    } else {
      showToast("error", "Transfer Declined", data.message);
    }
  } catch (err) {
    showToast("error", "Transfer Error", err.message);
  }
}

// -------------------------------------------------------------
// STATEMENT, PROFILE, RECEIPT & ADMIN
// -------------------------------------------------------------
async function loadStatementData() {
  if (!currentAccount) return;
  try {
    const res = await authFetch(`/api/reports/statement?acc=${currentAccount.accountNumber}`);
    const data = await res.json();
    if (!data.success) return;

    document.getElementById("stmtDate").textContent = data.reportDate;
    document.getElementById("stmtHolder").textContent = data.account.holderName;
    document.getElementById("stmtAcc").textContent = data.account.accountNumber;
    document.getElementById("stmtNic").textContent = data.account.nic || "N/A";
    document.getElementById("stmtBranch").textContent = data.account.branch || "Kurunegala Branch";
    document.getElementById("stmtType").textContent = data.account.typeDisplay;
    document.getElementById("stmtEmail").textContent = data.account.email || "N/A";
    document.getElementById("stmtPhone").textContent = data.account.phone || "N/A";
    document.getElementById("stmtAddress").textContent = data.account.address || "N/A";

    document.getElementById("stmtBal").textContent = `LKR ${data.summary.currentBalance.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
    document.getElementById("stmtCredits").textContent = `+LKR ${data.summary.totalCredits.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
    document.getElementById("stmtDebits").textContent = `-LKR ${data.summary.totalDebits.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;

    const net = data.summary.netCashFlow;
    const sign = net >= 0 ? "+" : "";
    document.getElementById("stmtNet").textContent = `${sign}LKR ${net.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
    document.getElementById("stmtNet").style.color = net >= 0 ? "#16a34a" : "#dc2626";

    const tbody = document.getElementById("stmtTableBody");
    tbody.innerHTML = "";
    data.transactions.forEach(t => {
      const isCredit = (t.type === "DEPOSIT" || t.type === "TRANSFER_IN" || t.type === "INTEREST");
      const amtDisplay = isCredit
        ? `<span class="amount-plus">+${escapeHtml(t.formattedAmount)}</span>`
        : `<span class="amount-minus">-${escapeHtml(t.formattedAmount)}</span>`;

      const tr = document.createElement("tr");
      tr.innerHTML = `
        <td><strong>${escapeHtml(t.id)}</strong></td>
        <td>${escapeHtml(t.timestamp)}</td>
        <td><span class="badge ${getBadgeClass(t.type)}">${escapeHtml(t.label)}</span></td>
        <td>${amtDisplay}</td>
        <td style="font-weight: 600;">${escapeHtml(t.formattedBalanceAfter)}</td>
        <td>${escapeHtml(t.description)}</td>
      `;
      tbody.appendChild(tr);
    });
  } catch (err) {
    console.error("Error loading statement:", err);
  }
}

function prepareProfileTab() {
  if (!currentAccount) return;
  document.getElementById("profAccNo").value = currentAccount.accountNumber;
  document.getElementById("profNic").value = currentAccount.nic || "N/A";
  document.getElementById("profHolderName").value = currentAccount.holderName;
  document.getElementById("profEmail").value = currentAccount.email || "";
  document.getElementById("profPhone").value = currentAccount.phone || "";
  document.getElementById("profAddress").value = currentAccount.address || "";

  const encEl = document.getElementById("secEncryptionAlgo");
  if (encEl) {
    encEl.textContent = `${currentAccount.encryption || "PBKDF2-HMAC-SHA256"} (Salted)`;
  }
}

async function handleProfileUpdate(e) {
  e.preventDefault();
  const email = document.getElementById("profEmail").value.trim();
  const phone = document.getElementById("profPhone").value.trim();
  const address = document.getElementById("profAddress").value.trim();

  try {
    const res = await authFetch("/api/account/update-profile", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        accountNumber: currentAccount.accountNumber,
        email, phone, address
      })
    });
    const data = await res.json();
    if (data.success) {
      currentAccount = data.account;
      localStorage.setItem("iuw_bank_account", JSON.stringify(currentAccount));
      populateDashboard();
      showToast("success", "Profile Saved", "Contact information updated and encrypted on disk.");
    } else {
      showToast("error", "Update Failed", data.message);
    }
  } catch (err) {
    showToast("error", "Profile Update Error", err.message);
  }
}

async function handlePinChange(e) {
  e.preventDefault();
  const oldPin = document.getElementById("profOldPin").value.trim();
  const newPin = document.getElementById("profNewPin").value.trim();
  const confirmPin = document.getElementById("profConfirmPin").value.trim();

  if (newPin.length !== 8 || isNaN(newPin)) {
    return showToast("warning", "Invalid PIN", "New PIN must be exactly 8 numeric digits.");
  }
  if (newPin !== confirmPin) {
    return showToast("warning", "Mismatch", "New PIN and confirmation do not match.");
  }

  try {
    const res = await authFetch("/api/account/change-pin", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        accountNumber: currentAccount.accountNumber,
        oldPin, newPin
      })
    });
    const data = await res.json();
    if (data.success) {
      document.getElementById("formPinChange").reset();
      evaluatePinStrengthUI("profNewPin", "profStrengthFill", "profStrengthLabel");
      showToast("success", "PIN Updated", data.message);
    } else {
      showToast("error", "PIN Change Failed", data.message);
    }
  } catch (err) {
    showToast("error", "PIN Error", err.message);
  }
}

function showReceiptModal(receipt) {
  document.getElementById("receiptAmount").textContent = receipt.formattedAmount || `LKR ${Number(receipt.amount).toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
  document.getElementById("receiptTxnId").textContent = receipt.txnId || receipt.id;
  document.getElementById("receiptTimestamp").textContent = receipt.timestamp;
  document.getElementById("receiptType").textContent = receipt.type || receipt.label;
  document.getElementById("receiptDescription").textContent = receipt.description;
  document.getElementById("receiptBalanceAfter").textContent = receipt.formattedBalanceAfter || `LKR ${Number(receipt.balanceAfter).toLocaleString("en-US", { minimumFractionDigits: 2 })}`;

  const senderRow = document.getElementById("receiptSenderRow");
  const recipientRow = document.getElementById("receiptRecipientRow");

  if (receipt.type === "TRANSFER_OUT" || receipt.type === "TRANSFER IN") {
    senderRow.classList.remove("hidden");
    recipientRow.classList.remove("hidden");
    document.getElementById("receiptSender").textContent = `${receipt.senderName || currentAccount.holderName} (Acc #${receipt.senderAcc || currentAccount.accountNumber})`;
    document.getElementById("receiptRecipient").textContent = `${receipt.recipientName || "Beneficiary"} (Acc #${receipt.recipientAcc || "-"})`;
  } else {
    senderRow.classList.remove("hidden");
    recipientRow.classList.add("hidden");
    document.getElementById("receiptSender").textContent = `${currentAccount.holderName} (Acc #${currentAccount.accountNumber})`;
  }

  openModal("receiptModal");
}

function viewTransactionReceipt(t) {
  showReceiptModal({
    txnId: t.id,
    amount: t.amount,
    formattedAmount: t.formattedAmount,
    balanceAfter: t.balanceAfter,
    formattedBalanceAfter: t.formattedBalanceAfter,
    timestamp: t.timestamp,
    type: t.label,
    description: t.description,
    senderAcc: currentAccount.accountNumber,
    senderName: currentAccount.holderName
  });
}

function openAdminAuthModal() {
  document.getElementById("adminPasscodeInput").value = "";
  openModal("adminAuthModal");
}

async function submitAdminAuth(e) {
  e.preventDefault();
  adminPasscodeCache = document.getElementById("adminPasscodeInput").value.trim();
  const ok = await openAdminModal();
  if (ok) closeModal("adminAuthModal");
}

async function openAdminModal() {
  try {
    const res = await fetch("/api/admin/overview", {
      headers: { "X-Admin-Passcode": adminPasscodeCache }
    });
    const data = await res.json();
    if (data.success) {
      document.getElementById("adminTotalReserves").textContent = `LKR ${data.totalReserves.toLocaleString("en-US", { minimumFractionDigits: 2 })}`;
      const tbody = document.getElementById("adminTableBody");
      tbody.innerHTML = "";
      data.accounts.forEach(a => {
        const tr = document.createElement("tr");
        tr.innerHTML = `
          <td><strong>${escapeHtml(a.accountNumber)}</strong></td>
          <td>${escapeHtml(a.holderName)}</td>
          <td><span class="badge ${a.type === "SAVINGS" ? "badge-savings" : "badge-checking"}">${escapeHtml(a.type)}</span></td>
          <td style="font-weight: 700;">${escapeHtml(a.formattedBalance)}</td>
          <td>${escapeHtml(a.nic || "N/A")}</td>
          <td>${escapeHtml(a.branch || "Colombo Main")}</td>
        `;
        tbody.appendChild(tr);
      });
      openModal("adminModal");
      return true;
    } else {
      showToast("error", "Access Denied", data.message || "Invalid Admin Passcode.");
      return false;
    }
  } catch (e) {
    showToast("error", "Admin Error", e.message);
    return false;
  }
}

async function applyInterestAdmin() {
  try {
    const res = await fetch("/api/admin/apply-interest", {
      method: "POST",
      headers: { "X-Admin-Passcode": adminPasscodeCache }
    });
    const data = await res.json();
    if (data.success) {
      showToast("success", "Interest Credited", data.message);
      openAdminModal();
      if (currentAccount) refreshAccountData();
    } else {
      showToast("error", "Failed", data.message);
    }
  } catch (e) {
    showToast("error", "Error", e.message);
  }
}

function openModal(id) {
  document.getElementById(id).classList.remove("hidden");
}

function closeModal(id) {
  document.getElementById(id).classList.add("hidden");
}

function printElement(elementId) {
  window.print();
}
