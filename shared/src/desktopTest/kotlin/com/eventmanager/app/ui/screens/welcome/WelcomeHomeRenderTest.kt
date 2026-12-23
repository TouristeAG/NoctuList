package com.eventmanager.app.ui.screens.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.screens.WelcomeForm
import com.eventmanager.app.ui.screens.WelcomeHome
import com.eventmanager.app.ui.screens.WelcomeSpace
import com.eventmanager.app.ui.screens.WelcomeSyncState
import com.eventmanager.app.ui.screens.WelcomeUpdateOffer
import com.eventmanager.app.ui.screens.welcomeSpaces
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the home screen on every form. Set WELCOME_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class WelcomeHomeRenderTest {
    private fun paint(
        name: String,
        width: Int,
        height: Int,
        form: WelcomeForm,
        dark: Boolean = false,
        spaceCount: Int = 4,
        sync: WelcomeSyncState = WelcomeSyncState.Synced,
        adminSyncing: Boolean = false,
        update: Boolean = false,
        hoverAt: Offset? = null,
    ) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("welcome-render").toFile())
        val settings = SettingsManager(context)
        val on = {}
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides true) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                            AppBackgroundAnimation(style = settings.getBackgroundAnimationStyle(), opacity = settings.getBackgroundAnimationOpacity(), settingsManager = settings, isDesktop = form == WelcomeForm.Desktop)
                            WelcomeHome(
                                appName = "NoctuList",
                                form = form,
                                spaces = welcomeSpaces(on, on, on.takeIf { spaceCount > 2 }, on.takeIf { spaceCount > 3 }),
                                onAdminSelected = on,
                                lastSpace = WelcomeSpace.Ticketing,
                                syncState = sync,
                                adminSyncing = adminSyncing,
                                update = if (update) WelcomeUpdateOffer("3.6.1", "3.6.0", on) else null,
                                versionName = if (form == WelcomeForm.Desktop) "3.6.0" else null,
                            )
                        }
                    }
                }
            }.use { scene ->
                (0..30).forEach { scene.render(it * 100_000_000L) }
                hoverAt?.let {
                    scene.sendPointerEvent(PointerEventType.Move, it)
                    (31..40).forEach { t -> scene.render(t * 100_000_000L) }
                }
                scene.render(4_100_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("WELCOME_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 20_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun desktop() = paint("desktop", 1440, 900, WelcomeForm.Desktop, hoverAt = Offset(420f, 560f))
    @Test fun desktopDarkUpdate() = paint("desktop-dark-update", 1440, 900, WelcomeForm.Desktop, dark = true, update = true)
    @Test fun desktopSmallWindow() = paint("desktop-small", 1000, 680, WelcomeForm.Desktop, spaceCount = 3, sync = WelcomeSyncState.Syncing, adminSyncing = true)
    @Test fun tabletLandscape() = paint("tablet-landscape", 1194, 834, WelcomeForm.Tablet, dark = true)
    @Test fun tabletPortrait() = paint("tablet-portrait", 834, 1194, WelcomeForm.Tablet, spaceCount = 3)
    @Test fun phone() = paint("phone", 390, 844, WelcomeForm.Phone, dark = true)
    @Test fun phoneTwoSpacesUpdate() = paint("phone-two-update", 390, 844, WelcomeForm.Phone, spaceCount = 2, update = true)
    @Test fun phoneSyncing() = paint("phone-syncing", 390, 844, WelcomeForm.Phone, sync = WelcomeSyncState.Syncing, adminSyncing = true)
    @Test fun smallPhoneUpdate() = paint("phone-small-update", 360, 640, WelcomeForm.Phone, update = true)
    @Test fun phoneLandscape() = paint("phone-landscape", 844, 390, WelcomeForm.Phone)
}
