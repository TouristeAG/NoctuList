package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_nav_title
import com.eventmanager.app.resources.settings_search_empty
import com.eventmanager.app.resources.settings_search_hint
import org.jetbrains.compose.resources.stringResource

/** Whether the settings menus animate. Follows the "page animations" setting. */
val LocalSettingsNavAnimated = compositionLocalOf { true }

/**
 * A short fade and slide when [key] changes (a page opens, or the home comes back). It runs once,
 * on the drawing layer only, so the page is not laid out again while it plays.
 */
@Composable
fun Modifier.settingsPageEnter(key: Any?, animated: Boolean, fromEnd: Boolean = true): Modifier {
    val progress = remember(key) { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(key) { progress.animateTo(1f, tween(SETTINGS_PAGE_MS)) }
    val offsetPx = with(LocalDensity.current) { 24.dp.toPx() } * if (fromEnd) 1f else -1f
    return graphicsLayer {
        alpha = progress.value
        translationX = (1f - progress.value) * offsetPx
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
        Text(
            text = stringResource(Res.string.settings_nav_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text(stringResource(Res.string.settings_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }
            } else {
                null
            },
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
                        )
                    }
                }
            }
        } else {
            val hits = searchSettingsNav(groups, query) { titles.getValue(it) }
            Spacer(Modifier.height(16.dp))
            if (hits.isEmpty()) {
                Text(
                    text = stringResource(Res.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            } else {
                SettingsHomeCard {
                    hits.forEachIndexed { index, hit ->
                        if (index > 0) SettingsHomeDivider()
                        SettingsHomeRow(
                            icon = settingsPageIcon(hit.page),
                            title = titles.getValue(hit),
                            // Under a sub-category, the category it belongs to.
                            subtitle = if (hit.child != null) titles.getValue(SettingsNavTarget(hit.page)) else null,
                            onClick = {
                                val page = pages.first { it.id == hit.page }
                                onOpen(if (hit.child == null) page.defaultTarget() else hit)
                            },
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsHomeDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@Composable
private fun SettingsHomeRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 58.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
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
    onBack: () -> Unit,
    onChild: (SettingsChildId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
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
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { child ->
                    FilterChip(
                        selected = child == selectedChild,
                        onClick = { onChild(child) },
                        label = { Text(settingsChildTitle(child)) },
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    }
}
