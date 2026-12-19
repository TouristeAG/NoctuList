// The account requests of Part 3 (no emulator): card patches and the verdict on a refused form's login account.
// Run after `npm run build`.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import * as lib from "../lib/index.js";

const CASES = JSON.parse(readFileSync(new URL("./onboarding-cases.json", import.meta.url), "utf8"));
const FORM_AT = 1_766_000_000_000;

/** A refused review form whose new password account nothing else uses: DELETE. */
function facts(overrides = {}) {
  return {
    status: "REFUSED", guest: false, reviewRequired: true, formCreatedAt: FORM_AT, formEmail: "Lea@Mail.example ",
    uid: "uid-1", account: { email: "lea@mail.example", createdAt: FORM_AT + 60_000, providers: ["password"] },
    linked: false, otherForm: false, unsure: false,
    ...overrides,
  };
}
const account = (overrides) => ({ ...facts().account, ...overrides });

test("the card patches match the shared cases", () => {
  const all = CASES.accountPatches;
  assert.equal(all.length, 2);
  for (const c of all) {
    const patch = c.kind === "ACTIVE" ? lib.activePatch(c.formId, c.volunteerId, c.now) : lib.refusedPatch(c.formId, c.now);
    assert.deepEqual(patch, c.patch, c.kind);
  }
});

test("a new unlinked password account of this form is deleted", () => {
  assert.equal(lib.refusedAccountVerdict(facts()), "DELETE");
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ createdAt: FORM_AT }) })), "DELETE");
});

test("an account older than the form is kept", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ createdAt: FORM_AT - 1 }) })), "KEEP_OLDER");
});

test("a form without a creation time keeps the account", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ formCreatedAt: 0 })), "KEEP_OLDER");
});

test("an account with a google provider is kept", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ providers: ["password", "google.com"] }) })), "KEEP_PROVIDER");
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ providers: ["google.com"] }) })), "KEEP_PROVIDER");
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ providers: [] }) })), "KEEP_PROVIDER");
});

test("another e-mail is kept", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ email: "max@mail.example" }) })), "KEEP_EMAIL");
  assert.equal(lib.refusedAccountVerdict(facts({ account: account({ email: "" }), formEmail: "" })), "KEEP_EMAIL");
});

test("a linked account is kept", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ linked: true })), "KEEP_LINKED");
});

test("an account named by another form is kept", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ otherForm: true })), "KEEP_OTHER_FORM");
});

test("an unsure read keeps the account", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ unsure: true })), "KEEP_UNSURE");
  assert.equal(lib.refusedAccountVerdict(facts({ unsure: true, account: null })), "KEEP_UNSURE");
});

test("a form that is not refused deletes nothing", () => {
  for (const status of ["REVIEW", "SUBMITTED", "PROCESSING", "OPEN", ""]) {
    assert.equal(lib.refusedAccountVerdict(facts({ status })), "KEEP_NOT_REFUSED", status);
  }
  assert.equal(lib.refusedAccountVerdict(facts({ reviewRequired: false })), "KEEP_NOT_REFUSED");
});

test("a guest form deletes nothing", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ guest: true })), "KEEP_NOT_REFUSED");
});

test("a missing account is nothing to delete", () => {
  assert.equal(lib.refusedAccountVerdict(facts({ account: null })), "KEEP_NO_ACCOUNT");
});
