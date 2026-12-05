package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InactivityTimerTest {
    private var clock = 0L
    private val timer = InactivityTimer({ clock })
    @Test fun expiresAfterThreeMinutes() { clock = 179_999; assertFalse(timer.expired()); clock = 180_000; assertTrue(timer.expired()) }
    @Test fun touchRestarts() { clock = 170_000; timer.touch(); clock = 340_000; assertFalse(timer.expired()); assertEquals(10_000, timer.remainingMs()) }
    @Test fun warningOnlyInTheLastMinute() {
        clock = 119_000; assertNull(timer.warningSecondsLeft())
        clock = 120_000; assertEquals(60, timer.warningSecondsLeft())
        clock = 179_001; assertEquals(1, timer.warningSecondsLeft())
    }
    @Test fun pausedTimeDoesNotCount() {
        clock = 100_000; timer.pause(); clock = 500_000; assertFalse(timer.expired()); assertNull(timer.warningSecondsLeft())
        timer.resume(); assertEquals(80_000, timer.remainingMs())
    }
}
