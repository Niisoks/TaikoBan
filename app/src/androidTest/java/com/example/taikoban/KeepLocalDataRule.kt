package com.example.taikoban

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.LocalDatabase
import com.example.taikoban.data.PreferencesProfileStore
import com.example.taikoban.data.ScoreEntity
import com.example.taikoban.data.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/**
 * Starts a test with a fresh profile and no saved scores or added songs, and puts the device's own
 * back afterwards.
 * Has to run outside the activity's rule, since both are read as the activity starts.
 */
class KeepLocalDataRule : ExternalResource() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences(PreferencesProfileStore.FILE, Context.MODE_PRIVATE)
    private val scores = LocalDatabase.get(context).scores()
    private val songs = LocalDatabase.get(context).songs()
    private var keptProfile: Map<String, String> = emptyMap()
    private var keptScores: List<ScoreEntity> = emptyList()
    private var keptSongs: List<SongEntity> = emptyList()

    override fun before() {
        keptProfile = preferences.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        preferences.edit().clear().commit()
        runBlocking {
            keptScores = scores.all().first()
            keptSongs = songs.all().first()
            scores.deleteAll()
            songs.deleteAll()
        }
    }

    override fun after() {
        val editor = preferences.edit().clear()
        keptProfile.forEach { (key, value) -> editor.putString(key, value) }
        editor.commit()
        runBlocking {
            scores.deleteAll()
            songs.deleteAll()
            scores.insert(*keptScores.toTypedArray())
            songs.insert(*keptSongs.toTypedArray())
        }
    }
}
