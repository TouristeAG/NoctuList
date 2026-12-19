// Server import core of the Intégration space (no emulator needed). Run after `npm run build`.
// The vectors of onboarding-cases.json are the contract with the Kotlin core (SharedOnboardingCasesTest).
import { after, test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import * as lib from "../lib/index.js";

const CASES = JSON.parse(readFileSync(new URL("./onboarding-cases.json", import.meta.url), "utf8"));

/** Every group a test asked for: the last test checks that none of the file is left out. */
const RUN = new Set();

function cases(name) {
  RUN.add(name);
  const list = CASES[name];
  assert.ok(Array.isArray(list) && list.length > 0, name);
  return list;
}

const pairs = (list) => list.map(([k, v]) => [k, v]);
const fieldsOf = (c) => c.fields.map((f) => ({ id: f.id, label: f.id, target: "CUSTOM", primary: false, active: f.active, sourceKey: f.sourceKey }));

/** Every number as a double, as SharedOnboardingCasesTest compares (comparable). */
const plain = (v) => JSON.parse(JSON.stringify(v));

// ---- Shared vectors ----

test("docIds match the shared cases", () => {
  for (const c of cases("docIds")) assert.equal(lib.responseDocId(c.kind, c.sourceId, c.responseId), c.id);
});

test("rowHashes match the shared cases", () => {
  for (const c of cases("rowHashes")) assert.equal(lib.rowHash(c.cells), c.hash);
});

test("fieldIds match the shared cases", () => {
  for (const c of cases("fieldIds")) assert.equal(lib.questionFieldId(c.key), c.id);
});

test("timestamps match the shared cases", () => {
  for (const c of cases("timestamps")) assert.equal(lib.isTimestamp(c.text), c.is, c.text);
});

test("tables match the shared cases", () => {
  cases("tables").forEach((c, i) => {
    assert.deepEqual(lib.tableResponseIds(c.rows), c.ids, `table ${i}`);
    assert.equal(lib.tableIsTimestamped(c.rows), c.timestamped, `table ${i}`);
  });
});

test("sheetIds match the shared cases", () => {
  for (const c of cases("sheetIds")) assert.deepEqual(lib.sheetResponseIds(c.rows, c.serials), c.ids, c.note);
});

test("errorCodes match the shared cases", () => {
  for (const c of cases("errorCodes")) assert.equal(lib.cleanErrorCode(c.raw), c.code);
});

test("targets match the shared cases", () => {
  for (const c of cases("targets")) assert.equal(lib.recogniseTarget(c.label), c.target, c.label);
});

test("answers match the shared cases", () => {
  cases("answers").forEach((c, i) => {
    assert.deepEqual(lib.answersToFields(pairs(c.answers), fieldsOf(c), c.keyToField), c.expected, `answers ${i}`);
  });
});

test("fields match the shared cases", () => {
  cases("fields").forEach((c, i) => {
    const questions = c.questions.map(([key, label]) => ({ key, label }));
    // Without "adopt" the case is the link's (adoption on).
    assert.deepEqual(lib.fieldsForSource(c.fields, questions, c.detach, c.adopt ?? true), c.expected, `fields case ${i}`);
  });
});

test("visible labels match the shared cases", () => {
  cases("visibleLabels").forEach((c, i) => assert.equal(lib.visibleText(c.raw), c.expected, `visibleLabels ${i}`));
});

test("new questions match the shared cases", () => {
  cases("newQuestions").forEach((c, i) => {
    const q = (pairs) => pairs.map(([key, label]) => ({ key, label }));
    const out = lib.questionsWithNew(q(c.current), q(c.incoming));
    assert.deepEqual(out === null ? null : out.map((x) => [x.key, x.label]), c.expected, `newQuestions ${i}`);
  });
});

test("people match the shared cases", () => {
  for (const c of cases("people")) {
    const batch = { kind: c.kind, sourceId: c.sourceId, title: "", questions: [], responses: [], cursor: "", timestamped: true };
    const response = { responseId: c.responseId, receivedAt: c.receivedAt, answers: pairs(c.answers) };
    const doc = lib.personDoc(batch, response, fieldsOf(c), c.arrivalColumnId, Number(c.index), c.now, c.columnMin);
    assert.deepEqual(plain(doc), c.expected);
  }
});

// The server writes these card patches from Task 13 of Part 3 on, where this test calls its function.
// Until then the vectors are checked against the shape both sides agree on, so the group is not skipped.
test("account patches of the shared cases keep their agreed shape", () => {
  for (const c of cases("accountPatches")) {
    assert.ok(c.kind === "ACTIVE" || c.kind === "REFUSED", c.kind);
    assert.deepEqual(Object.keys(c.patch).sort(), ["lastModified", "noctulist"]);
    assert.deepEqual(c.patch.noctulist, { state: c.kind, formId: c.formId, volunteerId: c.volunteerId, at: c.now, uid: "" });
    assert.equal(c.patch.lastModified, c.now);
    if (c.kind === "REFUSED") assert.equal(c.volunteerId, "");
  }
});

test("intake matches the shared cases", () => {
  cases("intake").forEach((c, i) => {
    const source = c.source === null ? null : { kind: c.source.kind, sourceId: c.source.sourceId, title: "", questions: [], timestamped: true };
    const intake = c.intake === null ? null : lib.intakeFromMap(c.intake);
    assert.equal(lib.sourceKeyOf(source), c.sourceKey, `intake ${i}`);
    assert.equal(lib.usableCursor(intake, source), c.cursor, `intake ${i}`);
  });
});

test("tableBatches match the shared cases", () => {
  cases("tableBatches").forEach((c, i) => {
    const batch = lib.tableBatch(c.kind, c.sourceId, c.title, c.rows);
    if (c.expected === null) {
      assert.equal(batch, null, `table batch ${i}`);
      return;
    }
    const e = c.expected;
    assert.deepEqual(batch.questions, e.questions.map(([key, label]) => ({ key, label })), `table batch ${i}`);
    assert.deepEqual(
      batch.responses,
      e.responses.map((r) => ({ responseId: r.id, receivedAt: r.receivedAt, answers: pairs(r.answers) })),
      `table batch ${i}`,
    );
    assert.equal(batch.cursor, e.cursor, `table batch ${i}`);
    assert.equal(batch.timestamped, e.timestamped, `table batch ${i}`);
  });
});

test("parsedTimestamps match the shared cases", () => {
  for (const c of cases("parsedTimestamps")) {
    assert.notEqual(lib.zoneOf(c.zone), null, c.zone);
    assert.equal(lib.parseTimestamp(c.text, c.zone), c.ms, `${c.text} ${c.zone}`);
  }
});

test("sheetZones match the shared cases", () => {
  for (const c of cases("sheetZones")) assert.equal(lib.parseTimestamp(c.text, lib.sheetZone(c.timeZone)), c.ms, c.note);
});

test("formsBatches match the shared cases", () => {
  for (const c of cases("formsBatches")) {
    const form = lib.parseFormsForm(c.form);
    const pages = c.pages.map((p) => lib.parseFormsResponses(p));
    if (c.expected === null) {
      assert.ok(form === null || pages.some((p) => p === null), c.note);
      continue;
    }
    assert.notEqual(form, null, c.note);
    assert.ok(pages.every((p) => p !== null), c.note);
    const batch = lib.formsBatch(c.formId, form, pages.flatMap((p) => p.responses), c.cursor);
    const e = c.expected;
    assert.equal(batch.kind, "GOOGLE_FORMS", c.note);
    assert.equal(batch.sourceId, c.formId, c.note);
    assert.equal(batch.title, e.title, c.note);
    assert.deepEqual(batch.questions, e.questions.map(([key, label]) => ({ key, label })), c.note);
    assert.deepEqual(
      batch.responses,
      e.responses.map((r) => ({ responseId: r.id, receivedAt: r.receivedAt, answers: pairs(r.answers) })),
      c.note,
    );
    assert.equal(batch.cursor, e.cursor, c.note);
    assert.equal(batch.timestamped, true, c.note);
  }
});

// ---- Rules of the plan ----

test("two rows with the same timestamp get distinct ids", () => {
  const ids = lib.tableResponseIds([["12/12/2026 14:02:11", "Léa"], ["12/12/2026 14:02:11", "Noé"]]);
  assert.equal(new Set(ids).size, 2);
  const batch = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["Horodateur", "Prénom"], ["12/12/2026 14:02:11", "Léa"], ["12/12/2026 14:02:11", "Noé"]]);
  const docIds = batch.responses.map((r) => lib.responseDocId("GOOGLE_SHEETS", "s:0", r.responseId));
  assert.equal(new Set(docIds).size, 2);
});

test("one odd row does not change the other ids", () => {
  const clean = lib.tableResponseIds([["12/12/2026 14:02:11", "A"], ["12/12/2026 15:00:00", "C"]]);
  const odd = lib.tableResponseIds([["12/12/2026 14:02:11", "A"], ["à rappeler", "B"], ["12/12/2026 15:00:00", "C"]]);
  assert.equal(odd[0], clean[0]);
  assert.equal(odd[2], clean[1]);
});

test("an answer without a field is kept under its question id", () => {
  const out = lib.answersToFields([["k7", "Bar"]], []);
  assert.deepEqual(out, { [lib.questionFieldId("k7")]: "Bar" });
});

test("an inactive field receives nothing", () => {
  const fields = [{ id: "a", label: "a", target: "CUSTOM", primary: false, active: false, sourceKey: "k1" }];
  assert.deepEqual(lib.answersToFields([["k1", "x"]], fields), {});
});

test("answers keep keys that look like object internals", () => {
  const out = lib.answersToFields([["k", "x"]], [], { k: "__proto__" });
  assert.equal(Object.getPrototypeOf(out), Object.prototype);
  assert.deepEqual(Object.keys(out), ["__proto__"]);
  assert.equal(lib.answersToFields([["constructor", "y"]], [])[lib.questionFieldId("constructor")], "y");
});

test("answers are cut at 2000 code units and trimmed of the answer spaces", () => {
  assert.equal(lib.cleanAnswer("\u2003 x \u3000\ufeff"), "x");
  assert.equal(lib.cleanAnswer("a".repeat(1999) + " b"), "a".repeat(1999));
  assert.equal(lib.cleanAnswer("a".repeat(1999) + "😀").length, 2000);
  assert.equal(lib.cleanValue("\u00a0 x\u00a0"), "x");
});

test("a sheet body becomes a batch without its timestamp column", () => {
  const batch = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["Horodateur", "Prénom"], ["12/12/2026 14:02:11", "Léa"]], ["46368.58484953704"]);
  assert.deepEqual(batch.questions, [{ key: "Prénom", label: "Prénom" }]);
  assert.equal(batch.responses[0].responseId, "t4006245731");
  assert.deepEqual(batch.responses[0].answers, [["Prénom", "Léa"]]);
  assert.equal(batch.cursor, "1:t4006245731");
});

test("serial seconds are exact on the decimal text", () => {
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["0.5"]), ["t43200"]);
  // Just under half a second rounds down, just over rounds up (an exact half is the vector 0.00015625).
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["0.000005787037037037037"]), ["t0"]);
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["0.0000057870370370370375"]), ["t1"]);
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["1e-999999"]), ["t0"]);
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["9999999.99999"]), ["t863999999999"]);
  for (const bad of ["10000000", "1e7", "-1", "x", "", "1e99999999999", "1..2", "NaN", "Infinity", "0x10"]) {
    assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], [bad]), ["1/1/2026 0:00:00"], bad);
  }
  assert.deepEqual(lib.sheetResponseIds([["1/1/2026 0:00:00", "A"]], ["-0"]), ["t0"]);
});

test("hashes encode a lone surrogate as Java does", () => {
  assert.equal(lib.questionFieldId("a\ud800b"), lib.questionFieldId("a?b"));
  assert.notEqual(lib.questionFieldId("😀"), lib.questionFieldId("??"));
});

test("rows after the cursor are the only ones returned when its row is in place", () => {
  const batch = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["Horodateur", "Prénom"], ["t1", "a"], ["t2", "b"], ["t3", "c"]]);
  // Plain cells: ids are row hashes. Build the same shape with timestamp ids.
  const rows = [["Horodateur", "Prénom"], ["12/12/2026 10:00:00", "a"], ["12/12/2026 11:00:00", "b"], ["12/12/2026 12:00:00", "c"]];
  const sheet = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", rows, ["1", "2", "3"]);
  assert.deepEqual(sheet.responses.map((r) => r.responseId), ["t86400", "t172800", "t259200"]);
  assert.deepEqual(lib.responsesAfterCursor(sheet, "2:t172800").map((r) => r.responseId), ["t259200"]);
  assert.deepEqual(lib.responsesAfterCursor(sheet, sheet.cursor), []);
  assert.equal(lib.responsesAfterCursor(batch, "").length, 3);
});

test("a cursor whose row moved returns every row", () => {
  const sheet = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["H", "P"], ["12/12/2026 10:00:00", "a"], ["12/12/2026 11:00:00", "b"], ["12/12/2026 12:00:00", "c"]]);
  for (const cursor of ["1:12/12/2026 11:00:00", "9:12/12/2026 11:00:00", "", "x", "0:", "2:"]) {
    assert.equal(lib.responsesAfterCursor(sheet, cursor).length, 3, cursor);
  }
  const forms = { kind: "GOOGLE_FORMS", sourceId: "F", title: "", questions: [], responses: [{ responseId: "a", receivedAt: 1, answers: [] }], cursor: "1", timestamped: true };
  assert.equal(lib.responsesAfterCursor(forms, "5").length, 1);
});

test("a cursor after a blank last row keeps its place", () => {
  const sheet = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["H", "P"], ["12/12/2026 10:00:00", "a"], ["", ""], ["12/12/2026 12:00:00", "c"]]);
  assert.deepEqual(lib.responsesAfterCursor(sheet, "2:").map((r) => r.answers[0][1]), ["c"]);
});

test("the cursor after a partial run names the last processed row", () => {
  const sheet = lib.tableBatch("GOOGLE_SHEETS", "s:0", "T", [["H", "P"], ["12/12/2026 10:00:00", "a"], ["", ""], ["12/12/2026 11:00:00", "b"], ["12/12/2026 12:00:00", "c"], [" ", ""]]);
  const after = lib.responsesAfterCursor(sheet, "");
  assert.equal(lib.cursorAfter(sheet, after.slice(0, 2), ""), "3:12/12/2026 11:00:00");
  assert.equal(lib.cursorAfter(sheet, after, ""), sheet.cursor);
  assert.equal(sheet.cursor, "5:");
  assert.equal(lib.cursorAfter(sheet, [], "1:12/12/2026 10:00:00"), "1:12/12/2026 10:00:00");
  const r = (id, at) => ({ responseId: id, receivedAt: at, answers: [] });
  const forms = { kind: "GOOGLE_FORMS", sourceId: "F", title: "", questions: [], responses: [r("a", 10), r("b", 20), r("c", 30)], cursor: "30", timestamped: true };
  assert.equal(lib.cursorAfter(forms, forms.responses, "5"), "30");
  assert.equal(lib.cursorAfter(forms, forms.responses.slice(0, 2), "5"), "20");
  assert.equal(lib.cursorAfter(forms, forms.responses.slice(0, 2), "25"), "25");
  assert.equal(lib.cursorAfter(forms, [], "5"), "5");
  const hook = { ...forms, kind: "WEBHOOK", sourceId: "hook", cursor: "" };
  assert.equal(lib.cursorAfter(hook, hook.responses, "x"), "x");
});

test("the server shares content failures only; the device's mirrored rule adds NOT_FOUND and API_DISABLED", () => {
  for (const code of ["NO_TAB", "BAD_ADDRESS", "PUBLISHED_LINK", "BAD_SHAPE", "TOO_BIG"]) {
    assert.equal(lib.isDeviceSharedFailure(code), true, code);
    const map = lib.intakeAfterFailure(code, 1000);
    assert.deepEqual(map, { schema: 1, lastModified: 1000, lastCheckAt: 1000, lastCheckBy: "SERVER", lastCheckCount: 0, lastErrorCode: code });
  }
  for (const code of ["NOT_FOUND", "API_DISABLED"]) {
    assert.equal(lib.isDeviceSharedFailure(code), true, code);
    assert.equal(lib.intakeAfterFailure(code, 1000), null, `${code}: the server's own access, never in the intake`);
  }
  for (const code of ["NO_ACCESS", "NETWORK", "HTTP_429", "HTTP_503", "TOKEN_METADATA_500", "NO_CONSENT", "WRITE_FAILED", ""]) {
    assert.equal(lib.isDeviceSharedFailure(code), false, code);
    assert.equal(lib.intakeAfterFailure(code, 1000), null, code);
  }
});

test("the intake after an import is written only when every card was written", () => {
  const batch = { kind: "GOOGLE_FORMS", sourceId: "F", title: "", questions: [], responses: [], cursor: "99", timestamped: true };
  assert.deepEqual(lib.intakeAfterImport(batch, { created: 2, existing: 1, failed: 0, code: "" }, "99", 500), {
    schema: 1, lastModified: 500, lastCheckAt: 500, lastCheckBy: "SERVER", lastCheckCount: 2, lastErrorCode: "", cursor: "99", sourceKey: "GOOGLE_FORMS|F",
  });
  assert.equal(lib.intakeAfterImport(batch, { created: 2, existing: 0, failed: 1, code: "" }, "99", 500), null);
  assert.equal(lib.intakeAfterImport(batch, { created: 0, existing: 0, failed: 0, code: "NO_BOARD" }, "99", 500), null);
  const hook = lib.intakeAfterImport({ ...batch, kind: "WEBHOOK", sourceId: "hook" }, { created: 1, existing: 0, failed: 0, code: "" }, null, 500);
  assert.equal("cursor" in hook || "sourceKey" in hook, false);
});

// ---- Firestore, through a small in-memory fake of the calls the core uses ----

function fakeDb(initial = {}) {
  const docs = new Map(Object.entries(initial).map(([k, v]) => [k, structuredClone(v)]));
  const refused = new Set();
  const writes = [];
  const snap = (path) => ({
    exists: docs.has(path),
    data: () => (docs.has(path) ? structuredClone(docs.get(path)) : undefined),
    get: (field) => docs.get(path)?.[field],
  });
  const put = (path, data, opts) => {
    writes.push(path);
    docs.set(path, opts?.merge ? { ...(docs.get(path) ?? {}), ...structuredClone(data) } : structuredClone(data));
  };
  const db = {
    docs, refused, writes,
    doc: (path) => ({
      path,
      get: async () => snap(path),
      create: async (data) => {
        if (refused.has(path)) throw Object.assign(new Error("PERMISSION_DENIED: Léa"), { code: 7 });
        if (docs.has(path)) throw Object.assign(new Error("ALREADY_EXISTS"), { code: 6 });
        put(path, data);
      },
      set: async (data, opts) => put(path, data, opts),
    }),
    runTransaction: async (fn) => {
      const pending = [];
      const result = await fn({ get: async (ref) => snap(ref.path), set: (ref, data, opts) => pending.push([ref.path, data, opts]) });
      for (const [path, data, opts] of pending) put(path, data, opts);
      return result;
    },
  };
  return db;
}

const ORG = "org1";
const CONFIG = `orgs/${ORG}/onboardingConfig`;
const board = { schema: 1, lastModified: 1, columns: [{ id: "c_new", name: "Nouveaux" }, { id: "c2", name: "Suite" }], arrivalColumnId: "c_new", checks: [] };
const source = { schema: 1, lastModified: 1, kind: "GOOGLE_FORMS", sourceId: "F", title: "T", questions: [{ key: "k1", label: "Prénom" }], timestamped: true };
const fieldsDoc = { schema: 1, lastModified: 1, fields: [{ id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "k1" }] };
const formsBatch = (responses) => ({ kind: "GOOGLE_FORMS", sourceId: "F", title: "T", questions: [{ key: "k1", label: "Prénom" }], responses, cursor: "", timestamped: true });
const resp = (id, at, answers = [["k1", "Léa"]]) => ({ responseId: id, receivedAt: at, answers });

function seeded(extra = {}) {
  return fakeDb({ [`${CONFIG}/board`]: board, [`${CONFIG}/source`]: source, [`${CONFIG}/fields`]: fieldsDoc, ...extra });
}

test("a response is created once over two runs", async () => {
  const db = seeded();
  const batch = formsBatch([resp("a", 10)]);
  assert.deepEqual(await lib.importResponses(db, ORG, batch, batch.responses, 2_000_000), { created: 1, existing: 0, failed: 0, code: "" });
  assert.deepEqual(await lib.importResponses(db, ORG, batch, batch.responses, 3_000_000), { created: 0, existing: 1, failed: 0, code: "" });
  const card = db.docs.get(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("GOOGLE_FORMS", "F", "a")}`);
  assert.equal(card.createdAt, 2_000_000);
});

test("a tombstone is never replaced", async () => {
  const id = lib.responseDocId("GOOGLE_FORMS", "F", "a");
  const tomb = { schema: 1, status: "DELETED", source: { kind: "GOOGLE_FORMS", responseId: "a", receivedAt: 10 }, lastModified: 5 };
  const db = seeded({ [`orgs/${ORG}/onboardingPeople/${id}`]: tomb });
  const batch = formsBatch([resp("a", 10)]);
  assert.deepEqual(await lib.importResponses(db, ORG, batch, batch.responses, 2_000_000), { created: 0, existing: 1, failed: 0, code: "" });
  assert.deepEqual(db.docs.get(`orgs/${ORG}/onboardingPeople/${id}`), tomb);
});

test("without a board nothing is written", async () => {
  const db = fakeDb({ [`${CONFIG}/source`]: source });
  const batch = formsBatch([resp("a", 10)]);
  assert.deepEqual(await lib.importResponses(db, ORG, batch, batch.responses, 1), { created: 0, existing: 0, failed: 0, code: "NO_BOARD" });
  assert.deepEqual(db.writes, []);
});

test("a batch of a form that is no longer linked is dropped without writing", async () => {
  const db = seeded({ [`${CONFIG}/source`]: { ...source, sourceId: "OTHER" } });
  const batch = formsBatch([resp("a", 10)]);
  assert.equal((await lib.importResponses(db, ORG, batch, batch.responses, 1)).code, "NOT_LINKED");
  const none = fakeDb({ [`${CONFIG}/board`]: board });
  assert.equal((await lib.importResponses(none, ORG, batch, batch.responses, 1)).code, "NOT_LINKED");
  assert.deepEqual([...db.writes, ...none.writes], []);
});

test("the created document passes the app's shape", async () => {
  const db = seeded();
  const batch = formsBatch([resp("b", 0, [["k1", " Léa "], ["k9", "Bar"]]), resp("a", 10)]);
  await lib.importResponses(db, ORG, batch, batch.responses, 1_766_000_100_000);
  const b = db.docs.get(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("GOOGLE_FORMS", "F", "b")}`);
  const a = db.docs.get(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("GOOGLE_FORMS", "F", "a")}`);
  assert.deepEqual(Object.keys(b).sort(), ["archivedAt", "checks", "columnId", "createdAt", "edited", "fields", "lastModified", "note", "order", "schema", "seen", "source", "status"]);
  assert.equal(b.schema, 1);
  assert.equal(b.status, "ACTIVE");
  assert.equal(b.columnId, "c_new");
  assert.equal(b.seen, false);
  assert.equal(b.createdAt, 1_766_000_100_000);
  assert.deepEqual(b.source, { kind: "GOOGLE_FORMS", responseId: "b", receivedAt: 1_766_000_100_000 });
  assert.deepEqual(b.fields, { f_first: "Léa", [lib.questionFieldId("k9")]: "Bar" });
  // Oldest first: b (receivedAt 0) is index 0, a is index 1, just below it.
  assert.equal(b.order, -1_766_000_100);
  assert.equal(a.order, -1_766_000_100 - 0.001);
});

test("a refused card is counted and logged with its id and code only", async () => {
  const db = seeded();
  const batch = formsBatch([resp("a", 10), resp("b", 20)]);
  const refusedId = lib.responseDocId("GOOGLE_FORMS", "F", "a");
  db.refused.add(`orgs/${ORG}/onboardingPeople/${refusedId}`);
  const lines = [];
  const original = process.stdout.write.bind(process.stdout);
  const originalErr = process.stderr.write.bind(process.stderr);
  process.stdout.write = (chunk, ...rest) => (lines.push(String(chunk)), true);
  process.stderr.write = (chunk, ...rest) => (lines.push(String(chunk)), true);
  let outcome;
  try {
    outcome = await lib.importResponses(db, ORG, batch, batch.responses, 1_000_000);
  } finally {
    process.stdout.write = original;
    process.stderr.write = originalErr;
  }
  assert.deepEqual(outcome, { created: 1, existing: 0, failed: 1, code: "" });
  const text = lines.join("");
  assert.ok(text.includes(refusedId));
  assert.ok(text.includes("7"));
  assert.equal(text.includes("Léa"), false);
  assert.equal(lib.intakeAfterImport(batch, outcome, "x", 1), null);
});

test("a repeated response in one batch makes one card", async () => {
  const db = seeded();
  const batch = formsBatch([resp("a", 10), resp("a", 11)]);
  assert.deepEqual(await lib.importResponses(db, ORG, batch, batch.responses, 1_000_000), { created: 1, existing: 1, failed: 0, code: "" });
});

test("recordIntake writes only for the linked form", async () => {
  const db = seeded();
  assert.equal(await lib.recordIntake(db, ORG, "GOOGLE_FORMS|F", { lastCheckAt: 1 }), true);
  assert.deepEqual(db.docs.get(`${CONFIG}/intake`), { lastCheckAt: 1 });
  assert.equal(await lib.recordIntake(db, ORG, "GOOGLE_FORMS|OTHER", { lastCheckAt: 2 }), false);
  assert.deepEqual(db.docs.get(`${CONFIG}/intake`), { lastCheckAt: 1 });
});

test("new questions become fields in the app's shape, within the limit, never over an unreadable list", async () => {
  const db = seeded();
  const questions = [{ key: "k1", label: "Prénom" }, { key: "k2", label: "Ville" }];
  assert.equal(await lib.syncFields(db, ORG, questions, false, 77), "SAVED");
  const saved = db.docs.get(`${CONFIG}/fields`);
  assert.deepEqual(saved, {
    schema: 1, lastModified: 77,
    fields: [fieldsDoc.fields[0], { id: lib.questionFieldId("k2"), label: "Ville", target: "CUSTOM", primary: false, active: true, sourceKey: "k2" }],
  });
  assert.equal(await lib.syncFields(db, ORG, questions, false, 78), "UNCHANGED");
  assert.equal(db.docs.get(`${CONFIG}/fields`).lastModified, 77);

  const locked = seeded({ [`${CONFIG}/fields`]: { schema: 2, fields: [] } });
  assert.equal(await lib.syncFields(locked, ORG, questions, false, 1), "LOCKED");
  const absent = fakeDb({ [`${CONFIG}/board`]: board });
  assert.equal(await lib.syncFields(absent, ORG, questions, false, 1), "NO_FIELDS");
  assert.deepEqual([...locked.writes, ...absent.writes], []);
});

// ---- Every group of the shared file runs here ----

after(() => {
  // A group added to onboarding-cases.json without a test here would be skipped in silence.
  assert.deepEqual([...RUN].sort(), Object.keys(CASES).sort(), "every group of onboarding-cases.json is run by the Node test");
});
