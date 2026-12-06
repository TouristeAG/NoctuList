package com.eventmanager.app.platform.hardware

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MacCameraAuthorizationTest {
    @Test
    fun mapsNativeTccStatusCodes() {
        assertEquals(MacCameraAccessResult.Authorized, MacCameraAccessResult.fromNative(0))
        assertEquals(MacCameraAccessResult.Denied, MacCameraAccessResult.fromNative(1))
        assertEquals(MacCameraAccessResult.Skipped, MacCameraAccessResult.fromNative(2))
        assertEquals(MacCameraAccessResult.Skipped, MacCameraAccessResult.fromNative(-1))
    }

    @Test
    fun onlyTheAuthorisedStatusCountsAsAlreadyAuthorized() {
        assertTrue(MacCameraAuthorization.isAuthorizedStatus(0))
        // Denied and restricted (1), not determined (2), and anything unknown.
        listOf(1, 2, -1, 3, 99).forEach { assertFalse(MacCameraAuthorization.isAuthorizedStatus(it), "status $it") }
    }

    @Test
    fun skippedOnNonMacWithoutLoadingNativeLib() {
        val os = System.getProperty("os.name").orEmpty()
        if (os.startsWith("Mac OS")) return
        assertEquals(MacCameraAccessResult.Skipped, MacCameraAuthorization.ensureAccess())
        assertEquals(0, MacCameraAuthorization.deviceCount())
    }
}
