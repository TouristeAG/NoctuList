package com.eventmanager.app.platform

/** Desktop: the system alert sound, so a card that appears behind other windows is still heard. */
actual fun playAnnouncementReceivedFeedback(context: PlatformContext) {
    runCatching { java.awt.Toolkit.getDefaultToolkit().beep() }
}
