package com.example.taikoban.ocr

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Parts of the add song form a photo can fill. */
enum class SongField { EN_NAME, JP_NAME, ARTIST, SERIES }

/** What a photo gave the add song form. Missing = not read. */
data class SongPhotoValues(
    val text: Map<SongField, String> = emptyMap(),
    val genre: Genre? = null,
    val stars: Map<DifficultyLevel, Int> = emptyMap(),
) {
    val count: Int get() = text.size + (if (genre != null) 1 else 0) + stars.size
}

sealed class SongPhotoOutcome {
    /** A song select screen: everything on it was read. */
    data class SongSelect(val gameName: String) : SongPhotoOutcome()

    /** A results screen: only the title is on it. */
    data class Results(val gameName: String, val readTitle: Boolean) : SongPhotoOutcome()

    object NotRecognised : SongPhotoOutcome()

    data class Failed(val message: String) : SongPhotoOutcome()
}

/**
 * Reads a photo for the add song screen: a song select screen if it is one (title, artist or series,
 * genre and every star level), otherwise a results screen (the Japanese title only).
 */
class NewSongReader(private val context: Context) {
    private val selectText = SelectTextReader()
    private val titleText = TitleTextReader()

    suspend fun read(uri: Uri): Pair<SongPhotoOutcome, SongPhotoValues> = try {
        readOrThrow(uri)
    } catch (e: Exception) {
        Log.e(TAG, "Reading the photo failed", e)
        SongPhotoOutcome.Failed(e.message ?: e.javaClass.simpleName) to SongPhotoValues()
    }

    private suspend fun readOrThrow(uri: Uri): Pair<SongPhotoOutcome, SongPhotoValues> {
        val results = ScoreImageReader.get(context)
        val bitmap = withContext(Dispatchers.Default) { results.decode(uri) }
            ?: return SongPhotoOutcome.Failed("Couldn't open the image") to SongPhotoValues()

        val screen = withContext(Dispatchers.Default) { SongSelectReader.get(context).read(bitmap) }
        if (screen != null) {
            val r = selectText.read(screen)
            val text = listOfNotNull(
                r.enName?.let { SongField.EN_NAME to it },
                r.jpName?.let { SongField.JP_NAME to it },
                r.artist?.let { SongField.ARTIST to it },
                r.series?.let { SongField.SERIES to it },
            ).toMap()
            return SongPhotoOutcome.SongSelect(r.gameName) to SongPhotoValues(text, r.genre, r.stars)
        }

        return when (val photo = withContext(Dispatchers.Default) { results.readForNewSong(bitmap) }) {
            is NewSongPhoto.Recognised -> {
                val title = photo.title?.let { titleText.read(it) }
                SongPhotoOutcome.Results(photo.gameName, title != null) to
                    SongPhotoValues(text = listOfNotNull(title?.let { SongField.JP_NAME to it }).toMap())
            }
            NewSongPhoto.NotRecognised -> SongPhotoOutcome.NotRecognised to SongPhotoValues()
            is NewSongPhoto.Failed -> SongPhotoOutcome.Failed(photo.message) to SongPhotoValues()
        }
    }

    private companion object {
        const val TAG = "NewSongReader"
    }
}
