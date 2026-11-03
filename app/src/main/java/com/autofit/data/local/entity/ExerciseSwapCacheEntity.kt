package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * How a swap mapping entered the cache. SEED lets you optionally ship a
 * few known-good equivalences (e.g. Barbell Bench Press -> Dumbbell Bench
 * Press) without ever hitting the Cloud AI, further reducing token spend.
 */
enum class SwapSource {
    CLOUD_AI,
    MANUAL,
    SEED
}

/**
 * Caches "OriginalExercise -> SubstituteExercise" mappings once fetched
 * from the Cloud AI, per spec section 3 (Dynamic Exercise Substitution).
 *
 * Repository contract this table enforces:
 *   1. On a swap request, query [com.autofit.data.local.dao.ExerciseSwapCacheDao.getCachedSwaps]
 *      FIRST.
 *   2. Only call the Cloud AI on a cache miss.
 *   3. On a successful Cloud AI response, insert here before returning it
 *      to the UI.
 *
 * Both exercises reference [MasterExerciseEntity] — a swap can never point
 * at an unvalidated/hallucinated exercise name, because by the time a row
 * lands here it has already passed the master-list guardrail.
 *
 * The unique index on (originalExerciseId, substituteExerciseId) means the
 * same pair is never duplicated; repeated cloud suggestions for a pair
 * should instead increment [timesUsed] via
 * [com.autofit.data.local.dao.ExerciseSwapCacheDao.incrementTimesUsed].
 */
@Entity(
    tableName = "exercise_swap_cache",
    foreignKeys = [
        ForeignKey(
            entity = MasterExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["originalExerciseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MasterExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["substituteExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["originalExerciseId", "substituteExerciseId"], unique = true),
        Index("originalExerciseId")
    ]
)
data class ExerciseSwapCacheEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalExerciseId: Long,
    val substituteExerciseId: Long,
    val source: SwapSource,
    /** How many times this cached mapping has satisfied a swap request. Drives ranking. */
    val timesUsed: Int = 1,
    val cachedAtMillis: Long
)
