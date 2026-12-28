package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.ui.components.admin.defaultExit
import com.eventmanager.app.ui.components.admin.defaultEnter
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminLift
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.screens.cloakroom.CloakroomRoundButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.photobooth.BoothError
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.photobooth_error_camera
import com.eventmanager.app.resources.photobooth_error_full
import com.eventmanager.app.resources.photobooth_error_save
import com.eventmanager.app.resources.photobooth_session_ends_in
import com.eventmanager.app.resources.settings_title
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.rememberPhotoBoothBackgroundAnimationStyle
import com.eventmanager.app.ui.platform.AppAppearanceState
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.screens.rememberWideWelcomeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Dark stage behind the live camera, the same in light and dark theme, as in a real booth. */
internal val BoothStage = Color(0xFF0C0C0E)

/** Card corners of the admin pages and the other spaces. */
internal val BoothCardShape = AdminShapes.panel

/** Size of the round buttons of the booth's top bar: a little larger than elsewhere, for arm's length. */
private val BoothRoundButtonSize = 48.dp

/**
 * Text style of the booth: the theme role in Nunito, at most Bold like the rest of the app.
 * [letterSpacing] is kept for the call sites but no longer changes the role's spacing.
 */
@Composable
internal fun boothText(
    base: TextStyle,
    weight: FontWeight,
    @Suppress("UNUSED_PARAMETER") letterSpacing: Float = 0.2f,
    family: FontFamily = rememberWideWelcomeFontFamily(),
): TextStyle = base.copy(fontFamily = family, fontWeight = if (weight > FontWeight.Bold) FontWeight.Bold else weight)

/**
 * Everything around a booth screen: the app's animated background, the inactivity banner, the error message and
 * the white flash. [flashAlpha] is read while drawing; 0 means no flash.
 */
@Composable
internal fun PhotoBoothChrome(
    settingsManager: SettingsManager,
    bannerSecondsLeft: Int?,
    error: BoothError?,
    onDismissError: () -> Unit,
    flashAlpha: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(com.eventmanager.app.ui.components.admin.LocalUiOpacityOverride provides com.eventmanager.app.ui.platform.AppAppearanceState.photoBoothUiOpacity) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PhotoBoothBackground(settingsManager)
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = bannerSecondsLeft != null,
                enter = defaultEnter(adminMotionOn()),
                exit = defaultExit(adminMotionOn()),
            ) {
                // Keeps the last value while the banner folds away.
                SessionEndsBanner(rememberLastNonNull(bannerSecondsLeft) ?: 0)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                content()
                // Under the top bar, whatever the banner above does.
                androidx.compose.animation.AnimatedVisibility(
                    visible = error != null,
                    enter = if (adminMotionOn()) slideInVertically { -it } + fadeIn() else androidx.compose.animation.EnterTransition.None,
                    exit = if (adminMotionOn()) slideOutVertically { -it } + fadeOut() else androidx.compose.animation.ExitTransition.None,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 76.dp, start = 16.dp, end = 16.dp),
                ) {
                    rememberLastNonNull(error)?.let { BoothErrorCard(it, onDismissError) }
                }
            }
        }
        // Drawn in the layer, so the 400 ms fade never recomposes the screen below.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flashAlpha().coerceIn(0f, 1f) }.background(Color.White))
    }
    }
}

/** The PhotoBooth's own background (Settings > Appearance), the admin one until it is set. */
@Composable
internal fun PhotoBoothBackground(settingsManager: SettingsManager) {
    val style = rememberPhotoBoothBackgroundAnimationStyle(settingsManager)
    val opacity = remember(style, AppAppearanceState.refreshNonce) { settingsManager.getPhotoBoothBackgroundAnimationOpacity() }
    AppBackgroundAnimation(
        style = style,
        opacity = opacity,
        settingsManager = settingsManager,
        isDesktop = LocalPlatformContext.current.isDesktop,
        blur = AppAppearanceState.photoBoothBlur,
    )
}

/** m:ss, never negative. */
internal fun formatBoothCountdown(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun SessionEndsBanner(secondsLeft: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.tertiaryContainer)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.onTertiaryContainer, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(Res.string.photobooth_session_ends_in, formatBoothCountdown(secondsLeft)),
            style = boothText(MaterialTheme.typography.titleMedium, FontWeight.Bold),
            color = colors.onTertiaryContainer,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BoothErrorCard(error: BoothError, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val message = stringResource(
        when (error) {
            BoothError.CAMERA -> Res.string.photobooth_error_camera
            BoothError.SAVE -> Res.string.photobooth_error_save
            BoothError.SESSION_FULL -> Res.string.photobooth_error_full
        },
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 560.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = message,
                style = boothText(MaterialTheme.typography.titleMedium, FontWeight.Bold),
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp),
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDismiss, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
            }
        }
    }
}

/** Back, title, then the screen's own actions on the right. */
@Composable
internal fun BoothTopBar(
    onBack: () -> Unit,
    title: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloakroomRoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onBack, size = BoothRoundButtonSize)
        Spacer(Modifier.width(12.dp))
        title()
        actions()
    }
}

/** The keep-awake switch and the settings gear of the capture screen. */
@Composable
internal fun RowScope.BoothDeviceActions(onOpenSettings: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        KeepScreenAwakeToggle(KeepAwakeSpace.PhotoBooth)
        CloakroomRoundButton(Icons.Default.Settings, stringResource(Res.string.settings_title), onOpenSettings, size = BoothRoundButtonSize)
    }
}

/** A large pill button for people standing at arm's length, on the pills of the other spaces. */
@Composable
internal fun BoothButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    contentColor: Color? = null,
    height: Dp = 64.dp,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = AdminShapes.pill
    val content = contentColor ?: if (primary) colors.onPrimary else colors.onSurface
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = shape,
        color = when {
            !enabled && primary -> colors.onSurface.copy(alpha = 0.12f)
            primary -> colors.primary
            else -> adminCardColor()
        },
        contentColor = if (enabled) content else colors.onSurface.copy(alpha = 0.38f),
        border = if (primary) null else androidx.compose.foundation.BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = if (primary && enabled) 4.dp else adminLift(),
        modifier = modifier.heightIn(min = height).adminPress(interaction),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold, 0.3f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A small drawing of what a mode prints: one photo, a strip of four, a grid of four, an instant print. */
@Composable
internal fun ModeGlyph(mode: PhotoBoothMode, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind { drawModeGlyph(mode, color) },
    )
}

private fun DrawScope.drawModeGlyph(mode: PhotoBoothMode, color: Color) {
    val stroke = Stroke(width = 2.dp.toPx())
    val r = CornerRadius(2.dp.toPx())
    val w = size.width
    val h = size.height
    fun outline(x: Float, y: Float, cw: Float, ch: Float) =
        drawRoundRect(color, Offset(x, y), Size(cw, ch), r, style = stroke)
    fun filled(x: Float, y: Float, cw: Float, ch: Float) =
        drawRoundRect(color.copy(alpha = 0.85f), Offset(x, y), Size(cw, ch), CornerRadius(1.dp.toPx()))
    when (mode) {
        PhotoBoothMode.SINGLE -> {
            val cw = w * 0.86f
            val ch = cw * 2f / 3f
            outline((w - cw) / 2, (h - ch) / 2, cw, ch)
            val inset = 4.dp.toPx()
            filled((w - cw) / 2 + inset, (h - ch) / 2 + inset, cw - 2 * inset, ch - 2 * inset)
        }
        PhotoBoothMode.STRIP -> {
            val sw = h * 0.42f
            val x = (w - sw) / 2
            outline(x, 0f, sw, h)
            val gap = 2.5f.dp.toPx()
            val inset = 3.dp.toPx()
            val cellH = (h - 2 * inset - 3 * gap) / 4.6f
            for (i in 0 until 4) filled(x + inset, inset + i * (cellH + gap), sw - 2 * inset, cellH)
        }
        PhotoBoothMode.GRID -> {
            val gw = w * 0.86f
            val gh = gw * 0.85f
            val x = (w - gw) / 2
            val y = (h - gh) / 2
            outline(x, y, gw, gh)
            val inset = 3.dp.toPx()
            val gap = 2.5f.dp.toPx()
            val cw = (gw - 2 * inset - gap) / 2
            val ch = (gh - 2 * inset - gap) * 0.43f
            for (i in 0 until 4) {
                filled(x + inset + (i % 2) * (cw + gap), y + inset + (i / 2) * (ch + gap), cw, ch)
            }
        }
        PhotoBoothMode.POLAROID -> {
            val pw = h * 0.84f
            val ph = h
            val x = (w - pw) / 2
            outline(x, 0f, pw, ph)
            val inset = 3.5f.dp.toPx()
            filled(x + inset, inset, pw - 2 * inset, pw - 2 * inset)
        }
    }
}

/**
 * Decodes a session photo for display, off the main thread. Null while loading or when the file is unreadable.
 * [cache] keeps decoded thumbnails for as long as the caller holds it.
 */
@Composable
internal fun rememberSessionPhotoBitmap(
    photo: SessionPhoto,
    thumbnail: Boolean,
    cache: MutableMap<String, ImageBitmap>? = null,
): ImageBitmap? {
    val key = if (thumbnail) "${photo.id}_t" else photo.id
    var bitmap by remember(key) { mutableStateOf(cache?.get(key)) }
    LaunchedEffect(key) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                val file = if (thumbnail) photo.thumbFile else photo.file
                val frame = PhotoFrameCodec.decode(file.readBytes(), if (thumbnail) THUMB_DISPLAY_EDGE else LARGE_DISPLAY_EDGE)
                frame?.let { PhotoFrameCodec.toImageBitmap(it) }
            }.getOrNull()
        }
        if (decoded != null) cache?.put(key, decoded)
        bitmap = decoded
    }
    return bitmap
}

private const val THUMB_DISPLAY_EDGE = 400
private const val LARGE_DISPLAY_EDGE = 1600

/**
 * Opacity of the white layer: 1 as soon as [light] is on, then its fade, frame by frame. Read the state while
 * drawing so the fade never recomposes the screens.
 */
@Composable
internal fun rememberFillLightAlpha(light: BoothFillLight): State<Float> {
    val alpha = remember { mutableFloatStateOf(0f) }
    val on by light.isOn.collectAsState()
    LaunchedEffect(light, on) {
        if (on) {
            alpha.floatValue = 1f
            return@LaunchedEffect
        }
        while (true) {
            val a = light.alpha(light.now())
            alpha.floatValue = a
            if (a <= 0f) break
            withFrameNanos { }
        }
    }
    return alpha
}

/** A dot used to separate a camera's name and its year. */
@Composable
internal fun BoothDot(color: Color) {
    Box(Modifier.size(4.dp).clip(CircleShape).background(color))
}

/** Holds a value without being snapshot state: writing it never triggers a recomposition. */
internal class LastValue<T : Any> { var value: T? = null }

/** The last non-null [value], so a panel that folds away keeps its content until it is gone. */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { LastValue<T>() }
    if (value != null) last.value = value
    return last.value
}

/**
 * A soft drop shadow drawn as a stack of faint rounded rectangles behind the content. Unlike an elevation shadow it
 * looks the same on every platform and stays outside the content's rounded corners.
 */
internal fun Modifier.boothSoftShadow(
    corner: Dp,
    blur: Dp = 18.dp,
    offsetY: Dp = 8.dp,
    color: Color = Color.Black,
    opacity: Float = 0.22f,
): Modifier = drawBehind {
    val steps = 12
    val blurPx = blur.toPx()
    val dy = offsetY.toPx()
    for (i in steps downTo 1) {
        val spread = blurPx * i / steps
        drawRoundRect(
            color = color.copy(alpha = opacity / steps * 1.6f * (1f - (i - 1f) / steps)),
            topLeft = Offset(-spread, -spread + dy),
            size = Size(size.width + 2 * spread, size.height + 2 * spread),
            cornerRadius = CornerRadius(corner.toPx() + spread),
        )
    }
}
