package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.portal.PortalServerStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class PhotoBoothServiceCheckTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    private var site: Boolean? = true
    private var rules: Boolean? = true
    private var storage = StorageObjectState.MISSING
    private var status: PortalServerStatus? = PortalServerStatus("1", now - hour, mail = true, photoBoothRunAt = now - hour)
    private var statusFailure: Exception? = null

    private fun run(): Map<ServiceItem, ServiceState> = runBlocking {
        PhotoBoothServiceCheck(
            site = { site },
            rules = { rules },
            storage = { storage },
            status = { statusFailure?.let { throw it } ?: status },
            now = { now },
        ).run()
    }

    @Test
    fun everythingPublishedIsAllOk() {
        assertEquals(ServiceItem.entries.associateWith { ServiceState.OK }, run())
    }

    @Test
    fun aMissingProbeFileMeansTheStorageRulesArePublished() {
        storage = StorageObjectState.MISSING
        assertEquals(ServiceState.OK, run()[ServiceItem.STORAGE_RULES])
    }

    @Test
    fun aDeniedProbeFileMeansTheyAreNot() {
        storage = StorageObjectState.DENIED
        assertEquals(ServiceState.TO_PUBLISH, run()[ServiceItem.STORAGE_RULES])
    }

    @Test
    fun aFailedProbeFileIsUnknown() {
        storage = StorageObjectState.FAILED
        assertEquals(ServiceState.UNKNOWN, run()[ServiceItem.STORAGE_RULES])
    }

    @Test
    fun aRunTwoHoursAgoIsOk() {
        status = status!!.copy(photoBoothRunAt = now - 2 * hour)
        assertEquals(ServiceState.OK, run()[ServiceItem.SERVER])
    }

    @Test
    fun aRunFourHoursAgoIsLate() {
        status = status!!.copy(photoBoothRunAt = now - 4 * hour)
        assertEquals(ServiceState.LATE, run()[ServiceItem.SERVER])
    }

    @Test
    fun aServerWhoseHourlyTaskNeverRanIsToDo() {
        status = status!!.copy(photoBoothRunAt = null, mail = null)
        val states = run()
        assertEquals(ServiceState.TO_PUBLISH, states[ServiceItem.SERVER])
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.MAIL])
    }

    @Test
    fun noStatusMeansTheServerIsNotInstalled() {
        status = null
        val states = run()
        assertEquals(ServiceState.NOT_INSTALLED, states[ServiceItem.SERVER])
        assertEquals(ServiceState.NOT_INSTALLED, states[ServiceItem.MAIL])
    }

    @Test
    fun aRunSlightlyInTheFutureIsOk() {
        status = status!!.copy(photoBoothRunAt = now + 2 * 60_000L)
        assertEquals(ServiceState.OK, run()[ServiceItem.SERVER])
    }

    @Test
    fun anUnreadableStatusIsUnknown() {
        statusFailure = IllegalStateException("offline")
        val states = run()
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.SERVER])
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.MAIL])
    }

    @Test
    fun aStatusWithMailFalseSaysMailIsNotSetUp() {
        status = status!!.copy(mail = false)
        assertEquals(ServiceState.NOT_INSTALLED, run()[ServiceItem.MAIL])
    }

    @Test
    fun aSiteThatDoesNotAnswerIsUnknown() {
        site = null
        assertEquals(ServiceState.UNKNOWN, run()[ServiceItem.SITE])
    }

    @Test
    fun aSiteWithoutThePageIsToPublish() {
        site = false
        assertEquals(ServiceState.TO_PUBLISH, run()[ServiceItem.SITE])
    }

    @Test
    fun theRulesProbeGivesTheFirestoreRulesState() {
        rules = false
        assertEquals(ServiceState.TO_PUBLISH, run()[ServiceItem.FIRESTORE_RULES])
        rules = null
        assertEquals(ServiceState.UNKNOWN, run()[ServiceItem.FIRESTORE_RULES])
    }

    @Test
    fun aProbeThatThrowsIsUnknownAndTheOthersStillAnswer() = runBlocking {
        val states = PhotoBoothServiceCheck(
            site = { throw IllegalStateException("x") },
            rules = { throw IllegalStateException("x") },
            storage = { throw IllegalStateException("x") },
            status = { status },
            now = { now },
        ).run()
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.SITE])
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.FIRESTORE_RULES])
        assertEquals(ServiceState.UNKNOWN, states[ServiceItem.STORAGE_RULES])
        assertEquals(ServiceState.OK, states[ServiceItem.SERVER])
    }

    @Test
    fun theProbeFileCannotBeAPhotoName() {
        assertEquals("orgs/o1/photoBooth/000000000000000000000.jpg", PhotoBoothServiceCheck.probePath("o1"))
    }
}
