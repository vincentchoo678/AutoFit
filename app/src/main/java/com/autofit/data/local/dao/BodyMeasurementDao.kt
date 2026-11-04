package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.autofit.data.local.entity.BodyMeasurementEntity
import com.autofit.data.local.entity.MeasurementTypeDb
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyMeasurementDao {

    @Insert
    suspend fun insert(entity: BodyMeasurementEntity): Long

    @Query("SELECT * FROM body_measurements WHERE type = :type ORDER BY measuredAt DESC")
    fun observe(type: MeasurementTypeDb): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurements ORDER BY measuredAt DESC")
    fun observeAll(): Flow<List<BodyMeasurementEntity>>

    @Query("DELETE FROM body_measurements WHERE id = :id")
    suspend fun deleteById(id: Long)
}
