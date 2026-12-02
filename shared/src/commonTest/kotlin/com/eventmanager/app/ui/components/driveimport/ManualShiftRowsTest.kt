package com.eventmanager.app.ui.components.driveimport

import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ManualShiftRowsTest {

    private val volunteer = Volunteer(
        id = "v1",
        name = "Ada",
        lastNameAbbreviation = "A",
        email = "ada@example.com",
        phoneNumber = "1",
    )
    private val config = JobTypeConfig(name = "Bar")

    @Test
    fun newCardCopiesPreviousShiftTypeOnly() {
        val previous = DriveImportRowFactory.manualRow("k1", null, 10L).copy(
            volunteer = volunteer,
            jobTypeConfig = config,
            notes = "x",
            shiftTime = ShiftTime.AFTER_MIDNIGHT,
        )

        val next = DriveImportRowFactory.manualRow("k2", previous, 1000L)

        assertEquals("k2", next.key)
        assertNull(next.volunteer)
        assertEquals(config, next.jobTypeConfig)
        assertEquals("", next.notes)
        assertEquals(ShiftTime.BEFORE_MIDNIGHT, next.shiftTime)
        assertEquals(1000L, next.dateTime)
        assertNull(next.match)
    }

    @Test
    fun firstManualCardHasNoShiftType() {
        val first = DriveImportRowFactory.manualRow("k1", null, 1000L)
        assertNull(first.jobTypeConfig)
        assertNull(first.label)
    }

    @Test
    fun manualRowToJobUsesSharedDate() {
        val row = DriveImportRowFactory.manualRow("k1", null, 1000L)
            .copy(volunteer = volunteer, jobTypeConfig = config)

        val job = assertNotNull(row.toJob("GROOVE", 5000L))

        assertEquals(5000L, job.date)
        assertEquals("GROOVE", job.venueName)
        assertEquals("Bar", job.jobTypeName)
        assertEquals("v1", job.volunteerId)
    }

    @Test
    fun volunteerSearchFindsBadgeUid() {
        val text = volunteerSearchText(volunteer.copy(nfcCardUid = "04A1B2C3"))
        assertTrue("04A1B2C3" in text)
        assertTrue("Ada" in text)
        assertTrue("ada@example.com" in text)
    }
}
