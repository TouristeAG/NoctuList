package com.eventmanager.app.ui.screens.benefits

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
    val motion = remember(settings, refreshNonce) { settings.isPageAnimationsEnabled() }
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
    CompositionLocalProvider(LocalBenefitsMotion provides motion) {
        androidx.compose.runtime.key(languageTag) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val data = overview
                AnimatedVisibility(
                    visible = data != null,
                    enter = if (motion) fadeIn(tween(220)) else androidx.compose.animation.EnterTransition.None,
                    exit = fadeOut(tween(0)),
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

@Composable
private fun filterOptions(data: BenefitsOverview): List<Pair<BenefitsFilter, String>> = listOf(
    BenefitsFilter.ACTIVE to "${stringResource(Res.string.benefits_filter_active)} ${data.activeCount}",
    BenefitsFilter.UPCOMING to "${stringResource(Res.string.benefits_upcoming_title)} ${data.withFutureCount}",
    BenefitsFilter.WITHOUT to "${stringResource(Res.string.benefits_no_benefit)} ${data.withoutCount}",
    BenefitsFilter.ALL to "${stringResource(Res.string.benefits_filter_all)} ${data.rows.size}",
)

private fun filteredRows(data: BenefitsOverview, filter: BenefitsFilter, query: String): List<VolunteerBenefitsRow> {
    val q = query.trim().lowercase()
    val collator = Collator.getInstance(BenefitsLocale.current).apply { strength = Collator.SECONDARY }
    return data.rows
        .filter {
            when (filter) {
                BenefitsFilter.ACTIVE -> it.active
                BenefitsFilter.UPCOMING -> it.hasFuture
                BenefitsFilter.WITHOUT -> !it.active
                BenefitsFilter.ALL -> true
            }
        }
        .filter {
            q.isEmpty() || it.volunteer.name.lowercase().contains(q) ||
                it.volunteer.email.lowercase().contains(q) ||
                it.volunteer.lastNameAbbreviation.lowercase().contains(q)
        }
        .sortedWith(compareBy(collator) { it.volunteer.name.trim() })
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
    val motion = LocalBenefitsMotion.current
    val horizontal = if (width < 900.dp) 20.dp else 32.dp
    val pinnedHeader = scrollBehavior == SettingsManager.HEADER_PINNED
    val stickyFilters = scrollBehavior != SettingsManager.FULL_SCROLL
    val tablet = width < SideBySideMinWidth

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pinnedHeader) {
            BenefitsHeader(env.dateText, env.onOpenHelp, compact = false, modifier = Modifier.widthIn(max = MaxContentWidth).padding(horizontal = horizontal).padding(top = 24.dp, bottom = 8.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = if (pinnedHeader) 8.dp else 24.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val section = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = horizontal)
            if (!pinnedHeader) {
                item(key = "header") { BenefitsHeader(env.dateText, env.onOpenHelp, compact = false, modifier = section.entrance(0)) }
            }
            item(key = "overview") {
                Box(section.padding(top = 18.dp).entrance(1)) { OverviewCards(data, env, sideBySide = !tablet) }
            }
            item(key = "ranks") {
                Box(section.padding(top = 18.dp).entrance(2)) { RankTable(data, env) }
            }
            item(key = "list-title") {
                Row(section.padding(top = 30.dp, bottom = 10.dp).entrance(3), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(Res.string.benefits_volunteers_title))
                }
            }
            if (stickyFilters) {
                stickyHeader(key = "filters") { FilterBar(data, filter, { filter = it }, query, { query = it }, section, tablet) }
            } else {
                item(key = "filters") { FilterBar(data, filter, { filter = it }, query, { query = it }, section, tablet) }
            }
            item(key = "list-head") { VolunteerTableHead(section, tablet) }
            if (rows.isEmpty()) {
                item(key = "list-empty") {
                    Box(section) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(Res.string.benefits_list_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                }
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
                    ),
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
        PillTabs(filterOptions(data), filter, onFilter, segmentWidth = if (tablet) 116.dp else 140.dp)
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
                SectionTitle(
                    stringResource(Res.string.benefits_active_title),
                    trailing = stringResource(Res.string.benefits_active_count, data.activeCount, data.rows.size),
                )
                ShareBar(data.activeCount, data.rows.size, Modifier.padding(top = 12.dp).fillMaxWidth())
                Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Figure(data.active.entries.toDouble(), stringResource(Res.string.benefits_free_entries), Modifier.weight(1f), plus = data.active.companions)
                    Figure(data.all.credit, stringResource(Res.string.benefits_credits_available), Modifier.weight(1.2f), suffix = env.currency)
                    Figure(data.active.discounted.toDouble(), stringResource(Res.string.benefits_with_discount), Modifier.weight(1f))
                    Figure(data.active.extraordinary.toDouble(), stringResource(Res.string.benefits_extraordinary), Modifier.weight(1f))
                }
            }
        }
    }
    val upcoming = @Composable { modifier: Modifier ->
        GlassCard(modifier) {
            Column(Modifier.padding(22.dp)) {
                SectionTitle(stringResource(Res.string.benefits_upcoming_title))
                Spacer(Modifier.height(if (sideBySide) 38.dp else 16.dp))
                Figure(data.all.futureEntries.toDouble(), stringResource(Res.string.benefits_future_entries), plus = data.all.futureCompanions)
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
            SectionTitle(stringResource(Res.string.benefits_by_rank), modifier = Modifier.padding(horizontal = 22.dp))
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
                RankTableRow(group, env, muted = group.rank == null)
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            RankTableRow(RankGroup(null, data.all), env, total = true)
        }
    }
}

@Composable
private fun RankTableRow(group: RankGroup, env: PageEnv, muted: Boolean = false, total: Boolean = false) {
    val t = group.totals
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .rowHighlight(onClick = null)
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
        CountPlus(t.futureEntries, t.futureCompanions, Modifier.weight(RankWeights[5]), fontWeight = if (total) FontWeight.SemiBold else FontWeight.Medium)
    }
}

// ---------- Volunteer table ----------

private fun volunteerWeights(tablet: Boolean) =
    if (tablet) floatArrayOf(2f, 1.1f, 2.3f, 1f, 0.9f) else floatArrayOf(2.2f, 1.2f, 2.6f, 1f, 1f)

@Composable
private fun VolunteerTableHead(modifier: Modifier, tablet: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val weights = volunteerWeights(tablet)
    Box(modifier) {
        Surface(
            color = scheme.surface.copy(alpha = 0.9f),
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
        Surface(color = scheme.surface.copy(alpha = 0.9f), shape = shape, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .rowHighlight(onClick = env.onOpenVolunteer?.let { open -> { open(row.volunteer) } })
                        .heightIn(min = if (tablet) 56.dp else 50.dp)
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.volunteer.name.ifBlank { row.volunteer.email },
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
                            Text("–", color = mutedColor())
                        }
                    }
                    Text(
                        activePerksText(row) ?: "–",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (row.active) scheme.onSurface else mutedColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(weights[2]).padding(end = 8.dp),
                    )
                    NumberCell(
                        if (row.credit >= 0.5) creditText(row.credit, env.currency) else "–",
                        row.credit < 0.5,
                        Modifier.weight(weights[3]),
                    )
                    if (row.hasFuture) CountPlus(row.futureEntries, row.futureCompanions, Modifier.weight(weights[4]))
                    else NumberCell("–", true, Modifier.weight(weights[4]))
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
    val motion = LocalBenefitsMotion.current
    PlatformBackHandler(enabled = screen == PhoneScreen.LIST) { screen = PhoneScreen.OVERVIEW }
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
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column(Modifier.entrance(0)) {
                BenefitsHeader("", env.onOpenHelp, compact = true)
                Text(env.dateText, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        item(key = "active") {
            GlassCard(Modifier.fillMaxWidth().entrance(1)) {
                Column(Modifier.padding(18.dp)) {
                    Text(stringResource(Res.string.benefits_active_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                }
            }
        }
        item(key = "upcoming") {
            GlassCard(Modifier.fillMaxWidth().entrance(2)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.benefits_upcoming_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Figure(data.all.futureEntries.toDouble(), stringResource(Res.string.benefits_future_entries), plus = data.all.futureCompanions, big = false)
                }
            }
        }
        item(key = "ranks") {
            GlassCard(Modifier.fillMaxWidth().entrance(3)) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Text(
                        stringResource(Res.string.benefits_by_rank),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                    data.groups.forEach { group -> PhoneRankLine(group, env) }
                }
            }
        }
        item(key = "show-list") {
            Surface(
                onClick = onShowList,
                shape = RoundedCornerShape(50),
                color = scheme.primary,
                contentColor = scheme.onPrimary,
                modifier = Modifier.fillMaxWidth().height(52.dp).entrance(4),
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
    val scheme = MaterialTheme.colorScheme
    val motion = LocalBenefitsMotion.current
    val rows = remember(data, filter, query) { filteredRows(data, filter, query) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.benefits_back))
            }
            Text(stringResource(Res.string.benefits_volunteers_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filterOptions(data).forEach { (value, label) -> FilterChipPill(label, value == filter) { onFilter(value) } }
        }
        PillSearchField(query, onQuery, stringResource(Res.string.benefits_search), Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        ) {
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Text(stringResource(Res.string.benefits_list_empty), color = scheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                }
            }
            itemsIndexed(rows, key = { _, row -> "v-" + row.volunteer.id }) { index, row ->
                val first = index == 0
                val last = index == rows.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (first) 20.dp else 0.dp, topEnd = if (first) 20.dp else 0.dp,
                    bottomStart = if (last) 20.dp else 0.dp, bottomEnd = if (last) 20.dp else 0.dp,
                )
                Surface(
                    color = scheme.surface.copy(alpha = 0.9f),
                    shape = shape,
                    modifier = Modifier.fillMaxWidth().then(
                        if (motion) Modifier.animateItem() else Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
                    ),
                ) {
                    Column {
                        PhoneVolunteerRow(row, env)
                        if (!last) HorizontalDivider(Modifier.padding(start = 38.dp, end = 16.dp), color = scheme.outlineVariant.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneVolunteerRow(row: VolunteerBenefitsRow, env: PageEnv) {
    val scheme = MaterialTheme.colorScheme
    val upcoming = if (row.hasFuture) {
        val n = row.futureEntries
        val entries = if (n == 1) stringResource(Res.string.benefits_entries_one) else stringResource(Res.string.benefits_entries_many, n)
        stringResource(Res.string.benefits_upcoming_line, entries + if (row.futureCompanions > 0) " +${row.futureCompanions}" else "")
    } else null
    val perks = activePerksText(row)
    Row(
        Modifier
            .fillMaxWidth()
            .rowHighlight(onClick = env.onOpenVolunteer?.let { open -> { open(row.volunteer) } })
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankDot(row.rank, 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.volunteer.name.ifBlank { row.volunteer.email },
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
            Text(
                creditText(row.credit, env.currency),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
