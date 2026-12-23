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
 * The desktop scanner: always dark. The webcam frame on the left with the camera and NFC reader
 * states below it; on the right a name search (choosing a name opens the verdict as if scanned)
 * and tonight's figures.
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
    val announceEnabled = viewModel?.announcementsBilleterieSendEnabled?.collectAsState()?.value == true
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { searchFocus.requestFocus() } }

    Column(
        modifier
            .fillMaxSize()
            .background(VerdictColors.Scanner),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.clip(CircleShape).background(VerdictColors.ScannerCard),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.setup_back), tint = Color.White)
            }
            Text(
                stringResource(Res.string.billeterie_button_scanner),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            if (viewModel != null) {
                FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.ScannerDarkTopEnd)
            }
            KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie, contentColor = Color.White)
        }
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Column(Modifier.weight(1.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScannerViewfinder(
                    cameraOn = cameraEnabled,
                    onToggle = onToggleCamera,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    pauseHint = stringResource(Res.string.billetterie_click_to_pause),
                    bottomHint = if (cameraEnabled) stringResource(Res.string.billetterie_present_code) else null,
                    markSize = 380.dp,
                ) {
                    if (cameraEnabled) {
                        cameraPreview()
                    } else {
                        ScannerViewfinderIdle(Icons.Default.QrCodeScanner, stringResource(Res.string.desktop_qr_point_at_code)) {
                            Button(
                                onClick = onToggleCamera,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD0BCFF), contentColor = Color(0xFF381E72)),
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.desktop_qr_start_webcam), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DesktopScannerStatusCard(
                        title = stringResource(Res.string.billetterie_camera),
                        detail = stringResource(if (cameraEnabled) Res.string.desktop_billeterie_camera_stop else Res.string.desktop_qr_start_webcam),
                        ok = cameraEnabled,
                        onClick = onToggleCamera,
                        modifier = Modifier.weight(1f),
                    )
                    DesktopScannerStatusCard(
                        title = nfcReaderLabel.ifBlank { stringResource(Res.string.billetterie_card_reader) },
                        detail = when {
                            nfcReaderBusy -> stringResource(Res.string.desktop_billeterie_nfc_reading)
                            nfcConnected -> stringResource(Res.string.desktop_billeterie_nfc_connected)
                            else -> stringResource(Res.string.desktop_billeterie_nfc_disconnected)
                        },
                        ok = nfcConnected,
                        onClick = null,
                        modifier = Modifier.weight(1.4f),
                    )
                }
                errorMessage?.let { ScannerErrorLine(it) }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BilleterieSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.billetterie_search_placeholder),
                    dark = true,
                    onDone = { hits.firstOrNull()?.let { pick(it.match) } },
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                )
                BilleterieSearchResults(
                    hits = hits,
                    query = query,
                    emptyText = stringResource(Res.string.billetterie_search_empty),
                    onPick = pick,
                    dark = true,
                )
                Text(
                    stringResource(Res.string.billetterie_pick_name_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC9C3CF),
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScannerFigure(tonight.temporaryEntered, tonight.temporaryTotal, stringResource(Res.string.billetterie_temps_entered_lower), Modifier.weight(1f), accent = true)
                    ScannerFigure(tonight.onList, null, stringResource(Res.string.billetterie_on_list_tonight), Modifier.weight(1f))
                }
                if (announceEnabled && viewModel != null) {
                    ScannerAnnounceButton { viewModel.openSendAnnouncementDialog() }
                }
            }
        }
    }
}

/** One status card under the desktop camera: a dot, the device, and its state. */
@Composable
private fun DesktopScannerStatusCard(title: String, detail: String, ok: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(VerdictColors.ScannerCard)
            .border(1.dp, VerdictColors.ScannerLine, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (ok) VerdictColors.Mint else Color(0xFF8A8590)))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = Color(0xFFC9C3CF), maxLines = 1)
        }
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
    val canScanNext = when (result) {
        is BilleterieScanResult.TicketsAvailable -> ticketConfirmed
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
        )
    }
}
