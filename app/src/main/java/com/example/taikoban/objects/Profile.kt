package com.example.taikoban.objects

const val MAX_NAME_LENGTH = 16

/** What the player has chosen about themselves. A blank [name] shows as "You". */
data class Profile(
    val name: String = "",
    val avatar: ProfileAvatar = ProfileAvatar.DRUM,
    /** Kept while they go by the drum, so it's still dressed up if they switch back. */
    val mochi: MochiLook = MochiLook(),
    /** Ids of the games they own (see [Game]). Only on this device. The song list can be limited to these. */
    val ownedGames: Set<String> = emptySet(),
) {
    /** The mochi to show for them, or null for the drum. */
    val shownMochi: MochiLook? get() = if (avatar == ProfileAvatar.MOCHI) mochi else null
}

/** A play, with the song it was on. */
data class SongPlay(val song: Song, val entry: ScoreBoardEntry)

/** Where a player's best score sits on one chart's leaderboard. */
data class Placement(val song: Song, val standing: Standing, val players: Int)

data class GenreProgress(val played: Int, val songs: Int)

/**
 * Everything the profile page shows about a player's scores. A chart is one difficulty of one song,
 * and only the best crown, rank and score on each chart count.
 */
data class ProfileStats(
    val songsPlayed: Int,
    val totalSongs: Int,
    val plays: Int,
    val firstPlaces: Int,
    val totalScore: Long,
    val averageAccuracy: Double?,
    val mainController: PeripheralType?,
    val favouriteGenre: Genre?,
    /** Charts by best crown, per difficulty. */
    val crowns: Map<DifficultyLevel, Map<PassStatus, Int>>,
    /** Charts by best score rank. */
    val ranks: Map<ScoreRank, Int>,
    val genres: Map<Genre, GenreProgress>,
    val bestPlacements: List<Placement>,
    val recentPlays: List<SongPlay>,
)

private const val LISTED = 5

fun List<ScoreBoardSong>.profileStats(user: User): ProfileStats {
    val plays = flatMap { board ->
        board.scoreBoardEntries.filter { it.user.uid == user.uid }.map { SongPlay(board.song, it) }
    }
    val charts = plays.groupBy { it.song.uid to it.entry.score.difficultyLevel }
    val playedSongs = plays.map { it.song.uid }.toSet()

    val placements = flatMap { board ->
        board.scoreBoardEntries.filter { it.user.uid == user.uid }
            .map { it.score.difficultyLevel }
            .distinct()
            .mapNotNull { level ->
                val ranking = board.scoreBoardEntries.leaderboard(level)
                ranking.standingOf(user)?.let { Placement(board.song, it, ranking.players) }
            }
    }

    val crowns = charts.entries
        .groupBy({ it.key.second }, { chart -> chart.value.minOf { it.entry.score.passStatus } }) // best is declared first
        .mapValues { (_, best) -> best.groupingBy { it }.eachCount() }
    val ranks = charts.values
        .mapNotNull { chart -> chart.mapNotNull { it.entry.score.scoreRank }.maxByOrNull { it.ordinal } }
        .groupingBy { it }
        .eachCount()
    val accuracies = placements.mapNotNull { it.standing.score.accuracy }

    return ProfileStats(
        songsPlayed = playedSongs.size,
        totalSongs = size,
        plays = plays.size,
        firstPlaces = placements.count { it.standing.position == 1 },
        totalScore = placements.sumOf { it.standing.score.points.toLong() },
        averageAccuracy = if (accuracies.isEmpty()) null else accuracies.average(),
        mainController = plays.map { it.entry.type }
            .filter { it != PeripheralType.UNKNOWN }
            .groupingBy { it }.eachCount()
            .maxByOrNull { it.value }?.key,
        favouriteGenre = plays.groupingBy { it.song.genre }.eachCount().maxByOrNull { it.value }?.key,
        crowns = crowns,
        ranks = ranks,
        genres = Genre.values().associateWith { genre ->
            val songs = filter { it.song.genre == genre }
            GenreProgress(played = songs.count { it.song.uid in playedSongs }, songs = songs.size)
        },
        bestPlacements = placements
            .sortedWith(compareBy<Placement> { it.standing.position }.thenByDescending { it.standing.score.points })
            .take(LISTED),
        recentPlays = plays.sortedByDescending { it.entry.submittedAt ?: 0L }.take(LISTED),
    )
}
