package com.example.taikoban

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.Download
import com.example.taikoban.data.ProofFiles
import com.example.taikoban.data.RemoteProfileEntity
import com.example.taikoban.data.RemoteScoreEntity
import com.example.taikoban.data.RoomSyncStore
import com.example.taikoban.data.RoomScoreStore
import com.example.taikoban.data.SavedScore
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Verification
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

    @Test
    fun afterDeletingTheAccountScoresWaitToBeSentAgainAndOthersDataGoes() = runBlocking {
        val sent = saved("sent", 1).copy(verification = Verification.VERIFIED, synced = true)
        val waiting = saved("waiting", 2)
        store.add(sent)
        store.add(waiting)
        database.remote().insertProfiles(listOf(RemoteProfileEntity("someone", "Kumo", "DON_CHAN", null, null, null)))

        database.scores().forgetServer()
        database.remote().deleteScores()
        database.remote().deleteProfiles()

        // Still on the device, unverified, and ready to go to a new account.
        assertEquals(
            listOf(sent.copy(verification = Verification.UNVERIFIED, synced = false), waiting),
            store.saved().first(),
        )
        assertEquals(emptyList<RemoteProfileEntity>(), database.remote().profiles().first())
    }

    private fun remoteScore(id: String, user: String, verification: String = "VERIFIED") = RemoteScoreEntity(
        id, user, "gurenge", "EXTREME", 500, 20, 0, 900000, 500, 3, 1f, "FULL_COMBO", null, null, "DRUM", 1, verification,
    )

    @Test
    fun aDownloadCountsOnlyWhatChangedOnThisDevice() = runBlocking {
        val sync = RoomSyncStore(database, ProofFiles(java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "proofs-count-test")))
        fun download(scores: List<RemoteScoreEntity>, profiles: List<RemoteProfileEntity>) =
            Download("me", scores, emptyList(), profiles)
        val kumo = RemoteProfileEntity("kumo", "Kumo", "DON_CHAN", null, null, null)

        // First time: two players' scores, one profile, and one of your own scores restored.
        val first = download(listOf(remoteScore("a", "kumo"), remoteScore("b", "kumo"), remoteScore("mine", "me")), listOf(kumo))
        assertEquals(4, sync.saveDownload(first))

        // The same again: nothing changed.
        assertEquals(0, sync.saveDownload(first))

        // One got unverified, one was deleted, your own was approved: three changes.
        val later = download(listOf(remoteScore("a", "kumo", "UNVERIFIED"), remoteScore("mine", "me", "PENDING")), listOf(kumo))
        assertEquals(3, sync.saveDownload(later))
    }
}
