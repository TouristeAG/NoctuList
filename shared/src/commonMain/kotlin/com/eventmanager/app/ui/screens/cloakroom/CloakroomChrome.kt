package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.animation.core.LinearEasing
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import org.jetbrains.compose.resources.stringResource

/** Below this width the cloakroom screens use their phone layout. */
internal val CloakroomPhoneMaxWidth = 600.dp

/** From this width the scan screen puts its whole header on one line. */
internal val CloakroomWideMinWidth = 1000.dp

/** A round button on a card-coloured disc, for the cloakroom headers. */
@Composable
internal fun CloakroomRoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = adminCardColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, adminBorderColor()),
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
        }
    }
}

/** A pill button of the cloakroom bars ("Carte perdue", "POS", "Terminer l'inventaire"). */
@Composable
internal fun CloakroomPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    height: Dp = 48.dp,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = AdminShapes.pill,
        color = if (primary) scheme.primary else adminCardColor(),
        contentColor = if (primary) scheme.onPrimary else scheme.onSurface,
        border = if (primary) null else BorderStroke(1.dp, adminBorderColor()),
        modifier = modifier.heightIn(min = height).alpha(if (enabled) 1f else 0.45f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (primary) scheme.onPrimary else scheme.primary)
            }
            Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The venue of the screen. With [onClick] it opens the venue choice and shows a small arrow. */
@Composable
internal fun CloakroomVenueChip(
    name: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.height(height).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
    val color = adminCardColor()
    val border = BorderStroke(1.dp, adminBorderColor())
    if (onClick != null) {
        Surface(onClick = onClick, shape = AdminShapes.pill, color = color, border = border, modifier = modifier, content = content)
    } else {
        Surface(shape = AdminShapes.pill, color = color, border = border, modifier = modifier, content = content)
    }
}

/**
 * The venue choice of the cloakroom: a pill that opens a menu of the venues. With a single venue it
 * only shows its name.
 * [label] names an option; the organisation is added by the caller when several are signed in.
 */
@Composable
internal fun CloakroomVenueSelector(
    options: List<CloakroomVenueRef>,
    selected: CloakroomVenueRef,
    label: (CloakroomVenueRef) -> String,
    onPick: (CloakroomVenueRef) -> Unit,
    phone: Boolean,
    modifier: Modifier = Modifier,
) {
    val height = if (phone) 38.dp else 40.dp
    if (options.size <= 1) {
        Box(modifier, contentAlignment = Alignment.CenterStart) {
            CloakroomVenueChip(label(selected), onClick = null, height = height)
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        CloakroomVenueChip(label(selected), onClick = { open = true }, height = height)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option), fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        open = false
                        onPick(option)
                    },
                )
            }
        }
    }
}

/** A status pill: a coloured dot and a short label, red tinted when [ok] is false. */
@Composable
internal fun CloakroomStatusPill(label: String, ok: Boolean, okDot: Color, height: Dp = 40.dp) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = AdminShapes.pill,
        color = if (ok) adminCardColor() else scheme.errorContainer.copy(alpha = 0.55f),
        contentColor = if (ok) scheme.onSurface else scheme.onErrorContainer,
        border = BorderStroke(1.dp, if (ok) adminBorderColor() else scheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.height(height).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) okDot else scheme.error))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** The NFC disc with a ring that grows and fades, still when animations are off. */
@Composable
internal fun CloakroomNfcRing(diameter: Dp) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        if (adminMotionOn()) {
            val transition = rememberInfiniteTransition(label = "cloakroom_ring")
            val progress by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
                label = "cloakroom_ring_progress",
            )
            Box(
                Modifier
                    .size(diameter * 0.84f)
                    .graphicsLayer {
                        val eased = 1f - (1f - progress) * (1f - progress)
                        val scale = 0.85f + 0.65f * eased
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.9f * (1f - eased)
                    }
                    .border(2.dp, scheme.primary, CircleShape),
            )
        }
        Box(
            Modifier.size(diameter * 0.76f).clip(CircleShape).background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Nfc, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(diameter * 0.34f))
        }
    }
}

/** Back button and page title of the inventory and venue screens; [trailing] sits on the right. */
@Composable
internal fun CloakroomPageHeader(
    title: String,
    onBack: () -> Unit,
    phone: Boolean,
    subtitle: String? = null,
    /** Drawn right after the title (tabs); the title then keeps its own width and [trailing] goes to the end. */
    afterTitle: (@Composable RowScope.() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (phone) 12.dp else 24.dp, end = if (phone) 16.dp else 24.dp, top = if (phone) 10.dp else 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CloakroomRoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onBack, size = if (phone) 40.dp else 44.dp)
        Column(if (afterTitle == null) Modifier.weight(1f) else Modifier.padding(end = 4.dp)) {
            Text(
                title,
                style = if (phone) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (afterTitle != null) {
            afterTitle()
            Spacer(Modifier.weight(1f))
        }
        trailing()
    }
}

/** A bar pinned at the bottom of a phone screen, on a near opaque band. */
@Composable
internal fun CloakroomBottomBand(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { content() }
    }
}
