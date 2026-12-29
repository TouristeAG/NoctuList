package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.utils.GuestListOccupancy
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import java.lang.ThreadLocal as JavaThreadLocal
import kotlin.math.round
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import com.eventmanager.app.ui.utils.isTablet
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.eventmanager.app.data.sync.settingsManagerFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import com.eventmanager.app.platform.PlatformContext

data class InteractionState(
    val isPressed: Boolean = false,
    val xPosition: Float = 0f,
    val hoveredPointIndex: Int = -1,
    val hoveredValue: Float = 0f,
    val hoveredLabel: String = ""
)

/** Stable holder so [pointerInput] coroutines never capture stale lambda classes after recomposition. */
private class CallbackRef<T>(initial: T) {
    var value: T = initial
}

@Composable
private fun <T> rememberCallbackRef(callback: T): CallbackRef<T> {
    val ref = remember { CallbackRef(callback) }
    SideEffect { ref.value = callback }
    return ref
}

internal data class AsyncGraphData<T>(
    val loading: Boolean,
    val value: T,
)

/**
 * Yields the first frame, then optionally staggers composition so Canvas/graph work
 * does not land on the UI thread in one burst.
 */
@Composable
internal fun DeferredGraph(
    delayMs: Long = 0L,
    isPhone: Boolean = true,
    placeholderCount: Int = 1,
    content: @Composable () -> Unit
) {
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        yield()
        if (delayMs > 0) delay(delayMs)
        isLoaded = true
    }

    if (isLoaded) {
        content()
    } else {
        GraphLoadingPlaceholder(isPhone = isPhone, cardCount = placeholderCount)
    }
}

@Composable
internal fun GraphLoadingPlaceholder(
    isPhone: Boolean,
    modifier: Modifier = Modifier,
    cardCount: Int = 1,
) {
    // The enlarged view shows one statistic, so the others must not leave a card while they load.
    if (LocalStatsLook.current?.focus != null) return
    val motion = adminMotionOn()
    val pulse = rememberInfiniteTransition(label = "graphLoadingPulse")
    val alpha by pulse.animateFloat(
        initialValue = if (motion) 0.4f else 0.65f,
        targetValue = if (motion) 0.9f else 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "graphLoadingAlpha",
    )
    val height = if (isPhone) 200.dp else 250.dp
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(cardCount.coerceAtLeast(1)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = if (isPhone) 4.dp else 8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(alpha),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(if (isPhone) 28.dp else 32.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = stringResource(Res.string.stats_graphs_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsGraphsPanel(
    platformContext: PlatformContext,
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    isPhone: Boolean,
    accountTransfers: List<AccountTransfer> = emptyList(),
    salesSheetItems: List<SalesSheetItem> = emptyList(),
    /** False when the POS space is off: the whole POS section is left out. */
    showPos: Boolean = true,
    modifier: Modifier = Modifier
) {
    val settingsManager = remember(platformContext) { com.eventmanager.app.data.sync.settingsManagerFor(platformContext) }
    
    // Load saved time period or default to ONE_MONTH
    val savedPeriodName = remember { settingsManager.getSelectedGraphTimePeriod() }
    val savedPeriod = remember { 
        try {
            TimePeriod.valueOf(savedPeriodName)
        } catch (e: Exception) {
            TimePeriod.ONE_MONTH
        }
    }
    
    var selectedPeriod by remember { mutableStateOf(savedPeriod) }
    
    // Save time period whenever it changes
    LaunchedEffect(selectedPeriod) {
        settingsManager.saveSelectedGraphTimePeriod(selectedPeriod.name)
    }

    Column(
        modifier = modifier
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with title
        Text(
            text = stringResource(Res.string.stats_and_graphs),
            style = if (isPhone) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = if (isPhone) 4.dp else 8.dp)
        )

        // Time Period Selector
        TimePeriodSelector(
            selectedPeriod = selectedPeriod,
            onPeriodSelected = { selectedPeriod = it },
            isPhone = isPhone
        )

        val currencyCode = remember { settingsManager.getCurrencyCode() }
        val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
        val statsNow = remember(
            selectedPeriod,
            accountTransfers,
            salesSheetItems,
            volunteers,
            jobs,
            guests,
            jobTypeConfigs,
            offsetHours,
        ) { System.currentTimeMillis() }
        val posStatsLoad by produceState(
            initialValue = AsyncGraphData(
                loading = true,
                value = com.eventmanager.app.data.utils.PosDashboardSnapshot.EMPTY,
            ),
            accountTransfers,
            salesSheetItems,
            selectedPeriod,
            statsNow,
            offsetHours,
            showPos,
        ) {
            if (!showPos) return@produceState
            value = withContext(Dispatchers.Default) {
                val earliest = accountTransfers.minOfOrNull { it.createdAt }
                val start = com.eventmanager.app.data.utils.PosDashboardStats.periodStart(
                    now = statsNow,
                    periodDays = selectedPeriod.days,
                    earliestEventMs = earliest,
                )
                AsyncGraphData(
                    loading = false,
                    value = com.eventmanager.app.data.utils.PosDashboardStats.build(
                        transfers = accountTransfers,
                        salesItems = salesSheetItems,
                        startTime = start,
                        endTime = statsNow,
                        aggregationMs = com.eventmanager.app.data.utils.PosDashboardStats.aggregationPeriodMs(selectedPeriod.days),
                        offsetHours = offsetHours,
                    ),
                )
            }
        }
        val posStats = posStatsLoad.value
        val volunteerStatsLoad by produceState(
            initialValue = AsyncGraphData(
                loading = true,
                value = com.eventmanager.app.data.utils.VolunteerDashboardSnapshot.EMPTY,
            ),
            volunteers,
            jobs,
            guests,
            jobTypeConfigs,
            selectedPeriod,
            statsNow,
            offsetHours,
        ) {
            value = withContext(Dispatchers.Default) {
                val earliest = jobs.minOfOrNull { it.date }
                val start = com.eventmanager.app.data.utils.PosDashboardStats.periodStart(
                    now = statsNow,
                    periodDays = selectedPeriod.days,
                    earliestEventMs = earliest,
                )
                AsyncGraphData(
                    loading = false,
                    value = com.eventmanager.app.data.utils.VolunteerDashboardStats.build(
                        volunteers = volunteers,
                        jobs = jobs,
                        guests = guests,
                        jobTypeConfigs = jobTypeConfigs,
                        startTime = start,
                        endTime = statsNow,
                        aggregationMs = com.eventmanager.app.data.utils.PosDashboardStats.aggregationPeriodMs(selectedPeriod.days),
                        now = statsNow,
                        offsetHours = offsetHours,
                    ),
                )
            }
        }
        val volunteerStats = volunteerStatsLoad.value

        var expandedCategories by remember {
            mutableStateOf(
                StatsGraphCategory.entries.filter { category ->
                    settingsManager.isDashboardGraphCategoryExpanded(category.name)
                }.toSet()
            )
        }
        val volunteerSection = stringResource(Res.string.stats_section_volunteers)
        val posSection = stringResource(Res.string.stats_section_pos)
        val volunteerActivityTitle = stringResource(Res.string.stats_category_volunteer_activity)
        val volunteerShiftsTitle = stringResource(Res.string.stats_category_volunteer_shifts)
        val volunteerRanksTitle = stringResource(Res.string.stats_category_volunteer_ranks)
        val volunteerProfileTitle = stringResource(Res.string.stats_category_volunteer_profile)
        val guestListCategoryTitle = stringResource(Res.string.stats_category_guest_list)
        val posSalesTitle = stringResource(Res.string.stats_category_pos_sales)
        val posCreditsTitle = stringResource(Res.string.stats_category_pos_credits)
        val posMixCategoryTitle = stringResource(Res.string.stats_category_pos_mix)
        val posCustomersTitle = stringResource(Res.string.stats_category_pos_customers)
        val tocActivity = stringResource(Res.string.stats_category_toc_activity)
        val tocShifts = stringResource(Res.string.stats_category_toc_shifts)
        val tocRanks = stringResource(Res.string.stats_category_toc_ranks)
        val tocProfile = stringResource(Res.string.stats_category_toc_profile)
        val tocSales = stringResource(Res.string.stats_category_toc_sales)
        val tocCredits = stringResource(Res.string.stats_category_toc_credits)
        val tocMix = stringResource(Res.string.stats_category_toc_mix)
        val tocCustomers = stringResource(Res.string.stats_category_toc_customers)
        val categories = remember(
            volunteerSection,
            posSection,
            volunteerActivityTitle,
            volunteerShiftsTitle,
            volunteerRanksTitle,
            volunteerProfileTitle,
            guestListCategoryTitle,
            posSalesTitle,
            posCreditsTitle,
            posMixCategoryTitle,
            posCustomersTitle,
            tocActivity,
            tocShifts,
            tocRanks,
            tocProfile,
            tocSales,
            tocCredits,
            tocMix,
            tocCustomers,
            showPos,
        ) {
            listOf(
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.VOLUNTEERS_ACTIVITY,
                    title = volunteerActivityTitle,
                    icon = Icons.Default.Group,
                    tocTitle = tocActivity,
                    sectionTitle = volunteerSection,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.VOLUNTEERS_SHIFTS,
                    title = volunteerShiftsTitle,
                    icon = Icons.Default.Work,
                    tocTitle = tocShifts,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.VOLUNTEERS_RANKS,
                    title = volunteerRanksTitle,
                    icon = Icons.Default.MilitaryTech,
                    tocTitle = tocRanks,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.VOLUNTEERS_PROFILE,
                    title = volunteerProfileTitle,
                    icon = Icons.Default.Person,
                    tocTitle = tocProfile,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.GUEST_LIST,
                    title = guestListCategoryTitle,
                    icon = Icons.Default.People,
                    tocTitle = guestListCategoryTitle,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.POS_SALES,
                    title = posSalesTitle,
                    icon = Icons.Default.ShoppingCart,
                    tocTitle = tocSales,
                    sectionTitle = posSection,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.POS_CREDITS,
                    title = posCreditsTitle,
                    icon = Icons.Default.AccountBalanceWallet,
                    tocTitle = tocCredits,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.POS_MIX,
                    title = posMixCategoryTitle,
                    icon = Icons.Default.PieChart,
                    tocTitle = tocMix,
                ),
                StatsGraphCategoryItem(
                    id = StatsGraphCategory.POS_CUSTOMERS,
                    title = posCustomersTitle,
                    icon = Icons.Default.Repeat,
                    tocTitle = tocCustomers,
                ),
            ).filter { showPos || !it.id.isPos }
        }

        StatsGraphCategoryLayout(
            isDesktop = platformContext.isDesktop,
            categories = categories,
            expandedCategories = expandedCategories,
            onToggleCategory = { category ->
                val nowExpanded = category !in expandedCategories
                expandedCategories = if (nowExpanded) {
                    expandedCategories + category
                } else {
                    expandedCategories - category
                }
                settingsManager.setDashboardGraphCategoryExpanded(category.name, nowExpanded)
            },
            content = { category ->
                when (category) {
                    StatsGraphCategory.VOLUNTEERS_ACTIVITY -> {
                        SectionHeader(
                            title = stringResource(Res.string.active_volunteers),
                            description = stringResource(Res.string.active_volunteers_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 0L, isPhone = isPhone) {
                            ActiveVolunteersGraph(
                                volunteers = volunteers,
                                jobs = jobs,
                                timePeriod = selectedPeriod,
                                isPhone = isPhone
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        if (volunteerStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 2)
                        } else {
                            DeferredGraph(delayMs = 48L, isPhone = isPhone, placeholderCount = 2) {
                                VolunteerActivityExtraGraphs(
                                    stats = volunteerStats,
                                    isPhone = isPhone,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.VOLUNTEERS_SHIFTS -> {
                        SectionHeader(
                            title = stringResource(Res.string.shift_statistics),
                            description = stringResource(Res.string.shift_statistics_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 2) {
                            ShiftStatisticsGraph(
                                jobs = jobs,
                                venues = venues,
                                timePeriod = selectedPeriod,
                                isPhone = isPhone
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        if (volunteerStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 3)
                        } else {
                            DeferredGraph(delayMs = 48L, isPhone = isPhone, placeholderCount = 3) {
                                VolunteerShiftDetailGraphs(
                                    stats = volunteerStats,
                                    timePeriod = selectedPeriod,
                                    isPhone = isPhone,
                                    now = statsNow,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.VOLUNTEERS_RANKS -> {
                        if (volunteerStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 2)
                        } else {
                            DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 2) {
                                VolunteerRankGraphs(
                                    stats = volunteerStats,
                                    timePeriod = selectedPeriod,
                                    isPhone = isPhone,
                                    now = statsNow,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        SectionHeader(
                            title = stringResource(Res.string.free_drinks_statistics),
                            description = stringResource(Res.string.free_drinks_statistics_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 48L, isPhone = isPhone) {
                            FreeDrinksGraph(
                                volunteers = volunteers,
                                jobs = jobs,
                                jobTypeConfigs = jobTypeConfigs,
                                timePeriod = selectedPeriod,
                                isPhone = isPhone
                            )
                        }
                    }
                    StatsGraphCategory.VOLUNTEERS_PROFILE -> {
                        SectionHeader(
                            title = stringResource(Res.string.gender_parity),
                            description = stringResource(Res.string.gender_parity_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 0L, isPhone = isPhone) {
                            GenderParityGraph(
                                volunteers = volunteers,
                                jobs = jobs,
                                isPhone = isPhone
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        SectionHeader(
                            title = stringResource(Res.string.age_distribution),
                            description = stringResource(Res.string.age_distribution_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 48L, isPhone = isPhone) {
                            AgeDistributionGraph(
                                volunteers = volunteers,
                                jobs = jobs,
                                isPhone = isPhone
                            )
                        }
                    }
                    StatsGraphCategory.GUEST_LIST -> {
                        SectionHeader(
                            title = stringResource(Res.string.guest_list_statistics),
                            description = stringResource(Res.string.guest_list_statistics_description),
                            isPhone = isPhone
                        )
                        DeferredGraph(delayMs = 0L, isPhone = isPhone) {
                            GuestListStatisticsGraph(
                                volunteers = volunteers,
                                guests = guests,
                                jobs = jobs,
                                jobTypeConfigs = jobTypeConfigs,
                                timePeriod = selectedPeriod,
                                isPhone = isPhone
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        if (volunteerStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 2)
                        } else {
                            DeferredGraph(delayMs = 24L, isPhone = isPhone, placeholderCount = 2) {
                                GuestListExtraGraphs(
                                    stats = volunteerStats,
                                    isPhone = isPhone,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.POS_SALES -> {
                        if (posStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 4)
                        } else {
                            DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 4) {
                                PosSalesGraphs(
                                    stats = posStats,
                                    timePeriod = selectedPeriod,
                                    isPhone = isPhone,
                                    now = statsNow,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.POS_CREDITS -> {
                        if (posStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 5)
                        } else {
                            DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 5) {
                                PosCreditsGraphs(
                                    stats = posStats,
                                    timePeriod = selectedPeriod,
                                    isPhone = isPhone,
                                    now = statsNow,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.POS_MIX -> {
                        if (posStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 4)
                        } else {
                            DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 4) {
                                PosMixGraphs(
                                    stats = posStats,
                                    isPhone = isPhone,
                                    currencyCode = currencyCode,
                                )
                            }
                        }
                    }
                    StatsGraphCategory.POS_CUSTOMERS -> {
                        if (posStatsLoad.loading) {
                            GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 4)
                        } else {
                            DeferredGraph(delayMs = 0L, isPhone = isPhone, placeholderCount = 4) {
                                PosCustomerGraphs(
                                    stats = posStats,
                                    isPhone = isPhone,
                                    currencyCode = currencyCode,
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    description: String,
    isPhone: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isPhone) 4.dp else 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = if (isPhone) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TimePeriodSelector(
    selectedPeriod: TimePeriod,
    onPeriodSelected: (TimePeriod) -> Unit,
    isPhone: Boolean = true
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = if (isPhone) 4.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimePeriod.values().forEach { period ->
                Surface(
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .wrapContentWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selectedPeriod == period)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    onClick = { onPeriodSelected(period) }
                ) {
                    Text(
                        text = period.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selectedPeriod == period) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedPeriod == period)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActiveVolunteersGraph(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val graphTitle = stringResource(Res.string.active_volunteers)
    val settingsManager = remember { com.eventmanager.app.data.sync.settingsManagerFor(platformContext) }
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val load by produceState(
        initialValue = AsyncGraphData(true, emptyList<DataPoint>()),
        volunteers,
        jobs,
        timePeriod,
        offsetHours
    ) {
        value = withContext(Dispatchers.Default) {
            AsyncGraphData(false, calculateActiveVolunteersData(volunteers, jobs, timePeriod, offsetHours))
        }
    }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }
    if (load.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone)
        return
    }
    val dataPoints = load.value
    if (dataPoints.isEmpty()) return

    GraphCard(
        title = stringResource(Res.string.active_volunteers),
        icon = Icons.Default.Group,
        dataPoints = dataPoints,
        timePeriod = timePeriod,
        isPhone = isPhone,
        valueFormatter = { it.toInt().toString() },
        yAxisLabel = stringResource(Res.string.count),
        description = stringResource(Res.string.active_volunteers_graph_description),
        onLongPress = { showExportDialog = true }
    )

    // Export options dialog
    if (showExportDialog) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val trendPoints = calculateTrendLine(dataPoints)
                    val file = GraphExportBridge.exportLineGraph(
                        platformContext = platformContext,
                        title = graphTitle,
                        series = singleSeriesGraphExport(graphTitle, dataPoints, trendPoints),
                        timePeriod = timePeriod,
                        density = density,
                        exportType = if (pendingExportType == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG
                    )
                    
                    withContext(Dispatchers.Main) {
                        exportedFile = file
                        isExporting = false
                        pendingExportType = null
                        showPreviewDialog = true
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = graphTitle,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

internal enum class ExportType {
    XLSX, JPG
}

/**
 * Helper composable that wraps GraphCard with export functionality
 */
@Composable
internal fun GraphCardWithExport(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    dataPoints: List<DataPoint>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true,
    valueFormatter: (Float) -> String = { it.toInt().toString() },
    yAxisLabel: String = "",
    description: String? = null,
    /** The top of the axis when the figure has a fixed maximum (100 for a percentage). */
    valueCap: Float? = null,
) {
    val platformContext = LocalPlatformContext.current
    val lineColorArgb = MaterialTheme.colorScheme.primary.toArgb()
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }

    GraphCard(
        title = title,
        icon = icon,
        dataPoints = dataPoints,
        timePeriod = timePeriod,
        isPhone = isPhone,
        valueFormatter = valueFormatter,
        yAxisLabel = yAxisLabel,
        description = description,
        onLongPress = { showExportDialog = true },
        valueCap = valueCap,
    )

    // Export options dialog
    if (showExportDialog) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val trendPoints = calculateTrendLine(dataPoints)
                    val file = GraphExportBridge.exportLineGraph(
                        platformContext = platformContext,
                        title = title,
                        series = singleSeriesGraphExport(title, dataPoints, trendPoints, lineColorArgb),
                        timePeriod = timePeriod,
                        density = density,
                        exportType = if (pendingExportType == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG
                    )
                    
                    withContext(Dispatchers.Main) {
                        exportedFile = file
                        isExporting = false
                        pendingExportType = null
                        showPreviewDialog = true
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = title,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

@Composable
internal fun FreeDrinksGraph(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember { com.eventmanager.app.data.sync.settingsManagerFor(platformContext) }
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val dataPointsLoad by produceState(
        initialValue = AsyncGraphData(true, emptyList<DataPoint>()),
        volunteers,
        jobs,
        jobTypeConfigs,
        timePeriod,
        offsetHours
    ) {
        value = withContext(Dispatchers.Default) {
            AsyncGraphData(
                false,
                calculateFreeDrinksData(volunteers, jobs, jobTypeConfigs, timePeriod, offsetHours),
            )
        }
    }
    if (dataPointsLoad.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone)
        return
    }
    val dataPoints = dataPointsLoad.value
    if (dataPoints.isEmpty()) return

    GraphCardWithExport(
        title = stringResource(Res.string.free_drinks_statistics),
        icon = Icons.Default.LocalDrink,
        dataPoints = dataPoints,
        timePeriod = timePeriod,
        isPhone = isPhone,
        valueFormatter = { it.toInt().toString() },
        yAxisLabel = stringResource(Res.string.free_drinks),
        description = stringResource(Res.string.free_drinks_statistics_description)
    )
}

@Composable
internal fun ShiftStatisticsGraph(
    jobs: List<Job>,
    venues: List<VenueEntity>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember { com.eventmanager.app.data.sync.settingsManagerFor(platformContext) }
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    
    // Memoize active venues to avoid filtering on every recomposition
    val activeVenues = remember(venues) {
        venues.filter { it.isActive }
    }
    
    val shiftLoad by produceState(
        initialValue = AsyncGraphData(
            true,
            emptyList<Pair<String, List<DataPoint>>>() to emptyList<DataPoint>(),
        ),
        jobs,
        activeVenues,
        timePeriod,
        offsetHours
    ) {
        value = withContext(Dispatchers.Default) {
            AsyncGraphData(
                false,
                activeVenues.map { venue ->
                    venue.name to calculateVenueShiftData(jobs, venue.name, timePeriod, offsetHours)
                } to calculateTotalShiftData(jobs, timePeriod, offsetHours),
            )
        }
    }
    if (shiftLoad.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 2)
        return
    }
    val allVenueData = shiftLoad.value.first
    val totalData = shiftLoad.value.second

    StatsGroup {
        // Show graphs for each active venue
        allVenueData.forEach { (venueName, dataPoints) ->
            if (dataPoints.isNotEmpty()) {
                GraphCardWithExport(
                    title = venueName,
                    icon = Icons.Default.Build,
                    dataPoints = dataPoints,
                    timePeriod = timePeriod,
                    isPhone = isPhone,
                    valueFormatter = { it.toInt().toString() },
                    yAxisLabel = stringResource(Res.string.count),
                    description = stringResource(Res.string.venue_shifts_description, venueName)
                )
            }
        }

        // Total graph - always show if there's data
        if (totalData.isNotEmpty()) {
            GraphCardWithExport(
                title = stringResource(Res.string.total),
                icon = Icons.Default.BarChart,
                dataPoints = totalData,
                timePeriod = timePeriod,
                isPhone = isPhone,
                valueFormatter = { it.toInt().toString() },
                yAxisLabel = stringResource(Res.string.count),
                description = stringResource(Res.string.total_shifts_description)
            )
        }
    }
}

@Composable
internal fun GuestListStatisticsGraph(
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember { com.eventmanager.app.data.sync.settingsManagerFor(platformContext) }
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }

    val guestListLoad by produceState(
        initialValue = AsyncGraphData(true, GuestListGraphSeries()),
        guests,
        volunteers,
        jobs,
        jobTypeConfigs,
        timePeriod,
        offsetHours
    ) {
        value = withContext(Dispatchers.Default) {
            AsyncGraphData(
                false,
                calculateGuestListGraphSeries(
                    guests = guests,
                    volunteers = volunteers,
                    jobs = jobs,
                    jobTypeConfigs = jobTypeConfigs,
                    timePeriod = timePeriod,
                    offsetHours = offsetHours,
                ),
            )
        }
    }
    if (guestListLoad.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 3)
        return
    }
    val volunteerGuestData = guestListLoad.value.volunteers
    val volunteerInvitesData = guestListLoad.value.invites
    val totalGuestData = guestListLoad.value.total

    StatsGroup {
        // Show volunteer guest list graph
        if (volunteerGuestData.isNotEmpty()) {
            GraphCardWithExport(
                title = stringResource(Res.string.volunteers),
                icon = Icons.Default.People,
                dataPoints = volunteerGuestData,
                timePeriod = timePeriod,
                isPhone = isPhone,
                valueFormatter = { it.toInt().toString() },
                yAxisLabel = stringResource(Res.string.count),
                description = stringResource(Res.string.volunteer_guests_description)
            )
        }

        // Show volunteer invites graph
        if (volunteerInvitesData.isNotEmpty()) {
            GraphCardWithExport(
                title = stringResource(Res.string.invitations),
                icon = Icons.Default.Star,
                dataPoints = volunteerInvitesData,
                timePeriod = timePeriod,
                isPhone = isPhone,
                valueFormatter = { it.toInt().toString() },
                yAxisLabel = stringResource(Res.string.count),
                description = stringResource(Res.string.volunteer_invites_description)
            )
        }

        // Show total graph
        if (totalGuestData.isNotEmpty()) {
            GraphCardWithExport(
                title = stringResource(Res.string.total),
                icon = Icons.Default.BarChart,
                dataPoints = totalGuestData,
                timePeriod = timePeriod,
                isPhone = isPhone,
                valueFormatter = { it.toInt().toString() },
                yAxisLabel = stringResource(Res.string.count),
                description = stringResource(Res.string.total_guests_description)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GenderParityGraph(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val useTouchGestures = !platformContext.isDesktop
    val genderDistributionTitle = stringResource(Res.string.gender_distribution)
    
    val genderLoad by produceState(
        initialValue = AsyncGraphData(true, GenderDistribution(emptyList(), 0)),
        volunteers,
        jobs,
    ) {
        value = withContext(Dispatchers.Default) {
            val activeVolunteers = activeVolunteers(volunteers, jobs)
            AsyncGraphData(false, calculateGenderDistribution(activeVolunteers))
        }
    }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }
    if (genderLoad.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone)
        return
    }
    val genderData = genderLoad.value
    
    if (genderData.totalCount == 0) {
        StatsCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isPhone) 16.dp else 20.dp)
                    .height(if (isPhone) 200.dp else 240.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(Res.string.no_gender_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    StatsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphCardExportInteraction(useTouchGestures) { showExportDialog = true },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPhone) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp),
        title = stringResource(Res.string.gender_distribution),
        timed = false,
        onExport = { showExportDialog = true }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isPhone) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().then(statsHeaderRoom())
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isPhone) 36.dp else 40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.People,
                        contentDescription = null,
                        modifier = Modifier.size(if (isPhone) 20.dp else 24.dp),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                
                Text(
                    text = stringResource(Res.string.gender_distribution),
                    style = statsTitleStyle(isPhone),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            // Pie chart and legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = statsPieAlignment()
            ) {
                // Pie chart
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(statsPieSize())
                        .padding(8.dp)
                ) {
                    PieChart(
                        data = genderData.segments.map { PieSlice("", it.percentage, it.color) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                
                // Legend
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    genderData.segments.forEach { segment ->
                        val genderLabel = when (segment.gender) {
                            Gender.FEMALE -> stringResource(Res.string.gender_female)
                            Gender.MALE -> stringResource(Res.string.gender_male)
                            Gender.NON_BINARY -> stringResource(Res.string.gender_non_binary)
                            Gender.OTHER -> stringResource(Res.string.gender_other)
                            Gender.PREFER_NOT_TO_DISCLOSE -> stringResource(Res.string.gender_prefer_not_to_disclose)
                            null -> stringResource(Res.string.unspecified)
                        }
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(segment.color, shape = RoundedCornerShape(4.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = genderLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${segment.count} (${String.format("%.1f", segment.percentage)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Export options dialog
    if (showExportDialog) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    if (pendingExportType == ExportType.XLSX) {
                        val rows = genderData.segments.map { segment ->
                            val genderLabel = when (segment.gender) {
                                Gender.FEMALE -> getString(Res.string.gender_female)
                                Gender.MALE -> getString(Res.string.gender_male)
                                Gender.NON_BINARY -> getString(Res.string.gender_non_binary)
                                Gender.OTHER -> getString(Res.string.gender_other)
                                Gender.PREFER_NOT_TO_DISCLOSE -> getString(Res.string.gender_prefer_not_to_disclose)
                                null -> getString(Res.string.unspecified)
                            }
                            DistributionExportRow(genderLabel, segment.count, segment.percentage)
                        }
                        val file = GraphExportBridge.exportDistributionXlsx(
                            platformContext = platformContext,
                            fileNamePrefix = "gender_distribution",
                            sheetName = "Gender Distribution",
                            title = getString(Res.string.gender_distribution),
                            firstColumnHeader = "Gender",
                            rows = rows
                        )
                        withContext(Dispatchers.Main) {
                            exportedFile = file
                            isExporting = false
                            pendingExportType = null
                            showPreviewDialog = true
                        }
                    } else {
                        // Export as JPG
                        val segments = genderData.segments.map { segment ->
                            val genderLabel = when (segment.gender) {
                                Gender.FEMALE -> getString(Res.string.gender_female)
                                Gender.MALE -> getString(Res.string.gender_male)
                                Gender.NON_BINARY -> getString(Res.string.gender_non_binary)
                                Gender.OTHER -> getString(Res.string.gender_other)
                                Gender.PREFER_NOT_TO_DISCLOSE -> getString(Res.string.gender_prefer_not_to_disclose)
                                null -> getString(Res.string.unspecified)
                            }
                            Pair(genderLabel, Pair(segment.percentage, segment.color.toArgb()))
                        }
                        
                        val file = GraphExportBridge.exportPieChartJpg(
                            platformContext = platformContext,
                            title = getString(Res.string.gender_distribution),
                            segments = segments
                        )
                        
                        withContext(Dispatchers.Main) {
                            exportedFile = file
                            isExporting = false
                            pendingExportType = null
                            showPreviewDialog = true
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = genderDistributionTitle,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

data class GenderSegment(
    val gender: Gender?,
    val count: Int,
    val percentage: Float,
    val color: Color,
    val label: String
)

data class GenderDistribution(
    val segments: List<GenderSegment>,
    val totalCount: Int
)

/** Active means a shift in the last year, read from the shifts and not from the stored flag. */
private fun activeVolunteers(volunteers: List<Volunteer>, jobs: List<Job>): List<Volunteer> {
    val jobsByVolunteer = jobs.groupBy { it.volunteerId }
    return volunteers.filter { volunteer ->
        com.eventmanager.app.data.utils.VolunteerActivityManager.isVolunteerActive(
            volunteer,
            jobsByVolunteer[volunteer.id],
        )
    }
}

private fun calculateGenderDistribution(volunteers: List<Volunteer>): GenderDistribution {
    val totalCount = volunteers.size
    if (totalCount == 0) {
        return GenderDistribution(emptyList(), 0)
    }
    
    // Count by gender
    val genderCounts = mutableMapOf<Gender?, Int>()
    volunteers.forEach { volunteer ->
        genderCounts[volunteer.gender] = (genderCounts[volunteer.gender] ?: 0) + 1
    }
    
    // Use a neutral categorical palette (no stereotypical gender colors)
    val genderColors = mapOf(
        Gender.FEMALE to Color(0xFF5B8FF9), // Blue
        Gender.MALE to Color(0xFFF6BD16), // Amber
        Gender.NON_BINARY to Color(0xFF5AD8A6), // Mint green
        Gender.OTHER to Color(0xFF9270CA), // Violet
        Gender.PREFER_NOT_TO_DISCLOSE to Color(0xFF6DC8EC), // Cyan
        null to Color(0xFFB8B8B8) // Gray for unspecified
    )
    
    val segments = genderCounts.map { (gender, count) ->
        val percentage = (count.toFloat() / totalCount) * 100f
        GenderSegment(
            gender = gender,
            count = count,
            percentage = percentage,
            color = genderColors[gender] ?: Color.Gray,
            label = "" // Will be set in composable with context
        )
    }.sortedByDescending { it.count }
    
    return GenderDistribution(segments, totalCount)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgeDistributionGraph(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    isPhone: Boolean = true
) {
    val platformContext = LocalPlatformContext.current
    val useTouchGestures = !platformContext.isDesktop
    val ageDistributionTitle = stringResource(Res.string.age_distribution_title)
    
    val ageLoad by produceState(
        initialValue = AsyncGraphData(true, AgeDistribution(emptyList(), 0)),
        volunteers,
        jobs,
    ) {
        value = withContext(Dispatchers.Default) {
            val activeVolunteers = activeVolunteers(volunteers, jobs)
            AsyncGraphData(false, calculateAgeDistribution(activeVolunteers))
        }
    }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }
    if (ageLoad.loading) {
        GraphLoadingPlaceholder(isPhone = isPhone)
        return
    }
    val ageData = ageLoad.value
    
    if (ageData.totalCount == 0) {
        StatsCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isPhone) 16.dp else 20.dp)
                    .height(if (isPhone) 200.dp else 240.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(Res.string.no_age_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    StatsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphCardExportInteraction(useTouchGestures) { showExportDialog = true },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPhone) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp),
        title = stringResource(Res.string.age_distribution_title),
        timed = false,
        onExport = { showExportDialog = true }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isPhone) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().then(statsHeaderRoom())
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isPhone) 36.dp else 40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(if (isPhone) 20.dp else 24.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                
                Text(
                    text = stringResource(Res.string.age_distribution_title),
                    style = statsTitleStyle(isPhone),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            // Pie chart and legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = statsPieAlignment()
            ) {
                // Pie chart
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(statsPieSize())
                        .padding(8.dp)
                ) {
                    PieChart(
                        data = ageData.segments.map { PieSlice("", it.percentage, it.color) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                
                // Legend
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ageData.segments.forEach { segment ->
                        val ageLabel = when (segment.ageRange) {
                            AgeRange.UNDER_18 -> stringResource(Res.string.age_under_18)
                            AgeRange.AGE_18_20 -> stringResource(Res.string.age_18_20)
                            AgeRange.AGE_21_23 -> stringResource(Res.string.age_21_23)
                            AgeRange.AGE_24_26 -> stringResource(Res.string.age_24_26)
                            AgeRange.AGE_27_30 -> stringResource(Res.string.age_27_30)
                            AgeRange.OVER_31 -> stringResource(Res.string.age_over_31)
                            AgeRange.UNKNOWN -> stringResource(Res.string.age_unknown)
                        }
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(segment.color, shape = RoundedCornerShape(4.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = ageLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${segment.count} (${String.format("%.1f", segment.percentage)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Export options dialog
    if (showExportDialog) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    if (pendingExportType == ExportType.XLSX) {
                        val rows = ageData.segments.map { segment ->
                            val ageLabel = when (segment.ageRange) {
                                AgeRange.UNDER_18 -> getString(Res.string.age_under_18)
                                AgeRange.AGE_18_20 -> getString(Res.string.age_18_20)
                                AgeRange.AGE_21_23 -> getString(Res.string.age_21_23)
                                AgeRange.AGE_24_26 -> getString(Res.string.age_24_26)
                                AgeRange.AGE_27_30 -> getString(Res.string.age_27_30)
                                AgeRange.OVER_31 -> getString(Res.string.age_over_31)
                                AgeRange.UNKNOWN -> getString(Res.string.age_unknown)
                            }
                            DistributionExportRow(ageLabel, segment.count, segment.percentage)
                        }
                        val file = GraphExportBridge.exportDistributionXlsx(
                            platformContext = platformContext,
                            fileNamePrefix = "age_distribution",
                            sheetName = "Age Distribution",
                            title = getString(Res.string.age_distribution_title),
                            firstColumnHeader = "Age Range",
                            rows = rows
                        )
                        withContext(Dispatchers.Main) {
                            exportedFile = file
                            isExporting = false
                            pendingExportType = null
                            showPreviewDialog = true
                        }
                    } else {
                        // Export as JPG
                        val segments = ageData.segments.map { segment ->
                            val ageLabel = when (segment.ageRange) {
                                AgeRange.UNDER_18 -> getString(Res.string.age_under_18)
                                AgeRange.AGE_18_20 -> getString(Res.string.age_18_20)
                                AgeRange.AGE_21_23 -> getString(Res.string.age_21_23)
                                AgeRange.AGE_24_26 -> getString(Res.string.age_24_26)
                                AgeRange.AGE_27_30 -> getString(Res.string.age_27_30)
                                AgeRange.OVER_31 -> getString(Res.string.age_over_31)
                                AgeRange.UNKNOWN -> getString(Res.string.age_unknown)
                            }
                            Pair(ageLabel, Pair(segment.percentage, segment.color.toArgb()))
                        }
                        
                        val file = GraphExportBridge.exportPieChartJpg(
                            platformContext = platformContext,
                            title = getString(Res.string.age_distribution_title),
                            segments = segments
                        )
                        
                        withContext(Dispatchers.Main) {
                            exportedFile = file
                            isExporting = false
                            pendingExportType = null
                            showPreviewDialog = true
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = ageDistributionTitle,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

enum class AgeRange {
    UNDER_18,      // < 18
    AGE_18_20,     // 18-20
    AGE_21_23,     // 21-23
    AGE_24_26,     // 24-26
    AGE_27_30,     // 27-30
    OVER_31,       // 31 and over
    UNKNOWN        // No date of birth or invalid
}

data class AgeSegment(
    val ageRange: AgeRange,
    val count: Int,
    val percentage: Float,
    val color: Color,
    val label: String
)

data class AgeDistribution(
    val segments: List<AgeSegment>,
    val totalCount: Int
)

private fun calculateAge(dateOfBirth: String): Int? {
    if (dateOfBirth.isEmpty()) return null
    
    return try {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val birthDate = format.parse(dateOfBirth) ?: return null
        val today = Calendar.getInstance()
        val birthCalendar = Calendar.getInstance().apply { time = birthDate }
        
        var age = today.get(Calendar.YEAR) - birthCalendar.get(Calendar.YEAR)
        
        // Check if birthday hasn't occurred this year (day of year shifts by one in leap years)
        val todayMonthDay = today.get(Calendar.MONTH) * 100 + today.get(Calendar.DAY_OF_MONTH)
        val birthMonthDay = birthCalendar.get(Calendar.MONTH) * 100 + birthCalendar.get(Calendar.DAY_OF_MONTH)
        if (todayMonthDay < birthMonthDay) {
            age--
        }
        
        age
    } catch (e: Exception) {
        null
    }
}

private fun getAgeRange(age: Int?): AgeRange {
    if (age == null) return AgeRange.UNKNOWN
    
    return when {
        age < 18 -> AgeRange.UNDER_18
        age in 18..20 -> AgeRange.AGE_18_20
        age in 21..23 -> AgeRange.AGE_21_23
        age in 24..26 -> AgeRange.AGE_24_26
        age in 27..30 -> AgeRange.AGE_27_30
        age >= 31 -> AgeRange.OVER_31
        else -> AgeRange.UNKNOWN
    }
}

private fun calculateAgeDistribution(volunteers: List<Volunteer>): AgeDistribution {
    val totalCount = volunteers.size
    if (totalCount == 0) {
        return AgeDistribution(emptyList(), 0)
    }
    
    // Count by age range
    val ageRangeCounts = mutableMapOf<AgeRange, Int>()
    volunteers.forEach { volunteer ->
        val age = calculateAge(volunteer.dateOfBirth)
        val ageRange = getAgeRange(age)
        ageRangeCounts[ageRange] = (ageRangeCounts[ageRange] ?: 0) + 1
    }
    
    // Define colors for each age range
    val ageColors = mapOf(
        AgeRange.UNDER_18 to Color(0xFFFF6B9D), // Pink
        AgeRange.AGE_18_20 to Color(0xFF4ECDC4), // Teal
        AgeRange.AGE_21_23 to Color(0xFFFFE66D), // Yellow
        AgeRange.AGE_24_26 to Color(0xFF95E1D3), // Light green
        AgeRange.AGE_27_30 to Color(0xFFC7CEEA), // Light purple
        AgeRange.OVER_31 to Color(0xFFA8E6CF), // Mint green
        AgeRange.UNKNOWN to Color(0xFFB8B8B8) // Gray
    )
    
    val segments = ageRangeCounts.map { (ageRange, count) ->
        val percentage = (count.toFloat() / totalCount) * 100f
        AgeSegment(
            ageRange = ageRange,
            count = count,
            percentage = percentage,
            color = ageColors[ageRange] ?: Color.Gray,
            label = "" // Will be set in composable with context
        )
    }.sortedByDescending { it.count }
    
    return AgeDistribution(segments, totalCount)
}

@Composable
internal fun PieChart(
    data: List<PieSlice>,
    modifier: Modifier = Modifier
) {
    val donut = LocalStatsLook.current != null
    val draw = rememberStatsDraw(data)
    Canvas(modifier = modifier) {
        val progress = draw()
        val canvasSize = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = canvasSize / 2f * 0.85f

        var startAngle = -90f

        data.forEach { segment ->
            val sweepAngle = (segment.percentage / 100f) * 360f * progress

            if (donut) {
                val ring = radius * 0.34f
                val gap = if (data.size > 1 && sweepAngle > 4f) 1.6f else 0f
                drawArc(
                    color = segment.color,
                    startAngle = startAngle + gap / 2f,
                    sweepAngle = sweepAngle - gap,
                    useCenter = false,
                    topLeft = Offset(center.x - radius + ring / 2f, center.y - radius + ring / 2f),
                    size = androidx.compose.ui.geometry.Size(radius * 2f - ring, radius * 2f - ring),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(ring)
                )
            } else {
                drawArc(
                    color = segment.color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
                )
            }

            startAngle += sweepAngle
        }
    }
}

/**
 * Multi-line graph showing multiple data series
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MultiLineGraph(
    label: String,
    seriesData: List<Triple<String, List<DataPoint>, Color>>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true,
    description: String? = null,
) {
    val platformContext = LocalPlatformContext.current
    val useTouchGestures = !platformContext.isDesktop
    if (seriesData.isEmpty() || seriesData.all { it.second.isEmpty() }) return

    val height = statsPlotHeight(if (isPhone) 200.dp else 240.dp)
    val allDataPoints = remember(seriesData) { 
        seriesData.flatMap { it.second } 
    }
    val maxValue = remember(allDataPoints) {
        (allDataPoints.maxOfOrNull { it.value } ?: 0f).let { if (it == 0f) 1f else it * 1.15f }
    }
    val minValue = 0f
    
    // Calculate trend lines for each series
    val seriesDataWithTrends = remember(seriesData) {
        seriesData.map { (name, dataPoints, color) ->
            Triple(name, dataPoints, calculateTrendLine(dataPoints)) to color
        }
    }

    var interactionState by remember(seriesData.size) { mutableStateOf(InteractionState()) }
    
    // Reset interaction state when data changes (use timestamps to detect actual data changes)
    LaunchedEffect(
        seriesData.size, 
        seriesData.firstOrNull()?.second?.size ?: 0,
        seriesData.firstOrNull()?.second?.firstOrNull()?.timestamp,
        seriesData.firstOrNull()?.second?.lastOrNull()?.timestamp
    ) {
        interactionState = InteractionState()
    }

    // Export all series, matching the on-screen graph
    val canExport = seriesData.any { it.second.isNotEmpty() }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }

    StatsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphCardExportInteraction(useTouchGestures) { showExportDialog = true },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPhone) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp),
        title = label,
        info = description,
        onExport = if (canExport) ({ showExportDialog = true }) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isPhone) 16.dp else 20.dp)
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                modifier = statsHeaderRoom(),
                style = statsTitleStyle(isPhone),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description != null && statsShowsDescription()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        // Graph with Y-axis labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Y-axis labels
            Column(
                modifier = Modifier
                    .width(statsAxisWidth())
                    .height(height)
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = maxValue.toInt().toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
                
                Text(
                    text = ((maxValue + minValue) / 2f).toInt().toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
                
                Text(
                    text = minValue.toInt().toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
            }

            // Graph container
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = statsPlotAlpha(isPhone)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(12.dp)
                    .multiSeriesGraphInteraction(
                        useTouchGestures = useTouchGestures,
                        seriesData = seriesData,
                        onInteractionChange = { interactionState = it },
                        onExportRequest = { showExportDialog = true }
                    )
            ) {
                if (seriesData.isNotEmpty() && seriesData[0].second.size >= 2) {
                    MultiLineGraphContent(
                        seriesDataWithTrends = seriesDataWithTrends,
                        maxValue = maxValue,
                        minValue = minValue,
                        interactionState = interactionState
                    )

                    // Show tooltip on touch (phone/tablet) or hover (desktop)
                    if (interactionState.hoveredPointIndex >= 0 && (!useTouchGestures || interactionState.isPressed)) {
                        MultiLineGraphTooltip(
                            seriesData = seriesData,
                            pointIndex = interactionState.hoveredPointIndex,
                            label = interactionState.hoveredLabel,
                            xPosition = interactionState.xPosition
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.not_enough_data),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // X-axis labels
        if (LocalStatsLook.current?.focus != null) StatsDates(seriesData.firstOrNull()?.second.orEmpty()) else Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = statsAxisWidth() + 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = seriesData.firstOrNull()?.second?.firstOrNull()?.label ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = statsAxisColor(),
                textAlign = TextAlign.Start,
                fontSize = statsAxisFont(),
                fontWeight = FontWeight.Medium
            )
            Text(
                text = seriesData.firstOrNull()?.second?.lastOrNull()?.label ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = statsAxisColor(),
                textAlign = TextAlign.End,
                fontSize = statsAxisFont(),
                fontWeight = FontWeight.Medium
            )
        }
        if (seriesData.size > 1) {
            StatsLegend {
                seriesData.forEach { (name, _, color) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(color, CircleShape)
                        )
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = statsAxisFont(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }
    }

    // Export options dialog
    if (showExportDialog && canExport) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null && canExport) {
            scope.launch(Dispatchers.IO) {
                try {
                    val exportSeries = seriesData.map { (name, points, color) ->
                        GraphSeriesExport(
                            name = name,
                            dataPoints = points,
                            trendPoints = calculateTrendLine(points),
                            colorArgb = color.toArgb(),
                        )
                    }
                    val file = GraphExportBridge.exportLineGraph(
                        platformContext = platformContext,
                        title = label,
                        series = exportSeries,
                        timePeriod = timePeriod,
                        density = density,
                        exportType = if (pendingExportType == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG
                    )
                    
                    withContext(Dispatchers.Main) {
                        exportedFile = file
                        isExporting = false
                        pendingExportType = null
                        showPreviewDialog = true
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = label,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

/**
 * Draws multiple line series on the same graph with trend lines
 */
@Composable
private fun MultiLineGraphContent(
    seriesDataWithTrends: List<Pair<Triple<String, List<DataPoint>, List<DataPoint>>, Color>>,
    maxValue: Float,
    minValue: Float,
    interactionState: InteractionState
) {
    val valueRange = maxValue - minValue
    if (LocalStatsLook.current != null) {
        StatsLines(
            seriesDataWithTrends.map { (series, color) -> StatsLine(series.second, series.third, color, color) },
            maxValue,
            interactionState.hoveredPointIndex,
        )
        return
    }
    // Compute colors first (this is Composable context)
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
    // Cache only the PathEffect
    val dashPathEffect = remember { androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 3f), 0f) }
    
    Canvas(modifier = Modifier.fillMaxSize()) {
        val canvasHeight = size.height
        val canvasWidth = size.width
        
        if (seriesDataWithTrends.isEmpty()) return@Canvas
        // Draw grid lines
        drawLine(
            color = gridColor,
            start = Offset(0f, canvasHeight / 3),
            end = Offset(canvasWidth, canvasHeight / 3),
            strokeWidth = 0.5f
        )
        drawLine(
            color = gridColor,
            start = Offset(0f, 2 * canvasHeight / 3),
            end = Offset(canvasWidth, 2 * canvasHeight / 3),
            strokeWidth = 0.5f
        )

        // Draw all series
        seriesDataWithTrends.forEach { (seriesTriple, color) ->
            val (_, dataPoints, trendPoints) = seriesTriple
            
            // Only draw if this series has at least 2 points
            if (dataPoints.size >= 2) {
                val seriesPointCount = dataPoints.size
                
                // Draw trend line first (behind) - dashed line
                val trendColor = color.copy(alpha = 0.5f)
                for (i in 0 until seriesPointCount - 1) {
                    val x1 = (i.toFloat() / (seriesPointCount - 1)) * canvasWidth
                    val y1 = canvasHeight - ((trendPoints[i].value - minValue) / valueRange) * canvasHeight
                    val x2 = ((i + 1).toFloat() / (seriesPointCount - 1)) * canvasWidth
                    val y2 = canvasHeight - ((trendPoints[i + 1].value - minValue) / valueRange) * canvasHeight
                    drawLine(
                        color = trendColor,
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = 1.5f,
                        pathEffect = dashPathEffect
                    )
                }
                
                // Draw exact value line
                for (i in 0 until seriesPointCount - 1) {
                    val x1 = (i.toFloat() / (seriesPointCount - 1)) * canvasWidth
                    val y1 = canvasHeight - ((dataPoints[i].value - minValue) / valueRange) * canvasHeight
                    val x2 = ((i + 1).toFloat() / (seriesPointCount - 1)) * canvasWidth
                    val y2 = canvasHeight - ((dataPoints[i + 1].value - minValue) / valueRange) * canvasHeight
                    drawLine(color = color, start = Offset(x1, y1), end = Offset(x2, y2), strokeWidth = 2.5f)
                }

                // Draw points
                for (i in dataPoints.indices) {
                    val x = (i.toFloat() / (seriesPointCount - 1)) * canvasWidth
                    val y = canvasHeight - ((dataPoints[i].value - minValue) / valueRange) * canvasHeight
                    drawCircle(color = color, radius = 3.5f, center = Offset(x, y))
                }
            }
        }

        // Draw crosshair if interacting
        if (interactionState.isPressed) {
            drawLine(
                color = seriesDataWithTrends.firstOrNull()?.second?.copy(alpha = 0.6f) ?: androidx.compose.ui.graphics.Color.Gray,
                start = Offset(interactionState.xPosition, 0f),
                end = Offset(interactionState.xPosition, canvasHeight),
                strokeWidth = 1.5f
            )
        }
    }
}

/**
 * Multi-line tooltip showing values for all series at the selected point
 */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun MultiLineGraphTooltip(
    seriesData: List<Triple<String, List<DataPoint>, Color>>,
    pointIndex: Int,
    label: String,
    xPosition: Float // Kept for potential future tooltip positioning
) {
    // Check if we have valid data to display
    val hasValidData = seriesData.any { it.second.indices.contains(pointIndex) }
    
    if (!hasValidData) return
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Show label if available
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = statsAxisFont(10.sp)
                )
            }
            
            // Values for each series
            seriesData.forEach { (seriesName, dataPoints, color) ->
                if (pointIndex in dataPoints.indices) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(color, shape = RoundedCornerShape(1.dp))
                        )
                        Text(
                            text = "${seriesName}: ${dataPoints[pointIndex].value.toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            fontSize = statsAxisFont(8.sp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Calculates the nearest point index to a given x position
 */
private fun calculateNearestPointIndex(xPosition: Float, width: Float, dataPoints: List<DataPoint>): Int {
    if (dataPoints.isEmpty()) return -1
    
    val xPercent = (xPosition / width).coerceIn(0f, 1f)
    val pointIndex = (xPercent * (dataPoints.size - 1).toFloat()).toInt()
        .coerceIn(0, dataPoints.size - 1)
    
    val nextIndex = pointIndex + 1
    return if (nextIndex < dataPoints.size) {
        val currentDistance = kotlin.math.abs(
            (pointIndex.toFloat() / (dataPoints.size - 1).toFloat()) - xPercent
        )
        val nextDistance = kotlin.math.abs(
            (nextIndex.toFloat() / (dataPoints.size - 1).toFloat()) - xPercent
        )
        if (nextDistance < currentDistance) nextIndex else pointIndex
    } else {
        pointIndex
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.graphCardExportInteraction(
    useTouchGestures: Boolean,
    onExportRequest: () -> Unit,
): Modifier {
    val onExportRef = rememberCallbackRef(onExportRequest)
    return then(
        if (useTouchGestures) {
            Modifier.combinedClickable(
                onClick = {},
                onLongClick = { onExportRef.value() },
            )
        } else {
            Modifier.pointerInput(onExportRef) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) continue
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onExportRef.value()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun Modifier.singleSeriesGraphInteraction(
    useTouchGestures: Boolean,
    dataPoints: List<DataPoint>,
    onInteractionChange: (InteractionState) -> Unit,
    onExportRequest: () -> Unit,
): Modifier {
    val exportRef = rememberCallbackRef(onExportRequest)
    val interactionRef = rememberCallbackRef(onInteractionChange)
    return pointerInput(
        useTouchGestures,
        dataPoints.size,
        dataPoints.firstOrNull()?.timestamp,
        dataPoints.lastOrNull()?.timestamp,
    ) {
        val currentDataPoints = dataPoints
        var isPointerDown = false
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()

                if (event.type == PointerEventType.Scroll) continue

                when (event.type) {
                    PointerEventType.Press -> {
                        if (!useTouchGestures && event.buttons.isSecondaryPressed) {
                            exportRef.value()
                            event.changes.forEach { it.consume() }
                        } else if (useTouchGestures) {
                            val change = event.changes.firstOrNull() ?: continue
                            isPointerDown = true
                            updateSingleSeriesInteraction(change, currentDataPoints, interactionRef.value, pressed = true)
                            event.changes.forEach { it.consume() }
                        }
                    }
                    PointerEventType.Move -> {
                        val change = event.changes.firstOrNull() ?: continue
                        if (!useTouchGestures || isPointerDown) {
                            updateSingleSeriesInteraction(
                                change,
                                currentDataPoints,
                                interactionRef.value,
                                pressed = !useTouchGestures || isPointerDown,
                            )
                            if (useTouchGestures && isPointerDown) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    PointerEventType.Release -> {
                        if (useTouchGestures) {
                            isPointerDown = false
                            interactionRef.value(InteractionState(isPressed = false))
                            event.changes.forEach { it.consume() }
                        }
                    }
                    PointerEventType.Exit -> {
                        if (!useTouchGestures) {
                            interactionRef.value(InteractionState())
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}

private fun PointerInputScope.updateSingleSeriesInteraction(
    change: PointerInputChange,
    dataPoints: List<DataPoint>,
    onInteractionChange: (InteractionState) -> Unit,
    pressed: Boolean,
) {
    val pointIndex = calculateNearestPointIndex(change.position.x, size.width.toFloat(), dataPoints)
    if (pointIndex >= 0 && pointIndex < dataPoints.size) {
        val dataPoint = dataPoints[pointIndex]
        onInteractionChange(
            InteractionState(
                isPressed = pressed,
                xPosition = change.position.x,
                hoveredPointIndex = pointIndex,
                hoveredValue = dataPoint.value,
                hoveredLabel = dataPoint.label
            )
        )
    }
}

@Composable
private fun Modifier.multiSeriesGraphInteraction(
    useTouchGestures: Boolean,
    seriesData: List<Triple<String, List<DataPoint>, Color>>,
    onInteractionChange: (InteractionState) -> Unit,
    onExportRequest: () -> Unit,
): Modifier {
    val exportRef = rememberCallbackRef(onExportRequest)
    val interactionRef = rememberCallbackRef(onInteractionChange)
    return pointerInput(
        useTouchGestures,
        seriesData.size,
        seriesData.firstOrNull()?.second?.size ?: 0,
        seriesData.firstOrNull()?.second?.firstOrNull()?.timestamp,
        seriesData.firstOrNull()?.second?.lastOrNull()?.timestamp,
    ) {
        val currentDataPoints = seriesData.firstOrNull()?.second ?: emptyList()
        var isPointerDown = false
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()

                if (event.type == PointerEventType.Scroll) continue

                when (event.type) {
                    PointerEventType.Press -> {
                        if (!useTouchGestures && event.buttons.isSecondaryPressed) {
                            exportRef.value()
                            event.changes.forEach { it.consume() }
                        } else if (useTouchGestures) {
                            val change = event.changes.firstOrNull() ?: continue
                            isPointerDown = true
                            updateMultiSeriesInteraction(change, currentDataPoints, interactionRef.value, pressed = true)
                            event.changes.forEach { it.consume() }
                        }
                    }
                    PointerEventType.Move -> {
                        val change = event.changes.firstOrNull() ?: continue
                        if (!useTouchGestures || isPointerDown) {
                            updateMultiSeriesInteraction(
                                change,
                                currentDataPoints,
                                interactionRef.value,
                                pressed = !useTouchGestures || isPointerDown,
                            )
                            if (useTouchGestures && isPointerDown) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    PointerEventType.Release -> {
                        if (useTouchGestures) {
                            isPointerDown = false
                            interactionRef.value(InteractionState(isPressed = false))
                            event.changes.forEach { it.consume() }
                        }
                    }
                    PointerEventType.Exit -> {
                        if (!useTouchGestures) {
                            interactionRef.value(InteractionState())
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}

private fun PointerInputScope.updateMultiSeriesInteraction(
    change: PointerInputChange,
    dataPoints: List<DataPoint>,
    onInteractionChange: (InteractionState) -> Unit,
    pressed: Boolean,
) {
    val pointIndex = calculateNearestPointIndex(change.position.x, size.width.toFloat(), dataPoints)
    if (pointIndex >= 0 && pointIndex < dataPoints.size) {
        onInteractionChange(
            InteractionState(
                isPressed = pressed,
                xPosition = change.position.x,
                hoveredPointIndex = pointIndex,
                hoveredValue = 0f,
                hoveredLabel = dataPoints[pointIndex].label
            )
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GraphCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    dataPoints: List<DataPoint>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true,
    valueFormatter: (Float) -> String = { it.toInt().toString() },
    yAxisLabel: String = "", // Kept for future y-axis labeling
    description: String? = null,
    onLongPress: (() -> Unit)? = null,
    /** The top of the axis when the figure has a fixed maximum (100 for a percentage). */
    valueCap: Float? = null,
) {
    val useTouchGestures = !LocalPlatformContext.current.isDesktop
    StatsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .then(
                if (onLongPress != null) {
                    Modifier.graphCardExportInteraction(useTouchGestures, onLongPress)
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPhone) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp),
        title = title,
        info = description,
        onExport = onLongPress
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isPhone) 16.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().then(statsHeaderRoom())
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isPhone) 36.dp else 40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(if (isPhone) 20.dp else 24.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    
                    Text(
                        text = title,
                        style = statsTitleStyle(isPhone),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                // Description if provided
                description?.takeIf { statsShowsDescription() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = if (isPhone) 48.dp else 52.dp)
                    )
                }
            }

            // Graph area
            InteractiveLineGraph(
                label = title,
                dataPoints = dataPoints,
                timePeriod = timePeriod,
                isPhone = isPhone,
                valueFormatter = valueFormatter,
                valueCap = valueCap,
            )
        }
    }
}

/**
 * Calculates an exponential moving average for trend analysis
 * Uses alpha=0.3 for smooth trend that shows general direction
 */
private fun calculateTrendLine(dataPoints: List<DataPoint>): List<DataPoint> {
    if (dataPoints.size < 2) return dataPoints
    
    val alpha = 0.3f // Smoothing factor (0.3 = 30% weight to current value, 70% to history)
    val trend = mutableListOf<DataPoint>()
    
    var ema = dataPoints[0].value
    trend.add(dataPoints[0])
    
    for (i in 1 until dataPoints.size) {
        ema = alpha * dataPoints[i].value + (1 - alpha) * ema
        trend.add(dataPoints[i].copy(value = ema))
    }
    
    return trend
}

/**
 * Interactive line graph with long-press tooltip support (like trading graphs)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveLineGraph(
    label: String,
    dataPoints: List<DataPoint>,
    timePeriod: TimePeriod,
    isPhone: Boolean = true,
    /** Axis labels and the pointed value ("82%" for a percentage). */
    valueFormatter: (Float) -> String = { it.toInt().toString() },
    /** A fixed top of the axis (100 for a percentage); otherwise the highest value plus some room. */
    valueCap: Float? = null,
) {
    val platformContext = LocalPlatformContext.current
    val useTouchGestures = !platformContext.isDesktop
    val lineColorArgb = MaterialTheme.colorScheme.primary.toArgb()
    if (dataPoints.size < 2) return

    val height = statsPlotHeight(if (isPhone) 180.dp else 220.dp)
    val trendPoints = remember(dataPoints) { calculateTrendLine(dataPoints) }
    val maxValue = remember(dataPoints, valueCap) {
        valueCap ?: (dataPoints.maxOfOrNull { it.value } ?: 0f).let { if (it == 0f) 1f else it * 1.15f }
    }
    val minValue = 0f

    // Use a stable key based on data size to avoid excessive state resets during loading
    var interactionState by remember(dataPoints.size) { mutableStateOf(InteractionState()) }
    
    // Reset interaction state when data changes (use timestamps to detect actual data changes)
    LaunchedEffect(dataPoints.size, dataPoints.firstOrNull()?.timestamp, dataPoints.lastOrNull()?.timestamp) {
        interactionState = InteractionState()
    }

    // Export state
    var showExportDialog by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportType by remember { mutableStateOf<ExportType?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<ExportType?>(null) }

    StatsCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphCardExportInteraction(useTouchGestures) { showExportDialog = true },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPhone) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp),
        nested = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (LocalStatsLook.current != null) 0.dp else if (isPhone) 16.dp else 20.dp)
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        // Label
        if (LocalStatsLook.current == null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Graph with Y-axis labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Y-axis labels
            Column(
                modifier = Modifier
                    .width(statsAxisWidth())
                    .height(height)
                    .padding(top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = valueFormatter(maxValue),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
                
                Text(
                    text = valueFormatter((maxValue + minValue) / 2f),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
                
                Text(
                    text = valueFormatter(minValue),
                    style = MaterialTheme.typography.labelSmall,
                    color = statsAxisColor(),
                    fontSize = statsAxisFont(),
                    fontWeight = FontWeight.Medium
                )
            }

            // Graph container
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = statsPlotAlpha(isPhone)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(12.dp)
                    .singleSeriesGraphInteraction(
                        useTouchGestures = useTouchGestures,
                        dataPoints = dataPoints,
                        onInteractionChange = { interactionState = it },
                        onExportRequest = { showExportDialog = true }
                    )
            ) {
                if (dataPoints.size >= 2) {
                    InteractiveLineGraphContent(
                        dataPoints = dataPoints,
                        trendPoints = trendPoints,
                        color = MaterialTheme.colorScheme.primary,
                        maxValue = maxValue,
                        minValue = minValue,
                        interactionState = interactionState
                    )

                    // Show tooltip on touch (phone/tablet) or hover (desktop)
                    if (interactionState.hoveredPointIndex >= 0 && (!useTouchGestures || interactionState.isPressed)) {
                        GraphTooltip(
                            value = interactionState.hoveredValue,
                            label = interactionState.hoveredLabel,
                            valueFormatter = valueFormatter,
                            xPosition = interactionState.xPosition
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.not_enough_data),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // X-axis labels
        if (LocalStatsLook.current?.focus != null) StatsDates(dataPoints) else Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = statsAxisWidth() + 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = dataPoints.firstOrNull()?.label ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = statsAxisColor(),
                textAlign = TextAlign.Start,
                fontSize = statsAxisFont(),
                fontWeight = FontWeight.Medium
            )
            Text(
                text = dataPoints.lastOrNull()?.label ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = statsAxisColor(),
                textAlign = TextAlign.End,
                fontSize = statsAxisFont(),
                fontWeight = FontWeight.Medium
            )
        }
        }
    }

    // Export options dialog
    if (showExportDialog) {
        ExportOptionsDialog(
            onDismiss = { showExportDialog = false },
            onExportXLSX = {
                showExportDialog = false
                pendingExportType = ExportType.XLSX
                exportType = ExportType.XLSX
                isExporting = true
            },
            onExportJPG = {
                showExportDialog = false
                pendingExportType = ExportType.JPG
                exportType = ExportType.JPG
                isExporting = true
            }
        )
    }

    // Handle export in LaunchedEffect
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(isExporting, pendingExportType) {
        if (isExporting && pendingExportType != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val file = GraphExportBridge.exportLineGraph(
                        platformContext = platformContext,
                        title = label,
                        series = singleSeriesGraphExport(label, dataPoints, trendPoints, lineColorArgb),
                        timePeriod = timePeriod,
                        density = density,
                        exportType = if (pendingExportType == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG
                    )
                    
                    withContext(Dispatchers.Main) {
                        exportedFile = file
                        isExporting = false
                        pendingExportType = null
                        showPreviewDialog = true
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        pendingExportType = null
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    // Preview and share dialog
    if (showPreviewDialog && exportedFile != null && exportType != null) {
        ExportedFilePreviewDialog(
            file = exportedFile!!,
            exportType = exportType!!,
            title = label,
            onDismiss = {
                showPreviewDialog = false
                exportedFile = null
                exportType = null
            },
        )
    }

    // Loading indicator
    if (isExporting) {
        ExportLoadingDialog()
    }
}

/**
 * Tooltip showing exact value at interaction point
 */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun GraphTooltip(
    value: Float,
    label: String,
    valueFormatter: (Float) -> String,
    xPosition: Float // Kept for potential future tooltip positioning
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = valueFormatter(value),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                fontSize = statsAxisFont(9.sp)
            )
        }
    }
}

/**
 * Draws the interactive line graph with both absolute values and trend line
 */
@Composable
private fun InteractiveLineGraphContent(
    dataPoints: List<DataPoint>,
    trendPoints: List<DataPoint>,
    color: Color,
    maxValue: Float,
    minValue: Float,
    interactionState: InteractionState
) {
    val valueRange = maxValue - minValue
    if (LocalStatsLook.current != null) {
        StatsLines(listOf(StatsLine(dataPoints, trendPoints, color, MaterialTheme.colorScheme.tertiary)), maxValue, interactionState.hoveredPointIndex)
        return
    }
    // Compute colors first (this is Composable context)
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
    // Cache only the PathEffect
    val trendColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    val crosshairColor = color.copy(alpha = 0.6f)
    val dashPathEffect = remember { androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 3f), 0f) }
    
    Canvas(modifier = Modifier.fillMaxSize()) {
        val canvasHeight = size.height
        val canvasWidth = size.width
        val pointCount = dataPoints.size

        if (pointCount < 2) return@Canvas

        // Draw grid lines
        drawLine(
            color = gridColor,
            start = Offset(0f, canvasHeight / 3),
            end = Offset(canvasWidth, canvasHeight / 3),
            strokeWidth = 0.5f
        )
        drawLine(
            color = gridColor,
            start = Offset(0f, 2 * canvasHeight / 3),
            end = Offset(canvasWidth, 2 * canvasHeight / 3),
            strokeWidth = 0.5f
        )

        // Draw trend line first (behind) - dashed line
        for (i in 0 until pointCount - 1) {
            val x1 = (i.toFloat() / (pointCount - 1)) * canvasWidth
            val y1 = canvasHeight - ((trendPoints[i].value - minValue) / valueRange) * canvasHeight
            val x2 = ((i + 1).toFloat() / (pointCount - 1)) * canvasWidth
            val y2 = canvasHeight - ((trendPoints[i + 1].value - minValue) / valueRange) * canvasHeight
            drawLine(
                color = trendColor,
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = 2f,
                pathEffect = dashPathEffect
            )
        }

        // Draw absolute value line (main)
        for (i in 0 until pointCount - 1) {
            val x1 = (i.toFloat() / (pointCount - 1)) * canvasWidth
            val y1 = canvasHeight - ((dataPoints[i].value - minValue) / valueRange) * canvasHeight
            val x2 = ((i + 1).toFloat() / (pointCount - 1)) * canvasWidth
            val y2 = canvasHeight - ((dataPoints[i + 1].value - minValue) / valueRange) * canvasHeight
            drawLine(color = color, start = Offset(x1, y1), end = Offset(x2, y2), strokeWidth = 2.5f)
        }

        // Draw data points (only absolute values)
        for (i in dataPoints.indices) {
            val x = (i.toFloat() / (pointCount - 1)) * canvasWidth
            val y = canvasHeight - ((dataPoints[i].value - minValue) / valueRange) * canvasHeight
            drawCircle(color = color, radius = 3.5f, center = Offset(x, y))
        }

        // Draw crosshair if interacting
        if (interactionState.isPressed) {
            drawLine(
                color = crosshairColor,
                start = Offset(interactionState.xPosition, 0f),
                end = Offset(interactionState.xPosition, canvasHeight),
                strokeWidth = 1.5f
            )
        }
    }
}

// Data calculation functions
private fun getAggregationPeriodMs(timePeriod: TimePeriod): Long {
    return when (timePeriod) {
        TimePeriod.ONE_WEEK, TimePeriod.TWO_WEEKS, TimePeriod.ONE_MONTH -> 24 * 60 * 60 * 1000 // Daily
        TimePeriod.SIX_MONTHS, TimePeriod.ONE_YEAR, TimePeriod.MAX -> 7 * 24 * 60 * 60 * 1000 // Weekly
    }
}

/** Whole venue days covering [timePeriod], today included; shared by every job based graph. */
private fun graphBuckets(
    jobs: List<Job>,
    timePeriod: TimePeriod,
    now: Long,
    offsetHours: Int,
): List<com.eventmanager.app.data.utils.StatsBucket> {
    val startTime = if (timePeriod == TimePeriod.MAX) {
        jobs.minOfOrNull { it.date } ?: (now - 365L * 24 * 60 * 60 * 1000)
    } else {
        now - timePeriod.days * 24L * 60 * 60 * 1000
    }
    return com.eventmanager.app.data.utils.StatsBuckets.build(
        startTime = startTime,
        endTime = now,
        aggregationMs = getAggregationPeriodMs(timePeriod),
        offsetHours = offsetHours,
    )
}

private fun calculateActiveVolunteersData(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    timePeriod: TimePeriod,
    offsetHours: Int = 0
): List<DataPoint> {
    val now = System.currentTimeMillis()
    val buckets = graphBuckets(jobs, timePeriod, now, offsetHours)
    return com.eventmanager.app.data.utils.VolunteerDashboardStats
        .activeVolunteersSeries(volunteers, jobs, buckets)
        .toGraphPoints(timePeriod, now)
}

private fun calculateFreeDrinksData(
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    timePeriod: TimePeriod,
    offsetHours: Int = 0
): List<DataPoint> {
    val now = System.currentTimeMillis()
    val buckets = graphBuckets(jobs, timePeriod, now, offsetHours)
    // Same source of truth as volunteer benefits: Nova subtypes, Galaxie bonus drink, manual rewards, etc.
    return com.eventmanager.app.data.utils.VolunteerDashboardStats
        .freeDrinksSeries(volunteers, jobs, jobTypeConfigs, buckets, now, offsetHours)
        .toGraphPoints(timePeriod, now)
}

private fun calculateVenueShiftData(
    jobs: List<Job>,
    venueName: String,
    timePeriod: TimePeriod,
    offsetHours: Int = 0
): List<DataPoint> {
    val now = System.currentTimeMillis()
    val buckets = graphBuckets(jobs, timePeriod, now, offsetHours)
    return com.eventmanager.app.data.utils.VolunteerDashboardStats
        .shiftCountSeries(jobs, buckets, venueName)
        .toGraphPoints(timePeriod, now)
}

private fun calculateTotalShiftData(
    jobs: List<Job>,
    timePeriod: TimePeriod,
    offsetHours: Int = 0
): List<DataPoint> {
    val now = System.currentTimeMillis()
    val buckets = graphBuckets(jobs, timePeriod, now, offsetHours)
    return com.eventmanager.app.data.utils.VolunteerDashboardStats
        .shiftCountSeries(jobs, buckets)
        .toGraphPoints(timePeriod, now)
}

private data class GuestListGraphSeries(
    val volunteers: List<DataPoint> = emptyList(),
    val invites: List<DataPoint> = emptyList(),
    val total: List<DataPoint> = emptyList(),
)

private fun calculateGuestListGraphSeries(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    timePeriod: TimePeriod,
    offsetHours: Int = 0
): GuestListGraphSeries {
    val now = System.currentTimeMillis()
    val startTime = if (timePeriod == TimePeriod.MAX) {
        val jobMin = jobs.minOfOrNull { it.date }
        val guestMin = guests.minOfOrNull { it.lastModified }
        listOfNotNull(jobMin, guestMin).minOrNull() ?: (now - 365L * 24 * 60 * 60 * 1000)
    } else {
        now - timePeriod.days * 24L * 60 * 60 * 1000
    }
        val dateFormat = formatGraphDateLabel(timePeriod, startTime, now)
    val series = GuestListOccupancy.historicalSeries(
        guests = guests,
        volunteers = volunteers,
        jobs = jobs,
        jobTypeConfigs = jobTypeConfigs,
        startTime = startTime,
        now = now,
        aggregationMs = getAggregationPeriodMs(timePeriod),
        offsetHours = offsetHours,
    )
    if (series.isEmpty()) return GuestListGraphSeries()
    return GuestListGraphSeries(
        volunteers = series.map { point ->
            DataPoint(dateFormat(point.timestamp), point.volunteersOnList.toFloat(), point.timestamp)
        },
        invites = series.map { point ->
            DataPoint(dateFormat(point.timestamp), point.volunteerFriendInvites.toFloat(), point.timestamp)
        },
        total = series.map { point ->
            DataPoint(dateFormat(point.timestamp), point.totalList.toFloat(), point.timestamp)
        },
    )
}

// Thread-safe cached SimpleDateFormat instances for graph date formatting
private val graphDayFormatterCache = object : JavaThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("EEE d", Locale.getDefault())
    }
}
private val graphMonthFormatterCache = object : JavaThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("MMM", Locale.getDefault())
    }
}
// Thread-safe cached Calendar instance for week calculations
private val calendarCache = object : JavaThreadLocal<Calendar>() {
    override fun initialValue(): Calendar {
        return Calendar.getInstance()
    }
}

internal fun formatGraphDateLabel(timePeriod: TimePeriod, startTime: Long, now: Long): (Long) -> String {
    // Pre-fetch cached formatters to avoid ambiguous lambda syntax
    // Using !! since initialValue() guarantees non-null values
    val dayFormatter = graphDayFormatterCache.get()!!
    val monthFormatter = graphMonthFormatterCache.get()!!
    val calendar = calendarCache.get()!!
    
    return when (timePeriod) {
        TimePeriod.ONE_WEEK, TimePeriod.TWO_WEEKS, TimePeriod.ONE_MONTH -> {
            // Format as day (e.g., "Mon 5")
            { timestamp: Long -> dayFormatter.format(Date(timestamp)) }
        }
        TimePeriod.SIX_MONTHS -> {
            // Format as week (e.g., "W12")
            { timestamp: Long ->
                calendar.timeInMillis = timestamp
                "W${calendar.get(Calendar.WEEK_OF_YEAR)}"
            }
        }
        TimePeriod.ONE_YEAR -> {
            // Format as month (e.g., "Jan")
            { timestamp: Long -> monthFormatter.format(Date(timestamp)) }
        }
        TimePeriod.MAX -> {
            // Dynamic format based on data range
            val daysDiff = (now - startTime) / (24L * 60 * 60 * 1000)
            when {
                daysDiff <= 30 -> { timestamp: Long -> dayFormatter.format(Date(timestamp)) }
                daysDiff <= 180 -> { timestamp: Long ->
                    calendar.timeInMillis = timestamp
                    "W${calendar.get(Calendar.WEEK_OF_YEAR)}"
                }
                else -> { timestamp: Long -> monthFormatter.format(Date(timestamp)) }
            }
        }
    }
}

/**
 * Calculates the nearest data point to a given x position on the graph
 * Returns a Pair of (pointIndex, pointValue)
 */
private fun calculateNearestPoint(xPosition: Float, width: Float, dataPoints: List<DataPoint>): Pair<Int, Float> {
    if (dataPoints.isEmpty()) return Pair(-1, 0f)
    
    val xPercent = (xPosition / width).coerceIn(0f, 1f)
    val pointIndex = (xPercent * (dataPoints.size - 1).toFloat()).toInt()
        .coerceIn(0, dataPoints.size - 1)
    
    // Check if we should use the next point for better accuracy
    val nextIndex = pointIndex + 1
    val nearestIndex = if (nextIndex < dataPoints.size) {
        val currentDistance = kotlin.math.abs(
            (pointIndex.toFloat() / (dataPoints.size - 1).toFloat()) - xPercent
        )
        val nextDistance = kotlin.math.abs(
            (nextIndex.toFloat() / (dataPoints.size - 1).toFloat()) - xPercent
        )
        if (nextDistance < currentDistance) nextIndex else pointIndex
    } else {
        pointIndex
    }
    
    return Pair(nearestIndex, dataPoints[nearestIndex].value)
}

/**
 * Dialog shell for graph export / preview.
 * Phones keep platform default width (works with resolution scaling).
 * Desktop / tablet keep the centered custom-width layout.
 */
@Composable
private fun GraphExportDialogShell(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ExportDialogShell(onDismiss = onDismiss, content = content)
}

@Composable
internal fun ExportLoadingDialog() {
    GraphExportDialogShell(onDismiss = {}) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(Res.string.exporting),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * Export options dialog
 */
@Composable
internal fun ExportOptionsDialog(
    onDismiss: () -> Unit,
    onExportXLSX: () -> Unit,
    onExportJPG: () -> Unit
) {
    GraphExportDialogShell(onDismiss = onDismiss) {
                Text(
                    text = stringResource(Res.string.export_graph),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                
                Text(
                    text = stringResource(Res.string.choose_export_format),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                // XLSX option
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onExportXLSX() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TableChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.export_as_xlsx),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(Res.string.export_xlsx_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                
                // JPG option
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onExportJPG() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.export_as_jpg),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(Res.string.export_jpg_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                
                // Cancel button
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(Res.string.cancel))
                }
    }
}

/**
 * Preview dialog with Share / Open with / Save as (same actions as POS report export).
 */
@Composable
internal fun ExportedFilePreviewDialog(
    file: File,
    exportType: ExportType,
    title: String,
    onDismiss: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val graphType = if (exportType == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG
    val showSaveAs = platformContext.isDesktop || isTablet()

    PreviewDialog(
        file = file,
        exportType = exportType,
        onDismiss = onDismiss,
        onShare = {
            GraphExportBridge.shareExportedFile(platformContext, file, graphType, title)
        },
        onOpen = {
            GraphExportBridge.openExportedFile(platformContext, file, graphType)
        },
        onSaveAs = if (showSaveAs) {
            {
                scope.launch {
                    GraphExportBridge.saveExportedFileToUserLocation(
                        platformContext,
                        file,
                        file.name,
                        graphType,
                    )
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun PreviewDialog(
    file: File,
    exportType: ExportType,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onSaveAs: (() -> Unit)?,
) {
    val platformContext = LocalPlatformContext.current
    val useFixedLayout = platformContext.isDesktop || isTablet()
    val showSave = onSaveAs != null
    Dialog(
        onDismissRequest = onDismiss,
        properties = phoneFractionDialogProperties(),
    ) {
        DialogFractionSizer(profile = FractionalDialogProfile.Preview) { dialogWidth, dialogHeight ->
            val isWideLayout = useFixedLayout && dialogWidth > dialogHeight && dialogWidth >= 600.dp
            val imageMaxHeight = if (isWideLayout) dialogHeight * 0.45f else dialogHeight * 0.32f
            val scrollState = rememberScrollState()

            Card(
                modifier = Modifier
                    .widthIn(max = dialogWidth)
                    .heightIn(max = dialogHeight)
                    .padding(16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .then(if (useFixedLayout) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                        .padding(20.dp)
                ) {
                    // Header with close button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.export_complete),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(Res.string.close),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Scrollable preview content
                    Column(
                        modifier = Modifier
                            .then(if (useFixedLayout) Modifier.weight(1f) else Modifier)
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                
                        // Preview for JPG
                        if (exportType == ExportType.JPG && file.exists()) {
                            decodeJpgPreview(file)?.let {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = imageMaxHeight)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = it,
                                            contentDescription = stringResource(Res.string.graph_preview),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    
                                    // File info
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        ),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "🖼️",
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(Res.string.file_name),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = file.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    modifier = Modifier.clickable(onClick = onOpen)
                                                )
                                                Text(
                                                    text = stringResource(Res.string.file_size, formatFileSize(file.length())),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (exportType == ExportType.XLSX) {
                            // Show info for XLSX - adaptive layout
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (isWideLayout) {
                                    // Landscape: horizontal layout
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Icon on the left
                                        Box(
                                            modifier = Modifier
                                                .size(100.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                    RoundedCornerShape(16.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.TableChart,
                                                contentDescription = null,
                                                modifier = Modifier.size(60.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        
                                        // Information on the right
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.xlsx_export_complete),
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            
                                            Text(
                                                text = stringResource(Res.string.xlsx_export_success_message),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            
                                            Spacer(modifier = Modifier.height(8.dp))
                                            
                                            // File info
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                ),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "📄",
                                                        style = MaterialTheme.typography.bodyLarge
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = stringResource(Res.string.file_name),
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = file.name,
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            modifier = Modifier.clickable(onClick = onOpen)
                                                        )
                                                        Text(
                                                            text = stringResource(Res.string.file_size, formatFileSize(file.length())),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Portrait: vertical layout
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        // Icon at top
                                        Box(
                                            modifier = Modifier
                                                .size(90.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                    RoundedCornerShape(16.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.TableChart,
                                                contentDescription = null,
                                                modifier = Modifier.size(50.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        
                                        // Information below
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.xlsx_export_complete),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.Center
                                            )
                                            
                                            Text(
                                                text = stringResource(Res.string.xlsx_export_success_message),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            
                                            Spacer(modifier = Modifier.height(8.dp))
                                            
                                            // File info
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                ),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "📄",
                                                        style = MaterialTheme.typography.bodyLarge
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = stringResource(Res.string.file_name),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = file.name,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            modifier = Modifier.clickable(onClick = onOpen)
                                                        )
                                                        Text(
                                                            text = stringResource(Res.string.file_size, formatFileSize(file.length())),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onShare,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(Res.string.share_graph),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.open_with))
                    }
                    if (showSave && onSaveAs != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSaveAs,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.pos_report_save_as))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Format file size in human-readable format
 */
private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.2f KB", bytes / 1024.0)
        else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

