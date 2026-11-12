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
    @ColumnInfo(defaultValue = "''") val requiredEquipment: String = "",
    /**
     * True for exercises the USER created (free text). They are never sent to the AI and the seed sync never
     * touches them. The SQL default must stay 0 to match MIGRATION_7_8's ADD COLUMN.
     */
    @ColumnInfo(defaultValue = "0") val isCustom: Boolean = false,
    /** STRENGTH or CARDIO as text. The SQL default must stay 'STRENGTH' to match MIGRATION_8_9's ADD COLUMN. */
    @ColumnInfo(defaultValue = "'STRENGTH'") val trackingType: TrackingTypeDb = TrackingTypeDb.STRENGTH
)

/** Data-layer twin of the domain TrackingType (mapped with an exhaustive `when`, never valueOf). */
enum class TrackingTypeDb { STRENGTH, CARDIO }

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

    private fun cardio(name: String, required: String) =
        MasterExerciseEntity(
            name = name,
            primaryMuscleGroup = "Cardio",
            equipmentType = "Cardio",
            isCompound = false,
            requiredEquipment = required,
            trackingType = TrackingTypeDb.CARDIO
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
        ex("Cable Pull-Through", "Legs", "Cable", "CABLE_STATION", true),

        // ---- Added in v8: Bodyweight: back, chest, shoulders, arms (thin spots first) ----
        ex("Inverted Row (Table)", "Back", "Bodyweight", BW, true),
        ex("Doorframe Row", "Back", "Bodyweight", BW, true),
        ex("Towel Row", "Back", "Bodyweight", BW, true),
        ex("Prone Y Raise", "Back", "Bodyweight", BW, false),
        ex("Reverse Snow Angel", "Back", "Bodyweight", BW, false),
        ex("Wide Push-Up", "Chest", "Bodyweight", BW, true),
        ex("Incline Push-Up", "Chest", "Bodyweight", BW, true),
        ex("Archer Push-Up", "Chest", "Bodyweight", BW, true),
        ex("Push-Up Plus", "Chest", "Bodyweight", BW, false),
        ex("Wall Handstand Push-Up", "Shoulders", "Bodyweight", BW, true),
        ex("Shoulder Tap", "Shoulders", "Bodyweight", BW, false),
        ex("Plank Up-Down", "Shoulders", "Bodyweight", BW, true),
        ex("Bear Crawl", "Shoulders", "Bodyweight", BW, true),
        ex("Pseudo Planche Push-Up", "Arms", "Bodyweight", BW, true),
        ex("Bodyweight Triceps Extension", "Arms", "Bodyweight", BW, false),
        ex("Isometric Towel Curl", "Arms", "Bodyweight", BW, false),

        // ---- Added in v8: Bodyweight: core, legs and glutes at home ----
        ex("Hollow Hold", "Core", "Bodyweight", BW, false),
        ex("V-Up", "Core", "Bodyweight", BW, false),
        ex("Reverse Crunch", "Core", "Bodyweight", BW, false),
        ex("Bird Dog", "Core", "Bodyweight", BW, false),
        ex("Russian Twist", "Core", "Bodyweight", BW, false),
        ex("Flutter Kick", "Core", "Bodyweight", BW, false),
        ex("Jump Squat", "Legs", "Bodyweight", BW, true),
        ex("Wall Sit", "Legs", "Bodyweight", BW, false),
        ex("Cossack Squat", "Legs", "Bodyweight", BW, true),
        ex("Single-Leg Romanian Deadlift", "Legs", "Bodyweight", BW, true),
        ex("Hamstring Walkout", "Legs", "Bodyweight", BW, false),
        ex("Donkey Kick", "Legs", "Bodyweight", BW, false),
        ex("Lateral Lunge", "Legs", "Bodyweight", BW, true),
        ex("Curtsy Lunge", "Legs", "Bodyweight", BW, true),
        ex("Frog Pump", "Legs", "Bodyweight", BW, false),
        ex("Single-Leg Calf Raise", "Legs", "Bodyweight", BW, false),

        // ---- Added in v8: More resistance bands ----
        ex("Band Pulldown", "Back", "Band", "RESISTANCE_BANDS", true),
        ex("Band Deadlift", "Back", "Band", "RESISTANCE_BANDS", true),
        ex("Band Face Pull", "Shoulders", "Band", "RESISTANCE_BANDS", false),
        ex("Band Lateral Raise", "Shoulders", "Band", "RESISTANCE_BANDS", false),
        ex("Band Overhead Press", "Shoulders", "Band", "RESISTANCE_BANDS", true),
        ex("Band Squat", "Legs", "Band", "RESISTANCE_BANDS", true),
        ex("Band Good Morning", "Legs", "Band", "RESISTANCE_BANDS", true),
        ex("Band Glute Kickback", "Legs", "Band", "RESISTANCE_BANDS", false),
        ex("Band Fly", "Chest", "Band", "RESISTANCE_BANDS", false),
        ex("Band Overhead Triceps Extension", "Arms", "Band", "RESISTANCE_BANDS", false),
        ex("Band Woodchop", "Core", "Band", "RESISTANCE_BANDS", false),
        ex("Band Pallof Press", "Core", "Band", "RESISTANCE_BANDS", false),

        // ---- Added in v8: More dumbbells ----
        ex("Dumbbell Pullover", "Back", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Renegade Row", "Back", "Dumbbell", "DUMBBELLS", true),
        ex("Chest-Supported Dumbbell Row", "Back", "Dumbbell", "DUMBBELLS,BENCH", true),
        ex("Dumbbell Deadlift", "Back", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Front Raise", "Shoulders", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Upright Row", "Shoulders", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Push Press", "Shoulders", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Sumo Squat", "Legs", "Dumbbell", "DUMBBELLS", true),
        ex("Dumbbell Glute Bridge", "Legs", "Dumbbell", "DUMBBELLS", true),
        ex("Concentration Curl", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Zottman Curl", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Triceps Kickback", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Wrist Curl", "Arms", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Russian Twist", "Core", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Side Bend", "Core", "Dumbbell", "DUMBBELLS", false),
        ex("Dumbbell Squeeze Press", "Chest", "Dumbbell", "DUMBBELLS", true),
        ex("Decline Dumbbell Press", "Chest", "Dumbbell", "DUMBBELLS,BENCH", true),

        // ---- Added in v8: Gym: cable, machine and barbell variety ----
        ex("Cable Crossover", "Chest", "Cable", "CABLE_STATION", false),
        ex("Low-to-High Cable Fly", "Chest", "Cable", "CABLE_STATION", false),
        ex("Smith Machine Bench Press", "Chest", "Machine", "MACHINES", true),
        ex("Incline Machine Press", "Chest", "Machine", "MACHINES", true),
        ex("Single-Arm Cable Row", "Back", "Cable", "CABLE_STATION", true),
        ex("Close-Grip Lat Pulldown", "Back", "Cable", "CABLE_STATION", true),
        ex("T-Bar Row", "Back", "Barbell", "BARBELL", true),
        ex("Pendlay Row", "Back", "Barbell", "BARBELL", true),
        ex("Assisted Pull-Up Machine", "Back", "Machine", "MACHINES", true),
        ex("Rack Pull", "Back", "Barbell", "BARBELL", true),
        ex("Sumo Deadlift", "Back", "Barbell", "BARBELL", true),
        ex("Good Morning", "Legs", "Barbell", "BARBELL", true),
        ex("Reverse Pec Deck", "Shoulders", "Machine", "MACHINES", false),
        ex("Barbell Upright Row", "Shoulders", "Barbell", "BARBELL", true),
        ex("Push Press", "Shoulders", "Barbell", "BARBELL", true),
        ex("Cable Rear Delt Fly", "Shoulders", "Cable", "CABLE_STATION", false),
        ex("Barbell Shrug", "Shoulders", "Barbell", "BARBELL", false),
        ex("Preacher Curl", "Arms", "Barbell", "BARBELL,BENCH", false),
        ex("Machine Preacher Curl", "Arms", "Machine", "MACHINES", false),
        ex("Cable Hammer Curl", "Arms", "Cable", "CABLE_STATION", false),
        ex("Machine Triceps Dip", "Arms", "Machine", "MACHINES", true),
        ex("Cable Triceps Kickback", "Arms", "Cable", "CABLE_STATION", false),
        ex("Reverse Barbell Curl", "Arms", "Barbell", "BARBELL", false),
        ex("Leg Press Calf Raise", "Legs", "Machine", "MACHINES", false),
        ex("Smith Machine Squat", "Legs", "Machine", "MACHINES", true),
        ex("Barbell Lunge", "Legs", "Barbell", "BARBELL", true),
        ex("Barbell Glute Bridge", "Legs", "Barbell", "BARBELL", true),
        ex("Hip Abduction Machine", "Legs", "Machine", "MACHINES", false),
        ex("Hip Adduction Machine", "Legs", "Machine", "MACHINES", false),
        ex("Glute Kickback Machine", "Legs", "Machine", "MACHINES", false),
        ex("Cable Woodchop", "Core", "Cable", "CABLE_STATION", false),
        ex("Cable Pallof Press", "Core", "Cable", "CABLE_STATION", false),
        ex("Decline Sit-Up", "Core", "Bodyweight", "BENCH", false),
        ex("Machine Crunch", "Core", "Machine", "MACHINES", false),

        // ---- Added in v8: More kettlebell ----
        ex("Kettlebell Windmill", "Core", "Kettlebell", "KETTLEBELL", false),
        ex("Kettlebell Turkish Get-Up", "Core", "Kettlebell", "KETTLEBELL", true),
        ex("Kettlebell Row", "Back", "Kettlebell", "KETTLEBELL", true),
        ex("Kettlebell Halo", "Shoulders", "Kettlebell", "KETTLEBELL", false),
        ex("Kettlebell Clean", "Legs", "Kettlebell", "KETTLEBELL", true),

        // ---- Added in v9: Cardio (muscle group "Cardio", logged as time + effort) ----
        cardio("Walking", BW),
        cardio("Brisk Walk", BW),
        cardio("Outdoor Run", BW),
        cardio("Jogging", BW),
        cardio("Hiking", BW),
        cardio("Cycling (Outdoor)", BW),
        cardio("Bodyweight Intervals (HIIT)", BW),
        cardio("Jumping Jacks", BW),
        cardio("Shadow Boxing", BW),
        cardio("Stair Climbing (Stairs)", BW),
        cardio("Treadmill Walk", "TREADMILL"),
        cardio("Incline Treadmill Walk", "TREADMILL"),
        cardio("Treadmill Run", "TREADMILL"),
        cardio("Treadmill Intervals", "TREADMILL"),
        cardio("Elliptical", "ELLIPTICAL"),
        cardio("Stationary Bike", "STATIONARY_BIKE"),
        cardio("Spin Bike Intervals", "STATIONARY_BIKE"),
        cardio("Recumbent Bike", "STATIONARY_BIKE"),
        cardio("Rowing Machine", "ROWER"),
        cardio("Stair Climber (Machine)", "STAIR_CLIMBER"),
        cardio("Jump Rope", "JUMP_ROPE"),
        cardio("Swimming", "POOL")
    )
}
