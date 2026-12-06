package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.photobooth.share.ShareFailure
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

/**
 * The admin page's long actions as the screen shows them. [failedDeletes] adds up until the admin dismisses it.
 * [deletesDone] counts the finished deletions and [lastDeleteFailed] is the failure count of the latest one, so the
 * page can react to an end it did not wait for. [createPhotos] are the photos of the link being made or just made,
 * [createOutcome] its result, kept until the admin closes the dialog.
 */
data class AdminRunState(
    val deleting: Boolean = false,
    val failedDeletes: Int = 0,
    val deletesDone: Int = 0,
    val lastDeleteFailed: Int = 0,
    val closingId: String? = null,
    val closeProblem: AdminCloseProblem? = null,
    val creating: Boolean = false,
    val createPhotos: List<PhotoBoothPhotoRecord> = emptyList(),
    val createOutcome: AdminLinkOutcome? = null,
)

/**
 * Runs the admin page's deletions, link closings and link creations in [scope], which outlives the page (the view
 * model's), so a tab switch or Back never stops one half-way: a creation always ends with its link written or every
 * photo put back. One of each at a time: a second call while one runs is refused (false). A creation and a closing
 * never run together either (both change the end time of the same photos). The busy flags are reset whatever
 * happens. One runner per organisation, so its results wait for the page to come back.
 */
class PhotoBoothAdminRunner(
    private val scope: CoroutineScope,
    private val deletePhotos: suspend (Collection<String>) -> AdminBatch,
    private val closeLink: suspend (PhotoBoothLinkRecord, List<PhotoBoothLinkRecord>) -> CloseOutcome,
    private val createLink: suspend (List<PhotoBoothPhotoRecord>, Int) -> AdminLinkOutcome,
    /** The site carries the download page (true), not (false) or did not answer (null). */
    private val sitePublished: suspend () -> Boolean? = { true },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Saves photos on this device; it has its own state, a save never waits for the actions above. */
    val downloads: PhotoBoothDownloadRunner? = null,
) {
    private val mutable = MutableStateFlow(AdminRunState())
    val state: StateFlow<AdminRunState> = mutable.asStateFlow()

    /** Sets [busy] on the state when it was free; false when the same kind of action already runs. */
    private fun claim(free: (AdminRunState) -> Boolean, busy: (AdminRunState) -> AdminRunState): Boolean {
        var started = false
        mutable.update { current ->
            started = free(current)
            if (started) busy(current) else current
        }
        return started
    }

    fun delete(ids: Collection<String>): Boolean {
        if (ids.isEmpty()) return false
        if (!claim({ !it.deleting }, { it.copy(deleting = true) })) return false
        val chosen = ids.toList()
        scope.launch(dispatcher) {
            var result = AdminBatch(0, chosen.size)
            try {
                result = deletePhotos(chosen)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Counted as failed; no message, it could name a photo.
            } finally {
                val failed = result.failed
                mutable.update {
                    it.copy(
                        deleting = false,
                        failedDeletes = it.failedDeletes + failed,
                        deletesDone = it.deletesDone + 1,
                        lastDeleteFailed = failed,
                    )
                }
            }
        }
        return true
    }

    /** [allLinks] is the list as the page shows it now: a photo another open link holds stays open. */
    fun close(link: PhotoBoothLinkRecord, allLinks: List<PhotoBoothLinkRecord>): Boolean {
        if (!claim({ it.closingId == null && !it.creating }, { it.copy(closingId = link.id, closeProblem = null) })) return false
        scope.launch(dispatcher) {
            var outcome = CloseOutcome(linkClosed = false, photosLeftOpen = 0)
            try {
                outcome = closeLink(link, allLinks)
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

    /**
     * A new link over [photos]. Without the site's address ([siteKnown] false), or when the site does not carry the
     * download page, nothing is written and the outcome is a refusal, as the booth's share does; a site that does not
     * answer gives the "offline" outcome.
     */
    fun create(photos: List<PhotoBoothPhotoRecord>, hours: Int, siteKnown: Boolean): Boolean {
        if (photos.isEmpty()) return false
        if (!claim({ !it.creating && it.closingId == null }, { it.copy(creating = true, createPhotos = photos, createOutcome = null) })) return false
        if (!siteKnown) {
            mutable.update { it.copy(creating = false, createOutcome = AdminLinkOutcome.Failed(ShareFailure.DENIED)) }
            return true
        }
        scope.launch(dispatcher) {
            var outcome: AdminLinkOutcome = AdminLinkOutcome.Failed(ShareFailure.OFFLINE)
            try {
                outcome = when (sitePublished()) {
                    true -> createLink(photos, hours)
                    false -> AdminLinkOutcome.Failed(ShareFailure.DENIED)
                    null -> AdminLinkOutcome.Failed(ShareFailure.OFFLINE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Reported as a failed creation.
            } finally {
                val result = outcome
                mutable.update { it.copy(creating = false, createOutcome = result) }
            }
        }
        return true
    }

    fun dismissDeleteFailures() = mutable.update { it.copy(failedDeletes = 0) }

    fun dismissCloseProblem() = mutable.update { it.copy(closeProblem = null) }

    /** The link dialog was closed: its result is forgotten. Ignored while the creation runs. */
    fun dismissCreation() = mutable.update { if (it.creating) it else it.copy(createPhotos = emptyList(), createOutcome = null) }
}
