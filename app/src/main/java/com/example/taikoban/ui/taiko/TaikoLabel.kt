package com.example.taikoban.ui.taiko

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.ui.common.TaikoText

/**
 * Outlined game lettering. Wraps [TaikoText] so that the outline is in dp (the same on every screen
 * density), always lines up with the fill, and is announced once by TalkBack rather than twice.
 */
@Composable
fun TaikoLabel(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
    color: Color = Color.White,
    outlineColor: Color = TaikoColors.Ink,
    outline: Dp = 4.dp,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = Int.MAX_VALUE,
) {
    val outlinePx = with(LocalDensity.current) { outline.toPx() }
    Box(
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center,
    ) {
        TaikoText(
            text = text,
            color = color,
            fontSize = fontSize,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            // Both layers need the same style, and Material would otherwise restyle only the fill.
            style = TextStyle.Default,
            outlineSize = outlinePx,
            outlineColor = outlineColor,
        )
    }
}

/** Game lettering without an outline, for running text on a light surface. */
@Composable
fun TaikoBody(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    color: Color = TaikoColors.Ink,
    textAlign: TextAlign = TextAlign.Start,
) {
    Box(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.TopStart) {
        TaikoText(text, color = color, fontSize = fontSize, textAlign = textAlign, style = TextStyle.Default)
    }
}
