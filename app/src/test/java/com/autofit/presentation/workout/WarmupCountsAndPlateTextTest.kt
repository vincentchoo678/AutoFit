package com.autofit.presentation.workout

import com.autofit.domain.model.MasterExercise
import com.autofit.domain.workout.FinishOutcome
import com.autofit.domain.workout.WarmupStep
import com.autofit.domain.workout.finishOutcome
import com.autofit.domain.workout.platesPerSide
import org.junit.Assert.assertEquals
import org.junit.Test

class WarmupCountsAndPlateTextTest {

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet())

    private fun row(n: Int, done: Boolean) = SetRowUiState(rowId = n.toLong(), setNumber = n, kgText = "80", repsText = "8", rirText = "2", isDone = done)

    private fun exercise(workingTicked: Int, workingTotal: Int, warmupsTicked: Int) = ActiveExerciseUiState(
        exercise = bench, targetSets = workingTotal, repRangeLow = 6, repRangeHigh = 10, targetRir = 2f,
        recommendedWeightKg = 80f, recommendedReps = 8, isFirstTimeExercise = false, overloadRationale = "",
        rows = (1..workingTotal).map { row(it, it <= workingTicked) }, restSeconds = 180,
        warmupPlan = listOf(WarmupStep(31.25, 8), WarmupStep(47.5, 5), WarmupStep(63.75, 3)),
        warmups = (1..3).map { WarmupRowUiState(100L + it, "W$it", WarmupStep(30.0 + it, 5), isDone = it <= warmupsTicked) }
    )

    @Test fun warmupTicksDoNotChangeTheWorkingSetCounts() {
        val none = listOf(exercise(workingTicked = 1, workingTotal = 4, warmupsTicked = 0))
        val all = listOf(exercise(workingTicked = 1, workingTotal = 4, warmupsTicked = 3))
        assertEquals(1 to 4, countWorkingSets(none))
        assertEquals(1 to 4, countWorkingSets(all)) // progress bar and "<n> sets" counts ignore warm-ups
    }

    @Test fun finishWarningIgnoresWarmups() {
        // 3 warm-ups unticked must not produce an "unticked sets" warning when every working set is done.
        val (ticked, total) = countWorkingSets(listOf(exercise(workingTicked = 4, workingTotal = 4, warmupsTicked = 0)))
        assertEquals(FinishOutcome.FinishNow, finishOutcome(ticked, total))
        // Warm-ups ticked but no working set: still the empty-session discard, not a finish.
        val (t2, n2) = countWorkingSets(listOf(exercise(workingTicked = 0, workingTotal = 4, warmupsTicked = 3)))
        assertEquals(FinishOutcome.DiscardEmpty, finishOutcome(t2, n2))
        val (t3, n3) = countWorkingSets(listOf(exercise(workingTicked = 2, workingTotal = 4, warmupsTicked = 3)))
        assertEquals(FinishOutcome.ConfirmUnticked(2), finishOutcome(t3, n3))
    }

    @Test fun warmupsLiveOutsideTheSavedRows() {
        // Only [rows] are ever logged (onToggleSet reads rows); warm-ups are a separate list with no set numbers.
        val ex = exercise(2, 4, 3)
        assertEquals(listOf(1, 2, 3, 4), ex.rows.map { it.setNumber })
        assertEquals(listOf("W1", "W2", "W3"), ex.warmups.map { it.label })
    }

    // ---- plate wording ----

    @Test fun plateFormatting() {
        assertEquals("25", formatPlate(25.0))
        assertEquals("2.5", formatPlate(2.5))
        assertEquals("1.25", formatPlate(1.25))
        assertEquals("25 + 5 + 2.5", plateList(listOf(25.0, 5.0, 2.5)))
        assertEquals("No plates", plateList(emptyList()))
    }

    @Test fun closestLoadLine() {
        val defaults = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
        assertEquals("Closest you can load: 82.5 kg or 85 kg", closestLine(platesPerSide(84.0, 20.0, defaults)))
        assertEquals("Closest you can load: 70 kg or 80 kg", closestLine(platesPerSide(72.5, 20.0, listOf(20.0, 10.0, 5.0))))
    }
}
