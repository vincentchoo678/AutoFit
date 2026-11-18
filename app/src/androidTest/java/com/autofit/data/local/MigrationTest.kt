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

    // ---------------------------------------------------------------------------------------------- 8 -> 9

    @Test fun migrate8To9_exercisesDefaultToStrength_historyKept_cardioColumnsAreNullable() {
        helper.createDatabase(dbName, 8).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, targetRir) VALUES (10, 1, 1, 1, 120.0, 3, 1.0, 1500, 2.0)")
            db.execSQL("INSERT INTO user_profile (id, experienceLevel, primaryGoal, daysPerWeek, equipmentAccess, trainingLocation) VALUES (1, 'BEGINNER', 'HYPERTROPHY', 3, 'DUMBBELLS', 'HOME')")
        }
        helper.runMigrationsAndValidate(dbName, 9, true, migration(8)).use { db ->
            db.query("SELECT trackingType FROM master_exercises").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("STRENGTH", c.getString(0))
            }
            db.query("SELECT hasPool, equipmentAccess FROM user_profile").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
                assertEquals("DUMBBELLS", c.getString(1))
            }
            // The rebuilt table keeps every row, id and value.
            db.query("SELECT id, exerciseId, weightKg, reps, rirAchieved, targetRir, durationSec, distanceMeters, effort FROM exercise_performances").use { c ->
                assertEquals(1, c.count)
                assertTrue(c.moveToFirst())
                assertEquals(10L, c.getLong(0))
                assertEquals(1L, c.getLong(1))
                assertEquals(120.0, c.getDouble(2), 0.0)
                assertEquals(3, c.getInt(3))
                assertEquals(1.0, c.getDouble(4), 0.0)
                assertEquals(2.0, c.getDouble(5), 0.0)
                assertTrue(c.isNull(6) && c.isNull(7) && c.isNull(8))
            }
            // rirAchieved accepts NULL now: a cardio row.
            db.execSQL("INSERT INTO exercise_performances (workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, durationSec, distanceMeters, effort) VALUES (1, 1, 1, 0.0, 0, NULL, 1600, 1200, 3500, 'EASY')")
            db.query("SELECT COUNT(*) FROM exercise_performances WHERE rirAchieved IS NULL AND durationSec = 1200").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            // Foreign keys and indices survive the rebuild.
            db.query("PRAGMA foreign_key_list(exercise_performances)").use { assertEquals(2, it.count) }
            assertTrue(db.indexExists("index_exercise_performances_exerciseId_timestampMillis"))
        }
    }

    // ---------------------------------------------------------------------------------------------- 9 -> 10

    @Test fun migrate9To10_addsImportColumns_nullForEveryExistingWorkout_andTheBatchIndex() {
        helper.createDatabase(dbName, 9).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.insertWorkout(2, 3_000, null)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, targetRir) VALUES (10, 1, 1, 1, 120.0, 3, 1.0, 1500, 2.0)")
        }
        helper.runMigrationsAndValidate(dbName, 10, true, migration(9)).use { db ->
            assertTrue("importSource" in db.columnNames("workout_logs"))
            assertTrue("importBatchId" in db.columnNames("workout_logs"))
            db.query("SELECT id, importSource, importBatchId, completedAtMillis FROM workout_logs ORDER BY id").use { c ->
                assertEquals(2, c.count)
                while (c.moveToNext()) {
                    assertTrue(c.isNull(1)) // every existing workout was recorded in AutoFit
                    assertTrue(c.isNull(2))
                }
            }
            assertTrue(db.indexExists("index_workout_logs_importBatchId"))
            // History is untouched.
            db.query("SELECT weightKg, reps FROM exercise_performances").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(120.0, c.getDouble(0), 0.0)
                assertEquals(3, c.getInt(1))
            }
            // The new columns accept an imported workout.
            db.execSQL("INSERT INTO workout_logs (id, routineDayName, startedAtMillis, completedAtMillis, importSource, importBatchId) VALUES (3, 'Push', 5000, 6000, 'STRONG_CSV', 'b1')")
            db.query("SELECT COUNT(*) FROM workout_logs WHERE importBatchId = 'b1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- 10 -> 11

    @Test fun migrate10To11_beginnerBecomesSome_andTheNewProfileColumnsAreNull() {
        helper.createDatabase(dbName, 10).use { db ->
            db.execSQL("INSERT INTO user_profile (id, experienceLevel, primaryGoal, daysPerWeek, equipmentAccess, trainingLocation, hasPool) VALUES (1, 'BEGINNER', 'HYPERTROPHY', 3, 'DUMBBELLS', 'HOME', 1)")
        }
        helper.runMigrationsAndValidate(dbName, 11, true, migration(10)).use { db ->
            val columns = db.columnNames("user_profile")
            listOf("dailyActivity", "age", "gender").forEach { assertTrue("$it missing", it in columns) }
            db.query("SELECT experienceLevel, primaryGoal, daysPerWeek, equipmentAccess, trainingLocation, hasPool, dailyActivity, age, gender FROM user_profile").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("SOME", c.getString(0))
                // Everything else is untouched.
                assertEquals("HYPERTROPHY", c.getString(1))
                assertEquals(3, c.getInt(2))
                assertEquals("DUMBBELLS", c.getString(3))
                assertEquals("HOME", c.getString(4))
                assertEquals(1, c.getInt(5))
                assertTrue(c.isNull(6))
                assertTrue(c.isNull(7))
                assertTrue(c.isNull(8))
            }
        }
    }

    @Test fun migrate10To11_intermediateBecomesConsistent() {
        helper.createDatabase(dbName, 10).use { db ->
            db.execSQL("INSERT INTO user_profile (id, experienceLevel, primaryGoal, daysPerWeek, equipmentAccess, trainingLocation) VALUES (1, 'INTERMEDIATE', 'STRENGTH', 4, 'GYM_FULL', 'GYM')")
        }
        helper.runMigrationsAndValidate(dbName, 11, true, migration(10)).use { db ->
            db.query("SELECT experienceLevel, dailyActivity, age, gender FROM user_profile").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("CONSISTENT", c.getString(0))
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
                assertTrue(c.isNull(3))
            }
        }
    }

    @Test fun migrate10To11_withNoProfileRow_isFine() {
        helper.createDatabase(dbName, 10).close()
        helper.runMigrationsAndValidate(dbName, 11, true, migration(10)).use { db ->
            assertEquals(0, db.count("user_profile"))
        }
    }

    @Test fun migrate10To11_aSavedProfileCanHoldTheNewAnswers() {
        helper.createDatabase(dbName, 10).use { db ->
            db.execSQL("INSERT INTO user_profile (id, experienceLevel, primaryGoal, daysPerWeek, equipmentAccess, trainingLocation) VALUES (1, 'BEGINNER', 'STRENGTH', 4, '', 'GYM')")
        }
        helper.runMigrationsAndValidate(dbName, 11, true, migration(10)).use { db ->
            db.execSQL("UPDATE user_profile SET dailyActivity = 'ON_FEET', age = 30, gender = 'FEMALE' WHERE id = 1")
            db.query("SELECT dailyActivity, age, gender FROM user_profile").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ON_FEET", c.getString(0))
                assertEquals(30, c.getInt(1))
                assertEquals("FEMALE", c.getString(2))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- 11 -> 12

    @Test fun migrate11To12_addsRirSource_nullForEveryExistingSet_andKeepsTheHistory() {
        helper.createDatabase(dbName, 11).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, targetRir) VALUES (10, 1, 1, 1, 120.0, 3, 1.0, 1500, 2.0)")
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis, targetRir) VALUES (11, 1, 1, 2, 120.0, 3, NULL, 1600, NULL)")
        }
        helper.runMigrationsAndValidate(dbName, 12, true, migration(11)).use { db ->
            assertTrue("rirSource" in db.columnNames("exercise_performances"))
            db.query("SELECT id, rirAchieved, rirSource, weightKg, reps FROM exercise_performances ORDER BY id").use { c ->
                assertEquals(2, c.count)
                assertTrue(c.moveToFirst())
                assertEquals(10L, c.getLong(0))
                assertEquals(1.0, c.getDouble(1), 0.0) // history untouched
                assertTrue(c.isNull(2)) // unknown source
                assertEquals(120.0, c.getDouble(3), 0.0)
                assertTrue(c.moveToNext())
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
            }
            // The column accepts the three sources.
            db.execSQL("UPDATE exercise_performances SET rirSource = 'EFFORT_TAP', rirAchieved = 3.0 WHERE id = 11")
            db.query("SELECT rirSource FROM exercise_performances WHERE id = 11").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("EFFORT_TAP", c.getString(0))
            }
        }
    }

    @Test fun migrate12To13_addsFolders_everyRoutineKeepsItsRowAndActiveFlag_andStartsInNoFolder() {
        helper.createDatabase(dbName, 12).use { db ->
            db.insertSquat()
            db.execSQL("INSERT INTO saved_routines (id, routineName, routineJson, isActive, createdAtMillis, source) VALUES (1, 'Upper', '{}', 0, 100, 'AI')")
            db.execSQL("INSERT INTO saved_routines (id, routineName, routineJson, isActive, createdAtMillis, source) VALUES (2, 'Lower', '{}', 1, 200, 'CUSTOM')")
            db.execSQL("INSERT INTO saved_routines (id, routineName, routineJson, isActive, createdAtMillis, source) VALUES (3, 'Old', '{}', 0, 300, 'UNKNOWN')")
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("UPDATE workout_logs SET routineId = 2 WHERE id = 1")
        }
        helper.runMigrationsAndValidate(dbName, 13, true, migration(12)).use { db ->
            assertTrue(db.tableExists("routine_folders"))
            assertEquals(0, db.count("routine_folders"))
            assertTrue("folderId" in db.columnNames("saved_routines"))
            // Nothing lost: three routines, the same names, the same active one, the same source, all unfiled.
            db.query("SELECT id, routineName, isActive, source, folderId FROM saved_routines ORDER BY id").use { c ->
                assertEquals(3, c.count)
                val expected = listOf(Triple(1L, "Upper", 0), Triple(2L, "Lower", 1), Triple(3L, "Old", 0))
                expected.forEach { (id, name, active) ->
                    assertTrue(c.moveToNext())
                    assertEquals(id, c.getLong(0))
                    assertEquals(name, c.getString(1))
                    assertEquals(active, c.getInt(2))
                    assertTrue(c.isNull(4)) // no folder
                }
            }
            // History is untouched.
            assertEquals(1, db.count("workout_logs"))
            db.query("SELECT routineId FROM workout_logs WHERE id = 1").use { c -> assertTrue(c.moveToFirst()); assertEquals(2L, c.getLong(0)) }
            // The new table and column work: a folder (collapsed defaults to 0) and a filed routine.
            db.execSQL("INSERT INTO routine_folders (name, position, createdAtMillis) VALUES ('Upper Lower', 0, 500)")
            db.execSQL("UPDATE saved_routines SET folderId = 1 WHERE id = 1")
            db.query("SELECT collapsed FROM routine_folders WHERE id = 1").use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
            db.query("SELECT folderId FROM saved_routines WHERE id = 1").use { c -> assertTrue(c.moveToFirst()); assertEquals(1L, c.getLong(0)) }
        }
    }

    @Test fun migrate13To14_addsNullableCheckIn_existingReadinessRowsKeepEverythingAndHaveNoCheckIn() {
        helper.createDatabase(dbName, 13).use { db ->
            db.execSQL("INSERT INTO readiness_history (id, dateEpochDay, todayRhr, sevenDayRhrBaselineAvg, targetRir, actualRir, evaluatedFlag, usedFallback, consecutiveRedFlags, createdAtMillis) VALUES (1, 20000, 66, 60.0, 0.0, -1.5, 'RED', 0, 1, 100)")
            db.execSQL("INSERT INTO readiness_history (id, dateEpochDay, todayRhr, sevenDayRhrBaselineAvg, targetRir, actualRir, evaluatedFlag, usedFallback, consecutiveRedFlags, createdAtMillis) VALUES (2, 20001, NULL, NULL, 0.0, 0.5, 'GREEN', 1, 0, 200)")
        }
        helper.runMigrationsAndValidate(dbName, 14, true, migration(13)).use { db ->
            assertTrue("checkIn" in db.columnNames("readiness_history"))
            assertEquals(2, db.count("readiness_history"))
            db.query("SELECT evaluatedFlag, consecutiveRedFlags, checkIn FROM readiness_history ORDER BY id").use { c ->
                assertTrue(c.moveToNext()); assertEquals("RED", c.getString(0)); assertEquals(1, c.getInt(1)); assertTrue(c.isNull(2))
                assertTrue(c.moveToNext()); assertEquals("GREEN", c.getString(0)); assertTrue(c.isNull(2))
            }
            db.execSQL("UPDATE readiness_history SET checkIn = 'RUN_DOWN' WHERE id = 1")
            db.query("SELECT checkIn FROM readiness_history WHERE id = 1").use { c -> assertTrue(c.moveToFirst()); assertEquals("RUN_DOWN", c.getString(0)) }
        }
    }

    @Test fun migrate14To15_addsNullablePrescribedColumns_existingSetsKeepEverythingAndHaveNoPrescription() {
        helper.createDatabase(dbName, 14).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (10, 1, 1, 1, 100.0, 5, 2.0, 1500)")
        }
        helper.runMigrationsAndValidate(dbName, 15, true, migration(14)).use { db ->
            val cols = db.columnNames("exercise_performances")
            assertTrue("prescribedWeightKg" in cols)
            assertTrue("prescribedReps" in cols)
            db.query("SELECT weightKg, reps, prescribedWeightKg, prescribedReps FROM exercise_performances WHERE id = 10").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(100.0, c.getDouble(0), 0.0); assertEquals(5, c.getInt(1))
                assertTrue(c.isNull(2)); assertTrue(c.isNull(3))
            }
            db.execSQL("UPDATE exercise_performances SET prescribedWeightKg = 102.5, prescribedReps = 5 WHERE id = 10")
            db.query("SELECT prescribedWeightKg, prescribedReps FROM exercise_performances WHERE id = 10").use { c ->
                assertTrue(c.moveToFirst()); assertEquals(102.5, c.getDouble(0), 0.0); assertEquals(5, c.getInt(1))
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- full chain

    @Test fun everyMigrationIsRegisteredAndContiguous() {
        val starts = AppDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1..14).map { it to it + 1 }, starts)
    }

    @Test fun fullChain_fromTheOldestSchemaToTheCurrent_thenOpensTheRealDatabase() {
        helper.createDatabase(dbName, 1).use { db ->
            db.insertSquat()
            db.insertWorkout(1, 1_000, 2_000)
            db.execSQL("INSERT INTO exercise_performances (id, workoutLogId, exerciseId, setNumber, weightKg, reps, rirAchieved, timestampMillis) VALUES (10, 1, 1, 1, 100.0, 5, 2.0, 1500)")
        }
        helper.runMigrationsAndValidate(dbName, 15, true, *AppDatabase.MIGRATIONS).close()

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
