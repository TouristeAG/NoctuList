package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.InactivityTimer
import com.eventmanager.app.photobooth.PhotoBoothSession
import com.eventmanager.app.photobooth.SessionPhotoStore
import com.eventmanager.app.photobooth.SleepAwareClock
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * The booth's session, its photo folder and its inactivity timer, kept by the view model so a rotation, the
 * booth's settings or the admin check never lose them. The folder is `photobooth-session` inside [cacheDir].
 *
 * The inactivity expiry lives here, driven by [runInactivityLoop] from the view model's scope, so a session that
 * is kept while no booth screen is composed still expires. Its clock counts the time the device spent asleep
 * ([SleepAwareClock]): the monotonic clock alone stops in deep sleep.
 */
class PhotoBoothSessionHolder(
    private val cacheDir: File,
    monotonicClock: () -> Long = { System.nanoTime() / 1_000_000 },
    wallClock: () -> Long = { System.currentTimeMillis() },
) {
    private val dir: File get() = File(cacheDir, SessionPhotoStore.DIR_NAME)

    val store: SessionPhotoStore = SessionPhotoStore(dir)
    val session: PhotoBoothSession = PhotoBoothSession(store)
    private val clock = SleepAwareClock(monotonicClock, wallClock)
    val inactivity: InactivityTimer = InactivityTimer(clock::now)

    private val purged = AtomicBoolean(false)
    private val lock = Any()
    private var flowEnd: (() -> Unit)? = null
    private val busy = MutableStateFlow(false)
    private val _bannerSecondsLeft = MutableStateFlow<Int?>(null)

    /** Seconds left in the last minute of inactivity, else null. */
    val bannerSecondsLeft: StateFlow<Int?> = _bannerSecondsLeft

    /** Deletes the photos a crashed or killed session may have left on the device. */
    fun purgeLeftovers() = SessionPhotoStore.purge(dir)

    /** [purgeLeftovers] once for this holder: the root may run again after a configuration change. */
    fun purgeLeftoversOnce() {
        if (purged.compareAndSet(false, true)) purgeLeftovers()
    }

    /** A composed booth hands over how to end the session so its screen resets too. */
    fun attachFlow(endSession: () -> Unit) = synchronized(lock) { flowEnd = endSession }

    fun detachFlow(endSession: () -> Unit) = synchronized(lock) {
        if (flowEnd === endSession) {
            flowEnd = null
            busy.value = false
        }
    }

    /** Ends the session now: through the composed booth if there is one, so its screen resets, else directly. */
    fun endSessionNow() {
        val end = synchronized(lock) { flowEnd }
        (end ?: session::end)()
    }

    /**
     * The app is quitting: the session ends here and its photos are deleted, directly, since the booth screen may
     * already be gone and this may run on a shutdown thread. The purge at the next start stays the net for a kill.
     */
    fun endSessionOnQuit() = session.end()

    /** The booth reports a countdown or a developing under way: the timer stands still. */
    fun setBusy(value: Boolean) = synchronized(lock) { busy.value = value }

    /** One step of the expiry: resumes or pauses the timer, ends the session when it ran out, updates the banner. */
    fun checkInactivity() = step(touched = false)

    /**
     * The group touched the booth. A timer that has already run out is not revived: the session ends instead, so
     * a device woken after a long sleep never hands the previous group's photos to the next one.
     */
    fun touch() = step(touched = true)

    private var lastReading = clock.now()
    private var lastHadPhotos = false

    private fun step(touched: Boolean) {
        val expired: Boolean
        synchronized(lock) {
            val reading = clock.now()
            val jumped = reading - lastReading > SLEEP_JUMP_MS
            val hasPhotos = session.photos.value.isNotEmpty()
            // A device that slept through a countdown or a developing must not wake with the previous group's
            // photos: the busy pause never covers a jump. Without photos from the previous evaluation, nothing
            // was being kept, so a long idle stretch before the first photo is no sleep to end.
            val slept = jumped && busy.value && hasPhotos && lastHadPhotos
            lastReading = reading
            lastHadPhotos = hasPhotos
            val running = session.photos.value.isNotEmpty() && !busy.value
            if (running) inactivity.resume() else inactivity.pause()
            expired = slept || (running && inactivity.expired())
            if (touched && !expired) inactivity.touch()
            _bannerSecondsLeft.value = if (running && !expired) inactivity.warningSecondsLeft() else null
        }
        if (expired) endSessionNow()
    }

    /**
     * Runs [checkInactivity] every [periodMs] for as long as the caller's scope lives, but only while the session
     * has photos or a countdown or developing is under way: a device that never opens the booth never ticks.
     */
    suspend fun runInactivityLoop(periodMs: Long = 250, wait: suspend (Long) -> Unit = { delay(it) }) {
        combine(session.photos, busy) { photos, isBusy -> photos.isNotEmpty() || isBusy }
            .distinctUntilChanged()
            .collectLatest { active ->
                checkInactivity()
                while (active && currentCoroutineContext().isActive) {
                    wait(periodMs)
                    checkInactivity()
                }
            }
    }

    private companion object {
        /** More than this between two evaluations of the holder means the device was asleep. */
        const val SLEEP_JUMP_MS = 30_000L
    }
}
