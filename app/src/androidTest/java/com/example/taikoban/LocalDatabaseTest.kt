package com.example.taikoban

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.RoomScoreStore
import com.example.taikoban.data.SavedScore
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The real database, but in memory, so the device's own scores aren't touched. */
class LocalDatabaseTest {
    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LocalDatabase::class.java
    ).build()
    private val store = RoomScoreStore(database.scores())

    private fun saved(id: String, at: Long) = SavedScore(
        id, "gurenge",
        Score(812, 24, 0, 1_004_320, 836, 57, 0.75f, PassStatus.FULL_COMBO, DifficultyLevel.EXTREME, ScoreRank.KIWAMI, 1_230),
        PeripheralType.DRUM, at,
    )

    @After
    fun close() = database.close()

    @Test
    fun scoresComeBackOldestFirstAndExactlyAsSaved() = runBlocking {
        store.add(saved("newer", 2))
        store.add(saved("older", 1))
        assertEquals(listOf(saved("older", 1), saved("newer", 2)), store.saved().first())
    }

    @Test
    fun savingTheSameIdTwiceKeepsTheFirst() = runBlocking {
        store.add(saved("a", 1))
        store.add(saved("a", 99))
        assertEquals(listOf(saved("a", 1)), store.saved().first())
    }
}
