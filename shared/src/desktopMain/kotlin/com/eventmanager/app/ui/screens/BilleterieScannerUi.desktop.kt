package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.KeepAwakeSpace
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.VolunteerFutureEntriesSection
import com.eventmanager.app.ui.components.FirebaseOrgSwitcher
import com.eventmanager.app.ui.components.FirebaseOrgSwitcherPlacement
import com.eventmanager.app.ui.components.ScannerFriendEntryPanel
import com.eventmanager.app.ui.components.ScannerFriendEntryStacked
import com.eventmanager.app.ui.components.ScannerFriendEntryToggle
import com.eventmanager.app.ui.components.rememberScannerFriendEntryState
import com.eventmanager.app.ui.components.ScannerIdentityCard
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.ui.screens.billetterie.*
import androidx.compose.foundation.clickable
import org.jetbrains.compose.resources.stringResource

/**
 * The desktop scanner (V3Scanner board), in the app theme like the earlier scanner: a Webcam
 * card and an NFC reader card side by side, the name search as a bar at the bottom. Choosing a
 * name opens that person's fiche in the Guest List.
 */
@Composable
fun DesktopBilleterieScanningScreen(
    onBack: () -> Unit,
    cameraEnabled: Boolean,
    onToggleCamera: () -> Unit,
    errorMessage: String?,
    nfcConnected: Boolean,
    nfcReaderLabel: String,
    nfcReaderBusy: Boolean,
    cameraPreview: @Composable () -> Unit,
    viewModel: EventManagerViewModel? = null,
    modifier: Modifier = Modifier,
    volunteers: List<Volunteer> = emptyList(),
    guests: List<Guest> = emptyList(),
    includeTemporaryGuests: Boolean = false,
    onPickName: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit = {},
) {
    val zone = com.eventmanager.app.ui.utils.GuestListDefaultZoneId
    val platformContext = com.eventmanager.app.platform.LocalPlatformContext.current
    val offsetHours = remember(platformContext) {
        com.eventmanager.app.data.sync.settingsManagerFor(platformContext).getDateChangeOffsetHours()
    }
    val today = com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    var query by remember { mutableStateOf("") }
    val hits = remember(query, volunteers, guests, includeTemporaryGuests, today) {
        billeterieSearchHits(query, volunteers, guests, includeTemporaryGuests, zone, today)
    }
    val tonight = remember(guests, today) { billeterieTonight(guests, zone, today) }
    val pick: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit = { query = ""; onPickName(it) }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { searchFocus.requestFocus() } }

    Column(modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 18.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ScannerScreenHeader(onBack = onBack, tempIn = tonight.temporaryEntered, tempTotal = tonight.temporaryTotal) {
            if (viewModel != null) {
                com.eventmanager.app.ui.components.announcements.SpaceAnnouncementBell(viewModel, com.eventmanager.app.data.announcements.AnnouncementSpace.TICKETING, size = 44.dp, container = com.eventmanager.app.ui.screens.billetterie.billeterieHomeCardColor())
            }
            if (viewModel != null) FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.TopBarBeforeSync)
            KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie)
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            ScannerCameraCard(
                title = stringResource(Res.string.billetterie_webcam),
                cameraOn = cameraEnabled,
                onToggle = onToggleCamera,
                modifier = Modifier.weight(1.1f).fillMaxHeight(),
                buttonBelow = false,
                idle = { ScannerCameraIdle(stringResource(Res.string.billetterie_click_camera_on)) },
                preview = { cameraPreview() },
            )
            ScannerNfcCard(
                connected = nfcConnected,
                busy = nfcReaderBusy,
                readerLabel = nfcReaderLabel,
                modifier = Modifier.weight(0.9f).fillMaxHeight(),
            )
        }
        errorMessage?.let { msg ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        ScannerSearchBar(
            query = query,
            onQuery = { query = it },
            hits = hits,
            onPick = pick,
            fieldModifier = Modifier.focusRequester(searchFocus),
        )
    }
}

@Composable
fun DesktopBilleterieResultScreen(
    result: BilleterieScanResult,
    ticketConfirmed: Boolean,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    onConfirmEntry: (Job, Int) -> Unit,
    onScanNext: () -> Unit,
    onCloseToMenu: () -> Unit,
    viewModel: com.eventmanager.app.ui.viewmodel.EventManagerViewModel? = null,
    onValidateTemporaryGuest: (Guest) -> Unit = {},
    liveJobs: List<Job> = emptyList(),
    onConfirmFriendEntry: (Job, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    onLetInAgain: ((com.eventmanager.app.data.models.Volunteer) -> Unit)? = null,
    /** Records one +1 of the allowed +n of the person let in; null hides it. */
    onPlusOne: ((com.eventmanager.app.data.models.Guest?, com.eventmanager.app.data.models.Volunteer?) -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }
    val platformContext = com.eventmanager.app.platform.LocalPlatformContext.current
    val autoReturn = remember(platformContext) {
        com.eventmanager.app.data.sync.settingsManagerFor(platformContext).getBilleterieAutoReturnSeconds()
    }
    // Until a pending entry is validated, Enter must not skip the person.
    var temporaryGuestValidated by remember(result) {
        mutableStateOf(result is BilleterieScanResult.TemporaryGuestFound && result.alreadyValidated)
    }
    // A volunteer already in, let in again without spending a single entry.
    var letInAgain by remember(result) { mutableStateOf(false) }
    val canScanNext = when (result) {
        is BilleterieScanResult.TicketsAvailable -> ticketConfirmed || letInAgain
        is BilleterieScanResult.TemporaryGuestFound -> temporaryGuestValidated
        else -> true
    }

    LaunchedEffect(result, ticketConfirmed, temporaryGuestValidated) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && canScanNext) {
                    onScanNext()
                    true
                } else {
                    false
                }
            },
    ) {
        com.eventmanager.app.ui.screens.billetterie.BilleterieVerdictScreen(
            result = result,
            ticketConfirmed = ticketConfirmed,
            jobTypeConfigs = jobTypeConfigs,
            offsetHours = offsetHours,
            onConfirmEntry = onConfirmEntry,
            onValidateTemporaryGuest = onValidateTemporaryGuest,
            onScanNext = onScanNext,
            onClose = onCloseToMenu,
            viewModel = viewModel,
            liveJobs = liveJobs,
            onConfirmFriendEntry = onConfirmFriendEntry,
            autoReturnSeconds = autoReturn,
            keyboardHint = if (canScanNext) stringResource(Res.string.desktop_billeterie_scan_next_shortcut) else null,
            onTemporaryValidated = { temporaryGuestValidated = true },
            onLetInAgain = onLetInAgain?.let { record ->
                { volunteer: com.eventmanager.app.data.models.Volunteer ->
                    letInAgain = true
                    record(volunteer)
                }
            },
            onPlusOne = onPlusOne,
        )
    }
}
