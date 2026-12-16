package com.example.taikoban.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The signed-in account and its session. Signed out (or offline-only) means [Account.Offline]; the
 * app works fully either way. Never hands out a real account while [OfflineOnly] is on.
 */
class AuthRepository(
    private val api: SupabaseApi,
    private val store: SessionStore,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val state = MutableStateFlow(
        if (OfflineOnly.enabled) Account.Offline else store.load()?.let { Account.SignedIn(it.userId) } ?: Account.Offline
    )
    val account: StateFlow<Account> get() = state

    private val refreshing = Mutex()

    /** Signs in with a Google ID token; [nonce] is the raw nonce whose hash Google signed into it. */
    suspend fun signInWithGoogle(idToken: String, nonce: String): Account {
        check(!OfflineOnly.enabled) { "Offline only: sign-in is off" }
        val session = api.signInWithGoogle(idToken, nonce, now())
        store.save(session)
        return Account.SignedIn(session.userId).also { state.value = it }
    }

    /**
     * An access token for an API call, refreshed first if it's about to run out. Null when signed out,
     * or when the refresh token was refused (then this signs out). A network failure throws, and
     * leaves the session alone so it can be retried.
     */
    suspend fun accessToken(): String? = refreshing.withLock {
        if (OfflineOnly.enabled) return null
        val session = store.load() ?: return null
        if (!session.expiresSoon(now())) return session.accessToken
        try {
            api.refresh(session.refreshToken, now()).also(store::save).accessToken
        } catch (e: BackendException) {
            if (e.code != null && e.code in 400..499) {
                signOutLocally()
                null
            } else {
                throw e
            }
        }
    }

    /** Signs out here straight away, then tells the server (best effort: it may be offline). */
    suspend fun signOut() {
        val session = store.load()
        signOutLocally()
        if (session != null) runCatching { api.signOut(session.accessToken) }
    }

    private fun signOutLocally() {
        store.clear()
        state.value = Account.Offline
    }
}
