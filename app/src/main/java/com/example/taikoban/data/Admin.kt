package com.example.taikoban.data

import org.json.JSONObject
import java.io.IOException

/** A score waiting for an admin, as the player sent it. */
data class PendingScore(
    val id: String,
    val playerName: String,
    val songUid: String,
    val difficulty: String,
    val points: Int,
    val good: Int,
    val ok: Int,
    val bad: Int,
    val combo: Int,
    val drumRoll: Int,
    val gauge: Float,
    val crown: String,
    /** Where the proof photo is in storage; null if it has gone. */
    val photoPath: String?,
)

/** A song a player added, waiting for an admin. */
data class PendingSong(
    val id: String,
    val enName: String,
    val jpName: String,
    val artist: String,
    val series: String,
    val genre: String,
    /** Easy, Medium, Hard, Extreme and Extreme+ (if any), as stars. */
    val stars: List<Int?>,
)

data class AdminQueue(val scores: List<PendingScore>, val songs: List<PendingSong>)

/**
 * What an admin does: asks the server whether they are one, reads what's waiting, looks at the photos
 * and approves or declines through the `review` function. Nothing here decides anything: the server
 * checks the caller is an admin every time, so a modified app gets nowhere. Failures throw [IOException].
 */
class AdminRepository(
    private val api: SupabaseApi,
    private val auth: AuthRepository,
    /** Called after a review changed something on the server, so this device catches up with a sync. */
    private val onChanged: () -> Unit = {},
) {

    /** Whether the signed-in account is an admin. False when signed out or offline-only. */
    suspend fun isAdmin(): Boolean {
        val token = token() ?: return false
        return api.rpcResult("is_admin", JSONObject(), token).trim() == "true"
    }

    suspend fun queue(): AdminQueue {
        val token = token() ?: throw BackendException("Sign in first")
        val scores = api.select("scores", "select=*&verification=eq.PENDING&order=created_at", token)
        val songs = api.select("songs", "select=*&verification=eq.UNVERIFIED&order=created_at", token)
        val names = if (scores.isEmpty()) emptyMap() else {
            // A row that's missing fields is skipped here and below, not allowed to break the whole screen.
            val ids = scores.mapNotNull { it.optString("user_id").ifEmpty { null } }.distinct().joinToString(",")
            api.select("profiles", "select=id,display_name&id=in.($ids)", token)
                .mapNotNull { row -> runCatching { row.getString("id") to row.getString("display_name") }.getOrNull() }
                .toMap()
        }
        return AdminQueue(
            scores = scores.mapNotNull { it.toPendingScore(names) },
            songs = songs.mapNotNull { it.toPendingSong() },
        )
    }

    /** The proof photo's bytes, or null if it's gone. */
    suspend fun photo(path: String): ByteArray? {
        val token = token() ?: throw BackendException("Sign in first")
        return api.downloadObject("score-photos", path, token)
    }

    /** Approves or declines. Throws if the server refuses (not an admin, already reviewed, ...). */
    suspend fun review(kind: ReviewKind, id: String, approve: Boolean) =
        send(kind, id, if (approve) ReviewAction.APPROVE else ReviewAction.DECLINE)

    /** [action] on any score, whatever state it's in. Throws if the server refuses. */
    suspend fun moderateScore(id: String, action: ReviewAction) = send(ReviewKind.SCORE, id, action)

    private suspend fun send(kind: ReviewKind, id: String, action: ReviewAction) {
        val token = token() ?: throw BackendException("Sign in first")
        val body = JSONObject().put("kind", kind.wire).put("id", id).put("decision", action.wire)
        api.callFunction("review", body, token)
        onChanged()
    }

    private suspend fun token(): String? {
        if (OfflineOnly.enabled || auth.account.value !is Account.SignedIn) return null
        return auth.accessToken()
    }
}

enum class ReviewKind(val wire: String) { SCORE("score"), SONG("song") }

/** What an admin can decide. Approve and decline are for the review queue, the rest work on any score. */
enum class ReviewAction(val wire: String) {
    APPROVE("approve"), DECLINE("decline"), VERIFY("verify"), UNVERIFY("unverify"), DELETE("delete")
}

/** The device's copy of a score the server has, which changes straight after an admin's decision. */
interface ModerationStore {
    suspend fun setVerification(scoreId: String, verification: String)
    suspend fun delete(scoreId: String)
}

/**
 * An admin correcting a score from the leaderboard: verify it (no photo needed), take its verification
 * away, or delete it. The server does it and checks the caller is an admin; then the same change is
 * made here, so the leaderboard updates at once instead of at the next sync.
 */
class ScoreModeration(private val admin: AdminRepository, private val store: ModerationStore) {
    suspend fun apply(scoreId: String, action: ReviewAction) {
        require(action == ReviewAction.VERIFY || action == ReviewAction.UNVERIFY || action == ReviewAction.DELETE)
        admin.moderateScore(scoreId, action)
        when (action) {
            ReviewAction.VERIFY -> store.setVerification(scoreId, "VERIFIED")
            ReviewAction.UNVERIFY -> store.setVerification(scoreId, "UNVERIFIED")
            else -> store.delete(scoreId)
        }
    }
}

class RoomModerationStore(private val db: LocalDatabase) : ModerationStore {
    // The score is in one of these two (yours, or someone else's); the other change does nothing.
    override suspend fun setVerification(scoreId: String, verification: String) {
        db.scores().setVerification(scoreId, verification)
        db.remote().setVerification(scoreId, verification)
    }

    override suspend fun delete(scoreId: String) {
        db.scores().deleteSynced(scoreId)
        db.remote().delete(scoreId)
    }
}

internal fun JSONObject.toPendingScore(names: Map<String, String>): PendingScore? = runCatching {
    PendingScore(
        id = getString("id"),
        playerName = names[optString("user_id")] ?: DEFAULT_PUBLIC_NAME,
        songUid = getString("song_id"),
        difficulty = getString("difficulty"),
        points = getInt("points"),
        good = getInt("good"),
        ok = getInt("ok"),
        bad = getInt("bad"),
        combo = getInt("combo"),
        drumRoll = getInt("drum_roll"),
        gauge = getDouble("gauge").toFloat(),
        crown = getString("crown"),
        photoPath = if (isNull("photo_path")) null else getString("photo_path"),
    )
}.getOrNull()

internal fun JSONObject.toPendingSong(): PendingSong? = runCatching {
    PendingSong(
        id = getString("id"),
        enName = getString("en_name"),
        jpName = getString("jp_name"),
        artist = getString("artist"),
        series = getString("series"),
        genre = getString("genre"),
        stars = listOf("easy", "medium", "hard", "extreme", "extra_extreme").map { if (isNull(it)) null else getInt(it) },
    )
}.getOrNull()
