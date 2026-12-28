package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.ui.screens.billetterie.BilleterieCounterCard
import com.eventmanager.app.ui.screens.billetterie.HomeSize
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

/** The Dashboard shows the same people counter as the Billetterie, inside its own card. */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun DashboardCounter(viewModel: EventManagerViewModel, settings: SettingsManager, modifier: Modifier = Modifier, size: HomeSize = HomeSize.Desktop) {
    DashboardCard(modifier) {
        BilleterieCounterCard(viewModel, size, framed = false)
    }
}
