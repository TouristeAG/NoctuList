package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import com.eventmanager.app.resources.cloakroom_inventory_of
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.animatedProgress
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
import androidx.compose.material.icons.filled.ReportProblem
import com.eventmanager.app.data.cloakroom.formatCloakroomNumbers
import com.eventmanager.app.data.cloakroom.CloakroomCardState
import com.eventmanager.app.data.cloakroom.state
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.font.FontWeight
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
    val anomalyLines = inventory.anomalies.map { anomaly ->
        CloakroomAnomalyLine(number = anomaly.number, label = anomalyLabel(anomaly, allCards, venue))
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

/** A card scanned during the inventory that is not one of the venue's active cards. */
internal data class CloakroomAnomalyLine(val number: Int?, val label: String)

private enum class NumberTone { Missing, Unexpected, Neutral }

/** The inventory page without its scanner: progress first, then what is still missing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CloakroomInventoryContent(
    venueName: String,
    summary: CloakroomInventorySummary,
    anomalyLines: List<CloakroomAnomalyLine>,
    lastScan: CloakroomVerdict?,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phone = maxWidth < CloakroomPhoneMaxWidth
        Column(Modifier.fillMaxSize()) {
            CloakroomPageHeader(
                title = stringResource(Res.string.cloakroom_inventory),
                onBack = onBack,
                phone = phone,
                subtitle = if (phone) venueName else null,
                trailing = { if (!phone) CloakroomVenueChip(venueName, onClick = null, modifier = Modifier.widthIn(max = 320.dp)) },
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = if (phone) 16.dp else 24.dp, end = if (phone) 16.dp else 24.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(if (phone) 12.dp else 16.dp),
                ) {
                    InventoryProgressCard(summary = summary, lastScan = lastScan, phone = phone, onFinish = if (phone) null else onFinish)

                    val missing: (@Composable (Modifier) -> Unit)? = if (summary.missing.isEmpty()) null else { modifier ->
                        InventorySection(stringResource(Res.string.cloakroom_inventory_missing), summary.missing.size, phone, modifier) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                summary.missing.forEach { NumberTile(it, NumberTone.Missing, big = true, phone = phone) }
                            }
                        }
                    }
                    val unexpected: (@Composable (Modifier) -> Unit)? = if (anomalyLines.isEmpty()) null else { modifier ->
                        InventorySection(stringResource(Res.string.cloakroom_inventory_unexpected), anomalyLines.size, phone, modifier) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                anomalyLines.forEach { line ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (line.number != null) {
                                            NumberTile(line.number, NumberTone.Unexpected, big = true, phone = phone)
                                        } else {
                                            WarningTile(phone)
                                        }
                                        Text(
                                            line.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!phone && missing != null && unexpected != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                            missing(Modifier.weight(1f))
                            unexpected(Modifier.weight(1f))
                        }
                    } else {
                        missing?.invoke(Modifier.fillMaxWidth())
                        unexpected?.invoke(Modifier.fillMaxWidth())
                    }

                    val lostOrEmpty = (summary.lost + summary.empty).sorted()
                    if (lostOrEmpty.isNotEmpty()) {
                        InventorySection(stringResource(Res.string.cloakroom_inventory_lost_or_empty), lostOrEmpty.size, phone, Modifier.fillMaxWidth()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lostOrEmpty.forEach { NumberTile(it, NumberTone.Neutral, big = false, phone = phone) }
                            }
                        }
                    }
                }
            }
            if (phone) {
                CloakroomBottomBand {
                    CloakroomPillButton(
                        text = stringResource(Res.string.cloakroom_inventory_finish),
                        icon = Icons.Default.Done,
                        onClick = onFinish,
                        primary = true,
                        height = 52.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryProgressCard(
    summary: CloakroomInventorySummary,
    lastScan: CloakroomVerdict?,
    phone: Boolean,
    onFinish: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = if (phone) 18.dp else 28.dp, vertical = if (phone) 18.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        summary.scanned.toString(),
                        style = if (phone) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        stringResource(Res.string.cloakroom_inventory_of, summary.expected),
                        style = if (phone) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                if (onFinish != null) {
                    CloakroomPillButton(
                        text = stringResource(Res.string.cloakroom_inventory_finish),
                        icon = Icons.Default.Done,
                        onClick = onFinish,
                        primary = true,
                    )
                }
            }
            val fraction = if (summary.expected > 0) (summary.scanned.toFloat() / summary.expected).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(10.dp).clip(AdminShapes.pill).background(adminFieldColor())) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(animatedProgress(fraction)).clip(AdminShapes.pill).background(scheme.primary))
            }
            // The last scan and the hint share one slot, so the page never jumps between scans.
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.CenterStart) {
                if (lastScan != null) {
                    InventoryBanner(lastScan)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = scheme.primary)
                        Text(
                            stringResource(Res.string.cloakroom_inventory_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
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
    count: Int,
    phone: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    GlassCard(modifier) {
        Column(
            modifier = Modifier.padding(if (phone) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alignByBaseline().weight(1f, fill = false),
                )
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            content()
        }
    }
}

@Composable
private fun NumberTile(number: Int, tone: NumberTone, big: Boolean, phone: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val (container, content, border) = when (tone) {
        NumberTone.Missing -> Triple(scheme.errorContainer.copy(alpha = 0.45f), scheme.onErrorContainer, scheme.errorContainer)
        NumberTone.Unexpected -> Triple(scheme.secondaryContainer.copy(alpha = 0.5f), scheme.onSecondaryContainer, scheme.secondaryContainer)
        NumberTone.Neutral -> Triple(adminFieldColor(), scheme.onSurfaceVariant, null)
    }
    val size = when {
        big && phone -> 52.dp
        big -> 64.dp
        phone -> 46.dp
        else -> 52.dp
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(AdminShapes.tile)
            .background(container)
            .then(if (border != null) Modifier.border(1.dp, border, AdminShapes.tile) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
        )
    }
}

/** Stands in for the number of a card that has none (unknown card). */
@Composable
private fun WarningTile(phone: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(if (phone) 52.dp else 64.dp)
            .clip(AdminShapes.tile)
            .background(scheme.secondaryContainer.copy(alpha = 0.5f))
            .border(1.dp, scheme.secondaryContainer, AdminShapes.tile),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = scheme.onSecondaryContainer)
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
            .clip(AdminShapes.row)
            .background(cloakroomVerdictColor(verdict))
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (number != null) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        if (message != null) {
            Text(message, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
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
