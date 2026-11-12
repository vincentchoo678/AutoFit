package com.autofit.domain.importing

/** One earlier import run, for "Remove imported data". */
data class ImportBatchInfo(val batchId: String, val workoutCount: Int, val firstStartMillis: Long, val lastStartMillis: Long)

/**
 * Where imported workouts are stored. LOCAL ONLY: nothing here is ever read for an AI payload (the AI path stays
 * WorkoutRepository.getRecentCompletedWorkouts(limit = 2)).
 */
interface ImportRepository {
    /** Start times (epoch seconds) of every existing workout, imported or not: the duplicate check. */
    suspend fun existingStartSeconds(): Set<Long>

    /** Inserts one batch of workouts with their sets in ONE transaction (all or nothing). */
    suspend fun insertBatch(batchId: String, workouts: List<InsertWorkout>)

    suspend fun batches(): List<ImportBatchInfo>

    /** Deletes every workout of the batch (sets cascade). Returns how many workouts were removed. */
    suspend fun removeBatch(batchId: String): Int

    /** Custom exercises the import created for a batch, so they can be cleaned up when unused. */
    suspend fun recordCreatedExercises(batchId: String, exerciseIds: List<Long>)

    suspend fun createdExercises(batchId: String): List<Long>

    suspend fun forgetCreatedExercises(batchId: String)
}

const val IMPORT_SOURCE_STRONG = "STRONG_CSV"
