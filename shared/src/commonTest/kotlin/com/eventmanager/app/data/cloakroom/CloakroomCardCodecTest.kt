package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloakroomCardCodecTest {
    private val card = CloakroomCard(venueName = "Groove", number = 37, activeUid = "04A31F22")

    @Test
    fun documentIdTrimsVenue() {
        assertEquals("Groove__37", CloakroomCardCodec.documentId(" Groove ", 37))
    }

    @Test
    fun corruptFormerJsonDecodesToEmpty() {
        assertTrue(CloakroomCardCodec.decodeFormer("{oops").isEmpty())
        assertTrue(CloakroomCardCodec.decodeFormer("").isEmpty())
        assertTrue(CloakroomCardCodec.decodeFormer("null").isEmpty())
    }

    @Test
    fun formerRoundTrip() {
        val cards = listOf(
            CloakroomFormerCard("04A31F22", 100L, "REPLACED"),
            CloakroomFormerCard("04B41F22", 200L, "LOST"),
        )
        assertEquals(cards, CloakroomCardCodec.decodeFormer(CloakroomCardCodec.encodeFormer(cards)))
    }

    @Test
    fun lossMapHasNoCardFields() {
        assertEquals(
            setOf("venueName", "number", "lostAt", "lostComment", "lossLastModified"),
            CloakroomCardCodec.toMap(card, CloakroomWriteParts.LOSS).keys,
        )
    }

    @Test
    fun allMapHasBothGroups() {
        val keys = CloakroomCardCodec.toMap(card, CloakroomWriteParts.ALL).keys
        listOf("createdAt", "activeUid", "formerCardsJson", "cardLastModified", "lostAt", "lossLastModified")
            .forEach { assertTrue(it in keys, it) }
    }
}
