// Day keys must never go through local time: run in the time zone furthest from UTC.
process.env.TZ = "Pacific/Kiritimati";

import { test } from "node:test";
import assert from "node:assert/strict";

const { guestListGroups, guestListCounts } = await import("../site/portal-common.js");

const g = (firstName, lastName, listName, extra = {}) => ({ firstName, lastName, listName, venueName: "Groove", entryUsed: false, ...extra });

test("guestListGroups: by list, then by name, with an accent-blind search", () => {
  const guests = [g("Zoé", "A", "Friends"), g("Ann", "B", "Band"), g("Éric", "C", "Band"), g("Bob", "D", "Friends")];
  const groups = guestListGroups(guests, "");
  assert.deepEqual(groups.map((x) => x.listName), ["Band", "Friends"]);
  assert.deepEqual(groups[0].guests.map((x) => x.firstName), ["Ann", "Éric"]);
  assert.deepEqual(guestListGroups(guests, "eric").flatMap((x) => x.guests.map((y) => y.firstName)), ["Éric"]);
  assert.deepEqual(guestListGroups(guests, "zz"), []);
  assert.deepEqual(guestListGroups(undefined, ""), []);
});

test("guestListCounts: entered over total", () => {
  assert.deepEqual(guestListCounts([g("A", "", "L", { entryUsed: true }), g("B", "", "L")]), { entered: 1, total: 2 });
  assert.deepEqual(guestListCounts(undefined), { entered: 0, total: 0 });
});

const { coveredDayKeys, guestListDayMode, plusDayKey, dayKeyLabel, coverOn, guestListOnly, firstGuestListDay, guestListDayChoosable, stepGuestListDay, dayKeyFromIso, isoFromDayKey } =
  await import("../site/portal-common.js");

const summary = (fields = {}) => ({ association: "A", todayKey: "20261127", unlimited: null, ranges: [], accesses: [], daysWithContent: [], ...fields });
const range = (fromKey, untilKey, venueNames = [], grantId = "g1") => ({ fromKey, untilKey, venueNames, grantId });

test("guestListDayMode: single, chips, picker, calendar, none", () => {
  assert.equal(guestListDayMode(summary({ ranges: [range("20261205", "20261205")] })), "single");
  assert.equal(guestListDayMode(summary({ ranges: [range("20261128", "20261130")] })), "chips");
  assert.equal(guestListDayMode(summary({ ranges: [range("20261128", "20261203")] })), "picker");
  assert.equal(guestListDayMode(summary({ ranges: [range("20261128", "20261128"), range("20261217", "20261217", [], "g2")] })), "picker");
  assert.equal(guestListDayMode(summary({ ranges: [range("20261128", "20261128"), range("20261210", "20261210", [], "g2")] })), "chips");
  assert.equal(guestListDayMode(summary({ unlimited: { venueNames: [], grantId: "u" } })), "calendar");
  assert.equal(guestListDayMode(summary({ unlimited: { venueNames: [], grantId: "u" }, ranges: [range("20261128", "20261128")] })), "calendar");
  assert.equal(guestListDayMode(summary()), "none");
  assert.equal(guestListDayMode(summary({ ranges: [range("20261120", "20261126")] })), "none");
  assert.equal(guestListDayMode(null), "none");
});

test("coveredDayKeys: ranges merged and sorted, days before todayKey dropped", () => {
  const s = summary({ ranges: [range("20261230", "20270102", ["B"], "g2"), range("20261125", "20261128"), range("20261201", "20261201", ["A"])] });
  assert.deepEqual(coveredDayKeys(s), ["20261127", "20261128", "20261201", "20261230", "20261231", "20270101", "20270102"]);
  assert.deepEqual(coveredDayKeys(summary({ ranges: [range("20261128", "20261129"), range("20261129", "20261130", ["A"], "g2")] })), ["20261128", "20261129", "20261130"]);
  assert.deepEqual(coveredDayKeys(summary({ ranges: [{ fromKey: "bad", untilKey: "20261130" }] })), []);
  assert.deepEqual(coveredDayKeys(undefined), []);
});

test("coverOn: union of the venues, every venue wins, unlimited from todayKey", () => {
  const s = summary({ unlimited: { venueNames: ["Groove"], grantId: "u" }, ranges: [range("20261205", "20261205", ["Le Terreau"], "g5"), range("20261210", "20261210", [], "g10")] });
  assert.deepEqual(coverOn(s, "20261205"), { venueNames: ["Groove", "Le Terreau"], grantId: "g5" });
  assert.deepEqual(coverOn(s, "20261210"), { venueNames: [], grantId: "g10" });
  assert.deepEqual(coverOn(s, "20261206"), { venueNames: ["Groove"], grantId: "u" });
  assert.equal(coverOn(s, "20261126"), null);
  const finite = summary({ ranges: [range("20261128", "20261130", ["Groove"], "a"), range("20261130", "20261130", ["groove", "Loge"], "b")] });
  assert.deepEqual(coverOn(finite, "20261130"), { venueNames: ["Groove", "Loge"], grantId: "a" });
  assert.equal(coverOn(finite, "20261201"), null);
  assert.equal(coverOn(finite, "20261126"), null);
});

test("first day, choosable days and previous / next covered day", () => {
  const s = summary({ ranges: [range("20261201", "20261202"), range("20261205", "20261205", [], "g2")] });
  assert.equal(firstGuestListDay(s), "20261201");
  assert.equal(firstGuestListDay(summary({ unlimited: { venueNames: [], grantId: "u" }, ranges: [range("20261201", "20261201")] })), "20261127");
  assert.equal(firstGuestListDay(summary()), "20261127");
  assert.equal(guestListDayChoosable(s, "20261202"), true);
  assert.equal(guestListDayChoosable(s, "20261203"), false);
  const open = summary({ unlimited: { venueNames: [], grantId: "u" } });
  assert.equal(guestListDayChoosable(open, "20300101"), true);
  assert.equal(guestListDayChoosable(open, "20261126"), false);
  assert.equal(guestListDayChoosable(open, "2026-12-01"), false);
  assert.equal(stepGuestListDay(s, "20261202", 1), "20261205");
  assert.equal(stepGuestListDay(s, "20261202", -1), "20261201");
  assert.equal(stepGuestListDay(s, "20261201", -1), null);
  assert.equal(stepGuestListDay(s, "20261205", 1), null);
  assert.equal(stepGuestListDay(s, "20261203", 1), "20261205");
  assert.equal(stepGuestListDay(open, "20261127", -1), null);
  assert.equal(stepGuestListDay(open, "20261231", 1), "20270101");
});

test("dayKeyFromPickerNeverUsesLocalTime", () => {
  assert.equal(new Date(Date.UTC(2026, 11, 5)).getTimezoneOffset(), -840);
  assert.equal(plusDayKey("20261231", 1), "20270101");
  assert.equal(plusDayKey("20270301", -1), "20270228");
  assert.equal(plusDayKey("20261127", 13), "20261210");
  assert.match(dayKeyLabel("20261205", "fr-CH"), /samedi 5 décembre/);
  assert.match(dayKeyLabel("20261205", "en-GB"), /Saturday 5 December/);
  assert.match(dayKeyLabel("20261205", "fr-CH", { weekday: "short", day: "numeric" }), /sam\.? 5/);
  assert.equal(dayKeyFromIso("2026-12-05"), "20261205");
  assert.equal(dayKeyFromIso("2026-12"), "");
  assert.equal(isoFromDayKey("20261205"), "2026-12-05");
});

const { dayKeyMonthGrid } = await import("../site/portal-common.js");

test("dayKeyMonthGrid: weeks from Monday, blanks outside the month, month steps in UTC", () => {
  const { weeks, prev, next } = dayKeyMonthGrid("20261205");
  assert.equal(prev, "202611");
  assert.equal(next, "202701");
  assert.deepEqual(weeks[0], ["", "20261201", "20261202", "20261203", "20261204", "20261205", "20261206"]);
  assert.deepEqual(weeks.at(-1), ["20261228", "20261229", "20261230", "20261231", "", "", ""]);
  assert.equal(weeks.length, 5);
  assert.equal(dayKeyMonthGrid("202602").weeks.flat().filter(Boolean).length, 28);
  assert.equal(dayKeyMonthGrid("nope"), null);
});

test("guestListOnly: the guest list shows even without another profile", () => {
  const s = summary({ ranges: [range("20261205", "20261205")] });
  assert.equal(guestListOnly([], s), true);
  assert.equal(guestListOnly([], summary({ unlimited: { venueNames: [], grantId: "u" } })), true);
  assert.equal(guestListOnly([], summary({ ranges: [range("20261120", "20261126")] })), false);
  assert.equal(guestListOnly(["volunteer"], s), false);
  assert.equal(guestListOnly([], undefined), false);
});

const { guestListAddEdits } = await import("../site/portal-common.js");

test("guestListAddEdits: one ADD per person, list, contact and notes shared", () => {
  const r = guestListAddEdits({
    people: [
      { firstName: " Ann ", lastName: "Doe", accessIds: ["bs", "bs"] },
      { firstName: "", lastName: "", accessIds: ["vip"] },
      { firstName: "Bob", lastName: "", accessIds: [] },
    ],
    listName: " Friends ", venueName: "", newList: true,
    phone: " +41 79 555 44 33 ", contactEmail: " Me@Mail.example ", notes: " After midnight ",
  });
  assert.equal(r.error, undefined);
  assert.deepEqual(r.edits, [
    { action: "ADD", listName: "Friends", venueName: "", notes: "After midnight", phone: "+41 79 555 44 33", contactEmail: "me@mail.example", firstName: "Ann", lastName: "Doe", accessIds: ["bs"] },
    { action: "ADD", listName: "Friends", venueName: "", notes: "After midnight", phone: "+41 79 555 44 33", contactEmail: "me@mail.example", firstName: "Bob", lastName: "", accessIds: [] },
  ]);
});

test("guestListAddEdits: an existing list sends no contact", () => {
  const r = guestListAddEdits({ people: [{ firstName: "Ann" }], listName: "Band", venueName: "Groove", newList: false, phone: "+41 79 1", contactEmail: "me@mail.example" });
  assert.equal("phone" in r.edits[0], false);
  assert.equal("contactEmail" in r.edits[0], false);
});

test("guestListAddEdits: errors", () => {
  const base = { people: [{ firstName: "Ann" }], listName: "Band", newList: true };
  assert.equal(guestListAddEdits({ ...base, people: [{ firstName: "", lastName: "" }] }).error, "errName");
  assert.equal(guestListAddEdits({ ...base, people: [{ firstName: "", lastName: "Doe" }] }).error, "errName");
  assert.equal(guestListAddEdits({ ...base, people: [{ firstName: "<b>" }] }).error, "errName");
  assert.equal(guestListAddEdits({ ...base, listName: " " }).error, "guestListNeedsName");
  assert.equal(guestListAddEdits({ ...base, phone: "call me" }).error, "errPhone");
  assert.equal(guestListAddEdits({ ...base, contactEmail: "nope" }).error, "errEmail");
  assert.equal(guestListAddEdits({ ...base, notes: "x".repeat(501) }).error, "notesTooLong");
});

const { reviewSummary, guestListReviewEdit } = await import("../site/portal-common.js");

const addReview = {
  reviewKey: "0123456789abcdef", source: "FORM", kind: "ADD", listName: "Groove Collective", venueName: "Groove",
  contactEmail: "band@mail.example", emergencyPhone: "+41 79 1", notes: "", requestedBy: "",
  people: [{ name: "Ann Doe", accessIds: ["acc-bs"] }, { name: "Bob", accessIds: [] }],
};
const removeReview = {
  reviewKey: "fedcba9876543210", source: "PORTAL", kind: "REMOVE", listName: "Les Amis", venueName: "Groove",
  contactEmail: "", requestedBy: "Marie Dupont", removeGuests: [{ guestKey: "a1b2c3d4e5f60007", name: "Hugo L" }],
};

test("reviewSummary: title, count, source", () => {
  assert.deepEqual(reviewSummary(addReview), { title: "Groove Collective", count: 2, sourceKey: "reviewFromForm" });
  assert.deepEqual(reviewSummary(removeReview), { title: "Les Amis", count: 1, sourceKey: "reviewFromPortal" });
  assert.equal(reviewSummary({ ...removeReview, listName: " " }).title, "Marie Dupont");
  assert.equal(reviewSummary({ ...addReview, listName: "", requestedBy: "" }).title, "band@mail.example");
  assert.deepEqual(reviewSummary({}), { title: "", count: 0, sourceKey: "reviewFromForm" });
});

test("guestListReviewEdit: ACCEPT cleans the people", () => {
  const r = guestListReviewEdit({
    review: addReview, accept: true,
    people: [{ name: "  Ann   Doe ", accessIds: ["acc-bs", "acc-bs", "acc-vip"] }, { name: "  ", accessIds: ["acc-vip"] }, { name: "Bob" }],
    contactEmail: " Band@Mail.example ", phone: " +41 79 555 44 33 ", notes: " Late ",
  });
  assert.deepEqual(r, {
    action: "ACCEPT", reviewKey: "0123456789abcdef",
    people: [{ name: "Ann Doe", accessIds: ["acc-bs", "acc-vip"] }, { name: "Bob", accessIds: [] }],
    contactEmail: "band@mail.example", phone: "+41 79 555 44 33", notes: "Late",
  });
  assert.deepEqual(guestListReviewEdit({ review: removeReview, accept: true, people: [{ name: "x" }] }), { action: "ACCEPT", reviewKey: "fedcba9876543210" });
});

test("guestListReviewEdit: REJECT carries only action and reviewKey", () => {
  assert.deepEqual(guestListReviewEdit({ review: addReview, accept: false, people: [{ name: "<b>" }], contactEmail: "nope" }),
    { action: "REJECT", reviewKey: "0123456789abcdef" });
  assert.deepEqual(guestListReviewEdit({ review: removeReview, accept: false }), { action: "REJECT", reviewKey: "fedcba9876543210" });
});

test("guestListReviewEdit: invalid name or nobody left gives null", () => {
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: "<b>" }] }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: "x".repeat(61) }] }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: " " }] }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [] }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: Array.from({ length: 101 }, () => ({ name: "A" })) }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: "Ann" }], phone: "call me" }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: "Ann" }], contactEmail: "nope" }), null);
  assert.equal(guestListReviewEdit({ review: addReview, accept: true, people: [{ name: "Ann" }], notes: "x".repeat(501) }), null);
});

const { guestListDayListed, guestListDayNext } = await import("../site/portal-common.js");

test("guestListDayListed: only the days of daysWithContent have a page to read", () => {
  const s = summary({ daysWithContent: ["20261205", 20261207] });
  assert.equal(guestListDayListed(s, "20261205"), true);
  assert.equal(guestListDayListed(s, "20261207"), true);
  assert.equal(guestListDayListed(s, "20261206"), false);
  assert.equal(guestListDayListed(summary(), "20261205"), false);
  assert.equal(guestListDayListed({ daysWithContent: "20261205" }, "20261205"), false);
  assert.equal(guestListDayListed(null, "20261205"), false);
});

test("guestListDayNext: read a listed day, show an unlisted one empty, re-arm a failed read", () => {
  const idle = { changed: false, watching: true, failed: false };
  assert.equal(guestListDayNext(false, idle), "empty");
  assert.equal(guestListDayNext(false, { changed: true, watching: false, failed: false }), "empty");
  assert.equal(guestListDayNext(true, idle), "keep");
  assert.equal(guestListDayNext(true, { ...idle, changed: true }), "read");
  assert.equal(guestListDayNext(true, { ...idle, watching: false }), "read");
  assert.equal(guestListDayNext(true, { ...idle, failed: true }), "read");
});
