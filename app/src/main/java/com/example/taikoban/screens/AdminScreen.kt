package com.example.taikoban.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.data.AdminRepository
import com.example.taikoban.data.PendingScore
import com.example.taikoban.data.PendingSong
import com.example.taikoban.data.ReviewKind
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.ui.taiko.label
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.ui.taiko.TaikoButton
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.viewModels.AdminState
import com.example.taikoban.viewModels.AdminViewModel
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * For admins: the scores waiting on a photo and the songs players added, each approved or declined
 * through the server. The server checks the caller is an admin every time, so this screen only
 * being reachable for admins is a convenience, not the protection.
 */
@Composable
fun AdminScreen(
    navController: NavController,
    scoreBoardViewModel: LocalScoreBoardViewModel,
    admin: AdminRepository,
    adminViewModel: AdminViewModel = viewModel(),
) {
    adminViewModel.use(admin)
    val songNames = scoreBoardViewModel.songs.associate { it.uid to it.enName }
    Column(
        Modifier
            .fillMaxSize()
            .festivalGround()
    ) {
        TaikoHeader(
            title = stringResource(R.string.adminReview),
            backDescription = stringResource(R.string.back),
            onBack = { navController.popBackStack(NavLocation.ADMIN.route, inclusive = true) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (val state = adminViewModel.state) {
                AdminState.Loading -> TaikoBubble { TaikoBody(stringResource(R.string.adminLoading), textAlign = TextAlign.Center) }
                is AdminState.Failed -> {
                    TaikoBubble(Modifier.testTag("adminError")) {
                        TaikoBody(stringResource(R.string.adminFailed, state.message), color = TaikoColors.Error, textAlign = TextAlign.Center)
                    }
                    TaikoButton(stringResource(R.string.adminRefresh), onClick = adminViewModel::refresh, modifier = Modifier.fillMaxWidth())
                }
                is AdminState.Ready -> {
                    val queue = state.queue
                    adminViewModel.problem?.let {
                        TaikoBubble(Modifier.testTag("adminProblem")) {
                            TaikoBody(stringResource(R.string.adminProblem, it), color = TaikoColors.Error, textAlign = TextAlign.Center)
                        }
                    }
                    if (queue.scores.isEmpty() && queue.songs.isEmpty()) {
                        TaikoBubble(Modifier.testTag("adminEmpty")) {
                            TaikoBody(stringResource(R.string.adminNothing), textAlign = TextAlign.Center)
                        }
                    }
                    queue.scores.forEach { score ->
                        ScoreReview(
                            score = score,
                            songName = songNames[score.songUid] ?: score.songUid,
                            busy = score.id in adminViewModel.busy,
                            loadPhoto = adminViewModel::photo,
                            onReview = { approve -> adminViewModel.review(ReviewKind.SCORE, score.id, approve) },
                        )
                    }
                    queue.songs.forEach { song ->
                        SongReview(
                            song = song,
                            busy = song.id in adminViewModel.busy,
                            onReview = { approve -> adminViewModel.review(ReviewKind.SONG, song.id, approve) },
                        )
                    }
                    TaikoButton(stringResource(R.string.adminRefresh), onClick = adminViewModel::refresh, color = TaikoColors.Ka, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ScoreReview(
    score: PendingScore,
    songName: String,
    busy: Boolean,
    loadPhoto: suspend (String) -> ByteArray?,
    onReview: (approve: Boolean) -> Unit,
) {
    val level = DifficultyLevel.values().firstOrNull { it.name == score.difficulty }
    TaikoPanel(songName, TaikoColors.Teal, modifier = Modifier.testTag("review_${score.id}")) {
        ProofImage(score.photoPath, loadPhoto)
        TaikoBody(
            stringResource(R.string.adminScoreLine, score.playerName, level?.let { stringResource(it.name()) } ?: score.difficulty, score.points),
            modifier = Modifier.fillMaxWidth(),
        )
        TaikoBody(stringResource(R.string.adminCounts, score.good, score.ok, score.bad), modifier = Modifier.fillMaxWidth())
        val crown = PassStatus.values().firstOrNull { it.name == score.crown }
        TaikoBody(
            stringResource(R.string.adminCombo, score.combo, score.drumRoll, (score.gauge * 100).toInt(), crown?.let { stringResource(it.label()) } ?: score.crown),
            modifier = Modifier.fillMaxWidth(),
        )
        DecisionButtons(approveText = R.string.approve, declineText = R.string.decline, enabled = !busy, id = score.id, onReview = onReview)
    }
}

@Composable
private fun SongReview(song: PendingSong, busy: Boolean, onReview: (approve: Boolean) -> Unit) {
    TaikoPanel(song.enName, TaikoColors.Amber, modifier = Modifier.testTag("review_${song.id}")) {
        if (song.jpName.isNotBlank()) TaikoBody(song.jpName, modifier = Modifier.fillMaxWidth())
        val genre = Genre.values().firstOrNull { it.name == song.genre }
        TaikoBody(
            stringResource(R.string.adminSongLine, song.artist.ifBlank { "?" }, song.series.ifBlank { "?" }, genre?.let { stringResource(it.getName()) } ?: song.genre),
            modifier = Modifier.fillMaxWidth(),
        )
        TaikoBody(
            stringResource(R.string.adminStars, song.stars.joinToString(" / ") { it?.toString() ?: "-" }),
            modifier = Modifier.fillMaxWidth(),
        )
        DecisionButtons(approveText = R.string.approve, declineText = R.string.removeSong, enabled = !busy, id = song.id, onReview = onReview)
    }
}

@Composable
private fun DecisionButtons(approveText: Int, declineText: Int, enabled: Boolean, id: String, onReview: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TaikoButton(
            stringResource(approveText),
            onClick = { onReview(true) },
            enabled = enabled,
            color = TaikoColors.Green,
            modifier = Modifier
                .weight(1f)
                .testTag("approve_$id"),
        )
        TaikoButton(
            stringResource(declineText),
            onClick = { onReview(false) },
            enabled = enabled,
            color = TaikoColors.Ka,
            modifier = Modifier
                .weight(1f)
                .testTag("decline_$id"),
        )
    }
}

/** The proof photo, fetched with the admin's own sign-in (the bucket is private). */
@Composable
private fun ProofImage(path: String?, load: suspend (String) -> ByteArray?) {
    if (path == null) {
        TaikoBody(stringResource(R.string.adminNoPhoto), color = TaikoColors.Muted, modifier = Modifier.fillMaxWidth())
        return
    }
    val image: ImageBitmap? by produceState<ImageBitmap?>(null, path) {
        value = load(path)?.let { bytes ->
            withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
        }
    }
    val shown = image
    if (shown == null) {
        TaikoBody(stringResource(R.string.adminPhotoLoading), color = TaikoColors.Muted, modifier = Modifier.fillMaxWidth())
    } else {
        Image(
            bitmap = shown,
            contentDescription = stringResource(R.string.adminPhoto),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(shown.width.toFloat() / shown.height)
                .testTag("proofPhoto"),
        )
    }
}
