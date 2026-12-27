package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.onboarding.AccountDisplay
import com.eventmanager.app.onboarding.BoardColumn
import com.eventmanager.app.onboarding.OnboardingCheck
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_column_add
import com.eventmanager.app.resources.onboarding_column_delete
import com.eventmanager.app.resources.onboarding_column_menu_cd
import com.eventmanager.app.resources.onboarding_column_move_left
import com.eventmanager.app.resources.onboarding_column_move_right
import com.eventmanager.app.resources.onboarding_column_rename
import com.eventmanager.app.resources.onboarding_select_all
import com.eventmanager.app.resources.settings_more_options_cd
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val ColumnShape = RoundedCornerShape(22.dp)
private val ColumnGap = 12.dp
private val ColumnMinWidth = 240.dp
private val ColumnMaxWidth = 280.dp
private val AddTileSize = 44.dp

/** Key of the add-column tile; column ids never take this form. */
private const val ADD_TILE_KEY = "onboarding:add-column"

/** What the board shows: the columns (already filtered by the search) and how to name a person. */
internal class OnboardingBoardContent(
    val columns: List<BoardColumn>,
    val arrivalColumnId: String,
    val checks: List<OnboardingCheck>,
    val nameOf: (OnboardingPerson) -> String,
    /** Where each person's NoctuList account stands, for the card's label. */
    val accountOf: (OnboardingPerson) -> AccountDisplay = { AccountDisplay.NONE },
    /** The selection mode and the cards picked in it. */
    val selection: BoardSelection = BoardSelection.NONE,
    /** The cards rise in again when this changes (the search). */
    val entranceKey: Any? = Unit,
)

/** Everything a click on the board can do. Each one is ignored by the board while it is read-only. */
internal class OnboardingBoardActions(
    val onOpen: (OnboardingPerson) -> Unit,
    val onToggleCheck: (person: OnboardingPerson, checkId: String, on: Boolean) -> Unit,
    val onMovePerson: (person: OnboardingPerson, columnId: String) -> Unit,
    val onRenameColumn: (OnboardingColumn) -> Unit,
    val onMoveColumn: (column: OnboardingColumn, by: Int) -> Unit,
    val onDeleteColumn: (OnboardingColumn) -> Unit,
    val onAddColumn: () -> Unit,
    /** A tap on a card's « À valider » label: opens the review window of its form. */
    val onReviewAccount: (OnboardingPerson) -> Unit = {},
    /** « Sélectionner » in a card's menu: the selection mode starts with that card. */
    val onSelect: (OnboardingPerson) -> Unit = {},
    /** A click on a card while the board selects. */
    val onToggleSelected: (OnboardingPerson) -> Unit = {},
    /** « Tout sélectionner » in a column's menu, with the column's cards as shown. */
    val onSelectColumn: (BoardColumn) -> Unit = {},
    val onArchivePerson: (OnboardingPerson) -> Unit = {},
    val onDeletePerson: (OnboardingPerson) -> Unit = {},
)

/**
 * The wide board: columns side by side, as wide as the space allows within 240 to 280 dp, scrolled
 * sideways when they do not fit, then the dashed tile that adds a column. [columnModifier] and
 * [cardModifier] are applied to each column and each card.
 */
@Composable
internal fun OnboardingBoardRow(
    content: OnboardingBoardContent,
    enabled: Boolean,
    actions: OnboardingBoardActions,
    modifier: Modifier = Modifier,
    columnModifier: (OnboardingColumn) -> Modifier = { Modifier },
    cardModifier: (OnboardingPerson) -> Modifier = { Modifier },
    drag: OnboardingDragState? = null,
) {
    val columns = content.columns
    val canAdd = columns.size < OnboardingLimits.COLUMNS
    val scroll = rememberScrollState()
    if (drag != null) {
        DisposableEffect(drag, scroll) {
            drag.boardScroll = scroll
            onDispose { if (drag.boardScroll === scroll) drag.boardScroll = null }
        }
    }
    BoxWithConstraints(modifier) {
        val count = columns.size.coerceAtLeast(1)
        val tile = if (canAdd) AddTileSize + ColumnGap else 0.dp
        val available = maxWidth - 40.dp - tile - ColumnGap * (count - 1)
        val width = (available / count).coerceIn(ColumnMinWidth, ColumnMaxWidth)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .wheelScrollsSideways(scroll)
                .horizontalScroll(scroll)
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = BoardScrollbarSpace),
            horizontalArrangement = Arrangement.spacedBy(ColumnGap),
            verticalAlignment = Alignment.Top,
        ) {
            // Keyed by column, so a menu or a scroll position follows its column when another
            // device adds, removes or reorders columns.
            columns.forEachIndexed { index, boardColumn ->
                key(boardColumn.column.id) {
                    OnboardingBoardColumn(
                        column = boardColumn,
                        index = index,
                        content = content,
                        enabled = enabled,
                        actions = actions,
                        modifier = columnModifier(boardColumn.column).width(width).adminEntrance(index),
                        cardModifier = cardModifier,
                        drag = drag,
                    )
                }
            }
            if (canAdd) {
                key(ADD_TILE_KEY) { AddColumnTile(enabled = enabled, onClick = actions.onAddColumn, size = AddTileSize) }
            }
        }
        // Desktop: a scrollbar under the columns when they do not fit (nothing on Android, where a swipe scrolls).
        // It starts after the admin shell's scanner button, as the footer does.
        BoardHorizontalScrollbar(
            scroll = scroll,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = maxOf(20.dp, FooterStartClearance), end = 20.dp, top = 2.dp, bottom = 2.dp),
        )
    }
}

/**
 * The phone board: a scrollable row of column names with their counts, then one column per page,
 * cards full width.
 */
@Composable
internal fun OnboardingBoardPager(
    content: OnboardingBoardContent,
    enabled: Boolean,
    actions: OnboardingBoardActions,
    modifier: Modifier = Modifier,
    columnModifier: (OnboardingColumn) -> Modifier = { Modifier },
    cardModifier: (OnboardingPerson) -> Modifier = { Modifier },
    drag: OnboardingDragState? = null,
) {
    val columns = content.columns
    val pager = rememberPagerState(pageCount = { columns.size })
    val tabs = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val canAdd = columns.size < OnboardingLimits.COLUMNS
    val motion = adminMotionOn()
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage < tabs.layoutInfo.totalItemsCount) {
            if (motion) tabs.animateScrollToItem(pager.currentPage) else tabs.scrollToItem(pager.currentPage)
        }
    }
    Column(modifier) {
        LazyRow(
            state = tabs,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(columns, key = { _, c -> c.column.id }) { index, boardColumn ->
                ColumnTab(
                    name = boardColumn.column.name,
                    count = boardColumn.cards.size,
                    arrival = boardColumn.column.id == content.arrivalColumnId,
                    selected = index == pager.currentPage,
                    onClick = { scope.launch { if (motion) pager.animateScrollToPage(index) else pager.scrollToPage(index) } },
                    // The column menu sits in the selected tab; a read-only board shows none.
                    menu = if (index == pager.currentPage && enabled) {
                        {
                            ColumnMenu(
                                enabled = true,
                                canMoveLeft = index > 0,
                                canMoveRight = index < columns.lastIndex,
                                canDelete = boardColumn.column.id != content.arrivalColumnId,
                                onRename = { actions.onRenameColumn(boardColumn.column) },
                                onMove = { by -> actions.onMoveColumn(boardColumn.column, by) },
                                onDelete = { actions.onDeleteColumn(boardColumn.column) },
                                canSelectAll = boardColumn.cards.isNotEmpty(),
                                onSelectAll = { actions.onSelectColumn(boardColumn) },
                                description = stringResource(Res.string.onboarding_column_menu_cd, boardColumn.column.name),
                                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            if (canAdd) {
                item(key = ADD_TILE_KEY) { AddColumnTile(enabled = enabled, onClick = actions.onAddColumn, size = 40.dp) }
            }
        }
        HorizontalPager(
            state = pager,
            key = { page -> columns.getOrNull(page)?.column?.id ?: page },
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = ColumnGap,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
        ) { page ->
            val boardColumn = columns.getOrNull(page) ?: return@HorizontalPager
            OnboardingBoardColumn(
                column = boardColumn,
                index = page,
                content = content,
                enabled = enabled,
                actions = actions,
                modifier = columnModifier(boardColumn.column).fillMaxWidth(),
                cardModifier = cardModifier,
                drag = drag,
                // The selected tab names the column, gives its count and holds its menu: no header here.
                showHeader = false,
            )
        }
    }
}

/**
 * One column: header (inbox icon on the arrival column, name, count, menu) and its cards, which
 * scroll inside the column. The column is as tall as its cards, at most the space it is given.
 */
@Composable
internal fun OnboardingBoardColumn(
    column: BoardColumn,
    index: Int,
    content: OnboardingBoardContent,
    enabled: Boolean,
    actions: OnboardingBoardActions,
    modifier: Modifier = Modifier,
    cardModifier: (OnboardingPerson) -> Modifier = { Modifier },
    drag: OnboardingDragState? = null,
    showHeader: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val arrival = column.column.id == content.arrivalColumnId
    val targets = content.columns.map { it.column }.filter { it.id != column.column.id }
    val columnId = column.column.id
    val listState = rememberLazyListState()
    val motion = adminMotionOn()
    val entrance = rememberAdminEntrance(content.entranceKey)
    val dragSlot = remember { DragColumnSlot() }
    dragSlot.listState = listState
    if (drag != null) {
        DisposableEffect(drag, columnId, dragSlot) {
            drag.register(columnId, dragSlot)
            onDispose { drag.unregister(columnId, dragSlot) }
        }
    }
    val idle = com.eventmanager.app.ui.components.admin.adminCardColor()
    val columnBorder = com.eventmanager.app.ui.components.admin.adminBorderColor()
    val over = scheme.secondaryContainer
    val outline = scheme.secondary
    Column(
        modifier
            .onGloballyPositioned { dragSlot.column = it }
            .clip(ColumnShape)
            // While a card is dragged over this column: secondaryContainer with a 2 dp secondary
            // outline. Read at draw time, so a moving drag only redraws.
            .drawWithContent {
                val target = drag?.isTarget(columnId) == true
                drawRect(if (target) over else idle)
                drawContent()
                if (!target) {
                    val width = 1.dp.toPx()
                    drawRoundRect(
                        color = columnBorder,
                        topLeft = Offset(width / 2, width / 2),
                        size = Size(size.width - width, size.height - width),
                        cornerRadius = CornerRadius(22.dp.toPx() - width / 2),
                        style = Stroke(width = width),
                    )
                }
                if (target) {
                    val width = 2.dp.toPx()
                    drawRoundRect(
                        color = outline,
                        topLeft = Offset(width / 2, width / 2),
                        size = Size(size.width - width, size.height - width),
                        cornerRadius = CornerRadius(22.dp.toPx() - width / 2),
                        style = Stroke(width = width),
                    )
                }
            },
    ) {
        if (showHeader) Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!arrival) {
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(columnDotColor(index)),
                )
            }
            if (arrival) {
                Icon(
                    Icons.Outlined.Inbox,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                )
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    column.column.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                CountPill(column.cards.size)
            }
            ColumnMenu(
                enabled = enabled,
                canMoveLeft = index > 0,
                canMoveRight = index < content.columns.lastIndex,
                canDelete = !arrival,
                onRename = { actions.onRenameColumn(column.column) },
                onMove = { by -> actions.onMoveColumn(column.column, by) },
                onDelete = { actions.onDeleteColumn(column.column) },
                canSelectAll = column.cards.isNotEmpty(),
                onSelectAll = { actions.onSelectColumn(column) },
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f, fill = false)
                .heightIn(min = 56.dp)
                .keepsWheel { listState.canScrollForward || listState.canScrollBackward }
                .onGloballyPositioned { dragSlot.list = it },
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = if (showHeader) 2.dp else 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (column.cards.isEmpty()) {
                item(key = "onboarding:empty") { EmptyColumnSlot() }
            }
            itemsIndexed(column.cards, key = { _, person -> person.id }) { cardIndex, person ->
                val selecting = content.selection.active
                OnboardingCard(
                    person = person,
                    name = content.nameOf(person),
                    account = content.accountOf(person),
                    checks = content.checks,
                    enabled = enabled,
                    onOpen = { if (selecting) actions.onToggleSelected(person) else actions.onOpen(person) },
                    selecting = selecting,
                    selected = person.id in content.selection.ids,
                    onSelect = { actions.onSelect(person) },
                    onArchive = { actions.onArchivePerson(person) },
                    onDelete = { actions.onDeletePerson(person) },
                    onReviewAccount = { actions.onReviewAccount(person) },
                    onToggleCheck = { checkId, on -> actions.onToggleCheck(person, checkId, on) },
                    moveTargets = targets,
                    onMoveTo = { toColumnId -> actions.onMovePerson(person, toColumnId) },
                    modifier = (if (motion) Modifier.animateItem() else Modifier)
                        .then(cardModifier(person))
                        .adminEntrance(cardIndex, content.entranceKey, entrance)
                        .onboardingDragFade(drag, person.id),
                    dragModifier = rememberOnboardingDragSource(drag, person, columnId, enabled),
                )
            }
        }
    }
}

/** The dot before a column name: the colours turn with the column's place on the board. */
@Composable
private fun columnDotColor(index: Int): Color {
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(scheme.primary, scheme.tertiary, scheme.secondary, com.eventmanager.app.ui.components.admin.positiveColor(), scheme.error)
    return palette[Math.floorMod(index, palette.size)]
}

/** The dashed place of an empty column, where a card can be dropped. */
@Composable
private fun EmptyColumnSlot() {
    val dash = com.eventmanager.app.ui.components.admin.adminBorderColor()
    Box(
        Modifier
            .fillMaxWidth()
            .height(88.dp)
            .drawWithContent {
                val width = 2.dp.toPx()
                drawRoundRect(
                    color = dash,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(width = width, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                )
            },
    )
}

/**
 * Small text centred in its box: the line is as tall as the text needs, not the 24 sp the body style
 * would give it, so a pill or an avatar holds it in its middle.
 */
@Composable
internal fun centeredLabelStyle(fontSize: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit) = MaterialTheme.typography.labelMedium.copy(
    // From the theme, so the app's Nunito applies here too.
    fontSize = fontSize,
    lineHeight = lineHeight,
    lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both),
)

/** Small count next to a column name, as compact as in the mockup (12 sp, 1 by 8 dp padding). */
@Composable
internal fun CountPill(count: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Text(
        count.toString(),
        style = centeredLabelStyle(12.sp, 16.sp),
        fontWeight = FontWeight.SemiBold,
        color = scheme.onSurface,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(com.eventmanager.app.ui.components.admin.adminFieldColor())
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun ColumnMenu(
    enabled: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    canDelete: Boolean,
    onRename: () -> Unit,
    onMove: (by: Int) -> Unit,
    onDelete: () -> Unit,
    canSelectAll: Boolean,
    onSelectAll: () -> Unit,
    description: String = stringResource(Res.string.settings_more_options_cd),
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    buttonModifier: Modifier = Modifier.size(40.dp),
) {
    var open by remember { mutableStateOf(false) }
    Box {
        // No tint on the icon: the button's own colours dim it while it is disabled.
        IconButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = buttonModifier,
            colors = IconButtonDefaults.iconButtonColors(contentColor = iconTint),
        ) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = description,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_select_all)) },
                enabled = canSelectAll,
                onClick = {
                    open = false
                    onSelectAll()
                },
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_column_rename)) },
                onClick = {
                    open = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_column_move_left)) },
                enabled = canMoveLeft,
                onClick = {
                    open = false
                    onMove(-1)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.onboarding_column_move_right)) },
                enabled = canMoveRight,
                onClick = {
                    open = false
                    onMove(1)
                },
            )
            if (canDelete) {
                DropdownMenuItem(
                    text = {
                        Text(stringResource(Res.string.onboarding_column_delete), color = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        open = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/**
 * Phone tab of one column: name and count, filled while its page is shown. [menu], given on the selected tab
 * only, ends the chip with the column's ⋮ (a 40 dp touch target, as tall as the chip).
 */
@Composable
private fun ColumnTab(
    name: String,
    count: Int,
    arrival: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    menu: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val content = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(start = 14.dp, end = if (menu != null) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (arrival) {
            Icon(
                Icons.Outlined.Inbox,
                contentDescription = null,
                tint = if (selected) content else scheme.primary,
                modifier = Modifier.padding(end = 6.dp).size(18.dp),
            )
        }
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp),
        )
        Spacer(Modifier.width(6.dp))
        CountPill(count)
        if (menu != null) menu()
    }
}

/** Dashed square tile that adds a column. */
@Composable
private fun AddColumnTile(enabled: Boolean, onClick: () -> Unit, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val stroke = scheme.outlineVariant
    Box(
        modifier = Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                val width = 1.5.dp.toPx()
                drawRoundRect(
                    color = stroke,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(this.size.width - width, this.size.height - width),
                    cornerRadius = CornerRadius(14.dp.toPx() - width / 2),
                    style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(Res.string.onboarding_column_add),
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
