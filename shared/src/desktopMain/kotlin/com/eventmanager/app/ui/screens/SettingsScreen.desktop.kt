package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.settings.SettingsTextField
import com.eventmanager.app.ui.components.settings.SettingsOutlinedButton
import com.eventmanager.app.ui.components.settings.SettingsButton
import com.eventmanager.app.ui.components.settings.SettingsAlertDialog
import com.eventmanager.app.ui.components.settings.SettingsCard
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import com.eventmanager.app.ui.components.settings.nav.settingsNavAnimated
import com.eventmanager.app.ui.components.settings.nav.settingsPageEnter
import com.eventmanager.app.ui.components.settings.nav.LocalSettingsAnchors
import com.eventmanager.app.ui.components.settings.nav.SettingsAnchorHeader
import com.eventmanager.app.ui.components.settings.nav.SettingsAnchorRegistry
import com.eventmanager.app.ui.components.settings.nav.SettingsChildId
import com.eventmanager.app.ui.components.settings.nav.SettingsChildKind
import com.eventmanager.app.ui.components.settings.nav.SettingsNavInput
import com.eventmanager.app.ui.components.settings.nav.SettingsNavTarget
import com.eventmanager.app.ui.components.settings.nav.SettingsNavTargetSaver
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.components.settings.nav.buildSettingsNav
import com.eventmanager.app.ui.components.settings.nav.defaultTarget
import com.eventmanager.app.ui.components.settings.nav.expandedAfterSelect
import com.eventmanager.app.ui.components.settings.nav.settingsAnchor
import com.eventmanager.app.ui.components.settings.nav.settingsAnchorContent
import com.eventmanager.app.ui.components.settings.nav.settingsChildTitle
import com.eventmanager.app.ui.components.settings.nav.settingsPageIcon
import com.eventmanager.app.ui.components.settings.nav.settingsPageTitle
import com.eventmanager.app.ui.components.settings.nav.toggleExpanded
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.sync.FileAppLogger
import com.eventmanager.app.data.sync.ServiceAccountJsonParser
import com.eventmanager.app.data.sync.ServiceAccountKeyInfo
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.ui.components.AppInformationPanel
import com.eventmanager.app.ui.components.FactoryResetSettingsSection
import com.eventmanager.app.ui.components.AppUpdateFlowDialog
import com.eventmanager.app.ui.components.BackgroundAnimationSettingsSection
import com.eventmanager.app.ui.components.UpdateSourcesDialog
import com.eventmanager.app.ui.components.BackgroundAnimationSettingsTarget
import com.eventmanager.app.ui.components.ColorThemePicker
import com.eventmanager.app.ui.components.DesktopAdminNavLayoutPicker
import com.eventmanager.app.ui.components.ThemeModePicker
import com.eventmanager.app.ui.components.toBiometricAdminProfileLink
import com.eventmanager.app.platform.DesktopAppEraser
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.createAppStorage
import com.eventmanager.app.platform.createBiometricAuth
import com.eventmanager.app.platform.AppBuildInfo
import com.eventmanager.app.platform.hardware.DesktopBleReaderScanner
import com.eventmanager.app.platform.hardware.DesktopExternalNfcReader
import com.eventmanager.app.platform.hardware.WindowsAcsPcscSetup
import com.eventmanager.app.platform.openUrl
import com.eventmanager.app.ui.components.BleReaderPickerDialog
import com.eventmanager.app.ui.components.BiometricAdminVerificationDialog
import com.eventmanager.app.ui.components.BiometricOrgEnrollmentWizard
import com.eventmanager.app.data.sync.BiometricAdminOrgEnrollment
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseOrgAbbreviation
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ActiveVolunteersDialog
import com.eventmanager.app.ui.components.CleanupInactiveVolunteersDialog
import com.eventmanager.app.ui.components.SyncStatusDialog
import com.eventmanager.app.ui.platform.ServiceAccountKeyUploadButton
import com.eventmanager.app.ui.platform.EmailLogoUploadSection
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.ui.platform.AppAppearanceState
import com.eventmanager.app.ui.desktop.AdminNavLayout
import com.eventmanager.app.ui.platform.applyLocaleChange
import com.eventmanager.app.ui.platform.applyThemeAppearanceChange
import com.eventmanager.app.ui.platform.isAppIconChangeSupported
import com.eventmanager.app.ui.platform.showPlatformToast
import com.eventmanager.app.ui.theme.ThemeMode
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The pages this screen can show. The menu itself is described by the shared settings nav model. */
private enum class DesktopSettingsNav {
    SyncConnection,
    SyncTeam,
    SyncOnline,
    SyncBackup,
    SyncSheets,
    Association,
    Spaces,
    PhotoBoothAdmin,
    Onboarding,
    Email,
    Maintenance,
    Catalog,
    ExternalReader,
    Appearance,
    Announcements,
    Localization,
    Developer,
    About,
    Cloakroom,
    PhotoBooth,
}

/** The page of this screen that shows a menu target. */
private fun SettingsNavTarget.toDesktopSection(): DesktopSettingsNav = when (page) {
    SettingsPageId.Sync -> when (child) {
        SettingsChildId.SyncTeam -> DesktopSettingsNav.SyncTeam
        SettingsChildId.SyncBackup -> DesktopSettingsNav.SyncBackup
        SettingsChildId.SyncSheets -> DesktopSettingsNav.SyncSheets
        else -> DesktopSettingsNav.SyncConnection
    }
    SettingsPageId.Online -> DesktopSettingsNav.SyncOnline
    SettingsPageId.Association -> DesktopSettingsNav.Association
    SettingsPageId.Spaces -> DesktopSettingsNav.Spaces
    SettingsPageId.Catalog -> DesktopSettingsNav.Catalog
    SettingsPageId.Email -> DesktopSettingsNav.Email
    SettingsPageId.PhotoBoothAdmin -> DesktopSettingsNav.PhotoBoothAdmin
    SettingsPageId.Onboarding -> DesktopSettingsNav.Onboarding
    SettingsPageId.Maintenance -> DesktopSettingsNav.Maintenance
    SettingsPageId.Appearance -> DesktopSettingsNav.Appearance
    SettingsPageId.Localization -> DesktopSettingsNav.Localization
    SettingsPageId.ExternalReader -> DesktopSettingsNav.ExternalReader
    SettingsPageId.Announcements -> DesktopSettingsNav.Announcements
    SettingsPageId.About -> DesktopSettingsNav.About
    SettingsPageId.Developer -> DesktopSettingsNav.Developer
    SettingsPageId.Cloakroom -> DesktopSettingsNav.Cloakroom
    SettingsPageId.PhotoBooth -> DesktopSettingsNav.PhotoBooth
}

@Composable
actual fun SettingsScreen(
    viewModel: EventManagerViewModel,
    onNavigateToJobTypeManagement: () -> Unit,
    onNavigateToVenueManagement: () -> Unit,
    onNavigateToSalesSheetItemManagement: () -> Unit,
    onNavigateToGuestFormManagement: () -> Unit,
    variant: SettingsScreenVariant,
    modifier: Modifier,
    onDesktopAdminNavLayoutChanged: () -> Unit,
    onFactoryResetComplete: () -> Unit,
    onNavigateToCloakroomManagement: () -> Unit,
    cloakroom: com.eventmanager.app.ui.screens.cloakroom.CloakroomSettingsEntry?,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(createAppStorage(platformContext)) }
    val scope = rememberCoroutineScope()

    var spreadsheetId by remember { mutableStateOf(settingsManager.getSpreadsheetId()) }
    var guestListSheet by remember { mutableStateOf(settingsManager.getGuestListSheet()) }
    var volunteerSheet by remember { mutableStateOf(settingsManager.getVolunteerSheet()) }
    var jobsSheet by remember { mutableStateOf(settingsManager.getJobsSheet()) }
    var jobTypesSheet by remember { mutableStateOf(settingsManager.getJobTypesSheet()) }
    var venuesSheet by remember { mutableStateOf(settingsManager.getVenuesSheet()) }
    var salesItemsSheet by remember { mutableStateOf(settingsManager.getSalesItemsSheet()) }
    var transfersSheet by remember { mutableStateOf(settingsManager.getTransfersSheet()) }
    var tempGuestListSheet by remember { mutableStateOf(settingsManager.getTempGuestListSheet()) }
    var settingsSheet by remember { mutableStateOf(settingsManager.getSettingsSheet()) }
    var syncInterval by remember { mutableStateOf(settingsManager.getSyncInterval()) }
    var uploadStatus by remember { mutableStateOf<String?>(null) }
    val firebaseSignInFeedbackState = remember { mutableStateOf<String?>(null) }
    val firebaseAuthEmailState = remember { mutableStateOf(settingsManager.getFirebaseAuthEmail()) }
    var firebaseAuthEmail by firebaseAuthEmailState
    val temporaryGuestFeaturesEnabled = viewModel.isTemporaryGuestFeaturesEnabled()
    var migrationWizard by remember { mutableStateOf<com.eventmanager.app.data.remote.MigrationDirection?>(null) }
    val isFirebaseBackend =
        settingsManager.getBackendType() == com.eventmanager.app.data.remote.BackendType.FIREBASE
    val platformFileManager = remember(platformContext) { PlatformFileManager(platformContext) }
    val serviceAccountConfigured = platformFileManager.getServiceAccountFile() != null

    var showUpdateResultDialog by remember { mutableStateOf(false) }
    var showUpdateSourcesDialog by remember { mutableStateOf(false) }
    var showBleReaderPicker by remember { mutableStateOf(false) }
    var externalBleReaderMac by remember { mutableStateOf(settingsManager.getExternalBleReaderMac()) }
    var externalBleReaderName by remember { mutableStateOf(settingsManager.getExternalBleReaderName()) }
    var externalReaderTestRunning by remember { mutableStateOf(false) }
    var externalReaderTestDialogMessage by remember { mutableStateOf<String?>(null) }
    var externalReaderTestDialogSuccess by remember { mutableStateOf(false) }
    var showPcscReadersDialog by remember { mutableStateOf(false) }
    var pcscReadersListing by remember { mutableStateOf("") }
    var usbReaderConnected by remember { mutableStateOf(DesktopExternalNfcReader.isUsbConnected()) }
    var usbReaderName by remember { mutableStateOf("") }
    var bleReaderLinked by remember { mutableStateOf(DesktopExternalNfcReader.isBleLinkActive(settingsManager)) }
    var bleLinkState by remember {
        mutableStateOf(DesktopExternalNfcReader.bleLinkState(settingsManager))
    }
    val isWindowsDesktop = remember { WindowsAcsPcscSetup.isWindows() }
    var acsDriverProbeSummary by remember { mutableStateOf<String?>(null) }
    var acsEscapeBusy by remember { mutableStateOf(false) }
    var acsEscapeResultMessage by remember { mutableStateOf<String?>(null) }
    var acsEscapeRelevant by remember { mutableStateOf(true) }
    var acsStackIsNative by remember { mutableStateOf(false) }
    var nfcSetupHelpExpanded by remember { mutableStateOf(false) }
    var nfcAdvancedExpanded by remember { mutableStateOf(false) }

    var showInstructions by remember { mutableStateOf(false) }
    var showCleanupDialog by remember { mutableStateOf(false) }
    var showActiveVolunteersDialog by remember { mutableStateOf(false) }
    var showFactoryResetDialog by remember { mutableStateOf(false) }
    var factoryResetInProgress by remember { mutableStateOf(false) }
    var showUninstallDataDialog by remember { mutableStateOf(false) }
    var uninstallDataInProgress by remember { mutableStateOf(false) }
    val cacheClearedMsg = stringResource(Res.string.app_cache_cleared)

    // The certificate editor links to the logo setting, which lives in Association.
    var openAssociationRequested by remember { mutableStateOf(false) }
    // One set of sync bindings for the whole screen: the sync pages read it, and its org-admin
    // check also gates the institution-wide settings below (no second role check).
    val syncBindings = com.eventmanager.app.ui.components.settings.rememberSyncSettingsBindings(
        viewModel = viewModel,
        settingsManager = settingsManager,
        platformContext = platformContext,
        onOpenFirebaseGuide = { showInstructions = true },
        onOpenMigration = { migrationWizard = it },
        authEmailState = firebaseAuthEmailState,
        signInFeedbackState = firebaseSignInFeedbackState,
        onStatusMessage = { uploadStatus = it },
        scope = scope,
        onOpenLogoSettings = { openAssociationRequested = true },
    )
    val isFirebaseOrgAdmin = syncBindings.isOrgAdmin
    val canEditInstitutionSettings = com.eventmanager.app.data.security.canEditSyncedInstitutionSettings(
        backendType = settingsManager.getBackendType(),
        isFirebaseOrgAdmin = isFirebaseOrgAdmin,
    )
    val canEditBilleterieSendSetting = com.eventmanager.app.data.security.canEditAnnouncementsNonAdminSendSetting(
        backendType = settingsManager.getBackendType(),
        isFirebaseOrgAdmin = isFirebaseOrgAdmin,
    )

    val enabledSpaces by viewModel.enabledSpaces.collectAsState()
    val guestFormsEnabledForNav by viewModel.guestFormsEnabled.collectAsState()
    val navGroups = remember(variant, isFirebaseBackend, enabledSpaces, guestFormsEnabledForNav) {
        buildSettingsNav(
            SettingsNavInput(
                variant = variant,
                isFirebase = isFirebaseBackend,
                isDesktop = true,
                photoBoothEnabled = enabledSpaces.photobooth,
                onboardingEnabled = enabledSpaces.onboarding,
                posEnabled = enabledSpaces.pos,
                cloakroomEnabled = enabledSpaces.cloakroom,
                guestFormsEnabled = guestFormsEnabledForNav,
            )
        )
    }
    val navPages = navGroups.flatMap { it.pages }
    var selectedTarget by rememberSaveable(variant, stateSaver = SettingsNavTargetSaver) {
        mutableStateOf(navPages.first().defaultTarget())
    }
    var expandedPages by remember(variant) { mutableStateOf(expandedAfterSelect(navGroups, selectedTarget)) }
    // Counts the clicks on a sub-category, so a second click on the same one scrolls back to it.
    var anchorRequest by remember { mutableStateOf(0) }
    val selectedSection = selectedTarget.toDesktopSection()
    // The one "page animations" setting, and off whenever the admin shell has the animations off.
    val navAnimated = settingsNavAnimated(com.eventmanager.app.ui.platform.AppAppearanceState.animations)
    val detailScroll = remember(selectedSection) { ScrollState(0) }
    val anchorRegistry = remember(selectedSection) { SettingsAnchorRegistry() }
    val anchorTopMarginPx = with(LocalDensity.current) { 12.dp.roundToPx() }

    fun openTarget(target: SettingsNavTarget) {
        selectedTarget = target
        expandedPages = expandedAfterSelect(navGroups, target)
        anchorRequest++
    }
    LaunchedEffect(openAssociationRequested) {
        if (!openAssociationRequested) return@LaunchedEffect
        openAssociationRequested = false
        if (navPages.any { it.id == SettingsPageId.Association }) {
            openTarget(SettingsNavTarget(SettingsPageId.Association, SettingsChildId.AssociationLogo))
        }
    }
    // Another screen asked for a page (the Intégration board's « Relier un formulaire »): open it once.
    val pageRequest by viewModel.settingsPageRequest.collectAsState()
    LaunchedEffect(pageRequest, navGroups) {
        val requested = pageRequest ?: return@LaunchedEffect
        viewModel.consumeSettingsPageRequest()
        navPages.firstOrNull { it.id == requested }?.let { openTarget(it.defaultTarget()) }
    }
    LaunchedEffect(navGroups) {
        // A page can disappear while it is open (a space switched off, a backend change).
        val page = navPages.firstOrNull { it.id == selectedTarget.page }
        if (page == null) {
            openTarget(navPages.first().defaultTarget())
        } else if (selectedTarget.child != null && selectedTarget.child !in page.children) {
            openTarget(page.defaultTarget())
        }
    }
    LaunchedEffect(selectedTarget, anchorRequest) {
        val child = selectedTarget.child
        if (child == null || child.kind != SettingsChildKind.Anchor) return@LaunchedEffect
        anchorRegistry.scrollTo(child, detailScroll, animated = navAnimated, topMarginPx = anchorTopMarginPx)
    }

    val serviceAccountKeyInfo = remember(uploadStatus, selectedSection) {
        platformFileManager.readServiceAccountJson()?.let { ServiceAccountJsonParser.parse(it) }
    }

    val syncStatusMessage by viewModel.syncStatusMessage.collectAsState()
    val showSyncStatusDialog by viewModel.showSyncStatusDialog.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val announcementsVenues by viewModel.venues.collectAsState()
    val guestFormsEnabled by viewModel.guestFormsEnabled.collectAsState()
    val billeterieSendEnabled by viewModel.announcementsBilleterieSendEnabled.collectAsState()

    val readerClearedToast = stringResource(Res.string.external_reader_cleared_toast)

    fun saveSheetsConfig() {
        settingsManager.saveSpreadsheetId(spreadsheetId.trim())
        settingsManager.saveGuestListSheet(guestListSheet.trim())
        settingsManager.saveVolunteerSheet(volunteerSheet.trim())
        settingsManager.saveJobsSheet(jobsSheet.trim())
        settingsManager.saveJobTypesSheet(jobTypesSheet.trim())
        settingsManager.saveVenuesSheet(venuesSheet.trim())
        settingsManager.saveSalesItemsSheet(salesItemsSheet.trim())
        settingsManager.saveTransfersSheet(transfersSheet.trim())
        settingsManager.saveTempGuestListSheet(tempGuestListSheet.trim())
        settingsManager.saveSettingsSheet(settingsSheet.trim())
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection != DesktopSettingsNav.ExternalReader) return@LaunchedEffect
        while (isActive) {
            val status = withContext(Dispatchers.IO) {
                DesktopExternalNfcReader.refreshStatus(settingsManager)
            }
            usbReaderConnected = status.usbConnected
            usbReaderName = status.usbName.orEmpty()
            bleReaderLinked = status.bleAvailable
            bleLinkState = status.bleLinkState
            delay(1500)
        }
    }

    // Transparent: the admin's animated background shows around the menu and the cards.
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
    ) {
        DesktopSettingsSidebar(
            groups = navGroups,
            selected = selectedTarget,
            expanded = expandedPages,
            onToggleExpanded = { expandedPages = toggleExpanded(expandedPages, it) },
            onSelect = { target ->
                when (target.child) {
                    SettingsChildId.CatalogShiftTypes -> onNavigateToJobTypeManagement()
                    SettingsChildId.CatalogSalesItems -> onNavigateToSalesSheetItemManagement()
                    SettingsChildId.CatalogVenues -> onNavigateToVenueManagement()
                    SettingsChildId.CatalogCloakroom -> onNavigateToCloakroomManagement()
                    SettingsChildId.CatalogGuestForms -> onNavigateToGuestFormManagement()
                    else -> {
                        if (target.child == SettingsChildId.NfcSetup) nfcSetupHelpExpanded = true
                        if (target.child == SettingsChildId.NfcAdvanced) nfcAdvancedExpanded = true
                        if (target.child == null && target.page == selectedTarget.page) {
                            scope.launch { detailScroll.scrollTo(0) }
                        }
                        openTarget(target)
                    }
                }
            },
            animated = navAnimated,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val openPage = navPages.firstOrNull { it.id == selectedTarget.page }
            DesktopSettingsDetailHeader(
                title = selectedTarget.child
                    ?.takeIf { it.kind == SettingsChildKind.SubPage }
                    ?.let { settingsChildTitle(it) }
                    ?: settingsPageTitle(selectedTarget.page),
                icon = settingsPageIcon(selectedTarget.page),
                // The blocks of the page, as pills that scroll to them (the menu lists them too).
                anchors = openPage?.children?.filter { it.kind == SettingsChildKind.Anchor }.orEmpty(),
                selectedAnchor = selectedTarget.child,
                onAnchor = { child -> openPage?.let { openTarget(SettingsNavTarget(it.id, child)) } },
            )
            CompositionLocalProvider(LocalSettingsAnchors provides anchorRegistry) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(detailScroll)
                    .settingsAnchorContent(anchorRegistry)
                    .padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 96.dp)
                    // A page switch comes in like every view change of the admin pages (fade through).
                    .settingsPageEnter(key = selectedSection, animated = navAnimated),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Variant-specific background animation is embedded in Appearance below.

        if (variant == SettingsScreenVariant.CloakroomBasic && cloakroom != null) {
            DesktopSettingsCategory(
                section = DesktopSettingsNav.Cloakroom,
                selectedSection = selectedSection,
                title = stringResource(Res.string.cloakroom_mode),
                icon = Icons.Default.Checkroom,
            ) {
                com.eventmanager.app.ui.screens.cloakroom.CloakroomSettingsContent(
                    settingsManager = settingsManager,
                    entry = cloakroom,
                    showVibration = false,
                )
            }
        }

        if (variant == SettingsScreenVariant.PhotoBoothBasic) {
            DesktopSettingsCategory(
                section = DesktopSettingsNav.PhotoBooth,
                selectedSection = selectedSection,
                title = stringResource(Res.string.photobooth_mode),
                icon = Icons.Default.PhotoCamera,
            ) {
                com.eventmanager.app.ui.screens.photobooth.PhotoBoothSettingsContent(
                    settingsManager = settingsManager,
                    platformContext = platformContext,
                )
            }
        }

        if (variant == SettingsScreenVariant.Full) {
            DesktopSettingsCategory(
                section = DesktopSettingsNav.SyncConnection,
                selectedSection = selectedSection,
                title = stringResource(Res.string.sync_connection_page_title),
                icon = Icons.Default.CloudSync,
            ) {
                if (isFirebaseBackend) {
                    com.eventmanager.app.ui.components.settings.SyncConnectionPage(syncBindings, showTitle = false)
                } else {
                    com.eventmanager.app.ui.components.settings.SheetsConnectionPage(
                        spreadsheetId = spreadsheetId,
                        onSpreadsheetIdChange = { spreadsheetId = it },
                        keyReady = serviceAccountKeyInfo != null,
                        keyDetails = serviceAccountKeyInfo?.let { info ->
                            stringResource(Res.string.email_colon, info.clientEmail) + "\n" +
                                stringResource(Res.string.project_colon, info.projectId)
                        },
                        onSave = { saveSheetsConfig() },
                        onOpenGuide = { showInstructions = true },
                        keyActions = {
                            ServiceAccountKeyUploadButton(
                                platformContext = platformContext,
                                onStatusUpdate = { uploadStatus = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            uploadStatus?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        sheetNameFields = {
                            SheetNameField(stringResource(Res.string.guest_list_sheet_label), guestListSheet) { guestListSheet = it }
                            SheetNameField(stringResource(Res.string.volunteer_sheet_label), volunteerSheet) { volunteerSheet = it }
                            SheetNameField(stringResource(Res.string.shifts_sheet_label), jobsSheet) { jobsSheet = it }
                            SheetNameField(stringResource(Res.string.shift_types_sheet_label), jobTypesSheet) { jobTypesSheet = it }
                            SheetNameField(stringResource(Res.string.venues_sheet_label), venuesSheet) { venuesSheet = it }
                            SheetNameField(stringResource(Res.string.sales_items_sheet_label), salesItemsSheet) { salesItemsSheet = it }
                            SheetNameField(stringResource(Res.string.transfers_sheet_label), transfersSheet) { transfersSheet = it }
                            SheetNameField(stringResource(Res.string.temp_guest_list_sheet_label), tempGuestListSheet) { tempGuestListSheet = it }
                            SheetNameField(stringResource(Res.string.settings_sheet_label), settingsSheet) { settingsSheet = it }
                        },
                    )
                }
            }
            // Firebase-only and Sheets-only pages are also gated here, so a stale selection never
            // renders a page (and its network calls) for the other backend, even for one frame.
            if (isFirebaseBackend) {
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.SyncTeam,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.sync_team_page_title),
                    icon = Icons.Default.Group,
                ) {
                    com.eventmanager.app.ui.components.settings.SyncTeamPage(syncBindings, showTitle = false)
                }
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.SyncOnline,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.sync_online_page_title),
                    icon = Icons.Default.Public,
                ) {
                    com.eventmanager.app.ui.components.settings.SyncOnlinePage(syncBindings, showTitle = false)
                }
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.SyncBackup,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.sync_backup_page_title),
                    icon = Icons.Default.Backup,
                ) {
                    com.eventmanager.app.ui.components.settings.SyncBackupPage(syncBindings, showTitle = false)
                }
            } else {
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.SyncSheets,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.sync_sheets_page_title),
                    icon = Icons.Default.Sync,
                ) {
                    com.eventmanager.app.ui.components.settings.SheetsSyncPage(
                        b = syncBindings,
                        isSyncing = isSyncing,
                        syncIntervalMinutes = syncInterval,
                        onSyncIntervalChange = { minutes ->
                            syncInterval = minutes
                            settingsManager.saveSyncInterval(minutes)
                            viewModel.updateSyncInterval()
                        },
                        onTestSyncStatus = { viewModel.testSyncStatus() },
                        showTitle = false,
                    )
                }
            }
        }

        if (variant == SettingsScreenVariant.Full) {
            DesktopSettingsCategory(
                section = DesktopSettingsNav.Association,
                selectedSection = selectedSection,
                title = stringResource(Res.string.settings_category_association),
                icon = Icons.Default.Business,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.AssociationLogo),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DesktopAssociationLogoSettings(
                        settingsManager = settingsManager,
                        editable = canEditInstitutionSettings,
                        onInstitutionLogoBytes = { viewModel.setInstitutionLogo(it) },
                    )
                }
                Spacer(Modifier.height(24.dp))
                Column(modifier = Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.AssociationRanks)) {
                    com.eventmanager.app.ui.components.settings.RankNamesSettingsSection(
                        initial = remember { settingsManager.getCustomRankNames() },
                        editable = canEditInstitutionSettings,
                        onChange = { viewModel.saveCustomRankNames(it) },
                    )
                }
                Spacer(Modifier.height(24.dp))
                // Currency and credit margin belong to the association, not to this device.
                SettingsAnchorHeader(SettingsChildId.AssociationCurrency)
                if (!canEditInstitutionSettings) {
                    Text(
                        stringResource(Res.string.institution_settings_firebase_admin_only),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                DesktopCurrencyPicker(
                    selectedCurrency = settingsManager.getCurrencyCode(),
                    onCurrencySelected = {
                        settingsManager.saveCurrencyCode(it)
                        viewModel.backupInstitutionSettingsToSheets()
                    },
                    editable = canEditInstitutionSettings,
                )
                if (enabledSpaces.pos) {
                    Spacer(Modifier.height(12.dp))
                    DesktopPurchaseCreditBufferSetting(
                        settingsManager = settingsManager,
                        onSyncedSettingChanged = {
                            viewModel.backupInstitutionSettingsToSheets()
                        },
                        editable = canEditInstitutionSettings,
                    )
                }
            }
            DesktopSettingsCategory(
                section = DesktopSettingsNav.Spaces,
                selectedSection = selectedSection,
                title = stringResource(Res.string.settings_category_spaces),
                icon = Icons.Default.Apps,
            ) {
                com.eventmanager.app.ui.components.settings.SpacesSettingsContent(
                    spaces = enabledSpaces,
                    cloakroomAvailable = isFirebaseBackend,
                    canEdit = canEditInstitutionSettings,
                    onChange = viewModel::setSpaceEnabled,
                )
            }
            if (enabledSpaces.photobooth) {
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.PhotoBoothAdmin,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.photobooth_mode),
                    icon = Icons.Default.PhotoCamera,
                ) {
                    var photoBoothDialog by remember { mutableStateOf<com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothAdminDialog?>(null) }
                    com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothAdminContent(
                        viewModel = viewModel,
                        canEdit = canEditInstitutionSettings,
                        onOpenAppearance = { photoBoothDialog = com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothAdminDialog.APPEARANCE },
                        onOpenGallery = { photoBoothDialog = com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothAdminDialog.GALLERY },
                        service = { com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothServiceSection(viewModel) },
                    )
                    com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothAdminDialogHost(photoBoothDialog, viewModel, canEditInstitutionSettings) { photoBoothDialog = null }
                }
            }
            if (enabledSpaces.onboarding) {
                DesktopSettingsCategory(
                    section = DesktopSettingsNav.Onboarding,
                    selectedSection = selectedSection,
                    title = stringResource(Res.string.onboarding_title),
                    icon = Icons.Default.HowToReg,
                ) {
                    com.eventmanager.app.ui.components.settings.OnboardingSettingsContent(viewModel, canEditInstitutionSettings)
                }
            }
        }

        // E-mail settings belong to the admin only, not to the POS or Billetterie.
        if (variant == SettingsScreenVariant.Full) {
            DesktopSettingsCategory(
            section = DesktopSettingsNav.Email,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_email),
            icon = Icons.Default.Email,
        ) {
                DesktopEmailTemplateSettings(
                    settingsManager,
                    onSyncedSettingChanged = {
                        viewModel.backupInstitutionSettingsToSheets()
                    },
                    editable = canEditInstitutionSettings,
                    temporaryFeaturesEnabled = temporaryGuestFeaturesEnabled,
                )
            }
        }

        if (variant == SettingsScreenVariant.Full) {
            DesktopSettingsCategory(
            section = DesktopSettingsNav.Maintenance,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_maintenance),
            icon = Icons.Default.Build,
        ) {
                com.eventmanager.app.ui.components.settings.MaintenanceSettingsContent(
                    onShowActivity = { showActiveVolunteersDialog = true },
                    onCleanup = { showCleanupDialog = true },
                    onCheckUpdates = {
                        viewModel.checkForAppUpdates()
                        showUpdateResultDialog = true
                    },
                    onUpdateSources = { showUpdateSourcesDialog = true },
                    onClearCache = {
                        viewModel.clearAppData()
                        showPlatformToast(platformContext, cacheClearedMsg)
                    },
                    onFactoryReset = { showFactoryResetDialog = true },
                    onUninstall = { showUninstallDataDialog = true },
                )
            }

            DesktopSettingsCategory(
                section = DesktopSettingsNav.Catalog,
                selectedSection = selectedSection,
                title = stringResource(Res.string.settings_category_catalog),
                icon = Icons.Default.Category,
            ) {
                val catalogJobTypes by viewModel.jobTypeConfigs.collectAsState()
                val catalogItems by viewModel.salesSheetItems.collectAsState()
                val catalogVenues by viewModel.venues.collectAsState()
                val catalogCloakroom by viewModel.cloakroomCards.collectAsState()
                val catalogForms by viewModel.guestForms.collectAsState()
                com.eventmanager.app.ui.screens.catalog.CatalogHub(
                    listOfNotNull(
                        com.eventmanager.app.ui.screens.catalog.CatalogHubEntry(
                            title = stringResource(Res.string.shift_types_title),
                            description = stringResource(Res.string.shift_type_management_description),
                            icon = Icons.Default.Work,
                            count = catalogJobTypes.size,
                            onOpen = onNavigateToJobTypeManagement,
                        ),
                        if (!enabledSpaces.pos) null else com.eventmanager.app.ui.screens.catalog.CatalogHubEntry(
                            title = stringResource(Res.string.sales_items_title),
                            description = stringResource(Res.string.sales_items_management_description),
                            icon = Icons.Default.PointOfSale,
                            count = catalogItems.size,
                            onOpen = onNavigateToSalesSheetItemManagement,
                        ),
                        com.eventmanager.app.ui.screens.catalog.CatalogHubEntry(
                            title = stringResource(Res.string.venues_title),
                            description = stringResource(Res.string.venue_management_description),
                            icon = Icons.Default.LocationOn,
                            count = catalogVenues.size,
                            onOpen = onNavigateToVenueManagement,
                        ),
                        if (!enabledSpaces.cloakroom) null else com.eventmanager.app.ui.screens.catalog.CatalogHubEntry(
                            title = stringResource(Res.string.cloakroom_management_title),
                            description = stringResource(Res.string.cloakroom_management_description),
                            icon = Icons.Default.Checkroom,
                            count = catalogCloakroom.size,
                            onOpen = onNavigateToCloakroomManagement,
                        ),
                        if (!guestFormsEnabled) null else com.eventmanager.app.ui.screens.catalog.CatalogHubEntry(
                            title = stringResource(Res.string.guest_form_management_title),
                            description = stringResource(Res.string.guest_form_management_description),
                            icon = Icons.AutoMirrored.Filled.Assignment,
                            count = null,
                            onOpen = onNavigateToGuestFormManagement,
                        ),
                    )
                )
            }
        }

        DesktopSettingsCategory(
            section = DesktopSettingsNav.ExternalReader,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_external_reader),
            icon = Icons.Default.Nfc,
        ) {
            val blePcscSupported = DesktopBleReaderScanner.isBlePcscSupportedOnPlatform()
            val hasUsbReader = usbReaderConnected
            val hasBleConfigured = externalBleReaderMac.isNotBlank()
            val hasLiveReader = hasUsbReader || bleReaderLinked

            Text(
                text = stringResource(Res.string.desktop_external_reader_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!hasUsbReader && !hasBleConfigured) {
                Text(
                    text = stringResource(Res.string.desktop_nfc_active_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hasUsbReader || hasBleConfigured) {
                SettingsCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (hasUsbReader) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Usb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(Res.string.desktop_nfc_usb_connected),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (usbReaderName.isNotBlank()) {
                                        Text(
                                            usbReaderName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        if (hasUsbReader && hasBleConfigured) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                        if (hasBleConfigured) {
                            val bleStatusLabel = when (bleLinkState) {
                                DesktopExternalNfcReader.BleLinkState.Ready ->
                                    stringResource(Res.string.desktop_nfc_ble_connected)
                                DesktopExternalNfcReader.BleLinkState.Connecting ->
                                    stringResource(Res.string.desktop_nfc_ble_connecting)
                                else ->
                                    stringResource(Res.string.desktop_nfc_ble_not_ready)
                            }
                            val bleStatusColor = when (bleLinkState) {
                                DesktopExternalNfcReader.BleLinkState.Ready ->
                                    MaterialTheme.colorScheme.primary
                                DesktopExternalNfcReader.BleLinkState.Connecting ->
                                    MaterialTheme.colorScheme.tertiary
                                else ->
                                    MaterialTheme.colorScheme.error
                            }
                            val bleHint = when (bleLinkState) {
                                DesktopExternalNfcReader.BleLinkState.Ready -> null
                                DesktopExternalNfcReader.BleLinkState.Connecting ->
                                    stringResource(Res.string.desktop_nfc_ble_connecting_hint)
                                else -> stringResource(Res.string.desktop_nfc_ble_wake_hint)
                            }
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.Bluetooth,
                                    contentDescription = null,
                                    tint = bleStatusColor
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bleStatusLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = bleStatusColor
                                    )
                                    Text(
                                        text = externalBleReaderName.ifBlank {
                                            stringResource(Res.string.ble_reader_unnamed)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = externalBleReaderMac,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (bleHint != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = bleHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = bleStatusColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (hasLiveReader || hasBleConfigured) {
                SettingsButton(
                    onClick = {
                        if (externalReaderTestRunning) return@SettingsButton
                        externalReaderTestRunning = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                if (hasUsbReader) {
                                    DesktopExternalNfcReader.runDiagnostic()
                                } else {
                                    DesktopExternalNfcReader.runBleDiagnostic(settingsManager)
                                }
                            }
                            externalReaderTestDialogSuccess = result.success
                            externalReaderTestDialogMessage = result.details
                            externalReaderTestRunning = false
                        }
                    },
                    enabled = !externalReaderTestRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (externalReaderTestRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.external_reader_testing))
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.desktop_nfc_test_reader))
                    }
                }
            }

            if (blePcscSupported) {
                if (hasBleConfigured) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsOutlinedButton(
                            onClick = { showBleReaderPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.external_reader_change))
                        }
                        SettingsOutlinedButton(
                            onClick = {
                                DesktopExternalNfcReader.shutdownBle()
                                settingsManager.clearExternalBleReader()
                                externalBleReaderMac = ""
                                externalBleReaderName = ""
                                showPlatformToast(platformContext, readerClearedToast)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.external_reader_forget))
                        }
                    }
                } else {
                    SettingsOutlinedButton(
                        onClick = { showBleReaderPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.desktop_nfc_use_bluetooth))
                    }
                }
            }

            DesktopNfcExpandSection(
                modifier = Modifier.settingsAnchor(SettingsChildId.NfcSetup),
                title = stringResource(Res.string.desktop_nfc_setup_title),
                expanded = nfcSetupHelpExpanded,
                onToggle = { nfcSetupHelpExpanded = !nfcSetupHelpExpanded }
            ) {
                Text(
                    text = stringResource(Res.string.desktop_acs_prefer_usb),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(Res.string.desktop_nfc_setup_usb),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (blePcscSupported) {
                    Text(
                        text = stringResource(Res.string.desktop_nfc_setup_ble),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val os = System.getProperty("os.name").orEmpty().lowercase()
                    Text(
                        text = if (os.contains("mac") || os.contains("darwin")) {
                            stringResource(Res.string.desktop_ble_unsupported_macos)
                        } else {
                            stringResource(Res.string.desktop_ble_unsupported_linux)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingsOutlinedButton(
                    onClick = { openUrl(WindowsAcsPcscSetup.ACS_ACR1255_DRIVER_URL) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.desktop_acs_open_drivers))
                }
            }

            DesktopNfcExpandSection(
                modifier = Modifier.settingsAnchor(SettingsChildId.NfcAdvanced),
                title = stringResource(Res.string.desktop_nfc_advanced_title),
                expanded = nfcAdvancedExpanded,
                onToggle = { nfcAdvancedExpanded = !nfcAdvancedExpanded }
            ) {
                Text(
                    text = stringResource(Res.string.desktop_nfc_advanced_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingsOutlinedButton(
                    onClick = {
                        scope.launch {
                            pcscReadersListing = withContext(Dispatchers.IO) {
                                DesktopExternalNfcReader.listPcscReadersReport()
                            }
                            showPcscReadersDialog = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.List, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.desktop_list_pcsc_readers))
                }
                if (isWindowsDesktop) {
                    SettingsOutlinedButton(
                        onClick = {
                            scope.launch {
                                val probe = withContext(Dispatchers.IO) {
                                    WindowsAcsPcscSetup.probeDrivers()
                                }
                                acsDriverProbeSummary = probe.summary
                                acsEscapeRelevant = probe.escapeRelevant ||
                                    probe.stack == WindowsAcsPcscSetup.DriverStack.MICROSOFT_CCID
                                acsStackIsNative =
                                    probe.stack == WindowsAcsPcscSetup.DriverStack.ACS
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.desktop_acs_probe_drivers))
                    }
                    if (acsStackIsNative && !acsEscapeRelevant) {
                        Text(
                            text = stringResource(Res.string.desktop_acs_escape_not_needed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.desktop_acs_windows_usb_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsOutlinedButton(
                            onClick = {
                                if (acsEscapeBusy) return@SettingsOutlinedButton
                                acsEscapeBusy = true
                                acsEscapeResultMessage = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        WindowsAcsPcscSetup.enableEscapeCommandElevated()
                                    }
                                    acsEscapeResultMessage = result.message
                                    val probe = withContext(Dispatchers.IO) {
                                        WindowsAcsPcscSetup.probeDrivers()
                                    }
                                    acsDriverProbeSummary = probe.summary
                                    acsEscapeRelevant = probe.escapeRelevant ||
                                        probe.stack == WindowsAcsPcscSetup.DriverStack.MICROSOFT_CCID
                                    acsStackIsNative =
                                        probe.stack == WindowsAcsPcscSetup.DriverStack.ACS
                                    acsEscapeBusy = false
                                }
                            },
                            enabled = !acsEscapeBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (acsEscapeBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.desktop_acs_escape_running))
                            } else {
                                Icon(Icons.Default.Security, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.desktop_acs_enable_escape))
                            }
                        }
                    }
                    acsDriverProbeSummary?.let { summary ->
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    acsEscapeResultMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (showBleReaderPicker) {
            BleReaderPickerDialog(
                platformContext = platformContext,
                onDismiss = { showBleReaderPicker = false },
                onPicked = { mac, name ->
                    settingsManager.saveExternalBleReaderMac(mac)
                    settingsManager.saveExternalBleReaderName(name)
                    externalBleReaderMac = mac
                    externalBleReaderName = name
                    showBleReaderPicker = false
                    scope.launch {
                        DesktopExternalNfcReader.prepareBleReader(settingsManager)
                        bleReaderLinked = DesktopExternalNfcReader.isBleLinkActive(settingsManager)
                        showPlatformToast(
                            platformContext,
                            getString(Res.string.external_reader_saved_toast, name)
                        )
                    }
                }
            )
        }

        DesktopSettingsCategory(
            section = DesktopSettingsNav.Appearance,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_appearance),
            icon = Icons.Default.Palette,
        ) {
            when (variant) {
                SettingsScreenVariant.BilleterieBasic -> {
                    BackgroundAnimationSettingsSection(
                        settingsManager = settingsManager,
                        isDesktop = true,
                        target = BackgroundAnimationSettingsTarget.Billeterie,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                SettingsScreenVariant.PosBasic -> {
                    BackgroundAnimationSettingsSection(
                        settingsManager = settingsManager,
                        isDesktop = true,
                        target = BackgroundAnimationSettingsTarget.Pos,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                SettingsScreenVariant.CloakroomBasic -> {
                    BackgroundAnimationSettingsSection(
                        settingsManager = settingsManager,
                        isDesktop = true,
                        target = BackgroundAnimationSettingsTarget.Cloakroom,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                SettingsScreenVariant.PhotoBoothBasic -> {
                    BackgroundAnimationSettingsSection(
                        settingsManager = settingsManager,
                        isDesktop = true,
                        target = BackgroundAnimationSettingsTarget.PhotoBooth,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                else -> Unit
            }

            var pageAnimationsEnabled by remember {
                mutableStateOf(settingsManager.isPageAnimationsEnabled())
            }
            val pageAnimationsToggle: @Composable () -> Unit = {
                DesktopSettingsToggleRow(
                    title = stringResource(Res.string.page_animations_title),
                    description = stringResource(Res.string.page_animations_description),
                    checked = pageAnimationsEnabled,
                    onCheckedChange = {
                        pageAnimationsEnabled = it
                        com.eventmanager.app.ui.platform.AppAppearanceState.setAnimations(settingsManager, it)
                    },
                )
            }
            // The full settings group the page under Theme, Animations and Display.
            val isFullAppearance = variant == SettingsScreenVariant.Full
            if (isFullAppearance) {
                SettingsAnchorHeader(SettingsChildId.AppearanceTheme)
            } else {
                pageAnimationsToggle()
                Spacer(Modifier.height(16.dp))
            }

            var selectedThemeMode by remember { mutableStateOf(ThemeMode.fromString(settingsManager.getThemeMode())) }

            ThemeModePicker(
                selectedMode = selectedThemeMode,
                onSelect = { mode ->
                    selectedThemeMode = mode
                    settingsManager.saveThemeMode(mode.value)
                    applyThemeAppearanceChange(platformContext)
                },
            )

            Spacer(Modifier.height(16.dp))

            var selectedColorTheme by remember { mutableStateOf(settingsManager.getColorTheme()) }
            LaunchedEffect(Unit) {
                if (selectedColorTheme == "custom") {
                    selectedColorTheme = "system"
                    settingsManager.saveColorTheme("system")
                    applyThemeAppearanceChange(platformContext)
                }
            }
            ColorThemePicker(
                selectedThemeKey = selectedColorTheme,
                previewDark = when (selectedThemeMode) {
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                    ThemeMode.DEFAULT -> isSystemInDarkTheme()
                },
                onSelect = { key ->
                    selectedColorTheme = key
                    settingsManager.saveColorTheme(key)
                    applyThemeAppearanceChange(platformContext)
                },
            )

            Spacer(Modifier.height(16.dp))

            if (variant == SettingsScreenVariant.Full) {
            var adminNavLayout by remember {
                mutableStateOf(settingsManager.getDesktopAdminNavLayout())
            }
            DesktopAdminNavLayoutPicker(
                selectedLayout = adminNavLayout,
                onSelect = { layout ->
                    adminNavLayout = layout
                    settingsManager.setDesktopAdminNavLayout(layout)
                    onDesktopAdminNavLayoutChanged()
                },
            )

            Spacer(Modifier.height(18.dp))
            SettingsAnchorHeader(SettingsChildId.AppearanceAnimations)
            pageAnimationsToggle()
            Spacer(Modifier.height(8.dp))

            BackgroundAnimationSettingsSection(
                settingsManager = settingsManager,
                isDesktop = true,
                target = BackgroundAnimationSettingsTarget.Admin,
            )
            Spacer(Modifier.height(18.dp))
            SettingsAnchorHeader(SettingsChildId.AppearanceDisplay)
            }

            // The people counter belongs to the Billetterie and the admin pages, not the Vestiaire or the PhotoBooth.
            if (variant != SettingsScreenVariant.CloakroomBasic && variant != SettingsScreenVariant.PhotoBoothBasic) {
            var peopleCounterVisible by remember { mutableStateOf(settingsManager.isPeopleCounterVisible()) }
            DesktopSettingsToggleRow(
                title = stringResource(Res.string.people_counter_visibility_title),
                description = stringResource(Res.string.people_counter_visibility_description),
                checked = peopleCounterVisible,
                onCheckedChange = {
                    peopleCounterVisible = it
                    settingsManager.setPeopleCounterVisible(it)
                    if (it) scope.launch { viewModel.refreshVenuesForPeopleCounterQuietly() }
                }
            )
            }

            if (variant == SettingsScreenVariant.BilleterieBasic) {
                var billeterieClockVisible by remember { mutableStateOf(settingsManager.isBilleterieClockVisible()) }
                DesktopSettingsToggleRow(
                    title = stringResource(Res.string.billeterie_clock_visibility_title),
                    description = stringResource(Res.string.billeterie_clock_visibility_description),
                    checked = billeterieClockVisible,
                    onCheckedChange = {
                        billeterieClockVisible = it
                        settingsManager.setBilleterieClockVisible(it)
                    }
                )
                com.eventmanager.app.ui.screens.billetterie.BilleterieAutoReturnSetting(
                    settingsManager = settingsManager,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }

            if (variant == SettingsScreenVariant.Full) {
                var statisticsVisible by remember { mutableStateOf(settingsManager.isStatisticsVisible()) }
                DesktopSettingsToggleRow(
                    title = stringResource(Res.string.statistics_visibility_title),
                    description = stringResource(Res.string.statistics_visibility_description),
                    checked = statisticsVisible,
                    onCheckedChange = {
                        statisticsVisible = it
                        settingsManager.setStatisticsVisible(it)
                    }
                )
            }
        }

        DesktopSettingsCategory(
            section = DesktopSettingsNav.Announcements,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_announcements),
            icon = Icons.Default.Campaign,
        ) {
            val activeVenues = remember(announcementsVenues) { announcementsVenues.filter { it.isActive } }
            com.eventmanager.app.ui.components.AnnouncementsSettingsContent(
                settingsManager = settingsManager,
                activeVenues = activeVenues,
                mode = if (variant == SettingsScreenVariant.Full) {
                    com.eventmanager.app.ui.components.AnnouncementsSettingsMode.Admin
                } else {
                    com.eventmanager.app.ui.components.AnnouncementsSettingsMode.Standard
                },
                billeterieSendEnabled = billeterieSendEnabled,
                canEditBilleterieSend = canEditBilleterieSendSetting,
                showNonAdminSend = enabledSpaces.any,
                onBilleterieSendEnabledChange = if (variant == SettingsScreenVariant.Full) {
                    { enabled -> viewModel.setAnnouncementsBilleterieSendEnabled(enabled) }
                } else {
                    null
                },
                quickMessages = viewModel.announcementQuickMessages.collectAsState().value,
                onQuickMessagesChange = if (variant == SettingsScreenVariant.Full) {
                    { messages -> viewModel.setAnnouncementQuickMessages(messages) }
                } else {
                    null
                },
                onChanged = { viewModel.refreshAnnouncementSettings() },
            )
        }

        DesktopSettingsCategory(
            section = DesktopSettingsNav.Localization,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_localization),
            icon = Icons.Default.Language,
        ) {
            val languageCode by AppAppearanceState::localeCode
            DesktopLanguagePicker(
                selectedLanguage = languageCode ?: settingsManager.getLanguage(),
                onLanguageSelected = { code ->
                    settingsManager.saveLanguage(code)
                    applyLocaleChange(platformContext)
                },
            )

            Spacer(Modifier.height(12.dp))
            DesktopDateTimeFormatSettings(settingsManager)
            Spacer(Modifier.height(12.dp))
            if (!canEditInstitutionSettings) {
                Text(
                    stringResource(Res.string.institution_settings_firebase_admin_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier.height(8.dp))
            }
            DesktopDateChangeOffset(
                settingsManager,
                onSyncedSettingChanged = {
                    viewModel.backupInstitutionSettingsToSheets()
                },
                editable = canEditInstitutionSettings,
            )
            // In the full settings the currency and the credit margin are on the Association page.
            if (variant != SettingsScreenVariant.Full) {
                Spacer(Modifier.height(12.dp))
                DesktopCurrencyPicker(
                    selectedCurrency = settingsManager.getCurrencyCode(),
                    onCurrencySelected = {
                        settingsManager.saveCurrencyCode(it)
                        viewModel.backupInstitutionSettingsToSheets()
                    },
                    editable = canEditInstitutionSettings,
                )
            }
        }

        if (variant == SettingsScreenVariant.Full) {
            DesktopSettingsCategory(
            section = DesktopSettingsNav.Developer,
            selectedSection = selectedSection,
            title = stringResource(Res.string.settings_category_developer),
            icon = Icons.Default.BugReport,
        ) {
                DesktopDeveloperSettings(
                    settingsManager = settingsManager,
                    viewModel = viewModel,
                    platformContext = platformContext,
                )
            }
        }

        if (selectedSection == DesktopSettingsNav.About) {
            AppInformationPanel(
                versionName = AppBuildInfo.VERSION_NAME,
                lastSyncTimeMs = settingsManager.getLastSyncTime(),
            )
            if (isAppIconChangeSupported()) {
                Text(
                    stringResource(Res.string.desktop_app_icon_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (variant == SettingsScreenVariant.BilleterieBasic || variant == SettingsScreenVariant.PosBasic || variant == SettingsScreenVariant.PhotoBoothBasic) {
                Spacer(Modifier.height(24.dp))
                FactoryResetSettingsSection(
                    onResetClick = { showFactoryResetDialog = true },
                )
                Spacer(Modifier.height(8.dp))
                UninstallDataSection(
                    onUninstallClick = { showUninstallDataDialog = true },
                )
            }
        }
            }
            }
        }
    }

    if (showInstructions) {
        when (settingsManager.getBackendType()) {
            com.eventmanager.app.data.remote.BackendType.FIREBASE ->
                com.eventmanager.app.ui.setup.FirebaseSetupAssistant(
                    onDismiss = { showInstructions = false },
                    projectId = settingsManager.getFirebaseProjectId(),
                )
            com.eventmanager.app.data.remote.BackendType.SHEETS ->
                DesktopGoogleSheetsInstructionsDialog(onDismiss = { showInstructions = false })
        }
    }


    if (showCleanupDialog) {
        val volunteers by viewModel.volunteers.collectAsState()
        val jobs by viewModel.jobs.collectAsState()
        CleanupInactiveVolunteersDialog(
            volunteers = volunteers,
            jobs = jobs,
            onConfirm = { yearsInactive ->
                viewModel.cleanupInactiveVolunteers(yearsInactive)
                showCleanupDialog = false
            },
            onDismiss = { showCleanupDialog = false }
        )
    }

    if (showActiveVolunteersDialog) {
        val volunteers by viewModel.volunteers.collectAsState()
        val jobs by viewModel.jobs.collectAsState()
        ActiveVolunteersDialog(
            volunteers = volunteers,
            jobs = jobs,
            onDismiss = { showActiveVolunteersDialog = false },
        )
    }

    if (showFactoryResetDialog) {
        SettingsAlertDialog(
            onDismissRequest = { if (!factoryResetInProgress) showFactoryResetDialog = false },
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(stringResource(Res.string.factory_reset_confirm_title)) },
            text = { Text(stringResource(Res.string.factory_reset_confirm_message)) },
            confirmButton = {
                SettingsButton(
                    onClick = {
                        if (factoryResetInProgress) return@SettingsButton
                        factoryResetInProgress = true
                        viewModel.factoryReset(
                            settingsManager = settingsManager,
                            fileManager = platformFileManager,
                        ) {
                            showFactoryResetDialog = false
                            factoryResetInProgress = false
                            onFactoryResetComplete()
                        }
                    },
                    enabled = !factoryResetInProgress,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    if (factoryResetInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.factory_reset_in_progress))
                    } else {
                        Text(stringResource(Res.string.factory_reset_confirm_button))
                    }
                }
            },
            dismissButton = {
                SettingsOutlinedButton(
                    onClick = { showFactoryResetDialog = false },
                    enabled = !factoryResetInProgress,
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showUninstallDataDialog) {
        SettingsAlertDialog(
            onDismissRequest = { if (!uninstallDataInProgress) showUninstallDataDialog = false },
            icon = {
                Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(stringResource(Res.string.uninstall_data_confirm_title)) },
            text = { Text(stringResource(Res.string.uninstall_data_confirm_message)) },
            confirmButton = {
                SettingsButton(
                    onClick = {
                        if (uninstallDataInProgress) return@SettingsButton
                        uninstallDataInProgress = true
                        scope.launch { DesktopAppEraser.eraseAllAndExit() }
                    },
                    enabled = !uninstallDataInProgress,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    if (uninstallDataInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.uninstall_data_in_progress))
                    } else {
                        Text(stringResource(Res.string.uninstall_data_confirm_button))
                    }
                }
            },
            dismissButton = {
                SettingsOutlinedButton(
                    onClick = { showUninstallDataDialog = false },
                    enabled = !uninstallDataInProgress,
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    externalReaderTestDialogMessage?.let { message ->
        SettingsAlertDialog(
            onDismissRequest = { externalReaderTestDialogMessage = null },
            icon = {
                Icon(
                    imageVector = if (externalReaderTestDialogSuccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (externalReaderTestDialogSuccess) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            },
            title = {
                Text(
                    text = stringResource(
                        if (externalReaderTestDialogSuccess) {
                            Res.string.external_reader_test_success_title
                        } else {
                            Res.string.external_reader_test_failure_title
                        }
                    ),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            },
            confirmButton = {
                SettingsButton(onClick = { externalReaderTestDialogMessage = null }) {
                    Text(stringResource(Res.string.external_reader_test_close))
                }
            }
        )
    }

    if (showPcscReadersDialog) {
        SettingsAlertDialog(
            onDismissRequest = { showPcscReadersDialog = false },
            title = { Text(stringResource(Res.string.desktop_list_pcsc_readers)) },
            text = {
                Text(
                    text = pcscReadersListing,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            },
            confirmButton = {
                SettingsButton(onClick = { showPcscReadersDialog = false }) {
                    Text(stringResource(Res.string.external_reader_test_close))
                }
            }
        )
    }

    SyncStatusDialog(
        isVisible = showSyncStatusDialog,
        onDismiss = { viewModel.dismissSyncStatusDialog() },
        statusMessage = syncStatusMessage
    )

    com.eventmanager.app.ui.components.BackendMigrationUiHost(
        viewModel = viewModel,
        settingsManager = settingsManager,
        platformContext = platformContext,
        showMigrationWizard = migrationWizard,
        onDismissMigrationWizard = { migrationWizard = null },
        onRequestFirebaseSignIn = { onResult ->
            scope.launch {
                val result = com.eventmanager.app.data.remote
                    .createFirebaseAuthService(platformContext)
                    .signInWithGoogle()
                when (result) {
                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Success -> {
                        firebaseAuthEmail = result.email.orEmpty()
                        settingsManager.setFirebaseAuthEmail(result.email.orEmpty())
                    }
                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Error -> {
                        uploadStatus = result.message
                    }
                }
                onResult(result)
            }
        },
    )

    val updateCheckResult by viewModel.updateCheckState.collectAsState()
    val updateDownloadState by viewModel.updateDownloadState.collectAsState()
    AppUpdateFlowDialog(
        visible = showUpdateResultDialog,
        updateResult = updateCheckResult,
        downloadState = updateDownloadState,
        fallbackStoreUrl = settingsManager.getUpdateStoreUrl(),
        onDismiss = { showUpdateResultDialog = false },
        onDownload = { url -> viewModel.downloadUpdate(url) },
        restartsToInstall = { com.eventmanager.app.data.update.DesktopSelfUpdater.canInstallInPlace(it) },
        onInstall = { path ->
            viewModel.installUpdate(path)
            // Kept open when the app quits to install: the dialog says it will reopen.
            if (!com.eventmanager.app.data.update.DesktopSelfUpdater.canInstallInPlace(path)) {
                showUpdateResultDialog = false
            }
        },
    )

    if (showUpdateSourcesDialog) {
        UpdateSourcesDialog(
            settingsManager = settingsManager,
            onDismiss = { showUpdateSourcesDialog = false },
        )
    }
}

@Composable
private fun DesktopLanguagePicker(selectedLanguage: String, onLanguageSelected: (String) -> Unit) {
    var currentLanguage by remember(selectedLanguage) { mutableStateOf(selectedLanguage) }
    var showMenu by remember { mutableStateOf(false) }

    val options = listOf(
        "en" to Res.string.language_english,
        "fr" to Res.string.language_french,
        "es" to Res.string.language_spanish,
        "zh-TW" to Res.string.language_chinese,
        "zh-CN" to Res.string.language_chinese_simplified,
        "la" to Res.string.language_latin,
        "hi" to Res.string.language_hindi,
    )

    Text(stringResource(Res.string.language_title), style = MaterialTheme.typography.titleMedium)
    Text(
        text = stringResource(Res.string.language_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))

    Box(Modifier.fillMaxWidth()) {
        SettingsOutlinedButton(onClick = { showMenu = true }, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = options.firstOrNull { it.first == currentLanguage }?.let { stringResource(it.second) }
                        ?: stringResource(Res.string.language_english),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            options.forEach { (code, labelRes) ->
                DropdownMenuItem(
                    text = { Text(stringResource(labelRes)) },
                    onClick = {
                        currentLanguage = code
                        onLanguageSelected(code)
                        showMenu = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DesktopCurrencyPicker(
    selectedCurrency: String,
    onCurrencySelected: (String) -> Unit,
    editable: Boolean = true,
) {
    var currentCurrency by remember(selectedCurrency) { mutableStateOf(selectedCurrency) }
    var showMenu by remember { mutableStateOf(false) }
    val options = listOf("CHF", "EUR", "USD", "GBP")

    Text(stringResource(Res.string.currency_setting_label), style = MaterialTheme.typography.titleMedium)
    Text(
        text = stringResource(Res.string.currency_setting_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))

    Box(Modifier.fillMaxWidth()) {
        SettingsOutlinedButton(
            onClick = { if (editable) showMenu = true },
            enabled = editable,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentCurrency,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            options.forEach { code ->
                DropdownMenuItem(
                    text = { Text(code) },
                    onClick = {
                        currentCurrency = code
                        onCurrencySelected(code)
                        showMenu = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DesktopPurchaseCreditBufferSetting(
    settingsManager: SettingsManager,
    onSyncedSettingChanged: () -> Unit,
    editable: Boolean = true,
) {
    var bufferText by remember {
        mutableStateOf(settingsManager.getPurchaseCreditBuffer().toString())
    }
    val currencyCode = settingsManager.getCurrencyCode()

    Text(stringResource(Res.string.purchase_credit_buffer_label), style = MaterialTheme.typography.titleMedium)
    Text(
        text = stringResource(Res.string.purchase_credit_buffer_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SettingsTextField(
        value = bufferText,
        onValueChange = { newValue ->
            if (!editable) return@SettingsTextField
            if (newValue.isEmpty() || newValue.matches(Regex("^\\d*\\.?\\d*$"))) {
                bufferText = newValue
                val amount = newValue.toDoubleOrNull() ?: 0.0
                settingsManager.savePurchaseCreditBuffer(amount)
                onSyncedSettingChanged()
            }
        },
        label = { Text(stringResource(Res.string.amount_label)) },
        suffix = { Text(currencyCode) },
        singleLine = true,
        enabled = editable,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DesktopDateTimeFormatSettings(settingsManager: SettingsManager) {
    var selectedDateFormat by remember { mutableStateOf(settingsManager.getDateFormat()) }
    var showDateFormatMenu by remember { mutableStateOf(false) }
    var selectedTimeFormat by remember { mutableStateOf(settingsManager.getTimeFormat()) }
    var showTimeFormatMenu by remember { mutableStateOf(false) }

    Text(stringResource(Res.string.date_time_format_title), style = MaterialTheme.typography.titleMedium)
    Text(
        text = stringResource(Res.string.date_time_format_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))

    val dateOptions = listOf(
        "dd/MM/yyyy" to Res.string.date_format_dd_mm_yyyy,
        "MM/dd/yyyy" to Res.string.date_format_mm_dd_yyyy,
        "yyyy-MM-dd" to Res.string.date_format_yyyy_mm_dd
    )
    Box(Modifier.fillMaxWidth()) {
        SettingsOutlinedButton(onClick = { showDateFormatMenu = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dateOptions.firstOrNull { it.first == selectedDateFormat }?.let { stringResource(it.second) }
                        ?: stringResource(Res.string.date_format_dd_mm_yyyy),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = showDateFormatMenu, onDismissRequest = { showDateFormatMenu = false }) {
            dateOptions.forEach { (format, labelRes) ->
                DropdownMenuItem(
                    text = { Text(stringResource(labelRes)) },
                    onClick = {
                        selectedDateFormat = format
                        settingsManager.saveDateFormat(format)
                        showDateFormatMenu = false
                    }
                )
            }
        }
    }

    Spacer(Modifier.height(8.dp))

    val timeOptions = listOf(
        "HH:mm" to Res.string.time_format_hh_mm,
        "HH:mm:ss" to Res.string.time_format_hh_mm_ss,
        "HH:mm:ss.SSS" to Res.string.time_format_hh_mm_ss_sss
    )
    Box(Modifier.fillMaxWidth()) {
        SettingsOutlinedButton(onClick = { showTimeFormatMenu = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = timeOptions.firstOrNull { it.first == selectedTimeFormat }?.let { stringResource(it.second) }
                        ?: stringResource(Res.string.time_format_hh_mm),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = showTimeFormatMenu, onDismissRequest = { showTimeFormatMenu = false }) {
            timeOptions.forEach { (format, labelRes) ->
                DropdownMenuItem(
                    text = { Text(stringResource(labelRes)) },
                    onClick = {
                        selectedTimeFormat = format
                        settingsManager.saveTimeFormat(format)
                        showTimeFormatMenu = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DesktopDateChangeOffset(
    settingsManager: SettingsManager,
    onSyncedSettingChanged: () -> Unit = {},
    editable: Boolean = true,
) {
    var dateChangeOffsetHours by remember { mutableStateOf(settingsManager.getDateChangeOffsetHours()) }

    Text(stringResource(Res.string.date_change_offset_title), style = MaterialTheme.typography.titleMedium)
    Text(
        text = stringResource(Res.string.date_change_offset_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                if (!editable) return@IconButton
                if (dateChangeOffsetHours > -12) {
                    dateChangeOffsetHours--
                    settingsManager.saveDateChangeOffsetHours(dateChangeOffsetHours)
                    onSyncedSettingChanged()
                }
            },
            enabled = editable && dateChangeOffsetHours > -12
        ) {
            Icon(Icons.Default.Remove, contentDescription = stringResource(Res.string.date_change_offset_decrease))
        }

        val offsetLabel = when {
            dateChangeOffsetHours == 0 -> stringResource(Res.string.date_change_offset_zero)
            dateChangeOffsetHours > 0 -> {
                val switchTime = dateChangeOffsetHours.toString().padStart(2, '0') + ":00"
                stringResource(Res.string.date_change_offset_hours, dateChangeOffsetHours) +
                    " (${stringResource(Res.string.date_change_offset_time, switchTime)})"
            }
            else -> {
                val switchTime = (24 + dateChangeOffsetHours).toString().padStart(2, '0') + ":00"
                stringResource(Res.string.date_change_offset_hours, dateChangeOffsetHours) +
                    " (${stringResource(Res.string.date_change_offset_previous_day, switchTime)})"
            }
        }
        Text(
            text = offsetLabel,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge
        )

        IconButton(
            onClick = {
                if (!editable) return@IconButton
                if (dateChangeOffsetHours < 12) {
                    dateChangeOffsetHours++
                    settingsManager.saveDateChangeOffsetHours(dateChangeOffsetHours)
                    onSyncedSettingChanged()
                }
            },
            enabled = editable && dateChangeOffsetHours < 12
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(Res.string.date_change_offset_increase))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
/**
 * The association's logo, set once here. E-mails, artist guest list forms, the volunteer portal
 * and Wallet passes all use it, so it no longer lives in the e-mail settings.
 */
@Composable
private fun DesktopAssociationLogoSettings(
    settingsManager: SettingsManager,
    editable: Boolean,
    onInstitutionLogoBytes: (ByteArray?) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    var logoPath by remember { mutableStateOf(settingsManager.getEmailLogoUri()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.association_logo_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(Res.string.association_logo_used_by),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EmailLogoUploadSection(
            platformContext = platformContext,
            logoPath = logoPath,
            onLogoPathChanged = { path ->
                if (!editable) return@EmailLogoUploadSection
                logoPath = path
                settingsManager.saveEmailLogoUri(path)
                val bytes = if (path.isBlank()) null else PlatformFileManager(platformContext).readEmailLogoBytes()
                onInstitutionLogoBytes(bytes)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DesktopEmailTemplateSettings(
    settingsManager: SettingsManager,
    onSyncedSettingChanged: () -> Unit = {},
    editable: Boolean = true,
    /** The artist guest list tab only exists on Firebase, like the rest of the feature. */
    temporaryFeaturesEnabled: Boolean = false,
) {
    fun persistSynced(block: () -> Unit) {
        if (!editable) return
        block()
        onSyncedSettingChanged()
    }
    val platformContext = LocalPlatformContext.current
    val headerDefault = stringResource(Res.string.email_html_header)
    val subjectDefault = stringResource(Res.string.email_subject_default)
    val contentBeforeDefault = stringResource(Res.string.email_content_before_default)
    val contentAfterDefault = stringResource(Res.string.email_content_after_default)
    val signatureDefault = stringResource(Res.string.email_signature_default)
    val guestHeaderDefault = stringResource(Res.string.guest_email_html_header)
    val guestSubjectDefault = stringResource(Res.string.guest_email_subject_default)
    val guestContentBeforeDefault = stringResource(Res.string.guest_email_content_before_default)
    val guestContentAfterDefault = stringResource(Res.string.guest_email_content_after_default)
    val tempHeaderDefault = stringResource(Res.string.temp_guest_email_html_header)
    val tempSubjectDefault = stringResource(Res.string.temp_guest_email_subject_default)
    val tempContentBeforeDefault = stringResource(Res.string.temp_guest_email_content_before_default)
    val tempContentAfterDefault = stringResource(Res.string.temp_guest_email_content_after_default)
    val associationNameDefault = stringResource(Res.string.email_association_name_hint)

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabLabels = buildList {
        add(stringResource(Res.string.email_tab_volunteer))
        add(stringResource(Res.string.email_tab_guest))
        if (temporaryFeaturesEnabled) add(stringResource(Res.string.temp_guest_email_tab))
    }

    var volunteerHeader by remember { mutableStateOf(headerDefault) }
    var volunteerSubject by remember { mutableStateOf(subjectDefault) }
    var volunteerContentBefore by remember { mutableStateOf(contentBeforeDefault) }
    var volunteerContentAfter by remember { mutableStateOf(contentAfterDefault) }
    var volunteerIncludeQr by remember { mutableStateOf(true) }
    var guestHeader by remember { mutableStateOf(guestHeaderDefault) }
    var guestSubject by remember { mutableStateOf(guestSubjectDefault) }
    var guestContentBefore by remember { mutableStateOf(guestContentBeforeDefault) }
    var guestContentAfter by remember { mutableStateOf(guestContentAfterDefault) }
    var guestIncludeQr by remember { mutableStateOf(true) }
    var tempHeader by remember { mutableStateOf(tempHeaderDefault) }
    var tempSubject by remember { mutableStateOf(tempSubjectDefault) }
    var tempContentBefore by remember { mutableStateOf(tempContentBeforeDefault) }
    var tempContentAfter by remember { mutableStateOf(tempContentAfterDefault) }
    var tempIncludeQr by remember { mutableStateOf(true) }
    var emailSignature by remember { mutableStateOf(signatureDefault) }
    var signatureTracksAssociation by remember { mutableStateOf(true) }
    var emailAssociationName by remember { mutableStateOf(associationNameDefault) }
    var emailLogoUri by remember { mutableStateOf("") }
    var includeWalletPass by remember { mutableStateOf(true) }
    var includeLogo by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        volunteerHeader = settingsManager.getEmailHeader().ifEmpty { headerDefault }
        volunteerSubject = settingsManager.getEmailSubject().ifEmpty { subjectDefault }
        volunteerContentBefore = settingsManager.getEmailContentBefore().ifEmpty { contentBeforeDefault }
        volunteerContentAfter = settingsManager.getEmailContentAfter().ifEmpty { contentAfterDefault }
        volunteerIncludeQr = settingsManager.isEmailIncludeQrEnabled()
        guestHeader = settingsManager.getGuestEmailHeader().ifEmpty { guestHeaderDefault }
        guestSubject = settingsManager.getGuestEmailSubject().ifEmpty { guestSubjectDefault }
        guestContentBefore = settingsManager.getGuestEmailContentBefore().ifEmpty { guestContentBeforeDefault }
        guestContentAfter = settingsManager.getGuestEmailContentAfter().ifEmpty { guestContentAfterDefault }
        guestIncludeQr = settingsManager.isGuestEmailIncludeQrEnabled()
        tempHeader = settingsManager.getTemporaryGuestEmailHeader().ifEmpty { tempHeaderDefault }
        tempSubject = settingsManager.getTemporaryGuestEmailSubject().ifEmpty { tempSubjectDefault }
        tempContentBefore =
            settingsManager.getTemporaryGuestEmailContentBefore().ifEmpty { tempContentBeforeDefault }
        tempContentAfter =
            settingsManager.getTemporaryGuestEmailContentAfter().ifEmpty { tempContentAfterDefault }
        tempIncludeQr = settingsManager.isTemporaryGuestEmailIncludeQrEnabled()
        val storedSignature = settingsManager.getEmailSignature()
        val association = settingsManager.getEmailAssociationName().ifBlank { associationNameDefault }
        emailAssociationName = association
        signatureTracksAssociation = com.eventmanager.app.email.AutomaticEmailCopy
            .signatureTracksAssociation(storedSignature, association)
        emailSignature = if (signatureTracksAssociation) association else storedSignature
        includeWalletPass = settingsManager.isEmailIncludeDigitalWalletPassEnabled()
        includeLogo = settingsManager.isEmailIncludeLogoEnabled()
        emailLogoUri = settingsManager.getEmailLogoUri()
    }

    Text(stringResource(Res.string.email_qr_settings_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(
        text = stringResource(Res.string.email_qr_settings_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (!editable) {
        Text(
            stringResource(Res.string.institution_settings_firebase_admin_only),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }


    com.eventmanager.app.ui.components.settings.SettingsPageCard(spacing = 12.dp) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            tabLabels.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabLabels.size)
                ) {
                    Text(label)
                }
            }
        }

        if (selectedTab == 0) {
            SettingsTextField(
                value = volunteerHeader,
                onValueChange = {
                    volunteerHeader = it
                    persistSynced { settingsManager.saveEmailHeader(it) }
                },
                label = { Text(stringResource(Res.string.email_header_label)) },
                placeholder = { Text(stringResource(Res.string.email_header_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = editable,
            )
            SettingsTextField(
                value = volunteerSubject,
                onValueChange = {
                    volunteerSubject = it
                    persistSynced { settingsManager.saveEmailSubject(it) }
                },
                label = { Text(stringResource(Res.string.email_subject_label)) },
                placeholder = { Text(stringResource(Res.string.email_subject_hint)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = editable,
            )
            SettingsTextField(
                value = volunteerContentBefore,
                onValueChange = {
                    volunteerContentBefore = it
                    persistSynced { settingsManager.saveEmailContentBefore(it) }
                },
                label = { Text(stringResource(Res.string.email_content_before_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_before_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
            DesktopSettingsToggleRow(
                title = stringResource(Res.string.email_include_qr_label),
                description = stringResource(Res.string.email_include_qr_description),
                checked = volunteerIncludeQr,
                onCheckedChange = {
                    volunteerIncludeQr = it
                    persistSynced { settingsManager.setEmailIncludeQrEnabled(it) }
                },
                enabled = editable,
            )
            SettingsTextField(
                value = volunteerContentAfter,
                onValueChange = {
                    volunteerContentAfter = it
                    persistSynced { settingsManager.saveEmailContentAfter(it) }
                },
                label = { Text(stringResource(Res.string.email_content_after_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_after_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
        } else if (selectedTab == 2) {
            SettingsTextField(
                value = tempHeader,
                onValueChange = {
                    tempHeader = it
                    persistSynced { settingsManager.saveTemporaryGuestEmailHeader(it) }
                },
                label = { Text(stringResource(Res.string.email_header_label)) },
                placeholder = { Text(stringResource(Res.string.email_header_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = editable,
            )
            SettingsTextField(
                value = tempSubject,
                onValueChange = {
                    tempSubject = it
                    persistSynced { settingsManager.saveTemporaryGuestEmailSubject(it) }
                },
                label = { Text(stringResource(Res.string.email_subject_label)) },
                placeholder = { Text(stringResource(Res.string.email_subject_hint)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = editable,
            )
            SettingsTextField(
                value = tempContentBefore,
                onValueChange = {
                    tempContentBefore = it
                    persistSynced { settingsManager.saveTemporaryGuestEmailContentBefore(it) }
                },
                label = { Text(stringResource(Res.string.email_content_before_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_before_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
            DesktopSettingsToggleRow(
                title = stringResource(Res.string.email_include_qr_label),
                description = stringResource(Res.string.email_include_qr_description),
                checked = tempIncludeQr,
                onCheckedChange = {
                    tempIncludeQr = it
                    persistSynced { settingsManager.setTemporaryGuestEmailIncludeQrEnabled(it) }
                },
                enabled = editable,
            )
            SettingsTextField(
                value = tempContentAfter,
                onValueChange = {
                    tempContentAfter = it
                    persistSynced { settingsManager.saveTemporaryGuestEmailContentAfter(it) }
                },
                label = { Text(stringResource(Res.string.email_content_after_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_after_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
        } else {
            SettingsTextField(
                value = guestHeader,
                onValueChange = {
                    guestHeader = it
                    persistSynced { settingsManager.saveGuestEmailHeader(it) }
                },
                label = { Text(stringResource(Res.string.email_header_label)) },
                placeholder = { Text(stringResource(Res.string.email_header_hint)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = editable,
            )
            SettingsTextField(
                value = guestSubject,
                onValueChange = {
                    guestSubject = it
                    persistSynced { settingsManager.saveGuestEmailSubject(it) }
                },
                label = { Text(stringResource(Res.string.email_subject_label)) },
                placeholder = { Text(stringResource(Res.string.email_subject_hint)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = editable,
            )
            SettingsTextField(
                value = guestContentBefore,
                onValueChange = {
                    guestContentBefore = it
                    persistSynced { settingsManager.saveGuestEmailContentBefore(it) }
                },
                label = { Text(stringResource(Res.string.email_content_before_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_before_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
            DesktopSettingsToggleRow(
                title = stringResource(Res.string.email_include_qr_label),
                description = stringResource(Res.string.email_include_qr_description),
                checked = guestIncludeQr,
                onCheckedChange = {
                    guestIncludeQr = it
                    persistSynced { settingsManager.setGuestEmailIncludeQrEnabled(it) }
                },
                enabled = editable,
            )
            SettingsTextField(
                value = guestContentAfter,
                onValueChange = {
                    guestContentAfter = it
                    persistSynced { settingsManager.saveGuestEmailContentAfter(it) }
                },
                label = { Text(stringResource(Res.string.email_content_after_label)) },
                placeholder = { Text(stringResource(Res.string.email_content_after_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                enabled = editable,
            )
        }
        SettingsOutlinedButton(
            onClick = {
                if (!editable) return@SettingsOutlinedButton
                if (selectedTab == 0) {
                    volunteerHeader = headerDefault
                    volunteerSubject = subjectDefault
                    volunteerContentBefore = contentBeforeDefault
                    volunteerIncludeQr = true
                    volunteerContentAfter = contentAfterDefault
                    settingsManager.saveEmailHeader(volunteerHeader)
                    settingsManager.saveEmailSubject(volunteerSubject)
                    settingsManager.saveEmailContentBefore(volunteerContentBefore)
                    settingsManager.setEmailIncludeQrEnabled(volunteerIncludeQr)
                    persistSynced { settingsManager.saveEmailContentAfter(volunteerContentAfter) }
                } else if (selectedTab == 2) {
                    tempHeader = tempHeaderDefault
                    tempSubject = tempSubjectDefault
                    tempContentBefore = tempContentBeforeDefault
                    tempIncludeQr = true
                    tempContentAfter = tempContentAfterDefault
                    settingsManager.saveTemporaryGuestEmailHeader(tempHeader)
                    settingsManager.saveTemporaryGuestEmailSubject(tempSubject)
                    settingsManager.saveTemporaryGuestEmailContentBefore(tempContentBefore)
                    settingsManager.setTemporaryGuestEmailIncludeQrEnabled(tempIncludeQr)
                    persistSynced { settingsManager.saveTemporaryGuestEmailContentAfter(tempContentAfter) }
                } else {
                    guestHeader = guestHeaderDefault
                    guestSubject = guestSubjectDefault
                    guestContentBefore = guestContentBeforeDefault
                    guestIncludeQr = true
                    guestContentAfter = guestContentAfterDefault
                    settingsManager.saveGuestEmailHeader(guestHeader)
                    settingsManager.saveGuestEmailSubject(guestSubject)
                    settingsManager.saveGuestEmailContentBefore(guestContentBefore)
                    settingsManager.setGuestEmailIncludeQrEnabled(guestIncludeQr)
                    persistSynced { settingsManager.saveGuestEmailContentAfter(guestContentAfter) }
                }
            },
            modifier = Modifier.align(Alignment.End),
            enabled = editable,
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("${stringResource(Res.string.email_reset_to_defaults)} (${tabLabels[selectedTab]})")
        }
    }

    com.eventmanager.app.ui.components.settings.SettingsPageCard(spacing = 12.dp) {
        Text(
            text = stringResource(Res.string.email_shared_settings_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(Res.string.email_shared_settings_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SettingsTextField(
            value = emailSignature,
            onValueChange = { value ->
                val association = emailAssociationName.trim()
                val tracks = value.isBlank() || value.trim() == association
                signatureTracksAssociation = tracks
                emailSignature = if (value.isBlank()) association.ifBlank { signatureDefault } else value
                persistSynced {
                    settingsManager.saveEmailSignature(if (tracks) "" else value)
                }
            },
            label = { Text(stringResource(Res.string.email_signature_label)) },
            placeholder = { Text(stringResource(Res.string.email_signature_hint)) },
            supportingText = { Text(stringResource(Res.string.email_signature_description)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            enabled = editable,
        )
        SettingsTextField(
            value = emailAssociationName,
            onValueChange = { value ->
                val previous = emailAssociationName
                emailAssociationName = value
                val follows = signatureTracksAssociation || emailSignature.trim() == previous.trim()
                if (follows) {
                    signatureTracksAssociation = true
                    emailSignature = value.ifBlank { associationNameDefault }
                }
                persistSynced {
                    settingsManager.saveEmailAssociationName(value)
                    if (follows) settingsManager.saveEmailSignature("")
                }
            },
            label = { Text(stringResource(Res.string.email_association_name_label)) },
            placeholder = { Text(stringResource(Res.string.email_association_name_hint)) },
            supportingText = { Text(stringResource(Res.string.email_association_name_description)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = editable,
        )

        DesktopSettingsToggleRow(
            title = stringResource(Res.string.email_include_digital_wallet_pass_label),
            description = stringResource(Res.string.email_include_digital_wallet_pass_description),
            checked = includeWalletPass,
            onCheckedChange = {
                includeWalletPass = it
                settingsManager.setEmailIncludeDigitalWalletPassEnabled(it)
            },
            enabled = editable,
        )
        DesktopSettingsToggleRow(
            title = stringResource(Res.string.email_include_logo_label),
            description = stringResource(Res.string.email_include_logo_description),
            checked = includeLogo,
            onCheckedChange = {
                includeLogo = it
                settingsManager.setEmailIncludeLogoEnabled(it)
            },
            enabled = editable,
        )

        if (includeLogo && emailLogoUri.isBlank()) {
            Text(
                stringResource(Res.string.email_logo_missing_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun DesktopDeveloperSettings(
    settingsManager: SettingsManager,
    viewModel: EventManagerViewModel,
    platformContext: com.eventmanager.app.platform.PlatformContext,
) {
    var debugModeEnabled by remember { mutableStateOf(settingsManager.getDebugMode()) }
    var logFiles by remember { mutableStateOf(FileAppLogger.getAllLogFiles()) }
    var totalLogSize by remember { mutableStateOf(FileAppLogger.getTotalLogSize()) }
    var showLogViewer by remember { mutableStateOf(false) }
    var selectedLogContent by remember { mutableStateOf<String?>(null) }
    val logsDirectoryPath = remember { FileAppLogger.getLogsDirectoryPath() }
    val scope = rememberCoroutineScope()
    val errorReadingGeneric = stringResource(Res.string.debug_logs_error_reading_generic)

    LaunchedEffect(debugModeEnabled) {
        if (debugModeEnabled) {
            logFiles = FileAppLogger.getAllLogFiles()
            totalLogSize = FileAppLogger.getTotalLogSize()
        }
    }

    DesktopSettingsToggleRow(
        title = stringResource(Res.string.debug_mode_title),
        description = stringResource(Res.string.debug_mode_description),
        checked = debugModeEnabled,
        onCheckedChange = {
            debugModeEnabled = it
            settingsManager.saveDebugMode(it)
            FileAppLogger.setIntercepting(it)
            FileAppLogger.i("SettingsScreen", "Debug mode ${if (it) "enabled" else "disabled"}")
            if (it) {
                logFiles = FileAppLogger.getAllLogFiles()
                totalLogSize = FileAppLogger.getTotalLogSize()
            }
        }
    )

    Spacer(Modifier.height(8.dp))

    if (debugModeEnabled) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(Res.string.debug_logs_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(Res.string.debug_logs_location, logsDirectoryPath),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    Res.string.debug_logs_files_size,
                    logFiles.size,
                    String.format("%.2f", totalLogSize / (1024.0 * 1024.0))
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (logFiles.isNotEmpty()) {
                Text(stringResource(Res.string.debug_logs_recent_files), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                logFiles.takeLast(3).reversed().forEach { logFile ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(logFile.name, style = MaterialTheme.typography.labelSmall)
                            Text("${String.format("%.2f KB", logFile.length() / 1024.0)}", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                selectedLogContent = withContext(Dispatchers.IO) {
                                    try {
                                        logFile.readText()
                                    } catch (e: Exception) {
                                        e.message ?: errorReadingGeneric
                                    }
                                }
                                showLogViewer = true
                            }
                        }) {
                            Text(stringResource(Res.string.debug_logs_view))
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (logFiles.isNotEmpty()) {
                    SettingsButton(
                        onClick = {
                            scope.launch {
                                selectedLogContent = withContext(Dispatchers.IO) {
                                    FileAppLogger.getLatestLogContent()
                                }
                                showLogViewer = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.debug_logs_view_latest))
                    }
                }
                SettingsButton(
                    onClick = {
                        FileAppLogger.clearAllLogs()
                        logFiles = FileAppLogger.getAllLogFiles()
                        totalLogSize = FileAppLogger.getTotalLogSize()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        stringResource(Res.string.debug_logs_clear_all),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }

    if (showLogViewer) {
        DesktopLogViewerDialog(
            content = selectedLogContent ?: errorReadingGeneric,
            onDismiss = { showLogViewer = false }
        )
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    DesktopWorkspaceSimulationSetting(viewModel = viewModel, platformContext = platformContext)

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    val biometricAuth = remember(platformContext) { createBiometricAuth(platformContext) }
    var biometricEnabled by remember { mutableStateOf(settingsManager.isBiometricAdminLoginEnabled()) }
    var showBiometricWarningDialog by remember { mutableStateOf(false) }
    var showBiometricAdminVerifyDialog by remember { mutableStateOf(false) }
    var showBiometricOrgWizard by remember { mutableStateOf(false) }
    var pendingBiometricEnrollmentMatch by remember { mutableStateOf<ScannerMatch?>(null) }
    var pendingBiometricEnrollments by remember { mutableStateOf<List<BiometricAdminOrgEnrollment>?>(null) }

    val configuredOrgs = viewModel.getFirebaseConfiguredOrgs()
    val useMultiOrgBiometricWizard =
        settingsManager.getBackendType() == BackendType.FIREBASE && configuredOrgs.size > 1
    val biometricEnrollments = remember(biometricEnabled) {
        settingsManager.getBiometricEnrollments()
    }

    val noneEnrolled = biometricAuth.isNoneEnrolled
    val biometricAvailable = biometricAuth.isAvailable
    val enrollmentTitle = stringResource(Res.string.biometric_enrollment_prompt_title)
    val enrollmentSubtitle = stringResource(Res.string.biometric_enrollment_prompt_subtitle)
    val enrollmentSuccessMsg = stringResource(Res.string.biometric_enrollment_success)
    val biometricDisabledMsg = stringResource(Res.string.biometric_admin_login_disabled)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.biometric_admin_login_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = when {
                    noneEnrolled -> stringResource(Res.string.biometric_admin_login_none_enrolled)
                    !biometricAvailable -> stringResource(Res.string.biometric_admin_login_not_available)
                    else -> stringResource(Res.string.biometric_admin_login_description)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (!biometricAvailable) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = biometricEnabled,
            onCheckedChange = { wantsEnabled ->
                if (wantsEnabled) {
                    showBiometricWarningDialog = true
                } else {
                    biometricEnabled = false
                    settingsManager.setBiometricAdminLoginEnabled(false)
                    showPlatformToast(platformContext, biometricDisabledMsg)
                }
            },
            enabled = biometricAvailable
        )
    }

    if (biometricEnabled && useMultiOrgBiometricWizard && biometricEnrollments.isNotEmpty()) {
        biometricEnrollments.forEach { enrollment ->
            Text(
                text = stringResource(
                    Res.string.biometric_enrollment_org_enrolled,
                    FirebaseOrgAbbreviation.abbreviate(enrollment.orgId),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
    }

    if (showBiometricWarningDialog) {
        SettingsAlertDialog(
            onDismissRequest = { showBiometricWarningDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(Res.string.biometric_warning_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(Res.string.biometric_warning_message)) },
            confirmButton = {
                SettingsButton(
                    onClick = {
                        showBiometricWarningDialog = false
                        if (useMultiOrgBiometricWizard) {
                            showBiometricOrgWizard = true
                        } else {
                            showBiometricAdminVerifyDialog = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(Res.string.biometric_warning_accept))
                }
            },
            dismissButton = {
                SettingsOutlinedButton(onClick = { showBiometricWarningDialog = false }) {
                    Text(stringResource(Res.string.biometric_warning_cancel))
                }
            }
        )
    }

    if (showBiometricOrgWizard) {
        BiometricOrgEnrollmentWizard(
            platformContext = platformContext,
            viewModel = viewModel,
            configuredOrgs = configuredOrgs,
            onCompleted = { enrollments ->
                showBiometricOrgWizard = false
                pendingBiometricEnrollments = enrollments
            },
            onDismiss = { showBiometricOrgWizard = false },
        )
    }

    if (showBiometricAdminVerifyDialog) {
        BiometricAdminVerificationDialog(
            platformContext = platformContext,
            viewModel = viewModel,
            onVerified = { match ->
                showBiometricAdminVerifyDialog = false
                pendingBiometricEnrollmentMatch = match
            },
            onDismiss = { showBiometricAdminVerifyDialog = false }
        )
    }

    LaunchedEffect(pendingBiometricEnrollmentMatch) {
        val match = pendingBiometricEnrollmentMatch ?: return@LaunchedEffect
        pendingBiometricEnrollmentMatch = null
        val ok = biometricAuth.authenticate(enrollmentTitle, enrollmentSubtitle)
        if (ok) {
            settingsManager.setBiometricAdminProfileLink(match.toBiometricAdminProfileLink())
            biometricEnabled = true
            showPlatformToast(platformContext, enrollmentSuccessMsg)
        }
    }

    LaunchedEffect(pendingBiometricEnrollments) {
        val enrollments = pendingBiometricEnrollments ?: return@LaunchedEffect
        pendingBiometricEnrollments = null
        val ok = biometricAuth.authenticate(enrollmentTitle, enrollmentSubtitle)
        if (ok) {
            settingsManager.setBiometricEnrollments(enrollments)
            biometricEnabled = true
            showPlatformToast(platformContext, enrollmentSuccessMsg)
        }
    }
}

@Composable
private fun DesktopGoogleSheetsInstructionsDialog(onDismiss: () -> Unit) {
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(Res.string.google_sheets_setup_instructions), fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(stringResource(Res.string.setup_instructions_intro), fontWeight = FontWeight.SemiBold)
                }
                item {
                    SettingsOutlinedButton(
                        onClick = { openUrl("https://console.cloud.google.com/") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.open_google_cloud_console))
                    }
                }
                val steps = listOf(
                    Res.string.step_1_title to Res.string.step_1_description,
                    Res.string.step_2_title to Res.string.step_2_description,
                    Res.string.step_3_title to Res.string.step_3_description,
                    Res.string.step_4_title to Res.string.step_4_description,
                    Res.string.step_5_title to Res.string.step_5_description,
                    Res.string.step_6_title to Res.string.step_6_description,
                    Res.string.step_7_title to Res.string.step_7_description,
                    Res.string.step_8_title to Res.string.step_8_description,
                    Res.string.step_9_title to Res.string.step_9_description
                )
                steps.forEachIndexed { index, (titleRes, descRes) ->
                    item {
                        DesktopInstructionStep(
                            number = (index + 1).toString(),
                            title = stringResource(titleRes),
                            description = stringResource(descRes)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.got_it))
            }
        }
    )
}

@Composable
private fun DesktopInstructionStep(number: String, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        SettingsCard(
            modifier = Modifier.size(24.dp),
            shape = CircleShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(number, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DesktopLogViewerDialog(content: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.8f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(Res.string.debug_logs_content), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopSettingsDetailHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    anchors: List<SettingsChildId> = emptyList(),
    selectedAnchor: SettingsChildId? = null,
    onAnchor: (SettingsChildId) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.eventmanager.app.ui.components.settings.nav.SettingsIconTile(icon, size = 42.dp)
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (anchors.size >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                anchors.forEach { child ->
                    com.eventmanager.app.ui.components.admin.AdminFilterPill(
                        label = settingsChildTitle(child),
                        selected = child == selectedAnchor,
                        onClick = { onAnchor(child) },
                    )
                }
            }
        }
    }
}

/** « Workspace fictif »: this computer's simulated Google Workspace for the Intégration, off by default. */
@Composable
private fun DesktopWorkspaceSimulationSetting(
    viewModel: EventManagerViewModel,
    platformContext: com.eventmanager.app.platform.PlatformContext,
) {
    val on by viewModel.workspaceSimulationOn.collectAsState()
    val resetDone = stringResource(Res.string.workspace_simulation_reset_done)
    val scenarioPath = remember(on) { if (on) viewModel.workspaceSimulationScenarioPath() else null }
    WorkspaceSimulationSettingRow(
        on = on,
        scenarioPath = scenarioPath,
        onToggle = { viewModel.setWorkspaceSimulationEnabled(it) },
        onReset = {
            viewModel.resetWorkspaceSimulation()
            showPlatformToast(platformContext, resetDone)
        },
    )
}

/** The switch, and when it is on the scenario's path and « Remettre à zéro », in the style of the debug mode. */
@Composable
internal fun WorkspaceSimulationSettingRow(
    on: Boolean,
    scenarioPath: String?,
    onToggle: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    DesktopSettingsToggleRow(
        title = stringResource(Res.string.onboarding_workspace_sim_label),
        description = stringResource(Res.string.workspace_simulation_description),
        checked = on,
        onCheckedChange = onToggle,
    )
    if (on) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = scenarioPath?.let { stringResource(Res.string.workspace_simulation_scenario, it) }.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onReset) {
                Text(stringResource(Res.string.workspace_simulation_reset))
            }
        }
    }
}

@Composable
private fun DesktopSettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val framed = com.eventmanager.app.ui.components.settings.LocalSettingsFramed.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = com.eventmanager.app.ui.components.settings.SettingsKitDefaults.BlockShape,
        color = if (framed) androidx.compose.ui.graphics.Color.Transparent else com.eventmanager.app.ui.components.admin.adminCardColor(),
        border = if (framed) null else BorderStroke(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor()),
        shadowElevation = if (framed) 0.dp else com.eventmanager.app.ui.components.admin.adminLift(),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (framed) 0.dp else 16.dp, vertical = if (framed) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(16.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
private fun SheetNameField(label: String, value: String, onValueChange: (String) -> Unit) {
    SettingsTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
private fun DesktopNfcExpandSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun UninstallDataSection(
    onUninstallClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsOutlinedButton(
            onClick = onUninstallClick,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.uninstall_data_title))
        }
        Text(
            text = stringResource(Res.string.uninstall_data_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DesktopSettingsCategory(
    section: DesktopSettingsNav,
    selectedSection: DesktopSettingsNav,
    @Suppress("UNUSED_PARAMETER") title: String,
    @Suppress("UNUSED_PARAMETER") icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (section != selectedSection) return
    if (section in DesktopKitSections) {
        // These pages are made of settings blocks that already sit on their own cards.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    } else {
        com.eventmanager.app.ui.components.settings.SettingsPageCard(spacing = 14.dp, content = content)
    }
}

private val DesktopKitSections = setOf(
    DesktopSettingsNav.SyncConnection, DesktopSettingsNav.SyncTeam, DesktopSettingsNav.SyncOnline,
    DesktopSettingsNav.SyncBackup, DesktopSettingsNav.SyncSheets, DesktopSettingsNav.Spaces,
    DesktopSettingsNav.PhotoBoothAdmin, DesktopSettingsNav.Onboarding, DesktopSettingsNav.Catalog,
    DesktopSettingsNav.Maintenance, DesktopSettingsNav.Email,
)
