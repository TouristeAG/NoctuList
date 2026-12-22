package com.eventmanager.app.ui.components.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.profile_more_actions
import com.eventmanager.app.resources.profile_send
import com.eventmanager.app.resources.profile_show
import com.eventmanager.app.resources.qr_code
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.screens.shifts.GlassCard
import com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion
import com.eventmanager.app.ui.screens.shifts.MainSwitch
import org.jetbrains.compose.resources.stringResource

/** One label and value of the identity column, such as the e-mail or the event date. */
class ProfileFact(val label: String, val value: String)

/** One entry of the "…" menu. */
class ProfileMenuItem(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** One tab of the profile. [content] scrolls inside the tab area. */
class ProfileTab(val id: String, val label: String, val content: @Composable ColumnScope.() -> Unit)

/** Wide windows put the identity in a column on the left; medium ones in a band on top; phones stack it. */
private val SideColumnMinWidth = 900.dp
private val BandMinWidth = 600.dp

/**
 * The frame every profile shares: who the person is on one side, what can be done with them in tabs.
 * The admin's animated background is drawn behind it, and every block sits on a near opaque card so
 * text stays readable whatever the background does. Motion follows the page animations setting.
 */
@Composable
fun ProfileLayout(
    name: String,
    avatar: @Composable (size: Dp) -> Unit,
    badges: @Composable RowScope.() -> Unit,
    facts: List<ProfileFact>,
    tabs: List<ProfileTab>,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    idText: String? = null,
    onShowQr: (() -> Unit)? = null,
    onSendQr: (() -> Unit)? = null,
    actions: @Composable RowScope.(compact: Boolean) -> Unit = {},
    menu: List<ProfileMenuItem> = emptyList(),
    /** Shown above the tabs on every layout, for what matters most right now (the temporary guest's entry). */
    banner: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { SettingsManager(platformContext) }
    val refresh = com.eventmanager.app.ui.platform.AppAppearanceState.refreshNonce
    val motion = remember(settings, refresh) { settings.isPageAnimationsEnabled() }
    val style = remember(settings, refresh) { settings.getBackgroundAnimationStyle() }
    val opacity = remember(settings, refresh) { settings.getBackgroundAnimationOpacity() }

    CompositionLocalProvider(LocalShiftsMotion provides motion) {
        Surface(modifier.fillMaxSize(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize()) {
                AppBackgroundAnimation(style = style, opacity = opacity, settingsManager = settings, isDesktop = platformContext.isDesktop)
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val p = Parts(name, avatar, badges, facts, tabs, selectedTab, onSelectTab, onClose, idText, onShowQr, onSendQr, actions, menu, banner)
                        when {
                            maxWidth >= SideColumnMinWidth -> SideLayout(p)
                            maxWidth >= BandMinWidth -> BandLayout(p)
                            else -> PhoneLayout(p)
                        }
                    }
                }
            }
        }
    }
}

private class Parts(
    val name: String,
    val avatar: @Composable (Dp) -> Unit,
    val badges: @Composable RowScope.() -> Unit,
    val facts: List<ProfileFact>,
    val tabs: List<ProfileTab>,
    val selected: String,
    val onSelect: (String) -> Unit,
    val onClose: () -> Unit,
    val idText: String?,
    val onShowQr: (() -> Unit)?,
    val onSendQr: (() -> Unit)?,
    val actions: @Composable RowScope.(Boolean) -> Unit,
    val menu: List<ProfileMenuItem>,
    val banner: (@Composable ColumnScope.() -> Unit)?,
)

// ---------- Wide: identity column on the left ----------

@Composable
private fun SideLayout(p: Parts) {
    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        GlassCard(Modifier.width(300.dp).fillMaxHeight().rise(0)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    p.avatar(112.dp)
                    Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = p.badges) }
                }
                FactList(p.facts)
                Spacer(Modifier.weight(1f))
                QrCard(p.onShowQr, p.onSendQr)
                p.idText?.let { IdLine(it) }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().rise(1), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TabsAndActions(p) {
                p.actions(this, false)
                MoreMenu(p.menu, vertical = false)
                CloseButton(p.onClose, back = false)
            }
            p.banner?.let { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = it) }
            TabBody(p, Modifier.weight(1f))
        }
    }
}

// ---------- Medium: identity band on top ----------

@Composable
private fun BandLayout(p: Parts) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GlassCard(Modifier.fillMaxWidth().rise(0)) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                p.avatar(88.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        p.badges(this)
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        p.facts.forEach { Text(it.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row { MoreMenu(p.menu, vertical = false); CloseButton(p.onClose, back = false) }
                    if (p.onShowQr != null) {
                        TextButton(onClick = p.onShowQr) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.qr_code))
                        }
                    }
                }
            }
        }
        p.banner?.let { Column(Modifier.rise(1), verticalArrangement = Arrangement.spacedBy(12.dp), content = it) }
        TabsAndActions(p, Modifier.rise(1)) { p.actions(this, false) }
        TabBody(p, Modifier.weight(1f).rise(2))
    }
}

// ---------- Phone ----------

@Composable
private fun PhoneLayout(p: Parts) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(p.onClose, back = true)
            Spacer(Modifier.weight(1f))
            if (p.onShowQr != null) {
                IconButton(onClick = p.onShowQr) { Icon(Icons.Default.QrCode2, contentDescription = stringResource(Res.string.qr_code)) }
            }
            MoreMenu(p.menu, vertical = true)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).rise(0),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            p.avatar(80.dp)
            Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = p.badges)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { p.actions(this, true) }
        }
        Spacer(Modifier.height(12.dp))
        p.banner?.let { Column(Modifier.padding(horizontal = 16.dp).rise(1), verticalArrangement = Arrangement.spacedBy(12.dp), content = it) }
        if (p.banner != null) Spacer(Modifier.height(12.dp))
        if (p.tabs.size > 1) {
            MainSwitch(
                options = p.tabs.map { it.id to it.label },
                selected = p.selected,
                onSelect = p.onSelect,
                segmentWidth = null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).rise(1),
            )
            Spacer(Modifier.height(12.dp))
        }
        TabBody(p, Modifier.weight(1f).padding(horizontal = 16.dp).rise(2), facts = p.facts)
    }
}

// ---------- Shared pieces ----------

@Composable
private fun Tabs(p: Parts, modifier: Modifier) {
    if (p.tabs.size <= 1) return
    MainSwitch(options = p.tabs.map { it.id to it.label }, selected = p.selected, onSelect = p.onSelect, segmentWidth = 110.dp, modifier = modifier)
}

/**
 * Tabs on the left, buttons on the right. When both do not fit on one line the buttons keep the
 * top right corner and the tabs go below, so that no button (the close cross above all) is squeezed out.
 */
@Composable
private fun TabsAndActions(p: Parts, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box { Tabs(p, Modifier) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
        },
    ) { measurables, constraints ->
        val free = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = 12.dp.roundToPx()
        val width = constraints.maxWidth
        val (tabs, buttons) = measurables.map { it.measure(free) }
        val oneLine = tabs.width == 0 || tabs.width + gap + buttons.width <= width
        val height = if (oneLine) maxOf(tabs.height, buttons.height) else tabs.height + gap + buttons.height
        layout(width, height) {
            if (oneLine) {
                tabs.placeRelative(0, (height - tabs.height) / 2)
                buttons.placeRelative(width - buttons.width, (height - buttons.height) / 2)
            } else {
                buttons.placeRelative(width - buttons.width, 0)
                tabs.placeRelative(0, buttons.height + gap)
            }
        }
    }
}

/** The selected tab's content. Moving right slides in from the right, moving left from the left. */
@Composable
private fun TabBody(p: Parts, modifier: Modifier, facts: List<ProfileFact> = emptyList()) {
    val motion = LocalShiftsMotion.current
    val ids = p.tabs.map { it.id }
    val current = p.tabs.firstOrNull { it.id == p.selected } ?: p.tabs.firstOrNull() ?: return
    AnimatedContent(
        targetState = current.id,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            if (!motion) EnterTransition.None togetherWith ExitTransition.None
            else {
                val forward = ids.indexOf(targetState) >= ids.indexOf(initialState)
                val slide = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 520f)
                (slideInHorizontally(slide) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(220, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(slide) { if (forward) -it / 8 else it / 8 } + fadeOut(tween(120)))
            }
        },
        label = "profileTab",
    ) { id ->
        val tab = p.tabs.first { it.id == id }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tab.content(this)
            // On a phone the contact details have no column of their own: they close the first tab.
            if (facts.isNotEmpty() && id == ids.first()) {
                ProfileCard { FactList(facts) }
            }
        }
    }
}

@Composable
private fun FactList(facts: List<ProfileFact>) {
    Column {
        facts.forEachIndexed { i, fact ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                Text(fact.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(fact.value, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun QrCard(onShow: (() -> Unit)?, onSend: (() -> Unit)?) {
    if (onShow == null && onSend == null) return
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.qr_code), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row {
                    onShow?.let { TextButton(onClick = it, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text(stringResource(Res.string.profile_show)) } }
                    if (onShow != null && onSend != null) Spacer(Modifier.width(12.dp))
                    onSend?.let { TextButton(onClick = it, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) { Text(stringResource(Res.string.profile_send)) } }
                }
            }
        }
    }
}

@Composable
private fun IdLine(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MoreMenu(items: List<ProfileMenuItem>, vertical: Boolean) {
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(if (vertical) Icons.Default.MoreVert else Icons.Default.MoreHoriz, contentDescription = stringResource(Res.string.profile_more_actions))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, color = if (item.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                    onClick = { open = false; item.onClick() },
                )
            }
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit, back: Boolean) {
    IconButton(onClick = onClose) {
        Icon(if (back) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close, contentDescription = stringResource(Res.string.close))
    }
}

/** The opening move: each part rises into place a beat after the previous one. Instant when animations are off. */
@Composable
internal fun Modifier.rise(step: Int): Modifier {
    val motion = LocalShiftsMotion.current
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            kotlinx.coroutines.delay(60L * step)
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
        }
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 24.dp.toPx()
    }
}

/** A titled block of a tab, on a near opaque card. */
@Composable
fun ProfileCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), alpha = 0.93f) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null || trailing != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    title?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)) }
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

/** A row of figures at the top of a tab. */
@Composable
fun ProfileStats(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) =
    ProfileStatRow(stats.map { ProfileStat(it.first, it.second) }, modifier)

/** A figure of the stats row; [suffix] (a currency) is shown smaller and greyed after it. */
class ProfileStat(val label: String, val value: String, val suffix: String = "")

@Composable
fun ProfileStatRow(stats: List<ProfileStat>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Two per row on a phone so values like "CHF 12.50" stay whole.
        val perRow = if (maxWidth < 520.dp) minOf(2, stats.size) else stats.size
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            stats.chunked(perRow.coerceAtLeast(1)).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { stat ->
                        GlassCard(Modifier.weight(1f), shape = RoundedCornerShape(16.dp), alpha = 0.93f) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(stat.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    androidx.compose.ui.text.buildAnnotatedString {
                                        append(stat.value)
                                        if (stat.suffix.isNotEmpty()) {
                                            pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant))
                                            append(" " + stat.suffix)
                                            pop()
                                        }
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A small state label, filled when the thing is on. */
@Composable
fun ProfileStatusPill(text: String, on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) scheme.secondaryContainer else scheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
fun ProfileQuickAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
