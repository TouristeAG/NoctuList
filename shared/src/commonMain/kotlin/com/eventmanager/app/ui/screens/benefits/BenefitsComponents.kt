package com.eventmanager.app.ui.screens.benefits

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import com.eventmanager.app.ui.components.admin.AdminCardTitle
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.animatedCount
import com.eventmanager.app.ui.components.admin.rankColors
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

/** "24 +11": the count, then the companions in grey. A zero count is drawn muted. */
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
    val muted = adminMutedColor()
    // The companions stay plain and a little smaller, never below a readable label size.
    val plusSize = maxOf(fontSize.value * 0.86f, MaterialTheme.typography.labelMedium.fontSize.value).sp
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = if (count == 0 && plus == 0) muted else scheme.onSurface)) { append(groupedNumber(count.toLong())) }
        if (plus > 0) {
            withStyle(SpanStyle(color = scheme.onSurfaceVariant, fontWeight = FontWeight.Normal, fontSize = plusSize)) {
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
        color = if (zero) adminMutedColor() else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.End,
        maxLines = 1,
    )
}

@Composable
internal fun RankDot(rank: VolunteerRank?, size: Dp = 9.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(rankColors(rank).accent))
}

// ---------- Header ----------

/** Wide page header: title, help, and today's date on a pill so it reads over the background. */
@Composable
internal fun BenefitsHeader(dateText: String, onOpenHelp: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AdminPageTitle(stringResource(Res.string.benefits_title))
        Spacer(Modifier.width(10.dp))
        Surface(
            onClick = onOpenHelp,
            shape = CircleShape,
            color = adminFieldColor(),
            border = BorderStroke(1.dp, adminBorderColor()),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = stringResource(Res.string.benefits_overview_info_button),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(shape = AdminShapes.pill, color = adminFieldColor(), contentColor = scheme.onSurface, border = BorderStroke(1.dp, adminBorderColor())) {
            Text(dateText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
}

// ---------- Overview figures ----------

/** Title inside a card, with an optional figure after it ("24 sur 86"). */
@Composable
internal fun CardTitle(text: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        AdminCardTitle(text)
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
    val numberStyle = if (big) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall
    val size = numberStyle.fontSize
    Column(modifier) {
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = if (value == 0.0 && plus == 0) adminMutedColor() else scheme.onSurface)) {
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
        Text(text, style = numberStyle, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Share of volunteers with an active benefit, as a slim bar that fills when the page opens. */
@Composable
internal fun ShareBar(part: Int, total: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val target = if (total <= 0) 0.0 else part.toDouble() / total
    val fraction = animatedCount(target).toFloat()
    Box(modifier.height(6.dp).clip(AdminShapes.pill).background(scheme.surfaceVariant)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(AdminShapes.pill).background(scheme.primary))
    }
}

// ---------- Benefit wording ----------

/** "Entrée +1 · 50% de rabais · extraordinaire · 2 entrées futures", or null when the volunteer has nothing. */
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
        // Entries earned earlier, for later events.
        if (row.futureEntries > 0) {
            val entries = if (row.futureEntries == 1) stringResource(Res.string.benefits_future_entries_one)
            else stringResource(Res.string.benefits_future_entries_many, row.futureEntries)
            add(if (row.futureCompanions > 0) "$entries +${row.futureCompanions}" else entries)
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Columns share the row by weight; the first one is wider. */
internal fun RowScope.cell(weight: Float): Modifier = Modifier.weight(weight)
