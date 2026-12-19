package com.eventmanager.app.ui.components.settings.nav

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsNavLabelsTest {
    @Test
    fun everyPageAndChildHasALabelAndIcon() {
        SettingsGroupId.entries.forEach { settingsGroupTitleRes(it) }
        SettingsPageId.entries.forEach {
            settingsPageTitleRes(it)
            settingsPageIcon(it)
        }
        SettingsChildId.entries.forEach { settingsChildTitleRes(it) }
    }

    @Test
    fun childrenOfOnePageHaveDistinctLabels() {
        val nav = buildSettingsNav(
            SettingsNavInput(
                variant = com.eventmanager.app.ui.screens.SettingsScreenVariant.Full,
                isFirebase = true, isDesktop = true, photoBoothEnabled = true,
                onboardingEnabled = true,
                posEnabled = true, cloakroomEnabled = true, guestFormsEnabled = true,
            )
        )
        nav.flatMap { it.pages }.forEach { page ->
            val labels = page.children.map { settingsChildTitleRes(it) }
            assertEquals(labels.size, labels.toSet().size, "${page.id}")
        }
    }
}
