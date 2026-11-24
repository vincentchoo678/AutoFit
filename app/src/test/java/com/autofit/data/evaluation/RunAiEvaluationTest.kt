package com.autofit.data.evaluation

import com.autofit.data.ai.AiClient
import com.autofit.data.ai.AiUsageLog
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.ai.dto.AiRoutineDayDto
import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.repository.CloudAiRepositoryImpl
import com.autofit.domain.evaluation.EVAL_PROFILES
import com.autofit.domain.evaluation.EvalProfile
import com.autofit.domain.evaluation.EvalResult
import com.autofit.domain.evaluation.NameRejection
import com.autofit.domain.evaluation.RunAiEvaluationUseCase
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.AiUsage
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.validation.ValidateExerciseNameUseCase
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeRoutines
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime

/** The debug evaluation runner over the REAL pipeline (CloudAiRepositoryImpl) with a fake AiClient: no network. */
class RunAiEvaluationTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Each call takes the next scripted answer; the default answers with a valid routine of the requested day count. */
    private class FakeAiClient(private val script: MutableList<(RoutineGenerationRequestPayload) -> AiOutcome<AiRoutineResponseDto>> = mutableListOf()) : AiClient {
        val payloads = mutableListOf<RoutineGenerationRequestPayload>()
        override suspend fun generateRoutine(payload: RoutineGenerationRequestPayload, repairNote: String?): AiOutcome<AiRoutineResponseDto> {
            payloads += payload
            return script.removeFirstOrNull()?.invoke(payload) ?: valid(payload.profile.daysPerWeek)
        }
        override suspend fun substituteExercise(payload: ExerciseSwapRequestPayload): AiOutcome<AiSwapResponseDto> = throw NotImplementedError()
    }

    private val library = FakeLibrary(
        listOf(
            MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
            MasterExercise(2, "Squat", "Legs", "Bodyweight", true, emptySet()),
            MasterExercise(3, "Row", "Back", "Bodyweight", true, emptySet())
        )
    )
    private val workouts = FakeWorkoutRepo()
    private val routines = FakeRoutines()
    private val usageFile by lazy { tmp.root.resolve("ai_usage.csv") }

    private fun home(id: String, days: Int) =
        EvalProfile(id, UserProfile(ExperienceLevel.SOME, TrainingGoal.HYPERTROPHY, days, TrainingLocation.HOME, emptySet(), age = 30))

    private val twoProfiles = listOf(home("P01", 3), home("P02", 4))

    private fun repo(client: FakeAiClient) = CloudAiRepositoryImpl(
        client, RoutinePayloadBuilder(workouts, library), ValidateGeneratedRoutineUseCase(ValidateExerciseNameUseCase(library)),
        log = {}, usageLog = AiUsageLog(usageFile) { 1L }
    )

    private val pauses = mutableListOf<Long>()

    private fun runner(client: FakeAiClient, profiles: List<EvalProfile> = twoProfiles, runs: Int = 2) =
        RunAiEvaluationUseCase(repo(client), library, profiles, runsPerProfile = runs, pauseMs = 2_000L, pause = { pauses += it })

    @Test fun twoProfilesTimesTwoRuns_isFourRows_withPausesBetweenCalls() = runBlocking {
        val client = FakeAiClient()
        val progress = mutableListOf<Pair<Int, Int>>()
        val result = runner(client)(onProgress = { g, t -> progress += g to t })

        assertEquals(4, result.rows.size)
        assertEquals(4, result.plannedGenerations)
        assertNull(result.stoppedReason)
        assertEquals(listOf("P01" to 1, "P01" to 2, "P02" to 1, "P02" to 2), result.rows.map { it.profileId to it.run })
        assertTrue(result.rows.all { it.ok && it.attempts == 1 })
        assertEquals(listOf(1 to 4, 2 to 4, 3 to 4, 4 to 4), progress)
        assertEquals(listOf(2_000L, 2_000L, 2_000L), pauses) // between calls, not before the first
        // Accepted routine metrics come from the local reminders code.
        val first = result.rows.first()
        assertEquals(3, first.dayCount)
        assertEquals(listOf(3, 3, 3), first.itemsPerDay)
        assertEquals(9, first.weeklySetsByGroup["Chest"])
        assertEquals(1200L, first.calls.single().durationMs)
        assertEquals(100, first.calls.single().inputTokens)
        assertEquals("v${com.autofit.data.ai.prompt.ROUTINE_PROMPT_VERSION}", first.promptVersion)
    }

    @Test fun aRepair_countsAsTwoAttempts_andOneGeneration() = runBlocking {
        val client = FakeAiClient(mutableListOf({ _ -> valid(6) })) // wrong day count first, then the default valid answer
        val result = runner(client, profiles = listOf(home("P01", 3)), runs = 1)()

        assertEquals(1, result.rows.size)
        val row = result.rows.single()
        assertTrue(row.ok)
        assertEquals(2, row.attempts)
        assertEquals(2, row.calls.size)
        assertEquals(listOf(AiFailureReason.INVALID_ROUTINE_STRUCTURE.name, "OK"), row.calls.map { it.outcome })
        assertTrue(row.firstIssueTypes.contains("WrongDayCount"))
        assertEquals(2, client.payloads.size)
    }

    @Test fun auth_stopsTheRun_andRecordsWhy() = runBlocking {
        val client = FakeAiClient(mutableListOf({ _ -> valid(3) }, { _ -> AiOutcome.Failure(AiFailureReason.AUTH, "HTTP 401", usage = AiUsage(durationMs = 80)) }))
        val result = runner(client)()

        assertEquals(2, result.rows.size)
        assertEquals("AUTH", result.stoppedReason)
        assertEquals("AUTH", result.rows.last().outcome)
        assertEquals(80L, result.rows.last().calls.single().durationMs)
        assertEquals(2, client.payloads.size) // no call after AUTH
    }

    // api-proxy: a tester who is not on the list, or is out of budget, would fail every later call too.
    @Test fun notATester_andMonthlyLimit_alsoStopTheRun() = runBlocking {
        for (reason in listOf(AiFailureReason.NOT_A_TESTER, AiFailureReason.MONTHLY_LIMIT)) {
            val client = FakeAiClient(mutableListOf({ _ -> AiOutcome.Failure(reason, "HTTP") }))
            val result = runner(client)()
            assertEquals(reason.name, result.stoppedReason)
            assertEquals(1, client.payloads.size)
        }
    }

    @Test fun nameRejections_areTold_apart() = runBlocking {
        val client = FakeAiClient(mutableListOf({ _ -> valid(3, listOf("Push-Up", "Squat", "Zzz Invented")) }))
        val row = runner(client, profiles = listOf(home("P01", 3)), runs = 1)().rows.single()
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE.name, row.outcome)
        assertEquals(NameRejection.NOT_IN_MASTER_LIST, row.nameRejection)
        assertEquals("Zzz Invented", row.rejectedName)
    }

    @Test fun nothingIsSaved_andNoHistoryIsRead_orSent() = runBlocking {
        val client = FakeAiClient()
        runner(client)()

        assertTrue(routines.saved.value.isEmpty())
        assertEquals(0, workouts.recentReads)
        assertEquals(4, client.payloads.size)
        assertTrue(client.payloads.all { it.recentWorkouts.isEmpty() })
    }

    @Test fun evaluationCalls_areLoggedAsRoutineEval_andNormalCallsStayRoutine() = runBlocking {
        val client = FakeAiClient(mutableListOf({ _ -> valid(6) })) // the first evaluation needs a repair: two eval lines
        runner(client, profiles = listOf(home("P01", 3)), runs = 1)()
        repo(FakeAiClient()).generateRoutine(home("P09", 3).profile)

        val types = AiUsageLog.readRows(usageFile).map { it["call_type"] }
        assertEquals(listOf("routine_eval", "routine_eval", "routine"), types)
        assertEquals("1200", AiUsageLog.readRows(usageFile).last()["duration_ms"])
    }

    @Test fun theFixedProfileList_matchesTheSpec() {
        assertEquals((1..12).map { "P%02d".format(it) }, EVAL_PROFILES.map { it.id })
        assertEquals(65, EVAL_PROFILES.single { it.id == "P11" }.profile.age)
        assertTrue(EVAL_PROFILES.single { it.id == "P02" }.profile.homeEquipment.isEmpty()) // bodyweight only
        assertEquals(36, EVAL_PROFILES.size * com.autofit.domain.common.AutoFitConstants.EVAL_RUNS_PER_PROFILE)
    }

    @Test fun writer_writesCsvAndSummary_withTheStampedName() = runBlocking {
        val result = runner(FakeAiClient())()
        val writer = AiEvaluationWriter(tmp.root) { LocalDateTime.of(2026, 11, 13, 14, 5) }
        val name = writer.write(EvalResult(result.rows, result.plannedGenerations))

        assertEquals("ai_eval_20261113_1405", name)
        val csv = tmp.root.resolve("$name.csv").readLines()
        assertEquals(AiEvaluationWriter.HEADER, csv.first())
        assertEquals(5, csv.size)
        assertTrue(csv[1].startsWith("P01,1,v"))
        val summary = tmp.root.resolve("${name}_summary.md").readText()
        assertTrue(summary.contains("Final pass rate"))
        assertTrue(summary.contains("Generations: 4 of 4"))
    }

    companion object {
        private fun strength(name: String) = AiRoutineExerciseDto("STRENGTH", name, 3, 8, 12, 2f, 0, "NONE")

        fun valid(days: Int, names: List<String> = listOf("Push-Up", "Squat", "Row")): AiOutcome<AiRoutineResponseDto> =
            AiOutcome.Success(
                AiRoutineResponseDto("Plan", (1..days).map { AiRoutineDayDto("Day $it", names.map(::strength)) }),
                AiUsage(100, 50, durationMs = 1200)
            )
    }
}
