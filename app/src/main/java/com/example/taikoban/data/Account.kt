package com.example.taikoban.data

/** Who's playing. Until Google sign-in exists, everyone is [Offline]. */
sealed class Account {
    abstract val uid: String

    /** Whether anything may be sent to or fetched from the backend for this account. */
    abstract val syncs: Boolean

    /** Plays on this device only and never touches the backend. Every test runs as this. */
    object Offline : Account() {
        override val uid = "local"
        override val syncs = false
    }
}

/**
 * When on, the app stays on [Account.Offline] whatever sign-in says, so nothing reaches the backend.
 * Tests turn it on: device tests through `OfflineTestRunner`, JVM tests through a system property
 * set in `app/build.gradle.kts`. Anything that syncs must check [Account.syncs], and sign-in must
 * check this before handing out a real account.
 */
object OfflineOnly {
    const val PROPERTY = "taikoban.offlineOnly"

    @Volatile
    var enabled: Boolean = System.getProperty(PROPERTY) == "true"
}
