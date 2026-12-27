package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.eventmanager.app.ui.components.admin.adminEntrance
import kotlinx.coroutines.launch
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminLift
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_discard
import com.eventmanager.app.resources.photobooth_take_another_no
import com.eventmanager.app.resources.photobooth_take_another_question
import com.eventmanager.app.resources.photobooth_take_another_yes
import org.jetbrains.compose.resources.stringResource

/** Screen 4: the new photo, large, and the choice between another one and the gallery. */
@Composable
internal fun PhotoBoothResultScreen(
    photo: SessionPhoto,
    onTakeAnother: () -> Unit,
    onSeePhotos: () -> Unit,
    onDiscard: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 720.dp
        val compact = maxWidth < 600.dp
        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhotoPrint(photo, Modifier.weight(1f).fillMaxHeight())
                ResultActions(onTakeAnother, onSeePhotos, onDiscard, Modifier.width(380.dp).adminEntrance(6), alignStart = true)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(
                    horizontal = if (compact) 20.dp else 48.dp,
                    vertical = if (compact) 20.dp else 40.dp,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 32.dp, Alignment.CenterVertically),
            ) {
                PhotoPrint(photo, Modifier.weight(1f, fill = false).fillMaxWidth())
                ResultActions(
                    onTakeAnother, onSeePhotos, onDiscard,
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().adminEntrance(6),
                    alignStart = false,
                    compact = compact,
                )
            }
        }
    }
}

/**
 * The composed photo shown as a print lying on the table: real proportions, never cropped, a soft shadow and a
 * slight tilt. It settles into place when it appears.
 */
@Composable
internal fun PhotoPrint(photo: SessionPhoto, modifier: Modifier, tilt: Float = -2f, animate: Boolean = true, developing: Boolean = true) {
    val bitmap = rememberSessionPhotoBitmap(photo, thumbnail = false)
    val play = animate && adminMotionOn()
    val settle = remember(photo.id) { Animatable(if (play) 0f else 1f) }
    // The print drops onto the table with a small bounce, then its colours come up as if it were developing.
    val develop = remember(photo.id) { Animatable(if (play && developing) 0f else 1f) }
    LaunchedEffect(photo.id) {
        if (!play) { settle.snapTo(1f); develop.snapTo(1f); return@LaunchedEffect }
        kotlinx.coroutines.coroutineScope {
            launch { settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 210f)) }
            if (developing) launch { develop.animateTo(1f, tween(1400, delayMillis = 120, easing = FastOutSlowInEasing)) }
        }
    }
    val shape = RoundedCornerShape(4.dp)
    Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .aspectRatio(photo.width.toFloat() / photo.height)
                .graphicsLayer {
                    val t = settle.value
                    rotationZ = tilt * t + (1f - t) * 4f
                    scaleX = 0.9f + 0.1f * t
                    scaleY = 0.9f + 0.1f * t
                    translationY = (1f - t) * 60.dp.toPx()
                    alpha = (t * 2f).coerceIn(0f, 1f)
                }
                .boothSoftShadow(4.dp, blur = 26.dp, offsetY = 14.dp, opacity = 0.42f)
                .clip(shape)
                .background(Color(0xFFF4F1EA)),
        ) {
            if (bitmap != null) {
                val d = develop.value
                Image(
                    bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    // Pale and washed out at first, the real colours once developed; no filter at rest.
                    colorFilter = if (d < 1f) developingFilter(d) else null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Saturation from a quarter to full, and a white veil that lifts, as [progress] goes from 0 to 1. */
private fun developingFilter(progress: Float): ColorFilter {
    val matrix = ColorMatrix().apply { setToSaturation(0.25f + 0.75f * progress) }
    val lift = (1f - progress) * 70f
    val contrast = 0.8f + 0.2f * progress
    val v = matrix.values
    for (row in 0 until 3) {
        for (col in 0 until 3) v[row * 5 + col] *= contrast
        v[row * 5 + 4] += lift
    }
    return ColorFilter.colorMatrix(matrix)
}

@Composable
private fun ResultActions(
    onTakeAnother: () -> Unit,
    onSeePhotos: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier,
    alignStart: Boolean,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    // Same card as the capture controls, so the question reads as part of the booth and not as loose text.
    Surface(
        shape = BoothCardShape,
        color = adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = adminLift(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp),
            horizontalAlignment = if (alignStart) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(Res.string.photobooth_take_another_question),
                style = boothText(MaterialTheme.typography.headlineLarge, FontWeight.ExtraBold, 0.2f),
                color = colors.onSurface,
                textAlign = if (alignStart) TextAlign.Start else TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            // The short accent line under the welcome screen's brand.
            Box(Modifier.width(48.dp).height(3.dp).clip(RoundedCornerShape(999.dp)).background(colors.primary.copy(alpha = 0.55f)))
            Spacer(Modifier.height(28.dp))
            BoothButton(
                text = stringResource(Res.string.photobooth_take_another_yes),
                onClick = onTakeAnother,
                primary = true,
                icon = Icons.Default.PhotoCamera,
                height = 68.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            BoothButton(
                text = stringResource(Res.string.photobooth_take_another_no),
                onClick = onSeePhotos,
                icon = Icons.Outlined.PhotoLibrary,
                height = 64.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.heightIn(min = 56.dp),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.photobooth_discard),
                    style = boothText(MaterialTheme.typography.titleMedium, FontWeight.Bold, 0.3f),
                    color = colors.error,
                )
            }
        }
    }
}
