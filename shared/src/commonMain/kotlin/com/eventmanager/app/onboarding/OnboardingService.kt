package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.data.sync.InstitutionSettingsKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

/** Outcome of one archive purge: people deleted, and deletes that failed. */
data class OnboardingPurgeResult(val deleted: Int, val failed: Int)

/**
 * Live board of the "Intégration" space: listens to `onboardingPeople` and `onboardingConfig`
 * and owns every write to them. Card changes are merge writes of only the keys they change, so
 * two devices editing different parts of one card at once both keep their change.
 */
class OnboardingService(
    private val orgId: String,
    private val gateway: FirestoreGateway,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String,
    private val actor: () -> String,
    /** Whether the server confirmed the app's last read; the board's own listener does not tell. */
    private val serverReachable: () -> Boolean = gateway::isServerReachable,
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
                _people.value = docs.mapNotNull { (id, map) -> personFromMap(id, map) }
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
        _loaded.value = false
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
            println("Onboarding default board failed: ${e.message}")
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
            guarded { gateway.deleteDocument(orgId, OnboardingPaths.PEOPLE, person.id) }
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
        guarded { gateway.setPlainDocument(orgId, collection, docId, data, merge) }

    private suspend fun guarded(block: suspend () -> Unit): Boolean {
        if (!gateway.isAvailable()) return false
        return try {
            block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding write failed: ${e.message}")
            false
        }
    }

    private fun refreshFields() {
        _fields.value = storedFields ?: defaultNames?.let(::defaultFields) ?: emptyList()
    }

    private companion object {
        const val INSTITUTION_SETTINGS = "institutionSettings"
        const val DEFAULT_ARCHIVE_MONTHS = 12
    }

    private fun refreshLoaded() {
        _loaded.value = peopleLoaded && configLoaded
    }
}
