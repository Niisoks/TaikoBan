package com.example.taikoban

import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.BackendException
import com.example.taikoban.data.Download
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.ScoreEntity
import com.example.taikoban.data.SessionStore
import com.example.taikoban.data.SongEntity
import com.example.taikoban.data.SupabaseApi
import com.example.taikoban.data.SyncEvent
import com.example.taikoban.data.SyncOutcome
import com.example.taikoban.data.SyncStatus
import com.example.taikoban.data.SyncRepository
import com.example.taikoban.data.SyncStore
import com.example.taikoban.data.formatTime
import com.example.taikoban.data.parseTime
import com.example.taikoban.data.toRemoteProfile
import com.example.taikoban.data.toRemoteScore
import com.example.taikoban.data.toRow
import com.example.taikoban.data.toUser
import com.example.taikoban.data.RemoteBoard
import com.example.taikoban.data.RemotePlay
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.User
import com.example.taikoban.objects.Verification
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class SyncTest {

    private class FakeApi : SupabaseApi("https://example.invalid", "sb_publishable_test") {
        /** Table and id of everything sent, in order. */
        val sent = mutableListOf<Pair<String, String>>()
        val rows = mutableListOf<JSONObject>()
        var ignoredDuplicates = true
        /** Throws this for the rows with these ids. */
        val failures = mutableMapOf<String, Exception>()
        var downloadFails = false
        val tables = mutableMapOf<String, List<JSONObject>>()
        /** Everything that changed something on the server, in order. */
        val events = mutableListOf<String>()
        val uploadFailures = mutableMapOf<String, Exception>()
        var deleteFails: Exception? = null

        override suspend fun upsert(table: String, row: JSONObject, accessToken: String, ignoreDuplicates: Boolean) {
            failures[row.getString("id")]?.let { throw it }
            ignoredDuplicates = ignoredDuplicates && ignoreDuplicates
            sent += table to row.getString("id")
            rows += row
            events += "$table:${row.getString("id")}"
        }

        override suspend fun uploadObject(bucket: String, path: String, bytes: ByteArray, contentType: String, accessToken: String) {
            uploadFailures[path]?.let { throw it }
            events += "upload:$bucket/$path/${bytes.size}/$contentType"
        }

        override suspend fun deleteObject(bucket: String, path: String, accessToken: String) {
            deleteFails?.let { throw it }
            events += "delete:$bucket/$path"
        }

        override suspend fun rpc(name: String, arguments: JSONObject, accessToken: String) {
            events += "rpc:$name:${arguments.getString("score_id")}"
        }

        override suspend fun select(table: String, query: String, accessToken: String): List<JSONObject> {
            if (downloadFails) throw IOException("offline")
            return tables[table].orEmpty()
        }
    }

    private class FakeStore(val songs: MutableList<SongEntity> = mutableListOf(), val scores: MutableList<ScoreEntity> = mutableListOf()) : SyncStore {
        var downloaded: Download? = null
        val proofs = mutableMapOf<String, ByteArray>()
        override suspend fun unsyncedSongs() = songs.filter { !it.synced }
        override suspend fun unsyncedScores() = scores.filter { !it.synced }
        override suspend fun markSongSynced(id: String) {
            songs.replaceAll { if (it.id == id) it.copy(synced = true) else it }
        }
        override suspend fun markScoreSynced(score: ScoreEntity, verification: String) {
            scores.replaceAll { if (it.id == score.id) it.copy(synced = true, verification = verification, proofPath = null) else it }
        }

        override suspend fun readProof(score: ScoreEntity) = score.proofPath?.let { proofs[it] }
        var changes = 0
        override suspend fun saveDownload(download: Download): Int {
            downloaded = download
            return changes
        }
    }

    private class MemorySession(var session: AuthSession?) : SessionStore {
        override fun load() = session
        override fun save(session: AuthSession) {
            this.session = session
        }
        override fun clear() {
            session = null
        }
    }

    @Before
    fun online() {
        OfflineOnly.enabled = false
    }

    @After
    fun offlineAgain() {
        OfflineOnly.enabled = true
    }

    private fun signedIn(api: SupabaseApi) =
        AuthRepository(api, MemorySession(AuthSession("me", "access", "refresh", expiresAt = 1_000_000)), now = { 1_000L })

    private fun signedOut(api: SupabaseApi) = AuthRepository(api, MemorySession(null), now = { 1_000L })

    private fun score(id: String, synced: Boolean = false) = ScoreEntity(
        id = id, songUid = "gurenge", difficulty = "EXTREME", good = 500, ok = 20, bad = 0, points = 987654, combo = 520,
        drumRoll = 33, gauge = 1f, crown = "FULL_COMBO", rank = null, bestIncrease = null, peripheral = "DRUM",
        submittedAt = 1_766_000_000_000, verification = "UNVERIFIED", synced = synced,
    )

    private fun withProof(id: String) = score(id).copy(verification = "PENDING", proofPath = "/proofs/$id.webp")

    private fun song(id: String, synced: Boolean = false) = SongEntity(
        id = id, enName = "A Song", jpName = "", artist = "", series = "", genre = "POP",
        easy = 1, medium = 2, hard = 3, extreme = 4, extraExtreme = null, verification = "UNVERIFIED", addedAt = 1, synced = synced,
    )

    @Test
    fun songsGoUpBeforeScoresAndAreMarkedSent() = runBlocking {
        val api = FakeApi()
        val store = FakeStore(mutableListOf(song("added-1")), mutableListOf(score("s1"), score("s2", synced = true), score("s3")))
        val outcome = SyncRepository(api, signedIn(api), store).sync()

        assertEquals(SyncOutcome.DONE, outcome)
        assertEquals(listOf("songs" to "added-1", "scores" to "s1", "scores" to "s3"), api.sent)
        assertTrue(store.songs.all { it.synced } && store.scores.all { it.synced })
        // Re-sending must never need an update rule: the server has none for scores or songs.
        assertTrue(api.ignoredDuplicates)
    }

    @Test
    fun theRowLeavesOutWhatTheServerSets() {
        val row = score("s1").toRow()
        assertFalse(row.has("user_id"))
        assertFalse(row.has("verification"))
        assertFalse(row.has("photo_path"))
        assertEquals(JSONObject.NULL, row.get("rank"))
        assertEquals("EXTREME", row.getString("difficulty"))
        assertFalse(song("added-1").toRow().has("verification"))
    }

    @Test
    fun nothingIsSentWithoutASignedInAccount() = runBlocking {
        val api = FakeApi()
        val store = FakeStore(scores = mutableListOf(score("s1")))
        assertEquals(SyncOutcome.SKIPPED, SyncRepository(api, signedOut(api), store).sync())
        OfflineOnly.enabled = true
        assertEquals(SyncOutcome.SKIPPED, SyncRepository(api, signedIn(api), store).sync())
        assertTrue(api.sent.isEmpty())
        assertNull(store.downloaded)
        assertFalse(store.scores.single().synced)
    }

    @Test
    fun aDroppedConnectionKeepsEverythingForNextTime() = runBlocking {
        val api = FakeApi()
        api.failures["s2"] = IOException("offline")
        val store = FakeStore(scores = mutableListOf(score("s1"), score("s2"), score("s3")))
        assertEquals(SyncOutcome.RETRY, SyncRepository(api, signedIn(api), store).sync())
        assertEquals(listOf(true, false, false), store.scores.map { it.synced })
        assertNull(store.downloaded)
    }

    @Test
    fun aRefusalThatRetryingCantFixDoesntBlockTheRest() = runBlocking {
        val api = FakeApi()
        api.failures["s1"] = BackendException("new row violates check constraint", code = 400)
        val store = FakeStore(scores = mutableListOf(score("s1"), score("s2")))
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())
        assertEquals(listOf("scores" to "s2"), api.sent)
        assertTrue(store.scores.all { it.synced })
    }

    @Test
    fun theRateLimitAndServerTroubleAreRetried() = runBlocking {
        for (failure in listOf(
            BackendException("Too many scores in the last hour", code = 400),
            BackendException("HTTP 503", code = 503),
            BackendException("HTTP 401", code = 401),
            BackendException("HTTP 429", code = 429),
        )) {
            val api = FakeApi()
            api.failures["s1"] = failure
            val store = FakeStore(scores = mutableListOf(score("s1")))
            assertEquals(failure.message, SyncOutcome.RETRY, SyncRepository(api, signedIn(api), store).sync())
            assertFalse(failure.message, store.scores.single().synced)
        }
    }

    @Test
    fun aFailedDownloadIsRetriedButWhatWasSentStaysSent() = runBlocking {
        val api = FakeApi()
        api.downloadFails = true
        val store = FakeStore(scores = mutableListOf(score("s1")))
        assertEquals(SyncOutcome.RETRY, SyncRepository(api, signedIn(api), store).sync())
        assertTrue(store.scores.single().synced)
    }

    @Test
    fun downloadsAreReadAndHandedToTheStore() = runBlocking {
        val api = FakeApi()
        api.tables["scores"] = listOf(
            JSONObject(
                """{"id":"r1","user_id":"someone","song_id":"gurenge","difficulty":"HARD","good":400,"ok":10,"bad":2,"points":900000,
                "combo":300,"drum_roll":12,"gauge":0.8,"crown":"PASS","rank":null,"best_increase":null,"peripheral":"TOUCH_SCREEN",
                "submitted_at":"2026-12-19T10:11:12.123456+00:00","created_at":"2026-12-19T10:11:13+00:00","verification":"VERIFIED","photo_path":null}"""
            ),
            JSONObject("""{"id":"broken"}"""),
        )
        api.tables["profiles"] = listOf(
            JSONObject("""{"id":"someone","display_name":"Kumo","avatar":"MOCHI","mochi_colour":"MINT","mochi_face":"WINK","mochi_hat":"NONE"}""")
        )
        api.tables["songs"] = listOf(
            JSONObject(
                """{"id":"added-1","en_name":"A Song","jp_name":"","artist":"","series":"","genre":"POP","easy":1,"medium":2,"hard":3,"extreme":4,
                "extra_extreme":null,"verification":"VERIFIED","added_by":null,"created_at":"2026-12-19T09:00:00+00:00"}"""
            )
        )
        val store = FakeStore()
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())

        val download = store.downloaded!!
        assertEquals("me", download.ownUid)
        val remote = download.scores.single() // the row missing its fields is skipped, not fatal
        assertEquals("someone", remote.userId)
        assertEquals(900000, remote.points)
        assertEquals(0.8f, remote.gauge, 0f)
        assertNull(remote.rank)
        assertEquals(parseTime("2026-12-19T10:11:12+00:00"), remote.submittedAt)
        assertEquals("VERIFIED", download.songs.single().verification)
        assertTrue(download.songs.single().synced)
        val user = download.profiles.single().toUser()
        assertEquals("Kumo", user.name)
        assertNotNull(user.mochi)
    }

    @Test
    fun anUnknownAvatarFallsBackToTheDrum() {
        val profile = JSONObject("""{"id":"u","display_name":"Kumo","avatar":"MOCHI","mochi_colour":"FUTURE_COLOUR","mochi_face":"WINK","mochi_hat":"NONE"}""")
        assertNull(profile.toRemoteProfile()!!.toUser().mochi)
        assertNull(JSONObject("""{"id":"x"}""").toRemoteScore())
    }

    @Test
    fun timesRoundTripAndReadTheServersFormats() {
        val now = 1_766_139_072_123L
        assertEquals(now, parseTime(formatTime(now)) + 123)
        assertEquals(parseTime("2026-12-19T10:11:12Z"), parseTime("2026-12-19T11:11:12.5+01:00"))
        assertEquals("2025-12-19T10:11:12.123Z", formatTime(now))
    }

    @Test
    fun downloadedPlaysReplaceThePlaceholdersAndRespectTheUnverifiedToggle() {
        val vm = LocalScoreBoardViewModel()
        val placeholderPlayers = vm.scoreBoard.value.flatMap { it.scoreBoardEntries }.map { it.user.uid }.toSet()
        val kumo = User("kumo", "Kumo", null)
        fun play(id: String, verification: Verification) = RemotePlay(
            "gurenge",
            ScoreBoardEntry(
                Score(500, 20, 0, 900000, 500, 3, 1f, PassStatus.FULL_COMBO, DifficultyLevel.EXTREME),
                User(id, id, null), submittedAt = 1, verification = verification,
            ),
        )
        val plays = MutableStateFlow(RemoteBoard(listOf(play("kumo", Verification.VERIFIED), play("tama", Verification.UNVERIFIED)), downloaded = true))
        vm.useRemoteBoard(plays, CoroutineScope(Dispatchers.Unconfined))

        fun players() = vm.scoreBoard.value.flatMap { it.scoreBoardEntries }.map { it.user.uid }
        assertEquals(listOf(kumo.uid), players())
        assertTrue(players().none { it in placeholderPlayers })
        vm.showUnverified(true)
        assertEquals(listOf("kumo", "tama"), players())
        // Downloaded, but nobody else has played yet: the boards are really empty, not full of placeholders.
        plays.value = RemoteBoard(emptyList(), downloaded = true)
        assertTrue(players().isEmpty())
        // Nothing downloaded (signed out, never synced): the placeholders stay.
        plays.value = RemoteBoard(emptyList(), downloaded = false)
        assertTrue(players().any { it in placeholderPlayers })
    }

    @Test
    fun aProofPhotoIsUploadedBeforeItsScoreWhichGoesUpAsPending() = runBlocking {
        val api = FakeApi()
        val store = FakeStore(scores = mutableListOf(withProof("s1")))
        store.proofs["/proofs/s1.webp"] = ByteArray(1234)
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())

        assertEquals(listOf("upload:score-photos/me/s1.webp/1234/image/webp", "scores:s1"), api.events)
        val row = api.rows.single()
        assertEquals("PENDING", row.getString("verification"))
        assertEquals("me/s1.webp", row.getString("photo_path"))
        val saved = store.scores.single()
        assertTrue(saved.synced)
        assertEquals("PENDING", saved.verification)
        assertNull(saved.proofPath)
    }

    @Test
    fun aPhotoTheServerRefusesDoesntStopTheScore() = runBlocking {
        val api = FakeApi()
        api.uploadFailures["me/s1.webp"] = BackendException("The object exceeded the maximum allowed size", code = 413)
        val store = FakeStore(scores = mutableListOf(withProof("s1")))
        store.proofs["/proofs/s1.webp"] = ByteArray(10)
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())

        assertEquals(listOf("scores:s1"), api.events)
        assertFalse(api.rows.single().has("photo_path"))
        assertEquals("UNVERIFIED", store.scores.single().verification)
    }

    @Test
    fun aLostPhotoFileSendsTheScoreUnverified() = runBlocking {
        val api = FakeApi()
        val store = FakeStore(scores = mutableListOf(withProof("s1"))) // no bytes saved: the file is gone
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())
        assertEquals(listOf("scores:s1"), api.events)
        assertEquals("UNVERIFIED", store.scores.single().verification)
    }

    @Test
    fun aScoreRefusedForGoodTakesItsPhotoBackOffTheServer() = runBlocking {
        val api = FakeApi()
        api.failures["s1"] = BackendException("new row violates check constraint", code = 400)
        val store = FakeStore(scores = mutableListOf(withProof("s1")))
        store.proofs["/proofs/s1.webp"] = ByteArray(10)
        assertEquals(SyncOutcome.DONE, SyncRepository(api, signedIn(api), store).sync())
        assertEquals(listOf("upload:score-photos/me/s1.webp/10/image/webp", "delete:score-photos/me/s1.webp"), api.events)
        assertEquals("UNVERIFIED", store.scores.single().verification)
    }

    @Test
    fun aDroppedConnectionWhileUploadingKeepsThePhotoForNextTime() = runBlocking {
        val api = FakeApi()
        api.uploadFailures["me/s1.webp"] = IOException("offline")
        val store = FakeStore(scores = mutableListOf(withProof("s1")))
        store.proofs["/proofs/s1.webp"] = ByteArray(10)
        assertEquals(SyncOutcome.RETRY, SyncRepository(api, signedIn(api), store).sync())
        assertEquals("/proofs/s1.webp", store.scores.single().proofPath)
        assertFalse(store.scores.single().synced)
    }

    @Test
    fun withdrawingDeletesTheFileBeforeMarkingTheScoreUnverified() = runBlocking {
        val api = FakeApi()
        assertTrue(SyncRepository(api, signedIn(api), FakeStore()).withdrawRemote("s1"))
        assertEquals(listOf("delete:score-photos/me/s1.webp", "rpc:withdraw_photo:s1"), api.events)
    }

    @Test
    fun withdrawingOfflineChangesNothing() = runBlocking {
        val api = FakeApi()
        api.deleteFails = IOException("offline")
        assertFalse(SyncRepository(api, signedIn(api), FakeStore()).withdrawRemote("s1"))
        assertTrue(api.events.isEmpty())
        assertFalse(SyncRepository(api, signedOut(api), FakeStore()).withdrawRemote("s1"))
        OfflineOnly.enabled = true
        api.deleteFails = null
        assertFalse(SyncRepository(api, signedIn(api), FakeStore()).withdrawRemote("s1"))
        assertTrue(api.events.isEmpty())
    }

    // --- What the toast and the spinner are told ---

    @Test
    fun aFinishedSyncReportsWhatWasSentAndWhatChangedHere() = runBlocking {
        val api = FakeApi()
        val status = SyncStatus()
        val store = FakeStore(mutableListOf(song("added-1")), mutableListOf(score("s1"), score("s2")))
        store.changes = 3
        val events = mutableListOf<SyncEvent>()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { status.events.collect { events += it } }

        SyncRepository(api, signedIn(api), store, status).sync(manual = true)
        job.cancel()

        assertEquals(listOf(SyncEvent(SyncOutcome.DONE, sent = 3, updated = 3, manual = true)), events)
    }

    @Test
    fun aSyncThatCouldntFinishIsReportedAsFailedWithWhatDidGoUp() = runBlocking {
        val api = FakeApi()
        api.failures["s2"] = IOException("offline")
        val status = SyncStatus()
        val store = FakeStore(scores = mutableListOf(score("s1"), score("s2")))
        val events = mutableListOf<SyncEvent>()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { status.events.collect { events += it } }

        SyncRepository(api, signedIn(api), store, status).sync()
        job.cancel()

        assertEquals(listOf(SyncEvent(SyncOutcome.RETRY, sent = 1, updated = 0, manual = false)), events)
    }

    @Test
    fun aSyncThatDidNothingBecauseNobodyIsSignedInReportsNothing() = runBlocking {
        val api = FakeApi()
        val status = SyncStatus()
        val events = mutableListOf<SyncEvent>()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { status.events.collect { events += it } }
        SyncRepository(api, signedOut(api), FakeStore(), status).sync(manual = true)
        job.cancel()
        assertTrue(events.isEmpty())
        assertFalse(status.syncing.value)
    }

    @Test
    fun theAppOnlyTellsYouAboutItsOwnSyncsWhenSomethingChanged() {
        val quiet = SyncEvent(SyncOutcome.DONE, sent = 0, updated = 0, manual = false)
        assertFalse(quiet.shown)
        assertTrue(quiet.copy(updated = 2).shown)
        assertTrue(quiet.copy(sent = 1).shown)
        // Couldn't reach the server on its own (say, launching offline): no nagging.
        assertFalse(quiet.copy(outcome = SyncOutcome.RETRY).shown)
        // You pressed the button: you always hear back.
        assertTrue(quiet.copy(manual = true).shown)
        assertTrue(quiet.copy(outcome = SyncOutcome.RETRY, manual = true).shown)
    }

    @Test
    fun onlyOneSyncRunsAtATime() = runBlocking {
        val status = SyncStatus()
        val order = mutableListOf<String>()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val first = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            status.exclusive { order += "first starts"; gate.await(); order += "first ends" }
        }
        val second = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            status.exclusive { order += "second" }
        }
        assertEquals(listOf("first starts"), order)
        gate.complete(Unit)
        first.join()
        second.join()
        assertEquals(listOf("first starts", "first ends", "second"), order)
        assertFalse(status.syncing.value)
    }
}
