package com.example.taikoban.ocr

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

sealed class OcrResult {
    /** Matched [gameName]'s results screen with [inliers] feature matches. */
    data class Recognised(
        val gameId: String,
        val gameName: String,
        val inliers: Int,
        val readings: Map<OcrField, Reading>,
    ) : OcrResult() {
        val confidentValues: Map<OcrField, Int>
            get() = readings.filterValues { it.confident && it.value != null }.mapValues { it.value.value!! }
    }

    /** No profile matched well enough; [bestInliers] is the best match count seen. */
    data class NotRecognised(val bestInliers: Int) : OcrResult()

    data class Failed(val message: String) : OcrResult()
}
