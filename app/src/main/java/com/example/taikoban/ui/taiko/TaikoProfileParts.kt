package com.example.taikoban.ui.taiko

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.DifficultyLevel.Companion.name
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.Song

/**
 * Lays [items] out in as many equal columns as fit at [minCellWidth]. That widens with large system
 * text unless the cells have no text ([scaleWithText]). It doesn't scroll, so it can go inside a page
 * that does.
 */
@Composable
fun <T> TaikoGrid(
    items: List<T>,
    minCellWidth: Dp,
    modifier: Modifier = Modifier,
    scaleWithText: Boolean = true,
    cell: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val scale = if (scaleWithText) LocalDensity.current.fontScale.coerceAtLeast(1f) else 1f
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / (minCellWidth * scale)).toInt().coerceIn(1, items.size.coerceAtLeast(1))
        Column {
            items.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { cell(it, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How much of a genre has been played, as a bar filling up with its pattern. */
@Composable
fun TaikoGenreMeter(genre: Genre, played: Int, songs: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(TaikoShapes.Control)
            .background(TaikoColors.StripeLight)
            .border(3.dp, TaikoColors.Ink, TaikoShapes.Control)
            .semantics(mergeDescendants = true) {}
    ) {
        Box(Modifier.matchParentSize()) {
            if (songs > 0 && played > 0) {
                Box(
                    Modifier
                        .fillMaxWidth(played.toFloat() / songs)
                        .fillMaxHeight()
                        .genreSurface(genre)
                        .border(3.dp, TaikoColors.Ink, TaikoShapes.Control)
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaikoLabel(stringResource(genre.getName()), fontSize = 15.sp, maxLines = 1)
            TaikoLabel(stringResource(R.string.outOf, played, songs), fontSize = 17.sp, maxLines = 1)
        }
    }
}

/** One play in a list, in its song's genre. With a [position], it leads with that medal. */
@Composable
fun TaikoPlayRow(
    song: Song,
    score: Score,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    position: Int? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(TaikoShapes.Control)
            .genreSurface(song.genre)
            .border(3.dp, TaikoColors.Ink, TaikoShapes.Control)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(TaikoShapes.Inset)
                .background(TaikoColors.Skin)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            position?.let { TaikoPosition(it, size = 36.dp) }
            Column(Modifier.weight(1f)) {
                TaikoFitLabel(song.enName, Modifier.fillMaxWidth(), fontSize = 15.sp, textAlign = TextAlign.Start)
                TaikoFitLabel(
                    score.points.toString(),
                    Modifier.fillMaxWidth(),
                    fontSize = 22.sp,
                    outline = 4.5.dp,
                    textAlign = TextAlign.Start,
                )
                TaikoBody(
                    stringResource(R.string.difficultyAndDetail, stringResource(score.difficultyLevel.name()), caption),
                    fontSize = 11.sp,
                    color = TaikoColors.Muted,
                )
            }
            TaikoCrownIcon(score.passStatus, 34.dp)
        }
    }
}
