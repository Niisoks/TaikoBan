package com.example.taikoban.ui.taiko

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Traditional wagara patterns, drawn as a single cached path each so scrolling stays cheap.

private val FestivalGround = Color(0xFFFFC84A)
private val FestivalTriangles = Color(0xFFF9BC38)

/** The background of every Taiko styled page. */
fun Modifier.festivalGround(): Modifier = urokoPattern(FestivalGround, FestivalTriangles)

/** Uroko: rows of triangles, the festival ground behind a page. */
fun Modifier.urokoPattern(ground: Color, triangle: Color): Modifier = clipToBounds().drawWithCache {
    val width = 48.dp.toPx()
    val height = 40.dp.toPx()
    val path = Path()
    var row = 0
    while (row * height < size.height) {
        var x = if (row % 2 == 0) 0f else -width / 2
        val top = row * height
        while (x < size.width) {
            path.moveTo(x + width / 2, top)
            path.lineTo(x + width, top + height)
            path.lineTo(x, top + height)
            path.close()
            x += width
        }
        row++
    }
    onDrawBehind {
        drawRect(ground)
        drawPath(path, triangle)
    }
}

/** Seigaiha: waves of concentric arches, for banners. */
fun Modifier.seigaihaPattern(ground: Color, line: Color): Modifier = clipToBounds().drawWithCache {
    val radius = 22.dp.toPx()
    val stroke = Stroke(1.5.dp.toPx())
    val path = Path()
    var row = 0
    while ((row - 1) * radius < size.height) {
        var x = if (row % 2 == 0) 0f else radius
        val y = row * radius
        while (x - radius < size.width) {
            for (ring in 1..3) {
                val r = radius * ring / 3
                path.addArc(Rect(Offset(x, y), r), 180f, 180f)
            }
            x += radius * 2
        }
        row++
    }
    onDrawBehind {
        drawRect(ground)
        drawPath(path, line, style = stroke)
    }
}
