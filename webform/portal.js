// Portal: /v/{orgId}
// Reads only the signed-in account's own pages (orgs/{org}/volunteerPortal, guestPortal and
// temporaryGuestPortal under its uid); every change goes through a request document that a
// NoctuList device validates and applies. The temporary group page is read-only.
import { deleteApp, initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  EmailAuthProvider,
  GoogleAuthProvider,
  browserLocalPersistence,
  browserPopupRedirectResolver,
  browserSessionPersistence,
  connectAuthEmulator,
  inMemoryPersistence,
  initializeAuth,
  onAuthStateChanged,
  reauthenticateWithCredential,
  sendEmailVerification,
  sendPasswordResetEmail,
  setPersistence,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
  updatePassword,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  collection,
  connectFirestoreEmulator,
  doc,
  getDoc,
  getFirestore,
  onSnapshot,
  serverTimestamp,
  setDoc,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import {
  connectStorageEmulator,
  getDownloadURL,
  getStorage,
  ref as storageRef,
  uploadBytes,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-storage.js";
import { EMULATOR_PORTS, isLocalDev, loadConfig, parseOrgPath } from "./firebase-env.js?v=portal-2";
import { applyStaticI18n, authLang, bindLanguageSelect, currentLang, locale, t } from "./portal-i18n.js?v=benefits-1";
import {
  canSend,
  certificateNotice,
  defaultPeriod,
  defaultSelection,
  groupTypes,
  needsFullName,
  periodValid,
  profileFields,
  refusalNote,
  requestFields,
  typesInPeriod,
} from "./portal-certificate.js?v=review-1";
import { armSecret, openStylePicker } from "./portal-styles.js?v=nst-3";
import { darkBehind, richDocTree } from "./portal-richdoc.js?v=benefits-1";
import { cachedQrEntries, clearQr, closeQrDialog, isStaleFor, missingIsFinal, openQrDialog, readCachedQr, storeQr } from "./portal-qr.js?v=guest-8";
import {
  EMAIL_RE,
  GENDERS,
  authErrorKey,
  chooseProfile,
  guestListCounts,
  guestListGroups,
  guestListAddEdits,
  guestListOnly,
  guestListReviewEdit,
  coverOn,
  coveredDayKeys,
  dayKeyLabel,
  dayKeyMonthGrid,
  firstGuestListDay,
  guestListDayChoosable,
  guestListDayListed,
  guestListDayNext,
  guestListDayMode,
  stepGuestListDay,
  MAX_REVIEW_PEOPLE,
  reviewSummary,
  splitShifts,
  inviteRemaining,
  MAX_GUEST_NOTES,
  profilesLayout,
  qrDialogClosesFor,
  visibleLists,
  claimCanAsk,
  claimReloadKey,
  claimRetryDelays,
  cleanName,
  claimWithPages,
  cleanPhone,
  clear,
  el,
  icon,
  isStalePending,
  isWaiting,
  millisOf,
  passwordProblem,
  profileKinds,
  profileStoreKey,
  profilesSettled,
  toJpeg,
} from "./portal-common.js?v=review-1";

const $ = (id) => document.getElementById(id);
const VIEWS = ["view-loading", "view-disabled", "view-signin", "view-reset", "view-verify", "view-pending", "view-google", "view-dash", "view-offline"];
const REMEMBER_KEY = "nl-portal-remember";
const LAST_ORG_KEY = "nl-portal-org";
const IDLE_LIMIT_MS = 30 * 60 * 1000;
const DELAYS_MIN = { PROFILE: 1, QR_EMAIL: 10, GUEST_PROFILE: 1, GUEST_QR_EMAIL: 10, CLAIM: 1, GOOGLE_LINK: 1, GOOGLE_UNLINK: 1, TEMP_GUEST_NAME: 1, CERTIFICATE_EMAIL: 10 };
const REQUEST_TYPES = ["PROFILE", "QR_EMAIL", "GUEST_PROFILE", "GUEST_QR_EMAIL", "CLAIM", "GOOGLE_LINK", "GOOGLE_UNLINK", "TEMP_GUEST_NAME", "CERTIFICATE_EMAIL"];
/** The only request an unverified session of a list account may send (rules v18). */
const UNVERIFIED_REQUEST_TYPES = ["TEMP_GUEST_NAME"];
/** The published page and QR document of each profile an account may have. */
const PAGES = {
  volunteer: { page: "volunteerPortal", qr: "volunteerPortalQr" },
  guest: { page: "guestPortal", qr: "guestPortalQr" },
  temporary: { page: "temporaryGuestPortal", qr: "temporaryGuestPortalQr" },
};
const PROFILE_LABELS = { volunteer: "profileVolunteer", guest: "profileGuest", temporary: "profileTemporary" };
/** A device takes over a claim the Functions left alone after 2 minutes; past this the page stops waiting. */
const LINK_WAIT_MS = 3 * 60_000;
/** Messages for the answers to a Google claim (portalGoogleClaims). */
const ADMIN_MATCH_KEYS = { NO_MATCH: "googleNoMatch", DOMAIN: "googleDomain" };
const LINK_CODE_KEYS = { CODE: "googleCode", TAKEN: "googleTaken", ALREADY_LINKED: "googleAlreadyLinked", DOMAIN: "googleDomain" };
/** Without any answer from Firestore for this long, a QR stored on the device is shown alone. */
const OFFLINE_FALLBACK_MS = 4000;

let path = null;
let firebaseConfig = null;
let auth = null;
let db = null;
let storage = null;
let branding = null;
let user = null;
/** Portal account the page reads and writes for: the signed-in uid, or the volunteer a Google account is linked to. */
let portalUid = "";
/** Each profile read for this session: `{ state: "loading" | "present" | "absent" | "denied", data, updatedAt }`. */
let pages = {};
/** QR documents by profile: `{ payload, name }`, or `{ items }` for the temporary groups. */
let qrDocs = {};
/** Profile on screen ("volunteer", "guest" or "temporary"), null until one is shown. */
let activeKind = null;
/** Payload of the volunteer or guest page on screen, null for the groups page. */
let projection = null;
let qrDoc = null;
let projectionUpdatedAt = 0;
let photoUrl = "";
let photoVersionLoaded = "";
let requests = {};
let unsubscribers = [];
let offlineTimer = null;
let idleTimer = null;
/** Google section of "My account": the node, the message of the last link attempt, a link in progress. */
let googleBox = null;
let googleMsg = null;
let linking = false;
/** Set when a Google session removes its own link: the page then loses access on purpose. */
let unlinkSent = false;

// ---------- Views ----------

function showView(id) {
  VIEWS.forEach((v) => $(v).classList.toggle("hidden", v !== id));
  document.body.classList.toggle("dash-open", id === "view-dash");
}

/** Reduced screen with only the QR codes stored on this device, one button each. */
function showOffline() {
  renderOffline();
  showView("view-offline");
}

function renderOffline() {
  const box = $("offline-list");
  clear(box);
  const entries = path ? cachedQrEntries(readCachedQr(path.orgId)) : [];
  const own = entries.filter((e) => e.kind !== "temporary");
  entries.forEach((entry) => {
    // Your own code alone is "My QR"; otherwise each button says whose it is.
    const label = entry.kind === "temporary" ? entry.name || t("qrShort")
      : own.length === 1 ? t("myQr") : t(PROFILE_LABELS[entry.kind]);
    box.append(el("button", {
      type: "button",
      class: "primary full qr-open",
      onclick: () => openQrDialog({ payload: entry.payload, name: entry.name, association: entry.association }),
    }, icon("qr", 18), el("span", { text: label })));
  });
}

/** Offline screen shown at boot: the page never started Firebase, so it reloads once the network is back. */
function showOfflineUntilOnline() {
  showOffline();
  window.addEventListener("online", () => location.reload(), { once: true });
}

/** The worker serves the page without network. Off on the emulator unless ?sw=1 is in the URL. */
function registerWorker() {
  if (!("serviceWorker" in navigator)) return;
  if (isLocalDev() && new URLSearchParams(location.search).get("sw") !== "1") {
    // A worker left by an earlier ?sw=1 run would keep serving old local files.
    navigator.serviceWorker.getRegistrations()
      .then((list) => list.forEach((reg) => reg.unregister()))
      .catch(() => {});
    return;
  }
  navigator.serviceWorker.register("/portal-sw.js", { scope: "/v/" }).catch(() => {});
}

// ---------- Motion (spec 2026-12-20): short, springy, and off when the device asks for less ----------

const REDUCED_MOTION = window.matchMedia("(prefers-reduced-motion: reduce)");

/** Shakes a block side to side, like a refused password. */
function shake(node) {
  if (!node || REDUCED_MOTION.matches) return;
  node.classList.remove("shake");
  void node.offsetWidth;
  node.classList.add("shake");
  node.addEventListener("animationend", () => node.classList.remove("shake"), { once: true });
}

/** Last value shown for each animated number, so a re-render only animates what changed. */
const shownNumbers = new Map();

/** Counts a number up (or down) to its new value; the first time from zero. */
function countTo(node, key, value, format) {
  const to = Number(value) || 0;
  const from = shownNumbers.has(key) ? shownNumbers.get(key) : 0;
  shownNumbers.set(key, to);
  node.textContent = format(to);
  if (from === to || REDUCED_MOTION.matches) return;
  const start = performance.now();
  const duration = Math.min(1100, 520 + Math.abs(to - from) * 6);
  node.textContent = format(from);
  const step = (now) => {
    const k = Math.min(1, (now - start) / duration);
    const eased = 1 - Math.pow(1 - k, 4);
    node.textContent = format(k >= 1 ? to : from + (to - from) * eased);
    if (k < 1 && node.isConnected) requestAnimationFrame(step);
  };
  requestAnimationFrame(step);
}

/** Closes a window with its exit animation; the dialog's own close event still fires. */
function closeAnimated(dialog) {
  if (!dialog?.open || dialog.classList.contains("closing")) return;
  if (REDUCED_MOTION.matches) return dialog.close();
  dialog.classList.add("closing");
  setTimeout(() => {
    dialog.classList.remove("closing");
    if (dialog.open) dialog.close();
  }, 190);
}

// Escape closes every window with the same exit animation.
document.addEventListener("cancel", (event) => {
  const dialog = event.target;
  if (dialog instanceof HTMLDialogElement && dialog.classList.contains("sheet")) {
    event.preventDefault();
    closeAnimated(dialog);
  }
}, true);

/** Amount and currency apart, so the number can be large and the currency quiet. */
function moneyParts(amount, currency) {
  const value = Number(amount) || 0;
  try {
    const parts = new Intl.NumberFormat(locale(), { style: "currency", currency: currency || "CHF" }).formatToParts(value);
    const cur = parts.find((part) => part.type === "currency")?.value || "";
    const num = parts.filter((part) => part.type !== "currency" && part.type !== "literal").map((part) => part.value).join("");
    return { num, cur };
  } catch {
    return { num: value.toFixed(2), cur: currency || "" };
  }
}

function setError(id, key, vars) {
  const node = $(id);
  if (!key) {
    node.textContent = "";
    node.classList.add("hidden");
    return;
  }
  node.textContent = t(key, vars);
  node.classList.remove("hidden");
}

// ---------- Formatting ----------

/** A venue as people read it: the technical "BOTH" (every venue) reads "All venues". */
function venueText(v) {
  const s = String(v || "").trim();
  return s.toLowerCase() === "both" ? t("allVenues") : s;
}

function fmtDate(millis, opts = { day: "2-digit", month: "2-digit", year: "numeric" }) {
  if (!millis) return "-";
  return new Intl.DateTimeFormat(locale(), opts).format(new Date(Number(millis)));
}

function fmtIsoDate(iso) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso || "")) return iso || "-";
  const [y, m, d] = iso.split("-").map(Number);
  return new Intl.DateTimeFormat(locale(), { day: "2-digit", month: "long", year: "numeric" })
    .format(new Date(Date.UTC(y, m - 1, d, 12)));
}

function fmtMoney(amount, currency, signed = false) {
  const value = Number(amount) || 0;
  let text;
  try {
    text = new Intl.NumberFormat(locale(), { style: "currency", currency: currency || "CHF" }).format(Math.abs(value));
  } catch {
    text = `${Math.abs(value).toFixed(2)} ${currency || ""}`.trim();
  }
  if (!signed) return value < 0 ? `−${text}` : text;
  return `${value < 0 ? "−" : "+"}${text}`;
}

function ago(millis) {
  const diff = Math.max(0, Date.now() - Number(millis || 0));
  const min = Math.floor(diff / 60000);
  if (min < 1) return t("justNow");
  if (min < 60) return t("minutesAgo", { n: min });
  const h = Math.floor(min / 60);
  if (h < 48) return t("hoursAgo", { n: h });
  return t("daysAgo", { n: Math.floor(h / 24) });
}

// ---------- Branding ----------

async function loadBranding() {
  try {
    const snap = await getDoc(doc(db, "orgs", path.orgId, "portalBranding", "default"));
    branding = snap.exists() ? snap.data() : {};
    return true;
  } catch (error) {
    // Firestore rules refuse everything here while the institution has the portal turned off.
    console.warn("portal branding unavailable", error?.code);
    // "unavailable": no network, not a refusal.
    return String(error?.code).includes("unavailable") ? null : false;
  }
}

function renderBranding() {
  const brand = $("brand");
  clear(brand);
  const name = String(branding?.associationName || "").trim();
  const logo = String(branding?.logoDataUri || "");
  const safeLogo = /^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(logo) ? logo : "";
  if (safeLogo) brand.append(el("img", { src: safeLogo, alt: "" }));
  if (name) brand.append(el("span", { text: name }));
  $("google-signin").classList.toggle("hidden", branding?.googleLogin !== true);
  document.title = name ? `${t("portalTitle")} · ${name}` : t("portalTitle");
}

// ---------- Auth flows ----------

async function onSignIn(event) {
  event.preventDefault();
  setError("signin-error");
  $("signin-notice").classList.add("hidden");
  const email = $("signin-email").value.trim().toLowerCase();
  const password = $("signin-password").value;
  if (!EMAIL_RE.test(email)) {
    shake($("signin-fields"));
    return setError("signin-error", "errEmail");
  }
  if (!password) {
    shake($("signin-fields"));
    return setError("signin-error", "errSignIn");
  }
  const remember = $("remember").checked;
  const btn = $("signin-btn");
  btn.disabled = true;
  btn.classList.add("busy");
  try {
    localStorage.setItem(REMEMBER_KEY, remember ? "1" : "0");
    await setPersistence(auth, remember ? browserLocalPersistence : browserSessionPersistence);
    await signInWithEmailAndPassword(auth, email, password);
    $("signin-password").value = "";
  } catch (error) {
    const key = authErrorKey(error);
    // An association address belongs on the Google button, not in this form.
    setError("signin-error", key === "errSignIn" && branding?.googleLogin === true ? "errSignInGoogle" : key);
    shake($("signin-fields"));
  } finally {
    btn.disabled = false;
    btn.classList.remove("busy");
  }
}

async function onReset(event) {
  event.preventDefault();
  setError("reset-error");
  $("reset-done").classList.add("hidden");
  const email = $("reset-email").value.trim().toLowerCase();
  if (!EMAIL_RE.test(email)) return setError("reset-error", "errEmail");
  const btn = $("reset-btn");
  btn.disabled = true;
  try {
    await sendPasswordResetEmail(auth, email, { url: location.href.split("#")[0] });
  } catch (error) {
    // Never reveal whether an account exists: only real failures are shown.
    const key = authErrorKey(error);
    if (key === "errNetwork" || key === "errTooMany") {
      setError("reset-error", key);
      btn.disabled = false;
      return;
    }
  }
  $("reset-done").classList.remove("hidden");
  btn.disabled = false;
}

// ---------- Google ----------

function googleProvider() {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  return provider;
}

/** Sign-in method of the current user's ID token, read in onUser: true for a Google session. */
let googleSession = false;

/**
 * A Google session as the rules see it (`firebase.sign_in_provider` of the ID token), not from
 * providerData: an account can hold both a password and Google.
 */
function isGoogleUser(u) {
  return Boolean(u) && u === user && googleSession;
}

async function readGoogleSession(u) {
  try {
    return (await u.getIdTokenResult()).signInProvider === "google.com";
  } catch {
    // No token yet (offline): fall back to the providers of the account.
    const providers = (u?.providerData || []).map((p) => p.providerId);
    return providers.includes("google.com") && !providers.includes("password");
  }
}

/** Closing the popup or opening a second one is not an error worth showing. */
function popupDismissed(error) {
  const code = String(error?.code || "");
  return code.includes("popup-closed-by-user") || code.includes("cancelled-popup-request");
}

/**
 * Message for a failed Google sign-in or link, never the e-mail/password one: `[key, vars]`.
 * Unknown failures show the Firebase code so the association can tell what to fix.
 */
function googleError(error) {
  const code = String(error?.code || "");
  if (code.includes("popup-blocked")) return ["googlePopupBlocked"];
  if (code.includes("account-exists-with-different-credential")) return ["googleAccountExists"];
  if (code.includes("unauthorized-domain")) return ["googleUnauthorizedDomain"];
  if (code.includes("operation-not-allowed")) return ["googleNotEnabled"];
  if (code.includes("network-request-failed")) return ["errNetwork"];
  if (code.includes("too-many-requests")) return ["errTooMany"];
  return ["googleSignInFailed", { code: code.replace(/^auth\//, "") || "unknown" }];
}

async function onGoogleSignIn() {
  setError("signin-error");
  $("signin-notice").classList.add("hidden");
  const btn = $("google-btn");
  btn.disabled = true;
  try {
    // No await before the popup: browsers only allow it right after the click.
    // The persistence follows the "stay signed in" box as soon as it changes.
    await signInWithPopup(auth, googleProvider());
  } catch (error) {
    if (!popupDismissed(error)) {
      // The message names the real cause (wrong OAuth client, audience, secret): keep it for the association.
      console.warn("google sign-in failed", error?.code, error?.message, error?.customData?._serverResponse || "");
      setError("signin-error", ...googleError(error));
    }
  } finally {
    btn.disabled = false;
  }
}

/** The volunteer portal uid a Google account is linked to, or "" when there is no usable link. */
async function googleAliasTarget(googleUid) {
  try {
    const snap = await getDoc(doc(db, "orgs", path.orgId, "portalGoogleAccounts", googleUid));
    const target = snap.exists() ? String(snap.data().volunteerUid || "") : "";
    return /^[A-Za-z0-9_-]{1,128}$/.test(target) ? target : "";
  } catch (error) {
    console.warn("google link unavailable", error?.code);
    return "";
  }
}

async function openGoogleSession(current) {
  showView("view-google");
  renderGoogleWait();
  const target = await googleAliasTarget(current.uid);
  if (user !== current) return;
  if (target) {
    portalUid = target;
    return watchProfiles(profileKinds({ google: true }));
  }
  await requestAdminMatch(current);
}

function renderGoogleWait() {
  if (user?.email) $("google-wait-body").textContent = t("googleWaitBody", { email: user.email });
}

/** Not linked yet: ask the team to match this address with the one an admin entered on a volunteer. */
async function requestAdminMatch(current) {
  const ref = doc(db, "orgs", path.orgId, "portalGoogleClaims", current.uid);
  let previous = null;
  try {
    const snap = await getDoc(ref);
    previous = snap.exists() ? snap.data() : null;
  } catch (error) {
    console.warn("google claim unreadable", error?.code);
  }
  if (user !== current) return;
  if (!(previous?.type === "ADMIN_MATCH" && isWaiting(previous))) {
    try {
      await setDoc(ref, { type: "ADMIN_MATCH", status: "PENDING", requestedAt: serverTimestamp(), email: current.email });
    } catch (error) {
      console.warn("google claim refused", error?.code);
      if (user !== current) return;
      // The rules refuse a new claim within a minute of the last one, and any claim from an
      // address outside the association's domains.
      const recent = previous && Date.now() - millisOf(previous.requestedAt) < 60_000;
      if (recent && previous.status === "REJECTED" && previous.type === "ADMIN_MATCH") {
        return doSignOut(ADMIN_MATCH_KEYS[previous.reason] || "googleFailed");
      }
      const denied = String(error?.code).includes("permission-denied");
      return doSignOut(denied && !recent ? "googleDomain" : "googleFailed");
    }
  }
  if (user !== current) return;
  // Nobody answered (no device online, Functions down): stop waiting rather than spin forever.
  const timer = setTimeout(() => {
    if (user === current && !portalUid) doSignOut("googleSlow");
  }, LINK_WAIT_MS);
  unsubscribers.push(() => clearTimeout(timer));
  unsubscribers.push(onSnapshot(ref, async (snap) => {
    const claim = snap.exists() ? snap.data() : null;
    if (!claim || snap.metadata.hasPendingWrites || user !== current || portalUid) return;
    if (claim.status === "REJECTED") {
      doSignOut(ADMIN_MATCH_KEYS[claim.reason] || "googleFailed");
    } else if (claim.status === "DONE") {
      const target = await googleAliasTarget(current.uid);
      if (user !== current || portalUid) return;
      if (!target) return doSignOut("googleFailed");
      stopListeners();
      portalUid = target;
      watchProfiles(profileKinds({ google: true }));
    }
  }, (error) => {
    console.warn("google claim unavailable", error?.code);
    if (user === current && !portalUid) doSignOut("googleFailed");
  }));
}

/** URL-safe one-time code: 32 random bytes in base64url (43 characters). */
function randomCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

/**
 * A separate Firebase app for the Google account being linked, so the portal session stays as it is.
 * Made when the "Link" button is shown, so the click only has to open the popup: Safari and iOS
 * block a popup that waits on the sign-in frame first (Firebase prepares it as soon as Auth starts
 * on those browsers).
 */
let linkSession = null;

function prepareLinkSession() {
  if (!linkSession) linkSession = linkInstance();
  return linkSession;
}

/** Signs the second instance out and deletes it; a link waiting for its answer stops quietly. */
async function disposeLinkSession() {
  const session = linkSession;
  linkSession = null;
  if (!session) return;
  session.aborted = true;
  session.stopWaiting?.();
  await signOut(session.auth).catch(() => {});
  await deleteApp(session.app).catch(() => {});
}

function linkInstance() {
  const app = initializeApp(firebaseConfig, `google-link-${Date.now()}`);
  const linkAuth = initializeAuth(app, { persistence: inMemoryPersistence, popupRedirectResolver: browserPopupRedirectResolver });
  const linkDb = getFirestore(app);
  if (isLocalDev()) {
    connectAuthEmulator(linkAuth, `http://${location.hostname}:${EMULATOR_PORTS.auth}`, { disableWarnings: true });
    connectFirestoreEmulator(linkDb, location.hostname, EMULATOR_PORTS.firestore);
  }
  linkAuth.languageCode = authLang();
  return { app, auth: linkAuth, db: linkDb, aborted: false, stopWaiting: null };
}

/** Resolves with the answered claim, or null when nobody answered in time or the wait was stopped. */
function waitForClaim(session, ref) {
  return new Promise((resolve, reject) => {
    let unsubscribe = () => {};
    const timer = setTimeout(() => {
      unsubscribe();
      resolve(null);
    }, LINK_WAIT_MS);
    session.stopWaiting = () => {
      clearTimeout(timer);
      unsubscribe();
      resolve(null);
    };
    unsubscribe = onSnapshot(ref, (snap) => {
      const claim = snap.exists() ? snap.data() : null;
      if (!claim || snap.metadata.hasPendingWrites || !["DONE", "REJECTED"].includes(claim.status)) return;
      clearTimeout(timer);
      unsubscribe();
      resolve(claim);
    }, (error) => {
      clearTimeout(timer);
      reject(error);
    });
  });
}

/** Password session: link an association Google account with a one-time code (GOOGLE_LINK + LINK_CODE). */
async function onLinkClick() {
  if (linking) return;
  // A GOOGLE_LINK request stays pending until a claim uses its code: only the rules' 1-minute
  // throttle stops a new attempt.
  if (requestCooldownMinutes("GOOGLE_LINK") > 0) {
    googleMsg = { cls: "notice", key: "googleWait" };
    return renderGoogleBox();
  }
  const second = prepareLinkSession();
  const code = randomCode();
  // The popup opens first, while the click still allows it; the request only has to exist
  // before the claim that carries the code.
  const attempt = Promise.allSettled([
    signInWithPopup(second.auth, googleProvider()),
    sha256Hex(code).then((codeHash) => sendRequest("GOOGLE_LINK", { codeHash })),
  ]);
  linking = true;
  googleMsg = { cls: "notice", key: "googleLinking" };
  renderGoogleBox();
  try {
    const [popup, sent] = await attempt;
    if (second.aborted) return;
    if (popup.status === "rejected") throw popup.reason;
    if (sent.status === "rejected") throw sent.reason;
    const google = popup.value.user;
    const ref = doc(second.db, "orgs", path.orgId, "portalGoogleClaims", google.uid);
    try {
      await setDoc(ref, { type: "LINK_CODE", status: "PENDING", requestedAt: serverTimestamp(), email: google.email, code });
    } catch (error) {
      console.warn("google link claim refused", error?.code);
      if (second.aborted) return;
      const previous = await getDoc(ref).then((s) => (s.exists() ? s.data() : null)).catch(() => null);
      const recent = previous && Date.now() - millisOf(previous.requestedAt) < 60_000;
      googleMsg = { cls: "error", key: recent ? "googleWait" : "googleDomain" };
      return;
    }
    let answer;
    try {
      answer = await waitForClaim(second, ref);
    } catch (error) {
      console.warn("google link claim unavailable", error?.code);
      if (!second.aborted) googleMsg = { cls: "error", key: "googleFailed" };
      return;
    }
    if (second.aborted) return;
    if (!answer) googleMsg = { cls: "notice", key: "googleLinkLater" };
    else if (answer.status === "DONE") googleMsg = { cls: "success", key: "googleLinkDone" };
    else googleMsg = { cls: "error", key: LINK_CODE_KEYS[answer.reason] || "googleFailed" };
  } catch (error) {
    if (second.aborted) return;
    if (popupDismissed(error)) {
      googleMsg = null;
    } else {
      console.warn("google link failed", error?.code);
      const [key, vars] = String(error?.code).includes("permission-denied") ? ["googleWait"] : googleError(error);
      googleMsg = { cls: "error", key, vars };
    }
  } finally {
    // One instance per attempt: a new one is prepared when the button is shown again.
    if (linkSession === second) await disposeLinkSession();
    linking = false;
    renderGoogleBox();
  }
}

async function onUnlinkClick() {
  if (isWaiting(requests.GOOGLE_UNLINK) || requestCooldownMinutes("GOOGLE_UNLINK") > 0) {
    googleMsg = { cls: "notice", key: "googleWait" };
    return renderGoogleBox();
  }
  googleMsg = null;
  // A Google session loses its access once the link is gone: say why instead of "turned off".
  if (isGoogleUser(user)) unlinkSent = true;
  try {
    await sendRequest("GOOGLE_UNLINK");
  } catch (error) {
    console.warn("google unlink failed", error?.code);
    unlinkSent = false;
    googleMsg = { cls: "error", key: String(error?.code).includes("permission-denied") ? "googleWait" : "errGeneric" };
  }
  renderGoogleBox();
}

/** "My account": link an association Google account, or remove the one the volunteer linked. */
function renderGoogleBox() {
  const box = googleBox;
  if (!box || !box.isConnected) return;
  clear(box);
  const p = projection || {};
  const email = String(p.googleEmail || "").trim();
  // Empty text node when there is nothing to say: Node.append would print "null".
  const say = () => (googleMsg ? el("p", { class: googleMsg.cls, role: "status", text: t(googleMsg.key, googleMsg.vars) }) : "");
  if (email && p.googleLinkedBy === "VOLUNTEER") {
    const unlink = requests.GOOGLE_UNLINK;
    const waiting = isWaiting(unlink);
    const btn = el("button", { type: "button", class: "ghost", onclick: onUnlinkClick, text: t("googleUnlink") });
    btn.disabled = waiting;
    box.append(
      el("h3", { text: t("googleSection") }),
      el("p", { class: "hint", text: t("googleLinked", { email }) }));
    if (waiting) {
      box.append(el("p", { class: "notice", text: t("googleUnlinkPending") }));
    } else if (unlink?.status === "REJECTED" && millisOf(unlink.requestedAt) > Date.now() - 86_400_000) {
      box.append(el("p", { class: "error", text: t(unlink.reason === "ADMIN_LINK" ? "googleUnlinkAdmin" : "errGeneric") }));
    } else {
      box.append(say());
    }
    box.append(btn);
  } else if (!email && p.googleLinkAvailable === true && !isGoogleUser(user)) {
    const btn = el("button", { type: "button", class: "google-btn", onclick: onLinkClick }, googleMark(), t("googleLinkButton"));
    btn.disabled = linking;
    if (!linking && $("account-dialog").open) prepareLinkSession();
    box.append(
      el("h3", { text: t("googleSection") }),
      el("p", { class: "hint", text: t("googleLinkHint") }),
      say(),
      btn);
  } else if (googleMsg?.cls === "success") {
    // Linked while the window was open: keep the confirmation until the page catches up.
    box.append(el("h3", { text: t("googleSection") }), say());
  } else {
    box.classList.add("hidden");
    return;
  }
  box.classList.remove("hidden");
}

/** Google "G" mark, drawn with DOM nodes (no HTML strings). */
function googleMark() {
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", "0 0 48 48");
  svg.setAttribute("width", "18");
  svg.setAttribute("height", "18");
  svg.setAttribute("aria-hidden", "true");
  [
    ["#EA4335", "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"],
    ["#4285F4", "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"],
    ["#FBBC05", "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"],
    ["#34A853", "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"],
  ].forEach(([fill, d]) => {
    const pathNode = document.createElementNS(ns, "path");
    pathNode.setAttribute("fill", fill);
    pathNode.setAttribute("d", d);
    svg.append(pathNode);
  });
  return svg;
}

async function doSignOut(reasonKey) {
  if ($("account-dialog").open) $("account-dialog").close();
  closeQrDialog();
  disposeLinkSession();
  stopListeners();
  clearQr(path.orgId);
  portalUid = "";
  unlinkSent = false;
  claimHandled = "";
  resetProfiles();
  photoUrl = "";
  photoVersionLoaded = "";
  await signOut(auth).catch(() => {});
  if (reasonKey) {
    $("signin-notice").textContent = t(reasonKey);
    $("signin-notice").classList.remove("hidden");
  }
}

function stopListeners() {
  unsubscribers.forEach((fn) => {
    try {
      fn();
    } catch {
      /* ignore */
    }
  });
  unsubscribers = [];
  requests = {};
  clearTimeout(offlineTimer);
  offlineTimer = null;
}

function armIdleTimer() {
  if (idleTimer) clearTimeout(idleTimer);
  if (!user) return;
  idleTimer = setTimeout(() => {
    // Signing out offline would wipe the only copy of the QR: wait until the network is back.
    if (!navigator.onLine) return armIdleTimer();
    doSignOut("idleSignOut");
  }, IDLE_LIMIT_MS);
}

async function onUser(next) {
  stopListeners();
  // A new account (or none) starts a new session for the one CLAIM sent while pages are shown.
  if ((next?.uid || "") !== claimSessionUid) {
    claimSessionUid = next?.uid || "";
    sessionClaimSent = false;
  }
  user = next;
  googleSession = false;
  armIdleTimer();
  portalUid = "";
  resetProfiles(); // watchProfiles fills them again
  if (!user) {
    // Session ended (signed out elsewhere, expired, tab session gone): no QR without a session.
    if (path) clearQr(path.orgId);
    $("signin-email").value = $("signin-email").value || "";
    return showView("view-signin");
  }
  // Read again for every new sign-in: the token says how this session signed in.
  const google = await readGoogleSession(next);
  if (user !== next) return;
  googleSession = google;
  // Another account's QR must not stay on this device. Google sessions are keyed by the linked
  // portal uid, not by the auth uid, so watchProfiles replaces their copy instead.
  if (isStaleFor(readCachedQr(path.orgId), next.uid, google)) clearQr(path.orgId);
  // Google accounts are verified by Google; their access goes through the link to a volunteer.
  if (isGoogleUser(user)) return openGoogleSession(user);
  portalUid = user.uid;
  // An unverified address may still own a temporary group page; without one it must verify first.
  if (!user.emailVerified) return watchProfiles(profileKinds({ google: false, verified: false }));
  // Make sure the ID token carries email_verified = true (verified in another tab).
  await user.getIdToken(true).catch(() => {});
  if (user !== next) return;
  watchProfiles(profileKinds({ google: false, verified: true }));
}

function showVerify() {
  $("verify-body").textContent = t("verifyBody", { email: user?.email || "" });
  showView("view-verify");
}

/** Profile whose code the QR dialog shows, so only that profile's QR going away closes it. */
let qrShownKind = null;
/** Kinds whose QR document is being listened to. */
let qrWatched = {};

function showQr(kind, args) {
  qrShownKind = kind;
  openQrDialog(args);
}

function resetProfiles() {
  pages = {};
  qrDocs = {};
  qrWatched = {};
  activeKind = null;
  projection = null;
  qrDoc = null;
  projectionUpdatedAt = 0;
}

/** Reads every page of `kinds` for portalUid at once; refused or missing means the profile is absent. */
function watchProfiles(kinds) {
  showView("view-loading");
  const uidAtStart = portalUid;
  resetProfiles();
  kinds.forEach((kind) => { pages[kind] = { state: "loading", data: null, updatedAt: 0 }; });
  clearTimeout(offlineTimer);
  offlineTimer = setTimeout(() => {
    offlineTimer = null;
    if (portalUid === uidAtStart && !activeKind && readCachedQr(path.orgId, uidAtStart)) showOffline();
  }, OFFLINE_FALLBACK_MS);
  kinds.forEach((kind) => {
    watchPage(kind, uidAtStart);
    qrWatched[kind] = true;
    watchQr(kind, uidAtStart);
  });
  // The full guest list of a date is for verified or Google sessions only (rules v19).
  if (kinds.includes("volunteer")) watchGuestList(uidAtStart);
  // Requests need a verified address or a Google link, except a name change on a list account.
  const types = kinds.includes("volunteer") ? REQUEST_TYPES : UNVERIFIED_REQUEST_TYPES;
  types.forEach((type) => {
    const ref = doc(db, "orgs", path.orgId, "portalRequests", `${portalUid}_${type}`);
    unsubscribers.push(onSnapshot(ref, (snap) => {
      requests[type] = snap.exists() ? snap.data() : null;
      if (type === "CLAIM") {
        renderPending();
        reloadAfterClaim(uidAtStart);
        claimIfPagesShown();
      }
      else if (type.startsWith("GOOGLE_")) renderGoogleBox();
      else render();
    }, () => {}));
  });
}

function watchPage(kind, uidAtStart) {
  const ref = doc(db, "orgs", path.orgId, PAGES[kind].page, uidAtStart);
  unsubscribers.push(onSnapshot(ref, (snap) => {
    // An empty answer from the local cache (no network) says nothing about the page: with a QR
    // stored here, the offline screen stays or the timer in watchProfiles shows it.
    if (!snap.exists() && snap.metadata.fromCache && readCachedQr(path.orgId, uidAtStart)) return;
    let data = null;
    try {
      data = snap.exists() ? JSON.parse(snap.data().payload || "{}") : null;
    } catch {
      data = null;
    }
    if (!data || typeof data !== "object") return setPage(kind, "absent");
    setPage(kind, "present", data, Number(snap.data().updatedAt || 0));
    storeKindQr(kind, uidAtStart);
    // A page read again after a claim gets its QR listener back only once it is readable.
    if (!qrWatched[kind]) {
      qrWatched[kind] = true;
      watchQr(kind, uidAtStart);
    }
  }, (error) => {
    console.warn(`${kind} page unavailable`, error?.code);
    // The temporary page is refused, not missing, once it is gone or past its end.
    setPage(kind, String(error?.code).includes("permission-denied") ? "denied" : "absent");
  }));
}

function watchQr(kind, uidAtStart) {
  const ref = doc(db, "orgs", path.orgId, PAGES[kind].qr, uidAtStart);
  const drop = () => {
    qrDocs[kind] = null;
    clearQr(path.orgId, kind, uidAtStart);
    if (qrDialogClosesFor(qrShownKind, kind)) closeQrDialog();
    render();
  };
  unsubscribers.push(onSnapshot(ref, (snap) => {
    const data = snap.exists() ? snap.data() : null;
    const value = data ? qrValue(kind, data) : null;
    if (value) {
      qrDocs[kind] = value;
      storeKindQr(kind, uidAtStart);
      render();
    } else if (missingIsFinal(snap) || data) {
      drop();
    }
  }, (error) => {
    if (String(error?.code).includes("permission-denied")) {
      qrWatched[kind] = false;
      drop();
    }
  }));
}

/** The QR document as the page uses it, or null when it holds no code. */
function qrValue(kind, data) {
  if (kind !== "temporary") return data.payload ? { payload: String(data.payload), name: String(data.name || "") } : null;
  const items = {};
  Object.entries(data.items && typeof data.items === "object" ? data.items : {}).forEach(([key, item]) => {
    if (/^[A-Za-z0-9_-]{1,64}$/.test(key) && typeof item?.payload === "string" && item.payload) {
      items[key] = { payload: item.payload, name: String(item.name || "") };
    }
  });
  return Object.keys(items).length ? { items } : null;
}

/** Kept on the device only for a remembered session: a tab session ends without a sign-out. */
function storeKindQr(kind, uid) {
  if (!rememberDefault()) return clearQr(path.orgId);
  const q = qrDocs[kind];
  if (!q || uid !== portalUid) return;
  const page = pages[kind]?.data || {};
  const association = String(page.association || "");
  if (kind === "temporary") {
    storeQr(path.orgId, uid, kind, Object.entries(q.items).map(([key, item]) => ({ key, ...item, association })));
  } else {
    storeQr(path.orgId, uid, kind, { payload: q.payload, name: q.name || String(page.firstName || ""), association });
  }
}

function setPage(kind, state, data = null, updatedAt = 0) {
  if (!pages[kind]) return;
  pages[kind] = { state, data, updatedAt };
  showProfiles();
}

function pageStates() {
  return Object.fromEntries(Object.entries(pages).map(([kind, page]) => [kind, page.state]));
}

/** Shows the chosen profile once every page answered, or what to do when there is none. */
function showProfiles() {
  const { done, available } = profilesSettled(pageStates());
  if (!available.length) {
    if (!done) return;
    clearTimeout(offlineTimer);
    offlineTimer = null;
    activeKind = null;
    projection = null;
    qrDoc = null;
    return showNoProfile();
  }
  // Wait for every answer, so the page does not jump from one profile to another.
  if (!done) return;
  clearTimeout(offlineTimer);
  offlineTimer = null;
  // The profile on screen stays while it exists; the stored choice only decides the first one.
  const choices = profileChoices(available);
  if (!choices.includes(activeKind)) activeKind = chooseProfile(choices, storedProfile());
  render();
  renderGoogleBox();
  showView("view-dash");
  claimIfPagesShown();
}

function showNoProfile() {
  if (!user) return;
  closeQrDialog();
  // No profile page, but a guest list granted for a date still to come: show that alone.
  if (guestListOnly([], guestListPage)) {
    activeKind = "guestList";
    render();
    showView("view-dash");
    return;
  }
  if (!pages.volunteer) return showVerify();
  const refused = pages.volunteer.state === "denied";
  if (isGoogleUser(user) && refused) {
    // The Google option, the domain or the link itself was removed.
    return doSignOut(unlinkSent ? "googleUnlinked" : "googleDisabled");
  }
  if (refused) {
    $("disabled-error").classList.add("hidden");
    return showView("view-disabled");
  }
  showPending();
}

/** Key of the last DONE claim whose pages were read again, so each answer reloads only once. */
let claimHandled = "";

/**
 * A DONE claim linked this account to a profile whose page was missing, and so refused (the
 * temporary page, whose listener then stops): read the refused pages again on a short backoff,
 * since the page can be published minutes after the answer. Also while a profile is shown: the
 * claim sent with pages on screen can link another kind, which then joins the selector.
 */
function reloadAfterClaim(uid) {
  const key = claimReloadKey(requests.CLAIM, claimHandled);
  if (!key) return;
  claimHandled = key;
  const delays = claimRetryDelays();
  let timer = null;
  unsubscribers.push(() => clearTimeout(timer));
  const tick = (step) => {
    if (portalUid !== uid) return;
    Object.entries(pages).forEach(([kind, page]) => {
      if (page.state !== "denied") return;
      page.state = "loading";
      // Its QR is listened to again by watchPage once the page reads (a refused QR would close the dialog).
      watchPage(kind, uid);
    });
    arm(step + 1);
  };
  // The next try waits for the answers of this one and only runs while a page is still refused.
  const arm = (step) => {
    if (step >= delays.length) return;
    timer = setTimeout(() => {
      if (portalUid !== uid) return;
      const states = Object.values(pages).map((p) => p.state);
      // Still waiting for the last answers: look again later, as one more step of the schedule.
      if (states.includes("loading")) return arm(step + 1);
      if (states.includes("denied")) tick(step);
    }, delays[step]);
  };
  tick(0);
}

function storedProfile() {
  try {
    return localStorage.getItem(profileStoreKey(path.orgId));
  } catch {
    return null;
  }
}

function selectProfile(kind) {
  if (kind === activeKind) return;
  try {
    localStorage.setItem(profileStoreKey(path.orgId), kind);
  } catch {
    /* the choice is only remembered for this visit */
  }
  activeKind = kind;
  render();
  renderGoogleBox();
  window.scrollTo({ top: 0 });
}

/** Points projection and qrDoc at the profile on screen, then draws it. */
function render() {
  if (activeKind === "guestList") return renderDashboard();
  if (!activeKind || !pages[activeKind]) return;
  const page = pages[activeKind];
  projection = activeKind === "temporary" ? null : page.data;
  qrDoc = activeKind === "temporary" ? null : qrDocs[activeKind] || null;
  projectionUpdatedAt = page.updatedAt;
  renderDashboard();
}

/** Guests send GUEST_PROFILE and GUEST_QR_EMAIL, volunteers PROFILE and QR_EMAIL. */
function requestType(base) {
  return activeKind === "guest" ? `GUEST_${base}` : base;
}

let claimSentAt = 0;
/** Uid of the session [sessionClaimSent] is about, and whether that session sent a CLAIM. */
let claimSessionUid = "";
let sessionClaimSent = false;

async function showPending() {
  showView("view-pending");
  renderPending();
  // Only an e-mail + password session may claim a profile.
  if (isGoogleUser(user)) return;
  // Ask the team's devices to link this verified address to a volunteer profile.
  if (claimCanAsk(requests.CLAIM, claimSentAt)) {
    claimSentAt = Date.now();
    sessionClaimSent = true;
    await sendRequest("CLAIM").catch((error) => console.warn("claim failed", error?.code));
  }
}

/**
 * Pages are on screen: a verified password session still sends one CLAIM, so a profile opened
 * for this address after the account existed gets linked. No pending screen is shown for it; a
 * kind it links appears through its listener or reloadAfterClaim.
 */
function claimIfPagesShown() {
  if (!user || !activeKind || !pages.volunteer) return;
  const ask = claimWithPages({
    google: isGoogleUser(user),
    verified: user.emailVerified === true,
    claim: requests.CLAIM,
    sentThisSession: sessionClaimSent,
    lastSentAt: claimSentAt,
  });
  if (!ask) return;
  claimSentAt = Date.now();
  sessionClaimSent = true;
  sendRequest("CLAIM").catch((error) => console.warn("claim failed", error?.code));
}

function renderPending() {
  if ($("view-pending").classList.contains("hidden")) return;
  const claim = requests.CLAIM;
  const rejected = claim && claim.status === "REJECTED";
  $("pending-spinner").classList.toggle("hidden", Boolean(rejected));
  if (rejected) {
    setError("pending-error", claim.reason === "LINKED_ELSEWHERE" ? "pendingLinked" : "pendingNoAccess", { email: user?.email || "" });
  } else {
    setError("pending-error");
  }
}

async function sendRequest(type, extra = {}) {
  // A Google session writes for the volunteer it is linked to, with its own (Google) address.
  const ref = doc(db, "orgs", path.orgId, "portalRequests", `${portalUid}_${type}`);
  await setDoc(ref, {
    uid: portalUid,
    type,
    status: "PENDING",
    requestedAt: serverTimestamp(),
    email: user.email,
    ...extra,
  });
}

function requestCooldownMinutes(type) {
  const r = requests[type];
  if (!r) return 0;
  const at = millisOf(r.requestedAt);
  if (!at) return 0;
  const left = at + DELAYS_MIN[type] * 60_000 - Date.now();
  return left > 0 ? Math.ceil(left / 60_000) : 0;
}

// ---------- Dashboard ----------

/** A home block: its title, and on the right an optional quiet action ("See all"). No icon badge. */
function tile(name, title, _iconName, { action = null } = {}) {
  const head = el("div", { class: "tile-head" }, el("h2", { text: title }), action);
  return el("section", { class: `card tile ${name}` }, head);
}

/** "See all": opens the full list of a home block in a window. */
function seeAll(title, build) {
  return el("button", { type: "button", class: "tile-link", onclick: () => openSheet(title, build()), text: t("seeAll") });
}

/** The main action of the home page: the wallet code, full screen. Absent until the code is published. */
function qrButton() {
  if (!qrDoc) return null;
  const shown = { payload: qrDoc.payload, name: qrDoc.name || projection?.firstName || "", association: projection?.association || "" };
  return el("button", { type: "button", class: "primary qr-open", onclick: () => showQr(activeKind, shown) },
    icon("qr", 18), el("span", { text: t("myQr") }));
}

/** One line of the account list: a label and a chevron, the whole line clickable. */
function accountRow(label, onclick, { disabled = false } = {}) {
  const row = el("button", { type: "button", class: "account-row", onclick },
    el("span", { text: label }), el("span", { class: "chev", "aria-hidden": "true", text: "›" }));
  row.disabled = disabled;
  return row;
}

function kv(rows) {
  const dl = el("dl", { class: "kv" });
  rows.forEach(([k, v]) => {
    dl.append(el("dt", { text: k }));
    dl.append(v instanceof Node ? el("dd", {}, v) : el("dd", { text: v || "-" }));
  });
  return dl;
}

function initials() {
  const a = (projection.firstName || "").trim()[0] || "";
  const b = (projection.lastName || "").trim()[0] || "";
  return (a + b).toUpperCase() || "?";
}

async function ensurePhoto() {
  if (!projection?.hasPhoto) {
    photoUrl = "";
    photoVersionLoaded = "";
    return;
  }
  if (photoVersionLoaded === projection.photoVersion && photoUrl) return;
  try {
    photoUrl = await getDownloadURL(storageRef(storage, `orgs/${path.orgId}/portalPhotos/${portalUid}.jpg`));
    photoVersionLoaded = projection.photoVersion;
    renderDashboard();
  } catch (error) {
    console.warn("portal photo unavailable", error?.code);
    photoUrl = "";
  }
}

function avatar() {
  const node = el("div", { class: "avatar", "aria-hidden": "true", text: photoUrl ? "" : initials() });
  if (photoUrl && /^(https?:)\/\//.test(photoUrl)) node.style.backgroundImage = `url("${photoUrl.replace(/"/g, "%22")}")`;
  return node;
}

/**
 * The account list of the home page. Personal details, photo, password, Google, certificate and
 * export all open from here (spec 2026-12-20: nothing removed, some things one click further).
 */
function accountTile() {
  const p = projection;
  const card = el("section", { class: "card tile account" });
  const status = requests[requestType("PROFILE")];
  if (isWaiting(status)) {
    card.append(el("p", { class: "notice", text: t("profilePending") }));
  } else if (isStalePending(status)) {
    card.append(el("p", { class: "notice", text: t("profileStale") }));
  } else if (status?.status === "REJECTED" && millisOf(status.requestedAt) > Date.now() - 86_400_000) {
    card.append(el("p", { class: "error", text: t("profileRejected") }));
  }
  const list = el("div", { class: "account-list" });
  list.append(accountRow(t("myInfo"), openAccountDialog));

  // QR code by e-mail: the wallet code itself never appears on this page.
  if (!p.qrEmailAllowed) {
    if (!qrDoc) list.append(el("p", { class: "small-note", text: t("qrNotAllowed") }));
  } else {
    const r = requests[requestType("QR_EMAIL")];
    const cooldown = requestCooldownMinutes(requestType("QR_EMAIL"));
    const waiting = isWaiting(r);
    const row = accountRow(t("qrButton"), onQrClick, { disabled: waiting || cooldown > 0 });
    list.append(row);
    const notes = el("div", { class: "row-notes" });
    if (!qrDoc) notes.append(el("p", { class: "small-note", text: t("qrBody", { email: p.email }) }));
    if (waiting) {
      notes.append(el("p", { class: "notice", text: t("qrPending") }));
    } else if (r?.status === "DONE" && millisOf(r.requestedAt) > Date.now() - 15 * 60_000) {
      notes.append(el("p", { class: "success", text: t("qrSent") }));
    } else if (r?.status === "REJECTED" && millisOf(r.requestedAt) > Date.now() - 86_400_000) {
      notes.append(el("p", { class: "error", text: t(r.reason === "RATE" ? "mailRate" : "qrRejected") }));
    }
    if (cooldown > 0 && !waiting) notes.append(el("p", { class: "small-note", text: t("qrWait", { n: cooldown }) }));
    if (notes.childNodes.length) list.append(notes);
  }
  if (activeKind === "volunteer" && p.certificate?.types?.length) list.append(accountRow(t("certLink"), openCertificateSheet));
  list.append(accountRow(t("signOut"), () => doSignOut()));
  card.append(list);
  return card;
}

async function onQrClick(event) {
  const btn = event.currentTarget;
  btn.disabled = true;
  try {
    await sendRequest(requestType("QR_EMAIL"));
  } catch (error) {
    console.warn("qr request failed", error?.code);
    btn.disabled = false;
  }
}

// ---------- Portal data (schema 2 timeline, schema 1 fallback) ----------

/** Last timeline step whose start has passed; the first step starts at 0, so there is one unless the list is empty. */
function currentStep(payload, now) {
  const steps = Array.isArray(payload?.timeline) ? payload.timeline : [];
  if (!steps.length) return null;
  let current = steps[0];
  steps.forEach((step) => {
    if (Number(step.from) <= now) current = step;
  });
  return current;
}

/** Latest of the past shift dates and the published floor; 0 means no shift yet. */
function lastShiftAt(payload, now) {
  const { past } = splitShifts(payload?.shifts, now);
  return Math.max(0, Number(payload?.lastShiftFloor) || 0, ...past.map((s) => Number(s.date) || 0));
}

function stillValid(benefit, now) {
  return !(benefit?.validUntil != null && Number(benefit.validUntil) < now);
}

/** One shape for both payload versions, as of `now`. */
function portalView(payload, now) {
  if (Array.isArray(payload.timeline)) {
    const step = currentStep(payload, now);
    const { past, upcoming } = splitShifts(payload.shifts, now);
    const benefits = (step?.benefits || []).filter((b) => stillValid(b, now));
    const summary = step?.summary && stillValid(step.summary, now) ? step.summary : null;
    // Past shifts left out of the list by the 60 cap still count in the total.
    const older = Math.max(0, Number(payload.olderShifts) || 0);
    return {
      totalShifts: past.length + older,
      lastShiftAt: lastShiftAt(payload, now),
      entries: Number(step?.uniqueEntriesRemaining) || 0,
      summary,
      benefits,
      upcoming: upcoming.slice().sort((x, y) => Number(x.date) - Number(y.date)),
      past: past.slice().sort((x, y) => Number(y.date) - Number(x.date)),
      moreShifts: older,
    };
  }
  const list = Array.isArray(payload.benefits) ? payload.benefits : [];
  return {
    totalShifts: Number(payload.totalShifts) || 0,
    lastShiftAt: Number(payload.lastShiftAt) || 0,
    entries: Number(payload.uniqueEntriesRemaining) || 0,
    summary: benefitSummary(list, payload),
    benefits: list,
    upcoming: Array.isArray(payload.upcomingShifts) ? payload.upcomingShifts : [],
    past: Array.isArray(payload.shifts) ? payload.shifts : [],
    moreShifts: Math.max(0, (Number(payload.shiftsTotal) || 0) - (Array.isArray(payload.shifts) ? payload.shifts.length : 0)),
  };
}

/** Schema 1: the combined benefits as the door and bar apply them, or a merge of the list. */
function benefitSummary(list, payload) {
  if (payload.summary && typeof payload.summary === "object") return payload.summary;
  if (!list.length) return null;
  return list.reduce((acc, b) => ({
    freeEntry: acc.freeEntry || Boolean(b.freeEntry),
    friendInvitation: acc.friendInvitation || Boolean(b.friendInvitation),
    inviteCount: Math.max(acc.inviteCount, Number(b.inviteCount) || 0),
    drinkTokens: Math.max(acc.drinkTokens, Number(b.drinkTokens) || 0),
    barDiscount: Math.max(acc.barDiscount, Number(b.barDiscount) || 0),
    guestListAccess: acc.guestListAccess || Boolean(b.guestListAccess),
    validUntil: Math.max(acc.validUntil, Number(b.validUntil) || 0),
  }), { freeEntry: false, friendInvitation: false, inviteCount: 0, drinkTokens: 0, barDiscount: 0, guestListAccess: false, validUntil: 0 });
}

/** "+1 companion" / "+3 companions": the people who come in with the volunteer. */
function companionsText(n) {
  return n === 1 ? t("companionsOne") : t("companionsMany", { n });
}

/** One line of "Right now": what the volunteer gets, then how much when it is counted. */
function perkRow(label, value = "") {
  // A short value ("20 %") sits on the right; a longer one goes under the name.
  return el("li", { class: String(value).length > 12 ? "stack" : "" },
    el("span", { class: "perk-name", text: label }),
    value ? el("span", { class: "perk-amount", text: value }) : null);
}

/** "Free entry (+2 companions)": the people who come in are written next to the entry. */
function freeEntryLabel(n) {
  const companions = Math.max(0, Number(n) || 0);
  return companions > 0 ? `${t("perkFreeEntry")} (${companionsText(companions)})` : t("perkFreeEntry");
}

function entriesBanner(entries, invites, freeEntry) {
  const titleKey = freeEntry ? "uniqueEntriesExtra" : "uniqueEntries";
  const title = invites > 0 ? `${t(titleKey)} (${companionsText(invites)})` : t(titleKey);
  // With a free entry the volunteer gets in anyway: the entries are a reserve, not a ticket.
  const hint = freeEntry
    ? t(entries === 1 ? "uniqueEntriesExtraHintOne" : "uniqueEntriesExtraHint", { n: entries })
    : t("uniqueEntriesHint");
  return el("div", { class: `entries-banner${freeEntry ? " extra" : ""}` },
    el("div", { class: "entries-count", text: String(entries) }),
    el("div", {},
      el("div", { class: "entries-title", text: title }),
      el("div", { class: "entries-hint", text: hint })));
}

function benefitsHead(until) {
  return el("div", { class: "benefits-head" },
    el("h2", { text: t("benefits") }),
    until ? el("span", { class: "until", text: t("untilShort", { date: fmtDate(until) }) }) : null);
}

function benefitsTile(view) {
  const card = el("section", { class: "card tile benefits" });
  const list = view.benefits;
  const entries = view.entries;
  const s = view.summary;
  const freeEntry = Boolean(s && list.length && s.freeEntry);
  // People who come in with the free entry (or with nothing else, when there is no free entry).
  const invites = s ? Number(s.inviteCount) || (s.friendInvitation ? 1 : 0) : 0;
  // People who come in with each unique entry. Older pages do not publish them: the summary count stood in.
  const perEntry = Math.max(0, ...list.map((b) => Number(b.futureEntryInvites) || 0));
  const entryInvites = perEntry || (freeEntry ? 0 : invites);
  if (entries > 0 && !freeEntry) card.append(entriesBanner(entries, entryInvites, false));
  // Drink tokens stay out: the bar applies them, the volunteer has nothing to do with the number.
  const perks = [];
  if (s && list.length) {
    if (freeEntry) perks.push(perkRow(t("perkFreeEntry"), invites > 0 ? companionsText(invites) : ""));
    else if (invites > 0 && entries <= 0) perks.push(perkRow(companionsText(invites)));
    if (Number(s.barDiscount) > 0) perks.push(perkRow(t("perkBarDiscount"), `${s.barDiscount} %`));
    // Free entry already gets you in: the guest list only matters without it.
    if (s.guestListAccess && !freeEntry) perks.push(perkRow(t("perkGuestList")));
  }
  const until = perks.length ? Number(s.validUntil) || Math.max(0, ...list.map((b) => Number(b.validUntil) || 0)) : 0;
  card.prepend(benefitsHead(until));
  if (perks.length) {
    card.append(el("ul", { class: "perk-list" }, perks));
  } else if (!entries) {
    card.append(el("p", { class: "empty", text: t("noBenefits") }));
  }
  // Below the rest: the free entry is what gets the volunteer in, the entries stay for later.
  if (entries > 0 && freeEntry) card.append(entriesBanner(entries, entryInvites, true));
  const qr = qrButton();
  if (qr) card.append(qr);
  const info = benefitsInfoLink();
  if (info) card.append(info);
  return card;
}

/** The association's benefits text, under the QR code. The branding says whether there is one. */
function benefitsInfoLink() {
  if (activeKind !== "volunteer" || branding?.benefitsInfo !== true) return null;
  return el("div", { class: "benefits-info" },
    el("button", { type: "button", class: "tile-link", onclick: openBenefitsInfo, text: t("benefitsInfo") }));
}

/** DOM of a richDocTree node. Styles go through the CSSOM: the CSP refuses style attributes. */
function richNode(node) {
  if (typeof node.text === "string") return document.createTextNode(node.text);
  const out = el(node.tag, node.attrs || {}, (node.children || []).map(richNode));
  if (node.style) Object.assign(out.style, node.style);
  return out;
}

/** Opens the window at once, then reads the text: a slow network shows "Loading…" in it. */
async function openBenefitsInfo() {
  const body = el("div", { class: "richdoc" }, el("p", { class: "empty", text: t("loading") }));
  openSheet(t("benefitsInfo"), body);
  let text = null;
  try {
    const snap = await getDoc(doc(db, "orgs", path.orgId, "portalInfo", "benefits"));
    text = snap.exists() ? String(snap.data().json || "") : "";
  } catch (error) {
    console.warn("benefits text unavailable", error?.code);
  }
  let parsed = null;
  try {
    parsed = text ? JSON.parse(text) : null;
  } catch {
    parsed = null;
  }
  // The window is on the page by now: its text colour says whether it sits on a dark look.
  const dark = darkBehind(getComputedStyle(body).color) ?? document.documentElement.getAttribute("data-theme") === "dark";
  const tree = richDocTree(parsed, { dark });
  clear(body);
  if (tree.length) body.append(...tree.map(richNode));
  else body.append(el("p", { class: "empty", text: t(text === null ? "errNetwork" : "noBenefitsInfo") }));
}

/** Compact one-line wording of a benefit, using the same labels as "Right now". */
function gainsText(b) {
  const parts = [];
  const invites = Number(b.inviteCount) || (b.friendInvitation ? 1 : 0);
  // The +n people come in with the free entry: "Free entry (+2 companions)".
  if (b.freeEntry) parts.push(freeEntryLabel(invites));
  else if (invites > 0) parts.push(companionsText(invites));
  if (Number(b.drinkTokens) > 0) parts.push(`${b.drinkTokens} ${t("perkDrinks")}`);
  if (Number(b.barDiscount) > 0) parts.push(t("barDiscount", { n: b.barDiscount }));
  if (b.guestListAccess && !b.freeEntry) parts.push(t("perkGuestList"));
  return parts.join(" · ");
}

function transferList(w, transfers) {
  const ul = el("ul", { class: "list" });
  transfers.forEach((tr) => {
    const label = String(tr.label || "").trim();
    const kind = t(`t${tr.type}`);
    ul.append(el("li", {},
      el("div", { class: "grow" },
        el("div", { class: "title", text: label || kind }),
        el("div", { class: "meta-line", text: [label ? kind : "", fmtDate(tr.at), venueText(tr.venue)].filter(Boolean).join(" · ") })),
      el("span", { class: `amount ${Number(tr.amount) >= 0 ? "plus" : "minus"}`, text: fmtMoney(tr.amount, w.currency, true) })));
  });
  return ul;
}

const HOME_TRANSFERS = 3;

function walletTile() {
  const w = projection.wallet || {};
  const all = Array.isArray(w.transfers) ? w.transfers : [];
  const action = all.length > HOME_TRANSFERS ? seeAll(t("wallet"), () => transferList(w, all)) : null;
  const card = tile("wallet", t("wallet"), "wallet", { action });
  const value = el("span", { class: "num" });
  const cur = el("span", { class: "cur", text: moneyParts(w.balance, w.currency).cur });
  const balance = Number(w.balance) || 0;
  countTo(value, `balance:${activeKind}`, balance, (n) => {
    const { num } = moneyParts(Math.abs(n), w.currency);
    return (balance < 0 ? "−" : "") + num;
  });
  card.append(el("div", { class: "balance-box", "aria-label": `${t("balance")} ${fmtMoney(w.balance, w.currency)}` },
    el("div", { class: "label", text: t("balance") }),
    el("div", { class: "value" }, value, cur)));
  if (!all.length) {
    card.append(el("p", { class: "empty", text: t("noTransfers") }));
    return card;
  }
  card.append(transferList(w, all.slice(0, HOME_TRANSFERS)));
  return card;
}

// ---------- Guest page ----------

/** A permanent guest's benefits: bar discount, invitations and venue, as the door and bar apply them. */
function guestBenefitsTile() {
  const p = projection;
  const card = el("section", { class: "card tile benefits" }, benefitsHead(0));
  const perks = [];
  const discount = Number(p.barDiscountPercent) || 0;
  const invites = Number(p.invitations) || 0;
  const venue = venueText(p.venueName);
  if (discount > 0) perks.push(perkRow(t("perkBarDiscount"), `${discount} %`));
  if (invites > 0) perks.push(perkRow(t("perkInvites"), String(invites)));
  if (venue) perks.push(perkRow(t("freeEntryAt"), venue));
  if (perks.length) card.append(el("ul", { class: "perk-list" }, perks));
  else card.append(el("p", { class: "empty", text: t("noBenefits") }));
  const qr = qrButton();
  if (qr) card.append(qr);
  return card;
}

// ---------- Temporary guest lists (spec 2026-11-21 §6) ----------

/** A window built on demand, like "My account": title, body, closed and removed by its button. */
function openSheet(title, body) {
  const close = el("button", { type: "button", class: "icon-btn", "aria-label": t("close"), text: "✕" });
  const dialog = el("dialog", { class: "sheet" },
    el("div", { class: "sheet-head" }, el("h2", { text: title }), close),
    el("div", { class: "sheet-body" }, body));
  const done = () => {
    if (typeof dialog.close === "function") closeAnimated(dialog);
    else dialog.remove();
  };
  close.addEventListener("click", done);
  dialog.addEventListener("close", () => dialog.remove());
  document.body.append(dialog);
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "");
  return done;
}

function guestName(g) {
  return `${g.firstName || ""} ${g.lastName || ""}`.trim();
}

/** Small labelled block of a guest card ("Access", "Balance", …). */
function guestModule(label, ...lines) {
  const content = lines.filter(Boolean);
  if (!content.length) return null;
  return el("div", { class: "guest-module" },
    el("div", { class: "module-label", text: label }),
    ...content.map((line) => (line instanceof Node ? line : el("div", { class: "module-value", text: line }))));
}

function badge(text, kind = "") {
  return el("span", { class: `guest-badge${kind ? ` ${kind}` : ""}`, text });
}

/** Waiting answers of a list, by guest key (removals) and as plain names (additions). */
function pendingOf(group) {
  const list = Array.isArray(group.pending) ? group.pending : [];
  const removing = new Set();
  const adds = [];
  list.forEach((p) => {
    const names = Array.isArray(p.names) ? p.names.map(String) : [];
    if (p.kind === "REMOVE" && p.status === "PENDING_REVIEW") (p.guestKeys || []).forEach((k) => removing.add(String(k)));
    if (p.kind !== "REMOVE") names.forEach((name) => adds.push({ name, status: String(p.status || "") }));
  });
  return { removing, adds };
}

function guestCard(g, group, ctx) {
  const name = guestName(g);
  const key = String(g.guestKey || "");
  const removing = ctx.pending.removing.has(key);
  const used = g.entryUsed === true;
  const item = g.qr === true ? ctx.items[key] : null;
  const date = Number(group.eventDate) || 0;
  const head = el("div", { class: "guest-head" },
    el("div", { class: "guest-name", text: name || "-" }),
    removing ? badge(t("removalPending"), "wait") : null,
    !used && !removing ? el("button", {
      type: "button",
      class: "mini-btn",
      onclick: () => openNameDialog(g),
    }, icon("edit", 14), el("span", { text: t("edit") })) : null);
  const accessNames = Array.isArray(g.accessNames) ? g.accessNames.map(String).filter(Boolean) : [];
  const phone = String(g.emergencyPhone || "").trim();
  let qrModule;
  if (used) {
    qrModule = el("div", { class: "guest-module qr-module" }, badge(t("entryUsed"), "used"));
  } else if (item) {
    qrModule = el("div", { class: "guest-module qr-module" }, el("button", {
      type: "button",
      class: "primary qr-open",
      onclick: () => showQr("temporary", { payload: item.payload, name: item.name || name, association: ctx.association }),
    }, icon("qr", 18), el("span", { text: t("qrShort") })));
  }
  const modules = el("div", { class: "guest-modules" },
    guestModule(t("access"),
      date ? fmtDate(date, { weekday: "short", day: "numeric", month: "long" }) : "",
      [venueText(group.venueName), ...accessNames].filter(Boolean).join(" · ")),
    g.wallet ? guestModule(t("balance"), el("div", { class: "module-value big", text: fmtMoney(g.wallet.balance, g.wallet.currency) })) : null,
    phone ? guestModule(t("emergencyContactLabel"), phone) : null,
    qrModule);
  const card = el("li", { class: "guest-card" }, head, modules);
  if (group.invite && !used && !removing) {
    card.append(el("button", {
      type: "button",
      class: "link-btn danger-text",
      onclick: () => confirmRemove(g, group),
      text: t("removeGuest"),
    }));
  }
  return card;
}

function pendingCard(entry) {
  const refused = entry.status === "REJECTED";
  return el("li", { class: `guest-card pending${refused ? " refused" : ""}` },
    el("div", { class: "guest-head" },
      el("div", { class: "guest-name", text: entry.name || "-" }),
      badge(refused ? t("inviteRefused") : t("invitePending"), refused ? "refused" : "wait")));
}

function inviteBlock(group) {
  const invite = group.invite;
  if (!invite) return null;
  // No counts on screen: the button greys out with a short note once the list is full.
  const full = Number(invite.remaining || 0) <= 0;
  return el("div", { class: "invite-block" },
    el("button", {
      type: "button",
      class: "tonal",
      disabled: full,
      onclick: () => openInviteDialog(group),
    }, icon("plus", 16), el("span", { text: t("addGuests") })),
    full ? el("p", { class: "invite-note", text: t("inviteMaxReached") }) : null);
}

function listCard(group, association, items) {
  const date = Number(group.eventDate) || 0;
  const artist = String(group.artistName || "").trim();
  const venue = venueText(group.venueName);
  const card = tile("group", artist || venue || fmtDate(date), "calendar");
  const when = date ? fmtDate(date, { weekday: "long", day: "numeric", month: "long", year: "numeric" }) : "";
  card.querySelector(".tile-head").after(el("p", {
    class: "group-meta",
    text: [when, artist ? venue : ""].filter(Boolean).join(" · "),
  }));
  const ctx = { association, items, pending: pendingOf(group) };
  const block = inviteBlock(group);
  if (block) card.append(block);
  const guests = Array.isArray(group.guests) ? group.guests : [];
  const ul = el("ul", { class: "guest-cards" },
    ...guests.map((g) => guestCard(g, group, ctx)),
    ...ctx.pending.adds.map((entry) => pendingCard(entry)));
  if (!guests.length && !ctx.pending.adds.length) card.append(el("p", { class: "empty", text: t("noGuestsYet") }));
  else card.append(ul);
  return card;
}

function listCards() {
  const p = pages.temporary?.data;
  if (!p) return [];
  const association = String(p.association || "");
  const items = qrDocs.temporary?.items || {};
  return visibleLists(p.groups, Date.now()).map((g) => listCard(g, association, items));
}

/** "Guests I manage", under a volunteer or permanent guest profile. */
function appendManagedLists(dash) {
  if (pages.temporary?.state !== "present") return;
  const cards = listCards();
  if (!cards.length) return;
  dash.append(el("section", { class: "managed full" },
    el("h2", { class: "managed-title", text: t("managedTitle") }),
    el("div", { class: "managed-lists" }, ...cards)));
}

function renderGroups() {
  const p = pages.temporary?.data;
  if (!p) return;
  const association = String(p.association || "");
  $("dash-hello").textContent = t("profileTemporary");
  $("dash-sub").classList.remove("assoc");
  $("dash-sub").textContent = [association, String(p.contactEmail || ""), projectionUpdatedAt ? t("updatedAgo", { ago: ago(projectionUpdatedAt) }) : ""]
    .filter(Boolean).join(" · ");
  const cards = listCards();
  const dash = $("dash");
  clear(dash);
  if (!cards.length) {
    dash.className = "dash cols-1";
    dash.append(el("section", { class: "card tile" }, el("p", { class: "empty", text: t("noGroups") })));
    appendGuestLists(dash);
    return;
  }
  const columns = Math.min(layoutColumns(), 2, cards.length);
  dash.className = `dash cols-${columns}`;
  const cols = Array.from({ length: columns }, () => el("div", { class: "col" }));
  cards.forEach((c, i) => cols[i % columns].append(c));
  dash.append(...cols);
  appendGuestLists(dash);
}

/** Message line of a window form. */
function formMessage() {
  const msg = el("p", { class: "hidden", role: "status" });
  const say = (cls, key, params) => {
    msg.className = cls;
    msg.textContent = t(key, params);
  };
  return { msg, say };
}

/** First and last name of one guest: TEMP_GUEST_NAME, answered by the server or a device. */
function openNameDialog(g) {
  const first = el("input", { value: g.firstName || "", maxlength: "60", autocomplete: "off" });
  const last = el("input", { value: g.lastName || "", maxlength: "60", autocomplete: "off" });
  const { msg, say } = formMessage();
  const save = el("button", { type: "submit", class: "primary", text: t("save") });
  const form = el("form", { novalidate: true },
    el("div", { class: "row-2" },
      el("label", {}, el("span", { text: t("firstName") }), first),
      el("label", {}, el("span", { text: t("lastName") }), last)),
    msg,
    save);
  const close = openSheet(t("editName"), form);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const raw = [first.value.trim(), last.value.trim()];
    const firstName = raw[0] ? cleanName(raw[0]) : "";
    const lastName = raw[1] ? cleanName(raw[1]) : "";
    if (firstName === null || lastName === null || (!firstName && !lastName)) return say("error", "errName");
    const type = "TEMP_GUEST_NAME";
    if (isWaiting(requests[type])) return say("error", "profilePending");
    if (requestCooldownMinutes(type) > 0) return say("error", "profileWait");
    save.disabled = true;
    try {
      await sendRequest(type, { guestKey: String(g.guestKey || ""), firstName, lastName });
      say("success", "nameSent");
      setTimeout(close, 1200);
    } catch (error) {
      console.warn("name request failed", error?.code);
      say("error", String(error?.code).includes("permission-denied") ? "profileWait" : "errGeneric");
    } finally {
      save.disabled = false;
    }
  });
}

/** Common fields of an answer, copied from the template as the rules compare them. */
async function inviteBase(group) {
  const formId = String(group.invite?.formId || "");
  const snap = await getDoc(doc(db, "orgs", path.orgId, "guestForms", formId));
  if (!snap.exists()) throw Object.assign(new Error("template missing"), { code: "not-found" });
  const tpl = snap.data();
  const ref = doc(collection(db, "orgs", path.orgId, "guestForms"));
  const now = Date.now();
  return {
    ref,
    data: {
      formId: ref.id,
      parentFormId: formId,
      portalUid: String(tpl.portalUid || ""),
      status: "PENDING_REVIEW",
      venueName: tpl.venueName,
      eventName: tpl.eventName,
      eventDateMillis: tpl.eventDateMillis,
      artistName: tpl.artistName,
      offeredAccessIds: tpl.offeredAccessIds,
      maxGuests: tpl.maxGuests,
      expiresAtMillis: tpl.expiresAtMillis,
      submittedAt: now,
      lastModified: now,
    },
  };
}

/** One name per line, accesses to tick per person; sent for review like a guest form answer. */
function openInviteDialog(group) {
  const invite = group.invite;
  const accesses = Array.isArray(invite?.accesses) ? invite.accesses : [];
  const rows = el("div", { class: "invite-rows" });
  const { msg, say } = formMessage();
  const note = el("p", { class: "invite-note hidden" });
  const draft = () => Array.from(rows.querySelectorAll(".invite-row")).map((row) => ({
    name: row.querySelector("input[type=text]").value.trim(),
    access: Array.from(row.querySelectorAll("input[type=checkbox]:checked")).map((c) => c.value),
  })).filter((p) => p.name);
  /** Greys out what would go past a limit (another person, a full access) and says why. */
  const refresh = () => {
    const r = inviteRemaining(invite, draft());
    const fullAccesses = [];
    rows.querySelectorAll("input[type=checkbox]").forEach((box) => {
      const a = accesses.find((x) => x.id === box.value);
      const limited = Number(a?.max || 0) > 0;
      const off = limited && !box.checked && Number(r.accesses[box.value]) <= 0;
      box.disabled = off;
      box.closest(".check-chip")?.classList.toggle("off", off);
      if (off && a && !fullAccesses.includes(a.name)) fullAccesses.push(a.name);
    });
    const listFull = r.remaining <= 0;
    more.disabled = listFull;
    const text = listFull ? t("inviteMaxReached") : fullAccesses.length ? t("accessMaxReached", { names: fullAccesses.join(", ") }) : "";
    note.textContent = text;
    note.classList.toggle("hidden", !text);
    send.disabled = !r.ok;
    return r;
  };
  const addRow = () => {
    const row = el("div", { class: "invite-row" },
      el("input", { type: "text", maxlength: "60", autocomplete: "off", "aria-label": t("guestName"), placeholder: t("guestName") }),
      accesses.length ? el("div", { class: "chips" }, ...accesses.map((a) => el("label", { class: "check-chip" },
        el("input", { type: "checkbox", value: a.id }), el("span", { text: a.name })))) : null);
    row.addEventListener("input", refresh);
    row.addEventListener("change", refresh);
    rows.append(row);
    row.querySelector("input").focus();
  };
  const more = el("button", { type: "button", class: "ghost", onclick: () => { addRow(); refresh(); }, text: t("addRow") });
  const send = el("button", { type: "submit", class: "primary", text: t("sendForReview") });
  const form = el("form", { novalidate: true }, rows, more, note, msg, send);
  const close = openSheet(t("addGuests"), form);
  addRow();
  refresh();
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const people = draft();
    if (!people.length) return say("error", "errName");
    if (people.some((p) => cleanName(p.name) === null)) return say("error", "errName");
    if (!refresh().ok) return say("error", "invitesFull");
    send.disabled = true;
    try {
      const { ref, data } = await inviteBase(group);
      await setDoc(ref, {
        ...data,
        requestKind: "ADD",
        removeGuestKeys: "",
        submissionJson: JSON.stringify({ people: people.map((p) => ({ name: cleanName(p.name), access: p.access })) }),
      });
      say("success", "invitesSent");
      setTimeout(close, 1200);
    } catch (error) {
      console.warn("invite failed", error?.code);
      say("error", "errGeneric");
    } finally {
      send.disabled = false;
    }
  });
}

function confirmRemove(g, group) {
  const { msg, say } = formMessage();
  const yes = el("button", { type: "button", class: "danger", text: t("removeGuest") });
  const body = el("div", {}, el("p", { text: t("removeConfirm", { name: guestName(g) }) }), msg, yes);
  const close = openSheet(t("removeGuest"), body);
  yes.addEventListener("click", async () => {
    yes.disabled = true;
    try {
      const { ref, data } = await inviteBase(group);
      await setDoc(ref, { ...data, requestKind: "REMOVE", removeGuestKeys: String(g.guestKey || ""), submissionJson: "" });
      say("success", "invitesSent");
      setTimeout(close, 1200);
    } catch (error) {
      console.warn("removal failed", error?.code);
      say("error", "errGeneric");
      yes.disabled = false;
    }
  });
}

// ---------- Temporary guest list, one day at a time (spec 2026-11-26 guest list periods §6.2) ----------

/** Summary page of the days this account manages, or null. */
let guestListPage = null;
/** Account whose day pages are read. */
let guestListUid = "";
/** Day shown ("yyyymmdd"), its page (null: no page, an empty day) and whether it was read. */
let guestListDay = "";
let guestListDayPage = null;
let guestListDayRead = false;
/** Stops the watch of the day shown; set while one runs. */
let guestListDayStop = null;
/** The read of a listed day was refused: an error is shown, and it is read again when the summary changes. */
let guestListDayFailed = false;
/** Edits sent from this page and not answered yet, by edit id: { guestKey, reviewKey, dayKey, action }. */
let guestListPending = {};
/** Last refusal per day, shown under its list. */
let guestListErrors = {};
/** Search text per day, kept across renders. */
let guestListQuery = {};

function stopGuestListDay() {
  if (guestListDayStop) guestListDayStop();
  guestListDayStop = null;
}

function watchGuestList(uidAtStart) {
  guestListPage = null;
  guestListPending = {};
  guestListErrors = {};
  guestListUid = uidAtStart;
  stopGuestListDay();
  guestListDay = "";
  guestListDayPage = null;
  guestListDayRead = false;
  unsubscribers.push(stopGuestListDay);
  const ref = doc(db, "orgs", path.orgId, "guestListPortal", uidAtStart);
  unsubscribers.push(onSnapshot(ref, (snap) => {
    try {
      guestListPage = snap.exists() ? JSON.parse(snap.data().payload || "{}") : null;
    } catch {
      guestListPage = null;
    }
    keepGuestListDay();
    guestListChanged();
  }, () => {
    guestListPage = null;
    keepGuestListDay();
    guestListChanged();
  }));
}

/** Keeps the day shown while the summary still covers it, else shows the first covered day. */
function keepGuestListDay() {
  if (guestListDayMode(guestListPage) === "none") {
    stopGuestListDay();
    guestListDay = "";
    guestListDayPage = null;
    guestListDayRead = false;
    return;
  }
  const key = guestListDayChoosable(guestListPage, guestListDay) ? guestListDay : firstGuestListDay(guestListPage);
  const next = guestListDayNext(guestListDayListed(guestListPage, key), {
    changed: key !== guestListDay, watching: Boolean(guestListDayStop), failed: guestListDayFailed,
  });
  if (next !== "keep") watchGuestListDay(key);
}

/**
 * Follows the page of [key]. Only a day listed in the summary's daysWithContent has a page: any
 * other covered day is shown empty without a read. A refused read of a listed day is an error.
 */
function watchGuestListDay(key) {
  stopGuestListDay();
  if (key !== guestListDay) {
    guestListDay = key;
    guestListDayPage = null;
    guestListDayRead = false;
  }
  guestListDayFailed = false;
  if (!guestListDayListed(guestListPage, key)) {
    guestListDayPage = null;
    guestListDayRead = true;
    return;
  }
  const ref = doc(db, "orgs", path.orgId, "guestListPortalDays", `${guestListUid}_${key}`);
  const show = (page) => {
    if (guestListDay !== key) return;
    guestListDayPage = page;
    guestListDayRead = true;
    render();
  };
  guestListDayStop = onSnapshot(ref, (snap) => {
    let page = null;
    try {
      page = snap.exists() ? JSON.parse(snap.data().payload || "{}") : null;
    } catch {
      page = null;
    }
    show(page);
  }, () => {
    if (guestListDay !== key) return;
    guestListDayStop = null;
    guestListDayFailed = true;
    show(null);
  });
}

/** Shows the list of [key], then puts the focus back on [focusSelector] in the new section. */
function selectGuestListDay(key, focusSelector = "") {
  if (key === guestListDay || !guestListDayChoosable(guestListPage, key)) return;
  watchGuestListDay(key);
  render();
  if (focusSelector) (document.querySelector(focusSelector) || document.querySelector(".gl-day-pick"))?.focus();
}

/** The list may be all this account has: enter or leave the lists-only view, else just redraw. */
function guestListChanged() {
  const listsOnly = guestListOnly([], guestListPage);
  if (activeKind === "guestList" && !listsOnly) {
    activeKind = null;
    return showProfiles();
  }
  if (!activeKind && listsOnly && profilesSettled(pageStates()).done) return showNoProfile();
  render();
}

/** The space of an account whose only view is a granted guest list. */
function renderGuestListOnly() {
  $("dash-hello").textContent = t("guestListsHeading");
  $("dash-sub").textContent = String(guestListPage?.association || "");
  $("dash-sub").classList.add("assoc");
  const dash = $("dash");
  clear(dash);
  dash.className = "dash cols-1";
  appendGuestLists(dash);
}

const GUEST_LIST_REASONS = {
  NO_GRANT: "guestListNoGrant", NOT_FOUND: "guestListNotFound", ENTRY_USED: "guestListEntryUsed",
  NOT_PENDING: "guestListNotPending", OVER_LIMIT: "guestListOverLimit", DISABLED: "guestListDisabled", INVALID: "guestListFailed",
};

/** Sends one edit for the day of [view] and follows its answer until a device applied or refused it. */
async function sendGuestListEdit(view, fields) {
  const ref = doc(collection(db, "orgs", path.orgId, "guestListEdits"));
  const dayKey = String(view.dayKey || "");
  await setDoc(ref, {
    uid: portalUid,
    email: user.email,
    grantId: String(view.grantId || ""),
    dayKey,
    guestKey: "",
    firstName: "",
    lastName: "",
    listName: "",
    venueName: "",
    accessIds: [],
    status: "PENDING",
    createdAt: serverTimestamp(),
    ...fields,
  });
  guestListPending[ref.id] = { guestKey: String(fields.guestKey || ""), reviewKey: String(fields.reviewKey || ""), dayKey, action: String(fields.action || "") };
  render();
  const stop = onSnapshot(ref, (snap) => {
    const d = snap.data();
    if (!d || (d.status !== "DONE" && d.status !== "REJECTED")) return;
    stop();
    delete guestListPending[ref.id];
    if (d.status === "REJECTED") guestListErrors[dayKey] = GUEST_LIST_REASONS[d.reason] || "guestListFailed";
    // An addition on a day whose read was refused: try it again now.
    if (d.status === "DONE" && guestListDay === dayKey && guestListDayFailed) watchGuestListDay(dayKey);
    render();
  }, () => {});
  unsubscribers.push(stop);
}

/** " · venue" when the day covers one venue only. */
function venueSuffix(view) {
  return view.venueName ? ` · ${venueText(view.venueName)}` : "";
}

/** "Guest list of Saturday 5 December", from the day key, never from milliseconds. */
function dayTitle(view) {
  return t("guestListTitle", { date: dayKeyLabel(view.dayKey, locale()) }) + venueSuffix(view);
}

/**
 * What the section shows for the day chosen: the summary's cover of that day joined with the
 * day's page. It takes the place of the old per-date grant in every guest list window.
 */
function guestListView() {
  const key = guestListDay;
  const cover = coverOn(guestListPage, key);
  if (!cover) return null;
  const day = guestListDayPage && String(guestListDayPage.dayKey || key) === key ? guestListDayPage : null;
  const venueNames = (Array.isArray(day?.venueNames) ? day.venueNames : cover.venueNames).map(String);
  const lower = venueNames.map((v) => v.trim().toLowerCase());
  const accesses = (Array.isArray(guestListPage.accesses) ? guestListPage.accesses : [])
    .filter((a) => !lower.length || lower.includes(String(a.venueName || "").trim().toLowerCase()));
  return {
    grantId: String(day?.grantId || cover.grantId || ""),
    dayKey: key,
    venueName: venueNames.length === 1 ? venueNames[0] : "",
    venueNames,
    accesses,
    lists: Array.isArray(day?.lists) ? day.lists : [],
    guests: Array.isArray(day?.guests) ? day.guests : [],
    reviews: Array.isArray(day?.reviews) ? day.reviews : [],
    read: guestListDayRead,
    failed: guestListDayFailed,
  };
}

/** The days that have guests or requests, for the dots. */
function daysWithContent() {
  return new Set((Array.isArray(guestListPage?.daysWithContent) ? guestListPage.daysWithContent : []).map(String));
}

function contentDot(key, withContent) {
  return withContent.has(key) ? el("span", { class: "day-dot", "aria-hidden": "true" }) : null;
}

/** The day choice above the list: a button per day for a few near days, else previous, date, next. */
function guestListDayChoice(mode) {
  const withContent = daysWithContent();
  const lang = locale();
  if (mode === "chips") {
    return el("div", { class: "choice-row gl-days", role: "radiogroup", "aria-label": t("chooseDate") },
      ...coveredDayKeys(guestListPage).map((key) => {
        const on = key === guestListDay;
        return el("button", {
          type: "button", class: `choice${on ? " on" : ""}`, role: "radio", "aria-checked": String(on),
          "aria-label": dayKeyLabel(key, lang), "data-key": key,
          onclick: () => selectGuestListDay(key, `.gl-days [data-key="${key}"]`),
        }, el("span", { text: dayKeyLabel(key, lang, { weekday: "short", day: "numeric" }) }), contentDot(key, withContent));
      }));
  }
  const step = (dir, labelKey, text) => {
    const key = stepGuestListDay(guestListPage, guestListDay, dir);
    return el("button", {
      type: "button", class: "icon-btn gl-day-step", "aria-label": t(labelKey), title: t(labelKey), disabled: !key, "data-dir": String(dir), text,
      onclick: () => key && selectGuestListDay(key, `.gl-day-step[data-dir="${dir}"]:not([disabled])`),
    });
  };
  const label = dayKeyLabel(guestListDay, lang);
  return el("div", { class: "gl-day-nav" },
    step(-1, "previousDay", "‹"),
    el("button", { type: "button", class: "gl-day-pick", "aria-label": `${t("chooseDate")}, ${label}`, onclick: openGuestListCalendar },
      icon("calendar", 16), el("span", { text: label }), contentDot(guestListDay, withContent)),
    step(1, "nextDay", "›"));
}

/** A month calendar: only the days that may be chosen are buttons, days with guests carry a dot. */
function openGuestListCalendar() {
  const summary = guestListPage;
  const lang = locale();
  const withContent = daysWithContent();
  const today = String(summary?.todayKey || "");
  const keys = coveredDayKeys(summary);
  const unlimited = guestListDayMode(summary) === "calendar";
  const firstMonth = (unlimited ? today : keys[0] || today).slice(0, 6);
  const lastMonth = unlimited ? "" : (keys.at(-1) || today).slice(0, 6);
  // A week from Monday, for the weekday letters.
  const weekdays = dayKeyMonthGrid("20261201").weeks[1].map((k) => dayKeyLabel(k, lang, { weekday: "narrow" }));
  let month = guestListDay.slice(0, 6);
  let close = () => {};
  const body = el("div", { class: "gl-calendar" });
  const paint = (focusSelector = "") => {
    clear(body);
    const grid = dayKeyMonthGrid(month);
    const monthName = (m) => dayKeyLabel(`${m}01`, lang, { month: "long", year: "numeric" });
    const go = (target, dir) => el("button", {
      type: "button", class: "icon-btn", "aria-label": monthName(target), title: monthName(target), "data-dir": dir,
      disabled: dir === "-1" ? month <= firstMonth : Boolean(lastMonth) && month >= lastMonth,
      text: dir === "-1" ? "‹" : "›",
      onclick: () => { month = target; paint(`.gl-cal-head [data-dir="${dir}"]:not([disabled])`); },
    });
    body.append(
      el("div", { class: "gl-cal-head" }, go(grid.prev, "-1"), el("span", { class: "gl-cal-month", text: monthName(month) }), go(grid.next, "1")),
      el("div", { class: "gl-cal-grid" },
        ...weekdays.map((w) => el("span", { class: "gl-cal-weekday", "aria-hidden": "true", text: w })),
        ...grid.weeks.flat().map((key) => {
          if (!key) return el("span", { class: "gl-cal-day blank" });
          const number = String(Number(key.slice(6, 8)));
          if (!guestListDayChoosable(summary, key)) return el("span", { class: "gl-cal-day off", text: number });
          const on = key === guestListDay;
          return el("button", {
            type: "button", class: `gl-cal-day${on ? " on" : ""}${key === today ? " today" : ""}`,
            "aria-label": dayKeyLabel(key, lang), "aria-pressed": String(on),
            onclick: () => { close(); selectGuestListDay(key, ".gl-day-pick"); },
          }, el("span", { text: number }), contentDot(key, withContent));
        })));
    if (focusSelector) body.querySelector(focusSelector)?.focus();
  };
  paint();
  close = openSheet(t("chooseDate"), body);
}

function guestListRow(g, grant) {
  const name = guestName(g);
  const busy = Object.values(guestListPending).some((p) => p.dayKey === grant.dayKey && p.guestKey && p.guestKey === g.guestKey);
  const accessNames = Array.isArray(g.accessNames) ? g.accessNames : [];
  const phone = String(g.emergencyPhone || "").trim();
  const actions = !g.entryUsed && !busy ? el("div", { class: "row-actions" },
    el("button", { type: "button", class: "mini-btn", onclick: () => openGuestListEdit(g, grant) }, icon("edit", 14), el("span", { text: t("edit") })),
    el("button", { type: "button", class: "mini-btn danger-text", onclick: () => confirmGuestListDelete(g, grant), text: t("deleteGuest") })) : null;
  return el("li", { class: "gl-row" },
    el("div", { class: "grow" },
      el("div", { class: "gl-name", text: name || "-" }),
      el("div", { class: "meta-line", text: [accessNames.join(", "), phone].filter(Boolean).join(" · ") })),
    busy ? badge(t("inProgress"), "wait") : badge(g.entryUsed ? t("entered") : t("notEntered"), g.entryUsed ? "used" : ""),
    actions);
}

function guestListSection(view, mode) {
  const id = view.dayKey;
  const guests = view.guests;
  const counts = guestListCounts(guests);
  const card = tile("guest-list", mode === "single" ? dayTitle(view) : t("guestListTemporary") + venueSuffix(view), "list");
  const search = el("input", { type: "search", class: "gl-search", value: guestListQuery[id] || "", placeholder: t("searchGuests"), "aria-label": t("searchGuests") });
  const body = el("div", { class: "gl-body" });
  const fill = () => {
    clear(body);
    if (view.failed) return body.append(el("p", { class: "error", text: t("guestListDayFailed") }));
    if (!view.read) return body.append(el("p", { class: "empty", text: t("loading") }));
    if (!guests.length) return body.append(el("p", { class: "empty", text: t("noGuestsThatDay") }));
    const groups = guestListGroups(guests, search.value);
    if (!groups.length) body.append(el("p", { class: "empty", text: t("noGuestsYet") }));
    groups.forEach((grp) => body.append(
      el("h3", { class: "gl-list", text: [grp.listName || "-", view.venueName ? "" : venueText(grp.venueName)].filter(Boolean).join(" · ") }),
      el("ul", { class: "gl-rows" }, ...grp.guests.map((g) => guestListRow(g, view)))));
  };
  search.addEventListener("input", () => {
    guestListQuery[id] = search.value;
    fill();
  });
  // Additions have no row until a device applied them: say they are on their way.
  const adding = Object.values(guestListPending).some((p) => p.dayKey === id && p.action === "ADD");
  card.append(...[
    mode === "single" ? null : guestListDayChoice(mode),
    guests.length ? el("p", { class: "group-meta", text: t("guestListCount", { entered: counts.entered, total: counts.total }) }) : null,
    guestListReviews(view),
    el("div", { class: "gl-tools" }, search,
      el("button", { type: "button", class: "tonal", onclick: () => openGuestListAdd(view) }, icon("plus", 16), el("span", { text: t("addGuests") }))),
    adding ? el("p", { class: "gl-adding" }, badge(t("inProgress"), "wait")) : null,
    guestListErrors[id] ? el("p", { class: "error", text: t(guestListErrors[id]) }) : null,
    body,
  ].filter(Boolean));
  fill();
  return card;
}

// ---------- Guest requests to review (spec 2026-11-22 guest list review §6.1) ----------

/** "{n} people · form" or "Removal of {n} guests · from the portal". */
function reviewMeta(review) {
  const { count, sourceKey } = reviewSummary(review);
  const what = review.kind === "REMOVE"
    ? t(count === 1 ? "reviewRemovalOne" : "reviewRemoval", { n: count })
    : t(count === 1 ? "reviewPeopleOne" : "reviewPeople", { n: count });
  return `${what} · ${t(sourceKey)}`;
}

/** The card of the pending requests of a date, or null when there is none. */
function guestListReviews(grant) {
  const reviews = Array.isArray(grant.reviews) ? grant.reviews : [];
  if (!reviews.length) return null;
  const rows = reviews.map((review) => {
    const busy = Object.values(guestListPending).some((p) => p.dayKey === grant.dayKey && p.reviewKey && p.reviewKey === review.reviewKey);
    return el("li", {},
      el("button", { type: "button", class: "gl-review", disabled: busy, onclick: () => openGuestListReview(review, grant) },
        el("span", { class: "grow" },
          el("span", { class: "gl-name", text: reviewSummary(review).title || "-" }),
          el("span", { class: "meta-line", text: reviewMeta(review) })),
        busy ? badge(t("inProgress"), "wait") : null));
  });
  return el("div", { class: "gl-reviews" },
    el("h3", { class: "gl-reviews-title", text: reviews.length === 1 ? t("reviewsHeadingOne") : t("reviewsHeading", { n: reviews.length }) }),
    el("ul", { class: "gl-review-rows" }, ...rows));
}

/** One person of a request: name and the accesses of its venue. */
function reviewPersonCard(grant, venue, person, renumber) {
  const card = el("div", { class: "person-card" },
    el("div", { class: "person-head" },
      el("span", { class: "person-title" }),
      el("button", { type: "button", class: "icon-btn person-remove", "aria-label": t("removePerson"), text: "✕",
        onclick: () => { card.remove(); renumber(); } })),
    el("label", {}, el("span", { text: t("guestName") }),
      el("input", { value: String(person.name || ""), maxlength: "60", autocomplete: "off", "data-role": "name" })),
    accessBoxes(grant, venue, Array.isArray(person.accessIds) ? person.accessIds.map(String) : []));
  return card;
}

/** The window of one request: what it asks, then "Refuse" and "Accept". */
function openGuestListReview(review, grant) {
  const isAdd = review.kind !== "REMOVE";
  const { title } = reviewSummary(review);
  const rows = [
    ...(String(review.listName || "").trim() ? [[t("listLabel"), String(review.listName).trim()]] : []),
    ...(review.venueName ? [[t("venueLabel"), venueText(review.venueName)]] : []),
  ];
  const details = rows.length ? el("div", { class: "dialog-block" }, kv(rows)) : null;
  const { msg, say } = formMessage();
  const refuse = el("button", { type: "button", class: "ghost", text: t("refuse") });
  const accept = el("button", { type: "submit", class: "primary", text: t("accept") });
  const blocks = [];
  let people = null;
  let phone = null;
  let email = null;
  let notes = null;
  if (isAdd) {
    people = el("div", { class: "person-cards" });
    const renumber = () => {
      const cards = Array.from(people.children);
      cards.forEach((c, i) => {
        c.querySelector(".person-title").textContent = t("personN", { n: i + 1 });
        c.querySelector(".person-remove").classList.toggle("hidden", cards.length === 1);
      });
      more.classList.toggle("hidden", cards.length >= MAX_REVIEW_PEOPLE);
    };
    const add = (person) => people.append(reviewPersonCard(grant, review.venueName, person, renumber));
    const more = el("button", { type: "button", class: "ghost add-person", onclick: () => {
      add({ name: "", accessIds: [] });
      renumber();
      people.lastElementChild.querySelector("[data-role=name]").focus();
    } }, icon("plus", 16), el("span", { text: t("addRow") }));
    const list = Array.isArray(review.people) && review.people.length ? review.people : [{ name: "", accessIds: [] }];
    list.forEach(add);
    renumber();
    // A portal request takes the contact of its invite on the device, so it is shown but not editable.
    const locked = review.source === "PORTAL";
    phone = el("input", { type: "tel", maxlength: "32", autocomplete: "off", readonly: locked, value: String(review.emergencyPhone || ""), placeholder: locked ? "" : t("optional") });
    email = el("input", { type: "email", maxlength: "254", autocomplete: "off", readonly: locked, value: String(review.contactEmail || ""), placeholder: locked ? "" : t("optional") });
    notes = el("textarea", { rows: "3", maxlength: String(MAX_GUEST_NOTES), placeholder: t("guestNotesHint") });
    notes.value = String(review.notes || "");
    blocks.push(
      el("div", { class: "dialog-block" }, el("h3", { class: "block-title", text: t("guestsLabel") }), people, more),
      el("div", { class: "dialog-block" }, el("h3", { class: "block-title", text: t("listContact") }),
        el("label", {}, el("span", { text: t("phone") }), phone),
        el("label", {}, el("span", { text: t("email") }), email)),
      el("div", { class: "dialog-block" }, el("label", {}, el("span", { text: t("notesOptional") }), notes)));
  } else {
    const names = Array.isArray(review.removeGuests) ? review.removeGuests : [];
    blocks.push(el("div", { class: "dialog-block" },
      el("h3", { class: "block-title", text: t(names.length === 1 ? "reviewRemovalOne" : "reviewRemoval", { n: names.length }) }),
      el("ul", { class: "gl-rows" }, ...names.map((g) => el("li", { class: "gl-row" }, el("div", { class: "gl-name", text: String(g.name || "-") }))))));
  }
  const form = el("form", { novalidate: true, class: "gl-add" },
    el("p", { class: "gl-sheet-date" }, icon("calendar", 16), el("span", { text: dayTitle(grant) })),
    details, ...blocks, msg,
    el("div", { class: "btn-row" }, refuse, accept));
  const close = openSheet(title || t("guestsLabel"), form);
  const busy = (on) => { refuse.disabled = on; accept.disabled = on; };
  const send = async (fields, done) => {
    busy(true);
    try {
      await sendGuestListEdit(grant, fields);
      done();
    } catch (error) {
      console.warn("guest list review failed", error?.code);
      say("error", "errGeneric");
      busy(false);
    }
  };
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    let fields = guestListReviewEdit({ review, accept: true });
    if (isAdd) {
      const tel = phone.value.trim();
      const mail = email.value.trim();
      if (!phone.readOnly && tel && cleanPhone(tel) === null) return say("error", "errPhone");
      if (!email.readOnly && mail && !(mail.length <= 254 && EMAIL_RE.test(mail.toLowerCase()))) return say("error", "errEmail");
      if (notes.value.trim().length > MAX_GUEST_NOTES) return say("error", "notesTooLong");
      fields = guestListReviewEdit({
        review, accept: true,
        people: Array.from(people.children).map((card) => ({ name: card.querySelector("[data-role=name]").value, accessIds: tickedAccess(card) })),
        contactEmail: email.value, phone: phone.value, notes: notes.value,
      });
      if (!fields) return say("error", "errName");
    }
    send(fields, close);
  });
  refuse.addEventListener("click", () => {
    const confirm = formMessage();
    const yes = el("button", { type: "button", class: "danger", text: t("refuse") });
    const closeConfirm = openSheet(t("refuse"), el("div", {}, el("p", { text: t("refuseConfirm") }), confirm.msg, yes));
    yes.addEventListener("click", async () => {
      yes.disabled = true;
      try {
        await sendGuestListEdit(grant, guestListReviewEdit({ review, accept: false }));
        closeConfirm();
        close();
      } catch (error) {
        console.warn("guest list review failed", error?.code);
        confirm.say("error", "errGeneric");
        yes.disabled = false;
      }
    });
  });
}

/** The temporary guest list, under everything else: one day at a time. */
function appendGuestLists(dash) {
  const mode = guestListDayMode(guestListPage);
  const view = mode === "none" ? null : guestListView();
  if (!view) return;
  dash.append(el("section", { class: "managed full" }, guestListSection(view, mode)));
}

/** Access boxes of [venue], ticked for [selected]. */
function accessBoxes(grant, venue, selected = []) {
  const list = (Array.isArray(grant.accesses) ? grant.accesses : [])
    .filter((a) => !venue || String(a.venueName || "").toLowerCase() === String(venue).toLowerCase());
  return el("div", { class: "chips gl-access" }, ...list.map((a) => el("label", { class: "check-chip" },
    el("input", { type: "checkbox", value: a.id, checked: selected.includes(a.id) }), el("span", { text: a.name }))));
}

function tickedAccess(node) {
  return Array.from(node.querySelectorAll("input[type=checkbox]:checked")).map((c) => c.value);
}

/** The account's own phone and address, for the "Use mine" shortcuts. */
function myContact() {
  const phone = ["volunteer", "guest"].map((k) => String(pages[k]?.data?.phone || "").trim()).find(Boolean) || "";
  return { phone, email: String(user?.email || "").trim().toLowerCase() };
}

/** A row of pill buttons where one is chosen; [onPick] gets the value. */
function choiceRow(options, value, onPick) {
  const row = el("div", { class: "choice-row", role: "radiogroup" });
  const paint = (v) => row.querySelectorAll("button").forEach((b) => {
    const on = b.dataset.value === v;
    b.classList.toggle("on", on);
    b.setAttribute("aria-checked", String(on));
  });
  options.forEach((o) => row.append(el("button", {
    type: "button", class: "choice", role: "radio", "data-value": o.value,
    onclick: () => { paint(o.value); onPick(o.value); },
  }, o.icon ? icon(o.icon, 14) : null, el("span", { text: o.label }))));
  paint(value);
  return row;
}

/** An optional field with a "Use mine" shortcut, hidden when the account has no such value. */
function fieldWithMine(labelKey, input, mine) {
  const use = mine ? el("button", { type: "button", class: "use-mine", text: t("useMine"), onclick: () => { input.value = mine; input.focus(); } }) : null;
  return el("label", { class: "field-mine" },
    el("span", { class: "field-head" }, el("span", { text: t(labelKey) }), use),
    input);
}

function openGuestListAdd(grant) {
  const lists = Array.isArray(grant.lists) ? grant.lists : [];
  const accesses = Array.isArray(grant.accesses) ? grant.accesses : [];
  // The venues of the day when it covers some only, else every venue and those of the accesses.
  const allVenues = !(Array.isArray(grant.venueNames) && grant.venueNames.length);
  const venues = grant.venueName ? [] : allVenues ? [...new Set(accesses.map((a) => a.venueName).filter(Boolean))] : grant.venueNames;
  const NEW = "__new__";
  let choice = lists.length ? "0" : NEW;
  let newVenue = allVenues ? "" : venues[0] || "";
  const target = () => {
    if (choice === NEW) return { name: newName.value, venue: grant.venueName || newVenue, isNew: true };
    const l = lists[Number(choice)];
    return { name: l?.name || "", venue: l?.venueName || grant.venueName || "", isNew: false };
  };

  // List: the existing lists of the date, or a new one.
  const newName = el("input", { maxlength: "80", autocomplete: "off", placeholder: t("listNameHint") });
  const venuePick = venues.length
    ? el("div", {}, el("span", { class: "sub-label", text: t("venueLabel") }),
      choiceRow([...(allVenues ? [{ value: "", label: t("allVenues") }] : []), ...venues.map((v) => ({ value: v, label: v }))], newVenue, (v) => { newVenue = v; refresh(); }))
    : null;
  const newBox = el("div", { class: "gl-new" },
    el("label", {}, el("span", { text: t("listNameLabel") }), newName), venuePick);
  const listPick = choiceRow([
    ...lists.map((l, i) => ({ value: String(i), label: grant.venueName || !l.venueName ? l.name : `${l.name} · ${l.venueName}`, icon: "list" })),
    { value: NEW, label: t("newList"), icon: "plus" },
  ], choice, (v) => { choice = v; refresh(); if (v === NEW) newName.focus(); });

  // People: one box each, with its own accesses.
  const people = el("div", { class: "person-cards" });
  const accessFor = (venue) => accesses.filter((a) => !venue || String(a.venueName || "").toLowerCase() === String(venue).toLowerCase());
  const paintAccess = (card) => {
    const holder = card.querySelector(".person-access");
    const ticked = new Set(tickedAccess(holder));
    clear(holder);
    const offered = accessFor(target().venue);
    if (!offered.length) return;
    holder.append(el("span", { class: "sub-label", text: t("accessLabel") }),
      el("div", { class: "chips" }, ...offered.map((a) => el("label", { class: "check-chip" },
        el("input", { type: "checkbox", value: a.id, checked: ticked.has(a.id) }), el("span", { text: a.name })))));
  };
  const renumber = () => {
    const cards = Array.from(people.children);
    cards.forEach((c, i) => {
      c.querySelector(".person-title").textContent = t("personN", { n: i + 1 });
      c.querySelector(".person-remove").classList.toggle("hidden", cards.length === 1);
    });
    send.textContent = t(cards.length === 1 ? "addOneGuest" : "addNGuests", { n: cards.length });
  };
  const addPerson = () => {
    const first = el("input", { maxlength: "60", autocomplete: "off", "data-role": "first" });
    const card = el("div", { class: "person-card" },
      el("div", { class: "person-head" },
        el("span", { class: "person-title" }),
        el("button", { type: "button", class: "icon-btn person-remove", "aria-label": t("removePerson"), text: "✕",
          onclick: () => { card.remove(); renumber(); } })),
      el("div", { class: "row-2" },
        el("label", {}, el("span", { text: t("firstName") }), first),
        el("label", {}, el("span", { text: t("lastNameOptional") }), el("input", { maxlength: "60", autocomplete: "off", "data-role": "last" }))),
      el("div", { class: "person-access" }));
    people.append(card);
    paintAccess(card);
    renumber();
    first.focus();
  };
  const more = el("button", { type: "button", class: "ghost add-person", onclick: addPerson }, icon("plus", 16), el("span", { text: t("addPerson") }));

  // Contact of a new list, with the account's own values one tap away.
  const mine = myContact();
  const phone = el("input", { type: "tel", maxlength: "32", autocomplete: "off", placeholder: t("optional") });
  const email = el("input", { type: "email", maxlength: "254", autocomplete: "off", placeholder: t("optional") });
  const contactBox = el("div", { class: "dialog-block" },
    el("h3", { class: "block-title", text: t("listContact") }),
    el("p", { class: "block-note", text: t("listContactNote") }),
    fieldWithMine("phone", phone, mine.phone),
    fieldWithMine("email", email, mine.email));
  const notes = el("textarea", { rows: "3", maxlength: String(MAX_GUEST_NOTES), placeholder: t("guestNotesHint") });

  const { msg, say } = formMessage();
  const send = el("button", { type: "submit", class: "primary" });
  const refresh = () => {
    newBox.classList.toggle("hidden", choice !== NEW);
    contactBox.classList.toggle("hidden", choice !== NEW);
    Array.from(people.children).forEach(paintAccess);
  };
  const form = el("form", { novalidate: true, class: "gl-add" },
    el("p", { class: "gl-sheet-date" }, icon("calendar", 16), el("span", { text: dayTitle(grant) })),
    el("div", { class: "dialog-block" }, el("h3", { class: "block-title", text: t("listLabel") }), listPick, newBox),
    el("div", { class: "dialog-block" }, el("h3", { class: "block-title", text: t("guestsLabel") }), people, more),
    contactBox,
    el("div", { class: "dialog-block" }, el("label", {}, el("span", { text: t("notesOptional") }), notes)),
    msg, send);
  addPerson();
  refresh();
  const close = openSheet(t("addGuests"), form);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const where = target();
    const result = guestListAddEdits({
      people: Array.from(people.children).map((card) => ({
        firstName: card.querySelector("[data-role=first]").value,
        lastName: card.querySelector("[data-role=last]").value,
        accessIds: tickedAccess(card),
      })),
      listName: where.name, venueName: where.venue, newList: where.isNew,
      phone: phone.value, contactEmail: email.value, notes: notes.value,
    });
    if (result.error) return say("error", result.error);
    send.disabled = true;
    try {
      for (const edit of result.edits) await sendGuestListEdit(grant, edit);
      close();
    } catch (error) {
      console.warn("guest list add failed", error?.code);
      say("error", "errGeneric");
      send.disabled = false;
    }
  });
}

function openGuestListEdit(g, grant) {
  const first = el("input", { value: g.firstName || "", maxlength: "60" });
  const last = el("input", { value: g.lastName || "", maxlength: "60" });
  const boxes = accessBoxes(grant, g.venueName, Array.isArray(g.accessIds) ? g.accessIds : []);
  const { msg, say } = formMessage();
  const save = el("button", { type: "submit", class: "primary", text: t("save") });
  const form = el("form", { novalidate: true },
    el("div", { class: "row-2" },
      el("label", {}, el("span", { text: t("firstName") }), first),
      el("label", {}, el("span", { text: t("lastName") }), last)),
    boxes, msg, save);
  const close = openSheet(t("editGuest"), form);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const firstName = first.value.trim() ? cleanName(first.value) : "";
    const lastName = last.value.trim() ? cleanName(last.value) : "";
    if (firstName === null || lastName === null) return say("error", "errName");
    save.disabled = true;
    try {
      await sendGuestListEdit(grant, { action: "UPDATE", guestKey: String(g.guestKey || ""), firstName, lastName, accessIds: tickedAccess(boxes) });
      close();
    } catch (error) {
      console.warn("guest list edit failed", error?.code);
      say("error", "errGeneric");
      save.disabled = false;
    }
  });
}

function confirmGuestListDelete(g, grant) {
  const { msg, say } = formMessage();
  const yes = el("button", { type: "button", class: "danger", text: t("deleteGuest") });
  const close = openSheet(t("deleteGuest"), el("div", {}, el("p", { text: t("deleteConfirm", { name: guestName(g) }) }), msg, yes));
  yes.addEventListener("click", async () => {
    yes.disabled = true;
    try {
      await sendGuestListEdit(grant, { action: "DELETE", guestKey: String(g.guestKey || "") });
      close();
    } catch (error) {
      console.warn("guest list delete failed", error?.code);
      say("error", "errGeneric");
      yes.disabled = false;
    }
  });
}

/** Buttons to move between the profiles of one account, shown only when there are several. */
/** Personal profiles in the selector; the lists page only when the account has nothing else. */
function profileChoices(available) {
  const { personal, managed } = profilesLayout(available);
  return personal.length ? personal : managed ? ["temporary"] : [];
}

/** The round button at the top right: the volunteer's photo or initials; opens "My account". */
function renderAvatarBtn() {
  const btn = $("avatar-btn");
  clear(btn);
  btn.style.backgroundImage = "";
  if (projection && activeKind !== "temporary" && activeKind !== "guestList") {
    if (photoUrl && /^(https?:)\/\//.test(photoUrl)) btn.style.backgroundImage = `url("${photoUrl.replace(/"/g, "%22")}")`;
    else btn.textContent = initials();
  } else {
    btn.append(icon("user", 18));
  }
  btn.classList.remove("hidden");
}

/** Where the sliding thumb of the profile switch last stood, to glide from there. */
let switchThumb = null;

function renderSwitch() {
  const box = $("profile-switch");
  clear(box);
  const available = profileChoices(profilesSettled(pageStates()).available);
  if (available.length < 2) {
    box.classList.add("hidden");
    return;
  }
  box.setAttribute("aria-label", t("profileSwitch"));
  const thumb = el("span", { class: "switch-thumb", "aria-hidden": "true" });
  box.append(thumb);
  available.forEach((kind) => {
    box.append(el("button", {
      type: "button",
      class: `switch-btn${kind === activeKind ? " on" : ""}`,
      "aria-pressed": kind === activeKind ? "true" : "false",
      onclick: () => selectProfile(kind),
      text: t(PROFILE_LABELS[kind]),
    }));
  });
  box.classList.remove("hidden");
  // The thumb glides from the last choice to the new one.
  requestAnimationFrame(() => {
    const on = box.querySelector(".switch-btn.on");
    if (!on) return;
    const to = { left: on.offsetLeft, width: on.offsetWidth };
    if (switchThumb && !REDUCED_MOTION.matches) {
      thumb.style.transition = "none";
      thumb.style.transform = `translateX(${switchThumb.left}px)`;
      thumb.style.width = `${switchThumb.width}px`;
      void thumb.offsetWidth;
      thumb.style.transition = "";
    }
    thumb.style.transform = `translateX(${to.left}px)`;
    thumb.style.width = `${to.width}px`;
    box.classList.add("ready");
    switchThumb = to;
  });
}

function dateBadge(millis, soon = false) {
  const d = new Date(Number(millis));
  return el("div", { class: `date-badge${soon ? " soon" : ""}` },
    // Digits only: some languages add a day word ("21日") that would not fit the badge.
    el("div", { class: "d", text: String(d.getDate()).padStart(2, "0") }),
    el("div", { class: "m", text: new Intl.DateTimeFormat(locale(), { month: "short" }).format(d).replace(".", "") }));
}

function shiftMeta(s) {
  const date = new Date(Number(s.date));
  const rawDay = new Intl.DateTimeFormat(locale(), { weekday: "long" }).format(date);
  const weekday = rawDay.charAt(0).toUpperCase() + rawDay.slice(1);
  const year = date.getFullYear() !== new Date().getFullYear() ? String(date.getFullYear()) : "";
  return [
    [weekday, year].filter(Boolean).join(" "),
    venueText(s.venueName),
    s.shiftTime ? t(`shift${s.shiftTime}`) : "",
  ].filter(Boolean).join(" · ");
}

function gainLines(shift) {
  const lines = (Array.isArray(shift.gains) ? shift.gains : []).map(gainsText).filter(Boolean);
  if (!lines.length) return [];
  return [
    el("div", { class: "gains-label", text: t("shiftGains") }),
    ...lines.map((text) => el("div", { class: "gains-line", text })),
  ];
}

function upcomingCards(list) {
  const grid = el("div", { class: "upcoming-grid" });
  list.forEach((s) => {
    grid.append(el("div", { class: "upcoming-card" },
      dateBadge(s.date, true),
      el("div", { class: "grow" },
        el("div", { class: "title", text: s.jobTypeName }),
        el("div", { class: "meta-line", text: shiftMeta(s) }),
        ...gainLines(s))));
  });
  return grid;
}

function upcomingTile(view) {
  const list = view.upcoming;
  if (!list.length) return null;
  const action = list.length > 1 ? seeAll(t("upcoming"), () => upcomingCards(list)) : null;
  const card = tile("upcoming", t("upcoming"), "calendar", { action });
  card.append(upcomingCards(list.slice(0, 1)));
  return card;
}

function shiftList(view) {
  const box = el("div", {});
  const ul = el("ul", { class: "list shift-list" });
  view.past.forEach((s) => {
    ul.append(el("li", {},
      dateBadge(s.date),
      el("div", { class: "grow" },
        el("div", { class: "title", text: s.jobTypeName }),
        el("div", { class: "meta-line", text: shiftMeta(s) }))));
  });
  box.append(ul);
  if (view.moreShifts > 0) box.append(el("p", { class: "small-note", text: t("moreShifts", { n: view.moreShifts }) }));
  return box;
}

function historyTile(view) {
  const action = view.past.length ? seeAll(t("history"), () => shiftList(view)) : null;
  const card = tile("history", t("history"), "clock", { action });
  if (view.totalShifts > 0 || view.lastShiftAt) {
    card.append(el("div", { class: "stat-row" },
      el("div", { class: "stat" },
        (() => {
          const node = el("div", { class: "value" });
          countTo(node, "totalShifts", view.totalShifts, (n) => String(Math.round(n)));
          return node;
        })(),
        el("div", { class: "label", text: t("totalShifts") })),
      el("div", { class: "stat" },
        // This year's date without the year, as in the mockup ("16.12").
        el("div", { class: "value", text: view.lastShiftAt ? fmtDate(view.lastShiftAt).replace(new RegExp(`[./ ]+${new Date().getFullYear()}$`), "") : "-" }),
        el("div", { class: "label", text: t("lastShift") }))));
  } else if (!view.past.length) {
    card.append(el("p", { class: "empty", text: t("noShifts") }));
  }
  return card;
}

// ---------- "My account" window (details, password, data) ----------

/** The team's devices publish whether profile photos are on; the Storage rules refuse uploads otherwise. */
function photosEnabled() {
  return branding?.photosEnabled === true;
}

/**
 * The profile photo in large, opened from the photo of "My account". When photos are on, a new
 * one can be picked here; `onSave` receives the JPEG and sends it with the profile.
 */
function openPhotoViewer(onSave) {
  let blob = null;
  let previewUrl = "";
  const big = avatar();
  big.classList.add("avatar-big");
  const msg = el("p", { class: "hidden", role: "status" });
  const file = el("input", { type: "file", accept: "image/*", class: "hidden" });
  const choose = el("button", { type: "button", class: "ghost", text: t(photoUrl ? "changePhoto" : "choosePhoto") });
  const save = el("button", { type: "button", class: "primary hidden", text: t("save") });
  const close = el("button", { type: "button", class: "icon-btn", "aria-label": t("close"), text: "✕" });
  const dialog = el("dialog", { class: "sheet photo-view" },
    el("div", { class: "sheet-head" }, el("h2", { text: t("stepPhoto") }), close),
    el("div", { class: "sheet-body" }, big, msg,
      onSave ? el("div", { class: "photo-actions" }, choose, save, file) : null));
  choose.addEventListener("click", () => file.click());
  file.addEventListener("change", async () => {
    msg.className = "hidden";
    const picked = file.files && file.files[0];
    file.value = "";
    if (!picked) return;
    const fail = (key) => {
      msg.className = "error";
      msg.textContent = t(key);
    };
    if (picked.type && !picked.type.startsWith("image/")) return fail("notImage");
    try {
      blob = await toJpeg(picked);
    } catch {
      return fail("unreadable");
    }
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    previewUrl = URL.createObjectURL(blob);
    big.textContent = "";
    big.style.backgroundImage = `url("${previewUrl}")`;
    choose.textContent = t("changePhoto");
    save.classList.remove("hidden");
  });
  save.addEventListener("click", () => {
    const picked = blob;
    closeAnimated(dialog);
    if (picked) onSave(picked);
  });
  close.addEventListener("click", () => closeAnimated(dialog));
  dialog.addEventListener("click", (event) => { if (event.target === dialog) closeAnimated(dialog); });
  dialog.addEventListener("close", () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    dialog.remove();
  });
  // Inside "My account", so it opens above it.
  ($("account-dialog").open ? $("account-dialog") : document.body).append(dialog);
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "");
}

function profileForm(onDone) {
  const p = projection;
  const first = el("input", { value: p.firstName || "", maxlength: "60", autocomplete: "given-name" });
  const last = el("input", { value: p.lastName || "", maxlength: "60", autocomplete: "family-name" });
  const phone = el("input", { type: "tel", value: p.phone || "", maxlength: "32", autocomplete: "tel" });
  // Guests have no gender. A page without one starts on "Choose…" and must pick before saving.
  const gender = activeKind === "guest" ? null : el("select", { class: "field" },
    el("option", { value: "", text: t("genderChoose") }),
    ...GENDERS.map((g) => el("option", { value: g, text: t(`gender${g}`) })));
  if (gender) gender.value = GENDERS.includes(p.gender) ? p.gender : "";
  const msg = el("p", { class: "hidden", role: "status" });
  const save = el("button", { type: "submit", class: "primary", text: t("save") });
  const say = (cls, key) => {
    msg.className = cls;
    msg.textContent = t(key);
  };
  // A photo picked in the large view (openPhotoViewer); it leaves with the next successful send.
  let photoBlob = null;
  const form = el("form", { novalidate: true },
    el("div", { class: "row-2" },
      el("label", {}, el("span", { text: t("firstName") }), first),
      el("label", {}, el("span", { text: t("lastName") }), last)),
    gender
      ? el("div", { class: "row-2" },
        el("label", {}, el("span", { text: t("phone") }), phone),
        el("label", {}, el("span", { text: t("gender") }), gender))
      : el("label", {}, el("span", { text: t("phone") }), phone),
    msg,
    save);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    form.querySelectorAll("[aria-invalid]").forEach((n) => n.removeAttribute("aria-invalid"));
    const firstName = cleanName(first.value);
    const lastName = cleanName(last.value);
    const phoneValue = cleanPhone(phone.value);
    const fail = (key, input) => {
      say("error", key);
      input.setAttribute("aria-invalid", "true");
      input.focus();
    };
    if (!firstName) return fail("errName", first);
    if (!lastName) return fail("errName", last);
    if (!phoneValue) return fail("errPhone", phone);
    if (gender && !GENDERS.includes(gender.value)) return fail("errGender", gender);
    const type = requestType("PROFILE");
    if (isWaiting(requests[type])) return fail("profilePending", first);
    if (requestCooldownMinutes(type) > 0) return fail("profileWait", first);
    save.disabled = true;
    const blob = photosEnabled() ? photoBlob : null;
    if (blob) {
      try {
        const upload = storageRef(storage, `orgs/${path.orgId}/portalPhotoUploads/${portalUid}.jpg`);
        await uploadBytes(upload, blob, { contentType: "image/jpeg" });
      } catch (error) {
        console.warn("photo upload failed", error?.code);
        say("error", "photoUploadFailed");
        save.disabled = false;
        return;
      }
    }
    try {
      await sendRequest(type, {
        firstName,
        lastName,
        phone: phoneValue,
        ...(gender ? { gender: gender.value } : {}),
        ...(blob ? { photo: true } : {}),
      });
      photoBlob = null;
      say("success", "profileSent");
      onDone?.();
    } catch (error) {
      console.warn("profile request failed", error?.code);
      say("error", String(error?.code).includes("permission-denied") ? "profileWait" : "errGeneric");
    } finally {
      save.disabled = false;
    }
  });
  /** Sends the profile as filled in, with this new photo. */
  form.sendPhoto = (blob) => {
    photoBlob = blob;
    form.requestSubmit();
  };
  return form;
}

// ---------- Volunteer certificate (spec 2026-11-22 §4) ----------

/** Redraws the open certificate sheet when the page or one of the requests changes. */
let certificateRefresh = null;
const CERTIFICATE_REASONS = {
  NOT_ALLOWED: "certReasonNotAllowed",
  NO_TEMPLATE: "certReasonNoTemplate",
  NO_ACCESS: "certReasonNoAccess",
  NO_EMAIL: "certReasonNoEmail",
  NOTHING_TO_CERTIFY: "certReasonNothing",
  SEND_FAILED: "certReasonSendFailed",
  // The project-wide mail cap is reached (Cloud Functions MAIL_PER_HOUR, MAIL_PER_DAY).
  RATE: "mailRate",
  INVALID: "certReasonInvalid",
};

function todayIso() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/**
 * Request sheet: a full last name first when the page only has an initial (a PROFILE request,
 * then the sheet waits for the page to publish it), then the period and the job types.
 * Devices never take CERTIFICATE_EMAIL, so a request stuck in PROCESSING is sent again from here
 * once the rules allow it (5 minutes, and the 10 minutes between two requests).
 */
function openCertificateSheet() {
  const body = el("div", { class: "cert-sheet" });
  openSheet(t("certTitle"), body);
  const types = Array.isArray(projection?.certificate?.types) ? projection.certificate.types : [];
  let selection = defaultSelection(types);
  const period = defaultPeriod(types, todayIso());
  let step = "";
  let nameSent = false;
  let nameMsg = null;
  let refreshPeriod = () => {};

  const dialog = body.closest("dialog");
  const draw = () => {
    if (!dialog?.isConnected) {
      certificateRefresh = null;
      return;
    }
    const profile = requests.PROFILE;
    const wantName = needsFullName(projection?.lastName);
    // After sending the name, wait for the page to publish it (like the profile form does).
    const waitingName = wantName && nameSent && profile?.status !== "REJECTED";
    const wanted = !wantName ? "period" : waitingName ? "name-wait" : "name";
    if (wanted === step) {
      if (wanted === "period") refreshPeriod();
      return;
    }
    step = wanted;
    clear(body);
    if (wanted === "period") drawPeriod();
    else if (wanted === "name-wait") body.append(el("p", { class: "notice", role: "status", text: t("certNamePending") }));
    else drawName();
  };
  certificateRefresh = draw;
  dialog?.addEventListener("close", () => {
    if (certificateRefresh === draw) certificateRefresh = null;
  });

  function drawName() {
    const nameInput = el("input", { maxlength: "60", autocomplete: "family-name" });
    // A PROFILE request needs a phone: ask for it here when the page has none that passes the profile check.
    const knownPhone = cleanPhone(projection?.phone);
    const phoneInput = knownPhone ? null : el("input", { type: "tel", maxlength: "32", autocomplete: "tel" });
    nameMsg = el("p", { class: "hidden", role: "status" });
    const save = el("button", { type: "submit", class: "primary", text: t("save") });
    const form = el("form", { novalidate: true },
      el("label", {}, el("span", { text: t("certNameLabel") }), nameInput),
      phoneInput ? el("label", {}, el("span", { text: t("phone") }), phoneInput) : null,
      el("p", { class: "small-note", text: t("certNameWhy") }),
      nameMsg,
      save);
    const say = (cls, key) => {
      nameMsg.className = cls;
      nameMsg.textContent = t(key);
    };
    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      nameInput.removeAttribute("aria-invalid");
      phoneInput?.removeAttribute("aria-invalid");
      const lastName = cleanName(nameInput.value);
      if (!lastName || needsFullName(lastName)) {
        nameInput.setAttribute("aria-invalid", "true");
        return say("error", "errName");
      }
      const phone = knownPhone ?? cleanPhone(phoneInput.value);
      if (!phone) {
        phoneInput.setAttribute("aria-invalid", "true");
        return say("error", "errPhone");
      }
      if (isWaiting(requests.PROFILE)) return say("error", "profilePending");
      if (requestCooldownMinutes("PROFILE") > 0) return say("error", "profileWait");
      const fields = profileFields(cleanName(projection?.firstName), lastName, phone);
      if (!fields) return say("error", "errGeneric");
      save.disabled = true;
      try {
        await sendRequest("PROFILE", fields);
        nameSent = true;
        draw();
      } catch (error) {
        console.warn("profile request failed", error?.code);
        say("error", String(error?.code).includes("permission-denied") ? "profileWait" : "errGeneric");
        save.disabled = false;
      }
    });
    body.append(form);
    if (requests.PROFILE?.status === "REJECTED" && millisOf(requests.PROFILE.requestedAt) > Date.now() - 86_400_000) say("error", "profileRejected");
  }

  function drawPeriod() {
    const today = todayIso();
    const from = el("input", { type: "date", value: period.from, max: today });
    const to = el("input", { type: "date", value: period.to, max: today });
    const groups = el("div", { class: "cert-groups" });
    const send = el("button", { type: "button", class: "primary", text: t("certSend") });
    const status = el("div", { role: "status" });
    let sending = false;
    let failure = "";
    const boxes = new Map();
    const inPeriod = () => typesInPeriod(types, from.value, to.value);
    const effective = () => new Set([...selection].filter((name) => inPeriod().has(name)));

    const update = () => {
      const inside = inPeriod();
      for (const [name, { input, label }] of boxes) {
        const available = inside.has(name);
        input.disabled = !available;
        input.checked = available && selection.has(name);
        label.classList.toggle("off", !available);
      }
      const r = requests.CERTIFICATE_EMAIL;
      const state = certificateNotice(r);
      const waiting = state === "waiting" || state === "review";
      const cooldown = requestCooldownMinutes("CERTIFICATE_EMAIL");
      clear(status);
      if (state === "waiting") {
        status.append(el("p", { class: "notice", text: t("certPending") }));
      } else if (state === "review") {
        status.append(el("p", { class: "notice", text: t("certReview") }));
      } else if (state === "sent") {
        status.append(el("p", { class: "success", text: t("certSent", { email: projection?.email || user.email }) }));
      } else if (state === "refused") {
        // The note is typed by the team: plain text only.
        status.append(el("p", { class: "error", text: t("certRefused") }));
        const note = refusalNote(r);
        if (note) status.append(el("p", { class: "cert-note", text: note }));
      } else if (state === "failed" && r.status === "REJECTED") {
        status.append(el("p", { class: "error", text: t(CERTIFICATE_REASONS[r.reason] || "certReasonFailed") }));
      } else if (state === "failed" && r.status !== "REJECTED") {
        status.append(el("p", { class: "notice", text: t("certStale") }));
      }
      if (failure) status.append(el("p", { class: "error", text: t(failure, { n: 10 }) }));
      if (cooldown > 0 && !waiting) status.append(el("p", { class: "small-note", text: t("certWait", { n: cooldown }) }));
      const valid = periodValid(from.value, to.value, todayIso());
      if (!valid) status.append(el("p", { class: "error", text: t("certReasonInvalid") }));
      const chosen = effective();
      send.disabled = sending || waiting || cooldown > 0 || !valid || !canSend(chosen, inside) || chosen.size > 50;
    };

    for (const group of groupTypes(types)) {
      const list = el("div", { class: "cert-types" });
      for (const type of group.types) {
        const input = el("input", { type: "checkbox" });
        input.addEventListener("change", () => {
          if (input.checked) selection.add(type.name);
          else selection.delete(type.name);
          update();
        });
        const label = el("label", { class: "check-chip" }, input, el("span", { text: type.name }));
        boxes.set(type.name, { input, label });
        list.append(label);
      }
      groups.append(el("div", { class: "cert-group" },
        el("h3", { text: t(`certCat${group.category}`) }), list));
    }
    const setAll = (on) => {
      selection = on ? new Set(types.map((x) => x.name)) : new Set();
      update();
    };
    from.addEventListener("change", update);
    to.addEventListener("change", update);
    send.addEventListener("click", async () => {
      const fields = requestFields(from.value, to.value, effective());
      if (!periodValid(from.value, to.value, todayIso()) || !canSend(effective(), inPeriod())) return;
      sending = true;
      failure = "";
      update();
      try {
        await sendRequest("CERTIFICATE_EMAIL", fields);
      } catch (error) {
        console.warn("certificate request failed", error?.code);
        failure = String(error?.code).includes("permission-denied") ? "certWait" : "errGeneric";
      } finally {
        sending = false;
        update();
      }
    });
    body.append(
      el("div", { class: "row-2" },
        el("label", {}, el("span", { text: t("certFrom") }), from),
        el("label", {}, el("span", { text: t("certTo") }), to)),
      el("div", { class: "cert-bulk" },
        el("button", { type: "button", class: "link-btn", onclick: () => setAll(true), text: t("certAll") }),
        el("button", { type: "button", class: "link-btn", onclick: () => setAll(false), text: t("certNone") })),
      groups,
      status,
      send);
    refreshPeriod = update;
    update();
  }

  draw();
}

function passwordForm() {
  const current = el("input", { type: "password", autocomplete: "current-password", maxlength: "128" });
  const next = el("input", { type: "password", autocomplete: "new-password", maxlength: "128" });
  const next2 = el("input", { type: "password", autocomplete: "new-password", maxlength: "128" });
  const msg = el("p", { class: "hidden", role: "status" });
  const btn = el("button", { type: "submit", class: "ghost", text: t("changePassword") });
  const form = el("form", { novalidate: true },
    el("label", {}, el("span", { text: t("currentPassword") }), current),
    el("div", { class: "row-2" },
      el("label", {}, el("span", { text: t("newPassword") }), next),
      el("label", {}, el("span", { text: t("passwordConfirm") }), next2)),
    el("p", { class: "hint", text: t("passwordHint") }),
    msg,
    btn);
  const say = (cls, key) => {
    msg.className = cls;
    msg.textContent = t(key);
  };
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const problem = passwordProblem(next.value, user.email);
    if (problem) return say("error", problem);
    if (next.value !== next2.value) return say("error", "errPasswordMatch");
    btn.disabled = true;
    try {
      await reauthenticateWithCredential(user, EmailAuthProvider.credential(user.email, current.value));
      await updatePassword(user, next.value);
      current.value = next.value = next2.value = "";
      say("success", "passwordChanged");
    } catch (error) {
      const key = authErrorKey(error);
      say("error", key === "errSignIn" ? "errCurrentPassword" : key);
    } finally {
      btn.disabled = false;
    }
  });
  return form;
}

/** NoctuSpace-Temps: the look chooser, kept out of the way at the bottom of "My account". */
function openStyles() {
  const account = $("account-dialog");
  if (account.open) account.close();
  openStylePicker({ t, onChange: () => { if (document.body.classList.contains("dash-open")) render(); } });
}

function stylePickerLink() {
  return el("button", { type: "button", class: "link-btn nst-link", onclick: openStyles }, t("nstTitle"));
}

function openAccountDialog() {
  const dialog = $("account-dialog");
  const body = $("account-body");
  clear(body);
  googleMsg = null;
  googleBox = null;
  if (activeKind === "temporary" || activeKind === "guestList") {
    // Read-only page: the password of the account and signing out, nothing else.
    body.append(
      el("section", { class: "dialog-section" },
        el("h3", { text: t("changePassword") }),
        passwordForm()),
      el("section", { class: "dialog-section quiet" },
        stylePickerLink(),
        el("p", { class: "small-note", text: t("signedInAs", { email: user.email }) }),
        el("button", { type: "button", class: "ghost", onclick: () => doSignOut(), text: t("signOut") })));
    $("account-title").textContent = t("account");
    if (typeof dialog.showModal === "function") dialog.showModal();
    else dialog.setAttribute("open", "");
    return;
  }
  googleBox = el("section", { class: "dialog-section hidden" });
  const form = profileForm();
  const p = projection || {};
  const fullName = `${p.firstName || ""} ${p.lastName || ""}`.trim();
  body.append(...[
    // What the home page showed before (spec 2026-12-20): photo, name, e-mail and the date of
    // birth, which the form below cannot change.
    el("section", { class: "dialog-section account-summary" },
      el("div", { class: "profile-top" },
        // The photo opens in large; that is also where a new one is chosen.
        el("button", { type: "button", class: "avatar-open", "aria-label": t("stepPhoto"),
          onclick: () => openPhotoViewer(photosEnabled() ? (blob) => form.sendPhoto(blob) : null) }, avatar()),
        el("div", {}, el("p", { class: "profile-name", text: fullName }), el("p", { class: "profile-sub", text: p.email || user.email }))),
      activeKind === "guest" ? null : kv([[t("dateOfBirth"), fmtIsoDate(p.dateOfBirth)]])),
    el("section", { class: "dialog-section" },
      el("h3", { text: t("myInfo") }),
      form),
    // The password belongs to the e-mail sign-in; a Google session cannot change it.
    isGoogleUser(user) ? null : el("details", { class: "dialog-section fold" },
      el("summary", {}, icon("shield", 16), el("span", { text: t("changePassword") })),
      passwordForm()),
    googleBox,
    el("section", { class: "dialog-section quiet" },
      activeKind === "volunteer" && projection?.certificate?.types?.length
        ? el("button", { type: "button", class: "link-btn", onclick: openCertificateSheet }, t("certLink"))
        : null,
      el("button", { type: "button", class: "link-btn", onclick: exportData }, t("exportData")),
      el("p", { class: "small-note", text: t("exportHint") }),
      stylePickerLink(),
      el("p", { class: "small-note", text: t("signedInAs", { email: user.email }) }),
      el("button", { type: "button", class: "ghost", onclick: () => doSignOut(), text: t("signOut") })),
  ].filter(Boolean));
  $("account-title").textContent = t("account");
  if (typeof dialog.showModal === "function") dialog.showModal();
  else dialog.setAttribute("open", "");
  // After opening: the Google section prepares its sign-in instance only while the window is open.
  renderGoogleBox();
}

function exportData() {
  const guest = activeKind === "guest";
  const data = {
    exportedAt: new Date().toISOString(),
    organization: path.orgId,
    account: { email: user.email },
    [guest ? "guest" : "volunteer"]: projection,
  };
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const a = el("a", { href: url, download: guest ? "my-guest-data.json" : "my-volunteer-data.json" });
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}

function renderDashboard() {
  if (!user || !activeKind) return;
  // The certificate sheet, when open, follows the page (name published) and its requests.
  certificateRefresh?.();
  renderSwitch();
  renderAvatarBtn();
  if (activeKind === "guestList") return renderGuestListOnly();
  if (activeKind === "temporary") return renderGroups();
  if (!projection) return;
  $("dash-hello").textContent = t("hello", { name: projection.firstName || "" });
  // The association is in the top bar on wide screens; phones show it above the greeting.
  $("dash-sub").textContent = projection.association || "";
  $("dash-sub").classList.add("assoc");
  const dash = $("dash");
  clear(dash);
  if (activeKind === "guest") {
    renderGuest(dash);
    appendManagedLists(dash);
    appendGuestLists(dash);
    appendUpdatedNote(dash);
    ensurePhoto();
    return;
  }
  const view = portalView(projection, Date.now());
  const tiles = {
    account: accountTile(),
    benefits: benefitsTile(view),
    wallet: walletTile(),
    upcoming: upcomingTile(view),
    history: historyTile(view),
  };
  const col = (...names) => el("div", { class: "col" }, names.map((n) => tiles[n]).filter(Boolean));
  const columns = layoutColumns();
  dash.className = `dash cols-${columns}`;
  if (columns === 1) dash.append(col("benefits", "upcoming", "wallet", "history", "account"));
  else if (columns === 2) dash.append(col("benefits", "account"), col("upcoming", "wallet", "history"));
  else dash.append(col("benefits", "account"), col("upcoming", "history"), col("wallet"));
  enterDash(dash);
  appendManagedLists(dash);
  appendGuestLists(dash);
  appendUpdatedNote(dash);
  ensurePhoto();
}

/** When the page was last published, quiet at the very bottom. */
function appendUpdatedNote(dash) {
  if (projectionUpdatedAt) dash.append(el("p", { class: "updated-note", text: t("updatedAgo", { ago: ago(projectionUpdatedAt) }) }));
}

function renderGuest(dash) {
  const tiles = {
    account: accountTile(),
    benefits: guestBenefitsTile(),
    wallet: projection.wallet ? walletTile() : null,
  };
  const col = (...names) => el("div", { class: "col" }, names.map((n) => tiles[n]).filter(Boolean));
  if (layoutColumns() === 1) {
    dash.className = "dash cols-1";
    dash.append(col("benefits", "wallet", "account"));
  } else if (tiles.wallet) {
    dash.className = "dash cols-2";
    dash.append(col("benefits", "account"), col("wallet"));
  } else {
    dash.className = "dash cols-2";
    dash.append(col("benefits"), col("account"));
  }
  enterDash(dash);
}

/** The home blocks rise in one after the other, once per profile shown (not on every refresh). */
let enteredKind = "";
function enterDash(dash) {
  const first = enteredKind !== activeKind;
  enteredKind = activeKind;
  if (!first || REDUCED_MOTION.matches) return;
  dash.querySelectorAll(".card").forEach((card, i) => card.style.setProperty("--i", String(i)));
  dash.classList.add("enter");
  setTimeout(() => dash.classList.remove("enter"), 1400);
}

const MEDIA_2 = window.matchMedia("(min-width: 760px)");
const MEDIA_3 = window.matchMedia("(min-width: 1100px)");

function layoutColumns() {
  if (MEDIA_3.matches) return 3;
  return MEDIA_2.matches ? 2 : 1;
}

// ---------- Installed from the browser menu ("Add to Home Screen") ----------

function isStandalone() {
  return window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
}

/** Installed app: staying signed in is the expected default (the user can still untick it). */
function rememberDefault() {
  const stored = localStorage.getItem(REMEMBER_KEY);
  return stored === null ? isStandalone() : stored === "1";
}

// ---------- Boot ----------

function bindStatic() {
  $("view-signin").addEventListener("submit", onSignIn);
  $("google-btn").addEventListener("click", onGoogleSignIn);
  // Applied right away, so the Google popup can open without waiting on anything after the click.
  $("remember").addEventListener("change", () => {
    const remember = $("remember").checked;
    localStorage.setItem(REMEMBER_KEY, remember ? "1" : "0");
    setPersistence(auth, remember ? browserLocalPersistence : browserSessionPersistence).catch(() => {});
  });
  $("view-reset").addEventListener("submit", onReset);
  $("to-reset").addEventListener("click", () => {
    $("reset-email").value = $("signin-email").value;
    $("reset-done").classList.add("hidden");
    setError("reset-error");
    showView("view-reset");
  });
  $("reset-back").addEventListener("click", () => showView("view-signin"));
  document.querySelectorAll("[data-signout]").forEach((b) => b.addEventListener("click", () => doSignOut()));
  document.querySelectorAll(".pw-toggle").forEach((btn) => {
    btn.addEventListener("click", () => {
      const input = $(btn.dataset.target);
      input.type = input.type === "password" ? "text" : "password";
      btn.classList.toggle("on", input.type === "text");
    });
  });
  $("verify-resend").addEventListener("click", async (event) => {
    event.currentTarget.disabled = true;
    try {
      await sendEmailVerification(user, { url: location.href.split("#")[0] });
      $("verify-notice").textContent = t("resent");
    } catch (error) {
      $("verify-notice").textContent = t(authErrorKey(error));
    }
    $("verify-notice").classList.remove("hidden");
    setTimeout(() => { $("verify-resend").disabled = false; }, 30_000);
  });
  $("verify-check").addEventListener("click", async () => {
    await user.reload().catch(() => {});
    if (auth.currentUser?.emailVerified) {
      await onUser(auth.currentUser);
    } else {
      $("verify-notice").textContent = t("notVerifiedYet");
      $("verify-notice").classList.remove("hidden");
    }
  });
  $("pending-refresh").addEventListener("click", async () => {
    if (!user) return;
    claimSentAt = 0;
    await onUser(user);
  });
  ["pointerdown", "keydown", "scroll", "touchstart"].forEach((type) =>
    window.addEventListener(type, armIdleTimer, { passive: true }));
  [MEDIA_2, MEDIA_3].forEach((m) => m.addEventListener("change", () => render()));
  $("avatar-btn").addEventListener("click", openAccountDialog);
  // The NoctuSpace mark of the top bar is the sign-in wordmark, drawn once.
  const mark = document.querySelector("#view-signin .ns-mark")?.cloneNode(true);
  if (mark) {
    mark.removeAttribute("role");
    mark.removeAttribute("aria-label");
    $("brand-mark").append(mark);
  }
  // Five quick presses on the NoctuSpace logo also open the look chooser.
  armSecret($("brand-mark"), openStyles);
  armSecret(document.querySelector("#view-signin .brand-title"), openStyles);
  $("account-close").addEventListener("click", () => closeAnimated($("account-dialog")));
  // Closing "My account" stops a link in progress and drops the second Auth instance.
  $("account-dialog").addEventListener("close", () => {
    googleBox = null;
    disposeLinkSession();
    linking = false;
  });
  $("account-dialog").addEventListener("click", (event) => {
    // A click on the backdrop (outside the panel) closes the window.
    if (event.target === $("account-dialog")) closeAnimated($("account-dialog"));
  });
  // Keep "updated … ago" fresh.
  setInterval(() => render(), 60_000);
}

async function main() {
  $("remember").checked = rememberDefault();
  bindLanguageSelect($("lang"), () => {
    if (auth) auth.languageCode = authLang();
    if (user?.email) $("verify-body").textContent = t("verifyBody", { email: user.email });
    renderBranding();
    renderPending();
    renderGoogleWait();
    render();
    renderGoogleBox();
    if (!$("view-offline").classList.contains("hidden")) renderOffline();
  });
  registerWorker();
  path = parseOrgPath("v", false);
  if (!path) {
    // Opened from the home-screen icon (/v/): go back to the organisation last used here.
    const last = localStorage.getItem(LAST_ORG_KEY) || "";
    if (/^[A-Za-z0-9_-]{1,64}$/.test(last)) return location.replace(`/v/${encodeURIComponent(last)}`);
    // An app installed before the per-organisation manifest opens on /v/ with empty storage: say
    // how to fix it instead of claiming the space is closed.
    document.querySelector('#view-disabled [data-i18n="disabledBody"]')?.setAttribute("data-i18n", "noOrgInLink");
    applyStaticI18n();
    return showView("view-disabled");
  }
  localStorage.setItem(LAST_ORG_KEY, path.orgId);
  // An installed app (Safari "Add to Home Screen" / "Add to Dock") starts with empty storage, so
  // the manifest itself must point at this organisation: served under /v/<org>/, its relative
  // start_url resolves to /v/<org>/.
  document.querySelector('link[rel="manifest"]')?.setAttribute("href", `/v/${encodeURIComponent(path.orgId)}/manifest.webmanifest`);
  if (!navigator.onLine && readCachedQr(path.orgId)) return showOfflineUntilOnline();
  let app;
  try {
    const config = await loadConfig(t("hostingError"));
    // authDomain is this site: Hosting serves /__/auth/ itself, so the Google popup and its frame
    // stay on this origin instead of firebaseapp.com. The emulator keeps its own handler.
    firebaseConfig = isLocalDev() ? config : { ...config, authDomain: location.host };
    app = initializeApp(firebaseConfig);
  } catch (error) {
    // fetch rejects with a TypeError when the network is down.
    if (error instanceof TypeError && readCachedQr(path.orgId)) return showOfflineUntilOnline();
    $("disabled-error").textContent = error.message;
    $("disabled-error").classList.remove("hidden");
    return showView("view-disabled");
  }
  const remember = rememberDefault();
  // The popup resolver is for "Sign in with Google"; its frame comes from authDomain (this site).
  auth = initializeAuth(app, {
    persistence: remember ? browserLocalPersistence : browserSessionPersistence,
    popupRedirectResolver: browserPopupRedirectResolver,
  });
  db = getFirestore(app);
  storage = getStorage(app);
  if (isLocalDev()) {
    connectAuthEmulator(auth, `http://${location.hostname}:${EMULATOR_PORTS.auth}`, { disableWarnings: true });
    connectFirestoreEmulator(db, location.hostname, EMULATOR_PORTS.firestore);
    connectStorageEmulator(storage, location.hostname, EMULATOR_PORTS.storage);
  }
  auth.languageCode = authLang();
  bindStatic();
  const open = await loadBranding();
  renderBranding();
  applyStaticI18n();
  if (open === null && readCachedQr(path.orgId)) return showOfflineUntilOnline();
  if (!open) return showView("view-disabled");
  onAuthStateChanged(auth, (next) => {
    onUser(next).catch((error) => console.error("portal state failed", error));
  });
}

main();
