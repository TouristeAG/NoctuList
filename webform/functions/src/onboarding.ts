// Import core of the Intégration space on the server: the same ids, fields and cards as the app's Kotlin core
// (package com.eventmanager.app.onboarding: OnboardingResponseIds, OnboardingQuestions, OnboardingImportLogic,
// OnboardingTable, OnboardingFormCodec, OnboardingCodec, OnboardingService.importBatch). Pinned to it by
// test/onboarding-cases.json, which both sides run.
//
// Strings are compared, cut and sorted by UTF-16 code unit, as Kotlin does. Whitespace is never JavaScript's
// trim() or \s: each rule uses the explicit set its Kotlin namesake uses.
import type { Firestore } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { millisOf, sha256 } from "./common";
import { kotlinTrim } from "./validate";
import { localToEpoch } from "./zones";

export const ONBOARDING_LIMITS = { FIELDS: 60, TEXT: 2000, QUESTION_LABEL: 200 } as const;
/** ONBOARDING_NAME_MAX: longest field label. */
export const ONBOARDING_NAME_MAX = 40;
const COLUMNS_MAX = 12;
const MAX_VALUES = 60;
const ERROR_CODE_MAX = 40;
const SCHEMA = 1;

/** Kinds the server reads or receives. */
export type OnboardingKind = "GOOGLE_FORMS" | "GOOGLE_SHEETS" | "WEBHOOK";
/** Every kind of OnboardingSourceKind (CSV and MANUAL exist only on devices). */
export type OnboardingSourceKind = OnboardingKind | "CSV" | "MANUAL";
export type OnboardingTarget = "FIRST_NAME" | "LAST_NAME" | "FULL_NAME" | "EMAIL" | "PHONE" | "BIRTH_DATE" | "AGE" | "GENDER" | "CUSTOM";

export interface OnboardingQuestion { key: string; label: string }
export interface RawResponse { responseId: string; receivedAt: number; answers: Array<[string, string]> }
export interface ImportBatch {
  kind: OnboardingSourceKind;
  sourceId: string;
  title: string;
  questions: OnboardingQuestion[];
  responses: RawResponse[];
  cursor: string;
  timestamped: boolean;
  /** Question key to field id, consulted before the fields' source keys (CSV on devices). */
  keyToField?: Record<string, string>;
  /** Server only, set by tableBatch: the id of every data row in sheet order, "" for a row that gives no response. */
  rows?: string[];
}
/** OnboardingField. */
export interface FieldDoc { id: string; label: string; target: OnboardingTarget; primary: boolean; active: boolean; sourceKey: string }
/** OnboardingFormSource: the one linked form. */
export interface FormSource { kind: OnboardingSourceKind; sourceId: string; title: string; questions: OnboardingQuestion[]; timestamped: boolean }
export interface Intake { cursor: string; lastCheckAt: number; lastCheckBy: "DEVICE" | "SERVER"; lastCheckCount: number; lastErrorCode: string; sourceKey: string }

type Data = Record<string, unknown>;
const LINKABLE: ReadonlySet<string> = new Set(["GOOGLE_FORMS", "GOOGLE_SHEETS", "WEBHOOK"]);
const TARGETS: ReadonlySet<string> = new Set(["FIRST_NAME", "LAST_NAME", "FULL_NAME", "EMAIL", "PHONE", "BIRTH_DATE", "AGE", "GENDER", "CUSTOM"]);
const KINDS: ReadonlySet<string> = new Set(["GOOGLE_FORMS", "GOOGLE_SHEETS", "WEBHOOK", "CSV", "MANUAL"]);

// ---------------------------------------------------------------- text helpers

/** isIdSpace: every char up to U+0020, U+00A0 and U+FEFF. */
const isIdSpace = (c: number): boolean => c <= 0x20 || c === 0xa0 || c === 0xfeff;

/** isAnswerSpace: U+0000-U+0020, U+00A0, U+1680, U+2000-U+200A, U+2028, U+2029, U+202F, U+205F, U+3000, U+FEFF. */
const isAnswerSpace = (c: number): boolean =>
  c <= 0x20 || c === 0xa0 || c === 0x1680 || (c >= 0x2000 && c <= 0x200a) || c === 0x2028 || c === 0x2029 ||
  c === 0x202f || c === 0x205f || c === 0x3000 || c === 0xfeff;

function trimBy(text: string, space: (c: number) => boolean, start = true, end = true): string {
  let a = 0;
  let b = text.length;
  if (start) while (a < b && space(text.charCodeAt(a))) a++;
  if (end) while (b > a && space(text.charCodeAt(b - 1))) b--;
  return text.slice(a, b);
}

/** idTrim (Kotlin). */
export const idTrim = (text: string): string => trimBy(text, isIdSpace);

/** idBlank (Kotlin). */
export function idBlank(text: string): boolean {
  for (let i = 0; i < text.length; i++) if (!isIdSpace(text.charCodeAt(i))) return false;
  return true;
}

/** Kotlin isBlank(): every char is Char.isWhitespace. */
const kotlinBlank = (text: string): boolean => kotlinTrim(text) === "";

/** Kotlin take(n): by UTF-16 code unit, a surrogate pair can be cut as Kotlin cuts it. */
const take = (text: string, n: number): string => (text.length <= n ? text : text.slice(0, n));

/**
 * Java's String.getBytes(UTF_8) writes "?" for a lone surrogate where Node writes U+FFFD: the hashed bytes must
 * be the same on both sides.
 */
const javaUtf8Safe = (text: string): string =>
  text.replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, "?");

/** sha256Hex (Kotlin): lowercase hex of SHA-256 over the UTF-8 bytes. */
const sha256Hex = (text: string): string => sha256(javaUtf8Safe(text));

/** A plain object with exactly these own keys, "__proto__" included. */
function toRecord(map: ReadonlyMap<string, string>): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [k, v] of map) Object.defineProperty(out, k, { value: v, enumerable: true, writable: true, configurable: true });
  return out;
}

const own = (record: Record<string, string> | undefined, key: string): string | undefined =>
  record !== undefined && Object.prototype.hasOwnProperty.call(record, key) ? record[key] : undefined;

/** fold (OnboardingBoardLogic): Kotlin trim, NFD, every Mn unit removed, lowercase() (locale-independent). */
export function fold(text: string): string {
  const nfd = kotlinTrim(text).normalize("NFD");
  let out = "";
  for (let i = 0; i < nfd.length; i++) {
    const unit = nfd[i];
    if (!/^\p{Mn}$/u.test(unit)) out += unit;
  }
  return out.toLowerCase();
}

/** cleanText (OnboardingCodec): Kotlin trim, then 2000 code units. */
export const cleanValue = (text: string): string => take(kotlinTrim(text), ONBOARDING_LIMITS.TEXT);

/** cleanAnswer (OnboardingImportLogic): answer spaces trimmed, cut at 2000 code units, trimmed again at the end. */
export const cleanAnswer = (value: string): string =>
  trimBy(take(trimBy(value, isAnswerSpace), ONBOARDING_LIMITS.TEXT), isAnswerSpace, false, true);

/** cleanName (OnboardingSettingsLogic). */
export const cleanName = (raw: string): string => kotlinTrim(take(kotlinTrim(raw), ONBOARDING_NAME_MAX));

/** cleanErrorCode (OnboardingFormCodec). */
export function cleanErrorCode(raw: string): string {
  let out = "";
  for (const c of raw) if ((c >= "A" && c <= "Z") || (c >= "0" && c <= "9") || c === "_") out += c;
  return take(out, ERROR_CODE_MAX);
}

// ---------------------------------------------------------------- ids (OnboardingResponseIds)

export const responseDocId = (kind: string, sourceId: string, responseId: string): string =>
  "r_" + sha256Hex(`${kind}|${sourceId}|${responseId}`).slice(0, 24);

export const questionFieldId = (key: string): string => "q_" + sha256Hex(key).slice(0, 12);

const TIMESTAMP = /^\d{1,4}[./-]\d{1,2}[./-]\d{1,4}[ T,]+\d{1,2}:\d{2}/;

export const isTimestamp = (text: string): boolean => TIMESTAMP.test(idTrim(text));

export function rowHash(cells: readonly string[]): string {
  const trimmed = cells.map(idTrim);
  while (trimmed.length > 0 && trimmed[trimmed.length - 1] === "") trimmed.pop();
  return sha256Hex(trimmed.join("\u001F"));
}

/** One id per data row, "" for a blank row (see the Kotlin tableResponseIds). */
export const tableResponseIds = (rows: ReadonlyArray<readonly string[]>): string[] => issueIds(rows, () => null);

/**
 * sheetResponseIds (Kotlin). [serials]: column A of each data row read unformatted, as the exact TEXT of the JSON
 * number Google sent (null when the cell is not a number). Never a JavaScript number: the digits must survive.
 */
export function sheetResponseIds(rows: ReadonlyArray<readonly string[]>, serials: ReadonlyArray<string | null | undefined>): string[] {
  return issueIds(rows, (row, r) => {
    const serial = r < serials.length ? serials[r] : null;
    const seconds = typeof serial === "string" ? serialSeconds(serial) : null;
    return seconds !== null && isTimestamp(row[0] ?? "") ? `t${seconds}` : null;
  });
}

const BIG_DECIMAL = /^([+-]?)(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d+))?$/;
const INT_MAX = 2147483647;

/**
 * serialSeconds (Kotlin, BigDecimal): whole seconds of a serial date-time given as decimal text, null when it is not
 * a number in [0, 10^7). Exact: the text is read as unscaled digits and a scale, multiplied by 86400 with BigInt and
 * rounded half up. Grammar of java.math.BigDecimal(String) with ASCII digits, after a Kotlin trim.
 */
function serialSeconds(raw: string): string | null {
  const m = BIG_DECIMAL.exec(kotlinTrim(raw));
  if (m === null) return null;
  const [, sign, int, frac = ""] = m;
  if (int === "" && frac === "") return null;
  const expText = m[4] ?? "0";
  // BigDecimal refuses a scale outside the int range.
  if (expText.replace(/^[+-]?0*/, "").length > 10) return null;
  const scale = frac.length - Number(expText);
  if (scale > INT_MAX || scale < -INT_MAX - 1) return null;
  const unscaled = BigInt(int + frac || "0");
  if (unscaled === 0n) return "0";
  if (sign === "-") return null;
  const digits = unscaled.toString().length;
  // value = unscaled × 10^-scale; at least 10^(digits - 1 - scale).
  if (digits - 1 - scale >= 7) return null;
  if (scale <= 0) {
    // An integer below 10^7 here (digits - scale <= 7).
    const value = unscaled * 10n ** BigInt(-scale);
    return value >= 10_000_000n ? null : (value * 86400n).toString();
  }
  // Too small to reach half a second once multiplied by 86400 (< 10^5): rounds to 0.
  if (scale > digits + 6) return "0";
  const pow = 10n ** BigInt(scale);
  if (unscaled >= 10_000_000n * pow) return null;
  return ((unscaled * 86400n * 2n + pow) / (2n * pow)).toString();
}

function issueIds(rows: ReadonlyArray<readonly string[]>, base: (row: readonly string[], r: number) => string | null): string[] {
  const issued = new Set<string>();
  return rows.map((row, r) => {
    if (row.every(idBlank)) return "";
    const first = idTrim(row[0] ?? "");
    const start = base(row, r) ?? (isTimestamp(first) ? first : null);
    let id: string;
    if (start !== null) {
      let candidate = start;
      let n = 2;
      while (issued.has(candidate)) candidate = `${start}#${n++}`;
      id = candidate;
    } else {
      id = rowHash(row);
    }
    issued.add(id);
    return id;
  });
}

/** tableIsTimestamped (Kotlin). */
export const tableIsTimestamped = (rows: ReadonlyArray<readonly string[]>): boolean =>
  rows.length === 0 || rows.some((row) => isTimestamp(row[0] ?? ""));

// ---------------------------------------------------------------- tables (OnboardingTable)

// Java's \s without UNICODE_CHARACTER_CLASS is ASCII only.
const ISO_TIME = /^(\d{4})-(\d{1,2})-(\d{1,2})[T ](\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?[ \t\n\x0B\f\r]*(Z|[+-]\d{2}(?::?\d{2})?)?$/;
const LOCAL_TIME = /^(\d{1,2})[./-](\d{1,2})[./-](\d{4})[ T,]+(\d{1,2}):(\d{2})(?::(\d{2}))?$/;

/** LocalDateTime.of read as UTC, null where it throws. Date.UTC is not used: it moves years 0 to 99 to the 1900s. */
function utcMillis(y: number, mo: number, d: number, h: number, mi: number, s: number): number | null {
  if (mo < 1 || mo > 12 || h > 23 || mi > 59 || s > 59) return null;
  const leap = y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0);
  const days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][mo - 1];
  if (d < 1 || d > days) return null;
  const date = new Date(0);
  date.setUTCFullYear(y, mo - 1, d);
  date.setUTCHours(h, mi, s, 0);
  return date.getTime();
}

/**
 * parseTimestamp (Kotlin): ISO forms and `d/M/yyyy H:mm[:ss]` with `/`, `.` or `-`, day first, month first only when
 * the second number is above 12. A time written without an offset is read in [zone] (a zone id, see zones.ts; an
 * unknown one is UTC). Null for anything else.
 */
export function parseTimestamp(text: string, zone = "UTC"): number | null {
  const t = idTrim(text);
  const iso = ISO_TIME.exec(t);
  if (iso !== null) {
    const local = utcMillis(+iso[1], +iso[2], +iso[3], +iso[4], +iso[5], +(iso[6] ?? "0"));
    if (local === null) return null;
    const offset = iso[7] ?? "";
    if (offset === "") return localToEpoch(local, zone);
    if (offset === "Z") return local;
    const digits = offset.slice(1).replace(":", "");
    const hours = +digits.slice(0, 2);
    const minutes = digits.length > 2 ? +digits.slice(2) : 0;
    const total = (hours * 3600 + minutes * 60) * (offset[0] === "-" ? -1 : 1);
    // ZoneOffset.ofTotalSeconds: at most 18 hours either way.
    if (Math.abs(total) > 18 * 3600) return null;
    return local - total * 1000;
  }
  const loc = LOCAL_TIME.exec(t);
  if (loc !== null) {
    const first = +loc[1];
    const second = +loc[2];
    const [day, month] = second > 12 ? [second, first] : [first, second];
    const local = utcMillis(+loc[3], month, day, +loc[4], +loc[5], +(loc[6] ?? "0"));
    return local === null ? null : localToEpoch(local, zone);
  }
  return null;
}

const TIMESTAMP_HEADERS: ReadonlySet<string> = new Set([
  "horodateur", "horodatage", "timestamp", "submitted at", "submission date", "marca temporal", "date de soumission",
]);
const WITH_SECONDS = /\d{1,2}:\d{2}:\d{2}/;

const trimmedRow = (row: readonly string[]): string[] => {
  const out = row.map(idTrim);
  while (out.length > 0 && out[out.length - 1] === "") out.pop();
  return out;
};

const sameList = (a: readonly string[], b: readonly string[]): boolean => a.length === b.length && a.every((v, i) => v === b[i]);

/**
 * tableBatch (Kotlin). First row = questions, null without any row. [serials] (Google Sheets only): see
 * sheetResponseIds; null keeps the text rule. [zone]: where times written without a zone are read (Google Sheets:
 * the spreadsheet's, sheetZone). Every cell must be a string. The batch also carries `rows`, the id of every data
 * row, for responsesAfterCursor and cursorAfter.
 */
export function tableBatch(
  kind: OnboardingSourceKind,
  sourceId: string,
  title: string,
  rows: ReadonlyArray<readonly string[]>,
  serials: ReadonlyArray<string | null | undefined> | null = null,
  zone = "UTC",
): ImportBatch | null {
  if (rows.length === 0) return null;
  const header = rows[0];
  const data = rows.slice(1);
  const timestamped = tableIsTimestamped(data);
  const firstIsTime = (data.length > 0 && timestamped) || (header.length > 0 && TIMESTAMP_HEADERS.has(fold(idTrim(header[0]))));
  const skip = firstIsTime ? 1 : 0;

  const header2 = trimmedRow(header);
  const usable = data.map((row) => (header2.length > 0 && sameList(trimmedRow(row), header2) ? [] : row));

  const used = new Set<string>();
  const columns: Array<[number, string]> = [];
  for (let index = skip; index < header.length; index++) {
    if (columns.length >= ONBOARDING_LIMITS.FIELDS) break;
    const trimmed = idTrim(header[index]);
    if (trimmed === "" && usable.every((row) => idBlank(row[index] ?? ""))) continue;
    const base = trimmed === "" ? `col_${index + 1}` : trimmed;
    let key = base;
    let n = 2;
    while (used.has(key)) key = `${base} (${n++})`;
    used.add(key);
    columns.push([index, key]);
  }

  const ids = serials !== null ? sheetResponseIds(usable, serials) : responseIds(kind, usable);
  const responses: RawResponse[] = [];
  usable.forEach((row, r) => {
    const id = ids[r];
    if (id === "") return;
    const answers: Array<[string, string]> = [];
    for (const [index, key] of columns) {
      const cell = row[index];
      if (cell !== undefined && !idBlank(cell)) answers.push([key, cell]);
    }
    responses.push({ responseId: id, receivedAt: (row.length > 0 ? parseTimestamp(row[0], zone) : null) ?? 0, answers });
  });
  return {
    kind,
    sourceId,
    title,
    questions: columns.map(([, key]) => ({ key, label: take(key, ONBOARDING_LIMITS.QUESTION_LABEL) })),
    responses,
    cursor: `${data.length}:${ids.length > 0 ? ids[ids.length - 1] : ""}`,
    timestamped,
    rows: ids,
  };
}

function responseIds(kind: OnboardingSourceKind, rows: ReadonlyArray<readonly string[]>): string[] {
  if (kind !== "CSV") return tableResponseIds(rows);
  const minute = rows.map((row) => {
    const first = idTrim(row[0] ?? "");
    return row.some((c) => !idBlank(c)) && isTimestamp(first) && !WITH_SECONDS.test(first);
  });
  const others = tableResponseIds(rows.filter((_, i) => !minute[i]));
  let next = 0;
  return rows.map((row, i) => (minute[i] ? rowHash(row) : others[next++]));
}

// ---------------------------------------------------------------- cursor (server only, plan decision 5)

/** The data row of each response of a table batch, null when the batch does not carry its rows. */
function responseRows(batch: ImportBatch): Map<RawResponse, number> | null {
  const rows = batch.rows;
  if (rows === undefined) return null;
  const out = new Map<RawResponse, number>();
  let k = 0;
  rows.forEach((id, r) => {
    if (id !== "" && k < batch.responses.length) out.set(batch.responses[k++], r);
  });
  return k === batch.responses.length && rows.filter((id) => id !== "").length === k ? out : null;
}

const TABLE_CURSOR = /^(\d{1,9}):/;

/**
 * Sheets: only the rows after the cursor when the row it names is still in place (`{n}:{id}` and data row n holds
 * that id); everything otherwise. Other kinds: every response (Forms are filtered by the reader's query).
 */
export function responsesAfterCursor(batch: ImportBatch, cursor: string): RawResponse[] {
  const all = [...batch.responses];
  if (batch.kind !== "GOOGLE_SHEETS") return all;
  const rows = responseRows(batch);
  const m = TABLE_CURSOR.exec(cursor);
  if (rows === null || m === null) return all;
  const count = Number(m[1]);
  const id = cursor.slice(m[0].length);
  if (count < 1 || count > batch.rows!.length || batch.rows![count - 1] !== id) return all;
  return all.filter((r) => (rows.get(r) ?? -1) >= count);
}

/**
 * The cursor to store once [processed] (responses of [batch], the same objects) are all written. Sheets: the batch
 * cursor when nothing after them is left, else `{row}:{id}` of the last processed row. Forms: the batch cursor when
 * every response was processed, else the latest `receivedAt` processed, never below [previous]. Otherwise, or with
 * nothing processed: [previous].
 */
export function cursorAfter(batch: ImportBatch, processed: readonly RawResponse[], previous: string): string {
  if (processed.length === 0) return previous;
  const done = new Set(processed);
  if (batch.kind === "GOOGLE_SHEETS") {
    const rows = responseRows(batch);
    if (rows === null) return previous;
    let last = -1;
    for (const r of processed) last = Math.max(last, rows.get(r) ?? -1);
    if (last < 0) return previous;
    // Nothing after the last processed row: the batch cursor, which also covers the blank rows after it.
    if (batch.responses.every((r) => (rows.get(r) ?? -1) <= last)) return batch.cursor;
    return `${last + 1}:${batch.rows![last]}`;
  }
  if (batch.kind === "GOOGLE_FORMS") {
    if (batch.responses.every((r) => done.has(r))) return batch.cursor;
    let latest = /^\d+$/.test(previous) ? Number(previous) : 0;
    // A loop, not Math.max(...list): a spread of a long list can overflow the stack.
    for (const r of processed) if (r.receivedAt > latest) latest = r.receivedAt;
    return latest > 0 ? String(latest) : previous;
  }
  return previous;
}

// ---------------------------------------------------------------- recognition (OnboardingQuestions)

function foldLabel(label: string): string {
  let out = "";
  for (const unit of fold(label).split("")) out += /^[\p{L}\p{Nd}\p{Mc}]$/u.test(unit) ? unit : " ";
  return out.split(" ").filter((w) => w !== "").join(" ");
}

const isLetter = (unit: string): boolean => /^\p{L}$/u.test(unit);

const K = {
  EMAIL: ["email", "e mail", "mail", "courriel", "adresse electronique", "correo", "邮箱", "郵箱", "电子邮件", "電子郵件", "ईमेल"],
  PHONE: [
    "telephone", "tel", "phone", "natel", "numero de portable", "numero de mobile", "telefono", "movil",
    "celular", "电话", "電話", "手机", "手機", "फोन", "फ़ोन",
  ],
  PHONE_LOOSE: ["mobile", "portable"],
  BIRTH: [
    "date de naissance", "ne e le", "ne le", "nee le", "birthdate", "birthday", "dob", "date of birth", "anniversaire",
    "nacimiento", "生日", "出生", "जन्म",
  ],
  BIRTH_BARE: ["naissance", "birth"],
  AGE: ["age", "edad", "年龄", "年齡", "उम्र", "आयु"],
  GENDER: ["sexe", "sex", "gender", "genero", "sexo", "性别", "性別", "लिंग"],
  FULL: ["nom complet", "full name", "your name", "nom et prenom", "prenom et nom", "nombre completo", "姓名", "नाम"],
  FULL_EXACT: ["name"],
  FIRST: ["prenom", "first name", "firstname", "given name", "名字"],
  FIRST_EXACT: ["nombre", "名"],
  LAST: ["nom de famille", "nom d usage", "last name", "lastname", "surname", "family name", "apellido", "apellidos", "姓氏"],
  LAST_EXACT: ["姓"],
  BLOCK: [
    "contact d urgence", "urgence", "emergency", "parent", "parents", "tuteur", "tuteurs", "representant", "newsletter",
    "application", "parrain", "marraine", "referent", "referrer", "proche", "proches", "ami", "amie", "amis", "amies",
    "conjoint", "conjointe", "partenaire", "enfant", "enfants", "friend", "friends", "sponsor", "guardian",
  ],
  OPENERS: [
    "acceptes tu", "acceptez vous", "souhaites tu", "souhaitez vous", "veux tu", "voulez vous", "do you", "would you",
    "can we", "as tu", "avez vous", "peut on",
  ],
  BY: new Set(["par", "by", "via"]),
  GENRE_PREFIX: new Set(["ton", "votre", "quel", "est", "mon"]),
  NAME_PREFIX: new Set(["ton", "votre", "mon"]),
  ARTICLES: new Set(["le", "la", "l", "les", "un", "une", "ton", "ta", "tes", "votre", "vos", "mon", "ma", "mes", "your", "my", "the", "a"]),
  GUARD: new Set(["de", "du", "d", "des", "of", "for"]),
} as const;

const PARENTHESES = /\([^)]*\)/g;
const isLatinKeyword = (folded: string): boolean => /^[a-z0-9 ]*$/.test(folded);
const NO_END = [-1];

class Label {
  readonly folded: string;
  readonly words: string[];
  readonly tooLong: boolean;

  constructor(raw: string) {
    this.folded = foldLabel(raw);
    this.words = this.folded === "" ? [] : this.folded.split(" ");
    this.tooLong =
      this.folded.split("").every((c) => !isLetter(c) || c.charCodeAt(0) < 0x250) &&
      foldLabel(raw.replace(PARENTHESES, " ")).split(" ").filter((w) => w.split("").filter(isLetter).length >= 2).length > 6;
  }

  has(keyword: string): boolean { return this.ends([keyword]) !== null; }
  hasAny(keywords: readonly string[]): boolean { return this.ends(keywords) !== null; }
  isExactly(keywords: readonly string[]): boolean { return keywords.some((k) => this.folded === foldLabel(k)); }

  ends(keywords: readonly string[], notAfter: ReadonlySet<string> = new Set()): number[] | null {
    const out: number[] = [];
    for (const raw of keywords) {
      const k = foldLabel(raw);
      if (k === "") continue;
      if (isLatinKeyword(k)) {
        const kw = k.split(" ");
        for (let i = 0; i <= this.words.length - kw.length; i++) {
          if (!kw.every((w, j) => this.words[i + j] === w)) continue;
          let start = i;
          if (k === "mail" && start > 0 && this.words[start - 1] === "e") start--;
          if (start > 0 && notAfter.has(this.words[start - 1])) continue;
          out.push(i + kw.length);
        }
      } else if (this.folded.includes(k)) {
        out.push(-1);
      }
    }
    return out.length === 0 ? null : out;
  }

  stands(ends: readonly number[]): boolean {
    return ends.some((e) => e < 0 || !(e + 1 < this.words.length && K.GUARD.has(this.words[e])));
  }
}

function matchTarget(l: Label): [OnboardingTarget, number[]] | null {
  const opener = K.OPENERS.some((o) => l.folded.startsWith(o));
  if (!opener) {
    const email = l.ends(K.EMAIL, K.BY);
    if (email !== null) return ["EMAIL", email];
    const phone = l.ends(K.PHONE, K.BY);
    if (phone !== null) return ["PHONE", phone];
    if (l.words.length <= 3 && !l.has("ordinateur") && !l.folded.startsWith("es tu") && !l.folded.startsWith("etes vous")) {
      const loose = l.ends(K.PHONE_LOOSE, K.BY);
      if (loose !== null) return ["PHONE", loose];
    }
  }
  const birth = l.ends(K.BIRTH);
  if (birth !== null) return ["BIRTH_DATE", birth];
  if (l.hasAny(K.BIRTH_BARE) && l.words.every((w) => (K.BIRTH_BARE as readonly string[]).includes(w) || K.ARTICLES.has(w))) return ["BIRTH_DATE", NO_END];
  const age = l.ends(K.AGE);
  if (age !== null) return ["AGE", age];
  const gender = l.ends(K.GENDER);
  if (gender !== null) return ["GENDER", gender];
  if (l.words[l.words.length - 1] === "genre" && l.words.slice(0, -1).every((w) => K.GENRE_PREFIX.has(w))) return ["GENDER", NO_END];
  const full =
    (l.has("prenom") ? l.ends(["nom"]) : null) ??
    (l.has("nombre") ? l.ends(["apellido", "apellidos"]) : null) ??
    l.ends(K.FULL) ??
    (l.isExactly(K.FULL_EXACT) ? NO_END : null);
  if (full !== null) return ["FULL_NAME", full];
  const first = l.ends(K.FIRST) ?? (l.isExactly(K.FIRST_EXACT) ? NO_END : null);
  if (first !== null) return ["FIRST_NAME", first];
  if (l.words[l.words.length - 1] === "nom" && l.words.slice(0, -1).every((w) => K.NAME_PREFIX.has(w))) return ["LAST_NAME", NO_END];
  const last = l.ends(K.LAST) ?? (l.isExactly(K.LAST_EXACT) ? NO_END : null);
  if (last !== null) return ["LAST_NAME", last];
  return null;
}

/** recogniseTarget (Kotlin): the field target a question label stands for, CUSTOM when nothing matches. */
export function recogniseTarget(label: string): OnboardingTarget {
  const l = new Label(label);
  if (l.folded === "" || l.tooLong || l.hasAny(K.BLOCK)) return "CUSTOM";
  const match = matchTarget(l);
  if (match === null) return "CUSTOM";
  return l.stands(match[1]) ? match[0] : "CUSTOM";
}

/**
 * fieldsForSource (Kotlin): [current] adapted to [questions]; [detachMissing] frees the fields of a question that is gone.
 * [adopt] false (server only, the reception link): a new question never takes over an existing unlinked field (adoption
 * happens only when a form is linked, on a device); it gets its own `q_` field, with its recognised target only when no
 * field has that target yet, so targets stay unique.
 */
export function fieldsForSource(
  current: readonly FieldDoc[],
  questions: readonly OnboardingQuestion[],
  detachMissing: boolean,
  adopt = true,
): FieldDoc[] {
  const keys = new Set<string>();
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key !== "") keys.add(key);
  }
  const fields = current.map((f) => ({ ...f }));
  // Detach first, so a field of the old form is free to be adopted by a question of the new one.
  if (detachMissing) {
    fields.forEach((f, i) => {
      if (!idBlank(f.sourceKey) && !keys.has(idTrim(f.sourceKey))) fields[i] = { ...f, sourceKey: "" };
    });
  }
  const handled = new Set<string>();
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key === "" || handled.has(key)) continue;
    handled.add(key);
    if (fields.some((f) => idTrim(f.sourceKey) === key)) continue;
    const id = questionFieldId(key);
    const back = fields.findIndex((f) => f.id === id);
    if (back >= 0) {
      fields[back] = { ...fields[back], sourceKey: key };
      continue;
    }
    const label = kotlinTrim(q.label);
    const target = recogniseTarget(label);
    const recognised = target !== "CUSTOM" && !fields.some((f) => f.target === target && (!adopt || !idBlank(f.sourceKey)));
    if (recognised && adopt) {
      const free = fields.findIndex((f) => f.target === target && idBlank(f.sourceKey));
      if (free >= 0) {
        fields[free] = { ...fields[free], sourceKey: key };
        continue;
      }
    }
    if (fields.length >= ONBOARDING_LIMITS.FIELDS) continue;
    const name = cleanName(label);
    fields.push({
      id,
      label: name === "" ? cleanName(key) : name,
      target: recognised ? target : "CUSTOM",
      primary: recognised,
      active: true,
      sourceKey: key,
    });
  }
  return fields;
}

/**
 * visibleText (Kotlin): [text] without control characters (NUL, line breaks), bidi controls, U+200B and U+FEFF, so a
 * label shown in the settings cannot reorder or hide text. ZWJ and ZWNJ stay (Hindi, Persian, emoji), as do the other
 * format characters. Answers keep their text.
 */
export const visibleText = (text: string): string => text.replace(/[\p{Cc}\u061C\u200B\u200E\u200F\u202A-\u202E\u2066-\u2069\uFEFF]/gu, "");

/**
 * questionsWithNew (Kotlin): [current] followed by the questions of [incoming] whose key it does not have yet, in their
 * order, keys trimmed, up to 60 questions; null when there is none to add. A known question keeps its label.
 */
export function questionsWithNew(
  current: readonly OnboardingQuestion[],
  incoming: readonly OnboardingQuestion[],
): OnboardingQuestion[] | null {
  const known = new Set(current.map((q) => idTrim(q.key)));
  const added: OnboardingQuestion[] = [];
  for (const q of incoming) {
    if (current.length + added.length >= ONBOARDING_LIMITS.FIELDS) break;
    const key = idTrim(q.key);
    if (key === "" || known.has(key)) continue;
    known.add(key);
    added.push({ key, label: q.label });
  }
  return added.length === 0 ? null : [...current, ...added];
}

// ---------------------------------------------------------------- cards (OnboardingImportLogic, OnboardingCodec)

/**
 * answersToFields (Kotlin). The field of a key is [keyToField], else the field with that source key, else the
 * question's own field id (an answer without a field yet is kept). An inactive field receives nothing.
 */
export function answersToFields(
  answers: ReadonlyArray<readonly [string, string]>,
  fields: readonly Pick<FieldDoc, "id" | "active" | "sourceKey">[],
  keyToField: Record<string, string> = {},
): Record<string, string> {
  return toRecord(answerMap(answers, fields, keyToField));
}

function answerMap(
  answers: ReadonlyArray<readonly [string, string]>,
  fields: readonly Pick<FieldDoc, "id" | "active" | "sourceKey">[],
  keyToField: Record<string, string>,
): Map<string, string> {
  const inactive = new Set(fields.filter((f) => !f.active).map((f) => f.id));
  const result = new Map<string, string>();
  for (const [rawKey, rawValue] of answers) {
    const key = idTrim(rawKey);
    if (key === "") continue;
    const value = cleanAnswer(rawValue);
    if (value === "") continue;
    const fieldId = own(keyToField, key) ?? fields.find((f) => idTrim(f.sourceKey) === key)?.id ?? questionFieldId(key);
    if (inactive.has(fieldId)) continue;
    const previous = result.get(fieldId);
    if (previous !== undefined) result.set(fieldId, cleanAnswer(`${previous}, ${value}`));
    else if (result.size < MAX_VALUES) result.set(fieldId, value);
  }
  return result;
}

/** importOrder (Kotlin, plan decision 6). The server passes no column minimum. */
export const importOrder = (now: number, index: number, columnMin: number | null = null): number =>
  Math.min(-now / 1000, (columnMin ?? Infinity) - 1) - index * 0.001;

/**
 * personToMap(importedPerson(…)) (Kotlin): the new card of [response]. [index]: how many cards this run created
 * before it.
 */
export function personDoc(
  batch: ImportBatch,
  response: RawResponse,
  fields: readonly Pick<FieldDoc, "id" | "active" | "sourceKey">[],
  arrivalColumnId: string,
  index: number,
  now: number,
  columnMin: number | null = null,
): Record<string, unknown> {
  const cleaned = new Map<string, string>();
  for (const [k, v] of answerMap(response.answers, fields, batch.keyToField ?? {})) cleaned.set(k, cleanValue(v));
  return {
    schema: SCHEMA,
    lastModified: now,
    status: "ACTIVE",
    columnId: arrivalColumnId,
    order: importOrder(now, index, columnMin),
    seen: false,
    createdAt: now,
    archivedAt: 0,
    source: { kind: batch.kind, responseId: response.responseId, receivedAt: response.receivedAt === 0 ? now : response.receivedAt },
    fields: toRecord(cleaned),
    edited: {},
    checks: {},
    note: "",
  };
}

// ---------------------------------------------------------------- stored documents (OnboardingCodec, OnboardingFormCodec)

const asString = (v: unknown): string => (typeof v === "string" ? v : "");
const asLong = (v: unknown): number => millisOf(v) ?? 0;
const asRecord = (v: unknown): Data | null => (v !== null && typeof v === "object" && !Array.isArray(v) ? (v as Data) : null);
const asList = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);
const schemaOk = (map: Data): boolean => map.schema !== null && map.schema !== undefined && asLong(map.schema) === SCHEMA;

/** cleanQuestionList (Kotlin). */
function cleanQuestionList(questions: readonly OnboardingQuestion[]): OnboardingQuestion[] {
  const seen = new Set<string>();
  const out: OnboardingQuestion[] = [];
  for (const q of questions) {
    const key = idTrim(q.key);
    if (key === "" || seen.has(key)) continue;
    seen.add(key);
    out.push({ key, label: take(kotlinTrim(q.label), ONBOARDING_LIMITS.QUESTION_LABEL) });
  }
  return out.slice(0, ONBOARDING_LIMITS.FIELDS);
}

/** formSourceFromMap (Kotlin): `onboardingConfig/source`, null when absent, of another schema or not a form. */
export function formSourceFromMap(map: Data | undefined | null): FormSource | null {
  if (!map || !schemaOk(map)) return null;
  const kind = typeof map.kind === "string" && KINDS.has(map.kind) ? (map.kind as OnboardingSourceKind) : null;
  if (kind === null || kind === "MANUAL" || kind === "CSV") return null;
  const sourceId = asString(map.sourceId);
  if (kotlinBlank(sourceId)) return null;
  const questions = asList(map.questions).flatMap((item) => {
    const m = asRecord(item);
    return m === null ? [] : [{ key: asString(m.key), label: asString(m.label) }];
  });
  return {
    kind,
    sourceId,
    title: asString(map.title),
    questions: cleanQuestionList(questions),
    timestamped: typeof map.timestamped === "boolean" ? map.timestamped : true,
  };
}

/** intakeFromMap (Kotlin). */
export function intakeFromMap(map: Data | undefined | null): Intake | null {
  if (!map || !schemaOk(map)) return null;
  return {
    cursor: asString(map.cursor),
    lastCheckAt: asLong(map.lastCheckAt),
    lastCheckBy: map.lastCheckBy === "SERVER" ? "SERVER" : "DEVICE",
    lastCheckCount: Math.min(Math.max(asLong(map.lastCheckCount), 0), INT_MAX),
    lastErrorCode: cleanErrorCode(asString(map.lastErrorCode)),
    sourceKey: asString(map.sourceKey),
  };
}

/** onboardingSourceKey(kind, sourceId) (Kotlin): `{kind}|{sourceId}`. */
export const onboardingSourceKey = (kind: string, sourceId: string): string => `${kind}|${sourceId}`;

/** onboardingSourceKey(source) (Kotlin): "" when no form is linked. */
export const sourceKeyOf = (source: Pick<FormSource, "kind" | "sourceId"> | null): string =>
  source === null ? "" : onboardingSourceKey(source.kind, source.sourceId);

/** usableCursor (Kotlin): the stored cursor only when it belongs to the linked form. */
export function usableCursor(intake: Intake | null, source: FormSource | null): string {
  if (intake === null || source === null) return "";
  return intake.sourceKey === sourceKeyOf(source) ? intake.cursor : "";
}

/** fieldsFromMap (Kotlin): null when the document is of another schema (the app then refuses to replace it). */
export function fieldsFromMap(map: Data | undefined | null): FieldDoc[] | null {
  if (!map || !schemaOk(map)) return null;
  const targets = new Set<string>();
  const ids = new Set<string>();
  const out: FieldDoc[] = [];
  for (const item of asList(map.fields)) {
    const m = asRecord(item);
    if (m === null) continue;
    const id = asString(m.id);
    if (kotlinBlank(id) || ids.has(id)) continue;
    ids.add(id);
    let target = (typeof m.target === "string" && TARGETS.has(m.target) ? m.target : "CUSTOM") as OnboardingTarget;
    if (target !== "CUSTOM") {
      if (targets.has(target)) target = "CUSTOM";
      else targets.add(target);
    }
    out.push({
      id,
      label: asString(m.label),
      target,
      primary: typeof m.primary === "boolean" ? m.primary : false,
      active: typeof m.active === "boolean" ? m.active : true,
      sourceKey: asString(m.sourceKey),
    });
  }
  return out.slice(0, ONBOARDING_LIMITS.FIELDS);
}

/** fieldsToMap (Kotlin): the shape the app decodes. */
export const fieldsToMap = (fields: readonly FieldDoc[], now: number): Data => ({
  schema: SCHEMA,
  lastModified: now,
  fields: fields.slice(0, ONBOARDING_LIMITS.FIELDS).map((f) => ({
    id: f.id, label: f.label, target: f.target, primary: f.primary, active: f.active, sourceKey: f.sourceKey,
  })),
});

/** The arrival column of boardFromMap (Kotlin): null without a readable board with columns. */
function arrivalColumnOf(map: Data | undefined | null): string | null {
  if (!map || !schemaOk(map)) return null;
  const seen = new Set<string>();
  const columns: string[] = [];
  for (const item of asList(map.columns)) {
    const m = asRecord(item);
    if (m === null) continue;
    const id = asString(m.id);
    if (kotlinBlank(id) || seen.has(id)) continue;
    seen.add(id);
    columns.push(id);
  }
  const kept = columns.slice(0, COLUMNS_MAX);
  if (kept.length === 0) return null;
  const arrival = asString(map.arrivalColumnId);
  return kept.includes(arrival) ? arrival : kept[0];
}

// ---------------------------------------------------------------- intake (decided in Task 7's review)

/**
 * The server's rule: failures about the content of the linked form. Every reader gets them, so the server shares
 * them through the intake (serverFailureRoute, onboardingCheck.ts); its own access problems go to its note.
 */
export const SERVER_SHARED_FAILURES: ReadonlySet<string> = new Set(["NO_TAB", "BAD_ADDRESS", "PUBLISHED_LINK", "BAD_SHAPE", "TOO_BIG"]);

/**
 * The device's rule, mirrored from the app (isDeviceSharedFailure, OnboardingCheck.kt) for the tests that keep both in
 * step; the server never applies it. A device also shares NOT_FOUND and API_DISABLED (the form is gone, or the
 * association's project lacks the API: every device gets them); not NO_ACCESS, which depends on its Google account.
 */
export const isDeviceSharedFailure = (code: string): boolean =>
  SERVER_SHARED_FAILURES.has(code) || code === "NOT_FOUND" || code === "API_DISABLED";

/**
 * What the server stores in `onboardingConfig/intake` (merge) after a failed read: null when the failure is not one
 * of [SERVER_SHARED_FAILURES]: nothing is stored then. The cursor is never touched.
 */
export function intakeAfterFailure(code: string, now: number): Data | null {
  if (!SERVER_SHARED_FAILURES.has(code)) return null;
  return { schema: SCHEMA, lastModified: now, lastCheckAt: now, lastCheckBy: "SERVER", lastCheckCount: 0, lastErrorCode: cleanErrorCode(code) };
}

/**
 * What a run stores in `onboardingConfig/intake` (merge) after importResponses, as importBatch: null when a card
 * could not be written or the batch was dropped (NO_BOARD, NOT_LINKED): the next run reads the same responses again.
 * A run that found nothing new is written, with `lastCheckCount = 0`, so the board shows when the form was last
 * checked. [cursor] null (the reception link): neither the cursor nor its source key is written.
 */
export function intakeAfterImport(batch: ImportBatch, outcome: ImportOutcome, cursor: string | null, now: number): Data | null {
  if (outcome.failed > 0 || outcome.code !== "") return null;
  const data: Data = { schema: SCHEMA, lastModified: now, lastCheckAt: now, lastCheckBy: "SERVER", lastCheckCount: outcome.created, lastErrorCode: "" };
  if (cursor !== null) {
    data.cursor = cursor;
    data.sourceKey = onboardingSourceKey(batch.kind, batch.sourceId);
  }
  return data;
}

const configPath = (orgId: string, doc: string): string => `orgs/${orgId}/onboardingConfig/${doc}`;

/**
 * Merges [data] into `onboardingConfig/intake` in one transaction with a read of the source, only while the form of
 * [sourceKey] is still the linked one. False, and nothing written, otherwise.
 */
export async function recordIntake(db: Firestore, orgId: string, sourceKey: string, data: Data): Promise<boolean> {
  const sourceRef = db.doc(configPath(orgId, "source"));
  const intakeRef = db.doc(configPath(orgId, "intake"));
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(sourceRef);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKeyOf(source) !== sourceKey || sourceKey === "") return false;
    tx.set(intakeRef, data, { merge: true });
    return true;
  });
}

/**
 * Appends to the form of [sourceKey] the questions of [questions] it does not list yet (questionsWithNew: a question
 * added to the form after it was linked), in one transaction with a read of the source, so nothing is written once
 * another form is linked. Known questions keep their label. The number of questions added.
 */
export async function appendSourceQuestions(
  db: Firestore,
  orgId: string,
  sourceKey: string,
  questions: readonly OnboardingQuestion[],
  now: number,
): Promise<number> {
  const ref = db.doc(configPath(orgId, "source"));
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const source = snap.exists ? formSourceFromMap(snap.data()) : null;
    if (sourceKey === "" || source === null || sourceKeyOf(source) !== sourceKey) return 0;
    const merged = questionsWithNew(source.questions, questions);
    if (merged === null) return 0;
    const stored = cleanQuestionList(merged);
    tx.set(ref, { questions: stored.map((q) => ({ key: q.key, label: q.label })), lastModified: now }, { merge: true });
    return stored.length - source.questions.length;
  });
}

/**
 * Whether [syncFields] (no adoption) would change the stored fields for [questions]: one plain read, no transaction.
 * False without a readable fields document (syncFields would not write either).
 */
export async function fieldsLackQuestions(db: Firestore, orgId: string, questions: readonly OnboardingQuestion[]): Promise<boolean> {
  const snap = await db.doc(configPath(orgId, "fields")).get();
  if (!snap.exists) return false;
  const current = fieldsFromMap(snap.data());
  if (current === null) return false;
  return JSON.stringify(fieldsForSource(current, questions, false, false)) !== JSON.stringify(current);
}

/**
 * fieldsForSource applied to the stored `onboardingConfig/fields` in one transaction (the app's switch mutex),
 * saved whole (no merge) in the app's shape only when it changed. Never written when the document is absent (only
 * the app knows the default fields' names) or unreadable (the app locks it). [adopt]: see fieldsForSource.
 * [sourceKey]: when given, the linked form is read in the same transaction and nothing is written (NOT_LINKED) unless
 * it is still that form.
 */
export async function syncFields(
  db: Firestore,
  orgId: string,
  questions: readonly OnboardingQuestion[],
  detachMissing: boolean,
  now: number,
  adopt = true,
  sourceKey: string | null = null,
): Promise<"SAVED" | "UNCHANGED" | "NO_FIELDS" | "LOCKED" | "NOT_LINKED"> {
  const ref = db.doc(configPath(orgId, "fields"));
  const sourceRef = db.doc(configPath(orgId, "source"));
  return db.runTransaction(async (tx) => {
    if (sourceKey !== null) {
      const source = await tx.get(sourceRef);
      if (sourceKey === "" || sourceKeyOf(source.exists ? formSourceFromMap(source.data()) : null) !== sourceKey) return "NOT_LINKED";
    }
    const snap = await tx.get(ref);
    if (!snap.exists) return "NO_FIELDS";
    const current = fieldsFromMap(snap.data());
    if (current === null) return "LOCKED";
    const next = fieldsForSource(current, questions, detachMissing, adopt);
    if (JSON.stringify(next) === JSON.stringify(current)) return "UNCHANGED";
    tx.set(ref, fieldsToMap(next, now));
    return "SAVED";
  });
}

// ---------------------------------------------------------------- import (OnboardingService.importBatch)

/** [code]: "", NO_BOARD (no readable board) or NOT_LINKED (the batch is not the linked form): nothing written then. */
export interface ImportOutcome { created: number; existing: number; failed: number; code: string }

/**
 * The source is read again every this many responses, so a form replaced during a long run stops it. Between two
 * reads up to 19 cards of a form unlinked mid-run can still land; they carry that form's ids and stay apart.
 */
const SOURCE_RECHECK = 20;

function errorCode(e: unknown): string {
  const code = (e as { code?: unknown } | null)?.code;
  if (typeof code === "number" || typeof code === "string") return String(code);
  return (e as { name?: unknown } | null)?.name === undefined ? "unknown" : String((e as { name: unknown }).name);
}

const alreadyExists = (e: unknown): boolean => {
  const code = (e as { code?: unknown } | null)?.code;
  return code === 6 || code === "6" || code === "already-exists" || code === "ALREADY_EXISTS";
};

/**
 * Turns [responses] (of [batch]) into cards, oldest first, each with `create()` under its deterministic id, so a
 * device and the server importing one response at once make one card and nothing is ever overwritten (a deleted
 * card's tombstone stays). Never reads a card. Nothing is written without a board, or for a batch of a form that is
 * not the linked one. A refused card is counted in `failed` and logged with its id and error code only.
 */
export async function importResponses(
  db: Firestore,
  orgId: string,
  batch: ImportBatch,
  responses: readonly RawResponse[],
  now: number,
): Promise<ImportOutcome> {
  const outcome: ImportOutcome = { created: 0, existing: 0, failed: 0, code: "" };
  const key = onboardingSourceKey(batch.kind, batch.sourceId);
  const sourceRef = db.doc(configPath(orgId, "source"));
  const linked = async (): Promise<boolean> => {
    const snap = await sourceRef.get();
    return sourceKeyOf(snap.exists ? formSourceFromMap(snap.data()) : null) === key;
  };
  if (!LINKABLE.has(batch.kind) || !(await linked())) return { ...outcome, code: "NOT_LINKED" };
  const [boardSnap, fieldsSnap] = await Promise.all([db.doc(configPath(orgId, "board")).get(), db.doc(configPath(orgId, "fields")).get()]);
  const arrival = boardSnap.exists ? arrivalColumnOf(boardSnap.data()) : null;
  if (arrival === null) return { ...outcome, code: "NO_BOARD" };
  // Absent or unreadable: the app shows its default fields, whose source keys are blank: the same answers.
  const fields = (fieldsSnap.exists ? fieldsFromMap(fieldsSnap.data()) : null) ?? [];

  const ordered = responses.map((r, i) => [r, i] as const).sort((a, b) => a[0].receivedAt - b[0].receivedAt || a[1] - b[1]).map(([r]) => r);
  const handled = new Set<string>();
  let tried = 0;
  for (const response of ordered) {
    const id = responseDocId(batch.kind, batch.sourceId, response.responseId);
    if (handled.has(id)) {
      outcome.existing++;
      continue;
    }
    handled.add(id);
    if (tried > 0 && tried % SOURCE_RECHECK === 0 && !(await linked())) return { ...outcome, code: "NOT_LINKED" };
    tried++;
    try {
      await db.doc(`orgs/${orgId}/onboardingPeople/${id}`).create(personDoc(batch, response, fields, arrival, outcome.created, now));
      outcome.created++;
    } catch (e) {
      if (alreadyExists(e)) {
        outcome.existing++;
      } else {
        outcome.failed++;
        logger.warn("onboarding card not created", { orgId, cardId: id, code: errorCode(e) });
      }
    }
  }
  return outcome;
}
