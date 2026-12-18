package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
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
        assertEquals(77L, m["lastModified"])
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
}
