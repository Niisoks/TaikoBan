package com.example.taikoban.ui.taiko

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TitleInset = 70.dp

/** A drum seen face on: coloured shell, ring of tacks, pale skin. */
fun Modifier.drumFace(): Modifier = drawBehind {
    val radius = size.minDimension / 2
    drawCircle(TaikoColors.Ink, radius)
    drawCircle(TaikoColors.Ka, radius * 0.90f)
    repeat(12) {
        val angle = it * 2 * PI / 12
        val tack = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * 0.79f)
        drawCircle(TaikoColors.Skin, radius * 0.065f, tack)
    }
    drawCircle(TaikoColors.Ink, radius * 0.69f)
    drawCircle(TaikoColors.Skin, radius * 0.60f)
}

/** A page's title banner: dark festival curtain with a drum for a back button. */
@Composable
fun TaikoHeader(
    title: String,
    backDescription: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val curtain = TaikoColors.Don.darker(0.55f)
    StatusBarColor(curtain)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(80.dp)
            .seigaihaPattern(curtain, TaikoColors.Don.darker(0.2f))
            .drawBehind {
                // Gold cord along the bottom, between two black lines.
                val line = 3.dp.toPx()
                drawRect(TaikoColors.Ink, Offset(0f, size.height - line * 4))
                drawRect(TaikoColors.Check, Offset(0f, size.height - line * 3))
                drawRect(TaikoColors.Ink, Offset(0f, size.height - line))
            }
            .padding(bottom = 12.dp)
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .size(58.dp)
                .clip(CircleShape)
                .drumFace()
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.ArrowBack, contentDescription = backDescription, tint = TaikoColors.Ink)
        }
        // Shrink to fit between the drum and the far edge. Kana and kanji are a full em wide, Latin about 0.64.
        val ems = title.sumOf { if (it.code >= 0x2E80) 1.0 else 0.64 }.toFloat().coerceAtLeast(1f)
        val titleSize = with(LocalDensity.current) {
            minOf(30.sp.toPx(), (maxWidth - TitleInset * 2).toPx() / ems).toSp()
        }
        TaikoLabel(
            title,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = TitleInset),
            fontSize = titleSize,
            outline = 7.dp,
            maxLines = 1,
        )
    }
}

/** Carries the banner's colour up into the status bar, and puts it back when the page goes away. */
@Composable
private fun StatusBarColor(color: Color) {
    val context = LocalContext.current
    DisposableEffect(context, color) {
        // No window in previews.
        val window = (context as? Activity)?.window
        val before = window?.statusBarColor
        window?.statusBarColor = color.toArgb()
        onDispose { before?.let { window.statusBarColor = it } }
    }
}

@Preview
@Composable
private fun TaikoHeaderPreview() {
    TaikoHeader("Submit Score", "Back", {})
}
