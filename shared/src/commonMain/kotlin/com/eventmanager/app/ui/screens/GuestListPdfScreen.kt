package com.eventmanager.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.guestlist.GuestListEntryKind
import com.eventmanager.app.data.guestlist.GuestListExternalPerson
import com.eventmanager.app.data.guestlist.GuestListExternalType
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfAddPersonDialog
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfPageThumbnail
import com.eventmanager.app.ui.components.guestlistpdf.GuestListPdfPreview
import com.eventmanager.app.ui.components.reportpage.ReportCard
import com.eventmanager.app.ui.components.reportpage.ReportChoiceRow
import com.eventmanager.app.ui.components.reportpage.ReportFieldButton
import com.eventmanager.app.ui.components.reportpage.ReportPageScaffold
import com.eventmanager.app.ui.components.reportpage.ReportSwitchRow
import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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

    // How many people each type would add, also while it is switched off.
    val countSelection = remember(prefs, startDay, endDay) {
        GuestListPdfSetup.selection(
            prefs.copy(includeTemporary = true, includePermanent = true, includeVolunteers = true),
            startDay, endDay, emptySet(),
        )
    }
    var typeCounts by remember { mutableStateOf<Map<GuestListEntryKind, Int>>(emptyMap()) }
    LaunchedEffect(guests, volunteers, jobs, jobTypeConfigs, venueAccesses, countSelection) {
        typeCounts = withContext(Dispatchers.Default) {
            val job = coroutineContext.job
            GuestListPdfBuilder.build(
                guests, volunteers, jobs, jobTypeConfigs, venueAccesses, countSelection,
                nowMillis = System.currentTimeMillis(), offsetHours = offsetHours, applyExclusions = false,
                checkCancelled = { job.ensureActive() },
            ).groupingBy { it.kind }.eachCount()
        }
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

    var showPeople by remember { mutableStateOf(false) }
    var showAddPerson by remember { mutableStateOf(false) }
    var showPhonePreview by remember { mutableStateOf(false) }
    val customTypeSuggestions = remember(prefs.externals) { GuestListPdfSetup.customTypeSuggestions(prefs.externals) }
    val unticked = excludedIds.size + prefs.externals.count { !it.included }

    val peopleText = if (totals.people == 1) stringResource(Res.string.guest_list_pdf_label_people_one)
    else stringResource(Res.string.guest_list_pdf_label_people).replace("%d", totals.people.toString())
    val pagesText = when (previewPages.size) {
        0 -> null
        1 -> stringResource(Res.string.guest_list_pdf_pages_one)
        else -> stringResource(Res.string.guest_list_pdf_pages_many, previewPages.size)
    }
    val headerSummary = listOfNotNull(peopleText, pagesText).joinToString(" · ")
    val volunteersText = if (totals.volunteers == 1) stringResource(Res.string.guest_list_pdf_label_volunteers_one)
    else stringResource(Res.string.guest_list_pdf_label_volunteers).replace("%d", totals.volunteers.toString())
    val guestsText = if (totals.guests == 1) stringResource(Res.string.guest_list_pdf_label_guests_one)
    else stringResource(Res.string.guest_list_pdf_label_guests).replace("%d", totals.guests.toString())
    val breakdownText = "$volunteersText, $guestsText"

    val eveningCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_section_evening)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(Res.string.guest_list_pdf_event_title)) },
                singleLine = true,
                shape = AdminShapes.tile,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            MainSwitch(
                options = listOf(
                    false to stringResource(Res.string.guest_list_pdf_mode_evening),
                    true to stringResource(Res.string.guest_list_pdf_mode_period),
                ),
                selected = prefs.periodMode,
                onSelect = { v -> updatePrefs { it.copy(periodMode = v) } },
                segmentWidth = null,
                height = 40.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            if (prefs.periodMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayField(stringResource(Res.string.guest_list_pdf_start_date), startDay, showLabel = true, modifier = Modifier.weight(1f)) { startDay = it }
                    DayField(stringResource(Res.string.guest_list_pdf_end_date), endDay, showLabel = true, modifier = Modifier.weight(1f)) { endDay = it }
                }
            } else {
                DayField(stringResource(Res.string.guest_list_pdf_date), startDay, showLabel = false, modifier = Modifier.fillMaxWidth()) { startDay = it }
            }
            PillPicker(
                label = stringResource(Res.string.guest_list_pdf_venue),
                value = prefs.venueName.ifBlank { allVenuesText },
                options = listOf("") + activeVenues.map { it.name },
                optionLabel = { it.ifBlank { allVenuesText } },
                onPick = { name -> updatePrefs { it.copy(venueName = name) } },
                height = 44.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val whoCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_section_who)) {
            ReportSwitchRow(
                stringResource(Res.string.guest_list_pdf_volunteers), prefs.includeVolunteers,
                { v -> updatePrefs { it.copy(includeVolunteers = v) } },
                count = typeCounts[GuestListEntryKind.VOLUNTEER] ?: 0,
            )
            AnimatedVisibility(prefs.includeVolunteers) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RankChips(prefs) { rankName, selected ->
                        updatePrefs { it.copy(ranks = if (selected) it.ranks + rankName else it.ranks - rankName) }
                    }
                    ReportSwitchRow(stringResource(Res.string.guest_list_pdf_unique_entries), prefs.includeUniqueEntries, { v ->
                        updatePrefs { it.copy(includeUniqueEntries = v) }
                    })
                    if (prefs.includeUniqueEntries) {
                        ReportSwitchRow(stringResource(Res.string.guest_list_pdf_show_unique_count), prefs.showUniqueCount, { v ->
                            updatePrefs { it.copy(showUniqueCount = v) }
                        })
                    }
                }
            }
            ReportSwitchRow(
                stringResource(Res.string.guest_list_pdf_permanent), prefs.includePermanent,
                { v -> updatePrefs { it.copy(includePermanent = v) } },
                count = typeCounts[GuestListEntryKind.PERMANENT_GUEST] ?: 0,
            )
            ReportSwitchRow(
                stringResource(Res.string.guest_list_pdf_temporary), prefs.includeTemporary,
                { v -> updatePrefs { it.copy(includeTemporary = v) } },
                count = typeCounts[GuestListEntryKind.TEMPORARY_GUEST] ?: 0,
            )
            // Partial access only exists over several days: one evening never has it.
            if (prefs.periodMode) {
                ReportSwitchRow(stringResource(Res.string.guest_list_pdf_partial), prefs.includePartial, { v ->
                    updatePrefs { it.copy(includePartial = v) }
                })
            }
        }
    }

    val peopleCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_section_people)) {
            val line = buildString {
                append(stringResource(Res.string.guest_list_pdf_on_list_count, totals.people))
                if (unticked > 0) append(" · ").append(stringResource(Res.string.guest_list_pdf_people_unticked, unticked))
            }
            Text(line, style = MaterialTheme.typography.bodyMedium, color = adminMutedColor())
            prefs.externals.forEach { person ->
                ExternalRow(
                    person = person,
                    onIncludedChange = { included ->
                        updatePrefs { p -> p.copy(externals = p.externals.map { if (it.id == person.id) it.copy(included = included) else it }) }
                    },
                    onDelete = { updatePrefs { p -> p.copy(externals = p.externals.filter { it.id != person.id }) } },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                OutlinedButton(onClick = { showPeople = true }, shape = AdminShapes.pill, modifier = Modifier.weight(1f)) {
                    Text(stringResource(Res.string.guest_list_pdf_people_choose), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = { showAddPerson = true }, shape = AdminShapes.pill) {
                    Icon(Icons.Default.PersonAdd, contentDescription = stringResource(Res.string.guest_list_pdf_add_person), modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    val layoutCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_section_layout)) {
            ReportChoiceRow(
                stringResource(Res.string.guest_list_pdf_columns),
                COLUMN_CHOICES.map { it to it.toString() }, prefs.columns,
                { n -> updatePrefs { it.copy(columns = n) } },
            )
            ReportSwitchRow(stringResource(Res.string.guest_list_pdf_show_type), prefs.showType, { v ->
                updatePrefs { it.copy(showType = v) }
            })
            // Grouping by type would show the type through the section titles: A-Z only when it is hidden.
            if (GuestListPdfSetup.showsGrouping(prefs)) {
                ReportChoiceRow(
                    stringResource(Res.string.guest_list_pdf_grouping),
                    listOf(
                        GuestListGrouping.ALPHABETICAL.name to stringResource(Res.string.guest_list_pdf_grouping_alpha),
                        GuestListGrouping.BY_TYPE.name to stringResource(Res.string.guest_list_pdf_grouping_type),
                    ),
                    GuestListPdfSetup.grouping(prefs).name,
                    { g -> updatePrefs { it.copy(grouping = g) } },
                )
            }
            // Row heights are fixed in 2 and 3 columns: density only for 1 column, the saved value is kept.
            if (GuestListPdfSetup.showsDensity(prefs)) {
                ReportChoiceRow(
                    stringResource(Res.string.guest_list_pdf_density),
                    listOf(
                        false to stringResource(Res.string.guest_list_pdf_density_comfortable),
                        true to stringResource(Res.string.guest_list_pdf_density_compact),
                    ),
                    prefs.compact,
                    { c -> updatePrefs { it.copy(compact = c) } },
                )
            }
            ReportChoiceRow(
                stringResource(Res.string.guest_list_pdf_blank_lines),
                BLANK_LINE_CHOICES.map { it to it.toString() }, prefs.blankLines,
                { n -> updatePrefs { it.copy(blankLines = n) } },
            )
            ReportSwitchRow(stringResource(Res.string.guest_list_pdf_checkboxes), prefs.checkboxes, { v ->
                updatePrefs { it.copy(checkboxes = v) }
            })
            ReportSwitchRow(stringResource(Res.string.guest_list_pdf_topography), prefs.topography, { v ->
                updatePrefs { it.copy(topography = v) }
            })
        }
    }

    val logosCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_logos)) {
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
    }

    val coloursCard: @Composable () -> Unit = {
        ReportCard(stringResource(Res.string.guest_list_pdf_section_colours)) {
            GuestListPdfThemeSection(
                selected = GuestListPdfSetup.selectedTheme(prefs),
                customThemes = prefs.customThemes,
                onSelect = { id -> updatePrefs { it.copy(themeId = id) } },
                onNewTheme = { name -> updatePrefs { GuestListPdfSetup.addTheme(it, UUID.randomUUID().toString(), name) } },
                onThemeChange = { theme -> updatePrefs { GuestListPdfSetup.updateTheme(it, theme) } },
                onDeleteTheme = { id -> updatePrefs { GuestListPdfSetup.deleteTheme(it, id) } },
            )
        }
    }

    ReportPageScaffold(
        title = pdfTitle,
        onBack = onBack,
        summary = headerSummary,
        error = if (generationFailed) stringResource(Res.string.guest_list_pdf_error) else null,
        generateText = stringResource(Res.string.guest_list_pdf_generate),
        generatingText = stringResource(Res.string.guest_list_pdf_generating),
        isGenerating = isGenerating,
        onGenerate = { generate() },
        settingsA = { eveningCard(); whoCard(); peopleCard() },
        settingsB = { layoutCard(); logosCard(); coloursCard() },
        side = { sideModifier ->
            GlassCard(sideModifier, shape = AdminShapes.panel) {
                Box(Modifier.fillMaxSize().background(adminFieldColor()).padding(12.dp)) {
                    GuestListPdfPreview(
                        pages = previewPages,
                        isComputing = isPreviewComputing,
                        failed = previewFailed,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        },
        phoneContent = {
            PhoneSummaryCard(
                firstPage = previewPages.firstOrNull(),
                peopleText = peopleText,
                detail = listOfNotNull(
                    if (prefs.showType) breakdownText else null,
                    pagesText,
                ).joinToString(" · "),
                onOpen = { showPhonePreview = true },
            )
            eveningCard(); whoCard(); peopleCard(); layoutCard(); logosCard(); coloursCard()
        },
        modifier = modifier,
    )

    if (showPeople) {
        AdminDialog(
            onDismissRequest = { showPeople = false },
            title = stringResource(Res.string.guest_list_pdf_section_people),
            maxWidth = 560.dp,
        ) {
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
                customTypeSuggestions = customTypeSuggestions,
            )
        }
    }
    if (showAddPerson) {
        GuestListPdfAddPersonDialog(
            customTypeSuggestions = customTypeSuggestions,
            onDismiss = { showAddPerson = false },
            onAdd = { person ->
                updatePrefs { it.copy(externals = it.externals + person) }
                showAddPerson = false
            },
        )
    }
    if (showPhonePreview) {
        PhonePreviewWindow(
            pages = previewPages,
            isComputing = isPreviewComputing,
            failed = previewFailed,
            onClose = { showPhonePreview = false },
        )
    }
}

/** Phone: the first page in small, the count and a way into the full preview. */
@Composable
private fun PhoneSummaryCard(firstPage: PdfPage?, peopleText: String, detail: String, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = AdminShapes.row,
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(62.dp).height(88.dp), contentAlignment = Alignment.Center) {
                if (firstPage != null) GuestListPdfPageThumbnail(firstPage, Modifier.fillMaxSize())
                else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(peopleText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(Res.string.guest_list_pdf_open_preview),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.primary)
        }
    }
}

/** Phone: the preview over the whole screen, with a back arrow. */
@Composable
private fun PhonePreviewWindow(pages: List<PdfPage>, isComputing: Boolean, failed: Boolean, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                AdminPhoneHeader(
                    title = stringResource(Res.string.guest_list_pdf_preview),
                    onBack = onClose,
                    backDescription = stringResource(Res.string.close),
                )
                Box(Modifier.weight(1f).fillMaxWidth().background(adminFieldColor()).padding(8.dp)) {
                    GuestListPdfPreview(pages = pages, isComputing = isComputing, failed = failed, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** A person added by hand: tick to keep on the list, type, delete. */
@Composable
private fun ExternalRow(person: GuestListExternalPerson, onIncludedChange: (Boolean) -> Unit, onDelete: () -> Unit) {
    val type = when (person.type) {
        GuestListExternalType.GUEST -> stringResource(Res.string.guest_list_pdf_type_guest)
        GuestListExternalType.VOLUNTEER -> stringResource(Res.string.guest_list_pdf_type_volunteer)
        GuestListExternalType.CUSTOM -> person.customType.trim()
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Checkbox(checked = person.included, onCheckedChange = onIncludedChange)
        Text(
            buildString {
                append(person.name)
                if (person.plusOnes > 0) append(" (+").append(person.plusOnes).append(')')
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (person.included) MaterialTheme.colorScheme.onSurface else adminMutedColor(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (type.isNotBlank()) Text(type, style = MaterialTheme.typography.bodySmall, color = adminMutedColor(), maxLines = 1)
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.delete), modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RankChips(prefs: GuestListPdfPrefs, onToggle: (rankName: String, selected: Boolean) -> Unit) {
    val selected = GuestListPdfSetup.selectedRanks(prefs)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        // ETOILE is never offered (see GuestListPdfSetup.offeredRanks).
        GuestListPdfSetup.offeredRanks.forEach { rank ->
            val isSelected = rank in selected
            AdminFilterPill(
                label = getRankDisplayName(rank),
                selected = isSelected,
                onClick = { onToggle(rank.name, !isSelected) },
                height = 34.dp,
            )
        }
    }
}

/** A day picked in a calendar; days are Zurich calendar days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayField(label: String, day: LocalDate, showLabel: Boolean, modifier: Modifier = Modifier, onSelected: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (showLabel) Text(label, style = MaterialTheme.typography.labelMedium, color = adminMutedColor())
        ReportFieldButton(
            icon = Icons.Default.CalendarToday,
            text = DateTimeUtils.formatGenevaDateOnly(day.atTime(12, 0).atZone(ZURICH).toInstant().toEpochMilli()),
            onClick = { showPicker = true },
            description = label,
            modifier = Modifier.fillMaxWidth(),
        )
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
