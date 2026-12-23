package com.eventmanager.app.ui.components.reportpage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.open_with
import com.eventmanager.app.resources.pos_report_save_as
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import org.jetbrains.compose.resources.stringResource
import java.io.File

/**
 * "PDF prêt": a green check, the file name and size, what the file holds ([lines], label to
 * value), then share, open with and (computers) save as. A sheet on phones.
 */
@Composable
fun ReportReadyDialog(
    title: String,
    file: File,
    lines: List<Pair<String, String>>,
    shareText: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onSaveAs: (() -> Unit)?,
    note: String? = null,
) {
    AdminDialog(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = "${file.name} · ${formatFileSize(file.length())}",
        icon = Icons.Default.Check,
        iconTone = AdminTone.Positive,
        showClose = true,
        maxWidth = 580.dp,
        actions = {
            if (onSaveAs != null) Action(stringResource(Res.string.pos_report_save_as), onSaveAs, kind = AdminButtonKind.Secondary, icon = Icons.Default.Download)
            Action(stringResource(Res.string.open_with), onOpen, kind = AdminButtonKind.Secondary, icon = Icons.Default.FolderOpen)
            Action(shareText, onShare, icon = Icons.Default.Share)
        },
    ) {
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (lines.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(AdminShapes.tile).background(adminFieldColor()).padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                lines.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.weight(1f))
                        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}
