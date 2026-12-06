package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoBoothLockInTest {
    private class Fixture(var lockOn: Boolean, var stored: Boolean = false) {
        val writes = mutableListOf<Boolean>()
        val lockIn = PhotoBoothLockIn(
            isExitLockOn = { lockOn },
            read = { stored },
            write = { stored = it; writes += it },
        )
    }

    @Test fun reopensOnlyWhenLockedInLockOnAndSpaceEnabled() {
        for (locked in listOf(false, true)) for (lock in listOf(false, true)) for (enabled in listOf(false, true)) {
            assertEquals(
                locked && lock && enabled,
                shouldReopenInPhotoBooth(lockedIn = locked, exitLockOn = lock, photoBoothEnabled = enabled),
                "locked=$locked lock=$lock enabled=$enabled",
            )
        }
    }

    @Test fun showingTheBoothWithTheLockOnLocksIn() {
        val f = Fixture(lockOn = true)
        f.lockIn.onBoothShown()
        assertTrue(f.stored)
    }

    @Test fun showingTheBoothWithTheLockOffClearsIt() {
        val f = Fixture(lockOn = false, stored = true)
        f.lockIn.onBoothShown()
        assertFalse(f.stored)
    }

    @Test fun adminExitClearsIt() {
        val f = Fixture(lockOn = true, stored = true)
        f.lockIn.onAdminExit()
        assertFalse(f.stored)
    }

    @Test fun freeExitClearsIt() {
        val f = Fixture(lockOn = false, stored = true)
        f.lockIn.onFreeExit()
        assertFalse(f.stored)
    }

    @Test fun spaceOffClearsIt() {
        val f = Fixture(lockOn = true, stored = true)
        f.lockIn.onSpaceOff()
        assertFalse(f.stored)
    }
}
