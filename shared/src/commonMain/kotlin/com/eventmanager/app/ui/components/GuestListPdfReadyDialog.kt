package com.eventmanager.app.ui.components

import androidx.compose.runtime.Composable
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.guest_list_pdf_ready_title
import com.eventmanager.app.resources.guest_list_pdf_share
import com.eventmanager.app.ui.components.reportpage.ReportReadyDialog
import org.jetbrains.compose.resources.stringResource
import java.io.File

/** Twin of [PosReportPreviewDialog] for the guest list PDF: open, share, save. */
@Composable
fun GuestListPdfReadyDialog(
    file: File,
    summary: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onSaveAs: (() -> Unit)?,
) {
    ReportReadyDialog(
        title = stringResource(Res.string.guest_list_pdf_ready_title),
        file = file,
        lines = emptyList(),
        note = summary,
        shareText = stringResource(Res.string.guest_list_pdf_share),
        onDismiss = onDismiss,
        onShare = onShare,
        onOpen = onOpen,
        onSaveAs = onSaveAs,
    )
}
