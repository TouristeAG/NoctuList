package com.eventmanager.app.platform

actual fun playPhotoBoothSound(context: PlatformContext, kind: PhotoBoothSoundKind) {
    runCatching { playScanSound(PhotoBoothSound.samples(kind)) }
}
