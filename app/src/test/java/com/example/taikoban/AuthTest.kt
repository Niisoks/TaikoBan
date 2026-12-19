package com.example.taikoban

import com.example.taikoban.data.Account
import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.BackendException
import com.example.taikoban.data.GoogleIdToken
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.ProfileSync
import com.example.taikoban.data.SessionStore
import com.example.taikoban.data.SupabaseApi
import com.example.taikoban.data.profileRow
import com.example.taikoban.data.sha256Hex
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ProfileAvatar
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SignInStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class AuthTest {

    /** No network: answers from memory and records what it was asked. */
    private class FakeApi : SupabaseApi("https://example.invalid", "sb_publishable_test") {
        var refreshFails: BackendException? = null
        val calls = mutableListOf<String>()
        val upserts = mutableListOf<Pair<String, JSONObject>>()
        var nextExpiry = 10_000L

        override suspend fun signInWithGoogle(idToken: String, nonce: String, now: Long): AuthSession {
            calls += "signIn:$idToken:$nonce"
            return AuthSession("user-1", "access-1", "refresh-1", nextExpiry)
        }

        override suspend fun refresh(refreshToken: String, now: Long): AuthSession {
            calls += "refresh:$refreshToken"
            refreshFails?.let { throw it }
            return AuthSession("user-1", "access-2", "refresh-2", now + 3600)
        }

        override suspend fun signOut(accessToken: String) {
            calls += "signOut:$accessToken"
            throw BackendException("offline") // signing out locally must work anyway
        }

        override suspend fun upsert(table: String, row: JSONObject, accessToken: String, ignoreDuplicates: Boolean) {
            upserts += table to row
        }
    }

    private class MemoryStore(var session: AuthSession? = null) : SessionStore {
        override fun load() = session
        override fun save(session: AuthSession) {
            this.session = session
        }
        override fun clear() {
            session = null
        }
    }

    private var clock = 1_000L
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    // JVM tests run offline only (see OfflineOnlyTest); these turn it off to test the signed-in path.
    @Before
    fun online() {
        OfflineOnly.enabled = false
    }

    @After
    fun offlineAgain() {
        OfflineOnly.enabled = true
    }

    private fun repo(api: SupabaseApi, store: SessionStore) = AuthRepository(api, store, now = { clock })

    @Test
    fun theTokenResponseIsRead() {
        val body = """{"access_token":"a","refresh_token":"r","expires_in":3600,"user":{"id":"u1","email":"x@example.com"}}"""
        assertEquals(AuthSession("u1", "a", "r", 4600), AuthSession.fromTokenResponse(body, now = 1000))
        val withExpiresAt = """{"access_token":"a","refresh_token":"r","expires_in":3600,"expires_at":5000,"user":{"id":"u1"}}"""
        assertEquals(5000L, AuthSession.fromTokenResponse(withExpiresAt, now = 1000)!!.expiresAt)
        assertNull(AuthSession.fromTokenResponse("""{"error":"nope"}""", now = 1000))
        val session = AuthSession("u1", "a", "r", 5000)
        assertEquals(session, AuthSession.fromJson(session.toJson()))
        assertNull(AuthSession.fromJson("garbage"))
    }

    @Test
    fun signingInSavesTheSessionAndSignsYouIn() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore()
        val auth = repo(api, store)
        assertEquals(Account.Offline, auth.account.value)

        auth.signInWithGoogle("id-token", "raw-nonce")

        assertEquals(Account.SignedIn("user-1"), auth.account.value)
        assertEquals("access-1", store.session!!.accessToken)
        assertEquals(listOf("signIn:id-token:raw-nonce"), api.calls)
        // A saved session signs you straight back in next launch.
        assertEquals(Account.SignedIn("user-1"), repo(api, store).account.value)
    }

    @Test
    fun anAccessTokenAboutToRunOutIsRefreshedFirst() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore(AuthSession("user-1", "access-1", "refresh-1", expiresAt = clock + 3600))
        val auth = repo(api, store)
        assertEquals("access-1", auth.accessToken())
        assertTrue(api.calls.isEmpty())

        clock += 3600 - 30 // inside the last minute
        assertEquals("access-2", auth.accessToken())
        assertEquals(listOf("refresh:refresh-1"), api.calls)
        assertEquals("refresh-2", store.session!!.refreshToken)
    }

    @Test
    fun aRefusedRefreshSignsYouOutButANetworkFailureDoesnt() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore(AuthSession("user-1", "access-1", "refresh-1", expiresAt = clock))
        val auth = repo(api, store)

        api.refreshFails = BackendException("timeout", code = null)
        try {
            auth.accessToken()
            fail("expected the network failure to be thrown")
        } catch (e: BackendException) {
            assertEquals(Account.SignedIn("user-1"), auth.account.value)
            assertTrue(store.session != null)
        }

        api.refreshFails = BackendException("Invalid Refresh Token", code = 400)
        assertNull(auth.accessToken())
        assertEquals(Account.Offline, auth.account.value)
        assertNull(store.session)
    }

    @Test
    fun signingOutWorksEvenWhenTheServerCantBeReached() = runBlocking {
        val api = FakeApi()
        val store = MemoryStore(AuthSession("user-1", "access-1", "refresh-1", expiresAt = clock + 3600))
        val auth = repo(api, store)
        auth.signOut()
        assertEquals(Account.Offline, auth.account.value)
        assertNull(store.session)
        assertEquals(listOf("signOut:access-1"), api.calls)
    }

    @Test
    fun offlineOnlyNeverSignsIn() = runBlocking {
        OfflineOnly.enabled = true
        val api = FakeApi()
        val store = MemoryStore(AuthSession("user-1", "access-1", "refresh-1", expiresAt = clock + 3600))
        val auth = repo(api, store)
        // A saved session is ignored, no token is handed out, and signing in refuses.
        assertEquals(Account.Offline, auth.account.value)
        assertNull(auth.accessToken())
        try {
            auth.signInWithGoogle("id-token", "nonce")
            fail("expected sign-in to refuse")
        } catch (e: IllegalStateException) {
            assertTrue(api.calls.isEmpty())
        }
    }

    @Test
    fun theNonceIsHashedTheWayGoogleChecksIt() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
    }

    @Test
    fun theProfileRowHasOnlyLeaderboardDetails() {
        val row = profileRow("user-1", Profile(name = "  ", avatar = ProfileAvatar.MOCHI, mochi = MochiLook()))
        assertEquals("Donder", row.getString("display_name"))
        assertEquals("MOCHI", row.getString("avatar"))
        assertEquals(setOf("id", "display_name", "avatar", "mochi_colour", "mochi_face", "mochi_hat"), row.keys().asSequence().toSet())
        assertEquals("x".repeat(16), profileRow("u", Profile(name = "x".repeat(40))).getString("display_name"))
    }

    @Test
    fun signingInFromTheProfileScreenUploadsTheProfile() {
        val api = FakeApi()
        val auth = repo(api, MemoryStore())
        val vm = LocalScoreBoardViewModel()
        vm.useAuth(auth, ProfileSync(api, auth), scope)
        vm.setName("Kumo")

        vm.signIn { GoogleIdToken("id-token", "nonce") }

        assertEquals(SignInStatus.Idle, vm.signInStatus)
        assertEquals(Account.SignedIn("user-1"), vm.account)
        assertEquals("user-1", vm.localUser.uid)
        val (table, row) = api.upserts.single()
        assertEquals("profiles", table)
        assertEquals("Kumo", row.getString("display_name"))
    }

    @Test
    fun aFailedSignInSaysWhy() {
        val api = object : SupabaseApi("https://example.invalid", "sb_publishable_test") {
            override suspend fun signInWithGoogle(idToken: String, nonce: String, now: Long): AuthSession =
                throw BackendException("Unacceptable audience in id_token", code = 400)
        }
        val auth = repo(api, MemoryStore())
        val vm = LocalScoreBoardViewModel()
        vm.useAuth(auth, ProfileSync(api, auth), scope)
        vm.signIn { GoogleIdToken("id-token", "nonce") }
        assertEquals(SignInStatus.Failed("Unacceptable audience in id_token"), vm.signInStatus)
        assertFalse(vm.account.syncs)
    }
}
