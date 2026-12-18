package com.eventmanager.app.ui.desktop

/** Desktop shell → shared UI navigation hooks (keyboard shortcuts, menu bar). */
object DesktopNavigationHooks {
    var openSettingsTab: (() -> Unit)? = null
    var focusListSearch: (() -> Unit)? = null
    /** Closes the shell's own overlays; returns true when it closed one, so Escape is consumed only then. */
    var dismissOverlay: (() -> Boolean)? = null
    /** `true` = next tab, `false` = previous tab (wraps at ends). */
    var cycleAdminTab: ((forward: Boolean) -> Unit)? = null
    var onQuit: (() -> Unit)? = null
    /** Ends the PhotoBooth session and deletes its photos; the window close path calls it before quitting. */
    var endPhotoBoothSession: (() -> Unit)? = null
}
