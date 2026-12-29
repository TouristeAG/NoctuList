package com.eventmanager.app.ui.components.admin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** A drop-down field inside an admin window must still open when clicked (gender field). */
class AdminDialogDropdownTest {

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
    private fun dropdownOpens(sheet: Boolean): Boolean {
        val context = PlatformContext(Files.createTempDirectory("dialogs-dropdown").toFile())
        var opened = false
        var center = Offset.Zero
        ImageComposeScene(width = 900, height = 800, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminSheetOverride provides sheet) {
                EventManagerTheme(themeMode = ThemeMode.LIGHT) {
                    AdminDialog(onDismissRequest = {}, title = "Bénévole") {
                        var expanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = it; if (it) opened = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Genre") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                                    .onGloballyPositioned { center = it.boundsInWindow().center },
                            )
                            AdminDropdownTapArea(expanded = expanded) { expanded = !expanded; if (expanded) opened = true }
                            }
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                DropdownMenuItem(text = { Text("Femme") }, onClick = { expanded = false })
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            (0..20).forEach { scene.render(it * 100_000_000L) }
            scene.sendPointerEvent(PointerEventType.Move, center)
            scene.render(2_100_000_000L)
            scene.sendPointerEvent(PointerEventType.Press, center, buttons = PointerButtons(isPrimaryPressed = true))
            scene.render(2_150_000_000L)
            // A real mouse or trackpad click often moves by a pixel or two before release.
            val moved = center + Offset(3f, 1f)
            scene.sendPointerEvent(PointerEventType.Move, moved, buttons = PointerButtons(isPrimaryPressed = true))
            scene.render(2_170_000_000L)
            scene.sendPointerEvent(PointerEventType.Release, moved)
            (0..5).forEach { scene.render(2_200_000_000L + it * 50_000_000L) }
        }
        return opened
    }

    @Test
    fun dropdownOpensInCenteredWindow() = assertTrue(dropdownOpens(sheet = false), "drop-down did not open in the centred window")

    @Test
    fun dropdownOpensInSheet() = assertTrue(dropdownOpens(sheet = true), "drop-down did not open in the sheet")
}
