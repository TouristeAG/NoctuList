package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.data.remote.FirebaseBootstrap
import com.eventmanager.app.data.remote.FirebaseOptionsReader
import com.eventmanager.app.data.remote.firebaseStorageBucketCandidates
import com.eventmanager.app.data.remote.firebaseStorageDeleteObject
import com.eventmanager.app.data.remote.firebaseStorageGetBytes
import com.eventmanager.app.data.remote.firebaseStorageObjectState
import com.eventmanager.app.data.remote.firebaseStorageSetOpenUntil
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CancellationException

enum class StorageObjectState { EXISTS, MISSING, DENIED, FAILED }

/** Admin view of the stored files of the photos. Never throws (except cancellation); never builds a token address. */
interface PhotoBoothAdminStorage {
    suspend fun thumbBytes(photoId: String): ByteArray?
    suspend fun photoBytes(photoId: String): ByteArray?

    /** Deletes both files of the photo; a missing file counts as deleted. */
    suspend fun delete(photoId: String): Boolean

    /** Sets the `openUntil` metadata of both files; "0" closes them. */
    suspend fun setOpenUntil(photoId: String, value: String): Boolean

    suspend fun state(path: String): StorageObjectState
}

/** Largest full-size photo the admin reads (the upload rule refuses 12 MiB and more). */
internal const val PHOTO_READ_MAX_BYTES = 12L * 1024 * 1024

class FirebasePhotoBoothAdminStorage(
    private val platformContext: PlatformContext?,
    private val settingsManager: SettingsManager?,
    private val orgId: String,
    private val bucketList: (() -> List<String>)? = null,
    private val setMetadata: suspend (bucket: String, path: String, value: String) -> StorageObjectState =
        { bucket, path, value -> firebaseStorageSetOpenUntil(bucket, path, value, platformContext) },
) : PhotoBoothAdminStorage {
    private var known: String? = null

    private fun buckets(): List<String> {
        bucketList?.let { return it() }
        val settings = settingsManager ?: return emptyList()
        val context = platformContext
        if (context != null) FirebaseBootstrap.ensureInitialized(context, FirebaseOptionsReader.fromSettings(settings))
        val all = firebaseStorageBucketCandidates(settings.getFirebaseStorageBucket(), settings.getFirebaseProjectId())
        val first = known
        return if (first != null && first in all) listOf(first) + (all - first) else all
    }

    private suspend fun <T : Any> firstAnswer(block: suspend (String) -> T?): T? {
        for (bucket in buckets()) {
            val result = try {
                block(bucket)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (result != null) {
                known = bucket
                return result
            }
        }
        return null
    }

    override suspend fun thumbBytes(photoId: String): ByteArray? = bytes(PhotoBoothShare.thumbPath(orgId, photoId))

    override suspend fun photoBytes(photoId: String): ByteArray? = bytes(PhotoBoothShare.photoPath(orgId, photoId))

    private suspend fun bytes(path: String): ByteArray? =
        firstAnswer { firebaseStorageGetBytes(it, path, platformContext, PHOTO_READ_MAX_BYTES, quiet = true) }

    override suspend fun delete(photoId: String): Boolean = bothFiles(photoId) { path ->
        // A delete on the wrong bucket also answers "gone", so the bucket that holds the file is found first.
        var unsure = false
        for (bucket in buckets()) {
            when (stateIn(bucket, path)) {
                StorageObjectState.EXISTS -> {
                    val ok = try {
                        firebaseStorageDeleteObject(bucket, path, platformContext)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    if (ok) known = bucket
                    return@bothFiles ok
                }
                StorageObjectState.MISSING -> Unit
                else -> unsure = true
            }
        }
        !unsure
    }

    override suspend fun setOpenUntil(photoId: String, value: String): Boolean = bothFiles(photoId) { path ->
        var unsure = false
        for (bucket in buckets()) {
            val result = try {
                setMetadata(bucket, path, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StorageObjectState.FAILED
            }
            when (result) {
                StorageObjectState.EXISTS -> { known = bucket; return@bothFiles true }
                StorageObjectState.MISSING -> Unit
                else -> unsure = true
            }
        }
        // A file that is nowhere is already closed; it cannot be extended.
        !unsure && value == "0"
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
        firebaseStorageObjectState(bucket, path, platformContext)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        StorageObjectState.FAILED
    }

    override suspend fun state(path: String): StorageObjectState {
        var denied = false
        var failed = false
        for (bucket in buckets()) {
            when (stateIn(bucket, path)) {
                StorageObjectState.EXISTS -> { known = bucket; return StorageObjectState.EXISTS }
                StorageObjectState.DENIED -> denied = true
                StorageObjectState.FAILED -> failed = true
                StorageObjectState.MISSING -> Unit
            }
        }
        return when {
            denied -> StorageObjectState.DENIED
            failed -> StorageObjectState.FAILED
            else -> StorageObjectState.MISSING
        }
    }
}
