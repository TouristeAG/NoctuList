// Rules 27: a volunteer form waiting for validation (REVIEW), validated or refused by admins only.
// Run with `npm run test:rules` (Firebase emulators).
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, serverTimestamp, setDoc, updateDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "org-r";
const DAY = 24 * 60 * 60 * 1000;
const path = (p) => `orgs/${ORG}/${p}`;
const form = (id) => path(`volunteerSignupForms/${id}`);
const OPEN_REVIEW = "formReviewAsked001";
const OPEN_PLAIN = "formPlainOpen00002";
const OPEN_GUEST = "formGuestOpen00003";
const IN_REVIEW = "formInReview000004";
const REFUSED = "formRefused0000005";
const SUBMITTED = "formSubmitted00006";
const EXPIRED = "formExpired0000007";
const PREFILL = { firstName: "Léa", lastName: "Martin", email: "lea@mail.example", phone: "", dateOfBirth: "", gender: "" };
const EMPTY_PREFILL = { firstName: "", lastName: "", email: "", phone: "", dateOfBirth: "", gender: "" };

let env;

const staff = (uid) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });
const portal = (uid = "vol1") =>
  env.authenticatedContext(uid, {
    email: `${uid}@mail.example`,
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  });
const anon = () => env.unauthenticatedContext();

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

function answer(uid = "vol1", overrides = {}) {
  return {
    status: "SUBMITTED",
    submittedUid: uid,
    email: `${uid}@mail.example`,
    firstName: "Léa",
    lastName: "Martin",
    phone: "+41 79 123 45 67",
    dateOfBirth: "1998-04-12",
    gender: "FEMALE",
    photoPath: "",
    consent: true,
    lang: "fr",
    submittedAt: serverTimestamp(),
    lastModified: Date.now(),
    ...overrides,
  };
}

function guestAnswer(uid = "vol1", overrides = {}) {
  const { dateOfBirth, gender, ...rest } = answer(uid);
  return { ...rest, ...overrides };
}

const pending = (extra = {}) => ({
  formId: IN_REVIEW, status: "REVIEW", expiresAtMillis: Date.now() + 7 * DAY, photosEnabled: false,
  reviewRequired: true, prefill: PREFILL, onboardingPersonId: "p1",
  submittedUid: "vol1", email: "vol1@mail.example", firstName: "Léa", lastName: "Martin",
  createdAt: 1700000000000, lastModified: 1,
  ...extra,
});

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  const now = Date.now();
  await seed(async (db) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: now });
    await setDoc(doc(db, path("members/adm")), { role: "admin", email: "adm@team.example" });
    await setDoc(doc(db, path("members/mem")), { role: "member", email: "mem@team.example" });
    await setDoc(doc(db, path("members/door1")), { role: "door", email: "door1@team.example" });
    await setDoc(doc(db, path("institutionSettings/volunteer_portal_enabled")), { value: "true", lastModified: now });
    await setDoc(doc(db, path("institutionSettings/guest_portal_enabled")), { value: "true", lastModified: now });
    const open = { status: "OPEN", expiresAtMillis: now + 7 * DAY, photosEnabled: false, createdAt: now, lastModified: now };
    await setDoc(doc(db, form(OPEN_REVIEW)), { ...open, formId: OPEN_REVIEW, reviewRequired: true, prefill: PREFILL, onboardingPersonId: "p1" });
    await setDoc(doc(db, form(OPEN_PLAIN)), { ...open, formId: OPEN_PLAIN });
    await setDoc(doc(db, form(OPEN_GUEST)), { ...open, formId: OPEN_GUEST, holderType: "GUEST", reviewRequired: true });
    await setDoc(doc(db, form(IN_REVIEW)), pending());
    await setDoc(doc(db, form(REFUSED)), pending({ formId: REFUSED, status: "REFUSED", refusedAt: now, prefill: EMPTY_PREFILL }));
    await setDoc(doc(db, form(SUBMITTED)), pending({ formId: SUBMITTED, status: "SUBMITTED", reviewRequired: false }));
    await setDoc(doc(db, form(EXPIRED)), { ...open, formId: EXPIRED, expiresAtMillis: now - 1000 });
  });
});

describe("signup review rules", () => {
  test("thePageMustAnswerReviewExactlyWhenAsked", async () => {
    const db = portal("vol1").firestore();
    await assertFails(updateDoc(doc(db, form(OPEN_REVIEW)), answer("vol1")));
    await assertSucceeds(updateDoc(doc(db, form(OPEN_REVIEW)), answer("vol1", { status: "REVIEW" })));
    await assertFails(updateDoc(doc(db, form(OPEN_PLAIN)), answer("vol1", { status: "REVIEW" })));
    await assertSucceeds(updateDoc(doc(db, form(OPEN_PLAIN)), answer("vol1")));
    await assertFails(updateDoc(doc(db, form(OPEN_GUEST)), guestAnswer("vol1", { status: "REVIEW" })));
    await assertSucceeds(updateDoc(doc(db, form(OPEN_GUEST)), guestAnswer("vol1")));
  });

  test("thePageCannotTouchWhatTheAppWrote", async () => {
    const ref = doc(portal("vol1").firestore(), form(OPEN_REVIEW));
    const review = { status: "REVIEW" };
    await assertFails(updateDoc(ref, answer("vol1", { ...review, prefill: EMPTY_PREFILL })));
    await assertFails(updateDoc(ref, answer("vol1", { ...review, reviewRequired: false })));
    await assertFails(updateDoc(ref, answer("vol1", { ...review, onboardingPersonId: "p2" })));
    await assertFails(updateDoc(ref, answer("vol1", { ...review, reviewedAt: Date.now() })));
  });

  test("aVisitorReadsOneOpenFormAndNoOther", async () => {
    const db = anon().firestore();
    const snap = await assertSucceeds(getDoc(doc(db, form(OPEN_REVIEW))));
    if (snap.data().prefill?.firstName !== "Léa") throw new Error("prefill not readable");
    await assertFails(getDoc(doc(db, form(IN_REVIEW))));
    await assertFails(getDocs(collection(db, path("volunteerSignupForms"))));
  });

  test("anAdminAndAMemberValidateAndRefuse", async () => {
    for (const uid of ["adm", "mem"]) {
      await seed((db) => setDoc(doc(db, form(IN_REVIEW)), pending()));
      const ref = doc(staff(uid).firestore(), form(IN_REVIEW));
      await assertSucceeds(setDoc(ref,
        { status: "SUBMITTED", reviewedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true }));
      await seed((db) => setDoc(doc(db, form(IN_REVIEW)), pending()));
      await assertSucceeds(setDoc(ref,
        { status: "REFUSED", refusedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true }));
    }
  });

  test("aDoorDeviceCannotValidateRefuseOrDeleteAPendingForm", async () => {
    const db = staff("door1").firestore();
    const ref = doc(db, form(IN_REVIEW));
    await assertFails(setDoc(ref,
      { status: "SUBMITTED", reviewedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true }));
    await assertFails(setDoc(ref,
      { status: "REFUSED", refusedAt: Date.now(), prefill: EMPTY_PREFILL, lastModified: Date.now() }, { merge: true }));
    await assertFails(deleteDoc(ref));
    await assertFails(deleteDoc(doc(db, form(REFUSED))));
  });

  test("aReviewCannotRewriteTheAnswer", async () => {
    const ref = doc(staff("mem").firestore(), form(IN_REVIEW));
    const refuse = { status: "REFUSED", refusedAt: Date.now(), lastModified: Date.now() };
    await assertFails(updateDoc(ref, { ...refuse, submittedUid: "someoneElse" }));
    await assertFails(updateDoc(ref, { ...refuse, email: "other@mail.example" }));
    await assertFails(updateDoc(ref, { ...refuse, createdAt: 1 }));
  });

  test("nobodyMarksAnOpenFormRefusedOrInReview", async () => {
    for (const uid of ["mem", "door1"]) {
      const db = staff(uid).firestore();
      await assertFails(updateDoc(doc(db, form(OPEN_PLAIN)), { status: "REFUSED", lastModified: Date.now() }));
      await assertFails(updateDoc(doc(db, form(OPEN_PLAIN)), { status: "REVIEW", lastModified: Date.now() }));
      for (const status of ["REVIEW", "REFUSED"]) {
        await assertFails(setDoc(doc(db, form(`newForm${status}${uid}`)), {
          formId: `newForm${status}${uid}`, status, expiresAtMillis: Date.now() + DAY, submittedUid: "vol9", lastModified: 1,
        }));
      }
    }
  });

  test("aRefusedFormCanOnlyBeDeletedByAnAdminOrAMember", async () => {
    await assertFails(updateDoc(doc(staff("adm").firestore(), form(REFUSED)), { lastModified: Date.now() }));
    await assertSucceeds(deleteDoc(doc(staff("mem").firestore(), form(REFUSED))));
  });

  test("aDoorDeviceCannotTieAFormToACardOrAskForAReview", async () => {
    const door = staff("door1").firestore();
    await assertFails(updateDoc(doc(door, form(OPEN_PLAIN)), { onboardingPersonId: "person1", lastModified: Date.now() }));
    await assertFails(updateDoc(doc(door, form(OPEN_PLAIN)), { reviewRequired: true, lastModified: Date.now() }));
    await assertFails(updateDoc(doc(door, form(OPEN_REVIEW)), { reviewRequired: false, lastModified: Date.now() }));
    const adm = staff("adm").firestore();
    await assertSucceeds(updateDoc(doc(adm, form(OPEN_PLAIN)), { onboardingPersonId: "person1", lastModified: Date.now() }));
    await assertSucceeds(updateDoc(doc(adm, form(OPEN_PLAIN)), { reviewRequired: true, lastModified: Date.now() }));
  });

  test("theOldFlowsStillWork", async () => {
    const door = staff("door1").firestore();
    await assertSucceeds(setDoc(doc(door, form("brandNewForm000008")), {
      formId: "brandNewForm000008", status: "OPEN", expiresAtMillis: Date.now() + DAY, photosEnabled: false, lastModified: 1,
    }));
    await assertSucceeds(updateDoc(doc(door, form(SUBMITTED)), { status: "PROCESSING", lastModified: Date.now() }));
    await assertSucceeds(deleteDoc(doc(door, form(SUBMITTED))));
    await assertSucceeds(deleteDoc(doc(door, form(EXPIRED))));
    const mem = staff("mem").firestore();
    await assertSucceeds(updateDoc(doc(mem, form(OPEN_PLAIN)), { status: "CANCELLED", prefill: EMPTY_PREFILL, lastModified: Date.now() }));
    await assertSucceeds(deleteDoc(doc(mem, form(OPEN_PLAIN))));
  });

  test("theProbeIsRefusedToEveryoneAndReadable", async () => {
    for (const uid of ["adm", "mem", "door1"]) {
      await assertFails(setDoc(doc(staff(uid).firestore(), form("rulesProbe")), { probe: true, status: "PROBE" }));
    }
    const snap = await assertSucceeds(getDoc(doc(staff("mem").firestore(), form("rulesProbe"))));
    if (snap.exists()) throw new Error("probe should be missing");
    await assertSucceeds(getDoc(doc(staff("adm").firestore(), form("rulesProbe"))));
  });
});
