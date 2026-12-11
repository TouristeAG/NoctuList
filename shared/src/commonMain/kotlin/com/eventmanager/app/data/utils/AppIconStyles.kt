package com.eventmanager.app.data.utils

import com.eventmanager.app.ui.brand.BrandIconStyles

object AppIconStyles {
    const val DEFAULT = BrandIconStyles.DEFAULT_KEY
    val ALL_ICON_STYLES: Set<String> = BrandIconStyles.KEYS

    /**
     * Keys saved by versions before the 2026 logo. Each old icon became the new one that
     * reuses its launcher alias, so the home screen shortcut survives the update.
     */
    private val LEGACY_KEYS = mapOf(
        "white" to "sunset_light",
        "light" to "sunset_light",
        "black" to "sunset_dark",
        "dark" to "sunset_dark",
        "dark_blue" to "blue_dark",
        "deep_blue" to "blue_dark",
        "dark_turquoise" to "green_dark",
        "blue_ocean" to "green_dark",
        "brown" to "brown_dark",
        "braun" to "brown_dark",
        "creme_black" to "brown_light",
        "dark_violet" to "purple_dark",
        "purple" to "purple_dark",
        "dark_legacy" to "gray_dark",
        "light_legacy" to "gray_light",
        "light_blue" to "blue_light",
        "light_violet" to "purple_light",
        "violet" to "purple_light",
        "orange" to "orange_full",
        "pink" to "violet_light",
    )

    fun migrate(raw: String): String = when {
        raw in ALL_ICON_STYLES -> raw
        else -> LEGACY_KEYS[raw] ?: DEFAULT
    }

    /** The same icon for the other system brightness, or the key itself when it has no sibling. */
    fun siblingFor(key: String, dark: Boolean): String {
        val wanted = when {
            key.endsWith("_light") || key.endsWith("_dark") ->
                key.substringBeforeLast('_') + if (dark) "_dark" else "_light"
            key == "paper" || key == "ink" -> if (dark) "ink" else "paper"
            else -> key
        }
        return if (wanted in ALL_ICON_STYLES) wanted else key
    }

    /** Launcher entries to turn on and off so that [target] is the only one left. */
    data class SwitchPlan(val enable: List<String>, val disable: List<String>) {
        val isEmpty: Boolean get() = enable.isEmpty() && disable.isEmpty()
    }

    /**
     * [enabledNow] holds the keys whose launcher entry is currently shown. The plan only lists
     * entries whose state has to change, so a phone already in the right state is left alone.
     */
    fun planSwitch(target: String, enabledNow: Set<String>, all: Collection<String> = ALL_ICON_STYLES): SwitchPlan {
        val wanted = if (target in all) target else DEFAULT
        return SwitchPlan(
            enable = if (wanted in enabledNow) emptyList() else listOf(wanted),
            disable = all.filter { it != wanted && it in enabledNow },
        )
    }
}
