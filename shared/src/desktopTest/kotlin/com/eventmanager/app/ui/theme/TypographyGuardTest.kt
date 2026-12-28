package com.eventmanager.app.ui.theme

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Keeps the app on the type scale: text sizes come from the theme roles (or [scaledDisplay]),
 * Nunito is never replaced by monospace outside terminal blocks, and every page uses the shared
 * header instead of a Material top app bar.
 */
class TypographyGuardTest {

    private val sizeAllowed = listOf(
        "theme/Type.kt",
        "BilleterieDoorKit.kt",
        // Kiosk screens and burned-in photo overlays have their own sizes.
        "PhotoBoothShareScreen.kt",
        "PhotoBoothOverlayFactory.kt",
        "PhotoBoothCountdownOverlay.kt",
        // Printed documents.
        "guestlistpdf/",
        "certificate/",
        "richdoc/",
        "ResolutionScaleSlider.kt",
        // Chart axis labels follow the chart's own density.
        "StatsGraphsPanel.kt",
        "CopyableTerminalBlock.kt",
        // The Android pixel-art info screen.
        "AppInfoComponents.kt",
    )
    private val monospaceAllowed = listOf("CopyableTerminalBlock.kt", "setup/StepCard.kt", "AppInfoComponents.kt")
    private val rawStyleAllowed = listOf("theme/", "guestlistpdf/", "certificate/", "richdoc/", "CopyableTerminalBlock.kt")

    private val literalSize = Regex("""fontSize\s*=.*\b\d+(\.\d+)?\.sp|TextUnit\(\s*\d""")
    private val rawTextStyle = Regex("""(?<![\w])TextStyle\(""")
    private val heavyWeight = Regex("""FontWeight\.(ExtraBold|Black|W800|W900)\b|FontWeight\(\s*[89]00\s*\)""")
    private val mergedTextStyle = Regex("""(\+\s*|merge\(\s*)TextStyle\(""")

    private fun sources(): List<Pair<String, List<String>>> {
        val base = listOf(File("src"), File("shared/src")).firstOrNull { File(it, "commonMain").isDirectory }
            ?: fail("Source folder not found from ${File(".").absolutePath}")
        val roots = listOf("commonMain", "desktopMain", "androidMain").map { File(base, it) }
        roots.forEach { assertTrue(it.isDirectory, "Missing source root ${it.path}") }
        val files = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.map { file ->
                // A size written on the line after `fontSize =` is read as part of that line.
                val lines = file.readLines()
                file.invariantSeparatorsPath to lines.mapIndexed { i, line ->
                    if (line.trimEnd().endsWith("fontSize =") && i + 1 < lines.size) line + " " + lines[i + 1].trim() else line
                }
            }.toList()
        }
        assertTrue(files.size >= 300, "Only ${files.size} source files found: the guard would check nothing")
        return files
    }

    private fun violations(check: (path: String, line: String) -> Boolean): List<String> =
        sources().flatMap { (path, lines) ->
            lines.mapIndexedNotNull { i, line -> if (check(path, line)) "$path:${i + 1}: ${line.trim()}" else null }
        }

    private fun allowed(path: String, list: List<String>) = list.any { path.contains(it) }

    private fun assertNone(what: String, found: List<String>) =
        assertTrue(found.isEmpty(), "$what:\n" + found.joinToString("\n"))

    @Test
    fun textSizesComeFromTheScale() = assertNone(
        "Literal text sizes outside the type scale (use a MaterialTheme.typography role or scaledDisplay)",
        violations { path, line ->
            literalSize.containsMatchIn(line) && !line.contains("// icon glyph") && !allowed(path, sizeAllowed)
        },
    )

    @Test
    fun monospaceOnlyInTerminalBlocks() = assertNone(
        "Monospace outside terminal blocks",
        violations { path, line -> line.contains("FontFamily.Monospace") && !allowed(path, monospaceAllowed) },
    )

    /** The owner found ExtraBold and Black too heavy. The logo keeps them; PhotoBooth caps them in boothText. */
    @Test
    fun noWeightAboveBold() = assertNone(
        "FontWeight.ExtraBold / Black outside the logo and PhotoBooth",
        violations { path, line ->
            heavyWeight.containsMatchIn(line) &&
                !allowed(path, listOf("WideWelcomeContent.kt", "AppStartupSplash.kt", "photobooth/", "guestlistpdf/", "certificate/", "richdoc/"))
        },
    )

    @Test
    fun noMaterialTopAppBar() = assertNone(
        "TopAppBar( found: use PageHeader",
        violations { _, line -> line.contains("TopAppBar(") },
    )

    @Test
    fun noRawTextStyle() = assertNone(
        "Raw TextStyle( drops Nunito: start from a theme role or LocalTextStyle.current + TextStyle(...)",
        violations { path, line ->
            rawTextStyle.containsMatchIn(line) && !mergedTextStyle.containsMatchIn(line) &&
                !line.trimStart().startsWith("import ") && !allowed(path, rawStyleAllowed)
        },
    )

    @Test
    fun patternsCatchTheKnownBypasses() {
        assertTrue(literalSize.containsMatchIn("fontSize = 14.sp"))
        assertTrue(literalSize.containsMatchIn("style = x.copy(fontSize = 18.sp)"))
        assertTrue(literalSize.containsMatchIn("val s = TextUnit(18f, TextUnitType.Sp)"))
        assertTrue(rawTextStyle.containsMatchIn("style = androidx.compose.ui.text.TextStyle("))
        assertTrue(heavyWeight.containsMatchIn("fontWeight = FontWeight.W900"))
        assertTrue(heavyWeight.containsMatchIn("fontWeight = FontWeight(800)"))
        assertTrue(!heavyWeight.containsMatchIn("fontWeight = FontWeight.Bold"))
    }
}
