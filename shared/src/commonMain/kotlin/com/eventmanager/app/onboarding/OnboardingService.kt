package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.FirestoreGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
                storedFields = byId[OnboardingPaths.FIELDS]?.let(::fieldsFromMap)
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
        _loaded.value = false
    }

    /**
     * Creates the default board the first time the space is opened. Never writes the fields
     * document (reserved to org admins): [fields] shows the defaults until one is saved.
     */
    suspend fun ensureDefaults(names: OnboardingDefaultNames) {
        defaultNames = names
        refreshFields()
        if (!_loaded.value || _board.value != null) return
        try {
            gateway.createDocumentIfAbsent(
                orgId,
                OnboardingPaths.CONFIG,
                OnboardingPaths.BOARD,
                boardToMap(defaultBoard(names), clock()),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding default board failed: ${e.message}")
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
        patch(id, mapOf("checks" to mapOf(checkId to mapOf("on" to on, "at" to clock(), "by" to actor()))))

    suspend fun setField(id: String, fieldId: String, value: String): Boolean {
        val person = find(id) ?: return false
        return patch(
            id,
            mapOf(
                "fields" to mapOf(fieldId to cleanText(value)),
                "edited" to (person.edited + fieldId).toList(),
            ),
        )
    }

    suspend fun setNote(id: String, note: String): Boolean = patch(id, mapOf("note" to cleanText(note)))

    suspend fun markSeen(id: String): Boolean = patch(id, mapOf("seen" to true))

    suspend fun archive(id: String): Boolean =
        patch(id, mapOf("status" to OnboardingStatus.ARCHIVED.name, "archivedAt" to clock()))

    suspend fun restore(id: String): Boolean =
        patch(id, mapOf("status" to OnboardingStatus.ACTIVE.name, "archivedAt" to 0L))

    /** A manual person is removed; an imported one leaves a tombstone so the import skips it. */
    suspend fun delete(id: String): Boolean {
        val person = find(id) ?: return false
        return remove(person)
    }

    /** Deletes archives older than [months] (0 = never). Returns how many were deleted. */
    suspend fun purgeArchives(months: Int): Int {
        val cutoff = archiveCutoff(clock(), months) ?: return 0
        return _people.value
            .filter { it.status == OnboardingStatus.ARCHIVED && it.archivedAt in 1L until cutoff }
            .count { remove(it) }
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

    suspend fun saveFields(fields: List<OnboardingField>): Boolean =
        write(OnboardingPaths.CONFIG, OnboardingPaths.FIELDS, fieldsToMap(fields, clock()), merge = false)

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
        find(id) != null && write(OnboardingPaths.PEOPLE, id, changes + ("lastModified" to clock()), merge = true)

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

    private fun refreshLoaded() {
        _loaded.value = peopleLoaded && configLoaded
    }
}
