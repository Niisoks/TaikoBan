package com.example.taikoban.ui.taiko

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.taikoban.R
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Genre.Companion.getColor

/*
 * The look, in short:
 *  - bright festival ground with a traditional pattern behind everything
 *  - heavy black frames around saturated colour, white in the middle (like the song list's cards)
 *  - titles on tabs that rise out of their panel, always in outlined game lettering
 *  - tallies on striped rows, coloured label left and fat outlined digits right
 *  - the chosen thing glows yellow and the rest step back
 *  - drum hardware (skins, tacks) on the things you hit
 */

/** The colours every Taiko element draws from. Panel colours are the app's genre colours. */
object TaikoColors {
    val Orange = Genre.NAMCO_ORIGINAL.getColor()
    val Amber = Genre.ANIME.getColor()
    val Teal = Genre.POP.getColor()
    val Green = Genre.VARIETY.getColor()
    val Gold = Genre.CLASSICAL.getColor()
    val Purple = Genre.GAME_MUSIC.getColor()

    /** A hit on the skin. */
    val Don = Color(0xFFE8452C)

    /** A hit on the rim. */
    val Ka = Color(0xFF3DB4C8)

    val Skin = Color(0xFFFFF4DE)
    val Ink = Color(0xFF15110F)
    val Muted = Color(0xFF6B625C)
    val Disabled = Color(0xFFA59D98)

    val Stripe = Color(0xFFD9D5E2)
    val StripeLight = Color(0xFFEEEBF3)

    /** The ring around whatever is selected. */
    val Glow = Color(0xFFFFEB3B)

    /** Anything filled in from a photo that still needs checking. */
    val Check = Color(0xFFFFD83D)
    val CheckStripe = Color(0xFFFFE48A)
    val CheckStripeLight = Color(0xFFFFF4C6)
    val Error = Color(0xFFD13116)

    val Good = Color(0xFFFFB21C)
    val Ok = Color.White
    val Bad = Color(0xFF4AA3FF)
    val Roll = Color(0xFFFFE14D)
    val Combo = Color(0xFFFF7A3D)
}

object TaikoShapes {
    val Panel = RoundedCornerShape(16.dp)
    val TabbedPanel = RoundedCornerShape(topStart = 0.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    val Tab = RoundedCornerShape(topStart = 14.dp, topEnd = 22.dp)
    val Inset = RoundedCornerShape(10.dp)
    val Control = RoundedCornerShape(12.dp)

    /** A [Control] plus the width of the glow around it. */
    val ControlGlow = RoundedCornerShape(16.dp)
    val Pill = RoundedCornerShape(50)
}

val TaikoFont = FontFamily(Font(R.font.taikonotatujinofficial))

internal fun Color.lighter(amount: Float) = lerp(this, Color.White, amount)
internal fun Color.darker(amount: Float) = lerp(this, Color.Black, amount)
