package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.data.utils.NanoIdGenerator
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What a door action knows about an entry; the recorder adds the id, time, night, device and repeat flag. */
data class EntryDraft(
    val kind: EntryKind,
    val personId: String,
    val personName: String,
    val reason: EntryReason,
    val via: EntryVia,
    val people: Int = 1,
    val orgId: String = "",
    val venueName: String = "",
    val jobId: String? = null,
)

/**
 * The record of every entry at the door, Firebase only (`orgs/{org}/entries`). Keeps a live list of the
 * current and previous night for every organisation this device syncs, shows what this device recorded
 * at once (before the server has it, and while offline), and loads older nights for statistics.
 * With [enabled] false (Google Sheets) it records nothing and its lists stay empty.
 */
class EntriesRecorder(
    private val gateway: () -> FirestoreGateway?,
    private val enabled: () -> Boolean,
    private val orgIds: () -> List<String>,
    /** The organisation to write to when the person carries none. */
    private val fallbackOrgId: () -> String,
    private val offsetHours: () -> Int,
    private val deviceId: () -> String,
    private val email: () -> String,
    private val scope: CoroutineScope,
    private val zone: ZoneId = AppTimeZone.zoneId,
    private val now: () -> Long = System::currentTimeMillis,
    /** False while the mandatory-update lock pauses every write: nothing is recorded, nothing is shown as done. */
    private val writable: () -> Boolean = { true },
) {
    private val lock = Any()
    private val byOrg = HashMap<String, List<EntryRecord>>()
    private val sentHere = LinkedHashMap<String, EntryRecord>()
    private val listeners = mutableListOf<AutoCloseable>()
    private var listened: Pair<Set<String>, String>? = null
    private val rangeCache = HashMap<Pair<String, String>, List<EntryRecord>>()
    private val _entriesTonight = MutableStateFlow<List<EntryRecord>>(emptyList())

    /** Entries of the current and previous night, newest first. */
    val entriesTonight: StateFlow<List<EntryRecord>> = _entriesTonight.asStateFlow()

    val isEnabled: Boolean get() = enabled()

    /** The current night, as [EntryDocs.dayOf] writes it. */
    fun today(): String = EntryDocs.dayOf(now(), zone, offsetHours())

    /**
     * Follows the organisations and the night of now. Cheap when nothing changed; call it on a clock
     * (the night moves at the date change) and after an organisation switch.
     */
    fun refresh() {
        val source = gateway()
        if (!enabled() || source == null) {
            synchronized(lock) {
                sentHere.clear()
                rangeCache.clear()
            }
            stop()
            return
        }
        val today = today()
        val wanted = orgIds().map { it.trim() }.filter { it.isNotEmpty() }.toSet() to today
        synchronized(lock) { if (wanted == listened) return }
        stop()
        val from = LocalDate.parse(today).minusDays(1).toString()
        synchronized(lock) {
            listened = wanted
            // Another organisation or a new night: older ranges may now miss entries.
            rangeCache.clear()
        }
        for (org in wanted.first) {
            source.listenCollectionRange(org, EntryDocs.COLLECTION, "day", from, today) { docs ->
                val parsed = docs.mapNotNull { (id, data) -> EntryDocs.fromMap(org, id, data) }
                synchronized(lock) { byOrg[org] = parsed }
                republish()
            }?.let { closer -> synchronized(lock) { listeners += closer } }
        }
    }

    fun stop() {
        val closing = synchronized(lock) {
            val copy = listeners.toList()
            listeners.clear()
            listened = null
            byOrg.clear()
            copy
        }
        closing.forEach { runCatching { it.close() } }
        republish()
    }

    /** The last entry of this person tonight, companions brought by them ([EntryKind.FRIEND]) left out. */
    fun lastEntryTonight(personId: String): EntryRecord? {
        if (personId.isBlank()) return null
        val today = today()
        return _entriesTonight.value
            .filter { it.day == today && it.personId == personId && it.kind != EntryKind.FRIEND }
            .maxByOrNull { it.at }
    }

    /**
     * Records one entry and returns it at once, flagged [EntryRecord.repeat] when the person was already
     * in tonight. The write runs on the scope; Firestore keeps it while offline. Null when disabled.
     * [id] must be made once per door action, so a retry of that action writes the same document.
     */
    fun record(draft: EntryDraft, id: String = NanoIdGenerator.generateEntryId()): EntryRecord? {
        if (!enabled() || draft.personId.isBlank()) return null
        if (!writable()) return null
        val orgId = draft.orgId.trim().ifEmpty { fallbackOrgId().trim() }
        if (orgId.isEmpty()) return null
        val at = now()
        val repeat = draft.kind != EntryKind.FRIEND && lastEntryTonight(draft.personId) != null
        val entry = EntryRecord(
            id = id,
            orgId = orgId,
            day = EntryDocs.dayOf(at, zone, offsetHours()),
            at = at,
            kind = draft.kind,
            personId = draft.personId,
            personName = draft.personName.trim(),
            people = draft.people.coerceIn(1, EntryDocs.MAX_PEOPLE),
            reason = draft.reason,
            via = draft.via,
            venueName = draft.venueName,
            jobId = draft.jobId?.takeIf { it.isNotBlank() },
            deviceId = deviceId(),
            byEmail = email(),
            repeat = repeat,
        )
        synchronized(lock) {
            if (entry.id in sentHere) return sentHere[entry.id]
            sentHere[entry.id] = entry
        }
        republish()
        scope.launch { write(entry) }
        return entry
    }

    private suspend fun write(entry: EntryRecord) {
        val source = gateway() ?: return
        try {
            source.setPlainDocument(entry.orgId, EntryDocs.COLLECTION, entry.id, EntryDocs.toMap(entry), merge = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Entry write failed for ${entry.id}: ${e.message}")
            // Refused by the rules (not republished yet) or paused by the update lock: it will never
            // land, so stop showing it.
            if (isFirestorePermissionDenied(e) || e is RequiredUpdateLock.PausedException) {
                synchronized(lock) { sentHere.remove(entry.id) }
                republish()
            }
        }
    }

    /**
     * Entries of the nights [fromDay] to [toDay] ("yyyy-MM-dd", both included) of every organisation this
     * device syncs, oldest first. Cached per range; the current and previous night always come from the
     * live list. Throws when a read fails, so a statistic never shows a partial night as complete.
     */
    suspend fun loadEntries(fromDay: String, toDay: String): List<EntryRecord> {
        val source = gateway()
        if (!enabled() || source == null || fromDay > toDay) return emptyList()
        val key = fromDay to toDay
        val stored = synchronized(lock) { rangeCache[key] } ?: run {
            val loaded = orgIds().map { it.trim() }.filter { it.isNotEmpty() }.distinct().flatMap { org ->
                source.queryCollectionRange(org, EntryDocs.COLLECTION, "day", fromDay, toDay)
                    .mapNotNull { (id, data) -> EntryDocs.fromMap(org, id, data) }
            }
            synchronized(lock) { rangeCache[key] = loaded }
            loaded
        }
        val liveDays = synchronized(lock) { listened?.second }?.let { setOf(it, LocalDate.parse(it).minusDays(1).toString()) }.orEmpty()
        val live = _entriesTonight.value.filter { it.day in liveDays && it.day in fromDay..toDay }
        return (stored.filter { it.day !in liveDays } + live)
            .distinctBy { "${it.orgId}/${it.id}" }
            .sortedBy { it.at }
    }

    /** Every stored entry, oldest first (see [loadEntries]). */
    suspend fun loadAllEntries(): List<EntryRecord> = loadEntries(EARLIEST_DAY, LATEST_DAY)

    /**
     * Deletes these entries for good (admins only, by the rules) and forgets them here. Stops at the
     * first failed delete and throws, after forgetting the ones already gone; returns the count deleted.
     */
    suspend fun deleteEntries(entries: List<EntryRecord>): Int {
        val source = gateway()
        if (!enabled() || source == null || entries.isEmpty()) return 0
        var deleted = 0
        try {
            for (entry in entries) {
                source.deleteDocument(entry.orgId, EntryDocs.COLLECTION, entry.id)
                deleted++
            }
        } finally {
            val gone = entries.take(deleted).map { "${it.orgId}/${it.id}" }.toSet()
            synchronized(lock) {
                sentHere.values.removeAll { "${it.orgId}/${it.id}" in gone }
                byOrg.replaceAll { _, list -> list.filter { "${it.orgId}/${it.id}" !in gone } }
                rangeCache.clear()
            }
            republish()
        }
        return deleted
    }

    /** Drops the cached ranges, e.g. after an organisation switch. */
    fun clearCache() {
        synchronized(lock) { rangeCache.clear() }
    }

    private fun republish() {
        _entriesTonight.value = synchronized(lock) {
            val fromServer = byOrg.values.flatten()
            val seen = fromServer.map { it.id }.toSet()
            // What this device wrote stays until the server copy arrives, at most two nights.
            val keepFrom = LocalDate.parse(today()).minusDays(1).toString()
            sentHere.values.removeAll { it.day < keepFrom }
            (fromServer + sentHere.values.filter { it.id !in seen }).sortedByDescending { it.at }
        }
    }

    companion object {
        /** Bounds of "every night" for a range read: any "yyyy-MM-dd" sorts between them. */
        const val EARLIEST_DAY = "0000-01-01"
        const val LATEST_DAY = "9999-12-31"
    }
}
