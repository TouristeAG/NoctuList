package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.components.admin.defaultExit
import com.eventmanager.app.ui.components.admin.defaultEnter
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.utils.FutureEntryGroup
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Door scanner, "entry approved" screen: a volunteer who already gets in can spend one of their
 * single-use entries on an extra person. The validation stays collapsed until asked for, so the
 * entry is never burned by reflex.
 */
@Stable
class ScannerFriendEntryState internal constructor() {
    var groups by mutableStateOf<List<FutureEntryGroup>>(emptyList())
        internal set
    var expanded by mutableStateOf(false)
    var validatedCount by mutableIntStateOf(0)
        internal set
    internal var selectedInvites by mutableStateOf<Int?>(null)

    val hasEntries: Boolean get() = groups.isNotEmpty()
    val panelVisible: Boolean get() = expanded && hasEntries
    internal val selectedGroup: FutureEntryGroup?
        get() = groups.firstOrNull { it.invites == selectedInvites } ?: groups.firstOrNull()
}

/** [volunteerJobs] must be the live list so the remaining count follows each validation. */
@Composable
fun rememberScannerFriendEntryState(
    volunteerJobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
): ScannerFriendEntryState {
    val state = remember { ScannerFriendEntryState() }
    val groups = remember(volunteerJobs, jobTypeConfigs, offsetHours) {
        val now = System.currentTimeMillis()
        val meetingExcluded = BenefitCalculator.isVolunteerOrionActive(
            volunteerJobs, jobTypeConfigs, now, offsetHours,
        )
        groupFutureEntriesByInvites(
            volunteerJobs,
            jobTypeConfigs.associateBy { it.name },
            evaluationTime = now,
            offsetHours = offsetHours,
            meetingNovaBenefitsExcludedForOrion = meetingExcluded,
        ).filter { it.totalRemaining > 0 }
    }
    SideEffect { state.groups = groups }
    return state
}

/** Small button that reveals the validation, plus the confirmation line once an entry was used. */
@Composable
fun ScannerFriendEntryToggle(
    state: ScannerFriendEntryState,
    modifier: Modifier = Modifier,
) {
    if (!state.hasEntries && state.validatedCount == 0) return
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.validatedCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
                val validatedText = stringResource(Res.string.billeterie_scanner_friend_entry_validated)
                Text(
                    text = if (state.validatedCount > 1) "$validatedText ×${state.validatedCount}" else validatedText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
        if (state.hasEntries) {
            OutlinedButton(
                onClick = { state.expanded = !state.expanded },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.billeterie_scanner_friend_entry_button))
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (state.expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** The validation itself, styled like the other cards of the verdict screen. */
@Composable
fun ScannerFriendEntryPanel(
    state: ScannerFriendEntryState,
    onConfirmEntry: (Job, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = state.selectedGroup ?: return
    val job = group.jobs.firstOrNull() ?: return
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.15f),
            contentColor = Color.White,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.ConfirmationNumber,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
                Text(
                    text = stringResource(Res.string.billeterie_scanner_friend_entry_button),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
            Text(
                text = if (group.invites > 0) {
                    stringResource(
                        Res.string.billeterie_scanner_friend_entry_description_many,
                        group.invites + 1,
                    )
                } else {
                    stringResource(Res.string.billeterie_scanner_friend_entry_description_one)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
            )
            if (state.groups.size > 1) {
                state.groups.forEach { option ->
                    val selected = option.invites == group.invites
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { state.selectedInvites = option.invites }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = Color.White,
                                unselectedColor = Color.White.copy(alpha = 0.7f),
                            ),
                        )
                        Icon(
                            if (option.invites > 0) Icons.Default.People else Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = Color.White,
                        )
                        Text(
                            text = formatFutureEntryGroupLabel(option),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = Color.White,
                        )
                    }
                }
            } else {
                Text(
                    text = formatFutureEntryGroupLabel(group),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
            EntryConfirmControl(
                onConfirm = {
                    onConfirmEntry(job, group.invites)
                    state.validatedCount++
                    state.expanded = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Narrow screens: the validation opens under the button and is scrolled into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScannerFriendEntryStacked(
    state: ScannerFriendEntryState,
    onConfirmEntry: (Job, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(state.panelVisible) {
        if (state.panelVisible) {
            delay(320)
            bringIntoView.bringIntoView()
        }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScannerFriendEntryToggle(state)
        AnimatedVisibility(visible = state.panelVisible, enter = defaultEnter(adminMotionOn()), exit = defaultExit(adminMotionOn())) {
            ScannerFriendEntryPanel(
                state = state,
                onConfirmEntry = onConfirmEntry,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(bringIntoView),
            )
        }
    }
}
