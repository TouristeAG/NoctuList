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

internal expect suspend fun firebaseStorageGetBytes(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): ByteArray?

enum class StoragePutResult { OK, DENIED, FAILED }

/**
 * Uploads one JPEG with custom metadata and an optional Content-Disposition. Never asks for or builds a token address.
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
