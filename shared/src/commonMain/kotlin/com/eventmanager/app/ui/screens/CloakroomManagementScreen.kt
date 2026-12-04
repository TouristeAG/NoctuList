package com.eventmanager.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomCardState
import com.eventmanager.app.data.cloakroom.CloakroomTransitions
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.cloakroomVenueOptions
import com.eventmanager.app.data.cloakroom.forVenue
import com.eventmanager.app.data.cloakroom.state
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.cloakroom_add_numbers
import com.eventmanager.app.resources.cloakroom_assign_chain
import com.eventmanager.app.resources.cloakroom_assign_chain_offer
import com.eventmanager.app.resources.cloakroom_assign_new_card
import com.eventmanager.app.resources.cloakroom_cards_to_redo
import com.eventmanager.app.resources.cloakroom_comment_label
import com.eventmanager.app.resources.cloakroom_delete_number
import com.eventmanager.app.resources.cloakroom_delete_number_confirm
import com.eventmanager.app.resources.cloakroom_from
import com.eventmanager.app.resources.cloakroom_lost_dialog_title
import com.eventmanager.app.resources.cloakroom_lost_on
import com.eventmanager.app.resources.cloakroom_management_title
import com.eventmanager.app.resources.cloakroom_no_numbers
import com.eventmanager.app.resources.cloakroom_no_venue
import com.eventmanager.app.resources.cloakroom_reject_loss
import com.eventmanager.app.resources.cloakroom_replace_card
import com.eventmanager.app.resources.cloakroom_report_lost_confirm
import com.eventmanager.app.resources.cloakroom_state_active
import com.eventmanager.app.resources.cloakroom_state_lost
import com.eventmanager.app.resources.cloakroom_state_no_card
import com.eventmanager.app.resources.cloakroom_to
import com.eventmanager.app.resources.confirm
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.later
import com.eventmanager.app.ui.screens.cloakroom.CloakroomAssignDialog
import com.eventmanager.app.ui.screens.cloakroom.formatCloakroomDayMonth
import com.eventmanager.app.ui.utils.getResponsiveButtonHeight
import com.eventmanager.app.ui.utils.getResponsivePadding
import com.eventmanager.app.ui.utils.getResponsiveSpacing
import com.eventmanager.app.ui.utils.getResponsiveTypography
import com.eventmanager.app.ui.utils.isCompactScreen
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

private data class CloakroomAssignRequest(val targets: List<CloakroomCard>, val chain: Boolean)

/** Admin page of the cloakroom: numbers of each venue of the admin organisation, their cards and the lost cards. */
@Composable
fun CloakroomManagementScreen(viewModel: EventManagerViewModel, onBack: () -> Unit) {
    val allCards by viewModel.cloakroomCards.collectAsState()
    val venues by viewModel.venues.collectAsState()
    val orgId = remember { viewModel.cloakroomAdminOrgId() }
    val orgCards = remember(allCards, orgId) { allCards.filter { it.firebaseOrgId == orgId } }
    val options = remember(venues, orgCards, orgId) { cloakroomVenueOptions(venues, orgCards, setOf(orgId)) }
    var selectedVenueName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = options.firstOrNull { it.venueName == selectedVenueName } ?: options.firstOrNull()
    val venueCards = remember(orgCards, selected) { selected?.let { orgCards.forVenue(it) }.orEmpty() }
    val lostCards = remember(orgCards) {
        orgCards.filter { it.state == CloakroomCardState.LOST }
            .sortedWith(compareBy({ it.venueName.lowercase() }, { it.number }))
    }
    val emptyTargets = venueCards.filter { it.state == CloakroomCardState.EMPTY }
    // Numbers can only be added to a venue that still exists, not to a name only left on cards.
    val selectedIsActiveVenue = selected != null && venues.any {
        it.isActive && it.firebaseOrgId == selected.orgId && it.name.trim() == selected.venueName
    }

    var showAddDialog by remember { mutableStateOf(false) }
    /** Venue and first number of the range just added; the chain offer waits for its EMPTY rows. */
    var chainOfferFrom by remember { mutableStateOf<Pair<CloakroomVenueRef, Int>?>(null) }
    val chainOfferTargets = chainOfferFrom
        ?.takeIf { (venue, _) -> venue == selected }
        ?.let { (_, start) -> emptyTargets.filter { it.number >= start } }
        .orEmpty()
    var assignRequest by remember { mutableStateOf<CloakroomAssignRequest?>(null) }
    var lostTarget by remember { mutableStateOf<CloakroomCard?>(null) }
    var deleteTarget by remember { mutableStateOf<CloakroomCard?>(null) }

    val isCompact = isCompactScreen()
    val responsiveSpacing = getResponsiveSpacing()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(getResponsivePadding()),
    ) {
        val venueFilter: @Composable () -> Unit = {
            if (options.isNotEmpty()) {
                CloakroomVenueFilter(
                    options = options,
                    selected = selected,
                    onSelect = { selectedVenueName = it.venueName },
                )
            }
        }
        if (isCompact) {
            Column(verticalArrangement = Arrangement.spacedBy(responsiveSpacing)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.cloakroom_management_title),
                        style = getResponsiveTypography(),
                        fontWeight = FontWeight.Bold,
                    )
                    CloseButton(onBack)
                }
                venueFilter()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CloseButton(onBack)
                    Text(
                        text = stringResource(Res.string.cloakroom_management_title),
                        style = getResponsiveTypography(),
                        fontWeight = FontWeight.Bold,
                    )
                }
                venueFilter()
            }
        }

        Spacer(Modifier.height(responsiveSpacing))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (lostCards.isNotEmpty()) {
                item(key = "lost") {
                    CloakroomLostBlock(
                        lostCards = lostCards,
                        onAssignNew = { assignRequest = CloakroomAssignRequest(listOf(it), chain = false) },
                        onRejectLoss = { viewModel.cancelCloakroomLoss(it) },
                    )
                }
            }
            item(key = "actions") {
                CloakroomActions(
                    isCompact = isCompact,
                    addEnabled = selectedIsActiveVenue,
                    chainEnabled = emptyTargets.isNotEmpty(),
                    onAdd = { showAddDialog = true },
                    onChain = { assignRequest = CloakroomAssignRequest(emptyTargets, chain = true) },
                )
            }
            when {
                selected == null -> item(key = "empty") { EmptyText(stringResource(Res.string.cloakroom_no_venue)) }
                venueCards.isEmpty() -> item(key = "empty") { EmptyText(stringResource(Res.string.cloakroom_no_numbers)) }
                else -> items(venueCards, key = { it.id }) { card ->
                    CloakroomNumberRow(
                        card = card,
                        onAssign = { assignRequest = CloakroomAssignRequest(listOf(card), chain = false) },
                        onReportLost = { lostTarget = card },
                        onRejectLoss = { viewModel.cancelCloakroomLoss(card) },
                        onDelete = { deleteTarget = card },
                    )
                }
            }
        }
    }

    if (showAddDialog && selected != null && selectedIsActiveVenue) {
        CloakroomAddNumbersDialog(
            onConfirm = { from, to ->
                viewModel.addCloakroomNumbers(selected.venueName, from, to)
                showAddDialog = false
                chainOfferFrom = selected to from
            },
            onDismiss = { showAddDialog = false },
        )
    }

    if (chainOfferTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { chainOfferFrom = null },
            text = { Text(stringResource(Res.string.cloakroom_assign_chain_offer)) },
            confirmButton = {
                Button(onClick = {
                    assignRequest = CloakroomAssignRequest(chainOfferTargets, chain = true)
                    chainOfferFrom = null
                }) { Text(stringResource(Res.string.cloakroom_assign_chain)) }
            },
            dismissButton = {
                TextButton(onClick = { chainOfferFrom = null }) { Text(stringResource(Res.string.later)) }
            },
        )
    }

    assignRequest?.let { request ->
        CloakroomAssignDialog(
            allCards = orgCards,
            targets = request.targets,
            chain = request.chain,
            onAssign = { target, uid, formerOwner -> viewModel.assignCloakroomCard(target, uid, formerOwner) },
            onDismiss = { assignRequest = null },
        )
    }

    lostTarget?.let { card ->
        CloakroomReportLostDialog(
            card = card,
            onConfirm = { comment ->
                viewModel.declareCloakroomCardLost(card, comment)
                lostTarget = null
            },
            onDismiss = { lostTarget = null },
        )
    }

    deleteTarget?.let { card ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            text = { Text(stringResource(Res.string.cloakroom_delete_number_confirm, card.number)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCloakroomNumber(card)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun CloseButton(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
        Icon(
            Icons.Default.Close,
            contentDescription = stringResource(Res.string.close),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun CloakroomVenueFilter(
    options: List<CloakroomVenueRef>,
    selected: CloakroomVenueRef?,
    onSelect: (CloakroomVenueRef) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(
                selected?.venueName.orEmpty(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp),
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.venueName) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun CloakroomLostBlock(
    lostCards: List<CloakroomCard>,
    onAssignNew: (CloakroomCard) -> Unit,
    onRejectLoss: (CloakroomCard) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null)
                Text(
                    stringResource(Res.string.cloakroom_cards_to_redo),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            lostCards.forEach { card ->
                Column {
                    Text(
                        listOf(
                            card.number.toString(),
                            card.venueName,
                            stringResource(Res.string.cloakroom_lost_on, formatCloakroomDayMonth(card.lostAt)),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val comment = card.lostComment.trim()
                    if (comment.isNotEmpty()) {
                        Text(
                            comment,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(onClick = { onAssignNew(card) }) {
                            Text(stringResource(Res.string.cloakroom_assign_new_card))
                        }
                        TextButton(onClick = { onRejectLoss(card) }) {
                            Text(stringResource(Res.string.cloakroom_reject_loss))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloakroomActions(
    isCompact: Boolean,
    addEnabled: Boolean,
    chainEnabled: Boolean,
    onAdd: () -> Unit,
    onChain: () -> Unit,
) {
    val add: @Composable (Modifier) -> Unit = { modifier ->
        Button(onClick = onAdd, enabled = addEnabled, modifier = modifier.height(getResponsiveButtonHeight())) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.cloakroom_add_numbers))
        }
    }
    val chain: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(onClick = onChain, enabled = chainEnabled, modifier = modifier.height(getResponsiveButtonHeight())) {
            Icon(Icons.Default.Nfc, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.cloakroom_assign_chain))
        }
    }
    if (isCompact) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            add(Modifier.fillMaxWidth())
            chain(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            add(Modifier)
            chain(Modifier)
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 24.dp),
    )
}

@Composable
private fun CloakroomNumberRow(
    card: CloakroomCard,
    onAssign: () -> Unit,
    onReportLost: () -> Unit,
    onRejectLoss: () -> Unit,
    onDelete: () -> Unit,
) {
    val state = card.state
    var menuOpen by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                card.number.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.widthIn(min = 56.dp),
            )
            Text(
                card.activeUid.chunked(2).joinToString(" "),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                when (state) {
                    CloakroomCardState.ACTIVE -> stringResource(Res.string.cloakroom_state_active)
                    CloakroomCardState.EMPTY -> stringResource(Res.string.cloakroom_state_no_card)
                    CloakroomCardState.LOST -> stringResource(Res.string.cloakroom_state_lost)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (state == CloakroomCardState.LOST) FontWeight.SemiBold else FontWeight.Normal,
                color = when (state) {
                    CloakroomCardState.ACTIVE -> MaterialTheme.colorScheme.primary
                    CloakroomCardState.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
                    CloakroomCardState.LOST -> MaterialTheme.colorScheme.error
                },
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    fun pick(action: () -> Unit) {
                        menuOpen = false
                        action()
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (state == CloakroomCardState.ACTIVE) Res.string.cloakroom_replace_card
                                    else Res.string.cloakroom_assign_new_card,
                                ),
                            )
                        },
                        onClick = { pick(onAssign) },
                    )
                    if (state == CloakroomCardState.ACTIVE) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.cloakroom_report_lost_confirm)) },
                            onClick = { pick(onReportLost) },
                        )
                    }
                    if (state == CloakroomCardState.LOST) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.cloakroom_reject_loss)) },
                            onClick = { pick(onRejectLoss) },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(Res.string.cloakroom_delete_number), color = MaterialTheme.colorScheme.error)
                        },
                        onClick = { pick(onDelete) },
                    )
                }
            }
        }
    }
}

/** The From and To range when it follows the add rules (1 to MAX_NUMBER, From not above To, at most MAX_BATCH numbers). */
private fun parseCloakroomRange(fromText: String, toText: String): Pair<Int, Int>? {
    val from = fromText.toIntOrNull() ?: return null
    val to = toText.toIntOrNull() ?: return null
    val allowed = 1..CloakroomTransitions.MAX_NUMBER
    if (from !in allowed || to !in allowed || from > to) return null
    if (to - from + 1 > CloakroomTransitions.MAX_BATCH) return null
    return from to to
}

@Composable
private fun CloakroomAddNumbersDialog(onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf("100") }
    val range = parseCloakroomRange(fromText, toText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloakroom_add_numbers)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = fromText,
                    onValueChange = { value -> fromText = value.filter { it in '0'..'9' }.take(4) },
                    label = { Text(stringResource(Res.string.cloakroom_from)) },
                    singleLine = true,
                    isError = range == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = toText,
                    onValueChange = { value -> toText = value.filter { it in '0'..'9' }.take(4) },
                    label = { Text(stringResource(Res.string.cloakroom_to)) },
                    singleLine = true,
                    isError = range == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { range?.let { (from, to) -> onConfirm(from, to) } },
                enabled = range != null,
            ) { Text(stringResource(Res.string.confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

@Composable
private fun CloakroomReportLostDialog(card: CloakroomCard, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.cloakroom_lost_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "${card.number} · ${card.venueName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(Res.string.cloakroom_comment_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(comment.trim()) }) {
                Text(stringResource(Res.string.cloakroom_report_lost_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
