package com.example.taikoban.data

import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.User
import kotlinx.coroutines.flow.Flow

/**
 * A score the player submitted. [id] is made on the device when it's submitted, so sending the same
 * score twice (say, to a server after a dropped connection) can't make a duplicate.
 */
data class SavedScore(
    val id: String,
    val songUid: String,
    val score: Score,
    val peripheral: PeripheralType,
    /** Epoch milliseconds. */
    val submittedAt: Long,
) {
    fun toEntry(owner: User) = ScoreBoardEntry(score, owner, peripheral, submittedAt)
}

/** Somewhere the player's own scores are kept. The device's copy is the one the app shows. */
interface ScoreStore {
    /** Everything saved, oldest first, and again whenever that changes. */
    fun saved(): Flow<List<SavedScore>>

    /** Saves [score]. Saving an id that's already there does nothing. */
    suspend fun add(score: SavedScore)
}
