// Security rules for the PhotoBooth shared photo records and download links. Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, setDoc, updateDoc } from "firebase/firestore";

const here = (p) => fileURLToPath(new URL(p, import.meta.url));
const ORG = "o1";
const DAY = 24 * 60 * 60 * 1000;
const path = (p) => `orgs/${ORG}/${p}`;
const PHOTO_ID = "abcdefghijklmnopqrstu"; // 21 characters
const LINK_ID = "abcdefghijklmnopqrstuvwx"; // 24 characters
const PHOTO = path(`photoBoothPhotos/${PHOTO_ID}`);
const LINK = path(`photoBoothLinks/${LINK_ID}`);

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

const photo = (over = {}) => ({
  schema: 1,
  takenAtMillis: Date.now(),
  mode: "STRIP",
  look: "",
  width: 1200,
  height: 1800,
  sizeBytes: 345678.0,
  openUntil: Date.now() + 7 * DAY,
  createdAtMillis: Date.now(),
  ...over,
});
const link = (over = {}) => ({
  schema: 1,
  status: "OPEN",
  createdAtMillis: Date.now(),
  expiresAtMillis: Date.now() + 7 * DAY,
  bucket: "demo-bucket",
  orgName: "Asso",
  photos: [{ id: "p1", w: 1200, h: 1800 }],
  ...over,
});
const without = (o, k) => {
  const c = { ...o };
  delete c[k];
  return c;
};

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
    await setDoc(doc(db, path("members/admin1")), { role: "admin", email: "admin1@team.example" });
    await setDoc(doc(db, path("members/staff1")), { role: "member", email: "staff1@team.example" });
  });
});

describe("photoBoothPhotos", () => {
  test("memberCreatesValidRecord", async () => {
    await assertSucceeds(setDoc(doc(staff("staff1").firestore(), PHOTO), photo()));
  });
  test("recordWithJsonStringIsAccepted", async () => {
    await assertSucceeds(setDoc(doc(staff("staff1").firestore(), PHOTO), photo({ json: "{}" })));
  });
  test("memberCannotReadListUpdateOrDelete", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    const db = staff("staff1").firestore();
    await assertFails(getDoc(doc(db, PHOTO)));
    await assertFails(getDocs(collection(db, path("photoBoothPhotos"))));
    await assertFails(updateDoc(doc(db, PHOTO), { look: "x" }));
    await assertFails(deleteDoc(doc(db, PHOTO)));
  });
  test("adminCanGetListUpdateDelete", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    const db = staff("admin1").firestore();
    await assertSucceeds(getDoc(doc(db, PHOTO)));
    await assertSucceeds(getDocs(collection(db, path("photoBoothPhotos"))));
    await assertSucceeds(updateDoc(doc(db, PHOTO), { look: "x" }));
    await assertSucceeds(deleteDoc(doc(db, PHOTO)));
  });
  test("outsiderCanDoNothing", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    const db = staff("outsider").firestore();
    await assertFails(setDoc(doc(db, path("photoBoothPhotos/zbcdefghijklmnopqrstu")), photo()));
    await assertFails(getDoc(doc(db, PHOTO)));
    await assertFails(getDocs(collection(db, path("photoBoothPhotos"))));
    await assertFails(updateDoc(doc(db, PHOTO), { look: "x" }));
    await assertFails(deleteDoc(doc(db, PHOTO)));
  });
  test("anonymousCanDoNothing", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    const db = anon().firestore();
    await assertFails(setDoc(doc(db, path("photoBoothPhotos/zbcdefghijklmnopqrstu")), photo()));
    await assertFails(getDoc(doc(db, PHOTO)));
    await assertFails(getDocs(collection(db, path("photoBoothPhotos"))));
    await assertFails(updateDoc(doc(db, PHOTO), { look: "x" }));
    await assertFails(deleteDoc(doc(db, PHOTO)));
  });
  describe("refusedCreates", () => {
    const cases = {
      wrongIdLength: [`photoBoothPhotos/${PHOTO_ID}x`, photo()],
      extraKey: [`photoBoothPhotos/${PHOTO_ID}`, photo({ extra: 1 })],
      missingKey: [`photoBoothPhotos/${PHOTO_ID}`, without(photo(), "height")],
      openUntilInThePast: [`photoBoothPhotos/${PHOTO_ID}`, photo({ openUntil: Date.now() - 1000 })],
      openUntil32DaysAhead: [`photoBoothPhotos/${PHOTO_ID}`, photo({ openUntil: Date.now() + 32 * DAY })],
      schema2: [`photoBoothPhotos/${PHOTO_ID}`, photo({ schema: 2 })],
    };
    for (const [name, [p, data]] of Object.entries(cases)) {
      test(name, async () => {
        await assertFails(setDoc(doc(staff("staff1").firestore(), path(p)), data));
      });
    }
  });
});

describe("photoBoothLinks", () => {
  test("memberCreatesValidLink", async () => {
    await assertSucceeds(setDoc(doc(staff("staff1").firestore(), LINK), link()));
    await assertSucceeds(setDoc(doc(staff("staff1").firestore(), path(`photoBoothLinks/${"Z".repeat(24)}`)), link({ json: "{}" })));
  });
  test("anonymousGetsOpenLink", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    await assertSucceeds(getDoc(doc(anon().firestore(), LINK)));
  });
  test("anonymousGetFailsWhenExpiredClosedOrUnknown", async () => {
    await seed(async (db) => {
      await setDoc(doc(db, LINK), link({ expiresAtMillis: Date.now() - 1000 }));
      await setDoc(doc(db, path("photoBoothLinks/closedLinkAAAAAAAAAAAA")), link({ status: "CLOSED" }));
    });
    const db = anon().firestore();
    await assertFails(getDoc(doc(db, LINK)));
    await assertFails(getDoc(doc(db, path("photoBoothLinks/closedLinkAAAAAAAAAAAA"))));
    await assertFails(getDoc(doc(db, path("photoBoothLinks/unknownLinkAAAAAAAAAAAA"))));
  });
  test("nobodyButAdminCanListEvenWhenAllOpen", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    await assertFails(getDocs(collection(anon().firestore(), path("photoBoothLinks"))));
    await assertFails(getDocs(collection(staff("staff1").firestore(), path("photoBoothLinks"))));
    await assertFails(getDocs(collection(staff("outsider").firestore(), path("photoBoothLinks"))));
    await assertSucceeds(getDocs(collection(staff("admin1").firestore(), path("photoBoothLinks"))));
  });
  test("memberGetFollowsTheOpenRuleOnly", async () => {
    await seed(async (db) => {
      await setDoc(doc(db, LINK), link());
      await setDoc(doc(db, path("photoBoothLinks/closedLinkAAAAAAAAAAAA")), link({ status: "CLOSED" }));
    });
    const db = staff("staff1").firestore();
    await assertSucceeds(getDoc(doc(db, LINK)));
    await assertFails(getDoc(doc(db, path("photoBoothLinks/closedLinkAAAAAAAAAAAA"))));
  });
  test("memberCannotUpdateOrDelete", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    const db = staff("staff1").firestore();
    await assertFails(updateDoc(doc(db, LINK), { status: "CLOSED" }));
    await assertFails(deleteDoc(doc(db, LINK)));
  });
  test("adminCanUpdateToClosedAndDelete", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    const db = staff("admin1").firestore();
    await assertSucceeds(getDoc(doc(db, LINK)));
    await assertSucceeds(updateDoc(doc(db, LINK), { status: "CLOSED" }));
    await assertSucceeds(getDoc(doc(db, LINK))); // admin reads a closed link
    await assertSucceeds(deleteDoc(doc(db, LINK)));
  });
  describe("refusedCreates", () => {
    const photos = (n) => Array.from({ length: n }, (_, i) => ({ id: `p${i}`, w: 1, h: 1 }));
    const cases = {
      photos21: [LINK_ID, link({ photos: photos(21) })],
      photosEmpty: [LINK_ID, link({ photos: [] })],
      statusClosed: [LINK_ID, link({ status: "CLOSED" })],
      id23Chars: [LINK_ID.slice(0, 23), link()],
      idWithDash: [LINK_ID.slice(0, 23) + "-", link()],
      expiry32DaysAhead: [LINK_ID, link({ expiresAtMillis: Date.now() + 32 * DAY })],
      expiryInThePast: [LINK_ID, link({ expiresAtMillis: Date.now() - 1000 })],
      extraKey: [LINK_ID, link({ extra: 1 })],
      missingKey: [LINK_ID, without(link(), "orgName")],
      schema2: [LINK_ID, link({ schema: 2 })],
    };
    for (const [name, [id, data]] of Object.entries(cases)) {
      test(name, async () => {
        await assertFails(setDoc(doc(staff("staff1").firestore(), path(`photoBoothLinks/${id}`)), data));
      });
    }
    test("anonymousCannotCreate", async () => {
      await assertFails(setDoc(doc(anon().firestore(), LINK), link()));
    });
  });
});

describe("regression: other collections unchanged", () => {
  test("memberStillReadsAndWritesGuests", async () => {
    const db = staff("staff1").firestore();
    await assertSucceeds(setDoc(doc(db, path("guests/x")), { name: "G" }));
    await assertSucceeds(getDoc(doc(db, path("guests/x"))));
  });
  test("memberStillReadsInstitutionSettings", async () => {
    await seed((db) => setDoc(doc(db, path("institutionSettings/x")), { value: "1" }));
    await assertSucceeds(getDoc(doc(staff("staff1").firestore(), path("institutionSettings/x"))));
  });
  test("aMemberStillReadsTheOrganisationDocumentItself", async () => {
    await seed((db) => setDoc(doc(db, `orgs/${ORG}`), { name: "Org" }));
    await assertSucceeds(getDoc(doc(staff("staff1").firestore(), `orgs/${ORG}`)));
  });
  test("memberStillListsANestedSubcollection", async () => {
    await seed((db) => setDoc(doc(db, path("guests/x/sub/y")), { v: 1 }));
    await assertSucceeds(getDocs(collection(staff("staff1").firestore(), path("guests/x/sub"))));
    await assertSucceeds(getDoc(doc(staff("staff1").firestore(), path("guests/x/sub/y"))));
  });
});
