package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.billeterie_button_guest_list
import com.eventmanager.app.resources.billeterie_button_scanner
import com.eventmanager.app.resources.billeterie_desktop_scanner_hint
import com.eventmanager.app.resources.billetterie_search_empty
import com.eventmanager.app.resources.billetterie_search_placeholder
import com.eventmanager.app.resources.billetterie_stat_on_list
import com.eventmanager.app.resources.billetterie_stat_temp_entered
import com.eventmanager.app.resources.pos_welcome_button
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import org.jetbrains.compose.resources.stringResource

/**
 * The phone home under the clock: Scanner first and big, the name search, Guest List and Caisse
 * side by side, then tonight's two figures.
 */
@Composable
fun BilleteriePhoneHomeBody(
    tonight: BilleterieTonight,
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    includeTemporary: Boolean,
    showPos: Boolean,
    onOpenScanner: () -> Unit,
    onOpenGuestList: () -> Unit,
    onOpenPos: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val today = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = settings.getDateChangeOffsetHours())
    var query by remember { mutableStateOf("") }
    val hits = remember(query, volunteers, guests, includeTemporary, today) {
        billeterieSearchHits(query, volunteers, guests, includeTemporary, GuestListDefaultZoneId, today)
    }
    val pick: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit = {
        query = ""
        BilleteriePendingMatch.match = it
        onOpenScanner()
    }
    ProvideAdminMotion(settings) {
        val entrance = rememberAdminEntrance(Unit)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PhoneScannerButton(onOpenScanner, Modifier.adminEntrance(0, entrance = entrance))
            Column(Modifier.adminEntrance(1, entrance = entrance), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BilleterieSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(Res.string.billetterie_search_placeholder),
                    onDone = { hits.firstOrNull()?.let { pick(it.match) } },
                    height = 52.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                BilleterieSearchResults(hits, query, stringResource(Res.string.billetterie_search_empty), pick)
            }
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max).adminEntrance(2, entrance = entrance),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PhoneTile(stringResource(Res.string.billeterie_button_guest_list), Icons.Default.List, onOpenGuestList, Modifier.weight(1f).fillMaxHeight())
                if (showPos) PhoneTile(stringResource(Res.string.pos_welcome_button), Icons.Default.PointOfSale, onOpenPos, Modifier.weight(1f).fillMaxHeight())
            }
            Row(
                Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tonight.temporaryTotal > 0) {
                    PhoneFigure(tonight.temporaryEntered, tonight.temporaryTotal, stringResource(Res.string.billetterie_stat_temp_entered), Modifier.weight(1f))
                }
                PhoneFigure(tonight.onList, null, stringResource(Res.string.billetterie_stat_on_list), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhoneScannerButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .adminPress(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.primary)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(scheme.onPrimary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.billeterie_button_scanner), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimary)
            Text(
                stringResource(Res.string.billeterie_desktop_scanner_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onPrimary.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = scheme.onPrimary)
    }
}

@Composable
private fun PhoneTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .adminPress(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(20.dp))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(scheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
        }
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PhoneFigure(value: Int, total: Int?, label: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            RollingNumber(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = if (total != null) positiveColor() else scheme.onSurface)
            if (total != null) Text(" / $total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant)
        }
        if (total != null) {
            val p = animatedProgress(if (total == 0) 0f else value.toFloat() / total)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(scheme.outlineVariant.copy(alpha = 0.35f))) {
                Box(Modifier.fillMaxWidth(p).height(6.dp).clip(RoundedCornerShape(50)).background(positiveColor()))
            }
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
