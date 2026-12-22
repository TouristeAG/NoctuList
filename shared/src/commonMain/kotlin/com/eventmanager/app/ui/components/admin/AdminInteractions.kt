package com.eventmanager.app.ui.components.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------- Press and hover ----------

/** Scale of a small control (pill, round button, day) while pressed. */
const val AdminPressScale = 0.96f
/** Scale of a big target (row, card) while pressed: a hint, not a jump. */
const val AdminRowPressScale = 0.985f
/** Scale of a small control under the pointer on desktop. */
const val AdminHoverScale = 1.03f

/**
 * The one press feedback of the admin pages: the element gives a little under the finger and,
 * for small controls on desktop, lifts slightly under the pointer. Off with the animations setting.
 */
@Composable
fun Modifier.adminPress(
    interaction: InteractionSource,
    pressedScale: Float = AdminPressScale,
    hoverScale: Float = 1f,
): Modifier {
    if (!LocalAdminMotion.current) return this
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        when {
            pressed -> pressedScale
            hovered -> hoverScale
            else -> 1f
        },
        spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "adminPress",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Rotation of every "open / close" arrow (pickers, expandable cards, menus). */
@Composable
fun adminChevronRotation(open: Boolean, openDegrees: Float = 180f): Float {
    val rotation by animateFloatAsState(if (open) openDegrees else 0f, adminTween(200), label = "adminChevron")
    return rotation
}

// ---------- Progress, bars and charts ----------

/** Duration of every bar fill and chart drawing. Same curve as the counting figures. */
const val AdminDrawMillis = 900

/**
 * A progress value (0..1) that fills from empty the first time it is shown, then glides to new
 * values: progress bars, share bars, rings.
 */
@Composable
fun animatedProgress(target: Float): Float {
    val motion = LocalAdminMotion.current
    val value = remember { Animatable(if (motion) 0f else target) }
    LaunchedEffect(target, motion) {
        if (motion) value.animateTo(target, tween(AdminDrawMillis, easing = AdminEasing)) else value.snapTo(target)
    }
    return value.value
}

// ---------- Side panels and dialogs ----------

/** A detail panel that comes in from the end edge (Shifts details, Intégration person). */
fun panelEnter(enabled: Boolean): EnterTransition =
    if (!enabled) EnterTransition.None
    else slideInHorizontally(spring<IntOffset>(dampingRatio = 0.9f, stiffness = 420f)) { it / 3 } + fadeIn(tween(220, easing = AdminEasing))

fun panelExit(enabled: Boolean): ExitTransition =
    if (!enabled) ExitTransition.None
    else slideOutHorizontally(tween(200, easing = AdminEasing)) { it / 3 } + fadeOut(tween(160))

/** A window or full-screen profile opening: grows a little while it fades in. */
fun dialogEnter(enabled: Boolean): EnterTransition =
    if (!enabled) EnterTransition.None
    else scaleIn(spring(dampingRatio = 0.9f, stiffness = 520f), initialScale = 0.96f) + fadeIn(tween(200, easing = AdminEasing))

fun dialogExit(enabled: Boolean): ExitTransition =
    if (!enabled) ExitTransition.None
    else scaleOut(tween(160, easing = AdminEasing), targetScale = 0.97f) + fadeOut(tween(150))

/**
 * Content of a dialog window that opens and closes with [dialogEnter] / [dialogExit]. Call the
 * `close` given to [content] instead of the dismiss callback: the window plays its exit, then
 * [onDismissed] runs. With animations off it closes at once.
 */
@Composable
fun AdminDialogMotion(
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val motion = LocalAdminMotion.current
    val state = remember { MutableTransitionState(!motion).apply { targetState = true } }
    val close: () -> Unit = remember(motion) {
        { if (motion) state.targetState = false else onDismissed() }
    }
    LaunchedEffect(state.currentState, state.isIdle) {
        if (state.isIdle && !state.currentState && !state.targetState) onDismissed()
    }
    AnimatedVisibility(visibleState = state, enter = dialogEnter(motion), exit = dialogExit(motion), modifier = modifier) {
        content(close)
    }
}

// ---------- Success moments ----------

/** A check that pops in with a little overshoot while a ring spreads out and fades behind it. */
@Composable
fun SuccessCheck(animate: Boolean, diameter: Dp = 52.dp, tint: Color = positiveColor()) {
    val play = animate && LocalAdminMotion.current
    val scale = remember { Animatable(if (play) 0f else 1f) }
    val ring = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(play) {
        if (!play) return@LaunchedEffect
        kotlinx.coroutines.coroutineScope {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 380f)) }
            launch { ring.animateTo(1f, tween(700, easing = AdminEasing)) }
        }
    }
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        if (ring.value < 1f) {
            Canvas(Modifier.size(diameter)) {
                val r = size.minDimension / 2f * (0.6f + ring.value * 0.9f)
                drawCircle(
                    tint.copy(alpha = (1f - ring.value) * 0.6f),
                    radius = r,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 4.dp.toPx() * (1f - ring.value) + 1f),
                )
            }
        }
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(diameter * 0.85f).graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        )
    }
}

private class Particle(val angle: Float, val speed: Float, val size: Float, val color: Color, val spin: Float)

/**
 * A small burst of confetti from the middle of its box, played each time [burst] grows: the
 * admin's "everything done" moment. Drawn over the content, never blocks clicks. Nothing is
 * drawn when animations are off.
 */
@Composable
fun ConfettiBurst(burst: Int, modifier: Modifier = Modifier) {
    if (!LocalAdminMotion.current || burst == 0) return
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
                    size = Size(part.size * 1.6f, part.size * (0.6f + 0.4f * cos(p * 12f * part.spin))),
                )
            }
        }
    }
}
