package com.example.taikoban.ui

import android.net.Uri
import com.example.taikoban.objects.DifficultyLevel

/** [route] is the pattern to register. To navigate somewhere that takes arguments use the functions below. */
enum class NavLocation(val route: String) {
    SCOREBOARD("scoreBoard/{songUid}?difficulty={difficulty}"),
    SONG_LIST("songList"),
    PROFILE("profile"),
    CUSTOMISE("customiseAvatar"),
    SUBMIT_SCORE("submitScore?songUid={songUid}&difficulty={difficulty}");

    companion object {
        const val SONG_UID = "songUid"
        const val DIFFICULTY = "difficulty"

        fun scoreBoard(songUid: String, difficulty: DifficultyLevel? = null): String =
            "scoreBoard/${Uri.encode(songUid)}" + difficulty?.let { "?$DIFFICULTY=${it.name}" }.orEmpty()

        fun submitScore(songUid: String? = null, difficulty: DifficultyLevel? = null): String {
            val args = listOfNotNull(
                songUid?.let { "$SONG_UID=${Uri.encode(it)}" },
                difficulty?.let { "$DIFFICULTY=${it.name}" },
            )
            return if (args.isEmpty()) "submitScore" else "submitScore?" + args.joinToString("&")
        }
    }
}
