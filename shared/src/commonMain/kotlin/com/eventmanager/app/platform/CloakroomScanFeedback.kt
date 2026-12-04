package com.eventmanager.app.platform

/** Short beep and/or vibration after a cloakroom card scan. Desktop ignores [vibrate]. */
expect fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean)
