package com.example.taikoban.ui.mochi

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.taikoban.objects.MochiFace

private val Mouth = Color(0xFF7C2232)
private val Tongue = Color(0xFFFF8C9C)
private val Star = Color(0xFFFFF36B)
private val Heart = Color(0xFFFF2E74)
private val Tear = Color(0xFF7FDCFF)

// Low and wide under a big forehead, which is most of what makes it cute.
private const val LEFT = 160f
private const val RIGHT = 352f
private const val EYE_Y = 290f

internal fun DrawScope.paintFace(face: MochiFace) {
    when (face) {
        MochiFace.HAPPY -> {
            eyes()
            smile()
        }

        MochiFace.LAUGHING -> {
            line("M136,268 L178,290 L136,312", 17f)
            line("M376,268 L334,290 L376,312", 17f)
            openSmile()
        }

        MochiFace.WINK -> {
            eye(LEFT)
            line("M324,296 Q352,260 380,296", 17f)
            fill("M260,338 C254,390 310,390 298,326Z", Tongue)
            smile()
        }

        MochiFace.STARSTRUCK -> {
            for (x in listOf(LEFT, RIGHT)) {
                val star = "M$x,246 L${x + 12},275 L${x + 42},276 L${x + 19},296 L${x + 27},326 L$x,309 " +
                    "L${x - 27},326 L${x - 19},296 L${x - 42},276 L${x - 12},275Z"
                inked(star, Star, 8f)
            }
            openSmile()
        }

        MochiFace.LOVE -> {
            for (x in listOf(LEFT, RIGHT)) {
                val heart = "M$x,326 C${x - 64},286 ${x - 40},234 $x,268 C${x + 40},234 ${x + 64},286 $x,326Z"
                inked(heart, Heart, 8f)
            }
            openSmile()
        }

        MochiFace.DETERMINED -> {
            eyes(ry = 27f, y = EYE_Y + 4)
            line("M130,230 L192,244")
            line("M382,230 L320,244")
            inked("M212,320 Q256,330 300,316 C298,372 218,374 212,320Z", Color.White, 11f)
        }

        MochiFace.ANGRY -> {
            eyes(rx = 24f, ry = 24f, y = EYE_Y + 8)
            line("M128,226 L196,256", 17f)
            line("M384,226 L316,256", 17f)
            line("M222,354 Q256,310 290,354", 16f) // a pout
        }

        MochiFace.CRYING -> {
            eyes(rx = 27f, ry = 34f)
            line("M132,240 Q164,240 188,220", 12f)
            line("M380,240 Q348,240 324,220", 12f)
            fill("M122,314 C76,384 156,398 134,322Z", Tear)
            fill("M390,314 C436,384 356,398 378,322Z", Tear)
            fill("M218,360 C214,308 298,308 294,360 Q256,346 218,360Z", Mouth)
        }

        MochiFace.SURPRISED -> {
            eyes(rx = 28f, ry = 36f)
            oval(256f, 346f, 24f, 31f, Mouth)
        }

        MochiFace.SLEEPY -> {
            line("M132,290 Q160,318 188,290", 16f)
            line("M324,290 Q352,318 380,290", 16f)
            oval(256f, 344f, 17f, 14f, Mouth)
        }
    }
}

private fun DrawScope.eye(x: Float, rx: Float = 25f, ry: Float = 32f, y: Float = EYE_Y) {
    oval(x, y, rx, ry)
    oval(x + 8, y - 11, 10f, 11f, Color.White)
}

private fun DrawScope.eyes(rx: Float = 25f, ry: Float = 32f, y: Float = EYE_Y) {
    eye(LEFT, rx, ry, y)
    eye(RIGHT, rx, ry, y)
}

private fun DrawScope.smile() {
    line("M220,316 Q256,360 292,316")
}

private fun DrawScope.openSmile() {
    fill("M206,312 Q256,322 306,312 C306,398 206,398 206,312Z", Mouth)
    oval(256f, 359f, 22f, 12f, Tongue)
}
