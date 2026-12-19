// Account requests waiting for validation (Intégration, Part 3). A validated form (REVIEW to SUBMITTED) is processed
// by signup.ts like any answer, which then marks the card here; a refused form (REFUSED) is never claimed: it is
// cleaned directly, and its login account is deleted only when every condition of refusedAccountVerdict holds.
import { getAuth } from "firebase-admin/auth";
import type { Firestore } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { millisOf, stringOf } from "./common";
import { signupPhotoPath, type PhotoBucket } from "./signup";

type Data = Record<string, unknown>;

export interface AccountInfo { email: string; createdAt: number; providers: string[] }
export interface AccountAdmin { get(uid: string): Promise<AccountInfo | null>; remove(uid: string): Promise<void> }

const STATUS_REFUSED = "REFUSED";
const CARD_ID = /^[A-Za-z0-9_-]{1,64}$/;
/** More organisations than this: the scan is not attempted and the account stays. */
const MAX_ORGS = 200;
const PORTAL_PAGES = ["volunteerPortal", "guestPortal", "temporaryGuestPortal", "guestListPortal"];

const errorCode = (e: unknown): string => {
  const code = (e as { code?: unknown })?.code;
  return code === undefined ? "" : String(code);
};

/**
 * firebase-admin/auth. A missing user is null; removing a missing user succeeds. [AccountInfo.createdAt] comes from
 * `metadata.creationTime`, which Firebase gives to the second: it is rounded down, so the comparison with the form's
 * creation time can only ever keep an account, never delete an older one.
 */
export function adminAccounts(): AccountAdmin {
  return {
    async get(uid) {
      try {
        const user = await getAuth().getUser(uid);
        const created = Date.parse(user.metadata.creationTime);
        return {
          email: user.email ?? "",
          createdAt: Number.isFinite(created) ? created : 0,
          providers: user.providerData.map((p) => p.providerId),
        };
      } catch (e) {
        if (errorCode(e) === "auth/user-not-found") return null;
        throw e;
      }
    },
    async remove(uid) {
      try {
        await getAuth().deleteUser(uid);
      } catch (e) {
        if (errorCode(e) !== "auth/user-not-found") throw e;
      }
    },
  };
}

function accountPatch(state: string, formId: string, volunteerId: string, now: number): Record<string, unknown> {
  return { noctulist: { state, formId, volunteerId, at: now, uid: "" }, lastModified: now };
}

/** The card once the form created or linked its volunteer (the `accountPatches` vectors). */
export function activePatch(formId: string, volunteerId: string, now: number): Record<string, unknown> {
  return accountPatch("ACTIVE", formId, volunteerId, now);
}

/** The card once its form was refused (the `accountPatches` vectors). */
export function refusedPatch(formId: string, now: number): Record<string, unknown> {
  return accountPatch("REFUSED", formId, "", now);
}

/**
 * Merges [patch] into the card when it exists with status ACTIVE or ARCHIVED. Never creates, never throws.
 * Like the devices, a card whose stored account names another form is left alone.
 */
export async function noteCard(db: Firestore, orgId: string, personId: unknown, patch: Record<string, unknown>): Promise<boolean> {
  if (typeof personId !== "string" || !CARD_ID.test(personId)) return false;
  const formId = stringOf((patch.noctulist as Data | undefined)?.formId);
  const ref = db.doc(`orgs/${orgId}/onboardingPeople/${personId}`);
  try {
    return await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) return false;
      const status = snap.get("status");
      if (status !== "ACTIVE" && status !== "ARCHIVED") return false;
      const stored = snap.get("noctulist") as Data | undefined;
      const storedForm = stringOf(stored?.formId).trim();
      if (storedForm !== "" && storedForm !== formId) return false;
      tx.update(ref, patch);
      return true;
    });
  } catch (e) {
    logger.error("card not written", { orgId, formId, code: errorCode(e) });
    return false;
  }
}

export interface RefusedFacts { status: string; guest: boolean; reviewRequired: boolean; formCreatedAt: number; formEmail: string; uid: string;
  account: AccountInfo | null; linked: boolean; otherForm: boolean; unsure: boolean }
export type AccountVerdict = "DELETE" | "KEEP_NOT_REFUSED" | "KEEP_NO_ACCOUNT" | "KEEP_PROVIDER" | "KEEP_EMAIL" | "KEEP_OLDER" | "KEEP_LINKED" | "KEEP_OTHER_FORM" | "KEEP_UNSURE";

const cleanEmail = (v: string): string => v.trim().toLowerCase();

/** Whether a refused form's login account may be deleted. The first condition that fails keeps it. */
export function refusedAccountVerdict(f: RefusedFacts): AccountVerdict {
  if (f.status !== STATUS_REFUSED || f.guest || !f.reviewRequired) return "KEEP_NOT_REFUSED";
  if (f.unsure) return "KEEP_UNSURE";
  if (f.account === null) return "KEEP_NO_ACCOUNT";
  if (f.account.providers.length !== 1 || f.account.providers[0] !== "password") return "KEEP_PROVIDER";
  const email = cleanEmail(f.account.email);
  if (email === "" || email !== cleanEmail(f.formEmail)) return "KEEP_EMAIL";
  if (f.formCreatedAt <= 0 || f.account.createdAt < f.formCreatedAt) return "KEEP_OLDER";
  if (f.linked) return "KEEP_LINKED";
  if (f.otherForm) return "KEEP_OTHER_FORM";
  return "DELETE";
}

/** Whether the scan of every organisation must run: only for a refused review form with an account to judge. */
const worthScanning = (f: RefusedFacts): boolean =>
  f.status === STATUS_REFUSED && !f.guest && f.reviewRequired && f.account !== null && !f.unsure;

async function readRefused(
  db: Firestore,
  accounts: AccountAdmin,
  orgId: string,
  formId: string,
): Promise<{ facts: RefusedFacts; personId: unknown }> {
  const snap = await db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`).get();
  const d: Data = snap.exists ? (snap.data() as Data) : {};
  const facts: RefusedFacts = {
    status: stringOf(d.status),
    guest: d.holderType === "GUEST",
    reviewRequired: d.reviewRequired === true,
    formCreatedAt: snap.exists && snap.createTime ? millisOf(snap.createTime) ?? 0 : 0,
    formEmail: stringOf(d.email),
    uid: stringOf(d.submittedUid).trim(),
    account: null,
    linked: false,
    otherForm: false,
    unsure: false,
  };
  if (facts.status !== STATUS_REFUSED || facts.uid === "") return { facts, personId: d.onboardingPersonId };
  try {
    facts.account = await accounts.get(facts.uid);
  } catch {
    facts.unsure = true;
  }
  if (worthScanning(facts)) await scanOrganisations(db, orgId, formId, facts);
  return { facts, personId: d.onboardingPersonId };
}

/** Sets [facts.linked], [facts.otherForm], or [facts.unsure] on any failed read or more than [MAX_ORGS]. */
async function scanOrganisations(db: Firestore, orgId: string, formId: string, facts: RefusedFacts): Promise<void> {
  const uid = facts.uid;
  try {
    const orgs = await db.collection("orgs").listDocuments();
    if (orgs.length > MAX_ORGS) {
      facts.unsure = true;
      return;
    }
    for (const org of orgs) {
      const base = `orgs/${org.id}`;
      // members/{uid}: the login also runs a team device (admins included), see memberPath in the rules.
      const [volunteer, guest, forms, member, ...pages] = await Promise.all([
        db.collection(`${base}/volunteers`).where("portalUid", "==", uid).limit(1).get(),
        db.collection(`${base}/guests`).where("portalUid", "==", uid).limit(1).get(),
        db.collection(`${base}/volunteerSignupForms`).where("submittedUid", "==", uid).limit(2).get(),
        db.doc(`${base}/members/${uid}`).get(),
        ...PORTAL_PAGES.map((p) => db.doc(`${base}/${p}/${uid}`).get()),
      ]);
      if (!volunteer.empty || !guest.empty || member.exists || pages.some((p) => p.exists)) facts.linked = true;
      if (forms.docs.some((f) => !(org.id === orgId && f.id === formId))) facts.otherForm = true;
    }
  } catch {
    facts.unsure = true;
  }
}

/** Re-reads the form and gathers what refusedAccountVerdict judges. Never throws for the account or the scan. */
export async function refusedFacts(db: Firestore, accounts: AccountAdmin, orgId: string, formId: string): Promise<RefusedFacts> {
  return (await readRefused(db, accounts, orgId, formId)).facts;
}

/**
 * Cleans a refused form without ever claiming it, safe to run twice: the login account when the verdict is DELETE,
 * then the card, the photo and the document. Anything but a refused review form is left untouched. On an error the
 * document stays for a device to clean.
 */
export async function onRefusedForm(
  db: Firestore,
  bucket: PhotoBucket,
  accounts: AccountAdmin,
  orgId: string,
  formId: string,
): Promise<AccountVerdict> {
  let verdict: AccountVerdict = "KEEP_UNSURE";
  try {
    const { facts, personId } = await readRefused(db, accounts, orgId, formId);
    verdict = refusedAccountVerdict(facts);
    if (verdict === "KEEP_NOT_REFUSED") {
      logger.info("signup refused", { orgId, formId, reason: verdict });
      return verdict;
    }
    if (verdict === "DELETE") await accounts.remove(facts.uid);
    await noteCard(db, orgId, personId, refusedPatch(formId, Date.now()));
    await bucket.file(signupPhotoPath(orgId, formId)).delete({ ignoreNotFound: true });
    const ref = db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`);
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists && snap.get("status") === STATUS_REFUSED) tx.delete(ref);
    });
  } catch (e) {
    logger.error("signup refused", { orgId, formId, reason: verdict, code: errorCode(e) });
    return verdict;
  }
  logger.info("signup refused", { orgId, formId, reason: verdict });
  return verdict;
}
