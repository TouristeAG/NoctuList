package com.eventmanager.app.data.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CloakroomPollChangeDetectionTest {
    private val seeded = CloakroomCardStamps(card = 100L, loss = 50L)

    @Test
    fun stampsAreReadFromTheCardAndLossFieldsWithoutLastModified() {
        assertEquals(
            CloakroomCardStamps(card = 100L, loss = 50L),
            CloakroomCardStamps.of(mapOf("cardLastModified" to 100L, "lossLastModified" to "50")),
        )
        assertEquals(CloakroomCardStamps(card = null, loss = null), CloakroomCardStamps.of(emptyMap()))
    }

    @Test
    fun unchangedPairIsNotAChange() {
        assertFalse(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 100L, loss = 50L)))
    }

    @Test
    fun cardStampChangeIsAChange() {
        assertTrue(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 200L, loss = 50L)))
    }

    @Test
    fun lossStampChangeIsAChange() {
        assertTrue(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 100L, loss = 300L)))
    }

    @Test
    fun stampGoingDownIsAChange() {
        assertTrue(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 90L, loss = 50L)))
        assertTrue(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 100L, loss = 10L)))
    }

    @Test
    fun fieldMissingOnOneSideIsAChange() {
        assertTrue(cloakroomCardChanged(seeded, CloakroomCardStamps(card = 100L, loss = null)))
        assertTrue(cloakroomCardChanged(CloakroomCardStamps(card = 100L, loss = null), seeded))
    }

    @Test
    fun brandNewDocumentIsAChange() {
        assertTrue(cloakroomCardChanged(null, seeded))
        assertTrue(cloakroomCardChanged(null, CloakroomCardStamps(card = null, loss = null)))
    }
}
