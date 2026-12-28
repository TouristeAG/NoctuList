package com.eventmanager.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.FileAppLogger
import com.eventmanager.app.platform.elapsedRealtimeMs
import com.eventmanager.app.ui.components.admin.AdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.components.admin.LocalAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.navigation.AdminTab
import com.eventmanager.app.ui.navigation.adminTabsFor
import com.eventmanager.app.ui.platform.AppAppearanceState
import com.eventmanager.app.ui.platform.LocalPageWarmup
import com.eventmanager.app.ui.screens.SettingsScreen
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay

/** Once per run of the app: a rotation during the startup screen does not load the pages again. */
@Volatile
private var warmupFinished = false

/** Time each page stays composed, so its entrance animations run a few frames too. */
private const val WarmupPageMs = 250L

/**
 * The first time a page opens, Android runs its code for the first time, slowly, and the page
 * reads its texts, icons and fonts: the first tap on a tab freezes the screen for a moment,
 * later visits are fluid. While the startup screen shows, this draws every admin page once,
 * one after the other, hidden behind it, so that work is done before the user first taps.
 *
 * Android has no off-screen drawing like the desktop, so the pages are composed in the real
 * window, invisible, and ignore touches and the screen reader. They are drawn under
 * [LocalPageWarmup], so the effects that talk to the server skip their work. Intégration is left
 * out: opening its board writes on the server. [onFinished] is called once every page is done.
 */
@Composable
internal fun AndroidAdminPagesWarmup(viewModel: EventManagerViewModel, onFinished: () -> Unit) {
    val finish by rememberUpdatedState(onFinished)
    if (warmupFinished) {
        LaunchedEffect(Unit) { finish() }
        return
    }
    val tabs = remember { adminTabsFor(viewModel.enabledSpaces.value).filter { it != AdminTab.Onboarding } }
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(index) {
        if (index >= tabs.size) {
            warmupFinished = true
            finish()
            return@LaunchedEffect
        }
        val start = elapsedRealtimeMs()
        // The page was composed in this frame: let it lay out, draw and start its entrance.
        withFrameNanos { }
        withFrameNanos { }
        delay(WarmupPageMs)
        FileAppLogger.d(TAG, "Warmed ${tabs[index]} in ${elapsedRealtimeMs() - start} ms")
        index++
    }
    val tab = tabs.getOrNull(index) ?: return
    val floatingButtons = remember { AdminFloatingButtons() }
    Box(
        Modifier
            .fillMaxSize()
            .alpha(0f)
            .clearAndSetSemantics { }
            // Consumed before the hidden page sees them: a tap on the startup screen does nothing.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            },
    ) {
        CompositionLocalProvider(
            LocalPageWarmup provides true,
            LocalAdminBottomInset provides 64.dp,
            LocalAdminFloatingButtons provides floatingButtons,
            LocalAdminMotion provides AppAppearanceState.animations,
        ) {
            key(tab) { WarmupPage(tab, viewModel) }
        }
    }
}

private const val TAG = "AdminPagesWarmup"

/** The same pages as the admin tab switcher, with every action doing nothing. */
@Composable
private fun WarmupPage(tab: AdminTab, viewModel: EventManagerViewModel) {
    when (tab) {
        AdminTab.Dashboard -> DashboardScreenWithViewModel(viewModel)
        AdminTab.Guests -> GuestListScreenWithViewModel(viewModel, onOpenInvites = {}, onOpenPdf = {})
        AdminTab.Invites -> GuestListScreenWithViewModel(viewModel, invitesPage = true)
        AdminTab.Volunteers -> VolunteerScreenWithViewModel(viewModel)
        AdminTab.Shifts -> JobTrackingScreenWithViewModel(viewModel)
        AdminTab.Benefits -> BenefitsScreenWithViewModel(viewModel)
        AdminTab.Settings -> SettingsScreen(viewModel = viewModel, modifier = Modifier.fillMaxSize())
        // Left out on purpose, see AndroidAdminPagesWarmup.
        AdminTab.Onboarding -> Unit
    }
}
