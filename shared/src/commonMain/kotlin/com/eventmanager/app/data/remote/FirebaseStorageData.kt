package com.eventmanager.app.data.remote

import com.eventmanager.app.platform.PlatformContext

internal expect suspend fun firebaseStoragePutJpeg(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    platformContext: PlatformContext?,
): String?

internal expect suspend fun firebaseStorageDeleteObject(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): Boolean

internal const val PROFILE_PHOTO_READ_MAX_BYTES = 5L * 1024 * 1024

/**
 * Reads one object; [maxBytes] caps the read where the platform needs a cap (the Android SDK). With [quiet] nothing
 * but a status code or an exception class name is logged (no bucket, path or id): the PhotoBooth admin read.
 */
internal expect suspend fun firebaseStorageGetBytes(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
    maxBytes: Long = PROFILE_PHOTO_READ_MAX_BYTES,
    quiet: Boolean = false,
): ByteArray?

enum class StoragePutResult { OK, DENIED, FAILED }

/**
 * Uploads one JPEG with custom metadata, an optional Content-Disposition and [PHOTO_BOOTH_CACHE_CONTROL]. Never asks
 * for or builds a token address.
 * Returns [StoragePutResult.DENIED] when the Storage rules or the sign-in refuse it; other failures are
 * [StoragePutResult.FAILED]. Cancellation is rethrown.
 */
internal expect suspend fun firebaseStoragePutJpegWithMetadata(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    customMetadata: Map<String, String>,
    contentDisposition: String?,
    platformContext: PlatformContext?,
): StoragePutResult

/**
 * Admin only: sets the custom metadata `openUntil` of an existing object and nothing else (the content is not sent
 * again; the Storage rules refuse a changed one). Result: [com.eventmanager.app.photobooth.admin.StorageObjectState.EXISTS]
 * when it was set, MISSING for a missing object, DENIED for 401 or 403, FAILED otherwise. Cancellation is rethrown.
 */
internal expect suspend fun firebaseStorageSetOpenUntil(
    bucket: String,
    path: String,
    openUntil: String,
    platformContext: PlatformContext?,
): com.eventmanager.app.photobooth.admin.StorageObjectState

/** Reads the metadata of an object to learn whether it exists (EXISTS, MISSING, DENIED, FAILED). Never reads a token. */
internal expect suspend fun firebaseStorageObjectState(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): com.eventmanager.app.photobooth.admin.StorageObjectState
