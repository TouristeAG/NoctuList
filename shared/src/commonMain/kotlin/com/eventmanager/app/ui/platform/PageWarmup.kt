package com.eventmanager.app.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True while a page is drawn only to load its code, texts and fonts ahead of time, during the
 * startup screen (desktop: DesktopAdminPagesWarmup, Android: AndroidAdminPagesWarmup). Nobody
 * sees that copy, so an effect that talks to the server, consumes a request or marks something
 * as seen must skip its work when this is true.
 */
val LocalPageWarmup = staticCompositionLocalOf { false }

/**
 * The startup screen waits for the admin pages to be loaded, but never longer than this after it
 * appeared: on a slow machine the rest is loaded once the app is open.
 */
const val PageWarmupMaxWaitMs = 6_000L
