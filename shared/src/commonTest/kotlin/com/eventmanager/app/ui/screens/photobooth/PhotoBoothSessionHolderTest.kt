package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.BoothScreen
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.SessionPhotoStore
import com.eventmanager.app.photobooth.PhotoBoothController
import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.photobooth.share.ShareOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.yield
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PhotoBoothSessionHolderTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-holder-${System.nanoTime()}")

    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun keepsOneSessionAndOneTimer() {
        val holder = PhotoBoothSessionHolder(dir)
        assertSame(holder.session, holder.session)
        assertSame(holder.inactivity, holder.inactivity)
    }

    @Test fun purgeLeftoversEmptiesTheSessionFolder() {
        File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs(); File(this, "old.jpg").writeText("x") }
        PhotoBoothSessionHolder(dir).purgeLeftovers()
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }

    @Test fun purgeLeftoversOnceNeverDeletesAPhotoOfTheRunningSession() {
        val folder = File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs() }
        val old = File(folder, "old.jpg").apply { writeText("x") }
        val holder = PhotoBoothSessionHolder(dir)
        holder.purgeLeftoversOnce()
        assertTrue(!old.exists())
        // The root composable runs again after an Android configuration change.
        val current = File(folder, "current.jpg").apply { writeText("y") }
        holder.purgeLeftoversOnce()
        assertTrue(current.exists())
    }

    // Two sources moved together by default: the monotonic clock (stops in deep sleep) and the wall clock.
    private var mono = 0L
    private var wall = 1_700_000_000_000L
    private var clock: Long
        get() = mono
        set(value) { wall += value - mono; mono = value }
    private fun timedHolder() = PhotoBoothSessionHolder(dir, monotonicClock = { mono }, wallClock = { wall })

    private fun folderIsEmpty() = File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty()

    /** A composed booth whose end wipes the session, as the controller's does. */
    private fun PhotoBoothSessionHolder.attachEndingFlow(): () -> Unit {
        val end: () -> Unit = { session.end() }
        attachFlow(end)
        return end
    }

    private fun PhotoBoothSessionHolder.addPhoto() {
        val (f, t) = store.save("p${session.photos.value.size}", byteArrayOf(1), byteArrayOf(2))!!
        session.add(SessionPhoto("p${session.photos.value.size}", PhotoBoothMode.SINGLE, f, t, 1, 1, 0L))
    }

    @Test fun expiryWithNoFlowEndsTheSessionAndEmptiesTheFolder() {
        val holder = timedHolder()
        holder.addPhoto()
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }

    @Test fun expiryWithAFlowAttachedGoesThroughTheFlow() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertEquals(1, ended)
        assertEquals(1, holder.session.photos.value.size)
    }

    @Test fun anEmptySessionNeverExpires() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        clock += holder.inactivity.timeoutMs * 3
        holder.checkInactivity()
        assertEquals(0, ended)
    }

    @Test fun aBusyFlowPausesTheTimer() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.setBusy(true)
        holder.checkInactivity()
        // A long countdown or developing, seen by the loop at normal pace: no single reading jumps.
        repeat((holder.inactivity.timeoutMs * 2 / 10_000).toInt()) {
            clock += 10_000
            holder.checkInactivity()
        }
        assertEquals(0, ended)
        holder.setBusy(false)
        holder.checkInactivity()
        assertEquals(0, ended)
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertEquals(1, ended)
    }

    private var shareNow = 0L

    /** The booth's controller on this holder's session, ended through the holder as the flow does. */
    private fun PhotoBoothSessionHolder.boothSharing(
        scope: CoroutineScope,
        beforeLink: () -> Unit = {},
        share: suspend (Int, (Int, Int) -> Unit) -> ShareOutcome,
    ): PhotoBoothController {
        val c = PhotoBoothController(
            scope, session, { null }, { _, _ -> null }, waitOneSecond = {}, share = share,
            shareClock = { shareNow }, shareWait = { shareNow += it; yield() }, checkSessionBeforeLink = beforeLink,
        )
        attachFlow(c::endSession)
        addPhoto()
        c.showGallery()
        session.toggleSelected(session.photos.value.single().id)
        return c
    }

    // The pause of an upload is bounded: after 90 seconds without progress the share fails, and the timer that
    // runs on the failure ends the session, so a stalled upload never keeps a group's photos on screen.
    @Test fun aStalledUploadEndsTheSessionThroughTheTimer() = runBlocking {
        val holder = timedHolder()
        val never = CompletableDeferred<Unit>()
        val c = holder.boothSharing(this) { _, progress -> progress(0, 2); never.await(); error("never") }
        c.recover()
        holder.setBusyFor(c.screen.value)
        holder.checkInactivity()
        // The upload, seen by the loop at normal pace: the timer stands still meanwhile.
        try {
            withTimeout(5_000) {
                while (c.screen.value is BoothScreen.Sharing) {
                    clock += 1_000
                    holder.checkInactivity()
                    yield()
                }
            }
        } finally {
            never.cancel()
        }
        assertEquals(BoothScreen.ShareFailed(ShareFailure.OFFLINE), c.screen.value)
        assertEquals(1, holder.session.photos.value.size)
        holder.setBusyFor(c.screen.value)
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs - 30_000
        holder.checkInactivity()
        assertEquals(30, holder.bannerSecondsLeft.value)
        clock += 30_001
        holder.checkInactivity()
        assertEquals(BoothScreen.Capture, c.screen.value)
        assertTrue(holder.session.photos.value.isEmpty())
        c.awaitIdle()
    }

    @Test fun theQrCodeOnScreenLetsTheTimerRun() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.setBusyFor(BoothScreen.Sharing(1, 4))
        holder.setBusyFor(BoothScreen.Shared("u", 1L, 1))
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs - 30_000
        holder.checkInactivity()
        assertEquals(30, holder.bannerSecondsLeft.value)
        clock += 30_001
        holder.checkInactivity()
        assertEquals(1, ended)
    }

    // The link answers right after the tablet woke from a long sleep, before the loop's next look at the clock.
    @Test fun aSessionThatSleptDuringTheUploadShowsNoLink() = runBlocking {
        val holder = timedHolder()
        val gate = CompletableDeferred<Unit>()
        val c = holder.boothSharing(this, beforeLink = holder::checkInactivity) { _, progress ->
            progress(0, 2); gate.await(); progress(2, 2)
            ShareOutcome.Ready("l", "https://site.example/b/o/l", 1L, 1)
        }
        c.recover(); yield()
        holder.setBusyFor(c.screen.value)
        holder.checkInactivity()
        clock += 10 * 60_000
        gate.complete(Unit); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value)
        assertTrue(holder.session.photos.value.isEmpty())
    }

    @Test fun aFailedShareLetsTheTimerRun() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.setBusyFor(BoothScreen.Sharing(0, 2))
        holder.setBusyFor(BoothScreen.ShareFailed(ShareFailure.OFFLINE))
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertEquals(1, ended)
    }

    @Test fun aLongSleepDuringAnUploadEndsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.setBusyFor(BoothScreen.Sharing(1, 4))
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
    }

    @Test fun theBannerShowsInTheLastMinuteOnly() {
        val holder = timedHolder()
        holder.addPhoto()
        holder.checkInactivity()
        assertNull(holder.bannerSecondsLeft.value)
        clock += holder.inactivity.timeoutMs - 30_000
        holder.checkInactivity()
        assertEquals(30, holder.bannerSecondsLeft.value)
    }

    @Test fun detachingTheFlowFallsBackToEndingTheSessionDirectly() {
        val holder = timedHolder()
        holder.addPhoto()
        val flow: () -> Unit = {}
        holder.attachFlow(flow)
        holder.detachFlow(flow)
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
    }

    // C1: a device asleep keeps no session alive, and a touch on an expired timer never revives it.

    @Test fun bothClocksJumpTenMinutesThenATouchEndsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.touch()
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun deepSleepCountsEvenWhenOnlyTheWallClockMoved() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        wall += 10 * 60_000 // monotonic clock frozen, as in deep sleep
        holder.touch()
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun deepSleepWhileDetachedFromTheFlowEndsTheSession() {
        val holder = timedHolder()
        val end = holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        holder.detachFlow(end)
        wall += 10 * 60_000
        holder.touch()
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun aTouchAloneOnAnExpiredTimerEndsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs + 1
        holder.touch()
        assertTrue(holder.session.photos.value.isEmpty())
    }

    @Test fun aWallClockMovedBackwardNeitherExtendsNorEndsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        mono += 100_000; wall -= 3_600_000
        holder.checkInactivity()
        assertEquals(1, holder.session.photos.value.size)
        clock += holder.inactivity.timeoutMs - 100_000 + 1
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
    }

    @Test fun aTouchBeforeExpiryStillGivesThreeMinutes() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs - 10_000
        holder.touch()
        clock += holder.inactivity.timeoutMs - 10_000
        holder.checkInactivity()
        assertEquals(1, holder.session.photos.value.size)
        clock += 10_001
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
    }

    @Test fun aLongSleepDuringACountdownEndsTheSession() {
        val holder = timedHolder()
        var ended = 0
        val end: () -> Unit = { ended++; holder.session.end() }
        holder.attachFlow(end)
        holder.addPhoto()
        holder.setBusy(true)
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.checkInactivity()
        assertEquals(1, ended)
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun aShortPauseDuringACountdownKeepsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.setBusy(true)
        holder.checkInactivity()
        clock += 5_000
        holder.touch()
        holder.checkInactivity()
        assertEquals(1, holder.session.photos.value.size)
    }

    @Test fun aLongSleepWithoutPhotosEndsNothingAndDoesNotHitTheNextPhoto() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.setBusy(true)
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.checkInactivity()
        assertEquals(0, ended)
        holder.addPhoto()
        holder.checkInactivity()
        assertEquals(0, ended)
        assertEquals(1, holder.session.photos.value.size)
    }

    @Test fun aSleepThatEndsWithBusyClearedStillEndsTheSession() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.setBusy(true)
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.setBusy(false)
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun aSleepThatEndsWithTheFlowDetachedStillEndsTheSession() {
        val holder = timedHolder()
        val end = holder.attachEndingFlow()
        holder.addPhoto()
        holder.setBusy(true)
        holder.checkInactivity()
        clock += 10 * 60_000
        holder.detachFlow(end)
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun aJumpBeforeTheBoothTurnedBusyIsNoSleepDuringACountdown() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.addPhoto()
        holder.checkInactivity()
        clock += 60_000
        holder.setBusy(true)
        holder.checkInactivity()
        assertEquals(1, holder.session.photos.value.size)
    }

    @Test fun theSleepRuleStartsAboveThirtySeconds() {
        fun photosAfterJump(ms: Long): Int {
            val holder = timedHolder()
            holder.attachEndingFlow()
            holder.addPhoto()
            holder.setBusy(true)
            holder.checkInactivity()
            clock += ms
            holder.checkInactivity()
            return holder.session.photos.value.size
        }
        assertEquals(1, photosAfterJump(30_000))
        assertEquals(0, photosAfterJump(30_001))
    }

    // I3: quitting the app wipes the session; the composed booth may already be gone or on another thread.

    @Test fun quittingEndsTheSessionDirectlyAndEmptiesTheFolder() {
        val holder = timedHolder()
        holder.attachFlow { } // a booth whose screen can no longer reset
        holder.addPhoto()
        holder.addPhoto()
        holder.endSessionOnQuit()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(folderIsEmpty())
    }

    @Test fun aPhotoDevelopingWhenTheAppQuitsIsRefused() {
        val holder = timedHolder()
        val epoch = holder.session.epoch
        holder.endSessionOnQuit()
        val (f, t) = holder.store.save("late", byteArrayOf(1), byteArrayOf(2))!!
        assertTrue(!holder.session.add(SessionPhoto("late", PhotoBoothMode.SINGLE, f, t, 1, 1, 0L), epoch))
        assertTrue(folderIsEmpty())
    }

    // M2: the loop only runs while there is something to expire.

    @Test fun theLoopStaysQuietWithoutPhotosAndTicksWithThem() = runBlocking {
        val holder = timedHolder()
        val ticks = AtomicInteger()
        val loop = launch(Dispatchers.Default) {
            holder.runInactivityLoop(periodMs = 5, wait = { ticks.incrementAndGet(); delay(it) })
        }
        suspend fun waitUntilTicksReach(target: Int, what: String) {
            withTimeout(5_000) { while (ticks.get() < target) delay(5) }
            assertTrue(ticks.get() >= target, what)
        }
        delay(100)
        val idleTicks = ticks.get()
        assertTrue(idleTicks <= 1, "an empty booth ticked $idleTicks times")
        holder.addPhoto()
        waitUntilTicksReach(idleTicks + 10, "a session with photos did not tick")
        holder.session.end()
        delay(50)
        val afterEnd = ticks.get()
        delay(100)
        assertTrue(ticks.get() - afterEnd <= 1, "the loop kept ticking after the session ended")
        holder.setBusy(true)
        waitUntilTicksReach(afterEnd + 10, "a busy booth did not tick")
        loop.cancelAndJoin()
    }

    @Test fun theLoopTicksWhileBusyAndExpiresASessionOnItsOwn() = runBlocking {
        val holder = timedHolder()
        holder.addPhoto()
        val loop = launch(Dispatchers.Default) { holder.runInactivityLoop(periodMs = 5) }
        delay(50)
        clock += holder.inactivity.timeoutMs + 1
        var waited = 0
        while (holder.session.photos.value.isNotEmpty() && waited < 2_000) { delay(10); waited += 10 }
        assertTrue(holder.session.photos.value.isEmpty())
        loop.cancelAndJoin()
    }

    // A booth that a group touched without taking a photo goes back to its first state after the same delay.

    @Test fun aTouchedBoothWithoutPhotosResetsAfterTheDelay() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.touch()
        clock += holder.inactivity.timeoutMs - 1_000
        holder.checkInactivity()
        assertEquals(0, ended)
        clock += 1_001
        holder.checkInactivity()
        assertEquals(1, ended)
    }

    @Test fun theirTouchesKeepAPhotolessBoothAsItIs() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.touch()
        repeat(5) {
            clock += holder.inactivity.timeoutMs - 1_000
            holder.touch()
        }
        holder.checkInactivity()
        assertEquals(0, ended)
    }

    @Test fun aResetBoothStaysQuietUntilTheNextTouch() {
        val holder = timedHolder()
        holder.attachEndingFlow()
        holder.touch()
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        val epoch = holder.session.epoch
        clock += holder.inactivity.timeoutMs * 5
        holder.checkInactivity()
        assertEquals(epoch, holder.session.epoch)
    }

    @Test fun theBoothShownAgainIsNoVisit() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.arrive()
        clock += holder.inactivity.timeoutMs * 2
        holder.checkInactivity()
        assertEquals(0, ended)
    }

    @Test fun aPhotolessBoothShowsNoBanner() {
        val holder = timedHolder()
        holder.attachFlow { }
        holder.touch()
        clock += holder.inactivity.timeoutMs - 30_000
        holder.checkInactivity()
        assertNull(holder.bannerSecondsLeft.value)
    }

    @Test fun theLoopResetsATouchedBoothOnItsOwn() = runBlocking {
        val holder = timedHolder()
        holder.attachEndingFlow()
        val epoch = holder.session.epoch
        val loop = launch(Dispatchers.Default) { holder.runInactivityLoop(periodMs = 5) }
        delay(50)
        holder.touch()
        delay(50)
        clock += holder.inactivity.timeoutMs + 1
        var waited = 0
        while (holder.session.epoch == epoch && waited < 2_000) { delay(10); waited += 10 }
        assertEquals(epoch + 1, holder.session.epoch)
        loop.cancelAndJoin()
    }
}
