package com.noop.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The smooth line may round corners, but it must never draw a value that was not measured. */
class ChartKitTest {

    /** The lowest and highest y the curve reaches between points [i] and [i]+1. */
    private fun range(pts: List<Offset>, i: Int): ClosedFloatingPointRange<Float> {
        val m = monotoneSlopes(pts)
        val a = pts[i]
        val b = pts[i + 1]
        val third = (b.x - a.x) / 3f
        val c1 = a.y + m[i] * third
        val c2 = b.y - m[i + 1] * third
        val ys = (0..100).map { step ->
            val t = step / 100f
            val u = 1f - t
            u * u * u * a.y + 3 * u * u * t * c1 + 3 * u * t * t * c2 + t * t * t * b.y
        }
        return ys.min()..ys.max()
    }

    @Test
    fun curveStaysBetweenTheTwoReadingsItJoins() {
        val pts = listOf(50f, 52f, 140f, 139f, 60f, 60f, 95f, 10f).mapIndexed { i, y -> Offset(i * 10f, y) }
        for (i in 0 until pts.lastIndex) {
            val r = range(pts, i)
            assertTrue("dips below at $i", r.start >= minOf(pts[i].y, pts[i + 1].y) - 0.01f)
            assertTrue("overshoots at $i", r.endInclusive <= maxOf(pts[i].y, pts[i + 1].y) + 0.01f)
        }
    }

    @Test
    fun straightLineStaysStraight() {
        monotoneSlopes(List(5) { Offset(it * 2f, it * 6f) }).forEach { assertEquals(3f, it, 0.001f) }
    }

    @Test
    fun tooFewOrStackedPointsAreSafe() {
        assertEquals(0, monotoneSlopes(emptyList()).size)
        assertEquals(1, monotoneSlopes(listOf(Offset(1f, 1f))).size)
        assertTrue(monotoneSlopes(listOf(Offset(1f, 1f), Offset(1f, 9f))).all { it.isFinite() })
    }
}
