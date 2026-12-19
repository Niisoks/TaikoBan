package com.example.taikoban

import android.app.Application
import com.example.taikoban.data.DemoMode

class TaikoBanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before anything opens the database or the backend, including background sync.
        DemoMode.start(this)
    }
}
