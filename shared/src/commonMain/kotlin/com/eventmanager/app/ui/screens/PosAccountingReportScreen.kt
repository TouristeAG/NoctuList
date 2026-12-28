package com.eventmanager.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.eventmanager.app.data.models.SalesCategory
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminScrollRow
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.reportpage.ReportCard
import com.eventmanager.app.ui.components.reportpage.ReportFieldButton
import com.eventmanager.app.ui.components.reportpage.ReportInfoBox
import com.eventmanager.app.ui.components.reportpage.ReportPageScaffold
import com.eventmanager.app.ui.components.reportpage.ReportSwitchRow
import com.eventmanager.app.data.utils.DateTimeUtils
import java.util.Locale
import kotlin.math.abs
import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.guestlist.GuestListPdfPrefsCodec
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.reports.PosAccountingReport
import com.eventmanager.app.data.reports.PosAccountingReportBuilder
import com.eventmanager.app.data.reports.PosReportPeriod
import com.eventmanager.app.data.reports.PosReportPeriodMode
import com.eventmanager.app.data.reports.PosReportVenueScope
import com.eventmanager.app.data.sync.InstitutionLogoStore
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.association_logo_title
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.ok
import com.eventmanager.app.resources.pos_report_closure_override
import com.eventmanager.app.resources.pos_report_closure_time
import com.eventmanager.app.resources.pos_report_evening_help
import com.eventmanager.app.resources.pos_report_generate
import com.eventmanager.app.resources.pos_report_generating
import com.eventmanager.app.resources.pos_report_mode_evening
import com.eventmanager.app.resources.pos_report_mode_period
import com.eventmanager.app.resources.pos_report_period_end
import com.eventmanager.app.resources.pos_report_period_help
import com.eventmanager.app.resources.pos_report_period_start
import com.eventmanager.app.resources.pos_report_preview_cash
import com.eventmanager.app.resources.pos_report_preview_credit
import com.eventmanager.app.resources.pos_report_preview_transfers
import com.eventmanager.app.resources.pos_report_select_date
import com.eventmanager.app.resources.pos_report_venue_scope_all
import com.eventmanager.app.resources.pos_report_venue_scope_global
import com.eventmanager.app.resources.pos_venue_selector_label
import com.eventmanager.app.resources.pos_venue_global
import com.eventmanager.app.resources.select_time
import com.eventmanager.app.resources.pos_report_title
import com.eventmanager.app.resources.select_date
import com.eventmanager.app.ui.components.PosReportExportBridge
import com.eventmanager.app.ui.components.PosReportPreviewDialog
import com.eventmanager.app.ui.utils.isTablet
import com.eventmanager.app.utils.PosReportPdfRenderer
import com.eventmanager.app.utils.guestlistpdf.readPdfImageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.util.Calendar
import java.util.TimeZone

private const val VENUE_FILTER_ALL = "__ALL__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosAccountingReportScreen(
    transfers: List<AccountTransfer>,
    salesItems: List<SalesSheetItem>,
    venues: List<VenueEntity> = emptyList(),
    settingsManager: SettingsManager,
    onBack: () -> Unit,
    isPhone: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val settingsOffset = remember { settingsManager.getDateChangeOffsetHours() }
    val currencyCode = remember { settingsManager.getCurrencyCode() }
    val defaultClosure = remember(settingsOffset) {
        PosAccountingReportBuilder.defaultClosureFromOffset(settingsOffset)
    }

    var mode by remember { mutableStateOf(PosReportPeriodMode.EVENING) }
    var eveningDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var periodStartMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var periodEndMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var overrideClosure by remember { mutableStateOf(false) }
    var closureHour by remember { mutableIntStateOf(defaultClosure.first) }
    var closureMinute by remember { mutableIntStateOf(defaultClosure.second) }

    var venueFilterKey by remember { mutableStateOf(VENUE_FILTER_ALL) }
    val activeVenues = remember(venues) { venues.filter { it.isActive } }

    // Same "association logo" setting as the guest list PDF, saved with its device-local settings.
    var showLogo by remember {
        mutableStateOf(GuestListPdfPrefsCodec.decode(settingsManager.getGuestListPdfPrefsJson()).showLogo)
    }
    var associationLogoPng by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(Unit) {
        associationLogoPng = withContext(Dispatchers.IO) {
            InstitutionLogoStore.decode(settingsManager.getInstitutionLogoPng())
                ?.takeIf { readPdfImageSize(it) != null }
        }
    }
    fun saveShowLogo(value: Boolean) {
        showLogo = value
        val stored = GuestListPdfPrefsCodec.decode(settingsManager.getGuestListPdfPrefsJson())
        settingsManager.saveGuestListPdfPrefsJson(GuestListPdfPrefsCodec.encode(stored.copy(showLogo = value)))
    }

    var isGenerating by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var previewReport by remember { mutableStateOf<PosAccountingReport?>(null) }

    val period = remember(
        mode, eveningDateMs, periodStartMs, periodEndMs,
        settingsOffset, overrideClosure, closureHour, closureMinute,
        venueFilterKey, activeVenues,
    ) {
        val (venueScope, venueName, venueLabel) = resolveVenueFilter(venueFilterKey, activeVenues)
        buildPeriod(
            mode = mode,
            eveningDateMs = eveningDateMs,
            periodStartMs = periodStartMs,
            periodEndMs = periodEndMs,
            settingsOffset = settingsOffset,
            closureHour = if (overrideClosure || mode == PosReportPeriodMode.EVENING) closureHour else defaultClosure.first,
            closureMinute = if (overrideClosure || mode == PosReportPeriodMode.EVENING) closureMinute else defaultClosure.second,
            venueScope = venueScope,
            venueName = venueName,
            venueLabel = venueLabel,
        )
    }

    val liveReport = remember(transfers, salesItems, period, currencyCode) {
        PosAccountingReportBuilder.build(
            transfers = transfers,
            salesItems = salesItems,
            period = period,
            currencyCode = currencyCode,
        )
    }

    LaunchedEffect(settingsOffset, overrideClosure) {
        if (!overrideClosure) {
            closureHour = defaultClosure.first
            closureMinute = defaultClosure.second
        }
    }

    val reportTitle = stringResource(Res.string.pos_report_title)

    // Must register after the root admin BackHandler so system back returns to
    // dashboard instead of exiting admin (same pattern as job/venue management).
    PlatformBackHandler {
        if (previewFile != null) {
            previewFile = null
            previewReport = null
        } else {
            onBack()
        }
    }

    if (previewFile != null && previewReport != null) {
        PosReportPreviewDialog(
            file = previewFile!!,
            report = previewReport!!,
            onDismiss = {
                previewFile = null
                previewReport = null
            },
            onShare = {
                PosReportExportBridge.shareReport(platformContext, previewFile!!, reportTitle)
            },
            onOpen = { PosReportExportBridge.openReport(platformContext, previewFile!!) },
            onSaveAs = if (!isPhone) {
                {
                    scope.launch {
                        PosReportExportBridge.saveReportToUserLocation(
                            platformContext,
                            previewFile!!,
                            previewFile!!.name,
                        )
                    }
                }
            } else null,
        )
    }

    var showTimePicker by remember { mutableStateOf(false) }
    val closureText = PosAccountingReportBuilder.formatClosureLabel(closureHour, closureMinute)
    val rangeText = when (mode) {
        PosReportPeriodMode.EVENING -> stringResource(
            Res.string.pos_report_evening_help,
            PosAccountingReportBuilder.formatDateOnly(eveningDateMs),
            period.closureLabel ?: "",
            period.label,
        )
        PosReportPeriodMode.PERIOD -> stringResource(Res.string.pos_report_period_help, period.label)
    }

    val periodCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.pos_report_mode_period)) {
            MainSwitch(
                options = listOf(
                    PosReportPeriodMode.EVENING to stringResource(Res.string.pos_report_mode_evening),
                    PosReportPeriodMode.PERIOD to stringResource(Res.string.pos_report_mode_period),
                ),
                selected = mode,
                onSelect = { mode = it },
                segmentWidth = null,
                height = 40.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            when (mode) {
                PosReportPeriodMode.EVENING -> {
                    DateField(stringResource(Res.string.pos_report_select_date), eveningDateMs, showLabel = false, modifier = Modifier.fillMaxWidth()) { eveningDateMs = it }
                    ReportSwitchRow(stringResource(Res.string.pos_report_closure_other), overrideClosure, { overrideClosure = it })
                    AnimatedVisibility(overrideClosure) {
                        ReportFieldButton(
                            icon = Icons.Default.Schedule,
                            text = closureText,
                            onClick = { showTimePicker = true },
                            description = stringResource(Res.string.pos_report_closure_time),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                PosReportPeriodMode.PERIOD -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateField(stringResource(Res.string.pos_report_period_start), periodStartMs, showLabel = true, modifier = Modifier.weight(1f)) { periodStartMs = it }
                        DateField(stringResource(Res.string.pos_report_period_end), periodEndMs, showLabel = true, modifier = Modifier.weight(1f)) { periodEndMs = it }
                    }
                }
            }
            ReportInfoBox(Icons.Default.Schedule, rangeText, Modifier.padding(top = 4.dp))
        }
    }

    val venueOptions = listOf(
        VENUE_FILTER_ALL to stringResource(Res.string.pos_report_venue_scope_all),
        com.eventmanager.app.data.models.PosVenueScope.GLOBAL to stringResource(Res.string.pos_report_venue_scope_global),
    ) + activeVenues.map { it.name to it.name }

    val venueCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.pos_venue_selector_label)) {
            VenuePills(venueOptions, venueFilterKey, { venueFilterKey = it }, wrap = true)
        }
    }

    val logoCard: @Composable () -> Unit = {
        if (associationLogoPng != null) {
            ReportCard(null) {
                ReportSwitchRow(stringResource(Res.string.association_logo_title), showLogo, { saveShowLogo(it) })
            }
        }
    }

    fun generate() {
        if (isGenerating) return
        isGenerating = true
        scope.launch {
            try {
                val report = liveReport
                val logo = associationLogoPng.takeIf { showLogo }
                val file = withContext(Dispatchers.IO) {
                    val cache = PlatformFileManager(platformContext).getCacheDirectory()
                    PosReportPdfRenderer.render(report, cache, logo)
                }
                previewReport = report
                previewFile = file
            } finally {
                isGenerating = false
            }
        }
    }

    ReportPageScaffold(
        title = reportTitle,
        onBack = onBack,
        summary = period.label,
        error = null,
        generateText = stringResource(Res.string.pos_report_generate),
        generatingText = stringResource(Res.string.pos_report_generating),
        isGenerating = isGenerating,
        onGenerate = { generate() },
        settingsA = { periodCard(); venueCard(); logoCard() },
        settingsB = null,
        side = { sideModifier ->
            Box(sideModifier.verticalScroll(rememberScrollState())) {
                PosFigures(liveReport, phone = false, modifier = Modifier.fillMaxWidth().padding(bottom = adminBottomPadding(0.dp)))
            }
        },
        phoneContent = {
            periodCard()
            VenuePills(venueOptions, venueFilterKey, { venueFilterKey = it }, wrap = false)
            PosFigures(liveReport, phone = true, modifier = Modifier.fillMaxWidth())
            logoCard()
        },
        modifier = modifier,
    )

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = closureHour,
            initialMinute = closureMinute,
            is24Hour = true,
        )
        val useDial = LocalPlatformContext.current.isDesktop || isTablet()
        PosReportTimePickerDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    closureHour = state.hour
                    closureMinute = state.minute
                    showTimePicker = false
                }) { Text(stringResource(Res.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        ) {
            // Dial TimePicker needs a wide dialog; under phone resolution scaling it
            // collapses. Use digital TimeInput on phone.
            if (useDial) TimePicker(state = state) else TimeInput(state = state)
        }
    }
}

/** "Total", "Global", then each active venue. [wrap] false keeps them on one line that scrolls (phone). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VenuePills(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, wrap: Boolean) {
    val pills: @Composable () -> Unit = {
        options.forEach { (key, label) ->
            AdminFilterPill(label = label, selected = key == selected, onClick = { onSelect(key) })
        }
    }
    if (wrap) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { pills() }
    } else {
        Row(Modifier.fillMaxWidth().adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { pills() }
    }
}

/**
 * The figures of the chosen period, live: four totals, then purchases by category, products and
 * credit movements. On a wide panel the three lists sit side by side.
 */
@Composable
private fun PosFigures(report: PosAccountingReport, phone: Boolean, modifier: Modifier = Modifier) {
    val currency = report.currencyCode
    BoxWithConstraints(modifier) {
        val wide = !phone && maxWidth >= 760.dp
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val tiles = listOf<@Composable (Modifier) -> Unit>(
                { m -> KpiTile(stringResource(Res.string.pos_report_kpi_cash), amountText(report.totalCashCollected), currency, null, m) },
                { m -> KpiTile(stringResource(Res.string.pos_report_kpi_credit), amountText(report.totalCreditUsed), null, null, m) },
                { m ->
                    val items = report.categorySummaries.sumOf { it.quantity }
                    KpiTile(stringResource(Res.string.pos_report_kpi_purchases), report.totalPosSalesCount.toString(), null, stringResource(Res.string.pos_report_items, items), m)
                },
                { m ->
                    KpiTile(
                        stringResource(Res.string.pos_report_kpi_shift_credits), amountText(report.totalShiftCredit), null,
                        stringResource(Res.string.pos_report_shifts_count, report.shiftCredits.size), m,
                    )
                },
            )
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tiles.forEach { it(Modifier.weight(1f)) } }
            } else {
                tiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { it(Modifier.weight(1f)) } }
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoriesCard(report, Modifier.weight(1f))
                    ProductsCard(report, maxRows = 8, modifier = Modifier.weight(1f))
                    CreditsCard(report, Modifier.width(280.dp))
                }
            } else {
                CategoriesCard(report, Modifier.fillMaxWidth())
                ProductsCard(report, maxRows = if (phone) 5 else 8, modifier = Modifier.fillMaxWidth())
                CreditsCard(report, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, unit: String?, detail: String?, modifier: Modifier) {
    GlassCard(modifier, shape = AdminShapes.row) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = adminMutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                if (unit != null) Text(unit, style = MaterialTheme.typography.labelMedium, color = adminMutedColor(), modifier = Modifier.padding(bottom = 4.dp))
            }
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = adminMutedColor(), maxLines = 1)
        }
    }
}

@Composable
private fun CategoriesCard(report: PosAccountingReport, modifier: Modifier) {
    val rows = report.categorySummaries.filter { it.quantity > 0 || it.revenue != 0.0 }.sortedByDescending { it.revenue }
    val top = rows.maxOfOrNull { it.revenue }?.takeIf { it > 0 } ?: 1.0
    ReportCard(stringResource(Res.string.pos_report_by_category), modifier) {
        if (rows.isEmpty()) {
            Text(stringResource(Res.string.pos_report_no_purchases), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.padding(vertical = 8.dp))
        }
        rows.forEach { row ->
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(categoryLabel(row.category), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(" · " + stringResource(Res.string.pos_report_items, row.quantity), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.weight(1f), maxLines = 1)
                    Text(amountText(row.revenue), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
                val fraction = animatedProgress((row.revenue / top).toFloat().coerceIn(0f, 1f))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(AdminShapes.pill).background(adminFieldColor())) {
                    Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.02f)).height(8.dp).clip(AdminShapes.pill).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        if (rows.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = adminBorderColor())
            Row {
                Text(stringResource(Res.string.pos_report_purchase_total), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.weight(1f))
                Text("${amountText(rows.sumOf { it.revenue })} ${report.currencyCode}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProductsCard(report: PosAccountingReport, maxRows: Int, modifier: Modifier) {
    val products = report.productSummaries.sortedByDescending { it.revenue }
    ReportCard(stringResource(Res.string.pos_report_products), modifier) {
        if (products.isEmpty()) {
            Text(stringResource(Res.string.pos_report_no_purchases), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.padding(vertical = 8.dp))
        }
        products.take(maxRows).forEach { p ->
            Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("× ${p.quantity}", style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), modifier = Modifier.padding(horizontal = 10.dp))
                Text(amountText(p.revenue), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (products.size > maxRows) {
            Text(stringResource(Res.string.pos_report_more_products, products.size - maxRows), style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
        }
    }
}

@Composable
private fun CreditsCard(report: PosAccountingReport, modifier: Modifier) {
    val positive = positiveColor()
    val negative = MaterialTheme.colorScheme.error
    ReportCard(stringResource(Res.string.pos_report_credits), modifier) {
        CreditLine(stringResource(Res.string.pos_report_kpi_shift_credits), "+" + amountText(abs(report.totalShiftCredit)), stringResource(Res.string.pos_report_shifts_count, report.shiftCredits.size), positive.takeIf { report.totalShiftCredit != 0.0 })
        CreditLine(stringResource(Res.string.pos_report_shift_reversals), "−" + amountText(abs(report.totalShiftReversal)), stringResource(Res.string.pos_report_shifts_count, report.shiftReversals.size), negative.takeIf { report.totalShiftReversal != 0.0 })
        CreditLine(
            stringResource(Res.string.pos_report_manual_adjustments),
            "+" + amountText(abs(report.totalManualPositive)) + " / −" + amountText(abs(report.totalManualNegative)),
            "× ${report.manualAdjustments.size}",
            null,
        )
        CreditLine(stringResource(Res.string.pos_report_discount_savings), amountText(report.totalBarDiscountSavings), null, null)
        Text(stringResource(Res.string.pos_report_transfers_total, report.totalTransferCount), style = MaterialTheme.typography.bodySmall, color = adminMutedColor(), modifier = Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditLine(label: String, value: String, detail: String?, color: Color?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface)
        }
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
    }
}

@Composable
private fun categoryLabel(category: SalesCategory): String = when (category) {
    SalesCategory.MERCH -> stringResource(Res.string.sales_category_merch)
    SalesCategory.ENTRY -> stringResource(Res.string.sales_category_entry)
    SalesCategory.BAR -> stringResource(Res.string.sales_category_bar)
    SalesCategory.VESTIAIRE -> stringResource(Res.string.sales_category_vestiaire)
    SalesCategory.OTHER -> stringResource(Res.string.sales_category_other)
}

private fun amountText(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

/** A day in a calendar; the value is noon, Zurich time, of the picked day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, selectedMs: Long, showLabel: Boolean, modifier: Modifier = Modifier, onSelected: (Long) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (showLabel) Text(label, style = MaterialTheme.typography.labelMedium, color = adminMutedColor())
        ReportFieldButton(
            icon = Icons.Default.CalendarToday,
            text = DateTimeUtils.formatGenevaDateOnly(selectedMs),
            onClick = { showPicker = true },
            description = label,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (showPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selectedMs)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = { Text(stringResource(Res.string.select_date)) },
            text = {
                Box(modifier = Modifier.fillMaxWidth()) {
                    DatePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dateMs ->
                        val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Zurich"))
                        cal.timeInMillis = dateMs
                        cal.set(Calendar.HOUR_OF_DAY, 12)
                        cal.set(Calendar.MINUTE, 0)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        onSelected(cal.timeInMillis)
                    }
                    showPicker = false
                }) { Text(stringResource(Res.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}


private fun buildPeriod(
    mode: PosReportPeriodMode,
    eveningDateMs: Long,
    periodStartMs: Long,
    periodEndMs: Long,
    settingsOffset: Int,
    closureHour: Int,
    closureMinute: Int,
    venueScope: PosReportVenueScope = PosReportVenueScope.ALL,
    venueName: String? = null,
    venueLabel: String? = null,
): PosReportPeriod {
    val (start, end) = when (mode) {
        PosReportPeriodMode.EVENING -> PosAccountingReportBuilder.computeEveningRange(
            eveningDateMs, settingsOffset, closureHour, closureMinute,
        )
        PosReportPeriodMode.PERIOD -> {
            val s = minOf(periodStartMs, periodEndMs)
            val e = maxOf(periodStartMs, periodEndMs)
            PosAccountingReportBuilder.computePeriodRange(s, e, settingsOffset)
        }
    }
    val closureLabel = PosAccountingReportBuilder.formatClosureLabel(closureHour, closureMinute)
    return PosReportPeriod(
        mode = mode,
        startMs = start,
        endMs = end,
        label = PosAccountingReportBuilder.formatPeriodLabel(start, end),
        closureLabel = if (mode == PosReportPeriodMode.EVENING) closureLabel else null,
        settingsOffsetHours = settingsOffset,
        closureHour = closureHour,
        closureMinute = closureMinute,
        venueScope = venueScope,
        venueName = venueName,
        venueLabel = venueLabel,
    )
}

@OptIn(ExperimentalMaterial3Api::class)

private fun resolveVenueFilter(
    venueFilterKey: String,
    activeVenues: List<VenueEntity>,
): Triple<PosReportVenueScope, String?, String?> = when (venueFilterKey) {
    VENUE_FILTER_ALL -> Triple(PosReportVenueScope.ALL, null, null)
    com.eventmanager.app.data.models.PosVenueScope.GLOBAL -> Triple(
        PosReportVenueScope.GLOBAL,
        com.eventmanager.app.data.models.PosVenueScope.GLOBAL,
        com.eventmanager.app.data.models.PosVenueScope.GLOBAL,
    )
    else -> Triple(PosReportVenueScope.VENUE, venueFilterKey, venueFilterKey)
}

@Composable
private fun PosReportTimePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.select_time)) },
        text = content,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}
