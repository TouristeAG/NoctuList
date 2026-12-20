package com.eventmanager.app.onboarding

import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val PEOPLE = OnboardingPaths.PEOPLE
private const val CONFIG = OnboardingPaths.CONFIG
private const val DAY = 86_400_000L

class OnboardingServiceTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux", "Contactés", "En cours", "Comptes", "Intégrés"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom",
        lastName = "Nom",
        email = "E-mail",
        phone = "Téléphone",
    )

    private fun service(gateway: FakeGateway, now: Long = 1000L, simulated: Boolean = false): OnboardingService {
        var counter = 0
        return OnboardingService(ORG, gateway, clock = { now }, newId = { "n${++counter}" }, actor = { "Leo" }, workspaceSimulated = simulated)
    }

    private fun person(
        id: String,
        column: String = "c_new",
        order: Double = 0.0,
        status: OnboardingStatus = OnboardingStatus.ACTIVE,
        kind: OnboardingSourceKind = OnboardingSourceKind.MANUAL,
        archivedAt: Long = 0L,
        fields: Map<String, String> = emptyMap(),
    ) = OnboardingPerson(
        id = id,
        status = status,
        columnId = column,
        order = order,
        seen = false,
        createdAt = 500L,
        archivedAt = archivedAt,
        lastModified = 500L,
        source = OnboardingSource(kind, if (kind == OnboardingSourceKind.MANUAL) "" else "r-$id", 0L),
        fields = fields,
        edited = emptySet(),
        checks = emptyMap(),
        note = "",
    )

    private fun FakeGateway.seed(vararg people: OnboardingPerson) {
        people.forEach { docs["$PEOPLE/${it.id}"] = personToMap(it) }
    }

    private fun FakeGateway.seedBoard() {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
    }

    private suspend fun FakeGateway.pushAll() {
        push(PEOPLE)
        push(CONFIG)
    }

    private fun FakeGateway.stored(id: String): OnboardingPerson? = docs["$PEOPLE/$id"]?.let { personFromMap(id, it) }

    @Test
    fun nothingIsLoadedUntilTheFirstSnapshot() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1"))
        val service = service(gateway)
        service.start()
        assertFalse(service.loaded.value)
        gateway.push(PEOPLE)
        assertFalse(service.loaded.value)
        gateway.push(CONFIG)
        assertTrue(service.loaded.value)
        assertEquals(listOf("p1"), service.people.value.map { it.id })
    }

    @Test
    fun tombstonesAreNotExposed() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1"), person("p2", status = OnboardingStatus.ARCHIVED, archivedAt = 900L))
        gateway.docs["$PEOPLE/p3"] = tombstoneMap(person("p3", kind = OnboardingSourceKind.GOOGLE_FORMS), 800L)
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        assertEquals(setOf("p1", "p2"), service.people.value.map { it.id }.toSet())
    }

    @Test
    fun defaultsAreCreatedOnceAndOnlyTheBoard() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = service(gateway)
        service.start()
        service.ensureDefaults(names)
        assertTrue(gateway.writes.isEmpty())

        gateway.pushAll()
        service.ensureDefaults(names)
        val board = gateway.docs["$CONFIG/${OnboardingPaths.BOARD}"]
        assertNotNull(board)
        assertEquals(defaultBoard(names), boardFromMap(board))
        assertNull(gateway.docs["$CONFIG/${OnboardingPaths.FIELDS}"])
        assertEquals(1, gateway.writes.size)

        service.ensureDefaults(names)
        assertEquals(1, gateway.writes.size)
        assertEquals(4, service.fields.value.size)
        assertEquals(defaultFields(names), service.fields.value)
    }

    @Test
    fun twoWritesToOneCardTouchOnlyTheirOwnFields() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1", fields = mapOf("f_first" to "Léa")))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.setCheck("p1", "k_visit", true))
        assertTrue(service.setNote("p1", "x"))

        val stored = gateway.stored("p1")!!
        assertEquals(OnboardingMark(on = true, at = 1000L, by = "Leo"), stored.checks["k_visit"])
        assertEquals("x", stored.note)
        assertEquals("Léa", stored.fields["f_first"])
        assertEquals("c_new", stored.columnId)
        val (key, data) = gateway.payloads.last()
        assertEquals("$PEOPLE/p1", key)
        assertEquals(setOf("note", "lastModified"), data.keys)
        val (_, check) = gateway.payloads[gateway.payloads.size - 2]
        assertEquals(setOf("checks", "lastModified"), check.keys)
    }

    /**
     * The rules let only an organisation admin change `workspace`. Every write a member makes from the board must
     * therefore leave the key out: a merge of the changed keys, or a tombstone that drops the whole card.
     */
    @Test
    fun aMembersCardWritesNeverCarryTheWorkspaceBlock() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val ws = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 5L, 6L)
        val other = person("p2", column = "c_contacted", order = 1.0)
        gateway.seed(
            person("p1", fields = mapOf("f_first" to "Léa")).copy(workspace = ws),
            other,
            person("p3", kind = OnboardingSourceKind.GOOGLE_FORMS).copy(workspace = ws),
        )
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        val before = gateway.payloads.size

        assertTrue(service.movePerson("p1", "c_contacted", other, null))
        assertTrue(service.setCheck("p1", "k_visit", true))
        assertTrue(service.setField("p1", "f_first", "Lea"))
        assertTrue(service.setNote("p1", "x"))
        assertTrue(service.markSeen("p1"))
        assertTrue(service.archive("p1"))
        assertTrue(service.restore("p1"))
        assertTrue(service.addPerson(mapOf("f_first" to "Ana")))
        assertTrue(service.delete("p3"))

        val written = gateway.payloads.drop(before)
        assertEquals(9, written.size)
        assertTrue(written.none { (_, data) -> "workspace" in data.keys }, written.map { it.second.keys }.toString())
        assertEquals(ws, gateway.stored("p1")!!.workspace)
        // The tombstone has no block left, and is a DELETED card: the one case the rules let a member drop it.
        val tombstone = gateway.docs["$PEOPLE/p3"]!!
        assertEquals(OnboardingStatus.DELETED.name, tombstone["status"])
        assertFalse("workspace" in tombstone.keys)
    }

    @Test
    fun movingACardSetsColumnOrderAndSeen() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val a = person("a", column = "c_contacted", order = 1.0)
        val b = person("b", column = "c_contacted", order = 2.0)
        gateway.seed(a, b, person("p1", column = "c_new"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.movePerson("p1", "c_contacted", a, b))

        val stored = gateway.stored("p1")!!
        assertEquals("c_contacted", stored.columnId)
        assertEquals(1.5, stored.order)
        assertTrue(stored.seen)
        assertEquals(setOf("columnId", "order", "seen", "lastModified"), gateway.payloads.last().second.keys)
    }

    @Test
    fun aTightGapRenumbersTheColumn() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val a = person("a", column = "c_contacted", order = 1.0)
        val b = person("b", column = "c_contacted", order = 1.0000001)
        val c = person("c", column = "c_contacted", order = 5.0)
        gateway.seed(a, b, c, person("p1", column = "c_new"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.movePerson("p1", "c_contacted", a, b))

        val column = listOf("a", "b", "c", "p1").map { gateway.stored(it)!! }
            .filter { it.columnId == "c_contacted" }
            .sortedBy { it.order }
        assertEquals(listOf("a", "p1", "b", "c"), column.map { it.id })
        val orders = column.map { it.order }
        assertEquals(orders.distinct().size, orders.size)
        orders.zipWithNext().forEach { (x, y) -> assertTrue(x < y) }
        val moved = gateway.stored("p1")!!.order
        assertTrue(gateway.stored("a")!!.order < moved && moved < gateway.stored("b")!!.order)
    }

    @Test
    fun severalCardsLandBetweenTheNeighboursInTheirOrder() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val a = person("a", column = "c_contacted", order = 1.0)
        val b = person("b", column = "c_contacted", order = 2.0)
        gateway.seed(a, b, person("p1", column = "c_new", order = 5.0), person("p2", column = "c_new", order = 1.0))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        val result = service.movePeople(listOf("p1", "p2"), "c_contacted", a, b)

        assertEquals(OnboardingBulkResult(done = 2, failedIds = emptyList()), result)
        val column = listOf("a", "b", "p1", "p2").map { gateway.stored(it)!! }.sortedBy { it.order }
        assertEquals(listOf("a", "p1", "p2", "b"), column.map { it.id })
        assertTrue(column.all { it.columnId == "c_contacted" })
        assertTrue(gateway.stored("p1")!!.seen && gateway.stored("p2")!!.seen)
        assertEquals(setOf("columnId", "order", "seen", "lastModified"), gateway.payloads.last().second.keys)
    }

    @Test
    fun severalCardsInATightGapRenumberTheColumnFirst() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val a = person("a", column = "c_contacted", order = 1.0)
        val b = person("b", column = "c_contacted", order = 1.000001)
        val c = person("c", column = "c_contacted", order = 5.0)
        gateway.seed(a, b, c, person("p1"), person("p2"), person("p3"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertEquals(3, service.movePeople(listOf("p1", "p2", "p3"), "c_contacted", a, b).done)

        val column = listOf("a", "b", "c", "p1", "p2", "p3").map { gateway.stored(it)!! }.sortedBy { it.order }
        assertEquals(listOf("a", "p1", "p2", "p3", "b", "c"), column.map { it.id })
        column.map { it.order }.zipWithNext().forEach { (x, y) -> assertTrue(x < y) }
    }

    @Test
    fun severalCardsAtTheEndOrIntoAnEmptyColumn() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val a = person("a", column = "c_contacted", order = 3.0)
        gateway.seed(a, person("p1"), person("p2"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        service.movePeople(listOf("p1", "p2"), "c_contacted", a, null)
        assertEquals(listOf(4.0, 5.0), listOf("p1", "p2").map { gateway.stored(it)!!.order })
        service.movePeople(listOf("p2", "p1"), "c_progress", null, null)
        assertEquals(listOf(1.0, 0.0), listOf("p1", "p2").map { gateway.stored(it)!!.order })
    }

    @Test
    fun aBulkActionSkipsGoneCardsAndCountsFailures() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(
            person("p1"),
            person("p2", kind = OnboardingSourceKind.GOOGLE_FORMS),
            person("p3", kind = OnboardingSourceKind.GOOGLE_FORMS),
            person("old", status = OnboardingStatus.ARCHIVED, archivedAt = 900L),
        )
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        gateway.deniedPaths += "$PEOPLE/p2"

        val moved = service.movePeople(listOf("p1", "p2", "gone", "old"), "c_contacted", null, null)
        assertEquals(OnboardingBulkResult(done = 1, failedIds = listOf("p2")), moved)
        assertEquals("c_contacted", gateway.stored("p1")!!.columnId)
        assertEquals("c_new", gateway.stored("old")!!.columnId)

        val archived = service.archivePeople(listOf("p1", "p2", "gone", "old"))
        assertEquals(OnboardingBulkResult(done = 1, failedIds = listOf("p2")), archived)
        assertEquals(OnboardingStatus.ARCHIVED, gateway.stored("p1")!!.status)

        // The same rules as one delete: the imported card leaves a tombstone.
        val deleted = service.deletePeople(listOf("p2", "p3", "old"))
        assertEquals(OnboardingBulkResult(done = 1, failedIds = listOf("p2")), deleted)
        assertEquals(OnboardingStatus.DELETED.name, gateway.docs["$PEOPLE/p3"]!!["status"])
        assertEquals(OnboardingStatus.ARCHIVED, gateway.stored("old")!!.status)
    }

    @Test
    fun aManualPersonIsRemovedAnImportedOneLeavesATombstone() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("m1"), person("g1", kind = OnboardingSourceKind.GOOGLE_FORMS, fields = mapOf("f_first" to "Léa")))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.delete("m1"))
        assertTrue(service.delete("g1"))

        assertNull(gateway.docs["$PEOPLE/m1"])
        assertTrue("$PEOPLE/m1" in gateway.deleted)
        val tomb = gateway.docs["$PEOPLE/g1"]!!
        assertEquals("DELETED", tomb["status"])
        assertEquals(1000.0, tomb["lastModified"])
        assertNull(tomb["fields"])
        @Suppress("UNCHECKED_CAST")
        assertEquals("r-g1", (tomb["source"] as Map<String, Any?>)["responseId"])
        assertFalse("$PEOPLE/g1" in gateway.deleted)
    }

    @Test
    fun correctingAValueRecordsItAsEdited() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1", fields = mapOf("f_first" to "Léa", "f_email" to "old@b.ch")))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.setField("p1", "f_email", " a@b.ch "))

        val stored = gateway.stored("p1")!!
        assertEquals("a@b.ch", stored.fields["f_email"])
        assertEquals("Léa", stored.fields["f_first"])
        assertTrue("f_email" in stored.edited)
        assertEquals(mapOf("f_email" to true), gateway.docs["$PEOPLE/p1"]!!["edited"])
        val sent = gateway.payloads.last().second
        assertEquals(setOf("fields", "edited", "lastModified"), sent.keys)
        assertEquals(mapOf("f_email" to "a@b.ch"), sent["fields"])
        assertEquals(mapOf("f_email" to true), sent["edited"])
    }

    @Test
    fun twoCorrectionsToOneCardBothStayEdited() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1", fields = mapOf("f_a" to "1", "f_b" to "2")))
        gateway.docs["$PEOPLE/p1"] = gateway.docs["$PEOPLE/p1"]!! + ("edited" to mapOf("f_a" to true))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.setField("p1", "f_b", "deux"))

        assertEquals(mapOf("f_a" to true, "f_b" to true), gateway.docs["$PEOPLE/p1"]!!["edited"])
        assertEquals(setOf("f_a", "f_b"), gateway.stored("p1")!!.edited)
        assertEquals(mapOf("f_b" to true), gateway.payloads.last().second["edited"])
    }

    @Test
    fun deletingAColumnSendsItsPeopleToArrival() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(
            person("n1", column = "c_new", order = 0.0),
            person("n2", column = "c_new", order = 3.0),
            person("x1", column = "c_progress", order = 2.0),
            person("x2", column = "c_progress", order = 1.0),
            person("x3", column = "c_progress", order = 4.0, status = OnboardingStatus.ARCHIVED, archivedAt = 900L),
            person("o1", column = "c_done", order = 0.0),
        )
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.deleteColumn("c_progress"))

        val arrival = listOf("n1", "n2", "x1", "x2", "x3").map { gateway.stored(it)!! }
        assertTrue(arrival.all { it.columnId == "c_new" })
        assertEquals(listOf("n1", "n2", "x2", "x1", "x3"), arrival.sortedBy { it.order }.map { it.id })
        assertEquals(OnboardingStatus.ARCHIVED, gateway.stored("x3")!!.status)
        assertEquals("c_done", gateway.stored("o1")!!.columnId)
        val board = boardFromMap(gateway.docs["$CONFIG/${OnboardingPaths.BOARD}"]!!)!!
        assertEquals(listOf("c_new", "c_contacted", "c_accounts", "c_done"), board.columns.map { it.id })
    }

    @Test
    fun theArrivalColumnCannotBeDeleted() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("n1", column = "c_new"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertFalse(service.deleteColumn("c_new"))
        assertTrue(gateway.writes.isEmpty())
        assertTrue(gateway.deleted.isEmpty())
    }

    private suspend fun purgeSetup(now: Long, vararg people: OnboardingPerson): Pair<FakeGateway, OnboardingService> {
        val gateway = FakeGateway()
        gateway.seed(*people)
        gateway.seedBoard()
        gateway.serverReachable = true
        val service = service(gateway, now = now)
        service.start()
        gateway.pushAll()
        return gateway to service
    }

    private fun FakeGateway.serverMonths(value: String) {
        docs["institutionSettings/onboarding_archive_months"] = mapOf("value" to value, "lastModified" to 1.0)
    }

    @Test
    fun oldArchivesArePurged() = runBlocking<Unit> {
        val now = 400L * DAY
        val (gateway, service) = purgeSetup(
            now,
            person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY),
            person("recent", status = OnboardingStatus.ARCHIVED, archivedAt = now - 10L * DAY),
            person("active"),
        )

        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(0))
        assertTrue(gateway.deleted.isEmpty())

        assertEquals(OnboardingPurgeResult(1, 0), service.purgeArchives(12))
        assertNull(gateway.docs["$PEOPLE/old"])
        assertNotNull(gateway.docs["$PEOPLE/recent"])
        assertNotNull(gateway.docs["$PEOPLE/active"])
    }

    @Test
    fun aPersonRestoredOnTheServerIsNotPurgedFromAStaleCopy() = runBlocking<Unit> {
        val now = 400L * DAY
        val old = person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY)
        val (gateway, service) = purgeSetup(now, old)
        // Restored on another device: the server has it active, this device's copy still says archived.
        gateway.seed(old.copy(status = OnboardingStatus.ACTIVE, archivedAt = 0L))
        assertEquals(OnboardingStatus.ARCHIVED, service.people.value.single().status)

        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        assertNotNull(gateway.docs["$PEOPLE/old"])
        assertTrue(gateway.deleted.isEmpty())
    }

    @Test
    fun nothingIsPurgedWhileTheServerIsUnreachable() = runBlocking<Unit> {
        val now = 400L * DAY
        val (gateway, service) = purgeSetup(now, person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY))
        gateway.serverReachable = false

        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        assertNotNull(gateway.docs["$PEOPLE/old"])

        gateway.serverReachable = true
        gateway.failServerReads = true
        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        assertNotNull(gateway.docs["$PEOPLE/old"])
        assertTrue(gateway.deleted.isEmpty())
    }

    @Test
    fun theOrganisationsRetentionOnTheServerIsRespected() = runBlocking<Unit> {
        val now = 400L * DAY
        val (gateway, service) = purgeSetup(now, person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY))

        // The organisation chose "never"; this device's copy still says 12.
        gateway.serverMonths("0")
        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        // The organisation keeps 24 months: the 12-month-old archive stays.
        gateway.serverMonths("24")
        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        // An unreadable value: nothing is deleted.
        gateway.serverMonths("soon")
        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(12))
        assertNotNull(gateway.docs["$PEOPLE/old"])
        // The local choice of "never", not pushed yet, is kept too.
        gateway.serverMonths("6")
        assertEquals(OnboardingPurgeResult(0, 0), service.purgeArchives(0))
        assertEquals(OnboardingPurgeResult(1, 0), service.purgeArchives(6))
        assertNull(gateway.docs["$PEOPLE/old"])
    }

    @Test
    fun aFailedPurgeDeleteIsCounted() = runBlocking<Unit> {
        val now = 400L * DAY
        val (gateway, service) = purgeSetup(
            now,
            person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY, kind = OnboardingSourceKind.GOOGLE_FORMS),
        )
        gateway.refuseWrites = true
        assertEquals(OnboardingPurgeResult(0, 1), service.purgeArchives(12))
    }

    @Test
    fun tickingASecondBoxKeepsTheFirst() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1"))
        gateway.docs["$PEOPLE/p1"] = gateway.docs["$PEOPLE/p1"]!! +
            ("checks" to mapOf("k_a" to mapOf("on" to true, "at" to 10.0, "by" to "Ana")))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertTrue(service.setCheck("p1", "k_b", true))

        val stored = gateway.stored("p1")!!
        assertEquals(OnboardingMark(on = true, at = 10L, by = "Ana"), stored.checks["k_a"])
        assertEquals(OnboardingMark(on = true, at = 1000L, by = "Leo"), stored.checks["k_b"])
    }

    @Test
    fun ensureDefaultsSaysWhatHappened() = runBlocking<Unit> {
        val gateway = FakeGateway()
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        assertEquals(OnboardingDefaultsResult.CREATED, service.ensureDefaults(names))
        gateway.push(CONFIG)
        assertEquals(OnboardingDefaultsResult.PRESENT, service.ensureDefaults(names))

        val refused = FakeGateway()
        refused.refuseWrites = true
        val other = service(refused)
        other.start()
        refused.pushAll()
        assertEquals(OnboardingDefaultsResult.FAILED, other.ensureDefaults(names))

        // Created by another device between the snapshot and the transaction: already there.
        val raced = FakeGateway()
        val third = service(raced)
        third.start()
        raced.pushAll()
        raced.seedBoard()
        assertEquals(OnboardingDefaultsResult.PRESENT, third.ensureDefaults(names))
    }

    @Test
    fun anUnreadableFieldsDocumentIsNeverOverwritten() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seedBoard()
        gateway.docs["$CONFIG/${OnboardingPaths.FIELDS}"] = mapOf("schema" to 2L, "fields" to listOf("future"))
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        service.ensureDefaults(names)

        assertTrue(service.fieldsLocked.value)
        assertFalse(service.saveFields(defaultFields(names)))
        assertEquals(2L, gateway.docs["$CONFIG/${OnboardingPaths.FIELDS}"]!!["schema"])

        val fine = FakeGateway()
        fine.seedBoard()
        val other = service(fine)
        other.start()
        fine.pushAll()
        assertFalse(other.fieldsLocked.value)
        assertTrue(other.saveFields(defaultFields(names)))
    }

    @Test
    fun aRefusedWriteReturnsFalse() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        gateway.refuseWrites = true

        assertFalse(service.setNote("p1", "x"))
        assertEquals("", gateway.stored("p1")!!.note)
    }

    @Test
    fun settingTheAccountWritesAllFiveKeys() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1", fields = mapOf("f_first" to "Léa")))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        val active = OnboardingAccount(OnboardingAccountState.ACTIVE, "form-1", "vol-1", 900L, "uid-1")
        assertTrue(service.setAccount("p1", active))
        val (key, data) = gateway.payloads.last()
        assertEquals("$PEOPLE/p1", key)
        assertEquals(setOf("noctulist", "lastModified"), data.keys)
        assertEquals(
            mapOf("state" to "ACTIVE", "formId" to "form-1", "volunteerId" to "vol-1", "at" to 900.0, "uid" to "uid-1"),
            data["noctulist"],
        )
        assertEquals(1000.0, data["lastModified"])
        assertEquals(active, gateway.stored("p1")!!.account)

        // A merge never leaves the previous volunteer behind.
        val refused = OnboardingAccount(OnboardingAccountState.REFUSED, "form-2", "", 950L, "")
        assertTrue(service.setAccount("p1", refused))
        assertEquals(refused, gateway.stored("p1")!!.account)
        assertEquals("Léa", gateway.stored("p1")!!.fields["f_first"])

        // TO_REVIEW is derived from the form, never stored.
        assertTrue(service.setAccount("p1", OnboardingAccount(OnboardingAccountState.TO_REVIEW, "form-3", "", 960L, "uid-3")))
        assertEquals(OnboardingAccount(OnboardingAccountState.FORM_SENT, "form-3", "", 960L, "uid-3"), gateway.stored("p1")!!.account)
    }

    @Test
    fun anUnknownCardGetsNoAccount() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()

        assertFalse(service.setAccount("ghost", OnboardingAccount(OnboardingAccountState.ACTIVE, "form-1", "vol-1", 1L, "")))
        assertTrue(gateway.payloads.none { it.first == "$PEOPLE/ghost" })
        assertNull(gateway.docs["$PEOPLE/ghost"])
    }

    @Test
    fun stopClosesTheListenersAndResets() = runBlocking<Unit> {
        val gateway = FakeGateway()
        gateway.seed(person("p1"))
        gateway.seedBoard()
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        assertTrue(service.loaded.value)

        service.stop()
        assertTrue(gateway.listeners.isEmpty())
        assertFalse(service.loaded.value)
        assertTrue(service.people.value.isEmpty())
        assertNull(service.board.value)
    }

    // region The card's Workspace block: compare-and-set

    private suspend fun workspaceBoard(vararg people: OnboardingPerson, simulated: Boolean = false): Pair<FakeGateway, OnboardingService> {
        val gateway = FakeGateway()
        gateway.seed(*people)
        gateway.seedBoard()
        val service = service(gateway, simulated = simulated)
        service.start()
        gateway.pushAll()
        return gateway to service
    }

    private fun FakeGateway.storedWorkspace(id: String) = workspaceFromMap((docs["$PEOPLE/$id"]!!)["workspace"])

    private val lea = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 5_000L, 0L, listOf("bar@x.org"), true)

    @Test
    fun aFirstWorkspaceWriteNeedsAnEmptyCard() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        assertEquals(WorkspaceWrite.Saved(lea), service.setWorkspace("p1", lea))
        assertEquals(lea, gateway.storedWorkspace("p1"))
        // Another device creates another address for the same card: refused, the card keeps the first.
        val other = WorkspaceAccount(WorkspaceState.CREATED, "l.martin@x.org", 6_000L, 0L)
        assertEquals(WorkspaceWrite.Conflict(lea), service.setWorkspace("p1", other))
        // The same address written by another creation (another time) is another record: refused too.
        assertEquals(WorkspaceWrite.Conflict(lea), service.setWorkspace("p1", lea.copy(at = 7_000L)))
        assertEquals(lea, gateway.storedWorkspace("p1"))
    }

    @Test
    fun aWorkspaceStateNeverGoesBackAndTheAddressNeverSwitches() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        service.setWorkspace("p1", lea)
        val done = lea.copy(state = WorkspaceState.DONE, mailAt = 6_000L)
        assertEquals(WorkspaceWrite.Saved(done), service.setWorkspace("p1", done))
        // A late MAIL_SENT with what is left: what is left is written, the state stays DONE.
        val late = lea.copy(state = WorkspaceState.MAIL_SENT, mailAt = 5_500L, pendingGroups = emptyList(), pendingPhoto = false)
        val kept = late.copy(state = WorkspaceState.DONE, mailAt = 6_000L)
        assertEquals(WorkspaceWrite.Saved(kept), service.setWorkspace("p1", late))
        assertEquals(kept, gateway.storedWorkspace("p1"))
        // Another address on a card that has one: refused whatever the state.
        assertEquals(WorkspaceWrite.Conflict(kept), service.setWorkspace("p1", kept.copy(email = "boss@x.org")))
        assertEquals(kept, gateway.storedWorkspace("p1"))
    }

    @Test
    fun aWorkspaceWriteOnAGoneCardOrAFailedTransactionFails() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"), person("p2", status = OnboardingStatus.DELETED))
        assertEquals(WorkspaceWrite.Failed, service.setWorkspace("p2", lea))
        assertEquals(WorkspaceWrite.Failed, service.setWorkspace("ghost", lea))
        gateway.claimsRefused = true
        assertEquals(WorkspaceWrite.Failed, service.setWorkspace("p1", lea))
        assertEquals(WorkspaceState.NONE, gateway.storedWorkspace("p1").state)
    }

    @Test
    fun theServerSaysWhatTheCardHoldsNow() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"), person("p2", status = OnboardingStatus.ARCHIVED), person("p3", status = OnboardingStatus.DELETED))
        assertEquals(ServerCard.Found(active = true, workspace = WorkspaceAccount()), service.workspaceOnServer("p1"))
        // Written by another device, not yet in this device's snapshot.
        gateway.docs["$PEOPLE/p1"] = gateway.docs["$PEOPLE/p1"]!! + ("workspace" to workspaceToMap(lea))
        assertEquals(ServerCard.Found(active = true, workspace = lea), service.workspaceOnServer("p1"))
        assertEquals(ServerCard.Found(active = false, workspace = WorkspaceAccount()), service.workspaceOnServer("p2"))
        assertEquals(ServerCard.Gone, service.workspaceOnServer("p3"))
        assertEquals(ServerCard.Gone, service.workspaceOnServer("ghost"))
        gateway.failServerReads = true
        assertEquals(ServerCard.Unreadable, service.workspaceOnServer("p1"))
    }

    private fun FakeGateway.setWorkspaceMap(id: String, map: Map<String, Any?>) {
        docs["$PEOPLE/$id"] = docs["$PEOPLE/$id"]!! + ("workspace" to map)
    }

    @Test
    fun aWorkspaceWriteStillLandsAfterTheBoardStopped() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        // The admin area was left while Google was creating the account: the card still learns of it.
        service.stop()
        assertEquals(WorkspaceWrite.Saved(lea), service.setWorkspace("p1", lea))
        assertEquals(lea, gateway.storedWorkspace("p1"))
    }

    @Test
    fun theMailDateNeverMovesBack() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        service.setWorkspace("p1", lea)
        val mailed = lea.copy(state = WorkspaceState.MAIL_SENT, mailAt = 6_000L)
        service.setWorkspace("p1", mailed)
        // A late write of the same state with an older mail date (another device's slower run): the date stays.
        val older = mailed.copy(mailAt = 5_000L, pendingGroups = emptyList())
        assertEquals(WorkspaceWrite.Saved(older.copy(mailAt = 6_000L)), service.setWorkspace("p1", older))
        assertEquals(older.copy(mailAt = 6_000L), gateway.storedWorkspace("p1"))
    }

    @Test
    fun aBlockFromANewerVersionCountsAsTakenAndIsNeverWritten() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        val newer = mapOf("state" to "LINKED", "email" to "lea.martin@x.org", "at" to 5_000L)
        gateway.setWorkspaceMap("p1", newer)
        gateway.pushAll()
        assertEquals(WorkspaceState.UNKNOWN, service.people.value.single { it.id == "p1" }.workspace.state)
        assertEquals(WorkspaceState.UNKNOWN, (service.workspaceOnServer("p1") as ServerCard.Found).workspace.state)
        assertTrue(service.setWorkspace("p1", lea) is WorkspaceWrite.Conflict)
        assertTrue(service.setWorkspace("p1", lea.copy(state = WorkspaceState.DONE)) is WorkspaceWrite.Conflict)
        assertEquals(newer, (gateway.docs["$PEOPLE/p1"]!!)["workspace"])
    }

    @Test
    fun outsideTheSimulationASimulatedRecordIsNoAccountAndARealOneReplacesIt() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"))
        val fake = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@asso-test.example", 4_000L, 4_500L, sim = true)
        gateway.setWorkspaceMap("p1", workspaceToMap(fake))
        gateway.pushAll()
        assertEquals(WorkspaceAccount(), service.people.value.single { it.id == "p1" }.workspace)
        assertEquals(ServerCard.Found(active = true, workspace = WorkspaceAccount()), service.workspaceOnServer("p1"))
        // The real account takes the card's place, written as a real one.
        assertEquals(WorkspaceWrite.Saved(lea), service.setWorkspace("p1", lea))
        assertEquals(lea, gateway.storedWorkspace("p1"))
        assertEquals(false, (gateway.docs["$PEOPLE/p1"]!!["workspace"] as Map<*, *>)["sim"])
        // Nothing to clear outside the simulation.
        assertFalse(service.clearSimulatedWorkspace("p1"))
    }

    @Test
    fun theSimulationMarksItsWritesAndNeverTouchesARealRecord() = runBlocking<Unit> {
        val (gateway, service) = workspaceBoard(person("p1"), person("p2"), simulated = true)
        // A simulated creation on an empty card is marked as such.
        val fake = lea.copy(email = "lea.martin@asso-test.example")
        assertEquals(WorkspaceWrite.Saved(fake.copy(sim = true)), service.setWorkspace("p1", fake))
        assertEquals(true, (gateway.docs["$PEOPLE/p1"]!!["workspace"] as Map<*, *>)["sim"])
        // A real account on p2: shown as it is, but no simulated write lands on it.
        gateway.setWorkspaceMap("p2", workspaceToMap(lea))
        gateway.pushAll()
        assertEquals(lea, service.people.value.single { it.id == "p2" }.workspace)
        assertEquals(WorkspaceWrite.Conflict(lea), service.setWorkspace("p2", lea.copy(state = WorkspaceState.MAIL_SENT, mailAt = 6_000L)))
        assertEquals(WorkspaceWrite.Conflict(lea), service.setWorkspace("p2", lea.copy(state = WorkspaceState.DONE)))
        assertEquals(lea, gateway.storedWorkspace("p2"))
        // « Effacer le compte fictif »: only a simulated record goes.
        assertFalse(service.clearSimulatedWorkspace("p2"))
        assertEquals(lea, gateway.storedWorkspace("p2"))
        assertTrue(service.clearSimulatedWorkspace("p1"))
        assertEquals(WorkspaceAccount(), gateway.storedWorkspace("p1"))
        // The card is free again for a new simulated creation.
        assertEquals(WorkspaceWrite.Saved(fake.copy(at = 9_000L, sim = true)), service.setWorkspace("p1", fake.copy(at = 9_000L)))
    }

    // endregion
}
