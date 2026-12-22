package com.eventmanager.app.ui.screens.benefits

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Follows the "page animations" setting: when false, every change on the benefits page is instant. */
internal val LocalBenefitsMotion = compositionLocalOf { true }

private val SoftEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
internal fun <T> benefitsTween(durationMillis: Int = 260): FiniteAnimationSpec<T> =
    if (LocalBenefitsMotion.current) tween(durationMillis, easing = SoftEasing) else snap()

@Composable
internal fun <T> benefitsSpring(stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> =
    if (LocalBenefitsMotion.current) spring(dampingRatio = 0.88f, stiffness = stiffness) else snap()

/** A number that counts up to [target] the first time it shows, then glides to each new value. */
@Composable
internal fun animatedCount(target: Double): Double {
    val motion = LocalBenefitsMotion.current
    val value = remember { Animatable(if (motion) 0f else target.toFloat()) }
    LaunchedEffect(target, motion) {
        if (motion) value.animateTo(target.toFloat(), tween(900, easing = SoftEasing)) else value.snapTo(target.toFloat())
    }
    return value.value.toDouble()
}

/**
 * Sections settle into place one after the other when the page opens: a short fade while they
 * rise a few pixels. [order] staggers them.
 */
internal fun Modifier.entrance(order: Int): Modifier = composed {
    val motion = LocalBenefitsMotion.current
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            delay(order * 70L)
            progress.animateTo(1f, tween(420, easing = SoftEasing))
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 14.dp.toPx()
    }
}

/** Push and pop between the phone screens, the outgoing one moving a little behind. */
internal fun <S> AnimatedContentTransitionScope<S>.pushPop(enabled: Boolean, forward: Boolean): ContentTransform {
    if (!enabled) return EnterTransition.None togetherWith ExitTransition.None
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
 * A panel that lets the admin's topographic or arcs background show through a little, while text
 * stays on a near opaque surface.
 */
@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    alpha: Float = 0.9f,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = shape,
        color = scheme.surface.copy(alpha = alpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        content = content,
    )
}

/** Row background that brightens under the pointer, with a short fade. */
@Composable
internal fun Modifier.rowHighlight(shape: Shape? = null, onClick: (() -> Unit)?): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        if (hovered && onClick != null) scheme.onSurface.copy(alpha = 0.05f) else Color.Transparent,
        animationSpec = benefitsTween(180),
        label = "rowHighlight",
    )
    val base = if (shape != null) this.clip(shape) else this
    val painted = base.background(color).hoverable(interaction)
    return if (onClick == null) painted
    else painted.clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
}
