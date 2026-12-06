package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.data.remote.FirebaseBootstrap
import com.eventmanager.app.data.remote.FirebaseOptionsReader
import com.eventmanager.app.data.remote.firebaseStorageBucketCandidates
import com.eventmanager.app.data.remote.firebaseStorageDeleteObject
import com.eventmanager.app.data.remote.firebaseStorageGetBytes
import com.eventmanager.app.data.remote.firebaseStorageObjectState
import com.eventmanager.app.data.remote.firebaseStorageSetOpenUntil
import com.eventmanager.app.data.remote.normalizeFirebaseStorageBucket
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CancellationException

enum class StorageObjectState { EXISTS, MISSING, DENIED, FAILED }

/**
 * What became of a new end on the two files of a photo. [REFUSED]: Storage answered and did not take it (its
 * rules said no, or neither file is there). [FAILED]: no answer to rely on (network, no session, no known bucket).
 */
enum class OpenUntilResult { DONE, REFUSED, FAILED }

/** Admin view of the stored files of the photos. Never throws (except cancellation); never builds a token address. */
interface PhotoBoothAdminStorage {
    suspend fun thumbBytes(photoId: String): ByteArray?
    suspend fun photoBytes(photoId: String): ByteArray?

    /** Deletes both files of the photo; a missing file counts as deleted. */
    suspend fun delete(photoId: String): Boolean

    /** Sets the `openUntil` metadata of both files; "0" closes them. Only [OpenUntilResult.DONE] changed both. */
    suspend fun setOpenUntil(photoId: String, value: String): OpenUntilResult

    suspend fun state(path: String): StorageObjectState

    /** The bucket that holds the photos, found with the help of [photoIds] if needed; null when it cannot be told. */
    suspend fun bucketFor(photoIds: Collection<String>): String?
}

/** Largest full-size photo the admin reads (the upload rule refuses 12 MiB and more). */
internal const val PHOTO_READ_MAX_BYTES = 12L * 1024 * 1024

/**
 * Talks to one bucket only, settled once and kept for the life of this object: the stored bucket of the
 * organisation's set-up; without one, the candidate where a photo of the organisation is found. Before it is
 * settled the photo reads try each candidate (a file read there settles it); a write, a state or a new link
 * with no settled bucket fails, instead of trusting the answer of a bucket that may not exist. A bucket settled by
 * a file is saved when none is stored, so the next start knows it at once.
 */
class FirebasePhotoBoothAdminStorage(
    private val platformContext: PlatformContext?,
    private val settingsManager: SettingsManager?,
    private val orgId: String,
    /** Tests: the candidates and the stored bucket ("" when none). */
    private val bucketList: (() -> List<String>)? = null,
    private val storedBucket: (() -> String)? = null,
    private val setMetadata: suspend (bucket: String, path: String, value: String) -> StorageObjectState =
        { bucket, path, value -> firebaseStorageSetOpenUntil(bucket, path, value, platformContext) },
    private val objectState: suspend (bucket: String, path: String) -> StorageObjectState =
        { bucket, path -> firebaseStorageObjectState(bucket, path, platformContext) },
    private val deleteObject: suspend (bucket: String, path: String) -> Boolean =
        { bucket, path -> firebaseStorageDeleteObject(bucket, path, platformContext) },
    private val getBytes: suspend (bucket: String, path: String) -> ByteArray? =
        { bucket, path -> firebaseStorageGetBytes(bucket, path, platformContext, PHOTO_READ_MAX_BYTES, quiet = true) },
    private val remember: (bucket: String) -> Unit = { settingsManager?.rememberFirebaseStorageBucket(it) },
) : PhotoBoothAdminStorage {
    @Volatile private var settled: String? = null

    /** A file of the organisation was found in [bucket]: it is the bucket of the photos, now and after a restart. */
    private fun settle(bucket: String) {
        if (settled == bucket) return
        settled = bucket
        try {
            remember(bucket)
        } catch (_: Exception) {
        }
    }

    private fun candidates(): List<String> {
        bucketList?.let { return it() }
        val settings = settingsManager ?: return emptyList()
        val context = platformContext
        if (context != null) FirebaseBootstrap.ensureInitialized(context, FirebaseOptionsReader.fromSettings(settings))
        return firebaseStorageBucketCandidates(settings.getFirebaseStorageBucket(), settings.getFirebaseProjectId())
    }

    private fun stored(): String {
        storedBucket?.let { return normalizeFirebaseStorageBucket(it()) }
        return normalizeFirebaseStorageBucket(settingsManager?.getFirebaseStorageBucket().orEmpty())
    }

    /** The settled bucket, or the stored one (which then settles it). */
    private fun known(): String? {
        settled?.let { return it }
        return stored().ifBlank { null }?.also { settled = it }
    }

    /** Settles the bucket on the candidate where one of the files of [photoId] exists. */
    private suspend fun resolve(photoId: String): String? {
        known()?.let { return it }
        for (bucket in candidates()) {
            for (path in listOf(PhotoBoothShare.photoPath(orgId, photoId), PhotoBoothShare.thumbPath(orgId, photoId))) {
                if (stateIn(bucket, path) == StorageObjectState.EXISTS) {
                    settle(bucket)
                    return bucket
                }
            }
        }
        return null
    }

    override suspend fun bucketFor(photoIds: Collection<String>): String? {
        known()?.let { return it }
        for (id in photoIds) resolve(id)?.let { return it }
        return null
    }

    override suspend fun thumbBytes(photoId: String): ByteArray? = bytes(PhotoBoothShare.thumbPath(orgId, photoId))

    override suspend fun photoBytes(photoId: String): ByteArray? = bytes(PhotoBoothShare.photoPath(orgId, photoId))

    private suspend fun bytes(path: String): ByteArray? {
        val known = known()
        for (bucket in if (known != null) listOf(known) else candidates()) {
            val result = try {
                getBytes(bucket, path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (result != null) {
                // The file was read there: this is the bucket of the photos.
                settle(bucket)
                return result
            }
        }
        return null
    }

    override suspend fun delete(photoId: String): Boolean {
        val bucket = resolve(photoId) ?: return false
        return bothFiles(photoId) { path ->
            // A delete answers "gone" for a file that was never there, so the file's state is asked first.
            when (stateIn(bucket, path)) {
                StorageObjectState.EXISTS -> try {
                    deleteObject(bucket, path)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
                StorageObjectState.MISSING -> true
                else -> false
            }
        }
    }

    override suspend fun setOpenUntil(photoId: String, value: String): OpenUntilResult {
        val bucket = resolve(photoId) ?: return OpenUntilResult.FAILED
        val answers = mutableListOf<StorageObjectState>()
        val done = bothFiles(photoId) { path ->
            val result = try {
                setMetadata(bucket, path, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StorageObjectState.FAILED
            }
            answers += result
            when (result) {
                StorageObjectState.EXISTS -> true
                // A file that is not there is already closed; it cannot be extended.
                StorageObjectState.MISSING -> value == "0"
                else -> false
            }
        }
        return when {
            done -> OpenUntilResult.DONE
            // The rules said no to this end, or there is no file left to give it to: Storage has answered.
            StorageObjectState.DENIED in answers || answers.all { it == StorageObjectState.MISSING } -> OpenUntilResult.REFUSED
            else -> OpenUntilResult.FAILED
        }
    }

    /**
     * The full-size file first, then the thumbnail, and the thumbnail is attempted whatever the first result: a
     * half-done close must never leave the full file open because the thumbnail was reached first.
     */
    private suspend fun bothFiles(photoId: String, act: suspend (String) -> Boolean): Boolean {
        val full = act(PhotoBoothShare.photoPath(orgId, photoId))
        val thumb = act(PhotoBoothShare.thumbPath(orgId, photoId))
        return full && thumb
    }

    private suspend fun stateIn(bucket: String, path: String): StorageObjectState = try {
        objectState(bucket, path)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        StorageObjectState.FAILED
    }

    /** The state in the settled bucket; unknown (FAILED) while no bucket is settled. */
    override suspend fun state(path: String): StorageObjectState {
        val bucket = known() ?: return StorageObjectState.FAILED
        return stateIn(bucket, path)
    }
}
