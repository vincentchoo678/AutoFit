package com.autofit.data.repository

import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.mapper.toDomain
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import kotlinx.coroutines.flow.first

class MasterExerciseRepositoryImpl(
    private val masterExerciseDao: MasterExerciseDao
) : MasterExerciseRepository {

    override suspend fun getAll(): List<MasterExercise> {
        return masterExerciseDao.observeAll().first().map { it.toDomain() }
    }

    override suspend fun getById(id: Long): MasterExercise? {
        return masterExerciseDao.getById(id)?.toDomain()
    }

    override suspend fun existsByName(name: String): Boolean {
        return masterExerciseDao.existsByName(name)
    }

    override suspend fun findByName(name: String): MasterExercise? {
        return masterExerciseDao.findByNameExact(name)?.toDomain()
    }

    override suspend fun getByMuscleGroup(muscleGroup: String): List<MasterExercise> {
        return masterExerciseDao.getByMuscleGroup(muscleGroup).map { it.toDomain() }
    }
}
