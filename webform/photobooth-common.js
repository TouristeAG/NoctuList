// Pure helpers of the PhotoBooth download page (/b/{orgId}/{linkId}). No side effects, so the
// site unit tests import them directly.
//
// The link document is written by any member of the organisation: every field read here is
// untrusted and checked before it reaches an address or the page.

const STORAGE_HOST = "https://firebasestorage.googleapis.com";
const PHOTO_ID = /^[A-Za-z0-9_-]{21}$/;
const MAX_PHOTOS = 20;
const MAX_ORG_NAME = 80;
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
  return typeof value === "number" && Number.isFinite(value) && value > 0;
}

/** "open" only for an OPEN, unexpired link with a bucket and at least one usable photo. */
export function linkState(data, nowMillis) {
  if (!data || typeof data !== "object") return "closed";
  if (data.status !== "OPEN") return "closed";
  const until = asMillis(data.expiresAtMillis);
  if (!Number.isFinite(until) || nowMillis >= until) return "closed";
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

/** Organisation name as plain text: spaces collapsed, at most 80 characters. */
export function cleanOrgName(data) {
  const raw = data && typeof data.orgName === "string" ? data.orgName : "";
  const flat = raw.replace(/[\s\u0000-\u001f\u007f]+/g, " ").trim();
  return Array.from(flat).slice(0, MAX_ORG_NAME).join("").trim();
}

export function validLinkId(id) {
  return typeof id === "string" && /^[A-Za-z0-9]{24}$/.test(id);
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
