package com.example.taikoban.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.Verification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Everything the app keeps on the device, apart from the profile. Bump the version with a migration
 * when the tables change; the schema for each version is exported to `app/schemas`.
 *
 * - 1: scores
 * - 2: scores.verification, songs (added by players)
 * - 4: `scores.proofPath` (the proof photo waiting to be sent)
 * - 3: `synced` on scores and songs (the outbox: what still has to go to the server), and what was
 *   downloaded: other players' scores and profiles
 */
@Database(
    entities = [ScoreEntity::class, SongEntity::class, RemoteScoreEntity::class, RemoteProfileEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun scores(): ScoreDao
    abstract fun songs(): SongDao
    abstract fun remote(): RemoteDao

    companion object {
        const val FILE = "taikoban.db"

        /** The database file for this run: your own, the demo's or the tests' (see [DataSpace]). */
        fun fileName(): String = FILE.replace(".db", DataSpace.suffix + ".db")

        @Volatile
        private var instance: LocalDatabase? = null

        fun get(context: Context): LocalDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, LocalDatabase::class.java, fileName())
                .build()
                .also { instance = it }
        }
    }
}

/** Enums are saved by name, so don't rename their values. */
@Entity(tableName = "scores", indices = [Index("songUid")])
data class ScoreEntity(
    @PrimaryKey val id: String,
    val songUid: String,
    val difficulty: String,
    val good: Int,
    val ok: Int,
    val bad: Int,
    val points: Int,
    val combo: Int,
    val drumRoll: Int,
    val gauge: Float,
    val crown: String,
    val rank: String?,
    val bestIncrease: Int?,
    val peripheral: String,
    val submittedAt: Long,
    // Scores from version 1 had no photo, so they're unverified.
    @ColumnInfo(defaultValue = "UNVERIFIED") val verification: String,
    /** False until the server has it. Everything already saved when this column arrived is sent. */
    @ColumnInfo(defaultValue = "0") val synced: Boolean = false,
    /** Where the proof photo is on this device until it has been sent (then null). */
    val proofPath: String? = null,
)

/** Someone else's score, downloaded. Yours stay in [ScoreEntity] (marked synced). */
@Entity(tableName = "remote_scores", indices = [Index("songUid")])
data class RemoteScoreEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val songUid: String,
    val difficulty: String,
    val good: Int,
    val ok: Int,
    val bad: Int,
    val points: Int,
    val combo: Int,
    val drumRoll: Int,
    val gauge: Float,
    val crown: String,
    val rank: String?,
    val bestIncrease: Int?,
    val peripheral: String,
    val submittedAt: Long,
    val verification: String,
)

/** A player's public profile, downloaded. */
@Entity(tableName = "remote_profiles")
data class RemoteProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val avatar: String,
    val mochiColour: String?,
    val mochiFace: String?,
    val mochiHat: String?,
)

/** A song a player added. Enums are saved by name, so don't rename their values. */
@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val enName: String,
    val jpName: String,
    val artist: String,
    val series: String,
    val genre: String,
    val easy: Int,
    val medium: Int,
    val hard: Int,
    val extreme: Int,
    val extraExtreme: Int?,
    val verification: String,
    /** Epoch milliseconds. */
    val addedAt: Long,
    /** False until the server has it. Songs downloaded from the server are saved as synced. */
    @ColumnInfo(defaultValue = "0") val synced: Boolean = false,
)

/** A row's id and one of its states, for working out what a download changed. */
data class IdState(val id: String, val state: String)

@Dao
interface ScoreDao {
    @Query("SELECT * FROM scores ORDER BY submittedAt, id")
    fun all(): Flow<List<ScoreEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(vararg scores: ScoreEntity)

    @Query("DELETE FROM scores")
    suspend fun deleteAll()

    @Query("SELECT * FROM scores WHERE synced = 0 ORDER BY submittedAt, id")
    suspend fun unsynced(): List<ScoreEntity>

    /** The server has it. [verification] is what it was saved as; the proof photo has been sent or dropped. */
    @Query("UPDATE scores SET synced = 1, verification = :verification, proofPath = NULL WHERE id = :id")
    suspend fun markSynced(id: String, verification: String)

    @Query("SELECT id, verification AS state FROM scores")
    suspend fun verifications(): List<IdState>

    /** The account is gone: everything the server had is gone, so it all waits to be sent again, unverified. */
    @Query("UPDATE scores SET synced = 0, verification = 'UNVERIFIED', proofPath = NULL WHERE synced = 1")
    suspend fun forgetServer()

    /** A score the server no longer has. */
    @Query("DELETE FROM scores WHERE id = :id AND synced = 1")
    suspend fun deleteSynced(id: String)

    /** The proof photo was taken back: the score stays, unverified. */
    @Query("UPDATE scores SET verification = 'UNVERIFIED', proofPath = NULL WHERE id = :id")
    suspend fun withdrawProof(id: String)

    /** Your scores that came back from the server (a new phone, say). What's already here is left alone. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDownloaded(scores: List<ScoreEntity>)

    /** An admin's decision on a score you sent. */
    @Query("UPDATE scores SET verification = :verification WHERE id = :id AND synced = 1")
    suspend fun setVerification(id: String, verification: String)
}

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY addedAt, id")
    fun all(): Flow<List<SongEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(vararg songs: SongEntity)

    @Query("DELETE FROM songs")
    suspend fun deleteAll()

    @Query("SELECT * FROM songs WHERE synced = 0 ORDER BY addedAt, id")
    suspend fun unsynced(): List<SongEntity>

    @Query("UPDATE songs SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("SELECT id FROM songs WHERE synced = 0")
    suspend fun unsyncedIds(): List<String>

    @Query("SELECT id, verification AS state FROM songs")
    suspend fun verifications(): List<IdState>

    /** Songs from the server: they replace what's here, which is how a verified song shows as verified. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownloaded(songs: List<SongEntity>)
}

@Dao
interface RemoteDao {
    @Query("SELECT * FROM remote_scores")
    fun scores(): Flow<List<RemoteScoreEntity>>

    @Query("SELECT * FROM remote_profiles")
    fun profiles(): Flow<List<RemoteProfileEntity>>

    @Query("SELECT id, verification AS state FROM remote_scores")
    suspend fun verifications(): List<IdState>

    @Query("SELECT * FROM remote_profiles")
    suspend fun profilesOnce(): List<RemoteProfileEntity>

    @Query("UPDATE remote_scores SET verification = :verification WHERE id = :id")
    suspend fun setVerification(id: String, verification: String)

    @Query("DELETE FROM remote_scores WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM remote_scores")
    suspend fun deleteScores()

    @Query("DELETE FROM remote_profiles")
    suspend fun deleteProfiles()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScores(scores: List<RemoteScoreEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfiles(profiles: List<RemoteProfileEntity>)
}

/** Keeps the player's scores in [LocalDatabase]. */
class RoomScoreStore(private val dao: ScoreDao, private val onSaved: () -> Unit = {}) : ScoreStore {
    override fun saved(): Flow<List<SavedScore>> = dao.all().map { rows -> rows.mapNotNull { it.toSaved() } }

    override suspend fun add(score: SavedScore) {
        dao.insert(score.toEntity())
        onSaved()
    }
}

/** Keeps the songs players added in [LocalDatabase]. */
class RoomSongStore(
    private val dao: SongDao,
    private val now: () -> Long = System::currentTimeMillis,
    private val onSaved: () -> Unit = {},
) : SongStore {
    override fun saved(): Flow<List<Song>> = dao.all().map { rows -> rows.mapNotNull { it.toSong() } }

    override suspend fun add(song: Song) {
        dao.insert(song.toEntity(now()))
        onSaved()
    }
}

internal fun SavedScore.toEntity() = ScoreEntity(
    id = id,
    songUid = songUid,
    difficulty = score.difficultyLevel.name,
    good = score.good,
    ok = score.ok,
    bad = score.bad,
    points = score.points,
    combo = score.combo,
    drumRoll = score.drumRoll,
    gauge = score.tamaashiGauge,
    crown = score.passStatus.name,
    rank = score.scoreRank?.name,
    bestIncrease = score.bestScoreIncrease,
    peripheral = peripheral.name,
    submittedAt = submittedAt,
    verification = verification.name,
    synced = synced,
    proofPath = proofPath,
)

/** Null if the row names a difficulty or crown this version doesn't know (say, saved by a newer one). */
internal fun ScoreEntity.toSaved(): SavedScore? {
    val difficultyLevel = enumOrNull<DifficultyLevel>(difficulty) ?: return null
    val passStatus = enumOrNull<PassStatus>(crown) ?: return null
    return SavedScore(
        id = id,
        songUid = songUid,
        score = Score(
            good = good,
            ok = ok,
            bad = bad,
            points = points,
            combo = combo,
            drumRoll = drumRoll,
            tamaashiGauge = gauge,
            passStatus = passStatus,
            difficultyLevel = difficultyLevel,
            scoreRank = rank?.let { enumOrNull<ScoreRank>(it) },
            bestScoreIncrease = bestIncrease,
        ),
        peripheral = enumOrNull<PeripheralType>(peripheral) ?: PeripheralType.UNKNOWN,
        submittedAt = submittedAt,
        // Unknown means it hasn't been through any check this version knows about.
        verification = enumOrNull<Verification>(verification) ?: Verification.UNVERIFIED,
        proofPath = proofPath,
        synced = synced,
    )
}

internal fun Song.toEntity(addedAt: Long) = SongEntity(
    id = uid,
    enName = enName,
    jpName = jpName,
    artist = artist,
    series = fromSeries,
    genre = genre.name,
    easy = difficultyRating.easy,
    medium = difficultyRating.medium,
    hard = difficultyRating.hard,
    extreme = difficultyRating.extreme,
    extraExtreme = difficultyRating.extraExtreme,
    verification = verification.name,
    addedAt = addedAt,
)

/** Null if the row names a genre this version doesn't know (say, saved by a newer one). */
internal fun SongEntity.toSong(): Song? {
    val genre = enumOrNull<Genre>(genre) ?: return null
    return Song(
        uid = id,
        enName = enName,
        jpName = jpName,
        difficultyRating = Difficulty(easy, medium, hard, extreme, extraExtreme),
        artist = artist,
        fromSeries = series,
        genre = genre,
        verification = enumOrNull<Verification>(verification) ?: Verification.UNVERIFIED,
    )
}

private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }
