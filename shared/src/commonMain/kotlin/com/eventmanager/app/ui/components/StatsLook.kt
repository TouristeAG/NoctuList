package com.eventmanager.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardElevation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.ui.components.admin.AdminDrawMillis
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.resources.dashboard_export_chart
import com.eventmanager.app.resources.dashboard_about_chart
import com.eventmanager.app.resources.dashboard_enlarge_chart
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * How the statistics cards are drawn. Null (the default, and what Android uses) keeps the classic
 * cards; the desktop dashboard provides one, so the same charts and exports get its look.
 */
internal class StatsLook(val motion: Boolean, val focus: StatsFocus? = null) {
    private var cards = 0
    private var claims = 0

    /**
     * Place of a card in the admin entrance. Cards that appear together come in one after the
     * other; one scrolled into view later does not wait (see [endBurst]).
     */
    fun nextIndex(): Int {
        claims++
        return (cards++).coerceAtMost(8)
    }

    /** Starts counting from the first place again once no card has appeared for a moment. Frame clock, never a timer. */
    suspend fun endBurst() {
        val mine = claims
        val start = withFrameNanos { it }
        while (withFrameNanos { it } - start < 250_000_000L) Unit
        if (mine == claims) cards = 0
    }
}

internal val LocalStatsLook = compositionLocalOf<StatsLook?> { null }

/** Draws only the statistic called [title], without its card and with a plot of [plotHeight], for the enlarged view. */
internal class StatsFocus(val title: String, val plotHeight: Dp)

/** A statistic the user clicked, with the place of its card in the window. [timed] is false when the period does not change it. */
internal class OpenedStat(val title: String, val timed: Boolean, val card: Rect)

/** Set by a page that can enlarge its statistics. */
internal val LocalStatsOpen = compositionLocalOf<((OpenedStat) -> Unit)?> { null }

/** False until the card has been on screen, so a chart further down draws when it is reached. */
private val LocalStatsSeen = compositionLocalOf { true }

/** 0 to 1 while a chart draws itself; starts again when [key] changes. Always 1 in the classic look. */
@Composable
internal fun rememberStatsDraw(key: Any?): () -> Float {
    val look = LocalStatsLook.current
    if (look == null || !look.motion) return { 1f }
    val progress = remember(key) { Animatable(0f) }
    val seen = LocalStatsSeen.current
    LaunchedEffect(progress, seen) { if (seen) progress.animateTo(1f, tween(AdminDrawMillis, delayMillis = 140, easing = AdminEasing)) }
    return { progress.value }
}

/** Keeps a title clear of the buttons in the corner of the desktop card. */
@Composable
internal fun statsHeaderRoom(): Modifier = if (LocalStatsLook.current == null) Modifier else Modifier.padding(end = 58.dp)

@Composable
internal fun statsTitleStyle(isPhone: Boolean): TextStyle =
    if (isPhone || LocalStatsLook.current != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge

@Composable
internal fun statsAxisColor(): Color =
    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (LocalStatsLook.current == null) 0.7f else 1f)

@Composable
internal fun statsAxisFont(classic: TextUnit = 9.sp): TextUnit = if (LocalStatsLook.current == null) classic else 11.sp

@Composable
internal fun statsAxisWidth(classic: Dp = 32.dp): Dp = if (LocalStatsLook.current == null) classic else classic + 10.dp

@Composable
internal fun statsPlotAlpha(isPhone: Boolean): Float =
    if (LocalStatsLook.current != null) 0f else if (isPhone) 0.15f else 0.35f

/** The desktop cards keep the description behind an icon; the enlarged view has room to show it. */
@Composable
internal fun statsShowsDescription(): Boolean = LocalStatsLook.current.let { it == null || it.focus != null }

@Composable
internal fun statsPlotHeight(classic: Dp): Dp = LocalStatsLook.current?.focus?.plotHeight ?: classic

/** A square as wide as its column, or the height of the plot in the enlarged view. */
@Composable
internal fun statsPieSize(): Modifier = LocalStatsLook.current?.focus?.let { Modifier.height(it.plotHeight) } ?: Modifier.aspectRatio(1f)

@Composable
internal fun statsPieAlignment(): Alignment.Vertical = if (LocalStatsLook.current?.focus != null) Alignment.CenterVertically else Alignment.Top

/** Dates under an enlarged line chart, each below its own point. */
@Composable
internal fun StatsDates(points: List<DataPoint>) {
    if (points.size < 2) return
    val shown = (0..5).map { it * (points.size - 1) / 5 }.distinct()
    Layout(
        content = {
            shown.forEach { Text(points[it].label, style = MaterialTheme.typography.labelSmall, color = statsAxisColor(), fontSize = statsAxisFont(), maxLines = 1) }
        },
        modifier = Modifier.fillMaxWidth().padding(start = statsAxisWidth() + 4.dp),
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(Constraints()) }
        // The plot keeps this much room on each side of its lines.
        val inset = 12.dp.toPx()
        layout(constraints.maxWidth, labels.maxOf { it.height }) {
            labels.forEachIndexed { i, label ->
                val x = inset + (constraints.maxWidth - 2 * inset) * shown[i] / (points.size - 1)
                label.place((x - label.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - label.width).coerceAtLeast(0)), 0)
            }
        }
    }
}

/** The card around one statistic. A [title] lets the user enlarge it. [nested] marks a card inside another one, which the desktop look flattens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsCard(
    modifier: Modifier,
    shape: Shape,
    colors: CardColors,
    elevation: CardElevation,
    nested: Boolean = false,
    title: String? = null,
    timed: Boolean = true,
    info: String? = null,
    onExport: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalStatsLook.current
    if (look == null) {
        Card(modifier = modifier, shape = shape, colors = colors, elevation = elevation, content = content)
        return
    }
    if (nested) {
        Column(modifier, content = content)
        return
    }
    if (look.focus != null) {
        if (title != look.focus.title) return
        Box(modifier) {
            Column(content = content)
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) { ExportButton(onExport) }
        }
        return
    }
    val scheme = MaterialTheme.colorScheme
    val open = LocalStatsOpen.current.takeIf { title != null }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val lift by animateFloatAsState(if (pressed) -1f else if (hovered) 1f else 0f, if (look.motion) spring(dampingRatio = 0.88f, stiffness = 500f) else snap(), label = "statLift")
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var seen by remember { mutableStateOf(!look.motion) }
    // The admin entrance, played when the card first shows on screen, so a chart further down rises when it is reached.
    val order = remember(seen) { if (seen && look.motion) look.nextIndex() else 0 }
    LaunchedEffect(seen) { if (seen && look.motion) look.endBurst() }
    Surface(
        modifier = (if (seen) Modifier else Modifier.onGloballyPositioned { if (it.boundsInWindow().height > 0f) seen = true })
            .then(if (look.motion) Modifier.adminEntrance(order, key = seen) else Modifier)
            .graphicsLayer {
                translationY = -lift.coerceAtLeast(0f) * 2.dp.toPx()
                scaleX = 1f + lift * 0.008f
                scaleY = scaleX
            }
            .then(modifier),
        shape = RoundedCornerShape(22.dp),
        color = com.eventmanager.app.ui.components.admin.adminCardColor(),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, lerp(com.eventmanager.app.ui.components.admin.adminBorderColor(), scheme.primary.copy(alpha = 0.55f), lift.coerceIn(0f, 1f))),
        shadowElevation = com.eventmanager.app.ui.components.admin.adminLift(),
    ) {
        val clicks = if (open == null || title == null) Modifier else Modifier
            .onGloballyPositioned { place[0] = it }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interaction, indication = null, onClickLabel = stringResource(Res.string.dashboard_enlarge_chart)) {
                place[0]?.takeIf { it.isAttached }?.let { open(OpenedStat(title, timed, Rect(it.positionInWindow(), it.size.toSize()))) }
            }
        Box(clicks) {
            CompositionLocalProvider(LocalStatsSeen provides seen) { Column(content = content) }
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                if (!info.isNullOrBlank()) InfoButton(info)
                ExportButton(onExport)
            }
        }
    }
}

@Composable
private fun ExportButton(onExport: (() -> Unit)?) {
    if (onExport == null) return
    val label = stringResource(Res.string.dashboard_export_chart)
    CornerTip(label) {
        IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.FileDownload, label, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The "i" of a statistic: a tap or a click shows what the figure is, on every platform (a plain
 * tooltip opens only on hover or long press, so a tap on a phone did nothing). The explanation stays
 * until a tap elsewhere; hovering still shows it on desktop.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoButton(text: String) {
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text, Modifier.widthIn(max = 300.dp)) } },
        state = state,
    ) {
        IconButton(onClick = { scope.launch { state.show() } }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.Info, stringResource(Res.string.dashboard_about_chart), Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CornerTip(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text, Modifier.widthIn(max = 260.dp)) } },
        state = rememberTooltipState(),
        content = content,
    )
}

/** A stack of statistics. The desktop look lets its own grid place each card, so nothing wraps them there. */
@Composable
internal fun StatsGroup(content: @Composable () -> Unit) {
    if (LocalStatsLook.current != null) {
        content()
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
    }
}

/** Series names under a chart; the desktop look wraps them so none is cut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsLegend(content: @Composable () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    if (LocalStatsLook.current == null) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) { content() }
    } else {
        FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
