package com.example.taikoban

import com.example.taikoban.data.Account
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fails if JVM tests stop getting the offline-only property from `app/build.gradle.kts`. */
class OfflineOnlyTest {
    @Test
    fun testsRunOffline() {
        assertTrue("Set ${OfflineOnly.PROPERTY} for unit tests", OfflineOnly.enabled)
        val vm = LocalScoreBoardViewModel()
        assertEquals(Account.Offline, vm.account)
        assertFalse(vm.account.syncs)
        assertEquals(Account.Offline.uid, vm.localUser.uid)
    }
}
