package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.data.sync.InstitutionSettingsKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/** What [OnboardingService.ensureDefaults] found or did. */
enum class OnboardingDefaultsResult {
    /** This call created the default board. */
    CREATED,

    /** A board was already there (or another device created it at the same moment). */
    PRESENT,

    /** The creation failed (offline, refused, update lock): the board will not come by itself. */
    FAILED,

    /** The first snapshot has not arrived yet: nothing was tried. */
    WAITING,
}

enum class ImportMode { NEW_ONLY, REIMPORT }

/** Outcome of one import: cards created, cards updated by a re-import, responses skipped, writes that failed. */
data class ImportResult(val created: Int, val updated: Int, val skipped: Int, val failed: Int)

/** Outcome of one archive purge: people deleted, and deletes that failed. */
data class OnboardingPurgeResult(val deleted: Int, val failed: Int)

/** Outcome of one action on several cards: how many were written, and the cards whose write failed. */
data class OnboardingBulkResult(val done: Int, val failedIds: List<String>)

/**
 * Live board of the "Intégration" space: listens to `onboardingPeople` and `onboardingConfig`
 * and owns every write to them. Card changes are merge writes of only the keys they change, so
 * two devices editing different parts of one card at once both keep their change.
 */
/** What a link wrote: all of it, nothing, or nothing of the source but fields that could not be put back. */
enum class LinkWrite { LINKED, REFUSED, FIELDS_UNSURE }

class OnboardingService(
    val orgId: String,
    private val gateway: FirestoreGateway,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String,
    private val actor: () -> String,
    /** Whether the server confirmed the app's last read; the board's own listener does not tell. */
    private val serverReachable: () -> Boolean = gateway::isServerReachable,
    /**
     * The simulated Workspace acts on this device: every `workspace` write carries `sim`, and a real account is never
     * written over. Off, a block the simulation wrote is no account ([seenIn]).
     */
    private val workspaceSimulated: Boolean = false,
) {
    private val _people = MutableStateFlow<List<OnboardingPerson>>(emptyList())
    private val _board = MutableStateFlow<OnboardingBoard?>(null)
    private val _fields = MutableStateFlow<List<OnboardingField>>(emptyList())
    private val _loaded = MutableStateFlow(false)

    /** ACTIVE and ARCHIVED people, never DELETED. */
    val people: StateFlow<List<OnboardingPerson>> = _people.asStateFlow()

    /** Null until the board document exists. */
    val board: StateFlow<OnboardingBoard?> = _board.asStateFlow()

    /** The stored list, or [defaultFields] once [ensureDefaults] ran and while none is stored. */
    val fields: StateFlow<List<OnboardingField>> = _fields.asStateFlow()

    /** True after the first snapshot of both collections. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _fieldsLocked = MutableStateFlow(false)

    /**
     * True while a stored fields document exists that this version cannot read (damaged, or written by a
     * newer version): [saveFields] then refuses, so it is never replaced by what this version shows.
     */
    val fieldsLocked: StateFlow<Boolean> = _fieldsLocked.asStateFlow()

    private val _source = MutableStateFlow<OnboardingFormSource?>(null)
    private val _intake = MutableStateFlow<OnboardingIntake?>(null)
    private val _server = MutableStateFlow<OnboardingServerInfo?>(null)

    /** The linked form, null when no form is linked. */
    val source: StateFlow<OnboardingFormSource?> = _source.asStateFlow()

    /** State of the last check of the form, null until one is stored. */
    val intake: StateFlow<OnboardingIntake?> = _intake.asStateFlow()

    /** What the server says about itself, null when it never ran. */
    val server: StateFlow<OnboardingServerInfo?> = _server.asStateFlow()

    @Volatile private var allIds: Set<String> = emptySet()

    /**
     * Bumped by [linkSource] and [unlinkSource] on this device: an import that started before stops
     * writing, even while the listener has not brought the new source back yet.
     */
    private val sourceEpoch = AtomicInteger(0)

    private val pendingLock = Any()

    /** Serialises [linkSource] and [unlinkSource] for the whole switch. Never held by [importBatch]. */
    private val switchMutex = Mutex()

    /**
     * The source this device is linking ("" when unlinking), from before the first write until the
     * listener shows it, or shows that the server moved on from [pendingFrom]: a batch of the old form is
     * refused in between. Guarded by [pendingLock].
     */
    @Volatile private var pendingSourceKey: String? = null

    /** The listener's source key when the pending link or unlink began. Guarded by [pendingLock]. */
    private var pendingFrom: String? = null

    private val listeners = mutableListOf<AutoCloseable>()
    private val lock = Any()
    @Volatile private var generation = 0
    @Volatile private var peopleLoaded = false
    @Volatile private var configLoaded = false
    @Volatile private var storedFields: List<OnboardingField>? = null
    @Volatile private var defaultNames: OnboardingDefaultNames? = null

    fun start() {
        val gen = synchronized(lock) {
            if (listeners.isNotEmpty()) return
            ++generation
        }
        val opened = listOfNotNull(
            gateway.listenCollection(orgId, OnboardingPaths.PEOPLE) { docs ->
                if (gen != generation) return@listenCollection
                allIds = docs.mapTo(HashSet()) { it.first }
                _people.value = docs.mapNotNull { (id, map) -> personFromMap(id, map)?.let(::seen) }
                    .filter { it.status != OnboardingStatus.DELETED }
                peopleLoaded = true
                refreshLoaded()
            },
            gateway.listenCollection(orgId, OnboardingPaths.CONFIG) { docs ->
                if (gen != generation) return@listenCollection
                val byId = docs.toMap()
                _board.value = byId[OnboardingPaths.BOARD]?.let(::boardFromMap)
                val rawFields = byId[OnboardingPaths.FIELDS]
                storedFields = rawFields?.let(::fieldsFromMap)
                _fieldsLocked.value = rawFields != null && storedFields == null
                _source.value = byId[OnboardingPaths.SOURCE]?.let(::formSourceFromMap)
                synchronized(pendingLock) {
                    val key = onboardingSourceKey(_source.value)
                    // Our own change came back, or the server moved on to something else: it wins.
                    if (pendingSourceKey != null && (key == pendingSourceKey || key != pendingFrom)) clearPending()
                }
                _intake.value = byId[OnboardingPaths.INTAKE]?.let(::intakeFromMap)
                _server.value = byId[OnboardingPaths.SERVER]?.let(::serverInfoFromMap)
                refreshFields()
                configLoaded = true
                refreshLoaded()
            },
        )
        synchronized(lock) { listeners += opened }
    }

    fun stop() {
        val toClose = synchronized(lock) {
            generation++
            listeners.toList().also { listeners.clear() }
        }
        toClose.forEach { runCatching { it.close() } }
        peopleLoaded = false
        configLoaded = false
        storedFields = null
        defaultNames = null
        _people.value = emptyList()
        _board.value = null
        _fields.value = emptyList()
        _fieldsLocked.value = false
        _source.value = null
        _intake.value = null
        _server.value = null
        allIds = emptySet()
        synchronized(pendingLock) { clearPending() }
        _loaded.value = false
    }

    /** Every document id of onboardingPeople, tombstones included. */
    fun knownIds(): Set<String> = allIds

    /**
     * Turns [batch] into cards. Nothing happens until the board is loaded, nor for a batch of a form
     * other than the linked one (CSV is not compared). A new card is made with the gateway's atomic
     * "create if absent" under the response's deterministic id, so two devices (or a device and the
     * server) importing one response at once make one card. Logs counts only.
     */
    suspend fun importBatch(batch: ImportBatch, mode: ImportMode, recordCheck: Boolean): ImportResult {
        val none = ImportResult(0, 0, 0, 0)
        if (!_loaded.value) return none
        val board = _board.value ?: return none
        val epoch = sourceEpoch.get()
        if (!batchMatchesSource(batch, epoch)) return none
        val fields = _fields.value
        val arrival = board.arrivalColumnId
        val columnMin = _people.value
            .filter { it.status == OnboardingStatus.ACTIVE && it.columnId == arrival }
            .minOfOrNull { it.order }
        val byId = _people.value.associateBy { it.id }
        val known = knownIds()
        val now = clock()
        val handled = HashSet<String>()
        var created = 0
        var updated = 0
        var skipped = 0
        var failed = 0
        val ordered = batch.responses.withIndex()
            .sortedWith(compareBy<IndexedValue<RawResponse>> { it.value.receivedAt }.thenBy { it.index })
            .map { it.value }
        for (response in ordered) {
            if (!batchMatchesSource(batch, epoch)) return ImportResult(created, updated, skipped, failed).also(::logImport)
            val id = responseDocId(batch.kind, batch.sourceId, response.responseId)
            if (!handled.add(id)) {
                skipped++
                continue
            }
            val card = byId[id]
            if (mode == ImportMode.REIMPORT && card != null) {
                val changes = reimportChanges(card, batch, response, fields)
                if (changes.isEmpty()) continue
                // The snapshot may be behind: a card another device deleted (a tombstone) or that was purged is not
                // written back into. Only the cards with a change cost this read.
                val onServer = try {
                    gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.PEOPLE, id)?.let { personFromMap(id, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed++
                    continue
                }
                if (onServer == null || (onServer.status != OnboardingStatus.ACTIVE && onServer.status != OnboardingStatus.ARCHIVED)) {
                    skipped++
                    continue
                }
                val data = mapOf("fields" to changes, "lastModified" to firestoreMillis(now))
                if (write(OnboardingPaths.PEOPLE, id, data, merge = true)) updated++ else failed++
                continue
            }
            if (id in known) {
                skipped++
                continue
            }
            val person = importedPerson(batch, response, fields, arrival, importOrder(now, created, columnMin), now)
            when (createIfAbsent(OnboardingPaths.PEOPLE, id, personToMap(person))) {
                true -> created++
                false -> skipped++
                null -> failed++
            }
        }
        val result = ImportResult(created, updated, skipped, failed)
        logImport(result)
        // A write refused here is this device's problem: the shared intake (and its cursor) is left as it was.
        if (recordCheck && failed == 0 && batchMatchesSource(batch, epoch)) {
            val intake = mutableMapOf<String, Any?>(
                "schema" to SCHEMA,
                "lastModified" to firestoreMillis(now),
                "lastCheckAt" to firestoreMillis(now),
                "lastCheckBy" to OnboardingCheckBy.DEVICE.name,
                "lastCheckCount" to created,
                "lastErrorCode" to "",
                "cursor" to batch.cursor,
                "sourceKey" to onboardingSourceKey(batch.kind, batch.sourceId),
            )
            write(OnboardingPaths.CONFIG, OnboardingPaths.INTAKE, intake, merge = true)
        }
        return result
    }

    /**
     * Imports a CSV table: its columns are matched to the fields ([csvMapping]), the fields are saved when that
     * changed them, then the rows become cards. The linked form and its cursor are not touched. Null when the
     * fields had to change and could not be saved (nothing is imported).
     */
    suspend fun importCsv(batch: ImportBatch): ImportResult? {
        // Before the first snapshot the fields are unknown: mapping now would replace the stored ones.
        if (!_loaded.value || _board.value == null) return ImportResult(0, 0, 0, 0)
        val mapping = csvMapping(_fields.value, batch.questions)
        if (mapping.fields != _fields.value && !saveFields(mapping.fields)) return null
        return importBatch(batch.copy(keyToField = mapping.keyToField), ImportMode.NEW_ONLY, recordCheck = false)
    }

    /**
     * Stores a check that could not read the form. The cursor is not touched. With [sourceKey] (the form that was
     * read), nothing is stored once another form is linked or being linked on this device.
     */
    suspend fun recordCheckFailure(code: String, sourceKey: String? = null): Boolean {
        if (!_loaded.value) return false
        if (sourceKey != null) {
            val current = synchronized(pendingLock) { pendingSourceKey ?: onboardingSourceKey(_source.value) }
            if (current != sourceKey) return false
        }
        val now = clock()
        return write(
            OnboardingPaths.CONFIG,
            OnboardingPaths.INTAKE,
            mapOf(
                "schema" to SCHEMA,
                "lastModified" to firestoreMillis(now),
                "lastCheckAt" to firestoreMillis(now),
                "lastCheckBy" to OnboardingCheckBy.DEVICE.name,
                "lastCheckCount" to 0,
                "lastErrorCode" to cleanErrorCode(code),
            ),
            merge = true,
        )
    }

    /** Adapts the fields to the form, stores it as the linked form and forgets the cursor. Imports nothing. */
    suspend fun linkSource(batch: ImportBatch): Boolean = linkSourceWrite(batch) == LinkWrite.LINKED

    /**
     * [linkSource] with its answer. The writes (fields, source, intake) run as one unit the caller cannot cancel:
     * a link either goes through or changes nothing, never a new form with the old fields. A refused source write
     * puts the fields back; when that is refused too the answer is [LinkWrite.FIELDS_UNSURE].
     */
    suspend fun linkSourceWrite(batch: ImportBatch): LinkWrite = switchMutex.withLock {
        withContext(NonCancellable) { linkUnderLock(batch) }
    }

    private suspend fun linkUnderLock(batch: ImportBatch): LinkWrite {
        if (!_loaded.value || _fieldsLocked.value) return LinkWrite.REFUSED
        if (batch.kind !in LINKABLE || idBlank(batch.sourceId)) return LinkWrite.REFUSED
        val source = OnboardingFormSource(batch.kind, batch.sourceId, batch.title, batch.questions, batch.timestamped)
        val key = onboardingSourceKey(source)
        var answer = LinkWrite.REFUSED
        switching(key) {
            val fieldsBefore = _fields.value
            val hadStoredFields = storedFields != null
            if (!saveFields(fieldsForSource(fieldsBefore, batch.questions, detachMissing = true))) return@switching false
            var sourceWritten = false
            try {
                val now = clock()
                if (!write(OnboardingPaths.CONFIG, OnboardingPaths.SOURCE, formSourceToMap(source, now), merge = false)) {
                    return@switching false
                }
                sourceWritten = true
                sourceChanged()
                val linked = write(OnboardingPaths.CONFIG, OnboardingPaths.INTAKE, intakeToMap(OnboardingIntake(sourceKey = key), now), merge = false)
                if (linked) answer = LinkWrite.LINKED
                linked
            } finally {
                // A refused link changes nothing: the old form keeps the fields it had.
                if (!sourceWritten && !restoreFields(fieldsBefore, hadStoredFields)) {
                    println("Onboarding link: fields not restored ${LinkWrite.FIELDS_UNSURE}")
                    answer = LinkWrite.FIELDS_UNSURE
                }
            }
        }
        return answer
    }

    /** Puts the fields back as they were before a link that did not happen; none stored before means none stored after. */
    private suspend fun restoreFields(before: List<OnboardingField>, hadStored: Boolean): Boolean =
        if (hadStored) {
            saveFields(before)
        } else {
            guarded("${OnboardingPaths.CONFIG}/${OnboardingPaths.FIELDS}") {
                gateway.deleteDocument(orgId, OnboardingPaths.CONFIG, OnboardingPaths.FIELDS)
            }
        }

    /** Every field becomes a field filled by hand, then the linked form and its reception link are removed. */
    suspend fun unlinkSource(): Boolean = switchMutex.withLock {
        if (!_loaded.value || _fieldsLocked.value) return@withLock false
        switching("") {
            if (!saveFields(fieldsForSource(_fields.value, emptyList(), detachMissing = true))) return@switching false
            val sourcePath = "${OnboardingPaths.CONFIG}/${OnboardingPaths.SOURCE}"
            if (!guarded(sourcePath) { gateway.deleteDocument(orgId, OnboardingPaths.CONFIG, OnboardingPaths.SOURCE) }) {
                return@switching false
            }
            sourceChanged()
            // Reserved to the organisation admin; a refusal leaves a key that no source uses any more.
            guarded("${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK}") {
                gateway.deleteDocument(orgId, OnboardingPaths.PRIVATE, OnboardingPaths.WEBHOOK)
            }
            true
        }
    }

    // The reception link and the fields of questions that came after the link (Task 12)

    /**
     * Stores [token] as the reception link's secret (`onboardingPrivate/webhook`, organisation admin only), then links
     * the reception link. When it is already the linked source, only the secret changes: the old address stops at
     * once and the questions and fields stay. Refused for a token of another shape, before the board is loaded, while
     * the fields are locked, and while neither stored fields nor the default names are known: the link must leave a
     * fields document behind, because the server answers every delivery with an error without one and never writes
     * it. When the token cannot be written, nothing else is.
     */
    suspend fun createWebhook(token: String): Boolean {
        if (!isHookToken(token)) return false
        if (!_loaded.value || _fieldsLocked.value || _board.value == null) return false
        if (storedFields == null && defaultNames == null) return false
        val now = clock()
        val secret = mapOf(
            "schema" to SCHEMA,
            "lastModified" to firestoreMillis(now),
            "token" to token,
            "createdAt" to firestoreMillis(now),
        )
        if (!write(OnboardingPaths.PRIVATE, OnboardingPaths.WEBHOOK, secret, merge = false)) return false
        val current = _source.value
        val pending = synchronized(pendingLock) { pendingSourceKey }
        if (pending == null && current != null && onboardingSourceKey(current) == HOOK_KEY) {
            return storedFields != null || saveFields(_fields.value)
        }
        return linkSource(ImportBatch(OnboardingSourceKind.WEBHOOK, HOOK_SOURCE_ID, "", emptyList(), emptyList(), ""))
    }

    /** The reception link's secret as the server holds it; null when there is none, it is refused or cannot be read. */
    suspend fun webhookToken(): String? = (readWebhookToken() as? StoredHookToken.Found)?.token

    /** The reception link's secret as the server holds it, telling a missing secret from one that cannot be read. */
    suspend fun readWebhookToken(): StoredHookToken {
        if (!gateway.isAvailable()) return StoredHookToken.Unreadable
        val stored = try {
            gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.PRIVATE, OnboardingPaths.WEBHOOK)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding read failed: ${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK} ${e::class.simpleName}")
            return StoredHookToken.Unreadable
        } ?: return StoredHookToken.Absent
        // A malformed secret is refused by the server: it is no address.
        return (stored["token"] as? String)?.takeIf(::isHookToken)?.let(StoredHookToken::Found) ?: StoredHookToken.Absent
    }

    /**
     * The source and fields documents as the server holds them now, never the listener's copy (which can be a cache, or
     * behind another device's write). [fields] is null when the server has no fields document. Null when either
     * cannot be read, or the stored fields cannot be read by this version.
     */
    private class ServerConfig(val source: OnboardingFormSource?, val fields: List<OnboardingField>?)

    private suspend fun readServerConfig(): ServerConfig? {
        if (!gateway.isAvailable()) return null
        val (rawSource, rawFields) = try {
            gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.CONFIG, OnboardingPaths.SOURCE) to
                gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.CONFIG, OnboardingPaths.FIELDS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding read failed: ${OnboardingPaths.CONFIG} ${e::class.simpleName}")
            return null
        }
        val fields = rawFields?.let(::fieldsFromMap)
        if (rawFields != null && fields == null) return null
        return ServerConfig(rawSource?.let(::formSourceFromMap), fields)
    }

    /**
     * Adds a field for every question of the linked Google form that has none, never detaching and never adopting:
     * answers to a question that came after the link may already be stored under its question id (a check writes cards
     * without fields), so that is the field it gets. Labels lose control and format characters. Works on the server's
     * documents, read just before, and is dropped when another form was linked meanwhile. The reception link is the
     * server's alone: the hook writes its questions and then its fields (with adoption) in two steps, and a device
     * writing in between would undo the adoption. Saved only when it changes; true when the fields show every question.
     * Refused while a link runs, before the board is loaded, while the fields are locked, and while neither stored
     * fields nor the default names are known.
     */
    suspend fun syncFieldsWithSource(): Boolean = switchMutex.withLock {
        if (!_loaded.value || _fieldsLocked.value) return@withLock false
        if (storedFields == null && defaultNames == null) return@withLock false
        if (synchronized(pendingLock) { pendingSourceKey != null }) return@withLock false
        val local = _source.value ?: return@withLock true
        if (local.kind == OnboardingSourceKind.WEBHOOK) return@withLock false
        val server = readServerConfig() ?: return@withLock false
        val source = server.source ?: return@withLock false
        if (source.kind == OnboardingSourceKind.WEBHOOK || onboardingSourceKey(source) != onboardingSourceKey(local)) return@withLock false
        // No fields document on the server: the defaults, as the link would write them.
        val current = server.fields ?: defaultNames?.let(::defaultFields) ?: return@withLock false
        val questions = source.questions.map { it.copy(label = visibleText(it.label)) }
        val next = fieldsForSource(current, questions, detachMissing = false, adopt = false)
        // Last write wins between the read above and this write: another device saving the fields in that instant
        // loses its change. The window is one round trip; the next sync adds back any question left out.
        next == current || saveFields(next)
    }

    /**
     * Appends to the linked Google form the questions of [batch] it does not list yet (a question added to the form
     * after the link), so [syncFieldsWithSource] gives them fields. Known questions keep their label. False for a batch
     * of another form or kind, or while a link runs; true when nothing had to be added.
     */
    suspend fun addNewQuestions(batch: ImportBatch): Boolean = switchMutex.withLock {
        if (!_loaded.value) return@withLock false
        if (batch.kind != OnboardingSourceKind.GOOGLE_FORMS && batch.kind != OnboardingSourceKind.GOOGLE_SHEETS) return@withLock false
        val source = _source.value ?: return@withLock false
        if (synchronized(pendingLock) { pendingSourceKey != null }) return@withLock false
        val key = onboardingSourceKey(batch.kind, batch.sourceId)
        if (onboardingSourceKey(source) != key) return@withLock false
        questionsWithNew(source.questions, batch.questions) ?: return@withLock true
        writeQuestions(key) { stored -> questionsWithNew(stored, batch.questions) ?: stored }
    }

    /**
     * Removes the reception link's received fields that hold no answer on any card ([unusedReceivedFields]) and forgets
     * their questions, so they do not come back as fields. Works on the server's documents. The number removed; null
     * when it was refused (no reception link, fields locked or never stored, a read or write refused).
     */
    suspend fun removeUnusedReceivedFields(): Int? = switchMutex.withLock {
        hookSourceForCleaning() ?: return@withLock null
        val server = readServerConfig() ?: return@withLock null
        if (server.source?.let(::onboardingSourceKey) != HOOK_KEY) return@withLock null
        val fields = server.fields ?: return@withLock null
        val unused = unusedReceivedFields(fields, _people.value)
        if (unused.isEmpty()) return@withLock 0
        val keys = unused.mapTo(HashSet()) { idTrim(it.sourceKey) }
        // The questions first: fields removed while their questions stay would come back at the next sync.
        if (!writeQuestions(HOOK_KEY) { stored -> stored.filter { idTrim(it.key) !in keys } }) return@withLock null
        val ids = unused.mapTo(HashSet()) { it.id }
        if (!saveFields(fields.filter { it.id !in ids })) return@withLock null
        unused.size
    }

    /**
     * After a new reception link: forgets every question received so far (the next answer brings its questions again,
     * up to 60 at once) and removes the received fields that hold no answer. Fields that hold answers keep their
     * question, so the next answer fills them again. Works on the server's documents. False when refused.
     */
    suspend fun forgetWebhookQuestions(): Boolean = switchMutex.withLock {
        hookSourceForCleaning() ?: return@withLock false
        val server = readServerConfig() ?: return@withLock false
        if (server.source?.let(::onboardingSourceKey) != HOOK_KEY) return@withLock false
        val fields = server.fields ?: return@withLock false
        val unused = unusedReceivedFields(fields, _people.value).mapTo(HashSet()) { it.id }
        if (!writeQuestions(HOOK_KEY) { emptyList() }) return@withLock false
        unused.isEmpty() || saveFields(fields.filter { it.id !in unused })
    }

    /** The linked reception link when its fields may be cleaned now. Only under [switchMutex]. */
    private fun hookSourceForCleaning(): OnboardingFormSource? {
        if (!_loaded.value || _fieldsLocked.value || storedFields == null) return null
        if (synchronized(pendingLock) { pendingSourceKey != null }) return null
        return _source.value?.takeIf { onboardingSourceKey(it) == HOOK_KEY }
    }

    /**
     * Writes the question list [change] makes of the stored one, read from the server just before; dropped (false) when
     * the linked form is no longer [expectedKey] or the source cannot be read. True without a write when nothing
     * changes. A merge of the list, not a transaction: a write by another device between the read and this write is
     * lost (last write wins); the next check adds back a question left out.
     */
    private suspend fun writeQuestions(
        expectedKey: String,
        change: (List<OnboardingQuestion>) -> List<OnboardingQuestion>,
    ): Boolean {
        val stored = try {
            gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.CONFIG, OnboardingPaths.SOURCE)?.let(::formSourceFromMap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding read failed: ${OnboardingPaths.CONFIG}/${OnboardingPaths.SOURCE} ${e::class.simpleName}")
            return false
        } ?: return false
        if (onboardingSourceKey(stored) != expectedKey) return false
        val next = change(stored.questions)
        if (next == stored.questions) return true
        return write(
            OnboardingPaths.CONFIG,
            OnboardingPaths.SOURCE,
            mapOf("questions" to questionsToList(next), "lastModified" to firestoreMillis(clock())),
            merge = true,
        )
    }

    /** True once the running switch wrote or deleted the source. Only touched under [switchMutex]. */
    @Volatile private var switchChangedSource = false

    /** Called by a switch once its source write or delete succeeded: the pending key is then the listener's to settle. */
    private fun sourceChanged() {
        switchChangedSource = true
        settleSwitch()
    }

    /**
     * Runs one link or unlink with [key] pending. Until the source itself is changed, any way out (false,
     * an error, a cancellation) gives the listener's view back, so the old form keeps importing.
     * Only called under [switchMutex].
     */
    private suspend fun switching(key: String, body: suspend () -> Boolean): Boolean {
        switchChangedSource = false
        beginSwitch(key)
        try {
            return body()
        } finally {
            if (!switchChangedSource) abandonSwitch(key)
        }
    }

    /** Before any write of a link or unlink: imports in flight stop, batches of the old form are refused. */
    private fun beginSwitch(key: String) = synchronized(pendingLock) {
        sourceEpoch.incrementAndGet()
        pendingFrom = onboardingSourceKey(_source.value)
        pendingSourceKey = key
    }

    /** The source was not changed: the listener's view is right again. Always false, for the caller to return. */
    private fun abandonSwitch(key: String): Boolean {
        synchronized(pendingLock) { if (pendingSourceKey == key) clearPending() }
        return false
    }

    /** The source write is done: clears the pending key at once if the listener already shows it. */
    private fun settleSwitch() = synchronized(pendingLock) {
        if (pendingSourceKey != null && pendingSourceKey == onboardingSourceKey(_source.value)) clearPending()
    }

    private fun clearPending() {
        pendingSourceKey = null
        pendingFrom = null
    }

    /** CSV is never compared; the other kinds must be the linked form, unchanged since the import began. */
    private fun batchMatchesSource(batch: ImportBatch, epoch: Int): Boolean {
        if (epoch != sourceEpoch.get()) return false
        return when (batch.kind) {
            OnboardingSourceKind.CSV -> true
            OnboardingSourceKind.MANUAL -> false
            else -> (pendingSourceKey ?: onboardingSourceKey(_source.value)) == onboardingSourceKey(batch.kind, batch.sourceId)
        }
    }

    /**
     * The fields a re-import changes on [card]: new or different answers, and answers that are gone
     * (written as ""), never on a field corrected by hand nor on an inactive field.
     */
    private fun reimportChanges(
        card: OnboardingPerson,
        batch: ImportBatch,
        response: RawResponse,
        fields: List<OnboardingField>,
    ): Map<String, String> {
        val answers = answersToFields(response.answers, fields, batch.keyToField)
        val changes = LinkedHashMap<String, String>()
        for ((fieldId, value) in answers) {
            if (fieldId in card.edited) continue
            if (card.fields[fieldId].orEmpty() != value) changes[fieldId] = value
        }
        val inactive = fields.filter { !it.active }.mapTo(HashSet()) { it.id }
        for (question in batch.questions) {
            val key = idTrim(question.key)
            if (key.isEmpty()) continue
            val fieldId = batch.keyToField[key]
                ?: fields.firstOrNull { idTrim(it.sourceKey) == key }?.id
                ?: continue
            if (fieldId in inactive || fieldId in card.edited || fieldId in answers) continue
            if (card.fields[fieldId].orEmpty().isNotEmpty()) changes[fieldId] = ""
        }
        return changes
    }

    private fun logImport(result: ImportResult) {
        println("Onboarding import: ${result.created} created, ${result.updated} updated, ${result.skipped} skipped, ${result.failed} failed")
    }

    /** True when created, false when the document already exists, null when the write failed. */
    private suspend fun createIfAbsent(collection: String, docId: String, data: Map<String, Any?>): Boolean? {
        if (!gateway.isAvailable()) return null
        return try {
            gateway.createDocumentIfAbsent(orgId, collection, docId, data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding create failed: $collection/$docId ${e::class.simpleName}")
            null
        }
    }

    /**
     * Creates the default board the first time the space is opened. Never writes the fields
     * document (reserved to org admins): [fields] shows the defaults until one is saved.
     */
    suspend fun ensureDefaults(names: OnboardingDefaultNames): OnboardingDefaultsResult {
        defaultNames = names
        refreshFields()
        if (!_loaded.value) return OnboardingDefaultsResult.WAITING
        if (_board.value != null) return OnboardingDefaultsResult.PRESENT
        return try {
            val created = gateway.createDocumentIfAbsent(
                orgId,
                OnboardingPaths.CONFIG,
                OnboardingPaths.BOARD,
                boardToMap(defaultBoard(names), clock()),
            )
            if (created) OnboardingDefaultsResult.CREATED else OnboardingDefaultsResult.PRESENT
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding default board failed: ${e::class.simpleName}")
            OnboardingDefaultsResult.FAILED
        }
    }

    suspend fun addPerson(values: Map<String, String>): Boolean {
        val board = _board.value ?: return false
        val arrival = board.arrivalColumnId
        val smallest = _people.value
            .filter { it.status == OnboardingStatus.ACTIVE && it.columnId == arrival }
            .minOfOrNull { it.order }
        val now = clock()
        val person = OnboardingPerson(
            id = newId(),
            status = OnboardingStatus.ACTIVE,
            columnId = arrival,
            order = orderBetween(null, smallest),
            seen = true,
            createdAt = now,
            archivedAt = 0L,
            lastModified = now,
            source = OnboardingSource(OnboardingSourceKind.MANUAL),
            fields = values.mapValues { cleanText(it.value) }.filterValues { it.isNotEmpty() },
            edited = emptySet(),
            checks = emptyMap(),
            note = "",
        )
        return write(OnboardingPaths.PEOPLE, person.id, personToMap(person), merge = false)
    }

    suspend fun movePerson(id: String, toColumnId: String, before: OnboardingPerson?, after: OnboardingPerson?): Boolean {
        if (find(id) == null) return false
        var beforeOrder = before?.order
        var afterOrder = after?.order
        if (gapTooTight(beforeOrder, afterOrder)) {
            val column = _people.value
                .filter { it.status == OnboardingStatus.ACTIVE && it.columnId == toColumnId && it.id != id }
                .sortedWith(compareBy<OnboardingPerson> { it.order }.thenByDescending { it.createdAt })
            val renumbered = column.mapIndexed { i, p -> p.id to i.toDouble() }.toMap()
            for (p in column) {
                val order = renumbered.getValue(p.id)
                if (p.order == order) continue
                if (!patch(p.id, mapOf("order" to order))) return false
            }
            beforeOrder = before?.let { renumbered[it.id] } ?: beforeOrder
            afterOrder = after?.let { renumbered[it.id] } ?: afterOrder
        }
        return patch(
            id,
            mapOf(
                "columnId" to toColumnId,
                "order" to orderBetween(beforeOrder, afterOrder),
                "seen" to true,
            ),
        )
    }

    /**
     * Moves the cards [ids], in this order, into [toColumnId] between [before] and [after], with strictly
     * increasing orders; the column is renumbered first when they would sit too close, as in [movePerson].
     * Cards no longer active on the board are skipped. A failed renumbering fails every card.
     */
    suspend fun movePeople(ids: List<String>, toColumnId: String, before: OnboardingPerson?, after: OnboardingPerson?): OnboardingBulkResult {
        val moving = activeIds(ids)
        if (moving.isEmpty()) return OnboardingBulkResult(0, emptyList())
        var beforeOrder = before?.order
        var afterOrder = after?.order
        if (spreadTooTight(beforeOrder, afterOrder, moving.size)) {
            val column = _people.value
                .filter { it.status == OnboardingStatus.ACTIVE && it.columnId == toColumnId && it.id !in moving }
                .sortedWith(compareBy<OnboardingPerson> { it.order }.thenByDescending { it.createdAt })
            val renumbered = column.mapIndexed { i, p -> p.id to i.toDouble() }.toMap()
            for (p in column) {
                val order = renumbered.getValue(p.id)
                if (p.order == order) continue
                if (!patch(p.id, mapOf("order" to order))) return OnboardingBulkResult(0, moving)
            }
            beforeOrder = before?.let { renumbered[it.id] } ?: beforeOrder
            afterOrder = after?.let { renumbered[it.id] } ?: afterOrder
        }
        val orders = spreadOrders(beforeOrder, afterOrder, moving.size)
        return eachOf(moving) { id, i -> patch(id, mapOf("columnId" to toColumnId, "order" to orders[i], "seen" to true)) }
    }

    /** [archive] on each card still active on the board. */
    suspend fun archivePeople(ids: List<String>): OnboardingBulkResult = eachOf(activeIds(ids)) { id, _ -> archive(id) }

    /** [delete] on each card still active on the board: the same rules as one delete. */
    suspend fun deletePeople(ids: List<String>): OnboardingBulkResult = eachOf(activeIds(ids)) { id, _ -> delete(id) }

    private fun activeIds(ids: List<String>): List<String> {
        val active = _people.value.filter { it.status == OnboardingStatus.ACTIVE }.map { it.id }.toSet()
        return ids.distinct().filter { it in active }
    }

    private suspend fun eachOf(ids: List<String>, write: suspend (id: String, index: Int) -> Boolean): OnboardingBulkResult {
        val failed = ArrayList<String>()
        ids.forEachIndexed { i, id -> if (!write(id, i)) failed += id }
        if (failed.isNotEmpty()) println("Onboarding bulk write: ${ids.size - failed.size} done, ${failed.size} failed")
        return OnboardingBulkResult(ids.size - failed.size, failed)
    }

    suspend fun setCheck(id: String, checkId: String, on: Boolean): Boolean =
        patch(id, mapOf("checks" to mapOf(checkId to mapOf("on" to on, "at" to firestoreMillis(clock()), "by" to actor()))))

    /** Only this field's value and marker are sent, so corrections made elsewhere are kept. */
    suspend fun setField(id: String, fieldId: String, value: String): Boolean = patch(
        id,
        mapOf(
            "fields" to mapOf(fieldId to cleanText(value)),
            "edited" to mapOf(fieldId to true),
        ),
    )

    suspend fun setNote(id: String, note: String): Boolean = patch(id, mapOf("note" to cleanText(note)))

    suspend fun markSeen(id: String): Boolean = patch(id, mapOf("seen" to true))

    /** Writes the card's `noctulist` with its five keys; an unknown card is refused. */
    suspend fun setAccount(id: String, account: OnboardingAccount): Boolean = patch(id, accountPatch(account, clock()))

    /**
     * [setAccount] in one transaction, only while the card's stored `formId` is still [expectedFormId] and the card is
     * not a tombstone. False when another write came first, and when the write itself failed.
     */
    suspend fun setAccountIfFormId(id: String, expectedFormId: String, account: OnboardingAccount): Boolean {
        if (find(id) == null || !gateway.isAvailable()) return false
        val expected = expectedFormId.trim()
        return try {
            gateway.claimDocument(
                orgId,
                OnboardingPaths.PEOPLE,
                id,
                claimable = { stored ->
                    val person = personFromMap(id, stored)
                    person != null && person.status != OnboardingStatus.DELETED && person.account.formId.trim() == expected
                },
                claimFields = accountPatch(account, clock()),
            ) != null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding write failed: ${OnboardingPaths.PEOPLE}/$id ${e::class.simpleName}")
            false
        }
    }

    /** The card as this device shows it: its `workspace` seen through the simulation switch ([seenIn]). */
    private fun seen(person: OnboardingPerson): OnboardingPerson {
        val shown = person.workspace.seenIn(workspaceSimulated)
        return if (shown == person.workspace) person else person.copy(workspace = shown)
    }

    /**
     * Writes the card's `workspace` in one transaction, as a compare-and-set ([workspaceWriteAllowed]): a first
     * account only on a card that has none, then only the same account, never at a lower state, never another
     * address. A write that would only lower the state or the mail date is written with the card's higher ones kept
     * (what is left to do still goes in). Nothing is written on an unknown card or a tombstone. While the simulation
     * is on, the write carries `sim` and never lands on a real account; off, it takes the place of a simulated one.
     */
    suspend fun setWorkspace(id: String, workspace: WorkspaceAccount): WorkspaceWrite {
        // Not the snapshot: after an account was created the card must learn of it even if the board stopped
        // meanwhile (the admin area left). The transaction checks that the card is there and no tombstone.
        if (!gateway.isAvailable()) return WorkspaceWrite.Failed
        var next = workspace.copy(sim = workspaceSimulated)
        repeat(2) {
            var seen: WorkspaceAccount? = null
            val claimed = try {
                gateway.claimDocument(
                    orgId,
                    OnboardingPaths.PEOPLE,
                    id,
                    claimable = { stored ->
                        val person = personFromMap(id, stored)?.takeIf { it.status != OnboardingStatus.DELETED }
                        seen = person?.workspace
                        person != null && workspaceWriteAsIs(person.workspace, next, workspaceSimulated)
                    },
                    claimFields = mapOf("workspace" to workspaceToMap(next), "lastModified" to firestoreMillis(clock())),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Onboarding write failed: ${OnboardingPaths.PEOPLE}/$id ${e::class.simpleName}")
                null
            }
            if (claimed != null) return WorkspaceWrite.Saved(next)
            val raw = seen ?: return WorkspaceWrite.Failed
            // Allowed at the last look: the transaction itself failed.
            if (workspaceWriteAsIs(raw, next, workspaceSimulated)) return WorkspaceWrite.Failed
            val stored = raw.seenIn(workspaceSimulated)
            if (stored.state == WorkspaceState.NONE || stored.state == WorkspaceState.UNKNOWN || stored.sim != next.sim ||
                !sameWorkspaceRecord(stored, next)
            ) {
                return WorkspaceWrite.Conflict(stored)
            }
            // Only a later state or mail date is in the way (another device's write): keep them.
            next = next.copy(state = maxOf(stored.state, next.state), mailAt = maxOf(stored.mailAt, next.mailAt))
        }
        return WorkspaceWrite.Failed
    }

    /**
     * « Effacer le compte fictif »: while the simulation is on, removes the card's `workspace` when it is still a
     * simulated one (checked in the transaction); a real account is never touched. True when it was removed.
     */
    suspend fun clearSimulatedWorkspace(id: String): Boolean {
        if (!workspaceSimulated || find(id) == null || !gateway.isAvailable()) return false
        return try {
            gateway.claimDocument(
                orgId,
                OnboardingPaths.PEOPLE,
                id,
                claimable = { stored ->
                    val person = personFromMap(id, stored)?.takeIf { it.status != OnboardingStatus.DELETED }
                    person != null && person.workspace.sim
                },
                // The merge of every key back to an empty block: read as no account by every version.
                claimFields = mapOf("workspace" to workspaceToMap(WorkspaceAccount()), "lastModified" to firestoreMillis(clock())),
            ) != null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding write failed: ${OnboardingPaths.PEOPLE}/$id ${e::class.simpleName}")
            false
        }
    }

    /** The card's `workspace` as the server holds it now, for a check right before a step that must not run twice. */
    suspend fun workspaceOnServer(id: String): ServerCard {
        if (!gateway.isAvailable()) return ServerCard.Unreadable
        val stored = try {
            gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.PEOPLE, id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ServerCard.Unreadable
        } ?: return ServerCard.Gone
        val person = personFromMap(id, stored) ?: return ServerCard.Unreadable
        if (person.status == OnboardingStatus.DELETED) return ServerCard.Gone
        return ServerCard.Found(active = person.status == OnboardingStatus.ACTIVE, workspace = person.workspace.seenIn(workspaceSimulated))
    }

    /** The card's account as the server holds it; null when unreadable, absent or a tombstone. */
    suspend fun accountOnServer(id: String): OnboardingAccount? {
        if (!gateway.isAvailable()) return null
        val stored = try {
            gateway.readDocumentFromServerOrThrow(orgId, OnboardingPaths.PEOPLE, id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        val person = personFromMap(id, stored) ?: return null
        return if (person.status == OnboardingStatus.DELETED) null else person.account
    }

    suspend fun archive(id: String): Boolean =
        patch(id, mapOf("status" to OnboardingStatus.ARCHIVED.name, "archivedAt" to firestoreMillis(clock())))

    suspend fun restore(id: String): Boolean =
        patch(id, mapOf("status" to OnboardingStatus.ACTIVE.name, "archivedAt" to firestoreMillis(0L)))

    /** A manual person is removed; an imported one leaves a tombstone so the import skips it. */
    suspend fun delete(id: String): Boolean {
        val person = find(id) ?: return false
        return remove(person)
    }

    /**
     * Deletes the archives older than the retention, on server-confirmed state only: nothing while the
     * server cannot be reached; the retention is the organisation's value read from the server, combined
     * with [localMonths] (this device's copy, which may hold a change not pushed yet) so that the longer
     * one wins and "never" (0) on either side keeps everything; each candidate is read again from the
     * server and deleted only when it is still archived before the cutoff there. Logs counts only.
     */
    suspend fun purgeArchives(localMonths: Int): OnboardingPurgeResult {
        val none = OnboardingPurgeResult(0, 0)
        if (localMonths <= 0 || !gateway.isAvailable() || !serverReachable()) return none
        val serverMonths = try {
            val raw = gateway.getDocumentFromServer(orgId, INSTITUTION_SETTINGS, InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS)
            // Absent: the organisation never changed it, so it is the default of 12 months.
            if (raw == null) DEFAULT_ARCHIVE_MONTHS else raw["value"]?.toString()?.trim()?.toIntOrNull() ?: return none
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return none
        }
        if (serverMonths <= 0) return none
        val cutoff = archiveCutoff(clock(), maxOf(localMonths, serverMonths)) ?: return none
        val candidates = _people.value.filter { it.status == OnboardingStatus.ARCHIVED && it.archivedAt in 1L until cutoff }
        var deleted = 0
        var failed = 0
        for (candidate in candidates) {
            val onServer = try {
                gateway.getDocumentFromServer(orgId, OnboardingPaths.PEOPLE, candidate.id)
                    ?.let { personFromMap(candidate.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed++
                continue
            } ?: continue
            if (onServer.status != OnboardingStatus.ARCHIVED || onServer.archivedAt !in 1L until cutoff) continue
            if (remove(onServer)) deleted++ else failed++
        }
        if (candidates.isNotEmpty()) println("Onboarding archive purge: $deleted deleted, $failed failed")
        return OnboardingPurgeResult(deleted, failed)
    }

    suspend fun saveBoard(board: OnboardingBoard): Boolean =
        write(OnboardingPaths.CONFIG, OnboardingPaths.BOARD, boardToMap(board, clock()), merge = false)

    /**
     * Moves the column's people (active and archived) to the arrival column, after its cards and
     * in their relative order, then saves the board without the column. Refuses the arrival column.
     */
    suspend fun deleteColumn(columnId: String): Boolean {
        val board = _board.value ?: return false
        if (columnId == board.arrivalColumnId) return false
        if (board.columns.none { it.id == columnId }) return false
        val arrival = board.arrivalColumnId
        val people = _people.value
        var next = (people.filter { it.columnId == arrival }.maxOfOrNull { it.order } ?: -1.0) + 1.0
        val moving = people
            .filter { it.columnId == columnId }
            .sortedWith(compareBy<OnboardingPerson> { it.order }.thenByDescending { it.createdAt })
        for (p in moving) {
            if (!patch(p.id, mapOf("columnId" to arrival, "order" to next))) return false
            next += 1.0
        }
        return saveBoard(board.copy(columns = board.columns.filter { it.id != columnId }))
    }

    /** Refused while [fieldsLocked]: a document this version cannot read is never replaced. */
    suspend fun saveFields(fields: List<OnboardingField>): Boolean {
        if (_fieldsLocked.value) return false
        return write(OnboardingPaths.CONFIG, OnboardingPaths.FIELDS, fieldsToMap(fields, clock()), merge = false)
    }

    private fun find(id: String): OnboardingPerson? = _people.value.firstOrNull { it.id == id }

    private suspend fun remove(person: OnboardingPerson): Boolean =
        if (person.source.kind == OnboardingSourceKind.MANUAL) {
            guarded("${OnboardingPaths.PEOPLE}/${person.id}") { gateway.deleteDocument(orgId, OnboardingPaths.PEOPLE, person.id) }
        } else {
            write(OnboardingPaths.PEOPLE, person.id, tombstoneMap(person, clock()), merge = false)
        }

    /**
     * Merge write of [changes] plus `lastModified` on one known card. An unknown id is refused, so
     * a card deleted on another device is not brought back as a bare stub.
     */
    private suspend fun patch(id: String, changes: Map<String, Any?>): Boolean =
        find(id) != null && write(OnboardingPaths.PEOPLE, id, changes + ("lastModified" to firestoreMillis(clock())), merge = true)

    private suspend fun write(collection: String, docId: String, data: Map<String, Any?>, merge: Boolean): Boolean =
        guarded("$collection/$docId") { gateway.setPlainDocument(orgId, collection, docId, data, merge) }

    /** Logs the document path and the error's class only, so no value can reach a log. */
    private suspend fun guarded(path: String, block: suspend () -> Unit): Boolean {
        if (!gateway.isAvailable()) return false
        return try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding write failed: $path ${e::class.simpleName}")
            false
        }
    }

    private fun refreshFields() {
        _fields.value = storedFields ?: defaultNames?.let(::defaultFields) ?: emptyList()
    }

    private companion object {
        const val INSTITUTION_SETTINGS = "institutionSettings"
        const val DEFAULT_ARCHIVE_MONTHS = 12
        const val HOOK_SOURCE_ID = "hook"
        val HOOK_KEY = onboardingSourceKey(OnboardingSourceKind.WEBHOOK, HOOK_SOURCE_ID)
        val LINKABLE = setOf(OnboardingSourceKind.GOOGLE_FORMS, OnboardingSourceKind.GOOGLE_SHEETS, OnboardingSourceKind.WEBHOOK)
    }

    private fun refreshLoaded() {
        _loaded.value = peopleLoaded && configLoaded
    }
}
