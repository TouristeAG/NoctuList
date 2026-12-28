package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.guestlist.GuestListEntry
import com.eventmanager.app.data.guestlist.GuestListPartnerLogoStore
import com.eventmanager.app.data.guestlist.GuestListPdfBuilder
import com.eventmanager.app.data.guestlist.GuestListPdfPrefs
import com.eventmanager.app.data.guestlist.GuestListPdfPrefsCodec
import com.eventmanager.app.data.guestlist.GuestListTotals
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.InstitutionLogoStore
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.guest_list_pdf_all_venues
import com.eventmanager.app.resources.guest_list_pdf_blank_lines
import com.eventmanager.app.resources.guest_list_pdf_checkboxes
import com.eventmanager.app.resources.guest_list_pdf_columns
import com.eventmanager.app.resources.guest_list_pdf_date
import com.eventmanager.app.resources.guest_list_pdf_density
import com.eventmanager.app.resources.guest_list_pdf_density_comfortable
import com.eventmanager.app.resources.guest_list_pdf_density_compact
import com.eventmanager.app.resources.guest_list_pdf_end_date
import com.eventmanager.app.resources.guest_list_pdf_error
import com.eventmanager.app.resources.guest_list_pdf_event_title
import com.eventmanager.app.resources.guest_list_pdf_generate
import com.eventmanager.app.resources.guest_list_pdf_generating
import com.eventmanager.app.resources.guest_list_pdf_grouping
import com.eventmanager.app.resources.guest_list_pdf_grouping_alpha
import com.eventmanager.app.resources.guest_list_pdf_grouping_type
import com.eventmanager.app.resources.guest_list_pdf_mode_evening
import com.eventmanager.app.resources.guest_list_pdf_mode_period
import com.eventmanager.app.resources.guest_list_pdf_partial
import com.eventmanager.app.resources.guest_list_pdf_permanent
import com.eventmanager.app.resources.guest_list_pdf_preview
import com.eventmanager.app.resources.guest_list_pdf_ranks
import com.eventmanager.app.resources.guest_list_pdf_section_evening
import com.eventmanager.app.resources.guest_list_pdf_section_colours
import com.eventmanager.app.resources.guest_list_pdf_section_layout
import com.eventmanager.app.resources.guest_list_pdf_section_people
import com.eventmanager.app.resources.guest_list_pdf_section_who
import com.eventmanager.app.resources.guest_list_pdf_show_type
import com.eventmanager.app.resources.guest_list_pdf_show_unique_count
import com.eventmanager.app.resources.guest_list_pdf_start_date
import com.eventmanager.app.resources.guest_list_pdf_temporary
import com.eventmanager.app.resources.guest_list_pdf_title
import com.eventmanager.app.resources.guest_list_pdf_topography
import com.eventmanager.app.resources.guest_list_pdf_unique_entries
import com.eventmanager.app.resources.guest_list_pdf_venue
import com.eventmanager.app.resources.guest_list_pdf_volunteers
import com.eventmanager.app.resources.ok
import com.eventmanager.app.resources.select_date
import com.eventmanager.app.ui.components.GuestListPdfReadyDialog
import com.eventmanager.app.ui.components.PosReportExportBridge
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfLogoSection
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfPeopleSection
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfPreviewLayout
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfThemeSection
import com.eventmanager.app.ui.components.guestlistpdf.rememberGuestListPdfLabels
import com.eventmanager.app.ui.platform.LocalAppLocale
import com.eventmanager.app.utils.guestlistpdf.GuestListGrouping
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfEngine
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfLayout
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfSetup
import com.eventmanager.app.utils.guestlistpdf.PdfLogo
import com.eventmanager.app.utils.guestlistpdf.PdfPage
import com.eventmanager.app.utils.guestlistpdf.loadGuestListPdfFonts
import com.eventmanager.app.utils.guestlistpdf.readPdfImageSize
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")
private val BLANK_LINE_CHOICES = listOf(0, 5, 10, 20)
private val COLUMN_CHOICES = listOf(1, 2, 3)

/** The engine is not thread safe: one instance, used by one job at a time. */
private class GuestListPdfEngineHolder {
    private val mutex = Mutex()
    private var engine: GuestListPdfEngine? = null

    suspend fun <T> use(block: (GuestListPdfEngine) -> T): T = mutex.withLock {
        val current = engine ?: GuestListPdfEngine(loadGuestListPdfFonts()).also { engine = it }
        block(current)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun guestListPdfSummary(totals: GuestListTotals, showType: Boolean): String {
    val labels = rememberGuestListPdfLabels()
    return GuestListPdfLayout.totalsLines(totals, labels, showType).joinToString("\n")
}

@Composable
fun GuestListPdfScreen(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>,
    venueAccesses: List<VenueAccess>,
    settingsManager: SettingsManager,
    onBack: () -> Unit,
    isPhone: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val engineHolder = remember { GuestListPdfEngineHolder() }

    // Saved on the device: every setting except title, dates and exclusions.
    var prefs by remember { mutableStateOf(GuestListPdfPrefsCodec.decode(settingsManager.getGuestListPdfPrefsJson())) }
    fun updatePrefs(change: (GuestListPdfPrefs) -> GuestListPdfPrefs) {
        val next = change(prefs)
        if (next == prefs) return
        prefs = next
        settingsManager.saveGuestListPdfPrefsJson(GuestListPdfPrefsCodec.encode(next))
    }

    // Association logo (synced setting) and second logo (file on this device), read once per opening.
    var associationLogo by remember { mutableStateOf<PdfLogo?>(null) }
    var partnerLogo by remember { mutableStateOf<PdfLogo?>(null) }
    LaunchedEffect(Unit) {
        val (association, partner) = withContext(Dispatchers.IO) {
            val institution = InstitutionLogoStore.decode(settingsManager.getInstitutionLogoPng())
            GuestListPdfSetup.readableLogo(institution, ::readPdfImageSize) to
                GuestListPdfSetup.readableLogo(GuestListPartnerLogoStore.read(), ::readPdfImageSize)
        }
        associationLogo = association
        partnerLogo = partner
    }

    val today = remember { GuestListPdfSetup.effectiveDay(System.currentTimeMillis(), offsetHours) }
    var title by remember { mutableStateOf("") }
    var startDay by remember { mutableStateOf(today) }
    var endDay by remember { mutableStateOf(today) }
    var excludedIds by remember { mutableStateOf(emptySet<String>()) }
    val activeVenues = remember(venues) { venues.filter { it.isActive } }

    // On-screen list: exclusions are not applied, so unticked rows stay visible.
    val liveSelection = remember(prefs, startDay, endDay) {
        GuestListPdfSetup.selection(prefs, startDay, endDay, emptySet())
    }
    var entries by remember { mutableStateOf<List<GuestListEntry>>(emptyList()) }
    var isComputing by remember { mutableStateOf(true) }
    // A new key cancels the running computation and starts a fresh one.
    LaunchedEffect(guests, volunteers, jobs, jobTypeConfigs, venueAccesses, liveSelection) {
        isComputing = true
        entries = withContext(Dispatchers.Default) {
            val job = coroutineContext.job
            GuestListPdfBuilder.build(
                guests, volunteers, jobs, jobTypeConfigs, venueAccesses, liveSelection,
                nowMillis = System.currentTimeMillis(), offsetHours = offsetHours, applyExclusions = false,
                checkCancelled = { job.ensureActive() },
            )
        }
        isComputing = false
    }
    val totals = remember(entries, excludedIds) {
        GuestListPdfBuilder.totals(entries.filter { it.id !in excludedIds })
    }

    val localizedLabels = rememberGuestListPdfLabels()
    val appLocale = Locale.forLanguageTag(LocalAppLocale.current)
    val allVenuesText = stringResource(Res.string.guest_list_pdf_all_venues)

    var isGenerating by remember { mutableStateOf(false) }
    var generationFailed by remember { mutableStateOf(false) }
    var readyFile by remember { mutableStateOf<File?>(null) }
    var readyTotals by remember { mutableStateOf<GuestListTotals?>(null) }
    val pdfTitle = stringResource(Res.string.guest_list_pdf_title)

    val source = remember(guests, volunteers, jobs, jobTypeConfigs, venueAccesses) {
        GuestListPdfSource(guests, volunteers, jobs, jobTypeConfigs, venueAccesses, offsetHours)
    }
    // Same inputs for the preview and the file.
    val request = GuestListPdfRequest(
        prefs = prefs, title = title, startDay = startDay, endDay = endDay, excludedIds = excludedIds,
        labels = localizedLabels, locale = appLocale,
        logos = GuestListPdfSetup.logos(prefs, associationLogo, partnerLogo),
    )

    // Live preview: recomputed 250 ms after the last change; the pages shown stay until new ones are ready.
    var previewPages by remember { mutableStateOf<List<PdfPage>>(emptyList()) }
    var isPreviewComputing by remember { mutableStateOf(true) }
    var previewFailed by remember { mutableStateOf(false) }
    LaunchedEffect(request, source) {
        isPreviewComputing = true
        delay(250)
        try {
            previewPages = withContext(Dispatchers.Default) {
                val job = coroutineContext.job
                engineHolder.use { engine ->
                    layoutGuestListPdf(request, source, engine, System.currentTimeMillis()) { job.ensureActive() }.pages
                }
            }
            previewFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("GuestListPdfScreen: preview failed: ${e.message}")
            previewFailed = true
        }
        isPreviewComputing = false
    }

    fun generate() {
        if (isGenerating) return
        isGenerating = true
        generationFailed = false
        val captured = request
        scope.launch {
            try {
                val (file, fileTotals) = withContext(Dispatchers.Default) {
                    val now = System.currentTimeMillis()
                    val outputDirectory = PlatformFileManager(platformContext).getCacheDirectory()
                    engineHolder.use { engine ->
                        val document = layoutGuestListPdf(captured, source, engine, now)
                        engine.render(document.pages, outputDirectory, GuestListPdfSetup.fileName(now)) to document.totals
                    }
                }
                readyTotals = fileTotals
                readyFile = file
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("GuestListPdfScreen: PDF generation failed: ${e.message}")
                generationFailed = true
            } finally {
                isGenerating = false
            }
        }
    }

    // Registered after the root admin BackHandler so system back returns to the dashboard.
    PlatformBackHandler {
        if (readyFile != null) readyFile = null else onBack()
    }

    val shownFile = readyFile
    val shownTotals = readyTotals
    if (shownFile != null && shownTotals != null) {
        GuestListPdfReadyDialog(
            file = shownFile,
            summary = guestListPdfSummary(shownTotals, prefs.showType),
            onDismiss = { readyFile = null },
            onShare = { PosReportExportBridge.shareReport(platformContext, shownFile, pdfTitle) },
            onOpen = { PosReportExportBridge.openReport(platformContext, shownFile) },
            onSaveAs = if (!isPhone) {
                { scope.launch { PosReportExportBridge.saveReportToUserLocation(platformContext, shownFile, shownFile.name) } }
            } else null,
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(pdfTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        GuestListPdfPreviewLayout(
            pages = previewPages,
            isComputing = isPreviewComputing,
            failed = previewFailed,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) { openPreview ->
            SectionCard(stringResource(Res.string.guest_list_pdf_section_evening)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(Res.string.guest_list_pdf_event_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                VenueSelector(
                    venueName = prefs.venueName,
                    activeVenues = activeVenues,
                    allVenuesText = allVenuesText,
                    onSelected = { name -> updatePrefs { it.copy(venueName = name) } },
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !prefs.periodMode,
                        onClick = { updatePrefs { it.copy(periodMode = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) { Text(stringResource(Res.string.guest_list_pdf_mode_evening)) }
                    SegmentedButton(
                        selected = prefs.periodMode,
                        onClick = { updatePrefs { it.copy(periodMode = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) { Text(stringResource(Res.string.guest_list_pdf_mode_period)) }
                }
                if (prefs.periodMode) {
                    DayPicker(stringResource(Res.string.guest_list_pdf_start_date), startDay) { startDay = it }
                    DayPicker(stringResource(Res.string.guest_list_pdf_end_date), endDay) { endDay = it }
                } else {
                    DayPicker(stringResource(Res.string.guest_list_pdf_date), startDay) { startDay = it }
                }
            }

            SectionCard(stringResource(Res.string.guest_list_pdf_section_who)) {
                SwitchRow(stringResource(Res.string.guest_list_pdf_temporary), prefs.includeTemporary) { v ->
                    updatePrefs { it.copy(includeTemporary = v) }
                }
                SwitchRow(stringResource(Res.string.guest_list_pdf_permanent), prefs.includePermanent) { v ->
                    updatePrefs { it.copy(includePermanent = v) }
                }
                SwitchRow(stringResource(Res.string.guest_list_pdf_volunteers), prefs.includeVolunteers) { v ->
                    updatePrefs { it.copy(includeVolunteers = v) }
                }
                if (prefs.includeVolunteers) {
                    RankChips(prefs) { rankName, selected ->
                        updatePrefs { it.copy(ranks = if (selected) it.ranks + rankName else it.ranks - rankName) }
                    }
                    SwitchRow(stringResource(Res.string.guest_list_pdf_unique_entries), prefs.includeUniqueEntries) { v ->
                        updatePrefs { it.copy(includeUniqueEntries = v) }
                    }
                    if (prefs.includeUniqueEntries) {
                        SwitchRow(stringResource(Res.string.guest_list_pdf_show_unique_count), prefs.showUniqueCount) { v ->
                            updatePrefs { it.copy(showUniqueCount = v) }
                        }
                    }
                }
                SwitchRow(stringResource(Res.string.guest_list_pdf_partial), prefs.includePartial) { v ->
                    updatePrefs { it.copy(includePartial = v) }
                }
            }

            SectionCard(stringResource(Res.string.guest_list_pdf_section_people)) {
                GuestListPdfPeopleSection(
                    entries = entries,
                    isComputing = isComputing,
                    externals = prefs.externals,
                    excludedIds = excludedIds,
                    onEntryIncludedChange = { id, included ->
                        excludedIds = if (included) excludedIds - id else excludedIds + id
                    },
                    onExternalIncludedChange = { id, included ->
                        updatePrefs { p -> p.copy(externals = p.externals.map { if (it.id == id) it.copy(included = included) else it }) }
                    },
                    onDeleteExternal = { id ->
                        updatePrefs { p -> p.copy(externals = p.externals.filter { it.id != id }) }
                    },
                    onAddExternal = { person -> updatePrefs { it.copy(externals = it.externals + person) } },
                    customTypeSuggestions = remember(prefs.externals) {
                        GuestListPdfSetup.customTypeSuggestions(prefs.externals)
                    },
                )
            }

            SectionCard(stringResource(Res.string.guest_list_pdf_section_layout)) {
                ChoiceRow(
                    label = stringResource(Res.string.guest_list_pdf_columns),
                    choices = COLUMN_CHOICES.map { it to it.toString() },
                    selected = prefs.columns,
                    onSelected = { n -> updatePrefs { it.copy(columns = n) } },
                )
                SwitchRow(stringResource(Res.string.guest_list_pdf_show_type), prefs.showType) { v ->
                    updatePrefs { it.copy(showType = v) }
                }
                // Grouping by type would show the type through the section titles: A-Z only when it is hidden.
                if (GuestListPdfSetup.showsGrouping(prefs)) {
                    ChoiceRow(
                        label = stringResource(Res.string.guest_list_pdf_grouping),
                        choices = listOf(
                            GuestListGrouping.ALPHABETICAL.name to stringResource(Res.string.guest_list_pdf_grouping_alpha),
                            GuestListGrouping.BY_TYPE.name to stringResource(Res.string.guest_list_pdf_grouping_type),
                        ),
                        selected = GuestListPdfSetup.grouping(prefs).name,
                        onSelected = { g -> updatePrefs { it.copy(grouping = g) } },
                    )
                }
                // Row heights are fixed in 2 and 3 columns: density only for 1 column, the saved value is kept.
                if (GuestListPdfSetup.showsDensity(prefs)) {
                    ChoiceRow(
                        label = stringResource(Res.string.guest_list_pdf_density),
                        choices = listOf(
                            false to stringResource(Res.string.guest_list_pdf_density_comfortable),
                            true to stringResource(Res.string.guest_list_pdf_density_compact),
                        ),
                        selected = prefs.compact,
                        onSelected = { c -> updatePrefs { it.copy(compact = c) } },
                    )
                }
                ChoiceRow(
                    label = stringResource(Res.string.guest_list_pdf_blank_lines),
                    choices = BLANK_LINE_CHOICES.map { it to it.toString() },
                    selected = prefs.blankLines,
                    onSelected = { n -> updatePrefs { it.copy(blankLines = n) } },
                )
                SwitchRow(stringResource(Res.string.guest_list_pdf_checkboxes), prefs.checkboxes) { v ->
                    updatePrefs { it.copy(checkboxes = v) }
                }
                SwitchRow(stringResource(Res.string.guest_list_pdf_topography), prefs.topography) { v ->
                    updatePrefs { it.copy(topography = v) }
                }
                GuestListPdfLogoSection(
                    hasAssociationLogo = associationLogo != null,
                    showLogo = prefs.showLogo,
                    onShowLogoChange = { v -> updatePrefs { it.copy(showLogo = v) } },
                    showPartnerLogo = prefs.showPartnerLogo,
                    onShowPartnerLogoChange = { v -> updatePrefs { it.copy(showPartnerLogo = v) } },
                    partnerLogoPng = partnerLogo?.png,
                    onPartnerLogoChange = { png -> partnerLogo = GuestListPdfSetup.readableLogo(png, ::readPdfImageSize) },
                )
            }

            SectionCard(stringResource(Res.string.guest_list_pdf_section_colours)) {
                GuestListPdfThemeSection(
                    selected = GuestListPdfSetup.selectedTheme(prefs),
                    customThemes = prefs.customThemes,
                    onSelect = { id -> updatePrefs { it.copy(themeId = id) } },
                    onNewTheme = { name -> updatePrefs { GuestListPdfSetup.addTheme(it, UUID.randomUUID().toString(), name) } },
                    onThemeChange = { theme -> updatePrefs { GuestListPdfSetup.updateTheme(it, theme) } },
                    onDeleteTheme = { id -> updatePrefs { GuestListPdfSetup.deleteTheme(it, id) } },
                )
            }

            SummaryCard(totals = totals, showType = prefs.showType, isComputing = isComputing)

            if (openPreview != null) {
                OutlinedButton(onClick = openPreview, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Default.Visibility, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.guest_list_pdf_preview))
                }
            }

            OutlinedButton(
                onClick = { generate() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !isGenerating,
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(Res.string.guest_list_pdf_generating))
                } else {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.guest_list_pdf_generate))
                }
            }
            if (generationFailed) {
                Text(
                    stringResource(Res.string.guest_list_pdf_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceRow(label: String, choices: List<Pair<T, String>>, selected: T, onSelected: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelected(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
                ) { Text(text, maxLines = 1) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RankChips(prefs: GuestListPdfPrefs, onToggle: (rankName: String, selected: Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(Res.string.guest_list_pdf_ranks),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val selected = GuestListPdfSetup.selectedRanks(prefs)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // ETOILE is never offered (see GuestListPdfSetup.offeredRanks).
            GuestListPdfSetup.offeredRanks.forEach { rank ->
                val isSelected = rank in selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggle(rank.name, !isSelected) },
                    label = { Text(getRankDisplayName(rank)) },
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(totals: GuestListTotals, showType: Boolean, isComputing: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                guestListPdfSummary(totals, showType),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (isComputing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VenueSelector(
    venueName: String,
    activeVenues: List<VenueEntity>,
    allVenuesText: String,
    onSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.guest_list_pdf_venue), style = MaterialTheme.typography.bodyLarge)
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box {
                OutlinedTextField(
                    value = venueName.ifBlank { allVenuesText },
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    singleLine = true,
                )
                AdminDropdownTapArea { expanded = !expanded }
            }
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(allVenuesText) },
                    onClick = {
                        onSelected("")
                        expanded = false
                    },
                )
                activeVenues.forEach { venue ->
                    DropdownMenuItem(
                        text = { Text(venue.name) },
                        onClick = {
                            onSelected(venue.name)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/** Same date dialog as the POS report; days are Zurich calendar days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(label: String, day: LocalDate, onSelected: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(DateTimeUtils.formatGenevaDateOnly(day.atTime(12, 0).atZone(ZURICH).toInstant().toEpochMilli()))
        }
    }
    if (showPicker) {
        // DatePicker works in UTC midnight millis.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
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
                    state.selectedDateMillis?.let { ms ->
                        onSelected(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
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
