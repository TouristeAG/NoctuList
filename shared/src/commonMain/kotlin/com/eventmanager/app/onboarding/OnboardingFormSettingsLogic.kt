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
import java.security.SecureRandom
import java.time.ZoneId

/** The ways a form can be linked, in the order the settings block shows them. */
enum class FormChoice { GOOGLE_FORMS, GOOGLE_SHEETS, WEBHOOK, CSV }

/** Why a choice cannot be taken here: not the organisation admin, a computer is needed, or the server is not there. */
enum class ChoiceBlock { NOT_ADMIN, COMPUTER_ONLY, NEEDS_SERVER }

data class FormChoiceState(val choice: FormChoice, val blocked: ChoiceBlock?)

/**
 * The choices of the block. Without [canEdit] every choice is [ChoiceBlock.NOT_ADMIN]; without Google on this device
 * the two Google choices are [ChoiceBlock.COMPUTER_ONLY]. [hookAvailable]: null leaves the reception link out (it
 * is offered only with the server), false shows it as [ChoiceBlock.NEEDS_SERVER].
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

// The reception link and the server

private const val HOOK_TOKEN_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

/** Characters of a reception link's secret; the server refuses any other shape. */
const val HOOK_TOKEN_LENGTH = 32

/** Answers the reception link takes per hour and organisation (the server's HOOK_PER_HOUR). */
const val HOOK_PER_HOUR = 60

/** 32 characters of A-Z a-z 0-9, each drawn without bias from [random] (190 bits). Never logged. */
fun newHookToken(random: SecureRandom = SecureRandom()): String =
    buildString(HOOK_TOKEN_LENGTH) { repeat(HOOK_TOKEN_LENGTH) { append(HOOK_TOKEN_CHARS[random.nextInt(HOOK_TOKEN_CHARS.length)]) } }

/** The server's shape of a secret: exactly [HOOK_TOKEN_LENGTH] characters of A-Z a-z 0-9. */
fun isHookToken(token: String): Boolean = token.length == HOOK_TOKEN_LENGTH && token.all { it in HOOK_TOKEN_CHARS }

/** `{origin without trailing slash}/h/{orgId}/{token}`: the address a form tool posts to. */
fun hookAddress(siteOrigin: String, orgId: String, token: String): String =
    "${siteOrigin.trim().trimEnd('/')}/h/${orgId.trim()}/$token"

/** Whether the reception link can be offered, and why not. */
enum class HookState {
    AVAILABLE,

    /** The server never ran, or the site's address is not known: the site is not published with its server. */
    NO_SERVER,

    /** The server ran once but not in the last 45 minutes. */
    SERVER_SILENT,

    /**
     * The site does not reach the server's link: it could not be made public (a policy of the Google organisation, or
     * a missing role), or the site was deployed without its `/h/` route.
     */
    REFUSED,

    /** The server could not tell yet whether its link answers from the internet. */
    UNKNOWN,
}

fun hookState(server: OnboardingServerInfo?, siteOrigin: String, now: Long): HookState = when {
    server == null || server.runAt <= 0L || siteOrigin.isBlank() -> HookState.NO_SERVER
    !serverAlive(server, now) -> HookState.SERVER_SILENT
    server.hook == false -> HookState.REFUSED
    server.hook == null -> HookState.UNKNOWN
    else -> HookState.AVAILABLE
}

/** The server ran recently, says its link answers publicly, and the site's address is known. */
fun hookAvailable(server: OnboardingServerInfo?, siteOrigin: String, now: Long): Boolean =
    hookState(server, siteOrigin, now) == HookState.AVAILABLE

/** What a server access code means for the admin. */
enum class ServerProblem {
    /** NO_ACCESS, NOT_FOUND: the form or sheet is not shared with the server's account. */
    NO_ACCESS,

    /** The Forms or Sheets API is not enabled in the server's Google Cloud project. */
    API_DISABLED,

    /** NO_CONSENT, TOKEN_*: the server could not get its own access; the code is for whoever installed it. */
    NO_TOKEN,
    OTHER,
}

/** The server reading the linked Google form or sheet, as the block shows it. */
sealed interface ServerRead {
    /** No read of this form by the server yet. */
    data object NotYet : ServerRead

    /** The server's last read of this form reached it. */
    data object Reads : ServerRead

    /** [code]: cleaned with [cleanErrorCode], shown for whoever installed the server. */
    data class Problem(val problem: ServerProblem, val code: String) : ServerRead

    /** The server has not run lately: its last note promises nothing. */
    data object Silent : ServerRead
}

/** [alive]: [serverAlive] now. A silent server's note is not shown as if it still held. */
fun serverRead(server: OnboardingServerInfo?, source: OnboardingFormSource, alive: Boolean): ServerRead {
    val key = onboardingSourceKey(source)
    if (server == null) return ServerRead.NotYet
    if (!alive) return ServerRead.Silent
    if (serverCheckCodeApplies(server, key)) {
        val code = server.checkCode
        val problem = when {
            code == "NO_ACCESS" || code == "NOT_FOUND" -> ServerProblem.NO_ACCESS
            code == "API_DISABLED" -> ServerProblem.API_DISABLED
            code == "NO_CONSENT" || code.startsWith("TOKEN_") -> ServerProblem.NO_TOKEN
            else -> ServerProblem.OTHER
        }
        return ServerRead.Problem(problem, cleanErrorCode(code))
    }
    return if (server.checkKey == key && server.checkAt > 0L) ServerRead.Reads else ServerRead.NotYet
}

/**
 * Fields made from a received question (their id is the question's own id) that hold no answer on any card, archived
 * cards included. A default field, a field filled by hand and a field holding a value are never among them: a leaked
 * reception link can add junk questions, and these are the fields it leaves behind.
 */
fun unusedReceivedFields(fields: List<OnboardingField>, people: List<OnboardingPerson>): List<OnboardingField> =
    fields.filter { field ->
        val key = idTrim(field.sourceKey)
        key.isNotEmpty() && field.id == questionFieldId(key) &&
            people.none { person -> !idBlank(person.fields[field.id].orEmpty()) }
    }

/**
 * Whether [fields] would change to show [source]'s questions ([OnboardingService.syncFieldsWithSource]): some question
 * has no field yet.
 */
fun fieldsNeedSync(fields: List<OnboardingField>, source: OnboardingFormSource?): Boolean =
    // The reception link's fields are written by the server, with each answer.
    source != null && source.kind != OnboardingSourceKind.WEBHOOK && fieldsForSource(fields, source.questions.map { it.copy(label = visibleText(it.label)) }, detachMissing = false, adopt = false) != fields

/** The subtitle of « Vérifier aussi depuis le serveur ». */
enum class ServerSwitchLine {
    /** Every 15 minutes, even with no device open. */
    HINT,

    /** The server never ran: the site is not published with its server. */
    NEEDS_SERVER,

    /** The server has not run lately. */
    SILENT,
}

/**
 * A server that never ran says so; a silent one says so while the switch is off. With the switch on, the line under it
 * says the server is silent ([ServerRead.Silent]), so the subtitle keeps the hint rather than repeating it.
 */
fun serverSwitchLine(server: OnboardingServerInfo?, now: Long, checked: Boolean): ServerSwitchLine = when {
    server == null || server.runAt <= 0L -> ServerSwitchLine.NEEDS_SERVER
    serverAlive(server, now) || checked -> ServerSwitchLine.HINT
    else -> ServerSwitchLine.SILENT
}

/** The state shown next to the linked form. */
enum class LinkedPill {
    CONNECTED,

    /** The reception link has received nothing yet. */
    WAITING,

    /** The last check of the form failed: its line says why. */
    FAILED,
}

/** [hook]: the server's word on the reception link; REFUSED means the site does not reach it (its red line says so). */
fun linkedPill(source: OnboardingFormSource, status: CheckStatus, hook: HookState = HookState.AVAILABLE): LinkedPill = when {
    status is CheckStatus.Failed -> LinkedPill.FAILED
    source.kind == OnboardingSourceKind.WEBHOOK && hook == HookState.REFUSED -> LinkedPill.FAILED
    source.kind == OnboardingSourceKind.WEBHOOK && status !is CheckStatus.Done -> LinkedPill.WAITING
    else -> LinkedPill.CONNECTED
}

private const val BREAK_POINT = '\u200B'

/**
 * [value] with a zero-width break opportunity after each `/`, `.` and `@` that is not the last character, so a long
 * address wraps between its parts rather than mid-word. For display only: the copied value is always [value].
 */
fun displayBreaks(value: String): String = buildString(value.length + 16) {
    value.forEachIndexed { i, c ->
        append(c)
        if ((c == '/' || c == '.' || c == '@') && i < value.length - 1) append(BREAK_POINT)
    }
}
