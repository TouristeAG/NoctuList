// Security rules for the Intégration board (onboardingPeople, onboardingConfig, onboardingPrivate). Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, setDoc, updateDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o1";
const path = (p) => `orgs/${ORG}/${p}`;
const PERSON = path("onboardingPeople/p1");
const PROBE = path("onboardingConfig/rulesProbe");
// The keys every card is created with (OnboardingCodec.personToMap).
const fullPerson = (extra = {}) => ({
  schema: 1,
  status: "ACTIVE",
  columnId: "arrival",
  order: 0,
  seen: true,
  createdAt: 1700000000000,
  archivedAt: 0,
  lastModified: 1700000000000,
  source: { kind: "MANUAL", responseId: "", receivedAt: 0 },
  fields: { f_first: "Lea" },
  edited: {},
  checks: {},
  note: "",
  ...extra,
});

let env;

const staff = (uid) =>
  env.authenticatedContext(uid, {
    email: `${uid}@team.example`,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  });
const anon = () => env.unauthenticatedContext();

async function seed(fn) {
  await env.withSecurityRulesDisabled(async (ctx) => fn(ctx.firestore()));
}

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
  await seed(async (db) => {
    await setDoc(doc(db, path("metadata/config")), { createdAt: Date.now() });
    await setDoc(doc(db, path("members/adm")), { role: "admin", email: "adm@team.example" });
    await setDoc(doc(db, path("members/mem")), { role: "member", email: "mem@team.example" });
    await setDoc(doc(db, path("members/door1")), { role: "door", email: "door1@team.example" });
    await setDoc(doc(db, path("members/pos1")), { role: "pos", email: "pos1@team.example" });
    await setDoc(doc(db, PERSON), { schema: 1, columnId: "arrival", name: "Lea", lastModified: 1 });
    await setDoc(doc(db, path("onboardingConfig/board")), { schema: 1, lastModified: 1 });
    await setDoc(doc(db, path("onboardingConfig/intake")), { schema: 1, lastModified: 1 });
    await setDoc(doc(db, path("onboardingConfig/fields")), { schema: 1, lastModified: 1 });
    await setDoc(doc(db, path("onboardingConfig/source")), { schema: 1, lastModified: 1 });
    await setDoc(doc(db, path("onboardingPrivate/webhook")), { schema: 1, lastModified: 1 });
    await setDoc(doc(db, path("venues/v1")), { name: "Room" });
  });
});

describe("onboarding rules", () => {
  test("aMemberReadsAndMovesACard", async () => {
    const db = staff("mem").firestore();
    await assertSucceeds(getDoc(doc(db, PERSON)));
    await assertSucceeds(getDocs(collection(db, path("onboardingPeople"))));
    await assertSucceeds(updateDoc(doc(db, PERSON), { columnId: "talk" }));
  });
  test("anAdminDoesTheSame", async () => {
    const db = staff("adm").firestore();
    await assertSucceeds(getDoc(doc(db, PERSON)));
    await assertSucceeds(getDocs(collection(db, path("onboardingPeople"))));
    await assertSucceeds(setDoc(doc(db, path("onboardingPeople/p2")), fullPerson()));
    await assertSucceeds(updateDoc(doc(db, PERSON), { columnId: "talk" }));
    await assertSucceeds(deleteDoc(doc(db, PERSON)));
  });
  test("aMemberCreatesAndDeletesACard", async () => {
    const db = staff("mem").firestore();
    await assertSucceeds(setDoc(doc(db, path("onboardingPeople/p2")), fullPerson()));
    await assertSucceeds(deleteDoc(doc(db, path("onboardingPeople/p2"))));
    await assertSucceeds(deleteDoc(doc(db, PERSON)));
  });
  test("aCardIsCreatedWholeAndPatchedOnlyWhileItExists", async () => {
    for (const uid of ["adm", "mem"]) {
      const db = staff(uid).firestore();
      // A merge patch on an existing card, as the app sends it.
      await assertSucceeds(setDoc(doc(db, PERSON), { note: "x", lastModified: 1700000000001 }, { merge: true }));
      await assertSucceeds(
        setDoc(doc(db, PERSON), { checks: { k_a: { on: true, at: 1700000000002, by: "Ana" } }, lastModified: 1700000000002 }, { merge: true }),
      );
      // The same patch after the card was deleted elsewhere: refused, no stub is left.
      await assertFails(setDoc(doc(db, path("onboardingPeople/gone")), { note: "x", lastModified: 1 }, { merge: true }));
      await assertFails(setDoc(doc(db, path("onboardingPeople/gone")), { schema: 1, columnId: "arrival" }));
      // A tombstone replaces an existing imported card.
      await assertSucceeds(
        setDoc(doc(db, PERSON), { schema: 1, status: "DELETED", source: { kind: "GOOGLE_FORMS", responseId: "r", receivedAt: 1 }, lastModified: 3 }),
      );
      await assertSucceeds(setDoc(doc(db, path(`onboardingPeople/new-${uid}`)), fullPerson()));
    }
  });
  test("theBoardCanBeCreatedFromScratch", async () => {
    await seed(async (db) => deleteDoc(doc(db, path("onboardingConfig/board"))));
    const mem = staff("mem").firestore();
    await assertSucceeds(
      setDoc(doc(mem, path("onboardingConfig/board")), {
        schema: 1,
        lastModified: 1700000000000,
        columns: [{ id: "c_new", name: "Nouveaux" }],
        arrivalColumnId: "c_new",
        checks: [],
      }),
    );
  });
  test("theRulesProbeIsRefusedToEveryone", async () => {
    for (const ctx of [staff("adm"), staff("mem"), staff("door1"), staff("pos1"), anon()]) {
      const db = ctx.firestore();
      await assertFails(setDoc(doc(db, PROBE), { probe: true }));
      await assertFails(setDoc(doc(db, PROBE), { probe: true }, { merge: true }));
      await assertFails(getDoc(doc(db, PROBE)));
      await assertFails(deleteDoc(doc(db, PROBE)));
    }
    // The board's listener still lists the collection.
    await assertSucceeds(getDocs(collection(staff("adm").firestore(), path("onboardingConfig"))));
    await assertSucceeds(getDocs(collection(staff("mem").firestore(), path("onboardingConfig"))));
  });
  test("aDoorDeviceNeverSeesACard", async () => {
    for (const ctx of [staff("door1"), staff("pos1"), anon()]) {
      const db = ctx.firestore();
      await assertFails(getDoc(doc(db, PERSON)));
      await assertFails(getDocs(collection(db, path("onboardingPeople"))));
      await assertFails(setDoc(doc(db, path("onboardingPeople/p2")), { schema: 1, columnId: "arrival" }));
      await assertFails(updateDoc(doc(db, PERSON), { columnId: "talk" }));
      await assertFails(deleteDoc(doc(db, PERSON)));
    }
  });
  test("aDoorDeviceNeverSeesTheConfig", async () => {
    for (const uid of ["door1", "pos1"]) {
      const db = staff(uid).firestore();
      await assertFails(getDoc(doc(db, path("onboardingConfig/board"))));
      await assertFails(getDoc(doc(db, path("onboardingConfig/fields"))));
      await assertFails(getDoc(doc(db, path("onboardingConfig/intake"))));
      await assertFails(getDoc(doc(db, path("onboardingConfig/source"))));
      await assertFails(setDoc(doc(db, path("onboardingConfig/board")), { schema: 1 }));
    }
    await assertFails(getDoc(doc(anon().firestore(), path("onboardingConfig/board"))));
  });
  test("aMemberReadsAllTheConfig", async () => {
    const db = staff("mem").firestore();
    for (const id of ["board", "intake", "fields", "source"]) {
      await assertSucceeds(getDoc(doc(db, path(`onboardingConfig/${id}`))));
    }
    await assertSucceeds(getDocs(collection(db, path("onboardingConfig"))));
  });
  test("aMemberEditsTheBoardButNotTheFields", async () => {
    const mem = staff("mem").firestore();
    await assertSucceeds(setDoc(doc(mem, path("onboardingConfig/board")), { schema: 1, lastModified: 2 }));
    await assertSucceeds(setDoc(doc(mem, path("onboardingConfig/intake")), { schema: 1, lastModified: 2 }));
    await assertFails(setDoc(doc(mem, path("onboardingConfig/fields")), { schema: 1, lastModified: 2 }));
    await assertFails(setDoc(doc(mem, path("onboardingConfig/source")), { schema: 1, lastModified: 2 }));
    await assertFails(updateDoc(doc(mem, path("onboardingConfig/fields")), { lastModified: 2 }));
    await assertFails(deleteDoc(doc(mem, path("onboardingConfig/fields"))));
    await assertFails(setDoc(doc(mem, path("onboardingConfig/other")), { schema: 1 }));
    const adm = staff("adm").firestore();
    await assertSucceeds(setDoc(doc(adm, path("onboardingConfig/fields")), { schema: 1, lastModified: 3 }));
    await assertSucceeds(setDoc(doc(adm, path("onboardingConfig/source")), { schema: 1, lastModified: 3 }));
  });
  test("aMemberReadsTheServerNoteButCannotWriteIt", async () => {
    const SERVER = path("onboardingConfig/server");
    await seed(async (db) => setDoc(doc(db, SERVER), { schema: 1, lastModified: 1, runAt: 1, account: "sa@p.iam.gserviceaccount.com", hook: true }));
    const mem = staff("mem").firestore();
    await assertSucceeds(getDoc(doc(mem, SERVER)));
    await assertFails(setDoc(doc(mem, SERVER), { schema: 1, lastModified: 2, runAt: 2 }));
    await assertFails(getDoc(doc(staff("door1").firestore(), SERVER)));
  });
  test("onlyAnOrgAdminTouchesThePrivateCollection", async () => {
    const WH = path("onboardingPrivate/webhook");
    for (const uid of ["door1", "pos1"]) {
      await assertFails(getDoc(doc(staff(uid).firestore(), WH)));
    }
    const mem = staff("mem").firestore();
    await assertFails(getDoc(doc(mem, WH)));
    await assertFails(getDocs(collection(mem, path("onboardingPrivate"))));
    await assertFails(setDoc(doc(mem, WH), { schema: 1, lastModified: 2 }));
    await assertFails(deleteDoc(doc(mem, WH)));
    const adm = staff("adm").firestore();
    await assertSucceeds(getDoc(doc(adm, WH)));
    await assertSucceeds(getDocs(collection(adm, path("onboardingPrivate"))));
    await assertSucceeds(setDoc(doc(adm, WH), { schema: 1, lastModified: 2 }));
    await assertSucceeds(deleteDoc(doc(adm, WH)));
  });
  test("theGeneralRuleNoLongerCoversTheseCollections", async () => {
    const door = staff("door1").firestore();
    await assertFails(getDocs(collection(door, path("onboardingPrivate"))));
    await assertFails(getDocs(collection(door, path("onboardingPeople"))));
    await assertFails(getDocs(collection(door, path("onboardingConfig"))));
    await assertSucceeds(getDoc(doc(door, path("venues/v1"))));
  });
});
