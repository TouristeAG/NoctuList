package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.CheckAgeSentence
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.onboarding.CheckLine
import com.eventmanager.app.onboarding.CheckLineKind
import com.eventmanager.app.onboarding.checkAge
import com.eventmanager.app.onboarding.checkIsFresh
import com.eventmanager.app.onboarding.checkAgeSentence
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_check_consent
import com.eventmanager.app.resources.onboarding_check_error_access
import com.eventmanager.app.resources.onboarding_check_error_access_here
import com.eventmanager.app.resources.onboarding_check_error_address
import com.eventmanager.app.resources.onboarding_check_error_api
import com.eventmanager.app.resources.onboarding_check_error_busy
import com.eventmanager.app.resources.onboarding_check_error_network
import com.eventmanager.app.resources.onboarding_check_error_not_found
import com.eventmanager.app.resources.onboarding_check_error_other
import com.eventmanager.app.resources.onboarding_check_error_sheet_shape
import com.eventmanager.app.resources.onboarding_check_error_tab
import com.eventmanager.app.resources.onboarding_check_error_too_big
import com.eventmanager.app.resources.onboarding_check_error_write
import com.eventmanager.app.resources.onboarding_check_never
import com.eventmanager.app.resources.onboarding_check_never_here
import com.eventmanager.app.resources.onboarding_check_now
import com.eventmanager.app.resources.onboarding_check_running
import com.eventmanager.app.resources.onboarding_check_error_sheet_too_big
import com.eventmanager.app.resources.onboarding_check_error_too_big_other
import com.eventmanager.app.resources.onboarding_check_error_address_other
import com.eventmanager.app.resources.onboarding_check_error_tab_other
import com.eventmanager.app.resources.onboarding_check_consent_other
import com.eventmanager.app.resources.onboarding_check_never_here_server
import com.eventmanager.app.resources.onboarding_check_done_days_many
import com.eventmanager.app.resources.onboarding_check_done_days_one
import com.eventmanager.app.resources.onboarding_check_done_hours_many
import com.eventmanager.app.resources.onboarding_check_done_hours_one
import com.eventmanager.app.resources.onboarding_check_done_minutes_many
import com.eventmanager.app.resources.onboarding_check_done_minutes_one
import com.eventmanager.app.resources.onboarding_check_done_now
import com.eventmanager.app.resources.onboarding_check_waiting
import com.eventmanager.app.resources.onboarding_empty_link
import com.eventmanager.app.resources.onboarding_link_form
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** How often a "il y a …" line is written again. */
private const val AGE_TICK_MS = 30_000L

/** The sentence of [line]. Also used by the settings block. */
@Composable
fun onboardingCheckText(line: CheckLine): String = when (line.kind) {
    CheckLineKind.DONE -> rememberCheckedAgoText(line.at)
    CheckLineKind.RUNNING -> stringResource(Res.string.onboarding_check_running)
    CheckLineKind.NEVER -> stringResource(Res.string.onboarding_check_never)
    CheckLineKind.NEVER_HERE -> stringResource(Res.string.onboarding_check_never_here)
    CheckLineKind.NEVER_HERE_SERVER -> stringResource(Res.string.onboarding_check_never_here_server)
    CheckLineKind.WAITING -> stringResource(Res.string.onboarding_check_waiting)
    CheckLineKind.CONSENT -> stringResource(
        if (line.actionable) Res.string.onboarding_check_consent else Res.string.onboarding_check_consent_other,
    )
    CheckLineKind.ERROR_ACCESS -> stringResource(Res.string.onboarding_check_error_access)
    CheckLineKind.ERROR_ACCESS_HERE -> stringResource(Res.string.onboarding_check_error_access_here)
    CheckLineKind.ERROR_NOT_FOUND -> stringResource(Res.string.onboarding_check_error_not_found)
    CheckLineKind.ERROR_API -> stringResource(Res.string.onboarding_check_error_api)
    CheckLineKind.ERROR_NETWORK -> stringResource(Res.string.onboarding_check_error_network)
    CheckLineKind.ERROR_TAB -> stringResource(
        if (line.actionable) Res.string.onboarding_check_error_tab else Res.string.onboarding_check_error_tab_other,
    )
    CheckLineKind.ERROR_ADDRESS -> stringResource(
        if (line.actionable) Res.string.onboarding_check_error_address else Res.string.onboarding_check_error_address_other,
    )
    CheckLineKind.ERROR_TOO_BIG -> stringResource(
        if (line.actionable) Res.string.onboarding_check_error_too_big else Res.string.onboarding_check_error_too_big_other,
    )
    CheckLineKind.ERROR_SHEET_TOO_BIG -> stringResource(Res.string.onboarding_check_error_sheet_too_big)
    CheckLineKind.ERROR_BUSY -> stringResource(Res.string.onboarding_check_error_busy)
    CheckLineKind.ERROR_SHEET_SHAPE -> stringResource(Res.string.onboarding_check_error_sheet_shape)
    CheckLineKind.ERROR_WRITE -> stringResource(Res.string.onboarding_check_error_write)
    CheckLineKind.ERROR_OTHER -> stringResource(Res.string.onboarding_check_error_other, line.code)
}

/** « Formulaire vérifié à l'instant », « … il y a 2 min », « … il y a 3 h », « … il y a 4 j », written again every 30 s. */
@Composable
fun rememberCheckedAgoText(at: Long): String {
    var now by remember(at) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(at) {
        while (true) {
            delay(AGE_TICK_MS)
            now = System.currentTimeMillis()
        }
    }
    val (sentence, count) = checkAgeSentence(checkAge(at, now))
    val n = count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return when (sentence) {
        CheckAgeSentence.NOW -> stringResource(Res.string.onboarding_check_done_now)
        CheckAgeSentence.MINUTES_ONE -> stringResource(Res.string.onboarding_check_done_minutes_one)
        CheckAgeSentence.MINUTES_MANY -> stringResource(Res.string.onboarding_check_done_minutes_many, n)
        CheckAgeSentence.HOURS_ONE -> stringResource(Res.string.onboarding_check_done_hours_one)
        CheckAgeSentence.HOURS_MANY -> stringResource(Res.string.onboarding_check_done_hours_many, n)
        CheckAgeSentence.DAYS_ONE -> stringResource(Res.string.onboarding_check_done_days_one)
        CheckAgeSentence.DAYS_MANY -> stringResource(Res.string.onboarding_check_done_days_many, n)
    }
}

/**
 * The colour of the dot in front of a line: green after a check of the last day (neutral when older), red on an
 * error, amber when consent is missing.
 */
@Composable
private fun dotColor(line: CheckLine): Color {
    val scheme = MaterialTheme.colorScheme
    return when {
        line.error -> scheme.error
        line.kind == CheckLineKind.DONE && checkIsFresh(line.at, System.currentTimeMillis()) -> pillColors(PillTone.OK).content
        // Not primary: in the light theme it is a red-orange too close to the error red.
        line.kind == CheckLineKind.RUNNING -> scheme.secondary
        line.kind == CheckLineKind.CONSENT -> pillColors(PillTone.ATTENTION).content
        else -> scheme.outline
    }
}

/**
 * The state of the linked form in the board's top bar, as in the mockup: a soft pill with a coloured dot and the
 * shared state, then, when this device has a problem of its own, a second line for it ([local]); then a small
 * « Vérifier » button when this device can check. A consent line the reader can act on ([CheckLine.actionable])
 * makes the pill open the settings through [onOpenSettings], and so does an error that tells the organisation admin to
 * relink in the settings. Each line wraps to [maxLines] at most (three where the pill has a line of its own).
 */
@Composable
internal fun FormCheckStatus(
    line: CheckLine,
    local: CheckLine?,
    canCheck: Boolean,
    running: Boolean,
    checkEnabled: Boolean,
    onCheck: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    val scheme = MaterialTheme.colorScheme
    // Every line the reader can act on says « dans les réglages »: consent, a tab or address to relink, a form too big.
    val actionable = listOfNotNull(line, local).any { it.actionable }
    val opensSettings = actionable && onOpenSettings != null
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                // A 28 dp pill to the eye, a 48 dp target to the finger when it can be tapped.
                .then(if (opensSettings) Modifier.minimumInteractiveComponentSize() else Modifier)
                .heightIn(min = 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerLow)
                .then(if (opensSettings) Modifier.clickable(role = Role.Button) { onOpenSettings?.invoke() } else Modifier)
                .padding(start = 10.dp, end = if (opensSettings) 6.dp else 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                StatusLine(line, maxLines, local = false)
                if (local != null) StatusLine(local, maxLines, local = true)
            }
            if (opensSettings) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (canCheck) {
            Spacer(Modifier.width(4.dp))
            CheckNowButton(running = running, enabled = checkEnabled && !running, onClick = onCheck)
        }
    }
}

/**
 * One line of the pill: its dot, level with the first line, then its sentence in `bodySmall`, red for a shared error.
 * This device's own problem ([local]) keeps the red dot but muted text, under the shared state.
 */
@Composable
private fun StatusLine(line: CheckLine, maxLines: Int, local: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Spacer(
            Modifier
                .padding(top = 5.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor(line)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            onboardingCheckText(line),
            style = MaterialTheme.typography.bodySmall,
            color = if (line.error && !local) scheme.error else scheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The round « Vérifier » icon button; its arrows turn while a check runs (they stay still with the page animations off). */
@Composable
private fun CheckNowButton(running: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val rotation = if (running && adminMotionOn()) {
        val transition = rememberInfiniteTransition(label = "onboarding_check")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -360f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "onboarding_check_rotation",
        ).value
    } else {
        0f
    }
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(
            Icons.Default.Sync,
            contentDescription = stringResource(Res.string.onboarding_check_now),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled || running) 1f else 0.38f),
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

/**
 * The empty board of an organisation admin while no form is linked: the sentence, then the way to the settings
 * block « Formulaire ». Side by side on a wide screen, one under the other on a phone.
 */
@Composable
internal fun EmptyLinkLine(compact: Boolean, onLink: () -> Unit) {
    val text = @Composable {
        Text(
            stringResource(Res.string.onboarding_empty_link),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val button = @Composable {
        OutlinedButton(onClick = onLink, contentPadding = PaddingValues(start = 12.dp, end = 16.dp)) {
            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.onboarding_link_form), fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    val edge = if (compact) 16.dp else 24.dp
    if (compact) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = edge).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            text()
            button()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = edge).padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f, fill = false)) { text() }
            button()
        }
    }
}
