// The scheduled check of the Intégration space (onboardingCheck.ts, onboardingReaders.ts): Google tokens, the
// Forms and Sheets readers, and checkOrganisation / runOnboardingCheck over an in-memory Firestore. Every Google
// answer comes from a fake fetch: no test reaches Google or a Firebase project. Run after `npm run build`.
import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import * as lib from "../lib/index.js";

const SA = "123-compute@developer.gserviceaccount.com";
const META = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default";
const SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets.readonly";
const FORMS_SCOPES = ["https://www.googleapis.com/auth/forms.body.readonly", "https://www.googleapis.com/auth/forms.responses.readonly"];
const DAY = 86_400_000;
const NOW = 1_797_700_000_000;

const json = (status, body) => new Response(typeof body === "string" ? body : JSON.stringify(body), { status });

/**
 * Fake Google. [api]: url to [status, body text] or a function of the call count. Unknown API urls are 404.
 * [scopeRefused]: the metadata token with scopes is refused by the APIs (as on a runtime that ignores ?scopes=).
 */
function fakeGoogle({ api = {}, scopeRefused = false, metaStatus = 200, signStatus = 200 } = {}) {
  const calls = [];
  const f = async (url, init = {}) => {
    const u = String(url);
    calls.push({ url: u, init });
    if (u === `${META}/email`) return json(metaStatus, metaStatus === 200 ? SA : "secret text");
    if (u.startsWith(`${META}/token`)) {
      if (metaStatus !== 200) return json(metaStatus, { error: "secret text" });
      return json(200, { access_token: u.includes("?scopes=") ? "scoped-token" : "base-token", expires_in: 3000 });
    }
    if (u.includes(":signJwt")) {
      if (signStatus !== 200) return json(signStatus, { error: { message: "Permission iam.serviceAccounts.signJwt denied on Léa" } });
      return json(200, { keyId: "k", signedJwt: `h.${Buffer.from(JSON.parse(init.body).payload).toString("base64url")}.s` });
    }
    if (u === "https://oauth2.googleapis.com/token") return json(200, { access_token: "signed-token", expires_in: 3599 });
    const auth = init.headers?.Authorization ?? "";
    if (scopeRefused && auth === "Bearer scoped-token") {
      return json(403, { error: { code: 403, status: "PERMISSION_DENIED", details: [{ reason: "ACCESS_TOKEN_SCOPE_INSUFFICIENT" }] } });
    }
    const reply = api[u];
    if (reply === undefined) return json(404, { error: { code: 404 } });
    const [status, body] = typeof reply === "function" ? reply(calls.filter((c) => c.url === u).length) : reply;
    return json(status, body);
  };
  const apiCalls = () => calls.filter((c) => c.url.startsWith("https://sheets.") || c.url.startsWith("https://forms."));
  return { f, calls, apiCalls };
}

const depsOf = (g, extra = {}) => ({ fetch: g.f, now: () => NOW, ...extra });

beforeEach(() => lib.resetOnboardingGoogle());

// ---- Tokens ----

test("the metadata server is asked with the scopes", async () => {
  const g = fakeGoogle();
  const token = await lib.scopedToken(FORMS_SCOPES, "metadata", depsOf(g));
  assert.equal(token, "scoped-token");
  assert.equal(g.calls.length, 1);
  assert.equal(g.calls[0].url, `${META}/token?scopes=${FORMS_SCOPES.join(",")}`);
  assert.equal(g.calls[0].init.headers["Metadata-Flavor"], "Google");
  assert.deepEqual(lib.ONBOARDING_SCOPES, { sheets: [SHEETS_SCOPE], forms: FORMS_SCOPES });
});

test("tokens are cached per mode and scopes until a minute before expiry", async () => {
  const g = fakeGoogle();
  let now = NOW;
  const deps = { fetch: g.f, now: () => now };
  await lib.scopedToken(FORMS_SCOPES, "metadata", deps);
  await lib.scopedToken(FORMS_SCOPES, "metadata", deps);
  assert.equal(g.calls.length, 1);
  await lib.scopedToken([SHEETS_SCOPE], "metadata", deps);
  assert.equal(g.calls.length, 2);
  now += 3000_000 - 59_000;
  await lib.scopedToken(FORMS_SCOPES, "metadata", deps);
  assert.equal(g.calls.length, 3);
});

test("an insufficient scope switches to the signed token and stays there", async () => {
  const S = "https://sheets.googleapis.com/v4/spreadsheets/x";
  const g = fakeGoogle({ scopeRefused: true, api: { [S]: [200, "{}"] } });
  const deps = depsOf(g);
  const first = await lib.googleGet(S, [SHEETS_SCOPE], deps);
  assert.equal(first.status, 200);
  assert.deepEqual(g.apiCalls().map((c) => c.init.headers.Authorization), ["Bearer scoped-token", "Bearer signed-token"]);
  const second = await lib.googleGet(S, [SHEETS_SCOPE], deps);
  assert.equal(second.status, 200);
  // The third call goes straight to the signed token.
  assert.deepEqual(g.apiCalls().map((c) => c.init.headers.Authorization), ["Bearer scoped-token", "Bearer signed-token", "Bearer signed-token"]);
  // A plain 401 also switches.
  lib.resetOnboardingGoogle();
  const h = fakeGoogle({ api: { [S]: (n) => (n === 1 ? [401, "{}"] : [200, "{}"]) } });
  assert.equal((await lib.googleGet(S, [SHEETS_SCOPE], depsOf(h))).status, 200);
  assert.equal(h.apiCalls()[1].init.headers.Authorization, "Bearer signed-token");
});

test("insufficientPermissions and an insufficient_scope challenge also switch to the signed token", async () => {
  const S = "https://sheets.googleapis.com/v4/spreadsheets/x";
  for (const refusal of [
    () => json(403, { error: { errors: [{ reason: "insufficientPermissions" }] } }),
    () => new Response("{}", { status: 403, headers: { "WWW-Authenticate": 'Bearer realm="x", error="insufficient_scope"' } }),
  ]) {
    lib.resetOnboardingGoogle();
    const g = fakeGoogle({ api: { [S]: [200, "{}"] } });
    const auths = [];
    const f = async (url, init = {}) => {
      if (String(url) === S) {
        auths.push(init.headers.Authorization);
        if (init.headers.Authorization === "Bearer scoped-token") return refusal();
      }
      return g.f(url, init);
    };
    assert.equal((await lib.googleGet(S, [SHEETS_SCOPE], { fetch: f, now: () => NOW })).status, 200);
    assert.deepEqual(auths, ["Bearer scoped-token", "Bearer signed-token"]);
  }
});

test("the signed token is asked for the runtime account without a subject", async () => {
  const g = fakeGoogle();
  const token = await lib.scopedToken(FORMS_SCOPES, "signed", depsOf(g, { now: () => 1_700_000_000_500 }));
  assert.equal(token, "signed-token");
  const urls = g.calls.map((c) => c.url);
  assert.deepEqual(urls, [
    `${META}/token`,
    `${META}/email`,
    `https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${SA}:signJwt`,
    "https://oauth2.googleapis.com/token",
  ]);
  const sign = g.calls[2];
  assert.equal(sign.init.headers.Authorization, "Bearer base-token");
  const claims = JSON.parse(JSON.parse(sign.init.body).payload);
  assert.deepEqual(claims, {
    iss: SA, scope: FORMS_SCOPES.join(" "), aud: "https://oauth2.googleapis.com/token", iat: 1_700_000_000, exp: 1_700_003_600,
  });
  assert.equal("sub" in claims, false);
  assert.match(g.calls[3].init.body, /^grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=/);
  assert.equal(await lib.runtimeAccount(depsOf(g)), SA);
  assert.equal(g.calls.filter((c) => c.url === `${META}/email`).length, 1, "the account is cached");
});

test("a metadata failure carries its status and no text", async () => {
  const g = fakeGoogle({ metaStatus: 500 });
  await assert.rejects(lib.scopedToken(FORMS_SCOPES, "metadata", depsOf(g)), (e) => e.code === "TOKEN_METADATA_500" && e.message === "TOKEN_METADATA_500");
  await assert.rejects(lib.runtimeAccount(depsOf(g)), (e) => e.code === "TOKEN_METADATA_500");
  const s = fakeGoogle({ signStatus: 403 });
  await assert.rejects(lib.scopedToken(FORMS_SCOPES, "signed", depsOf(s)), (e) => e.code === "TOKEN_SIGN_403" && !e.message.includes("Léa"));
  const down = { fetch: async () => { throw new Error("getaddrinfo ENOTFOUND metadata.google.internal"); }, now: () => NOW };
  await assert.rejects(lib.scopedToken(FORMS_SCOPES, "metadata", down), (e) => e.code === "TOKEN_METADATA_0");
});

test("error codes match the app's", () => {
  assert.equal(lib.googleErrorCode(0, ""), "NETWORK");
  assert.equal(lib.googleErrorCode(401, {}), "NO_CONSENT");
  assert.equal(lib.googleErrorCode(403, { error: { status: "PERMISSION_DENIED" } }), "NO_ACCESS");
  assert.equal(lib.googleErrorCode(403, { error: { details: [{ reason: "SERVICE_DISABLED" }] } }), "API_DISABLED");
  assert.equal(lib.googleErrorCode(403, '{"error":{"errors":[{"reason":"accessNotConfigured"}]}}'), "API_DISABLED");
  assert.equal(lib.googleErrorCode(403, { error: { details: [{ reason: "ACCESS_TOKEN_SCOPE_INSUFFICIENT" }] } }), "NO_CONSENT");
  assert.equal(lib.googleErrorCode(404, null), "NOT_FOUND");
  assert.equal(lib.googleErrorCode(500, "<html>"), "HTTP_500");
  assert.equal(lib.googleErrorCode(429, ""), "HTTP_429");
  assert.equal(lib.googleErrorCode(302, ""), "HTTP_302");
  assert.equal(lib.googleErrorCode(-1, ""), "TOO_BIG");
});

test("the archive cutoff is months of thirty days", () => {
  assert.equal(lib.archiveCutoff(NOW, 12), NOW - 360 * DAY);
  assert.equal(lib.archiveCutoff(NOW, 1), NOW - 30 * DAY);
  assert.equal(lib.archiveCutoff(NOW, 0), null);
  assert.equal(lib.archiveCutoff(NOW, -3), null);
});

test("only the Sheets and Forms APIs get a token, redirects are not followed, a huge reply is refused", async () => {
  const g = fakeGoogle({ api: { "https://forms.googleapis.com/v1/forms/big": [200, "x".repeat(20 * 1024 * 1024 + 1)] } });
  for (const url of ["https://sheets.googleapis.com.example.org/v4", "http://sheets.googleapis.com/v4", "https://www.googleapis.com/drive/v3/files"]) {
    assert.equal((await lib.googleGet(url, [SHEETS_SCOPE], depsOf(g))).status, 0, url);
  }
  assert.equal(g.calls.length, 0);
  const big = await lib.googleGet("https://forms.googleapis.com/v1/forms/big", FORMS_SCOPES, depsOf(g));
  assert.equal(big.status, -1);
  assert.equal(lib.googleErrorCode(big.status, big.body), "TOO_BIG");
  assert.equal(g.apiCalls()[0].init.redirect, "manual");
  const late = await lib.googleGet("https://forms.googleapis.com/v1/forms/big", FORMS_SCOPES, depsOf(g, { stopAt: NOW }));
  assert.equal(lib.googleErrorCode(late.status, late.body), "DEADLINE");
});

// ---- Raw JSON numbers of the unformatted column ----

test("number literals keep their exact text", () => {
  const body = '{"range":"x","values":[["Horodateur"],[45000.500000000001],[4.5E4],["45000.5"],[],[null],[[46000.1]],[true],[-0],[1e-7, 3]]}';
  assert.deepEqual(lib.parseSheetSerials(body), [
    [null], ["45000.500000000001"], ["4.5E4"], [null], [], ["null"], [null], ["true"], ["-0"], ["1e-7", "3"],
  ]);
  assert.deepEqual(lib.parseSheetSerials('{"values":null}'), []);
  assert.deepEqual(lib.parseSheetSerials("{}"), []);
  for (const bad of ["", "[1]", '{"values":[1]}', '{"values":{}}', '{"values":[[01]]}', '{"values":[[1.]]}', '{"values":[[1]],}', "{'values':[]}", '{"values":[["a]]}']) {
    assert.equal(lib.parseSheetSerials(bad), null, bad);
  }
  // A value JSON.parse would round: the scanner keeps it.
  assert.equal(JSON.parse("45000.500000000001"), 45000.5);
  assert.deepEqual(lib.parseSheetSerials('{"values":[[ 46374.84378472222 ],[ "a\\"],[" ]]}'), [["46374.84378472222"], [null]]);
});

test("formatted cells become strings, numbers as their text, null as blank", () => {
  assert.deepEqual(lib.parseSheetValues('{"values":[["H","N"],[45000.5,null,true,"Léa"]]}'), [["H", "N"], ["45000.5", "", "true", "Léa"]]);
  assert.equal(lib.parseSheetValues('{"values":[["H"],[["nested"]]]}'), null);
  assert.equal(lib.parseSheetValues('{"values":[["H"],{"a":1}]}'), null);
  assert.deepEqual(lib.parseSheetValues('{"values":[]}'), []);
});

test("sheet metadata gives the title, the zone and the tabs", () => {
  const meta = lib.parseSheetMeta('{"properties":{"title":"T","timeZone":"Europe/Paris"},"sheets":[{"properties":{"title":"A"}},{"properties":{"sheetId":123,"title":"B"}}]}');
  assert.deepEqual(meta, { title: "T", timeZone: "Europe/Paris", tabs: [{ sheetId: "0", title: "A" }, { sheetId: "123", title: "B" }] });
  assert.equal(lib.parseSheetMeta('{"properties":{}}'), null, "no sheets");
  assert.equal(lib.parseSheetMeta('{"sheets":[{"properties":{"sheetId":1.5,"title":"A"}}]}'), null);
  assert.equal(lib.parseSheetMeta('{"sheets":[{"properties":{"sheetId":"1","title":"A"}}]}'), null);
  assert.equal(lib.parseSheetMeta('{"sheets":[{"properties":{"sheetId":1}}]}'), null);
  assert.equal(lib.parseSheetMeta('{"sheets":[{"properties":{"sheetId":99999999999999999999,"title":"A"}}]}'), null);
  assert.deepEqual(lib.parseSheetMeta('{"sheets":[]}'), { title: "", timeZone: null, tabs: [] });
});

// ---- Zones ----

test("a sheet zone is the spreadsheet's when known, else UTC", () => {
  assert.equal(lib.sheetZone("Europe/Paris"), "Europe/Paris");
  assert.equal(lib.sheetZone("GMT-07:00"), "GMT-07:00");
  for (const bad of [null, undefined, "", " ", "Mars/Olympus", "europe/paris", "+19:00", "GMT+1:5"]) assert.equal(lib.sheetZone(bad), "UTC", String(bad));
});

// ---- Readers ----

const SID = "1AbCdEfGhIjKlMnOpQrStUvWxYz_0123456789-ab";
const SBASE = `https://sheets.googleapis.com/v4/spreadsheets/${SID}`;
const metaUrl = `${SBASE}?fields=properties(title,timeZone),sheets.properties(sheetId,title)`;
const valuesUrl = `${SBASE}/values/%27R%C3%A9ponses%27?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE`;
const serialsUrl = `${SBASE}/values/%27R%C3%A9ponses%27%21A%3AA?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER`;
const sheetMeta = (zone) => JSON.stringify({ properties: { title: "Inscriptions", ...(zone ? { timeZone: zone } : {}) }, sheets: [{ properties: { sheetId: 0, title: "Feuille 1" } }, { properties: { sheetId: 123, title: "Réponses" } }] });
const sheetRows = [["Horodateur", "Prénom", "E-mail"], ["18/12/2026 20:15:03", "Léa", "lea@example.org"], ["18/12/2026 20:15:03", "Noé"], [], ["19/12/2026 08:00:00", "Ana", "ana@example.org"]];
const sheetSerials = '{"values":[["Horodateur"],[46374.84378472222],[46374.84378472222],[],[46375.333333333336]]}';

function sheetApi({ rows = sheetRows, serials = sheetSerials, zone = "Europe/Zurich" } = {}) {
  return { [metaUrl]: [200, sheetMeta(zone)], [valuesUrl]: [200, JSON.stringify({ values: rows })], [serialsUrl]: [200, serials] };
}

const getOf = (g) => async (url) => {
  const r = await lib.googleGet(url, [SHEETS_SCOPE, ...FORMS_SCOPES], depsOf(g));
  return { status: r.status, text: r.text };
};

test("a sheet is read with the three calls of the app and its zone", async () => {
  const g = fakeGoogle({ api: sheetApi() });
  const result = await lib.readSheet(`${SID}:123`, getOf(g));
  assert.deepEqual(g.apiCalls().map((c) => c.url), [metaUrl, valuesUrl, serialsUrl]);
  const batch = result.batch;
  assert.equal(batch.sourceId, `${SID}:123`);
  assert.equal(batch.kind, "GOOGLE_SHEETS");
  assert.deepEqual(batch.responses.map((r) => r.responseId), ["t4006786503", "t4006786503#2", "t4006828800"]);
  assert.equal(batch.responses[0].receivedAt, lib.parseTimestamp("18/12/2026 20:15:03", "Europe/Zurich"));
  assert.equal(batch.responses[0].receivedAt, Date.UTC(2026, 11, 18, 19, 15, 3));
  assert.equal(batch.cursor, "4:t4006828800");
  // Without a zone from Google: UTC.
  const utc = await lib.readSheet(`${SID}:123`, getOf(fakeGoogle({ api: sheetApi({ zone: null }) })));
  assert.equal(utc.batch.responses[0].receivedAt, Date.UTC(2026, 11, 18, 20, 15, 3));
});

test("a number cell of a sheet is a string answer", async () => {
  const g = fakeGoogle({ api: sheetApi({ rows: [["Horodateur", "Âge"], ["18/12/2026 20:15:03", 17]], serials: '{"values":[["H"],[46374.84378472222]]}' }) });
  const { batch } = await lib.readSheet(`${SID}:123`, getOf(g));
  assert.deepEqual(batch.responses[0].answers, [["Âge", "17"]]);
});

test("sheet failures are codes", async () => {
  assert.deepEqual(await lib.readSheet(`${SID}:7`, getOf(fakeGoogle({ api: sheetApi() }))), { code: "NO_TAB" });
  assert.deepEqual(await lib.readSheet(`${SID}:`, getOf(fakeGoogle())), { code: "BAD_ADDRESS" });
  assert.deepEqual(await lib.readSheet("short:1", getOf(fakeGoogle())), { code: "BAD_ADDRESS" });
  const refused = fakeGoogle({ api: { ...sheetApi(), [metaUrl]: [403, '{"error":{"status":"PERMISSION_DENIED"}}'] } });
  assert.deepEqual(await lib.readSheet(`${SID}:123`, getOf(refused)), { code: "NO_ACCESS" });
  const busy = fakeGoogle({ api: { ...sheetApi(), [serialsUrl]: [503, "<html>"] } });
  assert.deepEqual(await lib.readSheet(`${SID}:123`, getOf(busy)), { code: "HTTP_503" });
  const blank = fakeGoogle({ api: sheetApi({ rows: [[" ", ""]] }) });
  assert.deepEqual(await lib.readSheet(`${SID}:123`, getOf(blank)), { code: "BAD_SHAPE" });
  const nested = fakeGoogle({ api: sheetApi({ serials: '{"values":[1]}' }) });
  assert.deepEqual(await lib.readSheet(`${SID}:123`, getOf(nested)), { code: "BAD_SHAPE" });
});

const FID = "1FormIdAbCdEfGhIjKlMnOpQrStUv";
const formUrl = `https://forms.googleapis.com/v1/forms/${FID}?prettyPrint=false&fields=formId%2Cinfo%28title%2CdocumentTitle%29%2Citems%28itemId%2Ctitle%2CquestionItem%2CquestionGroupItem%29`;
const responsesUrl = `https://forms.googleapis.com/v1/forms/${FID}/responses?pageSize=1000&prettyPrint=false&fields=responses%28responseId%2CcreateTime%2ClastSubmittedTime%2Canswers%29%2CnextPageToken`;
const formBody = { formId: FID, info: { title: "Bénévoles" }, items: [{ itemId: "a", title: "Prénom", questionItem: { question: { questionId: "q1" } } }, { itemId: "b", questionItem: { question: { questionId: "q2" } } }] };
const formResponse = (id, time, name) => ({ responseId: id, lastSubmittedTime: time, answers: { q1: { textAnswers: { answers: [{ value: name }] } } } });

test("a form is read with the app's exact addresses and the filter on every page", async () => {
  const cursor = "1797084131000";
  const filter = "&filter=timestamp%20%3E%3D%202026-12-12T13%3A52%3A11Z";
  const g = fakeGoogle({
    api: {
      [formUrl]: [200, JSON.stringify(formBody)],
      [responsesUrl + filter]: [200, JSON.stringify({ responses: [formResponse("b", "2026-12-12T14:05:00Z", "Noé")], nextPageToken: "p/2+" })],
      [`${responsesUrl}${filter}&pageToken=p%2F2%2B`]: [200, JSON.stringify({ responses: [formResponse("a", "2026-12-12T14:02:11.123456Z", "Léa")] })],
    },
  });
  const { batch } = await lib.readForm(FID, cursor, getOf(g), NOW);
  assert.deepEqual(g.apiCalls().map((c) => c.url), [formUrl, responsesUrl + filter, `${responsesUrl}${filter}&pageToken=p%2F2%2B`]);
  assert.deepEqual(batch.questions, [{ key: "q1", label: "Prénom" }, { key: "q2", label: "Question 2" }]);
  assert.deepEqual(batch.responses.map((r) => [r.responseId, r.receivedAt]), [["a", 1797084131123], ["b", 1797084300000]]);
  assert.equal(batch.cursor, "1797084300000");
  // No cursor, or one from the future: no filter.
  for (const c of ["", "0", "-5", "12:abc", String(NOW + 2 * DAY)]) {
    const h = fakeGoogle({ api: { [formUrl]: [200, JSON.stringify(formBody)], [responsesUrl]: [200, "{}"] } });
    assert.equal((await lib.readForm(FID, c, getOf(h), NOW)).batch.responses.length, 0, c);
    assert.equal(h.apiCalls()[1].url, responsesUrl, c);
  }
});

test("a form that never ends, or too long a read, is TOO_BIG", async () => {
  const endless = fakeGoogle({ api: { [formUrl]: [200, JSON.stringify(formBody)] } });
  const f = async (url) => (url.startsWith(responsesUrl) ? { status: 200, text: '{"nextPageToken":"more"}' } : getOf(endless)(url));
  let pages = 0;
  const counted = async (url) => (url.startsWith(responsesUrl) && pages++, f(url));
  assert.deepEqual(await lib.readForm(FID, "", counted, NOW), { code: "TOO_BIG" });
  assert.equal(pages, 40);
  const long = async (url) => (url.startsWith(responsesUrl) ? { status: 200, text: JSON.stringify({ responses: [formResponse("a", "2026-12-12T14:02:11Z", "x".repeat(200))] }) } : f(url));
  assert.deepEqual(await lib.readForm(FID, "", long, NOW, 100), { code: "TOO_BIG" });
  assert.equal(lib.FORMS_READ_MAX_CHARS, 80 * 1024 * 1024);
});

test("form failures are codes, an answering id never reaches Google", async () => {
  const g = fakeGoogle();
  assert.deepEqual(await lib.readForm("1FAIpQLSdAbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdefghij", "", getOf(g), NOW), { code: "PUBLISHED_LINK" });
  assert.deepEqual(await lib.readForm("short", "", getOf(g), NOW), { code: "BAD_ADDRESS" });
  assert.equal(g.calls.length, 0);
  const gone = fakeGoogle({ api: { [formUrl]: [404, "{}"] } });
  assert.deepEqual(await lib.readForm(FID, "", getOf(gone), NOW), { code: "NOT_FOUND" });
  const garbage = fakeGoogle({ api: { [formUrl]: [200, JSON.stringify(formBody)], [responsesUrl]: [200, '{"responses":{}}'] } });
  assert.deepEqual(await lib.readForm(FID, "", getOf(garbage), NOW), { code: "BAD_SHAPE" });
});

// ---- checkOrganisation over an in-memory Firestore ----

function fakeDb(initial = {}) {
  const docs = new Map(Object.entries(initial).map(([k, v]) => [k, structuredClone(v)]));
  const refused = new Set();
  const writes = [];
  const broken = new Set();
  /** Server update time of a document, in ms: long ago (0) unless a test sets it. */
  const updated = new Map();
  const snap = (path) => ({
    exists: docs.has(path),
    updateTime: docs.has(path) ? { toMillis: () => updated.get(path) ?? 0 } : undefined,
    id: path.split("/").pop(),
    data: () => (docs.has(path) ? structuredClone(docs.get(path)) : undefined),
    get: (field) => docs.get(path)?.[field],
  });
  const check = (path) => {
    if ([...broken].some((org) => path.startsWith(`orgs/${org}/`))) throw Object.assign(new Error("UNAVAILABLE"), { code: 14 });
  };
  const put = (path, data, opts) => {
    writes.push(path);
    docs.set(path, opts?.merge ? { ...(docs.get(path) ?? {}), ...structuredClone(data) } : structuredClone(data));
  };
  const ref = (path) => ({
    path,
    id: path.split("/").pop(),
    get: async () => (check(path), snap(path)),
    create: async (data) => {
      check(path);
      if (refused.has(path)) throw Object.assign(new Error("PERMISSION_DENIED"), { code: 7 });
      if (docs.has(path)) throw Object.assign(new Error("ALREADY_EXISTS"), { code: 6 });
      put(path, data);
    },
    set: async (data, opts) => (check(path), put(path, data, opts)),
    delete: async () => (check(path), writes.push(path), docs.delete(path)),
  });
  const query = (coll, filters = [], order = null, max = Infinity) => ({
    where: (field, op, value) => query(coll, [...filters, [field, op, value]], order, max),
    orderBy: (field) => query(coll, filters, field, max),
    limit: (n) => query(coll, filters, order, n),
    get: async () => {
      check(`${coll}/x`);
      const ops = { "==": (a, b) => a === b, ">=": (a, b) => typeof a === "number" && a >= b, "<": (a, b) => typeof a === "number" && a < b };
      let found = [...docs.keys()].filter((p) => p.startsWith(`${coll}/`) && !p.slice(coll.length + 1).includes("/"));
      found = found.filter((p) => filters.every(([f, op, v]) => ops[op](docs.get(p)[f], v)));
      if (order) found.sort((a, b) => docs.get(a)[order] - docs.get(b)[order]);
      return { docs: found.slice(0, max).map((p) => ({ ...snap(p), ref: ref(p) })) };
    },
  });
  const db = {
    docs, refused, writes, broken, updated,
    /** What a transaction reads at a path instead of the stored document (the query still sees the stored one). */
    txView: new Map(),
    /** Every path a transaction read, in order. */
    txReads: [],
    doc: ref,
    collection: (path) => ({
      ...query(path),
      listDocuments: async () => [...new Set([...docs.keys()].filter((p) => p.startsWith(`${path}/`)).map((p) => p.split("/")[1]))].sort().map((id) => ref(`${path}/${id}`)),
    }),
    runTransaction: async (fn) => {
      const pending = [];
      const result = await fn({
        get: async (r) => {
          check(r.path);
          db.txReads.push(r.path);
          if (!db.txView.has(r.path)) return snap(r.path);
          const data = db.txView.get(r.path);
          return { exists: true, id: r.path.split("/").pop(), updateTime: { toMillis: () => 0 }, data: () => structuredClone(data), get: (f) => data[f] };
        },
        set: (r, data, opts) => pending.push(() => put(r.path, data, opts)),
        delete: (r) => pending.push(() => (writes.push(r.path), docs.delete(r.path))),
      });
      for (const p of pending) p();
      return result;
    },
  };
  return db;
}

const ORG = "org1";
const C = (org = ORG) => `orgs/${org}/onboardingConfig`;
const S = (org, key) => `orgs/${org}/institutionSettings/${key}`;
const board = { schema: 1, lastModified: 1, columns: [{ id: "c_new", name: "Nouveaux" }], arrivalColumnId: "c_new", checks: [] };
const fields = { schema: 1, lastModified: 1, fields: [{ id: "f_first", label: "Prénom", target: "FIRST_NAME", primary: true, active: true, sourceKey: "Prénom" }] };
const sheetSource = { schema: 1, lastModified: 1, kind: "GOOGLE_SHEETS", sourceId: `${SID}:123`, title: "Inscriptions", questions: [{ key: "Prénom", label: "Prénom" }], timestamped: true };
const formSource = { schema: 1, lastModified: 1, kind: "GOOGLE_FORMS", sourceId: FID, title: "Bénévoles", questions: [{ key: "q1", label: "Prénom" }], timestamped: true };

function org(org = ORG, { check = true, space = true, source = sheetSource, extra = {} } = {}) {
  return {
    ...(space ? { [S(org, "space_onboarding_enabled")]: { value: "true" } } : {}),
    ...(check ? { [S(org, "onboarding_server_check")]: { value: "true" } } : {}),
    [`${C(org)}/board`]: board,
    [`${C(org)}/fields`]: fields,
    ...(source ? { [`${C(org)}/source`]: source } : {}),
    ...extra,
  };
}

const people = (db, o = ORG) => [...db.docs.keys()].filter((p) => p.startsWith(`orgs/${o}/onboardingPeople/`));

test("an organisation without the space is left untouched", async () => {
  const db = fakeDb(org(ORG, { space: false }));
  const g = fakeGoogle({ api: sheetApi() });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.deepEqual(outcome, { orgId: ORG, checked: false, created: 0, purged: 0, code: "" });
  assert.deepEqual(db.writes, []);
  assert.equal(g.calls.length, 0);
});

test("the server says it is there even when the check is off", async () => {
  const db = fakeDb(org(ORG, { check: false }));
  const g = fakeGoogle({ api: sheetApi() });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.equal(outcome.checked, false);
  // No probe of the reception link in this run: the note says nothing about it.
  assert.deepEqual(db.docs.get(`${C()}/server`), { schema: 1, lastModified: NOW, runAt: NOW, account: SA });
  assert.equal(g.apiCalls().length, 0);
  assert.equal(db.docs.has(`${C()}/intake`), false);
});

test("a shared sheet is imported once over two runs and the cursor moves", async () => {
  const db = fakeDb(org());
  const first = await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.deepEqual(first, { orgId: ORG, checked: true, created: 3, purged: 0, code: "" });
  assert.equal(people(db).length, 3);
  const intake = db.docs.get(`${C()}/intake`);
  assert.deepEqual(intake, {
    schema: 1, lastModified: NOW, lastCheckAt: NOW, lastCheckBy: "SERVER", lastCheckCount: 3, lastErrorCode: "",
    cursor: "4:t4006828800", sourceKey: `GOOGLE_SHEETS|${SID}:123`,
  });
  const card = db.docs.get(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("GOOGLE_SHEETS", `${SID}:123`, "t4006786503")}`);
  assert.equal(card.source.receivedAt, Date.UTC(2026, 11, 18, 19, 15, 3));
  assert.equal(card.fields.f_first, "Léa");
  const second = await lib.checkOrganisation(db, ORG, NOW + 900_000, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.deepEqual(second, { orgId: ORG, checked: true, created: 0, purged: 0, code: "" });
  assert.equal(db.docs.get(`${C()}/intake`).cursor, "4:t4006828800");
  assert.equal(db.docs.get(`${C()}/intake`).lastCheckCount, 0);
});

test("only the rows after the cursor are created on the second run", async () => {
  const db = fakeDb(org());
  await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  const writesBefore = db.writes.length;
  const rows = [...sheetRows, ["19/12/2026 09:00:00", "Zoé"]];
  const serials = '{"values":[["Horodateur"],[46374.84378472222],[46374.84378472222],[],[46375.333333333336],[46375.375]]}';
  const outcome = await lib.checkOrganisation(db, ORG, NOW + 900_000, depsOf(fakeGoogle({ api: sheetApi({ rows, serials }) })));
  assert.deepEqual(outcome, { orgId: ORG, checked: true, created: 1, purged: 0, code: "" });
  // One card, the intake and the server note: no create was even tried for the old rows (existing = 0).
  const newWrites = db.writes.slice(writesBefore);
  assert.deepEqual(newWrites.filter((p) => p.includes("onboardingPeople")).length, 1);
  assert.equal(db.docs.get(`${C()}/intake`).cursor, "5:t4006832400");
});

test("failures are routed: content to the intake, the server's own access to its note, transient nowhere", () => {
  for (const code of ["NO_TAB", "BAD_ADDRESS", "PUBLISHED_LINK", "BAD_SHAPE", "TOO_BIG"]) assert.equal(lib.serverFailureRoute(code), "intake", code);
  for (const code of ["NO_ACCESS", "NOT_FOUND", "API_DISABLED", "NO_CONSENT", "TOKEN_METADATA_500", "TOKEN_SIGN_403", "TOKEN_EXCHANGE_0"]) {
    assert.equal(lib.serverFailureRoute(code), "server", code);
  }
  for (const code of ["NETWORK", "HTTP_429", "HTTP_503", "HTTP_302", "DEADLINE", "WRITE_FAILED", "ERROR_14", ""]) assert.equal(lib.serverFailureRoute(code), "none", code);
  // The device's own rule never shares NO_ACCESS either: it depends on the account that reads.
  assert.equal(lib.isDeviceSharedFailure("NO_ACCESS"), false);
});

test("a sheet the server cannot open stays in the server's note and the intake is untouched", async () => {
  const stored = { schema: 1, lastModified: 1, cursor: "4:t4006828800", sourceKey: `GOOGLE_SHEETS|${SID}:123`, lastCheckBy: "DEVICE", lastErrorCode: "", lastCheckAt: 7 };
  const db = fakeDb(org(ORG, { extra: { [`${C()}/intake`]: stored } }));
  for (const [status, body, code] of [
    [403, '{"error":{"status":"PERMISSION_DENIED","message":"Léa"}}', "NO_ACCESS"],
    [404, "{}", "NOT_FOUND"],
    [403, '{"error":{"details":[{"reason":"SERVICE_DISABLED"}]}}', "API_DISABLED"],
  ]) {
    const g = fakeGoogle({ api: { ...sheetApi(), [metaUrl]: [status, body] } });
    const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
    assert.deepEqual(outcome, { orgId: ORG, checked: true, created: 0, purged: 0, code });
    assert.deepEqual(db.docs.get(`${C()}/intake`), stored, code);
    assert.equal(db.docs.get(`${C()}/server`).checkCode, code);
    assert.equal(db.docs.get(`${C()}/server`).checkKey, `GOOGLE_SHEETS|${SID}:123`);
    assert.equal(db.docs.get(`${C()}/server`).checkAt, NOW);
  }
  // A successful read clears the server's code, for that form.
  await lib.checkOrganisation(db, ORG, NOW + 5, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(db.docs.get(`${C()}/server`).checkCode, "");
  assert.equal(db.docs.get(`${C()}/server`).checkKey, `GOOGLE_SHEETS|${SID}:123`);
  assert.equal(db.docs.get(`${C()}/server`).checkAt, NOW + 5);
});

test("a note's code is about the linked form only when its key is that form's", () => {
  const key = `GOOGLE_SHEETS|${SID}:123`;
  assert.equal(lib.serverCheckCodeApplies({ checkCode: "NO_ACCESS", checkKey: key }, key), true);
  assert.equal(lib.serverCheckCodeApplies({ checkCode: "NO_ACCESS", checkKey: key }, "GOOGLE_FORMS|F"), false);
  assert.equal(lib.serverCheckCodeApplies({ checkCode: "", checkKey: key }, key), false);
  assert.equal(lib.serverCheckCodeApplies({ checkCode: "NO_ACCESS" }, key), false);
  assert.equal(lib.serverCheckCodeApplies({ checkCode: "NO_ACCESS", checkKey: "" }, ""), false);
  assert.equal(lib.serverCheckCodeApplies({ checkCode: 3, checkKey: key }, key), false);
  assert.equal(lib.serverCheckCodeApplies(null, key), false);
  assert.equal(lib.serverCheckCodeApplies(undefined, key), false);
});

test("a stale access code is cleared once there is nothing to read, and not rewritten after", async () => {
  const key = `GOOGLE_SHEETS|${SID}:123`;
  const refused = () => fakeGoogle({ api: { ...sheetApi(), [metaUrl]: [403, "{}"] } });
  for (const unlink of [
    (db) => db.docs.delete(`${C()}/source`),
    (db) => db.docs.set(`${C()}/source`, { ...sheetSource, kind: "WEBHOOK", sourceId: "hook" }),
    (db) => db.docs.set(S(ORG, "onboarding_server_check"), { value: "false" }),
  ]) {
    lib.resetOnboardingGoogle();
    const db = fakeDb(org(ORG, { extra: { [`${C()}/server`]: { schema: 1, failedWriteRuns: 2 } } }));
    await lib.checkOrganisation(db, ORG, NOW, depsOf(refused()), true);
    assert.equal(db.docs.get(`${C()}/server`).checkCode, "NO_ACCESS");
    unlink(db);
    await lib.checkOrganisation(db, ORG, NOW + 1, depsOf(refused()));
    const note = db.docs.get(`${C()}/server`);
    assert.deepEqual([note.checkCode, note.checkKey, note.checkAt], ["", "", NOW + 1]);
    assert.equal(note.account, SA);
    assert.equal(note.hook, true, "a run that could not probe keeps what the note held");
    assert.equal(note.failedWriteRuns, 2, "kept");
    // Already clear: the next run writes the note once (runAt), nothing more.
    const before = db.writes.filter((p) => p === `${C()}/server`).length;
    await lib.checkOrganisation(db, ORG, NOW + 2, depsOf(refused()));
    assert.equal(db.writes.filter((p) => p === `${C()}/server`).length, before + 1);
    assert.equal(db.docs.get(`${C()}/server`).checkAt, NOW + 1);
  }
  // A content failure proves access works: the old code goes.
  const db = fakeDb(org());
  await lib.checkOrganisation(db, ORG, NOW, depsOf(refused()));
  const noTab = fakeGoogle({ api: { ...sheetApi(), [metaUrl]: [200, JSON.stringify({ sheets: [{ properties: { sheetId: 9, title: "x" } }] })] } });
  await lib.checkOrganisation(db, ORG, NOW + 1, depsOf(noTab));
  const note = db.docs.get(`${C()}/server`);
  assert.deepEqual([note.checkCode, note.checkKey, note.checkAt], ["", key, NOW + 1]);
  // A transient failure leaves the three fields as they are.
  await lib.checkOrganisation(db, ORG, NOW + 2, depsOf(refused()));
  await lib.checkOrganisation(db, ORG, NOW + 3, depsOf(fakeGoogle({ api: { ...sheetApi(), [valuesUrl]: [503, "busy"] } })));
  const after = db.docs.get(`${C()}/server`);
  assert.deepEqual([after.checkCode, after.checkKey, after.checkAt], ["NO_ACCESS", key, NOW + 2]);
});

test("a content failure is shared through the intake and keeps the cursor", async () => {
  const db = fakeDb(org(ORG, { extra: { [`${C()}/intake`]: { schema: 1, lastModified: 1, cursor: "4:t4006828800", sourceKey: `GOOGLE_SHEETS|${SID}:123`, lastCheckBy: "DEVICE" } } }));
  const g = fakeGoogle({ api: { ...sheetApi(), [metaUrl]: [200, JSON.stringify({ sheets: [{ properties: { sheetId: 9, title: "x" } }] })] } });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.equal(outcome.code, "NO_TAB");
  const intake = db.docs.get(`${C()}/intake`);
  assert.equal(intake.lastErrorCode, "NO_TAB");
  assert.equal(intake.lastCheckBy, "SERVER");
  assert.equal(intake.cursor, "4:t4006828800");
  assert.deepEqual(
    [db.docs.get(`${C()}/server`).checkCode, db.docs.get(`${C()}/server`).checkKey, db.docs.get(`${C()}/server`).checkAt],
    ["", `GOOGLE_SHEETS|${SID}:123`, NOW],
  );
});

test("a transient failure is only a code: the intake is not written", async () => {
  for (const [status, code] of [[503, "HTTP_503"], [429, "HTTP_429"]]) {
    const db = fakeDb(org());
    const g = fakeGoogle({ api: { ...sheetApi(), [valuesUrl]: [status, "busy"] } });
    assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(g))).code, code);
    assert.equal(db.docs.has(`${C()}/intake`), false);
    assert.equal("checkCode" in db.docs.get(`${C()}/server`), false, code);
  }
  lib.resetOnboardingGoogle();
  const db = fakeDb(org());
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ metaStatus: 500 })));
  assert.equal(outcome.code, "TOKEN_METADATA_500");
  assert.equal(db.docs.has(`${C()}/intake`), false);
  // The note is still written, without an account it could not read, and says why the server could not read.
  assert.deepEqual(db.docs.get(`${C()}/server`), { schema: 1, lastModified: NOW, runAt: NOW, checkCode: "TOKEN_METADATA_500", checkKey: `GOOGLE_SHEETS|${SID}:123`, checkAt: NOW });
});

test("a linked form is read from the stored cursor and imported", async () => {
  const cursor = "1797084131000";
  const filter = "&filter=timestamp%20%3E%3D%202026-12-12T13%3A52%3A11Z";
  const db = fakeDb(org(ORG, { source: formSource, extra: { [`${C()}/intake`]: { schema: 1, lastModified: 1, cursor, sourceKey: `GOOGLE_FORMS|${FID}` } } }));
  const g = fakeGoogle({
    api: {
      [formUrl]: [200, JSON.stringify(formBody)],
      [responsesUrl + filter]: [200, JSON.stringify({ responses: [formResponse("b", "2026-12-12T14:05:00Z", "Noé")] })],
    },
  });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.deepEqual(outcome, { orgId: ORG, checked: true, created: 1, purged: 0, code: "" });
  assert.equal(db.docs.get(`${C()}/intake`).cursor, "1797084300000");
  // A cursor of another form is not used.
  const other = fakeDb(org(ORG, { source: formSource, extra: { [`${C()}/intake`]: { schema: 1, lastModified: 1, cursor, sourceKey: "GOOGLE_FORMS|OTHER" } } }));
  const h = fakeGoogle({ api: { [formUrl]: [200, JSON.stringify(formBody)], [responsesUrl]: [200, "{}"] } });
  assert.equal((await lib.checkOrganisation(other, ORG, NOW, depsOf(h))).code, "");
  assert.equal(h.apiCalls()[1].url, responsesUrl);
});

test("at most 300 responses are imported per run and the cursor names the last one", async () => {
  const many = Array.from({ length: 305 }, (_, i) => formResponse(`r${String(i).padStart(3, "0")}`, new Date(Date.UTC(2026, 11, 12, 10, 0, i)).toISOString(), "x"));
  const db = fakeDb(org(ORG, { source: formSource }));
  const g = fakeGoogle({ api: { [formUrl]: [200, JSON.stringify(formBody)], [responsesUrl]: [200, JSON.stringify({ responses: many })] } });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.equal(outcome.created, 300);
  assert.equal(db.docs.get(`${C()}/intake`).cursor, String(Date.UTC(2026, 11, 12, 10, 0, 299)));
});

test("a refused card leaves the intake alone and the server counts the runs", async () => {
  const db = fakeDb(org());
  const id = lib.responseDocId("GOOGLE_SHEETS", `${SID}:123`, "t4006786503");
  db.refused.add(`orgs/${ORG}/onboardingPeople/${id}`);
  const first = await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(first.code, "WRITE_FAILED");
  assert.equal(first.created, 2);
  assert.equal(db.docs.has(`${C()}/intake`), false);
  assert.equal(db.docs.get(`${C()}/server`).failedWriteRuns, 1);
  await lib.checkOrganisation(db, ORG, NOW + 1, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(db.docs.get(`${C()}/server`).failedWriteRuns, 2);
  db.refused.clear();
  const ok = await lib.checkOrganisation(db, ORG, NOW + 2, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(ok.code, "");
  assert.equal(db.docs.get(`${C()}/server`).failedWriteRuns, 0);
  assert.equal(db.docs.get(`${C()}/intake`).cursor, "4:t4006828800");
  // The app reads the note as before: the extra count is ignored.
  assert.deepEqual(Object.keys(db.docs.get(`${C()}/server`)).sort(), ["account", "checkAt", "checkCode", "checkKey", "failedWriteRuns", "lastModified", "runAt", "schema"]);
});

test("a form replaced during the read is not imported", async () => {
  const db = fakeDb(org());
  const g = fakeGoogle({
    api: {
      ...sheetApi(),
      [serialsUrl]: () => {
        db.docs.set(`${C()}/source`, { ...sheetSource, sourceId: `${SID}:0` });
        return [200, sheetSerials];
      },
    },
  });
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(g));
  assert.equal(outcome.code, "NOT_LINKED");
  assert.equal(people(db).length, 0);
  assert.equal(db.docs.has(`${C()}/intake`), false);
});

const archived = (kind, archivedAt, extra = {}) => ({
  schema: 1, status: "ARCHIVED", columnId: "c_new", order: 0, seen: true, createdAt: 1, archivedAt, lastModified: 1,
  source: { kind, responseId: kind === "MANUAL" ? "" : "resp", receivedAt: 5 }, fields: { f_first: "Léa" }, edited: {}, checks: {}, note: "x", ...extra,
});

test("an old archive of a form leaves a tombstone, a manual one is deleted, a recent one stays", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  const old = NOW - 400 * DAY;
  const db = fakeDb(org(ORG, {
    check: false,
    extra: {
      [`${P}/form`]: archived("GOOGLE_FORMS", old),
      [`${P}/manual`]: archived("MANUAL", old),
      [`${P}/recent`]: archived("GOOGLE_FORMS", NOW - 10 * DAY),
      [`${P}/active`]: { ...archived("GOOGLE_FORMS", old), status: "ACTIVE" },
      [`${P}/other`]: { ...archived("GOOGLE_FORMS", old), schema: 2 },
    },
  }));
  const outcome = await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()));
  assert.equal(outcome.purged, 2);
  assert.deepEqual(db.docs.get(`${P}/form`), { schema: 1, status: "DELETED", source: { kind: "GOOGLE_FORMS", responseId: "resp", receivedAt: 5 }, lastModified: NOW });
  assert.equal(db.docs.has(`${P}/manual`), false);
  assert.equal(db.docs.get(`${P}/recent`).status, "ARCHIVED");
  assert.equal(db.docs.get(`${P}/active`).status, "ACTIVE");
  assert.equal(db.docs.get(`${P}/other`).schema, 2);
});

test("an archive of an unknown kind leaves a tombstone keeping its kind", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  const db = fakeDb(org(ORG, { check: false, extra: { [`${P}/odd`]: archived("TALLY_2030", NOW - 400 * DAY), [`${P}/nokind`]: { ...archived("MANUAL", NOW - 400 * DAY), source: {} } } }));
  assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 2);
  assert.deepEqual(db.docs.get(`${P}/odd`), { schema: 1, status: "DELETED", source: { kind: "TALLY_2030", responseId: "resp", receivedAt: 5 }, lastModified: NOW });
  // Without a kind it is a manual card for the app: deleted.
  assert.equal(db.docs.has(`${P}/nokind`), false);
});

test("the purge leaves odd bounds and recently updated cards alone", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  const db = fakeDb(org(ORG, {
    check: false,
    extra: {
      [`${P}/text`]: archived("GOOGLE_FORMS", "5"),
      [`${P}/negative`]: archived("GOOGLE_FORMS", -5),
      [`${P}/future`]: archived("GOOGLE_FORMS", NOW + DAY),
      [`${P}/touched`]: archived("GOOGLE_FORMS", NOW - 400 * DAY),
    },
  }));
  db.updated.set(`${P}/touched`, NOW - DAY);
  assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 0);
  for (const id of ["text", "negative", "future", "touched"]) assert.equal(db.docs.get(`${P}/${id}`).status, "ARCHIVED", id);
});

test("the purge boundaries are exact", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  const cutoff = NOW - 360 * DAY;
  const db = fakeDb(org(ORG, {
    check: false,
    extra: {
      [`${P}/before`]: archived("GOOGLE_FORMS", cutoff - 1),
      [`${P}/at`]: archived("GOOGLE_FORMS", cutoff),
      [`${P}/writtenAt`]: archived("GOOGLE_FORMS", cutoff - 1),
      [`${P}/writtenBefore`]: archived("GOOGLE_FORMS", cutoff - 1),
    },
  }));
  db.updated.set(`${P}/writtenAt`, cutoff);
  db.updated.set(`${P}/writtenBefore`, cutoff - 1);
  assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 2);
  assert.equal(db.docs.get(`${P}/before`).status, "DELETED");
  assert.equal(db.docs.get(`${P}/at`).status, "ARCHIVED");
  assert.equal(db.docs.get(`${P}/writtenAt`).status, "ARCHIVED");
  assert.equal(db.docs.get(`${P}/writtenBefore`).status, "DELETED");
});

test("the transaction's own reading decides: a candidate that changed is left alone", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  const old = archived("GOOGLE_FORMS", NOW - 400 * DAY);
  const views = {
    active: { ...old, status: "ACTIVE" },
    text: { ...old, archivedAt: "5" },
    negative: { ...old, archivedAt: -5 },
    future: { ...old, archivedAt: NOW + DAY },
    nan: { ...old, archivedAt: NaN },
    schema2: { ...old, schema: 2 },
  };
  const db = fakeDb(org(ORG, { check: false, extra: Object.fromEntries(Object.keys(views).map((id) => [`${P}/${id}`, old])) }));
  for (const [id, view] of Object.entries(views)) db.txView.set(`${P}/${id}`, view);
  assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 0);
  for (const id of Object.keys(views)) assert.deepEqual(db.docs.get(`${P}/${id}`), old, id);
  // The same candidates with the stored reading are purged: the guard, not the query, kept them.
  db.txView.clear();
  assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 6);
});

test("a retention stored as a number is never, as the app reads it", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  for (const value of [12, 1, true]) {
    const db = fakeDb(org(ORG, { check: false, extra: { [S(ORG, "onboarding_archive_months")]: { value }, [`${P}/form`]: archived("GOOGLE_FORMS", 5) } }));
    assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 0, String(value));
  }
});

test("never means never", async () => {
  const P = `orgs/${ORG}/onboardingPeople`;
  for (const value of ["0", "x", null]) {
    const db = fakeDb(org(ORG, { check: false, extra: { [S(ORG, "onboarding_archive_months")]: { value }, [`${P}/form`]: archived("GOOGLE_FORMS", 5) } }));
    assert.equal((await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle()))).purged, 0, String(value));
    assert.equal(db.docs.get(`${P}/form`).status, "ARCHIVED");
  }
  const months = fakeDb(org(ORG, { check: false, extra: { [S(ORG, "onboarding_archive_months")]: { value: " 1 " }, [`${P}/form`]: archived("GOOGLE_FORMS", NOW - 31 * DAY) } }));
  assert.equal((await lib.checkOrganisation(months, ORG, NOW, depsOf(fakeGoogle()))).purged, 1);
});

test("one organisation failing never stops the others, and logs carry ids, counts and codes only", async () => {
  const db = fakeDb({ ...org("a"), ...org("b"), ...org("c") });
  db.broken.add("b");
  const lines = [];
  const out = process.stdout.write.bind(process.stdout);
  const err = process.stderr.write.bind(process.stderr);
  process.stdout.write = (chunk) => (lines.push(String(chunk)), true);
  process.stderr.write = (chunk) => (lines.push(String(chunk)), true);
  let result;
  try {
    const api = {};
    for (const o of ["a", "c"]) Object.assign(api, sheetApi());
    result = await lib.runOnboardingCheck(db, NOW, depsOf(fakeGoogle({ api })));
  } finally {
    process.stdout.write = out;
    process.stderr.write = err;
  }
  assert.deepEqual(result, { orgs: 3, created: 6, purged: 0, errors: 1 });
  assert.equal(people(db, "a").length, 3);
  assert.equal(people(db, "c").length, 3);
  const text = lines.join("");
  for (const secret of ["Léa", "Prénom", "lea@example.org", "Inscriptions", "Réponses"]) assert.equal(text.includes(secret), false, secret);
  assert.ok(text.includes('"orgId":"a"') || text.includes("orgId"), "per-organisation lines");
});

test("the run stops starting organisations at its deadline, and the next run starts with the others", async () => {
  const ids = ["a", "b", "c", "d", "e", "f"];
  const db = fakeDb(Object.assign({}, ...ids.map((id) => org(id, { check: false }))));
  let clock = NOW;
  // Every look at the clock moves it by a minute: the 240 s budget lets only three organisations start.
  const deps = { fetch: fakeGoogle().f, now: () => (clock += 60_000) };
  const first = await lib.runOnboardingCheck(db, NOW, deps);
  assert.equal(first.orgs, 3);
  const reached = ids.filter((id) => db.docs.has(`${C(id)}/server`));
  assert.equal(reached.length, first.orgs);
  clock = NOW + 900_000;
  await lib.runOnboardingCheck(db, NOW + 900_000, { ...deps });
  const runAt = ids.map((id) => db.docs.get(`${C(id)}/server`)?.runAt ?? 0);
  // The organisations left out the first time were picked up first the second time.
  for (const id of ids.filter((x) => !reached.includes(x)).slice(0, first.orgs)) {
    assert.equal(db.docs.get(`${C(id)}/server`)?.runAt, NOW + 900_000, id);
  }
  assert.ok(runAt.every((t) => t >= 0));
});

// ---- Task 12: questions added after the link, and the probe of the reception link ----

test("a question added to the sheet since the link reaches the stored form and gets its own field", async () => {
  const emailId = lib.questionFieldId("E-mail");
  // f_email is a free default field: the new question never takes it, its answers may already be stored under its id.
  const withFreeEmail = { ...fields, fields: [...fields.fields, { id: "f_email", label: "E-mail", target: "EMAIL", primary: true, active: true, sourceKey: "" }] };
  const db = fakeDb(org(ORG, { extra: { [`${C()}/fields`]: withFreeEmail } }));
  await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.deepEqual(db.docs.get(`${C()}/source`).questions, [{ key: "Prénom", label: "Prénom" }, { key: "E-mail", label: "E-mail" }]);
  const stored = db.docs.get(`${C()}/fields`).fields;
  assert.deepEqual(stored.slice(0, 2), withFreeEmail.fields);
  assert.deepEqual(stored[2], { id: emailId, label: "E-mail", target: "CUSTOM", primary: false, active: true, sourceKey: "E-mail" });
  const card = db.docs.get(`orgs/${ORG}/onboardingPeople/${lib.responseDocId("GOOGLE_SHEETS", `${SID}:123`, "t4006786503")}`);
  assert.equal(card.fields[emailId], "lea@example.org");
  assert.equal(card.fields.f_email, undefined);
  // A second run adds nothing, and does not read the stored form and fields again to add questions
  const writes = db.writes.length;
  db.txReads.length = 0;
  await lib.checkOrganisation(db, ORG, NOW + 1, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(db.writes.filter((p) => p.endsWith("/source") || p.endsWith("/fields")).length, db.writes.slice(0, writes).filter((p) => p.endsWith("/source") || p.endsWith("/fields")).length);
  // (the intake's own transaction still reads the source once, to check the form is the linked one).
  assert.deepEqual(db.txReads.filter((p) => p.endsWith("/source") || p.endsWith("/fields")), [`${C()}/source`]);
});

test("a question the stored form lists without a field still gets one (an earlier run failed after listing it)", async () => {
  const listed = { ...sheetSource, questions: [{ key: "Prénom", label: "Prénom" }, { key: "E-mail", label: "E-mail" }] };
  const db = fakeDb(org(ORG, { source: listed }));
  await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  const stored = db.docs.get(`${C()}/fields`).fields;
  assert.deepEqual(stored.map((f) => f.sourceKey), ["Prénom", "E-mail"]);
  assert.deepEqual(db.docs.get(`${C()}/source`).questions, listed.questions, "the list was already complete");
  // Then nothing is missing: no transaction on the fields any more.
  const writes = db.writes.filter((p) => p.endsWith("/fields")).length;
  db.txReads.length = 0;
  await lib.checkOrganisation(db, ORG, NOW + 1, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(db.writes.filter((p) => p.endsWith("/fields")).length, writes);
  assert.deepEqual(db.txReads.filter((p) => p.endsWith("/fields")), []);
});

test("without a fields document the server lists the new question but leaves the fields to the app", async () => {
  const db = fakeDb(org());
  db.docs.delete(`${C()}/fields`);
  await lib.checkOrganisation(db, ORG, NOW, depsOf(fakeGoogle({ api: sheetApi() })));
  assert.equal(db.docs.get(`${C()}/source`).questions.length, 2);
  assert.equal(db.docs.has(`${C()}/fields`), false);
  assert.equal(people(db).length, 3);
});

test("new questions are added to the linked form only, after the others, never relabelled", async () => {
  const db = fakeDb(org());
  const key = `GOOGLE_SHEETS|${SID}:123`;
  const incoming = [{ key: "Prénom", label: "Ton prénom" }, { key: " Ville ", label: "Ville" }];
  assert.equal(await lib.appendSourceQuestions(db, ORG, "GOOGLE_FORMS|other", incoming, NOW), 0);
  assert.equal(await lib.appendSourceQuestions(db, ORG, "", incoming, NOW), 0);
  assert.deepEqual(db.writes, []);
  assert.equal(await lib.appendSourceQuestions(db, ORG, key, incoming, NOW), 1);
  assert.deepEqual(db.docs.get(`${C()}/source`).questions, [{ key: "Prénom", label: "Prénom" }, { key: "Ville", label: "Ville" }]);
  assert.equal(await lib.appendSourceQuestions(db, ORG, key, incoming, NOW), 0);
});

test("the probe goes through the site, so it also proves the /h/** rewrite", () => {
  assert.equal(lib.hookProbeUrl({ GCLOUD_PROJECT: "noctulist-asso" }), "https://noctulist-asso.web.app/h/probe/x");
  assert.equal(lib.hookProbeUrl({ FIREBASE_CONFIG: JSON.stringify({ projectId: "asso-123" }) }), "https://asso-123.web.app/h/probe/x");
  assert.equal(lib.HOOK_PROBE_PATH, "/h/probe/x");
  for (const env of [
    {},
    { FIREBASE_CONFIG: "not json" },
    { GCLOUD_PROJECT: "Bad_Project" },
    { GCLOUD_PROJECT: "evil.com/x" },
  ]) assert.equal(lib.hookProbeUrl(env), null, JSON.stringify(env));
});

test("the reception link is probed once per run and the note says what it answered", async () => {
  const HOOK = "https://noctulist-asso.web.app/h/probe/x";
  const run = async (db, reply) => {
    const g = fakeGoogle({ api: sheetApi() });
    const probes = [];
    const f = async (url, init = {}) => {
      if (String(url) === HOOK) {
        probes.push(init);
        if (reply instanceof Error) throw reply;
        return new Response("{}", { status: reply });
      }
      return g.f(url, init);
    };
    lib.resetOnboardingGoogle();
    await lib.runOnboardingCheck(db, NOW, { fetch: f, now: () => NOW, hookUrl: HOOK });
    return probes;
  };
  const db = fakeDb({ ...org("a", { check: false }), ...org("b", { check: false }) });
  const probes = await run(db, 405);
  assert.equal(probes.length, 1, "one probe for every organisation");
  assert.equal(probes[0].method, "GET");
  assert.equal(probes[0].headers, undefined, "no credentials");
  assert.equal(probes[0].redirect, "manual");
  assert.ok(probes[0].signal instanceof AbortSignal);
  assert.equal(db.docs.get(`${C("a")}/server`).hook, true);
  assert.equal(db.docs.get(`${C("b")}/server`).hook, true);
  // A definite answer other than the hook's 405 means the link is not reachable on the site: refused (401, 403),
  // or a site deployed without the /h/** rewrite (404, the site's page with 200, a redirect).
  for (const status of [401, 403, 404, 200, 302]) {
    await run(db, 405);
    assert.equal(db.docs.get(`${C("a")}/server`).hook, true);
    await run(db, status);
    assert.equal(db.docs.get(`${C("a")}/server`).hook, false, String(status));
  }
  // Only a failure on the way tells nothing: the note keeps what it held.
  for (const [held, reply] of [[405, 500], [405, 503], [405, 408], [405, 429], [404, 408], [404, 429], [405, new Error("timeout")], [404, 502], [404, new Error("network")]]) {
    await run(db, held);
    const before = db.docs.get(`${C("a")}/server`).hook;
    await run(db, reply);
    assert.equal(db.docs.get(`${C("a")}/server`).hook, before, String(reply));
  }
  await run(db, 405);
  assert.equal(db.docs.get(`${C("a")}/server`).hook, true);
  // No address: no probe, nothing said.
  const fresh = fakeDb(org("a", { check: false }));
  lib.resetOnboardingGoogle();
  await lib.runOnboardingCheck(fresh, NOW, { fetch: fakeGoogle().f, now: () => NOW, hookUrl: null });
  assert.equal("hook" in fresh.docs.get(`${C("a")}/server`), false);
});

test("the probe logs its status only", async () => {
  const lines = [];
  const out = process.stdout.write.bind(process.stdout);
  process.stdout.write = (chunk) => (lines.push(String(chunk)), true);
  try {
    const r = await lib.probeHook("https://p-12345.web.app/h/probe/x", { fetch: async () => new Response("secret body", { status: 403 }) });
    assert.deepEqual(r, { hook: false, status: 403 });
    assert.deepEqual(await lib.probeHook("https://x", { fetch: async () => { throw new Error("secret"); } }), { hook: null, status: 0 });
    await lib.runOnboardingCheck(fakeDb({}), NOW, { fetch: async () => new Response("secret body", { status: 405 }), now: () => NOW, hookUrl: "https://p-12345.web.app/h/probe/x" });
  } finally {
    process.stdout.write = out;
  }
  const text = lines.join("");
  assert.equal(text.includes("secret"), false);
  assert.equal(text.includes("web.app"), false);
  assert.ok(text.includes("405"));
});
