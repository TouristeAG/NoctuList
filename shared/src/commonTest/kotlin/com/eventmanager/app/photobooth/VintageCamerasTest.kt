package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VintageCamerasTest {
    @Test fun twelveCamerasWithUniqueIdsInChronologicalOrder() {
        assertEquals(12, VintageCameras.ALL.size)
        assertEquals(12, VintageCameras.ALL.map { it.id }.toSet().size)
        assertEquals(VintageCameras.ALL.map { it.year }.sorted(), VintageCameras.ALL.map { it.year })
    }

    @Test fun defaultIsTheContax() { assertEquals("contax_t2", VintageCameras.DEFAULT.id) }

    @Test fun onlyTheRealDateBacksStampTheDate() {
        assertEquals(
            setOf("olympus_mju2", "digicam_2002"),
            VintageCameras.ALL.filter { it.dateStamp != DateStampStyle.NONE }.map { it.id }.toSet(),
        )
    }

    @Test fun instantCamerasCarryTheirOwnFrame() {
        assertEquals(PrintFrame.INSTANT_SQUARE, VintageCameras.byId("polaroid_sx70")!!.frame)
        assertEquals(PrintFrame.INSTANT_MINI, VintageCameras.byId("fuji_instax_mini")!!.frame)
    }

    @Test fun blackAndWhiteCamerasAreMonochrome() {
        listOf("photomaton_1925", "leica_m3", "hasselblad_500c").forEach { assertTrue(VintageCameras.byId(it)!!.look.monochrome, it) }
        assertFalse(VintageCameras.byId("contax_t2")!!.look.monochrome)
    }

    @Test fun everyLookIsDistinct() { assertEquals(12, VintageCameras.ALL.map { it.look }.toSet().size) }

    @Test fun everyCameraHasACardTextAndOnlyTheDigitalCompactIsApproximate() {
        VintageCameras.ALL.forEach { assertEquals("photobooth_museum_${it.id}_text", it.textRes.key, it.id) }
        assertEquals(12, VintageCameras.ALL.map { it.textRes.key }.toSet().size)
        assertEquals(listOf("digicam_2002"), VintageCameras.ALL.filter { it.yearIsApproximate }.map { it.id })
    }
}
