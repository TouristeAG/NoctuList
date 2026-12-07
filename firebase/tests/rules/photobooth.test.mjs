// Security rules for the PhotoBooth shared photo records and download links. Run with `npm run test:rules`.
import { after, before, beforeEach, describe, test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { collection, deleteDoc, doc, getDoc, getDocs, setDoc, updateDoc } from "firebase/firestore";
import { deleteObject, getBytes, getMetadata, listAll, ref, updateMetadata, uploadBytes } from "firebase/storage";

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
    storage: { rules: readFileSync(here("../storage.rules"), "utf8"), host: "127.0.0.1", port: 9199 },
  });
});
after(async () => {
  await env?.cleanup();
});
beforeEach(async () => {
  await env.clearFirestore();
  await env.clearStorage();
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
  test("anAdminZeroesARecord", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    const db = staff("admin1").firestore();
    await assertSucceeds(setDoc(doc(db, PHOTO), { openUntil: 0, closedAtMillis: Date.now() }, { merge: true }));
    await assertSucceeds(getDoc(doc(db, PHOTO)));
  });
  test("aMemberCannotZeroARecord", async () => {
    await seed((db) => setDoc(doc(db, PHOTO), photo()));
    await assertFails(setDoc(doc(staff("staff1").firestore(), PHOTO), { openUntil: 0 }, { merge: true }));
  });

  describe("the group's answer about the use of a photo", () => {
    const merge = (who, data) => setDoc(doc(staff(who).firestore(), PHOTO), data, { merge: true });
    test("aMemberWritesYesOrNoOnAFreshRecord", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo()));
      await assertSucceeds(merge("staff1", { use: "yes" }));
      await seed((db) => setDoc(doc(db, PHOTO), photo()));
      await assertSucceeds(merge("staff1", { use: "no" }));
    });
    test("theSameAnswerMayBeWrittenAgain", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo({ use: "no" })));
      await assertSucceeds(merge("staff1", { use: "no" }));
    });
    test("aMemberCannotChangeAnAnswer", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo({ use: "no" })));
      await assertFails(merge("staff1", { use: "yes" }));
    });
    test("aMemberCannotWriteAnotherValueOrAnotherField", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo()));
      await assertFails(merge("staff1", { use: "maybe" }));
      await assertFails(merge("staff1", { use: true }));
      await assertFails(merge("staff1", { use: "yes", look: "x" }));
      await assertFails(merge("staff1", { use: "yes", openUntil: Date.now() + 30 * DAY }));
    });
    test("aMemberCannotAnswerForAnOldRecord", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo({ createdAtMillis: Date.now() - 3 * 60 * 60 * 1000 })));
      await assertFails(merge("staff1", { use: "yes" }));
    });
    test("anAnswerDoesNotCreateARecord", async () => {
      await assertFails(merge("staff1", { use: "yes" }));
    });
    test("outsidersAndAnonymousCannotAnswer", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo()));
      await assertFails(merge("outsider", { use: "yes" }));
      await assertFails(setDoc(doc(anon().firestore(), PHOTO), { use: "yes" }, { merge: true }));
    });
    test("aRecordCannotBeCreatedWithAnAnswer", async () => {
      await assertFails(setDoc(doc(staff("staff1").firestore(), PHOTO), photo({ use: "yes" })));
    });
    test("anAdminMayCorrectAnAnswer", async () => {
      await seed((db) => setDoc(doc(db, PHOTO), photo({ use: "no" })));
      await assertSucceeds(merge("admin1", { use: "yes" }));
    });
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
  test("anAdminClosesALinkAndTheVisitorIsRefused", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    await assertSucceeds(getDoc(doc(anon().firestore(), LINK)));
    await assertSucceeds(
      setDoc(doc(staff("admin1").firestore(), LINK), { status: "CLOSED", closedAtMillis: Date.now() }, { merge: true }),
    );
    await assertFails(getDoc(doc(anon().firestore(), LINK)));
  });
  test("aMemberCannotCloseALink", async () => {
    await seed((db) => setDoc(doc(db, LINK), link()));
    await assertFails(
      setDoc(doc(staff("staff1").firestore(), LINK), { status: "CLOSED", closedAtMillis: Date.now() }, { merge: true }),
    );
    await assertSucceeds(getDoc(doc(anon().firestore(), LINK)));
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

describe("the exclusion of the catch-all read", () => {
  test("anIdWithALineBreakDoesNotEscapeIt", async () => {
    // Only the Admin SDK could create such an id; the record must stay admin-only all the same.
    const odd = "abcdefghij\nklmnopqrs";
    await seed(async (db) => {
      await setDoc(doc(db, path(`photoBoothPhotos/${odd}`)), photo());
      await setDoc(doc(db, path(`photoBoothPhotos/${PHOTO_ID}/sub/a\nb`)), { v: 1 });
    });
    const db = staff("staff1").firestore();
    await assertFails(getDoc(doc(db, path(`photoBoothPhotos/${odd}`))));
    await assertFails(getDoc(doc(db, path(`photoBoothPhotos/${PHOTO_ID}/sub/a\nb`))));
    await assertSucceeds(getDoc(doc(staff("admin1").firestore(), path(`photoBoothPhotos/${odd}`))));
  });

  test("membersGetAPendingMailByIdButNeverListTheOutbox", async () => {
    const mail = {
      schema: 1, status: "PENDING", to: "lea@mail.example", raw: "From: x@y.example\r\n\r\nbody",
      fromName: "Asso", createdBy: "staff1", createdAt: Date.now(),
    };
    await seed((db) => setDoc(doc(db, path("mailOutbox/m1")), mail));
    for (const uid of ["staff1", "admin1"]) {
      const db = staff(uid).firestore();
      await assertSucceeds(getDoc(doc(db, path("mailOutbox/m1"))));
      await assertFails(getDocs(collection(db, path("mailOutbox"))));
    }
    await assertSucceeds(setDoc(doc(staff("staff1").firestore(), path("mailOutbox/m2")), mail));
    await assertSucceeds(deleteDoc(doc(staff("staff1").firestore(), path("mailOutbox/m2"))));
  });
});

describe("storage", () => {
  const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0x10, 0x4a, 0x46, 0x49, 0x46]);
  const FILE = `${PHOTO_ID}.jpg`;
  const THUMB = `${PHOTO_ID}_t.jpg`;
  const file = (name = FILE) => `orgs/${ORG}/photoBooth/${name}`;
  const folder = () => `orgs/${ORG}/photoBooth`;
  const upMeta = (openUntil, over = {}) => ({
    contentType: "image/jpeg",
    ...(openUntil === undefined ? {} : { customMetadata: { openUntil: String(openUntil) } }),
    ...over,
  });
  const hour = () => Date.now() + 60 * 60 * 1000;
  const upload = (ctx, name, meta) => uploadBytes(ref(ctx.storage(), file(name)), jpeg, meta);
  const seedPhotoDoc = (id = PHOTO_ID, org = ORG, over = {}) =>
    seed((db) => setDoc(doc(db, `orgs/${org}/photoBoothPhotos/${id}`), photo(over)));
  const seedFile = (openUntil, name = FILE) =>
    env.withSecurityRulesDisabled((ctx) => uploadBytes(ref(ctx.storage(), file(name)), jpeg, upMeta(openUntil)));

  beforeEach(async () => {
    // Objects survive between tests here (a leftover file made the next upload an overwrite), so remove the two names by hand.
    await env.withSecurityRulesDisabled(async (ctx) => {
      for (const name of [FILE, THUMB]) await deleteObject(ref(ctx.storage(), file(name))).catch(() => {});
    });
    await seedPhotoDoc();
  });

  describe("member uploads", () => {
    test("photoAndThumbnailAreAccepted", async () => {
      const m = staff("staff1");
      await assertSucceeds(upload(m, FILE, upMeta(hour())));
      await assertSucceeds(upload(m, THUMB, upMeta(hour())));
    });
    test("theAppsCacheControlIsAcceptedAndAnAdminStillClosesTheFile", async () => {
      const noStore = { cacheControl: "private, max-age=0, no-store" };
      await assertSucceeds(upload(staff("staff1"), FILE, upMeta(hour(), noStore)));
      const fileRef = ref(staff("admin1").storage(), file(FILE));
      await assertSucceeds(updateMetadata(fileRef, { customMetadata: { openUntil: "0" } }));
      assert.equal((await getMetadata(fileRef)).cacheControl, noStore.cacheControl);
      await assertFails(getBytes(ref(anon().storage(), file(FILE))));
    });
    test("justUnderThirtyOneDaysIsAccepted", async () => {
      const until = Date.now() + 31 * DAY - 60 * 1000;
      await seedPhotoDoc(PHOTO_ID, ORG, { openUntil: until });
      await assertSucceeds(upload(staff("staff1"), FILE, upMeta(until)));
    });
    test("fileEndEqualToTheRecordIsAccepted", async () => {
      const until = hour();
      await seedPhotoDoc(PHOTO_ID, ORG, { openUntil: until });
      await assertSucceeds(upload(staff("staff1"), FILE, upMeta(until)));
    });
    test("fileEndEarlierThanTheRecordIsAccepted", async () => {
      await seedPhotoDoc(PHOTO_ID, ORG, { openUntil: Date.now() + 2 * 60 * 60 * 1000 });
      await assertSucceeds(upload(staff("staff1"), FILE, upMeta(hour())));
    });
  });

  describe("refusedUploads", () => {
    test("noPhotoDocument", async () => {
      await env.clearFirestore();
      await seed((db) => setDoc(doc(db, path("members/staff1")), { role: "member" }));
      await assertFails(upload(staff("staff1"), FILE, upMeta(hour())));
    });
    test("photoDocumentOfAnotherOrganisation", async () => {
      await env.clearFirestore();
      await seed(async (db) => {
        await setDoc(doc(db, path("members/staff1")), { role: "member" });
        await setDoc(doc(db, `orgs/other/photoBoothPhotos/${PHOTO_ID}`), photo());
      });
      await assertFails(upload(staff("staff1"), FILE, upMeta(hour())));
    });
    test("anonymous", async () => {
      await assertFails(upload(anon(), FILE, upMeta(hour())));
    });
    test("outsider", async () => {
      await assertFails(upload(staff("nobody"), FILE, upMeta(hour())));
    });
    test("fileEndLaterThanTheRecord", async () => {
      await seedPhotoDoc(PHOTO_ID, ORG, { openUntil: hour() });
      await assertFails(upload(staff("staff1"), FILE, upMeta(Date.now() + 2 * 60 * 60 * 1000)));
    });
    test("nameOfTwentyCharacters", async () => {
      // A record exists under the 20-character id too, so only the name pattern can refuse.
      await seedPhotoDoc(PHOTO_ID.slice(0, 20));
      await assertFails(upload(staff("staff1"), `${PHOTO_ID.slice(0, 20)}.jpg`, upMeta(hour())));
    });
    test("pngName", async () => {
      await assertFails(upload(staff("staff1"), `${PHOTO_ID}.png`, upMeta(hour())));
    });
    test("pngContentType", async () => {
      await assertFails(upload(staff("staff1"), FILE, upMeta(hour(), { contentType: "image/png" })));
    });
    test("noOpenUntil", async () => {
      await assertFails(upload(staff("staff1"), FILE, upMeta(undefined)));
    });
    test("openUntilInThePast", async () => {
      await assertFails(upload(staff("staff1"), FILE, upMeta(Date.now() - 60 * 1000)));
    });
    test("thirtyTwoDaysAhead", async () => {
      await assertFails(upload(staff("staff1"), FILE, upMeta(Date.now() + 32 * DAY)));
    });
    test("openUntilNotThirteenDigits", async () => {
      const m = staff("staff1");
      // Each value is inside the window and below the record's end, so only the 13-digit pattern refuses
      // (asMillis would read each of them as a valid number). A 14-digit value is necessarily out of the
      // window as well; it is kept as a plain refusal.
      await assertFails(upload(m, FILE, upMeta(`${hour()}.5`)));
      await assertFails(upload(m, FILE, upMeta(`+${hour()}`)));
      await assertFails(upload(m, FILE, upMeta(` ${hour()}`)));
      await assertFails(upload(m, FILE, upMeta(`${hour()} `)));
      await assertFails(upload(m, FILE, upMeta(String(hour()).slice(0, 12))));
      await assertFails(upload(m, FILE, upMeta(`${hour()}0`)));
      await assertFails(upload(m, FILE, upMeta("tomorrow")));
    });
    test("secondUploadToTheSameName", async () => {
      const m = staff("staff1");
      await assertSucceeds(upload(m, FILE, upMeta(hour())));
      await assertFails(upload(m, FILE, upMeta(hour())));
    });
  });

  describe("reads", () => {
    test("anonymousReadsWhileOpen", async () => {
      await seedFile(hour());
      await assertSucceeds(getBytes(ref(anon().storage(), file())));
    });
    test("anonymousCannotReadAnExpiredFile", async () => {
      await seedFile(Date.now() - 60 * 1000);
      await assertFails(getBytes(ref(anon().storage(), file())));
    });
    test("anonymousCannotReadWhenOpenUntilIsZero", async () => {
      await seedFile("0");
      await assertFails(getBytes(ref(anon().storage(), file())));
    });
    test("anonymousCannotReadWithoutOpenUntil", async () => {
      await seedFile(undefined);
      await assertFails(getBytes(ref(anon().storage(), file())));
    });
    test("anonymousCannotReadWithANonDigitOpenUntil", async () => {
      await seedFile("soon");
      await assertFails(getBytes(ref(anon().storage(), file())));
    });
    test("anonymousCannotListEvenWhenEveryFileIsOpen", async () => {
      await seedFile(hour());
      await seedFile(hour(), THUMB);
      await assertFails(listAll(ref(anon().storage(), folder())));
    });
    test("memberCannotList", async () => {
      await seedFile(hour());
      await assertFails(listAll(ref(staff("staff1").storage(), folder())));
    });
    test("memberCannotReadAnExpiredFile", async () => {
      await seedFile(Date.now() - 60 * 1000);
      await assertFails(getBytes(ref(staff("staff1").storage(), file())));
    });
    test("nobodyButAdminReadsTheMetadataOfAnExpiredFile", async () => {
      await seedFile(Date.now() - 60 * 1000);
      await assertFails(getMetadata(ref(anon().storage(), file())));
      await assertFails(getMetadata(ref(staff("staff1").storage(), file())));
      await assertSucceeds(getMetadata(ref(staff("admin1").storage(), file())));
    });
    test("aSignedInOutsiderAndAnAdminOfAnotherOrganisationCannotReadAnExpiredFile", async () => {
      await seedFile(Date.now() - 60 * 1000);
      await seed((db) => setDoc(doc(db, "orgs/other/members/admin2"), { role: "admin" }));
      await assertFails(getBytes(ref(staff("nobody").storage(), file())));
      await assertFails(getBytes(ref(staff("admin2").storage(), file())));
    });
  });

  describe("admin", () => {
    test("readsAnExpiredFile", async () => {
      await seedFile(Date.now() - 60 * 1000);
      await assertSucceeds(getBytes(ref(staff("admin1").storage(), file())));
    });
    test("closingALinkMakesTheFileUnreadable", async () => {
      await seedFile(hour());
      await assertSucceeds(getBytes(ref(anon().storage(), file())));
      await assertSucceeds(updateMetadata(ref(staff("admin1").storage(), file()),
        { customMetadata: { openUntil: "0" } }));
      await assertFails(getBytes(ref(anon().storage(), file())));
    });
    test("deletes", async () => {
      await seedFile(hour());
      await assertSucceeds(deleteObject(ref(staff("admin1").storage(), file())));
    });
  });

  describe("adminMetadataChange", () => {
    const change = (customMetadata, extra = {}) =>
      updateMetadata(ref(staff("admin1").storage(), file()), { customMetadata, ...extra });
    beforeEach(async () => {
      await seedFile(hour());
    });
    test("reopenFromZeroWithinTheWindow", async () => {
      await assertSucceeds(change({ openUntil: "0" }));
      await assertSucceeds(change({ openUntil: String(hour()) }));
      await assertSucceeds(getBytes(ref(anon().storage(), file())));
    });
    test("anAdminExtendsAFileWithinSevenDaysForANewLink", async () => {
      await assertSucceeds(change({ openUntil: String(Date.now() + 7 * DAY) }));
      await assertSucceeds(getBytes(ref(anon().storage(), file())));
    });
    test("nearTheEndOfTheWindowIsAccepted", async () => {
      await assertSucceeds(change({ openUntil: String(Date.now() + 31 * DAY - 60 * 1000) }));
    });
    test("fortyDaysAheadIsRefused", async () => {
      await assertFails(change({ openUntil: String(Date.now() + 40 * DAY) }));
    });
    test("anOversizedThirteenDigitValueIsRefused", async () => {
      await assertFails(change({ openUntil: "9999999999999" }));
    });
    test("decimalAndExponentValuesAreRefused", async () => {
      await assertFails(change({ openUntil: "100000000000000000000.0" }));
      await assertFails(change({ openUntil: "1e20" }));
      await assertFails(change({ openUntil: `${hour()}.5` }));
    });
    test("aValueInThePastIsRefused", async () => {
      await assertFails(change({ openUntil: String(Date.now() - 60 * 1000) }));
    });
    test("aChangedContentTypeIsRefused", async () => {
      await assertFails(change({ openUntil: "0" }, { contentType: "text/html" }));
    });
    test("removingOpenUntilIsRefused", async () => {
      await assertFails(change({ openUntil: null }));
    });
  });

  describe("refusedChangesOfAnExistingFile", () => {
    test("memberCannotDeleteOrUpdateMetadata", async () => {
      await seedFile(hour());
      const r = ref(staff("staff1").storage(), file());
      await assertFails(deleteObject(r));
      await assertFails(updateMetadata(r, { customMetadata: { openUntil: "0" } }));
    });
    test("anonymousCannotDeleteOrUpdateMetadata", async () => {
      await seedFile(hour());
      const r = ref(anon().storage(), file());
      await assertFails(deleteObject(r));
      await assertFails(updateMetadata(r, { customMetadata: { openUntil: "0" } }));
    });
  });
});
