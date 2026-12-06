package com.eventmanager.app.photobooth.admin

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothDownloadTest {
    private val zone: ZoneId = ZoneId.of("Europe/Zurich")

    private fun at(hour: Int, minute: Int): Long =
        ZonedDateTime.of(2026, 12, 6, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun photo(n: Int, takenAt: Long, openUntil: Long = 0) = PhotoBoothPhotoRecord(
        id = "p".padEnd(20, '0') + ('a' + n),
        takenAtMillis = takenAt,
        mode = "single",
        look = "x",
        width = 1200,
        height = 1600,
        sizeBytes = 1000,
        openUntil = openUntil,
        createdAtMillis = takenAt,
    )

    /** Keeps what was written, and refuses the ids in [refused]. */
    private class FakeSaver(private val refused: Set<String> = emptySet(), private val cancel: Boolean = false) : PhotoBoothPhotoSaver {
        val asked = mutableListOf<Pair<List<PhotoToSave>, String>>()
        val written = mutableListOf<Pair<String, Int>>()

        override suspend fun open(photos: List<PhotoToSave>, dialogTitle: String): PhotoSaveTarget? {
            asked += photos to dialogTitle
            if (cancel) return null
            return PhotoSaveTarget { photo, jpeg ->
                if (photo.id in refused) false else true.also { written += photo.name to jpeg.size }
            }
        }
    }

    private fun runner(saver: PhotoBoothPhotoSaver, bytes: suspend (String) -> ByteArray? = { ByteArray(3) }) =
        PhotoBoothDownloadRunner(CoroutineScope(SupervisorJob()), bytes, saver)

    private suspend fun PhotoBoothDownloadRunner.idle() = withTimeout(5_000) { state.first { !it.running } }

    @Test
    fun aSinglePhotoIsNamedAsAGuestDownload() {
        val plan = PhotoBoothDownload.plan(listOf(photo(0, at(23, 41))), zone)
        assertEquals(listOf("photobooth-20261206-2341-1.jpg"), plan.map { it.name })
        assertEquals(at(23, 41), plan.single().takenAtMillis)
    }

    @Test
    fun severalPhotosGoOldestFirstEachOnceUnderItsOwnName() {
        val late = photo(0, at(23, 41))
        val early = photo(1, at(21, 5))
        // Two photos of the same minute must not share a name.
        val sameMinute = photo(2, at(23, 41) + 20_000)

        val plan = PhotoBoothDownload.plan(listOf(late, early, sameMinute, late), zone)

        assertEquals(listOf(early.id, late.id, sameMinute.id), plan.map { it.id })
        assertEquals(
            listOf("photobooth-20261206-2105-1.jpg", "photobooth-20261206-2341-2.jpg", "photobooth-20261206-2341-3.jpg"),
            plan.map { it.name },
        )
    }

    @Test
    fun aTakenNameGetsTheFirstFreeSuffixBeforeItsExtension() {
        val name = "photobooth-20261206-2341-1.jpg"
        assertEquals(name, PhotoBoothDownload.freeName(name) { false })
        assertEquals("photobooth-20261206-2341-1 (2).jpg", PhotoBoothDownload.freeName(name) { it == name })
        val taken = setOf(name, "photobooth-20261206-2341-1 (2).jpg", "photobooth-20261206-2341-1 (3).jpg")
        assertEquals("photobooth-20261206-2341-1 (4).jpg", PhotoBoothDownload.freeName(name) { it in taken })
        assertEquals("photo (2)", PhotoBoothDownload.freeName("photo") { it == "photo" })
    }

    @Test
    fun everyPhotoSavedEndsWithTheirCount() = runBlocking<Unit> {
        val saver = FakeSaver()
        val read = mutableListOf<String>()
        val runner = runner(saver) { id -> read += id; ByteArray(7) }
        val photos = listOf(photo(0, at(22, 0)), photo(1, at(21, 0)), photo(2, at(23, 0)))

        assertTrue(runner.start(photos, zone, "Folder"))
        val end = runner.idle()

        assertEquals(DownloadOutcome.Saved(3), end.outcome)
        assertEquals(1, end.ended)
        assertEquals(listOf(photos[1].id, photos[0].id, photos[2].id), read)
        assertEquals(listOf("Folder"), saver.asked.map { it.second })
        assertEquals(3, saver.written.size)
        assertTrue(saver.written.all { it.second == 7 })
    }

    @Test
    fun aPhotoWhoseLinkIsClosedIsSavedLikeAnyOther() = runBlocking<Unit> {
        // openUntil 0 is a closed photo: the save reads through the admin storage, which does not look at it.
        val saver = FakeSaver()
        val runner = runner(saver)
        assertTrue(runner.start(listOf(photo(0, at(22, 0), openUntil = 0)), zone, "Save"))
        assertEquals(DownloadOutcome.Saved(1), runner.idle().outcome)
    }

    @Test
    fun unreadableAndUnwritablePhotosAreCountedAndTheOthersSaved() = runBlocking<Unit> {
        val photos = (0..3).map { photo(it, at(20, it)) }
        val saver = FakeSaver(refused = setOf(photos[1].id))
        val runner = runner(saver) { id ->
            when (id) {
                photos[2].id -> null
                photos[3].id -> throw IllegalStateException("network")
                else -> ByteArray(1)
            }
        }

        assertTrue(runner.start(photos, zone, "Folder"))

        assertEquals(DownloadOutcome.Failed(failed = 3, saved = 1), runner.idle().outcome)
        assertEquals(listOf("photobooth-20261206-2000-1.jpg"), saver.written.map { it.first })
    }

    @Test
    fun aSaverThatBreaksEndsAsAFailureAndFreesTheButton() = runBlocking<Unit> {
        val runner = runner(PhotoBoothPhotoSaver { _, _ -> throw IllegalStateException("no window") })
        assertTrue(runner.start(listOf(photo(0, at(20, 0)), photo(1, at(20, 1))), zone, "Folder"))
        val end = runner.idle()
        assertFalse(end.running)
        assertEquals(DownloadOutcome.Failed(failed = 2, saved = 0), end.outcome)
    }

    @Test
    fun givingUpInTheWindowLeavesNoMessageAndReadsNothing() = runBlocking<Unit> {
        var reads = 0
        val runner = runner(FakeSaver(cancel = true)) { reads++; ByteArray(1) }
        assertTrue(runner.start(listOf(photo(0, at(20, 0))), zone, "Save"))
        val end = runner.idle()
        assertNull(end.outcome)
        assertEquals(0, end.ended)
        assertEquals(0, reads)
    }

    @Test
    fun aSecondSaveWhileOneRunsIsRefusedAndTheProgressIsShown() = runBlocking<Unit> {
        val release = CompletableDeferred<Unit>()
        val photos = (0..2).map { photo(it, at(20, it)) }
        var reads = 0
        val runner = runner(FakeSaver()) {
            if (++reads == 2) release.await()
            ByteArray(1)
        }

        assertTrue(runner.start(photos, zone, "Folder"))
        val midway = withTimeout(5_000) { runner.state.first { it.done == 1 } }
        assertTrue(midway.running)
        assertEquals(3, midway.total)
        assertFalse(runner.start(listOf(photos[0]), zone, "Save"))
        // Neither a dismissal nor a refused permission touches a save that runs.
        runner.dismiss()
        runner.permissionRefused()
        assertTrue(runner.state.value.running)
        assertNull(runner.state.value.outcome)
        release.complete(Unit)

        val end = runner.idle()
        assertEquals(DownloadOutcome.Saved(3), end.outcome)
        assertEquals(0, end.total)
    }

    @Test
    fun anOutcomeIsForgottenWhenDismissedOrWhenANewSaveStarts() = runBlocking<Unit> {
        val runner = runner(FakeSaver())
        assertFalse(runner.start(emptyList(), zone, "Save"))
        runner.permissionRefused()
        assertEquals(DownloadOutcome.NoPermission, runner.state.value.outcome)
        assertEquals(1, runner.state.value.ended)
        runner.dismiss()
        assertNull(runner.state.value.outcome)

        runner.permissionRefused()
        assertTrue(runner.start(listOf(photo(0, at(20, 0))), zone, "Save"))
        val end = runner.idle()
        assertEquals(DownloadOutcome.Saved(1), end.outcome)
        assertEquals(3, end.ended)
    }
}
