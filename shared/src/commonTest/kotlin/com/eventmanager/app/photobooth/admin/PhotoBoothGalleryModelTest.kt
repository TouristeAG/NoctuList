package com.eventmanager.app.photobooth.admin

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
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
}
