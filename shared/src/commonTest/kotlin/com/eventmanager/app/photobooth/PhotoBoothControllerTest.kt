package com.eventmanager.app.photobooth

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class PhotoBoothControllerTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-ctrl-${System.nanoTime()}")
    private val store = SessionPhotoStore(dir)
    private val session = PhotoBoothSession(store)
    private val frame = PhotoFrameOps.filled(4, 3, -1)
    private var captures = 0; private val ticks = mutableListOf<Int>(); private var shutters = 0; private var n = 0
    private fun photo(mode: PhotoBoothMode): SessionPhoto { val (f, t) = store.save("p${n++}", byteArrayOf(1), byteArrayOf(1))!!; return SessionPhoto(f.nameWithoutExtension, mode, f, t, 4, 3, 0L) }
    private fun controller(scope: CoroutineScope, capture: suspend () -> PhotoFrame? = { captures++; frame },
        process: suspend (PhotoBoothMode, List<PhotoFrame>) -> SessionPhoto? = { m, _ -> photo(m) }) =
        PhotoBoothController(scope, session, capture, process, waitOneSecond = {}, onTick = { ticks += it }, onShutter = { shutters++ })
    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun singleShotCountsDownThenShowsTheResult() = runBlocking {
        val c = controller(this); c.selectTimer(3); c.shoot(); c.awaitIdle()
        assertEquals(listOf(3, 2, 1), ticks); assertEquals(1, captures); assertEquals(1, shutters)
        assertEquals(BoothScreen.Result(session.photos.value.single().id), c.screen.value)
    }
    @Test fun stripTakesFourShotsAndMakesOnePhoto() = runBlocking {
        val seen = mutableListOf<Int>()
        val c = controller(this, process = { m, shots -> seen += shots.size; photo(m) })
        c.selectMode(PhotoBoothMode.STRIP); c.selectTimer(5); c.shoot(); c.awaitIdle()
        assertEquals(listOf(5, 4, 3, 2, 1, 3, 2, 1, 3, 2, 1, 3, 2, 1), ticks)
        assertEquals(4, captures); assertEquals(listOf(4), seen); assertEquals(1, session.photos.value.size); assertEquals(4, c.shutterCount.value)
    }
    @Test fun captureFailureReturnsToCaptureWithError() = runBlocking {
        val c = controller(this, capture = { null }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.CAMERA, c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun processFailureAddsNothing() = runBlocking {
        val c = controller(this, process = { _, _ -> null }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.SAVE, c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun shootDuringCountdownIsIgnored() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.shoot(); yield(); assertTrue(c.screen.value is BoothScreen.Countdown)
        c.shoot(); gate.complete(Unit); c.awaitIdle()
        assertEquals(1, captures)
    }
    @Test fun shootIsRefusedWhenSessionIsFull() = runBlocking {
        repeat(30) { session.add(photo(PhotoBoothMode.SINGLE)) }
        val c = controller(this); c.shoot(); c.awaitIdle()
        assertEquals(0, captures); assertEquals(BoothError.SESSION_FULL, c.error.value)
    }
    @Test fun cancelStopsTheSequence() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.shoot(); yield(); c.cancelCountdown(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(0, captures)
    }
    @Test fun discardOnTheResultScreenGoesBackToCapture() = runBlocking {
        val c = controller(this); c.shoot(); c.awaitIdle()
        c.discard(session.photos.value.single().id)
        assertEquals(BoothScreen.Capture, c.screen.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun endSessionWipesAndResets() = runBlocking {
        val c = controller(this); c.selectMode(PhotoBoothMode.GRID); c.selectTimer(10); c.shoot(); c.awaitIdle(); c.showGallery()
        c.endSession()
        assertEquals(BoothScreen.Capture, c.screen.value); assertTrue(session.photos.value.isEmpty())
        assertEquals(PhotoBoothMode.SINGLE, c.mode.value); assertEquals(5, c.timerSeconds.value)
    }

    @Test fun endSessionWhileProcessingLeavesNothingBehind() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val c = controller(this, process = { m, _ ->
            started.complete(Unit)
            withContext(NonCancellable) { gate.await(); photo(m) }
        })
        c.shoot(); started.await()
        assertEquals(BoothScreen.Developing, c.screen.value)
        c.endSession()
        gate.complete(Unit); c.awaitIdle()
        assertTrue(session.photos.value.isEmpty()); assertTrue(dir.listFiles().orEmpty().isEmpty())
        assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value)
    }
    @Test fun processResultAfterEndSessionNeverReachesTheNextGroup() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var late: SessionPhoto? = null
        val c = controller(this, process = { m, _ ->
            started.complete(Unit)
            try { gate.await() } catch (_: kotlinx.coroutines.CancellationException) {}
            photo(m).also { late = it }
        })
        c.shoot(); started.await(); c.endSession()
        gate.complete(Unit); c.awaitIdle()
        assertTrue(session.photos.value.isEmpty()); assertTrue(dir.listFiles().orEmpty().isEmpty())
        assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value)
        assertTrue(late == null || !late!!.file.exists())
    }
    @Test fun secondShootDuringCountdownStartsNoSecondSequence() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.selectMode(PhotoBoothMode.STRIP)
        c.shoot(); yield(); c.shoot(); c.shoot(); gate.complete(Unit); c.awaitIdle()
        assertEquals(4, captures); assertEquals(1, session.photos.value.size)
    }
    @Test fun processThrowingGivesSaveError() = runBlocking {
        val c = controller(this, process = { _, _ -> error("boom") }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.SAVE, c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun captureThrowingGivesCameraError() = runBlocking {
        val c = controller(this, capture = { error("boom") }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.CAMERA, c.error.value); assertTrue(session.photos.value.isEmpty())
    }

    // ---- fix round 1 ----

    @Test fun shootRightAfterEndSessionWhileProcessRunsStartsNoSecondSequence() = runBlocking {
        val gate = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>(); var processCalls = 0
        val c = controller(this, process = { m, _ -> processCalls++; started.complete(Unit); withContext(NonCancellable) { gate.await(); photo(m) } })
        c.shoot(); started.await(); c.endSession()
        c.shoot(); yield()
        try { assertEquals(1, captures); assertEquals(1, processCalls) } finally { gate.complete(Unit) }
        c.awaitIdle()
        assertTrue(session.photos.value.isEmpty()); assertTrue(dir.listFiles().orEmpty().isEmpty())
        c.shoot(); c.awaitIdle()
        assertEquals(2, captures); assertEquals(1, session.photos.value.size)
    }
    @Test fun shootRightAfterCancelCountdownWhileCaptureRunsStartsNoSecondSequence() = runBlocking {
        val gate = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>()
        val c = controller(this, capture = { captures++; started.complete(Unit); withContext(NonCancellable) { gate.await() }; frame })
        c.shoot(); started.await(); c.cancelCountdown()
        c.shoot(); yield()
        try { assertEquals(1, captures); assertEquals(BoothScreen.Capture, c.screen.value) } finally { gate.complete(Unit) }
        c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun photoSavedByProcessAfterEndSessionIsRemovedEvenIfProcessIsCancelledOnReturn() = runBlocking {
        val gate = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>()
        val c = controller(this, process = { m, _ -> withContext(Dispatchers.Default) { started.complete(Unit); gate.await(); photo(m) } })
        c.shoot(); started.await(); c.endSession()
        gate.complete(Unit); c.awaitIdle()
        assertTrue(session.photos.value.isEmpty()); assertTrue(dir.listFiles().orEmpty().isEmpty())
        assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value)
    }
    @Test fun tickCallbackThrowingReturnsToCaptureWithCameraError() = runBlocking {
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = {}, onTick = { error("boom") })
        c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.CAMERA, c.error.value); assertEquals(0, captures)
    }
    @Test fun endSessionDuringCountdownAndTwiceInARowIsClean() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.shoot(); yield(); assertTrue(c.screen.value is BoothScreen.Countdown)
        c.endSession(); c.endSession(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value); assertTrue(session.photos.value.isEmpty()); assertEquals(0, captures)
    }
    @Test fun sessionFillingUpWhileProcessRunsGivesSaveErrorAndDeletesThePhoto() = runBlocking {
        repeat(29) { session.add(photo(PhotoBoothMode.SINGLE)) }
        val gate = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>()
        val c = controller(this, process = { m, _ -> started.complete(Unit); gate.await(); photo(m) })
        c.shoot(); started.await()
        session.add(photo(PhotoBoothMode.SINGLE))
        gate.complete(Unit); c.awaitIdle()
        assertEquals(BoothError.SAVE, c.error.value); assertEquals(BoothScreen.Capture, c.screen.value)
        assertEquals(30, session.photos.value.size); assertEquals(60, dir.listFiles().orEmpty().size)
    }
    @Test fun stressShootThenEndSessionOnAnotherThreadNeverLeavesAStaleState() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val c = controller(scope)
        repeat(300) {
            c.shoot(); c.endSession(); c.awaitIdle()
            assertEquals(BoothScreen.Capture, c.screen.value); assertNull(c.error.value)
            assertTrue(session.photos.value.isEmpty()); assertTrue(dir.listFiles().orEmpty().isEmpty())
        }
        scope.cancel()
    }
    @Test fun stressShootThenCancelCountdownNeverLeavesAStaleState() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val c = controller(scope)
        repeat(300) {
            c.shoot(); c.cancelCountdown(); c.awaitIdle()
            val s = c.screen.value
            assertNull(c.error.value)
            if (s is BoothScreen.Result) assertTrue(session.photos.value.any { it.id == s.photoId }) else assertEquals(BoothScreen.Capture, s)
            assertEquals(session.photos.value.size * 2, dir.listFiles().orEmpty().size)
            c.endSession()
        }
        scope.cancel()
    }

    // M6: the way out of a Result whose photo is gone only acts while that Result is still on screen.
    @Test fun aMissingResultFallsBackOnlyWhileItIsStillShown() = runBlocking {
        val c = controller(this); c.shoot(); c.awaitIdle()
        val first = (c.screen.value as BoothScreen.Result).photoId
        c.takeAnother(); c.shoot(); c.awaitIdle()
        // The group has moved on to capture; a late fallback for the first photo must not pull it to the gallery.
        c.takeAnother()
        c.leaveMissingResult(first)
        assertEquals(BoothScreen.Capture, c.screen.value)
    }
    @Test fun aMissingResultGoesToTheGalleryOrToCapture() = runBlocking {
        val c = controller(this); c.shoot(); c.awaitIdle()
        val id = (c.screen.value as BoothScreen.Result).photoId
        c.leaveMissingResult(id)
        assertEquals(BoothScreen.Gallery, c.screen.value)
        c.backToCapture(); c.shoot(); c.awaitIdle()
        val second = (c.screen.value as BoothScreen.Result).photoId
        session.end()
        c.leaveMissingResult(second)
        assertEquals(BoothScreen.Capture, c.screen.value)
    }

    // M12: deleting the last photo in the gallery goes back to capture instead of an empty grid.
    @Test fun deletingTheLastPhotoInTheGalleryGoesBackToCapture() = runBlocking {
        val c = controller(this); c.shoot(); c.awaitIdle(); c.takeAnother(); c.shoot(); c.awaitIdle(); c.showGallery()
        val (a, b) = session.photos.value.map { it.id }
        c.discard(a)
        assertEquals(BoothScreen.Gallery, c.screen.value)
        c.discard(b)
        assertEquals(BoothScreen.Capture, c.screen.value)
    }
}
