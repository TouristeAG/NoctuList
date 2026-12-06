package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

/** What went wrong with the last "close the link". */
sealed interface AdminCloseProblem {
    data object LinkNotClosed : AdminCloseProblem
    data class PhotosLeftOpen(val link: PhotoBoothLinkRecord, val count: Int) : AdminCloseProblem
}

/** The admin page's long actions as the screen shows them. [failedDeletes] adds up until the admin dismisses it. */
data class AdminRunState(
    val deleting: Boolean = false,
    val failedDeletes: Int = 0,
    val closingId: String? = null,
    val closeProblem: AdminCloseProblem? = null,
)

/**
 * Runs the admin page's deletions and link closings in [scope], which outlives the page (the view model's), so a
 * tab switch or Back never stops one half-way. One deletion and one closing at a time: a second call while one runs
 * is refused (false). The busy flags are reset whatever happens.
 */
class PhotoBoothAdminRunner(
    private val scope: CoroutineScope,
    private val deletePhotos: suspend (Collection<String>) -> AdminBatch,
    private val closeLink: suspend (PhotoBoothLinkRecord) -> CloseOutcome,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutable = MutableStateFlow(AdminRunState())
    val state: StateFlow<AdminRunState> = mutable.asStateFlow()

    /** [onDone] gets the result once the deletion has ended. */
    fun delete(ids: Collection<String>, onDone: (AdminBatch) -> Unit = {}): Boolean {
        if (ids.isEmpty()) return false
        var started = false
        mutable.update { current ->
            started = !current.deleting
            if (started) current.copy(deleting = true) else current
        }
        if (!started) return false
        val chosen = ids.toList()
        scope.launch(dispatcher) {
            var result = AdminBatch(0, chosen.size)
            try {
                result = deletePhotos(chosen)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Counted as failed below; no message, it could name a photo.
            } finally {
                val failed = result.failed
                mutable.update { it.copy(deleting = false, failedDeletes = it.failedDeletes + failed) }
            }
            onDone(result)
        }
        return true
    }

    fun close(link: PhotoBoothLinkRecord): Boolean {
        var started = false
        mutable.update { current ->
            started = current.closingId == null
            if (started) current.copy(closingId = link.id, closeProblem = null) else current
        }
        if (!started) return false
        scope.launch(dispatcher) {
            var outcome = CloseOutcome(linkClosed = false, photosLeftOpen = 0)
            try {
                outcome = closeLink(link)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Reported as a link that did not close.
            } finally {
                val problem = when {
                    !outcome.linkClosed -> AdminCloseProblem.LinkNotClosed
                    outcome.photosLeftOpen > 0 -> AdminCloseProblem.PhotosLeftOpen(link, outcome.photosLeftOpen)
                    else -> null
                }
                mutable.update { it.copy(closingId = null, closeProblem = problem) }
            }
        }
        return true
    }

    fun dismissDeleteFailures() = mutable.update { it.copy(failedDeletes = 0) }

    fun dismissCloseProblem() = mutable.update { it.copy(closeProblem = null) }
}
