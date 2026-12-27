package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.core.spring
import com.eventmanager.app.ui.components.admin.ConfettiBurst
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminLift
import androidx.compose.animation.core.snap
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.photobooth.BoothScreen
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.photobooth_finish
import com.eventmanager.app.resources.photobooth_mode
import com.eventmanager.app.resources.photobooth_retry
import com.eventmanager.app.resources.photobooth_share_failed_denied
import com.eventmanager.app.resources.photobooth_share_failed_nothing
import com.eventmanager.app.resources.photobooth_share_failed_offline
import com.eventmanager.app.resources.photobooth_share_failed_signed_out
import com.eventmanager.app.resources.photobooth_share_failed_title
import com.eventmanager.app.resources.photobooth_share_failed_too_many
import com.eventmanager.app.resources.photobooth_share_failed_update
import com.eventmanager.app.resources.photobooth_shared_add
import com.eventmanager.app.resources.photobooth_shared_kept
import com.eventmanager.app.resources.photobooth_shared_qr
import com.eventmanager.app.resources.photobooth_shared_title
import com.eventmanager.app.resources.photobooth_shared_until
import com.eventmanager.app.resources.photobooth_sharing_cancel
import com.eventmanager.app.resources.photobooth_sharing_count
import com.eventmanager.app.resources.photobooth_sharing_link
import com.eventmanager.app.resources.photobooth_sharing_stay
import com.eventmanager.app.resources.photobooth_sharing_title
import com.eventmanager.app.ui.platform.LocalAppLocale
import com.eventmanager.app.utils.QRCodeUtils
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Screen 6: retrieving the selection. While [BoothScreen.Sharing], the progress of the upload; on
 * [BoothScreen.Shared], the QR code of the download page; on [BoothScreen.ShareFailed], what went wrong and what to
 * do. The QR code is drawn from the state on screen only: it is gone as soon as the screen changes.
 */
@Composable
internal fun PhotoBoothShareScreen(
    state: BoothScreen,
    onAddPhotos: () -> Unit,
    onFinish: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    sending: List<SessionPhoto> = emptyList(),
    zone: ZoneId = ZoneId.systemDefault(),
    /** The optional e-mail block of the [BoothScreen.Shared] screen; it draws nothing until it is known to be usable. */
    mail: (@Composable (compact: Boolean) -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 720.dp
        val compact = maxWidth < 600.dp
        when (state) {
            is BoothScreen.Shared -> SharedLayout(state, wide, compact, zone, onAddPhotos, onFinish, mail)
            is BoothScreen.Sharing -> CenteredCard(compact) { SendingContent(state, sending, compact, onBack) }
            is BoothScreen.ShareFailed -> CenteredCard(compact) { FailedContent(state.reason, compact, onRetry, onBack) }
            else -> Unit
        }
    }
}

/** The booth's card, alone in the middle of the screen, as wide as a phone allows. */
@Composable
private fun CenteredCard(compact: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(if (compact) 16.dp else 48.dp), contentAlignment = Alignment.Center) {
        BoothCard(Modifier.widthIn(max = 560.dp).fillMaxWidth(), compact, alignStart = false, content = content)
    }
}

@Composable
private fun BoothCard(
    modifier: Modifier,
    compact: Boolean,
    alignStart: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = BoothCardShape,
        color = adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = adminLift(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 22.dp else 32.dp),
            horizontalAlignment = if (alignStart) Alignment.Start else Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun CardTitle(text: String, alignStart: Boolean, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        style = boothText(
            if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
            FontWeight.ExtraBold,
            0.2f,
        ),
        color = colors.onSurface,
        textAlign = if (alignStart) TextAlign.Start else TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    // The short accent line of the result card.
    Box(Modifier.width(48.dp).height(3.dp).clip(RoundedCornerShape(999.dp)).background(colors.primary.copy(alpha = 0.55f)))
}

/** A soft round badge holding the state's icon, above a card's title. */
@Composable
private fun StateBadge(icon: ImageVector, container: Color, content: Color) {
    Box(Modifier.size(64.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(32.dp))
    }
    Spacer(Modifier.height(18.dp))
}

// ---- Sending ----

@Composable
private fun ColumnScope.SendingContent(state: BoothScreen.Sharing, photos: List<SessionPhoto>, compact: Boolean, onStop: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Two files per photo: the count speaks in photos, the bar moves with every file.
    val photosDone = state.done / 2
    val photosTotal = state.total / 2
    // Before the first file is counted (or when every photo was already up) nothing is measured yet: a neutral
    // state. "Creating the link" only once every file of this share is up.
    val preparing = state.total == 0
    val linking = !preparing && state.done >= state.total
    val target = if (preparing) 0f else state.done.toFloat() / state.total
    val progress by animateFloatAsState(target, if (adminMotionOn()) tween(400, easing = FastOutSlowInEasing) else snap(), label = "share_progress")

    if (photos.isEmpty()) {
        StateBadge(Icons.Outlined.CloudUpload, colors.primaryContainer, colors.onPrimaryContainer)
    } else {
        PrintStack(photos, if (compact) 96.dp else 120.dp)
        Spacer(Modifier.height(if (compact) 18.dp else 24.dp))
    }
    CardTitle(stringResource(Res.string.photobooth_sharing_title), alignStart = false, compact = compact)
    Spacer(Modifier.height(24.dp))
    if (!preparing) {
        Text(
            text = if (linking) stringResource(Res.string.photobooth_sharing_link)
            else stringResource(Res.string.photobooth_sharing_count, photosDone, photosTotal),
            style = boothText(
                if (linking) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall,
                FontWeight.ExtraBold,
                0.2f,
            ),
            color = colors.primary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
    }
    val barModifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp))
    if (preparing) {
        LinearProgressIndicator(
            modifier = barModifier,
            color = colors.primary,
            trackColor = colors.primary.copy(alpha = 0.14f),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
        )
    } else {
        LinearProgressIndicator(
            progress = { progress },
            modifier = barModifier,
            color = colors.primary,
            trackColor = colors.primary.copy(alpha = 0.14f),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
    Spacer(Modifier.height(20.dp))
    Text(
        text = stringResource(Res.string.photobooth_sharing_stay),
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 56.dp)) {
        Text(
            text = stringResource(Res.string.photobooth_sharing_cancel),
            style = boothText(MaterialTheme.typography.titleMedium, FontWeight.Bold, 0.3f),
        )
    }
}

/** The photos being sent as a small fan of prints on the table, the last selected on top. */
@Composable
private fun PrintStack(photos: List<SessionPhoto>, height: Dp) {
    val shown = photos.takeLast(3)
    val tilts = when (shown.size) {
        1 -> listOf(-3f)
        2 -> listOf(-7f, 5f)
        else -> listOf(-9f, 6f, -2f)
    }
    val offsets = when (shown.size) {
        1 -> listOf(0f)
        2 -> listOf(-0.22f, 0.22f)
        else -> listOf(-0.42f, 0.4f, 0f)
    }
    Box(Modifier.height(height + 16.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        shown.forEachIndexed { i, photo ->
            val bitmap = rememberSessionPhotoBitmap(photo, thumbnail = true)
            Box(
                Modifier
                    .height(height)
                    .aspectRatio(photo.width.toFloat() / photo.height)
                    .graphicsLayer {
                        rotationZ = tilts[i]
                        translationX = offsets[i] * height.toPx()
                    }
                    .boothSoftShadow(3.dp, blur = 10.dp, offsetY = 4.dp, opacity = 0.3f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFF4F1EA)),
            ) {
                if (bitmap != null) {
                    Image(bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

// ---- Failed ----

@Composable
private fun ColumnScope.FailedContent(reason: ShareFailure, compact: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Too many or nothing selected: trying again changes nothing, the way out is the gallery.
    val canRetry = reason != ShareFailure.TOO_MANY && reason != ShareFailure.NOTHING_SELECTED
    StateBadge(Icons.Outlined.CloudOff, colors.errorContainer, colors.onErrorContainer)
    CardTitle(stringResource(Res.string.photobooth_share_failed_title), alignStart = false, compact = compact)
    Spacer(Modifier.height(20.dp))
    Text(
        text = shareFailureText(reason),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
        color = colors.onSurface,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(28.dp))
    val back = stringResource(Res.string.back)
    if (canRetry) {
        ActionPair(
            primaryText = stringResource(Res.string.photobooth_retry),
            primaryIcon = Icons.Default.Refresh,
            onPrimary = onRetry,
            secondaryText = back,
            secondaryIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onSecondary = onBack,
            stacked = compact,
        )
    } else {
        BoothButton(back, onBack, Modifier.fillMaxWidth(), primary = true, icon = Icons.AutoMirrored.Filled.ArrowBack)
    }
}

@Composable
internal fun shareFailureText(reason: ShareFailure): String = when (reason) {
    ShareFailure.OFFLINE -> stringResource(Res.string.photobooth_share_failed_offline)
    ShareFailure.DENIED -> stringResource(Res.string.photobooth_share_failed_denied)
    ShareFailure.UPDATE_REQUIRED -> stringResource(Res.string.photobooth_share_failed_update)
    ShareFailure.NOT_SIGNED_IN -> stringResource(Res.string.photobooth_share_failed_signed_out)
    ShareFailure.TOO_MANY -> stringResource(Res.string.photobooth_share_failed_too_many, PhotoBoothShare.MAX_PHOTOS_PER_LINK)
    ShareFailure.NOTHING_SELECTED -> stringResource(Res.string.photobooth_share_failed_nothing)
}

/**
 * Two actions of the same size, the primary one first. Side by side on a wide card, one above the other on a
 * phone, so neither is easier to hit by accident than the other.
 */
@Composable
private fun ActionPair(
    primaryText: String,
    primaryIcon: ImageVector?,
    onPrimary: () -> Unit,
    secondaryText: String,
    secondaryIcon: ImageVector?,
    onSecondary: () -> Unit,
    stacked: Boolean,
) {
    if (stacked) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BoothButton(primaryText, onPrimary, Modifier.fillMaxWidth(), primary = true, icon = primaryIcon, height = 64.dp)
            BoothButton(secondaryText, onSecondary, Modifier.fillMaxWidth(), icon = secondaryIcon, height = 64.dp)
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BoothButton(secondaryText, onSecondary, Modifier.weight(1f), icon = secondaryIcon, height = 64.dp)
            BoothButton(primaryText, onPrimary, Modifier.weight(1f), primary = true, icon = primaryIcon, height = 64.dp)
        }
    }
}

// ---- Shared ----

/**
 * The card is measured first and the print takes whatever height is left, so the QR code is as large as the
 * screen allows and never clips, with or without the inactivity banner above. The optional e-mail block hangs
 * below that content (see [BelowLayout]): it comes in without moving the print or the buttons when there is room.
 */
@Composable
private fun SharedLayout(
    state: BoothScreen.Shared,
    wide: Boolean,
    compact: Boolean,
    zone: ZoneId,
    onAddPhotos: () -> Unit,
    onFinish: () -> Unit,
    mail: (@Composable (compact: Boolean) -> Unit)?,
) {
    val actions: @Composable (stacked: Boolean) -> Unit = { stacked ->
        ActionPair(
            primaryText = stringResource(Res.string.photobooth_finish),
            primaryIcon = null,
            onPrimary = onFinish,
            secondaryText = stringResource(Res.string.photobooth_shared_add),
            secondaryIcon = Icons.Default.AddAPhoto,
            onSecondary = onAddPhotos,
            stacked = stacked,
        )
    }
    if (wide) {
        // With the keyboard up the row gets shorter and the print shrinks to stay whole; the column on the right scrolls.
        Row(
            modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 48.dp, vertical = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                QrPrint(state.url, Modifier.fillMaxHeight().aspectRatio(1f / QR_PRINT_RATIO, matchHeightConstraintsFirst = true))
            }
            BelowLayout(
                modifier = Modifier.width(460.dp).fillMaxHeight(),
                gap = 16.dp,
                base = {
                    BoothCard(Modifier.fillMaxWidth(), compact = false, alignStart = true) {
                        SharedText(state, zone, alignStart = true, compact = false)
                        Spacer(Modifier.height(28.dp))
                        actions(true)
                    }
                },
                below = { mail?.invoke(false) },
            )
        }
    } else {
        BelowLayout(
            modifier = Modifier.fillMaxSize().imePadding()
                .padding(horizontal = if (compact) 16.dp else 48.dp, vertical = if (compact) 16.dp else 40.dp),
            gap = if (compact) 16.dp else 32.dp,
            print = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    QrPrint(
                        state.url,
                        Modifier
                            .widthIn(max = if (compact) 340.dp else 520.dp)
                            .aspectRatio(1f / QR_PRINT_RATIO, matchHeightConstraintsFirst = true),
                    )
                }
            },
            printMinHeight = QR_MIN_WIDTH * QR_PRINT_RATIO,
            base = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    BoothCard(Modifier.widthIn(max = 600.dp).fillMaxWidth(), compact = compact, alignStart = false) {
                        SharedText(state, zone, alignStart = false, compact = compact)
                        Spacer(Modifier.height(if (compact) 18.dp else 24.dp))
                        actions(compact)
                    }
                }
            },
            below = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 600.dp)) { mail?.invoke(compact) }
                }
            },
        )
    }
}

/**
 * The optional [print] above the [base] (the card), both centred in the space, and [below] hanging under them. They
 * keep their place when the block below comes in as long as the space under them is tall enough; otherwise they move
 * up just enough, then the print gets less height, never less than [printMinHeight] (the QR code is what the screen
 * is for). Past that, or when the keyboard takes the room, the whole thing scrolls.
 */
@Composable
private fun BelowLayout(
    modifier: Modifier,
    gap: Dp,
    base: @Composable () -> Unit,
    below: @Composable () -> Unit,
    print: (@Composable () -> Unit)? = null,
    printMinHeight: Dp = 0.dp,
) {
    BoxWithConstraints(modifier) {
        val viewport = constraints.maxHeight
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Layout(
                content = {
                    Box(Modifier.fillMaxWidth()) { print?.invoke() }
                    Box(Modifier.fillMaxWidth()) { base() }
                    Box(Modifier.fillMaxWidth()) { below() }
                },
            ) { measurables, c ->
                val width = c.maxWidth
                val gapPx = gap.roundToPx()
                val fixed = Constraints(minWidth = width, maxWidth = width)
                val belowP = measurables[2].measure(fixed)
                val baseP = measurables[1].measure(fixed)
                val need = if (belowP.height > 0) belowP.height + gapPx else 0
                val printMax = maxOf(viewport - need - baseP.height - gapPx, printMinHeight.roundToPx())
                val printP = measurables[0].measure(fixed.copy(maxHeight = printMax))
                val printH = if (print == null) 0 else printP.height + gapPx
                val content = printH + baseP.height
                val total = content + need
                val top = minOf((viewport - content) / 2, viewport - total).coerceAtLeast(0)
                layout(width, maxOf(viewport, top + total)) {
                    printP.place(0, top)
                    baseP.place(0, top + printH)
                    belowP.place(0, top + content + gapPx)
                }
            }
        }
    }
}

@Composable
private fun SharedText(state: BoothScreen.Shared, zone: ZoneId, alignStart: Boolean, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val align = if (alignStart) TextAlign.Start else TextAlign.Center
    CardTitle(stringResource(Res.string.photobooth_shared_title), alignStart, compact)
    Spacer(Modifier.height(if (compact) 16.dp else 22.dp))
    val locale = Locale.forLanguageTag(LocalAppLocale.current)
    val (day, time) = remember(state.expiresAtMillis, locale, zone) { linkEndParts(state.expiresAtMillis, locale, zone) }
    // An icon beside each line where the text is left-aligned; centred text reads better without.
    NoteLine(
        icon = Icons.Outlined.Schedule.takeIf { alignStart },
        text = stringResource(Res.string.photobooth_shared_until, day, time),
        color = colors.onSurface,
        strong = true,
        align = align,
    )
    Spacer(Modifier.height(10.dp))
    NoteLine(
        icon = Icons.Outlined.Info.takeIf { alignStart },
        text = stringResource(Res.string.photobooth_shared_kept),
        color = colors.onSurfaceVariant,
        strong = false,
        align = align,
    )
}

@Composable
private fun NoteLine(icon: ImageVector?, text: String, color: Color, strong: Boolean, align: TextAlign) {
    Row(verticalAlignment = Alignment.Top) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = if (strong) boothText(MaterialTheme.typography.titleMedium, FontWeight.Bold, 0.2f)
            else MaterialTheme.typography.bodyMedium,
            color = color,
            textAlign = align,
        )
    }
}

/** Narrowest the QR print gets on any screen. */
private val QR_MIN_WIDTH = 200.dp

/** Height over width of the print holding the QR code: a square, its margins and a caption strip below. */
internal const val QR_PRINT_RATIO = 1.18f

/**
 * The QR code on a white instant print, as the booth's photos are shown: white whatever the theme, so it scans
 * in the dark, with a quiet margin of several modules all around and the booth's name in the strip below.
 */
@Composable
internal fun QrPrint(url: String, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, url) {
        value = withContext(Dispatchers.Default) { QRCodeUtils.generateQrImageBitmap(url, QR_SIZE_PX) }
    }
    val motion = adminMotionOn()
    val settle = remember(url) { Animatable(if (motion) 0f else 1f) }
    // The print with the link lands with a little bounce, and a burst of confetti says the photos are ready.
    LaunchedEffect(url) { if (motion) settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 220f)) else settle.snapTo(1f) }
    val shape = RoundedCornerShape(20.dp)
    val qrDescription = stringResource(Res.string.photobooth_shared_qr)
    BoxWithConstraints(modifier) {
        val margin = maxWidth * 0.085f
        val captionSp = (maxWidth.value * 0.06f).coerceIn(13f, 28f)
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = settle.value
                    scaleX = 0.86f + 0.14f * t
                    scaleY = 0.86f + 0.14f * t
                    rotationZ = (1f - t) * -5f
                    translationY = (1f - t) * 48.dp.toPx()
                    alpha = (t * 2f).coerceIn(0f, 1f)
                }
                .boothSoftShadow(20.dp, blur = 26.dp, offsetY = 14.dp, opacity = 0.4f)
                .clip(shape)
                .background(Color.White)
                .padding(start = margin, end = margin, top = margin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                bitmap?.let {
                    Image(
                        bitmap = it,
                        contentDescription = qrDescription,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                PrintCaption(stringResource(Res.string.photobooth_mode), captionSp)
            }
        }
        ConfettiBurst(burst = 1, modifier = Modifier.matchParentSize())
    }
}

/** "PhotoBooth" in the brand's two weights, in ink on the white print whatever the theme. */
@Composable
private fun PrintCaption(title: String, sizeSp: Float) {
    val splitAt = title.indexOf("Booth").takeIf { it > 0 } ?: title.length
    val font = boothText(MaterialTheme.typography.titleLarge, FontWeight.ExtraBold).fontFamily
    Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.ExtraBold, color = PrintInk, letterSpacing = 0.4.sp))
            append(title.substring(0, splitAt))
            pop()
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontWeight = FontWeight.Light, fontStyle = FontStyle.Italic, color = PrintInk.copy(alpha = 0.7f), letterSpacing = 1.2.sp,
                ),
            )
            append(title.substring(splitAt))
            pop()
        },
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = font, fontSize = sizeSp.sp),
        maxLines = 1,
    )
}

private val PrintInk = Color(0xFF1E1B18)
private const val QR_SIZE_PX = 720
