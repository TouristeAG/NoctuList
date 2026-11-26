package com.eventmanager.app.portal

import com.eventmanager.app.data.utils.DateTimeUtils
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GuestListDaysTest {
    private fun geneva(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        DateTimeUtils.createGenevaCalendar(y, m - 1, d, h, min).timeInMillis

    @Test
    fun dayKeyUsesGenevaCalendarDay() {
        assertEquals("20260330", GuestListDays.key(geneva(2026, 3, 30, 0, 30)))
        assertEquals("20261205", GuestListDays.key(geneva(2026, 12, 5, 23, 59)))
        assertEquals(geneva(2026, 12, 5), GuestListDays.start("20261205"))
        assertNull(GuestListDays.start("2026-12-05"))
    }

    @Test
    fun plusDaysCrossesMonthAndDst() {
        assertEquals("20270102", GuestListDays.plusDays("20261230", 3))
        assertEquals("20260330", GuestListDays.plusDays("20260328", 2))
    }

    @Test
    fun todayKeyHonoursOffset() {
        assertEquals("20261205", GuestListDays.todayKey(geneva(2026, 12, 6, 5, 0), 6))
        assertEquals("20261206", GuestListDays.todayKey(geneva(2026, 12, 6, 7, 0), 6))
    }
}
