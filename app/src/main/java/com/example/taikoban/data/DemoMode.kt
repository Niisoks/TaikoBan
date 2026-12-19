package com.example.taikoban.data

import android.content.Context
import android.content.Intent
import android.os.Process
import com.example.taikoban.BuildConfig

/**
 * Which copy of the on-device data (database, profile) this run uses, so tests and the demo never
 * touch the player's own scores: "" is theirs, "-demo" is demo mode, "-test" is device tests.
 */
object DataSpace {
    val suffix: String
        get() = when {
            DemoMode.active -> "-demo"
            OfflineOnly.enabled -> "-test"
            else -> ""
        }
}

/**
 * Debug builds only: a switch on the profile screen that runs the app on a separate, throwaway copy of
 * the data with the placeholder players. It's offline only, so nothing in it is ever sent anywhere, and
 * it never sees the signed-in account's data. Switching restarts the app, because the database is opened
 * once per process. Device tests ignore the switch (they have their own "-test" data).
 */
object DemoMode {
    private const val FILE = "mode"
    private const val KEY = "demo"

    @Volatile
    var active: Boolean = false
        private set

    /** Whether the switch is on in this build, whatever's running. */
    fun isSwitchedOn(context: Context): Boolean = BuildConfig.DEBUG && prefs(context).getBoolean(KEY, false)

    /** Call first thing in the process (the Application), before anything opens data or the backend. */
    fun start(context: Context) {
        if (OfflineOnly.enabled || !isSwitchedOn(context)) return
        active = true
        OfflineOnly.enabled = true
    }

    /** Turns demo mode on or off and restarts the app so it takes effect. */
    fun switchTo(context: Context, on: Boolean) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().putBoolean(KEY, on).commit()
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Process.killProcess(Process.myPid())
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
