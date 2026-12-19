package com.example.taikoban.data

import android.content.res.AssetManager
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.Game
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Song
import org.json.JSONObject

/** Every song and game in `assets/catalogue/songs.json`. */
class Catalogue(val games: List<Game>, val songs: List<Song>) {
    private val byId = songs.associateBy { it.uid }

    /** The catalogue's copy of a song, by id: the games of songs the app also lists by hand come from here. */
    fun find(id: String): Song? = byId[id]

    companion object {
        const val ASSET = "catalogue/songs.json"

        /** Reads the catalogue. About 2,800 songs, so call it off the main thread. A bad entry is skipped, not fatal. */
        fun load(assets: AssetManager): Catalogue {
            val json = JSONObject(assets.open(ASSET).bufferedReader().use { it.readText() })
            return parse(json)
        }

        internal fun parse(json: JSONObject): Catalogue {
            val games = json.getJSONArray("games").let { arr ->
                (0 until arr.length()).map { arr.getJSONObject(it).let { g -> Game(g.getString("id"), g.getString("name")) } }
            }
            val songs = json.getJSONArray("songs").let { arr ->
                (0 until arr.length()).mapNotNull { i -> runCatching { song(arr.getJSONObject(i)) }.getOrNull() }
            }
            return Catalogue(games, songs)
        }

        private fun song(o: JSONObject): Song {
            val stars = o.getJSONArray("stars")
            fun star(i: Int) = if (i < stars.length() && !stars.isNull(i)) stars.getInt(i) else null
            val en = o.getString("en").ifBlank { o.getString("jp") }
            val gamesJson = o.getJSONArray("games")
            return Song(
                uid = o.getString("id"),
                enName = en,
                jpName = o.getString("jp"),
                difficultyRating = Difficulty(star(0) ?: 1, star(1) ?: 1, star(2) ?: 1, star(3) ?: 1, star(4)),
                artist = o.getString("artist"),
                fromSeries = o.getString("series"),
                genre = Genre.valueOf(o.getString("genre")),
                game = o.getString("game"),
                games = (0 until gamesJson.length()).map { gamesJson.getString(it) },
            )
        }
    }
}
