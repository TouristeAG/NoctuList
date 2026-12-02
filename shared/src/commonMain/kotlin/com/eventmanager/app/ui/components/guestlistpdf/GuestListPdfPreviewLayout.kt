package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.utils.guestlistpdf.PdfPage
import org.jetbrains.compose.resources.stringResource

private val WIDE_MIN_WIDTH = 900.dp

/**
 * Settings with the live preview. Wide: settings on the left (scrolling), preview kept visible on the right.
 * Narrow: settings only; [settings] gets a non-null `openPreview` to show the preview full screen.
 */
@Composable
fun GuestListPdfPreviewLayout(
    pages: List<PdfPage>,
    isComputing: Boolean,
    failed: Boolean,
    modifier: Modifier = Modifier,
    settings: @Composable ColumnScope.(openPreview: (() -> Unit)?) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        if (maxWidth >= WIDE_MIN_WIDTH) {
            Row(modifier = Modifier.fillMaxSize()) {
                SettingsColumn(Modifier.weight(0.55f).fillMaxHeight()) { settings(null) }
                GuestListPdfPreview(
                    pages = pages,
                    isComputing = isComputing,
                    failed = failed,
                    modifier = Modifier.weight(0.45f).fillMaxHeight().padding(end = 16.dp, top = 12.dp, bottom = 8.dp),
                )
            }
        } else {
            var showPreview by remember { mutableStateOf(false) }
            SettingsColumn(Modifier.fillMaxSize()) { settings { showPreview = true } }
            if (showPreview) {
                PreviewDialog(pages = pages, isComputing = isComputing, failed = failed, onDismiss = { showPreview = false })
            }
        }
    }
}

@Composable
private fun SettingsColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun PreviewDialog(pages: List<PdfPage>, isComputing: Boolean, failed: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                GuestListPdfPreview(pages = pages, isComputing = isComputing, failed = failed, modifier = Modifier.weight(1f).fillMaxWidth())
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.close))
                }
            }
        }
    }
}
