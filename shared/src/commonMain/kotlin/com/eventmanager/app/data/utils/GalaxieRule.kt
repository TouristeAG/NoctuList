package com.eventmanager.app.data.utils

import kotlin.math.abs

/**
 * Galaxie is earned with three contributions inside a rolling 30-day window, and its bonus drink
 * is paid at most once per 30 days. Days are event-day starts (midnight plus the day-change offset).
 */
object GalaxieRule {
    const val WINDOW_DAYS = 30
    const val REQUIRED_CONTRIBUTIONS = 3

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val WINDOW_MS = WINDOW_DAYS * DAY_MS
    // Two day starts 30 calendar days apart are 30 days plus or minus one hour across a clock change.
    private const val CLOCK_CHANGE_SLACK_MS = 2L * 60L * 60L * 1000L

    /** True when [day] is [anchorDay] itself or one of the 30 days before it. */
    fun inWindow(day: Long, anchorDay: Long): Boolean =
        day <= anchorDay && anchorDay - day <= WINDOW_MS + CLOCK_CHANGE_SLACK_MS

    /** True when two bonus days are too close for both to be paid. */
    fun withinWindowOfEachOther(dayA: Long, dayB: Long): Boolean =
        abs(dayA - dayB) <= WINDOW_MS + CLOCK_CHANGE_SLACK_MS

    /** A contribution made on [day] counts until this instant: the end of the 30th day after it. */
    fun countsUntil(day: Long): Long = day + WINDOW_MS + DAY_MS
}
