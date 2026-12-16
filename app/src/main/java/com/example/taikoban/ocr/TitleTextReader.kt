package com.example.taikoban.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Reads a song title off the title bar picture from [ScoreImageReader.readForNewSong]. Uses ML Kit's
 * bundled Japanese model, so it runs on the device and works offline (ML Kit does send Google usage
 * metrics, which the privacy policy has to mention).
 */
class TitleTextReader {
    private val recognizer by lazy { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }

    /** The title, or null if nothing readable was found. */
    suspend fun read(title: Bitmap): String? = suspendCancellableCoroutine { done ->
        recognizer.process(InputImage.fromBitmap(upscaled(title), 0))
            .addOnSuccessListener { done.resume(cleanTitle(it.text)) }
            .addOnFailureListener { done.resume(null) }
    }

    /** ML Kit wants characters at least ~16px tall, and the title bar can be smaller than that. */
    private fun upscaled(bitmap: Bitmap): Bitmap {
        if (bitmap.height >= MIN_HEIGHT) return bitmap
        val scale = MIN_HEIGHT.toFloat() / bitmap.height
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), MIN_HEIGHT, true)
    }

    private companion object {
        const val MIN_HEIGHT = 96
    }
}

/** Joins what was read into one line, or null if it's empty. */
internal fun cleanTitle(text: String): String? =
    text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ").takeIf { it.isNotEmpty() }
