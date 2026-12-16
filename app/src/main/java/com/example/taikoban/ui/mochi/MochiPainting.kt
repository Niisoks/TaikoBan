package com.example.taikoban.ui.mochi

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser

// The mochi is painted on a 512 x 512 artboard with SVG style path strings.

internal val Ink = Color(0xFF35201F)

// Parsing isn't free and the same few dozen shapes are drawn over and over.
private val parsed = HashMap<String, Path>()

private fun shape(data: String): Path = parsed.getOrPut(data) { PathParser().parsePathString(data).toPath() }

internal fun DrawScope.fill(data: String, color: Color = Ink) {
    drawPath(shape(data), color)
}

internal fun DrawScope.line(data: String, width: Float = 15f, color: Color = Ink) {
    drawPath(shape(data), color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A filled shape with an ink outline. */
internal fun DrawScope.inked(data: String, color: Color, width: Float = 13f) {
    fill(data, color)
    line(data, width)
}

internal fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, color: Color = Ink) {
    drawOval(color, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
}
