package com.eventmanager.app.portal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PortalServerStatusTest {
    private val base = mapOf<String, Any?>("version" to "4", "lastRunAt" to 1_700_000_000_000L)

    @Test
    fun readsMailTrue() {
        assertEquals(true, PortalServerStatus.fromMap(base + ("mail" to true))?.mail)
    }

    @Test
    fun readsMailFalse() {
        assertEquals(false, PortalServerStatus.fromMap(base + ("mail" to false))?.mail)
    }

    @Test
    fun absentMailStaysNull() {
        val status = PortalServerStatus.fromMap(base)
        assertEquals(PortalServerStatus("4", 1_700_000_000_000L), status)
        assertNull(status?.mail)
    }

    @Test
    fun readsPhotoBoothRunAt() {
        assertEquals(1_700_000_360_000L, PortalServerStatus.fromMap(base + ("photoBoothRunAt" to 1_700_000_360_000L))?.photoBoothRunAt)
    }

    @Test
    fun absentPhotoBoothRunAtStaysNull() {
        assertNull(PortalServerStatus.fromMap(base)?.photoBoothRunAt)
    }

    @Test
    fun aStatusWrittenOnlyByThePhotoBoothTaskIsRead() {
        val status = PortalServerStatus.fromMap(mapOf("photoBoothRunAt" to 1_700_000_360_000L, "mail" to true))
        assertEquals(1_700_000_360_000L, status?.photoBoothRunAt)
        assertEquals(1_700_000_360_000L, status?.lastRunAt)
        assertEquals(true, status?.mail)
    }

    @Test
    fun aStatusWithNeitherRunIsNothing() {
        assertNull(PortalServerStatus.fromMap(mapOf("version" to "4", "mail" to true)))
    }
}
