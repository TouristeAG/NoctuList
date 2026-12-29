// Security rules for the door entries record (orgs/{org}/entries). Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { deleteDoc, doc, getDoc, setDoc, updateDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o1";
const path = (p) => `orgs/${ORG}/${p}`;
const ENTRY = path("entries/e1");

let env;

const staff = (uid) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });

const entry = (extra = {}) => ({
  orgId: ORG,
  day: "2026-12-28",
  at: Date.now(),
  kind: "VOLUNTEER",
  personId: "vol1",
  personName: "Luca Rossi",
  people: 2,
  reason: "FREE_ENTRY",
  via: "QR",
  venueName: "",
  jobId: "",
  deviceId: "d1",
  byEmail: "staff1@team.example",
  repeat: false,
  ...extra,
});

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist-entries",
    firestore: { rules: readFileSync(here("../firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed(async (db) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: Date.now() });
    await setDoc(doc(db, path("members/staff1")), { role: "door", email: "staff1@team.example" });
    await setDoc(doc(db, path("members/admin1")), { role: "admin", email: "admin1@team.example" });
  });
});

describe("entries", () => {
  test("memberCreatesAndReadsEntry", async () => {
    const db = staff("staff1").firestore();
    await assertSucceeds(setDoc(doc(db, ENTRY), entry()));
    await assertSucceeds(getDoc(doc(db, ENTRY)));
  });

  test("outsiderCannotReadOrCreate", async () => {
    const db = staff("stranger").firestore();
    await assertFails(setDoc(doc(db, ENTRY), entry()));
    await seed(async (admin) => setDoc(doc(admin, ENTRY), entry()));
    await assertFails(getDoc(doc(db, ENTRY)));
  });

  test("peopleMustBeAnIntFrom1To50", async () => {
    const db = staff("staff1").firestore();
    await assertFails(setDoc(doc(db, path("entries/zero")), entry({ people: 0 })));
    await assertFails(setDoc(doc(db, path("entries/many")), entry({ people: 51 })));
    await assertFails(setDoc(doc(db, path("entries/half")), entry({ people: 1.5 })));
    await assertFails(setDoc(doc(db, path("entries/text")), entry({ people: "2" })));
    await assertSucceeds(setDoc(doc(db, path("entries/fifty")), entry({ people: 50 })));
  });

  test("requiredFieldsHaveTheirTypes", async () => {
    const db = staff("staff1").firestore();
    await assertFails(setDoc(doc(db, path("entries/a")), entry({ personId: "" })));
    await assertFails(setDoc(doc(db, path("entries/b")), entry({ day: 20261228 })));
    await assertFails(setDoc(doc(db, path("entries/c")), entry({ at: "now" })));
    await assertFails(setDoc(doc(db, path("entries/d")), entry({ kind: null })));
  });

  test("noOneUpdatesAnEntry", async () => {
    await seed(async (admin) => setDoc(doc(admin, ENTRY), entry()));
    await assertFails(updateDoc(doc(staff("staff1").firestore(), ENTRY), { people: 3 }));
    await assertFails(updateDoc(doc(staff("admin1").firestore(), ENTRY), { people: 3 }));
    // A second set on an existing id is an update too: an offline retry never doubles an entry.
    await assertFails(setDoc(doc(staff("staff1").firestore(), ENTRY), entry({ people: 3 })));
  });

  test("onlyAnAdminDeletes", async () => {
    await seed(async (admin) => setDoc(doc(admin, ENTRY), entry()));
    await assertFails(deleteDoc(doc(staff("staff1").firestore(), ENTRY)));
    await assertSucceeds(deleteDoc(doc(staff("admin1").firestore(), ENTRY)));
  });
});
