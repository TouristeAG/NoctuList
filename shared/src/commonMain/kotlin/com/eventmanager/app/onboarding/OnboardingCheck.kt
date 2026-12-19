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

/**
 * True when no check was ever made, or the last one is more than [ONBOARDING_AUTO_CHECK_MS] old. A check stamped more
 * than that far in the future (another device's clock) does not hold the automatic check back either.
 */
fun shouldAutoCheck(lastCheckAt: Long, now: Long): Boolean =
    lastCheckAt <= 0L || now - lastCheckAt > ONBOARDING_AUTO_CHECK_MS || lastCheckAt - now > ONBOARDING_AUTO_CHECK_MS

/**
 * The device's rule: failures every device would get, and only those, are stored in the shared intake. Everything
 * else (no network, Google busy, a token refused on this computer, missing consent, no access for this computer's
 * Google account, a write refused here) belongs to the device or the moment: it is shown on that device only, so it
 * never replaces the good state the others see. An intake an older build stored with `NO_ACCESS` is still read, and
 * the next good check overwrites it. The server has its own rule (`serverFailureRoute`, functions).
 */
private val DEVICE_SHARED_FAILURES = setOf(
    "NOT_FOUND",
    "NO_TAB",
    "BAD_ADDRESS",
    "PUBLISHED_LINK",
    "API_DISABLED",
    "BAD_SHAPE",
    "TOO_BIG",
)

fun isDeviceSharedFailure(code: String): Boolean = code in DEVICE_SHARED_FAILURES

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
 * The shared state of the form. A check counts whoever made it (another device, the server), as long as the intake
 * is not marked as another form's. Without any check, missing consent on this device is the state; otherwise a local
 * problem is shown next to it ([localCheckLine]).
 */
fun checkStatus(source: OnboardingFormSource?, intake: OnboardingIntake?, ability: CheckAbility, running: Boolean): CheckStatus {
    if (source == null) return CheckStatus.Hidden
    if (running) return CheckStatus.Running
    val mine = intake?.takeIf { it.sourceKey.isEmpty() || it.sourceKey == onboardingSourceKey(source) }
    if (mine != null && mine.lastCheckAt > 0L) {
        return if (mine.lastErrorCode.isNotBlank()) CheckStatus.Failed(mine.lastErrorCode) else CheckStatus.Done(mine.lastCheckAt, mine.lastCheckCount)
    }
    return when (ability) {
        CheckAbility.CONSENT_NEEDED -> CheckStatus.ConsentNeeded
        CheckAbility.SERVER_ONLY -> CheckStatus.WaitingForFirstAnswer
        else -> CheckStatus.Never
    }
}

/** The sentence the board shows; the UI picks the string. */
enum class CheckLineKind {
    DONE,
    RUNNING,
    NEVER,

    /** Never checked, on a device without Google access (Android), no server known. */
    NEVER_HERE,

    /** Never checked, on a device without Google access, and a server that checks is known. */
    NEVER_HERE_SERVER,
    WAITING,
    CONSENT,

    /** A shared `NO_ACCESS`, stored by an older build. */
    ERROR_ACCESS,

    /** This computer's Google account cannot open the form (a local line). */
    ERROR_ACCESS_HERE,
    ERROR_NOT_FOUND,
    ERROR_API,
    ERROR_NETWORK,
    ERROR_TAB,
    ERROR_ADDRESS,

    /** A Google Forms with too many answers to be read by a device. */
    ERROR_TOO_BIG,
    ERROR_SHEET_TOO_BIG,
    ERROR_BUSY,
    ERROR_SHEET_SHAPE,
    ERROR_WRITE,
    ERROR_OTHER,
}

/**
 * [at]: time of the check for [CheckLineKind.DONE]; [code]: the raw code of a failure, shown by ERROR_OTHER.
 * [actionable]: the person reading can do what the line asks. For CONSENT, the line opens the settings to give it
 * (an organisation admin, on a device that can check); for ERROR_TAB, ERROR_ADDRESS and ERROR_TOO_BIG, the line tells
 * them to link again (an organisation admin), otherwise it says an admin must.
 */
data class CheckLine(
    val kind: CheckLineKind,
    val error: Boolean = false,
    val code: String = "",
    val at: Long = 0L,
    val actionable: Boolean = false,
)

/**
 * The line of the shared [status], null when nothing is shown. Missing consent is never an error, and only a tap
 * where consent can be given here. [serverKnown]: a server that checks the form ran recently (`serverAlive`).
 */
fun checkLine(
    status: CheckStatus,
    ability: CheckAbility,
    kind: OnboardingSourceKind?,
    isOrgAdmin: Boolean,
    serverKnown: Boolean,
): CheckLine? = when (status) {
    CheckStatus.Hidden -> null
    CheckStatus.Running -> CheckLine(CheckLineKind.RUNNING)
    is CheckStatus.Done -> CheckLine(CheckLineKind.DONE, at = status.at)
    CheckStatus.Never -> CheckLine(
        when {
            ability != CheckAbility.NO_GOOGLE_HERE -> CheckLineKind.NEVER
            serverKnown -> CheckLineKind.NEVER_HERE_SERVER
            else -> CheckLineKind.NEVER_HERE
        },
    )
    CheckStatus.WaitingForFirstAnswer -> CheckLine(CheckLineKind.WAITING)
    CheckStatus.ConsentNeeded -> consentLine(ability, isOrgAdmin)
    is CheckStatus.Failed -> failureLine(status.code, ability, kind, isOrgAdmin)
}

/**
 * This device's own problem, shown under the shared state and never stored: missing consent here (when the shared
 * state is not already about it), or the code of the last check on this device that failed for a local reason.
 * Null while a check runs or when there is none.
 */
fun localCheckLine(
    status: CheckStatus,
    ability: CheckAbility,
    localCode: String,
    kind: OnboardingSourceKind?,
    isOrgAdmin: Boolean,
): CheckLine? = when {
    status == CheckStatus.Hidden || status == CheckStatus.Running -> null
    ability == CheckAbility.CONSENT_NEEDED -> if (status == CheckStatus.ConsentNeeded) null else consentLine(ability, isOrgAdmin)
    localCode == "NO_ACCESS" -> CheckLine(CheckLineKind.ERROR_ACCESS_HERE, error = true, code = localCode)
    localCode.isNotBlank() -> failureLine(localCode, ability, kind, isOrgAdmin)
    else -> null
}

private fun consentLine(ability: CheckAbility, isOrgAdmin: Boolean) =
    CheckLine(CheckLineKind.CONSENT, actionable = isOrgAdmin && ability == CheckAbility.CONSENT_NEEDED)

private fun failureLine(code: String, ability: CheckAbility, kind: OnboardingSourceKind?, isOrgAdmin: Boolean): CheckLine {
    val lineKind = when {
        code == "NO_CONSENT" -> return consentLine(ability, isOrgAdmin)
        code == "NO_ACCESS" -> CheckLineKind.ERROR_ACCESS
        code == "NOT_FOUND" -> CheckLineKind.ERROR_NOT_FOUND
        code == "API_DISABLED" -> CheckLineKind.ERROR_API
        code == "NETWORK" -> CheckLineKind.ERROR_NETWORK
        code == "NO_TAB" -> CheckLineKind.ERROR_TAB
        code == "BAD_ADDRESS" || code == "PUBLISHED_LINK" -> CheckLineKind.ERROR_ADDRESS
        code == "TOO_BIG" && kind == OnboardingSourceKind.GOOGLE_SHEETS -> CheckLineKind.ERROR_SHEET_TOO_BIG
        code == "TOO_BIG" -> CheckLineKind.ERROR_TOO_BIG
        code == "HTTP_429" || BUSY.matches(code) -> CheckLineKind.ERROR_BUSY
        code == "BAD_SHAPE" && kind == OnboardingSourceKind.GOOGLE_SHEETS -> CheckLineKind.ERROR_SHEET_SHAPE
        code == "WRITE_FAILED" -> CheckLineKind.ERROR_WRITE
        else -> CheckLineKind.ERROR_OTHER
    }
    val asksToLink = lineKind == CheckLineKind.ERROR_TAB || lineKind == CheckLineKind.ERROR_ADDRESS || lineKind == CheckLineKind.ERROR_TOO_BIG
    return CheckLine(lineKind, error = true, code = code, actionable = asksToLink && isOrgAdmin)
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

/** A check less than a day old: the board shows its dot in the "done" colour, an older one in a neutral one. */
fun checkIsFresh(at: Long, now: Long): Boolean = checkAge(at, now) !is CheckAge.Days

/** Which whole sentence says "Formulaire vérifié …" for an age: the count changes the sentence in some languages. */
enum class CheckAgeSentence { NOW, MINUTES_ONE, MINUTES_MANY, HOURS_ONE, HOURS_MANY, DAYS_ONE, DAYS_MANY }

/** The sentence of [age] and the count it shows (0 for [CheckAgeSentence.NOW]). */
fun checkAgeSentence(age: CheckAge): Pair<CheckAgeSentence, Long> = when (age) {
    CheckAge.JustNow -> CheckAgeSentence.NOW to 0L
    is CheckAge.Minutes -> (if (age.count == 1L) CheckAgeSentence.MINUTES_ONE else CheckAgeSentence.MINUTES_MANY) to age.count
    is CheckAge.Hours -> (if (age.count == 1L) CheckAgeSentence.HOURS_ONE else CheckAgeSentence.HOURS_MANY) to age.count
    is CheckAge.Days -> (if (age.count == 1L) CheckAgeSentence.DAYS_ONE else CheckAgeSentence.DAYS_MANY) to age.count
}

/** A failure of the last check on this device that belongs to the device ([isDeviceSharedFailure] false), for form [sourceKey]. */
data class LocalCheckProblem(val sourceKey: String, val code: String)

/** What one check or re-import did. */
sealed interface CheckOutcome {
    /** No form a device reads, the board is not loaded, or another form was linked meanwhile: nothing was done. */
    data object NothingToRead : CheckOutcome

    /** Google answered `NO_CONSENT`: this device needs consent. Nothing is stored. */
    data object ConsentNeeded : CheckOutcome

    /**
     * The read failed. The code is stored in the intake for every device only when [isDeviceSharedFailure]; otherwise it
     * is this device's problem and the caller shows it here.
     */
    data class Failed(val code: String) : CheckOutcome

    /** [ImportResult.failed] > 0 means some cards could not be written here: the intake was left as it was. */
    data class Imported(val result: ImportResult) : CheckOutcome
}

/**
 * Reads the linked form and imports what is new. Never asks for consent and never opens a browser: a `NO_CONSENT`
 * answer is handed back to the caller. A check of a form that is replaced while it reads stops without writing
 * (the service refuses the batch and the failure).
 *
 * Only failures every device would get are stored ([isDeviceSharedFailure]); the others come back to the caller only.
 *
 * [credentialReady]: whether this device holds a Google credential at all. Without one it is reported as missing
 * consent, and nothing is read or stored.
 */
class OnboardingChecker(
    private val service: OnboardingService,
    private val sheets: GoogleSheetsReader,
    private val forms: GoogleFormsReader,
    private val credentialReady: suspend () -> Boolean = { true },
    /**
     * Whether this device may write the linked form (the organisation admin). Asked only when the form read has a
     * question the stored form does not list: it is then added, and the fields follow ([OnboardingService.syncFieldsWithSource]).
     */
    private val mayWriteSource: suspend () -> Boolean = { false },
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
                !isDeviceSharedFailure(read.code) -> CheckOutcome.Failed(read.code)
                service.recordCheckFailure(read.code, sourceKey = key) -> CheckOutcome.Failed(read.code)
                onboardingSourceKey(service.source.value) != key -> CheckOutcome.NothingToRead
                else -> CheckOutcome.Failed(read.code)
            }
            is ReadResult.Ok -> {
                val result = service.importBatch(read.batch, mode, recordCheck = true)
                // A question added to the form since the link: its answers are kept under its question id until it
                // has a field; the organisation admin's device adds it to the stored form.
                val stored = service.source.value
                if (stored != null && onboardingSourceKey(stored) == key &&
                    questionsWithNew(stored.questions, read.batch.questions) != null && mayWriteSource()
                ) {
                    service.addNewQuestions(read.batch)
                }
                CheckOutcome.Imported(result)
            }
        }
    }

    private companion object {
        const val NO_CONSENT = "NO_CONSENT"
        const val BAD_ADDRESS = "BAD_ADDRESS"
    }
}
