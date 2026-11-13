package com.autofit.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A folder on the Routine tab (schema v13). [position] orders the folders; [collapsed] is stored here so it survives
 * restarts. `saved_routines.folderId` points at it with NO foreign key (like `workout_logs.routineId`): deleting a
 * folder first sets its routines' folderId to NULL in one transaction, so a routine is never deleted with a folder.
 */
@Entity(tableName = "routine_folders")
data class RoutineFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
    @ColumnInfo(defaultValue = "0") val collapsed: Boolean = false,
    val createdAtMillis: Long
)
