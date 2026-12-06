package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals

class SleepAwareClockTest {
    private var mono = 1_000L
    private var wall = 1_700_000_000_000L
    private val clock = SleepAwareClock(monotonic = { mono }, wall = { wall })

    @Test fun startsAtZeroAndFollowsBothClocksTogether() {
        assertEquals(0, clock.now())
        mono += 250; wall += 250
        assertEquals(250, clock.now())
    }

    @Test fun deepSleepCountsThroughTheWallClock() {
        clock.now()
        wall += 600_000
        assertEquals(600_000, clock.now())
    }

    @Test fun takesTheLargerOfTheTwoDeltas() {
        clock.now()
        mono += 400; wall += 300
        assertEquals(400, clock.now())
        mono += 100; wall += 900
        assertEquals(1_300, clock.now())
    }

    @Test fun aWallClockMovedBackwardIsIgnored() {
        clock.now()
        mono += 1_000; wall -= 3_600_000
        assertEquals(1_000, clock.now())
        mono += 500; wall += 500
        assertEquals(1_500, clock.now())
    }
}
