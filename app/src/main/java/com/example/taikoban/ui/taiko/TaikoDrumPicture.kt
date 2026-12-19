package com.example.taikoban.ui.taiko

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.ui.mochi.oval
import com.example.taikoban.ui.mochi.paintFace

// The face is painted for the mochi's 512 artboard: the standard one spans x 135..377, y 258..340.
private const val FACE_WIDTH = 242f
private val FaceCentre = Offset(256f, 299f)
private val Blush = Color(0xFFFF7896).copy(alpha = 0.7f)

/**
 * The picture players get until they pick a mochi: a taiko drum, the same drum as the buttons, with the
 * standard mochi face on its skin. Fills a square.
 */
@Composable
fun TaikoDrumPicture(modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val radius = size.minDimension / 2
        drawDrum(TaikoColors.Don)
        // The face is a little under the width of the skin (which is 60% of the radius either side).
        val unit = radius * 0.96f / FACE_WIDTH
        withTransform({
            translate(center.x, center.y)
            scale(unit, unit, Offset.Zero)
            translate(-FaceCentre.x, -FaceCentre.y)
        }) {
            for (x in listOf(150f, 362f)) oval(x, 346f, 26f, 15f, Blush)
            paintFace(MochiFace.HAPPY)
        }
    }
}
