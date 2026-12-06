package com.eventmanager.app.photobooth

/**
 * Remembers on the device that the booth is on screen with the exit lock on, so that quitting the app and
 * relaunching it reopens the booth instead of the welcome screen. Every way out of the booth clears it before the
 * exit callback runs.
 */
class PhotoBoothLockIn(
    private val isExitLockOn: () -> Boolean,
    private val read: () -> Boolean,
    private val write: (Boolean) -> Unit,
) {
    /** The booth is on screen (also when coming back from its settings). */
    fun onBoothShown() {
        val lock = isExitLockOn()
        if (read() != lock) write(lock)
    }

    /** The admin check for leaving succeeded. */
    fun onAdminExit() = write(false)

    /** The booth is left with the exit lock off. */
    fun onFreeExit() = write(false)

    /** The space was turned off for the organisation. */
    fun onSpaceOff() = write(false)
}

/** Launch decision, taken where the welcome screen would otherwise open. */
fun shouldReopenInPhotoBooth(lockedIn: Boolean, exitLockOn: Boolean, photoBoothEnabled: Boolean): Boolean =
    lockedIn && exitLockOn && photoBoothEnabled
