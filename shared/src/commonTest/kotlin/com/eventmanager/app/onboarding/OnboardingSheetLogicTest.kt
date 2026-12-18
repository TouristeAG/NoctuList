package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingSheetLogicTest {
    private fun field(id: String, primary: Boolean, active: Boolean = true, target: OnboardingTarget = OnboardingTarget.CUSTOM) =
        OnboardingField(id, "Label $id", target, primary, active, "")

    private fun person(
        values: Map<String, String> = emptyMap(),
        source: OnboardingSource = OnboardingSource(OnboardingSourceKind.MANUAL),
        id: String = "p1",
        status: OnboardingStatus = OnboardingStatus.ACTIVE,
        archivedAt: Long = 0L,
    ) = OnboardingPerson(
        id, status, "c_new", 0.0, true, 0L, archivedAt, 0L,
        source, values, emptySet(), emptyMap(), "",
    )

    @Test
    fun inactiveFieldsAreNotShown() {
        val fields = listOf(field("a", primary = true), field("b", primary = true, active = false), field("c", primary = false, active = false))
        val content = sheetContent(person(mapOf("a" to "1", "b" to "2", "c" to "3")), fields)
        assertEquals(listOf("a"), content.primary.map { it.field.id })
        assertEquals(emptyList(), content.secondary)
    }

    @Test
    fun primaryAndSecondaryKeepTheConfiguredOrder() {
        val fields = listOf(
            field("s1", primary = false),
            field("p1", primary = true),
            field("s2", primary = false),
            field("p2", primary = true),
        )
        val values = mapOf("s1" to "x", "p1" to "y", "s2" to "z", "p2" to "w")
        val content = sheetContent(person(values), fields)
        assertEquals(listOf("p1", "p2"), content.primary.map { it.field.id })
        assertEquals(listOf("y", "w"), content.primary.map { it.value })
        assertEquals(listOf("s1", "s2"), content.secondary.map { it.field.id })
        assertEquals(listOf("x", "z"), content.secondary.map { it.value })
    }

    @Test
    fun anEmptyPrimaryValueStaysAnEmptySecondaryOneGoes() {
        val fields = listOf(field("p", primary = true), field("s", primary = false), field("t", primary = false))
        val content = sheetContent(person(mapOf("s" to "  ", "t" to "kept")), fields)
        assertEquals(listOf(SheetField(fields[0], "")), content.primary)
        assertEquals(listOf("t"), content.secondary.map { it.field.id })
    }

    @Test
    fun aManualPersonHasNoReceivedDate() {
        assertNull(receivedAt(person(source = OnboardingSource(OnboardingSourceKind.MANUAL, receivedAt = 1_765_000_000_000L))))
    }

    @Test
    fun anImportedPersonReturnsTheSourceDate() {
        val imported = person(source = OnboardingSource(OnboardingSourceKind.GOOGLE_FORMS, "r1", 1_765_000_000_000L))
        assertEquals(1_765_000_000_000L, receivedAt(imported))
    }

    @Test
    fun aRemoteNoteShowsOnlyWhenNothingWasTyped() {
        // Nothing typed since the last save: the other device's text shows.
        assertEquals("theirs", noteFromRemote(local = "mine", saved = "mine", remote = "theirs"))
        // Typing in progress: the local text stays.
        assertNull(noteFromRemote(local = "mine and more", saved = "mine", remote = "theirs"))
        // The echo of our own save, trimmed by the service: the local text, trailing space included, stays.
        assertNull(noteFromRemote(local = "word ", saved = "word ", remote = "word"))
        assertNull(noteFromRemote(local = "same", saved = "same", remote = "same"))
    }

    @Test
    fun aNoteIsSavedOnlyWhenItsCleanTextChanged() {
        assertFalse(noteNeedsSave(local = "note ", saved = "note"))
        assertFalse(noteNeedsSave(local = "note", saved = "note"))
        assertTrue(noteNeedsSave(local = "note 2", saved = "note"))
        assertTrue(noteNeedsSave(local = "", saved = "note"))
    }

    @Test
    fun archivesAreTheMostRecentFirstAndSearchLikeTheBoard() {
        val fields = listOf(
            field("f_first", primary = true, target = OnboardingTarget.FIRST_NAME),
            field("f_email", primary = true, target = OnboardingTarget.EMAIL),
        )
        val old = person(mapOf("f_first" to "Léa", "f_email" to "lea@x.ch"), id = "old", status = OnboardingStatus.ARCHIVED, archivedAt = 10L)
        val recent = person(mapOf("f_first" to "Marc", "f_email" to "marc@y.ch"), id = "recent", status = OnboardingStatus.ARCHIVED, archivedAt = 20L)
        val active = person(mapOf("f_first" to "Lena"), id = "active")
        val all = listOf(old, active, recent)
        assertEquals(listOf("recent", "old"), archivedPeople(all, fields, "").map { it.id })
        assertEquals(listOf("old"), archivedPeople(all, fields, "lea").map { it.id })
        assertEquals(listOf("recent"), archivedPeople(all, fields, "Y.CH").map { it.id })
    }

    @Test
    fun activeFieldsWithoutAValueCanBeFilled() {
        val fields = listOf(
            field("p", primary = true),
            field("s1", primary = false),
            field("s2", primary = false),
            field("s3", primary = false, active = false),
            field("s4", primary = false),
        )
        val content = sheetContent(person(mapOf("s1" to "x", "s2" to "  ")), fields)
        // A starred field without a value already shows in the first block, ready to fill.
        assertEquals(listOf("s2", "s4"), content.toFill.map { it.id })
        assertEquals(listOf("s1"), content.secondary.map { it.field.id })
    }

    @Test
    fun nothingToFillWhenEveryActiveFieldHasAValue() {
        val fields = listOf(field("p", primary = true), field("s", primary = false))
        assertEquals(emptyList(), sheetContent(person(mapOf("p" to "1", "s" to "2")), fields).toFill)
    }

    @Test
    fun theOtherAnswersBlockShowsForValuesOrForFieldsToFill() {
        val fields = listOf(field("p", primary = true), field("s", primary = false))
        val empty = sheetContent(person(), fields)
        assertTrue(showOtherAnswers(empty, editable = true))
        assertFalse(showOtherAnswers(empty, editable = false))
        val filled = sheetContent(person(mapOf("s" to "2")), fields)
        assertTrue(showOtherAnswers(filled, editable = false))
        val none = sheetContent(person(mapOf("p" to "1")), listOf(field("p", primary = true)))
        assertFalse(showOtherAnswers(none, editable = true))
    }

    @Test
    fun anEmptyNewAnswerWritesNothing() {
        assertFalse(answerNeedsSave(value = "  ", original = ""))
        assertTrue(answerNeedsSave(value = "Lundi", original = ""))
        assertFalse(answerNeedsSave(value = " Lundi ", original = "Lundi"))
        // Clearing a value that was there is a correction, and is saved.
        assertTrue(answerNeedsSave(value = "", original = "Lundi"))
    }

    @Test
    fun shortValuesGoTwoByTwoAndContactsStayFullWidth() {
        val items = listOf(
            SheetField(field("first", true, target = OnboardingTarget.FIRST_NAME), "Léa"),
            SheetField(field("last", true, target = OnboardingTarget.LAST_NAME), "Martin"),
            SheetField(field("mail", true, target = OnboardingTarget.EMAIL), "a@b.ch"),
            SheetField(field("tel", true, target = OnboardingTarget.PHONE), "079"),
            SheetField(field("age", true, target = OnboardingTarget.AGE), "24"),
            SheetField(field("pref", true), "WhatsApp"),
            SheetField(field("cat", true), "Bénévole"),
        )
        val rows = sheetKeyRows(items, editingId = null).map { row -> row.map { it.field.id } }
        assertEquals(listOf(listOf("first", "last"), listOf("mail"), listOf("tel"), listOf("age", "pref"), listOf("cat")), rows)
    }

    @Test
    fun theValueBeingEditedTakesTheWholeWidth() {
        val items = listOf(
            SheetField(field("a", true), "1"),
            SheetField(field("b", true), "2"),
            SheetField(field("c", true), "3"),
        )
        assertEquals(
            listOf(listOf("a"), listOf("b", "c")),
            sheetKeyRows(items, editingId = "a").map { row -> row.map { it.field.id } },
        )
        assertEquals(
            listOf(listOf("a"), listOf("b"), listOf("c")),
            sheetKeyRows(items, editingId = "b").map { row -> row.map { it.field.id } },
        )
    }
}
