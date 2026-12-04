package com.eventmanager.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomCardState
import com.eventmanager.app.data.cloakroom.CloakroomTransitions
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.cloakroomVenueOptions
import com.eventmanager.app.data.cloakroom.formerCards
import com.eventmanager.app.data.cloakroom.forVenue
import com.eventmanager.app.data.cloakroom.state
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.cloakroom_add_numbers
import com.eventmanager.app.resources.cloakroom_assign_chain
import com.eventmanager.app.resources.cloakroom_assign_chain_offer
import com.eventmanager.app.resources.cloakroom_assign_new_card
import com.eventmanager.app.resources.cloakroom_card_uid_label
import com.eventmanager.app.resources.cloakroom_cards_to_redo
import com.eventmanager.app.resources.cloakroom_comment_label
import com.eventmanager.app.resources.cloakroom_delete_number
import com.eventmanager.app.resources.cloakroom_delete_number_confirm
import com.eventmanager.app.resources.cloakroom_filter_all
import com.eventmanager.app.resources.cloakroom_filter_lost
import com.eventmanager.app.resources.cloakroom_filter_with_card
import com.eventmanager.app.resources.cloakroom_former_cards_count
import com.eventmanager.app.resources.cloakroom_from
import com.eventmanager.app.resources.cloakroom_lost_dialog_title
import com.eventmanager.app.resources.cloakroom_lost_on
import com.eventmanager.app.resources.cloakroom_management_title
import com.eventmanager.app.resources.cloakroom_no_numbers
import com.eventmanager.app.resources.cloakroom_no_venue
import com.eventmanager.app.resources.cloakroom_number_title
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
import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import com.eventmanager.app.ui.screens.cloakroom.CloakroomDialogShell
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

    var stateFilterName by rememberSaveable { mutableStateOf<String?>(null) }
    val stateFilter = stateFilterName?.let { name -> CloakroomCardState.entries.firstOrNull { it.name == name } }
    var showAddDialog by remember { mutableStateOf(false) }
    /** Venue and first number of the range just added; the chain offer waits for its EMPTY rows. */
    var chainOfferFrom by remember { mutableStateOf<Pair<CloakroomVenueRef, Int>?>(null) }
    val chainOfferTargets = chainOfferFrom
        ?.takeIf { (venue, _) -> venue == selected }
        ?.let { (_, start) -> emptyTargets.filter { it.number >= start } }
        .orEmpty()
    var assignRequest by remember { mutableStateOf<CloakroomAssignRequest?>(null) }
    /** Row id of the number whose details are open; read back from the flow so it stays current. */
    var detailId by remember { mutableStateOf<Long?>(null) }
    val detailCard = detailId?.let { id -> orgCards.firstOrNull { it.id == id } }
    var lostTarget by remember { mutableStateOf<CloakroomCard?>(null) }
    var deleteTarget by remember { mutableStateOf<CloakroomCard?>(null) }

    CloakroomManagementContent(
        options = options,
        selected = selected,
        venueCards = venueCards,
        lostCards = lostCards,
        stateFilter = stateFilter,
        addEnabled = selectedIsActiveVenue,
        onSelectVenue = { selectedVenueName = it.venueName },
        onStateFilter = { stateFilterName = it?.name },
        onAdd = { showAddDialog = true },
        onChain = { assignRequest = CloakroomAssignRequest(emptyTargets, chain = true) },
        onOpenNumber = { detailId = it.id },
        onAssignNew = { assignRequest = CloakroomAssignRequest(listOf(it), chain = false) },
        onRejectLoss = { viewModel.cancelCloakroomLoss(it) },
        onBack = onBack,
    )

    detailCard?.let { card ->
        CloakroomNumberDialog(
            card = card,
            onAssign = {
                detailId = null
                assignRequest = CloakroomAssignRequest(listOf(card), chain = false)
            },
            onReportLost = {
                detailId = null
                lostTarget = card
            },
            onRejectLoss = {
                viewModel.cancelCloakroomLoss(card)
                detailId = null
            },
            onDelete = {
                detailId = null
                deleteTarget = card
            },
            onDismiss = { detailId = null },
        )
    }

    if (showAddDialog && selected != null && selectedIsActiveVenue) {
        CloakroomAddNumbersDialog(
            venueName = selected.venueName,
            onConfirm = { from, to ->
                viewModel.addCloakroomNumbers(selected.venueName, from, to)
                showAddDialog = false
                chainOfferFrom = selected to from
            },
            onDismiss = { showAddDialog = false },
        )
    }

    if (chainOfferTargets.isNotEmpty()) {
        CloakroomConfirmDialog(
            title = stringResource(Res.string.cloakroom_assign_chain),
            message = stringResource(Res.string.cloakroom_assign_chain_offer),
            confirmLabel = stringResource(Res.string.confirm),
            confirmIcon = Icons.Default.Nfc,
            dismissLabel = stringResource(Res.string.later),
            onConfirm = {
                assignRequest = CloakroomAssignRequest(chainOfferTargets, chain = true)
                chainOfferFrom = null
            },
            onDismiss = { chainOfferFrom = null },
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
        CloakroomConfirmDialog(
            title = stringResource(Res.string.cloakroom_delete_number),
            message = stringResource(Res.string.cloakroom_delete_number_confirm, card.number),
            confirmLabel = stringResource(Res.string.delete),
            confirmIcon = Icons.Default.Delete,
            destructive = true,
            onConfirm = {
                viewModel.deleteCloakroomNumber(card)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** The page without its dialogs: every number of the venue is one tile, opened with a tap. */
@Composable
internal fun CloakroomManagementContent(
    options: List<CloakroomVenueRef>,
    selected: CloakroomVenueRef?,
    venueCards: List<CloakroomCard>,
    lostCards: List<CloakroomCard>,
    stateFilter: CloakroomCardState?,
    addEnabled: Boolean,
    onSelectVenue: (CloakroomVenueRef) -> Unit,
    onStateFilter: (CloakroomCardState?) -> Unit,
    onAdd: () -> Unit,
    onChain: () -> Unit,
    onOpenNumber: (CloakroomCard) -> Unit,
    onAssignNew: (CloakroomCard) -> Unit,
    onRejectLoss: (CloakroomCard) -> Unit,
    onBack: () -> Unit,
) {
    val isCompact = isCompactScreen()
    val responsiveSpacing = getResponsiveSpacing()
    val shownCards = if (stateFilter == null) venueCards else venueCards.filter { it.state == stateFilter }
    val chainEnabled = venueCards.any { it.state == CloakroomCardState.EMPTY }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(getResponsivePadding()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isCompact) Arrangement.SpaceBetween else Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val title: @Composable () -> Unit = {
                Text(
                    text = stringResource(Res.string.cloakroom_management_title),
                    style = getResponsiveTypography(),
                    fontWeight = FontWeight.Bold,
                )
            }
            val close: @Composable () -> Unit = {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(Res.string.close),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (isCompact) {
                title()
                close()
            } else {
                close()
                title()
            }
        }

        Spacer(Modifier.height(responsiveSpacing))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (isCompact) 68.dp else 84.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            // Lost cards of every venue come first: they are what the admin has to act on.
            if (lostCards.isNotEmpty()) {
                fullWidth("lost") {
                    CloakroomLostBlock(
                        lostCards = lostCards,
                        isCompact = isCompact,
                        onAssignNew = onAssignNew,
                        onRejectLoss = onRejectLoss,
                    )
                }
            }
            if (options.isNotEmpty()) {
                fullWidth("venues") {
                    CloakroomVenueChips(options = options, selected = selected, onSelect = onSelectVenue)
                }
            }
            fullWidth("actions") {
                CloakroomActions(
                    isCompact = isCompact,
                    addEnabled = addEnabled,
                    chainEnabled = chainEnabled,
                    onAdd = onAdd,
                    onChain = onChain,
                )
            }
            when {
                selected == null -> fullWidth("empty") { EmptyText(stringResource(Res.string.cloakroom_no_venue)) }
                venueCards.isEmpty() -> fullWidth("empty") { EmptyText(stringResource(Res.string.cloakroom_no_numbers)) }
                else -> {
                    fullWidth("states") {
                        CloakroomStateChips(cards = venueCards, selected = stateFilter, onSelect = onStateFilter)
                    }
                    items(shownCards, key = { it.id }) { card ->
                        CloakroomNumberTile(card = card, onClick = { onOpenNumber(card) })
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun CloakroomVenueChips(
    options: List<CloakroomVenueRef>,
    selected: CloakroomVenueRef?,
    onSelect: (CloakroomVenueRef) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(option) },
                label = { Text(option.venueName, maxLines = 1) },
                leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun CloakroomStateChips(
    cards: List<CloakroomCard>,
    selected: CloakroomCardState?,
    onSelect: (CloakroomCardState?) -> Unit,
) {
    val counts = cards.groupingBy { it.state }.eachCount()
    val entries = listOf(
        null to stringResource(Res.string.cloakroom_filter_all),
        CloakroomCardState.ACTIVE to stringResource(Res.string.cloakroom_filter_with_card),
        CloakroomCardState.EMPTY to stringResource(Res.string.cloakroom_state_no_card),
        CloakroomCardState.LOST to stringResource(Res.string.cloakroom_filter_lost),
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.forEach { (state, label) ->
            val count = if (state == null) cards.size else counts[state] ?: 0
            FilterChip(
                selected = selected == state,
                onClick = { onSelect(state) },
                label = { Text("$label · $count", maxLines = 1) },
            )
        }
    }
}

@Composable
private fun CloakroomLostBlock(
    lostCards: List<CloakroomCard>,
    isCompact: Boolean,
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
                CloakroomLostRow(
                    card = card,
                    isCompact = isCompact,
                    onAssignNew = { onAssignNew(card) },
                    onRejectLoss = { onRejectLoss(card) },
                )
            }
        }
    }
}

/** One lost card. On a phone the actions sit under the text, on a wide screen at the end of the row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloakroomLostRow(card: CloakroomCard, isCompact: Boolean, onAssignNew: () -> Unit, onRejectLoss: () -> Unit) {
    val info: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ) {
                Text(
                    card.number.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${card.venueName} · ${stringResource(Res.string.cloakroom_lost_on, formatCloakroomDayMonth(card.lostAt))}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val comment = card.lostComment.trim()
                if (comment.isNotEmpty()) {
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    val actions: @Composable () -> Unit = {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilledTonalButton(onClick = onAssignNew) {
                Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.cloakroom_assign_new_card))
            }
            TextButton(onClick = onRejectLoss) {
                Text(stringResource(Res.string.cloakroom_reject_loss))
            }
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        if (isCompact) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                info(Modifier.fillMaxWidth())
                actions()
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                info(Modifier.weight(1f))
                actions()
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
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    )
}

private fun cloakroomStateIcon(state: CloakroomCardState): ImageVector = when (state) {
    CloakroomCardState.ACTIVE -> Icons.Default.Nfc
    CloakroomCardState.EMPTY -> Icons.Default.AddCard
    CloakroomCardState.LOST -> Icons.Default.Warning
}

@Composable
private fun cloakroomStateLabel(state: CloakroomCardState): String = stringResource(
    when (state) {
        CloakroomCardState.ACTIVE -> Res.string.cloakroom_state_active
        CloakroomCardState.EMPTY -> Res.string.cloakroom_state_no_card
        CloakroomCardState.LOST -> Res.string.cloakroom_state_lost
    },
)

/**
 * One number. A number with its card is a plain tile; only the exceptions are marked: outlined
 * and dimmed while it waits for a card, red with a warning when its card is lost.
 */
@Composable
private fun CloakroomNumberTile(card: CloakroomCard, onClick: () -> Unit) {
    val state = card.state
    val colorScheme = MaterialTheme.colorScheme
    val container = when (state) {
        CloakroomCardState.ACTIVE -> colorScheme.surfaceContainerHigh
        CloakroomCardState.EMPTY -> colorScheme.surface
        CloakroomCardState.LOST -> colorScheme.errorContainer
    }
    val content = when (state) {
        CloakroomCardState.ACTIVE -> colorScheme.onSurface
        CloakroomCardState.EMPTY -> colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        CloakroomCardState.LOST -> colorScheme.onErrorContainer
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        border = if (state == CloakroomCardState.EMPTY) BorderStroke(1.dp, colorScheme.outlineVariant) else null,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Text(
                card.number.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            if (state != CloakroomCardState.ACTIVE) {
                Icon(
                    cloakroomStateIcon(state),
                    contentDescription = cloakroomStateLabel(state),
                    tint = if (state == CloakroomCardState.LOST) colorScheme.error else colorScheme.outline,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(13.dp),
                )
            }
        }
    }
}

/** Everything about one number, and what can be done with it. */
@Composable
internal fun CloakroomNumberDialog(
    card: CloakroomCard,
    onAssign: () -> Unit,
    onReportLost: () -> Unit,
    onRejectLoss: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_number_title, card.number),
        subtitle = card.venueName,
        onDismiss = onDismiss,
        desktopMaxWidth = 420.dp,
    ) {
        CloakroomNumberDetails(
            card = card,
            onAssign = onAssign,
            onReportLost = onReportLost,
            onRejectLoss = onRejectLoss,
            onDelete = onDelete,
        )
    }
}

@Composable
internal fun CloakroomNumberDetails(
    card: CloakroomCard,
    onAssign: () -> Unit,
    onReportLost: () -> Unit,
    onRejectLoss: () -> Unit,
    onDelete: () -> Unit,
) {
    val state = card.state
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AssistChip(
            onClick = {},
            label = { Text(cloakroomStateLabel(state), style = MaterialTheme.typography.labelLarge) },
            leadingIcon = {
                Icon(
                    if (state == CloakroomCardState.ACTIVE) Icons.Default.CheckCircle else cloakroomStateIcon(state),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (state == CloakroomCardState.LOST) colorScheme.error else colorScheme.primary,
                )
            },
        )
        if (state == CloakroomCardState.LOST) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(Res.string.cloakroom_lost_on, formatCloakroomDayMonth(card.lostAt)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val comment = card.lostComment.trim()
                if (comment.isNotEmpty()) {
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (card.activeUid.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        stringResource(Res.string.cloakroom_card_uid_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        card.activeUid.chunked(2).joinToString(" "),
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
        val formerCount = card.formerCards.size
        if (formerCount > 0) {
            Text(
                stringResource(Res.string.cloakroom_former_cards_count, formerCount),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onAssign, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(
                    if (state == CloakroomCardState.ACTIVE) Res.string.cloakroom_replace_card
                    else Res.string.cloakroom_assign_new_card,
                ),
            )
        }
        if (state == CloakroomCardState.ACTIVE) {
            OutlinedButton(onClick = onReportLost, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.cloakroom_report_lost_confirm))
            }
        }
        if (state == CloakroomCardState.LOST) {
            OutlinedButton(onClick = onRejectLoss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.cloakroom_reject_loss))
            }
        }
        TextButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.error),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.cloakroom_delete_number))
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
private fun CloakroomAddNumbersDialog(venueName: String, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf("100") }
    val range = parseCloakroomRange(fromText, toText)
    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_add_numbers),
        subtitle = venueName,
        onDismiss = onDismiss,
        confirmLabel = stringResource(Res.string.confirm),
        confirmIcon = Icons.Default.Add,
        confirmEnabled = range != null,
        onConfirm = { range?.let { (from, to) -> onConfirm(from, to) } },
        desktopMaxWidth = 420.dp,
    ) {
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
    }
}

@Composable
private fun CloakroomReportLostDialog(card: CloakroomCard, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var comment by remember { mutableStateOf("") }
    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_lost_dialog_title),
        subtitle = "${card.number} · ${card.venueName}",
        onDismiss = onDismiss,
        confirmLabel = stringResource(Res.string.cloakroom_report_lost_confirm),
        confirmIcon = Icons.Default.ReportProblem,
        onConfirm = { onConfirm(comment.trim()) },
        desktopMaxWidth = 420.dp,
    ) {
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it },
            label = { Text(stringResource(Res.string.cloakroom_comment_label)) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
