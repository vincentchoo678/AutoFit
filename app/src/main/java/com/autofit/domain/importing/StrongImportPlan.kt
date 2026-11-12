package com.autofit.domain.importing

import com.autofit.domain.common.AutoFitConstants
import java.time.ZoneId

// Mapping a parsed Strong file to workouts and sets (pure, no database). Two steps:
//  1. buildImportPlan: group rows into workouts, convert units, skip warm-ups / drop sets, derive RIR. Needs no library.
//  2. resolveImport: once every exercise name has a decision, produce exactly what to insert (all-or-nothing per
//     workout, duplicates dropped, sets renumbered 1..n).

enum class WeightUnit { KG, LB }

data class ImportOptions(
    val unit: WeightUnit = WeightUnit.KG,
    /** True: the file's workout names. False: every workout is called "Imported workout". */
    val useFileNames: Boolean = true,
    /** Drop sets (D) are skipped by default: they would distort "last performance". */
    val includeDrops: Boolean = false
)

/** One set that will be imported (strength) or a cardio / timed row (see [cardioShaped]). */
data class PlanSet(
    /** [canonicalKey] of the Strong name: what decisions are keyed by. */
    val key: String,
    val displayName: String,
    val weightKg: Float,
    val reps: Int,
    /** Null when the file has no RPE: unknown effort is not evidence. */
    val rir: Float?,
    val seconds: Int,
    val distanceMeters: Int,
    /** Seconds > 0 or Distance > 0 with weight 0 and reps 0. Only a cardio exercise turns this into a log. */
    val cardioShaped: Boolean
)

data class PlanWorkout(val startMillis: Long, val endMillis: Long, val name: String, val sets: List<PlanSet>)

data class SkipCounts(val warmups: Int = 0, val drops: Int = 0, val invalid: Int = 0)

/** A Strong exercise name with how many sets use it (what the review screen lists). */
data class ExerciseNameUse(val key: String, val displayName: String, val setCount: Int, val allCardioShaped: Boolean)

data class ImportPlan(
    val workouts: List<PlanWorkout>,
    val skipped: SkipCounts,
    val exerciseUses: List<ExerciseNameUse>
) {
    val firstStartMillis: Long? get() = workouts.minOfOrNull { it.startMillis }
    val lastStartMillis: Long? get() = workouts.maxOfOrNull { it.startMillis }
}

const val IMPORTED_WORKOUT_NAME = "Imported workout"

fun buildImportPlan(rows: List<StrongRow>, invalidRows: Int, options: ImportOptions, zone: ZoneId): ImportPlan {
    var warmups = 0
    var drops = 0
    var invalid = invalidRows

    val workouts = rows.groupBy { it.start } // LinkedHashMap: file order
        .map { (start, group) ->
            val sets = mutableListOf<PlanSet>()
            for (row in group) {
                when {
                    row.kind == SetKind.WARMUP -> warmups++ // AutoFit never stores warm-ups
                    row.kind == SetKind.DROP && !options.includeDrops -> drops++
                    else -> toPlanSet(row, options)?.let { sets += it } ?: invalid++
                }
            }
            val startMillis = start.atZone(zone).toInstant().toEpochMilli()
            val duration = group.firstNotNullOfOrNull { it.durationSec }
            val seconds = if (duration == null || duration < AutoFitConstants.IMPORT_MIN_WORKOUT_SECONDS) AutoFitConstants.IMPORT_MIN_WORKOUT_SECONDS else duration
            val name = group.first().workoutName
            PlanWorkout(
                startMillis = startMillis,
                endMillis = startMillis + seconds * 1000L,
                name = if (options.useFileNames && name.isNotBlank()) name else IMPORTED_WORKOUT_NAME,
                sets = sets
            )
        }
        .filter { it.sets.isNotEmpty() }

    val uses = workouts.flatMap { it.sets }.groupBy { it.key }.map { (key, sets) ->
        ExerciseNameUse(key, sets.first().displayName, sets.size, sets.all { it.cardioShaped })
    }.sortedByDescending { it.setCount }

    return ImportPlan(workouts, SkipCounts(warmups, drops, invalid), uses)
}

/** Null for a row that is neither a usable strength set nor a cardio / timed row (counted as invalid). */
private fun toPlanSet(row: StrongRow, options: ImportOptions): PlanSet? {
    val name = row.exerciseName.trim().replace(Regex("\\s+"), " ")
    val cardioShaped = (row.seconds > 0 || row.distance > 0) && row.weight == 0.0 && row.reps == 0.0
    val reps = Math.round(row.reps).toInt()
    if (!cardioShaped && reps < 1) return null

    val weightKg = when (options.unit) {
        WeightUnit.KG -> row.weight
        WeightUnit.LB -> row.weight * AutoFitConstants.IMPORT_LB_TO_KG
    }
    val meters = when (options.unit) {
        WeightUnit.KG -> row.distance * 1000.0
        WeightUnit.LB -> row.distance * AutoFitConstants.IMPORT_MILE_TO_METERS // a lb user's file is in miles
    }
    val rir: Float? = when {
        row.rpe != null -> (10.0 - row.rpe).coerceIn(0.0, AutoFitConstants.IMPORT_MAX_RIR).toFloat()
        row.kind == SetKind.FAILURE -> 0f
        else -> null
    }
    return PlanSet(
        key = canonicalKey(name),
        displayName = name,
        weightKg = (Math.round(weightKg * 100) / 100.0).toFloat(),
        reps = reps,
        rir = if (cardioShaped) null else rir,
        seconds = Math.round(row.seconds).toInt(),
        distanceMeters = Math.round(meters).toInt(),
        cardioShaped = cardioShaped
    )
}

// ---------------------------------------------------------------------------------------------- resolve

/** What to do with one Strong exercise name. */
sealed interface Resolution {
    data class Target(val exerciseId: Long, val isCardio: Boolean) : Resolution
    data object Skip : Resolution
}

data class InsertSet(val exerciseId: Long, val setNumber: Int, val weightKg: Float, val reps: Int, val rir: Float?)

data class InsertCardio(val exerciseId: Long, val durationSec: Int, val distanceMeters: Int?)

data class InsertWorkout(
    val startMillis: Long,
    val endMillis: Long,
    val name: String,
    val sets: List<InsertSet>,
    val cardio: List<InsertCardio>
)

data class ImportCounts(
    val workouts: Int,
    val sets: Int,
    val cardioLogs: Int,
    val duplicates: Int,
    /** Rows of names the user chose to skip. */
    val skippedByChoice: Int,
    /** Time-only rows of a strength exercise (for example a timed plank): AutoFit stores strength sets by reps. */
    val timedSkipped: Int,
    /** Workouts that ended up with nothing to insert. */
    val emptyWorkouts: Int
)

data class ImportInsertion(val workouts: List<InsertWorkout>, val counts: ImportCounts)

/**
 * A workout whose start second already exists is skipped (so importing a file twice adds nothing). A name with no
 * [Resolution] is treated as skipped. Within an exercise the strength sets are renumbered 1..n in file order; cardio
 * rows of one exercise in one workout are summed into ONE log.
 */
fun resolveImport(plan: ImportPlan, resolutions: Map<String, Resolution>, existingStartSeconds: Set<Long>): ImportInsertion {
    var duplicates = 0
    var skippedByChoice = 0
    var timedSkipped = 0
    var empty = 0
    val inserts = mutableListOf<InsertWorkout>()

    for (workout in plan.workouts) {
        if (workout.startMillis / 1000 in existingStartSeconds) { duplicates++; continue }

        val strength = mutableListOf<InsertSet>()
        val cardio = mutableListOf<InsertCardio>()
        for ((key, sets) in workout.sets.groupBy { it.key }) {
            when (val target = resolutions[key]) {
                null, Resolution.Skip -> skippedByChoice += sets.size
                is Resolution.Target -> if (target.isCardio) {
                    val timed = sets.filter { it.cardioShaped }
                    if (timed.isNotEmpty()) {
                        val meters = timed.sumOf { it.distanceMeters }
                        cardio += InsertCardio(target.exerciseId, timed.sumOf { it.seconds }, meters.takeIf { it > 0 })
                    }
                } else {
                    timedSkipped += sets.count { it.cardioShaped }
                    sets.filterNot { it.cardioShaped }.forEachIndexed { i, s ->
                        strength += InsertSet(target.exerciseId, i + 1, s.weightKg, s.reps, s.rir)
                    }
                }
            }
        }
        if (strength.isEmpty() && cardio.isEmpty()) { empty++; continue }
        inserts += InsertWorkout(workout.startMillis, workout.endMillis, workout.name, strength, cardio)
    }
    return ImportInsertion(
        inserts,
        ImportCounts(inserts.size, inserts.sumOf { it.sets.size }, inserts.sumOf { it.cardio.size }, duplicates, skippedByChoice, timedSkipped, empty)
    )
}
