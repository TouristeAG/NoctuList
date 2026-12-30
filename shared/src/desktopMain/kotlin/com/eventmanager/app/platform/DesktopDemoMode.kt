package com.eventmanager.app.platform

import com.eventmanager.app.data.demo.DemoDataSeeder
import com.eventmanager.app.data.demo.DemoMode
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseConfiguredOrg
import com.eventmanager.app.data.remote.FirebaseConfiguredOrgCodec
import com.eventmanager.app.data.sync.SettingsManager
import java.io.File
import java.util.prefs.Preferences
import kotlinx.coroutines.runBlocking

/**
 * The demo profile of the desktop app. A marker file in the real data folder switches the next
 * launch to its own data folder (`~/.noctulist/demo`) and its own settings node, so the demo
 * never reads or writes the real database or settings. Quitting removes the marker and
 * relaunches on the real profile; the demo data stays for next time.
 */
object DesktopDemoMode {
    private val realDataDir: File get() = File(System.getProperty("user.home"), ".noctulist")
    private val marker: File get() = File(realDataDir, "demo-mode")

    /** Read once: switching profile mid-run would mix the two. */
    val active: Boolean by lazy { marker.isFile }

    val dataDir: File get() = File(realDataDir, "demo")

    fun preferencesNode(realNode: String): String = "$realNode-demo"

    /** Copied into the demo so it opens in the language and look just picked in the setup. */
    private val carriedKeys = listOf("language", "theme_mode", "color_theme")

    /** Marks the next launch as demo, carries the look over, then relaunches. */
    fun start(): String? {
        return runCatching {
            realDataDir.mkdirs()
            val real = Preferences.userRoot().node(desktopRealPreferencesNode())
            val demo = Preferences.userRoot().node(preferencesNode(desktopRealPreferencesNode()))
            carriedKeys.forEach { key -> real.get(key, null)?.let { demo.put(key, it) } }
            demo.flush()
            marker.writeText("demo\n")
            if (!DesktopRelaunch.relaunchAfterExit()) DesktopRelaunch.quit()
            null
        }.getOrElse { it.message ?: it.toString() }
    }

    /** Back to the real profile on the next launch. */
    fun quit() {
        runCatching { marker.delete() }
        if (!DesktopRelaunch.relaunchAfterExit()) DesktopRelaunch.quit()
    }

    /**
     * Called at startup in demo mode, before any screen: turns off every remote backend and,
     * the first time, fills the demo database and skips the setup. The demo runs as a Firebase
     * organisation (the offline demo backend answers for it, nothing is sent) with every space
     * turned on, so all of the app can be tried.
     */
    fun prepare(platformContext: PlatformContext, settings: SettingsManager) {
        DemoMode.active = true
        settings.setBackendType(BackendType.FIREBASE)
        if (settings.getFirebaseOrgId().isBlank()) {
            settings.setFirebaseConfiguredOrgs(
                listOf(
                    FirebaseConfiguredOrg(
                        orgId = DEMO_ORG_ID,
                        colorArgb = FirebaseConfiguredOrgCodec.defaultColorForIndex(0),
                        displayName = DEMO_ORG_NAME,
                        localOnly = true,
                    ),
                ),
            )
            settings.setFirebaseOrgId(DEMO_ORG_ID)
        }
        val defaultsMarker = File(dataDir, "demo-defaults-v1")
        if (!defaultsMarker.isFile) {
            settings.setTicketingSpaceEnabled(true)
            settings.setPosSpaceEnabled(true)
            settings.setCloakroomSpaceEnabled(true)
            settings.setPhotoBoothSpaceEnabled(true)
            settings.setOnboardingSpaceEnabled(true)
            runCatching { dataDir.mkdirs(); defaultsMarker.writeText("1\n") }
        }
        if (!settings.isSetupWizardCompleted()) {
            runBlocking { DemoDataSeeder.seed(createDatabase(platformContext)) }
            settings.setSetupWizardCompleted(true)
        }
    }

    private const val DEMO_ORG_ID = "collectif-hibou-demo"
    private const val DEMO_ORG_NAME = "Collectif Hibou"
}
