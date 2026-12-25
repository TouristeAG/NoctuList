package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminEntrance
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_nav_title
import com.eventmanager.app.resources.settings_search_empty
import com.eventmanager.app.resources.settings_search_hint
import org.jetbrains.compose.resources.stringResource

/**
 * Whether the settings menus animate. Follows the "page animations" setting; provide it with
 * [ProvideSettingsMotion] so it always agrees with the admin pages' LocalAdminMotion.
 */
val LocalSettingsNavAnimated = compositionLocalOf { true }

/**
 * When [key] changes (a page opens, or the home comes back), the page comes in like every view
 * change of the admin pages (the kit's fadeThrough): it fades in while settling from a slight
 * zoom. It runs once, on the drawing layer only, so the page is not laid out again while it plays.
 * Waits on the frame clock only.
 */
@Composable
fun Modifier.settingsPageEnter(key: Any?, animated: Boolean): Modifier {
    val on = animated && adminMotionOn()
    val fade = remember(key) { Animatable(if (on) 0f else 1f) }
    val zoom = remember(key) { Animatable(if (on) 0f else 1f) }
    LaunchedEffect(key) {
        if (!on) return@LaunchedEffect
        coroutineScope {
            launch { fade.animateTo(1f, tween(280, delayMillis = 60, easing = AdminEasing)) }
            launch { zoom.animateTo(1f, tween(320, easing = AdminEasing)) }
        }
    }
    return graphicsLayer {
        alpha = fade.value
        val scale = 0.985f + 0.015f * zoom.value
        scaleX = scale
        scaleY = scale
    }
}

/**
 * The first screen of the settings on a phone: a search field, then one card per group with a row
 * per category. [localizationSummary] is the current language, shown under "Language and dates".
 */
@Composable
fun SettingsHome(
    groups: List<SettingsNavGroup>,
    localizationSummary: String?,
    onOpen: (SettingsNavTarget) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    selectedPage: SettingsPageId? = null,
    showTitle: Boolean = true,
) {
    val pages = groups.flatMap { it.pages }
    val titles: Map<SettingsNavTarget, String> = buildMap {
        pages.forEach { page ->
            put(SettingsNavTarget(page.id), settingsPageTitle(page.id))
            page.children.forEach { put(SettingsNavTarget(page.id, it), settingsChildTitle(it)) }
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        if (showTitle) {
            Text(
                text = stringResource(Res.string.settings_nav_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
        com.eventmanager.app.ui.components.admin.PillSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(Res.string.settings_search_hint),
            modifier = Modifier.fillMaxWidth(),
            height = com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight,
        )
        if (query.isBlank()) {
            groups.forEach { group ->
                if (group.id != null) {
                    SettingsHomeGroupTitle(settingsGroupTitle(group.id))
                } else {
                    Spacer(Modifier.height(16.dp))
                }
                SettingsHomeCard {
                    group.pages.forEachIndexed { index, page ->
                        if (index > 0) SettingsHomeDivider()
                        SettingsHomeRow(
                            icon = settingsPageIcon(page.id),
                            title = titles.getValue(SettingsNavTarget(page.id)),
                            subtitle = when {
                                page.expandable -> page.children.joinToString(", ") {
                                    titles.getValue(SettingsNavTarget(page.id, it))
                                }
                                page.id == SettingsPageId.Localization -> localizationSummary
                                else -> null
                            },
                            onClick = { onOpen(page.defaultTarget()) },
                            selected = page.id == selectedPage,
                        )
                    }
                }
            }
        } else {
            val hits = searchSettingsNav(groups, query) { titles.getValue(it) }
            // The results rise in like the rows of every admin list, again when the search changes.
            val replay = query.trim()
            Spacer(Modifier.height(16.dp))
            if (hits.isEmpty()) {
                Text(
                    text = stringResource(Res.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.adminEntrance(0, replay).padding(horizontal = 4.dp, vertical = 8.dp),
                )
            } else {
                SettingsHomeCard {
                    hits.forEachIndexed { index, hit ->
                        if (index > 0) SettingsHomeDivider()
                        SettingsHomeRow(
                            modifier = Modifier.adminEntrance(index, replay),
                            icon = settingsPageIcon(hit.page),
                            title = titles.getValue(hit),
                            // Under a sub-category, the category it belongs to.
                            subtitle = if (hit.child != null) titles.getValue(SettingsNavTarget(hit.page)) else null,
                            onClick = {
                                val page = pages.first { it.id == hit.page }
                                onOpen(if (hit.child == null) page.defaultTarget() else hit)
                            },
                            selected = hit.child == null && hit.page == selectedPage,
                        )
                    }
                }
            }
        }
        // Ends above the admin's floating buttons.
        Spacer(Modifier.height(com.eventmanager.app.ui.components.admin.adminBottomPadding(8.dp)))
    }
}

@Composable
private fun SettingsHomeGroupTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsHomeCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = com.eventmanager.app.ui.components.admin.AdminShapes.row,
        color = com.eventmanager.app.ui.components.admin.adminCardColor(),
        border = BorderStroke(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor()),
        shadowElevation = com.eventmanager.app.ui.components.admin.adminLift(),
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsHomeDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 64.dp),
        color = com.eventmanager.app.ui.components.admin.adminBorderColor(),
    )
}

@Composable
private fun SettingsHomeRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(icon, selected = selected)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else null,
                color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The top of an open settings page on a phone: back, the category name, and a chip per
 * sub-category. Chips of sub-pages work as tabs; chips of anchors scroll to their block.
 */
@Composable
fun SettingsPageBar(
    page: SettingsNavPage,
    selectedChild: SettingsChildId?,
    onBack: (() -> Unit)?,
    onChild: (SettingsChildId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = if (onBack != null) 4.dp else 16.dp, end = 16.dp, top = if (onBack != null) 4.dp else 16.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            } else {
                SettingsIconTile(settingsPageIcon(page.id), size = 34.dp)
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = settingsPageTitle(page.id),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val chips = page.children.takeIf { page.expandable && it.none { c -> c.kind == SettingsChildKind.Link } }
        if (chips != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { child ->
                    com.eventmanager.app.ui.components.admin.AdminFilterPill(
                        label = settingsChildTitle(child),
                        selected = child == selectedChild,
                        onClick = { onChild(child) },
                    )
                }
            }
        }
    }
}

/** The icon of a settings category on a small tinted tile (home rows, desktop menu, page title). */
@Composable
fun SettingsIconTile(icon: ImageVector, size: androidx.compose.ui.unit.Dp = 36.dp, selected: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(size)
            .background(
                if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.75f),
                RoundedCornerShape(size * 0.3f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) scheme.onPrimary else scheme.onPrimaryContainer,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}
