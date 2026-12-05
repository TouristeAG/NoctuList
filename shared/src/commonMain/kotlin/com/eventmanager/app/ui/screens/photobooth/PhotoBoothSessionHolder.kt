package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.InactivityTimer
import com.eventmanager.app.photobooth.PhotoBoothSession
import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File

/**
 * The booth's session, its photo folder and its inactivity timer, kept by the view model so a rotation or a
 * recomposition never loses them. The folder is `photobooth-session` inside [cacheDir].
 */
class PhotoBoothSessionHolder(private val cacheDir: File) {
    private val dir: File get() = File(cacheDir, SessionPhotoStore.DIR_NAME)

    val store: SessionPhotoStore = SessionPhotoStore(dir)
    val session: PhotoBoothSession = PhotoBoothSession(store)

    /** Monotonic clock: a change of the wall clock never shortens or extends a session. */
    val inactivity: InactivityTimer = InactivityTimer({ System.nanoTime() / 1_000_000 })

    /** Deletes the photos a crashed or killed session may have left on the device. */
    fun purgeLeftovers() = SessionPhotoStore.purge(dir)
}
