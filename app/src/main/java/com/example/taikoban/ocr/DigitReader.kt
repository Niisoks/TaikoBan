package com.example.taikoban.ocr

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reads the number in one field of a warped results panel by template-matching each digit.
 * Mirrors Profile.glyphs/read in tools/ocr_profile.py; keep the two in sync.
 */
class DigitReader {

    private class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
        fun inside(o: Box) = this !== o && x >= o.x && y >= o.y && x + w <= o.x + o.w && y + h <= o.y + o.h
    }

    private class Segmentation(val light: Mat, val boxes: List<Box>)

    fun read(warpedRgba: Mat, profile: GameProfile, field: OcrField): Reading {
        val roiRect = profile.rois.getValue(field)
        val roi = warpedRgba.submat(roiRect)
        val v = darkestChannelInverse(roi)

        val h = roi.rows()
        val tries = listOf(max(1, h / 22), max(1, h / 14), max(1, h / 10)).map { segment(v, it) }
        val regularTries = tries.filter { it.boxes.isNotEmpty() && isRegular(it.boxes) }
        val seg = (regularTries.ifEmpty { tries }).maxBy { it.boxes.size }
        if (seg.boxes.isEmpty()) return Reading(null, -3.0, false)

        val templates = profile.templatesFor(field)
        val sb = StringBuilder()
        var confidence = 1.0
        for (b in seg.boxes) {
            val glyph = glyphPixels(seg.light, b, profile)
            val aspect = b.w.toDouble() / b.h
            val scored = templates
                .map { t -> ncc(glyph, t.pixels) - profile.aspectPenalty * abs(aspect - t.aspect) to t.digit }
                .sortedByDescending { it.first }
            sb.append(scored[0].second)
            confidence = minOf(confidence, scored[0].first - scored[1].first)
        }

        val width = roi.cols().toDouble()
        val last = seg.boxes.last()
        val right = (last.x + last.w) / width
        val medianH = median(seg.boxes.map { it.h }) / width
        if (!isRegular(seg.boxes)) confidence = -1.0
        if (abs(right - profile.rightEdges.getValue(field)) > 0.6 * medianH) confidence = -2.0 // digits missing at the end
        if (leftInk(v, seg.boxes, profile) > profile.maxLeftInk) confidence = -4.0 // leading digit leaked away
        if (sb.length > 1 && sb[0] == '0') confidence = -5.0 // numbers never start with 0: a leading digit is missing

        val value = sb.toString().toIntOrNull()
        return Reading(value, confidence, value != null && confidence >= profile.margin)
    }

    /** Max of R,G,B: the digits' dark outline is low here whatever the background colour. */
    private fun darkestChannelInverse(roiRgba: Mat): Mat {
        val ch = mutableListOf<Mat>()
        Core.split(roiRgba, ch)
        val v = Mat()
        Core.max(ch[0], ch[1], v)
        Core.max(v, ch[2], v)
        return v
    }

    /** Digit fills = light regions enclosed by the dark outline (not touching the ROI edge). */
    private fun segment(v: Mat, k: Int): Segmentation {
        val dark = Mat()
        Imgproc.threshold(v, dark, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        Imgproc.dilate(dark, dark, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble())))
        val light = Mat()
        Core.bitwise_not(dark, light)

        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()
        val n = Imgproc.connectedComponentsWithStats(light, labels, stats, centroids, 4, CvType.CV_32S)
        val rows = v.rows()
        val cols = v.cols()
        val cands = mutableListOf<Box>()
        val s = IntArray(5)
        for (i in 1 until n) {
            stats.get(i, 0, s)
            val (x, y, w, h, area) = s.toList()
            if (x == 0 || y == 0 || x + w >= cols || y + h >= rows || area < 20) continue
            cands += Box(x, y, w, h)
        }
        val boxes = cands
            .filter { b -> cands.none { b.inside(it) } && b.h > 0.4 * rows }
            .sortedBy { it.x }
        return Segmentation(light, boxes)
    }

    /** Width of dark-outline columns left of the first digit, in digit heights. */
    private fun leftInk(v: Mat, boxes: List<Box>, profile: GameProfile): Double {
        val dark = Mat()
        Imgproc.threshold(v, dark, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        val medianH = median(boxes.map { it.h })
        val start = (profile.inkSkip * v.cols()).toInt()
        val end = maxOf((boxes.first().x - 0.15 * medianH).toInt(), start)
        val y0 = boxes.minOf { it.y }
        val y1 = boxes.maxOf { it.y + it.h }
        if (end <= start || y1 <= y0) return 0.0
        val strip = dark.submat(y0, y1, start, end)
        val rows = strip.rows()
        val col = ByteArray(rows)
        var inky = 0
        for (c in 0 until strip.cols()) {
            val column = Mat()
            strip.col(c).copyTo(column)
            column.get(0, 0, col)
            if (col.count { it.toInt() != 0 } > profile.inkColumn * rows) inky++
        }
        return inky / medianH
    }

    /** False if the gaps between glyphs suggest a digit went missing. */
    private fun isRegular(boxes: List<Box>): Boolean {
        if (boxes.size < 2) return true
        val centers = boxes.map { it.x + it.w / 2.0 }
        val maxPitch = centers.zipWithNext { a, b -> b - a }.max()
        return maxPitch < 0.95 * median(boxes.map { it.h })
    }

    /** Same as numpy.median: averages the two middle values for an even count. */
    private fun median(values: List<Int>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
    }

    private fun glyphPixels(light: Mat, b: Box, profile: GameProfile): FloatArray {
        val resized = Mat()
        Imgproc.resize(light.submat(Rect(b.x, b.y, b.w, b.h)), resized,
            Size(profile.glyphW.toDouble(), profile.glyphH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val f = Mat()
        resized.convertTo(f, CvType.CV_32F, 1.0 / 255)
        val out = FloatArray(profile.glyphW * profile.glyphH)
        f.get(0, 0, out)
        return out
    }

    private fun ncc(a: FloatArray, b: FloatArray): Double {
        val ma = a.average()
        val mb = b.average()
        var num = 0.0
        var da = 0.0
        var db = 0.0
        for (i in a.indices) {
            val x = a[i] - ma
            val y = b[i] - mb
            num += x * y
            da += x * x
            db += y * y
        }
        return num / (sqrt(da * db) + 1e-6)
    }
}
