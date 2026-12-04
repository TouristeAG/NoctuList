package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CloakroomRemoteMergeTest {
    private val orgId = "org"

    private val remoteCard = CloakroomCard(
        firebaseOrgId = orgId,
        venueName = "Groove",
        number = 37,
        activeUid = "04A31F22",
        formerCardsJson = """[{"uid":"04B41F22","deactivatedAt":50,"reason":"REPLACED"}]""",
        lostAt = 0L,
        lostComment = "",
        createdAt = 10L,
        cardLastModified = 100L,
        lossLastModified = 100L,
    )

    @Test
    fun newRemoteCardIsInserted() {
        val result = mergeRemoteCloakroomCard(null, orgId, CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL))
        val upsert = assertIs<CloakroomRemoteMerge.Upsert>(result)
        assertEquals(remoteCard.copy(id = 0), upsert.card)
        assertEquals(orgId, upsert.card.firebaseOrgId)
    }

    @Test
    fun staleLossOnlyDocumentIsIgnoredWhenNoLocalRow() {
        val data = CloakroomCardCodec.toMap(remoteCard.copy(lostAt = 300L, lossLastModified = 300L), CloakroomWriteParts.LOSS)
        assertEquals(CloakroomRemoteMerge.Keep, mergeRemoteCloakroomCard(null, orgId, data))
    }

    @Test
    fun lossOnlyDocumentDeletesLocalRow() {
        val data = CloakroomCardCodec.toMap(remoteCard.copy(lostAt = 300L, lossLastModified = 300L), CloakroomWriteParts.LOSS)
        val local = remoteCard.copy(id = 5)
        assertEquals(CloakroomRemoteMerge.DeleteLocal, mergeRemoteCloakroomCard(local, orgId, data))
    }

    @Test
    fun newerLossAppliesWithoutTouchingCard() {
        val local = remoteCard.copy(id = 5, activeUid = "NEW", cardLastModified = 200L)
        val remote = remoteCard.copy(activeUid = "OLD", cardLastModified = 100L, lostAt = 300L, lossLastModified = 300L)
        val result = mergeRemoteCloakroomCard(local, orgId, CloakroomCardCodec.toMap(remote, CloakroomWriteParts.ALL))
        val upsert = assertIs<CloakroomRemoteMerge.Upsert>(result)
        assertEquals("NEW", upsert.card.activeUid)
        assertEquals(200L, upsert.card.cardLastModified)
        assertEquals(300L, upsert.card.lostAt)
        assertEquals(300L, upsert.card.lossLastModified)
        assertEquals(5L, upsert.card.id)
    }

    @Test
    fun olderLossIsIgnored() {
        val local = remoteCard.copy(id = 5, lostAt = 0L, lossLastModified = 400L)
        val remote = remoteCard.copy(lostAt = 300L, lostComment = "gone", lossLastModified = 300L)
        val result = mergeRemoteCloakroomCard(local, orgId, CloakroomCardCodec.toMap(remote, CloakroomWriteParts.ALL))
        assertEquals(CloakroomRemoteMerge.Keep, result)
    }

    @Test
    fun newerCardGroupReplacesCardAndFormer() {
        val local = remoteCard.copy(id = 5, activeUid = "OLD", formerCardsJson = "[]", cardLastModified = 50L, lostAt = 20L, lostComment = "x", lossLastModified = 500L)
        val result = mergeRemoteCloakroomCard(local, orgId, CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL))
        val upsert = assertIs<CloakroomRemoteMerge.Upsert>(result)
        assertEquals("04A31F22", upsert.card.activeUid)
        assertEquals(remoteCard.formerCardsJson, upsert.card.formerCardsJson)
        assertEquals(100L, upsert.card.cardLastModified)
        assertEquals(20L, upsert.card.lostAt)
        assertEquals("x", upsert.card.lostComment)
        assertEquals(500L, upsert.card.lossLastModified)
        assertEquals(5L, upsert.card.id)
    }

    @Test
    fun nothingNewerKeeps() {
        val local = remoteCard.copy(id = 5)
        val result = mergeRemoteCloakroomCard(local, orgId, CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL))
        assertEquals(CloakroomRemoteMerge.Keep, result)
    }

    @Test
    fun numbersAsStringsAreAccepted() {
        val data = CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL) +
            mapOf("number" to "37", "cardLastModified" to "100")
        val upsert = assertIs<CloakroomRemoteMerge.Upsert>(mergeRemoteCloakroomCard(null, orgId, data))
        assertEquals(37, upsert.card.number)
        assertEquals(100L, upsert.card.cardLastModified)
    }

    @Test
    fun missingNumberKeeps() {
        val data = CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL) - "number"
        assertEquals(CloakroomRemoteMerge.Keep, mergeRemoteCloakroomCard(null, orgId, data))
    }

    private val remoteAll = CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.ALL)

    @Test
    fun repushNothingWhenRemoteIsNewerOrEqual() {
        assertNull(cloakroomGroupsToRepush(remoteCard.copy(id = 5), remoteAll))
        val older = remoteCard.copy(id = 5, cardLastModified = 50L, lossLastModified = 50L)
        assertNull(cloakroomGroupsToRepush(older, remoteAll))
    }

    @Test
    fun repushCardWhenLocalCardIsNewer() {
        val local = remoteCard.copy(id = 5, cardLastModified = 200L)
        assertEquals(CloakroomWriteParts.CARD, cloakroomGroupsToRepush(local, remoteAll))
    }

    @Test
    fun repushLossWhenLocalLossIsNewer() {
        val local = remoteCard.copy(id = 5, lostAt = 300L, lossLastModified = 300L)
        assertEquals(CloakroomWriteParts.LOSS, cloakroomGroupsToRepush(local, remoteAll))
    }

    @Test
    fun repushAllWhenBothNewer() {
        val local = remoteCard.copy(id = 5, cardLastModified = 200L, lossLastModified = 300L)
        assertEquals(CloakroomWriteParts.ALL, cloakroomGroupsToRepush(local, remoteAll))
    }

    @Test
    fun repushNothingForLossOnlyDocument() {
        val local = remoteCard.copy(id = 5, cardLastModified = 200L, lossLastModified = 300L)
        val lossOnly = CloakroomCardCodec.toMap(remoteCard, CloakroomWriteParts.LOSS)
        assertNull(cloakroomGroupsToRepush(local, lossOnly))
    }

    @Test
    fun repushNothingWithoutLocalRow() {
        assertNull(cloakroomGroupsToRepush(null, remoteAll))
    }
}
