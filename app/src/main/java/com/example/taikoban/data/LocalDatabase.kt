package com.example.taikoban.data

import android.content.Context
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
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Everything the app keeps on the device, apart from the profile. Bump the version with a migration
 * when the tables change; the schema for each version is exported to `app/schemas`.
 */
@Database(entities = [ScoreEntity::class], version = 1, exportSchema = true)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun scores(): ScoreDao

    companion object {
        const val FILE = "taikoban.db"

        @Volatile
        private var instance: LocalDatabase? = null

        fun get(context: Context): LocalDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, LocalDatabase::class.java, FILE)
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
)

@Dao
interface ScoreDao {
    @Query("SELECT * FROM scores ORDER BY submittedAt, id")
    fun all(): Flow<List<ScoreEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(vararg scores: ScoreEntity)

    @Query("DELETE FROM scores")
    suspend fun deleteAll()
}

/** Keeps the player's scores in [LocalDatabase]. */
class RoomScoreStore(private val dao: ScoreDao) : ScoreStore {
    override fun saved(): Flow<List<SavedScore>> = dao.all().map { rows -> rows.mapNotNull { it.toSaved() } }

    override suspend fun add(score: SavedScore) = dao.insert(score.toEntity())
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
    )
}

private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }
