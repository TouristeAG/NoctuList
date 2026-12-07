package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PublicCameraChoiceTest {
    private val house = PhotoBoothAppearance.Camera("contax_t2")

    @Test fun aChosenCameraThatIsNoLongerAllowedFallsBack() {
        val config = PhotoBoothConfig(appearance = house, publicChoice = true, publicCameras = listOf("leica_m3", "polaroid_sx70"))
        assertEquals(PhotoBoothAppearance.Camera("leica_m3"), activeAppearance(config, "leica_m3"))
        // Taken off the list while the group was at the booth.
        assertEquals(house, activeAppearance(config, "lomo_lca"))
        // An id the museum does not know.
        assertEquals(house, activeAppearance(config.copy(publicCameras = listOf("gone")), "gone"))
        assertEquals(house, activeAppearance(config, null))
    }

    @Test fun noChoiceWhenTheOptionIsOff() {
        val config = PhotoBoothConfig(appearance = PhotoBoothAppearance.None, publicChoice = false, publicCameras = listOf("leica_m3"))
        assertTrue(camerasOffered(config).isEmpty())
        assertEquals(PhotoBoothAppearance.None, activeAppearance(config, "leica_m3"))
        // On, but nothing allowed.
        assertTrue(camerasOffered(config.copy(publicChoice = true, publicCameras = emptyList())).isEmpty())
    }

    @Test fun theOfferedCamerasKeepTheMuseumOrder() {
        val config = PhotoBoothConfig(publicChoice = true, publicCameras = listOf("kodak_disposable", "photomaton_1925", "polaroid_sx70", "leica_m3"))
        val expected = VintageCameras.ALL.map { it.id }.filter { it in config.publicCameras }
        assertEquals(expected, camerasOffered(config).map { it.id })
        assertEquals(listOf("photomaton_1925", "leica_m3", "polaroid_sx70", "kodak_disposable"), camerasOffered(config).map { it.id })
    }
}
