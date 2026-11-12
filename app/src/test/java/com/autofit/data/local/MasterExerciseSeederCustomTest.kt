package com.autofit.data.local

import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.MasterExerciseSeedData
import com.autofit.data.local.entity.TrackingTypeDb
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory DAO that mirrors the SQL rules the seeder relies on (unique name, IGNORE on insert, isCustom guard). */
private class FakeMasterDao : MasterExerciseDao {
    val rows = mutableListOf<MasterExerciseEntity>()
    private var nextId = 1L

    override suspend fun insertAll(exercises: List<MasterExerciseEntity>) {
        exercises.forEach { e ->
            if (rows.none { it.name.equals(e.name, true) }) rows += e.copy(id = nextId++)
        }
    }
    override fun observeAll(): Flow<List<MasterExerciseEntity>> = flowOf(rows.toList())
    override suspend fun getById(id: Long) = rows.firstOrNull { it.id == id }
    override suspend fun getByMuscleGroup(muscleGroup: String) = rows.filter { it.primaryMuscleGroup == muscleGroup }
    override suspend fun existsByName(name: String) = rows.any { it.name.equals(name, true) }
    override suspend fun findByNameExact(name: String) = rows.firstOrNull { it.name.equals(name, true) }
    override suspend fun count() = rows.size
    override suspend fun updateByName(name: String, muscle: String, type: String, required: String, compound: Boolean, trackingType: TrackingTypeDb) {
        rows.replaceAll {
            if (it.name.equals(name, true) && !it.isCustom) {
                it.copy(primaryMuscleGroup = muscle, equipmentType = type, requiredEquipment = required, isCompound = compound, trackingType = trackingType)
            } else it
        }
    }
    override suspend fun customNames() = rows.filter { it.isCustom }.map { it.name }
    override suspend fun insertOne(entity: MasterExerciseEntity): Long {
        rows += entity.copy(id = nextId++)
        return nextId - 1
    }
    override suspend fun updateCustom(id: Long, muscle: String, type: String, required: String, compound: Boolean) = Unit
    override suspend fun deleteCustom(id: Long) {
        rows.removeAll { it.id == id && it.isCustom }
    }
}

class MasterExerciseSeederCustomTest {

    private val ring = MasterExerciseEntity(
        name = "Ring Row", primaryMuscleGroup = "Back", equipmentType = "Bodyweight", isCompound = true, isCustom = true
    )

    @Test fun syncLeavesACustomRowUntouched_andDoesNotDeleteIt() = runBlocking {
        val dao = FakeMasterDao()
        dao.insertOne(ring)
        MasterExerciseSeeder.sync(dao) {}
        MasterExerciseSeeder.sync(dao) {} // runs on every app start: idempotent
        val kept = dao.rows.single { it.isCustom }
        assertEquals(ring.copy(id = kept.id), kept)
        assertEquals(MasterExerciseSeedData.seedExercises.size + 1, dao.rows.size)
    }

    @Test fun aSeedNameThatCollidesWithACustomOne_isSkipped_andWarned() = runBlocking {
        val dao = FakeMasterDao()
        // A user created "Plank" as their own exercise (e.g. before a later app version seeds it).
        val customPlank = ring.copy(name = "Plank", primaryMuscleGroup = "Arms", equipmentType = "Dumbbell", requiredEquipment = "DUMBBELLS")
        dao.insertOne(customPlank)
        val warnings = mutableListOf<String>()

        MasterExerciseSeeder.sync(dao) { warnings += it }

        val plank = dao.rows.single { it.name == "Plank" }
        assertTrue(plank.isCustom)
        assertEquals("Arms", plank.primaryMuscleGroup) // not overwritten by the seed's Core definition
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("Plank"))
        assertEquals(1, dao.rows.count { it.name.equals("Plank", true) }) // no duplicate row either
    }
}
