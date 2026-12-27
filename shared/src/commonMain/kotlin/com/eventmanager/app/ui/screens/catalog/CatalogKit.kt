package com.eventmanager.app.ui.screens.catalog

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.height
import com.eventmanager.app.ui.components.admin.adminPress
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.settings_nav_catalog
import com.eventmanager.app.ui.components.admin.AdminAddButton
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowCard
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminScrollRow
import com.eventmanager.app.ui.components.admin.isDarkScheme
import com.eventmanager.app.ui.components.admin.onPositiveContainerColor
import com.eventmanager.app.ui.components.admin.panelEnter
import com.eventmanager.app.ui.components.admin.panelExit
import com.eventmanager.app.ui.components.admin.positiveContainerColor
import com.eventmanager.app.ui.utils.getScreenWidthDp
import org.jetbrains.compose.resources.stringResource

/**
 * The five catalogue screens (types de shifts, articles, lieux, vestiaire, formulaires) share this
 * kit: one header, a toolbar, the list, and the edit panel. On a wide screen the panel sits at the
 * right of the list; on a phone or a narrow window it rises as a bottom sheet ([AdminDialog]).
 */
object CatalogDefaults {
    /** From this width the edit panel sits beside the list instead of opening as a window. */
    val WideBreakpoint: Dp = 900.dp
    /** Below this width the header is the compact phone header. */
    val PhoneBreakpoint: Dp = 600.dp
    val PanelWidth: Dp = 460.dp
    val PagePadding: Dp = 24.dp
    val RowSpacing: Dp = 8.dp
}

/** True when the edit panel can sit beside the list. */
@Composable
fun catalogWide(): Boolean = getScreenWidthDp() >= CatalogDefaults.WideBreakpoint

@Composable
fun catalogPhone(): Boolean = getScreenWidthDp() < CatalogDefaults.PhoneBreakpoint

/**
 * What the edit panel shows. [footer] holds the panel's buttons (Supprimer, Annuler, Enregistrer);
 * on a sheet it becomes the sheet's button row.
 */
class CatalogPanel(
    val title: String,
    val key: Any,
    val onClose: () -> Unit,
    val footer: (@Composable RowScope.() -> Unit)? = null,
    val body: @Composable ColumnScope.() -> Unit,
)

/**
 * A catalogue screen. [toolbar] sits under the header (search, filters); [content] is the list and
 * gets the remaining height. Pass [panel] while an item is open.
 */
@Composable
fun CatalogScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    toolbar: (@Composable ColumnScope.() -> Unit)? = null,
    panel: CatalogPanel? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val wide = catalogWide()
    val phone = catalogPhone()
    Column(modifier.fillMaxSize()) {
        if (phone) {
            AdminPhoneHeader(
                title = title,
                onBack = onBack,
                backDescription = stringResource(Res.string.back),
                titleTrailing = count?.let { { CatalogCountPill(it) } },
                actions = {
                    headerActions?.invoke(this)
                    if (onAdd != null) {
                        IconButton(onClick = onAdd) {
                            Icon(Icons.Default.Add, contentDescription = addLabel, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                below = toolbar,
            )
        } else {
            CatalogWideHeader(title, count, onBack, addLabel, onAdd, headerActions)
            if (toolbar != null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = CatalogDefaults.PagePadding).padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = toolbar,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = if (phone) 12.dp else CatalogDefaults.PagePadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), content = content)
            if (wide) {
                // The last panel stays drawn while it slides out.
                var lastPanel by remember { mutableStateOf<CatalogPanel?>(null) }
                if (panel != null) lastPanel = panel
                AnimatedVisibility(
                    visible = panel != null,
                    enter = panelEnter(adminMotionOn()),
                    exit = panelExit(adminMotionOn()),
                ) {
                    val shown = panel ?: lastPanel ?: return@AnimatedVisibility
                    CatalogSidePanel(shown)
                }
            }
        }
    }
    if (!wide && panel != null) {
        AdminDialog(
            onDismissRequest = panel.onClose,
            title = panel.title,
            maxWidth = 560.dp,
            actions = panel.footer?.let { footer -> { footer() } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { panel.body(this) }
        }
    }
}

@Composable
private fun CatalogWideHeader(
    title: String,
    count: Int?,
    onBack: () -> Unit,
    addLabel: String?,
    onAdd: (() -> Unit)?,
    headerActions: (@Composable RowScope.() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = CatalogDefaults.PagePadding, top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
        }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.settings_nav_catalog),
                style = MaterialTheme.typography.labelMedium,
                color = adminMutedColor(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (count != null) CatalogCountPill(count)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            headerActions?.invoke(this)
            if (onAdd != null && addLabel != null) AdminAddButton(label = addLabel, onAdd = onAdd)
        }
    }
}

@Composable
private fun CatalogSidePanel(panel: CatalogPanel) {
    GlassCard(Modifier.width(CatalogDefaults.PanelWidth).fillMaxHeight().padding(bottom = 16.dp)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    panel.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = panel.onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                }
            }
            // A new item gets a fresh scroll position.
            val scroll = remember(panel.key) { androidx.compose.foundation.ScrollState(0) }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { panel.body(this) }
            if (panel.footer != null) {
                HorizontalDivider(color = adminBorderColor())
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) { panel.footer.invoke(this) }
            }
        }
    }
}

/** The small count next to a catalogue title. */
@Composable
fun CatalogCountPill(count: Int) {
    Text(
        count.toString(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(adminFieldColor(), AdminShapes.pill)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

enum class CatalogTagTone { Neutral, Primary, Positive, Accent, Danger }

/** A short label on a row (Nova, Orion, Rabais, Consigne...). */
@Composable
fun CatalogTag(text: String, tone: CatalogTagTone = CatalogTagTone.Neutral) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        CatalogTagTone.Neutral -> catalogTint() to scheme.onSurfaceVariant
        CatalogTagTone.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        CatalogTagTone.Positive -> positiveContainerColor() to onPositiveContainerColor()
        CatalogTagTone.Accent -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        CatalogTagTone.Danger -> scheme.errorContainer to scheme.onErrorContainer
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** A grey that shows on a card as well as on the page (tags, segmented tracks). */
@Composable
fun catalogTint(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDarkScheme()) 0.10f else 0.06f)

/** The tags of a row, wrapping onto a second line when they do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogTags(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/**
 * One item of a catalogue list: [leading] (emoji, number, date), title, optional sub line, tags,
 * then [trailing] (price, switch). Highlighted while its panel is open.
 */
@Composable
fun CatalogRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    dimmed: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    tags: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    AdminRowCard(modifier = modifier, selected = selected, onClick = onClick) {
        if (leading != null) leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (dimmed) adminMutedColor() else Color.Unspecified,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = adminMutedColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tags != null) CatalogTags(content = tags)
        }
        trailing?.invoke(this)
    }
}

/** The square tile that starts a row (emoji, venue initial, number). */
@Composable
fun CatalogLeadingTile(text: String, modifier: Modifier = Modifier, container: Color = catalogTint()) {
    Box(
        modifier.size(40.dp).background(container, AdminShapes.tile),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A group of fields in the edit panel: small title, then the fields on a tinted tile. */
@Composable
fun CatalogSection(
    title: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** False for content that brings its own surface (a segmented choice). */
    framed: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
        }
        if (!framed) {
            Column(Modifier.fillMaxWidth(), content = content)
        } else {
            Surface(
                shape = AdminShapes.tile,
                color = adminFieldColor(),
                border = BorderStroke(1.dp, adminBorderColor()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), content = content)
            }
        }
    }
}

/** A switch line inside a [CatalogSection]. */
@Composable
fun CatalogSwitchLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * Two to four exclusive choices in one rounded track (Stellar / Récompenses manuelles,
 * Non / Le jour du shift / Plusieurs jours).
 */
@Composable
fun <T> CatalogSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .background(catalogTint(), AdminShapes.tile)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(9.dp),
                color = if (on) scheme.primary else Color.Transparent,
                contentColor = if (on) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
            ) {
                Box(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** The toolbar's filter pills, in one line that scrolls sideways. */
@Composable
fun CatalogFilterRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().adminScrollRow(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Keeps the footer type readable at call sites. */
typealias CatalogFooter = @Composable RowScope.() -> Unit

/** One catalogue of the Catalogue settings page. */
class CatalogHubEntry(
    val title: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val count: Int?,
    val onOpen: () -> Unit,
)

/**
 * The Catalogue settings page: one card per catalogue with how many items it holds, two per row
 * when there is room.
 */
@Composable
fun CatalogHub(entries: List<CatalogHubEntry>, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 640.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            entries.chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { entry ->
                        CatalogHubCard(entry, Modifier.weight(1f).fillMaxHeight())
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CatalogHubCard(entry: CatalogHubEntry, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        onClick = entry.onOpen,
        interactionSource = interaction,
        shape = AdminShapes.row,
        color = com.eventmanager.app.ui.components.admin.adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = com.eventmanager.app.ui.components.admin.adminLift(),
        modifier = modifier.then(Modifier.adminPress(interaction)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).background(scheme.primaryContainer.copy(alpha = 0.75f), AdminShapes.tile),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(entry.icon, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                if (entry.count != null) {
                    Text(
                        entry.count.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp).size(20.dp),
                )
            }
            Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(entry.description, style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
        }
    }
}
