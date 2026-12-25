package com.eventmanager.app.ui.components.profile

import com.eventmanager.app.ui.components.admin.AdminDrawMillis
import com.eventmanager.app.ui.components.admin.RollingNumber
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.VolunteerBenefitStatus
import com.eventmanager.app.data.models.affectsAccountLedger
import com.eventmanager.app.data.security.LocalAdminTargetKind
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.portal.GuestListGrant
import com.eventmanager.app.data.models.GuestFormStatus
import com.eventmanager.app.data.models.statusValue
import com.eventmanager.app.portal.GuestListGrants
import com.eventmanager.app.portal.PortalAccountMerger
import com.eventmanager.app.portal.PortalGrantResult
import com.eventmanager.app.portal.PortalHolder
import com.eventmanager.app.portal.SHIFT_GRANT_PREFIX
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.account_add_money
import com.eventmanager.app.resources.account_remove_money
import com.eventmanager.app.resources.active_benefits
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.free_entry
import com.eventmanager.app.resources.guest_list_access_all_venues
import com.eventmanager.app.resources.guest_list_access_via_shift
import com.eventmanager.app.resources.manual_adjustment_default_note
import com.eventmanager.app.resources.portal_access_address_conflict
import com.eventmanager.app.resources.portal_access_create
import com.eventmanager.app.resources.portal_access_reset
import com.eventmanager.app.resources.portal_access_revoke
import com.eventmanager.app.resources.portal_access_revoke_confirm_body
import com.eventmanager.app.resources.portal_access_revoke_confirm_title
import com.eventmanager.app.resources.portal_invites_manage
import com.eventmanager.app.resources.profile_admin
import com.eventmanager.app.resources.profile_admin_body
import com.eventmanager.app.resources.profile_admin_grant
import com.eventmanager.app.resources.profile_admin_revoke
import com.eventmanager.app.resources.profile_balance
import com.eventmanager.app.resources.profile_balance_history
import com.eventmanager.app.resources.profile_can_invite
import com.eventmanager.app.resources.profile_no_guestlist_access
import com.eventmanager.app.resources.profile_invite_people_one
import com.eventmanager.app.resources.profile_invite_people_other
import com.eventmanager.app.resources.profile_access_whole_day
import com.eventmanager.app.resources.profile_access_whole_period
import com.eventmanager.app.resources.profile_access_whole_unlimited
import com.eventmanager.app.resources.profile_card
import com.eventmanager.app.resources.profile_card_add
import com.eventmanager.app.resources.profile_card_change
import com.eventmanager.app.resources.profile_card_hint
import com.eventmanager.app.resources.profile_card_linked
import com.eventmanager.app.resources.profile_card_none_short
import com.eventmanager.app.resources.profile_col_date
import com.eventmanager.app.resources.profile_col_post
import com.eventmanager.app.resources.profile_col_type
import com.eventmanager.app.resources.profile_entries_left
import com.eventmanager.app.resources.profile_entries_solo
import com.eventmanager.app.resources.profile_guestlist
import com.eventmanager.app.resources.profile_guestlist_more
import com.eventmanager.app.resources.profile_guestlist_needs_portal
import com.eventmanager.app.resources.profile_guestlist_none
import com.eventmanager.app.resources.profile_manage
import com.eventmanager.app.resources.profile_meeting
import com.eventmanager.app.resources.profile_no
import com.eventmanager.app.resources.profile_no_benefit
import com.eventmanager.app.resources.profile_no_transfer
import com.eventmanager.app.resources.profile_perk_discount
import com.eventmanager.app.resources.profile_perk_drinks
import com.eventmanager.app.resources.profile_perk_drinks_one
import com.eventmanager.app.resources.profile_perk_special
import com.eventmanager.app.resources.profile_portal
import com.eventmanager.app.resources.profile_portal_active
import com.eventmanager.app.resources.profile_portal_google
import com.eventmanager.app.resources.profile_portal_none
import com.eventmanager.app.resources.profile_portal_not_connected
import com.eventmanager.app.resources.profile_portal_pending
import com.eventmanager.app.resources.profile_portal_resend
import com.eventmanager.app.resources.profile_portal_send_failed
import com.eventmanager.app.resources.profile_portal_sent
import com.eventmanager.app.resources.profile_show_more
import com.eventmanager.app.resources.profile_sum_admin_off
import com.eventmanager.app.resources.profile_sum_admin_on
import com.eventmanager.app.resources.profile_sum_card_off
import com.eventmanager.app.resources.profile_sum_card_on
import com.eventmanager.app.resources.profile_sum_portal_off
import com.eventmanager.app.resources.profile_sum_portal_on
import com.eventmanager.app.resources.profile_sum_portal_pending
import com.eventmanager.app.resources.profile_transfer_sale
import com.eventmanager.app.resources.profile_transfer_shift
import com.eventmanager.app.resources.profile_transfer_shift_reversal
import com.eventmanager.app.resources.profile_transfers
import com.eventmanager.app.resources.profile_whole_guestlist
import com.eventmanager.app.resources.profile_yes
import com.eventmanager.app.resources.remove
import com.eventmanager.app.resources.shift_time_evening_non_profited
import com.eventmanager.app.resources.shift_time_evening_profited
import com.eventmanager.app.resources.venue
import com.eventmanager.app.ui.components.BiometricAdminVerificationDialog
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.GrantLocalAdminDialog
import com.eventmanager.app.ui.components.GuestListGrantsDialog
import com.eventmanager.app.ui.components.ManualAccountAdjustDialog
import com.eventmanager.app.ui.components.PortalAccessActions
import com.eventmanager.app.ui.components.PortalGoogleAccountRow
import com.eventmanager.app.ui.components.PortalGrantResultDialog
import com.eventmanager.app.ui.components.PortalInvitesDialog
import com.eventmanager.app.ui.components.grantDaysText
import com.eventmanager.app.ui.components.portalHolderTexts
import com.eventmanager.app.ui.components.rememberGuestFormsEnabled
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.screens.shifts.ShiftsData
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.nightShort
import com.eventmanager.app.ui.screens.shifts.venueLabel
import com.eventmanager.app.ui.utils.companionsText
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.data.utils.GuestListOccupancy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.round
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Block

// ---------- Money ----------

/** "CHF", "€", "$" or the code, shown after the number. */
internal fun currencySuffix(code: String): String = when (code.uppercase()) {
    "EUR" -> "€"
    "USD" -> "$"
    "" -> "CHF"
    else -> code.uppercase()
}

/** "18.50" with a real minus sign when negative, and a plus when [signed] and positive. */
internal fun moneyNumber(amount: Double, signed: Boolean = false): String {
    val rounded = round(amount * 100.0) / 100.0
    val absolute = abs(rounded)
    val whole = absolute.toLong()
    val cents = round((absolute - whole) * 100.0).toInt().coerceIn(0, 99).toString().padStart(2, '0')
    val sign = when {
        rounded < 0 -> "\u2212"
        signed && rounded > 0 -> "+"
        else -> ""
    }
    return "$sign$whole.$cents"
}

/** "18.50 CHF" in plain text. */
internal fun moneyText(amount: Double, currencyCode: String, signed: Boolean = false): String =
    "${moneyNumber(amount, signed)} ${currencySuffix(currencyCode)}"

/** The amount, then its currency a size smaller and greyed, as on the mockup. */
@Composable
internal fun ProfileMoney(
    amount: Double,
    currencyCode: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    signed: Boolean = false,
) {
    val suffixColor = MaterialTheme.colorScheme.onSurfaceVariant
    val suffixSize = if (style.fontSize.isSp) (style.fontSize.value * 0.55f).coerceAtLeast(11f).sp else 12.sp
    Text(
        buildAnnotatedString {
            append(moneyNumber(amount, signed))
            withStyle(SpanStyle(fontSize = suffixSize, fontWeight = FontWeight.Medium, color = suffixColor)) {
                append(" " + currencySuffix(currencyCode))
            }
        },
        style = style,
        color = color,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier,
    )
}

// ---------- Small pieces ----------

/** A rounded tonal chip, as in "Avantages actifs". */
@Composable
internal fun ProfileChip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(AdminShapes.pill)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** A colored dot and its label, for the access line. */
@Composable
private fun StateDot(text: String, on: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (on) positiveColor() else MaterialTheme.colorScheme.outline),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun stripEmoji(text: String): String = text.trimStart { !it.isLetterOrDigit() && it != '+' }.trim()

// ---------- Aperçu: benefits ----------

/** The perks the volunteer has today, as short chips. */
@Composable
internal fun benefitChips(status: VolunteerBenefitStatus): List<String> {
    val benefit = status.benefits
    val companions = GuestListOccupancy.friendInvitesFromBenefit(benefit)
    return buildList {
        if (benefit.freeEntry) {
            val free = stripEmoji(stringResource(Res.string.free_entry))
            add(if (companions > 0) "$free +$companions" else free)
        } else if (companions > 0) {
            add(companionsText(companions))
        }
        if (benefit.barDiscount > 0) add(stringResource(Res.string.profile_perk_discount, benefit.barDiscount))
        if (benefit.drinkTokens == 1) add(stringResource(Res.string.profile_perk_drinks_one))
        if (benefit.drinkTokens > 1) add(stringResource(Res.string.profile_perk_drinks, benefit.drinkTokens))
        if (benefit.extraordinaryBenefits) add(stringResource(Res.string.profile_perk_special))
    }
}

/**
 * "Avantages actifs" and "Entrées restantes" side by side (stacked on a phone). Each kind of ticket
 * left gets its own line and its own validation: a button on a computer, the swipe on a touch screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileBenefits(
    status: VolunteerBenefitStatus,
    jobs: List<Job>,
    configs: List<JobTypeConfig>,
    offsetHours: Int,
    meetingExcluded: Boolean,
    onConfirmEntry: ((Job, Int) -> Unit)?,
) {
    val chips = benefitChips(status)
    val configsByName = remember(configs) { configs.associateBy { it.name } }
    val version = remember(jobs) { jobs.fold(0L) { acc, j -> acc + j.lastModified + (j.benefitFutureEntriesRemaining ?: 0) } }
    val groups = remember(version, configsByName, offsetHours, meetingExcluded, status.benefits.freeEntry) {
        if (status.benefits.freeEntry) emptyList()
        else groupFutureEntriesByInvites(jobs, configsByName, offsetHours = offsetHours, meetingNovaBenefitsExcludedForOrion = meetingExcluded)
    }

    val perksCard: @Composable (Modifier) -> Unit = { m ->
        ProfileCard(m, title = stringResource(Res.string.active_benefits)) {
            if (chips.isEmpty()) {
                Text(stringResource(Res.string.profile_no_benefit), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { ProfileChip(it) }
                }
            }
        }
    }
    val entriesCard: @Composable (Modifier) -> Unit = { m ->
        ProfileCard(m, title = stringResource(Res.string.profile_entries_left)) {
            groups.forEachIndexed { i, group ->
                if (i > 0) HorizontalDivider(color = adminBorderColor())
                EntryGroupLine(group.totalRemaining, group.invites, onConfirm = onConfirmEntry?.let { confirm ->
                    group.jobs.firstOrNull()?.let { job -> { confirm(job, group.invites) } }
                })
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (groups.isEmpty()) {
            perksCard(Modifier)
        } else if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                perksCard(Modifier.weight(1f).fillMaxHeight())
                entriesCard(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                perksCard(Modifier)
                entriesCard(Modifier)
            }
        }
    }
}

@Composable
private fun EntryGroupLine(remaining: Int, invites: Int, onConfirm: (() -> Unit)?) {
    val motion = adminMotionOn()
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var celebrate by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RollingNumber(remaining, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                if (invites > 0) companionsText(invites) else stringResource(Res.string.profile_entries_solo),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(visible = celebrate, enter = fadeIn(adminTween(200)), exit = fadeOut(adminTween(160))) {
                PoppingCheck(animate = motion, diameter = 36.dp)
            }
        }
        if (onConfirm != null) {
            EntryConfirmControl(
                onConfirm = {
                    if (confirming) return@EntryConfirmControl
                    confirming = true
                    celebrate = true
                    scope.launch {
                        onConfirm()
                        delay(180L)
                        confirming = false
                        delay(1400L)
                        celebrate = false
                    }
                },
                isConfirmed = confirming,
                enabled = !confirming,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ---------- Shifts ----------

/** "Profité", "Pas profité", "Réunion", or null when the type has no such distinction. */
@Composable
internal fun shiftTypeLabel(job: Job, config: JobTypeConfig?, data: ShiftsData): Pair<String, Boolean>? = when {
    config?.novaJobType == NovaJobType.MEETING -> stringResource(Res.string.profile_meeting) to true
    data.profitRelevant(job) -> if (data.isProfited(job)) {
        stringResource(Res.string.shift_time_evening_profited) to true
    } else {
        stringResource(Res.string.shift_time_evening_non_profited) to false
    }
    else -> null
}

private val DateCol = 118.dp
private val VenueCol = 130.dp
private val TypeCol = 108.dp

/** Column titles of the shift table, only on wide screens. */
@Composable
internal fun ShiftTableHeader(trailingSpace: Boolean) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.profile_col_date), style = style, color = color, modifier = Modifier.width(DateCol))
        Text(stringResource(Res.string.profile_col_post), style = style, color = color, modifier = Modifier.weight(1f))
        Text(stringResource(Res.string.venue), style = style, color = color, modifier = Modifier.width(VenueCol))
        Text(stringResource(Res.string.profile_col_type), style = style, color = color, modifier = Modifier.width(TypeCol))
        if (trailingSpace) Spacer(Modifier.width(40.dp))
    }
}

/**
 * One shift: date, post, venue and type on a wide screen; post over date with the type on the right
 * on a phone. [trailing] is the edit button of the Shifts tab.
 */
@Composable
internal fun ShiftTableRow(
    job: Job,
    data: ShiftsData,
    config: JobTypeConfig?,
    wide: Boolean,
    trailing: (@Composable () -> Unit)? = null,
) {
    val date = nightShort(data.nightOf(job), data.today)
    val type = shiftTypeLabel(job, config, data)
    if (wide) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(date, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.width(DateCol))
            Text(job.jobTypeName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(venueLabel(job.venueName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(VenueCol))
            Box(Modifier.width(TypeCol)) { type?.let { (label, on) -> ProfileStatusPill(label, on) } }
            trailing?.let { Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) { it() } }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(job.jobTypeName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$date · ${venueLabel(job.venueName)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            type?.let { (label, on) -> ProfileStatusPill(label, on) }
            trailing?.invoke()
        }
    }
}

@Composable
internal fun ShiftEditButton(open: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            Icons.Default.Edit,
            contentDescription = stringResource(Res.string.edit),
            modifier = Modifier.size(18.dp),
            tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------- Compte ----------

/**
 * The account tab: balance with its two actions, a small chart of the balance over the transfers we
 * have, then the transfers. Adding or removing money keeps the old flow: amount window, then the
 * admin check, then [onAdjust].
 */
@Composable
internal fun ProfileAccountTab(
    balance: Double,
    currencyCode: String,
    transfers: List<AccountTransfer>,
    onAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?,
) {
    val platformContext = LocalPlatformContext.current
    var adjustCredit by remember { mutableStateOf<Boolean?>(null) }
    var pending by remember { mutableStateOf<Pair<Double, String>?>(null) }
    val canAdjust = onAdjust != null && viewModel != null
    val ledger = remember(transfers) { transfers.filter { it.affectsAccountLedger() }.sortedByDescending { it.createdAt } }

    ProfileCard {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 520.dp
            val buttons: @Composable () -> Unit = {
                if (canAdjust) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { adjustCredit = false }) { Text(stringResource(Res.string.account_remove_money)) }
                        Button(onClick = { adjustCredit = true }) { Text(stringResource(Res.string.account_add_money)) }
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BalanceFigure(balance, currencyCode, Modifier.weight(1f))
                    buttons()
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BalanceFigure(balance, currencyCode)
                    buttons()
                }
            }
        }
    }

    if (ledger.isNotEmpty()) {
        ProfileCard(title = stringResource(Res.string.profile_balance_history)) {
            BalanceHistoryChart(balanceHistory(ledger, balance), currencyCode)
        }
    }

    ProfileCard(title = stringResource(Res.string.profile_transfers)) {
        if (ledger.isEmpty()) {
            Text(stringResource(Res.string.profile_no_transfer), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            var all by remember { mutableStateOf(false) }
            val shown = if (all) ledger else ledger.take(8)
            shown.forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(color = adminBorderColor())
                TransferRow(t, currencyCode)
            }
            if (!all && ledger.size > shown.size) {
                TextButton(onClick = { all = true }) { Text(stringResource(Res.string.profile_show_more)) }
            }
        }
    }

    if (canAdjust) {
        adjustCredit?.let { credit ->
            ManualAccountAdjustDialog(
                isCredit = credit,
                balance = balance,
                currencyCode = currencyCode,
                defaultNote = stringResource(Res.string.manual_adjustment_default_note),
                onDismiss = { adjustCredit = null },
                onContinue = { amount, note ->
                    adjustCredit = null
                    pending = amount to note
                },
            )
        }
        pending?.let { (amount, note) ->
            BiometricAdminVerificationDialog(
                platformContext = platformContext,
                viewModel = viewModel!!,
                onVerified = {
                    onAdjust!!(amount, note)
                    pending = null
                },
                onDismiss = { pending = null },
            )
        }
    }
}

@Composable
private fun BalanceFigure(balance: Double, currencyCode: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(stringResource(Res.string.profile_balance), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ProfileMoney(
            balance,
            currencyCode,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp),
            color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val transferDateFormat: DateTimeFormatter
    get() = DateTimeFormatter.ofPattern("d MMM, HH:mm", ShiftsLocale.current)

@Composable
private fun TransferRow(t: AccountTransfer, currencyCode: String) {
    val label = t.description.ifBlank {
        when (t.type) {
            AccountTransferType.SHIFT_CREDIT -> listOf(stringResource(Res.string.profile_transfer_shift), t.jobTypeName).filter { it.isNotBlank() }.joinToString(", ")
            AccountTransferType.SHIFT_REVERSAL -> listOf(stringResource(Res.string.profile_transfer_shift_reversal), t.jobTypeName).filter { it.isNotBlank() }.joinToString(", ")
            AccountTransferType.MANUAL_ADJUSTMENT -> stringResource(Res.string.manual_adjustment_default_note)
            AccountTransferType.POS_SALE -> listOf(stringResource(Res.string.profile_transfer_sale), t.posVenueName).filter { it.isNotBlank() }.joinToString(", ")
        }
    }
    val date = remember(t.createdAt) { transferDateFormat.format(Instant.ofEpochMilli(t.createdAt).atZone(ZoneId.systemDefault())) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 480.dp
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (wide) {
                Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp), maxLines = 1)
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            Text(
                moneyText(t.amount, t.currencyCode.ifBlank { currencyCode }, signed = true),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = if (t.amount < 0) MaterialTheme.colorScheme.error else positiveColor(),
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

/**
 * The balance after each transfer, oldest first, worked back from today's [balance] so the line ends
 * where the account is now. A first point before the oldest transfer shows where it started.
 */
internal fun balanceHistory(newestFirst: List<AccountTransfer>, balance: Double): List<Pair<Long, Double>> {
    if (newestFirst.isEmpty()) return emptyList()
    val points = ArrayList<Pair<Long, Double>>(newestFirst.size + 1)
    var running = balance
    newestFirst.forEach { t ->
        points += t.createdAt to running
        running -= t.amount
    }
    points += (newestFirst.last().createdAt - 1L) to running
    return points.reversed()
}

/**
 * A small line chart in the style of the dashboard graphs: faint guide lines, the line in the primary
 * color over a soft fill, a dot on each change and a dashed zero line when the balance went negative.
 * It draws itself from left to right when page animations are on.
 */
@Composable
internal fun BalanceHistoryChart(points: List<Pair<Long, Double>>, currencyCode: String) {
    if (points.isEmpty()) return
    val motion = adminMotionOn()
    val progress = remember(points) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(points, motion) {
        if (motion) progress.animateTo(1f, tween(AdminDrawMillis, easing = AdminEasing)) else progress.snapTo(1f)
    }
    val scheme = MaterialTheme.colorScheme
    val line = scheme.primary
    val grid = scheme.onSurfaceVariant.copy(alpha = 0.12f)
    val zero = scheme.error.copy(alpha = 0.5f)
    val values = points.map { it.second }
    val maxV = maxOf(values.max(), 0.0)
    val minV = minOf(values.min(), 0.0)
    val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM", ShiftsLocale.current) }
    fun day(millis: Long) = dateFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.weight(1f).height(120.dp)) {
            val padY = 8.dp.toPx()
            val h = size.height - padY * 2
            val w = size.width
            fun y(v: Double) = padY + (h * (1.0 - (v - minV) / span)).toFloat()
            val first = points.first().first
            val last = points.last().first
            val range = (last - first).coerceAtLeast(1L).toDouble()
            fun x(t: Long) = (w * ((t - first) / range)).toFloat()
            val xs = points.map { x(it.first) }

            listOf(1f / 3f, 2f / 3f).forEach { f ->
                drawLine(grid, Offset(0f, padY + h * f), Offset(w, padY + h * f), strokeWidth = 1.dp.toPx())
            }
            if (minV < 0.0) {
                drawLine(zero, Offset(0f, y(0.0)), Offset(w, y(0.0)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }

            // Steps: the balance holds until the next transfer.
            val path = Path().apply {
                moveTo(xs[0], y(points[0].second))
                for (i in 1 until points.size) {
                    lineTo(xs[i], y(points[i - 1].second))
                    lineTo(xs[i], y(points[i].second))
                }
                lineTo(w, y(points.last().second))
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(w, size.height)
                lineTo(xs[0], size.height)
                close()
            }
            // Room for the first and last dots, which sit on the edges.
            val dot = 5.dp.toPx()
            clipRect(left = -dot, right = (w + dot * 2) * progress.value - dot) {
                drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.22f), line.copy(alpha = 0f))))
                drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                points.forEachIndexed { i, p ->
                    if (i == 0) return@forEachIndexed
                    drawCircle(scheme.surface, radius = 4.5.dp.toPx(), center = Offset(xs[i], y(p.second)))
                    drawCircle(line, radius = 3.dp.toPx(), center = Offset(xs[i], y(p.second)))
                }
            }
        }
        Column(Modifier.height(120.dp).padding(vertical = 2.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            Text(moneyText(maxV, currencyCode), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(moneyText(minV, currencyCode), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(day(points.first().first), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(day(points.last().first), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

// ---------- Accès ----------

internal enum class PortalUiState { NONE, PENDING, ACTIVE }

internal val PortalHolder.portalUiState: PortalUiState
    get() = when {
        !portalEnabled -> PortalUiState.NONE
        portalUid.isBlank() -> PortalUiState.PENDING
        else -> PortalUiState.ACTIVE
    }

/** Who can be made admin of the app, when the section applies. */
internal class AdminTarget(val isAdmin: Boolean, val name: String, val kind: LocalAdminTargetKind, val targetId: String)

/** Current guest list grants of a portal holder: manual ones and those that come with shifts. */
@Composable
internal fun rememberGuestListGrants(viewModel: EventManagerViewModel?, holder: PortalHolder?): List<Pair<GuestListGrant, String?>> {
    if (viewModel == null || holder == null) return emptyList()
    val volunteers by viewModel.volunteers.collectAsState()
    val guests by viewModel.guests.collectAsState()
    val jobs by viewModel.jobs.collectAsState()
    return remember(volunteers, guests, jobs, holder) {
        val now = System.currentTimeMillis()
        val manual = GuestListGrants.active(viewModel.guestListGrantsOf(holder), now, viewModel.dateChangeOffsetHours())
            .filterNot { it.id.startsWith(SHIFT_GRANT_PREFIX) }
            .map { it to null }
        manual + viewModel.shiftGuestListGrantsOf(holder).map { (g, type) -> g to type }
    }
}

/** An open portal invite list: the holder may add up to [maxGuests] people for that event. */
internal data class InviteOffer(val eventDateMillis: Long, val maxGuests: Int)

/** Open invite lists of a portal holder, soonest first. None while guest forms are off. */
@Composable
internal fun rememberInviteOffers(viewModel: EventManagerViewModel?, holder: PortalHolder?): List<InviteOffer> {
    if (viewModel == null || holder == null) return emptyList()
    val formsOn = rememberGuestFormsEnabled(viewModel)
    val guests by viewModel.guests.collectAsState()
    val forms by viewModel.guestForms.collectAsState()
    val address = holder.email.trim()
    return remember(formsOn, guests, forms, address) {
        if (!formsOn || address.isEmpty()) return@remember emptyList()
        viewModel.portalInviteLists(address)
            .mapNotNull { list -> list.template?.takeIf { it.statusValue == GuestFormStatus.OPEN }?.let { InviteOffer(list.eventDateMillis, it.maxGuests) } }
            .sortedBy { it.eventDateMillis }
    }
}

private fun shortDay(millis: Long): String =
    DateTimeFormatter.ofPattern("d MMM", ShiftsLocale.current)
        .format(java.time.Instant.ofEpochMilli(millis).atZone(com.eventmanager.app.ui.utils.GuestListDefaultZoneId).toLocalDate())

/** "Peut inviter 3 personnes pour le 2 déc." */
@Composable
private fun inviteText(offer: InviteOffer): String =
    if (offer.maxGuests == 1) stringResource(Res.string.profile_invite_people_one, shortDay(offer.eventDateMillis))
    else stringResource(Res.string.profile_invite_people_other, offer.maxGuests, shortDay(offer.eventDateMillis))

/** "Toute la guestlist du 2 déc.", "du 2 au 9 déc." or "sans fin". */
@Composable
private fun grantText(grant: GuestListGrant): String {
    if (grant.unlimited) return stringResource(Res.string.profile_access_whole_unlimited)
    val last = if (grant.untilDateMillis > grant.eventDateMillis) grant.untilDateMillis else 0L
    val from = shortDay(grant.eventDateMillis)
    return if (last == 0L || shortDay(last) == from) stringResource(Res.string.profile_access_whole_day, from)
    else stringResource(Res.string.profile_access_whole_period, from, shortDay(last))
}

/**
 * What a portal holder can do on the guest list right now, in one line ("+n" when there is more),
 * or null when nothing is active.
 */
@Composable
internal fun guestListAccessText(grants: List<Pair<GuestListGrant, String?>>, invites: List<InviteOffer>): String? {
    // Soonest first; a grant without end comes last.
    val all: List<Any> = (invites.map { it.eventDateMillis to it } + grants.map { (grant, _) -> (if (grant.unlimited) Long.MAX_VALUE else grant.eventDateMillis) to grant })
        .sortedBy { it.first }
        .map { it.second }
    val text = when (val first = all.firstOrNull()) {
        is InviteOffer -> inviteText(first)
        is GuestListGrant -> grantText(first)
        else -> return null
    }
    return if (all.size > 1) "$text +${all.size - 1}" else text
}

/** The one-line access summary of the Aperçu tab. [guestListAccess] null: no active guest list access. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccessSummaryCard(
    hasCard: Boolean,
    portal: PortalHolder?,
    guestListAccess: String?,
    admin: AdminTarget?,
    onManage: () -> Unit,
) {
    ProfileCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StateDot(stringResource(if (hasCard) Res.string.profile_sum_card_on else Res.string.profile_sum_card_off), hasCard)
                portal?.let { holder ->
                    when (holder.portalUiState) {
                        PortalUiState.ACTIVE -> StateDot(stringResource(Res.string.profile_sum_portal_on), true)
                        PortalUiState.PENDING -> StateDot(stringResource(Res.string.profile_sum_portal_pending), false)
                        PortalUiState.NONE -> StateDot(stringResource(Res.string.profile_sum_portal_off), false)
                    }
                    StateDot(guestListAccess ?: stringResource(Res.string.profile_no_guestlist_access), guestListAccess != null)
                }
                admin?.let { StateDot(stringResource(if (it.isAdmin) Res.string.profile_sum_admin_on else Res.string.profile_sum_admin_off), it.isAdmin) }
            }
            TextButton(onClick = onManage) { Text(stringResource(Res.string.profile_manage)) }
        }
    }
}

/** The Accès tab: card, portal, guest list and admin blocks, two per row when there is room. */
@Composable
internal fun ProfileAccessTab(
    nfcUid: String,
    onChangeCard: () -> Unit,
    onRemoveCard: () -> Unit,
    viewModel: EventManagerViewModel?,
    portal: PortalAccessActions?,
    admin: AdminTarget?,
) {
    val grants = rememberGuestListGrants(viewModel, portal?.holder)
    val blocks = buildList<@Composable (Modifier) -> Unit> {
        add { m -> NfcBlock(nfcUid, onChangeCard, onRemoveCard, m) }
        if (viewModel != null && portal != null) {
            add { m -> PortalBlock(viewModel, portal, m) }
            add { m -> GuestListBlock(viewModel, portal.holder, grants, m) }
        }
        if (viewModel != null && admin != null) add { m -> AdminBlock(viewModel, admin, m) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = if (maxWidth >= 640.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            blocks.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { block -> block(Modifier.weight(1f).fillMaxHeight()) }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun AccessBlock(title: String, pill: String, on: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    ProfileCard(modifier, title = title, trailing = { ProfileStatusPill(pill, on) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun BlockText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, mono: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        fontFamily = if (mono) FontFamily.Monospace else null,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockButtons(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun DangerTextButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(text) }
}

@Composable
private fun NfcBlock(uid: String, onChange: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    val linked = uid.isNotBlank()
    AccessBlock(
        stringResource(Res.string.profile_card),
        stringResource(if (linked) Res.string.profile_card_linked else Res.string.profile_card_none_short),
        linked,
        modifier,
    ) {
        if (linked) BlockText(uid, MaterialTheme.colorScheme.onSurface, mono = true)
        else BlockText(stringResource(Res.string.profile_card_hint))
        BlockButtons {
            OutlinedButton(onClick = onChange) {
                Text(stringResource(if (linked) Res.string.profile_card_change else Res.string.profile_card_add))
            }
            if (linked) DangerTextButton(stringResource(Res.string.remove), onClick = onRemove)
        }
    }
}

/**
 * The portal block keeps every action of the old portal card: create the access, send a link,
 * the association Google account, and cut the access, with the same windows behind them.
 */
@Composable
private fun PortalBlock(viewModel: EventManagerViewModel, actions: PortalAccessActions, modifier: Modifier) {
    val holder = actions.holder
    val texts = portalHolderTexts(holder.kind)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var grantResult by remember { mutableStateOf<PortalGrantResult?>(null) }
    var confirmRevoke by remember { mutableStateOf(false) }
    var editGoogle by remember { mutableStateOf(false) }
    var resendOutcome by remember { mutableStateOf<Boolean?>(null) }
    val googleEnabled by viewModel.volunteerPortalGoogleEnabled.collectAsState()
    val conflicts by viewModel.portalAddressConflicts.collectAsState()
    val state = holder.portalUiState
    val motion = adminMotionOn()

    AccessBlock(
        stringResource(Res.string.profile_portal),
        stringResource(
            when (state) {
                PortalUiState.NONE -> Res.string.profile_portal_none
                PortalUiState.PENDING -> Res.string.profile_portal_pending
                PortalUiState.ACTIVE -> Res.string.profile_portal_active
            },
        ),
        state == PortalUiState.ACTIVE,
        modifier,
    ) {
        if (holder.email.isNotBlank()) BlockText(holder.email, MaterialTheme.colorScheme.onSurface)
        if (PortalAccountMerger.addressesOf(holder).any { it in conflicts }) {
            BlockText(stringResource(Res.string.portal_access_address_conflict), MaterialTheme.colorScheme.error)
        }
        when (state) {
            PortalUiState.NONE -> {
                if (holder.email.isBlank()) BlockText(texts.noEmail, MaterialTheme.colorScheme.error)
            }
            PortalUiState.PENDING -> BlockText(stringResource(Res.string.profile_portal_not_connected))
            PortalUiState.ACTIVE -> {
                if (holder.isAdmin) BlockText(texts.adminNote)
                if (googleEnabled && holder.portalGoogleEmail.isNotBlank()) {
                    BlockText(stringResource(Res.string.profile_portal_google, holder.portalGoogleEmail))
                }
            }
        }
        if (state != PortalUiState.NONE && googleEnabled) {
            AnimatedVisibility(
                visible = editGoogle,
                enter = barEnter(motion),
                exit = barExit(motion),
            ) {
                PortalGoogleAccountRow(viewModel, actions, texts)
            }
        }
        resendOutcome?.let {
            BlockText(
                stringResource(if (it) Res.string.profile_portal_sent else Res.string.profile_portal_send_failed),
                if (it) positiveColor() else MaterialTheme.colorScheme.error,
            )
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        BlockButtons {
            when (state) {
                PortalUiState.NONE -> OutlinedButton(
                    onClick = {
                        busy = true
                        scope.launch { grantResult = actions.grant(); busy = false }
                    },
                    enabled = !busy && holder.email.isNotBlank(),
                ) { Text(stringResource(Res.string.portal_access_create)) }
                else -> {
                    if (googleEnabled) {
                        OutlinedButton(onClick = { editGoogle = !editGoogle }, enabled = !busy) { Text(stringResource(Res.string.edit)) }
                    }
                    OutlinedButton(
                        onClick = {
                            busy = true
                            resendOutcome = null
                            scope.launch {
                                resendOutcome = try { actions.sendReset() } finally { busy = false }
                            }
                        },
                        enabled = !busy && holder.email.isNotBlank(),
                    ) {
                        Text(stringResource(if (state == PortalUiState.PENDING) Res.string.profile_portal_resend else Res.string.portal_access_reset))
                    }
                    DangerTextButton(stringResource(Res.string.portal_access_revoke), enabled = !busy) { confirmRevoke = true }
                }
            }
        }
    }

    grantResult?.let { result ->
        PortalGrantResultDialog(
            viewModel = viewModel,
            name = actions.name,
            email = holder.email,
            result = result,
            sendReset = actions.sendReset,
            onDismiss = { grantResult = null },
        )
    }
    if (confirmRevoke) {
        AdminDialog(
            onDismissRequest = { confirmRevoke = false },
            title = stringResource(Res.string.portal_access_revoke_confirm_title),
            icon = Icons.Outlined.Block,
            iconTone = AdminTone.Danger,
            actions = {
                CancelAction(text = stringResource(Res.string.cancel))
                Action(text = stringResource(Res.string.portal_access_revoke), onClick = {
                    close {
                        confirmRevoke = false
                        busy = true
                        scope.launch { actions.revoke(); busy = false }
                    }
                }, kind = AdminButtonKind.Danger)
            },
        ) {
            Text(stringResource(Res.string.portal_access_revoke_confirm_body, actions.name))
        }
    }
}

@Composable
private fun GuestListBlock(viewModel: EventManagerViewModel, holder: PortalHolder, grants: List<Pair<GuestListGrant, String?>>, modifier: Modifier) {
    var manageInvites by remember { mutableStateOf(false) }
    var manageAll by remember { mutableStateOf(false) }
    val ready = holder.portalUiState == PortalUiState.ACTIVE
    val invites = rememberInviteOffers(viewModel, holder)
    val canInvite = ready && (grants.isNotEmpty() || invites.isNotEmpty())
    val formsOn = rememberGuestFormsEnabled(viewModel)

    AccessBlock(
        stringResource(Res.string.profile_guestlist),
        stringResource(if (canInvite) Res.string.profile_can_invite else Res.string.profile_no),
        canInvite,
        modifier,
    ) {
        when {
            !ready -> BlockText(stringResource(Res.string.profile_guestlist_needs_portal))
            grants.isEmpty() && invites.isEmpty() -> BlockText(stringResource(Res.string.profile_guestlist_none))
            else -> {
                invites.take(2).forEach { offer -> BlockText(inviteText(offer), MaterialTheme.colorScheme.onSurface) }
                grants.take((2 - invites.size).coerceAtLeast(0)).forEach { (grant, shiftType) ->
                    val days = grantDaysText(grant)
                    val where = grant.venueName.ifBlank { stringResource(Res.string.guest_list_access_all_venues) }
                    BlockText(
                        if (shiftType != null) stringResource(Res.string.guest_list_access_via_shift, shiftType) + " · " + days
                        else "$days · $where",
                        MaterialTheme.colorScheme.onSurface,
                    )
                }
                val hidden = invites.size + grants.size - 2
                if (hidden > 0) BlockText(stringResource(Res.string.profile_guestlist_more, hidden))
            }
        }
        if (ready) {
            BlockButtons {
                if (formsOn) OutlinedButton(onClick = { manageInvites = true }) { Text(stringResource(Res.string.portal_invites_manage)) }
                OutlinedButton(onClick = { manageAll = true }) { Text(stringResource(Res.string.profile_whole_guestlist)) }
            }
        }
    }

    if (manageAll) GuestListGrantsDialog(viewModel, holder, onDismiss = { manageAll = false })
    if (manageInvites) PortalInvitesDialog(viewModel, holder.email.trim(), holder.portalUid, onDismiss = { manageInvites = false })
}

@Composable
private fun AdminBlock(viewModel: EventManagerViewModel, admin: AdminTarget, modifier: Modifier) {
    var dialog by remember { mutableStateOf(false) }
    AccessBlock(
        stringResource(Res.string.profile_admin),
        stringResource(if (admin.isAdmin) Res.string.profile_yes else Res.string.profile_no),
        admin.isAdmin,
        modifier,
    ) {
        BlockText(stringResource(Res.string.profile_admin_body))
        BlockButtons {
            if (admin.isAdmin) {
                DangerTextButton(stringResource(Res.string.profile_admin_revoke)) { dialog = true }
            } else {
                OutlinedButton(onClick = { dialog = true }) { Text(stringResource(Res.string.profile_admin_grant)) }
            }
        }
    }
    if (dialog) {
        GrantLocalAdminDialog(
            viewModel = viewModel,
            targetName = admin.name,
            kind = admin.kind,
            targetId = admin.targetId,
            makeAdmin = !admin.isAdmin,
            onDismiss = { dialog = false },
        )
    }
}
