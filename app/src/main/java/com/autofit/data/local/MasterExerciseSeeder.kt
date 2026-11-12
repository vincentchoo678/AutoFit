package com.autofit.data.local

import com.autofit.data.local.dao.MasterExerciseDao
import android.util.Log
import com.autofit.data.local.entity.MasterExerciseSeedData

/**
 * Brings master_exercises in line with [MasterExerciseSeedData]. Idempotent and ID-preserving:
 * rows are never deleted or replaced, because workout history references their ids.
 * Runs on first DB creation AND on every app start, so upgraded installs pick up new exercises
 * and the requiredEquipment tags for the original rows.
 */
object MasterExerciseSeeder {

    suspend fun sync(dao: MasterExerciseDao, warn: (String) -> Unit = { Log.w("MasterExerciseSeeder", it) }) {
        // A user's own exercise is never modified or deleted. Edge case: a FUTURE seed exercise with the same name
        // as a custom one is skipped (the custom row keeps the name) and logged, rather than overwriting it.
        val customNames = dao.customNames().map { it.lowercase() }.toSet()
        val seed = MasterExerciseSeedData.seedExercises.filter { row ->
            val clash = row.name.lowercase() in customNames
            if (clash) warn("Seed exercise '${row.name}' skipped: a custom exercise already uses that name.")
            !clash
        }
        // 1) IGNORE on the unique name index: only names not yet in the table are added.
        dao.insertAll(seed)
        // 2) Existing rows get their current metadata, updated in place by name.
        seed.forEach { row ->
            dao.updateByName(
                name = row.name,
                muscle = row.primaryMuscleGroup,
                type = row.equipmentType,
                required = row.requiredEquipment,
                compound = row.isCompound,
                trackingType = row.trackingType
            )
        }
    }
}
