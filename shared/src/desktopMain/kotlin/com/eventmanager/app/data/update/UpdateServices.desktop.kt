package com.eventmanager.app.data.update

import com.eventmanager.app.platform.AppBuildInfo
import com.eventmanager.app.platform.DesktopFileActions
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.update_verification_failed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import org.jetbrains.compose.resources.getString

/** The manifest of the last check: a download is checked against the signature it carries. */
internal object DesktopUpdateManifest {
    @Volatile
    var latest: UpdateManifest? = null
}

private fun fetchManifest(platformContext: PlatformContext): UpdateManifest {
    val manifestUrl = settingsManagerFor(platformContext).getUpdateManifestUrl()
    val connection = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
    }
    return connection.inputStream.use { inputStream ->
        val reader = BufferedReader(InputStreamReader(inputStream))
        val response = buildString {
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                append(line)
            }
        }
        UpdateManifestEvaluator.parseManifest(response)
    }.also { DesktopUpdateManifest.latest = it }
}

actual class UpdateChecker actual constructor(private val platformContext: PlatformContext) {
    actual suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            UpdateManifestEvaluator.evaluate(
                manifest = fetchManifest(platformContext),
                currentVersionCode = AppBuildInfo.VERSION_CODE,
                preferDesktopArtifact = true,
            )
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unknown error while checking for updates")
        }
    }
}

actual class UpdateDownloader actual constructor(private val platformContext: PlatformContext) {
    private val updatesDir = PlatformFileManager(platformContext).getUpdatesDirectory()

    actual suspend fun downloadUpdate(downloadUrl: String): Flow<DownloadState> = flow {
        emit(DownloadState.Idle)
        var downloaded: File? = null
        try {
            val url = URL(downloadUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 30_000
                requestMethod = "GET"
                doInput = true
            }
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                emit(DownloadState.Error("Server returned HTTP ${connection.responseCode}"))
                return@flow
            }

            val fileLength = connection.contentLength
            val extension = url.path.substringAfterLast('.', "").ifBlank { "bin" }
            val outputFile = File(updatesDir, "noctulist-update.$extension")
            if (outputFile.exists()) {
                outputFile.delete()
            }
            downloaded = outputFile

            connection.inputStream.use { input ->
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(8192)
                    var totalBytesRead = 0L
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead
                        if (fileLength > 0) {
                            emit(DownloadState.Downloading(((totalBytesRead * 100) / fileLength).toInt()))
                        }
                    }
                    output.flush()
                }
            }
            // Installed only if the release signature and the file's SHA-256 match; otherwise deleted.
            val manifest = DesktopUpdateManifest.latest ?: fetchManifest(platformContext)
            val verification = UpdateSignatureVerifier.accept(manifest, outputFile, downloadUrl)
            if (verification != UpdateVerification.OK) {
                println("Update: ${url.path.substringAfterLast('/')} refused ($verification), file deleted")
                emit(
                    DownloadState.Error(
                        getString(Res.string.update_verification_failed, AppBuildInfo.DESKTOP_UPDATE_FALLBACK_URL, verification.name),
                    ),
                )
                return@flow
            }
            emit(DownloadState.Downloaded(outputFile.absolutePath))
        } catch (e: Exception) {
            // A broken download or an unreadable manifest: nothing unchecked stays behind.
            downloaded?.takeUnless { UpdateSignatureVerifier.isAccepted(it) }?.delete()
            emit(DownloadState.Error(e.message ?: "Unknown download error"))
        }
    }.flowOn(Dispatchers.IO)

    actual fun installUpdate(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        // Off the UI thread: starting the Windows installer goes through PowerShell.
        Thread {
            runCatching {
                // Only the bytes checked after the download (UpdateSignatureVerifier.accept) are used.
                if (!UpdateSignatureVerifier.isAccepted(file)) {
                    println("Update: ${file.name} was not verified in this run, deleted instead of opened")
                    file.delete()
                    return@Thread
                }
                // Mac DMG / Windows MSI: install in place and reopen. Otherwise open the file as before.
                if (DesktopSelfUpdater.installAndRestart(file)) return@Thread

                if (file.name.endsWith(".AppImage", ignoreCase = true)) {
                    file.setExecutable(true)
                }

                DesktopFileActions.open(file)
            }
        }.apply { name = "noctulist-update-install" }.start()
    }
}
