package com.eventmanager.app.ui.components

import android.os.Build

actual val backgroundBlurSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
