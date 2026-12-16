package com.example.taikoban.data

import org.json.JSONObject

/**
 * A Supabase sign-in. [accessToken] is short-lived (about an hour) and authorises API calls;
 * [refreshToken] gets a new one. [expiresAt] is in epoch seconds.
 */
data class AuthSession(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
) {
    /** True if the access token runs out within [marginSeconds] of [now] (epoch seconds). */
    fun expiresSoon(now: Long, marginSeconds: Long = 60): Boolean = expiresAt - now <= marginSeconds

    fun toJson(): String = JSONObject()
        .put("userId", userId)
        .put("accessToken", accessToken)
        .put("refreshToken", refreshToken)
        .put("expiresAt", expiresAt)
        .toString()

    companion object {
        /** Our own stored form (see [toJson]). Null if it's damaged or from another version. */
        fun fromJson(json: String): AuthSession? = runCatching {
            val o = JSONObject(json)
            AuthSession(o.getString("userId"), o.getString("accessToken"), o.getString("refreshToken"), o.getLong("expiresAt"))
        }.getOrNull()

        /**
         * Supabase auth's token response. Uses `expires_at` when given, else now + `expires_in`.
         * Null if anything needed is missing.
         */
        fun fromTokenResponse(body: String, now: Long): AuthSession? = runCatching {
            val o = JSONObject(body)
            val expiresAt = if (o.has("expires_at")) o.getLong("expires_at") else now + o.getLong("expires_in")
            AuthSession(
                userId = o.getJSONObject("user").getString("id"),
                accessToken = o.getString("access_token"),
                refreshToken = o.getString("refresh_token"),
                expiresAt = expiresAt,
            )
        }.getOrNull()
    }
}
