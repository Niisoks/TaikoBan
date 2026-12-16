package com.example.taikoban.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.example.taikoban.R
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.InputStream
import kotlin.math.max

/**
 * Entry point: reads a results-screen photo and returns which game it is and what's on it.
 * Call off the main thread. Profiles are loaded once, on first use.
 */
class ScoreImageReader(private val context: Context) {

    /** If set, the warped panel of each recognised photo is written here as PNG (for debugging). */
    var debugDumpFile: java.io.File? = null

    private val locator by lazy { ScreenLocator() }
    private val digits by lazy { DigitReader() }
    private val gameFont by lazy {
        checkNotNull(ResourcesCompat.getFont(context, R.font.taikonotatujinofficial)) { "Taiko font failed to load" }
    }
    private val profiles: List<GameProfile> by lazy {
        check(OpenCVLoader.initDebug()) { "OpenCV failed to load" }
        GameProfile.loadAll(context.assets)
    }

    /** [titles] are the song titles, as the game shows them, that the title bar may be matched to. */
    fun read(uri: Uri, titles: List<String> = emptyList()): OcrResult {
        return try {
            val bitmap = decode(uri) ?: return OcrResult.Failed("Couldn't open the image")
            read(bitmap, titles)
        } catch (e: Exception) {
            Log.e(TAG, "OCR failed", e)
            OcrResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun read(bitmap: Bitmap, titles: List<String> = emptyList()): OcrResult {
        val all = profiles
        if (all.isEmpty()) return OcrResult.Failed("No OCR profiles installed")
        val rgba = Mat()
        Utils.bitmapToMat(bitmap, rgba)
        val photo = downscale(rgba, all.maxOf { it.longEdge })
        val gray = Mat()
        Imgproc.cvtColor(photo, gray, Imgproc.COLOR_RGBA2GRAY)
        val features = locator.features(gray)

        var best: Pair<GameProfile, ScreenLocator.Match>? = null
        var bestInliers = 0
        for (profile in all) {
            val match = locator.match(profile, features)
            bestInliers = max(bestInliers, match.inliers)
            if (match.homography != null && match.inliers > (best?.second?.inliers ?: -1)) best = profile to match
        }
        val (profile, match) = best ?: return OcrResult.NotRecognised(bestInliers)

        val warped = locator.warp(photo, profile, match.homography!!)
        debugDumpFile?.let { f ->
            val bgr = Mat()
            Imgproc.cvtColor(warped, bgr, Imgproc.COLOR_RGBA2BGR)
            org.opencv.imgcodecs.Imgcodecs.imwrite(f.absolutePath, bgr)
        }
        val readings = profile.rois.keys.associateWith { digits.read(warped, profile, it) }
        val numbers = OcrResult.Recognised(profile.id, profile.name, match.inliers, readings)

        val photoBgr = Mat()
        val panelBgr = Mat()
        Imgproc.cvtColor(photo, photoBgr, Imgproc.COLOR_RGBA2BGR)
        Imgproc.cvtColor(warped, panelBgr, Imgproc.COLOR_RGBA2BGR)
        val screen = profile.screenReader
            .read(photoBgr, match.homography, panelBgr, numbers.confidentValues, titles, gameFont)
        Log.d(TAG, "${profile.id} inliers=${match.inliers} $readings $screen")
        return numbers.copy(screen = screen)
    }

    private fun downscale(rgba: Mat, longEdge: Int): Mat {
        val scale = longEdge.toDouble() / max(rgba.cols(), rgba.rows())
        if (scale >= 1) return rgba
        val out = Mat()
        Imgproc.resize(rgba, out, Size(), scale, scale, Imgproc.INTER_AREA)
        return out
    }

    /** Decodes with EXIF rotation applied and a coarse power-of-two downsample for big photos. */
    private fun decode(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2000) sample *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val degrees = resolver.openInputStream(uri)?.use(::exifRotation) ?: 0
        if (degrees == 0) return bitmap
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun exifRotation(stream: InputStream): Int =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    companion object {
        private const val TAG = "ScoreImageReader"

        @Volatile
        private var instance: ScoreImageReader? = null

        /** One shared reader per process, so profiles are only loaded once. */
        fun get(context: Context): ScoreImageReader =
            instance ?: synchronized(this) {
                instance ?: ScoreImageReader(context.applicationContext).also { instance = it }
            }
    }
}
