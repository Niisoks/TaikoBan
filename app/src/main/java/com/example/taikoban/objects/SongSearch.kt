package com.example.taikoban.objects

/**
 * The songs whose English or Japanese title, artist or series contains [query], ignoring case and spaces
 * ("snow hal" finds "Snow Halation", "ミク" finds the Miku songs). A blank query matches everything.
 */
fun List<ScoreBoardSong>.matching(query: String): List<ScoreBoardSong> {
    val wanted = query.squashed()
    if (wanted.isEmpty()) return this
    return filter { board ->
        val song = board.song
        listOf(song.enName, song.jpName, song.artist, song.fromSeries).any { it.squashed().contains(wanted) }
    }
}

/**
 * Only the songs from [owned] games. Nothing owned means no filter at all, and a song with no games on record
 * (one a player added, say) always stays.
 */
fun List<ScoreBoardSong>.inGames(owned: Set<String>): List<ScoreBoardSong> {
    if (owned.isEmpty()) return this
    return filter { board -> board.song.games.isEmpty() || board.song.games.any { it in owned } }
}

private fun String.squashed() = lowercase().filterNot { it.isWhitespace() }
