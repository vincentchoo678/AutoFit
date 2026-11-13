package com.autofit.data.repository

import com.autofit.data.mapper.SavedRoutineJson
import com.autofit.data.mapper.toSavedJson
import com.autofit.data.local.dao.RoutineFolderDao
import com.autofit.data.local.dao.SavedRoutineDao
import com.autofit.domain.routine.RoutineFolder
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toSavedRoutine
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class RoutineRepositoryImpl(
    private val savedRoutineDao: SavedRoutineDao,
    private val routineFolderDao: RoutineFolderDao,
    private val json: Json = Json { ignoreUnknownKeys = true }
) : RoutineRepository {

    // A row that no longer decodes (e.g. the DTO changed in a later version) is skipped, so the user can simply
    // regenerate instead of crashing on launch.
    override fun observeRoutines(): Flow<List<SavedRoutine>> =
        savedRoutineDao.observeAll().map { rows -> rows.mapNotNull { it.toSavedRoutine(json) } }

    override fun observeActiveRoutine(): Flow<SavedRoutine?> =
        savedRoutineDao.observeActive().map { it?.toSavedRoutine(json) }

    override suspend fun getRoutine(id: Long): SavedRoutine? = savedRoutineDao.getById(id)?.toSavedRoutine(json)

    override suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long =
        savedRoutineDao.insert(
            SavedRoutineEntity(
                routineName = routine.routineName,
                routineJson = encode(routine),
                isActive = false,
                createdAtMillis = System.currentTimeMillis(),
                source = source.toDb()
            )
        )

    override suspend fun update(id: Long, routine: GeneratedRoutine) =
        savedRoutineDao.updateContent(id, routine.routineName, encode(routine))

    override suspend fun setActive(id: Long) = savedRoutineDao.setActive(id)

    override suspend fun rename(id: Long, name: String) {
        // The name lives in the column AND inside the JSON, so both are updated together.
        val current = savedRoutineDao.getById(id)?.toSavedRoutine(json) ?: return
        update(id, current.routine.copy(routineName = name))
    }

    override suspend fun delete(id: Long) = savedRoutineDao.deleteById(id)

    // ---- folders ----

    override fun observeFolders(): Flow<List<RoutineFolder>> =
        routineFolderDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun createFolder(name: String): Long = routineFolderDao.insertAtEnd(name, System.currentTimeMillis())

    override suspend fun renameFolder(id: Long, name: String) = routineFolderDao.rename(id, name)

    // One DAO transaction: unfile the routines, then delete the folder. Routines are never deleted here.
    override suspend fun deleteFolder(id: Long) = routineFolderDao.deleteFolder(id)

    override suspend fun setFolderCollapsed(id: Long, collapsed: Boolean) = routineFolderDao.setCollapsed(id, collapsed)

    override suspend fun moveRoutine(routineId: Long, folderId: Long?) = savedRoutineDao.setFolder(routineId, folderId)

    private fun encode(routine: GeneratedRoutine): String =
        json.encodeToString(SavedRoutineJson.serializer(), routine.toSavedJson())
}
