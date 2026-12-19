// The scheduled check of the Intégration space (onboardingCheck in index.ts): for every organisation with the space
// on, it says the server is there (`onboardingConfig/server`), removes the archives older than the organisation's
// retention and, when `onboarding_server_check` is on, reads the linked Google Form or Google Sheet with the
// functions' own Google identity and imports the new responses through the import core (onboarding.ts).
//
// Google tokens come from the metadata server with `?scopes=`; when Google answers that the scope is insufficient,
// from a JWT the runtime account signs for itself through IAM Credentials (plan decision 8). The mode that worked is
// kept for the life of the instance. Logs carry ids, counts and codes only.
import type { Firestore } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { boolOf, institutionSetting, millisOf } from "./common";
import {
  appendSourceQuestions, cursorAfter, fieldsLackQuestions, formSourceFromMap, importResponses, intakeAfterFailure, intakeAfterImport,
  intakeFromMap, onboardingSourceKey, questionsWithNew, SERVER_SHARED_FAILURES, recordIntake, responsesAfterCursor, sourceKeyOf, syncFields,
  usableCursor, visibleText, type ImportOutcome,
} from "./onboarding";
import { HOOK_PROBE_PATH } from "./onboardingHook";
import { STATUS_DEADLINE, STATUS_TOO_BIG, googleErrorCode, readForm, readSheet, type ReadOutcome, type TextReply } from "./onboardingReaders";
import { kotlinTrim } from "./validate";

export interface GoogleDeps {
  fetch: typeof fetch;
  /** Milliseconds since the epoch. */
  now: () => number;
  /** Per Google call, GOOGLE_TIMEOUT_MS when absent. */
  timeoutMs?: number;
  /** No Google call is started at or after this time (the run's hard stop); such a call is status -3, `DEADLINE`. */
  stopAt?: number;
  /** The site's probe address for the reception link (hookProbeUrl), probed once per run; absent or null: not probed. */
  hookUrl?: string | null;
}

export const ONBOARDING_SCOPES: { sheets: string[]; forms: string[] } = {
  sheets: ["https://www.googleapis.com/auth/spreadsheets.readonly"],
  forms: ["https://www.googleapis.com/auth/forms.body.readonly", "https://www.googleapis.com/auth/forms.responses.readonly"],
};

const METADATA = "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const LIFETIME_SECONDS = 3600;
const REFRESH_MARGIN_MS = 60_000;
/** Each Google call fails within this (the app's reader uses the same). */
export const GOOGLE_TIMEOUT_MS = 15_000;
/** ONBOARDING_HTTP_MAX_BYTES: a larger reply is dropped, `TOO_BIG`. */
export const GOOGLE_MAX_BYTES = 20 * 1024 * 1024;
const GOOGLE_HOSTS = ["https://sheets.googleapis.com/", "https://forms.googleapis.com/"];

/** A token failure. [code] (`TOKEN_METADATA_{status}`, `TOKEN_SIGN_{status}`, `TOKEN_EXCHANGE_{status}`) is also the message. */
export class OnboardingTokenError extends Error {
  readonly code: string;
  constructor(code: string) {
    super(code);
    this.name = "OnboardingTokenError";
    this.code = code;
  }
}

type Mode = "metadata" | "signed";
const tokens = new Map<string, { token: string; expiresAt: number }>();
let account: string | null = null;
let tokenMode: Mode = "metadata";

/** Forgets the cached tokens, account and mode (tests; a new instance starts so). */
export function resetOnboardingGoogle(): void {
  tokens.clear();
  account = null;
  tokenMode = "metadata";
}

const timeout = (deps: GoogleDeps): AbortSignal => AbortSignal.timeout(deps.timeoutMs ?? GOOGLE_TIMEOUT_MS);

/** fetch that never throws: a call that got no answer is status 0. */
async function call(deps: GoogleDeps, url: string, init: RequestInit): Promise<{ status: number; body: Record<string, unknown>; text: string }> {
  try {
    const r = await deps.fetch(url, { ...init, signal: timeout(deps) });
    const text = await r.text();
    let body: Record<string, unknown> = {};
    try {
      const parsed: unknown = JSON.parse(text);
      if (parsed !== null && typeof parsed === "object") body = parsed as Record<string, unknown>;
    } catch {
      // Not JSON: only the status is used.
    }
    return { status: r.status, body, text };
  } catch {
    return { status: 0, body: {}, text: "" };
  }
}

/** The account the functions run as, from the metadata server; cached. */
export async function runtimeAccount(deps: GoogleDeps): Promise<string> {
  if (account !== null) return account;
  const r = await call(deps, `${METADATA}/email`, { headers: { "Metadata-Flavor": "Google" } });
  const email = kotlinTrim(r.text);
  if (r.status !== 200 || !/^[^@\s]+@[^@\s]+$/.test(email)) throw new OnboardingTokenError(`TOKEN_METADATA_${r.status}`);
  account = email;
  return email;
}

async function metadataToken(scopes: readonly string[], deps: GoogleDeps): Promise<{ token: string; lifetime: number }> {
  const url = scopes.length === 0 ? `${METADATA}/token` : `${METADATA}/token?scopes=${scopes.join(",")}`;
  const r = await call(deps, url, { headers: { "Metadata-Flavor": "Google" } });
  if (r.status !== 200 || typeof r.body.access_token !== "string") throw new OnboardingTokenError(`TOKEN_METADATA_${r.status}`);
  return { token: r.body.access_token, lifetime: typeof r.body.expires_in === "number" && r.body.expires_in > 0 ? r.body.expires_in : LIFETIME_SECONDS };
}

async function signedToken(scopes: readonly string[], deps: GoogleDeps): Promise<{ token: string; lifetime: number }> {
  const base = await scopedToken([], "metadata", deps);
  const sa = await runtimeAccount(deps);
  const iat = Math.floor(deps.now() / 1000);
  // No `sub`: the account asks for a token of its own, not of a user.
  const claims = { iss: sa, scope: scopes.join(" "), aud: TOKEN_URL, iat, exp: iat + LIFETIME_SECONDS };
  const signed = await call(deps, `https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/${encodeURIComponent(sa).replace(/%40/g, "@")}:signJwt`, {
    method: "POST",
    headers: { Authorization: `Bearer ${base}`, "Content-Type": "application/json" },
    body: JSON.stringify({ payload: JSON.stringify(claims) }),
  });
  if (signed.status !== 200 || typeof signed.body.signedJwt !== "string") throw new OnboardingTokenError(`TOKEN_SIGN_${signed.status}`);
  const exchanged = await call(deps, TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=${encodeURIComponent("urn:ietf:params:oauth:grant-type:jwt-bearer")}&assertion=${encodeURIComponent(signed.body.signedJwt)}`,
  });
  if (exchanged.status !== 200 || typeof exchanged.body.access_token !== "string") throw new OnboardingTokenError(`TOKEN_EXCHANGE_${exchanged.status}`);
  const lifetime = typeof exchanged.body.expires_in === "number" && exchanged.body.expires_in > 0 ? exchanged.body.expires_in : LIFETIME_SECONDS;
  return { token: exchanged.body.access_token, lifetime };
}

/** An access token for [scopes] in [mode], cached per mode and scope list until 60 s before it expires. */
export async function scopedToken(scopes: readonly string[], mode: Mode, deps: GoogleDeps): Promise<string> {
  const key = `${mode}|${scopes.join(" ")}`;
  const hit = tokens.get(key);
  if (hit !== undefined && deps.now() < hit.expiresAt - REFRESH_MARGIN_MS) return hit.token;
  const fresh = mode === "metadata" ? await metadataToken(scopes, deps) : await signedToken(scopes, deps);
  tokens.set(key, { token: fresh.token, expiresAt: deps.now() + fresh.lifetime * 1000 });
  return fresh.token;
}

/** The body as text, null once it is over [limit] bytes. */
async function readLimited(r: Response, limit: number): Promise<string | null> {
  const length = Number(r.headers.get("content-length") ?? "NaN");
  if (Number.isFinite(length) && length > limit) return null;
  if (r.body === null) return "";
  const reader = r.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > limit) {
      await reader.cancel().catch(() => undefined);
      return null;
    }
    chunks.push(value);
  }
  return Buffer.concat(chunks).toString("utf8");
}

interface ApiReply { status: number; body: unknown; text: string; authenticate: string }

async function apiGet(url: string, token: string, deps: GoogleDeps): Promise<ApiReply> {
  try {
    const r = await deps.fetch(url, { headers: { Authorization: `Bearer ${token}` }, redirect: "manual", signal: timeout(deps) });
    // Google's challenge, never a token.
    const authenticate = r.headers.get("www-authenticate") ?? "";
    const text = await readLimited(r, GOOGLE_MAX_BYTES);
    if (text === null) return { status: STATUS_TOO_BIG, body: null, text: "", authenticate };
    let body: unknown = null;
    try {
      body = JSON.parse(text);
    } catch {
      body = text;
    }
    return { status: r.status, body, text, authenticate };
  } catch {
    return { status: 0, body: null, text: "", authenticate: "" };
  }
}

/**
 * A refusal that a token with the right scopes could change: 401, or 403 saying the scope is insufficient in its
 * body (`ACCESS_TOKEN_SCOPE_INSUFFICIENT`, `insufficientPermissions`, `insufficient authentication scopes`) or in
 * its `WWW-Authenticate` challenge (`insufficient_scope`), the markers of the app's seam.
 */
function scopeRefused(reply: ApiReply): boolean {
  if (reply.status === 401) return true;
  return reply.status === 403 && (
    reply.text.includes("ACCESS_TOKEN_SCOPE_INSUFFICIENT") ||
    reply.text.includes("insufficientPermissions") ||
    reply.text.includes("insufficient authentication scopes") ||
    reply.authenticate.includes("insufficient_scope")
  );
}

/**
 * GET of a Sheets or Forms API address with a token for [scopes]; any other address gets status 0 and no token.
 * Starts in `metadata` mode; a refusal of the scope makes it retry once in `signed` mode, which is kept for the life
 * of the instance when Google accepts it. Redirects are not followed. `body` is the parsed JSON (the text when it is
 * not JSON, null without a body), `text` the raw body. Status 0: no answer; -1: over 20 MB; -3: past [GoogleDeps.stopAt].
 * A token failure throws an [OnboardingTokenError].
 */
export async function googleGet(url: string, scopes: readonly string[], deps: GoogleDeps): Promise<ApiReply> {
  if (!GOOGLE_HOSTS.some((h) => url.startsWith(h))) return { status: 0, body: null, text: "", authenticate: "" };
  if (deps.stopAt !== undefined && deps.now() >= deps.stopAt) return { status: STATUS_DEADLINE, body: null, text: "", authenticate: "" };
  const mode = tokenMode;
  const reply = await apiGet(url, await scopedToken(scopes, mode, deps), deps);
  if (mode !== "metadata" || !scopeRefused(reply)) return reply;
  const retry = await apiGet(url, await scopedToken(scopes, "signed", deps), deps);
  if (!scopeRefused(retry)) tokenMode = "signed";
  return retry;
}

/**
 * Failures of the server's own access (its account, its token, the APIs of its project): a device may well read the
 * form, so they stay in `onboardingConfig/server` (`checkCode`), never in the shared intake. Plus every `TOKEN_*`.
 */
export const SERVER_OWN_FAILURES: ReadonlySet<string> = new Set(["NO_ACCESS", "NOT_FOUND", "API_DISABLED", "NO_CONSENT"]);

/**
 * Where the server stores a read failure: `intake` (content failures, through intakeAfterFailure and recordIntake),
 * `server` (its own access problems, `checkCode` of its note) or `none` (transient: network, 429, 5xx, `DEADLINE`,
 * anything else; logged only, the next run tries again). The device keeps its own rule (isDeviceSharedFailure).
 */
export function serverFailureRoute(code: string): "intake" | "server" | "none" {
  if (SERVER_SHARED_FAILURES.has(code)) return "intake";
  if (SERVER_OWN_FAILURES.has(code) || code.startsWith("TOKEN_")) return "server";
  return "none";
}

export { googleErrorCode };

/** The probe of the reception link gives up after this. */
export const HOOK_PROBE_TIMEOUT_MS = 5_000;

/**
 * The address the probe asks: the site's own `/h/probe/x` (`https://{project}.web.app`, the site every Firebase project
 * has), so a 405 proves both that the hook answers the public and that the site routes `/h/**` to it. The project comes
 * from `GCLOUD_PROJECT`, else `FIREBASE_CONFIG.projectId`, both set by the Firebase deploy. Null when it is unknown or
 * not of the expected shape.
 */
export function hookProbeUrl(env: Readonly<Record<string, string | undefined>>): string | null {
  let project = env.GCLOUD_PROJECT ?? "";
  if (project === "" && env.FIREBASE_CONFIG !== undefined) {
    try {
      const config: unknown = JSON.parse(env.FIREBASE_CONFIG);
      const id = (config as { projectId?: unknown } | null)?.projectId;
      if (typeof id === "string") project = id;
    } catch {
      // Not JSON: no project.
    }
  }
  if (!/^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(project)) return null;
  return `https://${project}.web.app${HOOK_PROBE_PATH}`;
}

/**
 * Whether the reception link answers from the internet through the site: one GET without credentials to [url]
 * ([hookProbeUrl]). The hook answers 405 to anything but POST before any read, so 405 means it is public and routed
 * (true). Any other definite answer means it is not reachable there (false): 401 or 403 when it could not be made
 * public (an organisation policy or a missing role), 404, the site's own page or a redirect when the site was
 * deployed without the `/h/**` rewrite (an older app, another computer). Only a failure on the way (5xx, 408, 429, a
 * timeout, no network) tells nothing (null: the notes keep what they held). [status]: for the log only.
 */
export async function probeHook(url: string, deps: Pick<GoogleDeps, "fetch">): Promise<{ hook: boolean | null; status: number }> {
  try {
    const r = await deps.fetch(url, { method: "GET", redirect: "manual", signal: AbortSignal.timeout(HOOK_PROBE_TIMEOUT_MS) });
    try {
      await r.body?.cancel();
    } catch {
      // The body is not needed.
    }
    return { hook: r.status === 405 ? true : r.status >= 500 || r.status === 0 || r.status === 408 || r.status === 429 ? null : false, status: r.status };
  } catch {
    return { hook: null, status: 0 };
  }
}

/** Months of 30 days before [now]; null for 0 or less (never). */
export function archiveCutoff(now: number, months: number): number | null {
  return months <= 0 ? null : now - months * 30 * 86_400_000;
}

export interface CheckOutcome { orgId: string; checked: boolean; created: number; purged: number; code: string }

type Data = Record<string, unknown>;
const SCHEMA = 1;
const DEFAULT_ARCHIVE_MONTHS = 12;
const PURGE_MAX = 200;
/** Responses imported in one run; the cursor names the last one, the next run goes on from there. */
const IMPORT_MAX = 300;
const INT_MAX = 2147483647;

const configPath = (orgId: string, doc: string): string => `orgs/${orgId}/onboardingConfig/${doc}`;

function errorCode(e: unknown): string {
  if (e instanceof OnboardingTokenError) return e.code;
  const code = (e as { code?: unknown } | null)?.code;
  const text = typeof code === "number" || typeof code === "string" ? String(code) : "";
  return text === "" ? "ERROR" : `ERROR_${text.replace(/[^A-Za-z0-9]/g, "_").toUpperCase().slice(0, 30)}`;
}

/**
 * The retention of `onboarding_archive_months` as the app reads it (OnboardingService.purgeArchives): unset is 12,
 * a value that is not a whole number is never (null). The app writes the setting as a string; a number is never
 * here: the app reads `value.toString()`, so a Double (`12.0`) is unreadable for it, and the Admin SDK gives the
 * same JavaScript number for 12 and 12.0, so the one choice that never deletes what the app would keep is never.
 */
async function archiveMonths(db: Firestore, orgId: string): Promise<number | null> {
  const snap = await db.doc(`orgs/${orgId}/institutionSettings/onboarding_archive_months`).get();
  if (!snap.exists) return DEFAULT_ARCHIVE_MONTHS;
  const value = snap.get("value");
  if (typeof value !== "string") return null;
  const text = kotlinTrim(value);
  if (!/^[+-]?\d+$/.test(text)) return null;
  const n = Number(text);
  return Math.abs(n) <= INT_MAX ? n : null;
}

/**
 * At most 200 people archived before the cutoff, oldest first: a manual one (or one without a kind, which the app
 * reads as manual) is deleted, any other is replaced by its tombstone keeping its raw kind, even one this version
 * does not know, so the import never brings it back. Each one is read again in its own transaction and left alone
 * unless it is still an archive of this schema whose `archivedAt` is a number in [1, cutoff) and whose document was
 * last written before the cutoff too (a restore or any edit on a device wins). The query is a range on `archivedAt`
 * alone (a single-field index), so only candidates are read.
 */
async function purgeArchives(db: Firestore, orgId: string, now: number): Promise<number> {
  const months = await archiveMonths(db, orgId);
  const cutoff = months === null ? null : archiveCutoff(now, months);
  if (cutoff === null) return 0;
  const found = await db
    .collection(`orgs/${orgId}/onboardingPeople`)
    .where("archivedAt", ">=", 1)
    .where("archivedAt", "<", cutoff)
    .orderBy("archivedAt")
    .limit(PURGE_MAX)
    .get();
  let purged = 0;
  for (const candidate of found.docs) {
    const done = await db.runTransaction(async (tx) => {
      const snap = await tx.get(candidate.ref);
      if (!snap.exists) return false;
      const d = snap.data() as Data;
      const archivedAt = d.archivedAt;
      if (millisOf(d.schema) !== SCHEMA || d.status !== "ARCHIVED") return false;
      if (typeof archivedAt !== "number" || !Number.isFinite(archivedAt) || archivedAt < 1 || archivedAt >= cutoff) return false;
      const updated = snap.updateTime?.toMillis();
      if (typeof updated !== "number" || updated >= cutoff) return false;
      const source = d.source !== null && typeof d.source === "object" && !Array.isArray(d.source) ? (d.source as Data) : {};
      const kind = typeof source.kind === "string" && kotlinTrim(source.kind) !== "" ? source.kind : "MANUAL";
      if (kind === "MANUAL") {
        tx.delete(candidate.ref);
      } else {
        tx.set(candidate.ref, {
          schema: SCHEMA,
          status: "DELETED",
          source: { kind, responseId: typeof source.responseId === "string" ? source.responseId : "", receivedAt: millisOf(source.receivedAt) ?? 0 },
          lastModified: now,
        });
      }
      return true;
    });
    if (done) purged++;
  }
  return purged;
}

/**
 * Whether the server note's access problem is about the form linked now: `checkCode` is a non-empty string and
 * `checkKey` is a non-empty string equal to [sourceKey] (`onboardingSourceKey(kind, sourceId)` of the linked
 * source). Anything else (no note, no code, another form's key, no form linked) is false. Task 12 mirrors it.
 */
export function serverCheckCodeApplies(note: Record<string, unknown> | null | undefined, sourceKey: string): boolean {
  if (note === null || note === undefined) return false;
  const code = note.checkCode;
  const key = note.checkKey;
  return typeof code === "string" && code !== "" && typeof key === "string" && key !== "" && key === sourceKey;
}

/**
 * The reading of the linked source: its code, the import's outcome when it was read ([wrote]: cards were tried), and
 * what goes into the server's note about its own access (`checkCode`, `checkKey`, `checkAt`), null when nothing does.
 */
interface Imported { code: string; created: number; wrote: boolean; failedWrites: boolean; note: Data | null }

async function importLinkedSource(db: Firestore, orgId: string, now: number, deps: GoogleDeps): Promise<Imported | null> {
  if (!boolOf(await institutionSetting(db, orgId, "onboarding_server_check"))) return null;
  const sourceSnap = await db.doc(configPath(orgId, "source")).get();
  const source = sourceSnap.exists ? formSourceFromMap(sourceSnap.data()) : null;
  if (source === null || (source.kind !== "GOOGLE_SHEETS" && source.kind !== "GOOGLE_FORMS")) return null;
  const intakeSnap = await db.doc(configPath(orgId, "intake")).get();
  const cursor = usableCursor(intakeSnap.exists ? intakeFromMap(intakeSnap.data()) : null, source);

  const scopes = source.kind === "GOOGLE_SHEETS" ? ONBOARDING_SCOPES.sheets : ONBOARDING_SCOPES.forms;
  const getText = async (url: string): Promise<TextReply> => {
    const r = await googleGet(url, scopes, deps);
    return { status: r.status, text: r.text };
  };
  let read: ReadOutcome;
  try {
    read = source.kind === "GOOGLE_SHEETS" ? await readSheet(source.sourceId, getText) : await readForm(source.sourceId, cursor, getText, now);
  } catch (e) {
    if (!(e instanceof OnboardingTokenError)) throw e;
    read = { code: e.code };
  }
  if ("code" in read) {
    const route = serverFailureRoute(read.code);
    if (route === "intake") {
      const data = intakeAfterFailure(read.code, now);
      if (data !== null) await recordIntake(db, orgId, sourceKeyOf(source), data);
    }
    const key = sourceKeyOf(source);
    // Its own access problem goes to the note, for this form; a content failure proves the access works.
    const note = route === "server" ? { checkCode: read.code, checkKey: key, checkAt: now }
      : route === "intake" ? { checkCode: "", checkKey: key, checkAt: now }
        : null;
    return { code: read.code, created: 0, wrote: false, failedWrites: false, note };
  }
  const batch = read.batch;
  // A question added to the form since the link: the stored form lists it and it gets a field of its own before the
  // cards are written. Never by adoption: answers to it may already be stored under its question id (the app's
  // syncFieldsWithSource does the same). Without a fields document only the app can add it (it knows the defaults).
  try {
    // The usual run has nothing new and every question has its field: no transaction at all. A question already
    // listed but without a field (a run that listed it, then failed on the fields) still gets one.
    const key = sourceKeyOf(source);
    const questions = batch.questions.map((q) => ({ key: q.key, label: visibleText(q.label) }));
    if (questionsWithNew(source.questions, batch.questions) !== null) await appendSourceQuestions(db, orgId, key, batch.questions, now);
    if (await fieldsLackQuestions(db, orgId, questions)) await syncFields(db, orgId, questions, false, now, false, key);
  } catch (e) {
    logger.warn("onboarding questions not added", { orgId, code: errorCode(e) });
  }
  // A prefix of the sorted batch, so cursorAfter can name the last one.
  const todo = responsesAfterCursor(batch, cursor).slice(0, IMPORT_MAX);
  const outcome: ImportOutcome = await importResponses(db, orgId, batch, todo, now);
  const data = intakeAfterImport(batch, outcome, cursorAfter(batch, todo, cursor), now);
  let failedWrites = outcome.failed > 0;
  if (data !== null) {
    try {
      await recordIntake(db, orgId, onboardingSourceKey(batch.kind, batch.sourceId), data);
    } catch (e) {
      failedWrites = true;
      logger.warn("onboarding intake not written", { orgId, code: errorCode(e) });
    }
  }
  const code = outcome.code !== "" ? outcome.code : outcome.failed > 0 ? "WRITE_FAILED" : "";
  return {
    code, created: outcome.created, wrote: true, failedWrites,
    note: { checkCode: "", checkKey: sourceKeyOf(source), checkAt: now },
  };
}

/**
 * One organisation, each step on its own so a failing one never stops the next: nothing without the space; the
 * server note (`onboardingConfig/server`, merged: `runAt`, `account`, `hook` ([hook], the run's probe of the reception
 * link, written only when known), plus `failedWriteRuns`, runs in a row
 * whose cards or intake could not all be written, and `checkCode` / `checkKey` / `checkAt`, the server's own access
 * problem of its last read and the source key it is about ("" after a read that reached the form, cleared to "" and ""
 * once there is nothing to read, untouched after a transient failure; see serverCheckCodeApplies); the app's decoder
 * ignores the extra keys); the archives; then, with
 * `onboarding_server_check` on and a Google source linked, the import. [code]: the first problem met, "" for none.
 */
export async function checkOrganisation(
  db: Firestore,
  orgId: string,
  now: number,
  deps: GoogleDeps,
  hook: boolean | null = null,
): Promise<CheckOutcome> {
  const outcome: CheckOutcome = { orgId, checked: false, created: 0, purged: 0, code: "" };
  const problem = (code: string): void => {
    if (outcome.code === "") outcome.code = code;
  };
  try {
    if (!boolOf(await institutionSetting(db, orgId, "space_onboarding_enabled"))) return outcome;
  } catch (e) {
    problem(errorCode(e));
    return outcome;
  }

  const serverRef = db.doc(configPath(orgId, "server"));
  let failedRuns = 0;
  let staleCode = false;
  try {
    const previous = await serverRef.get();
    const held = previous.exists ? previous.get("checkCode") : undefined;
    staleCode = typeof held === "string" && held !== "";
    const runs = previous.exists ? previous.get("failedWriteRuns") : 0;
    failedRuns = typeof runs === "number" && Number.isFinite(runs) && runs > 0 ? Math.floor(runs) : 0;
    const note: Data = { schema: SCHEMA, lastModified: now, runAt: now };
    // Unknown (no probe, or no answer): the note keeps what it held.
    if (hook !== null) note.hook = hook;
    try {
      note.account = await runtimeAccount(deps);
    } catch (e) {
      problem(errorCode(e));
    }
    await serverRef.set(note, { merge: true });
  } catch (e) {
    problem(errorCode(e));
  }

  try {
    outcome.purged = await purgeArchives(db, orgId, now);
  } catch (e) {
    problem(errorCode(e));
  }

  try {
    const imported = await importLinkedSource(db, orgId, now, deps);
    if (imported === null) {
      // Nothing to read: an access code about a form no longer read is cleared, once.
      if (staleCode) await serverRef.set({ checkCode: "", checkKey: "", checkAt: now }, { merge: true });
    } else {
      outcome.checked = true;
      outcome.created = imported.created;
      if (imported.code !== "") {
        // A read or token problem is the reason of the run, before a note that could not hold the account.
        outcome.code = "";
        problem(imported.code);
      }
      // Only a run that tried to write cards counts for or against the streak.
      const next = !imported.wrote ? failedRuns : imported.failedWrites ? failedRuns + 1 : 0;
      const change: Data = { ...(imported.note ?? {}) };
      if (next !== failedRuns) change.failedWriteRuns = next;
      if (Object.keys(change).length > 0) await serverRef.set(change, { merge: true });
    }
  } catch (e) {
    outcome.checked = true;
    problem(errorCode(e));
  }
  return outcome;
}

/** Organisations checked at once. */
export const CHECK_CONCURRENCY = 4;
/** No organisation is started after this much of the run. */
export const CHECK_BUDGET_MS = 240_000;
/** No Google call is started after this much of the run (the function's timeout is 300 s). */
export const CHECK_HARD_STOP_MS = 270_000;

/**
 * Every organisation, at most [CHECK_CONCURRENCY] at a time, the least recently checked first (by the `runAt` of its
 * note, then id), so those a run could not reach before its deadline are the first of the next one. No organisation
 * starts after [CHECK_BUDGET_MS]; an error in one never stops the others. Logs one line per organisation that was
 * read, purged or met a problem: `{ orgId, checked, created, purged, code }`. [orgs]: organisations started;
 * [errors]: those with a code.
 */
export async function runOnboardingCheck(
  db: Firestore,
  now: number,
  deps: GoogleDeps,
): Promise<{ orgs: number; created: number; purged: number; errors: number }> {
  const started = deps.now();
  const runDeps: GoogleDeps = { ...deps, stopAt: deps.stopAt ?? started + CHECK_HARD_STOP_MS };
  // Once per run, not per organisation: one function serves them all.
  let hook: boolean | null = null;
  if (typeof deps.hookUrl === "string" && deps.hookUrl !== "") {
    const probe = await probeHook(deps.hookUrl, deps);
    hook = probe.hook;
    logger.info("onboarding hook probe", { status: probe.status });
  }
  const refs = await db.collection("orgs").listDocuments();
  const order = await Promise.all(
    refs.map(async (ref) => {
      try {
        const snap = await db.doc(configPath(ref.id, "server")).get();
        return { id: ref.id, runAt: (snap.exists ? millisOf(snap.get("runAt")) : null) ?? 0 };
      } catch {
        return { id: ref.id, runAt: 0 };
      }
    }),
  );
  order.sort((a, b) => a.runAt - b.runAt || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));

  const total = { orgs: 0, created: 0, purged: 0, errors: 0 };
  let next = 0;
  const worker = async (): Promise<void> => {
    while (next < order.length && deps.now() - started < CHECK_BUDGET_MS) {
      const { id } = order[next++];
      total.orgs++;
      let outcome: CheckOutcome;
      try {
        outcome = await checkOrganisation(db, id, now, runDeps, hook);
      } catch (e) {
        outcome = { orgId: id, checked: false, created: 0, purged: 0, code: errorCode(e) };
      }
      total.created += outcome.created;
      total.purged += outcome.purged;
      if (outcome.code !== "") total.errors++;
      if (outcome.checked || outcome.purged > 0 || outcome.code !== "") logger.info("onboarding check", { ...outcome });
    }
  };
  await Promise.all(Array.from({ length: CHECK_CONCURRENCY }, worker));
  if (next < order.length) logger.warn("onboarding check stopped at its deadline", { started: total.orgs, left: order.length - next });
  return total;
}
