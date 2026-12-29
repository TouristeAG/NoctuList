package com.eventmanager.app.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import com.eventmanager.app.data.models.*
import com.eventmanager.app.ui.screens.billetterie.recordGrantedVerdict
import com.eventmanager.app.ui.screens.billetterie.recordPlusOne
import com.eventmanager.app.ui.screens.billetterie.recordRepeatEntry
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.createCardReaderService
import com.eventmanager.app.platform.UidReadResult
import com.eventmanager.app.platform.hardware.DesktopExternalNfcReader
import com.eventmanager.app.platform.hardware.DesktopWebcamQrScanView
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.NfcUidMatchOption
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.components.resolveDesktopScannerPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun BilleterieScannerScreen(
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    onBack: () -> Unit,
    onConfirmEntry: (Job, Int) -> Unit,
    viewModel: com.eventmanager.app.ui.viewmodel.EventManagerViewModel?,
    onOpenFiche: ((com.eventmanager.app.ui.components.ScannerMatch) -> Unit)?,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val cardReader = remember(platformContext) { createCardReaderService(platformContext) }

    var scanResult by remember { mutableStateOf<BilleterieScanResult?>(null) }
    // How the person on screen was found, kept with the entry when the door lets them in.
    var scanVia by remember { mutableStateOf(EntryVia.QR) }
    var ticketConfirmed by remember { mutableStateOf(false) }
    // The webcam stays on between scans and when coming back to the scanner, until turned off.
    var cameraEnabled by remember { mutableStateOf(com.eventmanager.app.ui.screens.billetterie.BilleterieCameraMemory.on) }
    LaunchedEffect(cameraEnabled) { com.eventmanager.app.ui.screens.billetterie.BilleterieCameraMemory.on = cameraEnabled }
    // A scan ends the webcam session; a new key starts the next one when the camera stays on.
    var cameraSession by remember { mutableStateOf(0) }
    var isReaderBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var duplicateUidMatches by remember { mutableStateOf<List<NfcUidMatchOption>>(emptyList()) }
    var hasReaderConnected by remember { mutableStateOf(false) }
    var readerLabel by remember { mutableStateOf("") }

    val noMatchMsg = stringResource(Res.string.billeterie_nfc_no_match)
    val temporaryFeatures = rememberTemporaryGuestFeatures(viewModel)

    LaunchedEffect(cardReader, settingsManager) {
        while (isActive) {
            val status = withContext(Dispatchers.IO) {
                DesktopExternalNfcReader.refreshStatus(settingsManager)
            }
            hasReaderConnected = status.usbConnected || status.bleAvailable
            readerLabel = if (hasReaderConnected) {
                status.description
            } else {
                ""
            }
            delay(1500)
        }
    }

    fun resolveScanMatch(match: ScannerMatch, via: EntryVia) {
        errorMessage = null
        scanVia = via
        when (match) {
            is ScannerMatch.VolunteerMatch -> {
                val volunteer = match.volunteer
                val volunteerJobs = jobs.filter { it.volunteerId == volunteer.id }
                val benefitStatus = BenefitCalculator.calculateVolunteerBenefitStatus(
                    volunteer = volunteer,
                    jobs = jobs,
                    jobTypeConfigs = jobTypeConfigs,
                    offsetHours = offsetHours,
                )
                val benefit = benefitStatus.benefits
                val configsByName = jobTypeConfigs.associateBy { it.name }
                val meetingExcluded = BenefitCalculator.isVolunteerOrionActive(
                    volunteerJobs, jobTypeConfigs, offsetHours = offsetHours,
                )
                val futureGroups = groupFutureEntriesByInvites(
                    volunteerJobs,
                    configsByName,
                    offsetHours = offsetHours,
                    meetingNovaBenefitsExcludedForOrion = meetingExcluded,
                )
                val hasFutureEntries = futureGroups.any { it.totalRemaining > 0 }

                scanResult = when {
                    benefit.freeEntry -> BilleterieScanResult.FreeEntry(
                        volunteer = volunteer,
                        benefitStatus = benefitStatus,
                    ).let { viewModel?.recordGrantedVerdict(it, via) ?: it }
                    hasFutureEntries -> BilleterieScanResult.TicketsAvailable(
                        volunteer = volunteer,
                        benefitStatus = benefitStatus,
                        volunteerJobs = volunteerJobs,
                    ).let { viewModel?.recordGrantedVerdict(it, via) ?: it }
                    else -> BilleterieScanResult.NoEntry(
                        volunteer = volunteer,
                        benefitStatus = benefitStatus,
                    )
                }
                ticketConfirmed = false
            }
            is ScannerMatch.GuestMatch -> {
                val guest = match.guest
                when {
                    guest.isVolunteerBenefit -> errorMessage = noMatchMsg
                    guest.isTemporaryGuest && temporaryFeatures.enabled -> {
                        scanResult = BilleterieScanResult.TemporaryGuestFound(
                            guest = guest,
                            accesses = VenueAccessCatalog.resolve(
                                temporaryFeatures.venueAccesses,
                                guest.temporaryAccessIdSet(),
                            ),
                            alreadyValidated = guest.temporaryEntryValidated,
                        )
                    }
                    guest.isTemporaryGuest -> errorMessage = noMatchMsg
                    else -> {
                        scanResult = BilleterieScanResult.GuestFound(guest).let { viewModel?.recordGrantedVerdict(it, via) ?: it }
                    }
                }
            }
        }
    }

    // A name chosen on the home screen or in the Guest List opens here as if scanned.
    LaunchedEffect(Unit) {
        com.eventmanager.app.ui.screens.billetterie.BilleteriePendingMatch.take()?.let { resolveScanMatch(it, EntryVia.SEARCH) }
    }

    fun handlePayload(raw: String, via: EntryVia) {
        if (scanResult != null) return
        val (match, duplicates) = resolveDesktopScannerPayload(
            raw = raw,
            volunteers = volunteers,
            guests = guests,
            includeTemporaryGuests = temporaryFeatures.enabled,
        )
        when {
            match != null -> resolveScanMatch(match, via)
            duplicates.isNotEmpty() -> duplicateUidMatches = duplicates
            else -> errorMessage = noMatchMsg
        }
    }

    LaunchedEffect(scanResult, hasReaderConnected) {
        if (scanResult != null || !hasReaderConnected) {
            isReaderBusy = false
            return@LaunchedEffect
        }
        var lastConnectionRefreshAtMs = 0L
        while (isActive && scanResult == null) {
            val nowMs = System.currentTimeMillis()
            val stillConnected = withContext(Dispatchers.IO) {
                if (nowMs - lastConnectionRefreshAtMs >= 2_500L) {
                    cardReader.refreshConnectionState()
                    lastConnectionRefreshAtMs = nowMs
                }
                cardReader.isReaderConnected()
            }
            if (!stillConnected) break
            isReaderBusy = true
            when (val uid = cardReader.readUid()) {
                is UidReadResult.Success -> {
                    isReaderBusy = false
                    handlePayload(uid.uid, EntryVia.NFC)
                    break
                }
                is UidReadResult.Fatal -> {
                    errorMessage = uid.error
                    delay(500)
                }
                is UidReadResult.Retryable -> delay(20)
                UidReadResult.NoReader -> {
                    isReaderBusy = false
                    break
                }
            }
        }
        isReaderBusy = false
    }

    fun resetForNextScan() {
        scanResult = null
        ticketConfirmed = false
        cameraSession++
        errorMessage = null
    }

    PlatformBackHandler {
        if (scanResult != null) {
            resetForNextScan()
        } else {
            onBack()
        }
    }

    val currentResult = scanResult
    if (currentResult != null) {
        DesktopBilleterieResultScreen(
            result = currentResult,
            ticketConfirmed = ticketConfirmed,
            jobTypeConfigs = jobTypeConfigs,
            offsetHours = offsetHours,
            onConfirmEntry = { job, invites ->
                if (viewModel != null) viewModel.markBenefitAsUsed(job, invites, scanVia) else onConfirmEntry(job, invites)
                ticketConfirmed = true
            },
            onScanNext = ::resetForNextScan,
            onCloseToMenu = onBack,
            viewModel = viewModel,
            onValidateTemporaryGuest = { guest -> viewModel?.validateTemporaryGuestEntry(guest, via = scanVia) },
            liveJobs = jobs,
            onConfirmFriendEntry = { job, invites ->
                if (viewModel != null) viewModel.markBenefitAsUsed(job, invites, scanVia, friend = true) else onConfirmEntry(job, invites)
            },
            onLetInAgain = viewModel?.let { vm -> { volunteer: com.eventmanager.app.data.models.Volunteer -> vm.recordRepeatEntry(volunteer, scanVia) } },
            onPlusOne = viewModel?.let { vm ->
                { guest: com.eventmanager.app.data.models.Guest?, volunteer: com.eventmanager.app.data.models.Volunteer? ->
                    vm.recordPlusOne(guest, volunteer, scanVia)
                }
            },
        )
    } else {
        DesktopBilleterieScanningScreen(
            onBack = onBack,
            viewModel = viewModel,
            volunteers = volunteers,
            guests = guests,
            includeTemporaryGuests = temporaryFeatures.enabled,
            onPickName = { match -> onOpenFiche?.invoke(match) ?: resolveScanMatch(match, EntryVia.SEARCH) },
            cameraEnabled = cameraEnabled,
            onToggleCamera = { cameraEnabled = !cameraEnabled },
            errorMessage = errorMessage,
            nfcConnected = hasReaderConnected,
            nfcReaderLabel = readerLabel,
            nfcReaderBusy = isReaderBusy,
            cameraPreview = {
                key(cameraSession) {
                DesktopWebcamQrScanView(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    fill = true,
                    showControls = false,
                    onQrDetected = { payload ->
                        handlePayload(payload, EntryVia.QR)
                        // An unknown code: scan again with the camera still on.
                        if (scanResult == null) cameraSession++
                    },
                    onError = { msg ->
                        cameraEnabled = false
                        errorMessage = msg
                    },
                    onCancel = { cameraEnabled = false },
                )
                }
            },
        )
    }

    if (duplicateUidMatches.isNotEmpty()) {
        BilleterieDuplicateUidPickerDialog(
            matches = duplicateUidMatches,
            viewModel = viewModel ?: return,
            onSelect = { match ->
                resolveScanMatch(match, EntryVia.NFC)
                duplicateUidMatches = emptyList()
            },
            onDismiss = { duplicateUidMatches = emptyList() },
        )
    }
}
