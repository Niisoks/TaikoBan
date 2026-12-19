package com.example.taikoban

import com.example.taikoban.data.Account
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.Backend
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.ProofFiles
import com.example.taikoban.data.PreferencesProfileStore
import com.example.taikoban.data.RoomSyncStore
import com.example.taikoban.data.SyncOutcome
import com.example.taikoban.data.SyncRepository
import kotlinx.coroutines.runBlocking
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fails if device tests stop running through `OfflineTestRunner`, which would let them reach the backend. */
class OfflineOnlyTest {
    @Test
    fun testsRunOffline() {
        assertTrue("Run device tests with OfflineTestRunner", OfflineOnly.enabled)
        assertEquals(Account.Offline, LocalScoreBoardViewModel().account)
    }

    /** Tests run on their own copy of the data, never the player's scores and profile. */
    @Test
    fun testsUseTheirOwnData() {
        assertEquals("taikoban-test.db", LocalDatabase.fileName())
        assertEquals("profile-test", PreferencesProfileStore.fileName())
    }

    /** The real wiring, on a device that may well be signed in: a sync pass must do nothing. */
    @Test
    fun syncDoesNothingInTests() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val backend = Backend.get(context)
        val sync = SyncRepository(backend.api, backend.auth, RoomSyncStore(LocalDatabase.get(context), ProofFiles(context)))
        assertEquals(SyncOutcome.SKIPPED, sync.sync())
        assertEquals(Account.Offline, backend.auth.account.value)
    }
}
