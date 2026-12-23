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
                fontWeight = FontWeight.ExtraBold,
                color = if (accent) VerdictColors.Mint else Color.White,
            )
            if (total != null) {
                Text(
                    " / $total",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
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
        color = Color(0xFFFFDAD6),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF5C1A16))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
