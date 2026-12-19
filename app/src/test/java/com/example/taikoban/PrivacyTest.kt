package com.example.taikoban

import com.example.taikoban.data.Account
import com.example.taikoban.data.AccountDeletion
import com.example.taikoban.data.AccountStore
import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.BackendException
import com.example.taikoban.data.DataExport
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.SessionStore
import com.example.taikoban.data.SupabaseApi
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.PrivacyStatus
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

class PrivacyTest {

    private class FakeApi : SupabaseApi("https://example.invalid", "sb_publishable_test") {
        val calls = mutableListOf<String>()
        val functionBodies = mutableListOf<JSONObject>()
        var functionFails: BackendException? = null
        val tables = mutableMapOf<String, List<JSONObject>>()

        override suspend fun callFunction(name: String, body: JSONObject, accessToken: String) {
            functionFails?.let { throw it }
            calls += "function:$name"
            functionBodies += body
        }

        override suspend fun signOut(accessToken: String) {
            calls += "signOut"
            throw BackendException("user not found", code = 403) // the account is gone: that's expected
        }

        override suspend fun select(table: String, query: String, accessToken: String): List<JSONObject> {
            calls += "select:$table?$query"
            return tables[table].orEmpty()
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

    private class FakeAccountStore : AccountStore {
        var forgotten = false
        override suspend fun forgetServer() {
            forgotten = true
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

    @Test
    fun deletingTheAccountAsksTheServerThenSignsOutAndForgetsTheServersCopy() = runBlocking {
        val api = FakeApi()
        val auth = signedIn(api)
        val store = FakeAccountStore()
        AccountDeletion(api, auth, store).delete()

        assertEquals(true, api.functionBodies.single().getBoolean("confirm"))
        assertEquals(listOf("function:delete-account", "signOut"), api.calls)
        assertEquals(Account.Offline, auth.account.value)
        assertTrue(store.forgotten)
    }

    @Test
    fun aDeletionThatFailsChangesNothing() = runBlocking {
        val api = FakeApi()
        api.functionFails = BackendException("offline")
        val auth = signedIn(api)
        val store = FakeAccountStore()
        try {
            AccountDeletion(api, auth, store).delete()
            fail("expected a failure")
        } catch (e: BackendException) {
            assertEquals("offline", e.message)
        }
        assertEquals(Account.SignedIn("me"), auth.account.value)
        assertFalse(store.forgotten)
    }

    @Test
    fun nothingIsDeletedWhenSignedOutOrInTests() = runBlocking {
        val api = FakeApi()
        val signedOut = AuthRepository(api, MemorySession(null), now = { 1_000L })
        OfflineOnly.enabled = true
        for (auth in listOf(signedOut, signedIn(api))) {
            try {
                AccountDeletion(api, auth, FakeAccountStore()).delete()
                fail("expected a refusal")
            } catch (e: BackendException) {
                assertTrue(api.calls.isEmpty())
            }
        }
    }

    @Test
    fun theExportHoldsOnlyThisAccountsRows() = runBlocking {
        val api = FakeApi()
        api.tables["profiles"] = listOf(JSONObject("""{"id":"me","display_name":"Kumo"}"""))
        api.tables["scores"] = listOf(JSONObject("""{"id":"s1","points":900000,"user_id":"me"}"""))
        api.tables["songs"] = listOf(JSONObject("""{"id":"added-1","en_name":"A Song"}"""))
        val json = JSONObject(DataExport(api, signedIn(api)).build(now = 1_766_139_072_123L))

        assertEquals("me", json.getString("accountId"))
        assertEquals("2025-12-19T10:11:12.123Z", json.getString("exportedAt"))
        assertEquals("Kumo", json.getJSONArray("profile").getJSONObject(0).getString("display_name"))
        assertEquals(900000, json.getJSONArray("scores").getJSONObject(0).getInt("points"))
        assertEquals("A Song", json.getJSONArray("songsYouAdded").getJSONObject(0).getString("en_name"))
        // Each table is asked for only this account's rows, so nobody else's data can end up in it.
        assertTrue(api.calls.contains("select:profiles?select=*&id=eq.me&order=id"))
        assertTrue(api.calls.contains("select:scores?select=*&user_id=eq.me&order=id"))
        assertTrue(api.calls.contains("select:songs?select=*&added_by=eq.me&order=id"))
    }

    @Test
    fun theViewModelReportsProgressAndFailures() {
        val api = FakeApi()
        val auth = signedIn(api)
        val vm = LocalScoreBoardViewModel()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        vm.usePrivacy(AccountDeletion(api, auth, FakeAccountStore()), DataExport(api, auth))

        var exported: String? = null
        vm.exportData(scope) { exported = it }
        assertEquals(PrivacyStatus.Idle, vm.exportStatus)
        assertTrue(exported!!.contains("\"accountId\": \"me\""))

        api.functionFails = BackendException("Sign in first", code = 401)
        vm.deleteAccount(scope)
        assertEquals(PrivacyStatus.Failed("Sign in first"), vm.deletionStatus)

        api.functionFails = null
        vm.deleteAccount(scope)
        assertEquals(PrivacyStatus.Idle, vm.deletionStatus)
        assertEquals(Account.Offline, auth.account.value)
        assertNull(exported?.takeIf { it.isEmpty() })
    }
}
