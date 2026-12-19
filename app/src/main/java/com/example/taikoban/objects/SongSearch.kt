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

private fun String.squashed() = lowercase().filterNot { it.isWhitespace() }
