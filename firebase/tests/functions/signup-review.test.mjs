// Account requests waiting for validation (Part 3): the server leaves REVIEW alone, processes a validated form and
// marks its card, and cleans a refused one, deleting its login account only when nothing else could need it.
// Run with `npm run test:functions` (emulators: auth, Firestore, Storage, functions).
import { after, before, describe, test } from "node:test";
import assert from "node:assert/strict";
import { deleteApp, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";

const PROJECT = "demo-noctulist";
const BUCKET = `${PROJECT}.appspot.com`;
const DAY = 24 * 60 * 60 * 1000;
const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0xff, 0xd9]);
const EMPTY_PREFILL = { firstName: "", lastName: "", email: "", phone: "", dateOfBirth: "", gender: "" };

if (!process.env.FIRESTORE_EMULATOR_HOST || !process.env.FIREBASE_AUTH_EMULATOR_HOST) {
  throw new Error("Run through `npm run test:functions`: the emulators must be running.");
}

let app;
let db;
let bucket;
let auth;
let counter = 0;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function waitFor(what, check, timeoutMs = 30_000) {
  const end = Date.now() + timeoutMs;
  for (;;) {
    const value = await check();
    if (value) return value;
    if (Date.now() > end) throw new Error(`timed out waiting for ${what}`);
    await sleep(250);
  }
}

async function newOrg({ portal = "true" } = {}) {
  counter += 1;
  const org = `org-rv-${counter}-${Date.now()}`;
  const now = Date.now();
  await db.doc(`orgs/${org}/metadata/config`).set({ createdAt: now });
  await db.doc(`orgs/${org}/institutionSettings/volunteer_portal_enabled`).set({ value: portal, lastModified: now });
  await db.doc(`orgs/${org}/institutionSettings/profile_photos_enabled`).set({ value: "true", lastModified: now });
  return org;
}

function newId(prefix) {
  counter += 1;
  return `${prefix}${String(counter).padStart(4, "0")}${Date.now().toString(36)}`;
}

/** The link as the app creates it from a card, validation asked. */
async function openForm(org, extra = {}) {
  const formId = newId("reviewForm");
  const ref = db.doc(`orgs/${org}/volunteerSignupForms/${formId}`);
  const now = Date.now();
  await ref.set({
    formId, status: "OPEN", expiresAtMillis: now + 7 * DAY, photosEnabled: true, createdAt: now, lastModified: now,
    reviewRequired: true, prefill: { firstName: "Léa", lastName: "Martin", email: "", phone: "", dateOfBirth: "", gender: "" },
    onboardingPersonId: "p1",
    ...extra,
  });
  return ref;
}

/** A password account as the public page creates it at step 1. */
async function newAccount() {
  const uid = newId("acct");
  const email = `${uid.toLowerCase()}@mail.example`;
  await auth.createUser({ uid, email, password: "Secret-123456" });
  return { uid, email };
}

/** The page's answer when validation was asked. */
async function answer(ref, { uid, email }, overrides = {}) {
  await ref.set({
    status: "REVIEW", submittedUid: uid, email, firstName: "Léa", lastName: "Martin", phone: "+41 79 123 45 67",
    dateOfBirth: "1998-04-12", gender: "FEMALE", photoPath: "", consent: true, lang: "fr",
    submittedAt: FieldValue.serverTimestamp(), lastModified: Date.now(), ...overrides,
  }, { merge: true });
}

/** The admin's write, exactly as the app makes it. */
const validate = (ref) =>
  ref.set({ status: "SUBMITTED", reviewedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true });
const refuse = (ref) =>
  ref.set({ status: "REFUSED", refusedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true });

/** A card of the board that sent [formId]. */
async function card(org, formId, status = "ACTIVE", id = "p1") {
  const ref = db.doc(`orgs/${org}/onboardingPeople/${id}`);
  await ref.set({
    schema: 1, status, columnId: "arrival", order: 0, lastModified: 1,
    noctulist: { state: "FORM_SENT", formId, volunteerId: "", at: 1, uid: "" },
  });
  return ref;
}

/** Login accounts are created at second precision by Firebase: the account must be at least a second newer. */
const nextSecond = () => sleep(1100);

async function accountExists(uid) {
  try {
    await auth.getUser(uid);
    return true;
  } catch (e) {
    if (e.code === "auth/user-not-found") return false;
    throw e;
  }
}

const gone = (ref) => waitFor(`${ref.path} to be removed`, async () => !(await ref.get()).exists);

async function volunteersOf(org, uid) {
  const snap = await db.collection(`orgs/${org}/volunteers`).where("portalUid", "==", uid).get();
  return snap.docs;
}

before(async () => {
  app = initializeApp({ projectId: PROJECT, storageBucket: BUCKET }, "signup-review-tests");
  db = getFirestore(app);
  bucket = getStorage(app).bucket();
  auth = getAuth(app);
  // The refusal scans every organisation: start from an empty database, well under its 200 limit.
  await fetch(
    `http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`,
    { method: "DELETE" },
  );
});

after(async () => {
  if (app) await deleteApp(app);
});

describe("signup review: validation", () => {
  test("aFormInReviewIsLeftAlone", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    await answer(ref, await newAccount());
    const before = await ref.get();
    await sleep(3000);
    const now = await ref.get();
    assert.equal(now.get("status"), "REVIEW");
    assert.ok(now.updateTime.isEqual(before.updateTime));
    assert.equal((await db.collection(`orgs/${org}/volunteers`).get()).size, 0);
  });

  test("aValidatedFormCreatesTheVolunteerAndMarksTheCard", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    const cardRef = await card(org, ref.id);
    const who = await newAccount();
    await answer(ref, who);
    await validate(ref);
    await gone(ref);
    const [volunteer] = await volunteersOf(org, who.uid);
    assert.ok(volunteer);
    const account = (await cardRef.get()).get("noctulist");
    assert.deepEqual({ ...account, at: 0 }, { state: "ACTIVE", formId: ref.id, volunteerId: volunteer.id, at: 0, uid: "" });
    assert.ok(account.at > 0);
  });

  test("aValidatedFormLinksAnExistingVolunteerAndMarksTheCard", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    const cardRef = await card(org, ref.id);
    const who = await newAccount();
    await db.doc(`orgs/${org}/volunteers/existing1`).set({ id: "existing1", name: "Léa", email: who.email, portalUid: "", lastModified: 1 });
    await answer(ref, who);
    await validate(ref);
    await gone(ref);
    assert.equal((await db.doc(`orgs/${org}/volunteers/existing1`).get()).get("portalUid"), who.uid);
    const account = (await cardRef.get()).get("noctulist");
    assert.equal(account.state, "ACTIVE");
    assert.equal(account.volunteerId, "existing1");
  });

  test("aCardThatIsGoneDoesNotBlockTheAccount", async () => {
    const org = await newOrg();
    const ref = await openForm(org, { onboardingPersonId: "goneCard1" });
    const who = await newAccount();
    await answer(ref, who);
    await validate(ref);
    await gone(ref);
    assert.equal((await volunteersOf(org, who.uid)).length, 1);
    assert.equal((await db.doc(`orgs/${org}/onboardingPeople/goneCard1`).get()).exists, false);
  });

  test("aTombstoneIsNotBroughtBack", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    const cardRef = await card(org, ref.id, "DELETED");
    const before = await cardRef.get();
    const who = await newAccount();
    await answer(ref, who);
    await validate(ref);
    await gone(ref);
    assert.equal((await volunteersOf(org, who.uid)).length, 1);
    const after = await cardRef.get();
    assert.ok(after.updateTime.isEqual(before.updateTime));
    assert.equal(after.get("noctulist").state, "FORM_SENT");
  });
});

describe("signup review: refusal", () => {
  test("aRefusedFormLosesItsPhotoItsDocumentAndItsNewAccount", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    const photo = `orgs/${org}/portalSignupPhotos/${ref.id}.jpg`;
    await bucket.file(photo).save(JPEG, { contentType: "image/jpeg", resumable: false });
    await answer(ref, who, { photoPath: photo });
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), false);
    const [exists] = await bucket.file(photo).exists();
    assert.equal(exists, false);
  });

  test("anAccountThatExistedBeforeTheFormIsKept", async () => {
    const org = await newOrg();
    const who = await newAccount();
    await nextSecond();
    const ref = await openForm(org);
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), true);
  });

  test("anAccountLinkedToAGuestIsKept", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    await db.doc(`orgs/${org}/guests/guest1`).set({ nanoId: "guest1", name: "Léa", email: who.email, portalUid: who.uid, lastModified: 1 });
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), true);
  });

  test("anAccountLinkedInAnotherOrganisationIsKept", async () => {
    const org = await newOrg();
    const other = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    await db.doc(`orgs/${other}/volunteerPortal/${who.uid}`).set({ schema: 2, payload: "{}" });
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), true);
  });

  test("anAccountThatIsATeamMemberIsKept", async () => {
    const org = await newOrg();
    const other = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    await db.doc(`orgs/${other}/members/${who.uid}`).set({ role: "door" });
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), true);
  });

  test("anAccountWithAnotherPendingFormIsKept", async () => {
    const org = await newOrg();
    const other = await newOrg();
    const ref = await openForm(org);
    const pending = await openForm(other);
    await nextSecond();
    const who = await newAccount();
    await answer(pending, who);
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), true);
    assert.equal((await pending.get()).get("status"), "REVIEW");
  });

  test("aRefusedFormNeverBecomesAVolunteer", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    await answer(ref, who);
    await refuse(ref);
    await gone(ref);
    await sleep(3000);
    assert.equal((await volunteersOf(org, who.uid)).length, 0);
    assert.equal((await db.doc(`orgs/${org}/volunteerPortal/${who.uid}`).get()).exists, false);
  });

  test("aRefusedFormMarksItsCard", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    const cardRef = await card(org, ref.id);
    await answer(ref, await newAccount());
    await refuse(ref);
    await gone(ref);
    const account = (await cardRef.get()).get("noctulist");
    assert.deepEqual({ ...account, at: 0 }, { state: "REFUSED", formId: ref.id, volunteerId: "", at: 0, uid: "" });
  });

  test("aRefusalIsCleanedEvenWithThePortalOff", async () => {
    const org = await newOrg();
    const ref = await openForm(org);
    await nextSecond();
    const who = await newAccount();
    await answer(ref, who);
    await db.doc(`orgs/${org}/institutionSettings/volunteer_portal_enabled`).set({ value: "false", lastModified: Date.now() });
    await refuse(ref);
    await gone(ref);
    assert.equal(await accountExists(who.uid), false);
  });
});
