package com.example.taikoban.ui.taiko

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.Genre.Companion.getColor
import com.example.taikoban.objects.Genre.Companion.getName
import com.example.taikoban.objects.Song

/** A song's details laid out like its card in the song list. [trailing] sits beside the genre. */
@Composable
fun TaikoSongInfo(
    song: Song,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SongDetail("artistField") { TaikoBody(song.artist, fontSize = 12.sp, textAlign = TextAlign.Center) }
            TaikoLabel(song.enName, fontSize = 26.sp, outline = 6.dp)
            TaikoBody(song.jpName, color = TaikoColors.Muted, textAlign = TextAlign.Center)
            SongDetail("seriesField") {
                if (song.fromSeries.isNotBlank()) TaikoBody(song.fromSeries, textAlign = TextAlign.Center)
            }
            if (!song.verification.isVerified) TaikoUnverifiedStatus(Modifier.padding(top = 6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SongDetail("genreField", Modifier.weight(1f)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .taikoFrame(song.genre.getColor(), TaikoShapes.Pill)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TaikoLabel(stringResource(song.genre.getName()), maxLines = 1)
                }
            }
            trailing?.invoke(this)
        }
    }
}

/** "Status: Unverified" with the "?" mark, for a song nobody has checked yet. */
@Composable
fun TaikoUnverifiedStatus(modifier: Modifier = Modifier) {
    Row(
        modifier
            .taikoFrame(TaikoColors.StripeLight, TaikoShapes.Pill)
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("songUnverified"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaikoUnverifiedMark(size = 20.dp)
        TaikoBody(stringResource(R.string.songStatusUnverified), fontSize = 13.sp)
    }
}

/** A read-only detail, which accessibility services see as a disabled field. */
@Composable
private fun SongDetail(tag: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) { disabled() }
    ) { content() }
}
