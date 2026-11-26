package com.eventmanager.app.portal

import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val UID = "PortalUid000000000000001"
private const val OTHER_UID = "PortalUid000000000000002"
private const val TEMP_UID = "PortalUid000000000000003"
private const val DAY = 86_400_000L

class GuestPortalPublisherTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val start = 1_800_000_000_000L
    @Volatile private var now = start

    @AfterTest
    fun tearDown() = scope.cancel()

    private val volunteerPhoto = byteArrayOf(1, 1, 1)
    private val guestPhoto = byteArrayOf(2, 2, 2)

    private fun guest(uid: String = UID, nanoId: String = "GuestNano0000000000001", photo: Boolean = false) = Guest(
        nanoId = nanoId,
        name = "Max",
        lastNameAbbreviation = "DUPONT",
        // Another address than the volunteer on the same account: the merge must never split it.
        email = "max@example.org",
        invitations = 2,
        venueName = "Club",
        firebaseOrgId = ORG,
        portalEnabled = true,
        portalUid = uid,
        profilePhotoUrl = if (photo) "https://photos/guest.jpg" else "",
        lastModified = start,
    )

    private fun temp(name: String, nanoId: String, eventDate: Long = start) = Guest(
        nanoId = nanoId,
        name = name,
        invitations = 1,
        venueName = "Club",
        isTemporaryGuest = true,
        temporaryArtistName = "Band",
        temporaryEventDate = eventDate,
        temporaryContactEmail = "manager@example.org",
        firebaseOrgId = ORG,
        portalEnabled = true,
        portalUid = TEMP_UID,
        lastModified = start,
    )

    private fun volunteer(uid: String = UID, photo: Boolean = false) = Volunteer(
        id = "V1",
        name = "Léa",
        lastNameAbbreviation = "MARTIN",
        email = "lea@example.org",
        phoneNumber = "",
        portalEnabled = true,
        portalUid = uid,
        firebaseOrgId = ORG,
        profilePhotoUrl = if (photo) "https://photos/volunteer.jpg" else "",
    )

    private class Running(
        val service: VolunteerPortalService,
        val volunteers: MutableStateFlow<List<Volunteer>>,
        val guests: MutableStateFlow<List<Guest>>,
    )

    private fun run(
        gateway: FakeGateway,
        host: FakeHost,
        retryMs: Long = 60_000L,
        jobs: List<Job> = emptyList(),
        configs: List<JobTypeConfig> = emptyList(),
    ): Running {
        val service = VolunteerPortalService(
            ORG, gateway, host, scope, authClientFactory = { FakeAuth(PortalAuthResult.Sent) },
            clock = { now }, publishDebounceMs = 0, retryIntervalMs = retryMs,
        )
        val volunteers = MutableStateFlow(host.volunteers.toList())
        val guests = MutableStateFlow(host.guests.toList())
        service.start(volunteers, guests, MutableStateFlow(jobs),
            MutableStateFlow(emptyList<AccountTransfer>()), MutableStateFlow(configs))
        return Running(service, volunteers, guests)
    }

    private suspend fun until(what: String, condition: () -> Boolean) {
        try {
            withTimeout(5_000) { while (!condition()) delay(20) }
        } catch (e: Exception) {
            throw AssertionError("timed out waiting for: $what")
        }
    }

    @Test
    fun publishesGuestPageAndQr() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { guestSpace = true; guests += guest() }
        run(gateway, host)
        until("guest page") { gateway.docs["guestPortal/$UID"] != null && gateway.docs["guestPortalQr/$UID"] != null }
        val page = gateway.docs["guestPortal/$UID"]!!
        assertTrue(page["payload"].toString().contains("\"firstName\":\"Max\""))
        assertFalse(page["payload"].toString().contains("GuestNano0000000000001"), "nanoId never on the page")
        assertEquals("GuestNano0000000000001", gateway.docs["guestPortalQr/$UID"]!!["payload"])
        assertNull(gateway.docs["volunteerPortal/$UID"])
    }

    @Test
    fun guestSpaceOffDeletesGuestPages() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { guestSpace = true; guests += guest() }
        val running = run(gateway, host)
        until("guest page") { gateway.docs["guestPortalQr/$UID"] != null }
        host.guestSpace = false
        running.service.republish()
        assertNull(gateway.docs["guestPortal/$UID"])
        assertNull(gateway.docs["guestPortalQr/$UID"])
        assertTrue(host.loadPublishedHashes().keys.none { it.endsWith("#guest") || it.endsWith("#guestQr") })
    }

    @Test
    fun tempSpaceOffDeletesTempPages() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply {
            tempSpace = true
            guests += temp("Ana", "TempNano00000000000001")
            guests += temp("Bob", "TempNano00000000000002")
        }
        val running = run(gateway, host)
        until("temp page") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] != null && gateway.docs["temporaryGuestPortalQr/$TEMP_UID"] != null }
        val page = gateway.docs["temporaryGuestPortal/$TEMP_UID"]!!
        assertEquals(TemporaryGuestPortalProjectionBuilder.visibleUntil(start, 0), page["expiresAtMillis"])
        @Suppress("UNCHECKED_CAST")
        val items = gateway.docs["temporaryGuestPortalQr/$TEMP_UID"]!!["items"] as Map<String, Any?>
        assertEquals(2, items.size)
        host.tempSpace = false
        running.service.republish()
        assertNull(gateway.docs["temporaryGuestPortal/$TEMP_UID"])
        assertNull(gateway.docs["temporaryGuestPortalQr/$TEMP_UID"])
    }

    @Test
    fun revokingGuestKeepsVolunteerPage() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(volunteer(photo = true))).apply {
            guestSpace = true
            guests += guest(photo = true)
            volunteerPhotos["V1"] = volunteerPhoto
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        val running = run(gateway, host)
        val photoPath = "orgs/$ORG/portalPhotos/$UID.jpg"
        until("both pages") { gateway.docs["volunteerPortal/$UID"] != null && gateway.docs["guestPortal/$UID"] != null }
        assertContentEquals(volunteerPhoto, host.storage[photoPath], "the volunteer photo wins")
        // As revokeGuestAccess leaves it: off, unlinked and marked revoked, so the merge leaves it alone.
        running.guests.value = listOf(guest(photo = true).copy(portalEnabled = false, portalUid = "", portalRevoked = true))
        until("guest page gone") { gateway.docs["guestPortal/$UID"] == null }
        running.service.republish()
        assertNotNull(gateway.docs["volunteerPortal/$UID"])
        assertContentEquals(volunteerPhoto, host.storage[photoPath])
    }

    @Test
    fun guestOnlyAccountPublishesGuestPhoto() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply {
            guestSpace = true
            guests += guest(photo = true)
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        run(gateway, host)
        until("guest page") { gateway.docs["guestPortal/$UID"] != null }
        assertContentEquals(guestPhoto, host.storage["orgs/$ORG/portalPhotos/$UID.jpg"])
        assertTrue(gateway.docs["guestPortal/$UID"]!!["payload"].toString().contains("\"hasPhoto\":true"))
    }

    @Test
    fun closedTempGroupKeepingItsUidPublishesNoPage() = runBlocking {
        val gateway = FakeGateway()
        val ana = temp("Ana", "TempNano00000000000001")
        val host = FakeHost(emptyList()).apply { tempSpace = true; guests += ana }
        val running = run(gateway, host)
        until("temp page") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] != null }
        running.guests.value = listOf(ana.copy(portalEnabled = false))
        until("temp page gone") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] == null }
        running.service.republish()
        assertNull(gateway.docs["temporaryGuestPortal/$TEMP_UID"])
        assertNull(gateway.docs["temporaryGuestPortalQr/$TEMP_UID"])
    }

    @Test
    fun republishesWhenAListEnds() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply {
            tempSpace = true
            // The app's day changes at 10:00: the list stays until 10:00 the next day, not midnight.
            dateOffset = 10
            guests += temp("Ana", "TempNano00000000000001")
        }
        val running = run(gateway, host, retryMs = 50L)
        until("temp page") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] != null }
        now = TemporaryGuestPortalProjectionBuilder.visibleUntil(start, 0)
        running.service.republish()
        assertNotNull(gateway.docs["temporaryGuestPortal/$TEMP_UID"], "still shown at midnight")
        now = TemporaryGuestPortalProjectionBuilder.visibleUntil(start, 10)
        until("page removed at 10:00") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] == null }
        assertNull(gateway.docs["temporaryGuestPortalQr/$TEMP_UID"])
    }

    private val day1 = GuestListDays.key(start)
    private val day2 = GuestListDays.plusDays(day1, 1)

    /** A two-day period grant, as the admin gives it. */
    private fun periodGrant(id: String = "G1") =
        GuestListGrant(id = id, eventDateMillis = GuestListDays.start(day1)!!, untilDateMillis = GuestListDays.start(day2)!!)

    private fun listHolder(vararg grants: GuestListGrant) = volunteer().copy(guestListGrantsJson = GuestListGrants.encode(grants.toList()))

    /** A temporary guest whose list nobody manages from a temporary account. */
    private fun listGuest(name: String, nanoId: String, eventDate: Long = start) =
        temp(name, nanoId, eventDate).copy(portalUid = "", portalEnabled = false)

    private fun summaryOf(gateway: FakeGateway) = gateway.docs["guestListPortal/$UID"]
    private fun dayOf(gateway: FakeGateway, key: String) = gateway.docs["guestListPortalDays/${UID}_$key"]

    @Test
    fun publishesSummaryAndOnlyDaysWithGuests() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(listHolder(periodGrant()))).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
        }
        run(gateway, host)
        until("summary and day page") { summaryOf(gateway) != null && dayOf(gateway, day1) != null }
        val summary = summaryOf(gateway)!!
        assertEquals(GuestListPortalProjectionBuilder.SCHEMA, summary["schema"])
        assertTrue(summary["payload"].toString().contains("\"daysWithContent\":[\"$day1\"]"), summary["payload"].toString())
        assertFalse(summary["payload"].toString().contains("Ana"), "guests live on the day pages")
        val page = dayOf(gateway, day1)!!
        assertEquals(UID, page["uid"])
        assertTrue(page["payload"].toString().contains("\"firstName\":\"Ana\""))
        assertFalse(page["payload"].toString().contains("TempNano00000000000001"), "nanoId never on the page")
        assertNull(dayOf(gateway, day2), "a covered day without guests has no page")
        assertEquals(
            setOf("guestListPortal/$UID", "guestListPortalDays/${UID}_$day1"),
            gateway.docs.keys.filter { it.startsWith("guestListPortal") }.toSet(),
        )
        assertTrue("$ORG/$UID${GuestPortalPublisher.LIST_SUFFIX}" in host.loadPublishedHashes())
        assertTrue("$ORG/$UID${GuestPortalPublisher.LIST_DAY_SUFFIX}$day1" in host.loadPublishedHashes())
    }

    @Test
    fun shiftGrantPublishesWithoutStoredGrant() = runBlocking {
        val gateway = FakeGateway()
        val secretId = "VolunteerSecretQrId0001"
        val host = FakeHost(listOf(volunteer().copy(id = secretId))).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
        }
        val job = Job(
            jobNanoId = "JobNano00000000000001",
            volunteerId = secretId,
            jobType = com.eventmanager.app.data.models.JobType.BAR,
            jobTypeName = "Bar",
            venueName = "Club",
            date = start,
            shiftTime = com.eventmanager.app.data.models.ShiftTime.BEFORE_MIDNIGHT,
        )
        run(gateway, host, jobs = listOf(job), configs = listOf(JobTypeConfig(name = "Bar", guestListAccessDays = 1)))
        until("summary from the shift") { summaryOf(gateway) != null && dayOf(gateway, day1) != null }
        assertTrue(summaryOf(gateway)!!["payload"].toString().contains("shift:JobNano00000000000001"))
        assertTrue(
            gateway.docs.filterKeys { it.startsWith("guestListPortal") }.values.none { it.toString().contains(secretId) },
            "Volunteer.id never on a guest list document",
        )
    }

    @Test
    fun shiftTypesOfAnotherOrganizationDoNotCount() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(volunteer())).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
        }
        val job = Job(
            jobNanoId = "JobNano00000000000001",
            volunteerId = "V1",
            jobType = com.eventmanager.app.data.models.JobType.BAR,
            jobTypeName = "Bar",
            venueName = "Club",
            date = start,
            shiftTime = com.eventmanager.app.data.models.ShiftTime.BEFORE_MIDNIGHT,
            firebaseOrgId = ORG,
        )
        // Same name in another organization, listed last: it must not lengthen this one's access.
        val configs = listOf(
            JobTypeConfig(name = "Bar", guestListAccessDays = 1, firebaseOrgId = ORG),
            JobTypeConfig(name = "Bar", guestListAccessDays = 5, firebaseOrgId = "org-b"),
        )
        run(gateway, host, jobs = listOf(job), configs = configs)
        until("summary from the shift") { summaryOf(gateway) != null }
        val summary = summaryOf(gateway).toString()
        assertTrue(summary.contains(day1), summary)
        assertFalse(summary.contains(GuestListDays.plusDays(day1, 4)), "the other organization's 5 days are not used")
        assertFalse(summary.contains(GuestListDays.plusDays(day1, 1)), "one day only")
    }

    @Test
    fun removedGuestDeletesDayPage() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(listHolder(periodGrant()))).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
        }
        val running = run(gateway, host)
        until("day page") { dayOf(gateway, day1) != null }
        running.guests.value = emptyList()
        until("day page deleted") { dayOf(gateway, day1) == null }
        running.service.republish()
        assertNotNull(summaryOf(gateway), "the summary stays while the grant runs")
        assertFalse(summaryOf(gateway)!!["payload"].toString().contains("\"daysWithContent\":[\"$day1\"]"))
        assertTrue(host.loadPublishedHashes().keys.none { it.contains(GuestPortalPublisher.LIST_DAY_SUFFIX) })
    }

    @Test
    fun revokedLastGrantDeletesEverything() = runBlocking {
        val gateway = FakeGateway()
        val grant = periodGrant()
        val host = FakeHost(listOf(listHolder(grant))).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
            guests += listGuest("Bob", "TempNano00000000000002", eventDate = start + DAY)
        }
        val running = run(gateway, host)
        until("pages") { summaryOf(gateway) != null && dayOf(gateway, day1) != null && dayOf(gateway, day2) != null }
        running.volunteers.value = listOf(volunteer().copy(guestListGrantsJson = GuestListGrants.revoke(GuestListGrants.encode(listOf(grant)), "G1", "Admin", now)))
        until("everything removed") { gateway.docs.keys.none { it.startsWith("guestListPortal") } }
        running.service.republish()
        assertTrue(host.loadPublishedHashes().keys.none { it.contains("#guestList") })
    }

    @Test
    fun unpublishAllRemovesDayPages() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(listHolder(periodGrant()))).apply {
            tempSpace = true
            guests += listGuest("Ana", "TempNano00000000000001")
        }
        val running = run(gateway, host)
        until("pages") { summaryOf(gateway) != null && dayOf(gateway, day1) != null }
        running.service.unpublishAll()
        assertTrue(gateway.docs.keys.none { it.startsWith("guestListPortal") })
        assertTrue(host.loadPublishedHashes().keys.none { it.contains("#guestList") })
    }

    @Test
    fun nextExpiryIsFirstVisibleDayEnd() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { tempSpace = true }
        val publisher = GuestPortalPublisher(ORG, gateway, host)
        // Began yesterday: the first day still visible is today, whatever the grant start.
        val period = periodGrant().copy(eventDateMillis = GuestListDays.start(GuestListDays.plusDays(day1, -1))!!)
        publisher.publish(
            guests = listOf(listGuest("Ana", "TempNano00000000000001")),
            volunteers = listOf(listHolder(period)),
            transfers = emptyList(),
            hashes = mutableMapOf(),
            googleLinkAllowed = false,
            now = now,
        )
        assertNotNull(gateway.docs["guestListPortal/$UID"])
        assertEquals(TemporaryGuestPortalProjectionBuilder.visibleUntil(GuestListDays.start(day1)!!, 0), publisher.nextTemporaryExpiry)
    }

    @Test
    fun tempGroupEndedDeletesPage() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { tempSpace = true; guests += temp("Ana", "TempNano00000000000001") }
        val running = run(gateway, host)
        until("temp page") { gateway.docs["temporaryGuestPortalQr/$TEMP_UID"] != null }
        now = TemporaryGuestPortalProjectionBuilder.visibleUntil(start, 0) + 1
        running.service.republish()
        assertNull(gateway.docs["temporaryGuestPortal/$TEMP_UID"])
        assertNull(gateway.docs["temporaryGuestPortalQr/$TEMP_UID"])
    }

    @Test
    fun unchangedGuestNotRewritten() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { guestSpace = true; guests += guest() }
        val running = run(gateway, host)
        until("guest page") { gateway.docs["guestPortalQr/$UID"] != null }
        running.service.republish()
        running.service.republish()
        assertEquals(1, gateway.writes.count { it == "guestPortal/$UID" })
        assertEquals(1, gateway.writes.count { it == "guestPortalQr/$UID" })
    }

    @Test
    fun volunteerStaleCleanupIgnoresGuestKeys() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(volunteer(uid = OTHER_UID))).apply {
            guestSpace = true
            guests += guest(photo = true)
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        val running = run(gateway, host)
        until("pages") { gateway.docs["volunteerPortal/$OTHER_UID"] != null && gateway.docs["guestPortal/$UID"] != null }
        running.volunteers.value = listOf(volunteer(uid = OTHER_UID).copy(portalEnabled = false, portalUid = ""))
        until("volunteer page gone") { gateway.docs["volunteerPortal/$OTHER_UID"] == null }
        assertNotNull(gateway.docs["guestPortal/$UID"])
        assertNotNull(gateway.docs["guestPortalQr/$UID"])
        assertContentEquals(guestPhoto, host.storage["orgs/$ORG/portalPhotos/$UID.jpg"])
        assertFalse("guestPortal/$UID" in gateway.deleted)
    }

    @Test
    fun volunteerWithoutPhotoLeavesTheAccountPhotoToTheGuest() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(volunteer(photo = false))).apply {
            guestSpace = true
            guests += guest(photo = true)
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        val running = run(gateway, host)
        val photoPath = "orgs/$ORG/portalPhotos/$UID.jpg"
        until("both pages") { gateway.docs["guestPortal/$UID"] != null && gateway.docs["volunteerPortal/$UID"] != null }
        assertContentEquals(guestPhoto, host.storage[photoPath])
        assertTrue(gateway.docs["volunteerPortal/$UID"]!!["payload"].toString().contains("\"hasPhoto\":true"))
        assertTrue(gateway.docs["guestPortal/$UID"]!!["payload"].toString().contains("\"hasPhoto\":true"))
        val uploads = host.storageUploads.size
        val deletes = host.storageDeletes.size
        running.service.republish()
        running.service.republish()
        assertEquals(uploads, host.storageUploads.size, "no re-upload")
        assertEquals(deletes, host.storageDeletes.size, "no delete")
        assertContentEquals(guestPhoto, host.storage[photoPath])
    }

    @Test
    fun volunteerPhotoReplacesTheGuestPhotoOnce() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(listOf(volunteer(photo = true))).apply {
            guestSpace = true
            guests += guest(photo = true)
            volunteerPhotos["V1"] = volunteerPhoto
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        val running = run(gateway, host)
        val photoPath = "orgs/$ORG/portalPhotos/$UID.jpg"
        until("both pages") { gateway.docs["guestPortal/$UID"] != null && gateway.docs["volunteerPortal/$UID"] != null }
        assertContentEquals(volunteerPhoto, host.storage[photoPath])
        val uploads = host.storageUploads.size
        running.service.republish()
        assertEquals(uploads, host.storageUploads.size)
        assertTrue(host.storageDeletes.isEmpty())
    }

    @Test
    fun unpublishAllRemovesGuestPages() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply {
            guestSpace = true
            tempSpace = true
            guests += guest(photo = true)
            guests += temp("Ana", "TempNano00000000000001")
            guestPhotos["GuestNano0000000000001"] = guestPhoto
        }
        val running = run(gateway, host)
        until("pages") { gateway.docs["guestPortalQr/$UID"] != null && gateway.docs["temporaryGuestPortalQr/$TEMP_UID"] != null }
        running.service.unpublishAll()
        assertNull(gateway.docs["guestPortal/$UID"])
        assertNull(gateway.docs["guestPortalQr/$UID"])
        assertNull(gateway.docs["temporaryGuestPortal/$TEMP_UID"])
        assertNull(gateway.docs["temporaryGuestPortalQr/$TEMP_UID"])
        assertNull(host.storage["orgs/$ORG/portalPhotos/$UID.jpg"])
        assertTrue(host.loadPublishedHashes().keys.none { it.startsWith("$ORG/") })
    }

    @Test
    fun newLocalDayRepublishesWithoutAnyChange() = runBlocking {
        val gateway = FakeGateway()
        val host = FakeHost(emptyList()).apply { tempSpace = true; guests += temp("Ana", "TempNano00000000000001") }
        run(gateway, host, retryMs = 50)
        until("temp page") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] != null }
        now = start + 4 * DAY
        until("ended group removed by the daily republish") { gateway.docs["temporaryGuestPortal/$TEMP_UID"] == null }
    }
}
