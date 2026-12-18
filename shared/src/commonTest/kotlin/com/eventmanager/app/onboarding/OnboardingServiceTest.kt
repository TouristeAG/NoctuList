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

    private fun service(gateway: FakeGateway, now: Long = 1000L): OnboardingService {
        var counter = 0
        return OnboardingService(ORG, gateway, clock = { now }, newId = { "n${++counter}" }, actor = { "Leo" })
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
        assertEquals(1000L, tomb["lastModified"])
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

    @Test
    fun oldArchivesArePurged() = runBlocking<Unit> {
        val now = 400L * DAY
        val gateway = FakeGateway()
        gateway.seed(
            person("old", status = OnboardingStatus.ARCHIVED, archivedAt = now - 365L * DAY),
            person("recent", status = OnboardingStatus.ARCHIVED, archivedAt = now - 10L * DAY),
            person("active"),
        )
        gateway.seedBoard()
        val service = service(gateway, now = now)
        service.start()
        gateway.pushAll()

        assertEquals(0, service.purgeArchives(0))
        assertTrue(gateway.deleted.isEmpty())

        assertEquals(1, service.purgeArchives(12))
        assertNull(gateway.docs["$PEOPLE/old"])
        assertNotNull(gateway.docs["$PEOPLE/recent"])
        assertNotNull(gateway.docs["$PEOPLE/active"])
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
}
