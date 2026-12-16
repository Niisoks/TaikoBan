package com.example.taikoban.ui.filterRow

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.TaikoFitLabel
import com.example.taikoban.ui.taiko.genreSurface

private val HangingShape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)

/** How much of a tucked away tab shows: just enough to see its colour. */
private val PeekHeight = 12.dp

/** The most of the row the current tab can take, so the others always have room to show. */
private const val CurrentTabShare = 0.42f

private val MaxRowWidth = 480.dp

/** How far down the current tab hangs, which grows a little with large system text. */
@Composable
fun filterListHeight(): Dp = 44.dp + 14.dp * (LocalDensity.current.fontScale - 1).coerceAtLeast(0f)

/**
 * Genre tabs tucked up behind the banner. Only the current one hangs out with its name; the others
 * peek out just enough to show their colour, until [revealed].
 *
 * They share the width rather than scrolling. A scrolling row would take every touch in the band
 * it covers, and while tucked away that band is mostly see-through over the songs.
 */
@Composable
fun FilterList(
    current: Genre,
    revealed: Boolean,
    onSelect: (Genre) -> Unit,
    modifier: Modifier = Modifier
){
    BoxWithConstraints(
        modifier
            .widthIn(max = MaxRowWidth)
            .fillMaxWidth()
    ) {
        val currentMaxWidth = maxWidth * CurrentTabShare
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .testTag("genreTabs"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Genre.values().forEach { genre ->
                val expanded = genre == current
                FilterButton(
                    modifier = if (expanded) Modifier.widthIn(max = currentMaxWidth) else Modifier.weight(1f),
                    expanded = expanded,
                    revealed = revealed,
                    genre = genre,
                    onClick = { onSelect(genre) }
                )
            }
        }
    }
}

@Composable
fun FilterButton(
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    revealed: Boolean = false,
    genre: Genre = Genre.NAMCO_ORIGINAL,
    onClick: () -> Unit = {}
){
    val name = stringResource(genre.getName())
    val target = when {
        expanded -> filterListHeight()
        revealed -> 40.dp
        else -> PeekHeight
    }
    val height by animateDpAsState(target, label = "tabDrop")
    Box(
        modifier = modifier
            .testTag("genre_$genre")
            .height(height)
            .animateContentSize()
            .clip(HangingShape)
            .genreSurface(genre)
            .border(3.dp, TaikoColors.Ink, HangingShape)
            .selectable(selected = expanded, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.BottomCenter
    ) {
        if(expanded){
            TaikoFitLabel(
                name,
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 7.dp),
                fontSize = 18.sp,
                outline = 4.5.dp
            )
        }
    }
}

@Preview
@Composable
private fun FilterListPreview(){
    FilterList(current = Genre.ANIME, revealed = false, onSelect = {})
}
