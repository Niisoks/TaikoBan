package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.ScoreForm
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the photo-reading step is up to. */
sealed class PhotoStatus {
    object None : PhotoStatus()
    object Reading : PhotoStatus()
    data class Done(val result: OcrResult, val filled: Int) : PhotoStatus()
}

/** Holds the submit screen's form so it survives rotation. Scoped to the submit screen's nav entry. */
class SubmitScoreViewModel : ViewModel() {

    var form by mutableStateOf(ScoreForm())
        private set

    /** Text in the song search box. */
    var query by mutableStateOf("")

    var photoStatus by mutableStateOf<PhotoStatus>(PhotoStatus.None)
        private set

    /** Fields last filled from a photo and not edited since; the UI highlights these for review. */
    var fromPhoto by mutableStateOf(emptySet<OcrField>())
        private set

    fun update(transform: (ScoreForm) -> ScoreForm) {
        form = transform(form)
    }

    /** Typed input for a number field. Editing a field clears its "from photo" highlight. */
    fun setNumber(field: OcrField, value: String) {
        form = form.with(field, value)
        fromPhoto = fromPhoto - field
    }

    fun selectSong(song: Song) {
        // Keep the chosen difficulty only if the new song has it.
        val keptDifficulty = form.difficulty?.takeIf { song.difficultyRating.ratingFor(it) != null }
        form = form.copy(song = song, difficulty = keptDifficulty)
        query = song.enName
    }

    fun clearSong() {
        form = form.copy(song = null, difficulty = null)
        query = ""
    }

    fun searchResults(songs: List<Song>): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return songs.filter {
            it.enName.contains(q, ignoreCase = true) || it.jpName.contains(q, ignoreCase = true)
        }.take(6)
    }

    /** Runs [read] (the OCR) off the main thread, then fills the form from its result. */
    fun readPhoto(read: () -> OcrResult) {
        photoStatus = PhotoStatus.Reading
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { read() }
            applyOcr(result)
        }
    }

    /**
     * Fills only the fields OCR is confident about. Values the player typed are kept, but unedited
     * values from a *previous* photo are cleared first so they can't pass as readings of this one.
     */
    fun applyOcr(result: OcrResult) {
        var filled = emptySet<OcrField>()
        var f = fromPhoto.fold(form) { acc, stale -> acc.with(stale, "") }
        if (result is OcrResult.Recognised) {
            for ((field, value) in result.confidentValues) {
                f = f.with(field, value.toString())
                filled = filled + field
            }
        }
        form = f
        fromPhoto = filled
        photoStatus = PhotoStatus.Done(result, filled.size)
    }
}

fun ScoreForm.with(field: OcrField, value: String): ScoreForm = when (field) {
    OcrField.POINTS -> copy(points = value)
    OcrField.GOOD -> copy(good = value)
    OcrField.OK -> copy(ok = value)
    OcrField.BAD -> copy(bad = value)
    OcrField.DRUM_ROLL -> copy(drumRoll = value)
    OcrField.COMBO -> copy(combo = value)
}

fun ScoreForm.valueOf(field: OcrField): String = when (field) {
    OcrField.POINTS -> points
    OcrField.GOOD -> good
    OcrField.OK -> ok
    OcrField.BAD -> bad
    OcrField.DRUM_ROLL -> drumRoll
    OcrField.COMBO -> combo
}
