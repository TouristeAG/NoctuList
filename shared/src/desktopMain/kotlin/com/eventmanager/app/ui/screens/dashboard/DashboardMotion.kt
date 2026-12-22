package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion
import kotlin.math.roundToInt

private val Glide = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** A block rises into place when the page opens, each one a little after the previous. */
@Composable
internal fun Modifier.riseIn(order: Int): Modifier {
    val motion = LocalShiftsMotion.current
    val shown = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(560, delayMillis = order * 55, easing = Glide)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 24.dp.toPx()
        val scale = 0.985f + 0.015f * shown.value
        scaleX = scale
        scaleY = scale
    }
}

/** Gives a little under the finger and lifts slightly under the pointer. */
@Composable
internal fun Modifier.springy(interaction: InteractionSource, hoverScale: Float = 1.015f): Modifier {
    if (!LocalShiftsMotion.current) return this
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.96f else if (hovered) hoverScale else 1f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "springy",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Progress of a bar towards [target], starting from empty the first time. */
@Composable
internal fun rememberFill(target: Float, delayMillis: Int = 220): () -> Float {
    val motion = LocalShiftsMotion.current
    val fill = remember { Animatable(if (motion) 0f else target) }
    LaunchedEffect(target, motion) {
        if (motion) fill.animateTo(target, tween(900, delayMillis = if (fill.value == 0f) delayMillis else 0, easing = Glide)) else fill.snapTo(target)
    }
    return { fill.value }
}

/** A figure that counts up to its value, and glides to the next one when the data changes. */
@Composable
internal fun CountUp(value: Double, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, format: (Double) -> String = { it.roundToInt().toString() }) {
    val motion = LocalShiftsMotion.current
    val shown = remember { Animatable(if (motion) 0f else 1f) }
    val from = remember { doubleArrayOf(0.0, value) }
    LaunchedEffect(value, motion) {
        if (!motion) { from[1] = value; shown.snapTo(1f); return@LaunchedEffect }
        val current = from[0] + (from[1] - from[0]) * shown.value
        from[0] = current
        from[1] = value
        shown.snapTo(0f)
        shown.animateTo(1f, tween(850, easing = Glide))
    }
    val now = if (shown.value >= 1f) value else from[0] + (from[1] - from[0]) * shown.value
    Text(format(now), modifier.clearAndSetSemantics { contentDescription = format(value) }, color = color, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

/** Text whose changed characters roll up or down, for the clock and the counter. */
@Composable
internal fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, up: Boolean = true) {
    val motion = LocalShiftsMotion.current
    val tabular = style.copy(fontFeatureSettings = "tnum")
    Row(modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { i, char ->
            // Counted from the right, so units stay units when a digit is added.
            key(text.length - i) {
                if (!motion) {
                    Text(char.toString(), color = color, style = tabular)
                } else {
                    AnimatedContent(
                        targetState = char,
                        transitionSpec = {
                            val slide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.8f, stiffness = 420f)
                            val sign = if (up) 1 else -1
                            (slideInVertically(slide) { it * sign / 2 } + fadeIn(tween(160))) togetherWith
                                (slideOutVertically(slide) { -it * sign / 2 } + fadeOut(tween(110)))
                        },
                        modifier = Modifier.clipToBounds(),
                        label = "rolling",
                    ) { Text(it.toString(), color = color, style = tabular) }
                }
            }
        }
    }
}
