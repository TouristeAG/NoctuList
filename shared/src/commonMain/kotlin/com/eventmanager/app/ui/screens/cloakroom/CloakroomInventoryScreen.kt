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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomInventory
import com.eventmanager.app.data.cloakroom.CloakroomInventoryAnomaly
import com.eventmanager.app.data.cloakroom.CloakroomInventoryCalc
import com.eventmanager.app.data.cloakroom.CloakroomScanResolver
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.CloakroomVerdict
import com.eventmanager.app.data.cloakroom.forVenue
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.playCloakroomScanFeedback
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.cloakroom_card_ambiguous
import com.eventmanager.app.resources.cloakroom_card_deactivated
import com.eventmanager.app.resources.cloakroom_card_other_venue
import com.eventmanager.app.resources.cloakroom_card_reported_lost
import com.eventmanager.app.resources.cloakroom_card_unknown
import com.eventmanager.app.resources.cloakroom_inventory
import com.eventmanager.app.resources.cloakroom_inventory_finish
import com.eventmanager.app.resources.cloakroom_inventory_finish_confirm
import com.eventmanager.app.resources.cloakroom_inventory_lost_or_empty
import com.eventmanager.app.resources.cloakroom_inventory_missing
import com.eventmanager.app.resources.cloakroom_inventory_progress
import com.eventmanager.app.resources.cloakroom_inventory_unexpected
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

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
                Text(
                    "${stringResource(Res.string.cloakroom_inventory)} · ${venue.venueName}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp)) {
                banner?.let { InventoryBanner(it.second) }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(Res.string.cloakroom_inventory_progress, summary.scanned, summary.expected),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                if (summary.missing.isNotEmpty()) {
                    InventoryNumberSection(stringResource(Res.string.cloakroom_inventory_missing), summary.missing)
                }
                val lostOrEmpty = (summary.lost + summary.empty).sorted()
                if (lostOrEmpty.isNotEmpty()) {
                    InventoryNumberSection(stringResource(Res.string.cloakroom_inventory_lost_or_empty), lostOrEmpty)
                }
                if (inventory.anomalies.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.cloakroom_inventory_unexpected),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    inventory.anomalies.forEach { anomaly ->
                        val label = anomalyLabel(anomaly, allCards, venue)
                        Text(
                            if (anomaly.number != null) "${anomaly.number} · $label" else label,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            Button(
                onClick = { confirmFinish = true },
                modifier = Modifier.fillMaxWidth().padding(16.dp).widthIn(max = 560.dp),
            ) { Text(stringResource(Res.string.cloakroom_inventory_finish)) }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            text = { Text(stringResource(Res.string.cloakroom_inventory_finish_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        settingsManager.saveCloakroomInventoryJson("")
                        confirmFinish = false
                        onBack()
                    },
                ) { Text(stringResource(Res.string.cloakroom_inventory_finish)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryNumberSection(title: String, numbers: List<Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            numbers.forEach { number ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.titleMedium,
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
