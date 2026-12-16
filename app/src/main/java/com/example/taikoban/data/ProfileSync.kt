package com.example.taikoban.data

import com.example.taikoban.objects.MAX_NAME_LENGTH
import com.example.taikoban.objects.Profile
import org.json.JSONObject

/**
 * Puts the player's profile on the server so it shows on leaderboards: the display name and avatar
 * choices only. Nothing from the Google account (email, real name, photo) is sent or stored.
 */
class ProfileSync(private val api: SupabaseApi, private val auth: AuthRepository) {

    /** Uploads [profile] for the signed-in account. Returns false if signed out. Network failures throw. */
    suspend fun push(profile: Profile): Boolean {
        val account = auth.account.value as? Account.SignedIn ?: return false
        val token = auth.accessToken() ?: return false
        api.upsert("profiles", profileRow(account.uid, profile), token)
        return true
    }
}

/** The profiles row for [uid]. A blank name goes up as "Donder" (the server needs 1-16 characters). */
internal fun profileRow(uid: String, profile: Profile): JSONObject = JSONObject()
    .put("id", uid)
    .put("display_name", profile.name.trim().take(MAX_NAME_LENGTH).ifEmpty { DEFAULT_PUBLIC_NAME })
    .put("avatar", profile.avatar.name)
    .put("mochi_colour", profile.mochi.colour.name)
    .put("mochi_face", profile.mochi.face.name)
    .put("mochi_hat", profile.mochi.hat.name)

internal const val DEFAULT_PUBLIC_NAME = "Donder"
