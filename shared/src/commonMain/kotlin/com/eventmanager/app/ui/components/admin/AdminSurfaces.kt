package com.eventmanager.app.ui.components.admin

import com.eventmanager.app.ui.platform.AppAppearanceState
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Corner radii of the admin pages. Pills use RoundedCornerShape(50). */
object AdminShapes {
    /** Big panels and page cards. */
    val panel = RoundedCornerShape(22.dp)
    /** List rows on phones, tables, grouped lists. */
    val row = RoundedCornerShape(16.dp)
    /** Small tiles inside a card (stats, calendar cells). */
    val tile = RoundedCornerShape(12.dp)
    val pill = RoundedCornerShape(50)
}

/**
 * How opaque the admin surfaces are over the animated background. High enough that text on
 * them reads like on a plain page, low enough that the background still shows at the edges.
 */
/** Admin surfaces are opaque: the background shows around them, never through them. */
const val AdminSurfaceAlpha = 1f

@Composable
fun isDarkScheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * Border of admin cards, pills and fields. In dark themes outlineVariant is often the same as
 * surfaceVariant, so it would vanish; outline at a low alpha stays visible there.
 */
@Composable
fun adminBorderColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (isDarkScheme()) scheme.outline.copy(alpha = 0.55f) else scheme.outline.copy(alpha = 0.35f)
}

/**
 * Fill of cards and rows. It is never the background's own colour, so a card reads as a solid
 * object over the animated lines: white in light themes, a step lighter than the page in dark ones.
 */
@Composable
fun adminCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val color = if (isDarkScheme()) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
    return color.copy(alpha = adminUiOpacity())
}

/** Fill of pills, search fields and pickers: a step above the cards so they also stand out inside one. */
@Composable
fun adminFieldColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val color = if (isDarkScheme()) scheme.surfaceContainerHighest else scheme.surfaceContainerLowest
    return color.copy(alpha = adminUiOpacity())
}

/**
 * The "UI opacity" setting: 1 keeps cards and fields solid; lower values let the (blurred)
 * background show through them.
 */
@Composable
fun adminUiOpacity(): Float = LocalUiOpacityOverride.current ?: AppAppearanceState.uiOpacity

/** Set by a space with its own look (the Billetterie) so its cards follow its own opacity. */
val LocalUiOpacityOverride = androidx.compose.runtime.compositionLocalOf<Float?> { null }

/**
 * Soft shadow that lifts cards and controls off the background in light themes (dark themes rely
 * on tone). None once cards are see-through: the shadow would show through them as a grey patch.
 */
@Composable
fun adminLift(): Dp = if (isDarkScheme() || adminUiOpacity() < 0.98f) 0.dp else 2.dp

/**
 * A panel over the animated background. The background shows a little around it; text sits on
 * a near opaque surface so it stays readable.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = AdminShapes.panel,
    alpha: Float = AdminSurfaceAlpha,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = shape,
        color = adminCardColor().let { it.copy(alpha = it.alpha * alpha) },
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = adminLift(),
        content = content,
    )
}

/**
 * One row of a phone list: same card, height and spacing on every admin page.
 * [selected] tints it like a selected table row.
 */
@Composable
fun AdminRowCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) scheme.secondaryContainer else adminCardColor(),
        animationSpec = adminTween(180),
        label = "rowCard",
    )
    val interaction = remember { MutableInteractionSource() }
    val clickable = onClick != null || onLongClick != null
    Surface(
        shape = AdminShapes.row,
        color = bg,
        contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (selected) scheme.secondary.copy(alpha = 0.5f) else adminBorderColor()),
        shadowElevation = if (selected) 0.dp else adminLift(),
        modifier = modifier.fillMaxWidth().then(if (clickable) Modifier.adminPress(interaction, AdminRowPressScale) else Modifier),
    ) {
        val clickModifier = if (!clickable) Modifier
        else Modifier.combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
        Row(
            clickModifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Space between rows of a phone list. */
val AdminRowSpacing = 8.dp

/** Background of a table row that brightens under the pointer and when selected, with a short fade. */
@Composable
fun Modifier.rowHighlight(selected: Boolean, shape: Shape? = null, onClick: (() -> Unit)?): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        when {
            selected -> scheme.secondaryContainer
            hovered && onClick != null -> scheme.onSurface.copy(alpha = 0.06f)
            else -> Color.Transparent
        },
        animationSpec = adminTween(180),
        label = "rowHighlight",
    )
    val base = if (shape != null) this.clip(shape) else this
    val painted = base.background(color).hoverable(interaction)
    return if (onClick == null) painted
    else painted.clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
}

/**
 * Pinned top of a phone admin page, on a near opaque band so nothing floats on the animated
 * background: back arrow (sub-screens), title, actions, then optional controls (switch, search,
 * filters, week strip) in [below].
 */
@Composable
fun AdminPhoneHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backDescription: String? = null,
    titleTrailing: (@Composable RowScope.() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surface.copy(alpha = AdminSurfaceAlpha), contentColor = scheme.onSurface, modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backDescription)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            title,
                            style = if (onBack != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                        )
                        titleTrailing?.invoke(this)
                    }
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (actions != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
            }
            if (below != null) {
                androidx.compose.runtime.CompositionLocalProvider(LocalInAdminPhoneHeader provides true) {
                    Column(
                        Modifier.padding(start = if (onBack != null) 12.dp else 0.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = below,
                    )
                }
            }
        }
    }
}

/** Page title of a wide admin page. */
@Composable
fun AdminPageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier.semantics { heading() })
}

/** Small heading above a group of rows ("Lundi 21 décembre", "Orion"). */
@Composable
fun AdminSectionLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Title inside a card. */
@Composable
fun AdminCardTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** "Nothing here": always on a card, never as loose text on the background. */
@Composable
fun AdminEmptyState(text: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Box(Modifier.padding(horizontal = 20.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Green for good news (arrived, money in). Theme roles are not green in every one of the app's
 * colour themes, so this is a fixed pair, readable on light and dark surfaces.
 */
@Composable
fun positiveColor(): Color = if (isDarkScheme()) Color(0xFF7BD89F) else Color(0xFF1F7A45)

@Composable
fun positiveContainerColor(): Color = if (isDarkScheme()) Color(0xFF1E4A31) else Color(0xFFD5F2DF)

@Composable
fun onPositiveContainerColor(): Color = if (isDarkScheme()) Color(0xFFCDEFD9) else Color(0xFF0F3D22)

/** Grey for zeros and dashes in tables: quieter than other text, still readable. */
@Composable
fun adminMutedColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f)

/** True inside the controls of an [AdminPhoneHeader], whose content is inset 16 dp from both screen edges. */
internal val LocalInAdminPhoneHeader = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A row of pills that scrolls sideways. Inside a phone header it runs to the screen edges, so
 * the last pill slides out under the edge instead of being cut 16 dp before it; it still starts
 * and ends aligned with the rest of the header.
 */
@Composable
fun Modifier.adminScrollRow(): Modifier {
    val state = androidx.compose.foundation.rememberScrollState()
    if (!LocalInAdminPhoneHeader.current) return this.horizontalScroll(state)
    val bleed = 16.dp
    return this
        .layout { measurable, constraints ->
            if (!constraints.hasBoundedWidth) {
                val p = measurable.measure(constraints)
                return@layout layout(p.width, p.height) { p.place(0, 0) }
            }
            val extra = bleed.roundToPx()
            val wide = constraints.maxWidth + extra * 2
            val p = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
            layout(constraints.maxWidth, p.height) { p.place(-extra, 0) }
        }
        .horizontalScroll(state)
        .padding(horizontal = bleed)
}
