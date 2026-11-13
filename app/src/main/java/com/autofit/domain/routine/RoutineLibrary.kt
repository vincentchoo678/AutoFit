package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.repository.RoutineRepository
import kotlinx.coroutines.flow.first
import java.time.ZoneId

// Pure rules for several saved routines. Nothing here touches the AI or deletes workout history.

enum class RoutineSource { AI, CUSTOM, UNKNOWN }

/** A stored routine plus its metadata. Exactly one is active (or none, after the user deleted it). */
data class SavedRoutine(
    val id: Long,
    val routine: GeneratedRoutine,
    val source: RoutineSource,
    val createdAtMillis: Long,
    val isActive: Boolean,
    /** The folder it is filed in; null = "My routines". */
    val folderId: Long? = null
) {
    val name: String get() = routine.routineName
}

data class SaveResult(val id: Long, val madeActive: Boolean)

/**
 * Orchestration over the [RoutineRepository] port so the rules are testable with a fake repository:
 *  - every new routine is a NEW row (nothing is ever overwritten);
 *  - it becomes active right away only when the caller says so, or when there is no active routine yet;
 *    otherwise the UI asks "Make <name> your active routine?".
 */
class RoutineLibrary(private val repository: RoutineRepository) {

    suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource, activate: Boolean): SaveResult {
        val hadActive = repository.observeActiveRoutine().first() != null
        val id = repository.saveNew(routine, source)
        val makeActive = activate || !hadActive
        if (makeActive) repository.setActive(id)
        return SaveResult(id, makeActive)
    }

    /** Deletes a routine. Returns true if it was the active one (then NO routine is active until one is chosen). */
    suspend fun delete(id: Long): Boolean {
        val wasActive = repository.getRoutine(id)?.isActive == true
        repository.delete(id)
        return wasActive
    }
}

sealed interface RoutineNameResult {
    data class Valid(val name: String) : RoutineNameResult
    data class Invalid(val message: String) : RoutineNameResult
}

/** Trimmed, 1..[AutoFitConstants.BUILDER_MAX_NAME_LENGTH] characters. Duplicate names are allowed. */
fun validateRoutineName(raw: String): RoutineNameResult {
    val name = raw.trim()
    return when {
        name.isEmpty() -> RoutineNameResult.Invalid("Enter a name.")
        name.length > AutoFitConstants.BUILDER_MAX_NAME_LENGTH ->
            RoutineNameResult.Invalid("Use ${AutoFitConstants.BUILDER_MAX_NAME_LENGTH} characters or fewer.")
        else -> RoutineNameResult.Valid(name)
    }
}

/**
 * "Last done" per day name for ONE routine: the newest completed workout with `routineId == routineId`.
 * Quick workouts (routineId null) never count; workouts from another routine with a same-named day don't either.
 * Old workouts were given the routine that was active at migration, so no fallback is needed here.
 */
fun lastDoneByDay(workouts: List<CompletedWorkout>, routineId: Long): Map<String, Long> =
    workouts.filter { it.routineId == routineId }
        .groupBy { it.dayName }
        .mapValues { (_, list) -> list.maxOf { it.finishedAt.toEpochMilli() } }

/** The day name of the newest completed workout of [routineId] (what "Up next" follows). Null if none. */
fun lastCompletedDayName(workouts: List<CompletedWorkout>, routineId: Long): String? =
    workouts.filter { it.routineId == routineId }.maxByOrNull { it.finishedAt }?.dayName

/** Used by the unit tests and previews to keep zone handling out of the rules above. */
internal val UtcZone: ZoneId = ZoneId.of("UTC")
