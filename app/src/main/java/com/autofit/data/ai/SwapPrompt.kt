package com.autofit.data.ai

import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The user message for a swap. The AI may only CHOOSE one name from CANDIDATES (built locally from the
 * master list, the user's equipment and the session); it does no arithmetic and prescribes nothing.
 */
fun buildSwapPrompt(currentExerciseName: String, muscleGroup: String, candidateNames: List<String>): String = buildString {
    appendLine("Choose exactly ONE exercise to replace \"$currentExerciseName\" ($muscleGroup) for this user.")
    appendLine("The answer MUST be copied exactly from the CANDIDATES list below. Do not invent, rename or combine names.")
    appendLine("Prefer a similar movement pattern to the current exercise.")
    appendLine("Do not give weights, sets, reps or any numbers.")
    appendLine("Return only JSON: {\"exercise\": \"<name from CANDIDATES>\", \"reason\": \"<one sentence, max 20 words>\"}")
    appendLine()
    appendLine("CANDIDATES:")
    candidateNames.forEach { appendLine(it) }
}.trimEnd()

private val swapJson = Json { ignoreUnknownKeys = true }

/** Missing reason is fine; a missing or blank exercise name is INVALID_RESPONSE. Never partially accepted. */
fun parseSwapResponse(text: String): AiOutcome<AiSwapResponseDto> {
    val cleaned = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val dto = try {
        swapJson.decodeFromString(AiSwapResponseDto.serializer(), cleaned)
    } catch (e: SerializationException) {
        return AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Unparsable swap response")
    } catch (e: IllegalArgumentException) {
        return AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Unparsable swap response")
    }
    if (dto.substituteExerciseName.isBlank()) {
        return AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Blank exercise name")
    }
    return AiOutcome.Success(dto)
}
