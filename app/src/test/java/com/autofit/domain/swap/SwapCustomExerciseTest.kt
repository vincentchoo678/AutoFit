package com.autofit.domain.swap

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.Equipment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AI boundary: custom (user-typed) exercises are never offered to, or accepted from, the AI. */
class SwapCustomExerciseTest {

    private val current = ex(1, "Barbell Row", "Back", Equipment.BARBELL)
    private val dbRow = ex(2, "Dumbbell Row", "Back", Equipment.DUMBBELLS)
    private val ringRow = ex(3, "Ring Row", "Back").copy(isCustom = true)
    private val gym = Equipment.entries.toSet()

    private fun run(
        ai: FakeSwapAi,
        cur: com.autofit.domain.model.MasterExercise = current,
        library: List<com.autofit.domain.model.MasterExercise>,
        cache: FakeSwapCache = FakeSwapCache()
    ) = runBlocking { SuggestExerciseSwapUseCase(cache, ai)(cur, library, gym, setOf(cur.name)) }

    @Test fun aiCandidates_excludeCustom_butLocalListKeepsThem() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Dumbbell Row", "Similar pull")))
        val result = run(ai, library = listOf(current, dbRow, ringRow))

        assertEquals(listOf("Dumbbell Row"), ai.lastCandidates.map { it.name }) // what the AI saw
        result as SwapResult.Suggested
        assertTrue(result.candidates.any { it.isCustom }) // "Pick from a list" still shows the custom exercise
    }

    @Test fun aiAnswerNamingACustomExercise_isRejected_andNeverCached() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Ring Row", "x")))
        val cache = FakeSwapCache()
        val result = run(ai, library = listOf(current, dbRow, ringRow), cache = cache)

        assertTrue(result is SwapResult.Failed)
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, (result as SwapResult.Failed).reason)
        assertTrue(cache.saved.isEmpty())
    }

    @Test fun replacingACustomExercise_makesNoAiCall() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Dumbbell Row", null)))
        val result = run(ai, cur = ringRow, library = listOf(current, dbRow, ringRow))

        assertEquals(0, ai.calls) // the custom name is never sent
        result as SwapResult.LocalOnly
        assertTrue(result.candidates.map { it.name }.containsAll(listOf("Barbell Row", "Dumbbell Row")))
    }

    @Test fun onlyCustomCandidates_noAiCall_listOnly() {
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Ring Row", null)))
        val result = run(ai, library = listOf(current, ringRow))

        assertEquals(0, ai.calls)
        result as SwapResult.LocalOnly
        assertEquals(listOf("Ring Row"), result.candidates.map { it.name })
        assertFalse(result.candidates.isEmpty())
    }

    @Test fun localListIsUncapped_whileTheAiSeesOnlyTheCappedTopRanked() {
        val many = (1..30).map { ex(100L + it, "Row %02d".format(it), "Back", Equipment.DUMBBELLS).copy(isCompound = false) }
        val strongLate = ex(500, "Zebra Row", "Back", Equipment.BARBELL) // same kind and type as `current`: ranks first
        val ai = FakeSwapAi(AiOutcome.Success(SwapChoice("Zebra Row", "Closest match")))

        val result = run(ai, library = listOf(current) + many + strongLate)

        assertEquals(com.autofit.domain.common.AutoFitConstants.MAX_SWAP_CANDIDATES, ai.lastCandidates.size)
        assertEquals("Zebra Row", ai.lastCandidates.first().name)
        result as SwapResult.Suggested
        assertEquals(31, result.candidates.size) // "Pick from a list" shows all of them
    }
}
