package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.TrackingTypeDb
import kotlinx.coroutines.flow.Flow

@Dao
interface MasterExerciseDao {

    /** IGNORE so re-running the seed callback (or shipping updated seed data) never crashes on duplicates. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(exercises: List<MasterExerciseEntity>)

    @Query("SELECT * FROM master_exercises ORDER BY name ASC")
    fun observeAll(): Flow<List<MasterExerciseEntity>>

    @Query("SELECT * FROM master_exercises WHERE id = :id")
    suspend fun getById(id: Long): MasterExerciseEntity?

    @Query("SELECT * FROM master_exercises WHERE primaryMuscleGroup = :muscleGroup")
    suspend fun getByMuscleGroup(muscleGroup: String): List<MasterExerciseEntity>

    /**
     * AI GUARDRAIL. Case-insensitive existence check for incoming Cloud AI
     * exercise names (routine generation or swap suggestions). The
     * repository layer must call this for every AI-suggested exercise
     * before accepting it — reject or re-prompt on false.
     */
    @Query("SELECT EXISTS(SELECT 1 FROM master_exercises WHERE name = :name COLLATE NOCASE)")
    suspend fun existsByName(name: String): Boolean

    /** Resolves an AI-returned name to its validated entity/id once [existsByName] has confirmed it's real. */
    @Query("SELECT * FROM master_exercises WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByNameExact(name: String): MasterExerciseEntity?

    @Query("SELECT COUNT(*) FROM master_exercises")
    suspend fun count(): Int

    /** Updates an existing row IN PLACE (by name) so its id, and the workout history using it, are preserved. */
    // isCustom = 0: the seed sync must never modify a user's own exercise.
    @Query(
        """UPDATE master_exercises
           SET primaryMuscleGroup = :muscle, equipmentType = :type, requiredEquipment = :required, isCompound = :compound,
               trackingType = :trackingType
           WHERE name = :name COLLATE NOCASE AND isCustom = 0"""
    )
    suspend fun updateByName(
        name: String, muscle: String, type: String, required: String, compound: Boolean,
        trackingType: TrackingTypeDb
    )

    /** Names of the user's own exercises (the seed sync skips a seed row that collides with one). */
    @Query("SELECT name FROM master_exercises WHERE isCustom = 1")
    suspend fun customNames(): List<String>

    /** ABORT on the unique name index: a clash is reported to the caller instead of silently ignored. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOne(entity: MasterExerciseEntity): Long

    // Name is NOT updatable: routines reference exercises by name. isCustom = 1: library rows are never edited here.
    @Query(
        """UPDATE master_exercises
           SET primaryMuscleGroup = :muscle, equipmentType = :type, requiredEquipment = :required, isCompound = :compound
           WHERE id = :id AND isCustom = 1"""
    )
    suspend fun updateCustom(id: Long, muscle: String, type: String, required: String, compound: Boolean)

    @Query("DELETE FROM master_exercises WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustom(id: Long)
}
