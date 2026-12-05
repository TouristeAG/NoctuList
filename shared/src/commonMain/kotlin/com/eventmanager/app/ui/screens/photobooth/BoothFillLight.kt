package com.eventmanager.app.ui.screens.photobooth

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Time the white screen is on before the frame is grabbed, so the camera sees faces lit by it.
 * To be tuned on the real tablet (screen response and camera exposure).
 */
const val FILL_LIGHT_LEAD_MS = 150L

/** Fade of the white screen once the frame is taken. */
const val FILL_LIGHT_FADE_MS = 400L

/**
 * The white screen that is both the flash and the fill light. It is fully white from the moment a capture starts,
 * through [FILL_LIGHT_LEAD_MS] and for as long as the camera takes, then fades over [FILL_LIGHT_FADE_MS]. It goes
 * dark whatever happens to the capture: a failure or a cancellation also starts the fade.
 */
class BoothFillLight(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val lock = Any()
    private var captures = 0
    private var releasedAt: Long? = null
    private val _isOn = MutableStateFlow(false)

    /** True while a capture is under way: the screen is fully white. */
    val isOn: StateFlow<Boolean> = _isOn

    /** Turns the screen white, waits [leadMs], runs [capture] and lets the screen fade when it ends, however it ends. */
    suspend fun <T> during(leadMs: Long = FILL_LIGHT_LEAD_MS, capture: suspend () -> T): T {
        synchronized(lock) {
            captures++
            _isOn.value = true
        }
        try {
            if (leadMs > 0) pause(leadMs)
            return capture()
        } finally {
            synchronized(lock) {
                captures--
                if (captures == 0) {
                    releasedAt = clock()
                    _isOn.value = false
                }
            }
        }
    }

    /** Opacity of the white layer at [now] (same clock as the constructor's): 1 while capturing, then a linear fade. */
    fun alpha(now: Long): Float = synchronized(lock) {
        if (captures > 0) return 1f
        val released = releasedAt ?: return 0f
        val t = (now - released).toFloat() / FILL_LIGHT_FADE_MS
        (1f - t).coerceIn(0f, 1f)
    }

    fun now(): Long = clock()
}
