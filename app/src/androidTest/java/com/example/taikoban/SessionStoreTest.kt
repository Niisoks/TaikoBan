package com.example.taikoban

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.KeystoreSessionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The real Android Keystore encryption, in its own file so the device's own sign-in isn't touched. */
class SessionStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = "auth_test"
    private val store = KeystoreSessionStore(context, file)
    private val session = AuthSession("user-1", "access-token-value", "refresh-token-value", 1_900_000_000)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(file)
    }

    @Test
    fun aSessionComesBackAfterSavingAndIsGoneAfterClearing() {
        store.save(session)
        assertEquals(session, KeystoreSessionStore(context, file).load())
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun theTokensAreNotStoredInTheClear() {
        store.save(session)
        val raw = context.getSharedPreferences(file, Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse(raw.contains("access-token-value"))
        assertFalse(raw.contains("refresh-token-value"))
    }

    @Test
    fun damagedDataMeansSignedOut() {
        context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().putString("session", "bm90IGEgc2Vzc2lvbg==").commit()
        assertNull(store.load())
        assertFalse(context.getSharedPreferences(file, Context.MODE_PRIVATE).contains("session"))
    }
}
