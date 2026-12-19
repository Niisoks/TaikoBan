package com.example.taikoban.ocr

import android.graphics.Bitmap
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreRank

/** Numbers the OCR can read off a results screen. [key] matches the field names in profile.json. */
enum class OcrField(val key: String) {
    POINTS("points"),
    GOOD("good"),
    OK("ok"),
    BAD("bad"),
    DRUM_ROLL("drumRoll"),
    COMBO("combo");

    companion object {
        fun fromKey(key: String): OcrField? = values().firstOrNull { it.key == key }
    }
}

/**
 * One field's reading. [confidence] is how far the weakest digit beat its runner-up; negative means
 * the digits looked damaged (a digit leaked into the background or went missing).
 * Only [confident] readings should be put into the form.
 */
data class Reading(val value: Int?, val confidence: Double, val confident: Boolean)

/** The rest of the results panel. Anything the reader wasn't sure of is null. */
data class ScreenInfo(
    val crown: PassStatus? = null,
    val difficulty: DifficultyLevel? = null,
    /** Soul gauge, 0..100. */
    val gauge: Int? = null,
    val rank: ScoreRank? = null,
    /** How much the previous best was beaten by. */
    val bestDelta: Int? = null,
    /** One of the titles that was passed to the reader. */
    val title: String? = null,
)

sealed class OcrResult {
    /** Matched [gameName]'s results screen with [inliers] feature matches. */
    data class Recognised(
        val gameId: String,
        val gameName: String,
        val inliers: Int,
        val readings: Map<OcrField, Reading>,
        val screen: ScreenInfo = ScreenInfo(),
        /** The straightened results panel, small enough to upload as proof of the score. Null if it couldn't be made small enough. */
        val proof: ProofPhoto? = null,
    ) : OcrResult() {
        val confidentValues: Map<OcrField, Int>
            get() = readings.filterValues { it.confident && it.value != null }.mapValues { it.value.value!! }
    }

    /** No profile matched well enough; [bestInliers] is the best match count seen. */
    data class NotRecognised(val bestInliers: Int) : OcrResult()

    data class Failed(val message: String) : OcrResult()
}

/** An image that proves a score: the results panel only (no background, faces or camera data), as WebP. */
class ProofPhoto(val bytes: ByteArray)

/** What a results photo gives a song that isn't in the list yet. */
sealed class NewSongPhoto {
    /** [title] is the title bar cropped around the title, for a text reader; null if none was found. */
    data class Recognised(val gameName: String, val title: Bitmap?) : NewSongPhoto()

    object NotRecognised : NewSongPhoto()

    data class Failed(val message: String) : NewSongPhoto()
}
