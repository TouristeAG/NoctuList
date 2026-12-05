package com.eventmanager.app.photobooth.camera

import java.awt.Dimension
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopPhotoResolutionTest {
    private fun d(w: Int, h: Int) = Dimension(w, h)

    @Test fun takesTheLargestUpToFullHd() {
        assertEquals(d(1920, 1080), choosePhotoResolution(listOf(d(640, 480), d(1280, 720), d(1920, 1080), d(3840, 2160))))
        assertEquals(d(1280, 960), choosePhotoResolution(listOf(d(640, 480), d(1280, 960), d(1280, 720))))
    }

    @Test fun fallsBackTo720pWhenNothingIsAdvertised() {
        assertEquals(d(1280, 720), choosePhotoResolution(emptyList()))
    }

    @Test fun keepsASmallCameraAsItIs() {
        assertEquals(d(320, 240), choosePhotoResolution(listOf(d(320, 240), d(176, 144))))
    }

    @Test fun linuxTakesTheLargestAdvertisedModeUpTo720p() {
        assertEquals(d(1280, 720), choosePhotoResolution(listOf(d(640, 480), d(1280, 720), d(1920, 1080)), "Linux"))
        assertEquals(d(800, 600), choosePhotoResolution(listOf(d(640, 480), d(800, 600)), "linux"))
    }

    @Test fun linuxFallsBackTo480pWhenNothingQualifies() {
        assertEquals(d(640, 480), choosePhotoResolution(listOf(d(1920, 1080)), "Linux"))
        assertEquals(d(640, 480), choosePhotoResolution(emptyList(), "Linux"))
    }
}
