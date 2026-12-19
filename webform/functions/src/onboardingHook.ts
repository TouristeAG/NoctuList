// The Intégration reception link: `POST /h/{orgId}/{token}`, called by an external form tool (Tally, Typeform, Jotform)
// or a website's own form. The only public entry point of the space. Every submission becomes one card through the
// import core (onboarding.ts), under an id that is stable across the sender's retries.
//
// Nothing in a payload is trusted: it is parsed by pure functions, bounded (body, questions, labels, values, depth),
// never fetched from (a file answer is kept as its URL text), and never logged. Logs carry the organisation id, the
// status, the format and a code only: never the token, the URL, a label, an answer or the body.
import { createHash, timingSafeEqual } from "node:crypto";
import type { Firestore } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { boolOf } from "./common";
import {
  ONBOARDING_LIMITS, cleanAnswer, formSourceFromMap, idTrim, importResponses, intakeAfterImport, onboardingSourceKey,
  parseTimestamp, recordIntake, sourceKeyOf, syncFields, type ImportBatch, type OnboardingQuestion,
} from "./onboarding";
import { kotlinTrim } from "./validate";

export const HOOK_MAX_BYTES = 65536;
export const HOOK_PER_HOUR = 60;
const HOUR_MS = 3_600_000;
const HOOK_KEY = onboardingSourceKey("WEBHOOK", "hook");
const KEY_MAX = 200;
const ID_MAX = 200;
/** Nested arrays and objects in an answer are read this deep, no deeper. */
const VALUE_DEPTH = 6;
const MULTIPART_PARTS_MAX = 300;
const SCHEMA = 1;

const PATH = /^\/h\/([A-Za-z0-9_-]{1,64})\/([A-Za-z0-9]{32})$/;
const TOKEN = /^[A-Za-z0-9]{32}$/;
/** Firestore reserves ids of the form __x__: refused here, so they answer the same 404 as any unknown organisation. */
const RESERVED_ID = /^__.*__$/;

type Data = Record<string, unknown>;
const isRecord = (v: unknown): v is Data => v !== null && typeof v === "object" && !Array.isArray(v);
const own = (o: Data, key: string): boolean => Object.prototype.hasOwnProperty.call(o, key);
const sha256Hex = (data: Buffer | string): string => createHash("sha256").update(data).digest("hex");
const take = (text: string, n: number): string => (text.length <= n ? text : text.slice(0, n));

// ---------------------------------------------------------------- path and token

/** `/h/{orgId}/{token}`: organisation `[A-Za-z0-9_-]{1,64}` (not a reserved `__x__` id), token `[A-Za-z0-9]{32}`. */
export function parseHookPath(path: string): { orgId: string; token: string } | null {
  const m = PATH.exec(path);
  if (m === null || RESERVED_ID.test(m[1])) return null;
  return { orgId: m[1], token: m[2] };
}

/**
 * Constant time, on SHA-256 digests (same length whatever the input). A stored value that is not a well-formed token
 * never matches; the digests are compared anyway, so a missing token costs the same as a wrong one.
 */
export function tokenMatches(given: string, stored: unknown): boolean {
  const usable = typeof stored === "string" && TOKEN.test(stored);
  const a = createHash("sha256").update(String(given)).digest();
  const b = createHash("sha256").update(usable ? (stored as string) : "\u0000no token").digest();
  return timingSafeEqual(a, b) && usable && TOKEN.test(given);
}

// ---------------------------------------------------------------- bodies

const mimeOf = (contentType: string): string => (contentType.split(";")[0] ?? "").trim().toLowerCase();

/** The text parts of a multipart body, in order; null when the body is not well formed. */
function multipartPairs(raw: Buffer, contentType: string): Array<[string, string]> | null {
  const m = /;\s*boundary=(?:"([^"]{1,70})"|([^\s;"]{1,70}))/i.exec(contentType);
  if (m === null) return null;
  const delimiter = `--${m[1] ?? m[2]}`;
  // latin1 keeps one char per byte, so positions are byte positions and every part can be decoded as UTF-8 after.
  const text = raw.toString("latin1");
  let pos = text.indexOf(delimiter);
  if (pos < 0) return null;
  const pairs: Array<[string, string]> = [];
  for (let count = 0; ; count++) {
    pos += delimiter.length;
    if (text.startsWith("--", pos)) return pairs;
    if (count >= MULTIPART_PARTS_MAX || !text.startsWith("\r\n", pos)) return null;
    const start = pos + 2;
    const next = text.indexOf(`\r\n${delimiter}`, start);
    if (next < 0) return null;
    const part = text.slice(start, next);
    pos = next + 2;
    const headEnd = part.indexOf("\r\n\r\n");
    if (headEnd < 0) return null;
    const disposition = part
      .slice(0, headEnd)
      .split("\r\n")
      .find((line) => /^content-disposition\s*:/i.test(line));
    if (disposition === undefined) continue;
    if (/;\s*filename\*?\s*=/i.test(disposition)) continue;
    const name = /;\s*name="([^"]*)"/i.exec(disposition) ?? /;\s*name=([^;\s]+)/i.exec(disposition);
    if (name === null) continue;
    const utf8 = (s: string): string => Buffer.from(s, "latin1").toString("utf8");
    pairs.push([utf8(name[1]), utf8(part.slice(headEnd + 4))]);
  }
}

/** A plain object with these own keys ("__proto__" included); a repeated name joins its values with ", ". */
function pairsToRecord(pairs: ReadonlyArray<readonly [string, string]>): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [k, v] of pairs) {
    const value = own(out, k) ? `${out[k]}, ${v}` : v;
    Object.defineProperty(out, k, { value, enumerable: true, writable: true, configurable: true });
  }
  return out;
}

/** Text parts of a `multipart/form-data` body; a part with a `filename` is ignored. Null when not well formed. */
export function parseMultipart(raw: Buffer, contentType: string): Record<string, string> | null {
  const pairs = multipartPairs(raw, contentType);
  return pairs === null ? null : pairsToRecord(pairs);
}

export interface HookSubmission {
  format: "tally" | "typeform" | "jotform" | "flat";
  responseId: string;
  receivedAt: number;
  questions: OnboardingQuestion[];
  answers: Array<[string, string]>;
}

/** Questions (keys unique, at most 60) and the answers of the kept questions. */
class Collector {
  readonly questions: OnboardingQuestion[] = [];
  readonly answers: Array<[string, string]> = [];
  private readonly keys = new Set<string>();

  add(rawKey: string, rawLabel: string, value: string): void {
    const key = take(idTrim(rawKey), KEY_MAX);
    if (key === "") return;
    if (!this.keys.has(key)) {
      if (this.questions.length >= ONBOARDING_LIMITS.FIELDS) return;
      this.keys.add(key);
      const label = take(kotlinTrim(rawLabel), ONBOARDING_LIMITS.QUESTION_LABEL);
      this.questions.push({ key, label: label === "" ? take(key, ONBOARDING_LIMITS.QUESTION_LABEL) : label });
    }
    const answer = cleanAnswer(value);
    if (answer !== "") this.answers.push([key, answer]);
  }
}

/**
 * The text of an answer: a scalar is its text, an array its items joined with ", ", an object its scalar leaves joined
 * with a space (a file object with a `url` is that URL, nothing is fetched). Read [VALUE_DEPTH] levels deep at most.
 * [option]: turns an item into its option text (Tally).
 */
function textOf(value: unknown, option: (item: unknown) => string | null = () => null, depth = 0): string {
  if (typeof value === "string") return value;
  if (typeof value === "number") return Number.isFinite(value) ? String(value) : "";
  if (typeof value === "boolean") return value ? "true" : "false";
  if (depth >= VALUE_DEPTH) return "";
  const limit = ONBOARDING_LIMITS.TEXT + 1;
  if (Array.isArray(value)) {
    let out = "";
    for (const item of value) {
      const text = option(item) ?? textOf(item, option, depth + 1);
      if (kotlinTrim(text) === "") continue;
      out = out === "" ? text : `${out}, ${text}`;
      if (out.length > limit) break;
    }
    return out;
  }
  if (isRecord(value)) {
    if (own(value, "url") && typeof value.url === "string") return value.url;
    let out = "";
    for (const key of Object.keys(value)) {
      const text = textOf(value[key], () => null, depth + 1);
      if (kotlinTrim(text) === "") continue;
      out = out === "" ? text : `${out} ${text}`;
      if (out.length > limit) break;
    }
    return out;
  }
  return "";
}

/** A provider id: text or a whole number, not blank, at most ID_MAX characters; null otherwise. */
function providerId(value: unknown): string | null {
  const text = typeof value === "string" ? idTrim(value) : typeof value === "number" && Number.isSafeInteger(value) ? String(value) : "";
  return text === "" || text.length > ID_MAX ? null : text;
}

const timeOf = (value: unknown): number => (typeof value === "string" ? parseTimestamp(value) ?? 0 : 0);

/** Tally: `data.fields[]` with `key`, `label`, `value` and, for choices, `options[]` `{id, text}`. */
function tally(data: Data, c: Collector): string | null {
  const fields = (data.fields as unknown[]).filter(isRecord);
  // A checkbox question also sends one boolean field per option, keyed `{question key}_{option id}`: not questions.
  const choiceKeys = fields.filter((f) => Array.isArray(f.options) && typeof f.key === "string").map((f) => `${f.key as string}_`);
  for (const f of fields) {
    const key = typeof f.key === "string" ? f.key : "";
    if (typeof f.value === "boolean" && choiceKeys.some((prefix) => key.startsWith(prefix))) continue;
    const options = new Map<string, string>();
    if (Array.isArray(f.options)) {
      for (const o of f.options) if (isRecord(o) && typeof o.id === "string" && typeof o.text === "string") options.set(o.id, o.text);
    }
    const option = (item: unknown): string | null => (typeof item === "string" ? options.get(item) ?? null : null);
    c.add(key, typeof f.label === "string" ? f.label : "", textOf(f.value, option));
  }
  return providerId(data.responseId) ?? providerId(data.submissionId);
}

const TYPEFORM_VALUES = ["text", "email", "phone_number", "number", "boolean", "date", "url", "file_url", "file_urls"] as const;

function typeformValue(answer: Data): string {
  for (const name of TYPEFORM_VALUES) if (own(answer, name)) return textOf(answer[name]);
  if (isRecord(answer.choice)) return textOf([answer.choice.label, answer.choice.other]);
  if (isRecord(answer.choices)) return textOf([answer.choices.labels, answer.choices.other]);
  if (isRecord(answer.multi_format)) return textOf(answer.multi_format.text);
  return "";
}

/** Typeform: `form_response.answers[]` keyed by `field.ref` else `field.id`, labels from `definition.fields[]`. */
function typeform(response: Data, c: Collector): string | null {
  const labels = new Map<string, string>();
  const definition = isRecord(response.definition) && Array.isArray(response.definition.fields) ? response.definition.fields : [];
  const declared: Array<[string, string]> = [];
  for (const f of definition) {
    if (!isRecord(f) || typeof f.title !== "string") continue;
    const ref = typeof f.ref === "string" && f.ref !== "" ? f.ref : null;
    const id = typeof f.id === "string" && f.id !== "" ? f.id : null;
    if (id !== null) labels.set(`id:${id}`, f.title);
    if (ref !== null) labels.set(`ref:${ref}`, f.title);
    if (f.type !== "statement" && (ref ?? id) !== null) declared.push([(ref ?? id) as string, f.title]);
  }
  // Every question of the form, answered or not, so its field exists after a first test answer.
  for (const [key, label] of declared) c.add(key, label, "");
  for (const a of Array.isArray(response.answers) ? response.answers : []) {
    if (!isRecord(a) || !isRecord(a.field)) continue;
    const ref = typeof a.field.ref === "string" && a.field.ref !== "" ? a.field.ref : null;
    const id = typeof a.field.id === "string" && a.field.id !== "" ? a.field.id : null;
    const key = ref ?? id;
    if (key === null) continue;
    const label = (ref !== null ? labels.get(`ref:${ref}`) : undefined) ?? (id !== null ? labels.get(`id:${id}`) : undefined) ?? key;
    c.add(key, label, typeformValue(a));
  }
  // Hidden fields are the form owner's own (set in the form's link): kept, under their own keys.
  if (isRecord(response.hidden)) {
    for (const name of Object.keys(response.hidden)) c.add(`hidden.${name}`, name, textOf(response.hidden[name]));
  }
  return providerId(response.token);
}

const JOTFORM_SKIP = new Set(["submissionID", "formID", "ip", "rawRequest", "pretty", "webhookURL", "username", "type"]);
const JOTFORM_QUESTION = /^q\d+_(.+)$/;

/**
 * Jotform: the entries of `rawRequest` when present, else the other fields, without the technical ones. When some keys
 * have Jotform's question form `q{n}_{name}`, only those are answers, labelled with their name.
 */
function jotform(entries: ReadonlyArray<readonly [string, unknown]>, c: Collector): void {
  const kept = entries.filter(([k]) => !JOTFORM_SKIP.has(k) && !k.startsWith("event") && !k.startsWith("slug"));
  const questions = kept.filter(([k]) => JOTFORM_QUESTION.test(k));
  for (const [key, value] of questions.length > 0 ? questions : kept) {
    c.add(key, JOTFORM_QUESTION.exec(key)?.[1] ?? key, textOf(value));
  }
}

const objectEntries = (o: Data): Array<[string, unknown]> => Object.keys(o).map((k) => [k, o[k]]);

function parseJsonObject(text: string): Data | null {
  try {
    const value: unknown = JSON.parse(text);
    return isRecord(value) ? value : null;
  } catch {
    return null;
  }
}

/** The body as text, null when it is not valid UTF-8. A leading BOM is dropped. */
function utf8Text(raw: Buffer): string | null {
  try {
    const text = new TextDecoder("utf-8", { fatal: true }).decode(raw);
    return text.charCodeAt(0) === 0xfeff ? text.slice(1) : text;
  } catch {
    return null;
  }
}

/**
 * One submission from a JSON, form-encoded or multipart body, in this order: Tally (`data.fields`), Typeform
 * (`form_response`), Jotform (`submissionID`, or a form field `rawRequest` holding JSON), then any flat object.
 * `responseId` is the provider's own id when it has one; otherwise SHA-256 of the raw body (JSON and form-encoded),
 * or of the text parts for multipart (whose random boundary changes on every retry). Null without any answer.
 */
export function parseHookBody(raw: Buffer, contentType: string): HookSubmission | null {
  if (!Buffer.isBuffer(raw) || raw.length === 0 || raw.length > HOOK_MAX_BYTES) return null;
  const mime = mimeOf(contentType);
  const c = new Collector();
  let format: HookSubmission["format"] = "flat";
  let id: string | null = null;
  let hash: string;
  let receivedAt = 0;

  if (mime === "application/json") {
    const text = utf8Text(raw);
    const body = text === null ? null : parseJsonObject(text);
    if (body === null) return null;
    hash = sha256Hex(raw);
    if (isRecord(body.data) && Array.isArray(body.data.fields)) {
      format = "tally";
      id = tally(body.data, c);
      receivedAt = timeOf(body.data.createdAt);
    } else if (isRecord(body.form_response)) {
      format = "typeform";
      id = typeform(body.form_response, c);
      receivedAt = timeOf(body.form_response.submitted_at);
    } else if (own(body, "submissionID")) {
      format = "jotform";
      id = providerId(body.submissionID);
      const inner = typeof body.rawRequest === "string" ? parseJsonObject(body.rawRequest) : isRecord(body.rawRequest) ? body.rawRequest : null;
      jotform(objectEntries(inner ?? body), c);
    } else {
      for (const [key, value] of objectEntries(body)) c.add(key, key, textOf(value));
    }
  } else if (mime === "application/x-www-form-urlencoded" || mime === "multipart/form-data") {
    let pairs: Array<[string, string]> | null;
    if (mime === "multipart/form-data") {
      pairs = multipartPairs(raw, contentType);
      hash = sha256Hex(JSON.stringify(pairs));
    } else {
      const text = utf8Text(raw);
      pairs = text === null ? null : [...new URLSearchParams(text)];
      hash = sha256Hex(raw);
    }
    if (pairs === null) return null;
    const field = (name: string): string | undefined => pairs!.find(([k]) => k === name)?.[1];
    const rawRequest = field("rawRequest");
    const inner = rawRequest === undefined ? null : parseJsonObject(rawRequest);
    if (field("submissionID") !== undefined || inner !== null) {
      format = "jotform";
      id = providerId(field("submissionID"));
      jotform(inner !== null ? objectEntries(inner) : pairs, c);
    } else {
      for (const [key, value] of pairs) c.add(key, key, value);
    }
  } else {
    return null;
  }
  if (c.answers.length === 0) return null;
  return { format, responseId: id ?? hash, receivedAt, questions: c.questions, answers: c.answers };
}

// ---------------------------------------------------------------- rate

/**
 * One slot of the hour for [orgId]: a transaction on `onboardingPrivate/hookRate` `{ hour, count }`. A new hour starts
 * at 1; past HOOK_PER_HOUR it answers false without writing. A counter that cannot be read (another shape or schema)
 * also answers false: the link stays closed until the document is fixed or deleted, never open without a limit.
 */
export async function takeHookSlot(db: Firestore, orgId: string, now: number): Promise<boolean> {
  const ref = db.doc(`orgs/${orgId}/onboardingPrivate/hookRate`);
  const hour = Math.floor(now / HOUR_MS);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    let count = 0;
    if (snap.exists) {
      const d = snap.data() ?? {};
      const readable = d.schema === SCHEMA && Number.isSafeInteger(d.hour) && Number.isSafeInteger(d.count) && (d.count as number) >= 0;
      if (!readable) return false;
      if (d.hour === hour) count = d.count as number;
    }
    if (count >= HOOK_PER_HOUR) return false;
    tx.set(ref, { schema: SCHEMA, lastModified: now, hour, count: count + 1 });
    return true;
  });
}

// ---------------------------------------------------------------- the call

export interface HookRequest { method: string; path: string; contentType: string; rawBody: Buffer }

const ANSWER = {
  ok: { status: 200, body: '{"ok":true}' },
  badBody: { status: 400, body: '{"error":"bad_request"}' },
  notFound: { status: 404, body: '{"error":"not_found"}' },
  method: { status: 405, body: '{"error":"method_not_allowed"}' },
  tooBig: { status: 413, body: '{"error":"too_large"}' },
  rate: { status: 429, body: '{"error":"too_many_requests"}' },
  retry: { status: 500, body: '{"error":"try_again"}' },
} as const;

function errorCode(e: unknown): string {
  const code = (e as { code?: unknown } | null)?.code;
  return typeof code === "number" || typeof code === "string" ? String(code).slice(0, 40) : "unknown";
}

/**
 * Appends the questions not known yet to the linked reception link's `onboardingConfig/source` (60 at most), in one
 * transaction. False when the reception link is no longer the linked form.
 */
async function addQuestions(db: Firestore, orgId: string, questions: readonly OnboardingQuestion[], now: number): Promise<boolean> {
  const ref = db.doc(`orgs/${orgId}/onboardingConfig/source`);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKeyOf(source) !== HOOK_KEY) return false;
    const known = new Set(source!.questions.map((q) => q.key));
    const added = questions.filter((q) => !known.has(q.key));
    const merged = [...source!.questions, ...added].slice(0, ONBOARDING_LIMITS.FIELDS);
    if (merged.length > source!.questions.length) {
      tx.set(ref, { questions: merged.map((q) => ({ key: q.key, label: q.label })), lastModified: now }, { merge: true });
    }
    return true;
  });
}

/**
 * The reception link, in this order: not POST 405; a path that is not `/h/{orgId}/{token}` 404; a raw body over
 * HOOK_MAX_BYTES 413; the space off, no token stored, a token that does not match or a linked form that is not the
 * reception link: the same 404 after the same three reads; no slot left this hour 429; an unreadable body 400; then the
 * import: 200 whether the card was created or already existed, 500 when a write failed (the sender tries again).
 */
export async function handleHook(db: Firestore, req: HookRequest, now: number): Promise<{ status: number; body: string }> {
  let orgId = "";
  let format = "";
  let code = "";
  const done = (answer: { status: number; body: string }, why: string): { status: number; body: string } => {
    code = why;
    logger.info("onboarding hook", { orgId, status: answer.status, format, code });
    return { status: answer.status, body: answer.body };
  };
  if (req.method !== "POST") return done(ANSWER.method, "METHOD");
  const target = parseHookPath(req.path);
  if (target === null) return done(ANSWER.notFound, "NOT_FOUND");
  orgId = target.orgId;
  const raw = Buffer.isBuffer(req.rawBody) ? req.rawBody : Buffer.alloc(0);
  if (raw.length > HOOK_MAX_BYTES) return done(ANSWER.tooBig, "TOO_BIG");
  try {
    // Always the same three reads, whatever is missing: no answer and no timing tells which organisations exist.
    const [space, hook, sourceSnap] = await Promise.all([
      db.doc(`orgs/${orgId}/institutionSettings/space_onboarding_enabled`).get(),
      db.doc(`orgs/${orgId}/onboardingPrivate/webhook`).get(),
      db.doc(`orgs/${orgId}/onboardingConfig/source`).get(),
    ]);
    const matches = tokenMatches(target.token, hook.exists ? hook.get("token") : undefined);
    // Read as institutionSetting does for the scheduled check: a string, or the boolean true.
    const value: unknown = space.exists ? space.get("value") : undefined;
    const enabled = boolOf(typeof value === "string" ? value : value === true ? "true" : "");
    const linked = sourceKeyOf(sourceSnap.exists ? formSourceFromMap(sourceSnap.data()) : null) === HOOK_KEY;
    if (!(matches && enabled && linked)) return done(ANSWER.notFound, "NOT_FOUND");

    if (!(await takeHookSlot(db, orgId, now))) return done(ANSWER.rate, "RATE");
    const submission = parseHookBody(raw, req.contentType);
    if (submission === null) return done(ANSWER.badBody, "BAD_BODY");
    format = submission.format;

    if (!(await addQuestions(db, orgId, submission.questions, now))) return done(ANSWER.notFound, "NOT_LINKED");
    try {
      // Never adopts an existing field and never creates the fields document (the app owns its default names).
      const fields = await syncFields(db, orgId, submission.questions, false, now, false);
      if (fields === "LOCKED" || fields === "NO_FIELDS") code = fields;
    } catch (e) {
      code = `FIELDS_${errorCode(e)}`;
    }
    const batch: ImportBatch = {
      kind: "WEBHOOK",
      sourceId: "hook",
      title: "",
      questions: submission.questions,
      responses: [{ responseId: submission.responseId, receivedAt: submission.receivedAt, answers: submission.answers }],
      cursor: "",
      timestamped: false,
    };
    const outcome = await importResponses(db, orgId, batch, batch.responses, now);
    if (outcome.code === "NOT_LINKED") return done(ANSWER.notFound, "NOT_LINKED");
    if (outcome.code !== "") return done(ANSWER.retry, outcome.code);
    if (outcome.failed > 0) return done(ANSWER.retry, "WRITE_FAILED");
    const intake = intakeAfterImport(batch, outcome, null, now);
    if (intake !== null) {
      try {
        await recordIntake(db, orgId, HOOK_KEY, intake);
      } catch (e) {
        // The card is saved: a retry would add nothing but the intake line.
        code = `INTAKE_${errorCode(e)}`;
      }
    }
    return done(ANSWER.ok, code !== "" ? code : outcome.created > 0 ? "" : "EXISTING");
  } catch (e) {
    return done(ANSWER.retry, `ERROR_${errorCode(e)}`);
  }
}
