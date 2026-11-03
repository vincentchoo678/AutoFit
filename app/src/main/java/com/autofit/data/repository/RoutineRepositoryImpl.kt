package com.autofit.data.repository

import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.local.dao.SavedRoutineDao
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toDto
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.repository.RoutineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class RoutineRepositoryImpl(
    private val savedRoutineDao: SavedRoutineDao,
    private val json: Json = Json { ignoreUnknownKeys = true }
) : RoutineRepository {

    override fun observeActiveRoutine(): Flow<GeneratedRoutine?> =
        savedRoutineDao.observeActive().map { entity -> entity?.let { decode(it.routineJson) } }

    override suspend fun saveAsActive(routine: GeneratedRoutine) {
        val raw = json.encodeToString(AiRoutineResponseDto.serializer(), routine.toDto())
        savedRoutineDao.replaceActive(
            SavedRoutineEntity(
                routineName = routine.routineName,
                routineJson = raw,
                isActive = true,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    // A row that no longer decodes (e.g. the DTO changed in a later version) is treated as
    // "no routine" so the user can simply regenerate, instead of crashing on launch.
    private fun decode(raw: String): GeneratedRoutine? = try {
        json.decodeFromString(AiRoutineResponseDto.serializer(), raw).toDomain()
    } catch (e: IllegalArgumentException) { // SerializationException extends this
        null
    }
}
