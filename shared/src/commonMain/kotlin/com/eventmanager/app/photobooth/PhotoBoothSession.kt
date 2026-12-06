package com.eventmanager.app.photobooth

import com.eventmanager.app.data.sync.AppLogger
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
    /** The [PhotoBoothAppearance] the photo was taken with, encoded. */
    val look: String = "",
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
        val left = listOf(photo.file, photo.thumbFile).count { f -> !runCatching { f.delete() || !f.exists() }.getOrDefault(false) }
        // Never the path or the name: one count, so a file that stays on the device can be noticed afterwards.
        if (left > 0) AppLogger.w(LOG_TAG, "Session photo delete failed: $left file(s) left")
    }

    fun clear() = purge(dir)

    companion object {
        const val DIR_NAME = "photobooth-session"
        private const val LOG_TAG = "PhotoBooth"

        /**
         * Deletes everything in the folder (also leftovers of a crashed session). What could not be deleted is
         * logged as a count and tried again at the next end of session, which purges the whole folder.
         */
        fun purge(dir: File) {
            val left = dir.listFiles()?.count { !runCatching { it.deleteRecursively() }.getOrDefault(false) } ?: 0
            if (left > 0) AppLogger.w(LOG_TAG, "Session folder purge failed: $left item(s) left")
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

    private val _epochs = MutableStateFlow(0)

    /** Number of groups that have left; +1 at each [end]. Readable from any thread. */
    val epoch: Int get() = _epochs.value

    /** [epoch] as a flow, for a screen that must drop what it shows of the group before. */
    val epochs: StateFlow<Int> = _epochs

    private val _visited = MutableStateFlow(false)

    /**
     * True once the group touched the booth, photos or not: from then on something of theirs may be on screen (a
     * camera, a format, the open camera cards), so the inactivity clock runs. Cleared by [end].
     */
    val visited: StateFlow<Boolean> = _visited

    fun noteVisit() { if (!_visited.value) _visited.value = true }

    private var _retrieved = false

    /** True once a link of this group was shown: its photos are out. Cleared by [end]. */
    val retrieved: Boolean get() = synchronized(lock) { _retrieved }

    /** The group was shown a link. Refused (false) when [epoch] is stale. */
    fun noteRetrieved(epoch: Int): Boolean = synchronized(lock) {
        if (epoch != this.epoch) return false
        _retrieved = true
        true
    }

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

    private val uploaded = LinkedHashMap<String, String>()
    private var _shareExpiresAtMillis: Long? = null
    private var _shareBucket: String? = null

    /** Session photo id -> upload id, for the photos whose record, thumbnail and photo are all up. */
    val uploadedIds: Map<String, String> get() = synchronized(lock) { LinkedHashMap(uploaded) }

    /** End time of every link of this session, fixed by the first share (see [fixShareEnd]). */
    val shareExpiresAtMillis: Long? get() = synchronized(lock) { _shareExpiresAtMillis }

    /** Storage bucket that took the first file of this session. */
    val shareBucket: String? get() = synchronized(lock) { _shareBucket }

    /** Records a complete upload. Refused (false) when [epoch] is stale: the group has left. */
    fun markUploaded(sessionPhotoId: String, uploadId: String, epoch: Int): Boolean = synchronized(lock) {
        if (epoch != this.epoch) return false
        uploaded[sessionPhotoId] = uploadId
        useMissing += uploadId
        true
    }

    private val _useAnswer = MutableStateFlow<Boolean?>(null)
    private val useMissing = LinkedHashSet<String>()

    /**
     * What the group answered about the use of its photos: true allowed, false for the group alone, null not
     * answered yet. One answer per group, for every photo it retrieves. Cleared by [end].
     */
    val useAnswer: StateFlow<Boolean?> = _useAnswer

    /** The group answers. Refused (false) when [epoch] is stale: the answer of a group that left is never kept. */
    fun answerUse(allowed: Boolean, epoch: Int): Boolean = synchronized(lock) {
        if (epoch != this.epoch) return false
        _useAnswer.value = allowed
        true
    }

    /** Upload ids whose record does not carry the group's answer yet. */
    val uploadsWithoutUse: List<String> get() = synchronized(lock) { useMissing.toList() }

    /** The answer was written on the record of [uploadId]. */
    fun markUseRecorded(uploadId: String, epoch: Int) = synchronized(lock) {
        if (epoch == this.epoch) useMissing -= uploadId
    }

    /**
     * Fixes the end time of the session's links to [candidate] unless one is already set; returns the end time
     * in force, or null when [epoch] is stale.
     */
    fun fixShareEnd(candidate: Long, epoch: Int): Long? = synchronized(lock) {
        if (epoch != this.epoch) return null
        _shareExpiresAtMillis ?: candidate.also { _shareExpiresAtMillis = it }
    }

    /** Remembers the bucket of the first upload. Refused (false) when [epoch] is stale. */
    fun noteShareBucket(bucket: String, epoch: Int): Boolean = synchronized(lock) {
        if (epoch != this.epoch) return false
        if (_shareBucket == null) _shareBucket = bucket
        true
    }

    private var _emailsSent = 0

    /** Links sent by e-mail to this group so far. Only the count: the addresses are kept nowhere. */
    val emailsSent: Int get() = synchronized(lock) { _emailsSent }

    /** Counts one e-mail that went out. Refused (false) when [epoch] is stale: the group has left. */
    fun noteEmailSent(epoch: Int): Boolean = synchronized(lock) {
        if (epoch != this.epoch) return false
        _emailsSent++
        true
    }

    private val _chosenCamera = MutableStateFlow<String?>(null)

    /** The period camera this group picked at the booth, null for the organisation's look. Cleared by [end]. */
    val chosenCamera: StateFlow<String?> = _chosenCamera
    val chosenCameraId: String? get() = _chosenCamera.value

    /** The group's choice of camera for the photos it takes next; null goes back to the organisation's look. */
    fun chooseCamera(id: String?) = synchronized(lock) { _chosenCamera.value = id }

    fun end(): Unit = synchronized(lock) {
        _chosenCamera.value = null
        _photos.value = emptyList()
        _selectedIds.value = emptySet()
        uploaded.clear()
        useMissing.clear()
        _useAnswer.value = null
        _shareExpiresAtMillis = null
        _shareBucket = null
        _emailsSent = 0
        _retrieved = false
        _visited.value = false
        store.clear()
        _epochs.value = _epochs.value + 1
    }

    companion object { const val MAX_PHOTOS = 30 }
}

/** The cameras the guests may pick from, in the museum's order; empty when the organisation does not offer the choice. */
fun camerasOffered(config: PhotoBoothConfig): List<VintageCamera> =
    if (!config.publicChoice) emptyList() else VintageCameras.ALL.filter { it.id in config.publicCameras }

/** The look of the next photo: the group's camera while it is still offered, else the organisation's appearance. */
fun activeAppearance(config: PhotoBoothConfig, chosenCameraId: String?): PhotoBoothAppearance {
    val chosen = chosenCameraId ?: return config.appearance
    return if (camerasOffered(config).any { it.id == chosen }) PhotoBoothAppearance.Camera(chosen) else config.appearance
}
