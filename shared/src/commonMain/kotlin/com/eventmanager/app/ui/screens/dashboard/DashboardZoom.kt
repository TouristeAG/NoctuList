package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.not_enough_data
import com.eventmanager.app.ui.components.LocalStatsLook
import com.eventmanager.app.ui.components.OpenedStat
import com.eventmanager.app.ui.components.StatsFocus
import com.eventmanager.app.ui.components.StatsLook
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.FullScreenPageSystemBars
import com.eventmanager.app.ui.components.admin.adminDialogDrawsScrim
import com.eventmanager.app.ui.components.admin.adminDialogProperties
import com.eventmanager.app.ui.components.admin.fullScreenPageDialogProperties
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val PanelShape = RoundedCornerShape(26.dp)

private val SheetShape = RoundedCornerShape(0.dp)

/** Text and strokes grow a little too, so the chart is easier to read and not only wider. */
private const val ZOOM = 1.15f

/** Everything around the plot inside its card: margins, title, description, dates and legend. */
private val AroundPlot = 130.dp

/**
 * One statistic in large. The panel grows out of the card that was clicked and goes back into it when closed.
 * [chart] draws the charts of its chapter; only the one that was opened shows. [fullScreen] is the phone
 * form: the panel covers the whole screen like a sheet, the period sits on top and nothing is enlarged.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun StatZoom(stat: OpenedStat, periodPicker: @Composable (Dp) -> Unit, onClosed: () -> Unit, fullScreen: Boolean = false, chart: @Composable () -> Unit) {
    val motion = adminMotionOn()
    val density = LocalDensity.current
    val grown = remember { Animatable(if (motion) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing) {
        when {
            !motion -> grown.snapTo(if (closing) 0f else 1f)
            closing -> grown.animateTo(0f, tween(300, easing = AdminEasing))
            else -> grown.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 260f))
        }
        if (closing) onClosed()
    }
    val close = { closing = true }
    // Desktop: the panel paints its own scrim. Android: the window covers the system bars without the grey dim.
    val properties = if (adminDialogDrawsScrim) adminDialogProperties() else fullScreenPageDialogProperties(dismissOnBackPress = true)
    val zoom = if (fullScreen) 1f else ZOOM
    val shape = if (fullScreen) SheetShape else PanelShape
    Dialog(close, properties) {
        if (!adminDialogDrawsScrim) FullScreenPageSystemBars()
        CompositionLocalProvider(LocalDensity provides density) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val scheme = MaterialTheme.colorScheme
                val width = if (fullScreen) maxWidth else min(maxWidth - 48.dp, 1180.dp)
                val height = if (fullScreen) maxHeight else min(maxHeight - 48.dp, 780.dp)
                val full = with(density) {
                    Rect(
                        Offset((maxWidth - width).toPx() / 2f, (maxHeight - height).toPx() / 2f),
                        Size(width.toPx(), height.toPx()),
                    )
                }
                Box(
                    Modifier.fillMaxSize()
                        .drawBehind { drawRect(Color.Black, alpha = 0.5f * grown.value.coerceIn(0f, 1f)) }
                        .pointerInput(Unit) { detectTapGestures { close() } },
                )
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val now = lerp(stat.card, full, grown.value)
                            val panel = measurable.measure(Constraints.fixed(now.width.roundToInt().coerceAtLeast(1), now.height.roundToInt().coerceAtLeast(1)))
                            layout(constraints.maxWidth, constraints.maxHeight) { panel.place(now.left.roundToInt(), now.top.roundToInt()) }
                        }
                        // The card itself shows through at the very start and end, which hides the swap.
                        .graphicsLayer { alpha = (grown.value / 0.12f).coerceIn(0f, 1f) }
                        .shadow(18.dp, shape)
                        .clip(shape)
                        .background(scheme.surface)
                        .border(BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)), shape)
                        .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    Column(
                        Modifier
                            .layout { measurable, constraints ->
                                // Laid out once at its final size, then scaled with the panel.
                                val content = measurable.measure(Constraints.fixed(full.width.roundToInt(), full.height.roundToInt()))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    content.placeWithLayer(0, 0) {
                                        val scale = constraints.maxWidth / full.width
                                        scaleX = scale
                                        scaleY = scale
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        alpha = ((grown.value - 0.15f) / 0.5f).coerceIn(0f, 1f)
                                    }
                                }
                            }
                            .then(if (fullScreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                            .padding(if (fullScreen) 12.dp else 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (fullScreen) {
                                    // The period chips scroll sideways in the room left by the close button.
                                    Box(Modifier.weight(1f)) { if (stat.timed) periodPicker(width - 60.dp) }
                                } else {
                                    if (stat.timed) periodPicker(width - 100.dp)
                                    Spacer(Modifier.weight(1f))
                                }
                                IconButton(onClick = close, modifier = Modifier.size(42.dp)) {
                                    Icon(Icons.Default.Close, stringResource(Res.string.close), tint = scheme.onSurfaceVariant)
                                }
                            }
                            val plot = ((height - 40.dp - 48.dp) / zoom - AroundPlot).coerceIn(180.dp, 600.dp)
                            Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                                CompositionLocalProvider(
                                    LocalStatsLook provides remember(motion, stat.title, plot) { StatsLook(motion, StatsFocus(stat.title, plot)) },
                                    LocalDensity provides Density(density.density * zoom, density.fontScale),
                                ) {
                                    OrElse(chart) { NothingToDraw(stat.title, plot) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** [content], or [otherwise] while [content] draws nothing, as charts do when a period has too little data. */
@Composable
private fun OrElse(content: @Composable () -> Unit, otherwise: @Composable () -> Unit) {
    Layout(content = { otherwise(); content() }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val wide = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
        val shown = (if (measurables.size > 1) measurables.drop(1) else measurables).map { it.measure(wide) }
        layout(constraints.maxWidth, shown.maxOf { it.height }) { shown.forEach { it.place(0, 0) } }
    }
}

@Composable
private fun NothingToDraw(title: String, plot: Dp) {
    // Charts take a moment to calculate; the message must not flash before them.
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(500); late = true }
    val alpha by animateFloatAsState(if (late) 1f else 0f, com.eventmanager.app.ui.components.admin.adminTween(220), label = "nothingToDraw")
    Column(Modifier.fillMaxWidth().padding(20.dp).graphicsLayer { this.alpha = alpha }) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(plot), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.not_enough_data), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
