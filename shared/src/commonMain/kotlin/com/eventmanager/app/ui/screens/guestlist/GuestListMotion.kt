package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.eventmanager.app.ui.components.admin.adminMotionOn
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Particle(val angle: Float, val speed: Float, val size: Float, val color: Color, val spin: Float)

/**
 * A small burst of confetti from the middle of its box, played each time [burst] grows.
 * Drawn over the content, never blocks clicks. Nothing is drawn when animations are off.
 */
@Composable
internal fun ConfettiBurst(burst: Int, modifier: Modifier = Modifier) {
    if (!adminMotionOn() || burst == 0) return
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
