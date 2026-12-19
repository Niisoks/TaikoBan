package com.example.taikoban.data

import androidx.room.withTransaction
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.User
import com.example.taikoban.objects.Verification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** How a sync went. [RETRY] means it couldn't finish (offline, server trouble): try again later. */
enum class SyncOutcome { DONE, RETRY, SKIPPED }

/** What a download brought. [ownUid]'s own scores go back into your list, everyone else's are just shown. */
class Download(
    val ownUid: String,
    val scores: List<RemoteScoreEntity>,
    val songs: List<SongEntity>,
    val profiles: List<RemoteProfileEntity>,
)

/** The device's side of syncing: what still has to go up, and somewhere to put what came down. */
interface SyncStore {
    suspend fun unsyncedSongs(): List<SongEntity>
    suspend fun unsyncedScores(): List<ScoreEntity>
    suspend fun markSongSynced(id: String)
    /** The server has [score]; it was saved as [verification]. Its proof photo, if any, is done with. */
    suspend fun markScoreSynced(score: ScoreEntity, verification: String)
    suspend fun readProof(score: ScoreEntity): ByteArray?
    /** Saves what came down, and returns how many records that added, changed or removed here. */
    suspend fun saveDownload(download: Download): Int
}

/**
 * Sends what was saved on this device to the server, then downloads everyone's scores, songs and
 * profiles so the leaderboards work offline. Does nothing unless the account [Account.syncs].
 * Scores and songs go up with client-made ids and "ignore duplicates", so sending one twice is harmless.
 */
class SyncRepository(
    private val api: SupabaseApi,
    private val auth: AuthRepository,
    private val store: SyncStore,
    private val status: SyncStatus = SyncStatus(),
) {
    /** Records sent in the sync that's running, for its [SyncEvent]. Only touched inside [SyncStatus.exclusive]. */
    private var sent = 0

    /** [manual]: the player pressed the sync button, so they're told how it went even when nothing changed. */
    suspend fun sync(manual: Boolean = false): SyncOutcome {
        // Tests (and anything else that set this) never reach the backend, whatever the account says.
        if (OfflineOnly.enabled) return SyncOutcome.SKIPPED
        val account = auth.account.value as? Account.SignedIn ?: return SyncOutcome.SKIPPED
        if (!account.syncs) return SyncOutcome.SKIPPED
        return status.exclusive {
            sent = 0
            var updated = 0
            var skipped = false
            val outcome = try {
                val token = auth.accessToken()
                if (token == null) {
                    skipped = true
                    SyncOutcome.SKIPPED
                } else {
                    upload(account.uid, token)
                    updated = download(account.uid, token)
                    SyncOutcome.DONE
                }
            } catch (e: IOException) {
                SyncOutcome.RETRY
            }
            if (!skipped) status.report(SyncEvent(outcome, sent, updated, manual))
            outcome
        }
    }

    private suspend fun upload(uid: String, token: String) {
        // Songs first, so a score never lands on the server before its song.
        for (song in store.unsyncedSongs()) {
            send("songs", song.toRow(), token) { store.markSongSynced(song.id) }
            sent++
        }
        for (score in store.unsyncedScores()) {
            sendScore(score, uid, token)
            sent++
        }
    }

    /**
     * A score with a proof photo: the photo goes first, then the score as PENDING pointing at it. A photo
     * the server won't take doesn't stop the score, it just goes up unverified. If the score itself is
     * refused for good, the photo is taken back off the server.
     */
    private suspend fun sendScore(score: ScoreEntity, uid: String, token: String) {
        var photoPath: String? = null
        val photo = score.proofPath?.let { store.readProof(score) }
        if (photo != null) {
            val path = "$uid/${score.id}.webp"
            try {
                api.uploadObject(PHOTO_BUCKET, path, photo, "image/webp", token)
                photoPath = path
            } catch (e: BackendException) {
                if (!e.isPermanent()) throw e
            }
        }
        try {
            api.upsert("scores", score.toRow(photoPath), token, ignoreDuplicates = true)
        } catch (e: BackendException) {
            if (!e.isPermanent()) throw e
            photoPath?.let { runCatching { api.deleteObject(PHOTO_BUCKET, it, token) } }
            store.markScoreSynced(score, "UNVERIFIED")
            return
        }
        store.markScoreSynced(score, if (photoPath != null) "PENDING" else "UNVERIFIED")
    }

    /**
     * Takes back the pending photo of a score the server has: deletes the file, then marks the score
     * unverified (in that order: the file can't be deleted once the score no longer points at it).
     * False if it couldn't be done, so the caller can say so and let the player retry.
     */
    suspend fun withdrawRemote(scoreId: String): Boolean {
        if (OfflineOnly.enabled) return false
        val account = auth.account.value as? Account.SignedIn ?: return false
        return try {
            val token = auth.accessToken() ?: return false
            api.deleteObject(PHOTO_BUCKET, "${account.uid}/$scoreId.webp", token)
            api.rpc("withdraw_photo", JSONObject().put("score_id", scoreId), token)
            true
        } catch (e: IOException) {
            false
        }
    }

    /**
     * Sends [row]. A refusal that retrying can't fix (a rule the server enforces, a duplicate title) is
     * given up on so it can't block the rest: it counts as done. Anything else is thrown to retry later.
     */
    private suspend fun send(table: String, row: JSONObject, token: String, done: suspend () -> Unit) {
        try {
            api.upsert(table, row, token, ignoreDuplicates = true)
        } catch (e: BackendException) {
            if (!e.isPermanent()) throw e
        }
        done()
    }

    /** Returns how many records the download changed on this device. */
    private suspend fun download(uid: String, token: String): Int {
        val profiles = api.select("profiles", "select=id,display_name,avatar,mochi_colour,mochi_face,mochi_hat&order=id", token)
        val songs = api.select("songs", "select=*&order=id", token)
        val scores = api.select("scores", "select=*&order=id", token)
        return store.saveDownload(
            Download(
                ownUid = uid,
                scores = scores.mapNotNull { it.toRemoteScore() },
                songs = songs.mapNotNull { it.toSongEntity() },
                profiles = profiles.mapNotNull { it.toRemoteProfile() },
            )
        )
    }

    private fun BackendException.isPermanent(): Boolean {
        val code = code ?: return false
        // The rate limit is a plain error from the database: it clears with time.
        return code in 400..499 && code !in RETRYABLE && message?.contains("Too many", ignoreCase = true) != true
    }

    private companion object {
        val RETRYABLE = setOf(401, 408, 429)
        const val PHOTO_BUCKET = "score-photos"
    }
}

/** Keeps [LocalDatabase]'s outbox and downloads. */
class RoomSyncStore(private val db: LocalDatabase, private val files: ProofFiles) : SyncStore {
    override suspend fun unsyncedSongs() = db.songs().unsynced()
    override suspend fun unsyncedScores() = db.scores().unsynced()
    override suspend fun markSongSynced(id: String) = db.songs().markSynced(id)
    override suspend fun markScoreSynced(score: ScoreEntity, verification: String) {
        db.scores().markSynced(score.id, verification)
        score.proofPath?.let(files::delete)
    }

    override suspend fun readProof(score: ScoreEntity): ByteArray? = score.proofPath?.let(files::read)

    override suspend fun saveDownload(download: Download): Int = db.withTransaction {
        var changed = 0
        val (own, others) = download.scores.partition { it.userId == download.ownUid }

        // Your scores: ones the server has that this device doesn't, or whose verification changed.
        val ownHere = db.scores().verifications().associate { it.id to it.state }
        changed += own.count { ownHere[it.id] == null || ownHere[it.id] != it.verification }
        db.scores().insertDownloaded(own.map { it.toOwnScore() })
        // Already-saved scores keep their place, but an admin's decision on them comes through.
        own.forEach { db.scores().setVerification(it.id, it.verification) }

        // Everyone else's: added, changed or gone.
        val othersHere = db.remote().verifications().associate { it.id to it.state }
        val othersNow = others.associate { it.id to it.verification }
        changed += othersNow.count { (id, verification) -> othersHere[id] != verification }
        changed += othersHere.keys.count { it !in othersNow }
        db.remote().deleteScores()
        db.remote().insertScores(others)

        val profilesHere = db.remote().profilesOnce().associateBy { it.id }
        changed += download.profiles.count { profilesHere[it.id] != it }
        changed += profilesHere.keys.count { id -> download.profiles.none { it.id == id } }
        db.remote().deleteProfiles()
        db.remote().insertProfiles(download.profiles)

        // A song that's still waiting to go up isn't replaced by the server's copy.
        val waiting = db.songs().unsyncedIds().toSet()
        val songs = download.songs.filter { it.id !in waiting }
        val songsHere = db.songs().verifications().associate { it.id to it.state }
        changed += songs.count { songsHere[it.id] != it.verification }
        db.songs().insertDownloaded(songs)
        changed
    }
}

/** A downloaded play by someone else, on the song [songUid]. */
data class RemotePlay(val songUid: String, val entry: ScoreBoardEntry)

/**
 * Everyone else's downloaded plays. [downloaded] is whether anything has come down from the server at
 * all (even just profiles): from then on the boards show real players, however few, instead of placeholders.
 */
data class RemoteBoard(val plays: List<RemotePlay>, val downloaded: Boolean)

/** Everyone else's downloaded plays, and again whenever they change. */
class RoomRemoteStore(private val dao: RemoteDao) {
    fun board(): Flow<RemoteBoard> = combine(dao.scores(), dao.profiles()) { scores, profiles ->
        val users = profiles.associate { it.id to it.toUser() }
        val plays = scores.mapNotNull { row ->
            val score = row.toScore() ?: return@mapNotNull null
            RemotePlay(
                row.songUid,
                ScoreBoardEntry(
                    score = score,
                    user = users[row.userId] ?: User(row.userId, DEFAULT_PUBLIC_NAME, null),
                    type = PeripheralType.values().firstOrNull { it.name == row.peripheral } ?: PeripheralType.UNKNOWN,
                    submittedAt = row.submittedAt,
                    verification = Verification.values().firstOrNull { it.name == row.verification } ?: Verification.UNVERIFIED,
                    id = row.id,
                ),
            )
        }
        RemoteBoard(plays, downloaded = scores.isNotEmpty() || profiles.isNotEmpty())
    }
}

// --- Rows going up --------------------------------------------------------------------------

/**
 * The scores row. No user id: the server sets that. Verification is only sent as PENDING, with the
 * uploaded photo's path; the server refuses anything else a client might send.
 */
internal fun ScoreEntity.toRow(photoPath: String? = null): JSONObject = JSONObject()
    .put("id", id)
    .put("song_id", songUid)
    .put("difficulty", difficulty)
    .put("good", good)
    .put("ok", ok)
    .put("bad", bad)
    .put("points", points)
    .put("combo", combo)
    .put("drum_roll", drumRoll)
    .put("gauge", gauge.toDouble())
    .put("crown", crown)
    .put("rank", rank ?: JSONObject.NULL)
    .put("best_increase", bestIncrease ?: JSONObject.NULL)
    .put("peripheral", peripheral)
    .put("submitted_at", formatTime(submittedAt))
    .also {
        if (photoPath != null) it.put("verification", "PENDING").put("photo_path", photoPath)
    }

internal fun SongEntity.toRow(): JSONObject = JSONObject()
    .put("id", id)
    .put("en_name", enName)
    .put("jp_name", jpName)
    .put("artist", artist)
    .put("series", series)
    .put("genre", genre)
    .put("easy", easy)
    .put("medium", medium)
    .put("hard", hard)
    .put("extreme", extreme)
    .put("extra_extreme", extraExtreme ?: JSONObject.NULL)

// --- Rows coming down -----------------------------------------------------------------------

internal fun JSONObject.toRemoteScore(): RemoteScoreEntity? = runCatching {
    RemoteScoreEntity(
        id = getString("id"),
        userId = getString("user_id"),
        songUid = getString("song_id"),
        difficulty = getString("difficulty"),
        good = getInt("good"),
        ok = getInt("ok"),
        bad = getInt("bad"),
        points = getInt("points"),
        combo = getInt("combo"),
        drumRoll = getInt("drum_roll"),
        gauge = getDouble("gauge").toFloat(),
        crown = getString("crown"),
        rank = optStringOrNull("rank"),
        bestIncrease = if (isNull("best_increase")) null else getInt("best_increase"),
        peripheral = getString("peripheral"),
        submittedAt = parseTime(getString("submitted_at")),
        verification = getString("verification"),
    )
}.getOrNull()

internal fun JSONObject.toSongEntity(): SongEntity? = runCatching {
    SongEntity(
        id = getString("id"),
        enName = getString("en_name"),
        jpName = getString("jp_name"),
        artist = getString("artist"),
        series = getString("series"),
        genre = getString("genre"),
        easy = getInt("easy"),
        medium = getInt("medium"),
        hard = getInt("hard"),
        extreme = getInt("extreme"),
        extraExtreme = if (isNull("extra_extreme")) null else getInt("extra_extreme"),
        verification = getString("verification"),
        addedAt = parseTime(getString("created_at")),
        synced = true,
    )
}.getOrNull()

internal fun JSONObject.toRemoteProfile(): RemoteProfileEntity? = runCatching {
    RemoteProfileEntity(
        id = getString("id"),
        displayName = getString("display_name"),
        avatar = getString("avatar"),
        mochiColour = optStringOrNull("mochi_colour"),
        mochiFace = optStringOrNull("mochi_face"),
        mochiHat = optStringOrNull("mochi_hat"),
    )
}.getOrNull()

private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

internal fun RemoteScoreEntity.toOwnScore() = ScoreEntity(
    id = id, songUid = songUid, difficulty = difficulty, good = good, ok = ok, bad = bad, points = points,
    combo = combo, drumRoll = drumRoll, gauge = gauge, crown = crown, rank = rank, bestIncrease = bestIncrease,
    peripheral = peripheral, submittedAt = submittedAt, verification = verification, synced = true,
)

/** Null if the row names a difficulty or crown this version doesn't know. */
internal fun RemoteScoreEntity.toScore(): Score? {
    val level = DifficultyLevel.values().firstOrNull { it.name == difficulty } ?: return null
    val pass = PassStatus.values().firstOrNull { it.name == crown } ?: return null
    return Score(
        good = good, ok = ok, bad = bad, points = points, combo = combo, drumRoll = drumRoll,
        tamaashiGauge = gauge, passStatus = pass, difficultyLevel = level,
        scoreRank = rank?.let { name -> ScoreRank.values().firstOrNull { it.name == name } },
        bestScoreIncrease = bestIncrease,
    )
}

/** Avatar choices are enum names; one this version doesn't know (or the old one, from before the drum) falls back to the drum. */
internal fun RemoteProfileEntity.toUser(): User {
    val mochi = if (avatar == "MOCHI") {
        val colour = MochiColour.values().firstOrNull { it.name == mochiColour }
        val face = MochiFace.values().firstOrNull { it.name == mochiFace }
        val hat = MochiHat.values().firstOrNull { it.name == mochiHat }
        if (colour != null && face != null && hat != null) MochiLook(colour, face, hat) else null
    } else {
        null
    }
    return User(id, displayName, null, mochi)
}

// --- Times: the server speaks ISO 8601 (java.time needs API 26, the app supports 24) ---------

internal fun formatTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(millis)

/** Reads times like `2026-12-19T10:11:12.123456+00:00`, with or without the fraction. */
internal fun parseTime(text: String): Long {
    val whole = text.replace(Regex("\\.\\d+"), "").replace("Z", "+00:00")
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(whole)?.time ?: throw IOException("Bad time: $text")
}
