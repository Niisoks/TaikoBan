package com.example.taikoban.ui.mochi

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.taikoban.objects.MochiHat

private val Felt = Color(0xFF3B3442)
private val Ribbon = Color(0xFFE0B030)
private val Cap = Color(0xFF2FB3C9)
private val Peak = Color(0xFF1B7B8C)
private val Yellow = Color(0xFFFFE03D)
private val Green = Color(0xFF8CC63F)
private val Pink = Color(0xFFFF63C3)
private val Gold = Color(0xFFFFD23D)
private val Gem = Color(0xFF9B6FC0)
private val Festival = Color(0xFFF05A28)

private val TiltAround = Offset(256f, 270f)

internal fun DrawScope.paintHat(hat: MochiHat) {
    when (hat) {
        MochiHat.NONE -> Unit
        MochiHat.TOP_HAT -> tilted { topHat() }
        MochiHat.STAR_CAP -> tilted { starCap() }
        MochiHat.PARTY_HAT -> tilted { partyHat() }
        MochiHat.PIXEL_CROWN -> tilted { pixelCrown() }
        MochiHat.FESTIVAL_BAND -> festivalBand()
    }
}

/** Perched to one side, so the face stays clear. */
private fun DrawScope.tilted(hat: DrawScope.() -> Unit) {
    withTransform({ rotate(14f, TiltAround) }, hat)
}

private fun DrawScope.topHat() {
    inked("M200,88 L194,4 Q256,-14 318,4 L312,88Z", Felt)
    fill("M204,54 L308,54 L307,78 L205,78Z", Ribbon)
    inked("M166,84 Q256,104 346,84 Q368,114 336,118 Q256,134 176,118 Q144,114 166,84Z", Felt)
}

private fun DrawScope.starCap() {
    inked("M308,100 C368,88 408,102 414,126 C376,136 336,134 300,128Z", Peak)
    inked("M152,128 C148,6 364,6 360,128 Q256,108 152,128Z", Cap)
    fill("M256,48 L266,68 L288,71 L272,86 L276,108 L256,98 L236,108 L240,86 L224,71 L246,68Z", Yellow)
}

private fun DrawScope.partyHat() {
    inked("M256,6 L190,114 Q256,138 322,114Z", Green)
    fill("M222,66 Q256,78 290,66 L306,92 Q256,110 206,92Z", Pink)
    oval(256f, 8f, 26f, 26f)
    oval(256f, 8f, 15f, 15f, Yellow)
}

private fun DrawScope.pixelCrown() {
    inked(
        "M184,112 L184,32 L208,32 L208,56 L232,56 L232,32 L244,32 L244,8 L268,8 L268,32 L280,32 " +
            "L280,56 L304,56 L304,32 L328,32 L328,112Z",
        Gold,
    )
    fill("M244,72 h24 v24 h-24Z", Gem)
}

private fun DrawScope.festivalBand() {
    inked("M368,124 C370,70 400,44 424,50 C438,82 424,114 390,138Z", Color.White)
    inked("M386,138 C416,104 454,104 466,124 C458,154 426,164 392,158Z", Festival)
    inked("M96,176 C160,76 352,76 416,176 L398,206 C326,124 186,124 114,206Z", Color.White)
    oval(256f, 122f, 15f, 15f, Festival)
}
