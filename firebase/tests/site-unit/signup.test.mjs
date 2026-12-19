// The registration page's pure helpers: prefill, the answer's status and the end screen.
import { test } from "node:test";
import assert from "node:assert/strict";

const stored = new Map();
globalThis.localStorage = {
  getItem: (k) => (stored.has(k) ? stored.get(k) : null),
  setItem: (k, v) => void stored.set(k, String(v)),
  removeItem: (k) => void stored.delete(k),
};
globalThis.document ??= { documentElement: {} };

const { signupDoneKeys, signupPrefill, signupStatus } = await import("../site/portal-common.js");
const i18n = await import("../site/portal-i18n.js");

const EMPTY = { email: "", firstName: "", lastName: "", phone: "", dateOfBirth: "", gender: "" };

test("aFormWithoutPrefillFillsNothing", () => {
  assert.deepEqual(signupPrefill({ status: "OPEN" }), EMPTY);
  assert.deepEqual(signupPrefill({ status: "OPEN", prefill: EMPTY }), EMPTY);
  assert.deepEqual(signupPrefill(null), EMPTY);
});

test("validValuesAreFilled", () => {
  const prefill = {
    email: " Lea.Martin@Mail.Example ", firstName: " Léa ", lastName: "Martin", phone: "+41 79 555 01 42",
    dateOfBirth: "2002-03-12", gender: "FEMALE",
  };
  assert.deepEqual(signupPrefill({ prefill }), {
    email: "lea.martin@mail.example", firstName: "Léa", lastName: "Martin", phone: "+41 79 555 01 42",
    dateOfBirth: "2002-03-12", gender: "FEMALE",
  });
});

test("anInvalidDateOrGenderIsDropped", () => {
  const out = signupPrefill({ prefill: { firstName: "Léa", dateOfBirth: "12.03.2002", gender: "Femme", email: "nope", phone: 41795550142 } });
  assert.deepEqual(out, { ...EMPTY, firstName: "Léa" });
});

test("aPrefillThatIsNotAMapIsIgnored", () => {
  assert.deepEqual(signupPrefill({ prefill: "lea@mail.example" }), EMPTY);
  assert.deepEqual(signupPrefill({ prefill: ["Léa"] }), EMPTY);
  assert.deepEqual(signupPrefill({ prefill: null }), EMPTY);
});

test("aGuestFormIsNeverPrefilled", () => {
  assert.deepEqual(signupPrefill({ holderType: "GUEST", prefill: { firstName: "Léa" } }), {});
});

test("theAnswerIsReviewOnlyWhenAsked", () => {
  assert.equal(signupStatus({ reviewRequired: true }), "REVIEW");
  assert.equal(signupStatus({ reviewRequired: "true" }), "SUBMITTED");
  assert.equal(signupStatus({}), "SUBMITTED");
  assert.equal(signupStatus(null), "SUBMITTED");
});

test("aGuestFormIsAlwaysSubmitted", () => {
  assert.equal(signupStatus({ holderType: "GUEST", reviewRequired: true }), "SUBMITTED");
});

test("theEndScreenHasItsThreeVariants", () => {
  assert.deepEqual(signupDoneKeys({}), { title: "doneTitle", body: "doneBody", button: "openPortal" });
  assert.deepEqual(signupDoneKeys({ reviewRequired: true }), { title: "doneTitleReview", body: "doneBodyReview", button: "openPortal" });
  assert.deepEqual(signupDoneKeys({ holderType: "GUEST", reviewRequired: true }),
    { title: "doneTitle", body: "doneBodyGuest", button: "openPortalGuest" });
});

test("everyNewTextExistsInTheFiveLanguages", () => {
  const keys = ["doneTitle", "doneBody", "openPortal", "doneTitleReview", "doneBodyReview", "doneBodyGuest", "openPortalGuest", "pendingBody"];
  i18n.setLang("en");
  const english = Object.fromEntries(keys.map((key) => [key, i18n.t(key)]));
  for (const lang of ["en", "fr", "es", "de", "it"]) {
    i18n.setLang(lang);
    assert.equal(i18n.currentLang(), lang);
    for (const key of keys) {
      assert.ok(i18n.has(key), `${lang}.${key}`);
      assert.notEqual(i18n.t(key).trim(), "", `${lang}.${key}`);
      // A missing translation falls back to English: each language has its own text.
      if (lang !== "en") assert.notEqual(i18n.t(key), english[key], `${lang}.${key}`);
    }
    for (const key of ["doneBody", "doneBodyReview"]) {
      const raw = i18n.t(key);
      assert.ok(raw.includes("Noctuspace"), `${lang}.${key}`);
      assert.ok(raw.includes("{email}"), `${lang}.${key}`);
    }
  }
});
