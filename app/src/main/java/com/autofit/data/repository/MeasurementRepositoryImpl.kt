package com.autofit.data.repository

import com.autofit.data.local.dao.BodyMeasurementDao
import com.autofit.data.local.entity.BodyMeasurementEntity
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDomain
import com.autofit.domain.measurements.Measurement
import com.autofit.domain.measurements.MeasurementRepository
import com.autofit.domain.measurements.MeasurementType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** Local only. Measurements are never sent to the AI. */
class MeasurementRepositoryImpl(private val dao: BodyMeasurementDao) : MeasurementRepository {

    override fun observe(type: MeasurementType): Flow<List<Measurement>> =
        dao.observe(type.toDb()).map { rows -> rows.map { it.toDomain() } }

    override fun observeLatestAll(): Flow<Map<MeasurementType, Measurement>> =
        dao.observeAll().map { rows ->
            // Rows arrive newest first, so the first per type is the latest.
            rows.map { it.toDomain() }.groupBy { it.type }.mapValues { (_, v) -> v.first() }
        }

    override suspend fun add(type: MeasurementType, value: Double, at: Instant) {
        dao.insert(BodyMeasurementEntity(type = type.toDb(), value = value, measuredAt = at.toEpochMilli()))
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)
}
