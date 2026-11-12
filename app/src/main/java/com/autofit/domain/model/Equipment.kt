package com.autofit.domain.model

/** Things an exercise can require. An exercise with an empty requirement set is bodyweight-only. */
enum class Equipment(val label: String) {
    DUMBBELLS("Dumbbells"),
    BARBELL("Barbell & plates"),
    BENCH("Bench"),
    PULL_UP_BAR("Pull-up bar"),
    RESISTANCE_BANDS("Resistance bands"),
    KETTLEBELL("Kettlebell"),
    CABLE_STATION("Cable station"),
    MACHINES("Machines"),
    // Cardio equipment (appended: stored tokens are sorted by ordinal, keep old order stable).
    TREADMILL("Treadmill"),
    STATIONARY_BIKE("Stationary bike"),
    ROWER("Rowing machine"),
    ELLIPTICAL("Elliptical"),
    STAIR_CLIMBER("Stair climber"),
    JUMP_ROPE("Jump rope"),
    POOL("Swimming pool access");

    companion object {
        /** What a user can tick when training at home. Cable stations and machines are gym-only. */
        val HOME_OPTIONS: List<Equipment> = listOf(
            DUMBBELLS, BARBELL, BENCH, PULL_UP_BAR, RESISTANCE_BANDS, KETTLEBELL
        )

        /** Cardio machines a home user can tick. POOL is separate (it applies to gym users too). */
        val CARDIO_OPTIONS: List<Equipment> = listOf(
            TREADMILL, STATIONARY_BIKE, ROWER, ELLIPTICAL, STAIR_CLIMBER, JUMP_ROPE
        )

        /** All cardio-only tokens, including the pool. Not sent to the AI (it never plans cardio). */
        val CARDIO_ALL: Set<Equipment> = CARDIO_OPTIONS.toSet() + POOL

        /** Everything a gym has. POOL is NOT assumed: it is a separate tick for gym and home users. */
        val GYM_ALL: Set<Equipment> = entries.toSet() - POOL
    }
}

enum class TrainingLocation { GYM, HOME }
