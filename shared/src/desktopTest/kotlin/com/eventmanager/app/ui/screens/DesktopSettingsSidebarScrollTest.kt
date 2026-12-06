package com.eventmanager.app.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class DesktopSettingsSidebarScrollTest {
    @Test
    fun theCategoryListScrollsInAShortWindow() {
        val state = ScrollState(0)
        val items = DesktopSettingsNav.entries.map { DesktopSettingsNavItem(it, it.name, Icons.Default.Info) }
        val scene = ImageComposeScene(width = 252, height = 320, density = Density(1f)) {
            MaterialTheme {
                DesktopSettingsSidebar(
                    items = items,
                    selected = DesktopSettingsNav.SyncConnection,
                    onSelect = {},
                    subtitle = null,
                    scrollState = state,
                )
            }
        }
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
}
