package com.eventmanager.app.ui.components.reportpage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.billeterie_button_scanner
import com.eventmanager.app.ui.components.admin.AdminCardTitle
import com.eventmanager.app.ui.components.admin.AdminControlHeight
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.HideAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminOpenScanner
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import org.jetbrains.compose.resources.stringResource

/*
 * Pieces shared by the two "make a PDF" pages (Guestlist PDF, Décompte POS): settings in short
 * cards, a side panel (live preview or figures) and the generate button always in reach.
 */

/** How a report page lays itself out for the width it gets. */
enum class ReportLayout { Phone, Medium, Wide }

/** Below: phone layout (one scrolling column, button docked at the bottom). */
val ReportPhoneMaxWidth = 700.dp

/** From here the settings use two columns beside the side panel. */
val ReportWideMinWidth = 1180.dp

fun reportLayoutFor(width: Dp): ReportLayout = when {
    width < ReportPhoneMaxWidth -> ReportLayout.Phone
    width < ReportWideMinWidth -> ReportLayout.Medium
    else -> ReportLayout.Wide
}

private val SettingsColumnWidth = 340.dp
private val SingleSettingsColumnWidth = 380.dp

/**
 * The page frame. Wide: header (back, title, [summary], generate), then [settingsA] and
 * [settingsB] side by side (one column when it is null), then [side]. Medium: one settings column. Phone: [phoneContent] in a
 * scrolling column with the generate button docked at the bottom.
 */
@Composable
fun ReportPageScaffold(
    title: String,
    onBack: () -> Unit,
    summary: String?,
    error: String?,
    generateText: String,
    generatingText: String,
    isGenerating: Boolean,
    onGenerate: () -> Unit,
    settingsA: @Composable ColumnScope.() -> Unit,
    settingsB: (@Composable ColumnScope.() -> Unit)?,
    side: @Composable (Modifier) -> Unit,
    phoneContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val layout = reportLayoutFor(maxWidth)
        if (layout == ReportLayout.Phone) {
            Column(Modifier.fillMaxSize()) {
                AdminPhoneHeader(title = title, onBack = onBack, backDescription = stringResource(Res.string.back))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = phoneContent,
                )
                ReportPhoneBottomBar(error = error) {
                    ReportGenerateButton(
                        text = generateText,
                        busyText = generatingText,
                        busy = isGenerating,
                        onClick = onGenerate,
                        height = 48.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ReportWideHeader(title = title, onBack = onBack, summary = summary, error = error) {
                    ReportGenerateButton(text = generateText, busyText = generatingText, busy = isGenerating, onClick = onGenerate)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(
                        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val bottom = adminBottomPadding(16.dp)
                        if (layout == ReportLayout.Wide && settingsB != null) {
                            Column(Modifier.width(SettingsColumnWidth).padding(bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp), content = settingsA)
                            Column(Modifier.width(SettingsColumnWidth).padding(bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp), content = settingsB)
                        } else {
                            Column(Modifier.width(SingleSettingsColumnWidth).padding(bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                settingsA()
                                settingsB?.invoke(this)
                            }
                        }
                    }
                    side(Modifier.weight(1f).fillMaxHeight().padding(bottom = 20.dp))
                }
            }
        }
    }
}

/** Header of a wide report page: round back button, title, a short summary and the main action. */
@Composable
fun ReportWideHeader(
    title: String,
    onBack: () -> Unit,
    summary: String?,
    error: String?,
    action: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(shape = CircleShape, color = adminCardColor(), border = BorderStroke(1.dp, adminBorderColor())) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
            }
        }
        AdminPageTitle(title, Modifier.weight(1f))
        when {
            error != null -> Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, maxLines = 2)
            summary != null -> Text(summary, style = MaterialTheme.typography.bodyMedium, color = adminMutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        action()
    }
}

/**
 * The phone's bottom bar. It hides the shell's floating buttons while it shows, and takes the
 * scanner in instead, so it stays one tap away.
 */
@Composable
fun ReportPhoneBottomBar(error: String?, content: @Composable RowScope.() -> Unit) {
    HideAdminFloatingButtons()
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surface, contentColor = scheme.onSurface, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LocalAdminOpenScanner.current?.let { openScanner ->
                    AdminHeaderAction(
                        icon = Icons.Default.QrCodeScanner,
                        description = stringResource(Res.string.billeterie_button_scanner),
                        onClick = openScanner,
                    )
                }
                content()
            }
        }
    }
}

/** "Générer le PDF", with a spinner while the file is written. */
@Composable
fun ReportGenerateButton(
    text: String,
    busyText: String,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    Button(onClick = onClick, enabled = !busy, modifier = modifier.height(height), shape = AdminShapes.pill) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(if (busy) busyText else text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A short settings card with an optional title. */
@Composable
fun ReportCard(
    title: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title != null) {
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    AdminCardTitle(title, Modifier.weight(1f))
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

/** A setting that is on or off; the whole row toggles. [count] shows how many people it covers. */
@Composable
fun ReportSwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(AdminShapes.tile)
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (count != null) ReportCountBadge(count)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Small grey count in a pill. */
@Composable
fun ReportCountBadge(count: Int) {
    Surface(shape = AdminShapes.pill, color = adminFieldColor(), border = BorderStroke(1.dp, adminBorderColor())) {
        RollingNumber(
            count,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = adminMutedColor(),
        )
    }
}

/** A label with a small sliding switch of options on the right (columns, density...). */
@Composable
fun <T> ReportChoiceRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Each segment fits its longest label; short ones ("1", "2") stay finger sized.
    val segment = (options.maxOf { it.second.length } * 8 + 28).dp.coerceAtLeast(44.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        MainSwitch(options = options, selected = selected, onSelect = onSelect, segmentWidth = segment, height = 38.dp)
    }
}

/** A field-looking button that opens a picker (date, time, venue). */
@Composable
fun ReportFieldButton(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    description: String? = null,
) {
    Row(
        modifier
            .heightIn(min = AdminControlHeight + 4.dp)
            .clip(AdminShapes.tile)
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), AdminShapes.tile)
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (trailingText != null) {
            Text(trailingText, style = MaterialTheme.typography.bodySmall, color = adminMutedColor(), maxLines = 1)
        }
    }
}

/** A tinted box with an icon and one or two lines of explanation (the period covered). */
@Composable
fun ReportInfoBox(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(AdminShapes.tile)
            .background(scheme.primary.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
    }
}
