package com.eventmanager.app.photobooth

import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.photobooth.share.ShareOutcome
import com.eventmanager.app.photobooth.share.ShareReadiness
import java.io.File
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.cancelChildren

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

    @Test fun theTimerStartsAtTheConfiguredDefault() = runBlocking {
        var configured = 10
        val c = PhotoBoothController(this, session, { frame }, { m, _ -> photo(m) }, waitOneSecond = {}, defaultTimer = { configured })
        assertEquals(10, c.timerSeconds.value)
        c.selectTimer(3)
        configured = 5
        c.endSession()
        assertEquals(5, c.timerSeconds.value)
    }
    @Test fun aChangedDefaultTimerReachesTheBoothUntilAGroupPicksOne() = runBlocking {
        var configured = 10
        val c = PhotoBoothController(this, session, { frame }, { m, _ -> photo(m) }, waitOneSecond = {}, defaultTimer = { configured })
        configured = 5
        c.applyDefaultTimer()
        assertEquals(5, c.timerSeconds.value)
        c.selectTimer(3)
        configured = 7
        c.applyDefaultTimer()
        assertEquals(3, c.timerSeconds.value)
        c.endSession()
        assertEquals(7, c.timerSeconds.value)
    }
    @Test fun aGroupWithPhotosKeepsItsTimerWhenTheDefaultChanges() = runBlocking {
        var configured = 10
        val c = PhotoBoothController(this, session, { frame }, { m, _ -> photo(m) }, waitOneSecond = {}, defaultTimer = { configured })
        c.shoot(); c.awaitIdle()
        configured = 5
        c.applyDefaultTimer()
        assertEquals(10, c.timerSeconds.value)
    }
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

    // ---- stage 2: retrieving the selected photos ----

    private val ready = ShareOutcome.Ready("link", "https://site.example/b/org/link", 86_400_000L, 1)

    private fun sharing(scope: CoroutineScope, share: suspend (Int, (Int, Int) -> Unit) -> ShareOutcome) =
        PhotoBoothController(scope, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = {}, share = share)

    /** Two photos taken, the gallery open, the first one selected. */
    private suspend fun PhotoBoothController.inGalleryWithASelection(): String {
        shoot(); awaitIdle(); takeAnother(); shoot(); awaitIdle(); showGallery()
        val id = session.photos.value.first().id
        session.toggleSelected(id)
        return id
    }

    /** Every screen the controller publishes from now on, including those set from another thread. */
    private fun CoroutineScope.recordScreens(c: PhotoBoothController): MutableList<BoothScreen> {
        val seen = Collections.synchronizedList(mutableListOf<BoothScreen>())
        launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) { c.screen.collect { seen += it } }
        return seen
    }

    @Test fun recoverGoesThroughSharingToShared() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var epochSeen = -1
        val c = sharing(this) { epoch, progress ->
            epochSeen = epoch
            progress(0, 2); progress(1, 2); gate.await(); progress(2, 2)
            ready
        }
        c.inGalleryWithASelection()
        c.recover(); yield()
        assertEquals(BoothScreen.Sharing(1, 2), c.screen.value)
        gate.complete(Unit); c.awaitIdle()
        assertEquals(BoothScreen.Shared(ready.url, ready.expiresAtMillis, ready.photoCount), c.screen.value)
        assertEquals(session.epoch, epochSeen)
    }

    @Test fun finishingAsksOnlyWhilePhotosWereNeverRetrieved() = runBlocking {
        val c = sharing(this) { _, _ -> ready }
        assertFalse(c.finishNeedsConfirmation())
        c.inGalleryWithASelection()
        assertTrue(c.finishNeedsConfirmation())
        c.recover(); c.awaitIdle()
        assertTrue(c.screen.value is BoothScreen.Shared)
        assertFalse(c.finishNeedsConfirmation())
        c.endSession()
        c.shoot(); c.awaitIdle()
        assertTrue(c.finishNeedsConfirmation())
    }

    @Test fun aFailedShareLeavesThePhotosUnretrieved() = runBlocking {
        val c = sharing(this) { _, _ -> ShareOutcome.Failed(ShareFailure.OFFLINE) }
        c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        assertTrue(c.finishNeedsConfirmation())
    }

    @Test fun recoverNeedsASelection() = runBlocking {
        var calls = 0
        val c = sharing(this) { _, _ -> calls++; ready }
        c.shoot(); c.awaitIdle(); c.showGallery()
        c.recover(); c.awaitIdle()
        assertEquals(BoothScreen.Gallery, c.screen.value); assertEquals(0, calls)
        // Not from another screen either.
        session.toggleSelected(session.photos.value.single().id)
        c.backToCapture(); c.recover(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(0, calls)
        // And never without a way to share.
        val plain = controller(this); plain.showGallery(); plain.recover(); plain.awaitIdle()
        assertEquals(BoothScreen.Gallery, plain.screen.value)
    }

    @Test fun aFailedShareCanBeRetriedAndKeepsTheSelection() = runBlocking {
        var calls = 0
        val c = sharing(this) { _, _ -> if (++calls == 1) ShareOutcome.Failed(ShareFailure.OFFLINE) else ready }
        val id = c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        assertEquals(BoothScreen.ShareFailed(ShareFailure.OFFLINE), c.screen.value)
        assertEquals(setOf(id), session.selectedIds.value)
        c.retryShare(); c.awaitIdle()
        assertEquals(2, calls)
        assertTrue(c.screen.value is BoothScreen.Shared)
        assertEquals(setOf(id), session.selectedIds.value)
    }

    @Test fun aDoubleTapUploadsOnce() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val c = sharing(this) { _, _ -> calls++; gate.await(); ShareOutcome.Failed(ShareFailure.OFFLINE) }
        c.inGalleryWithASelection()
        c.recover(); c.recover(); yield(); c.recover(); c.retryShare()
        gate.complete(Unit); c.awaitIdle()
        assertEquals(1, calls)
        c.retryShare(); c.retryShare(); c.awaitIdle()
        assertEquals(2, calls)
    }

    @Test fun endingTheSessionDuringAnUploadShowsNoLink() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        // An upload that ignores its cancellation and still answers Ready, as a slow network call would.
        val c = sharing(this) { _, progress ->
            progress(0, 2); started.complete(Unit)
            withContext(NonCancellable) { gate.await() }
            progress(2, 2)
            ready
        }
        c.inGalleryWithASelection()
        c.recover(); withTimeout(5_000) { started.await() }
        val seen = recordScreens(c)
        c.endSession()
        gate.complete(Unit); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value)
        // The first entry is the upload on screen when the recording started.
        assertTrue(seen.drop(1).none { it is BoothScreen.Sharing || it is BoothScreen.Shared || it is BoothScreen.ShareFailed }, "$seen")
        coroutineContext.cancelChildren()
    }

    @Test fun aLinkReturnedAfterTheSessionEndedElsewhereIsNeverShown() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val c = sharing(this) { _, _ -> started.complete(Unit); gate.await(); ready }
        c.inGalleryWithASelection()
        c.recover(); withTimeout(5_000) { started.await() }
        val seen = recordScreens(c)
        // Quit or a sleep with the booth gone: the session ends without going through the controller.
        session.end()
        gate.complete(Unit); c.awaitIdle()
        assertTrue(seen.none { it is BoothScreen.Shared || it is BoothScreen.ShareFailed }, "$seen")
        assertEquals(BoothScreen.Capture, c.screen.value)
        coroutineContext.cancelChildren()
    }

    @Test fun theNextSessionStartsWithoutAnyShareState() = runBlocking {
        val epochs = mutableListOf<Int>()
        val c = sharing(this) { epoch, _ -> epochs += epoch; ready }
        c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        assertTrue(c.screen.value is BoothScreen.Shared)
        val seen = recordScreens(c)
        c.endSession()
        assertEquals(BoothScreen.Capture, c.screen.value)
        // The next group: its gallery, its own selection, its own share.
        c.inGalleryWithASelection()
        assertEquals(BoothScreen.Gallery, c.screen.value)
        assertTrue(seen.drop(1).none { it is BoothScreen.Shared || it is BoothScreen.ShareFailed }, "$seen")
        c.recover(); c.awaitIdle()
        assertEquals(listOf(epochs.first(), session.epoch), epochs)
        assertFalse(epochs.first() == session.epoch)
        coroutineContext.cancelChildren()
    }

    @Test fun backToGalleryFromSharedKeepsTheSelection() = runBlocking {
        val c = sharing(this) { _, _ -> ready }
        val id = c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        c.backToGallery()
        assertEquals(BoothScreen.Gallery, c.screen.value)
        assertEquals(setOf(id), session.selectedIds.value)
        assertEquals(2, session.photos.value.size)
    }

    @Test fun leavingAnUploadGoesBackToTheGalleryAndSendsNothingMore() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val c = sharing(this) { _, _ -> started.complete(Unit); CompletableDeferred<Unit>().await(); ready }
        val id = c.inGalleryWithASelection()
        c.recover(); withTimeout(5_000) { started.await() }
        c.backToGallery(); c.awaitIdle()
        assertEquals(BoothScreen.Gallery, c.screen.value)
        assertEquals(setOf(id), session.selectedIds.value)
    }

    @Test fun recoverIsUnavailableWhenSharingIsNotPublished() = runBlocking {
        var calls = 0
        val c = sharing(this) { _, _ -> calls++; ready }
        c.inGalleryWithASelection()
        for (r in listOf(ShareReadiness.NOT_PUBLISHED, ShareReadiness.NOT_SIGNED_IN)) {
            c.setShareReadiness(r)
            c.recover(); c.awaitIdle()
            assertEquals(BoothScreen.Gallery, c.screen.value); assertEquals(0, calls)
        }
        // Not known yet (no network at opening): the button stays and the share says what went wrong.
        c.setShareReadiness(ShareReadiness.UNKNOWN)
        c.recover(); c.awaitIdle()
        assertEquals(1, calls)
    }

    @Test fun aRefusedShareForgetsThatSharingWasReady() = runBlocking {
        val c = sharing(this) { _, _ -> ShareOutcome.Failed(ShareFailure.DENIED) }
        c.setShareReadiness(ShareReadiness.READY)
        c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        assertEquals(BoothScreen.ShareFailed(ShareFailure.DENIED), c.screen.value)
        assertEquals(ShareReadiness.UNKNOWN, c.shareReadiness.value)
    }

    @Test fun aShareThatThrowsIsAFailureNotACrash() = runBlocking {
        val c = sharing(this) { _, _ -> error("boom") }
        c.inGalleryWithASelection()
        c.recover(); c.awaitIdle()
        assertEquals(BoothScreen.ShareFailed(ShareFailure.OFFLINE), c.screen.value)
    }

    // ---- fix round 1: a stalled upload is bounded ----

    /** Test time: the watchdog's wait moves it forward, so 90 seconds pass in a few milliseconds. */
    private var fakeNow = 0L
    private fun timedSharing(scope: CoroutineScope, share: suspend (Int, (Int, Int) -> Unit) -> ShareOutcome) =
        PhotoBoothController(
            scope, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = {}, share = share,
            shareClock = { fakeNow }, shareWait = { fakeNow += it; yield() },
        )

    private suspend fun PhotoBoothController.awaitScreen(test: (BoothScreen) -> Boolean) =
        withTimeout(5_000) { while (!test(screen.value)) yield() }

    @Test fun aShareWithoutProgressForNinetySecondsFailsOffline() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        // The first upload never answers until released, and ignores its cancellation; the retry works.
        val c = timedSharing(this) { _, progress ->
            if (++calls == 1) {
                progress(0, 4)
                withContext(NonCancellable) { gate.await() }
                progress(4, 4)
                ready
            } else {
                ready
            }
        }
        val id = c.inGalleryWithASelection()
        c.recover()
        // On failure, release the upload so the test ends instead of waiting for it.
        try { c.awaitScreen { it is BoothScreen.ShareFailed } } finally { gate.complete(Unit) }
        assertEquals(BoothScreen.ShareFailed(ShareFailure.OFFLINE), c.screen.value)
        assertTrue(fakeNow in 90_000L..92_000L, "cut at $fakeNow ms")
        // The cancelled upload answers late: nothing changes.
        c.awaitIdle()
        assertEquals(BoothScreen.ShareFailed(ShareFailure.OFFLINE), c.screen.value)
        assertEquals(setOf(id), session.selectedIds.value)
        c.retryShare(); c.awaitIdle()
        assertEquals(2, calls)
        assertTrue(c.screen.value is BoothScreen.Shared)
    }

    @Test fun aShareThatKeepsProgressingIsNeverCut() = runBlocking {
        val c = timedSharing(this) { _, progress ->
            progress(0, 4)
            for (step in 1..4) {
                val at = step * 60_000L
                // Test time moves only while something waits for it; never longer than 5 real seconds.
                withTimeout(5_000) { while (fakeNow < at) yield() }
                progress(step, 4)
            }
            ready
        }
        c.inGalleryWithASelection()
        c.recover()
        c.awaitScreen { it !is BoothScreen.Sharing }
        assertTrue(c.screen.value is BoothScreen.Shared, "${c.screen.value} at $fakeNow ms")
        c.awaitIdle()
    }
}
