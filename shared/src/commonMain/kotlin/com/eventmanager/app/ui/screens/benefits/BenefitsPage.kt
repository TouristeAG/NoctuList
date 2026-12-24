package com.eventmanager.app.ui.screens.benefits

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminScrollRow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.BenefitsSystemHelpDialog
import com.eventmanager.app.ui.components.admin.AdminCardTitle
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowCard
import com.eventmanager.app.ui.components.admin.AdminRowSpacing
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.pushPop
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.rowHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.text.Collator
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/** Narrower than this, the page works as two phone screens: overview, then the volunteer list. */
private val PhoneLayoutMaxWidth = 700.dp

/** From this width the "À venir" card sits next to the active benefits instead of below them. */
private val SideBySideMinWidth = 1000.dp

internal enum class BenefitsFilter { ACTIVE, UPCOMING, WITHOUT, ALL }

internal enum class PhoneScreen { OVERVIEW, LIST }

internal data class PageEnv(
    val currency: String,
    val dateText: String,
    val onOpenVolunteer: ((Volunteer) -> Unit)?,
    val onOpenHelp: () -> Unit,
)

@Composable
internal fun BenefitsPage(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    accountBalances: Map<AccountHolderKey, Double>,
    scrollBehavior: String,
    onOpenVolunteer: ((Volunteer) -> Unit)?,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val refreshNonce = com.eventmanager.app.ui.platform.AppAppearanceState.refreshNonce
    val currency = remember(settings, refreshNonce) { settings.getCurrencyCode() }
    var showHelp by remember { mutableStateOf(false) }

    // Heavy enough on big associations to keep it off the main thread; the last result stays on screen meanwhile.
    val overview by produceState<BenefitsOverview?>(null, volunteers, jobs, jobTypeConfigs, accountBalances, offsetHours) {
        value = withContext(Dispatchers.Default) {
            BenefitsOverview.build(volunteers, jobs, jobTypeConfigs, accountBalances, offsetHours)
        }
    }

    val languageTag = com.eventmanager.app.ui.platform.LocalAppLocale.current
    BenefitsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.getDefault()
    }
    val dateText = remember(languageTag, offsetHours) {
        val day = LocalDateTime.now().minusHours(offsetHours.toLong()).toLocalDate()
        day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", BenefitsLocale.current))
            .replaceFirstChar { it.titlecase(BenefitsLocale.current) }
    }
    val env = PageEnv(currency, dateText, onOpenVolunteer) { showHelp = true }

    // The page draws no background of its own: the admin area's topographic or arcs background shows through.
    ProvideAdminMotion(settings) {
        androidx.compose.runtime.key(languageTag) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val data = overview
                // Blank for the moment the figures take to compute, then the page fades in.
                AnimatedVisibility(
                    visible = data != null,
                    enter = fadeIn(adminTween(220)),
                    exit = ExitTransition.None,
                ) {
                    if (data != null) {
                        if (maxWidth < PhoneLayoutMaxWidth) PhoneLayout(data, env)
                        else WideLayout(data, env, maxWidth, scrollBehavior)
                    }
                }
            }
        }
    }

    if (showHelp) BenefitsSystemHelpDialog(onDismiss = { showHelp = false })
}

// ---------- Filtering ----------

private class FilterOption(val filter: BenefitsFilter, val label: String, val count: Int)

@Composable
private fun filterOptions(data: BenefitsOverview): List<FilterOption> = listOf(
    FilterOption(BenefitsFilter.ACTIVE, stringResource(Res.string.benefits_filter_active), data.activeCount),
    FilterOption(BenefitsFilter.UPCOMING, stringResource(Res.string.benefits_upcoming_title), data.withUpcomingCount),
    FilterOption(BenefitsFilter.WITHOUT, stringResource(Res.string.benefits_no_benefit), data.withoutCount),
    FilterOption(BenefitsFilter.ALL, stringResource(Res.string.benefits_filter_all), data.rows.size),
)

private fun filteredRows(data: BenefitsOverview, filter: BenefitsFilter, query: String): List<VolunteerBenefitsRow> {
    val q = query.trim().lowercase()
    val collator = Collator.getInstance(BenefitsLocale.current).apply { strength = Collator.SECONDARY }
    return data.rows
        .filter {
            when (filter) {
                BenefitsFilter.ACTIVE -> it.active
                BenefitsFilter.UPCOMING -> it.hasUpcoming
                BenefitsFilter.WITHOUT -> !it.active
                BenefitsFilter.ALL -> true
            }
        }
        .filter {
            q.isEmpty() || it.volunteer.fullName.lowercase().contains(q) ||
                it.volunteer.email.lowercase().contains(q)
        }
        .sortedWith(compareBy(collator) { it.volunteer.fullName })
}

// ---------- Wide layout (desktop and tablet) ----------

@Composable
internal fun WideLayout(data: BenefitsOverview, env: PageEnv, width: Dp, scrollBehavior: String) =
    OnPageBackground { WideContent(data, env, width, scrollBehavior) }

/** Text sits straight on the admin background, with no Surface to give it a colour that suits the theme. */
@Composable
private fun OnPageBackground(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideContent(data: BenefitsOverview, env: PageEnv, width: Dp, scrollBehavior: String) {
    var filter by rememberSaveable { mutableStateOf(BenefitsFilter.ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    val rows = remember(data, filter, query) { filteredRows(data, filter, query) }
    val listEntrance = rememberAdminEntrance(filter)
    val motion = adminMotionOn()
    val horizontal = if (width < 900.dp) 20.dp else 32.dp
    val pinnedHeader = scrollBehavior == SettingsManager.HEADER_PINNED
    val stickyFilters = scrollBehavior != SettingsManager.FULL_SCROLL
    val tablet = width < SideBySideMinWidth

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pinnedHeader) {
            BenefitsHeader(env.dateText, env.onOpenHelp, modifier = Modifier.widthIn(max = MaxContentWidth).padding(horizontal = horizontal).padding(top = 24.dp, bottom = 8.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = if (pinnedHeader) 8.dp else 24.dp, bottom = adminBottomPadding(24.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val section = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = horizontal)
            if (!pinnedHeader) {
                item(key = "header") { BenefitsHeader(env.dateText, env.onOpenHelp, modifier = section.adminEntrance(0)) }
            }
            item(key = "overview") {
                Box(section.padding(top = 18.dp).adminEntrance(1)) { OverviewCards(data, env, sideBySide = !tablet) }
            }
            item(key = "ranks") {
                Box(section.padding(top = 18.dp).adminEntrance(2)) { RankTable(data, env) }
            }
            item(key = "list-title") {
                Row(section.padding(top = 30.dp, bottom = 6.dp).adminEntrance(3), verticalAlignment = Alignment.CenterVertically) {
                    AdminSectionLabel(stringResource(Res.string.benefits_volunteers_title))
                }
            }
            if (stickyFilters) {
                stickyHeader(key = "filters") { FilterBar(data, filter, { filter = it }, query, { query = it }, section, tablet) }
            } else {
                item(key = "filters") { FilterBar(data, filter, { filter = it }, query, { query = it }, section, tablet) }
            }
            if (rows.isEmpty()) {
                item(key = "list-empty") { Box(section.padding(top = 4.dp)) { AdminEmptyState(stringResource(Res.string.benefits_list_empty), Modifier.adminEntrance(0, filter)) } }
            } else {
                item(key = "list-head") { VolunteerTableHead(section, tablet) }
            }
            itemsIndexed(rows, key = { _, row -> "v-" + row.volunteer.id }) { index, row ->
                val last = index == rows.lastIndex
                VolunteerTableRow(
                    row = row,
                    env = env,
                    last = last,
                    tablet = tablet,
                    modifier = section.then(
                        if (motion) Modifier.animateItem() else Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
                    ).adminEntrance(index, filter, listEntrance),
                )
            }
        }
    }
}

private val MaxContentWidth = 1240.dp

@Composable
private fun FilterBar(
    data: BenefitsOverview,
    filter: BenefitsFilter,
    onFilter: (BenefitsFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier,
    tablet: Boolean,
) {
    Row(modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        MainSwitch(
            options = filterOptions(data).map { it.filter to "${it.label} ${it.count}" },
            selected = filter,
            onSelect = onFilter,
            segmentWidth = if (tablet) 116.dp else 140.dp,
        )
        Spacer(Modifier.width(12.dp))
        Spacer(Modifier.weight(1f))
        PillSearchField(query, onQuery, stringResource(Res.string.benefits_search), Modifier.widthIn(min = 150.dp, max = 300.dp).weight(1f, fill = false))
    }
}

@Composable
private fun OverviewCards(data: BenefitsOverview, env: PageEnv, sideBySide: Boolean) {
    val active = @Composable { modifier: Modifier ->
        GlassCard(modifier) {
            Column(Modifier.padding(22.dp)) {
                CardTitle(
                    stringResource(Res.string.benefits_active_title),
                    trailing = stringResource(Res.string.benefits_active_count, data.activeCount, data.rows.size),
                )
                ShareBar(data.activeCount, data.rows.size, Modifier.padding(top = 12.dp).fillMaxWidth())
                Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Figure(data.active.entries.toDouble(), stringResource(Res.string.benefits_free_entries), Modifier.weight(1f), plus = data.active.companions)
                    Figure(data.all.credit, stringResource(Res.string.benefits_credits_available), Modifier.weight(1.2f), suffix = env.currency)
                    Figure(data.active.discounted.toDouble(), stringResource(Res.string.benefits_with_discount), Modifier.weight(1f))
                    Figure(data.active.extraordinary.toDouble(), stringResource(Res.string.benefits_extraordinary), Modifier.weight(1f))
                    Figure(data.all.futureEntries.toDouble(), stringResource(Res.string.benefits_future_entries), Modifier.weight(1f), plus = data.all.futureCompanions)
                }
            }
        }
    }
    val upcoming = @Composable { modifier: Modifier ->
        GlassCard(modifier) {
            Column(Modifier.padding(22.dp)) {
                CardTitle(stringResource(Res.string.benefits_upcoming_title))
                Spacer(Modifier.height(12.dp))
                UpcomingByRank(data)
            }
        }
    }
    if (sideBySide) {
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            active(Modifier.weight(3f).fillMaxSize())
            upcoming(Modifier.weight(1f).fillMaxSize())
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            active(Modifier.fillMaxWidth())
            upcoming(Modifier.fillMaxWidth())
        }
    }
}

// ---------- Rank table ----------

private val RankWeights = floatArrayOf(2f, 1f, 1f, 1.2f, 1f, 1f)

@Composable
private fun RankTable(data: BenefitsOverview, env: PageEnv) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 18.dp)) {
            CardTitle(stringResource(Res.string.benefits_by_rank), modifier = Modifier.padding(horizontal = 22.dp))
            Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 8.dp)) {
                listOf(
                    Res.string.benefits_col_rank, Res.string.benefits_col_volunteers, Res.string.benefits_col_entries,
                    Res.string.benefits_col_credits, Res.string.benefits_col_discount, Res.string.benefits_upcoming_title,
                ).forEachIndexed { i, res ->
                    val label = stringResource(res) + if (i == 3) " (${env.currency})" else ""
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = if (i == 0) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(RankWeights[i]),
                    )
                }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            data.groups.forEach { group ->
                RankTableRow(group, group.rank?.let { data.upcomingByRank[it] ?: 0 }, env, muted = group.rank == null)
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            RankTableRow(RankGroup(null, data.all), data.withUpcomingCount, env, total = true)
        }
    }
}

@Composable
private fun RankTableRow(group: RankGroup, upcoming: Int?, env: PageEnv, muted: Boolean = false, total: Boolean = false) {
    val t = group.totals
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(RankWeights[0]), verticalAlignment = Alignment.CenterVertically) {
            if (!total) {
                RankDot(group.rank)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                when {
                    total -> stringResource(Res.string.benefits_total)
                    group.rank == null -> stringResource(Res.string.benefits_no_benefit)
                    else -> rankLabel(group.rank)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (total) FontWeight.SemiBold else FontWeight.Medium,
                color = if (muted) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        NumberCell(groupedNumber(t.volunteers.toLong()), t.volunteers == 0, Modifier.weight(RankWeights[1]), bold = total)
        CountPlus(t.entries, t.companions, Modifier.weight(RankWeights[2]), fontWeight = if (total) FontWeight.SemiBold else FontWeight.Medium)
        NumberCell(groupedNumber(t.credit.roundToLong()), t.credit < 0.5, Modifier.weight(RankWeights[3]), bold = total)
        NumberCell(groupedNumber(t.discounted.toLong()), t.discounted == 0, Modifier.weight(RankWeights[4]), bold = total)
        // Nobody is heading for the line without benefits: it shows no count.
        NumberCell(upcoming?.let { groupedNumber(it.toLong()) } ?: "–", (upcoming ?: 0) == 0, Modifier.weight(RankWeights[5]), bold = total)
    }
}

// ---------- Volunteer table ----------

private fun volunteerWeights(tablet: Boolean) =
    if (tablet) floatArrayOf(2f, 1.1f, 2.2f, 0.9f, 1.4f) else floatArrayOf(2.2f, 1.2f, 2.6f, 1f, 1.5f)

@Composable
private fun VolunteerTableHead(modifier: Modifier, tablet: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val weights = volunteerWeights(tablet)
    Box(modifier) {
        Surface(
            color = adminCardColor(),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 10.dp)) {
                    listOf(
                        Res.string.benefits_col_volunteers, Res.string.benefits_col_rank, Res.string.benefits_filter_active,
                        Res.string.benefits_col_credits, Res.string.benefits_upcoming_title,
                    ).forEachIndexed { i, res ->
                        Text(
                            stringResource(res),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = if (i >= 3) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start,
                            maxLines = 1,
                            modifier = Modifier.weight(weights[i]),
                        )
                    }
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun VolunteerTableRow(row: VolunteerBenefitsRow, env: PageEnv, last: Boolean, tablet: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val weights = volunteerWeights(tablet)
    val shape = if (last) RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) else RoundedCornerShape(0.dp)
    Box(modifier) {
        Surface(color = adminCardColor(), shape = shape, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .rowHighlight(selected = false, onClick = env.onOpenVolunteer?.let { open -> { open(row.volunteer) } })
                        .heightIn(min = if (tablet) 56.dp else 50.dp)
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.volunteer.fullName.ifBlank { row.volunteer.email },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (env.onOpenVolunteer != null) scheme.primary else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(weights[0]).padding(end = 8.dp),
                    )
                    Row(Modifier.weight(weights[1]), verticalAlignment = Alignment.CenterVertically) {
                        if (row.rank != null) {
                            RankDot(row.rank, 8.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(rankLabel(row.rank), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else {
                            Text("–", color = adminMutedColor())
                        }
                    }
                    Text(
                        activePerksText(row) ?: "–",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (row.active) scheme.onSurface else adminMutedColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(weights[2]).padding(end = 8.dp),
                    )
                    NumberCell(
                        if (row.credit >= 0.5) creditText(row.credit, env.currency) else "–",
                        row.credit < 0.5,
                        Modifier.weight(weights[3]),
                    )
                    UpcomingCell(row, Modifier.weight(weights[4]))
                }
                if (!last) HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = scheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}

// ---------- Phone layout ----------

@Composable
internal fun PhoneLayout(data: BenefitsOverview, env: PageEnv, initial: PhoneScreen = PhoneScreen.OVERVIEW) =
    OnPageBackground { PhoneContent(data, env, initial) }

@Composable
private fun PhoneContent(data: BenefitsOverview, env: PageEnv, initial: PhoneScreen) {
    var screen by rememberSaveable { mutableStateOf(initial) }
    var filter by rememberSaveable { mutableStateOf(BenefitsFilter.ACTIVE) }
    var query by rememberSaveable { mutableStateOf("") }
    val motion = adminMotionOn()
    // Back clears the search first, then returns to the overview.
    PlatformBackHandler(enabled = screen == PhoneScreen.LIST) {
        if (query.isNotEmpty()) query = "" else screen = PhoneScreen.OVERVIEW
    }
    AnimatedContent(
        targetState = screen,
        transitionSpec = { pushPop(motion, forward = targetState == PhoneScreen.LIST) },
        label = "benefitsPhone",
        modifier = Modifier.fillMaxSize(),
    ) { current ->
        when (current) {
            PhoneScreen.OVERVIEW -> PhoneOverview(data, env) { screen = PhoneScreen.LIST }
            PhoneScreen.LIST -> PhoneList(data, env, filter, { filter = it }, query, { query = it }) { screen = PhoneScreen.OVERVIEW }
        }
    }
}

@Composable
private fun PhoneOverview(data: BenefitsOverview, env: PageEnv, onShowList: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = stringResource(Res.string.benefits_title),
            subtitle = env.dateText,
            actions = {
                AdminHeaderAction(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(Res.string.benefits_overview_info_button), env.onOpenHelp)
            },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = adminListPadding(horizontal = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "active") {
                GlassCard(Modifier.fillMaxWidth().adminEntrance(0)) {
                    Column(Modifier.padding(18.dp)) {
                        AdminCardTitle(stringResource(Res.string.benefits_active_title))
                        Text(
                            stringResource(Res.string.benefits_active_count, data.activeCount, data.rows.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        ShareBar(data.activeCount, data.rows.size, Modifier.padding(top = 10.dp).fillMaxWidth())
                        Row(Modifier.padding(top = 16.dp)) {
                            Figure(data.active.entries.toDouble(), stringResource(Res.string.benefits_free_entries), Modifier.weight(1f), plus = data.active.companions, big = false)
                            Figure(data.all.credit, stringResource(Res.string.benefits_credits_available), Modifier.weight(1f), suffix = env.currency, big = false)
                        }
                        Row(Modifier.padding(top = 14.dp)) {
                            Figure(data.active.discounted.toDouble(), stringResource(Res.string.benefits_with_discount), Modifier.weight(1f), big = false)
                            Figure(data.active.extraordinary.toDouble(), stringResource(Res.string.benefits_extraordinary), Modifier.weight(1f), big = false)
                        }
                        Row(Modifier.padding(top = 14.dp)) {
                            Figure(data.all.futureEntries.toDouble(), stringResource(Res.string.benefits_future_entries), Modifier.weight(1f), plus = data.all.futureCompanions, big = false)
                        }
                    }
                }
            }
            item(key = "upcoming") {
                GlassCard(Modifier.fillMaxWidth().adminEntrance(1)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminCardTitle(stringResource(Res.string.benefits_upcoming_title))
                        UpcomingByRank(data)
                    }
                }
            }
            item(key = "ranks") {
                GlassCard(Modifier.fillMaxWidth().adminEntrance(2)) {
                    Column(Modifier.padding(vertical = 14.dp)) {
                        AdminCardTitle(stringResource(Res.string.benefits_by_rank), Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
                        data.groups.forEach { group -> PhoneRankLine(group, env) }
                    }
                }
            }
            item(key = "show-list") {
                Surface(
                    onClick = onShowList,
                    shape = AdminShapes.pill,
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                    modifier = Modifier.fillMaxWidth().height(52.dp).adminEntrance(3),
                ) {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Text(stringResource(Res.string.benefits_show_volunteers), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneRankLine(group: RankGroup, env: PageEnv) {
    val t = group.totals
    val scheme = MaterialTheme.colorScheme
    val details = buildList {
        if (t.entries > 0 || t.companions > 0) {
            val entries = if (t.entries == 1) stringResource(Res.string.benefits_entries_one) else stringResource(Res.string.benefits_entries_many, t.entries)
            add(if (t.companions > 0) "$entries +${t.companions}" else entries)
        }
        if (t.discounted > 0) add(stringResource(Res.string.benefits_with_discount_count, t.discounted))
        if (t.credit >= 0.5) add(creditText(t.credit, env.currency))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        RankDot(group.rank)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (group.rank == null) stringResource(Res.string.benefits_no_benefit) else rankLabel(group.rank),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (group.rank == null) scheme.onSurfaceVariant else scheme.onSurface,
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2)
            }
        }
        Text(groupedNumber(t.volunteers.toLong()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PhoneList(
    data: BenefitsOverview,
    env: PageEnv,
    filter: BenefitsFilter,
    onFilter: (BenefitsFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
) {
    val motion = adminMotionOn()
    val rows = remember(data, filter, query) { filteredRows(data, filter, query) }
    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = stringResource(Res.string.benefits_volunteers_title),
            onBack = onBack,
            backDescription = stringResource(Res.string.benefits_back),
            below = {
                Row(Modifier.fillMaxWidth().adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    filterOptions(data).forEach { option ->
                        AdminFilterPill(option.label, selected = option.filter == filter, onClick = { onFilter(option.filter) }, count = option.count)
                    }
                }
                PillSearchField(query, onQuery, stringResource(Res.string.benefits_search), Modifier.fillMaxWidth(), height = AdminPhoneControlHeight)
            },
        )
        if (rows.isEmpty()) {
            AdminEmptyState(stringResource(Res.string.benefits_list_empty), Modifier.padding(12.dp).adminEntrance(0, filter))
            return@Column
        }
        val entrance = rememberAdminEntrance(filter)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = adminListPadding(horizontal = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
        ) {
            itemsIndexed(rows, key = { _, row -> "v-" + row.volunteer.id }) { index, row ->
                PhoneVolunteerRow(
                    row,
                    env,
                    Modifier.then(
                        if (motion) Modifier.animateItem() else Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
                    ).adminEntrance(index, filter, entrance),
                )
            }
        }
    }
}

@Composable
private fun PhoneVolunteerRow(row: VolunteerBenefitsRow, env: PageEnv, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val upcoming = row.upcoming.firstOrNull()?.let { stringResource(Res.string.benefits_upcoming_line, upcomingText(it)) }
    val perks = activePerksText(row)
    AdminRowCard(modifier, onClick = env.onOpenVolunteer?.let { open -> { open(row.volunteer) } }) {
        RankDot(row.rank, 10.dp)
        Column(Modifier.weight(1f)) {
            Text(
                row.volunteer.fullName.ifBlank { row.volunteer.email },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val line = listOfNotNull(perks, upcoming).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (row.credit >= 0.5) {
            Text(creditText(row.credit, env.currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

// ---------- À venir ----------

/** "Galaxie le 31 déc.": a new benefit and the evening it starts. */
@Composable
private fun upcomingText(upcoming: UpcomingBenefit): String {
    val today = LocalDateTime.now().toLocalDate()
    val pattern = if (upcoming.day.year == today.year) "d MMM" else "d MMM yyyy"
    return stringResource(Res.string.benefits_upcoming_on, rankLabel(upcoming.rank), upcoming.day.format(DateTimeFormatter.ofPattern(pattern, BenefitsLocale.current)))
}

/** One line per rank someone will reach, with how many will. */
@Composable
private fun UpcomingByRank(data: BenefitsOverview) {
    val ranks = BenefitsOverview.RankOrder.filter { (data.upcomingByRank[it] ?: 0) > 0 }
    if (ranks.isEmpty()) {
        Text(stringResource(Res.string.benefits_upcoming_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ranks.forEach { rank ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankDot(rank)
                Spacer(Modifier.width(10.dp))
                Text(rankLabel(rank), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(groupedNumber((data.upcomingByRank[rank] ?: 0).toLong()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The soonest new benefit of a volunteer, "+n" when more follow. */
@Composable
private fun UpcomingCell(row: VolunteerBenefitsRow, modifier: Modifier) {
    val first = row.upcoming.firstOrNull()
    if (first == null) {
        NumberCell("–", true, modifier)
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        RankDot(first.rank, 8.dp)
        Spacer(Modifier.width(8.dp))
        Text(upcomingText(first), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (row.upcoming.size > 1) {
            Text(" +${row.upcoming.size - 1}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
