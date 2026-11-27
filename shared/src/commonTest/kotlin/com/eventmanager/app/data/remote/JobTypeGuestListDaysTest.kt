package com.eventmanager.app.data.remote

import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.MAX_GUEST_LIST_ACCESS_DAYS
import com.eventmanager.app.data.models.keepingLocalOnlyFields
import com.eventmanager.app.data.models.stampedForEdit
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

    @Test
    fun guestListDaysFromFirestoreAreClamped() {
        assertEquals(MAX_GUEST_LIST_ACCESS_DAYS, FirestoreChangeApplier.guestListAccessDaysFrom(mapOf("guestListAccessDays" to 99_999_999L), null))
        assertEquals(0, FirestoreChangeApplier.guestListAccessDaysFrom(mapOf("guestListAccessDays" to -5L), null))
        assertEquals(MAX_GUEST_LIST_ACCESS_DAYS, FirestoreChangeApplier.guestListAccessDaysFrom(mapOf("guestListAccessDays" to "50000"), null))
    }

    @Test
    fun editedJobTypeGetsNewerLastModified() {
        val old = JobTypeConfig(name = "Bar", lastModified = 1_000L)
        assertEquals(5_000L, old.stampedForEdit(now = 5_000L).lastModified)
        // A clock behind the stored stamp still moves it forward, so other devices apply the change.
        assertEquals(1_001L, old.stampedForEdit(now = 500L).lastModified)
        assertEquals(1_001L, old.stampedForEdit(now = 1_000L).lastModified)
    }
}
