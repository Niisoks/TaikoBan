package com.example.taikoban.ocr

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What a song select screen shows, before any text is read: the stars counted from each card's dot
 * row, the genre from the panel colour, and pictures of the text for [SelectTextReader].
 */
class SelectScreen(
    val gameName: String,
    val profileId: String,
    /** Difficulties that have a card on screen, with the stars counted from its lit dots. */
    val dotStars: Map<DifficultyLevel, DotCount>,
    val numberImages: Map<DifficultyLevel, Bitmap>,
    val titleImage: Bitmap,
    /** [titleImage] with outlined letters (white fill, dark outline) turned into dark letters on white. */
    val titleInkImage: Bitmap,
    val jpTitleImage: Bitmap,
    val subtitleImage: Bitmap,
    val genre: Genre?,
)

/**
 * Finds a game's song select screen in a photo (any profile under assets/ocr-select) and reads what it
 * can without text recognition. Call off the main thread.
 */
class SongSelectReader(private val context: Context) {
    private val locator by lazy { ScreenLocator() }
    private val profiles: List<SelectProfile> by lazy {
        check(OpenCVLoader.initDebug()) { "OpenCV failed to load" }
        SelectProfile.loadAll(context.assets)
    }

    /** Null if no song select screen was found. */
    fun read(bitmap: Bitmap): SelectScreen? {
        val all = profiles
        if (all.isEmpty()) return null
        val rgba = Mat()
        Utils.bitmapToMat(bitmap, rgba)
        val photo = downscale(rgba, all.maxOf { it.longEdge })
        val gray = Mat()
        Imgproc.cvtColor(photo, gray, Imgproc.COLOR_RGBA2GRAY)
        val features = locator.features(gray)
        // Versions share card art, so a photo can match more than one: the best lined-up wins.
        val candidates = all.map { it to locator.match(it, features) }.filter { it.second.homography != null }
        val first = candidates.maxByOrNull { it.second.verify } ?: return null
        // Layouts of one screen (the same family) share card art too: the one the photo really has matches more points.
        val (profile, match) = first.first.family
            ?.let { family -> candidates.filter { it.first.family == family }.maxByOrNull { it.second.inliers } }
            ?: first
        val panel = locator.warp(photo, profile, match.homography!!)
        Log.d(TAG, "${profile.id} inliers=${match.inliers} verify=${"%.2f".format(match.verify)}")

        val stars = mutableMapOf<DifficultyLevel, DotCount>()
        val numbers = mutableMapOf<DifficultyLevel, Bitmap>()
        for (slot in profile.slots) {
            if (!hasCard(panel.submat(slot.card))) continue
            stars[slot.level] = litDots(panel.submat(slot.dots))
            numbers[slot.level] = panel.submat(slot.number).toBitmap(scaleTo = 96)
        }
        return SelectScreen(
            gameName = profile.name,
            profileId = profile.id,
            dotStars = stars,
            numberImages = numbers,
            titleImage = panel.submat(profile.title).toBitmap(scaleTo = 96),
            titleInkImage = outlineToInk(panel.submat(profile.title)).toBitmap(scaleTo = 96),
            jpTitleImage = panel.submat(profile.jpTitle).toBitmap(scaleTo = 64),
            subtitleImage = panel.submat(profile.subtitle).toBitmap(scaleTo = 64),
            genre = genreOf(profile, panel),
        )
    }

    /**
     * Keeps what dark outlines enclose (the white fill of outlined letters, and holes in letters) and
     * inverts it, so text readers see dark letters on white. Same idea as TitleMatcher.titleImage.
     */
    private fun outlineToInk(rgba: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val walls = Mat()
        Imgproc.threshold(gray, walls, OUTLINE_MAX.toDouble(), 255.0, Imgproc.THRESH_BINARY_INV)
        Imgproc.dilate(walls, walls, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)))
        val open = Mat()
        Core.bitwise_not(walls, open)
        val w = open.cols()
        val h = open.rows()
        val flood = Mat.zeros(h + 2, w + 2, org.opencv.core.CvType.CV_8U)
        val px = ByteArray(1)
        fun fill(x: Int, y: Int) {
            open.get(y, x, px)
            if (px[0].toInt() and 0xFF == 255) Imgproc.floodFill(open, flood, org.opencv.core.Point(x.toDouble(), y.toDouble()), org.opencv.core.Scalar(128.0))
        }
        for (x in 0 until w) { fill(x, 0); fill(x, h - 1) }
        for (y in 0 until h) { fill(0, y); fill(w - 1, y) }
        val enclosed = Mat()
        Core.compare(open, org.opencv.core.Scalar(255.0), enclosed, Core.CMP_EQ)
        val inverted = Mat()
        Core.bitwise_not(gray, inverted)
        val ink = Mat(h, w, gray.type(), org.opencv.core.Scalar(255.0))
        inverted.copyTo(ink, enclosed)
        val out = Mat()
        Imgproc.cvtColor(ink, out, Imgproc.COLOR_GRAY2RGBA)
        return out
    }

    /** A card has a dark outline and bright art; an empty slot is plain panel colour. */
    private fun hasCard(card: Mat): Boolean {
        val gray = Mat()
        Imgproc.cvtColor(card, gray, Imgproc.COLOR_RGBA2GRAY)
        val mean = MatOfDouble()
        val std = MatOfDouble()
        Core.meanStdDev(gray, mean, std)
        return std.get(0, 0)[0] > CARD_MIN_STD
    }

    private fun genreOf(profile: SelectProfile, panel: Mat): Genre? {
        if (profile.genreColours.isEmpty()) return null
        val pixels = profile.genrePatches.flatMap { r ->
            val patch = panel.submat(r)
            val data = ByteArray(patch.rows() * patch.cols() * 4)
            patch.clone().get(0, 0, data)
            data.toList().chunked(4).map { (red, green, blue) ->
                doubleArrayOf((red.toInt() and 0xFF).toDouble(), (green.toInt() and 0xFF).toDouble(), (blue.toInt() and 0xFF).toDouble())
            }
        }
        if (pixels.isEmpty()) return null
        val median = DoubleArray(3) { c -> pixels.map { it[c] }.sorted()[pixels.size / 2] }
        val (genre, distance) = profile.genreColours.map { (genre, rgb) ->
            genre to sqrt((0..2).sumOf { (median[it] - rgb[it]) * (median[it] - rgb[it]) })
        }.minBy { it.second }
        return genre.takeIf { distance <= profile.maxGenreDistance }
    }

    private fun downscale(rgba: Mat, longEdge: Int): Mat {
        val scale = longEdge.toDouble() / max(rgba.cols(), rgba.rows())
        if (scale >= 1) return rgba
        val out = Mat()
        Imgproc.resize(rgba, out, Size(), scale, scale, Imgproc.INTER_AREA)
        return out
    }

    /** RGBA submat -> bitmap, upscaled so it's at least [scaleTo] px tall (text readers like big text). */
    private fun Mat.toBitmap(scaleTo: Int): Bitmap {
        val src = clone()
        val scaled = if (src.rows() >= scaleTo) src else Mat().also {
            val s = scaleTo.toDouble() / src.rows()
            Imgproc.resize(src, it, Size(), s, s, Imgproc.INTER_CUBIC)
        }
        return Bitmap.createBitmap(scaled.cols(), scaled.rows(), Bitmap.Config.ARGB_8888).also { Utils.matToBitmap(scaled, it) }
    }

    companion object {
        private const val TAG = "SongSelectReader"
        private const val CARD_MIN_STD = 35.0
        /** Grey level below which a pixel counts as a letter's outline. */
        private const val OUTLINE_MAX = 80

        @Volatile
        private var instance: SongSelectReader? = null

        fun get(context: Context): SongSelectReader =
            instance ?: synchronized(this) { instance ?: SongSelectReader(context.applicationContext).also { instance = it } }
    }
}

/** Lit dots counted in a row of 10. [sharp] means the row was clear enough to trust over a read number. */
data class DotCount(val stars: Int, val sharp: Boolean)

/**
 * Counts lit dots in a row of 10 (lit ones are near white and run from the left): splits the row
 * into 10 cells and cuts at the biggest drop in brightness between neighbours. Same as select_check.py.
 */
internal fun litDots(row: Mat): DotCount {
    val gray = Mat()
    Imgproc.cvtColor(row, gray, Imgproc.COLOR_RGBA2GRAY)
    val w = gray.cols()
    val cells = (0 until 10).map { i ->
        val x0 = w * i / 10
        val x1 = maxOf(x0 + 1, w * (i + 1) / 10)
        val cell = gray.submat(Rect(x0, 0, x1 - x0, gray.rows()))
        val values = ByteArray(cell.rows() * cell.cols())
        cell.clone().get(0, 0, values)
        val sorted = values.map { (it.toInt() and 0xFF).toDouble() }.sorted()
        sorted[((sorted.size - 1) * 0.9).toInt()]
    }
    // All alike: all lit, since every chart has a star. Only trustworthy if they're all bright.
    if (cells.max() - cells.min() < 25) return DotCount(10, sharp = cells.min() >= ALL_LIT_MIN)
    val cut = (0 until 9).maxBy { cells[it] - cells[it + 1] }
    return DotCount(cut + 1, sharp = cells[cut] - cells[cut + 1] >= SHARP_STEP)
}

/** Brightness drop between a lit and an unlit dot: 99-163 on captures, 52-95 on far-off phone video. */
private const val SHARP_STEP = 110.0
private const val ALL_LIT_MIN = 170.0
