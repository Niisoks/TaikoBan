package com.example.taikoban.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Leaderboard
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.Standing
import com.example.taikoban.objects.User
import com.example.taikoban.objects.accuracy
import com.example.taikoban.objects.leaderboard
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.common.getHighestScores
import com.example.taikoban.ui.common.getHighestScoresOf
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.data.ReviewAction
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.Verification
import com.example.taikoban.ui.common.SyncButton
import com.example.taikoban.ui.taiko.TaikoButton
import com.example.taikoban.ui.taiko.TaikoChip
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoCrownIcon
import com.example.taikoban.ui.taiko.TaikoFitLabel
import com.example.taikoban.ui.taiko.TaikoGauge
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoLabel
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.TaikoPodium
import com.example.taikoban.ui.taiko.TaikoPoints
import com.example.taikoban.ui.taiko.TaikoPosition
import com.example.taikoban.ui.taiko.TaikoRankBadge
import com.example.taikoban.ui.taiko.TaikoSongInfo
import com.example.taikoban.ui.taiko.TaikoDifficultyPicker
import com.example.taikoban.ui.taiko.TaikoStandingRow
import com.example.taikoban.ui.taiko.TaikoStatRow
import com.example.taikoban.ui.taiko.TaikoStatTile
import com.example.taikoban.ui.taiko.TaikoTab
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.ui.taiko.genreGround
import com.example.taikoban.ui.taiko.label
import com.example.taikoban.ui.taiko.tileColor
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Panels sit further apart than the ranking rows do. */
private val SectionGap = Modifier.padding(bottom = 10.dp)

/** One song's leaderboard. [initialDifficulty] is whichever difficulty card was tapped, if one was. */
@Composable
fun SongScoreboardScreen(
    navController: NavController,
    viewModel: LocalScoreBoardViewModel,
    songUid: String,
    initialDifficulty: DifficultyLevel? = null,
) {
    val songBoard = viewModel.scoreBoard.value.firstOrNull { it.song.uid == songUid }
    val genre = songBoard?.song?.genre
    Column(
        Modifier
            .fillMaxSize()
            .testTag("leaderboardBackground_$genre")
            .then(if (genre != null) Modifier.genreGround(genre) else Modifier.festivalGround())
    ) {
        TaikoHeader(
            title = stringResource(R.string.leaderboard),
            backDescription = stringResource(R.string.back),
            // By route rather than just popping, so a double tap can't pop the song list as well.
            onBack = { navController.popBackStack(NavLocation.SCOREBOARD.route, inclusive = true) },
            trailing = { SyncButton(viewModel) },
        )
        if (songBoard == null) {
            Box(Modifier.padding(16.dp)) {
                TaikoBubble { TaikoBody(stringResource(R.string.songNotFound), textAlign = TextAlign.Center) }
            }
        } else {
            LeaderboardContent(
                songBoard = songBoard,
                you = viewModel.localUser,
                isAdmin = viewModel.isAdmin,
                moderationProblem = viewModel.moderationProblem,
                onModerate = viewModel::moderate,
                includeUnverified = viewModel.includeUnverified,
                onIncludeUnverified = viewModel::showUnverified,
                initialDifficulty = initialDifficulty,
                onSubmit = { difficulty ->
                    navController.navigate(NavLocation.submitScore(songUid, difficulty)) { launchSingleTop = true }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LeaderboardContent(
    songBoard: ScoreBoardSong,
    you: User,
    isAdmin: Boolean,
    moderationProblem: String?,
    onModerate: (ScoreBoardEntry, ReviewAction) -> Unit,
    includeUnverified: Boolean,
    onIncludeUnverified: (Boolean) -> Unit,
    initialDifficulty: DifficultyLevel?,
    onSubmit: (DifficultyLevel) -> Unit,
    modifier: Modifier,
) {
    val song = songBoard.song
    val entries = songBoard.scoreBoardEntries
    var difficulty by rememberSaveable {
        mutableStateOf(initialDifficulty?.takeIf { song.difficultyRating.ratingFor(it) != null } ?: DifficultyLevel.EXTREME)
    }
    var controller by rememberSaveable { mutableStateOf<PeripheralType?>(null) }
    var expandedUid by rememberSaveable { mutableStateOf<String?>(null) }

    // Coming back from submitting, show the board the new score landed on.
    val yourPlays = entries.filter { it.user.uid == you.uid }
    var seenPlays by rememberSaveable { mutableStateOf(yourPlays.size) }
    LaunchedEffect(yourPlays.size) {
        if (yourPlays.size > seenPlays) {
            difficulty = yourPlays.last().score.difficultyLevel
            controller = null
        }
        seenPlays = yourPlays.size
    }

    val board = remember(entries, difficulty, controller) { entries.leaderboard(difficulty, controller) }
    // Across every controller: the filter only narrows the rankings.
    val topCrowns = remember(entries) { getHighestScores(entries) }
    val yourCrowns = remember(entries, you) { getHighestScoresOf(entries, you) }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("leaderboard"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "song") {
            TaikoPanel(stringResource(R.string.song), song.genre.getColor(), SectionGap) { TaikoSongInfo(song) }
        }
        item(key = "filters") {
            TaikoPanel(stringResource(R.string.difficulty), TaikoColors.Purple, SectionGap) {
                TaikoDifficultyPicker(
                    song = song,
                    selected = difficulty,
                    onSelect = { difficulty = it },
                    crownFor = { topCrowns[it] },
                    yourCrownFor = { yourCrowns[it] },
                )
                ControllerFilter(controller, onSelect = { controller = it })
                TaikoChip(
                    text = stringResource(R.string.includeUnverified),
                    selected = includeUnverified,
                    onClick = { onIncludeUnverified(!includeUnverified) },
                    color = TaikoColors.Teal,
                    modifier = Modifier.testTag("filter_unverified"),
                )
            }
        }
        item(key = "yours") {
            YourBestPanel(board, you, onSubmit = { onSubmit(difficulty) })
        }
        if (board.standings.isNotEmpty()) {
            item(key = "podium") {
                TaikoPanel(stringResource(R.string.topThree), TaikoColors.Amber, SectionGap) { TaikoPodium(board.standings.take(3)) }
            }
            item(key = "records") { RecordsPanel(board) }
        }
        item(key = "rankingsTitle") { TaikoTab(stringResource(R.string.rankings), TaikoColors.Teal) }
        if (board.standings.isEmpty()) {
            item(key = "empty") {
                TaikoBubble(Modifier.testTag("emptyLeaderboard")) {
                    TaikoBody(stringResource(R.string.noScores), textAlign = TextAlign.Center)
                }
            }
        } else {
            items(board.standings, key = { "player_${it.user.uid}" }) { standing ->
                val uid = standing.user.uid
                TaikoStandingRow(
                    standing = standing,
                    highlighted = uid == you.uid,
                    expanded = expandedUid == uid,
                    onClick = { expandedUid = if (expandedUid == uid) null else uid },
                    modifier = Modifier.testTag("standing_$uid"),
                ) {
                    PlayDetails(standing)
                    if (isAdmin && standing.best.id != null) {
                        AdminActions(standing.best, moderationProblem, onModerate)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControllerFilter(selected: PeripheralType?, onSelect: (PeripheralType?) -> Unit) {
    FlowRow(Modifier.fillMaxWidth()) {
        TaikoChip(
            text = stringResource(R.string.allControllers),
            selected = selected == null,
            onClick = { onSelect(null) },
            color = TaikoColors.Amber,
            modifier = Modifier.testTag("filter_ALL"),
        )
        PeripheralType.values().forEach { type ->
            TaikoChip(
                text = stringResource(type.label()),
                selected = selected == type,
                onClick = { onSelect(type) },
                color = type.tileColor(),
                modifier = Modifier.testTag("filter_$type"),
            )
        }
    }
}

@Composable
private fun YourBestPanel(board: Leaderboard, you: User, onSubmit: () -> Unit) {
    val standing = board.standingOf(you)
    TaikoPanel(stringResource(R.string.yourBest), TaikoColors.Don, SectionGap.testTag("yourBest")) {
        if (standing == null) {
            TaikoBody(
                stringResource(R.string.noScoreYet),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TaikoPosition(standing.position, size = 56.dp)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    TaikoPoints(standing, fontSize = 32.sp, outline = 5.dp, markSize = 26.dp)
                    TaikoBody(stringResource(R.string.outOfPlayers, standing.position, board.players), fontSize = 12.sp)
                }
                TaikoCrownIcon(standing.score.passStatus, 40.dp)
            }
            val above = board.nextAbove(standing)
            TaikoBody(
                if (above == null) stringResource(R.string.youAreFirst)
                else stringResource(R.string.behindPlayer, above.score.points - standing.score.points, above.user.name),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        TaikoButton(
            text = stringResource(R.string.submitScore),
            onClick = onSubmit,
            studded = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("submitForSong"),
        )
    }
}

@Composable
private fun RecordsPanel(board: Leaderboard) {
    TaikoPanel(stringResource(R.string.records), TaikoColors.Green, SectionGap) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoStatTile(stringResource(R.string.players), board.players.toString(), TaikoColors.Teal, Modifier.weight(1f))
            TaikoStatTile(stringResource(R.string.plays), board.plays.toString(), TaikoColors.Purple, Modifier.weight(1f))
            // The top score is already up on the podium.
            TaikoStatTile(
                stringResource(R.string.clearRate),
                stringResource(R.string.percentValue, board.clearRate ?: 0),
                TaikoColors.Ka,
                Modifier.weight(1f),
            )
        }
        // How many players' best crown is each one.
        Row(Modifier.fillMaxWidth()) {
            PassStatus.values().reversed().forEach { status ->
                Column(
                    Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TaikoCrownIcon(status, 40.dp)
                    TaikoLabel(board.crownCount(status).toString(), fontSize = 20.sp)
                }
            }
        }
    }
}

/** For admins: verify the score without a photo, take its verification away, or delete it (after asking). */
@Composable
private fun AdminActions(entry: ScoreBoardEntry, problem: String?, onModerate: (ScoreBoardEntry, ReviewAction) -> Unit) {
    var confirming by rememberSaveable(entry.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("adminActions")) {
        TaikoBody(stringResource(R.string.adminActions), fontSize = 12.sp, color = TaikoColors.Muted)
        if (entry.verification == Verification.VERIFIED) {
            TaikoButton(
                stringResource(R.string.removeVerification),
                onClick = { onModerate(entry, ReviewAction.UNVERIFY) },
                color = TaikoColors.Amber,
                modifier = Modifier.fillMaxWidth().testTag("adminUnverify"),
            )
        } else {
            TaikoButton(
                stringResource(R.string.verifyScore),
                onClick = { onModerate(entry, ReviewAction.VERIFY) },
                color = TaikoColors.Green,
                modifier = Modifier.fillMaxWidth().testTag("adminVerify"),
            )
        }
        if (!confirming) {
            TaikoButton(
                stringResource(R.string.deleteScore),
                onClick = { confirming = true },
                color = TaikoColors.Ka,
                modifier = Modifier.fillMaxWidth().testTag("adminDelete"),
            )
        } else {
            TaikoBody(stringResource(R.string.deleteScoreAsk), color = TaikoColors.Error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaikoButton(
                    stringResource(R.string.deleteScoreYes),
                    onClick = { confirming = false; onModerate(entry, ReviewAction.DELETE) },
                    color = TaikoColors.Don,
                    modifier = Modifier.weight(1f).testTag("adminDeleteConfirm"),
                )
                TaikoButton(
                    stringResource(R.string.keepScore),
                    onClick = { confirming = false },
                    modifier = Modifier.weight(1f).testTag("adminDeleteCancel"),
                )
            }
        }
        problem?.let {
            TaikoBody(stringResource(R.string.adminProblem, it), color = TaikoColors.Error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("moderationProblem"))
        }
    }
}

/** Everything else about a player's best play. */
@Composable
private fun PlayDetails(standing: Standing) {
    val score = standing.score
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.testTag("playDetails")) {
        TaikoStatRow(stringResource(R.string.good), score.good.toString(), labelColor = TaikoColors.Good, striped = true)
        TaikoStatRow(stringResource(R.string.ok), score.ok.toString(), labelColor = TaikoColors.Ok)
        TaikoStatRow(stringResource(R.string.bad), score.bad.toString(), labelColor = TaikoColors.Bad, striped = true)
        TaikoStatRow(stringResource(R.string.drumRoll), score.drumRoll.toString(), labelColor = TaikoColors.Roll)
        TaikoStatRow(stringResource(R.string.maxCombo), score.combo.toString(), labelColor = TaikoColors.Combo, striped = true)
        score.accuracy?.let {
            TaikoStatRow(stringResource(R.string.accuracy), stringResource(R.string.accuracyValue, it))
        }
    }
    val gauge = (score.tamaashiGauge * 100).roundToInt()
    // The gauge is optional when submitting and saved as 0 when left blank, so 0 isn't worth drawing.
    if (gauge > 0) {
        TaikoGauge(gauge)
        TaikoStatRow(
            stringResource(R.string.soulGauge),
            stringResource(R.string.percentValue, gauge),
            labelColor = TaikoColors.Check,
        )
    }
    score.scoreRank?.let { rank ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TaikoRankBadge(rank)
            TaikoBody(stringResource(R.string.photoRank, stringResource(rank.label())))
        }
    }
    score.bestScoreIncrease?.let { TaikoBody(stringResource(R.string.photoNewBest, it)) }
    TaikoBody(stringResource(R.string.playsCount, standing.plays), fontSize = 12.sp, color = TaikoColors.Muted)
    standing.best.submittedAt?.let { time ->
        val date = remember(time) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time)) }
        TaikoBody(stringResource(R.string.submittedOn, date), fontSize = 12.sp, color = TaikoColors.Muted)
    }
}

@Preview
@Composable
private fun Preview() {
    val viewModel = remember { LocalScoreBoardViewModel() }
    SongScoreboardScreen(
        navController = rememberNavController(),
        viewModel = viewModel,
        songUid = viewModel.scoreBoard.value.first().song.uid,
    )
}
