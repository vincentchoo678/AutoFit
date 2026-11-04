package com.autofit.domain.repository

import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import kotlinx.coroutines.flow.Flow

interface MasterExerciseRepository {
    suspend fun getAll(): List<MasterExercise>
    suspend fun getById(id: Long): MasterExercise?

    /** Case-insensitive existence check — the core hallucination guardrail primitive. */
    suspend fun existsByName(name: String): Boolean

    /** Case-insensitive lookup, resolving a raw AI-suggested name to a validated domain exercise. */
    suspend fun findByName(name: String): MasterExercise?

    suspend fun getByMuscleGroup(muscleGroup: String): List<MasterExercise>

    /** The whole library (library AND custom), re-emitting when it changes. */
    fun observeAll(): Flow<List<MasterExercise>>

    /** Inserts a user-created exercise and returns its id. Fails if the name already exists. */
    suspend fun insertCustom(exercise: MasterExercise): Long

    suspend fun updateCustom(id: Long, muscleGroup: String, equipmentType: String, required: Set<Equipment>, isCompound: Boolean)

    suspend fun deleteCustom(id: Long)

    /** How many sets / distinct workouts have been logged for an exercise (decides whether a custom one can be deleted). */
    suspend fun countLoggedSets(exerciseId: Long): Int

    suspend fun countLoggedWorkouts(exerciseId: Long): Int
}
