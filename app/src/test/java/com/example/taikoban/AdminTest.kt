package com.example.taikoban

import com.example.taikoban.data.AdminRepository
import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.BackendException
import com.example.taikoban.data.GoogleIdToken
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.ModerationStore
import com.example.taikoban.data.ProfileSync
import com.example.taikoban.data.ReviewAction
import com.example.taikoban.data.SyncOutcome
import com.example.taikoban.data.SyncStatus
import com.example.taikoban.data.SavedScore
import com.example.taikoban.data.ScoreModeration
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.User
import com.example.taikoban.data.ReviewKind
import com.example.taikoban.data.SessionStore
import com.example.taikoban.data.SupabaseApi
import com.example.taikoban.viewModels.AdminState
import com.example.taikoban.viewModels.AdminViewModel
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class AdminTest {

    private class FakeApi : SupabaseApi("https://example.invalid", "sb_publishable_test") {
        var admin = "true"
        val calls = mutableListOf<String>()
        val reviews = mutableListOf<JSONObject>()
        var reviewFails: BackendException? = null
        val tables = mutableMapOf<String, List<JSONObject>>()
        var photo: ByteArray? = byteArrayOf(9, 9)

        override suspend fun signInWithGoogle(idToken: String, nonce: String, now: Long) = AuthSession("admin-1", "access", "refresh", 1_000_000)

        override suspend fun rpcResult(name: String, arguments: JSONObject, accessToken: String): String {
            calls += "rpc:$name:$accessToken"
            return admin
        }

        override suspend fun select(table: String, query: String, accessToken: String): List<JSONObject> {
            calls += "select:$table?$query"
            return tables[table].orEmpty()
        }

        override suspend fun downloadObject(bucket: String, path: String, accessToken: String): ByteArray? {
            calls += "photo:$bucket/$path"
            return photo
        }

        override suspend fun callFunction(name: String, body: JSONObject, accessToken: String) {
            reviewFails?.let { throw it }
            calls += "function:$name"
            reviews += body
        }

        override suspend fun upsert(table: String, row: JSONObject, accessToken: String, ignoreDuplicates: Boolean) {}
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
        AuthRepository(api, MemorySession(AuthSession("admin-1", "access", "refresh", expiresAt = 1_000_000)), now = { 1_000L })

    private fun signedOut(api: SupabaseApi) = AuthRepository(api, MemorySession(null), now = { 1_000L })

    private val scoreRow = """{"id":"s1","user_id":"u1","song_id":"gurenge","difficulty":"EXTREME","good":500,"ok":20,"bad":0,"points":900000,
        "combo":520,"drum_roll":33,"gauge":1.0,"crown":"FULL_COMBO","photo_path":"u1/s1.webp","verification":"PENDING"}"""
    private val songRow = """{"id":"added-1","en_name":"A Song","jp_name":"","artist":"Someone","series":"","genre":"POP","easy":1,"medium":2,"hard":3,
        "extreme":4,"extra_extreme":null,"verification":"UNVERIFIED"}"""

    private fun FakeApi.withQueue() = apply {
        tables["scores"] = listOf(JSONObject(scoreRow), JSONObject("""{"id":"broken"}"""))
        tables["profiles"] = listOf(JSONObject("""{"id":"u1","display_name":"Kumo"}"""))
        tables["songs"] = listOf(JSONObject(songRow))
    }

    @Test
    fun onlyTheServerSaysWhoIsAnAdmin() = runBlocking {
        val api = FakeApi()
        assertTrue(AdminRepository(api, signedIn(api)).isAdmin())
        api.admin = "false"
        assertFalse(AdminRepository(api, signedIn(api)).isAdmin())
    }

    @Test
    fun noOneIsAnAdminSignedOutOrInTests() = runBlocking {
        val api = FakeApi()
        assertFalse(AdminRepository(api, signedOut(api)).isAdmin())
        OfflineOnly.enabled = true
        assertFalse(AdminRepository(api, signedIn(api)).isAdmin())
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun theQueueHasWhatsWaitingWithPlayerNames() = runBlocking {
        val api = FakeApi().withQueue()
        val queue = AdminRepository(api, signedIn(api)).queue()
        val score = queue.scores.single() // the broken row is skipped
        assertEquals("Kumo", score.playerName)
        assertEquals(900000, score.points)
        assertEquals("u1/s1.webp", score.photoPath)
        assertEquals(listOf(1, 2, 3, 4, null), queue.songs.single().stars)
        assertTrue(api.calls.any { it.startsWith("select:scores?") && "verification=eq.PENDING" in it })
        assertTrue(api.calls.any { it.startsWith("select:songs?") && "verification=eq.UNVERIFIED" in it })
    }

    @Test
    fun aReviewIsAskedOfTheServerWithTheCallersOwnToken() = runBlocking {
        val api = FakeApi()
        val repository = AdminRepository(api, signedIn(api))
        repository.review(ReviewKind.SCORE, "s1", approve = true)
        repository.review(ReviewKind.SONG, "added-1", approve = false)
        assertEquals("score", api.reviews[0].getString("kind"))
        assertEquals("approve", api.reviews[0].getString("decision"))
        assertEquals("song", api.reviews[1].getString("kind"))
        assertEquals("decline", api.reviews[1].getString("decision"))
        assertArrayEquals(byteArrayOf(9, 9), repository.photo("u1/s1.webp"))
    }

    @Test
    fun theReviewScreenApprovesAndTakesTheItemOff() {
        val api = FakeApi().withQueue()
        val vm = AdminViewModel()
        vm.use(AdminRepository(api, signedIn(api)), CoroutineScope(Dispatchers.Unconfined))
        assertEquals(1, (vm.state as AdminState.Ready).queue.scores.size)

        vm.review(ReviewKind.SCORE, "s1", approve = true)
        assertTrue((vm.state as AdminState.Ready).queue.scores.isEmpty())
        assertEquals(1, (vm.state as AdminState.Ready).queue.songs.size)
        assertNull(vm.problem)
        assertTrue(vm.busy.isEmpty())
    }

    @Test
    fun aRefusedReviewKeepsTheItemAndSaysWhy() {
        val api = FakeApi().withQueue()
        val vm = AdminViewModel()
        vm.use(AdminRepository(api, signedIn(api)), CoroutineScope(Dispatchers.Unconfined))
        api.reviewFails = BackendException("That score isn't waiting for review", code = 409)

        vm.review(ReviewKind.SCORE, "s1", approve = false)
        assertEquals(1, (vm.state as AdminState.Ready).queue.scores.size)
        assertEquals("That score isn't waiting for review", vm.problem)
        assertTrue(vm.busy.isEmpty())
    }

    @Test
    fun aQueueThatCantBeLoadedSaysSo() {
        val api = object : SupabaseApi("https://example.invalid", "sb_publishable_test") {
            override suspend fun select(table: String, query: String, accessToken: String): List<JSONObject> =
                throw BackendException("offline")
        }
        val vm = AdminViewModel()
        vm.use(AdminRepository(api, signedIn(api)), CoroutineScope(Dispatchers.Unconfined))
        assertEquals(AdminState.Failed("offline"), vm.state)
    }

    @Test
    fun theAppOffersTheReviewScreenOnlyWhenTheServerSaysAdmin() {
        val api = FakeApi()
        val auth = AuthRepository(api, MemorySession(null), now = { 1_000L })
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val vm = LocalScoreBoardViewModel()
        vm.useAdminCheck { AdminRepository(api, auth).isAdmin() }
        vm.useAuth(auth, ProfileSync(api, auth), scope)
        assertFalse(vm.isAdmin)

        vm.signIn { GoogleIdToken("id-token", "nonce") }
        assertTrue(vm.isAdmin)

        vm.signOut()
        assertFalse(vm.isAdmin)

        api.admin = "false"
        vm.signIn { GoogleIdToken("id-token", "nonce") }
        assertFalse(vm.isAdmin)
    }

    // --- Admin actions on a score from the leaderboard ---

    private class FakeModerationStore : ModerationStore {
        val changes = mutableListOf<String>()
        override suspend fun setVerification(scoreId: String, verification: String) {
            changes += "$scoreId=$verification"
        }
        override suspend fun delete(scoreId: String) {
            changes += "$scoreId deleted"
        }
    }

    @Test
    fun anAdminCanVerifyUnverifyAndDeleteAnyScoreAndTheDeviceFollows() = runBlocking {
        val api = FakeApi()
        val store = FakeModerationStore()
        val moderation = ScoreModeration(AdminRepository(api, signedIn(api)), store)
        moderation.apply("s1", ReviewAction.VERIFY)
        moderation.apply("s2", ReviewAction.UNVERIFY)
        moderation.apply("s3", ReviewAction.DELETE)
        assertEquals(listOf("verify", "unverify", "delete"), api.reviews.map { it.getString("decision") })
        assertTrue(api.reviews.all { it.getString("kind") == "score" })
        assertEquals(listOf("s1=VERIFIED", "s2=UNVERIFIED", "s3 deleted"), store.changes)
    }

    @Test
    fun aScoreTheServerRefusedToChangeIsLeftAloneHere() = runBlocking {
        val api = FakeApi()
        api.reviewFails = BackendException("Admins only", code = 403)
        val store = FakeModerationStore()
        try {
            ScoreModeration(AdminRepository(api, signedIn(api)), store).apply("s1", ReviewAction.DELETE)
            fail("expected the refusal")
        } catch (e: BackendException) {
            assertEquals("Admins only", e.message)
        }
        assertTrue(store.changes.isEmpty())
    }

    @Test
    fun theQueueActionsCantBeUsedFromTheLeaderboard() = runBlocking {
        val api = FakeApi()
        try {
            ScoreModeration(AdminRepository(api, signedIn(api)), FakeModerationStore()).apply("s1", ReviewAction.APPROVE)
            fail("approve is for the review queue")
        } catch (e: IllegalArgumentException) {
            assertTrue(api.reviews.isEmpty())
        }
    }

    private val entry = ScoreBoardEntry(
        Score(500, 20, 0, 900000, 500, 3, 1f, PassStatus.FULL_COMBO, DifficultyLevel.EXTREME),
        User("u1", "Kumo", null), id = "s1",
    )

    @Test
    fun onlyAnAdminCanModerateAndOnlyScoresTheServerHas() {
        val api = FakeApi()
        val auth = AuthRepository(api, MemorySession(null), now = { 1_000L })
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val store = FakeModerationStore()
        val vm = LocalScoreBoardViewModel()
        vm.useAdminCheck { AdminRepository(api, auth).isAdmin() }
        vm.useModeration(ScoreModeration(AdminRepository(api, auth), store))
        vm.useAuth(auth, ProfileSync(api, auth), scope)

        // Signed out: not an admin, nothing is sent.
        vm.moderate(entry, ReviewAction.DELETE, scope)
        assertTrue(api.reviews.isEmpty())

        vm.signIn { GoogleIdToken("id-token", "nonce") }
        assertTrue(vm.isAdmin)
        // A score the server doesn't have (a placeholder, or not sent yet) has no id to act on.
        vm.moderate(entry.copy(id = null), ReviewAction.DELETE, scope)
        assertTrue(api.reviews.isEmpty())

        vm.moderate(entry, ReviewAction.VERIFY, scope)
        assertEquals(listOf("s1=VERIFIED"), store.changes)
        assertNull(vm.moderationProblem)

        api.reviewFails = BackendException("Admins only", code = 403)
        vm.moderate(entry, ReviewAction.DELETE, scope)
        assertEquals("Admins only", vm.moderationProblem)
        assertEquals(listOf("s1=VERIFIED"), store.changes)
    }

    @Test
    fun yourOwnScoreCarriesItsServerIdOnlyOnceTheServerHasIt() {
        val score = entry.score
        val unsent = SavedScore("s1", "gurenge", score, PeripheralType.DRUM, 1)
        assertNull(unsent.toEntry(entry.user).id)
        assertEquals("s1", unsent.copy(synced = true).toEntry(entry.user).id)
    }

    // --- Syncing after changes, and pull to refresh ---

    @Test
    fun aReviewAsksForASyncSoThisDeviceCatchesUp() = runBlocking {
        val api = FakeApi()
        var syncs = 0
        val admin = AdminRepository(api, signedIn(api), onChanged = { syncs++ })
        admin.review(ReviewKind.SCORE, "s1", approve = true)
        admin.moderateScore("s2", ReviewAction.DELETE)
        assertEquals(2, syncs)
        api.reviewFails = BackendException("Admins only", code = 403)
        try {
            admin.review(ReviewKind.SCORE, "s3", approve = true)
        } catch (e: BackendException) {
            // A refused review changed nothing, so nothing to sync.
        }
        assertEquals(2, syncs)
    }

    private fun syncingViewModel(
        api: FakeApi,
        status: SyncStatus,
        run: suspend () -> SyncOutcome,
        retries: MutableList<String>,
    ): Pair<LocalScoreBoardViewModel, CoroutineScope> {
        val auth = AuthRepository(api, MemorySession(null), now = { 1_000L })
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val vm = LocalScoreBoardViewModel()
        vm.useAuth(auth, ProfileSync(api, auth), scope)
        vm.useSync(status, run, retryLater = { retries += "retry" }, scope = scope)
        return vm to scope
    }

    @Test
    fun theSyncButtonSyncsOnlyWhenSignedIn() {
        val api = FakeApi()
        var runs = 0
        val (vm, scope) = syncingViewModel(api, SyncStatus(), { runs++; SyncOutcome.DONE }, mutableListOf())

        vm.syncNow(scope) // signed out: nothing to sync
        assertEquals(0, runs)

        vm.signIn { GoogleIdToken("id-token", "nonce") }
        vm.syncNow(scope)
        assertEquals(1, runs)
    }

    @Test
    fun aSyncThatCantReachTheServerIsQueuedForLater() {
        val api = FakeApi()
        val retries = mutableListOf<String>()
        val (vm, scope) = syncingViewModel(api, SyncStatus(), { SyncOutcome.RETRY }, retries)
        vm.signIn { GoogleIdToken("id-token", "nonce") }

        vm.syncNow(scope)
        assertEquals(listOf("retry"), retries)
    }

    @Test
    fun theButtonSpinsWhileAnySyncRunsAndIsntPressedTwice() {
        val api = FakeApi()
        val status = SyncStatus()
        var runs = 0
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val (vm, scope) = syncingViewModel(api, status, { runs++; status.exclusive { gate.await() }; SyncOutcome.DONE }, mutableListOf())
        vm.signIn { GoogleIdToken("id-token", "nonce") }
        assertFalse(vm.syncing)

        vm.syncNow(scope)
        assertTrue(vm.syncing) // the sync button's spinner
        vm.syncNow(scope) // pressed again while it runs: ignored
        assertEquals(1, runs)
        gate.complete(Unit)
        assertFalse(vm.syncing)
    }

    @Test
    fun aSyncTheAppStartsItselfSpinsTheButtonToo() = runBlocking {
        val api = FakeApi()
        val status = SyncStatus()
        val (vm, _) = syncingViewModel(api, status, { SyncOutcome.DONE }, mutableListOf())
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val background = kotlinx.coroutines.GlobalScope.launch(Dispatchers.Unconfined) { status.exclusive { gate.await() } }
        assertTrue(vm.syncing)
        gate.complete(Unit)
        background.join()
        assertFalse(vm.syncing)
    }
}
