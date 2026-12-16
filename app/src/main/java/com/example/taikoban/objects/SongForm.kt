package com.example.taikoban.objects

/** Star levels go from 1 to this on every difficulty. */
const val MAX_STARS = 10

/**
 * Everything the add song screen collects, as typed (or read from a photo). [stars] holds the raw
 * text per difficulty; Extreme+ (ura) is the only optional one.
 */
data class SongForm(
    val enName: String = "",
    val jpName: String = "",
    val artist: String = "",
    val series: String = "",
    val genre: Genre? = null,
    val stars: Map<DifficultyLevel, String> = emptyMap(),
) {
    fun starsFor(level: DifficultyLevel): String = stars[level].orEmpty()

    fun withStars(level: DifficultyLevel, value: String): SongForm = copy(stars = stars + (level to value))
}

enum class SongProblem {
    NO_TITLE,
    NO_GENRE,
    MISSING_STARS,
    STARS_OUT_OF_RANGE,
    ALREADY_ADDED,
}

/** Difficulties every song has. Extreme+ is extra. */
val requiredLevels = listOf(DifficultyLevel.EASY, DifficultyLevel.MEDIUM, DifficultyLevel.HARD, DifficultyLevel.EXTREME)

/** What's stopping this from being added, given the [existing] songs. */
fun SongForm.problems(existing: List<Song>): List<SongProblem> {
    val problems = mutableListOf<SongProblem>()
    if (enName.isBlank()) problems += SongProblem.NO_TITLE
    if (genre == null) problems += SongProblem.NO_GENRE
    if (requiredLevels.any { starsFor(it).isBlank() }) problems += SongProblem.MISSING_STARS
    val typed = DifficultyLevel.values().mapNotNull { level -> starsFor(level).takeIf { it.isNotBlank() } }
    if (typed.any { it.toIntOrNull() !in 1..MAX_STARS }) problems += SongProblem.STARS_OUT_OF_RANGE
    if (duplicateIn(existing) != null) problems += SongProblem.ALREADY_ADDED
    return problems
}

/** A song in [existing] with the same English or Japanese title, ignoring case and spaces. */
fun SongForm.duplicateIn(existing: List<Song>): Song? {
    val en = enName.titleKey()
    val jp = jpName.titleKey()
    return existing.firstOrNull { song ->
        (en.isNotEmpty() && song.enName.titleKey() == en) || (jp.isNotEmpty() && song.jpName.titleKey() == jp)
    }
}

private fun String.titleKey(): String = filterNot { it.isWhitespace() }.lowercase()

/** The new, unverified song with id [uid], or null while there are [problems]. */
fun SongForm.toSong(uid: String, existing: List<Song>): Song? {
    if (problems(existing).isNotEmpty()) return null
    fun stars(level: DifficultyLevel) = starsFor(level).toIntOrNull()
    return Song(
        uid = uid,
        enName = enName.trim(),
        jpName = jpName.trim(),
        difficultyRating = Difficulty(
            easy = stars(DifficultyLevel.EASY)!!,
            medium = stars(DifficultyLevel.MEDIUM)!!,
            hard = stars(DifficultyLevel.HARD)!!,
            extreme = stars(DifficultyLevel.EXTREME)!!,
            extraExtreme = stars(DifficultyLevel.EXTRA_EXTREME),
        ),
        artist = artist.trim(),
        fromSeries = series.trim(),
        genre = genre!!,
        verification = Verification.UNVERIFIED,
    )
}
