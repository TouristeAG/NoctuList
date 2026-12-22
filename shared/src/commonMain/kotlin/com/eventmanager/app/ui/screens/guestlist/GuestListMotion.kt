package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The page follows the same "page animations" switch as Shifts. */
@Composable
internal fun motionOn(): Boolean = LocalShiftsMotion.current

/**
 * Rows and cards arrive with a short rise and fade, one after the other. [index] sets the delay,
 * [key] replays the entrance when it changes (another day, another filter).
 */
internal fun Modifier.arrive(index: Int, key: Any?, entrance: Entrance? = null): Modifier = composed {
    if (!motionOn()) return@composed this
    // A row that only scrolls into view is there at once; waiting for it would look broken.
    val plays = remember(key) { entrance?.open ?: true }
    if (!plays) return@composed this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.snapTo(0f)
        // Waits on the frame clock, not on a timer: a timer wakes up on another thread and can
        // lock against the drawing thread in scenes without a window (the render tests).
        val wait = index.coerceIn(0, 14) * 28_000_000L
        if (wait > 0) {
            val start = withFrameNanos { it }
            while (withFrameNanos { it } - start < wait) Unit
        }
        progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 380f))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 14.dp.toPx()
    }
}

/** Open for a moment after the list changes; see [arrive]. */
internal class Entrance { var open = true }

@Composable
internal fun rememberEntrance(key: Any?): Entrance {
    val entrance = remember(key) { Entrance() }
    LaunchedEffect(entrance) {
        val start = withFrameNanos { it }
        while (withFrameNanos { it } - start < 250_000_000L) Unit
        entrance.open = false
    }
    return entrance
}

/** A short pop: scales up past its size and settles, each time [trigger] changes. */
internal fun Modifier.popOn(trigger: Any?): Modifier = composed {
    if (!motionOn()) return@composed this
    val scale = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(trigger) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        scale.snapTo(0.82f)
        scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

private class Particle(val angle: Float, val speed: Float, val size: Float, val color: Color, val spin: Float)

/**
 * A small burst of confetti from the middle of its box, played each time [burst] grows.
 * Drawn over the content, never blocks clicks. Nothing is drawn when animations are off.
 */
@Composable
internal fun ConfettiBurst(burst: Int, modifier: Modifier = Modifier) {
    if (!motionOn() || burst == 0) return
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primaryContainer, scheme.tertiaryContainer)
    val particles = remember(burst) {
        val r = Random(burst)
        List(26) { Particle(r.nextFloat() * 6.283f, 0.45f + r.nextFloat() * 0.75f, 3f + r.nextFloat() * 4f, palette[it % palette.size], r.nextFloat() * 2f - 1f) }
    }
    val t = remember(burst) { Animatable(0f) }
    LaunchedEffect(burst) { t.animateTo(1f, tween(900, easing = LinearEasing)) }
    if (t.value >= 1f) return
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val p = t.value
            val center = Offset(size.width / 2f, size.height / 2f)
            val reach = minOf(size.width, size.height) * 0.9f + 40f
            particles.forEach { part ->
                val d = reach * part.speed * (1f - (1f - p) * (1f - p))
                val gravity = p * p * 60f
                val pos = center + Offset(cos(part.angle) * d, sin(part.angle) * d + gravity)
                val a = (1f - p).coerceIn(0f, 1f)
                drawRect(
                    color = part.color.copy(alpha = a),
                    topLeft = pos,
                    size = androidx.compose.ui.geometry.Size(part.size * 1.6f, part.size * (0.6f + 0.4f * cos(p * 12f * part.spin))),
                )
            }
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
