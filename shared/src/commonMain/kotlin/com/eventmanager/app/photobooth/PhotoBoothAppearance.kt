package com.eventmanager.app.photobooth

/** A look put together by hand. [film] null means no colour change. [grain] and [vignette] are 0..1. */
data class ManualLook(
    val film: FilmStock?,
    val grain: Float,
    val vignette: Float,
    val frame: PrintFrame,
    val dateStamp: DateStampStyle,
)

/** The organisation's appearance setting: a museum camera, a manual look, or no filter at all. */
sealed interface PhotoBoothAppearance {
    data class Camera(val id: String) : PhotoBoothAppearance
    data class Manual(val look: ManualLook) : PhotoBoothAppearance
    data object None : PhotoBoothAppearance

    fun encode(): String = when (this) {
        is Camera -> "$CAMERA$id"
        is Manual -> MANUAL + listOf(look.film?.name ?: NO_FILM, look.grain, look.vignette, look.frame.name, look.dateStamp.name)
            .joinToString(SEPARATOR)
        None -> NONE
    }

    companion object {
        val DEFAULT = Camera(VintageCameras.DEFAULT_ID)

        private const val CAMERA = "camera:"
        private const val MANUAL = "manual:"
        private const val NONE = "none"
        private const val NO_FILM = "-"
        private const val SEPARATOR = "|"

        /** Reads a stored setting. Anything blank, unknown or malformed gives [DEFAULT]. */
        fun decode(raw: String?): PhotoBoothAppearance {
            if (raw == null) return DEFAULT
            return when {
                raw == NONE -> None
                raw.startsWith(CAMERA) -> raw.removePrefix(CAMERA).takeIf { VintageCameras.byId(it) != null }?.let(::Camera)
                raw.startsWith(MANUAL) -> decodeManual(raw.removePrefix(MANUAL))?.let(::Manual)
                else -> null
            } ?: DEFAULT
        }

        private fun decodeManual(body: String): ManualLook? {
            val parts = body.split(SEPARATOR)
            if (parts.size != 5) return null
            val film = if (parts[0] == NO_FILM) null else FilmStock.entries.firstOrNull { it.name == parts[0] } ?: return null
            val grain = parts[1].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return null
            val vignette = parts[2].toFloatOrNull()?.takeIf { it in 0f..1f } ?: return null
            val frame = PrintFrame.entries.firstOrNull { it.name == parts[3] } ?: return null
            val dateStamp = DateStampStyle.entries.firstOrNull { it.name == parts[4] } ?: return null
            return ManualLook(film, grain, vignette, frame, dateStamp)
        }
    }
}

/** Everything the booth needs to render and print with the chosen appearance. [cameraId] is null outside camera mode. */
data class ResolvedLook(
    val look: FilmLook,
    val format: PrintFormat,
    val frame: PrintFrame,
    val dateStamp: DateStampStyle,
    val darkStrip: Boolean,
    val cameraId: String?,
)

/**
 * A camera id that is no longer in the museum resolves to the default camera. A manual look prints 4:3 unless its
 * frame is an instant print, which brings that print's own shape.
 */
fun PhotoBoothAppearance.resolve(): ResolvedLook = when (this) {
    is PhotoBoothAppearance.Camera -> {
        val camera = VintageCameras.byId(id) ?: VintageCameras.DEFAULT
        ResolvedLook(camera.look, camera.format, camera.frame, camera.dateStamp, camera.darkStrip, camera.id)
    }
    is PhotoBoothAppearance.Manual -> ResolvedLook(
        look = (look.film?.look ?: FilmLook.NONE).copy(grain = look.grain, vignette = look.vignette),
        format = when (look.frame) {
            PrintFrame.INSTANT_SQUARE -> PrintFormat.SQUARE
            PrintFrame.INSTANT_MINI -> PrintFormat.INSTANT_MINI
            PrintFrame.NONE, PrintFrame.THIN_WHITE -> PrintFormat.FOUR_THREE
        },
        frame = look.frame,
        dateStamp = look.dateStamp,
        darkStrip = false,
        cameraId = null,
    )
    PhotoBoothAppearance.None -> ResolvedLook(FilmLook.NONE, PrintFormat.FOUR_THREE, PrintFrame.NONE, DateStampStyle.NONE, false, null)
}
