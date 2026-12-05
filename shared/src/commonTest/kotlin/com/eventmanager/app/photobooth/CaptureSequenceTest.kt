package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals

class CaptureSequenceTest {
    @Test fun singleShot() { assertEquals(listOf(CaptureStep(0, 1, 5)), CaptureSequence.steps(PhotoBoothMode.SINGLE, 5)) }
    @Test fun fourShotsUseTheTimerOnceThenThreeSeconds() {
        assertEquals(listOf(CaptureStep(0, 4, 10), CaptureStep(1, 4, 3), CaptureStep(2, 4, 3), CaptureStep(3, 4, 3)),
            CaptureSequence.steps(PhotoBoothMode.STRIP, 10))
        assertEquals(4, CaptureSequence.steps(PhotoBoothMode.GRID, 3).size)
    }
}
