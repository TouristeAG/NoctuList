// Unit tests of the PhotoBooth hourly task's pure parts (no emulator needed). Run after `npm run build`.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createServer } from "node:http";
import { deleteApp, initializeApp } from "firebase-admin/app";
import { getStorage } from "firebase-admin/storage";
import * as lib from "../lib/index.js";

test("parseAutoDelete accepts N:D, N:M and N:Y with N from 1 to 999", () => {
  assert.deepEqual(lib.parseAutoDelete("30:D"), { amount: 30, unit: "D" });
  assert.deepEqual(lib.parseAutoDelete("6:M"), { amount: 6, unit: "M" });
  assert.deepEqual(lib.parseAutoDelete("2:Y"), { amount: 2, unit: "Y" });
  assert.deepEqual(lib.parseAutoDelete("999:D"), { amount: 999, unit: "D" });
});

test("parseAutoDelete rejects everything else", () => {
  for (const bad of ["", "0:D", "1000:D", "3:W", "x", "05:D", "3:d", " 3:D", "3:D\n", "-1:D", "3", ":D", null, undefined, 3]) {
    assert.equal(lib.parseAutoDelete(bad), null, String(bad));
  }
});

test("autoDeleteCutoff goes back by calendar months and years in UTC, clamped to the month's end", () => {
  const at = (iso) => Date.parse(iso);
  assert.equal(lib.autoDeleteCutoff(at("2026-03-31T12:00:00Z"), { amount: 1, unit: "M" }), at("2026-02-28T12:00:00Z"));
  assert.equal(lib.autoDeleteCutoff(at("2028-02-29T00:00:00Z"), { amount: 1, unit: "Y" }), at("2027-02-28T00:00:00Z"));
  assert.equal(lib.autoDeleteCutoff(at("2026-01-15T08:30:00Z"), { amount: 2, unit: "M" }), at("2025-11-15T08:30:00Z"));
  assert.equal(lib.autoDeleteCutoff(at("2026-05-31T00:00:00Z"), { amount: 15, unit: "M" }), at("2025-02-28T00:00:00Z"));
});

test("autoDeleteCutoff for days is exact milliseconds", () => {
  const now = Date.parse("2026-03-31T12:00:00Z");
  assert.equal(now - lib.autoDeleteCutoff(now, { amount: 10, unit: "D" }), 864000000);
});

test("mailIsConfigured mirrors what the mail transport needs in each mode", () => {
  const t = (mode, user, sa, password) => ({ mode: () => mode, user: () => user, sa: () => sa, password: () => password });
  assert.equal(lib.mailIsConfigured(t("app_password", "asso@gmail.com", "", "abcd efgh ijkl mnop")), true);
  assert.equal(lib.mailIsConfigured(t("app_password", "asso@gmail.com", "", "unused")), false);
  assert.equal(lib.mailIsConfigured(t("app_password", "asso@gmail.com", "", "  ")), false);
  assert.equal(lib.mailIsConfigured(t("app_password", "", "", "abcd")), false);
  assert.equal(lib.mailIsConfigured(t("workspace", "asso@example.org", "noctulist-mail@p.iam.gserviceaccount.com", "unused")), true);
  assert.equal(lib.mailIsConfigured(t("workspace", "asso@example.org", "", "unused")), false);
  assert.equal(lib.mailIsConfigured(t("workspace", "", "sa@p.iam.gserviceaccount.com", "unused")), false);
});

test("removeDownloadTokens sends a JSON null for the token key to both files and ignores a missing one", async () => {
  // The Storage emulator keeps tokens apart from the metadata and cannot show a removal, so the
  // request the real Admin SDK sends is checked on the wire instead.
  const seen = [];
  const server = createServer((req, res) => {
    let body = "";
    req.on("data", (c) => (body += c));
    req.on("end", () => {
      seen.push({ method: req.method, url: decodeURIComponent(req.url.split("?")[0]), body });
      const missing = req.url.includes("_t.jpg");
      res.writeHead(missing ? 404 : 200, { "content-type": "application/json" });
      res.end(missing ? JSON.stringify({ error: { code: 404, message: "No such object" } }) : "{}");
    });
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const previous = process.env.FIREBASE_STORAGE_EMULATOR_HOST;
  process.env.FIREBASE_STORAGE_EMULATOR_HOST = `127.0.0.1:${server.address().port}`;
  const app = initializeApp({ projectId: "demo-wire", storageBucket: "demo-wire.appspot.com" }, "photobooth-wire");
  try {
    const id = "abcdefghijklmnopqrstu";
    await lib.removeDownloadTokens(getStorage(app).bucket(), "orgX", id);
    assert.equal(seen.length, 2);
    for (const call of seen) {
      assert.equal(call.method, "PATCH");
      assert.deepEqual(JSON.parse(call.body), { metadata: { firebaseStorageDownloadTokens: null } });
    }
    assert.ok(seen[0].url.endsWith(`/o/orgs/orgX/photoBooth/${id}.jpg`));
    assert.ok(seen[1].url.endsWith(`/o/orgs/orgX/photoBooth/${id}_t.jpg`));
  } finally {
    if (previous === undefined) delete process.env.FIREBASE_STORAGE_EMULATOR_HOST;
    else process.env.FIREBASE_STORAGE_EMULATOR_HOST = previous;
    await deleteApp(app);
    await new Promise((r) => server.close(r));
  }
});
