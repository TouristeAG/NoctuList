// Emulator tests of the Intégration scheduled check (webform/functions/src/onboardingCheck.ts): checkOrganisation is
// called with the emulators' Firestore and a fake fetch, so no test reaches Google. Run with `npm run test:functions`.
import { after, before, beforeEach, describe, test } from "node:test";
import assert from "node:assert/strict";
import { deleteApp, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { checkOrganisation, questionFieldId, resetOnboardingGoogle, responseDocId } from "../../../webform/functions/lib/index.js";

const PROJECT = "demo-noctulist";
const DAY = 86_400_000;
const NOW = 1_797_700_000_000;
const SA = "123-compute@developer.gserviceaccount.com";
const META = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default";
const SID = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab";
const SBASE = `https://sheets.googleapis.com/v4/spreadsheets/${SID}`;
const metaUrl = `${SBASE}?fields=properties(title,timeZone),sheets.properties(sheetId,title)`;
const valuesUrl = `${SBASE}/values/%27R%C3%A9ponses%27?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE`;
const serialsUrl = `${SBASE}/values/%27R%C3%A9ponses%27%21A%3AA?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER`;

if (!process.env.FIRESTORE_EMULATOR_HOST) {
  throw new Error("Run through `npm run test:functions`: the emulators must be running.");
}

let app;
let db;
let counter = 0;
const newOrg = () => `org-ob-${++counter}-${Date.now().toString(36)}`;
const config = (org, id) => db.doc(`orgs/${org}/onboardingConfig/${id}`);
const person = (org, id) => db.doc(`orgs/${org}/onboardingPeople/${id}`);

const rows = [["Horodateur", "Prénom"], ["18/12/2026 20:15:03", "Léa"], ["18/12/2026 20:15:03", "Noé"], ["19/12/2026 08:00:00", "Ana"]];
const serials = [["Horodateur"], [46374.84378472222], [46374.84378472222], [46375.333333333336]];

/** Fake Google: the metadata server, and one response sheet whose rows the test can change. */
function fakeGoogle(sheet) {
  return async (url) => {
    const u = String(url);
    const reply = (status, body) => new Response(typeof body === "string" ? body : JSON.stringify(body), { status });
    if (u === `${META}/email`) return reply(200, SA);
    if (u.startsWith(`${META}/token`)) return reply(200, { access_token: "t", expires_in: 3000 });
    if (u === metaUrl) {
      if (sheet.refused) return reply(403, { error: { status: "PERMISSION_DENIED" } });
      return reply(200, { properties: { title: "Inscriptions", timeZone: "Europe/Zurich" }, sheets: [{ properties: { sheetId: 123, title: "Réponses" } }] });
    }
    if (u === valuesUrl) return reply(200, { values: sheet.rows });
    if (u === serialsUrl) return reply(200, `{"values":${JSON.stringify(sheet.serials)}}`);
    return reply(404, {});
  };
}

async function seedOrg(org, { check = true, months } = {}) {
  await db.doc(`orgs/${org}/institutionSettings/space_onboarding_enabled`).set({ value: "true" });
  await db.doc(`orgs/${org}/institutionSettings/onboarding_server_check`).set({ value: check ? "true" : "false" });
  if (months !== undefined) await db.doc(`orgs/${org}/institutionSettings/onboarding_archive_months`).set({ value: months });
  await config(org, "board").set({ schema: 1, lastModified: 1, columns: [{ id: "c_new", name: "Nouveaux" }], arrivalColumnId: "c_new", checks: [] });
  await config(org, "fields").set({ schema: 1, lastModified: 1, fields: [{ id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "Prénom" }] });
  await config(org, "source").set({ schema: 1, lastModified: 1, kind: "GOOGLE_SHEETS", sourceId: `${SID}:123`, title: "Inscriptions", questions: [{ key: "Prénom", label: "Prénom" }], timestamped: true });
}

const cards = async (org) => (await db.collection(`orgs/${org}/onboardingPeople`).get()).docs;

before(() => {
  app = initializeApp({ projectId: PROJECT }, "onboarding-check-tests");
  db = getFirestore(app);
});

after(async () => {
  if (app) await deleteApp(app);
});

beforeEach(() => resetOnboardingGoogle());

describe("onboarding check", () => {
  test("anOrganisationWithoutTheSpaceIsLeftUntouched", async () => {
    const org = newOrg();
    await db.doc(`orgs/${org}/institutionSettings/onboarding_server_check`).set({ value: "true" });
    const outcome = await checkOrganisation(db, org, NOW, { fetch: fakeGoogle({ rows, serials }), now: () => NOW });
    assert.deepEqual(outcome, { orgId: org, checked: false, created: 0, purged: 0, code: "" });
    assert.equal((await config(org, "server").get()).exists, false);
  });

  test("theServerSaysItIsThereEvenWhenTheCheckIsOff", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false });
    const outcome = await checkOrganisation(db, org, NOW, { fetch: fakeGoogle({ rows, serials }), now: () => NOW }, true);
    assert.equal(outcome.checked, false);
    const note = (await config(org, "server").get()).data();
    assert.deepEqual(note, { schema: 1, lastModified: NOW, runAt: NOW, account: SA, hook: true });
    // A run whose probe of the reception link told nothing keeps what the note said; a refusal is written.
    await checkOrganisation(db, org, NOW + 1, { fetch: fakeGoogle({ rows, serials }), now: () => NOW });
    assert.equal((await config(org, "server").get()).get("hook"), true);
    await checkOrganisation(db, org, NOW + 2, { fetch: fakeGoogle({ rows, serials }), now: () => NOW }, false);
    assert.equal((await config(org, "server").get()).get("hook"), false);
    assert.equal((await config(org, "intake").get()).exists, false);
  });

  test("aSharedSheetIsImportedOnceOverTwoRunsAndTheCursorMoves", async () => {
    const org = newOrg();
    await seedOrg(org);
    const sheet = { rows, serials };
    assert.equal((await checkOrganisation(db, org, NOW, { fetch: fakeGoogle(sheet), now: () => NOW })).created, 3);
    assert.equal((await cards(org)).length, 3);
    assert.equal((await config(org, "intake").get()).get("cursor"), "3:t4006828800");
    const again = await checkOrganisation(db, org, NOW + 900_000, { fetch: fakeGoogle(sheet), now: () => NOW });
    assert.deepEqual(again, { orgId: org, checked: true, created: 0, purged: 0, code: "" });
    assert.equal((await cards(org)).length, 3);
    const intake = (await config(org, "intake").get()).data();
    assert.equal(intake.cursor, "3:t4006828800");
    assert.equal(intake.lastCheckBy, "SERVER");
    assert.equal(intake.sourceKey, `GOOGLE_SHEETS|${SID}:123`);
    const lea = (await person(org, responseDocId("GOOGLE_SHEETS", `${SID}:123`, "t4006786503")).get()).data();
    assert.equal(lea.fields.f_first, "Léa");
    assert.equal(lea.source.receivedAt, Date.UTC(2026, 11, 18, 19, 15, 3));
  });

  // Task 12: a question added to the sheet after the link gets its own field, never a free default one.
  test("aQuestionAddedToTheSheetIsListedAndGetsItsOwnField", async () => {
    const org = newOrg();
    await seedOrg(org);
    const fields = (await config(org, "fields").get()).data().fields;
    const withFree = [...fields, { id: "f_email", label: "E-mail", target: "EMAIL", primary: true, active: true, sourceKey: "" }];
    await config(org, "fields").set({ schema: 1, lastModified: 1, fields: withFree });
    const wider = { rows: rows.map((r, i) => [...r, i === 0 ? "E-mail" : `p${i}@example.org`]), serials };
    assert.equal((await checkOrganisation(db, org, NOW, { fetch: fakeGoogle(wider), now: () => NOW })).created, 3);
    assert.deepEqual((await config(org, "source").get()).get("questions"), [{ key: "Prénom", label: "Prénom" }, { key: "E-mail", label: "E-mail" }]);
    const stored = (await config(org, "fields").get()).get("fields");
    const id = questionFieldId("E-mail");
    assert.deepEqual(stored.slice(0, 2), withFree);
    assert.deepEqual(stored[2], { id, label: "E-mail", target: "CUSTOM", primary: false, active: true, sourceKey: "E-mail" });
    const lea = (await person(org, responseDocId("GOOGLE_SHEETS", `${SID}:123`, "t4006786503")).get()).data();
    assert.equal(lea.fields[id], "p1@example.org");
  });

  test("onlyTheRowsAfterTheCursorAreCreatedOnTheSecondRun", async () => {
    const org = newOrg();
    await seedOrg(org);
    await checkOrganisation(db, org, NOW, { fetch: fakeGoogle({ rows, serials }), now: () => NOW });
    const more = { rows: [...rows, ["19/12/2026 09:00:00", "Zoé"]], serials: [...serials, [46375.375]] };
    const outcome = await checkOrganisation(db, org, NOW + 900_000, { fetch: fakeGoogle(more), now: () => NOW });
    // created = 1 and nothing found already there: the old rows were not even tried.
    assert.deepEqual(outcome, { orgId: org, checked: true, created: 1, purged: 0, code: "" });
    assert.equal((await cards(org)).length, 4);
    assert.equal((await config(org, "intake").get()).get("cursor"), "4:t4006832400");
  });

  // Fix round 1 ruling: the server's own access problem never reaches the shared intake.
  test("aSheetTheServerCannotOpenStaysInItsNoteAndTheIntakeIsUntouched", async () => {
    const org = newOrg();
    await seedOrg(org);
    await checkOrganisation(db, org, NOW, { fetch: fakeGoogle({ rows, serials }), now: () => NOW }, true);
    const before = (await config(org, "intake").get()).data();
    const outcome = await checkOrganisation(db, org, NOW + 1, { fetch: fakeGoogle({ refused: true }), now: () => NOW });
    assert.equal(outcome.code, "NO_ACCESS");
    assert.deepEqual((await config(org, "intake").get()).data(), before);
    const note = (await config(org, "server").get()).data();
    assert.equal(note.checkCode, "NO_ACCESS");
    assert.equal(note.checkAt, NOW + 1);
    assert.equal(note.checkKey, `GOOGLE_SHEETS|${SID}:123`);
    await checkOrganisation(db, org, NOW + 2, { fetch: fakeGoogle({ rows, serials }), now: () => NOW });
    assert.equal((await config(org, "server").get()).get("checkCode"), "");
    // Refused again, then the form is unlinked: the code about it is cleared, the rest of the note kept.
    await checkOrganisation(db, org, NOW + 3, { fetch: fakeGoogle({ refused: true }), now: () => NOW });
    await config(org, "source").delete();
    await checkOrganisation(db, org, NOW + 4, { fetch: fakeGoogle({ refused: true }), now: () => NOW });
    const cleared = (await config(org, "server").get()).data();
    assert.deepEqual([cleared.checkCode, cleared.checkKey, cleared.checkAt, cleared.account, cleared.hook], ["", "", NOW + 4, SA, true]);
  });

  const archived = (kind, archivedAt) => ({
    schema: 1, status: "ARCHIVED", columnId: "c_new", order: 0, seen: true, createdAt: 1, archivedAt, lastModified: 1,
    source: { kind, responseId: kind === "MANUAL" ? "" : "resp", receivedAt: 5 }, fields: { f_first: "Léa" }, edited: {}, checks: {}, note: "x",
  });

  // The purge also needs the document's update time before the cutoff: written now, a card can only be purged by a
  // run whose clock is far ahead (LATER), as an old archive would be.
  const LATER = Date.now() + 400 * DAY;

  test("anOldArchiveOfAFormLeavesATombstoneAManualOneIsDeletedARecentOneStays", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false });
    await person(org, "form").set(archived("GOOGLE_FORMS", LATER - 400 * DAY));
    await person(org, "manual").set(archived("MANUAL", LATER - 400 * DAY));
    await person(org, "odd").set(archived("TALLY_2030", LATER - 400 * DAY));
    await person(org, "recent").set(archived("GOOGLE_FORMS", LATER - 10 * DAY));
    const outcome = await checkOrganisation(db, org, LATER, { fetch: fakeGoogle({}), now: () => LATER });
    assert.equal(outcome.purged, 3);
    assert.deepEqual((await person(org, "form").get()).data(), {
      schema: 1, status: "DELETED", source: { kind: "GOOGLE_FORMS", responseId: "resp", receivedAt: 5 }, lastModified: LATER,
    });
    // A kind this version does not know keeps its tombstone, so its id is never reused.
    assert.deepEqual((await person(org, "odd").get()).get("source"), { kind: "TALLY_2030", responseId: "resp", receivedAt: 5 });
    assert.equal((await person(org, "odd").get()).get("status"), "DELETED");
    assert.equal((await person(org, "manual").get()).exists, false);
    assert.equal((await person(org, "recent").get()).get("status"), "ARCHIVED");
  });

  test("thePurgeLeavesOddBoundsAlone", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false });
    await person(org, "active").set({ ...archived("GOOGLE_FORMS", LATER - 400 * DAY), status: "ACTIVE" });
    await person(org, "text").set(archived("GOOGLE_FORMS", "5"));
    await person(org, "negative").set(archived("GOOGLE_FORMS", -5));
    await person(org, "future").set(archived("GOOGLE_FORMS", LATER + DAY));
    const outcome = await checkOrganisation(db, org, LATER, { fetch: fakeGoogle({}), now: () => LATER });
    assert.equal(outcome.purged, 0);
    assert.equal((await person(org, "active").get()).get("status"), "ACTIVE");
    for (const id of ["text", "negative", "future"]) assert.equal((await person(org, id).get()).get("status"), "ARCHIVED", id);
  });

  test("aCardArchivedLongAgoButUpdatedRecentlyStays", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false, months: "1" });
    const real = Date.now();
    await person(org, "touched").set(archived("GOOGLE_FORMS", real - 400 * DAY));
    assert.equal((await checkOrganisation(db, org, real, { fetch: fakeGoogle({}), now: () => real })).purged, 0);
    assert.equal((await person(org, "touched").get()).get("status"), "ARCHIVED");
  });

  test("aRetentionStoredAsANumberIsNever", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false, months: 12 });
    await person(org, "form").set(archived("GOOGLE_FORMS", 5));
    assert.equal((await checkOrganisation(db, org, LATER, { fetch: fakeGoogle({}), now: () => LATER })).purged, 0);
  });

  test("neverMeansNever", async () => {
    const org = newOrg();
    await seedOrg(org, { check: false, months: "0" });
    await person(org, "form").set(archived("GOOGLE_FORMS", 5));
    assert.equal((await checkOrganisation(db, org, LATER, { fetch: fakeGoogle({}), now: () => LATER })).purged, 0);
    assert.equal((await person(org, "form").get()).get("status"), "ARCHIVED");
  });
});
