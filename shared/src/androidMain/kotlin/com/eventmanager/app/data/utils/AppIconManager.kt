package com.eventmanager.app.data.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import com.eventmanager.app.ui.brand.BrandIconStyles

/**
 * Switches the launcher icon. Each icon is an activity-alias in the manifest; exactly one of
 * them must be enabled, otherwise the launcher shows the app twice or not at all.
 */
class AppIconManager(private val context: Context) {

    companion object {
        const val DEFAULT_ICON = AppIconStyles.DEFAULT

        /** Launcher icon style keys, in the order of the picker. */
        val ALL_ICON_STYLES: List<String> = BrandIconStyles.ALL.map { it.key }

        // Activity-alias android:name values in AndroidManifest.xml. The names are historical
        // (they date from the old icon set) and must stay: a home screen shortcut points at one.
        private val ICON_SUFFIX_MAP = mapOf(
            "sunset_light" to "LauncherIconLight",
            "sunset_dark" to "LauncherIconDark",
            "blue_light" to "LauncherIconLightBlue",
            "blue_dark" to "LauncherIconDeepBlue",
            "green_light" to "LauncherIconGreenLight",
            "green_dark" to "LauncherIconBlueOcean",
            "gray_light" to "LauncherIconLightLegacy",
            "gray_dark" to "LauncherIconDarkLegacy",
            "purple_light" to "LauncherIconLightViolet",
            "purple_dark" to "LauncherIconViolet",
            "brown_light" to "LauncherIconPurple",
            "brown_dark" to "LauncherIconBraun",
            "violet_light" to "LauncherIconPink",
            "violet_dark" to "LauncherIconVioletDark",
            "orange_full" to "LauncherIconOrange",
            "paper" to "LauncherIconPaper",
            "ink" to "LauncherIconInk",
        )
    }

    private val packageManager: PackageManager get() = context.packageManager

    private fun component(style: String): ComponentName? =
        ICON_SUFFIX_MAP[style]?.let { ComponentName(context.packageName, "${context.packageName}.$it") }

    /**
     * An alias the app never touched is in the "default" state, which means "as the manifest
     * says": only the default icon is enabled there.
     */
    private fun isEnabled(style: String): Boolean {
        val component = component(style) ?: return false
        return when (packageManager.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> style == DEFAULT_ICON
            else -> false
        }
    }

    /** Keys of every icon the launcher currently shows. More than one means a duplicate. */
    fun enabledIcons(): Set<String> = ALL_ICON_STYLES.filter { isEnabled(it) }.toSet()

    /**
     * Makes [iconType] the only launcher icon. Every other alias is turned off, the default one
     * included: leaving it on is what showed the app twice. Does nothing when the phone is
     * already in that state. Returns false when the system refused the change.
     */
    fun setAppIcon(iconType: String): Boolean {
        val plan = AppIconStyles.planSwitch(iconType, enabledIcons(), ALL_ICON_STYLES)
        if (plan.isEmpty) return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // One call: the launcher sees a single change, never zero or two icons in between.
                val settings = plan.enable.mapNotNull { setting(it, PackageManager.COMPONENT_ENABLED_STATE_ENABLED) } +
                    plan.disable.mapNotNull { setting(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
                packageManager.setComponentEnabledSettings(settings)
            } else {
                // Enable first so there is never a moment without an icon.
                plan.enable.forEach { setState(it, PackageManager.COMPONENT_ENABLED_STATE_ENABLED) }
                plan.disable.forEach { setState(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
            }
            true
        } catch (e: Exception) {
            println("AppIconManager: could not switch the launcher icon to $iconType: ${e.message}")
            false
        }
    }

    private fun setting(style: String, state: Int): PackageManager.ComponentEnabledSetting? =
        component(style)?.let { PackageManager.ComponentEnabledSetting(it, state, PackageManager.DONT_KILL_APP) }

    private fun setState(style: String, state: Int) {
        val component = component(style) ?: return
        packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
    }

    fun isSystemDarkMode(): Boolean {
        return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** [current] in the variant matching the system brightness. */
    fun getSystemAdaptedIcon(current: String = DEFAULT_ICON): String =
        AppIconStyles.siblingFor(current, isSystemDarkMode())

    /** The icon shown now; the default one when the state is broken (none or several). */
    fun getCurrentEnabledIcon(): String = enabledIcons().singleOrNull() ?: DEFAULT_ICON
}
