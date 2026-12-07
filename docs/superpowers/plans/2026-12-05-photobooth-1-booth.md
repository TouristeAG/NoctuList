# PhotoBooth, Stage 1 (the booth, local) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A PhotoBooth space on the welcome screen where a group takes photos with a period-camera look, in four modes, with an animated countdown, and reviews them in a session gallery that is wiped when the session ends. No sharing yet.

**Architecture:** All photo logic is pure Kotlin in `commonMain` working on `PhotoFrame` (an ARGB `IntArray`): one rendering engine (`LookRenderer`) used for both the live preview and the final photo, a composer for strips, grids and frames, and a session model. Only three things are per platform: the camera (`PhotoBoothCameraController`), JPEG/ImageBitmap conversion (`PhotoFrameCodec`) and sound playback. The UI is one `PhotoBoothFlow` composable driven by a testable `PhotoBoothController`.

**Tech Stack:** Kotlin Multiplatform (Android + desktop JVM, so `java.io.File` and `java.time` are usable in `commonMain`), Compose Multiplatform, Compose resources (7 locales), kotlin.test, sarxos webcam-capture (desktop, already present), CameraX 1.3.4 (Android, new).

**Spec:** `docs/superpowers/specs/2026-12-05-photobooth-design.md`. This plan covers section 14 step 1. Stage 2 (sharing) and stage 3 (admin and server) get their own plans when they start: `2026-12-05-photobooth-2-sharing.md`, `2026-12-05-photobooth-3-admin.md`.

## Global Constraints

- Worktree `.claude/worktrees/photobooth`, branch `feature/photobooth`. Use `/usr/bin/git` (the `git` on PATH is 2.2.0 and breaks worktrees).
- Gradle needs `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`. Never run `./gradlew --stop`. Run one Gradle task per call (compile, tests and Android assemble together run out of memory). "Exception during IR lowering" means rerun the same task once.
- Tests: `./gradlew :shared:desktopTest --tests "<pattern>"`. Desktop compile: `:shared:compileKotlinDesktop`. Android compile: `:shared:compileDebugKotlinAndroid`.
- After any test run, `git checkout -- shared/src/desktopMain/resources/CameraAuthorizationEngine.dylib shared/src/desktopMain/resources/LocalAuthenticationEngine.dylib` before committing.
- Never commit `.DS_Store`, `.claude/`, `guides/`. No `Co-Authored-By` or Claude attribution in commits.
- Every new string goes in all 7 locale files under `shared/src/commonMain/composeResources/` (`values`, `values-fr`, `values-es`, `values-hi`, `values-la`, `values-zh-rCN`, `values-zh-rTW`). No em dash in any UI text. No subtitle that only repeats its title.
- Firebase only: the space never shows on the Sheets backend. Off by default.
- No Room change. No Firestore or Storage rules change in this stage.
- Stage 1 uses defaults for everything the admin page will set in stage 3: appearance `Camera("contax_t2")`, all four modes offered, timer 5 s, logo off, caption empty, sound on, fill light on.
- Limits from the spec: 30 photos per session; inactivity 180 s with a visible countdown in the last 60 s; final photo long edge 2400 px at most (3600 for the strip), thumbnail 400 px; preview at 640 px wide, 20 fps or more; final photo ready in under 2 s.
- Colours of preview and final photo must be identical. If the preview is too slow, give up in this order: grain and halo in the preview, then preview size, then frame rate down to 15 fps.
- Preview is mirrored; the saved photo is not.
- Visual style: NoctuList base (`AnimatedBackground` / `TopographicBackground`, `rememberWideWelcomeFontFamily()`, Material theme, cards with 24 dp corners as in `WideWelcomeModeCard`) plus photo booth codes (large preview, dramatic countdown, strip, flash).
- Package for logic: `com.eventmanager.app.photobooth` in `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/`. UI: `com.eventmanager.app.ui.screens.photobooth`. Tests mirror the package under `shared/src/commonTest/kotlin/` (desktop-only tests under `shared/src/desktopTest/kotlin/`).

## Review Focus

1. Camera refused, unplugged or returning no frame mid-session: the booth shows a clear message, keeps the session and never crashes (Task 9 test `captureFailureReturnsToCaptureWithError`).
2. App killed mid-session: leftover photos are gone at next start (Task 5 test `purgeDeletesLeftovers`, Task 12 test `purgeLeftoversEmptiesTheSessionFolder`, wired in Task 13).
3. Saving a photo fails (disk full): no ghost entry in the gallery, an error is shown (Task 9 test `processFailureAddsNothing`).
4. Shutter tapped again during a countdown, or tapped when the session already holds 30 photos: ignored or refused, never a second sequence (Task 9 tests `shootDuringCountdownIsIgnored`, `shootIsRefusedWhenSessionIsFull`).
5. A low-resolution webcam (320x240): strip and grid cells are still filled edge to edge, never a small photo in a big white cell (Task 4 test `smallShotsFillTheirCell`).

---

### Task 1: PhotoFrame and pixel operations

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoFrame.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoFrameOpsTest.kt`

**Interfaces:**
- Produces:
  - `class PhotoFrame(val width: Int, val height: Int, val argb: IntArray)`: upright, unmirrored, pixels `0xAARRGGBB`, row-major; `require(argb.size == width * height)`.
  - `object PhotoFrameOps` with `filled(width: Int, height: Int, color: Int): PhotoFrame`, `centerCrop(src: PhotoFrame, aspectW: Int, aspectH: Int): PhotoFrame`, `scale(src: PhotoFrame, width: Int, height: Int): PhotoFrame`, `scaleToMaxEdge(src: PhotoFrame, maxEdge: Int): PhotoFrame`, `mirror(src: PhotoFrame): PhotoFrame`, `blit(dst: PhotoFrame, src: PhotoFrame, x: Int, y: Int)`, `fillRect(dst: PhotoFrame, x: Int, y: Int, w: Int, h: Int, color: Int)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
class PhotoFrameOpsTest {
    private fun frame(w: Int, h: Int, pixel: (x: Int, y: Int) -> Int) =
        PhotoFrame(w, h, IntArray(w * h) { pixel(it % w, it / w) })

    @Test fun centerCropKeepsTheMiddle() {
        val src = frame(4, 2) { x, _ -> 0xFF000000.toInt() or x }
        val out = PhotoFrameOps.centerCrop(src, 1, 1)
        assertEquals(2, out.width); assertEquals(2, out.height)
        assertEquals(0xFF000001.toInt(), out.argb[0]); assertEquals(0xFF000002.toInt(), out.argb[1])
    }
    @Test fun scaleToMaxEdgeKeepsAspectAndNeverEnlarges() {
        val big = PhotoFrameOps.scaleToMaxEdge(PhotoFrameOps.filled(4000, 3000, -1), 2400)
        assertEquals(2400, big.width); assertEquals(1800, big.height)
        val small = PhotoFrameOps.filled(320, 240, -1)
        assertSame(small, PhotoFrameOps.scaleToMaxEdge(small, 2400))
    }
    @Test fun scaleOfAFlatFrameStaysFlat() {
        val out = PhotoFrameOps.scale(PhotoFrameOps.filled(7, 5, 0xFF336699.toInt()), 20, 13)
        assertTrue(out.argb.all { it == 0xFF336699.toInt() })
    }
    @Test fun mirrorSwapsColumns() {
        val out = PhotoFrameOps.mirror(frame(3, 1) { x, _ -> x })
        assertContentEquals(intArrayOf(2, 1, 0), out.argb)
    }
    @Test fun blitClipsOutsideTheDestination() {
        val dst = PhotoFrameOps.filled(4, 4, 0xFFFFFFFF.toInt())
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(3, 3, 0xFF000000.toInt()), -1, -1)
        assertEquals(0xFF000000.toInt(), dst.argb[0]); assertEquals(0xFFFFFFFF.toInt(), dst.argb[2])
    }
    @Test fun blitBlendsAlpha() {
        val dst = PhotoFrameOps.filled(1, 1, 0xFFFFFFFF.toInt())
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(1, 1, 0x00000000), 0, 0)
        assertEquals(0xFFFFFFFF.toInt(), dst.argb[0])
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(1, 1, 0x80000000.toInt()), 0, 0)
        assertTrue((dst.argb[0] and 0xFF) in 125..130)
    }
}
```

- [ ] **Step 2: Run** `./gradlew :shared:desktopTest --tests "com.eventmanager.app.photobooth.PhotoFrameOpsTest"`. Expected: compile failure, `PhotoFrame` unresolved.
- [ ] **Step 3: Implement `PhotoFrame` and `PhotoFrameOps`.** `scale` is bilinear when enlarging or shrinking by less than 2x, and averages source areas when shrinking more (photo quality, no aliasing). `scale` and `centerCrop` always return a new frame; `scaleToMaxEdge` returns `src` itself when it already fits.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit** `PhotoBooth: pixel frame and its basic operations`.

### Task 2: The rendering engine

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/FilmLook.kt`, `.../photobooth/LookRenderer.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/LookRendererTest.kt`

**Interfaces:**
- Consumes: `PhotoFrame`, `PhotoFrameOps` (Task 1).
- Produces:
  - `data class ToneCurve(val points: List<Pair<Float, Float>>)` with `fun lut(): IntArray` (256 entries, 0..255, monotone interpolation through the points, clamped) and `companion object { val LINEAR }`.
  - `data class FilmLook(val monochrome: Boolean = false, val channelMix: List<Float>? = null, val curve: ToneCurve = ToneCurve.LINEAR, val curveR: ToneCurve = ToneCurve.LINEAR, val curveG: ToneCurve = ToneCurve.LINEAR, val curveB: ToneCurve = ToneCurve.LINEAR, val saturation: Float = 1f, val fade: Float = 0f, val shadowTint: Int = 0, val highlightTint: Int = 0, val tintStrength: Float = 0f, val grain: Float = 0f, val grainSize: Int = 1, val vignette: Float = 0f, val halation: Float = 0f)` with `companion object { val NONE = FilmLook() }`. `channelMix` is 9 values, row-major RGB to RGB. `fade` is 0..0.25 and lifts blacks. Tints are `0xRRGGBB`.
  - `enum class RenderQuality { PREVIEW, FINAL }`
  - `class LookRenderer(look: FilmLook)` with `fun colorOnly(argb: Int): Int` (the colour stage for one pixel: mix, saturation or monochrome, curves, fade, tint) and `fun render(src: PhotoFrame, quality: RenderQuality, seed: Int = 0): PhotoFrame` (colour stage, then vignette, grain, halation). Alpha is always `0xFF` in the output.

- [ ] **Step 1: Write the failing tests**

```kotlin
class LookRendererTest {
    private val grey = PhotoFrameOps.filled(64, 48, 0xFF808080.toInt())
    private fun r(c: Int) = (c shr 16) and 0xFF; private fun g(c: Int) = (c shr 8) and 0xFF; private fun b(c: Int) = c and 0xFF

    @Test fun noneLeavesPixelsUntouched() {
        val src = PhotoFrame(2, 1, intArrayOf(0xFF102030.toInt(), 0xFFFFEEDD.toInt()))
        assertContentEquals(src.argb, LookRenderer(FilmLook.NONE).render(src, RenderQuality.FINAL).argb)
    }
    @Test fun monochromeGivesEqualChannels() {
        val c = LookRenderer(FilmLook(monochrome = true)).colorOnly(0xFFC8285A.toInt())
        assertEquals(r(c), g(c)); assertEquals(g(c), b(c))
    }
    @Test fun fadeLiftsBlack() {
        val c = LookRenderer(FilmLook(fade = 0.1f)).colorOnly(0xFF000000.toInt())
        assertTrue(r(c) in 23..28 && g(c) in 23..28 && b(c) in 23..28)
    }
    @Test fun zeroSaturationEqualsLuma() {
        val c = LookRenderer(FilmLook(saturation = 0f)).colorOnly(0xFFFF0000.toInt())
        assertEquals(r(c), g(c)); assertTrue(r(c) in 72..80)
    }
    @Test fun curveIsApplied() {
        val look = FilmLook(curve = ToneCurve(listOf(0f to 0f, 0.5f to 0.25f, 1f to 1f)))
        assertTrue(r(LookRenderer(look).colorOnly(0xFF808080.toInt())) in 60..68)
    }
    @Test fun vignetteDarkensCornersNotTheCentre() {
        val out = LookRenderer(FilmLook(vignette = 0.6f)).render(grey, RenderQuality.FINAL)
        assertTrue(r(out.argb[0]) < r(out.argb[24 * 64 + 32]) - 20)
        assertTrue(r(out.argb[24 * 64 + 32]) in 124..130)
    }
    @Test fun grainIsDeterministicPerSeedAndKeepsBrightness() {
        val rr = LookRenderer(FilmLook(grain = 0.5f))
        val a = rr.render(grey, RenderQuality.FINAL, seed = 7)
        assertContentEquals(a.argb, rr.render(grey, RenderQuality.FINAL, seed = 7).argb)
        assertFalse(a.argb.contentEquals(rr.render(grey, RenderQuality.FINAL, seed = 8).argb))
        assertTrue(a.argb.map { r(it) }.average() in 126.0..130.0)
        assertTrue(a.argb.any { r(it) != 128 })
    }
    @Test fun previewAndFinalShareTheirColours() {
        val look = FilmLook(channelMix = listOf(1.1f, -0.05f, -0.05f, 0f, 1f, 0f, 0f, 0.1f, 0.9f), saturation = 0.8f, fade = 0.05f,
            shadowTint = 0x203040, highlightTint = 0xFFE0B0, tintStrength = 0.3f)
        val src = PhotoFrame(3, 1, intArrayOf(0xFF204060.toInt(), 0xFFE0C0A0.toInt(), 0xFF808080.toInt()))
        val rr = LookRenderer(look)
        assertContentEquals(rr.render(src, RenderQuality.FINAL).argb, rr.render(src, RenderQuality.PREVIEW).argb)
    }
    @Test fun outputIsOpaque() {
        val out = LookRenderer(FilmLook(grain = 0.3f, vignette = 0.3f, halation = 0.3f)).render(grey, RenderQuality.FINAL)
        assertTrue(out.argb.all { (it ushr 24) == 0xFF })
    }
    @Test fun previewFrameRendersWithinBudget() {
        val rr = LookRenderer(FilmLook(saturation = 0.9f, fade = 0.04f, grain = 0.3f, vignette = 0.3f, halation = 0.2f))
        val src = PhotoFrameOps.filled(640, 480, 0xFF6688AA.toInt())
        repeat(20) { rr.render(src, RenderQuality.PREVIEW, it) }
        val times = (0 until 15).map { val t = System.nanoTime(); rr.render(src, RenderQuality.PREVIEW, it); (System.nanoTime() - t) / 1_000_000 }
        assertTrue(times.sorted()[7] < 50, "median ${times.sorted()[7]} ms")
    }
}
```

- [ ] **Step 2: Run** `--tests "com.eventmanager.app.photobooth.LookRendererTest"`. Expected: compile failure.
- [ ] **Step 3: Implement.** Precompute in the constructor one 256-entry LUT per channel that folds `curve`, the channel curve and `fade`, so the per-pixel colour stage is: mix (skipped when null), saturation or monochrome (Rec. 601 luma: 0.299, 0.587, 0.114), LUT, tint (blend towards `shadowTint` weighted by `1 - luma` and towards `highlightTint` weighted by `luma`, scaled by `tintStrength`). Vignette multiplies by a radial falloff that is 1.0 at the centre. Grain adds zero-mean noise from a hash of `(x / grainSize, y / grainSize, seed)`, strongest in mid-tones. Halation is a red-orange glow around pixels above 0.85 luma; in `PREVIEW` quality halation may be skipped and grain may use a cheaper hash, but the colour stage is the same code path for both qualities.
- [ ] **Step 4: Run the tests.** Expected: PASS. If the budget test fails, optimise the loop (no allocation per pixel, integer maths) before touching the threshold.
- [ ] **Step 5: Commit** `PhotoBooth: one rendering engine for preview and photo`.

### Task 3: The museum cameras and the appearance setting

**Files:**
- Create: `.../photobooth/VintageCamera.kt`, `.../photobooth/PhotoBoothAppearance.kt`
- Modify: the 7 `strings.xml` (camera names)
- Test: `.../photobooth/VintageCamerasTest.kt`, `.../photobooth/PhotoBoothAppearanceTest.kt`

**Interfaces:**
- Consumes: `FilmLook` (Task 2).
- Produces:
  - `enum class PrintFormat(val w: Int, val h: Int) { FOUR_THREE(4, 3), THREE_TWO(3, 2), SQUARE(1, 1), INSTANT_MINI(46, 62) }`
  - `enum class PrintFrame { NONE, THIN_WHITE, INSTANT_SQUARE, INSTANT_MINI }`
  - `enum class DateStampStyle { NONE, ORANGE_SEGMENTS, YELLOW_DIGITAL }`
  - `enum class FilmStock { PORTRA_400, GOLD_200, SUPERIA_400, KODACHROME_64, VELVIA_50, CINESTILL_800T, TRI_X_400, MONOCHROM, FADED_INSTANT; val look: FilmLook }`
  - `data class VintageCamera(val id: String, val year: Int, val look: FilmLook, val format: PrintFormat, val frame: PrintFrame, val dateStamp: DateStampStyle, val darkStrip: Boolean, val nameRes: StringResource)`
  - `object VintageCameras { const val DEFAULT_ID = "contax_t2"; val ALL: List<VintageCamera>; fun byId(id: String): VintageCamera?; val DEFAULT: VintageCamera }`
  - `data class ManualLook(val film: FilmStock?, val grain: Float, val vignette: Float, val frame: PrintFrame, val dateStamp: DateStampStyle)`
  - `sealed interface PhotoBoothAppearance { data class Camera(val id: String); data class Manual(val look: ManualLook); data object None; fun encode(): String; companion object { val DEFAULT = Camera(VintageCameras.DEFAULT_ID); fun decode(raw: String?): PhotoBoothAppearance } }`
  - `data class ResolvedLook(val look: FilmLook, val format: PrintFormat, val frame: PrintFrame, val dateStamp: DateStampStyle, val darkStrip: Boolean, val cameraId: String?)` and `fun PhotoBoothAppearance.resolve(): ResolvedLook`.

The collection, in this order (`id`, year, format, frame, date stamp, dark strip):

| id | year | format | frame | date stamp | dark strip |
|---|---|---|---|---|---|
| `photomaton_1925` | 1925 | FOUR_THREE | NONE | NONE | false |
| `leica_m3` | 1954 | THREE_TWO | NONE | NONE | true |
| `hasselblad_500c` | 1957 | SQUARE | THIN_WHITE | NONE | false |
| `kodak_instamatic` | 1963 | SQUARE | THIN_WHITE | NONE | false |
| `polaroid_sx70` | 1972 | SQUARE | INSTANT_SQUARE | NONE | false |
| `canon_ae1` | 1976 | THREE_TWO | NONE | NONE | true |
| `lomo_lca` | 1984 | THREE_TWO | NONE | NONE | true |
| `kodak_disposable` | 1987 | THREE_TWO | NONE | NONE | false |
| `contax_t2` | 1990 | THREE_TWO | NONE | NONE | false |
| `olympus_mju2` | 1997 | THREE_TWO | NONE | ORANGE_SEGMENTS | false |
| `fuji_instax_mini` | 1998 | INSTANT_MINI | INSTANT_MINI | NONE | false |
| `digicam_2002` | 2002 | FOUR_THREE | NONE | YELLOW_DIGITAL | false |

Display names (string keys `photobooth_camera_<id>`, same text in every locale except the two generic ones): Photomaton, Leica M3, Hasselblad 500C, Kodak Instamatic, Polaroid SX-70, Canon AE-1, Lomo LC-A, Kodak jetable (EN "Kodak disposable"), Contax T2, Olympus mju-II, Fuji Instax mini, Compact numérique (EN "Digital compact").

Encoding: `"camera:<id>"`, `"none"`, `"manual:<film name or ->|<grain>|<vignette>|<frame>|<dateStamp>"`.

- [ ] **Step 1: Write the failing tests**

```kotlin
class VintageCamerasTest {
    @Test fun twelveCamerasWithUniqueIdsInChronologicalOrder() {
        assertEquals(12, VintageCameras.ALL.size)
        assertEquals(12, VintageCameras.ALL.map { it.id }.toSet().size)
        assertEquals(VintageCameras.ALL.map { it.year }.sorted(), VintageCameras.ALL.map { it.year })
    }
    @Test fun defaultIsTheContax() { assertEquals("contax_t2", VintageCameras.DEFAULT.id) }
    @Test fun onlyTheRealDateBacksStampTheDate() {
        assertEquals(setOf("olympus_mju2", "digicam_2002"),
            VintageCameras.ALL.filter { it.dateStamp != DateStampStyle.NONE }.map { it.id }.toSet())
    }
    @Test fun instantCamerasCarryTheirOwnFrame() {
        assertEquals(PrintFrame.INSTANT_SQUARE, VintageCameras.byId("polaroid_sx70")!!.frame)
        assertEquals(PrintFrame.INSTANT_MINI, VintageCameras.byId("fuji_instax_mini")!!.frame)
    }
    @Test fun blackAndWhiteCamerasAreMonochrome() {
        listOf("photomaton_1925", "leica_m3", "hasselblad_500c").forEach { assertTrue(VintageCameras.byId(it)!!.look.monochrome, it) }
        assertFalse(VintageCameras.byId("contax_t2")!!.look.monochrome)
    }
    @Test fun everyLookIsDistinct() { assertEquals(12, VintageCameras.ALL.map { it.look }.toSet().size) }
}
class PhotoBoothAppearanceTest {
    @Test fun roundTrips() {
        val all = listOf(PhotoBoothAppearance.Camera("leica_m3"), PhotoBoothAppearance.None,
            PhotoBoothAppearance.Manual(ManualLook(FilmStock.GOLD_200, 0.25f, 0.5f, PrintFrame.THIN_WHITE, DateStampStyle.ORANGE_SEGMENTS)),
            PhotoBoothAppearance.Manual(ManualLook(null, 0f, 0f, PrintFrame.NONE, DateStampStyle.NONE)))
        all.forEach { assertEquals(it, PhotoBoothAppearance.decode(it.encode())) }
    }
    @Test fun unknownBlankOrBrokenFallsBackToTheDefault() {
        listOf(null, "", "camera:nope", "manual:GOLD_200|x|y", "garbage").forEach {
            assertEquals(PhotoBoothAppearance.DEFAULT, PhotoBoothAppearance.decode(it), "$it")
        }
    }
    @Test fun noneResolvesToNoLook() {
        val r = PhotoBoothAppearance.None.resolve()
        assertEquals(FilmLook.NONE, r.look); assertEquals(PrintFormat.FOUR_THREE, r.format); assertNull(r.cameraId)
    }
    @Test fun manualTakesTheFilmAndOverridesGrainAndVignette() {
        val r = PhotoBoothAppearance.Manual(ManualLook(FilmStock.TRI_X_400, 0.7f, 0.2f, PrintFrame.NONE, DateStampStyle.NONE)).resolve()
        assertTrue(r.look.monochrome); assertEquals(0.7f, r.look.grain); assertEquals(0.2f, r.look.vignette)
    }
}
```

- [ ] **Step 2: Run both test classes.** Expected: compile failure.
- [ ] **Step 3: Check the years.** Confirm each year in the table against two independent sources (manufacturer history page, museum or encyclopedia entry). Where a year cannot be confirmed, correct it, keep the list chronological, and say so in the commit message. Do not write any historical sentence yet: the museum texts belong to stage 3.
- [ ] **Step 4: Implement.** Give each `FilmStock` a `FilmLook` that follows the stock's known character (Portra: soft contrast, warm skin, low saturation; Gold: warm yellows, medium contrast; Superia: cool greens, magenta shadows; Kodachrome: deep saturated reds and blues, strong contrast; Velvia: very saturated, strong contrast; CineStill 800T: cool tungsten balance with red halation; Tri-X: contrasty monochrome with strong grain; Monochrom: fine, smooth monochrome; Faded instant: low contrast, lifted blacks, cyan shadows). Build each camera's look from a stock plus its own grain, vignette and fade, as the spec table section 6.2 describes. A manual look with `film = null` uses `FilmLook.NONE` as its base. `None` resolves to `FOUR_THREE`, `PrintFrame.NONE`, no date stamp, light strip.
- [ ] **Step 5: Add the 12 name strings to the 7 locale files.**
- [ ] **Step 6: Run the tests.** Expected: PASS.
- [ ] **Step 7: Commit** `PhotoBooth: twelve period cameras and the appearance setting`.

### Task 4: Date stamp and composition

**Files:**
- Create: `.../photobooth/DateStampRenderer.kt`, `.../photobooth/PhotoComposer.kt`
- Test: `.../photobooth/DateStampRendererTest.kt`, `.../photobooth/PhotoComposerTest.kt`

**Interfaces:**
- Consumes: `PhotoFrame`, `PhotoFrameOps`, `LookRenderer`, `RenderQuality`, `ResolvedLook`, `PrintFormat`, `PrintFrame`, `DateStampStyle`.
- Produces:
  - `enum class PhotoBoothMode(val shots: Int) { SINGLE(1), STRIP(4), GRID(4), POLAROID(1) }`
  - `class PhotoOverlays(val logo: PhotoFrame? = null, val caption: PhotoFrame? = null)` (pre-rendered images; stage 3 supplies them, stage 1 passes `PhotoOverlays()`).
  - `object DateStampRenderer { fun text(takenAtMillis: Long, zone: ZoneId, style: DateStampStyle): String; fun draw(dst: PhotoFrame, text: String, style: DateStampStyle, rightX: Int, bottomY: Int, digitHeight: Int) }`. Texts: `ORANGE_SEGMENTS` gives `'26 12 05` (apostrophe, two-digit year, month, day), `YELLOW_DIGITAL` gives `2026/12/05 23:41`, `NONE` gives `""`. Colours: orange `0xFFFF8A1E`, yellow `0xFFFFE23A`. Glyphs are seven-segment digits drawn with `fillRect`, plus space, apostrophe, slash and colon; no font file.
  - `object PhotoComposer`:
    - `const val MAX_EDGE = 2400`, `const val STRIP_WIDTH = 1100`, `const val STRIP_HEIGHT = 3420`, `const val GRID_WIDTH = 2400`, `const val GRID_HEIGHT = 2044`, `const val POLAROID_WIDTH = 2000`, `const val POLAROID_HEIGHT = 2400`, `const val THUMB_EDGE = 400`.
    - `fun availableModes(look: ResolvedLook, enabled: Set<PhotoBoothMode>): List<PhotoBoothMode>`: enum order, `POLAROID` removed when `look.frame` is `INSTANT_SQUARE` or `INSTANT_MINI`.
    - `fun shotAspect(mode: PhotoBoothMode, look: ResolvedLook): Pair<Int, Int>`: `SINGLE` uses the look's format, `STRIP` and `GRID` use 4:3, `POLAROID` uses 1:1.
    - `fun prepareShot(raw: PhotoFrame, mode: PhotoBoothMode, look: ResolvedLook, renderer: LookRenderer, seed: Int): PhotoFrame`: centre-crop to `shotAspect`, scale down to `MAX_EDGE` if larger, render `FINAL`.
    - `fun compose(mode: PhotoBoothMode, shots: List<PhotoFrame>, look: ResolvedLook, overlays: PhotoOverlays, takenAtMillis: Long, zone: ZoneId): PhotoFrame`.

Layouts (pixels):

- `SINGLE`: the shot itself. Frame `THIN_WHITE`: white border 3 % of the short edge. `INSTANT_SQUARE`: white card, 6 % margin left, right and top, 22 % at the bottom (percentages of the photo width). `INSTANT_MINI`: 7 %, 7 %, 20 %. Date stamp inside the photo, bottom right, inset 4 % of the short edge, digit height 3.5 % of the short edge. Logo bottom left, height 7 % of the short edge, same inset (on instant frames the logo and caption go in the bottom margin instead).
- `STRIP`: 1100 x 3420. Cells 1000 x 750 at x = 50, y = 50 + i * 790. Footer from y = 3170, height 250. Background white, black when `look.darkStrip`.
- `GRID`: 2400 x 2044. Cells 1110 x 832 at x = 60 or 1230, y = 60 or 952. Footer from y = 1784, height 260. Same background rule.
- `POLAROID`: 2000 x 2400 white card, square photo 1760 at (120, 120), bottom margin for logo and caption.
- Footers and bottom margins: logo on the left, caption on the right, date stamp centred under them when the look has one; each scaled to fit 60 % of the footer height.
- Shots smaller than their cell are scaled up to fill it.

- [ ] **Step 1: Write the failing tests**

```kotlin
class DateStampRendererTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val t = ZonedDateTime.of(2026, 12, 5, 23, 41, 0, 0, zone).toInstant().toEpochMilli()
    @Test fun texts() {
        assertEquals("'26 12 05", DateStampRenderer.text(t, zone, DateStampStyle.ORANGE_SEGMENTS))
        assertEquals("2026/12/05 23:41", DateStampRenderer.text(t, zone, DateStampStyle.YELLOW_DIGITAL))
        assertEquals("", DateStampRenderer.text(t, zone, DateStampStyle.NONE))
    }
    @Test fun drawsOnlyInsideItsBoxAndInItsColour() {
        val dst = PhotoFrameOps.filled(400, 100, 0xFF000000.toInt())
        DateStampRenderer.draw(dst, "'26 12 05", DateStampStyle.ORANGE_SEGMENTS, rightX = 390, bottomY = 90, digitHeight = 30)
        val lit = dst.argb.indices.filter { dst.argb[it] != 0xFF000000.toInt() }
        assertTrue(lit.isNotEmpty()); assertTrue(lit.all { dst.argb[it] == 0xFFFF8A1E.toInt() })
        assertTrue(lit.all { it % 400 <= 390 && it / 400 in 60..90 })
    }
    @Test fun eightLightsMoreSegmentsThanOne() {
        fun lit(s: String) = PhotoFrameOps.filled(60, 60, 0xFF000000.toInt()).also {
            DateStampRenderer.draw(it, s, DateStampStyle.YELLOW_DIGITAL, 55, 55, 40) }.argb.count { it != 0xFF000000.toInt() }
        assertTrue(lit("8") > lit("1") * 2)
    }
}
class PhotoComposerTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private fun look(id: String) = PhotoBoothAppearance.Camera(id).resolve()
    private fun shot(color: Int, w: Int = 1200, h: Int = 900) = PhotoFrameOps.filled(w, h, color)
    private val four = listOf(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00).map { shot(it.toInt()) }
    private fun PhotoFrame.at(x: Int, y: Int) = argb[y * width + x]

    @Test fun polaroidModeIsHiddenForInstantCameras() {
        val all = PhotoBoothMode.entries.toSet()
        assertEquals(PhotoBoothMode.entries.toList(), PhotoComposer.availableModes(look("contax_t2"), all))
        assertFalse(PhotoBoothMode.POLAROID in PhotoComposer.availableModes(look("polaroid_sx70"), all))
        assertFalse(PhotoBoothMode.POLAROID in PhotoComposer.availableModes(look("fuji_instax_mini"), all))
        assertEquals(listOf(PhotoBoothMode.STRIP), PhotoComposer.availableModes(look("contax_t2"), setOf(PhotoBoothMode.STRIP)))
    }
    @Test fun shotAspects() {
        assertEquals(3 to 2, PhotoComposer.shotAspect(PhotoBoothMode.SINGLE, look("contax_t2")))
        assertEquals(1 to 1, PhotoComposer.shotAspect(PhotoBoothMode.SINGLE, look("hasselblad_500c")))
        assertEquals(4 to 3, PhotoComposer.shotAspect(PhotoBoothMode.STRIP, look("hasselblad_500c")))
        assertEquals(1 to 1, PhotoComposer.shotAspect(PhotoBoothMode.POLAROID, look("contax_t2")))
    }
    @Test fun prepareShotCropsAndCapsTheSize() {
        val out = PhotoComposer.prepareShot(shot(-1, 4000, 3000), PhotoBoothMode.SINGLE, look("contax_t2"), LookRenderer(FilmLook.NONE), 0)
        assertEquals(2400, out.width); assertEquals(1600, out.height)
    }
    @Test fun stripPlacesFourShotsTopToBottom() {
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(1100, out.width); assertEquals(3420, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(10, 10))
        assertEquals(0xFFFF0000.toInt(), out.at(550, 400)); assertEquals(0xFF00FF00.toInt(), out.at(550, 1190))
        assertEquals(0xFF0000FF.toInt(), out.at(550, 1980)); assertEquals(0xFFFFFF00.toInt(), out.at(550, 2770))
    }
    @Test fun darkStripCamerasGetABlackStrip() {
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("leica_m3"), PhotoOverlays(), 0L, zone)
        assertEquals(0xFF000000.toInt(), out.at(10, 10))
    }
    @Test fun gridPlacesFourShotsInASquare() {
        val out = PhotoComposer.compose(PhotoBoothMode.GRID, four, look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(2400, out.width); assertEquals(2044, out.height)
        assertEquals(0xFFFF0000.toInt(), out.at(600, 400)); assertEquals(0xFF00FF00.toInt(), out.at(1800, 400))
        assertEquals(0xFF0000FF.toInt(), out.at(600, 1300)); assertEquals(0xFFFFFF00.toInt(), out.at(1800, 1300))
    }
    @Test fun smallShotsFillTheirCell() {
        val small = List(4) { shot(0xFF123456.toInt(), 320, 240) }
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, small, look("contax_t2"), PhotoOverlays(), 0L, zone)
        listOf(55 to 55, 1045 to 795, 55 to 795, 1045 to 55).forEach { (x, y) -> assertEquals(0xFF123456.toInt(), out.at(x, y)) }
    }
    @Test fun polaroidCard() {
        val out = PhotoComposer.compose(PhotoBoothMode.POLAROID, listOf(shot(0xFF112233.toInt(), 1000, 1000)), look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(2000, out.width); assertEquals(2400, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(60, 60)); assertEquals(0xFF112233.toInt(), out.at(1000, 1000)); assertEquals(0xFFFFFFFF.toInt(), out.at(1000, 2200))
    }
    @Test fun instantCameraFramesASinglePhoto() {
        val out = PhotoComposer.compose(PhotoBoothMode.SINGLE, listOf(shot(0xFF112233.toInt(), 1000, 1000)), look("polaroid_sx70"), PhotoOverlays(), 0L, zone)
        assertEquals(1120, out.width); assertEquals(1280, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(5, 5)); assertEquals(0xFF112233.toInt(), out.at(560, 560))
    }
    @Test fun dateStampOnlyForCamerasThatHadOne() {
        val black = listOf(shot(0xFF000000.toInt(), 1200, 800))
        val t = ZonedDateTime.of(2026, 12, 5, 23, 41, 0, 0, zone).toInstant().toEpochMilli()
        val stamped = PhotoComposer.compose(PhotoBoothMode.SINGLE, black, look("olympus_mju2"), PhotoOverlays(), t, zone)
        assertTrue(stamped.argb.any { it == 0xFFFF8A1E.toInt() })
        assertTrue(stamped.argb.indices.filter { stamped.argb[it] == 0xFFFF8A1E.toInt() }.all { it % 1200 > 600 && it / 1200 > 400 })
        val plain = PhotoComposer.compose(PhotoBoothMode.SINGLE, black, look("contax_t2"), PhotoOverlays(), t, zone)
        assertTrue(plain.argb.all { it == 0xFF000000.toInt() })
    }
    @Test fun logoGoesBottomLeftOfASinglePhoto() {
        val logo = PhotoFrameOps.filled(200, 100, 0xFFFF00FF.toInt())
        val out = PhotoComposer.compose(PhotoBoothMode.SINGLE, listOf(shot(0xFF000000.toInt(), 1200, 800)), look("contax_t2"), PhotoOverlays(logo = logo), 0L, zone)
        val lit = out.argb.indices.filter { out.argb[it] == 0xFFFF00FF.toInt() }
        assertTrue(lit.isNotEmpty()); assertTrue(lit.all { it % 1200 < 600 && it / 1200 > 400 })
    }
    @Test fun wrongNumberOfShotsIsRejected() {
        assertFailsWith<IllegalArgumentException> { PhotoComposer.compose(PhotoBoothMode.STRIP, four.take(3), look("contax_t2"), PhotoOverlays(), 0L, zone) }
    }
}
```

- [ ] **Step 2: Run both test classes.** Expected: compile failure.
- [ ] **Step 3: Implement `DateStampRenderer` and `PhotoComposer`** with the layouts above.
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit** `PhotoBooth: strips, grids, instant frames and the date stamp`.

### Task 5: Session, capture sequence, inactivity

**Files:**
- Create: `.../photobooth/PhotoBoothSession.kt`, `.../photobooth/CaptureSequence.kt`, `.../photobooth/InactivityTimer.kt`
- Test: `.../photobooth/PhotoBoothSessionTest.kt`, `.../photobooth/CaptureSequenceTest.kt`, `.../photobooth/InactivityTimerTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothMode`.
- Produces:
  - `data class SessionPhoto(val id: String, val mode: PhotoBoothMode, val file: File, val thumbFile: File, val width: Int, val height: Int, val takenAtMillis: Long)`
  - `class SessionPhotoStore(private val dir: File) { fun save(id: String, jpeg: ByteArray, thumbJpeg: ByteArray): Pair<File, File>?; fun delete(photo: SessionPhoto); fun clear(); companion object { const val DIR_NAME = "photobooth-session"; fun purge(dir: File) } }`. Files are `<id>.jpg` and `<id>_t.jpg`. `save` returns null when writing fails and leaves no partial file.
  - `class PhotoBoothSession(private val store: SessionPhotoStore) { val photos: StateFlow<List<SessionPhoto>>; val selectedIds: StateFlow<Set<String>>; val isFull: Boolean; fun add(photo: SessionPhoto): Boolean; fun discard(id: String); fun toggleSelected(id: String); fun end(); companion object { const val MAX_PHOTOS = 30 } }`. `discard` also deselects and deletes the files. `end` deletes every file and empties both lists.
  - `data class CaptureStep(val shotIndex: Int, val shotCount: Int, val countdownSeconds: Int)`, `object CaptureSequence { val TIMER_CHOICES = listOf(3, 5, 10); const val DEFAULT_TIMER = 5; const val BETWEEN_SHOTS_SECONDS = 3; fun steps(mode: PhotoBoothMode, timerSeconds: Int): List<CaptureStep> }`.
  - `class InactivityTimer(private val now: () -> Long, val timeoutMs: Long = 180_000, val warningMs: Long = 60_000) { fun touch(); fun pause(); fun resume(); fun remainingMs(): Long; fun warningSecondsLeft(): Int?; fun expired(): Boolean }`. Paused time does not count. `warningSecondsLeft` is null outside the last minute and while paused.

- [ ] **Step 1: Write the failing tests**

```kotlin
class CaptureSequenceTest {
    @Test fun singleShot() { assertEquals(listOf(CaptureStep(0, 1, 5)), CaptureSequence.steps(PhotoBoothMode.SINGLE, 5)) }
    @Test fun fourShotsUseTheTimerOnceThenThreeSeconds() {
        assertEquals(listOf(CaptureStep(0, 4, 10), CaptureStep(1, 4, 3), CaptureStep(2, 4, 3), CaptureStep(3, 4, 3)),
            CaptureSequence.steps(PhotoBoothMode.STRIP, 10))
        assertEquals(4, CaptureSequence.steps(PhotoBoothMode.GRID, 3).size)
    }
}
class InactivityTimerTest {
    private var clock = 0L
    private val timer = InactivityTimer({ clock })
    @Test fun expiresAfterThreeMinutes() { clock = 179_999; assertFalse(timer.expired()); clock = 180_000; assertTrue(timer.expired()) }
    @Test fun touchRestarts() { clock = 170_000; timer.touch(); clock = 340_000; assertFalse(timer.expired()); assertEquals(10_000, timer.remainingMs()) }
    @Test fun warningOnlyInTheLastMinute() {
        clock = 119_000; assertNull(timer.warningSecondsLeft())
        clock = 120_000; assertEquals(60, timer.warningSecondsLeft())
        clock = 179_001; assertEquals(1, timer.warningSecondsLeft())
    }
    @Test fun pausedTimeDoesNotCount() {
        clock = 100_000; timer.pause(); clock = 500_000; assertFalse(timer.expired()); assertNull(timer.warningSecondsLeft())
        timer.resume(); assertEquals(80_000, timer.remainingMs())
    }
}
class PhotoBoothSessionTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-test-${System.nanoTime()}")
    private val store = SessionPhotoStore(dir)
    private val session = PhotoBoothSession(store)
    private fun photo(id: String): SessionPhoto {
        val (f, t) = store.save(id, byteArrayOf(1, 2), byteArrayOf(3))!!
        return SessionPhoto(id, PhotoBoothMode.SINGLE, f, t, 10, 10, 0L)
    }
    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun addDiscardAndSelection() {
        assertTrue(session.add(photo("a"))); assertTrue(session.add(photo("b")))
        session.toggleSelected("a"); assertEquals(setOf("a"), session.selectedIds.value)
        session.toggleSelected("a"); assertTrue(session.selectedIds.value.isEmpty())
        session.toggleSelected("b"); session.discard("b")
        assertEquals(listOf("a"), session.photos.value.map { it.id }); assertTrue(session.selectedIds.value.isEmpty())
        assertFalse(File(dir, "b.jpg").exists()); assertFalse(File(dir, "b_t.jpg").exists())
    }
    @Test fun refusesTheThirtyFirstPhoto() {
        repeat(30) { assertTrue(session.add(photo("p$it"))) }
        assertTrue(session.isFull); assertFalse(session.add(photo("extra")))
        assertEquals(30, session.photos.value.size)
    }
    @Test fun endWipesEverything() {
        session.add(photo("a")); session.toggleSelected("a"); session.end()
        assertTrue(session.photos.value.isEmpty()); assertTrue(session.selectedIds.value.isEmpty())
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
    @Test fun purgeDeletesLeftovers() {
        store.save("old", byteArrayOf(1), byteArrayOf(1)); SessionPhotoStore.purge(dir)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
    @Test fun purgeOfAMissingFolderDoesNothing() { SessionPhotoStore.purge(File(dir, "nope")) }
    @Test fun saveFailureReturnsNull() {
        val blocked = File(dir, "file").apply { parentFile.mkdirs(); writeText("x") }
        assertNull(SessionPhotoStore(blocked).save("a", byteArrayOf(1), byteArrayOf(1)))
    }
}
```

- [ ] **Step 2: Run the three test classes.** Expected: compile failure.
- [ ] **Step 3: Implement the three files.**
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit** `PhotoBooth: session, shot sequence and inactivity timer`.

### Task 6: Image conversion per platform

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoFrameCodec.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/photobooth/PhotoFrameCodec.desktop.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/photobooth/PhotoFrameCodec.android.kt`
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/photobooth/PhotoFrameCodecTest.kt`

**Interfaces:**
- Consumes: `PhotoFrame`, `PhotoFrameOps`.
- Produces: `expect object PhotoFrameCodec { fun encodeJpeg(frame: PhotoFrame, quality: Int = 90): ByteArray; fun decode(bytes: ByteArray, maxEdge: Int): PhotoFrame?; fun toImageBitmap(frame: PhotoFrame): ImageBitmap }`. `decode` reads JPEG and PNG, applies the EXIF orientation, scales down to `maxEdge`, and returns null for unreadable bytes.

- [ ] **Step 1: Write the failing test**

```kotlin
class PhotoFrameCodecTest {
    @Test fun jpegRoundTripKeepsSizeAndColour() {
        val bytes = PhotoFrameCodec.encodeJpeg(PhotoFrameOps.filled(120, 80, 0xFF3366CC.toInt()))
        val back = PhotoFrameCodec.decode(bytes, 2400)!!
        assertEquals(120, back.width); assertEquals(80, back.height)
        val c = back.argb[40 * 120 + 60]
        assertTrue(abs(((c shr 16) and 0xFF) - 0x33) < 6 && abs(((c shr 8) and 0xFF) - 0x66) < 6 && abs((c and 0xFF) - 0xCC) < 6)
    }
    @Test fun decodeScalesDown() { assertEquals(100, PhotoFrameCodec.decode(PhotoFrameCodec.encodeJpeg(PhotoFrameOps.filled(400, 200, -1)), 100)!!.width) }
    @Test fun decodeOfGarbageIsNull() { assertNull(PhotoFrameCodec.decode(byteArrayOf(1, 2, 3), 100)) }
    @Test fun imageBitmapHasTheSameSize() {
        val bmp = PhotoFrameCodec.toImageBitmap(PhotoFrameOps.filled(12, 7, -1))
        assertEquals(12, bmp.width); assertEquals(7, bmp.height)
    }
}
```

- [ ] **Step 2: Run** `--tests "com.eventmanager.app.photobooth.PhotoFrameCodecTest"`. Expected: compile failure.
- [ ] **Step 3: Implement the desktop actual** with ImageIO (as `ProfilePhotoCodec` desktop does) and Skia for `toImageBitmap` (as `DesktopWebcamPreview.kt` does).
- [ ] **Step 4: Implement the Android actual** with `BitmapFactory`, `Bitmap.compress` and `asImageBitmap()`. Read the orientation with `android.media.ExifInterface` from a `ByteArrayInputStream`.
- [ ] **Step 5: Run the desktop test, then** `./gradlew :shared:compileDebugKotlinAndroid`. Expected: PASS, then BUILD SUCCESSFUL.
- [ ] **Step 6: Commit** `PhotoBooth: JPEG and bitmap conversion on both platforms`.

### Task 7: Camera, shared contract and desktop

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/camera/PhotoBoothCamera.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/photobooth/camera/PhotoBoothCamera.desktop.kt`
- Modify: `shared/src/desktopMain/kotlin/com/eventmanager/app/platform/hardware/DesktopWebcamPreview.kt` (make `WebcamFrameGrabber` and `GRAB_TIMEOUT_MS` `internal`; nothing else)
- Test: `shared/src/desktopTest/kotlin/com/eventmanager/app/photobooth/camera/DesktopPhotoResolutionTest.kt`

**Interfaces:**
- Consumes: `PhotoFrame`, `PhotoFrameOps`; existing `DesktopWebcamSupport.ensureInitialized()`, `MacCameraAuthorization.ensureAccess()`, `MacAvfFrameGrabber`, `WebcamFrameGrabber`.
- Produces (common):
  - `enum class CameraStatus { OPENING, READY, DENIED, UNAVAILABLE }`
  - `data class CameraDevice(val id: String, val label: String)`
  - `interface PhotoBoothCameraController { val status: StateFlow<CameraStatus>; val preview: StateFlow<PhotoFrame?>; suspend fun capture(): PhotoFrame? }`. Preview frames are upright, unmirrored, long edge 640 at most. `capture` returns an upright, unmirrored frame with a long edge of 2400 at most, or null.
  - `const val PHOTOBOOTH_PREVIEW_MAX_EDGE = 640`
  - `@Composable expect fun rememberPhotoBoothCamera(platformContext: PlatformContext, cameraId: String): PhotoBoothCameraController` (empty id means the default camera; the camera is released when the composable leaves).
  - `expect fun listPhotoBoothCameras(platformContext: PlatformContext): List<CameraDevice>`
- Produces (desktop, internal): `internal fun choosePhotoResolution(advertised: List<Dimension>): Dimension`.

- [ ] **Step 1: Write the failing test**

```kotlin
class DesktopPhotoResolutionTest {
    private fun d(w: Int, h: Int) = Dimension(w, h)
    @Test fun takesTheLargestUpToFullHd() {
        assertEquals(d(1920, 1080), choosePhotoResolution(listOf(d(640, 480), d(1280, 720), d(1920, 1080), d(3840, 2160))))
        assertEquals(d(1280, 960), choosePhotoResolution(listOf(d(640, 480), d(1280, 960), d(1280, 720))))
    }
    @Test fun fallsBackTo720pWhenNothingIsAdvertised() { assertEquals(d(1280, 720), choosePhotoResolution(emptyList())) }
    @Test fun keepsASmallCameraAsItIs() { assertEquals(d(320, 240), choosePhotoResolution(listOf(d(320, 240), d(176, 144)))) }
}
```

- [ ] **Step 2: Run it.** Expected: compile failure.
- [ ] **Step 3: Write the common contract** in `PhotoBoothCamera.kt`.
- [ ] **Step 4: Implement the desktop actual.** Follow the opening sequence of `DesktopWebcamQrScanView` (authorisation, native open, macOS `MacAvfFrameGrabber.start(1920, 1080)` fallback, `Denied` and no-camera cases) but with `choosePhotoResolution`, the webcam chosen by `cameraId` (its `name`; default the first), and without QR decoding. One loop on `Dispatchers.IO` grabs frames through `WebcamFrameGrabber`, keeps the latest full-size frame, and publishes a 640-edge copy to `preview` at 30 fps at most. `capture` converts the next full-size frame. No frame for 5 s sets `UNAVAILABLE`. Do not change the QR scanner's behaviour.
- [ ] **Step 5: Run the test and** `./gradlew :shared:compileKotlinDesktop`. Expected: PASS, BUILD SUCCESSFUL. Then run the existing scanner tests `--tests "*Webcam*"` to confirm nothing moved.
- [ ] **Step 6: Commit** `PhotoBooth: camera contract and desktop webcam`.

### Task 8: Camera on Android

**Files:**
- Modify: `gradle/libs.versions.toml`, `shared/build.gradle.kts` (androidMain dependencies)
- Create: `shared/src/androidMain/kotlin/com/eventmanager/app/photobooth/camera/PhotoBoothCamera.android.kt`

**Interfaces:**
- Consumes: the contract of Task 7, `PhotoFrameCodec.decode` (Task 6).
- Produces: the Android actuals of `rememberPhotoBoothCamera` and `listPhotoBoothCameras`. Camera ids are `"front"` and `"back"`; empty means front, falling back to back.

- [ ] **Step 1: Add CameraX 1.3.4** (`androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`) to the version catalog and to `androidMain`.
- [ ] **Step 2: Implement.** Bind to the `LocalLifecycleOwner` with two use cases: `ImageAnalysis` (output `RGBA_8888`, keep only latest, target 640x480) feeding `preview` after rotating by `imageInfo.rotationDegrees`, and `ImageCapture` (maximise quality) whose in-memory JPEG goes through `PhotoFrameCodec.decode(bytes, 2400)` plus the reported rotation. Ask for the `CAMERA` permission the way `QRScanner.kt` does; refusal sets `DENIED`, no camera sets `UNAVAILABLE`. Unbind on dispose.
- [ ] **Step 3: Run** `./gradlew :shared:compileDebugKotlinAndroid`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Commit** `PhotoBooth: camera on Android`.

### Task 9: The booth controller

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/photobooth/PhotoBoothController.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/photobooth/PhotoBoothControllerTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothSession`, `SessionPhoto`, `PhotoBoothMode`, `CaptureSequence`, `CaptureStep`, `PhotoFrame`.
- Produces:
  - `sealed interface BoothScreen { data object Capture; data class Countdown(val step: CaptureStep, val secondsLeft: Int); data object Developing; data class Result(val photoId: String); data object Gallery }`
  - `enum class BoothError { CAMERA, SAVE, SESSION_FULL }`
  - `class PhotoBoothController(private val scope: CoroutineScope, val session: PhotoBoothSession, private val capture: suspend () -> PhotoFrame?, private val process: suspend (mode: PhotoBoothMode, shots: List<PhotoFrame>) -> SessionPhoto?, private val waitOneSecond: suspend () -> Unit = { delay(1000) }, private val onTick: (secondsLeft: Int) -> Unit = {}, private val onShutter: () -> Unit = {})` with `val screen: StateFlow<BoothScreen>`, `val mode: StateFlow<PhotoBoothMode>`, `val timerSeconds: StateFlow<Int>`, `val error: StateFlow<BoothError?>`, `val shutterCount: StateFlow<Int>` (increments at each shot, drives the flash), and `fun selectMode(mode: PhotoBoothMode)`, `fun selectTimer(seconds: Int)`, `fun shoot()`, `fun cancelCountdown()`, `fun takeAnother()`, `fun showGallery()`, `fun backToCapture()`, `fun discard(photoId: String)`, `fun clearError()`, `fun endSession()`.

Behaviour: `shoot` is accepted only on `Capture`. It runs `CaptureSequence.steps(mode, timer)`: for each step it shows `Countdown(step, n)` from `countdownSeconds` down to 1, calling `onTick(n)` and `waitOneSecond()` each second, then `onShutter()`, increments `shutterCount` and calls `capture()`. After the last shot the screen is `Developing` while `process` runs, then `Result(photo.id)` once the photo is added to the session. A null from `capture` sets `BoothError.CAMERA` and returns to `Capture`; a null from `process` or a refused `session.add` sets `BoothError.SAVE`; a full session sets `SESSION_FULL` without starting. `discard` on the `Result` screen returns to `Capture`; in the gallery it stays there. `endSession` cancels any sequence, calls `session.end()` and returns to `Capture` with default mode and timer.

- [ ] **Step 1: Write the failing tests** (use `runBlocking` with `waitOneSecond = {}` and `scope = this`; no virtual-time library is available)

```kotlin
class PhotoBoothControllerTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-ctrl-${System.nanoTime()}")
    private val store = SessionPhotoStore(dir)
    private val session = PhotoBoothSession(store)
    private val frame = PhotoFrameOps.filled(4, 3, -1)
    private var captures = 0; private val ticks = mutableListOf<Int>(); private var shutters = 0; private var n = 0
    private fun photo(mode: PhotoBoothMode): SessionPhoto { val (f, t) = store.save("p${n++}", byteArrayOf(1), byteArrayOf(1))!!; return SessionPhoto(f.nameWithoutExtension, mode, f, t, 4, 3, 0L) }
    private fun controller(scope: CoroutineScope, capture: suspend () -> PhotoFrame? = { captures++; frame },
        process: suspend (PhotoBoothMode, List<PhotoFrame>) -> SessionPhoto? = { m, _ -> photo(m) }) =
        PhotoBoothController(scope, session, capture, process, waitOneSecond = {}, onTick = { ticks += it }, onShutter = { shutters++ })
    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun singleShotCountsDownThenShowsTheResult() = runBlocking {
        val c = controller(this); c.selectTimer(3); c.shoot(); c.awaitIdle()
        assertEquals(listOf(3, 2, 1), ticks); assertEquals(1, captures); assertEquals(1, shutters)
        assertEquals(BoothScreen.Result(session.photos.value.single().id), c.screen.value)
    }
    @Test fun stripTakesFourShotsAndMakesOnePhoto() = runBlocking {
        val seen = mutableListOf<Int>()
        val c = controller(this, process = { m, shots -> seen += shots.size; photo(m) })
        c.selectMode(PhotoBoothMode.STRIP); c.selectTimer(5); c.shoot(); c.awaitIdle()
        assertEquals(listOf(5, 4, 3, 2, 1, 3, 2, 1, 3, 2, 1, 3, 2, 1), ticks)
        assertEquals(4, captures); assertEquals(listOf(4), seen); assertEquals(1, session.photos.value.size); assertEquals(4, c.shutterCount.value)
    }
    @Test fun captureFailureReturnsToCaptureWithError() = runBlocking {
        val c = controller(this, capture = { null }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.CAMERA, c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun processFailureAddsNothing() = runBlocking {
        val c = controller(this, process = { _, _ -> null }); c.shoot(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(BoothError.SAVE, c.error.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun shootDuringCountdownIsIgnored() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.shoot(); yield(); assertTrue(c.screen.value is BoothScreen.Countdown)
        c.shoot(); gate.complete(Unit); c.awaitIdle()
        assertEquals(1, captures)
    }
    @Test fun shootIsRefusedWhenSessionIsFull() = runBlocking {
        repeat(30) { session.add(photo(PhotoBoothMode.SINGLE)) }
        val c = controller(this); c.shoot(); c.awaitIdle()
        assertEquals(0, captures); assertEquals(BoothError.SESSION_FULL, c.error.value)
    }
    @Test fun cancelStopsTheSequence() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val c = PhotoBoothController(this, session, { captures++; frame }, { m, _ -> photo(m) }, waitOneSecond = { gate.await() })
        c.shoot(); yield(); c.cancelCountdown(); c.awaitIdle()
        assertEquals(BoothScreen.Capture, c.screen.value); assertEquals(0, captures)
    }
    @Test fun discardOnTheResultScreenGoesBackToCapture() = runBlocking {
        val c = controller(this); c.shoot(); c.awaitIdle()
        c.discard(session.photos.value.single().id)
        assertEquals(BoothScreen.Capture, c.screen.value); assertTrue(session.photos.value.isEmpty())
    }
    @Test fun endSessionWipesAndResets() = runBlocking {
        val c = controller(this); c.selectMode(PhotoBoothMode.GRID); c.selectTimer(10); c.shoot(); c.awaitIdle(); c.showGallery()
        c.endSession()
        assertEquals(BoothScreen.Capture, c.screen.value); assertTrue(session.photos.value.isEmpty())
        assertEquals(PhotoBoothMode.SINGLE, c.mode.value); assertEquals(5, c.timerSeconds.value)
    }
}
```

`awaitIdle()` is a `suspend fun` on the controller that joins the running sequence job, if any. It is public because the tests need it.

- [ ] **Step 2: Run** `--tests "com.eventmanager.app.photobooth.PhotoBoothControllerTest"`. Expected: compile failure.
- [ ] **Step 3: Implement `PhotoBoothController`.**
- [ ] **Step 4: Run the tests.** Expected: PASS.
- [ ] **Step 5: Commit** `PhotoBooth: the controller that runs a shot sequence`.

### Task 10: Sounds

**Files:**
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/platform/PhotoBoothSound.kt`, `.../platform/PhotoBoothSoundPlayer.kt` (expect), `shared/src/desktopMain/kotlin/com/eventmanager/app/platform/PhotoBoothSoundPlayer.desktop.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/platform/PhotoBoothSoundPlayer.android.kt`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/platform/PhotoBoothSoundTest.kt`

**Interfaces:**
- Produces: `object PhotoBoothSound { const val SAMPLE_RATE: Int; const val PEAK: Float; val tick: ShortArray; val lastTick: ShortArray; val shutter: ShortArray; fun durationMs(samples: ShortArray): Int }`, `enum class PhotoBoothSoundKind { TICK, LAST_TICK, SHUTTER }`, `expect fun playPhotoBoothSound(context: PlatformContext, kind: PhotoBoothSoundKind)`.

Read `CloakroomScanSound.kt`, `CloakroomScanFeedback.desktop.kt` and its Android twin first and build these the same way (synthesised samples, same sample rate and peak, same playback code path).

- [ ] **Step 1: Write the failing test**

```kotlin
class PhotoBoothSoundTest {
    @Test fun durations() {
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.tick) in 60..150)
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.lastTick) in 60..200)
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.shutter) in 150..400)
    }
    @Test fun neverClips() {
        val limit = (PhotoBoothSound.PEAK * Short.MAX_VALUE).toInt()
        listOf(PhotoBoothSound.tick, PhotoBoothSound.lastTick, PhotoBoothSound.shutter).forEach { s -> assertTrue(s.all { abs(it.toInt()) <= limit }) }
    }
    @Test fun lastTickIsHigherThanTick() { assertFalse(PhotoBoothSound.tick.contentEquals(PhotoBoothSound.lastTick)) }
}
```

- [ ] **Step 2: Run it.** Expected: compile failure.
- [ ] **Step 3: Implement.** Tick: a short soft wooden click (the marimba timbre of the cloakroom sound, one note). Last tick: the same a fifth higher. Shutter: a two-part mechanical click (noise burst, short gap, lower thud), not a digital beep.
- [ ] **Step 4: Run the test, then both compiles.** Expected: PASS, BUILD SUCCESSFUL twice.
- [ ] **Step 5: Commit** `PhotoBooth: countdown ticks and shutter sound`.

### Task 11: Space model and settings

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/data/models/EnabledSpaces.kt`, `.../data/sync/InstitutionSettings.kt`, `.../data/sync/SettingsManager.kt`, `.../ui/viewmodel/EventManagerViewModel.kt`, `.../ui/components/KeepScreenAwake.kt`, the 7 `strings.xml`
- Test: extend `shared/src/commonTest/kotlin/com/eventmanager/app/data/models/EnabledSpacesTest.kt` and `.../data/sync/SettingsManagerSpacesTest.kt`; create `.../data/sync/SettingsManagerPhotoBoothTest.kt`

**Interfaces:**
- Produces:
  - `AppSpace.PHOTOBOOTH`; `EnabledSpaces(..., val photobooth: Boolean = false)` counted in `any` and `count`; `EnabledSpaces.resolve(backend, ticketingEnabled, posEnabled, cloakroomEnabled, photoBoothEnabled: Boolean = false)` with `photobooth = backend == BackendType.FIREBASE && photoBoothEnabled`; `EnabledSpaces.from` reads the new setting.
  - `InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED = "space_photobooth_enabled"`, in `ALL` and in `FIREBASE_ONLY_KEYS`.
  - `SettingsManager.isPhotoBoothSpaceEnabled(): Boolean` (default false), `setPhotoBoothSpaceEnabled(enabled: Boolean)`, both wired in `readInstitutionSettingValue` and `writeInstitutionSettingValue` like the cloakroom key.
  - Device-local: `SettingsManager.isKeepScreenOnPhotoBoothEnabled()` / `setKeepScreenOnPhotoBoothEnabled(enabled: Boolean)` (default false), `getPhotoBoothCameraId(): String` / `setPhotoBoothCameraId(id: String)` (default `""`), `isPhotoBoothExitLockEnabled()` / `setPhotoBoothExitLockEnabled(enabled: Boolean)` (default false).
  - `KeepAwakeSpace.PhotoBooth` with its branches in `flow()`, `set()` and the description `when`.
  - `EventManagerViewModel.setSpaceEnabled(AppSpace.PHOTOBOOTH, ...)`.

- [ ] **Step 1: Write the failing tests**

```kotlin
// EnabledSpacesTest
@Test fun photoBoothNeedsFirebaseAndItsToggle() {
    assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, true, photoBoothEnabled = true).photobooth)
    assertFalse(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true, photoBoothEnabled = false).photobooth)
    assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true, photoBoothEnabled = true).photobooth)
}
@Test fun photoBoothIsOffByDefaultAndCounts() {
    assertFalse(EnabledSpaces.DEFAULT.photobooth)
    val only = EnabledSpaces(ticketing = false, pos = false, cloakroom = false, photobooth = true)
    assertTrue(only.any); assertEquals(1, only.count)
}
```

In `SettingsManagerSpacesTest`, add a test built like the existing cloakroom ones: the PhotoBooth space is off by default, `setPhotoBoothSpaceEnabled(true)` makes `isPhotoBoothSpaceEnabled()` true, the institution value reads `"true"`, applying the remote value `"false"` turns it off, and `InstitutionSettingsKeys.isSyncedToSheets(SPACE_PHOTOBOOTH_ENABLED)` is false. In `SettingsManagerPhotoBoothTest`, with the same in-memory storage those tests use: the three device-local settings have the defaults above and keep a written value.

- [ ] **Step 2: Run** `--tests "*EnabledSpacesTest" --tests "*SettingsManagerSpacesTest" --tests "*SettingsManagerPhotoBoothTest"`. Expected: compile failure.
- [ ] **Step 3: Implement.** Add the string `keep_screen_on_photobooth_description` (FR "Garde l'écran allumé dans le PhotoBooth", EN "Keeps the screen on in the PhotoBooth") to the 7 locale files.
- [ ] **Step 4: Run the tests, then** `:shared:compileKotlinDesktop` (the new enum entries must be handled in every `when`). Expected: PASS, BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `PhotoBooth: space toggle and device settings in the model`.

### Task 12: The booth screens

**Files:**
- Create in `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/`: `PhotoBoothFlow.kt`, `PhotoBoothCaptureScreen.kt`, `PhotoBoothCountdownOverlay.kt`, `PhotoBoothResultScreen.kt`, `PhotoBoothGalleryScreen.kt`, `PhotoBoothPreview.kt`, `PhotoBoothSessionHolder.kt`
- Modify: the 7 `strings.xml`
- Test: `shared/src/commonTest/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothSessionHolderTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 1 to 11; `KeepScreenAwakeToggle` and `KeepScreenAwakeForSpace` with `KeepAwakeSpace.PhotoBooth`, `PlatformBackHandler`, `AnimatedBackground`, `rememberWideWelcomeFontFamily()`, `PlatformFileManager.getCacheDirectory()`.
- Produces:
  - `class PhotoBoothSessionHolder(private val cacheDir: File) { val session: PhotoBoothSession; val inactivity: InactivityTimer; fun purgeLeftovers() }`: one instance kept by `EventManagerViewModel` (`val photoBoothSessionHolder` created lazily from the platform cache directory), so a rotation or a recomposition never loses the session.
  - `@Composable fun PhotoBoothFlow(viewModel: EventManagerViewModel, platformContext: PlatformContext, onExit: () -> Unit, onOpenSettings: () -> Unit)`.
  - `@Composable fun PhotoBoothPreview(frame: PhotoFrame?, look: ResolvedLook, mode: PhotoBoothMode, modifier: Modifier)`: renders the latest camera frame through `LookRenderer` (`PREVIEW`), crops to `PhotoComposer.shotAspect`, mirrors, converts with `PhotoFrameCodec.toImageBitmap`, off the main thread, dropping frames when rendering is behind.

Screens, per spec section 5 (landscape; in portrait and on phones the controls go under the preview):

1. Capture: top bar (back, title, `KeepScreenAwakeToggle`, settings gear), large preview with a small label naming the camera, a column with the modes (`PhotoComposer.availableModes`), the timer chips (3, 5, 10 s), a large shutter button. Camera states `OPENING`, `DENIED`, `UNAVAILABLE` replace the preview with a message.
2. Countdown: the preview fills the screen. Large animated numeral in a ring that empties over each second, "Photo 2 / 4" for strip and grid, "Regardez la caméra". At each shutter: a white full-screen flash that fades over 400 ms (also the fill light), and the shutter sound. Tapping the screen during a countdown cancels it.
3. Developing: the last frame dimmed with a short progress indication.
4. Result: the photo large, "En reprendre une ?", buttons "Oui, encore une" (primary) and "Non, voir les photos", and "Jeter cette photo".
5. Gallery: grid of thumbnails, tap to select with a check mark, selected count, "Reprendre des photos", and "Terminer" (primary; stage 2 turns it into "Récupérer N photos"). A thumbnail can be opened large and discarded.

Rules:

- `process` for the controller: `PhotoComposer.prepareShot` for each raw shot, `PhotoComposer.compose`, `PhotoFrameCodec.encodeJpeg` for the photo and for a `THUMB_EDGE` copy, `store.save`, on `Dispatchers.Default`.
- Inactivity: every pointer event calls `inactivity.touch()`. It is paused during `Countdown` and `Developing`. It only runs when the session has at least one photo. In the last minute a banner shows "Session effacée dans 0:42" on every screen. On expiry: `controller.endSession()`.
- Leaving the flow (`onExit`, or the space being turned off) ends the session.
- Back: Gallery to Capture, Result to Capture, Countdown cancels, Capture exits.
- Errors (`BoothError`) show as a dismissible message: camera ("La caméra ne répond pas"), save ("La photo n'a pas pu être enregistrée"), full ("30 photos, c'est le maximum pour une session").

Strings (key, FR, EN; translate the other five locales):

| key | FR | EN |
|---|---|---|
| `photobooth_mode` | PhotoBooth | PhotoBooth |
| `photobooth_mode_single` | Unique | Single |
| `photobooth_mode_strip` | Bande | Strip |
| `photobooth_mode_grid` | Grille | Grid |
| `photobooth_mode_polaroid` | Polaroid | Polaroid |
| `photobooth_timer` | Retardateur | Timer |
| `photobooth_timer_seconds` | %1$d s | %1$d s |
| `photobooth_shoot` | Prendre la photo | Take the photo |
| `photobooth_shot_progress` | Photo %1$d / %2$d | Photo %1$d / %2$d |
| `photobooth_look_at_camera` | Regardez la caméra | Look at the camera |
| `photobooth_take_another_question` | En reprendre une ? | Take another one? |
| `photobooth_take_another_yes` | Oui, encore une | Yes, one more |
| `photobooth_take_another_no` | Non, voir les photos | No, see the photos |
| `photobooth_discard` | Jeter cette photo | Discard this photo |
| `photobooth_gallery_title` | Vos photos | Your photos |
| `photobooth_selected_count` | %1$d sélectionnées | %1$d selected |
| `photobooth_take_more` | Reprendre des photos | Take more photos |
| `photobooth_finish` | Terminer | Finish |
| `photobooth_session_ends_in` | Session effacée dans %1$s | Session erased in %1$s |
| `photobooth_camera_opening` | Ouverture de la caméra | Opening the camera |
| `photobooth_camera_denied` | L'accès à la caméra est refusé | Camera access is denied |
| `photobooth_camera_unavailable` | Aucune caméra disponible | No camera available |
| `photobooth_error_camera` | La caméra ne répond pas | The camera is not responding |
| `photobooth_error_save` | La photo n'a pas pu être enregistrée | The photo could not be saved |
| `photobooth_error_full` | 30 photos, c'est le maximum pour une session | 30 photos is the limit for one session |

- [ ] **Step 1: Write the failing test**

```kotlin
class PhotoBoothSessionHolderTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-holder-${System.nanoTime()}")
    @AfterTest fun cleanup() { dir.deleteRecursively() }
    @Test fun keepsOneSessionAndOneTimer() {
        val holder = PhotoBoothSessionHolder(dir)
        assertSame(holder.session, holder.session); assertSame(holder.inactivity, holder.inactivity)
    }
    @Test fun purgeLeftoversEmptiesTheSessionFolder() {
        File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs(); File(this, "old.jpg").writeText("x") }
        PhotoBoothSessionHolder(dir).purgeLeftovers()
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }
}
```

- [ ] **Step 2: Run it.** Expected: compile failure.
- [ ] **Step 3: Implement `PhotoBoothSessionHolder` and expose it from `EventManagerViewModel`.**
- [ ] **Step 4: Add the strings to the 7 locale files.**
- [ ] **Step 5: Implement `PhotoBoothPreview` and the five screens, then `PhotoBoothFlow`** which creates the camera (`rememberPhotoBoothCamera`), the controller (remembered, tied to the holder's session), wires sounds (`playPhotoBoothSound` on tick and shutter), the keep-awake effect and the back handler. Use the appearance default from Global Constraints through one function `currentPhotoBoothLook(): ResolvedLook` in `PhotoBoothFlow.kt`, so stage 3 has a single place to read the setting.
- [ ] **Step 6: Check the screens off screen.** Write a temporary desktop test that renders each screen with `ImageComposeScene` at 1280x800 and 800x1280, light and dark, with fake frames, and writes PNGs to the session scratch folder. Look at every PNG: no clipped text, no overlap, controls reachable, the style matches the welcome screen. Delete the temporary test before committing.
- [ ] **Step 7: Run the holder test and both compiles.** Expected: PASS, BUILD SUCCESSFUL twice.
- [ ] **Step 8: Commit** `PhotoBooth: capture, countdown, result and gallery screens`.

### Task 13: Welcome card, navigation, settings screen and exit lock

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/components/settings/SpacesSettingsContent.kt`, `.../ui/screens/WideWelcomeContent.kt`, `.../ui/screens/SettingsScreenVariant.kt`, `.../ui/screens/photobooth/PhotoBoothFlow.kt`, `shared/src/desktopMain/kotlin/com/eventmanager/app/ui/AppRootContent.desktop.kt`, `.../ui/desktop/DesktopNavigationHolder.kt`, `.../ui/screens/SettingsScreen.desktop.kt`, `shared/src/androidMain/kotlin/com/eventmanager/app/ui/AppRootContent.kt`, `.../ui/screens/SettingsScreen.kt`, the 7 `strings.xml`
- Create: `shared/src/commonMain/kotlin/com/eventmanager/app/ui/screens/photobooth/PhotoBoothSettingsContent.kt`, `.../photobooth/PhotoBoothSettingsScreen.kt`
- Test: extend `shared/src/commonTest/kotlin/com/eventmanager/app/ui/screens/CompactWelcomeLayoutTest.kt`

**Interfaces:**
- Consumes: `PhotoBoothFlow` (Task 12), the model and settings of Task 11, `listPhotoBoothCameras`, `CameraDevice` (Task 7), `AdminAuthRoute`.
- Produces: `SettingsScreenVariant.PhotoBoothBasic`; `onPhotoBoothSelected: (() -> Unit)? = null` on `WideWelcomeContent` and `CompactWelcomeContent`; `@Composable fun PhotoBoothSettingsScreen(viewModel: EventManagerViewModel, platformContext: PlatformContext, onBack: () -> Unit)`.

- [ ] **Step 1: Write the failing test**

```kotlin
// CompactWelcomeLayoutTest
@Test fun fourLandscapeCardsKeepTheFullRowWidth() { assertEquals(960.dp, compactWelcomeLandscapeRowMaxWidth(4)) }
```

- [ ] **Step 2: Run** `--tests "*CompactWelcomeLayoutTest"`. Expected: PASS already if the function has no upper bound, otherwise FAIL; either way keep the test.
- [ ] **Step 3: Check the wide layout with four cards** in an off-screen render at 1280x800 and 1920x1080 (temporary test, not committed): four cards on one row, none narrower than 260 dp; if they are, wrap to two rows of two.
- [ ] **Step 4: Add the switch to `SpacesSettingsContent`**, hidden on Sheets like the Vestiaire one, described with the welcome hint.
- [ ] **Step 5: Add the welcome card** (icon `Icons.Default.PhotoCamera`, title `photobooth_mode`, subtitle `welcome_photobooth_hint`) to both welcome layouts, after the Vestiaire card, and count it in `cardCount`.
- [ ] **Step 6: Wire the navigation on desktop and Android** exactly as `showCloakroom` is wired: a `showPhotoBooth` state, the welcome callback given only when `enabledSpaces.photobooth`, a branch that shows `PhotoBoothFlow` (inside `DesktopDramaticSpaceEntrance` on desktop), `showPhotoBooth` added to every place that lists the non-admin surfaces (`adminSurfaceActive`, the `DisposableEffect` keys, the resets), and the device sent back to the welcome screen when the space is turned off. At app start call `viewModel.photoBoothSessionHolder.purgeLeftovers()` once.
- [ ] **Step 7: Device settings.** `PhotoBoothSettingsScreen` wraps `SettingsScreen(variant = SettingsScreenVariant.PhotoBoothBasic, ...)` as `CloakroomSettingsScreen` does. `PhotoBoothSettingsContent` has: the camera choice (from `listPhotoBoothCameras`, hidden when there is one camera or none), the exit lock switch, and on phones the keep-awake row. The variant also shows language and app info, like `CloakroomBasic`, and no NFC reader or announcements page.
- [ ] **Step 8: Exit lock.** In `PhotoBoothFlow`, when `isPhotoBoothExitLockEnabled()`, leaving the booth and opening its settings first show `AdminAuthRoute`; success continues, back returns to the booth. The session is kept while the auth screen is shown.
- [ ] **Step 9: Strings** (7 locales):

| key | FR | EN |
|---|---|---|
| `welcome_photobooth_hint` | Photos souvenir avec des appareils d'époque | Souvenir photos with period cameras |
| `photobooth_settings_camera` | Caméra | Camera |
| `photobooth_settings_exit_lock` | Verrouiller la sortie | Lock the exit |
| `photobooth_settings_exit_lock_description` | Quitter le PhotoBooth ou ouvrir ses réglages demande un accès admin | Leaving the PhotoBooth or opening its settings requires admin access |

- [ ] **Step 10: Run the welcome layout test, then both compiles.** Expected: PASS, BUILD SUCCESSFUL twice.
- [ ] **Step 11: Commit** `PhotoBooth: welcome card, space switch and device settings`.

### Task 14: Stage check

**Files:** none committed.

- [ ] **Step 1: Run the whole desktop suite** `./gradlew :shared:desktopTest`. Expected: every test passes except `FirebaseOrgBootstrapProbeTest.deniedWithoutInvitationCode...`, which already fails on `main` (confirm it also fails there before accepting it).
- [ ] **Step 2: Run** `:shared:compileKotlinDesktop`, then `:shared:compileDebugKotlinAndroid`, then `:app:assembleDebug`. Expected: BUILD SUCCESSFUL three times.
- [ ] **Step 3: Contact sheet.** With a temporary test, render one real portrait photo (any photo on this Mac that is not committed) through the 12 cameras and the 9 film stocks, in SINGLE, plus one STRIP, GRID and POLAROID, into PNG files in the session scratch folder. Look at each: looks are clearly different from each other, skin tones stay believable, no banding, no clipped highlights, date stamps readable. Adjust look values and rerun until they hold. Send the contact sheet to the owner. Delete the temporary test.
- [ ] **Step 4: Measure.** In the isolated desktop test session (`./gradlew -I ~/.noctulist-test/test-run.init.gradle :desktopApp:run`, with the space switched on), log the preview frame rate and the time from shutter to result for a strip. Record both numbers in the commit message of any tuning commit. Targets: 20 fps or more, under 2 s.
- [ ] **Step 5: Restore the two dylibs**, confirm `git status` is clean, and list for the owner what only they can check: the booth on a real Android tablet (camera permission, orientation, front camera, fluidity), the desktop webcam with `--no-daemon`, the exit lock with a real admin badge, the looks on real faces in backstage light.
