package com.autofit.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Data-layer routine origin, stored as TEXT. Mapped with exhaustive whens in data/mapper/RoutineMappers.kt. */
enum class RoutineSourceDb { AI, CUSTOM, UNKNOWN }

/**
 * One saved routine, stored as a JSON blob (routineJson) on purpose: the routine is only ever read and
 * written as a whole, so a single row avoids a 3-table join for no benefit. Many rows are kept; exactly one
 * is active (or none). [source] is UNKNOWN for rows saved before v7, because the old code used the same
 * call for generated and hand-built routines and the origin was never recorded.
 */
@Entity(tableName = "saved_routines")
data class SavedRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineName: String,
    val routineJson: String,
    val isActive: Boolean,
    val createdAtMillis: Long,
    @ColumnInfo(defaultValue = "'UNKNOWN'") val source: RoutineSourceDb = RoutineSourceDb.UNKNOWN,
    /** The folder this routine is filed in (schema v13); null = no folder. NO foreign key, see [RoutineFolderEntity]. */
    val folderId: Long? = null
)
