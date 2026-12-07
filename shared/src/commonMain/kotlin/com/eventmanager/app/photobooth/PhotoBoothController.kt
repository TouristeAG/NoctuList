package com.eventmanager.app.photobooth

import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.photobooth.share.ShareOutcome
import com.eventmanager.app.photobooth.share.ShareReadiness
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BoothScreen {
    data object Capture : BoothScreen
    data class Countdown(val step: CaptureStep, val secondsLeft: Int) : BoothScreen
    data object Developing : BoothScreen
    data class Result(val photoId: String) : BoothScreen
    data object Gallery : BoothScreen
    data class Sharing(val done: Int, val total: Int) : BoothScreen
    data class Shared(val url: String, val expiresAtMillis: Long, val photoCount: Int) : BoothScreen
    data class ShareFailed(val reason: ShareFailure) : BoothScreen
}

enum class BoothError { CAMERA, SAVE, SESSION_FULL }

/**
 * Drives one visit: mode and timer choice, countdown, shots, developing, result, gallery, end of session.
 * A photo belongs to the group that started its shot sequence: the session epoch is read once when the
 * sequence starts and handed to [PhotoBoothSession.add], so a photo still being processed when the group
 * leaves is deleted instead of reaching the next group.
 *
 * Retrieving the selection ([recover]) follows the same rule: its job writes only while its generation is current,
 * and [endSession] cancels it, so no progress, link or failure of a group that has left is ever shown.
 */
class PhotoBoothController(
    private val scope: CoroutineScope,
    val session: PhotoBoothSession,
    private val capture: suspend () -> PhotoFrame?,
    private val process: suspend (mode: PhotoBoothMode, shots: List<PhotoFrame>) -> SessionPhoto?,
    private val waitOneSecond: suspend () -> Unit = { delay(1000) },
    private val onTick: (secondsLeft: Int) -> Unit = {},
    private val onShutter: () -> Unit = {},
    private val share: (suspend (epoch: Int, onProgress: (Int, Int) -> Unit) -> ShareOutcome)? = null,
    private val shareClock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val shareWait: suspend (Long) -> Unit = { delay(it) },
    private val checkSessionBeforeLink: () -> Unit = {},
    /** The timer a visit starts with: the organisation's choice, read when the controller is made and when a visit ends. */
    private val defaultTimer: () -> Int = { CaptureSequence.DEFAULT_TIMER },
) {
    // One lock guards every write to the flows, [generation] and [job]. It is never held across a suspension
    // point, a callback, capture or process. A sequence writes only while its generation is still current.
    private val lock = Any()
    private var generation = 0
    // The group picked its own timer: a new default from the organisation waits for the next group.
    private var timerChosen = false
    private val _screen = MutableStateFlow<BoothScreen>(BoothScreen.Capture)
    private val _mode = MutableStateFlow(DEFAULT_MODE)
    private val _timerSeconds = MutableStateFlow(defaultTimer())
    private val _error = MutableStateFlow<BoothError?>(null)
    private val _shutterCount = MutableStateFlow(0)
    private val _shareReadiness = MutableStateFlow(ShareReadiness.UNKNOWN)
    // Written under [lock], read without it by [awaitIdle] on another thread.
    @Volatile private var job: Job? = null
    // The share runs apart from the shot sequence: a share stopped by the end of a session never holds up the
    // next group's first photo.
    @Volatile private var shareJob: Job? = null

    val screen: StateFlow<BoothScreen> = _screen
    val mode: StateFlow<PhotoBoothMode> = _mode
    val timerSeconds: StateFlow<Int> = _timerSeconds
    val error: StateFlow<BoothError?> = _error
    val shutterCount: StateFlow<Int> = _shutterCount
    val shareReadiness: StateFlow<ShareReadiness> = _shareReadiness

    fun selectMode(mode: PhotoBoothMode) = synchronized(lock) { _mode.value = mode }

    fun selectTimer(seconds: Int) = synchronized(lock) {
        timerChosen = true
        _timerSeconds.value = seconds
    }

    /**
     * The organisation changed its default timer: it reaches the booth at once while the group has neither picked a
     * timer nor taken a photo, else at the next group.
     */
    fun applyDefaultTimer() = synchronized(lock) {
        if (!timerChosen && session.photos.value.isEmpty()) _timerSeconds.value = defaultTimer()
    }

    /** "Finish" erases the photos: it asks first while the group has photos and was never shown a link. */
    fun finishNeedsConfirmation(): Boolean = session.photos.value.isNotEmpty() && !session.retrieved

    fun shoot() { synchronized(lock) {
        // A cancelled sequence may still be winding down (non-cancellable work): no new one until it is complete.
        if (_screen.value != BoothScreen.Capture || job?.isCompleted == false) return@synchronized
        _error.value = null
        if (session.isFull) { _error.value = BoothError.SESSION_FULL; return@synchronized }
        val mode = _mode.value
        val steps = CaptureSequence.steps(mode, _timerSeconds.value)
        val epoch = session.epoch
        val gen = ++generation
        _screen.value = BoothScreen.Countdown(steps.first(), steps.first().countdownSeconds)
        job = scope.launch { runSequence(mode, steps, epoch, gen) }
    } }

    /** Runs [block] under the lock only if the sequence [gen] is still the current one. */
    private fun write(gen: Int, block: () -> Unit): Boolean = synchronized(lock) {
        if (generation != gen) return false
        block()
        true
    }

    private suspend fun runSequence(mode: PhotoBoothMode, steps: List<CaptureStep>, epoch: Int, gen: Int) {
        fun fail(error: BoothError) = write(gen) { _error.value = error; _screen.value = BoothScreen.Capture }
        var phase = BoothError.CAMERA
        try {
            val shots = mutableListOf<PhotoFrame>()
            for (step in steps) {
                for (left in step.countdownSeconds downTo 1) {
                    if (!write(gen) { _screen.value = BoothScreen.Countdown(step, left) }) return
                    onTick(left)
                    waitOneSecond()
                }
                if (!write(gen) { _shutterCount.value += 1 }) return
                onShutter()
                val frame = capture()
                if (!write(gen) { }) return
                if (frame == null) { fail(BoothError.CAMERA); return }
                shots += frame
            }
            phase = BoothError.SAVE
            if (!write(gen) { _screen.value = BoothScreen.Developing }) return
            // Never cancelled halfway: its result always comes back and goes through session.add with the
            // epoch of this group, so a photo of a group that has left is refused and its files deleted.
            val photo = withContext(NonCancellable) { process(mode, shots) }
            if (photo == null) { fail(BoothError.SAVE); return }
            val added = session.add(photo, epoch)
            write(gen) {
                if (added) _screen.value = BoothScreen.Result(photo.id)
                else { _error.value = BoothError.SAVE; _screen.value = BoothScreen.Capture }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fail(phase)
        } finally {
            // Never leave the screen stuck on a sequence's own screens when it ends abnormally.
            write(gen) {
                val s = _screen.value
                if (s is BoothScreen.Countdown || s == BoothScreen.Developing) _screen.value = BoothScreen.Capture
            }
        }
    }

    fun cancelCountdown() { synchronized(lock) {
        if (_screen.value !is BoothScreen.Countdown) return@synchronized
        generation++
        job?.cancel()
        _screen.value = BoothScreen.Capture
    } }

    fun takeAnother() = synchronized(lock) { if (_screen.value is BoothScreen.Result) _screen.value = BoothScreen.Capture }

    fun showGallery() = synchronized(lock) {
        val s = _screen.value
        if (s == BoothScreen.Capture || s is BoothScreen.Result) _screen.value = BoothScreen.Gallery
    }

    fun backToCapture() = synchronized(lock) {
        val s = _screen.value
        if (s == BoothScreen.Gallery || s is BoothScreen.Result) _screen.value = BoothScreen.Capture
    }

    fun discard(photoId: String) = synchronized(lock) {
        session.discard(photoId)
        val s = _screen.value
        if (s is BoothScreen.Result && s.photoId == photoId) _screen.value = BoothScreen.Capture
        // The last photo gone from the gallery: back to the camera rather than an empty grid.
        if (s == BoothScreen.Gallery && session.photos.value.isEmpty()) _screen.value = BoothScreen.Capture
    }

    /**
     * The Result of [photoId] is on screen but its photo is gone: to the gallery if the group has photos, else to
     * capture. Does nothing once the screen has moved on, so a late call never pulls the group back.
     */
    fun leaveMissingResult(photoId: String) = synchronized(lock) {
        if (_screen.value != BoothScreen.Result(photoId)) return@synchronized
        _screen.value = if (session.photos.value.isNotEmpty()) BoothScreen.Gallery else BoothScreen.Capture
    }

    /**
     * Whether sharing is in service on this device, as last checked by the booth. A group can still shoot and see
     * its photos whatever this says; only [recover] depends on it.
     */
    fun setShareReadiness(readiness: ShareReadiness) = synchronized(lock) { _shareReadiness.value = readiness }

    /** Sends the selected photos and shows their link. Only from the gallery, with a selection, when sharing exists. */
    fun recover() = startShare { it == BoothScreen.Gallery && session.selectedIds.value.isNotEmpty() }

    /** Tries the same selection again after a failure. */
    fun retryShare() = startShare { it is BoothScreen.ShareFailed }

    /**
     * Back to the gallery from the link or from a failure, the selection kept. During an upload the job is stopped
     * first: nothing more is sent and no link is created.
     */
    fun backToGallery() = synchronized(lock) {
        when (_screen.value) {
            is BoothScreen.Sharing -> {
                generation++
                shareJob?.cancel()
                _screen.value = BoothScreen.Gallery
            }
            is BoothScreen.Shared, is BoothScreen.ShareFailed -> _screen.value = BoothScreen.Gallery
            else -> Unit
        }
    }

    /**
     * One share at a time: the screen leaves [from] under the lock, so a second tap finds it gone. A share stopped a
     * moment ago may still be winding down; the new one waits for it before it sends anything.
     */
    private fun startShare(from: (BoothScreen) -> Boolean) { synchronized(lock) {
        val share = share ?: return@synchronized
        if (!from(_screen.value)) return@synchronized
        val readiness = _shareReadiness.value
        if (readiness == ShareReadiness.NOT_PUBLISHED || readiness == ShareReadiness.NOT_SIGNED_IN) return@synchronized
        val epoch = session.epoch
        val gen = ++generation
        val previous = shareJob
        _screen.value = BoothScreen.Sharing(0, 0)
        shareJob = scope.launch { runShare(share, previous, epoch, gen) }
    } }

    private suspend fun runShare(
        share: suspend (Int, (Int, Int) -> Unit) -> ShareOutcome,
        previous: Job?,
        epoch: Int,
        gen: Int,
    ) {
        // A screen of this share is published only while its generation is current and its group is still there:
        // the session may also end without the controller (app quitting), and then nothing of it is shown.
        fun publish(screen: BoothScreen) = write(gen) {
            _screen.value = if (session.epoch == epoch) screen else BoothScreen.Capture
        }
        // The upload pauses the inactivity timer, so it must not hang: each sign of life restarts the delay, and
        // after [SHARE_STALL_MS] without one the share fails, whatever the network does (a write waiting for the
        // server, a Storage retry). Started before waiting for a previous share, so that wait is bounded too.
        val lastSign = AtomicLong(shareClock())
        val watchdog = scope.launch {
            while (true) {
                shareWait(STALL_CHECK_MS)
                if (shareClock() - lastSign.get() >= SHARE_STALL_MS) {
                    stall(gen, epoch)
                    return@launch
                }
            }
        }
        try {
            previous?.join()
            val outcome = share(epoch) { done, total ->
                lastSign.set(shareClock())
                publish(BoothScreen.Sharing(done, total))
            }
            when (outcome) {
                is ShareOutcome.Ready -> {
                    // The tablet may have slept, or the session run out, while the link was being written: the
                    // same check as on wake runs first, and ends the session if needed, so no QR code reaches
                    // whoever stands there now.
                    checkSessionBeforeLink()
                    write(gen) {
                        // Only the group that asked sees its link, and from then on its photos count as retrieved.
                        _screen.value = if (session.noteRetrieved(epoch)) {
                            BoothScreen.Shared(outcome.url, outcome.expiresAtMillis, outcome.photoCount)
                        } else {
                            BoothScreen.Capture
                        }
                    }
                }
                is ShareOutcome.Failed -> write(gen) {
                    // Refused: what said sharing was ready is no longer trusted, the gallery checks again.
                    if (outcome.reason == ShareFailure.DENIED) _shareReadiness.value = ShareReadiness.UNKNOWN
                    _screen.value = if (session.epoch == epoch) BoothScreen.ShareFailed(outcome.reason) else BoothScreen.Capture
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            publish(BoothScreen.ShareFailed(ShareFailure.OFFLINE))
        } finally {
            watchdog.cancel()
            // Never left on the progress screen when the share ends abnormally.
            write(gen) {
                if (_screen.value is BoothScreen.Sharing) {
                    _screen.value = if (session.epoch == epoch) BoothScreen.Gallery else BoothScreen.Capture
                }
            }
        }
    }

    /**
     * The share [gen] gave no sign of life for too long: it is cancelled and the group sees the network failure,
     * with "Try again". Its generation is retired first, so whatever the cancelled job answers later is ignored.
     */
    private fun stall(gen: Int, epoch: Int) = synchronized(lock) {
        if (generation != gen) return@synchronized
        generation++
        shareJob?.cancel()
        _screen.value = if (session.epoch == epoch) BoothScreen.ShareFailed(ShareFailure.OFFLINE) else BoothScreen.Capture
    }

    fun clearError() = synchronized(lock) { _error.value = null }

    fun endSession() = synchronized(lock) {
        generation++
        job?.cancel()
        shareJob?.cancel()
        session.end()
        _mode.value = DEFAULT_MODE
        timerChosen = false
        _timerSeconds.value = defaultTimer()
        _error.value = null
        _screen.value = BoothScreen.Capture
    }

    /** Waits for the running sequence and share, if any. */
    suspend fun awaitIdle() { job?.join(); shareJob?.join() }

    companion object {
        private val DEFAULT_MODE = PhotoBoothMode.SINGLE

        /** An upload with no progress for this long is given up as offline. */
        const val SHARE_STALL_MS = 90_000L
        private const val STALL_CHECK_MS = 1_000L
    }
}
