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
    MACHINES("Machines");

    companion object {
        /** What a user can tick when training at home. Cable stations and machines are gym-only. */
        val HOME_OPTIONS: List<Equipment> = listOf(
            DUMBBELLS, BARBELL, BENCH, PULL_UP_BAR, RESISTANCE_BANDS, KETTLEBELL
        )
    }
}

enum class TrainingLocation { GYM, HOME }
