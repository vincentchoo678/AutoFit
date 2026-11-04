package com.autofit.domain.swap

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestExerciseSwapUseCaseTest {
    private val current = ex(1, "Barbell Bench Press", "Chest", Equipment.BARBELL, Equipment.BENCH)
    private val dbPress = ex(2, "Dumbbell Bench Press", "Chest", Equipment.DUMBBELLS, Equipment.BENCH)
    private val pushUp = ex(3, "Push-Up", "Chest")
    private val cableFly = ex(4, "Cable Fly", "Chest", Equipment.CABLE_STATION)
    private val row = ex(5, "Dumbbell Row", "Back", Equipment.DUMBBELLS)
    private val library = listOf(current, dbPress, pushUp, cableFly, row)
    private val gym = Equipment.entries.toSet()

    private fun ok(name: String, reason: String? = "Similar press") = AiOutcome.Success(SwapChoice(name, reason))

    private fun run(
        cache: FakeSwapCache,
        ai: FakeSwapAi,
        equipment: Set<Equipment> = gym,
        inWorkout: Set<String> = setOf(current.name),
        lib: List<com.autofit.domain.model.MasterExercise> = library
    ) = runBlocking { SuggestExerciseSwapUseCase(cache, ai)(current, lib, equipment, inWorkout) }

    @Test fun emptyCandidates_noCacheNoAi() {
        val cache = FakeSwapCache()
        val ai = FakeSwapAi(ok("x"))
        assertEquals(SwapResult.NoCandidates, run(cache, ai, lib = listOf(current, row)))
        assertEquals(0, cache.reads)
        assertEquals(0, ai.calls)
    }

    @Test fun validCacheHit_noAiCall() {
        val cache = FakeSwapCache(mapOf(current.id to listOf(dbPress)))
        val ai = FakeSwapAi(ok("x"))
        val result = run(cache, ai) as SwapResult.Suggested
        assertEquals(SwapSource.CACHE, result.source)
        assertEquals(dbPress, result.exercise)
        assertEquals(0, ai.calls)
        assertEquals(1, cache.hits)
    }

    @Test fun cachedExerciseNoLongerAvailable_callsAi() {
        val cache = FakeSwapCache(mapOf(current.id to listOf(dbPress)))
        val ai = FakeSwapAi(ok("Push-Up"))
        val home = setOf(Equipment.BARBELL, Equipment.BENCH) // no dumbbells any more
        val result = run(cache, ai, equipment = home) as SwapResult.Suggested
        assertEquals(1, ai.calls)
        assertEquals(SwapSource.AI, result.source)
        assertEquals(pushUp, result.exercise)
    }

    @Test fun cachedExerciseAlreadyInWorkout_callsAi() {
        val cache = FakeSwapCache(mapOf(current.id to listOf(dbPress)))
        val ai = FakeSwapAi(ok("Push-Up"))
        run(cache, ai, inWorkout = setOf(current.name, dbPress.name))
        assertEquals(1, ai.calls)
    }

    @Test fun differentCasing_returnsCanonicalAndCaches() {
        val cache = FakeSwapCache()
        val ai = FakeSwapAi(ok("  dumbbell BENCH press "))
        val result = run(cache, ai) as SwapResult.Suggested
        assertEquals("Dumbbell Bench Press", result.exercise.name)
        assertEquals(listOf(current.id to dbPress.id), cache.saved)
    }

    @Test fun nameInLibraryButNotCandidate_isHallucinated_nothingCached() {
        val cache = FakeSwapCache()
        val ai = FakeSwapAi(ok("Dumbbell Row")) // real exercise, wrong muscle group
        val result = run(cache, ai) as SwapResult.Failed
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, result.reason)
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun unknownName_isHallucinated_nothingCached() {
        val cache = FakeSwapCache()
        val result = run(cache, FakeSwapAi(ok("Super Mega Press"))) as SwapResult.Failed
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, result.reason)
        assertTrue(result.candidates.isNotEmpty())
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun malformedOutput_isInvalidResponse_nothingCached() {
        val cache = FakeSwapCache()
        val ai = FakeSwapAi(AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "bad"))
        val result = run(cache, ai) as SwapResult.Failed
        assertEquals(AiFailureReason.INVALID_RESPONSE, result.reason)
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun networkFailure_returnsCandidates_nothingCached() {
        val cache = FakeSwapCache()
        val ai = FakeSwapAi(AiOutcome.Failure(AiFailureReason.NETWORK, "offline"))
        val result = run(cache, ai) as SwapResult.Failed
        assertEquals(AiFailureReason.NETWORK, result.reason)
        assertTrue(result.candidates.isNotEmpty())
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun aiOnlySeesCandidates() {
        val ai = FakeSwapAi(ok("Push-Up"))
        run(FakeSwapCache(), ai)
        assertTrue(ai.lastCandidates.none { it.name == "Dumbbell Row" || it.name == current.name })
    }
}
