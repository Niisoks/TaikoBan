package com.example.taikoban.viewModels

import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.User
import com.example.taikoban.objects.Verification
import com.example.taikoban.objects.ratingFor
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Placeholder plays until there's a backend. Seeded, and every play adds up (notes, combo, crown, rank). */
internal class TestScores(private val random: Random = Random(SEED), private val now: Long = System.currentTimeMillis()) {

    private val players = listOf(
        "DonDaisuki", "KatsuKing", "RollMaster", "Mochi", "BachiBreaker", "Hikaru", "odaiko_99", "Sakura",
        "NoBads", "TsuzumiFan", "Ren", "MatsuriMax", "kyu_to_dan", "Wadaiko", "Yuki", "FestivalFox",
    ).mapIndexed { i, name -> User("player$i", name, null) }

    fun playsFor(song: Song): List<ScoreBoardEntry> =
        DifficultyLevel.values()
            .filter { song.difficultyRating.ratingFor(it) != null }
            .flatMap { level ->
                val notes = baseNotes(level) + random.nextInt(0, 120)
                players.shuffled(random).take(random.nextInt(4, 13)).flatMap { player ->
                    List(random.nextInt(1, 3)) { play(player, level, notes) }
                }
            }

    private fun play(player: User, level: DifficultyLevel, notes: Int): ScoreBoardEntry {
        val roll = random.nextInt(100)
        val crown = when {
            roll < 2 -> PassStatus.DONDER_FULL_COMBO
            roll < 14 -> PassStatus.FULL_COMBO
            roll < 80 -> PassStatus.PASS
            else -> PassStatus.FAIL
        }
        val bad = when (crown) {
            PassStatus.DONDER_FULL_COMBO, PassStatus.FULL_COMBO -> 0
            PassStatus.PASS -> random.nextInt(1, notes / 10)
            PassStatus.FAIL -> random.nextInt(notes / 5, notes / 2)
        }
        val ok = if (crown == PassStatus.DONDER_FULL_COMBO) 0 else random.nextInt(1, notes / 5)
        val good = notes - ok - bad
        val drumRoll = random.nextInt(0, 180)
        val points = ((2L * good + ok) * 500_000 / notes / 10 * 10).toInt() + drumRoll * 100
        // At least one miss has to break the combo, and the longest run can't be shorter than the gaps allow.
        val combo = if (bad == 0) notes else random.nextInt((notes - bad) / (bad + 1), notes - bad) + 1
        val gauge = when (crown) {
            PassStatus.DONDER_FULL_COMBO, PassStatus.FULL_COMBO -> 100
            PassStatus.PASS -> random.nextInt(40, 51) * 2
            PassStatus.FAIL -> random.nextInt(5, 30) * 2
        }
        val score = Score(
            good = good,
            ok = ok,
            bad = bad,
            points = points,
            combo = combo,
            drumRoll = drumRoll,
            tamaashiGauge = gauge / 100f,
            passStatus = crown,
            difficultyLevel = level,
            scoreRank = rankFor(points),
        )
        val controller = when (random.nextInt(10)) {
            in 0..4 -> PeripheralType.DRUM
            in 5..6 -> PeripheralType.TOUCH_SCREEN
            in 7..8 -> PeripheralType.CONTROLLER_KEYBOARD
            else -> PeripheralType.UNKNOWN
        }
        val age = TimeUnit.MINUTES.toMillis(random.nextLong(1, TimeUnit.DAYS.toMinutes(120)))
        // Worked out from the play rather than drawn from random, so every other score stays the same.
        val verification = if ((points / 10 + drumRoll) % 4 == 0) Verification.UNVERIFIED else Verification.VERIFIED
        return ScoreBoardEntry(score, player, controller, now - age, verification)
    }

    private fun baseNotes(level: DifficultyLevel) = when (level) {
        DifficultyLevel.EASY -> 120
        DifficultyLevel.MEDIUM -> 200
        DifficultyLevel.HARD -> 340
        DifficultyLevel.EXTREME -> 620
        DifficultyLevel.EXTRA_EXTREME -> 820
    }

    // Only for making plausible test data. Real ranks are read off the photo.
    private fun rankFor(points: Int): ScoreRank? = when {
        points >= 1_000_000 -> ScoreRank.KIWAMI
        points >= 950_000 -> ScoreRank.MIYABI_PURPLE
        points >= 900_000 -> ScoreRank.MIYABI_PINK
        points >= 800_000 -> ScoreRank.MIYABI_GOLD
        points >= 700_000 -> ScoreRank.IKI_SILVER
        points >= 600_000 -> ScoreRank.IKI_BRONZE
        points >= 500_000 -> ScoreRank.IKI_WHITE
        else -> null
    }

    private companion object {
        const val SEED = 2020
    }
}
