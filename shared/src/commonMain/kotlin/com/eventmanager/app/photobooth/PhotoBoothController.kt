package com.eventmanager.app.photobooth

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
}

enum class BoothError { CAMERA, SAVE, SESSION_FULL }

/**
 * Drives one visit: mode and timer choice, countdown, shots, developing, result, gallery, end of session.
 * A photo belongs to the group that started its shot sequence: the session epoch is read once when the
 * sequence starts and handed to [PhotoBoothSession.add], so a photo still being processed when the group
 * leaves is deleted instead of reaching the next group.
 */
class PhotoBoothController(
    private val scope: CoroutineScope,
    val session: PhotoBoothSession,
    private val capture: suspend () -> PhotoFrame?,
    private val process: suspend (mode: PhotoBoothMode, shots: List<PhotoFrame>) -> SessionPhoto?,
    private val waitOneSecond: suspend () -> Unit = { delay(1000) },
    private val onTick: (secondsLeft: Int) -> Unit = {},
    private val onShutter: () -> Unit = {},
) {
    // One lock guards every write to the flows, [generation] and [job]. It is never held across a suspension
    // point, a callback, capture or process. A sequence writes only while its generation is still current.
    private val lock = Any()
    private var generation = 0
    private val _screen = MutableStateFlow<BoothScreen>(BoothScreen.Capture)
    private val _mode = MutableStateFlow(DEFAULT_MODE)
    private val _timerSeconds = MutableStateFlow(CaptureSequence.DEFAULT_TIMER)
    private val _error = MutableStateFlow<BoothError?>(null)
    private val _shutterCount = MutableStateFlow(0)
    // Written under [lock], read without it by [awaitIdle] on another thread.
    @Volatile private var job: Job? = null

    val screen: StateFlow<BoothScreen> = _screen
    val mode: StateFlow<PhotoBoothMode> = _mode
    val timerSeconds: StateFlow<Int> = _timerSeconds
    val error: StateFlow<BoothError?> = _error
    val shutterCount: StateFlow<Int> = _shutterCount

    fun selectMode(mode: PhotoBoothMode) = synchronized(lock) { _mode.value = mode }

    fun selectTimer(seconds: Int) = synchronized(lock) { _timerSeconds.value = seconds }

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

    fun clearError() = synchronized(lock) { _error.value = null }

    fun endSession() = synchronized(lock) {
        generation++
        job?.cancel()
        session.end()
        _mode.value = DEFAULT_MODE
        _timerSeconds.value = CaptureSequence.DEFAULT_TIMER
        _error.value = null
        _screen.value = BoothScreen.Capture
    }

    /** Waits for the running sequence, if any. */
    suspend fun awaitIdle() { job?.join() }

    private companion object { val DEFAULT_MODE = PhotoBoothMode.SINGLE }
}
