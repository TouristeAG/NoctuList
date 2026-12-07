package com.eventmanager.app.data.remote

import com.eventmanager.app.photobooth.admin.StorageObjectState
import com.eventmanager.app.platform.PlatformContext
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal actual suspend fun firebaseStoragePutJpeg(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    platformContext: PlatformContext?,
): String? = withContext(Dispatchers.IO) {
    if (jpegBytes.isEmpty() || path.isBlank() || bucket.isBlank()) {
        error("Missing image, path, or Storage bucket")
    }
    val storage = storageForBucket(bucket)
    val ref = storage.getReference(path)
    val metadata = StorageMetadata.Builder()
        .setContentType("image/jpeg")
        .build()
    ref.putBytes(jpegBytes, metadata).awaitStorage()
    ref.downloadUrl.awaitStorage().toString().takeIf { it.isNotBlank() }
        ?: error("Storage upload succeeded but no download URL was returned")
}

internal actual suspend fun firebaseStorageDeleteObject(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): Boolean = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext false
    runCatching {
        storageForBucket(bucket).getReference(path).delete().awaitStorage()
        true
    }.getOrElse { e ->
        val message = e.message.orEmpty().lowercase()
        "object does not exist" in message || "not found" in message || "404" in message
    }
}

internal actual suspend fun firebaseStorageGetBytes(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
    maxBytes: Long,
    quiet: Boolean,
): ByteArray? = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext null
    val fromSdk = runCatching {
        storageForBucket(bucket).getReference(path).getBytes(maxBytes).awaitStorage()
    }.onFailure { e ->
        if (quiet) println("PhotoBooth read failed (${e.javaClass.simpleName})")
        else println("Profile photo Storage SDK download failed ($bucket/$path): ${e.message}")
    }.getOrNull()?.takeIf { it.isNotEmpty() }
    if (fromSdk != null) return@withContext fromSdk
    val token = androidFirebaseIdToken() ?: return@withContext null
    firebaseStorageDownloadJpegRest(bucket, path, token, quiet)
}

private suspend fun androidFirebaseIdToken(): String? {
    val gitlive = runCatching { Firebase.auth.currentUser?.getIdToken(false) }.getOrNull()
    if (!gitlive.isNullOrBlank()) return gitlive
    val nativeUser = FirebaseAuth.getInstance().currentUser ?: return null
    return runCatching { nativeUser.getIdToken(false).awaitStorage().token }.getOrNull()
        ?.takeIf { it.isNotBlank() }
}

private fun storageForBucket(bucket: String): FirebaseStorage {
    val normalized = normalizeFirebaseStorageBucket(bucket)
    val app = FirebaseApp.getInstance()
    return FirebaseStorage.getInstance(app, "gs://$normalized")
}

private suspend fun <T> Task<T>.awaitStorage(): T =
    suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                @Suppress("UNCHECKED_CAST")
                cont.resume(task.result as T)
            } else {
                cont.resumeWithException(
                    task.exception ?: RuntimeException("Firebase Storage task failed"),
                )
            }
        }
    }

internal actual suspend fun firebaseStoragePutJpegWithMetadata(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    customMetadata: Map<String, String>,
    contentDisposition: String?,
    platformContext: PlatformContext?,
): StoragePutResult = withContext(Dispatchers.IO) {
    if (jpegBytes.isEmpty() || path.isBlank() || bucket.isBlank()) return@withContext StoragePutResult.FAILED
    try {
        val builder = StorageMetadata.Builder().setContentType("image/jpeg").setCacheControl(PHOTO_BOOTH_CACHE_CONTROL)
        customMetadata.forEach { (k, v) -> builder.setCustomMetadata(k, v) }
        if (contentDisposition != null) builder.setContentDisposition(contentDisposition)
        storageForBucket(bucket).getReference(path).putBytes(jpegBytes, builder.build()).awaitStorage()
        StoragePutResult.OK
    } catch (e: CancellationException) {
        throw e
    } catch (e: StorageException) {
        val denied = e.errorCode == StorageException.ERROR_NOT_AUTHORIZED ||
            e.errorCode == StorageException.ERROR_NOT_AUTHENTICATED
        println("PhotoBooth upload failed (${if (denied) "denied" else "code ${e.errorCode}"})")
        if (denied) StoragePutResult.DENIED else StoragePutResult.FAILED
    } catch (e: Exception) {
        println("PhotoBooth upload failed (${e.javaClass.simpleName})")
        StoragePutResult.FAILED
    }
}

private fun storageStateOf(e: Exception): StorageObjectState {
    if (e is StorageException) {
        return when (e.errorCode) {
            StorageException.ERROR_OBJECT_NOT_FOUND -> StorageObjectState.MISSING
            StorageException.ERROR_NOT_AUTHORIZED, StorageException.ERROR_NOT_AUTHENTICATED -> StorageObjectState.DENIED
            else -> StorageObjectState.FAILED
        }
    }
    return StorageObjectState.FAILED
}

internal actual suspend fun firebaseStorageSetOpenUntil(
    bucket: String,
    path: String,
    openUntil: String,
    platformContext: PlatformContext?,
): StorageObjectState = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext StorageObjectState.FAILED
    try {
        // Only the custom metadata goes out: the rules refuse an update that changes the content.
        val metadata = StorageMetadata.Builder().setCustomMetadata("openUntil", openUntil).build()
        storageForBucket(bucket).getReference(path).updateMetadata(metadata).awaitStorage()
        StorageObjectState.EXISTS
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        storageStateOf(e).also { println("PhotoBooth metadata update failed ($it)") }
    }
}

internal actual suspend fun firebaseStorageObjectState(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): StorageObjectState = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext StorageObjectState.FAILED
    try {
        storageForBucket(bucket).getReference(path).metadata.awaitStorage()
        StorageObjectState.EXISTS
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        storageStateOf(e)
    }
}
