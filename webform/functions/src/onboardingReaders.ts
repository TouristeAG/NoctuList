// Readers of a linked Google Form or Google Sheet on the server: the same addresses, bounds, parsing and batches
// as the app's GoogleFormsReader.kt and GoogleSheetsReader.kt (package com.eventmanager.app.onboarding.google),
// pinned to them by the formsBatches and sheetZones groups of test/onboarding-cases.json. They reach Google only
// through the `get` they are given (googleGet in onboardingCheck.ts, a fake in tests).
import {
  ONBOARDING_LIMITS, idBlank, idTrim, tableBatch,
  type ImportBatch, type OnboardingQuestion, type RawResponse,
} from "./onboarding";
import { kotlinTrim } from "./validate";
import { sheetZone } from "./zones";

/** What `get` gives back: the status (0 no answer, -1 too big, -3 past the run's deadline) and the body text. */
export interface TextReply { status: number; text: string }
export type TextGet = (url: string) => Promise<TextReply>;
/** A batch, or a code made of A-Z, 0-9 and `_`, never Google's text. */
export type ReadOutcome = { batch: ImportBatch } | { code: string };

export const STATUS_TOO_BIG = -1;
export const STATUS_DEADLINE = -3;

/**
 * googleErrorCode (Kotlin) on a status and a body (text or parsed JSON). Google's text is only searched for its
 * reason markers, never passed on. Server only: -3 is `DEADLINE` (the run stopped before the call).
 */
export function googleErrorCode(status: number, body: unknown): string {
  const text = typeof body === "string" ? body : body === null || body === undefined ? "" : JSON.stringify(body) ?? "";
  if (status === 0) return "NETWORK";
  if (status === STATUS_TOO_BIG) return "TOO_BIG";
  if (status === STATUS_DEADLINE) return "DEADLINE";
  if (status < 0) return "NETWORK";
  if (status === 401) return "NO_CONSENT";
  if (status === 403 && (text.includes("SERVICE_DISABLED") || text.includes("accessNotConfigured"))) return "API_DISABLED";
  if (status === 403 && (text.includes("ACCESS_TOKEN_SCOPE_INSUFFICIENT") || text.includes("insufficientPermissions"))) return "NO_CONSENT";
  if (status === 403) return "NO_ACCESS";
  if (status === 404) return "NOT_FOUND";
  return `HTTP_${status}`;
}

const ok = (status: number): boolean => status >= 200 && status <= 299;

// ---------------------------------------------------------------- JSON with the text of its numbers

/** A JSON number as the exact text Google sent (kotlinx keeps it so, JSON.parse would round it). */
export class JsonNumber {
  constructor(readonly text: string) {}
}

type Json = null | boolean | string | JsonNumber | Json[] | { [key: string]: Json };

const NUMBER = /-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?/y;

/**
 * Strict JSON (RFC 8259, what JSON.parse accepts) where every number is a [JsonNumber] holding its literal text.
 * Null when the text is not JSON. Objects are plain objects whose keys are own properties ("__proto__" included).
 */
export function parseJsonKeepingNumbers(text: string): Json | undefined {
  let i = 0;
  const space = (): void => {
    while (i < text.length) {
      const c = text.charCodeAt(i);
      if (c === 0x20 || c === 0x09 || c === 0x0a || c === 0x0d) i++;
      else break;
    }
  };
  const fail = (): never => {
    throw new SyntaxError("json");
  };
  // Finds the closing quote by hand (a regular expression over a long cell can exhaust the stack), then lets
  // JSON.parse decode and validate the string's escapes and control characters.
  const str = (): string => {
    let j = i + 1;
    let escaped = false;
    for (;;) {
      if (j >= text.length) fail();
      const c = text.charCodeAt(j);
      if (escaped) {
        escaped = false;
      } else if (c === 0x5c) {
        escaped = true;
      } else if (c === 0x22) {
        break;
      }
      j++;
    }
    const value = JSON.parse(text.slice(i, j + 1)) as string;
    i = j + 1;
    return value;
  };
  const value = (depth: number): Json => {
    if (depth > 512) fail();
    space();
    const c = text[i];
    if (c === "{") {
      i++;
      const out: { [key: string]: Json } = {};
      space();
      if (text[i] === "}") {
        i++;
        return out;
      }
      for (;;) {
        space();
        if (text[i] !== '"') fail();
        const key = str();
        space();
        if (text[i] !== ":") fail();
        i++;
        Object.defineProperty(out, key, { value: value(depth + 1), enumerable: true, writable: true, configurable: true });
        space();
        if (text[i] === ",") {
          i++;
          continue;
        }
        if (text[i] === "}") {
          i++;
          return out;
        }
        fail();
      }
    }
    if (c === "[") {
      i++;
      const out: Json[] = [];
      space();
      if (text[i] === "]") {
        i++;
        return out;
      }
      for (;;) {
        out.push(value(depth + 1));
        space();
        if (text[i] === ",") {
          i++;
          continue;
        }
        if (text[i] === "]") {
          i++;
          return out;
        }
        fail();
      }
    }
    if (c === '"') return str();
    for (const [word, v] of [["true", true], ["false", false], ["null", null]] as const) {
      if (text.startsWith(word, i)) {
        i += word.length;
        return v;
      }
    }
    NUMBER.lastIndex = i;
    const m = NUMBER.exec(text);
    if (m === null || m[0] === "") fail();
    i += m![0].length;
    return new JsonNumber(m![0]);
  };
  try {
    const out = value(0);
    space();
    return i === text.length ? out : undefined;
  } catch (e) {
    if (e instanceof SyntaxError || e instanceof RangeError) return undefined;
    throw e;
  }
}

const isObject = (v: unknown): v is { [key: string]: Json } =>
  v !== null && typeof v === "object" && !Array.isArray(v) && !(v instanceof JsonNumber);
const get = (o: { [key: string]: Json }, key: string): Json | undefined =>
  Object.prototype.hasOwnProperty.call(o, key) ? o[key] : undefined;
/** JsonPrimitive.content of kotlinx: a string as is, a number as its text, true, false, null as words. */
const content = (v: Json | undefined): string | null =>
  typeof v === "string" ? v : v instanceof JsonNumber ? v.text : v === true ? "true" : v === false ? "false" : v === null ? "null" : null;

// ---------------------------------------------------------------- Google Sheets (GoogleSheetsReader.kt)

const SHEET_ID = /^[A-Za-z0-9_-]{20,}$/;
const SOURCE_ID = /^([A-Za-z0-9_-]{20,}):(\d+)$/;
const LONG_MAX = 9223372036854775807n;
const LONG_MIN = -9223372036854775808n;

/** Kotlin toLongOrNull of a decimal text (`+` or `-` sign allowed), as canonical text; null outside a Long. */
function longText(text: string): string | null {
  if (!/^[+-]?\d+$/.test(text)) return null;
  const n = BigInt(text);
  return n > LONG_MAX || n < LONG_MIN ? null : n.toString();
}

export interface SheetMeta { title: string; timeZone: string | null; tabs: Array<{ sheetId: string; title: string }> }

/**
 * The metadata reply: the spreadsheet's title ("" when absent), its time zone (null when absent) and its tabs, each
 * id as decimal text (missing is 0). Null for a body of another shape (no `sheets` list, a tab without a title, an
 * id that is not a whole JSON number within a Long).
 */
export function parseSheetMeta(text: string): SheetMeta | null {
  const meta = parseJsonKeepingNumbers(text);
  if (!isObject(meta)) return null;
  const properties = get(meta, "properties");
  const props = isObject(properties) ? properties : null;
  const title = props !== null && typeof get(props, "title") === "string" ? (get(props, "title") as string) : "";
  const zone = props !== null && typeof get(props, "timeZone") === "string" ? (get(props, "timeZone") as string) : null;
  const sheets = get(meta, "sheets");
  if (!Array.isArray(sheets)) return null;
  const tabs: SheetMeta["tabs"] = [];
  for (const sheet of sheets) {
    const p = isObject(sheet) ? get(sheet, "properties") : undefined;
    if (!isObject(p)) return null;
    const raw = get(p, "sheetId");
    let sheetId: string | null;
    if (raw === undefined) sheetId = "0"; // A default value may be left out of the JSON.
    else if (raw instanceof JsonNumber || raw === null || typeof raw === "boolean") sheetId = longText(content(raw)!);
    else sheetId = null;
    const tabTitle = get(p, "title");
    if (sheetId === null || typeof tabTitle !== "string") return null;
    tabs.push({ sheetId, title: tabTitle });
  }
  return { title, timeZone: zone, tabs };
}

/** The `values` rows of a values reply, each cell through [cell]; null when the reply has another shape. */
function rowsOf<T>(text: string, cell: (v: Json) => T | undefined): T[][] | null {
  const body = parseJsonKeepingNumbers(text);
  if (!isObject(body)) return null;
  const values = get(body, "values");
  if (values === undefined || values === null) return [];
  if (!Array.isArray(values)) return null;
  const out: T[][] = [];
  for (const row of values) {
    if (!Array.isArray(row)) return null;
    const cells: T[] = [];
    for (const v of row) {
      const c = cell(v);
      if (c === undefined) return null;
      cells.push(c);
    }
    out.push(cells);
  }
  return out;
}

/**
 * The formatted values: every cell as a string (a number as its literal text, null as ""), so tableBatch never sees
 * a number. Null for another shape, a cell that is a list or an object included.
 */
export function parseSheetValues(text: string): string[][] | null {
  return rowsOf(text, (v) => (v === null ? "" : Array.isArray(v) || isObject(v) ? undefined : content(v)!));
}

/**
 * Column A unformatted: each cell as the exact text of its JSON number (true, false and null as their words, which
 * are never serials), null for a string, a list or an object. Null for a reply of another shape.
 */
export function parseSheetSerials(text: string): Array<Array<string | null>> | null {
  return rowsOf<string | null>(text, (v) => (typeof v === "string" ? null : content(v)));
}

/** java.net.URLEncoder.encode(text, UTF-8) with `+` written `%20`, a lone surrogate as `?`. */
export function javaUrlEncode(text: string): string {
  const safe = text.replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, "?");
  return encodeURIComponent(safe)
    .replace(/[!'()~]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}

const sheetsBase = (spreadsheetId: string): string => `https://sheets.googleapis.com/v4/spreadsheets/${spreadsheetId}`;
const quotedTab = (title: string): string => "'" + title.replace(/'/g, "''") + "'";

/**
 * GoogleSheetsReader.read on the stored source id `{spreadsheetId}:{gid}`: the metadata (with the spreadsheet's time
 * zone), the tab's formatted values, then its column A unformatted. A gid no tab has is NO_TAB. Times written
 * without a zone are read in the spreadsheet's zone, UTC when it gives none.
 */
export async function readSheet(sourceId: string, getText: TextGet): Promise<ReadOutcome> {
  const m = SOURCE_ID.exec(sourceId);
  const gid = m === null ? null : longText(m[2]);
  if (m === null || gid === null || !SHEET_ID.test(m[1])) return { code: "BAD_ADDRESS" };
  const spreadsheetId = m[1];
  const base = sheetsBase(spreadsheetId);
  const metaReply = await getText(`${base}?fields=properties(title,timeZone),sheets.properties(sheetId,title)`);
  if (!ok(metaReply.status)) return { code: googleErrorCode(metaReply.status, metaReply.text) };
  const meta = parseSheetMeta(metaReply.text);
  if (meta === null) return { code: "BAD_SHAPE" };
  const tab = meta.tabs.find((t) => t.sheetId === gid);
  if (tab === undefined) return { code: "NO_TAB" };

  const valuesReply = await getText(`${base}/values/${javaUrlEncode(quotedTab(tab.title))}?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE`);
  if (!ok(valuesReply.status)) return { code: googleErrorCode(valuesReply.status, valuesReply.text) };
  const rows = parseSheetValues(valuesReply.text);
  // A response sheet starts with a row of questions.
  if (rows === null || rows.length === 0 || rows[0].every((c) => kotlinTrim(c) === "")) return { code: "BAD_SHAPE" };

  // Column A again, unformatted, so ids do not move with the sheet's locale or date format.
  const serialReply = await getText(
    `${base}/values/${javaUrlEncode(quotedTab(tab.title) + "!A:A")}?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER`,
  );
  if (!ok(serialReply.status)) return { code: googleErrorCode(serialReply.status, serialReply.text) };
  const columnA = parseSheetSerials(serialReply.text);
  if (columnA === null) return { code: "BAD_SHAPE" };
  // Data row r (rows.slice(1)[r]) takes column A of sheet row r + 1.
  const serials = rows.slice(1).map((_, r) => columnA[r + 1]?.[0] ?? null);
  const batch = tableBatch("GOOGLE_SHEETS", `${spreadsheetId}:${gid}`, meta.title, rows, serials, sheetZone(meta.timeZone));
  return batch === null ? { code: "BAD_SHAPE" } : { batch };
}

// ---------------------------------------------------------------- Google Forms (GoogleFormsReader.kt)

/** FORMS_CURSOR_MARGIN_MS: responses are read from the cursor minus this. */
export const FORMS_CURSOR_MARGIN_MS = 600_000;
export const FORMS_READ_MAX_PAGES = 40;
/** Characters (not bytes) of response bodies in one read. */
export const FORMS_READ_MAX_CHARS = 80 * 1024 * 1024;
const PAGE_SIZE = 1000;
const FUTURE_CURSOR_MS = 86_400_000;
const FORM_FIELDS = "formId,info(title,documentTitle),items(itemId,title,questionItem,questionGroupItem)";
const RESPONSE_FIELDS = "responses(responseId,createTime,lastSubmittedTime,answers),nextPageToken";
const FORM_ID = /^[A-Za-z0-9_-]{20,}$/;
/** The id of an answering page, which the API refuses. */
const PUBLISHED_ID = /^1FAIpQL[A-Za-z0-9_-]{13,}$/;

export interface FormsForm { title: string; questions: OnboardingQuestion[] }
export interface FormsPage { responses: RawResponse[]; nextPageToken: string }

type Obj = Record<string, unknown>;
const obj = (v: unknown): Obj | null => (v !== null && typeof v === "object" && !Array.isArray(v) ? (v as Obj) : null);
const own = (o: Obj | null, key: string): unknown => (o !== null && Object.prototype.hasOwnProperty.call(o, key) ? o[key] : undefined);
const str = (o: Obj | null, key: string): string | null => {
  const v = own(o, key);
  return typeof v === "string" ? v : null;
};
const take = (text: string, n: number): string => (text.length <= n ? text : text.slice(0, n));

/** parseFormsForm (Kotlin) on a parsed `forms.get` body; null for another shape. */
export function parseFormsForm(body: unknown): FormsForm | null {
  const root = obj(body);
  if (root === null) return null;
  const info = obj(own(root, "info"));
  const t = str(info, "title");
  const title = t !== null && !idBlank(t) ? t : str(info, "documentTitle") ?? "";
  const rawItems = own(root, "items");
  let items: Obj[];
  if (rawItems === undefined || rawItems === null) items = [];
  else if (Array.isArray(rawItems)) {
    items = [];
    for (const it of rawItems) {
      const o = obj(it);
      if (o === null) return null;
      items.push(o);
    }
  } else return null;
  const questions: OnboardingQuestion[] = [];
  const seen = new Set<string>();
  const add = (key: string | null, label: (fallback: string) => string): void => {
    if (key === null || idBlank(key) || questions.length >= ONBOARDING_LIMITS.FIELDS) return;
    if (seen.has(key)) return;
    seen.add(key);
    questions.push({ key, label: take(label(`Question ${questions.length + 1}`), ONBOARDING_LIMITS.QUESTION_LABEL) });
  };
  for (const item of items) {
    const itemTitle = idTrim(str(item, "title") ?? "");
    const single = obj(own(obj(own(item, "questionItem")), "question"));
    if (single !== null) {
      add(str(single, "questionId"), (fallback) => (itemTitle === "" ? fallback : itemTitle));
      continue;
    }
    const group = own(obj(own(item, "questionGroupItem")), "questions");
    if (!Array.isArray(group)) continue;
    for (const row of group) {
      const question = obj(row);
      if (question === null) continue;
      const rowTitle = idTrim(str(obj(own(question, "rowQuestion")), "title") ?? "");
      add(str(question, "questionId"), (fallback) => {
        const r = rowTitle === "" ? fallback : rowTitle;
        return itemTitle === "" ? r : `${itemTitle} / ${r}`;
      });
    }
  }
  return { title, questions };
}

function answerValues(answer: Obj): string[] {
  const list = (o: unknown): unknown[] => {
    const a = own(obj(o), "answers");
    return Array.isArray(a) ? a : [];
  };
  const texts = list(own(answer, "textAnswers")).flatMap((v) => {
    const s = str(obj(v), "value");
    return s === null ? [] : [s];
  });
  const files = list(own(answer, "fileUploadAnswers")).flatMap((v) => {
    const o = obj(v);
    if (o === null) return [];
    const name = str(o, "fileName");
    const s = name !== null && !idBlank(name) ? name : str(o, "fileId");
    return s === null ? [] : [s];
  });
  return [...texts, ...files].filter((v) => !idBlank(v));
}

/** parseFormsResponses (Kotlin) on one parsed `forms.responses.list` page; null for another shape. */
export function parseFormsResponses(body: unknown): FormsPage | null {
  const root = obj(body);
  if (root === null) return null;
  const raw = own(root, "responses");
  let list: Obj[];
  if (raw === undefined || raw === null) list = [];
  else if (Array.isArray(raw)) {
    list = [];
    for (const r of raw) {
      const o = obj(r);
      if (o === null) return null;
      list.push(o);
    }
  } else return null;
  const responses: RawResponse[] = [];
  for (const response of list) {
    const rawAnswers = own(response, "answers");
    let answersObject: Obj;
    if (rawAnswers === undefined || rawAnswers === null) answersObject = {};
    else {
      const o = obj(rawAnswers);
      if (o === null) return null;
      answersObject = o;
    }
    const responseId = str(response, "responseId");
    if (responseId === null || idBlank(responseId)) continue;
    const receivedAt = parseFormsTime(str(response, "lastSubmittedTime")) ?? parseFormsTime(str(response, "createTime")) ?? 0;
    const answers: Array<[string, string]> = [];
    for (const key of Object.keys(answersObject)) {
      const a = obj(answersObject[key]);
      if (a === null) continue;
      const values = answerValues(a);
      if (values.length > 0) answers.push([key, values.join(", ")]);
    }
    responses.push({ responseId, receivedAt, answers });
  }
  const token = str(root, "nextPageToken");
  return { responses, nextPageToken: token !== null && !idBlank(token) ? token : "" };
}

/** ISO_OFFSET_DATE_TIME (strict fields, case-insensitive T and Z, lenient offset), 4-digit years. */
const RFC3339 = /^(\d{4})-(\d{2})-(\d{2})[Tt](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?(?:([Zz])|([+-])(\d{2})(?::?(\d{2})(?::?(\d{2}))?)?)$/;

/** parseFormsTime (Kotlin): milliseconds of an RFC 3339 time, any fraction cut to milliseconds; null otherwise. */
export function parseFormsTime(text: string | null | undefined): number | null {
  if (text === null || text === undefined || kotlinTrim(text) === "") return null;
  const m = RFC3339.exec(kotlinTrim(text));
  if (m === null) return null;
  const [y, mo, d, h, mi, s] = [m[1], m[2], m[3], m[4], m[5], m[6] ?? "0"].map(Number);
  if (mo < 1 || mo > 12 || h > 23 || mi > 59 || s > 59) return null;
  const leap = y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0);
  if (d < 1 || d > [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][mo - 1]) return null;
  let offset = 0;
  if (m[8] === undefined) {
    const oh = Number(m[10]);
    const om = Number(m[11] ?? "0");
    const os = Number(m[12] ?? "0");
    if (om > 59 || os > 59) return null;
    offset = oh * 3600 + om * 60 + os;
    if (offset > 18 * 3600) return null;
    if (m[9] === "-") offset = -offset;
  }
  const date = new Date(0);
  date.setUTCFullYear(y, mo - 1, d);
  date.setUTCHours(h, mi, s, 0);
  const millis = Number((m[7] ?? "").padEnd(3, "0").slice(0, 3));
  return date.getTime() - offset * 1000 + millis;
}

/** Kotlin toLongOrNull as a number (only whole numbers the app writes: the result stays exact below 2^53). */
function longOf(text: string): number | null {
  const t = longText(text);
  return t === null ? null : Number(t);
}

/**
 * formsBatch (Kotlin): responses oldest first (ties by id), each response's answers in the form's question order,
 * then the questions the form no longer lists by key (UTF-16 order); the cursor is the largest `receivedAt`, never
 * below [cursor], "" when both are missing.
 */
export function formsBatch(formId: string, form: FormsForm, responses: readonly RawResponse[], cursor: string): ImportBatch {
  const position = new Map<string, number>();
  form.questions.forEach((q, i) => {
    if (!position.has(q.key)) position.set(q.key, i);
  });
  const cmp = (a: string, b: string): number => (a < b ? -1 : a > b ? 1 : 0);
  const pos = (key: string): number => position.get(key) ?? Number.MAX_SAFE_INTEGER;
  const ordered = [...responses]
    .sort((a, b) => a.receivedAt - b.receivedAt || cmp(a.responseId, b.responseId))
    .map((r) => ({ ...r, answers: [...r.answers].sort((a, b) => pos(a[0]) - pos(b[0]) || cmp(a[0], b[0])) }));
  const from = longOf(cursor);
  let latest = from !== null && from > 0 ? from : 0;
  for (const r of ordered) if (r.receivedAt > latest) latest = r.receivedAt;
  return {
    kind: "GOOGLE_FORMS",
    sourceId: formId,
    title: form.title,
    questions: form.questions,
    responses: ordered,
    cursor: latest > 0 ? String(latest) : "",
    timestamped: true,
  };
}

const tryParse = (text: string): unknown => {
  try {
    return JSON.parse(text);
  } catch {
    return undefined;
  }
};

/** yyyy-MM-dd'T'HH:mm:ss'Z' in UTC. */
const filterTime = (ms: number): string => new Date(ms).toISOString().slice(0, 19) + "Z";

/**
 * GoogleFormsReader.read: the form, then its responses page after page, with the app's exact addresses. [cursor]
 * must come from usableCursor; a positive number at most a day ahead of [now] reads from it minus 10 minutes, with
 * the filter on every page. At most 40 pages and [maxChars] characters of responses, beyond that TOO_BIG. An
 * answering id (`1FAIpQL…`) is PUBLISHED_LINK and an id of another shape BAD_ADDRESS, before any call.
 */
export async function readForm(formId: string, cursor: string, getText: TextGet, now: number, maxChars = FORMS_READ_MAX_CHARS): Promise<ReadOutcome> {
  if (PUBLISHED_ID.test(formId)) return { code: "PUBLISHED_LINK" };
  if (!FORM_ID.test(formId)) return { code: "BAD_ADDRESS" };
  const base = `https://forms.googleapis.com/v1/forms/${formId}`;
  const formReply = await getText(`${base}?prettyPrint=false&fields=${javaUrlEncode(FORM_FIELDS)}`);
  if (!ok(formReply.status)) return { code: googleErrorCode(formReply.status, formReply.text) };
  const form = parseFormsForm(tryParse(formReply.text));
  if (form === null) return { code: "BAD_SHAPE" };

  const parsed = longOf(cursor);
  const from = parsed !== null && parsed > 0 && parsed <= now + FUTURE_CURSOR_MS ? parsed : null;
  let url = `${base}/responses?pageSize=${PAGE_SIZE}&prettyPrint=false&fields=${javaUrlEncode(RESPONSE_FIELDS)}`;
  if (from !== null) url += "&filter=" + javaUrlEncode("timestamp >= " + filterTime(from - FORMS_CURSOR_MARGIN_MS));
  const responses: RawResponse[] = [];
  let total = 0;
  let token = "";
  for (let page = 0; page < FORMS_READ_MAX_PAGES; page++) {
    const reply = await getText(token === "" ? url : `${url}&pageToken=${javaUrlEncode(token)}`);
    if (!ok(reply.status)) return { code: googleErrorCode(reply.status, reply.text) };
    total += reply.text.length;
    if (total > maxChars) return { code: "TOO_BIG" };
    const p = parseFormsResponses(tryParse(reply.text));
    if (p === null) return { code: "BAD_SHAPE" };
    for (const r of p.responses) responses.push(r);
    token = p.nextPageToken;
    if (token === "") return { batch: formsBatch(formId, form, responses, from === null ? "" : String(from)) };
  }
  return { code: "TOO_BIG" };
}
