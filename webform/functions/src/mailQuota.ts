// Project-wide cap on the e-mails the functions send through the association's account (outbox relay,
// portal QR codes, certificates). It limits what a misused team device or a leaked device session can
// send, and keeps the Gmail account below the limits that get it suspended.
import type { Firestore } from "firebase-admin/firestore";

export interface MailLimits {
  perHour: number;
  perDay: number;
}

export const DEFAULT_MAIL_LIMITS: MailLimits = { perHour: 100, perDay: 400 };

/** One counter for the whole project. Clients can neither read nor write projectConfig. */
export const MAIL_QUOTA_PATH = "projectConfig/mailQuota";

const HOUR = 3_600_000;
const DAY = 24 * HOUR;

/** Deployment values as limits: anything but a positive number keeps the default, decimals are cut. */
export function mailLimitsOf(perHour: number, perDay: number): MailLimits {
  const valid = (v: number, fallback: number) => (Number.isFinite(v) && v >= 1 ? Math.floor(v) : fallback);
  return { perHour: valid(perHour, DEFAULT_MAIL_LIMITS.perHour), perDay: valid(perDay, DEFAULT_MAIL_LIMITS.perDay) };
}

const count = (v: unknown): number => (typeof v === "number" && Number.isFinite(v) && v >= 0 ? v : 0);

/**
 * Takes one slot for a mail sent at [now], in UTC hours and days. False once the hour or the day is
 * full: nothing is counted then. A counter of another shape starts again from zero.
 */
export async function takeMailSlot(db: Firestore, now: number, limits: MailLimits): Promise<boolean> {
  const ref = db.doc(MAIL_QUOTA_PATH);
  const hourStart = Math.floor(now / HOUR) * HOUR;
  const dayStart = Math.floor(now / DAY) * DAY;
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const d = (snap.exists ? snap.data() : undefined) ?? {};
    const hourCount = d.hourStart === hourStart ? count(d.hourCount) : 0;
    const dayCount = d.dayStart === dayStart ? count(d.dayCount) : 0;
    if (hourCount >= limits.perHour || dayCount >= limits.perDay) return false;
    tx.set(ref, { hourStart, hourCount: hourCount + 1, dayStart, dayCount: dayCount + 1 });
    return true;
  });
}
