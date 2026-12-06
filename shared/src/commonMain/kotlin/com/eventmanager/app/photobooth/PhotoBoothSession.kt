package com.eventmanager.app.photobooth

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class SessionPhoto(
    val id: String,
    val mode: PhotoBoothMode,
    val file: File,
    val thumbFile: File,
    val width: Int,
    val height: Int,
    val takenAtMillis: Long,
)

/** Private on-device folder holding the photos of the current session only. */
class SessionPhotoStore(private val dir: File) {
    /** Writes both files; returns null on failure and leaves no file of this photo behind. */
    fun save(id: String, jpeg: ByteArray, thumbJpeg: ByteArray): Pair<File, File>? {
        val full = File(dir, "$id.jpg")
        val thumb = File(dir, "${id}_t.jpg")
        val fullTmp = File(dir, "$id.jpg.tmp")
        val thumbTmp = File(dir, "${id}_t.jpg.tmp")
        return try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return null
            fullTmp.writeBytes(jpeg)
            thumbTmp.writeBytes(thumbJpeg)
            if (!fullTmp.renameTo(full)) return cleanupAfterFailure(full, thumb, fullTmp, thumbTmp)
            if (!thumbTmp.renameTo(thumb)) return cleanupAfterFailure(full, thumb, fullTmp, thumbTmp)
            full to thumb
        } catch (_: Exception) {
            cleanupAfterFailure(full, thumb, fullTmp, thumbTmp)
        }
    }

    private fun cleanupAfterFailure(vararg files: File): Pair<File, File>? {
        files.forEach { runCatching { it.delete() } }
        return null
    }

    fun delete(photo: SessionPhoto) {
        runCatching { photo.file.delete() }
        runCatching { photo.thumbFile.delete() }
    }

    fun clear() = purge(dir)

    companion object {
        const val DIR_NAME = "photobooth-session"

        /** Deletes everything in the folder (also leftovers of a crashed session). */
        fun purge(dir: File) {
            dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        }
    }
}

/** One group's visit. Safe to use from the UI thread and from a saving thread. */
class PhotoBoothSession(private val store: SessionPhotoStore) {
    private val lock = Any()
    private val _photos = MutableStateFlow<List<SessionPhoto>>(emptyList())
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())

    val photos: StateFlow<List<SessionPhoto>> = _photos
    val selectedIds: StateFlow<Set<String>> = _selectedIds
    val isFull: Boolean get() = _photos.value.size >= MAX_PHOTOS

    /** Number of groups that have left; +1 at each [end]. Readable from any thread. */
    @Volatile var epoch: Int = 0
        private set

    /**
     * Adds a photo to the current group. A saving thread should read [epoch] when its shot sequence starts and
     * pass it here: a photo of a group that has already left is refused. Any refused photo has its files deleted.
     */
    fun add(photo: SessionPhoto, epoch: Int = this.epoch): Boolean = synchronized(lock) {
        if (epoch != this.epoch || _photos.value.size >= MAX_PHOTOS) {
            store.delete(photo)
            return false
        }
        _photos.value = _photos.value + photo
        true
    }

    fun discard(id: String) {
        val removed = synchronized(lock) {
            val p = _photos.value.firstOrNull { it.id == id }
            _photos.value = _photos.value.filter { it.id != id }
            _selectedIds.value = _selectedIds.value - id
            p
        }
        removed?.let { store.delete(it) }
    }

    fun toggleSelected(id: String) = synchronized(lock) {
        val s = _selectedIds.value
        _selectedIds.value = if (id in s) s - id else if (_photos.value.any { it.id == id }) s + id else s
    }

    fun end(): Unit = synchronized(lock) {
        _photos.value = emptyList()
        _selectedIds.value = emptySet()
        store.clear()
        epoch++
    }

    companion object { const val MAX_PHOTOS = 30 }
}
