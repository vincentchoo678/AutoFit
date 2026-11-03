package com.autofit.data.mapper

import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile

// Exhaustive `when` (not enum.name) so renaming a domain enum can't silently change stored text.
fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    experienceLevel = when (experienceLevel) {
        ExperienceLevel.BEGINNER -> "BEGINNER"
        ExperienceLevel.INTERMEDIATE -> "INTERMEDIATE"
    },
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
    }
)

// Unknown stored text falls back to safe defaults so a bad row can never crash the app.
fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    experienceLevel = when (experienceLevel) {
        "INTERMEDIATE" -> ExperienceLevel.INTERMEDIATE
        else -> ExperienceLevel.BEGINNER
    },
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
    homeEquipment = parseEquipmentSet(homeEquipment)
)
