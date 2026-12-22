package com.eventmanager.app.ui.screens

import androidx.compose.runtime.Composable
import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.no_rank
import com.eventmanager.app.ui.screens.benefits.BenefitsPage
import org.jetbrains.compose.resources.stringResource

@Composable
fun getRankDisplayName(rank: VolunteerRank?): String {
    return when (rank) {
        VolunteerRank.SPECIAL -> RankNames.display(rank, "✨SPECIAL✨")
        else -> RankNames.customOrNull(rank) ?: rank?.name ?: stringResource(Res.string.no_rank)
    }
}

/**
 * Admin "Avantages" page: an overview of the benefits handed out (active now and owed later),
 * per rank, and the volunteers behind them. One person's detail lives on their profile, which
 * [onOpenVolunteer] opens.
 */
@Composable
fun BenefitsScreen(
    volunteers: List<Volunteer>,
    jobs: List<Job> = emptyList(),
    jobTypeConfigs: List<JobTypeConfig> = emptyList(),
    scrollBehavior: String = SettingsManager.FULL_SCROLL,
    accountBalances: Map<AccountHolderKey, Double> = emptyMap(),
    onOpenVolunteer: ((Volunteer) -> Unit)? = null,
) {
    BenefitsPage(
        volunteers = volunteers,
        jobs = jobs,
        jobTypeConfigs = jobTypeConfigs,
        accountBalances = accountBalances,
        scrollBehavior = scrollBehavior,
        onOpenVolunteer = onOpenVolunteer,
    )
}
