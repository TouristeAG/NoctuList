package com.eventmanager.app.ui.screens.benefits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AnimatedBackground
import com.eventmanager.app.ui.components.TopographicBackground
import com.eventmanager.app.ui.components.BackgroundAnimationStyle
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.ContinuationInterceptor
import kotlin.random.Random
import kotlin.test.Test

/** One way to treat the background layer. Mockups only. */
internal class BlurLook(
    val id: String,
    val label: String,
    val blur: Dp = 0.dp,
    val saturation: Float = 1f,
    /** Light theme veil and dark theme veil, drawn over the blurred background. */
    val veilLight: Color = Color.Transparent,
    val veilDark: Color = Color.Transparent,
    val grain: Boolean = false,
    /** Tints the veil with the theme's primary colour instead of white / black. */
    val tinted: Boolean = false,
)

internal val blurLooks = listOf(
    BlurLook("0-actuel", "0 · Actuel"),
    BlurLook("1-flou-leger", "1 · Flou léger", blur = 8.dp),
    BlurLook("2-flou-fort", "2 · Flou fort", blur = 24.dp),
    BlurLook("3-apple", "3 · Apple", blur = 32.dp, saturation = 1.8f, veilLight = Color.White.copy(alpha = 0.28f), veilDark = Color.Black.copy(alpha = 0.30f)),
    BlurLook("4-givre", "4 · Givré", blur = 20.dp, saturation = 0.9f, veilLight = Color.White.copy(alpha = 0.18f), veilDark = Color.Black.copy(alpha = 0.18f), grain = true),
    BlurLook("5-attenue", "5 · Atténué", blur = 16.dp, veilLight = Color.White.copy(alpha = 0.45f), veilDark = Color.Black.copy(alpha = 0.50f)),
    BlurLook("6-teinte", "6 · Teinté", blur = 28.dp, saturation = 0.4f, tinted = true),
)

/**
 * Blur spreads the 2 px lines over the blur radius, so they fade to nearly nothing. The line
 * layer is drawn on its own and its alpha is multiplied back up in proportion to the blur, so
 * the background stays visible as soft light instead of disappearing.
 */
private fun gainFor(look: BlurLook, density: Float): Float = if (look.blur <= 0.dp) 1f else 1f + look.blur.value * density / 3f

/** Draws the background lines with the look applied: blur, colour, veil and grain. */
@Composable
internal fun BlurTreatment(look: BlurLook, dark: Boolean, lines: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        val gain = gainFor(look, androidx.compose.ui.platform.LocalDensity.current.density)
        Box(
            Modifier
                .fillMaxSize()
                .then(if (look.blur > 0.dp) Modifier.blur(look.blur, BlurredEdgeTreatment.Rectangle) else Modifier)
                .then(
                    if (look.saturation == 1f && gain == 1f) Modifier
                    else Modifier.drawWithContent {
                        val matrix = ColorMatrix().apply {
                            setToSaturation(look.saturation)
                            this[3, 3] = gain
                        }
                        val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(matrix) }
                        drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), paint) }
                        drawContent()
                        drawIntoCanvas { it.restore() }
                    },
                ),
        ) { lines() }
        val veil = when {
            look.tinted -> MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.16f else 0.10f)
            dark -> look.veilDark
            else -> look.veilLight
        }
        if (veil.alpha > 0f) Box(Modifier.fillMaxSize().background(veil))
        if (look.grain) {
            val dots = remember {
                val r = Random(7)
                List(9000) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
            }
            Canvas(Modifier.fillMaxSize()) {
                dots.forEach { (x, y, a) ->
                    val c = if (a > 0.5f) Color.White else Color.Black
                    drawCircle(c.copy(alpha = 0.06f + a * 0.05f), radius = 1.1f, center = Offset(x * size.width, y * size.height))
                }
            }
        }
    }
}

/**
 * Mockups only: the same admin page over the animated background, treated several ways (blur,
 * Apple-like material, frosted, dimmed, tinted). Writes PNGs to BLUR_MOCKUP_DIR; does nothing
 * without it. Nothing here is used by the app.
 */
class BackdropBlurMockupTest {

    @Composable
    private fun TreatedBackground(look: BlurLook, style: String, settings: SettingsManager, dark: Boolean) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
            BlurTreatment(look, dark) {
                Box(Modifier.fillMaxSize().alpha(BackgroundAnimationStyle.defaultOpacity(style))) {
                    if (style == BackgroundAnimationStyle.ARCHES) AnimatedBackground(settings, isDesktop = false)
                    else TopographicBackground(settings, isDesktop = false)
                }
            }
        }
    }

    private val names = listOf(
        "Léa Martin", "Hugo Bernard", "Chloé Dubois", "Lucas Moreau", "Emma Laurent", "Nathan Simon", "Inès Michel",
        "Louis Lefebvre", "Manon Leroy", "Jules Roux", "Camille David", "Arthur Bertrand", "Sarah Morel", "Noah Fournier",
    )

    private fun row(i: Int, rank: VolunteerRank?, entry: Boolean = rank != null, plus: Int = 0, discount: Int = 0, extra: Boolean = false, credit: Double = 0.0, future: Int = 0, futurePlus: Int = 0) =
        VolunteerBenefitsRow(
            volunteer = Volunteer(id = "v$i", name = names[i], lastNameAbbreviation = "", email = "", phoneNumber = ""),
            rank = rank, freeEntry = entry, companions = plus, discount = discount, extraordinary = extra,
            credit = credit, futureEntries = future, futureCompanions = futurePlus,
        )

    private val overview = BenefitsOverview(
        listOf(
            row(0, VolunteerRank.ORION, plus = 1, discount = 50, credit = 270.0),
            row(1, VolunteerRank.ORION, plus = 1, discount = 50, credit = 212.5, future = 2, futurePlus = 2),
            row(2, VolunteerRank.VETERAN, discount = 50, credit = 40.0),
            row(3, VolunteerRank.GALAXIE, plus = 1, discount = 50, credit = 18.0, future = 3, futurePlus = 1),
            row(4, VolunteerRank.NOVA, credit = 12.0, future = 1),
            row(5, VolunteerRank.NOVA, credit = 8.0),
            row(6, VolunteerRank.SPECIAL, entry = false, extra = true),
            row(7, null, credit = 25.0, future = 2, futurePlus = 2),
            row(8, null),
            row(9, null, credit = 4.0),
            row(10, null),
            row(11, VolunteerRank.NOVA, entry = false, credit = 6.0),
            row(12, null),
            row(13, null, future = 1),
        ),
    )

    private val env = PageEnv(currency = "CHF", dateText = "Dimanche 21 décembre", onOpenVolunteer = {}, onOpenHelp = {})

    @OptIn(ExperimentalComposeUiApi::class)
    private fun render(dir: File, name: String, look: BlurLook, dark: Boolean, style: String, content: @Composable () -> Unit) = runBlocking {
        val context = PlatformContext(Files.createTempDirectory("blur-mockup").toFile())
        val sameThread = coroutineContext[ContinuationInterceptor]!!
        val image = ImageComposeScene(width = 780, height = 1688, density = Density(2f), coroutineContext = sameThread) {
            CompositionLocalProvider(LocalPlatformContext provides context, com.eventmanager.app.ui.components.admin.LocalAdminBottomInset provides 64.dp) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    val settings = remember { SettingsManager(context) }
                    Box(Modifier.fillMaxSize()) {
                        TreatedBackground(look, style, settings, dark)
                        content()
                    }
                }
            }
        }.use { scene ->
            (0..25).forEach {
                scene.render(it * 100_000_000L)
                delay(20)
            }
            scene.render(3_000_000_000L)
        }
        File(dir, "$name-${look.id}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun mockups() {
        val dir = System.getenv("BLUR_MOCKUP_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        val only = System.getenv("BLUR_MOCKUP_ONLY")?.split(',')
        fun go(name: String, look: BlurLook, dark: Boolean, style: String, content: @Composable () -> Unit) {
            if (only == null || only.any { name.startsWith(it) || look.id.startsWith(it) }) render(dir, name, look, dark, style, content)
        }
        blurLooks.forEach { look ->
            go("apercu-clair", look, dark = false, style = BackgroundAnimationStyle.TOPOGRAPHIC) { PhoneLayout(overview, env) }
            go("apercu-sombre", look, dark = true, style = BackgroundAnimationStyle.TOPOGRAPHIC) { PhoneLayout(overview, env) }
            go("liste-clair", look, dark = false, style = BackgroundAnimationStyle.TOPOGRAPHIC) { PhoneLayout(overview, env, PhoneScreen.LIST) }
            go("liste-sombre-arches", look, dark = true, style = BackgroundAnimationStyle.ARCHES) { PhoneLayout(overview, env, PhoneScreen.LIST) }
        }
    }
}
