package com.autofit.perf

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.RirSource
import com.autofit.domain.overload.LoadableSettings
import com.autofit.domain.overload.PrescribeOverloadUseCase
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.WarmupCandidate
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.workout.planWarmups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/**
 * NFR-01: the local maths for ONE session start must stay under [AutoFitConstants.NFR_MATHS_BUDGET_MS] (p95).
 * One run = assess readiness (7-day RHR baseline + last session's RIR effort) + prescribe 6 exercises through the
 * normal overload path (last session's sets with weight / reps / RIR) + plan their warm-ups.
 * Timed once per readiness flag (Green, Yellow, Red): 100 warm-up runs, then 1,000 timed runs each.
 * No database and no network are involved.
 */
class MathsTimingTest {

    /** Interface stand-in that answers every call with [answer]; keeps this test free of the JVM-only fakes. */
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> stub(type: Class<T>, answer: (String) -> Any?): T =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> answer(method.name) } as T

    private val names = listOf("Squat", "Bench Press", "Row", "Overhead Press", "Romanian Deadlift", "Lat Pulldown")
    private val groups = listOf("Quads", "Chest", "Back", "Shoulders", "Hamstrings", "Back")
    private val kgOf = names.indices.map { 40f + it * 7.5f }
    private val repMin = 6
    private val repMax = 10
    private val targetRir = 2f

    /** Both signals point the same way, so the fused (worst-signal-wins) level is the flag. 7-day baseline averages ~55.4 bpm. */
    private class Scenario(val flag: ReadinessLevel, val todayRhr: Int, val rirDelta: Float)

    private val scenarios = listOf(
        Scenario(ReadinessLevel.GREEN, todayRhr = 56, rirDelta = 0f),     // +1.1% RHR, on target
        Scenario(ReadinessLevel.YELLOW, todayRhr = 58, rirDelta = -0.5f), // +4.7% RHR (3..7%), slightly harder than planned
        Scenario(ReadinessLevel.RED, todayRhr = 62, rirDelta = -1.5f)     // +11.9% RHR (>7%), well below target RIR
    )
    private val baseline = listOf(55, 56, 54, 57, 55, 56, 55)

    private val prescribe = PrescribeOverloadUseCase()
    private val loadable = LoadableSettings(20.0, AutoFitConstants.DEFAULT_PLATES_KG)

    /** Last session's sets per exercise: 3 sets with weight, reps inside the range and a logged RIR. */
    private val previousSets = kgOf.map { kg -> (1..3).map { PreviousSet(it, kg, 8, 2f, RirSource.LOGGED) } }
    private val logs = names.mapIndexed { i, name -> PerformanceLog(name, kgOf[i], 8, 2f, targetRir, ExperienceLevel.CONSISTENT) }

    private fun assessFor(s: Scenario): AssessReadinessUseCase {
        val rhr = stub(RhrDataSource::class.java) { name ->
            if (name == "getRhrSnapshot") RhrReadinessSnapshot(todayRhr = s.todayRhr, sevenDayBaseline = baseline) else null
        }
        val lastSession = WorkoutSessionSummary(
            workoutId = 1, routineDayName = "Day 1", completedAtMillis = System.currentTimeMillis() - 24L * 60 * 60 * 1000,
            durationSeconds = 3600, totalSets = 18, totalVolumeKg = 6000f,
            exercises = names.mapIndexed { i, n -> ExerciseSessionSummary(n, 3, BestSet(kgOf[i], 8), kgOf[i] * 24) },
            effort = SessionEffort(targetRir, targetRir + s.rirDelta, s.rirDelta, s.flag)
        )
        val workouts = stub(WorkoutRepository::class.java) { name -> if (name == "getLastCompletedSessionSummary") lastSession else null }
        val readiness = stub(ReadinessRepository::class.java) { name -> if (name == "getConsecutiveRedFlagsStreak") 0 else null }
        return AssessReadinessUseCase(rhr, workouts, readiness)
    }

    private fun sessionStart(assess: AssessReadinessUseCase): Int {
        val a = runBlocking { assess() }
        var sink = a.level.ordinal
        val working = names.indices.map { i ->
            val rec = prescribe(logs[i], previousSets[i], false, repMin, repMax, targetRir, a.level, loadable)
            sink += rec?.recommendedReps ?: 0
            rec?.recommendedWeightKg?.toDouble()
        }
        val warmups = planWarmups(
            names.indices.map { WarmupCandidate(groups[it], isCompound = true, isWeighted = true, isBarbell = it < 4, workingKg = working[it]) },
            autoWarmups = true, barKg = 20.0
        )
        return sink + warmups.sumOf { it.size }
    }

    private fun median(sorted: List<Double>) = sorted[sorted.size / 2]
    private fun p95(sorted: List<Double>) = sorted[(sorted.size * 95) / 100 - 1]

    private fun report(line: String) {
        Log.i("NFR01", line)
        // Shows in the `adb shell am instrument -w` output as well.
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply { putString("stream", "\n$line\n") })
    }

    @Test fun readinessPlusOverloadForOneSession_p95_isUnderTheBudget() {
        var sink = 0
        val all = ArrayList<Double>()
        val failures = ArrayList<String>()
        for (s in scenarios) {
            val assess = assessFor(s)
            // The scenario must really produce its flag and every exercise must take the normal overload path.
            assertEquals(s.flag, runBlocking { assess() }.level)
            names.indices.forEach {
                assertNotNull(prescribe(logs[it], previousSets[it], false, repMin, repMax, targetRir, s.flag, loadable))
            }

            repeat(100) { sink += sessionStart(assess) }
            val ms = List(1000) {
                val t0 = System.nanoTime()
                sink += sessionStart(assess)
                (System.nanoTime() - t0) / 1_000_000.0
            }.sorted()
            all += ms
            val line = "NFR-01 %-6s median=%.3f ms p95=%.3f ms max=%.3f ms (budget %d ms, 1000 runs)"
                .format(s.flag, median(ms), p95(ms), ms.last(), AutoFitConstants.NFR_MATHS_BUDGET_MS)
            report(line)
            if (p95(ms) >= AutoFitConstants.NFR_MATHS_BUDGET_MS) failures += line
        }
        all.sort()
        val overall = "NFR-01 OVERALL median=%.3f ms p95=%.3f ms max=%.3f ms (budget %d ms, 3000 runs, sink=%d)"
            .format(median(all), p95(all), all.last(), AutoFitConstants.NFR_MATHS_BUDGET_MS, sink)
        report(overall)
        if (p95(all) >= AutoFitConstants.NFR_MATHS_BUDGET_MS) failures += overall
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
