package com.eventmanager.app.photobooth

import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_camera_canon_ae1
import com.eventmanager.app.resources.photobooth_camera_contax_t2
import com.eventmanager.app.resources.photobooth_camera_digicam_2002
import com.eventmanager.app.resources.photobooth_camera_fuji_instax_mini
import com.eventmanager.app.resources.photobooth_camera_hasselblad_500c
import com.eventmanager.app.resources.photobooth_camera_kodak_disposable
import com.eventmanager.app.resources.photobooth_camera_kodak_instamatic
import com.eventmanager.app.resources.photobooth_camera_leica_m3
import com.eventmanager.app.resources.photobooth_camera_lomo_lca
import com.eventmanager.app.resources.photobooth_camera_olympus_mju2
import com.eventmanager.app.resources.photobooth_camera_photomaton_1925
import com.eventmanager.app.resources.photobooth_camera_polaroid_sx70
import com.eventmanager.app.resources.photobooth_camera_year_circa
import com.eventmanager.app.resources.photobooth_museum_photomaton_1925_text
import com.eventmanager.app.resources.photobooth_museum_leica_m3_text
import com.eventmanager.app.resources.photobooth_museum_hasselblad_500c_text
import com.eventmanager.app.resources.photobooth_museum_kodak_instamatic_text
import com.eventmanager.app.resources.photobooth_museum_polaroid_sx70_text
import com.eventmanager.app.resources.photobooth_museum_canon_ae1_text
import com.eventmanager.app.resources.photobooth_museum_lomo_lca_text
import com.eventmanager.app.resources.photobooth_museum_kodak_disposable_text
import com.eventmanager.app.resources.photobooth_museum_contax_t2_text
import com.eventmanager.app.resources.photobooth_museum_olympus_mju2_text
import com.eventmanager.app.resources.photobooth_museum_fuji_instax_mini_text
import com.eventmanager.app.resources.photobooth_museum_digicam_2002_text
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Shape of the printed picture, width to height. */
enum class PrintFormat(val w: Int, val h: Int) { FOUR_THREE(4, 3), THREE_TWO(3, 2), SQUARE(1, 1), INSTANT_MINI(46, 62) }

enum class PrintFrame { NONE, THIN_WHITE, INSTANT_SQUARE, INSTANT_MINI }

enum class DateStampStyle { NONE, ORANGE_SEGMENTS, YELLOW_DIGITAL }

private fun curve(vararg points: Pair<Float, Float>) = ToneCurve(points.toList())

/**
 * Colour looks "in the manner of" known film stocks. Every curve ends at 0.94..0.98 so highlights roll off instead of
 * clipping, and tints stay weak (at most 0.14 here, 0.16 for the Photomaton's sepia) so skin keeps its colour.
 */
enum class FilmStock(val look: FilmLook) {
    // Soft contrast, warm peach highlights, low saturation: the classic flattering portrait negative.
    PORTRA_400(
        FilmLook(
            curve = curve(0f to 0f, 0.25f to 0.245f, 0.5f to 0.51f, 0.75f to 0.765f, 1f to 0.97f),
            curveR = curve(0f to 0f, 0.5f to 0.52f, 1f to 1f),
            curveB = curve(0f to 0f, 0.5f to 0.485f, 1f to 0.97f),
            saturation = 0.88f,
            fade = 0.03f,
            shadowTint = 0x28302E, highlightTint = 0xFFF2E0, tintStrength = 0.08f,
            grain = 0.08f,
        ),
    ),

    // Golden yellow cast and medium contrast: a sunny consumer negative.
    GOLD_200(
        FilmLook(
            curve = curve(0f to 0f, 0.25f to 0.225f, 0.5f to 0.5f, 0.75f to 0.775f, 1f to 0.98f),
            curveR = curve(0f to 0f, 0.5f to 0.53f, 1f to 1f),
            curveG = curve(0f to 0f, 0.5f to 0.51f, 1f to 1f),
            curveB = curve(0f to 0.02f, 0.5f to 0.46f, 1f to 0.94f),
            saturation = 1.08f,
            fade = 0.02f,
            shadowTint = 0x3A2A1A, highlightTint = 0xFFE8B8, tintStrength = 0.10f,
            grain = 0.14f,
        ),
    ),

    // Crisp cool greens, a magenta lean in the shadows and minty highlights: the Fuji consumer negative.
    SUPERIA_400(
        FilmLook(
            channelMix = listOf(1.00f, 0.02f, -0.02f, -0.04f, 1.06f, -0.02f, 0.00f, 0.02f, 0.98f),
            curve = curve(0f to 0f, 0.25f to 0.23f, 0.5f to 0.5f, 0.75f to 0.77f, 1f to 0.98f),
            curveR = curve(0f to 0f, 0.5f to 0.49f, 1f to 1f),
            curveG = curve(0f to 0f, 0.5f to 0.515f, 1f to 1f),
            curveB = curve(0f to 0f, 0.5f to 0.51f, 1f to 1f),
            saturation = 1.05f,
            fade = 0.02f,
            shadowTint = 0x3A2440, highlightTint = 0xF0FFF8, tintStrength = 0.10f,
            grain = 0.14f,
        ),
    ),

    // Deep reds and blues, dense shadows and strong contrast, a touch warm: the slide film of the 60s and 70s.
    KODACHROME_64(
        FilmLook(
            channelMix = listOf(1.10f, -0.06f, -0.04f, -0.04f, 1.06f, -0.02f, -0.02f, -0.06f, 1.08f),
            curve = curve(0f to 0f, 0.2f to 0.15f, 0.5f to 0.5f, 0.8f to 0.85f, 1f to 0.98f),
            curveR = curve(0f to 0f, 0.5f to 0.51f, 1f to 1f),
            curveB = curve(0f to 0f, 0.5f to 0.49f, 1f to 1f),
            saturation = 1.08f,
            shadowTint = 0x201828, highlightTint = 0xFFF6E8, tintStrength = 0.06f,
            grain = 0.06f,
        ),
    ),

    // Very saturated and contrasty with purple-magenta shadows: the punchy landscape slide film.
    VELVIA_50(
        FilmLook(
            channelMix = listOf(1.12f, -0.08f, -0.04f, -0.06f, 1.12f, -0.06f, -0.02f, -0.08f, 1.10f),
            curve = curve(0f to 0f, 0.2f to 0.14f, 0.5f to 0.5f, 0.8f to 0.86f, 1f to 0.98f),
            saturation = 1.14f,
            shadowTint = 0x2A1838, highlightTint = 0xF8F8FF, tintStrength = 0.07f,
            grain = 0.05f,
        ),
    ),

    // Tungsten balance that cools warm stage light, teal shadows and the red glow around lights.
    CINESTILL_800T(
        FilmLook(
            curve = curve(0f to 0f, 0.25f to 0.235f, 0.5f to 0.5f, 0.75f to 0.77f, 1f to 0.97f),
            curveR = curve(0f to 0f, 0.5f to 0.47f, 1f to 0.98f),
            curveB = curve(0f to 0.01f, 0.5f to 0.54f, 1f to 1f),
            saturation = 1.05f,
            fade = 0.02f,
            shadowTint = 0x182838, highlightTint = 0xFFF0F0, tintStrength = 0.08f,
            grain = 0.16f,
            halation = 0.5f,
        ),
    ),

    // Contrasty reportage black and white with coarse, visible grain.
    TRI_X_400(
        FilmLook(
            monochrome = true,
            curve = curve(0f to 0f, 0.15f to 0.1f, 0.5f to 0.5f, 0.85f to 0.9f, 1f to 0.98f),
            grain = 0.28f,
            grainSize = 2,
        ),
    ),

    // Fine, smooth black and white with long tones; a little red weight lightens skin as a light filter would.
    MONOCHROM(
        FilmLook(
            monochrome = true,
            channelMix = listOf(1.10f, -0.05f, -0.05f, 0f, 1f, 0f, 0f, 0f, 1f),
            curve = curve(0f to 0f, 0.25f to 0.24f, 0.5f to 0.51f, 0.75f to 0.77f, 1f to 0.98f),
            grain = 0.05f,
        ),
    ),

    // Low contrast, lifted milky blacks with a cyan cast and creamy highlights: an aged instant print.
    FADED_INSTANT(
        FilmLook(
            curve = curve(0f to 0f, 0.25f to 0.27f, 0.5f to 0.52f, 0.75f to 0.75f, 1f to 0.94f),
            saturation = 0.85f,
            fade = 0.10f,
            shadowTint = 0x204048, highlightTint = 0xFFF0D0, tintStrength = 0.14f,
            grain = 0.06f,
        ),
    ),
}

/** One camera of the museum: its era, its film look and how it prints. [nameRes] is the name shown to guests. */
data class VintageCamera(
    val id: String,
    val year: Int,
    val look: FilmLook,
    val format: PrintFormat,
    val frame: PrintFrame,
    val dateStamp: DateStampStyle,
    val darkStrip: Boolean,
    val nameRes: StringResource,
    /** The museum card text: a sentence on the real camera and one on what the booth look gives. */
    val textRes: StringResource,
    /** True when the year is only a rough era ("about 2002"), as for the digital compact. */
    val yearIsApproximate: Boolean = false,
)

/** The year of [camera] as shown on its museum card. */
@Composable
fun cameraYearLabel(camera: VintageCamera): String =
    if (camera.yearIsApproximate) stringResource(Res.string.photobooth_camera_year_circa, camera.year.toString()) else camera.year.toString()

object VintageCameras {
    const val DEFAULT_ID = "contax_t2"

    private fun FilmStock.with(grain: Float, vignette: Float, fade: Float) =
        look.copy(grain = grain, vignette = vignette, fade = fade)

    // Early 2000s CCD compact: bright saturated colour, crisp contrast, cool highlights, a little sensor noise.
    private val DIGICAM_LOOK = FilmLook(
        curve = curve(0f to 0f, 0.25f to 0.23f, 0.5f to 0.51f, 0.75f to 0.79f, 1f to 0.98f),
        curveB = curve(0f to 0f, 0.5f to 0.51f, 1f to 1f),
        saturation = 1.15f,
        highlightTint = 0xF4F8FF, tintStrength = 0.05f,
        grain = 0.04f,
    )

    val ALL: List<VintageCamera> = listOf(
        VintageCamera(
            "photomaton_1925", 1925,
            // Direct positive paper: smooth, with the warm silver tone of the original strips, unlike the Leica's grit.
            FilmStock.TRI_X_400.with(grain = 0.10f, vignette = 0.25f, fade = 0.04f)
                .copy(shadowTint = 0x3A2818, highlightTint = 0xFFF0DC, tintStrength = 0.16f),
            PrintFormat.FOUR_THREE, PrintFrame.NONE, DateStampStyle.NONE, false, Res.string.photobooth_camera_photomaton_1925,
            Res.string.photobooth_museum_photomaton_1925_text,
        ),
        VintageCamera(
            "leica_m3", 1954, FilmStock.TRI_X_400.with(grain = 0.30f, vignette = 0.15f, fade = 0f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.NONE, true, Res.string.photobooth_camera_leica_m3,
            Res.string.photobooth_museum_leica_m3_text,
        ),
        VintageCamera(
            "hasselblad_500c", 1957, FilmStock.MONOCHROM.with(grain = 0.06f, vignette = 0.10f, fade = 0.02f),
            PrintFormat.SQUARE, PrintFrame.THIN_WHITE, DateStampStyle.NONE, false, Res.string.photobooth_camera_hasselblad_500c,
            Res.string.photobooth_museum_hasselblad_500c_text,
        ),
        // Instamatics took Kodachrome-X slides in the 126 cartridge; the fade gives the washed colour of a 60s print.
        VintageCamera(
            "kodak_instamatic", 1963,
            FilmStock.KODACHROME_64.with(grain = 0.15f, vignette = 0.30f, fade = 0.12f)
                .copy(saturation = 0.80f, shadowTint = 0x2A2030, highlightTint = 0xFFEBD0, tintStrength = 0.10f),
            PrintFormat.SQUARE, PrintFrame.THIN_WHITE, DateStampStyle.NONE, false, Res.string.photobooth_camera_kodak_instamatic,
            Res.string.photobooth_museum_kodak_instamatic_text,
        ),
        VintageCamera(
            "polaroid_sx70", 1972, FilmStock.FADED_INSTANT.with(grain = 0.10f, vignette = 0.20f, fade = 0.08f),
            PrintFormat.SQUARE, PrintFrame.INSTANT_SQUARE, DateStampStyle.NONE, false, Res.string.photobooth_camera_polaroid_sx70,
            Res.string.photobooth_museum_polaroid_sx70_text,
        ),
        VintageCamera(
            "canon_ae1", 1976, FilmStock.KODACHROME_64.with(grain = 0.08f, vignette = 0.10f, fade = 0f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.NONE, true, Res.string.photobooth_camera_canon_ae1,
            Res.string.photobooth_museum_canon_ae1_text,
        ),
        VintageCamera(
            "lomo_lca", 1984, FilmStock.VELVIA_50.with(grain = 0.15f, vignette = 0.70f, fade = 0f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.NONE, true, Res.string.photobooth_camera_lomo_lca,
            Res.string.photobooth_museum_lomo_lca_text,
        ),
        VintageCamera(
            "kodak_disposable", 1987, FilmStock.GOLD_200.with(grain = 0.22f, vignette = 0.25f, fade = 0.03f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.NONE, false, Res.string.photobooth_camera_kodak_disposable,
            Res.string.photobooth_museum_kodak_disposable_text,
        ),
        VintageCamera(
            "contax_t2", 1991, FilmStock.PORTRA_400.with(grain = 0.08f, vignette = 0.08f, fade = 0.03f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.NONE, false, Res.string.photobooth_camera_contax_t2,
            Res.string.photobooth_museum_contax_t2_text,
        ),
        VintageCamera(
            "olympus_mju2", 1997, FilmStock.SUPERIA_400.with(grain = 0.14f, vignette = 0.12f, fade = 0.02f),
            PrintFormat.THREE_TWO, PrintFrame.NONE, DateStampStyle.ORANGE_SEGMENTS, false, Res.string.photobooth_camera_olympus_mju2,
            Res.string.photobooth_museum_olympus_mju2_text,
        ),
        // Instax colour is Fuji colour on a small, slightly flat instant print: brighter and softer than the mju-II.
        VintageCamera(
            "fuji_instax_mini", 1998,
            FilmStock.SUPERIA_400.with(grain = 0.05f, vignette = 0.15f, fade = 0.06f).copy(
                curve = curve(0f to 0f, 0.25f to 0.27f, 0.5f to 0.535f, 0.75f to 0.785f, 1f to 0.96f),
                saturation = 0.95f,
            ),
            PrintFormat.INSTANT_MINI, PrintFrame.INSTANT_MINI, DateStampStyle.NONE, false, Res.string.photobooth_camera_fuji_instax_mini,
            Res.string.photobooth_museum_fuji_instax_mini_text,
        ),
        VintageCamera(
            "digicam_2002", 2002, DIGICAM_LOOK,
            PrintFormat.FOUR_THREE, PrintFrame.NONE, DateStampStyle.YELLOW_DIGITAL, false, Res.string.photobooth_camera_digicam_2002,
            Res.string.photobooth_museum_digicam_2002_text, yearIsApproximate = true,
        ),
    )

    fun byId(id: String): VintageCamera? = ALL.firstOrNull { it.id == id }

    val DEFAULT: VintageCamera = byId(DEFAULT_ID)!!
}
