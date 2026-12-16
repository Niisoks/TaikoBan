package com.example.taikoban.objects

import kotlin.math.floor

/** One player's line on a leaderboard. [best] is their highest scoring play of the [plays] they made. */
data class Standing(
    val position: Int,
    val best: ScoreBoardEntry,
    val bestCrown: PassStatus,
    val plays: Int,
) {
    val user: User get() = best.user
    val score: Score get() = best.score
}

/** A song's ranking for one difficulty and, optionally, one kind of controller. */
data class Leaderboard(val standings: List<Standing>) {
    val players: Int get() = standings.size
    val plays: Int get() = standings.sumOf { it.plays }
    val topScore: Int? get() = standings.firstOrNull()?.score?.points

    /** Percentage of players who have cleared it at least once, or null if nobody has played. */
    val clearRate: Int?
        get() = if (standings.isEmpty()) null
        else standings.count { it.bestCrown != PassStatus.FAIL } * 100 / standings.size

    fun crownCount(status: PassStatus): Int = standings.count { it.bestCrown == status }

    fun standingOf(user: User): Standing? = standings.firstOrNull { it.user.uid == user.uid }

    /** The closest player with a strictly higher score, or null for first place. */
    fun nextAbove(standing: Standing): Standing? = standings.lastOrNull { it.score.points > standing.score.points }
}

/**
 * Ranks each player once, by their best score. Equal scores share a position (1, 1, 3) and the
 * earlier play is listed first. A null [controller] means any.
 */
fun List<ScoreBoardEntry>.leaderboard(difficulty: DifficultyLevel, controller: PeripheralType? = null): Leaderboard {
    val highestThenEarliest = compareByDescending<ScoreBoardEntry> { it.score.points }
        .thenBy { it.submittedAt ?: Long.MAX_VALUE }
    val playsByUser = filter { it.score.difficultyLevel == difficulty && (controller == null || it.type == controller) }
        .groupBy { it.user.uid }
    val bests = playsByUser.values.map { it.sortedWith(highestThenEarliest).first() }.sortedWith(highestThenEarliest)

    return Leaderboard(
        bests.map { best ->
            val plays = playsByUser.getValue(best.user.uid)
            Standing(
                position = bests.indexOfFirst { it.score.points == best.score.points } + 1,
                best = best,
                // PassStatus is declared best-first.
                bestCrown = plays.minOf { it.score.passStatus },
                plays = plays.size,
            )
        }
    )
}

/**
 * Percentage accuracy with an Ok worth half a Good. Rounded down to a tenth, so only a perfect play
 * shows 100.0. Null when there are no notes.
 */
val Score.accuracy: Double?
    get() {
        val notes = good + ok + bad
        if (notes == 0) return null
        return floor((2.0 * good + ok) * 500 / notes) / 10
    }
