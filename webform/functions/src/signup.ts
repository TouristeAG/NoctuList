// Registration links answered on the public page. Mirrors VolunteerPortalService.processSignup,
// registerGuest and finishSignup (Kotlin); devices only step in after their 2 minute grace period, or when a
// claim of ours is older than 5 minutes.
import * as logger from "firebase-functions/logger";
import type { DocumentReference, Firestore } from "firebase-admin/firestore";
import type { Storage } from "firebase-admin/storage";
import {
  SERVER_SOURCE,
  associationName,
  claim,
  guestPortalEnabled,
  institutionSetting,
  isBlankValue,
  isPermanentGuest,
  millisOf,
  minimalGuestProjection,
  minimalProjection,
  portalEnabled,
  sha256,
  touchStatus,
} from "./common";
import { googleLinkAllowed } from "./google";
import { volunteerId } from "./nanoid";
import { parseSignup, type SignupSubmission } from "./validate";
import { activePatch, adminAccounts, noteCard, onRefusedForm, type AccountAdmin } from "./signupReview";

export type PhotoBucket = ReturnType<Storage["bucket"]>;

type Data = Record<string, unknown>;
type Outcome = "CREATED" | "LINKED" | "ALREADY_LINKED" | "INVALID";

const STATUS_SUBMITTED = "SUBMITTED";
const STATUS_REFUSED = "REFUSED";
/** Same cap as the Storage rules for the signup upload. */
const MAX_PHOTO_BYTES = 3 * 1024 * 1024;

/**
 * Only fresh answers. A PROCESSING claim, however old, is left to devices: they judge its age
 * with their own clock, which a server clock ahead of theirs must not overrule.
 */
const isClaimable = (d: Data): boolean => d.status === STATUS_SUBMITTED;
const isBlank = (v: unknown): boolean => typeof v !== "string" || v.trim() === "";
const errorCode = (e: unknown): string => {
  const code = (e as { code?: unknown })?.code;
  return code === undefined ? "" : String(code);
};

export const signupPhotoPath = (orgId: string, formId: string): string =>
  `orgs/${orgId.trim()}/portalSignupPhotos/${formId.trim()}.jpg`;
export const volunteerPhotoPath = (orgId: string, id: string): string =>
  `orgs/${orgId.trim()}/profilePhotos/volunteers/${id.trim()}.jpg`;
/** profilePhotoStoragePath(orgId, GUEST, nanoId) (Kotlin). */
export const guestPhotoPath = (orgId: string, nanoId: string): string =>
  `orgs/${orgId.trim()}/profilePhotos/guests/${nanoId.trim()}.jpg`;
export const portalPhotoPath = (orgId: string, uid: string): string => `orgs/${orgId}/portalPhotos/${uid}.jpg`;
/** A new photo picked in the portal, waiting for the PROFILE request that announces it. */
export const portalUploadPath = (orgId: string, uid: string): string => `orgs/${orgId}/portalPhotoUploads/${uid}.jpg`;

/**
 * Handles one write of `orgs/{orgId}/volunteerSignupForms/{formId}`. The trigger also fires on
 * our own claim and delete, and on device claims: anything but a fresh answer or a refusal is
 * ignored before reading or writing anything (REVIEW and CANCELLED included). A refused form is
 * cleaned without being claimed, even when the portal was turned off since ([accounts]: the login
 * accounts, firebase-admin/auth by default).
 */
export async function onSignupDocument(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  formId: string,
  current: Data | undefined,
  accounts?: AccountAdmin,
): Promise<void> {
  if (current === undefined) return;
  if (current.status === STATUS_REFUSED) {
    await onRefusedForm(db, bucket, accounts ?? adminAccounts(), orgId, formId);
    return;
  }
  if (!isClaimable(current)) return;
  if (!(await portalEnabled(db, orgId))) {
    logger.info("signup skipped", { orgId, formId, reason: "PORTAL_OFF" });
    return;
  }
  // Guest space off: guest registrations wait, like on devices.
  if (current.holderType === "GUEST" && !(await guestPortalEnabled(db, orgId))) {
    logger.info("signup skipped", { orgId, formId, reason: "GUEST_SPACE_OFF" });
    return;
  }
  const ref = db.doc(`orgs/${orgId}/volunteerSignupForms/${formId}`);
  const claimed = await claim(ref, isClaimable);
  if (claimed === null) return;
  let outcome: Outcome;
  try {
    outcome = await processClaimed(db, bucket, orgId, formId, ref, claimed);
  } catch (e) {
    // Left in PROCESSING: a device takes it over once the claim is 5 minutes old.
    // Only the error code is logged; messages can quote document content.
    logger.error("signup failed", { orgId, formId, reason: "FAILED", code: errorCode(e) });
    return;
  }
  // The answer is processed: a failure here must not count it as failed.
  try {
    await touchStatus(db, orgId);
  } catch (e) {
    logger.error("server status not written", { orgId, formId, code: errorCode(e) });
  }
  logger.info("signup processed", { orgId, formId, reason: outcome });
}

async function processClaimed(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  formId: string,
  ref: DocumentReference,
  claimed: Data,
): Promise<Outcome> {
  // Validated as the answer it was, whatever claim it carried.
  const submission = parseSignup(formId, { ...claimed, status: STATUS_SUBMITTED }, orgId);
  if (submission === null) {
    // Unreadable answer: drop it rather than retrying forever.
    await finish(bucket, ref, orgId, formId);
    return "INVALID";
  }
  const photo = await readSignupPhoto(db, bucket, orgId, submission.photoPath);
  if (submission.holderType === "GUEST") {
    const outcome = await registerGuest(db, bucket, orgId, submission, photo);
    await finish(bucket, ref, orgId, formId);
    return outcome;
  }
  const volunteers = await db
    .collection(`orgs/${orgId}/volunteers`)
    .select("email", "portalUid", "profilePhotoPath", "profilePhotoUrl")
    .get();
  let outcome: Outcome;
  let volunteerDocId: string;
  const linkedAlready = volunteers.docs.find((d) => d.get("portalUid") === submission.uid);
  if (linkedAlready !== undefined) {
    volunteerDocId = linkedAlready.id;
    outcome = "ALREADY_LINKED";
  } else {
    const sameEmail = volunteers.docs.find(
      (d) => typeof d.get("email") === "string" &&
        (d.get("email") as string).trim().toLowerCase() === submission.email &&
        isBlank(d.get("portalUid")),
    );
    if (sameEmail !== undefined) {
      // Same person already on the roster: link instead of creating a duplicate profile.
      // Reading the portal still requires verifying this e-mail address, so nothing is published.
      volunteerDocId = await link(db, bucket, orgId, sameEmail.ref, submission, photo);
      outcome = "LINKED";
    } else {
      volunteerDocId = await create(db, bucket, orgId, submission, photo);
      outcome = "CREATED";
    }
  }
  // A form sent from an Intégration card: the card learns its account (best effort, never throws).
  await noteCard(db, orgId, claimed.onboardingPersonId, activePatch(formId, volunteerDocId, Date.now()));
  await finish(bucket, ref, orgId, formId);
  return outcome;
}

/** The signup photo, only when profile photos are on and the file is a JPEG within the size cap. */
async function readSignupPhoto(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  photoPath: string,
): Promise<Buffer | null> {
  // parseSignup only ever returns this form's own path, or "".
  if (photoPath === "") return null;
  if (!(await profilePhotosOn(db, orgId))) return null;
  return readJpeg(bucket, photoPath);
}

export async function profilePhotosOn(db: Firestore, orgId: string): Promise<boolean> {
  return (await institutionSetting(db, orgId, "profile_photos_enabled")).trim().toLowerCase() === "true";
}

/** An uploaded file, only when it is a JPEG within the size cap of the Storage rules. */
export async function readJpeg(bucket: PhotoBucket, photoPath: string): Promise<Buffer | null> {
  const file = bucket.file(photoPath);
  const [exists] = await file.exists();
  if (!exists) return null;
  const [meta] = await file.getMetadata();
  if (meta.contentType !== "image/jpeg" || Number(meta.size) >= MAX_PHOTO_BYTES) return null;
  const [bytes] = await file.download();
  const isJpeg = bytes.length > 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
  return isJpeg && bytes.length < MAX_PHOTO_BYTES ? bytes : null;
}

/** New bytes and metadata: no download token of the uploader's file is carried over. */
export async function saveJpeg(bucket: PhotoBucket, path: string, bytes: Buffer): Promise<void> {
  await bucket.file(path).save(bytes, { contentType: "image/jpeg", resumable: false });
}

async function link(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  ref: DocumentReference,
  submission: SignupSubmission,
  photo: Buffer | null,
): Promise<string> {
  const linked = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    // Linked by someone else since the scan: leave the answer for a later retry.
    if (!snap.exists || !isBlank(snap.get("portalUid"))) return null;
    tx.update(ref, { portalEnabled: true, portalUid: submission.uid, lastModified: Date.now(), sourceDeviceId: SERVER_SOURCE });
    return snap.data() as Data;
  });
  if (linked === null) throw Object.assign(new Error("link conflict"), { code: "LINK_CONFLICT" });
  // Only a roster entry without any photo gets the one from the form.
  if (photo === null || !isBlank(linked.profilePhotoPath) || !isBlank(linked.profilePhotoUrl)) return ref.id;
  const path = volunteerPhotoPath(orgId, ref.id);
  await saveJpeg(bucket, path, photo);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank(snap.get("profilePhotoPath")) || !isBlank(snap.get("profilePhotoUrl"))) return;
    tx.update(ref, { profilePhotoPath: path, lastModified: Date.now(), sourceDeviceId: SERVER_SOURCE });
  });
  return ref.id;
}

async function create(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  submission: SignupSubmission,
  photo: Buffer | null,
): Promise<string> {
  const id = volunteerId();
  let profilePhotoPath = "";
  if (photo !== null) {
    profilePhotoPath = volunteerPhotoPath(orgId, id);
    await saveJpeg(bucket, profilePhotoPath, photo);
    await saveJpeg(bucket, portalPhotoPath(orgId, submission.uid), photo);
  }
  const lastName = submission.lastName.toUpperCase();
  const now = Date.now();
  // Exactly the keys of GitLiveFirestoreGateway.volunteerToMap; blank photo fields are omitted.
  const volunteer: Data = {
    id,
    name: submission.firstName,
    lastNameAbbreviation: lastName,
    email: submission.email,
    phone: submission.phone,
    dateOfBirth: submission.dateOfBirth,
    gender: submission.gender,
    currentRank: null,
    isActive: true,
    lastShiftDate: null,
    lastModified: now,
    nfcCardUid: "",
    nfcCardUidHash: "",
    isAdmin: false,
    ...(profilePhotoPath !== "" ? { profilePhotoPath } : {}),
    portalEnabled: true,
    portalUid: submission.uid,
  };
  const [currency, association, qrEnabled] = await Promise.all([
    institutionSetting(db, orgId, "currency_code"),
    associationName(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_qr_enabled"),
  ]);
  const projection = minimalProjection({
    firstName: submission.firstName,
    lastName,
    email: submission.email,
    phone: submission.phone,
    dateOfBirth: submission.dateOfBirth,
    gender: submission.gender,
    photoVersion: profilePhotoPath !== "" ? sha256(profilePhotoPath).slice(0, 16) : "",
    currency: currency.trim().toUpperCase(),
    association,
  }, now);
  const batch = db.batch();
  batch.create(db.doc(`orgs/${orgId}/volunteers/${id}`), volunteer);
  batch.set(db.doc(`orgs/${orgId}/volunteerPortal/${submission.uid}`), projection);
  if (qrEnabled.trim() !== "false") {
    batch.set(db.doc(`orgs/${orgId}/volunteerPortalQr/${submission.uid}`), {
      schema: 1,
      payload: id,
      name: `${submission.firstName} ${lastName}`.trim(),
    });
  }
  await batch.commit();
  return id;
}

/**
 * registerGuest (Kotlin): links the permanent guest of the same address that has no account yet,
 * else creates one (no invitations, no discount, the venue of the link).
 */
async function registerGuest(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  submission: SignupSubmission,
  photo: Buffer | null,
): Promise<Outcome> {
  const all = await db
    .collection(`orgs/${orgId}/guests`)
    .select("email", "portalUid", "isTemporaryGuest", "isVolunteerBenefit")
    .get();
  const permanents = all.docs.filter(isPermanentGuest);
  if (permanents.some((d) => d.get("portalUid") === submission.uid)) return "ALREADY_LINKED";
  const sameEmail = permanents.find(
    (d) => typeof d.get("email") === "string" &&
      (d.get("email") as string).trim().toLowerCase() === submission.email &&
      isBlank(d.get("portalUid")),
  );
  if (sameEmail !== undefined) {
    // Reading the portal still requires verifying this e-mail address, so nothing is published.
    await linkGuest(db, bucket, orgId, sameEmail.ref, submission, photo);
    return "LINKED";
  }
  await createGuest(db, bucket, orgId, submission, photo);
  return "CREATED";
}

async function linkGuest(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  ref: DocumentReference,
  submission: SignupSubmission,
  photo: Buffer | null,
): Promise<void> {
  const linked = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    // Linked by someone else since the scan: leave the answer for a later retry.
    if (!snap.exists || !isBlank(snap.get("portalUid")) || !isPermanentGuest(snap)) return null;
    tx.update(ref, {
      portalEnabled: true,
      portalUid: submission.uid,
      lastModified: Math.max(Date.now(), (millisOf(snap.get("lastModified")) ?? 0) + 1),
      sourceDeviceId: SERVER_SOURCE,
    });
    return snap.data() as Data;
  });
  if (linked === null) throw Object.assign(new Error("link conflict"), { code: "LINK_CONFLICT" });
  // Only a guest without any photo gets the one from the form.
  if (photo === null || !isBlank(linked.profilePhotoPath) || !isBlank(linked.profilePhotoUrl)) return;
  const path = guestPhotoPath(orgId, ref.id);
  await saveJpeg(bucket, path, photo);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || !isBlank(snap.get("profilePhotoPath")) || !isBlank(snap.get("profilePhotoUrl"))) return;
    tx.update(ref, {
      profilePhotoPath: path,
      lastModified: Math.max(Date.now(), (millisOf(snap.get("lastModified")) ?? 0) + 1),
      sourceDeviceId: SERVER_SOURCE,
    });
  });
}

async function createGuest(
  db: Firestore,
  bucket: PhotoBucket,
  orgId: string,
  submission: SignupSubmission,
  photo: Buffer | null,
): Promise<void> {
  const nanoId = volunteerId();
  // §6.3: a volunteer of the same account with a photo keeps the shared portal photo.
  const sameAccount = await db.collection(`orgs/${orgId}/volunteers`).where("portalUid", "==", submission.uid).get();
  const volunteerOwnsPhoto = sameAccount.docs.some(
    (d) => !isBlankValue(d.get("profilePhotoPath")) || !isBlankValue(d.get("profilePhotoUrl")),
  );
  let profilePhotoPath = "";
  if (photo !== null) {
    profilePhotoPath = guestPhotoPath(orgId, nanoId);
    await saveJpeg(bucket, profilePhotoPath, photo);
    if (!volunteerOwnsPhoto) await saveJpeg(bucket, portalPhotoPath(orgId, submission.uid), photo);
  }
  const lastName = submission.lastName.toUpperCase();
  const now = Date.now();
  // Exactly the keys of GitLiveFirestoreGateway.guestToMap; blank photo fields are omitted.
  const guest: Data = {
    nanoId,
    name: submission.firstName,
    lastNameAbbreviation: lastName,
    email: submission.email,
    phone: submission.phone,
    invitations: 0,
    venueName: submission.venueName,
    notes: "",
    isVolunteerBenefit: false,
    volunteerId: null,
    lastModified: now,
    isTemporaryGuest: false,
    temporaryArtistName: "",
    temporaryEventDate: null,
    temporaryContactPhone: "",
    temporaryVenueName: "",
    temporaryContactEmail: "",
    temporaryPortalEmail: "",
    temporaryAccessIds: "",
    temporaryEntryValidatedAt: 0,
    temporaryEntryValidatedBy: "",
    nfcCardUid: "",
    nfcCardUidHash: "",
    isAdmin: false,
    barDiscountPercent: 0,
    portalEnabled: true,
    portalUid: submission.uid,
    portalGoogleEmail: "",
    portalGoogleUid: "",
    portalGoogleLinkedBy: "",
    ...(profilePhotoPath !== "" ? { profilePhotoPath } : {}),
  };
  const [currency, association, qrEnabled, googleAllowed] = await Promise.all([
    institutionSetting(db, orgId, "currency_code"),
    associationName(db, orgId),
    institutionSetting(db, orgId, "volunteer_portal_qr_enabled"),
    googleLinkAllowed(db, orgId),
  ]);
  const projection = minimalGuestProjection({
    firstName: submission.firstName,
    lastName,
    email: submission.email,
    phone: submission.phone,
    venueName: submission.venueName,
    photoVersion: profilePhotoPath !== "" && !volunteerOwnsPhoto ? sha256(profilePhotoPath).slice(0, 16) : "",
    currency: currency.trim().toUpperCase(),
    association,
    googleLinkAllowed: googleAllowed,
  }, now);
  const batch = db.batch();
  batch.create(db.doc(`orgs/${orgId}/guests/${nanoId}`), guest);
  batch.set(db.doc(`orgs/${orgId}/guestPortal/${submission.uid}`), projection);
  // GuestPortalQrDocument.build: never for an admin guest (a new one never is).
  if (qrEnabled.trim() !== "false") {
    batch.set(db.doc(`orgs/${orgId}/guestPortalQr/${submission.uid}`), {
      schema: 1,
      payload: nanoId,
      name: `${submission.firstName} ${lastName}`.trim(),
    });
  }
  await batch.commit();
}

/** Removes the form's own upload, if any, then the answer itself. */
async function finish(bucket: PhotoBucket, ref: DocumentReference, orgId: string, formId: string): Promise<void> {
  await bucket.file(signupPhotoPath(orgId, formId)).delete({ ignoreNotFound: true }).catch(() => undefined);
  await ref.delete();
}
