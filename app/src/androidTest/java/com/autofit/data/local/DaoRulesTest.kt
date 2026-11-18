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

    // ---------------------------------------------------------------------------------------------- edit workout

    @Test fun replaceWorkoutSets_replacesTheRows_andKeepsTheWorkoutRowFields() = runBlocking {
        val bench = exercise("Bench")
        val w = logs.insert(WorkoutLogEntity(routineDayName = "Push", startedAtMillis = 1_000, completedAtMillis = 5_000, routineId = 9, importSource = "STRONG_CSV", importBatchId = "b1"))
        set(w, bench, 1, 100f, 1_100); set(w, bench, 2, 100f, 1_200); set(w, bench, 3, 100f, 1_300)
        perf.replaceWorkoutSets(
            w,
            listOf(
                ExercisePerformanceEntity(workoutLogId = 0, exerciseId = bench, setNumber = 1, weightKg = 102.5f, reps = 5, rirAchieved = 2f, timestampMillis = 1_100),
                ExercisePerformanceEntity(workoutLogId = 0, exerciseId = bench, setNumber = 2, weightKg = 102.5f, reps = 4, rirAchieved = null, timestampMillis = 1_101, rirSource = null)
            ),
            times = null
        )
        val rows = perf.getForWorkout(w)
        assertEquals(listOf(102.5f, 102.5f), rows.map { it.weightKg })
        assertEquals(listOf(1, 2), rows.map { it.setNumber })
        assertTrue(rows.all { it.workoutLogId == w })
        val log = logs.getById(w)!!
        assertEquals(1_000L, log.startedAtMillis) // times untouched when none are given
        assertEquals(5_000L, log.completedAtMillis)
        assertEquals(9L, log.routineId)
        assertEquals("STRONG_CSV", log.importSource)
        assertEquals("b1", log.importBatchId)
    }

    @Test fun replaceWorkoutSets_keepsThePrescribedColumns_andANewSetHasNone() = runBlocking {
        val bench = exercise("Bench")
        val w = workout(1_000, 5_000)
        val prescribed = ExercisePerformanceEntity(
            workoutLogId = 0, exerciseId = bench, setNumber = 1, weightKg = 100f, reps = 5, rirAchieved = 2f,
            timestampMillis = 1_100, prescribedWeightKg = 102.5f, prescribedReps = 6
        )
        val added = prescribed.copy(setNumber = 2, timestampMillis = 1_101, prescribedWeightKg = null, prescribedReps = null)
        perf.replaceWorkoutSets(w, listOf(prescribed, added), times = null)
        val rows = perf.getForWorkout(w)
        assertEquals(102.5f, rows[0].prescribedWeightKg)
        assertEquals(6, rows[0].prescribedReps)
        assertEquals(null, rows[1].prescribedWeightKg)
        assertEquals(null, rows[1].prescribedReps)
    }

    @Test fun getLastTwoSessionsSets_returnsOnlyTheTwoNewestCompletedSessions_excludingTheCurrentOne() = runBlocking {
        val bench = exercise("Bench")
        val oldest = workout(1_000, 2_000); val mid = workout(3_000, 4_000); val newest = workout(5_000, 6_000)
        val current = workout(7_000, null)
        listOf(oldest, mid, newest, current).forEachIndexed { i, id -> set(id, bench, 1, 100f + i, 1_100L + i * 2_000) }
        val rows = perf.getLastTwoSessionsSets(bench, excludeWorkoutId = current)
        assertEquals(listOf(newest, mid), rows.map { it.workoutLogId })
    }

    @Test fun replaceWorkoutSets_updatesTheTimes_onlyWhenGiven() = runBlocking {
        val bench = exercise("Bench")
        val w = workout(1_000, 5_000)
        set(w, bench, 1, 100f, 1_100)
        val row = ExercisePerformanceEntity(workoutLogId = 0, exerciseId = bench, setNumber = 1, weightKg = 100f, reps = 5, rirAchieved = 2f, timestampMillis = 1_100)
        perf.replaceWorkoutSets(w, listOf(row), times = 2_000L to 6_000L)
        assertEquals(2_000L, logs.getById(w)!!.startedAtMillis)
        assertEquals(6_000L, logs.getById(w)!!.completedAtMillis)
    }

    @Test fun replaceWorkoutSets_isOneTransaction_aFailedInsertLeavesNothingPartial() = runBlocking {
        val bench = exercise("Bench")
        val w = workout(1_000, 5_000)
        set(w, bench, 1, 100f, 1_100); set(w, bench, 2, 105f, 1_200)
        val good = ExercisePerformanceEntity(workoutLogId = 0, exerciseId = bench, setNumber = 1, weightKg = 200f, reps = 1, rirAchieved = 0f, timestampMillis = 1_100)
        val bad = good.copy(exerciseId = 9_999, setNumber = 2) // no such exercise: the RESTRICT foreign key fails mid-transaction
        try {
            perf.replaceWorkoutSets(w, listOf(good, bad), times = 2_000L to 6_000L)
            fail("the insert of an unknown exercise should have failed")
        } catch (expected: SQLiteConstraintException) {
        }
        // The DELETE that ran first is rolled back, and the times were never changed.
        assertEquals(listOf(100f, 105f), perf.getForWorkout(w).map { it.weightKg })
        assertEquals(1_000L, logs.getById(w)!!.startedAtMillis)
        assertEquals(5_000L, logs.getById(w)!!.completedAtMillis)
    }

    @Test fun previousSetsBefore_isTheSessionBeforeThisWorkout_notANewerOne() = runBlocking {
        val bench = exercise("Bench")
        val older = workout(1_000, 2_000)
        val edited = workout(10_000, 11_000)
        val newer = workout(20_000, 21_000)
        set(older, bench, 1, 70f, 1_500); set(edited, bench, 1, 80f, 10_500); set(newer, bench, 1, 90f, 20_500)
        // The live query would pick the newest OTHER workout (90 kg); edit mode must pick the one before.
        assertEquals(90f, perf.getPreviousSessionSets(bench, edited).single().weightKg, 0f)
        assertEquals(70f, perf.getPreviousSessionSetsBefore(bench, edited, 10_000).single().weightKg, 0f)
        assertTrue(perf.getPreviousSessionSetsBefore(bench, older, 1_000).isEmpty()) // nothing before the first workout
    }

    @Test fun anEditedWorkout_feedsTheLastPerformance_andKeepsItsExerciseOrder() = runBlocking {
        val bench = exercise("Bench")
        val row = exercise("Row")
        val w = workout(1_000, 5_000)
        set(w, bench, 1, 100f, 1_100); set(w, row, 1, 60f, 1_200)
        perf.replaceWorkoutSets(
            w,
            listOf(
                ExercisePerformanceEntity(workoutLogId = 0, exerciseId = row, setNumber = 1, weightKg = 62.5f, reps = 8, rirAchieved = 2f, timestampMillis = 1_100),
                ExercisePerformanceEntity(workoutLogId = 0, exerciseId = bench, setNumber = 1, weightKg = 102.5f, reps = 5, rirAchieved = 2f, timestampMillis = 1_101)
            ),
            times = null
        )
        assertEquals(102.5f, perf.getLastPerformanceForExercise(bench)!!.weightKg, 0f)
        assertEquals(62.5f, perf.getLastPerformanceForExercise(row)!!.weightKg, 0f)
        val order = logs.getWithPerformances(w)!!.performances.sortedWith(compareBy({ it.timestampMillis }, { it.id })).map { it.exerciseId }
        assertEquals(listOf(row, bench), order)
    }

    // beginner effort: one tap writes the estimate onto every WORKING set of one exercise in one workout.
    @Test fun effortTap_updatesEveryWorkingSetOfThatExerciseOnly() = runBlocking {
        val bench = exercise("Bench")
        val row = exercise("Row")
        val w1 = workout(1_000, null)
        val w2 = workout(2_000, null)
        set(w1, bench, 1, 80f, 1_100); set(w1, bench, 2, 80f, 1_200); set(w1, row, 1, 60f, 1_300); set(w2, bench, 1, 80f, 2_100)
        perf.setEffortForExercise(w1, bench, 3f, "EFFORT_TAP")
        val rows = perf.getForWorkout(w1)
        assertTrue(rows.filter { it.exerciseId == bench }.all { it.rirAchieved == 3f && it.rirSource == "EFFORT_TAP" })
        assertTrue(rows.filter { it.exerciseId == row }.all { it.rirAchieved == 2f && it.rirSource == null }) // other exercise untouched
        assertTrue(perf.getForWorkout(w2).all { it.rirAchieved == 2f && it.rirSource == null }) // other workout untouched
        perf.setEffortForExercise(w1, bench, 0f, "EFFORT_TAP") // a changed tap overwrites
        assertTrue(perf.getForWorkout(w1).filter { it.exerciseId == bench }.all { it.rirAchieved == 0f })
        perf.setEffortForExercise(w1, bench, null, null) // clearing
        assertTrue(perf.getForWorkout(w1).filter { it.exerciseId == bench }.all { it.rirAchieved == null && it.rirSource == null })
    }

    @Test fun effortTap_neverTouchesACardioRow() = runBlocking {
        val bike = exercise("Bike")
        val w = workout(1_000, null)
        perf.insert(ExercisePerformanceEntity(workoutLogId = w, exerciseId = bike, setNumber = 1, weightKg = 0f, reps = 0, rirAchieved = null, timestampMillis = 1_100, durationSec = 1200))
        perf.setEffortForExercise(w, bike, 3f, "EFFORT_TAP")
        assertNull(perf.getForWorkout(w).single().rirAchieved)
    }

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
        val manager = CustomExerciseManager(library, RoutineRepositoryImpl(routines, db.routineFolderDao()))
        val result = manager.delete(library.getById(id)!!)
        assertTrue(result is CustomExerciseResult.Blocked)
        assertNotNull(master.getById(id))
        assertEquals(1, perf.getForWorkout(w).size)
    }

    @Test fun unusedCustomExercise_canBeDeleted() = runBlocking {
        val id = exercise("My Unused", custom = true)
        val library = MasterExerciseRepositoryImpl(master, perf)
        val manager = CustomExerciseManager(library, RoutineRepositoryImpl(routines, db.routineFolderDao()))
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

    // ---------------------------------------------------------------- routine folders (schema v13)

    private suspend fun routine(name: String, folderId: Long? = null, active: Boolean = false) = routines.insert(
        SavedRoutineEntity(routineName = name, routineJson = "{}", isActive = active, createdAtMillis = 1L, source = RoutineSourceDb.CUSTOM, folderId = folderId)
    )

    @Test fun deletingAFolder_unfilesItsRoutines_deletesOnlyTheFolder_andKeepsHistoryAndOtherFolders() = runBlocking {
        val folders = db.routineFolderDao()
        val f1 = folders.insertAtEnd("Upper Lower", 1L)
        val f2 = folders.insertAtEnd("Other", 2L)
        val a = routine("A", f1, active = true)
        val b = routine("B", f1)
        val c = routine("C", f2)
        val d = routine("D")
        val workoutId = workout(1_000, 2_000, routineId = a)

        folders.deleteFolder(f1)

        val all = routines.observeAll().first().associateBy { it.id }
        assertEquals(4, all.size) // no routine deleted
        assertNull(all.getValue(a).folderId)
        assertNull(all.getValue(b).folderId)
        assertEquals(f2, all.getValue(c).folderId) // another folder is untouched
        assertNull(all.getValue(d).folderId)
        assertTrue(all.getValue(a).isActive) // the active flag is unchanged
        assertEquals(listOf("Other"), folders.observeAll().first().map { it.name })
        assertNotNull(logs.getById(workoutId)) // history unchanged
        assertEquals(a, logs.getById(workoutId)?.routineId)
    }

    @Test fun newFolders_goToTheEnd_inPositionOrder_andCollapseIsStored() = runBlocking {
        val folders = db.routineFolderDao()
        val first = folders.insertAtEnd("First", 1L)
        val second = folders.insertAtEnd("Second", 2L)
        folders.setCollapsed(first, true)
        folders.rename(second, "Renamed")
        val rows = folders.observeAll().first()
        assertEquals(listOf(first, second), rows.map { it.id })
        assertEquals(listOf(0, 1), rows.map { it.position })
        assertEquals(listOf(true, false), rows.map { it.collapsed })
        assertEquals("Renamed", rows.last().name)
    }

    @Test fun movingARoutine_filesAndUnfilesIt() = runBlocking {
        val folder = db.routineFolderDao().insertAtEnd("F", 1L)
        val id = routine("A")
        routines.setFolder(id, folder)
        assertEquals(folder, routines.getById(id)?.folderId)
        routines.setFolder(id, null)
        assertNull(routines.getById(id)?.folderId)
    }

    @Test fun duplicatingARoutine_keepsItsFolder_throughTheRealRepository() = runBlocking {
        val folder = db.routineFolderDao().insertAtEnd("F", 1L)
        val repo = RoutineRepositoryImpl(routines, db.routineFolderDao())
        // A real, decodable routine: saveNew encodes it, duplicate reads it back.
        val original = repo.saveNew(
            com.autofit.domain.model.GeneratedRoutine("A", listOf(com.autofit.domain.model.RoutineDay("D", listOf(com.autofit.domain.model.RoutineExercise("Squat", 3, 6, 10, 2f))))),
            com.autofit.domain.routine.RoutineSource.CUSTOM
        )
        repo.moveRoutine(original, folder)
        val copy = repo.duplicate(original)
        assertNotNull(copy)
        assertEquals(folder, repo.getRoutine(copy!!)?.folderId)
    }
}
