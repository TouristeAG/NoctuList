package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntriesRecorderTest {
    private val zone: ZoneId = ZoneId.of("Europe/Zurich")
    private fun millis(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    /** Keeps written documents and the range listeners, as `orgs/{org}/{collection}`. */
    private class EntriesGateway : NoOpFirestoreGateway() {
        val docs = LinkedHashMap<String, Map<String, Any?>>()
        val listeners = LinkedHashMap<String, suspend (List<Pair<String, Map<String, Any?>>>) -> Unit>()
        val ranges = mutableListOf<String>()
        var queries = 0
        var refuse: Exception? = null

        override fun isAvailable() = true

        override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
            refuse?.let { throw it }
            docs["$orgId/$collection/$docId"] = data
        }

        override fun listenCollectionRange(
            orgId: String,
            collection: String,
            field: String,
            from: String,
            to: String,
            onSnapshot: suspend (List<Pair<String, Map<String, Any?>>>) -> Unit,
        ): AutoCloseable {
            ranges += "$orgId/$collection/$field:$from..$to"
            listeners["$orgId/$collection"] = onSnapshot
            return AutoCloseable { listeners.remove("$orgId/$collection") }
        }

        override suspend fun queryCollectionRange(
            orgId: String,
            collection: String,
            field: String,
            from: String,
            to: String,
        ): List<Pair<String, Map<String, Any?>>> {
            queries++
            val prefix = "$orgId/$collection/"
            return docs.filterKeys { it.startsWith(prefix) }
                .map { (key, data) -> key.removePrefix(prefix) to data }
                .filter { (_, data) -> (data[field] as String) in from..to }
        }

        suspend fun push(orgId: String) {
            val prefix = "$orgId/${EntryDocs.COLLECTION}/"
            listeners["$orgId/${EntryDocs.COLLECTION}"]?.invoke(
                docs.filterKeys { it.startsWith(prefix) }.map { (key, data) -> key.removePrefix(prefix) to data },
            )
        }
    }

    private var clock = millis("2026-12-28T23:30")

    private fun recorder(
        gateway: EntriesGateway,
        enabled: Boolean = true,
        orgs: List<String> = listOf("o1"),
        writable: () -> Boolean = { true },
    ) = EntriesRecorder(
        gateway = { gateway },
        enabled = { enabled },
        orgIds = { orgs },
        fallbackOrgId = { "o1" },
        offsetHours = { 6 },
        deviceId = { "device-1" },
        email = { "door@team.example" },
        scope = CoroutineScope(Dispatchers.Unconfined),
        zone = zone,
        now = { clock },
        writable = writable,
    )

    private fun draft(personId: String = "vol1", kind: EntryKind = EntryKind.VOLUNTEER) = EntryDraft(
        kind = kind,
        personId = personId,
        personName = "Luca Rossi",
        reason = EntryReason.FREE_ENTRY,
        via = EntryVia.QR,
        people = 2,
    )

    @Test
    fun dayFollowsTheDateChangeOffset() {
        assertEquals("2026-12-28", EntryDocs.dayOf(millis("2026-12-28T20:00"), zone, 6))
        assertEquals("2026-12-28", EntryDocs.dayOf(millis("2026-12-29T05:59"), zone, 6))
        assertEquals("2026-12-29", EntryDocs.dayOf(millis("2026-12-29T06:00"), zone, 6))
        assertEquals("2026-12-29", EntryDocs.dayOf(millis("2026-12-29T05:59"), zone, 0))
    }

    @Test
    fun mapRoundTripKeepsEveryField() {
        val entry = EntryRecord(
            id = "e1", orgId = "o1", day = "2026-12-28", at = millis("2026-12-28T23:30"),
            kind = EntryKind.FRIEND, personId = "vol1", personName = "Luca Rossi", people = 1,
            reason = EntryReason.PLUS_ONE, via = EntryVia.NFC, venueName = "Groove", jobId = "job1",
            deviceId = "d1", byEmail = "door@team.example", repeat = true,
        )
        val map = EntryDocs.toMap(entry)
        assertTrue(map["at"] is Double, "the time is written as a number the rules accept")
        assertTrue(map["people"] is Int, "people must be an int for the rules")
        assertEquals(entry, EntryDocs.fromMap("o1", "e1", map))
        // Numbers back as Long or digit strings (desktop) read the same.
        assertEquals(entry, EntryDocs.fromMap("o1", "e1", map + ("at" to entry.at) + ("people" to "1")))
        val noJob = entry.copy(jobId = null)
        assertEquals(noJob, EntryDocs.fromMap("o1", "e1", EntryDocs.toMap(noJob)))
    }

    @Test
    fun mapClampsPeopleAndRejectsForeignDocuments() {
        val map = EntryDocs.toMap(EntryRecord("e", "o1", "2026-12-28", 1L, EntryKind.VOLUNTEER, "v", "", 80, EntryReason.FREE_ENTRY, EntryVia.QR))
        assertEquals(50, map["people"])
        assertNull(EntryDocs.fromMap("o1", "e", map - "personId"))
        assertNull(EntryDocs.fromMap("o1", "e", map + ("kind" to "ALIEN")))
    }

    @Test
    fun secondEntryOfTheNightIsARepeat() {
        val gateway = EntriesGateway()
        val entries = recorder(gateway)
        entries.refresh()
        val first = assertNotNull(entries.record(draft(), id = "e1"))
        assertFalse(first.repeat)
        assertEquals("2026-12-28", first.day)
        assertEquals("device-1", first.deviceId)
        assertEquals("door@team.example", first.byEmail)
        assertEquals(1, gateway.docs.size, "the entry is written at once")
        assertEquals(first, entries.lastEntryTonight("vol1"))

        clock = millis("2026-12-29T01:10")
        val second = assertNotNull(entries.record(draft(), id = "e2"))
        assertTrue(second.repeat)
        assertEquals(second, entries.lastEntryTonight("vol1"))
        assertEquals(listOf("e2", "e1"), entries.entriesTonight.value.map { it.id })
    }

    @Test
    fun friendsAreNeitherRepeatsNorTheHoldersOwnEntry() {
        val entries = recorder(EntriesGateway())
        val friend = assertNotNull(entries.record(draft(kind = EntryKind.FRIEND), id = "f1"))
        assertFalse(friend.repeat)
        assertNull(entries.lastEntryTonight("vol1"))
        assertFalse(assertNotNull(entries.record(draft(), id = "e1")).repeat)
        assertFalse(assertNotNull(entries.record(draft(kind = EntryKind.FRIEND), id = "f2")).repeat)
    }

    @Test
    fun aNewNightStartsWithoutRepeats() {
        val entries = recorder(EntriesGateway())
        entries.record(draft(), id = "e1")
        clock = millis("2026-12-29T22:00")
        assertNull(entries.lastEntryTonight("vol1"))
        assertFalse(assertNotNull(entries.record(draft(), id = "e2")).repeat)
    }

    @Test
    fun sameActionIdIsRecordedOnce() {
        val gateway = EntriesGateway()
        val entries = recorder(gateway)
        val first = entries.record(draft(), id = "e1")
        val again = entries.record(draft(), id = "e1")
        assertEquals(first, again)
        assertEquals(1, entries.entriesTonight.value.size)
        assertEquals(1, gateway.docs.size)
    }

    @Test
    fun sheetsOrganisationsRecordNothing() {
        val gateway = EntriesGateway()
        val entries = recorder(gateway, enabled = false)
        entries.refresh()
        assertNull(entries.record(draft(), id = "e1"))
        assertTrue(gateway.docs.isEmpty())
        assertTrue(gateway.listeners.isEmpty())
        assertTrue(entries.entriesTonight.value.isEmpty())
        assertNull(entries.lastEntryTonight("vol1"))
        assertTrue(runBlocking { entries.loadEntries("2026-12-01", "2026-12-31") }.isEmpty())
        assertEquals(0, gateway.queries)
    }

    @Test
    fun listensToTonightAndLastNightOfEveryOrganisation() = runBlocking {
        val gateway = EntriesGateway()
        val entries = recorder(gateway, orgs = listOf("o1", "o2"))
        entries.refresh()
        entries.refresh()
        assertEquals(
            listOf("o1/entries/day:2026-12-27..2026-12-28", "o2/entries/day:2026-12-27..2026-12-28"),
            gateway.ranges,
            "a refresh with nothing changed keeps the listeners",
        )
        // Another device's entry, and this device's own once the server has it: shown once each.
        val mine = assertNotNull(entries.record(draft(), id = "e1"))
        gateway.docs["o2/entries/x1"] = EntryDocs.toMap(mine.copy(id = "x1", orgId = "o2", personId = "g9"))
        gateway.push("o1")
        gateway.push("o2")
        assertEquals(setOf("e1", "x1"), entries.entriesTonight.value.map { it.id }.toSet())
        assertEquals(2, entries.entriesTonight.value.size)

        clock = millis("2026-12-29T07:00")
        entries.refresh()
        assertEquals("o1/entries/day:2026-12-28..2026-12-29", gateway.ranges[2], "the night moves at the date change")
    }

    @Test
    fun refusedWriteLeavesTheList() {
        val gateway = EntriesGateway().apply { refuse = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.") }
        val entries = recorder(gateway)
        assertNotNull(entries.record(draft(), id = "e1"))
        assertTrue(entries.entriesTonight.value.isEmpty(), "rules not republished: the entry will never land")

        // Offline: kept and shown, Firestore sends it later.
        gateway.refuse = IllegalStateException("UNAVAILABLE")
        assertNotNull(entries.record(draft(), id = "e2"))
        assertEquals(listOf("e2"), entries.entriesTonight.value.map { it.id })
    }

    @Test
    fun loadEntriesReadsTheRangeOncePerRange() = runBlocking {
        val gateway = EntriesGateway()
        fun put(id: String, day: String, at: String) {
            gateway.docs["o1/entries/$id"] = EntryDocs.toMap(
                EntryRecord(id, "o1", day, millis(at), EntryKind.PERMANENT_GUEST, "g$id", "Ana Diaz", 1, EntryReason.GUEST_LIST, EntryVia.GUEST_LIST),
            )
        }
        put("a", "2026-12-20", "2026-12-20T23:00")
        put("b", "2026-12-21", "2026-12-21T23:00")
        put("c", "2026-12-25", "2026-12-25T23:00")
        val entries = recorder(gateway)
        assertEquals(listOf("a", "b"), entries.loadEntries("2026-12-20", "2026-12-21").map { it.id })
        put("d", "2026-12-21", "2026-12-21T23:30")
        assertEquals(listOf("a", "b"), entries.loadEntries("2026-12-20", "2026-12-21").map { it.id }, "cached per range")
        assertEquals(1, gateway.queries)
        assertEquals(listOf("b", "d", "c"), entries.loadEntries("2026-12-21", "2026-12-25").map { it.id })
        assertEquals(2, gateway.queries)
    }

    @Test
    fun loadEntriesTakesTonightFromTheLiveList() = runBlocking {
        val gateway = EntriesGateway()
        val entries = recorder(gateway)
        entries.refresh()
        assertTrue(entries.loadEntries("2026-12-20", "2026-12-28").isEmpty())
        entries.record(draft(), id = "e1")
        assertEquals(listOf("e1"), entries.loadEntries("2026-12-20", "2026-12-28").map { it.id }, "a cached range still shows tonight")
    }

    @Test
    fun draftsKeyVolunteersByTheirIdEverywhere() {
        val volunteer = Volunteer(id = "vol1", name = "Luca", lastNameAbbreviation = "R.", email = "", phoneNumber = "", dateOfBirth = "", firebaseOrgId = "o1")
        val benefitRow = Guest(name = "Luca", invitations = 1, venueName = "BOTH", isVolunteerBenefit = true, volunteerId = "vol1", firebaseOrgId = "o1")
        val permanent = Guest(nanoId = "g1", name = "Ana", lastNameAbbreviation = "D.", invitations = 2, venueName = "Groove", firebaseOrgId = "o1")

        val viaRow = guestListEntry(benefitRow, null, EntryVia.GUEST_LIST)
        assertEquals(EntryKind.VOLUNTEER_GUEST, viaRow.kind)
        assertEquals("vol1", viaRow.personId)
        assertEquals("vol1", volunteerFreeEntry(volunteer, EntryVia.QR).personId)
        // Letting a person in records that person only; their +n come in one by one.
        assertEquals(1, volunteerFreeEntry(volunteer, EntryVia.QR).people)
        assertEquals(1, viaRow.people)

        val guest = guestListEntry(permanent, null, EntryVia.SEARCH)
        assertEquals(EntryKind.PERMANENT_GUEST, guest.kind)
        assertEquals("g1", guest.personId)
        assertEquals(1, guest.people)
        assertEquals("Groove", guest.venueName)
        val temporary = Guest(nanoId = "t1", name = "Tom", invitations = 3, venueName = "Groove", isTemporaryGuest = true, firebaseOrgId = "o1")
        assertEquals(1, temporaryGuestEntry(temporary, EntryVia.QR).people)

        val plusOne = plusOneEntry("g1", "Ana D.", "o1", EntryVia.QR, "Groove")
        assertEquals(EntryKind.FRIEND, plusOne.kind)
        assertEquals(EntryReason.PLUS_ONE, plusOne.reason)
        assertEquals(1, plusOne.people)
        assertEquals("g1", plusOne.personId)
        assertEquals(null, plusOne.jobId)

        val job = Job(volunteerId = "vol1", jobType = JobType.BAR, jobTypeName = "Bar", venueName = "Groove", date = 0L, shiftTime = ShiftTime.BEFORE_MIDNIGHT, jobNanoId = "job1")
        val unique = benefitEntry(volunteer, job, invites = 2, friend = false, via = EntryVia.NFC)
        assertEquals(EntryReason.UNIQUE_ENTRY, unique.reason)
        assertEquals(3, unique.people)
        assertEquals("job1", unique.jobId)
        val friend = benefitEntry(volunteer, job, invites = 2, friend = true, via = EntryVia.NFC)
        assertEquals(EntryKind.FRIEND, friend.kind)
        assertEquals(EntryReason.PLUS_ONE, friend.reason)
        assertEquals(1, friend.people)
        assertEquals("vol1", friend.personId)
        // A single entry spent for someone already in: its +n are friends, never a repeat.
        assertEquals(2, benefitEntry(volunteer, job, invites = 2, friend = true, via = EntryVia.NFC, friends = 2).people)
    }

    @Test
    fun pausedWritesRecordNothingAndShowNothing() {
        val gateway = EntriesGateway()
        var paused = true
        val rec = recorder(gateway, writable = { !paused })
        rec.refresh()
        assertNull(rec.record(draft(), "e1"))
        assertTrue(rec.entriesTonight.value.isEmpty())
        assertTrue(gateway.docs.isEmpty())

        // Paused between the record and its write: the entry is dropped, not left as done.
        paused = false
        gateway.refuse = com.eventmanager.app.data.update.RequiredUpdateLock.PausedException()
        assertNotNull(rec.record(draft(), "e2"))
        assertTrue(rec.entriesTonight.value.isEmpty())
    }

    @Test
    fun repeatPassAndNameFallback() {
        val gateway = EntriesGateway()
        val rec = recorder(gateway)
        rec.refresh()
        val volunteer = Volunteer(id = "vol1", name = "Luca", lastNameAbbreviation = "R.", email = "", phoneNumber = "", dateOfBirth = "", firebaseOrgId = "o1")
        assertNotNull(rec.record(draft(), "e1"))
        val again = rec.record(volunteerRepeatEntry(volunteer, EntryReason.UNIQUE_ENTRY, EntryVia.QR), "e2")
        assertNotNull(again)
        assertTrue(again.repeat)
        assertEquals(1, again.people)

        val job = Job(volunteerId = "vol1", jobType = JobType.BAR, jobTypeName = "Bar", venueName = "Groove", date = 0L, shiftTime = ShiftTime.BEFORE_MIDNIGHT, jobNanoId = "job1")
        assertEquals("Luca R.", benefitEntry(null, job, invites = 0, friend = false, via = EntryVia.NFC, fallbackName = "Luca R.").personName)
    }
}
