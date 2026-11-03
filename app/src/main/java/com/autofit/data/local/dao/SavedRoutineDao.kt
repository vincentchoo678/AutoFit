package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.SavedRoutineEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SavedRoutineDao {

    @Query("SELECT * FROM saved_routines WHERE isActive = 1 ORDER BY createdAtMillis DESC LIMIT 1")
    abstract fun observeActive(): Flow<SavedRoutineEntity?>

    @Query("UPDATE saved_routines SET isActive = 0 WHERE isActive = 1")
    abstract suspend fun deactivateAll()

    @Insert
    abstract suspend fun insert(routine: SavedRoutineEntity): Long

    /** Atomic: never leaves zero or two active routines, even if the app dies mid-write. */
    @Transaction
    open suspend fun replaceActive(routine: SavedRoutineEntity) {
        deactivateAll()
        insert(routine.copy(isActive = true))
    }
}
