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
        val found = when (val located = locate(bitmap)) {
            is Located.Found -> located
            is Located.Missing -> return located.result
        }
        val (photo, profile, match, warped) = found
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
            .read(photoBgr, match.homography!!, panelBgr, numbers.confidentValues, titles, gameFont)
        Log.d(TAG, "${profile.id} inliers=${match.inliers} $readings $screen")
        return numbers.copy(screen = screen, proof = ProofEncoder.encode(warped))
    }

    /** For a song that isn't in the list yet: the title bar's picture, for a text reader. Doesn't read the score. */
    fun readForNewSong(uri: Uri): NewSongPhoto = try {
        decode(uri)?.let(::readForNewSong) ?: NewSongPhoto.Failed("Couldn't open the image")
    } catch (e: Exception) {
        Log.e(TAG, "New song OCR failed", e)
        NewSongPhoto.Failed(e.message ?: e.javaClass.simpleName)
    }

    fun readForNewSong(bitmap: Bitmap): NewSongPhoto = try {
        when (val located = locate(bitmap)) {
            is Located.Missing -> when (val r = located.result) {
                is OcrResult.Failed -> NewSongPhoto.Failed(r.message)
                else -> NewSongPhoto.NotRecognised
            }
            is Located.Found -> {
                val photoBgr = Mat()
                val panelBgr = Mat()
                Imgproc.cvtColor(located.photo, photoBgr, Imgproc.COLOR_RGBA2BGR)
                Imgproc.cvtColor(located.warped, panelBgr, Imgproc.COLOR_RGBA2BGR)
                val title = located.profile.screenReader.titleImage(photoBgr, located.match.homography!!, panelBgr)
                NewSongPhoto.Recognised(located.profile.name, title?.toBitmapFromGray())
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "New song OCR failed", e)
        NewSongPhoto.Failed(e.message ?: e.javaClass.simpleName)
    }

    private sealed class Located {
        data class Found(val photo: Mat, val profile: GameProfile, val match: ScreenLocator.Match, val warped: Mat) : Located()
        data class Missing(val result: OcrResult) : Located()
    }

    /** Finds the best matching game's results panel in [bitmap] and straightens it. */
    private fun locate(bitmap: Bitmap): Located {
        val all = profiles
        if (all.isEmpty()) return Located.Missing(OcrResult.Failed("No OCR profiles installed"))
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
        val (profile, match) = best ?: return Located.Missing(OcrResult.NotRecognised(bestInliers))
        return Located.Found(photo, profile, match, locator.warp(photo, profile, match.homography!!))
    }

    private fun Mat.toBitmapFromGray(): Bitmap {
        val rgba = Mat()
        Imgproc.cvtColor(this, rgba, Imgproc.COLOR_GRAY2RGBA)
        return Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888).also { Utils.matToBitmap(rgba, it) }
    }

    private fun downscale(rgba: Mat, longEdge: Int): Mat {
        val scale = longEdge.toDouble() / max(rgba.cols(), rgba.rows())
        if (scale >= 1) return rgba
        val out = Mat()
        Imgproc.resize(rgba, out, Size(), scale, scale, Imgproc.INTER_AREA)
        return out
    }

    /** Decodes with EXIF rotation applied and a coarse power-of-two downsample for big photos. */
    fun decode(uri: Uri): Bitmap? {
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
