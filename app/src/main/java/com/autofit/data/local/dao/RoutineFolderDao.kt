package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.RoutineFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class RoutineFolderDao {

    @Query("SELECT * FROM routine_folders ORDER BY position ASC, id ASC")
    abstract fun observeAll(): Flow<List<RoutineFolderEntity>>

    @Insert
    protected abstract suspend fun insert(folder: RoutineFolderEntity): Long

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routine_folders")
    protected abstract suspend fun nextPosition(): Int

    /** A new folder goes to the end of the list. Atomic, so two quick taps cannot share a position. */
    @Transaction
    open suspend fun insertAtEnd(name: String, createdAtMillis: Long): Long =
        insert(RoutineFolderEntity(name = name, position = nextPosition(), createdAtMillis = createdAtMillis))

    @Query("UPDATE routine_folders SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("UPDATE routine_folders SET collapsed = :collapsed WHERE id = :id")
    abstract suspend fun setCollapsed(id: Long, collapsed: Boolean)

    @Query("UPDATE saved_routines SET folderId = NULL WHERE folderId = :folderId")
    protected abstract suspend fun unfileRoutines(folderId: Long)

    @Query("DELETE FROM routine_folders WHERE id = :id")
    protected abstract suspend fun deleteRow(id: Long)

    /** One transaction: the folder's routines go back to "no folder" FIRST, then only the folder row is deleted. */
    @Transaction
    open suspend fun deleteFolder(id: Long) {
        unfileRoutines(id)
        deleteRow(id)
    }
}
