package com.example.taikoban.ui.taiko

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getName

/** The sign at the top of a genre's songs. */
@Composable
fun TaikoGenreSign(genre: Genre, songs: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) { heading() }
            .clip(TaikoShapes.Pill)
            .genreSurface(genre)
            .border(4.dp, TaikoColors.Ink, TaikoShapes.Pill)
            .heightIn(min = 50.dp)
            .padding(start = 22.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Not weighted to fill, so short names get a short sign.
        TaikoFitLabel(stringResource(genre.getName()), Modifier.weight(1f, fill = false), fontSize = 22.sp, outline = 5.dp)
        Box(
            Modifier
                .clip(TaikoShapes.Pill)
                .background(TaikoColors.Skin)
                .border(2.dp, TaikoColors.Ink, TaikoShapes.Pill)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            TaikoBody(pluralStringResource(R.plurals.songCount, songs, songs), fontSize = 12.sp)
        }
    }
}

@Preview
@Composable
private fun TaikoGenreSignPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Genre.values().forEach { TaikoGenreSign(it, 4) }
    }
}
