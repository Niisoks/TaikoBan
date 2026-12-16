package com.example.taikoban

import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.ocr.DotCount
import com.example.taikoban.ocr.combineStars
import com.example.taikoban.ocr.parseStarNumber
import com.example.taikoban.ocr.splitSubtitle
import com.example.taikoban.ocr.splitTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectTextTest {

    @Test
    fun starNumbersAreOneToTen() {
        assertEquals(7, parseStarNumber("★ 7"))
        assertEquals(10, parseStarNumber("*10"))
        assertEquals(4, parseStarNumber("4"))
        assertNull(parseStarNumber("★"))
        assertNull(parseStarNumber("11"))
        assertNull(parseStarNumber("0"))
        assertNull(parseStarNumber(null))
    }

    @Test
    fun sharpDotsWinBlurryOnesLoseToTheNumber() {
        val dots = mapOf(
            DifficultyLevel.EASY to DotCount(6, sharp = true),
            DifficultyLevel.HARD to DotCount(5, sharp = false),
            DifficultyLevel.EXTREME to DotCount(8, sharp = false),
        )
        // Clean shot: the digit reader's 9 loses to six sharp dots. Blurry: the number wins if read.
        val numbers = mapOf(DifficultyLevel.EASY to 9, DifficultyLevel.HARD to null, DifficultyLevel.EXTREME to 10)
        assertEquals(
            mapOf(DifficultyLevel.EASY to 6, DifficultyLevel.HARD to 5, DifficultyLevel.EXTREME to 10),
            combineStars(dots, numbers),
        )
    }

    @Test
    fun englishCabinetsHaveTheJapaneseTitleAbove() {
        assertEquals("Taiko no March" to "太鼓のマーチ", splitTitles("Taiko no March", "太鼓のマーチ"))
        // The small line only counts if it's Japanese.
        assertEquals("No Gravity" to null, splitTitles("No Gravity", "1P"))
        // Japanese cabinets: the main line is the Japanese title.
        assertEquals(null to "ハロー!どんちゃん", splitTitles("ハロー!どんちゃん", null))
        // Mixed titles stay English.
        assertEquals("YouTube Theme Song" to "YouTubeテーマソング", splitTitles("YouTube Theme Song", "YouTubeテーマソング"))
        assertEquals(null to null, splitTitles(null, null))
    }

    @Test
    fun fromLinesAreTheSeriesAnythingElseTheArtist() {
        assertEquals(null to "Klonoa", splitSubtitle("From \" Klonoa \""))
        assertEquals(null to "Klonoa", splitSubtitle("From Klonoa"))
        assertEquals(null to "Kirby's Return to Dream Land", splitSubtitle("From \" Kirby's Return to Dream Land \""))
        assertEquals(null to "とある科学の超電磁砲", splitSubtitle("「とある科学の超電磁砲」より"))
        assertEquals("Jun Kuroda" to null, splitSubtitle("Jun Kuroda"))
        assertEquals(null to null, splitSubtitle("  "))
    }
}
