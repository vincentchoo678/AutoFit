package com.autofit.data.mapper

import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile

// Exhaustive `when` (not enum.name) so renaming a domain enum can't silently change stored text.
fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    experienceLevel = experienceLevel.toDb(),
    primaryGoal = when (primaryGoal) {
        TrainingGoal.HYPERTROPHY -> "HYPERTROPHY"
        TrainingGoal.STRENGTH -> "STRENGTH"
        TrainingGoal.GENERAL_FITNESS -> "GENERAL_FITNESS"
    },
    daysPerWeek = daysPerWeek,
    homeEquipment = homeEquipment.toDbString(),
    trainingLocation = when (trainingLocation) {
        TrainingLocation.GYM -> "GYM"
        TrainingLocation.HOME -> "HOME"
    },
    hasPool = hasPool,
    dailyActivity = dailyActivity?.toDb(),
    age = age,
    gender = gender?.toDb()
)

// Unknown stored text falls back to safe defaults so a bad row can never crash the app.
fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    experienceLevel = experienceLevelFromDb(experienceLevel),
    primaryGoal = when (primaryGoal) {
        "STRENGTH" -> TrainingGoal.STRENGTH
        "GENERAL_FITNESS" -> TrainingGoal.GENERAL_FITNESS
        else -> TrainingGoal.HYPERTROPHY
    },
    daysPerWeek = daysPerWeek,
    trainingLocation = when (trainingLocation) {
        "HOME" -> TrainingLocation.HOME
        else -> TrainingLocation.GYM
    },
    homeEquipment = parseEquipmentSet(homeEquipment),
    hasPool = hasPool,
    age = age,
    gender = gender?.let { genderFromDb(it) },
    dailyActivity = dailyActivity?.let { dailyActivityFromDb(it) }
)

fun ExperienceLevel.toDb(): String = when (this) {
    ExperienceLevel.NEW -> "NEW"
    ExperienceLevel.SOME -> "SOME"
    ExperienceLevel.RETURNING -> "RETURNING"
    ExperienceLevel.CONSISTENT -> "CONSISTENT"
}

/** Also reads the two pre-profile-v2 values (the migration rewrites them, this is the belt to its braces). */
fun experienceLevelFromDb(text: String): ExperienceLevel = when (text) {
    "NEW" -> ExperienceLevel.NEW
    "RETURNING" -> ExperienceLevel.RETURNING
    "CONSISTENT", "INTERMEDIATE" -> ExperienceLevel.CONSISTENT
    else -> ExperienceLevel.SOME // "SOME", the old "BEGINNER" and anything unknown
}

fun Gender.toDb(): String = when (this) {
    Gender.MALE -> "MALE"
    Gender.FEMALE -> "FEMALE"
    Gender.PREFER_NOT_TO_SAY -> "PREFER_NOT_TO_SAY"
}

/** Unknown text is "not answered" (null would re-ask nothing: gender is optional), so it reads as prefer not to say. */
fun genderFromDb(text: String): Gender = when (text) {
    "MALE" -> Gender.MALE
    "FEMALE" -> Gender.FEMALE
    else -> Gender.PREFER_NOT_TO_SAY
}

fun DailyActivity.toDb(): String = when (this) {
    DailyActivity.SEDENTARY -> "SEDENTARY"
    DailyActivity.ON_FEET -> "ON_FEET"
    DailyActivity.PHYSICAL -> "PHYSICAL"
}

/** Unknown text reads as the safe default SEDENTARY, the same thing the prompt assumes when it is missing. */
fun dailyActivityFromDb(text: String): DailyActivity = when (text) {
    "ON_FEET" -> DailyActivity.ON_FEET
    "PHYSICAL" -> DailyActivity.PHYSICAL
    else -> DailyActivity.SEDENTARY
}
