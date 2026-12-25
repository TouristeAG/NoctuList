package com.eventmanager.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_nav_title
import com.eventmanager.app.ui.components.settings.nav.SettingsChildId
import com.eventmanager.app.ui.components.settings.nav.SettingsExpand
import com.eventmanager.app.ui.components.settings.nav.SettingsNavGroup
import com.eventmanager.app.ui.components.settings.nav.SettingsNavPage
import com.eventmanager.app.ui.components.settings.nav.SettingsNavTarget
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.components.settings.nav.defaultTarget
import com.eventmanager.app.ui.components.settings.nav.settingsChevronRotation
import com.eventmanager.app.ui.components.settings.nav.settingsChildTitle
import com.eventmanager.app.ui.components.settings.nav.settingsGroupTitle
import com.eventmanager.app.ui.components.settings.nav.settingsPageIcon
import com.eventmanager.app.ui.components.settings.nav.settingsPageTitle
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.eventmanager.app.resources.settings_search_empty
import com.eventmanager.app.resources.settings_search_hint
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.settings.nav.SettingsIconTile
import com.eventmanager.app.ui.components.settings.nav.searchSettingsNav

/**
 * The settings menu, on a card: a search field, then the groups, their categories, and under an
 * open category its sub-categories. A click on a category row opens it; its chevron only opens or
 * closes the list under it. While the search has text, the menu lists the matching entries.
 */
@Composable
internal fun DesktopSettingsSidebar(
    groups: List<SettingsNavGroup>,
    selected: SettingsNavTarget,
    expanded: Set<SettingsPageId>,
    onToggleExpanded: (SettingsPageId) -> Unit,
    onSelect: (SettingsNavTarget) -> Unit,
    animated: Boolean,
    scrollState: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val pages = groups.flatMap { it.pages }
    val titles: Map<SettingsNavTarget, String> = buildMap {
        pages.forEach { page ->
            put(SettingsNavTarget(page.id), settingsPageTitle(page.id))
            page.children.forEach { put(SettingsNavTarget(page.id, it), settingsChildTitle(it)) }
        }
    }
    GlassCard(modifier.width(292.dp).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().padding(top = 18.dp, start = 12.dp, end = 12.dp)) {
            Text(
                text = stringResource(Res.string.settings_nav_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
            PillSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(Res.string.settings_search_hint),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            // The categories do not fit a short window: they scroll under the fixed title.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(bottom = 16.dp),
            ) {
                if (query.isNotBlank()) {
                    val hits = searchSettingsNav(groups, query) { titles.getValue(it) }
                    val replay = query.trim()
                    Spacer(Modifier.height(8.dp))
                    if (hits.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.settings_search_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                    hits.forEachIndexed { index, hit ->
                        SidebarSearchRow(
                            hit = hit,
                            title = titles.getValue(hit),
                            parent = if (hit.child != null) titles.getValue(SettingsNavTarget(hit.page)) else null,
                            modifier = Modifier.adminEntrance(index, replay),
                            onClick = {
                                val page = pages.first { it.id == hit.page }
                                onSelect(if (hit.child == null) page.defaultTarget() else hit)
                                query = ""
                            },
                        )
                    }
                    return@Column
                }
                groups.forEach { group ->
                    if (group.id != null) {
                        Text(
                            text = settingsGroupTitle(group.id).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp),
                        )
                    } else {
                        Spacer(Modifier.height(8.dp))
                    }
                    group.pages.forEach { page ->
                        val isOpen = page.expandable && page.id in expanded
                        val onThisPage = selected.page == page.id
                        val childShown = onThisPage && isOpen && selected.child != null && selected.child in page.children
                        SidebarPageRow(
                            page = page,
                            highlighted = onThisPage && !childShown,
                            current = onThisPage,
                            open = isOpen,
                            animated = animated,
                            onClick = { onSelect(page.defaultTarget()) },
                            onToggle = { onToggleExpanded(page.id) },
                        )
                        if (page.expandable) {
                            SettingsExpand(visible = isOpen, animated = animated) {
                                Column(
                                    Modifier
                                        .padding(start = 25.dp, top = 2.dp, bottom = 4.dp)
                                        .drawRail(adminBorderColor())
                                        .padding(start = 10.dp),
                                ) {
                                    page.children.forEach { child ->
                                        SidebarChildRow(
                                            child = child,
                                            highlighted = onThisPage && selected.child == child,
                                            onClick = { onSelect(SettingsNavTarget(page.id, child)) },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

/** The thin vertical line that ties sub-categories to their category. */
private fun Modifier.drawRail(color: Color): Modifier = drawBehind {
    drawLine(color, Offset(0f, 4f), Offset(0f, size.height - 4f), strokeWidth = 2f)
}

@Composable
private fun SidebarSearchRow(
    hit: SettingsNavTarget,
    title: String,
    parent: String?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(settingsPageIcon(hit.page), size = 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (parent != null) {
                Text(parent, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SidebarPageRow(
    page: SettingsNavPage,
    highlighted: Boolean,
    current: Boolean,
    open: Boolean,
    animated: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) scheme.primary.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 4.dp)
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(settingsPageIcon(page.id), size = 30.dp, selected = current)
        Spacer(Modifier.width(12.dp))
        Text(
            text = settingsPageTitle(page.id),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlighted) scheme.primary else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (page.expandable) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).rotate(settingsChevronRotation(open, animated)),
                )
            }
        }
    }
}

@Composable
private fun SidebarChildRow(
    child: SettingsChildId,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) scheme.primary.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp)
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = settingsChildTitle(child),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
