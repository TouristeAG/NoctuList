package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.onboarding.google.GoogleFormsReader
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.ReadResult
import com.eventmanager.app.onboarding.google.sheetRefOf

/** What this device can do with the linked form. */
enum class CheckAbility { CAN_CHECK, NO_SOURCE, SERVER_ONLY, NO_GOOGLE_HERE, CONSENT_NEEDED }

/** Google scopes a device needs to read a source of [kind]; none for the kinds a device never reads. */
fun scopesFor(kind: OnboardingSourceKind): List<String> = when (kind) {
    OnboardingSourceKind.GOOGLE_FORMS -> listOf(
        InstitutionGoogleWebOAuth.SCOPE_FORMS_BODY_READONLY,
        InstitutionGoogleWebOAuth.SCOPE_FORMS_RESPONSES_READONLY,
    )
    OnboardingSourceKind.GOOGLE_SHEETS -> listOf(InstitutionGoogleWebOAuth.SCOPE_SHEETS_READONLY)
    else -> emptyList()
}

/**
 * [consentRefused]: a read of this very source on this device answered `NO_CONSENT`. That answer is the only sign
 * that consent is missing: the stored granted set is never trusted (a later sign-in can change it either way).
 */
fun checkAbility(source: OnboardingFormSource?, googleSupported: Boolean, consentRefused: Boolean): CheckAbility = when {
    source == null -> CheckAbility.NO_SOURCE
    source.kind == OnboardingSourceKind.WEBHOOK -> CheckAbility.SERVER_ONLY
    source.kind != OnboardingSourceKind.GOOGLE_FORMS && source.kind != OnboardingSourceKind.GOOGLE_SHEETS -> CheckAbility.NO_SOURCE
    !googleSupported -> CheckAbility.NO_GOOGLE_HERE
    consentRefused -> CheckAbility.CONSENT_NEEDED
    else -> CheckAbility.CAN_CHECK
}

/** Minimum age of the last check before opening the board checks again by itself. */
const val ONBOARDING_AUTO_CHECK_MS = 120_000L

/** True when no check was ever made, or the last one is more than [ONBOARDING_AUTO_CHECK_MS] old. */
fun shouldAutoCheck(lastCheckAt: Long, now: Long): Boolean =
    lastCheckAt <= 0L || now - lastCheckAt > ONBOARDING_AUTO_CHECK_MS

sealed interface CheckStatus {
    /** No linked form. */
    data object Hidden : CheckStatus
    data object Running : CheckStatus
    data class Done(val at: Long, val created: Int) : CheckStatus
    data class Failed(val code: String) : CheckStatus
    data object Never : CheckStatus

    /** Reception link, nothing received yet. */
    data object WaitingForFirstAnswer : CheckStatus
    data object ConsentNeeded : CheckStatus
}

/**
 * What the board says about the form. A check counts whoever made it (another device, the server), as long as the
 * intake is not marked as another form's. This device's own refusal for missing consent comes first: it is newer
 * than any stored check, and the device cannot check until consent is given.
 */
fun checkStatus(source: OnboardingFormSource?, intake: OnboardingIntake?, ability: CheckAbility, running: Boolean): CheckStatus {
    if (source == null) return CheckStatus.Hidden
    if (running) return CheckStatus.Running
    if (ability == CheckAbility.CONSENT_NEEDED) return CheckStatus.ConsentNeeded
    val mine = intake?.takeIf { it.sourceKey.isEmpty() || it.sourceKey == onboardingSourceKey(source) }
    if (mine != null && mine.lastCheckAt > 0L) {
        return if (mine.lastErrorCode.isNotBlank()) CheckStatus.Failed(mine.lastErrorCode) else CheckStatus.Done(mine.lastCheckAt, mine.lastCheckCount)
    }
    return if (ability == CheckAbility.SERVER_ONLY) CheckStatus.WaitingForFirstAnswer else CheckStatus.Never
}

/** The sentence the board shows; the UI picks the string. */
enum class CheckLineKind {
    DONE,
    RUNNING,
    NEVER,

    /** Never checked, on a device without Google access (Android). */
    NEVER_HERE,
    WAITING,
    CONSENT,
    ERROR_ACCESS,
    ERROR_NOT_FOUND,
    ERROR_API,
    ERROR_NETWORK,
    ERROR_TAB,
    ERROR_ADDRESS,
    ERROR_TOO_BIG,
    ERROR_BUSY,
    ERROR_SHEET_SHAPE,
    ERROR_WRITE,
    ERROR_OTHER,
}

/** [at]: time of the check for [CheckLineKind.DONE]; [code]: the raw code of a failure, shown by ERROR_OTHER. */
data class CheckLine(val kind: CheckLineKind, val error: Boolean = false, val code: String = "", val at: Long = 0L)

/** The line for [status], null when nothing is shown. Missing consent is never an error. */
fun checkLine(status: CheckStatus, ability: CheckAbility, kind: OnboardingSourceKind?): CheckLine? = when (status) {
    CheckStatus.Hidden -> null
    CheckStatus.Running -> CheckLine(CheckLineKind.RUNNING)
    is CheckStatus.Done -> CheckLine(CheckLineKind.DONE, at = status.at)
    CheckStatus.Never -> CheckLine(if (ability == CheckAbility.NO_GOOGLE_HERE) CheckLineKind.NEVER_HERE else CheckLineKind.NEVER)
    CheckStatus.WaitingForFirstAnswer -> CheckLine(CheckLineKind.WAITING)
    CheckStatus.ConsentNeeded -> CheckLine(CheckLineKind.CONSENT)
    is CheckStatus.Failed -> failureLine(status.code, kind)
}

private fun failureLine(code: String, kind: OnboardingSourceKind?): CheckLine {
    val lineKind = when {
        code == "NO_CONSENT" -> return CheckLine(CheckLineKind.CONSENT)
        code == "NO_ACCESS" -> CheckLineKind.ERROR_ACCESS
        code == "NOT_FOUND" -> CheckLineKind.ERROR_NOT_FOUND
        code == "API_DISABLED" -> CheckLineKind.ERROR_API
        code == "NETWORK" -> CheckLineKind.ERROR_NETWORK
        code == "NO_TAB" -> CheckLineKind.ERROR_TAB
        code == "BAD_ADDRESS" || code == "PUBLISHED_LINK" -> CheckLineKind.ERROR_ADDRESS
        code == "TOO_BIG" -> CheckLineKind.ERROR_TOO_BIG
        code == "HTTP_429" || BUSY.matches(code) -> CheckLineKind.ERROR_BUSY
        code == "BAD_SHAPE" && kind == OnboardingSourceKind.GOOGLE_SHEETS -> CheckLineKind.ERROR_SHEET_SHAPE
        code == "WRITE_FAILED" -> CheckLineKind.ERROR_WRITE
        else -> CheckLineKind.ERROR_OTHER
    }
    return CheckLine(lineKind, error = true, code = code)
}

private val BUSY = Regex("^HTTP_5\\d\\d$")

/** How long ago a check was, rounded down, for "il y a …". A time in the future (another clock) is [JustNow]. */
sealed interface CheckAge {
    data object JustNow : CheckAge
    data class Minutes(val count: Long) : CheckAge
    data class Hours(val count: Long) : CheckAge
    data class Days(val count: Long) : CheckAge
}

fun checkAge(at: Long, now: Long): CheckAge {
    val elapsed = now - at
    return when {
        elapsed < 60_000L -> CheckAge.JustNow
        elapsed < 3_600_000L -> CheckAge.Minutes(elapsed / 60_000L)
        elapsed < 86_400_000L -> CheckAge.Hours(elapsed / 3_600_000L)
        else -> CheckAge.Days(elapsed / 86_400_000L)
    }
}

/** What one check or re-import did. */
sealed interface CheckOutcome {
    /** No form a device reads, the board is not loaded, or another form was linked meanwhile: nothing was done. */
    data object NothingToRead : CheckOutcome

    /** Google answered `NO_CONSENT`: this device needs consent. Nothing is stored. */
    data object ConsentNeeded : CheckOutcome

    /** The read failed; the code is stored in the intake for every device. */
    data class Failed(val code: String) : CheckOutcome
    data class Imported(val result: ImportResult) : CheckOutcome
}

/**
 * Reads the linked form and imports what is new. Never asks for consent and never opens a browser: a `NO_CONSENT`
 * answer is handed back to the caller. A check of a form that is replaced while it reads stops without writing
 * (the service refuses the batch and the failure).
 *
 * [credentialReady]: whether this device holds a Google credential at all. Without one every call would come back
 * as "no answer" and be stored as a network failure for every device; it is reported as missing consent instead,
 * and nothing is read or stored.
 */
class OnboardingChecker(
    private val service: OnboardingService,
    private val sheets: GoogleSheetsReader,
    private val forms: GoogleFormsReader,
    private val credentialReady: suspend () -> Boolean = { true },
) {
    suspend fun check(): CheckOutcome = run(ImportMode.NEW_ONLY)

    /** Reads the whole form again and updates the cards that changed. */
    suspend fun reimport(): CheckOutcome = run(ImportMode.REIMPORT)

    private suspend fun run(mode: ImportMode): CheckOutcome {
        if (!service.loaded.value) return CheckOutcome.NothingToRead
        val source = service.source.value ?: return CheckOutcome.NothingToRead
        val key = onboardingSourceKey(source)
        if (source.kind != OnboardingSourceKind.GOOGLE_FORMS && source.kind != OnboardingSourceKind.GOOGLE_SHEETS) {
            return CheckOutcome.NothingToRead
        }
        if (!credentialReady()) return CheckOutcome.ConsentNeeded
        val read = when (source.kind) {
            OnboardingSourceKind.GOOGLE_SHEETS -> {
                val ref = sheetRefOf(source.sourceId)
                if (ref == null) ReadResult.Failed(BAD_ADDRESS) else sheets.read(ref)
            }
            OnboardingSourceKind.GOOGLE_FORMS -> {
                val cursor = if (mode == ImportMode.REIMPORT) "" else usableCursor(service.intake.value, source)
                forms.read(source.sourceId, cursor)
            }
            else -> return CheckOutcome.NothingToRead
        }
        if (onboardingSourceKey(service.source.value) != key) return CheckOutcome.NothingToRead
        return when (read) {
            is ReadResult.Failed -> when {
                read.code == NO_CONSENT -> CheckOutcome.ConsentNeeded
                service.recordCheckFailure(read.code, sourceKey = key) -> CheckOutcome.Failed(read.code)
                onboardingSourceKey(service.source.value) != key -> CheckOutcome.NothingToRead
                else -> CheckOutcome.Failed(read.code)
            }
            is ReadResult.Ok -> CheckOutcome.Imported(service.importBatch(read.batch, mode, recordCheck = true))
        }
    }

    private companion object {
        const val NO_CONSENT = "NO_CONSENT"
        const val BAD_ADDRESS = "BAD_ADDRESS"
    }
}
