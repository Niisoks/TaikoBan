package com.example.taikoban.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** An HTTP response: [code] and the body as text. */
data class HttpResult(val code: Int, val body: String, val bytes: ByteArray = ByteArray(0)) {
    val ok: Boolean get() = code in 200..299
}

/** A failed call, with Supabase's message when it sent one. Never contains a token. */
class BackendException(message: String, val code: Int? = null) : IOException(message)

/**
 * The few Supabase calls the app makes, over plain HTTPS (no SDK). [url] and [publishableKey] come
 * from BuildConfig; the publishable key is public by design, the access tokens are what authorise.
 */
open class SupabaseApi(private val url: String, private val publishableKey: String) {

    val configured: Boolean get() = url.startsWith("https://") && publishableKey.isNotBlank()

    /** Signs in with a Google ID token. [nonce] is the raw nonce whose SHA-256 was given to Google. */
    open suspend fun signInWithGoogle(idToken: String, nonce: String, now: Long): AuthSession {
        val body = JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", nonce)
        return session(post("/auth/v1/token?grant_type=id_token", body.toString(), token = null), now)
    }

    open suspend fun refresh(refreshToken: String, now: Long): AuthSession {
        val body = JSONObject().put("refresh_token", refreshToken)
        return session(post("/auth/v1/token?grant_type=refresh_token", body.toString(), token = null), now)
    }

    /** Ends this session on the server too. Failures are ignored by the caller: signing out locally always works. */
    open suspend fun signOut(accessToken: String) {
        post("/auth/v1/logout", "{}", token = accessToken)
    }

    /**
     * Inserts or updates [row] in [table] (PostgREST upsert on the primary key). With [ignoreDuplicates]
     * a row that's already there is left alone instead: for tables with no update rule (scores, songs),
     * where re-sending after a dropped connection must be harmless.
     */
    open suspend fun upsert(table: String, row: JSONObject, accessToken: String, ignoreDuplicates: Boolean = false) {
        val resolution = if (ignoreDuplicates) "ignore-duplicates" else "merge-duplicates"
        val result = request("POST", "/rest/v1/$table", row.toString(), accessToken, mapOf("Prefer" to "resolution=$resolution,return=minimal"))
        if (!result.ok) throw failure(result)
    }

    /** Every row of [table] matching [query] (PostgREST filters, e.g. `select=id,name`), fetched a page at a time. */
    open suspend fun select(table: String, query: String, accessToken: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        var offset = 0
        while (true) {
            val result = request("GET", "/rest/v1/$table?$query&limit=$PAGE_SIZE&offset=$offset", null, accessToken, emptyMap())
            if (!result.ok) throw failure(result)
            val page = try {
                JSONArray(result.body)
            } catch (e: JSONException) {
                throw BackendException("Unexpected response from $table", result.code)
            }
            for (i in 0 until page.length()) rows += page.getJSONObject(i)
            if (page.length() < PAGE_SIZE) return rows
            offset += PAGE_SIZE
        }
    }

    /**
     * Puts [bytes] in the storage [bucket] at [path]. A file that's already there counts as done
     * (re-sending after a dropped connection), because the rules let you add and delete but not overwrite.
     */
    open suspend fun uploadObject(bucket: String, path: String, bytes: ByteArray, contentType: String, accessToken: String) {
        val result = exchange("POST", "/storage/v1/object/$bucket/$path", bytes, contentType, accessToken, emptyMap())
        if (!result.ok && !(result.code == 409 || result.body.contains("Duplicate"))) throw failure(result)
    }

    /** Deletes a stored file. One that's already gone counts as done. */
    open suspend fun deleteObject(bucket: String, path: String, accessToken: String) {
        val result = exchange("DELETE", "/storage/v1/object/$bucket/$path", null, JSON, accessToken, emptyMap())
        if (!result.ok && result.code != 404 && !result.body.contains("not_found")) throw failure(result)
    }

    /** A stored file's bytes, or null if there's no such file. Needs the rules to let this account read it. */
    open suspend fun downloadObject(bucket: String, path: String, accessToken: String): ByteArray? {
        val result = exchange("GET", "/storage/v1/object/authenticated/$bucket/$path", null, JSON, accessToken, emptyMap())
        if (result.code == 404 || result.body.contains("not_found")) return null
        if (!result.ok) throw failure(result)
        return result.bytes
    }

    /** Calls the database function [name] and returns what it answered (JSON text, like `true`). */
    open suspend fun rpcResult(name: String, arguments: JSONObject, accessToken: String): String {
        val result = request("POST", "/rest/v1/rpc/$name", arguments.toString(), accessToken, emptyMap())
        if (!result.ok) throw failure(result)
        return result.body
    }

    /** Calls the Edge Function [name]. Its error message is in the exception when it refuses. */
    open suspend fun callFunction(name: String, body: JSONObject, accessToken: String) {
        val result = request("POST", "/functions/v1/$name", body.toString(), accessToken, emptyMap())
        if (!result.ok) throw failure(result)
    }

    /** Calls the database function [name] with [arguments]. */
    open suspend fun rpc(name: String, arguments: JSONObject, accessToken: String) {
        val result = request("POST", "/rest/v1/rpc/$name", arguments.toString(), accessToken, emptyMap())
        if (!result.ok) throw failure(result)
    }

    private fun session(result: HttpResult, now: Long): AuthSession {
        if (!result.ok) throw failure(result)
        return AuthSession.fromTokenResponse(result.body, now) ?: throw BackendException("Unexpected sign-in response", result.code)
    }

    private fun failure(result: HttpResult): BackendException {
        val message = runCatching {
            val o = JSONObject(result.body)
            o.optString("msg").ifBlank { o.optString("message") }.ifBlank { o.optString("error_description") }.ifBlank { o.optString("error") }
        }.getOrNull().orEmpty().ifBlank { "HTTP ${result.code}" }
        return BackendException(message, result.code)
    }

    private suspend fun post(path: String, body: String, token: String?) = request("POST", path, body, token, emptyMap())

    protected open suspend fun request(method: String, path: String, body: String?, token: String?, headers: Map<String, String>): HttpResult =
        exchange(method, path, body?.toByteArray(), JSON, token, headers)

    private suspend fun exchange(
        method: String,
        path: String,
        body: ByteArray?,
        contentType: String,
        token: String?,
        headers: Map<String, String>,
    ): HttpResult =
        withContext(Dispatchers.IO) {
            if (!configured) throw BackendException("The backend isn't set up in this build")
            val connection = URL(url.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("apikey", publishableKey)
                connection.setRequestProperty("Content-Type", contentType)
                token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
                if (body != null) {
                    connection.doOutput = true
                    connection.outputStream.use { it.write(body) }
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                HttpResult(code, String(bytes, Charsets.UTF_8), bytes)
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MS = 15_000
        const val PAGE_SIZE = 1000
        const val JSON = "application/json"
    }
}
