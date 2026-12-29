// Unit tests of the project-wide mail cap (no emulator needed). Run after `npm run build`.
import { test } from "node:test";
import assert from "node:assert/strict";
import * as lib from "../lib/index.js";

const HOUR = 3_600_000;
const DAY = 24 * HOUR;
// 2026-12-29 10:00 UTC, the start of an hour.
const T0 = Date.UTC(2026, 11, 29, 10, 0, 0);

/** Just enough of Firestore for one document read and written in a transaction. */
function fakeDb(initial) {
  const store = new Map(initial === undefined ? [] : [["projectConfig/mailQuota", initial]]);
  const paths = [];
  return {
    store,
    paths,
    doc: (path) => {
      paths.push(path);
      return { path };
    },
    runTransaction: async (fn) =>
      fn({
        get: async (ref) => ({ exists: store.has(ref.path), data: () => store.get(ref.path) }),
        set: (ref, data) => {
          store.set(ref.path, data);
        },
      }),
  };
}

const limits = { perHour: 100, perDay: 400 };

test("the 101st mail of an hour is refused, the next hour starts again", async () => {
  const db = fakeDb();
  for (let i = 0; i < 100; i++) assert.equal(await lib.takeMailSlot(db, T0 + i * 1000, limits), true, `mail ${i + 1}`);
  assert.equal(await lib.takeMailSlot(db, T0 + 30 * 60_000, limits), false);
  assert.equal(await lib.takeMailSlot(db, T0 + HOUR, limits), true);
  assert.deepEqual(new Set(db.paths), new Set(["projectConfig/mailQuota"]));
});

test("the 401st mail of a UTC day is refused even in a fresh hour", async () => {
  const db = fakeDb();
  for (let h = 0; h < 4; h++) {
    for (let i = 0; i < 100; i++) assert.equal(await lib.takeMailSlot(db, T0 + h * HOUR + i, limits), true);
  }
  assert.equal(await lib.takeMailSlot(db, T0 + 5 * HOUR, limits), false);
  const nextDay = Math.floor(T0 / DAY) * DAY + DAY;
  assert.equal(await lib.takeMailSlot(db, nextDay, limits), true);
});

test("a refused mail does not count", async () => {
  const db = fakeDb();
  const small = { perHour: 1, perDay: 10 };
  assert.equal(await lib.takeMailSlot(db, T0, small), true);
  assert.equal(await lib.takeMailSlot(db, T0 + 1, small), false);
  assert.equal(await lib.takeMailSlot(db, T0 + 2, small), false);
  assert.equal(db.store.get("projectConfig/mailQuota").hourCount, 1);
  assert.equal(db.store.get("projectConfig/mailQuota").dayCount, 1);
});

test("a document of another shape starts from zero instead of blocking", async () => {
  for (const odd of [
    { hourStart: "x", hourCount: "999", dayStart: null, dayCount: -5 },
    { hourCount: 1e9, dayCount: 1e9 },
    { hourStart: T0, hourCount: Number.NaN, dayStart: Math.floor(T0 / DAY) * DAY, dayCount: "400" },
    {},
  ]) {
    const db = fakeDb(odd);
    assert.equal(await lib.takeMailSlot(db, T0, limits), true, JSON.stringify(odd));
    const saved = db.store.get("projectConfig/mailQuota");
    assert.deepEqual(saved, { hourStart: T0, hourCount: 1, dayStart: Math.floor(T0 / DAY) * DAY, dayCount: 1 });
  }
});

test("a cap that is not a positive number falls back to the default", () => {
  assert.deepEqual(lib.mailLimitsOf(100, 400), { perHour: 100, perDay: 400 });
  assert.deepEqual(lib.mailLimitsOf(Number.NaN, -3), { perHour: 100, perDay: 400 });
  assert.deepEqual(lib.mailLimitsOf(0, 10), { perHour: 100, perDay: 10 });
  assert.deepEqual(lib.mailLimitsOf(2.7, 5000), { perHour: 2, perDay: 5000 });
});
