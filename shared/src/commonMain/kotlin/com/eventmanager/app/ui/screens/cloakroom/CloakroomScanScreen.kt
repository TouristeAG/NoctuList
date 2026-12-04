package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomScanResolver
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.CloakroomVerdict
import com.eventmanager.app.data.cloakroom.forVenue
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.NfcInputAvailability
import com.eventmanager.app.platform.createCardReaderService
import com.eventmanager.app.platform.playCloakroomScanFeedback
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.announcement_button_label
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.cloakroom_lost_card_button
import com.eventmanager.app.resources.cloakroom_mode
import com.eventmanager.app.resources.cloakroom_no_cards_for_venue
import com.eventmanager.app.resources.cloakroom_present_card
import com.eventmanager.app.resources.cloakroom_reactivate
import com.eventmanager.app.resources.cloakroom_reactivate_confirm
import com.eventmanager.app.resources.nfc_disabled_enable
import com.eventmanager.app.resources.pos_reader_not_connected
import com.eventmanager.app.resources.pos_title
import com.eventmanager.app.resources.settings_title
import com.eventmanager.app.resources.usb_reader_not_connected
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.platform.NfcUidListenerEffect
import com.eventmanager.app.ui.screens.ScannerDark
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/** How long a scan result stays on screen before the screen goes back to waiting. */
const val CLOAKROOM_RESULT_VISIBLE_MS = 10_000L

private const val COUNTDOWN_TICK_MS = 32L
private val ReaderErrorOnDark = Color(0xFFFF8A80)

/**
 * Coat pickup: every scanned card shows at once whether it is the active card of its number
 * for [venue]. No tap is ever needed between two scans.
 */
@Composable
fun CloakroomScanScreen(
    viewModel: EventManagerViewModel,
    venue: CloakroomVenueRef,
    showPosButton: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPos: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val allCards by viewModel.cloakroomCards.collectAsState()
    val venueCards = remember(allCards, venue) { allCards.forVenue(venue) }
    val announcementsSendEnabled by viewModel.announcementsBilleterieSendEnabled.collectAsState()

    /** The scan counter and its verdict; the counter restarts the animation and the countdown. */
    var display by remember { mutableStateOf<Pair<Int, CloakroomVerdict>?>(null) }
    var scanCounter by remember { mutableIntStateOf(0) }
    var showLostDialog by remember { mutableStateOf(false) }
    var reactivateTarget by remember { mutableStateOf<CloakroomCard?>(null) }
    val dialogOpen = showLostDialog || reactivateTarget != null

    var readerStatus by remember { mutableStateOf<String?>(null) }
    val cardReader = remember(platformContext) { createCardReaderService(platformContext) }
    var nfcAvailability by remember { mutableStateOf(cardReader.getNfcInputAvailability()) }
    LaunchedEffect(platformContext) {
        while (true) {
            nfcAvailability = withContext(Dispatchers.IO) {
                cardReader.refreshConnectionState()
                cardReader.getNfcInputAvailability()
            }
            delay(800)
        }
    }

    // The NFC callback may outlive a recomposition: always resolve against the latest cards and venue.
    val currentCards by rememberUpdatedState(allCards)
    val currentVenue by rememberUpdatedState(venue)
    NfcUidListenerEffect(
        platformContext = platformContext,
        enabled = !dialogOpen,
        onUidRead = { uid ->
            val verdict = CloakroomScanResolver.resolve(currentCards, currentVenue.orgId, currentVenue.venueName, uid)
            scanCounter += 1
            display = scanCounter to verdict
            playCloakroomScanFeedback(
                context = platformContext,
                accepted = verdict is CloakroomVerdict.Valid,
                sound = settingsManager.isCloakroomSoundEnabled(),
                vibrate = settingsManager.isCloakroomVibrationEnabled(),
            )
        },
        onScanStatus = { readerStatus = it },
        preferFullUid = true,
    )

    // Time the result has been visible; reset by every scan, frozen while a dialog is open.
    val shownCounter = display?.first
    val elapsedMs = remember(shownCounter) { mutableLongStateOf(0L) }
    LaunchedEffect(shownCounter, dialogOpen) {
        if (shownCounter == null || dialogOpen) return@LaunchedEffect
        val base = elapsedMs.longValue
        val mark = TimeSource.Monotonic.markNow()
        while (elapsedMs.longValue < CLOAKROOM_RESULT_VISIBLE_MS) {
            delay(COUNTDOWN_TICK_MS)
            elapsedMs.longValue = base + mark.elapsedNow().inWholeMilliseconds
        }
        // A scan may land before this coroutine is cancelled: never clear a newer result.
        if (display?.first == shownCounter) display = null
    }

    val shown = display
    val background = shown?.let { cloakroomVerdictColor(it.second) } ?: ScannerDark

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
    ) {
        CloakroomTopBar(
            venueName = venue.venueName,
            onBack = onBack,
            onOpenSettings = onOpenSettings,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (shown != null) {
                key(shown.first) {
                    CloakroomResultContent(
                        verdict = shown.second,
                        onReactivate = { reactivateTarget = it },
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { display = null },
                    )
                }
            } else {
                CloakroomWaitingContent(
                    hasCards = venueCards.isNotEmpty(),
                    nfcAvailability = nfcAvailability,
                    readerStatus = readerStatus,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CloakroomBarButton(
                label = stringResource(Res.string.cloakroom_lost_card_button),
                onClick = { showLostDialog = true },
            )
            Spacer(Modifier.weight(1f))
            if (announcementsSendEnabled) {
                Surface(
                    onClick = { viewModel.openSendAnnouncementDialog() },
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Campaign,
                            contentDescription = stringResource(Res.string.announcement_button_label),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            if (showPosButton) {
                CloakroomBarButton(
                    label = stringResource(Res.string.pos_title),
                    icon = Icons.Default.PointOfSale,
                    onClick = onOpenPos,
                )
            }
        }

        val progress = if (shown != null) {
            1f - (elapsedMs.longValue.toFloat() / CLOAKROOM_RESULT_VISIBLE_MS).coerceIn(0f, 1f)
        } else {
            0f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            if (progress > 0f) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(Color.White.copy(alpha = 0.7f)),
                )
            }
        }
    }

    if (showLostDialog) {
        CloakroomLostCardDialog(
            venueCards = venueCards,
            onDeclare = { card, comment ->
                viewModel.declareCloakroomCardLost(card, comment)
                showLostDialog = false
                // A green result for this card must not come back once it is declared lost.
                val verdict = display?.second
                if (verdict is CloakroomVerdict.Valid && verdict.card.id == card.id) display = null
            },
            onReactivate = { reactivateTarget = it },
            onDismiss = { showLostDialog = false },
        )
    }

    reactivateTarget?.let { card ->
        AlertDialog(
            onDismissRequest = { reactivateTarget = null },
            text = { Text(stringResource(Res.string.cloakroom_reactivate_confirm, card.number)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelCloakroomLoss(card)
                        reactivateTarget = null
                        // The lost verdict on screen no longer holds once the card is active again.
                        val verdict = display?.second
                        if (verdict is CloakroomVerdict.Lost && verdict.card.id == card.id) display = null
                    },
                ) { Text(stringResource(Res.string.cloakroom_reactivate)) }
            },
            dismissButton = {
                TextButton(onClick = { reactivateTarget = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun CloakroomTopBar(
    venueName: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(Res.string.back),
                tint = Color.White,
            )
        }
        Text(
            text = "${stringResource(Res.string.cloakroom_mode)} · $venueName",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        KeepScreenAwakeToggle(KeepAwakeSpace.Cloakroom, contentColor = Color.White)
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Default.Settings,
                contentDescription = stringResource(Res.string.settings_title),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun CloakroomWaitingContent(
    hasCards: Boolean,
    nfcAvailability: NfcInputAvailability,
    readerStatus: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.Nfc,
            contentDescription = null,
            modifier = Modifier.size(96.dp),
            tint = Color.White.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(24.dp))
        if (hasCards) {
            Text(
                stringResource(Res.string.cloakroom_present_card),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                stringResource(Res.string.cloakroom_no_cards_for_venue),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 560.dp),
            )
        }
        CloakroomReaderStatus(nfcAvailability = nfcAvailability, readerStatus = readerStatus)
    }
}

/** Reader problems with the POS wording; nothing while the reader is ready. */
@Composable
private fun CloakroomReaderStatus(nfcAvailability: NfcInputAvailability, readerStatus: String?) {
    val title: String?
    val detail: String
    when (nfcAvailability) {
        NfcInputAvailability.ExternalReader,
        NfcInputAvailability.BuiltIn -> return
        NfcInputAvailability.BuiltInDisabled -> {
            title = null
            detail = stringResource(Res.string.nfc_disabled_enable)
        }
        NfcInputAvailability.Unavailable -> {
            title = stringResource(Res.string.pos_reader_not_connected)
            detail = readerStatus?.takeIf { it.isNotBlank() }
                ?: stringResource(Res.string.usb_reader_not_connected)
        }
    }
    Spacer(Modifier.height(20.dp))
    if (title != null) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ReaderErrorOnDark,
            textAlign = TextAlign.Center,
        )
    }
    Text(
        detail,
        style = MaterialTheme.typography.bodyMedium,
        color = ReaderErrorOnDark,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 480.dp),
    )
}

@Composable
private fun CloakroomBarButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.16f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}
