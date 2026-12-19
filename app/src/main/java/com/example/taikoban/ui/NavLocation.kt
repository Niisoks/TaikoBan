package com.example.taikoban.ui

import android.net.Uri
import com.example.taikoban.objects.DifficultyLevel

/** [route] is the pattern to register. To navigate somewhere that takes arguments use the functions below. */
enum class NavLocation(val route: String) {
    SCOREBOARD("scoreBoard/{songUid}?difficulty={difficulty}"),
    SONG_LIST("songList"),
    PROFILE("profile"),
    CUSTOMISE("customiseAvatar"),
    ADMIN("admin"),
    SUBMIT_SCORE("submitScore?songUid={songUid}&difficulty={difficulty}"),
    ADD_SONG("addSong?title={title}&photo={photo}");

    companion object {
        const val SONG_UID = "songUid"
        const val DIFFICULTY = "difficulty"
        const val TITLE = "title"
        const val PHOTO = "photo"

        fun scoreBoard(songUid: String, difficulty: DifficultyLevel? = null): String =
            "scoreBoard/${Uri.encode(songUid)}" + difficulty?.let { "?$DIFFICULTY=${it.name}" }.orEmpty()

        fun submitScore(songUid: String? = null, difficulty: DifficultyLevel? = null): String {
            val args = listOfNotNull(
                songUid?.let { "$SONG_UID=${Uri.encode(it)}" },
                difficulty?.let { "$DIFFICULTY=${it.name}" },
            )
            return if (args.isEmpty()) "submitScore" else "submitScore?" + args.joinToString("&")
        }

        fun addSong(title: String? = null, photo: Uri? = null): String {
            val args = listOfNotNull(
                title?.takeIf { it.isNotBlank() }?.let { "$TITLE=${Uri.encode(it)}" },
                photo?.let { "$PHOTO=${Uri.encode(it.toString())}" },
            )
            return if (args.isEmpty()) "addSong" else "addSong?" + args.joinToString("&")
        }
    }
}
