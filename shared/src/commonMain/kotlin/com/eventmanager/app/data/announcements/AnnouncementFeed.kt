package com.eventmanager.app.data.announcements

import com.eventmanager.app.data.remote.FirestoreGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live view of `orgs/{org}/announcements` for every organisation this device syncs, and the writes
 * of this device. What this device sent shows at once, before the snapshot carrying it arrives.
 */
class AnnouncementFeed(
    private val gateway: FirestoreGateway,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val byOrg = HashMap<String, List<Announcement>>()
    private val sentHere = LinkedHashMap<String, Announcement>()
    private val listeners = mutableListOf<AutoCloseable>()
    private var listened: Set<String> = emptySet()
    private val _documents = MutableStateFlow<List<Announcement>>(emptyList())

    val documents: StateFlow<List<Announcement>> = _documents.asStateFlow()

    /** Listens to these organisations. The same set again changes nothing; an empty one stops. */
    fun listen(orgIds: List<String>) {
        val wanted = orgIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        synchronized(lock) { if (wanted == listened) return }
        stop()
        synchronized(lock) { listened = wanted }
        for (org in wanted) {
            gateway.listenCollection(org, AnnouncementDocs.COLLECTION) { docs ->
                val parsed = docs.mapNotNull { (id, data) -> AnnouncementDocs.fromMap(org, id, data) }
                synchronized(lock) { byOrg[org] = parsed }
                republish()
            }?.let { closer -> synchronized(lock) { listeners += closer } }
        }
    }

    /** Writes the document (throws when refused or offline), shows it, then clears what is over a day old. */
    suspend fun publish(announcement: Announcement) {
        gateway.setPlainDocument(
            announcement.orgId,
            AnnouncementDocs.COLLECTION,
            announcement.id,
            AnnouncementDocs.toMap(announcement),
            merge = false,
        )
        val cutoff = now() - DAY_MS
        synchronized(lock) {
            sentHere[key(announcement)] = announcement
            sentHere.values.removeAll { it.sentAt < cutoff }
        }
        republish()
        val stale = synchronized(lock) { byOrg[announcement.orgId].orEmpty().filter { it.sentAt < cutoff } }
        for (old in stale) {
            runCatching { gateway.deleteDocument(announcement.orgId, AnnouncementDocs.COLLECTION, old.id) }
                .onFailure { println("Announcement cleanup failed for ${old.id}: ${it.message}") }
        }
    }

    fun stop() {
        val closing = synchronized(lock) {
            val copy = listeners.toList()
            listeners.clear()
            listened = emptySet()
            byOrg.clear()
            copy
        }
        closing.forEach { runCatching { it.close() } }
        republish()
    }

    private fun republish() {
        _documents.value = synchronized(lock) {
            val fromServer = byOrg.values.flatten()
            val seen = fromServer.map { key(it) }.toSet()
            fromServer + sentHere.values.filter { key(it) !in seen }
        }
    }

    private fun key(a: Announcement) = "${a.orgId}/${a.id}"

    private companion object {
        const val DAY_MS = 24L * 3_600_000L
    }
}
