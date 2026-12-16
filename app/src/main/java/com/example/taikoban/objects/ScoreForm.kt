package com.example.taikoban.objects

/**
 * Everything the submit screen collects. Number fields are kept as the raw text the player typed
 * (or OCR filled in) so half-typed input survives; [toScore] parses them once the form is valid.
 */
data class ScoreForm(
    val song: Song? = null,
    val difficulty: DifficultyLevel? = null,
    val passStatus: PassStatus? = null,
    val peripheral: PeripheralType = PeripheralType.UNKNOWN,
    val points: String = "",
    val good: String = "",
    val ok: String = "",
    val bad: String = "",
    val combo: String = "",
    val drumRoll: String = "",
    /** Soul gauge percent; optional. */
    val gauge: String = "",
    // These two only ever come from a photo.
    val scoreRank: ScoreRank? = null,
    val bestScoreIncrease: Int? = null,
)

enum class FormProblem {
    NO_SONG,
    NO_DIFFICULTY,
    NO_CROWN,
    MISSING_NUMBERS,
    DONDER_FULL_COMBO_WITH_OK_OR_BAD,
    FULL_COMBO_WITH_BAD,
    COMBO_TOO_HIGH,
}

/** The star rating for [level] on this song, or null if the song doesn't have that difficulty. */
fun Difficulty.ratingFor(level: DifficultyLevel): Int? = when (level) {
    DifficultyLevel.EASY -> easy
    DifficultyLevel.MEDIUM -> medium
    DifficultyLevel.HARD -> hard
    DifficultyLevel.EXTREME -> extreme
    DifficultyLevel.EXTRA_EXTREME -> extraExtreme
}

fun ScoreForm.problems(): List<FormProblem> {
    val problems = mutableListOf<FormProblem>()
    if (song == null) problems += FormProblem.NO_SONG
    if (difficulty == null) problems += FormProblem.NO_DIFFICULTY
    if (passStatus == null) problems += FormProblem.NO_CROWN

    val numbers = listOf(points, good, ok, bad, combo, drumRoll).map { it.toIntOrNull() }
    if (numbers.any { it == null || it < 0 }) {
        problems += FormProblem.MISSING_NUMBERS
        return problems // the rules below need every number
    }
    val (_, good, ok, bad, combo) = numbers.map { it!! }

    if (passStatus == PassStatus.DONDER_FULL_COMBO && (ok > 0 || bad > 0)) {
        problems += FormProblem.DONDER_FULL_COMBO_WITH_OK_OR_BAD
    }
    if (passStatus == PassStatus.FULL_COMBO && bad > 0) {
        problems += FormProblem.FULL_COMBO_WITH_BAD
    }
    if (combo > good + ok) problems += FormProblem.COMBO_TOO_HIGH
    return problems
}

/** Builds the [Score] to submit, or null while the form still has [problems]. */
fun ScoreForm.toScore(): Score? {
    if (problems().isNotEmpty()) return null
    return Score(
        good = good.toInt(),
        ok = ok.toInt(),
        bad = bad.toInt(),
        points = points.toInt(),
        combo = combo.toInt(),
        drumRoll = drumRoll.toInt(),
        tamaashiGauge = (gauge.toIntOrNull() ?: 0).coerceIn(0, 100) / 100f,
        scoreRank = scoreRank,
        bestScoreIncrease = bestScoreIncrease,
        passStatus = passStatus!!,
        difficultyLevel = difficulty!!,
    )
}
