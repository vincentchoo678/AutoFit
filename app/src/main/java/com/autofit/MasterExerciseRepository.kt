package com.autofit.domain.repository

import com.autofit.domain.model.MasterExercise

interface MasterExerciseRepository {
    suspend fun getAll(): List<MasterExercise>
    suspend fun getById(id: Long): MasterExercise?

    /** Case-insensitive existence check — the core hallucination guardrail primitive. */
    suspend fun existsByName(name: String): Boolean

    /** Case-insensitive lookup, resolving a raw AI-suggested name to a validated domain exercise. */
    suspend fun findByName(name: String): MasterExercise?

    suspend fun getByMuscleGroup(muscleGroup: String): List<MasterExercise>
}
