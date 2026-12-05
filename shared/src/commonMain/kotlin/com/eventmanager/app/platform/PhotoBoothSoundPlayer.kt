package com.eventmanager.app.platform

enum class PhotoBoothSoundKind { TICK, LAST_TICK, SHUTTER }

/** Plays one photo booth sound. Returns at once and never throws, whatever the audio device does. */
expect fun playPhotoBoothSound(context: PlatformContext, kind: PhotoBoothSoundKind)
