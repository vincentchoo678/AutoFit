package com.autofit.data.local.entity

import androidx.room.ColumnInfo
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
    val isCompound: Boolean,
    /**
     * Comma-separated Equipment tokens (see data/mapper/EquipmentMappers.kt); empty = bodyweight.
     * The SQL default must stay '' to match MIGRATION_3_4's ADD COLUMN.
     */
    @ColumnInfo(defaultValue = "''") val requiredEquipment: String = ""
)

/**
 * The canonical exercise library, synced into Room by
 * [com.autofit.data.local.MasterExerciseSeeder] (insert new names, update existing rows by name).
 * Names here are the strings Cloud AI responses are validated against. The first 27 names
 * shipped in version 1 and must never change: workout history references their row IDs.
 */
object MasterExerciseSeedData {

    private fun ex(name: String, muscle: String, type: String, required: String, compound: Boolean) =
        MasterExerciseEntity(
            name = name,
            primaryMuscleGroup = muscle,
            equipmentType = type,
            isCompound = compound,
            requiredEquipment = required
        )

    private const val BW = "" // bodyweight: no equipment required

    val seedExercises: List<MasterExerciseEntity> = listOf(
        // ---- Original 27 (names fixed) ----
        ex("Barbell Bench Press", "Chest", "Barbell", "BARBELL,BENCH", true),
        ex("Dumbbell Bench Press", "Chest", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Incline Dumbbell Press", "Chest", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Push-Up", "Chest", "Bodyweight", BW, true),
        ex("Cable Fly", "Chest", "Cable", "CABLE_STATION", false),
        ex("Barbell Row", "Back", "Barbell", "BARBELL", true),
        ex("Lat Pulldown", "Back", "Cable", "CABLE_STATION", true),
        ex("Pull-Up", "Back", "Bodyweight", "PULL_UP_BAR", true),
        ex("Seated Cable Row", "Back", "Cable", "CABLE_STATION", true),
        ex("Deadlift", "Back", "Barbell", "BARBELL", true),
        ex("Barbell Squat", "Legs", "Barbell", "BARBELL", true),
        ex("Leg Press", "Legs", "Machine", "MACHINES", true),
        ex("Romanian Deadlift", "Legs", "Barbell", "BARBELL", true),
        ex("Walking Lunge", "Legs", "Dumbbell", "DUMBBELLS", true),
        ex("Leg Extension", "Legs", "Machine", "MACHINES", false),
        ex("Leg Curl", "Legs", "Machine", "MACHINES", false),
        ex("Overhead Press", "Shoulders", "Barbell", "BARBELL", true),
        ex("Dumbbell Shoulder Press", "Shoulders", "Dumbbell", "DUMBBELLS", true),
        ex("Lateral Raise", "Shoulders", "Dumbbell", "DUMBBELLS", false),
        ex("Face Pull", "Shoulders", "Cable", "CABLE_STATION", false),
        ex("Barbell Curl", "Arms", "Barbell", "BARBELL", false),
        ex("Dumbbell Curl", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Triceps Pushdown", "Arms", "Cable", "CABLE_STATION", false),
        ex("Close-Grip Bench Press", "Arms", "Barbell", "BARBELL,BENCH", true),
        ex("Plank", "Core", "Bodyweight", BW, false),
        ex("Hanging Leg Raise", "Core", "Bodyweight", "PULL_UP_BAR", false),
        ex("Cable Crunch", "Core", "Cable", "CABLE_STATION", false),

        // ---- Bodyweight ----
        ex("Bodyweight Squat", "Legs", "Bodyweight", BW, true),
        ex("Reverse Lunge", "Legs", "Bodyweight", BW, true),
        ex("Bulgarian Split Squat", "Legs", "Bodyweight", BW, true),
        ex("Glute Bridge", "Legs", "Bodyweight", BW, true),
        ex("Single-Leg Glute Bridge", "Legs", "Bodyweight", BW, false),
        ex("Standing Calf Raise", "Legs", "Bodyweight", BW, false),
        ex("Pike Push-Up", "Shoulders", "Bodyweight", BW, true),
        ex("Diamond Push-Up", "Arms", "Bodyweight", BW, true),
        ex("Decline Push-Up", "Chest", "Bodyweight", BW, true),
        ex("Superman", "Back", "Bodyweight", BW, false),
        ex("Dead Bug", "Core", "Bodyweight", BW, false),
        ex("Bicycle Crunch", "Core", "Bodyweight", BW, false),
        ex("Mountain Climber", "Core", "Bodyweight", BW, false),
        ex("Side Plank", "Core", "Bodyweight", BW, false),
        ex("Lying Leg Raise", "Core", "Bodyweight", BW, false),
        ex("Bench Dip", "Arms", "Bodyweight", "BENCH", true),

        // ---- Dumbbells ----
        ex("Dumbbell Row", "Back", "Dumbbell", "DUMBBELLS", true),
        ex("Goblet Squat", "Legs", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Romanian Deadlift", "Legs", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Floor Press", "Chest", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Fly", "Chest", "Dumbbell", "DUMBBELLS,BENCH", false),
        ex("Hammer Curl", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Overhead Triceps Extension", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Rear Delt Fly", "Shoulders", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Shrug", "Shoulders", "Dumbbell", "DUMBBELLS", false),
        ex("Arnold Press", "Shoulders", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Calf Raise", "Legs", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Bulgarian Split Squat", "Legs", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Dumbbell Step-Up", "Legs", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Dumbbell Hip Thrust", "Legs", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Incline Dumbbell Curl", "Arms", "Dumbbell", "DUMBBELLS,BENCH", false),
        ex("Dumbbell Skull Crusher", "Arms", "Dumbbell", "DUMBBELLS,BENCH", false),

        // ---- Pull-up bar ----
        ex("Chin-Up", "Back", "Bodyweight", "PULL_UP_BAR", true),
        ex("Hanging Knee Raise", "Core", "Bodyweight", "PULL_UP_BAR", false),

        // ---- Barbell ----
        ex("Incline Barbell Bench Press", "Chest", "Barbell", "BARBELL,BENCH", true),
        ex("Front Squat", "Legs", "Barbell", "BARBELL", true),
        ex("Barbell Hip Thrust", "Legs", "Barbell", "BARBELL,BENCH", true),
        ex("Lying Barbell Triceps Extension", "Arms", "Barbell", "BARBELL,BENCH", false),

        // ---- Resistance bands ----
        ex("Band Pull-Apart", "Shoulders", "Band", "RESISTANCE_BANDS", false),
        ex("Band Row", "Back", "Band", "RESISTANCE_BANDS", true),
        ex("Band Chest Press", "Chest", "Band", "RESISTANCE_BANDS", true),
        ex("Band Biceps Curl", "Arms", "Band", "RESISTANCE_BANDS", false),
        ex("Band Triceps Pushdown", "Arms", "Band", "RESISTANCE_BANDS", false),

        // ---- Kettlebell ----
        ex("Kettlebell Swing", "Legs", "Kettlebell", "KETTLEBELL", true),
        ex("Kettlebell Goblet Squat", "Legs", "Kettlebell", "KETTLEBELL", true),
        ex("Kettlebell Overhead Press", "Shoulders", "Kettlebell", "KETTLEBELL", true),

        // ---- Machines ----
        ex("Machine Chest Press", "Chest", "Machine", "MACHINES", true),
        ex("Pec Deck", "Chest", "Machine", "MACHINES", false),
        ex("Machine Shoulder Press", "Shoulders", "Machine", "MACHINES", true),
        ex("Machine Row", "Back", "Machine", "MACHINES", true),
        ex("Hack Squat", "Legs", "Machine", "MACHINES", true),
        ex("Seated Calf Raise", "Legs", "Machine", "MACHINES", false),

        // ---- Cable ----
        ex("Cable Lateral Raise", "Shoulders", "Cable", "CABLE_STATION", false),
        ex("Cable Curl", "Arms", "Cable", "CABLE_STATION", false),
        ex("Overhead Cable Triceps Extension", "Arms", "Cable", "CABLE_STATION", false),
        ex("Straight-Arm Pulldown", "Back", "Cable", "CABLE_STATION", false),
        ex("Cable Pull-Through", "Legs", "Cable", "CABLE_STATION", true)
    )
}
