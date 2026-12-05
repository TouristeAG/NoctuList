package com.eventmanager.app.photobooth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    private val _screen = MutableStateFlow<BoothScreen>(BoothScreen.Capture)
    private val _mode = MutableStateFlow(DEFAULT_MODE)
    private val _timerSeconds = MutableStateFlow(CaptureSequence.DEFAULT_TIMER)
    private val _error = MutableStateFlow<BoothError?>(null)
    private val _shutterCount = MutableStateFlow(0)
    private var job: Job? = null

    val screen: StateFlow<BoothScreen> = _screen
    val mode: StateFlow<PhotoBoothMode> = _mode
    val timerSeconds: StateFlow<Int> = _timerSeconds
    val error: StateFlow<BoothError?> = _error
    val shutterCount: StateFlow<Int> = _shutterCount

    fun selectMode(mode: PhotoBoothMode) { _mode.value = mode }

    fun selectTimer(seconds: Int) { _timerSeconds.value = seconds }

    fun shoot() {
        if (_screen.value != BoothScreen.Capture || job?.isActive == true) return
        _error.value = null
        if (session.isFull) { _error.value = BoothError.SESSION_FULL; return }
        val mode = _mode.value
        val steps = CaptureSequence.steps(mode, _timerSeconds.value)
        val epoch = session.epoch
        _screen.value = BoothScreen.Countdown(steps.first(), steps.first().countdownSeconds)
        job = scope.launch { runSequence(mode, steps, epoch) }
    }

    private suspend fun CoroutineScope.runSequence(mode: PhotoBoothMode, steps: List<CaptureStep>, epoch: Int) {
        fun current() = isActive && session.epoch == epoch
        fun fail(error: BoothError) {
            if (!current()) return
            _error.value = error
            _screen.value = BoothScreen.Capture
        }
        val shots = mutableListOf<PhotoFrame>()
        for (step in steps) {
            for (left in step.countdownSeconds downTo 1) {
                if (!current()) return
                _screen.value = BoothScreen.Countdown(step, left)
                onTick(left)
                waitOneSecond()
            }
            if (!current()) return
            onShutter()
            _shutterCount.value += 1
            val frame = try { capture() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (frame == null) { fail(BoothError.CAMERA); return }
            shots += frame
        }
        if (!current()) return
        _screen.value = BoothScreen.Developing
        val photo = try { process(mode, shots) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        if (photo == null) { fail(BoothError.SAVE); return }
        // Always hand the photo over with its own epoch: a stale one is refused and its files deleted.
        val added = session.add(photo, epoch)
        if (!added) { fail(BoothError.SAVE); return }
        if (current()) _screen.value = BoothScreen.Result(photo.id)
    }

    fun cancelCountdown() {
        if (_screen.value !is BoothScreen.Countdown) return
        job?.cancel()
        _screen.value = BoothScreen.Capture
    }

    fun takeAnother() { if (_screen.value is BoothScreen.Result) _screen.value = BoothScreen.Capture }

    fun showGallery() {
        val s = _screen.value
        if (s == BoothScreen.Capture || s is BoothScreen.Result) _screen.value = BoothScreen.Gallery
    }

    fun backToCapture() {
        val s = _screen.value
        if (s == BoothScreen.Gallery || s is BoothScreen.Result) _screen.value = BoothScreen.Capture
    }

    fun discard(photoId: String) {
        session.discard(photoId)
        val s = _screen.value
        if (s is BoothScreen.Result && s.photoId == photoId) _screen.value = BoothScreen.Capture
    }

    fun clearError() { _error.value = null }

    fun endSession() {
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
