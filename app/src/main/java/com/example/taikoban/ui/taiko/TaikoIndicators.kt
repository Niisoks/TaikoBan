package com.example.taikoban.ui.taiko

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taikoban.R
import com.example.taikoban.objects.ScoreRank
import kotlin.math.ceil

/** Tag for a section holding a value read from a photo. */
@Composable
fun TaikoCheckTag(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(TaikoShapes.Pill)
            .background(TaikoColors.Check)
            .border(3.dp, TaikoColors.Ink, TaikoShapes.Pill)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        TaikoBody(stringResource(R.string.checkFromPhoto), fontSize = 12.sp)
    }
}

/** The small version of [TaikoCheckTag], for inside a row. */
@Composable
fun TaikoCheckDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(TaikoColors.Check)
            .border(2.dp, TaikoColors.Ink, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        TaikoBody("!", fontSize = 11.sp)
    }
}

/**
 * A "?" disc for anything an admin hasn't verified yet (a score or a song). TalkBack reads it as
 * "Unverified".
 */
@Composable
fun TaikoUnverifiedMark(modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val description = stringResource(R.string.unverified)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(TaikoColors.Stripe)
            .border(2.dp, TaikoColors.Ink, CircleShape)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // Sized off the disc, so it always fits whatever the system text size.
        TaikoLabel("?", fontSize = with(LocalDensity.current) { (size * 0.62f).toSp() }, outline = 2.5.dp)
    }
}

/** A puffy cloud speech bubble, for the app talking to the player. */
@Composable
fun TaikoBubble(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val puff = 12.dp.toPx()
                val line = 3.dp.toPx()
                val left = puff + line
                val top = puff + line
                val right = size.width - left
                val bottom = size.height - top
                // Puffs overlap well short of touching, which keeps the dents between them shallow.
                val across = ceil((right - left) / (puff * 1.5f)).toInt().coerceAtLeast(1)
                val down = ceil((bottom - top) / (puff * 1.5f)).toInt().coerceAtLeast(1)

                // The same shape twice: fattened in ink, then in colour on top, leaves just the outline.
                fun cloud(grow: Float, paint: Color) {
                    for (i in 0..across) {
                        val x = left + (right - left) * i / across
                        // Alternate big and small puffs, so it's a cloud rather than a stamp edge.
                        val r = if (i % 2 == 0) puff else puff * 0.82f
                        drawCircle(paint, r + grow, Offset(x, top))
                        drawCircle(paint, r + grow, Offset(x, bottom))
                    }
                    for (i in 1 until down) {
                        val y = top + (bottom - top) * i / down
                        drawCircle(paint, puff + grow, Offset(left, y))
                        drawCircle(paint, puff + grow, Offset(right, y))
                    }
                    drawRect(paint, Offset(left, top), Size(right - left, bottom - top))
                }
                cloud(line, TaikoColors.Ink)
                cloud(0f, color)
            }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

private const val GaugeSegments = 25
private const val GaugeClearSegment = 20

/** A segmented soul gauge that steps up past the clear line and turns rainbow when full. */
@Composable
fun TaikoGauge(percent: Int, modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(TaikoShapes.Inset)
            .background(TaikoColors.Ink)
            .padding(5.dp)
    ) {
        val gap = 2.dp.toPx()
        val width = (size.width - gap * (GaugeSegments - 1)) / GaugeSegments
        val lit = percent.coerceIn(0, 100) * GaugeSegments / 100
        for (i in 0 until GaugeSegments) {
            val pastClear = i >= GaugeClearSegment
            val base = if (pastClear) TaikoColors.Check else TaikoColors.Don
            val color = when {
                percent >= 100 -> Color.hsv(i * 300f / GaugeSegments, 0.65f, 1f)
                i < lit -> base
                else -> base.darker(0.7f)
            }
            val top = if (pastClear) 0f else size.height * 0.35f
            drawRoundRect(color, Offset(i * (width + gap), top), Size(width, size.height - top), CornerRadius(gap))
        }
    }
}

/** A score rank as a tilted stamp: its kanji in the rank's colour. */
@Composable
fun TaikoRankBadge(rank: ScoreRank, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val (kanji, color) = when (rank) {
        ScoreRank.IKI_WHITE -> "粋" to Color.White
        ScoreRank.IKI_BRONZE -> "粋" to Color(0xFFE08A55)
        ScoreRank.IKI_SILVER -> "粋" to Color(0xFFA9B8E8)
        ScoreRank.MIYABI_GOLD -> "雅" to Color(0xFFFFD34D)
        ScoreRank.MIYABI_PINK -> "雅" to Color(0xFFFF8DB8)
        ScoreRank.MIYABI_PURPLE -> "雅" to Color(0xFFB98AF0)
        ScoreRank.KIWAMI -> "極" to Color(0xFF7DF0D0)
    }
    Box(
        modifier
            .rotate(-8f)
            .size(size)
            .taikoFrame(color.darker(0.45f), TaikoShapes.Control)
            .padding(5.dp)
            .border(2.dp, color, TaikoShapes.Inset)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        // Sized off the stamp rather than the system text size, so the kanji always fits inside it.
        val kanjiSize = with(LocalDensity.current) { (size * 0.46f).toSp() }
        TaikoLabel(kanji, color = color, fontSize = kanjiSize, outline = if (size < 48.dp) 3.dp else 4.dp)
    }
}

@Preview
@Composable
private fun TaikoIndicatorsPreview() {
    Column(Modifier.background(TaikoColors.Orange).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TaikoCheckTag()
        TaikoBubble { TaikoBody("Pick a song") }
        TaikoGauge(64)
        TaikoGauge(100)
        TaikoRankBadge(ScoreRank.MIYABI_PINK)
    }
}
