package com.autofit.domain.swap

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardioSwapTest {

    private fun cardio(id: Long, name: String, vararg required: Equipment) = MasterExercise(
        id, name, "Cardio", "Cardio", false, required.toSet(), trackingType = TrackingType.CARDIO
    )

    private val bike = cardio(1, "Stationary Bike", Equipment.STATIONARY_BIKE)
    private val walk = cardio(2, "Walking")
    private val run = cardio(3, "Treadmill Run", Equipment.TREADMILL)
    private val rower = cardio(4, "Rowing Machine", Equipment.ROWER)
    private val bench = MasterExercise(5, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL))
    private val library = listOf(bike, walk, run, rower, bench)

    private fun swap(owned: Set<Equipment>, cache: FakeSwapCache = FakeSwapCache(), ai: FakeSwapAi): SwapResult =
        runBlocking { SuggestExerciseSwapUseCase(cache, ai)(bike, library, owned, setOf(bike.name)) }

    @Test fun cardioSwap_isLocalOnly_noCacheNoAi() {
        val cache = FakeSwapCache(mapOf(bike.id to listOf(walk)))
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Walking", null)))
        val result = swap(Equipment.GYM_ALL, cache, ai)
        assertTrue(result is SwapResult.LocalOnly)
        assertEquals(0, ai.calls)
        assertEquals("the cache is not even read for cardio", 0, cache.reads)
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun cardioSwap_offersOnlyOtherAvailableCardio() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("x", null)))
        val names = (swap(setOf(Equipment.TREADMILL), ai = ai) as SwapResult.LocalOnly).candidates.map { it.name }
        // No strength exercise, no machine the user lacks, not the current exercise.
        assertEquals(setOf("Walking", "Treadmill Run"), names.toSet())
    }

    @Test fun cardioSwap_withNothingElseAvailable_hasNoCandidates() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("x", null)))
        val result = runBlocking {
            SuggestExerciseSwapUseCase(FakeSwapCache(), ai)(bike, listOf(bike, bench), Equipment.GYM_ALL, setOf(bike.name))
        }
        assertEquals(SwapResult.NoCandidates, result)
    }

    @Test fun capForAi_dropsCardio() {
        assertTrue(capForAi(listOf(bike, walk, bench)).none { it.isCardio })
    }
}
