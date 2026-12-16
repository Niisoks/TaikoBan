package com.example.taikoban.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONObject
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max

/**
 * Picks the song by drawing each known title in the game's font and comparing it to the title bar.
 * There's no free-text OCR: a song that isn't in the list gives null. Mirrors tools/ocr_screen.py.
 */
internal class TitleMatcher(private val c: JSONObject) {

    private class Candidate(val title: String, val image: Mat, val score: Double)

    private val rendered = ConcurrentHashMap<String, Mat>()
    private val height = c.getInt("height")

    fun read(photo: Mat, homography: Mat, panel: Mat, white: DoubleArray, titles: List<String>, font: Typeface): String? {
        if (titles.isEmpty()) return null
        val mask = titleMask(photo, homography, panel, white) ?: return null
        val aspect = mask.cols().toDouble() / mask.rows()
        val width = max(30, (height * aspect).toInt())
        val query = normalise(mask, width)
        val chunks = max(1, (width / c.getDouble("chunk") + 0.5).toInt())
        val maxAspectLog = c.getDouble("maxAspectLog")

        val scored = titles.mapNotNull { title ->
            val drawn = rendered.getOrPut(title) { render(title, font) }
            if (drawn.empty() || abs(ln(aspect * drawn.rows() / drawn.cols())) > maxAspectLog) return@mapNotNull null
            val image = normalise(drawn, width)
            val padded = pad(image, 12)
            val total = (0 until chunks).sumOf { k ->
                val a = k * width / chunks
                val b = (k + 1) * width / chunks
                bestMatch(padded.submat(0, padded.rows(), a, b + 24), query.submat(0, height, a, b)).score
            }
            Candidate(title, image, total / chunks)
        }.sortedByDescending { it.score }

        val best = scored.firstOrNull() ?: return null
        if (best.score < c.getDouble("minScore")) return null
        if (scored.size > 1 && best.score - scored[1].score < c.getDouble("minMargin")) return null
        return best.title.takeIf { everyWindowAgrees(query, best.image) }
    }

    /** One wrong character hardly moves the average, so also demand every narrow window agrees. */
    private fun everyWindowAgrees(query: Mat, image: Mat): Boolean {
        val width = query.cols()
        val shift = c.getInt("windowShift")
        val padded = pad(image, shift)
        val window = minOf(width, (height * c.getDouble("window")).toInt())
        val starts = (0 until max(1, width - window) step max(1, window / 3)) + (width - window)
        val scores = starts.mapNotNull { u ->
            val part = query.submat(0, height, u, u + window)
            val deviation = MatOfDouble()
            Core.meanStdDev(part, MatOfDouble(), deviation)
            if (deviation.get(0, 0)[0] < 1) null
            else bestMatch(padded.submat(0, padded.rows(), u, u + window + 2 * shift), part).score
        }
        if (scores.isEmpty()) return false
        val mean = scores.average()
        // The sharper the photo, the less excuse any one character has for not matching.
        val ratio = c.getDouble(if (mean >= c.getDouble("cleanScore")) "cleanWindowRatio" else "minWindowRatio")
        val worst = scores.minOf { it }
        return worst >= c.getDouble("minWindow") && worst >= ratio * mean
    }

    private fun normalise(mask: Mat, width: Int): Mat {
        val small = Mat()
        Imgproc.resize(mask, small, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val out = small.toFloat()
        Imgproc.GaussianBlur(out, out, Size(3.0, 3.0), 0.0)
        return out
    }

    private fun pad(image: Mat, sides: Int): Mat {
        val out = Mat()
        Core.copyMakeBorder(image, out, 4, 4, sides, sides, Core.BORDER_CONSTANT, Scalar(0.0))
        return out
    }

    /** The outlined title's dark outline as a tight mask; empty if nothing could be drawn. */
    private fun render(title: String, font: Typeface): Mat {
        val stroke = c.getInt("stroke").toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = c.getInt("textSize").toFloat()
            color = Color.WHITE
        }
        val outline = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2 * stroke // Android centres the stroke on the glyph's edge
            strokeJoin = Paint.Join.ROUND
            color = Color.BLACK
        }
        val metrics = fill.fontMetrics
        val margin = 2 * stroke
        val bitmap = Bitmap.createBitmap(
            ceil(fill.measureText(title) + 2 * margin).toInt(),
            ceil(metrics.bottom - metrics.top + 2 * margin).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawText(title, margin, margin - metrics.top, outline)
        canvas.drawText(title, margin, margin - metrics.top, fill)
        val rgba = Mat()
        Utils.bitmapToMat(bitmap, rgba)
        bitmap.recycle()
        val mask = Mat()
        Imgproc.cvtColor(rgba, mask, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.threshold(mask, mask, 127.0, 255.0, Imgproc.THRESH_BINARY_INV)
        val box = Imgproc.boundingRect(mask)
        return if (box.width == 0) Mat() else mask.submat(box).clone()
    }

    /**
     * The title as dark letters on white, for reading text this app doesn't know yet. The game draws
     * titles as white letters with a thick dark outline, which text readers struggle with, so this
     * keeps only what the outline encloses (the letters' fill, and the holes inside letters) and
     * inverts it: the bright fill turns dark, the bar-coloured holes turn grey, everything else white.
     * Null if no title was found.
     */
    fun titleImage(photo: Mat, homography: Mat, panel: Mat, white: DoubleArray): Mat? {
        val title = locate(photo, homography, panel, white) ?: return null
        val pad = 6
        val x0 = maxOf(0, title.x0 - pad)
        val y0 = maxOf(0, title.y0 - pad)
        val x1 = minOf(title.band.cols(), title.x1 + pad)
        val y1 = minOf(title.band.rows(), title.y1 + pad)
        val w = x1 - x0
        val h = y1 - y0

        // Every dark pixel is a wall, thickened a little to close gaps in the outline.
        val walls = Mat()
        Imgproc.dilate(title.dark.submat(y0, y1, x0, x1), walls, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)))
        val open = Mat()
        Core.bitwise_not(walls, open)
        val floodMask = Mat.zeros(h + 2, w + 2, CvType.CV_8U)
        for (x in 0 until w) for (y in intArrayOf(0, h - 1)) floodOutside(open, floodMask, x, y)
        for (y in 0 until h) for (x in intArrayOf(0, w - 1)) floodOutside(open, floodMask, x, y)
        // Flooded pixels are now 128; what's still 255 is enclosed by the outline.
        val enclosed = Mat()
        Core.compare(open, Scalar(255.0), enclosed, Core.CMP_EQ)

        val brightness = Mat()
        title.band.submat(y0, y1, x0, x1).maxChannel().convertTo(brightness, CvType.CV_8U)
        Core.normalize(brightness, brightness, 0.0, 255.0, Core.NORM_MINMAX, -1, enclosed)
        val ink = Mat(h, w, CvType.CV_8U, Scalar(255.0))
        val inverted = Mat()
        Core.bitwise_not(brightness, inverted)
        inverted.copyTo(ink, enclosed)
        val framed = Mat()
        Core.copyMakeBorder(ink, framed, 16, 16, 16, 16, Core.BORDER_CONSTANT, Scalar(255.0))
        return framed
    }

    private fun floodOutside(image: Mat, mask: Mat, x: Int, y: Int) {
        val v = ByteArray(1)
        image.get(y, x, v)
        if (v[0].toInt() and 0xFF == 255) Imgproc.floodFill(image, mask, org.opencv.core.Point(x.toDouble(), y.toDouble()), Scalar(128.0))
    }

    private fun titleMask(photo: Mat, homography: Mat, panel: Mat, white: DoubleArray): Mat? {
        val title = locate(photo, homography, panel, white) ?: return null
        val cropped = title.labels.submat(title.y0, title.y1, title.x0, title.x1).clone()
        val ids = IntArray(cropped.rows() * cropped.cols())
        cropped.get(0, 0, ids)
        val mask = Mat(cropped.rows(), cropped.cols(), CvType.CV_8U)
        mask.put(0, 0, ByteArray(ids.size) { if (title.taken[ids[it]]) 255.toByte() else 0 })
        return deskew(mask)
    }

    /** Where the title is in the title bar ([band]), and which outline pieces ([taken] labels) make it up. */
    private class Located(
        val band: Mat, val dark: Mat, val labels: Mat, val taken: BooleanArray,
        val x0: Int, val y0: Int, val x1: Int, val y1: Int,
    )

    private fun locate(photo: Mat, homography: Mat, panel: Mat, white: DoubleArray): Located? {
        val score = panel.submat(280, 290, 100, 515).channelPercentiles(50.0)
        val is2P = score[0] / white[0] > score[2] / white[2] // the 2P panel's score box is blue
        val centres = c.getJSONArray("centre").ints()
        val centre = centres[if (is2P) 1 else 0]
        val (left, top, right, bottom) = c.getJSONArray("band").ints()
        val slope = c.getDouble("slope")
        val shift = Mat(3, 3, CvType.CV_64F)
        shift.put(0, 0, 1.0, 0.0, -(centre + left).toDouble(), -slope, 1.0, -top + slope * centres[0], 0.0, 0.0, 1.0)
        val transform = Mat()
        Core.gemm(shift, homography, 1.0, Mat(), 0.0, transform)
        val band = Mat()
        Imgproc.warpPerspective(photo, band, transform, Size((right - left).toDouble(), (bottom - top).toDouble()),
            Imgproc.INTER_LINEAR, Core.BORDER_CONSTANT, Scalar(255.0, 255.0, 255.0))

        val v = band.maxChannel().toFloat()
        val k = c.getDouble("backgroundDilate")
        val blur = c.getDouble("backgroundBlur")
        val background = Mat()
        Imgproc.dilate(v, background, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(k, k)))
        Imgproc.blur(background, background, Size(blur, blur))
        Core.multiply(background, Scalar(c.getDouble("darkRatio")), background)
        val dark = Mat()
        Core.compare(v, background, dark, Core.CMP_LT)

        val labels = Mat()
        val stats = Mat()
        val n = Imgproc.connectedComponentsWithStats(dark, labels, stats, Mat(), 8, CvType.CV_32S)
        val parts = (1 until n).mapNotNull { i ->
            val s = IntArray(5)
            stats.get(i, 0, s)
            val (x, y, w, h, area) = s
            if (x > 0 && y > 0 && x + w < dark.cols() && y + h < dark.rows() && area >= 25) Part(x, y, x + w, y + h, i) else null
        }
        val seed = parts.filter { it.y1 - it.y0 >= 25 }
            .minByOrNull { abs((it.x0 + it.x1) / 2.0 + left) } ?: return null

        var (x0, y0, x1, y1) = seed
        val taken = BooleanArray(n)
        taken[seed.label] = true
        do {
            var grew = false
            for (p in parts) {
                val middle = (p.y0 + p.y1) / 2.0
                if (taken[p.label] || middle <= y0 - 5 || middle >= y1 + 5) continue
                if (p.x0 < x1 + 48 && p.x1 > x0 - 48) {
                    taken[p.label] = true
                    x0 = minOf(x0, p.x0); y0 = minOf(y0, p.y0)
                    x1 = maxOf(x1, p.x1); y1 = maxOf(y1, p.y1)
                    grew = true
                }
            }
        } while (grew)

        return Located(band, dark, labels, taken, x0, y0, x1, y1)
    }

    private data class Part(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val label: Int)

    private fun deskew(mask: Mat): Mat? {
        val w = mask.cols()
        val padded = Mat()
        Core.copyMakeBorder(mask, padded, 24, 24, 0, 0, Core.BORDER_CONSTANT, Scalar(0.0))
        var best: Mat? = null
        var bestEnergy = -1.0
        for (i in 0 until 17) {
            val slope = -0.02 + i * 0.0025
            val m = Mat(2, 3, CvType.CV_64F)
            m.put(0, 0, 1.0, 0.0, 0.0, -slope, 1.0, slope * w / 2)
            val out = Mat()
            Imgproc.warpAffine(padded, out, m, padded.size(), Imgproc.INTER_LINEAR)
            Imgproc.threshold(out, out, 127.0, 255.0, Imgproc.THRESH_BINARY)
            val rows = Mat()
            Core.reduce(out, rows, 1, Core.REDUCE_SUM, CvType.CV_64F)
            val energy = rows.dot(rows) // highest when the line of text is level
            if (energy > bestEnergy) {
                bestEnergy = energy
                best = out
            }
        }
        val level = best ?: return null
        val box = Imgproc.boundingRect(level)
        return if (box.width == 0) null else level.submat(box)
    }
}
