package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingImportLogicTest {
    private fun f(id: String, key: String, active: Boolean = true) =
        OnboardingField(id, id, OnboardingTarget.CUSTOM, false, active, key)

    @Test
    fun answersGoToTheirField() {
        val out = answersToFields(listOf("k1" to "Léa", "k2" to "Martin"), listOf(f("a", "k1"), f("b", "k2")))
        assertEquals(mapOf("a" to "Léa", "b" to "Martin"), out)
    }

    @Test
    fun anInactiveFieldReceivesNothing() {
        assertEquals(emptyMap(), answersToFields(listOf("k1" to "Léa"), listOf(f("a", "k1", active = false))))
    }

    @Test
    fun anUnknownQuestionIsKeptUnderItsQuestionId() {
        val out = answersToFields(listOf("k9" to "Bar"), listOf(f("a", "k1")))
        assertEquals(mapOf(questionFieldId("k9") to "Bar"), out)
    }

    @Test
    fun valuesAreTrimmedCappedAndBlankOnesDropped() {
        val fields = listOf(f("a", "k1"), f("b", "k2"), f("c", "k3"))
        val out = answersToFields(listOf("k1" to " a ", "k2" to "x".repeat(3000), "k3" to "  "), fields)
        assertEquals("a", out["a"])
        assertEquals(2000, out["b"]!!.length)
        assertFalse("c" in out)
    }

    @Test
    fun twoAnswersToOneQuestionAreJoined() {
        val out = answersToFields(listOf("k1" to "Bar", "k1" to "Accueil"), listOf(f("a", "k1")))
        assertEquals("Bar, Accueil", out["a"])
    }

    @Test
    fun noMoreThanSixtyValues() {
        val answers = (1..80).map { "k$it" to "v$it" }
        val out = answersToFields(answers, emptyList())
        assertEquals(60, out.size)
        assertEquals(questionFieldId("k1"), out.keys.first())
        assertTrue(questionFieldId("k61") !in out)
    }

    @Test
    fun theCsvMappingWinsOverSourceKeys() {
        val out = answersToFields(listOf("col" to "x"), listOf(f("a", "col"), f("b", "")), mapOf("col" to "b"))
        assertEquals(mapOf("b" to "x"), out)
    }

    @Test
    fun aNewCardIsUnseenInArrivalWithItsSource() {
        val batch = ImportBatch(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "T", emptyList(), emptyList(), "")
        val p = importedPerson(batch, RawResponse("r1", 0L, listOf("k1" to "Léa")), listOf(f("a", "k1")), "c_new", -5.0, 777L)
        assertEquals(responseDocId(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "r1"), p.id)
        assertEquals(OnboardingStatus.ACTIVE, p.status)
        assertEquals("c_new", p.columnId)
        assertFalse(p.seen)
        assertEquals(777L, p.createdAt)
        assertEquals(777L, p.lastModified)
        assertEquals(0L, p.archivedAt)
        assertEquals(OnboardingSource(OnboardingSourceKind.GOOGLE_FORMS, "r1", 777L), p.source)
        assertEquals(mapOf("a" to "Léa"), p.fields)
        assertTrue(p.edited.isEmpty() && p.checks.isEmpty() && p.note.isEmpty())
    }

    @Test
    fun newCardsGoOnTop() {
        assertEquals(-1000.0, importOrder(1_000_000, 0, null))
        assertEquals(-1000.002, importOrder(1_000_000, 2, null))
        assertEquals(-5001.0, importOrder(1_000_000, 0, -5000.0))
    }

    @Test
    fun aByteOrderMarkIsTrimmedFromAnswers() {
        assertEquals(mapOf("a" to "Léa"), answersToFields(listOf("k1" to "\uFEFFLéa"), listOf(f("a", "k1"))))
    }
}
