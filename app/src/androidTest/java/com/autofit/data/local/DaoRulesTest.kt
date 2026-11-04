package com.autofit.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.RoutineSourceDb
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.repository.MasterExerciseRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.RoutineRepositoryImpl
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** SQL-level rules that used to be checked by hand, against a real (in-memory) Room database. */
class DaoRulesTest {

    private lateinit var db: AppDatabase
    private val logs get() = db.workoutLogDao()
    private val perf get() = db.exercisePerformanceDao()
    private val master get() = db.masterExerciseDao()
    private val routines get() = db.savedRoutineDao()

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Plain in-memory database: no seed callback, so every test starts from an empty exercise table.
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    private suspend fun exercise(name: String, custom: Boolean = false) =
        master.insertOne(MasterExerciseEntity(name = name, primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true, isCustom = custom))

    private suspend fun workout(started: Long, completed: Long?, day: String = "Push", routineId: Long? = null) =
        logs.insert(WorkoutLogEntity(routineDayName = day, startedAtMillis = started, completedAtMillis = completed, routineId = routineId))

    private suspend fun set(workoutId: Long, exerciseId: Long, n: Int, kg: Float, t: Long) = perf.insert(
        ExercisePerformanceEntity(workoutLogId = workoutId, exerciseId = exerciseId, setNumber = n, weightKg = kg, reps = 5, rirAchieved = 2f, timestampMillis = t)
    )

    // ---------------------------------------------------------------------------------------------- 1

    @Test fun progressionReads_useCompletedWorkoutsOnly() = runBlocking {
        val ex = exercise("Bench")
        val done = workout(1_000, 2_000)
        set(done, ex, 1, 100f, 1_500)
        val unfinished = workout(5_000, null) // newer than the last completed one
        set(unfinished, ex, 1, 140f, 5_500)

        assertEquals(100f, perf.getLastPerformanceForExercise(ex)!!.weightKg, 0f)
        assertEquals(listOf(100f), perf.getRecentPerformancesForExercise(ex, 5).map { it.weightKg })
    }

    // ---------------------------------------------------------------------------------------------- 2

    @Test fun previousSets_excludeTheCurrentSessionAndUnfinishedOnes() = runBlocking {
        val ex = exercise("Bench")
        val old = workout(1_000, 2_000)
        set(old, ex, 1, 90f, 1_100); set(old, ex, 2, 92.5f, 1_200)
        val unfinishedOther = workout(3_000, null)
        set(unfinishedOther, ex, 1, 200f, 3_100)
        val current = workout(4_000, null)
        set(current, ex, 1, 300f, 4_100)

        val previous = perf.getPreviousSessionSets(ex, excludeWorkoutId = current)
        assertEquals(listOf(90f, 92.5f), previous.map { it.weightKg })
        assertTrue(previous.all { it.workoutLogId == old })
    }

    @Test fun previousSets_areEmptyWhenOnlyTheCurrentSessionExists() = runBlocking {
        val ex = exercise("Bench")
        val current = workout(4_000, null)
        set(current, ex, 1, 300f, 4_100)
        assertTrue(perf.getPreviousSessionSets(ex, current).isEmpty())
    }

    // ---------------------------------------------------------------------------------------------- 3

    private suspend fun routine(name: String, active: Boolean) =
        routines.insert(SavedRoutineEntity(routineName = name, routineJson = "{}", isActive = active, createdAtMillis = 1L, source = RoutineSourceDb.AI))

    private suspend fun activeIds() = routines.observeAll().first().filter { it.isActive }.map { it.id }

    @Test fun setActive_leavesExactlyOneActiveRoutine() = runBlocking {
        val a = routine("A", true)
        val b = routine("B", false)
        val c = routine("C", false)
        routines.setActive(b)
        assertEquals(listOf(b), activeIds())
        routines.setActive(c)
        assertEquals(listOf(c), activeIds())
        assertNotNull(a)
    }

    @Test fun setActive_calledTwiceQuickly_stillLeavesOneActive() = runBlocking {
        routine("A", true)
        val b = routine("B", false)
        val c = routine("C", false)
        withContext(Dispatchers.IO) {
            listOf(async { routines.setActive(b) }, async { routines.setActive(c) }).awaitAll()
        }
        assertEquals("exactly one active routine after two racing calls", 1, activeIds().size)
    }

    // ---------------------------------------------------------------------------------------------- 4

    @Test fun seedSync_neverTouchesCustomRows_andSkipsASeedNameClash() = runBlocking {
        // A custom exercise that happens to use a library name, plus an ordinary custom one.
        master.insertOne(MasterExerciseEntity(name = "Barbell Bench Press", primaryMuscleGroup = "Arms", equipmentType = "Dumbbell", isCompound = false, requiredEquipment = "DUMBBELLS", isCustom = true))
        master.insertOne(MasterExerciseEntity(name = "My Special Curl", primaryMuscleGroup = "Arms", equipmentType = "Dumbbell", isCompound = false, isCustom = true))
        val warnings = mutableListOf<String>()

        MasterExerciseSeeder.sync(master) { warnings += it }
        MasterExerciseSeeder.sync(master) { warnings += it } // idempotent

        val clash = master.findByNameExact("Barbell Bench Press")!!
        assertTrue(clash.isCustom)
        assertEquals("Arms", clash.primaryMuscleGroup) // the seed row did not overwrite it
        assertEquals("Dumbbell", clash.equipmentType)
        assertEquals("DUMBBELLS", clash.requiredEquipment)
        assertFalse(clash.isCompound)
        assertEquals(1, master.observeAll().first().count { it.name.equals("Barbell Bench Press", true) })
        assertTrue(warnings.any { it.contains("Barbell Bench Press") })
        assertEquals(listOf("Barbell Bench Press", "My Special Curl"), master.customNames().sorted())
        assertTrue(master.count() > 100) // the rest of the library was still seeded
    }

    @Test fun seedSync_updatesLibraryRowsInPlace_keepingTheirId() = runBlocking {
        val id = master.insertOne(MasterExerciseEntity(name = "Barbell Squat", primaryMuscleGroup = "Wrong", equipmentType = "Wrong", isCompound = false))
        MasterExerciseSeeder.sync(master) {}
        val row = master.getById(id)!!
        assertEquals("Legs", row.primaryMuscleGroup)
        assertEquals("BARBELL", row.requiredEquipment)
        assertTrue(row.isCompound)
    }

    // ---------------------------------------------------------------------------------------------- 5

    @Test fun deletingARoutine_leavesItsWorkouts() = runBlocking {
        val r = routine("Plan", true)
        val w = workout(1_000, 2_000, routineId = r)
        routines.deleteById(r)
        val kept = logs.getById(w)
        assertNotNull(kept)
        assertEquals("routineId stays (no foreign key)", r, kept!!.routineId)
    }

    @Test fun deletingAWorkout_cascadesItsSets_butNotOtherWorkouts() = runBlocking {
        val ex = exercise("Bench")
        val a = workout(1_000, 2_000); set(a, ex, 1, 100f, 1_100)
        val b = workout(3_000, 4_000); set(b, ex, 1, 105f, 3_100)
        logs.deleteById(a)
        assertTrue(perf.getForWorkout(a).isEmpty())
        assertEquals(1, perf.getForWorkout(b).size)
    }

    // ---------------------------------------------------------------------------------------------- 6

    @Test fun customExerciseWithLoggedSets_cannotBeDeleted_byTheAppCheckOrTheDatabase() = runBlocking {
        val id = exercise("My Press", custom = true)
        val w = workout(1_000, 2_000)
        set(w, id, 1, 50f, 1_100)

        // The database itself refuses (RESTRICT foreign key) ...
        try {
            master.deleteCustom(id)
            fail("RESTRICT foreign key should have blocked the delete")
        } catch (expected: SQLiteConstraintException) {
            // expected
        }
        // ... and the app's guard says no before it gets there.
        val library = MasterExerciseRepositoryImpl(master, perf)
        val manager = CustomExerciseManager(library, RoutineRepositoryImpl(routines))
        val result = manager.delete(library.getById(id)!!)
        assertTrue(result is CustomExerciseResult.Blocked)
        assertNotNull(master.getById(id))
        assertEquals(1, perf.getForWorkout(w).size)
    }

    @Test fun unusedCustomExercise_canBeDeleted() = runBlocking {
        val id = exercise("My Unused", custom = true)
        val library = MasterExerciseRepositoryImpl(master, perf)
        val manager = CustomExerciseManager(library, RoutineRepositoryImpl(routines))
        assertEquals(CustomExerciseResult.Deleted, manager.delete(library.getById(id)!!))
        assertNull(master.getById(id))
    }

    // ---------------------------------------------------------------------------------------------- 7

    private fun input(rir: Float) = ReadinessInput(emptyList(), null, 2f, rir)
    private fun assessment(level: ReadinessLevel) = ReadinessAssessment(level, null, 0f, true, "test")

    @Test fun readiness_oneRowPerDate_andTheStreakKeepsCountingOnTheSameDay() = runBlocking {
        val repo = ReadinessRepositoryImpl(db.readinessHistoryDao())
        val day = LocalDate.of(2026, 9, 17)

        val first = repo.saveReadinessAssessment(day, input(0f), assessment(ReadinessLevel.RED))
        val second = repo.saveReadinessAssessment(day, input(0f), assessment(ReadinessLevel.RED)) // second finish, same day

        assertEquals(1, first.consecutiveRedFlags)
        // Documented: the streak is derived from the latest row, which is today's own, so it keeps counting.
        assertEquals(2, second.consecutiveRedFlags)
        assertEquals("still ONE row for the date", 1, db.readinessHistoryDao().getRecentHistory(10).size)
        assertEquals(2, repo.getConsecutiveRedFlagsStreak())
    }

    @Test fun readiness_aGreenEvaluationResetsTheStreak_andDaysStayDistinct() = runBlocking {
        val repo = ReadinessRepositoryImpl(db.readinessHistoryDao())
        repo.saveReadinessAssessment(LocalDate.of(2026, 9, 15), input(0f), assessment(ReadinessLevel.RED))
        repo.saveReadinessAssessment(LocalDate.of(2026, 9, 16), input(0f), assessment(ReadinessLevel.RED))
        assertEquals(2, repo.getConsecutiveRedFlagsStreak())
        repo.saveReadinessAssessment(LocalDate.of(2026, 9, 17), input(2f), assessment(ReadinessLevel.GREEN))
        assertEquals(0, repo.getConsecutiveRedFlagsStreak())
        assertEquals(3, db.readinessHistoryDao().getRecentHistory(10).size)
    }

    // ---------------------------------------------------------------------------------------------- 8

    @Test fun history_isOrderedByCompletion_andABackdatedWorkoutNeverBecomesLastDone() = runBlocking {
        val ex = exercise("Bench")
        val recent = workout(started = 9_000, completed = 10_000, day = "Push")
        set(recent, ex, 1, 100f, 9_500)
        // Logged afterwards, but manually backdated to an earlier real position.
        val backdated = workout(started = 1_000, completed = 2_000, day = "Push")
        set(backdated, ex, 1, 90f, 1_500)
        val pull = workout(started = 5_000, completed = 6_000, day = "Pull")
        set(pull, ex, 1, 80f, 5_500)

        val order = logs.observeCompletedWithPerformances().first().map { it.workoutLog.id }
        assertEquals(listOf(recent, pull, backdated), order) // newest completion first

        val lastDone = logs.observeLastDoneByDay().first().associate { it.routineDayName to it.lastDoneMillis }
        assertEquals(10_000L, lastDone["Push"]) // not 2_000: the backdated workout is not "last"
        assertEquals(6_000L, lastDone["Pull"])

        assertEquals(recent, logs.getRecentCompletedWorkoutsWithPerformances(1).single().workoutLog.id)
    }

    @Test fun history_ignoresUnfinishedWorkouts() = runBlocking {
        val ex = exercise("Bench")
        val unfinished = workout(5_000, null)
        set(unfinished, ex, 1, 100f, 5_100)
        assertTrue(logs.observeCompletedWithPerformances().first().isEmpty())
        assertTrue(logs.observeLastDoneByDay().first().isEmpty())
    }

    // ---------------------------------------------------------------------------------------------- 9

    @Test fun unfinishedDetection_returnsTheNewestRowWithNoCompletionTime() = runBlocking {
        assertNull(logs.getNewestUnfinished())
        workout(1_000, 2_000)                  // completed
        val olderOpen = workout(3_000, null)
        val newestOpen = workout(7_000, null)
        workout(9_000, 9_500)                  // completed, newest overall
        assertEquals(newestOpen, logs.getNewestUnfinished()!!.id)
        assertTrue(olderOpen != newestOpen)
    }
}
