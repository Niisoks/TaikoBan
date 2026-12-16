package com.example.taikoban.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.SongDifficultyStatus
import com.example.taikoban.objects.User
import com.example.taikoban.ui.difficulty.DifficultyCardRow
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoLabel
import com.example.taikoban.ui.taiko.TaikoShapes
import com.example.taikoban.ui.taiko.TaikoUnverifiedMark
import com.example.taikoban.ui.taiko.genreSurface
import com.example.taikoban.ui.taiko.taikoInset

/** A song in the list: framed in its genre's pattern, with white in the middle. */
@Composable
fun TaikoCard(
    modifier: Modifier = Modifier,
    scoreBoardSong: ScoreBoardSong,
    /** The player whose own crowns are shown. */
    you: User,
    /** Called with the difficulty that was tapped, or null for a tap anywhere else on the card. */
    onOpen: (DifficultyLevel?) -> Unit = {}
){
    val song = scoreBoardSong.song
    val entries = scoreBoardSong.scoreBoardEntries
    val topCrowns = remember(entries) { getHighestScores(entries) }
    val yourCrowns = remember(entries, you) { getHighestScoresOf(entries, you) }
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(TaikoShapes.Panel)
                .genreSurface(song.genre)
                .border(4.dp, TaikoColors.Ink, TaikoShapes.Panel)
                .clickable(role = Role.Button, onClick = { onOpen(null) })
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .taikoInset()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TaikoBody(song.artist, fontSize = 11.sp, color = TaikoColors.Muted, textAlign = TextAlign.Center)
                TaikoLabel(song.enName, Modifier.padding(horizontal = 12.dp), fontSize = 22.sp, outline = 5.dp)
                if (song.fromSeries.isNotBlank()) {
                    TaikoBody(song.fromSeries, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                DifficultyCardRow(
                    Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    difficulty = song.difficultyRating,
                    songDifficultyStatus = topCrowns,
                    yourDifficultyStatus = yourCrowns,
                    onSelect = { onOpen(it) }
                )
            }
        }
        if (!song.verification.isVerified) {
            // Inside the frame's corner, over the white, so it doesn't cover the genre pattern's border.
            TaikoUnverifiedMark(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .testTag("songUnverified_${song.uid}"),
                size = 28.dp,
            )
        }
    }
}

/** [getHighestScores], counting only [user]'s plays. */
fun getHighestScoresOf(scoreBoardEntries: List<ScoreBoardEntry>, user: User): SongDifficultyStatus =
    getHighestScores(scoreBoardEntries.filter { it.user.uid == user.uid }.toMutableList())

// Is this what the mythical use-case is for?
fun getHighestScores(scoreBoardEntries: MutableList<ScoreBoardEntry>): SongDifficultyStatus {
    val highestScores = mutableMapOf<DifficultyLevel, PassStatus>()

    for (entry in scoreBoardEntries) {
        val difficulty = entry.score.difficultyLevel
        val passStatus = entry.score.passStatus

        // PassStatus is declared best-first (DONDER_FULL_COMBO .. FAIL), so a lower ordinal is better.
        if (highestScores[difficulty] == null || passStatus < highestScores[difficulty]!!) {
            highestScores[difficulty] = passStatus
        }
    }

    return SongDifficultyStatus(
        easy = highestScores[DifficultyLevel.EASY] ?: PassStatus.FAIL,
        medium = highestScores[DifficultyLevel.MEDIUM] ?: PassStatus.FAIL,
        hard = highestScores[DifficultyLevel.HARD] ?: PassStatus.FAIL,
        extreme = highestScores[DifficultyLevel.EXTREME] ?: PassStatus.FAIL,
        extraExtreme = highestScores[DifficultyLevel.EXTRA_EXTREME] ?: PassStatus.FAIL
    )
}