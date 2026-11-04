package com.autofit.domain.repository

import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import kotlinx.coroutines.flow.Flow

interface RoutineRepository {
    /** All routines, the active one first, then newest first. */
    fun observeRoutines(): Flow<List<SavedRoutine>>

    /** The active routine (null if none), re-emitting when it changes. */
    fun observeActiveRoutine(): Flow<SavedRoutine?>

    suspend fun getRoutine(id: Long): SavedRoutine?

    /** Persists an already-validated routine as a NEW, inactive row and returns its id. Never overwrites. */
    suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long

    /** Replaces the days/name of an existing routine (editor save). */
    suspend fun update(id: Long, routine: GeneratedRoutine)

    /** One transaction: [id] becomes the only active routine. */
    suspend fun setActive(id: Long)

    suspend fun rename(id: Long, name: String)

    /**
     * Deletes the routine row only. Workout history is never touched (workout_logs.routineId has no foreign key).
     * Deleting the active routine leaves NO routine active.
     */
    suspend fun delete(id: Long)

    /** "<name> (copy)", source CUSTOM, not active, same days. Null if [id] does not exist. */
    suspend fun duplicate(id: Long): Long? {
        val original = getRoutine(id) ?: return null
        return saveNew(original.routine.copy(routineName = "${original.routine.routineName} (copy)"), RoutineSource.CUSTOM)
    }
}
