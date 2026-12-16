package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.SongForm
import com.example.taikoban.ocr.NewSongPhoto
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed class SongPhotoStatus {
    object None : SongPhotoStatus()
    object Reading : SongPhotoStatus()
    /** [title] is what was read off the title bar, if anything. */
    data class Done(val photo: NewSongPhoto, val title: String?) : SongPhotoStatus()
}

/** State for the add song screen. The photo can only fill the Japanese title; everything else is typed. */
class AddSongViewModel : ViewModel() {

    var form by mutableStateOf(SongForm())
        private set

    var photoStatus by mutableStateOf<SongPhotoStatus>(SongPhotoStatus.None)
        private set

    /** The Japanese title came from the photo and hasn't been edited since; the UI asks for a check. */
    var jpNameFromPhoto by mutableStateOf(false)
        private set

    private var prefilled = false
    private var readJob: Job? = null

    /** Starts with [title] (what was searched for) as the English title. Only the first call counts. */
    fun prefill(title: String?) {
        if (prefilled) return
        prefilled = true
        if (!title.isNullOrBlank()) form = form.copy(enName = title.trim())
    }

    fun setEnName(value: String) {
        form = form.copy(enName = value)
    }

    fun setJpName(value: String) {
        form = form.copy(jpName = value)
        jpNameFromPhoto = false
    }

    fun setArtist(value: String) {
        form = form.copy(artist = value)
    }

    fun setSeries(value: String) {
        form = form.copy(series = value)
    }

    fun selectGenre(genre: Genre) {
        form = form.copy(genre = genre)
    }

    fun setStars(level: DifficultyLevel, value: String) {
        form = form.withStars(level, value.filter(Char::isDigit).take(2))
    }

    /** Runs [read] (finding the panel, then reading the title), then fills the form from it. */
    fun readPhoto(read: suspend () -> Pair<NewSongPhoto, String?>) {
        photoStatus = SongPhotoStatus.Reading
        readJob?.cancel() // only the newest photo may fill the form
        readJob = viewModelScope.launch {
            val (photo, title) = read()
            applyPhoto(photo, title)
        }
    }

    /**
     * A title read off the photo goes in unless the player typed one. One left over from an earlier
     * photo is cleared, so it can't pass as a reading of this one.
     */
    fun applyPhoto(photo: NewSongPhoto, title: String?) {
        val canFill = form.jpName.isBlank() || jpNameFromPhoto
        when {
            title != null && canFill -> {
                form = form.copy(jpName = title)
                jpNameFromPhoto = true
            }
            jpNameFromPhoto -> {
                form = form.copy(jpName = "")
                jpNameFromPhoto = false
            }
        }
        photoStatus = SongPhotoStatus.Done(photo, title)
    }
}
