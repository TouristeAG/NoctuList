package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.eventmanager.app.resources.onboarding_archive
import com.eventmanager.app.resources.onboarding_delete
import com.eventmanager.app.resources.onboarding_move_to
import com.eventmanager.app.resources.onboarding_no_name
import com.eventmanager.app.resources.onboarding_select
import com.eventmanager.app.resources.settings_more_options_cd
import com.eventmanager.app.ui.components.admin.AdminRowPressScale
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import org.jetbrains.compose.resources.stringResource

private val CardShape = RoundedCornerShape(12.dp)
private val ChipShape = RoundedCornerShape(8.dp)

/** Read-only chips stay legible but stop looking like controls. */
private const val DISABLED_CHIP_ALPHA = 0.55f

/**
 * One person on the board: initials, name, a dot while unseen, then one chip per follow-up check.
 * A click on the card calls [onOpen]; a click on a chip toggles that check only. The menu selects the
 * card, moves it to one of [moveTargets], archives or deletes it. [enabled] false keeps the card
 * readable and opens it, but disables the chips and the menu. [dragModifier] goes between the card's
 * click handler and its content, so a press taken by a chip or the menu never reaches it.
 *
 * While the board is [selecting], the menu gives way to a round mark, filled when [selected], and the
 * chips and the account label stop acting: a click anywhere on the card is the board's to take.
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
    selecting: Boolean = false,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    onArchive: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val shown = name.ifBlank { stringResource(Res.string.onboarding_no_name) }
    val unseen = !person.seen
    val outline by animateColorAsState(if (selecting && selected) scheme.primary else Color.Transparent, com.eventmanager.app.ui.components.admin.adminTween(180))
    val press = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // The admin pages' row press: the card gives a little under the finger.
            .adminPress(press, AdminRowPressScale)
            .then(if (dark) Modifier else Modifier.shadow(1.dp, CardShape))
            .clip(CardShape)
            .background(if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest)
            .then(if (dark) Modifier.border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), CardShape) else Modifier)
            // The selected outline, drawn over the content so it never moves it.
            .drawWithContent {
                drawContent()
                if (outline.alpha > 0f) {
                    val width = 2.dp.toPx()
                    drawRoundRect(
                        color = outline,
                        topLeft = Offset(width / 2, width / 2),
                        size = Size(size.width - width, size.height - width),
                        cornerRadius = CornerRadius(12.dp.toPx() - width / 2),
                        style = Stroke(width = width),
                    )
                }
            }
            .clickable(interactionSource = press, indication = ripple(), onClick = onOpen)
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
            if (selecting) {
                SelectMark(selected)
            } else {
                CardMenu(
                    enabled = enabled,
                    targets = moveTargets,
                    onSelect = onSelect,
                    onMoveTo = onMoveTo,
                    onArchive = onArchive,
                    onDelete = onDelete,
                )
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
                        enabled = enabled && !selecting,
                        dimmed = !enabled,
                        onToggle = { onToggleCheck(check.id, !on) },
                    )
                }
            }
        }
        if (account != AccountDisplay.NONE) {
            AccountLabel(
                account,
                Modifier.padding(top = if (checks.isEmpty()) 0.dp else 4.dp, bottom = 8.dp),
                onClick = onReviewAccount.takeIf { account == AccountDisplay.TO_REVIEW && !selecting },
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

/** The round mark that replaces the menu while the board selects: an empty ring, or filled with a tick. */
@Composable
private fun SelectMark(selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) scheme.primary else Color.Transparent, com.eventmanager.app.ui.components.admin.adminTween(180))
    val ring by animateColorAsState(if (selected) scheme.primary else scheme.outline, com.eventmanager.app.ui.components.admin.adminTween(180))
    val tick by animateFloatAsState(if (selected) 1f else 0f, com.eventmanager.app.ui.components.admin.adminSpring(stiffness = 500f))
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(fill)
                .border(2.dp, ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (tick > 0f) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(14.dp).scale(tick).alpha(tick),
                )
            }
        }
    }
}

/**
 * The card's ⋮: « Sélectionner », the columns it can move to, then « Archiver » and « Supprimer ».
 * Archive and delete do what the fiche's buttons do; the screen asks before a delete.
 */
@Composable
private fun CardMenu(
    enabled: Boolean,
    targets: List<OnboardingColumn>,
    onSelect: () -> Unit,
    onMoveTo: (String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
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
                contentDescription = stringResource(Res.string.settings_more_options_cd),
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val scheme = MaterialTheme.colorScheme
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_select)) },
                leadingIcon = { Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp)) },
                onClick = {
                    open = false
                    onSelect()
                },
            )
            if (targets.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = scheme.outlineVariant)
                Text(
                    stringResource(Res.string.onboarding_move_to),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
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
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = scheme.outlineVariant)
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_archive)) },
                leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(20.dp)) },
                onClick = {
                    open = false
                    onArchive()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_delete), color = scheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = scheme.error, modifier = Modifier.size(20.dp)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/**
 * A follow-up chip: outlined when off, filled with the OK pill colours and a tick when on. The
 * visible chip is small; its touch area is 40 dp tall. [dimmed] while the board is read-only; not
 * [enabled] without being dimmed while the board selects, where a click goes to the card.
 */
@Composable
private fun CheckChip(label: String, on: Boolean, enabled: Boolean, dimmed: Boolean, onToggle: () -> Unit) {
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
                .adminPress(interaction)
                .alpha(if (dimmed) DISABLED_CHIP_ALPHA else 1f)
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
