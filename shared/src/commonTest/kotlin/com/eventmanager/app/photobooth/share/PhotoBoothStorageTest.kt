package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.StoragePutResult
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.platform.AppStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.assertFailsWith

class PhotoBoothStorageTest {
    private class Call(val bucket: String, val path: String, val bytes: ByteArray, val meta: Map<String, String>, val disposition: String?)

    private val calls = mutableListOf<Call>()
    private val bytes = byteArrayOf(1, 2, 3)

    private fun settings(bucket: String = "stored.example", project: String = "proj"): SettingsManager {
        val values = mutableMapOf<String, Any>()
        return SettingsManager(MapStorage(values)).also {
            it.setFirebaseStorageBucket(bucket)
            it.setFirebaseProjectId(project)
        }
    }

    private fun storage(answers: Map<String, StoragePutResult>, s: SettingsManager = settings()) =
        FirebasePhotoBoothStorage(null, s) { bucket, path, b, meta, disp ->
            calls += Call(bucket, path, b, meta, disp)
            answers[bucket] ?: StoragePutResult.FAILED
        }

    @Test
    fun putSendsOpenUntilAndAttachmentName() = runBlocking {
        val out = storage(mapOf("stored.example" to StoragePutResult.OK))
            .put("orgs/o/photoBooth/x.jpg", bytes, 1799999999999L, "NoctuList-20261205.jpg")
        assertEquals(PhotoBoothPutOutcome.Stored("stored.example"), out)
        val c = calls.single()
        assertEquals("orgs/o/photoBooth/x.jpg", c.path)
        assertEquals(mapOf("openUntil" to "1799999999999"), c.meta)
        assertEquals("attachment; filename=\"NoctuList-20261205.jpg\"", c.disposition)
        assertEquals(bytes.toList(), c.bytes.toList())
    }

    @Test
    fun putSendsNoDispositionWithoutAName() = runBlocking {
        storage(mapOf("stored.example" to StoragePutResult.OK)).put("p_t.jpg", bytes, 5L, null)
        assertNull(calls.single().disposition)
    }

    @Test
    fun putCleansTheAttachmentName() = runBlocking {
        storage(mapOf("stored.example" to StoragePutResult.OK)).put("p.jpg", bytes, 5L, "a\"b\r\nc d/é.jpg")
        assertEquals("attachment; filename=\"abcd.jpg\"", calls.single().disposition)
    }

    @Test
    fun putStopsAtTheFirstBucketThatAccepts() = runBlocking {
        val out = storage(
            mapOf("stored.example" to StoragePutResult.FAILED, "proj.firebasestorage.app" to StoragePutResult.OK),
        ).put("p.jpg", bytes, 5L, null)
        assertEquals(PhotoBoothPutOutcome.Stored("proj.firebasestorage.app"), out)
        assertEquals(listOf("stored.example", "proj.firebasestorage.app"), calls.map { it.bucket })
    }

    @Test
    fun theFirstUploadThatWorksStoresTheBucket() = runBlocking {
        val s = settings(bucket = "")
        storage(mapOf("proj.appspot.com" to StoragePutResult.OK), s).put("p.jpg", bytes, 5L, null)
        assertEquals("proj.appspot.com", s.getFirebaseStorageBucket())
    }

    @Test
    fun aFailedUploadStoresNoBucket() = runBlocking {
        val s = settings(bucket = "")
        storage(mapOf("proj.firebasestorage.app" to StoragePutResult.DENIED), s).put("p.jpg", bytes, 5L, null)
        assertEquals("", s.getFirebaseStorageBucket())
    }

    @Test
    fun aStoredBucketIsNotReplacedByAnUpload() = runBlocking {
        val s = settings()
        storage(mapOf("proj.firebasestorage.app" to StoragePutResult.OK), s).put("p.jpg", bytes, 5L, null)
        assertEquals("stored.example", s.getFirebaseStorageBucket())
    }

    @Test
    fun putReportsARefusalWithoutTryingFurther() = runBlocking {
        val out = storage(mapOf("stored.example" to StoragePutResult.DENIED)).put("p.jpg", bytes, 5L, null)
        assertEquals(PhotoBoothPutOutcome.Denied, out)
        assertEquals(1, calls.size)
    }

    @Test
    fun putFailsWhenEveryBucketFails() = runBlocking {
        assertEquals(PhotoBoothPutOutcome.Failed, storage(emptyMap()).put("p.jpg", bytes, 5L, null))
        assertEquals(3, calls.size)
    }

    @Test
    fun putFailsWithoutAnyBucket() = runBlocking {
        val out = storage(emptyMap(), settings(bucket = "", project = "")).put("p.jpg", bytes, 5L, null)
        assertEquals(PhotoBoothPutOutcome.Failed, out)
        assertEquals(0, calls.size)
    }

    @Test
    fun putTurnsAnExceptionIntoFailedButKeepsCancellation() = runBlocking {
        val boom = FirebasePhotoBoothStorage(null, settings()) { _, _, _, _, _ -> error("boom") }
        assertEquals(PhotoBoothPutOutcome.Failed, boom.put("p.jpg", bytes, 5L, null))
        val cancelled = FirebasePhotoBoothStorage(null, settings()) { _, _, _, _, _ -> throw CancellationException("x") }
        assertFailsWith<CancellationException> { cancelled.put("p.jpg", bytes, 5L, null) }
        Unit
    }

    @Test
    fun putIsPausedByTheUpdateLock() = runBlocking {
        val field = RequiredUpdateLock::class.java.getDeclaredField("_engaged").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = field.get(null) as kotlinx.coroutines.flow.MutableStateFlow<Boolean>
        val before = flow.value
        try {
            RequiredUpdateLock.engage()
            val out = storage(mapOf("stored.example" to StoragePutResult.OK)).put("p.jpg", bytes, 5L, null)
            assertEquals(PhotoBoothPutOutcome.Paused, out)
            assertEquals(0, calls.size)
        } finally {
            flow.value = before
        }
    }
}

private class MapStorage(private val values: MutableMap<String, Any>) : AppStorage {
    override fun getString(key: String, default: String): String = values[key] as? String ?: default
    override fun putString(key: String, value: String) { values[key] = value }
    override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    override fun getInt(key: String, default: Int): Int = values[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { values[key] = value }
    override fun getLong(key: String, default: Long): Long = values[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { values[key] = value }
    override fun getFloat(key: String, default: Float): Float = values[key] as? Float ?: default
    override fun putFloat(key: String, value: Float) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
    override fun contains(key: String): Boolean = values.containsKey(key)

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, default: Set<String>): Set<String> = values[key] as? Set<String> ?: default
    override fun putStringSet(key: String, value: Set<String>) { values[key] = value }
    override fun clear() { values.clear() }
}
