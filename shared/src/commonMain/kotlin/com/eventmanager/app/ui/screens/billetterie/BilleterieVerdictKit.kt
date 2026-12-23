package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The four answers of the door. Everything that lets someone in is green, whatever the category,
 * so untrained staff read it at a glance.
 */
enum class VerdictTone { Granted, Used, Refused, Pending }

/** Fixed colours: the verdict must look the same in every theme of the app. */
object VerdictColors {
    val Granted = Color(0xFF17663A)
    val Used = Color(0xFF7A5800)
    val Refused = Color(0xFFA8261C)
    /** An action is still needed (swipe to validate). */
    val Pending = Color(0xFF24222A)
    /** The scanner itself is always dark. */
    val Scanner = Color(0xFF0F0E12)
    val ScannerCard = Color(0xFF1C1A21)
    val ScannerLine = Color(0xFF34303B)
    val Mint = Color(0xFF7BD89F)
    /** Text on any verdict colour. */
    val OnVerdict = Color.White
    val OnVerdictMuted = Color.White.copy(alpha = 0.82f)
    /** Cards inside a verdict screen. */
    val Glass = Color.White.copy(alpha = 0.12f)
    val GlassStrong = Color.White.copy(alpha = 0.18f)
}

fun VerdictTone.color(): Color = when (this) {
    VerdictTone.Granted -> VerdictColors.Granted
    VerdictTone.Used -> VerdictColors.Used
    VerdictTone.Refused -> VerdictColors.Refused
    VerdictTone.Pending -> VerdictColors.Pending
}

/**
 * Full screen verdict background. When [tone] changes (a scan arrives, a swipe validates), the
 * new colour floods out from [origin] (fraction of the box, default the emblem spot) over the old
 * one, with a soft light at the top so the colour has depth. Without animations it just switches.
 */
@Composable
fun VerdictStage(
    tone: VerdictTone,
    modifier: Modifier = Modifier,
    origin: Offset = Offset(0.5f, 0.28f),
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = LocalAdminMotion.current
    var under by remember { mutableStateOf(if (motion) VerdictColors.Scanner else tone.color()) }
    var over by remember { mutableStateOf(tone.color()) }
    val flood = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(tone, motion) {
        val target = tone.color()
        if (!motion) {
            under = target; over = target; flood.snapTo(1f); return@LaunchedEffect
        }
        if (target == over && flood.value >= 1f) return@LaunchedEffect
        under = if (flood.value >= 1f) over else under
        over = target
        flood.snapTo(0f)
        flood.animateTo(1f, tween(620, easing = AdminEasing))
        under = target
    }
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(under)
                val p = flood.value
                if (p > 0f) {
                    val c = Offset(size.width * origin.x, size.height * origin.y)
                    val far = hypot(maxOf(c.x, size.width - c.x), maxOf(c.y, size.height - c.y))
                    drawCircle(over, radius = far * p, center = c)
                }
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(size.width * origin.x, size.height * origin.y),
                        radius = maxOf(size.width, size.height) * 0.7f,
                    ),
                )
            },
        content = content,
    )
}

/**
 * The big sign of a verdict, played once per [playKey]:
 * - Granted: the disc pops with a little overshoot, the check draws itself, two rings spread out
 *   and confetti bursts (the "c'est bon" moment).
 * - Used: the clock sign swings like a small bell.
 * - Refused: the cross draws itself and the disc shakes sideways.
 * A phone buzzes once for granted and twice for refused.
 */
@Composable
fun VerdictEmblem(
    tone: VerdictTone,
    playKey: Any?,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    confetti: Boolean = true,
) {
    val motion = LocalAdminMotion.current
    val haptic = LocalHapticFeedback.current
    val pop = remember(playKey) { Animatable(if (motion) 0f else 1f) }
    val draw = remember(playKey) { Animatable(if (motion) 0f else 1f) }
    val ring = remember(playKey) { Animatable(if (motion) 0f else 1f) }
    val shake = remember(playKey) { Animatable(0f) }
    val burst = remember(playKey) { Animatable(if (motion) 0f else 1f) }

    LaunchedEffect(playKey, tone, motion) {
        when (tone) {
            VerdictTone.Granted -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            VerdictTone.Refused -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                kotlinx.coroutines.delay(140)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            else -> Unit
        }
    }
    LaunchedEffect(playKey, motion) {
        if (!motion) return@LaunchedEffect
        coroutineScope {
            launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 340f)) }
            launch {
                kotlinx.coroutines.delay(140)
                draw.animateTo(1f, tween(380, easing = AdminEasing))
            }
            launch {
                kotlinx.coroutines.delay(180)
                ring.animateTo(1f, tween(900, easing = AdminEasing))
            }
            if (tone == VerdictTone.Granted && confetti) {
                launch {
                    kotlinx.coroutines.delay(220)
                    burst.animateTo(1f, tween(1500, easing = LinearEasing))
                }
            }
            when (tone) {
                VerdictTone.Refused -> launch {
                    kotlinx.coroutines.delay(300)
                    for (x in listOf(-14f, 12f, -9f, 6f, -3f, 0f)) shake.animateTo(x, tween(55))
                }
                VerdictTone.Used -> launch {
                    kotlinx.coroutines.delay(260)
                    for (x in listOf(-16f, 13f, -9f, 5f, 0f)) shake.animateTo(x, tween(110))
                }
                else -> Unit
            }
        }
    }

    val particles = remember(playKey) { confettiParticles(Random(playKey.hashCode())) }

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // Confetti may fly well outside the emblem: drawn unclipped around it.
        if (tone == VerdictTone.Granted && confetti && motion && burst.value in 0.001f..0.999f) {
            Canvas(Modifier.size(size)) {
                val p = burst.value
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val reach = this.size.minDimension * 3.2f
                particles.forEach { part ->
                    val travel = reach * part.speed * (1f - (1f - p) * (1f - p) * (1f - p))
                    val fall = p * p * this.size.minDimension * 2.2f
                    val pos = c + Offset(cos(part.angle) * travel, sin(part.angle) * travel * 0.8f + fall)
                    val alpha = (1f - p * p).coerceIn(0f, 1f)
                    rotate(part.spin * p * 720f, pivot = pos) {
                        if (part.round) {
                            drawCircle(part.color.copy(alpha = alpha), radius = part.size * 0.55f, center = pos)
                        } else {
                            drawRect(
                                part.color.copy(alpha = alpha),
                                topLeft = pos - Offset(part.size, part.size * 0.35f),
                                size = Size(part.size * 2f, part.size * 0.7f),
                            )
                        }
                    }
                }
            }
        }
        // Spreading rings.
        if (motion && ring.value < 1f) {
            Canvas(Modifier.size(size)) {
                val base = this.size.minDimension / 2f
                listOf(0f, 0.22f).forEach { lag ->
                    val t = ((ring.value - lag) / (1f - lag)).coerceIn(0f, 1f)
                    if (t > 0f) {
                        drawCircle(
                            Color.White.copy(alpha = (1f - t) * 0.55f),
                            radius = base * (0.9f + t * 1.1f),
                            style = Stroke(width = (6f * (1f - t) + 1f) * density),
                        )
                    }
                }
            }
        }
        Canvas(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = pop.value; scaleY = pop.value
                    translationX = shake.value * density
                    rotationZ = if (tone == VerdictTone.Used) shake.value * 0.9f else 0f
                },
        ) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(Color.White.copy(alpha = 0.18f), radius = r, center = c)
            drawCircle(Color.White, radius = r * 0.78f, center = c)
            val ink = tone.color()
            val stroke = Stroke(width = r * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (tone) {
                VerdictTone.Granted, VerdictTone.Pending -> {
                    val path = Path().apply {
                        moveTo(c.x - r * 0.36f, c.y + r * 0.02f)
                        lineTo(c.x - r * 0.10f, c.y + r * 0.28f)
                        lineTo(c.x + r * 0.40f, c.y - r * 0.26f)
                    }
                    drawPath(trimmed(path, draw.value), ink, style = stroke)
                }
                VerdictTone.Refused -> {
                    val a = r * 0.30f
                    val first = (draw.value * 2f).coerceIn(0f, 1f)
                    val second = (draw.value * 2f - 1f).coerceIn(0f, 1f)
                    drawLine(ink, c + Offset(-a, -a), c + Offset(-a + 2 * a * first, -a + 2 * a * first), stroke.width, StrokeCap.Round)
                    if (second > 0f) {
                        drawLine(ink, c + Offset(a, -a), c + Offset(a - 2 * a * second, -a + 2 * a * second), stroke.width, StrokeCap.Round)
                    }
                }
                VerdictTone.Used -> {
                    // A clock: "already used".
                    drawCircle(ink, radius = r * 0.42f, center = c, style = Stroke(width = r * 0.12f))
                    val hand = draw.value
                    drawLine(ink, c, c + Offset(0f, -r * 0.26f * hand), r * 0.12f, StrokeCap.Round)
                    drawLine(ink, c, c + Offset(r * 0.18f * hand, r * 0.10f * hand), r * 0.12f, StrokeCap.Round)
                }
            }
        }
    }
}

private fun trimmed(path: Path, fraction: Float): Path {
    if (fraction >= 1f) return path
    val measure = PathMeasure()
    measure.setPath(path, false)
    val out = Path()
    measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), out, true)
    return out
}

private class ConfettiParticle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val color: Color,
    val spin: Float,
    val round: Boolean,
)

private val ConfettiPalette = listOf(
    Color.White,
    Color(0xFF7BD89F),
    Color(0xFFFFE08A),
    Color(0xFFD0BCFF),
    Color(0xFFB8F5CF),
    Color(0xFFFFB4D9),
)

private fun confettiParticles(r: Random): List<ConfettiParticle> = List(56) { i ->
    // Mostly upward and sideways: it rises, then falls with gravity.
    val angle = (-Math.PI / 2 + (r.nextFloat() - 0.5f) * Math.PI * 1.5).toFloat()
    ConfettiParticle(
        angle = angle,
        speed = 0.25f + r.nextFloat() * 0.75f,
        size = 4f + r.nextFloat() * 5f,
        color = ConfettiPalette[i % ConfettiPalette.size],
        spin = r.nextFloat() * 2f - 1f,
        round = r.nextFloat() < 0.3f,
    )
}
