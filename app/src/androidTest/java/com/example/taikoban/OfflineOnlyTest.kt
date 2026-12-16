package com.example.taikoban

import com.example.taikoban.data.Account
import com.example.taikoban.data.OfflineOnly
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
}
