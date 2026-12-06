package com.eventmanager.app.photobooth

/**
 * Milliseconds elapsed since the first reading, counting time the device spent asleep. Between two readings the
 * elapsed time is the larger of the monotonic delta and the wall-clock delta: the monotonic clock stops in deep
 * sleep, the wall clock does not. A wall clock moved backward adds nothing; one moved forward may add too much,
 * which can only end a session early. Thread-safe.
 */
class SleepAwareClock(
    private val monotonic: () -> Long = { System.nanoTime() / 1_000_000 },
    private val wall: () -> Long = { System.currentTimeMillis() },
) {
    private var lastMonotonic = monotonic()
    private var lastWall = wall()
    private var elapsed = 0L

    @Synchronized fun now(): Long {
        val m = monotonic()
        val w = wall()
        elapsed += maxOf((m - lastMonotonic).coerceAtLeast(0), (w - lastWall).coerceAtLeast(0))
        lastMonotonic = m
        lastWall = w
        return elapsed
    }
}
