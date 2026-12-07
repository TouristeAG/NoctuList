package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.FirebaseBootstrap
import com.eventmanager.app.data.remote.FirebaseOptionsReader
import com.eventmanager.app.data.remote.StoragePutResult
import com.eventmanager.app.data.remote.firebaseStorageBucketCandidates
import com.eventmanager.app.data.remote.firebaseStoragePutJpegWithMetadata
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CancellationException

sealed interface PhotoBoothPutOutcome {
    data class Stored(val bucket: String) : PhotoBoothPutOutcome
    data object Denied : PhotoBoothPutOutcome
    data object Failed : PhotoBoothPutOutcome
    data object Paused : PhotoBoothPutOutcome
}

interface PhotoBoothStorage {
    /** Uploads one file; returns the bucket that took it, or the failure. Never throws. */
    suspend fun put(path: String, jpegBytes: ByteArray, openUntilMillis: Long, downloadName: String?): PhotoBoothPutOutcome
}

class FirebasePhotoBoothStorage(
    private val platformContext: PlatformContext?,
    private val settingsManager: SettingsManager?,
    private val put: suspend (bucket: String, path: String, bytes: ByteArray, meta: Map<String, String>, disposition: String?) -> StoragePutResult =
        { bucket, path, bytes, meta, disposition ->
            firebaseStoragePutJpegWithMetadata(bucket, path, bytes, meta, disposition, platformContext)
        },
) : PhotoBoothStorage {

    override suspend fun put(path: String, jpegBytes: ByteArray, openUntilMillis: Long, downloadName: String?): PhotoBoothPutOutcome {
        if (RequiredUpdateLock.isEngaged) return PhotoBoothPutOutcome.Paused
        val settings = settingsManager
        val context = platformContext
        if (settings != null && context != null) {
            FirebaseBootstrap.ensureInitialized(context, FirebaseOptionsReader.fromSettings(settings))
        }
        val buckets = if (settings == null) emptyList() else firebaseStorageBucketCandidates(
            storedBucket = settings.getFirebaseStorageBucket(),
            projectId = settings.getFirebaseProjectId(),
        )
        val meta = mapOf("openUntil" to openUntilMillis.toString())
        val disposition = downloadName?.let { "attachment; filename=\"${it.filter(::isNameChar)}\"" }
        for (bucket in buckets) {
            val result = try {
                put(bucket, path, jpegBytes, meta, disposition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StoragePutResult.FAILED
            }
            when (result) {
                StoragePutResult.OK -> {
                    // The upload proves the bucket: the admin page's Storage check needs its name, also after a restart.
                    settings?.rememberFirebaseStorageBucket(bucket)
                    return PhotoBoothPutOutcome.Stored(bucket)
                }
                StoragePutResult.DENIED -> return PhotoBoothPutOutcome.Denied
                StoragePutResult.FAILED -> Unit
            }
        }
        return PhotoBoothPutOutcome.Failed
    }

    private fun isNameChar(c: Char) = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '_' || c == '-'
}
