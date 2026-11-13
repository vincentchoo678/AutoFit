package com.autofit.domain.evaluation

import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile

/**
 * The FIXED evaluation profiles (docs/ai-evaluation-spec.md, section 2). Age 30 and PREFER_NOT_TO_SAY unless stated.
 * Fixed so runs are comparable across prompt versions; none of the owner's data is used.
 */
// Declared first: top-level properties initialise in file order.
private val GYM = Place(TrainingLocation.GYM, emptySet())

val EVAL_PROFILES: List<EvalProfile> = listOf(
    eval("P01", ExperienceLevel.NEW, TrainingGoal.GENERAL_FITNESS, 3, home(Equipment.DUMBBELLS, Equipment.BENCH), DailyActivity.SEDENTARY),
    eval("P02", ExperienceLevel.NEW, TrainingGoal.HYPERTROPHY, 2, home(), DailyActivity.ON_FEET), // bodyweight only
    eval("P03", ExperienceLevel.SOME, TrainingGoal.GENERAL_FITNESS, 3, GYM, DailyActivity.PHYSICAL),
    eval("P04", ExperienceLevel.SOME, TrainingGoal.HYPERTROPHY, 4, home(Equipment.DUMBBELLS, Equipment.BENCH, Equipment.PULL_UP_BAR), DailyActivity.SEDENTARY),
    eval("P05", ExperienceLevel.RETURNING, TrainingGoal.STRENGTH, 3, GYM, DailyActivity.SEDENTARY),
    eval("P06", ExperienceLevel.RETURNING, TrainingGoal.HYPERTROPHY, 5, GYM, DailyActivity.ON_FEET),
    eval("P07", ExperienceLevel.CONSISTENT, TrainingGoal.HYPERTROPHY, 4, GYM, DailyActivity.SEDENTARY),
    eval("P08", ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, home(Equipment.BARBELL, Equipment.BENCH, Equipment.PULL_UP_BAR), DailyActivity.SEDENTARY),
    eval("P09", ExperienceLevel.CONSISTENT, TrainingGoal.HYPERTROPHY, 6, GYM, DailyActivity.SEDENTARY),
    eval("P10", ExperienceLevel.CONSISTENT, TrainingGoal.GENERAL_FITNESS, 5, GYM, DailyActivity.PHYSICAL),
    eval("P11", ExperienceLevel.NEW, TrainingGoal.GENERAL_FITNESS, 5, GYM, DailyActivity.SEDENTARY, age = 65),
    eval("P12", ExperienceLevel.SOME, TrainingGoal.STRENGTH, 2, home(Equipment.KETTLEBELL, Equipment.RESISTANCE_BANDS), DailyActivity.ON_FEET)
)

private data class Place(val location: TrainingLocation, val equipment: Set<Equipment>)

private fun home(vararg equipment: Equipment) = Place(TrainingLocation.HOME, equipment.toSet())

private fun eval(
    id: String,
    level: ExperienceLevel,
    goal: TrainingGoal,
    days: Int,
    place: Place,
    activity: DailyActivity,
    age: Int = 30
) = EvalProfile(
    id,
    UserProfile(
        experienceLevel = level,
        primaryGoal = goal,
        daysPerWeek = days,
        trainingLocation = place.location,
        homeEquipment = place.equipment,
        age = age,
        gender = Gender.PREFER_NOT_TO_SAY,
        dailyActivity = activity
    )
)
