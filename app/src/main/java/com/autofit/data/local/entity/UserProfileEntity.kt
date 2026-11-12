package com.autofit.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Single-row table: the primary key is always 1 so saving replaces the row. */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val experienceLevel: String,
    val primaryGoal: String,
    val daysPerWeek: Int,
    /**
     * Comma-separated Equipment tokens the user owns at home. The SQL column keeps its old name
     * because SQLite on API 26 cannot rename columns.
     */
    @ColumnInfo(name = "equipmentAccess") val homeEquipment: String,
    /** "GYM" or "HOME". The SQL default must stay 'GYM' to match MIGRATION_3_4's ADD COLUMN. */
    @ColumnInfo(defaultValue = "'GYM'") val trainingLocation: String,
    /** Pool access tick. The SQL default must stay 0 to match MIGRATION_8_9's ADD COLUMN. */
    @ColumnInfo(defaultValue = "0") val hasPool: Boolean = false,
    /** profile-v2 columns: nullable, no SQL default (existing users have none), matching MIGRATION_10_11. */
    val dailyActivity: String? = null,
    val age: Int? = null,
    val gender: String? = null
) {
    companion object { const val SINGLE_ROW_ID = 1 }
}
