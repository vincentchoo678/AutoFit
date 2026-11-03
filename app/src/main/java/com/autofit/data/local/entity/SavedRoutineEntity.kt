package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One generated routine. Stored as a JSON blob (routineJson) on purpose: the routine is only
 * ever read and written as a whole, so a single row avoids a 3-table join for no benefit.
 * Old rows stay with isActive = 0 as history; exactly one row is active.
 */
@Entity(tableName = "saved_routines")
data class SavedRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineName: String,
    val routineJson: String,
    val isActive: Boolean,
    val createdAtMillis: Long
)
