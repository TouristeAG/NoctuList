package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.cloakroom.CloakroomAssignCheck
import com.eventmanager.app.data.cloakroom.CloakroomTransitions
import com.eventmanager.app.data.cloakroom.checkCloakroomAssign
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.nfc.NfcUid
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.playCloakroomScanFeedback
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.cloakroom_error_card_active_elsewhere
import com.eventmanager.app.resources.cloakroom_error_invalid_uid
import com.eventmanager.app.resources.cloakroom_finish
import com.eventmanager.app.resources.cloakroom_previous
import com.eventmanager.app.resources.cloakroom_reuse_former_confirm
import com.eventmanager.app.resources.cloakroom_scan_card_number
import com.eventmanager.app.resources.cloakroom_skip
import com.eventmanager.app.resources.cloakroom_start_number
import com.eventmanager.app.resources.confirm
import com.eventmanager.app.ui.components.DialogFractionSizer
import com.eventmanager.app.ui.components.FractionalDialogProfile
import com.eventmanager.app.ui.components.NfcUidCaptureContent
import com.eventmanager.app.ui.components.phoneFractionDialogProperties
import org.jetbrains.compose.resources.stringResource

private sealed interface AssignError {
    data object InvalidUid : AssignError
    data class ActiveElsewhere(val owner: CloakroomCard) : AssignError
}

private data class PendingReuse(val target: CloakroomCard, val uid: String, val owner: CloakroomCard)

/**
 * Waits for the card of one number ([chain] false, first of [targets]) or of each number of
 * [targets] in turn ([chain] true). [allCards] are the cards checked against: a card already
 * active elsewhere is refused, a former card of another number needs a confirmation.
 */
@Composable
fun CloakroomAssignDialog(
    allCards: List<CloakroomCard>,
    targets: List<CloakroomCard>,
    chain: Boolean,
    onAssign: (target: CloakroomCard, uid: String, formerOwner: CloakroomCard?) -> Unit,
    onDismiss: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }

    // The dialog keeps its own list: the ViewModel writes are asynchronous, so the next number
    // never waits for the cards flow to show the previous assignment.
    val ownTargets = remember { if (chain) targets.sortedBy { it.number } else targets.take(1) }
    /** Numbers assigned during this dialog, by row id, with the UID they received. */
    val assigned = remember { mutableStateMapOf<Long, String>() }
    var index by remember { mutableIntStateOf(0) }
    var startText by remember { mutableStateOf(ownTargets.firstOrNull()?.number?.toString().orEmpty()) }
    var manualUid by remember { mutableStateOf("") }
    var componentStatus by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<AssignError?>(null) }
    var pendingReuse by remember { mutableStateOf<PendingReuse?>(null) }
    /**
     * The last UID accepted in this dialog. A card left on the reader is read again for the next
     * number: scans of this UID are dropped silently until a different UID is read.
     */
    var lastAcceptedUid by remember { mutableStateOf<String?>(null) }

    val target = ownTargets.getOrNull(index)
    if (target == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    // The flow may not show this dialog's own assignments yet: lay them over the cards checked against.
    val checkedCards = remember(allCards, assigned.toMap()) {
        allCards.map { card ->
            assigned[card.id]?.let { uid -> card.copy(activeUid = uid, lostAt = 0L) } ?: card
        }
    }

    fun feedback(accepted: Boolean) {
        if (!chain) return
        playCloakroomScanFeedback(
            context = platformContext,
            accepted = accepted,
            sound = settingsManager.isCloakroomSoundEnabled(),
            vibrate = settingsManager.isCloakroomVibrationEnabled(),
        )
    }

    fun goTo(newIndex: Int, updateStart: Boolean = true) {
        index = newIndex
        if (updateStart) startText = ownTargets[newIndex].number.toString()
        manualUid = ""
        componentStatus = null
        error = null
    }

    fun next() {
        val nextIndex = ownTargets.indices.firstOrNull { it > index && ownTargets[it].id !in assigned }
        if (nextIndex == null) onDismiss() else goTo(nextIndex)
    }

    val previousIndex = ownTargets.indices.lastOrNull { it < index && ownTargets[it].id !in assigned }

    fun done(card: CloakroomCard, uid: String) {
        assigned[card.id] = uid
        lastAcceptedUid = uid
        if (chain) {
            feedback(accepted = true)
            next()
        } else {
            onDismiss()
        }
    }

    /** Checks [uid] (already normalized) against the cards and assigns it, asks, or shows why not. */
    fun tryAssign(uid: String) {
        if (pendingReuse != null) return
        componentStatus = null
        error = null
        val live = checkedCards.firstOrNull { it.id == target.id } ?: target
        when (val check = checkCloakroomAssign(checkedCards, live, uid)) {
            CloakroomAssignCheck.Ok -> {
                onAssign(live, uid, null)
                done(live, uid)
            }
            CloakroomAssignCheck.Unchanged -> done(live, uid)
            is CloakroomAssignCheck.ActiveElsewhere -> {
                error = AssignError.ActiveElsewhere(check.owner)
                feedback(accepted = false)
            }
            is CloakroomAssignCheck.FormerOf -> pendingReuse = PendingReuse(live, uid, check.owner)
        }
    }

    fun submitManual(raw: String) {
        if (pendingReuse != null) return
        val uid = CloakroomTransitions.parseManualUid(raw)
        if (uid == null) {
            error = AssignError.InvalidUid
            feedback(accepted = false)
            return
        }
        tryAssign(uid)
    }

    fun submitScanned(raw: String) {
        if (pendingReuse != null) return
        val uid = NfcUid.normalize(raw)
        if (uid.isEmpty()) return
        val last = lastAcceptedUid
        if (last != null && NfcUid.matches(last, uid)) return
        lastAcceptedUid = null
        tryAssign(uid)
    }

    val errorText = when (val current = error) {
        AssignError.InvalidUid -> stringResource(Res.string.cloakroom_error_invalid_uid)
        is AssignError.ActiveElsewhere -> stringResource(
            Res.string.cloakroom_error_card_active_elsewhere,
            current.owner.number,
            current.owner.venueName,
        )
        null -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = phoneFractionDialogProperties(dismissOnClickOutside = false),
    ) {
        DialogFractionSizer(profile = FractionalDialogProfile.Card) { maxDialogWidth, maxDialogHeight ->
            Card(
                modifier = Modifier
                    .widthIn(max = maxDialogWidth)
                    .heightIn(max = maxDialogHeight)
                    .padding(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.cloakroom_scan_card_number, target.number),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (chain) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { value ->
                                startText = value.filter { it in '0'..'9' }.take(4)
                                val start = startText.toIntOrNull() ?: return@OutlinedTextField
                                ownTargets.indices
                                    .firstOrNull { ownTargets[it].number >= start && ownTargets[it].id !in assigned }
                                    ?.takeIf { it != index }
                                    ?.let { goTo(it, updateStart = false) }
                            },
                            label = { Text(stringResource(Res.string.cloakroom_start_number)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    key(target.id) {
                        NfcUidCaptureContent(
                            platformContext = platformContext,
                            manualUid = manualUid,
                            onManualUidChange = { manualUid = it },
                            onConfirmUid = { submitManual(it) },
                            onCancel = if (chain) null else onDismiss,
                            statusMessage = errorText ?: componentStatus,
                            onStatusMessageChange = { status ->
                                componentStatus = status
                                if (status == null) error = null
                            },
                            onScanned = { submitScanned(it) },
                            preferFullUid = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (chain) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(
                                onClick = { previousIndex?.let { goTo(it) } },
                                enabled = previousIndex != null,
                            ) { Text(stringResource(Res.string.cloakroom_previous)) }
                            TextButton(onClick = { next() }) { Text(stringResource(Res.string.cloakroom_skip)) }
                            OutlinedButton(onClick = onDismiss) { Text(stringResource(Res.string.cloakroom_finish)) }
                        }
                    }
                }
            }
        }
    }

    pendingReuse?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingReuse = null },
            text = { Text(stringResource(Res.string.cloakroom_reuse_former_confirm, pending.owner.number)) },
            confirmButton = {
                Button(onClick = {
                    pendingReuse = null
                    onAssign(pending.target, pending.uid, pending.owner)
                    done(pending.target, pending.uid)
                }) { Text(stringResource(Res.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingReuse = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}
