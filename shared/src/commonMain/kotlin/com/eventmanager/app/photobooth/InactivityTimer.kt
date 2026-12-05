package com.eventmanager.app.photobooth

/** Counts down from the last touch; time spent paused does not count. Thread-safe. */
class InactivityTimer(
    private val now: () -> Long,
    val timeoutMs: Long = 180_000,
    val warningMs: Long = 60_000,
) {
    private var lastTouch = now()
    private var pausedAt: Long? = null

    @Synchronized fun touch() {
        lastTouch = now()
        if (pausedAt != null) pausedAt = lastTouch
    }

    @Synchronized fun pause() {
        if (pausedAt == null) pausedAt = now()
    }

    @Synchronized fun resume() {
        val p = pausedAt ?: return
        lastTouch += now() - p
        pausedAt = null
    }

    @Synchronized fun remainingMs(): Long = timeoutMs - ((pausedAt ?: now()) - lastTouch)

    @Synchronized fun warningSecondsLeft(): Int? {
        if (pausedAt != null) return null
        val left = remainingMs()
        if (left <= 0 || left > warningMs) return null
        return ((left + 999) / 1000).toInt()
    }

    @Synchronized fun expired(): Boolean = pausedAt == null && remainingMs() <= 0
}
