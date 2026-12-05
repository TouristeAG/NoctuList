package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothAppearanceTest {
    @Test fun roundTrips() {
        val all = listOf(
            PhotoBoothAppearance.Camera("leica_m3"),
            PhotoBoothAppearance.None,
            PhotoBoothAppearance.Manual(ManualLook(FilmStock.GOLD_200, 0.25f, 0.5f, PrintFrame.THIN_WHITE, DateStampStyle.ORANGE_SEGMENTS)),
            PhotoBoothAppearance.Manual(ManualLook(null, 0f, 0f, PrintFrame.NONE, DateStampStyle.NONE)),
        )
        all.forEach { assertEquals(it, PhotoBoothAppearance.decode(it.encode())) }
    }

    @Test fun unknownBlankOrBrokenFallsBackToTheDefault() {
        listOf(null, "", "camera:nope", "manual:GOLD_200|x|y", "garbage").forEach {
            assertEquals(PhotoBoothAppearance.DEFAULT, PhotoBoothAppearance.decode(it), "$it")
        }
    }

    @Test fun noneResolvesToNoLook() {
        val r = PhotoBoothAppearance.None.resolve()
        assertEquals(FilmLook.NONE, r.look); assertEquals(PrintFormat.FOUR_THREE, r.format); assertNull(r.cameraId)
    }

    @Test fun manualTakesTheFilmAndOverridesGrainAndVignette() {
        val r = PhotoBoothAppearance.Manual(ManualLook(FilmStock.TRI_X_400, 0.7f, 0.2f, PrintFrame.NONE, DateStampStyle.NONE)).resolve()
        assertTrue(r.look.monochrome); assertEquals(0.7f, r.look.grain); assertEquals(0.2f, r.look.vignette)
    }
}
