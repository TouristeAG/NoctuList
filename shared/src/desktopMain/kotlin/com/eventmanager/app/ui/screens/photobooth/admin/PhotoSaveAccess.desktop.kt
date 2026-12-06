package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.runtime.Composable

private val Granted = PhotoSaveAccess { onResult -> onResult(true) }

/** A computer asks nothing before the save window. */
@Composable
internal actual fun rememberPhotoSaveAccess(): PhotoSaveAccess = Granted
