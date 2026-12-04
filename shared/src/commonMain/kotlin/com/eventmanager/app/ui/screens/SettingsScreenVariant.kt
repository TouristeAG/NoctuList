package com.eventmanager.app.ui.screens

/** Full admin settings vs. Billeterie subset (appearance, localization, animations, app info). */
enum class SettingsScreenVariant {
    Full,
    BilleterieBasic,
    PosBasic,
    /** Cloakroom subset: its own settings, NFC reader, announcements, localization, app info. */
    CloakroomBasic,
}
