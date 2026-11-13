package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedWorkoutDto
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** history-routine part B: workouts whose sets have no RIR (imported, untapped) now reach the payload. */
class RoutinePayloadHistoryTest {

    private val library = FakeLibrary(
        listOf(
            MasterExercise(1, "Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL)),
            MasterExercise(2, "Row", "Back", "Barbell", true, setOf(Equipment.BARBELL)),
            MasterExercise(3, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
        )
    )
    private val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, TrainingLocation.GYM, Equipment.GYM_ALL)

    private fun set(name: String, n: Int, rir: Float?) = LoggedSetSummary(name, n, 60f, 8, rir)

    private fun payload(vararg workouts: CompletedWorkoutSummary) = runBlocking {
        val repo = object : WorkoutRepository by FakeWorkoutRepo() {
            override suspend fun getRecentCompletedWorkouts(limit: Int) = workouts.toList().take(limit)
        }
        RoutinePayloadBuilder(repo, library).buildRoutineGenerationPayload(profile)
    }

    private fun json(p: com.autofit.data.ai.dto.RoutineGenerationRequestPayload) =
        Json.encodeToString(ListSerializer(CompressedWorkoutDto.serializer()), p.recentWorkouts)

    @Test fun importedWorkoutWithoutRir_appearsWithItsExercises_andNoAvgRirKey() {
        val p = payload(CompletedWorkoutSummary("Upper", LocalDate.of(2026, 11, 9), listOf(set("Bench Press", 1, null), set("Bench Press", 2, null), set("Row", 1, null))))
        val exercises = p.recentWorkouts.single().exercises
        assertEquals(listOf("Bench Press", "Row"), exercises.map { it.name })
        assertEquals(2, exercises.first().setCount)
        assertTrue(exercises.all { it.avgRir == null })
        assertFalse("avgRir must be omitted from the JSON, not sent as null", json(p).contains("avgRir"))
    }

    @Test fun mixedWorkout_averagesOnlyTheNonNullRir() {
        val p = payload(CompletedWorkoutSummary("Upper", LocalDate.of(2026, 11, 9), listOf(set("Bench Press", 1, 1f), set("Bench Press", 2, null), set("Bench Press", 3, 3f))))
        val bench = p.recentWorkouts.single().exercises.single()
        assertEquals(2f, bench.avgRir!!, 0.0001f) // (1 + 3) / 2, the null set is not counted as 0
        assertEquals(3, bench.setCount)
        assertTrue(json(p).contains("avgRir"))
    }

    @Test fun customNamesStillNeverAppear() {
        val p = payload(CompletedWorkoutSummary("Pull", LocalDate.of(2026, 11, 9), listOf(set("Ring Row", 1, null), set("Row", 1, null))))
        assertEquals(listOf("Row"), p.recentWorkouts.single().exercises.map { it.name })
    }

    @Test fun twoWorkoutLimitIsUnchanged() {
        val w = { d: Int -> CompletedWorkoutSummary("Upper", LocalDate.of(2026, 11, d), listOf(set("Bench Press", 1, null))) }
        assertEquals(2, payload(w(9), w(8), w(7)).recentWorkouts.size)
    }
    // Missing test 1 (review H1): a day name can be user text (custom day, Strong workout name) and must never leave the phone.
    @Test fun dayNamesAndDates_neverAppearInTheSerializedPayload() {
        val customDay = CompletedWorkoutSummary("Zorblax Secret Pump Day", LocalDate.of(2026, 11, 9), listOf(set("Bench Press", 1, 2f)))
        val strongImport = CompletedWorkoutSummary("Evening Workout at Kev's Garage", LocalDate.of(2026, 11, 7), listOf(set("Row", 1, null)))
        val p = payload(customDay, strongImport)
        val full = Json.encodeToString(com.autofit.data.ai.dto.RoutineGenerationRequestPayload.serializer(), p)
        assertFalse(full.contains("Zorblax"))
        assertFalse(full.contains("Kev's Garage"))
        assertFalse(full.contains("2026-11"))
        assertFalse("no day key", full.contains("\"day\""))
        assertFalse("no date key", full.contains("\"date\""))
        // The exercise summaries themselves still go, newest workout first.
        assertEquals(listOf(listOf("Bench Press"), listOf("Row")), p.recentWorkouts.map { w -> w.exercises.map { it.name } })
    }
}
