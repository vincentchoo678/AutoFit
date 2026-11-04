package com.autofit.data.local

import androidx.room.Room
import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Runs every Room migration against the EXPORTED schema of its "from" version (app/schemas, shipped as test
 * assets), with realistic rows inserted by raw SQL, and validates the result against the "to" schema.
 */
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val dbName = "migration-test"

    /** The production migration that starts at [from] (the same list the real builder registers). */
    private fun migration(from: Int): Migration = AppDatabase.MIGRATIONS.first { it.startVersion == from }

    private fun SupportSQLiteDatabase.count(table: String): Int =
        query("SELECT COUNT(*) FROM `$table`").use { it.moveToFirst(); it.getInt(0) }

    private fun SupportSQLiteDatabase.tableExists(table: String): Boolean =
        query("SELECT name FROM sqlite_master WHERE type='table' AND name='$table'").use { it.count == 1 }

    private fun SupportSQLiteDatabase.indexExists(index: String): Boolean =
        query("SELECT name FROM sqlite_master WHERE type='index' AND name='$index'").use { it.count == 1 }

    private fun SupportSQLiteDatabase.columnNames(table: String): List<String> =
        query("PRAGMA table_info(`$table`)").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
        }

    // Rows shared by several tests (valid for every schema version, which all have these columns).
    private fun SupportSQLiteDatabase.insertSquat() = execSQL(
        "INSERT INTO master_exercises (id, name, primaryMuscleGroup, equipmentType, isCompound) VALUES (1, 'Barbell Squat', 'Legs', 'Barbell', 1)"
    )

    private fun SupportSQLiteDatabase.insertWorkout(id: Int, started: Long, completed: Long?) = execSQL(
        "INSERT INTO workout_logs (id, routineDayName, startedAtMillis, completedAtMillis) VALUES ($id, 'Leg Day', $started, ${completed ?: "NULL"})"
    )

    // ---------------------------------------------------------------------------------------------- 1 -> 2 .. 3 -> 4

    @Test fun migrate1To2_addsSavedRoutines_historyUntouched() {
        helper.createDatabase(dbName, 1).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (1, 1, 1, 100.0, 5, 2.0, 1500)")
        }
        helper.runMigrationsAndValidate(dbName, 2, true, migration(1)).use { db ->
            assertTrue(db.tableExists("saved_routines"))
            assertEquals(0, db.count("saved_routines"))
            assertEquals(1, db.count("workout_logs"))
            assertEquals(1, db.count("exercise_performances"))
        }
    }

    @Test fun migrate2To3_addsUserProfile() {
        helper.createDatabase(dbName, 2).use { it.insertSquat() }
        helper.runMigrationsAndValidate(dbName, 3, true, migration(2)).use { db ->
            assertTrue(db.tableExists("user_profile"))
            assertEquals(1, db.count("master_exercises"))
        }
    }

    @Test fun migrate3To4_tagsColumnAdded_exerciseIdsKept_andTheOldProfileRowIsCleared() {
        helper.createDatabase(dbName, 3).use { db ->
            db.insertSquat()
            db.execSQL("INSERT INTO user_profile (id, experienceLevel, primaryGoal, daysPerWeek, equipmentAccess) VALUES (1, 'INTERMEDIATE', 'STRENGTH', 4, 'GYM_FULL')")
        }
        helper.runMigrationsAndValidate(dbName, 4, true, migration(3)).use { db ->
            // Documented: the old preset-format profile is dropped so the user passes the new setup screen once.
            assertEquals(0, db.count("user_profile"))
            assertTrue("trainingLocation" in db.columnNames("user_profile"))
            db.query("SELECT id, requiredEquipment FROM master_exercises WHERE name = 'Barbell Squat'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0)) // id preserved
                assertEquals("", c.getString(1)) // seeded by name at start-up, not here
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- 4 -> 5

    @Test fun migrate4To5_setsKeepValues_targetRirIsNullForOldRows() {
        helper.createDatabase(dbName, 4).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (10, 1, 1, 1, 102.5, 5, 2.0, 1500)")
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (11, 1, 1, 2, 100.0, 6, 1.5, 1600)")
        }
        helper.runMigrationsAndValidate(dbName, 5, true, migration(4)).use { db ->
            db.query("SELECT weightKg, reps, rirAchieved, timestampMillis, targetRir FROM exercise_performances ORDER BY setNumber").use { c ->
                assertEquals(2, c.count)
                c.moveToFirst()
                assertEquals(102.5, c.getDouble(0), 0.0)
                assertEquals(5, c.getInt(1))
                assertEquals(2.0, c.getDouble(2), 0.0)
                assertEquals(1500L, c.getLong(3))
                assertTrue("targetRir must be NULL for rows logged before v5", c.isNull(4))
                c.moveToNext()
                assertEquals(100.0, c.getDouble(0), 0.0)
                assertTrue(c.isNull(4))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- 5 -> 6

    @Test fun migrate5To6_addsBodyMeasurementsWithItsIndex_nothingElseChanges() {
        helper.createDatabase(dbName, 5).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO saved_routines (routineName, routineJson, isActive, createdAtMillis) VALUES ('Plan', '{}', 1, 500)")
        }
        helper.runMigrationsAndValidate(dbName, 6, true, migration(5)).use { db ->
            assertTrue(db.tableExists("body_measurements"))
            assertTrue(db.indexExists("index_body_measurements_type_measuredAt"))
            assertEquals(0, db.count("body_measurements"))
            assertEquals(1, db.count("master_exercises"))
            assertEquals(1, db.count("workout_logs"))
            assertEquals(1, db.count("saved_routines"))
        }
    }

    // ---------------------------------------------------------------------------------------------- 6 -> 7

    private fun seedV6WithTwoRoutines(db: SupportSQLiteDatabase, activeId: Int?) {
        db.insertSquat()
        db.execSQL("INSERT INTO saved_routines (id, routineName, routineJson, isActive, createdAtMillis) VALUES (1, 'Old plan', '{}', ${if (activeId == 1) 1 else 0}, 100)")
        db.execSQL("INSERT INTO saved_routines (id, routineName, routineJson, isActive, createdAtMillis) VALUES (2, 'Current plan', '{}', ${if (activeId == 2) 1 else 0}, 200)")
        db.insertWorkout(1, 1_000, 2_000)
        db.insertWorkout(2, 3_000, 4_000)
        db.insertWorkout(3, 5_000, null) // unfinished
    }

    @Test fun migrate6To7_keepsTheActiveRoutine_marksSourceUnknown_andBackfillsRoutineId() {
        helper.createDatabase(dbName, 6).use { seedV6WithTwoRoutines(it, activeId = 2) }
        helper.runMigrationsAndValidate(dbName, 7, true, migration(6)).use { db ->
            db.query("SELECT id, isActive, source FROM saved_routines ORDER BY id").use { c ->
                assertEquals(2, c.count)
                c.moveToFirst()
                assertEquals(0, c.getInt(1))
                assertEquals("UNKNOWN", c.getString(2))
                c.moveToNext()
                assertEquals(2, c.getInt(0))
                assertEquals("the active routine is still active", 1, c.getInt(1))
                assertEquals("UNKNOWN", c.getString(2))
            }
            db.query("SELECT routineId FROM workout_logs").use { c ->
                assertEquals(3, c.count)
                while (c.moveToNext()) assertEquals("legacy workouts belong to the active routine", 2L, c.getLong(0))
            }
        }
    }

    @Test fun migrate6To7_withNoActiveRoutine_routineIdStaysNull() {
        helper.createDatabase(dbName, 6).use { seedV6WithTwoRoutines(it, activeId = null) }
        helper.runMigrationsAndValidate(dbName, 7, true, migration(6)).use { db ->
            db.query("SELECT routineId FROM workout_logs").use { c ->
                assertEquals(3, c.count)
                while (c.moveToNext()) assertTrue(c.isNull(0))
            }
            assertEquals(0, db.query("SELECT 1 FROM saved_routines WHERE isActive = 1").use { it.count })
        }
    }

    // ---------------------------------------------------------------------------------------------- 7 -> 8

    @Test fun migrate7To8_everyExistingExerciseIsLibrary_historyUntouched() {
        helper.createDatabase(dbName, 7).use { db ->
            db.insertSquat()
            db.execSQL("INSERT INTO master_exercises (id, name, primaryMuscleGroup, equipmentType, isCompound, requiredEquipment) VALUES (2, 'Push-Up', 'Chest', 'Bodyweight', 1, '')")
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, targetRir) VALUES (10, 1, 1, 1, 120.0, 3, 1.0, 1500, 2.0)")
        }
        helper.runMigrationsAndValidate(dbName, 8, true, migration(7)).use { db ->
            db.query("SELECT isCustom FROM master_exercises").use { c ->
                assertEquals(2, c.count)
                while (c.moveToNext()) assertEquals(0, c.getInt(0))
            }
            db.query("SELECT weightKg, reps, rirAchieved, targetRir, exerciseId FROM exercise_performances").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(120.0, c.getDouble(0), 0.0)
                assertEquals(3, c.getInt(1))
                assertEquals(1.0, c.getDouble(2), 0.0)
                assertEquals(2.0, c.getDouble(3), 0.0)
                assertEquals(1L, c.getLong(4))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- full chain

    @Test fun everyMigrationIsRegisteredAndContiguous() {
        val starts = AppDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1..7).map { it to it + 1 }, starts)
    }

    @Test fun fullChain_fromTheOldestSchemaToTheCurrent_thenOpensTheRealDatabase() {
        helper.createDatabase(dbName, 1).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (10, 1, 1, 1, 100.0, 5, 2.0, 1500)")
        }
        helper.runMigrationsAndValidate(dbName, 8, true, *AppDatabase.MIGRATIONS).close()

        // Now open it through the real database class with the production migration list (what the app does).
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName).addMigrations(*AppDatabase.MIGRATIONS).build()
        try {
            runBlocking {
                val sets = db.exercisePerformanceDao().getForWorkout(1)
                assertEquals(1, sets.size)
                assertEquals(100f, sets[0].weightKg, 0f)
                assertEquals(null, sets[0].targetRir)
                assertNotNull(db.masterExerciseDao().getById(1))
                assertFalse(db.masterExerciseDao().getById(1)!!.isCustom)
            }
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
