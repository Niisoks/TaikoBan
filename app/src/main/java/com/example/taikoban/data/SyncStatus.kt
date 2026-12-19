package com.example.taikoban.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * How one sync went. [sent] is what this device sent to the server (scores and songs), [updated] is how
 * many records the download added, changed or removed on this device. [manual] means the player asked
 * (the sync button) rather than the app doing it on its own.
 */
data class SyncEvent(val outcome: SyncOutcome, val sent: Int, val updated: Int, val manual: Boolean) {
    /**
     * Whether to tell the player. They always hear back about a sync they asked for. One the app
     * started itself only speaks up when something changed, so launching the app isn't noisy.
     */
    val shown: Boolean get() = manual || (outcome == SyncOutcome.DONE && sent + updated > 0)
}

/**
 * What every sync reports to, whether the button, the app on its own, or the background job: whether one
 * is running (for the spinner) and how each one went (for the toast). Shared by all of them, so there is
 * one and only one sync at a time.
 * [minSpinMs] keeps the spinner up long enough to be seen when a sync finishes in a blink.
 */
class SyncStatus(private val minSpinMs: Long = 0) {
    private val lock = Mutex()
    private val running = MutableStateFlow(false)
    private val reports = MutableSharedFlow<SyncEvent>(extraBufferCapacity = 8)

    val syncing: StateFlow<Boolean> = running.asStateFlow()

    /** Emits once per finished sync. Nothing is kept: whoever isn't listening (the app is closed) misses it. */
    val events: SharedFlow<SyncEvent> = reports.asSharedFlow()

    /** Runs [block] as the one sync, waiting for any other to finish first, with [syncing] on meanwhile. */
    suspend fun <T> exclusive(block: suspend () -> T): T = lock.withLock {
        running.value = true
        val started = System.currentTimeMillis()
        try {
            block()
        } finally {
            val shown = System.currentTimeMillis() - started
            if (shown < minSpinMs) delay(minSpinMs - shown)
            running.value = false
        }
    }

    fun report(event: SyncEvent) {
        reports.tryEmit(event)
    }
}
