package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.utils.entryPerkText
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.KeepAwakeSpace
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.sp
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
    /** [previousEntryAt]: when this person already came in tonight (entries record), else null. */
    data class FreeEntry(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val perkTexts: List<String> = emptyList(),
        val previousEntryAt: Long? = null,
    ) : BilleterieScanResult()

    /** [previousEntryAt]: when this volunteer already came in tonight (entries record), else null. */
    data class TicketsAvailable(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val volunteerJobs: List<Job>,
        val previousEntryAt: Long? = null,
    ) : BilleterieScanResult()

    data class NoEntry(
        val volunteer: Volunteer,
        val benefitStatus: VolunteerBenefitStatus,
        val perkTexts: List<String> = emptyList(),
    ) : BilleterieScanResult()

    /** [previousEntryAt]: when this guest already came in tonight (entries record), else null. */
    data class GuestFound(val guest: Guest, val previousEntryAt: Long? = null) : BilleterieScanResult()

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
 * The scanner on phones and tablets (V3PhoneScanner board), in the app theme: the camera card,
 * the NFC card and the name search at the bottom. Tablets put the camera and NFC cards side by
 * side like the desktop. Choosing a name opens that person's fiche in the Guest List.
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
    val cameraOn = cameraEnabled && hasCameraPermission && cameraAvailable

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            val wide = maxWidth >= 840.dp
            val idle: @Composable BoxScope.() -> Unit = {
                when {
                    !cameraEnabled -> ScannerCameraIdle(stringResource(Res.string.billeterie_scanner_tap_to_activate))
                    else -> ScannerCameraIdle(stringResource(Res.string.camera_permission_title)) {
                        Button(onClick = onRequestCameraPermission) { Text(stringResource(Res.string.grant_permission)) }
                    }
                }
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (wide) 24.dp else 16.dp, vertical = if (wide) 16.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp),
            ) {
                ScannerScreenHeader(onBack = onBack, tempIn = tonight.temporaryEntered, tempTotal = tonight.temporaryTotal, compact = !wide) {
                    if (viewModel != null) {
                        com.eventmanager.app.ui.components.announcements.SpaceAnnouncementBell(viewModel, com.eventmanager.app.data.announcements.AnnouncementSpace.TICKETING, size = 44.dp, container = com.eventmanager.app.ui.screens.billetterie.billeterieHomeCardColor())
                    }
                    if (viewModel != null) FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.TopBarBeforeSync)
                    KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie)
                }
                if (wide) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        ScannerCameraCard(
                            title = stringResource(Res.string.billetterie_camera),
                            cameraOn = cameraOn,
                            onToggle = onToggleCamera,
                            modifier = Modifier.weight(1.1f).fillMaxHeight(),
                            buttonBelow = false,
                            idle = idle,
                            preview = { cameraPreview() },
                        )
                        if (showNfcStrip) {
                            ScannerNfcCard(
                                connected = true,
                                busy = externalReaderBusy,
                                readerLabel = "",
                                modifier = Modifier.weight(0.9f).fillMaxHeight(),
                                footer = nfcStatusFooter,
                            )
                        }
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScannerCameraCard(
                            title = stringResource(Res.string.billetterie_camera),
                            cameraOn = cameraOn,
                            onToggle = onToggleCamera,
                            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                            previewHeight = 330.dp,
                            buttonBelow = false,
                            idle = idle,
                            preview = { cameraPreview() },
                        )
                        if (showNfcStrip) {
                            ScannerNfcCard(
                                connected = true,
                                busy = externalReaderBusy,
                                readerLabel = "",
                                compact = true,
                                compactTitle = stringResource(Res.string.billetterie_nfc_active),
                                compactHint = stringResource(Res.string.billetterie_nfc_hint),
                                footer = nfcStatusFooter,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                errorMessage?.let { ScannerErrorLine(it) }
                ScannerSearchBar(
                    query = query,
                    onQuery = { query = it },
                    hits = hits,
                    onPick = pick,
                    pill = !wide,
                )
            }
        }
    }
}

/** "Faire une annonce" on the dark scanner. */
@Composable
fun ScannerAnnounceButton(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(VerdictColors.ScannerCard)
            .border(1.dp, VerdictColors.ScannerLine, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.announcement_button_label), fontWeight = FontWeight.SemiBold, color = Color.White)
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
    onLetInAgain: ((Volunteer) -> Unit)? = null,
    /** Records one +1 of the allowed +n of the person let in; null hides it. */
    onPlusOne: ((com.eventmanager.app.data.models.Guest?, com.eventmanager.app.data.models.Volunteer?) -> Unit)? = null,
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
        onLetInAgain = onLetInAgain,
        onPlusOne = onPlusOne,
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
