// Emulator tests of the Intégration reception link (webform/functions/src/onboardingHook.ts): handleHook is called with
// the emulators' Firestore (real transactions and create()), local demo project only. Run with `npm run test:functions`.
import { after, before, describe, test } from "node:test";
import assert from "node:assert/strict";
import { deleteApp, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { HOOK_MAX_BYTES, HOOK_PER_HOUR, handleHook, questionFieldId, responseDocId } from "../../../webform/functions/lib/index.js";

const PROJECT = "demo-noctulist";
const NOW = 1_797_700_000_000;
const HOUR = 3_600_000;
const TOKEN = "Ab3dEf6hIj9lMn2pQr5tUv8xYz1bCd4f";
const OTHER = "Zz3dEf6hIj9lMn2pQr5tUv8xYz1bCd4f";

if (!process.env.FIRESTORE_EMULATOR_HOST) {
  throw new Error("Run through `npm run test:functions`: the emulators must be running.");
}

let app;
let db;
let counter = 0;
const newOrg = () => `org-hook-${++counter}-${Date.now().toString(36)}`;
const config = (org, id) => db.doc(`orgs/${org}/onboardingConfig/${id}`);
const cards = async (org) => (await db.collection(`orgs/${org}/onboardingPeople`).get()).docs;

const tally = (responseId, fields) => ({
  eventId: "e", eventType: "FORM_RESPONSE", createdAt: "2026-12-19T10:00:01Z",
  data: { responseId, submissionId: responseId, formId: "f", formName: "Bénévoles", createdAt: "2026-12-19T10:00:00Z", fields },
});
const body = tally("rsp-1", [
  { key: "question_a", label: "Prénom", type: "INPUT_TEXT", value: "Léa" },
  { key: "question_b", label: "Ville", type: "INPUT_TEXT", value: "Genève" },
]);

async function seedOrg(org, { space = true, kind = "WEBHOOK" } = {}) {
  await db.doc(`orgs/${org}/institutionSettings/space_onboarding_enabled`).set({ value: space ? "true" : "false" });
  await db.doc(`orgs/${org}/onboardingPrivate/webhook`).set({ schema: 1, lastModified: 1, token: TOKEN, createdAt: 1 });
  await config(org, "board").set({ schema: 1, lastModified: 1, columns: [{ id: "c_new", name: "Nouveaux" }], arrivalColumnId: "c_new", checks: [] });
  await config(org, "fields").set({ schema: 1, lastModified: 1, fields: [{ id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "" }] });
  const sourceId = kind === "WEBHOOK" ? "hook" : "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab";
  await config(org, "source").set({ schema: 1, lastModified: 1, kind, sourceId, title: "", questions: [], timestamped: kind !== "WEBHOOK" });
}

const call = (org, payload, { token = TOKEN, method = "POST", raw } = {}) =>
  handleHook(db, { method, path: `/h/${org}/${token}`, contentType: "application/json", rawBody: raw ?? Buffer.from(JSON.stringify(payload)) }, NOW);

before(() => {
  app = initializeApp({ projectId: PROJECT }, "onboarding-hook-tests");
  db = getFirestore(app);
});

after(async () => {
  if (app) await deleteApp(app);
});

describe("onboarding hook", () => {
  test("a good call creates one card and answers 200", async () => {
    const org = newOrg();
    await seedOrg(org);
    assert.deepEqual(await call(org, body), { status: 200, body: '{"ok":true}' });
    const list = await cards(org);
    assert.deepEqual(list.map((d) => d.id), [responseDocId("WEBHOOK", "hook", "rsp-1")]);
    const card = list[0].data();
    assert.equal(card.source.kind, "WEBHOOK");
    assert.equal(card.columnId, "c_new");
    assert.equal(card.fields.f_first, "Léa", "the default first name field took the question");
    assert.equal(card.fields[questionFieldId("question_b")], "Genève");
    const intake = (await config(org, "intake").get()).data();
    assert.equal(intake.lastCheckBy, "SERVER");
    assert.equal(intake.lastCheckCount, 1);
    assert.equal(intake.lastErrorCode, "");
  });

  test("the same call twice makes one card and still answers 200", async () => {
    const org = newOrg();
    await seedOrg(org);
    assert.equal((await call(org, body)).status, 200);
    assert.equal((await call(org, body)).status, 200);
    assert.equal((await cards(org)).length, 1);
    assert.equal((await config(org, "intake").get()).data().lastCheckCount, 0);
  });

  test("a wrong token, an unknown organisation and a disabled space all answer the same 404", async () => {
    const org = newOrg();
    await seedOrg(org);
    const off = newOrg();
    await seedOrg(off, { space: false });
    const answers = [await call(org, body, { token: OTHER }), await call(newOrg(), body), await call(off, body)];
    for (const a of answers) assert.deepEqual(a, answers[0]);
    assert.equal(answers[0].status, 404);
    assert.equal((await cards(org)).length + (await cards(off)).length, 0);
    assert.equal((await db.doc(`orgs/${org}/onboardingPrivate/hookRate`).get()).exists, false, "a wrong token is not counted");
  });

  test("a get answers 405", async () => {
    const org = newOrg();
    await seedOrg(org);
    assert.equal((await call(org, body, { method: "GET" })).status, 405);
    assert.equal((await cards(org)).length, 0);
  });

  test("a body over 64 KB answers 413", async () => {
    const org = newOrg();
    await seedOrg(org);
    const big = Buffer.from(JSON.stringify({ a: "x".repeat(HOOK_MAX_BYTES) }));
    assert.equal((await call(org, null, { raw: big })).status, 413);
    assert.equal((await cards(org)).length, 0);
  });

  test("the sixty first call of the hour answers 429 and the next hour starts again", async () => {
    const org = newOrg();
    await seedOrg(org);
    const hour = Math.floor(NOW / HOUR);
    await db.doc(`orgs/${org}/onboardingPrivate/hookRate`).set({ schema: 1, lastModified: NOW, hour, count: HOOK_PER_HOUR - 1 });
    assert.equal((await call(org, tally("rsp-60", body.data.fields))).status, 200);
    assert.equal((await call(org, tally("rsp-61", body.data.fields))).status, 429);
    assert.equal((await db.doc(`orgs/${org}/onboardingPrivate/hookRate`).get()).data().count, HOOK_PER_HOUR);
    const next = await handleHook(
      db,
      { method: "POST", path: `/h/${org}/${TOKEN}`, contentType: "application/json", rawBody: Buffer.from(JSON.stringify(tally("rsp-62", body.data.fields))) },
      NOW + HOUR,
    );
    assert.equal(next.status, 200);
    assert.deepEqual((await db.doc(`orgs/${org}/onboardingPrivate/hookRate`).get()).data(), { schema: 1, lastModified: NOW + HOUR, hour: hour + 1, count: 1, questions: 0 });
    assert.equal((await cards(org)).length, 2);
  });

  test("new questions are added to the source once", async () => {
    const org = newOrg();
    await seedOrg(org);
    await call(org, body);
    await call(org, tally("rsp-2", [...body.data.fields, { key: "question_c", label: "Âge", type: "INPUT_NUMBER", value: 20 }]));
    const questions = (await config(org, "source").get()).data().questions;
    assert.deepEqual(questions, [
      { key: "question_a", label: "Prénom" },
      { key: "question_b", label: "Ville" },
      { key: "question_c", label: "Âge" },
    ]);
    const fields = (await config(org, "fields").get()).data().fields;
    assert.deepEqual(fields.map((f) => [f.id, f.sourceKey]), [
      ["f_first", "question_a"],
      [questionFieldId("question_b"), "question_b"],
      [questionFieldId("question_c"), "question_c"],
    ]);
  });

  test("a linked google form closes the link", async () => {
    const org = newOrg();
    await seedOrg(org, { kind: "GOOGLE_FORMS" });
    const a = await call(org, body);
    assert.equal(a.status, 404);
    assert.deepEqual(a, await call(newOrg(), body));
    assert.equal((await cards(org)).length, 0);
  });

  describe("over HTTP, through the functions emulator", () => {
    const base = `http://${process.env.FUNCTIONS_EMULATOR_HOST ?? "127.0.0.1:5001"}/${PROJECT}/europe-west1/onboardingHook`;
    const send = (path, init) => fetch(`${base}${path}`, { redirect: "manual", ...init });

    test("the function reads its path and raw body and never caches", async () => {
      const org = newOrg();
      await seedOrg(org);
      const res = await send(`/h/${org}/${TOKEN}`, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(body) });
      assert.equal(res.status, 200);
      assert.equal(res.headers.get("cache-control"), "no-store");
      assert.equal(res.headers.get("access-control-allow-origin"), null);
      assert.equal(await res.text(), '{"ok":true}');
      assert.equal((await cards(org)).length, 1);
      const form = await send(`/h/${org}/${TOKEN}`, {
        method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: "Pr%C3%A9nom=No%C3%A9&Ville=Lausanne",
      });
      assert.equal(form.status, 200);
      assert.equal((await cards(org)).length, 2);
    });

    test("a get, a bad body and a wrong token answer short fixed errors", async () => {
      const org = newOrg();
      await seedOrg(org);
      const get = await send(`/h/${org}/${TOKEN}`);
      assert.equal(get.status, 405);
      assert.equal(get.headers.get("allow"), "POST");
      // Invalid JSON is refused by the functions framework's own body parser, before the function runs.
      const bad = await send(`/h/${org}/${TOKEN}`, { method: "POST", headers: { "content-type": "application/json" }, body: "{not json" });
      const badText = await bad.text();
      assert.equal(bad.status, 400, badText);
      assert.ok(!badText.includes(TOKEN) && !badText.includes("not json"), badText);
      const wrong = await send(`/h/${org}/${OTHER}`, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(body) });
      assert.equal(wrong.status, 404);
      assert.equal(await wrong.text(), '{"error":"not_found"}');
      const big = await send(`/h/${org}/${TOKEN}`, {
        method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ a: "x".repeat(HOOK_MAX_BYTES) }),
      });
      assert.equal(big.status, 413);
      assert.equal((await cards(org)).length, 0);
    });
  });

  test("without a fields document nothing is written and the sender retries", async () => {
    const org = newOrg();
    await seedOrg(org);
    await config(org, "fields").delete();
    assert.equal((await call(org, body)).status, 500);
    assert.equal((await cards(org)).length, 0);
    assert.equal((await config(org, "fields").get()).exists, false);
  });

  test("a link with questions lets ten new ones in an hour", async () => {
    const org = newOrg();
    await seedOrg(org);
    await config(org, "source").update({ questions: [{ key: "question_a", label: "Prénom" }] });
    const extra = Array.from({ length: 12 }, (_, i) => ({ key: `junk_${i}`, label: `Junk ${i}`, type: "INPUT_TEXT", value: "x" }));
    assert.equal((await call(org, tally("rsp-cap", [body.data.fields[0], ...extra]))).status, 200);
    assert.equal((await config(org, "source").get()).data().questions.length, 11);
    assert.equal((await db.doc(`orgs/${org}/onboardingPrivate/hookRate`).get()).data().questions, 10);
    assert.equal((await cards(org)).length, 1);
  });
});
