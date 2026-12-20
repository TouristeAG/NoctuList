package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingBoardLogicTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveau", "Contacté", "En cours", "Comptes", "Fini"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom", lastName = "Nom", email = "E-mail", phone = "Téléphone",
    )
    private val fields = defaultFields(names)

    private fun person(
        id: String,
        column: String = "c_new",
        order: Double = 0.0,
        created: Long = 0L,
        status: OnboardingStatus = OnboardingStatus.ACTIVE,
        seen: Boolean = true,
        values: Map<String, String> = emptyMap(),
    ) = OnboardingPerson(
        id, status, column, order, seen, created, 0L, 0L,
        OnboardingSource(OnboardingSourceKind.MANUAL), values, emptySet(), emptyMap(), "",
    )

    @Test
    fun defaultsUseTheFixedIds() {
        val board = defaultBoard(names)
        assertEquals(listOf("c_new", "c_contacted", "c_progress", "c_accounts", "c_done"), board.columns.map { it.id })
        assertEquals("c_new", board.arrivalColumnId)
        assertEquals(listOf("k_visit", "k_training"), board.checks.map { it.id })
        assertEquals(listOf("f_first", "f_last", "f_email", "f_phone"), fields.map { it.id })
        assertEquals(
            listOf(OnboardingTarget.FIRST_NAME, OnboardingTarget.LAST_NAME, OnboardingTarget.EMAIL, OnboardingTarget.PHONE),
            fields.map { it.target },
        )
        assertTrue(fields.all { it.primary && it.active && it.sourceKey == "" })
    }

    @Test
    fun theNameComesFromFirstAndLastThenFullThenEmail() {
        assertEquals("Léa Martin", displayName(person("a", values = mapOf("f_first" to "Léa", "f_last" to "Martin")), fields))
        val withFull = fields + OnboardingField("f_full", "Full", OnboardingTarget.FULL_NAME, false, true, "")
        assertEquals("Léa Martin", displayName(person("a", values = mapOf("f_full" to "Léa Martin")), withFull))
        assertEquals("a@b.ch", displayName(person("a", values = mapOf("f_email" to "a@b.ch")), fields))
        assertEquals("", displayName(person("a"), fields))
        val inactive = fields.map { if (it.id == "f_first") it.copy(active = false) else it }
        assertEquals("Martin", displayName(person("a", values = mapOf("f_first" to "Léa", "f_last" to "Martin")), inactive))
    }

    @Test
    fun initialsTakeTwoLetters() {
        assertEquals("LM", initials("Léa Martin"))
        assertEquals("L", initials("léa"))
        assertEquals("?", initials(""))
    }

    @Test
    fun cardsAreGroupedSortedAndFiltered() {
        val board = defaultBoard(names)
        val people = listOf(
            person("b", order = 2.0, values = mapOf("f_first" to "Zoé", "f_last" to "Martin")),
            person("a", order = 1.0, values = mapOf("f_first" to "Léa", "f_last" to "Martin")),
            person("t1", column = "c_done", order = 1.0, created = 1L, values = mapOf("f_first" to "Tie")),
            person("t2", column = "c_done", order = 1.0, created = 9L, values = mapOf("f_first" to "Tie2")),
            person("x", status = OnboardingStatus.ARCHIVED),
        )
        val cols = boardColumns(board, people, fields, "")
        assertEquals(5, cols.size)
        assertEquals(listOf("a", "b"), cols[0].cards.map { it.id })
        assertEquals(listOf("t2", "t1"), cols[4].cards.map { it.id })
        assertTrue(cols[1].cards.isEmpty())

        val hit = boardColumns(board, people, fields, "MART")
        assertEquals(listOf("a", "b"), hit[0].cards.map { it.id })
        assertEquals(5, hit.size)
        val accent = boardColumns(board, people, fields, "lea")
        assertEquals(listOf("a"), accent[0].cards.map { it.id })
        val mail = boardColumns(board, listOf(person("m", values = mapOf("f_email" to "zed@x.ch"))), fields, "ZED")
        assertEquals(listOf("m"), mail[0].cards.map { it.id })
    }

    @Test
    fun aCardOfAnUnknownColumnLandsInArrival() {
        val board = defaultBoard(names)
        val cols = boardColumns(board, listOf(person("a", column = "deleted")), fields, "")
        assertEquals(listOf("a"), cols[0].cards.map { it.id })
    }

    @Test
    fun orderBetweenNeverCollapses() {
        assertEquals(0.0, orderBetween(null, null))
        assertEquals(4.0, orderBetween(null, 5.0))
        assertEquals(6.0, orderBetween(5.0, null))
        assertEquals(1.5, orderBetween(1.0, 2.0))
        val before = 1.0
        var after = 2.0
        repeat(40) {
            val mid = orderBetween(before, after)
            assertTrue(mid > before && mid < after)
            after = mid
        }
    }

    @Test
    fun aGapUnderOneMillionthIsTooTight() {
        assertTrue(gapTooTight(1.0, 1.0000001))
        assertFalse(gapTooTight(1.0, 2.0))
        assertFalse(gapTooTight(null, 2.0))
    }

    @Test
    fun unseenCountsOnlyActiveUnseenPeople() {
        val people = listOf(
            person("a", seen = false),
            person("b", seen = true),
            person("c", seen = false, status = OnboardingStatus.ARCHIVED),
            person("d", seen = false),
        )
        assertEquals(2, unseenCount(people))
    }

    @Test
    fun theArchiveCutoffIsMonthsOfThirtyDays() {
        val now = 10_000_000_000_000L
        assertEquals(now - 12L * 30 * 86_400_000, archiveCutoff(now, 12))
        assertNull(archiveCutoff(now, 0))
        assertNull(archiveCutoff(now, -3))
    }

    @Test
    fun spreadOrdersAreStrictlyIncreasingBetweenTheNeighbours() {
        assertEquals(listOf(0.0, 1.0, 2.0), spreadOrders(null, null, 3))
        assertEquals(listOf(3.0, 4.0), spreadOrders(null, 5.0, 2))
        assertEquals(listOf(6.0, 7.0), spreadOrders(5.0, null, 2))
        assertEquals(listOf(1.25, 1.5, 1.75), spreadOrders(1.0, 2.0, 3))
        assertEquals(listOf(orderBetween(1.0, 2.0)), spreadOrders(1.0, 2.0, 1))
        assertEquals(emptyList(), spreadOrders(1.0, 2.0, 0))
        assertTrue(spreadTooTight(1.0, 1.000001, 3))
        assertFalse(spreadTooTight(1.0, 2.0, 3))
        assertFalse(spreadTooTight(null, 2.0, 1000))
        // One card: the same rule as a single move.
        assertEquals(gapTooTight(1.0, 1.0000005), spreadTooTight(1.0, 1.0000005, 1))
    }
}
