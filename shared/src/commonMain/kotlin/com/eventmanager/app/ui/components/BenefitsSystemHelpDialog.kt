package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.utils.rankStringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.fadeThrough
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke

private enum class BenefitsHelpTab { Modes, Nova, Extras }

@Composable
fun BenefitsSystemHelpDialog(onDismiss: () -> Unit) {
    var selectedTab by remember { mutableStateOf(BenefitsHelpTab.Modes) }
    val scrollState = rememberScrollState()

    LaunchedEffect(selectedTab) {
        scrollState.scrollTo(0)
    }

    val motion = adminMotionOn()
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.benefits_help_dialog_title),
        subtitle = stringResource(Res.string.benefits_help_dialog_subtitle),
        maxWidth = 600.dp,
        scrollable = false,
        actions = { Action(text = stringResource(Res.string.got_it), onClick = { close() }) },
    ) {
        Text(
            text = rankStringResource(Res.string.benefits_help_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        MainSwitch(
            options = listOf(
                BenefitsHelpTab.Modes to stringResource(Res.string.benefits_help_tab_modes),
                BenefitsHelpTab.Nova to stringResource(Res.string.benefits_help_tab_nova),
                BenefitsHelpTab.Extras to stringResource(Res.string.benefits_help_tab_extras),
            ),
            selected = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier.fillMaxWidth(),
            segmentWidth = null,
        )
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeThrough(motion) },
            label = "benefitsHelpTab",
        ) { tab ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    BenefitsHelpTab.Modes -> BenefitsHelpModesTab()
                    BenefitsHelpTab.Nova -> BenefitsHelpNovaTab()
                    BenefitsHelpTab.Extras -> BenefitsHelpExtrasTab()
                }
            }
        }
    }
}

@Composable
private fun BenefitsHelpModesTab() {
    HelpBulletBlock(
        title = rankStringResource(Res.string.stellar_benefits),
        body = rankStringResource(Res.string.benefits_help_app_stellar)
    )
    HelpBulletBlock(
        title = stringResource(Res.string.manual_rewards),
        body = rankStringResource(Res.string.benefits_help_app_manual)
    )
}

@Composable
private fun BenefitsHelpNovaTab() {
    HelpSectionBlock(
        title = stringResource(Res.string.benefits_help_section_profité_title),
        body = rankStringResource(Res.string.benefits_help_section_profité_body)
    )
    Text(
        text = rankStringResource(Res.string.benefits_help_section_nova_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_profité_title),
        rationale = stringResource(Res.string.benefits_help_nova_profité_rationale),
        perks = stringResource(Res.string.benefits_help_nova_profité_perks)
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_non_profité_title),
        rationale = stringResource(Res.string.benefits_help_nova_non_profité_rationale),
        perks = stringResource(Res.string.benefits_help_nova_non_profité_perks)
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_photo_title),
        rationale = stringResource(Res.string.benefits_help_nova_photo_rationale),
        perks = stringResource(Res.string.benefits_help_nova_photo_perks)
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_meeting_title),
        rationale = rankStringResource(Res.string.benefits_help_nova_meeting_rationale),
        perks = stringResource(Res.string.benefits_help_nova_meeting_perks)
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_gd_event_title),
        rationale = stringResource(Res.string.benefits_help_nova_gd_event_rationale),
        perks = stringResource(Res.string.benefits_help_nova_gd_event_perks)
    )
    NovaHelpCard(
        title = stringResource(Res.string.benefits_help_nova_gd_asso_title),
        rationale = stringResource(Res.string.benefits_help_nova_gd_asso_rationale),
        perks = stringResource(Res.string.benefits_help_nova_gd_asso_perks)
    )
}

@Composable
private fun BenefitsHelpExtrasTab() {
    HelpSectionBlock(
        title = rankStringResource(Res.string.benefits_help_section_galaxie_title),
        body = rankStringResource(Res.string.benefits_help_section_galaxie_body)
    )
    HelpSectionBlock(
        title = rankStringResource(Res.string.benefits_help_section_orion_title),
        body = rankStringResource(Res.string.benefits_help_section_orion_body)
    )
    HelpSectionBlock(
        title = rankStringResource(Res.string.benefits_help_section_veteran_title),
        body = rankStringResource(Res.string.benefits_help_section_veteran_body)
    )
    HelpSectionBlock(
        title = stringResource(Res.string.benefits_help_section_timing_title),
        body = rankStringResource(Res.string.benefits_help_section_timing_body)
    )
    HelpSectionBlock(
        title = stringResource(Res.string.benefits_help_footer_title),
        body = rankStringResource(Res.string.benefits_help_footer_bullets)
    )
}

@Composable
private fun HelpSectionBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        MultilineBulletList(body)
    }
}

@Composable
private fun HelpBulletBlock(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = AdminShapes.row,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f)),
        border = BorderStroke(1.dp, adminBorderColor())
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            MultilineBulletList(body)
        }
    }
}

@Composable
private fun NovaHelpCard(title: String, rationale: String, perks: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = AdminShapes.row,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f)),
        border = BorderStroke(1.dp, adminBorderColor())
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MultilineBulletList(perks)
        }
    }
}

@Composable
private fun MultilineBulletList(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
    }
}
