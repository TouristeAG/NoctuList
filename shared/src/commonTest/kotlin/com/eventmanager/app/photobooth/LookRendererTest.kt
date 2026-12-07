package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
        // A guard against an order-of-magnitude slowdown, not a benchmark: the frame budget is 50 ms, the limit 10x
        // that, so a loaded machine never fails it.
        assertTrue(times.sorted()[7] < 500, "median ${times.sorted()[7]} ms")
    }

    // M13: the grain cell follows the frame's long edge (2400 px is the reference), never below 1 px.
    @Test fun grainCellScalesWithTheLongEdge() {
        assertEquals(listOf(1, 1, 2), listOf(640, 1000, 2400).map { LookRenderer.grainCell(2, it) })
        assertEquals(listOf(2, 3, 6), listOf(640, 1000, 2400).map { LookRenderer.grainCell(6, it) })
        assertEquals(listOf(1, 1, 1), listOf(640, 1000, 2400).map { LookRenderer.grainCell(1, it) })
        assertEquals(4, LookRenderer.grainCell(2, 4800))
    }
}
