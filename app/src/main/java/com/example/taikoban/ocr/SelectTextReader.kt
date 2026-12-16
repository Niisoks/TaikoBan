package com.example.taikoban.ocr

import android.graphics.Bitmap
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.MAX_STARS
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Everything read off a song select screen, ready for the add song form. Blank/null = not read. */
data class SongSelectReading(
    val gameName: String,
    val enName: String?,
    val jpName: String?,
    val artist: String?,
    val series: String?,
    val stars: Map<DifficultyLevel, Int>,
    val genre: Genre?,
)

/** Reads the text on a [SelectScreen] with ML Kit (on device, offline) and combines it with the dots. */
class SelectTextReader {
    private val recognizer by lazy { TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()) }

    suspend fun read(screen: SelectScreen): SongSelectReading {
        // Titles are white letters with a thick outline, which reads far better turned into ink
        // (15/26 exact on the samples, against 5/26 as is). The plain picture is the fallback.
        val title = text(screen.titleInkImage) ?: text(screen.titleImage)
        val small = text(screen.jpTitleImage)
        val subtitle = text(screen.subtitleImage)
        val numbers = screen.numberImages.mapValues { (_, image) -> parseStarNumber(text(image)) }
        val (en, jp) = splitTitles(title, small)
        val (artist, series) = splitSubtitle(subtitle)
        return SongSelectReading(
            gameName = screen.gameName,
            enName = en,
            jpName = jp,
            artist = artist,
            series = series,
            stars = combineStars(screen.dotStars, numbers),
            genre = screen.genre,
        )
    }

    private suspend fun text(image: Bitmap): String? = suspendCancellableCoroutine { done ->
        recognizer.process(InputImage.fromBitmap(image, 0))
            .addOnSuccessListener { done.resume(cleanTitle(it.text)) }
            .addOnFailureListener { done.resume(null) }
    }
}

/** The star level in what was read off a "★ 7" label, or null if it isn't a plausible one. */
internal fun parseStarNumber(text: String?): Int? =
    text?.let { Regex("\\d{1,2}").find(it)?.value?.toIntOrNull() }?.takeIf { it in 1..MAX_STARS }

/**
 * Sharp dots are counted exactly, so they win. Blurry ones (far-off photos) lose to the number on the
 * card when it was read, which survives blur better. Digit reading alone misreads 6 as 9 on clean shots.
 */
internal fun combineStars(dots: Map<DifficultyLevel, DotCount>, numbers: Map<DifficultyLevel, Int?>): Map<DifficultyLevel, Int> =
    dots.mapValues { (level, counted) -> if (counted.sharp) counted.stars else numbers[level] ?: counted.stars }

internal fun hasJapanese(text: String): Boolean =
    text.any { Character.UnicodeScript.of(it.code) in JAPANESE_SCRIPTS }

private val JAPANESE_SCRIPTS = setOf(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HAN)

/**
 * English and Japanese titles from the main title line and the small line above it. English
 * cabinets print the Japanese title small above; Japanese ones only have the main line, in Japanese.
 */
internal fun splitTitles(title: String?, small: String?): Pair<String?, String?> {
    val main = title?.trim()?.takeIf { it.isNotEmpty() }
    val above = small?.trim()?.takeIf { it.isNotEmpty() && hasJapanese(it) }
    return when {
        main == null -> null to above
        hasJapanese(main) && above == null -> null to main
        else -> main to above
    }
}

/**
 * Artist or series from the line under the title: `From " Klonoa "` and `「…」より` name the series it's
 * from, anything else is the artist.
 */
internal fun splitSubtitle(subtitle: String?): Pair<String?, String?> {
    val line = subtitle?.trim()?.takeIf { it.isNotEmpty() } ?: return null to null
    Regex("^From\\s+[\"“”'']?\\s*(.+?)\\s*[\"“”'']?\\s*$", RegexOption.IGNORE_CASE).find(line)?.let { return null to it.groupValues[1].trim() }
    Regex("^[「『](.+?)[」』]\\s*より$").find(line)?.let { return null to it.groupValues[1].trim() }
    return line to null
}
