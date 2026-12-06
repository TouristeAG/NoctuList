package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.photobooth.share.PhotoBoothLinkDoc
import com.eventmanager.app.photobooth.share.PhotoBoothLinkPhoto
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.photobooth.share.ShareFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

data class AdminBatch(val done: Int, val failed: Int)

/** [photosLeftOpen]: photos whose files could not be updated (counted only when the link itself was closed). */
data class CloseOutcome(val linkClosed: Boolean, val photosLeftOpen: Int)

sealed interface AdminLinkOutcome {
    data class Ready(val linkId: String, val url: String, val expiresAtMillis: Long, val photoCount: Int) : AdminLinkOutcome
    data class Failed(val reason: ShareFailure) : AdminLinkOutcome
}

/**
 * Admin side of the shared photos: list, delete, close a link, create a link over stored photos. The files carry
 * the `openUntil` the Storage rules check, so every change of an end time goes to the two files first and to the
 * record after: a failure then leaves the photo as it was, never half closed on the record side only.
 */
class PhotoBoothAdmin(
    private val gateway: FirestoreGateway,
    private val storage: PhotoBoothAdminStorage,
    private val orgId: String,
    private val now: () -> Long,
    private val newLinkId: () -> String,
    private val linkUrl: (String) -> String,
    private val orgName: () -> String,
) {
    /** Live lists of the records. Both callbacks get the whole list each time something changes. */
    fun watch(
        onPhotos: suspend (List<PhotoBoothPhotoRecord>) -> Unit,
        onLinks: suspend (List<PhotoBoothLinkRecord>) -> Unit,
    ): AutoCloseable {
        val photos = gateway.listenCollection(orgId, PhotoBoothShare.PHOTOS_COLLECTION) { docs ->
            onPhotos(docs.mapNotNull { (id, map) -> PhotoBoothPhotoRecord.fromMap(id, map) })
        }
        val links = gateway.listenCollection(orgId, PhotoBoothShare.LINKS_COLLECTION) { docs ->
            onLinks(docs.mapNotNull { (id, map) -> PhotoBoothLinkRecord.fromMap(id, map) })
        }
        return AutoCloseable {
            photos?.close()
            links?.close()
        }
    }

    /** For each photo the two files first and the record last, so a failure leaves the photo visible for another try. */
    suspend fun deletePhotos(ids: Collection<String>): AdminBatch {
        var done = 0
        var failed = 0
        for (id in ids) {
            val ok = attempt {
                if (!storage.delete(id)) return@attempt false
                gateway.deleteDocument(orgId, PhotoBoothShare.PHOTOS_COLLECTION, id)
                true
            }
            if (ok == true) done++ else failed++
        }
        return AdminBatch(done, failed)
    }

    /**
     * The link is written first, so its page closes even when the rest fails. A photo that no other open link
     * contains is closed; one that another open link contains stays open until the latest end of those links.
     * Whether those links are open is judged with the device's clock: when Storage refuses that end (it is already
     * past for the server), the photo is closed instead. Only a refusal does that: after a failure that says
     * nothing (the network, the session) the photo is left as it was and counted as not closed, so a passing fault
     * never takes a photo away from a link that is still open. Once the link is closed the photos are reset to the end,
     * even if the caller is cancelled meanwhile. The outcome says whether the link write worked and how many photos
     * could not be closed.
     */
    suspend fun closeLink(link: PhotoBoothLinkRecord, allLinks: List<PhotoBoothLinkRecord>): CloseOutcome {
        val at = now()
        val closed = attempt {
            gateway.setPlainDocument(
                orgId, PhotoBoothShare.LINKS_COLLECTION, link.id,
                mapOf("status" to PhotoBoothShare.STATUS_CLOSED, "closedAtMillis" to firestoreMillis(at)),
                merge = true,
            )
            true
        }
        if (closed != true) return CloseOutcome(false, 0)
        val others = allLinks.filter { it.id != link.id && it.isOpen(at) }
        var leftOpen = 0
        withContext(NonCancellable) {
            for (photo in link.photos) {
                var latest = others.filter { o -> o.photos.any { it.id == photo.id } }.maxOfOrNull { it.expiresAtMillis }
                var result = attempt { storage.setOpenUntil(photo.id, latest?.toString() ?: "0") }
                if (result == OpenUntilResult.REFUSED && latest != null) {
                    // The device's clock may be behind: an end the server sees as past is refused. Closed is safe.
                    latest = null
                    result = attempt { storage.setOpenUntil(photo.id, "0") }
                }
                if (result != OpenUntilResult.DONE) {
                    leftOpen++
                    continue
                }
                val end = latest
                attempt {
                    gateway.setPlainDocument(
                        orgId, PhotoBoothShare.PHOTOS_COLLECTION, photo.id,
                        if (end == null) mapOf("openUntil" to firestoreMillis(0), "closedAtMillis" to firestoreMillis(at))
                        else mapOf("openUntil" to firestoreMillis(end)),
                        merge = true,
                    )
                }
            }
        }
        return CloseOutcome(true, leftOpen)
    }

    /**
     * A new link over stored photos; the photos that end earlier than the link are extended first, the link comes
     * last. On any failure, or a cancellation, every photo already extended goes back to what it was (its previous
     * end when still in the future, otherwise closed), so a failed call never leaves a photo open without a link.
     * The link names the bucket that holds the photos; when it cannot be told, nothing is written.
     */
    suspend fun createLink(photos: List<PhotoBoothPhotoRecord>, lifetimeHours: Int): AdminLinkOutcome {
        val unique = photos.distinctBy { it.id }
        if (unique.isEmpty()) return AdminLinkOutcome.Failed(ShareFailure.NOTHING_SELECTED)
        if (unique.size > PhotoBoothShare.MAX_PHOTOS_PER_LINK) return AdminLinkOutcome.Failed(ShareFailure.TOO_MANY)
        if (lifetimeHours !in LINK_HOUR_CHOICES) return AdminLinkOutcome.Failed(ShareFailure.OFFLINE)
        val bucket = try {
            storage.bucketFor(unique.map { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return AdminLinkOutcome.Failed(ShareFailure.OFFLINE)
        val at = now()
        val end = at + lifetimeHours * HOUR_MS
        var denied = false
        val linkId = newLinkId()
        val extended = mutableListOf<PhotoBoothPhotoRecord>()
        val written = try {
            attempt({ denied = true }) {
                for (photo in unique) {
                    if (photo.openUntil >= end) continue
                    // Recorded before the write: one file may be extended while the other fails, and both must go back.
                    extended += photo
                    if (storage.setOpenUntil(photo.id, end.toString()) != OpenUntilResult.DONE) return@attempt false
                    gateway.setPlainDocument(
                        orgId, PhotoBoothShare.PHOTOS_COLLECTION, photo.id,
                        mapOf("openUntil" to firestoreMillis(end)),
                        merge = true,
                    )
                }
                val doc = PhotoBoothLinkDoc(
                    createdAtMillis = at,
                    expiresAtMillis = end,
                    bucket = bucket,
                    orgName = orgName(),
                    photos = unique.map { PhotoBoothLinkPhoto(it.id, it.width, it.height) },
                )
                gateway.setPlainDocument(orgId, PhotoBoothShare.LINKS_COLLECTION, linkId, doc.toFirestoreMap(), merge = false)
                true
            }
        } catch (e: CancellationException) {
            restore(extended, at)
            throw e
        }
        if (written == true) return AdminLinkOutcome.Ready(linkId, linkUrl(linkId), end, unique.size)
        restore(extended, at)
        return AdminLinkOutcome.Failed(if (denied) ShareFailure.DENIED else ShareFailure.OFFLINE)
    }

    /**
     * Best effort, files first and the record after; each photo is tried whatever happened to the others. Runs to
     * its end even when the caller is cancelled.
     */
    private suspend fun restore(extended: List<PhotoBoothPhotoRecord>, at: Long) = withContext(NonCancellable) {
        for (photo in extended) {
            val back = if (photo.openUntil > at) photo.openUntil else 0L
            val filesDone = attempt { storage.setOpenUntil(photo.id, back.toString()) } == OpenUntilResult.DONE
            if (!filesDone) continue
            attempt {
                gateway.setPlainDocument(
                    orgId, PhotoBoothShare.PHOTOS_COLLECTION, photo.id,
                    mapOf("openUntil" to firestoreMillis(back)),
                    merge = true,
                )
            }
        }
    }

    private suspend fun <T> attempt(onDenied: () -> Unit = {}, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (isFirestorePermissionDenied(e)) onDenied()
        null
    }

    companion object {
        /** Same list as `PhotoBoothConfig.LINK_HOUR_CHOICES` (settings task); repeated so this class stands alone. */
        internal val LINK_HOUR_CHOICES = listOf(1, 3, 6, 12, 24, 48, 72, 168)
        private const val HOUR_MS = 3_600_000L

        /** Photos taken strictly before [cutoffMillis]. */
        fun olderThan(photos: List<PhotoBoothPhotoRecord>, cutoffMillis: Long): List<PhotoBoothPhotoRecord> =
            photos.filter { it.takenAtMillis < cutoffMillis }
    }
}
