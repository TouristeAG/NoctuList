package com.eventmanager.app.ui.screens

/** Full admin settings vs. Billeterie subset (appearance, localization, animations, app info). */
enum class SettingsScreenVariant {
    Full,
    BilleterieBasic,
    PosBasic,
    /** Cloakroom subset: its own settings, NFC reader, announcements, localization, app info. */
    CloakroomBasic,
    /** PhotoBooth subset: its own settings (camera, exit lock), appearance, localization, app info. */
    PhotoBoothBasic,
}

/** Variants that show their own rows, localization and app info only. */
val SettingsScreenVariant.keepsToOwnRows: Boolean
    get() = this == SettingsScreenVariant.CloakroomBasic || this == SettingsScreenVariant.PhotoBoothBasic
