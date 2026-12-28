package com.eventmanager.app.ui.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eventmanager.app.data.sync.SettingsManager
import java.util.Locale

/**
 * Drives live theme/locale refresh on desktop (Android recreates the activity instead).
 */
object AppAppearanceState {
    var localeCode by mutableStateOf<String?>(null)
    var themeMode by mutableStateOf<String?>(null)
    /** Bumped when language changes so observers can refresh translated strings. */
    var refreshNonce by mutableIntStateOf(0)
    /** Theme / color palette changes — refreshes MaterialTheme only. */
    var themeRefreshNonce by mutableIntStateOf(0)
    /** Blur behind the admin pages (0 to 1). Changes apply at once, without a refresh. */
    var backgroundBlur by mutableFloatStateOf(SettingsManager.DEFAULT_BACKGROUND_BLUR)
    /** Opacity of the admin cards, pills and fields (MIN_UI_OPACITY to 1). */
    var uiOpacity by mutableFloatStateOf(SettingsManager.DEFAULT_UI_OPACITY)
    /** The same two for the Billetterie, which has its own look. */
    var billeterieBlur by mutableFloatStateOf(SettingsManager.DEFAULT_BACKGROUND_BLUR)
    var billeterieUiOpacity by mutableFloatStateOf(SettingsManager.DEFAULT_UI_OPACITY)
    /** And for the POS, the Vestiaire and the PhotoBooth, each with its own look. */
    var posBlur by mutableFloatStateOf(SettingsManager.DEFAULT_BACKGROUND_BLUR)
    var posUiOpacity by mutableFloatStateOf(SettingsManager.DEFAULT_UI_OPACITY)
    var cloakroomBlur by mutableFloatStateOf(SettingsManager.DEFAULT_BACKGROUND_BLUR)
    var cloakroomUiOpacity by mutableFloatStateOf(SettingsManager.DEFAULT_UI_OPACITY)
    var photoBoothBlur by mutableFloatStateOf(SettingsManager.DEFAULT_BACKGROUND_BLUR)
    var photoBoothUiOpacity by mutableFloatStateOf(SettingsManager.DEFAULT_UI_OPACITY)
    /** The "Animations" setting. Read by every animated piece of the app, so a change applies at once. */
    var animations by mutableStateOf(true)

    /** Reads the background blur and UI opacity once at start, before the pages draw (4.0 defaults first). */
    fun loadAdminLook(settings: SettingsManager) {
        settings.applyVersion4LookDefaultsIfNeeded()
        backgroundBlur = settings.getBackgroundBlur()
        uiOpacity = settings.getUiOpacity()
        billeterieBlur = settings.getBilleterieBackgroundBlur()
        billeterieUiOpacity = settings.getBilleterieUiOpacity()
        posBlur = settings.getPosBackgroundBlur()
        posUiOpacity = settings.getPosUiOpacity()
        cloakroomBlur = settings.getCloakroomBackgroundBlur()
        cloakroomUiOpacity = settings.getCloakroomUiOpacity()
        photoBoothBlur = settings.getPhotoBoothBackgroundBlur()
        photoBoothUiOpacity = settings.getPhotoBoothUiOpacity()
        animations = settings.isPageAnimationsEnabled()
    }

    fun setAnimations(settings: SettingsManager, enabled: Boolean) {
        settings.setPageAnimationsEnabled(enabled)
        animations = enabled
    }

    fun notifyLocaleChanged(languageCode: String) {
        localeCode = languageCode
        refreshNonce++
        applyPlatformLocale(languageCode)
    }

    fun notifyThemeAppearanceChanged(themeModeValue: String? = null) {
        themeModeValue?.let { themeMode = it }
        themeRefreshNonce++
    }

    @Deprecated("Use notifyLocaleChanged or notifyThemeAppearanceChanged", ReplaceWith("notifyLocaleChanged(languageCode)"))
    fun notifyLocaleAndThemeChanged(languageCode: String, themeModeValue: String) {
        notifyLocaleChanged(languageCode)
        notifyThemeAppearanceChanged(themeModeValue)
    }

    @Deprecated("Use notifyThemeAppearanceChanged", ReplaceWith("notifyThemeAppearanceChanged(themeModeValue)"))
    fun notifyThemeChanged(themeModeValue: String) {
        notifyThemeAppearanceChanged(themeModeValue)
    }
}

fun localeFromLanguageCode(languageCode: String): Locale = when {
    languageCode.equals("en", ignoreCase = true) -> Locale("en", "GB")
    languageCode.contains("-") -> languageCode.split("-", limit = 2).let { Locale(it[0], it[1]) }
    languageCode.contains("_") -> languageCode.split("_", limit = 2).let { Locale(it[0], it[1]) }
    else -> Locale(languageCode)
}

internal expect fun applyPlatformLocale(languageCode: String)

fun bootstrapAppLocale(languageCode: String) {
    AppAppearanceState.localeCode = languageCode
    applyPlatformLocale(languageCode)
}
