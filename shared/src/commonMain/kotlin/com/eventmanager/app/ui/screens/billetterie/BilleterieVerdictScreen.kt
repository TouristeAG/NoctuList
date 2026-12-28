package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import com.eventmanager.app.data.models.entryVenueValue
import com.eventmanager.app.data.models.listVenueValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.utils.FutureEntryGroup
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ProfileAvatarTone
import com.eventmanager.app.ui.components.ProfilePhotoHeaderAvatar
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.rememberScannerFriendEntryState
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import com.eventmanager.app.ui.screens.BilleterieScanResult
import com.eventmanager.app.ui.screens.BilleterieScannerScannedOrgLabel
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
    is BilleterieScanResult.NoEntry -> VerdictTone.Refused
    is BilleterieScanResult.ScanError -> VerdictTone.Pending
}

/** Sizes of one layout: phone (the Verdicts board) or wide (the TabletVerdict board). */
private class VerdictSizes(val emblem: Dp, val word: TextUnit, val photo: Dp, val name: TextUnit, val bigTick: Dp)

private val PhoneSizes = VerdictSizes(emblem = 64.dp, word = 36.sp, photo = 132.dp, name = 28.sp, bigTick = 140.dp)
private val WideSizes = VerdictSizes(emblem = 96.dp, word = 52.sp, photo = 104.dp, name = 32.sp, bigTick = 160.dp)

/**
 * The answer of the door after a scan or a name picked in the scanner, drawn as the Verdicts and
 * TabletVerdict boards: green when the person may enter, dark while an action is still needed
 * (single entry, temporary guest), amber when the entry was already used, red when refused.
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
    onSearchName: () -> Unit = onScanNext,
    /** Lets a volunteer already in tonight in again without spending a single entry; null hides it. */
    onLetInAgain: ((com.eventmanager.app.data.models.Volunteer) -> Unit)? = null,
    /** Records one +1 of the allowed +n of the person let in (their row, or the volunteer); null hides it. */
    onPlusOne: ((Guest?, com.eventmanager.app.data.models.Volunteer?) -> Unit)? = null,
) {
    val motionContext = com.eventmanager.app.platform.LocalPlatformContext.current
    val motionSettings = remember(motionContext) { com.eventmanager.app.data.sync.settingsManagerFor(motionContext) }
    com.eventmanager.app.ui.components.admin.ProvideAdminMotion(motionSettings) {
        VerdictScreenBody(
            result, ticketConfirmed, jobTypeConfigs, offsetHours, onConfirmEntry, onValidateTemporaryGuest, onScanNext, onClose,
            modifier, viewModel, liveJobs, onConfirmFriendEntry, autoReturnSeconds, keyboardHint, temporaryValidated, onTemporaryValidated, onSearchName,
            onLetInAgain, onPlusOne,
        )
    }
}

/** [BilleterieVerdictScreen] under the "Animations" setting. */
@Composable
private fun VerdictScreenBody(
    result: BilleterieScanResult,
    ticketConfirmed: Boolean,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    onConfirmEntry: (Job, Int) -> Unit,
    onValidateTemporaryGuest: (Guest) -> Unit,
    onScanNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    viewModel: EventManagerViewModel?,
    liveJobs: List<Job>,
    onConfirmFriendEntry: (Job, Int) -> Unit,
    autoReturnSeconds: Int,
    keyboardHint: String?,
    temporaryValidated: Boolean,
    onTemporaryValidated: () -> Unit,
    onSearchName: () -> Unit,
    onLetInAgain: ((com.eventmanager.app.data.models.Volunteer) -> Unit)?,
    onPlusOne: ((Guest?, com.eventmanager.app.data.models.Volunteer?) -> Unit)?,
) {
    var validatedHere by remember(result) { mutableStateOf(temporaryValidated) }
    var confirmedPeople by remember(result) { mutableIntStateOf(1) }
    // A volunteer already in, let in again without spending a single entry.
    var letInAgain by remember(result) { mutableStateOf(false) }
    val writesPaused = billeterieWritesPaused()
    val tone = if (letInAgain) VerdictTone.Granted else result.verdictTone(ticketConfirmed, validatedHere)
    val shownConfirmed = ticketConfirmed || letInAgain

    val friendJobs = remember(result, liveJobs) {
        if (result is BilleterieScanResult.FreeEntry) liveJobs.filter { it.volunteerId == result.volunteer.id } else emptyList()
    }
    val friendEntry = rememberScannerFriendEntryState(friendJobs, jobTypeConfigs, offsetHours)

    // The +1 of the person let in: their allowed +n first, then (a volunteer) one single entry each.
    val tonightDate = com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday(offsetHours = offsetHours)
    val tonightDay = tonightDate.toString()
    val plusHost: Pair<Guest?, com.eventmanager.app.data.models.Volunteer?>? = when (result) {
        is BilleterieScanResult.FreeEntry -> null to result.volunteer
        is BilleterieScanResult.GuestFound -> result.guest to null
        // A temporary ticket's +n belongs to its own night: none on a ticket of another night.
        is BilleterieScanResult.TemporaryGuestFound ->
            if ((validatedHere || result.alreadyValidated) && result.guest.isTonightTemporary(com.eventmanager.app.ui.utils.GuestListDefaultZoneId, tonightDate)) {
                result.guest to null
            } else {
                null
            }
        else -> null
    }
    // Without the entries record (Sheets) no +1 can be counted: only single entries are offered.
    val recordOn = viewModel?.isEntriesRecordEnabled() == true
    val plusAllowed = when (result) {
        is BilleterieScanResult.FreeEntry -> GuestListOccupancy.friendInvitesFromBenefit(result.benefitStatus.benefits)
        is BilleterieScanResult.GuestFound -> result.guest.invitations.coerceAtLeast(0)
        is BilleterieScanResult.TemporaryGuestFound -> result.guest.invitations.coerceAtLeast(0)
        else -> 0
    }
    val tonightEntries by (viewModel?.entriesTonight?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val plusHostId = plusHost?.let { (g, v) -> com.eventmanager.app.data.entries.entryPersonId(g, v) }.orEmpty()
    val plusOnes = remember(tonightEntries, tonightDay, plusHostId) { plusOnesOf(tonightEntries, plusHostId, tonightDay) }
    val friendGroup = friendEntry.groups.filter { it.jobs.isNotEmpty() }.minByOrNull { it.invites }
    val plusMode = if (plusHost == null) {
        PlusOneMode.None
    } else {
        plusOneModeOf(
            allowed = if (onPlusOne != null && recordOn) plusAllowed else 0,
            entered = plusOnes,
            uniqueLeft = if (friendGroup != null) friendEntry.groups.sumOf { it.totalRemaining } else 0,
        )
    }
    // One +1 at a time: a double tap never lets two in.
    var plusLocked by remember(result) { mutableStateOf(false) }
    LaunchedEffect(plusLocked) {
        if (plusLocked) {
            kotlinx.coroutines.delay(1_000)
            plusLocked = false
        }
    }
    // Each +1 validated replays the check.
    val playKey = remember(result) { Any() }
    val emblemKey = Triple(playKey, tone, friendEntry.validatedCount)

    var touched by remember(result) { mutableStateOf(false) }
    val needsAction = tone == VerdictTone.Pending
    val countdownRuns = autoReturnSeconds > 0 && !needsAction && !touched

    val uniqueGroups = remember(result, jobTypeConfigs, offsetHours) {
        if (result is BilleterieScanResult.TicketsAvailable) {
            val excluded = BenefitCalculator.isVolunteerOrionActive(result.volunteerJobs, jobTypeConfigs, System.currentTimeMillis(), offsetHours)
            groupFutureEntriesByInvites(
                result.volunteerJobs,
                jobTypeConfigs.associateBy { it.name },
                offsetHours = offsetHours,
                meetingNovaBenefitsExcludedForOrion = excluded,
            ).filter { it.totalRemaining > 0 }
        } else {
            emptyList()
        }
    }

    // The green cover of a validation made on this screen (single entry, temporary guest).
    val cover = remember(result) { EntryCoverState() }
    VerdictStage(tone = tone, modifier = modifier) {
      EntryCoverHost(cover, Modifier.fillMaxSize(), onDark = true, discSize = 140.dp) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(result) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press) touched = true
                        }
                    }
                },
        ) {
            val wide = maxWidth >= 840.dp
            val sizes = if (wide) WideSizes else PhoneSizes
            val validatedSingle = result is BilleterieScanResult.TicketsAvailable && ticketConfirmed
            // V3VerdictTemp: the validation sits with the buttons, outside the card.
            val actionBelow = result is BilleterieScanResult.TemporaryGuestFound && !result.alreadyValidated

            val action: @Composable () -> Unit = {
                VerdictAction(
                    result = result,
                    tone = tone,
                    writesPaused = writesPaused,
                    letInAgain = letInAgain,
                    onLetInAgain = if (onLetInAgain != null && result is BilleterieScanResult.TicketsAvailable && result.previousEntryAt != null) {
                        {
                            cover.play(result.volunteer.billeterieName)
                            letInAgain = true
                            onLetInAgain(result.volunteer)
                        }
                    } else {
                        null
                    },
                    uniqueGroups = uniqueGroups,
                    friendValidated = friendEntry.validatedCount,
                    plusMode = plusMode,
                    plusAllowed = if (onPlusOne != null && recordOn) plusAllowed else 0,
                    plusOnes = plusOnes,
                    plusUniqueLeft = friendEntry.groups.sumOf { it.totalRemaining },
                    plusLocked = plusLocked,
                    onPlusOne = {
                        if (!plusLocked) {
                            plusLocked = true
                            when (plusMode) {
                                PlusOneMode.Allowance -> plusHost?.let { (g, v) -> onPlusOne?.invoke(g, v) }
                                PlusOneMode.UniqueEntry -> friendGroup?.let { group ->
                                    onConfirmFriendEntry(group.jobs.first(), group.invites)
                                    friendEntry.validatedCount++
                                }
                                PlusOneMode.None -> Unit
                            }
                        }
                    },
                    onConfirmUnique = { job, invites, people ->
                        confirmedPeople = people
                        (result as? BilleterieScanResult.TicketsAvailable)?.let { cover.play(it.volunteer.billeterieName, people) }
                        onConfirmEntry(job, invites)
                    },
                    onValidateTemporary = { guest ->
                        cover.play(guest.billeterieName)
                        validatedHere = true
                        onTemporaryValidated()
                        onValidateTemporaryGuest(guest)
                    },
                )
            }
            val buttons: @Composable () -> Unit = {
                VerdictButtons(
                    result = result,
                    tone = tone,
                    onScanNext = onScanNext,
                    onSearchName = onSearchName,
                    countdownSeconds = if (countdownRuns) autoReturnSeconds else 0,
                    keyboardHint = keyboardHint,
                    wide = wide,
                )
            }

            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                when {
                    validatedSingle -> ValidatedSingle(
                        result = result as BilleterieScanResult.TicketsAvailable,
                        people = confirmedPeople,
                        leftAfter = uniqueGroups.sumOf { it.totalRemaining } - 1,
                        emblemKey = emblemKey,
                        sizes = sizes,
                        buttons = buttons,
                        wide = wide,
                    )
                    // Wide screens (V3Verdict boards): one centred column, the emblem over the
                    // word, a card with the person and what to know, the actions at the bottom.
                    wide -> Column(
                        Modifier.fillMaxSize().padding(top = 40.dp, bottom = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.width(640.dp).weight(1f).verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                        ) {
                            VerdictHero(result, tone, emblemKey, sizes, shownConfirmed, validatedHere, stacked = true)
                            result.previousEntryAt()?.let { RepeatEntryPill(it, Modifier.adminEntrance(1, key = result)) }
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .adminEntrance(1, key = result)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(Color.Black.copy(alpha = 0.18f))
                                    .padding(28.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                VerdictPersonBlock(result, sizes, wide = true)
                                VerdictFacts(result, tone, bullets = true)
                                if (!actionBelow) action()
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Column(Modifier.width(640.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (actionBelow) action()
                            buttons()
                        }
                    }
                    else -> Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Spacer(Modifier.height(36.dp))
                            VerdictHero(result, tone, emblemKey, sizes, shownConfirmed, validatedHere)
                            result.previousEntryAt()?.let { RepeatEntryPill(it, Modifier.adminEntrance(1, key = result)) }
                            VerdictPersonBlock(result, sizes, wide = false)
                            VerdictFacts(result, tone, bullets = false)
                            action()
                        }
                        Spacer(Modifier.height(14.dp))
                        buttons()
                    }
                }
                // Org of a multi-org scan, top left; close, top right.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    result.scannedFirebaseOrgId()?.let { orgId ->
                        BilleterieScannerScannedOrgLabel(viewModel = viewModel, orgId = orgId)
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.22f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.cancel), tint = Color.White)
                    }
                }
            }
        }
      }
    }
}

/** Tick and the word, side by side; a dark screen still waiting for an action shows only its word. */
@Composable
private fun VerdictHero(
    result: BilleterieScanResult,
    tone: VerdictTone,
    emblemKey: Any,
    sizes: VerdictSizes,
    ticketConfirmed: Boolean,
    validatedHere: Boolean,
    stacked: Boolean = false,
) {
    val word = verdictWord(result, ticketConfirmed, validatedHere)
    if (tone == VerdictTone.Pending && result !is BilleterieScanResult.ScanError && stacked) {
        // V3VerdictTemp: a door over the word, still waiting for the validation.
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.adminEntrance(0, key = result)) {
            Box(Modifier.size(sizes.emblem * 0.8f).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = Color.White, modifier = Modifier.size(sizes.emblem * 0.46f))
            }
            Text(word.replace('\n', ' '), style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.word * 0.83f), color = Color.White, textAlign = TextAlign.Center)
        }
        return
    }
    if (tone == VerdictTone.Pending && result !is BilleterieScanResult.ScanError) {
        Text(
            word.replace('\n', ' '),
            style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.word * 0.83f),
            color = Color.White,
            lineHeight = sizes.word * 0.9f,
            modifier = Modifier.adminEntrance(0, key = result),
            textAlign = if (stacked) TextAlign.Center else null,
        )
        return
    }
    if (stacked) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (result is BilleterieScanResult.ScanError) {
                Box(Modifier.size(sizes.emblem).clip(CircleShape).background(Color(0xFFFFB4AB)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFF5C1A16), modifier = Modifier.size(sizes.emblem * 0.5f))
                }
            } else {
                VerdictEmblem(tone = tone, playKey = emblemKey, size = sizes.emblem)
            }
            Text(
                word.replace('\n', ' '),
                style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.word),
                color = Color.White,
                lineHeight = sizes.word * 1.05f,
                letterSpacing = (-1).sp,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (sizes.emblem > 80.dp) 28.dp else 14.dp),
    ) {
        if (result is BilleterieScanResult.ScanError) {
            Box(Modifier.size(sizes.emblem).clip(CircleShape).background(Color(0xFFFFB4AB)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFF5C1A16), modifier = Modifier.size(sizes.emblem * 0.5f))
            }
        } else {
            VerdictEmblem(tone = tone, playKey = emblemKey, size = sizes.emblem)
        }
        Text(
            word,
            style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.word),
            color = Color.White,
            lineHeight = sizes.word * 1.05f,
            letterSpacing = (-1).sp,
        )
    }
}

@Composable
private fun verdictWord(result: BilleterieScanResult, ticketConfirmed: Boolean, validatedHere: Boolean): String = when (result) {
    is BilleterieScanResult.FreeEntry, is BilleterieScanResult.GuestFound -> stringResource(Res.string.billetterie_word_approved)
    is BilleterieScanResult.TicketsAvailable ->
        stringResource(if (ticketConfirmed) Res.string.billetterie_word_validated else Res.string.billetterie_word_unique)
    is BilleterieScanResult.TemporaryGuestFound -> when {
        result.alreadyValidated -> stringResource(Res.string.billetterie_word_already)
        validatedHere -> stringResource(Res.string.billetterie_word_validated)
        else -> stringResource(Res.string.billetterie_chip_temporary)
    }
    is BilleterieScanResult.NoEntry -> stringResource(Res.string.billetterie_word_refused)
    is BilleterieScanResult.ScanError -> stringResource(Res.string.billetterie_word_error)
}

private class VerdictPerson(
    val name: String,
    val photoUrl: String,
    val photoPath: String,
    val chips: List<String>,
    val firstChipSolid: Boolean,
)

@Composable
private fun verdictPerson(result: BilleterieScanResult): VerdictPerson? = when (result) {
    is BilleterieScanResult.FreeEntry -> VerdictPerson(
        result.volunteer.billeterieName, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
        listOfNotNull(
            billeterieRankName(result.benefitStatus.rank),
            billeterieInviteChip(GuestListOccupancy.friendInvitesFromBenefit(result.benefitStatus.benefits)),
        ),
        firstChipSolid = false,
    )
    is BilleterieScanResult.TicketsAvailable -> {
        val total = remember(result) { result.volunteerJobs.sumOf { (it.benefitFutureEntriesRemaining ?: 0).coerceAtLeast(0) } }
        VerdictPerson(
            result.volunteer.billeterieName, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
            listOfNotNull(billeterieRankName(result.benefitStatus.rank), billeterieUniqueChip(total)),
            firstChipSolid = false,
        )
    }
    is BilleterieScanResult.NoEntry -> VerdictPerson(
        result.volunteer.billeterieName, result.volunteer.profilePhotoUrl, result.volunteer.resolvedProfilePhotoPath(),
        listOfNotNull(billeterieRankName(result.benefitStatus.rank)),
        firstChipSolid = false,
    )
    is BilleterieScanResult.GuestFound -> VerdictPerson(
        result.guest.billeterieName, result.guest.profilePhotoUrl, result.guest.resolvedProfilePhotoPath(),
        listOfNotNull(stringResource(Res.string.billetterie_chip_permanent), billeterieInviteChip(result.guest.invitations)),
        firstChipSolid = true,
    )
    is BilleterieScanResult.TemporaryGuestFound -> VerdictPerson(
        result.guest.billeterieName, result.guest.profilePhotoUrl, result.guest.resolvedProfilePhotoPath(),
        listOfNotNull(result.guest.temporaryArtistName.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.billetterie_list_of, it) }),
        firstChipSolid = false,
    )
    is BilleterieScanResult.ScanError -> null
}

/** Photo, name and chips: centred on a phone, the photo beside the name on wide screens. */
@Composable
private fun VerdictPersonBlock(result: BilleterieScanResult, sizes: VerdictSizes, wide: Boolean) {
    val person = verdictPerson(result) ?: return
    val photoSize = if (result is BilleterieScanResult.TicketsAvailable && !wide) 112.dp else sizes.photo
    val photo: @Composable () -> Unit = {
        Box(
            Modifier
                .size(photoSize + 8.dp)
                .border(4.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            ProfilePhotoHeaderAvatar(
                name = person.name,
                photoUrl = person.photoUrl,
                photoPath = person.photoPath,
                size = photoSize,
                tone = ProfileAvatarTone.OnDark,
                fullQuality = true,
            )
        }
    }
    if (wide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.adminEntrance(1, key = result),
        ) {
            photo()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(person.name, style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.name), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                VerdictChips(person.chips, person.firstChipSolid, centered = false)
            }
        }
    } else {
        Column(
            Modifier.fillMaxWidth().adminEntrance(1, key = result),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            photo()
            Text(
                person.name,
                style = com.eventmanager.app.ui.theme.scaledDisplay(sizes.name),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            VerdictChips(person.chips, person.firstChipSolid, centered = true)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerdictChips(chips: List<String>, firstSolid: Boolean, centered: Boolean) {
    if (chips.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEachIndexed { i, chip ->
            val solid = firstSolid && i == 0
            Box(
                Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (solid) Color.White else Color.White.copy(alpha = 0.2f))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(chip, style = MaterialTheme.typography.labelLarge, color = if (solid) VerdictColors.Granted else Color.White, maxLines = 1)
            }
        }
    }
}

/** A line of the translucent box: plain text, or a label with its value at the right. */
private class BoxLine(val label: String?, val value: String, val strong: Boolean = false, val big: Boolean = false)

/**
 * What the door must know, in the translucent box of the boards (wide screens: a bullet list).
 * Temporary guests get the green "Entrée ce soir" banner and their special accesses instead.
 */
@Composable
private fun VerdictFacts(result: BilleterieScanResult, tone: VerdictTone, bullets: Boolean) {
    val lines: List<BoxLine> = when (result) {
        is BilleterieScanResult.FreeEntry -> buildList {
            billeteriePerkLines(result.benefitStatus.benefits).forEach { add(BoxLine(null, it)) }
        }
        is BilleterieScanResult.GuestFound -> buildList {
            val bar = result.guest.barDiscountPercent.coerceIn(0, 100)
            if (bar > 0) add(BoxLine(stringResource(Res.string.billetterie_fact_discount), "$bar %"))
            add(BoxLine(stringResource(Res.string.billetterie_col_venue), billeterieVenueLabel(result.guest.entryVenueValue())))
        }
        is BilleterieScanResult.NoEntry -> buildList {
            add(BoxLine(null, stringResource(Res.string.billetterie_no_entry_benefit), strong = true))
            val keeps = billeteriePerkLines(result.benefitStatus.benefits)
            if (keeps.isNotEmpty()) add(BoxLine(null, stringResource(Res.string.billetterie_keeps, keeps.joinToString(", "))))
        }
        is BilleterieScanResult.TemporaryGuestFound -> if (result.alreadyValidated) {
            listOfNotNull(
                temporaryEntryValidatedLabel(result.guest)?.let { BoxLine(null, stringResource(Res.string.billetterie_validated_at, it), strong = true, big = true) },
                BoxLine(null, stringResource(Res.string.billetterie_already_used_text)),
            )
        } else {
            emptyList()
        }
        is BilleterieScanResult.ScanError -> listOf(BoxLine(null, result.message, big = true))
        is BilleterieScanResult.TicketsAvailable -> emptyList()
    }
    if (result is BilleterieScanResult.TemporaryGuestFound && !result.alreadyValidated) {
        val guest = result.guest
        TonightBanner(billeterieVenueLabel(guest.listVenueValue()), Modifier.adminEntrance(2, key = result))
        AccessesBox(result.accesses, Modifier.adminEntrance(3, key = result))
        return
    }
    if (lines.isEmpty()) return
    if (bullets && result !is BilleterieScanResult.ScanError) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.adminEntrance(2, key = result)) {
            lines.forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                    Text(
                        listOfNotNull(line.label, line.value).joinToString(" : "),
                        style = if (line.big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        fontWeight = if (line.strong) FontWeight.Bold else FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .adminEntrance(2, key = result)
            .clip(RoundedCornerShape(20.dp))
            .background(if (tone == VerdictTone.Pending) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.2f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lines.forEach { line ->
            if (line.label != null) {
                Row(Modifier.fillMaxWidth()) {
                    Text(line.label, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
                    Text(line.value, style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
            } else {
                Text(
                    line.value,
                    style = if (line.big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    fontWeight = if (line.strong) FontWeight.Bold else FontWeight.Normal,
                    color = Color.White,
                )
            }
        }
    }
}

/** When a person let in again was already in tonight (entries record); null otherwise. */
private fun BilleterieScanResult.previousEntryAt(): Long? = when (this) {
    is BilleterieScanResult.FreeEntry -> previousEntryAt
    is BilleterieScanResult.GuestFound -> previousEntryAt
    is BilleterieScanResult.TicketsAvailable -> previousEntryAt
    else -> null
}

/** "Déjà entré·e à 01:12" under the verdict title: a second pass, still let in. */
@Composable
private fun RepeatEntryPill(at: Long, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.22f))
            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.History, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            stringResource(Res.string.billetterie_already_entered_at, billeterieEntryTime(at)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/** Green banner of a temporary guest whose ticket is for tonight (not yet validated). */
@Composable
private fun TonightBanner(venue: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1E4A31))
            .border(2.dp, Color(0xFF7BD89F), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF7BD89F)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF0B2B18))
        }
        Column {
            Text(stringResource(Res.string.billetterie_entry_tonight), style = MaterialTheme.typography.titleMedium, color = Color(0xFFCDEFD9))
            Text(stringResource(Res.string.billetterie_entry_tonight_venue, venue), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCDEFD9))
        }
    }
}

@Composable
private fun AccessesBox(accesses: List<VenueAccess>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SpecialAccesses(accesses, onDark = true)
    }
}

/** Special accesses inside the venue (stage, backstage, VIP): lilac pills, or "none". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialAccesses(accesses: List<VenueAccess>, onDark: Boolean = true) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    Text(
        stringResource(Res.string.temp_guest_access_person_label),
        style = MaterialTheme.typography.labelLarge,
        color = if (onDark) Color(0xFFCAC4D0) else scheme.onSurfaceVariant,
    )
    if (accesses.isEmpty()) {
        Text(
            stringResource(Res.string.temp_guest_no_access),
            style = MaterialTheme.typography.titleSmall,
            color = if (onDark) Color.White else scheme.onSurface,
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        accesses.forEach { access ->
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (onDark) Color(0xFFD0BCFF) else scheme.primary)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(access.name, style = MaterialTheme.typography.titleMedium, color = if (onDark) Color(0xFF381E72) else scheme.onPrimary)
            }
        }
    }
}

/** The thing to do on this verdict: pick the single entry, validate a temporary guest, or a +1. */
@Composable
private fun VerdictAction(
    result: BilleterieScanResult,
    tone: VerdictTone,
    writesPaused: Boolean,
    letInAgain: Boolean,
    onLetInAgain: (() -> Unit)?,
    uniqueGroups: List<FutureEntryGroup>,
    friendValidated: Int,
    plusMode: PlusOneMode,
    plusAllowed: Int,
    plusOnes: Int,
    plusUniqueLeft: Int,
    plusLocked: Boolean,
    onPlusOne: () -> Unit,
    onConfirmUnique: (Job, Int, Int) -> Unit,
    onValidateTemporary: (Guest) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.adminEntrance(4, key = result)) {
        // Writes paused by the update lock: nothing can be recorded, so nothing is offered as done.
        val blocked = writesPaused && when (result) {
            is BilleterieScanResult.FreeEntry, is BilleterieScanResult.GuestFound, is BilleterieScanResult.TicketsAvailable -> true
            is BilleterieScanResult.TemporaryGuestFound -> !result.alreadyValidated
            else -> false
        }
        if (blocked) {
            BilleterieWritesPausedNote(onDark = true)
            return@Column
        }
        when (result) {
            is BilleterieScanResult.TicketsAvailable -> if (!letInAgain) {
                // Already in tonight: let in again for free; a single entry stays possible for friends.
                if (onLetInAgain != null) {
                    VerdictWideButton(
                        text = stringResource(Res.string.billetterie_let_in_again),
                        background = Color(0xFFD0BCFF),
                        content = Color(0xFF381E72),
                        onClick = onLetInAgain,
                    )
                }
                BilleterieUniqueEntryBox(
                    groups = uniqueGroups,
                    question = stringResource(Res.string.billetterie_unique_how_many, result.volunteer.billeterieName),
                    onConfirm = onConfirmUnique,
                )
            }
            is BilleterieScanResult.TemporaryGuestFound -> if (!result.alreadyValidated) {
                AnimatedVisibility(visible = tone == VerdictTone.Pending) {
                    com.eventmanager.app.ui.components.EntryConfirmControl(
                        onConfirm = { onValidateTemporary(result.guest) },
                        onDark = true,
                        swipeText = stringResource(Res.string.billetterie_swipe_validate),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            else -> Unit
        }
        // The +1 of someone let in: "k / n +1 entré·e·s", then one button. Only a +1 that spends a
        // single entry says so; one from the allowed +n says nothing more.
        if (plusAllowed > 0 && (plusMode != PlusOneMode.None || plusOnes > 0)) {
            Text(
                stringResource(Res.string.billetterie_plus_ones_in, plusOnes.coerceAtMost(plusAllowed), plusAllowed),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (friendValidated > 0) {
            val done = stringResource(Res.string.billeterie_scanner_friend_entry_validated)
            Text(
                if (friendValidated > 1) "$done ×$friendValidated" else done,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (plusMode != PlusOneMode.None && !writesPaused) {
            BilleteriePlusOneButton(
                enabled = !plusLocked,
                uniqueLeft = if (plusMode == PlusOneMode.UniqueEntry) plusUniqueLeft else null,
                onDark = true,
                onClick = onPlusOne,
            )
        }
    }
}

/** Bottom of the verdict: "Scanner suivant" with its draining countdown, and the error's search. */
@Composable
private fun VerdictButtons(
    result: BilleterieScanResult,
    tone: VerdictTone,
    onScanNext: () -> Unit,
    onSearchName: () -> Unit,
    countdownSeconds: Int,
    keyboardHint: String?,
    wide: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (result is BilleterieScanResult.ScanError) {
            VerdictWideButton(
                text = stringResource(Res.string.billetterie_search_the_name),
                background = Color(0xFFD0BCFF),
                content = Color(0xFF381E72),
                onClick = onSearchName,
            )
        }
        // Amber and red end on a solid white button; elsewhere an outlined one.
        val solid = tone == VerdictTone.Used || tone == VerdictTone.Refused
        val waiting = tone == VerdictTone.Pending
        ScanNextButton(
            onScanNext = onScanNext,
            countdownSeconds = countdownSeconds,
            solid = solid,
            solidText = if (tone == VerdictTone.Used) Color(0xFF4D3700) else Color(0xFF7A1B14),
            quiet = waiting,
            height = if (wide) 72.dp else if (waiting) 52.dp else 60.dp,
        )
        if (wide && keyboardHint != null) {
            Text(keyboardHint, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun VerdictWideButton(text: String, background: Color, content: Color, onClick: () -> Unit, border: Color? = null) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .adminPress(interaction, pressedScale = 0.97f, hoverScale = 1.01f)
            .clip(RoundedCornerShape(22.dp))
            .background(background)
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(22.dp)) else Modifier)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = content)
    }
}

/** "Scanner suivant · 4 s": the auto return drains as a light across the button. */
@Composable
private fun ScanNextButton(
    onScanNext: () -> Unit,
    countdownSeconds: Int,
    solid: Boolean,
    solidText: Color,
    quiet: Boolean,
    height: Dp,
) {
    val remaining = remember { Animatable(1f) }
    var secondsLeft by remember { mutableIntStateOf(countdownSeconds) }
    val latestScanNext by rememberUpdatedState(onScanNext)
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
    val shape = RoundedCornerShape(22.dp)
    val textColor = if (solid) solidText else Color.White
    Box(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .height(height)
            .adminPress(interaction, pressedScale = 0.97f, hoverScale = 1.01f)
            .clip(shape)
            .background(if (solid) Color.White else Color.Transparent)
            .then(if (solid) Modifier else Modifier.border(2.dp, Color.White.copy(alpha = if (quiet) 0.3f else 0.55f), shape))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onScanNext),
        contentAlignment = Alignment.Center,
    ) {
        if (countdownSeconds > 0) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(remaining.value)
                    .fillMaxHeight()
                    .background((if (solid) solidText else Color.White).copy(alpha = 0.12f)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!solid) Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = textColor, modifier = Modifier.size(22.dp))
            Text(
                if (countdownSeconds > 0) stringResource(Res.string.billetterie_scan_next_in, secondsLeft.coerceAtLeast(1))
                else stringResource(Res.string.billetterie_scan_next),
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
            )
        }
    }
}

/** Board 4: a single entry was just used. Big centred tick, who came in, what is left. */
@Composable
private fun ValidatedSingle(
    result: BilleterieScanResult.TicketsAvailable,
    people: Int,
    leftAfter: Int,
    emblemKey: Any,
    sizes: VerdictSizes,
    buttons: @Composable () -> Unit,
    wide: Boolean,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = if (wide) 120.dp else 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        VerdictEmblem(tone = VerdictTone.Granted, playKey = emblemKey, size = sizes.bigTick)
        Spacer(Modifier.height(18.dp))
        Text(
            stringResource(Res.string.billetterie_word_validated),
            style = com.eventmanager.app.ui.theme.scaledDisplay(if (wide) 56.sp else 44.sp),
            color = Color.White,
            textAlign = TextAlign.Center,
            letterSpacing = (-1).sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            result.volunteer.billeterieName + if (people > 1) " + ${people - 1}" else "",
            style = if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (people > 1) stringResource(Res.string.billetterie_unique_done, people, leftAfter.coerceAtLeast(0))
            else stringResource(Res.string.billetterie_unique_done_one, leftAfter.coerceAtLeast(0)),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.92f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.widthIn(max = 560.dp)) { buttons() }
    }
}
