package com.eventmanager.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.eventmanager.app.ui.components.settings.nav.SettingsNavInput
import com.eventmanager.app.ui.components.settings.nav.SettingsNavTarget
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.components.settings.nav.buildSettingsNav
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class DesktopSettingsSidebarScrollTest {
    private val groups = buildSettingsNav(
        SettingsNavInput(
            variant = SettingsScreenVariant.Full,
            isFirebase = true,
            isDesktop = true,
            photoBoothEnabled = true,
            onboardingEnabled = false,
            posEnabled = true,
            cloakroomEnabled = true,
            guestFormsEnabled = true,
        )
    )

    private fun scene(state: ScrollState, expanded: Set<SettingsPageId>, height: Int) =
        ImageComposeScene(width = 252, height = height, density = Density(1f)) {
            MaterialTheme {
                DesktopSettingsSidebar(
                    groups = groups,
                    selected = SettingsNavTarget(SettingsPageId.Association),
                    expanded = expanded,
                    onToggleExpanded = {},
                    onSelect = {},
                    animated = false,
                    scrollState = state,
                )
            }
        }

    private fun maxScroll(expanded: Set<SettingsPageId>): Int {
        val state = ScrollState(0)
        val scene = scene(state, expanded, height = 320)
        try {
            repeat(5) { scene.render(it * 16_000_000L) }
            return state.maxValue
        } finally {
            scene.close()
        }
    }

    @Test
    fun theCategoryListScrollsInAShortWindow() {
        val state = ScrollState(0)
        val everyCategoryOpen = groups.flatMap { it.pages }.filter { it.expandable }.map { it.id }.toSet()
        val scene = scene(state, everyCategoryOpen, height = 320)
        try {
            var frame = 0L
            fun renderFor(frames: Int) = repeat(frames) { scene.render(frame++ * 16_000_000L) }
            renderFor(5)
            assertTrue(state.maxValue > 0, "the items overflow 320 px but the list cannot scroll")
            repeat(5) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(120f, 250f), scrollDelta = Offset(0f, 3f))
                renderFor(30)
            }
            assertTrue(state.value > 0, "the mouse wheel did not move the list")
        } finally {
            scene.close()
        }
    }

    @Test
    fun childrenTakeRoomOnlyWhenTheirCategoryIsOpen() {
        val closed = maxScroll(emptySet())
        val syncOpen = maxScroll(setOf(SettingsPageId.Sync))
        // Three sub-categories of 34 px each.
        assertTrue(syncOpen >= closed + 3 * 34, "closed=$closed, open=$syncOpen")
    }

    @Test
    fun aCategoryWithoutChildrenDoesNotOpen() {
        assertTrue(maxScroll(setOf(SettingsPageId.Spaces)) == maxScroll(emptySet()))
    }
}
