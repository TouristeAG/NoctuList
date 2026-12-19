package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class OnboardingSettingsLogicTest {
    private fun board(columns: Int = 3, checks: Int = 2) = OnboardingBoard(
        columns = (1..columns).map { OnboardingColumn("c$it", "Column $it") },
        arrivalColumnId = "c1",
        checks = (1..checks).map { OnboardingCheck("k$it", "Check $it") },
    )

    private fun field(id: String, target: OnboardingTarget = OnboardingTarget.CUSTOM) =
        OnboardingField(id, "Label $id", target, primary = true, active = true, sourceKey = "q_$id")

    @Test
    fun movingKeepsEveryItem() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), moveItem(list, 0, 2))
        assertEquals(listOf("a", "d", "b", "c"), moveItem(list, 3, 1))
        assertEquals(list, moveItem(list, 1, 1))
        assertEquals(list, moveItem(list, -1, 2))
        assertEquals(list, moveItem(list, 0, 4))
        assertEquals(list.sorted(), moveItem(list, 2, 0).sorted())
    }

    @Test
    fun aThirteenthColumnIsRefused() {
        val full = board(columns = OnboardingLimits.COLUMNS)
        assertNull(addColumn(full, "Extra", "c_x"))
        val added = assertNotNull(addColumn(board(columns = 11), "Extra", "c_x"))
        assertEquals(OnboardingColumn("c_x", "Extra"), added.columns.last())
        assertEquals(OnboardingLimits.COLUMNS, added.columns.size)
    }

    @Test
    fun aNinthCheckIsRefused() {
        assertNull(addCheck(board(checks = OnboardingLimits.CHECKS), "Extra", "k_x"))
        val added = assertNotNull(addCheck(board(checks = 7), "Extra", "k_x"))
        assertEquals(OnboardingCheck("k_x", "Extra"), added.checks.last())
    }

    @Test
    fun aBlankNameIsRefused() {
        assertNull(addColumn(board(), "   ", "c_x"))
        assertNull(addCheck(board(), "", "k_x"))
        assertNull(addManualField(listOf(field("a")), " \t ", "f_x"))
        val long = "x".repeat(60)
        val added = assertNotNull(addColumn(board(), "  $long  ", "c_x"))
        assertEquals(ONBOARDING_NAME_MAX, added.columns.last().name.length)
    }

    @Test
    fun removingACheckLeavesTheOthers() {
        val removed = removeCheck(board(checks = 3), "k2")
        assertEquals(listOf("k1", "k3"), removed.checks.map { it.id })
        assertEquals(board(checks = 3).columns, removed.columns)
        assertEquals(removed, removeCheck(removed, "k_unknown"))
    }

    @Test
    fun aManualFieldIsCustomActiveAndSecondary() {
        val fields = assertNotNull(addManualField(listOf(field("a")), "  T-shirt ", "f_x"))
        assertEquals(2, fields.size)
        assertEquals(OnboardingField("f_x", "T-shirt", OnboardingTarget.CUSTOM, primary = false, active = true, sourceKey = ""), fields.last())
    }

    @Test
    fun aSixtyFirstFieldIsRefused() {
        val full = (1..OnboardingLimits.FIELDS).map { field("f$it") }
        assertNull(addManualField(full, "Extra", "f_x"))
        assertEquals(OnboardingLimits.FIELDS, assertNotNull(addManualField(full.dropLast(1), "Extra", "f_x")).size)
    }

    @Test
    fun aBuiltInTargetStaysUnique() {
        val fields = listOf(field("a", OnboardingTarget.EMAIL), field("b"), field("c", OnboardingTarget.PHONE))
        val moved = setTarget(fields, "b", OnboardingTarget.EMAIL)
        assertEquals(
            listOf(OnboardingTarget.CUSTOM, OnboardingTarget.EMAIL, OnboardingTarget.PHONE),
            moved.map { it.target },
        )
        // Several free fields are fine.
        val custom = setTarget(moved, "c", OnboardingTarget.CUSTOM)
        assertEquals(
            listOf(OnboardingTarget.CUSTOM, OnboardingTarget.EMAIL, OnboardingTarget.CUSTOM),
            custom.map { it.target },
        )
        assertEquals(fields, setTarget(fields, "unknown", OnboardingTarget.EMAIL))
    }

    @Test
    fun aRenameIsCleanedAndABlankOneRefused() {
        val renamed = assertNotNull(renameColumn(board(), "c2", "  Done "))
        assertEquals("Done", renamed.columns[1].name)
        assertNull(renameColumn(board(), "c2", "  "))
        val fields = assertNotNull(renameField(listOf(field("a"), field("b")), "b", " New "))
        assertEquals(listOf("Label a", "New"), fields.map { it.label })
        assertNull(renameField(listOf(field("a")), "a", ""))
    }

    @Test
    fun anOversizePasteIsCutToTheLimit() {
        assertEquals("abc", capInput("abcdef", 3))
        assertEquals("abc", capInput("abc", 3))
        // Never half an emoji.
        assertEquals("ab", capInput("ab\uD83D\uDE00", 3))
    }

    @Test
    fun aDisplayedLabelKeepsItsPunctuationWithTheWordBefore() {
        val nbsp = '\u00A0'
        assertEquals("Combien de temps peux-tu donner${nbsp}?", displayLabel("Combien de temps peux-tu donner ?"))
        assertEquals("Attention${nbsp}! Note${nbsp}: oui${nbsp}; non", displayLabel("Attention ! Note : oui ; non"))
        assertEquals("Le «${nbsp}Bar${nbsp}»", displayLabel("Le « Bar »"))
        // Several spaces become one non-breaking space.
        assertEquals("Quoi${nbsp}?", displayLabel("Quoi   ?"))
    }

    @Test
    fun aDisplayedLabelLeavesEverythingElseAlone() {
        assertEquals("What is your name?", displayLabel("What is your name?"))
        assertEquals("E-mail", displayLabel("E-mail"))
        assertEquals("", displayLabel(""))
        assertEquals("a ? b", displayLabel("a ? b").replace('\u00A0', ' '))
        assertEquals("?", displayLabel("?"))
    }
}
