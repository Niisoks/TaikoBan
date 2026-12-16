package com.example.taikoban.ui.mochi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.ui.taiko.darker

private const val ARTBOARD = 512f
private const val BODY = "M256,78 C376,78 458,176 458,292 C458,398 374,450 256,450 C138,450 54,398 54,292 C54,176 136,78 256,78Z"

// With a hat on it shrinks and drops a little, so both fit in a circle.
private const val HATTED_SCALE = 0.9f
private val HattedCentre = Offset(256f, 284f)
private val HattedPivot = Offset(256f, 246f)
private const val BARE_LIFT = -8f

val MochiColour.color: Color get() = Color(argb)

private val MochiColour.blush: Color
    get() = when (this) {
        // The usual pink doesn't show on these.
        MochiColour.TOMATO, MochiColour.RASPBERRY, MochiColour.CANDY -> Color(0xFFFFA3B5)
        else -> Color(0xFFFF7896)
    }.copy(alpha = 0.7f)

/** A mochi dressed as [look], filling a square that's safe to clip to a circle. */
@Composable
fun Mochi(look: MochiLook, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val unit = size.minDimension / ARTBOARD
        withTransform({
            scale(unit, unit, Offset.Zero)
            if (look.hat == MochiHat.NONE) {
                translate(0f, BARE_LIFT)
            } else {
                translate(HattedCentre.x, HattedCentre.y)
                scale(HATTED_SCALE, HATTED_SCALE, Offset.Zero)
                translate(-HattedPivot.x, -HattedPivot.y)
            }
        }) {
            fill(BODY, look.colour.color)
            line(BODY, 14f, look.colour.color.darker(0.5f))
            for (x in listOf(114f, 398f)) oval(x, 350f, 32f, 19f, look.colour.blush)
            paintFace(look.face)
            paintHat(look.hat)
        }
    }
}

@Preview
@Composable
private fun MochiPreview() {
    Column {
        MochiFace.values().toList().chunked(5).forEach { faces ->
            Row { faces.forEach { Mochi(MochiLook(face = it), Modifier.size(72.dp)) } }
        }
        MochiHat.values().toList().chunked(3).forEach { hats ->
            Row { hats.forEach { Mochi(MochiLook(hat = it), Modifier.size(120.dp)) } }
        }
    }
}
