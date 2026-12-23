package com.eventmanager.app.ui.components

import androidx.compose.runtime.Composable
import com.eventmanager.app.data.reports.PosAccountingReport
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.pos_report_kpi_cash
import com.eventmanager.app.resources.pos_report_kpi_credit
import com.eventmanager.app.resources.pos_report_kpi_purchases
import com.eventmanager.app.resources.pos_report_preview_period
import com.eventmanager.app.resources.pos_report_preview_title
import com.eventmanager.app.resources.pos_report_share
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.ui.components.reportpage.ReportReadyDialog
import org.jetbrains.compose.resources.stringResource
import java.io.File

/** "Rapport prêt": what the file covers, then share, open with and (computers) save as. */
@Composable
fun PosReportPreviewDialog(
    file: File,
    report: PosAccountingReport,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onSaveAs: (() -> Unit)?,
) {
    ReportReadyDialog(
        title = stringResource(Res.string.pos_report_preview_title),
        file = file,
        lines = listOf(
            stringResource(Res.string.pos_report_preview_period) to report.period.label,
            stringResource(Res.string.pos_report_kpi_cash) to formatMoney(report.totalCashCollected, report.currencyCode),
            stringResource(Res.string.pos_report_kpi_credit) to formatMoney(report.totalCreditUsed, report.currencyCode),
            stringResource(Res.string.pos_report_kpi_purchases) to report.totalPosSalesCount.toString(),
        ),
        shareText = stringResource(Res.string.pos_report_share),
        onDismiss = onDismiss,
        onShare = onShare,
        onOpen = onOpen,
        onSaveAs = onSaveAs,
    )
}
