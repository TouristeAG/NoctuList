package com.eventmanager.app.data.remote

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class StorageMultipartBody(val contentType: String, val bytes: ByteArray)

/**
 * Cache-Control of every booth upload: no shared cache may keep a photo, and a browser keeps no copy on disk, so a
 * photo is only ever served while the Storage rules still allow it.
 */
const val PHOTO_BOOTH_CACHE_CONTROL = "private, max-age=0, no-store"

/**
 * Body of a Firebase Storage REST upload that sets the object's metadata in the same request
 * (`X-Goog-Upload-Protocol: multipart`): a JSON part, then the JPEG part.
 * Throws [IllegalArgumentException] if [boundary] occurs in the JSON or in the JPEG; the caller picks another one.
 */
fun storageMultipartBody(
    objectName: String,
    jpegBytes: ByteArray,
    customMetadata: Map<String, String>,
    contentDisposition: String?,
    boundary: String,
): StorageMultipartBody {
    require(boundary.isNotEmpty()) { "Empty multipart boundary" }
    val json = buildJsonObject {
        put("name", objectName)
        put("contentType", "image/jpeg")
        put("cacheControl", PHOTO_BOOTH_CACHE_CONTROL)
        if (contentDisposition != null) put("contentDisposition", contentDisposition)
        put("metadata", buildJsonObject { customMetadata.forEach { (k, v) -> put(k, v) } })
    }.toString().toByteArray(Charsets.UTF_8)
    val marker = boundary.toByteArray(Charsets.ISO_8859_1)
    require(!json.contains(marker) && !jpegBytes.contains(marker)) { "Multipart boundary occurs in the content" }

    val out = java.io.ByteArrayOutputStream(json.size + jpegBytes.size + 256)
    fun text(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
    text("--$boundary\r\nContent-Type: application/json; charset=utf-8\r\n\r\n")
    out.write(json)
    text("\r\n--$boundary\r\nContent-Type: image/jpeg\r\n\r\n")
    out.write(jpegBytes)
    text("\r\n--$boundary--\r\n")
    return StorageMultipartBody("multipart/related; boundary=$boundary", out.toByteArray())
}

private fun ByteArray.contains(needle: ByteArray): Boolean {
    if (needle.isEmpty() || needle.size > size) return false
    outer@ for (i in 0..size - needle.size) {
        for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
        return true
    }
    return false
}
