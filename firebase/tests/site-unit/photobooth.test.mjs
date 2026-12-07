// The PhotoBooth download page (/b/{orgId}/{linkId}): pure helpers, texts and Hosting config.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const {
  photoUrl,
  linkState,
  cleanPhotos,
  formatUntil,
  bucketAllowed,
  cleanOrgName,
  validLinkId,
  fileNameFrom,
  buttonMode,
  safePath,
  everyPhotoMissing,
} = await import("../site/photobooth-common.js");
const { parseOrgPath } = await import("../site/firebase-env.js");
const { TRANSLATIONS } = await import("../site/photobooth-i18n.js");

const site = (name) => readFileSync(new URL(`../site/${name}`, import.meta.url), "utf8");
const ID = "abcdefghij_klmnopq-rs"; // 21 characters
const NOW = 1_800_000_000_000;
const photo = (over = {}) => ({ id: ID, w: 1200, h: 900, ...over });
const link = (over = {}) => ({
  schema: 1,
  status: "OPEN",
  createdAtMillis: NOW - 1000,
  expiresAtMillis: NOW + 60_000,
  bucket: "demo-noctulist.appspot.com",
  orgName: "Les Noctambules",
  photos: [photo()],
  ...over,
});

test("photoUrl: encoded path, public media address, no token", () => {
  const url = photoUrl("demo.appspot.com", "org-1", ID, false);
  assert.equal(
    url,
    `https://firebasestorage.googleapis.com/v0/b/demo.appspot.com/o/orgs%2Forg-1%2FphotoBooth%2F${ID}.jpg?alt=media`,
  );
  assert.ok(photoUrl("demo.appspot.com", "org-1", ID, true).includes(`${ID}_t.jpg?alt=media`));
  assert.ok(!/token/i.test(url));
  assert.equal(
    photoUrl("b", "o", ID, true, "http://127.0.0.1:9199"),
    `http://127.0.0.1:9199/v0/b/b/o/orgs%2Fo%2FphotoBooth%2F${ID}_t.jpg?alt=media`,
  );
});

test("linkState: open while OPEN, unexpired, with photos and a bucket", () => {
  assert.equal(linkState(link(), NOW), "open");
  assert.equal(linkState(link({ expiresAtMillis: String(NOW + 60_000) }), NOW), "open");
  assert.equal(linkState(link({ json: "{}" }), NOW), "open");
});

test("linkState: closed for expired, closed, missing or malformed data", () => {
  assert.equal(linkState(link({ expiresAtMillis: NOW }), NOW), "closed");
  assert.equal(linkState(link({ expiresAtMillis: String(NOW - 1) }), NOW), "closed");
  assert.equal(linkState(link({ expiresAtMillis: "soon" }), NOW), "closed");
  assert.equal(linkState(link({ expiresAtMillis: "12e99" }), NOW), "closed");
  assert.equal(linkState(link({ status: "CLOSED" }), NOW), "closed");
  assert.equal(linkState(link({ status: "open" }), NOW), "closed");
  assert.equal(linkState(link({ photos: [] }), NOW), "closed");
  assert.equal(linkState(link({ photos: [photo({ id: "../x" })] }), NOW), "closed");
  assert.equal(linkState(link({ photos: "nope" }), NOW), "closed");
  assert.equal(linkState(link({ bucket: "" }), NOW), "closed");
  assert.equal(linkState(link({ bucket: 3 }), NOW), "closed");
  const DAY = 24 * 60 * 60 * 1000;
  assert.equal(linkState(link({ expiresAtMillis: NOW + 31 * DAY }), NOW), "open");
  assert.equal(linkState(link({ expiresAtMillis: NOW + 31 * DAY + 1 }), NOW), "closed");
  assert.equal(linkState(link({ expiresAtMillis: String(NOW + 400 * DAY) }), NOW), "closed");
  const noExpiry = link();
  delete noExpiry.expiresAtMillis;
  assert.equal(linkState(noExpiry, NOW), "closed");
  assert.equal(linkState(null, NOW), "closed");
  assert.equal(linkState(undefined, NOW), "closed");
});

test("cleanPhotos: keeps valid ids and sizes, at most 20", () => {
  const bad = [
    photo({ id: "short" }),
    photo({ id: `${ID}x` }),
    photo({ id: "abcdefghij/klmnopq-rs" }),
    photo({ id: "abcdefghij%klmnopq-rs" }),
    photo({ id: 42 }),
    photo({ w: 0 }),
    photo({ h: -3 }),
    photo({ w: "1200" }),
    photo({ h: Number.NaN }),
    photo({ w: 20001 }),
    photo({ h: 1e9 }),
    photo({ w: Infinity }),
    null,
    "x",
  ];
  assert.deepEqual(cleanPhotos({ photos: [...bad, photo()] }), [{ id: ID, w: 1200, h: 900 }]);
  const many = Array.from({ length: 25 }, (_, i) => photo({ id: `${String(i).padStart(2, "0")}${ID.slice(2)}` }));
  const kept = cleanPhotos({ photos: many });
  assert.equal(kept.length, 20);
  assert.equal(kept[0].id, many[0].id);
  assert.deepEqual(cleanPhotos({ photos: [photo({ w: 20000, h: 20000 })] }), [{ id: ID, w: 20000, h: 20000 }]);
  assert.deepEqual(cleanPhotos({ photos: {} }), []);
  assert.deepEqual(cleanPhotos(null), []);
});

test("bucketAllowed: only this project's own bucket", () => {
  const config = { projectId: "demo-noctulist", storageBucket: "custom-bucket" };
  assert.equal(bucketAllowed("custom-bucket", config), true);
  assert.equal(bucketAllowed("demo-noctulist.appspot.com", config), true);
  assert.equal(bucketAllowed("demo-noctulist.firebasestorage.app", config), true);
  assert.equal(bucketAllowed("other.appspot.com", config), false);
  assert.equal(bucketAllowed("demo-noctulist.appspot.com.evil.example", config), false);
  assert.equal(bucketAllowed("", config), false);
  assert.equal(bucketAllowed(undefined, config), false);
  assert.equal(bucketAllowed("demo-noctulist.appspot.com", {}), false);
  assert.equal(bucketAllowed("undefined.appspot.com", {}), false);
  assert.equal(bucketAllowed("custom-bucket", null), false);
});

test("cleanOrgName: text only, trimmed, at most 80 characters", () => {
  assert.equal(cleanOrgName({ orgName: "  Les   Noctambules \n" }), "Les Noctambules");
  assert.equal(cleanOrgName({ orgName: "x".repeat(200) }).length, 80);
  assert.equal(cleanOrgName({ orgName: "🦉".repeat(90) }), "🦉".repeat(80));
  assert.equal(cleanOrgName({ orgName: "Les \u202eselubmatcoN\u202c" }), "Les selubmatcoN");
  assert.equal(cleanOrgName({ orgName: "\u2066A\u2069\u200e \u200fB\u202a\u202b\u202d\u2067\u2068" }), "A B");
  assert.equal(cleanOrgName({ orgName: "\u202e\u202e" }), "");
  assert.equal(cleanOrgName({ orgName: 12 }), "");
  assert.equal(cleanOrgName(null), "");
});

test("validLinkId: 24 letters and digits", () => {
  assert.equal(validLinkId("abcdefghijklmnopqrstuvwx"), true);
  assert.equal(validLinkId("ABCDEFGHIJKLMNOPQRSTUV12"), true);
  assert.equal(validLinkId("abcdefghijklmnopqrstuvw"), false);
  assert.equal(validLinkId("abcdefghijklmnopqrstuvw_"), false);
  assert.equal(validLinkId(undefined), false);
});

test("fileNameFrom: the stored name when it is a photobooth name, else a numbered one", () => {
  assert.equal(fileNameFrom('attachment; filename="photobooth-20261206-2215-3.jpg"', 3), "photobooth-20261206-2215-3.jpg");
  assert.equal(fileNameFrom('attachment; filename="../../evil.exe"', 2), "photobooth-2.jpg");
  assert.equal(fileNameFrom(null, 1), "photobooth-1.jpg");
});

// The page's route: parseOrgPath("b") from firebase-env.js, read through safePath.
function pathFrom(pathname) {
  globalThis.location = { pathname, hostname: "example.org" };
  return safePath(() => parseOrgPath("b"));
}

test("safePath: any malformed address is null, never a throw", () => {
  assert.deepEqual(pathFrom("/b/demo-org/abcdefghijklmnopqrstuvwx"), { orgId: "demo-org", id: "abcdefghijklmnopqrstuvwx" });
  assert.deepEqual(pathFrom("/b/demo-org/abcdefghijklmnopqrstuvwx/"), { orgId: "demo-org", id: "abcdefghijklmnopqrstuvwx" });
  for (const bad of [
    "/b/%E0%A4%A/abc",
    "/b/demo-org/%E0%A4%A",
    "/b/%/abcdefghijklmnopqrstuvwx",
    "/b/demo-org/short",
    "/b/demo-org/abcdefghijklmnopqrstuvw_",
    "/b/..%2Fx/abcdefghijklmnopqrstuvwx",
    "/b/demo-org",
    "/b",
    "/",
    "",
  ]) {
    assert.equal(pathFrom(bad), null, String(bad));
  }
  assert.equal(safePath(() => { throw new URIError("URI malformed"); }), null);
  assert.equal(safePath(() => null), null);
});

test("buttonMode: share only once every fetchable file is in memory", () => {
  const base = { canShare: true, started: true, total: 8, ready: 0, failed: 0, refused: false };
  assert.equal(buttonMode({ ...base, canShare: false }), "direct");
  assert.equal(buttonMode({ ...base, refused: true }), "direct");
  assert.equal(buttonMode({ ...base, refused: true, ready: 3 }), "direct");
  assert.equal(buttonMode({ ...base, started: false }), "start");
  assert.equal(buttonMode({ ...base, ready: 3 }), "preparing");
  assert.equal(buttonMode({ ...base, ready: 5, failed: 2 }), "preparing");
  assert.equal(buttonMode({ ...base, ready: 6, failed: 2 }), "share");
  assert.equal(buttonMode({ ...base, ready: 8 }), "share");
  assert.equal(buttonMode({ ...base, failed: 8 }), "direct");
  assert.equal(buttonMode({ ...base, total: 1, ready: 1 }), "share");
  assert.equal(buttonMode({ ...base, total: 0 }), "direct");
});

test("everyPhotoMissing: the page closes only when no thumbnail could be shown", () => {
  assert.equal(everyPhotoMissing(1, 5), false, "the first photo deleted: the four others stay");
  assert.equal(everyPhotoMissing(4, 5), false);
  assert.equal(everyPhotoMissing(5, 5), true);
  assert.equal(everyPhotoMissing(1, 1), true);
  assert.equal(everyPhotoMissing(0, 0), false);
});

test("page script: the first photo is treated like the others", () => {
  const page = site("photobooth.js");
  const body = page.slice(page.indexOf("function markMissing("), page.indexOf("function buildGrid("));
  assert.ok(!/i === 0/.test(body), "no special case for the first thumbnail");
  assert.ok(/everyPhotoMissing\(/.test(body), "the closed card only when every thumbnail failed");
});

test("formatUntil: a readable date in each language", () => {
  const millis = Date.UTC(2026, 11, 7, 2, 30);
  for (const lang of ["de", "en", "es", "fr", "it"]) {
    const text = formatUntil(millis, lang);
    assert.equal(typeof text, "string");
    assert.ok(text.length > 0, lang);
    assert.ok(/\d/.test(text), lang);
  }
  assert.equal(formatUntil(Number.NaN, "fr"), "");
});

test("i18n: same keys in the five languages", () => {
  const langs = Object.keys(TRANSLATIONS).sort();
  assert.deepEqual(langs, ["de", "en", "es", "fr", "it"]);
  const keys = Object.keys(TRANSLATIONS.en).sort();
  for (const lang of langs) assert.deepEqual(Object.keys(TRANSLATIONS[lang]).sort(), keys, lang);
  for (const lang of langs) {
    for (const [key, value] of Object.entries(TRANSLATIONS[lang])) {
      assert.ok(typeof value === "string" && value.trim().length > 0, `${lang}.${key}`);
    }
  }
});

test("i18n: no em dash, French no-break space before ? ! :", () => {
  for (const [lang, table] of Object.entries(TRANSLATIONS)) {
    for (const [key, value] of Object.entries(table)) {
      assert.ok(!value.includes("—"), `${lang}.${key} has an em dash`);
    }
  }
  for (const [key, value] of Object.entries(TRANSLATIONS.fr)) {
    for (const match of value.matchAll(/(.?)([?!:])(?=\s|$)/g)) {
      assert.ok([" ", " "].includes(match[1]), `fr.${key}: "${match[2]}" needs a no-break space`);
    }
  }
});

test("page: markers, robots, referrer, the three sections", () => {
  const html = site("photobooth.html");
  assert.ok(html.includes("<!-- noctulist-photobooth-page 1 -->"));
  assert.ok(html.includes('<meta name="robots" content="noindex, nofollow"'));
  assert.ok(html.includes('<meta name="referrer" content="no-referrer"'));
  for (const id of ["state-loading", "state-closed", "gallery"]) assert.ok(html.includes(`id="${id}"`), id);
});

test("page script: no token address, no storage SDK, no innerHTML, no console, no web storage", () => {
  const page = site("photobooth.js");
  // The SDK is imported inside main's try, so a failed import still ends on the closed card.
  assert.ok(!/^import .*gstatic/m.test(page), "the SDK must be imported dynamically");
  assert.ok(/main\(\)\.catch\(/.test(page), "main() must end on the closed card whatever happens");
  for (const name of ["photobooth.js", "photobooth-common.js"]) {
    const js = site(name);
    for (const banned of ["getDownloadURL", "downloadTokens", "token=", "firebase-storage", "innerHTML", "console.", "localStorage", "sessionStorage"]) {
      assert.ok(!js.includes(banned), `${name} contains ${banned}`);
    }
  }
});

test("firebase.json: /b/** rewrite and two header blocks, others untouched", () => {
  const hosting = JSON.parse(site("firebase.json")).hosting;
  assert.ok(hosting.rewrites.some((r) => r.source === "/b/**" && r.destination === "/photobooth.html"));
  for (const source of ["/b/**", "/photobooth.html"]) {
    const block = hosting.headers.find((h) => h.source === source);
    assert.ok(block, source);
    const value = (key) => block.headers.find((h) => h.key === key)?.value;
    assert.equal(value("X-Robots-Tag"), "noindex, nofollow", source);
    assert.equal(value("Cache-Control"), "no-store", source);
    assert.equal(value("Referrer-Policy"), "no-referrer", source);
  }
  const others = hosting.headers.filter((h) => !["/b/**", "/photobooth.html"].includes(h.source));
  assert.equal(others.length, 5);
  assert.deepEqual(
    others.map((h) => h.source),
    ["**", "**/*.@(js|css|html|webmanifest)", "/v/**", "/portal.html", "/__/**"],
  );
});
