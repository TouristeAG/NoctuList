package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.ProfileAvatarTone
import com.eventmanager.app.ui.components.ProfilePhotoHeaderAvatar
import com.eventmanager.app.ui.components.ScannerFriendEntryStacked
import com.eventmanager.app.ui.components.VolunteerFutureEntriesSection
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.rememberScannerFriendEntryState
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import com.eventmanager.app.ui.screens.BilleterieScanResult
import com.eventmanager.app.ui.screens.BilleterieScannerScannedOrgLabel
import com.eventmanager.app.ui.screens.buildBilleterieScannerPerkTexts
import com.eventmanager.app.ui.screens.scannedFirebaseOrgId
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The colour a result shows, given what was done on this screen. */
fun BilleterieScanResult.verdictTone(ticketConfirmed: Boolean, temporaryValidatedHere: Boolean): VerdictTone = when (this) {
    is BilleterieScanResult.FreeEntry, is BilleterieScanResult.GuestFound -> VerdictTone.Granted
    is BilleterieScanResult.TicketsAvailable -> if (ticketConfirmed) VerdictTone.Granted else VerdictTone.Pending
    is BilleterieScanResult.TemporaryGuestFound -> when {
        alreadyValidated -> VerdictTone.Used
        temporaryValidatedHere -> VerdictTone.Granted
        else -> VerdictTone.Pending
    }
    is BilleterieScanResult.NoEntry, is BilleterieScanResult.ScanError -> VerdictTone.Refused
}

/**
 * The answer of the door after a scan or a name search, on every device. Green when the person
 * may enter, dark while a swipe is still needed, amber when the entry was already used, red when
 * refused. Wide screens put the details beside the person.
 *
 * [onTemporaryValidated] reports a swipe on a temporary guest so the caller can follow it (the
 * desktop Enter shortcut waits for it).
 */
@Composable
fun BilleterieVerdictScreen(
    result: BilleterieScanResult,
    ticketConfirmed: Boolean,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    onConfirmEntry: (Job, Int) -> Unit,
    onValidateTemporaryGuest: (Guest) -> Unit,
    onScanNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventManagerViewModel? = null,
    liveJobs: List<Job> = emptyList(),
    onConfirmFriendEntry: (Job, Int) -> Unit = { _, _ -> },
    autoReturnSeconds: Int = 0,
    keyboardHint: String? = null,
    temporaryValidated: Boolean = false,
    onTemporaryValidated: () -> Unit = {},
) {
    var validatedHere by remember(result) { mutableStateOf(temporaryValidated) }
    val tone = result.verdictTone(ticketConfirmed, validatedHere)

    val friendJobs = remember(result, liveJobs) {
        if (result is BilleterieScanResult.FreeEntry) liveJobs.filter { it.volunteerId == result.volunteer.id } else emptyList()
    }
    val friendEntry = rememberScannerFriendEntryState(friendJobs, jobTypeConfigs, offsetHours)
    // Each +1 validated replays the celebration.
    val playKey = remember(result) { Any() }
    val emblemKey = Triple(playKey, tone, friendEntry.validatedCount)

    var touched by remember(result) { mutableStateOf(false) }
    val countdownRuns = autoReturnSeconds > 0 && tone != VerdictTone.Pending && !touched && !friendEntry.panelVisible

    VerdictStage(tone = tone, modifier = modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(result) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) touched = true
                        }
                    }
                },
        ) {
            val wide = maxWidth >= 840.dp
            val details: @Composable ColumnScope.() -> Unit = {
                VerdictDetails(
                    result = result,
                    tone = tone,
                    ticketConfirmed = ticketConfirmed,
                    jobTypeConfigs = jobTypeConfigs,
                    offsetHours = offsetHours,
                    onConfirmEntry = onConfirmEntry,
                    onValidateTemporary = { guest ->
                        validatedHere = true
                        onTemporaryValidated()
                        onValidateTemporaryGuest(guest)
                    },
                    friendContent = {
                        if (result is BilleterieScanResult.FreeEntry) {
                            ScannerFriendEntryStacked(
                                state = friendEntry,
                                onConfirmEntry = onConfirmFriendEntry,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                )
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    result.scannedFirebaseOrgId()?.let { orgId ->
                        BilleterieScannerScannedOrgLabel(viewModel = viewModel, orgId = orgId, modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.cancel), tint = Color.White)
                    }
                }
                if (wide) {
                    Row(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 56.dp),
                        horizontalArrangement = Arrangement.spacedBy(56.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f, fill = false).widthIn(max = 560.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            VerdictHead(result, tone, emblemKey, ticketConfirmed, validatedHere, emblemSize = 132.dp, photoSize = 132.dp)
                        }
                        Column(
                            Modifier
                                .width(460.dp)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                            content = details,
                        )
                    }
                } else {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        VerdictHead(result, tone, emblemKey, ticketConfirmed, validatedHere, emblemSize = 104.dp, photoSize = 96.dp)
                        details()
                    }
                }
                ScanNextBar(
                    onScanNext = onScanNext,
                    countdownSeconds = if (countdownRuns) autoReturnSeconds else 0,
                    enabled = tone != VerdictTone.Pending,
                    keyboardHint = keyboardHint,
                    wide = wide,
                )
            }
        }
    }
}

/** Emblem, title and the person: what is read from two metres away. */
@Composable
private fun VerdictHead(
    result: BilleterieScanResult,
    tone: VerdictTone,
    emblemKey: Any,
    ticketConfirmed: Boolean,
    validatedHere: Boolean,
    emblemSize: Dp,
    photoSize: Dp,
) {
    if (tone != VerdictTone.Pending) {
        VerdictEmblem(tone = tone, playKey = emblemKey, size = emblemSize)
    }
    val title = verdictTitle(result, ticketConfirmed, validatedHere)
    val motion = LocalAdminMotion.current
    AnimatedContent(
        targetState = title,
        transitionSpec = { if (motion) fadeIn(tween(260)) togetherWith fadeOut(tween(120)) else fadeIn(tween(0)) togetherWith fadeOut(tween(0)) },
        label = "verdictTitle",
    ) { shown ->
        Text(
            shown,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = VerdictColors.OnVerdict,
            textAlign = TextAlign.Center,
        )
    }
    val person = verdictPerson(result) ?: return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.adminEntrance(1, key = result),
    ) {
        ProfilePhotoHeaderAvatar(
            name = person.name,
            photoUrl = person.photoUrl,
            photoPath = person.photoPath,
            size = if (tone == VerdictTone.Pending) photoSize * 1.25f else photoSize,
            tone = ProfileAvatarTone.OnDark,
            fullQuality = true,
        )
        Text(
            person.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = VerdictColors.OnVerdict,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        VerdictChips(person.chips)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerdictChips(chips: List<String>) {
    if (chips.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEachIndexed { i, chip ->
            val first = i == 0
            Surface(
                shape = RoundedCornerShape(50),
                color = if (first) Color.White else VerdictColors.GlassStrong,
                contentColor = if (first) Color(0xFF1C1B1F) else Color.White,
            ) {
                Text(
                    chip,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

private class VerdictPerson(val name: String, val photoUrl: String, val photoPath: String, val chips: List<String>)

@Composable
private fun verdictPerson(result: BilleterieScanResult): VerdictPerson? {
    val volunteerLabel = stringResource(Res.string.volunteer)
    return when (result) {
        is BilleterieScanResult.FreeEntry -> VerdictPerson(
            result.volunteer.name, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
            listOfNotNull(listOfNotNull(volunteerLabel, rankName(result.benefitStatus.rank)).joinToString(" · ")),
        )
        is BilleterieScanResult.TicketsAvailable -> VerdictPerson(
            result.volunteer.name, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
            listOfNotNull(listOfNotNull(volunteerLabel, rankName(result.benefitStatus.rank)).joinToString(" · ")),
        )
        is BilleterieScanResult.NoEntry -> VerdictPerson(
            result.volunteer.name, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
            listOfNotNull(listOfNotNull(volunteerLabel, rankName(result.benefitStatus.rank)).joinToString(" · ")),
        )
        is BilleterieScanResult.GuestFound -> VerdictPerson(
            result.guest.name, result.guest.profilePhotoUrl, result.guest.resolvedProfilePhotoPath(),
            listOfNotNull(
                stringResource(Res.string.permanent_guest_label),
                if (result.guest.invitations > 0) stringResource(Res.string.billeterie_scanner_with_invites, result.guest.invitations) else null,
            ),
        )
        is BilleterieScanResult.TemporaryGuestFound -> VerdictPerson(
            result.guest.name, result.guest.profilePhotoUrl, result.guest.resolvedProfilePhotoPath(),
            listOfNotNull(
                stringResource(Res.string.billetterie_chip_temporary),
                result.guest.temporaryArtistName.takeIf { it.isNotBlank() },
            ),
        )
        is BilleterieScanResult.ScanError -> null
    }
}

@Composable
private fun verdictTitle(result: BilleterieScanResult, ticketConfirmed: Boolean, validatedHere: Boolean): String = when (result) {
    is BilleterieScanResult.FreeEntry -> stringResource(Res.string.billeterie_scanner_entry_approved)
    is BilleterieScanResult.GuestFound -> stringResource(Res.string.billeterie_scanner_entry_approved)
    is BilleterieScanResult.TicketsAvailable ->
        stringResource(if (ticketConfirmed) Res.string.billeterie_scanner_entry_validated else Res.string.billeterie_scanner_validate_ticket)
    is BilleterieScanResult.TemporaryGuestFound -> when {
        result.alreadyValidated -> stringResource(Res.string.billetterie_already_entered)
        validatedHere -> stringResource(Res.string.billeterie_scanner_entry_validated)
        else -> stringResource(Res.string.billetterie_entry_tonight)
    }
    is BilleterieScanResult.NoEntry -> stringResource(Res.string.billeterie_scanner_no_entry)
    is BilleterieScanResult.ScanError -> stringResource(Res.string.billeterie_scanner_error)
}

@Composable
private fun rankName(rank: VolunteerRank?): String? = when (rank) {
    VolunteerRank.NOVA -> RankNames.display(rank, "Nova")
    VolunteerRank.ETOILE -> "Étoile"
    VolunteerRank.GALAXIE -> RankNames.display(rank, "Galaxie")
    VolunteerRank.ORION -> RankNames.display(rank, "Orion")
    VolunteerRank.VETERAN -> RankNames.display(rank, "Vétéran")
    VolunteerRank.SPECIAL -> RankNames.display(rank, "Special")
    null -> null
}?.takeIf { it.isNotBlank() }

/** Everything below the person: perks, venue and special accesses, the action to do. */
@Composable
private fun ColumnScope.VerdictDetails(
    result: BilleterieScanResult,
    tone: VerdictTone,
    ticketConfirmed: Boolean,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    onConfirmEntry: (Job, Int) -> Unit,
    onValidateTemporary: (Guest) -> Unit,
    friendContent: @Composable () -> Unit,
) {
    var index = 2
    when (result) {
        is BilleterieScanResult.FreeEntry -> {
            val perks = result.perkTexts.ifEmpty { buildBilleterieScannerPerkTexts(result.benefitStatus.benefits, excludeFreeEntry = true) }
            if (perks.isNotEmpty()) VerdictCard(Modifier.adminEntrance(index++, key = result)) { PerkList(stringResource(Res.string.benefit_details), perks, muted = false) }
            Box(Modifier.adminEntrance(index++, key = result)) { friendContent() }
        }
        is BilleterieScanResult.NoEntry -> {
            Text(
                stringResource(Res.string.billeterie_scanner_no_benefits),
                style = MaterialTheme.typography.titleMedium,
                color = VerdictColors.OnVerdictMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            val perks = result.perkTexts.ifEmpty { buildBilleterieScannerPerkTexts(result.benefitStatus.benefits, excludeFreeEntry = false) }
            if (perks.isNotEmpty()) VerdictCard(Modifier.adminEntrance(index++, key = result)) { PerkList(stringResource(Res.string.benefit_details), perks, muted = true) }
        }
        is BilleterieScanResult.GuestFound -> {
            val venue = result.guest.venueName
            if (venue.isNotBlank()) VerdictCard(Modifier.adminEntrance(index++, key = result)) { FactLine(Icons.Default.MeetingRoom, stringResource(Res.string.temp_guest_venue_label), venue) }
        }
        is BilleterieScanResult.TemporaryGuestFound -> {
            val guest = result.guest
            val venue = guest.temporaryVenueName.ifBlank { guest.venueName }
            if (venue.isNotBlank()) {
                VerdictCard(Modifier.adminEntrance(index++, key = result)) { FactLine(Icons.Default.MeetingRoom, stringResource(Res.string.temp_guest_venue_label), venue) }
            }
            VerdictCard(Modifier.adminEntrance(index++, key = result)) { SpecialAccesses(result.accesses) }
            val bar = guest.barDiscountPercent.coerceIn(0, 100)
            if (bar > 0) VerdictCard(Modifier.adminEntrance(index++, key = result)) { FactLine(Icons.Default.LocalBar, null, stringResource(Res.string.bar_discount, bar)) }
            if (result.alreadyValidated) {
                Text(
                    temporaryEntryValidatedLabel(guest)?.let { stringResource(Res.string.temp_guest_scan_already_used, it) }
                        ?: stringResource(Res.string.temp_guest_entry_validated_short),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = VerdictColors.OnVerdict,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                AnimatedVisibility(visible = tone == VerdictTone.Pending, modifier = Modifier.adminEntrance(index++, key = result)) {
                    EntryConfirmControl(onConfirm = { onValidateTemporary(guest) }, onDark = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        is BilleterieScanResult.TicketsAvailable -> {
            if (!ticketConfirmed) {
                val meetingExcluded = remember(result.volunteerJobs, jobTypeConfigs, offsetHours) {
                    BenefitCalculator.isVolunteerOrionActive(result.volunteerJobs, jobTypeConfigs, System.currentTimeMillis(), offsetHours)
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().adminEntrance(index++, key = result),
                ) {
                    Box(Modifier.padding(12.dp)) {
                        VolunteerFutureEntriesSection(
                            volunteerJobs = result.volunteerJobs,
                            jobTypeConfigs = jobTypeConfigs,
                            onConfirmEntry = onConfirmEntry,
                            hasActiveFreeEntryBenefit = false,
                            meetingNovaBenefitsExcludedForOrion = meetingExcluded,
                            hideSecondaryGroupSummary = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        is BilleterieScanResult.ScanError -> {
            Text(
                result.message,
                style = MaterialTheme.typography.titleMedium,
                color = VerdictColors.OnVerdictMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun VerdictCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(VerdictColors.Glass)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun PerkList(title: String, perks: List<String>, muted: Boolean) {
    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = VerdictColors.OnVerdictMuted)
    perks.forEach { perk ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                if (muted) Icons.Default.Info else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (muted) VerdictColors.OnVerdictMuted else VerdictColors.Mint,
                modifier = Modifier.size(20.dp),
            )
            Text(perk, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = VerdictColors.OnVerdict)
        }
    }
}

@Composable
private fun FactLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String?, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = VerdictColors.OnVerdictMuted, modifier = Modifier.size(22.dp))
        if (label != null) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = VerdictColors.OnVerdictMuted, modifier = Modifier.weight(1f))
        }
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = VerdictColors.OnVerdict,
            modifier = if (label == null) Modifier.weight(1f) else Modifier,
            textAlign = if (label == null) TextAlign.Start else TextAlign.End,
        )
    }
}

/** Special accesses inside the venue (stage, backstage, VIP): big lilac pills, or "none". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialAccesses(accesses: List<VenueAccess>, onDark: Boolean = true) {
    val muted = if (onDark) VerdictColors.OnVerdictMuted else MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(Res.string.temp_guest_access_person_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = muted)
    if (accesses.isEmpty()) {
        Text(
            stringResource(Res.string.temp_guest_no_access),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (onDark) VerdictColors.OnVerdict else MaterialTheme.colorScheme.onSurface,
        )
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accesses.forEach { access ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (onDark) Color(0xFFD0BCFF) else MaterialTheme.colorScheme.primary,
                    contentColor = if (onDark) Color(0xFF381E72) else MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        access.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * "Scanner suivant", with the auto return drawn as a light that drains across the button. Any
 * touch on the verdict stops the countdown.
 */
@Composable
private fun ScanNextBar(
    onScanNext: () -> Unit,
    countdownSeconds: Int,
    enabled: Boolean,
    keyboardHint: String?,
    wide: Boolean,
) {
    val remaining = remember { Animatable(1f) }
    var secondsLeft by remember { mutableStateOf(countdownSeconds) }
    val latestScanNext by androidx.compose.runtime.rememberUpdatedState(onScanNext)
    LaunchedEffect(countdownSeconds) {
        remaining.snapTo(1f)
        if (countdownSeconds <= 0) return@LaunchedEffect
        secondsLeft = countdownSeconds
        val ticker = launch {
            while (secondsLeft > 1) {
                kotlinx.coroutines.delay(1000)
                secondsLeft--
            }
        }
        remaining.animateTo(0f, tween(countdownSeconds * 1000, easing = LinearEasing))
        ticker.cancel()
        latestScanNext()
    }
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = if (wide) 56.dp else 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp, if (wide) Alignment.End else Alignment.CenterHorizontally),
    ) {
        if (wide && keyboardHint != null) {
            Text(keyboardHint, style = MaterialTheme.typography.bodyLarge, color = VerdictColors.OnVerdictMuted, modifier = Modifier.weight(1f))
        }
        Box(
            Modifier
                .then(if (wide) Modifier.widthIn(min = 300.dp) else Modifier.fillMaxWidth())
                .heightIn(min = 60.dp)
                .adminPress(interaction, pressedScale = 0.97f, hoverScale = 1.02f)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = if (enabled) 0.20f else 0.08f))
                .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onScanNext),
            contentAlignment = Alignment.Center,
        ) {
            if (countdownSeconds > 0) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(remaining.value)
                        .height(60.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 24.dp)) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
                Text(
                    if (countdownSeconds > 0) stringResource(Res.string.billetterie_scan_next_in, secondsLeft.coerceAtLeast(1))
                    else stringResource(Res.string.billeterie_scanner_scan_next),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
                )
            }
        }
    }
}
