// src/index.ts
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth as getAuth2 } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import * as logger12 from "firebase-functions/logger";
import { onDocumentCreated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { defineInt, defineSecret, defineString } from "firebase-functions/params";

// src/mailQuota.ts
var DEFAULT_MAIL_LIMITS = { perHour: 100, perDay: 400 };
var MAIL_QUOTA_PATH = "projectConfig/mailQuota";
var HOUR = 36e5;
var DAY = 24 * HOUR;
function mailLimitsOf(perHour, perDay) {
  const valid = (v, fallback) => Number.isFinite(v) && v >= 1 ? Math.floor(v) : fallback;
  return { perHour: valid(perHour, DEFAULT_MAIL_LIMITS.perHour), perDay: valid(perDay, DEFAULT_MAIL_LIMITS.perDay) };
}
var count = (v) => typeof v === "number" && Number.isFinite(v) && v >= 0 ? v : 0;
async function takeMailSlot(db, now, limits) {
  const ref = db.doc(MAIL_QUOTA_PATH);
  const hourStart = Math.floor(now / HOUR) * HOUR;
  const dayStart = Math.floor(now / DAY) * DAY;
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const d = (snap.exists ? snap.data() : void 0) ?? {};
    const hourCount = d.hourStart === hourStart ? count(d.hourCount) : 0;
    const dayCount = d.dayStart === dayStart ? count(d.dayCount) : 0;
    if (hourCount >= limits.perHour || dayCount >= limits.perDay) return false;
    tx.set(ref, { hourStart, hourCount: hourCount + 1, dayStart, dayCount: dayCount + 1 });
    return true;
  });
}

// src/requests.ts
import * as logger5 from "firebase-functions/logger";
import { FieldValue } from "firebase-admin/firestore";

// src/common.ts
import { createHash } from "node:crypto";

// src/validate.ts
var NAME = /^[^<>{}\\]{1,60}$/u;
var PHONE = /^[0-9+() .-]{4,32}$/u;
var DATE = /^(19|20)[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/u;
var EMAIL = /^[^@ \t\n\x0B\f\r]{1,64}@[^@ \t\n\x0B\f\r]{1,190}\.[^@ \t\n\x0B\f\r]{2,}$/u;
var UID = /^[A-Za-z0-9]{6,128}$/u;
var CODE_HASH = /^[0-9a-f]{64}$/u;
var LINK_CODE = /^[A-Za-z0-9_-]{32,64}$/u;
var GUEST_KEY = /^[0-9a-f]{16}$/u;
var LANGS = /* @__PURE__ */ new Set(["fr", "en", "es", "de", "it"]);
var TYPES = [
  "PROFILE",
  "QR_EMAIL",
  "CLAIM",
  "GOOGLE_LINK",
  "GOOGLE_UNLINK",
  "GUEST_PROFILE",
  "GUEST_QR_EMAIL",
  "TEMP_GUEST_NAME",
  "CERTIFICATE_EMAIL"
];
var CERTIFICATE_FIELDS = /* @__PURE__ */ new Set([
  "uid",
  "type",
  "status",
  "requestedAt",
  "email",
  "from",
  "to",
  "jobTypes",
  "processingAt",
  "processingDevice",
  "processedAt",
  "reason"
]);
var MAX_CERT_TYPES = 50;
var MAX_CERT_TYPE_NAME = 80;
var CLAIM_TYPES = ["ADMIN_MATCH", "LINK_CODE"];
var GENDERS = /* @__PURE__ */ new Set(["FEMALE", "MALE", "NON_BINARY", "OTHER", "PREFER_NOT_TO_DISCLOSE"]);
var WS = "\\t-\\r\\u001C-\\u0020\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000";
var TRIM = new RegExp(`^[${WS}]+|[${WS}]+$`, "gu");
var ASCII_RUN = /[ \t\n\x0B\f\r]+/g;
var kotlinTrim = (s) => s.replace(TRIM, "");
function cleanName(raw) {
  if (typeof raw !== "string") return null;
  const value = kotlinTrim(raw).replace(ASCII_RUN, " ");
  return value.length > 0 && NAME.test(value) ? value : null;
}
function cleanPhone(raw) {
  if (typeof raw !== "string") return null;
  const value = kotlinTrim(raw);
  return PHONE.test(value) ? value : null;
}
function cleanEmail(raw) {
  if (typeof raw !== "string") return null;
  const value = kotlinTrim(raw).toLowerCase();
  return value.length <= 254 && EMAIL.test(value) ? value : null;
}
var str = (v) => typeof v === "string" ? v : void 0;
function parseSignup(formId, data, orgId = "") {
  if (String(data.status) !== "SUBMITTED") return null;
  const uid = str(data.submittedUid);
  if (uid === void 0 || !UID.test(uid)) return null;
  const email = cleanEmail(data.email);
  if (email === null) return null;
  const firstName = cleanName(data.firstName);
  if (firstName === null) return null;
  const lastName = cleanName(data.lastName);
  if (lastName === null) return null;
  const phone = cleanPhone(data.phone);
  if (phone === null) return null;
  const holderType = data.holderType === "GUEST" ? "GUEST" : "VOLUNTEER";
  const guest = holderType === "GUEST";
  const dateOfBirth = guest ? "" : str(data.dateOfBirth);
  if (dateOfBirth === void 0 || !guest && !DATE.test(dateOfBirth)) return null;
  const gender = guest ? "PREFER_NOT_TO_DISCLOSE" : String(data.gender);
  if (!GENDERS.has(gender)) return null;
  if (data.consent !== true) return null;
  const photoPath = str(data.photoPath) ?? "";
  const ownPhoto = `orgs/${orgId.trim()}/portalSignupPhotos/${formId.trim()}.jpg`;
  const lang = str(data.lang);
  return {
    formId,
    uid,
    email,
    firstName,
    lastName,
    phone,
    dateOfBirth,
    gender,
    photoPath: photoPath === ownPhoto && orgId !== "" ? ownPhoto : "",
    lang: lang !== void 0 && LANGS.has(lang) ? lang : "fr",
    holderType,
    venueName: guest ? kotlinTrim(str(data.venueName) ?? "") : ""
  };
}
function parseRequest(requestId, data) {
  const uid = str(data.uid);
  if (uid === void 0 || !UID.test(uid)) return null;
  const typeName = String(data.type);
  if (!TYPES.includes(typeName)) return null;
  const type = typeName;
  if (requestId !== `${uid}_${type}`) return null;
  const email = cleanEmail(data.email);
  if (email === null) return null;
  const status = data.status === null || data.status === void 0 ? "" : String(data.status);
  if (type === "PROFILE" || type === "GUEST_PROFILE") {
    const firstName = cleanName(data.firstName);
    const lastName = cleanName(data.lastName);
    const phone = cleanPhone(data.phone);
    if (firstName === null || lastName === null || phone === null) return null;
    const base = { requestId, uid, type, status, email, firstName, lastName, phone, photo: data.photo === true };
    if (data.gender === void 0 || data.gender === null) return base;
    if (type !== "PROFILE" || typeof data.gender !== "string" || !GENDERS.has(data.gender)) return null;
    return { ...base, gender: data.gender };
  }
  if (type === "TEMP_GUEST_NAME") {
    const guestKey = str(data.guestKey);
    if (guestKey === void 0 || !GUEST_KEY.test(guestKey)) return null;
    const optional = (v) => kotlinTrim(str(v) ?? "") === "" ? "" : cleanName(v);
    const firstName = optional(data.firstName);
    const lastName = optional(data.lastName);
    if (firstName === null || lastName === null || firstName === "" && lastName === "") return null;
    return { requestId, uid, type, status, email, firstName, lastName, phone: "", photo: false, guestKey };
  }
  if (type === "CERTIFICATE_EMAIL") {
    if (Object.keys(data).some((k) => !CERTIFICATE_FIELDS.has(k))) return null;
    const from = str(data.from);
    const to = str(data.to);
    if (from === void 0 || to === void 0 || !DATE.test(from) || !DATE.test(to) || from > to) return null;
    const raw = data.jobTypes;
    if (!Array.isArray(raw) || raw.length < 1 || raw.length > MAX_CERT_TYPES) return null;
    const jobTypes = [];
    for (const name of raw) {
      if (typeof name !== "string") return null;
      const trimmed = kotlinTrim(name);
      if (trimmed.length < 1 || trimmed.length > MAX_CERT_TYPE_NAME) return null;
      jobTypes.push(trimmed);
    }
    return { requestId, uid, type, status, email, firstName: "", lastName: "", phone: "", photo: false, from, to, jobTypes };
  }
  if (type === "GOOGLE_LINK") {
    const codeHash = str(data.codeHash);
    if (codeHash === void 0 || !CODE_HASH.test(codeHash)) return null;
    return { requestId, uid, type, status, email, firstName: "", lastName: "", phone: "", photo: false, codeHash };
  }
  return { requestId, uid, type, status, email, firstName: "", lastName: "", phone: "", photo: false };
}
function parseGoogleClaim(googleUid, data) {
  if (!UID.test(googleUid)) return null;
  const typeName = String(data.type);
  if (!CLAIM_TYPES.includes(typeName)) return null;
  const type = typeName;
  const email = cleanEmail(data.email);
  if (email === null) return null;
  const status = data.status === null || data.status === void 0 ? "" : String(data.status);
  let code2 = "";
  if (type === "LINK_CODE") {
    const raw = str(data.code);
    if (raw === void 0 || !LINK_CODE.test(raw)) return null;
    code2 = raw;
  }
  return { googleUid, type, status, email, code: code2 };
}

// src/common.ts
var SERVER_VERSION = "1.1.0";
var STATUS_PROCESSING = "PROCESSING";
var PROJECTION_SCHEMA = 2;
var GUEST_PROJECTION_SCHEMA = 1;
var SERVER_SOURCE = "server";
var MAX_LABEL = 80;
var sha256 = (text) => createHash("sha256").update(text, "utf8").digest("hex");
async function portalEnabled(db, orgId) {
  const snap = await db.doc(`orgs/${orgId}/institutionSettings/volunteer_portal_enabled`).get();
  const value = snap.exists ? snap.get("value") : void 0;
  return value === "true" || value === true;
}
async function guestPortalEnabled(db, orgId) {
  if (!await portalEnabled(db, orgId)) return false;
  return await institutionSetting(db, orgId, "guest_portal_enabled") === "true";
}
async function temporaryGuestPortalEnabled(db, orgId) {
  return await institutionSetting(db, orgId, "temp_guest_portal_enabled") === "true";
}
var stringOf = (v) => v === null || v === void 0 ? "" : typeof v === "string" ? v : String(v);
function boolOf(v) {
  if (typeof v === "boolean") return v;
  if (typeof v === "string") return v.toLowerCase() === "true";
  if (typeof v === "number") return Number.isFinite(v) && Math.trunc(v) !== 0;
  return false;
}
var isBlankValue = (v) => kotlinTrim(stringOf(v)) === "";
var isPermanentGuest = (d) => !boolOf(d.get("isTemporaryGuest")) && !boolOf(d.get("isVolunteerBenefit"));
function guestOwnerOf(docs, uid) {
  let best = null;
  let bestAt = -Infinity;
  for (const d of docs) {
    if (!isPermanentGuest(d) || !boolOf(d.get("portalEnabled")) || stringOf(d.get("portalUid")) !== uid) continue;
    const at = millisOf(d.get("lastModified")) ?? 0;
    if (best === null || at > bestAt) {
      best = d;
      bestAt = at;
    }
  }
  return best;
}
async function institutionSetting(db, orgId, key) {
  const snap = await db.doc(`orgs/${orgId}/institutionSettings/${key}`).get();
  const value = snap.exists ? snap.get("value") : void 0;
  return typeof value === "string" ? value : value === true ? "true" : "";
}
async function associationName(db, orgId) {
  const branding = await db.doc(`orgs/${orgId}/portalBranding/default`).get();
  const name = branding.exists ? branding.get("associationName") : void 0;
  if (typeof name === "string" && name.trim() !== "") return name;
  return institutionSetting(db, orgId, "email_association_name");
}
function millisOf(value) {
  if (value === null || value === void 0) return null;
  if (typeof value === "number") return Number.isFinite(value) ? Math.trunc(value) : null;
  if (typeof value === "string") {
    const n = Number(value);
    return value.trim() !== "" && Number.isFinite(n) ? Math.trunc(n) : null;
  }
  if (value instanceof Date) return value.getTime();
  const toMillis = value.toMillis;
  if (typeof toMillis === "function") return toMillis.call(value);
  return null;
}
async function claim(ref, isClaimable5) {
  return ref.firestore.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) return null;
    const data = snap.data();
    if (!isClaimable5(data)) return null;
    tx.set(ref, { status: STATUS_PROCESSING, processingAt: Date.now(), processingDevice: "server" }, { merge: true });
    return data;
  });
}
async function touchStatus(db, orgId) {
  await db.doc(`orgs/${orgId}/portalServer/status`).set({ version: SERVER_VERSION, lastRunAt: Date.now() }, { merge: true });
}
function minimalProjection(v, now = Date.now()) {
  const hasPhoto = v.photoVersion !== "";
  const payload = JSON.stringify({
    firstName: v.firstName.trim(),
    lastName: v.lastName.trim(),
    email: v.email.trim(),
    phone: v.phone.trim(),
    dateOfBirth: v.dateOfBirth.trim(),
    gender: v.gender,
    hasPhoto,
    photoVersion: hasPhoto ? v.photoVersion : "",
    shifts: [],
    olderShifts: 0,
    lastShiftFloor: 0,
    timeline: [{ from: 0, active: false, summary: null, benefits: [], uniqueEntriesRemaining: null }],
    wallet: { balance: 0, currency: v.currency.trim() || "CHF", transfers: [] },
    // A new volunteer is never an admin, so only a missing e-mail forbids the QR mail.
    qrEmailAllowed: v.email.trim() !== "",
    mustSetPassword: false,
    association: v.association.trim().slice(0, MAX_LABEL)
  });
  return { schema: PROJECTION_SCHEMA, payload, contentHash: sha256(payload), updatedAt: now };
}
function minimalGuestProjection(g, now = Date.now()) {
  const hasPhoto = g.photoVersion !== "";
  const payload = JSON.stringify({
    firstName: g.firstName.trim(),
    lastName: g.lastName.trim(),
    email: g.email.trim(),
    phone: g.phone.trim(),
    hasPhoto,
    photoVersion: hasPhoto ? g.photoVersion : "",
    venueName: g.venueName.trim().slice(0, MAX_LABEL),
    invitations: 0,
    barDiscountPercent: 0,
    wallet: { balance: 0, currency: g.currency.trim() || "CHF", transfers: [] },
    // A new guest is never an admin, so only a missing e-mail forbids the QR mail.
    qrEmailAllowed: g.email.trim() !== "",
    mustSetPassword: false,
    association: g.association.trim().slice(0, MAX_LABEL),
    googleEmail: "",
    googleLinkedBy: "",
    googleLinkAvailable: g.googleLinkAllowed
  });
  return { schema: GUEST_PROJECTION_SCHEMA, payload, contentHash: sha256(payload), updatedAt: now };
}
function patchedProjection(data, fields, now) {
  if (data === void 0 || typeof data.payload !== "string") return null;
  let payload;
  try {
    payload = JSON.parse(data.payload);
  } catch {
    return null;
  }
  if (payload === null || typeof payload !== "object" || Array.isArray(payload)) return null;
  const text = JSON.stringify({ ...payload, ...fields });
  return { payload: text, contentHash: sha256(text), updatedAt: now };
}

// src/google.ts
import * as logger from "firebase-functions/logger";
var LINKED_BY_ADMIN = "ADMIN";
var LINKED_BY_VOLUNTEER = "VOLUNTEER";
var LINK_CODE_VALIDITY_MS = 10 * 60 * 1e3;
var STATUS_PENDING = "PENDING";
var DONE = { status: "DONE", reason: "" };
var rejected = (reason) => ({ status: "REJECTED", reason });
var isClaimable = (d) => d.status === STATUS_PENDING;
var isBlank = (s) => kotlinTrim(s) === "";
function holderOf(kind, id, d) {
  return {
    kind,
    id,
    email: stringOf(d.get("email")),
    portalEnabled: boolOf(d.get("portalEnabled")),
    portalUid: stringOf(d.get("portalUid")),
    portalGoogleEmail: stringOf(d.get("portalGoogleEmail")),
    portalGoogleUid: stringOf(d.get("portalGoogleUid")),
    portalGoogleLinkedBy: stringOf(d.get("portalGoogleLinkedBy"))
  };
}
var CONSUMER_DOMAINS = ["gmail.com", "googlemail.com"];
function parseDomains(raw) {
  const out = [];
  for (const part of raw.split(/[,;\n\r]/)) {
    let domain = kotlinTrim(part).toLowerCase();
    if (domain.startsWith("@")) domain = domain.slice(1);
    domain = kotlinTrim(domain).replace(/\.+$/, "");
    if (domain !== "" && domain.includes(".") && !out.includes(domain) && !CONSUMER_DOMAINS.includes(domain)) {
      out.push(domain);
    }
  }
  return out;
}
function accountAllowed(email, domains, anyAccount) {
  if (!anyAccount) return domainAllowed(email, domains);
  const clean2 = kotlinTrim(email);
  const at = clean2.lastIndexOf("@");
  return at >= 0 && clean2.slice(at + 1) !== "";
}
function domainAllowed(email, domains) {
  const clean2 = kotlinTrim(email).toLowerCase();
  const at = clean2.lastIndexOf("@");
  const domain = at < 0 ? "" : clean2.slice(at + 1);
  return domain !== "" && !CONSUMER_DOMAINS.includes(domain) && domains.some((d) => kotlinTrim(d).toLowerCase() === domain);
}
function sameAddress(a, b) {
  const left = kotlinTrim(a).toLowerCase();
  return left !== "" && left === kotlinTrim(b).toLowerCase();
}
function isAliasValid(googleUid, aliasTarget, holders) {
  return aliasTarget !== null && !isBlank(aliasTarget) && holders.some((v) => v.portalUid === aliasTarget && v.portalGoogleUid === googleUid);
}
var hasPortal = (v) => v.portalEnabled && !isBlank(v.portalUid);
var sameHolder = (a, b) => a.kind === b.kind && a.id === b.id;
function accountOf(uid, holders) {
  return isBlank(uid) ? [] : holders.filter((h) => h.portalEnabled && h.portalUid === uid);
}
function primary(account2) {
  return account2.find((h) => h.kind === "VOLUNTEER") ?? account2[0];
}
function adminMatch(c, holders, domains, aliasTarget, anyAccount = false) {
  if (!accountAllowed(c.email, domains, anyAccount)) return { kind: "REJECT", reason: "DOMAIN" };
  if (isAliasValid(c.googleUid, aliasTarget, holders)) return { kind: "ALREADY_LINKED" };
  const candidates = holders.filter((v) => hasPortal(v) && sameAddress(v.portalGoogleEmail, c.email));
  const byUid = /* @__PURE__ */ new Map();
  for (const h of candidates) byUid.set(h.portalUid, [...byUid.get(h.portalUid) ?? [], h]);
  const people = [...byUid.values()].map(primary);
  if (people.length === 0) return { kind: "REJECT", reason: "NO_MATCH" };
  if (people.length > 1) return { kind: "REJECT", reason: "AMBIGUOUS" };
  const match = people[0];
  const linkedBy = match.portalGoogleLinkedBy === LINKED_BY_VOLUNTEER ? LINKED_BY_VOLUNTEER : LINKED_BY_ADMIN;
  return { kind: "LINK", holder: match, linkedBy };
}
async function adminMatchUnopened(c, holders, findAccount) {
  const volunteers2 = holders.filter((h) => h.kind === "VOLUNTEER");
  const candidates = volunteers2.filter(
    (v) => v.portalEnabled && isBlank(v.portalUid) && sameAddress(v.portalGoogleEmail, c.email)
  );
  if (candidates.length === 0) return { kind: "REJECT", reason: "NO_MATCH" };
  if (candidates.length > 1) return { kind: "REJECT", reason: "AMBIGUOUS" };
  const match = candidates[0];
  const email = kotlinTrim(match.email).toLowerCase();
  if (email === "") return { kind: "REJECT", reason: "NO_MATCH" };
  if (volunteers2.some((v) => v.id !== match.id && v.portalEnabled && sameAddress(v.email, email))) {
    return { kind: "REJECT", reason: "NO_MATCH" };
  }
  const account2 = await findAccount(email);
  if (account2 === null || !account2.password || isBlank(account2.uid)) return { kind: "REJECT", reason: "NO_MATCH" };
  if (holders.some((h) => h.portalUid === account2.uid)) return { kind: "REJECT", reason: "NO_MATCH" };
  const linkedBy = match.portalGoogleLinkedBy === LINKED_BY_VOLUNTEER ? LINKED_BY_VOLUNTEER : LINKED_BY_ADMIN;
  return { kind: "LINK", holder: match, linkedBy, openedUid: account2.uid };
}
function linkCode(c, request, requestedAtMillis, now, holders, domains, aliasTarget, anyAccount = false) {
  const codeOk = request !== null && request.type === "GOOGLE_LINK" && request.status === STATUS_PENDING && c.code !== "" && request.codeHash === sha256(c.code) && requestedAtMillis !== null && now - requestedAtMillis < LINK_CODE_VALIDITY_MS;
  if (!codeOk) return { kind: "REJECT", reason: "CODE" };
  const account2 = accountOf(request.uid, holders);
  if (account2.length === 0) return { kind: "REJECT", reason: "NO_MATCH" };
  const owner = primary(account2);
  if (aliasTarget === owner.portalUid && account2.some((h) => h.portalGoogleUid === c.googleUid)) {
    return { kind: "ALREADY_LINKED" };
  }
  if (account2.some((h) => !isBlank(h.portalGoogleEmail))) return { kind: "REJECT", reason: "ALREADY_LINKED" };
  if (!accountAllowed(c.email, domains, anyAccount)) return { kind: "REJECT", reason: "DOMAIN" };
  const others = holders.filter((h) => !account2.some((a) => sameHolder(a, h)));
  if (others.some((v) => v.portalGoogleUid === c.googleUid)) return { kind: "REJECT", reason: "TAKEN" };
  if (others.some((v) => sameAddress(v.portalGoogleEmail, c.email))) return { kind: "REJECT", reason: "TAKEN" };
  return { kind: "LINK", holder: owner, linkedBy: LINKED_BY_VOLUNTEER };
}
function canUnlink(owner) {
  if (owner === null) return "NO_ACCESS";
  if (owner.portalGoogleLinkedBy === LINKED_BY_ADMIN) return "ADMIN_LINK";
  return null;
}
var errorCode = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
var COLLECTION = { VOLUNTEER: "volunteers", GUEST: "guests" };
var PAGE = { VOLUNTEER: "volunteerPortal", GUEST: "guestPortal" };
var holderRef = (db, orgId, h) => db.doc(`orgs/${orgId}/${COLLECTION[h.kind]}/${h.id}`);
var aliasRef = (db, orgId, googleUid) => db.doc(`orgs/${orgId}/portalGoogleAccounts/${googleUid}`);
var pageRef = (db, orgId, kind, portalUid) => db.doc(`orgs/${orgId}/${PAGE[kind]}/${portalUid}`);
var GOOGLE_FIELDS = ["email", "portalEnabled", "portalUid", "portalGoogleEmail", "portalGoogleUid", "portalGoogleLinkedBy"];
var GUEST_FIELDS = [...GOOGLE_FIELDS, "isTemporaryGuest", "isVolunteerBenefit", "lastModified"];
async function loadHolders(db, orgId) {
  const [volunteers2, guestSpace] = await Promise.all([
    db.collection(`orgs/${orgId}/volunteers`).select(...GOOGLE_FIELDS).get(),
    guestPortalEnabled(db, orgId)
  ]);
  const holders = volunteers2.docs.map((d) => holderOf("VOLUNTEER", d.id, d));
  if (!guestSpace) return holders;
  const guests2 = await db.collection(`orgs/${orgId}/guests`).select(...GUEST_FIELDS).get();
  return [...holders, ...guestsByRecency(guests2.docs.filter(isPermanentGuest)).map((d) => holderOf("GUEST", d.id, d))];
}
function guestsByRecency(docs) {
  return docs.map((d, i) => ({ d, i, at: millisOf(d.get("lastModified")) ?? 0 })).sort((a, b) => b.at - a.at || a.i - b.i).map((x) => x.d);
}
async function googleOn(db, orgId) {
  return await institutionSetting(db, orgId, "volunteer_portal_google_enabled") === "true";
}
async function anyAccountOn(db, orgId) {
  return await institutionSetting(db, orgId, "volunteer_portal_google_any_account") === "true";
}
async function googleLinkAllowed(db, orgId) {
  const [on, any, domains] = await Promise.all([
    googleOn(db, orgId),
    anyAccountOn(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_google_domains")
  ]);
  return on && (any || parseDomains(domains).length > 0);
}
function googleProjectionFields(portalGoogleEmail, linkedBy, allowed) {
  const googleEmail = kotlinTrim(portalGoogleEmail);
  return {
    googleEmail,
    googleLinkedBy: kotlinTrim(linkedBy),
    googleLinkAvailable: allowed && googleEmail === ""
  };
}
async function onGoogleClaimDocument(db, orgId, googleUid, data, findAccount = async () => null) {
  if (data === void 0 || !isClaimable(data)) return;
  let result;
  try {
    if (!await portalEnabled(db, orgId) || !await googleOn(db, orgId)) {
      logger.info("google claim skipped", { orgId, reason: "OPTION_OFF" });
      return;
    }
    const ref = db.doc(`orgs/${orgId}/portalGoogleClaims/${googleUid}`);
    const claimed = await claim(ref, isClaimable);
    if (claimed === null) return;
    result = await processClaim(db, orgId, googleUid, claimed, findAccount);
    await completeClaim(ref, result);
  } catch (e) {
    logger.error("google claim failed", { orgId, reason: "FAILED", code: errorCode(e) });
    return;
  }
  try {
    await touchStatus(db, orgId);
  } catch (e) {
    logger.error("server status not written", { orgId, code: errorCode(e) });
  }
  logger.info("google claim processed", { orgId, status: result.status, reason: result.reason });
}
async function completeClaim(ref, result) {
  await ref.set({ status: result.status, reason: result.reason, processedAt: Date.now(), code: "" }, { merge: true });
}
async function processClaim(db, orgId, googleUid, claimed, findAccount) {
  const c = parseGoogleClaim(googleUid, claimed);
  if (c === null) return rejected("INVALID");
  const now = Date.now();
  const [holders, domainSetting, anyAccount, aliasSnap] = await Promise.all([
    loadHolders(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_google_domains"),
    anyAccountOn(db, orgId),
    aliasRef(db, orgId, googleUid).get()
  ]);
  const domains = parseDomains(domainSetting);
  const rawTarget = aliasSnap.exists ? aliasSnap.get("volunteerUid") : void 0;
  let aliasTarget = typeof rawTarget === "string" ? rawTarget : null;
  if (aliasTarget !== null && !isAliasValid(googleUid, aliasTarget, holders)) {
    await aliasRef(db, orgId, googleUid).delete();
    aliasTarget = null;
  }
  let linkRequest = null;
  let decision;
  if (c.type === "ADMIN_MATCH") {
    decision = adminMatch(c, holders, domains, aliasTarget, anyAccount);
    if (decision.kind === "REJECT" && decision.reason === "NO_MATCH") {
      decision = await adminMatchUnopened(c, holders, findAccount);
    }
  } else {
    const found = await db.collection(`orgs/${orgId}/portalRequests`).where("type", "==", "GOOGLE_LINK").where("codeHash", "==", sha256(c.code)).limit(1).get();
    const doc = found.docs[0];
    linkRequest = doc?.ref ?? null;
    const request = doc !== void 0 ? parseRequest(doc.id, doc.data()) : null;
    const requestedAt = doc !== void 0 ? millisOf(doc.get("requestedAt")) : null;
    decision = linkCode(c, request, requestedAt, now, holders, domains, aliasTarget, anyAccount);
  }
  let result;
  switch (decision.kind) {
    case "REJECT":
      return rejected(decision.reason);
    case "ALREADY_LINKED":
      result = DONE;
      break;
    case "LINK":
      result = decision.openedUid !== void 0 ? await writeLink(db, orgId, c, [decision.holder], decision.linkedBy, aliasTarget, decision.openedUid) : await writeLink(db, orgId, c, accountOf(decision.holder.portalUid, holders), decision.linkedBy, aliasTarget);
      break;
  }
  if (result.status === "DONE" && linkRequest !== null) {
    await linkRequest.set({ status: "DONE", reason: "", processedAt: Date.now() }, { merge: true });
  }
  return result;
}
var sameGoogleFields = (a, b) => a.portalEnabled === b.portalEnabled && a.portalUid === b.portalUid && a.portalGoogleEmail === b.portalGoogleEmail && a.portalGoogleUid === b.portalGoogleUid && a.portalGoogleLinkedBy === b.portalGoogleLinkedBy;
var linkedAddress = (h, email) => isBlank(h.portalGoogleEmail) ? email : kotlinTrim(h.portalGoogleEmail);
async function writeLink(db, orgId, c, account2, linkedBy, aliasTarget, openedUid) {
  try {
    const allowed = await googleLinkAllowed(db, orgId);
    const portalUid = openedUid ?? account2[0].portalUid;
    const previousUids = [...new Set(account2.map((h) => h.portalGoogleUid))].filter(
      (u) => !isBlank(u) && u !== c.googleUid
    );
    return await db.runTransaction(async (tx) => {
      const alias = aliasRef(db, orgId, c.googleUid);
      const kinds = [...new Set(account2.map((h) => h.kind))];
      const [aliasSnap, snaps, pages, previous] = await Promise.all([
        tx.get(alias),
        Promise.all(account2.map((h) => tx.get(holderRef(db, orgId, h)))),
        Promise.all(kinds.map((k) => tx.get(pageRef(db, orgId, k, portalUid)))),
        Promise.all(previousUids.map((u) => tx.get(aliasRef(db, orgId, u))))
      ]);
      const changed = snaps.some((snap, i) => !snap.exists || !sameGoogleFields(holderOf(account2[i].kind, snap.id, snap), account2[i]));
      if (changed) return rejected("SAVE_FAILED");
      if (openedUid !== void 0) {
        const [v, g] = await Promise.all([
          tx.get(db.collection(`orgs/${orgId}/volunteers`).where("portalUid", "==", openedUid)),
          tx.get(db.collection(`orgs/${orgId}/guests`).where("portalUid", "==", openedUid))
        ]);
        if (!v.empty || !g.empty) return rejected("SAVE_FAILED");
      }
      const target = aliasSnap.exists ? aliasSnap.get("volunteerUid") : void 0;
      if ((typeof target === "string" ? target : null) !== aliasTarget) return rejected("SAVE_FAILED");
      const now = Date.now();
      for (const p of previous) if (p.exists && p.get("volunteerUid") === portalUid) tx.delete(p.ref);
      tx.set(alias, { volunteerUid: portalUid, email: c.email, linkedBy, linkedAt: now });
      snaps.forEach((snap, i) => {
        tx.update(snap.ref, {
          portalGoogleEmail: linkedAddress(account2[i], c.email),
          portalGoogleUid: c.googleUid,
          portalGoogleLinkedBy: linkedBy,
          ...openedUid !== void 0 ? { portalUid: openedUid } : {},
          lastModified: Math.max(now, (millisOf(snap.get("lastModified")) ?? 0) + 1),
          sourceDeviceId: SERVER_SOURCE
        });
      });
      kinds.forEach((kind, i) => {
        const shown = account2.find((h) => h.kind === kind);
        const patch = patchedProjection(pages[i].data(), googleProjectionFields(linkedAddress(shown, c.email), linkedBy, allowed), now);
        if (patch !== null) tx.update(pages[i].ref, patch);
      });
      return DONE;
    });
  } catch (e) {
    logger.error("google link not saved", { orgId, code: errorCode(e) });
    return rejected("SAVE_FAILED");
  }
}
async function unlinkGoogle(db, orgId, requestId, uid) {
  try {
    const [allowed, guestSpace] = await Promise.all([googleLinkAllowed(db, orgId), guestPortalEnabled(db, orgId)]);
    return await db.runTransaction(async (tx) => {
      const [linkedVolunteers, linkedGuests] = await Promise.all([
        tx.get(db.collection(`orgs/${orgId}/volunteers`).where("portalUid", "==", uid)),
        tx.get(db.collection(`orgs/${orgId}/guests`).where("portalUid", "==", uid))
      ]);
      const permanentGuests = guestsByRecency(linkedGuests.docs.filter(isPermanentGuest));
      const holders = [
        ...linkedVolunteers.docs.map((d) => holderOf("VOLUNTEER", d.id, d)),
        ...guestSpace ? permanentGuests.map((d) => holderOf("GUEST", d.id, d)) : []
      ];
      const account2 = accountOf(uid, holders);
      const accountGuests = account2.length === 0 ? [] : permanentGuests;
      const everyone = [
        ...account2,
        ...accountGuests.map((d) => holderOf("GUEST", d.id, d)).filter((g) => !account2.some((a) => sameHolder(a, g)))
      ];
      const decider = everyone.find((h) => h.portalGoogleLinkedBy === LINKED_BY_ADMIN) ?? (account2.length > 0 ? primary(account2) : null);
      const reason = canUnlink(decider);
      if (reason !== null) return reason;
      const docs = [
        ...linkedVolunteers.docs.filter((d) => account2.some((a) => a.kind === "VOLUNTEER" && a.id === d.id)),
        ...accountGuests
      ];
      const pageKinds = [...new Set(everyone.map((h) => h.kind))];
      const pages = await Promise.all(pageKinds.map((k) => tx.get(pageRef(db, orgId, k, uid))));
      const now = Date.now();
      for (const googleUid of new Set(everyone.map((h) => h.portalGoogleUid))) {
        if (!isBlank(googleUid)) tx.delete(aliasRef(db, orgId, googleUid));
      }
      for (const doc of docs) {
        tx.update(doc.ref, {
          portalGoogleEmail: "",
          portalGoogleUid: "",
          portalGoogleLinkedBy: "",
          lastModified: Math.max(now, (millisOf(doc.get("lastModified")) ?? 0) + 1),
          sourceDeviceId: SERVER_SOURCE
        });
      }
      pages.forEach((page) => {
        const patch = patchedProjection(page.data(), googleProjectionFields("", "", allowed), now);
        if (patch !== null) tx.update(page.ref, patch);
      });
      return "";
    });
  } catch (e) {
    logger.error("google unlink not saved", { orgId, requestId, code: errorCode(e) });
    return "SAVE_FAILED";
  }
}

// src/certificate.ts
var ALIGNS = ["LEFT", "CENTER", "RIGHT", "JUSTIFY"];
var SIZES = ["SMALL", "NORMAL", "LARGE", "TITLE"];
var isObj = (v) => typeof v === "object" && v !== null && !Array.isArray(v);
var Unreadable = class extends Error {
};
function field(o, key, fallback, ok2) {
  const v = o[key];
  if (v === void 0) return fallback;
  if (!ok2(v)) throw new Unreadable(key);
  return v;
}
var isStr = (v) => typeof v === "string";
var isBool = (v) => typeof v === "boolean";
var isInt = (v) => typeof v === "number" && Number.isInteger(v);
function objOf(v) {
  if (!isObj(v)) throw new Unreadable("object");
  return v;
}
function listOf(o, key, read) {
  const v = o[key];
  if (v === void 0) return [];
  if (!Array.isArray(v)) throw new Unreadable(key);
  return v.map(read);
}
function readRun(raw) {
  const o = objOf(raw);
  return {
    text: field(o, "text", "", isStr),
    var: field(o, "var", "", isStr),
    gender: listOf(o, "gender", (g) => {
      if (typeof g !== "string") throw new Unreadable("gender");
      return g;
    }),
    b: field(o, "b", false, isBool),
    i: field(o, "i", false, isBool),
    u: field(o, "u", false, isBool)
  };
}
function readParagraph(raw) {
  const o = objOf(raw);
  return {
    align: field(o, "align", "LEFT", (v) => ALIGNS.includes(v)),
    size: field(o, "size", "NORMAL", (v) => SIZES.includes(v)),
    bullet: field(o, "bullet", false, isBool),
    runs: listOf(o, "runs", readRun)
  };
}
function readBlock(raw) {
  const o = objOf(raw);
  return {
    one: listOf(o, "one", readParagraph),
    many: listOf(o, "many", readParagraph),
    manyOneRole: listOf(o, "manyOneRole", readParagraph),
    line: listOf(o, "line", readParagraph)
  };
}
function strings(raw, keys) {
  const o = raw === void 0 ? {} : objOf(raw);
  const out = {};
  for (const k of keys) out[k] = field(o, k, "", isStr);
  return out;
}
function parseTemplate(raw) {
  try {
    const value = typeof raw === "string" ? JSON.parse(raw) : raw;
    const o = objOf(value);
    const blocks = {};
    if (o.blocks !== void 0) {
      for (const [key, block] of Object.entries(objOf(o.blocks))) blocks[key] = readBlock(block);
    }
    return {
      version: field(o, "version", 1, isInt),
      language: field(o, "language", "fr", isStr),
      place: field(o, "place", "", isStr),
      signer: strings(o.signer, ["name", "title", "imageBase64"]),
      mail: strings(o.mail, ["fromName", "fromAddress", "replyTo", "subject", "body"]),
      blocks
    };
  } catch {
    return null;
  }
}

// src/mail.ts
import * as logger2 from "firebase-functions/logger";
import nodemailer from "nodemailer";
import QRCode from "qrcode";
import MailComposer from "nodemailer/lib/mail-composer";

// src/workspace.ts
var MailSendError = class extends Error {
  code;
  constructor(code2) {
    super(code2);
    this.name = "MailSendError";
    this.code = code2;
  }
};
var DEFAULT_TIMEOUT_MS = 1e4;
var METADATA_TOKEN = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token";
var TOKEN_URL = "https://oauth2.googleapis.com/token";
var SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";
var LIFETIME_SECONDS = 3600;
var REFRESH_MARGIN_MS = 6e4;
var MAX_CODE = 80;
var safePart = (s, fallback) => {
  const clean2 = typeof s === "string" ? s.replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 40) : "";
  return clean2 === "" ? fallback : clean2;
};
var code = (c) => c.slice(0, MAX_CODE);
async function jsonOf(r) {
  try {
    const body = await r.json();
    return typeof body === "object" && body !== null ? body : {};
  } catch {
    return {};
  }
}
var cache = /* @__PURE__ */ new Map();
async function delegatedToken(sa, subject, deps) {
  const key = `${sa}|${subject}`;
  const hit = cache.get(key);
  if (hit !== void 0 && deps.now() < hit.expiresAt - REFRESH_MARGIN_MS) return hit.token;
  const f = deps.fetch;
  const signal = () => AbortSignal.timeout(deps.timeoutMs ?? DEFAULT_TIMEOUT_MS);
  const meta = await f(METADATA_TOKEN, { headers: { "Metadata-Flavor": "Google" }, signal: signal() });
  const metaBody = await jsonOf(meta);
  if (!meta.ok || typeof metaBody.access_token !== "string") throw new MailSendError(code(`delegation:metadata:${meta.status}`));
  const iat = Math.floor(deps.now() / 1e3);
  const claims = { iss: sa, sub: subject, scope: SEND_SCOPE, aud: TOKEN_URL, iat, exp: iat + LIFETIME_SECONDS };
  const signed = await f(`https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${encodeURIComponent(sa).replace(/%40/g, "@")}:signJwt`, {
    method: "POST",
    headers: { Authorization: `Bearer ${metaBody.access_token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ payload: JSON.stringify(claims) }),
    signal: signal()
  });
  const signedBody = await jsonOf(signed);
  if (!signed.ok || typeof signedBody.signedJwt !== "string") throw new MailSendError(code(`delegation:sign:${signed.status}`));
  const exchanged = await f(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${encodeURIComponent(signedBody.signedJwt)}`,
    signal: signal()
  });
  const body = await jsonOf(exchanged);
  if (!exchanged.ok || typeof body.access_token !== "string") {
    throw new MailSendError(code(`delegation:${safePart(body.error, `http_${exchanged.status}`)}`));
  }
  const lifetime = typeof body.expires_in === "number" && body.expires_in > 0 ? body.expires_in : LIFETIME_SECONDS;
  cache.set(key, { token: body.access_token, expiresAt: deps.now() + lifetime * 1e3 });
  return body.access_token;
}
async function gmailSendRaw(token, user, raw, f, timeoutMs = DEFAULT_TIMEOUT_MS) {
  const r = await f(`https://gmail.googleapis.com/gmail/v1/users/${encodeURIComponent(user).replace(/%40/g, "@")}/messages/send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ raw: raw.toString("base64url") }),
    signal: AbortSignal.timeout(timeoutMs)
  });
  if (r.ok) return;
  const body = await jsonOf(r);
  const error9 = body.error ?? {};
  const reason = safePart(error9.errors?.[0]?.reason ?? error9.status, "unknown");
  throw new MailSendError(code(`gmail:${r.status}:${reason}`));
}

// src/mail.ts
var PORTAL_FIRST_NAME_TOKEN = "%%NOCTULIST_FIRST_NAME%%";
var MAIL_TEMPLATE_SCHEMA = 1;
var QR_WIDTH = 600;
var QR_FILE = "qr_code.png";
var MAX_LOGO_BYTES = 512 * 1024;
var MAX_SUBJECT = 200;
var RATE_FAILURE = "rate";
function smtpOptions(user, password) {
  return {
    service: "gmail",
    auth: { user, pass: password },
    connectionTimeout: 1e4,
    greetingTimeout: 1e4,
    socketTimeout: 2e4
  };
}
function fallbackTemplate(withName) {
  const greeting = withName ? `Hello ${PORTAL_FIRST_NAME_TOKEN},` : "Hello,";
  return {
    subject: "Your volunteer QR code",
    html: `<!DOCTYPE html><html><body style="font-family: Arial, sans-serif; color: #222;"><p>${greeting}</p><p>Here is your volunteer QR code.</p><p><img src="cid:qrcode" alt="QR code" width="300" height="300"></p><p>It is also attached to this e-mail.</p></body></html>`,
    text: `${greeting}

Here is your volunteer QR code. It is attached to this e-mail.
`,
    logoBase64: ""
  };
}
var CONTROL = /[\u0000-\u001F\u007F]+/g;
var LOGO_IMG = /<img\b[^>]*\bsrc\s*=\s*["']?cid:logo["']?[^>]*>/gi;
var escapeHtml = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
var fill = (template, value) => template.split(PORTAL_FIRST_NAME_TOKEN).join(value);
function parseMailTemplate(data) {
  if (data === void 0 || data.schema !== MAIL_TEMPLATE_SCHEMA) return null;
  const { subject, html, text, logoBase64 } = data;
  if (typeof subject !== "string" || subject.trim() === "") return null;
  if (typeof html !== "string" || html.trim() === "") return null;
  if (typeof text !== "string") return null;
  return { subject, html, text, logoBase64: typeof logoBase64 === "string" ? logoBase64 : "" };
}
function logoBytes(logoBase64) {
  const raw = logoBase64.trim();
  if (raw === "") return null;
  const bytes = Buffer.from(raw, "base64");
  const isPng = bytes.length > 8 && bytes[0] === 137 && bytes[1] === 80 && bytes[2] === 78 && bytes[3] === 71;
  return isPng && bytes.length <= MAX_LOGO_BYTES ? bytes : null;
}
async function buildQrMail(template, firstName, qrPayload) {
  const name = firstName.replace(CONTROL, " ").trim();
  const t = template ?? fallbackTemplate(name !== "");
  const qr = await QRCode.toBuffer(qrPayload, { type: "png", width: QR_WIDTH, errorCorrectionLevel: "M" });
  const attachments = [
    { filename: QR_FILE, content: qr, contentType: "image/png", contentDisposition: "inline", cid: "qrcode" },
    { filename: QR_FILE, content: qr, contentType: "image/png", contentDisposition: "attachment" }
  ];
  const logo = logoBytes(t.logoBase64);
  if (logo !== null) {
    attachments.push({ filename: "logo.png", content: logo, contentType: "image/png", contentDisposition: "inline", cid: "logo" });
  }
  const html = logo === null ? t.html.replace(LOGO_IMG, "") : t.html;
  return {
    subject: fill(t.subject, name).replace(CONTROL, " ").trim().slice(0, MAX_SUBJECT),
    // QrEmailHtmlBuilder puts the holder name in raw: escape it here.
    html: fill(html, escapeHtml(name)),
    text: fill(t.text, name),
    attachments
  };
}
var slug = (s) => s.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "");
var CERTIFICATE_FILE_PREFIX = {
  fr: "attestation-benevolat",
  en: "volunteer-certificate",
  de: "freiwilligen-bestaetigung",
  it: "attestato-volontariato",
  es: "certificado-voluntariado"
};
function certificateFileName(firstName, lastName, language) {
  const prefix = CERTIFICATE_FILE_PREFIX[language] ?? CERTIFICATE_FILE_PREFIX.fr;
  const parts = [prefix, slug(firstName), slug(lastName)].filter((p) => p !== "");
  return `${parts.join("-")}.pdf`;
}
function buildCertificateMail(args) {
  const text = args.body.replace(/\r\n?/g, "\n");
  const paragraphs2 = text.split(/\n{2,}/).map((p) => `<p>${escapeHtml(p).replace(/\n/g, "<br>")}</p>`).join("");
  const hasLogo = args.logoPng !== null && args.logoPng.length > 0;
  const html = '<!DOCTYPE html><html><body style="font-family: Arial, sans-serif; color: #222;">' + (hasLogo ? '<p><img src="cid:logo" alt="" style="max-width: 200px; max-height: 60px;"></p>' : "") + `${paragraphs2}</body></html>`;
  const attachments = [
    { filename: args.fileName, content: Buffer.from(args.pdf), contentType: "application/pdf", contentDisposition: "attachment" }
  ];
  if (hasLogo) {
    attachments.push({ filename: "logo.png", content: Buffer.from(args.logoPng), contentType: "image/png", contentDisposition: "inline", cid: "logo" });
  }
  const replyTo = safeRecipient(args.replyTo);
  return {
    to: args.to,
    fromName: args.fromName,
    fromAddress: args.fromAddress,
    ...replyTo === null ? {} : { replyTo },
    subject: args.subject.replace(CONTROL, " ").trim().slice(0, MAX_SUBJECT),
    html,
    text,
    attachments
  };
}
var ADDRESS_FORBIDDEN = /[\s,;<>"()[\]\\:]/u;
function safeRecipient(raw) {
  const address = raw.trim();
  if (ADDRESS_FORBIDDEN.test(address) || cleanEmail(address) === null) return null;
  return address;
}
var isCapture = () => (
  // Capture is test plumbing: it is ignored outside the emulator, so a stray setting never stores mail.
  process.env.FUNCTIONS_EMULATOR === "true" && process.env.PORTAL_MAIL_TRANSPORT === "capture"
);
var cached = null;
function gmail(user, password) {
  const key = `${user}
${password}`;
  if (cached === null || cached.key !== key) {
    cached = { key, transporter: nodemailer.createTransport(smtpOptions(user, password)) };
  }
  return cached.transporter;
}
var SENT = { sent: true, failure: "" };
var failed = (failure) => ({ sent: false, failure });
async function slotTaken(transport2) {
  if (transport2.limits === void 0) return true;
  if (await takeMailSlot(transport2.db, Date.now(), transport2.limits())) return true;
  logger2.warn("mail not sent", { reason: "RATE" });
  return false;
}
function fromAddress(transport2, user) {
  if (transport2.mode() !== "workspace") return user;
  const from = transport2.from().trim();
  return from === "" ? user : from;
}
function failureOf(e) {
  if (e instanceof MailSendError) return e.code;
  const err = e;
  if (typeof err?.responseCode === "number") return `smtp:${err.responseCode}`;
  const c = err?.code === void 0 ? "" : String(err.code).replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 40);
  return `smtp:${c === "" ? "0" : c}`;
}
function logFailure(e) {
  const err = e;
  logger2.error("mail not sent", {
    reason: "SEND_FAILED",
    failure: failureOf(e),
    code: err?.code === void 0 ? "" : String(err.code),
    responseCode: typeof err?.responseCode === "number" ? err.responseCode : 0
  });
}
async function sendWorkspace(transport2, user, raw) {
  const sa = transport2.sa().trim();
  if (sa === "") throw new MailSendError("config:no_service_account");
  const ws = transport2.workspace ?? { token: delegatedToken, send: gmailSendRaw };
  const f = transport2.fetch ?? fetch;
  const phase = (name) => (e) => {
    throw e instanceof MailSendError ? e : new MailSendError(`${name}:network`);
  };
  const token = await ws.token(sa, user, { fetch: f, now: Date.now, timeoutMs: transport2.timeoutMs }).catch(phase("delegation"));
  await ws.send(token, user, raw, f, transport2.timeoutMs).catch(phase("gmail"));
}
async function sendRawMail(msg, transport2) {
  try {
    const to = safeRecipient(msg.to);
    const user = transport2.user().trim();
    const from = fromAddress(transport2, user);
    if (to === null || safeRecipient(user) === null || safeRecipient(from) === null) {
      logger2.error("mail not sent", { reason: "BAD_ADDRESS" });
      return failed("bad_address");
    }
    if (!await slotTaken(transport2)) return failed(RATE_FAILURE);
    const raw = msg.build(from, /* @__PURE__ */ new Date());
    if (isCapture()) {
      await transport2.db.collection("_testMail").add({
        to,
        from: { name: msg.fromName.replace(CONTROL, " ").trim(), address: from },
        raw,
        size: raw.length,
        capturedAt: Date.now()
      });
      return SENT;
    }
    if (transport2.mode() === "workspace") {
      await sendWorkspace(transport2, user, Buffer.from(raw, "utf8"));
      return SENT;
    }
    const password = transport2.password().replace(/\s+/g, "");
    if (password === "") {
      logger2.error("mail not sent", { reason: "NO_PASSWORD" });
      return failed("no_password");
    }
    const smtp = transport2.smtp ?? gmail;
    await smtp(user, password).sendMail({ envelope: { from: user, to: [to] }, raw });
    return SENT;
  } catch (e) {
    logFailure(e);
    return failed(failureOf(e));
  }
}
async function sendMail(msg, transport2) {
  try {
    const to = safeRecipient(msg.to);
    const user = transport2.user().trim();
    const from = fromAddress(transport2, user);
    if (to === null || safeRecipient(user) === null || safeRecipient(from) === null) {
      logger2.error("mail not sent", { reason: "BAD_ADDRESS" });
      return failed("bad_address");
    }
    if (!await slotTaken(transport2)) return failed(RATE_FAILURE);
    const fromName = msg.fromName.replace(CONTROL, " ").trim();
    const header = msg.fromAddress === void 0 ? null : safeRecipient(msg.fromAddress);
    const shown = header ?? from;
    const replyTo = msg.replyTo === void 0 ? null : safeRecipient(msg.replyTo);
    if (isCapture()) {
      await transport2.db.collection("_testMail").add({
        to,
        from: { name: fromName, address: shown },
        ...replyTo === null ? {} : { replyTo },
        subject: msg.subject,
        html: msg.html,
        text: msg.text,
        attachments: msg.attachments.map((a) => ({
          filename: a.filename,
          contentType: a.contentType,
          disposition: a.contentDisposition,
          cid: a.cid ?? "",
          size: a.content.length
        })),
        capturedAt: Date.now()
      });
      return SENT;
    }
    const message = {
      from: fromName === "" ? shown : { name: fromName, address: shown },
      to: { name: "", address: to },
      ...replyTo === null ? {} : { replyTo },
      subject: msg.subject,
      html: msg.html,
      text: msg.text,
      attachments: msg.attachments
    };
    if (transport2.mode() === "workspace") {
      await sendWorkspace(transport2, user, await new MailComposer(message).compile().build());
      return SENT;
    }
    const password = transport2.password().replace(/\s+/g, "");
    if (password === "") {
      logger2.error("mail not sent", { reason: "NO_PASSWORD" });
      return failed("no_password");
    }
    const smtp = transport2.smtp ?? gmail;
    await smtp(user, password).sendMail({ ...message, envelope: { from: user, to: [to] } });
    return SENT;
  } catch (e) {
    logFailure(e);
    return failed(failureOf(e));
  }
}

// src/requests.ts
import { randomUUID } from "node:crypto";

// src/signup.ts
import * as logger4 from "firebase-functions/logger";

// src/nanoid.ts
import { randomInt } from "node:crypto";
var ALPHABET = "_-0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
var SIZE = 21;
function volunteerId() {
  let id = "";
  for (let i = 0; i < SIZE; i++) id += ALPHABET[randomInt(ALPHABET.length)];
  return id;
}

// src/signupReview.ts
import { getAuth } from "firebase-admin/auth";
import * as logger3 from "firebase-functions/logger";
var STATUS_REFUSED = "REFUSED";
var CARD_ID = /^[A-Za-z0-9_-]{1,64}$/;
var MAX_ORGS = 200;
var PORTAL_PAGES = ["volunteerPortal", "guestPortal", "temporaryGuestPortal", "guestListPortal"];
var errorCode2 = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
function adminAccounts() {
  return {
    async get(uid) {
      try {
        const user = await getAuth().getUser(uid);
        const created = Date.parse(user.metadata.creationTime);
        return {
          email: user.email ?? "",
          createdAt: Number.isFinite(created) ? created : 0,
          providers: user.providerData.map((p) => p.providerId)
        };
      } catch (e) {
        if (errorCode2(e) === "auth/user-not-found") return null;
        throw e;
      }
    },
    async remove(uid) {
      try {
        await getAuth().deleteUser(uid);
      } catch (e) {
        if (errorCode2(e) !== "auth/user-not-found") throw e;
      }
    }
  };
}
function accountPatch(state, formId, volunteerId2, now) {
  return { noctulist: { state, formId, volunteerId: volunteerId2, at: now, uid: "" }, lastModified: now };
}
function activePatch(formId, volunteerId2, now) {
  return accountPatch("ACTIVE", formId, volunteerId2, now);
}
function refusedPatch(formId, now) {
  return accountPatch("REFUSED", formId, "", now);
}
async function noteCard(db, orgId, personId, patch) {
  if (typeof personId !== "string" || !CARD_ID.test(personId)) return false;
  const formId = stringOf(patch.noctulist?.formId);
  const ref = db.doc(`orgs/${orgId}/onboardingPeople/${personId}`);
  try {
    return await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) return false;
      const status = snap.get("status");
      if (status !== "ACTIVE" && status !== "ARCHIVED") return false;
      const stored = snap.get("noctulist");
      const storedForm = stringOf(stored?.formId).trim();
      if (storedForm !== "" && storedForm !== formId) return false;
      tx.update(ref, patch);
      return true;
    });
  } catch (e) {
    logger3.error("card not written", { orgId, formId, code: errorCode2(e) });
    return false;
  }
}
var cleanEmail2 = (v) => v.trim().toLowerCase();
function refusedAccountVerdict(f) {
  if (f.status !== STATUS_REFUSED || f.guest || !f.reviewRequired) return "KEEP_NOT_REFUSED";
  if (f.unsure) return "KEEP_UNSURE";
  if (f.account === null) return "KEEP_NO_ACCOUNT";
  if (f.account.providers.length !== 1 || f.account.providers[0] !== "password") return "KEEP_PROVIDER";
  const email = cleanEmail2(f.account.email);
  if (email === "" || email !== cleanEmail2(f.formEmail)) return "KEEP_EMAIL";
  if (f.formCreatedAt <= 0 || f.account.createdAt < f.formCreatedAt) return "KEEP_OLDER";
  if (f.linked) return "KEEP_LINKED";
  if (f.otherForm) return "KEEP_OTHER_FORM";
  return "DELETE";
}
var worthScanning = (f) => f.status === STATUS_REFUSED && !f.guest && f.reviewRequired && f.account !== null && !f.unsure;
async function readRefused(db, accounts, orgId, formId) {
  const snap = await db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`).get();
  const d = snap.exists ? snap.data() : {};
  const facts = {
    status: stringOf(d.status),
    guest: d.holderType === "GUEST",
    reviewRequired: d.reviewRequired === true,
    formCreatedAt: snap.exists && snap.createTime ? millisOf(snap.createTime) ?? 0 : 0,
    formEmail: stringOf(d.email),
    uid: stringOf(d.submittedUid).trim(),
    account: null,
    linked: false,
    otherForm: false,
    unsure: false
  };
  if (facts.status !== STATUS_REFUSED || facts.uid === "") return { facts, personId: d.onboardingPersonId };
  try {
    facts.account = await accounts.get(facts.uid);
  } catch {
    facts.unsure = true;
  }
  if (worthScanning(facts)) await scanOrganisations(db, orgId, formId, facts);
  return { facts, personId: d.onboardingPersonId };
}
async function scanOrganisations(db, orgId, formId, facts) {
  const uid = facts.uid;
  try {
    const orgs = await db.collection("orgs").listDocuments();
    if (orgs.length > MAX_ORGS) {
      facts.unsure = true;
      return;
    }
    for (const org of orgs) {
      const base = `orgs/${org.id}`;
      const [volunteer, guest, forms, member, ...pages] = await Promise.all([
        db.collection(`${base}/volunteers`).where("portalUid", "==", uid).limit(1).get(),
        db.collection(`${base}/guests`).where("portalUid", "==", uid).limit(1).get(),
        db.collection(`${base}/volunteerSignupForms`).where("submittedUid", "==", uid).limit(2).get(),
        db.doc(`${base}/members/${uid}`).get(),
        ...PORTAL_PAGES.map((p) => db.doc(`${base}/${p}/${uid}`).get())
      ]);
      if (!volunteer.empty || !guest.empty || member.exists || pages.some((p) => p.exists)) facts.linked = true;
      if (forms.docs.some((f) => !(org.id === orgId && f.id === formId))) facts.otherForm = true;
    }
  } catch {
    facts.unsure = true;
  }
}
async function refusedFacts(db, accounts, orgId, formId) {
  return (await readRefused(db, accounts, orgId, formId)).facts;
}
async function onRefusedForm(db, bucket, accounts, orgId, formId) {
  let verdict = "KEEP_UNSURE";
  try {
    const { facts, personId } = await readRefused(db, accounts, orgId, formId);
    verdict = refusedAccountVerdict(facts);
    if (verdict === "KEEP_NOT_REFUSED") {
      logger3.info("signup refused", { orgId, formId, reason: verdict });
      return verdict;
    }
    if (verdict === "DELETE") await accounts.remove(facts.uid);
    await noteCard(db, orgId, personId, refusedPatch(formId, Date.now()));
    await bucket.file(signupPhotoPath(orgId, formId)).delete({ ignoreNotFound: true });
    const ref = db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`);
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists && snap.get("status") === STATUS_REFUSED) tx.delete(ref);
    });
  } catch (e) {
    logger3.error("signup refused", { orgId, formId, reason: verdict, code: errorCode2(e) });
    return verdict;
  }
  logger3.info("signup refused", { orgId, formId, reason: verdict });
  return verdict;
}

// src/signup.ts
var STATUS_SUBMITTED = "SUBMITTED";
var STATUS_REFUSED2 = "REFUSED";
var MAX_PHOTO_BYTES = 3 * 1024 * 1024;
var isClaimable2 = (d) => d.status === STATUS_SUBMITTED;
var isBlank2 = (v) => typeof v !== "string" || v.trim() === "";
var errorCode3 = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
var signupPhotoPath = (orgId, formId) => `orgs/${orgId.trim()}/portalSignupPhotos/${formId.trim()}.jpg`;
var volunteerPhotoPath = (orgId, id) => `orgs/${orgId.trim()}/profilePhotos/volunteers/${id.trim()}.jpg`;
var guestPhotoPath = (orgId, nanoId) => `orgs/${orgId.trim()}/profilePhotos/guests/${nanoId.trim()}.jpg`;
var portalPhotoPath = (orgId, uid) => `orgs/${orgId}/portalPhotos/${uid}.jpg`;
var portalUploadPath = (orgId, uid) => `orgs/${orgId}/portalPhotoUploads/${uid}.jpg`;
async function onSignupDocument(db, bucket, orgId, formId, current, accounts) {
  if (current === void 0) return;
  if (current.status === STATUS_REFUSED2) {
    await onRefusedForm(db, bucket, accounts ?? adminAccounts(), orgId, formId);
    return;
  }
  if (!isClaimable2(current)) return;
  if (!await portalEnabled(db, orgId)) {
    logger4.info("signup skipped", { orgId, formId, reason: "PORTAL_OFF" });
    return;
  }
  if (current.holderType === "GUEST" && !await guestPortalEnabled(db, orgId)) {
    logger4.info("signup skipped", { orgId, formId, reason: "GUEST_SPACE_OFF" });
    return;
  }
  const ref = db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`);
  const claimed = await claim(ref, isClaimable2);
  if (claimed === null) return;
  let outcome;
  try {
    outcome = await processClaimed(db, bucket, orgId, formId, ref, claimed);
  } catch (e) {
    logger4.error("signup failed", { orgId, formId, reason: "FAILED", code: errorCode3(e) });
    return;
  }
  try {
    await touchStatus(db, orgId);
  } catch (e) {
    logger4.error("server status not written", { orgId, formId, code: errorCode3(e) });
  }
  logger4.info("signup processed", { orgId, formId, reason: outcome });
}
async function processClaimed(db, bucket, orgId, formId, ref, claimed) {
  const submission = parseSignup(formId, { ...claimed, status: STATUS_SUBMITTED }, orgId);
  if (submission === null) {
    await finish(bucket, ref, orgId, formId);
    return "INVALID";
  }
  const photo = await readSignupPhoto(db, bucket, orgId, submission.photoPath);
  if (submission.holderType === "GUEST") {
    const outcome2 = await registerGuest(db, bucket, orgId, submission, photo);
    await finish(bucket, ref, orgId, formId);
    return outcome2;
  }
  const volunteers2 = await db.collection(`orgs/${orgId}/volunteers`).select("email", "portalUid", "profilePhotoPath", "profilePhotoUrl").get();
  let outcome;
  let volunteerDocId;
  const linkedAlready = volunteers2.docs.find((d) => d.get("portalUid") === submission.uid);
  if (linkedAlready !== void 0) {
    volunteerDocId = linkedAlready.id;
    outcome = "ALREADY_LINKED";
  } else {
    const sameEmail = volunteers2.docs.find(
      (d) => typeof d.get("email") === "string" && d.get("email").trim().toLowerCase() === submission.email && isBlank2(d.get("portalUid"))
    );
    if (sameEmail !== void 0) {
      volunteerDocId = await link(db, bucket, orgId, sameEmail.ref, submission, photo);
      outcome = "LINKED";
    } else {
      volunteerDocId = await create(db, bucket, orgId, submission, photo);
      outcome = "CREATED";
    }
  }
  await noteCard(db, orgId, claimed.onboardingPersonId, activePatch(formId, volunteerDocId, Date.now()));
  await finish(bucket, ref, orgId, formId);
  return outcome;
}
async function readSignupPhoto(db, bucket, orgId, photoPath) {
  if (photoPath === "") return null;
  if (!await profilePhotosOn(db, orgId)) return null;
  return readJpeg(bucket, photoPath);
}
async function profilePhotosOn(db, orgId) {
  return (await institutionSetting(db, orgId, "profile_photos_enabled")).trim().toLowerCase() === "true";
}
async function readJpeg(bucket, photoPath) {
  const file = bucket.file(photoPath);
  const [exists] = await file.exists();
  if (!exists) return null;
  const [meta] = await file.getMetadata();
  if (meta.contentType !== "image/jpeg" || Number(meta.size) >= MAX_PHOTO_BYTES) return null;
  const [bytes] = await file.download();
  const isJpeg = bytes.length > 3 && bytes[0] === 255 && bytes[1] === 216 && bytes[2] === 255;
  return isJpeg && bytes.length < MAX_PHOTO_BYTES ? bytes : null;
}
async function saveJpeg(bucket, path, bytes) {
  await bucket.file(path).save(bytes, { contentType: "image/jpeg", resumable: false });
}
async function link(db, bucket, orgId, ref, submission, photo) {
  const linked = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank2(snap.get("portalUid"))) return null;
    tx.update(ref, { portalEnabled: true, portalUid: submission.uid, lastModified: Date.now(), sourceDeviceId: SERVER_SOURCE });
    return snap.data();
  });
  if (linked === null) throw Object.assign(new Error("link conflict"), { code: "LINK_CONFLICT" });
  if (photo === null || !isBlank2(linked.profilePhotoPath) || !isBlank2(linked.profilePhotoUrl)) return ref.id;
  const path = volunteerPhotoPath(orgId, ref.id);
  await saveJpeg(bucket, path, photo);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank2(snap.get("profilePhotoPath")) || !isBlank2(snap.get("profilePhotoUrl"))) return;
    tx.update(ref, { profilePhotoPath: path, lastModified: Date.now(), sourceDeviceId: SERVER_SOURCE });
  });
  return ref.id;
}
async function create(db, bucket, orgId, submission, photo) {
  const id = volunteerId();
  let profilePhotoPath = "";
  if (photo !== null) {
    profilePhotoPath = volunteerPhotoPath(orgId, id);
    await saveJpeg(bucket, profilePhotoPath, photo);
    await saveJpeg(bucket, portalPhotoPath(orgId, submission.uid), photo);
  }
  const lastName = submission.lastName.toUpperCase();
  const now = Date.now();
  const volunteer = {
    id,
    name: submission.firstName,
    lastNameAbbreviation: lastName,
    email: submission.email,
    phone: submission.phone,
    dateOfBirth: submission.dateOfBirth,
    gender: submission.gender,
    currentRank: null,
    isActive: true,
    lastShiftDate: null,
    lastModified: now,
    nfcCardUid: "",
    nfcCardUidHash: "",
    isAdmin: false,
    ...profilePhotoPath !== "" ? { profilePhotoPath } : {},
    portalEnabled: true,
    portalUid: submission.uid
  };
  const [currency, association, qrEnabled] = await Promise.all([
    institutionSetting(db, orgId, "currency_code"),
    associationName(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_qr_enabled")
  ]);
  const projection = minimalProjection({
    firstName: submission.firstName,
    lastName,
    email: submission.email,
    phone: submission.phone,
    dateOfBirth: submission.dateOfBirth,
    gender: submission.gender,
    photoVersion: profilePhotoPath !== "" ? sha256(profilePhotoPath).slice(0, 16) : "",
    currency: currency.trim().toUpperCase(),
    association
  }, now);
  const batch = db.batch();
  batch.create(db.doc(`orgs/${orgId}/volunteers/${id}`), volunteer);
  batch.set(db.doc(`orgs/${orgId}/volunteerPortal/${submission.uid}`), projection);
  if (qrEnabled.trim() !== "false") {
    batch.set(db.doc(`orgs/${orgId}/volunteerPortalQr/${submission.uid}`), {
      schema: 1,
      payload: id,
      name: `${submission.firstName} ${lastName}`.trim()
    });
  }
  await batch.commit();
  return id;
}
async function registerGuest(db, bucket, orgId, submission, photo) {
  const all = await db.collection(`orgs/${orgId}/guests`).select("email", "portalUid", "isTemporaryGuest", "isVolunteerBenefit").get();
  const permanents = all.docs.filter(isPermanentGuest);
  if (permanents.some((d) => d.get("portalUid") === submission.uid)) return "ALREADY_LINKED";
  const sameEmail = permanents.find(
    (d) => typeof d.get("email") === "string" && d.get("email").trim().toLowerCase() === submission.email && isBlank2(d.get("portalUid"))
  );
  if (sameEmail !== void 0) {
    await linkGuest(db, bucket, orgId, sameEmail.ref, submission, photo);
    return "LINKED";
  }
  await createGuest(db, bucket, orgId, submission, photo);
  return "CREATED";
}
async function linkGuest(db, bucket, orgId, ref, submission, photo) {
  const linked = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank2(snap.get("portalUid")) || !isPermanentGuest(snap)) return null;
    tx.update(ref, {
      portalEnabled: true,
      portalUid: submission.uid,
      lastModified: Math.max(Date.now(), (millisOf(snap.get("lastModified")) ?? 0) + 1),
      sourceDeviceId: SERVER_SOURCE
    });
    return snap.data();
  });
  if (linked === null) throw Object.assign(new Error("link conflict"), { code: "LINK_CONFLICT" });
  if (photo === null || !isBlank2(linked.profilePhotoPath) || !isBlank2(linked.profilePhotoUrl)) return;
  const path = guestPhotoPath(orgId, ref.id);
  await saveJpeg(bucket, path, photo);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank2(snap.get("profilePhotoPath")) || !isBlank2(snap.get("profilePhotoUrl"))) return;
    tx.update(ref, {
      profilePhotoPath: path,
      lastModified: Math.max(Date.now(), (millisOf(snap.get("lastModified")) ?? 0) + 1),
      sourceDeviceId: SERVER_SOURCE
    });
  });
}
async function createGuest(db, bucket, orgId, submission, photo) {
  const nanoId = volunteerId();
  const sameAccount = await db.collection(`orgs/${orgId}/volunteers`).where("portalUid", "==", submission.uid).get();
  const volunteerOwnsPhoto = sameAccount.docs.some(
    (d) => !isBlankValue(d.get("profilePhotoPath")) || !isBlankValue(d.get("profilePhotoUrl"))
  );
  let profilePhotoPath = "";
  if (photo !== null) {
    profilePhotoPath = guestPhotoPath(orgId, nanoId);
    await saveJpeg(bucket, profilePhotoPath, photo);
    if (!volunteerOwnsPhoto) await saveJpeg(bucket, portalPhotoPath(orgId, submission.uid), photo);
  }
  const lastName = submission.lastName.toUpperCase();
  const now = Date.now();
  const guest = {
    nanoId,
    name: submission.firstName,
    lastNameAbbreviation: lastName,
    email: submission.email,
    phone: submission.phone,
    invitations: 0,
    venueName: submission.venueName,
    notes: "",
    isVolunteerBenefit: false,
    volunteerId: null,
    lastModified: now,
    isTemporaryGuest: false,
    temporaryArtistName: "",
    temporaryEventDate: null,
    temporaryContactPhone: "",
    temporaryVenueName: "",
    temporaryContactEmail: "",
    temporaryPortalEmail: "",
    temporaryAccessIds: "",
    temporaryEntryValidatedAt: 0,
    temporaryEntryValidatedBy: "",
    nfcCardUid: "",
    nfcCardUidHash: "",
    isAdmin: false,
    barDiscountPercent: 0,
    portalEnabled: true,
    portalUid: submission.uid,
    portalGoogleEmail: "",
    portalGoogleUid: "",
    portalGoogleLinkedBy: "",
    ...profilePhotoPath !== "" ? { profilePhotoPath } : {}
  };
  const [currency, association, qrEnabled, googleAllowed] = await Promise.all([
    institutionSetting(db, orgId, "currency_code"),
    associationName(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_qr_enabled"),
    googleLinkAllowed(db, orgId)
  ]);
  const projection = minimalGuestProjection({
    firstName: submission.firstName,
    lastName,
    email: submission.email,
    phone: submission.phone,
    venueName: submission.venueName,
    photoVersion: profilePhotoPath !== "" && !volunteerOwnsPhoto ? sha256(profilePhotoPath).slice(0, 16) : "",
    currency: currency.trim().toUpperCase(),
    association,
    googleLinkAllowed: googleAllowed
  }, now);
  const batch = db.batch();
  batch.create(db.doc(`orgs/${orgId}/guests/${nanoId}`), guest);
  batch.set(db.doc(`orgs/${orgId}/guestPortal/${submission.uid}`), projection);
  if (qrEnabled.trim() !== "false") {
    batch.set(db.doc(`orgs/${orgId}/guestPortalQr/${submission.uid}`), {
      schema: 1,
      payload: nanoId,
      name: `${submission.firstName} ${lastName}`.trim()
    });
  }
  await batch.commit();
}
async function finish(bucket, ref, orgId, formId) {
  await bucket.file(signupPhotoPath(orgId, formId)).delete({ ignoreNotFound: true }).catch(() => void 0);
  await ref.delete();
}

// src/requests.ts
var STATUS_PENDING2 = "PENDING";
var MAX_LABEL2 = 80;
var DONE2 = { status: "DONE", reason: "" };
var REVIEW = { status: "PENDING_REVIEW", reason: "" };
var rejected2 = (reason) => ({ status: "REJECTED", reason });
var isClaimable3 = (d) => d.status === STATUS_PENDING2 && d.type !== "GOOGLE_LINK";
var GUEST_TYPES = ["GUEST_PROFILE", "GUEST_QR_EMAIL"];
var TEMP_TYPES = ["TEMP_GUEST_NAME"];
var Deferred = class extends Error {
  code = "DEFERRED";
};
var isOwner = (d, uid) => boolOf(d.get("portalEnabled")) && stringOf(d.get("portalUid")) === uid;
var errorCode4 = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
async function onRequestDocument(db, bucket, mail, orgId, requestId, current) {
  if (current === void 0 || !isClaimable3(current)) return;
  let result;
  const ref = db.doc(`orgs/${orgId}/portalRequests/${requestId}`);
  try {
    if (!await portalEnabled(db, orgId)) {
      logger5.info("request skipped", { orgId, requestId, reason: "PORTAL_OFF" });
      return;
    }
    const wait = await waitReason(db, orgId, current.type);
    if (wait !== null) {
      logger5.info("request skipped", { orgId, requestId, reason: wait });
      return;
    }
    const claimed = await claim(ref, isClaimable3);
    if (claimed === null) return;
    result = await processClaimed2(db, bucket, mail, orgId, requestId, claimed);
    await complete(ref, result);
  } catch (e) {
    if (e instanceof Deferred) {
      await release(ref).catch(() => void 0);
      logger5.info("request skipped", { orgId, requestId, reason: e.message });
      return;
    }
    logger5.error("request failed", { orgId, requestId, reason: "FAILED", code: errorCode4(e) });
    return;
  }
  try {
    await touchStatus(db, orgId);
  } catch (e) {
    logger5.error("server status not written", { orgId, requestId, code: errorCode4(e) });
  }
  logger5.info("request processed", { orgId, requestId, status: result.status, reason: result.reason });
}
async function waitReason(db, orgId, type) {
  if (TEMP_TYPES.includes(type)) return await temporaryGuestPortalEnabled(db, orgId) ? null : "TEMP_SPACE_OFF";
  if (!GUEST_TYPES.includes(type)) return null;
  if (!await guestPortalEnabled(db, orgId)) return "GUEST_SPACE_OFF";
  if (type === "GUEST_QR_EMAIL" && await publishedGuestTemplate(db, orgId) === null) return "NO_TEMPLATE";
  return null;
}
async function publishedGuestTemplate(db, orgId) {
  return parseMailTemplate((await db.doc(`orgs/${orgId}/portalMail/guest`).get()).data());
}
async function release(ref) {
  await ref.set(
    { status: STATUS_PENDING2, processingAt: FieldValue.delete(), processingDevice: FieldValue.delete() },
    { merge: true }
  );
}
async function processClaimed2(db, bucket, mail, orgId, requestId, claimed) {
  const request = parseRequest(requestId, claimed);
  if (request === null) return rejected2("INVALID");
  switch (request.type) {
    case "PROFILE":
      return updateProfile(db, bucket, orgId, requestId, request, "VOLUNTEER");
    case "GUEST_PROFILE":
      await checkGuestSpace(db, orgId);
      return updateProfile(db, bucket, orgId, requestId, request, "GUEST");
    case "CLAIM":
      return handleClaim(db, orgId, requestId, request);
    case "QR_EMAIL":
      return sendQr(db, mail, orgId, request);
    case "GUEST_QR_EMAIL":
      await checkGuestSpace(db, orgId);
      return sendGuestQr(db, mail, orgId, request);
    case "CERTIFICATE_EMAIL":
      return reviewCertificate(db, orgId, request);
    case "GOOGLE_UNLINK": {
      const reason = await unlinkGoogle(db, orgId, requestId, request.uid);
      return reason === "" ? DONE2 : rejected2(reason);
    }
    case "TEMP_GUEST_NAME":
      if (!await temporaryGuestPortalEnabled(db, orgId)) throw new Deferred("TEMP_SPACE_OFF");
      return renameTemporaryGuest(db, orgId, requestId, request);
    case "GOOGLE_LINK":
      return rejected2("INVALID");
  }
}
var guestKeyOf = (nanoId) => sha256(nanoId).slice(0, 16);
async function renameTemporaryGuest(db, orgId, requestId, request) {
  const pageRef2 = db.doc(`orgs/${orgId}/temporaryGuestPortal/${request.uid}`);
  const qrRef = db.doc(`orgs/${orgId}/temporaryGuestPortalQr/${request.uid}`);
  try {
    return await db.runTransaction(async (tx) => {
      const linked = await tx.get(guests(db, orgId).where("portalUid", "==", request.uid));
      const target = linked.docs.find(
        (d) => boolOf(d.get("isTemporaryGuest")) && boolOf(d.get("portalEnabled")) && guestKeyOf(stringOf(d.get("nanoId")) || d.id) === request.guestKey
      );
      if (target === void 0) return rejected2("NOT_FOUND");
      if ((millisOf(target.get("temporaryEntryValidatedAt")) ?? 0) > 0) return rejected2("ENTRY_USED");
      const page = await tx.get(pageRef2);
      const qr = await tx.get(qrRef);
      const now = Date.now();
      const firstName = request.firstName || stringOf(target.get("name"));
      const lastName = request.lastName ? request.lastName.toUpperCase() : stringOf(target.get("lastNameAbbreviation"));
      const renamed = { ...request, firstName, lastName };
      tx.update(target.ref, {
        name: firstName,
        lastNameAbbreviation: lastName,
        lastModified: Math.max(now, (millisOf(target.get("lastModified")) ?? 0) + 1),
        sourceDeviceId: SERVER_SOURCE
      });
      const patch = renamedPage(page.data(), renamed, now);
      if (patch !== null) tx.update(pageRef2, patch);
      const item = qr.data()?.items?.[request.guestKey ?? ""];
      if (item !== void 0 && item !== null && typeof item === "object") {
        tx.update(qrRef, { [`items.${request.guestKey}.name`]: `${firstName} ${lastName}`.trim() });
      }
      return DONE2;
    });
  } catch (e) {
    logger5.error("name not saved", { orgId, requestId, code: errorCode4(e) });
    return rejected2("SAVE_FAILED");
  }
}
function renamedPage(data, request, now) {
  if (data === void 0 || typeof data.payload !== "string") return null;
  let payload;
  try {
    payload = JSON.parse(data.payload);
  } catch {
    return null;
  }
  if (!Array.isArray(payload?.groups)) return null;
  for (const group of payload.groups) {
    if (!Array.isArray(group?.guests)) continue;
    for (const g of group.guests) {
      if (g?.guestKey === request.guestKey) {
        g.firstName = request.firstName;
        g.lastName = request.lastName;
      }
    }
  }
  const text = JSON.stringify(payload);
  return { payload: text, contentHash: sha256(text), updatedAt: now };
}
async function complete(ref, result) {
  const review = result.status === "PENDING_REVIEW" ? { reviewAt: FieldValue.serverTimestamp() } : {};
  await ref.set({ status: result.status, reason: result.reason, processedAt: Date.now(), ...review }, { merge: true });
}
async function checkGuestSpace(db, orgId) {
  if (!await guestPortalEnabled(db, orgId)) throw new Deferred("GUEST_SPACE_OFF");
}
var volunteers = (db, orgId) => db.collection(`orgs/${orgId}/volunteers`);
var guests = (db, orgId) => db.collection(`orgs/${orgId}/guests`);
var PROFILE_KINDS = {
  VOLUNTEER: {
    collection: volunteers,
    page: "volunteerPortal",
    photoPath: volunteerPhotoPath,
    owner: (docs, uid) => docs.find((d) => isOwner(d, uid))
  },
  GUEST: {
    collection: guests,
    page: "guestPortal",
    photoPath: guestPhotoPath,
    owner: (docs, uid) => guestOwnerOf(docs, uid) ?? void 0
  }
};
async function volunteerHasPhoto(db, orgId, uid) {
  if (!await profilePhotosOn(db, orgId)) return false;
  const linked = await volunteers(db, orgId).where("portalUid", "==", uid).get();
  return linked.docs.some(
    (d) => isOwner(d, uid) && (!isBlankValue(d.get("profilePhotoPath")) || !isBlankValue(d.get("profilePhotoUrl")))
  );
}
async function updateProfile(db, bucket, orgId, requestId, request, kind) {
  try {
    return await saveProfile(db, bucket, orgId, requestId, request, kind);
  } finally {
    if (request.photo) {
      await bucket.file(portalUploadPath(orgId, request.uid)).delete({ ignoreNotFound: true }).catch(() => void 0);
    }
  }
}
async function saveProfile(db, bucket, orgId, requestId, request, kind) {
  const k = PROFILE_KINDS[kind];
  const projectionRef = db.doc(`orgs/${orgId}/${k.page}/${request.uid}`);
  let photo = null;
  let ownerId = "";
  if (request.photo) {
    const linked = await k.collection(db, orgId).where("portalUid", "==", request.uid).get();
    const owner = k.owner(linked.docs, request.uid);
    if (owner === void 0) return rejected2("NO_ACCESS");
    if (!await profilePhotosOn(db, orgId)) return rejected2("INVALID");
    const bytes = await readJpeg(bucket, portalUploadPath(orgId, request.uid));
    if (bytes === null) return rejected2("INVALID");
    const accountPhoto = kind === "VOLUNTEER" || !await volunteerHasPhoto(db, orgId, request.uid);
    try {
      photo = await savePhoto(bucket, orgId, k.photoPath(orgId, owner.id), accountPhoto ? request.uid : null, bytes);
    } catch (e) {
      logger5.error("photo not saved", { orgId, requestId, code: errorCode4(e) });
      return rejected2("SAVE_FAILED");
    }
    ownerId = owner.id;
  }
  try {
    return await db.runTransaction(async (tx) => {
      const linked = await tx.get(k.collection(db, orgId).where("portalUid", "==", request.uid));
      const owner = k.owner(linked.docs, request.uid);
      if (owner === void 0) return rejected2("NO_ACCESS");
      if (photo !== null && owner.id !== ownerId) return rejected2("SAVE_FAILED");
      const projection = await tx.get(projectionRef);
      const now = Date.now();
      const lastName = request.lastName.toUpperCase();
      tx.update(owner.ref, {
        name: request.firstName,
        lastNameAbbreviation: lastName,
        phone: request.phone,
        ...request.gender !== void 0 ? { gender: request.gender } : {},
        ...photo !== null ? { profilePhotoPath: photo.path, profilePhotoUrl: photo.url } : {},
        lastModified: Math.max(now, (millisOf(owner.get("lastModified")) ?? 0) + 1),
        sourceDeviceId: SERVER_SOURCE
      });
      const fields = { firstName: request.firstName, lastName, phone: request.phone };
      if (request.gender !== void 0) fields.gender = request.gender;
      if (photo !== null && photo.account) Object.assign(fields, { hasPhoto: true, photoVersion: photo.version });
      const patch = patchedProjection(projection.data(), fields, now);
      if (patch !== null) tx.update(projectionRef, patch);
      return DONE2;
    });
  } catch (e) {
    logger5.error("profile not saved", { orgId, requestId, code: errorCode4(e) });
    return rejected2("SAVE_FAILED");
  }
}
async function savePhoto(bucket, orgId, path, uid, bytes) {
  const token = randomUUID();
  await bucket.file(path).save(bytes, {
    contentType: "image/jpeg",
    resumable: false,
    metadata: { metadata: { firebaseStorageDownloadTokens: token } }
  });
  if (uid !== null) {
    await bucket.file(portalPhotoPath(orgId, uid)).save(bytes, { contentType: "image/jpeg", resumable: false });
  }
  const url = `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(path)}?alt=media&token=${token}`;
  return { path, url, version: sha256(url).slice(0, 16), account: uid !== null };
}
function claimAddress(d) {
  if (!boolOf(d.get("isTemporaryGuest"))) return kotlinTrim(stringOf(d.get("email"))).toLowerCase();
  const portal = stringOf(d.get("temporaryPortalEmail"));
  const address = kotlinTrim(portal) === "" ? stringOf(d.get("temporaryContactEmail")) : portal;
  return kotlinTrim(address).toLowerCase();
}
async function handleClaim(db, orgId, requestId, request) {
  const uid = request.uid;
  const [allVolunteers, allGuests, guestSpace, tempSpace] = await Promise.all([
    volunteers(db, orgId).select("email", "portalEnabled", "portalUid").get(),
    guests(db, orgId).select(
      "email",
      "portalEnabled",
      "portalUid",
      "isTemporaryGuest",
      "isVolunteerBenefit",
      "temporaryPortalEmail",
      "temporaryContactEmail"
    ).get(),
    guestPortalEnabled(db, orgId),
    temporaryGuestPortalEnabled(db, orgId)
  ]);
  const sameEmail = (d) => boolOf(d.get("portalEnabled")) && kotlinTrim(stringOf(d.get("email"))).toLowerCase() === request.email;
  const owner = allVolunteers.docs.some((d) => isOwner(d, uid));
  let volunteerToLink = null;
  if (!owner) {
    const candidates = allVolunteers.docs.filter(sameEmail);
    const free = candidates.filter((d) => isBlankValue(d.get("portalUid")));
    if (candidates.length > 0 && free.length !== 1) return rejected2("LINKED_ELSEWHERE");
    volunteerToLink = free[0]?.ref ?? null;
  }
  const claimable = (d) => {
    if (!boolOf(d.get("portalEnabled"))) return false;
    if (boolOf(d.get("isTemporaryGuest"))) return tempSpace;
    if (boolOf(d.get("isVolunteerBenefit"))) return false;
    return guestSpace;
  };
  const open = allGuests.docs.filter(claimable);
  const guestOwned = open.some((d) => stringOf(d.get("portalUid")) === uid);
  const targets = open.filter((d) => stringOf(d.get("portalUid")) !== uid && claimAddress(d) === request.email);
  const foreign = targets.filter((d) => !isBlankValue(d.get("portalUid")));
  const hasAccess = owner || guestOwned;
  if (foreign.length > 0 && !hasAccess) return rejected2("LINKED_ELSEWHERE");
  const freeGuests = targets.filter((d) => isBlankValue(d.get("portalUid")));
  if (volunteerToLink === null && freeGuests.length === 0) return hasAccess ? DONE2 : rejected2("NO_ACCESS");
  const guestStillFree = (d) => claimable(d) && claimAddress(d) === request.email && isBlankValue(d.get("portalUid"));
  try {
    return await db.runTransaction(async (tx) => {
      const [linked, volunteerSnap, ...guestSnaps] = await Promise.all([
        tx.get(volunteers(db, orgId).where("portalUid", "==", uid)),
        volunteerToLink !== null ? tx.get(volunteerToLink) : Promise.resolve(null),
        ...freeGuests.map((d) => tx.get(d.ref))
      ]);
      const linkVolunteer = volunteerSnap !== null && !linked.docs.some((d) => isOwner(d, uid));
      if (linkVolunteer && (!volunteerSnap.exists || !sameEmail(volunteerSnap) || !isBlankValue(volunteerSnap.get("portalUid")))) {
        return rejected2("SAVE_FAILED");
      }
      if (guestSnaps.some((g) => !g.exists || !guestStillFree(g))) return rejected2("SAVE_FAILED");
      const now = Date.now();
      const linkFields = (snap) => ({
        portalUid: uid,
        lastModified: Math.max(now, (millisOf(snap.get("lastModified")) ?? 0) + 1),
        sourceDeviceId: SERVER_SOURCE
      });
      if (linkVolunteer) tx.update(volunteerSnap.ref, linkFields(volunteerSnap));
      for (const g of guestSnaps) tx.update(g.ref, linkFields(g));
      return DONE2;
    });
  } catch (e) {
    logger5.error("claim not saved", { orgId, requestId, code: errorCode4(e) });
    return rejected2("SAVE_FAILED");
  }
}
async function sendQr(db, mail, orgId, request) {
  const linked = await volunteers(db, orgId).where("portalUid", "==", request.uid).get();
  const owner = linked.docs.find((d) => isOwner(d, request.uid));
  if (owner === void 0) return rejected2("NO_ACCESS");
  if (boolOf(owner.get("isAdmin"))) return rejected2("NOT_ALLOWED");
  const email = kotlinTrim(stringOf(owner.get("email")));
  if (email === "") return rejected2("NO_EMAIL");
  const to = safeRecipient(email);
  if (to === null) return rejected2("NO_EMAIL");
  const [template, association] = await Promise.all([
    db.doc(`orgs/${orgId}/portalMail/default`).get(),
    associationName(db, orgId)
  ]);
  const message = await buildQrMail(parseMailTemplate(template.data()), stringOf(owner.get("name")), owner.id);
  const result = await sendMail({ ...message, to, fromName: association.trim().slice(0, MAX_LABEL2) }, mail);
  return result.sent ? DONE2 : rejected2(result.failure === RATE_FAILURE ? "RATE" : "SEND_FAILED");
}
async function sendGuestQr(db, mail, orgId, request) {
  const linked = await guests(db, orgId).where("portalUid", "==", request.uid).get();
  const owner = guestOwnerOf(linked.docs, request.uid);
  if (owner === null) return rejected2("NO_ACCESS");
  if (boolOf(owner.get("isAdmin"))) return rejected2("NOT_ALLOWED");
  const email = kotlinTrim(stringOf(owner.get("email")));
  if (email === "") return rejected2("NO_EMAIL");
  const to = safeRecipient(email);
  if (to === null) return rejected2("NO_EMAIL");
  const [template, association] = await Promise.all([publishedGuestTemplate(db, orgId), associationName(db, orgId)]);
  if (template === null) throw new Deferred("NO_TEMPLATE");
  const message = await buildQrMail(template, stringOf(owner.get("name")), owner.id);
  const result = await sendMail({ ...message, to, fromName: association.trim().slice(0, MAX_LABEL2) }, mail);
  return result.sent ? DONE2 : rejected2(result.failure === RATE_FAILURE ? "RATE" : "SEND_FAILED");
}
var zurich = new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Zurich", year: "numeric", month: "2-digit", day: "2-digit" });
function dayOf(millis) {
  const parts = zurich.formatToParts(new Date(millis));
  const get2 = (type) => Number(parts.find((p) => p.type === type)?.value);
  return get2("year") * 1e4 + get2("month") * 100 + get2("day");
}
function hasJobToCertify(docs, request) {
  const fromDay = Number(request.from?.replace(/-/g, ""));
  const toDay = Number(request.to?.replace(/-/g, ""));
  const today = dayOf(Date.now());
  const wanted = new Set(request.jobTypes ?? []);
  return docs.some((d) => {
    const jobTypeName = kotlinTrim(stringOf(d.get("jobTypeName")));
    const millis = millisOf(d.get("date"));
    if (jobTypeName === "" || millis === null || !Number.isFinite(new Date(millis).getTime())) return false;
    const day = dayOf(millis);
    return day >= fromDay && day <= toDay && day <= today && wanted.has(jobTypeName);
  });
}
async function reviewCertificate(db, orgId, request) {
  if (await institutionSetting(db, orgId, "volunteer_portal_certificate_enabled") !== "true") return rejected2("NOT_ALLOWED");
  const published = (await db.doc(`orgs/${orgId}/portalMail/certificate`).get()).data();
  const rawTemplate = published?.template;
  const template = rawTemplate !== null && typeof rawTemplate === "object" ? parseTemplate(rawTemplate) : null;
  if (published === void 0 || template === null) return rejected2("NO_TEMPLATE");
  const linked = await volunteers(db, orgId).where("portalUid", "==", request.uid).get();
  const owner = linked.docs.find((d) => isOwner(d, request.uid));
  if (owner === void 0) return rejected2("NO_ACCESS");
  if (safeRecipient(kotlinTrim(stringOf(owner.get("email")))) === null) return rejected2("NO_EMAIL");
  const jobDocs = await db.collection(`orgs/${orgId}/jobs`).where("volunteerId", "==", owner.id).get();
  return hasJobToCertify(jobDocs.docs, request) ? REVIEW : rejected2("NOTHING_TO_CERTIFY");
}

// src/outbox.ts
import * as logger6 from "firebase-functions/logger";
import { randomUUID as randomUUID2 } from "node:crypto";
import { FieldValue as FieldValue2 } from "firebase-admin/firestore";
var OUTBOX_SCHEMA = 1;
var MAX_RAW_LENGTH = 9e5;
var MAX_LABEL3 = 80;
function parseOutbox(data) {
  if (data === void 0 || data.schema !== OUTBOX_SCHEMA) return null;
  const { to, raw, fromName } = data;
  if (typeof to !== "string" || typeof raw !== "string") return null;
  if (raw.length === 0 || raw.length > MAX_RAW_LENGTH) return null;
  if (headerEnd(raw) < 0) return null;
  return { to, raw, fromName: typeof fromName === "string" ? fromName.slice(0, MAX_LABEL3) : "" };
}
function headerEnd(raw) {
  const crlf = raw.indexOf("\r\n\r\n");
  if (crlf >= 0) return crlf;
  return raw.indexOf("\n\n");
}
var REPLACED = /* @__PURE__ */ new Set(["from", "sender", "to", "cc", "bcc", "date", "message-id", "return-path"]);
var CONTROL2 = /[\u0000-\u001F\u007F]+/g;
function displayName(name) {
  const clean2 = name.replace(CONTROL2, " ").trim();
  if (clean2 === "") return "";
  if (/^[\x20-\x7E]*$/.test(clean2)) return `"${clean2.replace(/["\\]/g, "\\$&")}"`;
  return `=?UTF-8?B?${Buffer.from(clean2, "utf8").toString("base64")}?=`;
}
function rewriteHeaders(raw, from, fromName, to, now) {
  const end = headerEnd(raw);
  const eol = raw.startsWith("\r\n", end) ? "\r\n" : "\n";
  const lines = raw.slice(0, end).split(/\r?\n/);
  const kept = [];
  let dropping = false;
  for (const line of lines) {
    if (/^[ \t]/.test(line)) {
      if (!dropping) kept.push(line);
      continue;
    }
    const name = line.slice(0, Math.max(0, line.indexOf(":"))).trim().toLowerCase();
    dropping = REPLACED.has(name);
    if (!dropping) kept.push(line);
  }
  const shown = displayName(fromName);
  const domain = from.slice(from.lastIndexOf("@") + 1);
  const head = [
    `From: ${shown === "" ? from : `${shown} <${from}>`}`,
    `To: ${to}`,
    `Date: ${now.toUTCString().replace("GMT", "+0000")}`,
    `Message-ID: <${randomUUID2()}@${domain}>`,
    ...kept
  ];
  return head.join("\r\n") + "\r\n" + raw.slice(end + eol.length);
}
var isClaimable4 = (d) => d.status === "PENDING";
var errorCode5 = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
async function onOutboxDocument(db, mail, orgId, id, current) {
  if (current === void 0 || !isClaimable4(current)) return;
  const ref = db.doc(`orgs/${orgId}/mailOutbox/${id}`);
  let answer;
  try {
    const claimed = await claim(ref, isClaimable4);
    if (claimed === null) return;
    answer = await sendClaimed(mail, claimed);
    const { reason, failure } = answer;
    await ref.set(
      { status: reason === "" ? "DONE" : "REJECTED", reason, failure, processedAt: Date.now(), raw: FieldValue2.delete(), to: FieldValue2.delete() },
      { merge: true }
    );
  } catch (e) {
    logger6.error("outbox mail failed", { orgId, id, code: errorCode5(e) });
    try {
      await ref.update({ raw: FieldValue2.delete(), to: FieldValue2.delete() });
    } catch {
    }
    return;
  }
  try {
    await touchStatus(db, orgId);
  } catch (e) {
    logger6.error("server status not written", { orgId, id, code: errorCode5(e) });
  }
  logger6.info("outbox mail processed", { orgId, id, reason: answer.reason, failure: answer.failure });
}
async function sendClaimed(mail, claimed) {
  const parsed = parseOutbox(claimed);
  if (parsed === null) return { reason: "INVALID", failure: "" };
  const to = safeRecipient(parsed.to);
  if (to === null) return { reason: "BAD_ADDRESS", failure: "" };
  const result = await sendRawMail(
    { to, fromName: parsed.fromName, build: (from, now) => rewriteHeaders(parsed.raw, from, parsed.fromName, to, now) },
    mail
  );
  if (result.sent) return { reason: "", failure: "" };
  return result.failure === RATE_FAILURE ? { reason: "RATE", failure: "" } : { reason: "SEND_FAILED", failure: result.failure };
}

// src/approvals.ts
import * as logger7 from "firebase-functions/logger";
import { FieldValue as FieldValue3 } from "firebase-admin/firestore";

// src/certificatePdf.ts
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import fontkit from "@pdf-lib/fontkit";
import { PDFDocument, rgb } from "pdf-lib";
var SIZE_PT = { SMALL: 9, NORMAL: 11, LARGE: 14, TITLE: 22 };
var LEADING = 1.5;
var PARAGRAPH_GAP = 1.1;
var TITLE_GAP_AFTER = 28;
var DATE_GAP_BEFORE = 24;
var LOGO_GAP = 14;
var RULE_HEIGHT = 50;
var SIGNATURE_GAP = 44;
var BULLET_INDENT = 14;
function tokenize(p) {
  const out = [];
  for (const r of p.runs) {
    for (const part of r.text.split(/(\n|[^\S\n]+)/)) {
      if (part === "") continue;
      if (part === "\n") out.push({ br: true });
      else out.push({ text: part, b: r.b, i: r.i, u: r.u, space: /^\s+$/.test(part) });
    }
  }
  return out;
}
function layoutParagraphs(paragraphs2, width, measure) {
  const lines = [];
  paragraphs2.forEach((p, index) => {
    const size = SIZE_PT[p.size];
    const prevTitle = index > 0 && paragraphs2[index - 1].size === "TITLE";
    const indent = p.bullet ? BULLET_INDENT : 0;
    const avail = width - indent;
    const rows = [];
    const hardBreak = [];
    let cur = [];
    let curWidth = 0;
    let pendingSpace = null;
    const flush = (hard) => {
      rows.push(cur);
      hardBreak.push(hard);
      cur = [];
      curWidth = 0;
      pendingSpace = null;
    };
    const add = (text, t) => {
      const last = cur[cur.length - 1];
      const merged = last && last.b === t.b && last.i === t.i && last.u === t.u ? last.text + text : null;
      if (merged !== null) {
        const w = measure(merged, t.b, t.i, size);
        curWidth += w - last.width;
        last.text = merged;
        last.width = w;
      } else {
        const w = measure(text, t.b, t.i, size);
        cur.push({ text, b: t.b, i: t.i, u: t.u, width: w });
        curWidth += w;
      }
    };
    for (const tok of tokenize(p)) {
      if ("br" in tok) {
        flush(true);
        continue;
      }
      if (tok.space) {
        if (cur.length > 0) pendingSpace = { text: tok.text, b: tok.b, i: tok.i, u: tok.u };
        continue;
      }
      const spaceW = pendingSpace ? measure(pendingSpace.text, pendingSpace.b, pendingSpace.i, size) : 0;
      const wordW = measure(tok.text, tok.b, tok.i, size);
      if (curWidth + spaceW + wordW <= avail) {
        if (pendingSpace) add(pendingSpace.text, pendingSpace);
        pendingSpace = null;
        add(tok.text, tok);
        continue;
      }
      if (cur.length > 0) flush(false);
      pendingSpace = null;
      if (wordW <= avail) {
        add(tok.text, tok);
        continue;
      }
      let piece = "";
      for (const ch of Array.from(tok.text)) {
        if (piece !== "" && measure(piece + ch, tok.b, tok.i, size) > avail) {
          add(piece, tok);
          flush(false);
          piece = "";
        }
        piece += ch;
      }
      if (piece !== "") add(piece, tok);
    }
    if (cur.length > 0 || rows.length === 0) flush(true);
    rows.forEach((segs, r) => {
      const isLast = r === rows.length - 1 || hardBreak[r];
      const lineWidth = segs.reduce((s, x2) => s + x2.width, 0);
      let x = indent;
      if (p.align === "CENTER") x = indent + (avail - lineWidth) / 2;
      else if (p.align === "RIGHT") x = indent + (avail - lineWidth);
      lines.push({
        x,
        size,
        gapBefore: r === 0 && index > 0 ? Math.max(size * PARAGRAPH_GAP, prevTitle ? TITLE_GAP_AFTER : 0) : 0,
        bullet: p.bullet && r === 0,
        justify: p.align === "JUSTIFY" && !isLast,
        last: isLast,
        segments: segs
      });
    });
  });
  return lines;
}
var FILES = {
  "400": ["nunito-400.ttf"],
  "700": ["nunito-700.ttf"],
  "400i": ["nunito-latin-400-italic.woff", "nunito-latin-ext-400-italic.woff"],
  "700i": ["nunito-latin-700-italic.woff", "nunito-latin-ext-700-italic.woff"]
};
var fontBytes = /* @__PURE__ */ new Map();
function loadFile(name) {
  let p = fontBytes.get(name);
  if (!p) {
    p = readFile(fileURLToPath(new URL(`../assets/${name}`, import.meta.url)));
    fontBytes.set(name, p);
    p.catch(() => {
      if (fontBytes.get(name) === p) fontBytes.delete(name);
    });
  }
  return p;
}
var faceKey = (b, i) => b ? i ? "700i" : "700" : i ? "400i" : "400";
function pieces(face, text) {
  const out = [];
  for (const ch of Array.from(text)) {
    const cp = ch.codePointAt(0);
    let idx = face.has.findIndex((h) => h(cp));
    if (idx < 0) idx = 0;
    const last = out[out.length - 1];
    if (last && last.font === face.fonts[idx]) last.text += ch;
    else out.push({ font: face.fonts[idx], text: ch });
  }
  return out;
}
async function loadFaces(doc) {
  doc.registerFontkit(fontkit);
  const faces = {};
  for (const key of Object.keys(FILES)) {
    const fonts = [];
    const has = [];
    for (const name of FILES[key]) {
      const bytes = await loadFile(name);
      const kit = fontkit.create(bytes);
      has.push((cp) => kit.hasGlyphForCodePoint(cp));
      fonts.push(await doc.embedFont(bytes, { subset: true }));
    }
    faces[key] = { fonts, has };
  }
  return faces;
}
function clean(text, faces) {
  let out = "";
  for (const ch of Array.from(text)) {
    const cp = ch.codePointAt(0);
    if (ch === "\n" || /\s/.test(ch)) {
      out += ch === "\n" ? "\n" : " ";
    } else if (cp < 32 || cp >= 127 && cp < 160) {
      continue;
    } else if (faces["400"].has.some((h) => h(cp)) || faces["400i"].has.some((h) => h(cp))) {
      out += ch;
    } else {
      out += "?";
    }
  }
  return out;
}
var PAGE_W = 595.28;
var PAGE_H = 841.89;
var MARGIN = 70.87;
var FOOTER_BASE = 38;
var INK = rgb(0.1, 0.1, 0.12);
var GREY = rgb(0.45, 0.45, 0.48);
var RULE = rgb(0.75, 0.75, 0.78);
var lineHeight = (l) => l.size * LEADING;
async function embedImage(doc, bytes) {
  if (!bytes || bytes.length === 0) return null;
  try {
    return await doc.embedPng(bytes);
  } catch {
    try {
      return await doc.embedJpg(bytes);
    } catch {
      return null;
    }
  }
}
async function renderCertificatePdf(input) {
  const doc = await PDFDocument.create();
  doc.setTitle(input.title);
  doc.setAuthor("");
  doc.setProducer("");
  doc.setCreator("");
  doc.setSubject("");
  doc.setKeywords([]);
  const faces = await loadFaces(doc);
  const measure = (text, b, i, size) => pieces(faces[faceKey(b, i)], text).reduce((s, p) => s + p.font.widthOfTextAtSize(p.text, size), 0);
  const prep = (ps) => ps.map((p) => ({ ...p, runs: p.runs.map((r) => ({ ...r, text: clean(r.text, faces) })) }));
  const textW = PAGE_W - 2 * MARGIN;
  const paragraphs2 = prep(input.paragraphs);
  const titleAt = paragraphs2.findIndex((p) => p.size === "TITLE");
  const headerCount = titleAt > 0 ? titleAt : 0;
  const items = [];
  const logo = await embedImage(doc, input.logoPng);
  if (logo) {
    const scale = Math.min(48 / logo.height, 200 / logo.width);
    const w = logo.width * scale;
    const h = logo.height * scale;
    const align = paragraphs2[0]?.align ?? "LEFT";
    const x = align === "CENTER" ? (textW - w) / 2 : align === "RIGHT" ? textW - w : 0;
    items.push({ kind: "image", image: logo, w, h, x, gapBefore: 0 });
  }
  const logoGap = logo ? LOGO_GAP : 0;
  const headerLines = layoutParagraphs(paragraphs2.slice(0, headerCount), textW, measure);
  headerLines.forEach((line, k) => {
    items.push({ kind: "line", line: k === 0 && logo ? { ...line, gapBefore: logoGap } : line });
  });
  if (headerCount > 0) items.push({ kind: "rule", height: RULE_HEIGHT });
  const bodyLines = layoutParagraphs(paragraphs2.slice(headerCount), textW, measure);
  let dateIdx = bodyLines.length - 1;
  while (dateIdx > 0 && bodyLines[dateIdx].gapBefore === 0) dateIdx--;
  bodyLines.forEach((line, k) => {
    const gap = k === dateIdx && k > 0 ? Math.max(line.gapBefore, DATE_GAP_BEFORE) : line.gapBefore;
    items.push({ kind: "line", line: { ...line, gapBefore: gap } });
  });
  const sig = await embedImage(doc, input.signatureImage);
  const signerLines = [];
  const signerName = clean(input.signer.name, faces).trim();
  const signerTitle = clean(input.signer.title, faces).trim();
  const plain = (text, b) => ({
    align: "RIGHT",
    size: "NORMAL",
    bullet: false,
    runs: [{ text, b, i: false, u: false }]
  });
  if (signerName) signerLines.push(...layoutParagraphs([plain(signerName, true)], textW, measure));
  if (signerTitle) signerLines.push(...layoutParagraphs([plain(signerTitle, false)], textW, measure));
  if (sig || signerLines.length > 0) {
    let imgItem = null;
    if (sig) {
      const scale = Math.min(120 / sig.width, 60 / sig.height);
      const w = sig.width * scale;
      imgItem = { kind: "image", image: sig, w, h: sig.height * scale, x: textW - w, gapBefore: 0 };
    }
    if (imgItem) items.push(imgItem);
    items.push({ kind: "signer", lines: signerLines, gapBefore: SIGNATURE_GAP, afterImage: imgItem !== null });
  }
  const footerLines = layoutParagraphs(
    prep(input.footer).map((p) => ({ ...p, size: "SMALL" })),
    textW,
    measure
  );
  const footerH = footerLines.reduce((s, l) => s + lineHeight(l), 0);
  const bottomLimit = FOOTER_BASE + footerH + (footerLines.length > 0 ? 18 : 0);
  const top = PAGE_H - MARGIN;
  const drawLine = (page2, line, topY, left, color = INK) => {
    const baseline = topY - line.size * 1.08;
    if (line.bullet) {
      const bullet = faces["400"].has[0]("\u2022".codePointAt(0)) ? "\u2022" : "-";
      page2.drawText(bullet, { x: left, y: baseline, size: line.size, font: faces["400"].fonts[0], color });
    }
    let spaceExtra = 0;
    if (line.justify) {
      const spaces = line.segments.reduce((n, s) => n + (s.text.match(/ /g)?.length ?? 0), 0);
      const used = line.segments.reduce((s, x2) => s + x2.width, 0);
      const target = textW - line.x;
      if (spaces > 0 && used < target) spaceExtra = (target - used) / spaces;
    }
    let x = left + line.x;
    for (const seg of line.segments) {
      const face = faces[faceKey(seg.b, seg.i)];
      const start = x;
      const words = spaceExtra > 0 ? seg.text.split(/( )/) : [seg.text];
      for (const word of words) {
        if (word === "") continue;
        for (const piece of pieces(face, word)) {
          if (piece.text.trim() !== "") {
            page2.drawText(piece.text, { x, y: baseline, size: line.size, font: piece.font, color });
          }
          x += piece.font.widthOfTextAtSize(piece.text, line.size);
        }
        if (word === " ") x += spaceExtra;
      }
      if (seg.u) {
        page2.drawLine({ start: { x: start, y: baseline - 1.6 }, end: { x, y: baseline - 1.6 }, thickness: 0.6, color });
      }
    }
  };
  const drawFooter = (page2) => {
    let y2 = FOOTER_BASE + footerH;
    for (const l of footerLines) {
      drawLine(page2, l, y2, MARGIN, GREY);
      y2 -= lineHeight(l);
    }
  };
  let page = doc.addPage([PAGE_W, PAGE_H]);
  drawFooter(page);
  let y = top;
  const newPage = () => {
    page = doc.addPage([PAGE_W, PAGE_H]);
    drawFooter(page);
    y = top;
  };
  for (const item of items) {
    if (item.kind === "line") {
      const h = item.line.gapBefore + lineHeight(item.line);
      if (y - h < bottomLimit && y < top) newPage();
      const gap = y === top ? 0 : item.line.gapBefore;
      drawLine(page, item.line, y - gap, MARGIN);
      y -= gap + lineHeight(item.line);
    } else if (item.kind === "rule") {
      const mid = item.height / 2;
      if (y - item.height < bottomLimit && y < top) newPage();
      page.drawLine({
        start: { x: MARGIN, y: y - mid },
        end: { x: PAGE_W - MARGIN, y: y - mid },
        thickness: 0.5,
        color: RULE
      });
      y -= item.height;
    } else if (item.kind === "image") {
      const next = items[items.indexOf(item) + 1];
      const follow = next && next.kind === "signer" ? next.gapBefore + next.lines.reduce((s, l) => s + lineHeight(l), 0) : 0;
      if (y - item.h - follow - (item.gapBefore + SIGNATURE_GAP) < bottomLimit && y < top && next?.kind === "signer") newPage();
      const gap = next?.kind === "signer" && y !== top ? SIGNATURE_GAP : item.gapBefore;
      page.drawImage(item.image, { x: MARGIN + item.x, y: y - gap - item.h, width: item.w, height: item.h });
      y -= gap + item.h + 4;
    } else {
      const afterImage = item.afterImage;
      const h = item.lines.reduce((s, l) => s + lineHeight(l), 0);
      if (!afterImage && y - h - item.gapBefore < bottomLimit && y < top) newPage();
      if (!afterImage && y !== top) y -= item.gapBefore;
      for (const l of item.lines) {
        drawLine(page, l, y, MARGIN);
        y -= lineHeight(l);
      }
    }
  }
  return doc.save();
}

// src/approvals.ts
var MAX_TEXT_JSON = 2e5;
var MAX_SIGNER_IMAGE = 2e5;
var MAX_LABEL4 = 80;
var isObj2 = (v) => typeof v === "object" && v !== null && !Array.isArray(v);
var ALIGNS2 = ["LEFT", "CENTER", "RIGHT", "JUSTIFY"];
var SIZES2 = ["SMALL", "NORMAL", "LARGE", "TITLE"];
function paragraphs(raw) {
  if (!Array.isArray(raw)) return null;
  for (const p of raw) {
    if (!isObj2(p) || !ALIGNS2.includes(p.align) || !SIZES2.includes(p.size) || typeof p.bullet !== "boolean") return null;
    if (!Array.isArray(p.runs)) return null;
    for (const r of p.runs) {
      if (!isObj2(r) || typeof r.text !== "string") return null;
      if (typeof r.b !== "boolean" || typeof r.i !== "boolean" || typeof r.u !== "boolean") return null;
    }
  }
  return raw;
}
var isTime = (v) => typeof v === "number" && Number.isFinite(v) || v instanceof Date || isObj2(v) && typeof v.toMillis === "function";
function parseApproval(raw) {
  if (!isObj2(raw)) return null;
  const body = paragraphs(raw.body);
  const footer = paragraphs(raw.footer);
  if (body === null || footer === null) return null;
  if (JSON.stringify(body).length + JSON.stringify(footer).length > MAX_TEXT_JSON) return null;
  const signer = raw.signer;
  if (!isObj2(signer) || typeof signer.name !== "string" || typeof signer.title !== "string" || typeof signer.imageBase64 !== "string") return null;
  if (signer.imageBase64.length > MAX_SIGNER_IMAGE) return null;
  if (typeof raw.title !== "string" || typeof raw.approvedBy !== "string" || !isTime(raw.approvedAt)) return null;
  const common = {
    body,
    footer,
    title: raw.title,
    signer: { name: signer.name, title: signer.title, imageBase64: signer.imageBase64 },
    approvedBy: raw.approvedBy,
    approvedAt: raw.approvedAt
  };
  if (raw.kind === "REQUEST") {
    return typeof raw.requestId === "string" && raw.requestId !== "" ? { ...common, kind: "REQUEST", requestId: raw.requestId } : null;
  }
  if (raw.kind === "DIRECT") {
    if (typeof raw.email !== "string" || typeof raw.firstName !== "string" || typeof raw.lastName !== "string") return null;
    return { ...common, kind: "DIRECT", email: raw.email, firstName: raw.firstName, lastName: raw.lastName };
  }
  return null;
}
var NOT_SENT = { sent: false, failure: "" };
var failureReason = (result) => result.failure === RATE_FAILURE ? "RATE" : "SEND_FAILED";
var DEFAULT_MAIL = {
  fr: { subject: "Ton attestation de b\xE9n\xE9volat", body: "Bonjour {firstName}, voici ton attestation de b\xE9n\xE9volat pour {association}. Elle est jointe \xE0 cet e-mail." },
  en: { subject: "Your volunteer certificate", body: "Hello {firstName}, here is your volunteer certificate for {association}. It is attached to this e-mail." },
  de: { subject: "Deine Best\xE4tigung \xFCber ehrenamtliches Engagement", body: "Hallo {firstName}, hier ist deine Best\xE4tigung \xFCber dein ehrenamtliches Engagement bei {association}. Sie ist dieser E-Mail angeh\xE4ngt." },
  it: { subject: "La tua attestazione di volontariato", body: "Ciao {firstName}, ecco la tua attestazione di volontariato per {association}. La trovi in allegato a questa e-mail." },
  es: { subject: "Tu certificado de voluntariado", body: "Hola {firstName}, aqu\xED tienes tu certificado de voluntariado para {association}. Va adjunto a este correo." }
};
var fillMail = (text, firstName, association) => text.split("{firstName}").join(firstName).split("{association}").join(association);
var errorCode6 = (e) => {
  const code2 = e?.code;
  return code2 === void 0 ? "" : String(code2);
};
async function renderAndSend(db, mail, orgId, approval, to, firstName, lastName) {
  const published = (await db.doc(`orgs/${orgId}/portalMail/certificate`).get()).data();
  const rawTemplate = published?.template;
  const template = rawTemplate !== null && typeof rawTemplate === "object" ? parseTemplate(rawTemplate) : null;
  const language = template?.language ?? "en";
  const defaults = DEFAULT_MAIL[language] ?? DEFAULT_MAIL.en;
  const publishedAssociation = stringOf(published?.association).trim();
  const association = (publishedAssociation !== "" ? publishedAssociation : await associationName(db, orgId)).trim();
  const logoPng = logoBytes(stringOf(published?.logoBase64));
  const signature = approval.signer.imageBase64.trim();
  let pdf;
  try {
    pdf = await renderCertificatePdf({
      paragraphs: approval.body,
      footer: approval.footer,
      logoPng,
      signatureImage: signature === "" ? null : Buffer.from(signature, "base64"),
      signer: { name: approval.signer.name, title: approval.signer.title },
      title: approval.title
    });
  } catch (e) {
    logger7.error("certificate not rendered", { reason: "RENDER_FAILED", code: errorCode6(e) });
    return NOT_SENT;
  }
  if (isCapture()) {
    await db.collection("_testCertificate").add({ to, title: approval.title, body: approval.body, footer: approval.footer, capturedAt: Date.now() });
  }
  const m = template?.mail;
  const name = firstName.trim();
  const message = buildCertificateMail({
    to,
    fromName: ((m?.fromName.trim() ?? "") === "" ? association : m.fromName).trim().slice(0, MAX_LABEL4),
    fromAddress: m?.fromAddress.trim() ?? "",
    replyTo: m?.replyTo.trim() ?? "",
    subject: fillMail((m?.subject.trim() ?? "") === "" ? defaults.subject : m.subject, name, association),
    body: fillMail((m?.body.trim() ?? "") === "" ? defaults.body : m.body, name, association),
    pdf,
    fileName: certificateFileName(firstName, lastName, language),
    logoPng
  });
  return sendMail(message, mail);
}
async function onApprovalCreated(db, mail, orgId, approvalId, raw) {
  if (raw === void 0) return;
  const ref = db.doc(`orgs/${orgId}/certificateApprovals/${approvalId}`);
  try {
    if (raw.kind === "DIRECT") await sendDirect(db, mail, orgId, ref, raw);
    else await sendForRequest(db, mail, orgId, ref, approvalId, raw);
  } catch (e) {
    logger7.error("certificate approval failed", { orgId, reason: "FAILED", code: errorCode6(e) });
  }
}
async function sendDirect(db, mail, orgId, ref, raw) {
  const claimed = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || snap.get("status") !== void 0) return null;
    tx.update(ref, { status: STATUS_PROCESSING, processingAt: Date.now() });
    return snap.data();
  });
  if (claimed === null) return;
  const fail = async (reason) => {
    logger7.info("certificate not sent", { orgId, type: "DIRECT", reason });
    await ref.update({ status: "FAILED", reason, processedAt: Date.now() });
  };
  const approval = parseApproval(claimed);
  if (approval === null || approval.kind !== "DIRECT") return fail("INVALID");
  const to = safeRecipient(kotlinTrim(approval.email));
  if (to === null) return fail("NO_EMAIL");
  let result = NOT_SENT;
  try {
    result = await renderAndSend(db, mail, orgId, approval, to, approval.firstName, approval.lastName);
  } catch (e) {
    logger7.error("certificate not sent", { orgId, reason: "SEND_FAILED", code: errorCode6(e) });
  }
  if (!result.sent) return fail(failureReason(result));
  await ref.delete();
}
async function sendForRequest(db, mail, orgId, ref, approvalId, raw) {
  const requestId = typeof raw.requestId === "string" && raw.requestId !== "" ? raw.requestId : null;
  if (requestId === null) {
    await ref.delete();
    return;
  }
  const requestRef = db.doc(`orgs/${orgId}/portalRequests/${requestId}`);
  const approval = parseApproval(raw);
  try {
    const request = await db.runTransaction(async (tx) => {
      const snap = await tx.get(requestRef);
      if (!snap.exists) return null;
      const data = snap.data();
      if (data.type !== "CERTIFICATE_EMAIL" || data.status !== "APPROVED" || data.approvalId !== approvalId) return null;
      tx.update(requestRef, { status: STATUS_PROCESSING, processingAt: Date.now(), processingDevice: "server" });
      return data;
    });
    if (request === null) {
      logger7.info("approval ignored", { orgId, type: "REQUEST", reason: "NOT_APPROVED" });
      return;
    }
    const back = async (reason) => {
      logger7.info("certificate not sent", { orgId, uid: stringOf(request.uid), type: "REQUEST", reason });
      await requestRef.update({
        status: "PENDING_REVIEW",
        reason,
        processedAt: Date.now(),
        reviewAt: FieldValue3.serverTimestamp(),
        approvalId: FieldValue3.delete()
      });
    };
    if (approval === null || approval.kind !== "REQUEST") return back("INVALID");
    const uid = stringOf(request.uid);
    const linked = await db.collection(`orgs/${orgId}/volunteers`).where("portalUid", "==", uid).get();
    const owner = linked.docs.find((d) => isOwner(d, uid));
    if (owner === void 0) return back("NO_ACCESS");
    const to = safeRecipient(kotlinTrim(stringOf(owner.get("email"))));
    if (to === null) return back("NO_EMAIL");
    let result = NOT_SENT;
    try {
      result = await renderAndSend(db, mail, orgId, approval, to, stringOf(owner.get("name")), stringOf(owner.get("lastNameAbbreviation")));
    } catch (e) {
      logger7.error("certificate not sent", { orgId, uid, reason: "SEND_FAILED", code: errorCode6(e) });
    }
    if (!result.sent) return back(failureReason(result));
    logger7.info("certificate sent", { orgId, uid, type: "REQUEST" });
    await requestRef.update({ status: "DONE", reason: "", processedAt: Date.now(), approvalId: FieldValue3.delete() });
  } finally {
    await ref.delete().catch(() => void 0);
  }
}

// src/photobooth.ts
import * as logger8 from "firebase-functions/logger";
var HOUR2 = 36e5;
var DAY2 = 864e5;
var LINK_GRACE = 7 * DAY2;
var MAX_DELETIONS = 500;
var RUN_BUDGET_MS = 24e4;
var RULE2 = /^([1-9][0-9]{0,2}):([DMY])$/;
var TOKEN_KEY = "firebaseStorageDownloadTokens";
var LISTING_PAGE = 500;
var FILE_NAME = /^([A-Za-z0-9_-]{21})(_t)?\.jpg$/;
function parseAutoDelete(raw) {
  if (typeof raw !== "string") return null;
  const m = RULE2.exec(raw);
  return m === null ? null : { amount: Number(m[1]), unit: m[2] };
}
function autoDeleteCutoff(nowMillis, rule) {
  if (rule.unit === "D") return nowMillis - rule.amount * DAY2;
  const d = new Date(nowMillis);
  const months = rule.unit === "M" ? rule.amount : rule.amount * 12;
  const total = d.getUTCFullYear() * 12 + d.getUTCMonth() - months;
  const year = Math.floor(total / 12);
  const month = total - year * 12;
  const lastDay = new Date(Date.UTC(year, month + 1, 0)).getUTCDate();
  return Date.UTC(year, month, Math.min(d.getUTCDate(), lastDay), d.getUTCHours(), d.getUTCMinutes(), d.getUTCSeconds(), d.getUTCMilliseconds());
}
function mailIsConfigured(mail) {
  if (safeRecipient(mail.user().trim()) === null) return false;
  if (mail.mode() === "workspace") return mail.sa().trim() !== "";
  const password = mail.password().replace(/\s+/g, "");
  return password !== "" && password !== "unused";
}
var num = (v) => typeof v === "number" && Number.isFinite(v) ? v : null;
var errorName = (e) => e instanceof Error ? e.constructor.name : typeof e;
var isNotFound = (e) => e?.code === 404;
var photos = (r) => r.db.collection(`orgs/${r.orgId}/photoBoothPhotos`);
var links = (r) => r.db.collection(`orgs/${r.orgId}/photoBoothLinks`);
var outbox = (r) => r.db.collection(`orgs/${r.orgId}/mailOutbox`);
var filePath = (r, id, thumb) => `orgs/${r.orgId}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`;
var hasTime = (r) => Date.now() < r.deadline;
var canDelete = (r) => r.budget > 0 && hasTime(r);
async function deleteFiles(r, id) {
  for (const thumb of [false, true]) await r.bucket.file(filePath(r, id, thumb)).delete({ ignoreNotFound: true });
}
async function autoDelete(r) {
  const rule = parseAutoDelete(await institutionSetting(r.db, r.orgId, "photobooth_auto_delete"));
  if (rule === null) return;
  const cutoff = autoDeleteCutoff(r.now, rule);
  const snap = await photos(r).where("openUntil", "<=", r.now).select().get();
  for (const doc of snap.docs) {
    if (doc.createTime.toMillis() >= cutoff) continue;
    if (!canDelete(r)) break;
    try {
      await deleteFiles(r, doc.id);
      await doc.ref.delete();
      r.budget--;
      r.result.photosDeleted++;
    } catch (e) {
      r.result.errors++;
      logger8.warn("photobooth photo not deleted", { exception: errorName(e) });
    }
  }
}
async function cleanLinks(r) {
  const records = new Set((await photos(r).listDocuments()).map((d) => d.id));
  const snap = await links(r).get();
  for (const doc of snap.docs) {
    if (!canDelete(r)) break;
    try {
      if (!linkIsDead(r, doc.data(), doc.createTime.toMillis(), records)) continue;
      await doc.ref.delete();
      r.budget--;
      r.result.linksDeleted++;
    } catch (e) {
      r.result.errors++;
      logger8.warn("photobooth link not deleted", { exception: errorName(e) });
    }
  }
}
function linkIsDead(r, data, createdMillis, records) {
  const young = createdMillis >= r.now - HOUR2;
  if (data.probe === true) return !young;
  const expires = num(data.expiresAtMillis);
  if (expires !== null && expires + LINK_GRACE < r.now) return true;
  const closed = num(data.closedAtMillis);
  if (data.status === "CLOSED" && closed !== null && closed + LINK_GRACE < r.now) return true;
  if (young) return false;
  const list = data.photos;
  if (!Array.isArray(list) || list.length === 0) return false;
  const ids = list.map((p) => p?.id);
  if (!ids.every((id) => typeof id === "string")) return false;
  return !ids.some((id) => records.has(id));
}
async function removeDownloadTokens(bucket, orgId, id) {
  for (const thumb of [false, true]) {
    try {
      await bucket.file(`orgs/${orgId}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`).setMetadata({ metadata: { [TOKEN_KEY]: null } });
    } catch (e) {
      if (!isNotFound(e)) throw e;
    }
  }
}
async function seal(r) {
  const snap = await photos(r).where("openUntil", "<=", r.now).get();
  for (const doc of snap.docs) {
    if (!hasTime(r)) break;
    const openUntil = num(doc.get("openUntil"));
    if (openUntil === null) continue;
    const closed = num(doc.get("closedAtMillis")) ?? 0;
    const sealed = num(doc.get("sealedAtMillis")) ?? 0;
    if (sealed >= Math.max(openUntil, closed, 1)) continue;
    try {
      await removeDownloadTokens(r.bucket, r.orgId, doc.id);
      await doc.ref.update({ sealedAtMillis: r.now });
      r.result.sealed++;
    } catch (e) {
      r.result.errors++;
      logger8.warn("photobooth photo not sealed", { exception: errorName(e) });
    }
  }
}
async function orphans(r) {
  const recent = r.now - HOUR2;
  const snap = await photos(r).select("filesCheckedAtMillis").get();
  const known = new Set(snap.docs.map((d) => d.id));
  for (const doc of snap.docs) {
    if (!hasTime(r)) return;
    if (doc.createTime.toMillis() >= recent || doc.get("filesCheckedAtMillis") !== void 0) continue;
    try {
      const [present] = await r.bucket.file(filePath(r, doc.id, false)).exists();
      if (present) {
        await doc.ref.update({ filesCheckedAtMillis: r.now });
        continue;
      }
      if (r.budget <= 0) continue;
      await r.bucket.file(filePath(r, doc.id, true)).delete({ ignoreNotFound: true });
      await doc.ref.delete();
      known.delete(doc.id);
      r.budget--;
      r.result.orphans++;
    } catch (e) {
      r.result.errors++;
      logger8.warn("photobooth record not checked", { exception: errorName(e) });
    }
  }
  const prefix = `orgs/${r.orgId}/photoBooth/`;
  let query = { prefix, autoPaginate: false, maxResults: LISTING_PAGE };
  while (query !== null) {
    if (!canDelete(r)) return;
    const [files, next] = await r.bucket.getFiles(query);
    for (const file of files) {
      if (!canDelete(r)) return;
      const m = FILE_NAME.exec(file.name.slice(prefix.length));
      if (m === null || known.has(m[1])) continue;
      const born = Date.parse(String(file.metadata.timeCreated ?? ""));
      if (!Number.isFinite(born) || born >= recent) continue;
      try {
        await file.delete({ ignoreNotFound: true });
        r.budget--;
        r.result.orphans++;
      } catch (e) {
        r.result.errors++;
        logger8.warn("photobooth file not deleted", { exception: errorName(e) });
      }
    }
    query = next ?? null;
  }
}
async function oldOutbox(r) {
  const snap = await outbox(r).select().get();
  for (const doc of snap.docs) {
    if (!hasTime(r)) return;
    if (doc.createTime.toMillis() >= r.now - HOUR2) continue;
    try {
      await doc.ref.delete();
      r.result.outboxDeleted++;
    } catch (e) {
      r.result.errors++;
      logger8.warn("photobooth outbox mail not deleted", { exception: errorName(e) });
    }
  }
}
async function maintainPhotoBoothOrganisation(db, bucket, orgId, nowMillis, mailReady, deadline = Date.now() + RUN_BUDGET_MS, hooks = {}) {
  const result = { orgs: 1, photosDeleted: 0, linksDeleted: 0, sealed: 0, orphans: 0, outboxDeleted: 0, errors: 0 };
  const run = { db, bucket, orgId, now: nowMillis, deadline, budget: MAX_DELETIONS, result };
  const steps = [
    // First: a run cut short (time limit, memory) still tells the app that the server is there.
    [
      "status",
      async (r) => {
        await r.db.doc(`orgs/${r.orgId}/portalServer/status`).set({ photoBoothRunAt: r.now, mail: mailReady }, { merge: true });
      }
    ],
    ["deletion", autoDelete],
    ["links", cleanLinks],
    ["sealing", seal],
    ["orphans", orphans],
    ["outbox", oldOutbox]
  ];
  const failed2 = [];
  for (const [name, step] of steps) {
    try {
      hooks.beforeStep?.(orgId, name);
      await step(run);
    } catch (e) {
      result.errors++;
      failed2.push(`${name}:${errorName(e)}`);
    }
  }
  logger8.info("photobooth run", {
    photosDeleted: result.photosDeleted,
    linksDeleted: result.linksDeleted,
    sealed: result.sealed,
    orphans: result.orphans,
    outboxDeleted: result.outboxDeleted,
    errors: result.errors,
    failedSteps: failed2
  });
  return result;
}
async function runPhotoBoothMaintenance(db, bucket, nowMillis, mailReady, hooks = {}) {
  const deadline = Date.now() + RUN_BUDGET_MS;
  const total = { orgs: 0, photosDeleted: 0, linksDeleted: 0, sealed: 0, orphans: 0, outboxDeleted: 0, errors: 0 };
  const orgs = await db.collection("orgs").listDocuments();
  for (const org of orgs) {
    const one = await maintainPhotoBoothOrganisation(db, bucket, org.id, nowMillis, mailReady, deadline, hooks);
    for (const key of Object.keys(total)) total[key] += one[key];
  }
  return total;
}

// src/onboardingCheck.ts
import * as logger11 from "firebase-functions/logger";

// src/onboarding.ts
import * as logger9 from "firebase-functions/logger";

// src/zones.ts
var UTC = { offset: 0 };
var MAX_OFFSET_S = 18 * 3600;
var OFFSET = /^([+-])(?:(\d)|(\d{2})(?:(:?)(\d{2})(?:\4(\d{2}))?)?)$/;
var REGION = /^[A-Za-z][A-Za-z0-9~/._+-]+$/;
function fixedOffset(text) {
  const m = OFFSET.exec(text);
  if (m === null) return null;
  const hours = Number(m[2] ?? m[3]);
  const minutes = Number(m[5] ?? "0");
  const seconds = Number(m[6] ?? "0");
  if (hours > 18 || minutes > 59 || seconds > 59) return null;
  const total = hours * 3600 + minutes * 60 + seconds;
  if (total > MAX_OFFSET_S) return null;
  return { offset: (m[1] === "-" ? -total : total) * 1e3 };
}
var formatters = /* @__PURE__ */ new Map();
function formatter(region) {
  const hit = formatters.get(region);
  if (hit !== void 0) return hit;
  let f;
  try {
    f = new Intl.DateTimeFormat("en-US", {
      timeZone: region,
      hourCycle: "h23",
      era: "short",
      year: "numeric",
      month: "numeric",
      day: "numeric",
      hour: "numeric",
      minute: "numeric",
      second: "numeric"
    });
  } catch {
    return null;
  }
  const resolved = f.resolvedOptions().timeZone;
  if (resolved !== region && resolved.toLowerCase() === region.toLowerCase()) return null;
  formatters.set(region, f);
  return f;
}
function zoneOf(id) {
  if (id === "Z") return UTC;
  if (id.startsWith("+") || id.startsWith("-")) return fixedOffset(id);
  for (const prefix of ["UTC", "GMT", "UT"]) {
    if (id === prefix) return UTC;
    if (id.startsWith(prefix) && (id[prefix.length] === "+" || id[prefix.length] === "-")) return fixedOffset(id.slice(prefix.length));
  }
  if (!REGION.test(id)) return null;
  return formatter(id) === null ? null : { region: id };
}
function sheetZone(timeZone) {
  if (typeof timeZone !== "string" || timeZone === "") return "UTC";
  return zoneOf(timeZone) === null ? "UTC" : timeZone;
}
function offsetAt(f, ms) {
  const second = Math.floor(ms / 1e3) * 1e3;
  const parts = {};
  for (const p of f.formatToParts(new Date(second))) parts[p.type] = p.value;
  let year = Number(parts.year);
  if (parts.era === "BC" || parts.era === "B") year = 1 - year;
  const local = /* @__PURE__ */ new Date(0);
  local.setUTCFullYear(year, Number(parts.month) - 1, Number(parts.day));
  local.setUTCHours(Number(parts.hour) % 24, Number(parts.minute), Number(parts.second), 0);
  return local.getTime() - second;
}
var DAY3 = 864e5;
function localToEpoch(local, zone) {
  const z = zoneOf(zone) ?? UTC;
  if ("offset" in z) return local - z.offset;
  const f = formatter(z.region);
  const before = offsetAt(f, local - DAY3);
  const after = offsetAt(f, local + DAY3);
  const candidates = /* @__PURE__ */ new Set([before, after, offsetAt(f, local - before), offsetAt(f, local - after)]);
  const valid = [...candidates].filter((o) => offsetAt(f, local - o) === o);
  if (valid.length > 0) return local - Math.max(...valid);
  return local - before;
}

// src/onboarding.ts
var ONBOARDING_LIMITS = { FIELDS: 60, TEXT: 2e3, QUESTION_LABEL: 200 };
var ONBOARDING_NAME_MAX = 40;
var COLUMNS_MAX = 12;
var MAX_VALUES = 60;
var ERROR_CODE_MAX = 40;
var SCHEMA = 1;
var LINKABLE = /* @__PURE__ */ new Set(["GOOGLE_FORMS", "GOOGLE_SHEETS", "WEBHOOK"]);
var TARGETS = /* @__PURE__ */ new Set(["FIRST_NAME", "LAST_NAME", "FULL_NAME", "EMAIL", "PHONE", "BIRTH_DATE", "AGE", "GENDER", "CUSTOM"]);
var KINDS = /* @__PURE__ */ new Set(["GOOGLE_FORMS", "GOOGLE_SHEETS", "WEBHOOK", "CSV", "MANUAL"]);
var isIdSpace = (c) => c <= 32 || c === 160 || c === 65279;
var isAnswerSpace = (c) => c <= 32 || c === 160 || c === 5760 || c >= 8192 && c <= 8202 || c === 8232 || c === 8233 || c === 8239 || c === 8287 || c === 12288 || c === 65279;
function trimBy(text, space, start = true, end = true) {
  let a = 0;
  let b = text.length;
  if (start) while (a < b && space(text.charCodeAt(a))) a++;
  if (end) while (b > a && space(text.charCodeAt(b - 1))) b--;
  return text.slice(a, b);
}
var idTrim = (text) => trimBy(text, isIdSpace);
function idBlank(text) {
  for (let i = 0; i < text.length; i++) if (!isIdSpace(text.charCodeAt(i))) return false;
  return true;
}
var kotlinBlank = (text) => kotlinTrim(text) === "";
var take = (text, n) => text.length <= n ? text : text.slice(0, n);
var javaUtf8Safe = (text) => text.replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, "?");
var sha256Hex = (text) => sha256(javaUtf8Safe(text));
function toRecord(map) {
  const out = {};
  for (const [k, v] of map) Object.defineProperty(out, k, { value: v, enumerable: true, writable: true, configurable: true });
  return out;
}
var own = (record, key) => record !== void 0 && Object.prototype.hasOwnProperty.call(record, key) ? record[key] : void 0;
function fold(text) {
  const nfd = kotlinTrim(text).normalize("NFD");
  let out = "";
  for (let i = 0; i < nfd.length; i++) {
    const unit = nfd[i];
    if (!new RegExp("^\\p{Mn}$", "u").test(unit)) out += unit;
  }
  return out.toLowerCase();
}
var cleanValue = (text) => take(kotlinTrim(text), ONBOARDING_LIMITS.TEXT);
var cleanAnswer = (value) => trimBy(take(trimBy(value, isAnswerSpace), ONBOARDING_LIMITS.TEXT), isAnswerSpace, false, true);
var cleanName2 = (raw) => kotlinTrim(take(kotlinTrim(raw), ONBOARDING_NAME_MAX));
function cleanErrorCode(raw) {
  let out = "";
  for (const c of raw) if (c >= "A" && c <= "Z" || c >= "0" && c <= "9" || c === "_") out += c;
  return take(out, ERROR_CODE_MAX);
}
var responseDocId = (kind, sourceId, responseId) => "r_" + sha256Hex(`${kind}|${sourceId}|${responseId}`).slice(0, 24);
var questionFieldId = (key) => "q_" + sha256Hex(key).slice(0, 12);
var TIMESTAMP = /^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}[ T,]+\d{1,2}:\d{2}/;
var isTimestamp = (text) => TIMESTAMP.test(idTrim(text));
function rowHash(cells) {
  const trimmed = cells.map(idTrim);
  while (trimmed.length > 0 && trimmed[trimmed.length - 1] === "") trimmed.pop();
  return sha256Hex(trimmed.join(""));
}
var tableResponseIds = (rows) => issueIds(rows, () => null);
function sheetResponseIds(rows, serials) {
  return issueIds(rows, (row, r) => {
    const serial = r < serials.length ? serials[r] : null;
    const seconds = typeof serial === "string" ? serialSeconds(serial) : null;
    return seconds !== null && isTimestamp(row[0] ?? "") ? `t${seconds}` : null;
  });
}
var BIG_DECIMAL = /^([+-]?)(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d+))?$/;
var INT_MAX = 2147483647;
function serialSeconds(raw) {
  const m = BIG_DECIMAL.exec(kotlinTrim(raw));
  if (m === null) return null;
  const [, sign, int, frac = ""] = m;
  if (int === "" && frac === "") return null;
  const expText = m[4] ?? "0";
  if (expText.replace(/^[+-]?0*/, "").length > 10) return null;
  const scale = frac.length - Number(expText);
  if (scale > INT_MAX || scale < -INT_MAX - 1) return null;
  const unscaled = BigInt(int + frac || "0");
  if (unscaled === 0n) return "0";
  if (sign === "-") return null;
  const digits = unscaled.toString().length;
  if (digits - 1 - scale >= 7) return null;
  if (scale <= 0) {
    const value = unscaled * 10n ** BigInt(-scale);
    return value >= 10000000n ? null : (value * 86400n).toString();
  }
  if (scale > digits + 6) return "0";
  const pow = 10n ** BigInt(scale);
  if (unscaled >= 10000000n * pow) return null;
  return ((unscaled * 86400n * 2n + pow) / (2n * pow)).toString();
}
function issueIds(rows, base) {
  const issued = /* @__PURE__ */ new Set();
  return rows.map((row, r) => {
    if (row.every(idBlank)) return "";
    const first = idTrim(row[0] ?? "");
    const start = base(row, r) ?? (isTimestamp(first) ? first : null);
    let id;
    if (start !== null) {
      let candidate = start;
      let n = 2;
      while (issued.has(candidate)) candidate = `${start}#${n++}`;
      id = candidate;
    } else {
      id = rowHash(row);
    }
    issued.add(id);
    return id;
  });
}
var tableIsTimestamped = (rows) => rows.length === 0 || rows.some((row) => isTimestamp(row[0] ?? ""));
var ISO_TIME = /^(\d{4})-(\d{1,2})-(\d{1,2})[T ](\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?[ \t\n\x0B\f\r]*(Z|[+-]\d{2}(?::?\d{2})?)?$/;
var LOCAL_TIME = /^(\d{1,2})[./-](\d{1,2})[./-](\d{4})[ T,]+(\d{1,2}):(\d{2})(?::(\d{2}))?$/;
function utcMillis(y, mo, d, h, mi, s) {
  if (mo < 1 || mo > 12 || h > 23 || mi > 59 || s > 59) return null;
  const leap = y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0);
  const days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][mo - 1];
  if (d < 1 || d > days) return null;
  const date = /* @__PURE__ */ new Date(0);
  date.setUTCFullYear(y, mo - 1, d);
  date.setUTCHours(h, mi, s, 0);
  return date.getTime();
}
function parseTimestamp(text, zone = "UTC") {
  const t = idTrim(text);
  const iso = ISO_TIME.exec(t);
  if (iso !== null) {
    const local = utcMillis(+iso[1], +iso[2], +iso[3], +iso[4], +iso[5], +(iso[6] ?? "0"));
    if (local === null) return null;
    const offset = iso[7] ?? "";
    if (offset === "") return localToEpoch(local, zone);
    if (offset === "Z") return local;
    const digits = offset.slice(1).replace(":", "");
    const hours = +digits.slice(0, 2);
    const minutes = digits.length > 2 ? +digits.slice(2) : 0;
    const total = (hours * 3600 + minutes * 60) * (offset[0] === "-" ? -1 : 1);
    if (Math.abs(total) > 18 * 3600) return null;
    return local - total * 1e3;
  }
  const loc = LOCAL_TIME.exec(t);
  if (loc !== null) {
    const first = +loc[1];
    const second = +loc[2];
    const [day, month] = second > 12 ? [second, first] : [first, second];
    const local = utcMillis(+loc[3], month, day, +loc[4], +loc[5], +(loc[6] ?? "0"));
    return local === null ? null : localToEpoch(local, zone);
  }
  return null;
}
var TIMESTAMP_HEADERS = /* @__PURE__ */ new Set([
  "horodateur",
  "horodatage",
  "timestamp",
  "submitted at",
  "submission date",
  "marca temporal",
  "date de soumission"
]);
var WITH_SECONDS = /\d{1,2}:\d{2}:\d{2}/;
var trimmedRow = (row) => {
  const out = row.map(idTrim);
  while (out.length > 0 && out[out.length - 1] === "") out.pop();
  return out;
};
var sameList = (a, b) => a.length === b.length && a.every((v, i) => v === b[i]);
function tableBatch(kind, sourceId, title, rows, serials = null, zone = "UTC") {
  if (rows.length === 0) return null;
  const header = rows[0];
  const data = rows.slice(1);
  const timestamped = tableIsTimestamped(data);
  const firstIsTime = data.length > 0 && timestamped || header.length > 0 && TIMESTAMP_HEADERS.has(fold(idTrim(header[0])));
  const skip = firstIsTime ? 1 : 0;
  const header2 = trimmedRow(header);
  const usable = data.map((row) => header2.length > 0 && sameList(trimmedRow(row), header2) ? [] : row);
  const used = /* @__PURE__ */ new Set();
  const columns = [];
  for (let index = skip; index < header.length; index++) {
    if (columns.length >= ONBOARDING_LIMITS.FIELDS) break;
    const trimmed = idTrim(header[index]);
    if (trimmed === "" && usable.every((row) => idBlank(row[index] ?? ""))) continue;
    const base = trimmed === "" ? `col_${index + 1}` : trimmed;
    let key = base;
    let n = 2;
    while (used.has(key)) key = `${base} (${n++})`;
    used.add(key);
    columns.push([index, key]);
  }
  const ids = serials !== null ? sheetResponseIds(usable, serials) : responseIds(kind, usable);
  const responses = [];
  usable.forEach((row, r) => {
    const id = ids[r];
    if (id === "") return;
    const answers = [];
    for (const [index, key] of columns) {
      const cell = row[index];
      if (cell !== void 0 && !idBlank(cell)) answers.push([key, cell]);
    }
    responses.push({ responseId: id, receivedAt: (row.length > 0 ? parseTimestamp(row[0], zone) : null) ?? 0, answers });
  });
  return {
    kind,
    sourceId,
    title,
    questions: columns.map(([, key]) => ({ key, label: take(key, ONBOARDING_LIMITS.QUESTION_LABEL) })),
    responses,
    cursor: `${data.length}:${ids.length > 0 ? ids[ids.length - 1] : ""}`,
    timestamped,
    rows: ids
  };
}
function responseIds(kind, rows) {
  if (kind !== "CSV") return tableResponseIds(rows);
  const minute = rows.map((row) => {
    const first = idTrim(row[0] ?? "");
    return row.some((c) => !idBlank(c)) && isTimestamp(first) && !WITH_SECONDS.test(first);
  });
  const others = tableResponseIds(rows.filter((_, i) => !minute[i]));
  let next = 0;
  return rows.map((row, i) => minute[i] ? rowHash(row) : others[next++]);
}
function responseRows(batch) {
  const rows = batch.rows;
  if (rows === void 0) return null;
  const out = /* @__PURE__ */ new Map();
  let k = 0;
  rows.forEach((id, r) => {
    if (id !== "" && k < batch.responses.length) out.set(batch.responses[k++], r);
  });
  return k === batch.responses.length && rows.filter((id) => id !== "").length === k ? out : null;
}
var TABLE_CURSOR = /^(\d{1,9}):/;
function responsesAfterCursor(batch, cursor) {
  const all = [...batch.responses];
  if (batch.kind !== "GOOGLE_SHEETS") return all;
  const rows = responseRows(batch);
  const m = TABLE_CURSOR.exec(cursor);
  if (rows === null || m === null) return all;
  const count2 = Number(m[1]);
  const id = cursor.slice(m[0].length);
  if (count2 < 1 || count2 > batch.rows.length || batch.rows[count2 - 1] !== id) return all;
  return all.filter((r) => (rows.get(r) ?? -1) >= count2);
}
function cursorAfter(batch, processed, previous) {
  if (processed.length === 0) return previous;
  const done = new Set(processed);
  if (batch.kind === "GOOGLE_SHEETS") {
    const rows = responseRows(batch);
    if (rows === null) return previous;
    let last = -1;
    for (const r of processed) last = Math.max(last, rows.get(r) ?? -1);
    if (last < 0) return previous;
    if (batch.responses.every((r) => (rows.get(r) ?? -1) <= last)) return batch.cursor;
    return `${last + 1}:${batch.rows[last]}`;
  }
  if (batch.kind === "GOOGLE_FORMS") {
    if (batch.responses.every((r) => done.has(r))) return batch.cursor;
    let latest = /^\d+$/.test(previous) ? Number(previous) : 0;
    for (const r of processed) if (r.receivedAt > latest) latest = r.receivedAt;
    return latest > 0 ? String(latest) : previous;
  }
  return previous;
}
function foldLabel(label) {
  let out = "";
  for (const unit of fold(label).split("")) out += /^[\p{L}\p{Nd}\p{Mc}]$/u.test(unit) ? unit : " ";
  return out.split(" ").filter((w) => w !== "").join(" ");
}
var isLetter = (unit) => new RegExp("^\\p{L}$", "u").test(unit);
var K = {
  EMAIL: ["email", "e mail", "mail", "courriel", "adresse electronique", "correo", "\u90AE\u7BB1", "\u90F5\u7BB1", "\u7535\u5B50\u90AE\u4EF6", "\u96FB\u5B50\u90F5\u4EF6", "\u0908\u092E\u0947\u0932"],
  PHONE: [
    "telephone",
    "tel",
    "phone",
    "natel",
    "numero de portable",
    "numero de mobile",
    "telefono",
    "movil",
    "celular",
    "\u7535\u8BDD",
    "\u96FB\u8A71",
    "\u624B\u673A",
    "\u624B\u6A5F",
    "\u092B\u094B\u0928",
    "\u092B\u093C\u094B\u0928"
  ],
  PHONE_LOOSE: ["mobile", "portable"],
  BIRTH: [
    "date de naissance",
    "ne e le",
    "ne le",
    "nee le",
    "birthdate",
    "birthday",
    "dob",
    "date of birth",
    "anniversaire",
    "nacimiento",
    "\u751F\u65E5",
    "\u51FA\u751F",
    "\u091C\u0928\u094D\u092E"
  ],
  BIRTH_BARE: ["naissance", "birth"],
  AGE: ["age", "edad", "\u5E74\u9F84", "\u5E74\u9F61", "\u0909\u092E\u094D\u0930", "\u0906\u092F\u0941"],
  GENDER: ["sexe", "sex", "gender", "genero", "sexo", "\u6027\u522B", "\u6027\u5225", "\u0932\u093F\u0902\u0917"],
  FULL: ["nom complet", "full name", "your name", "nom et prenom", "prenom et nom", "nombre completo", "\u59D3\u540D", "\u0928\u093E\u092E"],
  FULL_EXACT: ["name"],
  FIRST: ["prenom", "first name", "firstname", "given name", "\u540D\u5B57"],
  FIRST_EXACT: ["nombre", "\u540D"],
  LAST: ["nom de famille", "nom d usage", "last name", "lastname", "surname", "family name", "apellido", "apellidos", "\u59D3\u6C0F"],
  LAST_EXACT: ["\u59D3"],
  BLOCK: [
    "contact d urgence",
    "urgence",
    "emergency",
    "parent",
    "parents",
    "tuteur",
    "tuteurs",
    "representant",
    "newsletter",
    "application",
    "parrain",
    "marraine",
    "referent",
    "referrer",
    "proche",
    "proches",
    "ami",
    "amie",
    "amis",
    "amies",
    "conjoint",
    "conjointe",
    "partenaire",
    "enfant",
    "enfants",
    "friend",
    "friends",
    "sponsor",
    "guardian"
  ],
  OPENERS: [
    "acceptes tu",
    "acceptez vous",
    "souhaites tu",
    "souhaitez vous",
    "veux tu",
    "voulez vous",
    "do you",
    "would you",
    "can we",
    "as tu",
    "avez vous",
    "peut on"
  ],
  BY: /* @__PURE__ */ new Set(["par", "by", "via"]),
  GENRE_PREFIX: /* @__PURE__ */ new Set(["ton", "votre", "quel", "est", "mon"]),
  NAME_PREFIX: /* @__PURE__ */ new Set(["ton", "votre", "mon"]),
  ARTICLES: /* @__PURE__ */ new Set(["le", "la", "l", "les", "un", "une", "ton", "ta", "tes", "votre", "vos", "mon", "ma", "mes", "your", "my", "the", "a"]),
  GUARD: /* @__PURE__ */ new Set(["de", "du", "d", "des", "of", "for"])
};
var PARENTHESES = /\([^)]*\)/g;
var isLatinKeyword = (folded) => /^[a-z0-9 ]*$/.test(folded);
var NO_END = [-1];
var Label = class {
  folded;
  words;
  tooLong;
  constructor(raw) {
    this.folded = foldLabel(raw);
    this.words = this.folded === "" ? [] : this.folded.split(" ");
    this.tooLong = this.folded.split("").every((c) => !isLetter(c) || c.charCodeAt(0) < 592) && foldLabel(raw.replace(PARENTHESES, " ")).split(" ").filter((w) => w.split("").filter(isLetter).length >= 2).length > 6;
  }
  has(keyword) {
    return this.ends([keyword]) !== null;
  }
  hasAny(keywords) {
    return this.ends(keywords) !== null;
  }
  isExactly(keywords) {
    return keywords.some((k) => this.folded === foldLabel(k));
  }
  ends(keywords, notAfter = /* @__PURE__ */ new Set()) {
    const out = [];
    for (const raw of keywords) {
      const k = foldLabel(raw);
      if (k === "") continue;
      if (isLatinKeyword(k)) {
        const kw = k.split(" ");
        for (let i = 0; i <= this.words.length - kw.length; i++) {
          if (!kw.every((w, j) => this.words[i + j] === w)) continue;
          let start = i;
          if (k === "mail" && start > 0 && this.words[start - 1] === "e") start--;
          if (start > 0 && notAfter.has(this.words[start - 1])) continue;
          out.push(i + kw.length);
        }
      } else if (this.folded.includes(k)) {
        out.push(-1);
      }
    }
    return out.length === 0 ? null : out;
  }
  stands(ends) {
    return ends.some((e) => e < 0 || !(e + 1 < this.words.length && K.GUARD.has(this.words[e])));
  }
};
function matchTarget(l) {
  const opener = K.OPENERS.some((o) => l.folded.startsWith(o));
  if (!opener) {
    const email = l.ends(K.EMAIL, K.BY);
    if (email !== null) return ["EMAIL", email];
    const phone = l.ends(K.PHONE, K.BY);
    if (phone !== null) return ["PHONE", phone];
    if (l.words.length <= 3 && !l.has("ordinateur") && !l.folded.startsWith("es tu") && !l.folded.startsWith("etes vous")) {
      const loose = l.ends(K.PHONE_LOOSE, K.BY);
      if (loose !== null) return ["PHONE", loose];
    }
  }
  const birth = l.ends(K.BIRTH);
  if (birth !== null) return ["BIRTH_DATE", birth];
  if (l.hasAny(K.BIRTH_BARE) && l.words.every((w) => K.BIRTH_BARE.includes(w) || K.ARTICLES.has(w))) return ["BIRTH_DATE", NO_END];
  const age = l.ends(K.AGE);
  if (age !== null) return ["AGE", age];
  const gender = l.ends(K.GENDER);
  if (gender !== null) return ["GENDER", gender];
  if (l.words[l.words.length - 1] === "genre" && l.words.slice(0, -1).every((w) => K.GENRE_PREFIX.has(w))) return ["GENDER", NO_END];
  const full = (l.has("prenom") ? l.ends(["nom"]) : null) ?? (l.has("nombre") ? l.ends(["apellido", "apellidos"]) : null) ?? l.ends(K.FULL) ?? (l.isExactly(K.FULL_EXACT) ? NO_END : null);
  if (full !== null) return ["FULL_NAME", full];
  const first = l.ends(K.FIRST) ?? (l.isExactly(K.FIRST_EXACT) ? NO_END : null);
  if (first !== null) return ["FIRST_NAME", first];
  if (l.words[l.words.length - 1] === "nom" && l.words.slice(0, -1).every((w) => K.NAME_PREFIX.has(w))) return ["LAST_NAME", NO_END];
  const last = l.ends(K.LAST) ?? (l.isExactly(K.LAST_EXACT) ? NO_END : null);
  if (last !== null) return ["LAST_NAME", last];
  return null;
}
function recogniseTarget(label) {
  const l = new Label(label);
  if (l.folded === "" || l.tooLong || l.hasAny(K.BLOCK)) return "CUSTOM";
  const match = matchTarget(l);
  if (match === null) return "CUSTOM";
  return l.stands(match[1]) ? match[0] : "CUSTOM";
}
function fieldsForSource(current, questions, detachMissing, adopt = true) {
  const keys = /* @__PURE__ */ new Set();
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key !== "") keys.add(key);
  }
  const fields = current.map((f) => ({ ...f }));
  if (detachMissing) {
    fields.forEach((f, i) => {
      if (!idBlank(f.sourceKey) && !keys.has(idTrim(f.sourceKey))) fields[i] = { ...f, sourceKey: "" };
    });
  }
  const handled = /* @__PURE__ */ new Set();
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key === "" || handled.has(key)) continue;
    handled.add(key);
    if (fields.some((f) => idTrim(f.sourceKey) === key)) continue;
    const id = questionFieldId(key);
    const back = fields.findIndex((f) => f.id === id);
    if (back >= 0) {
      fields[back] = { ...fields[back], sourceKey: key };
      continue;
    }
    const label = kotlinTrim(q.label);
    const target = recogniseTarget(label);
    const recognised = target !== "CUSTOM" && !fields.some((f) => f.target === target && (!adopt || !idBlank(f.sourceKey)));
    if (recognised && adopt) {
      const free = fields.findIndex((f) => f.target === target && idBlank(f.sourceKey));
      if (free >= 0) {
        fields[free] = { ...fields[free], sourceKey: key };
        continue;
      }
    }
    if (fields.length >= ONBOARDING_LIMITS.FIELDS) continue;
    const name = cleanName2(label);
    fields.push({
      id,
      label: name === "" ? cleanName2(key) : name,
      target: recognised ? target : "CUSTOM",
      primary: recognised,
      active: true,
      sourceKey: key
    });
  }
  return fields;
}
var visibleText = (text) => text.replace(/[\p{Cc}\u061C\u200B\u200E\u200F\u202A-\u202E\u2066-\u2069\uFEFF]/gu, "");
function questionsWithNew(current, incoming) {
  const known = new Set(current.map((q) => idTrim(q.key)));
  const added = [];
  for (const q of incoming) {
    if (current.length + added.length >= ONBOARDING_LIMITS.FIELDS) break;
    const key = idTrim(q.key);
    if (key === "" || known.has(key)) continue;
    known.add(key);
    added.push({ key, label: q.label });
  }
  return added.length === 0 ? null : [...current, ...added];
}
function answersToFields(answers, fields, keyToField = {}) {
  return toRecord(answerMap(answers, fields, keyToField));
}
function answerMap(answers, fields, keyToField) {
  const inactive = new Set(fields.filter((f) => !f.active).map((f) => f.id));
  const result = /* @__PURE__ */ new Map();
  for (const [rawKey, rawValue] of answers) {
    const key = idTrim(rawKey);
    if (key === "") continue;
    const value = cleanAnswer(rawValue);
    if (value === "") continue;
    const fieldId = own(keyToField, key) ?? fields.find((f) => idTrim(f.sourceKey) === key)?.id ?? questionFieldId(key);
    if (inactive.has(fieldId)) continue;
    const previous = result.get(fieldId);
    if (previous !== void 0) result.set(fieldId, cleanAnswer(`${previous}, ${value}`));
    else if (result.size < MAX_VALUES) result.set(fieldId, value);
  }
  return result;
}
var importOrder = (now, index, columnMin = null) => Math.min(-now / 1e3, (columnMin ?? Infinity) - 1) - index * 1e-3;
function personDoc(batch, response, fields, arrivalColumnId, index, now, columnMin = null) {
  const cleaned = /* @__PURE__ */ new Map();
  for (const [k, v] of answerMap(response.answers, fields, batch.keyToField ?? {})) cleaned.set(k, cleanValue(v));
  return {
    schema: SCHEMA,
    lastModified: now,
    status: "ACTIVE",
    columnId: arrivalColumnId,
    order: importOrder(now, index, columnMin),
    seen: false,
    createdAt: now,
    archivedAt: 0,
    source: { kind: batch.kind, responseId: response.responseId, receivedAt: response.receivedAt === 0 ? now : response.receivedAt },
    fields: toRecord(cleaned),
    edited: {},
    checks: {},
    note: ""
  };
}
var asString = (v) => typeof v === "string" ? v : "";
var asLong = (v) => millisOf(v) ?? 0;
var asRecord = (v) => v !== null && typeof v === "object" && !Array.isArray(v) ? v : null;
var asList = (v) => Array.isArray(v) ? v : [];
var schemaOk = (map) => map.schema !== null && map.schema !== void 0 && asLong(map.schema) === SCHEMA;
function cleanQuestionList(questions) {
  const seen = /* @__PURE__ */ new Set();
  const out = [];
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key === "" || seen.has(key)) continue;
    seen.add(key);
    out.push({ key, label: take(kotlinTrim(q.label), ONBOARDING_LIMITS.QUESTION_LABEL) });
  }
  return out.slice(0, ONBOARDING_LIMITS.FIELDS);
}
function formSourceFromMap(map) {
  if (!map || !schemaOk(map)) return null;
  const kind = typeof map.kind === "string" && KINDS.has(map.kind) ? map.kind : null;
  if (kind === null || kind === "MANUAL" || kind === "CSV") return null;
  const sourceId = asString(map.sourceId);
  if (kotlinBlank(sourceId)) return null;
  const questions = asList(map.questions).flatMap((item) => {
    const m = asRecord(item);
    return m === null ? [] : [{ key: asString(m.key), label: asString(m.label) }];
  });
  return {
    kind,
    sourceId,
    title: asString(map.title),
    questions: cleanQuestionList(questions),
    timestamped: typeof map.timestamped === "boolean" ? map.timestamped : true
  };
}
function intakeFromMap(map) {
  if (!map || !schemaOk(map)) return null;
  return {
    cursor: asString(map.cursor),
    lastCheckAt: asLong(map.lastCheckAt),
    lastCheckBy: map.lastCheckBy === "SERVER" ? "SERVER" : "DEVICE",
    lastCheckCount: Math.min(Math.max(asLong(map.lastCheckCount), 0), INT_MAX),
    lastErrorCode: cleanErrorCode(asString(map.lastErrorCode)),
    sourceKey: asString(map.sourceKey)
  };
}
var onboardingSourceKey = (kind, sourceId) => `${kind}|${sourceId}`;
var sourceKeyOf = (source) => source === null ? "" : onboardingSourceKey(source.kind, source.sourceId);
function usableCursor(intake, source) {
  if (intake === null || source === null) return "";
  return intake.sourceKey === sourceKeyOf(source) ? intake.cursor : "";
}
function fieldsFromMap(map) {
  if (!map || !schemaOk(map)) return null;
  const targets = /* @__PURE__ */ new Set();
  const ids = /* @__PURE__ */ new Set();
  const out = [];
  for (const item of asList(map.fields)) {
    const m = asRecord(item);
    if (m === null) continue;
    const id = asString(m.id);
    if (kotlinBlank(id) || ids.has(id)) continue;
    ids.add(id);
    let target = typeof m.target === "string" && TARGETS.has(m.target) ? m.target : "CUSTOM";
    if (target !== "CUSTOM") {
      if (targets.has(target)) target = "CUSTOM";
      else targets.add(target);
    }
    out.push({
      id,
      label: asString(m.label),
      target,
      primary: typeof m.primary === "boolean" ? m.primary : false,
      active: typeof m.active === "boolean" ? m.active : true,
      sourceKey: asString(m.sourceKey)
    });
  }
  return out.slice(0, ONBOARDING_LIMITS.FIELDS);
}
var fieldsToMap = (fields, now) => ({
  schema: SCHEMA,
  lastModified: now,
  fields: fields.slice(0, ONBOARDING_LIMITS.FIELDS).map((f) => ({
    id: f.id,
    label: f.label,
    target: f.target,
    primary: f.primary,
    active: f.active,
    sourceKey: f.sourceKey
  }))
});
function arrivalColumnOf(map) {
  if (!map || !schemaOk(map)) return null;
  const seen = /* @__PURE__ */ new Set();
  const columns = [];
  for (const item of asList(map.columns)) {
    const m = asRecord(item);
    if (m === null) continue;
    const id = asString(m.id);
    if (kotlinBlank(id) || seen.has(id)) continue;
    seen.add(id);
    columns.push(id);
  }
  const kept = columns.slice(0, COLUMNS_MAX);
  if (kept.length === 0) return null;
  const arrival = asString(map.arrivalColumnId);
  return kept.includes(arrival) ? arrival : kept[0];
}
var SERVER_SHARED_FAILURES = /* @__PURE__ */ new Set(["NO_TAB", "BAD_ADDRESS", "PUBLISHED_LINK", "BAD_SHAPE", "TOO_BIG"]);
var isDeviceSharedFailure = (code2) => SERVER_SHARED_FAILURES.has(code2) || code2 === "NOT_FOUND" || code2 === "API_DISABLED";
function intakeAfterFailure(code2, now) {
  if (!SERVER_SHARED_FAILURES.has(code2)) return null;
  return { schema: SCHEMA, lastModified: now, lastCheckAt: now, lastCheckBy: "SERVER", lastCheckCount: 0, lastErrorCode: cleanErrorCode(code2) };
}
function intakeAfterImport(batch, outcome, cursor, now) {
  if (outcome.failed > 0 || outcome.code !== "") return null;
  const data = { schema: SCHEMA, lastModified: now, lastCheckAt: now, lastCheckBy: "SERVER", lastCheckCount: outcome.created, lastErrorCode: "" };
  if (cursor !== null) {
    data.cursor = cursor;
    data.sourceKey = onboardingSourceKey(batch.kind, batch.sourceId);
  }
  return data;
}
var configPath = (orgId, doc) => `orgs/${orgId}/onboardingConfig/${doc}`;
async function recordIntake(db, orgId, sourceKey, data) {
  const sourceRef = db.doc(configPath(orgId, "source"));
  const intakeRef = db.doc(configPath(orgId, "intake"));
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(sourceRef);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKeyOf(source) !== sourceKey || sourceKey === "") return false;
    tx.set(intakeRef, data, { merge: true });
    return true;
  });
}
async function appendSourceQuestions(db, orgId, sourceKey, questions, now) {
  const ref = db.doc(configPath(orgId, "source"));
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKey === "" || source === null || sourceKeyOf(source) !== sourceKey) return 0;
    const merged = questionsWithNew(source.questions, questions);
    if (merged === null) return 0;
    const stored = cleanQuestionList(merged);
    tx.set(ref, { questions: stored.map((q) => ({ key: q.key, label: q.label })), lastModified: now }, { merge: true });
    return stored.length - source.questions.length;
  });
}
async function fieldsLackQuestions(db, orgId, questions) {
  const snap = await db.doc(configPath(orgId, "fields")).get();
  if (!snap.exists) return false;
  const current = fieldsFromMap(snap.data());
  if (current === null) return false;
  return JSON.stringify(fieldsForSource(current, questions, false, false)) !== JSON.stringify(current);
}
async function syncFields(db, orgId, questions, detachMissing, now, adopt = true, sourceKey = null) {
  const ref = db.doc(configPath(orgId, "fields"));
  const sourceRef = db.doc(configPath(orgId, "source"));
  return db.runTransaction(async (tx) => {
    if (sourceKey !== null) {
      const source = await tx.get(sourceRef);
      if (sourceKey === "" || sourceKeyOf(source.exists ? formSourceFromMap(source.data()) : null) !== sourceKey) return "NOT_LINKED";
    }
    const snap = await tx.get(ref);
    if (!snap.exists) return "NO_FIELDS";
    const current = fieldsFromMap(snap.data());
    if (current === null) return "LOCKED";
    const next = fieldsForSource(current, questions, detachMissing, adopt);
    if (JSON.stringify(next) === JSON.stringify(current)) return "UNCHANGED";
    tx.set(ref, fieldsToMap(next, now));
    return "SAVED";
  });
}
var SOURCE_RECHECK = 20;
function errorCode7(e) {
  const code2 = e?.code;
  if (typeof code2 === "number" || typeof code2 === "string") return String(code2);
  return e?.name === void 0 ? "unknown" : String(e.name);
}
var alreadyExists = (e) => {
  const code2 = e?.code;
  return code2 === 6 || code2 === "6" || code2 === "already-exists" || code2 === "ALREADY_EXISTS";
};
async function importResponses(db, orgId, batch, responses, now) {
  const outcome = { created: 0, existing: 0, failed: 0, code: "" };
  const key = onboardingSourceKey(batch.kind, batch.sourceId);
  const sourceRef = db.doc(configPath(orgId, "source"));
  const linked = async () => {
    const snap = await sourceRef.get();
    return sourceKeyOf(snap.exists ? formSourceFromMap(snap.data()) : null) === key;
  };
  if (!LINKABLE.has(batch.kind) || !await linked()) return { ...outcome, code: "NOT_LINKED" };
  const [boardSnap, fieldsSnap] = await Promise.all([db.doc(configPath(orgId, "board")).get(), db.doc(configPath(orgId, "fields")).get()]);
  const arrival = boardSnap.exists ? arrivalColumnOf(boardSnap.data()) : null;
  if (arrival === null) return { ...outcome, code: "NO_BOARD" };
  const fields = (fieldsSnap.exists ? fieldsFromMap(fieldsSnap.data()) : null) ?? [];
  const ordered = responses.map((r, i) => [r, i]).sort((a, b) => a[0].receivedAt - b[0].receivedAt || a[1] - b[1]).map(([r]) => r);
  const handled = /* @__PURE__ */ new Set();
  let tried = 0;
  for (const response of ordered) {
    const id = responseDocId(batch.kind, batch.sourceId, response.responseId);
    if (handled.has(id)) {
      outcome.existing++;
      continue;
    }
    handled.add(id);
    if (tried > 0 && tried % SOURCE_RECHECK === 0 && !await linked()) return { ...outcome, code: "NOT_LINKED" };
    tried++;
    try {
      await db.doc(`orgs/${orgId}/onboardingPeople/${id}`).create(personDoc(batch, response, fields, arrival, outcome.created, now));
      outcome.created++;
    } catch (e) {
      if (alreadyExists(e)) {
        outcome.existing++;
      } else {
        outcome.failed++;
        logger9.warn("onboarding card not created", { orgId, cardId: id, code: errorCode7(e) });
      }
    }
  }
  return outcome;
}

// src/onboardingHook.ts
import { createHash as createHash2, timingSafeEqual } from "node:crypto";
import * as logger10 from "firebase-functions/logger";
var HOOK_MAX_BYTES = 65536;
var HOOK_PROBE_PATH = "/h/probe/x";
var HOOK_PER_HOUR = 60;
var HOUR_MS = 36e5;
var HOOK_KEY = onboardingSourceKey("WEBHOOK", "hook");
var KEY_MAX = 200;
var ID_MAX = 200;
var VALUE_DEPTH = 6;
var MULTIPART_PARTS_MAX = 300;
var SCHEMA2 = 1;
var PATH = /^\/h\/([A-Za-z0-9_-]{1,64})\/([A-Za-z0-9]{32})$/;
var TOKEN = /^[A-Za-z0-9]{32}$/;
var RESERVED_ID = /^__.*__$/;
var isRecord = (v) => v !== null && typeof v === "object" && !Array.isArray(v);
var own2 = (o, key) => Object.prototype.hasOwnProperty.call(o, key);
var sha256Hex2 = (data) => createHash2("sha256").update(data).digest("hex");
var take2 = (text, n) => text.length <= n ? text : text.slice(0, n);
function parseHookPath(path) {
  const m = PATH.exec(path);
  if (m === null || RESERVED_ID.test(m[1])) return null;
  return { orgId: m[1], token: m[2] };
}
function tokenMatches(given, stored) {
  const usable = typeof stored === "string" && TOKEN.test(stored);
  const a = createHash2("sha256").update(String(given)).digest();
  const b = createHash2("sha256").update(usable ? stored : "\0no token").digest();
  return timingSafeEqual(a, b) && usable && TOKEN.test(given);
}
var mimeOf = (contentType) => (contentType.split(";")[0] ?? "").trim().toLowerCase();
function multipartPairs(raw, contentType) {
  const m = /;\s*boundary=(?:"([^"]{1,70})"|([^\s;"]{1,70}))/i.exec(contentType);
  if (m === null) return null;
  const delimiter = `--${m[1] ?? m[2]}`;
  const text = raw.toString("latin1");
  let pos = text.indexOf(delimiter);
  if (pos < 0) return null;
  const pairs = [];
  for (let count2 = 0; ; count2++) {
    pos += delimiter.length;
    if (text.startsWith("--", pos)) return pairs;
    if (count2 >= MULTIPART_PARTS_MAX || !text.startsWith("\r\n", pos)) return null;
    const start = pos + 2;
    const next = text.indexOf(`\r
${delimiter}`, start);
    if (next < 0) return null;
    const part = text.slice(start, next);
    pos = next + 2;
    const headEnd = part.indexOf("\r\n\r\n");
    if (headEnd < 0) return null;
    const disposition = part.slice(0, headEnd).split("\r\n").find((line) => /^content-disposition\s*:/i.test(line));
    if (disposition === void 0) continue;
    if (/;\s*filename\*?\s*=/i.test(disposition)) continue;
    const name = /;\s*name="([^"]*)"/i.exec(disposition) ?? /;\s*name=([^;\s]+)/i.exec(disposition);
    if (name === null) continue;
    const key = utf8Text(Buffer.from(name[1], "latin1"), false);
    const value = utf8Text(Buffer.from(part.slice(headEnd + 4), "latin1"), false);
    if (key === null || value === null) return null;
    pairs.push([key, value]);
  }
}
function pairsToRecord(pairs) {
  const out = {};
  for (const [k, v] of pairs) {
    const value = own2(out, k) ? `${out[k]}, ${v}` : v;
    Object.defineProperty(out, k, { value, enumerable: true, writable: true, configurable: true });
  }
  return out;
}
function parseMultipart(raw, contentType) {
  const pairs = multipartPairs(raw, contentType);
  return pairs === null ? null : pairsToRecord(pairs);
}
var visible = visibleText;
var Collector = class {
  questions = [];
  answers = [];
  keys = /* @__PURE__ */ new Set();
  add(rawKey, rawLabel, value) {
    const key = take2(idTrim(visible(rawKey)), KEY_MAX);
    if (key === "") return;
    if (!this.keys.has(key)) {
      if (this.questions.length >= ONBOARDING_LIMITS.FIELDS) return;
      this.keys.add(key);
      const label = take2(kotlinTrim(visible(rawLabel)), ONBOARDING_LIMITS.QUESTION_LABEL);
      this.questions.push({ key, label: label === "" ? take2(key, ONBOARDING_LIMITS.QUESTION_LABEL) : label });
    }
    const answer = cleanAnswer(value);
    if (answer !== "") this.answers.push([key, answer]);
  }
};
function textOf(value, option = () => null, depth = 0) {
  if (typeof value === "string") return value;
  if (typeof value === "number") return Number.isFinite(value) ? String(value) : "";
  if (typeof value === "boolean") return value ? "true" : "false";
  if (depth >= VALUE_DEPTH) return "";
  const limit = ONBOARDING_LIMITS.TEXT + 1;
  if (Array.isArray(value)) {
    let out = "";
    for (const item of value) {
      const text = option(item) ?? textOf(item, option, depth + 1);
      if (kotlinTrim(text) === "") continue;
      out = out === "" ? text : `${out}, ${text}`;
      if (out.length > limit) break;
    }
    return out;
  }
  if (isRecord(value)) {
    if (own2(value, "url") && typeof value.url === "string") return value.url;
    let out = "";
    for (const key of Object.keys(value)) {
      const text = textOf(value[key], () => null, depth + 1);
      if (kotlinTrim(text) === "") continue;
      out = out === "" ? text : `${out} ${text}`;
      if (out.length > limit) break;
    }
    return out;
  }
  return "";
}
function providerId(value) {
  const text = typeof value === "string" ? idTrim(value) : typeof value === "number" && Number.isSafeInteger(value) ? String(value) : "";
  return text === "" || text.length > ID_MAX ? null : text;
}
var timeOf = (value) => typeof value === "string" ? parseTimestamp(value) ?? 0 : 0;
function tally(data, c) {
  const fields = data.fields.filter(isRecord);
  const choiceKeys = fields.filter((f) => Array.isArray(f.options) && typeof f.key === "string").map((f) => `${f.key}_`);
  for (const f of fields) {
    const key = typeof f.key === "string" ? f.key : "";
    if (typeof f.value === "boolean" && choiceKeys.some((prefix) => key.startsWith(prefix))) continue;
    const options = /* @__PURE__ */ new Map();
    if (Array.isArray(f.options)) {
      for (const o of f.options) if (isRecord(o) && typeof o.id === "string" && typeof o.text === "string") options.set(o.id, o.text);
    }
    const option = (item) => typeof item === "string" ? options.get(item) ?? null : null;
    c.add(key, typeof f.label === "string" ? f.label : "", textOf(f.value, option));
  }
  return providerId(data.responseId) ?? providerId(data.submissionId);
}
var TYPEFORM_VALUES = ["text", "email", "phone_number", "number", "boolean", "date", "url", "file_url", "file_urls"];
function typeformValue(answer) {
  for (const name of TYPEFORM_VALUES) if (own2(answer, name)) return textOf(answer[name]);
  if (isRecord(answer.choice)) return textOf([answer.choice.label, answer.choice.other]);
  if (isRecord(answer.choices)) return textOf([answer.choices.labels, answer.choices.other]);
  if (isRecord(answer.multi_format)) return textOf(answer.multi_format.text);
  return "";
}
function typeform(response, c) {
  const labels = /* @__PURE__ */ new Map();
  const definition = isRecord(response.definition) && Array.isArray(response.definition.fields) ? response.definition.fields : [];
  const declared = [];
  for (const f of definition) {
    if (!isRecord(f) || typeof f.title !== "string") continue;
    const ref = typeof f.ref === "string" && f.ref !== "" ? f.ref : null;
    const id = typeof f.id === "string" && f.id !== "" ? f.id : null;
    if (id !== null) labels.set(`id:${id}`, f.title);
    if (ref !== null) labels.set(`ref:${ref}`, f.title);
    if (f.type !== "statement" && (ref ?? id) !== null) declared.push([ref ?? id, f.title]);
  }
  const answered = [];
  for (const a of Array.isArray(response.answers) ? response.answers : []) {
    if (!isRecord(a) || !isRecord(a.field)) continue;
    const ref = typeof a.field.ref === "string" && a.field.ref !== "" ? a.field.ref : null;
    const id = typeof a.field.id === "string" && a.field.id !== "" ? a.field.id : null;
    const key = ref ?? id;
    if (key === null) continue;
    const label = (ref !== null ? labels.get(`ref:${ref}`) : void 0) ?? (id !== null ? labels.get(`id:${id}`) : void 0) ?? key;
    answered.push([key, label, typeformValue(a)]);
  }
  if (isRecord(response.hidden)) {
    for (const name of Object.keys(response.hidden)) answered.push([`hidden.${name}`, name, textOf(response.hidden[name])]);
  }
  const withAnswer = new Set(answered.filter(([, , v]) => cleanAnswer(v) !== "").map(([k]) => k));
  const all = [...declared];
  const listed = new Set(declared.map(([k]) => k));
  for (const [key, label] of answered) if (!listed.has(key)) all.push([key, label]), listed.add(key);
  let room = ONBOARDING_LIMITS.FIELDS - [...listed].filter((k) => withAnswer.has(k)).length;
  for (const [key, label] of all) {
    if (withAnswer.has(key)) c.add(key, label, "");
    else if (room-- > 0) c.add(key, label, "");
  }
  for (const [key, label, value] of answered) c.add(key, label, value);
  return providerId(response.token);
}
var JOTFORM_SKIP = /* @__PURE__ */ new Set(["submissionID", "formID", "ip", "rawRequest", "pretty", "webhookURL", "username", "type"]);
var JOTFORM_QUESTION = /^q\d+_(.+)$/;
function jotform(entries, c) {
  const kept = entries.filter(([k]) => !JOTFORM_SKIP.has(k) && !k.startsWith("event") && !k.startsWith("slug"));
  const questions = kept.filter(([k]) => JOTFORM_QUESTION.test(k));
  for (const [key, value] of questions.length > 0 ? questions : kept) {
    c.add(key, JOTFORM_QUESTION.exec(key)?.[1] ?? key, textOf(value));
  }
}
var objectEntries = (o) => Object.keys(o).map((k) => [k, o[k]]);
function parseJsonObject(text) {
  try {
    const value = JSON.parse(text);
    return isRecord(value) ? value : null;
  } catch {
    return null;
  }
}
function utf8Text(raw, dropBom = true) {
  try {
    const text = new TextDecoder("utf-8", { fatal: true, ignoreBOM: !dropBom }).decode(raw);
    return dropBom && text.charCodeAt(0) === 65279 ? text.slice(1) : text;
  } catch {
    return null;
  }
}
function parseHookBody(raw, contentType) {
  if (!Buffer.isBuffer(raw) || raw.length === 0 || raw.length > HOOK_MAX_BYTES) return null;
  const mime = mimeOf(contentType);
  const c = new Collector();
  let format = "flat";
  let id = null;
  let hash;
  let receivedAt = 0;
  if (mime === "application/json") {
    const text = utf8Text(raw);
    const body = text === null ? null : parseJsonObject(text);
    if (body === null) return null;
    hash = sha256Hex2(raw);
    if (isRecord(body.data) && Array.isArray(body.data.fields)) {
      format = "tally";
      id = tally(body.data, c);
      receivedAt = timeOf(body.data.createdAt);
    } else if (isRecord(body.form_response)) {
      format = "typeform";
      id = typeform(body.form_response, c);
      receivedAt = timeOf(body.form_response.submitted_at);
    } else if (own2(body, "submissionID")) {
      format = "jotform";
      id = providerId(body.submissionID);
      const inner = typeof body.rawRequest === "string" ? parseJsonObject(body.rawRequest) : isRecord(body.rawRequest) ? body.rawRequest : null;
      jotform(objectEntries(inner ?? body), c);
    } else {
      for (const [key, value] of objectEntries(body)) c.add(key, key, textOf(value));
    }
  } else if (mime === "application/x-www-form-urlencoded" || mime === "multipart/form-data") {
    let pairs;
    if (mime === "multipart/form-data") {
      pairs = multipartPairs(raw, contentType);
      hash = sha256Hex2(JSON.stringify(pairs));
    } else {
      const text = utf8Text(raw);
      pairs = text === null ? null : [...new URLSearchParams(text)];
      hash = sha256Hex2(raw);
    }
    if (pairs === null) return null;
    const field2 = (name) => pairs.find(([k]) => k === name)?.[1];
    const rawRequest = field2("rawRequest");
    const inner = rawRequest === void 0 ? null : parseJsonObject(rawRequest);
    if (field2("submissionID") !== void 0 || inner !== null) {
      format = "jotform";
      id = providerId(field2("submissionID"));
      jotform(inner !== null ? objectEntries(inner) : pairs, c);
    } else {
      for (const [key, value] of pairs) c.add(key, key, value);
    }
  } else {
    return null;
  }
  if (c.answers.length === 0) return null;
  return { format, responseId: id ?? hash, receivedAt, questions: c.questions, answers: c.answers };
}
var counter = (v) => Number.isSafeInteger(v) && v >= 0;
var rateReadable = (d) => d.schema === SCHEMA2 && counter(d.hour) && counter(d.count) && (d.questions === void 0 || counter(d.questions));
async function takeHookSlot(db, orgId, now) {
  const ref = db.doc(`orgs/${orgId}/onboardingPrivate/hookRate`);
  const hour = Math.floor(now / HOUR_MS);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    let count2 = 0;
    let questions = 0;
    if (snap.exists) {
      const d = snap.data() ?? {};
      if (!rateReadable(d)) return false;
      if (d.hour === hour) {
        count2 = d.count;
        questions = d.questions ?? 0;
      }
    }
    if (count2 >= HOOK_PER_HOUR) return false;
    tx.set(ref, { schema: SCHEMA2, lastModified: now, hour, count: count2 + 1, questions });
    return true;
  });
}
var ANSWER = {
  ok: { status: 200, body: '{"ok":true}' },
  badBody: { status: 400, body: '{"error":"bad_request"}' },
  notFound: { status: 404, body: '{"error":"not_found"}' },
  method: { status: 405, body: '{"error":"method_not_allowed"}' },
  tooBig: { status: 413, body: '{"error":"too_large"}' },
  rate: { status: 429, body: '{"error":"too_many_requests"}' },
  retry: { status: 500, body: '{"error":"try_again"}' }
};
function errorCode8(e) {
  const code2 = e?.code;
  return typeof code2 === "number" || typeof code2 === "string" ? String(code2).slice(0, 40) : "unknown";
}
var HOOK_NEW_QUESTIONS_PER_HOUR = 10;
async function addQuestions(db, orgId, questions, answered, now) {
  const ref = db.doc(`orgs/${orgId}/onboardingConfig/source`);
  const rateRef = db.doc(`orgs/${orgId}/onboardingPrivate/hookRate`);
  const hour = Math.floor(now / HOUR_MS);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKeyOf(source) !== HOOK_KEY) return { linked: false, accepted: /* @__PURE__ */ new Set(), added: 0, capped: 0 };
    const current = source.questions;
    const known = new Set(current.map((q) => q.key));
    const fresh = questions.filter((q) => !known.has(q.key));
    const first = current.length === 0;
    let used = 0;
    let budget = first ? Infinity : 0;
    if (!first && fresh.length > 0) {
      const rateSnap = await tx.get(rateRef);
      const rate = rateSnap.exists ? rateSnap.data() ?? {} : null;
      const readable = rate !== null && rateReadable(rate);
      used = readable && rate.hour === hour ? rate.questions ?? 0 : 0;
      budget = readable ? Math.max(0, HOOK_NEW_QUESTIONS_PER_HOUR - used) : 0;
    }
    const room = Math.max(0, Math.min(budget, ONBOARDING_LIMITS.FIELDS - current.length));
    const byAnswer = [...fresh.filter((q) => answered.has(q.key)), ...fresh.filter((q) => !answered.has(q.key))];
    const chosen = new Set(byAnswer.slice(0, room).map((q) => q.key));
    const added = fresh.filter((q) => chosen.has(q.key));
    if (added.length > 0) {
      const merged = [...current, ...added];
      tx.set(ref, { questions: merged.map((q) => ({ key: q.key, label: q.label })), lastModified: now }, { merge: true });
      if (!first) tx.set(rateRef, { schema: SCHEMA2, lastModified: now, hour, questions: used + added.length }, { merge: true });
    }
    const accepted = /* @__PURE__ */ new Set([...known, ...added.map((q) => q.key)]);
    return { linked: true, accepted, added: added.length, capped: fresh.length - added.length };
  });
}
async function handleHook(db, req, now) {
  let orgId = "";
  let format = "";
  let code2 = "";
  let newQuestions = 0;
  let cappedQuestions = 0;
  const done = (answer, why) => {
    code2 = why;
    logger10.info("onboarding hook", { orgId, status: answer.status, format, code: code2, newQuestions, cappedQuestions });
    return { status: answer.status, body: answer.body };
  };
  if (req.method !== "POST") return done(ANSWER.method, req.path === HOOK_PROBE_PATH ? "PROBE" : "METHOD");
  const target = parseHookPath(req.path);
  if (target === null) return done(ANSWER.notFound, "NOT_FOUND");
  orgId = target.orgId;
  const raw = Buffer.isBuffer(req.rawBody) ? req.rawBody : Buffer.alloc(0);
  if (raw.length > HOOK_MAX_BYTES) return done(ANSWER.tooBig, "TOO_BIG");
  try {
    const hook = await db.doc(`orgs/${orgId}/onboardingPrivate/webhook`).get();
    if (!tokenMatches(target.token, hook.exists ? hook.get("token") : void 0)) return done(ANSWER.notFound, "NOT_FOUND");
    const [space, sourceSnap] = await Promise.all([
      db.doc(`orgs/${orgId}/institutionSettings/space_onboarding_enabled`).get(),
      db.doc(`orgs/${orgId}/onboardingConfig/source`).get()
    ]);
    const value = space.exists ? space.get("value") : void 0;
    const enabled = boolOf(typeof value === "string" ? value : value === true ? "true" : "");
    const linked = sourceKeyOf(sourceSnap.exists ? formSourceFromMap(sourceSnap.data()) : null) === HOOK_KEY;
    if (!(enabled && linked)) return done(ANSWER.notFound, "NOT_FOUND");
    if (!await takeHookSlot(db, orgId, now)) return done(ANSWER.rate, "RATE");
    const submission = parseHookBody(raw, req.contentType);
    if (submission === null) return done(ANSWER.badBody, "BAD_BODY");
    format = submission.format;
    const answered = new Set(submission.answers.filter(([, v]) => v.trim() !== "").map(([k]) => k));
    const q = await addQuestions(db, orgId, submission.questions, answered, now);
    if (!q.linked) return done(ANSWER.notFound, "NOT_LINKED");
    newQuestions = q.added;
    cappedQuestions = q.capped;
    if (q.capped > 0) code2 = "QUESTIONS_CAPPED";
    const questions = submission.questions.filter((x) => q.accepted.has(x.key));
    const answers = submission.answers.filter(([k]) => q.accepted.has(k));
    let fields;
    try {
      fields = await syncFields(db, orgId, questions, false, now, true, HOOK_KEY);
    } catch (e) {
      return done(ANSWER.retry, `FIELDS_${errorCode8(e)}`);
    }
    if (fields === "NOT_LINKED") return done(ANSWER.notFound, "NOT_LINKED");
    if (fields === "NO_FIELDS" || fields === "LOCKED") return done(ANSWER.retry, fields);
    const batch = {
      kind: "WEBHOOK",
      sourceId: "hook",
      title: "",
      questions,
      responses: [{ responseId: submission.responseId, receivedAt: submission.receivedAt, answers }],
      cursor: "",
      timestamped: false
    };
    const outcome = await importResponses(db, orgId, batch, batch.responses, now);
    if (outcome.code === "NOT_LINKED") return done(ANSWER.notFound, "NOT_LINKED");
    if (outcome.code !== "") return done(ANSWER.retry, outcome.code);
    if (outcome.failed > 0) return done(ANSWER.retry, "WRITE_FAILED");
    const intake = intakeAfterImport(batch, outcome, null, now);
    if (intake !== null) {
      try {
        await recordIntake(db, orgId, HOOK_KEY, intake);
      } catch (e) {
        code2 = `INTAKE_${errorCode8(e)}`;
      }
    }
    return done(ANSWER.ok, code2 !== "" ? code2 : outcome.created > 0 ? "" : "EXISTING");
  } catch (e) {
    return done(ANSWER.retry, `ERROR_${errorCode8(e)}`);
  }
}

// src/onboardingReaders.ts
var STATUS_TOO_BIG = -1;
var STATUS_DEADLINE = -3;
function googleErrorCode(status, body) {
  const text = typeof body === "string" ? body : body === null || body === void 0 ? "" : JSON.stringify(body) ?? "";
  if (status === 0) return "NETWORK";
  if (status === STATUS_TOO_BIG) return "TOO_BIG";
  if (status === STATUS_DEADLINE) return "DEADLINE";
  if (status < 0) return "NETWORK";
  if (status === 401) return "NO_CONSENT";
  if (status === 403 && (text.includes("SERVICE_DISABLED") || text.includes("accessNotConfigured"))) return "API_DISABLED";
  if (status === 403 && (text.includes("ACCESS_TOKEN_SCOPE_INSUFFICIENT") || text.includes("insufficientPermissions"))) return "NO_CONSENT";
  if (status === 403) return "NO_ACCESS";
  if (status === 404) return "NOT_FOUND";
  return `HTTP_${status}`;
}
var ok = (status) => status >= 200 && status <= 299;
var JsonNumber = class {
  constructor(text) {
    this.text = text;
  }
};
var NUMBER = /-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?/y;
function parseJsonKeepingNumbers(text) {
  let i = 0;
  const space = () => {
    while (i < text.length) {
      const c = text.charCodeAt(i);
      if (c === 32 || c === 9 || c === 10 || c === 13) i++;
      else break;
    }
  };
  const fail = () => {
    throw new SyntaxError("json");
  };
  const str3 = () => {
    let j = i + 1;
    let escaped = false;
    for (; ; ) {
      if (j >= text.length) fail();
      const c = text.charCodeAt(j);
      if (escaped) {
        escaped = false;
      } else if (c === 92) {
        escaped = true;
      } else if (c === 34) {
        break;
      }
      j++;
    }
    const value2 = JSON.parse(text.slice(i, j + 1));
    i = j + 1;
    return value2;
  };
  const value = (depth) => {
    if (depth > 512) fail();
    space();
    const c = text[i];
    if (c === "{") {
      i++;
      const out = {};
      space();
      if (text[i] === "}") {
        i++;
        return out;
      }
      for (; ; ) {
        space();
        if (text[i] !== '"') fail();
        const key = str3();
        space();
        if (text[i] !== ":") fail();
        i++;
        Object.defineProperty(out, key, { value: value(depth + 1), enumerable: true, writable: true, configurable: true });
        space();
        if (text[i] === ",") {
          i++;
          continue;
        }
        if (text[i] === "}") {
          i++;
          return out;
        }
        fail();
      }
    }
    if (c === "[") {
      i++;
      const out = [];
      space();
      if (text[i] === "]") {
        i++;
        return out;
      }
      for (; ; ) {
        out.push(value(depth + 1));
        space();
        if (text[i] === ",") {
          i++;
          continue;
        }
        if (text[i] === "]") {
          i++;
          return out;
        }
        fail();
      }
    }
    if (c === '"') return str3();
    for (const [word, v] of [["true", true], ["false", false], ["null", null]]) {
      if (text.startsWith(word, i)) {
        i += word.length;
        return v;
      }
    }
    NUMBER.lastIndex = i;
    const m = NUMBER.exec(text);
    if (m === null || m[0] === "") fail();
    i += m[0].length;
    return new JsonNumber(m[0]);
  };
  try {
    const out = value(0);
    space();
    return i === text.length ? out : void 0;
  } catch (e) {
    if (e instanceof SyntaxError || e instanceof RangeError) return void 0;
    throw e;
  }
}
var isObject = (v) => v !== null && typeof v === "object" && !Array.isArray(v) && !(v instanceof JsonNumber);
var get = (o, key) => Object.prototype.hasOwnProperty.call(o, key) ? o[key] : void 0;
var content = (v) => typeof v === "string" ? v : v instanceof JsonNumber ? v.text : v === true ? "true" : v === false ? "false" : v === null ? "null" : null;
var SHEET_ID = /^[A-Za-z0-9_-]{20,}$/;
var SOURCE_ID = /^([A-Za-z0-9_-]{20,}):(\d+)$/;
var LONG_MAX = 9223372036854775807n;
var LONG_MIN = -9223372036854775808n;
function longText(text) {
  if (!/^[+-]?\d+$/.test(text)) return null;
  const n = BigInt(text);
  return n > LONG_MAX || n < LONG_MIN ? null : n.toString();
}
function parseSheetMeta(text) {
  const meta = parseJsonKeepingNumbers(text);
  if (!isObject(meta)) return null;
  const properties = get(meta, "properties");
  const props = isObject(properties) ? properties : null;
  const title = props !== null && typeof get(props, "title") === "string" ? get(props, "title") : "";
  const zone = props !== null && typeof get(props, "timeZone") === "string" ? get(props, "timeZone") : null;
  const sheets = get(meta, "sheets");
  if (!Array.isArray(sheets)) return null;
  const tabs = [];
  for (const sheet of sheets) {
    const p = isObject(sheet) ? get(sheet, "properties") : void 0;
    if (!isObject(p)) return null;
    const raw = get(p, "sheetId");
    let sheetId;
    if (raw === void 0) sheetId = "0";
    else if (raw instanceof JsonNumber || raw === null || typeof raw === "boolean") sheetId = longText(content(raw));
    else sheetId = null;
    const tabTitle = get(p, "title");
    if (sheetId === null || typeof tabTitle !== "string") return null;
    tabs.push({ sheetId, title: tabTitle });
  }
  return { title, timeZone: zone, tabs };
}
function rowsOf(text, cell) {
  const body = parseJsonKeepingNumbers(text);
  if (!isObject(body)) return null;
  const values = get(body, "values");
  if (values === void 0 || values === null) return [];
  if (!Array.isArray(values)) return null;
  const out = [];
  for (const row of values) {
    if (!Array.isArray(row)) return null;
    const cells = [];
    for (const v of row) {
      const c = cell(v);
      if (c === void 0) return null;
      cells.push(c);
    }
    out.push(cells);
  }
  return out;
}
function parseSheetValues(text) {
  return rowsOf(text, (v) => v === null ? "" : Array.isArray(v) || isObject(v) ? void 0 : content(v));
}
function parseSheetSerials(text) {
  return rowsOf(text, (v) => typeof v === "string" ? null : content(v));
}
function javaUrlEncode(text) {
  const safe = text.replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, "?");
  return encodeURIComponent(safe).replace(/[!'()~]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}
var sheetsBase = (spreadsheetId) => `https://sheets.googleapis.com/v4/spreadsheets/${spreadsheetId}`;
var quotedTab = (title) => "'" + title.replace(/'/g, "''") + "'";
async function readSheet(sourceId, getText) {
  const m = SOURCE_ID.exec(sourceId);
  const gid = m === null ? null : longText(m[2]);
  if (m === null || gid === null || !SHEET_ID.test(m[1])) return { code: "BAD_ADDRESS" };
  const spreadsheetId = m[1];
  const base = sheetsBase(spreadsheetId);
  const metaReply = await getText(`${base}?fields=properties(title,timeZone),sheets.properties(sheetId,title)`);
  if (!ok(metaReply.status)) return { code: googleErrorCode(metaReply.status, metaReply.text) };
  const meta = parseSheetMeta(metaReply.text);
  if (meta === null) return { code: "BAD_SHAPE" };
  const tab = meta.tabs.find((t) => t.sheetId === gid);
  if (tab === void 0) return { code: "NO_TAB" };
  const valuesReply = await getText(`${base}/values/${javaUrlEncode(quotedTab(tab.title))}?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE`);
  if (!ok(valuesReply.status)) return { code: googleErrorCode(valuesReply.status, valuesReply.text) };
  const rows = parseSheetValues(valuesReply.text);
  if (rows === null || rows.length === 0 || rows[0].every((c) => kotlinTrim(c) === "")) return { code: "BAD_SHAPE" };
  const serialReply = await getText(
    `${base}/values/${javaUrlEncode(quotedTab(tab.title) + "!A:A")}?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER`
  );
  if (!ok(serialReply.status)) return { code: googleErrorCode(serialReply.status, serialReply.text) };
  const columnA = parseSheetSerials(serialReply.text);
  if (columnA === null) return { code: "BAD_SHAPE" };
  const serials = rows.slice(1).map((_, r) => columnA[r + 1]?.[0] ?? null);
  const batch = tableBatch("GOOGLE_SHEETS", `${spreadsheetId}:${gid}`, meta.title, rows, serials, sheetZone(meta.timeZone));
  return batch === null ? { code: "BAD_SHAPE" } : { batch };
}
var FORMS_CURSOR_MARGIN_MS = 6e5;
var FORMS_READ_MAX_PAGES = 40;
var FORMS_READ_MAX_CHARS = 80 * 1024 * 1024;
var PAGE_SIZE = 1e3;
var FUTURE_CURSOR_MS = 864e5;
var FORM_FIELDS = "formId,info(title,documentTitle),items(itemId,title,questionItem,questionGroupItem)";
var RESPONSE_FIELDS = "responses(responseId,createTime,lastSubmittedTime,answers),nextPageToken";
var FORM_ID = /^[A-Za-z0-9_-]{20,}$/;
var PUBLISHED_ID = /^1FAIpQL[A-Za-z0-9_-]{13,}$/;
var obj = (v) => v !== null && typeof v === "object" && !Array.isArray(v) ? v : null;
var own3 = (o, key) => o !== null && Object.prototype.hasOwnProperty.call(o, key) ? o[key] : void 0;
var str2 = (o, key) => {
  const v = own3(o, key);
  return typeof v === "string" ? v : null;
};
var take3 = (text, n) => text.length <= n ? text : text.slice(0, n);
function parseFormsForm(body) {
  const root = obj(body);
  if (root === null) return null;
  const info11 = obj(own3(root, "info"));
  const t = str2(info11, "title");
  const title = t !== null && !idBlank(t) ? t : str2(info11, "documentTitle") ?? "";
  const rawItems = own3(root, "items");
  let items;
  if (rawItems === void 0 || rawItems === null) items = [];
  else if (Array.isArray(rawItems)) {
    items = [];
    for (const it of rawItems) {
      const o = obj(it);
      if (o === null) return null;
      items.push(o);
    }
  } else return null;
  const questions = [];
  const seen = /* @__PURE__ */ new Set();
  const add = (key, label) => {
    if (key === null || idBlank(key) || questions.length >= ONBOARDING_LIMITS.FIELDS) return;
    if (seen.has(key)) return;
    seen.add(key);
    questions.push({ key, label: take3(label(`Question ${questions.length + 1}`), ONBOARDING_LIMITS.QUESTION_LABEL) });
  };
  for (const item of items) {
    const itemTitle = idTrim(str2(item, "title") ?? "");
    const single = obj(own3(obj(own3(item, "questionItem")), "question"));
    if (single !== null) {
      add(str2(single, "questionId"), (fallback) => itemTitle === "" ? fallback : itemTitle);
      continue;
    }
    const group = own3(obj(own3(item, "questionGroupItem")), "questions");
    if (!Array.isArray(group)) continue;
    for (const row of group) {
      const question = obj(row);
      if (question === null) continue;
      const rowTitle = idTrim(str2(obj(own3(question, "rowQuestion")), "title") ?? "");
      add(str2(question, "questionId"), (fallback) => {
        const r = rowTitle === "" ? fallback : rowTitle;
        return itemTitle === "" ? r : `${itemTitle} / ${r}`;
      });
    }
  }
  return { title, questions };
}
function answerValues(answer) {
  const list = (o) => {
    const a = own3(obj(o), "answers");
    return Array.isArray(a) ? a : [];
  };
  const texts = list(own3(answer, "textAnswers")).flatMap((v) => {
    const s = str2(obj(v), "value");
    return s === null ? [] : [s];
  });
  const files = list(own3(answer, "fileUploadAnswers")).flatMap((v) => {
    const o = obj(v);
    if (o === null) return [];
    const name = str2(o, "fileName");
    const s = name !== null && !idBlank(name) ? name : str2(o, "fileId");
    return s === null ? [] : [s];
  });
  return [...texts, ...files].filter((v) => !idBlank(v));
}
function parseFormsResponses(body) {
  const root = obj(body);
  if (root === null) return null;
  const raw = own3(root, "responses");
  let list;
  if (raw === void 0 || raw === null) list = [];
  else if (Array.isArray(raw)) {
    list = [];
    for (const r of raw) {
      const o = obj(r);
      if (o === null) return null;
      list.push(o);
    }
  } else return null;
  const responses = [];
  for (const response of list) {
    const rawAnswers = own3(response, "answers");
    let answersObject;
    if (rawAnswers === void 0 || rawAnswers === null) answersObject = {};
    else {
      const o = obj(rawAnswers);
      if (o === null) return null;
      answersObject = o;
    }
    const responseId = str2(response, "responseId");
    if (responseId === null || idBlank(responseId)) continue;
    const receivedAt = parseFormsTime(str2(response, "lastSubmittedTime")) ?? parseFormsTime(str2(response, "createTime")) ?? 0;
    const answers = [];
    for (const key of Object.keys(answersObject)) {
      const a = obj(answersObject[key]);
      if (a === null) continue;
      const values = answerValues(a);
      if (values.length > 0) answers.push([key, values.join(", ")]);
    }
    responses.push({ responseId, receivedAt, answers });
  }
  const token = str2(root, "nextPageToken");
  return { responses, nextPageToken: token !== null && !idBlank(token) ? token : "" };
}
var RFC3339 = /^(\d{4})-(\d{2})-(\d{2})[Tt](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?(?:([Zz])|([+-])(\d{2})(?::?(\d{2})(?::?(\d{2}))?)?)$/;
function parseFormsTime(text) {
  if (text === null || text === void 0 || kotlinTrim(text) === "") return null;
  const m = RFC3339.exec(kotlinTrim(text));
  if (m === null) return null;
  const [y, mo, d, h, mi, s] = [m[1], m[2], m[3], m[4], m[5], m[6] ?? "0"].map(Number);
  if (mo < 1 || mo > 12 || h > 23 || mi > 59 || s > 59) return null;
  const leap = y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0);
  if (d < 1 || d > [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][mo - 1]) return null;
  let offset = 0;
  if (m[8] === void 0) {
    const oh = Number(m[10]);
    const om = Number(m[11] ?? "0");
    const os = Number(m[12] ?? "0");
    if (om > 59 || os > 59) return null;
    offset = oh * 3600 + om * 60 + os;
    if (offset > 18 * 3600) return null;
    if (m[9] === "-") offset = -offset;
  }
  const date = /* @__PURE__ */ new Date(0);
  date.setUTCFullYear(y, mo - 1, d);
  date.setUTCHours(h, mi, s, 0);
  const millis = Number((m[7] ?? "").padEnd(3, "0").slice(0, 3));
  return date.getTime() - offset * 1e3 + millis;
}
function longOf(text) {
  const t = longText(text);
  return t === null ? null : Number(t);
}
function formsBatch(formId, form, responses, cursor) {
  const position = /* @__PURE__ */ new Map();
  form.questions.forEach((q, i) => {
    if (!position.has(q.key)) position.set(q.key, i);
  });
  const cmp = (a, b) => a < b ? -1 : a > b ? 1 : 0;
  const pos = (key) => position.get(key) ?? Number.MAX_SAFE_INTEGER;
  const ordered = [...responses].sort((a, b) => a.receivedAt - b.receivedAt || cmp(a.responseId, b.responseId)).map((r) => ({ ...r, answers: [...r.answers].sort((a, b) => pos(a[0]) - pos(b[0]) || cmp(a[0], b[0])) }));
  const from = longOf(cursor);
  let latest = from !== null && from > 0 ? from : 0;
  for (const r of ordered) if (r.receivedAt > latest) latest = r.receivedAt;
  return {
    kind: "GOOGLE_FORMS",
    sourceId: formId,
    title: form.title,
    questions: form.questions,
    responses: ordered,
    cursor: latest > 0 ? String(latest) : "",
    timestamped: true
  };
}
var tryParse = (text) => {
  try {
    return JSON.parse(text);
  } catch {
    return void 0;
  }
};
var filterTime = (ms) => new Date(ms).toISOString().slice(0, 19) + "Z";
async function readForm(formId, cursor, getText, now, maxChars = FORMS_READ_MAX_CHARS) {
  if (PUBLISHED_ID.test(formId)) return { code: "PUBLISHED_LINK" };
  if (!FORM_ID.test(formId)) return { code: "BAD_ADDRESS" };
  const base = `https://forms.googleapis.com/v1/forms/${formId}`;
  const formReply = await getText(`${base}?prettyPrint=false&fields=${javaUrlEncode(FORM_FIELDS)}`);
  if (!ok(formReply.status)) return { code: googleErrorCode(formReply.status, formReply.text) };
  const form = parseFormsForm(tryParse(formReply.text));
  if (form === null) return { code: "BAD_SHAPE" };
  const parsed = longOf(cursor);
  const from = parsed !== null && parsed > 0 && parsed <= now + FUTURE_CURSOR_MS ? parsed : null;
  let url = `${base}/responses?pageSize=${PAGE_SIZE}&prettyPrint=false&fields=${javaUrlEncode(RESPONSE_FIELDS)}`;
  if (from !== null) url += "&filter=" + javaUrlEncode("timestamp >= " + filterTime(from - FORMS_CURSOR_MARGIN_MS));
  const responses = [];
  let total = 0;
  let token = "";
  for (let page = 0; page < FORMS_READ_MAX_PAGES; page++) {
    const reply = await getText(token === "" ? url : `${url}&pageToken=${javaUrlEncode(token)}`);
    if (!ok(reply.status)) return { code: googleErrorCode(reply.status, reply.text) };
    total += reply.text.length;
    if (total > maxChars) return { code: "TOO_BIG" };
    const p = parseFormsResponses(tryParse(reply.text));
    if (p === null) return { code: "BAD_SHAPE" };
    for (const r of p.responses) responses.push(r);
    token = p.nextPageToken;
    if (token === "") return { batch: formsBatch(formId, form, responses, from === null ? "" : String(from)) };
  }
  return { code: "TOO_BIG" };
}

// src/onboardingCheck.ts
var ONBOARDING_SCOPES = {
  sheets: ["https://www.googleapis.com/auth/spreadsheets.readonly"],
  forms: ["https://www.googleapis.com/auth/forms.body.readonly", "https://www.googleapis.com/auth/forms.responses.readonly"]
};
var METADATA = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default";
var TOKEN_URL2 = "https://oauth2.googleapis.com/token";
var LIFETIME_SECONDS2 = 3600;
var REFRESH_MARGIN_MS2 = 6e4;
var GOOGLE_TIMEOUT_MS = 15e3;
var GOOGLE_MAX_BYTES = 20 * 1024 * 1024;
var GOOGLE_HOSTS = ["https://sheets.googleapis.com/", "https://forms.googleapis.com/"];
var OnboardingTokenError = class extends Error {
  code;
  constructor(code2) {
    super(code2);
    this.name = "OnboardingTokenError";
    this.code = code2;
  }
};
var tokens = /* @__PURE__ */ new Map();
var account = null;
var tokenMode = "metadata";
function resetOnboardingGoogle() {
  tokens.clear();
  account = null;
  tokenMode = "metadata";
}
var timeout = (deps) => AbortSignal.timeout(deps.timeoutMs ?? GOOGLE_TIMEOUT_MS);
async function call(deps, url, init) {
  try {
    const r = await deps.fetch(url, { ...init, signal: timeout(deps) });
    const text = await r.text();
    let body = {};
    try {
      const parsed = JSON.parse(text);
      if (parsed !== null && typeof parsed === "object") body = parsed;
    } catch {
    }
    return { status: r.status, body, text };
  } catch {
    return { status: 0, body: {}, text: "" };
  }
}
async function runtimeAccount(deps) {
  if (account !== null) return account;
  const r = await call(deps, `${METADATA}/email`, { headers: { "Metadata-Flavor": "Google" } });
  const email = kotlinTrim(r.text);
  if (r.status !== 200 || !/^[^@\s]+@[^@\s]+$/.test(email)) throw new OnboardingTokenError(`TOKEN_METADATA_${r.status}`);
  account = email;
  return email;
}
async function metadataToken(scopes, deps) {
  const url = scopes.length === 0 ? `${METADATA}/token` : `${METADATA}/token?scopes=${scopes.join(",")}`;
  const r = await call(deps, url, { headers: { "Metadata-Flavor": "Google" } });
  if (r.status !== 200 || typeof r.body.access_token !== "string") throw new OnboardingTokenError(`TOKEN_METADATA_${r.status}`);
  return { token: r.body.access_token, lifetime: typeof r.body.expires_in === "number" && r.body.expires_in > 0 ? r.body.expires_in : LIFETIME_SECONDS2 };
}
async function signedToken(scopes, deps) {
  const base = await scopedToken([], "metadata", deps);
  const sa = await runtimeAccount(deps);
  const iat = Math.floor(deps.now() / 1e3);
  const claims = { iss: sa, scope: scopes.join(" "), aud: TOKEN_URL2, iat, exp: iat + LIFETIME_SECONDS2 };
  const signed = await call(deps, `https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${encodeURIComponent(sa).replace(/%40/g, "@")}:signJwt`, {
    method: "POST",
    headers: { Authorization: `Bearer ${base}`, "Content-Type": "application/json" },
    body: JSON.stringify({ payload: JSON.stringify(claims) })
  });
  if (signed.status !== 200 || typeof signed.body.signedJwt !== "string") throw new OnboardingTokenError(`TOKEN_SIGN_${signed.status}`);
  const exchanged = await call(deps, TOKEN_URL2, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${encodeURIComponent(signed.body.signedJwt)}`
  });
  if (exchanged.status !== 200 || typeof exchanged.body.access_token !== "string") throw new OnboardingTokenError(`TOKEN_EXCHANGE_${exchanged.status}`);
  const lifetime = typeof exchanged.body.expires_in === "number" && exchanged.body.expires_in > 0 ? exchanged.body.expires_in : LIFETIME_SECONDS2;
  return { token: exchanged.body.access_token, lifetime };
}
async function scopedToken(scopes, mode, deps) {
  const key = `${mode}|${scopes.join(" ")}`;
  const hit = tokens.get(key);
  if (hit !== void 0 && deps.now() < hit.expiresAt - REFRESH_MARGIN_MS2) return hit.token;
  const fresh = mode === "metadata" ? await metadataToken(scopes, deps) : await signedToken(scopes, deps);
  tokens.set(key, { token: fresh.token, expiresAt: deps.now() + fresh.lifetime * 1e3 });
  return fresh.token;
}
async function readLimited(r, limit) {
  const length = Number(r.headers.get("content-length") ?? "NaN");
  if (Number.isFinite(length) && length > limit) return null;
  if (r.body === null) return "";
  const reader = r.body.getReader();
  const chunks = [];
  let total = 0;
  for (; ; ) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > limit) {
      await reader.cancel().catch(() => void 0);
      return null;
    }
    chunks.push(value);
  }
  return Buffer.concat(chunks).toString("utf8");
}
async function apiGet(url, token, deps) {
  try {
    const r = await deps.fetch(url, { headers: { Authorization: `Bearer ${token}` }, redirect: "manual", signal: timeout(deps) });
    const authenticate = r.headers.get("www-authenticate") ?? "";
    const text = await readLimited(r, GOOGLE_MAX_BYTES);
    if (text === null) return { status: STATUS_TOO_BIG, body: null, text: "", authenticate };
    let body = null;
    try {
      body = JSON.parse(text);
    } catch {
      body = text;
    }
    return { status: r.status, body, text, authenticate };
  } catch {
    return { status: 0, body: null, text: "", authenticate: "" };
  }
}
function scopeRefused(reply) {
  if (reply.status === 401) return true;
  return reply.status === 403 && (reply.text.includes("ACCESS_TOKEN_SCOPE_INSUFFICIENT") || reply.text.includes("insufficientPermissions") || reply.text.includes("insufficient authentication scopes") || reply.authenticate.includes("insufficient_scope"));
}
async function googleGet(url, scopes, deps) {
  if (!GOOGLE_HOSTS.some((h) => url.startsWith(h))) return { status: 0, body: null, text: "", authenticate: "" };
  if (deps.stopAt !== void 0 && deps.now() >= deps.stopAt) return { status: STATUS_DEADLINE, body: null, text: "", authenticate: "" };
  const mode = tokenMode;
  const reply = await apiGet(url, await scopedToken(scopes, mode, deps), deps);
  if (mode !== "metadata" || !scopeRefused(reply)) return reply;
  const retry = await apiGet(url, await scopedToken(scopes, "signed", deps), deps);
  if (!scopeRefused(retry)) tokenMode = "signed";
  return retry;
}
var SERVER_OWN_FAILURES = /* @__PURE__ */ new Set(["NO_ACCESS", "NOT_FOUND", "API_DISABLED", "NO_CONSENT"]);
function serverFailureRoute(code2) {
  if (SERVER_SHARED_FAILURES.has(code2)) return "intake";
  if (SERVER_OWN_FAILURES.has(code2) || code2.startsWith("TOKEN_")) return "server";
  return "none";
}
var HOOK_PROBE_TIMEOUT_MS = 5e3;
function hookProbeUrl(env) {
  let project = env.GCLOUD_PROJECT ?? "";
  if (project === "" && env.FIREBASE_CONFIG !== void 0) {
    try {
      const config = JSON.parse(env.FIREBASE_CONFIG);
      const id = config?.projectId;
      if (typeof id === "string") project = id;
    } catch {
    }
  }
  if (!/^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(project)) return null;
  return `https://${project}.web.app${HOOK_PROBE_PATH}`;
}
async function probeHook(url, deps) {
  try {
    const r = await deps.fetch(url, { method: "GET", redirect: "manual", signal: AbortSignal.timeout(HOOK_PROBE_TIMEOUT_MS) });
    try {
      await r.body?.cancel();
    } catch {
    }
    return { hook: r.status === 405 ? true : r.status >= 500 || r.status === 0 || r.status === 408 || r.status === 429 ? null : false, status: r.status };
  } catch {
    return { hook: null, status: 0 };
  }
}
function archiveCutoff(now, months) {
  return months <= 0 ? null : now - months * 30 * 864e5;
}
var SCHEMA3 = 1;
var DEFAULT_ARCHIVE_MONTHS = 12;
var PURGE_MAX = 200;
var IMPORT_MAX = 300;
var INT_MAX2 = 2147483647;
var configPath2 = (orgId, doc) => `orgs/${orgId}/onboardingConfig/${doc}`;
function errorCode9(e) {
  if (e instanceof OnboardingTokenError) return e.code;
  const code2 = e?.code;
  const text = typeof code2 === "number" || typeof code2 === "string" ? String(code2) : "";
  return text === "" ? "ERROR" : `ERROR_${text.replace(/[^A-Za-z0-9]/g, "_").toUpperCase().slice(0, 30)}`;
}
async function archiveMonths(db, orgId) {
  const snap = await db.doc(`orgs/${orgId}/institutionSettings/onboarding_archive_months`).get();
  if (!snap.exists) return DEFAULT_ARCHIVE_MONTHS;
  const value = snap.get("value");
  if (typeof value !== "string") return null;
  const text = kotlinTrim(value);
  if (!/^[+-]?\d+$/.test(text)) return null;
  const n = Number(text);
  return Math.abs(n) <= INT_MAX2 ? n : null;
}
async function purgeArchives(db, orgId, now) {
  const months = await archiveMonths(db, orgId);
  const cutoff = months === null ? null : archiveCutoff(now, months);
  if (cutoff === null) return 0;
  const found = await db.collection(`orgs/${orgId}/onboardingPeople`).where("archivedAt", ">=", 1).where("archivedAt", "<", cutoff).orderBy("archivedAt").limit(PURGE_MAX).get();
  let purged = 0;
  for (const candidate of found.docs) {
    const done = await db.runTransaction(async (tx) => {
      const snap = await tx.get(candidate.ref);
      if (!snap.exists) return false;
      const d = snap.data();
      const archivedAt = d.archivedAt;
      if (millisOf(d.schema) !== SCHEMA3 || d.status !== "ARCHIVED") return false;
      if (typeof archivedAt !== "number" || !Number.isFinite(archivedAt) || archivedAt < 1 || archivedAt >= cutoff) return false;
      const updated = snap.updateTime?.toMillis();
      if (typeof updated !== "number" || updated >= cutoff) return false;
      const source = d.source !== null && typeof d.source === "object" && !Array.isArray(d.source) ? d.source : {};
      const kind = typeof source.kind === "string" && kotlinTrim(source.kind) !== "" ? source.kind : "MANUAL";
      if (kind === "MANUAL") {
        tx.delete(candidate.ref);
      } else {
        tx.set(candidate.ref, {
          schema: SCHEMA3,
          status: "DELETED",
          source: { kind, responseId: typeof source.responseId === "string" ? source.responseId : "", receivedAt: millisOf(source.receivedAt) ?? 0 },
          lastModified: now
        });
      }
      return true;
    });
    if (done) purged++;
  }
  return purged;
}
function serverCheckCodeApplies(note, sourceKey) {
  if (note === null || note === void 0) return false;
  const code2 = note.checkCode;
  const key = note.checkKey;
  return typeof code2 === "string" && code2 !== "" && typeof key === "string" && key !== "" && key === sourceKey;
}
async function importLinkedSource(db, orgId, now, deps) {
  if (!boolOf(await institutionSetting(db, orgId, "onboarding_server_check"))) return null;
  const sourceSnap = await db.doc(configPath2(orgId, "source")).get();
  const source = sourceSnap.exists ? formSourceFromMap(sourceSnap.data()) : null;
  if (source === null || source.kind !== "GOOGLE_SHEETS" && source.kind !== "GOOGLE_FORMS") return null;
  const intakeSnap = await db.doc(configPath2(orgId, "intake")).get();
  const cursor = usableCursor(intakeSnap.exists ? intakeFromMap(intakeSnap.data()) : null, source);
  const scopes = source.kind === "GOOGLE_SHEETS" ? ONBOARDING_SCOPES.sheets : ONBOARDING_SCOPES.forms;
  const getText = async (url) => {
    const r = await googleGet(url, scopes, deps);
    return { status: r.status, text: r.text };
  };
  let read;
  try {
    read = source.kind === "GOOGLE_SHEETS" ? await readSheet(source.sourceId, getText) : await readForm(source.sourceId, cursor, getText, now);
  } catch (e) {
    if (!(e instanceof OnboardingTokenError)) throw e;
    read = { code: e.code };
  }
  if ("code" in read) {
    const route = serverFailureRoute(read.code);
    if (route === "intake") {
      const data2 = intakeAfterFailure(read.code, now);
      if (data2 !== null) await recordIntake(db, orgId, sourceKeyOf(source), data2);
    }
    const key = sourceKeyOf(source);
    const note = route === "server" ? { checkCode: read.code, checkKey: key, checkAt: now } : route === "intake" ? { checkCode: "", checkKey: key, checkAt: now } : null;
    return { code: read.code, created: 0, wrote: false, failedWrites: false, note };
  }
  const batch = read.batch;
  try {
    const key = sourceKeyOf(source);
    const questions = batch.questions.map((q) => ({ key: q.key, label: visibleText(q.label) }));
    if (questionsWithNew(source.questions, batch.questions) !== null) await appendSourceQuestions(db, orgId, key, batch.questions, now);
    if (await fieldsLackQuestions(db, orgId, questions)) await syncFields(db, orgId, questions, false, now, false, key);
  } catch (e) {
    logger11.warn("onboarding questions not added", { orgId, code: errorCode9(e) });
  }
  const todo = responsesAfterCursor(batch, cursor).slice(0, IMPORT_MAX);
  const outcome = await importResponses(db, orgId, batch, todo, now);
  const data = intakeAfterImport(batch, outcome, cursorAfter(batch, todo, cursor), now);
  let failedWrites = outcome.failed > 0;
  if (data !== null) {
    try {
      await recordIntake(db, orgId, onboardingSourceKey(batch.kind, batch.sourceId), data);
    } catch (e) {
      failedWrites = true;
      logger11.warn("onboarding intake not written", { orgId, code: errorCode9(e) });
    }
  }
  const code2 = outcome.code !== "" ? outcome.code : outcome.failed > 0 ? "WRITE_FAILED" : "";
  return {
    code: code2,
    created: outcome.created,
    wrote: true,
    failedWrites,
    note: { checkCode: "", checkKey: sourceKeyOf(source), checkAt: now }
  };
}
async function checkOrganisation(db, orgId, now, deps, hook = null) {
  const outcome = { orgId, checked: false, created: 0, purged: 0, code: "" };
  const problem = (code2) => {
    if (outcome.code === "") outcome.code = code2;
  };
  try {
    if (!boolOf(await institutionSetting(db, orgId, "space_onboarding_enabled"))) return outcome;
  } catch (e) {
    problem(errorCode9(e));
    return outcome;
  }
  const serverRef = db.doc(configPath2(orgId, "server"));
  let failedRuns = 0;
  let staleCode = false;
  try {
    const previous = await serverRef.get();
    const held = previous.exists ? previous.get("checkCode") : void 0;
    staleCode = typeof held === "string" && held !== "";
    const runs = previous.exists ? previous.get("failedWriteRuns") : 0;
    failedRuns = typeof runs === "number" && Number.isFinite(runs) && runs > 0 ? Math.floor(runs) : 0;
    const note = { schema: SCHEMA3, lastModified: now, runAt: now };
    if (hook !== null) note.hook = hook;
    try {
      note.account = await runtimeAccount(deps);
    } catch (e) {
      problem(errorCode9(e));
    }
    await serverRef.set(note, { merge: true });
  } catch (e) {
    problem(errorCode9(e));
  }
  try {
    outcome.purged = await purgeArchives(db, orgId, now);
  } catch (e) {
    problem(errorCode9(e));
  }
  try {
    const imported = await importLinkedSource(db, orgId, now, deps);
    if (imported === null) {
      if (staleCode) await serverRef.set({ checkCode: "", checkKey: "", checkAt: now }, { merge: true });
    } else {
      outcome.checked = true;
      outcome.created = imported.created;
      if (imported.code !== "") {
        outcome.code = "";
        problem(imported.code);
      }
      const next = !imported.wrote ? failedRuns : imported.failedWrites ? failedRuns + 1 : 0;
      const change = { ...imported.note ?? {} };
      if (next !== failedRuns) change.failedWriteRuns = next;
      if (Object.keys(change).length > 0) await serverRef.set(change, { merge: true });
    }
  } catch (e) {
    outcome.checked = true;
    problem(errorCode9(e));
  }
  return outcome;
}
var CHECK_CONCURRENCY = 4;
var CHECK_BUDGET_MS = 24e4;
var CHECK_HARD_STOP_MS = 27e4;
async function runOnboardingCheck(db, now, deps) {
  const started = deps.now();
  const runDeps = { ...deps, stopAt: deps.stopAt ?? started + CHECK_HARD_STOP_MS };
  let hook = null;
  if (typeof deps.hookUrl === "string" && deps.hookUrl !== "") {
    const probe = await probeHook(deps.hookUrl, deps);
    hook = probe.hook;
    logger11.info("onboarding hook probe", { status: probe.status });
  }
  const refs = await db.collection("orgs").listDocuments();
  const order = await Promise.all(
    refs.map(async (ref) => {
      try {
        const snap = await db.doc(configPath2(ref.id, "server")).get();
        return { id: ref.id, runAt: (snap.exists ? millisOf(snap.get("runAt")) : null) ?? 0 };
      } catch {
        return { id: ref.id, runAt: 0 };
      }
    })
  );
  order.sort((a, b) => a.runAt - b.runAt || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
  const total = { orgs: 0, created: 0, purged: 0, errors: 0 };
  let next = 0;
  const worker = async () => {
    while (next < order.length && deps.now() - started < CHECK_BUDGET_MS) {
      const { id } = order[next++];
      total.orgs++;
      let outcome;
      try {
        outcome = await checkOrganisation(db, id, now, runDeps, hook);
      } catch (e) {
        outcome = { orgId: id, checked: false, created: 0, purged: 0, code: errorCode9(e) };
      }
      total.created += outcome.created;
      total.purged += outcome.purged;
      if (outcome.code !== "") total.errors++;
      if (outcome.checked || outcome.purged > 0 || outcome.code !== "") logger11.info("onboarding check", { ...outcome });
    }
  };
  await Promise.all(Array.from({ length: CHECK_CONCURRENCY }, worker));
  if (next < order.length) logger11.warn("onboarding check stopped at its deadline", { started: total.orgs, left: order.length - next });
  return total;
}

// src/index.ts
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onRequest } from "firebase-functions/v2/https";
var REGION2 = defineString("REGION", { default: "europe-west1" });
var GMAIL_USER = defineString("GMAIL_USER");
var MAIL_MODE = defineString("MAIL_MODE", { default: "app_password" });
var MAIL_FROM = defineString("MAIL_FROM", { default: "" });
var MAIL_SA = defineString("MAIL_SA", { default: "" });
var MAIL_PER_HOUR = defineInt("MAIL_PER_HOUR", { default: DEFAULT_MAIL_LIMITS.perHour });
var MAIL_PER_DAY = defineInt("MAIL_PER_DAY", { default: DEFAULT_MAIL_LIMITS.perDay });
var GMAIL_APP_PASSWORD = defineSecret("GMAIL_APP_PASSWORD");
function transport(db) {
  return {
    db,
    mode: () => {
      const mode = MAIL_MODE.value().trim().toLowerCase();
      if (mode === "workspace" || mode === "app_password") return mode;
      logger12.warn("unknown MAIL_MODE, using app_password", { length: mode.length });
      return "app_password";
    },
    user: () => GMAIL_USER.value(),
    from: () => MAIL_FROM.value(),
    sa: () => MAIL_SA.value(),
    // Not read in workspace mode, where the app writes "unused".
    password: () => GMAIL_APP_PASSWORD.value(),
    limits: () => mailLimitsOf(MAIL_PER_HOUR.value(), MAIL_PER_DAY.value())
  };
}
function admin() {
  if (!getApps().some((app) => app.name === "[DEFAULT]")) initializeApp();
  return { db: getFirestore(), bucket: getStorage().bucket() };
}
async function findEmailAccount(email) {
  try {
    const user = await getAuth2().getUserByEmail(email);
    return { uid: user.uid, password: user.providerData.some((p) => p.providerId === "password") };
  } catch (e) {
    const code2 = String(e?.code ?? "");
    if (code2 !== "auth/user-not-found") logger12.error("account lookup failed", { code: code2 });
    return null;
  }
}
var onSignupWritten = onDocumentWritten(
  { document: "orgs/{orgId}/volunteerSignupForms/{formId}", region: REGION2, retry: false },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db, bucket } = admin();
    await onSignupDocument(db, bucket, event.params.orgId, event.params.formId, after.data(), adminAccounts());
  }
);
var onPortalRequestWritten = onDocumentWritten(
  {
    document: "orgs/{orgId}/portalRequests/{requestId}",
    region: REGION2,
    retry: false,
    // Room for the SMTP timeouts (mail.ts) and the Firestore work around them.
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD]
  },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db, bucket } = admin();
    const mail = transport(db);
    await onRequestDocument(db, bucket, mail, event.params.orgId, event.params.requestId, after.data());
  }
);
var onCertificateApprovalCreated = onDocumentCreated(
  {
    document: "orgs/{orgId}/certificateApprovals/{approvalId}",
    region: REGION2,
    retry: false,
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD]
  },
  async (event) => {
    const snap = event.data;
    if (!snap?.exists) return;
    const { db } = admin();
    await onApprovalCreated(db, transport(db), event.params.orgId, event.params.approvalId, snap.data());
  }
);
var onMailOutboxWritten = onDocumentWritten(
  {
    document: "orgs/{orgId}/mailOutbox/{mailId}",
    region: REGION2,
    retry: false,
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD]
  },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db } = admin();
    const mail = transport(db);
    await onOutboxDocument(db, mail, event.params.orgId, event.params.mailId, after.data());
  }
);
var onPortalGoogleClaimWritten = onDocumentWritten(
  { document: "orgs/{orgId}/portalGoogleClaims/{googleUid}", region: REGION2, retry: false },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db } = admin();
    await onGoogleClaimDocument(db, event.params.orgId, event.params.googleUid, after.data(), findEmailAccount);
  }
);
var photoBoothHourly = onSchedule(
  {
    schedule: "every 60 minutes",
    region: REGION2,
    timeoutSeconds: 300,
    retryCount: 0,
    // Read only to tell the app whether e-mail is set up (mailIsConfigured).
    secrets: [GMAIL_APP_PASSWORD]
  },
  async () => {
    const { db, bucket } = admin();
    const result = await runPhotoBoothMaintenance(db, bucket, Date.now(), mailIsConfigured(transport(db)));
    logger12.info("photobooth hourly done", result);
  }
);
var onboardingCheck = onSchedule(
  // 512 MiB: a first read of a large form can hold tens of MB of text.
  { schedule: "every 15 minutes", region: REGION2, timeoutSeconds: 300, retryCount: 0, memory: "512MiB" },
  async () => {
    const { db } = admin();
    const hookUrl = hookProbeUrl(process.env);
    const result = await runOnboardingCheck(db, Date.now(), { fetch, now: Date.now, hookUrl });
    logger12.info("onboarding check done", result);
  }
);
function firestore() {
  if (!getApps().some((app) => app.name === "[DEFAULT]")) initializeApp();
  return getFirestore();
}
var onboardingHook = onRequest(
  // concurrency 20: the framework reads and inflates a body before this code runs; fewer requests per instance bound
  // that memory.
  { region: REGION2, invoker: "public", cors: false, maxInstances: 3, concurrency: 20, timeoutSeconds: 30 },
  async (req, res) => {
    const result = await handleHook(
      firestore(),
      { method: req.method, path: req.path, contentType: String(req.get("content-type") ?? ""), rawBody: req.rawBody },
      Date.now()
    );
    res.set("Cache-Control", "no-store");
    res.set("Content-Type", "application/json; charset=utf-8");
    res.set("X-Content-Type-Options", "nosniff");
    if (result.status === 405) res.set("Allow", "POST");
    res.status(result.status).send(result.body);
  }
);
export {
  CHECK_BUDGET_MS,
  CHECK_CONCURRENCY,
  CHECK_HARD_STOP_MS,
  DEFAULT_MAIL_LIMITS,
  FORMS_CURSOR_MARGIN_MS,
  FORMS_READ_MAX_CHARS,
  FORMS_READ_MAX_PAGES,
  GOOGLE_MAX_BYTES,
  GOOGLE_TIMEOUT_MS,
  HOOK_MAX_BYTES,
  HOOK_NEW_QUESTIONS_PER_HOUR,
  HOOK_PER_HOUR,
  HOOK_PROBE_PATH,
  HOOK_PROBE_TIMEOUT_MS,
  JsonNumber,
  MAIL_QUOTA_PATH,
  MAX_RAW_LENGTH,
  MAX_SIGNER_IMAGE,
  MAX_TEXT_JSON,
  MailSendError,
  ONBOARDING_LIMITS,
  ONBOARDING_NAME_MAX,
  ONBOARDING_SCOPES,
  OnboardingTokenError,
  SERVER_OWN_FAILURES,
  SERVER_SHARED_FAILURES,
  STATUS_DEADLINE,
  STATUS_TOO_BIG,
  activePatch,
  adminAccounts,
  answersToFields,
  appendSourceQuestions,
  archiveCutoff,
  autoDeleteCutoff,
  buildCertificateMail,
  buildQrMail,
  certificateFileName,
  checkOrganisation,
  cleanAnswer,
  cleanEmail,
  cleanErrorCode,
  cleanName,
  cleanPhone,
  cleanValue,
  cursorAfter,
  delegatedToken,
  domainAllowed,
  fieldsForSource,
  fieldsFromMap,
  fieldsToMap,
  fold,
  formSourceFromMap,
  formsBatch,
  gmailSendRaw,
  googleErrorCode,
  googleGet,
  handleHook,
  hookProbeUrl,
  idBlank,
  idTrim,
  importOrder,
  importResponses,
  intakeAfterFailure,
  intakeAfterImport,
  intakeFromMap,
  isDeviceSharedFailure,
  isTimestamp,
  javaUrlEncode,
  layoutParagraphs,
  localToEpoch,
  mailIsConfigured,
  mailLimitsOf,
  maintainPhotoBoothOrganisation,
  noteCard,
  onApprovalCreated,
  onCertificateApprovalCreated,
  onMailOutboxWritten,
  onOutboxDocument,
  onPortalGoogleClaimWritten,
  onPortalRequestWritten,
  onRefusedForm,
  onSignupWritten,
  onboardingCheck,
  onboardingHook,
  onboardingSourceKey,
  parseApproval,
  parseAutoDelete,
  parseDomains,
  parseFormsForm,
  parseFormsResponses,
  parseFormsTime,
  parseGoogleClaim,
  parseHookBody,
  parseHookPath,
  parseJsonKeepingNumbers,
  parseMailTemplate,
  parseMultipart,
  parseOutbox,
  parseRequest,
  parseSheetMeta,
  parseSheetSerials,
  parseSheetValues,
  parseSignup,
  parseTemplate,
  parseTimestamp,
  personDoc,
  photoBoothHourly,
  probeHook,
  questionFieldId,
  questionsWithNew,
  readForm,
  readSheet,
  recogniseTarget,
  recordIntake,
  refusedAccountVerdict,
  refusedFacts,
  refusedPatch,
  removeDownloadTokens,
  renderCertificatePdf,
  resetOnboardingGoogle,
  responseDocId,
  responsesAfterCursor,
  rewriteHeaders,
  rowHash,
  runOnboardingCheck,
  runPhotoBoothMaintenance,
  runtimeAccount,
  safeRecipient,
  scopedToken,
  sendMail,
  sendRawMail,
  serverCheckCodeApplies,
  serverFailureRoute,
  sheetResponseIds,
  sheetZone,
  smtpOptions,
  sourceKeyOf,
  syncFields,
  tableBatch,
  tableIsTimestamped,
  tableResponseIds,
  takeHookSlot,
  takeMailSlot,
  tokenMatches,
  touchStatus,
  usableCursor,
  visibleText,
  zoneOf
};
