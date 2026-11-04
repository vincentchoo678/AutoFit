package com.autofit.data.repository

import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.ExercisePerformanceDao
import com.autofit.data.mapper.toDbString
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toEntity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class MasterExerciseRepositoryImpl(
    private val masterExerciseDao: MasterExerciseDao,
    private val exercisePerformanceDao: ExercisePerformanceDao
) : MasterExerciseRepository {

    override fun observeAll(): Flow<List<MasterExercise>> =
        masterExerciseDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun insertCustom(exercise: MasterExercise): Long =
        masterExerciseDao.insertOne(exercise.copy(id = 0, isCustom = true).toEntity())

    override suspend fun updateCustom(
        id: Long,
        muscleGroup: String,
        equipmentType: String,
        required: Set<Equipment>,
        isCompound: Boolean
    ) = masterExerciseDao.updateCustom(id, muscleGroup, equipmentType, required.toDbString(), isCompound)

    override suspend fun deleteCustom(id: Long) = masterExerciseDao.deleteCustom(id)

    override suspend fun countLoggedSets(exerciseId: Long): Int = exercisePerformanceDao.countSetsForExercise(exerciseId)

    override suspend fun countLoggedWorkouts(exerciseId: Long): Int = exercisePerformanceDao.countWorkoutsForExercise(exerciseId)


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
