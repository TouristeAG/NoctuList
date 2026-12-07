package com.eventmanager.app.data.remote

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.photobooth.admin.StorageObjectState
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * GitLive JVM Storage is a stub ([Data] has no payload). Upload via Firebase Storage REST
 * using a refreshed Firebase Auth id token.
 */
internal actual suspend fun firebaseStoragePutJpeg(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    platformContext: PlatformContext?,
): String? = withContext(Dispatchers.IO) {
    val token = desktopFirebaseIdToken(platformContext)
        ?: error("Not signed in to Firebase (missing id token)")
    val encodedName = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val uploadUrl = URL(
        "https://firebasestorage.googleapis.com/v0/b/$bucket/o?uploadType=media&name=$encodedName",
    )
    val uploadConn = (uploadUrl.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setFixedLengthStreamingMode(jpegBytes.size)
        setRequestProperty("Authorization", "Bearer $token")
        setRequestProperty("Content-Type", "image/jpeg")
        connectTimeout = 30_000
        readTimeout = 60_000
    }
    try {
        uploadConn.outputStream.use { it.write(jpegBytes) }
        val code = uploadConn.responseCode
        val body = storageHttpBody(uploadConn)
        if (code !in 200..299) {
            error("Storage upload HTTP $code: ${body.take(300)}")
        }
        desktopStorageDownloadUrlFromUploadBody(bucket, path, body)
            ?: desktopStorageDownloadUrl(bucket, path, token)
            ?: error("Storage upload succeeded but no download URL was returned")
    } finally {
        uploadConn.disconnect()
    }
}

internal actual suspend fun firebaseStorageDeleteObject(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): Boolean = withContext(Dispatchers.IO) {
    val token = desktopFirebaseIdToken(platformContext) ?: return@withContext false
    val encodedPath = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val url = URL("https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "DELETE"
        setRequestProperty("Authorization", "Bearer $token")
        connectTimeout = 20_000
        readTimeout = 20_000
    }
    try {
        val code = conn.responseCode
        code in 200..299 || code == 404
    } finally {
        conn.disconnect()
    }
}

private fun desktopFirebaseIdToken(platformContext: PlatformContext?): String? {
    val apiKey = platformContext?.let { SettingsManager(it).getFirebaseApiKey() }.orEmpty()
    return DesktopFirebaseGoogleRestSignIn.idTokenForApi(apiKey)
}

private fun storageHttpBody(conn: HttpURLConnection): String {
    val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
    return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
}

private fun desktopStorageDownloadUrlFromUploadBody(bucket: String, path: String, body: String): String? {
    if (body.isBlank()) return null
    val downloadToken = runCatching {
        Json { ignoreUnknownKeys = true }
            .parseToJsonElement(body)
            .jsonObject["downloadTokens"]
            ?.jsonPrimitive
            ?.contentOrNull
            ?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: return null
    val encodedPath = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    return "https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath?alt=media&token=$downloadToken"
}

private fun desktopStorageDownloadUrl(bucket: String, path: String, token: String): String? {
    val encodedPath = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val url = URL("https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        setRequestProperty("Authorization", "Bearer $token")
        connectTimeout = 20_000
        readTimeout = 20_000
    }
    return try {
        if (conn.responseCode !in 200..299) return null
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        desktopStorageDownloadUrlFromUploadBody(bucket, path, body)
    } finally {
        conn.disconnect()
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
    val token = desktopFirebaseIdToken(platformContext) ?: return@withContext null
    firebaseStorageDownloadJpegRest(bucket, path, token, quiet)
}

/**
 * Multipart upload (object data and metadata in one request). Only the HTTP status is read: the response body
 * carries a download token, which this path never keeps, parses or logs.
 */
internal actual suspend fun firebaseStoragePutJpegWithMetadata(
    bucket: String,
    path: String,
    jpegBytes: ByteArray,
    customMetadata: Map<String, String>,
    contentDisposition: String?,
    platformContext: PlatformContext?,
): StoragePutResult = withContext(Dispatchers.IO) {
    if (jpegBytes.isEmpty() || path.isBlank() || bucket.isBlank()) return@withContext StoragePutResult.FAILED
    val token = desktopFirebaseIdToken(platformContext)
        ?: return@withContext StoragePutResult.DENIED.also { println("PhotoBooth upload failed (not signed in)") }
    val body = storageMultipartBody(
        objectName = path,
        jpegBytes = jpegBytes,
        customMetadata = customMetadata,
        contentDisposition = contentDisposition,
        boundary = "nl" + UUID.randomUUID().toString().replace("-", ""),
    )
    val encodedName = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val conn = (URL("https://firebasestorage.googleapis.com/v0/b/$bucket/o?name=$encodedName").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setFixedLengthStreamingMode(body.bytes.size)
        setRequestProperty("X-Goog-Upload-Protocol", "multipart")
        setRequestProperty("Authorization", "Firebase $token")
        setRequestProperty("Content-Type", body.contentType)
        connectTimeout = 30_000
        readTimeout = 60_000
    }
    try {
        conn.outputStream.use { it.write(body.bytes) }
        val code = conn.responseCode
        when (code) {
            in 200..299 -> StoragePutResult.OK
            401, 403 -> StoragePutResult.DENIED.also { println("PhotoBooth upload failed (HTTP $code)") }
            else -> StoragePutResult.FAILED.also { println("PhotoBooth upload failed (HTTP $code)") }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("PhotoBooth upload failed (${e.javaClass.simpleName})")
        StoragePutResult.FAILED
    } finally {
        conn.disconnect()
    }
}

private fun desktopStorageStateOf(code: Int): StorageObjectState = when (code) {
    in 200..299 -> StorageObjectState.EXISTS
    404 -> StorageObjectState.MISSING
    401, 403 -> StorageObjectState.DENIED
    else -> StorageObjectState.FAILED
}

/** PATCH of the object resource with the custom metadata only. The response body (it may carry a token) is not read. */
internal actual suspend fun firebaseStorageSetOpenUntil(
    bucket: String,
    path: String,
    openUntil: String,
    platformContext: PlatformContext?,
): StorageObjectState = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext StorageObjectState.FAILED
    val token = desktopFirebaseIdToken(platformContext)
        ?: return@withContext StorageObjectState.DENIED.also { println("PhotoBooth metadata update failed (not signed in)") }
    val encodedPath = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val payload = Json.encodeToString(
        JsonObject.serializer(),
        JsonObject(mapOf("metadata" to JsonObject(mapOf("openUntil" to JsonPrimitive(openUntil))))),
    ).toByteArray(Charsets.UTF_8)
    try {
        // HttpURLConnection cannot send PATCH; the JDK client can.
        val request = java.net.http.HttpRequest.newBuilder(
            java.net.URI("https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath"),
        )
            .timeout(java.time.Duration.ofSeconds(20))
            .header("Authorization", "Firebase $token")
            .header("Content-Type", "application/json; charset=utf-8")
            .method("PATCH", java.net.http.HttpRequest.BodyPublishers.ofByteArray(payload))
            .build()
        val code = java.net.http.HttpClient.newHttpClient()
            .send(request, java.net.http.HttpResponse.BodyHandlers.discarding())
            .statusCode()
        desktopStorageStateOf(code).also {
            if (it != StorageObjectState.EXISTS) println("PhotoBooth metadata update failed ($it)")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("PhotoBooth metadata update failed (${e.javaClass.simpleName})")
        StorageObjectState.FAILED
    }
}

internal actual suspend fun firebaseStorageObjectState(
    bucket: String,
    path: String,
    platformContext: PlatformContext?,
): StorageObjectState = withContext(Dispatchers.IO) {
    if (path.isBlank() || bucket.isBlank()) return@withContext StorageObjectState.FAILED
    // No token means no question was asked: not an answer of the rules (the service panel would read "to publish").
    val token = desktopFirebaseIdToken(platformContext) ?: return@withContext StorageObjectState.FAILED
    val encodedPath = URLEncoder.encode(path, Charsets.UTF_8).replace("+", "%20")
    val conn = (URL("https://firebasestorage.googleapis.com/v0/b/$bucket/o/$encodedPath").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        setRequestProperty("Authorization", "Firebase $token")
        connectTimeout = 20_000
        readTimeout = 20_000
    }
    try {
        desktopStorageStateOf(conn.responseCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        StorageObjectState.FAILED
    } finally {
        conn.disconnect()
    }
}
