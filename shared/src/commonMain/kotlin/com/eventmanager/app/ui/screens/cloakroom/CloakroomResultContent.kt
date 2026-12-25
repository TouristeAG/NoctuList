package com.eventmanager.app.ui.screens.cloakroom

import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomFormerReason
import com.eventmanager.app.data.cloakroom.CloakroomVerdict
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cloakroom_card_ambiguous
import com.eventmanager.app.resources.cloakroom_card_deactivated
import com.eventmanager.app.resources.cloakroom_card_other_venue
import com.eventmanager.app.resources.cloakroom_card_reported_lost
import com.eventmanager.app.resources.cloakroom_card_unknown
import com.eventmanager.app.resources.cloakroom_lost_on
import com.eventmanager.app.resources.cloakroom_reactivate
import com.eventmanager.app.resources.cloakroom_replaced_on
import com.eventmanager.app.ui.screens.ErrorRed
import com.eventmanager.app.ui.screens.SuccessGreen
import com.eventmanager.app.ui.screens.TemporaryGuestUsedAmber
import kotlinx.coroutines.delay
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/** Background of a verdict. Only a valid card is green. */
internal fun cloakroomVerdictColor(verdict: CloakroomVerdict): Color = when (verdict) {
    is CloakroomVerdict.Valid -> SuccessGreen
    is CloakroomVerdict.OtherVenue -> TemporaryGuestUsedAmber
    is CloakroomVerdict.Lost,
    is CloakroomVerdict.Deactivated,
    CloakroomVerdict.Unknown,
    CloakroomVerdict.Ambiguous -> ErrorRed
}

/** Share of the available height the visible digits take on a valid scan. */
private const val VALID_NUMBER_HEIGHT_FRACTION = 0.55f
/** Smaller number when a message has to fit below it. */
private const val REFUSED_NUMBER_HEIGHT_FRACTION = 0.35f
/** Approximate height of a digit glyph, as a share of the font size. */
private const val DIGIT_HEIGHT_EM = 0.72f
/** Approximate advance width of one bold digit, as a share of the font size. */
private const val DIGIT_WIDTH_EM = 0.7f
/** Line box of the number, trimmed close to the digits so the larger font does not push the texts away. */
private const val NUMBER_LINE_HEIGHT_EM = 0.8f

/**
 * Full-screen verdict of a cloakroom scan, readable from far away.
 * [onReactivate] shows the reactivate button on a lost card when not null.
 */
@Composable
fun CloakroomResultContent(
    verdict: CloakroomVerdict,
    onReactivate: ((CloakroomCard) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val motion = adminMotionOn()
    val entrance = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) entrance.animateTo(1f, tween(durationMillis = 180)) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(cloakroomVerdictColor(verdict)),
        contentAlignment = Alignment.Center,
    ) {
        val availableHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(entrance.value)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (verdict) {
                is CloakroomVerdict.Valid -> {
                    BouncingCheck(size = (availableHeight * 0.16f).coerceIn(48.dp, 160.dp))
                    CloakroomNumber(
                        number = verdict.card.number,
                        digitHeight = availableHeight * VALID_NUMBER_HEIGHT_FRACTION,
                        modifier = Modifier.weight(1f, fill = false),
                        struck = false,
                    )
                }
                is CloakroomVerdict.Deactivated -> {
                    CloakroomNumber(
                        number = verdict.card.number,
                        digitHeight = availableHeight * REFUSED_NUMBER_HEIGHT_FRACTION,
                        modifier = Modifier.weight(1f, fill = false),
                        struck = true,
                    )
                    VerdictTitle(stringResource(Res.string.cloakroom_card_deactivated))
                    val date = formatCloakroomDayMonth(verdict.former.deactivatedAt)
                    when (verdict.former.reason) {
                        CloakroomFormerReason.REPLACED.name ->
                            VerdictDetail(stringResource(Res.string.cloakroom_replaced_on, date))
                        CloakroomFormerReason.LOST.name ->
                            VerdictDetail(stringResource(Res.string.cloakroom_lost_on, date))
                    }
                }
                is CloakroomVerdict.Lost -> {
                    CloakroomNumber(
                        number = verdict.card.number,
                        digitHeight = availableHeight * REFUSED_NUMBER_HEIGHT_FRACTION,
                        modifier = Modifier.weight(1f, fill = false),
                        struck = true,
                    )
                    VerdictTitle(stringResource(Res.string.cloakroom_card_reported_lost))
                    val comment = verdict.card.lostComment.trim()
                    if (comment.isNotEmpty()) VerdictDetail(comment, maxLines = 3)
                    if (onReactivate != null) {
                        Spacer(Modifier.height(24.dp))
                        Button(
                            onClick = { onReactivate(verdict.card) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = ErrorRed,
                            ),
                        ) {
                            Text(
                                stringResource(Res.string.cloakroom_reactivate),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                is CloakroomVerdict.OtherVenue -> {
                    CloakroomNumber(
                        number = verdict.card.number,
                        digitHeight = availableHeight * REFUSED_NUMBER_HEIGHT_FRACTION,
                        modifier = Modifier.weight(1f, fill = false),
                        struck = false,
                    )
                    VerdictTitle(stringResource(Res.string.cloakroom_card_other_venue, verdict.card.venueName))
                }
                CloakroomVerdict.Unknown -> VerdictTitle(stringResource(Res.string.cloakroom_card_unknown))
                CloakroomVerdict.Ambiguous -> VerdictTitle(stringResource(Res.string.cloakroom_card_ambiguous))
            }
        }
    }
}

@Composable
private fun BouncingCheck(size: Dp) {
    val motion = adminMotionOn()
    val checkScale = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        delay(80)
        checkScale.animateTo(
            1f,
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }
    Icon(
        Icons.Default.CheckCircle,
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .scale(checkScale.value),
        tint = Color.White,
    )
}

/**
 * The card number, its digits about [digitHeight] tall, shrunk to the space the column leaves
 * once the texts below are placed and to the width for its digit count.
 */
@Composable
private fun CloakroomNumber(number: Int, digitHeight: Dp, struck: Boolean, modifier: Modifier = Modifier) {
    val text = number.toString()
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val byDigits = digitHeight / DIGIT_HEIGHT_EM
        val byBox = maxHeight / NUMBER_LINE_HEIGHT_EM
        val byWidth = maxWidth / (text.length * DIGIT_WIDTH_EM)
        val fontSize = with(LocalDensity.current) {
            minOf(byDigits, byBox, byWidth).coerceAtLeast(24.dp).toSp()
        }
        Text(
            text = text,
            color = Color.White,
            style = androidx.compose.material3.LocalTextStyle.current + TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize * NUMBER_LINE_HEIGHT_EM,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                fontWeight = FontWeight.Black,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun VerdictTitle(text: String) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun VerdictDetail(text: String, maxLines: Int = Int.MAX_VALUE) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = Color.White.copy(alpha = 0.9f),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
    )
}

/** dd.MM in the device time zone. */
internal fun formatCloakroomDayMonth(epochMillis: Long): String {
    val date = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
    return "${date.dayOfMonth.toString().padStart(2, '0')}.${date.monthNumber.toString().padStart(2, '0')}"
}
