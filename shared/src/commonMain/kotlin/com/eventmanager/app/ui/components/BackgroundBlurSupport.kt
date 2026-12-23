package com.eventmanager.app.ui.components

/** False where Modifier.blur does nothing (Android before 12): the blur setting is then hidden. */
expect val backgroundBlurSupported: Boolean
