package com.example.taikoban

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import com.example.taikoban.data.OfflineOnly

/** Runs every device test on the offline account, so tests never reach the backend. */
class OfflineTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        // Before the app starts, so nothing can sign in first.
        OfflineOnly.enabled = true
        super.onCreate(arguments)
    }
}
