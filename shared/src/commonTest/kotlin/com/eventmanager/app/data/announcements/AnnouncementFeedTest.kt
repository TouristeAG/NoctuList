package com.eventmanager.app.data.announcements

import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AnnouncementFeedTest {
    private val now = 100L * 86_400_000L

    /** Keeps documents and listeners per organisation, as `orgs/{org}/{collection}`. */
    private class OrgGateway : NoOpFirestoreGateway() {
        val docs = LinkedHashMap<String, Map<String, Any?>>()
        val deleted = mutableListOf<String>()
        val listeners = LinkedHashMap<String, suspend (List<Pair<String, Map<String, Any?>>>) -> Unit>()
        var listenCalls = 0
        var refuse = false

        override fun isAvailable() = true

        override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
            if (refuse) throw IllegalStateException("offline")
            docs["$orgId/$collection/$docId"] = data
        }

        override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
            docs.remove("$orgId/$collection/$docId")
            deleted += "$orgId/$docId"
        }

        override fun listenCollection(
            orgId: String,
            collection: String,
            onSnapshot: suspend (List<Pair<String, Map<String, Any?>>>) -> Unit,
        ): AutoCloseable {
            listenCalls++
            listeners["$orgId/$collection"] = onSnapshot
            return AutoCloseable { listeners.remove("$orgId/$collection") }
        }

        suspend fun push(orgId: String) {
            val prefix = "$orgId/${AnnouncementDocs.COLLECTION}/"
            val snapshot = docs.filterKeys { it.startsWith(prefix) }.map { (k, v) -> k.removePrefix(prefix) to v }
            listeners.getValue("$orgId/${AnnouncementDocs.COLLECTION}").invoke(snapshot)
        }
    }

    private fun a(id: String, org: String, sentAt: Long = now) =
        Announcement(id, org, "Titre $id", "", sentAt, "dev", AnnouncementSpace.ADMIN, listOf("Club"), false)

    @Test
    fun publishWritesPlainDocumentInItsOrg() = runBlocking {
        val gateway = OrgGateway()
        AnnouncementFeed(gateway) { now }.publish(a("x", "org2"))
        assertEquals(AnnouncementDocs.toMap(a("x", "org2")), gateway.docs["org2/announcements/x"])
    }

    @Test
    fun snapshotsOfTwoOrgsAreCombined() = runBlocking {
        val gateway = OrgGateway()
        gateway.docs["org1/announcements/a"] = AnnouncementDocs.toMap(a("a", "org1", now - 2))
        gateway.docs["org2/announcements/b"] = AnnouncementDocs.toMap(a("b", "org2", now - 1))
        val feed = AnnouncementFeed(gateway) { now }
        feed.listen(listOf("org1", "org2"))
        gateway.push("org1")
        gateway.push("org2")
        assertEquals(setOf("org1/a", "org2/b"), feed.documents.value.map { "${it.orgId}/${it.id}" }.toSet())
    }

    @Test
    fun publishShowsAtOnce() = runBlocking {
        val gateway = OrgGateway()
        val feed = AnnouncementFeed(gateway) { now }
        feed.listen(listOf("org1"))
        feed.publish(a("mine", "org1"))
        assertEquals(listOf("mine"), feed.documents.value.map { it.id })
        // The snapshot that carries it does not show it twice.
        gateway.push("org1")
        assertEquals(listOf("mine"), feed.documents.value.map { it.id })
    }

    @Test
    fun publishDeletesDocumentsOlderThanADay() = runBlocking {
        val gateway = OrgGateway()
        gateway.docs["org1/announcements/old"] = AnnouncementDocs.toMap(a("old", "org1", now - 25 * 3_600_000L))
        gateway.docs["org1/announcements/recent"] = AnnouncementDocs.toMap(a("recent", "org1", now - 3_600_000L))
        val feed = AnnouncementFeed(gateway) { now }
        feed.listen(listOf("org1"))
        gateway.push("org1")
        feed.publish(a("new", "org1"))
        assertEquals(listOf("org1/old"), gateway.deleted)
    }

    @Test
    fun listenSameOrgsTwiceKeepsListeners() {
        val gateway = OrgGateway()
        val feed = AnnouncementFeed(gateway) { now }
        feed.listen(listOf("org1", "org2"))
        feed.listen(listOf("org2", " org1 "))
        assertEquals(2, gateway.listenCalls)
        feed.listen(emptyList())
        assertTrue(gateway.listeners.isEmpty())
    }

    @Test
    fun publishFailureThrows() {
        val gateway = OrgGateway().apply { refuse = true }
        val feed = AnnouncementFeed(gateway) { now }
        assertFailsWith<IllegalStateException> { runBlocking { feed.publish(a("x", "org1")) } }
        assertTrue(feed.documents.value.isEmpty())
    }
}
