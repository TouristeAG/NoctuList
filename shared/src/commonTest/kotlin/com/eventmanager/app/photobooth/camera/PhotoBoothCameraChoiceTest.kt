package com.eventmanager.app.photobooth.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoBoothCameraChoiceTest {
    private val front = CameraDevice("front", "Front")
    private val back = CameraDevice("back", "Back")

    @Test fun noChoiceWithOneCameraOrNone() {
        assertNull(selectedPhotoBoothCamera(emptyList(), ""))
        assertNull(selectedPhotoBoothCamera(listOf(front), "front"))
    }

    @Test fun anEmptyStoredIdSelectsTheFirstCamera() {
        assertEquals(front, selectedPhotoBoothCamera(listOf(front, back), ""))
    }

    @Test fun theStoredCameraIsSelected() {
        assertEquals(back, selectedPhotoBoothCamera(listOf(front, back), "back"))
    }

    @Test fun anUnknownStoredIdFallsBackToTheFirstCamera() {
        assertEquals(front, selectedPhotoBoothCamera(listOf(front, back), "gone"))
    }
}
