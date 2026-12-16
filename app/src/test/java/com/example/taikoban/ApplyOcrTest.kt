package com.example.taikoban

import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.Reading
import com.example.taikoban.ocr.ScreenInfo
import com.example.taikoban.viewModels.PhotoDetail
import com.example.taikoban.viewModels.PhotoStatus
import com.example.taikoban.viewModels.SubmitScoreViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplyOcrTest {

    private fun recognised(vararg readings: Pair<OcrField, Reading>) =
        OcrResult.Recognised("nijiiro", "Arcade", 200, mapOf(*readings))

    private val withUra = Song("a", "With Ura", "裏あり", Difficulty(1, 2, 3, 4, 5), "", "", Genre.POP)
    private val noUra = Song("b", "No Ura", "裏なし", Difficulty(1, 2, 3, 4, null), "", "", Genre.POP)
    private val songs = listOf(withUra, noUra)
    private val fullScreen = ScreenInfo(PassStatus.FULL_COMBO, DifficultyLevel.EXTRA_EXTREME, 100,
        ScoreRank.KIWAMI, 2030, "裏あり")

    private fun screen(info: ScreenInfo) = recognised().copy(screen = info)

    @Test
    fun screenInfoFillsTheRestOfTheForm() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(fullScreen), songs)
        assertEquals(withUra, vm.form.song)
        assertEquals(DifficultyLevel.EXTRA_EXTREME, vm.form.difficulty)
        assertEquals(PassStatus.FULL_COMBO, vm.form.passStatus)
        assertEquals("100", vm.form.gauge)
        assertEquals(ScoreRank.KIWAMI, vm.form.scoreRank)
        assertEquals(2030, vm.form.bestScoreIncrease)
        assertEquals(PhotoDetail.values().toSet(), vm.detailsFromPhoto)
    }

    @Test
    fun secondPhotoClearsUneditedDetailsButKeepsCorrections() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(fullScreen), songs)
        vm.selectCrown(PassStatus.PASS)
        vm.applyOcr(screen(ScreenInfo()), songs)
        assertEquals(PassStatus.PASS, vm.form.passStatus)
        assertEquals(null, vm.form.song)
        assertEquals(null, vm.form.difficulty)
        assertEquals("", vm.form.gauge)
        assertEquals(null, vm.form.scoreRank)
    }

    @Test
    fun difficultyReadBeforeASongIsPickedSurvivesPickingIt() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(ScreenInfo(difficulty = DifficultyLevel.EXTRA_EXTREME)), songs)
        vm.selectSong(withUra)
        assertEquals(DifficultyLevel.EXTRA_EXTREME, vm.form.difficulty)
        vm.clearSong()
        assertEquals(DifficultyLevel.EXTRA_EXTREME, vm.form.difficulty)
        vm.selectSong(noUra)
        assertEquals(null, vm.form.difficulty)
    }

    @Test
    fun difficultyTheSongDoesNotHaveIsNotFilled() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(fullScreen.copy(title = "裏なし")), songs)
        assertEquals(noUra, vm.form.song)
        assertEquals(null, vm.form.difficulty)
    }

    @Test
    fun sharedTitleIsLeftToThePlayer() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(fullScreen), songs + withUra.copy(uid = "c"))
        assertEquals(null, vm.form.song)
    }

    @Test
    fun editingPointsDropsRankAndNewBest() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(screen(fullScreen), songs)
        vm.setNumber(OcrField.POINTS, "900000")
        assertEquals(null, vm.form.scoreRank)
        assertEquals(null, vm.form.bestScoreIncrease)
    }

    @Test
    fun gaugeOnlyTakesPercentages() {
        val vm = SubmitScoreViewModel()
        vm.setGauge("78")
        vm.setGauge("780")
        assertEquals("78", vm.form.gauge)
    }

    @Test
    fun onlyConfidentReadingsAreFilled() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(
            recognised(
                OcrField.POINTS to Reading(1005750, 0.4, true),
                OcrField.GOOD to Reading(745, 0.3, true),
                OcrField.COMBO to Reading(76, -2.0, false), // damaged: must not be used
            )
        )
        assertEquals("1005750", vm.form.points)
        assertEquals("745", vm.form.good)
        assertEquals("", vm.form.combo)
        assertEquals(setOf(OcrField.POINTS, OcrField.GOOD), vm.fromPhoto)
        assertEquals(2, (vm.photoStatus as PhotoStatus.Done).filled)
    }

    @Test
    fun partialReadKeepsWhatThePlayerTyped() {
        val vm = SubmitScoreViewModel()
        vm.setNumber(OcrField.COMBO, "500")
        vm.applyOcr(recognised(OcrField.GOOD to Reading(745, 0.3, true), OcrField.COMBO to Reading(null, -3.0, false)))
        assertEquals("500", vm.form.combo)
        assertEquals("745", vm.form.good)
    }

    @Test
    fun editingAFieldClearsItsPhotoHighlight() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(recognised(OcrField.GOOD to Reading(745, 0.3, true), OcrField.OK to Reading(0, 0.4, true)))
        vm.setNumber(OcrField.GOOD, "746")
        assertEquals(setOf(OcrField.OK), vm.fromPhoto)
    }

    @Test
    fun secondPhotoClearsUneditedValuesFromTheFirst() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(recognised(OcrField.POINTS to Reading(1002260, 0.3, true), OcrField.GOOD to Reading(686, 0.3, true),
            OcrField.COMBO to Reading(686, 0.3, true)))
        vm.setNumber(OcrField.COMBO, "700") // player corrected this one: keep it
        // Second photo can't read points/good.
        vm.applyOcr(recognised(OcrField.POINTS to Reading(null, -1.0, false), OcrField.GOOD to Reading(79, -2.0, false),
            OcrField.DRUM_ROLL to Reading(59, 0.3, true)))
        assertEquals("", vm.form.points)
        assertEquals("", vm.form.good)
        assertEquals("700", vm.form.combo)
        assertEquals("59", vm.form.drumRoll)
        assertEquals(setOf(OcrField.DRUM_ROLL), vm.fromPhoto)
    }

    @Test
    fun unrecognisedPhotoClearsOnlyStalePhotoValues() {
        val vm = SubmitScoreViewModel()
        vm.applyOcr(recognised(OcrField.GOOD to Reading(686, 0.3, true)))
        vm.setNumber(OcrField.POINTS, "123")
        vm.applyOcr(OcrResult.NotRecognised(bestInliers = 5))
        assertEquals("123", vm.form.points)
        assertEquals("", vm.form.good)
    }

    @Test
    fun unrecognisedPhotoChangesNothing() {
        val vm = SubmitScoreViewModel()
        vm.setNumber(OcrField.POINTS, "123")
        vm.applyOcr(OcrResult.NotRecognised(bestInliers = 5))
        assertEquals("123", vm.form.points)
        assertTrue(vm.fromPhoto.isEmpty())
        assertEquals(0, (vm.photoStatus as PhotoStatus.Done).filled)
    }
}
