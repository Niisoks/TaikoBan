package com.example.taikoban.ocr

import android.graphics.Bitmap
import android.os.Build
import org.opencv.android.Utils
import org.opencv.core.Mat
import java.io.ByteArrayOutputStream

/**
 * Makes the proof picture from a straightened results panel: just the panel, so there's no room, face
 * or camera data in it, and small (tens of KB; the server refuses over 200 KB).
 */
object ProofEncoder {
    /** Leaves room under the bucket's 200 KB limit. */
    const val MAX_BYTES = 150_000

    private val QUALITIES = listOf(70, 55, 40, 25)

    /** [panelRgba] is the warped panel. Null if even the lowest quality is too big. */
    fun encode(panelRgba: Mat): ProofPhoto? {
        val bitmap = Bitmap.createBitmap(panelRgba.cols(), panelRgba.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(panelRgba, bitmap)
        return try {
            encode(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun encode(bitmap: Bitmap): ProofPhoto? {
        for (quality in QUALITIES) {
            val out = ByteArrayOutputStream()
            if (bitmap.compress(format(), quality, out) && out.size() <= MAX_BYTES) return ProofPhoto(out.toByteArray())
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun format() = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
}
