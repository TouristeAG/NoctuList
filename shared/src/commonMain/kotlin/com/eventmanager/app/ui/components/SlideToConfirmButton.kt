package com.eventmanager.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.positiveColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Green of a validated swipe on a dark verdict screen. */
internal val SwipeDoneOnDark = Color(0xFF2E9E5B)

/**
 * Swipe to validate an entry: a real gesture, not a tap, so a validation is always deliberate.
 * The thumb invites a swipe with a small nudge, a light runs across the label, the fill follows
 * the finger, and past 85 % the track turns green with a check that pops in. Released early, the
 * thumb springs back. Enter or Space also validate (keyboard, accessibility).
 *
 * [onDark] is the look on a coloured verdict screen; otherwise it sits on a normal surface.
 */
@Composable
fun SlideToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isConfirmed: Boolean = false,
    onDark: Boolean = false,
    doneText: String = "",
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val motion = LocalAdminMotion.current
    val latestOnConfirm by rememberUpdatedState(onConfirm)
    val scheme = MaterialTheme.colorScheme

    val trackHeight = 64.dp
    val thumbSize = 54.dp
    val inset = 5.dp
    val thumbPx = with(density) { thumbSize.toPx() }
    val insetPx = with(density) { inset.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val maxOffset = (trackWidthPx - thumbPx - insetPx * 2).coerceAtLeast(0f)

    val offsetX = remember { Animatable(0f) }
    var hasTriggered by remember { mutableStateOf(false) }
    val done = isConfirmed || hasTriggered
    val checkPop = remember { Animatable(if (done) 1f else 0f) }
    val trackPop = remember { Animatable(1f) }
    val ringT = remember { Animatable(1f) }

    fun trigger() {
        if (hasTriggered || !enabled || isConfirmed) return
        hasTriggered = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            offsetX.animateTo(maxOffset, if (motion) tween(140, easing = AdminEasing) else tween(0))
        }
        latestOnConfirm()
    }

    LaunchedEffect(done) {
        if (done) {
            if (maxOffset > 0f && offsetX.value < maxOffset) offsetX.snapTo(maxOffset)
            if (motion) {
                launch { checkPop.snapTo(0f); checkPop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 420f)) }
                launch { ringT.snapTo(0f); ringT.animateTo(1f, tween(650, easing = AdminEasing)) }
                launch {
                    trackPop.snapTo(0.96f)
                    trackPop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f))
                }
            } else {
                checkPop.snapTo(1f)
            }
        } else {
            hasTriggered = false
            checkPop.snapTo(0f)
            if (offsetX.value > 0f) offsetX.animateTo(0f, tween(140)) else offsetX.snapTo(0f)
        }
    }

    LaunchedEffect(maxOffset, done) {
        if (done && maxOffset > 0f) offsetX.snapTo(maxOffset)
    }

    LaunchedEffect(enabled, isConfirmed) {
        if (enabled && !isConfirmed && hasTriggered) {
            hasTriggered = false
            if (offsetX.value > 0f) offsetX.animateTo(0f, tween(120)) else offsetX.snapTo(0f)
        }
    }

    // A small nudge now and then, so the thumb says "slide me".
    val nudge = remember { Animatable(0f) }
    LaunchedEffect(motion, done, enabled) {
        if (!motion || done || !enabled) { nudge.snapTo(0f); return@LaunchedEffect }
        while (true) {
            delay(2600)
            if (offsetX.value == 0f) {
                nudge.animateTo(1f, tween(260, easing = AdminEasing))
                nudge.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 380f))
            }
        }
    }

    val progress = if (maxOffset > 0f) (offsetX.value / maxOffset).coerceIn(0f, 1f) else 0f

    val doneColor = if (onDark) SwipeDoneOnDark else positiveColor()
    val idleTrack = if (onDark) Color.White.copy(alpha = 0.14f) else scheme.primary.copy(alpha = 0.12f)
    val trackColor by animateColorAsState(
        when {
            done -> doneColor
            !enabled -> if (onDark) Color.White.copy(alpha = 0.06f) else scheme.surfaceVariant.copy(alpha = 0.5f)
            else -> idleTrack
        },
        if (motion) tween(260, easing = AdminEasing) else tween(0),
        label = "swipeTrack",
    )
    val thumbColor = when {
        done -> Color.White
        onDark -> Color.White
        !enabled -> scheme.onSurface.copy(alpha = 0.3f)
        else -> scheme.primary
    }
    val arrowColor = when {
        done -> doneColor
        onDark -> Color(0xFF1C1B1F)
        else -> scheme.onPrimary
    }
    val labelColor = if (onDark) Color.White else scheme.primary
    val fillColor = if (onDark) Color.White.copy(alpha = 0.22f) else scheme.primary.copy(alpha = 0.22f)

    val shimmer = rememberInfiniteTransition(label = "swipeShimmer")
    val shine by shimmer.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "swipeShine",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight)
            .graphicsLayer { scaleX = trackPop.value; scaleY = trackPop.value }
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .semantics {
                role = Role.Button
                onClick { trigger(); true }
            }
            .focusable(enabled = enabled && !done)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.Spacebar)) {
                    trigger(); true
                } else false
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // The fill that follows the finger.
        if (!done && progress > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(with(density) { (offsetX.value + thumbPx + insetPx * 2).toDp() })
                    .clip(RoundedCornerShape(50))
                    .background(fillColor),
            )
        }

        val label = if (done) doneText else text
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (done) Color.White else labelColor.copy(alpha = (1f - progress * 1.4f).coerceIn(0f, 1f)),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (done) 16.dp else thumbSize + 14.dp, end = if (done) thumbSize + 14.dp else 18.dp)
                .then(
                    if (motion && !done && enabled) {
                        Modifier
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val w = size.width
                                drawRect(
                                    Brush.linearGradient(
                                        0f to Color.Transparent,
                                        0.5f to Color.White.copy(alpha = if (onDark) 0.75f else 0.55f),
                                        1f to Color.Transparent,
                                        start = Offset(w * shine - w * 0.25f, 0f),
                                        end = Offset(w * shine + w * 0.25f, 0f),
                                    ),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                    } else {
                        Modifier
                    },
                ),
        )

        Box(
            modifier = Modifier
                .offset {
                    val n = with(density) { 12.dp.toPx() } * nudge.value
                    IntOffset((offsetX.value + insetPx + n).roundToInt(), 0)
                }
                .size(thumbSize)
                .graphicsLayer {
                    val s = if (done) 1f else 1f + progress * 0.06f
                    scaleX = s; scaleY = s
                }
                .clip(CircleShape)
                .background(thumbColor)
                .then(
                    if (enabled && !done) {
                        Modifier.pointerInput(maxOffset) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (!hasTriggered) {
                                        scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 420f)) }
                                    }
                                },
                                onDragCancel = {
                                    if (!hasTriggered) {
                                        scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 420f)) }
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        val newVal = (offsetX.value + dragAmount).coerceIn(0f, maxOffset)
                                        offsetX.snapTo(newVal)
                                        if (maxOffset > 0f && newVal >= maxOffset * 0.85f && !hasTriggered) trigger()
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = arrowColor,
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer { scaleX = checkPop.value; scaleY = checkPop.value },
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = arrowColor,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        // A ring that spreads from the thumb when the swipe lands.
        if (done && motion && ringT.value < 1f) {
            Canvas(
                Modifier
                    .offset { IntOffset((offsetX.value + insetPx).roundToInt(), 0) }
                    .size(thumbSize),
            ) {
                val t = ringT.value
                drawCircle(
                    Color.White.copy(alpha = (1f - t) * 0.7f),
                    radius = size.minDimension / 2f * (1f + t * 0.9f),
                    style = Stroke(width = 4.dp.toPx() * (1f - t) + 1f),
                )
            }
        }
    }
}
