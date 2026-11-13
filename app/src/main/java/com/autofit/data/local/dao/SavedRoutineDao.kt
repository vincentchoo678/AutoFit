package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.SavedRoutineEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SavedRoutineDao {

    @Query("SELECT * FROM saved_routines ORDER BY isActive DESC, createdAtMillis DESC, id DESC")
    abstract fun observeAll(): Flow<List<SavedRoutineEntity>>

    @Query("SELECT * FROM saved_routines WHERE isActive = 1 ORDER BY createdAtMillis DESC LIMIT 1")
    abstract fun observeActive(): Flow<SavedRoutineEntity?>

    @Query("SELECT * FROM saved_routines WHERE id = :id")
    abstract suspend fun getById(id: Long): SavedRoutineEntity?

    @Insert
    abstract suspend fun insert(routine: SavedRoutineEntity): Long

    @Query("UPDATE saved_routines SET routineName = :name, routineJson = :json WHERE id = :id")
    abstract suspend fun updateContent(id: Long, name: String, json: String)

    @Query("UPDATE saved_routines SET isActive = 0 WHERE isActive = 1")
    abstract suspend fun deactivateAll()

    @Query("UPDATE saved_routines SET isActive = 1 WHERE id = :id")
    abstract suspend fun activate(id: Long)

    /** Atomic: never leaves two active routines, even if the app dies mid-write. */
    @Transaction
    open suspend fun setActive(id: Long) {
        deactivateAll()
        activate(id)
    }

    /** Files the routine in a folder, or in none when [folderId] is null. */
    @Query("UPDATE saved_routines SET folderId = :folderId WHERE id = :id")
    abstract suspend fun setFolder(id: Long, folderId: Long?)

    @Query("DELETE FROM saved_routines WHERE id = :id")
    abstract suspend fun deleteById(id: Long)
}
