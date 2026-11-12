package com.autofit.data.ai.prompt

import com.autofit.data.ai.dto.CompressedExerciseDto
import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.domain.model.ExperienceLevel
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Not a behaviour test: it writes the REAL prompt, an example payload, the schema and the size figures to
 * `app/build/prompt-report/`, so docs/reports/routine-prompt-report.md quotes real output instead of a paraphrase.
 */
class RoutinePromptReportTest {

    /** The previous inline prompt, copied verbatim, only to measure the old size. */
    private val oldPrompt = """
You are AutoFit's routine generation engine. Respond with ONLY valid JSON matching this exact schema — no markdown code fences, no prose, no explanation:

{"routineName": string, "days": [{"dayName": string, "exercises": [{"exerciseName": string, "sets": int, "repRangeLow": int, "repRangeHigh": int, "targetRir": float}]}]}

Rules:
- The request includes "allowedExercises". Every exerciseName you output MUST be copied exactly, character for character, from that list. Never output a name that is not in it, and never rename, pluralise or add equipment words to a name. If you cannot fill a slot from the list, use fewer exercises rather than inventing one.
- Use the provided profile metadata and recent workout summary to inform exercise selection, volume, and progression — do not ignore them.
- Output raw JSON only. Any text outside the JSON object will cause a parsing failure.
""".trimIndent()

    private fun tokens(chars: Int) = (chars + 3) / 4 // the usual rough rule: about 4 characters per token

    private fun workout(day: String, date: String) = CompressedWorkoutDto(
        day, date, listOf(
            CompressedExerciseDto("Barbell Back Squat", 100f, "5-8", 2f, 4),
            CompressedExerciseDto("Barbell Bench Press", 80f, "5-8", 2f, 4),
            CompressedExerciseDto("Barbell Row", 70f, "6-10", 2f, 3),
            CompressedExerciseDto("Overhead Press", 50f, "6-10", 2f, 3),
            CompressedExerciseDto("Dumbbell Curl", 14f, "8-12", 1.5f, 3),
            CompressedExerciseDto("Plank", 0f, "8-12", 2f, 2)
        )
    )

    @Test fun writesThePromptSchemaPayloadAndSizes() {
        val prompt = buildRoutineSystemPrompt()
        val recent = listOf(workout("Full Body A", "2026-11-03"), workout("Full Body B", "2026-11-06"))
        val strength = listOf("Barbell Back Squat", "Barbell Bench Press", "Barbell Row", "Overhead Press", "Dumbbell Curl", "Plank", "Push-Up", "Pull-Up", "Leg Press", "Dumbbell Lunge")
        val cardio = listOf("Brisk Walk", "Stationary Bike")
        val payload = RoutineGenerationRequestPayload(
            profile = ProfileMetadataDto(
                experienceLevel = "SOME", experienceDescription = ExperienceLevel.SOME.description, goal = "GENERAL_FITNESS", daysPerWeek = 3,
                trainingLocation = "HOME", equipmentAccess = listOf("DUMBBELLS", "BENCH"), age = 28, gender = "FEMALE", dailyActivity = "ON_FEET"
            ),
            recentWorkouts = recent, allowedExercises = strength, allowedCardio = cardio
        )
        val json = Json { encodeDefaults = false; prettyPrint = true }
        val compact = Json { encodeDefaults = false }
        val schema = buildRoutineSchema(strength, cardio, withNameEnum = true)
        val recentJson = compact.encodeToString(ListSerializer(CompressedWorkoutDto.serializer()), recent)
        val userMessage = buildRoutineUserMessage(payload)

        val dir = File("build/prompt-report").apply { mkdirs() }
        File(dir, "system-prompt.txt").writeText(prompt)
        File(dir, "example-payload.json").writeText(json.encodeToString(RoutineGenerationRequestPayload.serializer(), payload))
        File(dir, "schema.json").writeText(json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), schema))
        File(dir, "sizes.txt").writeText(
            buildString {
                appendLine("ROUTINE_PROMPT_VERSION=$ROUTINE_PROMPT_VERSION")
                appendLine("old_system_prompt_chars=${oldPrompt.length} approx_tokens=${tokens(oldPrompt.length)}")
                appendLine("new_system_prompt_chars=${prompt.length} approx_tokens=${tokens(prompt.length)}")
                appendLine("new_system_prompt_lines=${prompt.lines().size}")
                appendLine("example_user_message_chars=${userMessage.length} approx_tokens=${tokens(userMessage.length)}")
                appendLine("pruned_recentWorkouts_chars=${recentJson.length} approx_tokens=${tokens(recentJson.length)} (2 workouts x 6 exercises)")
                appendLine("schema_chars=${compact.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), schema).length}")
            }
        )
        assertTrue(prompt.length > oldPrompt.length)
        assertTrue(recentJson.length > 0)
    }
}
