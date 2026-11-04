package com.autofit.domain.swap

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise

internal fun ex(
    id: Long,
    name: String,
    muscle: String = "Chest",
    vararg required: Equipment
) = MasterExercise(
    id = id,
    name = name,
    primaryMuscleGroup = muscle,
    equipmentType = if (required.isEmpty()) "Bodyweight" else required.first().label,
    isCompound = true,
    requiredEquipment = required.toSet()
)

internal class FakeSwapCache(initial: Map<Long, List<MasterExercise>> = emptyMap()) : SwapCacheRepository {
    val rows = initial.mapValues { it.value.toMutableList() }.toMutableMap()
    var reads = 0
    var hits = 0
    val saved = mutableListOf<Pair<Long, Long>>()

    override suspend fun getCachedSubstitutes(originalExerciseId: Long): List<MasterExercise> {
        reads++
        return rows[originalExerciseId].orEmpty()
    }

    override suspend fun recordCacheHit(originalExerciseId: Long, substituteExerciseId: Long) { hits++ }

    override suspend fun saveSuggestion(originalExerciseId: Long, substituteExerciseId: Long) {
        saved += originalExerciseId to substituteExerciseId
    }
}

internal class FakeSwapAi(private val outcome: AiOutcome<SwapChoice>) : SwapAiService {
    var calls = 0
    var lastCandidates: List<MasterExercise> = emptyList()

    override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> {
        calls++
        lastCandidates = candidates
        return outcome
    }
}
