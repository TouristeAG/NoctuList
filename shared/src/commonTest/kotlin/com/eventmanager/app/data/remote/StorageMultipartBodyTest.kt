package com.eventmanager.app.data.remote

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class StorageMultipartBodyTest {
    private val boundary = "BOUNDARY0123456789abcdef0123456"
    private val crlf = "\r\n".toByteArray(Charsets.ISO_8859_1)
    private val jpeg = ByteArray(300) { (it * 7 - 128).toByte() } + byteArrayOf(13, 10, 45, 45, 13, 10)

    private fun indexOf(hay: ByteArray, needle: ByteArray, from: Int = 0): Int {
        outer@ for (i in from..hay.size - needle.size) {
            for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private fun ascii(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    /** Splits the body into the JSON text of part one and the bytes of part two, checking the framing. */
    private fun parse(body: StorageMultipartBody): Pair<JsonObject, ByteArray> {
        val bytes = body.bytes
        val open = ascii("--$boundary\r\nContent-Type: application/json; charset=utf-8\r\n\r\n")
        assertEquals(0, indexOf(bytes, open))
        val jsonStart = open.size
        val middle = ascii("\r\n--$boundary\r\nContent-Type: image/jpeg\r\n\r\n")
        val jsonEnd = indexOf(bytes, middle, jsonStart)
        assertTrue(jsonEnd > jsonStart)
        val json = Json.parseToJsonElement(String(bytes, jsonStart, jsonEnd - jsonStart, Charsets.UTF_8)).jsonObject
        val close = ascii("\r\n--$boundary--\r\n")
        val dataStart = jsonEnd + middle.size
        val dataEnd = bytes.size - close.size
        assertContentEquals(close, bytes.copyOfRange(dataEnd, bytes.size))
        return json to bytes.copyOfRange(dataStart, dataEnd)
    }

    @Test
    fun multipartBodyCarriesMetadataThenBytes() {
        val body = storageMultipartBody(
            objectName = "orgs/o1/photoBooth/abc.jpg",
            jpegBytes = jpeg,
            customMetadata = mapOf("openUntil" to "1799999999999"),
            contentDisposition = "attachment; filename=\"a.jpg\"",
            boundary = boundary,
        )
        assertEquals("multipart/related; boundary=$boundary", body.contentType)
        val (json, data) = parse(body)
        assertEquals("orgs/o1/photoBooth/abc.jpg", json["name"]!!.jsonPrimitive.content)
        assertEquals("image/jpeg", json["contentType"]!!.jsonPrimitive.content)
        assertEquals("private, max-age=0, no-store", json["cacheControl"]!!.jsonPrimitive.content)
        assertEquals("attachment; filename=\"a.jpg\"", json["contentDisposition"]!!.jsonPrimitive.content)
        assertEquals("1799999999999", json["metadata"]!!.jsonObject["openUntil"]!!.jsonPrimitive.content)
        assertContentEquals(jpeg, data)
    }

    @Test
    fun multipartBodyOmitsDispositionForThumbnails() {
        val body = storageMultipartBody("p_t.jpg", jpeg, mapOf("openUntil" to "1"), null, boundary)
        val (json, data) = parse(body)
        assertFalse("contentDisposition" in json)
        assertContentEquals(jpeg, data)
    }

    @Test
    fun multipartBodyKeepsAQuoteInTheDispositionInsideTheJson() {
        val body = storageMultipartBody("p.jpg", jpeg, emptyMap(), "attachment; filename=\"a\"b.jpg\"", boundary)
        val (json, _) = parse(body)
        assertEquals("attachment; filename=\"a\"b.jpg\"", json["contentDisposition"]!!.jsonPrimitive.content)
    }

    @Test
    fun multipartBodyRefusesABoundaryThatOccursInTheContent() {
        assertFailsWith<IllegalArgumentException> {
            storageMultipartBody("p.jpg", ascii("xx${boundary}yy").plus(jpeg), emptyMap(), null, boundary)
        }
        assertFailsWith<IllegalArgumentException> {
            storageMultipartBody("p-$boundary.jpg", jpeg, emptyMap(), null, boundary)
        }
    }
}
