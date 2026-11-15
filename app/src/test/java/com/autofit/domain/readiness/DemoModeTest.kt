package com.autofit.domain.readiness

import com.autofit.data.settings.DemoScenarioStore
import com.autofit.data.settings.demoOverrideFor
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** Demo mode: the sample signals go through the real maths, never reach history, and never exist in release. */
class DemoModeTest {

    // Interface stand-ins (the real fakes in AssessReadinessUseCaseTest are file-private).
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> stub(type: Class<T>, answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, m, args -> answer(m.name, args ?: emptyArray()) } as T

    private val now = 1_000_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private class Rig(rhrToday: Int?, delta: Float?, savedStreak: Int) {
        var saves = 0
        var completedAt = 0
        val rhr = RhrReadinessSnapshot(rhrToday, if (rhrToday == null) emptyList() else List(7) { 60 })
        val session = delta?.let {
            WorkoutSessionSummary(
                1, "Push A", 1_000_000_000_000L - 24L * 60 * 60 * 1000, 3000, 3, 100f, emptyList(),
                SessionEffort(2f, 2f + it, it, ReadinessLevel.GREEN)
            )
        }
        val saved = savedStreak
    }

    private fun rig(rhrToday: Int? = 63, delta: Float? = -0.5f, saved: Int = 0) = Rig(rhrToday, delta, saved)

    private fun usecaseFor(r: Rig, override: ReadinessSignalOverride?): AssessReadinessUseCase {
        val rhr = stub(RhrDataSource::class.java) { name, _ ->
            when (name) {
                "getRhrSnapshot" -> r.rhr
                "getAvailability" -> HealthConnectAvailability.Available
                else -> true
            }
        }
        val workouts = stub(WorkoutRepository::class.java) { name, _ -> if (name == "getLastCompletedSessionSummary") r.session else null }
        val readiness = stub(ReadinessRepository::class.java) { name, _ -> if (name == "getConsecutiveRedFlagsStreak") r.saved else null }
        return if (override == null) AssessReadinessUseCase(rhr, workouts, readiness, nowMillis = { now })
        else AssessReadinessUseCase(rhr, workouts, readiness, nowMillis = { now }, override = override)
    }

    private fun assessWith(scenario: DemoScenario) =
        runBlocking { usecaseFor(rig(rhrToday = null, delta = null), { demoSignalsFor(scenario) })() }

    // ---- 1. each scenario ----

    @Test fun green_isGreen_withNegativeDeviation_andNoDeload() {
        val a = assessWith(DemoScenario.GREEN)
        assertEquals(ReadinessLevel.GREEN, a.level)
        assertTrue(a.rhrDeviationPct!! < 0f)
        assertEquals(0, a.consecutiveReds)
        assertFalse(a.isDeload)
    }

    @Test fun yellow_isYellow_withPositiveDeviation() {
        val a = assessWith(DemoScenario.YELLOW)
        assertEquals(ReadinessLevel.YELLOW, a.level)
        assertTrue(a.rhrDeviationPct!! > 0f)
        assertEquals(0, a.consecutiveReds)
        assertFalse(a.isDeload)
    }

    @Test fun red_isRed_singleRed_noDeload() {
        val a = assessWith(DemoScenario.RED)
        assertEquals(ReadinessLevel.RED, a.level)
        assertTrue(a.rhrDeviationPct!! > 0f)
        assertEquals(1, a.consecutiveReds)
        assertFalse(a.isDeload)
    }

    @Test fun deload_isRedWithTwoConsecutiveReds_andDeload() {
        val a = assessWith(DemoScenario.DELOAD)
        assertEquals(ReadinessLevel.RED, a.level)
        assertEquals(2, a.consecutiveReds)
        assertTrue(a.isDeload)
    }

    @Test fun demoReasons_sayDemoValues() {
        assertTrue(assessWith(DemoScenario.RED).reasons.all { it.endsWith("(demo values)") })
    }

    @Test fun off_hasNoSignals() = assertNull(demoSignalsFor(DemoScenario.OFF))

    // ---- 2. null override == today's behaviour ----

    @Test fun noOverride_isIdenticalToTheDefaultBehaviour() {
        // Real inputs: RHR 63 (YELLOW), last session delta -0.5, saved streak 1.
        val plain = runBlocking { usecaseFor(rig(63, -0.5f, 1), null)() }
        val none = runBlocking { usecaseFor(rig(63, -0.5f, 1), ReadinessSignalOverride.None)() }
        val offScenario = runBlocking { usecaseFor(rig(63, -0.5f, 1), { demoSignalsFor(DemoScenario.OFF) })() }
        assertEquals(plain, none)
        assertEquals(plain, offScenario)
        assertEquals(ReadinessLevel.YELLOW, plain.level)
    }

    // ---- 3. no readiness save while a scenario is active ----

    private class Saves { var count = 0 }

    private fun readinessRecorder(saves: Saves) = stub(ReadinessRepository::class.java) { name, args ->
        when (name) {
            "saveReadinessAssessment" -> {
                saves.count++
                DailyReadinessRecord(args[0] as java.time.LocalDate, args[2] as com.autofit.domain.model.ReadinessAssessment, 0)
            }
            "getConsecutiveRedFlagsStreak" -> 0
            else -> null
        }
    }

    private val noopWorkouts = stub(WorkoutRepository::class.java) { _, _ -> null }

    private val anAssessment get() = assessWith(DemoScenario.RED)

    @Test fun finish_withActiveScenario_savesNoReadinessRow() {
        val saves = Saves()
        val finish = FinishWorkoutUseCase(noopWorkouts, readinessRecorder(saves)) { demoSignalsFor(DemoScenario.RED) }
        runBlocking { finish(1L, anAssessment) }
        assertEquals(0, saves.count)
    }

    @Test fun finish_withoutScenario_savesAsBefore() {
        val saves = Saves()
        val finish = FinishWorkoutUseCase(noopWorkouts, readinessRecorder(saves))
        runBlocking { finish(1L, anAssessment) }
        assertEquals(1, saves.count)
    }

    private val unfinished = UnfinishedWorkout(1, "Push A", null, now - day, 3, now - day)
    // Review M4: a readiness row is only filed when the last set is on "today", so today = the workout's own day here.
    private val unfinishedDay = java.time.Instant.ofEpochMilli(now - day).atZone(java.time.ZoneOffset.UTC).toLocalDate()

    @Test fun saveUnfinished_withActiveScenario_savesNoReadinessRow() {
        val saves = Saves()
        val assess = usecaseFor(rig(), { demoSignalsFor(DemoScenario.RED) })
        runBlocking { SaveUnfinishedWorkoutUseCase(noopWorkouts, readinessRecorder(saves), assess) { demoSignalsFor(DemoScenario.RED) }(unfinished, unfinishedDay, java.time.ZoneOffset.UTC) }
        assertEquals(0, saves.count)
    }

    @Test fun saveUnfinished_withoutScenario_savesAsBefore() {
        val saves = Saves()
        runBlocking { SaveUnfinishedWorkoutUseCase(noopWorkouts, readinessRecorder(saves), usecaseFor(rig(), null))(unfinished, unfinishedDay, java.time.ZoneOffset.UTC) }
        assertEquals(1, saves.count)
    }

    // ---- 4. scenario preview builder ----

    @Test fun preview_greaterWeightWhenFresher_andDeloadReducesReps() {
        val sets = (1..3).map { PreviousSet(it, 100f, 8, 2f) }
        val ex = PreviewExercise(
            "Bench Press", PerformanceLog("Bench Press", 100f, 8, 2f, 2f, ExperienceLevel.CONSISTENT), sets,
            isBodyweight = false, repRangeLow = 6, repRangeHigh = 10, targetRir = 2f, loadable = null
        )
        val cells = buildScenarioPreview(listOf(ex), simplified = false).single().cells
        val g = cells.getValue(DemoScenario.GREEN)
        val y = cells.getValue(DemoScenario.YELLOW)
        val r = cells.getValue(DemoScenario.RED)
        val d = cells.getValue(DemoScenario.DELOAD)
        assertEquals(listOf(ReadinessLevel.GREEN, ReadinessLevel.YELLOW, ReadinessLevel.RED, ReadinessLevel.RED), listOf(g.level, y.level, r.level, d.level))
        assertTrue(g.weightKg!! > y.weightKg!!)
        assertTrue(y.weightKg!! >= r.weightKg!!)
        assertTrue(r.weightKg!! > d.weightKg!!)
        assertTrue(d.isDeload && !r.isDeload)
        assertTrue(d.reps < r.reps)
    }

    // rep-range-clamp: a heavy single (110 kg x 1) in a 6-10 routine used to preview as "112.5 x 1".
    @Test fun preview_lastSetBelowTheRepRange_isShownInsideTheRange() {
        val ex = PreviewExercise(
            "Barbell Bench Press", PerformanceLog("Barbell Bench Press", 110f, 1, 0f, 1.5f, ExperienceLevel.CONSISTENT),
            listOf(PreviousSet(1, 110f, 1, 0f)),
            isBodyweight = false, repRangeLow = 6, repRangeHigh = 10, targetRir = 1.5f, loadable = null
        )
        val cells = buildScenarioPreview(listOf(ex), simplified = false).single().cells
        val g = cells.getValue(DemoScenario.GREEN)
        val y = cells.getValue(DemoScenario.YELLOW)
        val r = cells.getValue(DemoScenario.RED)
        val d = cells.getValue(DemoScenario.DELOAD)
        assertEquals(listOf(6, 6, 6), listOf(g.reps, y.reps, r.reps))
        // The deload rep cut (70 %) is applied to the in-range 6, not to the original single.
        assertEquals(4, d.reps)
        assertEquals(listOf(87.5f, 87.5f, 75f, 70f), listOf(g.weightKg, y.weightKg, r.weightKg, d.weightKg))
    }

    // ---- 5. release wiring ----

    @Test fun releaseWiring_passesNoOverride_andNeverCreatesTheStore() {
        var storeRequested = false
        val override = demoOverrideFor(debug = false) { storeRequested = true; null as DemoScenarioStore? }
        assertSame(ReadinessSignalOverride.None, override)
        assertFalse(storeRequested)
        assertNull(override.current())
    }
}
