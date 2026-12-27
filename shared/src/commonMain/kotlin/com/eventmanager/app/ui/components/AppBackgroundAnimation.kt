package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.platform.AppAppearanceState

@Composable
fun backgroundAwareContainerColor(animationStyle: String): Color {
    return if (BackgroundAnimationStyle.isEnabled(animationStyle)) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surface
    }
}

@Composable
fun rememberBilleterieBackgroundAnimationStyle(settingsManager: SettingsManager): String {
    val refreshNonce by AppAppearanceState::refreshNonce
    return remember(refreshNonce) { settingsManager.getBilleterieBackgroundAnimationStyle() }
}

@Composable
fun rememberPosBackgroundAnimationStyle(settingsManager: SettingsManager): String {
    val refreshNonce by AppAppearanceState::refreshNonce
    return remember(refreshNonce) { settingsManager.getPosBackgroundAnimationStyle() }
}

/** The Vestiaire's background style, read again when a setting changes. */
@Composable
fun rememberCloakroomBackgroundAnimationStyle(settingsManager: SettingsManager): String {
    val refreshNonce by AppAppearanceState::refreshNonce
    return remember(refreshNonce) { settingsManager.getCloakroomBackgroundAnimationStyle() }
}

/** The PhotoBooth's background style, read again when a setting changes. */
@Composable
fun rememberPhotoBoothBackgroundAnimationStyle(settingsManager: SettingsManager): String {
    val refreshNonce by AppAppearanceState::refreshNonce
    return remember(refreshNonce) { settingsManager.getPhotoBoothBackgroundAnimationStyle() }
}

@Composable
fun billeterieBackgroundAwareContainerColor(settingsManager: SettingsManager): Color {
    return backgroundAwareContainerColor(rememberBilleterieBackgroundAnimationStyle(settingsManager))
}

@Composable
fun posBackgroundAwareContainerColor(settingsManager: SettingsManager): Color {
    return backgroundAwareContainerColor(rememberPosBackgroundAnimationStyle(settingsManager))
}

@Composable
fun billeterieBackgroundAwareTopAppBarColors(): TopAppBarColors {
    val colorScheme = MaterialTheme.colorScheme
    return TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
        navigationIconContentColor = colorScheme.onSurface,
        titleContentColor = colorScheme.onSurface,
        actionIconContentColor = colorScheme.onSurface,
    )
}

@Composable
fun posBackgroundAwareTopAppBarColors(): TopAppBarColors = billeterieBackgroundAwareTopAppBarColors()

/** Blur radius at 100 % of the blur setting. The default 20 % is a light 8 dp blur. */
private val MaxBackgroundBlur = 40.dp

/** Pixels of blur radius per extra unit of line alpha, and the most the lines are strengthened. */
private const val BlurGainDivisor = 4f
private const val MaxBlurGain = 3f

/** Blurred lines of different colours average to grey; a little extra saturation keeps their colour. */
private const val BlurSaturation = 1.3f

/**
 * Blurs the animated lines and gives them back some strength. Blur spreads the thin lines over
 * its radius until they almost vanish, so their alpha is multiplied back up with the radius in
 * pixels, up to [MaxBlurGain] (more turns dark themes grey-white): the background stays visible
 * as soft light and gets calmer as the blur grows.
 */
@Composable
private fun Modifier.backgroundBlur(blur: Float): Modifier {
    if (blur <= 0.001f || !backgroundBlurSupported) return this
    val radius = MaxBackgroundBlur * blur
    val gain = (1f + radius.value * LocalDensity.current.density / BlurGainDivisor).coerceAtMost(MaxBlurGain)
    val paint = remember(gain) {
        val matrix = ColorMatrix().apply {
            setToSaturation(BlurSaturation)
            this[3, 3] = gain
        }
        Paint().apply { colorFilter = ColorFilter.colorMatrix(matrix) }
    }
    // The gain layer wraps the blur, so it scales the already blurred lines.
    return this
        .drawWithContent {
            drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), paint) }
            drawContent()
            drawIntoCanvas { it.restore() }
        }
        .blur(radius, BlurredEdgeTreatment.Rectangle)
}

/**
 * @param blur blur of the animated lines, 0 to 1 (the admin pages pass the blur setting; the
 *   ticketing, POS and previews keep sharp lines).
 */
@Composable
fun AppBackgroundAnimation(
    style: String,
    opacity: Float,
    settingsManager: SettingsManager,
    isDesktop: Boolean = false,
    modifier: Modifier = Modifier,
    blur: Float = 0f,
) {
    val platformContext = LocalPlatformContext.current
    val lowPerformanceDevice = remember(platformContext) {
        isLowPerformanceDeviceForBackgroundAnimation(platformContext)
    }
    val shouldRender = !lowPerformanceDevice &&
        BackgroundAnimationStyle.isEnabled(style) &&
        opacity > 0f

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (shouldRender) Modifier.backgroundBlur(blur) else Modifier)
                .alpha(if (shouldRender) opacity else 0f),
        ) {
            if (!shouldRender) return@BoxWithConstraints

            when (BackgroundAnimationStyle.fromStored(style)) {
                BackgroundAnimationStyle.NONE -> Unit
                BackgroundAnimationStyle.ARCHES -> AnimatedBackground(
                    settingsManager = settingsManager,
                    enabled = true,
                    isDesktop = isDesktop,
                    modifier = Modifier.fillMaxSize(),
                )
                BackgroundAnimationStyle.TOPOGRAPHIC -> TopographicBackground(
                    settingsManager = settingsManager,
                    enabled = true,
                    isDesktop = isDesktop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
