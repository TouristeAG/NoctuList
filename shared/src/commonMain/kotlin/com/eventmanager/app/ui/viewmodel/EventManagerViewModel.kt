package com.eventmanager.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.cloakroom.CloakroomAssignCheck
import com.eventmanager.app.data.cloakroom.CloakroomTransitions
import com.eventmanager.app.data.cloakroom.CloakroomWriteParts
import com.eventmanager.app.data.cloakroom.checkCloakroomAssign
import com.eventmanager.app.data.drive.createGoogleUserApiAuth
import com.eventmanager.app.data.repository.EventManagerRepository
import com.eventmanager.app.data.sync.FactoryReset
import com.eventmanager.app.data.sync.InstitutionLogoStore
import com.eventmanager.app.data.sync.GoogleSheetsService
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.onboarding.DEFAULT_PREFILL_FIELDS
import com.eventmanager.app.onboarding.PrefillField
import com.eventmanager.app.onboarding.prefillFieldsFromSetting
import com.eventmanager.app.onboarding.prefillFieldsToSetting
import com.eventmanager.app.data.sync.BiometricAdminProfileLink
import com.eventmanager.app.data.sync.BiometricAdminProfileType
import com.eventmanager.app.data.sync.DeletionTracker
import com.eventmanager.app.data.sync.TwoWaySyncService
import com.eventmanager.app.data.sync.SyncManager
import com.eventmanager.app.data.sync.SyncResult
import com.eventmanager.app.data.sync.ValidationResult
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.data.sync.DifferentialSyncService
import com.eventmanager.app.data.sync.DifferentialSyncResult
import com.eventmanager.app.data.sync.VolunteerSyncResult
import com.eventmanager.app.data.sync.GuestSyncResult
import com.eventmanager.app.data.sync.JobSyncResult
import com.eventmanager.app.data.sync.JobTypeSyncResult
import com.eventmanager.app.data.sync.SalesSheetItemSyncResult
import com.eventmanager.app.data.sync.TransferSyncResult
import com.eventmanager.app.data.sync.VenueSyncResult
import com.eventmanager.app.data.sync.SyncErrorManager
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.data.utils.AccountBalanceService
import com.eventmanager.app.data.utils.AccountCreditService
import com.eventmanager.app.data.utils.PosCartLine
import com.eventmanager.app.data.utils.PosSaleResult
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseOrgBootstrap
import com.eventmanager.app.data.remote.FirebaseOrgViewMode
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.data.remote.PersistIdentityDedupe
import com.eventmanager.app.data.remote.VolunteerBenefitGuestMerge
import com.eventmanager.app.data.nfc.NfcUid
import com.eventmanager.app.data.security.crypto.SensitiveFieldCodec
import com.eventmanager.app.data.remote.FirebaseSyncStatus
import com.eventmanager.app.data.remote.FirestoreRealtimeCapability
import com.eventmanager.app.data.remote.InstitutionBackendAnnouncement
import com.eventmanager.app.data.remote.RemoteBackendFactory
import com.eventmanager.app.data.remote.SyncCoordinator
import com.eventmanager.app.data.remote.BackendMigrationService
import com.eventmanager.app.data.remote.SheetsMirrorExporter
import com.eventmanager.app.data.remote.FirebaseLedgerService
import com.eventmanager.app.data.remote.FirebaseLedgerResult
import com.eventmanager.app.data.remote.PendingRemoteWriteQueue
import com.eventmanager.app.data.remote.createFirestoreGateway
import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.downloadProfilePhotoBytes
import com.eventmanager.app.portal.DomainCheck
import com.eventmanager.app.portal.PortalGrantResult
import com.eventmanager.app.portal.PortalInviteList
import com.eventmanager.app.portal.PortalInvites
import com.eventmanager.app.portal.PortalHolder
import com.eventmanager.app.portal.PortalHolderKind
import com.eventmanager.app.portal.PortalMailTemplate
import com.eventmanager.app.portal.PortalQrMailer
import com.eventmanager.app.portal.PortalServerStatus
import com.eventmanager.app.portal.PortalAuthClient
import com.eventmanager.app.portal.PortalAuthResult
import com.eventmanager.app.portal.SignupFormState
import com.eventmanager.app.portal.TemporaryGroupAccessResult
import com.eventmanager.app.portal.TemporaryGuestPortalAccess
import com.eventmanager.app.portal.GuestReviewOutcome
import com.eventmanager.app.portal.VolunteerPortalHost
import com.eventmanager.app.portal.VolunteerPortalService
import com.eventmanager.app.portal.VolunteerSignupForm
import com.eventmanager.app.portal.WorkspaceDomainVerifier
import com.eventmanager.app.portal.guestAutoAccessApplies
import com.eventmanager.app.portal.guestQrMailRecipient
import com.eventmanager.app.data.remote.createFirebaseAuthService
import com.eventmanager.app.data.remote.GitLiveProfilePhotoStorageGateway
import com.eventmanager.app.data.remote.FirestoreApplyPolicy
import com.eventmanager.app.data.remote.PROFILE_PHOTO_CLEARED_SENTINEL
import com.eventmanager.app.data.remote.ProfilePhotoKind
import com.eventmanager.app.data.remote.ProfilePhotoStorageGateway
import com.eventmanager.app.data.remote.isStoredProfilePhotoRef
import com.eventmanager.app.data.remote.parseFirebaseStorageDownloadUrl
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.utils.effectiveBenefitFutureEntriesRemaining
import com.eventmanager.app.utils.ProfilePhotoCodec
import com.eventmanager.app.utils.ProfilePhotoImageCache
import com.eventmanager.app.data.utils.effectiveBenefitFutureEntryInvites
import com.eventmanager.app.data.utils.jobTypeSupportsTrackedFutureEntries
import com.eventmanager.app.data.utils.withInitialBenefitFutureEntries
import com.eventmanager.app.data.utils.withOrionMandateChangeApplied
import com.eventmanager.app.data.update.UpdateChecker
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.data.update.UpdateCheckResult
import com.eventmanager.app.data.update.UpdateDownloader
import com.eventmanager.app.data.update.DownloadState
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.data.security.LocalAdminAccessResult
import com.eventmanager.app.data.security.LocalAdminGrantResult
import com.eventmanager.app.data.security.LocalAdminTargetKind
import com.eventmanager.app.data.security.displayName
import com.eventmanager.app.data.security.firebaseRoleIsOrgAdmin
import com.eventmanager.app.data.security.guestEligibleForLocalAdminRights
import com.eventmanager.app.data.security.institutionHasLocalAdminInOrg
import com.eventmanager.app.data.security.isSuspiciousMissingAdminAfterSync
import com.eventmanager.app.data.security.memberRosterCount
import com.eventmanager.app.data.security.shouldOfferFirstAdminAfterSkippedStartupSync
import com.eventmanager.app.data.security.shouldOfferFirstAdminSetupAfterSync
import com.eventmanager.app.data.security.isAdminFlag
import com.eventmanager.app.data.security.isFirebaseStrictMultiOrg
import com.eventmanager.app.data.security.profileBelongsToAdminOrg
import com.eventmanager.app.data.security.volunteerEligibleForLocalAdminRights
import com.eventmanager.app.data.security.wouldRemoveLastLocalAdmin
import com.eventmanager.app.data.security.firebaseOrgId
import com.eventmanager.app.ui.components.PeopleCounterUiHint
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.shouldShowSyncError
import com.eventmanager.app.ui.screens.photobooth.PhotoBoothSessionHolder
import com.eventmanager.app.email.SiteMailOutcome
import com.eventmanager.app.email.SiteMailResult
import com.eventmanager.app.photobooth.PhotoBoothAutoDelete
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.share.FirebasePhotoBoothStorage
import com.eventmanager.app.photobooth.share.LinkMailTexts
import com.eventmanager.app.photobooth.share.PhotoBoothLinkMail
import com.eventmanager.app.photobooth.share.PhotoBoothShareReadiness
import com.eventmanager.app.photobooth.share.PhotoBoothSharer
import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.photobooth.share.ShareOutcome
import com.eventmanager.app.photobooth.share.ShareReadiness
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.isDesktop

fun getRankDisplayName(rank: VolunteerRank?): String {
    return when (rank) {
        VolunteerRank.SPECIAL -> RankNames.display(rank, "✨SPECIAL✨")
        else -> RankNames.customOrNull(rank) ?: rank?.name ?: "No Rank"
    }
}

class EventManagerViewModel(
    val repository: EventManagerRepository,
    private val googleSheetsService: GoogleSheetsService,
    private val platformContext: PlatformContext? = null,
    private val pendingRemoteWriteDao: com.eventmanager.app.data.dao.PendingRemoteWriteDao? = null,
) : ViewModel() {
    private val benefitConsumeMutex = Mutex()
    private val guestFormSweepMutex = Mutex()
    private companion object {
        const val VM_LOG_TAG = "EventManagerVM"
        const val PHOTO_REQUEST_BACKGROUND_POLL_MS = 20_000L
        const val VOLUNTEER_PORTAL_CHECK_MS = 30_000L
        private const val ONBOARDING_PURGE_RETRY_MS = 30_000L

        /** Quiet time after a change of the cards, the links or the volunteers before the cards are repaired. */
        private const val ONBOARDING_RECONCILE_DEBOUNCE_MS = 2_000L
        const val UPDATE_RECHECK_MS = 30 * 60_000L
        const val SHIFT_CREDIT_EVALUATION_MS = 15L * 60L * 1000L
        /** Reuse an open link only if it stays valid for at least this long. */
        const val PHOTO_REQUEST_REUSE_MARGIN_MS = 24L * 60 * 60 * 1000
    }
    
    // Deletion tracker for handling deletions properly
    private val deletionTracker = platformContext?.let { DeletionTracker(platformContext) }
    
    // New two-way sync service
    private val twoWaySyncService = platformContext?.let { 
        TwoWaySyncService(platformContext, repository, googleSheetsService) 
    }
    
    // Sync manager for clean interface
    private val syncManager = platformContext?.let { 
        SyncManager(platformContext, repository, googleSheetsService) 
    }

    private val settingsManagerCached = platformContext?.let { SettingsManager(it) }
        ?.also { RankNames.publish(it.getCustomRankNames()) }

    /** The PhotoBooth session lives here so a rotation or a recomposition of the booth never loses it. */
    private val photoBoothSessionHolderLazy = lazy {
        val cacheDir = platformContext?.let { PlatformFileManager(it).getCacheDirectory() }
            ?: File(System.getProperty("java.io.tmpdir"), "noctulist")
        PhotoBoothSessionHolder(cacheDir).also { holder ->
            // The expiry lives as long as the session, whether or not a booth screen is composed.
            viewModelScope.launch(Dispatchers.Default) { holder.runInactivityLoop() }
        }
    }
    val photoBoothSessionHolder: PhotoBoothSessionHolder by photoBoothSessionHolderLazy

    /** Signed in for sharing: the Firebase backend and a team account on this device. */
    private fun isPhotoBoothShareSignedIn(): Boolean =
        settingsManagerCached?.getBackendType() == BackendType.FIREBASE &&
            !com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserId().isNullOrBlank()

    private val photoBoothGateway: FirestoreGateway? by lazy {
        val ctx = platformContext ?: return@lazy null
        val settings = settingsManagerCached ?: return@lazy null
        createFirestoreGateway(ctx, settings)
    }

    private val photoBoothSharer: PhotoBoothSharer? by lazy {
        val gateway = photoBoothGateway ?: return@lazy null
        val settings = settingsManagerCached ?: return@lazy null
        PhotoBoothSharer(
            gateway = gateway,
            storage = FirebasePhotoBoothStorage(platformContext, settings),
            orgId = ::resolveActiveFirebaseOrgIdForWrites,
            isSignedIn = ::isPhotoBoothShareSignedIn,
            orgName = { settings.getEmailAssociationName().trim() },
            linkUrl = settings::photoBoothLinkUrl,
            linkLifetimeMs = { _photoBoothConfig.value.linkHours * 3_600_000L },
            asksUse = { _photoBoothConfig.value.useQuestion.enabled },
        )
    }

    /** The organisation's name as the booth writes it in the question about the use of the photos. */
    val photoBoothOrgName: String get() = settingsManagerCached?.getEmailAssociationName()?.trim().orEmpty()

    private val photoBoothShareReadiness: PhotoBoothShareReadiness? by lazy {
        val gateway = photoBoothGateway ?: return@lazy null
        val settings = settingsManagerCached ?: return@lazy null
        PhotoBoothShareReadiness(
            gateway = gateway,
            orgId = ::resolveActiveFirebaseOrgIdForWrites,
            isSignedIn = ::isPhotoBoothShareSignedIn,
            siteBase = settings::resolveGuestFormBaseUrl,
            readyVersion = { settings.getPhotoBoothShareReadyVersion(resolveActiveFirebaseOrgIdForWrites()) },
            saveReadyVersion = { settings.setPhotoBoothShareReadyVersion(resolveActiveFirebaseOrgIdForWrites(), it) },
        )
    }

    /**
     * True when sharing booth photos can work on this device at all: a platform and an organisation on Firebase.
     * Without Firebase the booth stays as in stage 1: no "get the photos" button and no staff sentence.
     */
    val canSharePhotoBoothPhotos: Boolean
        get() = platformContext != null && settingsManagerCached?.getBackendType() == BackendType.FIREBASE

    /** The admin storage of the active organisation, kept while the organisation stays the same. */
    private var photoBoothAdminStorageCached: Pair<String, com.eventmanager.app.photobooth.admin.PhotoBoothAdminStorage>? = null

    /** Organisation for the PhotoBooth admin page; blank without Firebase or without a platform. */
    private fun photoBoothAdminOrgId(): String {
        val settings = settingsManagerCached ?: return ""
        if (platformContext == null || settings.getBackendType() != BackendType.FIREBASE) return ""
        return resolveActiveFirebaseOrgIdForWrites()
    }

    /** The stored files of the booth's photos, for the admin page. Null without Firebase. */
    fun photoBoothAdminStorage(): com.eventmanager.app.photobooth.admin.PhotoBoothAdminStorage? {
        val org = photoBoothAdminOrgId().ifBlank { return null }
        photoBoothAdminStorageCached?.let { (cachedOrg, storage) -> if (cachedOrg == org) return storage }
        return com.eventmanager.app.photobooth.admin.FirebasePhotoBoothAdminStorage(platformContext, settingsManagerCached, org)
            .also { photoBoothAdminStorageCached = org to it }
    }

    private var photoBoothAdminRunnerCached: Pair<String, com.eventmanager.app.photobooth.admin.PhotoBoothAdminRunner>? = null

    /**
     * The runner of the admin page's deletions, closings and link creations: one per organisation, in this view
     * model's scope, so they run to their end and their results wait for the page to come back. Null without Firebase.
     */
    fun photoBoothAdminRunner(): com.eventmanager.app.photobooth.admin.PhotoBoothAdminRunner? {
        val org = photoBoothAdminOrgId().ifBlank { return null }
        photoBoothAdminRunnerCached?.let { (cachedOrg, runner) -> if (cachedOrg == org) return runner }
        val admin = photoBoothAdmin() ?: return null
        val readiness = photoBoothShareReadiness
        val storage = photoBoothAdminStorage()
        val context = platformContext
        // Saving on the device reads the full file as the large view does, through the admin storage.
        val downloads = if (storage != null && context != null) {
            com.eventmanager.app.photobooth.admin.PhotoBoothDownloadRunner(
                viewModelScope, storage::photoBytes, com.eventmanager.app.photobooth.admin.photoBoothPhotoSaver(context),
            )
        } else {
            null
        }
        return com.eventmanager.app.photobooth.admin.PhotoBoothAdminRunner(
            viewModelScope, admin::deletePhotos, admin::closeLink, admin::createLink,
            // A link is only made when its QR code leads to the download page.
            sitePublished = { readiness?.siteHasPage() },
            downloads = downloads,
        ).also { photoBoothAdminRunnerCached = org to it }
    }

    /**
     * The admin side of the booth's photos and links for the active organisation. Null without Firebase. A new link
     * names the bucket the admin storage has settled on (the one that holds the photos).
     */
    fun photoBoothAdmin(): com.eventmanager.app.photobooth.admin.PhotoBoothAdmin? {
        val org = photoBoothAdminOrgId().ifBlank { return null }
        val settings = settingsManagerCached ?: return null
        val gateway = photoBoothGateway ?: return null
        val storage = photoBoothAdminStorage() ?: return null
        return com.eventmanager.app.photobooth.admin.PhotoBoothAdmin(
            gateway = gateway,
            storage = storage,
            orgId = org,
            now = System::currentTimeMillis,
            newLinkId = NanoIdGenerator::generatePhotoBoothLinkId,
            linkUrl = { linkId -> settings.photoBoothLinkUrl(org, linkId) },
            orgName = { settings.getEmailAssociationName().trim() },
        )
    }

    /**
     * The checks of the admin page's "Mise en service" panel for the active organisation, or null without Firebase.
     * The storage probe reads a file name no photo has, and only for [isOrgAdmin]; otherwise that line is unknown.
     */
    fun photoBoothServiceCheck(isOrgAdmin: Boolean): com.eventmanager.app.photobooth.admin.PhotoBoothServiceCheck? {
        val org = photoBoothAdminOrgId().ifBlank { return null }
        val readiness = photoBoothShareReadiness ?: return null
        return com.eventmanager.app.photobooth.admin.PhotoBoothServiceCheck(
            site = readiness::siteHasPage,
            rules = readiness::rulesKnowLinks,
            storage = {
                val storage = photoBoothAdminStorage()?.takeIf { isOrgAdmin }
                storage?.state(com.eventmanager.app.photobooth.admin.PhotoBoothServiceCheck.probePath(org))
                    ?: com.eventmanager.app.photobooth.admin.StorageObjectState.FAILED
            },
            status = {
                // Throws when the status cannot be read, so the panel says "unknown" rather than "not installed".
                val gateway = photoRequestGateway()?.takeIf { it.isAvailable() && isPhotoBoothShareSignedIn() }
                    ?: throw IllegalStateException("not connected")
                val doc = gateway.getDocumentFromServer(org, PortalServerStatus.COLLECTION, PortalServerStatus.DOC)
                doc?.let(PortalServerStatus::fromMap).also {
                    _photoBoothServer.value = com.eventmanager.app.photobooth.PhotoBoothServerState.from(it)
                }
            },
            now = System::currentTimeMillis,
        )
    }

    /**
     * Whether booth sharing is in service for the active organisation. Logs nothing. A device that is not signed
     * in is answered at once, without starting Firebase.
     */
    suspend fun checkPhotoBoothShareReadiness(): ShareReadiness = withContext(Dispatchers.IO) {
        // Off the main thread: the check may create the gateway, read settings and wait for the network.
        if (!isPhotoBoothShareSignedIn() || resolveActiveFirebaseOrgIdForWrites().isBlank()) return@withContext ShareReadiness.NOT_SIGNED_IN
        photoBoothShareReadiness?.check() ?: ShareReadiness.UNKNOWN
    }

    /**
     * Sends the selection of the booth's session [epoch] and creates its link. The outcome goes straight to the
     * booth's screen: the link is never kept here. A refusal forgets that sharing was confirmed ready, so the next
     * check probes the rules again; a Storage refusal also makes that check answer "not in service" for ten minutes.
     */
    suspend fun sharePhotoBoothSelection(epoch: Int, onProgress: (Int, Int) -> Unit): ShareOutcome {
        if (!isPhotoBoothShareSignedIn()) return ShareOutcome.Failed(ShareFailure.NOT_SIGNED_IN)
        val sharer = photoBoothSharer ?: return ShareOutcome.Failed(ShareFailure.NOT_SIGNED_IN)
        val settings = settingsManagerCached ?: return ShareOutcome.Failed(ShareFailure.NOT_SIGNED_IN)
        // Without the site's address a link could not be opened: nothing is sent.
        if (settings.resolveGuestFormBaseUrl().isBlank()) return ShareOutcome.Failed(ShareFailure.DENIED)
        val outcome = sharer.share(photoBoothSessionHolder.session, epoch, onProgress)
        if (outcome is ShareOutcome.Failed && outcome.reason == ShareFailure.DENIED) {
            val org = resolveActiveFirebaseOrgIdForWrites()
            if (org.isNotBlank()) settings.setPhotoBoothShareReadyVersion(org, 0)
            // The next groups are told before they shoot, for a while, instead of at the QR code.
            if (outcome.storageRefused) photoBoothShareReadiness?.noteStorageRefused()
        }
        return outcome
    }

    /**
     * The booth's "send the link by e-mail", or null without a platform. [texts] builds the message in the app's
     * language. The address a group types goes to the site's mail outbox and nowhere else.
     */
    fun photoBoothLinkMail(texts: (url: String, expiresAtMillis: Long) -> LinkMailTexts): PhotoBoothLinkMail? {
        if (!canSharePhotoBoothPhotos) return null
        return PhotoBoothLinkMail(
            serverHasRun = { readPhotoBoothServer().mailAvailable },
            send = { to, mimeFor ->
                val target = siteMailTarget(requirePortal = false)
                if (target == null) {
                    SiteMailOutcome(SiteMailResult.Unavailable)
                } else {
                    target.outbox.send(to, mimeFor(target.fromName), target.fromName)
                }
            },
            texts = texts,
            // The view model outlives the booth's screens: a send in flight is never cut off by one of them.
            scope = viewModelScope,
        )
    }

    private val profilePhotoStorage: ProfilePhotoStorageGateway =
        GitLiveProfilePhotoStorageGateway(platformContext, settingsManagerCached)

    /** Routes Sheets vs Firebase intents. Null when no platform context. */
    private val syncCoordinator: SyncCoordinator? = if (
        platformContext != null && twoWaySyncService != null && syncManager != null
    ) {
        RemoteBackendFactory.createSyncCoordinator(
            platformContext = platformContext,
            repository = repository,
            googleSheetsService = googleSheetsService,
            twoWaySyncService = twoWaySyncService,
            syncManager = syncManager,
            deletionTracker = deletionTracker,
            onVolunteerGuestListRecalc = { recalcAndUploadVolunteerGuestList() },
            onBackgroundDifferentialSync = {
                withContext(Dispatchers.IO) {
                    syncManager.performDifferentialSync()
                }
            },
            onTemporaryGuestsRefresh = {
                if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) {
                    refreshTemporaryGuestsFromSheets()
                }
            },
            pendingRemoteWriteDao = pendingRemoteWriteDao,
            onFirebaseRemoteRepositoryChanged = {
                scheduleCoalescedRemoteRepositoryRefresh()
            },
            onFirebaseSyncStatusChanged = {
                viewModelScope.launch { refreshFirebaseSyncStatus() }
            },
        )
    } else null

    /** Cached so [cancelBackendMigration] hits the in-flight migration instance. */
    @Volatile
    private var cachedMigrationService: BackendMigrationService? = null

    val pendingBackendFollow = syncCoordinator?.pendingBackendFollow
    val crudSoftLocked = syncCoordinator?.crudSoftLocked

    private fun isCrudSoftLocked(): Boolean = syncCoordinator?.crudSoftLocked?.value == true

    private fun rejectIfCrudSoftLocked(action: String): Boolean {
        if (!isCrudSoftLocked()) return false
        _syncError.value =
            "Institution backend migration pending — open Admin to reconnect before $action."
        return true
    }

    fun clearPendingBackendFollow(migrationId: String) {
        syncCoordinator?.clearPendingFollowAfterSuccess(migrationId)
    }

    suspend fun followPendingBackendMigration(
        announcement: InstitutionBackendAnnouncement,
        orgId: String?,
        spreadsheetId: String?,
    ): SyncResult {
        val service = backendMigrationServiceOrNull()
            ?: return SyncResult.Error("Migration service unavailable")
        syncCoordinator?.stopBackgroundRemoteSync()
        val result = service.followMigration(
            announcement = announcement,
            spreadsheetIdOverride = spreadsheetId,
            orgIdOverride = orgId,
        )
        if (result is SyncResult.Success) {
            syncCoordinator?.clearPendingFollowAfterSuccess(announcement.migrationId)
            syncCoordinator?.stopBackgroundRemoteSync()
            syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
            withContext(Dispatchers.Main) { refreshAllData() }
        }
        return result
    }

    fun getFirebaseConfiguredOrgs(): List<com.eventmanager.app.data.remote.FirebaseConfiguredOrg> =
        settingsManagerCached?.getFirebaseConfiguredOrgs().orEmpty()

    fun getActiveFirebaseOrgId(): String {
        val settings = settingsManagerCached ?: return ""
        return if (settings.getFirebaseOrgViewMode() == com.eventmanager.app.data.remote.FirebaseOrgViewMode.ALL) {
            com.eventmanager.app.data.remote.FIREBASE_ORG_ALL_SENTINEL
        } else {
            settings.getFirebaseOrgId()
        }
    }

    fun getFirebaseOrgViewMode(): com.eventmanager.app.data.remote.FirebaseOrgViewMode =
        settingsManagerCached?.getFirebaseOrgViewMode()
            ?: com.eventmanager.app.data.remote.FirebaseOrgViewMode.SINGLE

    fun isFirebaseAllOrgsMode(): Boolean =
        getFirebaseOrgViewMode() == com.eventmanager.app.data.remote.FirebaseOrgViewMode.ALL

    fun getFirebaseLastSingleOrgId(): String =
        settingsManagerCached?.getFirebaseLastSingleOrgId()?.trim().orEmpty()

    private val _adminPanelActive = MutableStateFlow(false)

    // Declared before every init block: publishEnabledSpaces() can run during construction.
    private val _onboardingService = MutableStateFlow<com.eventmanager.app.onboarding.OnboardingService?>(null)

    /** The live Intégration board while the admin area is open and the space is on, else null. */
    val onboardingService: StateFlow<com.eventmanager.app.onboarding.OnboardingService?> = _onboardingService.asStateFlow()

    /**
     * What « Créer à la main » left for the board: the access result to show once, and the cards saved without
     * their mark. Held here so closing the fiche loses nothing; cleared on organisation switch, logout and when
     * the admin area is left. Never logged.
     */
    private val onboardingCardOutcomes = com.eventmanager.app.onboarding.CardCreationOutcomes()

    // Declared before every init block too: the portal service may start during construction.
    private val _signupForms = MutableStateFlow<List<com.eventmanager.app.portal.SignupFormView>>(emptyList())

    /** Every registration link of the organisation, as the portal service reads them; empty while it is off. */
    val signupForms: StateFlow<List<com.eventmanager.app.portal.SignupFormView>> = _signupForms.asStateFlow()

    private val _signupFormsLoaded = MutableStateFlow(false)

    /** True once the portal service of the organisation shown read the links. */
    val signupFormsLoaded: StateFlow<Boolean> = _signupFormsLoaded.asStateFlow()

    private var signupFormsJob: kotlinx.coroutines.Job? = null

    private val _signupReviewReadiness = MutableStateFlow<com.eventmanager.app.portal.ReviewReadiness?>(null)

    /**
     * Whether a link made here may ask for validation, for the organisation of the portal service. Null until checked;
     * checked when the admin area opens, when a link window opens, and on demand. Back to null on an organisation
     * switch and when the admin area is left.
     */
    val signupReviewReadiness: StateFlow<com.eventmanager.app.portal.ReviewReadiness?> = _signupReviewReadiness.asStateFlow()

    /** Bumped whenever [signupReviewReadiness] is reset: a check that started before is not published. */
    private val signupReviewGeneration = java.util.concurrent.atomic.AtomicInteger(0)
    private var signupReviewJob: kotlinx.coroutines.Job? = null

    private val _signupReviewChecking = MutableStateFlow(false)

    /** True while [refreshSignupReviewReadiness] runs: the send window shows progress in its button. */
    val signupReviewChecking: StateFlow<Boolean> = _signupReviewChecking.asStateFlow()

    /** Bumped by every check started or reset: only the latest check clears [signupReviewChecking]. */
    private var signupReviewCheckRun = 0

    private val _onboardingUnseenCount = MutableStateFlow(0)

    /** People nobody opened yet, shown as the tab badge. 0 while the service is off. */
    val onboardingUnseenCount: StateFlow<Int> = _onboardingUnseenCount.asStateFlow()

    private var onboardingServiceOrg: String = ""
    private var onboardingServiceJobs: List<kotlinx.coroutines.Job> = emptyList()

    private val _onboardingChecking = MutableStateFlow(false)

    /** True while this device reads the linked form. */
    val onboardingChecking: StateFlow<Boolean> = _onboardingChecking.asStateFlow()

    private val _onboardingCheckAbility = MutableStateFlow(com.eventmanager.app.onboarding.CheckAbility.NO_SOURCE)

    /** What this device can do with the linked form; NO_SOURCE while the board service is off. */
    val onboardingCheckAbility: StateFlow<com.eventmanager.app.onboarding.CheckAbility> = _onboardingCheckAbility.asStateFlow()

    /** One check at a time on this device: tried, never queued. */
    private val onboardingCheckMutex = Mutex()
    private var onboardingChecker: com.eventmanager.app.onboarding.OnboardingChecker? = null
    private var onboardingCheckJob: kotlinx.coroutines.Job? = null

    /**
     * Source key of the form a read on this device answered `NO_CONSENT` for, "" when none. Kept in memory only: the
     * next opening of the admin area tries again, quietly. Cleared once consent is given.
     */
    private val onboardingConsentRefusedFor = MutableStateFlow("")

    private val _onboardingLocalCheckProblem = MutableStateFlow<com.eventmanager.app.onboarding.LocalCheckProblem?>(null)

    /**
     * The last check on this device failed for a reason of its own (no network, Google busy, writes refused here):
     * shown on this device under the shared state, never stored. Null when there is none.
     */
    val onboardingLocalCheckProblem: StateFlow<com.eventmanager.app.onboarding.LocalCheckProblem?> =
        _onboardingLocalCheckProblem.asStateFlow()

    private val onboardingGoogleAuth by lazy { createGoogleUserApiAuth(platformContext) }

    /** The Workspace account creation's own Google credential, apart from [onboardingGoogleAuth]. */
    private val workspaceGoogleAuth by lazy { com.eventmanager.app.data.drive.createWorkspaceGoogleAuth(platformContext) }

    /**
     * The simulated Workspace of this computer while its « Workspace fictif » switch is on
     * ([com.eventmanager.app.onboarding.workspace.workspaceSimulationWanted]), null everywhere else. When it is there,
     * every Workspace call, consent and welcome mail of the Intégration goes to it instead of Google; nothing else of
     * the app changes. Built at the first use after the switch went on, dropped when it goes off
     * ([setWorkspaceSimulationEnabled]).
     */
    @Volatile
    private var workspaceSimulationHeld: com.eventmanager.app.onboarding.workspace.WorkspaceSimulation? = null

    private val workspaceSimulation: com.eventmanager.app.onboarding.workspace.WorkspaceSimulation?
        get() {
            if (!_workspaceSimulationOn.value) return null
            workspaceSimulationHeld?.let { return it }
            return synchronized(this) {
                workspaceSimulationHeld ?: com.eventmanager.app.onboarding.workspace.createWorkspaceSimulation { line ->
                    AppLogger.d("WorkspaceSimulation", line)
                }?.also {
                    workspaceSimulationHeld = it
                    AppLogger.i("WorkspaceSimulation", "simulated Workspace on")
                }
            }
        }

    private val _workspaceSimulationOn = MutableStateFlow(
        com.eventmanager.app.onboarding.workspace.workspaceSimulationWanted(
            isDesktop = platformContext?.isDesktop == true,
            switchOn = settingsManagerCached?.isWorkspaceSimulationEnabled() == true,
        ),
    )

    /** The « Workspace fictif » switch of this computer (Développeur & Débogage). */
    val workspaceSimulationOn: StateFlow<Boolean> = _workspaceSimulationOn.asStateFlow()

    /**
     * Turns « Workspace fictif » on or off on this computer, at once and with nothing half done: the simulation and
     * every Workspace result held here are dropped, the board service starts again with the new value (as for another
     * organisation), and the default groups and unit are read again from where they live now (the simulation's own
     * file, or the organisation's settings, which the simulation never changed). Main thread, from the switch.
     */
    fun setWorkspaceSimulationEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        val wanted = com.eventmanager.app.onboarding.workspace.workspaceSimulationWanted(platformContext?.isDesktop == true, enabled)
        settings.setWorkspaceSimulationEnabled(wanted)
        if (_workspaceSimulationOn.value == wanted) return
        _workspaceSimulationOn.value = wanted
        synchronized(this) { workspaceSimulationHeld = null }
        AppLogger.i("WorkspaceSimulation", if (wanted) "switch on" else "switch off")
        dropWorkspaceResults()
        stopOnboardingService()
        ensureOnboardingService()
        _onboardingWorkspaceGroups.value = workspaceDefaultGroupsNow()
        _onboardingWorkspaceOrgUnit.value = workspaceDefaultOrgUnitNow()
    }

    /** « Remettre à zéro »: the simulated Workspace forgets the accounts and choices made here (its state file). */
    fun resetWorkspaceSimulation() {
        val simulation = workspaceSimulation ?: return
        dropWorkspaceResults()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { simulation.reset() } }
            _onboardingWorkspaceGroups.value = workspaceDefaultGroupsNow()
            _onboardingWorkspaceOrgUnit.value = workspaceDefaultOrgUnitNow()
        }
    }

    /** Where the simulated Workspace's scenario is read from on this computer (the file may not exist). */
    fun workspaceSimulationScenarioPath(): String? = com.eventmanager.app.onboarding.workspace.workspaceSimulationScenarioPath()

    private val _settingsPageRequest = MutableStateFlow<com.eventmanager.app.ui.components.settings.nav.SettingsPageId?>(null)

    /** A settings page another screen asked to open; the settings screen opens it, then consumes it. */
    val settingsPageRequest: StateFlow<com.eventmanager.app.ui.components.settings.nav.SettingsPageId?> = _settingsPageRequest.asStateFlow()

    fun requestSettingsPage(page: com.eventmanager.app.ui.components.settings.nav.SettingsPageId) {
        _settingsPageRequest.value = page
    }

    fun consumeSettingsPageRequest() {
        _settingsPageRequest.value = null
    }

    private val _onboardingRulesOutdated = MutableStateFlow(false)

    /**
     * True when the probe found that the published Firestore rules are older than the Intégration
     * rules for the organisation of the admin area: the board stays closed until the page is reopened.
     */
    val onboardingRulesOutdated: StateFlow<Boolean> = _onboardingRulesOutdated.asStateFlow()

    /** Organisation the probe found with outdated rules during this opening of the page, or "". */
    private var onboardingRulesOutdatedOrg: String = ""
    private var onboardingRulesProbeJob: kotlinx.coroutines.Job? = null
    private var onboardingRulesProbeOrg: String = ""

    /** From an org switch in the admin area until the admin authenticated for it, cancelled, it failed, or Welcome. */
    @Volatile
    private var adminOrgSwitch = com.eventmanager.app.onboarding.AdminOrgSwitchState()

    fun setAdminPanelActive(active: Boolean) {
        _adminPanelActive.value = active
        if (active) {
            adminAreaOnScreen = true
        } else {
            clearAdminAuthSession()
        }
        ensureOnboardingService()
        if (active) refreshSignupReviewReadinessIfUsed()
    }

    /**
     * False from the moment the device is back on the welcome screen (logout, idle timeout) until an admin
     * authenticates or the admin area composes again. The panel flag is not turned off there, so the
     * Intégration board, which holds personal data reserved to admins, checks this one too.
     */
    @Volatile
    private var adminAreaOnScreen: Boolean = false

    /** The welcome screen is shown: forget the admin's name and stop the Intégration board. */
    fun onAdminAreaLeft() {
        adminAreaOnScreen = false
        adminSessionName = ""
        // A switch still waiting for its admin is abandoned: the next admin login starts from a clean state.
        adminOrgSwitch = adminOrgSwitch.cleared()
        stopOnboardingService()
        resetSignupReviewReadiness()
        onboardingCardOutcomes.clear()
    }

    private val _adminAuthenticatedOrgId = MutableStateFlow<String?>(null)
    val adminAuthenticatedOrgId: StateFlow<String?> = _adminAuthenticatedOrgId.asStateFlow()

    fun shouldScopeAdminByOrg(): Boolean =
        getActiveBackendType() == BackendType.FIREBASE

    fun isFirebaseStrictMultiOrgMode(): Boolean =
        shouldScopeAdminByOrg() && isFirebaseStrictMultiOrg(getFirebaseConfiguredOrgs().size)

    fun resolveAdminAuthTargetOrgId(): String {
        val active = getActiveFirebaseOrgId().trim()
        if (active.isNotBlank() && !com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(active)) {
            return active
        }
        return getFirebaseLastSingleOrgId()
    }

    /**
     * [adminName] is the display name of the person who just authenticated (shown as "par …" on the
     * Intégration follow-up marks). Never an e-mail, a uid or a card id; "" when no name is known.
     */
    fun onAdminAuthSuccess(adminName: String = "") {
        _adminAuthenticatedOrgId.value = resolveAdminAuthTargetOrgId().trim().takeIf { it.isNotBlank() }
        adminOrgSwitch = adminOrgSwitch.cleared()
        adminSessionName = adminName
        adminAreaOnScreen = true
        ensureOnboardingService()
        refreshSignupReviewReadinessIfUsed()
    }

    fun clearAdminAuthSession() {
        _adminAuthenticatedOrgId.value = null
        adminOrgSwitch = adminOrgSwitch.cleared()
        adminSessionName = ""
    }

    /** Name of the admin of the current session, read by the board service at each write. */
    @Volatile
    private var adminSessionName: String = ""

    /** The same state keeps the Intégration board closed and decides where Back goes from the auth screen. */
    fun isAdminOrgReauthPending(): Boolean = adminOrgSwitch.pending

    fun switchFirebaseOrgFromAdmin(orgId: String, onRequireReauth: () -> Unit) {
        val trimmed = orgId.trim()
        if (!_adminPanelActive.value || !shouldScopeAdminByOrg()) {
            switchFirebaseOrgAsync(trimmed)
            return
        }
        val authOrg = _adminAuthenticatedOrgId.value?.trim().orEmpty()
        if (authOrg.isNotBlank() && authOrg == trimmed) {
            switchFirebaseOrgAsync(trimmed)
            return
        }
        // The Intégration board holds the organisation's sign-ups: it waits for the admin of the new org.
        adminOrgSwitch = com.eventmanager.app.onboarding.AdminOrgSwitchState.started(authOrg)
        ensureOnboardingService()
        viewModelScope.launch {
            val result = switchFirebaseOrg(trimmed)
            if (result is SyncResult.Error) {
                adminOrgSwitch = adminOrgSwitch.cleared()
                ensureOnboardingService()
                showSyncErrorIfNotSuppressed(result.message)
                return@launch
            }
            onRequireReauth()
        }
    }

    /**
     * Abandons a pending org switch. [onDone] gets true when the admin area of the organisation the admin had
     * authenticated for is restored, false when there was none: the caller then goes back to Welcome.
     */
    fun cancelAdminOrgSwitchReauth(onDone: (backToAdminArea: Boolean) -> Unit = {}) {
        val switch = adminOrgSwitch
        when (switch.cancel()) {
            com.eventmanager.app.onboarding.AdminOrgSwitchCancel.IGNORE -> return
            com.eventmanager.app.onboarding.AdminOrgSwitchCancel.LEAVE_AREA -> {
                // The active organisation is already the new one: leave the admin area first, so the board
                // never starts there before anyone authenticated for it.
                onAdminAreaLeft()
                onDone(false)
            }
            com.eventmanager.app.onboarding.AdminOrgSwitchCancel.RESTORE -> {
                // Still pending until the previous organisation is back.
                adminOrgSwitch = switch.restoring()
                viewModelScope.launch {
                    val result = switchFirebaseOrg(switch.orgToRestore)
                    if (result is SyncResult.Error) {
                        // Still on the new organisation: the admin area is not reopened there.
                        onAdminAreaLeft()
                        onDone(false)
                        return@launch
                    }
                    // Back on the organisation the admin authenticated for.
                    adminOrgSwitch = adminOrgSwitch.cleared()
                    ensureOnboardingService()
                    onDone(true)
                }
            }
        }
    }

    private fun resolveActiveFirebaseOrgIdForWrites(): String {
        val settings = settingsManagerCached ?: return ""
        val active = settings.getFirebaseOrgId().trim()
        if (active.isNotBlank() && !com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(active)) {
            return active
        }
        return settings.getFirebaseLastSingleOrgId().trim()
    }

    private fun tagGuestWithActiveOrg(guest: Guest): Guest {
        if (guest.firebaseOrgId.isNotBlank()) return guest
        val orgId = resolveActiveFirebaseOrgIdForWrites()
        return if (orgId.isNotBlank()) guest.copy(firebaseOrgId = orgId) else guest
    }

    private fun tagVolunteerWithActiveOrg(volunteer: Volunteer): Volunteer {
        if (volunteer.firebaseOrgId.isNotBlank()) return volunteer
        val orgId = resolveActiveFirebaseOrgIdForWrites()
        return if (orgId.isNotBlank()) volunteer.copy(firebaseOrgId = orgId) else volunteer
    }

    private fun resolveHolderOrgId(holderType: AccountHolderType, holderId: String): String {
        val fromHolder = when (holderType) {
            AccountHolderType.VOLUNTEER -> _volunteers.value.find { it.id == holderId }?.firebaseOrgId
            AccountHolderType.GUEST -> _guests.value.find { it.nanoId == holderId }?.firebaseOrgId
        }?.trim().orEmpty()
        return fromHolder.ifBlank { resolveActiveFirebaseOrgIdForWrites() }
    }

    private fun tagEntityOrgId(existing: String): String {
        if (existing.isNotBlank()) return existing
        return resolveActiveFirebaseOrgIdForWrites()
    }

    private fun <T> filterForVisibleOrg(items: List<T>, orgIdOf: (T) -> String): List<T> {
        val settings = settingsManagerCached ?: return items
        if (settings.getBackendType() != BackendType.FIREBASE) return items
        val configured = settings.getFirebaseConfiguredOrgs()
            .map { it.orgId.trim() }
            .filter { it.isNotBlank() }
            .toSet()
        val allMode = settings.getFirebaseOrgViewMode() == FirebaseOrgViewMode.ALL
        val active = settings.getFirebaseOrgId().trim()
        return MultiOrgMerge.filterForVisibleOrg(items, orgIdOf, allMode, active, configured)
    }

    fun enterAllOrgsModeAsync() {
        viewModelScope.launch {
            val result = enterAllOrgsMode()
            if (result is SyncResult.Error) {
                showSyncErrorIfNotSuppressed(result.message)
            }
        }
    }

    fun enterSingleOrgModeAsync(orgId: String, purgeOtherOrgs: Boolean = false) {
        viewModelScope.launch {
            val result = enterSingleOrgMode(orgId, purgeOtherOrgs)
            if (result is SyncResult.Error) {
                showSyncErrorIfNotSuppressed(result.message)
            }
        }
    }

    suspend fun enterAllOrgsMode(): SyncResult {
        val settings = settingsManagerCached
            ?: return SyncResult.Error("Settings unavailable")
        if (_adminPanelActive.value) {
            return SyncResult.Error("All organizations mode is not available in admin")
        }
        if (settings.getBackendType() != BackendType.FIREBASE) {
            return SyncResult.Error("Firebase mode required")
        }
        val configured = settings.getFirebaseConfiguredOrgs()
        if (configured.size < 2) {
            return SyncResult.Error("At least two configured orgs required")
        }
        if (settings.getFirebaseOrgViewMode() == com.eventmanager.app.data.remote.FirebaseOrgViewMode.ALL) {
            return SyncResult.Success("Already viewing all organizations")
        }
        if (_firebaseOrgSwitching.value) {
            return SyncResult.Error("Org switch already in progress")
        }
        _firebaseOrgSwitching.value = true
        return try {
            val currentOrg = settings.getFirebaseOrgId().trim()
            if (currentOrg.isNotBlank() && !com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(currentOrg)) {
                settings.setFirebaseLastSingleOrgId(currentOrg)
            }
            restoreFirebaseSessionIfNeeded()
            configured.forEach { org ->
                runCatching { syncCoordinator?.ensureFirebaseOrgReady(org.orgId) }
            }
            syncCoordinator?.stopBackgroundRemoteSync()
            settings.setFirebaseOrgViewMode(com.eventmanager.app.data.remote.FirebaseOrgViewMode.ALL)
            settings.setFirebaseOrgId(com.eventmanager.app.data.remote.FIREBASE_ORG_ALL_SENTINEL)
            val backfillOrg = settings.getFirebaseLastSingleOrgId().ifBlank { currentOrg }
            if (backfillOrg.isNotBlank()) {
                repository.backfillEmptyOrgIds(backfillOrg)
            }
            withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
            val needsRemoteHydrate = !hasLocalDataForVisibleOrg()
            val syncResult = if (needsRemoteHydrate) {
                syncCoordinator?.pullAllConfiguredFirebaseOrgs()
                    ?: SyncResult.Error("Sync coordinator unavailable")
            } else {
                SyncResult.Success("Viewing all organizations")
            }
            if (syncResult is SyncResult.Error) {
                settings.setFirebaseOrgViewMode(com.eventmanager.app.data.remote.FirebaseOrgViewMode.SINGLE)
                if (currentOrg.isNotBlank() && !com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(currentOrg)) {
                    settings.setFirebaseOrgId(currentOrg)
                } else {
                    val fallback = settings.getFirebaseLastSingleOrgId().ifBlank { configured.first().orgId }
                    settings.setFirebaseOrgId(fallback)
                }
                withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
                return syncResult
            }
            if (needsRemoteHydrate) {
                withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
            }
            syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
            refreshFirebaseSyncStatus()
            syncResult
        } catch (e: Exception) {
            SyncResult.Error(e.message ?: "Failed to enter all-orgs mode")
        } finally {
            _firebaseOrgSwitching.value = false
        }
    }

    suspend fun enterSingleOrgMode(orgId: String, purgeOtherOrgs: Boolean = false): SyncResult {
        val settings = settingsManagerCached
            ?: return SyncResult.Error("Settings unavailable")
        if (settings.getBackendType() != BackendType.FIREBASE) {
            return SyncResult.Error("Firebase mode required")
        }
        val trimmed = orgId.trim()
        if (trimmed.isBlank()) return SyncResult.Error("Org ID required")
        if (settings.getFirebaseConfiguredOrgs().none { it.orgId == trimmed }) {
            return SyncResult.Error("Org not configured")
        }
        if (_firebaseOrgSwitching.value) {
            return SyncResult.Error("Org switch already in progress")
        }
        _firebaseOrgSwitching.value = true
        val previousOrg = settings.getFirebaseOrgId().trim()
        val leavingAllMode = settings.getFirebaseOrgViewMode() == FirebaseOrgViewMode.ALL ||
            com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(previousOrg)
        return try {
            restoreFirebaseSessionIfNeeded()
            syncCoordinator?.ensureFirebaseOrgReady(trimmed)
                ?: return SyncResult.Error("Sync coordinator unavailable")
            syncCoordinator?.stopBackgroundRemoteSync()
            if (leavingAllMode) {
                settings.getFirebaseConfiguredOrgs().map { it.orgId }.forEach { orgId ->
                    syncCoordinator?.flushFirebasePendingWritesForOrg(orgId)
                }
            } else if (previousOrg.isNotBlank()) {
                syncCoordinator?.flushFirebasePendingWritesForOrg(previousOrg)
            }
            settings.setFirebaseOrgViewMode(FirebaseOrgViewMode.SINGLE)
            settings.setFirebaseOrgId(trimmed)
            settings.setFirebaseLastSingleOrgId(trimmed)
            // Another organisation: nothing of the previous one's Workspace session stays on this device.
            if (previousOrg != trimmed) forgetWorkspaceSession()
            if (purgeOtherOrgs) {
                repository.deleteAllDataNotInOrgs(listOf(trimmed))
            }
            withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
            val needsRemoteHydrate = !hasLocalDataForVisibleOrg()
            val syncResult = if (needsRemoteHydrate) {
                syncCoordinator?.performStartupSync()
                    ?: SyncResult.Error("Sync coordinator unavailable")
            } else {
                SyncResult.Success("Switched organization")
            }
            if (syncResult is SyncResult.Error) {
                if (leavingAllMode) {
                    settings.setFirebaseOrgViewMode(FirebaseOrgViewMode.ALL)
                    settings.setFirebaseOrgId(
                        previousOrg.ifBlank { com.eventmanager.app.data.remote.FIREBASE_ORG_ALL_SENTINEL },
                    )
                } else if (previousOrg.isNotBlank() &&
                    !com.eventmanager.app.data.remote.isFirebaseOrgAllSentinel(previousOrg)
                ) {
                    settings.setFirebaseOrgId(previousOrg)
                    settings.setFirebaseLastSingleOrgId(previousOrg)
                }
                syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
                withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
                refreshFirebaseSyncStatus()
                return syncResult
            }
            if (needsRemoteHydrate) {
                withContext(Dispatchers.Main) { refreshAllData(dbSettleDelayMs = 0) }
            }
            syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
            refreshFirebaseSyncStatus()
            syncResult
        } catch (e: Exception) {
            runCatching { syncCoordinator?.startBackgroundRemoteSync(viewModelScope) }
            SyncResult.Error(e.message ?: "Failed to enter single-org mode")
        } finally {
            _firebaseOrgSwitching.value = false
        }
    }

    fun orgColorArgb(orgId: String): Long =
        settingsManagerCached?.getFirebaseOrgColorArgb(orgId)
            ?: com.eventmanager.app.data.remote.FirebaseConfiguredOrgCodec.defaultColorForIndex(0)

    fun balanceForHolder(
        holderType: AccountHolderType,
        holderId: String,
        orgId: String,
    ): Double {
        val transfers = if (isFirebaseAllOrgsMode() && orgId.isNotBlank()) {
            _accountTransfers.value.filter { it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId }
        } else {
            _accountTransfers.value
        }
        return AccountBalanceService.computeBalance(holderType, holderId, transfers)
    }

    fun updateFirebaseConfiguredOrgsLocal(orgs: List<com.eventmanager.app.data.remote.FirebaseConfiguredOrg>) {
        settingsManagerCached?.setFirebaseConfiguredOrgs(orgs)
    }

    /**
     * Renames an org for display only: the Firestore ID (`orgs/{orgId}`) never changes, since the
     * org's data and every device's listener live under it. A shared org's new name is pushed with
     * the org list so every device of the org shows it. Org admins only; returns false otherwise.
     */
    suspend fun renameFirebaseOrg(orgId: String, newName: String): Boolean {
        val settings = settingsManagerCached ?: return false
        if (settings.getBackendType() != BackendType.FIREBASE) return false
        if (!com.eventmanager.app.data.remote.FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)) {
            return false
        }
        val shared = settings.renameFirebaseConfiguredOrg(orgId, newName)
        if (shared) {
            viewModelScope.launch {
                try {
                    syncCoordinator?.replicateFirebaseConfiguredOrgs()
                } catch (e: Exception) {
                    showSyncErrorIfNotSuppressed("Could not share the new organization name: ${e.message}")
                }
            }
        }
        return true
    }

    /**
     * "On every device of the org": creates [newOrgId] when new, pushes the shared org list, then
     * publishes an invitation (with the admin's [message]) into [sourceOrgId] so each of its
     * devices can join [newOrgId] from a popup.
     */
    suspend fun shareFirebaseOrgWithOrg(
        newOrgId: String,
        sourceOrgId: String,
        message: String,
    ): com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.ShareResult {
        val settings = settingsManagerCached
            ?: return com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.ShareResult.Failed("NOT_READY")
        if (settings.getBackendType() != BackendType.FIREBASE || !FirebaseOrgBootstrap.isValidOrgId(newOrgId)) {
            return com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.ShareResult.Failed("NOT_READY")
        }
        return try {
            val auth = createFirebaseAuthService(platformContext)
            auth.restoreSession()
            syncCoordinator?.provisionFirebaseOrg(newOrgId.trim())
            syncCoordinator?.replicateFirebaseConfiguredOrgs(sourceOrgId)
            val result = com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.prepareInvitation(
                gateway = createFirestoreGateway(platformContext, settings),
                settings = settings,
                sourceOrgId = sourceOrgId,
                targetOrgId = newOrgId,
                message = message,
                sentBy = auth.currentUserEmail() ?: settings.getFirebaseAuthEmail(),
            )
            if (result is com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.ShareResult.Sent) {
                syncCoordinator?.afterInstitutionSettingsChanged()
            }
            result
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.ShareResult.Failed(e.message ?: e::class.simpleName.orEmpty())
        }
    }

    /** Name shown for an org: its synced display name, or its ID. */
    fun firebaseOrgLabel(orgId: String): String =
        settingsManagerCached?.getFirebaseOrgLabel(orgId) ?: orgId.trim()

    private val _pendingOrgInvitation =
        MutableStateFlow<com.eventmanager.app.data.remote.FirebaseOrgInvitation?>(null)

    /** The org invitation this device should be asked about now, or null. */
    val pendingOrgInvitation: StateFlow<com.eventmanager.app.data.remote.FirebaseOrgInvitation?> =
        _pendingOrgInvitation.asStateFlow()

    /**
     * Looks for an invitation this device has not answered. One this account already joined (on
     * another device, or by QR) is marked joined without asking.
     */
    suspend fun refreshPendingOrgInvitation() {
        val settings = settingsManagerCached ?: return
        if (settings.getBackendType() != BackendType.FIREBASE) {
            _pendingOrgInvitation.value = null
            return
        }
        if (_pendingOrgInvitation.value != null) return
        val uid = createFirebaseAuthService(platformContext).currentUserId()?.trim().orEmpty()
        if (uid.isBlank()) return
        val gateway = createFirestoreGateway(platformContext, settings)
        for (invitation in settings.getPendingFirebaseOrgInvitations()) {
            val probe = try {
                gateway.probeMembership(invitation.orgId, uid)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (_: Exception) {
                com.eventmanager.app.data.remote.MembershipProbe.Unavailable
            }
            when (probe) {
                is com.eventmanager.app.data.remote.MembershipProbe.Member ->
                    settings.markFirebaseOrgInvitationJoined(invitation)
                com.eventmanager.app.data.remote.MembershipProbe.Unavailable -> return
                else -> {
                    _pendingOrgInvitation.value = invitation
                    return
                }
            }
        }
    }

    /** "Not now": the popup does not come back; the org's row in Settings still offers to join. */
    fun declineOrgInvitation(invitation: com.eventmanager.app.data.remote.FirebaseOrgInvitation) {
        settingsManagerCached?.markFirebaseOrgInvitationDeclined(invitation)
        if (_pendingOrgInvitation.value?.key == invitation.key) _pendingOrgInvitation.value = null
    }

    /** Joins the invited org with this account, then restarts sync so its data starts flowing. */
    suspend fun joinOrgFromInvitation(
        invitation: com.eventmanager.app.data.remote.FirebaseOrgInvitation,
    ): com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.JoinResult {
        val settings = settingsManagerCached ?: return com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.JoinResult.Failed("NOT_READY")
        val auth = createFirebaseAuthService(platformContext)
        runCatching { auth.restoreSession() }
        val result = com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.join(
            gateway = createFirestoreGateway(platformContext, settings),
            invitation = invitation,
            uid = auth.currentUserId(),
            email = auth.currentUserEmail() ?: settings.getFirebaseAuthEmail(),
        )
        if (result is com.eventmanager.app.data.remote.FirebaseOrgInvitationActions.JoinResult.Joined) {
            settings.markFirebaseOrgInvitationJoined(invitation)
            val current = settings.getFirebaseConfiguredOrgs()
            if (current.none { it.orgId == invitation.orgId.trim() }) {
                settings.setFirebaseConfiguredOrgs(
                    current + com.eventmanager.app.data.remote.FirebaseConfiguredOrg(
                        orgId = invitation.orgId.trim(),
                        colorArgb = com.eventmanager.app.data.remote.FirebaseConfiguredOrgCodec
                            .nextAvailableColor(current.map { it.colorArgb }),
                        displayName = invitation.displayName,
                    ),
                )
            }
            if (_pendingOrgInvitation.value?.key == invitation.key) _pendingOrgInvitation.value = null
            syncCoordinator?.stopBackgroundRemoteSync()
            syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
        }
        return result
    }

    fun provisionFirebaseOrg(orgId: String) {
        viewModelScope.launch {
            val settings = settingsManagerCached ?: return@launch
            if (settings.getBackendType() != BackendType.FIREBASE) return@launch
            if (!FirebaseOrgBootstrap.isValidOrgId(orgId)) return@launch
            try {
                platformContext?.let { createFirebaseAuthService(it).restoreSession() }
                syncCoordinator?.provisionFirebaseOrg(orgId.trim())
                syncCoordinator?.replicateFirebaseConfiguredOrgs()
            } catch (e: Exception) {
                showSyncErrorIfNotSuppressed(
                    "Could not create Firebase organization \"$orgId\": ${e.message}",
                )
            }
        }
    }

    /** @deprecated Use [updateFirebaseConfiguredOrgsLocal] + [provisionFirebaseOrg] on field commit. */
    fun saveFirebaseConfiguredOrgs(orgs: List<com.eventmanager.app.data.remote.FirebaseConfiguredOrg>) {
        updateFirebaseConfiguredOrgsLocal(orgs)
    }

    fun switchFirebaseOrgAsync(orgId: String) {
        viewModelScope.launch {
            val result = switchFirebaseOrg(orgId)
            if (result is SyncResult.Error) {
                showSyncErrorIfNotSuppressed(result.message)
            }
        }
    }

    suspend fun switchFirebaseOrg(orgId: String): SyncResult {
        val settings = settingsManagerCached
            ?: return SyncResult.Error("Settings unavailable")
        if (settings.getBackendType() != BackendType.FIREBASE) {
            return SyncResult.Error("Firebase mode required")
        }
        val trimmed = orgId.trim()
        if (trimmed.isBlank()) return SyncResult.Error("Org ID required")
        if (settings.getFirebaseConfiguredOrgs().none { it.orgId == trimmed }) {
            return SyncResult.Error("Org not configured")
        }
        val alreadySingle = settings.getFirebaseOrgViewMode() == FirebaseOrgViewMode.SINGLE &&
            settings.getFirebaseOrgId().trim() == trimmed
        if (alreadySingle) {
            return SyncResult.Success("Already on this organization")
        }
        return enterSingleOrgMode(trimmed, purgeOtherOrgs = false)
    }

    suspend fun migrateBackendToFirebase(orgId: String, migratedBy: String = "admin"): SyncResult {
        val service = backendMigrationServiceOrNull()
            ?: return SyncResult.Error("Migration service unavailable")
        syncCoordinator?.stopBackgroundRemoteSync()
        return service.migrateSheetsToFirebase(orgId, migratedBy).also {
            cachedMigrationService = null
            if (it is SyncResult.Success) {
                syncCoordinator?.stopBackgroundRemoteSync()
                syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
                withContext(Dispatchers.Main) { refreshAllData() }
            }
        }
    }

    suspend fun migrateBackendToSheets(spreadsheetId: String, migratedBy: String = "admin"): SyncResult {
        val service = backendMigrationServiceOrNull()
            ?: return SyncResult.Error("Migration service unavailable")
        return service.migrateFirebaseToSheets(spreadsheetId, migratedBy).also {
            cachedMigrationService = null
            if (it is SyncResult.Success) {
                syncCoordinator?.stopBackgroundRemoteSync()
                syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
                withContext(Dispatchers.Main) { refreshAllData() }
            }
        }
    }

    suspend fun exportSheetsMirrorNow(): SyncResult {
        val exporter = sheetsMirrorExporterOrNull()
            ?: return SyncResult.Error("Sheets mirror unavailable")
        val result = exporter.exportNow()
        if (result is SyncResult.Success) {
            backupInstitutionSettingsToSheets()
        }
        return result
    }

    fun onSheetsMirrorSettingsChanged() {
        restartSheetsMirrorSchedule()
        backupInstitutionSettingsToSheets()
    }

    fun backendMigrationServiceOrNull(): BackendMigrationService? {
        cachedMigrationService?.let { return it }
        val ctx = platformContext ?: return null
        val tws = twoWaySyncService ?: return null
        val sm = syncManager ?: return null
        val settings = settingsManagerCached ?: return null
        if (syncCoordinator == null) return null
        val gateway = createFirestoreGateway(ctx, settings)
        val firebase = com.eventmanager.app.data.remote.FirebaseRemoteBackend(
            platformContext = ctx,
            repository = repository,
            settingsManager = settings,
            firestoreGateway = gateway,
            ledgerService = FirebaseLedgerService(repository, settings, gateway),
            pendingWrites = PendingRemoteWriteQueue(
                dao = pendingRemoteWriteDao,
                activeOrgId = { settings.getFirebaseOrgId().trim() },
            ),
        )
        val sheetsBackend = com.eventmanager.app.data.remote.SheetsRemoteBackend(
            platformContext = ctx,
            repository = repository,
            googleSheetsService = googleSheetsService,
            twoWaySyncService = tws,
            syncManager = sm,
            deletionTracker = deletionTracker,
            settingsManager = settings,
        )
        return BackendMigrationService(
            platformContext = ctx,
            repository = repository,
            settingsManager = settings,
            sheetsBackend = sheetsBackend,
            firebaseBackend = firebase,
            twoWaySyncService = tws,
            googleSheetsService = googleSheetsService,
        ).also { cachedMigrationService = it }
    }

    fun cancelBackendMigration() {
        cachedMigrationService?.requestCancel()
    }

    fun sheetsMirrorExporterOrNull(): SheetsMirrorExporter? {
        val tws = twoWaySyncService ?: return null
        val settings = settingsManagerCached ?: return null
        return SheetsMirrorExporter(settings, tws)
    }

    // State for guests
    private val _guests = MutableStateFlow<List<Guest>>(emptyList())
    val guests: StateFlow<List<Guest>> = _guests

    // State for volunteers
    private val _volunteers = MutableStateFlow<List<Volunteer>>(emptyList())
    val volunteers: StateFlow<List<Volunteer>> = _volunteers

    // State for jobs
    private val _jobs = MutableStateFlow<List<Job>>(emptyList())
    val jobs: StateFlow<List<Job>> = _jobs

    // State for job type configs
    private val _jobTypeConfigs = MutableStateFlow<List<JobTypeConfig>>(emptyList())
    val jobTypeConfigs: StateFlow<List<JobTypeConfig>> = _jobTypeConfigs

    private val _venues = MutableStateFlow<List<VenueEntity>>(emptyList())
    val venues: StateFlow<List<VenueEntity>> = _venues

    private val _salesSheetItems = MutableStateFlow<List<SalesSheetItem>>(emptyList())
    val salesSheetItems: StateFlow<List<SalesSheetItem>> = _salesSheetItems

    private val _cloakroomCards = MutableStateFlow<List<CloakroomCard>>(emptyList())
    /** Every local cloakroom row (the local database only keeps rows of configured orgs). Screens filter by org themselves. */
    val cloakroomCards: StateFlow<List<CloakroomCard>> = _cloakroomCards

    private val _accountTransfers = MutableStateFlow<List<AccountTransfer>>(emptyList())
    val accountTransfers: StateFlow<List<AccountTransfer>> = _accountTransfers

    private val _accountBalances = MutableStateFlow<Map<AccountHolderKey, Double>>(emptyMap())
    val accountBalances: StateFlow<Map<AccountHolderKey, Double>> = _accountBalances

    private val accountCreditService: AccountCreditService by lazy {
        AccountCreditService(
            repository,
            reversalFloorProvider = {
                settingsManagerCached?.takeIf { it.getBackendType() == BackendType.FIREBASE }
                    ?.let { -it.getPurchaseCreditBuffer().coerceAtLeast(0.0) }
            },
        ) {
            platformContext?.let { SettingsManager(it).getCurrencyCode() } ?: "CHF"
        }
    }

    private val posSaleMutex = Mutex()
    private val _posSaleInFlight = MutableStateFlow(false)
    val posSaleInFlight: StateFlow<Boolean> = _posSaleInFlight
    private val _posSaleUiResult = MutableStateFlow<PosSaleResult?>(null)
    val posSaleUiResult: StateFlow<PosSaleResult?> = _posSaleUiResult

    private val _peopleCounterSelectedVenueId = MutableStateFlow(0L)
    val peopleCounterSelectedVenueId: StateFlow<Long> = _peopleCounterSelectedVenueId.asStateFlow()

    private val _peopleCounterPriority = MutableStateFlow(false)
    val peopleCounterPriority: StateFlow<Boolean> = _peopleCounterPriority.asStateFlow()

    private val _peopleCounterUiHint = MutableStateFlow<PeopleCounterUiHint?>(null)
    val peopleCounterUiHint: StateFlow<PeopleCounterUiHint?> = _peopleCounterUiHint.asStateFlow()

    private val peopleCounterUploadMutex = Mutex()
    private val peopleCounterAdjustMutex = Mutex()
    private val peopleCounterQuietRefreshMutex = Mutex()
    private val peopleCounterUserSelectionGraceMs = 8_000L
    private val peopleCounterFirebaseDebounceMs = 120L
    @Volatile private var peopleCounterLastUserSelectedVenueId: Long = 0L
    @Volatile private var peopleCounterLastUserSelectionAtMs: Long = 0L

    private data class PeopleCounterThrottle(
        var lastUploadAtMs: Long = 0L,
        var countAtLastUpload: Int? = null
    )

    private val peopleCounterThrottleByVenue = mutableMapOf<Long, PeopleCounterThrottle>()
    private val peopleCounterDebounceJobs = mutableMapOf<Long, kotlinx.coroutines.Job>()

    // State for sync status
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    /** Skip duplicate sheet repair+download on Admin tap when a pull already completed recently. */
    private val adminGateFreshSyncMs = 3 * 60 * 1000L

    // State for sync error
    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private var posSessionBootstrapDone = false
    
    // State for sync error dialog visibility
    private val _showSyncErrorDialog = MutableStateFlow(false)
    val showSyncErrorDialog: StateFlow<Boolean> = _showSyncErrorDialog.asStateFlow()
    
    // State for sync status message and dialog visibility
    private val _syncStatusMessage = MutableStateFlow<String?>(null)
    val syncStatusMessage: StateFlow<String?> = _syncStatusMessage.asStateFlow()
    
    private val _showSyncStatusDialog = MutableStateFlow(false)
    val showSyncStatusDialog: StateFlow<Boolean> = _showSyncStatusDialog.asStateFlow()
    
    // Announcements state
    private val _announcementInbox = MutableStateFlow(com.eventmanager.app.data.announcements.AnnouncementInboxState())
    /** Tonight's announcements, the unread count of the bells and the cards waiting for "Compris". */
    val announcementInbox: StateFlow<com.eventmanager.app.data.announcements.AnnouncementInboxState> = _announcementInbox.asStateFlow()

    private val _announcementsPanelSpace = MutableStateFlow<com.eventmanager.app.data.announcements.AnnouncementSpace?>(null)
    /** The space whose bell opened the Annonces panel; null while it is closed. */
    val announcementsPanelSpace: StateFlow<com.eventmanager.app.data.announcements.AnnouncementSpace?> = _announcementsPanelSpace.asStateFlow()

    private val _showSendAnnouncementDialog = MutableStateFlow(false)
    val showSendAnnouncementDialog: StateFlow<Boolean> = _showSendAnnouncementDialog.asStateFlow()

    private val _announcementSendState =
        MutableStateFlow<com.eventmanager.app.data.announcements.AnnouncementSendState>(com.eventmanager.app.data.announcements.AnnouncementSendState.Idle)
    val announcementSendState: StateFlow<com.eventmanager.app.data.announcements.AnnouncementSendState> = _announcementSendState.asStateFlow()

    private val _announcementToast = MutableStateFlow<com.eventmanager.app.data.announcements.AnnouncementSendState.Sent?>(null)
    /** "Annonce envoyée à ..." at the bottom of the screen, once the send window closed. */
    val announcementToast: StateFlow<com.eventmanager.app.data.announcements.AnnouncementSendState.Sent?> = _announcementToast.asStateFlow()

    private val _announcementQuickMessages = MutableStateFlow(settingsManagerCached?.getAnnouncementQuickMessages())
    /** The organisation's quick messages; null shows the default list. */
    val announcementQuickMessages: StateFlow<List<String>?> = _announcementQuickMessages.asStateFlow()

    // Error manager for "do not tell me again today"
    private val syncErrorManager = platformContext?.let { SyncErrorManager(it) }

    // State for last sync time
    private val _lastSyncTime = MutableStateFlow(0L)
    val lastSyncTime: StateFlow<Long> = _lastSyncTime.asStateFlow()

    /** null = admin gate sync in progress; true/false = outcome for NFC/QR/biometric gate. */
    private val _adminGateSyncSucceeded = MutableStateFlow<Boolean?>(null)
    val adminGateSyncSucceeded: StateFlow<Boolean?> = _adminGateSyncSucceeded.asStateFlow()

    private val _firebaseSyncStatus = MutableStateFlow(FirebaseSyncStatus.offline())
    val firebaseSyncStatus: StateFlow<FirebaseSyncStatus> = _firebaseSyncStatus.asStateFlow()

    private val _firebaseOrgSwitching = MutableStateFlow(false)
    val firebaseOrgSwitching: StateFlow<Boolean> = _firebaseOrgSwitching.asStateFlow()

    fun getActiveBackendType(): BackendType =
        settingsManagerCached?.getBackendType() ?: BackendType.SHEETS

    fun isProfilePhotoUploadEnabled(): Boolean {
        val settings = settingsManagerCached ?: return false
        return settings.getBackendType() == BackendType.FIREBASE && settings.isProfilePhotosEnabled()
    }

    /**
     * Whether the "import shifts from a Google document" entry point should appear: Firebase
     * backend, the institution opted in, and the platform can produce a user credential.
     * Missing scopes are handled inside the import dialog rather than by hiding it, so the admin
     * gets a "grant access" path instead of a silently absent feature.
     */
    fun isDriveShiftImportAvailable(): Boolean {
        val settings = settingsManagerCached ?: return false
        return settings.getBackendType() == BackendType.FIREBASE &&
            settings.isDriveImportEnabled() &&
            createGoogleUserApiAuth(platformContext).isSupported
    }

    fun setDriveImportEnabled(enabled: Boolean) {
        settingsManagerCached?.setDriveImportEnabled(enabled)
        backupInstitutionSettingsToSheets()
    }

    fun isDriveImportEnabled(): Boolean = settingsManagerCached?.isDriveImportEnabled() ?: false

    fun driveImportScopeError(): String = settingsManagerCached?.getDriveImportScopeError().orEmpty()

    private val _profilePhotosUploadEnabled = MutableStateFlow(isProfilePhotoUploadEnabled())
    val profilePhotosUploadEnabled: StateFlow<Boolean> = _profilePhotosUploadEnabled.asStateFlow()

    private val _announcementsBilleterieSendEnabled = MutableStateFlow(
        settingsManagerCached?.isAnnouncementsNonAdminSendEnabled() ?: false,
    )
    val announcementsBilleterieSendEnabled: StateFlow<Boolean> = _announcementsBilleterieSendEnabled.asStateFlow()

    fun setProfilePhotosEnabled(enabled: Boolean) {
        settingsManagerCached?.setProfilePhotosEnabled(enabled)
        publishProfilePhotosUploadEnabled()
        backupInstitutionSettingsToSheets()
    }

    fun setAnnouncementsBilleterieSendEnabled(enabled: Boolean) {
        settingsManagerCached?.setAnnouncementsNonAdminSendEnabled(enabled)
        publishAnnouncementsBilleterieSendEnabled()
        backupInstitutionSettingsToSheets()
    }

    private fun publishProfilePhotosUploadEnabled() {
        _profilePhotosUploadEnabled.value = isProfilePhotoUploadEnabled()
    }

    private fun publishAnnouncementsBilleterieSendEnabled() {
        _announcementQuickMessages.value = settingsManagerCached?.getAnnouncementQuickMessages()
        _announcementsBilleterieSendEnabled.value =
            settingsManagerCached?.isAnnouncementsNonAdminSendEnabled() ?: false
    }

    private val _enabledSpaces = MutableStateFlow(
        EnabledSpaces.from(getActiveBackendType(), settingsManagerCached),
    )

    /**
     * Spaces this device shows, set by an org admin for every device. Screens collect it so a
     * change synced from another device shows up in place.
     */
    val enabledSpaces: StateFlow<EnabledSpaces> = _enabledSpaces.asStateFlow()

    fun setSpaceEnabled(space: AppSpace, enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        when (space) {
            AppSpace.TICKETING -> settings.setTicketingSpaceEnabled(enabled)
            AppSpace.POS -> settings.setPosSpaceEnabled(enabled)
            AppSpace.CLOAKROOM -> {
                if (getActiveBackendType() != BackendType.FIREBASE) return
                settings.setCloakroomSpaceEnabled(enabled)
            }
            AppSpace.PHOTOBOOTH -> {
                if (getActiveBackendType() != BackendType.FIREBASE) return
                settings.setPhotoBoothSpaceEnabled(enabled)
            }
            AppSpace.ONBOARDING -> {
                if (getActiveBackendType() != BackendType.FIREBASE) return
                settings.setOnboardingSpaceEnabled(enabled)
            }
        }
        publishEnabledSpaces()
        backupInstitutionSettingsToSheets()
    }

    private fun publishEnabledSpaces() {
        _enabledSpaces.value = EnabledSpaces.from(getActiveBackendType(), settingsManagerCached)
        ensureOnboardingService()
    }

    private val _photoBoothConfig = MutableStateFlow(PhotoBoothConfig.decode(settingsManagerCached?.getPhotoBoothConfigRaw()))

    /** The organisation's booth settings, read live by the booth and shown by the admin page. */
    val photoBoothConfig: StateFlow<PhotoBoothConfig> = _photoBoothConfig.asStateFlow()

    private val _photoBoothAutoDelete = MutableStateFlow(PhotoBoothAutoDelete.decode(settingsManagerCached?.getPhotoBoothAutoDeleteRaw()))

    /** How long the gallery keeps photos; null means for ever. */
    val photoBoothAutoDelete: StateFlow<PhotoBoothAutoDelete?> = _photoBoothAutoDelete.asStateFlow()

    fun setPhotoBoothConfig(config: PhotoBoothConfig) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setPhotoBoothConfigRaw(config.encode())
        publishPhotoBoothSettings()
        backupInstitutionSettingsToSheets()
    }

    fun setPhotoBoothAutoDelete(value: PhotoBoothAutoDelete?) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setPhotoBoothAutoDeleteRaw(value?.encode().orEmpty())
        publishPhotoBoothSettings()
        backupInstitutionSettingsToSheets()
    }

    private fun publishPhotoBoothSettings() {
        val settings = settingsManagerCached ?: return
        _photoBoothConfig.value = PhotoBoothConfig.decode(settings.getPhotoBoothConfigRaw())
        _photoBoothAutoDelete.value = PhotoBoothAutoDelete.decode(settings.getPhotoBoothAutoDeleteRaw())
    }

    private val _onboardingArchiveMonths = MutableStateFlow(settingsManagerCached?.getOnboardingArchiveMonths() ?: 12)

    /** After how many months the Intégration archives are deleted; 0 means never. */
    val onboardingArchiveMonths: StateFlow<Int> = _onboardingArchiveMonths.asStateFlow()

    fun setOnboardingArchiveMonths(months: Int) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setOnboardingArchiveMonths(months)
        publishOnboardingSettings()
        backupInstitutionSettingsToSheets()
    }

    private val _onboardingServerCheck = MutableStateFlow(settingsManagerCached?.isOnboardingServerCheckEnabled() ?: false)

    /** Whether the server also checks the linked Google Form or Sheet (`onboarding_server_check`). */
    val onboardingServerCheck: StateFlow<Boolean> = _onboardingServerCheck.asStateFlow()

    /**
     * Turns the server's check of the linked form on or off. Organisation admin only, never under the update lock nor
     * without the server. Nothing changes in Google: the form must still be shared with the server's account.
     */
    fun setOnboardingServerCheck(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        val service = _onboardingService.value ?: return
        if (RequiredUpdateLock.isEngaged || !isOnboardingServerReachable()) return
        viewModelScope.launch {
            if (!isOnboardingOrgAdmin(service)) return@launch
            settings.setOnboardingServerCheckEnabled(enabled)
            publishOnboardingSettings()
            backupInstitutionSettingsToSheets()
        }
    }

    private val _onboardingPrefillEnabled = MutableStateFlow(settingsManagerCached?.isOnboardingPrefillEnabled() ?: true)

    /** Whether the account-creation form sent from a card is prefilled (`onboarding_prefill_enabled`). */
    val onboardingPrefillEnabled: StateFlow<Boolean> = _onboardingPrefillEnabled.asStateFlow()

    private val _onboardingPrefillFields = MutableStateFlow(
        settingsManagerCached?.getOnboardingPrefillFields()?.let(::prefillFieldsFromSetting) ?: DEFAULT_PREFILL_FIELDS,
    )

    /** Fields ticked by default in the send window (`onboarding_prefill_fields`). */
    val onboardingPrefillFields: StateFlow<Set<PrefillField>> = _onboardingPrefillFields.asStateFlow()

    private val _onboardingDuplicatesEnabled = MutableStateFlow(settingsManagerCached?.isOnboardingDuplicatesEnabled() ?: true)

    /** Whether a card whose e-mail or phone belongs to a volunteer says so (`onboarding_duplicates_enabled`). */
    val onboardingDuplicatesEnabled: StateFlow<Boolean> = _onboardingDuplicatesEnabled.asStateFlow()

    private val _volunteerSignupReviewEnabled = MutableStateFlow(settingsManagerCached?.isVolunteerSignupReviewEnabled() ?: true)

    /** Whether an account created by a volunteer form waits for an admin's validation (`volunteer_signup_review_enabled`). */
    val volunteerSignupReviewEnabled: StateFlow<Boolean> = _volunteerSignupReviewEnabled.asStateFlow()

    private val _onboardingWorkspaceEnabled = MutableStateFlow(settingsManagerCached?.isOnboardingWorkspaceEnabled() ?: false)

    /** Whether an admin on a computer can create a card's Google Workspace account (`onboarding_workspace_enabled`). */
    val onboardingWorkspaceEnabled: StateFlow<Boolean> = _onboardingWorkspaceEnabled.asStateFlow()

    private val _onboardingWorkspaceTemplate = MutableStateFlow(settingsManagerCached?.onboardingWorkspaceTemplate().orEmpty())

    /** Address rule of the Workspace accounts; "" means the NoctuSpace rule (`onboarding_workspace_template`). */
    val onboardingWorkspaceTemplate: StateFlow<String> = _onboardingWorkspaceTemplate.asStateFlow()

    private val _onboardingWorkspaceMail = MutableStateFlow(settingsManagerCached?.onboardingWorkspaceMail().orEmpty())

    /** Welcome mail of a new Workspace account; "" means the built-in text (`onboarding_workspace_mail`). */
    val onboardingWorkspaceMail: StateFlow<String> = _onboardingWorkspaceMail.asStateFlow()

    private val _onboardingWorkspaceGroups = MutableStateFlow(workspaceDefaultGroupsNow())

    /** Groups ticked by default in the Workspace window (`onboarding_workspace_groups`). */
    val onboardingWorkspaceGroups: StateFlow<List<com.eventmanager.app.onboarding.workspace.WorkspaceGroup>> = _onboardingWorkspaceGroups.asStateFlow()

    private val _onboardingWorkspaceOrgUnit = MutableStateFlow(workspaceDefaultOrgUnitNow())

    /** Organisational unit of a new Workspace account, "/" the root (`onboarding_workspace_orgunit`). */
    val onboardingWorkspaceOrgUnit: StateFlow<String> = _onboardingWorkspaceOrgUnit.asStateFlow()

    /** Same guard as [setOnboardingServerCheck]: organisation admin, no update lock, server reachable. */
    private fun setOnboardingOrgSetting(write: (SettingsManager) -> Unit) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        val service = _onboardingService.value ?: return
        if (RequiredUpdateLock.isEngaged || !isOnboardingServerReachable()) return
        viewModelScope.launch {
            if (!isOnboardingOrgAdmin(service)) return@launch
            write(settings)
            publishOnboardingSettings()
            backupInstitutionSettingsToSheets()
        }
    }

    fun setOnboardingPrefillEnabled(enabled: Boolean) = setOnboardingOrgSetting { it.setOnboardingPrefillEnabled(enabled) }

    fun setOnboardingPrefillFields(fields: Set<PrefillField>) =
        setOnboardingOrgSetting { it.setOnboardingPrefillFields(prefillFieldsToSetting(fields)) }

    fun setOnboardingDuplicatesEnabled(enabled: Boolean) = setOnboardingOrgSetting { it.setOnboardingDuplicatesEnabled(enabled) }

    fun setOnboardingWorkspaceEnabled(enabled: Boolean) = setOnboardingOrgSetting { it.setOnboardingWorkspaceEnabled(enabled) }

    fun setOnboardingWorkspaceTemplate(template: String) = setOnboardingOrgSetting { it.setOnboardingWorkspaceTemplate(template) }

    fun setOnboardingWorkspaceMail(text: String) = setOnboardingOrgSetting { it.setOnboardingWorkspaceMail(text) }

    /** In the simulated Workspace the default groups stay in its own file: nothing fake reaches the organisation. */
    fun setOnboardingWorkspaceGroups(groups: List<com.eventmanager.app.onboarding.workspace.WorkspaceGroup>) {
        val simulation = workspaceSimulation
        if (simulation != null) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { runCatching { simulation.setDefaultGroups(groups) } }
                _onboardingWorkspaceGroups.value = workspaceDefaultGroupsNow()
            }
            return
        }
        setOnboardingOrgSetting { it.setOnboardingWorkspaceGroups(com.eventmanager.app.onboarding.workspace.workspaceGroupsToSetting(groups)) }
    }

    /** The root "/" is stored as "", the default. In the simulated Workspace the unit stays in its own file. */
    fun setOnboardingWorkspaceOrgUnit(path: String) {
        val clean = path.trim().takeIf { p -> p.startsWith("/") && p != "/" }.orEmpty()
        val simulation = workspaceSimulation
        if (simulation != null) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { runCatching { simulation.setDefaultOrgUnit(clean.ifEmpty { "/" }) } }
                _onboardingWorkspaceOrgUnit.value = workspaceDefaultOrgUnitNow()
            }
            return
        }
        setOnboardingOrgSetting { it.setOnboardingWorkspaceOrgUnit(clean) }
    }

    /** The groups ticked by default: the simulated Workspace's own while it acts here, else the organisation's. */
    private fun workspaceDefaultGroupsNow(): List<com.eventmanager.app.onboarding.workspace.WorkspaceGroup> {
        val simulation = workspaceSimulation
        if (simulation != null) return runCatching { simulation.defaultGroups() }.getOrNull().orEmpty()
        return com.eventmanager.app.onboarding.workspace.workspaceGroupsFromSetting(settingsManagerCached?.onboardingWorkspaceGroups().orEmpty())
    }

    /** The unit of a new account: the simulated Workspace's own while it acts here, else the organisation's. */
    private fun workspaceDefaultOrgUnitNow(): String {
        val simulation = workspaceSimulation
        if (simulation != null) return runCatching { simulation.defaultOrgUnit() }.getOrNull() ?: "/"
        return com.eventmanager.app.onboarding.workspace.orgUnitFromSetting(settingsManagerCached?.onboardingWorkspaceOrgUnit().orEmpty())
    }

    /**
     * Same guard as the `onboarding_*` switches (organisation admin, no update lock, server reachable), without
     * needing the Intégration board: the switch lives in « Fonctions en ligne » and works with the space turned off.
     */
    fun setVolunteerSignupReviewEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        if (RequiredUpdateLock.isEngaged || !isOnboardingServerReachable()) return
        viewModelScope.launch {
            if (!isWriteOrgAdmin()) return@launch
            settings.setVolunteerSignupReviewEnabled(enabled)
            publishOnboardingSettings()
            backupInstitutionSettingsToSheets()
        }
    }

    private fun publishOnboardingSettings() {
        val settings = settingsManagerCached ?: return
        _onboardingArchiveMonths.value = settings.getOnboardingArchiveMonths()
        _onboardingServerCheck.value = settings.isOnboardingServerCheckEnabled()
        _onboardingPrefillEnabled.value = settings.isOnboardingPrefillEnabled()
        _onboardingPrefillFields.value = prefillFieldsFromSetting(settings.getOnboardingPrefillFields())
        _onboardingDuplicatesEnabled.value = settings.isOnboardingDuplicatesEnabled()
        _onboardingWorkspaceEnabled.value = settings.isOnboardingWorkspaceEnabled()
        _onboardingWorkspaceTemplate.value = settings.onboardingWorkspaceTemplate()
        _onboardingWorkspaceMail.value = settings.onboardingWorkspaceMail()
        _onboardingWorkspaceGroups.value = workspaceDefaultGroupsNow()
        _onboardingWorkspaceOrgUnit.value = workspaceDefaultOrgUnitNow()
        _volunteerSignupReviewEnabled.value = settings.isVolunteerSignupReviewEnabled()
    }

    private val _photoBoothServer = MutableStateFlow(com.eventmanager.app.photobooth.PhotoBoothServerState.from(null))

    /** What the published server offers the booth: e-mail and the automatic deletion. */
    val photoBoothServer: StateFlow<com.eventmanager.app.photobooth.PhotoBoothServerState> = _photoBoothServer.asStateFlow()

    /**
     * Reads the server's status again, in the background, for the admin page when it opens. The booth's e-mail check
     * reads it itself for each link, through [photoBoothLinkMail].
     */
    fun refreshPhotoBoothServer() {
        viewModelScope.launch(Dispatchers.IO) { readPhotoBoothServer() }
    }

    /**
     * Reads the server's status from the server. Off Firebase, signed out or without an organisation nothing is
     * offered; a failed read keeps what was known.
     */
    private suspend fun readPhotoBoothServer(): com.eventmanager.app.photobooth.PhotoBoothServerState {
        val org = resolveActiveFirebaseOrgIdForWrites().trim()
        val gateway = photoRequestGateway()?.takeIf { it.isAvailable() }
        if (org.isBlank() || gateway == null || !isPhotoBoothShareSignedIn()) {
            _photoBoothServer.value = com.eventmanager.app.photobooth.PhotoBoothServerState.from(null)
        } else {
            try {
                val doc = gateway.getDocumentFromServer(org, PortalServerStatus.COLLECTION, PortalServerStatus.DOC)
                _photoBoothServer.value = com.eventmanager.app.photobooth.PhotoBoothServerState.from(doc?.let(PortalServerStatus::fromMap))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline or refused: the last answer stands.
            }
        }
        return _photoBoothServer.value
    }

    private val _posSubcategories = MutableStateFlow(
        if (getActiveBackendType() == BackendType.FIREBASE) {
            settingsManagerCached?.getPosSubcategories().orEmpty()
        } else {
            emptyList()
        },
    )

    /** Empty on the Sheets backend — POS sub-categories are a Firebase-only feature. */
    val posSubcategories: StateFlow<List<PosSubcategory>> = _posSubcategories.asStateFlow()

    fun isPosSubcategoriesEnabled(): Boolean = getActiveBackendType() == BackendType.FIREBASE

    private fun publishPosSubcategories() {
        _posSubcategories.value = if (isPosSubcategoriesEnabled()) {
            settingsManagerCached?.getPosSubcategories().orEmpty()
        } else {
            emptyList()
        }
    }

    /** Saves the association's own rank names and sends them to the other devices. */
    fun saveCustomRankNames(names: CustomRankNames) {
        val settings = settingsManagerCached ?: return
        if (settings.getCustomRankNames() == names.normalized()) return
        settings.saveCustomRankNames(names)
        backupInstitutionSettingsToSheets()
    }

    fun addPosSubcategory(category: SalesCategory, name: String) {
        val settings = settingsManagerCached ?: return
        if (!isPosSubcategoriesEnabled()) return
        val updated = PosSubcategoryCatalog.add(settings.getPosSubcategories(), category, name)
        if (updated == settings.getPosSubcategories()) return
        settings.savePosSubcategories(updated)
        publishPosSubcategories()
        backupInstitutionSettingsToSheets()
    }

    /** Also clears the sub-category from every product that referenced it, so nothing is orphaned. */
    fun removePosSubcategory(category: SalesCategory, name: String) {
        val settings = settingsManagerCached ?: return
        if (!isPosSubcategoriesEnabled()) return
        settings.savePosSubcategories(
            PosSubcategoryCatalog.remove(settings.getPosSubcategories(), category, name),
        )
        publishPosSubcategories()
        backupInstitutionSettingsToSheets()
        viewModelScope.launch {
            val stale = _salesSheetItems.value.filter { item ->
                SalesCategory.parseList(item.categories).contains(category) &&
                    item.subcategory.trim().equals(name.trim(), ignoreCase = true)
            }
            stale.forEach { updateSalesSheetItem(it.copy(subcategory = "")) }
        }
    }

    private val _temporaryGuestVenueAccesses = MutableStateFlow(
        if (temporaryGuestFeaturesEnabled(getActiveBackendType())) {
            settingsManagerCached?.getTemporaryGuestVenueAccesses().orEmpty()
        } else {
            emptyList()
        },
    )

    /** Empty on the Sheets backend — venue accesses are a Firebase-only feature. */
    val temporaryGuestVenueAccesses: StateFlow<List<VenueAccess>> =
        _temporaryGuestVenueAccesses.asStateFlow()

    private val _temporaryGuestCreditsEnabled = MutableStateFlow(
        temporaryGuestFeaturesEnabled(getActiveBackendType()) &&
            settingsManagerCached?.isTemporaryGuestCreditsEnabled() == true,
    )

    val temporaryGuestCreditsEnabled: StateFlow<Boolean> =
        _temporaryGuestCreditsEnabled.asStateFlow()

    fun isTemporaryGuestFeaturesEnabled(): Boolean =
        temporaryGuestFeaturesEnabled(getActiveBackendType())

    private val _guestForms = MutableStateFlow<List<GuestForm>>(emptyList())

    /** Every artist guest list form of the active org, newest first. */
    val guestForms: StateFlow<List<GuestForm>> = _guestForms.asStateFlow()

    /** Forms an admin still has to accept or reject — what the dashboard card counts. */
    val pendingGuestForms: StateFlow<List<GuestForm>> = _guestForms
        .map { forms -> forms.filter { it.awaitsReview } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _guestFormsEnabled = MutableStateFlow(
        guestFormFeaturesEnabled(
            getActiveBackendType(),
            settingsManagerCached?.isGuestFormsEnabled() == true,
        ),
    )

    val guestFormsEnabled: StateFlow<Boolean> = _guestFormsEnabled.asStateFlow()

    private val _guestFormsBilleterieValidateEnabled = MutableStateFlow(
        settingsManagerCached?.isGuestFormsBilleterieValidateEnabled() == true,
    )

    /** When true, the billeterie guest list may accept or refuse pending public forms. */
    val guestFormsBilleterieValidateEnabled: StateFlow<Boolean> =
        _guestFormsBilleterieValidateEnabled.asStateFlow()

    private val _guestFormsPortalValidateEnabled = MutableStateFlow(
        settingsManagerCached?.isGuestFormsPortalValidateEnabled() == true,
    )

    /** When true, a portal user with guest list access may accept or refuse pending public forms. */
    val guestFormsPortalValidateEnabled: StateFlow<Boolean> =
        _guestFormsPortalValidateEnabled.asStateFlow()

    private val _institutionLogoPng = MutableStateFlow(
        settingsManagerCached?.getInstitutionLogoPng().orEmpty(),
    )

    /** Base64 PNG shared across devices; empty when the institution has no logo yet. */
    val institutionLogoPng: StateFlow<String> = _institutionLogoPng.asStateFlow()

    fun isGuestFormFeaturesEnabled(): Boolean = guestFormFeaturesEnabled(
        getActiveBackendType(),
        settingsManagerCached?.isGuestFormsEnabled() == true,
    )

    private fun publishGuestFormSettings() {
        _guestFormsEnabled.value = isGuestFormFeaturesEnabled()
        _guestFormsBilleterieValidateEnabled.value =
            settingsManagerCached?.isGuestFormsBilleterieValidateEnabled() == true
        _guestFormsPortalValidateEnabled.value =
            settingsManagerCached?.isGuestFormsPortalValidateEnabled() == true
        _institutionLogoPng.value = settingsManagerCached?.getInstitutionLogoPng().orEmpty()
    }

    fun setGuestFormsEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setGuestFormsEnabled(enabled)
        publishGuestFormSettings()
        backupInstitutionSettingsToSheets()
    }

    fun setGuestFormsBilleterieValidateEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setGuestFormsBilleterieValidateEnabled(enabled)
        publishGuestFormSettings()
        backupInstitutionSettingsToSheets()
    }

    fun setGuestFormsPortalValidateEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setGuestFormsPortalValidateEnabled(enabled)
        publishGuestFormSettings()
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setGuestFormBaseUrl(url: String) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.saveGuestFormBaseUrl(url)
        publishGuestFormSettings()
        backupInstitutionSettingsToSheets()
    }

    /**
     * Unifies the e-mail logo and the institution logo: whatever the user uploaded in the e-mail
     * settings is promoted to the synced institution logo so the guest-form creator (and every
     * other device) can use it. A no-op once the synced logo already holds a value.
     */
    fun ensureInstitutionLogoFromEmail() {
        val settings = settingsManagerCached ?: return
        if (settings.getInstitutionLogoPng().isNotBlank()) return
        val bytes = InstitutionLogoStore.readFromDisk()?.takeIf { it.isNotEmpty() } ?: return
        val encoded = InstitutionLogoStore.encode(bytes)
        if (!InstitutionLogoStore.isWithinSizeLimit(encoded)) return
        settings.saveInstitutionLogoPng(encoded)
        publishGuestFormSettings()
        backupInstitutionSettingsToSheets()
    }

    /** Empty bytes clear the logo everywhere, on this device and on every other one. */
    fun setInstitutionLogo(pngBytes: ByteArray?) {
        val settings = settingsManagerCached ?: return
        val encoded = if (pngBytes == null || pngBytes.isEmpty()) {
            ""
        } else {
            InstitutionLogoStore.encode(pngBytes)
        }
        if (encoded.isNotEmpty() && !InstitutionLogoStore.isWithinSizeLimit(encoded)) {
            _syncError.value = "Logo too large — use an image under 400 KB"
            return
        }
        settings.saveInstitutionLogoPng(encoded)
        InstitutionLogoStore.mirrorToDisk(encoded)
        publishGuestFormSettings()
        backupInstitutionSettingsToSheets()
    }

    fun guestFormUrl(form: GuestForm): String =
        settingsManagerCached?.guestFormUrl(form.firebaseOrgId, form.formId).orEmpty()

    /** The site origin, used to tell the admin whether the form site is reachable yet. */
    fun guestFormSiteOrigin(): String = settingsManagerCached?.resolveGuestFormBaseUrl().orEmpty()

    /**
     * Creates an open form and hands the saved row back through [onCreated] so the caller can show
     * the public link. Returns before the remote write lands; the row is usable either way.
     */
    fun createGuestForm(
        venueName: String,
        eventName: String,
        eventDateMillis: Long,
        artistName: String,
        offeredAccessIds: Set<String>,
        accessMaxRequests: Map<String, Int> = emptyMap(),
        maxGuests: Int,
        expiryMode: GuestFormExpiry,
        manualExpiryMillis: Long,
        showInstitutionLogo: Boolean,
        institutionLogoShape: GuestFormLogoShape = GuestFormLogoShape.ROUNDED,
        institutionLogoInvert: Boolean = false,
        guestLogoDataUri: String,
        guestLogoShape: GuestFormLogoShape = GuestFormLogoShape.ROUNDED,
        guestLogoInvert: Boolean = false,
        askEmail: Boolean = true,
        askPhone: Boolean = true,
        prefillEmail: String,
        prefillPhone: String,
        fieldLabels: Map<String, String> = emptyMap(),
        allowMultipleResponses: Boolean = false,
        onCreated: (GuestForm) -> Unit = {},
    ) {
        if (!isGuestFormFeaturesEnabled()) return
        val orgId = settingsManagerCached?.getFirebaseOrgId().orEmpty()
        if (orgId.isBlank()) {
            _syncError.value = "Firebase organization is not configured"
            return
        }
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("creating a guest form")) return@launch
                val now = System.currentTimeMillis()
                val cappedMaxGuests = maxGuests.coerceIn(1, GuestForm.MAX_GUESTS_LIMIT)
                val form = GuestForm(
                    formId = NanoIdGenerator.generateGuestFormId(),
                    firebaseOrgId = orgId,
                    venueName = venueName.trim(),
                    eventName = eventName.trim(),
                    eventDateMillis = eventDateMillis,
                    artistName = artistName.trim(),
                    offeredAccessIds = GuestFormOfferedAccessCodec.encode(
                        VenueAccessCatalog.resolve(
                            _temporaryGuestVenueAccesses.value,
                            offeredAccessIds.filter { it.isNotBlank() }.toSet(),
                        ),
                        accessMaxRequests,
                        cappedMaxGuests,
                    ),
                    maxGuests = cappedMaxGuests,
                    expiryMode = expiryMode.name,
                    expiresAtMillis = resolveGuestFormExpiry(expiryMode, eventDateMillis, manualExpiryMillis),
                    allowMultipleResponses = allowMultipleResponses,
                    showInstitutionLogo = showInstitutionLogo,
                    institutionLogoDataUri = if (showInstitutionLogo) {
                        GuestFormLogoCodec.fitForFirestore(
                            settingsManagerCached?.getInstitutionLogoPng().orEmpty(),
                        )
                    } else {
                        ""
                    },
                    institutionLogoShape = institutionLogoShape.name,
                    institutionLogoInvert = institutionLogoInvert,
                    guestLogoDataUri = GuestFormLogoCodec.fitForFirestore(guestLogoDataUri),
                    guestLogoShape = guestLogoShape.name,
                    guestLogoInvert = guestLogoInvert,
                    askEmail = askEmail,
                    askPhone = askPhone,
                    prefillEmail = if (askEmail) prefillEmail.trim() else "",
                    prefillPhone = if (askPhone) prefillPhone.trim() else "",
                    fieldLabelsJson = GuestFormFieldLabelsCodec.encode(fieldLabels),
                    status = GuestFormStatus.OPEN.name,
                    createdAt = now,
                    lastModified = now,
                )
                if (form.wouldBeClosedOnPublicPage(now)) {
                    _syncError.value =
                        "This form would already be closed. Choose a later event date or expiry."
                    return@launch
                }
                val rowId = repository.insertGuestForm(form)
                val saved = form.copy(id = rowId)
                try {
                    val coordinator = syncCoordinator
                        ?: throw IllegalStateException("Firebase sync is not ready")
                    coordinator.publishGuestForm(saved)
                } catch (e: CancellationException) {
                    repository.deleteGuestForm(saved)
                    throw e
                } catch (e: Exception) {
                    repository.deleteGuestForm(saved)
                    throw e
                }
                withContext(Dispatchers.Main) { onCreated(saved) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Failed to create guest form: ${e.message}")
                _syncError.value = "Failed to create guest form: ${e.message}"
            }
        }
    }

    /**
     * Rewrites the parameters of an OPEN form and republishes it. Aborts if the row has already
     * left OPEN (artist submit racing the admin save). [allowMultipleResponses] stays as stored.
     */
    fun updateGuestFormParameters(
        form: GuestForm,
        venueName: String,
        eventName: String,
        eventDateMillis: Long,
        artistName: String,
        offeredAccessIds: Set<String>,
        accessMaxRequests: Map<String, Int> = emptyMap(),
        maxGuests: Int,
        expiryMode: GuestFormExpiry,
        manualExpiryMillis: Long,
        showInstitutionLogo: Boolean,
        institutionLogoShape: GuestFormLogoShape = GuestFormLogoShape.ROUNDED,
        institutionLogoInvert: Boolean = false,
        guestLogoDataUri: String,
        guestLogoShape: GuestFormLogoShape = GuestFormLogoShape.ROUNDED,
        guestLogoInvert: Boolean = false,
        askEmail: Boolean = true,
        askPhone: Boolean = true,
        prefillEmail: String,
        prefillPhone: String,
        fieldLabels: Map<String, String> = emptyMap(),
        onUpdated: () -> Unit = {},
    ) {
        if (!isGuestFormFeaturesEnabled()) return
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating a guest form")) return@launch
                val current = repository.getGuestFormByFormIdAndOrg(form.formId, form.firebaseOrgId)
                    ?: repository.getGuestFormByFormId(form.formId)
                    ?: form
                if (current.statusValue != GuestFormStatus.OPEN) {
                    _syncError.value = "This form is no longer open and cannot be edited"
                    return@launch
                }
                val now = System.currentTimeMillis()
                val cappedMaxGuests = maxGuests.coerceIn(1, GuestForm.MAX_GUESTS_LIMIT)
                val updated = current.copy(
                    venueName = venueName.trim(),
                    eventName = eventName.trim(),
                    eventDateMillis = eventDateMillis,
                    artistName = artistName.trim(),
                    offeredAccessIds = GuestFormOfferedAccessCodec.encode(
                        VenueAccessCatalog.resolve(
                            _temporaryGuestVenueAccesses.value,
                            offeredAccessIds.filter { it.isNotBlank() }.toSet(),
                        ),
                        accessMaxRequests,
                        cappedMaxGuests,
                    ),
                    maxGuests = cappedMaxGuests,
                    expiryMode = expiryMode.name,
                    expiresAtMillis = resolveGuestFormExpiry(expiryMode, eventDateMillis, manualExpiryMillis),
                    showInstitutionLogo = showInstitutionLogo,
                    institutionLogoDataUri = if (showInstitutionLogo) {
                        GuestFormLogoCodec.fitForFirestore(
                            settingsManagerCached?.getInstitutionLogoPng().orEmpty(),
                        )
                    } else {
                        ""
                    },
                    institutionLogoShape = institutionLogoShape.name,
                    institutionLogoInvert = institutionLogoInvert,
                    guestLogoDataUri = GuestFormLogoCodec.fitForFirestore(guestLogoDataUri),
                    guestLogoShape = guestLogoShape.name,
                    guestLogoInvert = guestLogoInvert,
                    askEmail = askEmail,
                    askPhone = askPhone,
                    prefillEmail = if (askEmail) prefillEmail.trim() else "",
                    prefillPhone = if (askPhone) prefillPhone.trim() else "",
                    fieldLabelsJson = GuestFormFieldLabelsCodec.encode(fieldLabels),
                    lastModified = now,
                )
                if (updated.wouldBeClosedOnPublicPage(now)) {
                    _syncError.value =
                        "This form would already be closed. Choose a later event date or expiry."
                    return@launch
                }
                repository.updateGuestForm(updated)
                syncCoordinator?.afterGuestFormSaved(updated)
                withContext(Dispatchers.Main) { onUpdated() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Failed to update guest form: ${e.message}")
                _syncError.value = "Failed to update guest form: ${e.message}"
            }
        }
    }

    /**
     * Admin close of an OPEN form: the public link dies immediately. Multi-response children
     * are left as-is so pending answers can still be reviewed on the guest list.
     */
    fun expireGuestForm(form: GuestForm) {
        if (!isGuestFormFeaturesEnabled()) return
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("closing a guest form")) return@launch
                val current = repository.getGuestFormByFormIdAndOrg(form.formId, form.firebaseOrgId)
                    ?: repository.getGuestFormByFormId(form.formId)
                    ?: form
                if (current.statusValue != GuestFormStatus.OPEN) return@launch
                markGuestFormExpired(current, System.currentTimeMillis())
            } catch (e: Exception) {
                println("Failed to close guest form: ${e.message}")
                _syncError.value = "Failed to update guest form: ${e.message}"
            }
        }
    }

    /**
     * Turns a reviewed answer into real temporary guests. [people] is passed in rather than read
     * from the form so an admin can edit the list before accepting it. An answer from the portal
     * takes the address and phone of its invite template, so the people join the same list, and
     * is refused (false) when it would go past a limit of the event.
     */
    fun acceptGuestForm(
        form: GuestForm,
        people: List<ManualTemporaryGuestEntry>,
        contactEmail: String,
        emergencyPhone: String,
        comments: String,
        reviewedBy: String = "",
    ): Boolean {
        if (!isGuestFormFeaturesEnabled()) return false
        val batch = guestFormAcceptBatch(form, people, contactEmail, emergencyPhone, comments, _guests.value) ?: return false
        addTemporaryGuestBatch(batch)
        closeGuestForm(form, GuestFormStatus.ACCEPTED, reviewedBy)
        return true
    }

    /**
     * The guests accepting [form] adds, or null when nobody is left or a portal answer would go
     * past a limit of its invite. [guests] is the guest list the limits are counted on.
     */
    private fun guestFormAcceptBatch(
        form: GuestForm,
        people: List<ManualTemporaryGuestEntry>,
        contactEmail: String,
        emergencyPhone: String,
        comments: String,
        guests: List<Guest>,
    ): ManualTemporaryGuestBatch? {
        val entries = people.map { it.copy(name = it.name.trim()) }.filter { it.name.isNotEmpty() }
        if (entries.isEmpty()) return null
        val template = portalInviteTemplateOf(form)
        if (template != null) {
            val fits = PortalInvites.canAccept(
                template, form, portalInviteBatch(template, guests), emptyList(), entries.map { it.name to it.accessIds },
            )
            if (!fits) return null
        }
        return ManualTemporaryGuestBatch(
            eventDateMillis = form.eventDateMillis,
            artistName = form.artistName,
            emergencyContactPhone = (template?.prefillPhone ?: emergencyPhone).trim(),
            comments = comments.trim(),
            guests = entries,
            venueName = form.venueName,
            contactEmail = (template?.prefillEmail ?: contactEmail).trim(),
        )
    }

    /** The portal invite template a portal answer belongs to, or null for any other form. */
    fun portalInviteTemplateOf(form: GuestForm): GuestForm? {
        if (!form.isPortalInvite || form.parentFormId.isBlank()) return null
        return _guestForms.value.firstOrNull { it.formId == form.parentFormId && it.isPortalInvite }
    }

    /** Guests already on the list of [template] (same list key and contact address). */
    fun portalInviteBatch(template: GuestForm): List<Guest> = portalInviteBatch(template, _guests.value)

    private fun portalInviteBatch(template: GuestForm, guests: List<Guest>): List<Guest> {
        val key = PortalInvites.listKey(template)
        val address = template.prefillEmail.trim().lowercase()
        return guests.filter {
            it.isTemporaryGuest && it.temporaryBatchKey() == key && it.temporaryContactEmail.trim().lowercase() == address
        }
    }

    /**
     * A REMOVE answer from the portal: takes off the list the guests whose entry was not used and
     * returns the names kept (entry used). The answer is closed as accepted.
     */
    fun acceptGuestFormRemoval(form: GuestForm, reviewedBy: String = ""): List<String> {
        // Its list is gone: nothing to remove, the answer is refused so it leaves the review.
        val template = portalInviteTemplateOf(form) ?: run {
            closeGuestForm(form, GuestFormStatus.REJECTED, reviewedBy)
            return emptyList()
        }
        val (remove, kept) = PortalInvites.removalTargets(form, portalInviteBatch(template))
        remove.forEach { deleteGuest(it) }
        closeGuestForm(form, GuestFormStatus.ACCEPTED, reviewedBy)
        return kept.map { "${it.name} ${it.lastNameAbbreviation}".trim() }
    }

    /** Upcoming lists of [address], each with its invite template if one exists. */
    fun portalInviteLists(address: String): List<PortalInviteList> =
        PortalInvites.upcomingLists(_guests.value, _guestForms.value, address, System.currentTimeMillis(), dateChangeOffsetHours())

    /** The synced day-change offset (institution setting): where the event day ends. */
    fun dateChangeOffsetHours(): Int = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0

    /** Accesses the admin may offer for an event at [venueName]. */
    fun portalInviteAccessesFor(venueName: String): List<VenueAccess> =
        _temporaryGuestVenueAccesses.value.filter { it.venueName.trim().equals(venueName.trim(), ignoreCase = true) }

    /**
     * Opens (or updates) the invites of one event for the portal account [portalUid]. A new template
     * is published like a guest form; an existing one keeps its id.
     */
    suspend fun openPortalInvites(
        contactEmail: String,
        portalUid: String,
        eventDateMillis: Long,
        venueName: String,
        artistName: String,
        maxGuests: Int,
        accessLimits: Map<String, Int>,
        emergencyPhone: String,
    ): GuestForm? {
        if (!isGuestFormFeaturesEnabled() || portalUid.isBlank() || contactEmail.isBlank()) return null
        if (rejectIfCrudSoftLocked("opening portal invites")) return null
        val orgId = resolveActiveFirebaseOrgIdForWrites().trim()
        if (orgId.isBlank()) return null
        val now = System.currentTimeMillis()
        val probe = GuestForm(formId = "", eventDateMillis = eventDateMillis, venueName = venueName, artistName = artistName)
        val existing = _guestForms.value.firstOrNull {
            it.isPortalInvite && it.parentFormId.isBlank() && it.portalUid == portalUid &&
                PortalInvites.listKey(it) == PortalInvites.listKey(probe)
        }
        val form = PortalInvites.template(
            existing = existing,
            formId = NanoIdGenerator.generateGuestFormId(),
            contactEmail = contactEmail,
            portalUid = portalUid,
            eventDateMillis = eventDateMillis,
            venueName = venueName,
            artistName = artistName,
            maxGuests = maxGuests,
            accessLimits = accessLimits,
            accesses = portalInviteAccessesFor(venueName),
            emergencyPhone = emergencyPhone,
            now = now,
            offsetHours = dateChangeOffsetHours(),
        ).copy(firebaseOrgId = orgId)
        return try {
            if (existing == null) {
                val rowId = repository.insertGuestForm(form)
                val saved = form.copy(id = rowId)
                val coordinator = syncCoordinator ?: throw IllegalStateException("Firebase sync is not ready")
                try {
                    coordinator.publishGuestForm(saved)
                } catch (e: Exception) {
                    repository.deleteGuestForm(saved)
                    throw e
                }
                saved
            } else {
                repository.updateGuestForm(form)
                syncCoordinator?.afterGuestFormSaved(form)
                form
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Failed to open portal invites: ${e.message}")
            _syncError.value = "Failed to open invites: ${e.message}"
            null
        }
    }

    // region Guest list access (spec guest list access §6.1)

    /**
     * Rows that carry a holder's grants: the profile itself, or for a list contact every row of
     * its list account, so a grant survives the deletion of any one guest and shows from each.
     */
    private fun guestListRows(holder: PortalHolder, guests: List<Guest>): List<Guest> {
        val self = guests.firstOrNull { it.nanoId == holder.id } ?: return emptyList()
        if (!self.isTemporaryGuest || self.portalUid.isBlank()) return listOf(self)
        return guests.filter { it.isTemporaryGuest && it.portalUid == self.portalUid }
    }

    /** The grants a profile carries, as stored (current and history). */
    fun guestListGrantsOf(holder: PortalHolder): String = when (holder.kind) {
        PortalHolderKind.VOLUNTEER -> volunteers.value.firstOrNull { it.id == holder.id }?.guestListGrantsJson.orEmpty()
        PortalHolderKind.GUEST -> com.eventmanager.app.portal.GuestListGrants.merge(guestListRows(holder, _guests.value).map { it.guestListGrantsJson })
    }

    private fun guestListActor(): String =
        com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserEmail().orEmpty().trim()

    /**
     * Gives [holder] the whole temporary guest list of one date ([untilMillis] null), a period, or
     * without end; [venueName] empty = every venue. False when the period ends before it starts.
     */
    suspend fun grantGuestListAccess(
        holder: PortalHolder,
        fromMillis: Long,
        untilMillis: Long?,
        unlimited: Boolean,
        venueName: String,
    ): Boolean {
        val grant = com.eventmanager.app.portal.GuestListGrants.newGrant(
            id = NanoIdGenerator.generateGuestFormId(),
            fromMillis = fromMillis,
            untilMillis = untilMillis,
            unlimited = unlimited,
            venueName = venueName,
            by = guestListActor(),
            at = System.currentTimeMillis(),
        ) ?: return false
        return saveGuestListGrants(holder) { com.eventmanager.app.portal.GuestListGrants.add(it, grant) }
    }

    /** Jobs and shift types of the volunteer's org (the active org when the row has none). */
    private fun shiftScopeOf(volunteer: Volunteer): Pair<List<Job>, List<JobTypeConfig>> {
        val orgId = volunteer.firebaseOrgId.ifBlank { resolveActiveFirebaseOrgIdForWrites() }
        val jobs = com.eventmanager.app.portal.GuestListHolderGrants.jobsOfOrg(orgId, _jobs.value)
            .filter { it.volunteerId == volunteer.id }
        return jobs to com.eventmanager.app.portal.GuestListHolderGrants.configsOfOrg(orgId, _jobTypeConfigs.value)
    }

    /** Active shift grants of a volunteer, each with the name of its shift type. */
    fun shiftGuestListGrantsOf(holder: PortalHolder): List<Pair<com.eventmanager.app.portal.GuestListGrant, String>> {
        if (holder.kind != PortalHolderKind.VOLUNTEER) return emptyList()
        val volunteer = volunteers.value.firstOrNull { it.id == holder.id } ?: return emptyList()
        val (jobs, configs) = shiftScopeOf(volunteer)
        val offset = dateChangeOffsetHours()
        val now = System.currentTimeMillis()
        return com.eventmanager.app.portal.ShiftGuestListGrants
            .of(jobs, configs, volunteer.guestListGrantsJson)
            .filter { it.isActive(now, offset) }
            .sortedBy { it.eventDateMillis }
            .mapNotNull { g ->
                com.eventmanager.app.portal.ShiftGuestListGrants.typeNameOf(g, jobs)?.let { g to it }
            }
    }

    /**
     * Shift grants of a volunteer that were removed, still tied to an existing job. The period is
     * recomputed from the job and its type; the stored day is the fallback.
     */
    fun revokedShiftGuestListGrantsOf(holder: PortalHolder): List<Pair<com.eventmanager.app.portal.GuestListGrant, String>> {
        if (holder.kind != PortalHolderKind.VOLUNTEER) return emptyList()
        val volunteer = volunteers.value.firstOrNull { it.id == holder.id } ?: return emptyList()
        val (jobs, configs) = shiftScopeOf(volunteer)
        // An empty list of revocations gives every shift grant, revoked or not.
        val computed = com.eventmanager.app.portal.ShiftGuestListGrants
            .of(jobs, configs, "").associateBy { it.id }
        return com.eventmanager.app.portal.GuestListGrants.decode(volunteer.guestListGrantsJson)
            .filter { it.id.startsWith(com.eventmanager.app.portal.SHIFT_GRANT_PREFIX) && it.revokedAt != 0L }
            .mapNotNull { g ->
                val name = com.eventmanager.app.portal.ShiftGuestListGrants.typeNameOf(g, jobs) ?: return@mapNotNull null
                val full = computed[g.id]?.copy(revokedAt = g.revokedAt, revokedBy = g.revokedBy, grantedAt = g.grantedAt, grantedBy = g.grantedBy) ?: g
                full to name
            }
    }

    /** Removes the access a shift gives (a volunteer only); other shifts stay active. */
    suspend fun revokeShiftGuestListAccess(holder: PortalHolder, jobNanoId: String, shiftDayMillis: Long): Boolean {
        if (holder.kind != PortalHolderKind.VOLUNTEER) return false
        return saveGuestListGrants(holder) {
            com.eventmanager.app.portal.GuestListGrants.revokeShift(it, jobNanoId, shiftDayMillis, guestListActor(), System.currentTimeMillis())
        }
    }

    suspend fun revokeGuestListAccess(holder: PortalHolder, grantId: String): Boolean =
        saveGuestListGrants(holder) {
            com.eventmanager.app.portal.GuestListGrants.revoke(it, grantId, guestListActor(), System.currentTimeMillis())
        }

    private suspend fun saveGuestListGrants(holder: PortalHolder, change: (String) -> String): Boolean {
        if (rejectIfCrudSoftLocked("changing guest list access")) return false
        val now = System.currentTimeMillis()
        return try {
            when (holder.kind) {
                PortalHolderKind.VOLUNTEER -> {
                    val v = repository.getVolunteerById(holder.id) ?: return false
                    val saved = tagVolunteerWithActiveOrg(v.copy(guestListGrantsJson = change(v.guestListGrantsJson), lastModified = maxOf(now, v.lastModified + 1)))
                    repository.updateVolunteer(saved)
                    syncCoordinator?.afterVolunteerSaved(saved)
                }
                PortalHolderKind.GUEST -> {
                    val rows = guestListRows(holder, repository.getAllGuestsOnce())
                    if (rows.isEmpty()) return false
                    // Every row starts from the merged list, so all rows of the account agree.
                    val merged = com.eventmanager.app.portal.GuestListGrants.merge(rows.map { it.guestListGrantsJson })
                    val next = change(merged)
                    for (g in rows) {
                        val saved = tagGuestWithActiveOrg(g.copy(guestListGrantsJson = next, lastModified = maxOf(now, g.lastModified + 1)))
                        repository.updateGuest(saved)
                        syncCoordinator?.afterGuestSaved(saved)
                    }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Failed to save guest list access: ${e.message}")
            _syncError.value = "Failed to save guest list access: ${e.message}"
            false
        }
    }

    // endregion

    /** Stops the invites of one event; answers already sent stay to review. */
    fun closePortalInvites(template: GuestForm) {
        if (template.statusValue != GuestFormStatus.OPEN) return
        closeGuestForm(template, GuestFormStatus.EXPIRED, "")
    }

    fun rejectGuestForm(form: GuestForm, reviewedBy: String = "") {
        if (!isGuestFormFeaturesEnabled()) return
        closeGuestForm(form, GuestFormStatus.REJECTED, reviewedBy)
    }

    private suspend fun markGuestFormExpired(form: GuestForm, now: Long) {
        val expired = form.copy(
            status = GuestFormStatus.EXPIRED.name,
            institutionLogoDataUri = "",
            guestLogoDataUri = "",
            lastModified = now,
        )
        repository.updateGuestForm(expired)
        syncCoordinator?.afterGuestFormSaved(expired)
    }

    /**
     * Settles a form. The per-form artist logo is dropped at the same time: it has done its job
     * and a base64 image kept on every past form would grow the document store for nothing.
     */
    private fun closeGuestForm(form: GuestForm, status: GuestFormStatus, reviewedBy: String) {
        viewModelScope.launch {
            try {
                saveGuestForm(closedGuestForm(form, status, reviewedBy, System.currentTimeMillis()))
            } catch (e: Exception) {
                println("Failed to close guest form: ${e.message}")
                _syncError.value = "Failed to update guest form: ${e.message}"
            }
        }
    }

    private fun closedGuestForm(form: GuestForm, status: GuestFormStatus, reviewedBy: String, now: Long): GuestForm =
        form.copy(
            status = status.name,
            reviewedAt = now,
            reviewedBy = reviewedBy.trim(),
            institutionLogoDataUri = "",
            guestLogoDataUri = "",
            lastModified = now,
        )

    private suspend fun saveGuestForm(form: GuestForm) {
        repository.updateGuestForm(form)
        syncCoordinator?.afterGuestFormSaved(form)
    }

    fun deleteGuestForm(form: GuestForm) {
        viewModelScope.launch {
            try {
                deleteGuestFormCascade(form)
            } catch (e: Exception) {
                println("Failed to delete guest form: ${e.message}")
                _syncError.value = "Failed to delete guest form: ${e.message}"
            }
        }
    }

    /**
     * Deletes a form and, for multi-response templates, every child response that still points
     * at it — otherwise accept/reject leftovers would linger after the share link is gone.
     * @return formIds that were removed (template + any cascaded children).
     */
    private suspend fun deleteGuestFormCascade(form: GuestForm): Set<String> {
        val deleted = linkedSetOf<String>()
        if (form.allowMultipleResponses && form.parentFormId.isBlank()) {
            repository.getGuestFormsByParentFormId(form.formId).forEach { child ->
                repository.deleteGuestForm(child)
                syncCoordinator?.afterGuestFormDeleted(child)
                deleted += child.formId
            }
        }
        repository.deleteGuestForm(form)
        syncCoordinator?.afterGuestFormDeleted(form)
        deleted += form.formId
        return deleted
    }

    /**
     * Pulls guest form documents from Firestore so a public PENDING_REVIEW answer shows up
     * even when live listeners missed it (desktop REST poller lag, echo edge cases).
     */
    fun refreshGuestFormsFromRemote() {
        if (!isGuestFormFeaturesEnabled()) return
        viewModelScope.launch {
            try {
                syncCoordinator?.pullGuestForms()
                sweepExpiredGuestForms()
            } catch (e: Exception) {
                println("Failed to refresh guest forms: ${e.message}")
            }
        }
    }

    /**
     * Marks past-deadline OPEN forms as expired, then deletes any form past the hard
     * retention window (event date + [GuestForm.MAX_DAYS_AFTER_EVENT] days) — including
     * forms that were never filled.
     */
    private fun sweepExpiredGuestForms() {
        if (!isGuestFormFeaturesEnabled()) return
        viewModelScope.launch {
            guestFormSweepMutex.withLock {
                try {
                    val now = System.currentTimeMillis()
                    val snapshot = _guestForms.value
                    val pastRetention = snapshot.filter { it.isPastHardRetention(now) }
                    // Templates first so cascade can still find local children before they are swept.
                    val deletedIds = linkedSetOf<String>()
                    pastRetention
                        .sortedByDescending { it.allowMultipleResponses && it.parentFormId.isBlank() }
                        .forEach { form ->
                            if (form.formId in deletedIds) return@forEach
                            deletedIds += deleteGuestFormCascade(form)
                        }
                    val retainedIds = deletedIds
                    snapshot
                        .filter { it.formId !in retainedIds && it.isExpiredAt(now) }
                        .forEach { form ->
                            markGuestFormExpired(form, now)
                        }
                } catch (e: Exception) {
                    println("Failed to sweep expired guest forms: ${e.message}")
                }
            }
        }
    }

    private fun publishTemporaryGuestSettings() {
        val enabled = isTemporaryGuestFeaturesEnabled()
        _temporaryGuestVenueAccesses.value = if (enabled) {
            settingsManagerCached?.getTemporaryGuestVenueAccesses().orEmpty()
        } else {
            emptyList()
        }
        _temporaryGuestCreditsEnabled.value =
            enabled && settingsManagerCached?.isTemporaryGuestCreditsEnabled() == true
    }

    fun addTemporaryGuestVenueAccess(venueName: String, name: String) {
        val settings = settingsManagerCached ?: return
        if (!isTemporaryGuestFeaturesEnabled()) return
        val current = settings.getTemporaryGuestVenueAccesses()
        val updated = VenueAccessCatalog.add(current, venueName, name)
        if (updated == current) return
        settings.saveTemporaryGuestVenueAccesses(updated)
        publishTemporaryGuestSettings()
        backupInstitutionSettingsToSheets()
    }

    /**
     * Also strips the access from every temporary guest that held it, so a removed access cannot
     * linger as an unresolvable ID on a guest record.
     */
    fun removeTemporaryGuestVenueAccess(accessId: String) {
        val settings = settingsManagerCached ?: return
        if (!isTemporaryGuestFeaturesEnabled()) return
        settings.saveTemporaryGuestVenueAccesses(
            VenueAccessCatalog.removeById(settings.getTemporaryGuestVenueAccesses(), accessId),
        )
        publishTemporaryGuestSettings()
        backupInstitutionSettingsToSheets()
        viewModelScope.launch {
            val stale = _guests.value.filter {
                it.isTemporaryGuest && it.temporaryAccessIdSet().contains(accessId)
            }
            stale.forEach { guest ->
                updateGuest(
                    guest.copy(
                        temporaryAccessIds = encodeTemporaryAccessIds(
                            guest.temporaryAccessIdSet() - accessId,
                        ),
                    ),
                )
            }
        }
    }

    fun setTemporaryGuestCreditsEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (!isTemporaryGuestFeaturesEnabled()) return
        settings.setTemporaryGuestCreditsEnabled(enabled)
        publishTemporaryGuestSettings()
        backupInstitutionSettingsToSheets()
    }

    /**
     * Consumes a temporary guest's single entry. Idempotent, so two doors validating the same QR
     * at once cannot double-count, and the guest drops off the day list either way. A validation
     * made here is also kept in the entries record, found [via] the scan or the list.
     */
    fun validateTemporaryGuestEntry(
        guest: Guest,
        validatedBy: String = "",
        via: com.eventmanager.app.data.models.EntryVia = com.eventmanager.app.data.models.EntryVia.GUEST_LIST,
    ) {
        if (!isTemporaryGuestFeaturesEnabled()) return
        val entryId = com.eventmanager.app.data.utils.NanoIdGenerator.generateEntryId()
        viewModelScope.launch {
            try {
                val current = repository.getGuestByNanoId(guest.nanoId) ?: guest
                if (!current.isTemporaryGuest || current.temporaryEntryValidated) return@launch
                val validated = current.copy(
                    temporaryEntryValidatedAt = System.currentTimeMillis(),
                    temporaryEntryValidatedBy = validatedBy,
                    lastModified = System.currentTimeMillis(),
                )
                repository.updateGuest(validated)
                recordEntry(com.eventmanager.app.data.entries.temporaryGuestEntry(validated, via), entryId)
                syncCoordinator?.afterGuestSaved(validated)
                withContext(Dispatchers.Main) { refreshGuestData() }
            } catch (e: Exception) {
                println("Failed to validate temporary guest entry: ${e.message}")
                _syncError.value = "Failed to validate entry: ${e.message}"
            }
        }
    }

    /**
     * Every temporary guest invited by the same artist for the same date and venue, ordered by
     * name. This is the unit an artist mail covers.
     */
    fun temporaryGuestBatch(guest: Guest): List<Guest> {
        if (!guest.isTemporaryGuest) return listOf(guest)
        val key = guest.temporaryBatchKey()
        return _guests.value
            .filter { it.isTemporaryGuest && it.temporaryBatchKey() == key }
            .sortedBy { it.name.lowercase() }
            .ifEmpty { listOf(guest) }
    }

    /** Persists the artist's mail address on the whole batch, so it is asked only once. */
    fun setTemporaryGuestBatchContactEmail(guest: Guest, email: String) {
        if (!isTemporaryGuestFeaturesEnabled()) return
        val trimmed = email.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            temporaryGuestBatch(guest)
                .filter { it.temporaryContactEmail != trimmed }
                .forEach { updateGuest(it.copy(temporaryContactEmail = trimmed)) }
        }
    }

    // Background sync job
    private var backgroundSyncJob: kotlinx.coroutines.Job? = null
    private var sheetsMirrorJob: kotlinx.coroutines.Job? = null
    private var remoteRepositoryRefreshJob: kotlinx.coroutines.Job? = null

    fun restartSheetsMirrorSchedule() {
        sheetsMirrorJob?.cancel()
        sheetsMirrorJob = null
        if (RequiredUpdateLock.isEngaged) return
        sheetsMirrorJob = sheetsMirrorExporterOrNull()?.startScheduled(viewModelScope)
    }

    /**
     * Coalesce live Firestore document bursts into a single UI refresh.
     * Room Flows already update lists; this is a safety net after Rapid snapshot storms.
     * Does not restart the Sheets mirror (that belongs to org switch / migration / manual sync).
     */
    private fun scheduleCoalescedRemoteRepositoryRefresh() {
        remoteRepositoryRefreshJob?.cancel()
        remoteRepositoryRefreshJob = viewModelScope.launch {
            delay(350)
            withContext(Dispatchers.Main) { refreshAllData() }
            refreshFirebaseSyncStatus()
        }
    }

    // Update check state
    private val _updateCheckState = MutableStateFlow<UpdateCheckResult?>(null)
    val updateCheckState: StateFlow<UpdateCheckResult?> = _updateCheckState.asStateFlow()

    private val updateChecker: UpdateChecker? = platformContext?.let { UpdateChecker(it) }
    /** Declared before init, which starts the checks. */
    private var updateCheckLoopJob: kotlinx.coroutines.Job? = null
    
    // Update download state
    private val _updateDownloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val updateDownloadState: StateFlow<DownloadState> = _updateDownloadState.asStateFlow()
    
    private val updateDownloader: UpdateDownloader? = platformContext?.let { UpdateDownloader(it) }

    /** Declared before [init], which registers it: Firebase signed out, by whatever path. */
    private val workspaceSignOutListener: () -> Unit = { forgetWorkspaceSession() }

    init {
        com.eventmanager.app.data.remote.FirebaseAuthBridge.addSignOutListener(workspaceSignOutListener)
        // Before any sync: an outdated version must learn of a mandatory update as early as possible.
        startUpdateChecks()
        loadData()
        startBackgroundSync()
        loadLastSyncTime()
        viewModelScope.launch { refreshFirebaseSyncStatus() }
        // Clean up any existing duplicates in the database
        cleanupDuplicates()
        // A space turned on or off on another device: the Sheets background sync writes it
        // without a full refresh, so the spaces follow this signal on every sync path.
        viewModelScope.launch {
            SettingsManager.remoteInstitutionSettingsRevision.collect {
                publishEnabledSpaces()
                publishPhotoBoothSettings()
                publishOnboardingSettings()
            }
        }
        // Ensure volunteer activity is calculated after initial data load
        viewModelScope.launch {
            delay(800) // Small delay to ensure all data is loaded
            updateVolunteerActivityFromCurrentJobs()
        }
        viewModelScope.launch {
            delay(1200)
            // Repeats so shifts reaching their day, and shifts removed through sync, are settled
            // without waiting for the next app start.
            while (isActive) {
                if (!RequiredUpdateLock.isEngaged) runCatching { evaluatePendingShiftCreditsIfNeeded() }
                    .onFailure { println("Shift credit evaluation failed: ${it.message}") }
                delay(SHIFT_CREDIT_EVALUATION_MS)
            }
        }
        viewModelScope.launch {
            delay(2500)
            ensurePhotoRequestLoop()
        }
        viewModelScope.launch {
            delay(3500)
            while (isActive) {
                runCatching { ensureVolunteerPortalService() }
                runCatching { ensureOnboardingService() }
                // Also the clock of the announcements: a card leaves after its keep time, the list at day change.
                runCatching { ensureAnnouncementFeed() }
                runCatching { refreshAnnouncementInbox() }
                // Follows the organisations and moves to the next night at the date change.
                runCatching { entriesRecorder.refresh() }
                // Entries past "Conserver les entrées": once a night, from an admin device.
                try { applyEntriesRetention() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { println("Entries retention failed: ${e.message}") }
                delay(VOLUNTEER_PORTAL_CHECK_MS)
            }
        }
        com.eventmanager.app.email.SiteMailRelay.install { siteMailTarget() }
        platformContext?.let { ctx ->
            val sm = SettingsManager(ctx)
            val savedVenue = sm.getPeopleCounterSelectedVenueId()
            if (savedVenue > 0L) {
                _peopleCounterSelectedVenueId.value = savedVenue
            }
            _peopleCounterPriority.value = sm.isPeopleCounterPriority(_peopleCounterSelectedVenueId.value)
        }
    }

    /**
     * Manually trigger an update check against the remote manifest.
     * Result is exposed via [updateCheckState].
     */
    fun checkForAppUpdates() {
        val checker = updateChecker ?: return
        viewModelScope.launch {
            // A mandatory update stays on screen: a manual check must not clear it.
            if (!RequiredUpdateLock.isEngaged) _updateCheckState.value = null
            val result = checker.checkForUpdates()
            if (RequiredUpdateLock.isEngaged && !isRequiredUpdate(result)) return@launch
            _updateCheckState.value = result
            if (isRequiredUpdate(result)) pauseForRequiredUpdate()
        }
    }

    /**
     * First check at once, then every [UPDATE_RECHECK_MS] while the app stays open, so a device
     * left on any screen learns about a mandatory release. A later optional update is not shown
     * again by itself (only at the next launch or from Settings); a mandatory one always is.
     */
    fun startUpdateChecks() {
        if (updateCheckLoopJob?.isActive == true) return
        val checker = updateChecker ?: return
        updateCheckLoopJob = viewModelScope.launch {
            checkForAppUpdates()
            while (isActive) {
                delay(UPDATE_RECHECK_MS)
                if (RequiredUpdateLock.isEngaged) continue
                val result = runCatching { checker.checkForUpdates() }.getOrNull() ?: continue
                if (isRequiredUpdate(result)) {
                    _updateCheckState.value = result
                    pauseForRequiredUpdate()
                }
            }
        }
    }

    private fun isRequiredUpdate(result: UpdateCheckResult?): Boolean =
        result is UpdateCheckResult.UpdateAvailable && result.isRequired

    /**
     * An outdated version must not change anything (shared data, portal pages, Sheets): stops every
     * background writer and engages [RequiredUpdateLock], which refuses the remaining writes.
     */
    private fun pauseForRequiredUpdate() {
        RequiredUpdateLock.engage()
        syncCoordinator?.stopBackgroundRemoteSync()
        backgroundSyncJob?.cancel()
        backgroundSyncJob = null
        sheetsMirrorJob?.cancel()
        sheetsMirrorJob = null
        photoRequestLoopJob?.cancel()
        volunteerPortalService?.stop()
        volunteerPortalService = null
        volunteerPortalServiceOrg = ""
        bindSignupForms(null)
        // The Intégration board keeps listening so it stays readable; the gateway refuses its writes.
    }
    
    /**
     * Download an update APK from the given URL.
     * Progress is exposed via [updateDownloadState].
     */
    fun downloadUpdate(downloadUrl: String) {
        val downloader = updateDownloader ?: return
        viewModelScope.launch {
            downloader.downloadUpdate(downloadUrl).collect { state ->
                _updateDownloadState.value = state
            }
        }
    }
    
    /** After a failed download, back to the update offer so it can be tried again. */
    fun resetUpdateDownload() {
        if (_updateDownloadState.value is DownloadState.Error) _updateDownloadState.value = DownloadState.Idle
    }

    /**
     * Install a downloaded APK file.
     */
    fun installUpdate(filePath: String) {
        updateDownloader?.installUpdate(filePath)
    }
    
    override fun onCleared() {
        super.onCleared()
        com.eventmanager.app.data.remote.FirebaseAuthBridge.removeSignOutListener(workspaceSignOutListener)
        // The app is going away: no booth photo outlives it.
        if (photoBoothSessionHolderLazy.isInitialized()) photoBoothSessionHolder.endSessionOnQuit()
        com.eventmanager.app.email.SiteMailRelay.install(null)
        volunteerPortalService?.stop()
        volunteerPortalService = null
        stopOnboardingService()
        backgroundSyncJob?.cancel()
        backgroundSyncJob = null
        sheetsMirrorJob?.cancel()
        sheetsMirrorJob = null
        println("ViewModel cleared - background sync stopped")
    }

    private fun loadLastSyncTime() {
        platformContext?.let { ctx ->
            val settingsManager = SettingsManager(ctx)
            _lastSyncTime.value = settingsManager.getLastSyncTime()
        }
    }

    private suspend fun refreshFirebaseSyncStatus() {
        if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) return
        _firebaseSyncStatus.value = syncCoordinator?.snapshotFirebaseSyncStatus()
            ?: FirebaseSyncStatus.offline()
    }

    /**
     * When Firestore listeners are LIVE, automatic tab/page pulls are redundant.
     * Manual sync (pill, settings) still runs.
     */
    private fun skipAutomaticFirebasePull(): Boolean =
        syncCoordinator?.isFirebaseLiveListenerSyncActive() == true

    private fun startBackgroundSync() {
        platformContext?.let { ctx ->
            val settingsManager = SettingsManager(ctx)
            backgroundSyncJob?.cancel()

            when (settingsManager.getBackendType()) {
                BackendType.FIREBASE -> {
                    println("Starting Firebase live sync (listeners)")
                    viewModelScope.launch {
                        val auth = com.eventmanager.app.data.remote.createFirebaseAuthService(ctx)
                        auth.restoreSession()
                        when (val repair = syncCoordinator?.repairFirebaseActiveOrgIfNeeded()) {
                            is com.eventmanager.app.data.remote.FirebaseOrgRepairResult.Recovered -> {
                                repository.clearAllData()
                                syncCoordinator?.performStartupSync()
                            }
                            is com.eventmanager.app.data.remote.FirebaseOrgRepairResult.Blocked -> {
                                showSyncErrorIfNotSuppressed(repair.message)
                            }
                            else -> Unit
                        }
                        syncCoordinator?.startBackgroundRemoteSync(viewModelScope)
                        if (FirestoreRealtimeCapability.deferStartupPullToBackgroundJob()) {
                            syncCoordinator?.performStartupSync()
                        }
                        restartSheetsMirrorSchedule()
                        refreshFirebaseSyncStatus()
                        withContext(Dispatchers.Main) { refreshAllData() }
                    }
                }
                BackendType.SHEETS -> {
                    // Prefer SheetsRemoteBackend timer so interval/enable flags stay in one place
                    val coordinator = syncCoordinator
                    if (coordinator != null) {
                        println("Starting Sheets background sync via SyncCoordinator")
                        coordinator.startBackgroundRemoteSync(viewModelScope)
                    } else {
                        val syncInterval = settingsManager.getSyncInterval()
                        println("Starting background sync with interval: $syncInterval minutes")
                        backgroundSyncJob = viewModelScope.launch {
                            while (true) {
                                try {
                                    delay(syncInterval * 60 * 1000L)
                                    if (isGoogleSheetsConfigured()) {
                                        performDifferentialFullSync()
                                    }
                                } catch (e: Exception) {
                                    println("Background sync error: ${e.message}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateSyncInterval() {
        platformContext?.let { ctx ->
            val settingsManager = SettingsManager(ctx)
            val syncInterval = settingsManager.getSyncInterval()
            
            println("Updating sync interval to $syncInterval minutes")
            
            // Cancel existing job and wait for it to complete
            backgroundSyncJob?.cancel()
            backgroundSyncJob = null
            
            // Start new job with updated interval
            startBackgroundSync()
        }
    }
    
    /**
     * Show sync error dialog if not suppressed
     */
    fun showSyncErrorIfNotSuppressed(errorMessage: String) {
        // Only show critical API errors, not local validation errors
        if (shouldShowSyncError(errorMessage) && 
            syncErrorManager?.shouldSuppressError() == false) {
            _syncError.value = errorMessage
            _showSyncErrorDialog.value = true
        } else if (!shouldShowSyncError(errorMessage)) {
            // Log non-critical errors but don't show dialog
            println("ℹ️ Non-critical sync error (not showing dialog): $errorMessage")
        }
    }
    
    /**
     * Dismiss sync error dialog
     */
    fun dismissSyncErrorDialog() {
        _showSyncErrorDialog.value = false
    }
    
    /**
     * Set "do not tell me again today" for sync errors
     */
    fun setSyncErrorSuppressedToday() {
        syncErrorManager?.setSuppressErrorToday()
    }

    // Track last update time to debounce volunteer activity updates
    private var lastVolunteerActivityUpdate = 0L
    private val volunteerActivityUpdateDebounceMs = 500L

    /** Hot-path logs only when debug mode is on — avoids string work in release. */
    private inline fun vmDebug(message: () -> String) {
        if (settingsManagerCached?.getDebugMode() == true) {
            AppLogger.d(VM_LOG_TAG, message())
        }
    }

    private fun loadData() {
        viewModelScope.launch {
            while (isActive) {
                try {
                    repository.getAllGuests().collect { guestList ->
                        // Full sync can emit dozens of Room updates; skip UI churn until refreshAllData.
                        if (_isSyncing.value) return@collect
                        val validatedGuests = mutableListOf<Guest>()
                        val guestsToFix = mutableListOf<Guest>()

                        withContext(Dispatchers.Default) {
                            for (guest in guestList) {
                                if (NanoIdGenerator.needsRegeneration(guest.nanoId)) {
                                    val newId = NanoIdGenerator.ensureValidNanoId(guest.nanoId, guest.name)
                                    vmDebug {
                                        "Fixed invalid NanoID for guest '${guest.name}': '${guest.nanoId}' → '$newId'"
                                    }
                                    val fixedGuest = guest.copy(nanoId = newId)
                                    validatedGuests.add(fixedGuest)
                                    guestsToFix.add(fixedGuest)
                                } else {
                                    validatedGuests.add(guest)
                                }
                            }
                        }

                        if (guestsToFix.isNotEmpty()) {
                            launch {
                                try {
                                    guestsToFix.forEach { fixedGuest ->
                                        repository.updateGuest(fixedGuest)
                                    }
                                    vmDebug { "Updated ${guestsToFix.size} guest(s) with fixed NanoIDs" }
                                    when {
                                        settingsManagerCached?.getBackendType() == BackendType.FIREBASE -> {
                                            guestsToFix.forEach { syncCoordinator?.afterGuestSaved(it) }
                                        }
                                        isGoogleSheetsConfigured() -> {
                                            try {
                                                twoWaySyncService?.backupGuestsToSheets()
                                                vmDebug {
                                                    "Synced guests including ${guestsToFix.size} fixed NanoIDs to Sheets"
                                                }
                                            } catch (e: Exception) {
                                                vmDebug { "Failed to sync fixed guest NanoIDs: ${e.message}" }
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    vmDebug { "Failed to update guests with fixed NanoIDs: ${e.message}" }
                                }
                            }
                        }

                        val nextGuests = withContext(Dispatchers.Default) {
                            removeDuplicateGuests(validatedGuests)
                        }
                        if (_guests.value != nextGuests) {
                            _guests.value = nextGuests
                        }
                    }
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    vmDebug { "Failed to load guests: ${e.message}" }
                    delay(1_000)
                }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllVolunteers().collect { volunteers ->
                    if (_isSyncing.value) return@collect
                    val validatedVolunteers = mutableListOf<Volunteer>()
                    val volunteersToFix = mutableListOf<Volunteer>()

                    withContext(Dispatchers.Default) {
                        for (volunteer in volunteers) {
                            if (NanoIdGenerator.needsRegeneration(volunteer.id)) {
                                val newId = NanoIdGenerator.ensureValidNanoId(volunteer.id, volunteer.name)
                                vmDebug {
                                    "Fixed invalid NanoID for volunteer '${volunteer.name}': '${volunteer.id}' → '$newId'"
                                }
                                val fixedVolunteer = volunteer.copy(id = newId)
                                validatedVolunteers.add(fixedVolunteer)
                                volunteersToFix.add(fixedVolunteer)
                            } else {
                                validatedVolunteers.add(volunteer)
                            }
                        }
                    }

                    if (volunteersToFix.isNotEmpty()) {
                        launch {
                            try {
                                volunteersToFix.forEach { fixedVolunteer ->
                                    repository.updateVolunteer(fixedVolunteer)
                                }
                                vmDebug { "Updated ${volunteersToFix.size} volunteer(s) with fixed NanoIDs" }
                                when {
                                    settingsManagerCached?.getBackendType() == BackendType.FIREBASE -> {
                                        volunteersToFix.forEach { syncCoordinator?.afterVolunteerSaved(it) }
                                    }
                                    isGoogleSheetsConfigured() -> {
                                        try {
                                            twoWaySyncService?.backupVolunteersToSheets()
                                            vmDebug {
                                                "Synced volunteers including ${volunteersToFix.size} fixed NanoIDs to Sheets"
                                            }
                                        } catch (e: Exception) {
                                            vmDebug { "Failed to sync fixed volunteer NanoIDs: ${e.message}" }
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                vmDebug { "Failed to update volunteers with fixed IDs: ${e.message}" }
                            }
                        }
                    }

                    val updatedVolunteers = withContext(Dispatchers.Default) {
                        removeDuplicateVolunteers(validatedVolunteers)
                    }
                    if (_volunteers.value != updatedVolunteers) {
                        vmDebug { "loadData volunteers UI: ${updatedVolunteers.size}" }
                        _volunteers.value = updatedVolunteers
                        debouncedUpdateVolunteerActivity()
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load volunteers: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllJobs().collect { jobs ->
                    if (_isSyncing.value) return@collect
                    val nextJobs = withContext(Dispatchers.Default) { removeDuplicateJobs(jobs) }
                    if (_jobs.value != nextJobs) {
                        _jobs.value = nextJobs
                        debouncedUpdateVolunteerActivity()
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load jobs: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllGuestForms().collect { forms ->
                    val next = forms.sortedByDescending { it.createdAt }
                    if (_guestForms.value != next) {
                        _guestForms.value = next
                        sweepExpiredGuestForms()
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load guest forms: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllJobTypeConfigs().collect { configs ->
                    if (_isSyncing.value) return@collect
                    val next = withContext(Dispatchers.Default) { removeDuplicateJobTypes(configs) }
                    if (_jobTypeConfigs.value != next) {
                        _jobTypeConfigs.value = next
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load job type configs: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllVenues().collect { venues ->
                    if (_isSyncing.value) return@collect
                    val next = withContext(Dispatchers.Default) { removeDuplicateVenues(venues) }
                    if (_venues.value != next) {
                        _venues.value = next
                        checkForNewAnnouncements(next)
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load venues: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                // Combined with the syncing flag so the latest rows are published when a sync ends,
                // even if the table did not change again after it.
                combine(repository.getAllCloakroomCards(), _isSyncing) { cards, syncing ->
                    if (syncing) null else cards
                }.collect { cards ->
                    if (cards == null) return@collect
                    if (_cloakroomCards.value != cards) {
                        _cloakroomCards.value = cards
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load cloakroom cards: ${e.message}" }
            }
        }
        viewModelScope.launch {
            try {
                repository.getAllSalesSheetItems().collect { items ->
                    if (_isSyncing.value) return@collect
                    val next = withContext(Dispatchers.Default) {
                        filterForVisibleOrg(items) { item -> item.firebaseOrgId }
                    }
                    if (_salesSheetItems.value != next) {
                        _salesSheetItems.value = next
                    }
                }
            } catch (e: Exception) {
                vmDebug { "Failed to load sales sheet items: ${e.message}" }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                try {
                    repository.getAllAccountTransfers().collect { transfers ->
                        if (_isSyncing.value) return@collect
                        val (visible, balances) = withContext(Dispatchers.Default) {
                            val scoped = filterForVisibleOrg(transfers) { it.firebaseOrgId }
                            scoped to AccountBalanceService.computeAllBalances(scoped)
                        }
                        if (_accountTransfers.value != visible) {
                            _accountTransfers.value = visible
                            _accountBalances.value = balances
                        }
                    }
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    vmDebug { "Failed to load account transfers: ${e.message}" }
                    delay(1_000)
                }
            }
        }
    }

    fun getVolunteerAccountBalance(volunteerId: String): Double =
        _accountBalances.value[AccountHolderKey(AccountHolderType.VOLUNTEER, volunteerId)] ?: 0.0

    fun getGuestAccountBalance(guestNanoId: String): Double =
        _accountBalances.value[AccountHolderKey(AccountHolderType.GUEST, guestNanoId)] ?: 0.0

    private suspend fun refreshAccountBalancesFromDb() {
        val transfers = filterForVisibleOrg(repository.getAllAccountTransfersOnce()) { it.firebaseOrgId }
        _accountTransfers.value = transfers
        _accountBalances.value = AccountBalanceService.computeAllBalances(transfers)
    }

    private suspend fun evaluatePendingShiftCreditsIfNeeded() {
        val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
        val created = accountCreditService.evaluatePendingShiftCredits(_jobTypeConfigs.value, offset)
        if (created.isNotEmpty()) {
            refreshAccountBalancesFromDb()
            syncCreatedTransfers(created)
        }
    }
    
    // Debounced volunteer activity update to prevent multiple rapid calls
    private fun debouncedUpdateVolunteerActivity() {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastVolunteerActivityUpdate > volunteerActivityUpdateDebounceMs) {
            lastVolunteerActivityUpdate = currentTime
            updateVolunteerActivityFromCurrentJobs()
        } else {
            // Schedule update after debounce period
            viewModelScope.launch {
                delay(volunteerActivityUpdateDebounceMs - (currentTime - lastVolunteerActivityUpdate))
                updateVolunteerActivityFromCurrentJobs()
            }
        }
    }

    // Guest operations
    fun addGuest(guest: Guest, profilePhotoJpeg: ByteArray? = null) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding guests")) return@launch
                val tagged = tagGuestWithActiveOrg(guest)
                val saved = repository.insertGuest(tagged)
                val withPhoto = persistGuestPhotoAfterSave(saved, profilePhotoJpeg)
                syncCoordinator?.afterGuestSaved(withPhoto)
                    ?: twoWaySyncService?.backupGuestsToSheets()?.also {
                        recalcAndUploadVolunteerGuestList()
                    }
                if (guestPortalAutoAccessApplies(withPhoto)) {
                    // Same rule as new volunteers: the access opens, nothing is mailed.
                    _guestPortalAutoGrant.value = withPhoto to grantGuestPortalAccess(withPhoto)
                }
            } catch (e: Exception) {
            println("Failed to add guest: ${e.message}")
            _syncError.value = "Failed to add guest: ${e.message}"
            }
        }
    }

    /**
     * Adds one or more temporary guests as separate rows on the temp guest sheet, then
     * reloads temporary guests from Sheets (same source of truth as edits/deletes).
     */
    fun addTemporaryGuestBatch(batch: ManualTemporaryGuestBatch) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding temporary guests")) return@launch
                val entries = batch.guests
                    .map { it.copy(name = it.name.trim()) }
                    .filter { it.name.isNotEmpty() }
                if (entries.isEmpty()) return@launch
                val prepared = batch.copy(guests = entries)
                if (syncCoordinator != null) {
                    syncCoordinator.afterTemporaryGuestBatch(prepared)
                    if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                        withContext(Dispatchers.Main) { refreshGuestData() }
                    }
                } else {
                    if (!isGoogleSheetsConfigured()) {
                        _syncError.value = "Google Sheets is not configured."
                        return@launch
                    }
                    googleSheetsService.appendTemporaryGuestManualBatch(prepared)
                    refreshTemporaryGuestsFromSheets()
                }
            } catch (e: Exception) {
                println("Failed to add temporary guests: ${e.message}")
                _syncError.value = "Failed to add temporary guests: ${e.message}"
            }
        }
    }

    fun updateGuest(guest: Guest) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating guests")) return@launch
                // Update lastModified timestamp
                val existing = repository.getGuestByNanoId(guest.nanoId)
                val withoutAdminFlip = existing?.let { guest.copy(isAdmin = it.isAdmin) } ?: guest
                val updatedGuest = tagGuestWithActiveOrg(
                    withoutAdminFlip.copy(lastModified = System.currentTimeMillis())
                )
                if (updatedGuest.isTemporaryGuest) {
                    repository.updateGuest(updatedGuest)
                    syncCoordinator?.afterGuestSaved(updatedGuest)
                        ?: run {
                            googleSheetsService.updateTemporaryGuestInSheets(updatedGuest)
                            refreshTemporaryGuestsFromSheets()
                        }
                    if (syncCoordinator != null &&
                        settingsManagerCached?.getBackendType() != BackendType.FIREBASE
                    ) {
                        refreshTemporaryGuestsFromSheets()
                    }
                } else {
                    repository.updateGuest(updatedGuest)
                    syncCoordinator?.afterGuestSaved(updatedGuest)
                        ?: twoWaySyncService?.backupGuestsToSheets()?.also {
                            recalcAndUploadVolunteerGuestList()
                        }
                }
            } catch (e: Exception) {
                println("Failed to update guest: ${e.message}")
                _syncError.value = "Failed to update guest: ${e.message}"
            }
        }
    }

    fun deleteGuest(guest: Guest) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting guests")) return@launch
                if (guest.isTemporaryGuest) {
                    repository.deleteGuest(guest)
                    syncCoordinator?.afterGuestDeleted(guest)
                        ?: run {
                            googleSheetsService.deleteTemporaryGuestFromSheets(guest.sheetsId)
                            refreshTemporaryGuestsFromSheets()
                        }
                    if (syncCoordinator != null &&
                        settingsManagerCached?.getBackendType() != BackendType.FIREBASE
                    ) {
                        refreshTemporaryGuestsFromSheets()
                    }
                    println("Successfully deleted temporary guest: ${guest.name}")
                } else {
                    // Track the deletion (businessKey = nanoId for merge-safe upload)
                    deletionTracker?.trackGuestDeletion(guest.id.toString(), guest.sheetsId, businessKey = guest.nanoId)
                    forgetPortalGuest(guest)

                    // Delete from local database
                    repository.deleteGuest(guest)

                    syncCoordinator?.afterGuestDeleted(guest)
                        ?: twoWaySyncService?.backupGuestsToSheets()?.also {
                            recalcAndUploadVolunteerGuestList()
                        }

                    println("Successfully deleted guest: ${guest.name}")
                }
            } catch (e: Exception) {
                println("Failed to delete guest: ${e.message}")
                _syncError.value = "Failed to delete guest: ${e.message}"
            }
        }
    }

    // Volunteer operations
    fun addVolunteer(volunteer: Volunteer, profilePhotoJpeg: ByteArray? = null) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding volunteers")) return@launch
                val tagged = tagVolunteerWithActiveOrg(volunteer)
                repository.insertVolunteer(tagged)
                val withPhoto = persistVolunteerPhotoAfterSave(tagged, profilePhotoJpeg)
                syncCoordinator?.afterVolunteerSaved(withPhoto) ?: twoWaySyncService?.backupVolunteersToSheets()
                recalcAndUploadVolunteerGuestList()
            } catch (e: Exception) {
            println("Failed to add volunteer: ${e.message}")
            _syncError.value = "Failed to add volunteer: ${e.message}"
            }
        }
    }

    fun updateVolunteer(volunteer: Volunteer) {
        viewModelScope.launch {
        try {
            if (rejectIfCrudSoftLocked("updating volunteers")) return@launch
            val existing = repository.getVolunteerById(volunteer.id)
            val withoutAdminFlip = existing?.let { volunteer.copy(isAdmin = it.isAdmin) } ?: volunteer
            val tagged = tagVolunteerWithActiveOrg(withoutAdminFlip)
            repository.updateVolunteer(tagged)
                // BACKUP MODE: Upload entire volunteer dataset to Google Sheets
                syncCoordinator?.afterVolunteerSaved(tagged) ?: twoWaySyncService?.backupVolunteersToSheets()
                recalcAndUploadVolunteerGuestList()
            } catch (e: Exception) {
            println("Failed to update volunteer: ${e.message}")
            _syncError.value = "Failed to update volunteer: ${e.message}"
            }
        }
    }

    fun uploadProfilePhotoForGuest(guest: Guest, imageBytes: ByteArray) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating guests")) return@launch
                val tagged = tagGuestWithActiveOrg(guest)
                val updated = persistGuestPhotoAfterSave(tagged, imageBytes)
                syncCoordinator?.afterGuestSaved(updated)
                    ?: twoWaySyncService?.backupGuestsToSheets()
            } catch (e: Exception) {
                println("Failed to upload guest photo: ${e.message}")
                _syncError.value = "Profile photo could not be uploaded."
            }
        }
    }

    fun uploadProfilePhotoForVolunteer(volunteer: Volunteer, imageBytes: ByteArray) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating volunteers")) return@launch
                val tagged = tagVolunteerWithActiveOrg(volunteer)
                val updated = persistVolunteerPhotoAfterSave(tagged, imageBytes)
                syncCoordinator?.afterVolunteerSaved(updated) ?: twoWaySyncService?.backupVolunteersToSheets()
            } catch (e: Exception) {
                println("Failed to upload volunteer photo: ${e.message}")
                _syncError.value = "Profile photo could not be uploaded."
            }
        }
    }

    fun removeProfilePhotoForGuest(guest: Guest) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating guests")) return@launch
                val tagged = tagGuestWithActiveOrg(guest)
                deleteStoredProfilePhoto(
                    path = tagged.profilePhotoPath,
                    url = tagged.profilePhotoUrl,
                    resolvedPath = tagged.resolvedProfilePhotoPath(),
                )
                val updated = tagged.copy(
                    profilePhotoPath = PROFILE_PHOTO_CLEARED_SENTINEL,
                    profilePhotoUrl = PROFILE_PHOTO_CLEARED_SENTINEL,
                    lastModified = FirestoreApplyPolicy.nextPeopleCounterTimestamp(tagged.lastModified),
                )
                repository.updateGuest(updated)
                syncCoordinator?.afterGuestSaved(updated)
                    ?: twoWaySyncService?.backupGuestsToSheets()
            } catch (e: Exception) {
                println("Failed to remove guest photo: ${e.message}")
                _syncError.value = "Failed to remove profile photo: ${e.message}"
            }
        }
    }

    fun removeProfilePhotoForVolunteer(volunteer: Volunteer) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating volunteers")) return@launch
                val tagged = tagVolunteerWithActiveOrg(volunteer)
                deleteStoredProfilePhoto(
                    path = tagged.profilePhotoPath,
                    url = tagged.profilePhotoUrl,
                    resolvedPath = tagged.resolvedProfilePhotoPath(),
                )
                val updated = tagged.copy(
                    profilePhotoPath = PROFILE_PHOTO_CLEARED_SENTINEL,
                    profilePhotoUrl = PROFILE_PHOTO_CLEARED_SENTINEL,
                    lastModified = FirestoreApplyPolicy.nextPeopleCounterTimestamp(tagged.lastModified),
                )
                repository.updateVolunteer(updated)
                syncCoordinator?.afterVolunteerSaved(updated) ?: twoWaySyncService?.backupVolunteersToSheets()
            } catch (e: Exception) {
                println("Failed to remove volunteer photo: ${e.message}")
                _syncError.value = "Failed to remove profile photo: ${e.message}"
            }
        }
    }

    private suspend fun deleteStoredProfilePhoto(path: String, url: String, resolvedPath: String) {
        val storagePaths = listOf(
            path,
            resolvedPath,
            parseFirebaseStorageDownloadUrl(url)?.path.orEmpty(),
        ).map { it.trim() }.filter { it.isStoredProfilePhotoRef() }.distinct()
        for (storagePath in storagePaths) {
            val deleted = runCatching { profilePhotoStorage.delete(storagePath) }.getOrDefault(false)
            if (!deleted) {
                println("Profile photo Storage delete did not confirm for $storagePath")
            }
        }
        listOf(url, path, resolvedPath).map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach {
            ProfilePhotoImageCache.evict(platformContext, it)
        }
    }

    private suspend fun persistGuestPhotoAfterSave(
        guest: Guest,
        imageBytes: ByteArray?,
    ): Guest {
        if (imageBytes == null) return guest
        val orgId = guest.firebaseOrgId.ifBlank { resolveActiveFirebaseOrgIdForWrites() }
        val uploaded = uploadProfilePhotoBytes(
            orgId = orgId,
            kind = ProfilePhotoKind.GUEST,
            entityId = guest.nanoId,
            imageBytes = imageBytes,
        ) ?: return guest
        evictReplacedProfilePhotoCache(guest.profilePhotoUrl, guest.profilePhotoPath, uploaded.url, uploaded.path)
        val updated = guest.copy(
            firebaseOrgId = orgId.ifBlank { guest.firebaseOrgId },
            profilePhotoPath = uploaded.path,
            profilePhotoUrl = uploaded.url,
            lastModified = System.currentTimeMillis(),
        )
        repository.updateGuest(updated)
        return updated
    }

    private suspend fun persistVolunteerPhotoAfterSave(
        volunteer: Volunteer,
        imageBytes: ByteArray?,
    ): Volunteer {
        if (imageBytes == null) return volunteer
        val orgId = volunteer.firebaseOrgId.ifBlank { resolveActiveFirebaseOrgIdForWrites() }
        val uploaded = uploadProfilePhotoBytes(
            orgId = orgId,
            kind = ProfilePhotoKind.VOLUNTEER,
            entityId = volunteer.id,
            imageBytes = imageBytes,
        ) ?: return volunteer
        evictReplacedProfilePhotoCache(
            volunteer.profilePhotoUrl,
            volunteer.profilePhotoPath,
            uploaded.url,
            uploaded.path,
        )
        val updated = volunteer.copy(
            firebaseOrgId = orgId.ifBlank { volunteer.firebaseOrgId },
            profilePhotoPath = uploaded.path,
            profilePhotoUrl = uploaded.url,
            lastModified = System.currentTimeMillis(),
        )
        repository.updateVolunteer(updated)
        return updated
    }

    private suspend fun uploadProfilePhotoBytes(
        orgId: String,
        kind: ProfilePhotoKind,
        entityId: String,
        imageBytes: ByteArray,
    ): com.eventmanager.app.data.remote.ProfilePhotoUploadResult? {
        if (!isProfilePhotoUploadEnabled()) {
            _syncError.value = "Profile photos are turned off. The person was saved without a photo."
            return null
        }
        if (orgId.isBlank() || entityId.isBlank()) {
            _syncError.value = "Profile photo could not be uploaded (missing organization or id)."
            return null
        }
        val jpeg = ProfilePhotoCodec.compressToJpeg(imageBytes)
        if (jpeg == null) {
            _syncError.value = "That image could not be used as a profile photo. The person was saved without a photo."
            return null
        }
        val result = profilePhotoStorage.uploadJpeg(orgId, kind, entityId, jpeg)
        if (result == null) {
            _syncError.value =
                "Profile photo could not be uploaded. Sign in to Firebase, publish Storage rules, and retry."
        } else {
            platformContext?.let {
                ProfilePhotoImageCache.putLocal(
                    platformContext = it,
                    url = result.url,
                    jpegBytes = jpeg,
                    extraCacheIds = listOf(result.path),
                )
            }
        }
        return result
    }

    private suspend fun evictReplacedProfilePhotoCache(
        oldUrl: String,
        oldPath: String,
        newUrl: String,
        newPath: String,
    ) {
        val keep = setOf(newUrl.trim(), newPath.trim()).filter { it.isNotBlank() }.toSet()
        listOf(oldUrl, oldPath)
            .map { it.trim() }
            .filter { it.isNotBlank() && it !in keep }
            .distinct()
            .forEach { ProfilePhotoImageCache.evict(platformContext, it) }
    }

    // region Profile photo requests (public upload link)

    private val photoRequestMutex = Mutex()
    private var photoRequestGatewayCached: FirestoreGateway? = null
    private var photoRequestLoopJob: kotlinx.coroutines.Job? = null
    /** Requests finished in this session, so an open dialog still learns its photo arrived. */
    private val appliedPhotoRequestIds = mutableSetOf<String>()

    private fun photoRequestGateway(): FirestoreGateway? {
        photoRequestGatewayCached?.let { return it }
        val ctx = platformContext ?: return null
        val settings = settingsManagerCached ?: return null
        return createFirestoreGateway(ctx, settings).also { photoRequestGatewayCached = it }
    }

    private fun pendingPhotoRequests(): List<ProfilePhotoRequest> =
        ProfilePhotoRequest.decodeList(settingsManagerCached?.getPendingPhotoRequestsJson().orEmpty())

    private fun savePendingPhotoRequests(requests: List<ProfilePhotoRequest>) {
        settingsManagerCached?.savePendingPhotoRequestsJson(ProfilePhotoRequest.encodeList(requests))
    }

    private fun forgetPhotoRequest(requestId: String) {
        savePendingPhotoRequests(pendingPhotoRequests().filterNot { it.requestId == requestId })
    }

    /** Photos on, Firebase backend, and a public site origin to build the link from. */
    fun isProfilePhotoRequestAvailable(): Boolean =
        isProfilePhotoUploadEnabled() && guestFormSiteOrigin().isNotBlank()

    fun profilePhotoRequestUrl(request: ProfilePhotoRequest): String =
        settingsManagerCached?.profilePhotoRequestUrl(request.orgId, request.requestId).orEmpty()

    suspend fun createProfilePhotoRequestForGuest(guest: Guest): ProfilePhotoRequest? {
        val tagged = tagGuestWithActiveOrg(guest)
        return createProfilePhotoRequest(
            orgId = tagged.firebaseOrgId,
            kind = ProfilePhotoKind.GUEST,
            entityId = tagged.nanoId,
            displayName = tagged.name,
        )
    }

    suspend fun createProfilePhotoRequestForVolunteer(volunteer: Volunteer): ProfilePhotoRequest? {
        val tagged = tagVolunteerWithActiveOrg(volunteer)
        return createProfilePhotoRequest(
            orgId = tagged.firebaseOrgId,
            kind = ProfilePhotoKind.VOLUNTEER,
            entityId = tagged.id,
            displayName = listOf(tagged.name, tagged.lastNameAbbreviation)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" "),
        )
    }

    private suspend fun createProfilePhotoRequest(
        orgId: String,
        kind: ProfilePhotoKind,
        entityId: String,
        displayName: String,
    ): ProfilePhotoRequest? {
        if (!isProfilePhotoRequestAvailable()) {
            _syncError.value = "Photo requests need Firebase, profile photos turned on and the public form site."
            return null
        }
        val org = orgId.ifBlank { resolveActiveFirebaseOrgIdForWrites() }.trim()
        if (org.isBlank() || entityId.isBlank()) {
            _syncError.value = "Photo request could not be created (missing organization or id)."
            return null
        }
        val gateway = photoRequestGateway() ?: return null
        return photoRequestMutex.withLock {
            val now = System.currentTimeMillis()
            // Re-opening the dialog for the same person shows the same link and QR code.
            pendingPhotoRequests().firstOrNull {
                it.orgId == org && it.kind == kind.storageFolder && it.entityId == entityId &&
                    !it.isExpiredAt(now + PHOTO_REQUEST_REUSE_MARGIN_MS)
            }?.let { return@withLock it }
            val request = ProfilePhotoRequest(
                requestId = NanoIdGenerator.generateGuestFormId(),
                orgId = org,
                kind = kind.storageFolder,
                entityId = entityId,
                displayName = displayName.trim().take(80),
                createdAt = now,
                expiresAtMillis = now + ProfilePhotoRequest.VALIDITY_MILLIS,
            )
            try {
                gateway.upsertDocument(org, ProfilePhotoRequest.COLLECTION, request.requestId, request.toFirestoreMap())
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Photo request create failed: ${e.message}")
                _syncError.value = "Photo request could not be created. Check the connection and Firestore rules."
                return@withLock null
            }
            savePendingPhotoRequests(pendingPhotoRequests() + request)
            request
        }.also { if (it != null) ensurePhotoRequestLoop() }
    }

    /**
     * Looks the request up on the server; once the person has uploaded, stores the photo on the
     * profile (same pipeline as a photo picked in the app) and cleans the request up.
     */
    suspend fun checkProfilePhotoRequest(request: ProfilePhotoRequest): ProfilePhotoRequestState =
        photoRequestMutex.withLock { checkProfilePhotoRequestLocked(request) }

    private suspend fun checkProfilePhotoRequestLocked(request: ProfilePhotoRequest): ProfilePhotoRequestState {
        if (request.requestId in appliedPhotoRequestIds) return ProfilePhotoRequestState.Applied
        if (pendingPhotoRequests().none { it.requestId == request.requestId }) {
            return ProfilePhotoRequestState.Expired
        }
        val gateway = photoRequestGateway() ?: return ProfilePhotoRequestState.Waiting
        val now = System.currentTimeMillis()
        val doc = try {
            gateway.getDocumentFromServer(request.orgId, ProfilePhotoRequest.COLLECTION, request.requestId)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Photo request read failed: ${e.message}")
            return ProfilePhotoRequestState.Waiting
        }
        val status = doc?.get("status")?.toString()?.trim().orEmpty()
        if (status != ProfilePhotoRequest.STATUS_UPLOADED) {
            if (request.isExpiredAt(now)) {
                runCatching {
                    gateway.deleteDocument(request.orgId, ProfilePhotoRequest.COLLECTION, request.requestId)
                }
                forgetPhotoRequest(request.requestId)
                return ProfilePhotoRequestState.Expired
            }
            return ProfilePhotoRequestState.Waiting
        }
        // Only ever trust the path this request owns, whatever the document says.
        val path = request.uploadStoragePath
        val bytes = downloadProfilePhotoBytes(platformContext, url = "", storagePath = path)
            ?: return ProfilePhotoRequestState.Failed("The uploaded photo could not be downloaded yet.")
        if (!applyPhotoRequestBytes(request, bytes)) {
            return ProfilePhotoRequestState.Failed("The photo was received but could not be saved on the profile.")
        }
        runCatching { profilePhotoStorage.delete(path) }
        runCatching { gateway.deleteDocument(request.orgId, ProfilePhotoRequest.COLLECTION, request.requestId) }
        forgetPhotoRequest(request.requestId)
        appliedPhotoRequestIds += request.requestId
        return ProfilePhotoRequestState.Applied
    }

    private suspend fun applyPhotoRequestBytes(request: ProfilePhotoRequest, bytes: ByteArray): Boolean {
        return when (request.photoKind) {
            ProfilePhotoKind.GUEST -> {
                val guest = repository.getGuestByNanoIdAndOrg(request.entityId, request.orgId)
                    ?: repository.getGuestByNanoId(request.entityId)
                    ?: return false
                val tagged = tagGuestWithActiveOrg(guest)
                val updated = persistGuestPhotoAfterSave(tagged, bytes)
                if (updated == tagged) return false
                syncCoordinator?.afterGuestSaved(updated)
                    ?: twoWaySyncService?.backupGuestsToSheets()
                true
            }
            ProfilePhotoKind.VOLUNTEER -> {
                val volunteer = repository.getVolunteerById(request.entityId) ?: return false
                val tagged = tagVolunteerWithActiveOrg(volunteer)
                val updated = persistVolunteerPhotoAfterSave(tagged, bytes)
                if (updated == tagged) return false
                syncCoordinator?.afterVolunteerSaved(updated)
                    ?: twoWaySyncService?.backupVolunteersToSheets()
                true
            }
        }
    }

    /** Finishes requests in the background, so the dialog does not have to stay open. */
    private fun ensurePhotoRequestLoop() {
        if (RequiredUpdateLock.isEngaged) return
        if (photoRequestLoopJob?.isActive == true) return
        if (pendingPhotoRequests().isEmpty()) return
        photoRequestLoopJob = viewModelScope.launch {
            while (isActive) {
                val pending = pendingPhotoRequests()
                if (pending.isEmpty()) break
                for (request in pending) {
                    try {
                        checkProfilePhotoRequest(request)
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        println("Photo request check failed: ${e.message}")
                    }
                }
                delay(PHOTO_REQUEST_BACKGROUND_POLL_MS)
            }
        }
    }

    // endregion

    // region Volunteer portal (registration links, personal web space)

    private val _volunteerPortalEnabled = MutableStateFlow(false)

    /** Firebase backend and the institution turned the volunteer portal on. */
    val volunteerPortalEnabled: StateFlow<Boolean> = _volunteerPortalEnabled.asStateFlow()

    private val _volunteerPortalGoogleEnabled = MutableStateFlow(false)
    private val _volunteerPortalShowLogo = MutableStateFlow(true)
    val volunteerPortalShowLogo: StateFlow<Boolean> = _volunteerPortalShowLogo.asStateFlow()
    private val _volunteerPortalQrEnabled = MutableStateFlow(true)
    val volunteerPortalQrEnabled: StateFlow<Boolean> = _volunteerPortalQrEnabled.asStateFlow()
    private val _volunteerPortalCertificateEnabled = MutableStateFlow(false)
    private val _volunteerPortalBenefitsInfoEnabled = MutableStateFlow(false)

    /** Volunteers see the association's benefits text in the portal. */
    val volunteerPortalBenefitsInfoEnabled: StateFlow<Boolean> = _volunteerPortalBenefitsInfoEnabled.asStateFlow()

    private val _certificateTemplateSaved = MutableStateFlow(false)

    /** A certificate template was saved (here or by sync); the certificate review is active only then. */
    val certificateTemplateSaved: StateFlow<Boolean> = _certificateTemplateSaved.asStateFlow()

    /** Volunteers can ask for their certificate by e-mail in the portal. */
    val volunteerPortalCertificateEnabled: StateFlow<Boolean> = _volunteerPortalCertificateEnabled.asStateFlow()

    /** Volunteers may sign in with an association Google account (needs a verified domain). */
    val volunteerPortalGoogleEnabled: StateFlow<Boolean> = _volunteerPortalGoogleEnabled.asStateFlow()

    private val _volunteerPortalGoogleDomains = MutableStateFlow<List<String>>(emptyList())

    /** Verified Google Workspace domains. Unverified ones are never stored. */
    val volunteerPortalGoogleDomains: StateFlow<List<String>> = _volunteerPortalGoogleDomains.asStateFlow()

    private val _volunteerPortalGoogleAnyAccount = MutableStateFlow(false)

    /** Every Google account may sign in (personal ones too), not only the verified domains. */
    val volunteerPortalGoogleAnyAccount: StateFlow<Boolean> = _volunteerPortalGoogleAnyAccount.asStateFlow()

    private val _volunteerPortalAutoAccess = MutableStateFlow(false)

    /** Every volunteer added in the app gets portal access right away. */
    val volunteerPortalAutoAccess: StateFlow<Boolean> = _volunteerPortalAutoAccess.asStateFlow()

    private val _guestPortalEnabled = MutableStateFlow(false)

    /** Permanent guests have their own space in the portal. */
    val guestPortalEnabled: StateFlow<Boolean> = _guestPortalEnabled.asStateFlow()

    private val _temporaryGuestPortalEnabled = MutableStateFlow(false)

    /** Temporary guests have their own space in the portal. */
    val temporaryGuestPortalEnabled: StateFlow<Boolean> = _temporaryGuestPortalEnabled.asStateFlow()

    private val _volunteerPortalGoogleAuto = MutableStateFlow(false)

    /** A newly opened portal access gets its Google address from [volunteerPortalGoogleTemplate]. */
    val volunteerPortalGoogleAuto: StateFlow<Boolean> = _volunteerPortalGoogleAuto.asStateFlow()

    private val _volunteerPortalGoogleTemplate = MutableStateFlow("")
    val volunteerPortalGoogleTemplate: StateFlow<String> = _volunteerPortalGoogleTemplate.asStateFlow()

    private val _portalServerStatus = MutableStateFlow<PortalServerStatus?>(null)

    /** Last run of the portal Cloud Functions, null when they never ran or the portal is off. */
    val portalServerStatus: StateFlow<PortalServerStatus?> = _portalServerStatus.asStateFlow()
    private var portalServerStatusJob: kotlinx.coroutines.Job? = null
    private val _portalAddressConflicts = MutableStateFlow<Set<String>>(emptySet())

    /** Addresses linked to two portal accounts; the access card of their profiles says so. */
    val portalAddressConflicts: StateFlow<Set<String>> = _portalAddressConflicts.asStateFlow()
    private var portalAddressConflictsJob: kotlinx.coroutines.Job? = null

    private val _certificateRequests = MutableStateFlow<List<com.eventmanager.app.portal.certificate.CertificateReviewRequest>>(emptyList())
    /** Certificate requests waiting for review or with a stuck send; empty when the portal service is off. */
    val certificateRequests: StateFlow<List<com.eventmanager.app.portal.certificate.CertificateReviewRequest>> = _certificateRequests.asStateFlow()
    private val _failedDirectSends = MutableStateFlow<List<com.eventmanager.app.portal.FailedDirectSend>>(emptyList())
    val failedDirectSends: StateFlow<List<com.eventmanager.app.portal.FailedDirectSend>> = _failedDirectSends.asStateFlow()
    private var certificateReviewJobs: List<kotlinx.coroutines.Job> = emptyList()

    private var volunteerPortalService: VolunteerPortalService? = null
    private var volunteerPortalServiceOrg: String = ""

    fun isVolunteerPortalFeatureEnabled(): Boolean =
        getActiveBackendType() == BackendType.FIREBASE &&
            settingsManagerCached?.isVolunteerPortalEnabled() == true

    private fun publishVolunteerPortalSettings() {
        _volunteerPortalEnabled.value = isVolunteerPortalFeatureEnabled()
        _volunteerPortalGoogleEnabled.value = settingsManagerCached?.isVolunteerPortalGoogleEnabled() == true
        _volunteerPortalShowLogo.value = settingsManagerCached?.isVolunteerPortalShowLogo() != false
        _volunteerPortalQrEnabled.value = settingsManagerCached?.isVolunteerPortalQrEnabled() != false
        _volunteerPortalCertificateEnabled.value = settingsManagerCached?.isVolunteerPortalCertificateEnabled() == true
        _volunteerPortalBenefitsInfoEnabled.value = settingsManagerCached?.isVolunteerPortalBenefitsInfoEnabled() == true
        _certificateTemplateSaved.value = settingsManagerCached?.volunteerPortalCertificateTemplate() != null
        _volunteerPortalGoogleDomains.value = settingsManagerCached?.volunteerPortalGoogleDomains().orEmpty()
        _volunteerPortalGoogleAnyAccount.value = settingsManagerCached?.isVolunteerPortalGoogleAnyAccount() == true
        _volunteerPortalAutoAccess.value = settingsManagerCached?.isVolunteerPortalAutoAccess() == true
        _volunteerSignupReviewEnabled.value = settingsManagerCached?.isVolunteerSignupReviewEnabled() != false
        _guestPortalEnabled.value = settingsManagerCached?.isGuestPortalEnabled() == true
        _temporaryGuestPortalEnabled.value = settingsManagerCached?.isTemporaryGuestPortalEnabled() == true
        _volunteerPortalGoogleAuto.value = settingsManagerCached?.isVolunteerPortalGoogleAuto() == true
        _volunteerPortalGoogleTemplate.value = settingsManagerCached?.volunteerPortalGoogleTemplate().orEmpty()
    }

    private fun republishVolunteerPortal() {
        val service = volunteerPortalService ?: return
        viewModelScope.launch { service.republish() }
    }

    fun setVolunteerPortalShowLogo(show: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalShowLogo(show)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalQrEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalQrEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalCertificateEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalCertificateEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalBenefitsInfoEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalBenefitsInfoEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    /** The saved benefits text, or an empty one when none was ever saved. */
    fun volunteerPortalBenefitsInfo(): com.eventmanager.app.portal.info.InfoDoc =
        settingsManagerCached?.volunteerPortalBenefitsInfo() ?: com.eventmanager.app.portal.info.InfoDoc()

    /** A text was saved (here or by sync); the portal shows the link only then. */
    fun hasSavedBenefitsInfo(): Boolean = settingsManagerCached?.volunteerPortalBenefitsInfo()?.isEmpty() == false

    fun saveVolunteerPortalBenefitsInfo(doc: com.eventmanager.app.portal.info.InfoDoc) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.saveVolunteerPortalBenefitsInfo(doc)
        republishVolunteerPortal()
    }

    /** The saved certificate template, or the French default texts when none was ever saved. */
    fun volunteerPortalCertificateTemplate(): com.eventmanager.app.portal.certificate.CertificateTemplate =
        settingsManagerCached?.volunteerPortalCertificateTemplate()
            ?: com.eventmanager.app.portal.certificate.CertificateDefaults.template("fr", certificateAssociationName())

    /** A template was saved: the certificate is offered to volunteers only then. */
    fun hasSavedCertificateTemplate(): Boolean = settingsManagerCached?.volunteerPortalCertificateTemplate() != null

    fun certificateAssociationName(): String = settingsManagerCached?.getEmailAssociationName().orEmpty().trim()

    /** The Gmail account of this device, shown as the default sending address of the certificate. */
    fun certificateGmailAddress(): String = settingsManagerCached?.getGmailAccount().orEmpty().trim()

    fun saveVolunteerPortalCertificateTemplate(template: com.eventmanager.app.portal.certificate.CertificateTemplate) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.saveVolunteerPortalCertificateTemplate(template)
        _certificateTemplateSaved.value = settings.volunteerPortalCertificateTemplate() != null
        republishVolunteerPortal()
    }

    fun setVolunteerPortalGoogleEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        // Association-only mode without a verified domain stays closed: rules and server check the list.
        settings.setVolunteerPortalGoogleEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalAutoAccess(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalAutoAccess(enabled)
        publishVolunteerPortalSettings()
        backupInstitutionSettingsToSheets()
    }

    fun setGuestPortalEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setGuestPortalEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setTemporaryGuestPortalEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setTemporaryGuestPortalEnabled(enabled)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalGoogleAuto(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalGoogleAuto(enabled)
        publishVolunteerPortalSettings()
        backupInstitutionSettingsToSheets()
    }

    /** Saves the Google address rule; the settings page only calls this with a rule that checks out. */
    fun setVolunteerPortalGoogleTemplate(template: String) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        if (template.trim() == settings.volunteerPortalGoogleTemplate()) return
        settings.setVolunteerPortalGoogleTemplate(template)
        publishVolunteerPortalSettings()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalGoogleAnyAccount(any: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        settings.setVolunteerPortalGoogleAnyAccount(any)
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    /**
     * Checks [raw] against Google Workspace and stores it only when it passes. Returns OTHER for
     * domains that can never be Workspace ones (gmail.com, bare names) without any network call.
     */
    suspend fun addVolunteerPortalGoogleDomain(raw: String): DomainCheck {
        val settings = settingsManagerCached ?: return DomainCheck.ERROR
        if (getActiveBackendType() != BackendType.FIREBASE) return DomainCheck.ERROR
        val domain = com.eventmanager.app.data.remote.FirebaseEmailDomainPolicy.normalizeDomain(raw)
        if (!WorkspaceDomainVerifier.isAcceptedDomain(domain)) return DomainCheck.OTHER
        val result = WorkspaceDomainVerifier.check(domain)
        if (result == DomainCheck.GOOGLE) {
            settings.setVolunteerPortalGoogleDomains(settings.volunteerPortalGoogleDomains() + domain)
            publishVolunteerPortalSettings()
            republishVolunteerPortal()
            backupInstitutionSettingsToSheets()
        }
        return result
    }

    fun removeVolunteerPortalGoogleDomain(domain: String) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        val target = com.eventmanager.app.data.remote.FirebaseEmailDomainPolicy.normalizeDomain(domain)
        settings.setVolunteerPortalGoogleDomains(settings.volunteerPortalGoogleDomains().filter { it != target })
        publishVolunteerPortalSettings()
        republishVolunteerPortal()
        backupInstitutionSettingsToSheets()
    }

    fun setVolunteerPortalEnabled(enabled: Boolean) {
        val settings = settingsManagerCached ?: return
        if (getActiveBackendType() != BackendType.FIREBASE) return
        val service = volunteerPortalService
        settings.setVolunteerPortalEnabled(enabled)
        publishVolunteerPortalSettings()
        backupInstitutionSettingsToSheets()
        viewModelScope.launch {
            if (!enabled) runCatching { service?.unpublishAll() }
            ensureVolunteerPortalService()
        }
    }

    /** Sign-in page volunteers bookmark. Empty while the site origin is unknown. */
    fun volunteerPortalUrl(): String =
        settingsManagerCached?.volunteerPortalUrl(resolveActiveFirebaseOrgIdForWrites()).orEmpty()

    fun volunteerSignupUrl(form: VolunteerSignupForm): String =
        settingsManagerCached?.volunteerSignupUrl(form.orgId, form.formId).orEmpty()

    /** Registration links need the portal on and a public site origin to build the link from. */
    fun isVolunteerSignupLinkAvailable(): Boolean =
        isVolunteerPortalFeatureEnabled() && guestFormSiteOrigin().isNotBlank()

    private fun ensureVolunteerPortalService() {
        if (RequiredUpdateLock.isEngaged) {
            if (volunteerPortalService != null) bindSignupForms(null)
            volunteerPortalService?.stop()
            volunteerPortalService = null
            volunteerPortalServiceOrg = ""
            return
        }
        publishVolunteerPortalSettings()
        val org = resolveActiveFirebaseOrgIdForWrites().trim()
        if (!isVolunteerPortalFeatureEnabled() || org.isBlank()) {
            if (volunteerPortalService != null) bindSignupForms(null)
            volunteerPortalService?.stop()
            volunteerPortalService = null
            volunteerPortalServiceOrg = ""
            portalServerStatusJob?.cancel()
            _portalServerStatus.value = null
            clearCertificateReview()
            return
        }
        if (volunteerPortalService != null && volunteerPortalServiceOrg == org) return
        volunteerPortalService?.stop()
        // Another organisation, or none yet: its links and its readiness do not apply here.
        bindSignupForms(null)
        // The previous organization's server status does not apply here, even if no service starts.
        portalServerStatusJob?.cancel()
        _portalServerStatus.value = null
        clearCertificateReview()
        val gateway = photoRequestGateway() ?: return
        if (!gateway.isAvailable()) return
        val service = VolunteerPortalService(
            orgId = org,
            gateway = gateway,
            host = volunteerPortalHost,
            scope = viewModelScope,
        )
        volunteerPortalService = service
        volunteerPortalServiceOrg = org
        service.start(volunteers, guests, jobs, accountTransfers, jobTypeConfigs, guestForms)
        bindSignupForms(service)
        portalServerStatusJob?.cancel()
        portalServerStatusJob = viewModelScope.launch { service.serverStatus.collect { _portalServerStatus.value = it } }
        portalAddressConflictsJob?.cancel()
        portalAddressConflictsJob = viewModelScope.launch { service.addressConflicts.collect { _portalAddressConflicts.value = it } }
        certificateReviewJobs = listOf(
            viewModelScope.launch { service.certificateRequests.collect { _certificateRequests.value = it } },
            viewModelScope.launch { service.failedDirectSends.collect { _failedDirectSends.value = it } },
        )
    }

    /**
     * Starts the board service when the admin area is open, the space is on, the org is known and
     * Firestore is reachable; stops it otherwise, or when the write org changed. A mandatory update
     * does not stop it: the board stays readable and the gateway refuses its writes. Main thread only, like [com.eventmanager.app.onboarding.OnboardingService.start].
     */
    private fun ensureOnboardingService() {
        val org = resolveActiveFirebaseOrgIdForWrites().trim()
        val wanted = com.eventmanager.app.onboarding.onboardingServiceWanted(
            adminPanelActive = _adminPanelActive.value,
            adminOnScreen = adminAreaOnScreen,
            spaceEnabled = _enabledSpaces.value.onboarding,
            orgId = org,
            reauthPending = isAdminOrgReauthPending(),
        )
        _onboardingRulesOutdated.value = wanted && org == onboardingRulesOutdatedOrg
        if (!wanted) {
            stopOnboardingService()
            return
        }
        if (_onboardingService.value != null && onboardingServiceOrg == org) return
        stopOnboardingService()
        val gateway = photoRequestGateway() ?: return
        if (!gateway.isAvailable()) return
        // Older rules would let door and POS accounts read the sign-ups: nothing starts until rules 26 are confirmed.
        if (org == onboardingRulesOutdatedOrg) return
        val settings = settingsManagerCached ?: return
        if (settings.getOnboardingRulesReadyVersion(org) != com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION) {
            probeOnboardingRules(org, gateway)
            return
        }
        val service = com.eventmanager.app.onboarding.OnboardingService(
            orgId = org,
            gateway = gateway,
            newId = NanoIdGenerator::generateGuestFormId,
            // Read at each write: the session name may be set or cleared after the service starts.
            actor = { com.eventmanager.app.onboarding.actorName(adminSessionName) },
            serverReachable = ::isOnboardingServerReachable,
            // Fixed for this service: flipping « Workspace fictif » starts a new one.
            workspaceSimulated = workspaceSimulation != null,
        )
        onboardingServiceOrg = org
        val previousCheck = onboardingCheckJob
        val http = com.eventmanager.app.onboarding.google.GoogleUserHttp(onboardingGoogleAuth)
        onboardingChecker = com.eventmanager.app.onboarding.OnboardingChecker(
            service = service,
            sheets = com.eventmanager.app.onboarding.google.GoogleSheetsReader(http, com.eventmanager.app.data.utils.AppTimeZone.zoneId),
            forms = com.eventmanager.app.onboarding.google.GoogleFormsReader(http, System::currentTimeMillis),
            // Reads the token store, may refresh it: the checker runs on Dispatchers.IO.
            credentialReady = { onboardingGoogleAuth.requestInitializer() != null },
            // A question added to the form since the link: only the organisation admin may write the stored form.
            mayWriteSource = { isOnboardingOrgAdmin(service) },
        )
        service.start()
        onboardingServiceJobs = listOf(
            viewModelScope.launch {
                service.people.collect { _onboardingUnseenCount.value = com.eventmanager.app.onboarding.unseenCount(it) }
            },
            viewModelScope.launch {
                combine(service.source, onboardingConsentRefusedFor) { source, refusedFor ->
                    com.eventmanager.app.onboarding.checkAbility(
                        source = source,
                        googleSupported = onboardingGoogleAuth.isSupported,
                        consentRefused = refusedFor.isNotEmpty() && refusedFor == com.eventmanager.app.onboarding.onboardingSourceKey(source),
                    )
                }.collect { _onboardingCheckAbility.value = it }
            },
            viewModelScope.launch {
                // The admin area was opened: one check once the board is there and the server answers. A check of the
                // previous session may still be ending (it holds the lock): wait for it, so this one is not lost.
                previousCheck?.join()
                service.loaded.first { it }
                while (!isOnboardingServerReachable()) delay(ONBOARDING_PURGE_RETRY_MS)
                startOnboardingCheck(service)
            },
            viewModelScope.launch {
                withContext(Dispatchers.IO) { onboardingAdminActions(service).syncFieldsWhenNeeded(ONBOARDING_PURGE_RETRY_MS) }
            },
            viewModelScope.launch {
                service.loaded.first { it }
                // Once per start, on server-confirmed state: wait until the server answers.
                while (!isOnboardingServerReachable()) delay(ONBOARDING_PURGE_RETRY_MS)
                if (RequiredUpdateLock.isEngaged) return@launch
                val months = settingsManagerCached?.getOnboardingArchiveMonths() ?: return@launch
                runCatching { withContext(Dispatchers.IO) { service.purgeArchives(months) } }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            },
            viewModelScope.launch {
                // Cards whose form is gone while their volunteer exists (created by an old device or server).
                combine(service.people, _signupForms, _signupFormsLoaded, volunteers) { people, forms, loaded, list ->
                    listOf(people, forms, loaded, list)
                }.collectLatest {
                    delay(ONBOARDING_RECONCILE_DEBOUNCE_MS)
                    reconcileOnboardingAccounts(service)
                }
            },
        )
        _onboardingService.value = service
    }

    private fun isOnboardingServerReachable(): Boolean = syncCoordinator?.isFirebaseServerReachable() == true

    /** The reception link's actions and the field sync for [service], with this view model's guards. */
    private fun onboardingAdminActions(service: com.eventmanager.app.onboarding.OnboardingService) =
        com.eventmanager.app.onboarding.OnboardingAdminActions(
            service = service,
            canWrite = { !RequiredUpdateLock.isEngaged && isOnboardingServerReachable() && _onboardingService.value === service },
            isOrgAdmin = { isOnboardingOrgAdmin(service) },
            siteOrigin = { guestFormSiteOrigin() },
        )

    /**
     * Asks once whether rules 26 are published for [org]. Ready: the service starts. Outdated: the
     * board and its settings say so until the page is reopened. No answer: the next
     * [ensureOnboardingService] (30 s loop, a page opening) asks again.
     */
    private fun probeOnboardingRules(org: String, gateway: FirestoreGateway) {
        if (onboardingRulesProbeJob?.isActive == true && onboardingRulesProbeOrg == org) return
        onboardingRulesProbeJob?.cancel()
        onboardingRulesProbeOrg = org
        val settings = settingsManagerCached ?: return
        val probe = com.eventmanager.app.onboarding.OnboardingRulesProbe(
            gateway = gateway,
            readyVersion = settings::getOnboardingRulesReadyVersion,
            saveReadyVersion = settings::setOnboardingRulesReadyVersion,
            serverReachable = ::isOnboardingServerReachable,
        )
        onboardingRulesProbeJob = viewModelScope.launch {
            val state = withContext(Dispatchers.IO) { probe.check(org) }
            when (state) {
                com.eventmanager.app.onboarding.OnboardingRulesState.READY -> ensureOnboardingService()
                com.eventmanager.app.onboarding.OnboardingRulesState.OUTDATED -> {
                    onboardingRulesOutdatedOrg = org
                    ensureOnboardingService()
                }
                com.eventmanager.app.onboarding.OnboardingRulesState.UNKNOWN -> Unit
            }
        }
    }

    /**
     * The board or its settings page was opened: after an "outdated rules" answer, ask again, so a
     * publication made meanwhile is seen without restarting the app.
     */
    fun onOnboardingPageOpened() {
        if (onboardingRulesOutdatedOrg.isNotEmpty()) {
            onboardingRulesOutdatedOrg = ""
            _onboardingRulesOutdated.value = false
        }
        ensureOnboardingService()
        val service = _onboardingService.value ?: return
        if (!service.loaded.value) return // The opening check of the admin area comes once it has loaded.
        val lastCheckAt = service.intake.value?.lastCheckAt ?: 0L
        if (com.eventmanager.app.onboarding.shouldAutoCheck(lastCheckAt, System.currentTimeMillis())) startOnboardingCheck(service)
    }

    /** The admin asked to check the linked form now. */
    fun checkOnboardingForm() {
        val service = _onboardingService.value ?: return
        startOnboardingCheck(service)
    }

    /**
     * Reads the whole linked form again and updates the cards ([com.eventmanager.app.onboarding.ImportMode.REIMPORT]).
     * [onDone] gets null when nothing could run (another check is running, the form cannot be read here, the update
     * lock, no server) or the read failed.
     */
    fun reimportOnboardingForm(onDone: (com.eventmanager.app.onboarding.ImportResult?) -> Unit) {
        val service = _onboardingService.value ?: return onDone(null)
        viewModelScope.launch {
            // A re-import rewrites cards the rules let any admin write: only the organisation admin may start one.
            if (!isOnboardingOrgAdmin(service)) return@launch onDone(null)
            val started = startOnboardingCheck(service, reimport = true) { outcome ->
                onDone((outcome as? com.eventmanager.app.onboarding.CheckOutcome.Imported)?.result)
            }
            if (!started) onDone(null)
        }
    }

    /**
     * Google consent was just given on this device (the settings call this after a granted consent): the form is no
     * longer marked as needing it, and it is checked at once.
     */
    fun onOnboardingConsentGiven() {
        onboardingConsentRefusedFor.value = ""
        val service = _onboardingService.value ?: return
        startOnboardingCheck(service)
    }

    /**
     * Starts one check of the linked form for [service] when this device can read it, the update lock is not
     * engaged, the server answers, and no other check runs. Never asks for Google consent: a `NO_CONSENT` answer only
     * marks the form, the board then says so. False when nothing was started.
     */
    private fun startOnboardingCheck(
        service: com.eventmanager.app.onboarding.OnboardingService,
        reimport: Boolean = false,
        onDone: (com.eventmanager.app.onboarding.CheckOutcome?) -> Unit = {},
    ): Boolean {
        val checker = onboardingChecker ?: return false
        if (_onboardingService.value !== service || !service.loaded.value) return false
        if (onboardingAbilityOf(service) != com.eventmanager.app.onboarding.CheckAbility.CAN_CHECK) return false
        if (RequiredUpdateLock.isEngaged || !isOnboardingServerReachable()) return false
        if (!onboardingCheckMutex.tryLock()) return false
        _onboardingChecking.value = true
        // onDone runs exactly once: with the outcome, or with null when the check is cancelled (even before it started).
        val delivered = java.util.concurrent.atomic.AtomicBoolean(false)
        val deliver: (com.eventmanager.app.onboarding.CheckOutcome?) -> Unit = { if (delivered.compareAndSet(false, true)) onDone(it) }
        val job = viewModelScope.launch {
            val key = com.eventmanager.app.onboarding.onboardingSourceKey(service.source.value)
            val outcome = try {
                withContext(Dispatchers.IO) { if (reimport) checker.reimport() else checker.check() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(VM_LOG_TAG, "Onboarding check failed: ${e::class.simpleName}")
                com.eventmanager.app.onboarding.CheckOutcome.NothingToRead
            }
            noteOnboardingCheckOutcome(key, outcome)
            deliver(outcome)
        }
        // Runs however the job ends, even when it is cancelled before it started. Order matters: a new check can only
        // start once the lock is free, so it never sees "running" turned off under it.
        job.invokeOnCompletion {
            _onboardingChecking.value = false
            onboardingCheckMutex.unlock()
            deliver(null)
        }
        onboardingCheckJob = job
        return true
    }

    /**
     * What this device keeps for itself after a check of the form [key]: missing consent, or a local failure shown
     * under the shared state. Any answer of Google other than "no consent" shows the credential works here.
     */
    private fun noteOnboardingCheckOutcome(key: String, outcome: com.eventmanager.app.onboarding.CheckOutcome) {
        when (outcome) {
            com.eventmanager.app.onboarding.CheckOutcome.NothingToRead -> Unit
            com.eventmanager.app.onboarding.CheckOutcome.ConsentNeeded -> {
                onboardingConsentRefusedFor.value = key
                _onboardingLocalCheckProblem.value = null
            }
            is com.eventmanager.app.onboarding.CheckOutcome.Failed -> {
                if (onboardingConsentRefusedFor.value == key) onboardingConsentRefusedFor.value = ""
                _onboardingLocalCheckProblem.value = if (com.eventmanager.app.onboarding.isDeviceSharedFailure(outcome.code)) {
                    null
                } else {
                    com.eventmanager.app.onboarding.LocalCheckProblem(key, outcome.code)
                }
            }
            is com.eventmanager.app.onboarding.CheckOutcome.Imported -> {
                if (onboardingConsentRefusedFor.value == key) onboardingConsentRefusedFor.value = ""
                _onboardingLocalCheckProblem.value = if (outcome.result.failed > 0) {
                    com.eventmanager.app.onboarding.LocalCheckProblem(key, "WRITE_FAILED")
                } else {
                    null
                }
            }
        }
    }

    /** [com.eventmanager.app.onboarding.checkAbility] for the form [service] shows now. */
    private fun onboardingAbilityOf(service: com.eventmanager.app.onboarding.OnboardingService): com.eventmanager.app.onboarding.CheckAbility {
        val source = service.source.value
        val refusedFor = onboardingConsentRefusedFor.value
        return com.eventmanager.app.onboarding.checkAbility(
            source = source,
            googleSupported = onboardingGoogleAuth.isSupported,
            consentRefused = refusedFor.isNotEmpty() && refusedFor == com.eventmanager.app.onboarding.onboardingSourceKey(source),
        )
    }

    // The settings block « Formulaire » (organisation admin only; the UI says so and the rules refuse the rest).

    /** Whether this device can read Google Forms and Sheets itself (desktop only). */
    val onboardingGoogleSupported: Boolean get() = onboardingGoogleAuth.isSupported

    /**
     * Reads the Google Form at [address], links it and imports its responses. May open Google's consent screen.
     * [onWriting] runs just before the first write: from then on cancelling the caller no longer stops the link.
     */
    suspend fun linkOnboardingForm(address: String, onWriting: () -> Unit = {}): com.eventmanager.app.onboarding.LinkOutcome =
        linkOnboardingSource(com.eventmanager.app.onboarding.OnboardingSourceKind.GOOGLE_FORMS, address, onWriting)

    /** Reads the Google Sheet at [address] (the tab it names, else the first), links it and imports its rows. */
    suspend fun linkOnboardingSheet(address: String, onWriting: () -> Unit = {}): com.eventmanager.app.onboarding.LinkOutcome =
        linkOnboardingSource(com.eventmanager.app.onboarding.OnboardingSourceKind.GOOGLE_SHEETS, address, onWriting)

    private suspend fun linkOnboardingSource(
        kind: com.eventmanager.app.onboarding.OnboardingSourceKind,
        address: String,
        onWriting: () -> Unit,
    ): com.eventmanager.app.onboarding.LinkOutcome {
        val linker = onboardingLinker() ?: return com.eventmanager.app.onboarding.LinkOutcome.Failed("NOT_SAVED")
        // READING, then WRITING or CANCELLED, whichever comes first: Cancel and the first write never both win.
        val stage = java.util.concurrent.atomic.AtomicInteger(LINK_READING)
        // Runs in the view model's scope: once the writes start, a cancelled caller (dialog closed, Cancel) leaves
        // the link, the import and their bookkeeping to finish instead of a form linked and half imported.
        val work = viewModelScope.async(Dispatchers.IO) {
            val outcome = linker.link(kind, address) {
                val writing = stage.compareAndSet(LINK_READING, LINK_WRITING)
                if (writing) onWriting()
                writing
            }
            if (outcome is com.eventmanager.app.onboarding.LinkOutcome.Done) {
                // The new form was just read here: whatever this device kept about the old one no longer applies.
                onboardingConsentRefusedFor.value = ""
                noteOnboardingCheckOutcome(outcome.sourceKey, com.eventmanager.app.onboarding.CheckOutcome.Imported(outcome.result))
            }
            outcome
        }
        try {
            return work.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            if (stage.compareAndSet(LINK_READING, LINK_CANCELLED)) work.cancel()
            throw e
        }
    }

    /** Imports a CSV file next to the linked form (never replacing it). */
    suspend fun importOnboardingCsv(bytes: ByteArray): com.eventmanager.app.onboarding.LinkOutcome {
        val linker = onboardingLinker() ?: return com.eventmanager.app.onboarding.LinkOutcome.Failed("NOT_SAVED")
        return withContext(Dispatchers.IO) { linker.importCsv(bytes) }
    }

    /** Removes the linked form; the cards stay and every field becomes one filled by hand. */
    suspend fun unlinkOnboardingForm(): Boolean {
        val linker = onboardingLinker() ?: return false
        val done = withContext(Dispatchers.IO) { linker.unlink() }
        if (done) {
            onboardingConsentRefusedFor.value = ""
            _onboardingLocalCheckProblem.value = null
        }
        return done
    }

    /**
     * Asks Google, on this computer, for the access the linked form needs. Only called from the organisation admin's
     * tap on « Autoriser ». When it is given, the form is checked at once; a refused or closed screen changes nothing.
     */
    suspend fun requestOnboardingConsent(): Boolean {
        val service = _onboardingService.value ?: return false
        val source = service.source.value ?: return false
        val scopes = com.eventmanager.app.onboarding.scopesFor(source.kind)
        if (scopes.isEmpty() || !onboardingGoogleAuth.isSupported) return false
        if (!isOnboardingOrgAdmin(service)) return false
        val granted = onboardingGoogleAuth.requestScopes(scopes) is com.eventmanager.app.data.drive.DriveConsentResult.Granted
        if (granted) onOnboardingConsentGiven()
        return granted
    }

    // The reception link (organisation admin only: the rules keep its secret to them; the view model checks first).

    /** Creates the reception link; its address, null when it could not be created ([OnboardingAdminActions.create]). */
    suspend fun createOnboardingHook(): String? {
        val service = _onboardingService.value ?: return null
        return withContext(Dispatchers.IO) { onboardingAdminActions(service).create() }
    }

    /** « Nouvelle adresse », worded from the secret the server holds afterwards ([OnboardingAdminActions.rotate]). */
    suspend fun rotateOnboardingHook(forgetQuestions: Boolean): com.eventmanager.app.onboarding.HookRotation {
        val service = _onboardingService.value ?: return com.eventmanager.app.onboarding.HookRotation.Refused
        return withContext(Dispatchers.IO) { onboardingAdminActions(service).rotate(forgetQuestions) }
    }

    /** The reception link's address, read from the server ([OnboardingAdminActions.address]). */
    suspend fun onboardingHookAddress(): com.eventmanager.app.onboarding.HookAddressRead {
        val service = _onboardingService.value ?: return com.eventmanager.app.onboarding.HookAddressRead.Unreadable
        return withContext(Dispatchers.IO) { onboardingAdminActions(service).address() }
    }

    /** Removes the reception link's received fields that hold no answer. How many went; null when refused. */
    suspend fun removeOnboardingUnusedFields(): Int? {
        val service = _onboardingService.value ?: return null
        return withContext(Dispatchers.IO) { onboardingAdminActions(service).removeUnusedFields() }
    }

    /** Null while no board runs here, the update lock is engaged or the server does not answer. */
    private fun onboardingLinker(): com.eventmanager.app.onboarding.OnboardingFormLinker? {
        val service = _onboardingService.value ?: return null
        if (RequiredUpdateLock.isEngaged || !isOnboardingServerReachable()) return null
        val http = com.eventmanager.app.onboarding.google.GoogleUserHttp(onboardingGoogleAuth)
        val zone = com.eventmanager.app.data.utils.AppTimeZone.zoneId
        return com.eventmanager.app.onboarding.OnboardingFormLinker(
            service = service,
            sheets = com.eventmanager.app.onboarding.google.GoogleSheetsReader(http, zone),
            forms = com.eventmanager.app.onboarding.google.GoogleFormsReader(http, System::currentTimeMillis),
            credentialReady = { onboardingGoogleAuth.requestInitializer() != null },
            askConsent = { scopes ->
                onboardingGoogleAuth.requestScopes(scopes) is com.eventmanager.app.data.drive.DriveConsentResult.Granted
            },
            zone = zone,
            isOrgAdmin = { isOnboardingOrgAdmin(service) },
        )
    }

    /**
     * Asks the server whether the signed-in account is the admin of the organisation [service] writes to, and that
     * [service] is still the one shown: an organisation switched meanwhile gives false. False when it cannot tell.
     */
    private suspend fun isOnboardingOrgAdmin(service: com.eventmanager.app.onboarding.OnboardingService): Boolean {
        val settings = settingsManagerCached ?: return false
        return withContext(Dispatchers.IO) {
            val before = settings.resolveWritableFirebaseOrgId().trim()
            val admin = runCatching {
                com.eventmanager.app.data.remote.FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else false }
            com.eventmanager.app.onboarding.adminCheckHolds(
                isAdmin = admin,
                checkedOrgBefore = before,
                checkedOrgAfter = settings.resolveWritableFirebaseOrgId().trim(),
                serviceOrg = service.orgId,
                serviceCurrent = _onboardingService.value === service,
            )
        }
    }

    /**
     * Asks the server whether the signed-in account is the admin of the organisation this device writes to, and that
     * the organisation did not change during the question. False when it cannot tell. Needs no board service.
     */
    private suspend fun isWriteOrgAdmin(): Boolean {
        val settings = settingsManagerCached ?: return false
        return withContext(Dispatchers.IO) {
            val before = settings.resolveWritableFirebaseOrgId().trim()
            val admin = runCatching {
                com.eventmanager.app.data.remote.FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else false }
            com.eventmanager.app.onboarding.adminCheckHolds(
                isAdmin = admin,
                checkedOrgBefore = before,
                checkedOrgAfter = settings.resolveWritableFirebaseOrgId().trim(),
                serviceOrg = before,
                serviceCurrent = true,
            )
        }
    }

    private fun stopOnboardingService() {
        // The job is kept: the next session's opening check waits for it to end before it starts.
        onboardingCheckJob?.cancel()
        onboardingChecker = null
        onboardingConsentRefusedFor.value = ""
        _onboardingLocalCheckProblem.value = null
        // Nothing runs for the board any more, even if the cancelled call takes a moment to return.
        _onboardingChecking.value = false
        _onboardingCheckAbility.value = com.eventmanager.app.onboarding.CheckAbility.NO_SOURCE
        onboardingServiceJobs.forEach { it.cancel() }
        onboardingServiceJobs = emptyList()
        _onboardingService.value?.stop()
        _onboardingService.value = null
        onboardingServiceOrg = ""
        _onboardingUnseenCount.value = 0
    }

    private fun clearCertificateReview() {
        certificateReviewJobs.forEach { it.cancel() }
        certificateReviewJobs = emptyList()
        _certificateRequests.value = emptyList()
        _failedDirectSends.value = emptyList()
    }

    /** The Google account signed in on this device when known, else the device's name. */
    private suspend fun certificateApprover(): String =
        com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserEmail()?.trim()?.takeIf { it.isNotEmpty() }
            ?: certificateGmailAddress().takeIf { it.isNotEmpty() }
            // The host name lookup can block on desktop.
            ?: withContext(Dispatchers.IO) { com.eventmanager.app.platform.localDeviceName().trim().take(100) }

    suspend fun approveCertificateRequest(
        requestId: String,
        body: List<com.eventmanager.app.portal.certificate.ResolvedParagraph>,
        footer: List<com.eventmanager.app.portal.certificate.ResolvedParagraph>,
        title: String,
        signer: com.eventmanager.app.portal.certificate.CertSigner,
    ): com.eventmanager.app.portal.ApproveResult {
        val service = requirePortalService() ?: return com.eventmanager.app.portal.ApproveResult.FAILED
        return service.approveCertificate(requestId, body, footer, title, signer, certificateApprover())
    }

    suspend fun refuseCertificateRequest(requestId: String, note: String): Boolean =
        requirePortalService()?.refuseCertificate(requestId, note) ?: false

    suspend fun retryCertificateRequest(requestId: String): Boolean =
        requirePortalService()?.retryCertificate(requestId) ?: false

    /** Writes a direct certificate for [volunteer]; returns the approval id to follow with [directCertificateStatus], or null. */
    suspend fun sendDirectCertificate(
        volunteer: Volunteer,
        body: List<com.eventmanager.app.portal.certificate.ResolvedParagraph>,
        footer: List<com.eventmanager.app.portal.certificate.ResolvedParagraph>,
        title: String,
        signer: com.eventmanager.app.portal.certificate.CertSigner,
    ): String? = requirePortalService()?.sendDirectCertificate(volunteer, body, footer, title, signer, certificateApprover())

    fun directCertificateStatus(approvalId: String): kotlinx.coroutines.flow.Flow<com.eventmanager.app.portal.DirectSendStatus> =
        volunteerPortalService?.directSendStatus(approvalId)
            ?: kotlinx.coroutines.flow.flowOf(com.eventmanager.app.portal.DirectSendStatus.Pending)

    suspend fun dismissDirectCertificate(approvalId: String) {
        volunteerPortalService?.dismissDirectSend(approvalId)
    }

    /**
     * Where QR e-mails go when this device has no Gmail account: the site's Cloud Functions, which
     * the portal setup deploys. Null unless Firebase, the portal and a team sign-in are all there. The PhotoBooth
     * asks with [requirePortal] false: its mail needs the site's server, not the volunteer portal switch.
     */
    private fun siteMailTarget(requirePortal: Boolean = true): com.eventmanager.app.email.SiteMailRelay.Target? {
        if (requirePortal && !isVolunteerPortalFeatureEnabled()) return null
        val org = resolveActiveFirebaseOrgIdForWrites().trim()
        if (org.isBlank()) return null
        val uid = com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserId()?.trim().orEmpty()
        if (uid.isBlank()) return null
        val gateway = photoRequestGateway()?.takeIf { it.isAvailable() } ?: return null
        val outbox = com.eventmanager.app.email.SiteMailOutbox(gateway, org, uid, System::currentTimeMillis)
        return com.eventmanager.app.email.SiteMailRelay.Target(
            outbox = outbox,
            fromName = settingsManagerCached?.getEmailAssociationName().orEmpty(),
        )
    }

    private fun requirePortalService(): VolunteerPortalService? {
        ensureVolunteerPortalService()
        return volunteerPortalService.also {
            if (it == null) _syncError.value = "The volunteer portal needs Firebase, the portal turned on and a signed-in team account."
        }
    }

    suspend fun createVolunteerSignupForm(): VolunteerSignupForm? {
        if (!isVolunteerSignupLinkAvailable()) {
            _syncError.value = "Registration links need the volunteer portal on and the public form site."
            return null
        }
        val service = requirePortalService() ?: return null
        val settingOn = settingsManagerCached?.isVolunteerSignupReviewEnabled() != false
        val review = settingOn &&
            com.eventmanager.app.portal.reviewRequiredFor(settingOn, checkSignupReviewReadiness(service))
        // The check may take seconds: a link of the organisation switched to meanwhile is not made by the old service.
        if (volunteerPortalService !== service) return null
        return service.createSignupForm(options = com.eventmanager.app.portal.SignupFormOptions(reviewRequired = review))
            ?: null.also { _syncError.value = "Registration link could not be created. Check the connection and Firestore rules." }
    }

    // region Intégration: the card's NoctuList account

    /** Called whenever the portal service changes: mirrors its links, and forgets the readiness of the previous one. */
    private fun bindSignupForms(service: VolunteerPortalService?) {
        // Another organisation (or none): what « Créer à la main » left belongs to the previous one.
        onboardingCardOutcomes.clear()
        signupFormsJob?.cancel()
        signupFormsJob = null
        _signupForms.value = emptyList()
        _signupFormsLoaded.value = false
        resetSignupReviewReadiness()
        if (service == null) return
        signupFormsJob = viewModelScope.launch {
            combine(service.signupForms, service.signupFormsLoaded) { forms, loaded -> forms to loaded }.collect { (forms, loaded) ->
                _signupForms.value = forms
                _signupFormsLoaded.value = loaded
            }
        }
    }

    private fun resetSignupReviewReadiness() {
        signupReviewGeneration.incrementAndGet()
        signupReviewCheckRun++
        signupReviewJob?.cancel()
        signupReviewJob = null
        _signupReviewReadiness.value = null
        _signupReviewChecking.value = false
    }

    /**
     * Whether a link [service] creates may ask for validation, checked for [service]'s organisation. The answer is
     * published in [signupReviewReadiness] only when that organisation is still the one shown and nothing reset it
     * meanwhile; otherwise UNKNOWN (the link is then made without validation, or not at all).
     */
    private suspend fun checkSignupReviewReadiness(service: VolunteerPortalService): com.eventmanager.app.portal.ReviewReadiness {
        val unknown = com.eventmanager.app.portal.ReviewReadiness.UNKNOWN
        val org = volunteerPortalServiceOrg
        if (volunteerPortalService !== service || org.isBlank()) return unknown
        val settings = settingsManagerCached ?: return unknown
        val gateway = photoRequestGateway() ?: return unknown
        val generation = signupReviewGeneration.get()
        val checker = com.eventmanager.app.portal.SignupReviewReadiness(
            gateway = gateway,
            siteBase = ::guestFormSiteOrigin,
            readyVersion = settings::getSignupReviewReadyVersion,
            saveReadyVersion = settings::setSignupReviewReadyVersion,
        )
        val result = withContext(Dispatchers.IO) { checker.check(org) }
        val current = volunteerPortalService === service && volunteerPortalServiceOrg == org &&
            resolveActiveFirebaseOrgIdForWrites().trim() == org && signupReviewGeneration.get() == generation
        if (!current) return unknown
        _signupReviewReadiness.value = result
        return result
    }

    /** Checks again whether links may ask for validation (a link window opened, « Vérifier à nouveau »). */
    fun refreshSignupReviewReadiness() {
        ensureVolunteerPortalService()
        val service = volunteerPortalService ?: return
        signupReviewJob?.cancel()
        val run = ++signupReviewCheckRun
        _signupReviewChecking.value = true
        signupReviewJob = viewModelScope.launch {
            try {
                checkSignupReviewReadiness(service)
            } finally {
                if (signupReviewCheckRun == run) _signupReviewChecking.value = false
            }
        }
    }

    /**
     * The form of [view] as the link and its mail need it (« Voir le lien »): its id and organisation for the link,
     * its last day for the mail. Null when no organisation is shown.
     */
    fun signupFormOf(view: com.eventmanager.app.portal.SignupFormView): VolunteerSignupForm? {
        val org = _onboardingService.value?.orgId?.trim().orEmpty().ifBlank { volunteerPortalServiceOrg.trim() }
        if (org.isBlank() || view.formId.isBlank()) return null
        return VolunteerSignupForm(
            formId = view.formId,
            orgId = org,
            createdAt = view.createdAt,
            expiresAtMillis = view.expiresAtMillis,
            photosEnabled = false,
            reviewRequired = view.reviewRequired,
            onboardingPersonId = view.onboardingPersonId,
        )
    }

    /** The organisation a request is matched against for « Valider » (the volunteer it will link or duplicate). */
    fun signupReviewOrgId(): String =
        _onboardingService.value?.orgId?.trim().orEmpty().ifBlank { volunteerPortalServiceOrg.trim() }

    /** True while the admin area is open: « Comptes à valider » and its windows show only there. */
    val signupReviewVisible: StateFlow<Boolean> get() = _adminPanelActive

    /** The admin area opened: checked only when validation or prefill would use the answer. */
    private fun refreshSignupReviewReadinessIfUsed() {
        val settings = settingsManagerCached ?: return
        if (!settings.isVolunteerSignupReviewEnabled() && !settings.isOnboardingPrefillEnabled()) return
        refreshSignupReviewReadiness()
    }

    /** The admin area is open and on screen, no organisation switch waits for its admin, no update lock, server reachable. */
    private fun signupAdminActionsAllowed(): Boolean =
        _adminPanelActive.value && adminAreaOnScreen && !isAdminOrgReauthPending() &&
            !RequiredUpdateLock.isEngaged && isOnboardingServerReachable()

    /** [signupAdminActionsAllowed], and [service] and [portal] are still the services of the organisation shown. */
    private fun onboardingAccountWritable(
        service: com.eventmanager.app.onboarding.OnboardingService,
        portal: VolunteerPortalService,
    ): Boolean = signupAdminActionsAllowed() &&
        _onboardingService.value === service && volunteerPortalService === portal &&
        volunteerPortalServiceOrg == service.orgId && resolveActiveFirebaseOrgIdForWrites().trim() == service.orgId

    private fun onboardingAccountActions(
        service: com.eventmanager.app.onboarding.OnboardingService,
        portal: VolunteerPortalService,
    ) = com.eventmanager.app.onboarding.OnboardingAccountActions(
        service = service,
        forms = portal,
        canWrite = { onboardingAccountWritable(service, portal) },
        readiness = { checkSignupReviewReadiness(portal) },
        reviewSetting = { settingsManagerCached?.isVolunteerSignupReviewEnabled() != false },
    )

    /** The account actions for the board shown, built with the current services; null when the guards refuse. */
    private fun onboardingAccountActions(): com.eventmanager.app.onboarding.OnboardingAccountActions? {
        val service = _onboardingService.value ?: return null
        ensureVolunteerPortalService()
        val portal = volunteerPortalService ?: return null
        if (!onboardingAccountWritable(service, portal)) return null
        return onboardingAccountActions(service, portal)
    }

    /** Repairs the cards of [service] whose volunteer exists ([com.eventmanager.app.onboarding.OnboardingAccountActions.reconcile]). */
    private suspend fun reconcileOnboardingAccounts(service: com.eventmanager.app.onboarding.OnboardingService) {
        val portal = volunteerPortalService ?: return
        if (!service.loaded.value || !onboardingAccountWritable(service, portal)) return
        try {
            val repaired = onboardingAccountActions(service, portal).reconcile(volunteers.value)
            if (repaired > 0) println("Onboarding: $repaired card(s) set active from their volunteer")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            println("Onboarding: card repair failed: ${e::class.simpleName}")
        }
    }

    /** « Créer le lien »: [prefill] is empty when the site is outdated or the prefill switch is off. */
    suspend fun sendOnboardingForm(personId: String, prefill: Map<String, String>): com.eventmanager.app.onboarding.SendFormResult =
        onboardingAccountActions()?.sendForm(personId, prefill)
            ?: com.eventmanager.app.onboarding.SendFormResult.Failed(com.eventmanager.app.onboarding.SendFormResult.UNAVAILABLE)

    suspend fun cancelOnboardingForm(personId: String): Boolean = onboardingAccountActions()?.cancelForm(personId) ?: false

    /**
     * « Créer à la main »: saves the volunteer (with its portal access when [createPortalAccess]), then marks the card.
     * First: the card was updated. Second: the portal access opened, null when none was asked and the volunteer was
     * saved; `Failed("LOCKED")`, `Failed("SAVE_FAILED")` or `Failed(CardCreationOutcomes.REFUSED)` (refused by the
     * guards) when the volunteer was not saved. Nothing is saved while the card's request waits for validation. The
     * access result and a card left unmarked are also kept in [onboardingPortalGrant] and [onboardingUnlinkedCards].
     */
    suspend fun createVolunteerFromCard(
        personId: String,
        volunteer: Volunteer,
        photo: ByteArray?,
        createPortalAccess: Boolean,
    ): Pair<Boolean, PortalGrantResult?> {
        // Refused before anything is saved: reported as not saved, so the window never says the volunteer exists.
        val refused = PortalGrantResult.Failed(com.eventmanager.app.onboarding.CardCreationOutcomes.REFUSED)
        val actions = onboardingAccountActions() ?: return false to refused
        if (!actions.mayMarkActive(personId)) return false to refused
        val started = onboardingCardOutcomes.generation
        if (createPortalAccess) {
            var marked = false
            var saved: Volunteer? = null
            val grant = saveVolunteerWithPortalAccess(volunteer, photo) { created ->
                saved = created
                marked = actions.markCreatedByHand(personId, created.id)
            }
            onboardingCardOutcomes.record(started, personId, volunteer, saved, marked, grant)
            return marked to grant
        }
        if (rejectIfCrudSoftLocked("adding volunteers")) return false to PortalGrantResult.Failed("LOCKED")
        val saved = volunteerPortalHost.createVolunteer(volunteer, photo)
            ?: return false to PortalGrantResult.Failed("SAVE_FAILED")
        val marked = actions.markCreatedByHand(personId, saved.id)
        onboardingCardOutcomes.record(started, personId, volunteer, saved, marked, null)
        return marked to null
    }

    /** The access opened by « Créer à la main », with its one-time password; shown once by the board. */
    val onboardingPortalGrant: StateFlow<Pair<Volunteer, PortalGrantResult>?> get() = onboardingCardOutcomes.grant

    fun consumeOnboardingPortalGrant() = onboardingCardOutcomes.consumeGrant()

    /** Card id to the volunteer saved for it by « Créer à la main » while the card could not be marked. */
    val onboardingUnlinkedCards: StateFlow<Map<String, String>> get() = onboardingCardOutcomes.unlinked

    fun forgetOnboardingUnlinkedCard(personId: String) = onboardingCardOutcomes.forget(personId)

    /** « Lier à ce profil ». */
    suspend fun linkOnboardingPerson(personId: String, volunteerId: String): Boolean =
        onboardingAccountActions()?.linkToVolunteer(personId, volunteerId) ?: false

    /** Validates or refuses a request; needs the portal service only (it also serves the Volunteers screen). */
    suspend fun reviewSignupForm(formId: String, accept: Boolean): com.eventmanager.app.portal.ReviewOutcome {
        if (!signupAdminActionsAllowed()) return com.eventmanager.app.portal.ReviewOutcome.FAILED
        ensureVolunteerPortalService()
        val portal = volunteerPortalService ?: return com.eventmanager.app.portal.ReviewOutcome.FAILED
        return portal.reviewSignupForm(formId, accept)
    }

    /** The photo sent with a request, for the review window; null outside the admin area or when there is none. */
    suspend fun signupPhoto(form: com.eventmanager.app.portal.SignupFormView): ByteArray? {
        if (!_adminPanelActive.value || !adminAreaOnScreen) return null
        ensureVolunteerPortalService()
        return volunteerPortalService?.signupPhoto(form)
    }

    private val signupMailGmail by lazy { platformContext?.let { com.eventmanager.app.platform.createGmailAuth(it) } }

    private fun signupMailGmailSignedIn(): Boolean =
        runCatching { signupMailGmail?.isSignedIn == true }.getOrDefault(false)

    /** True when this device can send the link's mail: its own Gmail, or the site's relay. */
    fun canSendFormMail(): Boolean = signupMailGmailSignedIn() || com.eventmanager.app.email.SiteMailRelay.isAvailable()

    /**
     * Sends the link of [form] to [to] as a plain-text mail in the app's language, by this device's Gmail when it is
     * signed in, otherwise by the site's relay. Nothing of it is logged.
     */
    suspend fun sendSignupFormMail(
        to: String,
        firstName: String,
        form: VolunteerSignupForm,
        texts: com.eventmanager.app.email.SignupMailTexts,
    ): com.eventmanager.app.email.FormMailResult {
        if (!signupAdminActionsAllowed()) return com.eventmanager.app.email.FormMailResult.UNAVAILABLE
        // Only the link of a form still OPEN and in date may leave. A form the list does not hold yet (the listener
        // is a beat behind a creation) is judged on the form that was passed.
        val live = _signupForms.value.firstOrNull { it.formId == form.formId }
        val now = System.currentTimeMillis()
        if (live != null && (live.status != VolunteerSignupForm.STATUS_OPEN || live.expiresAtMillis <= now)) {
            return com.eventmanager.app.email.FormMailResult.UNAVAILABLE
        }
        if (form.expiresAtMillis in 1..now) return com.eventmanager.app.email.FormMailResult.UNAVAILABLE
        val recipient = com.eventmanager.app.portal.PortalInputValidator.cleanEmail(to) ?: return com.eventmanager.app.email.FormMailResult.FAILED
        val link = volunteerSignupUrl(form).trim()
        if (link.isEmpty()) return com.eventmanager.app.email.FormMailResult.UNAVAILABLE
        val association = settingsManagerCached?.getEmailAssociationName().orEmpty().trim()
        val text = com.eventmanager.app.email.SignupFormMail.plainText(
            texts,
            firstName,
            association,
            link,
            signupMailDate(form.expiresAtMillis),
        )
        val subject = com.eventmanager.app.email.SignupFormMail.subject(texts, association)
        return sendPlainMail(recipient, subject, text)
    }

    /**
     * Sends [text] to [to] as a plain-text mail, by this device's Gmail when it is signed in, otherwise by the site's
     * relay. The callers check their own guards first. Nothing of it is logged.
     */
    private suspend fun sendPlainMail(to: String, subject: String, text: String): com.eventmanager.app.email.FormMailResult {
        val recipient = com.eventmanager.app.portal.PortalInputValidator.cleanEmail(to) ?: return com.eventmanager.app.email.FormMailResult.FAILED
        val html = com.eventmanager.app.email.SignupFormMail.html(text)
        val gmail = signupMailGmail
        if (gmail != null && signupMailGmailSignedIn()) {
            val sent = try {
                gmail.sendEmail(recipient, subject, html)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            return if (sent) com.eventmanager.app.email.FormMailResult.SENT else com.eventmanager.app.email.FormMailResult.FAILED
        }
        if (!com.eventmanager.app.email.SiteMailRelay.isAvailable()) return com.eventmanager.app.email.FormMailResult.UNAVAILABLE
        val outcome = com.eventmanager.app.email.SiteMailRelay.sendWithFailure(recipient) {
            com.eventmanager.app.email.MimeEmailBuilder.buildMultipartRelatedEmail(
                to = recipient,
                subject = subject,
                plainText = text,
                htmlContent = html,
                attachments = emptyList(),
            )
        }
        return when (outcome.result) {
            com.eventmanager.app.email.SiteMailResult.Sent -> com.eventmanager.app.email.FormMailResult.SENT
            com.eventmanager.app.email.SiteMailResult.Unavailable -> com.eventmanager.app.email.FormMailResult.UNAVAILABLE
            else -> com.eventmanager.app.email.FormMailResult.FAILED
        }
    }

    // Intégration, Part 4: the card's Google Workspace account (desktop, organisation admin, the switch on).

    /** This device can create a Workspace account: a computer with the Google sign-in that hands out a token. */
    fun workspaceCreationSupported(): Boolean = platformContext?.isDesktop == true && workspaceGoogleAuth.isSupported

    /**
     * The domains an account may be created on: the simulated Workspace's own while it acts here (nothing of the
     * organisation's settings is used or changed), else the NoctuSpace Google Workspace domains.
     */
    fun workspaceVerifiedDomains(): List<String> {
        val simulation = workspaceSimulation
        // A scenario with a domain that is not a test one: no domain at all, so nothing is created or reset.
        if (simulation != null) return workspaceSimulationDomains().takeIf { workspaceSimulationUnsafeDomains().isEmpty() }.orEmpty()
        return settingsManagerCached?.volunteerPortalGoogleDomains().orEmpty()
    }

    /** The Google account the Workspace accounts are created with on this device; null while none was chosen. */
    fun workspaceGoogleAccount(): String? {
        val simulation = workspaceSimulation
        if (simulation != null) return runCatching { simulation.adminAccount() }.getOrNull()
        return runCatching { workspaceGoogleAuth.accountEmail() }.getOrNull()
    }

    /**
     * The runs of the Workspace windows, held here so a result outlives its window until the admin has read it. A
     * run is only shown on the board of its own organisation, and only inside the admin area.
     */
    val workspaceRuns = com.eventmanager.app.onboarding.workspace.WorkspaceRuns(viewModelScope)

    /**
     * The organisation changed or Firebase signed out: the next admin may be someone else. Every Workspace run is
     * dropped (a password not read yet included: « Renvoyer le mail » gives a new one), and the Workspace's own
     * Google credential is removed, so the next admin chooses their own Google account. An idle return to the
     * welcome screen keeps both.
     */
    private fun forgetWorkspaceSession() {
        workspaceRuns.clear()
        // The token store is a file: off the main thread.
        viewModelScope.launch(Dispatchers.IO) { runCatching { workspaceGoogleAuth.forget() } }
    }

    /**
     * Every Workspace result held for the board: the runs, the cached actions (built for one value of the switch) and
     * the times of the last card reads. The Google credential stays.
     */
    private fun dropWorkspaceResults() {
        workspaceRuns.clear()
        synchronized(this) { workspaceActionsFor = null }
        synchronized(workspaceRefreshedAt) { workspaceRefreshedAt.clear() }
    }

    /** The simulated Workspace is on (« Workspace fictif » on this computer): the screens say so. */
    val workspaceSimulated: Boolean get() = workspaceSimulation != null

    /** The simulated Workspace's domains, for its marker; empty when its scenario cannot be read. */
    fun workspaceSimulationDomains(): List<String> = workspaceSimulation?.scenario()?.domains.orEmpty()

    /** The simulated Workspace keeps the welcome mail to itself: nothing really goes out. */
    fun workspaceMailSimulated(): Boolean =
        workspaceSimulation?.mail() == com.eventmanager.app.onboarding.workspace.SimulatedMail.SIMULATED

    /**
     * Simulation only: the person behind the card's account signs in for the first time and chooses a password,
     * then the card is read again at once (« Compte actif »). Same guards as any Workspace write.
     */
    suspend fun simulateWorkspaceFirstSignIn(personId: String): Boolean {
        val simulation = workspaceSimulation ?: return false
        val service = workspaceWritableService() ?: return false
        val person = workspaceActiveCard(service, personId) ?: return false
        // A real account on the card is only shown in the simulation.
        if (!person.workspace.sim) return false
        val address = person.workspace.email.trim().takeIf { it.isNotEmpty() } ?: return false
        if (!withContext(Dispatchers.IO) { simulation.markSignedIn(address) }) return false
        synchronized(workspaceRefreshedAt) { workspaceRefreshedAt.remove(personId) }
        // A read already running for this card makes this one give up: the card follows at its next opening.
        withContext(Dispatchers.IO) { workspaceActions(service).refresh(person) }
        return true
    }

    /**
     * Simulation only: « Effacer le compte fictif » removes the card's simulated account (never a real one, checked
     * in the transaction), so the card can get a real account later. Same guards as any Workspace write. The
     * account stays in the simulated Workspace's own file.
     */
    suspend fun clearSimulatedWorkspaceAccount(personId: String): Boolean {
        workspaceSimulation ?: return false
        val service = workspaceWritableService() ?: return false
        val person = service.people.value.firstOrNull { it.id == personId } ?: return false
        if (!person.workspace.sim) return false
        val cleared = withContext(Dispatchers.IO) { service.clearSimulatedWorkspace(personId) }
        if (cleared) workspaceActions(service).forget(personId)
        return cleared
    }

    /**
     * The simulated Workspace's domains that are not test ones (".example", ".test", ".invalid"): while there is one,
     * the simulation refuses every creation and its banner says why. Empty outside the simulation.
     */
    fun workspaceSimulationUnsafeDomains(): List<String> =
        workspaceSimulation?.scenario()?.let { com.eventmanager.app.onboarding.workspace.unsafeSimulationDomains(it.domains) }.orEmpty()

    /** What the signed-in admin's Google consent on this device allows (accounts, groups and units). */
    fun workspaceConsentLevel(): com.eventmanager.app.onboarding.workspace.WorkspaceConsent {
        if (!workspaceCreationSupported()) return com.eventmanager.app.onboarding.workspace.WorkspaceConsent.NONE
        val simulation = workspaceSimulation
        val granted = if (simulation != null) {
            runCatching { simulation.grantedScopes() }.getOrDefault(emptySet())
        } else {
            runCatching { workspaceGoogleAuth.grantedScopes() }.getOrDefault(emptySet())
        }
        return com.eventmanager.app.onboarding.workspace.workspaceConsent(granted)
    }

    /** The signed-in admin already gave the Directory access to accounts on this device. */
    fun workspaceConsentGranted(): Boolean =
        workspaceConsentLevel() != com.eventmanager.app.onboarding.workspace.WorkspaceConsent.NONE

    /**
     * Asks Google for the Directory access (accounts, groups, units, together), from the organisation admin's tap
     * only, under the guards of a write. True when accounts may be created afterwards; the groups and units may
     * still be missing when the admin unticked them ([workspaceConsentLevel]).
     */
    suspend fun requestWorkspaceConsent(): Boolean {
        workspaceWritableService() ?: return false
        val simulation = workspaceSimulation
        if (simulation != null) {
            // The simulated consent page: no browser, no Google account.
            withContext(Dispatchers.IO) { simulation.requestConsent() }
        } else {
            // The Workspace's own credential: the account chooser opens, the sign-in credential is never replaced.
            workspaceGoogleAuth.requestScopes(com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth.WORKSPACE_SCOPES)
        }
        return workspaceConsentGranted()
    }

    /** The Workspace's groups, for the window and the settings; null when no Workspace write may start here. */
    suspend fun loadWorkspaceGroups(): com.eventmanager.app.onboarding.workspace.DirectoryResult<List<com.eventmanager.app.onboarding.workspace.WorkspaceGroup>>? {
        workspaceWritableService() ?: return null
        return withContext(Dispatchers.IO) { workspaceDirectory().listGroups() }
    }

    /** The Workspace's organisational units, the root first; null when no Workspace write may start here. */
    suspend fun loadWorkspaceOrgUnits(): com.eventmanager.app.onboarding.workspace.DirectoryResult<List<com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit>>? {
        workspaceWritableService() ?: return null
        return withContext(Dispatchers.IO) { workspaceDirectory().listOrgUnits() }
    }

    private fun workspaceDirectory() = com.eventmanager.app.onboarding.workspace.WorkspaceDirectory(
        workspaceSimulation?.http ?: com.eventmanager.app.onboarding.workspace.GoogleDirectoryHttp(workspaceGoogleAuth),
    )

    /** The volunteer profile the card is linked to, when it still exists. */
    private fun workspaceProfileOf(person: com.eventmanager.app.onboarding.OnboardingPerson): Volunteer? =
        person.account.volunteerId.trim().takeIf { it.isNotEmpty() }?.let { id -> _volunteers.value.firstOrNull { it.id == id } }

    private fun Volunteer.hasWorkspacePhoto(): Boolean =
        (profilePhotoUrl.isStoredProfilePhotoRef() || profilePhotoPath.isStoredProfilePhotoRef()) &&
            !com.eventmanager.app.data.remote.isProfilePhotoCleared(profilePhotoPath, profilePhotoUrl)

    /** What the card gives the new account without asking: the linked profile's photo, the phone. */
    fun workspaceCardDetails(
        person: com.eventmanager.app.onboarding.OnboardingPerson,
        fields: List<com.eventmanager.app.onboarding.OnboardingField>,
    ): com.eventmanager.app.onboarding.workspace.WorkspaceCardDetails {
        val profile = workspaceProfileOf(person)
        return com.eventmanager.app.onboarding.workspace.workspaceCardDetails(
            cardPhone = com.eventmanager.app.onboarding.valueOf(person, fields, com.eventmanager.app.onboarding.OnboardingTarget.PHONE),
            profilePhone = profile?.phoneNumber.orEmpty(),
            hasPhoto = profile?.hasWorkspacePhoto() == true,
        )
    }

    /** The linked profile's photo for the Workspace account; read from Storage only when the photo step comes. */
    private suspend fun workspacePhotoOf(
        service: com.eventmanager.app.onboarding.OnboardingService,
        personId: String,
    ): com.eventmanager.app.onboarding.workspace.WorkspacePhoto {
        val person = service.people.value.firstOrNull { it.id == personId } ?: return com.eventmanager.app.onboarding.workspace.WorkspacePhoto.None
        val profile = workspaceProfileOf(person)?.takeIf { it.hasWorkspacePhoto() } ?: return com.eventmanager.app.onboarding.workspace.WorkspacePhoto.None
        val bytes = runCatching {
            downloadProfilePhotoBytes(platformContext, profile.profilePhotoUrl, profile.resolvedProfilePhotoPath())
        }.getOrNull()
        return if (bytes == null || bytes.isEmpty()) {
            com.eventmanager.app.onboarding.workspace.WorkspacePhoto.Unreadable
        } else {
            com.eventmanager.app.onboarding.workspace.WorkspacePhoto.Image(bytes)
        }
    }

    /** The address the window proposes: the Workspace rule, else the NoctuSpace one; "" when there is none. */
    fun proposedWorkspaceAddressFor(
        person: com.eventmanager.app.onboarding.OnboardingPerson,
        fields: List<com.eventmanager.app.onboarding.OnboardingField>,
    ): String {
        val settings = settingsManagerCached ?: return ""
        val draft = com.eventmanager.app.onboarding.volunteerDraft(person, fields)
        return com.eventmanager.app.onboarding.workspace.proposedWorkspaceAddress(
            settings.onboardingWorkspaceTemplate(),
            settings.volunteerPortalGoogleTemplate(),
            draft.firstName,
            draft.lastName,
        )
    }

    private var workspaceActionsFor: Pair<com.eventmanager.app.onboarding.OnboardingService, com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions>? = null

    /**
     * Subject of the welcome mail of the call running, given by the UI in the app's language. Only read by the
     * actions' mail sender, which has no subject parameter; every caller passes the same string resource.
     */
    @Volatile
    private var workspaceMailSubject: String = ""

    /** One actions object per board, so a card's run lock outlives a call; its writes check the board is still shown. */
    private fun workspaceActions(service: com.eventmanager.app.onboarding.OnboardingService): com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions =
        synchronized(this) {
            workspaceActionsFor?.takeIf { it.first === service }?.second
                ?: com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions(
                    directory = workspaceDirectory(),
                    saveCard = { personId, workspace ->
                        // Once Google holds the account, the card must learn of it: only another organisation or
                        // the update lock stop the write here (not the admin area left, not a reachability flicker);
                        // the bounded transaction decides the rest.
                        if (resolveActiveFirebaseOrgIdForWrites().trim() == service.orgId && !RequiredUpdateLock.isEngaged) {
                            service.setWorkspace(personId, workspace)
                        } else {
                            com.eventmanager.app.onboarding.WorkspaceWrite.Failed
                        }
                    },
                    readCard = { personId -> service.workspaceOnServer(personId) },
                    sendMail = { to, text ->
                        when (workspaceSimulation?.mail()) {
                            // Simulated Workspace: the mail is kept back and reported sent, or fails on purpose.
                            com.eventmanager.app.onboarding.workspace.SimulatedMail.SIMULATED -> true
                            com.eventmanager.app.onboarding.workspace.SimulatedMail.FAIL -> false
                            com.eventmanager.app.onboarding.workspace.SimulatedMail.REAL, null ->
                                sendPlainMail(to, workspaceMailSubject, text) == com.eventmanager.app.email.FormMailResult.SENT
                        }
                    },
                    newPassword = { com.eventmanager.app.portal.PortalPasswordGenerator.generate() },
                    now = { System.currentTimeMillis() },
                    verifiedDomains = { workspaceVerifiedDomains() },
                    otherCardHas = { personId, address ->
                        service.people.value.any {
                            it.id != personId && it.status != com.eventmanager.app.onboarding.OnboardingStatus.DELETED &&
                                it.workspace.email.trim().equals(address.trim(), ignoreCase = true)
                        }
                    },
                    photoOf = { personId -> workspacePhotoOf(service, personId) },
                    simulated = workspaceSimulation != null,
                ).also { workspaceActionsFor = service to it }
        }

    /**
     * The board's service when a Workspace write may start: the switch on, a computer that can create, Firebase, the
     * admin area shown, no update lock, the server reachable, and the caller organisation admin. Null otherwise.
     */
    private suspend fun workspaceWritableService(): com.eventmanager.app.onboarding.OnboardingService? = workspaceWriteGate().first

    /** [workspaceWritableService], with the reason the window can show when it is null and the app can tell why. */
    private suspend fun workspaceWriteGate(): Pair<com.eventmanager.app.onboarding.OnboardingService?, com.eventmanager.app.onboarding.workspace.NotAllowedReason?> {
        val settings = settingsManagerCached ?: return null to null
        val service = _onboardingService.value ?: return null to null
        if (!settings.isOnboardingWorkspaceEnabled()) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.OFF
        if (!workspaceCreationSupported() || getActiveBackendType() != BackendType.FIREBASE) return null to null
        if (RequiredUpdateLock.isEngaged) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.LOCKED
        if (!isOnboardingServerReachable()) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.OFFLINE
        if (!signupAdminActionsAllowed()) return null to null
        if (!isOnboardingOrgAdmin(service)) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.NOT_ADMIN
        return if (_onboardingService.value === service) service to null else null to null
    }

    private fun workspaceMailText(
        defaultMailText: String,
        firstName: String,
        address: String,
    ): (String) -> String {
        val settings = settingsManagerCached
        val template = settings?.onboardingWorkspaceMail().orEmpty()
        val association = settings?.getEmailAssociationName().orEmpty().trim()
        return { password ->
            com.eventmanager.app.onboarding.workspace.welcomeMailText(template, defaultMailText, firstName, address, password, association)
        }
    }

    /**
     * Creates the card's Workspace account at [address] and mails the temporary password to [personalEmail]
     * ([com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions.create]). The password leaves only in the
     * outcome. [mailSubject] and [defaultMailText] are the UI's string resources. [suggestFrom] and [suggestAfter]
     * say where the last refused suggestion came from, so a taken address is not suggested again. [groups] (their
     * addresses) are joined after the mail, [orgUnitPath] is the unit ("" Google's default); the photo and the
     * phone come from the card ([workspaceCardDetails]). [onStep] follows the run.
     */
    suspend fun createWorkspaceAccount(
        personId: String,
        address: String,
        personalEmail: String,
        mailSubject: String,
        defaultMailText: String,
        suggestFrom: String? = null,
        suggestAfter: Int = 1,
        groups: List<String> = emptyList(),
        orgUnitPath: String = "",
        onStep: (com.eventmanager.app.onboarding.workspace.WorkspaceStep) -> Unit = {},
    ): com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome {
        val target = workspaceCreationTarget(personId, address)
        val (service, person, clean) = target.first ?: return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(target.second)
        val fields = service.fields.value
        val draft = com.eventmanager.app.onboarding.volunteerDraft(person, fields)
        val details = workspaceCardDetails(person, fields)
        val extras = com.eventmanager.app.onboarding.workspace.WorkspaceExtras(
            groups = groups,
            orgUnitPath = orgUnitPath.trim().takeIf { it.startsWith("/") }.orEmpty(),
            phone = details.phone,
            recoveryPhone = details.recoveryPhone,
            photo = details.photo,
        )
        workspaceMailSubject = mailSubject
        return withContext(Dispatchers.IO) {
            workspaceActions(service).create(
                person, draft.firstName, draft.lastName, clean, personalEmail, suggestFrom, suggestAfter,
                extras = extras,
                onStep = onStep,
                mailText = workspaceMailText(defaultMailText, draft.firstName, clean),
            )
        }
    }

    /**
     * Ties the unused account at [address] (a creation whose answer was lost) to the card and mails it a new
     * temporary password ([com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions.attach]). Same guards as
     * [createWorkspaceAccount].
     */
    suspend fun attachWorkspaceAccount(
        personId: String,
        address: String,
        personalEmail: String,
        mailSubject: String,
        defaultMailText: String,
        groups: List<String> = emptyList(),
        onStep: (com.eventmanager.app.onboarding.workspace.WorkspaceStep) -> Unit = {},
    ): com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome {
        val target = workspaceCreationTarget(personId, address)
        val (service, person, clean) = target.first ?: return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(target.second)
        val fields = service.fields.value
        val draft = com.eventmanager.app.onboarding.volunteerDraft(person, fields)
        val photo = workspaceCardDetails(person, fields).photo
        workspaceMailSubject = mailSubject
        return withContext(Dispatchers.IO) {
            workspaceActions(service).attach(
                person, clean, personalEmail, groups, photo, onStep,
                firstName = draft.firstName,
                lastName = draft.lastName,
                mailText = workspaceMailText(defaultMailText, draft.firstName, clean),
            )
        }
    }

    /**
     * « Terminer »: tries again what a creation left on the card (groups, photo), with the same guards as a resend
     * ([com.eventmanager.app.onboarding.workspace.WorkspaceAccountActions.finish]). Never a new password.
     */
    suspend fun finishWorkspaceAccount(
        personId: String,
        onStep: (com.eventmanager.app.onboarding.workspace.WorkspaceStep) -> Unit = {},
    ): com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome {
        val (service, refused) = workspaceWriteGate()
        if (service == null) return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(refused)
        val person = workspaceActiveCard(service, personId)
            ?: return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(com.eventmanager.app.onboarding.workspace.NotAllowedReason.CARD)
        return withContext(Dispatchers.IO) { workspaceActions(service).finish(person, onStep) }
    }

    /**
     * The board, the active card and the cleaned address when an account may be created or attached there: the
     * address passes [com.eventmanager.app.onboarding.workspace.checkWorkspaceAddress] and every write guard holds.
     */
    private suspend fun workspaceCreationTarget(
        personId: String,
        address: String,
    ): Pair<Triple<com.eventmanager.app.onboarding.OnboardingService, com.eventmanager.app.onboarding.OnboardingPerson, String>?, com.eventmanager.app.onboarding.workspace.NotAllowedReason?> {
        settingsManagerCached ?: return null to null
        if (workspaceSimulationUnsafeDomains().isNotEmpty()) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.SIM_DOMAINS
        val domains = workspaceVerifiedDomains()
        if (domains.isEmpty()) return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.NO_DOMAINS
        val check = com.eventmanager.app.onboarding.workspace.checkWorkspaceAddress(address, domains)
        if (check != com.eventmanager.app.onboarding.workspace.AddressCheck.OK) return null to null
        val (service, refused) = workspaceWriteGate()
        if (service == null) return null to refused
        val person = workspaceActiveCard(service, personId) ?: return null to com.eventmanager.app.onboarding.workspace.NotAllowedReason.CARD
        val clean = com.eventmanager.app.portal.PortalInputValidator.cleanEmail(address) ?: return null to null
        return Triple(service, person, clean) to null
    }

    private fun workspaceActiveCard(service: com.eventmanager.app.onboarding.OnboardingService, personId: String) =
        service.people.value.firstOrNull { it.id == personId && it.status == com.eventmanager.app.onboarding.OnboardingStatus.ACTIVE }

    /**
     * A new temporary password for the card's account, mailed to [personalEmail]; offered in CREATED and MAIL_SENT on
     * an active card, and only for an account that may be reset (never used, no administrator, a verified domain).
     */
    suspend fun resendWorkspaceMail(
        personId: String,
        personalEmail: String,
        mailSubject: String,
        defaultMailText: String,
    ): com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome {
        val (service, refused) = workspaceWriteGate()
        if (service == null) return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(refused)
        val person = workspaceActiveCard(service, personId)
            ?: return com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome.NotAllowed(com.eventmanager.app.onboarding.workspace.NotAllowedReason.CARD)
        val draft = com.eventmanager.app.onboarding.volunteerDraft(person, service.fields.value)
        workspaceMailSubject = mailSubject
        return withContext(Dispatchers.IO) {
            workspaceActions(service).resend(
                person, personalEmail,
                workspaceMailText(defaultMailText, draft.firstName, person.workspace.email.trim()),
            )
        }
    }

    /**
     * « Ignorer le reste »: what a creation left on the card (groups, photo) is dropped for good, under the guards
     * of a write. Nothing changes at Google.
     */
    suspend fun dismissWorkspacePending(personId: String): Boolean {
        val service = workspaceWritableService() ?: return false
        val person = workspaceActiveCard(service, personId) ?: return false
        return withContext(Dispatchers.IO) { workspaceActions(service).dismissPending(person) }
    }

    private val workspaceRefreshedAt = mutableMapOf<String, Long>()

    /** Reads the card's account and marks it DONE after the first sign-in; nothing without the consent, once a minute per card. */
    fun refreshWorkspaceAccount(personId: String) {
        if (!workspaceConsentGranted()) return
        val service = _onboardingService.value ?: return
        val person = service.people.value.firstOrNull { it.id == personId } ?: return
        if (person.status != com.eventmanager.app.onboarding.OnboardingStatus.ACTIVE) return
        val state = person.workspace.state
        if (state != com.eventmanager.app.onboarding.WorkspaceState.CREATED && state != com.eventmanager.app.onboarding.WorkspaceState.MAIL_SENT) return
        val now = System.currentTimeMillis()
        synchronized(workspaceRefreshedAt) {
            val last = workspaceRefreshedAt[personId]
            if (last != null && now - last < 60_000L) return
            workspaceRefreshedAt[personId] = now
        }
        viewModelScope.launch {
            val writable = workspaceWritableService() ?: return@launch
            if (writable !== service) return@launch
            withContext(Dispatchers.IO) { workspaceActions(service).refresh(person) }
        }
    }

    /** The link's last day, written out in the app's language (« 27 décembre 2026 »). */
    private fun signupMailDate(millis: Long): String {
        val locale = java.util.Locale.forLanguageTag(currentLanguageCode().replace('_', '-'))
        val date = java.time.Instant.ofEpochMilli(millis).atZone(com.eventmanager.app.data.utils.AppTimeZone.zoneId).toLocalDate()
        return date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(locale))
    }

    // endregion

    suspend fun checkVolunteerSignupForm(form: VolunteerSignupForm): SignupFormState =
        volunteerPortalService?.signupFormState(form) ?: SignupFormState.Waiting

    suspend fun grantVolunteerPortalAccess(volunteer: Volunteer): PortalGrantResult {
        if (rejectIfCrudSoftLocked("updating volunteers")) return PortalGrantResult.Failed("LOCKED")
        val service = requirePortalService() ?: return PortalGrantResult.Failed("UNAVAILABLE")
        return service.grantAccess(tagVolunteerWithActiveOrg(volunteer))
    }

    /** App language, used for the Firebase e-mails sent to volunteers. */
    fun currentLanguageCode(): String = settingsManagerCached?.getLanguage() ?: "en"

    /**
     * "Add volunteer" with the portal switch on: saves the profile first, then opens the portal
     * access (account + password shown once, no e-mail).
     */
    suspend fun addVolunteerWithPortalAccess(
        volunteer: Volunteer,
        profilePhotoJpeg: ByteArray?,
    ): PortalGrantResult = saveVolunteerWithPortalAccess(volunteer, profilePhotoJpeg)

    /** [addVolunteerWithPortalAccess]; [onSaved] runs once the profile is saved, before the access is opened. */
    private suspend fun saveVolunteerWithPortalAccess(
        volunteer: Volunteer,
        profilePhotoJpeg: ByteArray?,
        onSaved: suspend (Volunteer) -> Unit = {},
    ): PortalGrantResult {
        if (rejectIfCrudSoftLocked("adding volunteers")) return PortalGrantResult.Failed("LOCKED")
        val created = volunteerPortalHost.createVolunteer(volunteer, profilePhotoJpeg)
            ?: return PortalGrantResult.Failed("SAVE_FAILED")
        onSaved(created)
        return grantVolunteerPortalAccess(created)
    }

    suspend fun sendVolunteerPortalPasswordReset(volunteer: Volunteer, languageCode: String): Boolean =
        requirePortalService()?.sendPasswordReset(volunteer, languageCode) ?: false

    suspend fun assignVolunteerPortalGoogleAccount(volunteer: Volunteer, email: String): String? {
        if (rejectIfCrudSoftLocked("updating volunteers")) return "SAVE_FAILED"
        val service = requirePortalService() ?: return "SAVE_FAILED"
        return service.assignGoogleAccount(tagVolunteerWithActiveOrg(volunteer), email)
    }

    suspend fun removeVolunteerPortalGoogleAccount(volunteer: Volunteer): Boolean {
        if (rejectIfCrudSoftLocked("updating volunteers")) return false
        val service = requirePortalService() ?: return false
        return service.removeGoogleAccount(tagVolunteerWithActiveOrg(volunteer))
    }

    /**
     * A deleted volunteer loses portal access and the portal forgets them (page, QR, photos,
     * requests, Google link). No portal service: nothing to do.
     */
    private suspend fun forgetPortalVolunteer(volunteer: Volunteer) {
        val current = repository.getVolunteerById(volunteer.id) ?: volunteer
        if (current.portalGoogleUid.isBlank() && current.portalUid.isBlank()) return
        ensureVolunteerPortalService()
        volunteerPortalService?.forgetVolunteer(current)
    }

    suspend fun revokeVolunteerPortalAccess(volunteer: Volunteer): Boolean {
        if (rejectIfCrudSoftLocked("updating volunteers")) return false
        val service = requirePortalService() ?: return false
        return service.revokeAccess(tagVolunteerWithActiveOrg(volunteer))
    }

    private val _guestPortalAutoGrant = MutableStateFlow<Pair<Guest, PortalGrantResult>?>(null)

    /** Access opened by `volunteer_portal_auto_access` for a guest just added: its password, shown once. */
    val guestPortalAutoGrant: StateFlow<Pair<Guest, PortalGrantResult>?> = _guestPortalAutoGrant.asStateFlow()

    fun consumeGuestPortalAutoGrant() {
        _guestPortalAutoGrant.value = null
    }

    /** A guest added in the app gets its access right away (no e-mail): same switch as volunteers, guest space on. */
    fun guestPortalAutoAccessApplies(guest: Guest): Boolean = guestAutoAccessApplies(
        guest,
        portalOn = isVolunteerPortalFeatureEnabled(),
        autoAccess = settingsManagerCached?.isVolunteerPortalAutoAccess() == true,
        guestSpaceOn = settingsManagerCached?.isGuestPortalEnabled() == true,
    )

    /** GUEST registration links need the guest space on as well. */
    fun isGuestSignupLinkAvailable(): Boolean =
        isVolunteerSignupLinkAvailable() && settingsManagerCached?.isGuestPortalEnabled() == true

    /** A registration link that creates a permanent guest of [venueName]. */
    suspend fun createGuestSignupForm(venueName: String): VolunteerSignupForm? {
        if (!isGuestSignupLinkAvailable()) {
            _syncError.value = "Guest registration links need the portal, the guest space and the public form site."
            return null
        }
        return requirePortalService()?.createSignupForm(PortalHolderKind.GUEST, venueName)
            ?: null.also { _syncError.value = "Registration link could not be created. Check the connection and Firestore rules." }
    }

    suspend fun grantGuestPortalAccess(guest: Guest): PortalGrantResult {
        if (rejectIfCrudSoftLocked("updating guests")) return PortalGrantResult.Failed("LOCKED")
        val service = requirePortalService() ?: return PortalGrantResult.Failed("UNAVAILABLE")
        return service.grantGuestAccess(tagGuestWithActiveOrg(guest))
    }

    /** "Add guest" with portal access: saves the guest first, then opens the access (password shown once, no e-mail). */
    suspend fun addGuestWithPortalAccess(guest: Guest, profilePhotoJpeg: ByteArray?): PortalGrantResult {
        if (rejectIfCrudSoftLocked("adding guests")) return PortalGrantResult.Failed("LOCKED")
        val created = volunteerPortalHost.createGuest(guest, profilePhotoJpeg)
            ?: return PortalGrantResult.Failed("SAVE_FAILED")
        return grantGuestPortalAccess(created)
    }

    suspend fun sendGuestPortalPasswordReset(guest: Guest, languageCode: String): Boolean =
        requirePortalService()?.sendGuestPasswordReset(guest, languageCode) ?: false

    private fun temporaryGroupAccess(): TemporaryGuestPortalAccess? {
        val service = requirePortalService() ?: return null
        return TemporaryGuestPortalAccess(
            orgId = volunteerPortalServiceOrg,
            host = volunteerPortalHost,
            authClientFactory = { PortalAuthClient(it) },
            republish = { service.republish() },
        )
    }

    /** Opens the web space of the guest's whole temporary group. Sends no e-mail. */
    suspend fun openTemporaryGroupPortal(guest: Guest): TemporaryGroupAccessResult {
        if (rejectIfCrudSoftLocked("updating guests")) return TemporaryGroupAccessResult.Failed("LOCKED")
        val access = temporaryGroupAccess() ?: return TemporaryGroupAccessResult.Failed("PORTAL_OFF")
        return access.open(temporaryGuestBatch(guest))
    }

    suspend fun closeTemporaryGroupPortal(guest: Guest): Boolean {
        if (rejectIfCrudSoftLocked("updating guests")) return false
        val access = temporaryGroupAccess() ?: return false
        return access.close(temporaryGuestBatch(guest))
    }

    /** Address the group's account was opened for, or null when the space is closed. */
    fun temporaryGroupPortalEmail(guest: Guest): String? =
        TemporaryGuestPortalAccess.openedForAddress(temporaryGuestBatch(guest))

    /** Sends the Firebase "set your password" mail to the group's account address, on the admin's request only. */
    suspend fun sendTemporaryGroupPasswordReset(guest: Guest, languageCode: String): Boolean {
        if (requirePortalService() == null) return false
        val email = temporaryGroupPortalEmail(guest) ?: return false
        return PortalAuthClient(volunteerPortalHost.apiKey()).sendPasswordReset(email, languageCode) is PortalAuthResult.Sent
    }

    suspend fun revokeGuestPortalAccess(guest: Guest): Boolean {
        if (rejectIfCrudSoftLocked("updating guests")) return false
        val service = requirePortalService() ?: return false
        return service.revokeGuestAccess(tagGuestWithActiveOrg(guest))
    }

    suspend fun assignGuestPortalGoogleAccount(guest: Guest, email: String): String? {
        if (rejectIfCrudSoftLocked("updating guests")) return "SAVE_FAILED"
        val service = requirePortalService() ?: return "SAVE_FAILED"
        return service.assignGuestGoogleAccount(tagGuestWithActiveOrg(guest), email)
    }

    suspend fun removeGuestPortalGoogleAccount(guest: Guest): Boolean {
        if (rejectIfCrudSoftLocked("updating guests")) return false
        val service = requirePortalService() ?: return false
        return service.removeGuestGoogleAccount(tagGuestWithActiveOrg(guest))
    }

    /** A deleted permanent guest: the portal forgets its page, QR and requests, keeping what the account still uses. */
    private suspend fun forgetPortalGuest(guest: Guest) {
        val current = repository.getGuestByNanoId(guest.nanoId) ?: guest
        if (current.portalGoogleUid.isBlank() && current.portalUid.isBlank()) return
        ensureVolunteerPortalService()
        volunteerPortalService?.forgetGuest(current)
    }

    private val volunteerPortalHost = object : VolunteerPortalHost {
        override val deviceId: String
            get() = settingsManagerCached?.getOrCreatePersistentDeviceId().orEmpty()

        override fun apiKey(): String = settingsManagerCached?.getFirebaseApiKey().orEmpty()
        override fun currencyCode(): String = settingsManagerCached?.getCurrencyCode() ?: "CHF"
        override fun associationName(): String = settingsManagerCached?.getEmailAssociationName().orEmpty()
        override fun dateOffsetHours(): Int = settingsManagerCached?.getDateChangeOffsetHours() ?: 0
        override fun institutionLogoPng(): String =
            if (settingsManagerCached?.isVolunteerPortalShowLogo() == false) "" else settingsManagerCached?.getInstitutionLogoPng().orEmpty()
        override fun profilePhotosEnabled(): Boolean = isProfilePhotoUploadEnabled()
        override fun portalQrEnabled() = settingsManagerCached?.isVolunteerPortalQrEnabled() != false
        override fun certificateEnabled(): Boolean = settingsManagerCached?.isVolunteerPortalCertificateEnabled() == true
        override fun certificateTemplate() = settingsManagerCached?.volunteerPortalCertificateTemplate()
        override fun benefitsInfoEnabled(): Boolean = settingsManagerCached?.isVolunteerPortalBenefitsInfoEnabled() == true
        override fun benefitsInfo() = settingsManagerCached?.volunteerPortalBenefitsInfo()
        override fun certificateLogoPng(): String = settingsManagerCached?.getInstitutionLogoPng().orEmpty()
        override fun guestPortalEnabled(): Boolean = settingsManagerCached?.isGuestPortalEnabled() == true
        override fun temporaryGuestPortalEnabled(): Boolean = settingsManagerCached?.isTemporaryGuestPortalEnabled() == true
        override fun portalValidateEnabled(): Boolean = settingsManagerCached?.isGuestFormsPortalValidateEnabled() == true
        override fun temporaryGuestCreditsEnabled(): Boolean = settingsManagerCached?.isTemporaryGuestCreditsEnabled() == true
        override fun venueAccessNames(): Map<String, String> =
            settingsManagerCached?.getTemporaryGuestVenueAccesses().orEmpty().associate { it.id to it.name }
        override fun venueAccessCatalog(): List<VenueAccess> =
            settingsManagerCached?.getTemporaryGuestVenueAccesses().orEmpty()
        override fun activeVenueNames(): Set<String> =
            _venues.value.filter { it.isActive }.map { it.name.trim() }.filter { it.isNotEmpty() }.toSet()
        override suspend fun addTemporaryGuests(batch: ManualTemporaryGuestBatch): Boolean {
            if (rejectIfCrudSoftLocked("adding temporary guests from the portal")) return false
            val coordinator = syncCoordinator ?: return false
            return try {
                coordinator.afterTemporaryGuestBatch(batch)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Portal: guest list add failed: ${e.message}")
                false
            }
        }
        override suspend fun deleteTemporaryGuest(guest: Guest): Boolean {
            if (rejectIfCrudSoftLocked("deleting temporary guests from the portal")) return false
            val coordinator = syncCoordinator ?: return false
            return try {
                repository.deleteGuest(guest)
                coordinator.afterGuestDeleted(guest)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Portal: guest list delete failed: ${e.message}")
                false
            }
        }
        override suspend fun guestForms(): List<GuestForm> = _guestForms.value
        // The same state the portal service publishes from (visible org, duplicates removed).
        override suspend fun jobs(): List<Job> = _jobs.value
        override suspend fun jobTypeConfigs(): List<JobTypeConfig> = _jobTypeConfigs.value

        /** The request as stored now, or null when it is gone or no longer awaits review. */
        private suspend fun pendingGuestForm(form: GuestForm): GuestForm? =
            (repository.getGuestFormByFormIdAndOrg(form.formId, form.firebaseOrgId) ?: repository.getGuestFormByFormId(form.formId))
                ?.takeIf { it.statusValue == GuestFormStatus.PENDING_REVIEW }

        /**
         * Runs a portal decision on the request as stored now. Every write is awaited, and the
         * request is closed before anything else so a second decision finds it no longer pending.
         */
        private suspend fun decideGuestForm(
            form: GuestForm,
            action: String,
            decide: suspend (GuestForm) -> GuestReviewOutcome,
        ): GuestReviewOutcome {
            if (rejectIfCrudSoftLocked(action)) return GuestReviewOutcome.SAVE_FAILED
            if (!isGuestFormFeaturesEnabled()) return GuestReviewOutcome.SAVE_FAILED
            return try {
                val current = pendingGuestForm(form) ?: return GuestReviewOutcome.NOT_PENDING
                decide(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Portal: guest request decision failed: ${e.message}")
                GuestReviewOutcome.SAVE_FAILED
            }
        }

        override suspend fun acceptGuestFormFromPortal(
            form: GuestForm,
            people: List<ManualTemporaryGuestEntry>,
            contactEmail: String,
            phone: String,
            notes: String,
            reviewedBy: String,
        ): GuestReviewOutcome = decideGuestForm(form, "accepting a guest request from the portal") { current ->
            // Limits are counted on the stored list, which may be ahead of the screen's.
            val batch = guestFormAcceptBatch(current, people, contactEmail, phone, notes, repository.getAllGuestsOnce())
                ?: return@decideGuestForm GuestReviewOutcome.OVER_LIMIT
            val coordinator = syncCoordinator ?: return@decideGuestForm GuestReviewOutcome.SAVE_FAILED
            val closedAt = System.currentTimeMillis()
            saveGuestForm(closedGuestForm(current, GuestFormStatus.ACCEPTED, reviewedBy, closedAt))
            try {
                coordinator.afterTemporaryGuestBatch(batch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The batch failed: the request goes back to review. Guests inserted before the failure stay, so a retry may find some of them already on the list.
                println("Portal: guest request accept failed: ${e.message}")
                runCatching { saveGuestForm(current.copy(lastModified = maxOf(System.currentTimeMillis(), closedAt + 1))) }
                return@decideGuestForm GuestReviewOutcome.SAVE_FAILED
            }
            GuestReviewOutcome.DONE
        }

        override suspend fun acceptGuestFormRemovalFromPortal(form: GuestForm, reviewedBy: String): GuestReviewOutcome =
            decideGuestForm(form, "accepting a guest request from the portal") { current ->
                val now = System.currentTimeMillis()
                // Its list is gone: nothing to remove, the request is refused so it leaves the review.
                val template = portalInviteTemplateOf(current) ?: run {
                    saveGuestForm(closedGuestForm(current, GuestFormStatus.REJECTED, reviewedBy, now))
                    return@decideGuestForm GuestReviewOutcome.DONE
                }
                val (remove, _) = PortalInvites.removalTargets(current, portalInviteBatch(template, repository.getAllGuestsOnce()))
                saveGuestForm(closedGuestForm(current, GuestFormStatus.ACCEPTED, reviewedBy, now))
                val allRemoved = remove.map { deleteTemporaryGuest(it) }.all { it }
                if (allRemoved) GuestReviewOutcome.DONE else GuestReviewOutcome.SAVE_FAILED
            }

        override suspend fun rejectGuestFormFromPortal(form: GuestForm, reviewedBy: String): GuestReviewOutcome =
            decideGuestForm(form, "refusing a guest request from the portal") { current ->
                saveGuestForm(closedGuestForm(current, GuestFormStatus.REJECTED, reviewedBy, System.currentTimeMillis()))
                GuestReviewOutcome.DONE
            }

        override fun portalGoogleEnabled(): Boolean = settingsManagerCached?.isVolunteerPortalGoogleEnabled() == true
        override fun portalGoogleDomains(): List<String> = settingsManagerCached?.volunteerPortalGoogleDomains().orEmpty()
        override fun portalGoogleAnyAccount(): Boolean = settingsManagerCached?.isVolunteerPortalGoogleAnyAccount() == true
        override fun portalGoogleAddressTemplate(): String =
            settingsManagerCached?.takeIf { it.isVolunteerPortalGoogleAuto() }?.volunteerPortalGoogleTemplate().orEmpty()

        override suspend fun volunteers(): List<Volunteer> = repository.getAllVolunteersOnce()

        override suspend fun createVolunteer(volunteer: Volunteer, photo: ByteArray?): Volunteer? {
            if (rejectIfCrudSoftLocked("adding volunteers")) return null
            val tagged = tagVolunteerWithActiveOrg(volunteer)
            repository.insertVolunteer(tagged)
            val withPhoto = persistVolunteerPhotoAfterSave(tagged, photo)
            syncCoordinator?.afterVolunteerSaved(withPhoto)
            runCatching { recalcAndUploadVolunteerGuestList() }
            return withPhoto
        }

        override suspend fun saveVolunteer(volunteer: Volunteer): Boolean {
            if (rejectIfCrudSoftLocked("updating volunteers")) return false
            val existing = repository.getVolunteerById(volunteer.id) ?: return false
            // The portal never changes admin rights, NFC cards or photos.
            val safe = volunteer.copy(
                isAdmin = existing.isAdmin,
                nfcCardUid = existing.nfcCardUid,
                nfcCardUidHash = existing.nfcCardUidHash,
                profilePhotoPath = existing.profilePhotoPath,
                profilePhotoUrl = existing.profilePhotoUrl,
            )
            val tagged = tagVolunteerWithActiveOrg(safe)
            repository.updateVolunteer(tagged)
            syncCoordinator?.afterVolunteerSaved(tagged)
            return true
        }

        override suspend fun attachVolunteerPhoto(volunteer: Volunteer, bytes: ByteArray): Boolean {
            val tagged = tagVolunteerWithActiveOrg(repository.getVolunteerById(volunteer.id) ?: return false)
            val updated = persistVolunteerPhotoAfterSave(tagged, bytes)
            if (updated == tagged) return false
            syncCoordinator?.afterVolunteerSaved(updated)
            return true
        }

        override suspend fun downloadStorage(path: String): ByteArray? =
            downloadProfilePhotoBytes(platformContext, url = "", storagePath = path)

        override suspend fun uploadStorageJpeg(path: String, bytes: ByteArray): Boolean =
            profilePhotoStorage.uploadJpegToPath(path, bytes)

        override suspend fun deleteStorage(path: String): Boolean =
            profilePhotoStorage.delete(path)

        override suspend fun volunteerPhotoBytes(volunteer: Volunteer): ByteArray? =
            downloadProfilePhotoBytes(platformContext, volunteer.profilePhotoUrl, volunteer.resolvedProfilePhotoPath())

        override suspend fun guests(): List<Guest> = repository.getAllGuestsOnce()

        override suspend fun saveGuest(guest: Guest): Boolean {
            if (rejectIfCrudSoftLocked("updating guests")) return false
            val existing = repository.getGuestByNanoId(guest.nanoId) ?: return false
            // The portal never changes admin rights, NFC cards or photos.
            val safe = guest.copy(
                id = existing.id,
                isAdmin = existing.isAdmin,
                nfcCardUid = existing.nfcCardUid,
                nfcCardUidHash = existing.nfcCardUidHash,
                profilePhotoPath = existing.profilePhotoPath,
                profilePhotoUrl = existing.profilePhotoUrl,
            )
            val tagged = tagGuestWithActiveOrg(safe)
            repository.updateGuest(tagged)
            syncCoordinator?.afterGuestSaved(tagged)
            return true
        }

        override suspend fun createGuest(guest: Guest, photo: ByteArray?): Guest? {
            if (rejectIfCrudSoftLocked("adding guests")) return null
            val saved = repository.insertGuest(tagGuestWithActiveOrg(guest))
            val withPhoto = persistGuestPhotoAfterSave(saved, photo)
            syncCoordinator?.afterGuestSaved(withPhoto)
            return withPhoto
        }

        override suspend fun attachGuestPhoto(guest: Guest, bytes: ByteArray): Boolean {
            val tagged = tagGuestWithActiveOrg(repository.getGuestByNanoId(guest.nanoId) ?: return false)
            val updated = persistGuestPhotoAfterSave(tagged, bytes)
            if (updated == tagged) return false
            syncCoordinator?.afterGuestSaved(updated)
            return true
        }

        override suspend fun guestPhotoBytes(guest: Guest): ByteArray? =
            downloadProfilePhotoBytes(platformContext, guest.profilePhotoUrl, guest.resolvedProfilePhotoPath())

        /** Same path as [sendQrEmail] (Gmail on this device), with the guest e-mail template; never for an admin. */
        override suspend fun sendGuestQrEmail(guest: Guest): Boolean {
            if (guestQrMailRecipient(guest) == null) return false
            val ctx = platformContext ?: return false
            val settings = settingsManagerCached ?: return false
            return PortalQrMailer.sendGuest(ctx, settings, guest)
        }

        override fun canSendQrEmail(): Boolean =
            platformContext?.let { PortalQrMailer.canSend(it) } ?: false

        override suspend fun portalMailTemplate(): PortalMailTemplate? {
            val settings = settingsManagerCached ?: return null
            return PortalMailTemplate.fromSettings(settings, settings.getInstitutionLogoPng())
        }

        override suspend fun portalGuestMailTemplate(): PortalMailTemplate? {
            val settings = settingsManagerCached ?: return null
            return PortalMailTemplate.guestFromSettings(settings, settings.getInstitutionLogoPng())
        }

        override suspend fun sendQrEmail(volunteer: Volunteer): Boolean {
            val ctx = platformContext ?: return false
            val settings = settingsManagerCached ?: return false
            return PortalQrMailer.send(ctx, settings, volunteer)
        }

        override fun loadPendingSignupForms(): List<VolunteerSignupForm> =
            VolunteerSignupForm.decodeList(settingsManagerCached?.getPendingSignupFormsJson().orEmpty())

        override fun savePendingSignupForms(forms: List<VolunteerSignupForm>) {
            settingsManagerCached?.savePendingSignupFormsJson(VolunteerSignupForm.encodeList(forms))
        }

        override fun loadPublishedHashes(): Map<String, String> =
            VolunteerPortalService.decodeHashes(settingsManagerCached?.getPortalPublishedHashesJson().orEmpty())

        override fun savePublishedHashes(hashes: Map<String, String>) {
            settingsManagerCached?.savePortalPublishedHashesJson(VolunteerPortalService.encodeHashes(hashes))
        }
    }

    // endregion

    fun deleteVolunteer(volunteer: Volunteer, deleteShifts: Boolean = false) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting volunteers")) return@launch
                // If deleteShifts is true, delete all associated jobs/shifts first
                if (deleteShifts) {
                    val allJobs = repository.getAllJobs().first()
                    val volunteerJobs = allJobs.filter { it.volunteerId == volunteer.id }
                    
                    println("Deleting ${volunteerJobs.size} job(s) for volunteer ${volunteer.name}")
                    
                    for (job in volunteerJobs) {
                        try {
                            deletionTracker?.trackJobDeletion(
                                job.id.toString(),
                                job.sheetsId,
                                businessKey = "${job.volunteerId}_${job.jobTypeName}_${job.date}_${job.venueName}_${job.shiftTime}",
                            )
                            repository.deleteJob(job)
                            syncCoordinator?.afterJobDeleted(job)
                                ?: if (job.sheetsId != null) {
                                    try {
                                        googleSheetsService.deleteJobFromSheets(job.id.toString(), job.sheetsId)
                                    } catch (_: Exception) {
                                        twoWaySyncService?.backupJobsToSheets()
                                    }
                                } else {
                                    twoWaySyncService?.backupJobsToSheets()
                                }
                            val vol = repository.getVolunteerById(job.volunteerId)
                            if (vol != null) {
                                val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                                val reversals = accountCreditService.reconcileVolunteer(job.volunteerId, _jobTypeConfigs.value, offset)
                                syncCreatedTransfers(reversals)
                            }
                        } catch (e: Exception) {
                            println("Failed to delete job ${job.id} (${job.jobTypeName}) for volunteer ${volunteer.name}: ${e.message}")
                        }
                    }
                    
                    if (volunteerJobs.isNotEmpty()) {
                        delay(100)
                        refreshAccountBalancesFromDb()
                    }
                }
                
                // Same photo cleanup as cleanupInactiveVolunteers(); the path holds the volunteer id.
                val stored = repository.getVolunteerById(volunteer.id) ?: volunteer
                deleteStoredProfilePhoto(
                    path = stored.profilePhotoPath,
                    url = stored.profilePhotoUrl,
                    resolvedPath = stored.resolvedProfilePhotoPath(),
                )

                // Track the deletion
                deletionTracker?.trackVolunteerDeletion(volunteer.id, volunteer.sheetsId)
                forgetPortalVolunteer(volunteer)
                
                // Delete from local database
                repository.deleteVolunteer(volunteer)
                
                syncCoordinator?.afterVolunteerDeleted(volunteer, deleteShifts)
                    ?: twoWaySyncService?.backupVolunteersToSheets()
                
                println("Successfully deleted volunteer: ${volunteer.name}")
                recalcAndUploadVolunteerGuestList()
            } catch (e: Exception) {
                println("Failed to delete volunteer: ${e.message}")
                _syncError.value = "Failed to delete volunteer: ${e.message}"
            }
        }
    }

    /**
     * Returns true if any guest or volunteer in the local DB has isAdmin == true.
     */
    suspend fun hasAnyAdmin(): Boolean {
        val guests = repository.getAllGuests().first()
        val volunteers = repository.getAllVolunteers().first()
        return guests.any { it.isAdmin } || volunteers.any { it.isAdmin }
    }

    data class AdminSetupGateResult(
        val syncSucceeded: Boolean,
        val hasLocalAdmin: Boolean,
        val memberCount: Int,
        val shouldOfferFirstAdminSetup: Boolean,
    )

    private data class MemberRosterSnapshot(
        val guests: List<Guest>,
        val volunteers: List<Volunteer>,
    ) {
        val memberCount: Int get() = memberRosterCount(guests, volunteers)
    }

    private suspend fun readMemberRosterSnapshotFromDb(): MemberRosterSnapshot =
        withContext(Dispatchers.IO) {
            MemberRosterSnapshot(
                repository.getAllGuests().first(),
                repository.getAllVolunteers().first(),
            )
        }

    /** Waits for Room to settle after sync before reading guests/volunteers for security gates. */
    private suspend fun readStableMemberRosterSnapshot(
        refreshUiBeforeRead: Boolean = true,
    ): MemberRosterSnapshot {
        if (refreshUiBeforeRead) {
            refreshAllData(dbSettleDelayMs = 200)
        } else {
            // Sync already refreshed UI — only wait for Room to settle, avoid another Main thrash.
            delay(200)
        }
        var previous = withContext(Dispatchers.IO) { readMemberRosterSnapshotFromDb() }
        repeat(4) {
            delay(250)
            val next = withContext(Dispatchers.IO) { readMemberRosterSnapshotFromDb() }
            val adminStable = institutionHasLocalAdminForActiveOrg(previous.guests, previous.volunteers) ==
                institutionHasLocalAdminForActiveOrg(next.guests, next.volunteers)
            if (next.memberCount == previous.memberCount && adminStable) {
                return next
            }
            previous = next
        }
        return withContext(Dispatchers.IO) { readMemberRosterSnapshotFromDb() }
    }

    suspend fun institutionHasLocalAdminFromDb(): Boolean {
        val snapshot = readMemberRosterSnapshotFromDb()
        return institutionHasLocalAdminForActiveOrg(snapshot.guests, snapshot.volunteers)
    }

    /**
     * Local DB only — used when startup sync is intentionally skipped (wizard replay,
     * theme/locale recreate). Must not treat an empty Room table as a brand-new org:
     * a JOIN often lands here before members are visible locally.
     */
    suspend fun evaluateLocalAdminSetupNeed(): Boolean =
        shouldOfferFirstAdminAfterSkippedStartupSync()

    /**
     * Full sync then stable DB read. Use before offering first-admin setup at app launch.
     *
     * SECURITY: [SyncCoordinator.isRemoteEmptinessTrustworthy] must gate this too, not just
     * `syncResult.isSuccess`. `FirebaseRemoteBackend.pullAll` reports success even when the
     * Firestore SDK never initialized ("local Room remains source of truth") so routine sync
     * callers don't treat a misconfigured/offline device as a hard error. If we trusted that
     * here, a device that is simply offline at boot — with an empty or stale local Room table —
     * would look exactly like a brand-new, genuinely empty organization. Anyone standing at that
     * device would then be offered the passwordless first-admin wizard and could grant themselves,
     * or any guest/volunteer, permanent admin rights that later sync out for real once the device
     * reconnects.
     */
    suspend fun evaluateAdminSetupGate(): AdminSetupGateResult {
        val syncResult = performFullSyncAwait(suppressSyncErrorDialog = true)
        val remoteEmptinessTrustworthy = syncCoordinator?.isRemoteEmptinessTrustworthy() != false
        if (!syncResult.isSuccess || !remoteEmptinessTrustworthy) {
            return AdminSetupGateResult(
                syncSucceeded = false,
                hasLocalAdmin = false,
                memberCount = 0,
                shouldOfferFirstAdminSetup = false,
            )
        }
        // performFullSyncAwait already refreshed UI StateFlows — don't do it again on Main.
        val snapshot = readStableMemberRosterSnapshot(refreshUiBeforeRead = false)
        val hasAdmin = institutionHasLocalAdminForActiveOrg(snapshot.guests, snapshot.volunteers)
        return AdminSetupGateResult(
            syncSucceeded = true,
            hasLocalAdmin = hasAdmin,
            memberCount = snapshot.memberCount,
            shouldOfferFirstAdminSetup = shouldOfferFirstAdminSetupAfterSync(
                syncSucceeded = true,
                hasLocalAdmin = hasAdmin,
                memberCount = snapshot.memberCount,
            ),
        )
    }

    /**
     * Preloads POS / Billetterie / Admin data while the startup splash is visible so the first
     * workspace open does not pay sync + SQLite cold-read costs on the UI thread.
     */
    suspend fun warmupWorkspacesAfterGate() {
        withContext(Dispatchers.IO) {
            try {
                if (!posSessionBootstrapDone) {
                    posSessionBootstrapDone = true
                    syncCoordinator?.bootstrapPosSessionSync()
                }
                repository.getAllGuestsOnce()
                repository.getAllVolunteersOnce()
                repository.getAllAccountTransfersOnce()
                repository.getAllSalesSheetItems().first()
                repository.getAllVenues().first()
                repository.getAllJobs().first()
            } catch (e: Exception) {
                AppLogger.w("EventManagerViewModel", "Workspace warmup partial failure: ${e.message}")
            }
        }
        yield()
    }

    /**
     * Creates a guest with isAdmin = true, persists it, and syncs to Sheets.
     * Calls [onResult] with (success, errorMessage?).
     */
    fun createAdminGuest(
        guest: Guest,
        forceRecovery: Boolean = false,
        onResult: (Boolean, Guest?, String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("creating admin")) {
                    onResult(false, null, "Institution backend migration pending")
                    return@launch
                }
                val snapshot = readMemberRosterSnapshotFromDb()
                if (institutionHasLocalAdminForActiveOrg(snapshot.guests, snapshot.volunteers)) {
                    onResult(false, null, "An administrator already exists on this device")
                    return@launch
                }
                if (!forceRecovery && isSuspiciousMissingAdminAfterSync(
                        syncSucceeded = true,
                        hasLocalAdmin = false,
                        memberCount = snapshot.memberCount,
                    )
                ) {
                    onResult(
                        false,
                        null,
                        "Member list is not fully synced yet. Retry sync before creating an administrator.",
                    )
                    return@launch
                }
                val adminGuest = tagGuestWithActiveOrg(guest.copy(isAdmin = true))
                val saved = repository.insertGuest(adminGuest)
                syncCoordinator?.afterGuestSaved(saved)
                    ?: twoWaySyncService?.backupGuestsToSheets()
                recalcAndUploadVolunteerGuestList()
                withContext(Dispatchers.Main) { refreshGuestData() }
                withContext(Dispatchers.Main) { onResult(true, saved, null) }
            } catch (e: Exception) {
                println("Failed to create admin guest: ${e.message}")
                _syncError.value = "Failed to create admin guest: ${e.message}"
                withContext(Dispatchers.Main) { onResult(false, null, e.message) }
            }
        }
    }

    /**
     * Creates a volunteer with isAdmin = true, persists it, and syncs to Sheets.
     * Calls [onResult] with (success, savedVolunteer?, errorMessage?).
     */
    fun createAdminVolunteer(
        volunteer: Volunteer,
        forceRecovery: Boolean = false,
        onResult: (Boolean, Volunteer?, String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("creating admin")) {
                    onResult(false, null, "Institution backend migration pending")
                    return@launch
                }
                val snapshot = readMemberRosterSnapshotFromDb()
                if (institutionHasLocalAdminForActiveOrg(snapshot.guests, snapshot.volunteers)) {
                    onResult(false, null, "An administrator already exists on this device")
                    return@launch
                }
                if (!forceRecovery && isSuspiciousMissingAdminAfterSync(
                        syncSucceeded = true,
                        hasLocalAdmin = false,
                        memberCount = snapshot.memberCount,
                    )
                ) {
                    onResult(
                        false,
                        null,
                        "Member list is not fully synced yet. Retry sync before creating an administrator.",
                    )
                    return@launch
                }
                val adminVolunteer = tagVolunteerWithActiveOrg(volunteer.copy(isAdmin = true))
                val saved = repository.insertVolunteer(adminVolunteer)
                syncCoordinator?.afterVolunteerSaved(saved) ?: twoWaySyncService?.backupVolunteersToSheets()
                recalcAndUploadVolunteerGuestList()
                withContext(Dispatchers.Main) { refreshVolunteerData() }
                withContext(Dispatchers.Main) { onResult(true, saved, null) }
            } catch (e: Exception) {
                println("Failed to create admin volunteer: ${e.message}")
                _syncError.value = "Failed to create admin volunteer: ${e.message}"
                withContext(Dispatchers.Main) { onResult(false, null, e.message) }
            }
        }
    }

    /**
     * Assigns an NFC UID to the admin guest (identified by nanoId) or admin volunteer (identified by id).
     */
    fun assignNfcUidToAdmin(isGuest: Boolean, entityId: String, uid: String) {
        viewModelScope.launch {
            try {
                val normalizedUid = NfcUid.normalize(uid)
                if (isGuest) {
                    val guests = repository.getAllGuests().first()
                    val guest = guests.find { it.nanoId == entityId }
                    if (guest != null) {
                        val updated = guest.copy(
                            nfcCardUid = normalizedUid,
                            nfcCardUidHash = SensitiveFieldCodec.nfcLookupHash(normalizedUid, guest.firebaseOrgId),
                            lastModified = System.currentTimeMillis(),
                        )
                        repository.updateGuest(updated)
                        syncCoordinator?.afterGuestSaved(updated) ?: twoWaySyncService?.backupGuestsToSheets()
                    }
                } else {
                    val volunteer = repository.getVolunteerById(entityId)
                    if (volunteer != null) {
                        val updated = volunteer.copy(
                            nfcCardUid = normalizedUid,
                            nfcCardUidHash = SensitiveFieldCodec.nfcLookupHash(
                                normalizedUid,
                                volunteer.firebaseOrgId,
                            ),
                            lastModified = System.currentTimeMillis(),
                        )
                        repository.updateVolunteer(updated)
                        syncCoordinator?.afterVolunteerSaved(updated) ?: twoWaySyncService?.backupVolunteersToSheets()
                    }
                }
            } catch (e: Exception) {
                println("Failed to assign NFC UID to admin: ${e.message}")
                _syncError.value = "Failed to assign NFC UID: ${e.message}"
            }
        }
    }

    /**
     * Re-loads the volunteer or guest from the local database before admin checks.
     * Avoids flaky denies when the UI list is briefly stale after sync while Room already has the latest flags.
     */
    suspend fun resolveFreshAdminScanMatch(match: ScannerMatch): ScannerMatch = withContext(Dispatchers.IO) {
        when (match) {
            is ScannerMatch.VolunteerMatch -> {
                val fresh = repository.getVolunteerById(match.volunteer.id)
                if (fresh != null) ScannerMatch.VolunteerMatch(fresh) else match
            }
            is ScannerMatch.GuestMatch -> {
                val fresh = repository.getGuestByNanoId(match.guest.nanoId)
                if (fresh != null) ScannerMatch.GuestMatch(fresh) else match
            }
        }
    }

    suspend fun resolveFreshBiometricAdminLink(link: BiometricAdminProfileLink): ScannerMatch? =
        withContext(Dispatchers.IO) {
            when (link.type) {
                BiometricAdminProfileType.VOLUNTEER ->
                    repository.getVolunteerById(link.profileId)?.let { ScannerMatch.VolunteerMatch(it) }
                BiometricAdminProfileType.GUEST ->
                    repository.getGuestByNanoId(link.profileId)?.let { ScannerMatch.GuestMatch(it) }
            }
        }

    /**
     * Central local admin check: re-reads Room and verifies `isAdmin` on guest/volunteer.
     * Revokes biometric enrollment when the linked profile is no longer admin.
     */
    suspend fun verifyLocalAdminAccess(candidates: List<ScannerMatch>): LocalAdminAccessResult =
        verifyLocalAdminAccess(candidates, resolveAdminAuthTargetOrgId())

    suspend fun verifyLocalAdminAccess(
        candidates: List<ScannerMatch>,
        targetOrgId: String,
    ): LocalAdminAccessResult = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext LocalAdminAccessResult.NotFound
        val strictMultiOrg = isFirebaseStrictMultiOrgMode()
        val scopedOrg = if (shouldScopeAdminByOrg()) targetOrgId.trim() else ""
        var deniedName: String? = null
        for (candidate in candidates) {
            val fresh = try {
                resolveFreshAdminScanMatch(candidate)
            } catch (_: Exception) {
                candidate
            }
            if (scopedOrg.isNotBlank() &&
                !profileBelongsToAdminOrg(fresh.firebaseOrgId(), scopedOrg, strictMultiOrg)
            ) {
                deniedName = fresh.displayName()
                continue
            }
            if (fresh.isAdminFlag()) {
                return@withContext LocalAdminAccessResult.Granted(fresh, fresh.displayName())
            }
            deniedName = fresh.displayName()
            revokeBiometricAdminIfMatches(fresh)
        }
        LocalAdminAccessResult.Denied(deniedName.orEmpty())
    }

    suspend fun verifyLocalAdminAccess(match: ScannerMatch): LocalAdminAccessResult =
        verifyLocalAdminAccess(listOf(match))

    suspend fun verifyLocalAdminAccess(match: ScannerMatch, targetOrgId: String): LocalAdminAccessResult =
        verifyLocalAdminAccess(listOf(match), targetOrgId)

    /**
     * Grant or revoke local `isAdmin` on a guest/volunteer. Firebase only.
     * Requires a freshly scanned local admin (NFC/QR) plus the signed-in Google account
     * having Firestore role `admin` (read from the server).
     */
    fun setLocalAdminRights(
        kind: LocalAdminTargetKind,
        targetId: String,
        makeAdmin: Boolean,
        grantorMatch: ScannerMatch,
        onResult: (LocalAdminGrantResult) -> Unit,
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    performSetLocalAdminRights(kind, targetId, makeAdmin, grantorMatch)
                }.getOrElse { e ->
                    LocalAdminGrantResult.Error(e.message ?: e.toString())
                }
            }
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    private suspend fun performSetLocalAdminRights(
        kind: LocalAdminTargetKind,
        targetId: String,
        makeAdmin: Boolean,
        grantorMatch: ScannerMatch,
    ): LocalAdminGrantResult {
        if (getActiveBackendType() != BackendType.FIREBASE) {
            return LocalAdminGrantResult.NotFirebase
        }
        if (isCrudSoftLocked()) return LocalAdminGrantResult.SoftLocked

        val grantorAccess = verifyLocalAdminAccess(grantorMatch)
        if (grantorAccess !is LocalAdminAccessResult.Granted) {
            return LocalAdminGrantResult.GrantorNotLocalAdmin
        }

        val ctx = platformContext ?: return LocalAdminGrantResult.Error("Missing platform context")
        val settings = settingsManagerCached ?: return LocalAdminGrantResult.Error("Missing settings")
        val auth = createFirebaseAuthService(ctx)
        val uid = auth.currentUserId()?.trim().orEmpty()
        if (uid.isBlank() || !auth.isSignedIn()) {
            return LocalAdminGrantResult.FirebaseNotSignedIn
        }

        val guests = repository.getAllGuests().first()
        val volunteers = repository.getAllVolunteers().first()
        val targetGuest = if (kind == LocalAdminTargetKind.GUEST) {
            guests.find { it.nanoId == targetId }
        } else {
            null
        }
        val targetVolunteer = if (kind == LocalAdminTargetKind.VOLUNTEER) {
            volunteers.find { it.id == targetId }
        } else {
            null
        }
        if (kind == LocalAdminTargetKind.GUEST && targetGuest == null) {
            return LocalAdminGrantResult.TargetNotFound
        }
        if (kind == LocalAdminTargetKind.VOLUNTEER && targetVolunteer == null) {
            return LocalAdminGrantResult.TargetNotFound
        }
        if (targetGuest != null && !guestEligibleForLocalAdminRights(targetGuest)) {
            return LocalAdminGrantResult.TargetNotEligible
        }
        if (targetVolunteer != null && !volunteerEligibleForLocalAdminRights(targetVolunteer)) {
            return LocalAdminGrantResult.TargetNotEligible
        }

        val orgId = when {
            targetGuest != null && targetGuest.firebaseOrgId.isNotBlank() -> targetGuest.firebaseOrgId.trim()
            targetVolunteer != null && targetVolunteer.firebaseOrgId.isNotBlank() ->
                targetVolunteer.firebaseOrgId.trim()
            else -> resolveActiveFirebaseOrgIdForWrites()
        }
        if (orgId.isBlank()) {
            return LocalAdminGrantResult.Error("Missing organization ID")
        }

        val currentlyAdmin = targetGuest?.isAdmin == true || targetVolunteer?.isAdmin == true
        if (wouldRemoveLastLocalAdmin(makeAdmin, currentlyAdmin, guests, volunteers, orgId)) {
            return LocalAdminGrantResult.LastLocalAdmin
        }

        val gateway = createFirestoreGateway(ctx, settings)
        val role = gateway.readMemberRoleFromServer(orgId, uid)
        if (!firebaseRoleIsOrgAdmin(role)) {
            return LocalAdminGrantResult.FirebaseNotAdmin
        }

        when (kind) {
            LocalAdminTargetKind.GUEST -> {
                val guest = targetGuest ?: return LocalAdminGrantResult.TargetNotFound
                if (guest.isAdmin == makeAdmin) return LocalAdminGrantResult.Success
                val updated = tagGuestWithActiveOrg(
                    guest.copy(isAdmin = makeAdmin, lastModified = System.currentTimeMillis())
                )
                repository.updateGuest(updated)
                syncCoordinator?.afterGuestSaved(updated)
                    ?: twoWaySyncService?.backupGuestsToSheets()
            }
            LocalAdminTargetKind.VOLUNTEER -> {
                val volunteer = targetVolunteer ?: return LocalAdminGrantResult.TargetNotFound
                if (volunteer.isAdmin == makeAdmin) return LocalAdminGrantResult.Success
                val updated = tagVolunteerWithActiveOrg(
                    volunteer.copy(isAdmin = makeAdmin, lastModified = System.currentTimeMillis())
                )
                repository.updateVolunteer(updated)
                syncCoordinator?.afterVolunteerSaved(updated)
                    ?: twoWaySyncService?.backupVolunteersToSheets()
                recalcAndUploadVolunteerGuestList()
            }
        }
        withContext(Dispatchers.Main) {
            refreshGuestData()
            refreshVolunteerData()
        }
        return LocalAdminGrantResult.Success
    }

    fun revokeBiometricAdminIfMatches(match: ScannerMatch) {
        val ctx = platformContext ?: return
        val settings = SettingsManager(ctx)
        if (settings.getBackendType() != BackendType.FIREBASE) {
            val link = settings.getBiometricAdminProfileLink() ?: return
            val matches = when (match) {
                is ScannerMatch.VolunteerMatch ->
                    link.type == BiometricAdminProfileType.VOLUNTEER && link.profileId == match.volunteer.id
                is ScannerMatch.GuestMatch ->
                    link.type == BiometricAdminProfileType.GUEST && link.profileId == match.guest.nanoId
            }
            if (matches) {
                settings.setBiometricAdminLoginEnabled(false)
            }
            return
        }
        val profileOrgId = match.firebaseOrgId().trim()
        val orgId = profileOrgId.ifBlank { resolveAdminAuthTargetOrgId().trim() }
        if (orgId.isBlank()) return
        val enrollment = settings.getBiometricEnrollmentForOrg(orgId) ?: return
        val matches = when (match) {
            is ScannerMatch.VolunteerMatch ->
                enrollment.type == BiometricAdminProfileType.VOLUNTEER && enrollment.profileId == match.volunteer.id
            is ScannerMatch.GuestMatch ->
                enrollment.type == BiometricAdminProfileType.GUEST && enrollment.profileId == match.guest.nanoId
        }
        if (matches) {
            settings.removeBiometricEnrollment(orgId)
        }
    }

    fun institutionHasLocalAdminForActiveOrg(
        guests: List<Guest>,
        volunteers: List<Volunteer>,
    ): Boolean {
        if (!shouldScopeAdminByOrg()) {
            return guests.any { it.isAdmin } || volunteers.any { it.isAdmin }
        }
        return institutionHasLocalAdminInOrg(
            guests = guests,
            volunteers = volunteers,
            orgId = resolveAdminAuthTargetOrgId(),
            strictMultiOrg = isFirebaseStrictMultiOrgMode(),
        )
    }

    private fun volunteerDisplayNameForSheetsJob(volunteerId: String): String {
        val v = _volunteers.value.find { it.id == volunteerId }
        return if (v != null) "${v.name} ${v.lastNameAbbreviation}".trim() else ""
    }

    private suspend fun syncCreatedTransfers(transfers: List<AccountTransfer>) {
        if (transfers.isEmpty()) return
        if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
            for (transfer in transfers) {
                when (val ledger = syncCoordinator?.commitTransfer(transfer)) {
                    is FirebaseLedgerResult.Rejected -> {
                        _syncError.value = ledger.reason
                    }
                    else -> Unit
                }
            }
        } else {
            syncCoordinator?.afterTransfersChanged() ?: twoWaySyncService?.backupTransfersToSheets()
        }
    }

    // Job operations
    fun addJob(job: Job) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding shifts")) return@launch
                val volunteerJobsSame = _jobs.value.filter { it.volunteerId == job.volunteerId }
                val meetingNovaExcluded = BenefitCalculator.isVolunteerOrionActive(
                    volunteerJobsSame, _jobTypeConfigs.value
                )
                val jobWithBenefit = withInitialBenefitFutureEntries(
                    job.copy(firebaseOrgId = tagEntityOrgId(job.firebaseOrgId)),
                    _jobTypeConfigs.value,
                    meetingNovaExcluded
                )
                
                // Insert job into local database first
                val jobId = repository.insertJob(jobWithBenefit)
                var jobWithId = jobWithBenefit.copy(id = jobId)

                val coordinator = syncCoordinator
                if (coordinator != null) {
                    coordinator.afterJobSaved(jobWithId)
                } else if (isGoogleSheetsConfigured()) {
                    // Fallback when coordinator unavailable
                    val sheetsId = googleSheetsService.addJobToSheets(
                        jobWithId,
                        _venues.value,
                        _jobTypeConfigs.value,
                        volunteerDisplayNameForSheetsJob(jobWithId.volunteerId),
                    )
                    jobWithId = jobWithId.copy(sheetsId = sheetsId)
                    repository.updateJob(jobWithId)
                }
                
                println("Successfully added job: ${job.jobTypeName}")
                val volunteer = repository.getVolunteerById(jobWithId.volunteerId)
                if (volunteer != null) {
                    val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                    val credits = accountCreditService.reconcileVolunteer(jobWithId.volunteerId, _jobTypeConfigs.value, offset)
                    refreshAccountBalancesFromDb()
                    syncCreatedTransfers(credits)
                }
                recalcAndUploadVolunteerGuestList()
            } catch (e: Exception) {
                println("Failed to add job: ${e.message}")
                _syncError.value = "Failed to add job: ${e.message}"
            }
        }
    }

    /**
     * Saves a batch of shifts in one pass (Google Drive document import).
     *
     * Deliberately not a loop over [addJob]: that would rebuild and re-upload the volunteer guest
     * list once per shift, which for a 30-person planning document means 30 full recalculations.
     * Benefits and credits are still applied per shift, exactly as a manual add would.
     */
    fun importJobs(jobs: List<Job>, onComplete: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            if (jobs.isEmpty()) {
                onComplete(Result.success(0))
                return@launch
            }
            try {
                if (rejectIfCrudSoftLocked("importing shifts")) {
                    onComplete(Result.failure(IllegalStateException("Shift changes are locked")))
                    return@launch
                }
                val configs = _jobTypeConfigs.value
                // Orion status is evaluated against the shifts that existed before this import, so
                // every row of one document is treated consistently.
                val orionByVolunteer = jobs.map { it.volunteerId }.distinct().associateWith { volunteerId ->
                    BenefitCalculator.isVolunteerOrionActive(
                        _jobs.value.filter { it.volunteerId == volunteerId },
                        configs,
                    )
                }
                val prepared = jobs.map { job ->
                    withInitialBenefitFutureEntries(
                        job.copy(firebaseOrgId = tagEntityOrgId(job.firebaseOrgId)),
                        configs,
                        orionByVolunteer[job.volunteerId] == true,
                    )
                }

                val ids = repository.insertJobsAll(prepared)
                val saved = prepared.mapIndexed { index, job ->
                    ids.getOrNull(index)?.let { job.copy(id = it) } ?: job
                }

                val coordinator = syncCoordinator
                for (job in saved) {
                    if (coordinator != null) {
                        coordinator.afterJobSaved(job)
                    } else if (isGoogleSheetsConfigured()) {
                        val sheetsId = googleSheetsService.addJobToSheets(
                            job,
                            _venues.value,
                            configs,
                            volunteerDisplayNameForSheetsJob(job.volunteerId),
                        )
                        repository.updateJob(job.copy(sheetsId = sheetsId))
                    }
                }

                val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                val credits = mutableListOf<AccountTransfer>()
                for (volunteerId in saved.map { it.volunteerId }.distinct()) {
                    credits += accountCreditService.reconcileVolunteer(volunteerId, configs, offset)
                }
                if (credits.isNotEmpty()) {
                    refreshAccountBalancesFromDb()
                    syncCreatedTransfers(credits)
                }

                recalcAndUploadVolunteerGuestList()
                onComplete(Result.success(saved.size))
            } catch (e: Exception) {
                println("Failed to import jobs: ${e.message}")
                _syncError.value = "Failed to import shifts: ${e.message}"
                onComplete(Result.failure(e))
            }
        }
    }

    fun updateJob(job: Job) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating shifts")) return@launch
                val previous = _jobs.value.firstOrNull { it.id == job.id }
                val previousVolunteerId = previous?.volunteerId
                @Suppress("NAME_SHADOWING")
                val job = withOrionMandateChangeApplied(previous, job.stampedForEdit(previous), _jobTypeConfigs.value)
                repository.updateJob(job)
                // Date, venue, time or type are part of the credit key: without this an edited
                // shift kept its old credit and earned a second one.
                val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                val creditChanges = listOfNotNull(job.volunteerId, previousVolunteerId).distinct()
                    .flatMap { accountCreditService.reconcileVolunteer(it, _jobTypeConfigs.value, offset) }
                if (creditChanges.isNotEmpty()) {
                    refreshAccountBalancesFromDb()
                    syncCreatedTransfers(creditChanges)
                }
                val coordinator = syncCoordinator
                if (coordinator != null) {
                    coordinator.afterJobSaved(job)
                } else if (job.sheetsId != null) {
                        try {
                            googleSheetsService.updateJobInSheets(
                                job,
                                _venues.value,
                                _jobTypeConfigs.value,
                                volunteerDisplayNameForSheetsJob(job.volunteerId),
                            )
                        } catch (_: Exception) {
                            twoWaySyncService?.backupJobsToSheets()
                        }
                    } else {
                        twoWaySyncService?.backupJobsToSheets()
                    }
                
                println("Successfully updated job: ${job.jobTypeName}")
                if (coordinator == null) {
                    recalcAndUploadVolunteerGuestList()
                }
            } catch (e: Exception) {
                println("Failed to update job: ${e.message}")
                _syncError.value = "Failed to update job: ${e.message}"
            }
        }
    }

    fun deleteJob(job: Job) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting shifts")) return@launch
                deletionTracker?.trackJobDeletion(
                    job.id.toString(),
                    job.sheetsId,
                    businessKey = "${job.volunteerId}_${job.jobTypeName}_${job.date}_${job.venueName}_${job.shiftTime}",
                )
                
                repository.deleteJob(job)
                
                syncCoordinator?.afterJobDeleted(job)
                    ?: if (job.sheetsId != null) {
                        try {
                            googleSheetsService.deleteJobFromSheets(job.id.toString(), job.sheetsId)
                        } catch (_: Exception) {
                            twoWaySyncService?.backupJobsToSheets()
                        }
                    } else {
                        twoWaySyncService?.backupJobsToSheets()
                    }
                
                println("Successfully deleted job: ${job.jobTypeName}")
                val volunteer = repository.getVolunteerById(job.volunteerId)
                if (volunteer != null) {
                    val offset = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                    val reversals = accountCreditService.reconcileVolunteer(job.volunteerId, _jobTypeConfigs.value, offset)
                    refreshAccountBalancesFromDb()
                    syncCreatedTransfers(reversals)
                }
                recalcAndUploadVolunteerGuestList()
            } catch (e: Exception) {
                println("Failed to delete job: ${e.message}")
                _syncError.value = "Failed to delete job: ${e.message}"
            }
        }
    }

    /**
     * Consumes one future event entry from a job (stellar after-midnight or manual single-use pool).
     * Updates the job locally and via SyncCoordinator, then recalculates the guest list. The use is kept in
     * the entries record: the volunteer and their +n, or with [friend] one extra person they brought.
     */
    fun markBenefitAsUsed(
        job: Job,
        selectedInvitesOverride: Int? = null,
        entryVia: com.eventmanager.app.data.models.EntryVia = com.eventmanager.app.data.models.EntryVia.GUEST_LIST,
        friend: Boolean = false,
    ) {
        val entryId = com.eventmanager.app.data.utils.NanoIdGenerator.generateEntryId()
        viewModelScope.launch {
            benefitConsumeMutex.withLock {
                try {
                    if (rejectIfCrudSoftLocked("consuming benefits")) return@withLock
                    val offsetHours = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                    val now = System.currentTimeMillis()
                    val configsByName = _jobTypeConfigs.value.associateBy { it.name }
                    val allJobs = _jobs.value
                    val meetingNovaExcluded = BenefitCalculator.isVolunteerOrionActive(
                        allJobs.filter { it.volunteerId == job.volunteerId },
                        _jobTypeConfigs.value,
                        now,
                        offsetHours
                    )
                    val selectedInvites = selectedInvitesOverride
                        ?: job.benefitFutureEntryInvites
                        ?: effectiveBenefitFutureEntryInvites(job, configsByName[job.jobTypeName])

                    val targetJob = allJobs.firstOrNull { candidate ->
                        val sameRecord = when {
                            job.sheetsId != null && candidate.sheetsId != null -> candidate.sheetsId == job.sheetsId
                            else -> candidate.id == job.id
                        }
                        val cfg = configsByName[candidate.jobTypeName]
                        sameRecord &&
                            jobTypeSupportsTrackedFutureEntries(candidate, cfg) &&
                            effectiveBenefitFutureEntriesRemaining(
                                candidate, cfg, now, offsetHours, meetingNovaExcluded
                            ) > 0 &&
                            effectiveBenefitFutureEntryInvites(candidate, cfg) == selectedInvites
                    } ?: allJobs
                        .asSequence()
                        .filter { it.volunteerId == job.volunteerId }
                        .filter { candidate ->
                            val cfg = configsByName[candidate.jobTypeName]
                            jobTypeSupportsTrackedFutureEntries(candidate, cfg) &&
                                effectiveBenefitFutureEntriesRemaining(
                                    candidate, cfg, now, offsetHours, meetingNovaExcluded
                                ) > 0 &&
                                effectiveBenefitFutureEntryInvites(candidate, cfg) == selectedInvites
                        }
                        .sortedBy { it.date }
                        .firstOrNull()
                        ?: return@withLock

                    val rem = targetJob.benefitFutureEntriesRemaining ?: return@withLock
                    if (rem <= 0) return@withLock
                    val config = _jobTypeConfigs.value.find { it.name == targetJob.jobTypeName }
                    val effectiveInvites = effectiveBenefitFutureEntryInvites(targetJob, config)
                    val updatedJob = targetJob.copy(
                        benefitFutureEntriesRemaining = rem - 1,
                        benefitFutureEntryInvites = effectiveInvites,
                        lastModified = System.currentTimeMillis()
                    )

                    repository.updateJob(updatedJob)
                    // The name kept with the entry: the volunteer, else the stored copy, else their Guest List row.
                    val entryVolunteer = _volunteers.value.firstOrNull { it.id == updatedJob.volunteerId }
                        ?: runCatching { repository.getVolunteerById(updatedJob.volunteerId) }.getOrNull()
                    val rowName = _guests.value
                        .firstOrNull { it.isVolunteerBenefit && it.volunteerId == updatedJob.volunteerId }
                        ?.fullName.orEmpty()
                    // A single entry spent for a volunteer already in tonight: their own pass is the repeat,
                    // the +n it brings are friends, never repeats, so they still count in the figures.
                    val previous = if (friend) null else lastEntryTonight(updatedJob.volunteerId)
                    if (previous != null && effectiveInvites > 0) {
                        entryVolunteer?.let { v ->
                            recordEntry(
                                com.eventmanager.app.data.entries.volunteerRepeatEntry(v, com.eventmanager.app.data.models.EntryReason.UNIQUE_ENTRY, entryVia),
                                com.eventmanager.app.data.utils.NanoIdGenerator.generateEntryId(),
                            )
                        }
                        recordEntry(
                            com.eventmanager.app.data.entries.benefitEntry(
                                volunteer = entryVolunteer,
                                job = updatedJob,
                                invites = effectiveInvites,
                                friend = true,
                                via = entryVia,
                                fallbackName = rowName,
                                friends = effectiveInvites,
                            ),
                            entryId,
                        )
                    } else {
                        recordEntry(
                            com.eventmanager.app.data.entries.benefitEntry(
                                volunteer = entryVolunteer,
                                job = updatedJob,
                                invites = effectiveInvites,
                                friend = friend,
                                via = entryVia,
                                fallbackName = rowName,
                            ),
                            entryId,
                        )
                    }

                    syncCoordinator?.afterBenefitEntryConsumed(updatedJob)
                        ?: if (updatedJob.sheetsId != null) {
                            try {
                                googleSheetsService.updateJobInSheets(
                                    updatedJob,
                                    _venues.value,
                                    _jobTypeConfigs.value,
                                    volunteerDisplayNameForSheetsJob(updatedJob.volunteerId),
                                )
                            } catch (_: Exception) {
                                twoWaySyncService?.backupJobsToSheets()
                            }
                        } else {
                            twoWaySyncService?.backupJobsToSheets()
                        }

                    refreshJobData()
                    recalcAndUploadVolunteerGuestList()
                    refreshGuestData()
                } catch (e: Exception) {
                    _syncError.value = "Failed to mark benefit as used: ${e.message}"
                }
            }
        }
    }

    // Job type config operations
    fun addJobTypeConfig(config: JobTypeConfig) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding shift types")) return@launch
                val tagged = config.copy(firebaseOrgId = tagEntityOrgId(config.firebaseOrgId))
                repository.insertJobTypeConfig(tagged)
                syncCoordinator?.afterJobTypeSaved(tagged) ?: twoWaySyncService?.backupJobTypesToSheets()
                
                println("Successfully added job type: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to add job type config: ${e.message}")
                _syncError.value = "Failed to add job type config: ${e.message}"
            }
        }
    }

    fun updateJobTypeConfig(config: JobTypeConfig) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating shift types")) return@launch
                val tagged = config.stampedForEdit().copy(firebaseOrgId = tagEntityOrgId(config.firebaseOrgId))
                repository.updateJobTypeConfig(tagged)
                syncCoordinator?.afterJobTypeSaved(tagged) ?: twoWaySyncService?.backupJobTypesToSheets()
                
                println("Successfully updated job type: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to update job type config: ${e.message}")
                _syncError.value = "Failed to update job type config: ${e.message}"
            }
        }
    }

    fun deleteJobTypeConfig(config: JobTypeConfig) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting shift types")) return@launch
                // Track the deletion (businessKey = name for merge-safe upload)
                deletionTracker?.trackJobTypeDeletion(config.id.toString(), config.sheetsId, businessKey = config.name)
                
                // Delete from local database
                repository.deleteJobTypeConfig(config)
                
                syncCoordinator?.afterJobTypeDeleted(config) ?: twoWaySyncService?.backupJobTypesToSheets()
                
                println("Successfully deleted job type: ${config.name}")
            } catch (e: Exception) {
                println("Failed to delete job type config: ${e.message}")
                _syncError.value = "Failed to delete job type config: ${e.message}"
            }
        }
    }

    // Venue operations
    /** Snapshot for non-UI code; screens collect [enabledSpaces] instead. */
    fun isCloakroomEnabled(): Boolean = enabledSpaces.value.cloakroom

    /** Configured org ids in ALL mode, else the active org. */
    fun cloakroomOrgIds(): Set<String> {
        val settings = settingsManagerCached ?: return emptySet()
        if (settings.getFirebaseOrgViewMode() == com.eventmanager.app.data.remote.FirebaseOrgViewMode.ALL) {
            return settings.getFirebaseConfiguredOrgs().map { it.orgId.trim() }.filter { it.isNotBlank() }.toSet()
        }
        return resolveActiveFirebaseOrgIdForWrites().takeIf { it.isNotBlank() }?.let { setOf(it) }.orEmpty()
    }

    /** Name to show for [orgId]: the configured org's label, else the ID itself. */
    fun cloakroomOrgLabel(orgId: String): String =
        settingsManagerCached?.getFirebaseConfiguredOrgs()
            ?.firstOrNull { it.orgId.trim() == orgId.trim() }
            ?.label
            ?: orgId

    fun cloakroomAdminOrgId(): String = resolveActiveFirebaseOrgIdForWrites()

    /**
     * Pulls cloakroom card documents when the admin page opens, so a device that missed a range
     * added elsewhere does not write it again as empty numbers.
     */
    fun refreshCloakroomCardsFromRemote() {
        if (!isCloakroomEnabled()) return
        viewModelScope.launch {
            try {
                syncCoordinator?.pullCloakroomCards()
            } catch (e: Exception) {
                println("Failed to refresh cloakroom cards: ${e.message}")
            }
        }
    }

    /** Pushes rows already saved locally. A failed push is reported and does not stop the others. */
    private suspend fun pushCloakroomCards(pushes: List<Pair<CloakroomCard, CloakroomWriteParts>>, action: String) {
        for ((card, parts) in pushes) {
            try {
                syncCoordinator?.afterCloakroomCardSaved(card, parts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                vmDebug { "Failed to $action: ${e.message}" }
                _syncError.value = "Failed to $action: ${e.message}"
            }
        }
    }

    fun addCloakroomNumbers(venueName: String, from: Int, to: Int) {
        val venue = venueName.trim()
        if (venue.isEmpty()) return
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding cloakroom numbers")) return@launch
                val orgId = cloakroomAdminOrgId()
                if (orgId.isBlank()) return@launch
                val existing = repository.getCloakroomCardsForOrgOnce(orgId)
                    .filter { it.venueName == venue }
                    .map { it.number }
                    .toSet()
                val now = System.currentTimeMillis()
                // Every row is saved locally before any network write, so the whole range shows at once.
                val saved = CloakroomTransitions.numbersToCreate(from, to, existing).map { number ->
                    val created = CloakroomTransitions.newNumber(orgId, venue, number, now)
                    created.copy(id = repository.saveCloakroomCard(created))
                }
                pushCloakroomCards(saved.map { it to CloakroomWriteParts.ALL }, "add cloakroom numbers")
            } catch (e: Exception) {
                vmDebug { "Failed to add cloakroom numbers: ${e.message}" }
                _syncError.value = "Failed to add cloakroom numbers: ${e.message}"
            }
        }
    }

    fun assignCloakroomCard(target: CloakroomCard, uid: String, formerOwner: CloakroomCard? = null) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("assigning cloakroom cards")) return@launch
                val row = repository.getCloakroomCardById(target.id) ?: return@launch
                val sameOrg = _cloakroomCards.value.filter { it.firebaseOrgId == row.firebaseOrgId }
                when (val check = checkCloakroomAssign(sameOrg, row, uid)) {
                    CloakroomAssignCheck.Ok -> Unit
                    is CloakroomAssignCheck.FormerOf -> if (formerOwner?.id != check.owner.id) return@launch
                    else -> return@launch
                }
                val now = System.currentTimeMillis()
                val pushes = mutableListOf<Pair<CloakroomCard, CloakroomWriteParts>>()
                if (formerOwner != null) {
                    val owner = repository.getCloakroomCardById(formerOwner.id)
                    if (owner != null) {
                        val cleaned = CloakroomTransitions.withoutFormer(owner, uid, now)
                        repository.saveCloakroomCard(cleaned)
                        pushes += cleaned to CloakroomWriteParts.CARD
                    }
                }
                val updated = CloakroomTransitions.assign(row, uid, now)
                repository.saveCloakroomCard(updated)
                pushes += updated to CloakroomWriteParts.ALL
                pushCloakroomCards(pushes, "assign cloakroom card")
            } catch (e: Exception) {
                vmDebug { "Failed to assign cloakroom card: ${e.message}" }
                _syncError.value = "Failed to assign cloakroom card: ${e.message}"
            }
        }
    }

    fun declareCloakroomCardLost(card: CloakroomCard, comment: String) =
        declareCloakroomCardsLost(listOf(card), comment)

    /** Reports every card of [cards] lost with the same comment. A card that is no longer in use is left as it is. */
    fun declareCloakroomCardsLost(cards: List<CloakroomCard>, comment: String) {
        if (cards.isEmpty()) return
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("declaring a cloakroom card lost")) return@launch
                val now = System.currentTimeMillis()
                for (card in cards) {
                    val row = repository.getCloakroomCardById(card.id) ?: continue
                    val updated = CloakroomTransitions.declareLost(row, comment, now) ?: continue
                    repository.saveCloakroomCard(updated)
                    syncCoordinator?.afterCloakroomCardSaved(updated, CloakroomWriteParts.LOSS)
                }
            } catch (e: Exception) {
                vmDebug { "Failed to declare cloakroom card lost: ${e.message}" }
                _syncError.value = "Failed to declare cloakroom card lost: ${e.message}"
            }
        }
    }

    fun cancelCloakroomLoss(card: CloakroomCard) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("cancelling a cloakroom loss")) return@launch
                val row = repository.getCloakroomCardById(card.id) ?: return@launch
                val updated = CloakroomTransitions.cancelLoss(row, System.currentTimeMillis()) ?: return@launch
                repository.saveCloakroomCard(updated)
                syncCoordinator?.afterCloakroomCardSaved(updated, CloakroomWriteParts.LOSS)
            } catch (e: Exception) {
                vmDebug { "Failed to cancel cloakroom loss: ${e.message}" }
                _syncError.value = "Failed to cancel cloakroom loss: ${e.message}"
            }
        }
    }

    fun deleteCloakroomNumber(card: CloakroomCard) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting cloakroom numbers")) return@launch
                val row = repository.getCloakroomCardById(card.id) ?: return@launch
                repository.deleteCloakroomCard(row)
                syncCoordinator?.afterCloakroomCardDeleted(row)
            } catch (e: Exception) {
                vmDebug { "Failed to delete cloakroom number: ${e.message}" }
                _syncError.value = "Failed to delete cloakroom number: ${e.message}"
            }
        }
    }

    fun addVenue(venue: VenueEntity) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding venues")) return@launch
                val tagged = venue.copy(firebaseOrgId = tagEntityOrgId(venue.firebaseOrgId))
                repository.insertVenue(tagged)
                
                // BACKUP MODE: Upload entire venue dataset to Google Sheets
                // This ensures Google Sheets has the complete, up-to-date dataset
                syncCoordinator?.afterVenueSaved(tagged) ?: twoWaySyncService?.backupVenuesToSheets()
                
                println("Successfully added venue: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to add venue: ${e.message}")
                _syncError.value = "Failed to add venue: ${e.message}"
            }
        }
    }

    fun updateVenue(venue: VenueEntity) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating venues")) return@launch
                val tagged = venue.copy(firebaseOrgId = tagEntityOrgId(venue.firebaseOrgId))
                repository.updateVenue(tagged)
                
                // BACKUP MODE: Upload entire venue dataset to Google Sheets
                // This ensures Google Sheets has the complete, up-to-date dataset
                syncCoordinator?.afterVenueSaved(tagged) ?: twoWaySyncService?.backupVenuesToSheets()
                
                println("Successfully updated venue: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to update venue: ${e.message}")
                _syncError.value = "Failed to update venue: ${e.message}"
            }
        }
    }

    fun deleteVenue(venue: VenueEntity) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting venues")) return@launch
                // Track the deletion (businessKey = name for merge-safe upload)
                deletionTracker?.trackVenueDeletion(venue.id.toString(), venue.sheetsId, businessKey = venue.name)
                
                // Delete from local database
                repository.deleteVenue(venue)
                
                // BACKUP MODE: Upload entire venue dataset to Google Sheets
                // This ensures Google Sheets has the complete, up-to-date dataset
                syncCoordinator?.afterVenueDeleted(venue) ?: twoWaySyncService?.backupVenuesToSheets()
                
                println("Successfully deleted venue: ${venue.name}")
            } catch (e: Exception) {
                println("Failed to delete venue: ${e.message}")
                _syncError.value = "Failed to delete venue: ${e.message}"
            }
        }
    }

    fun updateVenueStatus(id: Long, isActive: Boolean) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating venue status")) return@launch
                repository.updateVenueStatus(id, isActive)
                val venue = repository.getVenueById(id)
                if (venue != null) {
                    syncCoordinator?.afterVenueSaved(venue) ?: twoWaySyncService?.backupVenuesToSheets()
                } else {
                    twoWaySyncService?.backupVenuesToSheets()
                }
                
                println("Successfully updated venue status: $id to $isActive")
            } catch (e: Exception) {
                println("Failed to update venue status: ${e.message}")
                _syncError.value = "Failed to update venue status: ${e.message}"
            }
        }
    }

    // Sales sheet item operations
    fun addSalesSheetItem(item: SalesSheetItem) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adding sales items")) return@launch
                val tagged = item.copy(firebaseOrgId = tagEntityOrgId(item.firebaseOrgId))
                repository.insertSalesSheetItem(tagged)
                syncCoordinator?.afterSalesItemSaved(tagged) ?: twoWaySyncService?.backupSalesSheetItemsToSheets()
                println("Successfully added sales sheet item: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to add sales sheet item: ${e.message}")
                _syncError.value = "Failed to add sales sheet item: ${e.message}"
            }
        }
    }

    fun updateSalesSheetItem(item: SalesSheetItem) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating sales items")) return@launch
                val tagged = item.copy(
                    firebaseOrgId = tagEntityOrgId(item.firebaseOrgId),
                    lastModified = nextSalesSheetItemStamp(item.id),
                )
                repository.updateSalesSheetItem(tagged)
                syncCoordinator?.afterSalesItemSaved(tagged) ?: twoWaySyncService?.backupSalesSheetItemsToSheets()
                println("Successfully updated sales sheet item: ${tagged.name}")
            } catch (e: Exception) {
                println("Failed to update sales sheet item: ${e.message}")
                _syncError.value = "Failed to update sales sheet item: ${e.message}"
            }
        }
    }

    fun deleteSalesSheetItem(item: SalesSheetItem) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("deleting sales items")) return@launch
                deletionTracker?.trackSalesSheetItemDeletion(item.id.toString(), item.sheetsId, businessKey = item.name)
                repository.deleteSalesSheetItem(item)
                syncCoordinator?.afterSalesItemDeleted(item) ?: twoWaySyncService?.backupSalesSheetItemsToSheets()
                println("Successfully deleted sales sheet item: ${item.name}")
            } catch (e: Exception) {
                println("Failed to delete sales sheet item: ${e.message}")
                _syncError.value = "Failed to delete sales sheet item: ${e.message}"
            }
        }
    }

    private var institutionSettingsBackupJob: kotlinx.coroutines.Job? = null

    /** Upload shared institution settings (email texts, currency, date offset) to Google Sheets. Debounced for text fields. */
    fun backupInstitutionSettingsToSheets() {
        institutionSettingsBackupJob?.cancel()
        institutionSettingsBackupJob = viewModelScope.launch {
            delay(1500)
            try {
                if (rejectIfCrudSoftLocked("updating institution settings")) return@launch
                syncCoordinator?.afterInstitutionSettingsChanged()
                    ?: twoWaySyncService?.backupInstitutionSettingsToSheets()
            } catch (e: Exception) {
                println("Failed to backup institution settings: ${e.message}")
                _syncError.value = "Failed to backup institution settings: ${e.message}"
            }
        }
    }

    /**
     * Remote products are last-write-wins on `lastModified`, so an edit that reuses the stored
     * timestamp is discarded by every other device. Always move the stamp forward, and stay ahead
     * of the stored value even when the device clock is behind the one that wrote it.
     */
    private suspend fun nextSalesSheetItemStamp(id: Long): Long {
        val stored = repository.getSalesSheetItemById(id)?.lastModified ?: 0L
        return maxOf(System.currentTimeMillis(), stored + 1)
    }

    fun updateSalesSheetItemStatus(id: Long, isActive: Boolean) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating sales item status")) return@launch
                repository.updateSalesSheetItemStatus(id, isActive, nextSalesSheetItemStamp(id))
                val item = repository.getAllSalesSheetItems().first().find { it.id == id }
                if (item != null) {
                    syncCoordinator?.afterSalesItemSaved(item) ?: twoWaySyncService?.backupSalesSheetItemsToSheets()
                } else {
                    twoWaySyncService?.backupSalesSheetItemsToSheets()
                }
                println("Successfully updated sales sheet item status: $id to $isActive")
            } catch (e: Exception) {
                println("Failed to update sales sheet item status: ${e.message}")
                _syncError.value = "Failed to update sales sheet item status: ${e.message}"
            }
        }
    }

    // Job assignment operations - simplified for current Job model
    @Suppress("unused")
    fun assignJobToVolunteer(job: Job, volunteer: Volunteer) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("assigning jobs")) return@launch
                val updatedJob = job.copy(
                    volunteerId = volunteer.id,
                    lastModified = System.currentTimeMillis(),
                )
                repository.updateJob(updatedJob)
                
                // Update volunteer's last shift date
                val updatedVolunteer = volunteer.copy(lastShiftDate = System.currentTimeMillis())
                repository.updateVolunteer(updatedVolunteer)
                syncCoordinator?.afterJobSaved(updatedJob)
                syncCoordinator?.afterVolunteerSaved(updatedVolunteer)
                
                println("Successfully assigned job ${job.jobTypeName} to volunteer ${volunteer.name}")
        } catch (e: Exception) {
                println("Failed to assign job: ${e.message}")
                _syncError.value = "Failed to assign job: ${e.message}"
            }
        }
    }

    @Suppress("unused")
    fun updateVolunteerStatus(volunteer: Volunteer, isActive: Boolean) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("updating volunteers")) return@launch
                val updatedVolunteer = volunteer.copy(
                    isActive = isActive,
                    lastModified = System.currentTimeMillis(),
                )
                repository.updateVolunteer(updatedVolunteer)
                syncCoordinator?.afterVolunteerSaved(updatedVolunteer)
                    ?: twoWaySyncService?.backupVolunteersToSheets()
            } catch (e: Exception) {
                println("Failed to update volunteer status: ${e.message}")
                _syncError.value = "Failed to update volunteer status: ${e.message}"
            }
        }
    }

    // Single element upload methods (App Priority)
    @Suppress("unused")
    private suspend fun uploadSingleGuestToSheets(guest: Guest) {
        try {
            if (!isGoogleSheetsConfigured()) return
            googleSheetsService.initializeSheetsService()
            
            val sheetsId = if (guest.sheetsId == null) {
                // New guest - add to sheets
                googleSheetsService.addGuestToSheets(guest, _venues.value)
            } else {
                // Existing guest - update in sheets
                googleSheetsService.updateGuestInSheets(guest, _venues.value)
                guest.sheetsId
            }
            
            // Update local guest with sheets ID if it changed
            if (guest.sheetsId != sheetsId) {
                val updatedGuest = guest.copy(sheetsId = sheetsId)
                repository.updateGuest(updatedGuest)
            }
            
            println("Successfully uploaded single guest: ${guest.name}")
        } catch (e: Exception) {
            println("Failed to upload single guest: ${e.message}")
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadSingleVolunteerToSheets(volunteer: Volunteer) {
        try {
            if (!isGoogleSheetsConfigured()) return
            googleSheetsService.initializeSheetsService()
            
            val jobs = repository.getAllJobs().first()
            val jobTypeConfigs = repository.getAllJobTypeConfigs().first()
            val benefitPrimaryRank = BenefitCalculator.calculateVolunteerBenefitStatus(
                volunteer, jobs, jobTypeConfigs
            ).rank
            
            val sheetsId = if (volunteer.sheetsId == null) {
                // New volunteer - add to sheets
                googleSheetsService.addVolunteerToSheets(volunteer, benefitPrimaryRank)
            } else {
                // Existing volunteer - update in sheets
                googleSheetsService.updateVolunteerInSheets(volunteer, benefitPrimaryRank)
                volunteer.sheetsId
            }
            
            // Update local volunteer with sheets ID if it changed
            if (volunteer.sheetsId != sheetsId) {
                val updatedVolunteer = volunteer.copy(sheetsId = sheetsId)
                repository.updateVolunteer(updatedVolunteer)
            }
            
            println("Successfully uploaded single volunteer: ${volunteer.name}")
        } catch (e: Exception) {
            println("Failed to upload single volunteer: ${e.message}")
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadSingleJobToSheets(job: Job) {
        try {
            if (!isGoogleSheetsConfigured()) return
            googleSheetsService.initializeSheetsService()
            
            val sheetsId = if (job.sheetsId == null) {
                // New job - add to sheets
                googleSheetsService.addJobToSheets(
                    job,
                    _venues.value,
                    _jobTypeConfigs.value,
                    volunteerDisplayNameForSheetsJob(job.volunteerId)
                )
            } else {
                // Existing job - update in sheets
                googleSheetsService.updateJobInSheets(
                    job,
                    _venues.value,
                    _jobTypeConfigs.value,
                    volunteerDisplayNameForSheetsJob(job.volunteerId)
                )
                job.sheetsId
            }
            
            // Update local job with sheets ID
            if (sheetsId != null && job.sheetsId != sheetsId) {
                val updatedJob = job.copy(sheetsId = sheetsId)
                repository.updateJob(updatedJob)
            }
            
            println("Successfully uploaded single job: ${job.jobTypeName}")
        } catch (e: Exception) {
            println("Failed to upload single job: ${e.message}")
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadSingleJobTypeToSheets(config: JobTypeConfig) {
        try {
            if (!isGoogleSheetsConfigured()) return
            googleSheetsService.initializeSheetsService()
            
            val sheetsId = if (config.sheetsId == null) {
                // New job type - add to sheets
                googleSheetsService.addJobTypeToSheets(config)
            } else {
                // Existing job type - update in sheets
                googleSheetsService.updateJobTypeInSheets(config)
                config.sheetsId
            }
            
            // Update local job type with sheets ID if it changed
            if (config.sheetsId != sheetsId) {
                val updatedConfig = config.copy(sheetsId = sheetsId)
                repository.updateJobTypeConfig(updatedConfig)
            }
            
            println("Successfully uploaded single job type: ${config.name}")
        } catch (e: Exception) {
            println("Failed to upload single job type: ${e.message}")
        }
    }

    // Targeted sync operations for specific data types (Sheets Priority)
    @Suppress("unused")
    fun syncGuestsOnly() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Starting complete sync for guests (sheets priority)")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                // Perform database operations on IO dispatcher
                withContext(Dispatchers.IO) {
                    googleSheetsService.initializeSheetsService()
                    
                    // Download all guests from sheets
                    val remoteGuests = downloadGuestsFromSheets()
                    println("Downloaded ${remoteGuests.size} guests from sheets")
                    
                    // Always clear and replace with sheets data to handle deletions properly
                    // Clear local guests first
                    repository.clearAllGuests()
                    println("🧹 Cleared all local guests")
                    
                    // Insert remote guests (even if empty, this handles deletions)
                    for (guest in remoteGuests) {
                        repository.insertGuest(guest)
                    }
                    
                    if (remoteGuests.isNotEmpty()) {
                        println("✅ Replaced local guests with ${remoteGuests.size} guests from Google Sheets")
                    } else {
                        println("✅ Cleared all local guests - Google Sheets is empty (all guests deleted)")
                    }
                }
                
                // CRITICAL: Refresh guest data on Main dispatcher to trigger UI update
                withContext(Dispatchers.Main) {
                    val updatedGuests = repository.getAllGuests().first()
                    _guests.value = removeDuplicateGuests(updatedGuests)
                    println("✅ Guest UI refreshed on Main dispatcher: ${_guests.value.size} guests")
                }
                
                // Recompute and merge volunteer benefit entries locally
                recalcAndUploadVolunteerGuestList()
                
                // Update sync time
                updateSyncTime()
                
                println("Complete guest sync completed successfully")
                
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Guest sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Guest sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    @Suppress("unused")
    fun syncVolunteersOnly() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Starting complete sync for volunteers (sheets priority)")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                // Perform database operations on IO dispatcher
                withContext(Dispatchers.IO) {
                    googleSheetsService.initializeSheetsService()
                    
                    // Download all volunteers from sheets
                    val remoteVolunteers = downloadVolunteersFromSheets()
                    println("Downloaded ${remoteVolunteers.size} volunteers from sheets")
                    
                    // Always clear and replace with sheets data to handle deletions properly
                    // Clear local volunteers first
                    repository.clearAllVolunteers()
                    println("🧹 Cleared all local volunteers")
                    
                    // Insert remote volunteers (even if empty, this handles deletions)
                    for (volunteer in remoteVolunteers) {
                        repository.insertVolunteer(volunteer)
                    }
                    
                    if (remoteVolunteers.isNotEmpty()) {
                        println("✅ Replaced local volunteers with ${remoteVolunteers.size} volunteers from Google Sheets")
                    } else {
                        println("✅ Cleared all local volunteers - Google Sheets is empty (all volunteers deleted)")
                    }
                }
                
                // CRITICAL: Refresh volunteer data on Main dispatcher
                withContext(Dispatchers.Main) {
                    refreshVolunteerData()
                    println("✅ Volunteer UI refreshed on Main dispatcher")
                }
                
                // Update activity and last time worked from jobs
                updateVolunteerActivityFromJobs()
                // Recompute guestlist benefits since ranks/volunteers may have changed
                recalcAndUploadVolunteerGuestList()
                
                // Update sync time
                updateSyncTime()
                
                println("Complete volunteer sync completed successfully")
                
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Volunteer sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Volunteer sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    @Suppress("unused")
    fun syncJobsOnly() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Starting targeted sync for jobs only")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                // Perform database operations on IO dispatcher
                withContext(Dispatchers.IO) {
                    googleSheetsService.initializeSheetsService()
                    
                    // Get current local jobs and job type configs
                    val localJobs = repository.getAllJobs().first()
                    val localJobTypeConfigs = repository.getAllJobTypeConfigs().first()
                    println("Local jobs: ${localJobs.size}, Job types: ${localJobTypeConfigs.size}")
                    
                    // Download all jobs from sheets
                    val remoteJobs = downloadJobsFromSheets(localJobTypeConfigs)
                    println("Downloaded ${remoteJobs.size} jobs from sheets")
                    
                    // Always clear and replace with sheets data to handle deletions properly
                    // Clear local jobs first
                    repository.clearAllJobs()
                    println("🧹 Cleared all local jobs")
                    
                    // Insert remote jobs (even if empty, this handles deletions)
                    for (job in remoteJobs) {
                        repository.insertJob(job)
                    }
                    
                    if (remoteJobs.isNotEmpty()) {
                        println("✅ Replaced local jobs with ${remoteJobs.size} jobs from Google Sheets")
                    } else {
                        println("✅ Cleared all local jobs - Google Sheets is empty (all jobs deleted)")
                    }
                }
                
                // CRITICAL: Refresh job data on Main dispatcher
                withContext(Dispatchers.Main) {
                    refreshJobData()
                    println("✅ Job UI refreshed on Main dispatcher")
                }
                
                // Refresh job data
                refreshJobData()
                
                // Update volunteer activity based on job assignments
                updateVolunteerActivityFromJobs()
                // Recompute guestlist benefits since job history affects ranks
                recalcAndUploadVolunteerGuestList()
                
                // Update sync time
                updateSyncTime()
                
                println("Targeted job sync completed successfully")
                
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Job sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Job sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    fun syncJobTypesOnly() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Starting targeted sync for job types only")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Get current local job type configs
                val localJobTypeConfigs = repository.getAllJobTypeConfigs().first()
                println("Local job types: ${localJobTypeConfigs.size}")
                
                // Download all job types from sheets
                val remoteJobTypeConfigs = downloadJobTypesFromSheets()
                println("Downloaded ${remoteJobTypeConfigs.size} job types from sheets")
                
                // Clear local job types and replace with sheets data
                repository.clearAllJobTypeConfigs()
                val localJobTypesByName = localJobTypeConfigs.associateBy { it.name }
                for (config in remoteJobTypeConfigs) {
                    repository.insertJobTypeConfig(config.keepingLocalOnlyFields(localJobTypesByName[config.name]))
                }
                
                // Refresh job type data
                refreshJobTypeData()
                
                // Update sync time
                updateSyncTime()
                
                println("Targeted job type sync completed successfully")
                
                } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Job type sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Job type sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    @Suppress("unused")
    fun syncVenuesOnly() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Starting targeted sync for venues only")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Get current local venues
                val localVenues = repository.getAllVenues().first()
                println("Local venues: ${localVenues.size}")
                
                // Download all venues from sheets
                val remoteVenues = downloadVenuesFromSheets()
                println("Downloaded ${remoteVenues.size} venues from sheets")
                
                // Clear local venues and replace with sheets data
                repository.clearAllVenues()
                for (venue in remoteVenues) {
                    repository.insertVenue(venue)
                }
                
                // Refresh venue data
                refreshVenueData()
                
                // Update sync time
                updateSyncTime()
                
                println("Targeted venue sync completed successfully")
                
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Venue sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Venue sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // Smart bidirectional sync operations (for full sync when needed)
    fun syncWithGoogleSheets() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val coordinator = syncCoordinator
                if (coordinator != null) {
                    println("Manual sync via SyncCoordinator")
                    val result = withContext(Dispatchers.IO) { coordinator.performManualSync() }
                    if (result.isSuccess) {
                        refreshAllData()
                        recalcAndUploadVolunteerGuestList()
                        if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) {
                            refreshTemporaryGuestsFromSheets()
                        }
                        updateSyncTime()
                    } else {
                        val errorMsg = (result as? SyncResult.Error)?.message ?: "Sync failed"
                        _syncError.value = errorMsg
                        showSyncErrorIfNotSuppressed(errorMsg)
                    }
                    return@launch
                }

                println("Starting smart bidirectional sync with Google Sheets")
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                val localGuests = repository.getAllGuests().first()
                val localVolunteers = repository.getAllActiveVolunteers().first()
                val localJobs = repository.getAllJobs().first()
                val localJobTypeConfigs = repository.getAllJobTypeConfigs().first()
                val localVenues = repository.getAllVenues().first()
                twoWaySyncService?.backupToGoogleSheets()
                val (remoteGuests, remoteVolunteers, remoteJobs, remoteJobTypeConfigs, remoteVenues) = downloadChangesFromSheets()
                smartMergeData(localGuests, localVolunteers, localJobs, localJobTypeConfigs, localVenues,
                              remoteGuests, remoteVolunteers, remoteJobs, remoteJobTypeConfigs, remoteVenues)
                refreshAllData()
                updateSyncTime()
                println("Smart bidirectional sync completed successfully")
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    // Upload local changes to Google Sheets (App priority)
    private suspend fun uploadLocalChangesToSheets(
        localGuests: List<Guest>,
        localVolunteers: List<Volunteer>,
        localJobs: List<Job>,
        localJobTypeConfigs: List<JobTypeConfig>,
        localVenues: List<VenueEntity>
    ) {
        try {
            // Safety check: Only upload if we have local data to prevent clearing existing sheets data
            val hasLocalData = localGuests.isNotEmpty() || localVolunteers.isNotEmpty() || 
                              localJobs.isNotEmpty() || localJobTypeConfigs.isNotEmpty() || localVenues.isNotEmpty()
            
            if (!hasLocalData) {
                println("⚠️ No local data found - skipping upload to prevent clearing existing Google Sheets data")
                println("This is likely a first-time setup. Will only download from Google Sheets.")
                return
            }
            
            println("📤 Local data found - uploading to Google Sheets...")
            println("Local data - Guests: ${localGuests.size}, Volunteers: ${localVolunteers.size}, Jobs: ${localJobs.size}, JobTypes: ${localJobTypeConfigs.size}, Venues: ${localVenues.size}")
            
            // Upload to Google Sheets
            googleSheetsService.syncJobTypeConfigsToSheets(localJobTypeConfigs)
            googleSheetsService.syncGuestsToSheets(localGuests, localVenues)
            val volunteerRanksForSheet = BenefitCalculator.volunteerPrimaryRanksForSheetUpload(
                localVolunteers, localJobs, localJobTypeConfigs
            )
            googleSheetsService.syncVolunteersToSheets(localVolunteers, volunteerRanksForSheet)
            googleSheetsService.syncJobsToSheets(localJobs, localVenues, localJobTypeConfigs, localVolunteers)
            googleSheetsService.syncVenuesToSheets(localVenues)
            
            println("Step 1 completed: Local changes uploaded to Google Sheets")
                } catch (e: Exception) {
            println("Failed to upload local changes: ${e.message}")
            throw e
        }
    }
    
    // Download changes from Google Sheets
    private suspend fun downloadChangesFromSheets(): Tuple5<List<Guest>, List<Volunteer>, List<Job>, List<JobTypeConfig>, List<VenueEntity>> {
        try {
            // Download job type configs first
            val remoteJobTypeConfigs = googleSheetsService.syncJobTypeConfigsFromSheets()
            println("Retrieved ${remoteJobTypeConfigs.size} job type configs from sheets")
            
            // Download venues
            val remoteVenues = googleSheetsService.syncVenuesFromSheets()
            println("Retrieved ${remoteVenues.size} venues from sheets")
            
            // Download all other data
            val (remoteGuests, remoteVolunteers, remoteJobs) = googleSheetsService.syncAllFromSheetsWithJobTypes(remoteJobTypeConfigs)
            println("Retrieved from sheets - Guests: ${remoteGuests.size}, Volunteers: ${remoteVolunteers.size}, Jobs: ${remoteJobs.size}")
            
            return Tuple5(remoteGuests, remoteVolunteers, remoteJobs, remoteJobTypeConfigs, remoteVenues)
            } catch (e: Exception) {
            println("Failed to download changes from sheets: ${e.message}")
            throw e
        }
    }
    
    // Smart merge with conflict resolution
    private suspend fun smartMergeData(
        localGuests: List<Guest>,
        localVolunteers: List<Volunteer>,
        localJobs: List<Job>,
        localJobTypeConfigs: List<JobTypeConfig>,
        localVenues: List<VenueEntity>,
        remoteGuests: List<Guest>,
        remoteVolunteers: List<Volunteer>,
        remoteJobs: List<Job>,
        remoteJobTypeConfigs: List<JobTypeConfig>,
        remoteVenues: List<VenueEntity>
    ) {
        // Get deleted items to prevent re-downloading
        val deletedGuests = deletionTracker?.getDeletedGuests() ?: emptyList()
        val deletedVolunteers = deletionTracker?.getDeletedVolunteers() ?: emptyList()
        val deletedJobs = deletionTracker?.getDeletedJobs() ?: emptyList()
        val deletedJobTypes = deletionTracker?.getDeletedJobTypes() ?: emptyList()
        val deletedVenues = deletionTracker?.getDeletedVenues() ?: emptyList()
        
        println("Deletion tracking - Guests: ${deletedGuests.size}, Volunteers: ${deletedVolunteers.size}, Jobs: ${deletedJobs.size}, JobTypes: ${deletedJobTypes.size}, Venues: ${deletedVenues.size}")
            var guestsAdded = 0
        var guestsUpdated = 0
            var volunteersAdded = 0
        var volunteersUpdated = 0
            var jobsAdded = 0
        var jobsUpdated = 0
        var jobTypesAdded = 0
        var jobTypesUpdated = 0
        
        // Merge Job Type Configs
        for (remoteConfig in remoteJobTypeConfigs) {
            // Check if this item was deleted locally
            val isDeleted = deletedJobTypes.any {
                it.businessKey == remoteConfig.name
            }
            
            if (isDeleted) {
                println("Skipping deleted job type config: ${remoteConfig.name}")
                continue
            }
            
            val localConfig = localJobTypeConfigs.find { it.name == remoteConfig.name }
            if (localConfig == null) {
                // New config from sheets
                try {
                    repository.insertJobTypeConfig(remoteConfig)
                    jobTypesAdded++
                    println("Added new job type config: ${remoteConfig.name}")
                } catch (e: Exception) {
                    println("Failed to add job type config: ${remoteConfig.name} - ${e.message}")
                }
            } else if (remoteConfig.lastModified > localConfig.lastModified) {
                // Remote version is newer
                try {
                    repository.updateJobTypeConfig(remoteConfig.keepingLocalOnlyFields(localConfig).copy(id = localConfig.id))
                    jobTypesUpdated++
                    println("Updated job type config: ${remoteConfig.name}")
        } catch (e: Exception) {
                    println("Failed to update job type config: ${remoteConfig.name} - ${e.message}")
                }
            }
        }
        
        // Merge Venues
        val smVenue = platformContext?.let { SettingsManager(it) }
        val myDeviceIdVenue = smVenue?.getOrCreatePersistentDeviceId()
        var venuesAdded = 0
        var venuesUpdated = 0
        for (remoteVenue in remoteVenues) {
            // Check if this item was deleted locally
            val isDeleted = deletedVenues.any {
                it.businessKey == remoteVenue.name
            }
            
            if (isDeleted) {
                println("Skipping deleted venue: ${remoteVenue.name}")
                continue
            }
            
            val localVenue = localVenues.find { it.name == remoteVenue.name }
            if (localVenue == null) {
                // New venue from sheets
                try {
                    repository.insertVenue(remoteVenue)
                    venuesAdded++
                    println("Added new venue: ${remoteVenue.name}")
                } catch (e: Exception) {
                    println("Failed to add venue: ${remoteVenue.name} - ${e.message}")
                }
            } else {
                val keepLocalPeopleCounter = smVenue != null && myDeviceIdVenue != null &&
                    shouldKeepLocalPeopleCounterWhenPullingFromSheet(smVenue, myDeviceIdVenue, localVenue)
                val remoteVenueMetaNewer = remoteVenue.lastModified > localVenue.lastModified
                val remoteCounterNewer = remoteVenue.peopleCounterLastModified > localVenue.peopleCounterLastModified
                if (remoteVenueMetaNewer) {
                    try {
                        val merged = if (keepLocalPeopleCounter) {
                            remoteVenue.copy(
                                id = localVenue.id,
                                peopleCounterCount = localVenue.peopleCounterCount,
                                peopleCounterWriterDeviceId = localVenue.peopleCounterWriterDeviceId,
                                peopleCounterWriterAccountEmail = localVenue.peopleCounterWriterAccountEmail,
                                peopleCounterLastModified = localVenue.peopleCounterLastModified
                            )
                        } else {
                            remoteVenue.copy(id = localVenue.id)
                        }
                        repository.updateVenue(merged)
                        venuesUpdated++
                        println("Updated venue: ${remoteVenue.name}")
                    } catch (e: Exception) {
                        println("Failed to update venue: ${remoteVenue.name} - ${e.message}")
                    }
                } else if (remoteCounterNewer && !keepLocalPeopleCounter) {
                    try {
                        repository.updateVenue(
                            localVenue.copy(
                                peopleCounterCount = remoteVenue.peopleCounterCount,
                                peopleCounterWriterDeviceId = remoteVenue.peopleCounterWriterDeviceId,
                                peopleCounterWriterAccountEmail = remoteVenue.peopleCounterWriterAccountEmail,
                                peopleCounterLastModified = remoteVenue.peopleCounterLastModified
                            )
                        )
                        venuesUpdated++
                        println("Updated venue counter from sheets: ${remoteVenue.name}")
                    } catch (e: Exception) {
                        println("Failed to update venue counter: ${remoteVenue.name} - ${e.message}")
                    }
                }
            }
        }
        
        // Merge Guests
        for (remoteGuest in remoteGuests) {
            // Check if this item was deleted locally
            val isDeleted = deletedGuests.any {
                it.businessKey == remoteGuest.nanoId
            }
            
            if (isDeleted) {
                println("Skipping deleted guest: ${remoteGuest.name}")
                continue
            }
            
            val localGuest = localGuests.find { guestSameSyncIdentity(it, remoteGuest) }
            if (localGuest == null) {
                // New guest from sheets
                try {
                    repository.insertGuest(remoteGuest)
                    guestsAdded++
                    println("Added new guest: ${remoteGuest.name}")
                } catch (e: Exception) {
                    println("Failed to add guest: ${remoteGuest.name} - ${e.message}")
                }
            } else if (remoteGuest.lastModified > localGuest.lastModified) {
                // Remote version is newer
                try {
                    repository.updateGuest(remoteGuest.copy(id = localGuest.id))
                    guestsUpdated++
                    println("Updated guest: ${remoteGuest.name}")
                } catch (e: Exception) {
                    println("Failed to update guest: ${remoteGuest.name} - ${e.message}")
                }
            }
        }
        
        // Merge Volunteers
        for (remoteVolunteer in remoteVolunteers) {
            // Check if this item was deleted locally
            val isDeleted = deletedVolunteers.any {
                it.businessKey == remoteVolunteer.id
            }
            
            if (isDeleted) {
                println("Skipping deleted volunteer: ${remoteVolunteer.name}")
                continue
            }
            
            val localVolunteer = localVolunteers.find {
                it.id == remoteVolunteer.id ||
                (it.name == remoteVolunteer.name && it.lastNameAbbreviation == remoteVolunteer.lastNameAbbreviation)
            }
            if (localVolunteer == null) {
                // New volunteer from sheets
                try {
                    repository.insertVolunteer(remoteVolunteer)
                        volunteersAdded++
                    println("Added new volunteer: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to add volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            } else if (remoteVolunteer.lastModified > localVolunteer.lastModified) {
                // Remote version is newer
                // Google Sheets is source of truth for NanoIDs - adopt the remote ID
                try {
                    if (localVolunteer.id != remoteVolunteer.id) {
                        // NanoID changed - need to update jobs that reference this volunteer
                        println("🔄 Volunteer '${remoteVolunteer.name}' NanoID changed: '${localVolunteer.id}' → '${remoteVolunteer.id}'")
                        repository.updateJobsVolunteerId(localVolunteer.id, remoteVolunteer.id)
                        repository.deleteVolunteer(localVolunteer)
                        repository.insertVolunteer(remoteVolunteer)
                    } else {
                        repository.updateVolunteer(remoteVolunteer)
                    }
                    volunteersUpdated++
                    println("Updated volunteer: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to update volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            }
        }
        
        // Merge Jobs
        for (remoteJob in remoteJobs) {
            // Check if this item was deleted locally
            val remoteJobBusinessKey =
                "${remoteJob.volunteerId}_${remoteJob.jobTypeName}_${remoteJob.date}_${remoteJob.venueName}_${remoteJob.shiftTime}"
            val isDeleted = deletedJobs.any {
                it.businessKey == remoteJobBusinessKey
            }
            
            if (isDeleted) {
                println("Skipping deleted job: ${remoteJob.jobTypeName}")
                continue
            }
            
            val localJob = localJobs.find { 
                it.volunteerId == remoteJob.volunteerId &&
                it.jobTypeName == remoteJob.jobTypeName &&
                it.date == remoteJob.date &&
                it.venueName == remoteJob.venueName &&
                it.shiftTime == remoteJob.shiftTime
            }
            if (localJob == null) {
                // New job from sheets
                try {
                    repository.insertJob(remoteJob)
                        jobsAdded++
                    println("Added new job: ${remoteJob.jobTypeName}")
            } catch (e: Exception) {
                    println("Failed to add job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            } else if (remoteJob.lastModified > localJob.lastModified) {
                // Remote version is newer
                try {
                    repository.updateJob(remoteJob.copy(id = localJob.id))
                    jobsUpdated++
                    println("Updated job: ${remoteJob.jobTypeName}")
                } catch (e: Exception) {
                    println("Failed to update job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            }
        }
        
        println("Smart merge results:")
        println("Job Types: +$jobTypesAdded ~$jobTypesUpdated")
        println("Venues: +$venuesAdded ~$venuesUpdated")
        println("Guests: +$guestsAdded ~$guestsUpdated")
        println("Volunteers: +$volunteersAdded ~$volunteersUpdated")
        println("Jobs: +$jobsAdded ~$jobsUpdated")
    }
    
    // Helper data class for returning multiple values
    @Suppress("unused")
    private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
    
    // Helper methods for targeted sync operations
    @Suppress("unused")
    private suspend fun uploadGuestsToSheets(guests: List<Guest>) {
        try {
            val venues = repository.getAllVenues().first()
            googleSheetsService.syncGuestsToSheets(guests, venues)
            println("Uploaded ${guests.size} guests to sheets")
        } catch (e: Exception) {
            println("Failed to upload guests: ${e.message}")
            throw e
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadVolunteersToSheets(volunteers: List<Volunteer>) {
        try {
            val jobs = repository.getAllJobs().first()
            val jobTypeConfigs = repository.getAllJobTypeConfigs().first()
            val volunteerRanksForSheet = BenefitCalculator.volunteerPrimaryRanksForSheetUpload(
                volunteers, jobs, jobTypeConfigs
            )
            googleSheetsService.syncVolunteersToSheets(volunteers, volunteerRanksForSheet)
            println("Uploaded ${volunteers.size} volunteers to sheets")
            } catch (e: Exception) {
            println("Failed to upload volunteers: ${e.message}")
            throw e
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadJobsToSheets(jobs: List<Job>) {
        try {
            val venues = repository.getAllVenues().first()
            val volunteers = repository.getAllVolunteers().first()
            googleSheetsService.syncJobsToSheets(jobs, venues, _jobTypeConfigs.value, volunteers)
            println("Uploaded ${jobs.size} jobs to sheets")
        } catch (e: Exception) {
            println("Failed to upload jobs: ${e.message}")
            throw e
        }
    }
    
    @Suppress("unused")
    private suspend fun uploadJobTypesToSheets(jobTypes: List<JobTypeConfig>) {
        try {
            googleSheetsService.syncJobTypeConfigsToSheets(jobTypes)
            println("Uploaded ${jobTypes.size} job types to sheets")
        } catch (e: Exception) {
            println("Failed to upload job types: ${e.message}")
            throw e
        }
    }
    
    private suspend fun downloadGuestsFromSheets(): List<Guest> {
        try {
            val guests = googleSheetsService.syncGuestsFromSheets()
            println("Downloaded ${guests.size} guests from sheets")
            return guests
        } catch (e: Exception) {
            println("Failed to download guests: ${e.message}")
            throw e
        }
    }

    private suspend fun refreshTemporaryGuestsFromSheets() = withContext(Dispatchers.IO) {
        try {
            val ctx = platformContext ?: return@withContext
            val settingsManager = SettingsManager(ctx)
            if (settingsManager.getBackendType() == BackendType.FIREBASE) {
                // Temp guests live in Room + Firestore; do not wipe from Sheets.
                withContext(Dispatchers.Main) { refreshGuestData() }
                return@withContext
            }

            if (!settingsManager.isConfigured()) {
                println("Skipping temporary guest refresh - Google Sheets not configured")
                return@withContext
            }

            val tempService = googleSheetsService
            if (tempService.getSheetsService() == null) {
                tempService.initializeSheetsService()
            }

            val tempGuestsRaw = tempService.syncTempGuestsFromSheets()

            // Respect the custom “day change” offset from settings (e.g. 3h → day switches at 03:00)
            val offsetHours = settingsManager.getDateChangeOffsetHours()
            val zone = java.time.ZoneId.of("Europe/Zurich")
            val now = java.time.ZonedDateTime.now(zone)
            val effectiveNow = if (offsetHours != 0 && now.hour < offsetHours) {
                now.minusDays(1)
            } else {
                now
            }
            val effectiveToday = effectiveNow.toLocalDate()

            val guests = tempGuestsRaw.map { temp ->
                Guest(
                    sheetsId = temp.rowNumber.toString(),
                    nanoId = NanoIdGenerator.ensureValidNanoId(temp.nanoId, temp.guestName),
                    name = temp.guestName,
                    email = "",
                    phoneNumber = "",
                    // A temporary guest comes alone unless an admin gives a +n.
                    invitations = 0,
                    venueName = "BOTH",
                    notes = temp.comment,
                    isVolunteerBenefit = false,
                    volunteerId = null,
                    lastModified = temp.modificationDate.atStartOfDay(zone).toEpochSecond() * 1000,
                    isTemporaryGuest = true,
                    temporaryArtistName = temp.artistName,
                    temporaryEventDate = temp.eventDate.atStartOfDay(zone).toEpochSecond() * 1000,
                    temporaryContactPhone = temp.artistContactPhone
                )
            }

            repository.replaceTemporaryGuests(guests)
            withContext(Dispatchers.Main) {
                refreshGuestData()
            }
            updateSyncTime()
            println("Refreshed ${guests.size} temporary guests from sheets (effective today: $effectiveToday, offsetHours=$offsetHours)")
        } catch (e: Exception) {
            println("Failed to refresh temporary guests from sheets: ${e.message}")
        }
    }

    fun refreshTemporaryGuests() {
        viewModelScope.launch {
            refreshTemporaryGuestsFromSheets()
        }
    }
    
    private suspend fun downloadVolunteersFromSheets(): List<Volunteer> {
        try {
            val volunteers = googleSheetsService.syncVolunteersFromSheets()
            println("Downloaded ${volunteers.size} volunteers from sheets")
            return volunteers
        } catch (e: Exception) {
            println("Failed to download volunteers: ${e.message}")
            throw e
        }
    }
    
    private suspend fun downloadJobsFromSheets(jobTypeConfigs: List<JobTypeConfig>): List<Job> {
        try {
            val volunteers = repository.getAllVolunteers().first()
            val jobs = googleSheetsService.syncJobsFromSheets(jobTypeConfigs, volunteers)
            println("Downloaded ${jobs.size} jobs from sheets")
            return jobs
        } catch (e: Exception) {
            println("Failed to download jobs: ${e.message}")
            throw e
        }
    }
    
    private suspend fun downloadJobTypesFromSheets(): List<JobTypeConfig> {
        try {
            val jobTypes = googleSheetsService.syncJobTypeConfigsFromSheets()
            println("Downloaded ${jobTypes.size} job types from sheets")
            return jobTypes
        } catch (e: Exception) {
            println("Failed to download job types: ${e.message}")
            throw e
        }
    }

    private suspend fun downloadVenuesFromSheets(): List<VenueEntity> {
        try {
            val venues = googleSheetsService.syncVenuesFromSheets()
            println("Downloaded ${venues.size} venues from sheets")
            return venues
        } catch (e: Exception) {
            println("Failed to download venues: ${e.message}")
            throw e
        }
    }
    
    @Suppress("unused")
    private suspend fun mergeGuestData(localGuests: List<Guest>, remoteGuests: List<Guest>) {
        val deletedGuests = deletionTracker?.getDeletedGuests() ?: emptyList()
        var guestsAdded = 0
        var guestsUpdated = 0
        
        for (remoteGuest in remoteGuests) {
            // Check if this item was deleted locally
            val isDeleted = deletedGuests.any {
                it.businessKey == remoteGuest.nanoId
            }
            
            if (isDeleted) {
                println("Skipping deleted guest: ${remoteGuest.name}")
                continue
            }
            
            val localGuest = localGuests.find { guestSameSyncIdentity(it, remoteGuest) }
            if (localGuest == null) {
                // New guest from sheets
                try {
                    repository.insertGuest(remoteGuest)
                    guestsAdded++
                    println("Added new guest: ${remoteGuest.name}")
            } catch (e: Exception) {
                    println("Failed to add guest: ${remoteGuest.name} - ${e.message}")
                }
            } else if (remoteGuest.lastModified > localGuest.lastModified) {
                // Remote version is newer
                try {
                    repository.updateGuest(remoteGuest.copy(id = localGuest.id))
                    guestsUpdated++
                    println("Updated guest: ${remoteGuest.name}")
                } catch (e: Exception) {
                    println("Failed to update guest: ${remoteGuest.name} - ${e.message}")
                }
            }
        }
        
        println("Guest merge results: +$guestsAdded ~$guestsUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeVolunteerData(localVolunteers: List<Volunteer>, remoteVolunteers: List<Volunteer>) {
        val deletedVolunteers = deletionTracker?.getDeletedVolunteers() ?: emptyList()
        var volunteersAdded = 0
        var volunteersUpdated = 0
        
        // Get all jobs to calculate activity - OPTIMIZED: group once instead of filtering for each volunteer
        val allJobs = repository.getAllJobs().first()
        val jobsByVolunteerId = VolunteerActivityManager.groupJobsByVolunteerId(allJobs)
        
        // OPTIMIZED: Create lookup maps for O(1) access instead of O(n) find operations
        val localVolunteersById = localVolunteers.associateBy { it.id }
        // Use name + abbreviation as key to allow multiple volunteers with same first name
        val localVolunteersByFullName = localVolunteers.associateBy { "${it.name}_${it.lastNameAbbreviation}" }
        
        // OPTIMIZED: Create sets for O(1) deletion checks instead of O(n) any operations
        val deletedVolunteerKeys = deletedVolunteers.mapNotNullTo(mutableSetOf()) { it.businessKey }
        
        for (remoteVolunteer in remoteVolunteers) {
            // OPTIMIZED: Use set lookup instead of any (O(1) vs O(n))
            val isDeleted = remoteVolunteer.id in deletedVolunteerKeys
            
            if (isDeleted) {
                println("Skipping deleted volunteer: ${remoteVolunteer.name} ${remoteVolunteer.lastNameAbbreviation}")
                continue
            }
            
            // OPTIMIZED: Use map lookup instead of find (O(1) vs O(n))
            val localVolunteer = localVolunteersById[remoteVolunteer.id]
                ?: localVolunteersByFullName["${remoteVolunteer.name}_${remoteVolunteer.lastNameAbbreviation}"]
            if (localVolunteer == null) {
                // New volunteer from sheets
                try {
                    // Calculate activity based on job assignments - OPTIMIZED: uses map lookup
                    val updatedVolunteer = VolunteerActivityManager.calculateActivityFromJobsMap(remoteVolunteer, jobsByVolunteerId)
                    repository.insertVolunteer(updatedVolunteer)
                    volunteersAdded++
                    println("Added new volunteer: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to add volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            } else if (remoteVolunteer.lastModified > localVolunteer.lastModified) {
                // Remote version is newer
                // Google Sheets is source of truth for NanoIDs - adopt the remote ID
                try {
                    // Calculate activity based on job assignments - OPTIMIZED: uses map lookup
                    val updatedVolunteer = VolunteerActivityManager.calculateActivityFromJobsMap(remoteVolunteer, jobsByVolunteerId)
                    if (localVolunteer.id != remoteVolunteer.id) {
                        // NanoID changed - need to update jobs that reference this volunteer
                        println("🔄 Volunteer '${remoteVolunteer.name}' NanoID changed: '${localVolunteer.id}' → '${remoteVolunteer.id}'")
                        repository.updateJobsVolunteerId(localVolunteer.id, remoteVolunteer.id)
                        repository.deleteVolunteer(localVolunteer)
                        repository.insertVolunteer(updatedVolunteer)
                    } else {
                        repository.updateVolunteer(updatedVolunteer)
                    }
                    volunteersUpdated++
                    println("Updated volunteer: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to update volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            } else {
                // Local version is newer or same - update activity based on jobs
                try {
                    // Calculate activity based on job assignments - OPTIMIZED: uses map lookup
                    val updatedVolunteer = VolunteerActivityManager.calculateActivityFromJobsMap(localVolunteer, jobsByVolunteerId)
                    if (updatedVolunteer.lastShiftDate != localVolunteer.lastShiftDate || 
                        updatedVolunteer.isActive != localVolunteer.isActive) {
                        repository.updateVolunteer(updatedVolunteer)
                        volunteersUpdated++
                        println("Updated volunteer activity: ${localVolunteer.name} - active: ${updatedVolunteer.isActive}")
                    }
                } catch (e: Exception) {
                    println("Failed to update volunteer activity: ${localVolunteer.name} - ${e.message}")
                }
            }
        }
        
        println("Volunteer merge results: +$volunteersAdded ~$volunteersUpdated")
    }
    
    // Sheets priority merge methods (remote data wins conflicts)
    @Suppress("unused")
    private suspend fun mergeGuestDataSheetsPriority(localGuests: List<Guest>, remoteGuests: List<Guest>) {
        val deletedGuests = deletionTracker?.getDeletedGuests() ?: emptyList()
        var guestsAdded = 0
        var guestsUpdated = 0
        
        for (remoteGuest in remoteGuests) {
            // Check if this item was deleted locally
            val isDeleted = deletedGuests.any {
                it.businessKey == remoteGuest.nanoId
            }
            
            if (isDeleted) {
                println("Skipping deleted guest: ${remoteGuest.name}")
                continue
            }
            
            val localGuest = localGuests.find { guestSameSyncIdentity(it, remoteGuest) }
            if (localGuest == null) {
                // New guest from sheets
                try {
                    repository.insertGuest(remoteGuest)
                    guestsAdded++
                    println("Added new guest from sheets: ${remoteGuest.name}")
                } catch (e: Exception) {
                    println("Failed to add guest: ${remoteGuest.name} - ${e.message}")
                }
            } else {
                // Always use remote version (sheets priority)
                try {
                    repository.updateGuest(remoteGuest.copy(id = localGuest.id))
                    guestsUpdated++
                    println("Updated guest from sheets: ${remoteGuest.name}")
            } catch (e: Exception) {
                    println("Failed to update guest: ${remoteGuest.name} - ${e.message}")
                }
            }
        }
        
        println("Sheets priority guest merge results: +$guestsAdded ~$guestsUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeVolunteerDataSheetsPriority(localVolunteers: List<Volunteer>, remoteVolunteers: List<Volunteer>) {
        val deletedVolunteers = deletionTracker?.getDeletedVolunteers() ?: emptyList()
        var volunteersAdded = 0
        var volunteersUpdated = 0

        // Get all jobs to calculate activity - OPTIMIZED: group once instead of filtering for each volunteer
        val allJobs = repository.getAllJobs().first()
        val jobsByVolunteerId = VolunteerActivityManager.groupJobsByVolunteerId(allJobs)

        // OPTIMIZED: Create lookup maps for O(1) access instead of O(n) find operations
        val localVolunteersById = localVolunteers.associateBy { it.id }
        // Use name + abbreviation as key to allow multiple volunteers with same first name
        val localVolunteersByFullName = localVolunteers.associateBy { "${it.name}_${it.lastNameAbbreviation}" }

        // OPTIMIZED: Create sets for O(1) deletion checks instead of O(n) any operations
        val deletedVolunteerKeys = deletedVolunteers.mapNotNullTo(mutableSetOf()) { it.businessKey }

        for (remoteVolunteer in remoteVolunteers) {
            // OPTIMIZED: Use set lookup instead of any (O(1) vs O(n))
            val isDeleted = remoteVolunteer.id in deletedVolunteerKeys

            if (isDeleted) {
                println("Skipping deleted volunteer: ${remoteVolunteer.name} ${remoteVolunteer.lastNameAbbreviation}")
                continue
            }

            // OPTIMIZED: Use map lookup instead of find (O(1) vs O(n))
            val localVolunteer = localVolunteersById[remoteVolunteer.id]
                ?: localVolunteersByFullName["${remoteVolunteer.name}_${remoteVolunteer.lastNameAbbreviation}"]
            if (localVolunteer == null) {
                // New volunteer from sheets
                try {
                    // Calculate activity based on job assignments - OPTIMIZED: uses map lookup
                    val updatedVolunteer = VolunteerActivityManager.calculateActivityFromJobsMap(remoteVolunteer, jobsByVolunteerId)
                    repository.insertVolunteer(updatedVolunteer)
                    volunteersAdded++
                    println("Added new volunteer from sheets: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to add volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            } else {
                // Always use remote version (sheets priority)
                // Google Sheets is source of truth for NanoIDs - adopt the remote ID
                try {
                    // Calculate activity based on job assignments - OPTIMIZED: uses map lookup
                    val updatedVolunteer = VolunteerActivityManager.calculateActivityFromJobsMap(remoteVolunteer, jobsByVolunteerId)
                    if (localVolunteer.id != remoteVolunteer.id) {
                        // NanoID changed - need to update jobs that reference this volunteer
                        println("🔄 Volunteer '${remoteVolunteer.name}' NanoID changed: '${localVolunteer.id}' → '${remoteVolunteer.id}'")
                        repository.updateJobsVolunteerId(localVolunteer.id, remoteVolunteer.id)
                        repository.deleteVolunteer(localVolunteer)
                        repository.insertVolunteer(updatedVolunteer)
                    } else {
                        repository.updateVolunteer(updatedVolunteer)
                    }
                    volunteersUpdated++
                    println("Updated volunteer from sheets: ${remoteVolunteer.name}")
                } catch (e: Exception) {
                    println("Failed to update volunteer: ${remoteVolunteer.name} - ${e.message}")
                }
            }
        }

        println("Sheets priority volunteer merge results: +$volunteersAdded ~$volunteersUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeJobDataSheetsPriority(localJobs: List<Job>, remoteJobs: List<Job>) {
        val deletedJobs = deletionTracker?.getDeletedJobs() ?: emptyList()
        var jobsAdded = 0
        var jobsUpdated = 0

        for (remoteJob in remoteJobs) {
            // Check if this item was deleted locally
            val remoteJobBusinessKey =
                "${remoteJob.volunteerId}_${remoteJob.jobTypeName}_${remoteJob.date}_${remoteJob.venueName}_${remoteJob.shiftTime}"
            val isDeleted = deletedJobs.any {
                it.businessKey == remoteJobBusinessKey
            }

            if (isDeleted) {
                println("Skipping deleted job: ${remoteJob.jobTypeName}")
                continue
            }

            val localJob = localJobs.find {
                it.volunteerId == remoteJob.volunteerId &&
                it.jobTypeName == remoteJob.jobTypeName &&
                it.date == remoteJob.date &&
                it.venueName == remoteJob.venueName &&
                it.shiftTime == remoteJob.shiftTime
            }
            if (localJob == null) {
                // New job from sheets
                try {
                    repository.insertJob(remoteJob)
                    jobsAdded++
                    println("Added new job from sheets: ${remoteJob.jobTypeName}")
            } catch (e: Exception) {
                    println("Failed to add job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            } else {
                // Always use remote version (sheets priority)
                try {
                    repository.updateJob(remoteJob.copy(id = localJob.id))
                    jobsUpdated++
                    println("Updated job from sheets: ${remoteJob.jobTypeName}")
                } catch (e: Exception) {
                    println("Failed to update job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            }
        }

        println("Sheets priority job merge results: +$jobsAdded ~$jobsUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeJobTypeDataSheetsPriority(localJobTypes: List<JobTypeConfig>, remoteJobTypes: List<JobTypeConfig>) {
        val deletedJobTypes = deletionTracker?.getDeletedJobTypes() ?: emptyList()
        var jobTypesAdded = 0
        var jobTypesUpdated = 0

        for (remoteJobType in remoteJobTypes) {
            // Check if this item was deleted locally
            val isDeleted = deletedJobTypes.any {
                it.businessKey == remoteJobType.name
            }

            if (isDeleted) {
                println("Skipping deleted job type: ${remoteJobType.name}")
                continue
            }

            val localJobType = localJobTypes.find { it.name == remoteJobType.name }
            if (localJobType == null) {
                // New job type from sheets
                try {
                    repository.insertJobTypeConfig(remoteJobType)
                    jobTypesAdded++
                    println("Added new job type from sheets: ${remoteJobType.name}")
            } catch (e: Exception) {
                    println("Failed to add job type: ${remoteJobType.name} - ${e.message}")
                }
            } else {
                // Always use remote version (sheets priority)
                try {
                    repository.updateJobTypeConfig(remoteJobType.keepingLocalOnlyFields(localJobType).copy(id = localJobType.id))
                    jobTypesUpdated++
                    println("Updated job type from sheets: ${remoteJobType.name}")
                } catch (e: Exception) {
                    println("Failed to update job type: ${remoteJobType.name} - ${e.message}")
                }
            }
        }

        println("Sheets priority job type merge results: +$jobTypesAdded ~$jobTypesUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeJobData(localJobs: List<Job>, remoteJobs: List<Job>) {
        val deletedJobs = deletionTracker?.getDeletedJobs() ?: emptyList()
        var jobsAdded = 0
        var jobsUpdated = 0
        
        for (remoteJob in remoteJobs) {
            // Check if this item was deleted locally
            val remoteJobBusinessKey =
                "${remoteJob.volunteerId}_${remoteJob.jobTypeName}_${remoteJob.date}_${remoteJob.venueName}_${remoteJob.shiftTime}"
            val isDeleted = deletedJobs.any {
                it.businessKey == remoteJobBusinessKey
            }
            
            if (isDeleted) {
                println("Skipping deleted job: ${remoteJob.jobTypeName}")
                continue
            }
            
            val localJob = localJobs.find {
                it.volunteerId == remoteJob.volunteerId &&
                it.jobTypeName == remoteJob.jobTypeName &&
                it.date == remoteJob.date &&
                it.venueName == remoteJob.venueName &&
                it.shiftTime == remoteJob.shiftTime
            }
            if (localJob == null) {
                // New job from sheets
                try {
                    repository.insertJob(remoteJob)
                    jobsAdded++
                    println("Added new job: ${remoteJob.jobTypeName}")
                } catch (e: Exception) {
                    println("Failed to add job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            } else if (remoteJob.lastModified > localJob.lastModified) {
                // Remote version is newer
                try {
                    repository.updateJob(remoteJob.copy(id = localJob.id))
                    jobsUpdated++
                    println("Updated job: ${remoteJob.jobTypeName}")
                } catch (e: Exception) {
                    println("Failed to update job: ${remoteJob.jobTypeName} - ${e.message}")
                }
            }
        }
        
        println("Job merge results: +$jobsAdded ~$jobsUpdated")
    }
    
    @Suppress("unused")
    private suspend fun mergeJobTypeData(localJobTypes: List<JobTypeConfig>, remoteJobTypes: List<JobTypeConfig>) {
        val deletedJobTypes = deletionTracker?.getDeletedJobTypes() ?: emptyList()
        var jobTypesAdded = 0
        var jobTypesUpdated = 0
        
        for (remoteJobType in remoteJobTypes) {
            // Check if this item was deleted locally
            val isDeleted = deletedJobTypes.any {
                it.businessKey == remoteJobType.name
            }
            
            if (isDeleted) {
                println("Skipping deleted job type: ${remoteJobType.name}")
                continue
            }
            
            val localJobType = localJobTypes.find { it.name == remoteJobType.name }
            if (localJobType == null) {
                // New job type from sheets
                try {
                    repository.insertJobTypeConfig(remoteJobType)
                    jobTypesAdded++
                    println("Added new job type: ${remoteJobType.name}")
                } catch (e: Exception) {
                    println("Failed to add job type: ${remoteJobType.name} - ${e.message}")
                }
            } else if (remoteJobType.lastModified > localJobType.lastModified) {
                // Remote version is newer
                try {
                    repository.updateJobTypeConfig(remoteJobType.keepingLocalOnlyFields(localJobType).copy(id = localJobType.id))
                    jobTypesUpdated++
                    println("Updated job type: ${remoteJobType.name}")
                } catch (e: Exception) {
                    println("Failed to update job type: ${remoteJobType.name} - ${e.message}")
                }
            }
        }
        
        println("Job type merge results: +$jobTypesAdded ~$jobTypesUpdated")
    }
    
    private suspend fun refreshGuestData() {
        val updatedGuests = repository.getAllGuests().first()
        _guests.value = removeDuplicateGuests(updatedGuests)
    }
    
    private suspend fun refreshVolunteerData() {
        val updatedVolunteers = repository.getAllVolunteers().first()
        val uniqueVolunteers = removeDuplicateVolunteers(updatedVolunteers)
        _volunteers.value = uniqueVolunteers
        println("🔄 Refreshed volunteer data: ${uniqueVolunteers.size} volunteers")
    }
    
    private suspend fun refreshJobData() {
        val updatedJobs = repository.getAllJobs().first()
        _jobs.value = removeDuplicateJobs(updatedJobs)
    }
    
    private suspend fun refreshJobTypeData() {
        val updatedJobTypes = repository.getAllJobTypeConfigs().first()
        _jobTypeConfigs.value = removeDuplicateJobTypes(updatedJobTypes)
    }
    
    private suspend fun refreshVenueData() {
        val updatedVenues = withContext(Dispatchers.IO) {
            repository.getAllVenues().first()
        }
        withContext(Dispatchers.Main) {
            _venues.value = removeDuplicateVenues(updatedVenues)
        }
    }

    private suspend fun refreshSalesSheetItemData() {
        val updatedItems = filterForVisibleOrg(repository.getAllSalesSheetItems().first()) { it.firebaseOrgId }
        _salesSheetItems.value = updatedItems
    }
    
    private fun updateSyncTime() {
        val currentTime = System.currentTimeMillis()
        platformContext?.let { ctx ->
            SettingsManager(ctx).recordSheetsPullAt(currentTime)
        }
        _lastSyncTime.value = currentTime
    }

    // Sync app data to Google Sheets (merge-safe: reads remote data before overwriting)
    @Suppress("unused")
    private suspend fun syncToGoogleSheets() {
        try {
            if (!isGoogleSheetsConfigured()) {
                println("Google Sheets not configured, skipping sync")
                return
            }

            twoWaySyncService?.backupToGoogleSheets()

            println("Data synced to Google Sheets successfully")
        } catch (e: Exception) {
            println("Failed to sync to Google Sheets: ${e.message}")
            _syncError.value = "Failed to sync to Google Sheets: ${e.message}"
        }
    }
    
    // NEW TWO-WAY SYNC METHODS
    
    /**
     * SYNC MODE: Download entire dataset from Google Sheets and replace local data
     * This is used for manual sync and scheduled sync
     */
    fun performFullSync() {
        viewModelScope.launch {
            performFullSyncAwait(suppressSyncErrorDialog = false)
        }
    }

    /** Deferred workspace sync (e.g. after welcome) — skipped when Firebase listeners are LIVE. */
    fun performAutomaticFullSyncIfNeeded() {
        viewModelScope.launch {
            if (skipAutomaticFirebasePull()) return@launch
            performFullSyncAwait(suppressSyncErrorDialog = false)
        }
    }

    /**
     * Same as [performFullSync] but suspends until the sync job finishes. Use this for security
     * gates (first-admin precheck) where fire-and-forget would leave local Room empty while the UI
     * already decided there is no remote admin.
     */
    suspend fun performFullSyncAwait(suppressSyncErrorDialog: Boolean = false): SyncResult {
        _isSyncing.value = true
        _syncError.value = null

        AppLogger.i("EventManagerViewModel", "Starting full sync")

        return try {
            val result = withContext(Dispatchers.IO) {
                syncCoordinator?.performStartupSync() ?: syncManager?.performFullSync()
            } ?: SyncResult.Error("Full sync failed")

            if (result.isSuccess) {
                println("🔄 Sync successful, refreshing UI data...")
                println("📊 Before refresh - Guests: ${_guests.value.size}, Volunteers: ${_volunteers.value.size}")

                // refreshAllData already hops IO/Default/Main — don't pin the whole call on Main.
                refreshAllData()
                println("✅ UI data refreshed after sync")
                println("📊 After refresh - Guests: ${_guests.value.size}, Volunteers: ${_volunteers.value.size}")

                withContext(Dispatchers.IO) {
                    recalcAndUploadVolunteerGuestList()
                    if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) {
                        refreshTemporaryGuestsFromSheets()
                    }
                }
                updateSyncTime()

                AppLogger.i("EventManagerViewModel", "Full sync completed successfully")
                println("✅✅✅ Full sync completed successfully - UI should be updated now")
                result
            } else {
                val errorMsg = (result as? SyncResult.Error)?.message ?: "Full sync failed"
                _syncError.value = errorMsg
                AppLogger.e("EventManagerViewModel", "Full sync failed: $errorMsg")
                if (!suppressSyncErrorDialog) {
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
                try {
                    recalcAndUploadVolunteerGuestList(skipSheetsUpload = true)
                } catch (re: Exception) {
                    println("⚠️ Volunteer guest list recalc after failed sync: ${re.message}")
                }
                result
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val errorMsg = when {
                e.message?.contains("429") == true || e.message?.contains("Rate limit") == true ->
                    "Rate limit exceeded. Please try again later."
                else -> "Full sync failed: ${e.message}"
            }
            _syncError.value = errorMsg
            AppLogger.e("EventManagerViewModel", "Full sync exception", e)
            if (!suppressSyncErrorDialog) {
                showSyncErrorIfNotSuppressed(errorMsg)
            }
            println("Full sync error: $errorMsg")
            try {
                recalcAndUploadVolunteerGuestList(skipSheetsUpload = true)
            } catch (re: Exception) {
                println("⚠️ Volunteer guest list recalc after sync exception: ${re.message}")
            }
            SyncResult.Error(errorMsg)
        } catch (e: Throwable) {
            val errorMsg = "Full sync failed: ${e.message ?: e::class.simpleName}"
            _syncError.value = errorMsg
            AppLogger.e("EventManagerViewModel", "Full sync fatal error", e)
            if (!suppressSyncErrorDialog) {
                showSyncErrorIfNotSuppressed(errorMsg)
            }
            SyncResult.Error(errorMsg)
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Ensures sheet structure + data are ready before the admin NFC/QR gate.
     * Never marks the gate ready from jobs/venues alone — guests/volunteers must be settled in Room.
     */
    fun prepareForAdminAuthentication() {
        viewModelScope.launch {
            _adminGateSyncSucceeded.value = null
            _syncError.value = null
            try {
                if (institutionHasLocalAdminFromDb()) {
                    withContext(Dispatchers.Main) { refreshAllData() }
                    _adminGateSyncSucceeded.value = true
                    return@launch
                }

                if (_isSyncing.value) {
                    AppLogger.i(
                        "EventManagerViewModel",
                        "Admin gate waiting for in-flight sync instead of starting another",
                    )
                    isSyncing.first { !it }
                    if (institutionHasLocalAdminFromDb()) {
                        withContext(Dispatchers.Main) { refreshAllData() }
                        _adminGateSyncSucceeded.value = true
                        AppLogger.i("EventManagerViewModel", "Admin gate preparation reused in-flight sync")
                        return@launch
                    }
                }

                if (hasFreshRemotePullForAdminGate()) {
                    val snapshot = readStableMemberRosterSnapshot()
                    val hasAdmin = institutionHasLocalAdminForActiveOrg(snapshot.guests, snapshot.volunteers)
                    if (hasAdmin) {
                        withContext(Dispatchers.Main) { refreshAllData() }
                        _adminGateSyncSucceeded.value = true
                        return@launch
                    }
                    if (snapshot.memberCount == 0) {
                        _adminGateSyncSucceeded.value = true
                        return@launch
                    }
                }

                _isSyncing.value = true
                AppLogger.i(
                    "EventManagerViewModel",
                    "Preparing remote sync for admin authentication gate",
                )
                val result = withContext(Dispatchers.IO) {
                    syncCoordinator?.prepareForAdminGate()
                        ?: syncManager?.repairSheetStructureThenFullDownload()
                }
                if (result?.isSuccess == true) {
                    readStableMemberRosterSnapshot()
                    println("🔄 Admin gate sync successful, refreshing UI data...")
                    withContext(Dispatchers.Main) {
                        refreshAllData()
                    }
                    updateSyncTime()
                    _adminGateSyncSucceeded.value = true
                    AppLogger.i("EventManagerViewModel", "Admin gate preparation completed")
                    withContext(Dispatchers.IO) {
                        recalcAndUploadVolunteerGuestList()
                        if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) {
                            refreshTemporaryGuestsFromSheets()
                        }
                    }
                } else {
                    val errorResult = result as? SyncResult.Error
                    val errorMsg = errorResult?.message ?: "Admin gate sync failed"
                    _syncError.value = errorMsg
                    _adminGateSyncSucceeded.value = false
                    AppLogger.e("EventManagerViewModel", "Admin gate sync failed: $errorMsg")
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true ->
                        "Rate limit exceeded. Please try again later."
                    else -> "Admin gate sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                _adminGateSyncSucceeded.value = false
                AppLogger.e("EventManagerViewModel", "Admin gate sync exception", e)
                showSyncErrorIfNotSuppressed(errorMsg)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun retryAdminGateSync() {
        prepareForAdminAuthentication()
    }

    private fun hasFreshRemotePullForAdminGate(
        maxAgeMs: Long = adminGateFreshSyncMs,
    ): Boolean {
        val memory = _lastSyncTime.value
        val persisted = platformContext?.let { SettingsManager(it).getLastSheetsPullAt() } ?: 0L
        val last = maxOf(memory, persisted)
        return last > 0L && System.currentTimeMillis() - last < maxAgeMs
    }

    // Unified guest list: regular guests + volunteer benefits (computed locally)
    private suspend fun computeVolunteerGuestEntries(): List<Guest> {
        try {
            val offsetHours = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
            val statuses = repository.getAllVolunteerBenefitStatuses(offsetHours)
            val entries = mutableListOf<Guest>()
            
            // Batch load all volunteers instead of querying one-by-one
            val allVolunteers = repository.getAllVolunteers().first()
            val volunteersById = allVolunteers.associateBy { it.id }
            
            for (status in statuses) {
                val benefits = status.benefits
                if (!benefits.guestListAccess) continue
                val futureEntryPoolRemaining = benefits.futureEventEntriesRemaining ?: 0
                if (!benefits.isActive && futureEntryPoolRemaining <= 0) continue

                // Guest list row only if free entry, +1 / invites, or redeemable future entries — not drinks/bar alone
                val hasEntryOrTickets = benefits.freeEntry ||
                    benefits.friendInvitation ||
                    benefits.inviteCount > 0 ||
                    futureEntryPoolRemaining > 0
                if (!hasEntryOrTickets) continue

                val volunteer = volunteersById[status.volunteerId] ?: continue
                entries.add(
                    Guest(
                        name = volunteer.name,
                        lastNameAbbreviation = volunteer.lastNameAbbreviation,
                        invitations = benefits.inviteCount,
                        venueName = "BOTH",
                        notes = "Volunteer benefit - ${getRankDisplayName(status.rank)}",
                        isVolunteerBenefit = true,
                        volunteerId = volunteer.id,
                        nfcCardUid = volunteer.nfcCardUid,
                        firebaseOrgId = volunteer.firebaseOrgId.ifBlank { resolveActiveFirebaseOrgIdForWrites() },
                    )
                )
            }
            
            return entries
        } catch (e: Exception) {
            println("Error computing volunteer guest entries: ${e.message}")
            e.printStackTrace()
            return emptyList()
        }
    }

    suspend fun recalcAndUploadVolunteerGuestList(skipSheetsUpload: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            println("Starting volunteer guest list recalculation with differential updates...")

            // Compute new volunteer entries
            val newVolunteerGuests = computeVolunteerGuestEntries()
            println("Computed ${newVolunteerGuests.size} volunteer guest entries")

            val existingVolunteerGuests = repository.getVolunteerBenefitGuests()
            println("Found ${existingVolunteerGuests.size} existing volunteer benefit guests")

            val diff = VolunteerBenefitGuestMerge.diff(
                existingVolunteerGuests,
                newVolunteerGuests,
                resolveActiveFirebaseOrgIdForWrites(),
            )
            val toDelete = diff.toDelete
            val toInsert = diff.toInsert
            val toUpdate = diff.toUpdate

            println("Volunteer benefit changes: ${toInsert.size} new, ${toUpdate.size} modified, ${toDelete.size} deleted")

            // Apply database changes
            if (toDelete.isNotEmpty()) {
                toDelete.forEach { repository.deleteGuest(it) }
            }
            if (toInsert.isNotEmpty()) {
                toInsert.forEach { repository.insertGuest(it) }
            }
            if (toUpdate.isNotEmpty()) {
                toUpdate.forEach { repository.updateGuest(it) }
            }

            // Apply targeted UI updates only if there were changes
            val hasChanges = toDelete.isNotEmpty() || toInsert.isNotEmpty() || toUpdate.isNotEmpty()
            if (hasChanges) {
                withContext(Dispatchers.Main) {
                    val currentGuests = _guests.value.toMutableList()
                    
                    // Remove deleted volunteer benefits from UI
                    toDelete.forEach { deleted ->
                        currentGuests.removeAll { VolunteerBenefitGuestMerge.isSameBenefitRow(it, deleted) }
                    }
                    
                    // Add new volunteer benefits to UI
                    currentGuests.addAll(toInsert)
                    
                    // Update modified volunteer benefits in UI
                    toUpdate.forEach { updated ->
                        val index = currentGuests.indexOfFirst { it.volunteerId == updated.volunteerId && it.isVolunteerBenefit }
                        if (index >= 0) {
                            currentGuests[index] = updated
                        } else {
                            // If not found, add it
                            currentGuests.add(updated)
                        }
                    }
                    
                    _guests.value = removeDuplicateGuests(currentGuests)
                    println("✅ Applied ${toInsert.size + toUpdate.size + toDelete.size} volunteer benefit UI updates")
                }
            } else {
                println("No volunteer benefit changes to apply to UI")
            }

            // Upload to Google Sheets only after local/UI state is updated so the guest list reacts
            // immediately even if network sync is slow or rate-limited.
            val firebaseMode = settingsManagerCached?.getBackendType() == BackendType.FIREBASE
            if (!skipSheetsUpload && !firebaseMode && isGoogleSheetsConfigured()) {
                println("Uploading volunteer guest list to Google Sheets...")
                googleSheetsService.initializeSheetsService()
                googleSheetsService.syncVolunteerGuestListToSheets(newVolunteerGuests, _venues.value)
                println("Successfully uploaded volunteer guest list to Google Sheets")
            } else if (firebaseMode) {
                toDelete.forEach { guest ->
                    syncCoordinator?.afterGuestDeleted(guest)
                }
                (toInsert + toUpdate).forEach { guest ->
                    syncCoordinator?.afterGuestSaved(guest)
                }
            }
            
            println("Volunteer guest list recalculation completed successfully")
        } catch (e: Exception) {
            println("Failed to recalc/upload volunteer guest list: ${e.message}")
            e.printStackTrace()
        }
    }

    /**
     * PAGE CHANGE SYNC: Download only current page and new page data
     * This is used when user changes pages in the app
     */
    fun performPageChangeSync(currentPage: String, newPage: String) {
        viewModelScope.launch {
            if (skipAutomaticFirebasePull()) return@launch
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val result = withContext(Dispatchers.IO) {
                    syncCoordinator?.performPageChangeSync(currentPage, newPage)
                        ?: syncManager?.performSmartPageChangeSync(currentPage, newPage)
                }
                
                if (result?.isSuccess == true) {
                    // Refresh all data after successful sync
                    refreshAllData()
                    println("Page change sync completed successfully")
                } else {
                    val errorResult = result as? SyncResult.Error
                    _syncError.value = errorResult?.message ?: "Page change sync failed"
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Page change sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Page change sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * SIMPLE PAGE CHANGE SYNC: Download only current page and new page data
     * This is used when user changes pages in the app (simpler version)
     */
    @Suppress("unused")
    fun performSimplePageChangeSync(currentPage: String, newPage: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val result = withContext(Dispatchers.IO) {
                    syncCoordinator?.performPageChangeSync(currentPage, newPage)
                        ?: syncManager?.performPageChangeSync(currentPage, newPage)
                }
                
                if (result?.isSuccess == true) {
                    // Refresh all data after successful sync
                    refreshAllData()
                    println("Simple page change sync completed successfully")
                } else {
                    val errorResult = result as? SyncResult.Error
                    val errorMsg = errorResult?.message ?: "Page change sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Page change sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("Page change sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * BACKUP MODE: Upload entire local dataset to Google Sheets
     * This overwrites the corresponding Google Sheet tab completely
     */
    fun performBackupToSheets() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val result = syncManager?.performBackupToSheets()
                
                if (result?.isSuccess == true) {
                    println("Backup to Google Sheets completed successfully")
                } else {
                    val errorResult = result as? SyncResult.Error
                    _syncError.value = errorResult?.message ?: "Backup failed"
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Backup failed: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Backup error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * VALIDATION: Check Google Sheets structure
     */
    fun validateGoogleSheetsStructure() {
        viewModelScope.launch {
            try {
                val diagnostics = syncManager?.validateGoogleSheetsStructure()
                if (diagnostics != null) {
                    println("Google Sheets validation: $diagnostics")
                    _syncError.value = "Validation completed. Check logs for details."
                } else {
                    _syncError.value = "Validation failed: SyncManager not available"
                }
            } catch (e: Exception) {
                _syncError.value = "Validation failed: ${e.message}"
                println("Validation error: ${e.message}")
            }
        }
    }
    
    /**
     * DATA STRUCTURE VALIDATION: Ensure consistent headers and data structure
     */
    fun validateDataStructure() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val result = syncManager?.validateDataStructure()
                if (result?.isSuccess == true) {
                    val successResult = result as ValidationResult.Success
                    if (successResult.isValid) {
                        _syncError.value = "Data structure validation passed: ${successResult.message}"
                    } else {
                        _syncError.value = "Data structure validation failed: ${successResult.message}"
                    }
                    println("Data structure validation: ${successResult.message}")
                } else {
                    val errorResult = result as? ValidationResult.Error
                    _syncError.value = errorResult?.message ?: "Data structure validation failed"
                }
            } catch (e: Exception) {
                _syncError.value = "Data structure validation failed: ${e.message}"
                println("Data structure validation error: ${e.message}")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * CREATE OR FIX SHEET STRUCTURE: Ensure all sheets have correct headers
     */
    fun createOrFixSheetStructure() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                val result = syncManager?.createOrFixSheetStructure()
                if (result?.isSuccess == true) {
                    val successResult = result as ValidationResult.Success
                    if (successResult.isValid) {
                        _syncError.value = "Sheet structure created/fixed successfully: ${successResult.message}"
                    } else {
                        _syncError.value = "Sheet structure creation/fix failed: ${successResult.message}"
                    }
                    println("Sheet structure creation/fix: ${successResult.message}")
                } else {
                    val errorResult = result as? ValidationResult.Error
                    _syncError.value = errorResult?.message ?: "Sheet structure creation/fix failed"
                }
            } catch (e: Exception) {
                _syncError.value = "Sheet structure creation/fix failed: ${e.message}"
                println("Sheet structure creation/fix error: ${e.message}")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * GET EXPECTED HEADERS: Get the expected headers for a sheet type
     */
    @Suppress("unused")
    fun getExpectedHeaders(sheetType: String): List<String>? {
        return syncManager?.getExpectedHeaders(sheetType)
    }
    
    /**
     * GET ALL EXPECTED HEADERS: Get all expected headers for all sheet types
     */
    @Suppress("unused")
    fun getAllExpectedHeaders(): Map<String, List<String>> {
        return syncManager?.getAllExpectedHeaders() ?: emptyMap()
    }

    // Convenience methods for different sync modes
    @Suppress("unused")
    fun performAutoSync() = performFullSync()

    @Suppress("unused")
    fun clearSyncError() {
        _syncError.value = null
    }
    
    /**
     * UI CONVENIENCE METHODS for page change sync
     */
    @Suppress("unused")
    fun onPageChangeToGuests() {
        performPageChangeSync("", "guests")
    }
    
    @Suppress("unused")
    fun onPageChangeToVolunteers() {
        performPageChangeSync("", "volunteers")
    }
    
    @Suppress("unused")
    fun onPageChangeToJobs() {
        performPageChangeSync("", "jobs")
    }
    
    @Suppress("unused")
    fun onPageChangeToJobTypes() {
        performPageChangeSync("", "job_types")
    }
    
    @Suppress("unused")
    fun onPageChange(from: String, to: String) {
        performPageChangeSync(from, to)
    }
    
    /**
     * MANUAL SYNC TRIGGERS
     */
    @Suppress("unused")
    fun triggerManualSync() {
        performFullSync()
    }
    
    @Suppress("unused")
    fun triggerBackupToSheets() {
        performBackupToSheets()
    }
    
    @Suppress("unused")
    fun triggerValidation() {
        validateGoogleSheetsStructure()
    }
    
    @Suppress("unused")
    fun triggerDataStructureValidation() {
        validateDataStructure()
    }
    
    @Suppress("unused")
    fun triggerCreateOrFixSheetStructure() {
        createOrFixSheetStructure()
    }
    
    @Suppress("unused")
    fun triggerDuplicateCleanup() {
        cleanupDuplicates()
    }
    
    /**
     * Clear local app data cache (database contents) without touching settings or keys.
     * This removes guests, volunteers, jobs, job types and venues so a fresh sync can repopulate them.
     */
    fun clearAppData() {
        viewModelScope.launch {
            try {
                println("Clearing all local app data (database tables)...")
                repository.clearAllData()
                
                // Refresh in-memory state so UI immediately reflects the cleared data
                refreshAllData()
                
                println("All local app data cleared successfully")
            } catch (e: Exception) {
                println("Failed to clear local app data: ${e.message}")
            }
        }
    }

    /**
     * Full factory reset: wipe DB tables, preferences, and credential/cache files.
     * Caller should navigate back to the setup wizard after [onComplete].
     */
    fun factoryReset(
        settingsManager: SettingsManager,
        fileManager: PlatformFileManager,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                FactoryReset.perform(repository, settingsManager, fileManager)
                refreshAllData()
                onComplete()
            } catch (e: Exception) {
                println("Factory reset failed: ${e.message}")
                onComplete()
            }
        }
    }
    
    /**
     * FORCE REFRESH VOLUNTEERS: Force sync volunteers from Google Sheets
     * This is useful for debugging and ensuring volunteers are properly loaded
     */
    @Suppress("unused")
    fun forceRefreshVolunteers() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Force refreshing volunteers from Google Sheets...")
                twoWaySyncService?.syncVolunteersOnly()
                
                // The continuous .collect() in loadData() will automatically pick up the repository changes
                
                println("Force refresh volunteers completed successfully")
                _syncError.value = "Volunteers refreshed successfully"
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Failed to refresh volunteers: ${e.message}"
                }
                _syncError.value = errorMsg
                println("Force refresh volunteers error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    @Suppress("unused")
    fun clearAllErrors() {
        _syncError.value = null
    }
    
    /**
     * FORCE REFRESH ALL DATA: Force refresh all data from database
     * This is useful for debugging and ensuring data is properly loaded
     */
    @Suppress("unused")
    fun forceRefreshAllData() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("Force refreshing all data from database...")
                
                // Refresh all data
                refreshAllData()
                
                // Update volunteer activity
                updateVolunteerActivityFromJobs()
                
                // Recalculate volunteer guest list
                recalcAndUploadVolunteerGuestList()
                
                println("Force refresh all data completed successfully")
                _syncError.value = "All data refreshed successfully"
            } catch (e: Exception) {
                val errorMsg = "Failed to refresh all data: ${e.message}"
                _syncError.value = errorMsg
                println("Force refresh all data error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    private fun hasLocalDataForVisibleOrg(): Boolean =
        _guests.value.isNotEmpty() ||
            _volunteers.value.isNotEmpty() ||
            _jobs.value.isNotEmpty() ||
            _venues.value.isNotEmpty() ||
            _salesSheetItems.value.isNotEmpty() ||
            _accountTransfers.value.isNotEmpty()

    private suspend fun restoreFirebaseSessionIfNeeded() {
        val ctx = platformContext ?: return
        val auth = createFirebaseAuthService(ctx)
        if (auth.isSignedIn()) return
        auth.restoreSession()
    }

    private suspend fun refreshAllData(dbSettleDelayMs: Long = 100) {
        try {
            vmDebug { "Starting refreshAllData..." }
            
            // Room Flow emissions can lag after batch writes; org switch only changes the filter.
            if (dbSettleDelayMs > 0) {
                delay(dbSettleDelayMs)
            }
            
            // Get data from repository on IO dispatcher
            val (guests, volunteers, jobs, jobTypeConfigs, venues, salesSheetItems, transfers) = withContext(Dispatchers.IO) {
                vmDebug { "Reading fresh data from database..." }
                val guestsData = repository.getAllGuests().first()
                val volunteersData = repository.getAllVolunteers().first()
                val jobsData = repository.getAllJobs().first()
                val jobTypeConfigsData = repository.getAllJobTypeConfigs().first()
                val venuesData = repository.getAllVenues().first()
                val salesSheetItemsData = repository.getAllSalesSheetItems().first()
                val transfersData = repository.getAllAccountTransfersOnce()
                
                vmDebug {
                    "Database read complete: ${guestsData.size} guests, ${volunteersData.size} volunteers, " +
                        "${jobsData.size} jobs, ${jobTypeConfigsData.size} job types, ${venuesData.size} venues, " +
                        "${salesSheetItemsData.size} sales items, ${transfersData.size} transfers"
                }
                
                Sept(guestsData, volunteersData, jobsData, jobTypeConfigsData, venuesData, salesSheetItemsData, transfersData)
            }

            val cloakroomRows = withContext(Dispatchers.IO) { repository.getAllCloakroomCards().first() }

            // Dedupe / org filter / balances off Main (same algorithms, less UI jank)
            data class PreparedLists(
                val guests: List<Guest>,
                val volunteers: List<Volunteer>,
                val jobs: List<Job>,
                val jobTypes: List<JobTypeConfig>,
                val venues: List<VenueEntity>,
                val sales: List<SalesSheetItem>,
                val transfers: List<AccountTransfer>,
                val balances: Map<AccountHolderKey, Double>,
            )
            val prepared = withContext(Dispatchers.Default) {
                val nextTransfers = filterForVisibleOrg(transfers) { it.firebaseOrgId }
                PreparedLists(
                    guests = removeDuplicateGuests(guests),
                    volunteers = removeDuplicateVolunteers(volunteers),
                    jobs = removeDuplicateJobs(jobs),
                    jobTypes = removeDuplicateJobTypes(jobTypeConfigs),
                    venues = removeDuplicateVenues(venues),
                    sales = filterForVisibleOrg(salesSheetItems) { it.firebaseOrgId }.sortedBy { it.name },
                    transfers = nextTransfers,
                    balances = AccountBalanceService.computeAllBalances(nextTransfers),
                )
            }
            
            // Update StateFlows on Main dispatcher to ensure Compose recomposition.
            // Yield between large list writes so the welcome/topo frame can breathe.
            withContext(Dispatchers.Main) {
                val oldGuestCount = _guests.value.size
                val oldVolunteerCount = _volunteers.value.size

                if (_guests.value != prepared.guests) _guests.value = prepared.guests
                yield()
                if (_volunteers.value != prepared.volunteers) _volunteers.value = prepared.volunteers
                yield()
                if (_jobs.value != prepared.jobs) _jobs.value = prepared.jobs
                yield()
                if (_jobTypeConfigs.value != prepared.jobTypes) _jobTypeConfigs.value = prepared.jobTypes
                if (_venues.value != prepared.venues) _venues.value = prepared.venues
                yield()
                if (_salesSheetItems.value != prepared.sales) _salesSheetItems.value = prepared.sales
                if (_cloakroomCards.value != cloakroomRows) _cloakroomCards.value = cloakroomRows
                if (_accountTransfers.value != prepared.transfers) {
                    _accountTransfers.value = prepared.transfers
                    _accountBalances.value = prepared.balances
                }
                publishProfilePhotosUploadEnabled()
                publishAnnouncementsBilleterieSendEnabled()
                publishEnabledSpaces()
                publishPhotoBoothSettings()
                publishOnboardingSettings()
                publishPosSubcategories()
                publishTemporaryGuestSettings()
                publishGuestFormSettings()
                publishVolunteerPortalSettings()

                vmDebug {
                    "StateFlows updated - Guests: $oldGuestCount → ${_guests.value.size}, " +
                        "Volunteers: $oldVolunteerCount → ${_volunteers.value.size}, Jobs: ${_jobs.value.size}, " +
                        "Job Types: ${_jobTypeConfigs.value.size}, Venues: ${_venues.value.size}, " +
                        "Sales Items: ${_salesSheetItems.value.size}"
                }
            }
            reconcilePeopleCounterAfterVenuesChangedInternal()
            checkForNewAnnouncements(prepared.venues)
        } catch (e: Exception) {
            vmDebug { "Failed to refresh data: ${e.message}" }
            AppLogger.e(VM_LOG_TAG, "Failed to refresh data", e)
        }
    }
    
    // Helper classes for returning values from suspend function
    private data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
    private data class Sext<A, B, C, D, E, F>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E, val sixth: F)
    private data class Sept<A, B, C, D, E, F, G>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
        val sixth: F,
        val seventh: G,
    )
    
    /**
     * Updates volunteer activity based on current jobs
     */
    @Suppress("unused")
    private fun updateVolunteerActivity(volunteers: List<Volunteer>): List<Volunteer> {
        val currentJobs = _jobs.value
        return if (currentJobs.isNotEmpty()) {
            VolunteerActivityManager.updateVolunteerActivityFromJobs(volunteers, currentJobs)
        } else {
            volunteers
        }
    }
    
    /**
     * Updates volunteer activity when jobs are loaded
     */
    private fun updateVolunteerActivityFromCurrentJobs() {
        // Run computation off the main thread to avoid blocking the UI
        viewModelScope.launch(Dispatchers.Default) {
            val currentVolunteers = _volunteers.value
            val currentJobs = _jobs.value

            if (currentVolunteers.isNotEmpty() && currentJobs.isNotEmpty()) {
                val updatedVolunteers =
                    VolunteerActivityManager.updateVolunteerActivityFromJobs(currentVolunteers, currentJobs)

                // Switch back to main thread only for state update
                withContext(Dispatchers.Main) {
                    if (_volunteers.value != updatedVolunteers) {
                        _volunteers.value = updatedVolunteers
                    }
                    vmDebug {
                        "Updated volunteer activity for ${updatedVolunteers.size} volunteers based on ${currentJobs.size} jobs"
                    }
                }
            }
            // If no jobs are loaded yet, activity will be calculated when jobs are available
        }
    }
    
    /**
     * CLEANUP DUPLICATES: Remove duplicate entries from the database
     * This is called once when the app starts to clean up any existing duplicates
     */
    private fun cleanupDuplicates() {
        viewModelScope.launch {
            try {
                println("Starting duplicate cleanup...")
                
                // Clean up duplicate guests
                val allGuests = repository.getAllGuests().first()
                val uniqueGuests = PersistIdentityDedupe.guests(allGuests)
                if (allGuests.size != uniqueGuests.size) {
                    println("Found ${allGuests.size - uniqueGuests.size} duplicate guests, cleaning up...")
                    repository.clearAllGuests()
                    uniqueGuests.forEach { repository.insertGuest(it) }
                }
                
                // Clean up duplicate volunteers
                val allVolunteers = repository.getAllVolunteers().first()
                val uniqueVolunteers = PersistIdentityDedupe.volunteers(allVolunteers)
                if (allVolunteers.size != uniqueVolunteers.size) {
                    println("Found ${allVolunteers.size - uniqueVolunteers.size} duplicate volunteers, cleaning up...")
                    repository.clearAllVolunteers()
                    uniqueVolunteers.forEach { repository.insertVolunteer(it) }
                }
                
                // Clean up duplicate jobs
                val allJobs = repository.getAllJobs().first()
                val uniqueJobs = PersistIdentityDedupe.jobs(allJobs)
                if (allJobs.size != uniqueJobs.size) {
                    println("Found ${allJobs.size - uniqueJobs.size} duplicate jobs, cleaning up...")
                    repository.clearAllJobs()
                    uniqueJobs.forEach { repository.insertJob(it) }
                }
                
                // Clean up duplicate job types
                val allJobTypes = repository.getAllJobTypeConfigs().first()
                val uniqueJobTypes = PersistIdentityDedupe.jobTypes(allJobTypes)
                if (allJobTypes.size != uniqueJobTypes.size) {
                    println("Found ${allJobTypes.size - uniqueJobTypes.size} duplicate job types, cleaning up...")
                    repository.clearAllJobTypeConfigs()
                    uniqueJobTypes.forEach { repository.insertJobTypeConfig(it) }
                }
                
                println("Duplicate cleanup completed")
                if (syncCoordinator != null) {
                    syncCoordinator?.performManualSync()
                }
                
            } catch (e: Exception) {
                println("Failed to cleanup duplicates: ${e.message}")
            }
        }
    }
    
    /**
     * DUPLICATE PREVENTION: Remove duplicate entries based on unique identifiers
     * This ensures the UI only shows unique items
     */
    
    
    
    /**
     * Same logical guest row for merge/sync.
     *
     * IMPORTANT: Google Sheets row numbers are not stable because full-tab uploads
     * clear and rewrite rows. Never match guests by [sheetsId] first, otherwise two
     * rows can "swap identities" across sync cycles and appear/disappear in UI.
     *
     * Identity priority:
     * 1) Guest NanoID (stable across devices/syncs)
     * 2) Volunteer-benefit volunteerId (for benefit rows)
     */
    private fun guestSameSyncIdentity(local: Guest, remote: Guest): Boolean {
        if (NanoIdGenerator.isValidNanoId(remote.nanoId) &&
            NanoIdGenerator.isValidNanoId(local.nanoId) &&
            local.nanoId == remote.nanoId
        ) {
            return true
        }
        if (local.isVolunteerBenefit && remote.isVolunteerBenefit &&
            local.volunteerId != null && local.volunteerId == remote.volunteerId
        ) {
            return true
        }
        return false
    }

    /**
     * Remove in-memory duplicate guest rows: collapse by guest [nanoId] when valid;
     * otherwise fall back to DB row id so rows are not merged by name/content alone.
     */
    private fun removeDuplicateGuests(guests: List<Guest>): List<Guest> {
        val scoped = filterForVisibleOrg(guests) { it.firebaseOrgId }
        if (scoped.isEmpty()) return scoped
        fun dedupeKey(g: Guest): String {
            return if (NanoIdGenerator.isValidNanoId(g.nanoId)) g.nanoId else "row:${g.id}"
        }
        // Fast path: no identity collisions → skip groupBy allocation
        val seen = HashSet<String>(scoped.size)
        var hasDuplicates = false
        for (g in scoped) {
            if (!seen.add(dedupeKey(g))) {
                hasDuplicates = true
                break
            }
        }
        val uniqueByIdentity = if (!hasDuplicates) {
            scoped
        } else {
            scoped.groupBy { dedupeKey(it) }.values.map { group ->
                // Keep the newest entry for each identity to avoid reverting recent changes.
                group.maxByOrNull { it.lastModified } ?: group.first()
            }
        }
        return VolunteerBenefitGuestMerge.collapseDuplicates(uniqueByIdentity)
    }
    
    /**
     * Remove duplicate volunteers based on the following rules:
     * 1. If NanoID is the same → keep the OLDER one (lower lastModified)
     * 2. If NanoID is different BUT all info is exactly the same → keep the OLDER one
     * 3. Everything else should NOT be filtered
     */
    private fun removeDuplicateVolunteers(volunteers: List<Volunteer>): List<Volunteer> {
        val scoped = filterForVisibleOrg(volunteers) { it.firebaseOrgId }
        if (scoped.size <= 1) return scoped
        // Group by NanoID first to handle same-ID duplicates
        val byNanoId = scoped.groupBy { "${it.firebaseOrgId}:${it.id}" }
        
        // For each NanoID group, keep only the oldest (lowest lastModified)
        val uniqueByNanoId = if (byNanoId.size == scoped.size) {
            scoped
        } else {
            byNanoId.values.map { group ->
                group.minByOrNull { it.lastModified } ?: group.first()
            }
        }
        
        // Now check for content duplicates (different NanoID but same info)
        // Content key = all identifying fields except NanoID and timestamps
        fun contentKey(v: Volunteer) = "${v.firebaseOrgId}_${v.name}_${v.lastNameAbbreviation}_${v.email}_${v.phoneNumber}_${v.dateOfBirth}_${v.gender}_${v.currentRank}_${v.isActive}_${v.nfcCardUid}_${v.profilePhotoUrl}"
        
        val byContent = uniqueByNanoId.groupBy { contentKey(it) }
        if (byContent.size == uniqueByNanoId.size) return uniqueByNanoId
        
        // For each content group, keep only the oldest (lowest lastModified)
        return byContent.values.map { group ->
            group.minByOrNull { it.lastModified } ?: group.first()
        }
    }
    
    /**
     * Remove duplicate jobs based on the following rules:
     * 1. If ID is the same → keep the OLDER one (lower lastModified)
     * 2. If ID is different BUT all info is exactly the same → keep the OLDER one
     * 3. Everything else should NOT be filtered
     */
    private fun removeDuplicateJobs(jobs: List<Job>): List<Job> {
        val scoped = filterForVisibleOrg(jobs) { it.firebaseOrgId }
        // Only remove true duplicates: same database row appearing more than
        // once (identical primary key). A volunteer can legitimately have
        // multiple shifts with the same type/venue/date, so content-based
        // dedup must NOT be used -- it would silently drop valid data.
        //
        // Fast path: when no duplicates exist (common case) return the
        // original list to avoid an unnecessary allocation.
        val seen = HashSet<Long>(scoped.size)
        var hasDuplicates = false
        for (job in scoped) {
            if (!seen.add(job.id)) { hasDuplicates = true; break }
        }
        return if (hasDuplicates) {
            seen.clear()
            scoped.filter { seen.add(it.id) }
        } else {
            scoped
        }
    }
    
    /**
     * Remove duplicate job types based on the following rules:
     * 1. If ID is the same → keep the OLDER one (lower lastModified)
     * 2. If ID is different BUT all info is exactly the same → keep the OLDER one
     * 3. Everything else should NOT be filtered
     */
    private fun removeDuplicateJobTypes(jobTypes: List<JobTypeConfig>): List<JobTypeConfig> {
        val scoped = filterForVisibleOrg(jobTypes) { it.firebaseOrgId }
        if (scoped.size <= 1) return scoped
        // Group by ID first to handle same-ID duplicates
        val byId = scoped.groupBy { it.id }
        
        // For each ID group, keep only the oldest (lowest lastModified)
        val uniqueById = if (byId.size == scoped.size) {
            scoped
        } else {
            byId.values.map { group ->
                group.minByOrNull { it.lastModified } ?: group.first()
            }
        }
        
        // Now check for content duplicates (different ID but same info)
        fun contentKey(j: JobTypeConfig) = "${j.firebaseOrgId}_${j.name}_${j.isActive}_${j.isShiftJob}_${j.isOrionJob}_${j.requiresShiftTime}_${j.description}"
        
        val byContent = uniqueById.groupBy { contentKey(it) }
        if (byContent.size == uniqueById.size) return uniqueById
        
        // For each content group, keep only the oldest (lowest lastModified)
        return byContent.values.map { group ->
            group.minByOrNull { it.lastModified } ?: group.first()
        }
    }

    /**
     * Scope to the visible Firebase org, then collapse same-name twins:
     * tagged vs leftover untagged rows, and pull+listener inserts of the same org+name.
     */
    private fun removeDuplicateVenues(venues: List<VenueEntity>): List<VenueEntity> {
        val scoped = filterForVisibleOrg(venues) { it.firebaseOrgId }
        return PersistIdentityDedupe.venues(scoped)
    }

    // Get volunteer benefits with time-based calculation
    @Suppress("unused")
    suspend fun getVolunteerBenefitStatus(volunteer: Volunteer): VolunteerBenefitStatus? {
        val offsetHours = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
        return repository.getVolunteerBenefitStatus(volunteer.id, offsetHours)
    }
    

    // Check if Google Sheets is configured
    private fun isGoogleSheetsConfigured(): Boolean {
        return platformContext?.let { ctx ->
            val settingsManager = SettingsManager(ctx)
            val isConfigured = settingsManager.isConfigured()
            val spreadsheetId = settingsManager.getSpreadsheetId()
            println("Google Sheets configuration check:")
            println("  - Spreadsheet ID: $spreadsheetId")
            println("  - Is configured: $isConfigured")
            isConfigured
        } ?: run {
            println("No context available for Google Sheets configuration check")
            false
        }
    }
    
    // Test sync status
    fun testSyncStatus() {
        viewModelScope.launch {
            try {
                if (isGoogleSheetsConfigured()) {
                    println("Google Sheets is configured")
                    _syncStatusMessage.value = "Google Sheets is configured and ready for sync"
                } else {
                    println("Google Sheets is not configured")
                    _syncStatusMessage.value = "Google Sheets is not configured. Please check your settings."
                }
                _showSyncStatusDialog.value = true
            } catch (e: Exception) {
                println("Error testing sync status: ${e.message}")
                _syncStatusMessage.value = "Error testing sync status: ${e.message}"
                _showSyncStatusDialog.value = true
            }
        }
    }
    
    /**
     * Dismiss sync status dialog
     */
    fun dismissSyncStatusDialog() {
        _showSyncStatusDialog.value = false
        _syncStatusMessage.value = null
    }
    
    // Update volunteer activity based on job assignments
    private fun updateVolunteerActivityFromJobs() {
        viewModelScope.launch {
            try {
                val volunteers = repository.getAllVolunteers().first()
                val jobs = repository.getAllJobs().first()
                
                println("Updating volunteer activity for ${volunteers.size} volunteers based on ${jobs.size} jobs")
                
                val updatedVolunteers = VolunteerActivityManager.updateVolunteerActivityFromJobs(volunteers, jobs)
                
                // OPTIMIZED: Create a map for O(1) lookup instead of O(n) find for each volunteer
                val volunteersById = volunteers.associateBy { it.id }
                
                // Update volunteers whose activity has changed
                var updatedCount = 0
                updatedVolunteers.forEach { updatedVolunteer ->
                    val originalVolunteer = volunteersById[updatedVolunteer.id]
                    if (originalVolunteer != null && 
                        (updatedVolunteer.lastShiftDate != originalVolunteer.lastShiftDate || 
                         updatedVolunteer.isActive != originalVolunteer.isActive)) {
                        repository.updateVolunteer(updatedVolunteer)
                        syncCoordinator?.afterVolunteerSaved(updatedVolunteer)
                        updatedCount++
                        println("Updated volunteer activity: ${updatedVolunteer.name} - last shift: ${updatedVolunteer.lastShiftDate}, active: ${updatedVolunteer.isActive}")
                    }
                }
                
                if (updatedCount > 0) {
                    println("Updated activity for $updatedCount volunteers")
                } else {
                    println("No volunteer activity changes needed")
                }
            } catch (e: Exception) {
                println("Failed to update volunteer activity from jobs: ${e.message}")
            }
        }
    }
    
    /**
     * Cleans up inactive volunteers based on customizable inactivity threshold.
     * 
     * For volunteers who have worked: uses days since last shift.
     * For volunteers who never worked: uses days since last profile modification.
     * 
     * Deletes volunteers and all their associated jobs/shifts, following the same
     * deletion mechanism as deleteVolunteer() and deleteJob() for Google Sheets sync.
     * 
     * @param yearsInactive Number of years of inactivity required for deletion (default: 4)
     */
    fun cleanupInactiveVolunteers(yearsInactive: Int = 4) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("cleaning up volunteers")) return@launch
                // Use StateFlow volunteers to match what the dialog preview shows
                // This ensures consistency between preview and actual cleanup
                val volunteers = _volunteers.value
                val jobs = repository.getAllJobs().first()
                val jobsByVolunteerId = VolunteerActivityManager.groupJobsByVolunteerId(jobs)
                
                println("DEBUG: Total volunteers from StateFlow: ${volunteers.size}")
                
                // Find volunteers that have been inactive for the specified number of years
                // Use the exact same calculation as the dialog preview
                val volunteersToCleanup = volunteers.filter { volunteer ->
                    val volunteerJobs = jobsByVolunteerId[volunteer.id]
                    val daysSinceLastActivity = VolunteerActivityManager.getDaysSinceLastActivity(
                        volunteer,
                        volunteerJobs,
                    )
                    val shouldDelete = daysSinceLastActivity != null && daysSinceLastActivity >= (yearsInactive * 365L)
                    
                    // Debug logging for each volunteer
                    if (daysSinceLastActivity != null) {
                        println("DEBUG: Volunteer ${volunteer.name} (ID: ${volunteer.id}): daysSinceLastActivity=$daysSinceLastActivity, threshold=${yearsInactive * 365L}, shouldDelete=$shouldDelete, lastShiftDate=${volunteer.lastShiftDate}, lastModified=${volunteer.lastModified}")
                    } else {
                        println("DEBUG: Volunteer ${volunteer.name} (ID: ${volunteer.id}): daysSinceLastActivity=null, lastShiftDate=${volunteer.lastShiftDate}, lastModified=${volunteer.lastModified}")
                    }
                    
                    shouldDelete
                }
                
                println("Found ${volunteersToCleanup.size} volunteers to cleanup (inactive for $yearsInactive+ years)")
                
                if (volunteersToCleanup.isEmpty()) {
                    _syncError.value = "No volunteers found that have been inactive for $yearsInactive+ years"
                    return@launch
                }
                
                var volunteersDeleted = 0
                var jobsDeleted = 0
                val failedVolunteers = mutableListOf<String>()
                val failedJobs = mutableListOf<String>()
                val offsetHours = platformContext?.let { SettingsManager(it).getDateChangeOffsetHours() } ?: 0
                
                // Process each volunteer: delete all their jobs first, then delete the volunteer.
                // Mirrors deleteVolunteer(deleteShifts = true) so Firebase and Sheets stay in sync.
                for (volunteer in volunteersToCleanup) {
                    try {
                        val volunteerJobs = jobsByVolunteerId[volunteer.id] ?: emptyList()
                        
                        for (job in volunteerJobs) {
                            try {
                                deletionTracker?.trackJobDeletion(
                                    job.id.toString(),
                                    job.sheetsId,
                                    businessKey = "${job.volunteerId}_${job.jobTypeName}_${job.date}_${job.venueName}_${job.shiftTime}",
                                )
                                repository.deleteJob(job)
                                jobsDeleted++
                                
                                syncCoordinator?.afterJobDeleted(job)
                                    ?: if (job.sheetsId != null) {
                                        try {
                                            googleSheetsService.deleteJobFromSheets(job.id.toString(), job.sheetsId)
                                        } catch (_: Exception) {
                                            twoWaySyncService?.backupJobsToSheets()
                                        }
                                    } else {
                                        twoWaySyncService?.backupJobsToSheets()
                                    }
                                
                                val reversals = accountCreditService.reconcileVolunteer(job.volunteerId, _jobTypeConfigs.value, offsetHours)
                                syncCreatedTransfers(reversals)
                                
                                println("Deleted job: ${job.jobTypeName} (ID: ${job.id}) for volunteer ${volunteer.name}")
                            } catch (e: Exception) {
                                val errorMsg = "Failed to delete job ${job.id} (${job.jobTypeName}) for volunteer ${volunteer.name}: ${e.message}"
                                println(errorMsg)
                                failedJobs.add(errorMsg)
                            }
                        }
                        
                        deleteStoredProfilePhoto(
                            path = volunteer.profilePhotoPath,
                            url = volunteer.profilePhotoUrl,
                            resolvedPath = volunteer.resolvedProfilePhotoPath(),
                        )
                        
                        deletionTracker?.trackVolunteerDeletion(volunteer.id, volunteer.sheetsId)
                        forgetPortalVolunteer(volunteer)
                        repository.deleteVolunteer(volunteer)
                        volunteersDeleted++
                        
                        syncCoordinator?.afterVolunteerDeleted(volunteer, deleteShifts = true)
                            ?: twoWaySyncService?.backupVolunteersToSheets()
                        
                        println("Successfully cleaned up inactive volunteer: ${volunteer.name} (ID: ${volunteer.id}) and ${volunteerJobs.size} associated job(s)")
                    } catch (e: Exception) {
                        val errorMsg = "Failed to cleanup volunteer ${volunteer.name} (ID: ${volunteer.id}): ${e.message}"
                        println(errorMsg)
                        failedVolunteers.add(errorMsg)
                    }
                }
                
                if (volunteersDeleted > 0 || jobsDeleted > 0) {
                    if (jobsDeleted > 0) {
                        delay(100)
                        refreshAccountBalancesFromDb()
                    }
                    
                    refreshAllData()
                    
                    // Recalculate volunteer guest list (same as deleteVolunteer)
                    recalcAndUploadVolunteerGuestList()
                    
                    // Build success message
                    val volunteerText = "$volunteersDeleted volunteer${if (volunteersDeleted != 1) "s" else ""}"
                    val jobText = if (jobsDeleted > 0) " and $jobsDeleted job${if (jobsDeleted != 1) "s" else ""}" else ""
                    val warningText = if (failedVolunteers.isNotEmpty() || failedJobs.isNotEmpty()) {
                        ". Some deletions failed - check logs for details."
                    } else {
                        ""
                    }
                    
                    _syncError.value = "Cleaned up $volunteerText$jobText (inactive for $yearsInactive+ years)$warningText"
                } else {
                    _syncError.value = "No volunteers or jobs were deleted. Check logs for errors."
                }
            } catch (e: Exception) {
                println("Failed to cleanup inactive volunteers: ${e.message}")
                e.printStackTrace()
                _syncError.value = "Failed to cleanup inactive volunteers: ${e.message}"
            }
        }
    }

    /**
     * NEW DIFFERENTIAL FULL SYNC: Download and apply only changed data
     * 
     * This method implements efficient UI updates by:
     * 1. Downloading new data from Google Sheets (TEMP_DB)
     * 2. Comparing with local data (MAIN_DB)
     * 3. Identifying only changes (new, modified, deleted)
     * 4. Applying targeted UI updates instead of full-page reload
     * 
     * This avoids the performance hit of reloading the entire UI when
     * only a small portion of data actually changed.
     */
    fun performDifferentialFullSync() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                _isSyncing.value = true
                _syncError.value = null
                try {
                    val result = withContext(Dispatchers.IO) {
                        syncCoordinator?.performManualSync()
                    }
                    withContext(Dispatchers.Main) { refreshAllData() }
                    refreshFirebaseSyncStatus()
                    if (result?.isError == true) {
                        val errorMsg = (result as SyncResult.Error).message
                        _syncError.value = errorMsg
                        showSyncErrorIfNotSuppressed(errorMsg)
                    }
                } catch (e: Exception) {
                    val errorMsg = "Firebase sync failed: ${e.message}"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                } finally {
                    _isSyncing.value = false
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            AppLogger.i("EventManagerViewModel", "Starting differential full sync")
            
            try {
                println("🔄 Starting differential full sync...")
                
                // Perform sync on IO dispatcher
                val result = withContext(Dispatchers.IO) {
                    syncManager?.performDifferentialSync()
                }
                
                if (result is DifferentialSyncResult.Success) {
                    val changes = result.changes
                    val summary = changes.summary()
                    AppLogger.i("EventManagerViewModel", "Differential sync changes: $summary")
                    println("📊 $summary")
                    
                    // CRITICAL: Apply UI updates on Main dispatcher
                    withContext(Dispatchers.Main) {
                        applyDifferentialUIUpdates(changes)
                        println("✅ UI updates applied on Main dispatcher")
                    }

                    checkForNewAnnouncements(_venues.value)
                    
                    // Always recalculate volunteer benefits to ensure they're present
                    // This handles: new volunteers, rank changes from jobs, initial sync, etc.
                    // Uses differential updates internally so it won't cause full refresh
                    recalcAndUploadVolunteerGuestList()

                    if (settingsManagerCached?.getBackendType() != BackendType.FIREBASE) {
                        refreshTemporaryGuestsFromSheets()
                    }
                    
                    // Update sync time
                    updateSyncTime()
                    
                    AppLogger.i("EventManagerViewModel", "Differential full sync completed successfully")
                    println("✅ Differential full sync completed successfully")
                } else {
                    val errorResult = result as? DifferentialSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Differential sync failed"
                    _syncError.value = errorMsg
                    AppLogger.e("EventManagerViewModel", "Differential sync failed: $errorMsg")
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Differential sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                AppLogger.e("EventManagerViewModel", "Differential sync exception", e)
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Differential sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * APPLY DIFFERENTIAL UI UPDATES
     * 
     * Instead of refreshing all UI state, this method applies only the necessary
     * updates based on what actually changed in the sync.
     * 
     * @param changes The DifferentialSyncResult containing new, modified, and deleted items
     */
    private suspend fun applyDifferentialUIUpdates(changes: DifferentialSyncService.DifferentialSyncResult) {
        try {
            val currentGuests = _guests.value.toMutableList()
            val currentVolunteers = _volunteers.value.toMutableList()
            val currentJobs = _jobs.value.toMutableList()
            val currentJobTypes = _jobTypeConfigs.value.toMutableList()
            val currentVenues = _venues.value.toMutableList()
            
            // Apply guest changes (excludes volunteer benefits - they're handled separately)
            if (changes.guests.hasChanges) {
                // Helper to get matching key for a guest (same as DifferentialSyncService)
                fun guestKey(g: Guest) = if (NanoIdGenerator.isValidNanoId(g.nanoId)) g.nanoId else "${g.name}_${g.email}_${g.phoneNumber}_${g.venueName}_${g.invitations}"
                
                // Remove deleted guests by matching key (not by id, since synced items may have id=0)
                changes.guests.deleted.forEach { deletedGuest ->
                    val deleteKey = guestKey(deletedGuest)
                    currentGuests.removeAll { guestKey(it) == deleteKey }
                }
                
                // Add new guests
                currentGuests.addAll(changes.guests.new)
                
                // Update modified guests by matching key
                changes.guests.modified.forEach { modifiedGuest ->
                    val modifyKey = guestKey(modifiedGuest)
                    val index = currentGuests.indexOfFirst { guestKey(it) == modifyKey }
                    if (index >= 0) {
                        // Preserve the local ID when updating
                        currentGuests[index] = modifiedGuest.copy(id = currentGuests[index].id)
                    }
                }
                
                _guests.value = removeDuplicateGuests(currentGuests)
                println("✅ Applied ${changes.guests.totalChanges} guest changes to UI")
            }
            
            // Apply volunteer changes
            if (changes.volunteers.hasChanges) {
                // Helper to get matching key (same as DifferentialSyncService)
                fun volunteerKey(v: Volunteer) = v.id
                
                // Remove deleted volunteers by matching key
                changes.volunteers.deleted.forEach { deletedVolunteer ->
                    val deleteKey = volunteerKey(deletedVolunteer)
                    currentVolunteers.removeAll { volunteerKey(it) == deleteKey }
                }
                
                // Add new volunteers
                currentVolunteers.addAll(changes.volunteers.new)
                
                // Update modified volunteers by matching key
                // Google Sheets is source of truth for NanoIDs - use the ID from sheets
                changes.volunteers.modified.forEach { modifiedVolunteer ->
                    val modifyKey = volunteerKey(modifiedVolunteer)
                    val index = currentVolunteers.indexOfFirst { volunteerKey(it) == modifyKey }
                    if (index >= 0) {
                        // Use the NanoID from Google Sheets (modifiedVolunteer.id)
                        currentVolunteers[index] = modifiedVolunteer
                    }
                }
                
                _volunteers.value = removeDuplicateVolunteers(currentVolunteers)
                println("✅ Applied ${changes.volunteers.totalChanges} volunteer changes to UI")
            }
            
            // Apply job changes
            if (changes.jobs.hasChanges) {
                // Helper to get matching key (same as DifferentialSyncService)
                fun jobKey(j: Job) = "${j.volunteerId}_${j.jobTypeName}_${j.date}_${j.venueName}_${j.shiftTime}"
                
                // Remove deleted jobs by matching key
                changes.jobs.deleted.forEach { deletedJob ->
                    val deleteKey = jobKey(deletedJob)
                    currentJobs.removeAll { jobKey(it) == deleteKey }
                }
                
                // Add new jobs
                currentJobs.addAll(changes.jobs.new)
                
                // Update modified jobs by matching key
                changes.jobs.modified.forEach { modifiedJob ->
                    val modifyKey = jobKey(modifiedJob)
                    val index = currentJobs.indexOfFirst { jobKey(it) == modifyKey }
                    if (index >= 0) {
                        currentJobs[index] = modifiedJob.copy(id = currentJobs[index].id)
                    }
                }
                
                _jobs.value = removeDuplicateJobs(currentJobs)
                println("✅ Applied ${changes.jobs.totalChanges} job changes to UI")
            }
            
            // Apply job type config changes
            if (changes.jobTypeConfigs.hasChanges) {
                // Helper to get matching key (same as DifferentialSyncService)
                fun jobTypeKey(c: JobTypeConfig) = "${c.firebaseOrgId}\u0000${c.name}"
                
                // Remove deleted job type configs by matching key
                changes.jobTypeConfigs.deleted.forEach { deletedConfig ->
                    val deleteKey = jobTypeKey(deletedConfig)
                    currentJobTypes.removeAll { jobTypeKey(it) == deleteKey }
                }
                
                // Add new job type configs
                currentJobTypes.addAll(changes.jobTypeConfigs.new)
                
                // Update modified job type configs by matching key
                changes.jobTypeConfigs.modified.forEach { modifiedConfig ->
                    val modifyKey = jobTypeKey(modifiedConfig)
                    val index = currentJobTypes.indexOfFirst { jobTypeKey(it) == modifyKey }
                    if (index >= 0) {
                        currentJobTypes[index] = modifiedConfig.copy(id = currentJobTypes[index].id)
                    }
                }
                
                _jobTypeConfigs.value = removeDuplicateJobTypes(currentJobTypes)
                println("✅ Applied ${changes.jobTypeConfigs.totalChanges} job type changes to UI")
            }
            
            // Apply venue changes
            if (changes.venues.hasChanges) {
                // Helper to get matching key (same as DifferentialSyncService)
                fun venueKey(v: VenueEntity) = "${v.firebaseOrgId}\u0000${v.name}"
                
                // Remove deleted venues by matching key
                changes.venues.deleted.forEach { deletedVenue ->
                    val deleteKey = venueKey(deletedVenue)
                    currentVenues.removeAll { venueKey(it) == deleteKey }
                }
                
                // Add new venues
                currentVenues.addAll(changes.venues.new)
                
                // Update modified venues by matching key
                changes.venues.modified.forEach { modifiedVenue ->
                    val modifyKey = venueKey(modifiedVenue)
                    val index = currentVenues.indexOfFirst { venueKey(it) == modifyKey }
                    if (index >= 0) {
                        currentVenues[index] = modifiedVenue.copy(id = currentVenues[index].id)
                    }
                }
                
                _venues.value = removeDuplicateVenues(currentVenues)
                println("✅ Applied ${changes.venues.totalChanges} venue changes to UI")
            }
            
            println("✅ All differential UI updates applied successfully")
            
        } catch (e: Exception) {
            println("❌ Failed to apply differential UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if differential update fails
            refreshAllData()
        }
    }
    
    /**
     * NEW TARGETED VOLUNTEER SYNC: Download and update only changed volunteers
     * This replaces full UI refresh with targeted updates for the volunteer page
     * 
     * Instead of:
     * - Clearing all volunteers
     * - Reloading everything
     * - Causing full page refresh
     * 
     * We:
     * - Download volunteers from Google Sheets (TEMP_DB)
     * - Compare with local data (MAIN_DB)
     * - Only update changed items (new, modified, deleted)
     * - Apply targeted UI updates
     */
    fun syncVolunteersWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("🔄 Starting TARGETED volunteer sync with UI updates...")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Perform differential sync that returns what changed
                val result = syncManager?.performVolunteerDifferentialSync()
                
                if (result is VolunteerSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Volunteer changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    
                    // Apply targeted UI updates instead of full refresh
                    applyVolunteerUIUpdates(changes)
                    
                    // If volunteers changed, recalc volunteer benefits
                    if (changes.hasChanges) {
                        recalcAndUpdateVolunteerBenefits()
                    }
                    
                    // Update sync time
                    updateSyncTime()
                    
                    println("✅ Targeted volunteer sync completed successfully")
                } else {
                    val errorResult = result as? VolunteerSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted volunteer sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted volunteer sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted volunteer sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * APPLY TARGETED VOLUNTEER UI UPDATES
     * 
     * Updates only the volunteers that actually changed:
     * - Remove deleted volunteers from the list
     * - Add new volunteers to the list
     * - Replace modified volunteers with their new versions
     * 
     * This avoids the performance hit of reloading the entire volunteer list
     */
    private suspend fun applyVolunteerUIUpdates(changes: DifferentialSyncService.SyncChanges<Volunteer>) {
        try {
            val currentVolunteers = _volunteers.value.toMutableList()
            
            // Helper to get matching key (same as DifferentialSyncService)
            fun volunteerKey(v: Volunteer) = v.id
            
            // Remove deleted volunteers by matching key
            changes.deleted.forEach { deletedVolunteer ->
                val deleteKey = volunteerKey(deletedVolunteer)
                currentVolunteers.removeAll { volunteerKey(it) == deleteKey }
                println("🗑️ Removed deleted volunteer: ${deletedVolunteer.name}")
            }
            
            // Add new volunteers
            changes.new.forEach { newVolunteer ->
                currentVolunteers.add(newVolunteer)
                println("➕ Added new volunteer: ${newVolunteer.name}")
            }
            
            // Update modified volunteers by matching key
            // Google Sheets is source of truth for NanoIDs - use the ID from sheets
            changes.modified.forEach { modifiedVolunteer ->
                val modifyKey = volunteerKey(modifiedVolunteer)
                val index = currentVolunteers.indexOfFirst { volunteerKey(it) == modifyKey }
                if (index >= 0) {
                    // Use the NanoID from Google Sheets (modifiedVolunteer.id)
                    currentVolunteers[index] = modifiedVolunteer
                    println("✏️ Updated volunteer: ${modifiedVolunteer.name}")
                }
            }
            
            // Update UI state with deduplicated list
            _volunteers.value = removeDuplicateVolunteers(currentVolunteers)
            
            println("✅ Applied ${changes.totalChanges} targeted volunteer UI updates")
            
            // Update volunteer activity based on jobs
            updateVolunteerActivityFromCurrentJobs()
            
        } catch (e: Exception) {
            println("❌ Failed to apply targeted volunteer UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if targeted update fails
            refreshVolunteerData()
        }
    }
    
    /**
     * NEW TARGETED GUEST SYNC: Download and update only changed guests
     * This replaces full UI refresh with targeted updates for the guest page
     */
    fun syncGuestsWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("🔄 Starting TARGETED guest sync with UI updates...")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Perform differential sync that returns what changed
                val result = syncManager?.performGuestDifferentialSync()
                
                if (result is GuestSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Guest changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    
                    // Apply targeted UI updates instead of full refresh
                    applyGuestUIUpdates(changes)
                    
                    // Update sync time
                    updateSyncTime()
                    
                    println("✅ Targeted guest sync completed successfully")
                } else {
                    val errorResult = result as? GuestSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted guest sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted guest sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted guest sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * APPLY TARGETED GUEST UI UPDATES
     * Updates only the guests that actually changed
     */
    private suspend fun applyGuestUIUpdates(changes: DifferentialSyncService.SyncChanges<Guest>) {
        try {
            val currentGuests = _guests.value.toMutableList()
            
            // Helper to get matching key (same as DifferentialSyncService)
            fun guestKey(g: Guest) = if (NanoIdGenerator.isValidNanoId(g.nanoId)) g.nanoId else "${g.name}_${g.email}_${g.phoneNumber}_${g.venueName}_${g.invitations}"
            
            // Remove deleted guests by matching key
            changes.deleted.forEach { deletedGuest ->
                val deleteKey = guestKey(deletedGuest)
                currentGuests.removeAll { guestKey(it) == deleteKey }
                println("🗑️ Removed deleted guest: ${deletedGuest.name}")
            }
            
            // Add new guests
            changes.new.forEach { newGuest ->
                currentGuests.add(newGuest)
                println("➕ Added new guest: ${newGuest.name}")
            }
            
            // Update modified guests by matching key
            changes.modified.forEach { modifiedGuest ->
                val modifyKey = guestKey(modifiedGuest)
                val index = currentGuests.indexOfFirst { guestKey(it) == modifyKey }
                if (index >= 0) {
                    currentGuests[index] = modifiedGuest.copy(id = currentGuests[index].id)
                    println("✏️ Updated guest: ${modifiedGuest.name}")
                }
            }
            
            // Update UI state with deduplicated list
            _guests.value = removeDuplicateGuests(currentGuests)
            
            println("✅ Applied ${changes.totalChanges} targeted guest UI updates")
            
            // Now handle volunteer benefit guests with targeted updates (not full refresh)
            applyVolunteerBenefitUIUpdates()
            
        } catch (e: Exception) {
            println("❌ Failed to apply targeted guest UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if targeted update fails
            refreshGuestData()
        }
    }
    
    /**
     * APPLY TARGETED VOLUNTEER BENEFIT UI UPDATES
     * Instead of full refresh, only updates the volunteer benefit entries that changed
     * Uses differential comparison to identify new, modified, and deleted benefit entries
     */
    private suspend fun applyVolunteerBenefitUIUpdates() {
        try {
            println("🔄 Applying targeted volunteer benefit guest updates...")
            
            // Get current guest list
            val currentGuests = _guests.value.toMutableList()
            val existingBenefitGuests = currentGuests.filter { it.isVolunteerBenefit }
            val newBenefitGuests = computeVolunteerGuestEntries()
            val diff = VolunteerBenefitGuestMerge.diff(
                existingBenefitGuests,
                newBenefitGuests,
                resolveActiveFirebaseOrgIdForWrites(),
            )

            println("📋 Volunteer benefits - Current: ${existingBenefitGuests.size}, New: ${newBenefitGuests.size}")

            diff.toDelete.forEach { deletedGuest ->
                if (deletedGuest.id > 0L) {
                    runCatching { repository.deleteGuest(deletedGuest) }
                }
                currentGuests.removeAll { guest ->
                    VolunteerBenefitGuestMerge.isSameBenefitRow(guest, deletedGuest)
                }
                println("🗑️ Removed deleted volunteer benefit: ${deletedGuest.name}")
            }

            currentGuests.addAll(diff.toInsert)
            diff.toInsert.forEach { newGuest ->
                println("➕ Added new volunteer benefit: ${newGuest.name}")
            }

            diff.toUpdate.forEach { modifiedGuest ->
                val index = currentGuests.indexOfFirst { existing ->
                    existing.isVolunteerBenefit &&
                        VolunteerBenefitGuestMerge.benefitIdentityKey(existing) ==
                        VolunteerBenefitGuestMerge.benefitIdentityKey(modifiedGuest)
                }
                if (index >= 0) {
                    currentGuests[index] = modifiedGuest
                    println("✏️ Updated volunteer benefit: ${modifiedGuest.name}")
                } else {
                    currentGuests.add(modifiedGuest)
                }
            }

            _guests.value = removeDuplicateGuests(currentGuests)

            val totalChanges = diff.toDelete.size + diff.toInsert.size + diff.toUpdate.size
            println("✅ Applied $totalChanges targeted volunteer benefit guest updates (${diff.toDelete.size} deleted, ${diff.toInsert.size} new, ${diff.toUpdate.size} modified)")
            
        } catch (e: Exception) {
            println("❌ Failed to apply volunteer benefit updates: ${e.message}")
            e.printStackTrace()
        }
    }
    
    /**
     * NEW TARGETED JOB SYNC: Download and update only changed jobs
     * This replaces full UI refresh with targeted updates for the shifts/jobs page
     */
    fun syncJobsWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("🔄 Starting TARGETED job sync with UI updates...")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Perform differential sync that returns what changed
                val result = syncManager?.performJobDifferentialSync()
                
                if (result is JobSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Job changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    
                    // Apply targeted UI updates instead of full refresh
                    applyJobUIUpdates(changes)
                    
                    // Update volunteer activity and benefits if jobs changed
                    if (changes.hasChanges) {
                        updateVolunteerActivityFromJobs()
                        recalcAndUpdateVolunteerBenefits()
                        evaluatePendingShiftCreditsIfNeeded()
                    }
                    
                    // Update sync time
                    updateSyncTime()
                    
                    println("✅ Targeted job sync completed successfully")
                } else {
                    val errorResult = result as? JobSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted job sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted job sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted job sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * APPLY TARGETED JOB UI UPDATES
     * Updates only the jobs that actually changed
     */
    private suspend fun applyJobUIUpdates(changes: DifferentialSyncService.SyncChanges<Job>) {
        try {
            val currentJobs = _jobs.value.toMutableList()
            
            // Helper to get matching key (same as DifferentialSyncService)
            fun jobKey(j: Job) = "${j.volunteerId}_${j.jobTypeName}_${j.date}_${j.venueName}_${j.shiftTime}"
            
            // Remove deleted jobs by matching key
            changes.deleted.forEach { deletedJob ->
                val deleteKey = jobKey(deletedJob)
                currentJobs.removeAll { jobKey(it) == deleteKey }
                println("🗑️ Removed deleted job: ${deletedJob.jobTypeName}")
            }
            
            // Add new jobs
            changes.new.forEach { newJob ->
                currentJobs.add(newJob)
                println("➕ Added new job: ${newJob.jobTypeName}")
            }
            
            // Update modified jobs by matching key
            changes.modified.forEach { modifiedJob ->
                val modifyKey = jobKey(modifiedJob)
                val index = currentJobs.indexOfFirst { jobKey(it) == modifyKey }
                if (index >= 0) {
                    currentJobs[index] = modifiedJob.copy(id = currentJobs[index].id)
                    println("✏️ Updated job: ${modifiedJob.jobTypeName}")
                }
            }
            
            // Update UI state with deduplicated list
            _jobs.value = removeDuplicateJobs(currentJobs)
            
            println("✅ Applied ${changes.totalChanges} targeted job UI updates")
            
        } catch (e: Exception) {
            println("❌ Failed to apply targeted job UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if targeted update fails
            refreshJobData()
        }
    }

    /**
     * NEW TARGETED JOB TYPE SYNC: Download and update only changed job types
     * This replaces full UI refresh with targeted updates for the job types settings page
     */
    fun syncJobTypesWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("🔄 Starting TARGETED job type sync with UI updates...")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Perform differential sync that returns what changed
                val result = syncManager?.performJobTypeDifferentialSync()
                
                if (result is JobTypeSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Job type changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    
                    // Apply targeted UI updates instead of full refresh
                    applyJobTypeUIUpdates(changes)
                    
                    // Update sync time
                    updateSyncTime()
                    
                    println("✅ Targeted job type sync completed successfully")
                } else {
                    val errorResult = result as? JobTypeSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted job type sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted job type sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted job type sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }
    
    /**
     * APPLY TARGETED JOB TYPE UI UPDATES
     * Updates only the job types that actually changed
     */
    private suspend fun applyJobTypeUIUpdates(changes: DifferentialSyncService.SyncChanges<JobTypeConfig>) {
        try {
            val currentJobTypes = _jobTypeConfigs.value.toMutableList()
            
            // Helper to get matching key (same as DifferentialSyncService)
            fun jobTypeKey(c: JobTypeConfig) = c.name
            
            // Remove deleted job types by matching key
            changes.deleted.forEach { deletedJobType ->
                val deleteKey = jobTypeKey(deletedJobType)
                currentJobTypes.removeAll { jobTypeKey(it) == deleteKey }
                println("🗑️ Removed deleted job type: ${deletedJobType.name}")
            }
            
            // Add new job types
            changes.new.forEach { newJobType ->
                currentJobTypes.add(newJobType)
                println("➕ Added new job type: ${newJobType.name}")
            }
            
            // Update modified job types by matching key
            changes.modified.forEach { modifiedJobType ->
                val modifyKey = jobTypeKey(modifiedJobType)
                val index = currentJobTypes.indexOfFirst { jobTypeKey(it) == modifyKey }
                if (index >= 0) {
                    currentJobTypes[index] = modifiedJobType.copy(id = currentJobTypes[index].id)
                    println("✏️ Updated job type: ${modifiedJobType.name}")
                }
            }
            
            // Update UI state with deduplicated list
            _jobTypeConfigs.value = removeDuplicateJobTypes(currentJobTypes)
            
            println("✅ Applied ${changes.totalChanges} targeted job type UI updates")
            
        } catch (e: Exception) {
            println("❌ Failed to apply targeted job type UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if targeted update fails
            refreshJobTypeData()
        }
    }

    /**
     * NEW TARGETED VENUE SYNC: Download and update only changed venues
     * This replaces full UI refresh with targeted updates for the venues settings page
     */
    fun syncVenuesWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                if (!skipAutomaticFirebasePull()) {
                    syncCoordinator?.performManualSync()
                }
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null
            
            try {
                println("🔄 Starting TARGETED venue sync with UI updates...")
                
                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }
                
                googleSheetsService.initializeSheetsService()
                
                // Perform differential sync that returns what changed
                val result = syncManager?.performVenueDifferentialSync()
                
                if (result is VenueSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Venue changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    
                    // Apply targeted UI updates instead of full refresh
                    withContext(Dispatchers.Main) {
                        applyVenueUIUpdates(changes)
                        reconcilePeopleCounterAfterVenuesChangedInternal()
                        checkForNewAnnouncements(_venues.value)
                    }
                    
                    // Update sync time
                    updateSyncTime()
                    
                    println("✅ Targeted venue sync completed successfully")
                } else {
                    val errorResult = result as? VenueSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted venue sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted venue sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted venue sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun applyManualAccountAdjustment(
        holderType: AccountHolderType,
        holderId: String,
        holderName: String,
        amount: Double,
        note: String
    ) {
        viewModelScope.launch {
            try {
                if (rejectIfCrudSoftLocked("adjusting accounts")) return@launch
                val transfer = accountCreditService.applyManualAdjustment(
                    holderType, holderId, holderName, amount, note,
                    firebaseOrgId = resolveHolderOrgId(holderType, holderId),
                )
                if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                    when (val ledger = syncCoordinator?.commitTransfer(transfer)) {
                        is FirebaseLedgerResult.Rejected -> {
                            _syncError.value = ledger.reason
                        }
                        else -> Unit
                    }
                } else {
                    syncCoordinator?.afterTransfersChanged() ?: twoWaySyncService?.backupTransfersToSheets()
                }
                refreshAccountBalancesFromDb()
            } catch (e: Exception) {
                _syncError.value = "Failed to adjust account: ${e.message}"
            }
        }
    }

    suspend fun completePosSale(
        holderType: AccountHolderType,
        holderId: String,
        holderName: String,
        cart: List<PosCartLine>,
        barDiscountPercent: Int = 0,
        posVenueName: String = PosVenueScope.GLOBAL,
        customerOrgId: String = "",
    ): PosSaleResult {
        if (isCrudSoftLocked()) {
            return PosSaleResult(
                success = false,
                totalAmount = 0.0,
                creditPaid = 0.0,
                cashOrCardDue = 0.0,
                remainingBalance = 0.0,
                message = "Institution backend migration pending — open Admin to reconnect.",
            )
        }
        val settings = settingsManagerCached
        val buffer = settings?.getPurchaseCreditBuffer() ?: 0.0

        // Firebase: transactional ledger path
        if (settings?.getBackendType() == BackendType.FIREBASE) {
            val draft = accountCreditService.completePosSale(
                holderType, holderId, holderName, cart, barDiscountPercent, posVenueName, buffer,
                customerOrgId, writeAsPending = true,
            )
            draft.transfer?.let { transfer ->
                when (val ledger = syncCoordinator?.commitTransfer(transfer, customerOrgId)) {
                    is FirebaseLedgerResult.Rejected -> {
                        _syncError.value = ledger.reason
                        refreshAccountBalancesFromDb()
                        return draft.copy(success = false, message = ledger.reason)
                    }
                    is FirebaseLedgerResult.Pending -> {
                        // Timeout/offline: keep PENDING with the same sourceReference so a retry
                        // cannot insert a second POS sale. Treat as success for the till.
                    }
                    else -> Unit
                }
            }
            refreshAccountBalancesFromDb()
            return draft
        }

        val result = accountCreditService.completePosSale(
            holderType, holderId, holderName, cart, barDiscountPercent, posVenueName, buffer
        )
        refreshAccountBalancesFromDb()
        viewModelScope.launch {
            try {
                syncCoordinator?.afterTransfersChanged()
                    ?: twoWaySyncService?.backupTransfersToSheets()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Transfer backup after POS sale failed: ${e.message}")
            }
        }
        return result
    }

    fun submitPosSale(
        holderType: AccountHolderType,
        holderId: String,
        holderName: String,
        cart: List<PosCartLine>,
        barDiscountPercent: Int = 0,
        posVenueName: String = PosVenueScope.GLOBAL,
        customerOrgId: String = "",
    ) {
        if (!posSaleMutex.tryLock()) return
        _posSaleInFlight.value = true
        viewModelScope.launch {
            try {
                _posSaleUiResult.value = completePosSale(
                    holderType = holderType,
                    holderId = holderId,
                    holderName = holderName,
                    cart = cart,
                    barDiscountPercent = barDiscountPercent,
                    posVenueName = posVenueName,
                    customerOrgId = customerOrgId,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _posSaleUiResult.value = PosSaleResult(
                    success = false,
                    totalAmount = 0.0,
                    creditPaid = 0.0,
                    cashOrCardDue = 0.0,
                    remainingBalance = 0.0,
                    message = e.message ?: "Sale failed",
                )
            } finally {
                _posSaleInFlight.value = false
                posSaleMutex.unlock()
            }
        }
    }

    fun consumePosSaleUiResult() {
        _posSaleUiResult.value = null
    }

    fun endPosSession() {
        posSessionBootstrapDone = false
    }

    fun bootstrapPosSession() {
        if (posSessionBootstrapDone) return
        posSessionBootstrapDone = true
        viewModelScope.launch {
            syncCoordinator?.bootstrapPosSessionSync() ?: run {
                syncSalesSheetItemsWithTargetedUpdates()
                syncTransfersWithTargetedUpdates()
            }
        }
    }

    fun syncTransfersWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                syncCoordinator?.bootstrapPosSessionSync()
                return@launch
            }
            _isSyncing.value = true
            try {
                if (!isGoogleSheetsConfigured()) return@launch
                googleSheetsService.initializeSheetsService()
                val result = syncManager?.performTransferDifferentialSync()
                if (result is TransferSyncResult.Success) {
                    applyTransferUIUpdates(result.changes)
                    updateSyncTime()
                }
            } catch (e: Exception) {
                println("Transfer sync error: ${e.message}")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun applyTransferUIUpdates(changes: DifferentialSyncService.SyncChanges<AccountTransfer>) {
        val current = _accountTransfers.value.toMutableList()
        changes.deleted.forEach { deleted ->
            current.removeAll { it.transferId == deleted.transferId }
        }
        changes.modified.forEach { modified ->
            val idx = current.indexOfFirst { it.transferId == modified.transferId }
            if (idx >= 0) current[idx] = modified else current.add(modified)
        }
        changes.new.forEach { newTransfer ->
            if (current.none { it.transferId == newTransfer.transferId }) {
                current.add(0, newTransfer)
            }
        }
        _accountTransfers.value = current.sortedByDescending { it.createdAt }
        _accountBalances.value = AccountBalanceService.computeAllBalances(_accountTransfers.value)
    }

    fun syncSalesSheetItemsWithTargetedUpdates() {
        viewModelScope.launch {
            if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                syncCoordinator?.bootstrapPosSessionSync()
                return@launch
            }
            _isSyncing.value = true
            _syncError.value = null

            try {
                println("🔄 Starting TARGETED sales sheet item sync with UI updates...")

                if (!isGoogleSheetsConfigured()) {
                    val errorMsg = "Google Sheets not configured. Please check your service account key and spreadsheet settings."
                    println(errorMsg)
                    _syncError.value = errorMsg
                    return@launch
                }

                googleSheetsService.initializeSheetsService()

                val result = syncManager?.performSalesSheetItemDifferentialSync()
                if (result is SalesSheetItemSyncResult.Success) {
                    val changes = result.changes
                    println("📋 Sales sheet item changes: ${changes.new.size} new, ${changes.modified.size} modified, ${changes.deleted.size} deleted")
                    applySalesSheetItemUIUpdates(changes)
                    updateSyncTime()
                    println("✅ Targeted sales sheet item sync completed successfully")
                } else {
                    val errorResult = result as? SalesSheetItemSyncResult.Error
                    val errorMsg = errorResult?.message ?: "Targeted sales sheet item sync failed"
                    _syncError.value = errorMsg
                    showSyncErrorIfNotSuppressed(errorMsg)
                }
            } catch (e: Exception) {
                val errorMsg = when {
                    e.message?.contains("429") == true || e.message?.contains("Rate limit") == true -> "Rate limit exceeded. Please try again later."
                    else -> "Targeted sales sheet item sync failed: ${e.message}"
                }
                _syncError.value = errorMsg
                showSyncErrorIfNotSuppressed(errorMsg)
                println("❌ Targeted sales sheet item sync error: $errorMsg")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun applySalesSheetItemUIUpdates(changes: DifferentialSyncService.SyncChanges<SalesSheetItem>) {
        try {
            val currentItems = _salesSheetItems.value.toMutableList()
            fun key(item: SalesSheetItem) = "${item.firebaseOrgId}\u0000${item.name}"

            changes.deleted.forEach { deleted ->
                currentItems.removeAll { key(it) == key(deleted) }
            }

            changes.new.forEach { added ->
                currentItems.add(added)
            }

            changes.modified.forEach { modified ->
                val index = currentItems.indexOfFirst { key(it) == key(modified) }
                if (index >= 0) {
                    currentItems[index] = modified.copy(id = currentItems[index].id)
                }
            }

            _salesSheetItems.value = filterForVisibleOrg(currentItems) { it.firebaseOrgId }.sortedBy { it.name }
            println("✅ Applied ${changes.totalChanges} targeted sales sheet item UI updates")
        } catch (e: Exception) {
            println("❌ Failed to apply targeted sales sheet item UI updates: ${e.message}")
            e.printStackTrace()
            refreshSalesSheetItemData()
        }
    }
    
    /**
     * APPLY TARGETED VENUE UI UPDATES
     * Updates only the venues that actually changed
     */
    private suspend fun applyVenueUIUpdates(changes: DifferentialSyncService.SyncChanges<VenueEntity>) {
        try {
            val currentVenues = _venues.value.toMutableList()

            // Helper to get matching key (same as DifferentialSyncService)
            fun venueKey(v: VenueEntity) = "${v.firebaseOrgId}\u0000${v.name}"

            // Remove deleted venues by matching key
            changes.deleted.forEach { deletedVenue ->
                val deleteKey = venueKey(deletedVenue)
                currentVenues.removeAll { venueKey(it) == deleteKey }
                println("🗑️ Removed deleted venue: ${deletedVenue.name}")
            }

            // Add new venues
            changes.new.forEach { newVenue ->
                currentVenues.add(newVenue)
                println("➕ Added new venue: ${newVenue.name}")
            }

            // Update modified venues by matching key
            changes.modified.forEach { modifiedVenue ->
                val modifyKey = venueKey(modifiedVenue)
                val index = currentVenues.indexOfFirst { venueKey(it) == modifyKey }
                if (index >= 0) {
                    currentVenues[index] = modifiedVenue.copy(id = currentVenues[index].id)
                    println("✏️ Updated venue: ${modifiedVenue.name}")
                }
            }

            withContext(Dispatchers.Main) {
                _venues.value = removeDuplicateVenues(currentVenues)
            }

            println("✅ Applied ${changes.totalChanges} targeted venue UI updates")

        } catch (e: Exception) {
            println("❌ Failed to apply targeted venue UI updates: ${e.message}")
            e.printStackTrace()
            // Fallback to full refresh if targeted update fails
            refreshVenueData()
        }
    }

    /**
     * RECALCULATE AND UPDATE VOLUNTEER BENEFITS WITH DIFFERENTIAL SYNC
     * Uses TEMP_DB vs MAIN_DB comparison instead of full refresh
     */
    suspend fun recalcAndUpdateVolunteerBenefits() {
        try {
            println("🔄 Recalculating volunteer benefits with differential updates...")
            
            // STEP 1: Calculate new volunteer benefits (TEMP_DB)
            val newBenefitGuests = computeVolunteerGuestEntries()
            println("📥 Calculated ${newBenefitGuests.size} volunteer benefit entries")

            val existingBenefits = repository.getVolunteerBenefitGuests()
            println("📊 Current MAIN_DB: ${existingBenefits.size} volunteer benefit entries")

            val orgId = resolveActiveFirebaseOrgIdForWrites()
            val diff = VolunteerBenefitGuestMerge.diff(existingBenefits, newBenefitGuests, orgId)
            val deletedBenefits = diff.toDelete
            val addedToSave = diff.toInsert
            val modifiedToSave = diff.toUpdate
            
            println("📋 Changes: ${addedToSave.size} new, ${modifiedToSave.size} modified, ${deletedBenefits.size} deleted")
            
            // STEP 4: Apply changes to MAIN_DB (don't clear everything)
            if (deletedBenefits.isNotEmpty() || addedToSave.isNotEmpty() || modifiedToSave.isNotEmpty()) {
                deletedBenefits.forEach { repository.deleteGuest(it) }
                addedToSave.forEach { repository.insertGuest(it) }
                modifiedToSave.forEach { repository.updateGuest(it) }
                if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                    deletedBenefits.forEach { guest ->
                        runCatching { syncCoordinator?.afterGuestDeleted(guest) }
                    }
                    (addedToSave + modifiedToSave).forEach { guest ->
                        runCatching { syncCoordinator?.afterGuestSaved(guest) }
                    }
                }
                
                println("✅ Applied ${deletedBenefits.size + addedToSave.size + modifiedToSave.size} changes to MAIN_DB")
            } else {
                println("ℹ️ No volunteer benefit changes detected - MAIN_DB already in sync")
            }
            
            // STEP 5: Update UI with differential changes
            val currentGuests = _guests.value.toMutableList()
            
            deletedBenefits.forEach { deleted ->
                currentGuests.removeAll { VolunteerBenefitGuestMerge.isSameBenefitRow(it, deleted) }
            }
            
            currentGuests.addAll(addedToSave)
            
            modifiedToSave.forEach { modified ->
                val index = currentGuests.indexOfFirst { 
                    it.volunteerId == modified.volunteerId && 
                    it.isVolunteerBenefit && 
                    it.name == modified.name 
                }
                if (index >= 0) {
                    currentGuests[index] = modified
                }
            }
            
            _guests.value = removeDuplicateGuests(currentGuests)
            
            // STEP 6: Upload to Google Sheets only if there were changes
            if (isGoogleSheetsConfigured() && (deletedBenefits.isNotEmpty() || addedToSave.isNotEmpty() || modifiedToSave.isNotEmpty())) {
                try {
                    println("📤 Uploading changed volunteer benefits to Google Sheets...")
                    googleSheetsService.initializeSheetsService()
                    googleSheetsService.syncVolunteerGuestListToSheets(newBenefitGuests, _venues.value)
                    println("✅ Uploaded volunteer benefits to Google Sheets")
                } catch (e: Exception) {
                    println("⚠️ Failed to upload benefits to sheets: ${e.message}")
                }
            }
            
            println("✅ Volunteer benefits update completed (${deletedBenefits.size + addedToSave.size + modifiedToSave.size} changes)")
            
        } catch (e: Exception) {
            println("❌ Failed to recalc volunteer benefits: ${e.message}")
            e.printStackTrace()
        }
    }

    fun clearPeopleCounterUiHint() {
        _peopleCounterUiHint.value = null
    }

    private fun patchPeopleCounterWriter(
        venue: VenueEntity,
        writerDeviceId: String,
        lastModified: Long,
        backendFirebase: Boolean,
    ): VenueEntity {
        val writerEmail = if (backendFirebase && writerDeviceId.isNotBlank()) {
            com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserEmail().orEmpty().trim()
        } else {
            ""
        }
        return venue.copy(
            peopleCounterWriterDeviceId = writerDeviceId,
            peopleCounterWriterAccountEmail = writerEmail,
            peopleCounterLastModified = lastModified,
        )
    }

    fun refreshVenuesForPeopleCounterQuietly() {
        viewModelScope.launch {
            try {
                if (settingsManagerCached?.getBackendType() == BackendType.FIREBASE) {
                    syncCoordinator?.performStartupSync()
                    withContext(Dispatchers.Main) { reconcilePeopleCounterAfterVenuesChangedInternal() }
                } else {
                    pullVenuesDifferentialQuiet()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("Quiet venue refresh failed: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    /**
     * Tap on the counter "last updated" line: with priority for this venue, push local count;
     * without priority, pull remote venue state.
     */
    fun resyncPeopleCounterLastUpdatedLine() {
        val ctx = platformContext ?: return
        viewModelScope.launch {
            try {
                val sm = SettingsManager(ctx)
                val backendFirebase = sm.getBackendType() == BackendType.FIREBASE
                if (!backendFirebase && !isGoogleSheetsConfigured()) return@launch
                val vid = _peopleCounterSelectedVenueId.value
                if (vid <= 0L) return@launch
                if (sm.isPeopleCounterPriority(vid)) {
                    val venue = repository.getVenueById(vid) ?: return@launch
                    val myId = sm.getOrCreatePersistentDeviceId()
                    val now = System.currentTimeMillis()
                    val count = venue.peopleCounterCount
                    peopleCounterUploadMutex.withLock {
                        val pcm = com.eventmanager.app.data.remote.FirestoreApplyPolicy
                            .nextPeopleCounterTimestamp(venue.peopleCounterLastModified, now)
                        val stamped = patchPeopleCounterWriter(venue, myId, pcm, backendFirebase)
                        if (backendFirebase) {
                            syncCoordinator?.updatePeopleCounter(stamped, count, venue.firebaseOrgId)
                        } else {
                            val row = venue.sheetsId?.toIntOrNull() ?: return@withLock
                            twoWaySyncService?.updateVenuePeopleCounterOnSheets(row, count, myId, now)
                        }
                        peopleCounterAdjustMutex.withLock {
                            val fresh = repository.getVenueById(vid) ?: return@withLock
                            repository.updateVenue(
                                patchPeopleCounterWriter(
                                    fresh,
                                    myId,
                                    maxOf(fresh.peopleCounterLastModified, pcm),
                                    backendFirebase,
                                )
                            )
                        }
                        val t = peopleCounterThrottleByVenue.getOrPut(vid) { PeopleCounterThrottle() }
                        t.lastUploadAtMs = now
                        t.countAtLastUpload = count
                    }
                } else if (backendFirebase) {
                    syncCoordinator?.performStartupSync()
                    withContext(Dispatchers.Main) { reconcilePeopleCounterAfterVenuesChangedInternal() }
                } else {
                    pullVenuesDifferentialQuiet()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("People counter resync failed: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    fun setPeopleCounterSelectedVenueId(venueId: Long) {
        val ctx = platformContext ?: return
        val sm = SettingsManager(ctx)
        peopleCounterLastUserSelectedVenueId = venueId
        peopleCounterLastUserSelectionAtMs = System.currentTimeMillis()
        sm.setPeopleCounterSelectedVenueId(venueId)
        _peopleCounterSelectedVenueId.value = venueId
        _peopleCounterPriority.value = sm.isPeopleCounterPriority(venueId)
    }

    fun setPeopleCounterPriority(enabled: Boolean) {
        val ctx = platformContext ?: return
        val venueId = _peopleCounterSelectedVenueId.value
        if (venueId <= 0L) return
        viewModelScope.launch {
            val sm = SettingsManager(ctx)
            if (!enabled) {
                sm.setPeopleCounterPriority(venueId, false)
                _peopleCounterPriority.value = false
                releasePeopleCounterWriterForCurrentVenue()
            } else {
                claimPeopleCounterWriterForCurrentSelection(ctx, forceStealFromOtherDevice = false)
            }
        }
    }

    /**
     * After a 3-second long-press on the Priority switch, claim counter writer on Sheets for this device
     * even if another device currently holds it. The count on Sheets is read first so it is not reset locally.
     */
    fun forceTakePeopleCounterPriority() {
        val ctx = platformContext ?: return
        viewModelScope.launch {
            try {
                claimPeopleCounterWriterForCurrentSelection(ctx, forceStealFromOtherDevice = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("Force take people counter priority failed: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private suspend fun claimPeopleCounterWriterForCurrentSelection(
        ctx: PlatformContext,
        forceStealFromOtherDevice: Boolean
    ) {
        if (rejectIfCrudSoftLocked("claiming people counter")) return
        val sm = SettingsManager(ctx)
        val backendFirebase = sm.getBackendType() == BackendType.FIREBASE
        if (!backendFirebase && !isGoogleSheetsConfigured()) {
            _peopleCounterUiHint.value = PeopleCounterUiHint.NeedSheets
            return
        }
        if (!backendFirebase) {
            pullVenuesDifferentialQuiet()
        }
        val vid = _peopleCounterSelectedVenueId.value
        val venue = repository.getVenueById(vid)
        if (venue == null) {
            _peopleCounterUiHint.value = PeopleCounterUiHint.SelectVenue
            return
        }
        val myId = sm.getOrCreatePersistentDeviceId()
        val w = venue.peopleCounterWriterDeviceId.trim()
        if (!forceStealFromOtherDevice && w.isNotEmpty() && w != myId) {
            _peopleCounterUiHint.value = PeopleCounterUiHint.AnotherDeviceBlocked
            return
        }
        val now = System.currentTimeMillis()
        val pcm = com.eventmanager.app.data.remote.FirestoreApplyPolicy.nextPeopleCounterTimestamp(
            venue.peopleCounterLastModified,
            now,
        )
        val countForSheetAndDb = if (!backendFirebase) {
            val row = venue.sheetsId?.toIntOrNull()
            if (row == null) {
                _peopleCounterUiHint.value = PeopleCounterUiHint.NoSheetRow
                return
            }
            val count = if (forceStealFromOtherDevice) {
                twoWaySyncService?.readVenuePeopleCounterFromSheet(row)?.first ?: venue.peopleCounterCount
            } else {
                venue.peopleCounterCount
            }
            twoWaySyncService?.updateVenuePeopleCounterOnSheets(row, count, myId, now)
            count
        } else {
            val count = venue.peopleCounterCount
            val writerVenue = patchPeopleCounterWriter(venue, myId, pcm, backendFirebase = true)
            syncCoordinator?.updatePeopleCounter(writerVenue, count)
            count
        }
        repository.updateVenue(
            venue.copy(
                peopleCounterCount = countForSheetAndDb,
                peopleCounterWriterDeviceId = myId,
                peopleCounterWriterAccountEmail = if (backendFirebase) {
                    com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserEmail().orEmpty().trim()
                } else {
                    ""
                },
                peopleCounterLastModified = pcm
            )
        )
        sm.setPeopleCounterPriority(venue.id, true)
        if (venue.id == _peopleCounterSelectedVenueId.value) {
            _peopleCounterPriority.value = true
        }
        _peopleCounterUiHint.value = null
        val t = peopleCounterThrottleByVenue.getOrPut(venue.id) { PeopleCounterThrottle() }
        t.lastUploadAtMs = now
        t.countAtLastUpload = countForSheetAndDb
    }

    fun reconcilePeopleCounterAfterVenuesChanged() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Main) {
                    reconcilePeopleCounterAfterVenuesChangedInternal()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("People counter reconcile failed: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private suspend fun reconcilePeopleCounterAfterVenuesChangedInternal() {
        val ctx = platformContext ?: return
        val sm = SettingsManager(ctx)
        val active = _venues.value.filter { it.isActive }.sortedBy { it.name }
        if (active.isEmpty()) {
            // During sync, venues can be transiently empty; keep current selection instead of
            // snapping to 0 (which later falls back to the first venue unexpectedly).
            return
        }
        var sel = _peopleCounterSelectedVenueId.value
        if (sel == 0L || active.none { it.id == sel }) {
            val now = System.currentTimeMillis()
            val keepRecentUserSelection =
                sel == peopleCounterLastUserSelectedVenueId &&
                    now - peopleCounterLastUserSelectionAtMs <= peopleCounterUserSelectionGraceMs
            if (keepRecentUserSelection) {
                return
            }
            sel = active.first().id
            _peopleCounterSelectedVenueId.value = sel
            sm.setPeopleCounterSelectedVenueId(sel)
        }
        val current = active.find { it.id == sel } ?: _venues.value.find { it.id == sel }
        enforcePeopleCounterWriterArbitration(current)
    }

    private fun enforcePeopleCounterWriterArbitration(venue: VenueEntity?) {
        val ctx = platformContext ?: return
        val v = venue ?: return
        val sm = SettingsManager(ctx)
        val myId = sm.getOrCreatePersistentDeviceId()
        val w = v.peopleCounterWriterDeviceId.trim()
        if (sm.isPeopleCounterPriority(v.id) && w.isNotEmpty() && w != myId) {
            sm.setPeopleCounterPriority(v.id, false)
            if (v.id == _peopleCounterSelectedVenueId.value) {
                _peopleCounterPriority.value = false
            }
            _peopleCounterUiHint.value = PeopleCounterUiHint.PriorityLost
        }
    }

    private suspend fun pullVenuesDifferentialQuiet() {
        if (!isGoogleSheetsConfigured()) return
        if (!peopleCounterQuietRefreshMutex.tryLock()) {
            println("Quiet venue refresh already in progress, skipping")
            return
        }
        try {
            googleSheetsService.initializeSheetsService()
            val result = syncManager?.performVenueDifferentialSync()
            withContext(Dispatchers.Main) {
                if (result is VenueSyncResult.Success) {
                    applyVenueUIUpdates(result.changes)
                }
                reconcilePeopleCounterAfterVenuesChangedInternal()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("Quiet venue pull failed: ${e.message}")
            e.printStackTrace()
        } finally {
            peopleCounterQuietRefreshMutex.unlock()
        }
    }

    private suspend fun releasePeopleCounterWriterForCurrentVenue() {
        val ctx = platformContext ?: return
        val sm = SettingsManager(ctx)
        val myId = sm.getOrCreatePersistentDeviceId()
        val vid = _peopleCounterSelectedVenueId.value
        val venue = repository.getVenueById(vid) ?: return
        if (venue.peopleCounterWriterDeviceId.trim() != myId) return
        val now = System.currentTimeMillis()
        if (sm.getBackendType() == BackendType.FIREBASE) {
            syncCoordinator?.updatePeopleCounter(
                patchPeopleCounterWriter(venue, "", now, backendFirebase = true),
                venue.peopleCounterCount,
            )
        } else {
            val row = venue.sheetsId?.toIntOrNull() ?: return
            twoWaySyncService?.updateVenuePeopleCounterOnSheets(
                row,
                venue.peopleCounterCount,
                "",
                now,
            )
        }
        repository.updateVenue(
            patchPeopleCounterWriter(venue, "", now, backendFirebase = sm.getBackendType() == BackendType.FIREBASE)
        )
    }

    fun adjustPeopleCounterCount(venueId: Long, delta: Int) {
        viewModelScope.launch {
            if (rejectIfCrudSoftLocked("editing people counter")) return@launch
            val changed = peopleCounterAdjustMutex.withLock {
                applyLocalPeopleCounterDelta(venueId, delta)
            }
            if (changed) schedulePeopleCounterUpload(venueId)
        }
    }

    fun resetPeopleCounterForVenue(venueId: Long) {
        viewModelScope.launch {
            if (rejectIfCrudSoftLocked("editing people counter")) return@launch
            val changed = peopleCounterAdjustMutex.withLock {
                applyLocalPeopleCounterDelta(venueId, delta = null, resetToZero = true)
            }
            if (changed) schedulePeopleCounterUpload(venueId)
        }
    }

    /**
     * Applies a local counter change under [peopleCounterAdjustMutex] so rapid taps and +10
     * long-presses cannot read-modify-write the same Room row and drop increments.
     * Stamps [VenueEntity.peopleCounterLastModified] immediately so stale Firebase snapshots
     * lose last-write-wins against in-progress local edits.
     */
    private suspend fun applyLocalPeopleCounterDelta(
        venueId: Long,
        delta: Int? = null,
        resetToZero: Boolean = false,
    ): Boolean {
        if (!canEditPeopleCounter(venueId)) return false
        val venue = repository.getVenueById(venueId) ?: return false
        val before = venue.peopleCounterCount
        val next = when {
            resetToZero -> 0
            delta != null -> (before + delta).coerceAtLeast(0)
            else -> before
        }
        if (next == before) return false
        val pcm = com.eventmanager.app.data.remote.FirestoreApplyPolicy.nextPeopleCounterTimestamp(
            venue.peopleCounterLastModified
        )
        repository.updateVenue(
            venue.copy(
                peopleCounterCount = next,
                peopleCounterLastModified = pcm,
            )
        )
        return true
    }

    /**
     * When this device has people-counter priority for a venue and is the writer (or not yet assigned),
     * sheet pulls must not overwrite an in-progress local count with stale E–G from Sheets.
     */
    private fun shouldKeepLocalPeopleCounterWhenPullingFromSheet(
        sm: SettingsManager,
        myId: String,
        localVenue: VenueEntity
    ): Boolean {
        if (!sm.isPeopleCounterPriority(localVenue.id)) return false
        val w = localVenue.peopleCounterWriterDeviceId.trim()
        return w.isEmpty() || w == myId
    }

    private suspend fun canEditPeopleCounter(venueId: Long): Boolean {
        val ctx = platformContext ?: return false
        val sm = SettingsManager(ctx)
        if (!sm.isPeopleCounterPriority(venueId)) return false
        val venue = repository.getVenueById(venueId) ?: return false
        val w = venue.peopleCounterWriterDeviceId.trim()
        val myId = sm.getOrCreatePersistentDeviceId()
        return w.isEmpty() || w == myId
    }

    private fun schedulePeopleCounterUpload(venueId: Long) {
        val firebase = settingsManagerCached?.getBackendType() == BackendType.FIREBASE
        if (!firebase) {
            viewModelScope.launch { maybeUploadVenueCounterAfterLocalEdit(venueId) }
            return
        }
        peopleCounterDebounceJobs[venueId]?.cancel()
        peopleCounterDebounceJobs[venueId] = viewModelScope.launch {
            delay(peopleCounterFirebaseDebounceMs)
            maybeUploadVenueCounterAfterLocalEdit(venueId)
        }
    }

    private suspend fun maybeUploadVenueCounterAfterLocalEdit(venueId: Long) {
        val ctx = platformContext ?: return
        val sm = SettingsManager(ctx)
        if (!sm.isPeopleCounterPriority(venueId)) return
        val venue = repository.getVenueById(venueId) ?: return
        val w = venue.peopleCounterWriterDeviceId.trim()
        val myId = sm.getOrCreatePersistentDeviceId()
        if (w.isEmpty() || w != myId) return
        peopleCounterUploadMutex.withLock {
            val backendFirebase = sm.getBackendType() == BackendType.FIREBASE
            var guard = 0
            while (guard++ < 8) {
                val fresh = repository.getVenueById(venueId) ?: return@withLock
                val count = fresh.peopleCounterCount
                val t = peopleCounterThrottleByVenue.getOrPut(venueId) { PeopleCounterThrottle() }
                val now = System.currentTimeMillis()
                if (backendFirebase && count == t.countAtLastUpload) return@withLock
                if (!backendFirebase) {
                    val lastUp = t.countAtLastUpload
                    val hitTenBoundary = count % 10 == 0 && count != lastUp
                    val idleOneMinuteSinceLastUpload =
                        t.lastUploadAtMs > 0L &&
                            now - t.lastUploadAtMs >= 60_000L &&
                            count != lastUp
                    if (!hitTenBoundary && !idleOneMinuteSinceLastUpload) return@withLock
                }

                val pcm = fresh.peopleCounterLastModified
                val writerVenue = patchPeopleCounterWriter(
                    fresh,
                    myId,
                    if (pcm > 0L) pcm else now,
                    backendFirebase = backendFirebase,
                )
                if (backendFirebase) {
                    syncCoordinator?.updatePeopleCounter(
                        writerVenue,
                        count,
                        fresh.firebaseOrgId,
                    )
                    t.lastUploadAtMs = now
                    t.countAtLastUpload = count
                    val latest = repository.getVenueById(venueId)?.peopleCounterCount
                    if (latest == null || latest == count) return@withLock
                    continue
                }
                val row = fresh.sheetsId?.toIntOrNull() ?: return@withLock
                twoWaySyncService?.updateVenuePeopleCounterOnSheets(row, count, myId, now)
                peopleCounterAdjustMutex.withLock {
                    val latest = repository.getVenueById(venueId) ?: return@withLock
                    repository.updateVenue(
                        patchPeopleCounterWriter(
                            latest,
                            myId,
                            maxOf(latest.peopleCounterLastModified, now),
                            backendFirebase = false,
                        )
                    )
                }
                t.lastUploadAtMs = now
                t.countAtLastUpload = count
                return@withLock
            }
        }
    }

    // ===================== ENTRIES =====================

    /** Every entry at the door, Firebase only. The people counter stays apart and manual. */
    private val entriesRecorder by lazy {
        com.eventmanager.app.data.entries.EntriesRecorder(
            gateway = { photoRequestGateway() },
            enabled = { platformContext != null && getActiveBackendType() == BackendType.FIREBASE },
            orgIds = { settingsManagerCached?.let { com.eventmanager.app.data.remote.firebaseSyncOrgIds(it) }.orEmpty() },
            fallbackOrgId = ::resolveActiveFirebaseOrgIdForWrites,
            offsetHours = ::dateChangeOffsetHours,
            deviceId = { settingsManagerCached?.getOrCreatePersistentDeviceId().orEmpty() },
            email = { com.eventmanager.app.data.remote.FirebaseAuthBridge.currentUserEmail()?.trim().orEmpty() },
            scope = kotlinx.coroutines.CoroutineScope(viewModelScope.coroutineContext + Dispatchers.IO),
            writable = { !RequiredUpdateLock.isEngaged },
        )
    }

    /** Entries of the current and previous night (date change offset), newest first. Empty on Sheets. */
    val entriesTonight: StateFlow<List<com.eventmanager.app.data.models.EntryRecord>>
        get() = entriesRecorder.entriesTonight

    /** False on Google Sheets: nothing is recorded and no screen should show the record. */
    fun isEntriesRecordEnabled(): Boolean = entriesRecorder.isEnabled

    /**
     * Records one entry and returns it at once (with its repeat flag); null on Sheets. Make [id] once per
     * door action. Never call it from a composition: only from the action that lets the person in.
     */
    fun recordEntry(
        draft: com.eventmanager.app.data.entries.EntryDraft,
        id: String = com.eventmanager.app.data.utils.NanoIdGenerator.generateEntryId(),
    ): com.eventmanager.app.data.models.EntryRecord? {
        entriesRecorder.refresh()
        return entriesRecorder.record(draft, id)
    }

    /** This person's last entry tonight (companions they brought left out), or null. */
    fun lastEntryTonight(personId: String): com.eventmanager.app.data.models.EntryRecord? =
        entriesRecorder.lastEntryTonight(personId)

    /** Entries of the nights [fromDay]..[toDay] ("yyyy-MM-dd"), oldest first, cached per range. Throws on a failed read. */
    suspend fun loadEntries(fromDay: String, toDay: String): List<com.eventmanager.app.data.models.EntryRecord> =
        entriesRecorder.loadEntries(fromDay, toDay)


    /** The entries history for the settings and the delete windows (Firebase only), registered at start. */
    private val entryHistoryAccess: com.eventmanager.app.ui.components.entries.EntryHistoryAccess = object : com.eventmanager.app.ui.components.entries.EntryHistoryAccess {
        override val enabled: Boolean get() = entriesRecorder.isEnabled

        override suspend fun loadAll(fresh: Boolean): List<com.eventmanager.app.data.models.EntryRecord> = withContext(Dispatchers.IO) {
            if (fresh) entriesRecorder.clearCache()
            entriesRecorder.loadAllEntries()
        }

        override suspend fun delete(entries: List<com.eventmanager.app.data.models.EntryRecord>): Int = withContext(Dispatchers.IO) {
            entriesRecorder.deleteEntries(entries)
        }

        override fun deletePeopleHistory(personIds: Collection<String>) {
            val ids = personIds.toList()
            if (ids.isEmpty() || !entriesRecorder.isEnabled) return
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val history = com.eventmanager.app.data.entries.entriesOfPeople(entriesRecorder.loadAllEntries(), ids)
                    entriesRecorder.deleteEntries(history)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("Entry history delete failed: ${e.message}")
                    _syncError.value = "Failed to delete the entry history: ${e.message}"
                }
            }
        }

        override fun retention(): com.eventmanager.app.data.entries.EntriesAge? =
            com.eventmanager.app.data.entries.EntriesAge.parse(settingsManagerCached?.getEntriesRetention())

        override fun setRetention(age: com.eventmanager.app.data.entries.EntriesAge?) {
            val settings = settingsManagerCached ?: return
            settings.saveEntriesRetention(age?.name ?: com.eventmanager.app.data.entries.EntriesAge.FOREVER)
            settings.setEntriesRetentionLastRun("")
            backupInstitutionSettingsToSheets()
            viewModelScope.launch { runCatching { applyEntriesRetention() } }
        }

        override fun today(): java.time.LocalDate = java.time.LocalDate.parse(entriesRecorder.today())
    }

    // Right after the property: init blocks and properties run in file order, so an earlier
    // init block would see it still null.
    init {
        com.eventmanager.app.ui.components.entries.EntryHistoryRegistry.access = entryHistoryAccess
    }

    /**
     * Removes the entries past "Conserver les entrées", once a night, from an admin's device only
     * (the rules let only admins delete entries). Nothing happens while the setting is "Pour toujours".
     */
    private suspend fun applyEntriesRetention() {
        val settings = settingsManagerCached ?: return
        if (!entriesRecorder.isEnabled) return
        val age = com.eventmanager.app.data.entries.EntriesAge.parse(settings.getEntriesRetention()) ?: return
        val today = entriesRecorder.today()
        if (settings.getEntriesRetentionLastRun() == today) return
        withContext(Dispatchers.IO) {
            val admin = runCatching {
                com.eventmanager.app.data.remote.FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
            }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else false }
            if (!admin) return@withContext
            val lastOld = age.firstKeptDay(java.time.LocalDate.parse(today)).minusDays(1).toString()
            val old = entriesRecorder.loadEntries(com.eventmanager.app.data.entries.EntriesRecorder.EARLIEST_DAY, lastOld)
            entriesRecorder.deleteEntries(old)
            settings.setEntriesRetentionLastRun(today)
        }
    }

    // ===================== ANNOUNCEMENTS =====================

    // ---------------------------------------------------------------- announcements

    private var announcementFeed: com.eventmanager.app.data.announcements.AnnouncementFeed? = null
    private var announcementFeedJob: kotlinx.coroutines.Job? = null
    /** Cards that already rang in this session, so a refresh does not ring again. */
    private val announcementCardsRung = mutableSetOf<String>()

    fun openAnnouncements(space: com.eventmanager.app.data.announcements.AnnouncementSpace) {
        refreshAnnouncementInbox()
        _announcementsPanelSpace.value = space
    }

    fun closeAnnouncements() {
        _announcementsPanelSpace.value = null
    }

    /** Admin always sends; the other spaces only when the organisation allows it. */
    fun canSendAnnouncementsFrom(space: com.eventmanager.app.data.announcements.AnnouncementSpace): Boolean =
        space == com.eventmanager.app.data.announcements.AnnouncementSpace.ADMIN || _announcementsBilleterieSendEnabled.value

    fun openSendAnnouncementDialog() {
        _announcementSendState.value = com.eventmanager.app.data.announcements.AnnouncementSendState.Idle
        _showSendAnnouncementDialog.value = true
    }

    fun closeSendAnnouncementDialog() {
        if (_announcementSendState.value == com.eventmanager.app.data.announcements.AnnouncementSendState.Sending) return
        _showSendAnnouncementDialog.value = false
        _announcementSendState.value = com.eventmanager.app.data.announcements.AnnouncementSendState.Idle
    }

    /** The send window finished its check: it closes and the toast takes over. */
    fun finishAnnouncementSend() {
        val sent = _announcementSendState.value as? com.eventmanager.app.data.announcements.AnnouncementSendState.Sent
        _showSendAnnouncementDialog.value = false
        _announcementSendState.value = com.eventmanager.app.data.announcements.AnnouncementSendState.Idle
        if (sent != null) _announcementToast.value = sent
    }

    fun clearAnnouncementToast() {
        _announcementToast.value = null
    }

    fun setAnnouncementQuickMessages(messages: List<String>) {
        val settings = settingsManagerCached ?: return
        settings.setAnnouncementQuickMessages(messages)
        _announcementQuickMessages.value = settings.getAnnouncementQuickMessages()
        backupInstitutionSettingsToSheets()
    }

    /**
     * Firebase: one document per announcement (what this version reads), then the venue copy old
     * versions read, with the same time so both fold into one. Sheets: the venue copy only.
     */
    fun sendAnnouncement(targetVenueIds: List<Long>, allVenues: Boolean, title: String, message: String) {
        val settingsManager = settingsManagerCached ?: return
        val cleanTitle = title.trim()
        val cleanMessage = message.trim()
        if (cleanTitle.isEmpty() || _announcementSendState.value == com.eventmanager.app.data.announcements.AnnouncementSendState.Sending) return
        val deviceId = settingsManager.getOrCreatePersistentDeviceId()
        val sentAt = System.currentTimeMillis()
        val space = _announcementsPanelSpace.value ?: com.eventmanager.app.data.announcements.AnnouncementSpace.ADMIN

        viewModelScope.launch {
            if (rejectIfCrudSoftLocked("sending announcements")) return@launch
            _announcementSendState.value = com.eventmanager.app.data.announcements.AnnouncementSendState.Sending
            val targets = _venues.value.filter { it.id in targetVenueIds }
            val firebase = settingsManager.getBackendType() == BackendType.FIREBASE
            // Here, on the main thread like the periodic loop, so only one feed is ever made.
            val feed = if (firebase) ensureAnnouncementFeed() else null
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val coordinator = syncCoordinator
                    if (firebase) {
                        val liveFeed = feed ?: error("Firestore is not reachable")
                        val org = resolveActiveFirebaseOrgIdForWrites().trim()
                        require(org.isNotBlank()) { "No organisation to write to" }
                        liveFeed.publish(
                            com.eventmanager.app.data.announcements.Announcement(
                                id = com.eventmanager.app.data.announcements.AnnouncementDocs.idFor(deviceId, sentAt),
                                orgId = org,
                                title = cleanTitle,
                                message = cleanMessage,
                                sentAt = sentAt,
                                senderDeviceId = deviceId,
                                senderSpace = space,
                                venueNames = targets.map { it.name },
                                allVenues = allVenues,
                            ),
                        )
                    }
                    // The copy for old versions. On Firebase the document is what counts, so a
                    // failure here is only logged.
                    val legacy = runCatching {
                        if (coordinator != null) {
                            coordinator.sendVenueAnnouncement(targetVenueIds, cleanTitle, cleanMessage, sentAt)
                        } else {
                            for (venue in targets) {
                                val row = venue.sheetsId?.toIntOrNull() ?: continue
                                syncManager?.sendAnnouncement(row, cleanTitle, cleanMessage, deviceId)
                            }
                        }
                        for (venue in targets) {
                            repository.updateVenue(
                                venue.copy(
                                    announcementTitle = cleanTitle,
                                    announcementMessage = cleanMessage,
                                    announcementSentAt = sentAt,
                                    announcementSenderDeviceId = deviceId,
                                ),
                            )
                            settingsManager.setAnnouncementLastSeenTimestamp(venue.sheetsId ?: venue.name, sentAt)
                        }
                    }
                    legacy.exceptionOrNull()?.let {
                        if (!firebase) throw it
                        println("⚠️ Announcement venue copy failed: ${it.message}")
                    }
                }
            }
            result.exceptionOrNull()?.let { println("❌ Failed to send announcement: ${it.message}") }
            _announcementSendState.value = if (result.isSuccess) {
                com.eventmanager.app.data.announcements.AnnouncementSendState.Sent(targets.map { it.name }, allVenues)
            } else {
                com.eventmanager.app.data.announcements.AnnouncementSendState.Failed
            }
            refreshAnnouncementInbox()
        }
    }

    /** Kept for the venue listeners: the inbox reads the venues again. */
    fun checkForNewAnnouncements(@Suppress("UNUSED_PARAMETER") venues: List<VenueEntity>) {
        refreshAnnouncementInbox()
    }

    /** "Compris" on a card. */
    fun acknowledgeAnnouncement(id: String) = markAnnouncementRead(id)

    /** A row tapped in the list, or a card acknowledged. */
    fun markAnnouncementRead(id: String) {
        val settings = settingsManagerCached ?: return
        val item = _announcementInbox.value.tonight.firstOrNull { it.announcement.id == id } ?: return
        settings.markAnnouncementRead(id, item.announcement.sentAt)
        refreshAnnouncementInbox()
    }

    /** After a change in Settings > Annonces (reception, sound, venues, keep time). */
    fun refreshAnnouncementSettings() = refreshAnnouncementInbox()

    /** Firebase only: listens to the announcements of every organisation this device syncs. */
    private fun ensureAnnouncementFeed(): com.eventmanager.app.data.announcements.AnnouncementFeed? {
        val settings = settingsManagerCached ?: return null
        if (platformContext == null || settings.getBackendType() != BackendType.FIREBASE) {
            announcementFeed?.stop()
            return null
        }
        val feed = announcementFeed ?: run {
            val gateway = photoRequestGateway() ?: return null
            com.eventmanager.app.data.announcements.AnnouncementFeed(gateway).also { created ->
                announcementFeed = created
                announcementFeedJob?.cancel()
                announcementFeedJob = viewModelScope.launch {
                    created.documents.collect { refreshAnnouncementInbox() }
                }
            }
        }
        feed.listen(com.eventmanager.app.data.remote.firebaseSyncOrgIds(settings))
        return feed
    }

    private fun refreshAnnouncementInbox() {
        val settings = settingsManagerCached ?: return
        val now = System.currentTimeMillis()
        val venues = _venues.value
        val all = com.eventmanager.app.data.announcements.mergeAnnouncements(
            announcementFeed?.documents?.value.orEmpty(),
            com.eventmanager.app.data.announcements.announcementsFromVenues(venues),
        )
        val tracked = settings.getAnnouncementsTrackedVenueIds()
        val followed = if (tracked.isEmpty()) {
            null
        } else {
            venues.filter { it.id.toString() in tracked || (it.sheetsId ?: it.name) in tracked }.map { it.name }.toSet()
        }
        val lastSeen = settings.getAnnouncementsLastSeenTimestamps()
        val legacySeen = venues.mapNotNull { venue -> lastSeen[venue.sheetsId ?: venue.name]?.let { venue.name to it } }.toMap()
        val inbox = com.eventmanager.app.data.announcements.buildAnnouncementInbox(
            all,
            com.eventmanager.app.data.announcements.AnnouncementInboxRules(
                deviceId = settings.getOrCreatePersistentDeviceId(),
                receptionEnabled = settings.isAnnouncementsReceptionEnabled(),
                followedVenueNames = followed,
                keepMillis = settings.getAnnouncementsValidityMinutes() * 60_000L,
                dayStartMillis = com.eventmanager.app.data.announcements.serviceDayStartMillis(
                    now,
                    com.eventmanager.app.ui.utils.GuestListDefaultZoneId,
                    settings.getDateChangeOffsetHours(),
                ),
                readIds = settings.getAnnouncementReadIds().keys,
                legacySeenByVenueName = legacySeen,
            ),
            now,
        )
        _announcementInbox.value = inbox
        // Sync calls this off the main thread too. By id only: the document and the venue copy of one
        // announcement may name the organisation differently.
        val fresh = synchronized(announcementCardsRung) {
            inbox.cards.map { it.announcement.id }.filter { announcementCardsRung.add(it) }
        }
        if (fresh.isNotEmpty()) {
            if (settings.isAnnouncementsSoundEnabled()) {
                platformContext?.let { ctx -> runCatching { com.eventmanager.app.platform.playAnnouncementReceivedFeedback(ctx) } }
            }
        }
    }
}
/** Stages of a form link in the settings: whichever of the first write and Cancel comes first wins. */
private const val LINK_READING = 0
private const val LINK_WRITING = 1
private const val LINK_CANCELLED = 2
