// The PhotoBooth hourly task: automatic deletion, ended links, download tokens, orphans, old outbox mail.
// Photos of people are sensitive: every deletion rule here is exact, and nothing outside
// `orgs/{org}/photoBooth/` of the bucket is ever listed or touched. Logs carry counts and exception
// class names only, never an id, a path or an address.
import type { File, GetFilesOptions } from "@google-cloud/storage";
import type { DocumentReference, Firestore } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { institutionSetting } from "./common";
import { safeRecipient, type MailTransport } from "./mail";
import type { PhotoBucket } from "./signup";

export interface AutoDeleteRule {
  amount: number;
  unit: "D" | "M" | "Y";
}

export interface MaintenanceResult {
  orgs: number;
  photosDeleted: number;
  linksDeleted: number;
  sealed: number;
  orphans: number;
  outboxDeleted: number;
  errors: number;
}

const HOUR = 3_600_000;
const DAY = 86_400_000;
/** Links are kept a week past their end, so a visitor with an old address still sees "ended". */
const LINK_GRACE = 7 * DAY;
/** Deletions per organisation and run; the rest waits for the next hour. */
const MAX_DELETIONS = 500;
/** Leaves room before the 300 s limit of the function: the rest waits for the next hour. */
const RUN_BUDGET_MS = 240_000;
const RULE = /^([1-9][0-9]{0,2}):([DMY])$/;
const TOKEN_KEY = "firebaseStorageDownloadTokens";
/** Objects per page of the folder listing: the whole folder is never held in memory at once. */
const LISTING_PAGE = 500;
/** `{id}.jpg` or `{id}_t.jpg`, directly in the folder. */
const FILE_NAME = /^([A-Za-z0-9_-]{21})(_t)?\.jpg$/;

type Data = Record<string, unknown>;

/** `photobooth_auto_delete`: "N:D", "N:M" or "N:Y" with N from 1 to 999; anything else is off. */
export function parseAutoDelete(raw: unknown): AutoDeleteRule | null {
  if (typeof raw !== "string") return null;
  const m = RULE.exec(raw);
  return m === null ? null : { amount: Number(m[1]), unit: m[2] as AutoDeleteRule["unit"] };
}

/** Photos taken before this instant are deleted: N x 24 h, or N calendar months or years in UTC. */
export function autoDeleteCutoff(nowMillis: number, rule: AutoDeleteRule): number {
  if (rule.unit === "D") return nowMillis - rule.amount * DAY;
  const d = new Date(nowMillis);
  const months = rule.unit === "M" ? rule.amount : rule.amount * 12;
  const total = d.getUTCFullYear() * 12 + d.getUTCMonth() - months;
  const year = Math.floor(total / 12);
  const month = total - year * 12;
  const lastDay = new Date(Date.UTC(year, month + 1, 0)).getUTCDate();
  return Date.UTC(year, month, Math.min(d.getUTCDate(), lastDay), d.getUTCHours(), d.getUTCMinutes(), d.getUTCSeconds(), d.getUTCMilliseconds());
}

/** What "e-mail works on the server" means, per mode, as sendRawMail needs it. */
export function mailIsConfigured(mail: Pick<MailTransport, "mode" | "user" | "sa" | "password">): boolean {
  if (safeRecipient(mail.user().trim()) === null) return false;
  if (mail.mode() === "workspace") return mail.sa().trim() !== "";
  // Workspace projects store the placeholder "unused" as the secret.
  const password = mail.password().replace(/\s+/g, "");
  return password !== "" && password !== "unused";
}

const num = (v: unknown): number | null => (typeof v === "number" && Number.isFinite(v) ? v : null);
const errorName = (e: unknown): string => (e instanceof Error ? e.constructor.name : typeof e);
const isNotFound = (e: unknown): boolean => (e as { code?: unknown })?.code === 404;

/** Shared by the steps of one organisation. */
interface Run {
  db: Firestore;
  bucket: PhotoBucket;
  orgId: string;
  now: number;
  deadline: number;
  budget: number;
  result: MaintenanceResult;
}

const photos = (r: Run) => r.db.collection(`orgs/${r.orgId}/photoBoothPhotos`);
const links = (r: Run) => r.db.collection(`orgs/${r.orgId}/photoBoothLinks`);
const outbox = (r: Run) => r.db.collection(`orgs/${r.orgId}/mailOutbox`);
const filePath = (r: Run, id: string, thumb: boolean) => `orgs/${r.orgId}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`;
const hasTime = (r: Run) => Date.now() < r.deadline;
const canDelete = (r: Run) => r.budget > 0 && hasTime(r);

async function deleteFiles(r: Run, id: string): Promise<void> {
  for (const thumb of [false, true]) await r.bucket.file(filePath(r, id, thumb)).delete({ ignoreNotFound: true });
}

/**
 * Step 1. Both files first, then the record: a record never outlives its photo's absence silently.
 * A photo whose link is still open is kept until that link has ended (the end time the guests were
 * given is kept), and the age is the server's creation time of the record, never the device's clock.
 */
async function autoDelete(r: Run): Promise<void> {
  const rule = parseAutoDelete(await institutionSetting(r.db, r.orgId, "photobooth_auto_delete"));
  if (rule === null) return;
  const cutoff = autoDeleteCutoff(r.now, rule);
  // Open photos never match: only ended or closed ones are read.
  const snap = await photos(r).where("openUntil", "<=", r.now).select().get();
  for (const doc of snap.docs) {
    if (doc.createTime.toMillis() >= cutoff) continue;
    if (!canDelete(r)) break;
    try {
      await deleteFiles(r, doc.id);
      await doc.ref.delete();
      r.budget--;
      r.result.photosDeleted++;
    } catch (e) {
      r.result.errors++;
      logger.warn("photobooth photo not deleted", { exception: errorName(e) });
    }
  }
}

/** Step 2. */
async function cleanLinks(r: Run): Promise<void> {
  const records = new Set((await photos(r).listDocuments()).map((d) => d.id));
  const snap = await links(r).get();
  for (const doc of snap.docs) {
    if (!canDelete(r)) break;
    try {
      if (!linkIsDead(r, doc.data(), doc.createTime.toMillis(), records)) continue;
      await doc.ref.delete();
      r.budget--;
      r.result.linksDeleted++;
    } catch (e) {
      r.result.errors++;
      logger.warn("photobooth link not deleted", { exception: errorName(e) });
    }
  }
}

function linkIsDead(r: Run, data: Data, createdMillis: number, records: Set<string>): boolean {
  const young = createdMillis >= r.now - HOUR;
  if (data.probe === true) return !young;
  const expires = num(data.expiresAtMillis);
  if (expires !== null && expires + LINK_GRACE < r.now) return true;
  const closed = num(data.closedAtMillis);
  if (data.status === "CLOSED" && closed !== null && closed + LINK_GRACE < r.now) return true;
  // The records were read before the links: a link written during this run may name a photo
  // recorded after that read. A young link is never judged empty.
  if (young) return false;
  // Only a well-formed, non-empty list can be found empty of photos.
  const list = data.photos;
  if (!Array.isArray(list) || list.length === 0) return false;
  const ids = list.map((p) => (p as { id?: unknown } | null)?.id);
  if (!ids.every((id) => typeof id === "string")) return false;
  return !ids.some((id) => records.has(id as string));
}

/**
 * Removes the download token of a photo's two files. The key is sent as a JSON null, which Cloud
 * Storage reads as "delete this custom metadata key". A file that is gone is not an error.
 */
export async function removeDownloadTokens(bucket: PhotoBucket, orgId: string, id: string): Promise<void> {
  for (const thumb of [false, true]) {
    try {
      await bucket.file(`orgs/${orgId}/photoBooth/${id}${thumb ? "_t" : ""}.jpg`).setMetadata({ metadata: { [TOKEN_KEY]: null } });
    } catch (e) {
      if (!isNotFound(e)) throw e;
    }
  }
}

/** Step 3. */
async function seal(r: Run): Promise<void> {
  const snap = await photos(r).where("openUntil", "<=", r.now).get();
  for (const doc of snap.docs) {
    if (!hasTime(r)) break;
    const openUntil = num(doc.get("openUntil"));
    if (openUntil === null) continue;
    const closed = num(doc.get("closedAtMillis")) ?? 0;
    const sealed = num(doc.get("sealedAtMillis")) ?? 0;
    if (sealed >= Math.max(openUntil, closed, 1)) continue;
    try {
      await removeDownloadTokens(r.bucket, r.orgId, doc.id);
      await doc.ref.update({ sealedAtMillis: r.now });
      r.result.sealed++;
    } catch (e) {
      r.result.errors++;
      logger.warn("photobooth photo not sealed", { exception: errorName(e) });
    }
  }
}

/** Step 4. */
async function orphans(r: Run): Promise<void> {
  const recent = r.now - HOUR;
  const snap = await photos(r).select("filesCheckedAtMillis").get();
  const known = new Set(snap.docs.map((d) => d.id));
  for (const doc of snap.docs) {
    if (!hasTime(r)) return;
    // The server's clock: a device with a late clock must not lose a photo that is still uploading.
    if (doc.createTime.toMillis() >= recent || doc.get("filesCheckedAtMillis") !== undefined) continue;
    try {
      const [present] = await r.bucket.file(filePath(r, doc.id, false)).exists();
      if (present) {
        await doc.ref.update({ filesCheckedAtMillis: r.now });
        continue;
      }
      if (r.budget <= 0) continue;
      await r.bucket.file(filePath(r, doc.id, true)).delete({ ignoreNotFound: true });
      await doc.ref.delete();
      known.delete(doc.id);
      r.budget--;
      r.result.orphans++;
    } catch (e) {
      r.result.errors++;
      logger.warn("photobooth record not checked", { exception: errorName(e) });
    }
  }
  const prefix = `orgs/${r.orgId}/photoBooth/`;
  let query: GetFilesOptions | null = { prefix, autoPaginate: false, maxResults: LISTING_PAGE };
  while (query !== null) {
    if (!canDelete(r)) return;
    const [files, next]: [File[], unknown, unknown] = await r.bucket.getFiles(query);
    for (const file of files) {
      if (!canDelete(r)) return;
      const m = FILE_NAME.exec(file.name.slice(prefix.length));
      if (m === null || known.has(m[1]!)) continue;
      const born = Date.parse(String(file.metadata.timeCreated ?? ""));
      if (!Number.isFinite(born) || born >= recent) continue;
      try {
        await file.delete({ ignoreNotFound: true });
        r.budget--;
        r.result.orphans++;
      } catch (e) {
        r.result.errors++;
        logger.warn("photobooth file not deleted", { exception: errorName(e) });
      }
    }
    query = (next as GetFilesOptions | null | undefined) ?? null;
  }
}

/**
 * Step 5. An e-mail waiting in the outbox holds a guest's address and a link. A device deletes it
 * once answered or after a minute; one older than an hour was left behind (app closed, server down)
 * and is removed here, so the address is never kept.
 */
async function oldOutbox(r: Run): Promise<void> {
  const snap = await outbox(r).select().get();
  for (const doc of snap.docs) {
    if (!hasTime(r)) return;
    if (doc.createTime.toMillis() >= r.now - HOUR) continue;
    try {
      await doc.ref.delete();
      r.result.outboxDeleted++;
    } catch (e) {
      r.result.errors++;
      logger.warn("photobooth outbox mail not deleted", { exception: errorName(e) });
    }
  }
}

/** For tests: called before each step of an organisation, may throw to make that step fail. */
export interface MaintenanceHooks {
  beforeStep?: (orgId: string, step: string) => void;
}

/** Runs one organisation; each step on its own, so a failing one never stops the others. */
export async function maintainPhotoBoothOrganisation(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  nowMillis: number,
  mailReady: boolean,
  deadline: number = Date.now() + RUN_BUDGET_MS,
  hooks: MaintenanceHooks = {},
): Promise<MaintenanceResult> {
  const result: MaintenanceResult = { orgs: 1, photosDeleted: 0, linksDeleted: 0, sealed: 0, orphans: 0, outboxDeleted: 0, errors: 0 };
  const run: Run = { db, bucket, orgId, now: nowMillis, deadline, budget: MAX_DELETIONS, result };
  const steps: Array<[string, (r: Run) => Promise<void>]> = [
    // First: a run cut short (time limit, memory) still tells the app that the server is there.
    [
      "status",
      async (r) => {
        await r.db.doc(`orgs/${r.orgId}/portalServer/status`).set({ photoBoothRunAt: r.now, mail: mailReady }, { merge: true });
      },
    ],
    ["deletion", autoDelete],
    ["links", cleanLinks],
    ["sealing", seal],
    ["orphans", orphans],
    ["outbox", oldOutbox],
  ];
  const failed: string[] = [];
  for (const [name, step] of steps) {
    try {
      hooks.beforeStep?.(orgId, name);
      await step(run);
    } catch (e) {
      result.errors++;
      failed.push(`${name}:${errorName(e)}`);
    }
  }
  logger.info("photobooth run", {
    photosDeleted: result.photosDeleted,
    linksDeleted: result.linksDeleted,
    sealed: result.sealed,
    orphans: result.orphans,
    outboxDeleted: result.outboxDeleted,
    errors: result.errors,
    failedSteps: failed,
  });
  return result;
}

/** Every organisation, one after the other. */
export async function runPhotoBoothMaintenance(
  db: Firestore,
  bucket: PhotoBucket,
  nowMillis: number,
  mailReady: boolean,
  hooks: MaintenanceHooks = {},
): Promise<MaintenanceResult> {
  // One deadline for the whole run, shared by every organisation.
  const deadline = Date.now() + RUN_BUDGET_MS;
  const total: MaintenanceResult = { orgs: 0, photosDeleted: 0, linksDeleted: 0, sealed: 0, orphans: 0, outboxDeleted: 0, errors: 0 };
  const orgs: DocumentReference[] = await db.collection("orgs").listDocuments();
  for (const org of orgs) {
    const one = await maintainPhotoBoothOrganisation(db, bucket, org.id, nowMillis, mailReady, deadline, hooks);
    for (const key of Object.keys(total) as Array<keyof MaintenanceResult>) total[key] += one[key];
  }
  return total;
}
