package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.models.PosSubcategory
import com.eventmanager.app.data.models.PosSubcategoryCatalog
import com.eventmanager.app.data.models.PosVenueScope
import com.eventmanager.app.data.models.SalesCategory
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.ui.components.EmojiPickerField
import com.eventmanager.app.ui.components.ItemEmoji
import com.eventmanager.app.ui.components.SearchBar
import com.eventmanager.app.data.utils.SalesItemFilter
import com.eventmanager.app.data.utils.SalesItemFlagFilter
import com.eventmanager.app.data.utils.SalesItemSort
import com.eventmanager.app.data.utils.SalesItemStatusFilter
import com.eventmanager.app.ui.components.phoneFractionDialogProperties
import com.eventmanager.app.ui.components.DialogFractionSizer
import com.eventmanager.app.ui.components.FractionalDialogProfile
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminChevronRotation
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.screens.catalog.*
import com.eventmanager.app.ui.screens.benefits.rankLabel
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun SalesSheetItemManagementScreen(
    items: List<SalesSheetItem>,
    venues: List<VenueEntity> = emptyList(),
    onAddItem: (SalesSheetItem) -> Unit,
    onUpdateItem: (SalesSheetItem) -> Unit,
    onDeleteItem: (SalesSheetItem) -> Unit,
    onUpdateItemStatus: (Long, Boolean) -> Unit,
    onBack: () -> Unit,
    viewModel: EventManagerViewModel? = null,
) {
    val platformContext = LocalPlatformContext.current
    val currency = remember(platformContext) { SettingsManager(platformContext).getCurrencyCode() }
    val subcategoriesEnabled = viewModel?.isPosSubcategoriesEnabled() == true
    val subcategoryCatalog by (viewModel?.posSubcategories ?: remember { MutableStateFlow(emptyList()) })
        .collectAsState()
    var filter by remember { mutableStateOf(SalesItemFilter()) }
    var showMoreFilters by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<SalesSheetItem?>(null) }
    val editing = items.firstOrNull { it.id == editingId }

    val filtered = remember(items, filter) { filter.apply(items) }
    val activeVenues = remember(venues) { venues.filter { it.isActive } }

    fun closePanel() {
        creating = false
        editingId = null
    }

    val panelKey: Any? = if (creating) "new" else editing?.id
    val draft = remember(panelKey) { SalesItemDraft(if (creating) null else editing) }
    val panel = if (panelKey == null) null else CatalogPanel(
        title = if (creating) stringResource(Res.string.add_sales_item) else editing?.name.orEmpty(),
        key = panelKey,
        onClose = ::closePanel,
        footer = {
            if (!creating && editing != null) {
                AdminDialogButton(
                    text = stringResource(Res.string.delete),
                    onClick = { confirmDelete = editing },
                    kind = AdminButtonKind.Text,
                    icon = Icons.Default.Delete,
                )
                Spacer(Modifier.weight(1f))
            }
            AdminDialogButton(
                text = stringResource(if (creating) Res.string.add else Res.string.save),
                onClick = {
                    val item = draft.toItem(subcategoriesEnabled) ?: return@AdminDialogButton
                    if (creating || editing == null) onAddItem(item)
                    else onUpdateItem(item.copy(id = editing.id, sheetsId = editing.sheetsId))
                    closePanel()
                },
                enabled = draft.canSave,
            )
        },
    ) {
        SalesItemFields(
            draft = draft,
            venues = activeVenues,
            currency = currency,
            subcategoriesEnabled = subcategoriesEnabled,
            subcategoryCatalog = subcategoryCatalog,
            onAddSubcategory = { category, name -> viewModel?.addPosSubcategory(category, name) },
            onRemoveSubcategory = { category, name -> viewModel?.removePosSubcategory(category, name) },
        )
        if (!creating && editing != null) {
            CatalogSection(title = null) {
                CatalogSwitchLine(
                    label = stringResource(Res.string.sales_filter_status_active),
                    checked = editing.isActive,
                    onCheckedChange = { onUpdateItemStatus(editing.id, it) },
                )
            }
        }
    }

    CatalogScaffold(
        title = stringResource(Res.string.sales_items_title),
        onBack = onBack,
        count = items.size,
        addLabel = stringResource(Res.string.add_sales_item),
        onAdd = {
            editingId = null
            creating = true
        },
        toolbar = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillSearchField(
                    value = filter.query,
                    onValueChange = { filter = filter.copy(query = it) },
                    placeholder = stringResource(Res.string.search_sales_items_placeholder),
                    modifier = Modifier.weight(1f),
                )
                SalesItemSortMenu(sort = filter.sort, onSortChange = { filter = filter.copy(sort = it) })
            }
            CatalogFilterRow {
                AdminFilterPill(
                    stringResource(Res.string.sales_filter_status_all),
                    filter.categories.isEmpty() && !filter.includeUncategorized,
                    { filter = filter.copy(categories = emptySet(), includeUncategorized = false) },
                )
                SalesCategory.entries.forEach { category ->
                    val count = items.count { category in SalesCategory.parseList(it.categories) }
                    if (count > 0 || category in filter.categories) {
                        AdminFilterPill(
                            salesCategoryLabel(category),
                            category in filter.categories,
                            { filter = filter.copy(categories = filter.categories.toggle(category)) },
                            count = count,
                        )
                    }
                }
            }
            if (activeVenues.isNotEmpty()) {
                CatalogFilterRow {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = stringResource(Res.string.sales_filter_venue_label),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    AdminFilterPill(
                        stringResource(Res.string.sales_venue_everywhere),
                        filter.venues.isEmpty(),
                        { filter = filter.copy(venues = emptySet()) },
                    )
                    activeVenues.forEach { venue ->
                        AdminFilterPill(
                            venue.name,
                            venue.name in filter.venues,
                            { filter = filter.copy(venues = filter.venues.toggle(venue.name)) },
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showMoreFilters = !showMoreFilters }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).rotate(adminChevronRotation(showMoreFilters)),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            showMoreFilters -> stringResource(Res.string.sales_filter_less)
                            filter.secondaryCount > 0 -> stringResource(Res.string.sales_filter_more_count, filter.secondaryCount)
                            else -> stringResource(Res.string.sales_filter_more)
                        }
                    )
                }
                Spacer(Modifier.weight(1f))
                if (filter.hasFilters) {
                    TextButton(onClick = { filter = filter.cleared() }) {
                        Icon(Icons.Default.FilterAltOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.sales_filter_reset))
                    }
                }
            }
            AnimatedVisibility(visible = showMoreFilters) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SalesMoreFilters(filter = filter, items = items, onFilterChange = { filter = it })
                }
            }
        },
        panel = panel,
    ) {
        if (filtered.isEmpty()) {
            AdminEmptyState(
                stringResource(if (items.isEmpty()) Res.string.catalog_no_match else Res.string.sales_filter_empty),
                Modifier.fillMaxWidth().padding(top = 32.dp),
            )
        } else {
            val everywhere = stringResource(Res.string.sales_venue_everywhere)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(CatalogDefaults.RowSpacing),
                contentPadding = adminListPadding(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                // "Par lieu" shows the venues as headings over their items.
                val groups = if (filter.sort == SalesItemSort.VENUE) {
                    filtered.groupBy { SalesItemFilter.venueGroup(it) }.toList()
                } else {
                    listOf<Pair<List<String>?, List<SalesSheetItem>>>(null to filtered)
                }
                groups.forEach { (group, groupItems) ->
                    if (group != null) {
                        item(key = "group:" + group.joinToString(",")) {
                            AdminSectionLabel(
                                text = if (group.isEmpty()) everywhere else group.joinToString(", "),
                                trailing = groupItems.size.toString(),
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                            )
                        }
                    }
                    items(groupItems, key = { it.id }) { item ->
                        SalesSheetItemRow(
                            item = item,
                            currency = currency,
                            showVenues = filter.sort != SalesItemSort.VENUE,
                            selected = !creating && item.id == editingId,
                            onClick = {
                                creating = false
                                editingId = item.id
                            },
                            onToggleActive = { onUpdateItemStatus(item.id, it) },
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { item ->
        AdminConfirmDialog(
            title = stringResource(Res.string.catalog_delete_title, item.name),
            confirmLabel = stringResource(Res.string.delete),
            danger = true,
            onConfirm = {
                onDeleteItem(item)
                confirmDelete = null
                closePanel()
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

@Composable
private fun salesCategoryLabel(category: SalesCategory): String = when (category) {
    SalesCategory.MERCH -> stringResource(Res.string.sales_category_merch)
    SalesCategory.ENTRY -> stringResource(Res.string.sales_category_entry)
    SalesCategory.BAR -> stringResource(Res.string.sales_category_bar)
    SalesCategory.VESTIAIRE -> stringResource(Res.string.sales_category_vestiaire)
    SalesCategory.OTHER -> stringResource(Res.string.sales_category_other)
}

@Composable
private fun SalesItemSortMenu(sort: SalesItemSort, onSortChange: (SalesItemSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    @Composable
    fun label(option: SalesItemSort): String = stringResource(
        when (option) {
            SalesItemSort.NAME_ASC -> Res.string.sales_sort_name_asc
            SalesItemSort.NAME_DESC -> Res.string.sales_sort_name_desc
            SalesItemSort.PRICE_ASC -> Res.string.sales_sort_price_asc
            SalesItemSort.PRICE_DESC -> Res.string.sales_sort_price_desc
            SalesItemSort.RECENT -> Res.string.sales_sort_recent
            SalesItemSort.ACTIVE_FIRST -> Res.string.sales_sort_active_first
            SalesItemSort.VENUE -> Res.string.sales_sort_venue
        }
    )
    Box {
        AdminFilterPill(
            label = label(sort),
            selected = false,
            onClick = { expanded = true },
            leading = {
                Icon(
                    Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(Res.string.sales_sort_label),
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        AdminMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SalesItemSort.entries.forEach { option ->
                AdminMenuItem(
                    text = label(option),
                    selected = option == sort,
                    onClick = {
                        onSortChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

/** One labelled line of filter pills. */
@Composable
private fun SalesFilterGroup(label: String, content: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CatalogFilterRow(content = content)
    }
}

@Composable
private fun SalesFlagGroup(label: String, value: SalesItemFlagFilter, onChange: (SalesItemFlagFilter) -> Unit) {
    SalesFilterGroup(label) {
        listOf(
            SalesItemFlagFilter.ANY to Res.string.sales_filter_any,
            SalesItemFlagFilter.YES to Res.string.yes,
            SalesItemFlagFilter.NO to Res.string.no,
        ).forEach { (option, text) ->
            AdminFilterPill(stringResource(text), value == option, { onChange(option) })
        }
    }
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

/** The filters behind « Plus de filtres »: status, sub-category, deposit, discount, rank, price. */
@Composable
private fun SalesMoreFilters(
    filter: SalesItemFilter,
    items: List<SalesSheetItem>,
    onFilterChange: (SalesItemFilter) -> Unit,
) {
    SalesFilterGroup(stringResource(Res.string.sales_filter_status_label)) {
        listOf(
            SalesItemStatusFilter.ALL to Res.string.sales_filter_status_all,
            SalesItemStatusFilter.ACTIVE to Res.string.sales_filter_status_active,
            SalesItemStatusFilter.INACTIVE to Res.string.sales_filter_status_inactive,
        ).forEach { (option, text) ->
            AdminFilterPill(stringResource(text), filter.status == option, { onFilterChange(filter.copy(status = option)) })
        }
        AdminFilterPill(
            stringResource(Res.string.sales_filter_uncategorized),
            filter.includeUncategorized,
            { onFilterChange(filter.copy(includeUncategorized = !filter.includeUncategorized)) },
        )
    }

    val subcategories = remember(items) {
        items.map { it.subcategory.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }
    if (subcategories.isNotEmpty()) {
        SalesFilterGroup(stringResource(Res.string.sales_subcategory_label)) {
            AdminFilterPill(
                stringResource(Res.string.sales_subcategory_none),
                "" in filter.subcategories,
                { onFilterChange(filter.copy(subcategories = filter.subcategories.toggle(""))) },
            )
            subcategories.forEach { name ->
                val key = name.lowercase()
                AdminFilterPill(name, key in filter.subcategories, {
                    onFilterChange(filter.copy(subcategories = filter.subcategories.toggle(key)))
                })
            }
        }
    }

    SalesFlagGroup(stringResource(Res.string.sales_deposit_label), filter.deposit) {
        onFilterChange(filter.copy(deposit = it))
    }
    SalesFlagGroup(stringResource(Res.string.sales_discount_label), filter.discount) {
        onFilterChange(filter.copy(discount = it))
    }

    // ETOILE is legacy: only offer it while some item still asks for it.
    val ranks = remember(items) {
        VolunteerRank.entries.filter { rank -> rank != VolunteerRank.ETOILE || items.any { it.requiredRank == rank } }
    }
    SalesFilterGroup(stringResource(Res.string.sales_required_rank_label)) {
        AdminFilterPill(
            stringResource(Res.string.sales_rank_none_required),
            null in filter.ranks,
            { onFilterChange(filter.copy(ranks = filter.ranks.toggle(null))) },
        )
        ranks.forEach { rank ->
            AdminFilterPill(rankLabel(rank), rank in filter.ranks, {
                onFilterChange(filter.copy(ranks = filter.ranks.toggle(rank)))
            })
        }
    }

    var minText by remember { mutableStateOf(filter.minPrice?.toString().orEmpty()) }
    var maxText by remember { mutableStateOf(filter.maxPrice?.toString().orEmpty()) }
    fun parsePrice(text: String): Double? = text.replace(',', '.').toDoubleOrNull()
    // Keep the fields in step when "Reset filters" clears the bounds.
    LaunchedEffect(filter.minPrice) { if (filter.minPrice == null && parsePrice(minText) != null) minText = "" }
    LaunchedEffect(filter.maxPrice) { if (filter.maxPrice == null && parsePrice(maxText) != null) maxText = "" }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(
            stringResource(Res.string.sales_filter_price_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minText,
                onValueChange = {
                    minText = it
                    onFilterChange(filter.copy(minPrice = parsePrice(it)))
                },
                label = { Text(stringResource(Res.string.sales_filter_price_min)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.widthIn(max = 140.dp),
            )
            OutlinedTextField(
                value = maxText,
                onValueChange = {
                    maxText = it
                    onFilterChange(filter.copy(maxPrice = parsePrice(it)))
                },
                label = { Text(stringResource(Res.string.sales_filter_price_max)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.widthIn(max = 140.dp),
            )
        }
    }
}

/** An item in the list: emoji, name, category and venues, what it needs, price and switch. */
@Composable
private fun SalesSheetItemRow(
    item: SalesSheetItem,
    currency: String,
    showVenues: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
) {
    val categories = SalesCategory.parseList(item.categories).map { salesCategoryLabel(it) }
    val venues = SalesItemFilter.venueGroup(item)
    val subtitle = buildList {
        if (categories.isNotEmpty()) add(categories.joinToString(", ") + if (item.subcategory.isNotBlank()) " › ${item.subcategory}" else "")
        if (showVenues && venues.isNotEmpty()) add(venues.joinToString(", "))
    }.joinToString(" · ")
    CatalogRow(
        title = item.name,
        subtitle = subtitle,
        selected = selected,
        dimmed = !item.isActive,
        onClick = onClick,
        leading = {
            if (item.emoji.isBlank()) CatalogLeadingTile(item.name.trim().take(1).uppercase())
            else Box(Modifier.size(40.dp).background(catalogTint(), AdminShapes.tile), contentAlignment = Alignment.Center) {
                ItemEmoji(item.emoji, 26.dp, MaterialTheme.typography.titleMedium)
            }
        },
        tags = if (!item.isDeposit && !item.hasDiscount && item.requiredRank == null) null else {
            {
                if (item.isDeposit) CatalogTag(stringResource(Res.string.sales_deposit_badge), CatalogTagTone.Accent)
                if (item.hasDiscount) CatalogTag(stringResource(Res.string.sales_discount_badge), CatalogTagTone.Positive)
                item.requiredRank?.let { CatalogTag(rankLabel(it), CatalogTagTone.Primary) }
            }
        },
        trailing = {
            Text(
                formatMoney(item.price, currency),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Switch(checked = item.isActive, onCheckedChange = onToggleActive)
        },
    )
}

/**
 * Sub-category picker for the selected general categories, with inline create/delete.
 * Deleting is org-wide, so it goes through a confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SalesSubcategoryEditor(
    categories: Set<SalesCategory>,
    catalog: List<PosSubcategory>,
    selected: String,
    categoryLabel: @Composable (SalesCategory) -> String,
    onSelect: (String) -> Unit,
    onAdd: (SalesCategory, String) -> Unit,
    onRemove: (SalesCategory, String) -> Unit,
) {
    var addingFor by remember { mutableStateOf<SalesCategory?>(null) }
    var pendingRemoval by remember { mutableStateOf<PosSubcategory?>(null) }
    val orderedCategories = remember(categories) { SalesCategory.entries.filter { categories.contains(it) } }

    Text(stringResource(Res.string.sales_subcategory_label), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(Res.string.sales_subcategory_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    orderedCategories.forEach { category ->
        val entries = PosSubcategoryCatalog.forCategory(catalog, category)
        if (orderedCategories.size > 1) {
            Text(
                categoryLabel(category),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = selected.isBlank(),
                onClick = { onSelect("") },
                label = { Text(stringResource(Res.string.sales_subcategory_none)) },
            )
            entries.forEach { entry ->
                FilterChip(
                    selected = selected.equals(entry.name, ignoreCase = true),
                    onClick = { onSelect(entry.name) },
                    label = { Text(entry.name) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(Res.string.delete),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { pendingRemoval = entry },
                        )
                    },
                )
            }
            AssistChip(
                onClick = { addingFor = category },
                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(stringResource(Res.string.sales_subcategory_add)) },
            )
        }
    }

    addingFor?.let { category ->
        var draft by remember(category) { mutableStateOf("") }
        val normalized = PosSubcategoryCatalog.normalizeName(draft)
        val duplicate = PosSubcategoryCatalog.contains(catalog, category, normalized)
        AlertDialog(
            onDismissRequest = { addingFor = null },
            title = { Text(stringResource(Res.string.sales_subcategory_add)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(PosSubcategoryCatalog.MAX_NAME_LENGTH) },
                    label = { Text(stringResource(Res.string.sales_subcategory_name_label)) },
                    singleLine = true,
                    isError = duplicate,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAdd(category, normalized)
                        onSelect(normalized)
                        addingFor = null
                    },
                    enabled = normalized.isNotEmpty() && !duplicate,
                ) { Text(stringResource(Res.string.add)) }
            },
            dismissButton = {
                TextButton(onClick = { addingFor = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }

    pendingRemoval?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(Res.string.sales_subcategory_remove_title)) },
            text = { Text(stringResource(Res.string.sales_subcategory_remove_message, entry.name)) },
            confirmButton = {
                Button(onClick = {
                    onRemove(entry.category, entry.name)
                    pendingRemoval = null
                }) { Text(stringResource(Res.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

/** The fields of the item panel, for a new item ([initial] null) or an existing one. */
private class SalesItemDraft(private val initial: SalesSheetItem?) {
    var name by mutableStateOf(initial?.name.orEmpty())
    var priceText by mutableStateOf(initial?.price?.toString().orEmpty())
    var hasDiscount by mutableStateOf(initial?.hasDiscount ?: false)
    var isDeposit by mutableStateOf(initial?.isDeposit ?: false)
    var rank by mutableStateOf(initial?.requiredRank)
    var emoji by mutableStateOf(initial?.emoji.orEmpty())
    var subcategory by mutableStateOf(initial?.subcategory.orEmpty())
    var categories by mutableStateOf(SalesCategory.parseList(initial?.categories.orEmpty()))
    var venues by mutableStateOf(
        PosVenueScope.parseVenueList(initial?.availableVenues.orEmpty()).let { parsed ->
            if (parsed.isEmpty() && initial == null) setOf(PosVenueScope.GLOBAL) else parsed
        }
    )

    val price: Double? get() = priceText.replace(',', '.').toDoubleOrNull()

    // Negative prices are reserved for deposit returns, which the POS derives itself: letting one
    // be typed here would hand out credit unchecked.
    val canSave: Boolean get() = name.isNotBlank() && (price ?: -1.0) >= 0.0

    fun toItem(subcategoriesEnabled: Boolean): SalesSheetItem? {
        val price = price?.takeIf { it >= 0.0 } ?: return null
        return SalesSheetItem(
            id = initial?.id ?: 0,
            sheetsId = initial?.sheetsId,
            name = name.trim(),
            price = price,
            hasDiscount = hasDiscount,
            isDeposit = isDeposit,
            requiredRank = rank,
            categories = SalesCategory.formatList(categories),
            subcategory = if (subcategoriesEnabled) {
                PosSubcategoryCatalog.normalizeName(subcategory)
            } else {
                initial?.subcategory.orEmpty()
            },
            emoji = emoji.trim(),
            availableVenues = PosVenueScope.formatVenueList(venues.ifEmpty { setOf(PosVenueScope.GLOBAL) }),
            isActive = initial?.isActive ?: true,
            lastModified = System.currentTimeMillis(),
        )
    }
}

/** How the item will look on the POS: the tile with its emoji, name and price. */
@Composable
private fun SalesPosTilePreview(draft: SalesItemDraft, currency: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = AdminShapes.row,
            color = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            modifier = Modifier.width(150.dp),
        ) {
            Column(
                Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ItemEmoji(draft.emoji.ifBlank { "🏷️" }, 36.dp, MaterialTheme.typography.headlineMedium)
                Text(
                    draft.name.ifBlank { "…" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(formatMoney(draft.price ?: 0.0, currency), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SalesItemFields(
    draft: SalesItemDraft,
    venues: List<VenueEntity>,
    currency: String,
    subcategoriesEnabled: Boolean,
    subcategoryCatalog: List<PosSubcategory>,
    onAddSubcategory: (SalesCategory, String) -> Unit,
    onRemoveSubcategory: (SalesCategory, String) -> Unit,
) {
    SalesPosTilePreview(draft, currency)
    OutlinedTextField(
        value = draft.name,
        onValueChange = { draft.name = it },
        label = { Text(stringResource(Res.string.name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = draft.priceText,
            onValueChange = { draft.priceText = it },
            label = { Text(stringResource(Res.string.sales_price_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.weight(1f)) {
            EmojiPickerField(emoji = draft.emoji, onEmojiChange = { draft.emoji = it })
        }
    }

    CatalogSection(title = stringResource(Res.string.sales_categories_label), framed = false) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SalesCategory.entries.forEach { category ->
                val selected = category in draft.categories
                AdminFilterPill(salesCategoryLabel(category), selected, {
                    draft.categories = if (selected) draft.categories - category else draft.categories + category
                })
            }
        }
    }
    if (subcategoriesEnabled && draft.categories.isNotEmpty()) {
        SalesSubcategoryEditor(
            categories = draft.categories,
            catalog = subcategoryCatalog,
            selected = draft.subcategory,
            categoryLabel = { salesCategoryLabel(it) },
            onSelect = { draft.subcategory = it },
            onAdd = onAddSubcategory,
            onRemove = { category, name ->
                if (draft.subcategory.equals(name, ignoreCase = true)) draft.subcategory = ""
                onRemoveSubcategory(category, name)
            },
        )
    }

    CatalogSection(title = stringResource(Res.string.sales_item_venues_label), framed = false) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val globalSelected = PosVenueScope.GLOBAL in draft.venues
            AdminFilterPill(stringResource(Res.string.pos_venue_global), globalSelected, {
                draft.venues = if (globalSelected) draft.venues - PosVenueScope.GLOBAL else draft.venues + PosVenueScope.GLOBAL
            })
            venues.forEach { venue ->
                val selected = venue.name in draft.venues
                AdminFilterPill(venue.name, selected, {
                    draft.venues = if (selected) draft.venues - venue.name else draft.venues + venue.name
                })
            }
        }
    }

    CatalogSection(title = null) {
        CatalogSwitchLine(
            label = stringResource(Res.string.sales_discount_label),
            checked = draft.hasDiscount,
            onCheckedChange = { draft.hasDiscount = it },
        )
        CatalogSwitchLine(
            label = stringResource(Res.string.sales_deposit_label),
            checked = draft.isDeposit,
            onCheckedChange = { draft.isDeposit = it },
        )
        if (draft.isDeposit) {
            Text(
                stringResource(Res.string.sales_deposit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }

    var rankExpanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = rankExpanded, onExpandedChange = { rankExpanded = it }) {
        OutlinedTextField(
            value = draft.rank?.let { rankLabel(it) } ?: stringResource(Res.string.sales_rank_none_required),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(Res.string.sales_required_rank_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rankExpanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = rankExpanded, onDismissRequest = { rankExpanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.sales_rank_none_required)) },
                onClick = { draft.rank = null; rankExpanded = false },
            )
            VolunteerRank.entries.forEach { r ->
                DropdownMenuItem(
                    text = { Text(rankLabel(r)) },
                    onClick = { draft.rank = r; rankExpanded = false },
                )
            }
        }
    }
}
