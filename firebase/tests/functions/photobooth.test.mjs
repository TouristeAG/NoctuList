// Emulator tests of the PhotoBooth hourly task (automatic deletion, links, tokens, orphans).
// The handler is called directly with the emulators' Firestore and bucket and an explicit clock.
import { after, before, describe, test } from "node:test";
import assert from "node:assert/strict";
import { randomInt } from "node:crypto";
import { deleteApp, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { maintainPhotoBoothOrganisation, runPhotoBoothMaintenance, touchStatus } from "../../../webform/functions/lib/index.js";

const PROJECT = "demo-noctulist";
const BUCKET = `${PROJECT}.appspot.com`;
const HOUR = 3_600_000;
const DAY = 24 * HOUR;
const ALPHABET = "_-0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

if (!process.env.FIRESTORE_EMULATOR_HOST || !process.env.FIREBASE_STORAGE_EMULATOR_HOST) {
  throw new Error("Run through `npm run test:functions`: the emulators must be running.");
}

let app;
let db;
let bucket;
let counter = 0;
const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xd9]);

const photoId = () => Array.from({ length: 21 }, () => ALPHABET[randomInt(ALPHABET.length)]).join("");
const newOrg = () => `org-pb-${++counter}-${Date.now().toString(36)}`;
// One organisation at a time: the tests move the clock, so they must not touch each other's data.
const run = (org, now, mail = false) => maintainPhotoBoothOrganisation(db, bucket, org, now, mail);
const pathOf = (org, id, thumb = false) => `orgs/${org}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`;
const exists = async (path) => (await bucket.file(path).exists())[0];
// The Storage emulator keeps download tokens apart from the custom metadata and never drops one on a
// null, so a removal cannot be seen there (the request itself is checked in webform/functions/test).
// What the emulator can show is whether the file's metadata was written at all.
const generationOf = async (path) => (await bucket.file(path).getMetadata())[0].metageneration;
const record = (org, id) => db.doc(`orgs/${org}/photoBoothPhotos/${id}`);
const link = (org, id) => db.doc(`orgs/${org}/photoBoothLinks/${id}`);

async function addPhoto(org, fields = {}, { files = true, token = "tok-" + counter } = {}) {
  const id = photoId();
  const now = Date.now();
  await record(org, id).set({ takenAtMillis: now, openUntil: now + DAY, createdAtMillis: now, ...fields });
  if (files) {
    for (const thumb of [false, true]) {
      await bucket.file(pathOf(org, id, thumb)).save(JPEG, {
        contentType: "image/jpeg",
        resumable: false,
        metadata: { metadata: { firebaseStorageDownloadTokens: token } },
      });
    }
  }
  return id;
}

before(async () => {
  app = initializeApp({ projectId: PROJECT, storageBucket: BUCKET }, "photobooth-tests");
  db = getFirestore(app);
  bucket = getStorage(app).bucket();
});

after(async () => {
  if (app) await deleteApp(app);
});

describe("automatic deletion", () => {
  // A record's age is the server's creation time: the tests move `now`, not a field.
  test("autoDeleteRemovesOldPhotosAndTheirFiles", async () => {
    const org = newOrg();
    const real = Date.now();
    await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "30:D" });
    const id = await addPhoto(org, { openUntil: 0 });
    assert.equal((await run(org, real + 29 * DAY)).photosDeleted, 0);
    assert.equal((await record(org, id).get()).exists, true, "29 days old: kept");
    assert.equal(await exists(pathOf(org, id)), true);
    const result = await run(org, real + 31 * DAY);
    assert.equal(result.photosDeleted, 1);
    assert.equal((await record(org, id).get()).exists, false);
    assert.equal(await exists(pathOf(org, id)), false);
    assert.equal(await exists(pathOf(org, id, true)), false);
  });

  test("aPhotoStillOpenThroughALinkIsKeptUntilTheLinkHasEnded", async () => {
    const org = newOrg();
    const real = Date.now();
    await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "1:D" });
    // Re-shared by a link that ends in ten days.
    const id = await addPhoto(org, { openUntil: real + 10 * DAY });
    await run(org, real + 5 * DAY);
    assert.equal((await record(org, id).get()).exists, true, "open: kept past its age");
    assert.equal(await exists(pathOf(org, id)), true);
    await run(org, real + 10 * DAY + HOUR);
    assert.equal((await record(org, id).get()).exists, false, "deleted once the link has ended");
    assert.equal(await exists(pathOf(org, id)), false);
  });

  test("theAgeComesFromTheServerNotFromTheDeviceClock", async () => {
    const org = newOrg();
    const real = Date.now();
    await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "1:D" });
    // A booth whose clock is three days late.
    const id = await addPhoto(org, { takenAtMillis: real - 3 * DAY, createdAtMillis: real - 3 * DAY, openUntil: 0 });
    await run(org, real + HOUR);
    assert.equal((await record(org, id).get()).exists, true, "taken an hour ago by the server's clock");
    await run(org, real + DAY + HOUR);
    assert.equal((await record(org, id).get()).exists, false);
  });

  test("autoDeleteOffTouchesNothing", async () => {
    const org = newOrg();
    const now = Date.now();
    const old = await addPhoto(org, { takenAtMillis: now - 900 * DAY });
    for (const value of [undefined, "", "0:D", "3:W", "garbage"]) {
      if (value !== undefined) await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value });
      await run(org, now);
      assert.equal((await record(org, old).get()).exists, true, `rule ${value}`);
      assert.equal(await exists(pathOf(org, old)), true, `rule ${value}`);
    }
  });

  test("a record is removed even when its files are already gone", async () => {
    const org = newOrg();
    const now = Date.now() + 5 * DAY;
    await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "1:D" });
    const old = await addPhoto(org, {}, { files: false });
    await run(org, now);
    assert.equal((await record(org, old).get()).exists, false);
  });
});

describe("links", () => {
  test("aLinkEndedEightDaysAgoIsDeletedAndOneEndedSixDaysAgoIsKept", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org);
    await link(org, "gone").set({ status: "OPEN", expiresAtMillis: now - 8 * DAY, photos: [{ id, width: 1, height: 1 }] });
    await link(org, "kept").set({ status: "OPEN", expiresAtMillis: now - 6 * DAY, photos: [{ id, width: 1, height: 1 }] });
    await run(org, now);
    assert.equal((await link(org, "gone").get()).exists, false);
    assert.equal((await link(org, "kept").get()).exists, true);
  });

  test("aLinkClosedEightDaysAgoIsDeleted", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org);
    const photos = [{ id, width: 1, height: 1 }];
    await link(org, "old").set({ status: "CLOSED", closedAtMillis: now - 8 * DAY, expiresAtMillis: now + 30 * DAY, photos });
    await link(org, "recent").set({ status: "CLOSED", closedAtMillis: now - 6 * DAY, expiresAtMillis: now + 30 * DAY, photos });
    await run(org, now);
    assert.equal((await link(org, "old").get()).exists, false);
    assert.equal((await link(org, "recent").get()).exists, true);
  });

  test("anOldProbeIsDeletedAndAFreshOneIsKept", async () => {
    const org = newOrg();
    await link(org, "probe1").set({ probe: true });
    const real = Date.now();
    await run(org, real);
    assert.equal((await link(org, "probe1").get()).exists, true, "fresh probe kept");
    await run(org, real + 2 * HOUR);
    assert.equal((await link(org, "probe1").get()).exists, false, "old probe deleted");
  });

  test("aLinkWithoutAnyPhotoLeftIsDeleted", async () => {
    const org = newOrg();
    const now = Date.now() + 2 * HOUR;
    const alive = await addPhoto(org);
    await link(org, "orphan").set({ status: "OPEN", expiresAtMillis: now + DAY, photos: [{ id: photoId(), width: 1, height: 1 }] });
    await link(org, "partial").set({ status: "OPEN", expiresAtMillis: now + DAY, photos: [{ id: photoId(), width: 1, height: 1 }, { id: alive, width: 1, height: 1 }] });
    await run(org, now);
    assert.equal((await link(org, "orphan").get()).exists, false);
    assert.equal((await link(org, "partial").get()).exists, true);
  });

  test("aLinkYoungerThanAnHourIsNeverJudgedEmpty", async () => {
    const org = newOrg();
    const real = Date.now();
    // Its photo was recorded after the run read the records.
    await link(org, "fresh").set({ status: "OPEN", expiresAtMillis: real + DAY, photos: [{ id: photoId(), width: 1, height: 1 }] });
    await run(org, real + 30 * 60_000);
    assert.equal((await link(org, "fresh").get()).exists, true, "young: kept");
    await run(org, real + 2 * HOUR);
    assert.equal((await link(org, "fresh").get()).exists, false, "an hour later the empty list counts");
  });
});

describe("sealing", () => {
  test("anExpiredPhotoLosesItsTokensOnce", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org, { openUntil: now - 1000 });
    const before = [await generationOf(pathOf(org, id)), await generationOf(pathOf(org, id, true))];
    const first = await run(org, now);
    assert.equal(first.sealed, 1);
    assert.equal(first.errors, 0);
    const after = [await generationOf(pathOf(org, id)), await generationOf(pathOf(org, id, true))];
    assert.ok(after[0] > before[0] && after[1] > before[1], "the metadata of both files was written");
    assert.equal(await exists(pathOf(org, id)), true, "the file itself stays");
    assert.equal((await record(org, id).get()).get("sealedAtMillis"), now);
    const second = await run(org, now + 5000);
    assert.equal(second.sealed, 0);
    assert.equal((await record(org, id).get()).get("sealedAtMillis"), now, "second run leaves it unchanged");
    assert.deepEqual([await generationOf(pathOf(org, id)), await generationOf(pathOf(org, id, true))], after, "and writes no metadata");
  });

  test("anOpenPhotoKeepsItsTokens", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org, { openUntil: now + HOUR });
    const before = await generationOf(pathOf(org, id));
    const result = await run(org, now);
    assert.equal(result.sealed, 0);
    assert.equal(await generationOf(pathOf(org, id)), before, "metadata not written");
    assert.equal((await record(org, id).get()).get("sealedAtMillis"), undefined);
  });

  test("aClosedPhotoIsSealedAndAReopenedOneIsSealedAgainAfterItsNewEnd", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org, { openUntil: now + DAY });
    const sealedAt = async () => (await record(org, id).get()).get("sealedAtMillis");
    // The admin closes it: openUntil 0, closedAtMillis just before.
    await record(org, id).update({ openUntil: 0, closedAtMillis: now - 10_000 });
    assert.equal((await run(org, now)).sealed, 1);
    assert.equal(await sealedAt(), now);
    // Reopened for two hours: not sealed while it is open.
    await record(org, id).update({ openUntil: now + 2 * HOUR });
    assert.equal((await run(org, now + HOUR)).sealed, 0);
    assert.equal(await sealedAt(), now);
    // Its new end has passed: sealed again.
    assert.equal((await run(org, now + 3 * HOUR)).sealed, 1);
    assert.equal(await sealedAt(), now + 3 * HOUR);
    assert.equal((await run(org, now + 4 * HOUR)).sealed, 0, "and only once");
    // Closed again after that: sealed once more.
    await record(org, id).update({ openUntil: 0, closedAtMillis: now + 3 * HOUR + 1000 });
    assert.equal((await run(org, now + 5 * HOUR)).sealed, 1);
    assert.equal(await sealedAt(), now + 5 * HOUR);
  });

  test("a photo whose files are missing is still sealed", async () => {
    const org = newOrg();
    const now = Date.now();
    const id = await addPhoto(org, { openUntil: now - 1 }, { files: false });
    const result = await run(org, now);
    assert.equal(result.errors, 0);
    assert.equal((await record(org, id).get()).get("sealedAtMillis"), now);
  });
});

describe("orphans", () => {
  // Records are aged by the server's creation time: the tests move `now`, not a field.
  test("aRecordWithoutItsFileIsRemovedAfterAnHour", async () => {
    const org = newOrg();
    const real = Date.now();
    const id = await addPhoto(org, {}, { files: false });
    await bucket.file(pathOf(org, id, true)).save(JPEG, { resumable: false });
    await run(org, real + 2 * HOUR);
    assert.equal((await record(org, id).get()).exists, false);
    assert.equal(await exists(pathOf(org, id, true)), false, "thumbnail removed too");
  });

  test("aYoungRecordWithoutFileIsKept", async () => {
    const org = newOrg();
    const id = await addPhoto(org, {}, { files: false });
    await run(org, Date.now());
    assert.equal((await record(org, id).get()).exists, true);
  });

  test("aRecordFromADeviceWithALateClockIsKeptWhileYoung", async () => {
    const org = newOrg();
    const id = await addPhoto(org, { createdAtMillis: Date.now() - 2 * HOUR }, { files: false });
    await run(org, Date.now());
    assert.equal((await record(org, id).get()).exists, true);
  });

  test("an old record with its file is checked once", async () => {
    const org = newOrg();
    const now = Date.now() + 2 * HOUR;
    const id = await addPhoto(org);
    await run(org, now);
    assert.equal((await record(org, id).get()).get("filesCheckedAtMillis"), now);
    await run(org, now + 1000);
    assert.equal((await record(org, id).get()).get("filesCheckedAtMillis"), now);
  });

  test("aFileWithoutRecordIsRemovedAfterAnHour", async () => {
    const org = newOrg();
    const stray = photoId();
    await bucket.file(pathOf(org, stray)).save(JPEG, { resumable: false });
    await bucket.file(pathOf(org, stray, true)).save(JPEG, { resumable: false });
    const real = Date.now();
    await run(org, real);
    assert.equal(await exists(pathOf(org, stray)), true, "young file kept");
    await run(org, real + 2 * HOUR);
    assert.equal(await exists(pathOf(org, stray)), false);
    assert.equal(await exists(pathOf(org, stray, true)), false);
  });

  test("filesOfOtherFoldersAreNeverTouched", async () => {
    const org = newOrg();
    const other = `orgs/${org}/profilePhotos/${photoId()}.jpg`;
    const named = `orgs/${org}/photoBooth/notes.txt`;
    const nested = `orgs/${org}/photoBooth/sub/${photoId()}.jpg`;
    for (const p of [other, named, nested]) await bucket.file(p).save(JPEG, { resumable: false });
    await run(org, Date.now() + 5 * HOUR);
    for (const p of [other, named, nested]) assert.equal(await exists(p), true, p);
  });
});

describe("outbox", () => {
  test("anOutboxMailOlderThanAnHourIsDeletedAndAYoungOneIsKept", async () => {
    const org = newOrg();
    const real = Date.now();
    const ref = db.doc(`orgs/${org}/mailOutbox/m1`);
    await ref.set({ schema: 1, status: "PENDING", to: "lea@mail.example", raw: "x" });
    await run(org, real + 30 * 60_000);
    assert.equal((await ref.get()).exists, true, "young: kept");
    const result = await run(org, real + 2 * HOUR);
    assert.equal(result.outboxDeleted, 1);
    assert.equal((await ref.get()).exists, false);
  });
});

describe("status and robustness", () => {
  test("aServerThatOnlyRanTheHourlyTaskWritesItsStatus", async () => {
    const org = newOrg();
    const now = Date.now();
    await run(org, now, true);
    const data = (await db.doc(`orgs/${org}/portalServer/status`).get()).data();
    assert.equal(data.photoBoothRunAt, now);
    assert.equal(data.mail, true);
    assert.equal(data.lastRunAt, undefined, "lastRunAt stays the portal's own");
  });

  test("theStatusIsWrittenEvenWhenTheRunIsCutShort", async () => {
    const org = newOrg();
    const now = Date.now();
    const order = [];
    // The time is already up: the status is still written, and it is written before any other step.
    await maintainPhotoBoothOrganisation(db, bucket, org, now, false, Date.now() - 1, {
      beforeStep: (_org, step) => order.push(step),
    });
    assert.equal(order[0], "status");
    assert.equal((await db.doc(`orgs/${org}/portalServer/status`).get()).get("photoBoothRunAt"), now);
  });

  test("theStatusKeepsItsOtherFields", async () => {
    const org = newOrg();
    await touchStatus(db, org);
    const now = Date.now();
    await run(org, now, true);
    const data = (await db.doc(`orgs/${org}/portalServer/status`).get()).data();
    assert.equal(typeof data.version, "string");
    assert.equal(typeof data.lastRunAt, "number");
    assert.equal(data.photoBoothRunAt, now);
    assert.equal(data.mail, true);
  });

  test("touchStatusKeepsTheMailFlag", async () => {
    const org = newOrg();
    await run(org, Date.now(), true);
    await touchStatus(db, org);
    const data = (await db.doc(`orgs/${org}/portalServer/status`).get()).data();
    assert.equal(data.mail, true);
    assert.equal(typeof data.photoBoothRunAt, "number");
    assert.equal(typeof data.lastRunAt, "number");
  });

  test("oneFailingOrganisationDoesNotStopTheOthers", async () => {
    const bad = newOrg();
    const good = newOrg();
    const now = Date.now() + 3 * DAY;
    for (const org of [bad, good]) await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "1:D" });
    const badOld = await addPhoto(bad);
    const old = await addPhoto(good);
    const result = await runPhotoBoothMaintenance(db, bucket, now, false, {
      beforeStep: (org, step) => {
        if (org === bad && step === "deletion") throw new Error("injected");
      },
    });
    assert.equal(result.errors >= 1, true);
    assert.equal((await record(good, old).get()).exists, false, "the good organisation is processed");
    assert.equal((await record(bad, badOld).get()).exists, true, "the failing step did nothing");
    assert.equal((await db.doc(`orgs/${bad}/portalServer/status`).get()).get("photoBoothRunAt"), now, "later steps of the bad organisation still run");
  });

  test("aSecondRunChangesNothing", async () => {
    const org = newOrg();
    const now = Date.now() + 11 * DAY;
    await db.doc(`orgs/${org}/institutionSettings/photobooth_auto_delete`).set({ value: "10:D" });
    await addPhoto(org, { openUntil: 0 });
    // Still open through a link: kept by the deletion, checked by the orphan step.
    const kept = await addPhoto(org, { openUntil: now + HOUR });
    await link(org, "l1").set({ status: "OPEN", expiresAtMillis: now - 9 * DAY, photos: [{ id: photoId(), width: 1, height: 1 }] });
    await run(org, now);
    const snapshot = async () => ({
      records: (await db.collection(`orgs/${org}/photoBoothPhotos`).get()).docs.map((d) => [d.id, d.data()]),
      links: (await db.collection(`orgs/${org}/photoBoothLinks`).get()).docs.map((d) => d.id),
      files: (await bucket.getFiles({ prefix: `orgs/${org}/` }))[0].map((f) => f.name).sort(),
    });
    const before = await snapshot();
    const second = await run(org, now);
    assert.deepEqual(await snapshot(), before);
    assert.equal(second.photosDeleted + second.linksDeleted + second.sealed + second.orphans, 0);
    assert.equal((await record(org, kept).get()).get("filesCheckedAtMillis"), now);
  });
});
