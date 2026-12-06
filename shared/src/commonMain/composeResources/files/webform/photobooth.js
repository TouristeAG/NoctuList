import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getFirestore,
  connectFirestoreEmulator,
  doc,
  getDoc,
  setLogLevel,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";
import { applyStaticI18n, currentLang, setLang, t } from "./photobooth-i18n.js?v=pb-1";
import { EMULATOR_PORTS, isLocalDev, loadConfig, parseOrgPath } from "./firebase-env.js?v=mist-1";
import {
  asMillis,
  bucketAllowed,
  cleanOrgName,
  cleanPhotos,
  fileNameFrom,
  formatUntil,
  linkState,
  photoUrl,
  validLinkId,
} from "./photobooth-common.js?v=pb-1";

// The download page of a PhotoBooth link (/b/{orgId}/{linkId}). Every failure ends on the same
// neutral card, and nothing here ever names the link, the organisation or a photo address in the
// console or in web storage.

const ROW_UNIT = 2; // px, matches grid-auto-rows in photobooth.css
const MAX_TIMER = 60 * 60 * 1000;
const PAUSE_BETWEEN_DOWNLOADS = 700;

const loadingEl = document.getElementById("state-loading");
const closedEl = document.getElementById("state-closed");
const galleryEl = document.getElementById("gallery");
const orgEl = document.getElementById("org");
const untilEl = document.getElementById("until");
const gridEl = document.getElementById("grid");
const hintEl = document.getElementById("hint");
const allBtn = document.getElementById("download-all");
const langEl = document.getElementById("lang");
const viewerEl = document.getElementById("viewer");
const stageEl = document.getElementById("viewer-stage");
const viewerImg = document.getElementById("viewer-img");
const closeBtn = document.getElementById("viewer-close");
const prevBtn = document.getElementById("viewer-prev");
const nextBtn = document.getElementById("viewer-next");
const viewerDownloadBtn = document.getElementById("viewer-download");
const counterEl = document.getElementById("viewer-counter");

const touch = window.matchMedia("(pointer: coarse)").matches;

let link = null; // { orgId, bucket, host, until, photos }
let tiles = []; // { item, button, img, missing }
let closed = false;
let expiryTimer = 0;
let viewerIndex = -1;
let lastFocus = null;
let savedScroll = 0;
let busy = false;

class HttpError extends Error {}

function show(el) {
  [loadingEl, closedEl, galleryEl].forEach((node) => node.classList.add("hidden"));
  el.classList.remove("hidden");
}

/** The one ending for every failure: nothing about why, and no photo left on the page. */
function closePage() {
  closed = true;
  clearTimeout(expiryTimer);
  if (viewerIndex >= 0) closeViewer(false);
  viewerImg.removeAttribute("src");
  gridEl.replaceChildren();
  tiles = [];
  link = null;
  show(closedEl);
  refreshTitle();
}

function refreshTitle() {
  document.title = t(closed ? "closedTitle" : "title");
}

function stillOpen() {
  if (closed || !link) return false;
  if (Date.now() >= link.until) {
    closePage();
    return false;
  }
  return true;
}

function watchExpiry() {
  clearTimeout(expiryTimer);
  if (!stillOpen()) return;
  // Long timers overflow (and sleep in background tabs): wake up at most every hour and check again.
  expiryTimer = setTimeout(watchExpiry, Math.min(link.until - Date.now(), MAX_TIMER));
}

function fullUrl(i) {
  return photoUrl(link.bucket, link.orgId, link.photos[i].id, false, link.host);
}

function thumbUrl(i) {
  return photoUrl(link.bucket, link.orgId, link.photos[i].id, true, link.host);
}

// ---------- Texts ----------

function altFor(i) {
  return t("photoAlt", { n: i + 1, total: link.photos.length });
}

function renderTexts() {
  applyStaticI18n();
  refreshTitle();
  if (!link) return;
  untilEl.textContent = t("until", { date: formatUntil(link.until, currentLang()) });
  allBtn.textContent = t(link.photos.length > 1 ? "downloadAll" : "download");
  tiles.forEach((tile, i) => {
    if (tile.missing) tile.missing.textContent = t("missing");
    else tile.img.alt = altFor(i);
  });
  if (viewerIndex >= 0) {
    viewerImg.alt = altFor(viewerIndex);
    viewerEl.setAttribute("aria-label", altFor(viewerIndex));
  }
}

function bindLanguage() {
  langEl.value = setLang(currentLang());
  applyStaticI18n();
  langEl.addEventListener("change", () => {
    setLang(langEl.value);
    renderTexts();
  });
}

// ---------- Grid ----------

function markMissing(i) {
  const tile = tiles[i];
  if (!tile || tile.missing) return;
  if (i === 0) {
    closePage();
    return;
  }
  const missing = document.createElement("span");
  missing.className = "pb-missing";
  missing.textContent = t("missing");
  tile.img.replaceWith(missing);
  tile.missing = missing;
  tile.button.disabled = true;
  layoutGrid();
}

function buildGrid() {
  tiles = link.photos.map((photo, i) => {
    const item = document.createElement("li");
    item.className = "pb-item";
    const button = document.createElement("button");
    button.type = "button";
    button.className = "pb-print";
    button.style.setProperty("--ratio", `${photo.w} / ${photo.h}`);
    const img = document.createElement("img");
    img.width = photo.w;
    img.height = photo.h;
    img.loading = "lazy";
    img.decoding = "async";
    img.draggable = false;
    img.alt = altFor(i);
    img.addEventListener("error", () => markMissing(i), { once: true });
    img.src = thumbUrl(i);
    button.append(img);
    button.addEventListener("click", () => openViewer(i));
    item.append(button);
    return { item, button, img, missing: null };
  });
  gridEl.replaceChildren(...tiles.map((tile) => tile.item));
  gridEl.classList.toggle("pb-single", tiles.length === 1);
}

/** Masonry: each print spans as many small rows as its real height needs, in reading order. */
function layoutGrid() {
  if (!tiles.length) return;
  // Rows have no gap of their own: the space under each print equals the space between columns.
  const gap = parseFloat(getComputedStyle(gridEl).columnGap) || 0;
  tiles.forEach(({ item }) => {
    const height = item.firstElementChild.getBoundingClientRect().height;
    item.style.gridRowEnd = `span ${Math.max(1, Math.ceil((height + gap) / ROW_UNIT))}`;
  });
}

// ---------- Full-screen view ----------

function focusables() {
  return [closeBtn, prevBtn, viewerDownloadBtn, nextBtn].filter((el) => !el.disabled && !el.hidden);
}

function showViewerPhoto(i) {
  viewerIndex = i;
  const thumb = thumbUrl(i);
  const full = fullUrl(i);
  viewerImg.classList.remove("pb-failed");
  viewerImg.alt = altFor(i);
  viewerImg.src = thumb;
  viewerEl.setAttribute("aria-label", altFor(i));
  counterEl.textContent = `${i + 1} / ${link.photos.length}`;
  counterEl.hidden = link.photos.length < 2;
  // The thumbnail shows at once; the full photo replaces it when it has arrived.
  const loader = new Image();
  loader.referrerPolicy = "no-referrer";
  loader.onload = () => {
    if (!closed && viewerIndex === i) viewerImg.src = full;
  };
  loader.src = full;
  const several = link.photos.length > 1;
  prevBtn.hidden = !several;
  nextBtn.hidden = !several;
  prevBtn.disabled = i === 0;
  nextBtn.disabled = i === link.photos.length - 1;
  if (document.activeElement && document.activeElement.disabled) viewerDownloadBtn.focus();
}

function openViewer(i) {
  if (!stillOpen() || tiles[i].missing) return;
  // The print itself, not activeElement: Safari does not focus a button on click.
  lastFocus = tiles[i].button;
  savedScroll = window.scrollY;
  document.documentElement.classList.add("pb-locked");
  viewerEl.classList.remove("hidden");
  showViewerPhoto(i);
  viewerDownloadBtn.focus();
}

function closeViewer(restoreFocus = true) {
  viewerEl.classList.add("hidden");
  viewerImg.removeAttribute("src");
  viewerIndex = -1;
  document.documentElement.classList.remove("pb-locked");
  window.scrollTo(0, savedScroll);
  if (restoreFocus && lastFocus && document.contains(lastFocus)) lastFocus.focus({ preventScroll: true });
  lastFocus = null;
}

function step(delta) {
  const next = viewerIndex + delta;
  if (next < 0 || next >= link.photos.length) return;
  showViewerPhoto(next);
}

function bindViewer() {
  closeBtn.addEventListener("click", () => closeViewer());
  prevBtn.addEventListener("click", () => step(-1));
  nextBtn.addEventListener("click", () => step(1));
  viewerDownloadBtn.addEventListener("click", () => downloadOne(viewerIndex, viewerDownloadBtn));
  viewerImg.addEventListener("error", () => {
    if (viewerImg.getAttribute("src")) viewerImg.classList.add("pb-failed");
  });
  viewerEl.addEventListener("click", (event) => {
    if (event.target === viewerEl || event.target === stageEl) closeViewer();
  });
  let startX = null;
  stageEl.addEventListener("touchstart", (event) => {
    startX = event.touches.length === 1 ? event.touches[0].clientX : null;
  }, { passive: true });
  stageEl.addEventListener("touchend", (event) => {
    if (startX === null) return;
    const dx = event.changedTouches[0].clientX - startX;
    startX = null;
    if (Math.abs(dx) > 60) step(dx < 0 ? 1 : -1);
  });
  document.addEventListener("keydown", (event) => {
    if (viewerIndex < 0) return;
    if (event.key === "Escape") {
      event.preventDefault();
      closeViewer();
    } else if (event.key === "ArrowLeft") {
      step(-1);
    } else if (event.key === "ArrowRight") {
      step(1);
    } else if (event.key === "Tab") {
      const list = focusables();
      const at = list.indexOf(document.activeElement);
      event.preventDefault();
      const next = at < 0 ? 0 : (at + (event.shiftKey ? -1 : 1) + list.length) % list.length;
      list[next].focus();
    }
  });
}

// ---------- Downloads ----------

async function fetchFile(i) {
  // A rejected fetch (no CORS on the bucket) throws a TypeError; a refusal from Storage is an HttpError.
  const response = await fetch(fullUrl(i), { credentials: "omit", cache: "no-store", referrerPolicy: "no-referrer" });
  if (!response.ok) throw new HttpError();
  const blob = await response.blob();
  return new File([blob], fileNameFrom(response.headers.get("content-disposition"), i + 1), { type: "image/jpeg" });
}

/** On a phone, the share sheet is what leads to the photo library. */
async function share(files) {
  if (!touch || !navigator.canShare || !navigator.share) return false;
  try {
    if (!navigator.canShare({ files })) return false;
    await navigator.share({ files });
    return true;
  } catch (error) {
    // Closing the sheet is an answer; anything else (the tap is too old for a sheet) falls back.
    return Boolean(error && error.name === "AbortError");
  }
}

function saveFile(file) {
  const url = URL.createObjectURL(file);
  const a = document.createElement("a");
  a.href = url;
  a.download = file.name;
  a.hidden = true;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

/** The file is stored as an attachment: following its address downloads it and stays here. */
function followAttachment(i) {
  const a = document.createElement("a");
  a.href = fullUrl(i);
  a.rel = "noreferrer noopener";
  a.hidden = true;
  document.body.append(a);
  a.click();
  a.remove();
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function withBusy(button, labelKey, work) {
  if (busy || !stillOpen()) return;
  busy = true;
  const label = button.querySelector("[data-i18n]") || button;
  const previous = label.textContent;
  label.textContent = t("preparing");
  button.disabled = true;
  button.setAttribute("aria-busy", "true");
  try {
    await work();
  } catch {
    /* Nothing to say beyond what the page already shows. */
  } finally {
    busy = false;
    button.disabled = false;
    button.removeAttribute("aria-busy");
    label.textContent = labelKey ? t(labelKey) : previous;
    stillOpen();
  }
}

function downloadOne(i, button) {
  return withBusy(button, "download", async () => {
    let file;
    try {
      file = await fetchFile(i);
    } catch (error) {
      if (!(error instanceof HttpError) && stillOpen()) followAttachment(i);
      return;
    }
    if (!stillOpen()) return;
    if (!(await share([file]))) saveFile(file);
  });
}

function downloadAll() {
  const key = link.photos.length > 1 ? "downloadAll" : "download";
  return withBusy(allBtn, key, async () => {
    const wanted = tiles.map((tile, i) => (tile.missing ? -1 : i)).filter((i) => i >= 0);
    const results = await Promise.allSettled(wanted.map((i) => fetchFile(i)));
    if (!stillOpen()) return;
    const refused = results.some((r) => r.status === "rejected" && !(r.reason instanceof HttpError));
    if (refused) {
      for (const [n, i] of wanted.entries()) {
        if (!stillOpen()) return;
        if (n > 0) await pause(PAUSE_BETWEEN_DOWNLOADS);
        followAttachment(i);
      }
      return;
    }
    const files = results.filter((r) => r.status === "fulfilled").map((r) => r.value);
    if (!files.length || (await share(files))) return;
    for (const [n, file] of files.entries()) {
      if (!stillOpen()) return;
      if (n > 0) await pause(PAUSE_BETWEEN_DOWNLOADS);
      saveFile(file);
    }
  });
}

// ---------- Start ----------

async function readLink(path) {
  setLogLevel("silent");
  const config = await loadConfig();
  const app = initializeApp(config);
  const db = getFirestore(app);
  const local = isLocalDev();
  if (local) connectFirestoreEmulator(db, location.hostname, EMULATOR_PORTS.firestore);
  const snap = await getDoc(doc(db, "orgs", path.orgId, "photoBoothLinks", path.id));
  const data = snap.exists() ? snap.data() : null;
  if (linkState(data, Date.now()) !== "open" || !bucketAllowed(data.bucket, config)) return null;
  return {
    orgId: path.orgId,
    bucket: data.bucket,
    host: local ? `http://${location.hostname}:${EMULATOR_PORTS.storage}` : undefined,
    until: asMillis(data.expiresAtMillis),
    photos: cleanPhotos(data),
    orgName: cleanOrgName(data),
  };
}

async function main() {
  bindLanguage();
  const path = parseOrgPath("b");
  if (!path || !validLinkId(path.id)) {
    closePage();
    return;
  }
  try {
    link = await readLink(path);
  } catch {
    link = null;
  }
  if (!link) {
    closePage();
    return;
  }
  if (link.orgName) {
    orgEl.textContent = link.orgName;
    orgEl.classList.remove("hidden");
  }
  hintEl.classList.toggle("hidden", !touch);
  buildGrid();
  bindViewer();
  allBtn.addEventListener("click", downloadAll);
  renderTexts();
  show(galleryEl);
  layoutGrid();
  new ResizeObserver(() => layoutGrid()).observe(gridEl);
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") stillOpen();
  });
  watchExpiry();
}

main();
