package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The photos taken on one local day, newest first. */
data class GalleryDay(val date: LocalDate, val photos: List<PhotoBoothPhotoRecord>)

/**
 * The admin gallery without its screen: the days, and the photos chosen in the selection mode. Immutable: every
 * change of the selection gives a new model.
 */
data class PhotoBoothGalleryModel(val selected: Set<String> = emptySet()) {
    /** Groups [photos] by the day they were taken in [zone]; the newest day first, the newest photo first in each. */
    fun days(photos: List<PhotoBoothPhotoRecord>, zone: ZoneId): List<GalleryDay> =
        photos
            .sortedByDescending { it.takenAtMillis }
            .groupBy { Instant.ofEpochMilli(it.takenAtMillis).atZone(zone).toLocalDate() }
            .map { (date, list) -> GalleryDay(date, list) }
            .sortedByDescending { it.date }

    fun toggle(id: String): PhotoBoothGalleryModel =
        copy(selected = if (id in selected) selected - id else selected + id)

    fun clear(): PhotoBoothGalleryModel = copy(selected = emptySet())

    fun isDaySelected(day: GalleryDay): Boolean = day.photos.isNotEmpty() && day.photos.all { it.id in selected }

    /** Chooses every photo of [day]; when they all were chosen already, lets them all go. */
    fun selectDay(day: GalleryDay): PhotoBoothGalleryModel {
        val ids = day.photos.map { it.id }.toSet()
        return copy(selected = if (isDaySelected(day)) selected - ids else selected + ids)
    }

    /** Forgets the chosen photos that are no longer in the gallery (deleted here or on another device). */
    fun keepOnly(existing: Set<String>): PhotoBoothGalleryModel =
        if (selected.all { it in existing }) this else copy(selected = selected intersect existing)

    val tooManyForLink: Boolean get() = selected.size > PhotoBoothShare.MAX_PHOTOS_PER_LINK

    /** A link holds 1 to [PhotoBoothShare.MAX_PHOTOS_PER_LINK] photos. */
    val canCreateLink: Boolean get() = selected.isNotEmpty() && !tooManyForLink

    /** How many photos "delete before" would remove: those taken strictly before [cutoffMillis]. */
    fun purgeCount(photos: List<PhotoBoothPhotoRecord>, cutoffMillis: Long): Int =
        PhotoBoothAdmin.olderThan(photos, cutoffMillis).size

    companion object {
        /** The first instant of [date] in [zone]: "before the 5th" means taken before the 5th began. */
        fun startOfDay(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
