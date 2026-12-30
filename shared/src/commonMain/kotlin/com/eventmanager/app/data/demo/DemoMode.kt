package com.eventmanager.app.data.demo

/**
 * True while the desktop app runs the demo profile: its own data folder and settings, made-up
 * data, and no remote backend at all. Set once at startup, before any screen or sync.
 */
object DemoMode {
    var active: Boolean = false

    /** Display name used when the demo opens the admin pages without a badge. */
    const val DEMO_ADMIN_NAME = "Noémie Castella"
}
