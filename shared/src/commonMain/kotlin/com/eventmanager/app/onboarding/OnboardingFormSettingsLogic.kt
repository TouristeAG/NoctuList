package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.FormAddress
import com.eventmanager.app.onboarding.google.GoogleFormsReader
import com.eventmanager.app.onboarding.google.GoogleSheetsReader
import com.eventmanager.app.onboarding.google.ReadResult
import com.eventmanager.app.onboarding.google.SheetRef
import com.eventmanager.app.onboarding.google.parseFormAddress
import com.eventmanager.app.onboarding.google.parseSheetAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** The ways a form can be linked, in the order the settings block shows them. */
enum class FormChoice { GOOGLE_FORMS, GOOGLE_SHEETS, WEBHOOK, CSV }

/** Why a choice cannot be taken here: not the organisation admin, a computer is needed, or the server is not there. */
enum class ChoiceBlock { NOT_ADMIN, COMPUTER_ONLY, NEEDS_SERVER }

data class FormChoiceState(val choice: FormChoice, val blocked: ChoiceBlock?)

/**
 * The choices of the block. Without [canEdit] every choice is [ChoiceBlock.NOT_ADMIN]; without Google on this device
 * the two Google choices are [ChoiceBlock.COMPUTER_ONLY]. [hookAvailable]: null leaves the reception link out (it
 * arrives in Task 12), false shows it as [ChoiceBlock.NEEDS_SERVER].
 */
fun formChoices(canEdit: Boolean, googleSupported: Boolean, hookAvailable: Boolean?): List<FormChoiceState> {
    fun state(choice: FormChoice, block: ChoiceBlock?) = FormChoiceState(choice, if (canEdit) block else ChoiceBlock.NOT_ADMIN)
    val google = if (googleSupported) null else ChoiceBlock.COMPUTER_ONLY
    return buildList {
        add(state(FormChoice.GOOGLE_FORMS, google))
        add(state(FormChoice.GOOGLE_SHEETS, google))
        if (hookAvailable != null) add(state(FormChoice.WEBHOOK, if (hookAvailable) null else ChoiceBlock.NEEDS_SERVER))
        add(state(FormChoice.CSV, null))
    }
}

/**
 * The question a field is filled from, null for a field filled by hand (blank source key). A question the linked
 * form no longer lists (or no form linked) gives the field's own label, which was the question's when it was made.
 */
fun questionOf(field: OnboardingField, source: OnboardingFormSource?): String? {
    val key = idTrim(field.sourceKey)
    if (key.isEmpty()) return null
    return source?.questions?.firstOrNull { idTrim(it.key) == key }?.label?.takeIf { !idBlank(it) } ?: field.label
}

/** What the « Champs » table shows under a field's name. */
sealed interface FieldOrigin {
    /** Filled by hand: « Rempli à la main ». */
    data object Manual : FieldOrigin

    /** Filled from a question worded as the field's name (the usual case after an import): nothing more to show. */
    data object SameAsName : FieldOrigin

    /** Filled from a question that says more than the field's name. */
    data class Question(val text: String) : FieldOrigin
}

fun fieldOrigin(field: OnboardingField, source: OnboardingFormSource?): FieldOrigin {
    val question = questionOf(field, source) ?: return FieldOrigin.Manual
    return if (displayLabel(idTrim(question)) == displayLabel(idTrim(field.label))) FieldOrigin.SameAsName else FieldOrigin.Question(question)
}

/** What a pasted address is, for the kind of source chosen. */
sealed interface LinkTarget {
    data class Form(val formId: String) : LinkTarget
    data class Sheet(val ref: SheetRef) : LinkTarget

    /** BAD_ADDRESS, PUBLISHED_LINK (an answering link), IS_SHEET (a sheet pasted for a form), IS_FORM (the reverse). */
    data class Refused(val code: String) : LinkTarget
}

fun linkTarget(kind: OnboardingSourceKind, address: String): LinkTarget = when (kind) {
    OnboardingSourceKind.GOOGLE_FORMS -> when (val parsed = parseFormAddress(address)) {
        is FormAddress.Id -> LinkTarget.Form(parsed.formId)
        FormAddress.PublishedLink -> LinkTarget.Refused(PUBLISHED_LINK)
        FormAddress.Invalid -> LinkTarget.Refused(if (parseSheetAddress(address) != null) IS_SHEET else BAD_ADDRESS)
    }
    OnboardingSourceKind.GOOGLE_SHEETS -> parseSheetAddress(address)?.let { LinkTarget.Sheet(it) }
        ?: LinkTarget.Refused(if (parseFormAddress(address) != FormAddress.Invalid) IS_FORM else BAD_ADDRESS)
    else -> LinkTarget.Refused(BAD_ADDRESS)
}

/** The sentence a failed link or CSV import shows; the UI picks the string. */
enum class LinkProblem {
    ADDRESS,
    PUBLISHED,
    IS_SHEET,
    IS_FORM,
    CONSENT_REFUSED,
    NOT_SAVED,
    CSV_NOT_SAVED,
    NOT_ADMIN,
    FIELDS_UNSURE,
    NO_TAB,
    NOT_FOUND,
    NO_ACCESS,
    API_DISABLED,
    FORM_TOO_BIG,
    SHEET_TOO_BIG,
    SHEET_SHAPE,

    /** No network, or Google busy: try again in a moment. */
    RETRY,
    CSV_TOO_BIG,
    CSV_UNREADABLE,
    CSV_EMPTY,
    CSV_HEADER_ONLY,

    /** Shown with the code itself. */
    OTHER,
}

/** [kind]: the source being linked (CSV for a file), which changes the meaning of TOO_BIG and BAD_SHAPE. */
fun linkProblem(code: String, kind: OnboardingSourceKind): LinkProblem = when {
    code == BAD_ADDRESS -> LinkProblem.ADDRESS
    code == PUBLISHED_LINK -> LinkProblem.PUBLISHED
    code == IS_SHEET -> LinkProblem.IS_SHEET
    code == IS_FORM -> LinkProblem.IS_FORM
    code == CONSENT_REFUSED || code == NO_CONSENT -> LinkProblem.CONSENT_REFUSED
    code == NOT_SAVED -> if (kind == OnboardingSourceKind.CSV) LinkProblem.CSV_NOT_SAVED else LinkProblem.NOT_SAVED
    code == NOT_ADMIN -> LinkProblem.NOT_ADMIN
    code == FIELDS_UNSURE -> LinkProblem.FIELDS_UNSURE
    code == "NO_TAB" -> LinkProblem.NO_TAB
    code == "NOT_FOUND" -> LinkProblem.NOT_FOUND
    code == "NO_ACCESS" -> LinkProblem.NO_ACCESS
    code == "API_DISABLED" -> LinkProblem.API_DISABLED
    code == "TOO_BIG" -> when (kind) {
        OnboardingSourceKind.CSV -> LinkProblem.CSV_TOO_BIG
        OnboardingSourceKind.GOOGLE_SHEETS -> LinkProblem.SHEET_TOO_BIG
        else -> LinkProblem.FORM_TOO_BIG
    }
    code == "BAD_SHAPE" && kind == OnboardingSourceKind.GOOGLE_SHEETS -> LinkProblem.SHEET_SHAPE
    code == "NETWORK" || code == "HTTP_429" || RETRY_LATER.matches(code) -> LinkProblem.RETRY
    code == "UNREADABLE" -> LinkProblem.CSV_UNREADABLE
    code == "EMPTY" -> LinkProblem.CSV_EMPTY
    code == HEADER_ONLY -> LinkProblem.CSV_HEADER_ONLY
    else -> LinkProblem.OTHER
}

private val RETRY_LATER = Regex("^HTTP_5\\d\\d$")

private const val BAD_ADDRESS = "BAD_ADDRESS"
private const val PUBLISHED_LINK = "PUBLISHED_LINK"
private const val IS_SHEET = "IS_SHEET"
private const val IS_FORM = "IS_FORM"
private const val NO_CONSENT = "NO_CONSENT"
private const val CONSENT_REFUSED = "CONSENT_REFUSED"
private const val NOT_SAVED = "NOT_SAVED"
private const val HEADER_ONLY = "HEADER_ONLY"
private const val NOT_ADMIN = "NOT_ADMIN"
private const val FIELDS_UNSURE = "FIELDS_UNSURE"

/**
 * The organisation admin's role was read for the organisation the action writes to: the role is admin, the
 * organisation did not change while it was read, the service belongs to it and is still the one shown.
 */
fun adminCheckHolds(
    isAdmin: Boolean,
    checkedOrgBefore: String,
    checkedOrgAfter: String,
    serviceOrg: String,
    serviceCurrent: Boolean,
): Boolean = isAdmin && serviceCurrent && checkedOrgBefore.isNotBlank() &&
    checkedOrgBefore == checkedOrgAfter && checkedOrgBefore == serviceOrg

/** What linking a form or importing a CSV file did. */
sealed interface LinkOutcome {
    /**
     * [title] and [questions]: what was found in the source. [droppedColumns]: CSV columns that got no field (past the
     * 60 questions of a table, or past the 60 fields). [consentGiven]: Google consent was given during this link.
     * [sourceKey]: [onboardingSourceKey] of the form linked, "" for a CSV file.
     */
    data class Done(
        val result: ImportResult,
        val title: String = "",
        val questions: Int = 0,
        val droppedColumns: Int = 0,
        val consentGiven: Boolean = false,
        val sourceKey: String = "",
    ) : LinkOutcome

    /**
     * NOT_ADMIN, BAD_ADDRESS, PUBLISHED_LINK, IS_SHEET, IS_FORM, CONSENT_REFUSED, NOT_SAVED, a read code of the readers, or for a
     * CSV file TOO_BIG, UNREADABLE, EMPTY, HEADER_ONLY. Nothing was linked and nothing was imported.
     */
    data class Failed(val code: String) : LinkOutcome
}

/**
 * Links a Google form or sheet, and imports CSV files, for the settings block. A source is read once before anything
 * is written, so a failed read links nothing; then it is linked under the id the reader resolved (for a sheet, the
 * tab actually read) and its responses are imported. Google consent is asked ([askConsent], an interactive screen)
 * only when Google answered that it is missing, or when this device holds no Google credential at all.
 *
 * Every change is refused, before anything is read or written, unless [isOrgAdmin] says the signed-in account is the
 * organisation admin: the rules let any admin write cards, so the settings' own gate is not enough.
 */
class OnboardingFormLinker(
    private val service: OnboardingService,
    private val sheets: GoogleSheetsReader,
    private val forms: GoogleFormsReader,
    private val credentialReady: suspend () -> Boolean,
    /** True when consent for these scopes was given. */
    private val askConsent: suspend (List<String>) -> Boolean,
    private val zone: ZoneId,
    private val isOrgAdmin: suspend () -> Boolean,
) {
    /**
     * [startWriting] runs once the form was read, just before the first write, and returns false when the caller
     * was cancelled in the meantime. From then on the writes and the import run to their end even if the caller is
     * cancelled: a link is all or nothing, and a linked form never stays half imported without a result.
     */
    suspend fun link(kind: OnboardingSourceKind, address: String, startWriting: () -> Boolean = { true }): LinkOutcome {
        if (!isOrgAdmin()) return LinkOutcome.Failed(NOT_ADMIN)
        val target = linkTarget(kind, address)
        if (target is LinkTarget.Refused) return LinkOutcome.Failed(target.code)
        if (!service.loaded.value) return LinkOutcome.Failed(NOT_SAVED)
        var consentGiven = false
        var read = if (credentialReady()) read(target) else ReadResult.Failed(NO_CONSENT)
        if (read is ReadResult.Failed && read.code == NO_CONSENT) {
            if (!askConsent(scopesFor(kind))) return LinkOutcome.Failed(CONSENT_REFUSED)
            consentGiven = true
            read = read(target)
            if (read is ReadResult.Failed && read.code == NO_CONSENT) return LinkOutcome.Failed(CONSENT_REFUSED)
        }
        val batch = when (read) {
            is ReadResult.Failed -> return LinkOutcome.Failed(read.code)
            is ReadResult.Ok -> read.batch
        }
        // Cancel works up to here. [startWriting] false means the caller cancelled first: nothing is written.
        currentCoroutineContext().ensureActive()
        if (!startWriting()) throw CancellationException("Link cancelled before writing")
        val (written, imported) = withContext(NonCancellable) {
            val written = service.linkSourceWrite(batch)
            written to if (written == LinkWrite.LINKED) service.importBatch(batch, ImportMode.NEW_ONLY, recordCheck = true) else null
        }
        val result = when (written) {
            LinkWrite.FIELDS_UNSURE -> return LinkOutcome.Failed(FIELDS_UNSURE)
            LinkWrite.REFUSED -> return LinkOutcome.Failed(NOT_SAVED)
            LinkWrite.LINKED -> imported ?: return LinkOutcome.Failed(NOT_SAVED)
        }
        return LinkOutcome.Done(
            result,
            batch.title,
            batch.questions.size,
            consentGiven = consentGiven,
            sourceKey = onboardingSourceKey(batch.kind, batch.sourceId),
        )
    }

    /** Removes the linked form; the cards stay. False, with nothing written, for anyone but the organisation admin. */
    suspend fun unlink(): Boolean = isOrgAdmin() && service.unlinkSource()

    private suspend fun read(target: LinkTarget): ReadResult = when (target) {
        is LinkTarget.Form -> forms.read(target.formId, "")
        is LinkTarget.Sheet -> sheets.read(target.ref)
        is LinkTarget.Refused -> ReadResult.Failed(target.code)
    }

    /** Imports a CSV file next to the linked form, which it never replaces (plan decision 7). */
    suspend fun importCsv(bytes: ByteArray): LinkOutcome {
        if (!isOrgAdmin()) return LinkOutcome.Failed(NOT_ADMIN)
        val rows = when (val parsed = parseCsv(bytes)) {
            is CsvRead.Failed -> return LinkOutcome.Failed(parsed.code)
            is CsvRead.Ok -> parsed.rows
        }
        if (!service.loaded.value || service.board.value == null) return LinkOutcome.Failed(NOT_SAVED)
        val batch = tableBatch(OnboardingSourceKind.CSV, "", "", rows, zone) ?: return LinkOutcome.Failed("EMPTY")
        if (batch.responses.isEmpty()) return LinkOutcome.Failed(HEADER_ONLY)
        val mapping = csvMapping(service.fields.value, batch.questions)
        val withoutField = mapping.keyToField.values.count { id -> mapping.fields.none { it.id == id } }
        val result = service.importCsv(batch) ?: return LinkOutcome.Failed(NOT_SAVED)
        return LinkOutcome.Done(
            result,
            questions = batch.questions.size,
            droppedColumns = csvColumnsPastTheLimit(rows, batch) + withoutField,
        )
    }
}

/**
 * Columns of a CSV table that [tableBatch] left out because a table has at most [OnboardingLimits.FIELDS] questions:
 * the columns with a header or a value, minus the first one when it was read as the time of the response.
 */
internal fun csvColumnsPastTheLimit(rows: List<List<String>>, batch: ImportBatch): Int {
    if (batch.questions.size < OnboardingLimits.FIELDS || rows.isEmpty()) return 0
    val header = rows[0]
    val width = rows.maxOf { it.size }
    val used = (0 until width).filter { index ->
        !idBlank(header.getOrNull(index).orEmpty()) || rows.drop(1).any { !idBlank(it.getOrNull(index).orEmpty()) }
    }
    val firstKey = idTrim(header.getOrNull(0).orEmpty()).ifEmpty { "col_1" }
    val timeColumn = 0 in used && batch.questions.none { it.key == firstKey }
    return (used.size - (if (timeColumn) 1 else 0) - batch.questions.size).coerceAtLeast(0)
}
