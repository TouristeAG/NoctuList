package com.eventmanager.app.data.remote

import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.keepingLocalOnlyFields
import kotlin.test.Test
import kotlin.test.assertEquals

class JobTypeGuestListDaysTest {
    @Test
    fun jobTypeGuestListDaysRoundTrips() {
        val existing = JobTypeConfig(name = "Bar", guestListAccessDays = 7)
        assertEquals(365, FirestoreChangeApplier.guestListAccessDaysFrom(mapOf("guestListAccessDays" to 365L), existing))
        assertEquals(7, FirestoreChangeApplier.guestListAccessDaysFrom(emptyMap(), existing))
        assertEquals(0, FirestoreChangeApplier.guestListAccessDaysFrom(emptyMap(), null))
    }

    @Test
    fun jobTypeToMapWritesGuestListDays() {
        val mapped = GitLiveFirestoreGateway().jobTypeToMap(JobTypeConfig(name = "Bar", guestListAccessDays = 30))
        assertEquals(30, mapped["guestListAccessDays"])
    }

    @Test
    fun sheetsImportKeepsLocalGuestListDays() {
        val local = JobTypeConfig(id = 4, name = "Bar", guestListAccessDays = 30)
        val parsed = JobTypeConfig(name = "Bar", description = "from sheet")
        val merged = parsed.keepingLocalOnlyFields(local)
        assertEquals(30, merged.guestListAccessDays)
        assertEquals("from sheet", merged.description)
        assertEquals(0, parsed.keepingLocalOnlyFields(null).guestListAccessDays)
    }
}
