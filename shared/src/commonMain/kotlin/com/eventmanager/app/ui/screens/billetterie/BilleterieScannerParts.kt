package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.positiveColor
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.RollingNumber

/**
 * The camera frame of the scanner boards: white corner marks on a centred square and, while the
 * camera runs, a lilac line that sweeps up and down with its glow. A chip says a tap pauses the
 * camera (it is never on by surprise); [bottomHint] sits at the bottom on large screens.
 */
@Composable
fun ScannerViewfinder(
    cameraOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    pauseHint: String? = null,
    bottomHint: String? = null,
    markSize: androidx.compose.ui.unit.Dp = 250.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = LocalAdminMotion.current
    val sweep = rememberInfiniteTransition(label = "viewfinderSweep")
    val y by sweep.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "viewfinderY",
    )
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .clip(shape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A3540), Color(0xFF1A181E))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle),
    ) {
        content()
        Canvas(Modifier.fillMaxSize()) {
            val side = minOf(markSize.toPx(), size.width - 48.dp.toPx(), size.height - 48.dp.toPx())
            val l = (size.width - side) / 2f
            val t = (size.height - side) / 2f
            val r = l + side
            val b = t + side
            val len = side * 0.18f
            val w = 5.dp.toPx()
            val white = Color.White
            listOf(
                Triple(Offset(l, t), Offset(l + len, t), Offset(l, t + len)),
                Triple(Offset(r, t), Offset(r - len, t), Offset(r, t + len)),
                Triple(Offset(l, b), Offset(l + len, b), Offset(l, b - len)),
                Triple(Offset(r, b), Offset(r - len, b), Offset(r, b - len)),
            ).forEach { (corner, h, v) ->
                drawLine(white, corner, h, w, StrokeCap.Round)
                drawLine(white, corner, v, w, StrokeCap.Round)
            }
            if (cameraOn) {
                val lilac = Color(0xFFD0BCFF)
                val ly = if (motion) t + side * y else t + side * 0.48f
                val x0 = l + side * 0.08f
                val x1 = r - side * 0.08f
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, lilac.copy(alpha = 0.35f), Color.Transparent), startY = ly - 18.dp.toPx(), endY = ly + 18.dp.toPx()),
                    topLeft = Offset(x0, ly - 18.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(x1 - x0, 36.dp.toPx()),
                )
                drawLine(lilac, Offset(x0, ly), Offset(x1, ly), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        if (pauseHint != null && cameraOn) {
            Text(
                pauseHint,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (bottomHint != null) {
            Text(
                bottomHint,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
            )
        }
    }
}

/** What the frame shows while the camera is off: a big icon and one line. */
@Composable
fun ScannerViewfinderIdle(icon: ImageVector, text: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(42.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** A status chip of the scanner (camera, NFC reader): a coloured dot, a label, an optional spinner. */
@Composable
fun ScannerStatusChip(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    icon: ImageVector? = null,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(VerdictColors.ScannerCard)
            .border(1.dp, VerdictColors.ScannerLine, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) VerdictColors.Mint else Color(0xFFFFB74D)))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (busy) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFFD0BCFF))
    }
}

/** "9 / 22" style figure with its label, on the dark scanner. */
@Composable
fun ScannerFigure(value: Int, total: Int?, label: String, modifier: Modifier = Modifier, accent: Boolean = false) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(VerdictColors.ScannerCard)
            .border(1.dp, VerdictColors.ScannerLine, RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            RollingNumber(
                value,
                style = MaterialTheme.typography.headlineMedium,
                color = if (accent) VerdictColors.Mint else Color.White,
            )
            if (total != null) {
                Text(
                    " / $total",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (accent) VerdictColors.Mint else Color.White,
                )
            }
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Error line of the scanner. */
@Composable
fun ScannerErrorLine(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/*
 * The scanner of the V3Scanner boards, in the app theme like the earlier scanner: a header, a
 * Webcam card and an NFC reader card side by side, and the name search as a bar at the bottom.
 */

/** Header of the scanner: back, "Scanner", then tonight's temporary guests and [trailing]. */
@Composable
fun ScannerScreenHeader(
    onBack: () -> Unit,
    tempIn: Int,
    tempTotal: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        com.eventmanager.app.ui.components.PageBackButton(onBack)
        com.eventmanager.app.ui.components.PageTitleText(stringResource(Res.string.billeterie_button_scanner), compact = compact, modifier = Modifier.weight(1f))
        if (tempTotal > 0) {
            Row(
                Modifier
                    .height(if (compact) 34.dp else 40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(adminCardColor())
                    .border(1.dp, adminBorderColor(), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(positiveColor()))
                Text(
                    if (compact) "$tempIn / $tempTotal" else "${stringResource(Res.string.billetterie_filter_temporary)} $tempIn / $tempTotal",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun ScannerCardTitle(icon: ImageVector, title: String, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

/** A themed card of the scanner. */
@Composable
private fun Modifier.scannerCard(): Modifier =
    this.clip(RoundedCornerShape(24.dp)).background(adminCardColor()).border(1.dp, adminBorderColor(), RoundedCornerShape(24.dp))

/**
 * The camera card: its title, the picture alone (no frame drawn over it), and the start / stop
 * control: a full-width button under the picture ([buttonBelow]) or a small pill in the title.
 * [previewHeight] null lets the picture take the free height.
 */
@Composable
fun ScannerCameraCard(
    title: String,
    cameraOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    previewHeight: Dp? = null,
    buttonBelow: Boolean = true,
    idle: @Composable BoxScope.() -> Unit,
    preview: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.scannerCard().padding(if (buttonBelow) 20.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(if (buttonBelow) 14.dp else 12.dp)) {
        ScannerCardTitle(Icons.Default.Videocam, title) {
            // Off, a click on the picture turns it on; on, a Pause pill stops it.
            if (!buttonBelow && cameraOn) {
                Row(
                    Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.primaryContainer)
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(if (cameraOn) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                    Text(stringResource(if (cameraOn) Res.string.billetterie_pause else Res.string.billetterie_resume), style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer)
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (previewHeight != null) Modifier.height(previewHeight) else Modifier.weight(1f))
                .clip(RoundedCornerShape(16.dp))
                .background(adminFieldColor())
                .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
                // A click on the picture turns the camera on or off, as on the phone.
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (cameraOn) preview() else idle()
        }
        if (buttonBelow) {
            val interaction = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .adminPress(interaction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primaryContainer)
                    .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(if (cameraOn) Icons.Default.VideocamOff else Icons.Default.Videocam, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(if (cameraOn) Res.string.desktop_billeterie_camera_stop else Res.string.desktop_qr_start_webcam),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** What the camera card shows while the camera is off. */
@Composable
fun ScannerCameraIdle(text: String, action: (@Composable () -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
        Icon(Icons.Default.VideocamOff, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/**
 * The NFC reader card: the reader state as a tinted strip (green connected, red missing,
 * primary while reading), then a big contactless sign and "En attente d'une carte".
 * [compact] is the phone's one-line card.
 */
@Composable
fun ScannerNfcCard(
    connected: Boolean,
    busy: Boolean,
    readerLabel: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    compactTitle: String = "",
    compactHint: String = "",
    footer: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val stateColor = when {
        busy -> scheme.primary
        connected -> ok
        else -> scheme.error
    }
    if (compact) {
        Column(modifier.scannerCard().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Nfc, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(compactTitle, style = MaterialTheme.typography.titleSmall)
                    Text(compactHint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.primary)
                else Box(Modifier.size(10.dp).clip(CircleShape).background(stateColor))
            }
            footer?.invoke()
        }
        return
    }
    Column(modifier.scannerCard().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScannerCardTitle(Icons.Default.Nfc, stringResource(Res.string.desktop_billeterie_nfc_section))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(stateColor.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(stateColor))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        busy -> stringResource(Res.string.desktop_billeterie_nfc_reading)
                        connected -> stringResource(Res.string.billetterie_reader_connected)
                        else -> stringResource(Res.string.desktop_billeterie_nfc_disconnected)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = stateColor,
                )
                if (connected && readerLabel.isNotBlank()) Text(readerLabel, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = stateColor)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(adminFieldColor()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(
                Icons.Default.Contactless,
                contentDescription = null,
                tint = if (connected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(80.dp),
            )
            Text(
                stringResource(if (connected) Res.string.billetterie_waiting_card else Res.string.usb_reader_not_connected),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            footer?.invoke()
        }
    }
}

/**
 * The name search of the scanner, a bar at the bottom: the names open in a panel above it,
 * over the cards. Picking a name opens that person's fiche.
 */
@Composable
fun ScannerSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    hits: List<BilleterieSearchHit>,
    onPick: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit,
    modifier: Modifier = Modifier,
    pill: Boolean = false,
    fieldModifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val height = if (pill) 56.dp else 60.dp
    Box(modifier.fillMaxWidth().onSizeChanged { widthPx = it.width }) {
        BilleterieSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(if (pill) Res.string.billetterie_search_placeholder else Res.string.billetterie_search_name),
            onDone = { hits.firstOrNull()?.let { onPick(it.match) } },
            height = height,
            modifier = fieldModifier.fillMaxWidth(),
        )
        if (!pill && query.isBlank()) {
            Text(
                stringResource(Res.string.billetterie_no_code_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
            )
        }
        if (query.isNotBlank()) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.BottomStart,
                offset = androidx.compose.ui.unit.IntOffset(0, -with(density) { (height + 10.dp).roundToPx() }),
                onDismissRequest = { onQuery("") },
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
            ) {
                Column(
                    Modifier
                        .width(with(density) { widthPx.toDp() }.coerceAtMost(if (pill) 2000.dp else 640.dp))
                        .shadow(18.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(com.eventmanager.app.ui.components.admin.adminPopupColor())
                        .border(1.dp, adminBorderColor(), RoundedCornerShape(20.dp))
                        .padding(8.dp),
                ) {
                    com.eventmanager.app.ui.components.admin.OpaquePopupSurfaces {
                        BilleterieSearchResults(hits, query, stringResource(Res.string.billetterie_search_empty), onPick)
                    }
                }
            }
        }
    }
}

/** Whether the webcam was left on, kept while the app runs so the scanner comes back with it. */
object BilleterieCameraMemory {
    var on: Boolean = false
}
