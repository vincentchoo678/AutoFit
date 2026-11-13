package com.autofit.domain.repository

import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.routine.RoutineFolder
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

    /** The folders in `position` order, re-emitting when one is added, renamed, collapsed or deleted. */
    fun observeFolders(): Flow<List<RoutineFolder>>

    /** Adds a folder at the end of the list and returns its id. The name is already validated. */
    suspend fun createFolder(name: String): Long

    suspend fun renameFolder(id: Long, name: String)

    /**
     * One transaction: the folder's routines go back to "no folder" first, then the folder row is deleted.
     * A routine is NEVER deleted with its folder.
     */
    suspend fun deleteFolder(id: Long)

    suspend fun setFolderCollapsed(id: Long, collapsed: Boolean)

    /** Files a routine in [folderId], or in no folder when it is null. */
    suspend fun moveRoutine(routineId: Long, folderId: Long?)

    /** "<name> (copy)", source CUSTOM, not active, same days, in the SAME folder. Null if [id] does not exist. */
    suspend fun duplicate(id: Long): Long? {
        val original = getRoutine(id) ?: return null
        val copyId = saveNew(original.routine.copy(routineName = "${original.routine.routineName} (copy)"), RoutineSource.CUSTOM)
        // A new routine from AI / Build my own / history has no folder; only a duplicate keeps the original's.
        if (original.folderId != null) moveRoutine(copyId, original.folderId)
        return copyId
    }
}
