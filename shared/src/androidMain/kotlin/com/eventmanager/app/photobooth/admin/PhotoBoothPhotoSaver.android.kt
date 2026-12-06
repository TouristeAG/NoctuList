package com.eventmanager.app.photobooth.admin

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.eventmanager.app.platform.PlatformContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual fun photoBoothPhotoSaver(context: PlatformContext): PhotoBoothPhotoSaver = AndroidPhotoSaver(context.androidContext)

/**
 * Saves into the pictures of the device, folder `Pictures/NoctuList`, through MediaStore; nothing is asked. From
 * Android 10 the app needs no permission for its own pictures and MediaStore renames a file whose name is taken.
 * On Android 8 and 9 the storage permission is needed (the gallery asks for it first) and the free name is found here.
 */
internal class AndroidPhotoSaver(private val context: Context) : PhotoBoothPhotoSaver {
    override suspend fun open(photos: List<PhotoToSave>, dialogTitle: String): PhotoSaveTarget =
        PhotoSaveTarget { photo, jpeg ->
            withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveScoped(photo, jpeg) else saveLegacy(photo, jpeg)
                } catch (_: Exception) {
                    false
                }
            }
        }

    private fun saveScoped(photo: PhotoToSave, jpeg: ByteArray): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, photo.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.MediaColumns.DATE_TAKEN, photo.takenAtMillis)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return false
        return write(uri, jpeg) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(photo: PhotoToSave, jpeg: ByteArray): Boolean {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER)
        if (!folder.isDirectory && !folder.mkdirs()) return false
        val file = File(folder, PhotoBoothDownload.freeName(photo.name) { File(folder, it).exists() })
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_TAKEN, photo.takenAtMillis)
            put(MediaStore.MediaColumns.DATA, file.absolutePath)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return write(uri, jpeg) {}
    }

    /** Writes the picture of [uri]; a picture that could not be written whole is taken out of the device's pictures. */
    private fun write(uri: Uri, jpeg: ByteArray, finish: () -> Unit): Boolean {
        val resolver = context.contentResolver
        return try {
            val stream = resolver.openOutputStream(uri) ?: throw IllegalStateException("no stream")
            stream.use { it.write(jpeg) }
            finish()
            true
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    private companion object {
        const val FOLDER = "NoctuList"
    }
}
