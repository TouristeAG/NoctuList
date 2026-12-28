package com.eventmanager.app.ui.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.DesktopGuestListWithViewModel
import com.eventmanager.app.ui.components.admin.AdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.components.admin.LocalAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.navigation.AdminTab
import com.eventmanager.app.ui.navigation.adminTabsFor
import com.eventmanager.app.ui.platform.AppAppearanceState
import com.eventmanager.app.ui.platform.LocalAppLocale
import com.eventmanager.app.ui.platform.LocalPageWarmup
import com.eventmanager.app.ui.screens.BenefitsScreen
import com.eventmanager.app.ui.screens.JobTrackingScreen
import com.eventmanager.app.ui.screens.SettingsScreen
import com.eventmanager.app.ui.screens.VolunteerScreen
import com.eventmanager.app.ui.screens.dashboard.DashboardDesktopScreen
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.data.sync.FileAppLogger
import com.eventmanager.app.platform.elapsedRealtimeMs
import com.eventmanager.app.ui.platform.PageWarmupMaxWaitMs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Once per run of the app. */
private val warmupStarted = AtomicBoolean(false)

/** Completes when every page is loaded, or the warm-up failed or was skipped. */
private val warmupDone = CompletableDeferred<Unit>()

/** True once the startup screen is gone: the pages left are then loaded gently, with pauses. */
@Volatile
private var warmupInBackground = false

/** Pause between two pages once the app is open, so the machine keeps some breath for the user. */
private const val WarmupPauseMs = 400L

/**
 * Called by the startup screen: waits for the admin pages to be loaded, but no later than
 * [PageWarmupMaxWaitMs] after [splashStartMs]. Whatever is left then goes on in the background.
 */
internal suspend fun awaitDesktopAdminPagesWarmup(splashStartMs: Long) {
    try {
        val left = PageWarmupMaxWaitMs - (elapsedRealtimeMs() - splashStartMs)
        if (left > 0) withTimeoutOrNull(left) { warmupDone.await() }
    } finally {
        warmupInBackground = true
    }
}

/**
 * The first time a page opens, the JVM loads and runs its code for the first time, and the page
 * reads its texts, icons and fonts: on a modest computer the first click on a tab freezes the
 * window for a moment, later visits are fluid. This draws every admin page once, off screen, on
 * a background thread, while the startup screen shows, so that work is already done when the
 * user first clicks. The real window and its animations are not touched.
 *
 * Call it before the startup screen returns, so it keeps running if that screen closes first.
 * The copy is drawn under [LocalPageWarmup], so the effects that talk to the server skip their
 * work. Intégration is left out: opening its board writes on the server.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopAdminPagesWarmup(
    viewModel: EventManagerViewModel,
    settingsManager: SettingsManager,
    platformContext: PlatformContext,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    val locale = LocalAppLocale.current
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    LaunchedEffect(Unit) {
        if (!warmupStarted.compareAndSet(false, true)) return@LaunchedEffect
        val width = windowSize.width.takeIf { it > 0 } ?: (1280 * density.density).toInt()
        val height = windowSize.height.takeIf { it > 0 } ?: (800 * density.density).toInt()
        val tabs = adminTabsFor(viewModel.enabledSpaces.value).filter { it != AdminTab.Onboarding }
        val executor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "admin-pages-warmup").apply {
                isDaemon = true
            }
        }
        val dispatcher = executor.asCoroutineDispatcher()
        // An error in a page copy only means that page is not warmed: it must never reach the user.
        val quiet = CoroutineExceptionHandler { _, e -> FileAppLogger.w(TAG, "Warm-up effect failed: ${e.message}") }
        try {
            withContext(dispatcher) {
                for (tab in tabs) {
                    if (warmupInBackground) {
                        Thread.currentThread().priority = Thread.MIN_PRIORITY
                        delay(WarmupPauseMs)
                    }
                    val start = System.nanoTime()
                    runCatching {
                        ImageComposeScene(width, height, Density(density.density, density.fontScale), coroutineContext = dispatcher + quiet) {
                            CompositionLocalProvider(
                                LocalPlatformContext provides platformContext,
                                LocalAppLocale provides locale,
                                LocalPageWarmup provides true,
                                LocalAdminBottomInset provides 80.dp,
                                LocalAdminFloatingButtons provides AdminFloatingButtons(),
                                LocalAdminMotion provides AppAppearanceState.animations,
                            ) {
                                MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
                                    Box(Modifier.fillMaxSize()) { WarmupPage(tab, viewModel, settingsManager) }
                                }
                            }
                        }.use { scene ->
                            // A few frames: the first lays out and draws, the next ones run the entrances.
                            for (frame in WarmupFrames) scene.render(frame)
                        }
                    }.onFailure { FileAppLogger.w(TAG, "Warm-up of $tab failed: ${it.message}") }
                    FileAppLogger.d(TAG, "Warmed $tab in ${(System.nanoTime() - start) / 1_000_000} ms")
                }
            }
        } finally {
            executor.shutdown()
            warmupDone.complete(Unit)
        }
    }
}

private const val TAG = "AdminPagesWarmup"

/** Frame times, in nanoseconds, drawn for each page. */
private val WarmupFrames = longArrayOf(0L, 16_000_000L, 250_000_000L, 600_000_000L, 1_200_000_000L)

/** The same pages as the admin tab switcher, with every action doing nothing. */
@Composable
private fun WarmupPage(tab: AdminTab, viewModel: EventManagerViewModel, settingsManager: SettingsManager) {
    val guests by viewModel.guests.collectAsState()
    val volunteers by viewModel.volunteers.collectAsState()
    val jobs by viewModel.jobs.collectAsState()
    val jobTypeConfigs by viewModel.jobTypeConfigs.collectAsState()
    val venues by viewModel.venues.collectAsState()
    val spaces by viewModel.enabledSpaces.collectAsState()
    when (tab) {
        AdminTab.Dashboard -> DashboardDesktopScreen(
            guests = guests,
            volunteers = volunteers,
            jobs = jobs,
            venues = venues,
            jobTypeConfigs = jobTypeConfigs,
            viewModel = viewModel,
            settings = settingsManager,
            adminTabs = adminTabsFor(spaces),
            onOpenTab = {},
            onOpenPosReport = {},
            onOpenGuestListPdf = {},
        )
        AdminTab.Guests -> DesktopGuestListWithViewModel(viewModel, onOpenInvites = {}, onOpenPdf = {})
        AdminTab.Invites -> DesktopGuestListWithViewModel(viewModel, invitesPage = true)
        AdminTab.Volunteers -> VolunteerScreen(
            volunteers = volunteers,
            volunteerJobs = jobs,
            venues = venues,
            jobTypeConfigs = jobTypeConfigs,
            onConfirmFutureEntry = { _, _ -> },
            scrollBehavior = settingsManager.getScrollBehavior(),
            viewModel = viewModel,
            onAddVolunteer = { _, _ -> },
            onUpdateVolunteer = {},
            onDeleteVolunteer = { _, _ -> },
        )
        AdminTab.Shifts -> JobTrackingScreen(
            jobs = jobs,
            volunteers = volunteers,
            jobTypeConfigs = jobTypeConfigs,
            venues = venues,
            scrollBehavior = settingsManager.getScrollBehavior(),
            onAddJob = {},
            onUpdateJob = {},
            onDeleteJob = {},
            driveImportAvailable = viewModel.isDriveShiftImportAvailable(),
            onImportJobs = { _, _ -> },
        )
        AdminTab.Benefits -> {
            val accountBalances by viewModel.accountBalances.collectAsState()
            BenefitsScreen(
                volunteers = volunteers,
                jobs = jobs,
                jobTypeConfigs = jobTypeConfigs,
                scrollBehavior = settingsManager.getScrollBehavior(),
                accountBalances = accountBalances,
                onOpenVolunteer = {},
            )
        }
        AdminTab.Settings -> SettingsScreen(viewModel = viewModel, modifier = Modifier.fillMaxSize())
        // Left out on purpose, see DesktopAdminPagesWarmup.
        AdminTab.Onboarding -> Unit
    }
}
