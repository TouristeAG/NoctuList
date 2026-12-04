package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ReportProblem
import com.eventmanager.app.data.cloakroom.formatCloakroomNumbers
import com.eventmanager.app.data.cloakroom.CloakroomCardState
import com.eventmanager.app.data.cloakroom.state
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CreditCardOff
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomInventory
import com.eventmanager.app.data.cloakroom.CloakroomInventoryAnomaly
import com.eventmanager.app.data.cloakroom.CloakroomInventoryCalc
import com.eventmanager.app.data.cloakroom.CloakroomInventorySummary
import com.eventmanager.app.data.cloakroom.CloakroomScanResolver
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.CloakroomVerdict
import com.eventmanager.app.data.cloakroom.forVenue
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.playCloakroomScanFeedback
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cloakroom_card_ambiguous
import com.eventmanager.app.resources.cloakroom_card_deactivated
import com.eventmanager.app.resources.cloakroom_card_other_venue
import com.eventmanager.app.resources.cloakroom_card_reported_lost
import com.eventmanager.app.resources.cloakroom_card_unknown
import com.eventmanager.app.resources.cloakroom_inventory
import com.eventmanager.app.resources.cloakroom_inventory_finish
import com.eventmanager.app.resources.cloakroom_finish
import com.eventmanager.app.resources.cloakroom_inventory_finish_confirm
import com.eventmanager.app.resources.cloakroom_inventory_finish_without
import com.eventmanager.app.resources.cloakroom_inventory_lost_comment
import com.eventmanager.app.resources.cloakroom_inventory_not_scanned
import com.eventmanager.app.resources.cloakroom_report_lost_confirm
import com.eventmanager.app.resources.cloakroom_report_lost_many
import com.eventmanager.app.resources.cloakroom_inventory_hint
import com.eventmanager.app.resources.cloakroom_inventory_lost_or_empty
import com.eventmanager.app.resources.cloakroom_inventory_missing
import com.eventmanager.app.resources.cloakroom_inventory_progress
import com.eventmanager.app.resources.cloakroom_inventory_unexpected
import com.eventmanager.app.resources.setup_back
import com.eventmanager.app.ui.utils.getResponsiveCardElevation
import com.eventmanager.app.ui.platform.NfcUidListenerEffect
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.datetime.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** How long the result of a scan stays at the top of the inventory. */
private const val INVENTORY_BANNER_VISIBLE_MS = 1_500L

/**
 * Scans every card of [venue] and lists what is missing. The inventory is kept on the device
 * until it is finished. Nothing is ever written to a card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloakroomInventoryScreen(
    viewModel: EventManagerViewModel,
    venue: CloakroomVenueRef,
    onBack: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val allCards by viewModel.cloakroomCards.collectAsState()
    val venueCards = remember(allCards, venue) { allCards.forVenue(venue) }

    var inventory by remember(venue) {
        val saved = CloakroomInventoryCalc.decode(settingsManager.getCloakroomInventoryJson())
        mutableStateOf(
            saved?.takeIf { it.orgId == venue.orgId && it.venueName == venue.venueName }
                ?: CloakroomInventory(orgId = venue.orgId, venueName = venue.venueName),
        )
    }
    var banner by remember { mutableStateOf<Pair<Int, CloakroomVerdict>?>(null) }
    var scanCounter by remember { mutableStateOf(0) }
    var confirmFinish by remember { mutableStateOf(false) }

    // The NFC callback may outlive a recomposition: always resolve against the latest cards and venue.
    val currentCards by rememberUpdatedState(allCards)
    val currentVenue by rememberUpdatedState(venue)
    NfcUidListenerEffect(
        platformContext = platformContext,
        enabled = !confirmFinish,
        onUidRead = { uid ->
            val verdict = CloakroomScanResolver.resolve(currentCards, currentVenue.orgId, currentVenue.venueName, uid)
            val updated = CloakroomInventoryCalc.record(inventory, verdict, uid, Clock.System.now().toEpochMilliseconds())
            inventory = updated
            settingsManager.saveCloakroomInventoryJson(CloakroomInventoryCalc.encode(updated))
            scanCounter += 1
            banner = scanCounter to verdict
            playCloakroomScanFeedback(
                context = platformContext,
                accepted = verdict is CloakroomVerdict.Valid,
                sound = settingsManager.isCloakroomSoundEnabled(),
                vibrate = settingsManager.isCloakroomVibrationEnabled(),
            )
        },
        preferFullUid = true,
    )

    val shownCounter = banner?.first
    LaunchedEffect(shownCounter) {
        if (shownCounter == null) return@LaunchedEffect
        delay(INVENTORY_BANNER_VISIBLE_MS)
        if (banner?.first == shownCounter) banner = null
    }

    val summary = CloakroomInventoryCalc.summary(inventory, venueCards)
    val anomalyLines = inventory.anomalies.map { anomaly ->
        val label = anomalyLabel(anomaly, allCards, venue)
        if (anomaly.number != null) "${anomaly.number} · $label" else label
    }

    CloakroomInventoryContent(
        venueName = venue.venueName,
        summary = summary,
        anomalyLines = anomalyLines,
        lastScan = banner?.second,
        onFinish = { confirmFinish = true },
        onBack = onBack,
    )

    val finish = {
        settingsManager.saveCloakroomInventoryJson("")
        confirmFinish = false
        onBack()
    }
    if (confirmFinish && summary.missing.isEmpty()) {
        CloakroomConfirmDialog(
            title = stringResource(Res.string.cloakroom_inventory_finish),
            message = stringResource(Res.string.cloakroom_inventory_finish_confirm),
            confirmLabel = stringResource(Res.string.cloakroom_finish),
            confirmIcon = Icons.Default.Done,
            onConfirm = finish,
            onDismiss = { confirmFinish = false },
        )
    } else if (confirmFinish) {
        val lostComment = stringResource(Res.string.cloakroom_inventory_lost_comment)
        CloakroomInventoryFinishDialog(
            missing = summary.missing,
            onDeclareLost = {
                val missing = summary.missing.toSet()
                viewModel.declareCloakroomCardsLost(
                    venueCards.filter { it.state == CloakroomCardState.ACTIVE && it.number in missing },
                    lostComment,
                )
                finish()
            },
            onFinishOnly = finish,
            onDismiss = { confirmFinish = false },
        )
    }
}

/**
 * Asked when the inventory ends with cards that were never scanned: report them all lost at once,
 * or finish and leave them as they are. Closing the dialog goes back to the inventory.
 */
@Composable
internal fun CloakroomInventoryFinishDialog(
    missing: List<Int>,
    onDeclareLost: () -> Unit,
    onFinishOnly: () -> Unit,
    onDismiss: () -> Unit,
) {
    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_inventory_finish),
        onDismiss = onDismiss,
        desktopMaxWidth = 440.dp,
    ) {
        Text(
            stringResource(Res.string.cloakroom_inventory_not_scanned, missing.size, formatCloakroomNumbers(missing)),
            style = MaterialTheme.typography.bodyLarge,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDeclareLost, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (missing.size > 1) {
                        stringResource(Res.string.cloakroom_report_lost_many, missing.size)
                    } else {
                        stringResource(Res.string.cloakroom_report_lost_confirm)
                    },
                )
            }
            OutlinedButton(onClick = onFinishOnly, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(Res.string.cloakroom_inventory_finish_without))
            }
        }
    }
}

/** The inventory page without its scanner: progress first, then what is still missing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloakroomInventoryContent(
    venueName: String,
    summary: CloakroomInventorySummary,
    anomalyLines: List<String>,
    lastScan: CloakroomVerdict?,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(Res.string.cloakroom_inventory), fontWeight = FontWeight.Bold)
                        Text(
                            venueName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.setup_back))
                    }
                },
            )
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                Button(
                    onClick = onFinish,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 16.dp),
                ) {
                    Icon(Icons.Default.Done, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.cloakroom_inventory_finish), fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                InventoryProgressCard(summary = summary, lastScan = lastScan)
                if (summary.missing.isNotEmpty()) {
                    InventoryNumberSection(
                        title = stringResource(Res.string.cloakroom_inventory_missing),
                        icon = Icons.Default.Search,
                        numbers = summary.missing,
                    )
                }
                val lostOrEmpty = (summary.lost + summary.empty).sorted()
                if (lostOrEmpty.isNotEmpty()) {
                    InventoryNumberSection(
                        title = stringResource(Res.string.cloakroom_inventory_lost_or_empty),
                        icon = Icons.Default.CreditCardOff,
                        numbers = lostOrEmpty,
                    )
                }
                if (anomalyLines.isNotEmpty()) {
                    InventorySection(
                        title = stringResource(Res.string.cloakroom_inventory_unexpected),
                        icon = Icons.Default.Warning,
                        count = anomalyLines.size,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            anomalyLines.forEach { line ->
                                Text(line, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryProgressCard(summary: CloakroomInventorySummary, lastScan: CloakroomVerdict?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = getResponsiveCardElevation()),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.cloakroom_inventory_progress, summary.scanned, summary.expected),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            LinearProgressIndicator(
                progress = { if (summary.expected > 0) summary.scanned.toFloat() / summary.expected else 0f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
            // The last scan and the hint share one slot, so the page never jumps between scans.
            Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.CenterStart) {
                if (lastScan != null) {
                    InventoryBanner(lastScan)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Default.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(Res.string.cloakroom_inventory_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InventorySection(
    title: String,
    icon: ImageVector,
    count: Int,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = getResponsiveCardElevation()),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryNumberSection(title: String, icon: ImageVector, numbers: List<Int>) {
    InventorySection(title = title, icon = icon, count = numbers.size) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            numbers.forEach { number ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** Result of the last scan: green only for a valid card, same colours as the scan screen. */
@Composable
private fun InventoryBanner(verdict: CloakroomVerdict) {
    val number = when (verdict) {
        is CloakroomVerdict.Valid -> verdict.card.number
        is CloakroomVerdict.Lost -> verdict.card.number
        is CloakroomVerdict.Deactivated -> verdict.card.number
        is CloakroomVerdict.OtherVenue -> verdict.card.number
        CloakroomVerdict.Unknown, CloakroomVerdict.Ambiguous -> null
    }
    val message = when (verdict) {
        is CloakroomVerdict.Valid -> null
        is CloakroomVerdict.Lost -> stringResource(Res.string.cloakroom_card_reported_lost)
        is CloakroomVerdict.Deactivated -> stringResource(Res.string.cloakroom_card_deactivated)
        is CloakroomVerdict.OtherVenue -> stringResource(Res.string.cloakroom_card_other_venue, verdict.card.venueName)
        CloakroomVerdict.Unknown -> stringResource(Res.string.cloakroom_card_unknown)
        CloakroomVerdict.Ambiguous -> stringResource(Res.string.cloakroom_card_ambiguous)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(cloakroomVerdictColor(verdict), RoundedCornerShape(14.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (number != null) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        if (message != null) {
            Text(message, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

@Composable
private fun anomalyLabel(
    anomaly: CloakroomInventoryAnomaly,
    allCards: List<com.eventmanager.app.data.models.CloakroomCard>,
    venue: CloakroomVenueRef,
): String = when (anomaly.kind) {
    "LOST" -> stringResource(Res.string.cloakroom_card_reported_lost)
    "DEACTIVATED" -> stringResource(Res.string.cloakroom_card_deactivated)
    "OTHER_VENUE" -> {
        val other = CloakroomScanResolver.resolve(allCards, venue.orgId, venue.venueName, anomaly.uid)
        if (other is CloakroomVerdict.OtherVenue) {
            stringResource(Res.string.cloakroom_card_other_venue, other.card.venueName)
        } else {
            stringResource(Res.string.cloakroom_card_unknown)
        }
    }
    "AMBIGUOUS" -> stringResource(Res.string.cloakroom_card_ambiguous)
    else -> stringResource(Res.string.cloakroom_card_unknown)
}
