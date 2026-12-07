import { applyStaticI18n, currentLang, setLang, t } from "./photobooth-i18n.js?v=pb-2";
import { EMULATOR_PORTS, SDK, isLocalDev, loadConfig, parseOrgPath } from "./firebase-env.js?v=mist-1";
import {
  asMillis,
  bucketAllowed,
  buttonMode,
  cleanOrgName,
  cleanPhotos,
  everyPhotoMissing,
  fileNameFrom,
  formatUntil,
  linkState,
  photoUrl,
  safePath,
} from "./photobooth-common.js?v=pb-3";

// The download page of a PhotoBooth link (/b/{orgId}/{linkId}). Every failure ends on the same
// neutral card, and nothing here ever names the link, the organisation or a photo address in the
// console or in web storage. The Firebase SDK is imported inside main(), so even a failed import of
// it ends on that card.

const ROW_UNIT = 2; // px, matches grid-auto-rows in photobooth.css
const MAX_TIMER = 60 * 60 * 1000;
const PAUSE_BETWEEN_DOWNLOADS = 700;
const FETCH_TIMEOUT = 45_000;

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
const statusEl = document.getElementById("status");
const viewerStatusEl = document.getElementById("viewer-status");

const touch = window.matchMedia("(pointer: coarse)").matches;
// On a phone the share sheet is what leads to the photo library.
const canShareFiles = touch && typeof navigator.share === "function" && typeof navigator.canShare === "function";

let link = null; // { orgId, bucket, host, until, photos }
let tiles = []; // { item, button, img, missing }
let closed = false;
let expiryTimer = 0;
let viewerIndex = -1;
let lastFocus = null;
let savedScroll = 0;
let busy = false; // the direct path is fetching and owns the button label
let refused = false; // fetch is refused (no CORS on the bucket): files are reached by their address
const objectUrls = new Set();
// Full photos kept in memory so that share() can run inside the tap. All dropped by closePage().
let viewerFile = null; // { index, file, failed } for the photo open in the full-screen view
const all = { started: false, followed: false, files: new Map(), failed: new Set() };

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
  viewerFile = null;
  all.files.clear();
  all.failed.clear();
  objectUrls.forEach((url) => URL.revokeObjectURL(url));
  objectUrls.clear();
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
  renderAllButton();
  [statusEl, viewerStatusEl].forEach((el) => {
    if (el.dataset.key) el.textContent = t(el.dataset.key);
  });
  tiles.forEach((tile, i) => {
    if (tile.missing) tile.missing.textContent = t("missing");
    else tile.img.alt = altFor(i);
  });
  if (viewerIndex >= 0) {
    viewerImg.alt = altFor(viewerIndex);
    viewerEl.setAttribute("aria-label", altFor(viewerIndex));
    renderViewerButton();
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
  const missing = document.createElement("span");
  missing.className = "pb-missing";
  missing.textContent = t("missing");
  tile.img.replaceWith(missing);
  tile.missing = missing;
  tile.button.disabled = true;
  // Files closed while the link document is open: every thumbnail is refused, the closed card shows.
  if (everyPhotoMissing(tiles.filter((x) => x.missing).length, tiles.length)) {
    closePage();
    return;
  }
  layoutGrid();
  renderAllButton();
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
  hideStatus(viewerStatusEl);
  prepareViewerFile(i);
  renderViewerButton();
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
  viewerFile = null;
  hideStatus(viewerStatusEl);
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
  viewerDownloadBtn.addEventListener("click", onViewerDownload);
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
//
// The rule that makes the photo library reachable on a phone: navigator.share() is only ever called
// synchronously inside a tap handler (shareInTap), with files already in memory. Safari refuses a
// share() that comes after an await, because the tap has expired by then.

function showStatus(el, key) {
  el.dataset.key = key;
  el.textContent = t(key);
  el.classList.remove("hidden");
}

function hideStatus(el) {
  delete el.dataset.key;
  el.textContent = "";
  el.classList.add("hidden");
}

/** The full photo as a File. HttpError: Storage refused or the wait was too long; TypeError: fetch refused. */
async function fetchFile(i) {
  const url = fullUrl(i);
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), FETCH_TIMEOUT);
  try {
    const response = await fetch(url, {
      credentials: "omit",
      cache: "no-store",
      referrerPolicy: "no-referrer",
      signal: controller.signal,
    });
    if (!response.ok) throw new HttpError();
    const blob = await response.blob();
    return new File([blob], fileNameFrom(response.headers.get("content-disposition"), i + 1), { type: "image/jpeg" });
  } catch (error) {
    if (error && error.name === "AbortError") throw new HttpError();
    throw error;
  } finally {
    clearTimeout(timer);
  }
}

/** Records why a fetch failed: a refusal of fetch itself means every file goes by its address. */
function noteFailure(error, failedSet, i) {
  if (error instanceof HttpError) failedSet.add(i);
  else refused = true;
}

/**
 * Opens the share sheet. Call only from a tap handler, before any await: share() must run while
 * the tap is still active. Returns false when the files cannot be shared at all.
 */
function shareInTap(files) {
  try {
    if (!navigator.canShare({ files })) return false;
    navigator.share({ files }).catch(() => {
      // AbortError: the sheet was closed. NotAllowedError: the tap was not accepted. Either way the
      // button stays ready and the next tap tries again; nothing goes to Files instead.
    });
    return true;
  } catch {
    return false;
  }
}

function saveFile(file) {
  const url = URL.createObjectURL(file);
  objectUrls.add(url);
  const a = document.createElement("a");
  a.href = url;
  a.download = file.name;
  a.hidden = true;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => {
    URL.revokeObjectURL(url);
    objectUrls.delete(url);
  }, 60_000);
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function saveFilesOneByOne(files) {
  for (const [n, file] of files.entries()) {
    if (!stillOpen()) return;
    if (n > 0) await pause(PAUSE_BETWEEN_DOWNLOADS);
    saveFile(file);
  }
}

/** The file is stored as an attachment: following its address downloads it and stays here. */
function followAttachment(i, status) {
  if (navigator.onLine === false) {
    showStatus(status, "offline");
    return false;
  }
  const a = document.createElement("a");
  a.href = fullUrl(i);
  a.rel = "noreferrer noopener";
  a.hidden = true;
  document.body.append(a);
  a.click();
  a.remove();
  return true;
}

async function followAll(indexes) {
  for (const [n, i] of indexes.entries()) {
    if (n > 0) await pause(PAUSE_BETWEEN_DOWNLOADS);
    if (!stillOpen() || !followAttachment(i, statusEl)) return;
  }
}

/** The direct path (no share sheet): the label says "preparing" while the files are fetched. */
async function withBusy(button, render, work) {
  if (busy || !stillOpen()) return;
  busy = true;
  const label = button.querySelector("[data-i18n]") || button;
  label.textContent = t("preparing");
  button.setAttribute("aria-busy", "true");
  try {
    await work();
  } catch {
    /* Nothing to say beyond the status line the work may have shown. */
  } finally {
    busy = false;
    button.removeAttribute("aria-busy");
    if (stillOpen()) render();
  }
}

function setLabel(button, text, waiting) {
  const label = button.querySelector("[data-i18n]") || button;
  label.textContent = text;
  button.classList.toggle("pb-waiting", waiting);
  if (waiting) button.setAttribute("aria-busy", "true");
  else button.removeAttribute("aria-busy");
}

// ---------- One photo (full-screen view) ----------

function prepareViewerFile(i) {
  viewerFile = null;
  if (!canShareFiles || refused) return;
  if (all.files.has(i)) {
    viewerFile = { index: i, file: all.files.get(i), failed: false };
    return;
  }
  const entry = { index: i, file: null, failed: false };
  viewerFile = entry;
  fetchFile(i)
    .then(
      (file) => {
        if (!closed) entry.file = file;
      },
      (error) => {
        if (closed) return;
        if (error instanceof HttpError) entry.failed = true;
        else refused = true;
      },
    )
    .finally(() => {
      if (!closed && viewerFile === entry) renderViewerButton();
    });
}

function viewerMode() {
  return buttonMode({
    canShare: canShareFiles,
    started: true,
    total: 1,
    ready: viewerFile && viewerFile.file ? 1 : 0,
    failed: viewerFile && viewerFile.failed ? 1 : 0,
    refused,
  });
}

function renderViewerButton() {
  if (busy || viewerIndex < 0) return;
  const mode = viewerMode();
  setLabel(viewerDownloadBtn, t(mode === "preparing" ? "preparing" : "download"), mode === "preparing");
}

function onViewerDownload() {
  if (!stillOpen() || viewerIndex < 0) return;
  const i = viewerIndex;
  const mode = viewerMode();
  if (mode === "preparing") return;
  if (mode === "share") {
    // Synchronous, inside the tap.
    if (!shareInTap([viewerFile.file])) saveFile(viewerFile.file);
    return;
  }
  if (viewerFile && viewerFile.failed) {
    showStatus(viewerStatusEl, "notSaved");
    return;
  }
  if (refused) {
    followAttachment(i, viewerStatusEl);
    return;
  }
  withBusy(viewerDownloadBtn, renderViewerButton, async () => {
    let file;
    try {
      file = await fetchFile(i);
    } catch (error) {
      if (!stillOpen()) return;
      if (error instanceof HttpError) showStatus(viewerStatusEl, "notSaved");
      else {
        refused = true;
        followAttachment(i, viewerStatusEl);
      }
      return;
    }
    if (stillOpen()) saveFile(file);
  });
}

// ---------- All photos ----------

function wantedIndexes() {
  return tiles.map((tile, i) => (tile.missing ? -1 : i)).filter((i) => i >= 0);
}

function allProgress() {
  const wanted = wantedIndexes();
  const ready = wanted.filter((i) => all.files.has(i)).length;
  const failed = wanted.filter((i) => all.failed.has(i)).length;
  const mode = buttonMode({ canShare: canShareFiles, started: all.started, total: wanted.length, ready, failed, refused });
  return { mode, wanted, ready, failed, total: wanted.length };
}

function renderAllButton() {
  if (busy || !link) return;
  const p = allProgress();
  let text = t(link.photos.length > 1 ? "downloadAll" : "download");
  if (p.mode === "preparing") text = `${t("preparing")} ${t("progress", { done: p.ready + p.failed, total: p.total })}`;
  else if (p.mode === "share") text = p.ready === 1 ? t("saveOne") : t("saveAll", { n: p.ready });
  setLabel(allBtn, text, p.mode === "preparing");
}

/** Called each time a background fetch ends. */
function onAllProgress() {
  if (closed) return;
  const p = allProgress();
  if (refused && !all.followed) {
    // No CORS on the bucket: the files are reached by their address, as without a share sheet.
    all.followed = true;
    all.files.clear();
    followAll(p.wanted);
  } else if (all.started && p.mode !== "preparing" && p.failed > 0) {
    showStatus(statusEl, "someNotSaved");
  }
  renderAllButton();
}

function startAll() {
  all.started = true;
  hideStatus(statusEl);
  for (const i of wantedIndexes()) {
    if (all.files.has(i) || all.failed.has(i)) continue;
    if (viewerFile && viewerFile.index === i && viewerFile.file) {
      all.files.set(i, viewerFile.file);
      continue;
    }
    fetchFile(i)
      .then(
        (file) => {
          if (!closed && !refused) all.files.set(i, file);
        },
        (error) => {
          if (!closed) noteFailure(error, all.failed, i);
        },
      )
      .finally(onAllProgress);
  }
  onAllProgress();
}

function onDownloadAll() {
  if (!stillOpen() || busy) return;
  const p = allProgress();
  if (p.mode === "preparing") return;
  if (p.mode === "share") {
    const files = p.wanted.filter((i) => all.files.has(i)).map((i) => all.files.get(i));
    // Synchronous, inside the tap. A set the sheet will not take is saved file by file.
    if (!shareInTap(files)) saveFilesOneByOne(files);
    return;
  }
  if (p.mode === "start") {
    startAll();
    return;
  }
  hideStatus(statusEl);
  if (refused) {
    followAll(p.wanted);
    return;
  }
  withBusy(allBtn, renderAllButton, async () => {
    const results = await Promise.allSettled(p.wanted.map((i) => fetchFile(i)));
    if (!stillOpen()) return;
    if (results.some((r) => r.status === "rejected" && !(r.reason instanceof HttpError))) {
      refused = true;
      await followAll(p.wanted);
      return;
    }
    const files = results.filter((r) => r.status === "fulfilled").map((r) => r.value);
    await saveFilesOneByOne(files);
    if (files.length < p.wanted.length && stillOpen()) showStatus(statusEl, "someNotSaved");
  });
}

// ---------- Start ----------

async function readLink(path) {
  const [{ initializeApp }, { getFirestore, connectFirestoreEmulator, doc, getDoc, setLogLevel }] = await Promise.all([
    import(`${SDK}/firebase-app.js`),
    import(`${SDK}/firebase-firestore.js`),
  ]);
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
  // parseOrgPath decodes the address and throws on a malformed escape: safePath turns that into null.
  const path = safePath(() => parseOrgPath("b"));
  if (!path) {
    closePage();
    return;
  }
  link = await readLink(path);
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
  allBtn.addEventListener("click", onDownloadAll);
  renderTexts();
  show(galleryEl);
  layoutGrid();
  new ResizeObserver(() => layoutGrid()).observe(gridEl);
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") stillOpen();
  });
  watchExpiry();
}

// Whatever goes wrong (address, network, SDK import, rules), the page ends on the closed card.
main().catch(() => closePage());
