package com.example.taikoban.ocr

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreRank
import org.json.JSONObject
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reads the crown, difficulty, soul gauge, score rank and new-best gain off a warped results panel.
 * Mirrors tools/ocr_screen.py; keep the two in sync. All tunables come from profile.json.
 * Every reader returns null rather than guess. Images here are BGR.
 */
class ScreenReader private constructor(
    private val config: JSONObject,
    private val crownOutline: Mat,
    private val labels: Map<DifficultyLevel, Mat>,
    private val ranks: Map<ScoreRank, Mat>,
    private val deltaTemplates: List<DigitTemplate>,
) {
    private class Gauge(val percent: Int?, val yellow: Boolean)

    private val crownFill: IntArray = fillInside(crownOutline)
    private val titleMatcher = TitleMatcher(config.getJSONObject("title"))

    fun read(
        photo: Mat,
        homography: Mat,
        panel: Mat,
        numbers: Map<OcrField, Int>,
        titles: List<String>,
        font: android.graphics.Typeface,
    ): ScreenInfo {
        val white = whiteOf(panel)
        val gauge = readGauge(photo, homography, white)
        val delta = readDelta(panel)
        val points = numbers[OcrField.POINTS]
        return ScreenInfo(
            crown = readCrown(panel, white, gauge)?.takeIf { it.agreesWith(numbers[OcrField.OK], numbers[OcrField.BAD]) },
            difficulty = readDifficulty(panel, white),
            gauge = gauge.percent,
            rank = readRank(panel, white),
            bestDelta = delta?.takeIf { points == null || it <= points },
            title = titleMatcher.read(photo, homography, panel, white, titles, font),
        )
    }

    /** The title as black letters on white (grey), for reading a title that isn't in the list yet. */
    fun titleImage(photo: Mat, homography: Mat, panel: Mat): Mat? =
        titleMatcher.titleImage(photo, homography, panel, whiteOf(panel))

    private fun whiteOf(panel: Mat): DoubleArray = panel.submat(config.getJSONArray("white").rect())
        .channelPercentiles(config.getDouble("whitePercentile"))
        .map { max(1.0, it) }.toDoubleArray()

    /** False if the crown can't go with the Ok/Bad counts that were read. */
    private fun PassStatus.agreesWith(ok: Int?, bad: Int?): Boolean = when (this) {
        PassStatus.DONDER_FULL_COMBO -> (ok ?: 0) == 0 && (bad ?: 0) == 0
        PassStatus.FULL_COMBO -> (bad ?: 0) == 0 && !(ok == 0 && bad == 0)
        PassStatus.PASS -> bad != 0
        PassStatus.FAIL -> true
    }

    private fun readCrown(panel: Mat, white: DoubleArray, gauge: Gauge): PassStatus? {
        val c = config.getJSONObject("crown")
        val area = panel.submat(c.getJSONArray("search").rect())
        val v = area.maxChannel()
        val limit = c.getDouble("darkRatio") * percentile(v.byteValues(), c.getDouble("darkPercentile"))
        val mask = Mat()
        Core.compare(v.toFloat(), Scalar(limit), mask, Core.CMP_LT)

        var hit = TemplateHit(-1.0, 0, 0)
        var size = crownOutline.size()
        for (scale in c.getJSONArray("scales").doubles()) {
            val template = Mat()
            Imgproc.resize(crownOutline, template, Size(), scale, scale)
            val found = bestMatch(mask, template)
            if (found.score > hit.score) {
                hit = found
                size = template.size()
            }
        }

        if (hit.score < c.getDouble("found")) {
            // "No crown" alone could be a photo taken mid-animation, so the gauge has to agree.
            val percent = gauge.percent ?: return null
            val dark = Core.countNonZero(mask).toDouble() / mask.total()
            if (hit.score >= c.getDouble("absent") || dark > c.getDouble("absentMaxDark")) return null
            val g = config.getJSONObject("gauge")
            val short = percent < g.getInt("failBelow") || (percent < g.getInt("failBelowNoYellow") && !gauge.yellow)
            return if (short) PassStatus.FAIL else null
        }

        val patch = Mat()
        Imgproc.resize(area.submat(Rect(hit.x, hit.y, size.width.toInt(), size.height.toInt())), patch, crownOutline.size())
        val channels = patch.channels3().map { it.byteValues() }
        val width = crownOutline.cols()
        val n = c.getInt("columns")
        val chroma = (1 until n - 1).mapNotNull { k ->
            val columns = k * width / n until (k + 1) * width / n
            val pixels = crownFill.filter { it % width in columns }
            if (pixels.isEmpty()) return@mapNotNull null
            val balanced = DoubleArray(3) { ch ->
                percentile(IntArray(pixels.size) { channels[ch][pixels[it]] }, 50.0) / white[ch]
            }
            val sum = balanced.sum() + 1e-6
            DoubleArray(3) { balanced[it] / sum }
        }
        if (chroma.isEmpty()) return null
        val (blue, green, red) = List(3) { ch -> chroma.sumOf { it[ch] } / chroma.size }
        val mean = listOf(blue, green, red)
        val spread = sqrt((0..2).sumOf { ch -> chroma.sumOf { (it[ch] - mean[ch]) * (it[ch] - mean[ch]) } / chroma.size })
        return when {
            spread >= c.getDouble("rainbowSpread") -> PassStatus.DONDER_FULL_COMBO
            spread > c.getDouble("flatSpread") -> null
            red - blue >= c.getDouble("goldMinRedBlue") && green - blue >= c.getDouble("goldMinGreenBlue") -> PassStatus.FULL_COMBO
            red - blue <= c.getDouble("silverMaxRedBlue") -> PassStatus.PASS
            else -> null
        }
    }

    private fun readDifficulty(panel: Mat, white: DoubleArray): DifficultyLevel? {
        val c = config.getJSONObject("difficulty")
        val text = panel.submat(c.getJSONArray("search").rect()).minChannel()
        val scales = c.getJSONArray("scales").doubles()
        val scored = labels.map { (level, label) ->
            level to scales.maxOf { scale ->
                val template = Mat()
                Imgproc.resize(label, template, Size(), scale, scale)
                bestMatch(text, template).score
            }
        }.sortedByDescending { it.second }
        val (level, score) = scored[0]
        if (score < c.getDouble("minScore") || score - scored[1].second < c.getDouble("minMargin")) return null
        if (level != DifficultyLevel.EXTREME) return level

        // Oni and Ura Oni share a label; only the tab's colour differs.
        val colour = panel.submat(c.getJSONArray("colour").rect()).channelPercentiles(50.0)
        val red = colour[2] / white[2]
        val share = red / (red + colour[0] / white[0] + 1e-6)
        return when {
            share >= c.getDouble("oniMinRed") -> DifficultyLevel.EXTREME
            share <= c.getDouble("uraMaxRed") -> DifficultyLevel.EXTRA_EXTREME
            else -> null
        }
    }

    private fun readGauge(photo: Mat, homography: Mat, white: DoubleArray): Gauge {
        val c = config.getJSONObject("gauge")
        val (x, y) = c.getJSONArray("origin").ints()
        val (w, h) = c.getJSONArray("size").ints()
        val slope = c.getDouble("slope")
        val shift = Mat(3, 3, CvType.CV_64F)
        shift.put(0, 0, 1.0, 0.0, -x.toDouble(), -slope, 1.0, -y + slope * x, 0.0, 0.0, 1.0)
        val transform = Mat()
        Core.gemm(shift, homography, 1.0, Mat(), 0.0, transform)
        val warped = Mat()
        Imgproc.warpPerspective(photo, warped, transform, Size(w.toDouble(), h.toDouble()))
        val (top, bottom) = c.getJSONArray("rows").ints()
        val (start, end) = c.getJSONArray("span").ints()
        val n = c.getInt("segments")

        var cool = 0
        var yellow = false
        val lit = BooleanArray(n)
        val unlit = BooleanArray(n)
        for (i in 0 until n) {
            val a = start + i * (end - start) / n
            val b = start + (i + 1) * (end - start) / n
            val colour = warped.submat(top, bottom, a, b).channelPercentiles(50.0)
            val blue = colour[0] / white[0]
            val green = colour[1] / white[1]
            val red = colour[2] / white[2]
            val brightest = maxOf(blue, green, red)
            lit[i] = brightest >= c.getDouble("lit")
            unlit[i] = brightest < c.getDouble("unlit")
            if (!unlit[i] && (blue > c.getDouble("coolBlue") * red || green > c.getDouble("coolGreen") * red)) cool++
            if (lit[i] && green > c.getDouble("yellow") * red) yellow = true
        }
        if (cool >= c.getDouble("fullCool") * n) return Gauge(100, true) // only a full gauge turns rainbow
        if (cool > c.getDouble("partialMaxCool") * n) return Gauge(null, yellow)
        val count = (0 until n).firstOrNull { !lit[it] } ?: n
        if (count == n || (count + 1 until n).any { !unlit[it] }) return Gauge(null, yellow)
        return Gauge(count * 100 / n, yellow)
    }

    private fun readRank(panel: Mat, white: DoubleArray): ScoreRank? {
        val c = config.getJSONObject("rank")
        val balanced = Mat()
        Core.multiply(panel.submat(c.getJSONArray("search").rect()),
            Scalar(255 / white[0], 255 / white[1], 255 / white[2], 1.0), balanced)
        val down = c.getDouble("downscale")
        val area = Mat()
        Imgproc.resize(balanced, area, Size(), down, down, Imgproc.INTER_AREA)
        val scales = c.getJSONArray("scales").doubles()
        val scored = ranks.map { (rank, badge) ->
            rank to scales.maxOf { scale ->
                val template = Mat()
                Imgproc.resize(badge, template, Size(), down * scale, down * scale, Imgproc.INTER_AREA)
                bestMatch(area, template).score
            }
        }.sortedByDescending { it.second }
        val (rank, score) = scored[0]
        return rank.takeIf { score >= c.getDouble("minScore") && score - scored[1].second >= c.getDouble("minMargin") }
    }

    private class Glyph(val x: Int, val right: Int, val pixels: FloatArray, val aspect: Double)

    private fun deltaGlyphs(panel: Mat): List<Glyph> {
        val c = config.getJSONObject("delta")
        val zoom = c.getDouble("zoom")
        val big = Mat()
        Imgproc.resize(panel.submat(c.getJSONArray("search").rect()), big, Size(), zoom, zoom, Imgproc.INTER_CUBIC)
        val v = big.maxChannel()
        val darkLimit = 0.5 * percentile(v.byteValues(), 95.0)
        val pill = v.submat(c.getJSONArray("pill").rect()).byteValues()
        if (pill.count { it < darkLimit } < c.getDouble("pillMinDark") * pill.size) return emptyList() // no new best

        val light = big.minChannel().submat(c.getJSONArray("inner").rect())
        val threshold = Imgproc.threshold(light.submat(c.getJSONArray("otsu").rect()).clone(), Mat(),
            0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
        val ink = Mat()
        Imgproc.threshold(light, ink, threshold, 255.0, Imgproc.THRESH_BINARY)
        val labels = Mat()
        val stats = Mat()
        val n = Imgproc.connectedComponentsWithStats(ink, labels, stats, Mat(), 4, CvType.CV_32S)

        val (minH, maxH) = c.getJSONArray("height").ints()
        val (minW, maxW) = c.getJSONArray("width").ints()
        val minX = c.getInt("minX")
        val pitch = c.getDouble("pitch")
        val glyphs = mutableListOf<Glyph>()
        val s = IntArray(5)
        for (i in 1 until n) {
            stats.get(i, 0, s)
            val (x, y, w, h) = s
            if (h !in minH..maxH || w !in minW..maxW || x <= minX || x + w >= c.getInt("maxRight")) continue
            if (y == 0 || y + h >= ink.rows() || abs(y + h / 2.0 - c.getDouble("centreY")) >= c.getDouble("centreSlack")) continue
            // The digits have a fixed pitch, so touching ones are split evenly.
            val parts = max(1, ((w + c.getDouble("gap")) / pitch + 0.5).toInt())
            for (k in 0 until parts) {
                val a = x + k * w / parts
                val part = Mat()
                Core.compare(labels.submat(y, y + h, a, x + (k + 1) * w / parts), Scalar(i.toDouble()), part, Core.CMP_EQ)
                val box = Imgproc.boundingRect(part)
                if (box.width == 0) continue
                val resized = Mat()
                Imgproc.resize(part.submat(box).toFloat(1.0 / 255), resized,
                    Size(GLYPH_W.toDouble(), GLYPH_H.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                val pixels = FloatArray(GLYPH_W * GLYPH_H)
                resized.get(0, 0, pixels)
                glyphs += Glyph(a + box.x, a + box.x + box.width, pixels, box.width.toDouble() / box.height)
            }
        }
        glyphs.sortBy { it.x }
        if (glyphs.isEmpty()) return glyphs

        // The pill is empty left of the number, so ink there means a leading digit leaked away.
        val end = glyphs[0].x - 4
        if (end > minX) {
            val (top, bottom) = c.getJSONArray("inkRows").ints()
            val strip = ink.submat(top, bottom, minX, end).byteValues()
            val width = end - minX
            val inky = (0 until width).count { col ->
                (0 until bottom - top).count { strip[it * width + col] > 0 } > c.getDouble("inkColumn") * (bottom - top)
            }
            if (inky >= c.getInt("maxInkColumns")) return emptyList()
        }
        // A hole in the middle: a digit leaked away.
        if (glyphs.zipWithNext().any { (a, b) -> b.right - a.right > c.getInt("maxStep") }) return emptyList()
        return glyphs
    }

    private fun readDelta(panel: Mat): Int? {
        val c = config.getJSONObject("delta")
        val text = StringBuilder()
        for (glyph in deltaGlyphs(panel)) {
            val scored = deltaTemplates
                .map { ncc(glyph.pixels, it.pixels) - 0.5 * abs(glyph.aspect - it.aspect) to it.digit }
                .sortedByDescending { it.first }
            if (scored[0].first < c.getDouble("minScore") || scored[0].first - scored[1].first < c.getDouble("minMargin")) return null
            text.append(scored[0].second)
        }
        if (text.length < 2 || text.last() != ARROW) return null // the arrow must close the number
        val digits = text.dropLast(1).toString()
        // Scores always end in 0, so the gain does too.
        if (!digits.all(Char::isDigit) || digits.first() == '0' || digits.last() != '0') return null
        return digits.toIntOrNull()
    }

    private fun ncc(a: FloatArray, b: FloatArray): Double {
        val ma = a.average()
        val mb = b.average()
        var num = 0.0
        var da = 0.0
        var db = 0.0
        for (i in a.indices) {
            num += (a[i] - ma) * (b[i] - mb)
            da += (a[i] - ma) * (a[i] - ma)
            db += (b[i] - mb) * (b[i] - mb)
        }
        return num / (sqrt(da * db) + 1e-6)
    }

    companion object {
        private const val GLYPH_W = 20
        private const val GLYPH_H = 30
        private const val ARROW = '^'

        /** [dir] is the profile's asset folder; [config] is the "screen" object of its profile.json. */
        fun load(assets: AssetManager, dir: String, config: JSONObject): ScreenReader {
            fun image(name: String, conversion: Int): Mat {
                val path = "$dir/screen/$name.png"
                val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) } ?: error("Couldn't decode $path")
                val rgba = Mat()
                Utils.bitmapToMat(bitmap, rgba)
                val out = Mat()
                Imgproc.cvtColor(rgba, out, conversion)
                return out
            }
            fun gray(name: String) = image(name, Imgproc.COLOR_RGBA2GRAY)

            val labels = DifficultyLevel.values().filter { it != DifficultyLevel.EXTRA_EXTREME }
                .associateWith { gray("label_${it.name.lowercase()}") }
            val ranks = ScoreRank.values().associateWith { image("rank_${it.name.lowercase()}", Imgproc.COLOR_RGBA2BGR) }
            val aspects = config.getJSONObject("delta").getJSONObject("aspects")
            val delta = (('0'..'9') + ARROW).map { ch ->
                val key = if (ch == ARROW) "arrow" else ch.toString()
                val pixels = FloatArray(GLYPH_W * GLYPH_H)
                gray("delta_$key").toFloat(1.0 / 255).get(0, 0, pixels)
                DigitTemplate(ch, pixels, aspects.getDouble(key))
            }
            return ScreenReader(config, gray("crown"), labels, ranks, delta)
        }

        /** Indices of the pixels enclosed by the crown's outline, pulled in from the edge. */
        private fun fillInside(outline: Mat): IntArray {
            val inverse = Mat()
            Core.bitwise_not(outline, inverse)
            val labelled = Mat()
            Imgproc.connectedComponents(inverse, labelled, 4, CvType.CV_32S)
            val w = outline.cols()
            val h = outline.rows()
            val labels = IntArray(w * h)
            labelled.get(0, 0, labels)
            val edge = HashSet<Int>()
            for (i in labels.indices) {
                if (i % w == 0 || i % w == w - 1 || i / w == 0 || i / w == h - 1) edge += labels[i]
            }
            val ink = outline.byteValues()
            val inside = Mat(h, w, CvType.CV_8U)
            inside.put(0, 0, ByteArray(w * h) { if (ink[it] == 0 && labels[it] !in edge) 1 else 0 })
            Imgproc.erode(inside, inside, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)))
            val eroded = inside.byteValues()
            return eroded.indices.filter { eroded[it] > 0 }.toIntArray()
        }
    }
}
