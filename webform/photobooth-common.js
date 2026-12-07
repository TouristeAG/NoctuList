// Pure helpers of the PhotoBooth download page (/b/{orgId}/{linkId}). No side effects, so the
// site unit tests import them directly.
//
// The link document is written by any member of the organisation: every field read here is
// untrusted and checked before it reaches an address or the page.

const STORAGE_HOST = "https://firebasestorage.googleapis.com";
const PHOTO_ID = /^[A-Za-z0-9_-]{21}$/;
const MAX_PHOTOS = 20;
const MAX_ORG_NAME = 80;
const MAX_EDGE = 20000;
// Same ceiling as the rules: a link never lives more than 31 days.
const MAX_LINK_LIFE = 31 * 24 * 60 * 60 * 1000;
const LOCALES = { fr: "fr-CH", en: "en-GB", es: "es", de: "de-CH", it: "it-CH" };

/** Public media address of a photo (or of its thumbnail), never a token address. */
export function photoUrl(bucket, orgId, id, thumb, host = STORAGE_HOST) {
  const path = `orgs/${orgId}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`;
  return `${host}/v0/b/${encodeURIComponent(bucket)}/o/${encodeURIComponent(path)}?alt=media`;
}

/** Millis as a number or a digit string; NaN otherwise. */
export function asMillis(value) {
  if (typeof value === "number") return Number.isFinite(value) ? value : Number.NaN;
  if (typeof value === "string" && /^\d{1,16}$/.test(value)) return Number(value);
  return Number.NaN;
}

/** Photos whose id can safely go into an address and whose size is known, at most 20. */
export function cleanPhotos(data) {
  const photos = data && Array.isArray(data.photos) ? data.photos : [];
  const kept = [];
  for (const p of photos) {
    if (kept.length >= MAX_PHOTOS) break;
    if (!p || typeof p !== "object") continue;
    if (typeof p.id !== "string" || !PHOTO_ID.test(p.id)) continue;
    if (!isSize(p.w) || !isSize(p.h)) continue;
    kept.push({ id: p.id, w: p.w, h: p.h });
  }
  return kept;
}

function isSize(value) {
  return typeof value === "number" && Number.isFinite(value) && value > 0 && value <= MAX_EDGE;
}

/** "open" only for an OPEN, unexpired link with a bucket and at least one usable photo. */
export function linkState(data, nowMillis) {
  if (!data || typeof data !== "object") return "closed";
  if (data.status !== "OPEN") return "closed";
  const until = asMillis(data.expiresAtMillis);
  if (!Number.isFinite(until) || nowMillis >= until || until - nowMillis > MAX_LINK_LIFE) return "closed";
  if (typeof data.bucket !== "string" || data.bucket.length === 0) return "closed";
  if (cleanPhotos(data).length === 0) return "closed";
  return "open";
}

/** The bucket must be this project's own, so the page never loads files from elsewhere. */
export function bucketAllowed(bucket, config) {
  if (typeof bucket !== "string" || bucket.length === 0 || !config) return false;
  if (typeof config.storageBucket === "string" && config.storageBucket && bucket === config.storageBucket) return true;
  const project = typeof config.projectId === "string" ? config.projectId : "";
  if (!project) return false;
  return bucket === `${project}.firebasestorage.app` || bucket === `${project}.appspot.com`;
}

/** Organisation name as plain text: no bidi controls, spaces collapsed, at most 80 characters. */
export function cleanOrgName(data) {
  const raw = data && typeof data.orgName === "string" ? data.orgName : "";
  const flat = raw
    .replace(/[\u200e\u200f\u202a-\u202e\u2066-\u2069]/g, "")
    .replace(/[\s\u0000-\u001f\u007f]+/g, " ")
    .trim();
  return Array.from(flat).slice(0, MAX_ORG_NAME).join("").trim();
}

export function validLinkId(id) {
  return typeof id === "string" && /^[A-Za-z0-9]{24}$/.test(id);
}

/** Runs the route parser (it decodes the address and may throw): any malformed address is null. */
export function safePath(parse) {
  try {
    const path = parse();
    return path && validLinkId(path.id) ? path : null;
  } catch {
    return null;
  }
}

/**
 * What a download button does on the next tap.
 * - "direct": no share sheet (not offered, CORS refused, or nothing could be fetched): save or follow the file.
 * - "start": a share sheet is possible; the tap starts fetching the files.
 * - "preparing": files are still arriving; the tap does nothing.
 * - "share": every fetchable file is in memory; the tap opens the share sheet at once.
 */
export function buttonMode({ canShare, started, total, ready, failed, refused }) {
  if (!canShare || refused || total <= 0) return "direct";
  if (!started) return "start";
  if (ready + failed < total) return "preparing";
  return ready > 0 ? "share" : "direct";
}

/**
 * The page closes on missing thumbnails only when none of them could be shown: a photo deleted by the
 * association, or one request lost on a weak network, leaves a placeholder and the others stay.
 */
export function everyPhotoMissing(missing, total) {
  return total > 0 && missing >= total;
}

/** The name the app stored with the photo when the server exposes it, else a numbered name. */
export function fileNameFrom(disposition, n) {
  const match = /filename="(photobooth-[0-9]{8}-[0-9]{4}-[0-9]{1,2}\.jpg)"/.exec(String(disposition || ""));
  return match ? match[1] : `photobooth-${n}.jpg`;
}

/** End time in the visitor's own time zone, e.g. "samedi 7 décembre à 03:30". */
export function formatUntil(millis, lang) {
  if (!Number.isFinite(millis)) return "";
  try {
    return new Intl.DateTimeFormat(LOCALES[lang] || "en-GB", {
      weekday: "long",
      day: "numeric",
      month: "long",
      hour: "2-digit",
      minute: "2-digit",
    }).format(new Date(millis));
  } catch {
    return "";
  }
}
