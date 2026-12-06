package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoBoothGalleryModelTest {
    private val zone: ZoneId = ZoneId.of("Europe/Zurich")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun photo(n: Int, takenAt: Long) = PhotoBoothPhotoRecord(
        id = "p".padEnd(20, '0') + ('a' + n),
        takenAtMillis = takenAt,
        mode = "single",
        look = "x",
        width = 1200,
        height = 1600,
        sizeBytes = 1000,
        openUntil = 0,
        createdAtMillis = takenAt,
    )

    @Test
    fun photosAreGroupedByLocalDayNewestFirst() {
        // 23:30 in Zurich on the 5th is already the 5th at 22:30 UTC; 00:30 on the 6th is the 5th at 23:30 UTC.
        val lateOn5 = photo(0, at(2026, 12, 5, 23, 30))
        val earlyOn6 = photo(1, at(2026, 12, 6, 0, 30))
        val eveningOn5 = photo(2, at(2026, 12, 5, 20, 0))
        val on4 = photo(3, at(2026, 12, 4, 21, 0))

        val days = PhotoBoothGalleryModel().days(listOf(eveningOn5, on4, earlyOn6, lateOn5), zone)

        assertEquals(listOf(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 4)), days.map { it.date })
        assertEquals(listOf(earlyOn6), days[0].photos)
        assertEquals(listOf(lateOn5, eveningOn5), days[1].photos)
        assertEquals(listOf(on4), days[2].photos)
    }

    @Test
    fun twentyOneSelectedPhotosCannotMakeALink() {
        var model = PhotoBoothGalleryModel()
        assertFalse(model.canCreateLink)
        repeat(20) { model = model.toggle("id$it") }
        assertTrue(model.canCreateLink)
        model = model.toggle("id20")
        assertEquals(21, model.selected.size)
        assertFalse(model.canCreateLink)
        assertTrue(model.tooManyForLink)
        model = model.toggle("id20")
        assertTrue(model.canCreateLink)
        assertFalse(model.clear().canCreateLink)
    }

    @Test
    fun purgeCountsOnlyPhotosBeforeTheDate() {
        val cutoff = at(2026, 12, 5, 0, 0)
        val photos = listOf(
            photo(0, at(2026, 12, 4, 23, 59)),
            photo(1, at(2026, 12, 3, 12, 0)),
            photo(2, cutoff),
            photo(3, at(2026, 12, 5, 21, 0)),
        )
        val model = PhotoBoothGalleryModel()
        assertEquals(2, model.purgeCount(photos, cutoff))
        assertEquals(0, model.purgeCount(photos, at(2026, 12, 1, 0, 0)))
        assertEquals(cutoff, PhotoBoothGalleryModel.startOfDay(LocalDate.of(2026, 12, 5), zone))
    }

    @Test
    fun selectingADayTogglesAllItsPhotos() {
        val a = photo(0, at(2026, 12, 5, 21, 0))
        val b = photo(1, at(2026, 12, 5, 22, 0))
        val other = photo(2, at(2026, 12, 4, 22, 0))
        val start = PhotoBoothGalleryModel()
        val day = start.days(listOf(a, b, other), zone).first { it.date == LocalDate.of(2026, 12, 5) }

        // One of the day's photos already chosen: the day fills up.
        val partly = start.toggle(a.id).toggle(other.id)
        val full = partly.selectDay(day)
        assertEquals(setOf(a.id, b.id, other.id), full.selected)
        assertTrue(full.isDaySelected(day))

        // The whole day chosen: the day empties, the other days are kept.
        val emptied = full.selectDay(day)
        assertEquals(setOf(other.id), emptied.selected)
        assertFalse(emptied.isDaySelected(day))
    }

    @Test
    fun keepOnlyForgetsPhotosThatAreGone() {
        val model = PhotoBoothGalleryModel(setOf("a", "b", "c"))
        assertEquals(setOf("a", "c"), model.keepOnly(setOf("a", "c", "d")).selected)
        assertTrue(model.keepOnly(setOf("a", "b", "c", "d")) === model)
    }

    private val link = PhotoBoothLinkRecord("L".repeat(24), PhotoBoothShare.STATUS_OPEN, 0, 1, "b", emptyList(), null)

    private suspend fun PhotoBoothAdminRunner.idle() = withTimeout(5_000) {
        state.first { !it.deleting && it.closingId == null }
    }

    @Test
    fun aSecondDeleteWhileOneRunsIsRefusedAndTheFirstFailuresSurvive() = runBlocking<Unit> {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val runner = PhotoBoothAdminRunner(
            scope = CoroutineScope(SupervisorJob()),
            deletePhotos = { ids ->
                calls++
                release.await()
                AdminBatch(done = ids.size - 1, failed = 1)
            },
            closeLink = { CloseOutcome(true, 0) },
        )
        assertTrue(runner.delete(listOf("a", "b", "c")))
        withTimeout(5_000) { runner.state.first { it.deleting } }
        assertFalse(runner.delete(listOf("d")))
        release.complete(Unit)
        val end = runner.idle()
        assertEquals(1, calls)
        assertEquals(1, end.failedDeletes)
        // A later run adds its failures to the ones still shown.
        assertTrue(runner.delete(listOf("e", "f")))
        assertEquals(2, runner.idle().failedDeletes)
    }

    @Test
    fun aRunWhoseCallerIsCancelledStillEndsAndResetsTheFlag() = runBlocking<Unit> {
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Collection<String>>()
        val runner = PhotoBoothAdminRunner(
            scope = CoroutineScope(SupervisorJob()),
            deletePhotos = { ids ->
                release.await()
                finished.complete(ids)
                AdminBatch(ids.size, 0)
            },
            closeLink = { CloseOutcome(true, 0) },
        )
        val page = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        page.launch { runner.delete(listOf("a", "b")) }.join()
        page.cancel()
        release.complete(Unit)
        assertEquals(listOf("a", "b"), withTimeout(5_000) { finished.await() }.toList())
        assertFalse(runner.idle().deleting)
    }

    @Test
    fun aSecondCloseWhileOneIsBusyIsRefused() = runBlocking<Unit> {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val runner = PhotoBoothAdminRunner(
            scope = CoroutineScope(SupervisorJob()),
            deletePhotos = { AdminBatch(it.size, 0) },
            closeLink = {
                calls++
                release.await()
                CloseOutcome(linkClosed = true, photosLeftOpen = 2)
            },
        )
        assertTrue(runner.close(link))
        assertEquals(link.id, runner.state.value.closingId)
        assertFalse(runner.close(link.copy(id = "M".repeat(24))))
        release.complete(Unit)
        val end = runner.idle()
        assertEquals(1, calls)
        assertEquals(AdminCloseProblem.PhotosLeftOpen(link, 2), end.closeProblem)
    }
}
