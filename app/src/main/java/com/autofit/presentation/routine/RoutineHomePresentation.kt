package com.autofit.presentation.routine

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile

// Pure wording helpers (no Android) so they can be unit-tested.

/** "Hypertrophy, intermediate, full gym access" / "Strength, beginner, home equipment". */
fun profileSubtitle(profile: UserProfile): String {
    val goal = when (profile.primaryGoal) {
        TrainingGoal.HYPERTROPHY -> "Hypertrophy"
        TrainingGoal.STRENGTH -> "Strength"
        TrainingGoal.GENERAL_FITNESS -> "General fitness"
    }
    val level = profile.experienceLevel.label.lowercase() // "some experience", "consistent", ...

    val place = when (profile.trainingLocation) {
        TrainingLocation.GYM -> "full gym access"
        TrainingLocation.HOME -> "home equipment"
    }
    return "$goal, $level, $place"
}

/** "<Muscle group>, <equipment>"; just the name's known half if the library entry is missing. */
fun exerciseDetailLine(muscleGroup: String?, equipment: String?): String {
    // Cardio seeds have muscle group "Cardio" AND equipment "Cardio": say it once.
    val equip = equipment?.takeUnless { muscleGroup != null && it.equals(muscleGroup, ignoreCase = true) }
    return listOfNotNull(muscleGroup, equip).joinToString(", ")
}

/** "5 exercises, 16 sets, all verified". True for AI and custom routines: both are library-only by construction. */
fun previewFooter(day: RoutineDay): String {
    val exercises = day.exercises.size
    val sets = day.exercises.filterNot { it.isCardio }.sumOf { it.sets } // cardio has no sets
    return "$exercises ${if (exercises == 1) "exercise" else "exercises"}, " +
        "$sets ${if (sets == 1) "set" else "sets"}, all verified"
}

/** "4 × 6-10" (the multiplication sign is U+00D7). */
fun setsRepsText(sets: Int, repLow: Int, repHigh: Int): String = "$sets × $repLow-$repHigh"
