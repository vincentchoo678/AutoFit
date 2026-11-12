package com.autofit.data.local

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.TrackingTypeDb
import com.autofit.data.repository.ImportRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.WorkoutRepositoryImpl
import com.autofit.domain.importing.InsertCardio
import com.autofit.domain.importing.InsertSet
import com.autofit.domain.importing.InsertWorkout
import com.autofit.domain.model.ExperienceLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Strong import against a real (in-memory) Room database: storage, duplicates, removal, progression, no readiness rows. */
class ImportRulesTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: ImportRepositoryImpl
    private val prefs by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("import_test", android.content.Context.MODE_PRIVATE)
    }

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs.edit().clear().commit()
        repo = ImportRepositoryImpl(db.importDao(), prefs)
    }

    @After fun close() {
        db.close()
        prefs.edit().clear().commit()
    }

    private suspend fun bench() = db.masterExerciseDao().insertOne(
        MasterExerciseEntity(name = "Barbell Bench Press", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true)
    )

    private suspend fun bike() = db.masterExerciseDao().insertOne(
        MasterExerciseEntity(name = "Stationary Bike", primaryMuscleGroup = "Cardio", equipmentType = "Cardio", isCompound = false, trackingType = TrackingTypeDb.CARDIO)
    )

    private fun imported(start: Long, exerciseId: Long, kg: Float = 60f, rir: Float? = null) = InsertWorkout(
        startMillis = start, endMillis = start + 3_600_000, name = "Push",
        sets = listOf(InsertSet(exerciseId, 1, kg, 8, rir), InsertSet(exerciseId, 2, kg, 7, rir)), cardio = emptyList()
    )

    @Test fun importedWorkouts_areCompleted_unrouted_andTagged() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex)))
        val w = db.workoutLogDao().observeCompletedWithPerformances().first().single()
        assertEquals("STRONG_CSV", w.workoutLog.importSource)
        assertEquals("b1", w.workoutLog.importBatchId)
        assertNull(w.workoutLog.routineId)
        assertNotNull(w.workoutLog.completedAtMillis)
        assertEquals(2, w.performances.size)
        assertTrue(w.performances.all { it.rirAchieved == null && it.targetRir == null })
    }

    @Test fun importedSets_withAnRir_areTaggedImportedRpe_andWithoutOneHaveNoSource() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex, rir = 2f), imported(9_000_000, ex, rir = null)))
        val all = db.workoutLogDao().observeCompletedWithPerformances().first().flatMap { it.performances }
        assertTrue(all.filter { it.rirAchieved != null }.all { it.rirSource == "IMPORTED_RPE" })
        assertTrue(all.filter { it.rirAchieved == null }.all { it.rirSource == null })
        assertEquals(2, all.count { it.rirSource == "IMPORTED_RPE" })
    }

    @Test fun importedWorkouts_createNoReadinessRows() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex), imported(2_000_000, ex)))
        assertNull(db.readinessHistoryDao().getLatest())
        assertEquals(0, db.readinessHistoryDao().getRecentHistory(10).size)
    }

    @Test fun importedHistory_feedsLastPerformance_andPreviousSets() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex, kg = 60f), imported(5_000_000, ex, kg = 72.5f)))
        val last = db.exercisePerformanceDao().getLastPerformanceForExercise(ex)!!
        assertEquals(72.5f, last.weightKg, 0f) // the newest imported workout
        // The overload engine's input: unknown RIR reads as "on target", the real weight carries over.
        val workouts = WorkoutRepositoryImpl(db.workoutLogDao(), db.exercisePerformanceDao(), db.masterExerciseDao(), ReadinessRepositoryImpl(db.readinessHistoryDao()))
        val log = workouts.buildPerformanceLogForExercise(ex, "Barbell Bench Press", 2f, ExperienceLevel.CONSISTENT)!!
        assertEquals(72.5f, log.lastWeightKg, 0f)
        assertEquals(2f, log.lastRirAchieved, 0f)
        assertEquals(2, workouts.getPreviousSessionSets(ex, excludeWorkoutId = -1).size)
    }

    @Test fun anAutoFitSetAfterAnImport_isStillTheLastPerformance() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex, kg = 60f)))
        val own = db.workoutLogDao().insert(com.autofit.data.local.entity.WorkoutLogEntity(routineDayName = "Push", startedAtMillis = 9_000_000, completedAtMillis = 9_500_000))
        db.exercisePerformanceDao().insert(
            com.autofit.data.local.entity.ExercisePerformanceEntity(workoutLogId = own, exerciseId = ex, setNumber = 1, weightKg = 80f, reps = 5, rirAchieved = 2f, timestampMillis = 9_100_000)
        )
        assertEquals(80f, db.exercisePerformanceDao().getLastPerformanceForExercise(ex)!!.weightKg, 0f)
    }

    @Test fun cardio_isStoredAsOneRow_withDurationDistanceAndNoEffort() = runBlocking {
        val ex = bike()
        repo.insertBatch("b1", listOf(InsertWorkout(1_000_000, 2_000_000, "Cardio", emptyList(), listOf(InsertCardio(ex, 1800, 5200)))))
        val row = db.exercisePerformanceDao().getLastPerformanceForExercise(ex)!!
        assertEquals(1800, row.durationSec)
        assertEquals(5200, row.distanceMeters)
        assertNull(row.effort)
        assertNull(row.rirAchieved)
    }

    @Test fun existingStartSeconds_coverImportedAndAutoFitWorkouts() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex)))
        db.workoutLogDao().insert(com.autofit.data.local.entity.WorkoutLogEntity(routineDayName = "Own", startedAtMillis = 3_000_500, completedAtMillis = 3_900_000))
        assertEquals(setOf(1_000L, 3_000L), repo.existingStartSeconds())
    }

    @Test fun removeBatch_deletesOnlyThatBatch_setsCascade_autoFitWorkoutsStay() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(1_000_000, ex), imported(2_000_000, ex)))
        repo.insertBatch("b2", listOf(imported(3_000_000, ex)))
        val own = db.workoutLogDao().insert(com.autofit.data.local.entity.WorkoutLogEntity(routineDayName = "Own", startedAtMillis = 9_000_000, completedAtMillis = 9_500_000))
        db.exercisePerformanceDao().insert(
            com.autofit.data.local.entity.ExercisePerformanceEntity(workoutLogId = own, exerciseId = ex, setNumber = 1, weightKg = 80f, reps = 5, rirAchieved = 2f, timestampMillis = 9_100_000)
        )
        assertEquals(setOf("b1", "b2"), repo.batches().map { it.batchId }.toSet())

        assertEquals(2, repo.removeBatch("b1"))

        val left = db.workoutLogDao().observeCompletedWithPerformances().first()
        assertEquals(2, left.size)
        assertEquals(setOf("b2", null), left.map { it.workoutLog.importBatchId }.toSet())
        assertEquals(3, left.sumOf { it.performances.size }) // b1's four sets went with it; b2's two and the AutoFit set stay
        assertEquals(listOf("b2"), repo.batches().map { it.batchId })
    }

    @Test fun createdExercises_areRemembered_perBatch() = runBlocking {
        repo.recordCreatedExercises("b1", listOf(4L, 9L))
        assertEquals(listOf(4L, 9L), repo.createdExercises("b1"))
        assertTrue(repo.createdExercises("b2").isEmpty())
        repo.forgetCreatedExercises("b1")
        assertTrue(repo.createdExercises("b1").isEmpty())
    }

    @Test fun aBatch_isOneTransaction_aFailureLeavesNothing() = runBlocking {
        val ex = bench()
        val good = imported(1_000_000, ex)
        val bad = imported(2_000_000, exerciseId = 9_999) // no such exercise: the foreign key rejects it
        try {
            repo.insertBatch("b1", listOf(good, bad))
        } catch (e: Exception) {
            // expected
        }
        assertTrue(db.workoutLogDao().observeCompletedWithPerformances().first().isEmpty())
    }

    @Test fun lastDoneByDay_ignoresImportedWorkouts() = runBlocking {
        val ex = bench()
        repo.insertBatch("b1", listOf(imported(9_000_000, ex))) // day name "Push"
        assertTrue(db.workoutLogDao().observeLastDoneByDay().first().isEmpty())
    }
}
