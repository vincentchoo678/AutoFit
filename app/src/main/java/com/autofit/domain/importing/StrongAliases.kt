package com.autofit.domain.importing

/**
 * Explicit aliases for Strong names that the two automatic rules (exact, and "<Movement> (<Equipment>)" ->
 * "<Equipment> <Movement>") miss. Keys are canonical keys (see [canonicalKey]); values are AutoFit library names.
 * Only add a row when it is truly the same exercise. A unit test checks every target exists in the library.
 */
object StrongAliases {
    val table: Map<String, String> = mapOf(
        // Arms
        "bicep curl (dumbbell)" to "Dumbbell Curl",
        "bicep curl (barbell)" to "Barbell Curl",
        "bicep curl (cable)" to "Cable Curl",
        "hammer curl (dumbbell)" to "Hammer Curl",
        "preacher curl (barbell)" to "Preacher Curl",
        "preacher curl (machine)" to "Machine Preacher Curl",
        "triceps pushdown (cable)" to "Triceps Pushdown",
        "skull crusher (barbell)" to "Lying Barbell Triceps Extension",
        "incline curl (dumbbell)" to "Incline Dumbbell Curl",
        "triceps pushdown (cable straight bar)" to "Triceps Pushdown",
        // Shoulders
        "lateral raise (dumbbell)" to "Lateral Raise",
        "overhead press (dumbbell)" to "Dumbbell Shoulder Press",
        "seated overhead press (dumbbell)" to "Dumbbell Shoulder Press",
        "strict military press (barbell)" to "Overhead Press",
        "arnold press (dumbbell)" to "Arnold Press",
        "rear delt fly (dumbbell)" to "Rear Delt Fly",
        "reverse fly (machine)" to "Reverse Pec Deck",
        "rear delt reverse fly (machine)" to "Reverse Pec Deck",
        "face pull (cable)" to "Face Pull",
        // Chest
        "chest fly (dumbbell)" to "Dumbbell Fly",
        "chest fly (cable)" to "Cable Fly",
        "chest fly (machine)" to "Pec Deck",
        "incline bench press (dumbbell)" to "Incline Dumbbell Press",
        "incline bench press (barbell)" to "Incline Barbell Bench Press",
        "decline bench press (dumbbell)" to "Decline Dumbbell Press",
        "incline chest press (machine)" to "Incline Machine Press",
        "chest press (machine)" to "Machine Chest Press",
        "bench press close grip (barbell)" to "Close-Grip Bench Press",
        "bench press (smith machine)" to "Smith Machine Bench Press",
        // Back
        "bent over row (barbell)" to "Barbell Row",
        "bent over row (dumbbell)" to "Dumbbell Row",
        "seated row (cable)" to "Seated Cable Row",
        "seated row (machine)" to "Machine Row",
        "iso lateral row (machine)" to "Machine Row",
        "lat pulldown (cable)" to "Lat Pulldown",
        "lat pulldown wide grip (cable)" to "Lat Pulldown",
        "close grip pull down" to "Close-Grip Lat Pulldown",
        "incline row (dumbbell)" to "Chest-Supported Dumbbell Row",
        "straight arm pulldown (cable)" to "Straight-Arm Pulldown",
        // Legs
        "goblet squat (dumbbell)" to "Goblet Squat",
        "seated leg curl (machine)" to "Leg Curl",
        "lying leg curl (machine)" to "Leg Curl",
        "hip abduction (machine)" to "Hip Abduction Machine",
        "hip adduction (machine)" to "Hip Adduction Machine",
        "squat (smith machine)" to "Smith Machine Squat",
        "calf press on seated leg press" to "Leg Press Calf Raise",
        "seated calf raise (plate loaded)" to "Seated Calf Raise",
        "flat leg raise" to "Lying Leg Raise",
        // Cardio (cardio spec 4b)
        "running (treadmill)" to "Treadmill Run",
        "walking" to "Walking",
        "running" to "Outdoor Run",
        "running (outdoor)" to "Outdoor Run",
        "cycling" to "Cycling (Outdoor)",
        "cycling (indoor)" to "Stationary Bike",
        "rowing (machine)" to "Rowing Machine",
        "elliptical trainer" to "Elliptical",
        "stair machine" to "Stair Climber (Machine)",
        "stairmaster" to "Stair Climber (Machine)"
    )
}
