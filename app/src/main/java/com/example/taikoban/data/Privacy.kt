package com.example.taikoban.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

/** The device's side of leaving: what to forget about the server once the account is gone. */
interface AccountStore {
    suspend fun forgetServer()
}

class RoomAccountStore(private val db: LocalDatabase) : AccountStore {
    override suspend fun forgetServer() = db.withTransaction {
        // Your scores stay on this device, but the server no longer has them: a new account can send them
        // again, and what an admin once said about them went with the old account.
        db.scores().forgetServer()
        // Other players' downloaded plays and profiles aren't yours to keep around once you've left.
        db.remote().deleteScores()
        db.remote().deleteProfiles()
    }
}

/**
 * Deletes the signed-in account: the `delete-account` function removes the photos and then the account,
 * which takes the profile and scores with it. Songs you added stay, without an owner. Then this signs out
 * and makes the local scores ready to be sent again. Failures throw [java.io.IOException] and change nothing.
 */
class AccountDeletion(
    private val api: SupabaseApi,
    private val auth: AuthRepository,
    private val store: AccountStore,
) {
    suspend fun delete() {
        if (OfflineOnly.enabled || auth.account.value !is Account.SignedIn) throw BackendException("Sign in first")
        val token = auth.accessToken() ?: throw BackendException("Sign in first")
        api.callFunction("delete-account", JSONObject().put("confirm", true), token)
        // The account is gone, so telling the server we've signed out will fail; signing out here is what counts.
        auth.signOut()
        store.forgetServer()
    }
}

/**
 * Everything the server holds about the signed-in account, as readable JSON (the right to a copy of
 * your data): the profile, every score, and the songs you added. Proof photos are only listed by their
 * path: they're deleted after review, or after 30 days.
 */
class DataExport(private val api: SupabaseApi, private val auth: AuthRepository) {
    suspend fun build(now: Long = System.currentTimeMillis()): String {
        val account = auth.account.value as? Account.SignedIn
        if (OfflineOnly.enabled || account == null) throw BackendException("Sign in first")
        val token = auth.accessToken() ?: throw BackendException("Sign in first")
        val uid = account.uid
        return JSONObject()
            .put("exportedAt", formatTime(now))
            .put("accountId", uid)
            .put("profile", api.select("profiles", "select=*&id=eq.$uid&order=id", token).toJson())
            .put("scores", api.select("scores", "select=*&user_id=eq.$uid&order=id", token).toJson())
            .put("songsYouAdded", api.select("songs", "select=*&added_by=eq.$uid&order=id", token).toJson())
            .toString(2)
    }

    private fun List<JSONObject>.toJson() = JSONArray(this)
}
