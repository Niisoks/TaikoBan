package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.taikoban.objects.ScoreForm
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.ratingFor

/** Holds the submit screen's form so it survives rotation. Scoped to the submit screen's nav entry. */
class SubmitScoreViewModel : ViewModel() {

    var form by mutableStateOf(ScoreForm())
        private set

    /** Text in the song search box. */
    var query by mutableStateOf("")

    fun update(transform: (ScoreForm) -> ScoreForm) {
        form = transform(form)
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
}
