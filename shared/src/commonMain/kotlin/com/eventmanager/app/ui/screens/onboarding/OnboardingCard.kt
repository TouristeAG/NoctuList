package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.onboarding.AccountDisplay
import com.eventmanager.app.onboarding.OnboardingCheck
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.initials
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_badge_active
import com.eventmanager.app.resources.onboarding_badge_creating
import com.eventmanager.app.resources.onboarding_badge_expired
import com.eventmanager.app.resources.onboarding_badge_form_sent
import com.eventmanager.app.resources.onboarding_badge_refused
import com.eventmanager.app.resources.onboarding_badge_to_review
import com.eventmanager.app.resources.onboarding_move_to
import com.eventmanager.app.resources.onboarding_no_name
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import org.jetbrains.compose.resources.stringResource

private val CardShape = RoundedCornerShape(12.dp)
private val ChipShape = RoundedCornerShape(8.dp)

/** Read-only chips stay legible but stop looking like controls. */
private const val DISABLED_CHIP_ALPHA = 0.55f

/**
 * One person on the board: initials, name, a dot while unseen, then one chip per follow-up check.
 * A click on the card calls [onOpen]; a click on a chip toggles that check only. The menu moves the
 * card to one of [moveTargets]. [enabled] false keeps the card readable and opens it, but disables
 * the chips and the menu. [dragModifier] goes between the card's click handler and its content, so a
 * press taken by a chip or the menu never reaches it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingCard(
    person: OnboardingPerson,
    name: String,
    checks: List<OnboardingCheck>,
    enabled: Boolean,
    onOpen: () -> Unit,
    onToggleCheck: (checkId: String, on: Boolean) -> Unit,
    moveTargets: List<OnboardingColumn>,
    onMoveTo: (columnId: String) -> Unit,
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier,
    account: AccountDisplay = AccountDisplay.NONE,
    /** A tap on the « À valider » label; the rest of the card still opens the fiche. */
    onReviewAccount: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val shown = name.ifBlank { stringResource(Res.string.onboarding_no_name) }
    val unseen = !person.seen
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (dark) Modifier else Modifier.shadow(1.dp, CardShape))
            .clip(CardShape)
            .background(if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest)
            .then(if (dark) Modifier.border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), CardShape) else Modifier)
            .clickable(onClick = onOpen)
            // Inside the click handler and around the chips and the menu: the chips and the menu
            // see a press first, then the drag, then the click.
            .then(dragModifier)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (unseen) scheme.primaryContainer else scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initials(name),
                    style = centeredLabelStyle(12.sp, 12.sp),
                    color = if (unseen) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                shown,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (name.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (unseen) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
            }
            if (moveTargets.isNotEmpty()) {
                MoveMenu(enabled = enabled, targets = moveTargets, onMoveTo = onMoveTo)
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        if (checks.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                checks.forEach { check ->
                    val on = person.checks[check.id]?.on == true
                    CheckChip(
                        label = check.name,
                        on = on,
                        enabled = enabled,
                        onToggle = { onToggleCheck(check.id, !on) },
                    )
                }
            }
        }
        if (account != AccountDisplay.NONE) {
            AccountLabel(
                account,
                Modifier.padding(top = if (checks.isEmpty()) 0.dp else 4.dp, bottom = 8.dp),
                onClick = onReviewAccount.takeIf { account == AccountDisplay.TO_REVIEW },
            )
        }
    }
}

/**
 * Where the person's NoctuList account stands, under the name and the checks: neutral while a form
 * runs, amber when the link expired or a request waits, green once active, red when refused. One
 * line, never cut: every locale's label is short.
 */
@Composable
private fun AccountLabel(account: AccountDisplay, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (account) {
        AccountDisplay.FORM_SENT, AccountDisplay.CREATING, AccountDisplay.NONE -> pillColors(PillTone.NEUTRAL).let { it.container to it.content }
        AccountDisplay.LINK_EXPIRED, AccountDisplay.TO_REVIEW -> pillColors(PillTone.ATTENTION).let { it.container to it.content }
        AccountDisplay.ACTIVE -> pillColors(PillTone.OK).let { it.container to it.content }
        AccountDisplay.REFUSED -> scheme.errorContainer to scheme.onErrorContainer
    }
    val (icon, label) = when (account) {
        AccountDisplay.FORM_SENT, AccountDisplay.NONE -> Icons.AutoMirrored.Outlined.Send to Res.string.onboarding_badge_form_sent
        AccountDisplay.LINK_EXPIRED -> Icons.Outlined.LinkOff to Res.string.onboarding_badge_expired
        AccountDisplay.TO_REVIEW -> Icons.AutoMirrored.Outlined.Rule to Res.string.onboarding_badge_to_review
        AccountDisplay.CREATING -> Icons.Outlined.HourglassTop to Res.string.onboarding_badge_creating
        AccountDisplay.ACTIVE -> Icons.Filled.Check to Res.string.onboarding_badge_active
        AccountDisplay.REFUSED -> Icons.Outlined.Block to Res.string.onboarding_badge_refused
    }
    Row(
        modifier = modifier
            .clip(ChipShape)
            .background(container)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 6.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun MoveMenu(enabled: Boolean, targets: List<OnboardingColumn>, onMoveTo: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        // No tint on the icon: the button's own colours dim it while it is disabled.
        IconButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
        ) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(Res.string.onboarding_move_to),
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                stringResource(Res.string.onboarding_move_to),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            targets.forEach { target ->
                DropdownMenuItem(
                    text = { Text(target.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        onMoveTo(target.id)
                    },
                )
            }
        }
    }
}

/**
 * A follow-up chip: outlined when off, filled with the OK pill colours and a tick when on. The
 * visible chip is small; its touch area is 40 dp tall. Dimmed while the board is read-only.
 */
@Composable
private fun CheckChip(label: String, on: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ok = pillColors(PillTone.OK)
    val interaction = remember { MutableInteractionSource() }
    val content = if (on) ok.content else scheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .toggleable(
                value = on,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interaction,
                indication = null,
                onValueChange = { onToggle() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .alpha(if (enabled) 1f else DISABLED_CHIP_ALPHA)
                .clip(ChipShape)
                .then(
                    if (on) {
                        Modifier.background(ok.container)
                    } else {
                        Modifier.border(1.dp, scheme.outlineVariant, ChipShape)
                    },
                )
                .indication(interaction, ripple())
                .padding(start = 5.dp, end = 7.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                if (on) Icons.Filled.Check else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
