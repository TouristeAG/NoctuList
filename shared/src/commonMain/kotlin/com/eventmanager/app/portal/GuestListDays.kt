package com.eventmanager.app.portal

import com.eventmanager.app.data.utils.DateTimeUtils
import java.util.Calendar

/** Day keys (`yyyymmdd`, Geneva calendar day) used by guest list grants and their day pages. */
object GuestListDays {
    private fun calendar(millis: Long): Calendar =
        Calendar.getInstance(DateTimeUtils.GENEVA_TIMEZONE).apply { timeInMillis = millis }

    fun key(millis: Long): String {
        val c = calendar(millis)
        return "%04d%02d%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** Geneva midnight of [key], or null when [key] is not a valid `yyyymmdd`. */
    fun start(key: String): Long? {
        if (key.length != 8 || !key.all { it in '0'..'9' }) return null
        val year = key.substring(0, 4).toInt()
        val month = key.substring(4, 6).toInt()
        val day = key.substring(6, 8).toInt()
        val c = Calendar.getInstance(DateTimeUtils.GENEVA_TIMEZONE).apply {
            isLenient = false
            clear()
        }
        return runCatching {
            c.set(year, month - 1, day, 0, 0, 0)
            c.timeInMillis
        }.getOrNull()
    }

    fun plusDays(key: String, n: Int): String {
        val c = calendar(start(key) ?: return key)
        c.add(Calendar.DAY_OF_MONTH, n)
        return key(c.timeInMillis)
    }

    /** A day stays visible until the synced day-change offset of the following day. */
    fun isVisible(key: String, now: Long, offsetHours: Int): Boolean {
        val start = start(key) ?: return false
        return now < TemporaryGuestPortalProjectionBuilder.visibleUntil(start, offsetHours)
    }

    /** The earliest key still visible: yesterday's before the offset hour, else today's. */
    fun todayKey(now: Long, offsetHours: Int): String {
        val today = key(now)
        val yesterday = plusDays(today, -1)
        return if (isVisible(yesterday, now, offsetHours)) yesterday else today
    }
}
