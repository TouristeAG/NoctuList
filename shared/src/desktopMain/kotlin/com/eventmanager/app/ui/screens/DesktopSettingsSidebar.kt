package com.eventmanager.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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

/**
 * The settings menu: groups, their categories, and under an open category its sub-categories.
 * A click on a category row opens it; its chevron only opens or closes the list under it.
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
) {
    Column(
        modifier = Modifier
            .width(252.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(top = 20.dp, start = 12.dp, end = 12.dp),
    ) {
        Text(
            text = stringResource(Res.string.settings_nav_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(10.dp))
        // The categories do not fit a short window: they scroll under the fixed title.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(bottom = 20.dp),
        ) {
            groups.forEach { group ->
                if (group.id != null) {
                    Text(
                        text = settingsGroupTitle(group.id).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp),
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
                            page.children.forEach { child ->
                                SidebarChildRow(
                                    child = child,
                                    highlighted = onThisPage && selected.child == child,
                                    onClick = { onSelect(SettingsNavTarget(page.id, child)) },
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp)
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = settingsPageIcon(page.id),
            contentDescription = null,
            tint = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = settingsPageTitle(page.id),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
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
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 44.dp, end = 12.dp)
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = settingsChildTitle(child),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
