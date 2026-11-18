package com.autofit.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * One row per training session. [completedAtMillis] is null while a
 * workout is in progress — only completed workouts are eligible for the
 * Cloud AI token-pruned payload (see [com.autofit.data.local.dao.WorkoutLogDao]).
 */
@Entity(tableName = "workout_logs", indices = [Index("importBatchId")])
data class WorkoutLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineDayName: String,
    val startedAtMillis: Long,
    val completedAtMillis: Long? = null,
    val notes: String? = null,
    /** The routine this workout came from. Null for quick workouts. Deliberately NO foreign key: deleting a routine never touches history. */
    val routineId: Long? = null,
    /** "STRONG_CSV" for an imported workout, null for one recorded in AutoFit. */
    val importSource: String? = null,
    /** One id per import run, so a whole run can be removed. Null for AutoFit workouts. */
    val importBatchId: String? = null
) {
    val isCompleted: Boolean get() = completedAtMillis != null
}

/**
 * One row PER SET (not per exercise) — matches the spec's "set-by-set RIR
 * evaluation" requirement. [exerciseId] references the validated
 * [MasterExerciseEntity], never a free-text name, so every logged
 * performance is guaranteed to point at a known exercise.
 *
 * `onDelete = RESTRICT` on the exercise FK is intentional: an exercise with
 * logged history should never be silently deletable from the master list.
 */
@Entity(
    tableName = "exercise_performances",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutLogEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutLogId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MasterExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("workoutLogId"),
        Index("exerciseId"),
        Index(value = ["exerciseId", "timestampMillis"])
    ]
)
data class ExercisePerformanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutLogId: Long,
    val exerciseId: Long,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    /** Null for a cardio row (no RIR). Strength rows always have a value. Nullable since schema v9. */
    val rirAchieved: Float?,
    val timestampMillis: Long,
    /** RIR the routine prescribed for this set. Null on rows logged before schema v5. */
    val targetRir: Float? = null,
    /** Cardio only (schema v9): ONE row per cardio log, setNumber 1, weight 0, reps 0. */
    val durationSec: Int? = null,
    val distanceMeters: Int? = null,
    /** EASY / MODERATE / HARD as text; null for strength rows and for imported cardio rows without effort. */
    val effort: String? = null,
    /** Where [rirAchieved] came from: LOGGED (typed), EFFORT_TAP (estimated), IMPORTED_RPE; null = unknown (schema v12). */
    val rirSource: String? = null,
    /** What the app prefilled for this set (schema v15). Null = nothing was prescribed. Edit mode never changes these. */
    val prescribedWeightKg: Float? = null,
    val prescribedReps: Int? = null
)

/**
 * Room relation POJO: a workout with all of its logged sets attached.
 * This is the exact shape [com.autofit.data.local.dao.WorkoutLogDao]
 * returns for the last-two-completed-workouts query that feeds the
 * Cloud AI payload builder — compress THIS, never the full table.
 */
data class WorkoutWithPerformances(
    @Embedded val workoutLog: WorkoutLogEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "workoutLogId"
    )
    val performances: List<ExercisePerformanceEntity>
)
