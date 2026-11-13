package com.autofit.data.repository

import android.content.SharedPreferences
import com.autofit.data.local.dao.ImportDao
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.mapper.toDb
import com.autofit.domain.importing.IMPORT_SOURCE_STRONG
import com.autofit.domain.importing.ImportBatchInfo
import com.autofit.domain.importing.ImportRepository
import com.autofit.domain.importing.InsertWorkout
import com.autofit.domain.model.RirSource

/**
 * Imported workouts are completed workouts with routineId = null and importSource/importBatchId set. No readiness rows
 * are created. Imported workouts DO reach the routine-generation payload, but only as per-exercise summaries (library
 * names, top weight, rep range, set count); the Strong workout name and the date are never sent. The ids of custom exercises an import created are kept in
 * SharedPreferences (no table), so "Remove imported data" can clean up the ones that end up unused.
 */
class ImportRepositoryImpl(
    private val importDao: ImportDao,
    private val prefs: SharedPreferences
) : ImportRepository {

    override suspend fun existingStartSeconds(): Set<Long> = importDao.allStartMillis().map { it / 1000 }.toSet()

    override suspend fun insertBatch(batchId: String, workouts: List<InsertWorkout>) {
        val rows = workouts.map { w ->
            val log = WorkoutLogEntity(
                routineDayName = w.name,
                startedAtMillis = w.startMillis,
                completedAtMillis = w.endMillis,
                routineId = null,
                importSource = IMPORT_SOURCE_STRONG,
                importBatchId = batchId
            )
            // Row timestamps follow the workout's own (historical) time, one second apart, so "last performance"
            // is ordered correctly against sets recorded in AutoFit.
            var t = w.startMillis
            val sets = w.sets.map { s ->
                ExercisePerformanceEntity(
                    workoutLogId = 0, exerciseId = s.exerciseId, setNumber = s.setNumber, weightKg = s.weightKg, reps = s.reps,
                    rirAchieved = s.rir, timestampMillis = t++, targetRir = null,
                    // An imported RIR is always an estimate (from RPE, or 0 for a failure set); no RIR = unknown source.
                    rirSource = if (s.rir != null) RirSource.IMPORTED_RPE.toDb() else null
                )
            }
            val cardio = w.cardio.map { c ->
                ExercisePerformanceEntity(
                    workoutLogId = 0, exerciseId = c.exerciseId, setNumber = 1, weightKg = 0f, reps = 0,
                    rirAchieved = null, timestampMillis = t++, targetRir = null,
                    durationSec = c.durationSec, distanceMeters = c.distanceMeters, effort = null
                )
            }
            log to (sets + cardio)
        }
        importDao.insertBatch(rows)
    }

    override suspend fun batches(): List<ImportBatchInfo> =
        importDao.batches().map { ImportBatchInfo(it.importBatchId, it.workoutCount, it.firstStart, it.lastStart) }

    override suspend fun removeBatch(batchId: String): Int = importDao.deleteBatch(batchId)

    override suspend fun recordCreatedExercises(batchId: String, exerciseIds: List<Long>) {
        if (exerciseIds.isEmpty()) return
        prefs.edit().putString(key(batchId), exerciseIds.joinToString(",")).commit()
    }

    override suspend fun createdExercises(batchId: String): List<Long> =
        prefs.getString(key(batchId), null)?.split(",")?.mapNotNull { it.toLongOrNull() }.orEmpty()

    override suspend fun forgetCreatedExercises(batchId: String) {
        prefs.edit().remove(key(batchId)).commit()
    }

    private fun key(batchId: String) = "created_$batchId"

    companion object {
        const val FILE_NAME = "autofit_import"
    }
}
