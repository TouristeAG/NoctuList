package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import com.eventmanager.app.ui.components.admin.noContentTransform
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.eventmanager.app.photobooth.BoothScreen
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_look_at_camera
import com.eventmanager.app.resources.photobooth_shot_progress
import org.jetbrains.compose.resources.stringResource

/**
 * Screen 2: the preview fills the screen, a large numeral counts down in a ring that empties over each second.
 * A tap anywhere cancels the countdown.
 */
@Composable
internal fun PhotoBoothCountdownOverlay(
    countdown: BoothScreen.Countdown,
    look: ResolvedLook,
    mode: PhotoBoothMode,
    onCancel: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
) {
    BoothStageLayout(
        look = look,
        mode = mode,
        preview = preview,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onCancel,
        ),
    ) { ring ->
        val step = countdown.step
        val texts: @Composable (Modifier, Alignment.Horizontal) -> Unit = { modifier, alignment ->
            Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step.shotCount > 1) {
                    Surface(shape = RoundedCornerShape(50), color = Color.White, contentColor = BoothStage) {
                        Text(
                            text = stringResource(Res.string.photobooth_shot_progress, step.shotIndex + 1, step.shotCount),
                            style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold, 0.6f),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(Res.string.photobooth_look_at_camera),
                    style = boothText(MaterialTheme.typography.headlineMedium, FontWeight.ExtraBold, 0.4f),
                    color = Color.White,
                    textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center,
                )
            }
        }
        val countdownRing: @Composable (Modifier) -> Unit = { modifier ->
            CountdownRing(
                secondsLeft = countdown.secondsLeft,
                stepKey = countdown.step.shotIndex,
                diameter = ring.size,
                modifier = modifier,
            )
        }
        if (ring.place == RingPlace.Top) {
            // Landscape with no room beside the preview: ring and words share the top edge, above the faces.
            Row(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 20.dp, start = 24.dp, end = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                countdownRing(Modifier)
                texts(Modifier, Alignment.Start)
            }
        } else {
            texts(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 28.dp, start = 24.dp, end = 24.dp),
                Alignment.CenterHorizontally,
            )
            countdownRing(ring.modifier)
        }
    }
}

/** Screen 3: the last frame, dimmed, while the photo is being developed. */
@Composable
internal fun PhotoBoothDevelopingScreen(
    look: ResolvedLook,
    mode: PhotoBoothMode,
    preview: @Composable (Modifier) -> Unit,
) {
    BoothStageLayout(look = look, mode = mode, preview = preview, previewAlpha = 0.32f) { ring ->
        val modifier = if (ring.place == RingPlace.Top) Modifier.align(Alignment.TopCenter).padding(top = 32.dp) else ring.modifier
        DevelopingRing(ring.size, modifier)
    }
}

/** Where the ring goes so it never hides a face. */
private enum class RingPlace { BottomBand, SideBand, Top, Center }

/** The ring's size, its place and, except for [RingPlace.Top], the modifier that puts it there. */
private class RingLayout(val size: Dp, val place: RingPlace, val modifier: Modifier)

/**
 * The dark stage with the preview as large as possible at the shape of one shot, and a top scrim for the text.
 * The ring goes in a free band beside the preview when there is one: under it (portrait, phones) or at its side
 * (wide screens). In landscape without such a band it goes to the top edge, smaller, next to the words; only a
 * portrait screen with no band left keeps it in the middle.
 */
@Composable
private fun BoothStageLayout(
    look: ResolvedLook,
    mode: PhotoBoothMode,
    preview: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    previewAlpha: Float = 1f,
    overlay: @Composable BoxScope.(ring: RingLayout) -> Unit,
) {
    val (aw, ah) = PhotoComposer.shotAspect(mode, look)
    BoxWithConstraints(modifier.fillMaxSize().background(BoothStage), contentAlignment = Alignment.Center) {
        val ringSize = (min(maxWidth, maxHeight) * 0.34f).coerceIn(150.dp, 260.dp)
        // The capture card grows into this full-screen preview: its corners round off as it lands, and the
        // developing screen dims it softly instead of at once.
        val corner = boothEnteringCorner(from = BoothPreviewCorner, to = 0.dp)
        val alpha = boothEnteringFloat(from = 1f, to = previewAlpha)
        // Drawn, not layered: an animated clip or alpha layer crashes while the shared preview is still being sized.
        Box(
            Modifier
                .aspectRatio(aw.toFloat() / ah)
                .boothSharedPreview()
                .drawWithContent {
                    val radius = corner.toPx()
                    if (radius > 0.5f) {
                        val path = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius))) }
                        val scope = this
                        clipPath(path) { scope.drawContent() }
                    } else {
                        drawContent()
                    }
                    if (alpha < 1f) drawRect(BoothStage, alpha = 1f - alpha)
                },
        ) {
            preview(Modifier.fillMaxSize())
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.55f),
                        0.28f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                ),
        )
        val previewHeight = min(maxHeight, maxWidth * ah.toFloat() / aw)
        val previewWidth = min(maxWidth, maxHeight * aw.toFloat() / ah)
        val band = (maxHeight - previewHeight) / 2
        val sideBand = (maxWidth - previewWidth) / 2
        val ring = when {
            band >= ringSize + 32.dp ->
                RingLayout(ringSize, RingPlace.BottomBand, Modifier.align(Alignment.BottomCenter).padding(bottom = (band - ringSize) / 2))
            sideBand >= ringSize + 32.dp ->
                RingLayout(ringSize, RingPlace.SideBand, Modifier.align(Alignment.CenterEnd).padding(end = (sideBand - ringSize) / 2))
            maxWidth > maxHeight ->
                // On a short landscape screen (a phone on its side) the ring stays small, clear of the faces.
                RingLayout(
                    (maxHeight * 0.2f).coerceIn(110.dp, 170.dp).let { if (maxHeight < 480.dp) min(it, 96.dp) else it },
                    RingPlace.Top,
                    Modifier,
                )
            else -> RingLayout(ringSize, RingPlace.Center, Modifier.align(Alignment.Center))
        }
        overlay(ring)
    }
}

@Composable
private fun CountdownRing(secondsLeft: Int, stepKey: Int, diameter: Dp, modifier: Modifier) {
    val sweep = remember { Animatable(1f) }
    LaunchedEffect(stepKey, secondsLeft) {
        sweep.snapTo(1f)
        sweep.animateTo(0f, tween(durationMillis = 1000, easing = LinearEasing))
    }
    // Each second lands with a small beat of the whole ring, like a heart.
    Box(modifier.size(diameter).beatOn(stepKey to secondsLeft), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = diameter.toPx() * 0.055f
            val inset = stroke / 2
            drawCircle(Color.Black.copy(alpha = 0.38f), radius = this.size.minDimension / 2)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(width = stroke),
            )
            drawArc(
                color = Color.White,
                startAngle = -90f, sweepAngle = 360f * sweep.value, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        val motion = adminMotionOn()
        AnimatedContent(
            targetState = secondsLeft,
            transitionSpec = {
                if (!motion) noContentTransform() else (fadeIn(tween(220)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 1.45f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.6f))
            },
            label = "countdown_numeral",
        ) { value ->
            Text(
                text = value.toString(),
                style = boothText(MaterialTheme.typography.displayLarge, FontWeight.Black, 0f)
                    .copy(fontSize = (diameter.value * 0.5f).sp, lineHeight = (diameter.value * 0.56f).sp),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The countdown ring turned into a turning arc while the photo develops. */
@Composable
private fun DevelopingRing(diameter: Dp, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "developing")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "developing_angle",
    )
    Canvas(modifier.size(diameter * 0.6f)) {
        val stroke = diameter.toPx() * 0.045f
        val inset = stroke / 2
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        rotate(angle) {
            drawArc(Color.White, -90f, 100f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
