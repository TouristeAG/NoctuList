package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.PosDashboardSnapshot
import com.eventmanager.app.data.utils.PosDashboardStats
import com.eventmanager.app.data.utils.VolunteerDashboardSnapshot
import com.eventmanager.app.data.utils.VolunteerDashboardStats
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.*
import com.eventmanager.app.ui.screens.shifts.GlassCard
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.screens.shifts.MainSwitch
import com.eventmanager.app.ui.screens.shifts.PillPicker
import com.eventmanager.app.ui.screens.shifts.fadeThrough
import com.eventmanager.app.ui.screens.shifts.rowHighlight
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The sections of the statistics switch, in switch order. A new section needs an entry here, its
 * rule in [visibleSections] and its chapters in [chapters]; the switch, the phone layout and the
 * enlarged chart follow by themselves.
 */
internal enum class StatsSection(val label: StringResource) {
    Volunteers(Res.string.stats_section_volunteers),
    GuestList(Res.string.dashboard_guest_list),
    Entries(Res.string.stats_section_entries),
    Pos(Res.string.stats_section_pos),
}

/** The sections this org can see: POS only when the POS space is on, Entries only with the entries record (Firebase). */
internal fun visibleSections(showPos: Boolean, showEntries: Boolean = false): List<StatsSection> =
    StatsSection.entries.filter { section ->
        when (section) {
            StatsSection.Pos -> showPos
            StatsSection.Entries -> showEntries
            StatsSection.Volunteers, StatsSection.GuestList -> true
        }
    }

private fun periodLabel(period: TimePeriod): StringResource = when (period) {
    TimePeriod.ONE_WEEK -> Res.string.dashboard_period_one_week
    TimePeriod.TWO_WEEKS -> Res.string.dashboard_period_two_weeks
    TimePeriod.ONE_MONTH -> Res.string.dashboard_period_one_month
    TimePeriod.SIX_MONTHS -> Res.string.dashboard_period_six_months
    TimePeriod.ONE_YEAR -> Res.string.dashboard_period_one_year
    TimePeriod.MAX -> Res.string.dashboard_period_max
}

internal class StatsInput(
    val guests: List<Guest>,
    val volunteers: List<Volunteer>,
    val jobs: List<Job>,
    val venues: List<VenueEntity>,
    val configs: List<JobTypeConfig>,
    val transfers: List<AccountTransfer>,
    val salesItems: List<SalesSheetItem>,
    val offsetHours: Int,
    val currency: String,
)

private class StatsResult(
    val period: TimePeriod,
    val now: Long,
    val volunteers: VolunteerDashboardSnapshot,
    val pos: PosDashboardSnapshot,
)

private class Opened(val section: StatsSection, val chapter: Int, val stat: OpenedStat)

internal class Chapter(val title: StringResource, val charts: @Composable () -> Unit)

/**
 * Every statistic of the app, by section, with one period for all of them. [compact] is the phone
 * form: full width section switch, period chips that scroll sideways, one chart per row and the
 * enlarged chart on the whole screen. [loadEntries] reads the entries record of a range of nights
 * ("yyyy-MM-dd", both included); null (Sheets orgs) hides the Entries section.
 */
@Composable
internal fun StatisticsPage(
    input: StatsInput,
    showPos: Boolean,
    settings: SettingsManager,
    padding: Dp,
    initialSection: StatsSection = StatsSection.Volunteers,
    compact: Boolean = false,
    loadEntries: (suspend (String, String) -> List<EntryRecord>)? = null,
) {
    val motion = adminMotionOn()
    var period by remember {
        mutableStateOf(TimePeriod.entries.firstOrNull { it.name == settings.getSelectedGraphTimePeriod() } ?: TimePeriod.ONE_MONTH)
    }
    var picked by remember { mutableStateOf(initialSection) }
    val sections = visibleSections(showPos, showEntries = loadEntries != null)
    val section = if (picked in sections) picked else sections.first()
    val result by produceState<StatsResult?>(null, input, period, showPos) {
        value = withContext(Dispatchers.Default) { computeStats(input, period, showPos) }
    }
    // The entries of the period, read again when the period, the night or the list changes; the last figures stay meanwhile.
    val night = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = input.offsetHours)
    val entries by produceState<EntriesLoad>(EntriesLoad.Loading, loadEntries, period, night, input) {
        val load = loadEntries ?: return@produceState
        val from = entriesFromDay(period, night)
        value = try {
            val list = load(from.toString(), night.toString())
            EntriesLoad.Ready(withContext(Dispatchers.Default) { computeEntriesStats(list, input.guests, GuestListDefaultZoneId, from, night) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EntriesLoad.Failed
        }
    }

    var opened by remember { mutableStateOf<Opened?>(null) }
    val pickPeriod = { it: TimePeriod ->
        period = it
        settings.saveSelectedGraphTimePeriod(it.name)
    }
    val periodPicker: @Composable (Dp) -> Unit = { room ->
        if (compact) {
            PeriodChips(period, pickPeriod)
        } else if (room >= 600.dp) {
            MainSwitch(TimePeriod.entries.map { it to stringResource(periodLabel(it)) }, period, pickPeriod, segmentWidth = 98.dp, height = 42.dp)
        } else {
            PillPicker("", stringResource(periodLabel(period)), TimePeriod.entries, { stringResource(periodLabel(it)) }, pickPeriod, Modifier.width(170.dp))
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (compact) {
            Column(Modifier.fillMaxWidth().riseIn(0), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MainSwitch(
                    sections.map { it to stringResource(it.label) },
                    section,
                    { picked = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = padding),
                    segmentWidth = null,
                    height = 42.dp,
                )
                PeriodChips(period, pickPeriod, Modifier.padding(horizontal = padding))
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = padding).riseIn(0)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    MainSwitch(
                        sections.map { it to stringResource(it.label) },
                        section,
                        { picked = it },
                        segmentWidth = 124.dp,
                        height = 42.dp,
                    )
                    periodPicker(this@BoxWithConstraints.maxWidth - (124.dp * sections.size + 28.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(section, transitionSpec = { fadeThrough(motion) }, modifier = Modifier.weight(1f), label = "statsSection") { shown ->
            val ready = result
            if (ready == null) {
                Box(Modifier.fillMaxSize().padding(horizontal = padding)) { GraphLoadingPlaceholder(isPhone = compact, cardCount = 2) }
            } else {
                CompositionLocalProvider(LocalStatsLook provides remember(motion) { StatsLook(motion) }) {
                    Chapters(chapters(shown, input, ready, entries, compact), padding, compact) { chapter, stat -> opened = Opened(shown, chapter, stat) }
                }
            }
        }
    }

    val zoom = opened
    val ready = result
    if (zoom != null && ready != null) {
        StatZoom(zoom.stat, periodPicker, onClosed = { opened = null }, fullScreen = compact) {
            chapters(zoom.section, input, ready, entries, compact).getOrNull(zoom.chapter)?.charts?.invoke()
        }
    }
}

private fun computeStats(input: StatsInput, period: TimePeriod, showPos: Boolean): StatsResult {
    val now = System.currentTimeMillis()
    val step = PosDashboardStats.aggregationPeriodMs(period.days)
    return StatsResult(
        period = period,
        now = now,
        volunteers = VolunteerDashboardStats.build(
            volunteers = input.volunteers,
            jobs = input.jobs,
            guests = input.guests,
            jobTypeConfigs = input.configs,
            startTime = PosDashboardStats.periodStart(now = now, periodDays = period.days, earliestEventMs = input.jobs.minOfOrNull { it.date }),
            endTime = now,
            aggregationMs = step,
            now = now,
            offsetHours = input.offsetHours,
        ),
        pos = if (!showPos) PosDashboardSnapshot.EMPTY else PosDashboardStats.build(
            transfers = input.transfers,
            salesItems = input.salesItems,
            startTime = PosDashboardStats.periodStart(now = now, periodDays = period.days, earliestEventMs = input.transfers.minOfOrNull { it.createdAt }),
            endTime = now,
            aggregationMs = step,
            offsetHours = input.offsetHours,
        ),
    )
}

/** The same charts as the classic dashboard, none left out. [isPhone] gives the charts their phone size. */
private fun chapters(section: StatsSection, input: StatsInput, stats: StatsResult, entries: EntriesLoad, isPhone: Boolean): List<Chapter> {
    val period = stats.period
    val now = stats.now
    return when (section) {
        StatsSection.Volunteers -> listOf(
            Chapter(Res.string.stats_category_toc_activity) {
                ActiveVolunteersGraph(volunteers = input.volunteers, jobs = input.jobs, timePeriod = period, isPhone = isPhone)
                VolunteerActivityExtraGraphs(stats = stats.volunteers, isPhone = isPhone)
            },
            Chapter(Res.string.stats_category_toc_shifts) {
                ShiftStatisticsGraph(jobs = input.jobs, venues = input.venues, timePeriod = period, isPhone = isPhone)
                VolunteerShiftDetailGraphs(stats = stats.volunteers, timePeriod = period, isPhone = isPhone, now = now)
            },
            Chapter(Res.string.stats_category_toc_ranks) {
                VolunteerRankGraphs(stats = stats.volunteers, timePeriod = period, isPhone = isPhone, now = now)
                FreeDrinksGraph(volunteers = input.volunteers, jobs = input.jobs, jobTypeConfigs = input.configs, timePeriod = period, isPhone = isPhone)
            },
            Chapter(Res.string.stats_category_toc_profile) {
                GenderParityGraph(volunteers = input.volunteers, jobs = input.jobs, isPhone = isPhone)
                AgeDistributionGraph(volunteers = input.volunteers, jobs = input.jobs, isPhone = isPhone)
            },
        )
        StatsSection.GuestList -> listOf(
            Chapter(Res.string.stats_category_guest_list) {
                GuestListStatisticsGraph(guests = input.guests, volunteers = input.volunteers, jobs = input.jobs, jobTypeConfigs = input.configs, timePeriod = period, isPhone = isPhone)
                GuestListExtraGraphs(stats = stats.volunteers, isPhone = isPhone)
            },
        )
        StatsSection.Entries -> entriesChapters(entries, isPhone, now)
        StatsSection.Pos -> listOf(
            Chapter(Res.string.dashboard_credits_used) { PosSalesGraphs(stats = stats.pos, timePeriod = period, isPhone = isPhone, now = now) },
            Chapter(Res.string.pos_stats_credits_granted) { PosCreditsGraphs(stats = stats.pos, timePeriod = period, isPhone = isPhone, now = now) },
            Chapter(Res.string.stats_category_toc_mix) { PosMixGraphs(stats = stats.pos, isPhone = isPhone, currencyCode = input.currency) },
            Chapter(Res.string.stats_category_toc_customers) { PosCustomerGraphs(stats = stats.pos, isPhone = isPhone, currencyCode = input.currency) },
        )
    }
}

@Composable
private fun Chapters(chapters: List<Chapter>, padding: Dp, compact: Boolean, onOpen: (Int, OpenedStat) -> Unit) {
    val scroll = remember { ScrollState(0) }
    val scope = rememberCoroutineScope()
    val motion = adminMotionOn()
    val tops = remember { mutableStateMapOf<Int, Int>() }
    val goTo = { i: Int ->
        val top = tops[i] ?: 0
        scope.launch { if (motion) scroll.animateScrollTo(top) else scroll.scrollTo(top) }
        Unit
    }
    Column(Modifier.fillMaxSize()) {
        if (chapters.size > 1 && compact) {
            val current = if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue) chapters.lastIndex
            else chapters.indices.lastOrNull { (tops[it] ?: Int.MAX_VALUE) <= scroll.value + 40 } ?: 0
            // "Aller à" and one pill per chapter, in a row that scrolls sideways.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = padding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.dashboard_go_to), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                chapters.forEachIndexed { i, chapter ->
                    AdminFilterPill(stringResource(chapter.title), selected = i == current, onClick = { goTo(i) }, height = 36.dp)
                }
            }
            Spacer(Modifier.height(12.dp))
        } else if (chapters.size > 1) {
            GlassCard(Modifier.padding(horizontal = padding), shape = CircleShape) {
                val current = if (scroll.maxValue > 0 && scroll.value >= scroll.maxValue) chapters.lastIndex
                else chapters.indices.lastOrNull { (tops[it] ?: Int.MAX_VALUE) <= scroll.value + 40 } ?: 0
                Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    chapters.forEachIndexed { i, chapter ->
                        Box(
                            Modifier.height(34.dp).rowHighlight(i == current, CircleShape) { goTo(i) }.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(chapter.title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = padding)) {
            chapters.forEachIndexed { i, chapter ->
                key(chapter.title.key) {
                    Column(
                        Modifier.fillMaxWidth().onPlaced { tops[i] = it.positionInParent().y.toInt() }.padding(bottom = 26.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (chapters.size > 1) {
                            GlassCard(shape = CircleShape) {
                                Text(
                                    stringResource(chapter.title),
                                    Modifier.padding(horizontal = 18.dp, vertical = 8.dp).semantics { heading() },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        CompositionLocalProvider(LocalStatsOpen provides { onOpen(i, it) }) { CardGrid(maxColumns = if (compact) 1 else 3, content = chapter.charts) }
                    }
                }
            }
            // Ends above the QR button at the bottom left.
            Spacer(Modifier.height(com.eventmanager.app.ui.components.admin.LocalAdminBottomInset.current))
        }
    }
}

/** Cards in as many columns as fit, [maxColumns] at most; each goes to the shortest column, so uneven heights leave no holes. */
@Composable
internal fun CardGrid(minColumn: Dp = 400.dp, gap: Dp = 10.dp, maxColumns: Int = 3, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val space = gap.roundToPx()
        // The chart cards keep a small margin of their own; the grid is widened by it so they line up with the page.
        val edge = 4.dp.roundToPx()
        val total = constraints.maxWidth + 2 * edge
        val fitting = ((total + space) / (minColumn.roundToPx() + space)).coerceIn(1, maxColumns.coerceAtLeast(1))
        // Four cards read better two by two than three and one.
        val columns = if (measurables.size == 4) minOf(fitting, 2) else fitting.coerceAtMost(measurables.size.coerceAtLeast(1))
        val width = (total - space * (columns - 1)) / columns
        val rowGap = space + 2 * edge
        val heights = IntArray(columns)
        val placed = measurables.map { measurable ->
            val card = measurable.measure(Constraints(minWidth = width, maxWidth = width))
            val column = heights.indices.minBy { heights[it] }
            val y = heights[column]
            if (card.height > 0) heights[column] = y + card.height + rowGap
            Triple(card, column * (width + space) - edge, y)
        }
        layout(constraints.maxWidth, ((heights.maxOrNull() ?: 0) - rowGap).coerceAtLeast(0)) {
            placed.forEach { (card, x, y) -> card.place(x, y) }
        }
    }
}

/** The six periods as pills in a row that scrolls sideways: the phone period picker. */
@Composable
private fun PeriodChips(period: TimePeriod, onPick: (TimePeriod) -> Unit, modifier: Modifier = Modifier) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).then(modifier),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimePeriod.entries.forEach { option ->
            AdminFilterPill(stringResource(periodLabel(option)), selected = option == period, onClick = { onPick(option) }, height = 36.dp)
        }
    }
}
