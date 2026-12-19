package com.example.taikoban.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPositionInLayout
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import com.example.taikoban.ui.taiko.TaikoBody
import com.example.taikoban.ui.taiko.TaikoBubble
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoIconButton
import com.example.taikoban.ui.taiko.TaikoTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.taikoban.R
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.ui.NavLocation
import com.example.taikoban.ui.common.TaikoCard
import com.example.taikoban.ui.filterRow.FilterList
import com.example.taikoban.ui.filterRow.filterListHeight
import com.example.taikoban.ui.taiko.TaikoDrumButton
import com.example.taikoban.ui.taiko.TaikoGenreBackground
import com.example.taikoban.ui.taiko.TaikoGenreFade
import com.example.taikoban.ui.taiko.TaikoGenreSign
import com.example.taikoban.ui.taiko.TaikoHeader
import com.example.taikoban.ui.taiko.TaikoPlayerPicture
import com.example.taikoban.ui.common.SyncButton
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs

/** One line of the list: the sign that starts a genre, or one of its songs. */
private sealed class SongListRow(val key: String, val genre: Genre) {
    class Sign(genre: Genre, val songs: Int) : SongListRow("genre_$genre", genre)
    class Card(val board: ScoreBoardSong) : SongListRow("song_${board.song.uid}", board.song.genre)
}

/** How far into the list the genre is judged from. Less than the shortest section, so none get skipped. */
private val GenreLine = 110.dp

/**
 * A little less than a sign plus one card can be at any text size: what's left on screen when the
 * list is scrolled right to the end. Erring small means the last genre can always reach the top.
 */
private val LastSection = 190.dp

/** How far a finger has to travel one way before the tabs react, so small wobbles don't flap them. */
private val RevealDistance = 8.dp

/** Room for the search field and its close button. */
private val SearchBarHeight = 64.dp

/** The field to type in, and a button to close it (which also brings the whole list back). */
@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TaikoTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(R.string.searchSongsHint),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .testTag("songListSearch"),
        )
        TaikoIconButton(
            icon = Icons.Default.Close,
            description = stringResource(R.string.closeSearch),
            onClick = onClose,
            modifier = Modifier.testTag("closeSearch"),
        )
    }
}

/** Keeps cards card shaped in landscape and on tablets. */
private val MaxCardWidth = 480.dp

/** Room for the drum button to float over without covering the last card. */
private val DrumRoom = 112.dp

/**
 * Reveals the tabs on scrolling up and tucks them away on scrolling down. Only follows the finger:
 * the snap at the end of a fling often creeps backwards, which would otherwise count as scrolling up.
 */
private class TabsScroll(private val threshold: Float, private val setRevealed: (Boolean) -> Unit) : NestedScrollConnection {
    private var travelled = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.Drag && available.y != 0f) {
            if (travelled * available.y < 0) travelled = 0f // changed direction
            travelled = (travelled + available.y).coerceIn(-threshold, threshold)
            if (abs(travelled) >= threshold) setRevealed(travelled > 0) // finger moving down is scrolling up
        }
        return Offset.Zero
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongListScreen(navController: NavController, viewModel: LocalScoreBoardViewModel = LocalScoreBoardViewModel()){
    val songs = viewModel.filteredScoreBoard.value
    val rows = remember(songs) {
        songs.groupBy { it.song.genre }.toSortedMap().flatMap { (genre, boards) ->
            listOf(SongListRow.Sign(genre, boards.size)) + boards.map { SongListRow.Card(it) }
        }
    }
    val density = LocalDensity.current
    val selectedGenre = viewModel.selectedGenre
    val verticalState = rememberLazyListState()
    // Snap to the top rather than the middle, otherwise short genres at either end can never be current.
    val snapProvider = remember(verticalState) {
        SnapLayoutInfoProvider(verticalState, SnapPositionInLayout { _, _, _ -> 0 })
    }
    val snapBehavior = rememberSnapFlingBehavior(snapProvider)
    val coroutine = rememberCoroutineScope()
    // Opening the list limits it to the games you own again, even if you switched that off last time.
    LaunchedEffect(Unit) { viewModel.resetGameFilter() }
    // Back closes the search first, and only then leaves the page.
    BackHandler(enabled = viewModel.searchOpen) { viewModel.closeSearch() }
    var tabsRevealed by remember { mutableStateOf(false) }
    val revealPx = with(density) { RevealDistance.toPx() }
    val tabsScroll = remember(revealPx) { TabsScroll(revealPx) { tabsRevealed = it } }

    val genreLinePx = with(density) { GenreLine.roundToPx() }
    val genreInView by remember(rows, genreLinePx) {
        derivedStateOf {
            val visible = verticalState.layoutInfo.visibleItemsInfo
            val item = visible.firstOrNull { it.offset + it.size > genreLinePx } ?: visible.lastOrNull()
            item?.let { rows.getOrNull(it.index)?.genre }
        }
    }

    LaunchedEffect(key1 = selectedGenre.value) {
        selectedGenre.value?.let { genre ->
            val index = rows.indexOfFirst { it.genre == genre }
            // A genre might have no songs.
            if (index >= 0) coroutine.launch { verticalState.animateScrollToItem(index) }
            selectedGenre.value = null
        }
    }
    LaunchedEffect(key1 = genreInView) {
        genreInView?.let { viewModel.currentGenre.value = it }
    }

    Column(Modifier.fillMaxSize()) {
        TaikoHeader(
            title = stringResource(R.string.songList),
            leading = { SyncButton(viewModel) },
            trailing = {
                val openProfile = stringResource(R.string.openProfile)
                TaikoPlayerPicture(
                    viewModel.localUser.mochi,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            navController.navigate(NavLocation.PROFILE.route) { launchSingleTop = true }
                        }
                        .semantics { contentDescription = openProfile }
                        .testTag("profileButton"),
                )
            },
        )
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            val searching = viewModel.searchOpen
            val tabsHeight = filterListHeight()
            // The search bar takes the tabs' place at the top while it's open.
            val listTop = (if (searching) SearchBarHeight else tabsHeight) + 6.dp
            // Enough space after the last song for its genre to scroll all the way up.
            val endSpace = maxOf(maxHeight - listTop - LastSection, DrumRoom)

            TaikoGenreBackground(viewModel.currentGenre.value, Modifier.matchParentSize())

            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(tabsScroll)
                    .testTag("songList"),
                state = verticalState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = listTop, bottom = endSpace),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                flingBehavior = snapBehavior
            ) {
                if (rows.isEmpty()) {
                    item(key = "noMatch") {
                        TaikoBubble(Modifier.testTag("noSongsMatch")) {
                            TaikoBody(stringResource(R.string.noSongsMatch), textAlign = TextAlign.Center)
                        }
                    }
                }
                items(
                    items = rows,
                    key = { it.key },
                    contentType = { it::class }
                ) { row ->
                    when (row) {
                        is SongListRow.Sign -> TaikoGenreSign(row.genre, row.songs)
                        is SongListRow.Card -> TaikoCard(
                            scoreBoardSong = row.board,
                            you = viewModel.localUser,
                            modifier = Modifier.widthIn(max = MaxCardWidth),
                            onOpen = { difficulty ->
                                navController.navigate(NavLocation.scoreBoard(row.board.song.uid, difficulty)) { launchSingleTop = true }
                            }
                        )
                    }
                }
            }

            TaikoGenreFade(viewModel.currentGenre.value, listTop, Modifier.align(Alignment.TopCenter))

            if (searching) {
                SearchBar(
                    query = viewModel.searchQuery,
                    onQuery = viewModel::search,
                    onClose = viewModel::closeSearch,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            } else {
                FilterList(
                    current = viewModel.currentGenre.value,
                    revealed = tabsRevealed,
                    onSelect = {
                        selectedGenre.value = it
                        tabsRevealed = false // picked one, so tuck the rest away again
                    },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }

            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Only once games are picked: until then there's nothing to limit the list to.
                if (!searching && viewModel.profile.value.ownedGames.isNotEmpty()) {
                    val state = stringResource(if (viewModel.onlyMyGames) R.string.gameFilterOn else R.string.gameFilterOff)
                    TaikoDrumButton(
                        icon = Icons.Default.Check,
                        description = stringResource(R.string.onlyMyGames),
                        onClick = { viewModel.limitToMyGames(!viewModel.onlyMyGames) },
                        shell = if (viewModel.onlyMyGames) TaikoColors.Green else TaikoColors.Disabled,
                        size = 56.dp,
                        modifier = Modifier
                            .semantics { stateDescription = state }
                            .testTag("gameFilterButton"),
                    )
                }
                if (!searching) {
                    TaikoDrumButton(
                        icon = Icons.Default.Search,
                        description = stringResource(R.string.searchSongs),
                        onClick = viewModel::openSearch,
                        shell = TaikoColors.Ka,
                        size = 56.dp,
                        modifier = Modifier.testTag("searchButton"),
                    )
                }
                TaikoDrumButton(
                    icon = Icons.Default.Add,
                    description = stringResource(R.string.submitScoreAction),
                    onClick = { navController.navigate(NavLocation.submitScore()) { launchSingleTop = true } },
                )
            }
        }
    }
}
