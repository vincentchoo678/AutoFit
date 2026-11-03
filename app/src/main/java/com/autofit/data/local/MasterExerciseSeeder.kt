package com.autofit.data.local

import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.entity.MasterExerciseSeedData

/**
 * Brings master_exercises in line with [MasterExerciseSeedData]. Idempotent and ID-preserving:
 * rows are never deleted or replaced, because workout history references their ids.
 * Runs on first DB creation AND on every app start, so upgraded installs pick up new exercises
 * and the requiredEquipment tags for the original rows.
 */
object MasterExerciseSeeder {

    suspend fun sync(dao: MasterExerciseDao) {
        val seed = MasterExerciseSeedData.seedExercises
        // 1) IGNORE on the unique name index: only names not yet in the table are added.
        dao.insertAll(seed)
        // 2) Existing rows get their current metadata, updated in place by name.
        seed.forEach { row ->
            dao.updateByName(
                name = row.name,
                muscle = row.primaryMuscleGroup,
                type = row.equipmentType,
                required = row.requiredEquipment,
                compound = row.isCompound
            )
        }
    }
}
