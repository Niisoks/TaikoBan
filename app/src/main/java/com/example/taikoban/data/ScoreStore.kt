package com.example.taikoban.data

import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.User
import com.example.taikoban.objects.Verification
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
    val verification: Verification = Verification.UNVERIFIED,
    /** The proof photo on this device, waiting to be sent with the score. Gone once it's sent. */
    val proofPath: String? = null,
    /** Whether the server has the score. */
    val synced: Boolean = false,
) {
    fun toEntry(owner: User) = ScoreBoardEntry(score, owner, peripheral, submittedAt, verification, id.takeIf { synced })
}

/** Somewhere the player's own scores are kept. The device's copy is the one the app shows. */
interface ScoreStore {
    /** Everything saved, oldest first, and again whenever that changes. */
    fun saved(): Flow<List<SavedScore>>

    /** Saves [score]. Saving an id that's already there does nothing. */
    suspend fun add(score: SavedScore)
}

/** Somewhere the songs players added are kept. The built-in ones aren't stored. */
interface SongStore {
    /** Everything saved, oldest first, and again whenever that changes. */
    fun saved(): Flow<List<Song>>

    /** Saves [song]. Saving an id that's already there does nothing. */
    suspend fun add(song: Song)
}
