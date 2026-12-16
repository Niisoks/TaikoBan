package com.example.taikoban.ocr

import org.json.JSONArray
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.floor

// Small numpy stand-ins, so ScreenReader/TitleMatcher read the same as tools/ocr_screen.py.

internal fun JSONArray.ints() = IntArray(length()) { getInt(it) }
internal fun JSONArray.doubles() = DoubleArray(length()) { getDouble(it) }

/** [x0, y0, x1, y1] as a Rect. */
internal fun JSONArray.rect() = ints().let { (a, b, c, d) -> Rect(a, b, c - a, d - b) }

/** The values of an 8-bit single channel Mat as 0..255, row by row. Works on submats. */
internal fun Mat.byteValues(): IntArray {
    val copy = if (isContinuous) this else clone()
    val bytes = ByteArray(rows() * cols())
    copy.get(0, 0, bytes)
    return IntArray(bytes.size) { bytes[it].toInt() and 0xff }
}

internal fun Mat.channels3(): List<Mat> = ArrayList<Mat>(3).also { Core.split(this, it) }

internal fun Mat.maxChannel(): Mat {
    val (b, g, r) = channels3()
    val out = Mat()
    Core.max(b, g, out)
    Core.max(out, r, out)
    return out
}

internal fun Mat.minChannel(): Mat {
    val (b, g, r) = channels3()
    val out = Mat()
    Core.min(b, g, out)
    Core.min(out, r, out)
    return out
}

internal fun Mat.toFloat(scale: Double = 1.0): Mat = Mat().also { convertTo(it, CvType.CV_32F, scale) }

/** numpy.percentile with its default linear interpolation, for 0..255 values. */
internal fun percentile(values: IntArray, percent: Double): Double {
    if (values.isEmpty()) return 0.0
    val counts = IntArray(256)
    values.forEach { counts[it]++ }
    fun nth(n: Int): Int {
        var seen = 0
        for (v in 0..255) {
            seen += counts[v]
            if (seen > n) return v
        }
        return 255
    }
    val position = percent / 100 * (values.size - 1)
    val below = floor(position).toInt()
    val low = nth(below)
    val high = nth(minOf(below + 1, values.size - 1))
    return low + (position - below) * (high - low)
}

/** Per-channel percentile of a 3-channel Mat. */
internal fun Mat.channelPercentiles(percent: Double): DoubleArray =
    channels3().map { percentile(it.byteValues(), percent) }.toDoubleArray()

internal class TemplateHit(val score: Double, val x: Int, val y: Int)

internal fun bestMatch(image: Mat, template: Mat): TemplateHit {
    if (template.rows() > image.rows() || template.cols() > image.cols()) return TemplateHit(-1.0, 0, 0)
    val result = Mat()
    Imgproc.matchTemplate(image, template, result, Imgproc.TM_CCOEFF_NORMED)
    val found = Core.minMaxLoc(result)
    return TemplateHit(found.maxVal, found.maxLoc.x.toInt(), found.maxLoc.y.toInt())
}
