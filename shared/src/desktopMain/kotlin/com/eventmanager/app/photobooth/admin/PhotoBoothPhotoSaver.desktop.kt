package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.platform.NativeDesktopFileDialog
import com.eventmanager.app.platform.PlatformContext
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual fun photoBoothPhotoSaver(context: PlatformContext): PhotoBoothPhotoSaver = DesktopPhotoSaver()

/** One photo: the system's "save as" window, which asks before replacing a file. Several: a folder to fill. */
internal class DesktopPhotoSaver(
    private val pickFile: suspend (title: String, name: String) -> File? =
        { title, name -> NativeDesktopFileDialog.pickSave(title = title, suggestedName = name, forcedExtension = "jpg") },
    private val pickFolder: suspend (title: String) -> File? = { NativeDesktopFileDialog.pickDirectory(it) },
) : PhotoBoothPhotoSaver {
    override suspend fun open(photos: List<PhotoToSave>, dialogTitle: String): PhotoSaveTarget? {
        if (photos.size == 1) {
            val file = pickFile(dialogTitle, photos.first().name) ?: return null
            return PhotoSaveTarget { _, jpeg -> withContext(Dispatchers.IO) { runCatching { file.writeBytes(jpeg) }.isSuccess } }
        }
        val folder = pickFolder(dialogTitle) ?: return null
        return PhotoSaveTarget { photo, jpeg -> withContext(Dispatchers.IO) { writeNewFile(folder, photo.name, jpeg) != null } }
    }
}

/**
 * Writes [bytes] in [folder] under [name], or under `name (2).jpg`… when a file has that name already: a file that
 * is there is never replaced. Null when the file could not be written; nothing half-written is left.
 */
internal fun writeNewFile(folder: File, name: String, bytes: ByteArray): File? {
    repeat(50) {
        val file = File(folder, PhotoBoothDownload.freeName(name) { File(folder, it).exists() })
        try {
            // CREATE_NEW refuses a file another program made between the look and the write: the next name is tried.
            Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { it.write(bytes) }
            return file
        } catch (_: FileAlreadyExistsException) {
        } catch (_: Exception) {
            runCatching { file.delete() }
            return null
        }
    }
    return null
}
