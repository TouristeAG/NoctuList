// The Intégration reception link (src/onboardingHook.ts), without emulator: the pure parsers, and handleHook over an
// in-memory Firestore. Run after `npm run build`. Every payload here is invented; the shapes follow each provider's
// documented webhook format (see the Task 11 report).
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import * as lib from "../lib/index.js";

const TOKEN = "Ab3dEf6hIj9lMn2pQr5tUv8xYz1bCd4f";
const OTHER = "Zz3dEf6hIj9lMn2pQr5tUv8xYz1bCd4f";
const JSON_TYPE = "application/json";
const FORM_TYPE = "application/x-www-form-urlencoded";
const buf = (text) => Buffer.from(text, "utf8");
const json = (value) => buf(JSON.stringify(value));
const hex = (b) => createHash("sha256").update(b).digest("hex");

function multipart(parts, boundary = "----b0und4ry") {
  let out = "";
  for (const p of parts) {
    out += `--${boundary}\r\nContent-Disposition: form-data; name="${p.name}"${p.filename ? `; filename="${p.filename}"` : ""}\r\n`;
    if (p.type) out += `Content-Type: ${p.type}\r\n`;
    out += `\r\n${p.value}\r\n`;
  }
  out += `--${boundary}--\r\n`;
  return { raw: buf(out), contentType: `multipart/form-data; boundary=${boundary}` };
}

// ---- path and token ----

test("the path gives organisation and token", () => {
  assert.deepEqual(lib.parseHookPath(`/h/org1/${TOKEN}`), { orgId: "org1", token: TOKEN });
  assert.deepEqual(lib.parseHookPath(`/h/Org_A-9/${TOKEN}`), { orgId: "Org_A-9", token: TOKEN });
  assert.deepEqual(lib.parseHookPath(`/h/${"a".repeat(64)}/${TOKEN}`), { orgId: "a".repeat(64), token: TOKEN });
});

test("anything else is refused", () => {
  for (const path of [
    "/h/org", "/h/org/short", `/x/org/${TOKEN}`, `/h/org/${TOKEN.slice(0, 31)}-`, `/h/org/${TOKEN}/`, `/h/org/${TOKEN}x`,
    `/h//${TOKEN}`, `/h/${"a".repeat(65)}/${TOKEN}`, `/h/org.1/${TOKEN}`, `/h/../${TOKEN}`, `/h/__proto__/${TOKEN}`,
    `/h/__x__/${TOKEN}`, `/h/org%2F1/${TOKEN}`, `h/org/${TOKEN}`, `/h/org/${TOKEN}?a=1`, "", "/",
  ]) {
    assert.equal(lib.parseHookPath(path), null, path);
  }
});

test("a token matches only itself", () => {
  assert.equal(lib.tokenMatches(TOKEN, TOKEN), true);
  assert.equal(lib.tokenMatches(OTHER, TOKEN), false);
  assert.equal(lib.tokenMatches(TOKEN.toLowerCase(), TOKEN), false);
  assert.equal(lib.tokenMatches(TOKEN, undefined), false);
  assert.equal(lib.tokenMatches(TOKEN, null), false);
  assert.equal(lib.tokenMatches(TOKEN, 42), false);
  assert.equal(lib.tokenMatches(TOKEN, { token: TOKEN }), false);
  // A stored value that is not a well-formed token never matches, not even itself.
  assert.equal(lib.tokenMatches("", ""), false);
  assert.equal(lib.tokenMatches("short", "short"), false);
});

// ---- multipart ----

test("a multipart body gives its text fields and skips files", () => {
  const { raw, contentType } = multipart([
    { name: "submissionID", value: "5512345678901234567" },
    { name: "q3_name", value: "Léa Dupont" },
    { name: "upload", filename: "passport.pdf", type: "application/pdf", value: "%PDF-1.4 binary" },
    { name: "note", value: "ligne 1\r\nligne 2" },
  ]);
  const parts = lib.parseMultipart(raw, contentType);
  assert.deepEqual({ ...parts }, { submissionID: "5512345678901234567", q3_name: "Léa Dupont", note: "ligne 1\r\nligne 2" });
});

test("a multipart body with a quoted boundary, a proto name and a repeated name", () => {
  const { raw } = multipart([{ name: "__proto__", value: "x" }, { name: "c", value: "1" }, { name: "c", value: "2" }], "a b");
  const parts = lib.parseMultipart(raw, 'multipart/form-data; boundary="a b"');
  assert.equal(Object.getPrototypeOf(parts), Object.prototype);
  assert.ok(Object.prototype.hasOwnProperty.call(parts, "__proto__"));
  assert.equal(parts.c, "1, 2");
});

test("a broken multipart body is refused", () => {
  const { raw, contentType } = multipart([{ name: "a", value: "1" }]);
  assert.equal(lib.parseMultipart(raw, "multipart/form-data"), null);
  assert.equal(lib.parseMultipart(raw, "multipart/form-data; boundary=other"), null);
  assert.equal(lib.parseMultipart(raw.subarray(0, raw.length - 10), contentType), null);
  assert.equal(lib.parseMultipart(buf("--x\r\nno headers end"), "multipart/form-data; boundary=x"), null);
});

// ---- providers ----

const tallyBody = {
  eventId: "e-1",
  eventType: "FORM_RESPONSE",
  createdAt: "2026-12-19T10:00:01.000Z",
  data: {
    responseId: "rsp-42",
    submissionId: "rsp-42",
    respondentId: "who-1",
    formId: "frm",
    formName: "Bénévoles",
    createdAt: "2026-12-19T10:00:00.000Z",
    fields: [
      { key: "question_a", label: "Prénom", type: "INPUT_TEXT", value: "Léa" },
      { key: "question_b", label: "E-mail", type: "INPUT_EMAIL", value: "lea@example.org" },
      { key: "question_c", label: "Âge", type: "INPUT_NUMBER", value: 19 },
      {
        key: "question_d", label: "Postes", type: "CHECKBOXES", value: ["o1", "o3"],
        options: [{ id: "o1", text: "Bar" }, { id: "o2", text: "Vestiaire" }, { id: "o3", text: "Entrée" }],
      },
      { key: "question_d_o1", label: "Postes (Bar)", type: "CHECKBOXES", value: true },
      { key: "question_d_o2", label: "Postes (Vestiaire)", type: "CHECKBOXES", value: false },
      { key: "question_e", label: "Taille", type: "DROPDOWN", value: ["s2"], options: [{ id: "s1", text: "S" }, { id: "s2", text: "M" }] },
      {
        key: "question_f", label: "Photo", type: "FILE_UPLOAD",
        value: [{ id: "file1", name: "lea.jpg", url: "https://storage.example/lea.jpg", mimeType: "image/jpeg", size: 1234 }],
      },
      { key: "question_g", label: "Remarque", type: "TEXTAREA", value: null },
    ],
  },
};

test("a tally body gives labels, values and option texts", () => {
  const s = lib.parseHookBody(json(tallyBody), JSON_TYPE);
  assert.equal(s.format, "tally");
  assert.equal(s.responseId, "rsp-42");
  assert.equal(s.receivedAt, Date.parse("2026-12-19T10:00:00.000Z"));
  assert.deepEqual(s.questions, [
    { key: "question_a", label: "Prénom" },
    { key: "question_b", label: "E-mail" },
    { key: "question_c", label: "Âge" },
    { key: "question_d", label: "Postes" },
    { key: "question_e", label: "Taille" },
    { key: "question_f", label: "Photo" },
    { key: "question_g", label: "Remarque" },
  ]);
  assert.deepEqual(s.answers, [
    ["question_a", "Léa"],
    ["question_b", "lea@example.org"],
    ["question_c", "19"],
    ["question_d", "Bar, Entrée"],
    ["question_e", "M"],
    ["question_f", "https://storage.example/lea.jpg"],
  ]);
});

const typeformBody = {
  event_id: "ev",
  event_type: "form_response",
  form_response: {
    form_id: "abc",
    token: "tok-77",
    submitted_at: "2026-12-19T09:30:00Z",
    landed_at: "2026-12-19T09:28:00Z",
    hidden: { source: "affiche" },
    definition: {
      id: "abc",
      title: "Bénévoles",
      fields: [
        { id: "f1", ref: "first", title: "Ton prénom", type: "short_text" },
        { id: "f2", title: "Ton e-mail", type: "email" },
        { id: "f3", ref: "jobs", title: "Postes", type: "multiple_choice" },
        { id: "f4", ref: "ok", title: "Majeur ?", type: "yes_no" },
        { id: "f5", ref: "cv", title: "CV", type: "file_upload" },
        { id: "f6", ref: "intro", title: "Merci !", type: "statement" },
        { id: "f7", ref: "phone", title: "Téléphone", type: "phone_number" },
      ],
    },
    answers: [
      { type: "text", text: "Noé", field: { id: "f1", ref: "first", type: "short_text" } },
      { type: "email", email: "noe@example.org", field: { id: "f2", type: "email" } },
      { type: "choices", choices: { ids: ["a", "b"], labels: ["Bar", "Entrée"], other: "Son" }, field: { id: "f3", ref: "jobs" } },
      { type: "boolean", boolean: true, field: { id: "f4", ref: "ok" } },
      { type: "file_url", file_url: "https://files.example/cv.pdf", field: { id: "f5", ref: "cv" } },
      { type: "phone_number", phone_number: "+41790000000", field: { id: "f7", ref: "phone" } },
      { type: "text", text: "sans définition", field: { id: "zz", ref: "lost" } },
    ],
  },
};

test("a typeform body takes labels from its definition", () => {
  const s = lib.parseHookBody(json(typeformBody), "application/json; charset=utf-8");
  assert.equal(s.format, "typeform");
  assert.equal(s.responseId, "tok-77");
  assert.equal(s.receivedAt, Date.parse("2026-12-19T09:30:00Z"));
  assert.deepEqual(s.questions, [
    { key: "first", label: "Ton prénom" },
    { key: "f2", label: "Ton e-mail" },
    { key: "jobs", label: "Postes" },
    { key: "ok", label: "Majeur ?" },
    { key: "cv", label: "CV" },
    { key: "phone", label: "Téléphone" },
    { key: "lost", label: "lost" },
    { key: "hidden.source", label: "source" },
  ]);
  assert.deepEqual(s.answers, [
    ["first", "Noé"],
    ["f2", "noe@example.org"],
    ["jobs", "Bar, Entrée, Son"],
    ["ok", "true"],
    ["cv", "https://files.example/cv.pdf"],
    ["phone", "+41790000000"],
    ["lost", "sans définition"],
    ["hidden.source", "affiche"],
  ]);
});

const jotformRaw = {
  slug: "submit/231234567890",
  jsExecutionTracker: "build-date-1",
  submitSource: "form",
  submitDate: "1797700000000",
  buildDate: "1797600000000",
  uploadServerUrl: "https://upload.example",
  eventObserver: "1",
  q3_name: { first: "Ana", last: "Silva" },
  q4_email: "ana@example.org",
  q5_postes: ["Bar", "Vestiaire"],
  q6_vide: "",
  event_id: "1797700000000_231234567890_abc",
  timeToSubmit: "33",
  path: "/submit/231234567890",
};

test("a jotform body uses rawRequest and drops the technical fields", () => {
  const { raw, contentType } = multipart([
    { name: "action", value: "" },
    { name: "webhookURL", value: "https://site.example/h/org1/xyz" },
    { name: "username", value: "asso" },
    { name: "formID", value: "231234567890" },
    { name: "type", value: "WEB" },
    { name: "formTitle", value: "Bénévoles" },
    { name: "submissionID", value: "5799999999999999999" },
    { name: "ip", value: "203.0.113.9" },
    { name: "pretty", value: "Nom:Ana Silva, E-mail:ana@example.org" },
    { name: "rawRequest", value: JSON.stringify(jotformRaw) },
  ]);
  const s = lib.parseHookBody(raw, contentType);
  assert.equal(s.format, "jotform");
  assert.equal(s.responseId, "5799999999999999999");
  assert.deepEqual(s.questions, [
    { key: "q3_name", label: "name" },
    { key: "q4_email", label: "email" },
    { key: "q5_postes", label: "postes" },
    { key: "q6_vide", label: "vide" },
  ]);
  assert.deepEqual(s.answers, [["q3_name", "Ana Silva"], ["q4_email", "ana@example.org"], ["q5_postes", "Bar, Vestiaire"]]);
});

test("a jotform body without rawRequest uses its other fields", () => {
  const body = new URLSearchParams([
    ["submissionID", "123"], ["formID", "9"], ["ip", "203.0.113.9"], ["eventObserver", "1"], ["slug", "s"],
    ["webhookURL", "u"], ["username", "x"], ["type", "WEB"], ["pretty", "p"], ["Prénom", "Ana"],
  ]).toString();
  const s = lib.parseHookBody(buf(body), FORM_TYPE);
  assert.equal(s.format, "jotform");
  assert.equal(s.responseId, "123");
  assert.deepEqual(s.answers, [["Prénom", "Ana"]]);
});

test("a flat json object is its own questions", () => {
  const raw = json({ "Prénom": "Léa", "Nom": "Martin", age: 20, ok: false, postes: ["Bar", 2], adresse: { rue: "Rue 1", ville: "Genève" }, vide: "  " });
  const s = lib.parseHookBody(raw, JSON_TYPE);
  assert.equal(s.format, "flat");
  assert.equal(s.receivedAt, 0);
  assert.deepEqual(s.questions.map((q) => [q.key, q.label]), [
    ["Prénom", "Prénom"], ["Nom", "Nom"], ["age", "age"], ["ok", "ok"], ["postes", "postes"], ["adresse", "adresse"], ["vide", "vide"],
  ]);
  assert.deepEqual(s.answers, [
    ["Prénom", "Léa"], ["Nom", "Martin"], ["age", "20"], ["ok", "false"], ["postes", "Bar, 2"], ["adresse", "Rue 1 Genève"],
  ]);
});

test("a form encoded body is read like a flat object", () => {
  const raw = buf("pr%C3%A9nom=L%C3%A9a&nom=Martin+Dupont&postes=Bar&postes=Entr%C3%A9e&vide=");
  const s = lib.parseHookBody(raw, `${FORM_TYPE}; charset=UTF-8`);
  assert.equal(s.format, "flat");
  assert.deepEqual(s.questions.map((q) => q.key), ["prénom", "nom", "postes", "vide"]);
  assert.deepEqual(s.answers, [["prénom", "Léa"], ["nom", "Martin Dupont"], ["postes", "Bar"], ["postes", "Entrée"]]);
});

test("without an identifier the id is the hash of the body", () => {
  const raw = json({ "Prénom": "Léa" });
  assert.equal(lib.parseHookBody(raw, JSON_TYPE).responseId, hex(raw));
  const form = buf("a=1&b=2");
  assert.equal(lib.parseHookBody(form, FORM_TYPE).responseId, hex(form));
  // Multipart: a retry has another boundary, so the id is the hash of the parts, not of the bytes.
  const one = multipart([{ name: "a", value: "1" }], "one");
  const two = multipart([{ name: "a", value: "1" }], "two");
  assert.equal(lib.parseHookBody(one.raw, one.contentType).responseId, lib.parseHookBody(two.raw, two.contentType).responseId);
  assert.notEqual(
    lib.parseHookBody(one.raw, one.contentType).responseId,
    lib.parseHookBody(multipart([{ name: "a", value: "2" }]).raw, multipart([{ name: "a", value: "2" }]).contentType).responseId,
  );
});

test("sixty one questions keep sixty", () => {
  const body = {};
  for (let i = 1; i <= 61; i++) body[`q${i}`] = `v${i}`;
  const s = lib.parseHookBody(json(body), JSON_TYPE);
  assert.equal(s.questions.length, 60);
  assert.equal(s.answers.length, 60);
  assert.ok(!s.answers.some(([k]) => k === "q61"));
});

test("an empty object is refused", () => {
  for (const raw of ["{}", '{"a":""}', '{"a":null,"b":[]}', "[]", '"text"', "42", "null", "{", ""]) {
    assert.equal(lib.parseHookBody(buf(raw), JSON_TYPE), null, raw);
  }
  assert.equal(lib.parseHookBody(buf(""), FORM_TYPE), null);
  assert.equal(lib.parseHookBody(json({ data: { fields: [] } }), JSON_TYPE), null);
});

// ---- untrusted payloads ----

test("only json, form encoded and multipart bodies are read", () => {
  const raw = json({ a: "1" });
  for (const type of ["text/plain", "application/xml", "", "application/jsonx", "text/json"]) {
    assert.equal(lib.parseHookBody(raw, type), null, type);
  }
  assert.notEqual(lib.parseHookBody(raw, "Application/JSON"), null);
});

test("labels and values are cut, keys are bounded", () => {
  const s = lib.parseHookBody(json({ ["k".repeat(500)]: "v".repeat(5000) }), JSON_TYPE);
  assert.equal(s.questions[0].label.length, 200);
  assert.ok(s.questions[0].key.length <= 200);
  assert.equal(s.answers[0][1].length, 2000);
  assert.equal(s.answers[0][0], s.questions[0].key);
});

test("prototype keys stay plain data", () => {
  const raw = buf('{"__proto__":{"polluted":"yes"},"constructor":"c","prototype":"p","Prénom":"Léa"}');
  const s = lib.parseHookBody(raw, JSON_TYPE);
  assert.deepEqual(s.questions.map((q) => q.key), ["__proto__", "constructor", "prototype", "Prénom"]);
  assert.deepEqual(s.answers[0], ["__proto__", "yes"]);
  assert.equal({}.polluted, undefined);
  assert.equal(Object.prototype.polluted, undefined);
});

test("deep nesting and long arrays do not break the parser", () => {
  const deep = "[".repeat(20000) + "]".repeat(20000);
  const s = lib.parseHookBody(buf(`{"a":${deep},"b":"ok"}`), JSON_TYPE);
  assert.deepEqual(s.answers, [["b", "ok"]]);
  const wide = lib.parseHookBody(json({ a: Array.from({ length: 10000 }, (_, i) => i) }), JSON_TYPE);
  assert.ok(wide.answers[0][1].length <= 2000 && wide.answers[0][1].length > 1990);
});

test("duplicate labels keep distinct keys", () => {
  const body = { ...tallyBody, data: { ...tallyBody.data, fields: [
    { key: "a", label: "Nom", value: "Un" }, { key: "b", label: "Nom", value: "Deux" }, { key: "a", label: "Nom bis", value: "Trois" },
  ] } };
  const s = lib.parseHookBody(json(body), JSON_TYPE);
  assert.deepEqual(s.questions, [{ key: "a", label: "Nom" }, { key: "b", label: "Nom" }]);
  assert.deepEqual(s.answers, [["a", "Un"], ["b", "Deux"], ["a", "Trois"]]);
});

test("a provider id that is not text is hashed instead", () => {
  const body = { ...tallyBody, data: { ...tallyBody.data, responseId: { x: 1 }, submissionId: ["rsp-42"] } };
  const raw = json(body);
  assert.equal(lib.parseHookBody(raw, JSON_TYPE).responseId, hex(raw));
  const t = { form_response: { ...typeformBody.form_response, token: "   " } };
  assert.equal(lib.parseHookBody(json(t), JSON_TYPE).responseId, hex(json(t)));
});

test("a body that is not utf-8 is refused", () => {
  assert.equal(lib.parseHookBody(Buffer.from([0x7b, 0x22, 0x61, 0x22, 0x3a, 0x22, 0xe9, 0x22, 0x7d]), JSON_TYPE), null);
});

// ---- the no-adoption rule for fields received after linking ----

test("a question received after linking gets its own field and never adopts one", () => {
  const defaults = [
    { id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "" },
    { id: "f_email", label: "E-mail", target: "EMAIL", primary: true, active: true, sourceKey: "" },
  ];
  const questions = [{ key: "question_a", label: "Prénom" }, { key: "question_p", label: "Téléphone" }];
  const out = lib.fieldsForSource(defaults, questions, false, false);
  assert.deepEqual(out.slice(0, 2), defaults);
  assert.deepEqual(out.slice(2), [
    { id: lib.questionFieldId("question_a"), label: "Prénom", target: "CUSTOM", primary: false, active: true, sourceKey: "question_a" },
    { id: lib.questionFieldId("question_p"), label: "Téléphone", target: "PHONE", primary: true, active: true, sourceKey: "question_p" },
  ]);
  // The default still adopts.
  assert.equal(lib.fieldsForSource(defaults, questions, false)[0].sourceKey, "question_a");
});

// ---- handleHook over an in-memory Firestore ----

function fakeDb(initial = {}) {
  const docs = new Map(Object.entries(initial).map(([k, v]) => [k, structuredClone(v)]));
  const reads = [];
  const writes = [];
  const refused = new Set();
  const snap = (path) => ({
    exists: docs.has(path),
    data: () => (docs.has(path) ? structuredClone(docs.get(path)) : undefined),
    get: (field) => docs.get(path)?.[field],
  });
  const put = (path, data, opts) => {
    writes.push(path);
    docs.set(path, opts?.merge ? { ...(docs.get(path) ?? {}), ...structuredClone(data) } : structuredClone(data));
  };
  return {
    docs, reads, writes, refused,
    doc: (path) => ({
      path,
      get: async () => (reads.push(path), snap(path)),
      create: async (data) => {
        if (refused.has(path)) throw Object.assign(new Error("PERMISSION_DENIED"), { code: 7 });
        if (docs.has(path)) throw Object.assign(new Error("ALREADY_EXISTS"), { code: 6 });
        put(path, data);
      },
      set: async (data, opts) => put(path, data, opts),
    }),
    runTransaction: async (fn) => {
      const pending = [];
      const result = await fn({
        get: async (ref) => (reads.push(ref.path), snap(ref.path)),
        set: (ref, data, opts) => pending.push([ref.path, data, opts]),
      });
      for (const [path, data, opts] of pending) put(path, data, opts);
      return result;
    },
  };
}

const ORG = "org1";
const NOW = 1_797_700_000_000;
const HOUR = 3_600_000;
const C = (org = ORG) => `orgs/${org}/onboardingConfig`;
const P = (org = ORG) => `orgs/${org}/onboardingPrivate`;
const hookSource = { schema: 1, lastModified: 1, kind: "WEBHOOK", sourceId: "hook", title: "", questions: [], timestamped: false };
const defaultFields = { schema: 1, lastModified: 1, fields: [
  { id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "" },
] };

function orgDocs(org = ORG, { space = true, token = TOKEN, source = hookSource, fields = defaultFields } = {}) {
  return {
    ...(space ? { [`orgs/${org}/institutionSettings/space_onboarding_enabled`]: { value: "true" } } : {}),
    ...(token !== null ? { [`${P(org)}/webhook`]: { schema: 1, lastModified: 1, token, createdAt: 1 } } : {}),
    [`${C(org)}/board`]: { schema: 1, lastModified: 1, columns: [{ id: "c_new", name: "Nouveaux" }], arrivalColumnId: "c_new", checks: [] },
    ...(source !== null ? { [`${C(org)}/source`]: source } : {}),
    ...(fields !== null ? { [`${C(org)}/fields`]: fields } : {}),
  };
}

const post = (body, { path = `/h/${ORG}/${TOKEN}`, contentType = JSON_TYPE, method = "POST" } = {}) =>
  ({ method, path, contentType, rawBody: Buffer.isBuffer(body) ? body : json(body) });
const cardsOf = (db, org = ORG) => [...db.docs.keys()].filter((p) => p.startsWith(`orgs/${org}/onboardingPeople/`));

test("handleHook: a good call creates one card, adds its questions and fields, and records the intake", async () => {
  const db = fakeDb(orgDocs());
  const r = await lib.handleHook(db, post(tallyBody), NOW);
  assert.deepEqual(r, { status: 200, body: '{"ok":true}' });
  const cards = cardsOf(db);
  assert.deepEqual(cards, [`orgs/${ORG}/onboardingPeople/${lib.responseDocId("WEBHOOK", "hook", "rsp-42")}`]);
  const card = db.docs.get(cards[0]);
  assert.equal(card.source.kind, "WEBHOOK");
  assert.equal(card.fields.f_first, "Léa", "the free default field of its target is adopted: the card has a name");
  assert.equal(card.fields[lib.questionFieldId("question_b")], "lea@example.org");
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 7);
  const fields = db.docs.get(`${C()}/fields`).fields;
  assert.equal(fields[0].sourceKey, "question_a");
  assert.equal(fields.length, 7);
  const intake = db.docs.get(`${C()}/intake`);
  assert.equal(intake.lastCheckBy, "SERVER");
  assert.equal(intake.lastCheckCount, 1);
  assert.equal(intake.lastErrorCode, "");
  assert.equal(intake.cursor, undefined);
  assert.deepEqual(db.docs.get(`${P()}/hookRate`), { schema: 1, lastModified: NOW, hour: Math.floor(NOW / HOUR), count: 1, questions: 0 });
});

test("handleHook: a retried delivery makes one card and still answers 200", async () => {
  const db = fakeDb(orgDocs());
  assert.equal((await lib.handleHook(db, post(tallyBody), NOW)).status, 200);
  assert.equal((await lib.handleHook(db, post(tallyBody), NOW + 1000)).status, 200);
  assert.equal(cardsOf(db).length, 1);
  assert.equal(db.docs.get(`${C()}/intake`).lastCheckCount, 0);
});

test("handleHook: without usable fields no card is written and the sender retries", async () => {
  const absent = fakeDb(orgDocs(ORG, { fields: null }));
  assert.equal((await lib.handleHook(absent, post({ "Prénom": "Léa" }), NOW)).status, 500);
  assert.equal(cardsOf(absent).length, 0);
  assert.equal(absent.docs.has(`${C()}/fields`), false, "the app owns the default fields");
  const locked = fakeDb(orgDocs(ORG, { fields: { schema: 2, fields: [] } }));
  assert.equal((await lib.handleHook(locked, post({ "Prénom": "Léa" }), NOW)).status, 500);
  assert.equal(cardsOf(locked).length, 0);
  const failing = fakeDb(orgDocs());
  const run = failing.runTransaction;
  failing.runTransaction = async (fn) => {
    let fieldsRead = false;
    const out = await run(async (tx) => fn({ ...tx, get: async (ref) => {
      if (ref.path.endsWith("/fields")) fieldsRead = true;
      return tx.get(ref);
    } }));
    if (fieldsRead) throw Object.assign(new Error("ABORTED"), { code: 10 });
    return out;
  };
  assert.equal((await lib.handleHook(failing, post({ "Prénom": "Léa" }), NOW)).status, 500);
  assert.equal(cardsOf(failing).length, 0);
});

test("syncFields re-checks the linked source inside its transaction", async () => {
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, kind: "GOOGLE_FORMS", sourceId: "F" } }));
  const questions = [{ key: "a", label: "A" }];
  assert.equal(await lib.syncFields(db, ORG, questions, false, NOW, true, "WEBHOOK|hook"), "NOT_LINKED");
  assert.deepEqual(db.writes, []);
  assert.equal(await lib.syncFields(db, ORG, questions, false, NOW, true, "GOOGLE_FORMS|F"), "SAVED");
});

test("handleHook: every refusal of the organisation is the same 404, and writes nothing", async () => {
  const cases = [
    ["wrong token", orgDocs(), `/h/${ORG}/${OTHER}`],
    ["unknown organisation", {}, `/h/nobody/${TOKEN}`],
    ["disabled space", orgDocs(ORG, { space: false }), `/h/${ORG}/${TOKEN}`],
    ["no token stored", orgDocs(ORG, { token: null }), `/h/${ORG}/${TOKEN}`],
    ["malformed stored token", orgDocs(ORG, { token: "short" }), `/h/${ORG}/${TOKEN}`],
    ["google form linked", orgDocs(ORG, { source: { ...hookSource, kind: "GOOGLE_FORMS", sourceId: "F" } }), `/h/${ORG}/${TOKEN}`],
    ["no source", orgDocs(ORG, { source: null }), `/h/${ORG}/${TOKEN}`],
    ["bad path", orgDocs(), `/h/${ORG}/x`],
  ];
  const answers = [];
  for (const [name, docs, path] of cases) {
    const db = fakeDb(docs);
    const r = await lib.handleHook(db, post(tallyBody, { path }), NOW);
    assert.equal(r.status, 404, name);
    assert.deepEqual(db.writes, [], name);
    answers.push(r.body);
    // Without the token: one read and nothing else, whatever exists. With it: the setting and the source too.
    const withToken = ["disabled space", "google form linked", "no source"].includes(name);
    if (name !== "bad path") assert.equal(db.reads.length, withToken ? 3 : 1, `${name}: reads`);
  }
  assert.equal(new Set(answers).size, 1);
  assert.ok(!answers[0].includes(TOKEN) && !answers[0].includes(ORG));
});

test("handleHook: method, size and body errors", async () => {
  const db = fakeDb(orgDocs());
  assert.equal((await lib.handleHook(db, post(tallyBody, { method: "GET" }), NOW)).status, 405);
  assert.equal((await lib.handleHook(db, post(tallyBody, { method: "OPTIONS" }), NOW)).status, 405);
  const big = Buffer.alloc(lib.HOOK_MAX_BYTES + 1, 0x20);
  assert.equal((await lib.handleHook(db, post(big), NOW)).status, 413);
  assert.deepEqual(db.writes, [], "nothing counted before the token");
  assert.equal((await lib.handleHook(db, post(Buffer.alloc(lib.HOOK_MAX_BYTES, 0x20)), NOW)).status, 400);
  assert.equal((await lib.handleHook(db, post(buf("a=1"), { contentType: "text/plain" }), NOW)).status, 400);
  assert.equal((await lib.handleHook(db, { method: "POST", path: `/h/${ORG}/${TOKEN}`, contentType: JSON_TYPE, rawBody: undefined }, NOW)).status, 400);
  assert.equal(cardsOf(db).length, 0);
});

test("handleHook: the server's probe through the site costs no read and is logged as a probe", async () => {
  const db = fakeDb(orgDocs());
  const lines = [];
  const out = process.stdout.write.bind(process.stdout);
  process.stdout.write = (chunk) => (lines.push(String(chunk)), true);
  try {
    assert.equal((await lib.handleHook(db, { method: "GET", path: lib.HOOK_PROBE_PATH, contentType: "", rawBody: undefined }, NOW)).status, 405);
    assert.equal((await lib.handleHook(db, post(tallyBody, { method: "GET" }), NOW)).status, 405);
  } finally {
    process.stdout.write = out;
  }
  assert.deepEqual(db.reads, []);
  assert.deepEqual(db.writes, []);
  const text = lines.join("");
  assert.equal((text.match(/"code":"PROBE"/g) ?? []).length, 1, text);
  assert.equal((text.match(/"code":"METHOD"/g) ?? []).length, 1, text);
});

test("handleHook: the sixty first call of the hour answers 429 and the next hour starts again", async () => {
  const db = fakeDb(orgDocs());
  for (let i = 0; i < lib.HOOK_PER_HOUR; i++) {
    assert.equal((await lib.handleHook(db, post({ n: String(i) }), NOW)).status, 200, `call ${i}`);
  }
  assert.equal((await lib.handleHook(db, post({ n: "61" }), NOW)).status, 429);
  assert.equal(db.docs.get(`${P()}/hookRate`).count, 60);
  assert.equal((await lib.handleHook(db, post({ n: "62" }), NOW + HOUR)).status, 200);
  assert.equal(db.docs.get(`${P()}/hookRate`).count, 1);
  assert.equal(cardsOf(db).length, 61);
});

test("handleHook: an unreadable rate counter closes the link", async () => {
  for (const bad of [{ hour: "x", count: 1 }, { hour: Math.floor(NOW / HOUR) }, { hour: 1, count: -1 }, { hour: 1.5, count: 1 }]) {
    const db = fakeDb({ ...orgDocs(), [`${P()}/hookRate`]: { schema: 1, ...bad } });
    assert.equal((await lib.handleHook(db, post(tallyBody), NOW)).status, 429, JSON.stringify(bad));
    assert.equal(cardsOf(db).length, 0);
  }
});

test("handleHook: a refused card answers 500 so the sender tries again", async () => {
  const db = fakeDb(orgDocs());
  db.refused.add(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("WEBHOOK", "hook", "rsp-42")}`);
  assert.equal((await lib.handleHook(db, post(tallyBody), NOW)).status, 500);
  assert.equal(db.docs.has(`${C()}/intake`), false);
});

test("handleHook: a Firestore outage answers 500 without detail", async () => {
  const db = fakeDb(orgDocs());
  db.doc = () => ({ get: async () => { throw Object.assign(new Error(`down ${TOKEN}`), { code: 14 }); } });
  const r = await lib.handleHook(db, post(tallyBody), NOW);
  assert.equal(r.status, 500);
  assert.ok(!r.body.includes(TOKEN) && !r.body.includes("down"));
});

test("handleHook: known questions are not added twice and new ones are appended", async () => {
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: [{ key: "Prénom", label: "Prénom" }] } }));
  await lib.handleHook(db, post({ "Prénom": "Léa", Nom: "Martin" }), NOW);
  await lib.handleHook(db, post({ "Prénom": "Noé", Ville: "Genève" }), NOW);
  assert.deepEqual(db.docs.get(`${C()}/source`).questions.map((q) => q.key), ["Prénom", "Nom", "Ville"]);
  const keys = db.docs.get(`${C()}/fields`).fields.map((f) => f.sourceKey);
  assert.deepEqual(keys, ["Prénom", "Nom", "Ville"]);
});

test("handleHook: questions and fields stop at sixty", async () => {
  const many = Array.from({ length: 59 }, (_, i) => ({ key: `old${i}`, label: `Old ${i}` }));
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: many } }));
  const body = {};
  for (let i = 0; i < 5; i++) body[`new${i}`] = "x";
  assert.equal((await lib.handleHook(db, post(body), NOW)).status, 200);
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 60);
  assert.ok(db.docs.get(`${C()}/fields`).fields.length <= 60);
});

test("handleHook: a counter of another schema and a failing counter transaction keep the link closed", async () => {
  const other = fakeDb({ ...orgDocs(), [`${P()}/hookRate`]: { schema: 2, hour: Math.floor(NOW / HOUR), count: 0 } });
  assert.equal((await lib.handleHook(other, post(tallyBody), NOW)).status, 429);
  assert.equal(cardsOf(other).length, 0);
  const badQuestions = fakeDb({ ...orgDocs(), [`${P()}/hookRate`]: { schema: 1, hour: Math.floor(NOW / HOUR), count: 0, questions: "x" } });
  assert.equal((await lib.handleHook(badQuestions, post(tallyBody), NOW)).status, 429);
  const failing = fakeDb(orgDocs());
  failing.runTransaction = async () => { throw Object.assign(new Error("UNAVAILABLE"), { code: 14 }); };
  assert.equal((await lib.handleHook(failing, post(tallyBody), NOW)).status, 500);
  assert.equal(cardsOf(failing).length, 0);
});

test("handleHook: at most ten new questions an hour once the link has questions", async () => {
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: [{ key: "Prénom", label: "Prénom" }] } }));
  const body = { "Prénom": "Léa" };
  for (let i = 1; i <= 12; i++) body[`junk${i}`] = `v${i}`;
  assert.equal((await lib.handleHook(db, post(body), NOW)).status, 200);
  const keys = () => db.docs.get(`${C()}/source`).questions.map((q) => q.key);
  assert.deepEqual(keys(), ["Prénom", ...Array.from({ length: 10 }, (_, i) => `junk${i + 1}`)]);
  assert.equal(db.docs.get(`${P()}/hookRate`).questions, 10);
  const card = db.docs.get(cardsOf(db)[0]);
  assert.equal(card.fields.f_first, "Léa");
  assert.equal(card.fields[lib.questionFieldId("junk10")], "v10");
  assert.equal(card.fields[lib.questionFieldId("junk11")], undefined, "no answer under a question that was not let in");
  assert.ok(!db.docs.get(`${C()}/fields`).fields.some((f) => f.sourceKey === "junk11"));
  // Same hour: no budget left, the card still comes in.
  assert.equal((await lib.handleHook(db, post({ "Prénom": "Noé", autre: "x" }), NOW + 1000)).status, 200);
  assert.equal(cardsOf(db).length, 2);
  assert.ok(!keys().includes("autre"));
  // Known questions never use the budget; the next hour lets new ones in again.
  assert.equal((await lib.handleHook(db, post({ "Prénom": "Ana", autre: "y" }), NOW + HOUR)).status, 200);
  assert.ok(keys().includes("autre"));
  assert.equal(db.docs.get(`${P()}/hookRate`).questions, 1);
});

test("handleHook: answered new questions are let in before unanswered ones", async () => {
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: [{ key: "Prénom", label: "Prénom" }] } }));
  // Typeform style: every declared question comes, most without an answer; the answered one is last.
  const body = { "Prénom": "Léa" };
  for (let i = 1; i <= 12; i++) body[`empty${i}`] = "";
  body.Ville = "Genève";
  assert.equal((await lib.handleHook(db, post(body), NOW)).status, 200);
  const keys = db.docs.get(`${C()}/source`).questions.map((q) => q.key);
  assert.equal(keys.length, 11);
  assert.ok(keys.includes("Ville"), keys.join());
  // The ones let in keep the order they came in.
  assert.deepEqual(keys.slice(1), [...Array.from({ length: 9 }, (_, i) => `empty${i + 1}`), "Ville"]);
  assert.equal(db.docs.get(cardsOf(db)[0]).fields[lib.questionFieldId("Ville")], "Genève");
});

test("handleHook: the new-question counter is read only when a later submission brings new questions", async () => {
  const rateReads = (db) => db.reads.filter((p) => p.endsWith("/hookRate")).length;
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: [{ key: "Prénom", label: "Prénom" }] } }));
  await lib.handleHook(db, post({ "Prénom": "Léa" }), NOW);
  assert.equal(rateReads(db), 1, "the call slot only");
  db.reads.length = 0;
  await lib.handleHook(db, post({ "Prénom": "Noé", Ville: "Genève" }), NOW);
  assert.equal(rateReads(db), 2, "the call slot and the question budget");
  const first = fakeDb(orgDocs());
  await lib.handleHook(first, post({ "Prénom": "Léa", Ville: "Genève" }), NOW);
  assert.equal(rateReads(first), 1, "the first submission has no budget to read");
});

test("handleHook: exactly ten new questions all come in", async () => {
  const db = fakeDb(orgDocs(ORG, { source: { ...hookSource, questions: [{ key: "Prénom", label: "Prénom" }] } }));
  const body = {};
  for (let i = 1; i <= 10; i++) body[`q${i}`] = "x";
  assert.equal((await lib.handleHook(db, post(body), NOW)).status, 200);
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 11);
  assert.equal((await lib.handleHook(db, post({ q11: "x" }), NOW)).status, 200);
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 11);
});

test("handleHook: the first submission of a link may bring sixty questions", async () => {
  const db = fakeDb(orgDocs());
  const body = {};
  for (let i = 1; i <= 60; i++) body[`q${i}`] = "x";
  assert.equal((await lib.handleHook(db, post(body), NOW)).status, 200);
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 60);
  assert.equal(db.docs.get(`${P()}/hookRate`).questions, 0);
});

// ---- small hardening ----

test("a multipart text part that is not utf-8 is refused", () => {
  const head = "--b\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\n";
  const raw = Buffer.concat([Buffer.from(head, "latin1"), Buffer.from([0xe9]), Buffer.from("\r\n--b--\r\n", "latin1")]);
  assert.equal(lib.parseHookBody(raw, "multipart/form-data; boundary=b"), null);
  assert.equal(lib.parseMultipart(raw, "multipart/form-data; boundary=b"), null);
});

test("control and format characters leave labels and keys", () => {
  const s = lib.parseHookBody(json({ "Pr\u00e9\u202enom\u0000\n": "L\u00e9a\u202e", "\u200b": "x", "k\u200b": "y" }), JSON_TYPE);
  assert.deepEqual(s.questions, [{ key: "Prénom", label: "Prénom" }, { key: "k", label: "k" }]);
  assert.deepEqual(s.answers, [["Prénom", "Léa\u202e"], ["k", "y"]]);
  const t = lib.parseHookBody(json({ ...tallyBody, data: { ...tallyBody.data, fields: [{ key: "a", label: "\u202e\u0007", value: "v" }] } }), JSON_TYPE);
  assert.deepEqual(t.questions, [{ key: "a", label: "a" }], "a label empty after cleaning is an untitled question");
});

test("a typeform with more than sixty questions keeps the answered ones", () => {
  const fields = Array.from({ length: 70 }, (_, i) => ({ id: `f${i}`, ref: `r${i}`, title: `Q${i}`, type: "short_text" }));
  const body = { form_response: { token: "t", submitted_at: "2026-12-19T09:30:00Z", definition: { fields },
    answers: [{ type: "text", text: "late", field: { id: "f69", ref: "r69" } }, { type: "text", text: "early", field: { id: "f0", ref: "r0" } }] } };
  const s = lib.parseHookBody(json(body), JSON_TYPE);
  assert.equal(s.questions.length, 60);
  assert.ok(s.questions.some((q) => q.key === "r69"));
  assert.deepEqual(s.answers, [["r69", "late"], ["r0", "early"]]);
});
