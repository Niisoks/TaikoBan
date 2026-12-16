package com.example.taikoban.ui.taiko

import android.graphics.ComposeShader
import android.graphics.PorterDuff
import android.util.LruCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Traditional wagara patterns. Each is drawn once into a tile the size of one repeat, then repeated
 * by a shader. Drawing them as live paths cost about half as much render time again per frame while
 * scrolling the song list, so keep new patterns to this shape.
 */

/**
 * One repeat of a pattern. [draw] paints the marks for a tile the size of the draw scope, and has to
 * include whatever pokes in from the neighbouring repeats.
 */
internal enum class Wagara(val width: Dp, val height: Dp, val draw: DrawScope.(mark: Color, ground: Color, scale: Float) -> Unit) {

    /** Rows of triangles. */
    UROKO(48.dp, 80.dp, { mark, _, _ ->
        val w = size.width
        val h = size.height / 2
        val path = Path()
        for (row in 0..1) {
            var x = if (row == 0) 0f else -w / 2
            val top = row * h
            while (x < w) {
                path.moveTo(x + w / 2, top)
                path.lineTo(x + w, top + h)
                path.lineTo(x, top + h)
                path.close()
                x += w
            }
        }
        drawPath(path, mark)
    }),

    /** Waves of concentric arches. */
    SEIGAIHA(44.dp, 44.dp, { mark, _, scale ->
        val radius = size.width / 2
        val path = Path()
        for (row in 0..3) {
            var x = if (row % 2 == 0) -size.width else -radius
            while (x <= size.width + radius) {
                for (ring in 1..3) path.addArc(Rect(Offset(x, row * radius), radius * ring / 3), 180f, 180f)
                x += radius * 2
            }
        }
        drawPath(path, mark, style = Stroke(1.5.dp.toPx() * scale))
    }),

    /** Staggered tie-dye dots. */
    KANOKO(44.dp, 44.dp, { mark, _, scale ->
        val step = size.width
        val line = Stroke(4.dp.toPx() * scale)
        for (row in -1..3) {
            for (column in -1..1) {
                val centre = Offset(column * step + if (row % 2 == 0) 0f else step / 2, row * step / 2)
                drawCircle(mark, step * 0.24f, centre, style = line)
                drawCircle(mark, step * 0.09f, centre)
            }
        }
    }),

    /** Hemp leaf stars, which are triangles each split from the middle. */
    ASANOHA(64.dp, 64.dp * sqrt(3f), { mark, _, scale ->
        val side = size.width
        val height = size.height / 2
        val path = Path()
        fun triangle(a: Offset, b: Offset, c: Offset) {
            val middle = (a + b + c) / 3f
            path.moveTo(a.x, a.y)
            path.lineTo(b.x, b.y)
            path.lineTo(c.x, c.y)
            path.close()
            for (corner in listOf(a, b, c)) {
                path.moveTo(middle.x, middle.y)
                path.lineTo(corner.x, corner.y)
            }
        }
        for (row in -1..2) {
            val top = row * height
            val bottom = top + height
            val shift = if (row % 2 == 0) 0f else side / 2
            for (column in -2..2) {
                val x = shift + column * side
                val topLeft = Offset(x, top)
                val bottomMiddle = Offset(x + side / 2, bottom)
                triangle(topLeft, Offset(x + side, top), bottomMiddle)
                triangle(topLeft, bottomMiddle, Offset(x - side / 2, bottom))
            }
        }
        drawPath(path, mark, style = Stroke(2.5.dp.toPx() * scale))
    }),

    /** Overlapping rings. */
    SHIPPO(56.dp, 56.dp, { mark, _, scale ->
        val radius = size.width / 2
        val line = Stroke(3.dp.toPx() * scale)
        for (row in -1..3) {
            for (column in -1..2) {
                val centre = Offset(column * radius * 2 + if (row % 2 == 0) 0f else radius, row * radius)
                drawCircle(mark, radius, centre, style = line)
            }
        }
    }),

    /** Checks. */
    ICHIMATSU(72.dp, 72.dp, { mark, _, _ ->
        val check = Size(size.width / 2, size.height / 2)
        drawRect(mark, Offset.Zero, check)
        drawRect(mark, Offset(check.width, check.height), check)
    }),

    /** Columns of arrow fletching, pointing up and down by turns. */
    YAGASURI(80.dp, 48.dp, { mark, ground, scale ->
        val half = size.width / 4
        val band = size.height / 2
        val path = Path()
        for (column in 0..1) {
            val left = column * half * 2
            val middle = left + half
            val right = middle + half
            // How far the middle of the feather is from its edges.
            val dip = if (column == 0) half else -half
            for (repeat in -2..2) {
                val top = repeat * band * 2
                path.moveTo(left, top)
                path.lineTo(middle, top + dip)
                path.lineTo(right, top)
                path.lineTo(right, top + band)
                path.lineTo(middle, top + dip + band)
                path.lineTo(left, top + band)
                path.close()
            }
        }
        drawPath(path, mark)
        val spine = 2.dp.toPx() * scale
        for (i in 0..2) drawRect(ground, Offset(i * half * 2 - spine / 2, 0f), Size(spine, size.height))
    }),
}

private data class TileKey(val pattern: Wagara, val ground: Color, val mark: Color, val scale: Float, val density: Float)

// Every card of a genre shares a tile, so there are only ever a couple of dozen of these.
private val tiles = LruCache<TileKey, ImageBitmap>(64)

private fun CacheDrawScope.tile(pattern: Wagara, ground: Color, mark: Color, scale: Float): ImageBitmap {
    val key = TileKey(pattern, ground, mark, scale, density)
    tiles.get(key)?.let { return it }
    val width = (pattern.width.toPx() * scale).roundToInt().coerceAtLeast(1)
    val height = (pattern.height.toPx() * scale).roundToInt().coerceAtLeast(1)
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(image), Size(width.toFloat(), height.toFloat())) {
        drawRect(ground)
        pattern.draw(this, mark, ground, scale)
    }
    tiles.put(key, image)
    return image
}

/**
 * Fills the background with [pattern]. With [fadeFrom], a fraction of the height, it's solid down to
 * there and clear by the bottom, without needing a layer.
 */
internal fun Modifier.wagara(
    pattern: Wagara,
    ground: Color,
    mark: Color,
    scale: Float = 1f,
    fadeFrom: Float? = null,
): Modifier = drawWithCache {
    val repeated = ImageShader(tile(pattern, ground, mark, scale), TileMode.Repeated, TileMode.Repeated)
    val shader = if (fadeFrom == null) repeated else ComposeShader(
        repeated,
        LinearGradientShader(
            from = Offset.Zero,
            to = Offset(0f, size.height),
            colors = listOf(Color.Black, Color.Black, Color.Transparent),
            colorStops = listOf(0f, fadeFrom, 1f),
        ),
        PorterDuff.Mode.DST_IN,
    )
    val brush = ShaderBrush(shader)
    onDrawBehind { drawRect(brush) }
}

private val FestivalGround = Color(0xFFFFC84A)
private val FestivalTriangles = Color(0xFFF9BC38)

/** The background of Taiko styled pages that aren't about one genre. */
fun Modifier.festivalGround(): Modifier = urokoPattern(FestivalGround, FestivalTriangles)

/** Uroko: rows of triangles, the festival ground behind a page. */
fun Modifier.urokoPattern(ground: Color, triangle: Color, scale: Float = 1f): Modifier =
    wagara(Wagara.UROKO, ground, triangle, scale)

/** Seigaiha: waves of concentric arches, for banners. */
fun Modifier.seigaihaPattern(ground: Color, line: Color, scale: Float = 1f): Modifier =
    wagara(Wagara.SEIGAIHA, ground, line, scale)
