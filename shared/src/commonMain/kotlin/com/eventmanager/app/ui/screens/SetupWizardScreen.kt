package com.eventmanager.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.security.firebaseOAuthCredentialsReady
import com.eventmanager.app.data.remote.FirebaseOrgBootstrap
import com.eventmanager.app.data.repository.EventManagerRepository
import com.eventmanager.app.data.sync.GoogleSheetsService
import com.eventmanager.app.data.sync.SyncResult
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.platform.createDatabase
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.pushPop
import com.eventmanager.app.ui.platform.QrImageImport
import com.eventmanager.app.ui.platform.applyLocaleChange
import com.eventmanager.app.ui.platform.applyLocaleOrThemeChange
import com.eventmanager.app.ui.platform.applyThemeAppearanceChange
import com.eventmanager.app.ui.platform.importQrFromImage
import com.eventmanager.app.ui.platform.startSetupDemo
import com.eventmanager.app.ui.platform.supportsQrImageImport
import com.eventmanager.app.ui.platform.supportsResolutionScaleStep
import com.eventmanager.app.ui.platform.supportsSetupDemo
import com.eventmanager.app.ui.setup.SetupLayout
import com.eventmanager.app.ui.setup.SetupPageTitle
import com.eventmanager.app.ui.setup.SetupRailItem
import com.eventmanager.app.ui.setup.SetupSegmentedProgress
import com.eventmanager.app.ui.setup.SetupStepRail
import com.eventmanager.app.ui.setup.setupLayoutFor
import com.eventmanager.app.ui.theme.ThemeMode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

internal enum class SetupPathChoice { JOIN, FIREBASE, SHEETS }

private enum class SetupStep {
    WELCOME,
    APPEARANCE,
    CHOOSE_PATH,
    JOIN_ORG,
    FIREBASE_PROJECT,
    SHEETS,
    FIREBASE_SIGN_IN,
    FIRST_SYNC,
    READY,
}

@Composable
private fun SetupStep.railLabel(): String = when (this) {
    SetupStep.WELCOME -> stringResource(Res.string.setup_rail_welcome)
    SetupStep.APPEARANCE -> stringResource(Res.string.setup_appearance_title)
    SetupStep.CHOOSE_PATH -> stringResource(Res.string.setup_rail_connect)
    SetupStep.JOIN_ORG -> stringResource(Res.string.setup_rail_join)
    SetupStep.FIREBASE_PROJECT -> stringResource(Res.string.setup_rail_org)
    SetupStep.SHEETS -> stringResource(Res.string.setup_rail_sheets)
    SetupStep.FIREBASE_SIGN_IN -> stringResource(Res.string.setup_rail_account)
    SetupStep.FIRST_SYNC -> stringResource(Res.string.setup_rail_sync)
    SetupStep.READY -> stringResource(Res.string.setup_ready_title)
}

private fun SetupStep.icon(): ImageVector = when (this) {
    SetupStep.WELCOME -> Icons.Default.Language
    SetupStep.APPEARANCE -> Icons.Default.Palette
    SetupStep.CHOOSE_PATH -> Icons.Default.Hub
    SetupStep.JOIN_ORG -> Icons.Default.QrCodeScanner
    SetupStep.FIREBASE_PROJECT -> Icons.Default.Business
    SetupStep.SHEETS -> Icons.Default.TableChart
    SetupStep.FIREBASE_SIGN_IN -> Icons.Default.Person
    SetupStep.FIRST_SYNC -> Icons.Default.Sync
    SetupStep.READY -> Icons.Default.CheckCircle
}

/** Page title and line; null where the page draws its own heading. */
@Composable
private fun SetupStep.heading(): Pair<String, String?>? = when (this) {
    SetupStep.APPEARANCE -> stringResource(Res.string.setup_appearance_title) to null
    SetupStep.CHOOSE_PATH -> stringResource(Res.string.setup_path_title) to stringResource(Res.string.setup_path_description)
    SetupStep.JOIN_ORG -> stringResource(Res.string.setup_join_title) to stringResource(Res.string.setup_join_body)
    SetupStep.FIREBASE_PROJECT -> stringResource(Res.string.setup_firebase_title) to stringResource(Res.string.setup_firebase_body)
    SetupStep.SHEETS -> stringResource(Res.string.setup_sheets_page_title) to null
    else -> null
}

private fun serviceAccountEmailFromJson(json: String?): String? {
    if (json.isNullOrBlank()) return null
    return Regex(""""client_email"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.get(1)
}

/**
 * The app root is keyed on the language, so picking a language rebuilds the wizard
 * and its remembered state. This keeps the page to reopen on across that rebuild.
 */
private object SetupWizardResume {
    var pendingPage: Int? = null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    platformContext: PlatformContext,
    onSetupComplete: () -> Unit,
    onThemeModeChanged: (String) -> Unit = {},
    onRequestFirebaseSignIn: (() -> Unit)? = null,
    firebaseAuthEmail: String? = null,
    firebaseSignInFeedback: String? = null,
) {
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    val fileManager = remember(platformContext) { PlatformFileManager(platformContext) }
    val scope = rememberCoroutineScope()
    var selectedPath by remember { mutableStateOf<SetupPathChoice?>(null) }
    val selectedBackend = when (selectedPath) {
        SetupPathChoice.SHEETS -> BackendType.SHEETS
        SetupPathChoice.JOIN, SetupPathChoice.FIREBASE -> BackendType.FIREBASE
        null -> settingsManager.getBackendType()
    }
    val steps = remember(selectedPath) {
        buildList {
            add(SetupStep.WELCOME)
            add(SetupStep.APPEARANCE)
            add(SetupStep.CHOOSE_PATH)
            when (selectedPath) {
                SetupPathChoice.JOIN -> {
                    add(SetupStep.JOIN_ORG)
                    add(SetupStep.FIREBASE_SIGN_IN)
                }
                SetupPathChoice.FIREBASE -> {
                    add(SetupStep.FIREBASE_PROJECT)
                    add(SetupStep.FIREBASE_SIGN_IN)
                }
                SetupPathChoice.SHEETS -> add(SetupStep.SHEETS)
                null -> Unit
            }
            add(SetupStep.FIRST_SYNC)
            add(SetupStep.READY)
        }
    }

    var page by remember {
        mutableIntStateOf(SetupWizardResume.pendingPage.also { SetupWizardResume.pendingPage = null } ?: 0)
    }
    var forward by remember { mutableStateOf(true) }
    fun goTo(target: Int) {
        val clamped = target.coerceIn(0, steps.lastIndex)
        forward = clamped >= page
        page = clamped
    }

    var selectedLanguage by remember { mutableStateOf(settingsManager.getLanguage()) }
    var selectedTheme by remember { mutableStateOf(ThemeMode.fromString(settingsManager.getThemeMode())) }
    var selectedColorTheme by remember { mutableStateOf(settingsManager.getColorTheme()) }
    var resolutionScale by remember { mutableStateOf(settingsManager.getResolutionScale()) }
    val baselineScale = remember { settingsManager.getResolutionScale().coerceIn(0.8f, 1.2f) }

    var spreadsheetId by remember { mutableStateOf(settingsManager.getSpreadsheetId()) }
    var guestListSheet by remember { mutableStateOf(settingsManager.getGuestListSheet()) }
    var volunteerSheet by remember { mutableStateOf(settingsManager.getVolunteerSheet()) }
    var jobsSheet by remember { mutableStateOf(settingsManager.getJobsSheet()) }
    var volunteerGuestListSheet by remember { mutableStateOf(settingsManager.getVolunteerGuestListSheet()) }
    var jobTypesSheet by remember { mutableStateOf(settingsManager.getJobTypesSheet()) }
    var venuesSheet by remember { mutableStateOf(settingsManager.getVenuesSheet()) }
    var salesItemsSheet by remember { mutableStateOf(settingsManager.getSalesItemsSheet()) }
    var tempGuestListSheet by remember { mutableStateOf(settingsManager.getTempGuestListSheet()) }
    var settingsSheet by remember { mutableStateOf(settingsManager.getSettingsSheet()) }

    var jsonKeyStatus by remember { mutableStateOf<String?>(null) }
    var jsonKeyPresent by remember { mutableStateOf(fileManager.getServiceAccountFile() != null) }
    var serviceAccountEmail by remember {
        mutableStateOf(serviceAccountEmailFromJson(fileManager.readServiceAccountJson()))
    }
    var sheetsCloudDone by remember { mutableStateOf(jsonKeyPresent) }
    var sheetsShareDone by remember { mutableStateOf(false) }
    var firebaseConfiguredOrgs by remember {
        mutableStateOf(
            settingsManager.getFirebaseConfiguredOrgs().ifEmpty {
                listOf(
                    com.eventmanager.app.data.remote.FirebaseConfiguredOrg(
                        orgId = settingsManager.getFirebaseOrgId(),
                        colorArgb = com.eventmanager.app.data.remote.FirebaseConfiguredOrgCodec.defaultColorForIndex(0),
                    ),
                )
            },
        )
    }
    var firebaseProjectId by remember { mutableStateOf(settingsManager.getFirebaseProjectId()) }
    var firebaseApplicationId by remember { mutableStateOf(settingsManager.getFirebaseApplicationId()) }
    var firebaseApiKey by remember { mutableStateOf(settingsManager.getFirebaseApiKey()) }
    var firebaseWebClientId by remember { mutableStateOf(settingsManager.getFirebaseWebClientId()) }
    var firebaseWebClientSecret by remember { mutableStateOf(settingsManager.getFirebaseWebClientSecret()) }
    var firebaseJoinImported by remember { mutableStateOf(settingsManager.isFirebaseJoinImported()) }
    // Mirrored as state: the "continue" gate below reads it, and a plain settings read never
    // recomposes when a scan or a manually typed invitation code stores a new one.
    var firebaseBootstrapCode by remember { mutableStateOf(settingsManager.getFirebaseBootstrapCode()) }
    var joinError by remember { mutableStateOf<String?>(null) }
    var joinNeedsInvite by remember { mutableStateOf(false) }
    var importingImage by remember { mutableStateOf(false) }
    var authEmail by remember {
        mutableStateOf(firebaseAuthEmail ?: settingsManager.getFirebaseAuthEmail().ifBlank { null })
    }
    LaunchedEffect(firebaseAuthEmail) {
        if (!firebaseAuthEmail.isNullOrBlank()) authEmail = firebaseAuthEmail
        else {
            val fromSettings = settingsManager.getFirebaseAuthEmail().ifBlank { null }
            if (fromSettings != null) authEmail = fromSettings
        }
    }
    var signingIn by remember { mutableStateOf(false) }
    LaunchedEffect(authEmail, firebaseSignInFeedback) { signingIn = false }
    var firstSyncRunning by remember { mutableStateOf(false) }
    var firstSyncError by remember { mutableStateOf<String?>(null) }
    var firstSyncDone by remember { mutableStateOf(false) }
    var syncCounts by remember { mutableStateOf<SetupSyncCounts?>(null) }
    var showFirebaseTutorial by remember { mutableStateOf(false) }
    var demoStarting by remember { mutableStateOf(false) }
    var demoError by remember { mutableStateOf<String?>(null) }
    // Resolved here: the scanner callback is not a composable scope.
    val joinOAuthMissingMessage = stringResource(Res.string.firebase_join_error_oauth_missing)
    val joinInviteMissingMessage = stringResource(Res.string.firebase_join_error_invite_missing)
    val invalidJoinCodeMessage = stringResource(Res.string.firebase_join_error_invalid)
    val noQrInImageMessage = stringResource(Res.string.setup_join_no_qr_in_image)
    val demoErrorFormat = stringResource(Res.string.setup_demo_error, "%s")

    fun persistFirebaseFields() {
        settingsManager.setFirebaseConfiguredOrgs(firebaseConfiguredOrgs)
        settingsManager.setFirebaseProjectId(firebaseProjectId.trim())
        settingsManager.setFirebaseApplicationId(firebaseApplicationId.trim())
        settingsManager.setFirebaseApiKey(firebaseApiKey.trim())
        settingsManager.setFirebaseWebClientId(firebaseWebClientId.trim())
        settingsManager.setFirebaseWebClientSecret(firebaseWebClientSecret.trim())
    }

    fun reloadFirebaseFromSettings() {
        firebaseConfiguredOrgs = settingsManager.getFirebaseConfiguredOrgs()
        firebaseProjectId = settingsManager.getFirebaseProjectId()
        firebaseApplicationId = settingsManager.getFirebaseApplicationId()
        firebaseApiKey = settingsManager.getFirebaseApiKey()
        firebaseWebClientId = settingsManager.getFirebaseWebClientId()
        firebaseWebClientSecret = settingsManager.getFirebaseWebClientSecret()
        firebaseJoinImported = settingsManager.isFirebaseJoinImported()
        firebaseBootstrapCode = settingsManager.getFirebaseBootstrapCode()
    }

    fun firebaseProjectReady(): Boolean =
        firebaseProjectId.isNotBlank() && firebaseApplicationId.isNotBlank() && firebaseApiKey.isNotBlank()

    fun firebaseOAuthReady(): Boolean =
        firebaseOAuthCredentialsReady(firebaseWebClientId, firebaseWebClientSecret)

    fun firebaseOrgReady(): Boolean =
        firebaseConfiguredOrgs.any { FirebaseOrgBootstrap.isValidOrgId(it.orgId) }

    fun firebaseAuthReady(): Boolean = !authEmail.isNullOrBlank()

    fun sheetsStepReady(): Boolean =
        spreadsheetId.isNotBlank() && spreadsheetId != "YOUR_SPREADSHEET_ID_HERE"

    fun finishSetup() {
        settingsManager.setSetupWizardCompleted(true)
        settingsManager.markOpenWelcomeAfterSetup()
        onSetupComplete()
    }

    fun runFirstSync() {
        scope.launch {
            firstSyncRunning = true
            firstSyncError = null
            settingsManager.setBackendType(selectedBackend)
            val result = withContext(Dispatchers.IO) {
                try {
                    when (selectedBackend) {
                        BackendType.FIREBASE -> {
                            persistFirebaseFields()
                            val projectOk = firebaseProjectReady() && firebaseOrgReady()
                            if (!projectOk || !firebaseAuthReady()) {
                                SyncResult.Error("Complete Firebase setup and Google Sign-In first")
                            } else {
                                val auth = com.eventmanager.app.data.remote.createFirebaseAuthService(platformContext)
                                val authResult = when {
                                    auth.isSignedIn() -> com.eventmanager.app.data.remote.FirebaseAuthResult.Success(
                                        uid = auth.currentUserId().orEmpty(),
                                        email = auth.currentUserEmail(),
                                    )
                                    else -> auth.restoreSession() ?: auth.signInWithGoogle()
                                }
                                when (authResult) {
                                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Error ->
                                        SyncResult.Error(authResult.message)
                                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Success -> {
                                        authEmail = authResult.email
                                        settingsManager.setFirebaseAuthEmail(authResult.email.orEmpty())
                                        val gateway = com.eventmanager.app.data.remote.createFirestoreGateway(
                                            platformContext,
                                            settingsManager,
                                        )
                                        val activeOrgId = settingsManager.getFirebaseOrgId().trim()
                                        val membershipError: SyncResult.Error? = when (selectedPath) {
                                            SetupPathChoice.JOIN -> {
                                                val invite = settingsManager.getFirebaseBootstrapCode()
                                                if (invite.isBlank()) {
                                                    SyncResult.Error(
                                                        "Invitation code missing — scan a full join QR from Settings, or enter the 8-character invitation code",
                                                    )
                                                } else {
                                                    // Shared path: already-a-member is a no-op, and
                                                    // refusals come back with an actionable message.
                                                    runCatching {
                                                        FirebaseOrgBootstrap.ensureOrgBootstrappedIfNeeded(
                                                            gateway = gateway,
                                                            settings = settingsManager,
                                                            orgId = activeOrgId,
                                                            intent = com.eventmanager.app.data.remote
                                                                .OrgBootstrapIntent.ENSURE_MEMBERSHIP,
                                                            signedInUid = authResult.uid,
                                                            signedInEmail = authResult.email,
                                                        )
                                                    }.exceptionOrNull()?.let { e ->
                                                        SyncResult.Error(e.message ?: "Failed to join organization")
                                                    }
                                                }
                                            }
                                            else -> {
                                                val bootstrapCode = com.eventmanager.app.data.remote.MemberRoleAdmin
                                                    .bootstrapOrgAdmin(
                                                        gateway = gateway,
                                                        orgId = activeOrgId,
                                                        uid = authResult.uid,
                                                        email = authResult.email,
                                                        allowedEmailDomains = settingsManager.getAllowedEmailDomains(),
                                                    )
                                                settingsManager.setFirebaseBootstrapCode(bootstrapCode)
                                                null
                                            }
                                        }
                                        if (membershipError != null) {
                                            membershipError
                                        } else {
                                            settingsManager.applyLocalInstitutionBackendAnnouncement(
                                                com.eventmanager.app.data.remote.InstitutionBackendAnnouncement(
                                                    backendType = BackendType.FIREBASE,
                                                    migrationId = "",
                                                    migratedAt = System.currentTimeMillis(),
                                                    firebaseOrgId = activeOrgId,
                                                )
                                            )
                                            val db = createDatabase(platformContext)
                                            val repository = EventManagerRepository(
                                                db.guestDao(), db.volunteerDao(), db.jobDao(),
                                                db.jobTypeConfigDao(), db.venueDao(), db.salesSheetItemDao(),
                                                db.accountTransferDao(), db.guestFormDao(), db.cloakroomCardDao()
                                            )
                                            val ledger = com.eventmanager.app.data.remote.FirebaseLedgerService(
                                                repository, settingsManager, gateway,
                                            )
                                            val firebase = com.eventmanager.app.data.remote.FirebaseRemoteBackend(
                                                platformContext = platformContext,
                                                repository = repository,
                                                settingsManager = settingsManager,
                                                firestoreGateway = gateway,
                                                ledgerService = ledger,
                                            )
                                            firebase.performStartupSync()
                                        }
                                    }
                                }
                            }
                        }
                        BackendType.SHEETS -> {
                            settingsManager.saveSpreadsheetId(spreadsheetId)
                            settingsManager.saveGuestListSheet(guestListSheet)
                            settingsManager.saveVolunteerSheet(volunteerSheet)
                            settingsManager.saveJobsSheet(jobsSheet)
                            settingsManager.saveVolunteerGuestListSheet(volunteerGuestListSheet)
                            settingsManager.saveJobTypesSheet(jobTypesSheet)
                            settingsManager.saveVenuesSheet(venuesSheet)
                            settingsManager.saveSalesItemsSheet(salesItemsSheet)
                            settingsManager.saveTempGuestListSheet(tempGuestListSheet)
                            settingsManager.saveSettingsSheet(settingsSheet)
                            val db = createDatabase(platformContext)
                            val repository = EventManagerRepository(
                                db.guestDao(), db.volunteerDao(), db.jobDao(),
                                db.jobTypeConfigDao(), db.venueDao(), db.salesSheetItemDao(),
                                db.accountTransferDao(), db.guestFormDao(), db.cloakroomCardDao()
                            )
                            val syncManager = com.eventmanager.app.data.sync.SyncManager(
                                platformContext, repository, GoogleSheetsService(platformContext)
                            )
                            syncManager.repairSheetStructureThenFullDownload()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    SyncResult.Error(e.message ?: "Sync failed")
                }
            }
            firstSyncRunning = false
            if (result is SyncResult.Success) {
                firstSyncDone = true
                settingsManager.markSkipNextStartupSync()
            } else {
                firstSyncError = (result as? SyncResult.Error)?.message ?: "Sync failed"
            }
        }
    }

    fun joinReady(): Boolean =
        firebaseProjectReady() && firebaseOrgReady() && firebaseOAuthReady() && firebaseBootstrapCode.isNotBlank()

    var manualInviteCode by remember { mutableStateOf("") }
    var joinRescan by remember { mutableStateOf(false) }

    /**
     * A join code from the camera, an image, "Coller" or typing. Same checks as the old scan
     * dialog: a legacy QR without the OAuth secret or the invitation still imports the project
     * options, so the page has to say which piece is still missing. While typing, a code that
     * does not decode yet shows no error.
     */
    fun handleJoinPayload(raw: String, fromTyping: Boolean) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || (fromTyping && trimmed.length < 24)) {
            joinError = null
            return
        }
        val result = com.eventmanager.app.data.remote.FirebaseJoinImport.apply(settingsManager, trimmed, manualInviteCode)
        joinError = when (result) {
            is com.eventmanager.app.data.remote.FirebaseJoinImportResult.Undecodable ->
                if (fromTyping) null else result.message ?: invalidJoinCodeMessage
            is com.eventmanager.app.data.remote.FirebaseJoinImportResult.Incomplete -> when (result.problem) {
                com.eventmanager.app.data.remote.FirebaseJoinImportProblem.OAUTH_SECRET_MISSING -> joinOAuthMissingMessage
                com.eventmanager.app.data.remote.FirebaseJoinImportProblem.INVITATION_MISSING -> {
                    joinNeedsInvite = true
                    joinInviteMissingMessage
                }
            }
            is com.eventmanager.app.data.remote.FirebaseJoinImportResult.Complete -> null
        }
        if (result is com.eventmanager.app.data.remote.FirebaseJoinImportResult.Complete) joinRescan = false
        reloadFirebaseFromSettings()
    }

    fun importJoinImage() {
        if (importingImage) return
        scope.launch {
            importingImage = true
            when (val result = importQrFromImage()) {
                is QrImageImport.Found -> handleJoinPayload(result.payload, false)
                QrImageImport.NotFound -> joinError = noQrInImageMessage
                is QrImageImport.Failed -> joinError = result.message
                QrImageImport.Cancelled -> Unit
            }
            importingImage = false
        }
    }

    fun signIn() {
        persistFirebaseFields()
        firstSyncError = null
        if (onRequestFirebaseSignIn != null) {
            onRequestFirebaseSignIn()
        } else {
            signingIn = true
            scope.launch {
                when (val result = com.eventmanager.app.data.remote
                    .createFirebaseAuthService(platformContext)
                    .signInWithGoogle()
                ) {
                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Success -> {
                        authEmail = result.email
                        settingsManager.setFirebaseAuthEmail(result.email.orEmpty())
                    }
                    is com.eventmanager.app.data.remote.FirebaseAuthResult.Error -> {
                        firstSyncError = result.message
                    }
                }
                signingIn = false
            }
        }
    }

    fun startDemo() {
        if (demoStarting) return
        scope.launch {
            demoStarting = true
            demoError = null
            val error = startSetupDemo(platformContext)
            if (error != null) {
                demoError = demoErrorFormat.replace("%s", error)
                demoStarting = false
            }
        }
    }

    val currentStep = steps.getOrElse(page) { SetupStep.WELCOME }

    // The first sync starts by itself; once it is over the real counts are read and the final
    // page opens.
    LaunchedEffect(currentStep) {
        if (currentStep == SetupStep.FIRST_SYNC && selectedPath != null && !firstSyncRunning && !firstSyncDone) runFirstSync()
    }
    LaunchedEffect(firstSyncDone) {
        if (!firstSyncDone) return@LaunchedEffect
        syncCounts = withContext(Dispatchers.IO) {
            runCatching {
                val db = createDatabase(platformContext)
                SetupSyncCounts(
                    volunteers = db.volunteerDao().getAllVolunteers().first().size,
                    shifts = db.jobDao().getAllJobs().first().size,
                    guests = db.guestDao().getAllGuests().first().size,
                    venues = db.venueDao().getAllVenues().first().size,
                )
            }.getOrNull()
        }
        delay(1_400)
        if (steps.getOrNull(page) == SetupStep.FIRST_SYNC) goTo(steps.indexOf(SetupStep.READY))
    }

    val density = LocalDensity.current
    val previewScale = resolutionScale.coerceIn(0.8f, 1.2f)
    val previewDensity = remember(density, baselineScale, previewScale) {
        Density(
            density.density * baselineScale / previewScale,
            density.fontScale * baselineScale / previewScale,
        )
    }
    val backgroundStyle = remember(settingsManager) { settingsManager.getBackgroundAnimationStyle() }
    val backgroundOpacity = remember(settingsManager) { settingsManager.getBackgroundAnimationOpacity() }
    val motion = adminMotionOn()
    val previewDark = when (selectedTheme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.DEFAULT -> isSystemInDarkTheme()
    }

    val continueEnabled = when (currentStep) {
        SetupStep.CHOOSE_PATH -> selectedPath != null
        SetupStep.JOIN_ORG -> joinReady()
        SetupStep.FIREBASE_PROJECT -> firebaseOrgReady() && firebaseProjectReady() && firebaseOAuthReady()
        SetupStep.FIREBASE_SIGN_IN -> firebaseAuthReady()
        SetupStep.SHEETS -> jsonKeyPresent && sheetsStepReady()
        SetupStep.FIRST_SYNC -> firstSyncError != null && !firstSyncRunning
        else -> true
    }
    // The leaving page stays on screen (and clickable) while the new one slides in: a click on
    // its buttons must not move the wizard a second time.
    fun onContinue(fromPage: Int) {
        if (fromPage != page) return
        when (currentStep) {
            SetupStep.FIREBASE_PROJECT, SetupStep.JOIN_ORG -> persistFirebaseFields()
            SetupStep.FIRST_SYNC -> {
                runFirstSync()
                return
            }
            else -> Unit
        }
        goTo(page + 1)
    }
    val canGoBack = page > 0 && currentStep != SetupStep.READY && !firstSyncRunning

    val pageContent: @Composable (SetupStep, SetupLayout) -> Unit = { step, layout ->
        when (step) {
            SetupStep.WELCOME -> SetupWelcomePage(
                layout = layout,
                selectedLanguage = selectedLanguage,
                onSelectLanguage = { code ->
                    if (code != selectedLanguage) {
                        selectedLanguage = code
                        settingsManager.saveLanguage(code)
                        settingsManager.markSkipNextStartupSync()
                        applyLocaleChange(platformContext)
                    }
                },
                onStart = { if (steps.getOrNull(page) == SetupStep.WELCOME) goTo(page + 1) },
                showDemo = supportsSetupDemo(),
                demoStarting = demoStarting,
                demoError = demoError,
                onStartDemo = { startDemo() },
            )
            SetupStep.APPEARANCE -> SetupAppearancePage(
                selectedTheme = selectedTheme,
                onSelectTheme = { mode ->
                    selectedTheme = mode
                    settingsManager.saveThemeMode(mode.value)
                    onThemeModeChanged(mode.value)
                    settingsManager.markSkipNextStartupSync()
                    applyThemeAppearanceChange(platformContext)
                },
                selectedColorTheme = selectedColorTheme,
                previewDark = previewDark,
                onSelectColor = { key ->
                    selectedColorTheme = key
                    settingsManager.saveColorTheme(key)
                    settingsManager.markSkipNextStartupSync()
                    applyThemeAppearanceChange(platformContext)
                },
                showLayoutScale = supportsResolutionScaleStep(),
                resolutionScale = resolutionScale,
                onSaveScale = { scale ->
                    resolutionScale = scale
                    settingsManager.saveResolutionScale(scale)
                    applyLocaleOrThemeChange(platformContext)
                },
                onRecommendedScale = {
                    resolutionScale = 1.07f
                    settingsManager.saveResolutionScale(1.07f)
                    applyLocaleOrThemeChange(platformContext)
                },
            )
            SetupStep.CHOOSE_PATH -> SetupChoosePathPage(
                selected = selectedPath,
                onSelect = { path ->
                    selectedPath = path
                    settingsManager.setBackendType(
                        if (path == SetupPathChoice.SHEETS) BackendType.SHEETS else BackendType.FIREBASE,
                    )
                },
            )
            SetupStep.JOIN_ORG -> SetupJoinPage(
                layout = layout,
                imported = joinReady() && joinError == null && !joinRescan,
                orgId = settingsManager.getFirebaseOrgId().ifBlank {
                    firebaseConfiguredOrgs.firstOrNull { it.orgId.isNotBlank() }?.orgId.orEmpty()
                },
                joinError = joinError,
                showInviteField = joinNeedsInvite,
                canImportImage = supportsQrImageImport(),
                importingImage = importingImage,
                onPayload = { raw, typing -> handleJoinPayload(raw, typing) },
                onImportImage = { importJoinImage() },
                onInviteCodeChange = { code ->
                    manualInviteCode = code
                    settingsManager.setFirebaseBootstrapCode(code)
                    joinError = null
                    reloadFirebaseFromSettings()
                },
                onScanAgain = { joinRescan = true },
            )
            SetupStep.FIREBASE_PROJECT -> SetupFirebasePage(
                layout = layout,
                platformContext = platformContext,
                settingsManager = settingsManager,
                orgId = firebaseConfiguredOrgs.firstOrNull()?.orgId.orEmpty(),
                onOrgIdChange = { newId ->
                    val color = firebaseConfiguredOrgs.firstOrNull()?.colorArgb
                        ?: com.eventmanager.app.data.remote.FirebaseConfiguredOrgCodec.defaultColorForIndex(0)
                    firebaseConfiguredOrgs = listOf(
                        com.eventmanager.app.data.remote.FirebaseConfiguredOrg(orgId = newId, colorArgb = color),
                    )
                },
                projectId = firebaseProjectId,
                onProjectIdChange = { firebaseProjectId = it },
                applicationId = firebaseApplicationId,
                onApplicationIdChange = { firebaseApplicationId = it },
                apiKey = firebaseApiKey,
                onApiKeyChange = { firebaseApiKey = it },
                webClientId = firebaseWebClientId,
                onWebClientIdChange = { firebaseWebClientId = it },
                webClientSecret = firebaseWebClientSecret,
                onWebClientSecretChange = { firebaseWebClientSecret = it },
                orgReady = firebaseOrgReady(),
                projectReady = firebaseProjectReady(),
                oauthReady = firebaseOAuthReady(),
                onOpenTutorial = { showFirebaseTutorial = true },
            )
            SetupStep.SHEETS -> SetupSheetsPage(
                platformContext = platformContext,
                cloudDone = sheetsCloudDone,
                onCloudDone = { sheetsCloudDone = true },
                keyDone = jsonKeyPresent,
                keyStatus = jsonKeyStatus,
                onKeyStatus = { status ->
                    jsonKeyStatus = status
                    jsonKeyPresent = fileManager.getServiceAccountFile() != null
                    serviceAccountEmail = serviceAccountEmailFromJson(fileManager.readServiceAccountJson())
                    if (jsonKeyPresent) sheetsCloudDone = true
                },
                spreadsheetId = spreadsheetId,
                onSpreadsheetIdChange = { spreadsheetId = it },
                spreadsheetDone = sheetsStepReady(),
                serviceAccountEmail = serviceAccountEmail,
                shareDone = sheetsShareDone,
                onShareDone = { sheetsShareDone = true },
                sheetNames = listOf(
                    SheetNameField(Res.string.guest_list_sheet_label, guestListSheet) { guestListSheet = it },
                    SheetNameField(Res.string.volunteer_sheet_label, volunteerSheet) { volunteerSheet = it },
                    SheetNameField(Res.string.shifts_sheet_label, jobsSheet) { jobsSheet = it },
                    SheetNameField(Res.string.volunteer_guest_list_sheet_label, volunteerGuestListSheet) { volunteerGuestListSheet = it },
                    SheetNameField(Res.string.shift_types_sheet_label, jobTypesSheet) { jobTypesSheet = it },
                    SheetNameField(Res.string.venues_sheet_label, venuesSheet) { venuesSheet = it },
                    SheetNameField(Res.string.sales_items_sheet_label, salesItemsSheet) { salesItemsSheet = it },
                    SheetNameField(Res.string.temp_guest_list_sheet_label, tempGuestListSheet) { tempGuestListSheet = it },
                    SheetNameField(Res.string.settings_sheet_label, settingsSheet) { settingsSheet = it },
                ),
            )
            SetupStep.FIREBASE_SIGN_IN -> SetupSignInPage(
                authEmail = authEmail,
                orgId = settingsManager.getFirebaseOrgId().ifBlank {
                    firebaseConfiguredOrgs.firstOrNull { it.orgId.isNotBlank() }?.orgId.orEmpty()
                },
                feedback = firebaseSignInFeedback ?: firstSyncError,
                signingIn = signingIn,
                onSignIn = { signIn() },
            )
            SetupStep.FIRST_SYNC -> SetupSyncPage(firstSyncRunning, firstSyncDone, firstSyncError, syncCounts)
            SetupStep.READY -> SetupReadyPage(
                layout = layout,
                rows = buildList {
                    if (selectedBackend == BackendType.FIREBASE) {
                        val org = settingsManager.getFirebaseOrgId()
                        if (org.isNotBlank()) add(Triple(Icons.Default.Business, stringResource(Res.string.setup_org_label), org))
                    } else if (spreadsheetId.isNotBlank()) {
                        add(Triple(Icons.Default.TableChart, stringResource(Res.string.setup_ready_spreadsheet), "…" + spreadsheetId.takeLast(12)))
                    }
                    authEmail?.takeIf { it.isNotBlank() && selectedBackend == BackendType.FIREBASE }?.let {
                        add(Triple(Icons.Default.Person, stringResource(Res.string.setup_ready_account), it))
                    }
                    syncCounts?.let {
                        add(Triple(Icons.Default.People, stringResource(Res.string.setup_sync_volunteers), it.volunteers.toString()))
                        add(Triple(Icons.Default.Place, stringResource(Res.string.setup_sync_venues), it.venues.toString()))
                    }
                },
                onOpen = { finishSetup() },
            )
        }
    }

    val primaryLabel = when (currentStep) {
        SetupStep.FIRST_SYNC -> stringResource(Res.string.setup_retry)
        else -> stringResource(Res.string.setup_continue)
    }
    val railItems = steps.filter { it != SetupStep.READY && it != SetupStep.WELCOME }
        .map { SetupRailItem(it.railLabel(), it.icon()) }
    val railIndex = (page - 1).coerceAtLeast(0)
    val stepLabel = stringResource(
        Res.string.setup_step_short,
        currentStep.railLabel(),
        railIndex + 1,
        railItems.size,
    )
    val showPrimary = currentStep != SetupStep.FIRST_SYNC || firstSyncError != null

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Never blurred: the setup sits straight on the animated background.
        AppBackgroundAnimation(
            style = backgroundStyle,
            opacity = backgroundOpacity,
            settingsManager = settingsManager,
            isDesktop = platformContext.isDesktop,
            modifier = Modifier.fillMaxSize(),
        )
        val layout = setupLayoutFor(maxWidth)
        CompositionLocalProvider(LocalDensity provides previewDensity) {
            AnimatedContent(
                targetState = page,
                transitionSpec = { pushPop(motion, forward) },
                label = "setupPage",
                modifier = Modifier.fillMaxSize(),
            ) { shownPage ->
                val step = steps.getOrElse(shownPage) { SetupStep.WELCOME }
                val shownFull = step == SetupStep.WELCOME || step == SetupStep.READY
                if (shownFull) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = if (layout == SetupLayout.Phone) 28.dp else 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        pageContent(step, layout)
                    }
                } else {
                    val body: @Composable ColumnScope.() -> Unit = {
                        step.heading()?.let { (title, line) -> SetupPageTitle(title, line) }
                        pageContent(step, layout)
                    }
                    if (layout == SetupLayout.Wide) {
                        Row(
                            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            SetupStepRail(
                                items = railItems,
                                current = (shownPage - 1).coerceAtLeast(0),
                                modifier = Modifier.width(250.dp).fillMaxHeight(),
                            )
                            GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                                Column(Modifier.fillMaxSize()) {
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 36.dp, vertical = 32.dp),
                                        verticalArrangement = Arrangement.spacedBy(20.dp),
                                        content = body,
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (canGoBack) {
                                            AdminDialogButton(
                                                text = stringResource(Res.string.setup_back),
                                                onClick = { if (shownPage == page) goTo(page - 1) },
                                                kind = AdminButtonKind.Text,
                                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                            )
                                        }
                                        Spacer(Modifier.weight(1f))
                                        if (showPrimary) {
                                            AdminDialogButton(
                                                text = primaryLabel,
                                                onClick = { onContinue(shownPage) },
                                                enabled = continueEnabled,
                                                modifier = Modifier.widthIn(min = 160.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { if (shownPage == page) goTo(page - 1) }, enabled = canGoBack) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.setup_back))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SetupSegmentedProgress(railItems.size, (shownPage - 1).coerceAtLeast(0))
                                    Text(
                                        stringLabelFor(step, shownPage, railItems.size, stepLabel, currentStep),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = adminMutedColor(),
                                    )
                                }
                            }
                            val scroll = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                            if (layout == SetupLayout.Tablet) {
                                Box(scroll.padding(horizontal = 28.dp, vertical = 16.dp), contentAlignment = Alignment.TopCenter) {
                                    GlassCard(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                                        Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(20.dp), content = body)
                                    }
                                }
                            } else {
                                Column(
                                    scroll.padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    content = body,
                                )
                            }
                            if (showPrimary) {
                                Box(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    AdminDialogButton(
                                        text = primaryLabel,
                                        onClick = { onContinue(shownPage) },
                                        enabled = continueEnabled,
                                        modifier = if (layout == SetupLayout.Phone) Modifier.fillMaxWidth() else Modifier.widthIn(min = 200.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFirebaseTutorial) {
        com.eventmanager.app.ui.setup.FirebaseSetupAssistant(
            onDismiss = { showFirebaseTutorial = false },
            projectId = settingsManager.getFirebaseProjectId(),
        )
    }
}

/** The exiting page keeps its own label while the new one slides in. */
@Composable
private fun stringLabelFor(step: SetupStep, shownPage: Int, total: Int, currentLabel: String, currentStep: SetupStep): String =
    if (step == currentStep) currentLabel
    else stringResource(Res.string.setup_step_short, step.railLabel(), shownPage, total)
