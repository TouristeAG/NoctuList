package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingCodecTest {
    private fun person() = OnboardingPerson(
        id = "p1",
        status = OnboardingStatus.ACTIVE,
        columnId = "c_new",
        order = 2.5,
        seen = true,
        createdAt = 1000L,
        archivedAt = 0L,
        lastModified = 2000L,
        source = OnboardingSource(OnboardingSourceKind.GOOGLE_FORMS, "r1", 900L),
        fields = mapOf("f_first" to "Léa", "f_last" to "Martin"),
        edited = setOf("f_last"),
        checks = mapOf("k_visit" to OnboardingMark(true, 5L, "u1"), "k_training" to OnboardingMark(false, 6L, "u2")),
        note = "à rappeler",
    )

    private fun base(extra: Map<String, Any?> = emptyMap()): Map<String, Any?> =
        mapOf<String, Any?>("schema" to 1L, "status" to "ACTIVE") + extra

    @Test
    fun aPersonRoundTrips() {
        val p = person()
        assertEquals(p, personFromMap(p.id, personToMap(p)))
    }

    @Test
    fun editedIsReadFromAMapAndFromALegacyList() {
        val fromMap = personFromMap("a", base(mapOf("edited" to mapOf("f_a" to true, "f_b" to false, "f_c" to "yes"))))!!
        assertEquals(setOf("f_a"), fromMap.edited)
        val fromList = personFromMap("a", base(mapOf("edited" to listOf("f_a", "f_b", 3L))))!!
        assertEquals(setOf("f_a", "f_b"), fromList.edited)
        assertEquals(mapOf("f_last" to true), personToMap(person())["edited"])
    }

    @Test
    fun numbersComeBackAsLongOrDouble() {
        assertEquals(3.0, personFromMap("a", base(mapOf("order" to 3L)))!!.order)
        assertEquals(3.0, personFromMap("a", base(mapOf("order" to 3.0)))!!.order)
        assertEquals(1234L, personFromMap("a", base(mapOf("createdAt" to 1234.0)))!!.createdAt)
    }

    @Test
    fun aNewerSchemaIsSkipped() {
        assertNull(personFromMap("a", mapOf("schema" to 2L, "status" to "ACTIVE")))
        assertNull(personFromMap("a", mapOf("status" to "ACTIVE")))
        assertNull(personFromMap("a", mapOf("schema" to 1L, "status" to "WHATEVER")))
    }

    @Test
    fun aDamagedShapeDoesNotThrow() {
        val p = personFromMap("a", base(mapOf("fields" to 5L, "checks" to "oops")))!!
        assertTrue(p.fields.isEmpty())
        assertTrue(p.checks.isEmpty())
        assertEquals(OnboardingSourceKind.MANUAL, p.source.kind)
    }

    @Test
    fun aTombstoneKeepsOnlyWhatStopsAReimport() {
        val m = tombstoneMap(person(), 77L)
        assertEquals(setOf("schema", "status", "source", "lastModified"), m.keys)
        assertEquals("DELETED", m["status"])
        assertEquals(77.0, m["lastModified"])
    }

    @Test
    fun textIsTrimmedAndCapped() {
        assertEquals(2000, cleanText(" a ".repeat(3000)).length)
        val long = "x".repeat(3000)
        val m = personToMap(person().copy(fields = mapOf("f_first" to long), note = long))
        @Suppress("UNCHECKED_CAST")
        assertEquals(2000, (m["fields"] as Map<String, String>)["f_first"]!!.length)
        assertEquals(2000, (m["note"] as String).length)
    }

    @Test
    fun aBoardRoundTripsAndRespectsLimits() {
        val board = OnboardingBoard(
            columns = (1..14).map { OnboardingColumn("c$it", "C$it") },
            arrivalColumnId = "c2",
            checks = (1..10).map { OnboardingCheck("k$it", "K$it") },
        )
        val decoded = boardFromMap(boardToMap(board, 1L))!!
        assertEquals(12, decoded.columns.size)
        assertEquals(8, decoded.checks.size)
        assertEquals("c2", decoded.arrivalColumnId)

        val stray = boardFromMap(boardToMap(board.copy(arrivalColumnId = "nope"), 1L))!!
        assertEquals("c1", stray.arrivalColumnId)

        assertNull(boardFromMap(mapOf("schema" to 1L, "columns" to emptyList<Any>())))
    }

    @Test
    fun fieldsKeepOneOfEachBuiltInTarget() {
        fun f(id: String, t: OnboardingTarget) = OnboardingField(id, id, t, false, true, "")
        val decoded = fieldsFromMap(
            fieldsToMap(listOf(f("a", OnboardingTarget.EMAIL), f("b", OnboardingTarget.EMAIL)), 1L),
        )!!
        assertEquals(OnboardingTarget.EMAIL, decoded[0].target)
        assertEquals(OnboardingTarget.CUSTOM, decoded[1].target)

        val many = (1..70).map { f("x$it", OnboardingTarget.CUSTOM) }
        assertEquals(60, fieldsFromMap(fieldsToMap(many, 1L))!!.size)
        assertNull(fieldsFromMap(mapOf("fields" to emptyList<Any>())))
    }

    @Test
    fun timesAreReadFromANumberOrADigitString() {
        val map = base(
            mapOf(
                "createdAt" to "1700000000000",
                "archivedAt" to 1_700_000_000_500.0,
                "lastModified" to "1700000000900",
                "source" to mapOf("kind" to "GOOGLE_FORMS", "responseId" to "r", "receivedAt" to "1699999999000"),
                "checks" to mapOf("k" to mapOf("on" to true, "at" to "1700000000100", "by" to "Ana")),
            ),
        )
        val p = personFromMap("a", map)!!
        assertEquals(1_700_000_000_000L, p.createdAt)
        assertEquals(1_700_000_000_500L, p.archivedAt)
        assertEquals(1_700_000_000_900L, p.lastModified)
        assertEquals(1_699_999_999_000L, p.source.receivedAt)
        assertEquals(1_700_000_000_100L, p.checks["k"]!!.at)
        assertEquals(1L, personFromMap("a", mapOf("schema" to "1", "status" to "ACTIVE", "createdAt" to 1L))!!.createdAt)
    }

    @Test
    fun timesAreWrittenAsTheProjectWritesThem() {
        val map = personToMap(person())
        assertEquals(1000.0, map["createdAt"])
        assertEquals(0.0, map["archivedAt"])
        assertEquals(2000.0, map["lastModified"])
        @Suppress("UNCHECKED_CAST")
        assertEquals(900.0, (map["source"] as Map<String, Any?>)["receivedAt"])
        @Suppress("UNCHECKED_CAST")
        assertEquals(5.0, ((map["checks"] as Map<String, Any?>)["k_visit"] as Map<String, Any?>)["at"])
        assertEquals(7.0, tombstoneMap(person(), 7L)["lastModified"])
        assertEquals(8.0, boardToMap(OnboardingBoard(listOf(OnboardingColumn("c", "C")), "c", emptyList()), 8L)["lastModified"])
        assertEquals(9.0, fieldsToMap(emptyList(), 9L)["lastModified"])
    }

    @Test
    fun duplicateIdsAreKeptOnce() {
        val board = boardFromMap(
            mapOf(
                "schema" to 1L,
                "columns" to listOf(mapOf("id" to "a", "name" to "A"), mapOf("id" to "b", "name" to "B"), mapOf("id" to "a", "name" to "A2")),
                "arrivalColumnId" to "a",
                "checks" to listOf(mapOf("id" to "k", "name" to "K"), mapOf("id" to "k", "name" to "K2")),
            ),
        )!!
        assertEquals(listOf(OnboardingColumn("a", "A"), OnboardingColumn("b", "B")), board.columns)
        assertEquals(listOf(OnboardingCheck("k", "K")), board.checks)
        val fields = fieldsFromMap(
            mapOf(
                "schema" to 1L,
                "fields" to listOf(
                    mapOf("id" to "f", "label" to "First", "target" to "CUSTOM"),
                    mapOf("id" to "f", "label" to "Again", "target" to "CUSTOM"),
                    mapOf("id" to "g", "label" to "G", "target" to "CUSTOM"),
                ),
            ),
        )!!
        assertEquals(listOf("First", "G"), fields.map { it.label })
    }

    @Test
    fun aCardWithoutAccountKeepsItsOldShape() {
        val map = personToMap(person())
        assertFalse("noctulist" in map)
        assertEquals(OnboardingAccount(), personFromMap("p1", map)!!.account)
    }

    @Test
    fun anAccountRoundTrips() {
        val account = OnboardingAccount(OnboardingAccountState.FORM_SENT, "form-1", "", 1234L, "uid-1")
        val p = person().copy(account = account)
        val map = personToMap(p)
        assertEquals(
            mapOf("state" to "FORM_SENT", "formId" to "form-1", "volunteerId" to "", "at" to 1234.0, "uid" to "uid-1"),
            map["noctulist"],
        )
        assertEquals(p, personFromMap(p.id, map))
        val active = person().copy(account = OnboardingAccount(OnboardingAccountState.ACTIVE, "form-1", "vol-1", 9L, ""))
        assertEquals(active, personFromMap(active.id, personToMap(active)))
        val long = personToMap(person().copy(account = OnboardingAccount(OnboardingAccountState.ACTIVE, "f".repeat(100), "v".repeat(100), 1L, "u".repeat(100))))
        @Suppress("UNCHECKED_CAST")
        val stored = long["noctulist"] as Map<String, Any?>
        assertEquals(64, (stored["formId"] as String).length)
        assertEquals(64, (stored["volunteerId"] as String).length)
        assertEquals(64, (stored["uid"] as String).length)
    }

    @Test
    fun aDamagedAccountIsNone() {
        assertEquals(OnboardingAccount(), personFromMap("a", base(mapOf("noctulist" to "ACTIVE")))!!.account)
        assertEquals(OnboardingAccount(), personFromMap("a", base(mapOf("noctulist" to mapOf("state" to "LOST", "formId" to "f"))))!!.account)
        assertEquals(OnboardingAccount(), personFromMap("a", base(mapOf("noctulist" to mapOf("formId" to "f"))))!!.account)
        assertEquals(OnboardingAccount(), personFromMap("a", base())!!.account)
        val lenient = personFromMap("a", base(mapOf("noctulist" to mapOf("state" to "ACTIVE", "formId" to 5L, "at" to "77"))))!!.account
        assertEquals(OnboardingAccount(OnboardingAccountState.ACTIVE, "", "", 77L, ""), lenient)
        assertEquals(OnboardingAccountState.TO_REVIEW, personFromMap("a", base(mapOf("noctulist" to mapOf("state" to "TO_REVIEW"))))!!.account.state)
    }

    @Test
    fun aTombstoneForgetsTheAccount() {
        val p = person().copy(account = OnboardingAccount(OnboardingAccountState.ACTIVE, "form-1", "vol-1", 9L, "uid-1"))
        assertFalse("noctulist" in tombstoneMap(p, 77L))
    }

    @Test
    fun aWorkspaceBlockRoundTripsAndIsOmittedWhenDefault() {
        assertFalse("workspace" in personToMap(person()))
        val ws = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@x.org", 12L, 34L)
        val p = person().copy(workspace = ws)
        val map = personToMap(p)
        assertEquals(
            mapOf(
                "state" to "MAIL_SENT", "email" to "lea.martin@x.org", "at" to 12.0, "mailAt" to 34.0,
                "pendingGroups" to emptyList<String>(), "pendingPhoto" to false, "sim" to false,
            ),
            map["workspace"],
        )
        assertEquals(p, personFromMap(p.id, map))
        @Suppress("UNCHECKED_CAST")
        val long = personToMap(person().copy(workspace = ws.copy(email = "a".repeat(300))))["workspace"] as Map<String, Any?>
        assertEquals(254, (long["email"] as String).length)
    }

    @Test
    fun aDamagedWorkspaceBlockIsNone() {
        assertEquals(WorkspaceAccount(), personFromMap("a", base(mapOf("workspace" to "DONE")))!!.workspace)
        // A state this version does not know (a newer version wrote it) is taken, never no account.
        assertEquals(
            WorkspaceAccount(WorkspaceState.UNKNOWN, "e"),
            personFromMap("a", base(mapOf("workspace" to mapOf("state" to "LOST", "email" to "e"))))!!.workspace,
        )
        assertEquals(WorkspaceAccount(), personFromMap("a", base())!!.workspace)
        val lenient = personFromMap("a", base(mapOf("workspace" to mapOf("state" to "CREATED", "email" to 5L, "at" to "77"))))!!.workspace
        assertEquals(WorkspaceAccount(WorkspaceState.CREATED, "", 77L, 0L), lenient)
    }

    @Test
    fun whatIsLeftToDoRoundTrips() {
        val ws = WorkspaceAccount(
            WorkspaceState.MAIL_SENT, "lea.martin@x.org", 12L, 34L,
            pendingGroups = listOf("benevoles@x.org", "news@x.org"), pendingPhoto = true,
        )
        val p = person().copy(workspace = ws)
        val map = personToMap(p)
        @Suppress("UNCHECKED_CAST")
        val stored = map["workspace"] as Map<String, Any?>
        assertEquals(listOf("benevoles@x.org", "news@x.org"), stored["pendingGroups"])
        assertEquals(true, stored["pendingPhoto"])
        assertEquals(p, personFromMap(p.id, map))
    }

    @Test
    fun anOlderCardHasNothingLeftToDo() {
        val old = personFromMap("a", base(mapOf("workspace" to mapOf("state" to "MAIL_SENT", "email" to "a@x.org", "at" to 1L, "mailAt" to 2L))))!!
        assertEquals(WorkspaceAccount(WorkspaceState.MAIL_SENT, "a@x.org", 1L, 2L), old.workspace)
        assertTrue(old.workspace.pendingGroups.isEmpty())
        assertFalse(old.workspace.pendingPhoto)
    }

    @Test
    fun aDamagedListOfGroupsIsReadLeniently() {
        val raw = mapOf(
            "state" to "CREATED", "email" to "a@x.org",
            "pendingGroups" to listOf(" A@x.org ", 5L, "", "a@x.org", "b@x.org", "x".repeat(300)),
            "pendingPhoto" to "yes",
        )
        val ws = personFromMap("a", base(mapOf("workspace" to raw)))!!.workspace
        assertEquals(listOf("A@x.org", "b@x.org"), ws.pendingGroups)
        assertFalse(ws.pendingPhoto)
        val many = personFromMap("a", base(mapOf("workspace" to raw + ("pendingGroups" to (1..80).map { "g$it@x.org" }))))!!.workspace
        assertEquals(WORKSPACE_PENDING_GROUPS, many.pendingGroups.size)
    }
}
