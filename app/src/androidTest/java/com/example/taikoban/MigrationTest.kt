package com.example.taikoban

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.LocalDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Scores saved by an older version have to survive the upgrade. */
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LocalDatabase::class.java)

    @Test
    fun scoresFromVersion1ComeThroughUnverified() {
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                "INSERT INTO scores (id, songUid, difficulty, good, ok, bad, points, combo, drumRoll, gauge, crown, rank, bestIncrease, peripheral, submittedAt) " +
                    "VALUES ('a', 'gurenge', 'EXTREME', 500, 20, 0, 987654, 520, 33, 1.0, 'FULL_COMBO', NULL, NULL, 'DRUM', 1)"
            )
        }
        helper.runMigrationsAndValidate(name, 2, true).use { db ->
            db.query("SELECT id, points, verification FROM scores").use { row ->
                assertEquals(1, row.count)
                row.moveToFirst()
                assertEquals("a", row.getString(0))
                assertEquals(987654, row.getInt(1))
                assertEquals("UNVERIFIED", row.getString(2))
            }
            db.query("SELECT COUNT(*) FROM songs").use { row ->
                row.moveToFirst()
                assertEquals(0, row.getInt(0))
            }
        }
    }
}
