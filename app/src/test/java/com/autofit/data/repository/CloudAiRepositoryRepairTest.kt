package com.autofit.data.repository

import com.autofit.data.ai.AiClient
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.ai.dto.AiRoutineDayDto
import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.validation.ValidateExerciseNameUseCase
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parse, structure checks, name guardrails; ONE automatic repair for a structure failure. A fake AiClient: no network. */
class CloudAiRepositoryRepairTest {

    private class FakeAiClient(private val answers: List<AiOutcome<AiRoutineResponseDto>>) : AiClient {
        var calls = 0
        val repairNotes = mutableListOf<String?>()
        override suspend fun generateRoutine(payload: RoutineGenerationRequestPayload, repairNote: String?): AiOutcome<AiRoutineResponseDto> {
            repairNotes += repairNote
            return answers[calls++.coerceAtMost(answers.lastIndex)]
        }
        override suspend fun substituteExercise(payload: ExerciseSwapRequestPayload): AiOutcome<AiSwapResponseDto> = throw NotImplementedError()
    }

    private val library = FakeLibrary(
        listOf(
            MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
            MasterExercise(2, "Squat", "Legs", "Bodyweight", true, emptySet()),
            MasterExercise(3, "Row", "Back", "Bodyweight", true, emptySet()),
            MasterExercise(4, "Walk", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO),
            MasterExercise(5, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION)) // real, but not available to a home user
        )
    )
    private val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, TrainingLocation.HOME, emptySet())

    private val logged = mutableListOf<String>()

    private fun repo(client: FakeAiClient) = CloudAiRepositoryImpl(
        client, RoutinePayloadBuilder(FakeWorkoutRepo(), library), ValidateGeneratedRoutineUseCase(ValidateExerciseNameUseCase(library)),
        log = { logged += it }
    )

    private fun strength(name: String) = AiRoutineExerciseDto("STRENGTH", name, 3, 8, 12, 2f, 0, "NONE")
    private fun cardioItem(name: String) = AiRoutineExerciseDto("CARDIO", name, 0, 0, 0, 0f, 15, "EASY")

    private fun routine(days: Int, names: List<String> = listOf("Push-Up", "Squat", "Row")) =
        AiOutcome.Success(AiRoutineResponseDto("Plan", (1..days).map { AiRoutineDayDto("Day $it", names.map(::strength)) }))

    @Test fun aValidRoutine_isOneCall_noRepair() = runBlocking {
        val client = FakeAiClient(listOf(routine(4)))
        val outcome = repo(client).generateRoutine(profile)
        assertTrue(outcome is AiOutcome.Success)
        assertEquals(1, client.calls)
        assertNull(client.repairNotes.single())
    }

    // Review L8: a validated name is stored under the library's own spelling, not the AI's casing.
    @Test fun aValidatedName_isStoredWithTheLibraryCasing() = runBlocking {
        val client = FakeAiClient(listOf(routine(4, listOf("push-up", "SQUAT", "Row"))))
        val outcome = repo(client).generateRoutine(profile)
        assertTrue(outcome is AiOutcome.Success)
        val names = (outcome as AiOutcome.Success).data.days.flatMap { d -> d.exercises.map { it.exerciseName } }.distinct()
        assertEquals(listOf("Push-Up", "Squat", "Row"), names)
    }

    @Test fun sixDaysThenFour_isRepairedInTwoCalls() = runBlocking {
        val client = FakeAiClient(listOf(routine(6), routine(4)))
        val outcome = repo(client).generateRoutine(profile)
        assertTrue(outcome is AiOutcome.Success)
        assertEquals(4, (outcome as AiOutcome.Success).data.days.size)
        assertEquals(2, client.calls)
        assertNull(client.repairNotes[0])
        assertTrue(client.repairNotes[1]!!.contains("Day count was 6, must be 4."))
    }

    @Test fun repairPath_logsTheNoteOnce_andAFirstTrySuccessLogsNothing() = runBlocking {
        repo(FakeAiClient(listOf(routine(4)))).generateRoutine(profile)
        assertTrue(logged.isEmpty())

        val client = FakeAiClient(listOf(routine(6), routine(4)))
        repo(client).generateRoutine(profile)
        assertEquals(1, logged.size)
        assertEquals("DEBUG repair: ${client.repairNotes[1]}", logged.single())
    }

    @Test fun bothAnswersWrong_isInvalidRoutineStructure_afterExactlyTwoCalls() = runBlocking {
        val client = FakeAiClient(listOf(routine(6), routine(5)))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_ROUTINE_STRUCTURE, outcome.reason)
        assertEquals(2, client.calls) // MAX_GENERATION_ATTEMPTS
        assertTrue(outcome.message.contains("Day count was 5, must be 4."))
    }

    @Test fun aHallucinatedName_isNeverRetried() = runBlocking {
        val client = FakeAiClient(listOf(routine(4, listOf("Push-Up", "Squat", "Zzz Invented Lift"))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, outcome.reason)
        assertEquals("Zzz Invented Lift", outcome.rejectedName)
        assertEquals(1, client.calls)
    }

    @Test fun aRealExerciseTheUserCannotDo_isNeverRetried() = runBlocking {
        val client = FakeAiClient(listOf(routine(4, listOf("Push-Up", "Squat", "Cable Fly"))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, outcome.reason)
        assertEquals(1, client.calls)
    }

    @Test fun aStrengthItemThatNamesACardioExercise_isRejected_andNotRetried() = runBlocking {
        val client = FakeAiClient(listOf(routine(4, listOf("Push-Up", "Squat", "Walk"))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, outcome.reason)
        assertEquals(1, client.calls)
    }

    @Test fun aCardioItemFromAllowedCardio_isAccepted() = runBlocking {
        val day = AiRoutineDayDto("Day", listOf(strength("Push-Up"), strength("Squat"), cardioItem("Walk")))
        val client = FakeAiClient(listOf(AiOutcome.Success(AiRoutineResponseDto("Plan", List(4) { day.copy(dayName = "Day ${it + 1}") }))))
        val outcome = repo(client).generateRoutine(profile)
        assertTrue(outcome is AiOutcome.Success)
        val item = (outcome as AiOutcome.Success).data.days.first().exercises.last()
        assertTrue(item.isCardio)
        assertEquals(15, item.minutes)
        assertEquals(1, item.sets) // the app-wide shape of a cardio item
    }

    @Test fun aCardioItemNamingAStrengthExercise_isRejected() = runBlocking {
        val day = AiRoutineDayDto("Day", listOf(strength("Push-Up"), strength("Squat"), cardioItem("Row")))
        val client = FakeAiClient(listOf(AiOutcome.Success(AiRoutineResponseDto("Plan", List(4) { day.copy(dayName = "Day ${it + 1}") }))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, outcome.reason)
    }

    @Test fun anUnknownKind_isInvalidResponse_notRetried() = runBlocking {
        val bad = AiRoutineExerciseDto("YOGA", "Push-Up", 3, 8, 12, 2f, 0, "NONE")
        val client = FakeAiClient(listOf(AiOutcome.Success(AiRoutineResponseDto("Plan", List(4) { AiRoutineDayDto("Day ${it + 1}", listOf(bad)) }))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
        assertEquals(1, client.calls)
    }

    @Test fun aCardioItemWithEffortNone_isInvalidResponse() = runBlocking {
        val bad = cardioItem("Walk").copy(effort = "NONE")
        val day = AiRoutineDayDto("Day", listOf(strength("Push-Up"), strength("Squat"), bad))
        val client = FakeAiClient(listOf(AiOutcome.Success(AiRoutineResponseDto("Plan", List(4) { day.copy(dayName = "Day ${it + 1}") }))))
        assertEquals(AiFailureReason.INVALID_RESPONSE, (repo(client).generateRoutine(profile) as AiOutcome.Failure).reason)
    }

    @Test fun networkFailures_areReturnedAsIs_withoutARepairAttempt() = runBlocking {
        val client = FakeAiClient(listOf(AiOutcome.Failure(AiFailureReason.TIMEOUT, "slow")))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.TIMEOUT, outcome.reason)
        assertEquals(1, client.calls)
    }

    @Test fun structureFailureThenAHallucination_returnsTheHallucination() = runBlocking {
        val client = FakeAiClient(listOf(routine(6), routine(4, listOf("Push-Up", "Squat", "Zzz"))))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.HALLUCINATED_EXERCISE, outcome.reason)
        assertEquals(2, client.calls)
    }

    @Test fun anEmptyDay_orBadSets_isAStructureFailure() = runBlocking {
        val broken = AiOutcome.Success(AiRoutineResponseDto("Plan", List(4) { AiRoutineDayDto("Day ${it + 1}", listOf(strength("Push-Up").copy(sets = 0))) }))
        val client = FakeAiClient(listOf(broken))
        val outcome = repo(client).generateRoutine(profile) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_ROUTINE_STRUCTURE, outcome.reason)
        assertEquals(2, client.calls)
    }
}
