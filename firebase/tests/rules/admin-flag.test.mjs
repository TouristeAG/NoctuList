// The isAdmin flag of guests and volunteers. The app reads "true" in any case and any non-zero
// number as admin (FirestoreChangeApplier.boolOf), so a non-admin device must not be able to create
// a profile carrying any of those values. Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { deleteField, doc, setDoc, updateDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o1";
const path = (p) => `orgs/${ORG}/${p}`;

let env;

const staff = (uid) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-noctulist-admin-flag",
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
    await setDoc(doc(db, path("members/member1")), { role: "member", email: "member1@team.example" });
    await setDoc(doc(db, path("members/door1")), { role: "door", email: "door1@team.example" });
    await setDoc(doc(db, path("members/admin1")), { role: "admin", email: "admin1@team.example" });
  });
});

const truthy = [["string true", "true"], ["upper case TRUE", "TRUE"], ["number 1", 1], ["boolean true", true]];
const falsy = [["boolean false", false], ["string false", "false"], ["number 0", 0], ["absent", undefined]];

function profile(isAdmin) {
  const data = { name: "Luca", lastNameAbbreviation: "ROSSI", lastModified: Date.now() };
  if (isAdmin !== undefined) data.isAdmin = isAdmin;
  return data;
}

// The app also reads a profile from its "json" envelope, and a top-level field wins only when it is
// present (FirestoreJsonCodec.snapshotToMap). An envelope sent without the top-level flag could
// carry admin rights the rules never see.
function withEnvelope(isAdmin, envelopeIsAdmin) {
  const data = profile(isAdmin);
  data.json = JSON.stringify({ name: "Luca", lastNameAbbreviation: "ROSSI", isAdmin: envelopeIsAdmin });
  return data;
}

for (const collection of ["volunteers", "guests"]) {
  describe(`${collection} isAdmin in the json envelope`, () => {
    test("memberCannotCreateWithAdminOnlyInTheEnvelope", async () => {
      const db = staff("member1").firestore();
      await assertFails(setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(undefined, true)));
    });
    test("memberCreatesWithEnvelopeAndTopLevelFalse", async () => {
      const db = staff("member1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(false, false)));
    });
    test("memberCannotReplaceProfileWithAdminOnlyInTheEnvelope", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(false, false)));
      const db = staff("member1").firestore();
      await assertFails(setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(undefined, true)));
    });
    test("memberCannotDeleteTheTopLevelFlagUnderAnEnvelope", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(false, false)));
      const db = staff("member1").firestore();
      await assertFails(updateDoc(doc(db, path(`${collection}/p1`)), {
        isAdmin: deleteField(),
        json: JSON.stringify({ name: "Luca", isAdmin: true }),
      }));
    });
    test("memberSavesAdminProfileWithEnvelopeKeepingTheFlag", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(true, true)));
      const db = staff("member1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(true, true)));
    });
    test("adminCreatesWithAdminOnlyInTheEnvelope", async () => {
      const db = staff("admin1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), withEnvelope(undefined, true)));
    });
  });

  describe(`${collection} isAdmin on create`, () => {
    for (const [label, value] of truthy) {
      test(`memberCannotCreateWithIsAdmin ${label}`, async () => {
        const db = staff("member1").firestore();
        await assertFails(setDoc(doc(db, path(`${collection}/p1`)), profile(value)));
      });
      test(`doorDeviceCannotCreateWithIsAdmin ${label}`, async () => {
        const db = staff("door1").firestore();
        await assertFails(setDoc(doc(db, path(`${collection}/p1`)), profile(value)));
      });
    }
    for (const [label, value] of falsy) {
      test(`memberCreatesWithIsAdmin ${label}`, async () => {
        const db = staff("member1").firestore();
        await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), profile(value)));
      });
    }
    test("adminCreatesWithIsAdmin string true", async () => {
      const db = staff("admin1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), profile("true")));
    });
  });

  describe(`${collection} isAdmin on update`, () => {
    for (const [label, value] of truthy) {
      test(`memberCannotTurnProfileAdmin ${label}`, async () => {
        await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile(false)));
        const db = staff("member1").firestore();
        await assertFails(updateDoc(doc(db, path(`${collection}/p1`)), { isAdmin: value }));
      });
    }
    test("memberCannotRemoveAdminRights", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile(true)));
      const db = staff("member1").firestore();
      await assertFails(updateDoc(doc(db, path(`${collection}/p1`)), { isAdmin: false }));
    });
    test("memberEditsAdminProfileKeepingTheFlag", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile(true)));
      const db = staff("member1").firestore();
      await assertSucceeds(updateDoc(doc(db, path(`${collection}/p1`)), { name: "Lucia", isAdmin: true }));
    });
    // Old documents may have no flag, or "false": the app writes a boolean false when it saves them.
    test("memberSavesProfileWithoutFlagAddingFalse", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile(undefined)));
      const db = staff("member1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), profile(false)));
    });
    test("memberSavesProfileWithTextFalseAsBoolean", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile("false")));
      const db = staff("member1").firestore();
      await assertSucceeds(setDoc(doc(db, path(`${collection}/p1`)), profile(false)));
    });
    test("adminTurnsProfileAdmin", async () => {
      await seed(async (db) => setDoc(doc(db, path(`${collection}/p1`)), profile(false)));
      const db = staff("admin1").firestore();
      await assertSucceeds(updateDoc(doc(db, path(`${collection}/p1`)), { isAdmin: true }));
    });
  });
}
