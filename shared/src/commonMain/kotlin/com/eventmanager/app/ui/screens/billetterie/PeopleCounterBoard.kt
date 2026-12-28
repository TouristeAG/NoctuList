package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.vibrateShort
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.PeopleCounterUiHint
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.peopleCounterHintMessage
import com.eventmanager.app.ui.platform.LocalPageWarmup
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The counter as the board shows it, free of the view model. */
internal data class CounterBoardState(
    val venues: List<VenueEntity>,
    val venue: VenueEntity?,
    val priority: Boolean,
    val canEdit: Boolean,
    /** Why the counter cannot be used here, or what just happened; shown under the buttons. */
    val note: String? = null,
    val noteIsError: Boolean = false,
)

internal class CounterBoardActions(
    val pickVenue: (Long) -> Unit = {},
    val adjust: (Int) -> Unit = {},
    val reset: () -> Unit = {},
    val setPriority: (Boolean) -> Unit = {},
    val forcePriority: () -> Unit = {},
)

/**
 * The one people counter, used by the Billetterie homes and the admin Dashboard. One device writes
 * per venue (holding Priorité 3 s takes it over), a long press moves by 10, holding the reset bar
 * empties it.
 *
 * [framed] false leaves out the card and its padding, for a page that draws its own card.
 */
@Composable
fun BilleterieCounterCard(viewModel: EventManagerViewModel, size: HomeSize, modifier: Modifier = Modifier, fill: Boolean = false, framed: Boolean = true) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val deviceId = remember(settings) { settings.getOrCreatePersistentDeviceId() }
    val venues by viewModel.venues.collectAsState()
    val selectedVenueId by viewModel.peopleCounterSelectedVenueId.collectAsState()
    val priority by viewModel.peopleCounterPriority.collectAsState()
    val hint by viewModel.peopleCounterUiHint.collectAsState()
    val warmup = LocalPageWarmup.current

    LaunchedEffect(venues) { if (!warmup) viewModel.reconcilePeopleCounterAfterVenuesChanged() }
    LaunchedEffect(Unit) {
        if (warmup) return@LaunchedEffect
        while (true) {
            delay(15_000L)
            viewModel.refreshVenuesForPeopleCounterQuietly()
        }
    }
    LaunchedEffect(hint) {
        if (hint == null || warmup) return@LaunchedEffect
        delay(10_000L)
        viewModel.clearPeopleCounterUiHint()
    }

    val venue = remember(venues, selectedVenueId) { venues.find { it.id == selectedVenueId } }
    val writer = venue?.peopleCounterWriterDeviceId?.trim().orEmpty()
    val elsewhere = writer.isNotEmpty() && writer != deviceId
    val email = venue?.peopleCounterWriterAccountEmail?.trim().orEmpty()
    val shownHint = hint?.takeUnless {
        elsewhere && (it == PeopleCounterUiHint.AnotherDeviceBlocked || it == PeopleCounterUiHint.PriorityLost)
    }
    val note = when {
        shownHint != null -> peopleCounterHintMessage(shownHint)
        elsewhere -> listOfNotNull(
            stringResource(Res.string.people_counter_no_priority_readonly),
            email.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.people_counter_priority_firebase_account, it) },
        ).joinToString("\n")
        venues.none { it.isActive } -> stringResource(Res.string.people_counter_no_venues)
        else -> null
    }
    CounterBoard(
        state = CounterBoardState(
            venues = remember(venues) { venues.filter { it.isActive }.sortedBy { it.name } },
            venue = venue,
            priority = priority,
            canEdit = venue != null && priority && !elsewhere,
            note = note,
            noteIsError = shownHint != null,
        ),
        actions = CounterBoardActions(
            pickVenue = viewModel::setPeopleCounterSelectedVenueId,
            adjust = { by -> venue?.let { viewModel.adjustPeopleCounterCount(it.id, by) } },
            reset = { venue?.let { vibrateShort(platformContext); viewModel.resetPeopleCounterForVenue(it.id) } },
            setPriority = viewModel::setPeopleCounterPriority,
            forcePriority = viewModel::forceTakePeopleCounterPriority,
        ),
        size = size,
        modifier = modifier,
        fill = fill,
        framed = framed,
    )
}

/**
 * Tablet and desktop: title, venue and Priorité on top, the count, − and +, the long press tip
 * under them, then the hold-to-reset bar as wide as the buttons. The phone keeps its one-line form.
 */
@Composable
internal fun CounterBoard(
    state: CounterBoardState,
    actions: CounterBoardActions,
    size: HomeSize,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    framed: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val count = state.venue?.peopleCounterCount ?: 0
    val canEdit = state.canEdit
    val minus: (Int) -> Unit = { by -> if (canEdit && count >= by) actions.adjust(-by) }
    val plus: (Int) -> Unit = { by -> if (canEdit) actions.adjust(by) }
    val number: @Composable (TextUnit) -> Unit = { fs ->
        RollingNumber(
            count,
            style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = fs, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = if (canEdit) scheme.onSurface else scheme.onSurfaceVariant,
            modifier = Modifier.popOn(count),
        )
    }
    val note: @Composable () -> Unit = {
        state.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (state.noteIsError) scheme.error else scheme.onSurfaceVariant) }
    }
    val frame: @Composable (RoundedCornerShape, Dp, Dp, Dp, @Composable ColumnScope.() -> Unit) -> Unit = { shape, h, v, gap, content ->
        Column(
            if (framed) modifier.homeCard(shape).padding(horizontal = h, vertical = v) else modifier,
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }

    when (size) {
        HomeSize.Phone -> frame(RoundedCornerShape(20.dp), 16.dp, 14.dp, 8.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.billetterie_counter_short, state.venue?.name.orEmpty()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).clickable(enabled = state.venues.size > 1) {
                        val i = state.venues.indexOfFirst { it.id == state.venue?.id }
                        state.venues.getOrNull((i + 1) % state.venues.size)?.let { actions.pickVenue(it.id) }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PriorityToggle(state.priority, actions)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CounterButton("−", primary = false, enabled = canEdit, width = 64.dp, height = 64.dp, onTap = { minus(1) }, onHold = { minus(10) })
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { number(56.sp) }
                CounterButton("+", primary = true, enabled = canEdit, width = 64.dp, height = 64.dp, onTap = { plus(1) }, onHold = { plus(10) })
            }
            note()
        }
        HomeSize.Tablet, HomeSize.Desktop -> frame(RoundedCornerShape(24.dp), 24.dp, 22.dp, 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.billetterie_counter), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                VenuePicker(state, actions)
                PriorityToggle(state.priority, actions)
            }
            Column(
                (if (fill) Modifier.weight(1f) else Modifier.padding(vertical = 14.dp)).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                number(if (size == HomeSize.Desktop) 96.sp else 88.sp)
                Text(stringResource(Res.string.billetterie_people_in_room), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CounterButton("−", primary = false, enabled = canEdit, width = null, height = 76.dp, onTap = { minus(1) }, onHold = { minus(10) }, modifier = Modifier.weight(1f))
                    CounterButton("+", primary = true, enabled = canEdit, width = null, height = 76.dp, onTap = { plus(1) }, onHold = { plus(10) }, modifier = Modifier.weight(2f))
                }
                Text(
                    stringResource(Res.string.billetterie_long_press_ten),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            HoldToReset(canEdit, actions.reset)
            note()
        }
    }
}

@Composable
private fun VenuePicker(state: CounterBoardState, actions: CounterBoardActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .height(36.dp)
                .widthIn(max = 180.dp)
                .clip(RoundedCornerShape(50))
                .background(adminFieldColor())
                .border(1.dp, adminBorderColor(), RoundedCornerShape(50))
                .clickable(enabled = state.venues.size > 1) { open = true }
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.venue?.name ?: stringResource(Res.string.people_counter_no_venues),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (state.venues.size > 1) Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.venues.forEach { v ->
                DropdownMenuItem(text = { Text(v.name) }, onClick = { actions.pickVenue(v.id); open = false })
            }
        }
    }
}

/** "Priorité" and its switch. Holding the switch (or the word) for three seconds takes priority back from another device. */
@Composable
private fun PriorityToggle(checked: Boolean, actions: CounterBoardActions) {
    val scheme = MaterialTheme.colorScheme
    val switchInteraction = remember { MutableInteractionSource() }
    val labelInteraction = remember { MutableInteractionSource() }
    val force by rememberUpdatedState(actions.forcePriority)
    listOf(switchInteraction, labelInteraction).forEach { source ->
        LaunchedEffect(source) {
            var hold: Job? = null
            source.interactions.collect {
                when (it) {
                    is PressInteraction.Press -> { hold?.cancel(); hold = launch { delay(3_000L); force() } }
                    is PressInteraction.Release, is PressInteraction.Cancel -> hold?.cancel()
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.people_counter_priority),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.clickable(interactionSource = labelInteraction, indication = null) { actions.setPriority(!checked) },
        )
        Switch(
            checked = checked,
            onCheckedChange = actions.setPriority,
            colors = SwitchDefaults.colors(checkedTrackColor = scheme.primary),
            interactionSource = switchInteraction,
            modifier = Modifier.height(24.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    width: Dp?,
    height: Dp,
    onTap: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(if (height > 70.dp) 24.dp else 20.dp)
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .height(height)
            .adminPress(interaction, pressedScale = 0.92f, hoverScale = 1.04f)
            .clip(shape)
            .background(if (primary) scheme.primary.copy(alpha = if (enabled) 1f else 0.4f) else adminFieldColor())
            .then(if (primary) Modifier else Modifier.border(1.dp, adminBorderColor(), shape))
            .combinedClickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onTap, onLongClick = onHold),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = com.eventmanager.app.ui.theme.scaledDisplay(if (height > 70.dp) 40.sp else 32.sp),
            fontWeight = FontWeight.Medium,
            color = (if (primary) scheme.onPrimary else scheme.onSurface).copy(alpha = if (enabled) 1f else 0.45f),
            textAlign = TextAlign.Center,
        )
    }
}

/** As wide as − and +. Resetting needs a short hold, shown filling up, so a stray tap never empties the counter. */
@Composable
private fun HoldToReset(enabled: Boolean, onReset: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var holding by remember { mutableStateOf(false) }
    val reset by rememberUpdatedState(onReset)
    val holdMs = 800
    // Shows the hold going on, so it stays linear; instant when animations are off.
    val fill by animateFloatAsState(
        if (holding) 1f else 0f,
        if (adminMotionOn()) tween(if (holding) holdMs else 180, easing = LinearEasing) else snap(),
        label = "resetFill",
    )
    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        delay(holdMs.toLong())
        holding = false
        reset()
    }
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(shape)
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), shape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = { holding = true; tryAwaitRelease(); holding = false })
            }
            .semantics { if (enabled) onClick { reset(); true } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(scheme.primary.copy(alpha = 0.3f)))
        }
        Text(
            stringResource(Res.string.dashboard_counter_reset),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
        )
    }
}
