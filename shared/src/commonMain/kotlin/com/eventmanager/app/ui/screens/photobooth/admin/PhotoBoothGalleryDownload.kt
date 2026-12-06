package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.admin.DownloadOutcome
import com.eventmanager.app.photobooth.admin.DownloadState
import com.eventmanager.app.photobooth.admin.PhotoBoothDownloadRunner
import com.eventmanager.app.photobooth.admin.PhotoBoothPhotoRecord
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.photobooth_admin_download
import com.eventmanager.app.resources.photobooth_admin_download_done_one
import com.eventmanager.app.resources.photobooth_admin_download_done_other
import com.eventmanager.app.resources.photobooth_admin_download_failed_one
import com.eventmanager.app.resources.photobooth_admin_download_failed_other
import com.eventmanager.app.resources.photobooth_admin_download_folder_title
import com.eventmanager.app.resources.photobooth_admin_download_permission
import com.eventmanager.app.resources.photobooth_admin_download_save_title
import com.eventmanager.app.resources.photobooth_admin_downloading
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.stringResource

/** What the device asks before a photo can be saved on it: the storage permission on Android 8 and 9, else nothing. */
internal fun interface PhotoSaveAccess {
    fun request(onResult: (granted: Boolean) -> Unit)
}

@Composable
internal expect fun rememberPhotoSaveAccess(): PhotoSaveAccess

/** How long "Photo saved" stays before it leaves on its own. A failure stays until it is closed. */
private const val SAVED_SHOWN_MILLIS = 4_000L

private val IdleDownloadState: StateFlow<DownloadState> = MutableStateFlow(DownloadState()).asStateFlow()

/** Saving photos on the device, as the gallery's buttons and messages use it. */
@Stable
internal class GalleryDownload(
    val state: DownloadState,
    val start: (List<PhotoBoothPhotoRecord>) -> Unit,
    val dismiss: () -> Unit,
)

/**
 * The save runs in [runner], which belongs to the view model: it goes on when the large view or the page closes,
 * and its result is shown when the page is back. Without a runner (a preview) the buttons do nothing.
 */
@Composable
internal fun rememberGalleryDownload(runner: PhotoBoothDownloadRunner?, zone: ZoneId): GalleryDownload {
    val state by (runner?.state ?: IdleDownloadState).collectAsState()
    val access = rememberPhotoSaveAccess()
    val saveTitle = stringResource(Res.string.photobooth_admin_download_save_title)
    val folderTitle = stringResource(Res.string.photobooth_admin_download_folder_title)
    LaunchedEffect(runner, state.ended) {
        if (state.outcome is DownloadOutcome.Saved) {
            delay(SAVED_SHOWN_MILLIS)
            // Ignored when another save has started meanwhile.
            runner?.dismiss()
        }
    }
    return GalleryDownload(
        state = state,
        start = { photos ->
            if (runner != null && photos.isNotEmpty() && !state.running) {
                access.request { granted ->
                    if (granted) runner.start(photos, zone, if (photos.size == 1) saveTitle else folderTitle)
                    else runner.permissionRefused()
                }
            }
        },
        dismiss = { runner?.dismiss() },
    )
}

@Composable
private fun savedText(count: Int): String =
    if (count == 1) stringResource(Res.string.photobooth_admin_download_done_one)
    else stringResource(Res.string.photobooth_admin_download_done_other, count)

/** The sentence of a save that did not go through; null when there is nothing wrong to say. */
@Composable
private fun problemText(outcome: DownloadOutcome?): String? = when (outcome) {
    is DownloadOutcome.Failed ->
        if (outcome.failed == 1) stringResource(Res.string.photobooth_admin_download_failed_one)
        else stringResource(Res.string.photobooth_admin_download_failed_other, outcome.failed)
    DownloadOutcome.NoPermission -> stringResource(Res.string.photobooth_admin_download_permission)
    else -> null
}

@Composable
private fun ButtonSpinner() {
    CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
}

/** The icon and the label of a download button: a spinner while the save runs, with the count for several photos. */
@Composable
private fun DownloadLabel(state: DownloadState, label: String) {
    if (state.running) ButtonSpinner() else Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(if (state.running && state.total > 1) "${state.done} / ${state.total}" else label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * "Download" in the large view. Once the photo is saved the button says so for a moment, in place of a message
 * that would move the dialog.
 */
@Composable
internal fun ViewerDownloadButton(download: GalleryDownload, photo: PhotoBoothPhotoRecord, modifier: Modifier = Modifier) {
    val state = download.state
    val saved = state.outcome as? DownloadOutcome.Saved
    OutlinedButton(
        onClick = { download.start(listOf(photo)) },
        enabled = !state.running,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
    ) {
        if (saved != null && !state.running) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(savedText(saved.count), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            DownloadLabel(state, stringResource(Res.string.photobooth_admin_download))
        }
    }
}

/** A save that failed, said inside the large view (the page's own message is behind the dialog). */
@Composable
internal fun ViewerDownloadProblem(download: GalleryDownload) {
    problemText(download.state.outcome)?.let { ProblemBanner(text = it, onDismiss = download.dismiss) }
}

/** "Download" for the chosen photos, in the selection bar: a labelled button, or its icon alone on a phone. */
@Composable
internal fun SelectionDownloadButton(download: GalleryDownload, photos: () -> List<PhotoBoothPhotoRecord>, count: Int, compact: Boolean) {
    val state = download.state
    val enabled = count > 0 && !state.running
    val label = stringResource(Res.string.photobooth_admin_download)
    if (compact) {
        IconButton(onClick = { download.start(photos()) }, enabled = enabled) {
            if (state.running) ButtonSpinner() else Icon(Icons.Outlined.Download, contentDescription = label)
        }
    } else {
        OutlinedButton(onClick = { download.start(photos()) }, enabled = enabled) { DownloadLabel(state, label) }
    }
}

/** Under the gallery's buttons: the save that runs, then how it ended. */
@Composable
internal fun GalleryDownloadStatus(download: GalleryDownload) {
    val state = download.state
    val colors = MaterialTheme.colorScheme
    if (state.running) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.photobooth_admin_downloading),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (state.total > 1) {
                Text("${state.done} / ${state.total}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.total > 1) {
            LinearProgressIndicator(progress = { state.done.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    val problem = problemText(state.outcome)
    val saved = state.outcome as? DownloadOutcome.Saved
    if (problem != null) {
        Spacer(Modifier.height(12.dp))
        ProblemBanner(text = problem, onDismiss = download.dismiss)
    } else if (saved != null) {
        Spacer(Modifier.height(12.dp))
        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(savedText(saved.count), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                IconButton(onClick = download.dismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
