// Cloud Functions of the volunteer portal: Firestore triggers, never retried, the hourly PhotoBooth task
// (photobooth.ts), the Intégration check every 15 minutes (onboardingCheck.ts) and one public HTTP endpoint, the
// Intégration reception link (onboardingHook.ts), reached through the site's `/h/**` rewrite.
import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import * as logger from "firebase-functions/logger";
import { onDocumentCreated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { defineInt, defineSecret, defineString } from "firebase-functions/params";
import type { MailTransport } from "./mail";
import { DEFAULT_MAIL_LIMITS, mailLimitsOf } from "./mailQuota";
import { onRequestDocument } from "./requests";
import { onSignupDocument } from "./signup";
import { adminAccounts } from "./signupReview";
import { onOutboxDocument } from "./outbox";
import { onGoogleClaimDocument, type EmailAccount } from "./google";
import { onApprovalCreated } from "./approvals";
import { mailIsConfigured, runPhotoBoothMaintenance } from "./photobooth";
import { hookProbeUrl, runOnboardingCheck } from "./onboardingCheck";
import { handleHook } from "./onboardingHook";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onRequest } from "firebase-functions/v2/https";

export { cleanName, cleanPhone, cleanEmail, parseSignup, parseRequest, parseGoogleClaim } from "./validate";
export type { SignupSubmission, PortalRequest, PortalRequestType, PortalGoogleClaim, PortalGoogleClaimType } from "./validate";
export { buildQrMail, buildCertificateMail, certificateFileName, parseMailTemplate, safeRecipient, sendMail, sendRawMail, smtpOptions } from "./mail";
export type { MailMode, MailTemplate, MailTransport, SendResult, OutgoingMail, QrMail, RawOutgoingMail, SmtpClient } from "./mail";
export { parseOutbox, rewriteHeaders, onOutboxDocument, MAX_RAW_LENGTH } from "./outbox";
export { delegatedToken, gmailSendRaw, MailSendError } from "./workspace";
export { parseTemplate } from "./certificate";
export type { CertificateTemplate, ResolvedParagraph, ResolvedRun } from "./certificate";
export { layoutParagraphs, renderCertificatePdf } from "./certificatePdf";
export type { LaidLine, LaidSegment, CertificatePdfInput } from "./certificatePdf";
export { parseApproval, onApprovalCreated, MAX_TEXT_JSON, MAX_SIGNER_IMAGE } from "./approvals";
export type { Approval, ApprovalCommon } from "./approvals";
export { domainAllowed, parseDomains } from "./google";
export { parseAutoDelete, autoDeleteCutoff, mailIsConfigured, runPhotoBoothMaintenance, maintainPhotoBoothOrganisation, removeDownloadTokens } from "./photobooth";
export { touchStatus } from "./common";
export { DEFAULT_MAIL_LIMITS, MAIL_QUOTA_PATH, mailLimitsOf, takeMailSlot } from "./mailQuota";
export type { MailLimits } from "./mailQuota";
export { adminAccounts, activePatch, refusedPatch, noteCard, refusedAccountVerdict, refusedFacts, onRefusedForm } from "./signupReview";
export type { AccountInfo, AccountAdmin, RefusedFacts, AccountVerdict } from "./signupReview";
export {
  ONBOARDING_LIMITS, ONBOARDING_NAME_MAX, idTrim, idBlank, fold, cleanValue, cleanAnswer, cleanErrorCode,
  responseDocId, questionFieldId, isTimestamp, rowHash, tableResponseIds, sheetResponseIds, tableIsTimestamped,
  parseTimestamp, tableBatch, responsesAfterCursor, cursorAfter, recogniseTarget, fieldsForSource, answersToFields,
  importOrder, personDoc, formSourceFromMap, intakeFromMap, onboardingSourceKey, sourceKeyOf, usableCursor,
  fieldsFromMap, fieldsToMap, isDeviceSharedFailure, intakeAfterFailure, intakeAfterImport, recordIntake, syncFields,
  importResponses, visibleText, questionsWithNew, appendSourceQuestions, SERVER_SHARED_FAILURES,
} from "./onboarding";
export {
  ONBOARDING_SCOPES, GOOGLE_TIMEOUT_MS, GOOGLE_MAX_BYTES, CHECK_CONCURRENCY, CHECK_BUDGET_MS, CHECK_HARD_STOP_MS,
  OnboardingTokenError, resetOnboardingGoogle, runtimeAccount, scopedToken, googleGet, googleErrorCode, archiveCutoff,
  SERVER_OWN_FAILURES, serverFailureRoute, serverCheckCodeApplies,
  checkOrganisation, runOnboardingCheck, HOOK_PROBE_TIMEOUT_MS, hookProbeUrl, probeHook,
} from "./onboardingCheck";
export type { GoogleDeps, CheckOutcome } from "./onboardingCheck";
export {
  STATUS_TOO_BIG, STATUS_DEADLINE, JsonNumber, parseJsonKeepingNumbers, parseSheetMeta, parseSheetValues, parseSheetSerials,
  javaUrlEncode, readSheet, FORMS_CURSOR_MARGIN_MS, FORMS_READ_MAX_PAGES, FORMS_READ_MAX_CHARS, parseFormsForm,
  parseFormsResponses, parseFormsTime, formsBatch, readForm,
} from "./onboardingReaders";
export type { TextReply, TextGet, ReadOutcome, SheetMeta, FormsForm, FormsPage } from "./onboardingReaders";
export { sheetZone, zoneOf, localToEpoch } from "./zones";
export { HOOK_MAX_BYTES, HOOK_PROBE_PATH, HOOK_PER_HOUR, HOOK_NEW_QUESTIONS_PER_HOUR, parseHookPath, tokenMatches, parseMultipart, parseHookBody, takeHookSlot, handleHook } from "./onboardingHook";
export type { HookSubmission, HookRequest } from "./onboardingHook";
export type {
  OnboardingKind, OnboardingSourceKind, OnboardingTarget, OnboardingQuestion, RawResponse, ImportBatch, FieldDoc,
  FormSource, Intake, ImportOutcome,
} from "./onboarding";

const REGION = defineString("REGION", { default: "europe-west1" });
/** The association's Gmail address that sends the QR e-mails. */
const GMAIL_USER = defineString("GMAIL_USER");
/** "app_password" (Gmail SMTP) or "workspace" (Gmail API with domain-wide delegation, no password). */
const MAIL_MODE = defineString("MAIL_MODE", { default: "app_password" });
/** Workspace mode: From address, blank for GMAIL_USER. Must be a send-as alias of GMAIL_USER, else Gmail rewrites From. */
const MAIL_FROM = defineString("MAIL_FROM", { default: "" });
/** Workspace mode: the delegated noctulist-mail@<project>.iam.gserviceaccount.com. */
const MAIL_SA = defineString("MAIL_SA", { default: "" });
/** Project-wide cap on the mails the functions send (outbox, portal QR codes, certificates). */
const MAIL_PER_HOUR = defineInt("MAIL_PER_HOUR", { default: DEFAULT_MAIL_LIMITS.perHour });
const MAIL_PER_DAY = defineInt("MAIL_PER_DAY", { default: DEFAULT_MAIL_LIMITS.perDay });
/** App password of that account (Secret Manager), bound to the request function only. */
const GMAIL_APP_PASSWORD = defineSecret("GMAIL_APP_PASSWORD");

function transport(db: Firestore): MailTransport {
  return {
    db,
    mode: () => {
      const mode = MAIL_MODE.value().trim().toLowerCase();
      if (mode === "workspace" || mode === "app_password") return mode;
      logger.warn("unknown MAIL_MODE, using app_password", { length: mode.length });
      return "app_password";
    },
    user: () => GMAIL_USER.value(),
    from: () => MAIL_FROM.value(),
    sa: () => MAIL_SA.value(),
    // Not read in workspace mode, where the app writes "unused".
    password: () => GMAIL_APP_PASSWORD.value(),
    limits: () => mailLimitsOf(MAIL_PER_HOUR.value(), MAIL_PER_DAY.value()),
  };
}

/** Initialised on first use, so importing this module (unit tests) has no side effect. */
function admin() {
  // firebase-functions may hold a named app of its own: look for the default one.
  if (!getApps().some((app) => app.name === "[DEFAULT]")) initializeApp();
  return { db: getFirestore(), bucket: getStorage().bucket() };
}

/**
 * The e-mail account of a roster address (adminMatchUnopened). Needs roles/firebaseauth.viewer on
 * the account the functions run as; without it the lookup fails and the claim stays NO_MATCH.
 */
async function findEmailAccount(email: string): Promise<EmailAccount | null> {
  try {
    const user = await getAuth().getUserByEmail(email);
    return { uid: user.uid, password: user.providerData.some((p) => p.providerId === "password") };
  } catch (e) {
    const code = String((e as { code?: unknown })?.code ?? "");
    if (code !== "auth/user-not-found") logger.error("account lookup failed", { code });
    return null;
  }
}

export const onSignupWritten = onDocumentWritten(
  { document: "orgs/{orgId}/volunteerSignupForms/{formId}", region: REGION, retry: false },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db, bucket } = admin();
    await onSignupDocument(db, bucket, event.params.orgId, event.params.formId, after.data(), adminAccounts());
  },
);

export const onPortalRequestWritten = onDocumentWritten(
  {
    document: "orgs/{orgId}/portalRequests/{requestId}",
    region: REGION,
    retry: false,
    // Room for the SMTP timeouts (mail.ts) and the Firestore work around them.
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD],
  },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db, bucket } = admin();
    const mail = transport(db);
    await onRequestDocument(db, bucket, mail, event.params.orgId, event.params.requestId, after.data());
  },
);

/** Certificates an admin approved or generated: rendered and mailed once (approvals.ts). */
export const onCertificateApprovalCreated = onDocumentCreated(
  {
    document: "orgs/{orgId}/certificateApprovals/{approvalId}",
    region: REGION,
    retry: false,
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD],
  },
  async (event) => {
    const snap = event.data;
    if (!snap?.exists) return;
    const { db } = admin();
    await onApprovalCreated(db, transport(db), event.params.orgId, event.params.approvalId, snap.data());
  },
);

/** QR e-mails from devices without a Gmail account of their own (SiteMailRelay, Kotlin). */
export const onMailOutboxWritten = onDocumentWritten(
  {
    document: "orgs/{orgId}/mailOutbox/{mailId}",
    region: REGION,
    retry: false,
    timeoutSeconds: 120,
    secrets: [GMAIL_APP_PASSWORD],
  },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db } = admin();
    const mail = transport(db);
    await onOutboxDocument(db, mail, event.params.orgId, event.params.mailId, after.data());
  },
);

/** Google account links claimed by the portal page after a Google sign-in. */
export const onPortalGoogleClaimWritten = onDocumentWritten(
  { document: "orgs/{orgId}/portalGoogleClaims/{googleUid}", region: REGION, retry: false },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists) return;
    const { db } = admin();
    await onGoogleClaimDocument(db, event.params.orgId, event.params.googleUid, after.data(), findEmailAccount);
  },
);

/** Automatic deletion, ended links, download tokens and orphan files of the PhotoBooth (photobooth.ts). */
export const photoBoothHourly = onSchedule(
  {
    schedule: "every 60 minutes",
    region: REGION,
    timeoutSeconds: 300,
    retryCount: 0,
    // Read only to tell the app whether e-mail is set up (mailIsConfigured).
    secrets: [GMAIL_APP_PASSWORD],
  },
  async () => {
    const { db, bucket } = admin();
    const result = await runPhotoBoothMaintenance(db, bucket, Date.now(), mailIsConfigured(transport(db)));
    logger.info("photobooth hourly done", result);
  },
);

/**
 * The Intégration space's server check (onboardingCheck.ts): the server note, old archives and, where
 * `onboarding_server_check` is on, new responses of the linked Google Form or Sheet. Not public: only the scheduler
 * calls it.
 */
export const onboardingCheck = onSchedule(
  // 512 MiB: a first read of a large form can hold tens of MB of text.
  { schedule: "every 15 minutes", region: REGION, timeoutSeconds: 300, retryCount: 0, memory: "512MiB" },
  async () => {
    const { db } = admin();
    // The reception link's own address, probed once per run so the app knows whether it answers publicly.
    const hookUrl = hookProbeUrl(process.env);
    const result = await runOnboardingCheck(db, Date.now(), { fetch, now: Date.now, hookUrl });
    logger.info("onboarding check done", result);
  },
);

/** Firestore only: the reception link needs no Storage bucket. */
function firestore(): Firestore {
  if (!getApps().some((app) => app.name === "[DEFAULT]")) initializeApp();
  return getFirestore();
}

/**
 * The Intégration reception link (onboardingHook.ts): `POST /h/{orgId}/{token}` from Tally, Typeform, Jotform or a
 * website. Public by necessity (form tools cannot sign in); the token in the path is the only key, and neither the URL
 * nor the body is ever logged here. No CORS: a browser page cannot read the answer.
 */
export const onboardingHook = onRequest(
  // concurrency 20: the framework reads and inflates a body before this code runs; fewer requests per instance bound
  // that memory.
  { region: REGION, invoker: "public", cors: false, maxInstances: 3, concurrency: 20, timeoutSeconds: 30 },
  async (req, res) => {
    const result = await handleHook(
      firestore(),
      { method: req.method, path: req.path, contentType: String(req.get("content-type") ?? ""), rawBody: req.rawBody },
      Date.now(),
    );
    res.set("Cache-Control", "no-store");
    res.set("Content-Type", "application/json; charset=utf-8");
    res.set("X-Content-Type-Options", "nosniff");
    if (result.status === 405) res.set("Allow", "POST");
    res.status(result.status).send(result.body);
  },
);
