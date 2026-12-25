package com.noop.ui

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sign

// The marks every chart in Charts.kt is drawn with, in one place so they read as one family. Sizes are dp:
// the old charts drew in raw pixels, which on a modern phone is a hairline under a dp wide.

internal object ChartKit {
    val line = 2.dp
    val sparkLine = 1.5.dp
    val dot = 4.dp
    /** Gap in the card's own colour around a dot, so it stays readable where it crosses the line. */
    val dotRing = 2.dp
    val barRadius = 4.dp
    /** Room above and below the plotted values, so a dot at the extreme is not cut off. */
    val inset = 6.dp

    fun fill(color: Color, height: Float): Brush = Brush.verticalGradient(
        colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)), startY = 0f, endY = height,
    )
}

/**
 * Slope at each point for a monotone cubic through [pts] (Fritsch-Carlson). The curve passes through every
 * reading and never overshoots between two of them, so smoothing cannot draw a peak that was not measured.
 */
internal fun monotoneSlopes(pts: List<Offset>): FloatArray {
    val n = pts.size
    val slopes = FloatArray(n)
    if (n < 2) return slopes
    val secants = FloatArray(n - 1) { i ->
        val dx = pts[i + 1].x - pts[i].x
        if (dx > 0f) (pts[i + 1].y - pts[i].y) / dx else 0f
    }
    slopes[0] = secants[0]
    slopes[n - 1] = secants[n - 2]
    for (i in 1 until n - 1) {
        val a = secants[i - 1]
        val b = secants[i]
        slopes[i] = if (sign(a) * sign(b) <= 0f) 0f
        else sign(a) * minOf(abs(a + b) / 2f, 3f * abs(a), 3f * abs(b))
    }
    return slopes
}

/** Append the smooth line through [pts]; the pen must already be on the first point. */
internal fun Path.smoothThrough(pts: List<Offset>) {
    val m = monotoneSlopes(pts)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        val third = (b.x - a.x) / 3f
        cubicTo(a.x + third, a.y + m[i - 1] * third, b.x - third, b.y - m[i] * third, b.x, b.y)
    }
}

internal fun smoothLine(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts.first().x, pts.first().y)
    smoothThrough(pts)
}

/** The area between the smooth line through [pts] and [baseline]. */
internal fun smoothArea(pts: List<Offset>, baseline: Float): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts.first().x, baseline)
    lineTo(pts.first().x, pts.first().y)
    smoothThrough(pts)
    lineTo(pts.last().x, baseline)
    close()
}

internal fun Density.chartStroke(): Stroke =
    Stroke(width = ChartKit.line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Three quiet horizontal rules: top, middle and bottom of the plotted range. */
internal fun DrawScope.drawChartGrid(top: Float, bottom: Float, left: Float = 0f) {
    val width = 1.dp.toPx()
    for (y in listOf(top, (top + bottom) / 2f, bottom)) {
        drawLine(Palette.hairline, Offset(left, y), Offset(size.width, y), strokeWidth = width)
    }
}

internal fun DrawScope.drawChartDot(center: Offset, color: Color) {
    drawCircle(Palette.surfaceRaised, ChartKit.dot.toPx() + ChartKit.dotRing.toPx(), center)
    drawCircle(color, ChartKit.dot.toPx(), center)
}

/** Paint for [drawChartReadout]. Remember it: allocating one per frame shows up while dragging. */
internal fun Density.chartReadoutPaint(textPx: Float = 13.sp.toPx()): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = textPx
    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
}

/** The selected value in a small pill at the top of the plot, centred on [x] and kept inside the chart. */
internal fun DrawScope.drawChartReadout(label: String, x: Float, paint: Paint) {
    paint.color = Palette.surfaceBase.toArgb()
    val padX = 8.dp.toPx()
    val padY = 4.dp.toPx()
    val metrics = paint.fontMetrics
    val w = paint.measureText(label) + padX * 2
    val h = metrics.descent - metrics.ascent + padY * 2
    val left = (x - w / 2f).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
    drawRoundRect(Palette.textPrimary, Offset(left, 0f), Size(w, h), CornerRadius(h / 2f, h / 2f))
    drawContext.canvas.nativeCanvas.drawText(label, left + padX, padY - metrics.ascent, paint)
}

/** A bar standing on the baseline: round at the value end, square where it meets the axis. */
internal fun DrawScope.drawChartBar(left: Float, top: Float, width: Float, baseline: Float, color: Color) {
    val r = minOf(ChartKit.barRadius.toPx(), width / 2f, (baseline - top).coerceAtLeast(0f))
    drawPath(
        Path().apply {
            moveTo(left, baseline)
            lineTo(left, top + r)
            quadraticBezierTo(left, top, left + r, top)
            lineTo(left + width - r, top)
            quadraticBezierTo(left + width, top, left + width, top + r)
            lineTo(left + width, baseline)
            close()
        },
        color,
    )
}
