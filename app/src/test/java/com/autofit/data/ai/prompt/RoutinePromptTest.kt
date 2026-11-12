package com.autofit.data.ai.prompt

import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.mapper.toDomainOrNull
import com.autofit.domain.common.AutoFitConstants as C
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.routine.validateRoutineStructure
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutinePromptTest {

    private val prompt = buildRoutineSystemPrompt()

    @Test fun version_isThree() = assertEquals(3, ROUTINE_PROMPT_VERSION)

    @Test fun softRepRanges_fitTheHardWidthRule_inTheText() {
        assertTrue(prompt.contains("12-18"))
        assertTrue(prompt.contains("8-14"))
        assertFalse(prompt.contains("8-15"))
        assertFalse(prompt.contains("12-20"))
    }

    @Test fun sections_appearInTheSpecOrder() {
        val positions = ROUTINE_PROMPT_SECTIONS.mapIndexed { i, title ->
            val at = prompt.indexOf("## ${i + 1}. $title")
            assertTrue("missing section ${i + 1} $title", at >= 0)
            at
        }
        assertEquals(positions.sorted(), positions)
        assertEquals(
            listOf("ROLE", "ADHERENCE FIRST", "EXPERIENCE LEVELS", "DAILY ACTIVITY", "DAYS AND SPLIT", "ROUTINE DESIGN", "OUTPUT RULES", "EXAMPLE"),
            ROUTINE_PROMPT_SECTIONS
        )
    }

    @Test fun role_saysStructureOnly_neverWeights_andRecentWorkoutsAreForContinuity() {
        assertTrue(prompt.contains("You NEVER prescribe weights"))
        assertTrue(prompt.contains("ONLY for continuity of exercise choice"))
    }

    @Test fun experienceDescriptions_areThere_exactlyAsTheUserSeesThem() {
        ExperienceLevel.entries.forEach {
            assertTrue(it.name, prompt.contains("${it.name} (${it.label}): ${it.description}"))
        }
    }

    @Test fun nullDailyActivity_meansSedentary_andAgeContextHasNoMedicalClaims() {
        assertTrue(prompt.contains("If it is missing or null, treat it as SEDENTARY"))
        assertTrue(prompt.contains("Make no medical claims"))
        assertTrue(prompt.contains("age ${C.AGE_STABLE_VARIATIONS_FROM} or older prefer stable variations"))
    }

    @Test fun dayCountRule_andTheSplitTable() {
        assertTrue(prompt.contains("The number of days MUST equal daysPerWeek exactly"))
        listOf("Full Body A", "Upper A", "Lower B", "Push A", "Pull B", "Legs B").forEach { assertTrue(it, prompt.contains("\"$it\"")) }
    }

    @Test fun everyConstantDrivenHardNumber_isInThePrompt() {
        val expected = listOf(
            "${C.ROUTINE_MIN_EXERCISES_PER_DAY}-${C.ROUTINE_MAX_EXERCISES_PER_DAY} items",
            "${C.ROUTINE_MIN_SETS}-${C.ROUTINE_MAX_SETS} sets per exercise",
            "${C.ROUTINE_MIN_REPS} <= repRangeLow <= repRangeHigh <= ${C.ROUTINE_MAX_REPS}",
            "between ${C.ROUTINE_MIN_REP_WIDTH} and ${C.ROUTINE_MAX_REP_WIDTH}",
            "between 0 and 4 in steps of 0.5",
            "at most ${C.ROUTINE_NAME_MAX_LENGTH} characters",
            "${C.CARDIO_MIN_MINUTES}-${C.CARDIO_MAX_ITEM_MINUTES} minutes per item",
            "at most ${C.CARDIO_MAX_PER_DAY} cardio item per day",
            "${C.BEGINNER_EXERCISES_PER_DAY_MIN}-${C.BEGINNER_EXERCISES_PER_DAY_MAX} exercises per day for beginners",
            "${C.INTERMEDIATE_EXERCISES_PER_DAY_MIN}-${C.INTERMEDIATE_EXERCISES_PER_DAY_MAX} for intermediates",
            "at most ${C.BEGINNER_SETS_PER_DAY_MAX} hard sets per day for beginners",
            "${C.VOLUME_HYPERTROPHY_BEGINNER_LOW}-${C.VOLUME_HYPERTROPHY_BEGINNER_HIGH} (Legs ${C.VOLUME_HYPERTROPHY_BEGINNER_LEGS_LOW}-${C.VOLUME_HYPERTROPHY_BEGINNER_LEGS_HIGH}",
            "${C.VOLUME_STRENGTH_INTERMEDIATE_LOW}-${C.VOLUME_STRENGTH_INTERMEDIATE_HIGH}",
            "${C.NEW_EXERCISES_PER_DAY_MIN}-${C.NEW_EXERCISES_PER_DAY_MAX} exercises per day, ${C.NEW_SETS_PER_EXERCISE} sets per exercise",
            "${C.HYPERTROPHY_COMPOUND_REPS_A_LOW}-${C.HYPERTROPHY_COMPOUND_REPS_A_HIGH}",
            "${C.STRENGTH_MAIN_REPS_LOW}-${C.STRENGTH_MAIN_REPS_HIGH}",
            "${C.CARDIO_GENERAL_ITEMS_PER_WEEK} items a week (MODERATE, ${C.CARDIO_GENERAL_MINUTES} minutes)",
            "upper bounds x ${C.PHYSICAL_VOLUME_FACTOR}",
            "${C.CORE_EXERCISES_PER_DAY_MIN}-${C.CORE_EXERCISES_PER_DAY_MAX} core exercises on ${C.CORE_DAYS_PER_WEEK} days"
        )
        expected.forEach { assertTrue("prompt is missing: $it", prompt.contains(it)) }
    }

    @Test fun outputRules_namesFromTheLists_andTheCardioConvention() {
        assertTrue(prompt.contains("copied exactly from allowedExercises"))
        assertTrue(prompt.contains("copied exactly from allowedCardio"))
        assertTrue(prompt.contains("a strength item sends minutes 0 and effort \"NONE\""))
        assertTrue(prompt.contains("A cardio item sends sets 0, repRangeLow 0, repRangeHigh 0 and targetRir 0"))
        ROUTINE_ITEM_FIELDS.forEach { assertTrue(it, prompt.contains(it)) }
    }

    @Test fun example_isMarkedExampleOnly_andIsLastSection() {
        assertTrue(prompt.contains(PROMPT_EXAMPLE_WARNING))
        assertEquals("Example only: never copy its names unless they are in your allowed lists.", PROMPT_EXAMPLE_WARNING)
        assertTrue(prompt.indexOf(PROMPT_EXAMPLE_WARNING) > prompt.indexOf("## 8. EXAMPLE"))
        assertTrue(prompt.trimEnd().endsWith(ROUTINE_PROMPT_EXAMPLE_JSON))
    }

    @Test fun example_isAForDifferentProfile_andPassesEveryLocalHardRule() {
        val dto = Json.decodeFromString(AiRoutineResponseDto.serializer(), ROUTINE_PROMPT_EXAMPLE_JSON)
        val routine = dto.toDomainOrNull()
        assertNotNull(routine)
        assertEquals(3, routine!!.days.size)
        // The example must itself obey the rules the prompt states, or it would teach the model to break them.
        assertEquals(emptyList<Any>(), validateRoutineStructure(routine, expectedDays = 3))
        assertTrue(routine.days.flatMap { it.exercises }.any { it.isCardio }) // shows the cardio convention
    }

    @Test fun theExample_andTheRules_neverMentionAWeightInKilograms() {
        assertFalse(prompt.contains(" kg"))
        assertFalse(prompt.contains("weightKg"))
    }

    // ------------------------------------------------------------------ user message

    private val payload = RoutineGenerationRequestPayload(
        profile = ProfileMetadataDto(
            experienceLevel = "CONSISTENT", experienceDescription = ExperienceLevel.CONSISTENT.description, goal = "STRENGTH",
            daysPerWeek = 3, trainingLocation = "GYM", equipmentAccess = listOf("BARBELL"), age = 30, gender = "MALE", dailyActivity = null
        ),
        recentWorkouts = emptyList<CompressedWorkoutDto>(),
        allowedExercises = listOf("Barbell Back Squat"),
        allowedCardio = listOf("Stationary Bike")
    )

    @Test fun userMessage_isThePayloadJson_withAllNewFields_andNoNullDailyActivity() {
        val message = buildRoutineUserMessage(payload)
        listOf(
            "\"experienceDescription\"", "\"trainingLocation\":\"GYM\"", "\"age\":30", "\"gender\":\"MALE\"",
            "\"allowedExercises\":[\"Barbell Back Squat\"]", "\"allowedCardio\":[\"Stationary Bike\"]"
        ).forEach { assertTrue(it, message.contains(it)) }
        assertFalse(message.contains("dailyActivity")) // null is omitted, the prompt treats it as SEDENTARY
    }

    @Test fun repairNote_isAppendedAfterThePayload() {
        val plain = buildRoutineUserMessage(payload)
        val repaired = buildRoutineUserMessage(payload, "Day count was 6, must be 4.")
        assertTrue(repaired.startsWith(plain))
        assertTrue(repaired.contains("Day count was 6, must be 4."))
        assertEquals(plain, buildRoutineUserMessage(payload, repairNote = "  "))
    }
}
