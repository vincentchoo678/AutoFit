package com.autofit.presentation.routine

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutineHomePresentationTest {

    private fun profile(goal: TrainingGoal, level: ExperienceLevel, place: TrainingLocation) =
        UserProfile(level, goal, 4, place, emptySet())

    @Test fun subtitle_gym() {
        assertEquals(
            "Hypertrophy, consistent, full gym access",
            profileSubtitle(profile(TrainingGoal.HYPERTROPHY, ExperienceLevel.CONSISTENT, TrainingLocation.GYM))
        )
    }

    @Test fun subtitle_home() {
        assertEquals(
            "Strength, some experience, home equipment",
            profileSubtitle(profile(TrainingGoal.STRENGTH, ExperienceLevel.SOME, TrainingLocation.HOME))
        )
        assertEquals(
            "General fitness, some experience, home equipment",
            profileSubtitle(profile(TrainingGoal.GENERAL_FITNESS, ExperienceLevel.SOME, TrainingLocation.HOME))
        )
    }

    @Test fun footer_countsExercisesAndSets() {
        val day = RoutineDay(
            "Push A",
            listOf(RoutineExercise("A", 4, 6, 10, 2f), RoutineExercise("B", 3, 8, 12, 2f), RoutineExercise("C", 3, 10, 15, 1f))
        )
        assertEquals("3 exercises, 10 sets, all verified", previewFooter(day))
    }

    @Test fun footer_singular() {
        val day = RoutineDay("Solo", listOf(RoutineExercise("A", 1, 6, 10, 2f)))
        assertEquals("1 exercise, 1 set, all verified", previewFooter(day))
    }

    @Test fun detailLine_andSetsReps() {
        assertEquals("Chest, Barbell", exerciseDetailLine("Chest", "Barbell"))
        assertEquals("Chest", exerciseDetailLine("Chest", null))
        assertEquals("", exerciseDetailLine(null, null))
        assertEquals("4 × 6-10", setsRepsText(4, 6, 10))
    }
}
