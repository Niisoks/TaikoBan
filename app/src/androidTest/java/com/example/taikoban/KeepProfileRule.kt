package com.example.taikoban

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.PreferencesProfileStore
import org.junit.rules.ExternalResource

/**
 * Starts a test on a fresh profile and puts the device's own profile back afterwards. Has to run
 * outside the activity's rule, since the profile is read as the activity starts.
 */
class KeepProfileRule : ExternalResource() {
    private val preferences = InstrumentationRegistry.getInstrumentation().targetContext
        .getSharedPreferences(PreferencesProfileStore.FILE, Context.MODE_PRIVATE)
    private var kept: Map<String, String> = emptyMap()

    override fun before() {
        kept = preferences.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        preferences.edit().clear().commit()
    }

    override fun after() {
        val editor = preferences.edit().clear()
        kept.forEach { (key, value) -> editor.putString(key, value) }
        editor.commit()
    }
}
