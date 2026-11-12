package com.autofit.domain.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class StrongImportPlanTest {

    private fun key(name: String) = canonicalKey(name)

    private fun workout(vararg rows: String): ImportPlan {
        val text = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,RPE\n" + rows.joinToString("\n") + "\n"
        val p = parseStrongCsv(text) as StrongParseResult.Success
        return buildImportPlan(p.rows, p.invalidRows, ImportOptions(), UTC)
    }

    @Test fun rowsAreGroupedByDate_intoWorkouts() {
        val plan = samplePlan()
        assertEquals(5, plan.workouts.size)
        assertEquals(listOf("Push Day, Heavy", "Legs", "Cardio", "Quick", "Imported workout"), plan.workouts.map { it.name })
    }

    @Test fun warmupsAreSkipped_dropsByDefault_andFailureHasRirZero() {
        val plan = samplePlan()
        assertEquals(1, plan.skipped.warmups)
        assertEquals(1, plan.skipped.drops)
        val bench = plan.workouts[0].sets.filter { it.key == key("Bench Press (Barbell)") }
        assertEquals(3, bench.size) // 1, 2 and F; the W and D rows are not in
        assertEquals(listOf<Float?>(2f, 0f, 0f), bench.map { it.rir }) // RPE 8 -> 2, RPE 10 -> 0, F -> 0
    }

    @Test fun dropSets_areIncludedWithTheOption() {
        val plan = samplePlan(ImportOptions(includeDrops = true))
        assertEquals(0, plan.skipped.drops)
        assertEquals(4, plan.workouts[0].sets.count { it.key == key("Bench Press (Barbell)") })
    }

    @Test fun rpeBecomesRir_clamped_andEmptyStaysNull() {
        val plan = workout(
            "2026-01-05 10:00:00,A,1h,X,1,50,5,0,0,6", "2026-01-05 10:00:00,A,1h,X,2,50,5,0,0,10",
            "2026-01-05 10:00:00,A,1h,X,3,50,5,0,0,4", "2026-01-05 10:00:00,A,1h,X,4,50,5,0,0,"
        )
        assertEquals(listOf<Float?>(4f, 0f, 5f, null), plan.workouts.single().sets.map { it.rir }) // 10 - 4 = 6, clamped to 5
    }

    @Test fun durations_endTimeIsStartPlusDuration_withAOneMinuteFloor() {
        val plan = samplePlan()
        val a = plan.workouts[0]
        assertEquals(7080_000L, a.endMillis - a.startMillis)
        assertEquals(60_000L, plan.workouts[3].endMillis - plan.workouts[3].startMillis) // 48s -> 1 minute
        assertEquals(60_000L, plan.workouts[4].endMillis - plan.workouts[4].startMillis) // no duration -> 1 minute
    }

    @Test fun startTime_usesTheGivenTimeZone() {
        val p = parsedSample()
        val utc = buildImportPlan(p.rows, p.invalidRows, ImportOptions(), UTC).workouts[0].startMillis
        val tokyo = buildImportPlan(p.rows, p.invalidRows, ImportOptions(), ZoneId.of("Asia/Tokyo")).workouts[0].startMillis
        assertEquals(9 * 3600_000L, utc - tokyo)
        assertEquals(LocalDateTime.of(2026, 1, 5, 18, 30).atZone(UTC).toInstant().toEpochMilli(), utc)
    }

    @Test fun workoutNames_optionUsesImportedWorkout() {
        val plan = samplePlan(ImportOptions(useFileNames = false))
        assertTrue(plan.workouts.all { it.name == "Imported workout" })
    }

    @Test fun lbConvertsToKg_roundedToTwoDecimals_repsRounded() {
        val plan = workout("2026-01-05 10:00:00,A,1h,X,1,135,8.6,0,0,")
        val kg = buildImportPlan((parseStrongCsv("Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps\n2026-01-05 10:00:00,A,1h,X,1,135,8.6\n") as StrongParseResult.Success).rows, 0, ImportOptions(unit = WeightUnit.LB), UTC)
        assertEquals(61.23f, kg.workouts.single().sets.single().weightKg, 0.0001f) // 135 x 0.45359237 = 61.2350
        assertEquals(9, kg.workouts.single().sets.single().reps)
        assertEquals(135f, plan.workouts.single().sets.single().weightKg, 0f) // kg: unchanged
    }

    @Test fun cardioRows_areTimeOrDistanceOnly_distanceKmOrMiles() {
        val plan = samplePlan()
        val run = plan.workouts[2].sets.first { it.key == key("Running (Treadmill)") }
        assertTrue(run.cardioShaped)
        assertEquals(1800, run.seconds)
        assertEquals(5200, run.distanceMeters)
        assertNull(run.rir)
        val miles = buildImportPlan(parsedSample().rows, 0, ImportOptions(unit = WeightUnit.LB), UTC)
            .workouts[2].sets.first { it.key == key("Running (Treadmill)") }
        assertEquals(8369, miles.distanceMeters) // 5.2 miles
    }

    @Test fun aRowWithNothingUsable_isCountedAsInvalid() {
        val plan = workout("2026-01-05 10:00:00,A,1h,X,1,50,5,0,0,", "2026-01-05 10:00:00,A,1h,Y,1,0,0,0,0,")
        assertEquals(1, plan.skipped.invalid)
        assertEquals(1, plan.workouts.single().sets.size)
    }

    @Test fun aWorkoutWithNoImportableSets_isDropped() {
        val plan = workout("2026-01-05 10:00:00,A,1h,X,W,20,10,0,0,")
        assertTrue(plan.workouts.isEmpty())
    }

    @Test fun exerciseUses_listEveryName_withSetCounts() {
        val uses = samplePlan().exerciseUses.associateBy { it.key }
        assertEquals(10, uses.size)
        assertEquals(3, uses.getValue(key("Bench Press (Barbell)")).setCount)
        assertEquals("Lateral Raise (Dumbbell)", uses.getValue(key("Lateral Raise (Dumbbell)")).displayName) // trailing space trimmed
        assertTrue(uses.getValue(key("Plank")).allCardioShaped)
        assertFalse(uses.getValue(key("Squat (Barbell)")).allCardioShaped)
    }

    // ------------------------------------------------------------------ resolve

    private val strength = Resolution.Target(1, isCardio = false)

    private fun resolveAll(plan: ImportPlan, existing: Set<Long> = emptySet()): ImportInsertion {
        val ids = plan.exerciseUses.mapIndexed { i, u ->
            u.key to Resolution.Target(i + 1L, isCardio = u.key == key("Running (Treadmill)") || u.key == key("Walking"))
        }.toMap()
        return resolveImport(plan, ids, existing)
    }

    @Test fun setsAreRenumbered_perExercisePerWorkout() {
        val out = resolveAll(samplePlan())
        val bench = out.workouts[0].sets.filter { it.exerciseId == samplePlan().exerciseUses.indexOfFirst { u -> u.key == key("Bench Press (Barbell)") } + 1L }
        assertEquals(listOf(1, 2, 3), bench.map { it.setNumber })
    }

    @Test fun aWorkout_isAllOrNothing_andCardioIsOneLogPerExercise() {
        val out = resolveAll(samplePlan())
        assertEquals(5, out.workouts.size)
        val cardio = out.workouts[2]
        assertEquals(2, cardio.cardio.size)
        assertTrue(cardio.sets.isEmpty())
        assertEquals(InsertCardio(cardio.cardio[0].exerciseId, 1800, 5200), cardio.cardio[0])
    }

    @Test fun cardioRowsOfAStrengthExercise_areSkippedAndCounted() {
        val out = resolveAll(samplePlan())
        assertEquals(1, out.counts.timedSkipped) // the timed plank
    }

    @Test fun existingStartSeconds_areDuplicates() {
        val plan = samplePlan()
        val existing = plan.workouts.take(2).map { it.startMillis / 1000 }.toSet()
        val out = resolveAll(plan, existing)
        assertEquals(3, out.workouts.size)
        assertEquals(2, out.counts.duplicates)
        assertEquals(0, resolveAll(plan, plan.workouts.map { it.startMillis / 1000 }.toSet()).workouts.size)
    }

    @Test fun skippedNames_leaveOutTheirRows_andEmptyWorkoutsAreDropped() {
        val plan = samplePlan()
        val out = resolveImport(plan, emptyMap(), emptySet()) // nothing decided = everything skipped
        assertTrue(out.workouts.isEmpty())
        assertEquals(5, out.counts.emptyWorkouts)
        assertEquals(plan.workouts.sumOf { it.sets.size }, out.counts.skippedByChoice)
    }

    @Test fun skippingOneName_keepsTheRest() {
        val plan = samplePlan()
        val res = plan.exerciseUses.mapIndexed { i, u -> u.key to Resolution.Target(i + 1L, false) }.toMap() + (key("Pull Up") to Resolution.Skip)
        val out = resolveImport(plan, res, emptySet())
        assertEquals(2, out.counts.skippedByChoice)
    }
}
