package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.platform.PlatformContext
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One photo to save on this device: its stored id, the file name proposed for it, the time of the shot. */
data class PhotoToSave(val id: String, val name: String, val takenAtMillis: Long)

/** The place the admin's photos go to on this device. */
fun interface PhotoSaveTarget {
    /** Writes one JPEG; false when it could not be written. Never replaces a file the admin did not point at. */
    suspend fun save(photo: PhotoToSave, jpeg: ByteArray): Boolean
}

/** Saving photos on the device: the pictures of an Android device, a file or a folder chosen on a computer. */
fun interface PhotoBoothPhotoSaver {
    /**
     * Opens the place for [photos], asking the admin where when the device does so ([dialogTitle] heads that
     * window). Null when the admin gave up.
     */
    suspend fun open(photos: List<PhotoToSave>, dialogTitle: String): PhotoSaveTarget?
}

/** The saver of this device. */
expect fun photoBoothPhotoSaver(context: PlatformContext): PhotoBoothPhotoSaver

object PhotoBoothDownload {
    /**
     * The files to write for [photos]: the oldest first, each photo once, named as a guest's download is
     * (`photobooth-20261206-2341-1.jpg`) with its place in this save as the number, so no two share a name.
     */
    fun plan(photos: List<PhotoBoothPhotoRecord>, zone: ZoneId): List<PhotoToSave> =
        photos
            .distinctBy { it.id }
            .sortedBy { it.takenAtMillis }
            .mapIndexed { index, photo ->
                PhotoToSave(photo.id, PhotoBoothShare.downloadName(photo.takenAtMillis, index + 1, zone), photo.takenAtMillis)
            }

    /** [name] when no file has it, else the first of `name (2).jpg`, `name (3).jpg`… that is free. */
    fun freeName(name: String, taken: (String) -> Boolean): String {
        if (!taken(name)) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var n = 2
        while (taken("$stem ($n)$extension")) n++
        return "$stem ($n)$extension"
    }
}

/** How the last save ended. */
sealed interface DownloadOutcome {
    /** Every photo is on the device. */
    data class Saved(val count: Int) : DownloadOutcome

    /** [failed] photos could not be read or written; the [saved] others are on the device. */
    data class Failed(val failed: Int, val saved: Int) : DownloadOutcome

    /** The device did not let the app write its pictures. */
    data object NoPermission : DownloadOutcome
}

/**
 * The save as the gallery shows it: [done] of [total] photos handled while it runs, then [outcome] until the admin
 * dismisses it or starts another. [ended] counts the outcomes, so two equal ones in a row are told apart.
 */
data class DownloadState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val outcome: DownloadOutcome? = null,
    val ended: Int = 0,
)

/**
 * Saves photos of the admin gallery on the device, in [scope], which outlives the page (the view model's): closing
 * the large view or leaving the page never stops a save half-way, and its result waits for the page to come back.
 * One save at a time: a second call while one runs is refused (false). The full file is read through the admin
 * storage ([photoBytes]), so a photo whose link is closed is saved like any other. One photo is in memory at a time.
 */
class PhotoBoothDownloadRunner(
    private val scope: CoroutineScope,
    private val photoBytes: suspend (photoId: String) -> ByteArray?,
    private val saver: PhotoBoothPhotoSaver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutable = MutableStateFlow(DownloadState())
    val state: StateFlow<DownloadState> = mutable.asStateFlow()

    fun start(photos: List<PhotoBoothPhotoRecord>, zone: ZoneId, dialogTitle: String): Boolean {
        val plan = PhotoBoothDownload.plan(photos, zone)
        if (plan.isEmpty()) return false
        var started = false
        mutable.update { current ->
            started = !current.running
            if (started) current.copy(running = true, done = 0, total = plan.size, outcome = null) else current
        }
        if (!started) return false
        scope.launch(dispatcher) {
            // Whatever stops the save, the photos not handled count as failed and the button comes back.
            var saved = 0
            var cancelledByAdmin = false
            try {
                val target = saver.open(plan, dialogTitle)
                if (target == null) {
                    cancelledByAdmin = true
                } else {
                    for (photo in plan) {
                        if (saveOne(photo, target)) saved++
                        mutable.update { it.copy(done = it.done + 1) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Counted as failed; no message, it could name a file.
            } finally {
                val outcome = when {
                    cancelledByAdmin -> null
                    saved == plan.size -> DownloadOutcome.Saved(saved)
                    else -> DownloadOutcome.Failed(failed = plan.size - saved, saved = saved)
                }
                mutable.update {
                    it.copy(running = false, done = 0, total = 0, outcome = outcome, ended = if (outcome != null) it.ended + 1 else it.ended)
                }
            }
        }
        return true
    }

    private suspend fun saveOne(photo: PhotoToSave, target: PhotoSaveTarget): Boolean = try {
        val bytes = photoBytes(photo.id)
        bytes != null && bytes.isNotEmpty() && target.save(photo, bytes)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /** The device refused the permission a save needs: said as an outcome. Ignored while a save runs. */
    fun permissionRefused() = mutable.update {
        if (it.running) it else it.copy(outcome = DownloadOutcome.NoPermission, ended = it.ended + 1)
    }

    /** The result was read: it is forgotten. Ignored while a save runs. */
    fun dismiss() = mutable.update { if (it.running) it else it.copy(outcome = null) }
}
