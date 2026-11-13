package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.LoggedSetSummary
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * NFR-02, the part token pruning controls: the `recentWorkouts` section of the routine payload for two FULL workouts.
 * Estimate = characters / 4 (the documented approximation). The allowed-name list and the system prompt are
 * separate and much larger; they are discussed in docs/reports/nfr-evidence.md.
 */
class NfrTokenBudgetTest {

    private val names = listOf(
        "Barbell Back Squat", "Barbell Bench Press", "Barbell Bent-Over Row",
        "Overhead Press", "Romanian Deadlift", "Lat Pulldown"
    )

    /** A full session: 6 exercises x 4 sets, with weights, varying reps and RIR (so averages are not round numbers). */
    private fun workout(day: String, date: LocalDate) = CompletedWorkoutSummary(
        day, date,
        names.flatMapIndexed { i, n ->
            (1..4).map { s -> LoggedSetSummary(n, s, 60f + i * 12.5f + 0.5f, 8 - (s % 3), 3f - s * 0.5f) }
        }
    )

    private val recent = listOf(workout("Upper A", LocalDate.of(2026, 11, 10)), workout("Lower A", LocalDate.of(2026, 11, 8)))

    @Test fun prunedHistoryForTwoFullWorkouts_isUnderTheTokenBudget() {
        val repo = object : WorkoutRepository by FakeWorkoutRepo() {
            override suspend fun getRecentCompletedWorkouts(limit: Int) = recent.take(limit)
            override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<com.autofit.domain.model.HistorySession> = emptyList()
        }
        val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, TrainingLocation.GYM, emptySet())
        val library = FakeLibrary(listOf(MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet<Equipment>())))
        val payload = runBlocking { RoutinePayloadBuilder(repo, library).buildRoutineGenerationPayload(profile) }

        assertEquals(2, payload.recentWorkouts.size)
        val json = Json.encodeToString(ListSerializer(CompressedWorkoutDto.serializer()), payload.recentWorkouts)
        val estimatedTokens = json.length / 4
        println("NFR-02 recentWorkouts: ${json.length} chars, about $estimatedTokens tokens (budget ${AutoFitConstants.NFR_HISTORY_TOKEN_BUDGET})")
        assertTrue("$estimatedTokens tokens", estimatedTokens < AutoFitConstants.NFR_HISTORY_TOKEN_BUDGET)
    }
}
