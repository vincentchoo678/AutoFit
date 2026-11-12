package com.autofit.domain.routine

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardioRoutineTest {

    private val bench = RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f)
    private fun bike(minutes: Int = 20) =
        RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, minutes, CardioEffort.EASY)
    private val walk = RoutineExercise("Walking", 1, 0, 0, 0f, TrackingType.CARDIO, 30, CardioEffort.EASY)

    private fun routine(vararg exercises: RoutineExercise) =
        GeneratedRoutine("My routine", listOf(RoutineDay("Day 1", exercises.toList())))

    private fun issues(vararg exercises: RoutineExercise) = validateRoutine(routine(*exercises))

    @Test fun strengthPlusOneCardio_isValid() {
        assertTrue(issues(bench, bike()).isEmpty())
    }

    @Test fun cardioMinutes_mustBeFiveToSixty() {
        assertTrue(issues(bench, bike(5)).isEmpty())
        assertTrue(issues(bench, bike(60)).isEmpty())
        assertTrue(issues(bench, bike(3)).any { it is RoutineIssue.CardioMinutesOutOfRange })
        assertTrue(issues(bench, bike(65)).any { it is RoutineIssue.CardioMinutesOutOfRange })
    }

    @Test fun twoCardioItemsInADay_areRejected() {
        assertTrue(issues(bench, bike(), walk).any { it is RoutineIssue.TooManyCardioItems })
    }

    @Test fun aDayWithOnlyCardio_isRejected() {
        assertTrue(issues(bike()).any { it is RoutineIssue.NoStrengthWork })
    }

    @Test fun anEmptyDay_isStillEmptyDay_notNoStrengthWork() {
        val found = issues()
        assertTrue(found.any { it is RoutineIssue.EmptyDay })
        assertTrue(found.none { it is RoutineIssue.NoStrengthWork })
    }

    @Test fun cardioItemsAreNotHeldToSetsRepsAndRirRules() {
        // sets = 1, reps 0..0, RIR 0 would break the strength rules (reps 1..50): cardio skips them.
        assertTrue(issues(bench, bike()).none { it is RoutineIssue.RepsOutOfRange })
    }

    @Test fun strengthRulesStillApplyToStrengthItems() {
        val bad = bench.copy(sets = 0)
        assertTrue(issues(bad, bike()).any { it is RoutineIssue.SetsOutOfRange })
    }

    @Test fun messagesExistForTheNewIssues() {
        listOf(
            RoutineIssue.CardioMinutesOutOfRange(0, "Walking", 3),
            RoutineIssue.TooManyCardioItems(0, "Day 1"),
            RoutineIssue.NoStrengthWork(0, "Day 1")
        ).forEach { assertTrue(it.message().isNotBlank()) }
    }

    @Test fun defaultCardioItem_is20MinutesEasy() {
        val master = MasterExercise(1, "Stationary Bike", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)
        val item = defaultRoutineExercise(master)
        assertEquals(TrackingType.CARDIO, item.kind)
        assertEquals(20, item.minutes)
        assertEquals(CardioEffort.EASY, item.effort)
    }

    @Test fun addExercises_allowsOnlyOneCardioPerDay() {
        val added = routine(bench).addExercises(0, listOf(bike(), walk))
        assertEquals(listOf("Barbell Bench Press", "Stationary Bike"), added.days[0].exercises.map { it.exerciseName })
        // Already has one: another is skipped.
        val again = added.addExercises(0, listOf(walk))
        assertEquals(2, again.days[0].exercises.size)
    }

    @Test fun undoingARemoval_cannotBringBackASecondCardioItem() {
        val r = routine(bench, bike())
        assertEquals(r, r.insertExerciseAt(0, 0, walk))
    }
}
