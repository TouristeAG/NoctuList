package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.adminMotionOn
import kotlinx.coroutines.launch

/**
 * Motion of the booth: the preview that morphs from one screen to the next, the format that morphs from one
 * shape to the other, and the small pops of the controls. Everything follows the "Animations" setting.
 */

/** The shared transition of the booth's screens, null outside of it (tests, previews). */
@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalBoothSharedTransition = compositionLocalOf<SharedTransitionScope?> { null }

/** The enter and exit of the booth screen being drawn, null outside of the screen switch. */
internal val LocalBoothScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private const val BOOTH_PREVIEW_KEY = "booth_preview"

/** The preview flies to its new place with a soft landing, a touch of give at the end. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val BoothPreviewBounds = BoundsTransform { _, _ ->
    spring(dampingRatio = 0.84f, stiffness = 230f, visibilityThreshold = Rect.VisibilityThreshold)
}

/**
 * Marks the camera preview of a screen: when the screen changes, the preview of the old screen morphs into the
 * one of the new screen (the card of the capture screen growing into the full screen of the countdown).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.boothSharedPreview(): Modifier {
    val shared = LocalBoothSharedTransition.current ?: return this
    val scope = LocalBoothScreenScope.current ?: return this
    if (!adminMotionOn()) return this
    return with(shared) {
        this@boothSharedPreview.sharedElement(
            state = rememberSharedContentState(BOOTH_PREVIEW_KEY),
            animatedVisibilityScope = scope,
            boundsTransform = BoothPreviewBounds,
        )
    }
}

/** A corner radius that goes from [from] to [to] while the screen comes in, [to] at once outside of the switch. */
@Composable
internal fun boothEnteringCorner(from: Dp, to: Dp): Dp {
    val scope = LocalBoothScreenScope.current ?: return to
    if (!adminMotionOn()) return to
    val corner = scope.transition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.9f, stiffness = 260f) },
        label = "booth_preview_corner",
    ) { state -> if (state == EnterExitState.Visible) to else from }
    // A spring can overshoot a little past its target: a radius never goes below zero.
    return corner.value.coerceAtLeast(0.dp)
}

/** A value that goes from [from] to [to] while the screen comes in, [to] at once outside of the switch. */
@Composable
internal fun boothEnteringFloat(from: Float, to: Float): Float {
    val scope = LocalBoothScreenScope.current ?: return to
    if (!adminMotionOn() || from == to) return to
    val value = scope.transition.animateFloat(
        transitionSpec = { spring(dampingRatio = 0.9f, stiffness = 200f) },
        label = "booth_entering_float",
    ) { state -> if (state == EnterExitState.Visible) to else from }
    return value.value.coerceIn(minOf(from, to), maxOf(from, to))
}

/** The spring of the format morph: quick, with a small settle so the new shape feels like it snaps in. */
@Composable
internal fun boothMorphSpec(): FiniteAnimationSpec<Float> =
    if (adminMotionOn()) spring(dampingRatio = 0.72f, stiffness = 340f) else snap()

/** A bouncy spring for the small things that pop (a chosen format, a check, a count). */
internal fun <T> boothBounce(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)

/**
 * Pops the content each time [selected] turns true: it shrinks a little, then springs back past its size, with a
 * small turn when [wiggle] is set. Nothing on the first composition and nothing when it turns false.
 */
internal fun Modifier.selectPop(selected: Boolean, wiggle: Boolean = false): Modifier = composed {
    if (!adminMotionOn()) return@composed this
    val scale = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(selected) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (!selected) return@LaunchedEffect
        scale.snapTo(0.78f)
        if (wiggle) turn.snapTo(-9f)
        kotlinx.coroutines.coroutineScope {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 520f)) }
            if (wiggle) launch { turn.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 420f)) }
        }
    }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        rotationZ = turn.value
    }
}

/** A short beat each time [trigger] changes: grows a little and settles. For the countdown ring. */
internal fun Modifier.beatOn(trigger: Any?, amount: Float = 0.07f): Modifier = composed {
    if (!adminMotionOn()) return@composed this
    val scale = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        scale.snapTo(1f + amount)
        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Default radius of the capture preview card, the radius the full-screen stage grows from. */
internal val BoothPreviewCorner = 28.dp
