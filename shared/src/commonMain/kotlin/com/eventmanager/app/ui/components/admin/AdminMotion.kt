package com.eventmanager.app.ui.components.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.ui.platform.AppAppearanceState

/**
 * Follows the "Animations" setting for every admin page. When false, every change is instant.
 * A page or a test can also turn it off for its own part; [adminMotionOn] then reads both, so a
 * window or a dialog with no provider above it still follows the setting.
 */
val LocalAdminMotion = compositionLocalOf { true }

/** Gives the "Animations" setting to everything below. Kept for the page roots that call it. */
@Composable
fun ProvideAdminMotion(settings: SettingsManager, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAdminMotion provides AppAppearanceState.animations, content = content)
}

/** True when the admin pages may animate: the "Animations" setting and the local switch above. */
@Composable
fun adminMotionOn(): Boolean = LocalAdminMotion.current && AppAppearanceState.animations

/** The one easing of the admin pages: quick start, long soft landing. */
val AdminEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** A soft spring that settles without bouncing, or an instant change when animations are off. */
@Composable
fun <T> adminSpring(stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> =
    if (adminMotionOn()) spring(dampingRatio = 0.88f, stiffness = stiffness) else snap()

@Composable
fun <T> adminTween(durationMillis: Int = 260): FiniteAnimationSpec<T> =
    if (adminMotionOn()) tween(durationMillis, easing = AdminEasing) else snap()

/** Content swap: the new view fades in while settling from a slight zoom; the old one just fades. */
fun fadeThrough(enabled: Boolean): ContentTransform =
    if (!enabled) noContentTransform()
    else (fadeIn(tween(280, delayMillis = 60, easing = AdminEasing)) + scaleIn(tween(320, easing = AdminEasing), initialScale = 0.985f)) togetherWith
        fadeOut(tween(120))

/** Push and pop between phone screens, with the outgoing screen moving a little behind. */
fun <S> AnimatedContentTransitionScope<S>.pushPop(enabled: Boolean, forward: Boolean): ContentTransform {
    if (!enabled) return noContentTransform()
    val slide = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 420f)
    return if (forward) {
        (slideInHorizontally(slide) { it } + fadeIn(tween(200))) togetherWith
            (slideOutHorizontally(slide) { -it / 4 } + fadeOut(tween(220)))
    } else {
        (slideInHorizontally(slide) { -it / 4 } + fadeIn(tween(220))) togetherWith
            (slideOutHorizontally(slide) { it } + fadeOut(tween(200)))
    }
}

/**
 * Moving to the next or previous week, month or period: the new one slides in from the side it
 * comes from. [forward] true means later in time.
 */
fun slideThrough(enabled: Boolean, forward: Boolean): ContentTransform {
    if (!enabled) return noContentTransform()
    val slide = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 480f)
    return if (forward) {
        (slideInHorizontally(slide) { it / 3 } + fadeIn(tween(220, easing = AdminEasing))) togetherWith
            (slideOutHorizontally(slide) { -it / 3 } + fadeOut(tween(140)))
    } else {
        (slideInHorizontally(slide) { -it / 3 } + fadeIn(tween(220, easing = AdminEasing))) togetherWith
            (slideOutHorizontally(slide) { it / 3 } + fadeOut(tween(140)))
    }
}

/** No movement at all, size included: what every content swap becomes with the animations off. */
fun noContentTransform(): ContentTransform = ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

/**
 * The default swap of AnimatedContent (a short fade and zoom), or nothing when [enabled] is
 * false. For the swaps that kept Compose's default look.
 */
fun defaultContentSwap(enabled: Boolean): ContentTransform =
    if (!enabled) noContentTransform()
    else (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.92f)) togetherWith fadeOut(tween(90))

/** The default AnimatedVisibility of a column (fade and unfold), or nothing when [enabled] is false. */
fun defaultEnter(enabled: Boolean): EnterTransition =
    if (enabled) fadeIn() + expandVertically() else EnterTransition.None

fun defaultExit(enabled: Boolean): ExitTransition =
    if (enabled) fadeOut() + shrinkVertically() else ExitTransition.None

/** A size change that animates only when the animations are on. */
fun Modifier.adminContentSize(durationMillis: Int = 220): Modifier = composed {
    if (adminMotionOn()) animateContentSize(tween(durationMillis, easing = AdminEasing)) else this
}

fun barEnter(enabled: Boolean, clip: Boolean = true): EnterTransition =
    if (enabled) expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f), clip = clip) + fadeIn(tween(180)) else EnterTransition.None

fun barExit(enabled: Boolean, clip: Boolean = true): ExitTransition =
    if (enabled) shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 500f), clip = clip) + fadeOut(tween(140)) else ExitTransition.None

/** The same, sideways: for a pill that appears at the end of a row. */
fun pillEnter(enabled: Boolean): EnterTransition =
    if (enabled) expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeIn(tween(180)) else EnterTransition.None

fun pillExit(enabled: Boolean): ExitTransition =
    if (enabled) shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeOut(tween(140)) else ExitTransition.None

/** Open for a moment after a list is shown or changes; rows that only scroll in later skip [adminEntrance]. */
class AdminEntrance internal constructor() { var open = true }

@Composable
fun rememberAdminEntrance(key: Any?): AdminEntrance {
    val entrance = remember(key) { AdminEntrance() }
    LaunchedEffect(entrance) {
        val start = withFrameNanos { it }
        while (withFrameNanos { it } - start < 300_000_000L) Unit
        entrance.open = false
    }
    return entrance
}

/**
 * Rows and cards arrive one after the other with a short rise and fade: the same entrance on
 * every admin page. [index] sets the delay (30 ms each, capped), [key] replays it when it
 * changes (another day, another filter). Pass [entrance] in lazy lists so rows that scroll into
 * view later appear at once.
 *
 * Waits on the frame clock, never on a timer: a timer can lock against the drawing thread in
 * the render tests.
 */
fun Modifier.adminEntrance(index: Int, key: Any? = Unit, entrance: AdminEntrance? = null): Modifier = composed {
    if (!adminMotionOn()) return@composed this
    val plays = remember(key) { entrance?.open ?: true }
    if (!plays) return@composed this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.snapTo(0f)
        val wait = index.coerceIn(0, 12) * 30_000_000L
        if (wait > 0) {
            val start = withFrameNanos { it }
            while (withFrameNanos { it } - start < wait) Unit
        }
        progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 380f))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 16.dp.toPx()
    }
}

/** A short pop: scales up past its size and settles, each time [trigger] changes. */
fun Modifier.popOn(trigger: Any?): Modifier = composed {
    if (!adminMotionOn()) return@composed this
    val scale = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(trigger) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        scale.snapTo(0.82f)
        scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** A count that rolls up or down when it changes: chips, badges, small totals. */
@Composable
fun RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelMedium,
    fontWeight: FontWeight = FontWeight.Bold,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
) {
    val motion = adminMotionOn()
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            if (!motion) noContentTransform()
            else {
                val up = targetState > initialState
                (slideInVertically(tween(220, easing = AdminEasing)) { if (up) it else -it } + fadeIn(tween(220))) togetherWith
                    (slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(160)))
            }
        },
        label = "rollingNumber",
    ) { shown ->
        Text(shown.toString(), style = androidx.compose.material3.LocalTextStyle.current + style, fontWeight = fontWeight, color = color, maxLines = 1)
    }
}

/**
 * A headline figure that counts up from zero the first time it is shown, then glides to new
 * values. Returns the value to draw.
 */
@Composable
fun animatedCount(target: Double, durationMillis: Int = 900): Double {
    val motion = adminMotionOn()
    val value = remember { Animatable(if (motion) 0f else target.toFloat()) }
    LaunchedEffect(target, motion) {
        if (motion) value.animateTo(target.toFloat(), tween(durationMillis, easing = AdminEasing)) else value.snapTo(target.toFloat())
    }
    return value.value.toDouble()
}
