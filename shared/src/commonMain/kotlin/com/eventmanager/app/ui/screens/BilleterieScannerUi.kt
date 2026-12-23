package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.utils.entryPerkText
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.KeepAwakeSpace
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.FirebaseOrgSwitcher
import com.eventmanager.app.ui.components.FirebaseOrgSwitcherPlacement
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.NfcUidMatchOption
import com.eventmanager.app.ui.components.OrgColorDot
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.ScannerIdentityCard
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.ScannerFriendEntryPanel
import com.eventmanager.app.ui.components.ScannerFriendEntryStacked
import com.eventmanager.app.ui.components.ScannerFriendEntryToggle
import com.eventmanager.app.ui.components.rememberScannerFriendEntryState
import com.eventmanager.app.ui.components.VolunteerFutureEntriesSection
import com.eventmanager.app.ui.screens.billetterie.*
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal val SuccessGreen = Color(0xFF1B5E20)
internal val ErrorRed = Color(0xFFB71C1C)
/** Re-scan of a temporary guest whose single-use entry is already spent. */
internal val TemporaryGuestUsedAmber = Color(0xFF8D6E00)
internal val ScannerDark = Color(0xFF121212)
internal val ScannerCardDark = Color(0xFF1E1E1E)

sealed class BilleterieScanResult {
    data class FreeEntry(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val perkTexts: List<String> = emptyList(),
    ) : BilleterieScanResult()

    data class TicketsAvailable(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val volunteerJobs: List<Job>,
    ) : BilleterieScanResult()

    data class NoEntry(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val perkTexts: List<String> = emptyList(),
    ) : BilleterieScanResult()

    data class GuestFound(val guest: Guest) : BilleterieScanResult()

    /**
     * Firebase-only. A temporary guest holds one entry, so the screen shows their venue accesses
     * and either offers to burn that entry or reports that it is already gone.
     */
    data class TemporaryGuestFound(
        val guest: Guest,
        val accesses: List<VenueAccess>,
        val alreadyValidated: Boolean,
    ) : BilleterieScanResult()

    data class ScanError(val message: String) : BilleterieScanResult()
}

/**
 * The scanner on phones and tablets: always dark, the camera frame, the NFC line, tonight's
 * figure, and a name search for people without their code (choosing a name opens the verdict
 * as if scanned). Tablets put the search and the figures beside the camera.
 */
@Composable
fun BilleterieScannerScanningScreen(
    onBack: () -> Unit,
    cameraEnabled: Boolean,
    onToggleCamera: () -> Unit,
    hasCameraPermission: Boolean,
    cameraAvailable: Boolean,
    onRequestCameraPermission: () -> Unit,
    errorMessage: String?,
    showNfcStrip: Boolean,
    externalReaderBusy: Boolean = false,
    cameraPreview: @Composable () -> Unit,
    nfcStatusFooter: (@Composable () -> Unit)? = null,
    viewModel: EventManagerViewModel? = null,
    modifier: Modifier = Modifier,
    volunteers: List<Volunteer> = emptyList(),
    guests: List<Guest> = emptyList(),
    includeTemporaryGuests: Boolean = false,
    onPickName: (ScannerMatch) -> Unit = {},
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
    val pick: (ScannerMatch) -> Unit = { query = ""; onPickName(it) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VerdictColors.Scanner),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            val wide = maxWidth >= 840.dp
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.setup_back), tint = Color.White)
                    }
                    Text(
                        stringResource(Res.string.billeterie_button_scanner),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    if (viewModel != null) {
                        FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.ScannerDarkTopEnd)
                    }
                    if (!wide && tonight.temporaryTotal > 0) {
                        Text(
                            stringResource(Res.string.billetterie_temp_entered_short, tonight.temporaryEntered, tonight.temporaryTotal),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = VerdictColors.Mint,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(VerdictColors.ScannerCard)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                    KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie, contentColor = Color.White)
                }

                val viewfinder: @Composable (Modifier) -> Unit = { m ->
                    ScannerViewfinder(cameraOn = cameraEnabled && hasCameraPermission && cameraAvailable, onToggle = onToggleCamera, modifier = m) {
                        when {
                            cameraEnabled && hasCameraPermission && cameraAvailable -> cameraPreview()
                            !cameraEnabled -> ScannerViewfinderIdle(Icons.Default.QrCodeScanner, stringResource(Res.string.billeterie_scanner_tap_to_activate))
                            else -> ScannerViewfinderIdle(Icons.Default.CameraAlt, stringResource(Res.string.camera_permission_title)) {
                                Button(onClick = onRequestCameraPermission) { Text(stringResource(Res.string.grant_permission)) }
                            }
                        }
                    }
                }
                val nfc: @Composable () -> Unit = {
                    if (showNfcStrip) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(VerdictColors.ScannerCard)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Nfc, contentDescription = null, tint = Color(0xFFD0BCFF), modifier = Modifier.size(22.dp))
                                Text(
                                    stringResource(Res.string.scan_nfc_card_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                if (externalReaderBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFFD0BCFF))
                            }
                            nfcStatusFooter?.invoke()
                        }
                    }
                }
                val search: @Composable () -> Unit = {
                    BilleterieSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(Res.string.billetterie_search_placeholder),
                        dark = true,
                        onDone = { hits.firstOrNull()?.let { pick(it.match) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val results: @Composable () -> Unit = {
                    BilleterieSearchResults(
                        hits = hits,
                        query = query,
                        emptyText = stringResource(Res.string.billetterie_search_empty),
                        onPick = pick,
                        dark = true,
                    )
                }

                if (wide) {
                    Row(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            viewfinder(Modifier.fillMaxWidth().weight(1f))
                            nfc()
                            errorMessage?.let { ScannerErrorLine(it) }
                        }
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            search()
                            results()
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (tonight.temporaryTotal > 0) {
                                    ScannerFigure(tonight.temporaryEntered, tonight.temporaryTotal, stringResource(Res.string.billetterie_stat_temp_entered), Modifier.weight(1f), accent = true)
                                }
                                ScannerFigure(tonight.onList, null, stringResource(Res.string.billetterie_stat_on_list), Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (query.isBlank()) {
                            viewfinder(Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1f))
                            nfc()
                            errorMessage?.let { ScannerErrorLine(it) }
                            Spacer(Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                            results()
                        }
                        search()
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

fun BilleterieScanResult.scannedFirebaseOrgId(): String? = when (this) {
    is BilleterieScanResult.FreeEntry -> volunteer.firebaseOrgId.takeIf { it.isNotBlank() }
    is BilleterieScanResult.TicketsAvailable -> volunteer.firebaseOrgId.takeIf { it.isNotBlank() }
    is BilleterieScanResult.NoEntry -> volunteer.firebaseOrgId.takeIf { it.isNotBlank() }
    is BilleterieScanResult.GuestFound -> guest.firebaseOrgId.takeIf { it.isNotBlank() }
    is BilleterieScanResult.TemporaryGuestFound -> guest.firebaseOrgId.takeIf { it.isNotBlank() }
    is BilleterieScanResult.ScanError -> null
}

@Composable
fun BilleterieScannerScannedOrgLabel(
    viewModel: EventManagerViewModel?,
    orgId: String,
    lightOnColoredBackground: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (viewModel == null || !viewModel.isFirebaseAllOrgsMode() || orgId.isBlank()) return

    val textColor = if (lightOnColoredBackground) {
        Color.White.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OrgColorDot(orgId = orgId, viewModel = viewModel, size = 10.dp)
        Text(
            text = stringResource(Res.string.billeterie_scanner_scanned_org, orgId),
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
        )
    }
}

@Composable
fun BilleterieScanResultOverlay(
    result: BilleterieScanResult,
    ticketConfirmed: Boolean,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    onConfirmEntry: (Job, Int) -> Unit,
    onScanNext: () -> Unit,
    onCloseToMenu: () -> Unit,
    viewModel: EventManagerViewModel? = null,
    onValidateTemporaryGuest: (Guest) -> Unit = {},
    liveJobs: List<Job> = emptyList(),
    onConfirmFriendEntry: (Job, Int) -> Unit = { _, _ -> },
) {
    val platformContext = com.eventmanager.app.platform.LocalPlatformContext.current
    val autoReturn = remember(platformContext) {
        com.eventmanager.app.data.sync.settingsManagerFor(platformContext).getBilleterieAutoReturnSeconds()
    }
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
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilleterieDuplicateUidPickerDialog(
    matches: List<NfcUidMatchOption>,
    viewModel: com.eventmanager.app.ui.viewmodel.EventManagerViewModel,
    onSelect: (ScannerMatch) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.nfc_uid_multiple_matches_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                matches.forEach { option ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelect(option.match) },
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val orgId = when (val match = option.match) {
                                    is ScannerMatch.VolunteerMatch -> match.volunteer.firebaseOrgId
                                    is ScannerMatch.GuestMatch -> match.guest.firebaseOrgId
                                }
                                if (orgId.isNotBlank()) {
                                    com.eventmanager.app.ui.components.OrgColorDot(
                                        orgId = orgId,
                                        viewModel = viewModel,
                                        size = 10.dp,
                                    )
                                }
                                Text(
                                    option.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                option.typeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        },
    )
}

@Composable
fun buildBilleterieScannerPerkTexts(benefit: Benefit, excludeFreeEntry: Boolean): List<String> =
    listOfNotNull(
        entryPerkText(benefit, includeFreeEntry = !excludeFreeEntry),
        if (benefit.drinkTokens > 0) stringResource(Res.string.drink_tokens, benefit.drinkTokens) else null,
        if (benefit.barDiscount > 0) stringResource(Res.string.bar_discount, benefit.barDiscount) else null,
        if (benefit.extraordinaryBenefits) stringResource(Res.string.extraordinary_benefits) else null,
    )
