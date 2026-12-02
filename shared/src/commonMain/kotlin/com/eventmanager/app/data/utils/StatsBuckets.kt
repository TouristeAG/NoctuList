package com.eventmanager.app.data.utils

import java.util.Calendar
import java.util.TimeZone

/** One point of a dashboard graph: every event in [start, end) belongs to it. */
data class StatsBucket(
    val start: Long,
    val end: Long,
) {
    operator fun contains(timestamp: Long): Boolean = timestamp in start until end

    /**
     * Moment at which a state (ranks, active volunteers...) is read for this bucket: the end of
     * the bucket, or [now] for the bucket still running.
     */
    fun sampleTime(now: Long): Long = minOf(now, end - 1L)
}

/**
 * Buckets of whole venue days (a venue day starts at midnight plus the date change offset), so a
 * graph does not depend on the time of day it is opened at. The last bucket always holds today.
 */
object StatsBuckets {
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val MAX_BUCKETS = 10_000

    private val zone: TimeZone = TimeZone.getTimeZone("Europe/Zurich")

    /** Start of the venue day [timestamp] falls in. */
    fun venueDayStart(timestamp: Long, offsetHours: Int): Long =
        shifted(venueDayMidnight(timestamp, offsetHours), days = 0, offsetHours = offsetHours)

    /** Midnight of the calendar date that names the venue day [timestamp] falls in. */
    private fun venueDayMidnight(timestamp: Long, offsetHours: Int): Calendar {
        val midnight = Calendar.getInstance(zone).apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (day in intArrayOf(0, -1, 1, -2, 2)) {
            val start = shifted(midnight, days = day, offsetHours = offsetHours)
            val end = shifted(midnight, days = day + 1, offsetHours = offsetHours)
            if (timestamp in start until end) {
                return (midnight.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, day) }
            }
        }
        return midnight
    }

    /**
     * Buckets of [aggregationMs] (rounded to whole days) that end with the venue day of [endTime]
     * and reach back far enough to include [startTime].
     */
    fun build(
        startTime: Long,
        endTime: Long,
        aggregationMs: Long,
        offsetHours: Int = 0,
    ): List<StatsBucket> {
        if (aggregationMs <= 0L || endTime < startTime) return emptyList()
        val daysPerBucket = (aggregationMs / DAY_MS).toInt().coerceAtLeast(1)
        val todayMidnight = venueDayMidnight(endTime, offsetHours)
        val buckets = ArrayList<StatsBucket>()
        var endDay = 1
        while (buckets.size < MAX_BUCKETS) {
            val bucketEnd = shifted(todayMidnight, days = endDay, offsetHours = offsetHours)
            val bucketStart = shifted(todayMidnight, days = endDay - daysPerBucket, offsetHours = offsetHours)
            buckets.add(StatsBucket(bucketStart, bucketEnd))
            if (bucketStart <= startTime) break
            endDay -= daysPerBucket
        }
        buckets.reverse()
        return buckets
    }

    private fun shifted(midnight: Calendar, days: Int, offsetHours: Int): Long {
        val calendar = midnight.clone() as Calendar
        calendar.add(Calendar.DAY_OF_MONTH, days)
        calendar.add(Calendar.HOUR_OF_DAY, offsetHours)
        return calendar.timeInMillis
    }
}
