package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreditCardOff
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.eventmanager.app.resources.billetterie_nfc_active
import com.eventmanager.app.resources.billetterie_reader_connected
import com.eventmanager.app.resources.cloakroom_lost_card_button
import com.eventmanager.app.resources.cloakroom_mode
import com.eventmanager.app.resources.cloakroom_nfc_off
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
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.platform.NfcUidListenerEffect
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/** How long a scan result stays on screen before the screen goes back to waiting. */
const val CLOAKROOM_RESULT_VISIBLE_MS = 10_000L

private const val COUNTDOWN_TICK_MS = 32L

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
    venueOptions: List<CloakroomVenueRef>,
    venueLabel: (CloakroomVenueRef) -> String,
    onPickVenue: (CloakroomVenueRef) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val allCards by viewModel.cloakroomCards.collectAsState()
    val venueCards = remember(allCards, venue) { allCards.forVenue(venue) }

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
    val progress = if (shown != null) {
        1f - (elapsedMs.longValue.toFloat() / CLOAKROOM_RESULT_VISIBLE_MS).coerceIn(0f, 1f)
    } else {
        0f
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phone = maxWidth < CloakroomPhoneMaxWidth
        val wide = maxWidth >= CloakroomWideMinWidth
        val buttonSize = if (phone) 40.dp else 44.dp
        val sidePadding = if (phone) 16.dp else 24.dp
        // A result colours the whole screen, as before the redesign; the header and buttons stay on top.
        if (shown != null) {
            Box(Modifier.fillMaxSize().background(cloakroomVerdictColor(shown.second)))
        }
        Column(Modifier.fillMaxSize()) {
            val bell: @Composable () -> Unit = {
                com.eventmanager.app.ui.components.announcements.SpaceAnnouncementBell(
                    viewModel,
                    com.eventmanager.app.data.announcements.AnnouncementSpace.CLOAKROOM,
                    size = buttonSize,
                    container = adminCardColor(),
                    content = MaterialTheme.colorScheme.onSurface,
                    border = adminBorderColor(),
                )
            }
            val chip: @Composable (Modifier) -> Unit = { modifier ->
                CloakroomVenueSelector(venueOptions, venue, venueLabel, onPickVenue, phone = phone, modifier = modifier)
            }
            val reader: @Composable () -> Unit = { CloakroomReaderPill(nfcAvailability, height = if (phone) 38.dp else 40.dp) }
            val title: @Composable () -> Unit = {
                Text(
                    stringResource(Res.string.cloakroom_mode),
                    style = if (phone) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = if (shown != null) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp).semantics { heading() },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = if (phone) 12.dp else 24.dp, end = sidePadding, top = if (phone) 10.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (phone) 8.dp else 12.dp),
            ) {
                CloakroomRoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onBack, size = buttonSize)
                title()
                if (wide) chip(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                if (wide) reader()
                KeepScreenAwakeToggle(KeepAwakeSpace.Cloakroom)
                bell()
                CloakroomRoundButton(Icons.Default.Settings, stringResource(Res.string.settings_title), onOpenSettings, size = buttonSize)
            }
            if (!wide) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = sidePadding).padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chip(Modifier.weight(1f))
                    reader()
                }
            }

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
                        ringDiameter = when {
                            phone -> 180.dp
                            wide -> 240.dp
                            else -> 260.dp
                        },
                        phone = phone,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = sidePadding, end = sidePadding, bottom = if (phone) 16.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 12.dp),
            ) {
                val barHeight = if (phone) 52.dp else 48.dp
                CloakroomPillButton(
                    text = stringResource(Res.string.cloakroom_lost_card_button),
                    icon = Icons.Default.CreditCardOff,
                    onClick = { showLostDialog = true },
                    height = barHeight,
                    modifier = if (phone) Modifier.weight(1f) else Modifier,
                )
                if (!phone) Spacer(Modifier.weight(1f))
                if (showPosButton) {
                    CloakroomPillButton(
                        text = stringResource(Res.string.pos_title),
                        icon = Icons.Default.PointOfSale,
                        onClick = onOpenPos,
                        height = barHeight,
                        modifier = if (phone) Modifier.weight(1f) else Modifier,
                    )
                }
            }
        }
        // Time left before the result goes away.
        if (progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .background(Color.White.copy(alpha = 0.7f)),
            )
        }
    }

    if (showLostDialog) {
        CloakroomLostCardDialog(
            venueCards = venueCards,
            onDeclare = { cards, comment ->
                viewModel.declareCloakroomCardsLost(cards, comment)
                showLostDialog = false
                // A green result for one of these cards must not come back once it is declared lost.
                val verdict = display?.second
                if (verdict is CloakroomVerdict.Valid && cards.any { it.id == verdict.card.id }) display = null
            },
            onReactivate = { reactivateTarget = it },
            onDismiss = { showLostDialog = false },
        )
    }

    reactivateTarget?.let { card ->
        CloakroomConfirmDialog(
            title = stringResource(Res.string.cloakroom_reactivate),
            message = stringResource(Res.string.cloakroom_reactivate_confirm, card.number),
            confirmLabel = stringResource(Res.string.cloakroom_reactivate),
            onConfirm = {
                viewModel.cancelCloakroomLoss(card)
                reactivateTarget = null
                // The lost verdict on screen no longer holds once the card is active again.
                val verdict = display?.second
                if (verdict is CloakroomVerdict.Lost && verdict.card.id == card.id) display = null
            },
            onDismiss = { reactivateTarget = null },
        )
    }
}

@Composable
private fun CloakroomWaitingContent(
    hasCards: Boolean,
    nfcAvailability: NfcInputAvailability,
    readerStatus: String?,
    ringDiameter: Dp,
    phone: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (phone) 20.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CloakroomNfcRing(ringDiameter)
        Spacer(Modifier.height(if (phone) 16.dp else 22.dp))
        if (hasCards) {
            Text(
                stringResource(Res.string.cloakroom_present_card),
                style = if (phone) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                stringResource(Res.string.cloakroom_no_cards_for_venue),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp),
            )
        }
        CloakroomReaderStatus(nfcAvailability = nfcAvailability, readerStatus = readerStatus)
    }
}

/** Reader state in the header: ready, or what is wrong in a few words. */
@Composable
private fun CloakroomReaderPill(nfcAvailability: NfcInputAvailability, height: Dp) {
    val (label, ok) = when (nfcAvailability) {
        NfcInputAvailability.ExternalReader -> stringResource(Res.string.billetterie_reader_connected) to true
        NfcInputAvailability.BuiltIn -> stringResource(Res.string.billetterie_nfc_active) to true
        NfcInputAvailability.BuiltInDisabled -> stringResource(Res.string.cloakroom_nfc_off) to false
        NfcInputAvailability.Unavailable -> stringResource(Res.string.pos_reader_not_connected) to false
    }
    CloakroomStatusPill(label = label, ok = ok, okDot = positiveColor(), height = height)
}

/** What to do about a reader problem, under the waiting message; nothing while the reader is ready. */
@Composable
private fun CloakroomReaderStatus(nfcAvailability: NfcInputAvailability, readerStatus: String?) {
    val detail = when (nfcAvailability) {
        NfcInputAvailability.ExternalReader,
        NfcInputAvailability.BuiltIn -> return
        NfcInputAvailability.BuiltInDisabled -> stringResource(Res.string.nfc_disabled_enable)
        NfcInputAvailability.Unavailable -> readerStatus?.takeIf { it.isNotBlank() }
            ?: stringResource(Res.string.usb_reader_not_connected)
    }
    Spacer(Modifier.height(16.dp))
    Text(
        detail,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 480.dp),
    )
}
