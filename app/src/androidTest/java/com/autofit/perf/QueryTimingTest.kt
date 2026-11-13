package com.autofit.perf

import android.util.Log
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.autofit.data.local.AppDatabase
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.repository.HistoryRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.RoutineRepositoryImpl
import com.autofit.data.repository.WorkoutRepositoryImpl
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.routine.RoutineSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * final-audit 2.2 + 2.4: database read timings with a LARGE synthetic history (500 completed workouts x 6 exercises
 * x 4 sets = 12,000 set rows) in an in-memory Room database. Never the owner's data. Each path is timed through the
 * same repository call the app uses (so mapping cost is included), median of 20 runs after 3 warm-ups, and must stay
 * under NFR_QUERY_BUDGET_MS. The index list and EXPLAIN QUERY PLAN of each underlying SQL are printed, not asserted.
 */
class QueryTimingTest {

    private lateinit var db: AppDatabase
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val workouts = 500
    private val exercisesPerWorkout = 6
    private val setsPerExercise = 4
    private var firstExerciseId = 0L

    private fun report(line: String) {
        Log.i("NFR_DB", line)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply { putString("stream", "\n$line\n") })
    }

    @Before fun seed() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val ids = (1..exercisesPerWorkout).map {
            db.masterExerciseDao().insertOne(
                MasterExerciseEntity(name = "Synthetic Lift $it", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true)
            )
        }
        firstExerciseId = ids.first()
        db.withTransaction {
            // One workout every 2 days going back from today, so 29 fall inside the 56-day window.
            for (w in 0 until workouts) {
                val start = now - w * 2 * day - 3_600_000L
                val id = db.workoutLogDao().insert(
                    WorkoutLogEntity(routineDayName = "Day ${w % 3}", startedAtMillis = start, completedAtMillis = start + 3_600_000L)
                )
                db.exercisePerformanceDao().insertAll(ids.flatMap { ex ->
                    (1..setsPerExercise).map { s ->
                        ExercisePerformanceEntity(
                            workoutLogId = id, exerciseId = ex, setNumber = s, weightKg = 60f + (w % 10),
                            reps = 8, rirAchieved = 2f, timestampMillis = start + s * 60_000L
                        )
                    }
                })
            }
        }
        val routines = RoutineRepositoryImpl(db.savedRoutineDao(), db.routineFolderDao())
        repeat(3) { routines.createFolder("Folder $it") }
        repeat(12) { r ->
            val routine = GeneratedRoutine(
                "Routine $r",
                (1..4).map { d -> RoutineDay("Day $d", (1..6).map { e -> RoutineExercise("Synthetic Lift $e", 3, 8, 12, 2f) }) }
            )
            routines.saveNew(routine, RoutineSource.CUSTOM)
        }
    }

    @After fun close() = db.close()

    private fun median(ms: List<Double>) = ms.sorted()[ms.size / 2]

    private fun <T> time(label: String, failures: MutableList<String>, block: suspend () -> T): T = runBlocking {
        var last: T = block()
        repeat(2) { last = block() }
        val ms = List(20) {
            val t0 = System.nanoTime()
            last = block()
            (System.nanoTime() - t0) / 1_000_000.0
        }
        val line = "NFR-DB %-34s median=%.2f ms max=%.2f ms (budget %d ms, 20 runs)"
            .format(label, median(ms), ms.max(), AutoFitConstants.NFR_QUERY_BUDGET_MS)
        report(line)
        if (median(ms) >= AutoFitConstants.NFR_QUERY_BUDGET_MS) failures += line
        last
    }

    private fun printRows(title: String, sql: String, args: Array<Any> = emptyArray()) {
        val lines = ArrayList<String>()
        db.openHelper.readableDatabase.query(sql, args).use { c ->
            while (c.moveToNext()) lines += (0 until c.columnCount).joinToString(" | ") { c.getString(it) ?: "null" }
        }
        report("$title\n  " + lines.joinToString("\n  "))
    }

    @Test fun largeHistory_readPaths_areUnderTheQueryBudget() {
        val failures = ArrayList<String>()
        val history = HistoryRepositoryImpl(db.workoutLogDao(), db.masterExerciseDao())
        val workoutRepo = WorkoutRepositoryImpl(
            db.workoutLogDao(), db.exercisePerformanceDao(), db.masterExerciseDao(), ReadinessRepositoryImpl(db.readinessHistoryDao())
        )
        val routines = RoutineRepositoryImpl(db.savedRoutineDao(), db.routineFolderDao())

        report("NFR-DB data set: $workouts completed workouts x $exercisesPerWorkout exercises x $setsPerExercise sets " +
            "= ${workouts * exercisesPerWorkout * setsPerExercise} set rows (in-memory Room, synthetic)")

        val all = time("History list (observeCompleted)", failures) { history.observeCompletedWorkouts().first() }
        val progress = time("Exercise progress (observeExerciseHistory)", failures) { history.observeExerciseHistory(firstExerciseId).first() }
        val since = time("getCompletedSessionsSince(56 d)", failures) { workoutRepo.getCompletedSessionsSince(now - 56 * day) }
        val recent = time("getRecentCompletedWorkouts(2)", failures) { workoutRepo.getRecentCompletedWorkouts(2) }
        val lib = time("Routines + folders", failures) { routines.observeRoutines().first() to routines.observeFolders().first() }

        // The timed calls must really return the data set, otherwise a fast time means nothing.
        assertEquals(workouts, all.size)
        assertEquals(workouts, progress.size)
        assertEquals(29, since.size) // completed at now - w*2 days, w = 0..28 inclusive
        assertEquals(2, recent.size)
        assertEquals(12, lib.first.size)
        assertEquals(3, lib.second.size)

        // 2.4 index check: printed evidence only. A missing index is a report finding, not a fix.
        for (table in listOf("workout_logs", "exercise_performances", "saved_routines", "routine_folders")) {
            printRows("INDEX_LIST $table (seq | name | unique | origin | partial)", "PRAGMA index_list(`$table`)")
        }
        val plans = listOf(
            "History list / progress" to "SELECT * FROM workout_logs WHERE completedAtMillis IS NOT NULL ORDER BY completedAtMillis DESC",
            "getCompletedSince" to "SELECT * FROM workout_logs WHERE completedAtMillis IS NOT NULL AND completedAtMillis >= ${now - 56 * day} ORDER BY completedAtMillis DESC",
            "getRecentCompleted" to "SELECT * FROM workout_logs WHERE completedAtMillis IS NOT NULL ORDER BY completedAtMillis DESC LIMIT 2",
            "@Relation sets fetch" to "SELECT * FROM exercise_performances WHERE workoutLogId IN (1,2,3)",
            "Master names (observeAll)" to "SELECT * FROM master_exercises ORDER BY name ASC",
            "Master name (getById)" to "SELECT * FROM master_exercises WHERE id = 1",
            "Routines" to "SELECT * FROM saved_routines ORDER BY isActive DESC, createdAtMillis DESC, id DESC",
            "Folders" to "SELECT * FROM routine_folders ORDER BY position ASC, id ASC"
        )
        for ((label, sql) in plans) printRows("QUERY_PLAN $label (id | parent | notused | detail)", "EXPLAIN QUERY PLAN $sql")

        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
