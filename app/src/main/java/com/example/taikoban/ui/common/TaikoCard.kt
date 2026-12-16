package com.example.taikoban.ui.common


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.SongDifficultyStatus
import com.example.taikoban.ui.difficulty.DifficultyCardRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaikoCard(
    modifier: Modifier = Modifier,
    scoreBoardSong: ScoreBoardSong,
    /** Called with the difficulty that was tapped, or null for a tap anywhere else on the card. */
    onOpen: (DifficultyLevel?) -> Unit = {}
    ){
    Card(border = BorderStroke(3.dp, Color.Black.copy(alpha = 0.2f)),
        modifier = modifier,
        onClick = { onOpen(null) },
        colors = CardDefaults.cardColors(containerColor = scoreBoardSong.song.genre.getColor())
    ) {
        Card(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 18.dp),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier
                    .background(Color.White)
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TaikoText(
                    text = scoreBoardSong.song.artist,
                    fontSize = 8.sp,
                )
                Spacer(modifier = Modifier.padding(2.dp))
                TaikoText(
                    scoreBoardSong.song.enName,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    outlineSize = 15f,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(modifier = Modifier.padding(2.dp))
                TaikoText(
                    scoreBoardSong.song.fromSeries,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                )
                DifficultyCardRow(
                    Modifier.padding(8.dp),
                    difficulty = scoreBoardSong.song.difficultyRating,
                    songDifficultyStatus = getHighestScores(scoreBoardSong.scoreBoardEntries),
                    onSelect = { onOpen(it) }
                )
            }
        }

    }
}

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