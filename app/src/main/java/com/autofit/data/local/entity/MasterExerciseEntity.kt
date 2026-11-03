package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The local source of truth for "exercises that exist" in AutoFit.
 * Every exercise name coming back from the Cloud AI (routine generation
 * OR swap suggestions) MUST be validated against this table before it is
 * allowed to reach the UI/DB — see
 * [com.autofit.data.local.dao.MasterExerciseDao.existsByName].
 */
@Entity(
    tableName = "master_exercises",
    indices = [Index(value = ["name"], unique = true)]
)
data class MasterExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val primaryMuscleGroup: String,
    val equipmentType: String,
    val isCompound: Boolean
)

/**
 * Seed data inserted once via [com.autofit.data.local.AppDatabase]'s
 * RoomDatabase.Callback on first creation. Names here are the canonical
 * strings the Cloud AI's swap/generation responses will be checked against
 * — keep this list and the AI system prompt's allowed-exercise vocabulary
 * in sync when you build the Cloud AI layer.
 */
object MasterExerciseSeedData {
    val seedExercises: List<MasterExerciseEntity> = listOf(
        // Chest
        MasterExerciseEntity(name = "Barbell Bench Press", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true),
        MasterExerciseEntity(name = "Dumbbell Bench Press", primaryMuscleGroup = "Chest", equipmentType = "Dumbbell", isCompound = true),
        MasterExerciseEntity(name = "Incline Dumbbell Press", primaryMuscleGroup = "Chest", equipmentType = "Dumbbell", isCompound = true),
        MasterExerciseEntity(name = "Push-Up", primaryMuscleGroup = "Chest", equipmentType = "Bodyweight", isCompound = true),
        MasterExerciseEntity(name = "Cable Fly", primaryMuscleGroup = "Chest", equipmentType = "Cable", isCompound = false),

        // Back
        MasterExerciseEntity(name = "Barbell Row", primaryMuscleGroup = "Back", equipmentType = "Barbell", isCompound = true),
        MasterExerciseEntity(name = "Lat Pulldown", primaryMuscleGroup = "Back", equipmentType = "Cable", isCompound = true),
        MasterExerciseEntity(name = "Pull-Up", primaryMuscleGroup = "Back", equipmentType = "Bodyweight", isCompound = true),
        MasterExerciseEntity(name = "Seated Cable Row", primaryMuscleGroup = "Back", equipmentType = "Cable", isCompound = true),
        MasterExerciseEntity(name = "Deadlift", primaryMuscleGroup = "Back", equipmentType = "Barbell", isCompound = true),

        // Legs
        MasterExerciseEntity(name = "Barbell Squat", primaryMuscleGroup = "Legs", equipmentType = "Barbell", isCompound = true),
        MasterExerciseEntity(name = "Leg Press", primaryMuscleGroup = "Legs", equipmentType = "Machine", isCompound = true),
        MasterExerciseEntity(name = "Romanian Deadlift", primaryMuscleGroup = "Legs", equipmentType = "Barbell", isCompound = true),
        MasterExerciseEntity(name = "Walking Lunge", primaryMuscleGroup = "Legs", equipmentType = "Dumbbell", isCompound = true),
        MasterExerciseEntity(name = "Leg Extension", primaryMuscleGroup = "Legs", equipmentType = "Machine", isCompound = false),
        MasterExerciseEntity(name = "Leg Curl", primaryMuscleGroup = "Legs", equipmentType = "Machine", isCompound = false),

        // Shoulders
        MasterExerciseEntity(name = "Overhead Press", primaryMuscleGroup = "Shoulders", equipmentType = "Barbell", isCompound = true),
        MasterExerciseEntity(name = "Dumbbell Shoulder Press", primaryMuscleGroup = "Shoulders", equipmentType = "Dumbbell", isCompound = true),
        MasterExerciseEntity(name = "Lateral Raise", primaryMuscleGroup = "Shoulders", equipmentType = "Dumbbell", isCompound = false),
        MasterExerciseEntity(name = "Face Pull", primaryMuscleGroup = "Shoulders", equipmentType = "Cable", isCompound = false),

        // Arms
        MasterExerciseEntity(name = "Barbell Curl", primaryMuscleGroup = "Arms", equipmentType = "Barbell", isCompound = false),
        MasterExerciseEntity(name = "Dumbbell Curl", primaryMuscleGroup = "Arms", equipmentType = "Dumbbell", isCompound = false),
        MasterExerciseEntity(name = "Triceps Pushdown", primaryMuscleGroup = "Arms", equipmentType = "Cable", isCompound = false),
        MasterExerciseEntity(name = "Close-Grip Bench Press", primaryMuscleGroup = "Arms", equipmentType = "Barbell", isCompound = true),

        // Core
        MasterExerciseEntity(name = "Plank", primaryMuscleGroup = "Core", equipmentType = "Bodyweight", isCompound = false),
        MasterExerciseEntity(name = "Hanging Leg Raise", primaryMuscleGroup = "Core", equipmentType = "Bodyweight", isCompound = false),
        MasterExerciseEntity(name = "Cable Crunch", primaryMuscleGroup = "Core", equipmentType = "Cable", isCompound = false)
    )
}
