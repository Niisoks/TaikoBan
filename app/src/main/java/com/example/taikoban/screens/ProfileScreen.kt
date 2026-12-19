package com.example.taikoban.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.DifficultyLevel.Companion.icon
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ProfileStats
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.profileStats
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.ui.taiko.TaikoButton
import com.example.taikoban.ui.taiko.TaikoChip
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoCrownIcon
import com.example.taikoban.ui.taiko.TaikoFitLabel
import com.example.taikoban.ui.taiko.TaikoGenreMeter
import com.example.taikoban.ui.taiko.TaikoGrid
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoLabel
import com.example.taikoban.ui.taiko.TaikoPanel
import com.example.taikoban.ui.taiko.TaikoPlayRow
import com.example.taikoban.ui.taiko.TaikoPlayerPicture
import com.example.taikoban.ui.taiko.TaikoRankBadge
import com.example.taikoban.ui.taiko.TaikoShapes
import com.example.taikoban.ui.taiko.TaikoStatTile
import com.example.taikoban.ui.taiko.TaikoTag
import com.example.taikoban.ui.taiko.TaikoTextField
import com.example.taikoban.ui.taiko.festivalGround
import com.example.taikoban.ui.taiko.label
import com.example.taikoban.ui.taiko.tileColor
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.PrivacyStatus
import com.example.taikoban.viewModels.SignInStatus
import com.example.taikoban.ui.common.openUrl
import com.example.taikoban.ui.common.shareDataExport
import com.example.taikoban.BuildConfig
import com.example.taikoban.data.Backend
import com.example.taikoban.data.DemoMode
import com.example.taikoban.data.OfflineOnly
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** The crowns worth collecting, left to right. */
private val CollectableCrowns = listOf(PassStatus.PASS, PassStatus.FULL_COMBO, PassStatus.DONDER_FULL_COMBO)

private val MaxPageWidth = 560.dp
private val PictureSize = 196.dp

@Composable
fun ProfileScreen(navController: NavController, viewModel: LocalScoreBoardViewModel) {
    val profile by viewModel.profile
    val you = viewModel.localUser
    val songs = viewModel.scoreBoard.value
    // Only who you are and your scores matter to the stats, not what you're called or look like.
    val stats = remember(songs, you.uid) { songs.profileStats(you) }

    fun openBoard(song: Song, difficulty: DifficultyLevel) {
        navController.navigate(NavLocation.scoreBoard(song.uid, difficulty)) { launchSingleTop = true }
    }

    fun customise() {
        navController.navigate(NavLocation.CUSTOMISE.route) { launchSingleTop = true }
    }

    Column(
        Modifier
            .fillMaxSize()
            .festivalGround()
    ) {
        TaikoHeader(
            title = stringResource(R.string.profile),
            backDescription = stringResource(R.string.back),
            onBack = { navController.popBackStack(NavLocation.PROFILE.route, inclusive = true) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("profile"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxPageWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val customiseAvatar = stringResource(R.string.customiseAvatar)
                TaikoPlayerPicture(
                    you.mochi,
                    Modifier
                        .size(PictureSize)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = ::customise)
                        .semantics { contentDescription = customiseAvatar }
                        .testTag("profilePortrait"),
                )
                TaikoFitLabel(you.name, Modifier.fillMaxWidth(), fontSize = 32.sp, outline = 6.dp)
                TaikoButton(
                    stringResource(R.string.customise),
                    onClick = ::customise,
                    color = TaikoColors.Ka,
                    studded = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customise"),
                )
                PlayerPanel(profile, stats, onRename = viewModel::setName)
                GamesPanel(viewModel)
                AccountPanel(viewModel)
                PendingPanel(viewModel)
                if (viewModel.isAdmin) {
                    TaikoPanel(stringResource(R.string.admin), TaikoColors.Don, modifier = Modifier.testTag("adminPanel")) {
                        TaikoButton(
                            stringResource(R.string.adminReview),
                            onClick = { navController.navigate(NavLocation.ADMIN.route) { launchSingleTop = true } },
                            studded = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("adminReview"),
                        )
                    }
                }
                RecordsPanel(stats)
                CrownsPanel(stats)
                RanksPanel(stats)
                GenresPanel(stats)
                BestPlacesPanel(stats, ::openBoard)
                RecentPlaysPanel(stats, ::openBoard)
                CreditsPanel()
                // Debug builds only, and not while device tests run.
                if (BuildConfig.DEBUG && (!OfflineOnly.enabled || DemoMode.active)) DemoPanel()
            }
        }
    }
}

/**
 * Signing in with Google, which puts your name, mochi and scores on the public leaderboards. Says so
 * before you sign in, and that only an account id is kept (not your email).
 */
@Composable
private fun AccountPanel(viewModel: LocalScoreBoardViewModel) {
    val context = LocalContext.current
    val status = viewModel.signInStatus
    TaikoPanel(stringResource(R.string.account), TaikoColors.Purple, modifier = Modifier.testTag("accountPanel")) {
        if (viewModel.account.syncs) {
            TaikoBody(stringResource(R.string.signedIn), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            TaikoButton(
                stringResource(R.string.signOut),
                onClick = viewModel::signOut,
                color = TaikoColors.Ka,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("signOut"),
            )
            PrivacyControls(viewModel)
        } else if (DemoMode.active) {
            TaikoBody(stringResource(R.string.demoNoSignIn), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        } else {
            TaikoBody(stringResource(R.string.signInExplainer), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            TaikoButton(
                stringResource(R.string.signInWithGoogle),
                onClick = { viewModel.signIn { Backend.get(context).google.pick(context) } },
                enabled = status != SignInStatus.Working,
                studded = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("signIn"),
            )
            val problem = when (status) {
                is SignInStatus.Failed -> stringResource(R.string.signInFailed, status.message)
                SignInStatus.NoGoogleAccount -> stringResource(R.string.signInNoAccount)
                else -> null
            }
            if (problem != null) {
                TaikoBody(
                    problem,
                    color = TaikoColors.Error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("signInError"),
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (BuildConfig.PRIVACY_POLICY_URL.isNotBlank()) {
            TaikoButton(
                stringResource(R.string.privacyPolicy),
                onClick = { openUrl(context, BuildConfig.PRIVACY_POLICY_URL) },
                color = TaikoColors.Muted,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("privacyPolicy"),
            )
        }
    }
}

/** Your data rights, for a signed-in account: a copy of what's held about you, and deleting the account. */
@Composable
private fun PrivacyControls(viewModel: LocalScoreBoardViewModel) {
    val context = LocalContext.current
    var confirming by rememberSaveable { mutableStateOf(false) }
    TaikoButton(
        stringResource(R.string.exportData),
        onClick = { viewModel.exportData { json -> shareDataExport(context, json) } },
        enabled = viewModel.exportStatus != PrivacyStatus.Working,
        color = TaikoColors.Teal,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exportData"),
    )
    (viewModel.exportStatus as? PrivacyStatus.Failed)?.let {
        TaikoBody(stringResource(R.string.exportFailed, it.message), color = TaikoColors.Error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("exportError"))
    }
    if (!confirming) {
        TaikoButton(
            stringResource(R.string.deleteAccount),
            onClick = { confirming = true },
            color = TaikoColors.Don,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("deleteAccount"),
        )
    } else {
        TaikoBody(stringResource(R.string.deleteAccountAsk), color = TaikoColors.Error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoButton(
                stringResource(R.string.deleteAccountYes),
                onClick = { confirming = false; viewModel.deleteAccount() },
                enabled = viewModel.deletionStatus != PrivacyStatus.Working,
                color = TaikoColors.Don,
                modifier = Modifier
                    .weight(1f)
                    .testTag("deleteAccountConfirm"),
            )
            TaikoButton(
                stringResource(R.string.keepAccount),
                onClick = { confirming = false },
                modifier = Modifier
                    .weight(1f)
                    .testTag("deleteAccountCancel"),
            )
        }
    }
    (viewModel.deletionStatus as? PrivacyStatus.Failed)?.let {
        TaikoBody(stringResource(R.string.deleteAccountFailed, it.message), color = TaikoColors.Error, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("deleteError"))
    }
}

/** Scores whose photo is waiting for an admin, each with a way to take the photo back. Hidden when there are none. */
@Composable
private fun PendingPanel(viewModel: LocalScoreBoardViewModel) {
    val pending = viewModel.pendingScores.value
    if (pending.isEmpty()) return
    val songs = viewModel.songs.associateBy { it.uid }
    TaikoPanel(stringResource(R.string.pendingApproval), TaikoColors.Teal, modifier = Modifier.testTag("pendingPanel")) {
        TaikoBody(stringResource(R.string.pendingExplainer), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        pending.forEach { saved ->
            val song = songs[saved.songUid]?.enName ?: saved.songUid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                TaikoBody(
                    stringResource(R.string.pendingScore, song, stringResource(saved.score.difficultyLevel.name()), saved.score.points),
                    modifier = Modifier.fillMaxWidth(),
                )
                TaikoButton(
                    stringResource(R.string.withdrawPhoto),
                    onClick = { viewModel.withdrawProof(saved) },
                    color = TaikoColors.Ka,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("withdraw_${saved.id}"),
                )
            }
        }
        if (viewModel.withdrawFailed) {
            TaikoBody(
                stringResource(R.string.withdrawFailed),
                color = TaikoColors.Error,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("withdrawError"),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The Taiko games the player owns, which the song list is limited to by default. Hidden until the song
 * catalogue (which knows the games) has loaded. The list is long, so it starts folded away.
 */
@Composable
private fun GamesPanel(viewModel: LocalScoreBoardViewModel) {
    val games = viewModel.games
    if (games.isEmpty()) return
    val owned = viewModel.profile.value.ownedGames
    var expanded by rememberSaveable { mutableStateOf(false) }
    TaikoPanel(stringResource(R.string.myGames), TaikoColors.Teal, modifier = Modifier.testTag("gamesPanel")) {
        TaikoBody(stringResource(R.string.myGamesExplainer), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        TaikoBody(
            stringResource(R.string.myGamesCount, owned.size, games.size),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gamesCount"),
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoButton(
                stringResource(R.string.selectAllGames),
                onClick = { viewModel.setAllGamesOwned(true) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("gamesAll"),
            )
            TaikoButton(
                stringResource(R.string.clearGames),
                onClick = { viewModel.setAllGamesOwned(false) },
                color = TaikoColors.Ka,
                modifier = Modifier
                    .weight(1f)
                    .testTag("gamesNone"),
            )
        }
        TaikoButton(
            stringResource(if (expanded) R.string.hideGames else R.string.showGames),
            onClick = { expanded = !expanded },
            color = TaikoColors.Amber,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gamesToggle"),
        )
        if (expanded) {
            // Newest first: those are the ones most people own.
            games.asReversed().forEach { game ->
                TaikoChip(
                    text = game.name,
                    selected = game.id in owned,
                    onClick = { viewModel.setGameOwned(game.id, game.id !in owned) },
                    color = TaikoColors.Teal,
                    maxLines = 3,
                    role = Role.Checkbox,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("game_${game.id}"),
                )
            }
        }
    }
}

/** Who the song list comes from, and whose game this is. */
@Composable
private fun CreditsPanel() {
    val context = LocalContext.current
    TaikoPanel(stringResource(R.string.credits), TaikoColors.Green, modifier = Modifier.testTag("creditsPanel")) {
        TaikoBody(stringResource(R.string.creditsText), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        TaikoButton(
            stringResource(R.string.creditsOpen),
            onClick = { openUrl(context, "https://taikotime.blogspot.com/") },
            color = TaikoColors.Green,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("creditsOpen"),
        )
    }
}

/** Debug builds: runs the app on throwaway data with the placeholder players, never sending anything. */
@Composable
private fun DemoPanel() {
    val context = LocalContext.current
    val on = DemoMode.active
    TaikoPanel(stringResource(R.string.demoMode), TaikoColors.Amber, modifier = Modifier.testTag("demoPanel")) {
        TaikoBody(
            stringResource(if (on) R.string.demoOnExplainer else R.string.demoOffExplainer),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        TaikoButton(
            stringResource(if (on) R.string.demoLeave else R.string.demoEnter),
            onClick = { DemoMode.switchTo(context, !on) },
            color = if (on) TaikoColors.Ka else TaikoColors.Amber,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("demoToggle"),
        )
    }
}

@Composable
private fun PlayerPanel(profile: Profile, stats: ProfileStats, onRename: (String) -> Unit) {
    TaikoPanel(stringResource(R.string.player), TaikoColors.Teal) {
        TaikoTextField(
            value = profile.name,
            onValueChange = onRename,
            placeholder = stringResource(R.string.namePlaceholder),
            modifier = Modifier.testTag("nameField"),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaikoBody(stringResource(R.string.mainController), Modifier.weight(1f).padding(end = 8.dp))
            val controller = stats.mainController
            if (controller == null) TaikoBody(stringResource(R.string.notYet), color = TaikoColors.Muted)
            else TaikoTag(stringResource(controller.label()), controller.tileColor())
        }
        Row(
            Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaikoBody(stringResource(R.string.favouriteGenre), Modifier.weight(1f).padding(end = 8.dp))
            val genre = stats.favouriteGenre
            if (genre == null) TaikoBody(stringResource(R.string.notYet), color = TaikoColors.Muted)
            else TaikoTag(stringResource(genre.getName()), genre.getColor())
        }
    }
}

@Composable
private fun RecordsPanel(stats: ProfileStats) {
    TaikoPanel(stringResource(R.string.records), TaikoColors.Don) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoStatTile(
                stringResource(R.string.songsPlayed),
                stringResource(R.string.outOf, stats.songsPlayed, stats.totalSongs),
                TaikoColors.Teal,
                Modifier.weight(1f),
            )
            TaikoStatTile(stringResource(R.string.plays), stats.plays.toString(), TaikoColors.Purple, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaikoStatTile(
                stringResource(R.string.firstPlaces),
                stats.firstPlaces.toString(),
                TaikoColors.Amber,
                Modifier.weight(1f),
            )
            TaikoStatTile(
                stringResource(R.string.averageAccuracy),
                stats.averageAccuracy?.let { stringResource(R.string.accuracyValue, it) } ?: "-",
                TaikoColors.Green,
                Modifier.weight(1f),
            )
        }
        // A tile rather than a row, as tiles shrink long numbers instead of wrapping them.
        TaikoStatTile(
            stringResource(R.string.totalScore),
            NumberFormat.getIntegerInstance().format(stats.totalScore),
            TaikoColors.Don,
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CrownsPanel(stats: ProfileStats) {
    TaikoPanel(stringResource(R.string.crown), TaikoColors.Amber) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1.5f))
            CollectableCrowns.forEach { status ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { TaikoCrownIcon(status, 38.dp) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            DifficultyLevel.values().forEachIndexed { index, level ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(TaikoShapes.Inset)
                        .background(if (index % 2 == 0) TaikoColors.Stripe else TaikoColors.StripeLight)
                        .padding(vertical = 2.dp)
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1.5f), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(level.icon()), contentDescription = null, modifier = Modifier.size(38.dp))
                        TaikoFitLabel(
                            stringResource(level.name()),
                            Modifier.weight(1f),
                            fontSize = 13.sp,
                            outline = 3.dp,
                            textAlign = TextAlign.Start,
                        )
                    }
                    CollectableCrowns.forEach { status ->
                        TaikoLabel(
                            (stats.crowns[level]?.get(status) ?: 0).toString(),
                            Modifier.weight(1f),
                            fontSize = 19.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RanksPanel(stats: ProfileStats) {
    TaikoPanel(stringResource(R.string.scoreRanks), TaikoColors.Purple) {
        TaikoGrid(ScoreRank.values().reversed(), minCellWidth = 68.dp) { rank, modifier ->
            Column(
                modifier
                    .padding(vertical = 4.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TaikoRankBadge(rank, size = 46.dp)
                TaikoBody(stringResource(rank.label()), fontSize = 9.sp, textAlign = TextAlign.Center)
                TaikoLabel((stats.ranks[rank] ?: 0).toString(), fontSize = 19.sp)
            }
        }
    }
}

@Composable
private fun GenresPanel(stats: ProfileStats) {
    TaikoPanel(stringResource(R.string.genres), TaikoColors.Green) {
        Genre.values().forEach { genre ->
            val progress = stats.genres.getValue(genre)
            TaikoGenreMeter(genre, progress.played, progress.songs)
        }
    }
}

@Composable
private fun BestPlacesPanel(stats: ProfileStats, onOpen: (Song, DifficultyLevel) -> Unit) {
    TaikoPanel(stringResource(R.string.bestPlaces), TaikoColors.Gold) {
        if (stats.bestPlacements.isEmpty()) NothingYet()
        stats.bestPlacements.forEach { placement ->
            val score = placement.standing.score
            TaikoPlayRow(
                song = placement.song,
                score = score,
                caption = stringResource(R.string.outOfPlayers, placement.standing.position, placement.players),
                position = placement.standing.position,
                onClick = { onOpen(placement.song, score.difficultyLevel) },
                modifier = Modifier.testTag("placement"),
            )
        }
    }
}

@Composable
private fun RecentPlaysPanel(stats: ProfileStats, onOpen: (Song, DifficultyLevel) -> Unit) {
    TaikoPanel(stringResource(R.string.recentPlays), TaikoColors.Orange) {
        if (stats.recentPlays.isEmpty()) NothingYet()
        stats.recentPlays.forEach { play ->
            val date = remember(play.entry.submittedAt) {
                play.entry.submittedAt?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
            }
            TaikoPlayRow(
                song = play.song,
                score = play.entry.score,
                caption = date.orEmpty(),
                onClick = { onOpen(play.song, play.entry.score.difficultyLevel) },
                modifier = Modifier.testTag("recentPlay"),
            )
        }
    }
}

@Composable
private fun NothingYet() {
    TaikoBubble {
        TaikoBody(stringResource(R.string.noPlaysYet), textAlign = TextAlign.Center)
    }
}
