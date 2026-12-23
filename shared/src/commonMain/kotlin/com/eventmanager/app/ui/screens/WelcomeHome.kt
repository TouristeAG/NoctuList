package com.eventmanager.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.admin_mode
import com.eventmanager.app.resources.cloakroom_mode
import com.eventmanager.app.resources.photobooth_mode
import com.eventmanager.app.resources.pos_welcome_button
import com.eventmanager.app.resources.ticket_check_mode
import com.eventmanager.app.resources.welcome_admin_sync_ready
import com.eventmanager.app.resources.welcome_admin_syncing
import com.eventmanager.app.resources.welcome_cloakroom_hint
import com.eventmanager.app.resources.welcome_desktop_tagline
import com.eventmanager.app.resources.welcome_last_used
import com.eventmanager.app.resources.welcome_photobooth_hint
import com.eventmanager.app.resources.welcome_pos_hint
import com.eventmanager.app.resources.welcome_synced
import com.eventmanager.app.resources.welcome_syncing
import com.eventmanager.app.resources.welcome_ticketing_hint
import com.eventmanager.app.resources.welcome_update_available
import com.eventmanager.app.resources.welcome_update_install
import com.eventmanager.app.resources.welcome_update_installed
import com.eventmanager.app.ui.components.admin.AdminRowPressScale
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.admin.pillEnter
import com.eventmanager.app.ui.components.admin.pillExit
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.positiveColor
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** A space the home screen can open. [storageKey] is what "last used" remembers on the device. */
enum class WelcomeSpace(val storageKey: String) {
    Ticketing("ticketing"),
    Pos("pos"),
    Cloakroom("cloakroom"),
    PhotoBooth("photobooth"),
    ;

    companion object {
        fun fromStorage(value: String?): WelcomeSpace? = entries.firstOrNull { it.storageKey == value?.trim() }
    }
}

/** One card of the home screen: a space that is on, and what opens it. */
class WelcomeSpaceEntry(val space: WelcomeSpace, val onOpen: () -> Unit)

/** Spaces in home order, leaving out the ones that are off (a null callback). */
fun welcomeSpaces(
    onTicketing: (() -> Unit)?,
    onPos: (() -> Unit)?,
    onCloakroom: (() -> Unit)?,
    onPhotoBooth: (() -> Unit)?,
): List<WelcomeSpaceEntry> = listOfNotNull(
    onTicketing?.let { WelcomeSpaceEntry(WelcomeSpace.Ticketing, it) },
    onPos?.let { WelcomeSpaceEntry(WelcomeSpace.Pos, it) },
    onCloakroom?.let { WelcomeSpaceEntry(WelcomeSpace.Cloakroom, it) },
    onPhotoBooth?.let { WelcomeSpaceEntry(WelcomeSpace.PhotoBooth, it) },
)

enum class WelcomeForm { Desktop, Tablet, Phone }

/** What the status pill in the top corner says. */
enum class WelcomeSyncState { Hidden, Syncing, AdminReady, Synced }

/** An optional update the home screen offers after its dialog was closed. */
class WelcomeUpdateOffer(val versionName: String, val installedVersionName: String, val onInstall: () -> Unit)

/** Index of the space a number key opens on desktop (1 to 9, top row or keypad), or null. */
fun welcomeShortcutIndex(key: Key): Int? = when (key) {
    Key.One, Key.NumPad1 -> 0
    Key.Two, Key.NumPad2 -> 1
    Key.Three, Key.NumPad3 -> 2
    Key.Four, Key.NumPad4 -> 3
    else -> null
}

/**
 * The pill state: syncing (shown only once a sync lasts a moment, so routine refreshes don't
 * flicker), a short "admin access ready" once the admin precheck ends, then synced when a sync
 * has ever finished. Nothing before the first sync.
 */
@Composable
fun rememberWelcomeSyncState(adminSyncing: Boolean, syncing: Boolean, everSynced: Boolean): WelcomeSyncState {
    var slowSync by remember { mutableStateOf(false) }
    var adminReady by remember { mutableStateOf(false) }
    var adminWasSyncing by remember { mutableStateOf(adminSyncing) }
    LaunchedEffect(syncing) {
        if (syncing) { delay(600); slowSync = true } else slowSync = false
    }
    LaunchedEffect(adminSyncing) {
        if (adminSyncing) {
            adminWasSyncing = true
        } else if (adminWasSyncing) {
            adminWasSyncing = false
            adminReady = true
            delay(1_400)
            adminReady = false
        }
    }
    return when {
        adminSyncing || slowSync -> WelcomeSyncState.Syncing
        adminReady -> WelcomeSyncState.AdminReady
        everSynced -> WelcomeSyncState.Synced
        else -> WelcomeSyncState.Hidden
    }
}

/**
 * The home screen: brand, one card per space that is on, Admin apart. Desktop puts the cards in
 * a row, a tablet in a 2-column grid (beside the brand in landscape), a phone in a list (two
 * tiles when only two spaces are on, a row in landscape). Callers own the animated background.
 */
@Composable
fun WelcomeHome(
    appName: String,
    form: WelcomeForm,
    spaces: List<WelcomeSpaceEntry>,
    onAdminSelected: () -> Unit,
    modifier: Modifier = Modifier,
    lastSpace: WelcomeSpace? = null,
    onSpaceOpened: (WelcomeSpace) -> Unit = {},
    syncState: WelcomeSyncState = WelcomeSyncState.Hidden,
    adminSyncing: Boolean = false,
    update: WelcomeUpdateOffer? = null,
    versionName: String? = null,
    orgSwitcher: @Composable () -> Unit = {},
) {
    val font = rememberWideWelcomeFontFamily()
    val open: (WelcomeSpaceEntry) -> Unit = { entry ->
        onSpaceOpened(entry.space)
        entry.onOpen()
    }
    val ui = WelcomeUi(
        appName = appName,
        font = font,
        spaces = spaces,
        lastSpace = lastSpace.takeIf { spaces.size > 1 },
        open = open,
        onAdminSelected = onAdminSelected,
        syncState = syncState,
        adminSyncing = adminSyncing,
        update = update,
        versionName = versionName,
        orgSwitcher = orgSwitcher,
    )
    BoxWithConstraints(modifier.fillMaxSize()) {
        when (form) {
            WelcomeForm.Desktop -> DesktopHome(ui, compactHeight = maxHeight < 720.dp, narrow = maxWidth < 1000.dp)
            WelcomeForm.Tablet -> if (maxWidth > maxHeight) TabletLandscapeHome(ui) else TabletPortraitHome(ui)
            WelcomeForm.Phone -> if (maxWidth > maxHeight) PhoneLandscapeHome(ui) else PhonePortraitHome(ui, short = maxHeight < 720.dp)
        }
    }
}

private class WelcomeUi(
    val appName: String,
    val font: FontFamily,
    val spaces: List<WelcomeSpaceEntry>,
    val lastSpace: WelcomeSpace?,
    val open: (WelcomeSpaceEntry) -> Unit,
    val onAdminSelected: () -> Unit,
    val syncState: WelcomeSyncState,
    val adminSyncing: Boolean,
    val update: WelcomeUpdateOffer?,
    val versionName: String?,
    val orgSwitcher: @Composable () -> Unit,
)

// ---------- Layouts ----------

@Composable
private fun DesktopHome(ui: WelcomeUi, compactHeight: Boolean, narrow: Boolean) {
    val focus = remember { FocusRequester() }
    val spaces by rememberUpdatedState(ui.spaces)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) {
                    return@onPreviewKeyEvent false
                }
                val entry = welcomeShortcutIndex(event.key)?.let { spaces.getOrNull(it) } ?: return@onPreviewKeyEvent false
                ui.open(entry)
                true
            }
            .focusable(),
    ) {
        Column(
            Modifier.fillMaxSize().padding(top = 88.dp, bottom = if (compactHeight) 24.dp else 60.dp, start = 32.dp, end = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.adminEntrance(0)) { WideWelcomeBrand(ui.appName, ui.font, fontSizeSp = if (compactHeight) 40 else 58) }
            if (ui.spaces.isNotEmpty()) {
                Spacer(Modifier.height(if (compactHeight) 24.dp else 44.dp))
                Tagline(ui.font, 16.sp, 1.8.sp, Modifier.adminEntrance(1))
                Spacer(Modifier.height(20.dp))
                val minLines = wideWelcomeSubtitleMinLines(ui.spaces.size)
                if (narrow && ui.spaces.size >= 3) {
                    SpaceGrid(ui, Modifier.widthIn(max = 720.dp).fillMaxWidth(), rowHeight = if (compactHeight) 200.dp else 220.dp) { entry, index, m ->
                        SpaceCard(ui, entry, index, CardSize.Desktop, shortcut = index + 1, minLines = 2, modifier = m)
                    }
                } else {
                    Row(
                        Modifier.widthIn(max = 310.dp * ui.spaces.size).fillMaxWidth().height(if (compactHeight) 200.dp else 236.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        ui.spaces.forEachIndexed { index, entry ->
                            SpaceCard(ui, entry, index, CardSize.Desktop, shortcut = index + 1, minLines = minLines, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (compactHeight) 24.dp else 36.dp))
            AdminButton(ui, height = 48.dp, modifier = Modifier.adminEntrance(ui.spaces.size + 2))
        }
        // Drawn last so its menus and buttons sit above the centred column.
        Row(
            Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { ui.orgSwitcher() }
            ui.update?.let { WelcomeUpdateBanner(it, ui.font, compact = true) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                WelcomeSyncPill(ui.syncState, ui.font)
                ui.versionName?.let {
                    Box(
                        Modifier.height(36.dp).clip(CircleShape).background(adminCardColor()).border(1.dp, adminBorderColor(), CircleShape).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("v$it", fontFamily = ui.font, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = mutedText())
                    }
                }
            }
        }
    }
}

@Composable
private fun TabletLandscapeHome(ui: WelcomeUi) {
    Row(Modifier.fillMaxSize().padding(32.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.width(372.dp).fillMaxHeight()) {
            ui.orgSwitcher()
            ui.update?.let {
                Spacer(Modifier.height(14.dp))
                WelcomeUpdateBanner(it, ui.font, compact = false)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
            ) {
                Box(Modifier.adminEntrance(0)) { WideWelcomeBrand(ui.appName, ui.font, fontSizeSp = 54) }
                if (ui.spaces.isNotEmpty()) Tagline(ui.font, 17.sp, 1.4.sp, Modifier.adminEntrance(1), TextAlign.Start)
            }
            Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WelcomeSyncPill(ui.syncState, ui.font)
                AdminButton(ui, height = 52.dp, modifier = Modifier.adminEntrance(ui.spaces.size + 2))
            }
        }
        SpaceGrid(ui, Modifier.weight(1f).fillMaxHeight(), rowHeight = null) { entry, index, m ->
            SpaceCard(ui, entry, index, CardSize.Tablet, minLines = 2, modifier = m)
        }
    }
}

@Composable
private fun TabletPortraitHome(ui: WelcomeUi) {
    Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 32.dp)) {
        TopRow(ui)
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(30.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.adminEntrance(0)) { WideWelcomeBrand(ui.appName, ui.font, fontSizeSp = 56) }
            if (ui.spaces.isNotEmpty()) Tagline(ui.font, 17.sp, 1.6.sp, Modifier.adminEntrance(1))
        }
        SpaceGrid(ui, Modifier.fillMaxWidth(), rowHeight = 270.dp) { entry, index, m ->
            SpaceCard(ui, entry, index, CardSize.Tablet, minLines = 2, modifier = m)
        }
        Spacer(Modifier.height(28.dp))
        AdminButton(ui, height = 52.dp, modifier = Modifier.align(Alignment.CenterHorizontally).adminEntrance(ui.spaces.size + 2))
    }
}

@Composable
private fun PhonePortraitHome(ui: WelcomeUi, short: Boolean) {
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp)) {
        TopRow(ui)
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.adminEntrance(0)) { WideWelcomeBrand(ui.appName, ui.font, fontSizeSp = if (short) 30 else 46) }
        }
        // On a short phone the line gives way so Admin always fits; the hints keep one line.
        if (ui.spaces.isNotEmpty() && !short) {
            Tagline(ui.font, 14.sp, 1.2.sp, Modifier.fillMaxWidth().adminEntrance(1))
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
            if (ui.spaces.size == 2) {
                Row(Modifier.fillMaxWidth().height(196.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ui.spaces.forEachIndexed { index, entry ->
                        SpaceCard(ui, entry, index, CardSize.PhoneTile, minLines = 3, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 10.dp)) {
                    ui.spaces.forEachIndexed { index, entry -> SpaceRow(ui, entry, index, Modifier.fillMaxWidth(), oneLineHint = short) }
                }
            }
            Spacer(Modifier.height(14.dp))
            AdminButton(ui, height = 48.dp, modifier = Modifier.fillMaxWidth().adminEntrance(ui.spaces.size + 2))
        }
    }
}

@Composable
private fun PhoneLandscapeHome(ui: WelcomeUi) {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TopRow(ui, showUpdate = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.adminEntrance(0)) { WideWelcomeBrand(ui.appName, ui.font, fontSizeSp = 30) }
        }
        Row(
            Modifier.widthIn(max = compactWelcomeLandscapeRowMaxWidth(ui.spaces.size)).fillMaxWidth().height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ui.spaces.forEachIndexed { index, entry ->
                SpaceCard(ui, entry, index, CardSize.PhoneLandscape, minLines = 2, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        Spacer(Modifier.height(8.dp))
        AdminButton(ui, height = 44.dp, modifier = Modifier.adminEntrance(ui.spaces.size + 2))
    }
}

/** Org switcher at the start, status pill at the end, and the update offer under them. */
@Composable
private fun ColumnScope.TopRow(ui: WelcomeUi, showUpdate: Boolean = true) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { ui.orgSwitcher() }
        WelcomeSyncPill(ui.syncState, ui.font)
    }
    if (showUpdate) {
        ui.update?.let {
            Spacer(Modifier.height(12.dp))
            WelcomeUpdateBanner(it, ui.font, compact = false, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
        }
    }
}

/** Two columns; rows share the height when [rowHeight] is null. An odd last card spans both columns. */
@Composable
private fun SpaceGrid(
    ui: WelcomeUi,
    modifier: Modifier,
    rowHeight: Dp?,
    card: @Composable (WelcomeSpaceEntry, Int, Modifier) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ui.spaces.chunked(2).forEachIndexed { row, pair ->
            val rowModifier = if (rowHeight == null) Modifier.weight(1f) else Modifier.height(rowHeight)
            Row(rowModifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                pair.forEachIndexed { column, entry ->
                    card(entry, row * 2 + column, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

// ---------- Pieces ----------

@Composable
private fun Tagline(font: FontFamily, size: TextUnit, spacing: TextUnit, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    Text(
        stringResource(Res.string.welcome_desktop_tagline),
        modifier = modifier,
        fontFamily = font,
        fontSize = size,
        lineHeight = size * 1.4f,
        fontWeight = FontWeight.Bold,
        letterSpacing = spacing,
        // Same colours as before the redesign: the accent reads too faintly over the dark background lines.
        color = if (com.eventmanager.app.ui.components.admin.isDarkScheme()) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
        } else {
            MaterialTheme.colorScheme.primary
        },
        textAlign = align,
        // A soft dark halo keeps it readable over the bright lines of the dark background.
        style = if (com.eventmanager.app.ui.components.admin.isDarkScheme()) {
            androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.85f), blurRadius = 10f))
        } else {
            androidx.compose.ui.text.TextStyle.Default
        },
    )
}

@Composable
private fun mutedText(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)

private enum class CardSize(
    val padding: Dp,
    val corner: Dp,
    val well: Dp,
    val wellCorner: Dp,
    val icon: Dp,
    val title: Int,
    val hint: Int,
    val hintLine: Int,
    val arrow: Dp,
) {
    Desktop(26.dp, 24.dp, 58.dp, 18.dp, 28.dp, 26, 15, 21, 42.dp),
    Tablet(30.dp, 28.dp, 68.dp, 20.dp, 32.dp, 30, 16, 22, 48.dp),
    PhoneTile(18.dp, 24.dp, 54.dp, 16.dp, 27.dp, 21, 13, 18, 0.dp),
    PhoneLandscape(14.dp, 20.dp, 40.dp, 12.dp, 21.dp, 17, 12, 16, 0.dp),
}

private val WelcomeSpace.icon: ImageVector
    get() = when (this) {
        WelcomeSpace.Ticketing -> Icons.Default.ConfirmationNumber
        WelcomeSpace.Pos -> Icons.Default.PointOfSale
        WelcomeSpace.Cloakroom -> Icons.Default.Checkroom
        WelcomeSpace.PhotoBooth -> Icons.Default.PhotoCamera
    }

@Composable
private fun WelcomeSpace.title(): String = stringResource(
    when (this) {
        WelcomeSpace.Ticketing -> Res.string.ticket_check_mode
        WelcomeSpace.Pos -> Res.string.pos_welcome_button
        WelcomeSpace.Cloakroom -> Res.string.cloakroom_mode
        WelcomeSpace.PhotoBooth -> Res.string.photobooth_mode
    },
)

@Composable
private fun WelcomeSpace.hint(): String = stringResource(
    when (this) {
        WelcomeSpace.Ticketing -> Res.string.welcome_ticketing_hint
        WelcomeSpace.Pos -> Res.string.welcome_pos_hint
        WelcomeSpace.Cloakroom -> Res.string.welcome_cloakroom_hint
        WelcomeSpace.PhotoBooth -> Res.string.welcome_photobooth_hint
    },
)

/** The card surface every space uses: lifts and outlines in the accent under the pointer. */
@Composable
private fun Modifier.spaceSurface(
    interaction: MutableInteractionSource,
    corner: Dp,
    hovered: Boolean,
    onClick: () -> Unit,
): Modifier {
    val shape = RoundedCornerShape(corner)
    val border by animateColorAsState(
        if (hovered) MaterialTheme.colorScheme.primary else adminBorderColor(),
        adminTween(160),
        label = "welcomeCardBorder",
    )
    return this
        .adminPress(interaction, pressedScale = AdminRowPressScale, hoverScale = 1.015f)
        .clip(shape)
        .background(adminCardColor())
        .border(1.dp, border, shape)
        .hoverable(interaction)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
}

@Composable
private fun IconWell(space: WelcomeSpace, size: Dp, corner: Dp, icon: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(space.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(icon))
    }
}

@Composable
private fun LastUsedTag(font: FontFamily, small: Boolean) {
    Box(
        Modifier
            .height(if (small) 22.dp else 26.dp)
            .clip(CircleShape)
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), CircleShape)
            .padding(horizontal = if (small) 8.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.welcome_last_used),
            fontFamily = font,
            fontSize = if (small) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            color = mutedText(),
            maxLines = 1,
        )
    }
}

/** Desktop, tablet and two-tile phone card: icon at the top, name and line at the bottom. */
@Composable
private fun SpaceCard(
    ui: WelcomeUi,
    entry: WelcomeSpaceEntry,
    index: Int,
    size: CardSize,
    minLines: Int,
    modifier: Modifier,
    shortcut: Int? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val desktop = size == CardSize.Desktop
    val reveal by animateFloatAsState(if (hovered || !desktop) 1f else 0f, adminTween(160), label = "welcomeArrow")
    Column(
        modifier
            .adminEntrance(index + 2)
            .spaceSurface(interaction, size.corner, hovered && desktop) { ui.open(entry) }
            .padding(size.padding),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            IconWell(entry.space, size.well, size.wellCorner, size.icon)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entry.space == ui.lastSpace && size.arrow > 0.dp) LastUsedTag(ui.font, small = false)
                if (shortcut != null) {
                    Box(
                        Modifier
                            .clearAndSetSemantics { }
                            .size(26.dp)
                            .border(1.dp, adminBorderColor(), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$shortcut", fontFamily = ui.font, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = mutedText())
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (size.arrow == 0.dp) 2.dp else 6.dp)) {
                Text(
                    entry.space.title(),
                    fontFamily = ui.font,
                    fontSize = size.title.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.3.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.space.hint(),
                    fontFamily = ui.font,
                    fontSize = size.hint.sp,
                    lineHeight = size.hintLine.sp,
                    fontWeight = FontWeight.Medium,
                    color = mutedText(),
                    minLines = minLines,
                    maxLines = if (size == CardSize.PhoneLandscape) 2 else minLines.coerceAtLeast(3),
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (size.arrow > 0.dp) {
                val scheme = MaterialTheme.colorScheme
                Box(
                    Modifier
                        .graphicsLayer {
                            alpha = reveal
                            translationX = (1f - reveal) * -6.dp.toPx()
                        }
                        .size(size.arrow)
                        .clip(CircleShape)
                        .background(if (desktop) scheme.primary else adminFieldColor())
                        .then(if (desktop) Modifier else Modifier.border(1.dp, adminBorderColor(), CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = if (desktop) scheme.onPrimary else scheme.primary,
                        modifier = Modifier.size(size.arrow * 0.46f),
                    )
                }
            }
        }
    }
}

/** Phone list row: icon, name with "last used", line, chevron. */
@Composable
private fun SpaceRow(ui: WelcomeUi, entry: WelcomeSpaceEntry, index: Int, modifier: Modifier, oneLineHint: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .adminEntrance(index + 2)
            .heightIn(min = 76.dp)
            .spaceSurface(interaction, 20.dp, hovered = false) { ui.open(entry) }
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconWell(entry.space, 50.dp, 15.dp, 25.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    entry.space.title(),
                    fontFamily = ui.font,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.space == ui.lastSpace) LastUsedTag(ui.font, small = true)
            }
            Text(
                entry.space.hint(),
                fontFamily = ui.font,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = mutedText(),
                maxLines = if (oneLineHint) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Admin stays apart from the spaces: an outlined pill, with a spinner while its access syncs. */
@Composable
private fun AdminButton(ui: WelcomeUi, height: Dp, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (hovered) scheme.primary else mutedText(), adminTween(160), label = "welcomeAdminTint")
    val border by animateColorAsState(if (hovered) scheme.primary else adminBorderColor(), adminTween(160), label = "welcomeAdminBorder")
    Row(
        modifier
            .height(height)
            .adminPress(interaction, hoverScale = 1.03f)
            .clip(CircleShape)
            .background(adminCardColor())
            .border(BorderStroke(1.dp, border), CircleShape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = ui.onAdminSelected)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        val motion = adminMotionOn()
        AnimatedContent(ui.adminSyncing, transitionSpec = { fadeThrough(motion) }, label = "welcomeAdminIcon") { syncing ->
            if (syncing) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.primary)
            } else {
                Icon(Icons.Default.Lock, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
            }
        }
        Text(
            stringResource(if (ui.adminSyncing) Res.string.welcome_admin_syncing else Res.string.admin_mode),
            fontFamily = ui.font,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Top-corner status: syncing, admin access ready, synced. Hidden until a first sync. */
@Composable
fun WelcomeSyncPill(state: WelcomeSyncState, font: FontFamily, modifier: Modifier = Modifier) {
    val motion = adminMotionOn()
    AnimatedVisibility(state != WelcomeSyncState.Hidden, modifier, enter = pillEnter(motion), exit = pillExit(motion)) {
        val scheme = MaterialTheme.colorScheme
        val active = state == WelcomeSyncState.Syncing
        val border by animateColorAsState(if (active) scheme.primary else adminBorderColor(), adminTween(200), label = "welcomePillBorder")
        Box(
            Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(adminCardColor())
                .border(1.dp, border, CircleShape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(state, transitionSpec = { fadeThrough(motion) }, label = "welcomePill") { shown ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (shown) {
                        WelcomeSyncState.Syncing -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = scheme.primary)
                        WelcomeSyncState.AdminReady -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = positiveColor(), modifier = Modifier.size(16.dp))
                        else -> Box(Modifier.size(8.dp).clip(CircleShape).background(positiveColor()))
                    }
                    Text(
                        stringResource(
                            when (shown) {
                                WelcomeSyncState.Syncing -> Res.string.welcome_syncing
                                WelcomeSyncState.AdminReady -> Res.string.welcome_admin_sync_ready
                                else -> Res.string.welcome_synced
                            },
                        ),
                        fontFamily = font,
                        fontSize = 13.sp,
                        fontWeight = if (shown == WelcomeSyncState.Syncing) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (shown == WelcomeSyncState.Syncing) scheme.primary else mutedText(),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** An optional update the user put off: a quiet reminder with a button that reopens its window. */
@Composable
private fun WelcomeUpdateBanner(offer: WelcomeUpdateOffer, font: FontFamily, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    var shown by remember { mutableStateOf(!motion) }
    LaunchedEffect(Unit) { shown = true }
    AnimatedVisibility(shown, modifier, enter = barEnter(motion, clip = false), exit = barExit(motion)) {
        val interaction = remember { MutableInteractionSource() }
        Row(
            Modifier
                .clip(RoundedCornerShape(if (compact) 999.dp else 18.dp))
                .background(scheme.primaryContainer)
                .padding(start = 16.dp, end = if (compact) 6.dp else 12.dp, top = if (compact) 6.dp else 12.dp, bottom = if (compact) 6.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(if (compact) Modifier else Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(Res.string.welcome_update_available, offer.versionName),
                    fontFamily = font,
                    fontSize = if (compact) 14.sp else 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onPrimaryContainer,
                    maxLines = 1,
                )
                if (!compact) {
                    Text(
                        stringResource(Res.string.welcome_update_installed, offer.installedVersionName),
                        fontFamily = font,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            Box(
                Modifier
                    .height(if (compact) 36.dp else 40.dp)
                    .adminPress(interaction)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = offer.onInstall)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(Res.string.welcome_update_install), fontFamily = font, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimary)
            }
        }
    }
}
