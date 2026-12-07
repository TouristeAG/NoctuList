package com.eventmanager.app.photobooth

import com.eventmanager.app.portal.PortalServerStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoBoothServerStateTest {
    private val run = 1_700_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun noStatusMeansNothingAvailable() {
        assertEquals(PhotoBoothServerState(mailAvailable = false, autoDeleteAvailable = false), PhotoBoothServerState.from(null))
    }

    @Test
    fun anOldServerSendsMailButCannotDelete() {
        val old = PortalServerStatus("3", 1_700_000_000_000L)
        assertEquals(PhotoBoothServerState(mailAvailable = true, autoDeleteAvailable = false), PhotoBoothServerState.from(old))
    }

    @Test
    fun mailOffIsUnavailable() {
        val status = PortalServerStatus("4", 1_700_000_000_000L, mail = false, photoBoothRunAt = 1_700_000_000_000L)
        assertEquals(PhotoBoothServerState(mailAvailable = false, autoDeleteAvailable = true), PhotoBoothServerState.from(status, run + hour))
    }

    @Test
    fun aFullStatusOffersBoth() {
        val status = PortalServerStatus("4", 1_700_000_000_000L, mail = true, photoBoothRunAt = 1_700_000_000_000L)
        assertEquals(PhotoBoothServerState(mailAvailable = true, autoDeleteAvailable = true), PhotoBoothServerState.from(status, run + hour))
    }

    @Test
    fun automaticDeletionIsOfferedOnlyWhileTheHourlyTaskIsFresh() {
        val status = PortalServerStatus("4", run, mail = true, photoBoothRunAt = run)
        assertEquals(true, PhotoBoothServerState.from(status, run + 3 * hour).autoDeleteAvailable)
        assertEquals(false, PhotoBoothServerState.from(status, run + 3 * hour + 1).autoDeleteAvailable, "late, as the panel says")
    }
}
