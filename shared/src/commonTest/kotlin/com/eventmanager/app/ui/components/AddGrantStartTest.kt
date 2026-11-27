package com.eventmanager.app.ui.components

import com.eventmanager.app.portal.GuestListDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddGrantStartTest {
    private val dec5 = GuestListDays.start("20261205")!!

    @Test
    fun unlimitedStartsAtStartOfTodayWhateverWasPicked() {
        val now = dec5 + 15 * 3_600_000L
        assertEquals(dec5, addGrantStart(unlimited = true, picked = null, now = now))
        assertEquals(dec5, addGrantStart(unlimited = true, picked = GuestListDays.start("20270110"), now = now))
    }

    @Test
    fun datedGrantNeedsThePickedDate() {
        assertNull(addGrantStart(unlimited = false, picked = null, now = dec5))
        assertEquals(123L, addGrantStart(unlimited = false, picked = 123L, now = dec5))
    }
}
