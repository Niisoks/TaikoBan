package com.example.taikoban.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreForm
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ProofPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The non-number inputs a photo can fill in. */
enum class PhotoDetail { SONG, DIFFICULTY, CROWN, GAUGE }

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

    /** Same as [fromPhoto], for everything that isn't one of the six numbers. */
    var detailsFromPhoto by mutableStateOf(emptySet<PhotoDetail>())
        private set

    /** The proof picture made from the latest photo that was recognised. Only sent if [sendProof] is on. */
    var proof by mutableStateOf<ProofPhoto?>(null)
        private set

    /** Whether the proof picture goes with the score. On for each new photo (the panel says what's sent); the player can turn it off. */
    var sendProof by mutableStateOf(true)
        private set

    fun chooseSendProof(send: Boolean) {
        sendProof = send
    }

    /** What to attach to the score: the proof picture if there is one and the player chose to send it. */
    val proofToSend: ProofPhoto? get() = proof.takeIf { sendProof }

    private var readJob: Job? = null

    private var prefilled = false

    /** Starts the form on [song], from its leaderboard. Only the first call counts, so it can't undo edits. */
    fun prefill(song: Song, difficulty: DifficultyLevel?) {
        if (prefilled) return
        prefilled = true
        selectSong(song)
        if (difficulty != null && song.difficultyRating.ratingFor(difficulty) != null) selectDifficulty(difficulty)
    }

    fun update(transform: (ScoreForm) -> ScoreForm) {
        form = transform(form)
    }

    /** Typed input for a number field. Editing a field clears its "from photo" highlight. */
    fun setNumber(field: OcrField, value: String) {
        val edited = form.with(field, value)
        // The rank and new-best gain describe the score in the photo, so they go when it's changed.
        form = if (field == OcrField.POINTS) edited.copy(scoreRank = null, bestScoreIncrease = null) else edited
        fromPhoto = fromPhoto - field
    }

    fun setGauge(value: String) {
        if (value.isNotEmpty() && value.toIntOrNull()?.let { it in 0..100 } != true) return
        form = form.copy(gauge = value)
        detailsFromPhoto = detailsFromPhoto - PhotoDetail.GAUGE
    }

    fun selectCrown(status: PassStatus) {
        form = form.copy(passStatus = status)
        detailsFromPhoto = detailsFromPhoto - PhotoDetail.CROWN
    }

    fun selectDifficulty(level: DifficultyLevel) {
        form = form.copy(difficulty = level)
        detailsFromPhoto = detailsFromPhoto - PhotoDetail.DIFFICULTY
    }

    fun selectSong(song: Song) {
        // Keep the chosen difficulty only if the new song has it.
        val keptDifficulty = form.difficulty?.takeIf { song.difficultyRating.ratingFor(it) != null }
        detailsFromPhoto = detailsFromPhoto - PhotoDetail.SONG
        if (keptDifficulty == null) detailsFromPhoto = detailsFromPhoto - PhotoDetail.DIFFICULTY
        form = form.copy(song = song, difficulty = keptDifficulty)
        query = song.enName
    }

    fun clearSong() {
        // Correcting the song shouldn't lose a difficulty that was read off the photo.
        val keptDifficulty = form.difficulty?.takeIf { PhotoDetail.DIFFICULTY in detailsFromPhoto }
        form = form.copy(song = null, difficulty = keptDifficulty)
        detailsFromPhoto = detailsFromPhoto - PhotoDetail.SONG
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
    fun readPhoto(songs: List<Song>, read: () -> OcrResult) {
        photoStatus = PhotoStatus.Reading
        readJob?.cancel() // only the newest photo may fill the form
        readJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { read() }
            applyOcr(result, songs)
        }
    }

    /**
     * Fills only the fields OCR is confident about. Values the player typed are kept, but unedited
     * values from a *previous* photo are cleared first so they can't pass as readings of this one.
     */
    fun applyOcr(result: OcrResult, songs: List<Song> = emptyList()) {
        var filled = emptySet<OcrField>()
        var details = emptySet<PhotoDetail>()
        var f = fromPhoto.fold(form) { acc, stale -> acc.with(stale, "") }
        f = f.copy(scoreRank = null, bestScoreIncrease = null)
        if (PhotoDetail.SONG in detailsFromPhoto) {
            f = f.copy(song = null)
            query = ""
        }
        if (PhotoDetail.DIFFICULTY in detailsFromPhoto) f = f.copy(difficulty = null)
        if (PhotoDetail.CROWN in detailsFromPhoto) f = f.copy(passStatus = null)
        if (PhotoDetail.GAUGE in detailsFromPhoto) f = f.copy(gauge = "")

        if (result is OcrResult.Recognised) {
            for ((field, value) in result.confidentValues) {
                f = f.with(field, value.toString())
                filled = filled + field
            }
            val screen = result.screen
            // Two songs can share a title; then it's the player's pick.
            songs.singleOrNull { it.jpName == screen.title }?.let { song ->
                f = f.copy(song = song, difficulty = f.difficulty?.takeIf { song.difficultyRating.ratingFor(it) != null })
                query = song.enName
                details = details + PhotoDetail.SONG
            }
            screen.difficulty?.let { level ->
                val song = f.song
                if (song == null || song.difficultyRating.ratingFor(level) != null) {
                    f = f.copy(difficulty = level)
                    details = details + PhotoDetail.DIFFICULTY
                }
            }
            screen.crown?.let {
                f = f.copy(passStatus = it)
                details = details + PhotoDetail.CROWN
            }
            screen.gauge?.let {
                f = f.copy(gauge = it.toString())
                details = details + PhotoDetail.GAUGE
            }
            f = f.copy(scoreRank = screen.rank, bestScoreIncrease = screen.bestDelta)
        }
        form = f
        // A different photo is a different proof, so the choice starts again.
        proof = (result as? OcrResult.Recognised)?.proof
        sendProof = proof != null
        fromPhoto = filled
        detailsFromPhoto = details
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
