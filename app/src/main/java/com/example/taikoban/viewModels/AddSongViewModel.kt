package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.SongForm
import com.example.taikoban.ocr.SongField
import com.example.taikoban.ocr.SongPhotoOutcome
import com.example.taikoban.ocr.SongPhotoValues
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed class SongPhotoStatus {
    object None : SongPhotoStatus()
    object Reading : SongPhotoStatus()
    /** [filled] is how many parts of the form the photo filled. */
    data class Done(val outcome: SongPhotoOutcome, val filled: Int) : SongPhotoStatus()
}

/**
 * State for the add song screen. A photo of a song select screen can fill most of the form; a results
 * screen only the Japanese title. Whatever a photo filled stays highlighted until it's edited.
 */
class AddSongViewModel : ViewModel() {

    var form by mutableStateOf(SongForm())
        private set

    var photoStatus by mutableStateOf<SongPhotoStatus>(SongPhotoStatus.None)
        private set

    /** Text fields filled from the photo and not edited since; the UI asks for a check. */
    var fromPhoto by mutableStateOf(emptySet<SongField>())
        private set

    var genreFromPhoto by mutableStateOf(false)
        private set

    var starsFromPhoto by mutableStateOf(emptySet<DifficultyLevel>())
        private set

    private var prefilled = false
    /** The English title is still just what was searched for, so a photo may replace it. */
    private var enNameFromSearch = false
    private var readJob: Job? = null

    /** Starts with [title] (what was searched for) as the English title. Only the first call counts. */
    fun prefill(title: String?) {
        if (prefilled) return
        prefilled = true
        if (!title.isNullOrBlank()) {
            form = form.copy(enName = title.trim())
            enNameFromSearch = true
        }
    }

    fun setEnName(value: String) = setText(SongField.EN_NAME, value)

    fun setJpName(value: String) = setText(SongField.JP_NAME, value)

    fun setArtist(value: String) = setText(SongField.ARTIST, value)

    fun setSeries(value: String) = setText(SongField.SERIES, value)

    private fun setText(field: SongField, value: String) {
        form = form.with(field, value)
        fromPhoto = fromPhoto - field
        if (field == SongField.EN_NAME) enNameFromSearch = false
    }

    fun selectGenre(genre: Genre) {
        form = form.copy(genre = genre)
        genreFromPhoto = false
    }

    fun setStars(level: DifficultyLevel, value: String) {
        form = form.withStars(level, value.filter(Char::isDigit).take(2))
        starsFromPhoto = starsFromPhoto - level
    }

    /** Runs [read] (the OCR) and fills the form from it. Only the newest photo may fill the form. */
    fun readPhoto(read: suspend () -> Pair<SongPhotoOutcome, SongPhotoValues>) {
        photoStatus = SongPhotoStatus.Reading
        readJob?.cancel()
        readJob = viewModelScope.launch {
            val (outcome, values) = read()
            applyPhoto(outcome, values)
        }
    }

    /**
     * Fills what the photo read, unless the player already typed it. Values left over from an earlier
     * photo are cleared first, so they can't pass as readings of this one.
     */
    fun applyPhoto(outcome: SongPhotoOutcome, values: SongPhotoValues) {
        var f = fromPhoto.fold(form) { acc, stale -> acc.with(stale, "") }
        if (genreFromPhoto) f = f.copy(genre = null)
        f = starsFromPhoto.fold(f) { acc, stale -> acc.withStars(stale, "") }

        val text = values.text.filterKeys { f.valueOf(it).isBlank() || (it == SongField.EN_NAME && enNameFromSearch) }
        if (SongField.EN_NAME in text) enNameFromSearch = false
        f = text.entries.fold(f) { acc, (field, value) -> acc.with(field, value) }
        val genre = values.genre?.takeIf { f.genre == null }
        if (genre != null) f = f.copy(genre = genre)
        val stars = values.stars.filterKeys { f.starsFor(it).isBlank() }
        f = stars.entries.fold(f) { acc, (level, n) -> acc.withStars(level, n.toString()) }

        form = f
        fromPhoto = text.keys
        genreFromPhoto = genre != null
        starsFromPhoto = stars.keys
        photoStatus = SongPhotoStatus.Done(outcome, text.size + (if (genre != null) 1 else 0) + stars.size)
    }
}

internal fun SongForm.with(field: SongField, value: String): SongForm = when (field) {
    SongField.EN_NAME -> copy(enName = value)
    SongField.JP_NAME -> copy(jpName = value)
    SongField.ARTIST -> copy(artist = value)
    SongField.SERIES -> copy(series = value)
}

internal fun SongForm.valueOf(field: SongField): String = when (field) {
    SongField.EN_NAME -> enName
    SongField.JP_NAME -> jpName
    SongField.ARTIST -> artist
    SongField.SERIES -> series
}
