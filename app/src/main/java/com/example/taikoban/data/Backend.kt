package com.example.taikoban.data

import android.content.Context
import com.example.taikoban.BuildConfig

/** The app's one connection to Supabase, made on first use. Settings come from BuildConfig (local.properties). */
object Backend {
    @Volatile
    private var instance: Parts? = null

    class Parts(
        val api: SupabaseApi,
        val auth: AuthRepository,
        val profiles: ProfileSync,
        val google: GoogleSignIn,
        /** Shared by every sync (the button, the app, the background job): the spinner and the toast read it. */
        val syncStatus: SyncStatus,
    )

    fun get(context: Context): Parts = instance ?: synchronized(this) {
        instance ?: run {
            val api = SupabaseApi(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            val auth = AuthRepository(api, KeystoreSessionStore(context.applicationContext))
            Parts(api, auth, ProfileSync(api, auth), GoogleSignIn(BuildConfig.GOOGLE_WEB_CLIENT_ID), SyncStatus(minSpinMs = 700))
        }.also { instance = it }
    }
}
