package com.example.taikoban.ui.taiko

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.taikoban.objects.PassStatus

/** A crown drawn as vectors, so unlike the small crown PNGs it stays sharp at any size. */
@Composable
fun TaikoCrown(status: PassStatus, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1.15f)) {
        val w = size.width
        val h = size.height
        fun at(x: Float, y: Float) = Offset(w * x, h * y)

        val body = Path().apply {
            val points = listOf(
                at(0.12f, 0.32f), at(0.33f, 0.50f), at(0.50f, 0.18f), at(0.67f, 0.50f),
                at(0.88f, 0.32f), at(0.80f, 0.74f), at(0.20f, 0.74f),
            )
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        val tips = listOf(at(0.12f, 0.30f), at(0.50f, 0.16f), at(0.88f, 0.30f))
        val tipRadius = w * 0.075f
        val bandTop = at(0.20f, 0.78f)
        val bandSize = Size(w * 0.60f, h * 0.14f)
        val line = w * 0.11f

        val ink = if (status == PassStatus.FAIL) TaikoColors.Muted else TaikoColors.Ink
        val colors = when (status) {
            PassStatus.DONDER_FULL_COMBO -> listOf(
                Color(0xFF5B8CFF), Color(0xFF3FE6F0), Color(0xFF9BF23A), Color.White,
                Color(0xFFFFEE32), Color(0xFFFF9A28), Color(0xFFFF5CE0),
            )
            PassStatus.FULL_COMBO -> listOf(Color(0xFFFFF09A), Color(0xFFE0B020), Color(0xFFFFE650), Color(0xFFD9A514))
            PassStatus.PASS -> listOf(Color(0xFFE6FAF8), Color(0xFF9EC9C8), Color(0xFFD2F0EE), Color(0xFF8DB8B8))
            PassStatus.FAIL -> listOf(Color(0xFFD5D2CF), Color(0xFFC2BEBB))
        }
        val fill = Brush.horizontalGradient(colors, startX = w * 0.08f, endX = w * 0.92f)

        // All the outlines first, so the fills join up into one shape.
        drawPath(body, ink, style = Stroke(line, join = StrokeJoin.Round))
        tips.forEach { drawCircle(ink, tipRadius + line / 2, it) }
        drawRect(ink, bandTop, bandSize, style = Stroke(line, join = StrokeJoin.Round))

        drawPath(body, fill)
        tips.forEach { drawCircle(fill, tipRadius, it) }
        drawRect(fill, bandTop, bandSize)
    }
}

@Preview
@Composable
private fun TaikoCrownPreview() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PassStatus.values().forEach { TaikoCrown(it, Modifier.size(56.dp)) }
    }
}
