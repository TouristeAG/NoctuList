package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.PeopleCounterUiHint
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.peopleCounterHintMessage
import com.eventmanager.app.ui.screens.shifts.PillPicker
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The counter as the card shows it, free of the view model. */
internal data class CounterState(
    val venues: List<VenueEntity>,
    val venue: VenueEntity?,
    val priority: Boolean,
    val canEdit: Boolean,
    /** Why the counter cannot be used here, or what just happened; shown under the figure. */
    val note: String? = null,
    val noteIsError: Boolean = false,
)

internal class CounterActions(
    val pickVenue: (Long) -> Unit = {},
    val adjust: (Int) -> Unit = {},
    val reset: () -> Unit = {},
    val setPriority: (Boolean) -> Unit = {},
    val forcePriority: () -> Unit = {},
)

/** Connects the card to the shared people counter, with the same rules as the classic one. */
@Composable
internal fun DashboardCounter(viewModel: EventManagerViewModel, settings: SettingsManager, modifier: Modifier = Modifier) {
    val deviceId = remember(settings) { settings.getOrCreatePersistentDeviceId() }
    val venues by viewModel.venues.collectAsState()
    val selectedId by viewModel.peopleCounterSelectedVenueId.collectAsState()
    val priority by viewModel.peopleCounterPriority.collectAsState()
    val hint by viewModel.peopleCounterUiHint.collectAsState()

    LaunchedEffect(hint) {
        if (hint == null) return@LaunchedEffect
        delay(10_000L)
        viewModel.clearPeopleCounterUiHint()
    }
    LaunchedEffect(venues) { viewModel.reconcilePeopleCounterAfterVenuesChanged() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            viewModel.refreshVenuesForPeopleCounterQuietly()
        }
    }

    val venue = venues.firstOrNull { it.id == selectedId }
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
    CounterCard(
        state = CounterState(
            venues = venues.filter { it.isActive }.sortedBy { it.name },
            venue = venue,
            priority = priority,
            canEdit = venue != null && priority && !elsewhere,
            note = note,
            noteIsError = shownHint != null,
        ),
        actions = CounterActions(
            pickVenue = viewModel::setPeopleCounterSelectedVenueId,
            adjust = { by -> venue?.let { viewModel.adjustPeopleCounterCount(it.id, by) } },
            reset = { venue?.let { viewModel.resetPeopleCounterForVenue(it.id) } },
            setPriority = viewModel::setPeopleCounterPriority,
            forcePriority = viewModel::forceTakePeopleCounterPriority,
        ),
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CounterCard(state: CounterState, actions: CounterActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val count = state.venue?.peopleCounterCount ?: 0
    // Remembers the previous figure so digits roll up when people come in and down when they leave.
    val previous = remember { intArrayOf(count, 1) }
    if (count != previous[0]) {
        previous[1] = if (count > previous[0]) 1 else 0
        previous[0] = count
    }
    DashboardCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CardTitle(stringResource(Res.string.dashboard_counter), Modifier.weight(1f))
            if (state.venues.isNotEmpty()) {
                PillPicker(
                    label = stringResource(Res.string.venue),
                    value = state.venue?.name.orEmpty(),
                    options = state.venues,
                    optionLabel = { it.name },
                    onPick = { actions.pickVenue(it.id) },
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            RollingText(
                count.toString(),
                MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp, lineHeight = 80.sp, fontWeight = FontWeight.Bold),
                color = if (state.canEdit) scheme.onSurface else scheme.onSurfaceVariant,
                up = previous[1] == 1,
            )
        }
        state.note?.let {
            Text(it, Modifier.padding(bottom = 10.dp), color = if (state.noteIsError) scheme.error else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CounterButton(Icons.Default.Remove, stringResource(Res.string.dashboard_counter_remove), scheme.secondaryContainer, scheme.onSecondaryContainer, state.canEdit, Modifier.weight(1f)) { by ->
                // Taking ten away only when there are ten, like the classic counter.
                if (count >= by) actions.adjust(-by)
            }
            CounterButton(Icons.Default.Add, stringResource(Res.string.dashboard_counter_add), scheme.primary, scheme.onPrimary, state.canEdit, Modifier.weight(1f)) { by -> actions.adjust(by) }
        }
        Spacer(Modifier.height(10.dp))
        // Side by side when there is room, otherwise the reset goes below.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PrioritySwitch(state.priority, actions)
                Text(stringResource(Res.string.people_counter_priority), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            HoldToReset(state.canEdit, actions.reset)
        }
    }
}

/** A click counts one, holding counts ten. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterButton(icon: ImageVector, label: String, fill: Color, ink: Color, enabled: Boolean, modifier: Modifier, onCount: (Int) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .springy(interaction)
            .height(68.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(20.dp))
            .background(fill)
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                onLongClick = { onCount(10) },
                onClick = { onCount(1) },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(28.dp), ink) }
}

/** Holding the switch for three seconds takes priority back from another device. */
@Composable
private fun PrioritySwitch(checked: Boolean, actions: CounterActions) {
    val interaction = remember { MutableInteractionSource() }
    val force by rememberUpdatedState(actions.forcePriority)
    LaunchedEffect(interaction) {
        var hold: Job? = null
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> { hold?.cancel(); hold = launch { delay(3_000L); force() } }
                is PressInteraction.Release, is PressInteraction.Cancel -> hold?.cancel()
            }
        }
    }
    Switch(checked = checked, onCheckedChange = actions.setPriority, interactionSource = interaction)
}

/** Resetting needs a short hold, shown filling up, so a stray click never empties the counter. */
@Composable
private fun HoldToReset(enabled: Boolean, onReset: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var holding by remember { mutableStateOf(false) }
    val reset by rememberUpdatedState(onReset)
    // Shows the hold going on, so it stays linear; instant when page animations are off.
    val fill by animateFloatAsState(
        if (holding) 1f else 0f,
        if (adminMotionOn()) tween(if (holding) 600 else 180, easing = LinearEasing) else snap(),
        label = "resetFill",
    )
    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        delay(600L)
        holding = false
        reset()
    }
    Box(
        Modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(50))
            .background(scheme.onSurface.copy(alpha = 0.06f))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = { holding = true; tryAwaitRelease(); holding = false })
            }
            .semantics { if (enabled) onClick { reset(); true } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(scheme.primary.copy(alpha = 0.28f)))
        }
        Text(stringResource(Res.string.dashboard_counter_reset), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
    }
}
