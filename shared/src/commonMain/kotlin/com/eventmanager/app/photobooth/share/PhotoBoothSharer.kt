package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothSession
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

enum class ShareFailure { NOT_SIGNED_IN, OFFLINE, DENIED, UPDATE_REQUIRED, TOO_MANY, NOTHING_SELECTED }

sealed interface ShareOutcome {
    data class Ready(val linkId: String, val url: String, val expiresAtMillis: Long, val photoCount: Int) : ShareOutcome
    /**
     * [storageRefused]: the refusal came from a Storage upload, not from a Firestore write (the Storage rules are
     * published apart from the Firestore ones, so the booth can be half in service).
     */
    data class Failed(val reason: ShareFailure, val storageRefused: Boolean = false) : ShareOutcome
}

/**
 * Sends the selected photos of a session and creates the link to their download page.
 *
 * Per photo: the Firestore record, then the thumbnail, then the photo (the Storage rules refuse a file without
 * its record). Every upload attempt uses a fresh upload id, because the rules refuse to overwrite a file: a photo
 * that failed halfway is retried under a new id and the old record and thumbnail stay behind.
 *
 * The number in a download name is the count of photos already uploaded in the session plus one, so names are
 * unique within a session whatever the links. Nothing is sent once the session has ended, and a link written
 * while the group left is not returned.
 *
 * All links of a session end at the same time, fixed by the first share. A session cannot share past its own
 * end time (files already up carry it): such a call fails with [ShareFailure.OFFLINE]. In practice a session
 * ends after 3 minutes idle, far below the 24 hours of a link.
 */
class PhotoBoothSharer(
    private val gateway: FirestoreGateway,
    private val storage: PhotoBoothStorage,
    private val orgId: () -> String,
    private val isSignedIn: () -> Boolean,
    private val orgName: () -> String,
    private val linkUrl: (orgId: String, linkId: String) -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val newPhotoId: () -> String = NanoIdGenerator::generatePhotoBoothPhotoId,
    private val newLinkId: () -> String = NanoIdGenerator::generatePhotoBoothLinkId,
    private val readBytes: (File) -> ByteArray = { it.readBytes() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** How long the link of a session's first share lasts, read at that share. */
    private val linkLifetimeMs: () -> Long = { PhotoBoothConfig.DEFAULT.linkHours * 3_600_000L },
    /** Whether the organisation asks the group about the use of its photos; read at each share. */
    private val asksUse: () -> Boolean = { false },
) {
    private class Stop(val reason: ShareFailure, val storageRefused: Boolean = false) : Exception(null, null, false, false)

    /** [onProgress] gets (files done, files in total); two files per photo that still has to go up. */
    suspend fun share(session: PhotoBoothSession, epoch: Int, onProgress: (Int, Int) -> Unit): ShareOutcome {
        val selected = session.selectedIds.value
        val chosen = session.photos.value.filter { it.id in selected }
        if (chosen.isEmpty()) return fail(ShareFailure.NOTHING_SELECTED)
        if (chosen.size > PhotoBoothShare.MAX_PHOTOS_PER_LINK) return fail(ShareFailure.TOO_MANY)
        val org = orgId()
        if (!isSignedIn() || org.isBlank()) return fail(ShareFailure.NOT_SIGNED_IN)
        if (session.epoch != epoch) return fail(ShareFailure.OFFLINE)

        return try {
            val end = session.fixShareEnd(now() + linkLifetimeMs(), epoch) ?: return fail(ShareFailure.OFFLINE)
            if (end <= now()) return fail(ShareFailure.OFFLINE)

            val ids = LinkedHashMap(session.uploadedIds)
            val pending = chosen.filter { it.id !in ids }
            val total = pending.size * 2
            var done = 0
            onProgress(0, total)
            var bucket = session.shareBucket

            fun read(file: File): ByteArray = try {
                readBytes(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw Stop(ShareFailure.OFFLINE)
            }

            fun stillThere() { if (session.epoch != epoch) throw Stop(ShareFailure.OFFLINE) }

            suspend fun put(path: String, bytes: ByteArray, name: String?) {
                stillThere()
                val outcome = try {
                    storage.put(path, bytes, end, name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw Stop(ShareFailure.OFFLINE)
                }
                when (outcome) {
                    is PhotoBoothPutOutcome.Stored -> {
                        if (bucket != null && bucket != outcome.bucket) throw Stop(ShareFailure.OFFLINE)
                        bucket = outcome.bucket
                        if (!session.noteShareBucket(outcome.bucket, epoch)) throw Stop(ShareFailure.OFFLINE)
                    }
                    PhotoBoothPutOutcome.Denied -> throw Stop(ShareFailure.DENIED, storageRefused = true)
                    PhotoBoothPutOutcome.Paused -> throw Stop(ShareFailure.UPDATE_REQUIRED)
                    PhotoBoothPutOutcome.Failed -> throw Stop(ShareFailure.OFFLINE)
                }
                done++
                onProgress(done, total)
            }

            for (photo in pending) {
                val uploadId = newPhotoId()
                val photoBytes = read(photo.file)
                val thumbBytes = read(photo.thumbFile)
                val record = PhotoBoothPhotoDoc(
                    takenAtMillis = photo.takenAtMillis,
                    mode = photo.mode.name,
                    look = photo.look,
                    width = photo.width,
                    height = photo.height,
                    sizeBytes = photoBytes.size.toLong(),
                    openUntil = end,
                    createdAtMillis = now(),
                )
                stillThere()
                gateway.setPlainDocument(org, PhotoBoothShare.PHOTOS_COLLECTION, uploadId, record.toFirestoreMap(), merge = false)
                put(PhotoBoothShare.thumbPath(org, uploadId), thumbBytes, null)
                val index = session.uploadedIds.size + 1
                put(PhotoBoothShare.photoPath(org, uploadId), photoBytes, PhotoBoothShare.downloadName(photo.takenAtMillis, index, zone))
                if (!session.markUploaded(photo.id, uploadId, epoch)) throw Stop(ShareFailure.OFFLINE)
                ids[photo.id] = uploadId
            }

            val linkBucket = bucket ?: throw Stop(ShareFailure.OFFLINE)
            stillThere()
            if (asksUse()) recordUse(session, epoch, org)
            stillThere()
            val linkId = newLinkId()
            val link = PhotoBoothLinkDoc(
                createdAtMillis = now(),
                expiresAtMillis = end,
                bucket = linkBucket,
                orgName = orgName(),
                photos = chosen.map { PhotoBoothLinkPhoto(ids.getValue(it.id), it.width, it.height) },
            )
            gateway.setPlainDocument(org, PhotoBoothShare.LINKS_COLLECTION, linkId, link.toFirestoreMap(), merge = false)
            stillThere()
            ShareOutcome.Ready(linkId, linkUrl(org, linkId), end, chosen.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Stop) {
            ShareOutcome.Failed(e.reason, e.storageRefused)
        } catch (e: Exception) {
            fail(
                when {
                    e is RequiredUpdateLock.PausedException -> ShareFailure.UPDATE_REQUIRED
                    isFirestorePermissionDenied(e) -> ShareFailure.DENIED
                    else -> ShareFailure.OFFLINE
                },
            )
        }
    }

    /**
     * Waits for the group's answer (the question is on screen while the photos go up), then writes it on every
     * record of the session that has none. No link is given before the group answered. Rules older than 25 refuse
     * the write: the link is given all the same, and the gallery shows these photos without an answer.
     */
    private suspend fun recordUse(session: PhotoBoothSession, epoch: Int, org: String) {
        val allowed = session.useAnswer.filterNotNull().first()
        val value = if (allowed) PhotoBoothShare.USE_YES else PhotoBoothShare.USE_NO
        for (uploadId in session.uploadsWithoutUse) {
            if (session.epoch != epoch) throw Stop(ShareFailure.OFFLINE)
            try {
                gateway.setPlainDocument(org, PhotoBoothShare.PHOTOS_COLLECTION, uploadId, mapOf(PhotoBoothShare.USE_FIELD to value), merge = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e !is RequiredUpdateLock.PausedException && isFirestorePermissionDenied(e)) return
                throw e
            }
            session.markUseRecorded(uploadId, epoch)
        }
    }

    private fun fail(reason: ShareFailure) = ShareOutcome.Failed(reason)
}
