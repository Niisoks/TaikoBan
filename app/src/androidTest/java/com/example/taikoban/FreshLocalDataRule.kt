package com.example.taikoban

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.DataSpace
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.PreferencesProfileStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.rules.ExternalResource

/**
 * Starts a test with a fresh profile and no saved scores, added songs or downloaded players.
 * Tests run on their own copy of the data ("-test" files, see [DataSpace]), so the device's own scores
 * and profile are never touched and there's nothing to put back. It refuses to run on anything else.
 * Has to run outside the activity's rule, since both are read as the activity starts.
 */
class FreshLocalDataRule : ExternalResource() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    override fun before() = wipe()

    override fun after() = wipe()

    private fun wipe() {
        check(OfflineOnly.enabled) { "Run device tests with OfflineTestRunner" }
        assertEquals("-test", DataSpace.suffix)
        context.getSharedPreferences(PreferencesProfileStore.fileName(), Context.MODE_PRIVATE).edit().clear().commit()
        val database = LocalDatabase.get(context)
        runBlocking {
            database.scores().deleteAll()
            database.songs().deleteAll()
            database.remote().deleteScores()
            database.remote().deleteProfiles()
        }
    }
}
