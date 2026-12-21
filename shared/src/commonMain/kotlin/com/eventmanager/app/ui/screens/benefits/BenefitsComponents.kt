package com.eventmanager.app.ui.screens.benefits

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.utils.rankStringResource
import org.jetbrains.compose.resources.stringResource
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

// ---------- Text helpers ----------

/** Language for numbers and dates: the one chosen in the app. Set by the page. */
internal object BenefitsLocale {
    @Volatile
    var current: Locale = Locale.getDefault()
}

internal fun groupedNumber(value: Long): String = NumberFormat.getIntegerInstance(BenefitsLocale.current).format(value)

/** "1 284 CHF": credits are shown in whole units, the cents add nothing to an overview. */
internal fun creditText(amount: Double, currency: String): String = "${groupedNumber(amount.roundToInt().toLong())} $currency"

@Composable
internal fun rankLabel(rank: VolunteerRank): String = when (rank) {
    VolunteerRank.NOVA, VolunteerRank.ETOILE -> rankStringResource(Res.string.stats_rank_nova)
    VolunteerRank.GALAXIE -> rankStringResource(Res.string.stats_rank_galaxie)
    VolunteerRank.ORION -> rankStringResource(Res.string.stats_rank_orion)
    VolunteerRank.VETERAN -> rankStringResource(Res.string.stats_rank_veteran)
    VolunteerRank.SPECIAL -> RankNames.display(rank, stringResource(Res.string.benefits_rank_special))
}

/** The rank colors the benefits page always used, so a rank keeps its color across the app. */
@Composable
internal fun rankAccent(rank: VolunteerRank?): Color {
    val scheme = MaterialTheme.colorScheme
    return when (rank) {
        VolunteerRank.NOVA, VolunteerRank.ETOILE -> scheme.primary
        VolunteerRank.GALAXIE -> Color(0xFF7C3AED)
        VolunteerRank.ORION -> scheme.error
        VolunteerRank.VETERAN -> scheme.outline
        VolunteerRank.SPECIAL -> scheme.tertiary
        null -> scheme.outlineVariant
    }
}

@Composable
internal fun mutedColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

/** "24 +11": the count, then the companions in a lighter grey. A zero count is drawn muted. */
@Composable
internal fun CountPlus(
    count: Int,
    plus: Int,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = MaterialTheme.typography.bodyMedium.fontSize,
    fontWeight: FontWeight = FontWeight.Medium,
    textAlign: TextAlign = TextAlign.End,
) {
    val scheme = MaterialTheme.colorScheme
    val muted = mutedColor()
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = if (count == 0 && plus == 0) muted else scheme.onSurface)) { append(groupedNumber(count.toLong())) }
        if (plus > 0) {
            withStyle(SpanStyle(color = scheme.onSurfaceVariant, fontWeight = FontWeight.Normal, fontSize = fontSize * 0.72f)) {
                append(" +"); append(plus.toString())
            }
        }
    }
    Text(text, modifier = modifier, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = 1)
}

@Composable
internal fun NumberCell(text: String, zero: Boolean, modifier: Modifier = Modifier, bold: Boolean = false) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
        color = if (zero) mutedColor() else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.End,
        maxLines = 1,
    )
}

@Composable
internal fun RankDot(rank: VolunteerRank?, size: Dp = 9.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(rankAccent(rank)))
}

// ---------- Header ----------

@Composable
internal fun BenefitsHeader(dateText: String, onOpenHelp: () -> Unit, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.benefits_title),
            style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(6.dp))
        Surface(
            onClick = onOpenHelp,
            shape = CircleShape,
            color = scheme.surface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.size(30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = stringResource(Res.string.benefits_overview_info_button),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(dateText, style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

// ---------- Overview figures ----------

@Composable
internal fun SectionTitle(text: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Text(trailing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A big figure with its label underneath. [plus] shows companions as "+n". */
@Composable
internal fun Figure(
    value: Double,
    label: String,
    modifier: Modifier = Modifier,
    plus: Int = 0,
    suffix: String? = null,
    big: Boolean = true,
) {
    val shown = animatedCount(value)
    val plusShown = animatedCount(plus.toDouble())
    val scheme = MaterialTheme.colorScheme
    val size = if (big) 34.sp else 26.sp
    Column(modifier) {
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = if (value == 0.0 && plus == 0) mutedColor() else scheme.onSurface)) {
                append(groupedNumber(shown.roundToInt().toLong()))
            }
            if (suffix != null) {
                withStyle(SpanStyle(fontSize = size * 0.48f, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant)) { append(" $suffix") }
            }
            if (plus > 0) {
                withStyle(SpanStyle(fontSize = size * 0.6f, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant)) {
                    append(" +"); append(plusShown.roundToInt().toString())
                }
            }
        }
        Text(text, fontSize = size, fontWeight = FontWeight.SemiBold, maxLines = 1, lineHeight = size * 1.1f)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Share of volunteers with an active benefit, as a slim bar that fills when the page opens. */
@Composable
internal fun ShareBar(part: Int, total: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val target = if (total <= 0) 0.0 else part.toDouble() / total
    val fraction = animatedCount(target).toFloat()
    Box(modifier.height(6.dp).clip(RoundedCornerShape(50)).background(scheme.onSurface.copy(alpha = 0.08f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(scheme.primary))
    }
}

// ---------- Filter switch and search ----------

/** Options of the volunteer list, as a pill with a thumb that slides to the chosen one. */
@Composable
internal fun <T> PillTabs(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    segmentWidth: Dp = 132.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Box(Modifier.padding(4.dp)) {
            val thumbOffset by animateDpAsState(segmentWidth * index, animationSpec = benefitsSpring(stiffness = 520f), label = "tabsThumb")
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .width(segmentWidth)
                    .height(34.dp)
                    .shadow(2.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surface),
            )
            Row {
                options.forEachIndexed { i, (value, label) ->
                    val active = i == index
                    val textColor by animateColorAsState(
                        if (active) scheme.onSurface else scheme.onSurfaceVariant,
                        animationSpec = benefitsTween(200),
                        label = "tabsText",
                    )
                    Box(
                        Modifier
                            .width(segmentWidth)
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelect(value) }
                            .semantics { role = Role.Tab; this.selected = active },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Phone variant of the tabs: chips in a row that scrolls sideways. */
@Composable
internal fun FilterChipPill(label: String, active: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) scheme.secondaryContainer else scheme.surface.copy(alpha = 0.88f), benefitsTween(200), label = "chipBg")
    val fg by animateColorAsState(if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant, benefitsTween(200), label = "chipFg")
    Text(
        label,
        color = fg,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, if (active) Color.Transparent else scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { role = Role.Tab; selected = active }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
internal fun PillSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateColorAsState(if (focused) scheme.surface else scheme.surface.copy(alpha = 0.7f), benefitsTween(160), label = "searchFill")
    val border by animateColorAsState(
        if (focused) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.4f),
        benefitsTween(160),
        label = "searchBorder",
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {}),
        modifier = modifier.height(42.dp),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(50))
                    .background(fill)
                    .border(1.dp, border, RoundedCornerShape(50))
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Spacer(Modifier.width(10.dp))
                }
            }
        },
    )
}

// ---------- Benefit wording ----------

/** "Entrée +1 · 50% de rabais · extraordinaire", or null when the volunteer has nothing active. */
@Composable
internal fun activePerksText(row: VolunteerBenefitsRow): String? {
    val parts = buildList {
        when {
            row.freeEntry && row.companions > 0 -> add("${stringResource(Res.string.benefits_entry)} +${row.companions}")
            row.freeEntry -> add(stringResource(Res.string.benefits_entry))
            row.companions > 0 -> add("+${row.companions}")
        }
        if (row.discount > 0) add(stringResource(Res.string.benefits_discount_value, row.discount))
        if (row.extraordinary) add(stringResource(Res.string.benefits_extraordinary_one))
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Columns share the row by weight; the first one is wider. */
internal fun RowScope.cell(weight: Float): Modifier = Modifier.weight(weight)
