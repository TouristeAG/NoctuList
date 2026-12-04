package com.eventmanager.app.data.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class PendingRemoteWriteQueueMergeTest {
    private val collection = "cloakroomCards"
    private val documentId = "Groove__37"
    private val payload = """{"venueName":"Groove","number":37,"lostAt":300}"""

    @Test
    fun queuedUpsertPayloadIsReturned() = runBlocking<Unit> {
        val queue = PendingRemoteWriteQueue(dao = null)
        assertNull(queue.pendingUpsertPayload(collection, documentId))
        queue.enqueueUpsert(collection, documentId, payload, "org")
        assertNotNull(queue.pendingUpsertPayload(collection, documentId))
        assertNull(queue.pendingUpsertPayload(collection, "Groove__38"))
        assertNull(queue.pendingUpsertPayload("guests", documentId))
    }

    @Test
    fun queuedDeleteHasNoUpsertPayload() = runBlocking {
        val queue = PendingRemoteWriteQueue(dao = null)
        queue.enqueueUpsert(collection, documentId, payload, "org")
        queue.enqueueDelete(collection, documentId, "org")
        assertNull(queue.pendingUpsertPayload(collection, documentId))
    }

    @Test
    fun discardEmptiesTheDocument() = runBlocking {
        val queue = PendingRemoteWriteQueue(dao = null)
        queue.enqueueUpsert(collection, documentId, payload, "org")
        queue.discard(collection, documentId)
        assertNull(queue.pendingUpsertPayload(collection, documentId))
        assertEquals(0, queue.count())
    }

    @Test
    fun discardRemovesQueuedDeleteOfThatOrg() = runBlocking {
        val queue = PendingRemoteWriteQueue(dao = null)
        queue.enqueueDelete(collection, documentId, "org")
        queue.discard(collection, documentId, "org")
        assertEquals(0, queue.count())
    }

    @Test
    fun discardLeavesSameDocumentOfAnotherOrg() = runBlocking<Unit> {
        val queue = PendingRemoteWriteQueue(dao = null)
        queue.enqueueDelete(collection, documentId, "other")
        queue.discard(collection, documentId, "org")
        assertEquals(1, queue.count())
        queue.enqueueUpsert(collection, documentId, payload, "other")
        queue.discard(collection, documentId, "org")
        assertNotNull(queue.pendingUpsertPayload(collection, documentId, "other"))
    }
}
