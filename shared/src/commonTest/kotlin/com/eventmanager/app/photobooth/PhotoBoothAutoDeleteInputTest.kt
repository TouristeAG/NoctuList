package com.eventmanager.app.photobooth

import com.eventmanager.app.ui.screens.photobooth.admin.AutoDeleteInput
import com.eventmanager.app.ui.screens.photobooth.admin.AutoDeleteInput.Action
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothAutoDeleteInputTest {
    private val stored = PhotoBoothAutoDelete(30, AutoDeleteUnit.DAYS)

    @Test
    fun theFieldTakesOnlyUpToThreeDigits() {
        listOf("", "0", "1", "999", "42").forEach { assertTrue(AutoDeleteInput.accepts(it), it) }
        listOf("1000", "1 000", "-5", "1.5", "abc", "3a", " 1").forEach { assertFalse(AutoDeleteInput.accepts(it), it) }
    }

    @Test
    fun onlyOneTo999IsAnAmount() {
        assertEquals(1, AutoDeleteInput.amountOf("1"))
        assertEquals(999, AutoDeleteInput.amountOf("999"))
        listOf("", "0", "000", "1000", "1 000", "-5", "1.5", "abc").forEach { assertNull(AutoDeleteInput.amountOf(it), it) }
    }

    @Test
    fun aValidNewAmountIsSaved() {
        assertEquals(Action.Save(PhotoBoothAutoDelete(100, AutoDeleteUnit.DAYS)), AutoDeleteInput.onCommit(stored, "100", editable = true))
    }

    @Test
    fun theSameAmountSavesNothing() {
        assertEquals(Action.None, AutoDeleteInput.onCommit(stored, "30", editable = true))
    }

    @Test
    fun anInvalidAmountPutsTheStoredOneBack() {
        listOf("", "0").forEach { assertEquals(Action.Restore, AutoDeleteInput.onCommit(stored, it, editable = true), it) }
    }

    @Test
    fun nothingIsSavedWhenOffOrNotEditable() {
        assertEquals(Action.None, AutoDeleteInput.onCommit(null, "100", editable = true))
        assertEquals(Action.None, AutoDeleteInput.onCommit(stored, "100", editable = false))
    }

    @Test
    fun switchingOffSavesOffWhateverIsTyped() {
        assertEquals(Action.Save(null), AutoDeleteInput.onSwitch(on = false))
        // After that the stored value is null: a pending amount can no longer turn it back on.
        assertEquals(Action.None, AutoDeleteInput.onCommit(null, "7", editable = true))
    }

    @Test
    fun switchingOnAsksFirstAndProposes30Days() {
        assertEquals(Action.Confirm(PhotoBoothAutoDelete(30, AutoDeleteUnit.DAYS)), AutoDeleteInput.onSwitch(on = true))
    }

    @Test
    fun aStoredValueCanBeSwitchedOffWithoutTheServer() {
        assertTrue(AutoDeleteInput.switchEnabled(stored, available = false, canEdit = true))
        assertFalse(AutoDeleteInput.ageEnabled(available = false, canEdit = true))
    }

    @Test
    fun turningOnNeedsTheServerAndEditingNeedsTheRole() {
        assertFalse(AutoDeleteInput.switchEnabled(null, available = false, canEdit = true))
        assertTrue(AutoDeleteInput.switchEnabled(null, available = true, canEdit = true))
        assertFalse(AutoDeleteInput.switchEnabled(stored, available = true, canEdit = false))
    }
}
