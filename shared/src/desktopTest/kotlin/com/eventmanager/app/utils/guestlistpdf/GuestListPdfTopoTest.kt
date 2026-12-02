package com.eventmanager.app.utils.guestlistpdf

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuestListPdfTopoTest {
    private val w = GuestListPdfLayout.PAGE_WIDTH
    private val h = GuestListPdfLayout.PAGE_HEIGHT
    private val light = GuestListPdfPalette.Light

    private fun contours(seed: Int, palette: GuestListPdfPalette = light) =
        GuestListPdfTopo.contours(seed, w, h, palette)

    @Test fun sameSeedGivesSameContours() {
        val a = contours(11)
        val b = contours(11)
        assertEquals(a.size, b.size)
        a.indices.forEach { i ->
            assertContentEquals(a[i].points, b[i].points)
            assertEquals(a[i].argb, b[i].argb)
        }
    }

    @Test fun differentSeedsDiffer() {
        val a = contours(11)
        val b = contours(29)
        val same = a.size == b.size && a.indices.all { a[it].points.contentEquals(b[it].points) }
        assertFalse(same)
    }

    @Test fun contoursAreNotEmptyAndStayInsidePage() {
        listOf(11, 29, 47).forEach { seed ->
            val lines = contours(seed)
            assertTrue(lines.size in 10..400, "seed $seed gave ${lines.size} polylines")
            val points = lines.sumOf { it.points.size / 2 }
            assertTrue(points in 500..40_000, "seed $seed gave $points points")
            // chained curves, not loose 2-point segments
            assertTrue(points / lines.size >= 8, "seed $seed: polylines are too short")
            lines.forEach { l ->
                assertTrue(l.points.size >= 4 && l.points.size % 2 == 0)
                assertEquals(0.6f, l.width)
                l.points.indices.forEach { i ->
                    assertTrue(l.points[i] in 0f..(if (i % 2 == 0) w else h))
                }
            }
        }
    }

    @Test fun colorsComeOnlyFromPaletteTopo() {
        listOf(GuestListPdfPalette.Light, GuestListPdfPalette.Dark).forEach { p ->
            val used = contours(11, p).map { it.argb }.toSet()
            assertTrue(used.isNotEmpty())
            assertTrue(p.topo.containsAll(used))
        }
    }
}
