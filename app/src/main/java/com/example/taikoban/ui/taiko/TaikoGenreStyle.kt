package com.example.taikoban.ui.taiko

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getColor

// Each genre has its own traditional pattern, used for its page background, tab, sign and cards.

private const val FadeMillis = 450

/** How far down a [TaikoGenreFade] stays solid, as a fraction of its height. */
private const val FadeSolidTo = 0.75f

private fun Genre.wagara(): Wagara = when (this) {
    Genre.POP -> Wagara.KANOKO
    Genre.ANIME -> Wagara.ASANOHA
    Genre.VOCALOID_MUSIC -> Wagara.SHIPPO
    Genre.VARIETY -> Wagara.ICHIMATSU
    Genre.CLASSICAL -> Wagara.SEIGAIHA
    Genre.GAME_MUSIC -> Wagara.YAGASURI
    Genre.NAMCO_ORIGINAL -> Wagara.UROKO
}

/** The genre's pattern at full strength, for things that are that genre (tabs, signs, cards). */
fun Modifier.genreSurface(genre: Genre): Modifier {
    val color = genre.getColor()
    return wagara(genre.wagara(), ground = color, mark = color.lighter(0.22f), scale = 0.55f)
}

/** The genre's pattern softened, so that cards stand out from it as a page background. */
fun Modifier.genreGround(genre: Genre): Modifier = genreGround(genre, fadeFrom = null)

private fun Modifier.genreGround(genre: Genre, fadeFrom: Float?): Modifier {
    val color = genre.getColor()
    return wagara(genre.wagara(), ground = color.lighter(0.38f), mark = color.lighter(0.12f), fadeFrom = fadeFrom)
}

/** A whole page of [genre]'s pattern, which cross-fades when the genre changes. */
@Composable
fun TaikoGenreBackground(genre: Genre, modifier: Modifier = Modifier) {
    Crossfade(targetState = genre, modifier = modifier, animationSpec = tween(FadeMillis), label = "genreBackground") {
        Box(
            Modifier
                .fillMaxSize()
                .testTag("background_$it")
                .genreGround(it)
        )
    }
}

/**
 * The top [height] of a [TaikoGenreBackground], laid back over whatever scrolls beneath it and fading
 * out downwards, so content dissolves into the pattern as it slides under a banner. Takes no touches.
 */
@Composable
fun TaikoGenreFade(genre: Genre, height: Dp, modifier: Modifier = Modifier) {
    Crossfade(
        targetState = genre,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clearAndSetSemantics {},
        animationSpec = tween(FadeMillis),
        label = "genreFade",
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .genreGround(it, fadeFrom = FadeSolidTo)
        )
    }
}

@Preview
@Composable
private fun TaikoGenreStylePreview() {
    Column(Modifier.background(Color.White)) {
        Genre.values().forEach {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .genreGround(it)
            )
        }
    }
}
